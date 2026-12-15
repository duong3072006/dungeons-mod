package com.chroniclekeeps.worldgen;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.worldgen.placement.QuadSpreadPlacement;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import it.unimi.dsi.fastutil.longs.Long2BooleanMap;
import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.phys.AABB;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * Enforces a completely monster-free Sanctuary Zone inside and around every Canary Ring Citadel
 * ({@code chroniclekeeps:canary_civ}) in the Overworld:
 * <ul>
 *   <li>Blocks all automatic Vanilla &amp; modded hostile mob spawning within {@value #SANCTUARY_BLOCK_RADIUS}
 *       blocks of the citadel center (covering the entire 168-block circular wall, landscaped forest berm,
 *       and an extra ~78-block perimeter buffer outside the walls).</li>
 *   <li>Runs a lightweight 2-second sanctuary sweep (only when a player is nearby) that cleanly removes
 *       any naturally spawned hostile mob that wanders or flies in from outside (e.g., Magma Wyverns,
 *       Phantoms, Pillager Patrols, Zombies, Skeletons), while keeping peaceful animals, villagers,
 *       named mobs, and Creative Spawn Egg / {@code /summon} test mobs untouched.</li>
 * </ul>
 */
public final class CanarySanctuaryGuard {
	public static final String MANUAL_SPAWN_TAG = "chroniclekeeps_manual_spawn";

	// Outer white ring wall is R=168, landscaped forest berm is R~186 -> 264b gives +78b safe zone outside the walls
	public static final double SANCTUARY_BLOCK_RADIUS = 264.0;
	private static final double SANCTUARY_BLOCK_RADIUS_SQ = SANCTUARY_BLOCK_RADIUS * SANCTUARY_BLOCK_RADIUS;

	// Active sweep radius inside/around the citadel to keep wandering/flying hostiles out
	private static final double SANCTUARY_SWEEP_RADIUS = 240.0;
	private static final double SANCTUARY_SWEEP_RADIUS_SQ = SANCTUARY_SWEEP_RADIUS * SANCTUARY_SWEEP_RADIUS;
	private static final double PLAYER_ACTIVE_RADIUS = 320.0;
	private static final double PLAYER_ACTIVE_RADIUS_SQ = PLAYER_ACTIVE_RADIUS * PLAYER_ACTIVE_RADIUS;
	private static final int SWEEP_INTERVAL_TICKS = 40; // every 2 seconds

	private static final ResourceKey<Structure> CANARY_CIV_KEY =
		ResourceKey.create(Registries.STRUCTURE, ChronicleKeepsMod.id("canary_civ"));
	private static final String CANARY_SCHEMATIC_PATH = "/data/chroniclekeeps/schematics/canary_civ.schem";

	private static final Map<ServerLevel, LevelSanctuaryCache> LEVEL_CACHE =
		Collections.synchronizedMap(new WeakHashMap<>());

	private static boolean registered = false;

	private CanarySanctuaryGuard() {
	}

	public static void register() {
		if (registered) {
			return;
		}
		registered = true;
		ServerTickEvents.END_WORLD_TICK.register(CanarySanctuaryGuard::tickSanctuarySweep);
	}

	public static boolean isHostileMob(Entity entity) {
		return entity instanceof Enemy || entity.getType().getCategory() == MobCategory.MONSTER;
	}

	public static boolean isInSanctuary(ServerLevel level, double x, double z) {
		return findContainingSanctuaryCenter(level, x, z, SANCTUARY_BLOCK_RADIUS_SQ) != null;
	}

	public static boolean isInSanctuary(ServerLevel level, BlockPos pos) {
		return isInSanctuary(level, pos.getX() + 0.5, pos.getZ() + 0.5);
	}

	/**
	 * Returns {@code int[]{centerX, centerZ}} if {@code (x, z)} is inside any Canary Ring Citadel sanctuary
	 * within {@code radiusSq}, or {@code null} otherwise. Strictly O(1) and never loads unloaded chunks.
	 */
	private static int[] findContainingSanctuaryCenter(ServerLevel level, double x, double z, double radiusSq) {
		if (level == null || level.dimension() != Level.OVERWORLD) {
			return null;
		}

		// Fast path 1: World-spawn Canary Ring Citadel center (cached in SavedData, works at any render distance)
		int[] spawnCenter = CanaryWorldSpawnHandler.getSpawnCitadelCenter(level);
		if (spawnCenter != null) {
			double dx = x - spawnCenter[0];
			double dz = z - spawnCenter[1];
			if (dx * dx + dz * dz <= radiusSq) {
				return spawnCenter;
			}
		}

		// Fast path 2: Any other Canary Ring Citadel in the Overworld via O(1) QuadSpreadPlacement cell math
		LevelSanctuaryCache cache = getCache(level);
		if (cache.canaryStructure == null) {
			return null;
		}

		int cx = (int) Math.floor(x) >> 4;
		int cz = (int) Math.floor(z) >> 4;

		if (cache.quadPlacement != null) {
			int spacing = Math.max(1, cache.quadPlacement.spacing());
			int baseCellX = Math.floorDiv(cx, spacing);
			int baseCellZ = Math.floorDiv(cz, spacing);
			long seed = level.getSeed();

			for (int ox = -1; ox <= 1; ox++) {
				for (int oz = -1; oz <= 1; oz++) {
					ChunkPos base = cache.quadPlacement.getPotentialStructureChunk(
						seed,
						(baseCellX + ox) * spacing,
						(baseCellZ + oz) * spacing
					);
					int centerX = base.x * 16 + 8 + cache.quarterW;
					int centerZ = base.z * 16 + 8 + cache.quarterL;
					double dx = x - centerX;
					double dz = z - centerZ;
					if (dx * dx + dz * dz > radiusSq) {
						continue;
					}
					if (hasConfirmedCanaryStart(level, cache, base, cx, cz)) {
						return new int[]{ centerX, centerZ };
					}
				}
			}
			return null;
		}

		// Fallback for non-quad custom datapack overrides: check loaded chunk structure references directly
		LevelChunk loaded = level.getChunkSource().getChunkNow(cx, cz);
		if (loaded != null) {
			LongSet refs = loaded.getReferencesForStructure(cache.canaryStructure);
			if (refs != null && !refs.isEmpty()) {
				return new int[]{ (int) Math.floor(x), (int) Math.floor(z) };
			}
		}
		return null;
	}

	private static boolean hasConfirmedCanaryStart(
		ServerLevel level,
		LevelSanctuaryCache cache,
		ChunkPos base,
		int probeChunkX,
		int probeChunkZ
	) {
		long key = ChunkPos.asLong(base.x, base.z);
		synchronized (cache.confirmedBases) {
			if (cache.confirmedBases.containsKey(key)) {
				return cache.confirmedBases.get(key);
			}
		}

		// Check if base chunk is already loaded in memory (never force-loads chunks)
		LevelChunk baseChunk = level.getChunkSource().getChunkNow(base.x, base.z);
		if (baseChunk != null) {
			StructureStart start = baseChunk.getStartForStructure(cache.canaryStructure);
			boolean valid = start != null && start.isValid();
			synchronized (cache.confirmedBases) {
				cache.confirmedBases.put(key, valid);
			}
			return valid;
		}

		// If base chunk isn't loaded yet, check if the probe chunk itself carries a reference to canary_civ
		LevelChunk probeChunk = level.getChunkSource().getChunkNow(probeChunkX, probeChunkZ);
		if (probeChunk != null) {
			LongSet refs = probeChunk.getReferencesForStructure(cache.canaryStructure);
			if (refs != null && !refs.isEmpty()) {
				synchronized (cache.confirmedBases) {
					cache.confirmedBases.put(key, true);
				}
				return true;
			}
		}
		return false;
	}

	private static void tickSanctuarySweep(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD) {
			return;
		}
		if (level.getGameTime() % SWEEP_INTERVAL_TICKS != 0L) {
			return;
		}
		List<ServerPlayer> players = level.players();
		if (players.isEmpty()) {
			return;
		}

		// Track already-swept citadel centers this tick so multiple players inside one citadel only sweep once
		long sweptCenter1 = Long.MIN_VALUE;
		for (int i = 0, n = players.size(); i < n; i++) {
			ServerPlayer player = players.get(i);
			int[] center = findContainingSanctuaryCenter(level, player.getX(), player.getZ(), PLAYER_ACTIVE_RADIUS_SQ);
			if (center == null) {
				continue;
			}
			long centerKey = ChunkPos.asLong(center[0], center[1]);
			if (centerKey == sweptCenter1) {
				continue;
			}
			sweptCenter1 = centerKey;

			AABB box = new AABB(
				center[0] - SANCTUARY_SWEEP_RADIUS, level.getMinBuildHeight(), center[1] - SANCTUARY_SWEEP_RADIUS,
				center[0] + SANCTUARY_SWEEP_RADIUS, level.getMaxBuildHeight(), center[1] + SANCTUARY_SWEEP_RADIUS
			);
			List<Mob> hostiles = level.getEntitiesOfClass(Mob.class, box, mob ->
				mob.isAlive()
					&& isHostileMob(mob)
					&& !mob.hasCustomName()
					&& !mob.getTags().contains(MANUAL_SPAWN_TAG)
			);
			for (int j = 0, m = hostiles.size(); j < m; j++) {
				Mob mob = hostiles.get(j);
				double dx = mob.getX() - center[0];
				double dz = mob.getZ() - center[1];
				if (dx * dx + dz * dz <= SANCTUARY_SWEEP_RADIUS_SQ) {
					mob.discard();
				}
			}
		}
	}

	private static LevelSanctuaryCache getCache(ServerLevel level) {
		LevelSanctuaryCache existing = LEVEL_CACHE.get(level);
		if (existing != null) {
			return existing;
		}
		LevelSanctuaryCache built = buildCache(level);
		synchronized (LEVEL_CACHE) {
			LevelSanctuaryCache prev = LEVEL_CACHE.get(level);
			if (prev != null) {
				return prev;
			}
			LEVEL_CACHE.put(level, built);
			return built;
		}
	}

	private static LevelSanctuaryCache buildCache(ServerLevel level) {
		Optional<Holder.Reference<Structure>> holderOpt = level.registryAccess()
			.registryOrThrow(Registries.STRUCTURE)
			.getHolder(CANARY_CIV_KEY);
		if (holderOpt.isEmpty()) {
			return new LevelSanctuaryCache(null, null, 96, 96);
		}
		Holder<Structure> holder = holderOpt.get();
		QuadSpreadPlacement quad = null;
		for (StructurePlacement p : level.getChunkSource().getGeneratorState().getPlacementsForStructure(holder)) {
			if (p instanceof QuadSpreadPlacement q) {
				quad = q;
				break;
			}
		}
		int quarterW = 96;
		int quarterL = 96;
		try {
			SpongeSchematic.Dimensions dims = SpongeSchematic.readDimensions(CANARY_SCHEMATIC_PATH);
			quarterW = (dims.width() / 2) / 2;
			quarterL = (dims.length() / 2) / 2;
		} catch (Exception ignored) {
		}
		return new LevelSanctuaryCache(holder.value(), quad, quarterW, quarterL);
	}

	private static final class LevelSanctuaryCache {
		final Structure canaryStructure;
		final QuadSpreadPlacement quadPlacement;
		final int quarterW;
		final int quarterL;
		final Long2BooleanMap confirmedBases = new Long2BooleanOpenHashMap();

		LevelSanctuaryCache(Structure canaryStructure, QuadSpreadPlacement quadPlacement, int quarterW, int quarterL) {
			this.canaryStructure = canaryStructure;
			this.quadPlacement = quadPlacement;
			this.quarterW = quarterW;
			this.quarterL = quarterL;
		}
	}
}


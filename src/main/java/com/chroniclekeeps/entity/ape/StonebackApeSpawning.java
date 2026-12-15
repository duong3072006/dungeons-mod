package com.chroniclekeeps.entity.ape;

import com.chroniclekeeps.registry.ModEntities;
import com.chroniclekeeps.worldgen.CanarySanctuaryGuard;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Natural dense &amp; giant-tree forest troop spawning for {@code chroniclekeeps:stoneback_ape} (Fabric 1.21.1):
 * <ul>
 *   <li>Targets strictly dense, giant-tree forests across both Vanilla (Jungle, Bamboo Jungle, Dark Forest,
 *       Old Growth Pine/Spruce Taiga, Old Growth Birch Forest) and bundled Biomes O' Plenty / modded
 *       giant forests (Redwood Forest, Rainforest, Ominous Woods, Coniferous Forest, Mystic Grove, etc.).</li>
 *   <li>Uses dual-channel spawning ({@link BiomeModifications} + lightweight {@link ServerTickEvents#END_WORLD_TICK}
 *       troop spawner every 9 seconds) so troops reliably populate sunlit dense forests without being starved
 *       by underground cave monsters.</li>
 *   <li>Strictly verifies genuine dense/tall trees ({@code >= 6} logs, {@code >= 10} leaves, and at least one
 *       {@code >= 6}-block tall trunk nearby) plus a strict 200-block Ring Density Cap (3–4 apes per troop).</li>
 * </ul>
 */
public final class StonebackApeSpawning {
	public static final int SPAWN_WEIGHT = 10;
	public static final int MIN_GROUP_SIZE = 3;
	public static final int MAX_GROUP_SIZE = 4;
	public static final double TERRITORY_RING_RADIUS = 200.0;
	public static final double SAME_TROOP_RADIUS = 24.0;

	/** Thời gian chờ hồi sinh khu rừng sau khi Stoneback Ape bị tiêu diệt: 5 phút (6000 ticks) trong bán kính 200 block. */
	public static final long KILL_RESPAWN_COOLDOWN_TICKS = 20L * 300L;
	public static final double KILL_COOLDOWN_RADIUS = TERRITORY_RING_RADIUS;

	// Lightweight dense-forest troop spawner settings (prevents daytime cave-cap starvation, zero TPS spike)
	private static final int SPAWN_TICK_INTERVAL = 180;          // 9 seconds
	private static final long PLAYER_TROOP_COOLDOWN_TICKS = 1400L; // 70 seconds per player after spawning a troop
	private static final int CANDIDATE_SAMPLES_PER_PLAYER = 8;
	private static final double MIN_SPAWN_DIST = 38.0;
	private static final double MAX_SPAWN_DIST = 76.0;
	private static final double MIN_PLAYER_SAFE_DIST_SQ = 32.0 * 32.0;

	private static final Set<ResourceKey<Biome>> DENSE_GIANT_FOREST_BIOMES = Set.of(
		Biomes.JUNGLE,
		Biomes.BAMBOO_JUNGLE,
		Biomes.DARK_FOREST,
		Biomes.OLD_GROWTH_PINE_TAIGA,
		Biomes.OLD_GROWTH_SPRUCE_TAIGA,
		Biomes.OLD_GROWTH_BIRCH_FOREST
	);

	private static final String[] MODDED_DENSE_FOREST_KEYWORDS = {
		"redwood", "rainforest", "jungle", "dark_forest", "old_growth",
		"ominous_woods", "coniferous", "overgrown", "tropics",
		"mystic_grove", "ancient_forest", "mega_taiga", "giant_tree", "bamboo"
	};

	private static final String[] EXCLUDED_PATH_KEYWORDS = {
		"sparse", "clearing", "edge", "beach", "river", "ocean", "cave", "swamp", "marsh"
	};

	private static final Predicate<BiomeSelectionContext> DENSE_FOREST_BIOME_SELECTOR = ctx -> {
		if (!BiomeSelectors.foundInOverworld().test(ctx)) {
			return false;
		}
		return isDenseGiantForestBiomeKey(ctx.getBiomeKey(), ctx.hasTag(BiomeTags.IS_JUNGLE));
	};

	private static final Map<UUID, Long> PLAYER_LAST_TROOP_TICK = new ConcurrentHashMap<>();
	private static boolean initialized = false;

	public static boolean isDenseGiantForestBiome(Holder<Biome> biomeHolder) {
		ResourceKey<Biome> key = biomeHolder.unwrapKey().orElse(null);
		if (key == null) {
			return false;
		}
		return isDenseGiantForestBiomeKey(key, biomeHolder.is(BiomeTags.IS_JUNGLE));
	}

	private static boolean isDenseGiantForestBiomeKey(ResourceKey<Biome> key, boolean hasJungleTag) {
		if (DENSE_GIANT_FOREST_BIOMES.contains(key)) {
			return true;
		}
		String path = key.location().getPath().toLowerCase(Locale.ROOT);
		for (String bad : EXCLUDED_PATH_KEYWORDS) {
			if (path.contains(bad)) {
				return false;
			}
		}
		if (hasJungleTag) {
			return true;
		}
		for (String kw : MODDED_DENSE_FOREST_KEYWORDS) {
			if (path.contains(kw)) {
				return true;
			}
		}
		return false;
	}

	public static void init() {
		if (initialized) {
			return;
		}
		initialized = true;

		SpawnPlacements.register(
			ModEntities.STONEBACK_APE,
			SpawnPlacementTypes.ON_GROUND,
			Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
			StonebackApeEntity::checkForestTroopSpawnRules
		);

		BiomeModifications.addSpawn(
			DENSE_FOREST_BIOME_SELECTOR,
			MobCategory.MONSTER,
			ModEntities.STONEBACK_APE,
			SPAWN_WEIGHT,
			MIN_GROUP_SIZE,
			MAX_GROUP_SIZE
		);

		ServerTickEvents.END_WORLD_TICK.register(StonebackApeSpawning::tickDenseForestTroopSpawner);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> PLAYER_LAST_TROOP_TICK.clear());
	}

	private static void tickDenseForestTroopSpawner(ServerLevel world) {
		if (world.dimension() != Level.OVERWORLD) {
			return;
		}
		long gameTime = world.getGameTime();
		if (gameTime % SPAWN_TICK_INTERVAL != 0L) {
			return;
		}
		if (world.getDifficulty() == Difficulty.PEACEFUL) {
			return;
		}
		if (!world.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) {
			return;
		}

		List<ServerPlayer> players = world.players();
		if (players.isEmpty()) {
			return;
		}

		RandomSource random = world.getRandom();
		for (ServerPlayer player : players) {
			if (!player.isAlive() || player.isSpectator()) {
				continue;
			}
			long lastSpawn = PLAYER_LAST_TROOP_TICK.getOrDefault(player.getUUID(), Long.MIN_VALUE / 2);
			if (gameTime - lastSpawn < PLAYER_TROOP_COOLDOWN_TICKS) {
				continue;
			}

			// Fast post-kill cooldown check: do not respawn a new troop in a cleared forest territory until cooldown expires
			if (isInKillRespawnCooldown(world, player.blockPosition())) {
				continue;
			}

			// Fast vicinity check: if a troop already occupies this 200-block territory, skip immediately
			AABB vicinity = player.getBoundingBox().inflate(TERRITORY_RING_RADIUS);
			if (!world.getEntitiesOfClass(StonebackApeEntity.class, vicinity, StonebackApeEntity::isAlive).isEmpty()) {
				continue;
			}

			if (trySpawnDenseForestTroopNearPlayer(world, player, players, random)) {
				PLAYER_LAST_TROOP_TICK.put(player.getUUID(), gameTime);
				return; // Max 1 new troop per 9s cycle server-wide
			}
		}
	}

	private static boolean trySpawnDenseForestTroopNearPlayer(
		ServerLevel world,
		ServerPlayer anchorPlayer,
		List<ServerPlayer> allPlayers,
		RandomSource random
	) {
		for (int attempt = 0; attempt < CANDIDATE_SAMPLES_PER_PLAYER; attempt++) {
			double angle = random.nextDouble() * Mth.TWO_PI;
			double dist = MIN_SPAWN_DIST + random.nextDouble() * (MAX_SPAWN_DIST - MIN_SPAWN_DIST);
			int cx = Mth.floor(anchorPlayer.getX() + Math.cos(angle) * dist);
			int cz = Mth.floor(anchorPlayer.getZ() + Math.sin(angle) * dist);

			if (CanarySanctuaryGuard.isInSanctuary(world, cx + 0.5, cz + 0.5)) {
				continue;
			}
			BlockPos chunkProbe = new BlockPos(cx, Mth.floor(anchorPlayer.getY()), cz);
			if (!world.hasChunkAt(chunkProbe)) {
				continue;
			}

			int surfaceY = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz);
			if (surfaceY <= world.getMinBuildHeight() + 8) {
				continue;
			}

			BlockPos surfacePos = new BlockPos(cx, surfaceY, cz);
			if (!isDenseGiantForestBiome(world.getBiome(surfacePos))) {
				continue;
			}

			// Keep >= 32 blocks away from every player so troops never pop in on top of someone
			boolean tooClose = false;
			for (ServerPlayer other : allPlayers) {
				if (other.isAlive() && !other.isSpectator()
					&& other.distanceToSqr(cx + 0.5, surfaceY, cz + 0.5) < MIN_PLAYER_SAFE_DIST_SQ) {
					tooClose = true;
					break;
				}
			}
			if (tooClose) {
				continue;
			}

			// Validate true dense & giant-tree forest spot + 200-block Ring Density Cap
			if (!StonebackApeEntity.isValidDenseGiantForestSpot(world, ModEntities.STONEBACK_APE, surfacePos, true)) {
				continue;
			}

			int troopSize = MIN_GROUP_SIZE + random.nextInt(MAX_GROUP_SIZE - MIN_GROUP_SIZE + 1); // 3–4 apes
			SpawnGroupData troopData = new StonebackApeEntity.TroopSpawnGroupData(surfacePos);
			int spawned = 0;

			for (int i = 0; i < troopSize; i++) {
				BlockPos memberPos = (i == 0)
					? surfacePos
					: findClearNearbyMemberPos(world, surfacePos, random);
				if (memberPos == null) {
					continue;
				}
				StonebackApeEntity ape = ModEntities.STONEBACK_APE.create(world);
				if (ape == null) {
					break;
				}
				ape.moveTo(memberPos.getX() + 0.5, memberPos.getY(), memberPos.getZ() + 0.5, random.nextFloat() * 360.0f, 0.0f);
				troopData = ape.finalizeSpawn(
					world,
					world.getCurrentDifficultyAt(memberPos),
					MobSpawnType.NATURAL,
					troopData
				);
				if (world.addFreshEntity(ape)) {
					spawned++;
				}
			}

			if (spawned > 0) {
				return true;
			}
		}
		return false;
	}

	private static BlockPos findClearNearbyMemberPos(ServerLevel world, BlockPos center, RandomSource random) {
		for (int tries = 0; tries < 10; tries++) {
			int ox = random.nextInt(13) - 6;
			int oz = random.nextInt(13) - 6;
			if (ox * ox + oz * oz < 4) {
				continue;
			}
			int x = center.getX() + ox;
			int z = center.getZ() + oz;
			BlockPos probe = new BlockPos(x, center.getY(), z);
			if (!world.hasChunkAt(probe)) {
				continue;
			}
			int y = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			BlockPos pos = new BlockPos(x, y, z);
			if (Math.abs(y - center.getY()) <= 8 && StonebackApeEntity.isClearForestFooting(world, ModEntities.STONEBACK_APE, pos)) {
				return pos;
			}
		}
		return null;
	}

	/**
	 * Records a persistent forest-territory respawn cooldown ({@code 5 minutes / 6000 ticks},
	 * {@code 200-block} radius) whenever a Stoneback Ape is killed.
	 */
	public static void recordKillCooldown(ServerLevel world, BlockPos deathPos, @Nullable BlockPos troopHomePos) {
		if (world.dimension() != Level.OVERWORLD) {
			return;
		}
		long unlockTick = world.getGameTime() + KILL_RESPAWN_COOLDOWN_TICKS;
		ApeCooldownSavedData data = ApeCooldownSavedData.get(world);
		data.recordZone(deathPos.getX(), deathPos.getZ(), unlockTick, world.getGameTime());
		if (troopHomePos != null) {
			data.recordZone(troopHomePos.getX(), troopHomePos.getZ(), unlockTick, world.getGameTime());
		}
	}

	/**
	 * Checks whether {@code pos} is currently inside an active post-kill respawn cooldown zone.
	 * Enforced for both vanilla NaturalSpawner and the 9-second dense-forest troop spawner.
	 */
	public static boolean isInKillRespawnCooldown(ServerLevel world, BlockPos pos) {
		if (world.dimension() != Level.OVERWORLD) {
			return false;
		}
		return ApeCooldownSavedData.get(world).isBlocked(
			pos.getX(),
			pos.getZ(),
			world.getGameTime(),
			KILL_COOLDOWN_RADIUS
		);
	}

	private static final class ApeCooldownSavedData extends SavedData {
		private static final String DATA_NAME = "chroniclekeeps_ape_respawn_cooldown";
		private static final double MERGE_DIST_SQ = 32.0 * 32.0;

		private static final SavedData.Factory<ApeCooldownSavedData> FACTORY = new SavedData.Factory<>(
			ApeCooldownSavedData::new,
			ApeCooldownSavedData::load,
			null
		);

		private record CooldownZone(int x, int z, long unlockTick) {}

		private final List<CooldownZone> zones = new ArrayList<>();

		private static ApeCooldownSavedData get(ServerLevel world) {
			return world.getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
		}

		private static ApeCooldownSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
			ApeCooldownSavedData data = new ApeCooldownSavedData();
			ListTag list = tag.getList("Zones", Tag.TAG_COMPOUND);
			for (int i = 0; i < list.size(); i++) {
				CompoundTag c = list.getCompound(i);
				data.zones.add(new CooldownZone(c.getInt("X"), c.getInt("Z"), c.getLong("UnlockTick")));
			}
			return data;
		}

		@Override
		public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
			ListTag list = new ListTag();
			synchronized (this.zones) {
				for (CooldownZone zone : this.zones) {
					CompoundTag c = new CompoundTag();
					c.putInt("X", zone.x());
					c.putInt("Z", zone.z());
					c.putLong("UnlockTick", zone.unlockTick());
					list.add(c);
				}
			}
			tag.put("Zones", list);
			return tag;
		}

		void recordZone(int x, int z, long unlockTick, long nowTick) {
			synchronized (this.zones) {
				pruneExpiredLocked(nowTick);
				for (int i = 0; i < this.zones.size(); i++) {
					CooldownZone existing = this.zones.get(i);
					double dx = existing.x() - x;
					double dz = existing.z() - z;
					if (dx * dx + dz * dz <= MERGE_DIST_SQ) {
						this.zones.set(i, new CooldownZone(x, z, Math.max(existing.unlockTick(), unlockTick)));
						this.setDirty();
						return;
					}
				}
				this.zones.add(new CooldownZone(x, z, unlockTick));
				this.setDirty();
			}
		}

		boolean isBlocked(int x, int z, long nowTick, double radius) {
			double radiusSq = radius * radius;
			synchronized (this.zones) {
				if (pruneExpiredLocked(nowTick)) {
					this.setDirty();
				}
				for (CooldownZone zone : this.zones) {
					double dx = zone.x() - x;
					double dz = zone.z() - z;
					if (dx * dx + dz * dz <= radiusSq) {
						return true;
					}
				}
			}
			return false;
		}

		private boolean pruneExpiredLocked(long nowTick) {
			boolean removed = false;
			Iterator<CooldownZone> it = this.zones.iterator();
			while (it.hasNext()) {
				if (it.next().unlockTick() <= nowTick) {
					it.remove();
					removed = true;
				}
			}
			return removed;
		}
	}

	private StonebackApeSpawning() {
	}
}

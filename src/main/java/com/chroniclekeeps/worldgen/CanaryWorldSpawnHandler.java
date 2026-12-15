package com.chroniclekeeps.worldgen;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.worldgen.placement.QuadSpreadPlacement;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import com.mojang.datafixers.util.Pair;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Anchors the Overworld initial world spawn inside the nearest Canary Ring Citadel
 * ({@code chroniclekeeps:canary_civ}) when a new world is created, placing new players
 * safely on the wide stone-brick West Gate Grand Avenue facing East toward the Royal Palace.
 *
 * Strictly server-side, idempotent via Overworld {@link SavedData}, and never touches
 * existing worlds or worlds with structures disabled.
 */
public final class CanaryWorldSpawnHandler {
	private static final ResourceKey<Structure> CANARY_CIV_KEY =
		ResourceKey.create(Registries.STRUCTURE, ChronicleKeepsMod.id("canary_civ"));
	private static final String CANARY_SCHEMATIC_PATH = "/data/chroniclekeeps/schematics/canary_civ.schem";
	private static final String SAVED_DATA_NAME = "chroniclekeeps_canary_spawn";

	// Verified 21x21 flat stone-brick grand avenue right inside Canary Ring Citadel's West Gate
	private static final int AVENUE_LOCAL_X = 72;
	private static final int AVENUE_LOCAL_Z = 188;
	// Facing East (-90 deg yaw) looks straight down the grand boulevard toward the Turquoise Royal Palace
	private static final float SPAWN_YAW = -90.0f;
	private static final float SPAWN_PITCH = -6.0f;

	private CanaryWorldSpawnHandler() {
	}

	public static void register() {
		ServerLifecycleEvents.SERVER_STARTED.register(CanaryWorldSpawnHandler::onServerStarted);
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
			onPlayerJoin(server, handler.player)
		);
		CanarySanctuaryGuard.register();
	}

	/**
	 * Returns cached {@code int[]{centerX, centerZ}} of the world-spawn Canary Ring Citadel if anchored, else null.
	 */
	public static int[] getSpawnCitadelCenter(ServerLevel overworld) {
		if (overworld == null) {
			return null;
		}
		CanarySpawnData data = CanarySpawnData.get(overworld);
		return data.hasCanarySpawn() ? data.citadelCenter() : null;
	}

	private static void onServerStarted(MinecraftServer server) {
		ServerLevel overworld = server.overworld();
		if (overworld == null) {
			return;
		}
		CanarySpawnData data = CanarySpawnData.get(overworld);
		if (data.isInitialized()) {
			return;
		}

		// Never hijack existing veteran worlds or worlds without structures
		if (overworld.getGameTime() >= 200L
			|| overworld.isDebug()
			|| !server.getWorldData().worldGenOptions().generateStructures()) {
			data.markSkipped();
			return;
		}

		Optional<Holder.Reference<Structure>> holderOpt = overworld.registryAccess()
			.registryOrThrow(Registries.STRUCTURE)
			.getHolder(CANARY_CIV_KEY);
		if (holderOpt.isEmpty()) {
			ChronicleKeepsMod.LOGGER.warn("Structure chroniclekeeps:canary_civ not found in registry; keeping vanilla spawn.");
			data.markSkipped();
			return;
		}

		Holder<Structure> canaryHolder = holderOpt.get();
		HolderSet<Structure> targetSet = HolderSet.direct(canaryHolder);

		long startMs = System.currentTimeMillis();
		Pair<BlockPos, Holder<Structure>> located = null;
		try {
			// NOTE: In MC 1.21.1 ChunkGenerator.findNearestMapStructure, `radius` for RandomSpreadStructurePlacement
			// is measured in SPACING GRID RINGS (spacing = 72 chunks = 1,152 blocks per ring!), NOT chunks!
			// radius=3 searches +-3,456 blocks (49 cells); radius=6 searches +-6,912 blocks (169 cells).
			located = overworld.getChunkSource()
				.getGenerator()
				.findNearestMapStructure(overworld, targetSet, BlockPos.ZERO, 3, false);
			if (located == null) {
				located = overworld.getChunkSource()
					.getGenerator()
					.findNearestMapStructure(overworld, targetSet, BlockPos.ZERO, 6, false);
			}
		} catch (Throwable t) {
			ChronicleKeepsMod.LOGGER.error("Failed to locate chroniclekeeps:canary_civ for initial world spawn", t);
			data.markSkipped();
			return;
		}
		if (located == null) {
			ChronicleKeepsMod.LOGGER.info("No chroniclekeeps:canary_civ found within 6 grid rings (~6,900 blocks); keeping vanilla spawn.");
			data.markSkipped();
			return;
		}

		BlockPos locatedPos = located.getFirst();
		int targetX = locatedPos.getX();
		int targetZ = locatedPos.getZ();
		int centerX = locatedPos.getX();
		int centerZ = locatedPos.getZ();

		// Resolve exact 2x2 QuadSpreadPlacement origin so spawn lands dead-center on the West Gate Grand Avenue
		QuadSpreadPlacement quadPlacement = findQuadPlacement(overworld, canaryHolder);
		if (quadPlacement != null) {
			ChunkPos base = quadPlacement.getPotentialStructureChunk(
				overworld.getSeed(),
				locatedPos.getX() >> 4,
				locatedPos.getZ() >> 4
			);
			SpongeSchematic.Dimensions dims = SpongeSchematic.readDimensions(CANARY_SCHEMATIC_PATH);
			int halfW = dims.width() / 2;
			int halfL = dims.length() / 2;
			int fullOriginX = base.x * 16 + 8 - (halfW / 2);
			int fullOriginZ = base.z * 16 + 8 - (halfL / 2);
			centerX = fullOriginX + halfW;
			centerZ = fullOriginZ + halfL;
			targetX = fullOriginX + AVENUE_LOCAL_X;
			targetZ = fullOriginZ + AVENUE_LOCAL_Z;
		}

		// Force-generate the target avenue chunk so SchematicPiece places the real stone-brick floor before sampling Y
		overworld.getChunk(targetX >> 4, targetZ >> 4);
		BlockPos safeSpawn = findSafeOpenGround(overworld, targetX, targetZ);

		overworld.setDefaultSpawnPos(safeSpawn, SPAWN_YAW);
		data.setCanarySpawn(safeSpawn, centerX, centerZ);

		long elapsed = System.currentTimeMillis() - startMs;
		ChronicleKeepsMod.LOGGER.info(
			"Anchored new world spawn inside Canary Ring Citadel (chroniclekeeps:canary_civ) at {} in {} ms.",
			safeSpawn.toShortString(),
			elapsed
		);
	}

	private static void onPlayerJoin(MinecraftServer server, ServerPlayer player) {
		ServerLevel overworld = server.overworld();
		if (overworld == null) {
			return;
		}
		CanarySpawnData data = CanarySpawnData.get(overworld);
		if (!data.hasCanarySpawn() || data.hasWelcomedPlayer(player.getUUID())) {
			return;
		}

		data.markPlayerWelcomed(player.getUUID());
		if (player.serverLevel() != overworld || player.getRespawnPosition() != null) {
			return;
		}

		BlockPos anchor = data.spawnPos();
		overworld.getChunk(anchor.getX() >> 4, anchor.getZ() >> 4);
		BlockPos safe = findSafeOpenGround(overworld, anchor.getX(), anchor.getZ());
		player.teleportTo(overworld, safe.getX() + 0.5, safe.getY(), safe.getZ() + 0.5, SPAWN_YAW, SPAWN_PITCH);
	}

	private static QuadSpreadPlacement findQuadPlacement(ServerLevel overworld, Holder<Structure> structureHolder) {
		List<StructurePlacement> placements = overworld.getChunkSource()
			.getGeneratorState()
			.getPlacementsForStructure(structureHolder);
		for (StructurePlacement placement : placements) {
			if (placement instanceof QuadSpreadPlacement quad) {
				return quad;
			}
		}
		return null;
	}

	private static BlockPos findSafeOpenGround(ServerLevel level, int centerX, int centerZ) {
		BlockPos direct = checkOpenColumn(level, centerX, centerZ);
		if (direct != null) {
			return direct;
		}
		for (int radius = 1; radius <= 12; radius++) {
			for (int dx = -radius; dx <= radius; dx++) {
				for (int dz = -radius; dz <= radius; dz++) {
					if (Math.abs(dx) != radius && Math.abs(dz) != radius) {
						continue;
					}
					int x = centerX + dx;
					int z = centerZ + dz;
					level.getChunk(x >> 4, z >> 4);
					BlockPos cand = checkOpenColumn(level, x, z);
					if (cand != null) {
						return cand;
					}
				}
			}
		}
		int fallbackY = Math.max(
			level.getSeaLevel(),
			level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, centerX, centerZ)
		);
		return new BlockPos(centerX, fallbackY, centerZ);
	}

	private static BlockPos checkOpenColumn(ServerLevel level, int x, int z) {
		int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		if (topY <= level.getMinBuildHeight() + 2 || topY >= level.getMaxBuildHeight() - 3) {
			return null;
		}
		BlockPos feetPos = new BlockPos(x, topY, z);
		BlockPos floorPos = feetPos.below();
		BlockPos headPos = feetPos.above();

		BlockState floor = level.getBlockState(floorPos);
		BlockState feet = level.getBlockState(feetPos);
		BlockState head = level.getBlockState(headPos);

		boolean solidFloor = !floor.isAir()
			&& floor.getFluidState().isEmpty()
			&& !floor.getCollisionShape(level, floorPos).isEmpty();
		boolean clearFeet = feet.getFluidState().isEmpty()
			&& feet.getCollisionShape(level, feetPos).isEmpty();
		boolean clearHead = head.getFluidState().isEmpty()
			&& head.getCollisionShape(level, headPos).isEmpty();

		if (solidFloor && clearFeet && clearHead && level.canSeeSky(feetPos)) {
			return feetPos;
		}
		return null;
	}

	private static final class CanarySpawnData extends SavedData {
		private static final Factory<CanarySpawnData> FACTORY = new Factory<>(
			CanarySpawnData::new,
			CanarySpawnData::load,
			null
		);

		private boolean initialized;
		private boolean hasCanarySpawn;
		private int spawnX;
		private int spawnY;
		private int spawnZ;
		private int centerX;
		private int centerZ;
		private int[] cachedCenter;
		private final Set<UUID> welcomedPlayers = new HashSet<>();

		static CanarySpawnData get(ServerLevel overworld) {
			return overworld.getDataStorage().computeIfAbsent(FACTORY, SAVED_DATA_NAME);
		}

		private static CanarySpawnData load(CompoundTag tag, HolderLookup.Provider registries) {
			CanarySpawnData data = new CanarySpawnData();
			data.initialized = tag.getBoolean("Initialized");
			data.hasCanarySpawn = tag.getBoolean("HasCanarySpawn");
			data.spawnX = tag.getInt("SpawnX");
			data.spawnY = tag.getInt("SpawnY");
			data.spawnZ = tag.getInt("SpawnZ");
			data.centerX = tag.contains("CenterX") ? tag.getInt("CenterX") : (data.spawnX + (192 - AVENUE_LOCAL_X));
			data.centerZ = tag.contains("CenterZ") ? tag.getInt("CenterZ") : (data.spawnZ + (192 - AVENUE_LOCAL_Z));
			if (data.hasCanarySpawn) {
				data.cachedCenter = new int[]{ data.centerX, data.centerZ };
			}
			ListTag list = tag.getList("WelcomedPlayers", Tag.TAG_STRING);
			for (int i = 0; i < list.size(); i++) {
				try {
					data.welcomedPlayers.add(UUID.fromString(list.getString(i)));
				} catch (IllegalArgumentException ignored) {
				}
			}
			return data;
		}

		@Override
		public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
			tag.putBoolean("Initialized", this.initialized);
			tag.putBoolean("HasCanarySpawn", this.hasCanarySpawn);
			tag.putInt("SpawnX", this.spawnX);
			tag.putInt("SpawnY", this.spawnY);
			tag.putInt("SpawnZ", this.spawnZ);
			tag.putInt("CenterX", this.centerX);
			tag.putInt("CenterZ", this.centerZ);
			ListTag list = new ListTag();
			for (UUID id : this.welcomedPlayers) {
				list.add(StringTag.valueOf(id.toString()));
			}
			tag.put("WelcomedPlayers", list);
			return tag;
		}

		boolean isInitialized() {
			return this.initialized;
		}

		boolean hasCanarySpawn() {
			return this.hasCanarySpawn;
		}

		BlockPos spawnPos() {
			return new BlockPos(this.spawnX, this.spawnY, this.spawnZ);
		}

		int[] citadelCenter() {
			return this.cachedCenter;
		}

		boolean hasWelcomedPlayer(UUID uuid) {
			return this.welcomedPlayers.contains(uuid);
		}

		void markPlayerWelcomed(UUID uuid) {
			if (this.welcomedPlayers.add(uuid)) {
				this.setDirty();
			}
		}

		void setCanarySpawn(BlockPos pos, int centerX, int centerZ) {
			this.initialized = true;
			this.hasCanarySpawn = true;
			this.spawnX = pos.getX();
			this.spawnY = pos.getY();
			this.spawnZ = pos.getZ();
			this.centerX = centerX;
			this.centerZ = centerZ;
			this.cachedCenter = new int[]{ centerX, centerZ };
			this.setDirty();
		}

		void markSkipped() {
			this.initialized = true;
			this.hasCanarySpawn = false;
			this.setDirty();
		}
	}
}


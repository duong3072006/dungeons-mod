package com.chroniclekeeps.worldgen;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.worldgen.placement.QuadSpreadPlacement;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import com.mojang.datafixers.util.Pair;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Anchors the Overworld initial world spawn directly inside the Grand Hall of the nearest
 * Canary Ring Citadel Royal Palace ({@code chroniclekeeps:canary_civ}) when a new world is created.
 *
 * Places brand-new players (and bedless respawns) squarely on the central 3-wide quartz walkway
 * flanked by prismarine, cyan wool, and flowering-azalea topiaries, facing East down the vaulted hall
 * toward the throne dais — preventing Vanilla's sky-heightmap respawn from dropping players on the roof.
 */
public final class CanaryWorldSpawnHandler {
	private static final ResourceKey<Structure> CANARY_CIV_KEY =
		ResourceKey.create(Registries.STRUCTURE, ChronicleKeepsMod.id("canary_civ"));
	private static final String CANARY_SCHEMATIC_PATH = "/data/chroniclekeeps/schematics/canary_civ.schem";
	private static final String SAVED_DATA_NAME = "chroniclekeeps_canary_spawn";

	// Exact Grand Palace Hall walkway coordinates in canary_civ.schem:
	// Floor = quartz_block at localY=53 (feet at localY=54), 19-block vaulted ceiling (localY=73),
	// flanked symmetrically at z=197 & z=205 by anvil+cauldron+flowering_azalea_leaves planters (x=265,273,281,289,297)
	private static final int HALL_LOCAL_X = 275;
	private static final int HALL_LOCAL_Y = 54;
	private static final int HALL_LOCAL_Z = 201;
	// Facing East (-90 deg yaw) looks straight down the Grand Palace Hall toward the sunlit throne dais
	private static final float SPAWN_YAW = -90.0f;
	private static final float SPAWN_PITCH = 0.0f;

	private CanaryWorldSpawnHandler() {
	}

	public static void register() {
		ServerLifecycleEvents.SERVER_STARTED.register(CanaryWorldSpawnHandler::onServerStarted);
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
			onPlayerJoin(server, handler.player)
		);
		// Ensure players who die without a bed respawn inside the Palace Hall rather than on the palace roof
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			if (!alive) {
				onPlayerRespawn(newPlayer);
			}
		});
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
			// is measured in SPACING GRID RINGS (spacing = 56 chunks = 896 blocks per ring!), NOT chunks!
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
			ChronicleKeepsMod.LOGGER.info("No chroniclekeeps:canary_civ found within 6 grid rings (~5,400 blocks); keeping vanilla spawn.");
			data.markSkipped();
			return;
		}

		BlockPos locatedPos = located.getFirst();
		int targetX = locatedPos.getX();
		int targetZ = locatedPos.getZ();
		int centerX = locatedPos.getX();
		int centerZ = locatedPos.getZ();
		Integer expectedIndoorY = null;

		// Resolve exact 2x2 QuadSpreadPlacement origin + schematic height so spawn lands dead-center in the Grand Palace Hall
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
			targetX = fullOriginX + HALL_LOCAL_X;
			targetZ = fullOriginZ + HALL_LOCAL_Z;

			// Read exact SchematicPiece maxY from base quadrant StructureStart -> exact originY = maxY - (fullH - 1)
			LevelChunk baseChunk = overworld.getChunk(base.x, base.z);
			StructureStart start = baseChunk.getStartForStructure(canaryHolder.value());
			if (start != null && start.isValid()) {
				int originY = start.getBoundingBox().maxY() - (dims.height() - 1);
				expectedIndoorY = originY + HALL_LOCAL_Y;
			}
		}

		// Force-generate the Grand Palace Hall chunk so SchematicPiece places the quartz floor before verifying footing
		overworld.getChunk(targetX >> 4, targetZ >> 4);
		BlockPos safeSpawn = findSafePalaceHallSpawn(overworld, targetX, targetZ, expectedIndoorY);

		overworld.setDefaultSpawnPos(safeSpawn, SPAWN_YAW);
		data.setCanarySpawn(safeSpawn, centerX, centerZ);

		long elapsed = System.currentTimeMillis() - startMs;
		BlockState floorBlock = overworld.getBlockState(safeSpawn.below());
		ChronicleKeepsMod.LOGGER.info(
			"Anchored new world spawn inside Canary Ring Citadel Palace Grand Hall (chroniclekeeps:canary_civ) at {} (floor={}) in {} ms.",
			safeSpawn.toShortString(),
			floorBlock.getBlock().getDescriptionId(),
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

		teleportIntoPalaceHall(overworld, player, data.spawnPos());
	}

	private static void onPlayerRespawn(ServerPlayer player) {
		MinecraftServer server = player.getServer();
		if (server == null) {
			return;
		}
		ServerLevel overworld = server.overworld();
		if (overworld == null || player.serverLevel() != overworld) {
			return;
		}
		// Keep custom bed / respawn anchor respawns completely untouched
		if (player.getRespawnPosition() != null) {
			return;
		}
		CanarySpawnData data = CanarySpawnData.get(overworld);
		if (!data.hasCanarySpawn()) {
			return;
		}
		teleportIntoPalaceHall(overworld, player, data.spawnPos());
	}

	private static void teleportIntoPalaceHall(ServerLevel overworld, ServerPlayer player, BlockPos anchor) {
		overworld.getChunk(anchor.getX() >> 4, anchor.getZ() >> 4);
		BlockPos safe = findSafePalaceHallSpawn(overworld, anchor.getX(), anchor.getZ(), anchor.getY());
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

	private static BlockPos findSafePalaceHallSpawn(ServerLevel level, int x, int z, Integer expectedY) {
		// 1. Check exact calculated Palace Grand Hall floor Y (and +-3 vertical tolerance)
		if (expectedY != null) {
			for (int dy = 0; dy <= 3; dy++) {
				if (isSafeIndoorStandingPos(level, x, expectedY + dy, z)) {
					return new BlockPos(x, expectedY + dy, z);
				}
				if (dy > 0 && isSafeIndoorStandingPos(level, x, expectedY - dy, z)) {
					return new BlockPos(x, expectedY - dy, z);
				}
			}
		}

		// 2. Fallback: scan vertically for the Palace Grand Hall's quartz_block floor with >= 10 blocks of headroom
		int minY = Math.max(level.getMinBuildHeight() + 2, level.getSeaLevel() + 10);
		int maxY = Math.min(level.getMaxBuildHeight() - 15, level.getSeaLevel() + 140);
		for (int y = minY; y <= maxY; y++) {
			if (level.getBlockState(new BlockPos(x, y - 1, z)).is(Blocks.QUARTZ_BLOCK)
				&& isSafeIndoorStandingPos(level, x, y, z)
				&& hasClearHeadroom(level, x, y, z, 10)) {
				return new BlockPos(x, y, z);
			}
		}

		// 3. Last-resort safe surface fallback
		int fallbackY = Math.max(
			level.getSeaLevel(),
			level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z)
		);
		return new BlockPos(x, fallbackY, z);
	}

	private static boolean isSafeIndoorStandingPos(ServerLevel level, int x, int y, int z) {
		if (y <= level.getMinBuildHeight() + 1 || y >= level.getMaxBuildHeight() - 2) {
			return false;
		}
		BlockPos feetPos = new BlockPos(x, y, z);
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
		return solidFloor && clearFeet && clearHead;
	}

	private static boolean hasClearHeadroom(ServerLevel level, int x, int startY, int z, int blocks) {
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		for (int dy = 0; dy < blocks; dy++) {
			cursor.set(x, startY + dy, z);
			if (!level.getBlockState(cursor).isAir()) {
				return false;
			}
		}
		return true;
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
			data.centerX = tag.contains("CenterX") ? tag.getInt("CenterX") : (data.spawnX + (192 - HALL_LOCAL_X));
			data.centerZ = tag.contains("CenterZ") ? tag.getInt("CenterZ") : (data.spawnZ + (192 - HALL_LOCAL_Z));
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

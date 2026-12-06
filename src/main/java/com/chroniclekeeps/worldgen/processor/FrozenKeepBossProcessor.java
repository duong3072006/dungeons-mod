package com.chroniclekeeps.worldgen.processor;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.IceTigerBossEntity;
import com.chroniclekeeps.registry.ModEntities;
import com.chroniclekeeps.registry.ModStructureProcessors;
import com.chroniclekeeps.worldgen.BossSpawnSavedData;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Custom StructureProcessor bound exclusively to {@code chroniclekeeps:frozen_keep/floor_5_boss}.
 *
 * <p>Guarantees <b>STRICTLY ONE</b> {@link IceTigerBossEntity} per Frozen Keep boss room across multi-chunk
 * placement ({@code room_boss.nbt} is {@code 55x26x55}, spanning up to 16 chunks) via a triple-lock guard:
 * <ol>
 *   <li><b>Strict Chunk BoundingBox Ownership:</b> {@link StructureTemplate#placeInWorld} passes the full unclipped
 *       template block list to every intersecting chunk, so this processor checks
 *       {@code settings.getBoundingBox().isInside(worldMarkerPos)} and spawns ONLY during the single chunk pass
 *       that owns {@code worldMarkerPos}.</li>
 *   <li><b>Atomic Coordinate Deduplication:</b> tracks spawned {@code (dimension, worldMarkerPos)} keys in a
 *       thread-safe set so repeated chunk passes or overlapping placements can never spawn a duplicate.</li>
 *   <li><b>Live Entity Check &amp; Marker Consumption:</b> replaces any live DATA {@code minecraft:structure_block}
 *       marker with {@code minecraft:air} and checks for an existing {@link IceTigerBossEntity} in a 16-block radius
 *       when placing into a live {@link ServerLevel}.</li>
 * </ol>
 * </p>
 */
public final class FrozenKeepBossProcessor extends StructureProcessor {
	public static final FrozenKeepBossProcessor INSTANCE = new FrozenKeepBossProcessor();
	public static final MapCodec<FrozenKeepBossProcessor> CODEC = MapCodec.unit(() -> INSTANCE);

	public static final String MARKER_ICE_TIGER = "boss_spawn:chroniclekeeps:ice_tiger_boss";
	public static final String MARKER_LEGACY    = "boss_spawn:frozen_keep";

	private static final ResourceLocation ROOM_BOSS_TEMPLATE_ID =
		ChronicleKeepsMod.id("dungeon/frozen_keep/room_boss");

	// Verified local coordinates in data/chroniclekeeps/structure/dungeon/frozen_keep/room_boss.nbt (55x26x55)
	private static final BlockPos LOCAL_ARENA_MIN  = new BlockPos(2, 1, 2);
	private static final BlockPos LOCAL_ARENA_MAX  = new BlockPos(52, 23, 52);
	private static final BlockPos LOCAL_REWARD_POS = new BlockPos(27, 3, 49);

	private static final String BOSS_SPAWN_KEY = "chroniclekeeps:ice_tiger_boss";

	private FrozenKeepBossProcessor() {
	}

	@Override
	protected StructureProcessorType<?> getType() {
		return ModStructureProcessors.FROZEN_KEEP_BOSS;
	}

	@Override
	public List<StructureTemplate.StructureBlockInfo> finalizeProcessing(
		ServerLevelAccessor serverLevel,
		BlockPos offset,
		BlockPos pos,
		List<StructureTemplate.StructureBlockInfo> originalBlockInfos,
		List<StructureTemplate.StructureBlockInfo> processedBlockInfos,
		StructurePlaceSettings settings
	) {
		if (processedBlockInfos.isEmpty()) {
			return processedBlockInfos;
		}

		BoundingBox chunkBox = settings.getBoundingBox();

		// Path 1: Direct DATA Structure Block present in processedBlockInfos (non-SinglePoolElement placement)
		for (int i = 0; i < processedBlockInfos.size(); i++) {
			StructureTemplate.StructureBlockInfo info = processedBlockInfos.get(i);
			if (isIceTigerDataMarker(info)) {
				List<StructureTemplate.StructureBlockInfo> result = new ArrayList<>(processedBlockInfos);
				BlockPos worldMarkerPos = info.pos();
				// ALWAYS consume the marker block -> minecraft:air so it can NEVER persist in the world!
				result.set(
					i,
					new StructureTemplate.StructureBlockInfo(worldMarkerPos, Blocks.AIR.defaultBlockState(), null)
				);
				if (chunkBox == null || chunkBox.isInside(worldMarkerPos)) {
					safeSpawnSingleIceTiger(serverLevel, offset, worldMarkerPos, settings);
				}
				return result;
			}
		}

		// Path 2: Jigsaw SinglePoolElement stripped STRUCTURE_BLOCK via BlockIgnoreProcessor.STRUCTURE_BLOCK.
		// Resolve the authoritative DATA marker local pos from room_boss.nbt, transform to world space, and
		// ONLY execute on the SINGLE 16x16 chunk whose clip BoundingBox actually contains worldMarkerPos!
		BlockPos markerLocalPos = resolveTemplateBossMarkerLocalPos(serverLevel);
		if (markerLocalPos == null) {
			return processedBlockInfos;
		}

		BlockPos worldMarkerPos = toWorld(offset, settings, markerLocalPos);

		// CRITICAL LOCK #1: Only the ONE chunk whose BoundingBox contains worldMarkerPos may spawn!
		if (chunkBox != null && !chunkBox.isInside(worldMarkerPos)) {
			return processedBlockInfos;
		}

		// Verify this template call actually belongs to room_boss (pedestal anchor block exists at markerLocalPos.below())
		BlockPos pedestalLocalPos = markerLocalPos.below();
		boolean hasPedestal = false;
		for (StructureTemplate.StructureBlockInfo orig : originalBlockInfos) {
			if (orig.pos().equals(pedestalLocalPos)) {
				hasPedestal = true;
				break;
			}
		}
		if (!hasPedestal) {
			return processedBlockInfos;
		}

		safeSpawnSingleIceTiger(serverLevel, offset, worldMarkerPos, settings);
		return processedBlockInfos;
	}

	@Nullable
	private static BlockPos resolveTemplateBossMarkerLocalPos(ServerLevelAccessor serverLevel) {
		Optional<StructureTemplate> optTemplate = serverLevel.getLevel().getStructureManager().get(ROOM_BOSS_TEMPLATE_ID);
		if (optTemplate.isEmpty()) {
			return null;
		}
		List<StructureTemplate.StructureBlockInfo> structureBlocks = optTemplate.get().filterBlocks(
			BlockPos.ZERO,
			new StructurePlaceSettings(),
			Blocks.STRUCTURE_BLOCK,
			false
		);
		for (StructureTemplate.StructureBlockInfo sb : structureBlocks) {
			if (isIceTigerDataMarker(sb)) {
				return sb.pos();
			}
		}
		return null;
	}

	private static boolean isIceTigerDataMarker(StructureTemplate.StructureBlockInfo info) {
		if (!info.state().is(Blocks.STRUCTURE_BLOCK)) return false;
		CompoundTag nbt = info.nbt();
		if (nbt == null) return false;
		if (!"DATA".equals(nbt.getString("mode"))) return false;
		String metadata = nbt.getString("metadata").trim();
		return MARKER_ICE_TIGER.equals(metadata) || MARKER_LEGACY.equals(metadata);
	}

	private static void safeSpawnSingleIceTiger(
		ServerLevelAccessor serverLevel,
		BlockPos offset,
		BlockPos worldMarkerPos,
		StructurePlaceSettings settings
	) {
		// CRITICAL LOCK #2: Live-level entity proximity check (handles re-placement via /place commands)
		if (serverLevel instanceof ServerLevel liveLevel) {
			AABB checkBox = new AABB(worldMarkerPos).inflate(16.0);
			if (!liveLevel.getEntitiesOfClass(IceTigerBossEntity.class, checkBox).isEmpty()) {
				serverLevel.setBlock(worldMarkerPos, Blocks.AIR.defaultBlockState(), 2);
				return;
			}
		}

		// CRITICAL LOCK #3: Persistent disk-backed atomic WasSpawned=1b claim (survives restarts & chunk reloads!)
		if (!BossSpawnSavedData.tryClaim(serverLevel, BOSS_SPAWN_KEY, worldMarkerPos)) {
			serverLevel.setBlock(worldMarkerPos, Blocks.AIR.defaultBlockState(), 2);
			return;
		}

		try {
			spawnConfiguredIceTiger(serverLevel, offset, worldMarkerPos, settings);
		} catch (Exception e) {
			BossSpawnSavedData.releaseClaim(serverLevel, BOSS_SPAWN_KEY, worldMarkerPos);
			ChronicleKeepsMod.LOGGER.error(
				"Failed to spawn chroniclekeeps:ice_tiger_boss in Frozen Keep boss room at {}",
				worldMarkerPos,
				e
			);
		}
	}

	private static void spawnConfiguredIceTiger(
		ServerLevelAccessor serverLevel,
		BlockPos offset,
		BlockPos worldMarkerPos,
		StructurePlaceSettings settings
	) {
		// Ensure the marker coordinate itself is clean air (clears underground stone/deepslate left when
		// SinglePoolElement's BlockIgnoreProcessor.STRUCTURE_BLOCK skips the DATA structure_block)
		serverLevel.setBlock(worldMarkerPos, Blocks.AIR.defaultBlockState(), 2);

		IceTigerBossEntity boss = ModEntities.ICE_TIGER_BOSS.create(serverLevel.getLevel());
		if (boss == null) {
			return;
		}

		BlockPos cornerA = toWorld(offset, settings, LOCAL_ARENA_MIN);
		BlockPos cornerB = toWorld(offset, settings, LOCAL_ARENA_MAX);
		BlockPos arenaMin = new BlockPos(
			Math.min(cornerA.getX(), cornerB.getX()),
			Math.min(cornerA.getY(), cornerB.getY()),
			Math.min(cornerA.getZ(), cornerB.getZ())
		);
		BlockPos arenaMax = new BlockPos(
			Math.max(cornerA.getX(), cornerB.getX()),
			Math.max(cornerA.getY(), cornerB.getY()),
			Math.max(cornerA.getZ(), cornerB.getZ())
		);

		// 33-block arched entrance doorway at local z=1 (inner packed_ice wall) and z=0 (outer barrier)
		List<BlockPos> gateInner = new ArrayList<>(33);
		List<BlockPos> gateOuter = new ArrayList<>(33);
		for (int x = 25; x <= 29; x++) {
			for (int y = 10; y <= 15; y++) {
				gateInner.add(toWorld(offset, settings, new BlockPos(x, y, 1)));
				gateOuter.add(toWorld(offset, settings, new BlockPos(x, y, 0)));
			}
		}
		for (int x = 26; x <= 28; x++) {
			gateInner.add(toWorld(offset, settings, new BlockPos(x, 16, 1)));
			gateOuter.add(toWorld(offset, settings, new BlockPos(x, 16, 0)));
		}

		BlockPos rewardPos = toWorld(offset, settings, LOCAL_REWARD_POS);
		Direction facingEntrance = settings.getRotation().rotate(settings.getMirror().mirror(Direction.NORTH));
		float spawnYaw = facingEntrance.toYRot();

		boss.moveTo(
			worldMarkerPos.getX() + 0.5,
			worldMarkerPos.getY(),
			worldMarkerPos.getZ() + 0.5,
			spawnYaw,
			0.0f
		);
		boss.setYHeadRot(spawnYaw);
		boss.setYBodyRot(spawnYaw);
		boss.configureFrozenKeepArena(
			worldMarkerPos,
			arenaMin,
			arenaMax,
			gateInner,
			gateOuter,
			rewardPos,
			facingEntrance
		);
		boss.setPersistenceRequired();
		boss.markStructureSpawned();
		boss.finalizeSpawn(
			serverLevel,
			serverLevel.getCurrentDifficultyAt(worldMarkerPos),
			MobSpawnType.STRUCTURE,
			null
		);

		serverLevel.addFreshEntityWithPassengers(boss);
		ChronicleKeepsMod.LOGGER.info(
			"FrozenKeepBossProcessor spawned SINGLE chroniclekeeps:ice_tiger_boss at {} (arena {}..{}, reward {}, gates={})",
			worldMarkerPos,
			arenaMin,
			arenaMax,
			rewardPos,
			gateInner.size()
		);
	}

	private static BlockPos toWorld(BlockPos offset, StructurePlaceSettings settings, BlockPos localPos) {
		return StructureTemplate.calculateRelativePosition(settings, localPos).offset(offset);
	}
}

package com.chroniclekeeps.worldgen.processor;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.SwampBogWardenEntity;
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
 * Custom StructureProcessor bound exclusively to {@code chroniclekeeps:swamp_sanctum/floor_5_boss}.
 *
 * <p>Guarantees <b>STRICTLY ONE</b> {@link SwampBogWardenEntity} per Swamp Sanctum boss chamber across
 * multi-chunk structure placement ({@code room_boss.nbt} is {@code 55x26x55}) using atomic chunk bounding-box
 * ownership, live entity deduplication, and disk-persisted {@link BossSpawnSavedData} claim.</p>
 */
public final class SwampSanctumBossProcessor extends StructureProcessor {
	public static final SwampSanctumBossProcessor INSTANCE = new SwampSanctumBossProcessor();
	public static final MapCodec<SwampSanctumBossProcessor> CODEC = MapCodec.unit(() -> INSTANCE);

	public static final String MARKER_SWAMP_WARDEN = "boss_spawn:chroniclekeeps:swamp_bog_warden";
	public static final String MARKER_LEGACY       = "boss_spawn:swamp_sanctum";

	private static final ResourceLocation ROOM_BOSS_TEMPLATE_ID =
		ChronicleKeepsMod.id("dungeon/swamp_sanctum/room_boss");

	// Verified local coordinates in data/chroniclekeeps/structure/dungeon/swamp_sanctum/room_boss.nbt (55x26x55)
	private static final BlockPos LOCAL_ARENA_MIN  = new BlockPos(2, 1, 2);
	private static final BlockPos LOCAL_ARENA_MAX  = new BlockPos(52, 23, 52);
	private static final BlockPos LOCAL_REWARD_POS = new BlockPos(27, 3, 49);

	private static final String BOSS_SPAWN_KEY = "chroniclekeeps:swamp_bog_warden";

	private SwampSanctumBossProcessor() {
	}

	@Override
	protected StructureProcessorType<?> getType() {
		return ModStructureProcessors.SWAMP_SANCTUM_BOSS;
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

		// Path 1: Direct DATA Structure Block in processedBlockInfos
		for (int i = 0; i < processedBlockInfos.size(); i++) {
			StructureTemplate.StructureBlockInfo info = processedBlockInfos.get(i);
			if (isSwampWardenDataMarker(info)) {
				List<StructureTemplate.StructureBlockInfo> result = new ArrayList<>(processedBlockInfos);
				BlockPos worldMarkerPos = info.pos();
				result.set(
					i,
					new StructureTemplate.StructureBlockInfo(worldMarkerPos, Blocks.AIR.defaultBlockState(), null)
				);
				if (chunkBox == null || chunkBox.isInside(worldMarkerPos)) {
					safeSpawnSingleSwampWarden(serverLevel, offset, worldMarkerPos, settings);
				}
				return result;
			}
		}

		// Path 2: Jigsaw SinglePoolElement stripped STRUCTURE_BLOCK via BlockIgnoreProcessor.STRUCTURE_BLOCK
		BlockPos markerLocalPos = resolveTemplateBossMarkerLocalPos(serverLevel);
		if (markerLocalPos == null) {
			return processedBlockInfos;
		}

		BlockPos worldMarkerPos = toWorld(offset, settings, markerLocalPos);
		if (chunkBox != null && !chunkBox.isInside(worldMarkerPos)) {
			return processedBlockInfos;
		}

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

		safeSpawnSingleSwampWarden(serverLevel, offset, worldMarkerPos, settings);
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
			if (isSwampWardenDataMarker(sb)) {
				return sb.pos();
			}
		}
		return null;
	}

	private static boolean isSwampWardenDataMarker(StructureTemplate.StructureBlockInfo info) {
		if (!info.state().is(Blocks.STRUCTURE_BLOCK)) return false;
		CompoundTag nbt = info.nbt();
		if (nbt == null) return false;
		if (!"DATA".equals(nbt.getString("mode"))) return false;
		String metadata = nbt.getString("metadata").trim();
		return MARKER_SWAMP_WARDEN.equals(metadata) || MARKER_LEGACY.equals(metadata);
	}

	private static void safeSpawnSingleSwampWarden(
		ServerLevelAccessor serverLevel,
		BlockPos offset,
		BlockPos worldMarkerPos,
		StructurePlaceSettings settings
	) {
		if (serverLevel instanceof ServerLevel liveLevel) {
			AABB checkBox = new AABB(worldMarkerPos).inflate(16.0);
			if (!liveLevel.getEntitiesOfClass(SwampBogWardenEntity.class, checkBox).isEmpty()) {
				serverLevel.setBlock(worldMarkerPos, Blocks.AIR.defaultBlockState(), 2);
				return;
			}
		}

		if (!BossSpawnSavedData.tryClaim(serverLevel, BOSS_SPAWN_KEY, worldMarkerPos)) {
			serverLevel.setBlock(worldMarkerPos, Blocks.AIR.defaultBlockState(), 2);
			return;
		}

		try {
			spawnConfiguredSwampWarden(serverLevel, offset, worldMarkerPos, settings);
		} catch (Exception e) {
			BossSpawnSavedData.releaseClaim(serverLevel, BOSS_SPAWN_KEY, worldMarkerPos);
			ChronicleKeepsMod.LOGGER.error(
				"Failed to spawn chroniclekeeps:swamp_bog_warden in Swamp Sanctum boss room at {}",
				worldMarkerPos,
				e
			);
		}
	}

	private static void spawnConfiguredSwampWarden(
		ServerLevelAccessor serverLevel,
		BlockPos offset,
		BlockPos worldMarkerPos,
		StructurePlaceSettings settings
	) {
		serverLevel.setBlock(worldMarkerPos, Blocks.AIR.defaultBlockState(), 2);

		SwampBogWardenEntity boss = ModEntities.SWAMP_BOG_WARDEN.create(serverLevel.getLevel());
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

		// 35-block entrance doorway at local z=1 (inner mangrove_roots + vines) and z=0 (outer barrier), x=25..29, y=10..16
		List<BlockPos> gateInner = new ArrayList<>(35);
		List<BlockPos> gateOuter = new ArrayList<>(35);
		for (int x = 25; x <= 29; x++) {
			for (int y = 10; y <= 16; y++) {
				gateInner.add(toWorld(offset, settings, new BlockPos(x, y, 1)));
				gateOuter.add(toWorld(offset, settings, new BlockPos(x, y, 0)));
			}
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
		boss.configureSwampSanctumArena(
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
			"SwampSanctumBossProcessor spawned SINGLE chroniclekeeps:swamp_bog_warden at {} (arena {}..{}, reward {}, gates={})",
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


package com.chroniclekeeps.worldgen.processor;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.CloudspireWyvernEntity;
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
import net.minecraft.world.level.block.state.BlockState;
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
 * Custom StructureProcessor bound exclusively to {@code chroniclekeeps:sky_citadel/floor_5_boss}.
 * Guarantees <b>STRICTLY ONE</b> {@link CloudspireWyvernEntity} per Sky Citadel boss hall
 * ({@code room_boss.nbt} {@code 55x26x55}) by replacing the DATA marker at {@code (27, 2, 29)}
 * ({@code boss_spawn:sky_citadel}) with air, claiming via {@link BossSpawnSavedData}, and configuring
 * the verified 33-cell doorway seal ({@code x=25..29, y=2..8}), 6 flanking chest seals, and Sovereign Reward Pedestal.
 */
public final class SkyCitadelBossProcessor extends StructureProcessor {
	public static final SkyCitadelBossProcessor INSTANCE = new SkyCitadelBossProcessor();
	public static final MapCodec<SkyCitadelBossProcessor> CODEC = MapCodec.unit(() -> INSTANCE);

	public static final String MARKER_WYVERN  = "boss_spawn:chroniclekeeps:cloudspire_wyvern";
	public static final String MARKER_CITADEL = "boss_spawn:sky_citadel";

	private static final ResourceLocation ROOM_BOSS_TEMPLATE_ID =
		ChronicleKeepsMod.id("dungeon/sky_citadel/room_boss");

	// Verified local coordinates in data/chroniclekeeps/structure/dungeon/sky_citadel/room_boss.nbt (55x26x55)
	private static final BlockPos LOCAL_ARENA_MIN  = new BlockPos(2, 1, 2);
	private static final BlockPos LOCAL_ARENA_MAX  = new BlockPos(52, 24, 52);
	private static final BlockPos LOCAL_REWARD_POS = new BlockPos(27, 3, 49);
	private static final int[] FLANKING_CHEST_XS   = {21, 23, 25, 29, 31, 33};

	private static final String BOSS_SPAWN_KEY = "chroniclekeeps:cloudspire_wyvern";

	private SkyCitadelBossProcessor() {
	}

	@Override
	protected StructureProcessorType<?> getType() {
		return ModStructureProcessors.SKY_CITADEL_BOSS;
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

		// Path 1: Direct DATA Structure Block present in processedBlockInfos
		for (int i = 0; i < processedBlockInfos.size(); i++) {
			StructureTemplate.StructureBlockInfo info = processedBlockInfos.get(i);
			if (isWyvernDataMarker(info)) {
				List<StructureTemplate.StructureBlockInfo> result = new ArrayList<>(processedBlockInfos);
				BlockPos worldMarkerPos = info.pos();
				result.set(
					i,
					new StructureTemplate.StructureBlockInfo(worldMarkerPos, Blocks.AIR.defaultBlockState(), null)
				);
				if (chunkBox == null || chunkBox.isInside(worldMarkerPos)) {
					safeSpawnSingleWyvern(serverLevel, offset, worldMarkerPos, settings);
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

		BlockPos floorLocalPos = markerLocalPos.below();
		boolean hasFloor = false;
		for (StructureTemplate.StructureBlockInfo orig : originalBlockInfos) {
			if (orig.pos().equals(floorLocalPos)) {
				hasFloor = true;
				break;
			}
		}
		if (!hasFloor) {
			return processedBlockInfos;
		}

		safeSpawnSingleWyvern(serverLevel, offset, worldMarkerPos, settings);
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
			if (isWyvernDataMarker(sb)) {
				return sb.pos();
			}
		}
		return null;
	}

	private static boolean isWyvernDataMarker(StructureTemplate.StructureBlockInfo info) {
		if (!info.state().is(Blocks.STRUCTURE_BLOCK)) return false;
		CompoundTag nbt = info.nbt();
		if (nbt == null) return false;
		if (!"DATA".equals(nbt.getString("mode"))) return false;
		String metadata = nbt.getString("metadata").trim();
		return MARKER_WYVERN.equals(metadata) || MARKER_CITADEL.equals(metadata);
	}

	private static void safeSpawnSingleWyvern(
		ServerLevelAccessor serverLevel,
		BlockPos offset,
		BlockPos worldMarkerPos,
		StructurePlaceSettings settings
	) {
		BlockState air = Blocks.AIR.defaultBlockState();

		if (serverLevel instanceof ServerLevel liveLevel) {
			AABB checkBox = new AABB(worldMarkerPos).inflate(18.0);
			if (!liveLevel.getEntitiesOfClass(CloudspireWyvernEntity.class, checkBox).isEmpty()) {
				serverLevel.setBlock(worldMarkerPos, air, 2);
				return;
			}
		}

		if (!BossSpawnSavedData.tryClaim(serverLevel, BOSS_SPAWN_KEY, worldMarkerPos)) {
			serverLevel.setBlock(worldMarkerPos, air, 2);
			return;
		}

		try {
			spawnConfiguredWyvern(serverLevel, offset, worldMarkerPos, air, settings);
		} catch (Exception e) {
			BossSpawnSavedData.releaseClaim(serverLevel, BOSS_SPAWN_KEY, worldMarkerPos);
			ChronicleKeepsMod.LOGGER.error(
				"Failed to spawn chroniclekeeps:cloudspire_wyvern in Sky Citadel boss chamber at {}",
				worldMarkerPos,
				e
			);
		}
	}

	private static void spawnConfiguredWyvern(
		ServerLevelAccessor serverLevel,
		BlockPos offset,
		BlockPos worldMarkerPos,
		BlockState replacement,
		StructurePlaceSettings settings
	) {
		serverLevel.setBlock(worldMarkerPos, replacement, 2);

		CloudspireWyvernEntity boss = ModEntities.CLOUDSPIRE_WYVERN.create(serverLevel.getLevel());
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

		// Verified 33 open doorway cells at local z=1 & z=0, x=25..29, y=2..8, excluding arch corners (25,8) & (29,8)
		List<BlockPos> gateInner = new ArrayList<>(33);
		List<BlockPos> gateOuter = new ArrayList<>(33);
		for (int x = 25; x <= 29; x++) {
			for (int y = 2; y <= 8; y++) {
				if (y == 8 && (x == 25 || x == 29)) {
					continue;
				}
				gateInner.add(toWorld(offset, settings, new BlockPos(x, y, 1)));
				gateOuter.add(toWorld(offset, settings, new BlockPos(x, y, 0)));
			}
		}

		List<BlockPos> chestSeals = new ArrayList<>(FLANKING_CHEST_XS.length);
		for (int cx : FLANKING_CHEST_XS) {
			chestSeals.add(toWorld(offset, settings, new BlockPos(cx, 4, 49)));
		}

		BlockPos rewardPos = toWorld(offset, settings, LOCAL_REWARD_POS);
		Direction facingEntrance = settings.getRotation().rotate(settings.getMirror().mirror(Direction.NORTH));
		float spawnYaw = facingEntrance.toYRot();

		boss.moveTo(
			worldMarkerPos.getX() + 0.5,
			worldMarkerPos.getY() + 1.8,
			worldMarkerPos.getZ() + 0.5,
			spawnYaw,
			0.0f
		);
		boss.setYHeadRot(spawnYaw);
		boss.setYBodyRot(spawnYaw);
		boss.configureSkyCitadelArena(
			worldMarkerPos,
			arenaMin,
			arenaMax,
			gateInner,
			gateOuter,
			chestSeals,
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
			"SkyCitadelBossProcessor spawned SINGLE chroniclekeeps:cloudspire_wyvern at {} (arena {}..{}, reward {}, gates={}, seals={})",
			worldMarkerPos, arenaMin, arenaMax, rewardPos, gateInner.size(), chestSeals.size()
		);
	}

	private static BlockPos toWorld(BlockPos offset, StructurePlaceSettings settings, BlockPos localPos) {
		return StructureTemplate.calculateRelativePosition(settings, localPos).offset(offset);
	}
}

package com.chroniclekeeps.worldgen.processor;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.WarpedVoidMantisEntity;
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
 * Custom StructureProcessor bound exclusively to {@code chroniclekeeps:warped_sanctuary/floor_5_boss}.
 * Guarantees <b>STRICTLY ONE</b> {@link WarpedVoidMantisEntity} per Warped Sanctuary boss chamber
 * ({@code room_boss.nbt}, {@code 51x24x51}) by replacing the DATA marker at {@code (25, 2, 25)}
 * ({@code boss_spawn:warped_sanctuary}) with air, claiming via {@link BossSpawnSavedData}, and configuring
 * the verified 35-cell doorway seal ({@code x=23..27, y=2..8, z=0..1}) and 6 vault chest seals ({@code z=46, y=4}).
 */
public final class WarpedSanctuaryBossProcessor extends StructureProcessor {
	public static final WarpedSanctuaryBossProcessor INSTANCE = new WarpedSanctuaryBossProcessor();
	public static final MapCodec<WarpedSanctuaryBossProcessor> CODEC = MapCodec.unit(() -> INSTANCE);

	public static final String MARKER_MANTIS    = "boss_spawn:chroniclekeeps:warped_void_mantis";
	public static final String MARKER_SANCTUARY = "boss_spawn:warped_sanctuary";

	private static final ResourceLocation ROOM_BOSS_TEMPLATE_ID =
		ChronicleKeepsMod.id("dungeon/warped_sanctuary/room_boss");

	// Verified local coordinates in data/chroniclekeeps/structure/dungeon/warped_sanctuary/room_boss.nbt (51x24x51)
	private static final BlockPos LOCAL_SPAWN_POS = new BlockPos(25, 2, 25);
	private static final BlockPos LOCAL_ARENA_MIN = new BlockPos(2, 1, 2);
	private static final BlockPos LOCAL_ARENA_MAX = new BlockPos(48, 22, 48);
	private static final int[] VAULT_CHEST_XS     = {19, 21, 23, 27, 29, 31};

	private static final String BOSS_SPAWN_KEY = "chroniclekeeps:warped_void_mantis";

	private WarpedSanctuaryBossProcessor() {
	}

	@Override
	protected StructureProcessorType<?> getType() {
		return ModStructureProcessors.WARPED_SANCTUARY_BOSS;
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
			if (isSanctuaryBossDataMarker(info)) {
				List<StructureTemplate.StructureBlockInfo> result = new ArrayList<>(processedBlockInfos);
				BlockPos worldMarkerPos = info.pos();
				result.set(
					i,
					new StructureTemplate.StructureBlockInfo(worldMarkerPos, Blocks.AIR.defaultBlockState(), null)
				);
				if (chunkBox == null || chunkBox.isInside(worldMarkerPos)) {
					safeSpawnSingleMantis(serverLevel, offset, worldMarkerPos, settings);
				}
				return result;
			}
		}

		// Path 2: Jigsaw SinglePoolElement stripped STRUCTURE_BLOCK via BlockIgnoreProcessor.STRUCTURE_BLOCK
		BlockPos markerLocalPos = resolveTemplateBossMarkerLocalPos(serverLevel);
		if (markerLocalPos == null) {
			markerLocalPos = LOCAL_SPAWN_POS;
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

		safeSpawnSingleMantis(serverLevel, offset, worldMarkerPos, settings);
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
			if (isSanctuaryBossDataMarker(sb)) {
				return sb.pos();
			}
		}
		return null;
	}

	private static boolean isSanctuaryBossDataMarker(StructureTemplate.StructureBlockInfo info) {
		if (!info.state().is(Blocks.STRUCTURE_BLOCK)) return false;
		CompoundTag nbt = info.nbt();
		if (nbt == null) return false;
		if (!"DATA".equals(nbt.getString("mode"))) return false;
		String metadata = nbt.getString("metadata").trim();
		return MARKER_MANTIS.equals(metadata) || MARKER_SANCTUARY.equals(metadata);
	}

	private static void safeSpawnSingleMantis(
		ServerLevelAccessor serverLevel,
		BlockPos offset,
		BlockPos worldMarkerPos,
		StructurePlaceSettings settings
	) {
		if (serverLevel instanceof ServerLevel liveLevel) {
			AABB checkBox = new AABB(worldMarkerPos).inflate(18.0);
			if (!liveLevel.getEntitiesOfClass(WarpedVoidMantisEntity.class, checkBox).isEmpty()) {
				serverLevel.setBlock(worldMarkerPos, Blocks.AIR.defaultBlockState(), 2);
				return;
			}
		}

		if (!BossSpawnSavedData.tryClaim(serverLevel, BOSS_SPAWN_KEY, worldMarkerPos)) {
			serverLevel.setBlock(worldMarkerPos, Blocks.AIR.defaultBlockState(), 2);
			return;
		}

		try {
			spawnConfiguredMantis(serverLevel, offset, worldMarkerPos, settings);
		} catch (Exception e) {
			BossSpawnSavedData.releaseClaim(serverLevel, BOSS_SPAWN_KEY, worldMarkerPos);
			ChronicleKeepsMod.LOGGER.error(
				"Failed to spawn chroniclekeeps:warped_void_mantis in Warped Sanctuary boss chamber at {}",
				worldMarkerPos,
				e
			);
		}
	}

	private static void spawnConfiguredMantis(
		ServerLevelAccessor serverLevel,
		BlockPos offset,
		BlockPos worldMarkerPos,
		StructurePlaceSettings settings
	) {
		serverLevel.setBlock(worldMarkerPos, Blocks.AIR.defaultBlockState(), 2);
		serverLevel.setBlock(worldMarkerPos.above(), Blocks.AIR.defaultBlockState(), 2);

		WarpedVoidMantisEntity boss = ModEntities.WARPED_VOID_MANTIS.create(serverLevel.getLevel());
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

		// Verified 35 open rectangular doorway cells at local z=1 & z=0, x=23..27, y=2..8
		List<BlockPos> gateInner = new ArrayList<>(35);
		List<BlockPos> gateOuter = new ArrayList<>(35);
		for (int x = 23; x <= 27; x++) {
			for (int y = 2; y <= 8; y++) {
				gateInner.add(toWorld(offset, settings, new BlockPos(x, y, 1)));
				gateOuter.add(toWorld(offset, settings, new BlockPos(x, y, 0)));
			}
		}

		// 6 Warped Sanctuary vault chests at (19|21|23|27|29|31, 3, 46) -> seal directly above at y=4
		List<BlockPos> chestSeals = new ArrayList<>(VAULT_CHEST_XS.length);
		for (int cx : VAULT_CHEST_XS) {
			chestSeals.add(toWorld(offset, settings, new BlockPos(cx, 4, 46)));
		}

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
		boss.configureSanctuaryArena(worldMarkerPos, arenaMin, arenaMax, gateInner, gateOuter, chestSeals);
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
			"WarpedSanctuaryBossProcessor spawned SINGLE chroniclekeeps:warped_void_mantis at {} (arena {}..{}, gates={}, chests={})",
			worldMarkerPos, arenaMin, arenaMax, gateInner.size(), chestSeals.size()
		);
	}

	private static BlockPos toWorld(BlockPos offset, StructurePlaceSettings settings, BlockPos localPos) {
		return StructureTemplate.calculateRelativePosition(settings, localPos).offset(offset);
	}
}


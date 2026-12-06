package com.chroniclekeeps.worldgen.processor;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.AnubisExecutionerEntity;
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
 * Custom StructureProcessor bound exclusively to {@code chroniclekeeps:desert_tomb/floor_5_boss}.
 *
 * <p>Guarantees <b>STRICTLY ONE</b> {@link AnubisExecutionerEntity} per Desert Tomb boss sanctum across
 * multi-chunk structure placement ({@code room_boss.nbt} is {@code 55x26x55}) by consuming the DATA Structure
 * Marker atomically into {@code minecraft:air} in the exact same tick, claiming the spawn atomically via
 * {@link BossSpawnSavedData}, and configuring the 33-block golden-cyan tomb doorway seal + 6-chest vault seals
 * + Sovereign Reward Chest pedestal.</p>
 */
public final class DesertTombBossProcessor extends StructureProcessor {
	public static final DesertTombBossProcessor INSTANCE = new DesertTombBossProcessor();
	public static final MapCodec<DesertTombBossProcessor> CODEC = MapCodec.unit(() -> INSTANCE);

	public static final String MARKER_ANUBIS = "boss_spawn:chroniclekeeps:anubis_executioner";
	public static final String MARKER_LEGACY = "boss_spawn:desert_tomb";

	private static final ResourceLocation ROOM_BOSS_TEMPLATE_ID =
		ChronicleKeepsMod.id("dungeon/desert_tomb/room_boss");

	// Verified local coordinates in data/chroniclekeeps/structure/dungeon/desert_tomb/room_boss.nbt (55x26x55)
	private static final BlockPos LOCAL_ARENA_MIN  = new BlockPos(2, 1, 2);
	private static final BlockPos LOCAL_ARENA_MAX  = new BlockPos(52, 23, 52);
	private static final BlockPos LOCAL_REWARD_POS = new BlockPos(27, 3, 49);
	private static final int[] FLANKING_CHEST_XS   = {21, 23, 25, 29, 31, 33};

	private static final String BOSS_SPAWN_KEY = "chroniclekeeps:anubis_executioner";

	private DesertTombBossProcessor() {
	}

	@Override
	protected StructureProcessorType<?> getType() {
		return ModStructureProcessors.DESERT_TOMB_BOSS;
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
			if (isAnubisDataMarker(info)) {
				List<StructureTemplate.StructureBlockInfo> result = new ArrayList<>(processedBlockInfos);
				BlockPos worldMarkerPos = info.pos();
				result.set(
					i,
					new StructureTemplate.StructureBlockInfo(worldMarkerPos, Blocks.AIR.defaultBlockState(), null)
				);
				if (chunkBox == null || chunkBox.isInside(worldMarkerPos)) {
					safeSpawnSingleAnubis(serverLevel, offset, worldMarkerPos, settings);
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

		safeSpawnSingleAnubis(serverLevel, offset, worldMarkerPos, settings);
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
			if (isAnubisDataMarker(sb)) {
				return sb.pos();
			}
		}
		return null;
	}

	private static boolean isAnubisDataMarker(StructureTemplate.StructureBlockInfo info) {
		if (!info.state().is(Blocks.STRUCTURE_BLOCK)) return false;
		CompoundTag nbt = info.nbt();
		if (nbt == null) return false;
		if (!"DATA".equals(nbt.getString("mode"))) return false;
		String metadata = nbt.getString("metadata").trim();
		return MARKER_ANUBIS.equals(metadata) || MARKER_LEGACY.equals(metadata);
	}

	private static void safeSpawnSingleAnubis(
		ServerLevelAccessor serverLevel,
		BlockPos offset,
		BlockPos worldMarkerPos,
		StructurePlaceSettings settings
	) {
		BlockState air = Blocks.AIR.defaultBlockState();

		if (serverLevel instanceof ServerLevel liveLevel) {
			AABB checkBox = new AABB(worldMarkerPos).inflate(16.0);
			if (!liveLevel.getEntitiesOfClass(AnubisExecutionerEntity.class, checkBox).isEmpty()) {
				serverLevel.setBlock(worldMarkerPos, air, 2);
				return;
			}
		}

		if (!BossSpawnSavedData.tryClaim(serverLevel, BOSS_SPAWN_KEY, worldMarkerPos)) {
			serverLevel.setBlock(worldMarkerPos, air, 2);
			return;
		}

		try {
			spawnConfiguredAnubis(serverLevel, offset, worldMarkerPos, air, settings);
		} catch (Exception e) {
			BossSpawnSavedData.releaseClaim(serverLevel, BOSS_SPAWN_KEY, worldMarkerPos);
			ChronicleKeepsMod.LOGGER.error(
				"Failed to spawn chroniclekeeps:anubis_executioner in Desert Tomb boss chamber at {}",
				worldMarkerPos,
				e
			);
		}
	}

	private static void spawnConfiguredAnubis(
		ServerLevelAccessor serverLevel,
		BlockPos offset,
		BlockPos worldMarkerPos,
		BlockState replacement,
		StructurePlaceSettings settings
	) {
		serverLevel.setBlock(worldMarkerPos, replacement, 2);

		AnubisExecutionerEntity boss = ModEntities.ANUBIS_EXECUTIONER.create(serverLevel.getLevel());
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

		// Verified 33 open doorway cells at local z=1 (inner gold-cyan tomb barrier) & z=0 (outer barrier),
		// x=25..29, y=10..16, excluding the 2 solid sandstone stair arch corners (25, 16) and (29, 16)!
		List<BlockPos> gateInner = new ArrayList<>(33);
		List<BlockPos> gateOuter = new ArrayList<>(33);
		for (int x = 25; x <= 29; x++) {
			for (int y = 10; y <= 16; y++) {
				if (y == 16 && (x == 25 || x == 29)) {
					continue;
				}
				gateInner.add(toWorld(offset, settings, new BlockPos(x, y, 1)));
				gateOuter.add(toWorld(offset, settings, new BlockPos(x, y, 0)));
			}
		}

		// Overhead golden tomb seal blocks above the 6 flanking treasure chests at local (x, 4, 49)
		List<BlockPos> chestSeals = new ArrayList<>(FLANKING_CHEST_XS.length);
		for (int cx : FLANKING_CHEST_XS) {
			chestSeals.add(toWorld(offset, settings, new BlockPos(cx, 4, 49)));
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
		boss.configureDesertTombArena(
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
			"DesertTombBossProcessor spawned SINGLE chroniclekeeps:anubis_executioner at {} (arena {}..{}, reward {}, gates={}, seals={})",
			worldMarkerPos,
			arenaMin,
			arenaMax,
			rewardPos,
			gateInner.size(),
			chestSeals.size()
		);
	}

	private static BlockPos toWorld(BlockPos offset, StructurePlaceSettings settings, BlockPos localPos) {
		return StructureTemplate.calculateRelativePosition(settings, localPos).offset(offset);
	}
}


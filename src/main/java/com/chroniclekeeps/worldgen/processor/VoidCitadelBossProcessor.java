package com.chroniclekeeps.worldgen.processor;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.VoidLeviathanRayEntity;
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
 * Custom StructureProcessor bound exclusively to {@code chroniclekeeps:void_citadel/floor_5_boss}.
 * Guarantees <b>STRICTLY ONE</b> {@link VoidLeviathanRayEntity} per Void Citadel boss chamber
 * ({@code room_boss.nbt}, {@code 55x26x55}) by replacing the DATA marker at {@code (27, 2, 29)}
 * ({@code boss_spawn:void_citadel}) with air, claiming via {@link BossSpawnSavedData}, and configuring
 * the verified 33-cell arched doorway seal ({@code x=25..29, y=2..7} + {@code x=26..28, y=8}, {@code z=0..1})
 * and 6 vault chest seals ({@code x=21|23|25|29|31|33, y=4, z=49}).
 */
public final class VoidCitadelBossProcessor extends StructureProcessor {
	public static final VoidCitadelBossProcessor INSTANCE = new VoidCitadelBossProcessor();
	public static final MapCodec<VoidCitadelBossProcessor> CODEC = MapCodec.unit(() -> INSTANCE);

	public static final String MARKER_LEVIATHAN    = "boss_spawn:chroniclekeeps:void_leviathan_ray";
	public static final String MARKER_VOID_CITADEL = "boss_spawn:void_citadel";

	private static final ResourceLocation ROOM_BOSS_TEMPLATE_ID =
		ChronicleKeepsMod.id("dungeon/void_citadel/room_boss");

	// Verified local coordinates in data/chroniclekeeps/structure/dungeon/void_citadel/room_boss.nbt (55x26x55)
	private static final BlockPos LOCAL_SPAWN_POS = new BlockPos(27, 2, 29);
	private static final BlockPos LOCAL_ARENA_MIN = new BlockPos(3, 1, 2);
	private static final BlockPos LOCAL_ARENA_MAX = new BlockPos(51, 22, 51);
	private static final int[] VAULT_CHEST_XS     = {21, 23, 25, 29, 31, 33};

	private static final String BOSS_SPAWN_KEY = "chroniclekeeps:void_leviathan_ray";

	private VoidCitadelBossProcessor() {
	}

	@Override
	protected StructureProcessorType<?> getType() {
		return ModStructureProcessors.VOID_CITADEL_BOSS;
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
			if (isVoidCitadelBossDataMarker(info)) {
				List<StructureTemplate.StructureBlockInfo> result = new ArrayList<>(processedBlockInfos);
				BlockPos worldMarkerPos = info.pos();
				result.set(
					i,
					new StructureTemplate.StructureBlockInfo(worldMarkerPos, Blocks.AIR.defaultBlockState(), null)
				);
				if (chunkBox == null || chunkBox.isInside(worldMarkerPos)) {
					safeSpawnSingleLeviathan(serverLevel, offset, worldMarkerPos, settings);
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

		safeSpawnSingleLeviathan(serverLevel, offset, worldMarkerPos, settings);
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
			if (isVoidCitadelBossDataMarker(sb)) {
				return sb.pos();
			}
		}
		return null;
	}

	private static boolean isVoidCitadelBossDataMarker(StructureTemplate.StructureBlockInfo info) {
		if (!info.state().is(Blocks.STRUCTURE_BLOCK)) return false;
		CompoundTag nbt = info.nbt();
		if (nbt == null) return false;
		if (!"DATA".equals(nbt.getString("mode"))) return false;
		String metadata = nbt.getString("metadata").trim();
		return MARKER_LEVIATHAN.equals(metadata) || MARKER_VOID_CITADEL.equals(metadata);
	}

	private static void safeSpawnSingleLeviathan(
		ServerLevelAccessor serverLevel,
		BlockPos offset,
		BlockPos worldMarkerPos,
		StructurePlaceSettings settings
	) {
		if (serverLevel instanceof ServerLevel liveLevel) {
			AABB checkBox = new AABB(worldMarkerPos).inflate(22.0);
			if (!liveLevel.getEntitiesOfClass(VoidLeviathanRayEntity.class, checkBox).isEmpty()) {
				serverLevel.setBlock(worldMarkerPos, Blocks.AIR.defaultBlockState(), 2);
				return;
			}
		}

		if (!BossSpawnSavedData.tryClaim(serverLevel, BOSS_SPAWN_KEY, worldMarkerPos)) {
			serverLevel.setBlock(worldMarkerPos, Blocks.AIR.defaultBlockState(), 2);
			return;
		}

		try {
			spawnConfiguredLeviathan(serverLevel, offset, worldMarkerPos, settings);
		} catch (Exception e) {
			BossSpawnSavedData.releaseClaim(serverLevel, BOSS_SPAWN_KEY, worldMarkerPos);
			ChronicleKeepsMod.LOGGER.error(
				"Failed to spawn chroniclekeeps:void_leviathan_ray in Void Citadel boss chamber at {}",
				worldMarkerPos,
				e
			);
		}
	}

	private static void spawnConfiguredLeviathan(
		ServerLevelAccessor serverLevel,
		BlockPos offset,
		BlockPos worldMarkerPos,
		StructurePlaceSettings settings
	) {
		serverLevel.setBlock(worldMarkerPos, Blocks.AIR.defaultBlockState(), 2);
		serverLevel.setBlock(worldMarkerPos.above(), Blocks.AIR.defaultBlockState(), 2);

		VoidLeviathanRayEntity boss = ModEntities.VOID_LEVIATHAN_RAY.create(serverLevel.getLevel());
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

		// Verified 33 open arched doorway cells at local z=1 (inner) & z=0 (outer):
		// x=25..29, y=2..7 (30 cells) + x=26..28, y=8 (3 cells)
		List<BlockPos> gateInner = new ArrayList<>(33);
		List<BlockPos> gateOuter = new ArrayList<>(33);
		for (int x = 25; x <= 29; x++) {
			for (int y = 2; y <= 7; y++) {
				gateInner.add(toWorld(offset, settings, new BlockPos(x, y, 1)));
				gateOuter.add(toWorld(offset, settings, new BlockPos(x, y, 0)));
			}
		}
		for (int x = 26; x <= 28; x++) {
			gateInner.add(toWorld(offset, settings, new BlockPos(x, 8, 1)));
			gateOuter.add(toWorld(offset, settings, new BlockPos(x, 8, 0)));
		}

		// 6 Void Citadel vault chests at (21|23|25|29|31|33, 3, 49) -> seal directly above at y=4
		List<BlockPos> chestSeals = new ArrayList<>(VAULT_CHEST_XS.length);
		for (int cx : VAULT_CHEST_XS) {
			chestSeals.add(toWorld(offset, settings, new BlockPos(cx, 4, 49)));
		}

		Direction facingEntrance = settings.getRotation().rotate(settings.getMirror().mirror(Direction.NORTH));
		float spawnYaw = facingEntrance.toYRot();

		BlockPos hoverHome = worldMarkerPos.above(2);
		boss.moveTo(
			worldMarkerPos.getX() + 0.5,
			worldMarkerPos.getY() + 2.4,
			worldMarkerPos.getZ() + 0.5,
			spawnYaw,
			0.0f
		);
		boss.setYHeadRot(spawnYaw);
		boss.setYBodyRot(spawnYaw);
		boss.configureVoidCitadelArena(hoverHome, arenaMin, arenaMax, gateInner, gateOuter, chestSeals);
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
			"VoidCitadelBossProcessor spawned SINGLE chroniclekeeps:void_leviathan_ray at {} (arena {}..{}, gates={}, chests={})",
			worldMarkerPos, arenaMin, arenaMax, gateInner.size(), chestSeals.size()
		);
	}

	private static BlockPos toWorld(BlockPos offset, StructurePlaceSettings settings, BlockPos localPos) {
		return StructureTemplate.calculateRelativePosition(settings, localPos).offset(offset);
	}
}

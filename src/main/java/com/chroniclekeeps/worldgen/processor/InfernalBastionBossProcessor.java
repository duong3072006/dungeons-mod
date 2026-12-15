package com.chroniclekeeps.worldgen.processor;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.BastionCentaurEntity;
import com.chroniclekeeps.registry.ModEntities;
import com.chroniclekeeps.registry.ModStructureProcessors;
import com.chroniclekeeps.worldgen.BossSpawnSavedData;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Custom StructureProcessor bound exclusively to {@code chroniclekeeps:dungeon/nether/floor_5_boss}
 * ({@code structure/dungeon/nether/room_boss.nbt}, {@code 19x12x19}, Infernal Bastion — {@code chroniclekeeps:nether_dungeon}).
 *
 * <p>Guarantees <b>STRICTLY ONE</b> {@link BastionCentaurEntity} per boss chamber, clears the legacy
 * center blackstone plinth and 5 mob spawners so the {@code 3.2f x 4.6f} Infernal Bastion Centaur has clean
 * obsidian dais footing at {@code (9, 2, 9)}, and wires the 10-cell entrance archway seal plus 4 vault chest locks.</p>
 */
public final class InfernalBastionBossProcessor extends StructureProcessor {
	public static final InfernalBastionBossProcessor INSTANCE = new InfernalBastionBossProcessor();
	public static final MapCodec<InfernalBastionBossProcessor> CODEC = MapCodec.unit(() -> INSTANCE);

	// Verified local coordinates in data/chroniclekeeps/structure/dungeon/nether/room_boss.nbt (19x12x19)
	private static final BlockPos LOCAL_SPAWN_POS = new BlockPos(9, 2, 9);
	private static final BlockPos LOCAL_ARENA_MIN = new BlockPos(1, 1, 1);
	private static final BlockPos LOCAL_ARENA_MAX = new BlockPos(17, 9, 17);
	private static final int[] VAULT_CHEST_XS     = {6, 8, 10, 12};

	// Legacy center plinth (9,2,9) & 5 mob spawners cleared cleanly for the Infernal Bastion Centaur arena
	private static final Set<BlockPos> CLEAR_LOCAL_POSITIONS = Set.of(
		new BlockPos(9, 2, 9),
		new BlockPos(9, 3, 9),
		new BlockPos(2, 2, 9),
		new BlockPos(16, 2, 9),
		new BlockPos(6, 2, 13),
		new BlockPos(12, 2, 13)
	);

	private static final String BOSS_SPAWN_KEY = "chroniclekeeps:bastion_centaur";

	private InfernalBastionBossProcessor() {
	}

	@Override
	protected StructureProcessorType<?> getType() {
		return ModStructureProcessors.INFERNAL_BASTION_BOSS;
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

		BlockPos worldSpawnPos = toWorld(offset, settings, LOCAL_SPAWN_POS);
		Set<BlockPos> clearWorldPositions = new HashSet<>(CLEAR_LOCAL_POSITIONS.size());
		for (BlockPos lp : CLEAR_LOCAL_POSITIONS) {
			clearWorldPositions.add(toWorld(offset, settings, lp));
		}

		List<StructureTemplate.StructureBlockInfo> result = new ArrayList<>(processedBlockInfos.size());
		boolean sawCenterAnchor = false;
		for (StructureTemplate.StructureBlockInfo info : processedBlockInfos) {
			if (clearWorldPositions.contains(info.pos())) {
				if (info.pos().equals(worldSpawnPos)) {
					sawCenterAnchor = true;
				}
				result.add(new StructureTemplate.StructureBlockInfo(info.pos(), Blocks.AIR.defaultBlockState(), null));
			} else {
				result.add(info);
			}
		}

		if (!sawCenterAnchor) {
			for (StructureTemplate.StructureBlockInfo orig : originalBlockInfos) {
				if (orig.pos().equals(LOCAL_SPAWN_POS)) {
					sawCenterAnchor = true;
					break;
				}
			}
		}
		if (!sawCenterAnchor) {
			return result;
		}

		BoundingBox chunkBox = settings.getBoundingBox();
		if (chunkBox != null && !chunkBox.isInside(worldSpawnPos)) {
			return result;
		}

		safeSpawnSingleBastionCentaur(serverLevel, offset, worldSpawnPos, settings);
		return result;
	}

	private static void safeSpawnSingleBastionCentaur(
		ServerLevelAccessor serverLevel,
		BlockPos offset,
		BlockPos worldSpawnPos,
		StructurePlaceSettings settings
	) {
		if (serverLevel instanceof ServerLevel liveLevel) {
			AABB checkBox = new AABB(worldSpawnPos).inflate(14.0);
			if (!liveLevel.getEntitiesOfClass(BastionCentaurEntity.class, checkBox).isEmpty()) {
				return;
			}
		}

		if (!BossSpawnSavedData.tryClaim(serverLevel, BOSS_SPAWN_KEY, worldSpawnPos)) {
			return;
		}

		try {
			spawnConfiguredBastionCentaur(serverLevel, offset, worldSpawnPos, settings);
		} catch (Exception e) {
			BossSpawnSavedData.releaseClaim(serverLevel, BOSS_SPAWN_KEY, worldSpawnPos);
			ChronicleKeepsMod.LOGGER.error(
				"Failed to spawn chroniclekeeps:bastion_centaur in Infernal Bastion boss chamber at {}",
				worldSpawnPos,
				e
			);
		}
	}

	private static void spawnConfiguredBastionCentaur(
		ServerLevelAccessor serverLevel,
		BlockPos offset,
		BlockPos worldSpawnPos,
		StructurePlaceSettings settings
	) {
		serverLevel.setBlock(worldSpawnPos, Blocks.AIR.defaultBlockState(), 2);
		serverLevel.setBlock(worldSpawnPos.above(), Blocks.AIR.defaultBlockState(), 2);

		BastionCentaurEntity boss = ModEntities.BASTION_CENTAUR.create(serverLevel.getLevel());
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

		// Verified 10-cell arched entrance doorway at local z=0 & z=1 (x=8..10, y=1..3 plus arch keystone (9,4))
		List<BlockPos> gateInner = new ArrayList<>(10);
		List<BlockPos> gateOuter = new ArrayList<>(10);
		for (int x = 8; x <= 10; x++) {
			for (int y = 1; y <= 3; y++) {
				gateInner.add(toWorld(offset, settings, new BlockPos(x, y, 1)));
				gateOuter.add(toWorld(offset, settings, new BlockPos(x, y, 0)));
			}
		}
		gateInner.add(toWorld(offset, settings, new BlockPos(9, 4, 1)));
		gateOuter.add(toWorld(offset, settings, new BlockPos(9, 4, 0)));

		// 4 Infernal Bastion treasure chests at (6|8|10|12, 2, 16) -> seal block directly above at y=3
		List<BlockPos> chestSeals = new ArrayList<>(VAULT_CHEST_XS.length);
		for (int cx : VAULT_CHEST_XS) {
			chestSeals.add(toWorld(offset, settings, new BlockPos(cx, 3, 16)));
		}

		Direction facingEntrance = settings.getRotation().rotate(settings.getMirror().mirror(Direction.NORTH));
		float spawnYaw = facingEntrance.toYRot();

		boss.moveTo(
			worldSpawnPos.getX() + 0.5,
			worldSpawnPos.getY(),
			worldSpawnPos.getZ() + 0.5,
			spawnYaw,
			0.0f
		);
		boss.setYHeadRot(spawnYaw);
		boss.setYBodyRot(spawnYaw);
		boss.configureBastionArena(worldSpawnPos, arenaMin, arenaMax, gateInner, gateOuter, chestSeals);
		boss.setPersistenceRequired();
		boss.markStructureSpawned();
		boss.finalizeSpawn(
			serverLevel,
			serverLevel.getCurrentDifficultyAt(worldSpawnPos),
			MobSpawnType.STRUCTURE,
			null
		);

		serverLevel.addFreshEntityWithPassengers(boss);
		ChronicleKeepsMod.LOGGER.info(
			"InfernalBastionBossProcessor spawned SINGLE chroniclekeeps:bastion_centaur at {} (arena {}..{}, gates={}, chests={})",
			worldSpawnPos, arenaMin, arenaMax, gateInner.size(), chestSeals.size()
		);
	}

	private static BlockPos toWorld(BlockPos offset, StructurePlaceSettings settings, BlockPos localPos) {
		return StructureTemplate.calculateRelativePosition(settings, localPos).offset(offset);
	}
}

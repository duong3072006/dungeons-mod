package com.chroniclekeeps.worldgen.processor;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.JungleSentinelEntity;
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
 * Custom StructureProcessor bound exclusively to {@code chroniclekeeps:jungle_ziggurat/floor_5_boss}.
 *
 * <p>Guarantees <b>STRICTLY ONE</b> {@link JungleSentinelEntity} per Jungle Ziggurat boss sanctum across
 * multi-chunk structure placement ({@code room_boss.nbt} is {@code 55x26x55}, spanning up to 16 chunks)
 * using the proven triple-lock architecture:
 * <ol>
 *   <li><b>Strict Chunk BoundingBox Ownership:</b> spawns ONLY during the single 16x16 chunk pass where
 *       {@code settings.getBoundingBox().isInside(worldMarkerPos)} is true.</li>
 *   <li><b>Live Entity Check &amp; Marker Consumption:</b> clears the DATA marker coordinate to
 *       {@code minecraft:air} and aborts if a {@link JungleSentinelEntity} already exists within 16 blocks.</li>
 *   <li><b>Atomic Coordinate Deduplication:</b> tracks spawned {@code (dimension, worldMarkerPos)} keys in
 *       a thread-safe concurrent set.</li>
 * </ol>
 * </p>
 */
public final class JungleZigguratBossProcessor extends StructureProcessor {
	public static final JungleZigguratBossProcessor INSTANCE = new JungleZigguratBossProcessor();
	public static final MapCodec<JungleZigguratBossProcessor> CODEC = MapCodec.unit(() -> INSTANCE);

	public static final String MARKER_JUNGLE_SENTINEL = "boss_spawn:chroniclekeeps:jungle_sentinel";
	public static final String MARKER_LEGACY          = "boss_spawn:jungle_ziggurat";

	private static final ResourceLocation ROOM_BOSS_TEMPLATE_ID =
		ChronicleKeepsMod.id("dungeon/jungle_ziggurat/room_boss");

	// Verified local coordinates in data/chroniclekeeps/structure/dungeon/jungle_ziggurat/room_boss.nbt (55x26x55)
	private static final BlockPos LOCAL_ARENA_MIN  = new BlockPos(2, 1, 2);
	private static final BlockPos LOCAL_ARENA_MAX  = new BlockPos(52, 23, 52);
	private static final BlockPos LOCAL_REWARD_POS = new BlockPos(27, 3, 49);

	private static final String BOSS_SPAWN_KEY = "chroniclekeeps:jungle_sentinel";

	private JungleZigguratBossProcessor() {
	}

	@Override
	protected StructureProcessorType<?> getType() {
		return ModStructureProcessors.JUNGLE_ZIGGURAT_BOSS;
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
			if (isJungleSentinelDataMarker(info)) {
				List<StructureTemplate.StructureBlockInfo> result = new ArrayList<>(processedBlockInfos);
				BlockPos worldMarkerPos = info.pos();
				result.set(
					i,
					new StructureTemplate.StructureBlockInfo(worldMarkerPos, Blocks.AIR.defaultBlockState(), null)
				);
				if (chunkBox == null || chunkBox.isInside(worldMarkerPos)) {
					safeSpawnSingleJungleSentinel(serverLevel, offset, worldMarkerPos, settings);
				}
				return result;
			}
		}

		// Path 2: Jigsaw SinglePoolElement stripped STRUCTURE_BLOCK via BlockIgnoreProcessor.STRUCTURE_BLOCK.
		BlockPos markerLocalPos = resolveTemplateBossMarkerLocalPos(serverLevel);
		if (markerLocalPos == null) {
			return processedBlockInfos;
		}

		BlockPos worldMarkerPos = toWorld(offset, settings, markerLocalPos);

		// CRITICAL LOCK #1: Only the ONE chunk whose BoundingBox contains worldMarkerPos may spawn!
		if (chunkBox != null && !chunkBox.isInside(worldMarkerPos)) {
			return processedBlockInfos;
		}

		// Confirm template pedestal block directly beneath DATA marker belongs to room_boss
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

		safeSpawnSingleJungleSentinel(serverLevel, offset, worldMarkerPos, settings);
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
			if (isJungleSentinelDataMarker(sb)) {
				return sb.pos();
			}
		}
		return null;
	}

	private static boolean isJungleSentinelDataMarker(StructureTemplate.StructureBlockInfo info) {
		if (!info.state().is(Blocks.STRUCTURE_BLOCK)) return false;
		CompoundTag nbt = info.nbt();
		if (nbt == null) return false;
		if (!"DATA".equals(nbt.getString("mode"))) return false;
		String metadata = nbt.getString("metadata").trim();
		return MARKER_JUNGLE_SENTINEL.equals(metadata) || MARKER_LEGACY.equals(metadata);
	}

	private static void safeSpawnSingleJungleSentinel(
		ServerLevelAccessor serverLevel,
		BlockPos offset,
		BlockPos worldMarkerPos,
		StructurePlaceSettings settings
	) {
		// CRITICAL LOCK #2: Live-level entity proximity check
		if (serverLevel instanceof ServerLevel liveLevel) {
			AABB checkBox = new AABB(worldMarkerPos).inflate(16.0);
			if (!liveLevel.getEntitiesOfClass(JungleSentinelEntity.class, checkBox).isEmpty()) {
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
			spawnConfiguredJungleSentinel(serverLevel, offset, worldMarkerPos, settings);
		} catch (Exception e) {
			BossSpawnSavedData.releaseClaim(serverLevel, BOSS_SPAWN_KEY, worldMarkerPos);
			ChronicleKeepsMod.LOGGER.error(
				"Failed to spawn chroniclekeeps:jungle_sentinel in Jungle Ziggurat boss room at {}",
				worldMarkerPos,
				e
			);
		}
	}

	private static void spawnConfiguredJungleSentinel(
		ServerLevelAccessor serverLevel,
		BlockPos offset,
		BlockPos worldMarkerPos,
		StructurePlaceSettings settings
	) {
		// Clear the marker block coordinate to clean air so no underground terrain traps the boss's feet
		serverLevel.setBlock(worldMarkerPos, Blocks.AIR.defaultBlockState(), 2);

		JungleSentinelEntity boss = ModEntities.JUNGLE_SENTINEL.create(serverLevel.getLevel());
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

		// 33-block arched entrance doorway at local z=1 (inner mossy_stone_bricks wall) and z=0 (outer barrier)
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
		boss.configureJungleZigguratArena(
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
			"JungleZigguratBossProcessor spawned SINGLE chroniclekeeps:jungle_sentinel at {} (arena {}..{}, reward {}, gates={})",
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


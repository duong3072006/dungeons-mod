package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.entity.CathedralKingEntity;
import com.chroniclekeeps.registry.ModEntities;
import com.chroniclekeeps.registry.ModLootTables;
import com.chroniclekeeps.registry.ModStructurePieces;
import com.chroniclekeeps.worldgen.BossSpawnSavedData;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.MedievalBlocks.ArmoredMobPreset;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.List;

/**
 * Chunk-sliced placement piece for the monumental 69x64x110 Gothic Grand Cathedral (18364.schem).
 *
 * - Sits its complete flat Y=0 quartz/blackstone/grass ground plane flush with groundY (beard_thin levels edges).
 * - Anchors foundation piers seamlessly downward into terrain dips (dirt/stone under turf, weathered stone under masonry)
 *   and powers every floor-inlaid redstone lamp from below so the cathedral lighting stays permanently lit.
 * - Populates 8 Cathedral Treasury chests in the bell towers, transept chapels, and apse reliquaries,
 *   guarded by 6 armored-mob spawners across the nave, transepts, choir, and high altar.
 */
public class GrandCathedralPiece extends StructurePiece {
	public static final String SCHEMATIC_PATH = "/data/chroniclekeeps/schematics/grand_cathedral.schem";
	private static final int MAX_FOUNDATION_DEPTH = 28;

	private record ChestSite(int localX, int localY, int localZ, Direction facing) {
	}

	private record SpawnerSite(int localX, int localY, int localZ, List<ArmoredMobPreset> presets, int spawnCount, int maxNearby, int playerRange) {
	}

	private static final List<ArmoredMobPreset> CATHEDRAL_KNIGHT_POOL = List.of(
		new ArmoredMobPreset(
			EntityType.ZOMBIE, 3,
			Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS,
			Items.IRON_SWORD, Items.SHIELD
		),
		new ArmoredMobPreset(
			EntityType.SKELETON, 2,
			Items.IRON_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.IRON_BOOTS,
			Items.BOW, Items.AIR
		)
	);

	private static final List<ArmoredMobPreset> GILDED_TEMPLAR_POOL = List.of(
		new ArmoredMobPreset(
			EntityType.ZOMBIE, 3,
			Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.IRON_LEGGINGS, Items.GOLDEN_BOOTS,
			Items.IRON_AXE, Items.SHIELD
		),
		new ArmoredMobPreset(
			EntityType.SKELETON, 2,
			Items.GOLDEN_HELMET, Items.IRON_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.IRON_BOOTS,
			Items.BOW, Items.AIR
		)
	);

	private static final List<ArmoredMobPreset> HIGH_ALTAR_WARDEN_POOL = List.of(
		new ArmoredMobPreset(
			EntityType.WITHER_SKELETON, 3,
			Items.DIAMOND_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS,
			Items.IRON_SWORD, Items.AIR
		),
		new ArmoredMobPreset(
			EntityType.ZOMBIE, 3,
			Items.DIAMOND_HELMET, Items.GOLDEN_CHESTPLATE, Items.IRON_LEGGINGS, Items.DIAMOND_BOOTS,
			Items.DIAMOND_SWORD, Items.SHIELD
		),
		new ArmoredMobPreset(
			EntityType.SKELETON, 2,
			Items.DIAMOND_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS,
			Items.BOW, Items.AIR
		)
	);

	private static final List<ChestSite> CHEST_SITES = List.of(
		// Twin West Facade Bell Tower vaults
		new ChestSite(12, 1, 10, Direction.EAST),
		new ChestSite(56, 1, 10, Direction.WEST),
		// Four Transept Chapel alcoves
		new ChestSite(12, 1, 48, Direction.SOUTH),
		new ChestSite(56, 1, 48, Direction.SOUTH),
		new ChestSite(12, 1, 68, Direction.NORTH),
		new ChestSite(56, 1, 68, Direction.NORTH),
		// Apse High Reliquary chests flanking the altar
		new ChestSite(26, 1, 92, Direction.EAST),
		new ChestSite(42, 1, 92, Direction.WEST)
	);

	private static final List<SpawnerSite> SPAWNER_SITES = List.of(
		// Grand Nave centerline
		new SpawnerSite(34, 1, 24, CATHEDRAL_KNIGHT_POOL, 3, 6, 18),
		new SpawnerSite(34, 1, 38, CATHEDRAL_KNIGHT_POOL, 3, 6, 18),
		// West & East Transept Wings
		new SpawnerSite(12, 1, 58, GILDED_TEMPLAR_POOL, 3, 6, 18),
		new SpawnerSite(56, 1, 58, GILDED_TEMPLAR_POOL, 3, 6, 18),
		// Choir Hall & High Apse Altar (central crossing rose mosaic at (34, 58) kept wide open!)
		new SpawnerSite(34, 1, 78, HIGH_ALTAR_WARDEN_POOL, 3, 6, 20),
		new SpawnerSite(34, 1, 92, HIGH_ALTAR_WARDEN_POOL, 3, 6, 20)
	);

	public GrandCathedralPiece(int originX, int groundY, int originZ, int width, int height, int length) {
		super(
			ModStructurePieces.GRAND_CATHEDRAL,
			0,
			new BoundingBox(
				originX,
				groundY + 1,
				originZ,
				originX + width - 1,
				groundY + height - 1,
				originZ + length - 1
			)
		);
		this.setOrientation(null);
	}

	public GrandCathedralPiece(CompoundTag tag) {
		super(ModStructurePieces.GRAND_CATHEDRAL, tag);
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
	}

	@Override
	public void postProcess(
		WorldGenLevel level,
		StructureManager structureManager,
		ChunkGenerator generator,
		RandomSource random,
		BoundingBox chunkBox,
		ChunkPos chunkPos,
		BlockPos pivot
	) {
		SpongeSchematic schematic = SpongeSchematic.load(SCHEMATIC_PATH, false);

		int originX = this.boundingBox.minX();
		int originY = this.boundingBox.minY() - 1;
		int originZ = this.boundingBox.minZ();

		int minX = Math.max(originX, chunkBox.minX());
		int maxX = Math.min(originX + schematic.width() - 1, chunkBox.maxX());
		int minZ = Math.max(originZ, chunkBox.minZ());
		int maxZ = Math.min(originZ + schematic.length() - 1, chunkBox.maxZ());
		if (minX > maxX || minZ > maxZ) {
			return;
		}

		int schemH = schematic.height();
		int minWorldY = Math.max(originY, level.getMinBuildHeight());
		int maxWorldY = Math.min(originY + schemH - 1, level.getMaxBuildHeight() - 1);
		if (minWorldY > maxWorldY) {
			return;
		}

		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		BlockState dirtState = Blocks.DIRT.defaultBlockState();
		BlockState stoneState = Blocks.STONE.defaultBlockState();
		BlockState redstoneBlock = Blocks.REDSTONE_BLOCK.defaultBlockState();
		int floorLimitY = Math.max(level.getMinBuildHeight() + 1, originY - MAX_FOUNDATION_DEPTH);

		// 1. Anchor Y=0 ground plane solidly into any terrain slope/dip and compute tight per-chunk max height
		int chunkLocalMaxY = -1;
		for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
			int localZ = worldZ - originZ;
			for (int worldX = minX; worldX <= maxX; worldX++) {
				int localX = worldX - originX;
				int colMax = schematic.getColMaxY(localX, localZ);
				if (colMax > chunkLocalMaxY) {
					chunkLocalMaxY = colMax;
				}
				int baseIdx = schematic.getRawPaletteIndex(localX, 0, localZ);
				if ((schematic.getPaletteFlags(baseIdx) & (SpongeSchematic.FLAG_AIR | SpongeSchematic.FLAG_FLUID)) != 0) {
					continue;
				}
				BlockState baseState = schematic.getPaletteState(baseIdx);
				boolean isTurf = baseState.is(Blocks.GRASS_BLOCK) || baseState.is(Blocks.DIRT) || baseState.is(Blocks.DIRT_PATH);
				boolean isLamp = baseState.is(Blocks.REDSTONE_LAMP);

				for (int y = originY - 1; y >= floorLimitY; y--) {
					cursor.set(worldX, y, worldZ);
					if (isLamp && y == originY - 1) {
						// Keep floor-inlaid cathedral redstone lamps permanently powered
						level.setBlock(cursor, redstoneBlock, Block.UPDATE_CLIENTS);
						continue;
					}
					BlockState existing = level.getBlockState(cursor);
					if (existing.isAir() || !existing.getFluidState().isEmpty() || existing.canBeReplaced()) {
						BlockState fill = isTurf
							? ((originY - y <= 3) ? dirtState : stoneState)
							: MedievalBlocks.weatheredStone(random);
						level.setBlock(cursor, fill, Block.UPDATE_CLIENTS);
					} else {
						break;
					}
				}
			}
		}

		// 2. Place cathedral blocks bottom-to-top within this chunk slice (clearing overlapping trees/terrain)
		if (chunkLocalMaxY >= 0) {
			int clearCapY = Math.max(chunkLocalMaxY, 18);
			int placeMaxWorldY = Math.min(maxWorldY, originY + clearCapY);
			BlockState airState = Blocks.AIR.defaultBlockState();
			for (int worldY = minWorldY; worldY <= placeMaxWorldY; worldY++) {
				int localY = worldY - originY;
				for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
					int localZ = worldZ - originZ;
					for (int worldX = minX; worldX <= maxX; worldX++) {
						int localX = worldX - originX;
						int colMax = schematic.getColMaxY(localX, localZ);
						if (localY > colMax && localY > 18) {
							continue;
						}
						int pIdx = schematic.getRawPaletteIndex(localX, localY, localZ);
						byte flags = schematic.getPaletteFlags(pIdx);
						cursor.set(worldX, worldY, worldZ);

						if ((flags & SpongeSchematic.FLAG_AIR) != 0) {
							if (!level.getBlockState(cursor).isAir()) {
								level.setBlock(cursor, airState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
							}
							continue;
						}

						BlockState targetState = schematic.getPaletteState(pIdx);
						if (level.getBlockState(cursor) != targetState) {
							level.setBlock(cursor, targetState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
						}
					}
				}
			}
		}

		// 3. Place 8 curated Cathedral Treasury chests inside bell towers, transept chapels, and apse reliquaries
		for (ChestSite site : CHEST_SITES) {
			BlockPos chestPos = new BlockPos(originX + site.localX(), originY + site.localY(), originZ + site.localZ());
			if (chunkBox.isInside(chestPos)) {
				level.setBlock(
					chestPos,
					Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, site.facing()),
					Block.UPDATE_CLIENTS
				);
				RandomizableContainer.setBlockEntityLootTable(level, random, chestPos, ModLootTables.GRAND_CATHEDRAL);
			}
		}

		// 4. Place 6 armored Cathedral guardian spawners along the nave, transepts, choir, and high altar
		for (SpawnerSite site : SPAWNER_SITES) {
			BlockPos spawnerPos = new BlockPos(originX + site.localX(), originY + site.localY(), originZ + site.localZ());
			if (chunkBox.isInside(spawnerPos)) {
				MedievalBlocks.placeArmoredSpawner(
					level,
					chunkBox,
					spawnerPos,
					site.presets(),
					site.spawnCount(),
					site.maxNearby(),
					site.playerRange()
				);
			}
		}

		// 5. Summon The Ashen King boss at the center of the Grand Crossing Rose Mosaic facing down the Nave (atomic WasSpawned=1b guard)
		BlockPos bossPos = new BlockPos(originX + 34, originY + 1, originZ + 58);
		if (chunkBox.isInside(bossPos) && BossSpawnSavedData.tryClaim(level, "chroniclekeeps:cathedral_king", bossPos)) {
			CathedralKingEntity king = ModEntities.CATHEDRAL_KING.create(level.getLevel());
			if (king != null) {
				king.setPersistenceRequired();
				king.markStructureSpawned();
				king.setHomeAnchor(bossPos.getX() + 0.5, bossPos.getY(), bossPos.getZ() + 0.5);
				king.moveTo(bossPos.getX() + 0.5, bossPos.getY(), bossPos.getZ() + 0.5, 180.0f, 0.0f);
				king.setYHeadRot(180.0f);
				king.setYBodyRot(180.0f);
				king.finalizeSpawn(level, level.getCurrentDifficultyAt(bossPos), MobSpawnType.STRUCTURE, null);
				level.addFreshEntityWithPassengers(king);
			}
		}
	}
}


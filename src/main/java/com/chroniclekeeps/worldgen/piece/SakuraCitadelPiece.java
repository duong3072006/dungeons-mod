package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.registry.ModLootTables;
import com.chroniclekeeps.registry.ModStructurePieces;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.MedievalBlocks.ArmoredMobPreset;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.List;

/**
 * Chunk-sliced placement piece for the 118x61x120 Sakura Citadel schematic (31616.schem).
 *
 * - Strips all End Portal frames from the underground vault and converts the chamber into a
 *   stone-brick altar guarded by an elite armored-mob spawner.
 * - Places 12 armored-mob spawners (iron/chainmail/gold/diamond armored zombies, skeletons,
 *   strays, and wither skeletons) across the dungeon, courtyards, halls, and pagoda floors.
 * - Aligns BoundingBox.minY() to (groundY + 1) so Minecraft's Beardifier (beard_thin) levels
 *   surrounding terrain flush with the schematic's localY=4 ground plane.
 */
public class SakuraCitadelPiece extends StructurePiece {
	public static final String SCHEMATIC_PATH = "/data/chroniclekeeps/schematics/sakura_citadel.schem";
	public static final int GROUND_Y_OFFSET = 4;
	private static final int MAX_FOUNDATION_DEPTH = 32;

	private record SpawnerSite(int localX, int localY, int localZ, List<ArmoredMobPreset> presets, int spawnCount, int maxNearby, int playerRange) {
	}

	private static final List<ArmoredMobPreset> IRON_GUARD_POOL = List.of(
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

	private static final List<ArmoredMobPreset> GOLDEN_SAMURAI_POOL = List.of(
		new ArmoredMobPreset(
			EntityType.ZOMBIE, 3,
			Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.IRON_LEGGINGS, Items.GOLDEN_BOOTS,
			Items.IRON_SWORD, Items.AIR
		),
		new ArmoredMobPreset(
			EntityType.SKELETON, 2,
			Items.GOLDEN_HELMET, Items.IRON_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.IRON_BOOTS,
			Items.BOW, Items.AIR
		),
		new ArmoredMobPreset(
			EntityType.STRAY, 2,
			Items.CHAINMAIL_HELMET, Items.IRON_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.IRON_BOOTS,
			Items.BOW, Items.AIR
		)
	);

	private static final List<ArmoredMobPreset> DUNGEON_KNIGHT_POOL = List.of(
		new ArmoredMobPreset(
			EntityType.ZOMBIE, 3,
			Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS,
			Items.IRON_AXE, Items.SHIELD
		),
		new ArmoredMobPreset(
			EntityType.WITHER_SKELETON, 2,
			Items.IRON_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS,
			Items.IRON_SWORD, Items.AIR
		),
		new ArmoredMobPreset(
			EntityType.SKELETON, 2,
			Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS,
			Items.BOW, Items.AIR
		)
	);

	private static final List<ArmoredMobPreset> ELITE_SANCTUM_POOL = List.of(
		new ArmoredMobPreset(
			EntityType.ZOMBIE, 3,
			Items.DIAMOND_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.DIAMOND_BOOTS,
			Items.DIAMOND_SWORD, Items.SHIELD
		),
		new ArmoredMobPreset(
			EntityType.WITHER_SKELETON, 3,
			Items.DIAMOND_HELMET, Items.GOLDEN_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS,
			Items.IRON_SWORD, Items.AIR
		),
		new ArmoredMobPreset(
			EntityType.SKELETON, 2,
			Items.DIAMOND_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS,
			Items.BOW, Items.AIR
		)
	);

	/**
	 * 12 curated armored-mob spawner coordinates across the underground vault/dungeon,
	 * ground-level courtyards/barracks, main pagoda hall, and upper sanctum.
	 */
	private static final List<SpawnerSite> SPAWNER_SITES = List.of(
		// Underground dungeon & former portal vault (now a stone-brick altar over lava)
		new SpawnerSite(66, 5, 89, ELITE_SANCTUM_POOL, 3, 6, 20),
		new SpawnerSite(82, 5, 82, DUNGEON_KNIGHT_POOL, 3, 6, 18),
		new SpawnerSite(90, 5, 90, DUNGEON_KNIGHT_POOL, 3, 6, 18),
		new SpawnerSite(98, 5, 98, DUNGEON_KNIGHT_POOL, 3, 6, 18),
		// Ground-level courtyards, gatehouse & barracks
		new SpawnerSite(58, 13, 26, IRON_GUARD_POOL, 3, 6, 18),
		new SpawnerSite(18, 13, 42, GOLDEN_SAMURAI_POOL, 3, 6, 18),
		new SpawnerSite(94, 13, 54, IRON_GUARD_POOL, 3, 6, 18),
		new SpawnerSite(70, 13, 62, GOLDEN_SAMURAI_POOL, 3, 6, 18),
		// Pagoda main hall & upper sanctum
		new SpawnerSite(30, 24, 26, GOLDEN_SAMURAI_POOL, 3, 6, 18),
		new SpawnerSite(38, 24, 50, ELITE_SANCTUM_POOL, 3, 6, 20),
		new SpawnerSite(42, 24, 62, IRON_GUARD_POOL, 3, 6, 18),
		new SpawnerSite(38, 32, 54, ELITE_SANCTUM_POOL, 3, 6, 20)
	);

	public SakuraCitadelPiece(int originX, int groundY, int originZ, int width, int height, int length) {
		super(
			ModStructurePieces.SAKURA_CITADEL,
			0,
			new BoundingBox(
				originX,
				groundY + 1,
				originZ,
				originX + width - 1,
				groundY - GROUND_Y_OFFSET + height - 1,
				originZ + length - 1
			)
		);
		this.setOrientation(null);
	}

	public SakuraCitadelPiece(CompoundTag tag) {
		super(ModStructurePieces.SAKURA_CITADEL, tag);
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
		SpongeSchematic schematic = SpongeSchematic.load(SCHEMATIC_PATH, true);

		int originX = this.boundingBox.minX();
		int groundY = this.boundingBox.minY() - 1;
		int originY = groundY - GROUND_Y_OFFSET;
		int originZ = this.boundingBox.minZ();

		int minX = Math.max(originX, chunkBox.minX());
		int maxX = Math.min(originX + schematic.width() - 1, chunkBox.maxX());
		int minZ = Math.max(originZ, chunkBox.minZ());
		int maxZ = Math.min(originZ + schematic.length() - 1, chunkBox.maxZ());
		if (minX > maxX || minZ > maxZ) {
			return;
		}

		int minWorldY = Math.max(Math.max(originY, chunkBox.minY()), level.getMinBuildHeight());
		int maxWorldY = Math.min(Math.min(originY + schematic.height() - 1, chunkBox.maxY()), level.getMaxBuildHeight() - 1);
		if (minWorldY > maxWorldY) {
			return;
		}

		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

		// 1. Anchor solid Y=0 columns downward into any dips/caves and find tight per-chunk max height
		int floorLimitY = Math.max(level.getMinBuildHeight() + 1, originY - MAX_FOUNDATION_DEPTH);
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
				for (int y = originY - 1; y >= floorLimitY; y--) {
					cursor.set(worldX, y, worldZ);
					BlockState existing = level.getBlockState(cursor);
					if (existing.isAir() || !existing.getFluidState().isEmpty() || existing.canBeReplaced()) {
						level.setBlock(cursor, baseState, Block.UPDATE_CLIENTS);
					} else {
						break;
					}
				}
			}
		}

		// 2. Place schematic blocks bottom-to-top with flag 2 (skipping pure empty sky above rooftops!)
		if (chunkLocalMaxY >= 0) {
			int clearCapY = Math.max(chunkLocalMaxY, GROUND_Y_OFFSET + 16);
			int placeMaxWorldY = Math.min(maxWorldY, originY + clearCapY);
			BlockState airState = Blocks.AIR.defaultBlockState();
			for (int worldY = minWorldY; worldY <= placeMaxWorldY; worldY++) {
				int localY = worldY - originY;
				for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
					int localZ = worldZ - originZ;
					for (int worldX = minX; worldX <= maxX; worldX++) {
						int localX = worldX - originX;
						int colMax = schematic.getColMaxY(localX, localZ);
						if (localY > colMax && localY > GROUND_Y_OFFSET + 16) {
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

						if ((flags & SpongeSchematic.FLAG_CHEST) != 0) {
							RandomizableContainer.setBlockEntityLootTable(level, random, cursor.immutable(), ModLootTables.SAKURA_CITADEL);
						} else if ((flags & SpongeSchematic.FLAG_BARREL) != 0 && random.nextFloat() < 0.45f) {
							RandomizableContainer.setBlockEntityLootTable(level, random, cursor.immutable(), ModLootTables.SAKURA_CITADEL);
						}
					}
				}
			}
		}

		// 3. Replace the former End Portal pit center with a 3x3 stone-brick altar platform at localY=4
		//    connected to the walkway bridge at localX=68..69 so the central vault spawner stands solidly over lava.
		for (int lx = 65; lx <= 68; lx++) {
			for (int lz = 88; lz <= 90; lz++) {
				int wx = originX + lx;
				int wy = originY + 4;
				int wz = originZ + lz;
				cursor.set(wx, wy, wz);
				if (chunkBox.isInside(cursor)) {
					BlockState altarBlock = (lx == 66 && lz == 89)
						? Blocks.CHISELED_STONE_BRICKS.defaultBlockState()
						: ((lx + lz) % 2 == 0 ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState());
					level.setBlock(cursor, altarBlock, Block.UPDATE_CLIENTS);
				}
			}
		}

		// 4. Place all 12 armored-mob spawners inside this chunk slice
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
	}

	public static int spawnerCount() {
		return SPAWNER_SITES.size();
	}

	public static List<ArmoredMobPreset> sampleElitePresets() {
		return ELITE_SANCTUM_POOL;
	}
}

package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.entity.MegalodonEntity;
import com.chroniclekeeps.entity.PoseidonEntity;
import com.chroniclekeeps.registry.ModEntities;
import com.chroniclekeeps.registry.ModLootTables;
import com.chroniclekeeps.registry.ModStructurePieces;
import com.chroniclekeeps.worldgen.BossSpawnSavedData;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ConduitBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.GlazedTerracottaBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Chunk-sliced abyssal underwater placement piece for the sunken City of Atlantis (240x107x218).
 *
 * - Seated on the deepest Overworld ocean floor at Y = -54 (top at Y = +52), keeping the entire city
 *   100% submerged with 10+ blocks of deep ocean water overhead up to sea surface (Y = 62).
 * - Furnishes ALL 3 monumental stacked royal palace floors + 4 cardinal prismarine towers with:
 *   * Floor 1 (Grand Abyssal Throne Rotunda, Y=2..31, 45-block hall): Sunburst Quartz/Gold/Sea-Lantern mosaic floor,
 *     Poseidon Imperial Throne Dais, live activated Prismarine Conduit Fountain, 8 floor-to-ceiling fluted Quartz columns,
 *     grand tiered crystal-and-gold chandeliers, West Banquet Gallery, East Sunken Library & Enchanting Alcove,
 *     South Royal Treasury & Alchemy Alcoves, and Soul-Sand / Crystal Water Shafts connecting all 3 floors.
 *   * Floor 2 (Royal Council Hall, Y=33..46): Circular Council Table with 8 Quartz thrones, Sea Pickle candelabra,
 *     perimeter bookshelf/relic niches, crystal chandelier, and 4 waterlogged Atlantis Vault Chests.
 *   * Floor 3 (Imperial Sanctum & Treasury, Y=47..60): Gilded Royal Canopy Divan, Enchanting & Alchemy wings,
 *     gold/diamond/emerald treasure piles, crown chandelier, and 4 waterlogged Atlantis Vault Chests.
 *   * 4 Cardinal Towers (Y=51): Guard Shrines with glowing lantern plinths & waterlogged Vault Chests.
 */
public class AtlantisCityPiece extends StructurePiece {
	public static final String SCHEMATIC_PATH = "/data/chroniclekeeps/schematics/atlantis_city.schem";
	public static final int ABYSS_ORIGIN_Y = -54;

	// Exact symmetry center of the 3-floor Central Palace Rotunda inside atlantis_city.schem
	private static final int PALACE_CX = 115;
	private static final int PALACE_CZ = 117;
	private static final int FLOOR1_Y = 2;   // Open height: Y=3..31 (29 blocks), inner radius ~22
	private static final int FLOOR2_Y = 33;  // Open height: Y=34..46 (13 blocks), inner radius ~10
	private static final int FLOOR3_Y = 47;  // Open height: Y=48..60 (13 blocks), inner radius ~10

	// 4 Cardinal Prismarine Tower centers at walkable deck Y=51
	private static final int[][] TOWER_CENTERS = {
		{ 162, 117 }, { 68, 117 }, { 115, 164 }, { 115, 70 }
	};

	public AtlantisCityPiece(int originX, int seaLevel, int originZ, int width, int height, int length) {
		super(
			ModStructurePieces.ATLANTIS_CITY,
			0,
			new BoundingBox(
				originX,
				ABYSS_ORIGIN_Y,
				originZ,
				originX + width - 1,
				Math.max(ABYSS_ORIGIN_Y + height - 1, seaLevel - 1),
				originZ + length - 1
			)
		);
		this.setOrientation(null);
	}

	public AtlantisCityPiece(CompoundTag tag) {
		super(ModStructurePieces.ATLANTIS_CITY, tag);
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
		int originY = this.boundingBox.minY();
		int originZ = this.boundingBox.minZ();
		int waterSurfaceY = generator.getSeaLevel() - 1;

		int minX = Math.max(originX, chunkBox.minX());
		int maxX = Math.min(originX + schematic.width() - 1, chunkBox.maxX());
		int minZ = Math.max(originZ, chunkBox.minZ());
		int maxZ = Math.min(originZ + schematic.length() - 1, chunkBox.maxZ());
		if (minX > maxX || minZ > maxZ) {
			return;
		}

		int schemH = schematic.height();
		int minWorldY = Math.max(originY, level.getMinBuildHeight() + 5);
		int maxSchemWorldY = Math.min(originY + schemH - 1, Math.min(waterSurfaceY, level.getMaxBuildHeight() - 1));
		int maxCarveWorldY = Math.min(waterSurfaceY, level.getMaxBuildHeight() - 1);
		if (minWorldY > maxCarveWorldY) {
			return;
		}

		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		ChunkAccess chunk = level.getChunk(chunkPos.x, chunkPos.z);
		boolean directChunk = (minX >> 4) == chunkPos.x && (maxX >> 4) == chunkPos.x
			&& (minZ >> 4) == chunkPos.z && (maxZ >> 4) == chunkPos.z;
		final int setFlags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
		BlockState waterState = Blocks.WATER.defaultBlockState();
		BlockState deepslateState = Blocks.DEEPSLATE.defaultBlockState();
		int bedrockFloorLimit = Math.max(level.getMinBuildHeight() + 5, originY - 6);

		// 1. Seal subterranean caves/voids directly beneath grounded crater columns down to bedrock cap
		boolean anyCraterColumn = false;
		for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
			int localZ = worldZ - originZ;
			for (int worldX = minX; worldX <= maxX; worldX++) {
				int localX = worldX - originX;
				int lo = schematic.getColMinY(localX, localZ);
				if (lo < 0) {
					continue;
				}
				anyCraterColumn = true;
				if (lo <= 4) {
					int fillStartY = originY + lo - 1;
					for (int y = fillStartY; y >= bedrockFloorLimit; y--) {
						cursor.set(worldX, y, worldZ);
						BlockState existing = directChunk ? chunk.getBlockState(cursor) : level.getBlockState(cursor);
						if (existing.isAir() || !existing.getFluidState().isEmpty() || existing.canBeReplaced()) {
							level.setBlock(cursor, deepslateState, setFlags);
						} else {
							break;
						}
					}
				}
			}
		}

		if (!anyCraterColumn) {
			return;
		}

		// 2. Place Atlantis blocks bottom-to-top and flood interior/open crater space with real ocean water
		for (int worldY = minWorldY; worldY <= maxSchemWorldY; worldY++) {
			int localY = worldY - originY;
			for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
				int localZ = worldZ - originZ;
				for (int worldX = minX; worldX <= maxX; worldX++) {
					int localX = worldX - originX;
					int lo = schematic.getColMinY(localX, localZ);
					if (lo < 0 || localY < lo) {
						continue;
					}

					int pIdx = schematic.getRawPaletteIndex(localX, localY, localZ);
					byte flags = schematic.getPaletteFlags(pIdx);
					cursor.set(worldX, worldY, worldZ);
					BlockState existing = directChunk ? chunk.getBlockState(cursor) : level.getBlockState(cursor);

					if ((flags & SpongeSchematic.FLAG_AIR) != 0) {
						if (!existing.is(Blocks.WATER)) {
							level.setBlock(cursor, waterState, setFlags);
						}
						continue;
					}

					BlockState targetState = schematic.getPaletteState(pIdx);
					if (existing != targetState) {
						level.setBlock(cursor, targetState, setFlags);
					}
				}
			}
		}

		// 3. Clear any natural seabed rock/gravel directly above the sunken crater up to sea surface (Y=62)
		if (maxSchemWorldY < maxCarveWorldY) {
			for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
				int localZ = worldZ - originZ;
				for (int worldX = minX; worldX <= maxX; worldX++) {
					int localX = worldX - originX;
					if (schematic.getColMinY(localX, localZ) < 0) {
						continue;
					}
					for (int worldY = maxSchemWorldY + 1; worldY <= maxCarveWorldY; worldY++) {
						cursor.set(worldX, worldY, worldZ);
						BlockState existing = directChunk ? chunk.getBlockState(cursor) : level.getBlockState(cursor);
						if (!existing.is(Blocks.WATER)) {
							level.setBlock(cursor, waterState, setFlags);
						}
					}
				}
			}
		}

		// 4. Furnish the 3-story Royal Underwater Palace Interior + 4 Cardinal Tower Shrines + Guardians & Megalodons
		buildPalaceInteriors(level, chunkBox, random, cursor, originX, originY, originZ);
		buildCardinalTowerShrines(level, chunkBox, random, cursor, originX, originY, originZ);
		spawnPalaceGuardians(level, chunkBox, random, originX, originY, originZ, generator.getSeaLevel());
	}

	private void buildPalaceInteriors(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		BlockPos.MutableBlockPos cursor,
		int ox,
		int oy,
		int oz
	) {
		// Fast chunk-overlap reject if this chunk doesn't touch the Central Palace Rotunda (radius 25)
		if (chunkBox.maxX() < ox + PALACE_CX - 25 || chunkBox.minX() > ox + PALACE_CX + 25
			|| chunkBox.maxZ() < oz + PALACE_CZ - 25 || chunkBox.minZ() > oz + PALACE_CZ + 25) {
			return;
		}

		buildFloor1GrandThroneRotunda(level, chunkBox, random, cursor, ox, oy, oz);
		buildFloor2RoyalCouncilHall(level, chunkBox, random, cursor, ox, oy, oz);
		buildFloor3ImperialSanctum(level, chunkBox, random, cursor, ox, oy, oz);
		buildVerticalBubbleElevators(level, chunkBox, cursor, ox, oy, oz);
	}

	/**
	 * Floor 1 (Y=2..31, 45-block circular hall): Grand Royal Ballroom & Throne Rotunda of Poseidon.
	 */
	private void buildFloor1GrandThroneRotunda(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		BlockPos.MutableBlockPos cursor,
		int ox,
		int oy,
		int oz
	) {
		BlockState quartz = Blocks.QUARTZ_BLOCK.defaultBlockState();
		BlockState chiseledQuartz = Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState();
		BlockState quartzPillar = Blocks.QUARTZ_PILLAR.defaultBlockState();
		BlockState darkPrismarine = Blocks.DARK_PRISMARINE.defaultBlockState();
		BlockState prismarineBricks = Blocks.PRISMARINE_BRICKS.defaultBlockState();
		BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
		BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
		BlockState lapis = Blocks.LAPIS_BLOCK.defaultBlockState();
		BlockState water = Blocks.WATER.defaultBlockState();
		BlockState redTile = Blocks.RED_GLAZED_TERRACOTTA.defaultBlockState().setValue(GlazedTerracottaBlock.FACING, Direction.SOUTH);
		BlockState cyanTile = Blocks.CYAN_GLAZED_TERRACOTTA.defaultBlockState().setValue(GlazedTerracottaBlock.FACING, Direction.NORTH);
		BlockState seaPickles = Blocks.SEA_PICKLE.defaultBlockState()
			.setValue(SeaPickleBlock.PICKLES, 4)
			.setValue(SeaPickleBlock.WATERLOGGED, true);
		BlockState amethystUp = Blocks.AMETHYST_CLUSTER.defaultBlockState()
			.setValue(AmethystClusterBlock.FACING, Direction.UP)
			.setValue(AmethystClusterBlock.WATERLOGGED, true);

		// 1A. Grand Sunburst Palace Mosaic Floor at Y=2 (radius <= 21) with glowing Sea Lantern inlay rings
		int minDx = Math.max(-21, chunkBox.minX() - (ox + PALACE_CX));
		int maxDx = Math.min(21, chunkBox.maxX() - (ox + PALACE_CX));
		int minDz = Math.max(-21, chunkBox.minZ() - (oz + PALACE_CZ));
		int maxDz = Math.min(21, chunkBox.maxZ() - (oz + PALACE_CZ));
		for (int dz = minDz; dz <= maxDz; dz++) {
			for (int dx = minDx; dx <= maxDx; dx++) {
				int distSq = dx * dx + dz * dz;
				if (distSq > 441) {
					continue;
				}
				double dist = Math.sqrt(distSq);
				BlockState tile;
				if (Math.abs(dx) <= 2 && dz >= -14 && dz <= 20) {
					// Grand North-South Imperial Crimson & Gold Carpet Avenue leading straight to the Throne!
					if (Math.abs(dx) == 2) {
						tile = (dz % 4 == 0) ? seaLantern : gold;
					} else if (dx == 0 && dz % 3 == 0) {
						tile = cyanTile;
					} else {
						tile = redTile;
					}
				} else if (Math.abs(dz) <= 2 && Math.abs(dx) <= 18) {
					// Grand East-West Royal Gallery Avenue (to Banquet Hall & Library)
					if (Math.abs(dz) == 2) {
						tile = (dx % 4 == 0) ? seaLantern : gold;
					} else {
						tile = redTile;
					}
				} else if (Math.abs(dist - 14.0) < 0.85 || Math.abs(dist - 7.5) < 0.75) {
					tile = ((dx + dz) & 1) == 0 ? seaLantern : gold;
				} else if (Math.abs(dist - 19.5) < 0.9) {
					tile = lapis;
				} else if (Math.abs(dx) == Math.abs(dz) && dist > 6.0 && dist < 19.0) {
					tile = (Math.abs(dx) % 3 == 0) ? seaLantern : chiseledQuartz;
				} else {
					tile = ((dx + dz) & 1) == 0 ? quartz : prismarineBricks;
				}
				setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, FLOOR1_Y, PALACE_CZ + dz, tile);
			}
		}

		// 1B. Grand South Entrance Archway cut cleanly through the curved perimeter wall (Z=138..143, Y=3..10)
		for (int dz = 21; dz <= 26; dz++) {
			for (int dx = -3; dx <= 3; dx++) {
				for (int dy = 1; dy <= 8; dy++) {
					boolean archEdge = (Math.abs(dx) == 3) || (dy == 8) || (dy == 7 && Math.abs(dx) == 2);
					BlockState st = archEdge ? (dy % 3 == 0 ? seaLantern : chiseledQuartz) : water;
					setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, FLOOR1_Y + dy, PALACE_CZ + dz, st);
				}
			}
		}

		// 1C. Central Live-Activated PRISMARINE CONDUIT ROYAL FOUNTAIN at (PALACE_CX, Y=3..10, PALACE_CZ)
		//     Provides Water Breathing + Night Vision + Haste across the entire Atlantis Palace!
		for (int dz = -4; dz <= 4; dz++) {
			for (int dx = -4; dx <= 4; dx++) {
				int d2 = dx * dx + dz * dz;
				if (d2 >= 12 && d2 <= 20) {
					// Decorative outer fountain rim (Y=3) with Sea Pickle candelabra at cardinals
					setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, FLOOR1_Y + 1, PALACE_CZ + dz, darkPrismarine);
					if ((Math.abs(dx) == 4 && dz == 0) || (dx == 0 && Math.abs(dz) == 4)) {
						setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, FLOOR1_Y + 2, PALACE_CZ + dz, seaPickles);
					}
				} else if (d2 <= 11) {
					setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, FLOOR1_Y + 1, PALACE_CZ + dz, water);
				}
			}
		}
		// Valid 5x5 orthogonal double-ring Conduit Frame (24 activating prismarine/sea-lantern blocks) centered at Y=7!
		int conduitY = FLOOR1_Y + 5; // localY = 7
		for (int offset = -2; offset <= 2; offset++) {
			// X-Y vertical 5x5 prismarine ring
			setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + offset, conduitY - 2, PALACE_CZ, Math.abs(offset) == 2 ? seaLantern : prismarineBricks);
			setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + offset, conduitY + 2, PALACE_CZ, Math.abs(offset) == 2 ? seaLantern : prismarineBricks);
			setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX - 2, conduitY + offset, PALACE_CZ, Math.abs(offset) == 2 ? seaLantern : prismarineBricks);
			setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + 2, conduitY + offset, PALACE_CZ, Math.abs(offset) == 2 ? seaLantern : prismarineBricks);
			// Z-Y vertical 5x5 prismarine ring
			setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, conduitY - 2, PALACE_CZ + offset, Math.abs(offset) == 2 ? seaLantern : prismarineBricks);
			setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, conduitY + 2, PALACE_CZ + offset, Math.abs(offset) == 2 ? seaLantern : prismarineBricks);
			setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, conduitY + offset, PALACE_CZ - 2, Math.abs(offset) == 2 ? seaLantern : prismarineBricks);
			setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, conduitY + offset, PALACE_CZ + 2, Math.abs(offset) == 2 ? seaLantern : prismarineBricks);
		}
		// Ensure entire 3x3x3 cube around the Conduit is clean water so it activates immediately on load!
		for (int dy = -1; dy <= 1; dy++) {
			for (int dz = -1; dz <= 1; dz++) {
				for (int dx = -1; dx <= 1; dx++) {
					setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, conduitY + dy, PALACE_CZ + dz, water);
				}
			}
		}
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, conduitY, PALACE_CZ,
			Blocks.CONDUIT.defaultBlockState().setValue(ConduitBlock.WATERLOGGED, true));
		// Golden spire finial crowning the Conduit frame
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, conduitY + 3, PALACE_CZ, gold);
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, conduitY + 4, PALACE_CZ, amethystUp);

		// 1D. POSEIDON IMPERIAL THRONE DAIS on the North Side (Z = PALACE_CZ - 18 .. -10, facing South)
		int throneZ = PALACE_CZ - 15; // localZ = 102
		// Tier 1 semicircular platform (Y=3) + waterlogged Quartz front stairs
		for (int dz = -3; dz <= 4; dz++) {
			for (int dx = -6; dx <= 6; dx++) {
				if (dx * dx + dz * dz <= 40) {
					BlockState p = (dz == 4)
						? waterStair(Blocks.QUARTZ_STAIRS, Direction.NORTH, Half.BOTTOM)
						: ((Math.abs(dx) == 6 || dz == -3) ? gold : quartz);
					setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, FLOOR1_Y + 1, throneZ + dz, p);
				}
			}
		}
		// Tier 2 platform (Y=4) + front stairs
		for (int dz = -2; dz <= 2; dz++) {
			for (int dx = -4; dx <= 4; dx++) {
				BlockState p = (dz == 2)
					? waterStair(Blocks.QUARTZ_STAIRS, Direction.NORTH, Half.BOTTOM)
					: (Math.abs(dx) == 4 ? lapis : chiseledQuartz);
				setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, FLOOR1_Y + 2, throneZ + dz, p);
			}
		}
		// Tier 3 royal seat pedestal (Y=5)
		for (int dz = -2; dz <= 0; dz++) {
			for (int dx = -2; dx <= 2; dx++) {
				setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, FLOOR1_Y + 3, throneZ + dz,
					(dx == 0 && dz == 0) ? gold : darkPrismarine);
			}
		}
		// Sovereign Poseidon Throne Seat (Y=6..13)
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, FLOOR1_Y + 4, throneZ,
			waterStair(Blocks.QUARTZ_STAIRS, Direction.NORTH, Half.BOTTOM));
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX - 1, FLOOR1_Y + 4, throneZ, gold);
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + 1, FLOOR1_Y + 4, throneZ, gold);
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX - 1, FLOOR1_Y + 5, throneZ,
			Blocks.PRISMARINE_WALL.defaultBlockState().setValue(WallBlock.WATERLOGGED, true));
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + 1, FLOOR1_Y + 5, throneZ,
			Blocks.PRISMARINE_WALL.defaultBlockState().setValue(WallBlock.WATERLOGGED, true));
		// Monumental Throne Backrest & Gilded Trident Crown Canopy (Z = throneZ - 1, Y=6..14)
		for (int dx = -2; dx <= 2; dx++) {
			int maxH = (dx == 0) ? 12 : (Math.abs(dx) == 1 ? 10 : 8);
			for (int dy = 4; dy <= maxH; dy++) {
				BlockState back = (dx == 0 && dy == 7) ? seaLantern
					: (dy == maxH ? gold : (Math.abs(dx) == 1 ? lapis : darkPrismarine));
				setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, FLOOR1_Y + dy, throneZ - 1, back);
			}
		}
		// Golden Trident prongs crowning the throne
		for (int dx : new int[] { -2, 0, 2 }) {
			int topY = (dx == 0) ? FLOOR1_Y + 13 : FLOOR1_Y + 9;
			setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, topY, throneZ - 1,
				Blocks.LIGHTNING_ROD.defaultBlockState().setValue(LightningRodBlock.FACING, Direction.UP).setValue(LightningRodBlock.WATERLOGGED, true));
		}
		// Twin Royal Gilded Braziers + Twin Crown Treasure Vault Chests flanking the Throne
		for (int side : new int[] { -5, 5 }) {
			setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + side, FLOOR1_Y + 2, throneZ + 2, gold);
			setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + side, FLOOR1_Y + 3, throneZ + 2, seaLantern);
			setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + side, FLOOR1_Y + 4, throneZ + 2, amethystUp);
			placeWaterloggedVaultChest(level, chunkBox, random, ox + PALACE_CX + side, oy + FLOOR1_Y + 2, oz + throneZ - 1, Direction.SOUTH);
		}

		// 1E. 8 Monumental Floor-to-Ceiling Fluted Palace Columns (Y=3..31) at r=14, rotated 22.5° off cardinals
		int[][] columnOffsets = {
			{ 13, 5 }, { 5, 13 }, { -5, 13 }, { -13, 5 },
			{ -13, -5 }, { -5, -13 }, { 5, -13 }, { 13, -5 }
		};
		for (int[] col : columnOffsets) {
			int cx = PALACE_CX + col[0];
			int cz = PALACE_CZ + col[1];
			setLocal(level, chunkBox, cursor, ox, oy, oz, cx, FLOOR1_Y + 1, cz, darkPrismarine);
			setLocal(level, chunkBox, cursor, ox, oy, oz, cx, FLOOR1_Y + 2, cz, chiseledQuartz);
			for (int ly = FLOOR1_Y + 3; ly <= FLOOR1_Y + 27; ly++) {
				BlockState shaft = (ly == FLOOR1_Y + 7 || ly == FLOOR1_Y + 15 || ly == FLOOR1_Y + 23)
					? seaLantern
					: ((ly == FLOOR1_Y + 8 || ly == FLOOR1_Y + 16 || ly == FLOOR1_Y + 24) ? gold : quartzPillar);
				setLocal(level, chunkBox, cursor, ox, oy, oz, cx, ly, cz, shaft);
			}
			setLocal(level, chunkBox, cursor, ox, oy, oz, cx, FLOOR1_Y + 28, cz, gold);
			setLocal(level, chunkBox, cursor, ox, oy, oz, cx, FLOOR1_Y + 29, cz, darkPrismarine);
		}

		// 1F. Grand Tiered Crystal-and-Gold Hanging Palace Chandelier (Y=19..31) + 4 Diagonal Satellite Chandeliers
		buildGrandChandelier(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, FLOOR1_Y + 29, PALACE_CZ, true);
		for (int[] sat : new int[][] { { 10, 10 }, { -10, 10 }, { 10, -10 }, { -10, -10 } }) {
			buildGrandChandelier(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + sat[0], FLOOR1_Y + 29, PALACE_CZ + sat[1], false);
		}

		// 1G. WEST WING: Royal Underwater Banquet & Dining Gallery (X = PALACE_CX - 18 .. -15, Z = PALACE_CZ - 7 .. +7)
		int tableX = PALACE_CX - 16;
		BlockState fence = Blocks.DARK_OAK_FENCE.defaultBlockState().setValue(FenceBlock.WATERLOGGED, true);
		BlockState tableTop = Blocks.QUARTZ_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP).setValue(SlabBlock.WATERLOGGED, true);
		for (int dz = -6; dz <= 6; dz++) {
			if (Math.abs(dz) <= 1) continue; // Keep East-West avenue open!
			int tz = PALACE_CZ + dz;
			setLocal(level, chunkBox, cursor, ox, oy, oz, tableX, FLOOR1_Y + 1, tz,
				(Math.abs(dz) == 6 || Math.abs(dz) == 2) ? gold : fence);
			setLocal(level, chunkBox, cursor, ox, oy, oz, tableX, FLOOR1_Y + 2, tz, tableTop);
			if (Math.abs(dz) == 4) {
				setLocal(level, chunkBox, cursor, ox, oy, oz, tableX, FLOOR1_Y + 3, tz, seaPickles);
			}
			// Royal dining chairs facing the table
			if (Math.abs(dz) % 2 == 1) {
				setLocal(level, chunkBox, cursor, ox, oy, oz, tableX + 1, FLOOR1_Y + 1, tz,
					waterStair(Blocks.DARK_PRISMARINE_STAIRS, Direction.WEST, Half.BOTTOM));
				setLocal(level, chunkBox, cursor, ox, oy, oz, tableX - 1, FLOOR1_Y + 1, tz,
					waterStair(Blocks.DARK_PRISMARINE_STAIRS, Direction.EAST, Half.BOTTOM));
			}
		}

		// 1H. EAST WING: Grand Sunken Royal Library & Arcane Enchanting Alcove (X = PALACE_CX + 15 .. +18)
		int libX = PALACE_CX + 17;
		BlockState bookshelf = Blocks.BOOKSHELF.defaultBlockState();
		for (int dz = -6; dz <= 6; dz++) {
			if (Math.abs(dz) <= 1) continue;
			int lz = PALACE_CZ + dz;
			for (int dy = 1; dy <= 6; dy++) {
				BlockState st;
				if (Math.abs(dz) == 6 || Math.abs(dz) == 2) {
					st = (dy == 3 || dy == 6) ? seaLantern : darkPrismarine;
				} else if (dy == 6) {
					st = gold;
				} else {
					st = bookshelf;
				}
				setLocal(level, chunkBox, cursor, ox, oy, oz, libX, FLOOR1_Y + dy, lz, st);
			}
			if (Math.abs(dz) == 4) {
				setLocal(level, chunkBox, cursor, ox, oy, oz, libX - 2, FLOOR1_Y + 1, lz,
					Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.WEST));
			}
		}
		// Royal Enchanting Table flanked by bookshelves on the East alcove centerline
		setLocal(level, chunkBox, cursor, ox, oy, oz, libX - 2, FLOOR1_Y + 1, PALACE_CZ, Blocks.ENCHANTING_TABLE.defaultBlockState());
		setLocal(level, chunkBox, cursor, ox, oy, oz, libX, FLOOR1_Y + 1, PALACE_CZ, seaLantern);
		setLocal(level, chunkBox, cursor, ox, oy, oz, libX, FLOOR1_Y + 2, PALACE_CZ, amethystUp);

		// 1I. SOUTH-WEST & SOUTH-EAST ROYAL TREASURY PILES & ALCHEMY STATIONS
		for (int side : new int[] { -1, 1 }) {
			int px = PALACE_CX + side * 12;
			int pz = PALACE_CZ + 13;
			setLocal(level, chunkBox, cursor, ox, oy, oz, px, FLOOR1_Y + 1, pz, gold);
			setLocal(level, chunkBox, cursor, ox, oy, oz, px + side, FLOOR1_Y + 1, pz, lapis);
			setLocal(level, chunkBox, cursor, ox, oy, oz, px, FLOOR1_Y + 1, pz + 1, Blocks.EMERALD_BLOCK.defaultBlockState());
			setLocal(level, chunkBox, cursor, ox, oy, oz, px, FLOOR1_Y + 2, pz, seaLantern);
			placeWaterloggedVaultChest(level, chunkBox, random, ox + px - side, oy + FLOOR1_Y + 1, oz + pz, Direction.NORTH);
			setLocal(level, chunkBox, cursor, ox, oy, oz, px - side * 2, FLOOR1_Y + 1, pz, Blocks.BREWING_STAND.defaultBlockState());
		}
	}

	/**
	 * Floor 2 (Y=33..46, inner radius 10): Royal Council Chamber with circular map table, 8 thrones, & relic niches.
	 */
	private void buildFloor2RoyalCouncilHall(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		BlockPos.MutableBlockPos cursor,
		int ox,
		int oy,
		int oz
	) {
		BlockState quartz = Blocks.QUARTZ_BLOCK.defaultBlockState();
		BlockState darkPrismarine = Blocks.DARK_PRISMARINE.defaultBlockState();
		BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
		BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
		BlockState lapis = Blocks.LAPIS_BLOCK.defaultBlockState();
		BlockState bookshelf = Blocks.BOOKSHELF.defaultBlockState();
		BlockState seaPickles = Blocks.SEA_PICKLE.defaultBlockState()
			.setValue(SeaPickleBlock.PICKLES, 4)
			.setValue(SeaPickleBlock.WATERLOGGED, true);
		BlockState tableSlab = Blocks.DARK_PRISMARINE_SLAB.defaultBlockState()
			.setValue(SlabBlock.TYPE, SlabType.TOP)
			.setValue(SlabBlock.WATERLOGGED, true);

		// 2A. Radiant Star Mosaic Floor at Y=33 (r <= 9)
		for (int dz = -9; dz <= 9; dz++) {
			for (int dx = -9; dx <= 9; dx++) {
				int d2 = dx * dx + dz * dz;
				if (d2 > 82) continue;
				BlockState st;
				if (d2 <= 4) {
					st = (d2 == 0) ? seaLantern : gold;
				} else if (Math.abs(dx) == 0 || Math.abs(dz) == 0 || Math.abs(dx) == Math.abs(dz)) {
					st = (d2 >= 40 && d2 <= 52) ? seaLantern : lapis;
				} else {
					st = ((dx + dz) & 1) == 0 ? quartz : darkPrismarine;
				}
				setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, FLOOR2_Y, PALACE_CZ + dz, st);
			}
		}

		// 2B. Grand Circular Royal Council Table (r <= 3) + Sea Pickle Candelabra + 8 Quartz Council Thrones
		for (int dz = -3; dz <= 3; dz++) {
			for (int dx = -3; dx <= 3; dx++) {
				int d2 = dx * dx + dz * dz;
				if (d2 <= 10) {
					BlockState base = (d2 == 0) ? seaLantern : (d2 <= 2 ? lapis : tableSlab);
					setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, FLOOR2_Y + 1, PALACE_CZ + dz, base);
				}
			}
		}
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, FLOOR2_Y + 2, PALACE_CZ, seaPickles);
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + 2, FLOOR2_Y + 2, PALACE_CZ, seaPickles);
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX - 2, FLOOR2_Y + 2, PALACE_CZ, seaPickles);
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, FLOOR2_Y + 2, PALACE_CZ + 2, seaPickles);
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, FLOOR2_Y + 2, PALACE_CZ - 2, seaPickles);

		// 8 Council Chairs facing inward around r = 4..5
		int[][] chairs = {
			{ 4, 0, 0 }, { -4, 0, 1 }, { 0, 4, 2 }, { 0, -4, 3 },
			{ 3, 3, 2 }, { -3, 3, 2 }, { 3, -3, 3 }, { -3, -3, 3 }
		};
		Direction[] chairFacing = { Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH };
		for (int[] c : chairs) {
			setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + c[0], FLOOR2_Y + 1, PALACE_CZ + c[1],
				waterStair(Blocks.QUARTZ_STAIRS, chairFacing[c[2]], Half.BOTTOM));
		}

		// 2C. 4 Diagonal Perimeter Relic Niches (Bookshelves + Sea Lantern Pillars + Waterlogged Vault Chests)
		int[][] niches = { { 6, 6 }, { -6, 6 }, { 6, -6 }, { -6, -6 } };
		Direction[] nicheFacings = { Direction.WEST, Direction.EAST, Direction.WEST, Direction.EAST };
		for (int i = 0; i < niches.length; i++) {
			int nx = PALACE_CX + niches[i][0];
			int nz = PALACE_CZ + niches[i][1];
			int sx = Integer.signum(niches[i][0]);
			int sz = Integer.signum(niches[i][1]);
			placeWaterloggedVaultChest(level, chunkBox, random, ox + nx, oy + FLOOR2_Y + 1, oz + nz, nicheFacings[i]);
			for (int dy = 1; dy <= 5; dy++) {
				setLocal(level, chunkBox, cursor, ox, oy, oz, nx + sx, FLOOR2_Y + dy, nz, dy == 3 ? seaLantern : bookshelf);
				setLocal(level, chunkBox, cursor, ox, oy, oz, nx, FLOOR2_Y + dy, nz + sz, dy == 3 ? seaLantern : bookshelf);
			}
		}

		// 2D. Overhead Crystal Chandelier hanging from Y=47 ceiling
		buildCompactChandelier(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, FLOOR2_Y + 13, PALACE_CZ);
	}

	/**
	 * Floor 3 (Y=47..60, inner radius 10): Imperial Royal Chamber, Canopy Divan, & Golden Crown Treasury.
	 */
	private void buildFloor3ImperialSanctum(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		BlockPos.MutableBlockPos cursor,
		int ox,
		int oy,
		int oz
	) {
		BlockState quartz = Blocks.QUARTZ_BLOCK.defaultBlockState();
		BlockState quartzPillar = Blocks.QUARTZ_PILLAR.defaultBlockState();
		BlockState darkPrismarine = Blocks.DARK_PRISMARINE.defaultBlockState();
		BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
		BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
		BlockState lapis = Blocks.LAPIS_BLOCK.defaultBlockState();
		BlockState blueWool = Blocks.BLUE_WOOL.defaultBlockState();
		BlockState cyanGlass = Blocks.CYAN_STAINED_GLASS.defaultBlockState();
		BlockState amethystUp = Blocks.AMETHYST_CLUSTER.defaultBlockState()
			.setValue(AmethystClusterBlock.FACING, Direction.UP)
			.setValue(AmethystClusterBlock.WATERLOGGED, true);

		// 3A. Royal Gilded Floor Mosaic at Y=47 (r <= 9)
		for (int dz = -9; dz <= 9; dz++) {
			for (int dx = -9; dx <= 9; dx++) {
				int d2 = dx * dx + dz * dz;
				if (d2 > 82) continue;
				BlockState st;
				if (d2 <= 5) {
					st = (d2 == 0) ? seaLantern : lapis;
				} else if (d2 >= 52 && d2 <= 66) {
					st = ((dx + dz) & 1) == 0 ? gold : seaLantern;
				} else {
					st = ((dx + dz) & 1) == 0 ? quartz : darkPrismarine;
				}
				setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, FLOOR3_Y, PALACE_CZ + dz, st);
			}
		}

		// 3B. Grand Four-Poster Royal Canopy Divan on the North Side (Z = PALACE_CZ - 7 .. -4)
		int bedZ = PALACE_CZ - 5;
		for (int dz = -2; dz <= 1; dz++) {
			for (int dx = -2; dx <= 2; dx++) {
				boolean corner = (Math.abs(dx) == 2 && (dz == -2 || dz == 1));
				if (corner) {
					// Four gilded quartz canopy posts (Y=48..53)
					for (int dy = 1; dy <= 5; dy++) {
						setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, FLOOR3_Y + dy, bedZ + dz,
							dy == 5 ? seaLantern : (dy == 1 ? gold : quartzPillar));
					}
				} else if (Math.abs(dx) <= 1 && dz >= -1 && dz <= 0) {
					setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, FLOOR3_Y + 1, bedZ + dz,
						dz == -1 ? Blocks.WHITE_WOOL.defaultBlockState() : blueWool);
				} else {
					setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, FLOOR3_Y + 1, bedZ + dz,
						Blocks.QUARTZ_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM).setValue(SlabBlock.WATERLOGGED, true));
				}
				// Translucent cyan crystal canopy roof at Y=53
				setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + dx, FLOOR3_Y + 6, bedZ + dz,
					(Math.abs(dx) == 2 || dz == -2 || dz == 1) ? gold : cyanGlass);
			}
		}

		// 3C. Central Imperial Treasure Pedestal + Glowing Crystal Orb
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, FLOOR3_Y + 1, PALACE_CZ, gold);
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, FLOOR3_Y + 2, PALACE_CZ, seaLantern);
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, FLOOR3_Y + 3, PALACE_CZ, amethystUp);

		// 3D. 4 Royal Vault Chests & Treasure Hoards around the Sanctum (South & Diagonals)
		int[][] vaults = { { 5, 5 }, { -5, 5 }, { 5, -5 }, { -5, -5 } };
		for (int[] v : vaults) {
			int vx = PALACE_CX + v[0];
			int vz = PALACE_CZ + v[1];
			placeWaterloggedVaultChest(level, chunkBox, random, ox + vx, oy + FLOOR3_Y + 1, oz + vz,
				v[1] > 0 ? Direction.NORTH : Direction.SOUTH);
			setLocal(level, chunkBox, cursor, ox, oy, oz, vx + Integer.signum(v[0]), FLOOR3_Y + 1, vz, gold);
			setLocal(level, chunkBox, cursor, ox, oy, oz, vx, FLOOR3_Y + 1, vz + Integer.signum(v[1]),
				Blocks.DIAMOND_BLOCK.defaultBlockState());
		}

		// Royal Jukebox & Enchanting Study on South side
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX - 2, FLOOR3_Y + 1, PALACE_CZ + 6, Blocks.JUKEBOX.defaultBlockState());
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, FLOOR3_Y + 1, PALACE_CZ + 6, Blocks.ENCHANTING_TABLE.defaultBlockState());
		setLocal(level, chunkBox, cursor, ox, oy, oz, PALACE_CX + 2, FLOOR3_Y + 1, PALACE_CZ + 6, Blocks.BREWING_STAND.defaultBlockState());

		// 3E. Grand Crown Chandelier hanging from Y=61 dome vault
		buildCompactChandelier(level, chunkBox, cursor, ox, oy, oz, PALACE_CX, FLOOR3_Y + 13, PALACE_CZ);
	}

	/**
	 * Connects Floor 1 (Y=2) -> Floor 2 (Y=33) -> Floor 3 (Y=47) with twin framed underwater vertical shafts:
	 * - West Shaft (PALACE_CX - 7, PALACE_CZ): Soul Sand upward bubble-column stream!
	 * - East Shaft (PALACE_CX + 7, PALACE_CZ): Calm Sea-Lantern lit swim-down water shaft (zero Magma Blocks!).
	 */
	private void buildVerticalBubbleElevators(
		WorldGenLevel level,
		BoundingBox chunkBox,
		BlockPos.MutableBlockPos cursor,
		int ox,
		int oy,
		int oz
	) {
		BlockState water = Blocks.WATER.defaultBlockState();
		BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
		BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
		BlockState glass = Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState();

		int[][] shafts = { { PALACE_CX - 7, PALACE_CZ, 1 }, { PALACE_CX + 7, PALACE_CZ, 0 } };
		for (int[] s : shafts) {
			int sx = s[0];
			int sz = s[1];
			boolean upward = (s[2] == 1);
			// Base block at Floor 1 (Y=2): Soul Sand for upward stream, glowing Sea Lantern for calm descend shaft (no Magma)
			setLocal(level, chunkBox, cursor, ox, oy, oz, sx, FLOOR1_Y, sz,
				upward ? Blocks.SOUL_SAND.defaultBlockState() : seaLantern);
			// Open vertical water shaft punching cleanly through Floor 2 (Y=32..33) & Floor 3 (Y=47) up to Y=55
			for (int ly = FLOOR1_Y + 1; ly <= FLOOR3_Y + 8; ly++) {
				setLocal(level, chunkBox, cursor, ox, oy, oz, sx, ly, sz, water);
				// Corner glass/gold guide trim on each floor deck so elevators look built-in and royal
				if (ly == FLOOR1_Y + 1 || ly == FLOOR2_Y + 1 || ly == FLOOR3_Y + 1) {
					setLocal(level, chunkBox, cursor, ox, oy, oz, sx - 1, ly - 1, sz - 1, seaLantern);
					setLocal(level, chunkBox, cursor, ox, oy, oz, sx + 1, ly - 1, sz - 1, seaLantern);
					setLocal(level, chunkBox, cursor, ox, oy, oz, sx - 1, ly - 1, sz + 1, seaLantern);
					setLocal(level, chunkBox, cursor, ox, oy, oz, sx + 1, ly - 1, sz + 1, seaLantern);
				} else if (ly % 6 == 0) {
					setLocal(level, chunkBox, cursor, ox, oy, oz, sx - 1, ly, sz - 1, glass);
					setLocal(level, chunkBox, cursor, ox, oy, oz, sx + 1, ly, sz + 1, gold);
				}
			}
		}
	}

	private void buildGrandChandelier(
		WorldGenLevel level,
		BoundingBox chunkBox,
		BlockPos.MutableBlockPos cursor,
		int ox,
		int oy,
		int oz,
		int cx,
		int ceilingY,
		int cz,
		boolean giant
	) {
		BlockState chain = Blocks.CHAIN.defaultBlockState().setValue(ChainBlock.WATERLOGGED, true);
		BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
		BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
		BlockState glass = Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState();
		BlockState lantern = Blocks.SOUL_LANTERN.defaultBlockState()
			.setValue(LanternBlock.HANGING, true)
			.setValue(LanternBlock.WATERLOGGED, true);

		int drop = giant ? 11 : 6;
		for (int dy = 0; dy <= drop; dy++) {
			setLocal(level, chunkBox, cursor, ox, oy, oz, cx, ceilingY - dy, cz,
				(dy == 0 || dy == drop) ? gold : (dy == drop - 2 ? seaLantern : chain));
		}
		setLocal(level, chunkBox, cursor, ox, oy, oz, cx, ceilingY - drop - 1, cz, seaLantern);

		int ringR = giant ? 5 : 2;
		int ringY = ceilingY - (giant ? 6 : 4);
		for (int dz = -ringR; dz <= ringR; dz++) {
			for (int dx = -ringR; dx <= ringR; dx++) {
				int d2 = dx * dx + dz * dz;
				if (d2 >= (ringR - 1) * (ringR - 1) + 1 && d2 <= ringR * ringR + 1) {
					boolean lamp = (dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz));
					setLocal(level, chunkBox, cursor, ox, oy, oz, cx + dx, ringY, cz + dz, lamp ? seaLantern : gold);
					if (lamp) {
						setLocal(level, chunkBox, cursor, ox, oy, oz, cx + dx, ringY - 1, cz + dz, lantern);
						setLocal(level, chunkBox, cursor, ox, oy, oz, cx + dx, ringY + 1, cz + dz, glass);
					}
				}
			}
		}
		if (giant) {
			// Second smaller glowing crown tier below the main ring
			int lowerY = ceilingY - 9;
			for (int[] arm : new int[][] { { 2, 0 }, { -2, 0 }, { 0, 2 }, { 0, -2 }, { 2, 2 }, { -2, 2 }, { 2, -2 }, { -2, -2 } }) {
				setLocal(level, chunkBox, cursor, ox, oy, oz, cx + arm[0], lowerY, cz + arm[1], seaLantern);
				setLocal(level, chunkBox, cursor, ox, oy, oz, cx + arm[0], lowerY - 1, cz + arm[1], lantern);
			}
		}
	}

	private void buildCompactChandelier(
		WorldGenLevel level,
		BoundingBox chunkBox,
		BlockPos.MutableBlockPos cursor,
		int ox,
		int oy,
		int oz,
		int cx,
		int ceilingY,
		int cz
	) {
		buildGrandChandelier(level, chunkBox, cursor, ox, oy, oz, cx, ceilingY, cz, false);
	}

	/**
	 * Furnishes each of the 4 Cardinal Prismarine Towers at deck Y=51 with royal glowing plinths & Vault Chests.
	 */
	private void buildCardinalTowerShrines(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		BlockPos.MutableBlockPos cursor,
		int ox,
		int oy,
		int oz
	) {
		BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
		BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
		BlockState lapis = Blocks.LAPIS_BLOCK.defaultBlockState();
		BlockState amethystUp = Blocks.AMETHYST_CLUSTER.defaultBlockState()
			.setValue(AmethystClusterBlock.FACING, Direction.UP)
			.setValue(AmethystClusterBlock.WATERLOGGED, true);

		for (int[] t : TOWER_CENTERS) {
			int tx = t[0];
			int tz = t[1];
			if (chunkBox.maxX() < ox + tx - 4 || chunkBox.minX() > ox + tx + 4
				|| chunkBox.maxZ() < oz + tz - 4 || chunkBox.minZ() > oz + tz + 4) {
				continue;
			}
			int deckY = 51;
			for (int dz = -2; dz <= 2; dz++) {
				for (int dx = -2; dx <= 2; dx++) {
					setLocal(level, chunkBox, cursor, ox, oy, oz, tx + dx, deckY, tz + dz,
						(dx == 0 && dz == 0) ? seaLantern : ((Math.abs(dx) == 2 || Math.abs(dz) == 2) ? gold : lapis));
				}
			}
			setLocal(level, chunkBox, cursor, ox, oy, oz, tx, deckY + 1, tz, gold);
			setLocal(level, chunkBox, cursor, ox, oy, oz, tx, deckY + 2, tz, seaLantern);
			setLocal(level, chunkBox, cursor, ox, oy, oz, tx, deckY + 3, tz, amethystUp);
			placeWaterloggedVaultChest(level, chunkBox, random, ox + tx + 2, oy + deckY + 1, oz + tz, Direction.WEST);
			placeWaterloggedVaultChest(level, chunkBox, random, ox + tx - 2, oy + deckY + 1, oz + tz, Direction.EAST);
		}
	}

	private void spawnPalaceGuardians(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		int ox,
		int oy,
		int oz,
		int seaLevel
	) {
		// Sovereign Sea-God Boss POSEIDON reigning directly before the Imperial Throne Dais inside Floor 1 Rotunda (atomic WasSpawned=1b guard)
		BlockPos poseidonPos = new BlockPos(ox + PALACE_CX, oy + FLOOR1_Y + 4, oz + PALACE_CZ - 10);
		if (chunkBox.isInside(poseidonPos) && BossSpawnSavedData.tryClaim(level, "chroniclekeeps:poseidon", poseidonPos)) {
			PoseidonEntity poseidon = ModEntities.POSEIDON.create(level.getLevel());
			if (poseidon != null) {
				poseidon.setPersistenceRequired();
				poseidon.markStructureSpawned();
				poseidon.setHomeAnchor(poseidonPos.getX() + 0.5, poseidonPos.getY() + 1.0, poseidonPos.getZ() + 0.5);
				poseidon.moveTo(poseidonPos.getX() + 0.5, poseidonPos.getY() + 0.5, poseidonPos.getZ() + 0.5, 0.0f, 0.0f);
				poseidon.finalizeSpawn(level, level.getCurrentDifficultyAt(poseidonPos), MobSpawnType.STRUCTURE, null);
				level.addFreshEntityWithPassengers(poseidon);
			}
		}

		// 4 initial prowling Giant Atlantis Megalodons circling the palace & avenues in deep open water (persistent until hunted; natural spawns replenish up to 6!)
		int[][] megalodonOffsets = {
			{ 48, 96, 48 }, { -48, 96, 48 }, { 48, 96, -48 }, { -48, 96, -48 }
		};
		for (int[] off : megalodonOffsets) {
			BlockPos mPos = new BlockPos(ox + PALACE_CX + off[0], Math.min(oy + off[1], seaLevel - 8), oz + PALACE_CZ + off[2]);
			if (chunkBox.isInside(mPos)) {
				MegalodonEntity megalodon = ModEntities.MEGALODON.create(level.getLevel());
				if (megalodon != null) {
					megalodon.setPersistenceRequired();
					megalodon.setAtlantisTerritory(this.boundingBox, seaLevel);
					megalodon.moveTo(mPos.getX() + 0.5, mPos.getY() + 0.5, mPos.getZ() + 0.5, random.nextFloat() * 360.0f, 0.0f);
					megalodon.finalizeSpawn(level, level.getCurrentDifficultyAt(mPos), MobSpawnType.STRUCTURE, null);
					level.addFreshEntityWithPassengers(megalodon);
				}
			}
		}
	}

	private static BlockState waterStair(Block stairBlock, Direction facing, Half half) {
		return stairBlock.defaultBlockState()
			.setValue(StairBlock.FACING, facing)
			.setValue(StairBlock.HALF, half)
			.setValue(StairBlock.WATERLOGGED, true);
	}

	private static void placeWaterloggedVaultChest(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		int wx,
		int wy,
		int wz,
		Direction facing
	) {
		if (!chunkBox.isInside(wx, wy, wz)) {
			return;
		}
		BlockPos pos = new BlockPos(wx, wy, wz);
		BlockState chest = Blocks.CHEST.defaultBlockState()
			.setValue(ChestBlock.FACING, facing)
			.setValue(ChestBlock.WATERLOGGED, true);
		level.setBlock(pos, chest, Block.UPDATE_CLIENTS);
		RandomizableContainer.setBlockEntityLootTable(level, random, pos, ModLootTables.ATLANTIS_CITY);
	}

	private static void setLocal(
		WorldGenLevel level,
		BoundingBox chunkBox,
		BlockPos.MutableBlockPos cursor,
		int ox,
		int oy,
		int oz,
		int lx,
		int ly,
		int lz,
		BlockState state
	) {
		int wx = ox + lx;
		int wy = oy + ly;
		int wz = oz + lz;
		if (chunkBox.isInside(wx, wy, wz)) {
			cursor.set(wx, wy, wz);
			level.setBlock(cursor, state, Block.UPDATE_CLIENTS);
		}
	}
}

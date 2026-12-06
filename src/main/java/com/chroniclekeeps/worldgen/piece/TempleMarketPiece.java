package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.registry.ModLootTables;
import com.chroniclekeeps.registry.ModStructurePieces;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Piece 4 of Temple of Sand (West Terrace):
 * Market Zone bazaar plaza with octagonal acacia-domed gazebo, colorful striped merchant stalls,
 * Enchant Zone crenellated library pavilion with gold merlon accents, cliffside sandstone aqueduct
 * discharging a waterfall into the oasis canal, and outer corner Tapestry Watchtower.
 */
public class TempleMarketPiece extends TemplePieceBase {
	public TempleMarketPiece(int x, int baseY, int z) {
		// Width 18 (x..x+17), Height 52 (baseY-4..baseY+47; plaza at localY=11, upper terrace at localY=18), Depth 39 (z..z+38)
		super(ModStructurePieces.TEMPLE_MARKET, 3, new BoundingBox(x, baseY - 4, z, x + 17, baseY + 47, z + 38));
	}

	public TempleMarketPiece(CompoundTag tag) {
		super(ModStructurePieces.TEMPLE_MARKET, tag);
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
		this.generateAirBox(level, chunkBox, 0, 12, 0, 17, 51, 38);
		this.fillFoundation(level, chunkBox, 0, 17, 0, 38, 0, Blocks.SANDSTONE.defaultBlockState());

		// === OASIS WATER CANAL OUTFLOW & WATERFALL BASIN (z=4..8, y=4) ===
		for (int x = 0; x <= 17; x++) {
			for (int z = 4; z <= 8; z++) {
				this.generateBox(level, chunkBox, x, 1, z, x, 2, z, Blocks.SANDSTONE.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState(), false);
				this.placeBlock(level, Blocks.WATER.defaultBlockState(), x, 3, z, chunkBox);
				this.placeBlock(level, Blocks.WATER.defaultBlockState(), x, 4, z, chunkBox);
			}
		}

		// === MARKET PLAZA TERRACE DECK (x=3..17, z=2..24, y=11) ===
		// Solid retaining base outside the water canal channel (z=4..8 spans arched bridge deck!)
		this.generateBox(level, chunkBox, 2, 1, 0, 17, 10, 3, false, random, DESERT_MASONRY);
		this.generateBox(level, chunkBox, 2, 1, 9, 17, 10, 24, false, random, DESERT_MASONRY);
		this.generateBox(level, chunkBox, 2, 10, 4, 17, 11, 8, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState(), false);
		this.placeCourtyardGridFloor(level, chunkBox, random, 3, 17, 2, 24, 11);

		// Crenellated outer market balcony parapet along North (z=2) & West (x=3)
		for (int x = 3; x <= 17; x++) {
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), x, 12, 2, chunkBox);
			if (x % 2 == 1) {
				this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), x, 13, 2, chunkBox);
			}
		}

		// === CLIFFSIDE ARCHED SANDSTONE AQUEDUCT & WATERFALL (x=0..2, z=2..26) ===
		for (int z = 2; z <= 26; z++) {
			boolean pillar = (z % 4 == 2);
			for (int y = 5; y <= 13; y++) {
				if (pillar || y >= 12) {
					this.placeBlock(level, texturedSandstone(random), 0, y, z, chunkBox);
					this.placeBlock(level, texturedSandstone(random), 2, y, z, chunkBox);
				}
				if (y == 12 || y == 13) {
					this.placeBlock(level, Blocks.SANDSTONE.defaultBlockState(), 1, y, z, chunkBox);
				}
			}
			// Aqueduct water channel at y=14 flowing from z=26 toward waterfall spill at z=6
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 0, 14, z, chunkBox);
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 2, 14, z, chunkBox);
			if (z >= 6) {
				this.placeBlock(level, Blocks.WATER.defaultBlockState(), 1, 14, z, chunkBox);
			}
		}
		// Vertical cascading waterfall plunging from aqueduct into oasis lagoon (x=1, z=5..6, y=5..14)
		this.placeBlock(level, Blocks.AIR.defaultBlockState(), 1, 13, 6, chunkBox);
		this.placeBlock(level, Blocks.AIR.defaultBlockState(), 1, 12, 6, chunkBox);
		for (int y = 5; y <= 14; y++) {
			this.placeBlock(level, Blocks.WATER.defaultBlockState(), 1, y, 6, chunkBox);
		}

		// === CENTRAL OCTAGONAL ACACIA-DOMED MARKET GAZEBO (centered x=9, z=11, y=11..24) ===
		this.buildMarketGazebo(level, chunkBox, random, 9, 11, 11);

		// === 6 STRIPED COLORFUL BAZAAR STALLS (matching Screenshot 4!) ===
		this.buildMarketStall(level, chunkBox, random, 4, 12, 3, Blocks.RED_CARPET, false, ModLootTables.TEMPLE_BAZAAR);
		this.buildMarketStall(level, chunkBox, random, 10, 12, 3, Blocks.PURPLE_CARPET, false, ModLootTables.TEMPLE_BAZAAR);
		this.buildMarketStall(level, chunkBox, random, 4, 12, 16, Blocks.LIME_CARPET, true, ModLootTables.TEMPLE_BAZAAR);
		this.buildMarketStall(level, chunkBox, random, 4, 12, 21, Blocks.ORANGE_CARPET, false, ModLootTables.TEMPLE_BAZAAR);
		this.buildMarketStall(level, chunkBox, random, 14, 12, 9, Blocks.CYAN_CARPET, true, ModLootTables.TEMPLE_BAZAAR);
		this.buildMarketStall(level, chunkBox, random, 8, 12, 17, Blocks.YELLOW_CARPET, true, ModLootTables.TEMPLE_BAZAAR);

		// Ornamental Citrus Cypress trees in Market Plaza
		this.buildCitrusTree(level, chunkBox, 15, 12, 5, 6);
		this.buildCitrusTree(level, chunkBox, 4, 12, 10, 7);

		// === ENCHANT ZONE PAVILION (x=11..17, z=18..24, y=11..18, matching Screenshot 6!) ===
		this.generateBox(level, chunkBox, 11, 12, 18, 17, 16, 24, false, random, DESERT_MASONRY);
		this.generateAirBox(level, chunkBox, 12, 12, 19, 16, 15, 23);
		this.generateBox(level, chunkBox, 12, 11, 19, 16, 11, 23, Blocks.BIRCH_PLANKS.defaultBlockState(), Blocks.BIRCH_PLANKS.defaultBlockState(), false);
		// Open doorway facing Market Plaza (West at x=11, z=21)
		this.generateAirBox(level, chunkBox, 11, 12, 20, 11, 14, 22);
		// Window openings with oak trapdoor shutters
		BlockState openShutter = Blocks.OAK_TRAPDOOR.defaultBlockState()
			.setValue(TrapDoorBlock.FACING, Direction.NORTH)
			.setValue(TrapDoorBlock.HALF, Half.BOTTOM)
			.setValue(TrapDoorBlock.OPEN, false);
		this.generateAirBox(level, chunkBox, 13, 13, 18, 15, 14, 18);
		this.placeBlock(level, openShutter, 13, 13, 18, chunkBox);
		this.placeBlock(level, openShutter, 15, 13, 18, chunkBox);
		// Crenellated roof parapet with signature GOLD_BLOCK corner merlon accents!
		for (int x = 11; x <= 17; x++) {
			for (int z = 18; z <= 24; z++) {
				this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), x, 16, z, chunkBox);
				boolean edge = (x == 11 || x == 17 || z == 18 || z == 24);
				boolean corner = ((x == 11 || x == 17) && (z == 18 || z == 24));
				if (edge && ((x + z) % 2 == 0)) {
					this.placeBlock(
						level,
						corner ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.SMOOTH_SANDSTONE.defaultBlockState(),
						x, 17, z, chunkBox
					);
				}
			}
		}
		// Working Enchanting Table & Bookshelf ring inside Enchant Zone
		this.placeBlock(level, Blocks.ENCHANTING_TABLE.defaultBlockState(), 14, 12, 21, chunkBox);
		for (int y = 12; y <= 13; y++) {
			this.placeBlock(level, Blocks.BOOKSHELF.defaultBlockState(), 16, y, 20, chunkBox);
			this.placeBlock(level, Blocks.BOOKSHELF.defaultBlockState(), 16, y, 21, chunkBox);
			this.placeBlock(level, Blocks.BOOKSHELF.defaultBlockState(), 16, y, 22, chunkBox);
			this.placeBlock(level, Blocks.BOOKSHELF.defaultBlockState(), 13, y, 23, chunkBox);
			this.placeBlock(level, Blocks.BOOKSHELF.defaultBlockState(), 14, y, 23, chunkBox);
			this.placeBlock(level, Blocks.BOOKSHELF.defaultBlockState(), 15, y, 23, chunkBox);
		}
		this.placeLantern(level, chunkBox, 14, 15, 21, true, false);

		// === UPPER TERRACE, CONNECTING STAIRS & OUTER CORNER TAPESTRY WATCHTOWER (z=25..38) ===
		this.generateBox(level, chunkBox, 0, 1, 25, 17, 18, 38, false, random, DESERT_MASONRY);
		this.placeCourtyardGridFloor(level, chunkBox, random, 0, 17, 25, 38, 18);

		// Stairs climbing from Market Plaza (y=11, z=24) up to Upper Terrace (y=18, z=31) connecting to Courtyard!
		for (int step = 0; step < 7; step++) {
			int sz = 25 + step;
			int sy = 12 + step;
			this.generateAirBox(level, chunkBox, 12, sy + 1, sz, 16, 22, sz);
			for (int x = 12; x <= 16; x++) {
				this.placeStair(level, chunkBox, x, sy, sz, Blocks.SANDSTONE_STAIRS, Direction.SOUTH, Half.BOTTOM);
			}
		}
		// Clear walkable upper landing (x=11..17, z=30..35, y=19..23) aligning flush with Courtyard West arch!
		this.generateAirBox(level, chunkBox, 11, 19, 30, 17, 23, 35);

		// Third Iconic Square Tapestry Watchtower overlooking Market Zone (x=2..10, z=28..36, y=18..40)
		this.buildTapestryTower(level, chunkBox, random, 2, 18, 28, 9, 22, true, true, true, false);
		this.generateAirBox(level, chunkBox, 10, 19, 32, 10, 21, 32);

		// Coastal palm on lower NW oasis bank
		this.buildPalmTree(level, chunkBox, random, 4, 5, 1, 7, Direction.EAST);
	}

	private void buildMarketGazebo(WorldGenLevel level, BoundingBox chunkBox, RandomSource random, int gx, int baseY, int gz) {
		// Octagonal stepped sandstone dais (radius 3)
		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -3; dz <= 3; dz++) {
				if (Math.abs(dx) + Math.abs(dz) <= 4) {
					this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), gx + dx, baseY, gz + dz, chunkBox);
					this.placeBlock(level, Blocks.CUT_SANDSTONE.defaultBlockState(), gx + dx, baseY + 6, gz + dz, chunkBox);
				}
			}
		}
		// 8 octagonal sandstone arch columns (y=baseY+1..baseY+5)
		int[][] cols = {
			{ -3, -1 }, { -3, 1 }, { 3, -1 }, { 3, 1 },
			{ -1, -3 }, { 1, -3 }, { -1, 3 }, { 1, 3 },
			{ -2, -2 }, { 2, -2 }, { -2, 2 }, { 2, 2 }
		};
		for (int[] c : cols) {
			for (int y = baseY + 1; y <= baseY + 5; y++) {
				if (Math.abs(c[0]) == 2 && Math.abs(c[1]) == 2) {
					this.placeBlock(level, texturedSandstone(random), gx + c[0], y, gz + c[1], chunkBox);
				} else if (y == baseY + 5) {
					this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), gx + c[0], y, gz + c[1], chunkBox);
				}
			}
		}
		// Crenellated gazebo rim (y=baseY+7)
		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -3; dz <= 3; dz++) {
				int manhattan = Math.abs(dx) + Math.abs(dz);
				if (manhattan == 4 || (Math.abs(dx) == 3 && dz == 0) || (Math.abs(dz) == 3 && dx == 0)) {
					this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), gx + dx, baseY + 7, gz + dz, chunkBox);
				}
			}
		}
		// Iconic stepped ribbed acacia dome atop gazebo (no flag, sandstone cap)
		this.buildRibbedDome(level, chunkBox, random, gx, baseY + 7, gz, 3, 5, false);
		this.placeLantern(level, chunkBox, gx, baseY + 5, gz, true, false);
		this.placeBlock(level, Blocks.GOLD_BLOCK.defaultBlockState(), gx, baseY, gz, chunkBox);
	}
}

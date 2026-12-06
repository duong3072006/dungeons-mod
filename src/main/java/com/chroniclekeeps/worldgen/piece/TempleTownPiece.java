package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.registry.ModLootTables;
import com.chroniclekeeps.registry.ModStructurePieces;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Piece 5 of Temple of Sand (East Terrace):
 * Terraced Middle Eastern desert town quarter with waterfront Lighthouse/Belfry Minaret,
 * oasis fountain headwater feeding the Spawn 2 canal, blacksmith forge nook, 3 furnished
 * flat-roofed crenellated desert townhouses with rooftop gardens, and a dense coastal palm grove.
 */
public class TempleTownPiece extends TemplePieceBase {
	public TempleTownPiece(int x, int baseY, int z) {
		// Width 18 (x..x+17), Height 44 (baseY-4..baseY+39; plaza at localY=11, upper terrace at localY=18), Depth 43 (z..z+42)
		super(ModStructurePieces.TEMPLE_TOWN, 4, new BoundingBox(x, baseY - 4, z, x + 17, baseY + 39, z + 42));
	}

	public TempleTownPiece(CompoundTag tag) {
		super(ModStructurePieces.TEMPLE_TOWN, tag);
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
		this.generateAirBox(level, chunkBox, 0, 5, 0, 17, 43, 42);
		this.fillFoundation(level, chunkBox, 0, 17, 0, 42, 0, Blocks.SANDSTONE.defaultBlockState());

		// === SANDY WATERFRONT SHORE & OASIS CANAL HEADWATER (z=0..14) ===
		for (int x = 0; x <= 17; x++) {
			for (int z = 0; z <= 13; z++) {
				boolean canal = (x <= 10 && z >= 8 && z <= 12);
				if (canal) {
					this.generateBox(level, chunkBox, x, 1, z, x, 2, z, Blocks.SANDSTONE.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState(), false);
					this.placeBlock(level, Blocks.WATER.defaultBlockState(), x, 3, z, chunkBox);
					this.placeBlock(level, Blocks.WATER.defaultBlockState(), x, 4, z, chunkBox);
				} else {
					int h = 4 + Math.max(0, (z - 4) / 3);
					this.generateBox(level, chunkBox, x, 1, z, x, h - 1, z, Blocks.SANDSTONE.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState(), false);
					this.placeBlock(level, Blocks.SAND.defaultBlockState(), x, h, z, chunkBox);
				}
			}
		}

		// === WATERFRONT LIGHTHOUSE / BELFRY MINARET (x=8..14, z=1..7, y=5..28, matching Screenshot 1!) ===
		this.buildCoastalLighthouse(level, chunkBox, random, 11, 5, 4);

		// === MID-LEVEL TOWN PLAZA & OASIS FOUNTAIN (x=0..14, z=8..26, y=11) ===
		// Connects flush to Spawn 2 East bridge at x=0, z=8..12, y=11
		this.generateBox(level, chunkBox, 0, 10, 8, 12, 11, 12, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState(), false);
		this.generateBox(level, chunkBox, 0, 1, 13, 15, 11, 27, false, random, DESERT_MASONRY);
		this.placeCourtyardGridFloor(level, chunkBox, random, 0, 14, 8, 26, 11);

		// Decorative Sandstone Oasis Fountain (x=3..7, z=14..18, y=11..15)
		this.generateBox(level, chunkBox, 3, 12, 14, 7, 12, 18, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.WATER.defaultBlockState(), false);
		this.placeBlock(level, Blocks.CHISELED_SANDSTONE.defaultBlockState(), 5, 12, 16, chunkBox);
		this.placeBlock(level, Blocks.SANDSTONE_WALL.defaultBlockState(), 5, 13, 16, chunkBox);
		this.placeBlock(level, Blocks.WATER.defaultBlockState(), 5, 14, 16, chunkBox);
		this.placeLantern(level, chunkBox, 3, 13, 14, false, false);
		this.placeLantern(level, chunkBox, 7, 13, 18, false, false);

		// Blacksmith Forge Nook along town plaza (x=2..6, z=21..24, y=12)
		this.placeBlock(level, Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING, Direction.NORTH), 3, 12, 23, chunkBox);
		this.placeBlock(level, Blocks.ANVIL.defaultBlockState().setValue(AnvilBlock.FACING, Direction.EAST), 4, 12, 23, chunkBox);
		this.placeBlock(level, Blocks.CAULDRON.defaultBlockState(), 5, 12, 23, chunkBox);
		this.placeLitCampfire(level, chunkBox, 3, 12, 22, false);
		this.placeLootBarrel(level, chunkBox, random, 6, 12, 23, Direction.UP, ModLootTables.TEMPLE_BAZAAR);

		// === DESERT TOWNHOUSE 1 (Lower East Side: x=8..15, z=15..22, y=11..17) ===
		this.buildDesertHouse(level, chunkBox, random, 8, 11, 15, 7, 6, 7, Direction.WEST);

		// === UPPER TERRACE, TOWN STAIRS TO COURTYARD & TOWNHOUSES 2-3 (z=27..42, y=18) ===
		this.generateBox(level, chunkBox, 0, 1, 27, 16, 18, 42, false, random, DESERT_MASONRY);
		this.placeCourtyardGridFloor(level, chunkBox, random, 0, 15, 27, 42, 18);

		// Walkable staircase climbing from Town Plaza (y=11, z=26) up to Upper Terrace (y=18, z=33)
		for (int step = 0; step < 7; step++) {
			int sz = 27 + step;
			int sy = 12 + step;
			this.generateAirBox(level, chunkBox, 1, sy + 1, sz, 5, 22, sz);
			for (int x = 1; x <= 5; x++) {
				this.placeStair(level, chunkBox, x, sy, sz, Blocks.SANDSTONE_STAIRS, Direction.SOUTH, Half.BOTTOM);
			}
		}
		// Open landing connecting flush at x=0, z=33..37 into Courtyard East arched passage!
		this.generateAirBox(level, chunkBox, 0, 19, 33, 6, 23, 38);

		// Desert Townhouse 2 (Upper East: x=7..15, z=28..35, y=18..25)
		this.buildDesertHouse(level, chunkBox, random, 7, 18, 28, 8, 6, 7, Direction.WEST);

		// Desert Townhouse 3 (Upper South-East Corner Tower House: x=6..14, z=36..42, y=18..27)
		this.buildDesertHouse(level, chunkBox, random, 6, 18, 36, 8, 8, 6, Direction.NORTH);

		// === COASTAL PALM GROVE & CITRUS ACCENTS ===
		this.buildPalmTree(level, chunkBox, random, 14, 6, 9, 8, Direction.WEST);
		this.buildPalmTree(level, chunkBox, random, 14, 6, 13, 7, Direction.WEST);
		this.buildPalmTree(level, chunkBox, random, 14, 12, 24, 7, Direction.WEST);
		this.buildPalmTree(level, chunkBox, random, 4, 6, 4, 7, Direction.EAST);
		this.buildCitrusTree(level, chunkBox, 2, 19, 39, 6);

		// Town Patrol Defender
		this.spawnDefender(level, chunkBox, random, 8, 12, 12, EntityType.HUSK, true);
	}

	private void buildCoastalLighthouse(WorldGenLevel level, BoundingBox chunkBox, RandomSource random, int cx, int baseY, int cz) {
		int height = 21;
		int topY = baseY + height;
		// Square-to-octagonal sandstone tower base & shaft
		this.generateBox(level, chunkBox, cx - 2, baseY, cz - 2, cx + 2, topY, cz + 2, false, random, DESERT_MASONRY);
		this.generateAirBox(level, chunkBox, cx - 1, baseY + 1, cz - 1, cx + 1, topY - 1, cz + 1);
		// Belfry dark arched openings near top (y=topY-4..topY-2)
		for (int y = topY - 4; y <= topY - 2; y++) {
			this.placeBlock(level, Blocks.COAL_BLOCK.defaultBlockState(), cx, y, cz - 2, chunkBox);
			this.placeBlock(level, Blocks.COAL_BLOCK.defaultBlockState(), cx, y, cz + 2, chunkBox);
			this.placeBlock(level, Blocks.COAL_BLOCK.defaultBlockState(), cx - 2, y, cz, chunkBox);
			this.placeBlock(level, Blocks.COAL_BLOCK.defaultBlockState(), cx + 2, y, cz, chunkBox);
		}
		// Ground doorway & beacon lanterns
		this.generateAirBox(level, chunkBox, cx - 2, baseY + 1, cz, cx - 2, baseY + 3, cz);
		this.placeBlock(level, Blocks.GOLD_BLOCK.defaultBlockState(), cx, topY - 3, cz, chunkBox);
		this.placeLantern(level, chunkBox, cx, topY - 2, cz, false, false);
		// Rust-orange acacia mini cupola dome + crimson streaming pennant
		this.buildRibbedDome(level, chunkBox, random, cx, topY + 1, cz, 3, 4, true);
	}

	private void buildDesertHouse(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		int minX,
		int baseY,
		int minZ,
		int w,
		int h,
		int d,
		Direction doorSide
	) {
		int maxX = minX + w - 1;
		int maxZ = minZ + d - 1;
		int topY = baseY + h;
		int midX = (minX + maxX) / 2;
		int midZ = (minZ + maxZ) / 2;

		// Sandstone walls & birch plank floor
		this.generateBox(level, chunkBox, minX, baseY, minZ, maxX, topY, maxZ, false, random, DESERT_MASONRY);
		this.generateAirBox(level, chunkBox, minX + 1, baseY + 1, minZ + 1, maxX - 1, topY - 1, maxZ - 1);
		this.generateBox(level, chunkBox, minX + 1, baseY, minZ + 1, maxX - 1, baseY, maxZ - 1, Blocks.BIRCH_PLANKS.defaultBlockState(), Blocks.BIRCH_PLANKS.defaultBlockState(), false);

		// Crenellated flat roof with rooftop grass garden (iconic AliensBuilds detail!)
		this.generateBox(level, chunkBox, minX + 1, topY, minZ + 1, maxX - 1, topY, maxZ - 1, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState(), false);
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				if (x == minX || x == maxX || z == minZ || z == maxZ) {
					this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), x, topY, z, chunkBox);
					if ((x + z) % 2 == 0) {
						this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), x, topY + 1, z, chunkBox);
					}
				} else if (random.nextFloat() < 0.35f) {
					this.placeBlock(level, Blocks.SHORT_GRASS.defaultBlockState(), x, topY + 1, z, chunkBox);
				}
			}
		}

		// Doorway & shuttered windows + decorative exterior ladders (matching Screenshot 5!)
		if (doorSide == Direction.WEST) {
			this.generateAirBox(level, chunkBox, minX, baseY + 1, midZ, minX, baseY + 3, midZ);
			this.placeBlock(level, Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.WEST).setValue(TrapDoorBlock.HALF, Half.BOTTOM), minX - 1, baseY + 3, midZ + 2, chunkBox);
			this.placeBlock(level, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST), minX - 1, baseY + 2, midZ - 2, chunkBox);
			this.placeBlock(level, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST), minX - 1, baseY + 3, midZ - 2, chunkBox);
		} else {
			this.generateAirBox(level, chunkBox, midX, baseY + 1, minZ, midX, baseY + 3, minZ);
			this.placeBlock(level, Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.NORTH).setValue(TrapDoorBlock.HALF, Half.BOTTOM), midX + 2, baseY + 3, minZ - 1, chunkBox);
		}

		// Cozy desert interior: bed, bookshelf, loot chest & lantern
		this.placeBed(level, chunkBox, maxX - 2, baseY + 1, maxZ - 1, Direction.EAST, Blocks.ORANGE_BED);
		this.placeBlock(level, Blocks.BOOKSHELF.defaultBlockState(), minX + 1, baseY + 1, maxZ - 1, chunkBox);
		this.createChest(level, chunkBox, random, maxX - 1, baseY + 1, minZ + 1, ModLootTables.TEMPLE_BAZAAR);
		this.placeLantern(level, chunkBox, midX, topY - 1, midZ, true, false);
	}
}

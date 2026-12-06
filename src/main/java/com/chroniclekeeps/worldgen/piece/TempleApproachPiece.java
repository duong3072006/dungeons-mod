package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.registry.ModStructurePieces;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Piece 1 of Temple of Sand: Palm-lined oasis shore, wooden desert sailboat, lower monumental
 * 15-wide sandstone staircase, Spawn 2 sun-mosaic bridge over the blue oasis canal, upper
 * monumental staircase to the Citadel Courtyard, and rose-bush terrace garden.
 */
public class TempleApproachPiece extends TemplePieceBase {
	public TempleApproachPiece(int x, int baseY, int z) {
		// Width 41 (x..x+40, center localX=20), Height 34 (baseY-4..baseY+29; baseY is localY=4), Depth 28 (z..z+27)
		super(ModStructurePieces.TEMPLE_APPROACH, 0, new BoundingBox(x, baseY - 4, z, x + 40, baseY + 29, z + 27));
	}

	public TempleApproachPiece(CompoundTag tag) {
		super(ModStructurePieces.TEMPLE_APPROACH, tag);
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
		// Clear envelope above lagoon/sand level
		this.generateAirBox(level, chunkBox, 0, 5, 0, 40, 29, 27);

		// Anchor foundation downward into surrounding desert dunes
		this.fillFoundation(level, chunkBox, 0, 40, 0, 27, 0, Blocks.SANDSTONE.defaultBlockState());

		// === SHORELINE & OASIS LAGOON (z=0..4) ===
		for (int x = 0; x <= 40; x++) {
			for (int z = 0; z <= 4; z++) {
				boolean sandbar = (x <= 10 || x >= 31 || z == 4);
				if (sandbar) {
					this.generateBox(level, chunkBox, x, 1, z, x, 3, z, Blocks.SANDSTONE.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState(), false);
					this.placeBlock(level, Blocks.SAND.defaultBlockState(), x, 4, z, chunkBox);
				} else {
					this.generateBox(level, chunkBox, x, 1, z, x, 2, z, Blocks.SAND.defaultBlockState(), Blocks.SAND.defaultBlockState(), false);
					this.placeBlock(level, Blocks.WATER.defaultBlockState(), x, 3, z, chunkBox);
					this.placeBlock(level, Blocks.WATER.defaultBlockState(), x, 4, z, chunkBox);
				}
			}
		}

		// Sandstone causeway jetty leading from water's edge to lower stairs (x=13..27, z=2..4)
		this.generateBox(level, chunkBox, 13, 1, 2, 27, 4, 4, false, random, DESERT_MASONRY);
		this.generateBox(level, chunkBox, 14, 4, 2, 26, 4, 4, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState(), false);
		this.placeBlock(level, Blocks.JACK_O_LANTERN.defaultBlockState(), 13, 5, 2, chunkBox);
		this.placeBlock(level, Blocks.JACK_O_LANTERN.defaultBlockState(), 27, 5, 2, chunkBox);

		// Small wooden desert sailboat/dhow moored offshore (x=29..33, z=1..2)
		this.buildDesertBoat(level, chunkBox, 30, 4, 1);

		// Coastal palm trees on flanking sandbars
		this.buildPalmTree(level, chunkBox, random, 4, 5, 2, 7, Direction.EAST);
		this.buildPalmTree(level, chunkBox, random, 36, 5, 2, 8, Direction.WEST);

		// === BLUE OASIS WATER CANAL RUNNING EAST-WEST UNDER SPAWN 2 (z=14..18, x=0..40) ===
		for (int x = 0; x <= 40; x++) {
			for (int z = 14; z <= 18; z++) {
				this.generateBox(level, chunkBox, x, 1, z, x, 2, z, Blocks.SANDSTONE.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState(), false);
				this.placeBlock(level, Blocks.WATER.defaultBlockState(), x, 3, z, chunkBox);
				this.placeBlock(level, Blocks.WATER.defaultBlockState(), x, 4, z, chunkBox);
			}
			// Canal stone banks at z=13 and z=19
			this.generateBox(level, chunkBox, x, 1, 13, x, 5, 13, Blocks.SANDSTONE.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState(), false);
			this.generateBox(level, chunkBox, x, 1, 19, x, 5, 19, Blocks.SANDSTONE.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState(), false);
		}

		// Sandy landscaped flanks outside the central stair axis (z=5..12)
		for (int x = 0; x <= 11; x++) {
			for (int z = 5; z <= 12; z++) {
				int h = 4 + (z - 5) / 2;
				this.generateBox(level, chunkBox, x, 1, z, x, h - 1, z, Blocks.SANDSTONE.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState(), false);
				this.placeBlock(level, Blocks.SAND.defaultBlockState(), x, h, z, chunkBox);
			}
		}
		for (int x = 29; x <= 40; x++) {
			for (int z = 5; z <= 12; z++) {
				int h = 4 + (z - 5) / 2;
				this.generateBox(level, chunkBox, x, 1, z, x, h - 1, z, Blocks.SANDSTONE.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState(), false);
				this.placeBlock(level, Blocks.SAND.defaultBlockState(), x, h, z, chunkBox);
			}
		}

		// === LOWER MONUMENTAL 15-WIDE STAIRCASE (z=5..11, x=13..27, y=5..11) ===
		for (int step = 0; step < 7; step++) {
			int sz = 5 + step;
			int sy = 5 + step;
			// Solid stone ramp underneath
			this.generateBox(level, chunkBox, 12, 1, sz, 28, sy - 1, sz, Blocks.SANDSTONE.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState(), false);
			for (int x = 13; x <= 27; x++) {
				this.placeStair(level, chunkBox, x, sy, sz, Blocks.SANDSTONE_STAIRS, Direction.SOUTH, Half.BOTTOM);
			}
			// Stepped sandstone balustrades
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 12, sy, sz, chunkBox);
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 12, sy + 1, sz, chunkBox);
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 28, sy, sz, chunkBox);
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 28, sy + 1, sz, chunkBox);
			if (step % 3 == 0) {
				this.placeBlock(level, Blocks.JACK_O_LANTERN.defaultBlockState(), 12, sy + 2, sz, chunkBox);
				this.placeBlock(level, Blocks.JACK_O_LANTERN.defaultBlockState(), 28, sy + 2, sz, chunkBox);
			}
		}

		// === SPAWN 2 BRIDGE LANDING & SUN MOSAIC (x=11..29, z=12..20, y=11) ===
		// Bridge deck slab spanning over the blue oasis canal
		this.generateBox(level, chunkBox, 11, 10, 12, 29, 11, 20, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState(), false);
		// Bridge piers sitting on canal banks (z=12..13 and z=19..20)
		this.generateBox(level, chunkBox, 11, 1, 12, 29, 9, 13, false, random, DESERT_MASONRY);
		this.generateBox(level, chunkBox, 11, 1, 19, 29, 9, 20, false, random, DESERT_MASONRY);
		// Vaulted sandstone arch undersides over the water canal (z=14..18)
		for (int x = 11; x <= 29; x++) {
			this.placeStair(level, chunkBox, x, 9, 14, Blocks.SANDSTONE_STAIRS, Direction.NORTH, Half.TOP);
			this.placeStair(level, chunkBox, x, 9, 18, Blocks.SANDSTONE_STAIRS, Direction.SOUTH, Half.TOP);
		}

		// Connecting West & East arched bridges linking Spawn 2 -> Market (x=0..10) & Town (x=30..40) at y=11
		this.generateBox(level, chunkBox, 0, 10, 13, 10, 11, 19, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState(), false);
		this.generateBox(level, chunkBox, 30, 10, 13, 40, 11, 19, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState(), false);
		for (int x = 0; x <= 10; x++) {
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), x, 12, 13, chunkBox);
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), x, 12, 19, chunkBox);
			if (x % 3 == 1) {
				this.placeBlock(level, Blocks.JACK_O_LANTERN.defaultBlockState(), x, 13, 13, chunkBox);
				this.placeBlock(level, Blocks.JACK_O_LANTERN.defaultBlockState(), x, 13, 19, chunkBox);
			}
		}
		for (int x = 30; x <= 40; x++) {
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), x, 12, 13, chunkBox);
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), x, 12, 19, chunkBox);
			if (x % 3 == 1) {
				this.placeBlock(level, Blocks.JACK_O_LANTERN.defaultBlockState(), x, 13, 13, chunkBox);
				this.placeBlock(level, Blocks.JACK_O_LANTERN.defaultBlockState(), x, 13, 19, chunkBox);
			}
		}

		// Signature Spawn 2 Sun-Mosaic Inlay (yellow concrete rays around central red sandstone square!)
		for (int dx = -5; dx <= 5; dx++) {
			for (int dz = -3; dz <= 3; dz++) {
				int mx = 20 + dx;
				int mz = 16 + dz;
				int adx = Math.abs(dx);
				int adz = Math.abs(dz);
				BlockState tile;
				if (adx <= 1 && adz <= 1) {
					tile = Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState();
				} else if (adx <= 2 && adz <= 2) {
					tile = Blocks.YELLOW_CONCRETE.defaultBlockState();
				} else if ((adx == 4 && adz <= 2) || (adz == 3 && adx <= 3) || (adx == 5 && adz == 0)) {
					tile = Blocks.YELLOW_CONCRETE.defaultBlockState();
				} else {
					tile = Blocks.SMOOTH_SANDSTONE.defaultBlockState();
				}
				this.placeBlock(level, tile, mx, 11, mz, chunkBox);
			}
		}
		this.placeBlock(level, Blocks.ORANGE_TERRACOTTA.defaultBlockState(), 20, 11, 16, chunkBox);

		// Spawn 2 parapet railings with spaced jack o'lantern finials (leaving side bridges open at z=14..18)
		for (int z = 12; z <= 20; z++) {
			if (z < 14 || z > 18) {
				this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 11, 12, z, chunkBox);
				this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 29, 12, z, chunkBox);
			}
		}
		this.placeBlock(level, Blocks.JACK_O_LANTERN.defaultBlockState(), 11, 13, 12, chunkBox);
		this.placeBlock(level, Blocks.JACK_O_LANTERN.defaultBlockState(), 29, 13, 12, chunkBox);
		this.placeBlock(level, Blocks.JACK_O_LANTERN.defaultBlockState(), 11, 13, 20, chunkBox);
		this.placeBlock(level, Blocks.JACK_O_LANTERN.defaultBlockState(), 29, 13, 20, chunkBox);

		// === UPPER MONUMENTAL 15-WIDE STAIRCASE TO CITADEL COURTYARD (z=21..27, x=13..27, y=12..18) ===
		for (int step = 0; step < 7; step++) {
			int sz = 21 + step;
			int sy = 12 + step;
			this.generateBox(level, chunkBox, 12, 1, sz, 28, sy - 1, sz, Blocks.SANDSTONE.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState(), false);
			for (int x = 13; x <= 27; x++) {
				this.placeStair(level, chunkBox, x, sy, sz, Blocks.SANDSTONE_STAIRS, Direction.SOUTH, Half.BOTTOM);
			}
			// Stepped outer balustrades climbing up to Upper Courtyard wall
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 12, sy, sz, chunkBox);
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 12, sy + 1, sz, chunkBox);
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 28, sy, sz, chunkBox);
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 28, sy + 1, sz, chunkBox);
		}

		// === SIDE TERRACES FLANKING UPPER STAIRS (z=20..27) ===
		// West terrace: Enchant Zone Rose Bush Garden Bed right alongside the stairs (matching Screenshot 6!)
		this.generateBox(level, chunkBox, 0, 1, 20, 11, 11, 27, false, random, DESERT_MASONRY);
		this.generateBox(level, chunkBox, 2, 11, 21, 10, 11, 26, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState(), false);
		for (int x = 3; x <= 10; x++) {
			for (int z = 22; z <= 26; z++) {
				this.placeDoublePlant(level, chunkBox, x, 12, z, Blocks.ROSE_BUSH);
			}
		}
		// Retaining sandstone curb around rose bed
		for (int x = 0; x <= 11; x++) {
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), x, 12, 20, chunkBox);
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), x, 12, 27, chunkBox);
		}

		// East terrace: Sandstone plaza skirt with ornamental citrus cypress tree & palm
		this.generateBox(level, chunkBox, 29, 1, 20, 40, 11, 27, false, random, DESERT_MASONRY);
		this.placeCourtyardGridFloor(level, chunkBox, random, 29, 40, 20, 27, 11);
		this.buildCitrusTree(level, chunkBox, 35, 12, 24, 7);
		this.buildPalmTree(level, chunkBox, random, 38, 12, 21, 6, Direction.NORTH);
	}

	private void buildDesertBoat(WorldGenLevel level, BoundingBox chunkBox, int bx, int waterY, int bz) {
		BlockState slabBottom = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
		for (int dx = 0; dx <= 4; dx++) {
			this.placeBlock(level, Blocks.DARK_OAK_PLANKS.defaultBlockState(), bx + dx, waterY, bz + 1, chunkBox);
		}
		for (int dx = 1; dx <= 3; dx++) {
			this.placeBlock(level, Blocks.SPRUCE_PLANKS.defaultBlockState(), bx + dx, waterY, bz, chunkBox);
			this.placeBlock(level, Blocks.SPRUCE_PLANKS.defaultBlockState(), bx + dx, waterY, bz + 2, chunkBox);
		}
		this.placeBlock(level, slabBottom, bx, waterY + 1, bz + 1, chunkBox);
		this.placeBlock(level, slabBottom, bx + 4, waterY + 1, bz + 1, chunkBox);
		// Mast & sail spar
		for (int dy = 1; dy <= 4; dy++) {
			this.placeBlock(level, Blocks.OAK_FENCE.defaultBlockState(), bx + 2, waterY + dy, bz + 1, chunkBox);
		}
		this.placeBlock(level, Blocks.WHITE_WOOL.defaultBlockState(), bx + 2, waterY + 3, bz, chunkBox);
		this.placeBlock(level, Blocks.WHITE_WOOL.defaultBlockState(), bx + 2, waterY + 3, bz + 2, chunkBox);
		this.placeBlock(level, Blocks.WHITE_WOOL.defaultBlockState(), bx + 2, waterY + 4, bz + 1, chunkBox);
	}
}


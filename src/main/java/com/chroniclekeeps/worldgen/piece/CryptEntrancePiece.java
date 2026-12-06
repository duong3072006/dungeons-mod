package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.registry.ModStructurePieces;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

public class CryptEntrancePiece extends MedievalStructurePiece {
	public CryptEntrancePiece(int x, int floorY, int z) {
		// Width 9 (x..x+8), Height 18 (floorY..floorY+17; surface is local y=9), Depth 11 (z..z+10)
		super(ModStructurePieces.CRYPT_ENTRANCE, 0, new BoundingBox(x, floorY, z, x + 8, floorY + 17, z + 10));
		this.setOrientation(Direction.SOUTH);
	}

	public CryptEntrancePiece(CompoundTag tag) {
		super(ModStructurePieces.CRYPT_ENTRANCE, tag);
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
		// Clear above-ground mausoleum envelope (local y=10..17)
		this.generateAirBox(level, chunkBox, 0, 10, 0, 8, 17, 10);

		// Solid underground shell enclosing the descending stairwell (x=1..7, y=0..9, z=1..10)
		this.generateBox(level, chunkBox, 1, 0, 1, 7, 9, 10, false, random, MedievalBlocks.CRYPT_DEEPSLATE);
		this.generateBox(level, chunkBox, 2, 0, 2, 6, 8, 10, Blocks.DEEPSLATE_BRICKS.defaultBlockState(), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), false);

		// Foundation under mausoleum floor so surface chapel sits flush on hillsides
		this.fillFoundation(level, chunkBox, 0, 8, 0, 8, 8, Blocks.COBBLED_DEEPSLATE.defaultBlockState());

		// === SURFACE GOTHIC MAUSOLEUM (y=9..17, x=1..7, z=1..7) ===
		this.generateBox(level, chunkBox, 0, 9, 0, 8, 9, 8, false, random, MedievalBlocks.CRYPT_DEEPSLATE);
		this.generateBox(level, chunkBox, 1, 10, 1, 7, 13, 7, false, random, MedievalBlocks.CRYPT_DEEPSLATE);
		this.generateAirBox(level, chunkBox, 2, 10, 2, 6, 13, 6);

		// Corner chiseled pilasters
		for (int y = 10; y <= 13; y++) {
			this.placeBlock(level, Blocks.CHISELED_DEEPSLATE.defaultBlockState(), 1, y, 1, chunkBox);
			this.placeBlock(level, Blocks.CHISELED_DEEPSLATE.defaultBlockState(), 7, y, 1, chunkBox);
			this.placeBlock(level, Blocks.CHISELED_DEEPSLATE.defaultBlockState(), 1, y, 7, chunkBox);
			this.placeBlock(level, Blocks.CHISELED_DEEPSLATE.defaultBlockState(), 7, y, 7, chunkBox);
		}

		// Pitched Gothic Deepslate Tile roof (y=13..17)
		for (int step = 0; step < 4; step++) {
			int ry = 13 + step;
			for (int z = 0; z <= 8; z++) {
				this.placeStair(level, chunkBox, step, ry, z, Blocks.DEEPSLATE_TILE_STAIRS, Direction.EAST, Half.BOTTOM);
				this.placeStair(level, chunkBox, 8 - step, ry, z, Blocks.DEEPSLATE_TILE_STAIRS, Direction.WEST, Half.BOTTOM);
			}
			// Fill triangular gable walls at z=1 and z=7
			if (step < 3) {
				for (int x = step + 1; x <= 7 - step; x++) {
					this.placeBlock(level, MedievalBlocks.cryptDeepslate(random), x, ry, 1, chunkBox);
					this.placeBlock(level, MedievalBlocks.cryptDeepslate(random), x, ry, 7, chunkBox);
				}
			}
		}
		for (int z = 0; z <= 8; z++) {
			this.placeBlock(level, Blocks.DEEPSLATE_TILES.defaultBlockState(), 4, 16, z, chunkBox);
			this.placeBlock(
				level,
				Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
				4, 17, z, chunkBox
			);
		}
		// Decorative cross finial above front gable
		this.placeBlock(level, Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState(), 4, 17, 1, chunkBox);

		// Front archway & iron-bar crypt gate (z=1, x=3..5)
		this.generateAirBox(level, chunkBox, 3, 10, 1, 5, 12, 1);
		this.placeStair(level, chunkBox, 3, 12, 1, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.WEST, Half.TOP);
		this.placeStair(level, chunkBox, 5, 12, 1, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.EAST, Half.TOP);
		BlockState gateBars = Blocks.IRON_BARS.defaultBlockState()
			.setValue(IronBarsBlock.EAST, true)
			.setValue(IronBarsBlock.WEST, true);
		this.placeBlock(level, gateBars, 3, 10, 1, chunkBox);
		this.placeBlock(level, gateBars, 3, 11, 1, chunkBox);
		this.placeBlock(level, gateBars, 5, 10, 1, chunkBox);
		this.placeBlock(level, gateBars, 5, 11, 1, chunkBox);

		// Twin soul lantern plinths outside gate
		this.placeBlock(level, Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState(), 2, 10, 0, chunkBox);
		this.placeLantern(level, chunkBox, 2, 11, 0, false, true);
		this.placeBlock(level, Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState(), 6, 10, 0, chunkBox);
		this.placeLantern(level, chunkBox, 6, 11, 0, false, true);

		// === DESCENDING CATACOMB STAIRWELL (z=2..9, local y=8 down to y=1) ===
		for (int i = 0; i < 8; i++) {
			int stepZ = 2 + i;
			int stepY = 8 - i;
			// Clear generous 4-block headroom corridor (x=3..5)
			this.generateAirBox(level, chunkBox, 3, stepY + 1, stepZ, 5, Math.min(12, stepY + 4), stepZ);
			// Solid stone step beneath and deepslate brick stairs
			for (int x = 3; x <= 5; x++) {
				this.placeBlock(level, Blocks.DEEPSLATE_BRICKS.defaultBlockState(), x, Math.max(0, stepY - 1), stepZ, chunkBox);
				this.placeStair(level, chunkBox, x, stepY, stepZ, Blocks.DEEPSLATE_BRICK_STAIRS, Direction.NORTH, Half.BOTTOM);
			}
			// Soul wall torches every 3 steps along corridor walls
			if (i == 2 || i == 5) {
				this.placeBlock(
					level,
					Blocks.SOUL_WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.EAST),
					3, stepY + 2, stepZ, chunkBox
				);
				this.placeBlock(
					level,
					Blocks.SOUL_WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.WEST),
					5, stepY + 2, stepZ, chunkBox
				);
			}
		}

		// Bottom landing archway at z=10 connecting flush into CryptHallPiece (x=3..5, y=1..4)
		this.generateAirBox(level, chunkBox, 3, 1, 10, 5, 4, 10);
		for (int x = 3; x <= 5; x++) {
			this.placeBlock(level, Blocks.POLISHED_DEEPSLATE.defaultBlockState(), x, 0, 10, chunkBox);
		}
		this.placeStair(level, chunkBox, 3, 4, 10, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.WEST, Half.TOP);
		this.placeStair(level, chunkBox, 5, 4, 10, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.EAST, Half.TOP);
		this.placeBlock(level, Blocks.COBWEB.defaultBlockState(), 3, 3, 10, chunkBox);
	}
}


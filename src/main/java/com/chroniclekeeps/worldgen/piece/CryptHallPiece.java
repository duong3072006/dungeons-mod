package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.registry.ModStructurePieces;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

public class CryptHallPiece extends MedievalStructurePiece {
	private final boolean hasWest;
	private final boolean hasEast;
	private final boolean hasSouth;
	private final boolean skeletonSpawner;

	public CryptHallPiece(int x, int floorY, int z, boolean hasWest, boolean hasEast, boolean hasSouth, boolean skeletonSpawner) {
		// 11 wide (x..x+10), 8 tall (y..y+7), 11 deep (z..z+10)
		super(ModStructurePieces.CRYPT_HALL, 1, new BoundingBox(x, floorY, z, x + 10, floorY + 7, z + 10));
		this.setOrientation(Direction.SOUTH);
		this.hasWest = hasWest;
		this.hasEast = hasEast;
		this.hasSouth = hasSouth;
		this.skeletonSpawner = skeletonSpawner;
	}

	public CryptHallPiece(CompoundTag tag) {
		super(ModStructurePieces.CRYPT_HALL, tag);
		this.hasWest = tag.getBoolean("HasWest");
		this.hasEast = tag.getBoolean("HasEast");
		this.hasSouth = tag.getBoolean("HasSouth");
		this.skeletonSpawner = tag.getBoolean("SkeletonSpawner");
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		tag.putBoolean("HasWest", this.hasWest);
		tag.putBoolean("HasEast", this.hasEast);
		tag.putBoolean("HasSouth", this.hasSouth);
		tag.putBoolean("SkeletonSpawner", this.skeletonSpawner);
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
		// Outer deepslate brick shell & clear interior
		this.generateBox(level, chunkBox, 0, 0, 0, 10, 7, 10, false, random, MedievalBlocks.CRYPT_DEEPSLATE);
		this.generateAirBox(level, chunkBox, 1, 1, 1, 9, 6, 9);

		// Checkered polished deepslate & deepslate brick floor
		for (int x = 1; x <= 9; x++) {
			for (int z = 1; z <= 9; z++) {
				boolean pattern = ((x + z) % 2 == 0);
				this.placeBlock(
					level,
					pattern ? Blocks.POLISHED_DEEPSLATE.defaultBlockState() : MedievalBlocks.cryptDeepslate(random),
					x, 0, z, chunkBox
				);
			}
		}

		// Vaulted ceiling ribs around perimeter
		for (int i = 1; i <= 9; i++) {
			this.placeStair(level, chunkBox, i, 6, 1, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.NORTH, Half.TOP);
			this.placeStair(level, chunkBox, i, 6, 9, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.SOUTH, Half.TOP);
			this.placeStair(level, chunkBox, 1, 6, i, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.WEST, Half.TOP);
			this.placeStair(level, chunkBox, 9, 6, i, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.EAST, Half.TOP);
		}

		// 4 Interior vaulted pillars with hanging soul lanterns
		int[][] pillars = { { 3, 3 }, { 7, 3 }, { 3, 7 }, { 7, 7 } };
		for (int[] p : pillars) {
			for (int y = 1; y <= 6; y++) {
				this.placeBlock(
					level,
					(y == 1 || y == 6) ? Blocks.CHISELED_DEEPSLATE.defaultBlockState() : Blocks.POLISHED_DEEPSLATE.defaultBlockState(),
					p[0], y, p[1], chunkBox
				);
			}
		}
		this.placeBlock(level, Blocks.CHAIN.defaultBlockState(), 5, 6, 2, chunkBox);
		this.placeLantern(level, chunkBox, 5, 5, 2, true, true);
		this.placeBlock(level, Blocks.CHAIN.defaultBlockState(), 5, 6, 8, chunkBox);
		this.placeLantern(level, chunkBox, 5, 5, 8, true, true);
		this.placeBlock(level, Blocks.CHAIN.defaultBlockState(), 2, 6, 5, chunkBox);
		this.placeLantern(level, chunkBox, 2, 5, 5, true, true);
		this.placeBlock(level, Blocks.CHAIN.defaultBlockState(), 8, 6, 5, chunkBox);
		this.placeLantern(level, chunkBox, 8, 5, 5, true, true);

		// Central raised ritual sarcophagus dais + Monster Spawner
		this.generateBox(level, chunkBox, 4, 1, 4, 6, 1, 6, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), false);
		this.placeBlock(level, Blocks.GILDED_BLACKSTONE.defaultBlockState(), 5, 1, 5, chunkBox);
		this.placeSpawner(level, chunkBox, random, 5, 2, 5, this.skeletonSpawner ? EntityType.SKELETON : EntityType.ZOMBIE);
		this.placeLitCandles(level, chunkBox, 4, 2, 4, Blocks.WHITE_CANDLE, 3);
		this.placeLitCandles(level, chunkBox, 6, 2, 4, Blocks.WHITE_CANDLE, 2);
		this.placeLitCandles(level, chunkBox, 4, 2, 6, Blocks.WHITE_CANDLE, 2);
		this.placeLitCandles(level, chunkBox, 6, 2, 6, Blocks.WHITE_CANDLE, 3);

		// North entrance doorway connecting to CryptEntrancePiece (x=4..6, y=1..4, z=0)
		this.carveNorthSouthArch(level, chunkBox, 0);

		// Conditional wing archways or sealed decorative bone alcoves
		if (this.hasWest) {
			this.carveWestEastArch(level, chunkBox, 0);
		} else {
			this.placeSealedAlcove(level, chunkBox, 1, 5);
		}
		if (this.hasEast) {
			this.carveWestEastArch(level, chunkBox, 10);
		} else {
			this.placeSealedAlcove(level, chunkBox, 9, 5);
		}
		if (this.hasSouth) {
			this.carveNorthSouthArch(level, chunkBox, 10);
		} else {
			this.placeSealedAlcove(level, chunkBox, 5, 9);
		}

		// Atmospheric cobwebs in upper corners
		this.placeBlock(level, Blocks.COBWEB.defaultBlockState(), 1, 5, 1, chunkBox);
		this.placeBlock(level, Blocks.COBWEB.defaultBlockState(), 9, 5, 1, chunkBox);
		this.placeBlock(level, Blocks.COBWEB.defaultBlockState(), 1, 5, 9, chunkBox);
		this.placeBlock(level, Blocks.COBWEB.defaultBlockState(), 9, 5, 9, chunkBox);

		// Undead crypt wardens
		this.spawnDefender(level, chunkBox, random, 2, 1, 2, EntityType.ZOMBIE, true);
		this.spawnDefender(level, chunkBox, random, 8, 1, 8, EntityType.SKELETON, true);
	}

	private void carveNorthSouthArch(WorldGenLevel level, BoundingBox chunkBox, int z) {
		this.generateAirBox(level, chunkBox, 4, 1, z, 6, 4, z);
		this.placeStair(level, chunkBox, 4, 4, z, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.WEST, Half.TOP);
		this.placeStair(level, chunkBox, 6, 4, z, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.EAST, Half.TOP);
	}

	private void carveWestEastArch(WorldGenLevel level, BoundingBox chunkBox, int x) {
		this.generateAirBox(level, chunkBox, x, 1, 4, x, 4, 6);
		this.placeStair(level, chunkBox, x, 4, 4, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.NORTH, Half.TOP);
		this.placeStair(level, chunkBox, x, 4, 6, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.SOUTH, Half.TOP);
	}

	private void placeSealedAlcove(WorldGenLevel level, BoundingBox chunkBox, int x, int z) {
		this.placeBlock(level, Blocks.BONE_BLOCK.defaultBlockState(), x, 1, z, chunkBox);
		this.placeLitCandles(level, chunkBox, x, 2, z, Blocks.PURPLE_CANDLE, 2);
	}
}


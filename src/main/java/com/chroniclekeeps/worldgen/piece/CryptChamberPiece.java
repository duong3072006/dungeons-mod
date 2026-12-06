package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.registry.ModLootTables;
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
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

public class CryptChamberPiece extends MedievalStructurePiece {
	public static final int VARIANT_TREASURY = 0;
	public static final int VARIANT_STUDY = 1;
	public static final int VARIANT_TOMB = 2;

	private final Direction doorwayWall;
	private final int variant;

	public CryptChamberPiece(int x, int floorY, int z, Direction doorwayWall, int variant) {
		// 9 wide (x..x+8), 7 tall (y..y+6), 9 deep (z..z+8)
		super(ModStructurePieces.CRYPT_CHAMBER, 2, new BoundingBox(x, floorY, z, x + 8, floorY + 6, z + 8));
		this.setOrientation(Direction.SOUTH);
		this.doorwayWall = doorwayWall;
		this.variant = variant;
	}

	public CryptChamberPiece(CompoundTag tag) {
		super(ModStructurePieces.CRYPT_CHAMBER, tag);
		Direction parsed = Direction.byName(tag.getString("DoorwayWall"));
		this.doorwayWall = (parsed != null && parsed.getAxis().isHorizontal()) ? parsed : Direction.NORTH;
		this.variant = tag.getInt("Variant");
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		tag.putString("DoorwayWall", this.doorwayWall.getName());
		tag.putInt("Variant", this.variant);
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
		// Deepslate brick chamber shell & clear interior
		this.generateBox(level, chunkBox, 0, 0, 0, 8, 6, 8, false, random, MedievalBlocks.CRYPT_DEEPSLATE);
		this.generateAirBox(level, chunkBox, 1, 1, 1, 7, 5, 7);
		this.generateBox(level, chunkBox, 1, 0, 1, 7, 0, 7, Blocks.POLISHED_DEEPSLATE.defaultBlockState(), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), false);

		// Ceiling cornice
		for (int i = 1; i <= 7; i++) {
			this.placeStair(level, chunkBox, i, 5, 1, Blocks.DEEPSLATE_BRICK_STAIRS, Direction.NORTH, Half.TOP);
			this.placeStair(level, chunkBox, i, 5, 7, Blocks.DEEPSLATE_BRICK_STAIRS, Direction.SOUTH, Half.TOP);
			this.placeStair(level, chunkBox, 1, 5, i, Blocks.DEEPSLATE_BRICK_STAIRS, Direction.WEST, Half.TOP);
			this.placeStair(level, chunkBox, 7, 5, i, Blocks.DEEPSLATE_BRICK_STAIRS, Direction.EAST, Half.TOP);
		}

		// Central hanging soul lantern
		this.placeBlock(level, Blocks.CHAIN.defaultBlockState(), 4, 5, 4, chunkBox);
		this.placeLantern(level, chunkBox, 4, 4, 4, true, true);

		// Carve archway connecting seamlessly back into CryptHallPiece
		switch (this.doorwayWall) {
			case NORTH -> {
				this.generateAirBox(level, chunkBox, 3, 1, 0, 5, 4, 0);
				this.placeStair(level, chunkBox, 3, 4, 0, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.WEST, Half.TOP);
				this.placeStair(level, chunkBox, 5, 4, 0, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.EAST, Half.TOP);
			}
			case EAST -> {
				this.generateAirBox(level, chunkBox, 8, 1, 3, 8, 4, 5);
				this.placeStair(level, chunkBox, 8, 4, 3, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.NORTH, Half.TOP);
				this.placeStair(level, chunkBox, 8, 4, 5, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.SOUTH, Half.TOP);
			}
			case WEST -> {
				this.generateAirBox(level, chunkBox, 0, 1, 3, 0, 4, 5);
				this.placeStair(level, chunkBox, 0, 4, 3, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.NORTH, Half.TOP);
				this.placeStair(level, chunkBox, 0, 4, 5, Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.SOUTH, Half.TOP);
			}
			default -> {
				this.generateAirBox(level, chunkBox, 3, 1, 8, 5, 4, 8);
			}
		}

		// Furnish chamber based on procedural variant
		switch (this.variant) {
			case VARIANT_TREASURY -> this.buildTreasury(level, chunkBox, random);
			case VARIANT_STUDY -> this.buildNecromancerStudy(level, chunkBox, random);
			default -> this.buildCatacombTomb(level, chunkBox, random);
		}
	}

	private void buildTreasury(WorldGenLevel level, BoundingBox chunkBox, RandomSource random) {
		// Gilded vault center dais
		this.generateBox(level, chunkBox, 3, 1, 3, 5, 1, 5, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), false);
		this.placeBlock(level, Blocks.GILDED_BLACKSTONE.defaultBlockState(), 4, 1, 4, chunkBox);
		this.createChest(level, chunkBox, random, 4, 2, 4, ModLootTables.CRYPT_TREASURY);

		// Corner gilded columns & candles
		int[][] corners = { { 1, 1 }, { 7, 1 }, { 1, 7 }, { 7, 7 } };
		for (int[] c : corners) {
			this.placeBlock(level, Blocks.GILDED_BLACKSTONE.defaultBlockState(), c[0], 1, c[1], chunkBox);
			this.placeLitCandles(level, chunkBox, c[0], 2, c[1], Blocks.WHITE_CANDLE, 2);
		}

		// Secondary chest opposite the entrance wall
		int cx = this.doorwayWall == Direction.EAST ? 1 : (this.doorwayWall == Direction.WEST ? 7 : 4);
		int cz = this.doorwayWall == Direction.NORTH ? 7 : 4;
		if (cx != 4 || cz != 4) {
			this.createChest(level, chunkBox, random, cx, 1, cz, ModLootTables.CRYPT_TREASURY);
		}

		this.spawnDefender(level, chunkBox, random, 3, 1, 6, EntityType.SKELETON, true);
	}

	private void buildNecromancerStudy(WorldGenLevel level, BoundingBox chunkBox, RandomSource random) {
		// Arcane bookshelf corners
		this.generateBox(level, chunkBox, 1, 1, 1, 2, 3, 1, Blocks.BOOKSHELF.defaultBlockState(), Blocks.BOOKSHELF.defaultBlockState(), false);
		this.generateBox(level, chunkBox, 6, 1, 1, 7, 3, 1, Blocks.BOOKSHELF.defaultBlockState(), Blocks.BOOKSHELF.defaultBlockState(), false);
		this.generateBox(level, chunkBox, 1, 1, 7, 2, 3, 7, Blocks.BOOKSHELF.defaultBlockState(), Blocks.BOOKSHELF.defaultBlockState(), false);
		this.generateBox(level, chunkBox, 6, 1, 7, 7, 3, 7, Blocks.BOOKSHELF.defaultBlockState(), Blocks.BOOKSHELF.defaultBlockState(), false);

		// Ritual desk in center
		this.placeBlock(level, Blocks.CHISELED_DEEPSLATE.defaultBlockState(), 4, 1, 4, chunkBox);
		this.placeBlock(level, Blocks.BREWING_STAND.defaultBlockState(), 4, 2, 4, chunkBox);
		this.placeBlock(level, Blocks.CAULDRON.defaultBlockState(), 3, 1, 4, chunkBox);
		this.placeBlock(level, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.SOUTH), 5, 1, 4, chunkBox);
		this.placeLitCandles(level, chunkBox, 4, 1, 3, Blocks.PURPLE_CANDLE, 4);
		this.placeLitCandles(level, chunkBox, 4, 1, 5, Blocks.PURPLE_CANDLE, 3);

		// Arcane loot chest & barrel
		this.createChest(level, chunkBox, random, 2, 1, 6, ModLootTables.CRYPT_TREASURY);
		this.placeLootBarrel(level, chunkBox, random, 6, 1, 6, Direction.UP, ModLootTables.SHRINE_RELICS);
		this.placeBlock(level, Blocks.COBWEB.defaultBlockState(), 1, 4, 1, chunkBox);
		this.placeBlock(level, Blocks.COBWEB.defaultBlockState(), 7, 4, 7, chunkBox);
	}

	private void buildCatacombTomb(WorldGenLevel level, BoundingBox chunkBox, RandomSource random) {
		// Recessed stone sarcophagi & bone piles behind iron bars along side corners
		BlockState barsNS = Blocks.IRON_BARS.defaultBlockState()
			.setValue(IronBarsBlock.NORTH, true)
			.setValue(IronBarsBlock.SOUTH, true);
		this.placeBlock(level, Blocks.BONE_BLOCK.defaultBlockState(), 1, 1, 1, chunkBox);
		this.placeBlock(level, Blocks.BONE_BLOCK.defaultBlockState(), 1, 1, 2, chunkBox);
		this.placeBlock(level, Blocks.BONE_BLOCK.defaultBlockState(), 7, 1, 6, chunkBox);
		this.placeBlock(level, Blocks.BONE_BLOCK.defaultBlockState(), 7, 1, 7, chunkBox);
		this.placeBlock(level, barsNS, 2, 1, 1, chunkBox);
		this.placeBlock(level, barsNS, 2, 2, 1, chunkBox);
		this.placeBlock(level, barsNS, 6, 1, 7, chunkBox);
		this.placeBlock(level, barsNS, 6, 2, 7, chunkBox);

		// Central tomb stone slab & spawner or loot
		this.generateBox(level, chunkBox, 3, 1, 4, 5, 1, 4, Blocks.POLISHED_DEEPSLATE.defaultBlockState(), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), false);
		this.placeSpawner(level, chunkBox, random, 4, 2, 4, EntityType.ZOMBIE);
		this.createChest(level, chunkBox, random, 4, 1, 6, ModLootTables.CRYPT_TREASURY);

		this.placeBlock(level, Blocks.COBWEB.defaultBlockState(), 1, 4, 7, chunkBox);
		this.placeBlock(level, Blocks.COBWEB.defaultBlockState(), 7, 4, 1, chunkBox);
		this.spawnDefender(level, chunkBox, random, 5, 1, 2, EntityType.ZOMBIE, true);
	}
}


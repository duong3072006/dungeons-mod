package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.worldgen.MedievalBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.storage.loot.LootTable;

public abstract class MedievalStructurePiece extends StructurePiece {
	protected MedievalStructurePiece(StructurePieceType type, int genDepth, BoundingBox boundingBox) {
		super(type, genDepth, boundingBox);
	}

	protected MedievalStructurePiece(StructurePieceType type, CompoundTag tag) {
		super(type, tag);
	}

	protected void placeStair(
		WorldGenLevel level,
		BoundingBox chunkBox,
		int x,
		int y,
		int z,
		Block stairBlock,
		Direction facing,
		Half half
	) {
		this.placeBlock(
			level,
			stairBlock.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, half),
			x, y, z, chunkBox
		);
	}

	protected void placeDoor(
		WorldGenLevel level,
		BoundingBox chunkBox,
		int x,
		int y,
		int z,
		Direction facing,
		Block doorBlock
	) {
		BlockState base = doorBlock.defaultBlockState().setValue(DoorBlock.FACING, facing);
		this.placeBlock(level, base.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), x, y, z, chunkBox);
		this.placeBlock(level, base.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), x, y + 1, z, chunkBox);
	}

	protected void placeBed(
		WorldGenLevel level,
		BoundingBox chunkBox,
		int x,
		int y,
		int z,
		Direction facing,
		Block bedBlock
	) {
		BlockState foot = bedBlock.defaultBlockState()
			.setValue(BedBlock.FACING, facing)
			.setValue(BedBlock.PART, BedPart.FOOT);
		BlockState head = bedBlock.defaultBlockState()
			.setValue(BedBlock.FACING, facing)
			.setValue(BedBlock.PART, BedPart.HEAD);
		this.placeBlock(level, foot, x, y, z, chunkBox);
		this.placeBlock(level, head, x + facing.getStepX(), y, z + facing.getStepZ(), chunkBox);
	}

	protected void placeLantern(WorldGenLevel level, BoundingBox chunkBox, int x, int y, int z, boolean hanging, boolean soul) {
		Block block = soul ? Blocks.SOUL_LANTERN : Blocks.LANTERN;
		this.placeBlock(level, block.defaultBlockState().setValue(LanternBlock.HANGING, hanging), x, y, z, chunkBox);
	}

	protected void placeLitCandles(WorldGenLevel level, BoundingBox chunkBox, int x, int y, int z, Block candleBlock, int count) {
		int clamped = Math.max(1, Math.min(4, count));
		this.placeBlock(
			level,
			candleBlock.defaultBlockState().setValue(CandleBlock.CANDLES, clamped).setValue(CandleBlock.LIT, true),
			x, y, z, chunkBox
		);
	}

	protected void placeLitCampfire(WorldGenLevel level, BoundingBox chunkBox, int x, int y, int z, boolean soul) {
		Block block = soul ? Blocks.SOUL_CAMPFIRE : Blocks.CAMPFIRE;
		this.placeBlock(level, block.defaultBlockState().setValue(CampfireBlock.LIT, true), x, y, z, chunkBox);
	}

	protected void placeLootBarrel(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		int x,
		int y,
		int z,
		Direction facing,
		ResourceKey<LootTable> lootTable
	) {
		this.placeBlock(level, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, facing), x, y, z, chunkBox);
		BlockPos worldPos = this.getWorldPos(x, y, z);
		if (chunkBox.isInside(worldPos)) {
			RandomizableContainer.setBlockEntityLootTable(level, random, worldPos, lootTable);
		}
	}

	protected void placeSpawner(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		int x,
		int y,
		int z,
		EntityType<?> entityType
	) {
		BlockPos worldPos = this.getWorldPos(x, y, z);
		MedievalBlocks.placeSpawner(level, chunkBox, worldPos, entityType, random);
	}

	protected <T extends Mob> void spawnDefender(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		int x,
		int y,
		int z,
		EntityType<T> entityType,
		boolean equipGear
	) {
		BlockPos worldPos = this.getWorldPos(x, y, z);
		MedievalBlocks.spawnDefender(level, chunkBox, worldPos, entityType, random, equipGear);
	}

	protected void fillFoundation(
		WorldGenLevel level,
		BoundingBox chunkBox,
		int minX,
		int maxX,
		int minZ,
		int maxZ,
		int y,
		BlockState state
	) {
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				this.fillColumnDown(level, state, x, y, z, chunkBox);
			}
		}
	}
}


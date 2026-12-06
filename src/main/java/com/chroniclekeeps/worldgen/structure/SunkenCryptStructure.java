package com.chroniclekeeps.worldgen.structure;

import com.chroniclekeeps.registry.ModStructures;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.piece.CryptChamberPiece;
import com.chroniclekeeps.worldgen.piece.CryptEntrancePiece;
import com.chroniclekeeps.worldgen.piece.CryptHallPiece;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

public class SunkenCryptStructure extends Structure {
	public static final MapCodec<SunkenCryptStructure> CODEC = simpleCodec(SunkenCryptStructure::new);

	public SunkenCryptStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		int startX = context.chunkPos().getMinBlockX() + 3;
		int startZ = context.chunkPos().getMinBlockZ() + 2;
		int seaLevel = context.chunkGenerator().getSeaLevel();
		int surfaceY = MedievalBlocks.sampleFlatSurfaceY(context, startX, startZ, 9, 11, 5, seaLevel - 1);
		if (surfaceY == Integer.MIN_VALUE || surfaceY < 56) {
			return Optional.empty();
		}

		int floorY = surfaceY - 9;
		BlockPos anchor = new BlockPos(startX, surfaceY, startZ);

		return Optional.of(new GenerationStub(anchor, builder -> {
			RandomSource random = context.random();
			boolean hasWest = true;
			boolean hasEast = true;
			boolean hasSouth = random.nextFloat() < 0.75f;

			// Randomly drop either west or east 30% of the time if south is present for layout variety
			if (hasSouth && random.nextFloat() < 0.30f) {
				if (random.nextBoolean()) {
					hasWest = false;
				} else {
					hasEast = false;
				}
			}

			builder.addPiece(new CryptEntrancePiece(startX, floorY, startZ));
			builder.addPiece(new CryptHallPiece(startX - 1, floorY, startZ + 11, hasWest, hasEast, hasSouth, random.nextBoolean()));

			// Ensure at least one Treasury wing per crypt while randomizing other rooms
			int treasurySlot = random.nextInt(3);
			if (hasWest) {
				int variant = treasurySlot == 0 ? CryptChamberPiece.VARIANT_TREASURY : 1 + random.nextInt(2);
				builder.addPiece(new CryptChamberPiece(startX - 10, floorY, startZ + 12, Direction.EAST, variant));
			}
			if (hasEast) {
				int variant = (treasurySlot == 1 || (!hasWest && treasurySlot == 0))
					? CryptChamberPiece.VARIANT_TREASURY
					: 1 + random.nextInt(2);
				builder.addPiece(new CryptChamberPiece(startX + 10, floorY, startZ + 12, Direction.WEST, variant));
			}
			if (hasSouth) {
				int variant = (treasurySlot == 2 || (!hasWest && !hasEast))
					? CryptChamberPiece.VARIANT_TREASURY
					: random.nextInt(3);
				builder.addPiece(new CryptChamberPiece(startX, floorY, startZ + 22, Direction.NORTH, variant));
			}
		}));
	}

	@Override
	public StructureType<?> type() {
		return ModStructures.SUNKEN_CRYPT;
	}
}


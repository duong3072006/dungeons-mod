package com.chroniclekeeps.worldgen.structure;

import com.chroniclekeeps.registry.ModStructures;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.piece.TempleApproachPiece;
import com.chroniclekeeps.worldgen.piece.TempleCitadelPiece;
import com.chroniclekeeps.worldgen.piece.TempleCourtyardPiece;
import com.chroniclekeeps.worldgen.piece.TempleMarketPiece;
import com.chroniclekeeps.worldgen.piece.TempleTownPiece;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

public class TempleOfSandStructure extends Structure {
	public static final MapCodec<TempleOfSandStructure> CODEC = simpleCodec(TempleOfSandStructure::new);

	public TempleOfSandStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		int centerX = context.chunkPos().getMiddleBlockX();
		int centerZ = context.chunkPos().getMiddleBlockZ();
		int seaLevel = context.chunkGenerator().getSeaLevel();

		// Evaluate 13 points across the full 77x75 footprint so the desert oasis citadel aligns
		// naturally with desert/beach dunes without sinking into cliffs or floating over canyons.
		int baseY = MedievalBlocks.sampleLargeFootprintGroundY(
			context,
			centerX,
			centerZ,
			34,
			33,
			14,
			9,
			seaLevel - 3,
			135,
			3
		);
		if (baseY == Integer.MIN_VALUE) {
			return Optional.empty();
		}

		// Total complex: 77 wide (ox..ox+76) x 75 deep (oz..oz+74), centered at (centerX, centerZ)
		int ox = centerX - 38;
		int oz = centerZ - 37;
		BlockPos anchor = new BlockPos(centerX, baseY, centerZ);

		return Optional.of(new GenerationStub(anchor, builder -> {
			// 5 completely disjoint, flush-aligned pieces forming the Temple of Sand oasis citadel
			builder.addPiece(new TempleApproachPiece(ox + 18, baseY, oz));
			builder.addPiece(new TempleCourtyardPiece(ox + 18, baseY, oz + 28));
			builder.addPiece(new TempleCitadelPiece(ox + 20, baseY, oz + 49));
			builder.addPiece(new TempleMarketPiece(ox, baseY, oz + 10));
			builder.addPiece(new TempleTownPiece(ox + 59, baseY, oz + 6));
		}));
	}

	@Override
	public StructureType<?> type() {
		return ModStructures.TEMPLE_OF_SAND;
	}
}

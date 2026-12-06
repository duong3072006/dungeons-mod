package com.chroniclekeeps.worldgen.structure;

import com.chroniclekeeps.registry.ModStructures;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.piece.RuinedShrinePiece;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

public class RuinedShrineStructure extends Structure {
	public static final MapCodec<RuinedShrineStructure> CODEC = simpleCodec(RuinedShrineStructure::new);

	public RuinedShrineStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		int startX = context.chunkPos().getMinBlockX() + 1;
		int startZ = context.chunkPos().getMinBlockZ() + 1;
		int seaLevel = context.chunkGenerator().getSeaLevel();
		int surfaceY = MedievalBlocks.sampleFlatSurfaceY(context, startX, startZ, 13, 13, 6, seaLevel - 1);
		if (surfaceY == Integer.MIN_VALUE) {
			return Optional.empty();
		}

		BlockPos anchor = new BlockPos(startX, surfaceY, startZ);
		return Optional.of(new GenerationStub(anchor, builder ->
			builder.addPiece(new RuinedShrinePiece(context.random(), startX, surfaceY - 6, startZ))
		));
	}

	@Override
	public StructureType<?> type() {
		return ModStructures.RUINED_SHRINE;
	}
}


package com.chroniclekeeps.worldgen.structure;

import com.chroniclekeeps.registry.ModStructures;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.piece.WatchtowerPiece;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

public class WatchtowerStructure extends Structure {
	public static final MapCodec<WatchtowerStructure> CODEC = simpleCodec(WatchtowerStructure::new);

	public WatchtowerStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		int startX = context.chunkPos().getMinBlockX() + 2;
		int startZ = context.chunkPos().getMinBlockZ() + 2;
		int seaLevel = context.chunkGenerator().getSeaLevel();
		int surfaceY = MedievalBlocks.sampleFlatSurfaceY(context, startX, startZ, 11, 11, 6, seaLevel);
		if (surfaceY == Integer.MIN_VALUE) {
			return Optional.empty();
		}

		BlockPos anchor = new BlockPos(startX, surfaceY, startZ);
		return Optional.of(new GenerationStub(anchor, builder ->
			builder.addPiece(new WatchtowerPiece(context.random(), startX, surfaceY - 1, startZ))
		));
	}

	@Override
	public StructureType<?> type() {
		return ModStructures.WATCHTOWER;
	}
}


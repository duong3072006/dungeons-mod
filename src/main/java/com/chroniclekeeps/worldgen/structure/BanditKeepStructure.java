package com.chroniclekeeps.worldgen.structure;

import com.chroniclekeeps.registry.ModStructures;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.piece.BanditKeepPiece;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

public class BanditKeepStructure extends Structure {
	public static final MapCodec<BanditKeepStructure> CODEC = simpleCodec(BanditKeepStructure::new);

	public BanditKeepStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		int startX = context.chunkPos().getMinBlockX();
		int startZ = context.chunkPos().getMinBlockZ();
		int seaLevel = context.chunkGenerator().getSeaLevel();
		int surfaceY = MedievalBlocks.sampleFlatSurfaceY(context, startX, startZ, 17, 17, 7, seaLevel);
		if (surfaceY == Integer.MIN_VALUE) {
			return Optional.empty();
		}

		BlockPos anchor = new BlockPos(startX, surfaceY, startZ);
		return Optional.of(new GenerationStub(anchor, builder ->
			builder.addPiece(new BanditKeepPiece(context.random(), startX, surfaceY - 1, startZ))
		));
	}

	@Override
	public StructureType<?> type() {
		return ModStructures.BANDIT_KEEP;
	}
}


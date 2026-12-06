package com.chroniclekeeps.worldgen.structure;

import com.chroniclekeeps.registry.ModStructures;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.piece.GrandCathedralPiece;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

public class GrandCathedralStructure extends Structure {
	public static final MapCodec<GrandCathedralStructure> CODEC = simpleCodec(GrandCathedralStructure::new);

	public GrandCathedralStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		SpongeSchematic.Dimensions dims = SpongeSchematic.readDimensions(GrandCathedralPiece.SCHEMATIC_PATH);

		int centerX = context.chunkPos().getMiddleBlockX();
		int centerZ = context.chunkPos().getMiddleBlockZ();
		int seaLevel = context.chunkGenerator().getSeaLevel();

		// Evaluate 13 points across the 69x110 footprint: rejects oceans and jagged cliffs
		// while placing the 64-block-tall Grand Cathedral naturally on dry plains, meadows, forests & taiga.
		int groundY = MedievalBlocks.sampleLargeFootprintGroundY(
			context,
			centerX,
			centerZ,
			(dims.width() / 2) - 4,
			(dims.length() / 2) - 4,
			20,
			12,
			seaLevel,
			160,
			3
		);
		if (groundY == Integer.MIN_VALUE) {
			return Optional.empty();
		}

		// Centered on (centerX, centerZ): spans +-35x+-55 blocks (+-3x+-4 chunks), well inside +-8 chunk reference radius
		int originX = centerX - (dims.width() / 2);
		int originZ = centerZ - (dims.length() / 2);
		BlockPos anchor = new BlockPos(centerX, groundY, centerZ);

		return Optional.of(new GenerationStub(anchor, builder ->
			builder.addPiece(new GrandCathedralPiece(originX, groundY, originZ, dims.width(), dims.height(), dims.length()))
		));
	}

	@Override
	public StructureType<?> type() {
		return ModStructures.GRAND_CATHEDRAL;
	}
}


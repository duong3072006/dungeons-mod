package com.chroniclekeeps.worldgen.structure;

import com.chroniclekeeps.registry.ModStructures;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.piece.GothicCastlePiece;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

public class GothicCastleStructure extends Structure {
	public static final MapCodec<GothicCastleStructure> CODEC = simpleCodec(GothicCastleStructure::new);

	public GothicCastleStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		SpongeSchematic.Dimensions dims = SpongeSchematic.readDimensions(GothicCastlePiece.SCHEMATIC_PATH);

		int centerX = context.chunkPos().getMiddleBlockX();
		int centerZ = context.chunkPos().getMiddleBlockZ();
		int seaLevel = context.chunkGenerator().getSeaLevel();

		// Castle height is 215 blocks, so cap groundY at 102 (102 + 214 = 316 <= 319 Overworld limit)
		// while checking a 13-point footprint across the taiga floor for natural dry placement.
		int groundY = MedievalBlocks.sampleLargeFootprintGroundY(
			context,
			centerX,
			centerZ,
			(dims.width() / 2) - 8,
			(dims.length() / 2) - 10,
			22,
			14,
			seaLevel,
			102,
			3
		);
		if (groundY == Integer.MIN_VALUE) {
			return Optional.empty();
		}

		// Centered on (centerX, centerZ): spans +-74x+-90 blocks (+-6 chunks), inside Minecraft's +-8 chunk reference radius
		int originX = centerX - (dims.width() / 2);
		int originZ = centerZ - (dims.length() / 2);
		BlockPos anchor = new BlockPos(centerX, groundY, centerZ);

		return Optional.of(new GenerationStub(anchor, builder ->
			builder.addPiece(new GothicCastlePiece(originX, groundY, originZ, dims.width(), dims.height(), dims.length()))
		));
	}

	@Override
	public StructureType<?> type() {
		return ModStructures.GOTHIC_CASTLE;
	}
}


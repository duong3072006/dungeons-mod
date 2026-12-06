package com.chroniclekeeps.worldgen.structure;

import com.chroniclekeeps.registry.ModStructures;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.piece.SakuraCitadelPiece;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

public class SakuraCitadelStructure extends Structure {
	public static final MapCodec<SakuraCitadelStructure> CODEC = simpleCodec(SakuraCitadelStructure::new);

	public SakuraCitadelStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		SpongeSchematic.Dimensions dims = SpongeSchematic.readDimensions(SakuraCitadelPiece.SCHEMATIC_PATH);

		int centerX = context.chunkPos().getMiddleBlockX();
		int centerZ = context.chunkPos().getMiddleBlockZ();
		int seaLevel = context.chunkGenerator().getSeaLevel();

		// Evaluate 13 points across the full 118x120 footprint: rejects steep mountains/oceans
		// while allowing natural worldgen across plains, forests, meadows, and cherry groves.
		int groundY = MedievalBlocks.sampleLargeFootprintGroundY(
			context,
			centerX,
			centerZ,
			(dims.width() / 2) - 4,
			(dims.length() / 2) - 4,
			22,
			14,
			seaLevel,
			160,
			3
		);
		if (groundY == Integer.MIN_VALUE) {
			return Optional.empty();
		}

		// Centered on (centerX, centerZ) so all chunks stay within +-4 chunks (well inside +-8 chunk reference radius)
		int originX = centerX - (dims.width() / 2);
		int originZ = centerZ - (dims.length() / 2);
		BlockPos anchor = new BlockPos(centerX, groundY, centerZ);

		return Optional.of(new GenerationStub(anchor, builder ->
			builder.addPiece(new SakuraCitadelPiece(originX, groundY, originZ, dims.width(), dims.height(), dims.length()))
		));
	}

	@Override
	public StructureType<?> type() {
		return ModStructures.SAKURA_CITADEL;
	}
}

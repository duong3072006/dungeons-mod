package com.chroniclekeeps.worldgen.structure;

import com.chroniclekeeps.registry.ModStructures;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.piece.IceCastlePiece;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * Generates the monumental Glacial Crown Citadel (152x213x141) in snowy and icy biomes.
 *
 * Caps groundY at 104 so the full 213-block halo spire clears Overworld maxBuildHeight (104 + 212 = 316 <= 319)
 * with zero ceiling clipping while sitting naturally on snowy plains, ice spikes, snowy taiga, and tundra.
 */
public class IceCastleStructure extends Structure {
	public static final MapCodec<IceCastleStructure> CODEC = simpleCodec(IceCastleStructure::new);

	public IceCastleStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		SpongeSchematic.Dimensions dims = SpongeSchematic.readDimensions(IceCastlePiece.SCHEMATIC_PATH);

		int centerX = context.chunkPos().getMiddleBlockX();
		int centerZ = context.chunkPos().getMiddleBlockZ();
		int seaLevel = context.chunkGenerator().getSeaLevel();

		// Evaluate 13 points across the 152x141 oval footprint: rejects oceans & jagged cliffs,
		// caps groundY at 104 so the towering 213-block crystal halo spire never clips at Y=319.
		int groundY = MedievalBlocks.sampleLargeFootprintGroundY(
			context,
			centerX,
			centerZ,
			(dims.width() / 2) - 8,
			(dims.length() / 2) - 8,
			22,
			14,
			seaLevel,
			104,
			3
		);
		if (groundY == Integer.MIN_VALUE) {
			return Optional.empty();
		}

		// Centered on (centerX, centerZ): spans +-76x+-71 blocks (+-4.8 chunks), cleanly inside +-8 chunk reference radius
		int originX = centerX - (dims.width() / 2);
		int originZ = centerZ - (dims.length() / 2);
		BlockPos anchor = new BlockPos(centerX, groundY, centerZ);

		return Optional.of(new GenerationStub(anchor, builder ->
			builder.addPiece(new IceCastlePiece(originX, groundY, originZ, dims.width(), dims.height(), dims.length()))
		));
	}

	@Override
	public StructureType<?> type() {
		return ModStructures.ICE_CASTLE;
	}
}


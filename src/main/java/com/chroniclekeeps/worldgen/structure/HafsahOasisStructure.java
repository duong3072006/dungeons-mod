package com.chroniclekeeps.worldgen.structure;

import com.chroniclekeeps.registry.ModStructures;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.piece.HafsahOasisPiece;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * Generates the walled desert oasis citadel of Hafsah (205x63x177) in deserts, badlands, and savannas.
 */
public class HafsahOasisStructure extends Structure {
	public static final MapCodec<HafsahOasisStructure> CODEC = simpleCodec(HafsahOasisStructure::new);

	public HafsahOasisStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		SpongeSchematic.Dimensions dims = SpongeSchematic.readDimensions(HafsahOasisPiece.SCHEMATIC_PATH);

		int centerX = context.chunkPos().getMiddleBlockX();
		int centerZ = context.chunkPos().getMiddleBlockZ();
		int seaLevel = context.chunkGenerator().getSeaLevel();

		// Evaluate 13 points across the 205x177 desert footprint: rejects oceans & cliffs while seating
		// the oasis lake, twin sandstone gate towers, and walled bazaar flush on desert dunes.
		int groundY = MedievalBlocks.sampleLargeFootprintGroundY(
			context,
			centerX,
			centerZ,
			(dims.width() / 2) - 8,
			(dims.length() / 2) - 8,
			22,
			14,
			seaLevel,
			150,
			3
		);
		if (groundY == Integer.MIN_VALUE) {
			return Optional.empty();
		}

		// Centered on (centerX, centerZ): spans +-102x+-88 blocks (+-6.4x+-5.5 chunks), cleanly inside +-8 chunk limit
		int originX = centerX - (dims.width() / 2);
		int originZ = centerZ - (dims.length() / 2);
		BlockPos anchor = new BlockPos(centerX, groundY, centerZ);

		return Optional.of(new GenerationStub(anchor, builder ->
			builder.addPiece(new HafsahOasisPiece(originX, groundY, originZ, dims.width(), dims.height(), dims.length()))
		));
	}

	@Override
	public StructureType<?> type() {
		return ModStructures.HAFSAH_OASIS;
	}
}


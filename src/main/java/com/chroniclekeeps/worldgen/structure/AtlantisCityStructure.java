package com.chroniclekeeps.worldgen.structure;

import com.chroniclekeeps.registry.ModStructures;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.piece.AtlantisCityPiece;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * Generates the sunken underwater City of Atlantis strictly inside the deepest mid-ocean trenches.
 *
 * Requires:
 * - Deep open ocean center (real seabed <= seaLevel - 21, i.e., Y <= 42 — abyssal deep ocean floor)
 * - Deep ocean across the full 240x218 footprint (depth >= 16 blocks) & wide open-sea buffer (radius 185, depth >= 10)
 * - Seated on the abyssal floor at Y = -54 (top at Y = +52), leaving 10+ blocks of open ocean water overhead.
 */
public class AtlantisCityStructure extends Structure {
	public static final MapCodec<AtlantisCityStructure> CODEC = simpleCodec(AtlantisCityStructure::new);

	public AtlantisCityStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		SpongeSchematic.Dimensions dims = SpongeSchematic.readDimensions(AtlantisCityPiece.SCHEMATIC_PATH);

		int centerX = context.chunkPos().getMiddleBlockX();
		int centerZ = context.chunkPos().getMiddleBlockZ();
		if (!MedievalBlocks.passesSurfaceBiomePreCheck(context, centerX, centerZ)) {
			return Optional.empty();
		}
		int seaLevel = context.chunkGenerator().getSeaLevel();

		// 1. Extra-deep center check first (fast reject before 33-point ocean ring scan):
		//    require real deep-ocean abyssal basin (>= 21 blocks water depth right at center)
		int centerSurf = context.chunkGenerator().getFirstOccupiedHeight(
			centerX, centerZ, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState()
		);
		if (centerSurf != seaLevel - 1) {
			return Optional.empty();
		}
		int centerFloor = context.chunkGenerator().getFirstOccupiedHeight(
			centerX, centerZ, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState()
		);
		if (centerFloor > seaLevel - 21) {
			return Optional.empty();
		}

		// 2. Verify full 240x218 footprint and wide surrounding buffer are completely deep open ocean
		int footprintRadius = (Math.min(dims.width(), dims.length()) / 2) - 4;
		int bufferRadius = footprintRadius + 80;
		if (!MedievalBlocks.isDeepMidOceanSite(context, centerX, centerZ, footprintRadius, bufferRadius, 16, 10)) {
			return Optional.empty();
		}

		// Centered on (centerX, centerZ): spans +-120x+-109 blocks (+-7.5 chunks), cleanly inside +-8 chunk reference radius
		int originX = centerX - (dims.width() / 2);
		int originZ = centerZ - (dims.length() / 2);
		BlockPos anchor = new BlockPos(centerX, AtlantisCityPiece.ABYSS_ORIGIN_Y, centerZ);

		return Optional.of(new GenerationStub(anchor, builder ->
			builder.addPiece(new AtlantisCityPiece(originX, seaLevel, originZ, dims.width(), dims.height(), dims.length()))
		));
	}

	@Override
	public StructureType<?> type() {
		return ModStructures.ATLANTIS_CITY;
	}
}


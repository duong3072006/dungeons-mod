package com.chroniclekeeps.worldgen.structure;

import com.chroniclekeeps.registry.ModStructures;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.piece.HavaraElvenVillagePiece;
import com.chroniclekeeps.worldgen.placement.HavaraQuadPlacement;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * Generates the monumental 320x119x360 Havara Elven Village across 4 synchronized quadrants
 * driven by HavaraQuadPlacement. Every quadrant evaluates the exact same city center (centerX, centerZ),
 * shared groundY, and shared biome anchor so all 4 quadrants either spawn seamlessly stitched at 1:1
 * player scale or reject together atomically.
 */
public class HavaraElvenVillageStructure extends Structure {
	public static final MapCodec<HavaraElvenVillageStructure> CODEC = simpleCodec(HavaraElvenVillageStructure::new);

	public HavaraElvenVillageStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		SpongeSchematic.Dimensions dims = SpongeSchematic.readDimensions(HavaraElvenVillagePiece.SCHEMATIC_PATH);
		ChunkPos pos = context.chunkPos();
		ChunkPos base = HavaraQuadPlacement.computeBaseChunk(context.seed(), pos.x, pos.z);
		int dx = pos.x - base.x;
		int dz = pos.z - base.z;
		if ((dx != 0 && dx != HavaraQuadPlacement.QUAD_STEP_X) || (dz != 0 && dz != HavaraQuadPlacement.QUAD_STEP_Z)) {
			return Optional.empty();
		}
		int qx = (dx == 0) ? 0 : 1;
		int qz = (dz == 0) ? 0 : 1;

		int halfW = dims.width() / 2;   // 160
		int halfL = dims.length() / 2;  // 180
		// Align NW quadrant center cleanly near base chunk so every quadrant spans <= +-6.5 chunks (well inside +-8!)
		int fullOriginX = base.x * 16 - 72;
		int fullOriginZ = base.z * 16 - 80;
		int centerX = fullOriginX + halfW;
		int centerZ = fullOriginZ + halfL;
		int seaLevel = context.chunkGenerator().getSeaLevel();

		// All 4 quadrants evaluate the EXACT same 13-point footprint at (centerX, centerZ) -> identical groundY!
		int groundY = MedievalBlocks.sampleLargeFootprintGroundY(
			context,
			centerX,
			centerZ,
			halfW - 18,
			halfL - 18,
			26,
			16,
			seaLevel,
			155,
			4
		);
		if (groundY == Integer.MIN_VALUE) {
			return Optional.empty();
		}

		// Shared city-center anchor guarantees Structure.isValidBiome() returns identical pass/fail for all 4 quadrants!
		BlockPos sharedAnchor = new BlockPos(centerX, groundY, centerZ);
		return Optional.of(new GenerationStub(sharedAnchor, builder ->
			builder.addPiece(new HavaraElvenVillagePiece(
				fullOriginX, groundY, fullOriginZ,
				dims.width(), dims.height(), dims.length(),
				qx, qz
			))
		));
	}

	@Override
	public StructureType<?> type() {
		return ModStructures.HAVARA_ELVEN_VILLAGE;
	}
}


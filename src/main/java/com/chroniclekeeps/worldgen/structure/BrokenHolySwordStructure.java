package com.chroniclekeeps.worldgen.structure;

import com.chroniclekeeps.registry.ModStructures;
import com.chroniclekeeps.worldgen.piece.BrokenHolySwordPiece;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * Generates the monumental Broken Holy Sword ({@code broken_holy_sword.schem}, 99x287x100, 30,808 blocks)
 * inside a carved Badlands Divine Impact Crater so the entire 287-block monument fits uncropped up to {@code Y = 319}.
 */
public class BrokenHolySwordStructure extends Structure {
	public static final MapCodec<BrokenHolySwordStructure> CODEC = simpleCodec(BrokenHolySwordStructure::new);

	public BrokenHolySwordStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		SpongeSchematic.Dimensions dims = SpongeSchematic.readDimensions(BrokenHolySwordPiece.SCHEMATIC_PATH);
		int fullW = dims.width();
		int fullH = dims.height();
		int fullL = dims.length();

		int centerX = context.chunkPos().getMiddleBlockX();
		int centerZ = context.chunkPos().getMiddleBlockZ();
		int seaLevel = context.chunkGenerator().getSeaLevel();

		// Sample Badlands land terrain at center + 4 tight inner probes: rejects deep ocean while accepting
		// natural Badlands basins, mesas, and Eroded Badlands hoodoos (the crater blends smoothly into any slope!).
		int centerSurf = context.chunkGenerator().getFirstOccupiedHeight(
			centerX, centerZ, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState()
		);
		if (centerSurf < seaLevel - 2) {
			return Optional.empty();
		}
		int[][] probes = { { 16, 0 }, { -16, 0 }, { 0, 16 }, { 0, -16 } };
		int sumSurf = centerSurf;
		int waterHits = 0;
		for (int[] p : probes) {
			int surf = context.chunkGenerator().getFirstOccupiedHeight(
				centerX + p[0], centerZ + p[1], Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState()
			);
			if (surf < seaLevel - 3) {
				waterHits++;
			}
			sumSurf += surf;
		}
		if (waterHits >= 2) {
			return Optional.empty();
		}

		int avgGroundY = sumSurf / (probes.length + 1);
		int maxWorldY = context.heightAccessor().getMaxBuildHeight() - 1;
		int minSafeOriginY = context.heightAccessor().getMinBuildHeight() + 16;

		// Clamp originY so originY + (fullH - 1) <= maxWorldY (Y=319 in standard Overworld -> originY = 33!)
		// Guarantees 100% of all 287 vertical blocks (including the full pommel & hilt) spawn uncropped!
		int ceilingSafeOriginY = maxWorldY - (fullH - 1);
		int originY = Math.max(minSafeOriginY, Math.min(avgGroundY - 2, ceilingSafeOriginY));

		int originX = centerX - (fullW / 2);
		int originZ = centerZ - (fullL / 2);
		int rimSeed = (int) (context.seed() ^ (centerX * 341873128712L) ^ (centerZ * 132897987541L));

		BlockPos anchor = new BlockPos(centerX, centerSurf, centerZ);
		return Optional.of(new GenerationStub(anchor, builder ->
			builder.addPiece(new BrokenHolySwordPiece(originX, originY, originZ, fullW, fullH, fullL, rimSeed))
		));
	}

	@Override
	public StructureType<?> type() {
		return ModStructures.BROKEN_HOLY_SWORD;
	}
}


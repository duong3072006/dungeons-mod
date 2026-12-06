package com.chroniclekeeps.worldgen.structure;

import com.chroniclekeeps.registry.ModStructures;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.piece.MeridianBasePiece;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

public class MeridianBaseStructure extends Structure {
	public static final MapCodec<MeridianBaseStructure> CODEC = simpleCodec(MeridianBaseStructure::new);

	public MeridianBaseStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		SpongeSchematic.Dimensions dims = SpongeSchematic.readDimensions(MeridianBasePiece.SCHEMATIC_PATH);

		int centerX = context.chunkPos().getMiddleBlockX();
		int centerZ = context.chunkPos().getMiddleBlockZ();
		int seaLevel = context.chunkGenerator().getSeaLevel();

		// Require deep mid-ocean far from any shore:
		// - Under the 211x211 base (radius 104): flat sea surface & at least 12 blocks water depth
		// - Far-from-shore buffer out to radius 210 (>100 blocks beyond outer buoys in all 8 directions):
		//   flat sea surface & at least 6 blocks depth, guaranteeing open ocean all around.
		int footprintRadius = (Math.min(dims.width(), dims.length()) / 2) - 2;
		int bufferRadius = footprintRadius + 106;
		if (!MedievalBlocks.isDeepMidOceanSite(context, centerX, centerZ, footprintRadius, bufferRadius, 12, 6)) {
			return Optional.empty();
		}

		// Centered on (centerX, centerZ): spans +-105 blocks (+-7 chunks), inside Minecraft's +-8 chunk reference radius
		int originX = centerX - (dims.width() / 2);
		int originZ = centerZ - (dims.length() / 2);
		BlockPos anchor = new BlockPos(centerX, seaLevel, centerZ);

		return Optional.of(new GenerationStub(anchor, builder ->
			builder.addPiece(new MeridianBasePiece(originX, seaLevel, originZ, dims.width(), dims.length()))
		));
	}

	@Override
	public StructureType<?> type() {
		return ModStructures.MERIDIAN_BASE;
	}
}

package com.chroniclekeeps.worldgen.placement;

import com.chroniclekeeps.registry.ModStructurePlacements;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import java.util.Optional;

/**
 * 2x2 Quadrant Macro-Structure Placement extending vanilla RandomSpreadStructurePlacement.
 *
 * Allows the monumental 320x119x360 Havara Elven Village to generate at 100% native 1:1 player scale
 * across 4 seamlessly stitched StructureStart quadrants (each <= +-6.5 chunks — safely inside Minecraft's
 * +-8 chunk ChunkPyramid limit!) while remaining 100% compatible with vanilla `/locate structure`,
 * zero Mixins, and atomic 4-quadrant exclusion/frequency agreement.
 */
public class HavaraQuadPlacement extends RandomSpreadStructurePlacement {
	public static final int DEFAULT_SPACING = 58;
	public static final int DEFAULT_SEPARATION = 38;
	public static final int DEFAULT_SALT = 73914825;
	public static final int QUAD_STEP_X = 10; // 160 blocks between NW & NE quadrant start chunks
	public static final int QUAD_STEP_Z = 11; // 176 blocks between NW & SW quadrant start chunks

	private static final HavaraQuadPlacement CANONICAL = new HavaraQuadPlacement(
		Vec3i.ZERO,
		FrequencyReductionMethod.DEFAULT,
		1.0f,
		DEFAULT_SALT,
		Optional.empty(),
		DEFAULT_SPACING,
		DEFAULT_SEPARATION,
		RandomSpreadType.LINEAR
	);

	public static final MapCodec<HavaraQuadPlacement> CODEC = RecordCodecBuilder.<HavaraQuadPlacement>mapCodec(instance ->
		placementCodec(instance).and(instance.group(
			Codec.intRange(0, 4096).fieldOf("spacing").forGetter(RandomSpreadStructurePlacement::spacing),
			Codec.intRange(0, 4096).fieldOf("separation").forGetter(RandomSpreadStructurePlacement::separation),
			RandomSpreadType.CODEC.optionalFieldOf("spread_type", RandomSpreadType.LINEAR).forGetter(RandomSpreadStructurePlacement::spreadType)
		)).apply(instance, HavaraQuadPlacement::new)
	).validate(HavaraQuadPlacement::validateQuad);

	private static DataResult<HavaraQuadPlacement> validateQuad(HavaraQuadPlacement p) {
		if (p.spacing() <= p.separation()) {
			return DataResult.error(() -> "Spacing must be larger than separation");
		}
		if ((p.spacing() - p.separation()) + Math.max(QUAD_STEP_X, QUAD_STEP_Z) >= p.spacing()) {
			return DataResult.error(() -> "Separation must leave room for 2x2 quadrant step inside spacing cell");
		}
		return DataResult.success(p);
	}

	public HavaraQuadPlacement(
		Vec3i locateOffset,
		FrequencyReductionMethod frequencyReductionMethod,
		float frequency,
		int salt,
		Optional<ExclusionZone> exclusionZone,
		int spacing,
		int separation,
		RandomSpreadType spreadType
	) {
		super(locateOffset, frequencyReductionMethod, frequency, salt, exclusionZone, spacing, separation, spreadType);
	}

	/**
	 * Deterministic NW quadrant base chunk for any chunk inside the macro spacing cell.
	 */
	public static ChunkPos computeBaseChunk(long seed, int chunkX, int chunkZ) {
		return CANONICAL.getPotentialStructureChunk(seed, chunkX, chunkZ);
	}

	@Override
	protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
		ChunkPos base = this.getPotentialStructureChunk(state.getLevelSeed(), chunkX, chunkZ);
		int dx = chunkX - base.x;
		int dz = chunkZ - base.z;
		return (dx == 0 || dx == QUAD_STEP_X) && (dz == 0 || dz == QUAD_STEP_Z);
	}

	@Override
	public boolean applyAdditionalChunkRestrictions(int chunkX, int chunkZ, long seed) {
		// Evaluate frequency gate identically for all 4 quadrants using the NW base chunk
		ChunkPos base = this.getPotentialStructureChunk(seed, chunkX, chunkZ);
		return super.applyAdditionalChunkRestrictions(base.x, base.z, seed);
	}

	@Override
	public boolean applyInteractionsWithOtherStructures(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
		// Evaluate exclusion zone identically for all 4 quadrants using the shared city center chunk
		ChunkPos base = this.getPotentialStructureChunk(state.getLevelSeed(), chunkX, chunkZ);
		return super.applyInteractionsWithOtherStructures(state, base.x + (QUAD_STEP_X / 2), base.z + (QUAD_STEP_Z / 2));
	}

	@Override
	public BlockPos getLocatePos(ChunkPos chunkPos) {
		// /locate queries the NW base chunk; point players straight to the Grand Central Plaza!
		return new BlockPos(
			(chunkPos.x + (QUAD_STEP_X / 2)) * 16 + 8,
			0,
			(chunkPos.z + (QUAD_STEP_Z / 2)) * 16 + 8
		);
	}

	@Override
	public StructurePlacementType<?> type() {
		return ModStructurePlacements.HAVARA_QUAD;
	}
}


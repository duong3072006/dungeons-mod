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
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Reusable 2x2 Quadrant Macro-Structure Placement extending vanilla RandomSpreadStructurePlacement.
 *
 * Allows monumental structures (> 272 blocks wide/long) to generate at full 1:1 scale across 4 seamlessly
 * stitched StructureStart quadrants (each <= +-7 chunks — cleanly inside Minecraft's +-8 chunk ChunkPyramid limit)
 * with native `/locate structure` support, zero Mixins, and atomic 4-quadrant exclusion/frequency agreement.
 */
public class QuadSpreadPlacement extends RandomSpreadStructurePlacement {
	private static final Map<String, RandomSpreadStructurePlacement> CANONICAL_CACHE = new ConcurrentHashMap<>();

	private final int quadStepX;
	private final int quadStepZ;

	private record BaseFields(
		Vec3i locateOffset,
		FrequencyReductionMethod frequencyReductionMethod,
		float frequency,
		int salt,
		Optional<ExclusionZone> exclusionZone
	) {
	}

	private static final MapCodec<BaseFields> BASE_CODEC = RecordCodecBuilder.mapCodec(instance ->
		instance.group(
			Vec3i.offsetCodec(16).optionalFieldOf("locate_offset", Vec3i.ZERO).forGetter(BaseFields::locateOffset),
			FrequencyReductionMethod.CODEC.optionalFieldOf("frequency_reduction_method", FrequencyReductionMethod.DEFAULT).forGetter(BaseFields::frequencyReductionMethod),
			Codec.floatRange(0.0f, 1.0f).optionalFieldOf("frequency", 1.0f).forGetter(BaseFields::frequency),
			net.minecraft.util.ExtraCodecs.NON_NEGATIVE_INT.fieldOf("salt").forGetter(BaseFields::salt),
			ExclusionZone.CODEC.optionalFieldOf("exclusion_zone").forGetter(BaseFields::exclusionZone)
		).apply(instance, BaseFields::new)
	);

	public static final MapCodec<QuadSpreadPlacement> CODEC = RecordCodecBuilder.<QuadSpreadPlacement>mapCodec(instance ->
		instance.group(
			BASE_CODEC.forGetter(p -> new BaseFields(p.locateOffset(), p.frequencyReductionMethod(), p.frequency(), p.salt(), p.exclusionZone())),
			Codec.intRange(0, 4096).fieldOf("spacing").forGetter(RandomSpreadStructurePlacement::spacing),
			Codec.intRange(0, 4096).fieldOf("separation").forGetter(RandomSpreadStructurePlacement::separation),
			RandomSpreadType.CODEC.optionalFieldOf("spread_type", RandomSpreadType.LINEAR).forGetter(RandomSpreadStructurePlacement::spreadType),
			Codec.intRange(4, 15).fieldOf("quad_step_x").forGetter(QuadSpreadPlacement::quadStepX),
			Codec.intRange(4, 15).fieldOf("quad_step_z").forGetter(QuadSpreadPlacement::quadStepZ)
		).apply(instance, (base, spacing, separation, spreadType, stepX, stepZ) ->
			new QuadSpreadPlacement(
				base.locateOffset(), base.frequencyReductionMethod(), base.frequency(), base.salt(), base.exclusionZone(),
				spacing, separation, spreadType, stepX, stepZ
			)
		)
	).validate(QuadSpreadPlacement::validateQuad);

	private static DataResult<QuadSpreadPlacement> validateQuad(QuadSpreadPlacement p) {
		if (p.spacing() <= p.separation()) {
			return DataResult.error(() -> "Spacing must be larger than separation");
		}
		if ((p.spacing() - p.separation()) + Math.max(p.quadStepX, p.quadStepZ) >= p.spacing()) {
			return DataResult.error(() -> "Separation must leave room for 2x2 quadrant step inside spacing cell");
		}
		return DataResult.success(p);
	}

	public QuadSpreadPlacement(
		Vec3i locateOffset,
		FrequencyReductionMethod frequencyReductionMethod,
		float frequency,
		int salt,
		Optional<ExclusionZone> exclusionZone,
		int spacing,
		int separation,
		RandomSpreadType spreadType,
		int quadStepX,
		int quadStepZ
	) {
		super(locateOffset, frequencyReductionMethod, frequency, salt, exclusionZone, spacing, separation, spreadType);
		this.quadStepX = quadStepX;
		this.quadStepZ = quadStepZ;
	}

	public int quadStepX() {
		return this.quadStepX;
	}

	public int quadStepZ() {
		return this.quadStepZ;
	}

	public static ChunkPos computeBaseChunk(long seed, int spacing, int separation, int salt, int chunkX, int chunkZ) {
		String key = spacing + ":" + separation + ":" + salt;
		RandomSpreadStructurePlacement helper = CANONICAL_CACHE.computeIfAbsent(
			key,
			k -> new RandomSpreadStructurePlacement(spacing, separation, RandomSpreadType.LINEAR, salt)
		);
		return helper.getPotentialStructureChunk(seed, chunkX, chunkZ);
	}

	@Override
	protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
		ChunkPos base = this.getPotentialStructureChunk(state.getLevelSeed(), chunkX, chunkZ);
		int dx = chunkX - base.x;
		int dz = chunkZ - base.z;
		return (dx == 0 || dx == this.quadStepX) && (dz == 0 || dz == this.quadStepZ);
	}

	@Override
	public boolean applyAdditionalChunkRestrictions(int chunkX, int chunkZ, long seed) {
		ChunkPos base = this.getPotentialStructureChunk(seed, chunkX, chunkZ);
		return super.applyAdditionalChunkRestrictions(base.x, base.z, seed);
	}

	@Override
	public boolean applyInteractionsWithOtherStructures(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
		ChunkPos base = this.getPotentialStructureChunk(state.getLevelSeed(), chunkX, chunkZ);
		return super.applyInteractionsWithOtherStructures(
			state,
			base.x + (this.quadStepX / 2),
			base.z + (this.quadStepZ / 2)
		);
	}

	@Override
	public BlockPos getLocatePos(ChunkPos chunkPos) {
		return new BlockPos(
			(chunkPos.x + (this.quadStepX / 2)) * 16 + 8,
			0,
			(chunkPos.z + (this.quadStepZ / 2)) * 16 + 8
		);
	}

	@Override
	public StructurePlacementType<?> type() {
		return ModStructurePlacements.QUAD_SPREAD;
	}
}

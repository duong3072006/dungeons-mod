package com.chroniclekeeps.worldgen.placement;

import com.chroniclekeeps.registry.ModStructurePlacements;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Vec3i;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import java.util.List;
import java.util.Optional;

/**
 * High-performance, deadlock-free RandomSpreadStructurePlacement supporting multiple simultaneous
 * exclusion_zones.
 *
 * Uses O(1) deterministic region-grid math (at most 4 region lookups instead of vanilla's
 * (2*r+1)^2 = 625-chunk brute-force loop) with ZERO recursion, and safely ignores
 * ConcentricRingsStructurePlacement (e.g. minecraft:strongholds) to prevent Worker-Main
 * ForkJoinPool deadlocks during world creation with large biome mods (TerraBlender / BoP).
 */
public class SafeSpreadPlacement extends RandomSpreadStructurePlacement {
	private final List<ExclusionZone> exclusionZones;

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
			ExtraCodecs.NON_NEGATIVE_INT.fieldOf("salt").forGetter(BaseFields::salt),
			ExclusionZone.CODEC.optionalFieldOf("exclusion_zone").forGetter(BaseFields::exclusionZone)
		).apply(instance, BaseFields::new)
	);

	public static final MapCodec<SafeSpreadPlacement> CODEC = RecordCodecBuilder.<SafeSpreadPlacement>mapCodec(instance ->
		instance.group(
			BASE_CODEC.forGetter(p -> new BaseFields(p.locateOffset(), p.frequencyReductionMethod(), p.frequency(), p.salt(), p.exclusionZone())),
			Codec.intRange(0, 4096).fieldOf("spacing").forGetter(RandomSpreadStructurePlacement::spacing),
			Codec.intRange(0, 4096).fieldOf("separation").forGetter(RandomSpreadStructurePlacement::separation),
			RandomSpreadType.CODEC.optionalFieldOf("spread_type", RandomSpreadType.LINEAR).forGetter(RandomSpreadStructurePlacement::spreadType),
			ExclusionZone.CODEC.listOf().optionalFieldOf("exclusion_zones", List.of()).forGetter(SafeSpreadPlacement::exclusionZones)
		).apply(instance, (base, spacing, separation, spreadType, zones) ->
			new SafeSpreadPlacement(
				base.locateOffset(), base.frequencyReductionMethod(), base.frequency(), base.salt(), base.exclusionZone(),
				spacing, separation, spreadType, zones
			)
		)
	).validate(SafeSpreadPlacement::validateSpacing);

	private static DataResult<SafeSpreadPlacement> validateSpacing(SafeSpreadPlacement p) {
		if (p.spacing() <= p.separation()) {
			return DataResult.error(() -> "Spacing must be larger than separation");
		}
		return DataResult.success(p);
	}

	public SafeSpreadPlacement(
		Vec3i locateOffset,
		FrequencyReductionMethod frequencyReductionMethod,
		float frequency,
		int salt,
		Optional<ExclusionZone> exclusionZone,
		int spacing,
		int separation,
		RandomSpreadType spreadType,
		List<ExclusionZone> exclusionZones
	) {
		super(locateOffset, frequencyReductionMethod, frequency, salt, exclusionZone, spacing, separation, spreadType);
		this.exclusionZones = exclusionZones;
	}

	public List<ExclusionZone> exclusionZones() {
		return this.exclusionZones;
	}

	@Override
	public boolean applyInteractionsWithOtherStructures(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
		Optional<ExclusionZone> primary = this.exclusionZone();
		if (primary.isPresent() && isNearStructureSet(state, primary.get(), chunkX, chunkZ)) {
			return false;
		}
		for (ExclusionZone zone : this.exclusionZones) {
			if (isNearStructureSet(state, zone, chunkX, chunkZ)) {
				return false;
			}
		}
		return VanillaStructureExclusion.isChunkClear(this, state, chunkX, chunkZ);
	}

	private static boolean isNearStructureSet(ChunkGeneratorStructureState state, ExclusionZone zone, int chunkX, int chunkZ) {
		StructurePlacement other = zone.otherSet().value().placement();
		int range = zone.chunkCount();
		// NEVER invoke ConcentricRingsStructurePlacement (e.g. strongholds) via hasStructureChunkInRange:
		// getRingPositionsFor().join() blocks Worker-Main threads waiting on the same backgroundExecutor() pool!
		if (other instanceof ConcentricRingsStructurePlacement) {
			return false;
		}
		// O(1) deterministic region-grid check for all RandomSpreadStructurePlacement derivatives:
		// checks at most 4 grid cells instead of (2*range+1)^2 = 625+ chunks, with ZERO recursion.
		if (other instanceof RandomSpreadStructurePlacement spread) {
			int spacing = Math.max(1, spread.spacing());
			long seed = state.getLevelSeed();
			int minRx = Math.floorDiv(chunkX - range, spacing);
			int maxRx = Math.floorDiv(chunkX + range, spacing);
			int minRz = Math.floorDiv(chunkZ - range, spacing);
			int maxRz = Math.floorDiv(chunkZ + range, spacing);
			for (int rx = minRx; rx <= maxRx; rx++) {
				for (int rz = minRz; rz <= maxRz; rz++) {
					ChunkPos cand = spread.getPotentialStructureChunk(seed, rx * spacing, rz * spacing);
					if (Math.abs(cand.x - chunkX) <= range
						&& Math.abs(cand.z - chunkZ) <= range
						&& spread.applyAdditionalChunkRestrictions(cand.x, cand.z, seed)) {
						return true;
					}
				}
			}
			return false;
		}
		return state.hasStructureChunkInRange(zone.otherSet(), chunkX, chunkZ, range);
	}

	@Override
	public StructurePlacementType<?> type() {
		return ModStructurePlacements.SAFE_SPREAD;
	}
}


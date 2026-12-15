package com.chroniclekeeps.mixin;

import com.chroniclekeeps.ChronicleKeepsMod;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.RootSystemFeature;
import net.minecraft.world.level.levelgen.feature.ScatteredOreFeature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Map;

/**
 * Prevents natural Vanilla and Biomes O' Plenty worldgen features (trees, giant mushrooms, waterfalls,
 * lava springs, lakes, boulders, bushes, flowers, vines) from spawning inside or overhanging any
 * Chronicle Keeps structure during initial chunk decoration.
 *
 * Strictly O(1), non-blocking (reads only already-loaded chunks in {@link WorldGenRegion}'s lock-free
 * StaticCache2D), leaves underground ore veins and player-grown saplings completely untouched.
 */
@Mixin(ConfiguredFeature.class)
public abstract class ConfiguredFeatureMixin {
	@Shadow
	@Final
	private Feature<?> feature;

	@Unique
	private static final int SURFACE_HORIZ_PAD = 6;

	@Unique
	private static final int UNDERGROUND_HORIZ_PAD = 2;

	@Inject(method = "place", at = @At("HEAD"), cancellable = true)
	private void chroniclekeeps$blockNaturalFeaturesInsideStructures(
		WorldGenLevel level,
		ChunkGenerator generator,
		RandomSource random,
		BlockPos pos,
		CallbackInfoReturnable<Boolean> cir
	) {
		// Worldgen-only: never interfere with player-placed saplings, bonemeal, or runtime placement
		if (!(level instanceof WorldGenRegion region)) {
			return;
		}
		// Never suppress underground mineral ore generation
		if (this.feature instanceof OreFeature
			|| this.feature instanceof ScatteredOreFeature
			|| this.feature instanceof RootSystemFeature) {
			return;
		}

		int x = pos.getX();
		int y = pos.getY();
		int z = pos.getZ();
		int cx = x >> 4;
		int cz = z >> 4;
		int localX = x & 15;
		int localZ = z & 15;

		Registry<Structure> structureRegistry = null;

		if (chroniclekeeps$isBlockedInChunk(region, cx, cz, x, y, z, structureRegistry)) {
			cir.setReturnValue(false);
			return;
		}

		// Also guard cross-chunk overhanging canopies/springs near chunk borders (+-6 blocks)
		int dx = localX < SURFACE_HORIZ_PAD ? -1 : (localX > 15 - SURFACE_HORIZ_PAD ? 1 : 0);
		int dz = localZ < SURFACE_HORIZ_PAD ? -1 : (localZ > 15 - SURFACE_HORIZ_PAD ? 1 : 0);
		if (dx != 0 && chroniclekeeps$isBlockedInChunk(region, cx + dx, cz, x, y, z, structureRegistry)) {
			cir.setReturnValue(false);
			return;
		}
		if (dz != 0 && chroniclekeeps$isBlockedInChunk(region, cx, cz + dz, x, y, z, structureRegistry)) {
			cir.setReturnValue(false);
			return;
		}
		if (dx != 0 && dz != 0 && chroniclekeeps$isBlockedInChunk(region, cx + dx, cz + dz, x, y, z, structureRegistry)) {
			cir.setReturnValue(false);
		}
	}

	@Unique
	private static boolean chroniclekeeps$isBlockedInChunk(
		WorldGenRegion region,
		int chunkX,
		int chunkZ,
		int x,
		int y,
		int z,
		Registry<Structure> cachedRegistry
	) {
		ChunkAccess refChunk = region.getChunk(chunkX, chunkZ, ChunkStatus.STRUCTURE_REFERENCES, false);
		if (refChunk == null) {
			return false;
		}
		Map<Structure, LongSet> allRefs = refChunk.getAllReferences();
		if (allRefs.isEmpty()) {
			return false;
		}

		Registry<Structure> registry = cachedRegistry;
		for (Map.Entry<Structure, LongSet> entry : allRefs.entrySet()) {
			Structure structure = entry.getKey();
			LongSet starts = entry.getValue();
			if (starts == null || starts.isEmpty()) {
				continue;
			}
			if (registry == null) {
				registry = region.registryAccess().registryOrThrow(Registries.STRUCTURE);
			}
			ResourceLocation id = registry.getKey(structure);
			if (id == null || !ChronicleKeepsMod.MOD_ID.equals(id.getNamespace())) {
				continue;
			}

			GenerationStep.Decoration step = structure.step();
			boolean undergroundOnly = step == GenerationStep.Decoration.UNDERGROUND_STRUCTURES
				|| step == GenerationStep.Decoration.UNDERGROUND_DECORATION;
			int hPad = undergroundOnly ? UNDERGROUND_HORIZ_PAD : SURFACE_HORIZ_PAD;

			LongIterator it = starts.iterator();
			while (it.hasNext()) {
				long packedStart = it.nextLong();
				ChunkAccess startChunk = region.getChunk(
					ChunkPos.getX(packedStart),
					ChunkPos.getZ(packedStart),
					ChunkStatus.STRUCTURE_STARTS,
					false
				);
				if (startChunk == null) {
					continue;
				}
				StructureStart start = startChunk.getStartForStructure(structure);
				if (start == null || !start.isValid()) {
					continue;
				}

				BoundingBox total = start.getBoundingBox();
				if (x < total.minX() - hPad || x > total.maxX() + hPad
					|| z < total.minZ() - hPad || z > total.maxZ() + hPad) {
					continue;
				}
				if (y < total.minY() - (undergroundOnly ? 2 : 24)) {
					continue;
				}
				if (undergroundOnly && y > total.maxY() + 2) {
					continue;
				}

				List<StructurePiece> pieces = start.getPieces();
				if (pieces.size() <= 1) {
					return true;
				}
				for (int i = 0, n = pieces.size(); i < n; i++) {
					BoundingBox pb = pieces.get(i).getBoundingBox();
					if (x >= pb.minX() - hPad && x <= pb.maxX() + hPad
						&& z >= pb.minZ() - hPad && z <= pb.maxZ() + hPad
						&& y >= pb.minY() - (undergroundOnly ? 2 : 24)
						&& (!undergroundOnly || y <= pb.maxY() + 2)) {
						return true;
					}
				}
			}
		}
		return false;
	}
}

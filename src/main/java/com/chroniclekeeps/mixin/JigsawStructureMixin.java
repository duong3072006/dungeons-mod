package com.chroniclekeeps.mixin;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * Lightweight O(1) anti-pit, anti-cliff & deep-water pre-filter exclusively for Chronicle Keeps' 6 Grand Villages
 * (`chroniclekeeps:village/*`). Ensures the modular 31x31 central plaza never spawns buried inside a sunken pit
 * or perched over a cliff/abyss deeper than its y=-14 deep foundations, while letting modular terrain_matching
 * streets and y=-14 buildings adapt smoothly across natural rolling hills. Leaves all megadungeons, landmarks,
 * photo spots, and vanilla structures 100% untouched.
 */
@Mixin(JigsawStructure.class)
public abstract class JigsawStructureMixin {
	@Shadow
	@Final
	private Holder<StructureTemplatePool> startPool;

	@Inject(method = "findGenerationPoint", at = @At("HEAD"), cancellable = true)
	private void chroniclekeeps$rejectSteepMountainCliffsForVillages(
		Structure.GenerationContext context,
		CallbackInfoReturnable<Optional<Structure.GenerationStub>> cir
	) {
		ResourceLocation poolId = this.startPool.unwrapKey().map(ResourceKey::location).orElse(null);
		if (poolId == null
			|| !ChronicleKeepsMod.MOD_ID.equals(poolId.getNamespace())
			|| !poolId.getPath().startsWith("village/")) {
			return;
		}

		boolean isMountain = poolId.getPath().startsWith("village/mountain_citadel/");
		boolean isWetland = poolId.getPath().startsWith("village/wetland_taiga_settlement/");

		ChunkPos chunkPos = context.chunkPos();
		int cx = chunkPos.getMiddleBlockX();
		int cz = chunkPos.getMiddleBlockZ();
		// Fast O(1) biome pre-check BEFORE running 34 terrain heightmap queries!
		if (!MedievalBlocks.passesSurfaceBiomePreCheck(context, cx, cz)) {
			cir.setReturnValue(Optional.empty());
			return;
		}
		ChunkGenerator generator = context.chunkGenerator();
		LevelHeightAccessor level = context.heightAccessor();
		RandomState randomState = context.randomState();
		int seaLevel = generator.getSeaLevel();

		int centerSurface = generator.getFirstOccupiedHeight(cx, cz, Heightmap.Types.WORLD_SURFACE_WG, level, randomState);
		int centerFloor = generator.getFirstOccupiedHeight(cx, cz, Heightmap.Types.OCEAN_FLOOR_WG, level, randomState);

		// Reject open deep water / sunken riverbeds
		int minFloor = isWetland ? (seaLevel - 3) : (seaLevel - 1);
		if (centerSurface < seaLevel - 1 || centerFloor < minFloor) {
			cir.setReturnValue(Optional.empty());
			return;
		}

		// 1. Inner core ring (±15 blocks = exact perimeter of the 31x31 central plaza):
		//    Strictly prevent sunken-pit spawns (surrounding ground towering above center)
		//    and prevent cliff drop-offs deeper than our y=-14 deep foundations.
		int[][] innerOffsets = {
			{ 15, 0 }, { -15, 0 }, { 0, 15 }, { 0, -15 },
			{ 12, 12 }, { -12, 12 }, { 12, -12 }, { -12, -12 }
		};
		int innerMinY = centerSurface;
		int innerMaxY = centerSurface;
		int deepWaterCorners = 0;

		for (int[] off : innerOffsets) {
			int sx = cx + off[0];
			int sz = cz + off[1];
			int sy = generator.getFirstOccupiedHeight(sx, sz, Heightmap.Types.WORLD_SURFACE_WG, level, randomState);
			int fl = generator.getFirstOccupiedHeight(sx, sz, Heightmap.Types.OCEAN_FLOOR_WG, level, randomState);
			if (sy < innerMinY) innerMinY = sy;
			if (sy > innerMaxY) innerMaxY = sy;
			if (fl < seaLevel - 4) {
				deepWaterCorners++;
			}
		}

		// Reject sunken depressions (anti-sinking) and steep drop-offs beyond foundation reach (anti-floating)
		int maxInnerClimbAboveCenter = isMountain ? 8 : 5;
		int maxInnerDropBelowCenter = isMountain ? 12 : 10;
		if ((innerMaxY - centerSurface) > maxInnerClimbAboveCenter
			|| (centerSurface - innerMinY) > maxInnerDropBelowCenter
			|| deepWaterCorners > (isWetland ? 2 : 1)) {
			cir.setReturnValue(Optional.empty());
			return;
		}

		// 2. Outer district ring (±36 blocks = surrounding avenues, plots, and entrance gates):
		//    Modular terrain_matching roads + y=-14 buildings handle natural rolling hills cleanly,
		//    so only reject sheer vertical cliffs, abyssal chasms, or open deep ocean expanses.
		int[][] outerOffsets = {
			{ 36, 0 }, { -36, 0 }, { 0, 36 }, { 0, -36 },
			{ 28, 28 }, { -28, 28 }, { 28, -28 }, { -28, -28 }
		};
		int outerMinY = innerMinY;
		int outerMaxY = innerMaxY;
		int outerDeepWater = 0;

		for (int[] off : outerOffsets) {
			int sx = cx + off[0];
			int sz = cz + off[1];
			int sy = generator.getFirstOccupiedHeight(sx, sz, Heightmap.Types.WORLD_SURFACE_WG, level, randomState);
			int fl = generator.getFirstOccupiedHeight(sx, sz, Heightmap.Types.OCEAN_FLOOR_WG, level, randomState);
			if (sy < outerMinY) outerMinY = sy;
			if (sy > outerMaxY) outerMaxY = sy;
			if (fl < seaLevel - 5) {
				outerDeepWater++;
			}
		}

		if (outerDeepWater > (isWetland ? 3 : 2)) {
			cir.setReturnValue(Optional.empty());
			return;
		}

		int maxOuterRelief = isMountain ? 38 : 26;
		int maxOuterClimb = isMountain ? 22 : 15;
		if ((outerMaxY - outerMinY) > maxOuterRelief || (outerMaxY - centerSurface) > maxOuterClimb) {
			cir.setReturnValue(Optional.empty());
		}
	}
}


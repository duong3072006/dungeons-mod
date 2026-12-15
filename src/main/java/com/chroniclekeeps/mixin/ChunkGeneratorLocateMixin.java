package com.chroniclekeeps.mixin;

import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

/**
 * Prevents {@code /locate structure} from freezing the integrated/dedicated server thread in modded
 * Biomes O' Plenty + TerraBlender worlds:
 * <ul>
 *   <li>Pre-filters excluded candidate chunks via O(1) {@code placement.applyInteractionsWithOtherStructures}
 *       BEFORE {@code getStructureGeneratingAt} synchronously loads chunks at {@code ChunkStatus.STRUCTURE_STARTS}.</li>
 *   <li>Enforces a safe wall-clock search budget ({@code 4.5s}) per {@code findNearestMapStructure} call so
 *       searching for ultra-rare or absent structures cleanly returns instead of locking the game indefinitely.</li>
 * </ul>
 */
@Mixin(ChunkGenerator.class)
public abstract class ChunkGeneratorLocateMixin {
	@Unique
	private static final long CHRONICLEKEEPS_LOCATE_BUDGET_NANOS = 4_500_000_000L; // 4.5 seconds max

	@Unique
	private static final ThreadLocal<Long> CHRONICLEKEEPS_LOCATE_DEADLINE = new ThreadLocal<>();

	@Inject(method = "findNearestMapStructure", at = @At("HEAD"))
	private void chroniclekeeps$beginLocateBudget(
		ServerLevel level,
		HolderSet<Structure> structureSet,
		BlockPos pos,
		int searchRadius,
		boolean skipKnownStructures,
		CallbackInfoReturnable<Pair<BlockPos, Holder<Structure>>> cir
	) {
		CHRONICLEKEEPS_LOCATE_DEADLINE.set(System.nanoTime() + CHRONICLEKEEPS_LOCATE_BUDGET_NANOS);
	}

	@Inject(method = "findNearestMapStructure", at = @At("RETURN"))
	private void chroniclekeeps$endLocateBudget(
		ServerLevel level,
		HolderSet<Structure> structureSet,
		BlockPos pos,
		int searchRadius,
		boolean skipKnownStructures,
		CallbackInfoReturnable<Pair<BlockPos, Holder<Structure>>> cir
	) {
		CHRONICLEKEEPS_LOCATE_DEADLINE.remove();
	}

	@Inject(
		method = "getNearestGeneratedStructure(Ljava/util/Set;Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/world/level/StructureManager;IIIZJLnet/minecraft/world/level/levelgen/structure/placement/RandomSpreadStructurePlacement;)Lcom/mojang/datafixers/util/Pair;",
		at = @At("HEAD"),
		cancellable = true
	)
	private static void chroniclekeeps$abortRingWhenBudgetExceeded(
		Set<Holder<Structure>> structures,
		LevelReader levelReader,
		StructureManager structureManager,
		int sectionX,
		int sectionZ,
		int ringRadius,
		boolean skipKnownStructures,
		long seed,
		RandomSpreadStructurePlacement placement,
		CallbackInfoReturnable<Pair<BlockPos, Holder<Structure>>> cir
	) {
		Long deadline = CHRONICLEKEEPS_LOCATE_DEADLINE.get();
		if (deadline != null && System.nanoTime() > deadline) {
			cir.setReturnValue(null);
		}
	}

	@Inject(method = "getStructureGeneratingAt", at = @At("HEAD"), cancellable = true)
	private static void chroniclekeeps$skipExcludedOrTimedOutChunk(
		Set<Holder<Structure>> structures,
		LevelReader levelReader,
		StructureManager structureManager,
		boolean skipKnownStructures,
		StructurePlacement placement,
		ChunkPos chunkPos,
		CallbackInfoReturnable<Pair<BlockPos, Holder<Structure>>> cir
	) {
		Long deadline = CHRONICLEKEEPS_LOCATE_DEADLINE.get();
		if (deadline != null && System.nanoTime() > deadline) {
			cir.setReturnValue(null);
			return;
		}
		// Avoid synchronous ChunkStatus.STRUCTURE_STARTS loads on chunks already rejected by exclusion zones!
		if (levelReader instanceof ServerLevel serverLevel
			&& placement instanceof RandomSpreadStructurePlacement
			&& !placement.applyInteractionsWithOtherStructures(
				serverLevel.getChunkSource().getGeneratorState(),
				chunkPos.x,
				chunkPos.z
			)) {
			cir.setReturnValue(null);
		}
	}
}

package com.chroniclekeeps.mixin;

import com.chroniclekeeps.worldgen.placement.VanillaStructureExclusion;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(StructurePlacement.class)
public abstract class StructurePlacementMixin {
	@Inject(
		method = "applyInteractionsWithOtherStructures",
		at = @At("RETURN"),
		cancellable = true
	)
	private void chroniclekeeps$enforceVanillaAndCrossSetExclusion(
		ChunkGeneratorStructureState state,
		int chunkX,
		int chunkZ,
		CallbackInfoReturnable<Boolean> cir
	) {
		if (!cir.getReturnValueZ()) {
			return;
		}
		if (!VanillaStructureExclusion.isChunkClear((StructurePlacement) (Object) this, state, chunkX, chunkZ)) {
			cir.setReturnValue(false);
		}
	}
}


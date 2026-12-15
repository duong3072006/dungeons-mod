package com.chroniclekeeps.mixin;

import com.chroniclekeeps.worldgen.CanarySanctuaryGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Blocks all natural Vanilla and modded monster spawning inside and around Canary Ring Citadel
 * ({@code chroniclekeeps:canary_civ}) before any entity is even allocated.
 */
@Mixin(NaturalSpawner.class)
public abstract class NaturalSpawnerMixin {
	@Inject(method = "isValidSpawnPostitionForType", at = @At("HEAD"), cancellable = true)
	private static void chroniclekeeps$blockMonstersInCanarySanctuary(
		ServerLevel level,
		MobCategory category,
		StructureManager structureManager,
		ChunkGenerator generator,
		MobSpawnSettings.SpawnerData data,
		BlockPos.MutableBlockPos pos,
		double sqDistToNearestPlayer,
		CallbackInfoReturnable<Boolean> cir
	) {
		if (category == MobCategory.MONSTER
			&& CanarySanctuaryGuard.isInSanctuary(level, pos.getX() + 0.5, pos.getZ() + 0.5)) {
			cir.setReturnValue(false);
		}
	}
}


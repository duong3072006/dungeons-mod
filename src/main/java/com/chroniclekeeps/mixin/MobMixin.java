package com.chroniclekeeps.mixin;

import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.RaceType;
import com.chroniclekeeps.worldgen.CanarySanctuaryGuard;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ServerLevelAccessor;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
public abstract class MobMixin {
	// Undead: Zombies and Skeletons do not actively target Undead players unless provoked first
	@Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
	private void chroniclekeeps$undeadNeutralToZombiesAndSkeletons(@Nullable LivingEntity target, CallbackInfo ci) {
		if (!(target instanceof Player player)) return;
		if (ModAttachments.getRace(player) != RaceType.UNDEAD) return;
		Mob self = (Mob) (Object) this;
		if (self.getType().is(EntityTypeTags.ZOMBIES) || self.getType().is(EntityTypeTags.SKELETONS)) {
			// Allow retaliation if the player attacked this mob first
			if (self.getLastHurtByMob() != player) {
				ci.cancel();
			}
		}
	}

	// Preserve explicitly player-spawned mobs (Spawn Egg / /summon) inside Canary Ring Citadel Sanctuary
	@Inject(method = "finalizeSpawn", at = @At("HEAD"))
	private void chroniclekeeps$tagManualSpawn(
		ServerLevelAccessor level,
		DifficultyInstance difficulty,
		MobSpawnType reason,
		@Nullable SpawnGroupData spawnData,
		CallbackInfoReturnable<SpawnGroupData> cir
	) {
		if (reason == MobSpawnType.SPAWN_EGG || reason == MobSpawnType.COMMAND) {
			((Mob) (Object) this).addTag(CanarySanctuaryGuard.MANUAL_SPAWN_TAG);
		}
	}
}


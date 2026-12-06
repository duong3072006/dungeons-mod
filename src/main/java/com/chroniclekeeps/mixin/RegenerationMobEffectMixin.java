package com.chroniclekeeps.mixin;

import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.RaceType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.world.effect.RegenerationMobEffect")
public abstract class RegenerationMobEffectMixin {
	// Undead: Regeneration deals magic damage instead of healing
	@Inject(method = "applyEffectTick", at = @At("HEAD"), cancellable = true)
	private void chroniclekeeps$undeadInvertRegen(LivingEntity entity, int amplifier, CallbackInfoReturnable<Boolean> cir) {
		if (entity instanceof Player player && ModAttachments.getRace(player) == RaceType.UNDEAD) {
			entity.hurt(entity.damageSources().magic(), 1.0F);
			cir.setReturnValue(true);
		}
	}
}

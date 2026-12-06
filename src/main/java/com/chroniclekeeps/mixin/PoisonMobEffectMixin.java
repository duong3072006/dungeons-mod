package com.chroniclekeeps.mixin;

import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.RaceType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.world.effect.PoisonMobEffect")
public abstract class PoisonMobEffectMixin {
	// Dwarf: -50% Poison damage per tick
	@Inject(method = "applyEffectTick", at = @At("HEAD"), cancellable = true)
	private void chroniclekeeps$halveDwarfPoisonDamage(LivingEntity entity, int amplifier, CallbackInfoReturnable<Boolean> cir) {
		if (entity instanceof Player player && ModAttachments.getRace(player) == RaceType.DWARF) {
			if (entity.getHealth() > 1.0F) {
				entity.hurt(entity.damageSources().magic(), 0.5F);
			}
			cir.setReturnValue(true);
		}
	}
}

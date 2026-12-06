package com.chroniclekeeps.mixin;

import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.RaceType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CrossbowItem.class)
public abstract class CrossbowItemMixin {
	// Goblin (fast crossbow reload: -28%) & Elf (faster draw: -15%)
	@Inject(method = "getChargeDuration", at = @At("RETURN"), cancellable = true)
	private static void chroniclekeeps$boostCrossbowCharge(ItemStack stack, LivingEntity entity, CallbackInfoReturnable<Integer> cir) {
		if (!(entity instanceof Player player)) return;
		RaceType race = ModAttachments.getRace(player);
		int base = cir.getReturnValue();
		if (race == RaceType.GOBLIN) {
			cir.setReturnValue(Math.max(5, Math.round(base * 0.72F)));
		} else if (race == RaceType.ELF) {
			cir.setReturnValue(Math.max(5, Math.round(base * 0.85F)));
		}
	}

	// Elf (+15% crossbow damage) & Avian (+15% crossbow damage while airborne)
	@Inject(method = "shootProjectile", at = @At("HEAD"))
	private void chroniclekeeps$boostRaceCrossbowBolt(
		LivingEntity shooter, Projectile projectile, int index, float velocity, float inaccuracy, float angle, @Nullable LivingEntity target, CallbackInfo ci
	) {
		if (!(shooter instanceof Player player) || !(projectile instanceof AbstractArrow arrow)) return;
		RaceType race = ModAttachments.getRace(player);
		if (race == RaceType.ELF) {
			arrow.setBaseDamage(arrow.getBaseDamage() * 1.15);
		} else if (race == RaceType.AVIAN && !player.onGround()) {
			arrow.setBaseDamage(arrow.getBaseDamage() * 1.15);
		}
	}
}


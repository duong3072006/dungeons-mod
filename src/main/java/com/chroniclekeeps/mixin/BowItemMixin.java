package com.chroniclekeeps.mixin;

import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.RaceType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BowItem.class)
public abstract class BowItemMixin {
	@Unique
	private static final ThreadLocal<LivingEntity> CHRONICLEKEEPS_BOW_USER = new ThreadLocal<>();

	@Inject(method = "releaseUsing", at = @At("HEAD"))
	private void chroniclekeeps$captureBowUser(ItemStack stack, Level level, LivingEntity entity, int timeLeft, CallbackInfo ci) {
		CHRONICLEKEEPS_BOW_USER.set(entity);
	}

	// Elf: 25% faster bow draw speed
	@ModifyArg(
		method = "releaseUsing",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/BowItem;getPowerForTime(I)F"),
		index = 0
	)
	private int chroniclekeeps$boostElfBowDraw(int chargeTicks) {
		LivingEntity entity = CHRONICLEKEEPS_BOW_USER.get();
		if (entity instanceof Player player && ModAttachments.getRace(player) == RaceType.ELF) {
			return (int) Math.ceil(chargeTicks * 1.25F);
		}
		return chargeTicks;
	}

	@Inject(method = "releaseUsing", at = @At("RETURN"))
	private void chroniclekeeps$clearBowUser(ItemStack stack, Level level, LivingEntity entity, int timeLeft, CallbackInfo ci) {
		CHRONICLEKEEPS_BOW_USER.remove();
	}

	// Elf (+15% bow damage) & Avian (+15% bow damage while airborne)
	@Inject(method = "shootProjectile", at = @At("HEAD"))
	private void chroniclekeeps$boostRaceArrowDamage(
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


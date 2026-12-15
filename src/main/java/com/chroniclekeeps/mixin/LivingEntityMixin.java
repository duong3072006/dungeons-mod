package com.chroniclekeeps.mixin;

import com.chroniclekeeps.entity.RootedAnchorAccess;
import com.chroniclekeeps.item.CatacombSoulWeaverCleaverItem;
import com.chroniclekeeps.item.FoundryMagmaWyrmWhipbladeItem;
import com.chroniclekeeps.item.InfernalCentaurTridentItem;
import com.chroniclekeeps.item.InfernalTuskFlailItem;
import com.chroniclekeeps.item.WarpedVoidMantisKusarigamaItem;
import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.PlayerAttackAccess;
import com.chroniclekeeps.race.RacePassiveHandler;
import com.chroniclekeeps.race.RaceType;
import com.chroniclekeeps.registry.ModEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin implements RootedAnchorAccess {
	@Unique
	private static final ThreadLocal<Boolean> CHRONICLEKEEPS_RESCALING_HURT = ThreadLocal.withInitial(() -> Boolean.FALSE);

	@Unique
	private boolean chroniclekeeps$rootAnchorActive;
	@Unique
	private double chroniclekeeps$rootX;
	@Unique
	private double chroniclekeeps$rootZ;
	@Unique
	@Nullable
	private UUID chroniclekeeps$rootCasterUuid;
	@Unique
	private int chroniclekeeps$rootElapsedTicks;

	@Override
	public void chroniclekeeps$setRootAnchor(double rootX, double rootZ, @Nullable UUID casterUuid) {
		this.chroniclekeeps$rootAnchorActive = true;
		this.chroniclekeeps$rootX = rootX;
		this.chroniclekeeps$rootZ = rootZ;
		this.chroniclekeeps$rootCasterUuid = casterUuid;
		this.chroniclekeeps$rootElapsedTicks = 0;
	}

	@Override
	public void chroniclekeeps$clearRootAnchor() {
		this.chroniclekeeps$rootAnchorActive = false;
		this.chroniclekeeps$rootCasterUuid = null;
		this.chroniclekeeps$rootElapsedTicks = 0;
	}

	@Override
	public boolean chroniclekeeps$hasRootAnchor() {
		return this.chroniclekeeps$rootAnchorActive;
	}

	@Override
	public double chroniclekeeps$getRootX() {
		return this.chroniclekeeps$rootX;
	}

	@Override
	public double chroniclekeeps$getRootZ() {
		return this.chroniclekeeps$rootZ;
	}

	@Override
	@Nullable
	public UUID chroniclekeeps$getRootCasterUuid() {
		return this.chroniclekeeps$rootCasterUuid;
	}

	@Override
	public int chroniclekeeps$incrementRootTicks() {
		return ++this.chroniclekeeps$rootElapsedTicks;
	}

	// Undead: Instant Health damages and Instant Harm heals
	@Inject(method = "isInvertedHealAndHarm", at = @At("HEAD"), cancellable = true)
	private void chroniclekeeps$undeadInvertHealHarm(CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof Player player && ModAttachments.getRace(player) == RaceType.UNDEAD) {
			cir.setReturnValue(true);
		}
	}

	// Undead: immune to Poison and Wither
	@Inject(method = "canBeAffected", at = @At("HEAD"), cancellable = true)
	private void chroniclekeeps$undeadEffectImmunity(MobEffectInstance effect, CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof Player player && ModAttachments.getRace(player) == RaceType.UNDEAD) {
			if (effect.is(MobEffects.POISON) || effect.is(MobEffects.WITHER)) {
				cir.setReturnValue(false);
			}
		}
	}

	// Human (-20% duration on harmful effects) & Dwarf (-50% duration on Poison)
	@ModifyVariable(
		method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
		at = @At("HEAD"),
		argsOnly = true
	)
	private MobEffectInstance chroniclekeeps$shortenNegativeEffectDuration(MobEffectInstance effect) {
		if (effect == null || effect.isInfiniteDuration()) return effect;
		// Keep Jungle Sentinel's Rooted snare & Jump Lock (amp 128) synced at exact 60 ticks (3.0s)
		if (effect.is(ModEffects.ROOTED) || (effect.is(MobEffects.JUMP) && effect.getAmplifier() == 128)) {
			return effect;
		}
		if (!((Object) this instanceof Player player)) return effect;

		RaceType race = ModAttachments.getRace(player);
		int duration = effect.getDuration();
		if (duration <= 1) return effect;

		float mult = 1.0F;
		if (race == RaceType.HUMAN && effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
			mult = 0.80F;
		} else if (race == RaceType.DWARF && effect.is(MobEffects.POISON)) {
			mult = 0.50F;
		}
		if (mult >= 0.999F) return effect;

		int newDur = Math.max(1, Math.round(duration * mult));
		return new MobEffectInstance(
			effect.getEffect(),
			newDur,
			effect.getAmplifier(),
			effect.isAmbient(),
			effect.isVisible(),
			effect.showIcon()
		);
	}

	// Incoming damage resistances (Fire/Lava & Fall damage) using recursion-safe rescale
	@Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
	private void chroniclekeeps$modifyIncomingDamage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
		if (Boolean.TRUE.equals(CHRONICLEKEEPS_RESCALING_HURT.get())) return;
		if (amount <= 0.0F || !((Object) this instanceof Player player)) return;

		if (source.is(DamageTypeTags.IS_FALL) && WarpedVoidMantisKusarigamaItem.isFallImmune(player)) {
			player.fallDistance = 0.0f;
			cir.setReturnValue(false);
			return;
		}

		RaceType race = ModAttachments.getRace(player);
		if (race == RaceType.NONE) return;

		float mult = 1.0F;
		if (race == RaceType.DRAGONBORN && source.is(DamageTypeTags.IS_FIRE)) {
			mult = 0.30F; // -70% fire & lava damage
		} else if (source.is(DamageTypeTags.IS_FALL)) {
			mult = switch (race) {
				case BEASTKIN -> 0.60F;   // -40% fall damage
				case DRAGONBORN -> 0.55F; // -45% fall damage (draconic wings cushion landing)
				case AVIAN -> 0.25F;      // -75% fall damage
				case ANGEL -> 0.20F;      // -80% fall damage
				default -> 1.0F;
			};
		}

		if (mult < 0.999F) {
			CHRONICLEKEEPS_RESCALING_HURT.set(Boolean.TRUE);
			try {
				cir.setReturnValue(((LivingEntity) (Object) this).hurt(source, amount * mult));
			} finally {
				CHRONICLEKEEPS_RESCALING_HURT.set(Boolean.FALSE);
			}
		}
	}

	// Post-hit trigger for Beastkin Bleeding & Dragonborn Heavy/Crit AoE Knockback
	@Inject(method = "hurt", at = @At("RETURN"))
	private void chroniclekeeps$onHurtSuccess(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
		if (!cir.getReturnValue() || Boolean.TRUE.equals(CHRONICLEKEEPS_RESCALING_HURT.get())) return;
		if (source.getDirectEntity() instanceof Player attacker && attacker instanceof PlayerAttackAccess access) {
			RacePassiveHandler.onMeleeHitLanded(attacker, (LivingEntity) (Object) this, access.chroniclekeeps$wasLastCrit(), access.chroniclekeeps$wasLastHeavy());
		}
	}

	// Elf: -15% mob detection visibility range
	@Inject(method = "getVisibilityPercent", at = @At("RETURN"), cancellable = true)
	private void chroniclekeeps$reduceElfVisibility(Entity lookingEntity, CallbackInfoReturnable<Double> cir) {
		if ((Object) this instanceof Player player && ModAttachments.getRace(player) == RaceType.ELF) {
			cir.setReturnValue(cir.getReturnValue() * 0.85);
		}
	}

	// Undead & Lizardfolk: infinite underwater air supply
	@Inject(method = "decreaseAirSupply", at = @At("HEAD"), cancellable = true)
	private void chroniclekeeps$infiniteUnderwaterBreath(int currentAir, CallbackInfoReturnable<Integer> cir) {
		if ((Object) this instanceof Player player) {
			RaceType race = ModAttachments.getRace(player);
			if (race == RaceType.UNDEAD || race == RaceType.LIZARDFOLK) {
				cir.setReturnValue(currentAir);
			}
		}
	}

	// Rooted status: hard-cancel vertical jump impulse on both client and server
	@Inject(method = "jumpFromGround", at = @At("HEAD"), cancellable = true)
	private void chroniclekeeps$blockJumpWhileRooted(CallbackInfo ci) {
		if (((LivingEntity) (Object) this).hasEffect(ModEffects.ROOTED)) {
			ci.cancel();
		}
	}

	// Clean up Rooted coordinate anchor immediately when the effect ends, is cleared, or entity dies
	@Inject(method = "onEffectRemoved", at = @At("TAIL"))
	private void chroniclekeeps$clearRootAnchorOnEffectRemoved(MobEffectInstance effect, CallbackInfo ci) {
		if (effect != null && effect.is(ModEffects.ROOTED)) {
			chroniclekeeps$clearRootAnchor();
		}
	}

	// Synchronized GeckoLib swing trigger for Boss animated melee weapons on BOTH air-swings and entity hits (F1 & F5)
	@Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Z)V", at = @At("HEAD"))
	private void chroniclekeeps$triggerFlailSwingAnim(InteractionHand hand, boolean updateSelf, CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!self.level().isClientSide && self.level() instanceof ServerLevel sl) {
			if (!self.swinging || self.swingTime < 0 || self.swingTime >= 3) {
				ItemStack held = self.getItemInHand(hand);
				if (held.getItem() instanceof InfernalTuskFlailItem flail) {
					flail.triggerAttackSwing(sl, self, held);
				} else if (held.getItem() instanceof CatacombSoulWeaverCleaverItem cleaver) {
					cleaver.triggerAttackSwing(sl, self, held);
				} else if (held.getItem() instanceof FoundryMagmaWyrmWhipbladeItem whipblade) {
					whipblade.triggerAttackSwing(sl, self, held);
				} else if (held.getItem() instanceof WarpedVoidMantisKusarigamaItem kusarigama) {
					kusarigama.triggerAttackSwing(sl, self, held);
				} else if (held.getItem() instanceof InfernalCentaurTridentItem trident) {
					trident.triggerAttackSwing(sl, self, held);
				}
			}
		}
	}
}

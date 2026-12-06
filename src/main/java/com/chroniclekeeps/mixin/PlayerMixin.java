package com.chroniclekeeps.mixin;

import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.PlayerAttackAccess;
import com.chroniclekeeps.race.RacePassiveHandler;
import com.chroniclekeeps.race.RaceType;
import com.chroniclekeeps.registry.ModEffects;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerMixin implements PlayerAttackAccess {
	@Shadow
	protected FoodData foodData;

	@Unique
	private boolean chroniclekeeps$lastCrit;
	@Unique
	private boolean chroniclekeeps$lastHeavy;
	@Unique
	private Entity chroniclekeeps$currentAttackTarget;

	@Override
	public boolean chroniclekeeps$wasLastCrit() {
		return this.chroniclekeeps$lastCrit;
	}

	@Override
	public boolean chroniclekeeps$wasLastHeavy() {
		return this.chroniclekeeps$lastHeavy;
	}

	@Unique
	private static final Component CHRONICLEKEEPS_SPACE = Component.literal(" ");
	@Unique
	private static final Map<Block, Boolean> CHRONICLEKEEPS_STONE_ORE_CACHE = new ConcurrentHashMap<>();

	// Chat & nameplate display: prepend colored [RaceName] badge before player's display name
	@Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
	private void chroniclekeeps$prependRaceChatPrefix(CallbackInfoReturnable<Component> cir) {
		Player self = (Player) (Object) this;
		RaceType race = ModAttachments.getRace(self);
		if (race != null && race.isSelectable()) {
			Component base = cir.getReturnValue();
			if (base != null) {
				cir.setReturnValue(Component.empty().append(race.chatBracketName()).append(CHRONICLEKEEPS_SPACE).append(base));
			}
		}
	}

	// Human: +15% EXP gained
	@ModifyVariable(method = "giveExperiencePoints", at = @At("HEAD"), argsOnly = true)
	private int chroniclekeeps$boostHumanExp(int xp) {
		if (xp <= 0) return xp;
		Player self = (Player) (Object) this;
		if (ModAttachments.getRace(self) == RaceType.HUMAN) {
			return Math.max(xp + 1, (int) Math.round(xp * 1.15));
		}
		return xp;
	}

	// Dwarf: +25% mining speed on stone & ores
	@Inject(method = "getDestroySpeed", at = @At("RETURN"), cancellable = true)
	private void chroniclekeeps$boostDwarfMining(BlockState state, CallbackInfoReturnable<Float> cir) {
		Player self = (Player) (Object) this;
		if (ModAttachments.getRace(self) != RaceType.DWARF) return;
		if (chroniclekeeps$isStoneOrOre(state)) {
			cir.setReturnValue(cir.getReturnValue() * 1.25F);
		}
	}

	@Unique
	private static boolean chroniclekeeps$isStoneOrOre(BlockState state) {
		return CHRONICLEKEEPS_STONE_ORE_CACHE.computeIfAbsent(state.getBlock(), block -> {
			BlockState def = block.defaultBlockState();
			if (!def.is(BlockTags.MINEABLE_WITH_PICKAXE)) return false;
			if (def.is(BlockTags.BASE_STONE_OVERWORLD)
				|| def.is(BlockTags.BASE_STONE_NETHER)
				|| def.is(BlockTags.COAL_ORES)
				|| def.is(BlockTags.IRON_ORES)
				|| def.is(BlockTags.GOLD_ORES)
				|| def.is(BlockTags.DIAMOND_ORES)
				|| def.is(BlockTags.EMERALD_ORES)
				|| def.is(BlockTags.LAPIS_ORES)
				|| def.is(BlockTags.REDSTONE_ORES)
				|| def.is(BlockTags.COPPER_ORES)) {
				return true;
			}
			String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
			return path.contains("ore") || path.contains("stone") || path.contains("deepslate")
				|| path.contains("granite") || path.contains("diorite") || path.contains("andesite")
				|| path.contains("tuff") || path.contains("basalt") || path.contains("calcite")
				|| path.contains("netherrack") || path.contains("ancient_debris");
		});
	}

	// Orc (+20% exhaustion), Dragonborn (+25% exhaustion), Beastkin (+20% while sprinting)
	@ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
	private float chroniclekeeps$scaleRaceExhaustion(float exhaustion) {
		if (exhaustion <= 0.0F) return exhaustion;
		Player self = (Player) (Object) this;
		RaceType race = ModAttachments.getRace(self);
		return switch (race) {
			case ORC -> exhaustion * 1.20F;
			case DRAGONBORN -> exhaustion * 1.25F;
			case BEASTKIN -> self.isSprinting() ? exhaustion * 1.20F : exhaustion;
			default -> exhaustion;
		};
	}

	// Dwarf: 25% less shield durability wear
	@ModifyVariable(method = "hurtCurrentlyUsedShield", at = @At("HEAD"), argsOnly = true)
	private float chroniclekeeps$reduceDwarfShieldDamage(float damage) {
		Player self = (Player) (Object) this;
		if (ModAttachments.getRace(self) == RaceType.DWARF) {
			return damage * 0.75F;
		}
		return damage;
	}

	// Food mechanics: Elf (no meat + hurt), Angel (no raw/rotten meat), Undead (50% food effectiveness)
	@Inject(method = "eat", at = @At("HEAD"), cancellable = true)
	private void chroniclekeeps$handleRaceFoodHead(Level level, ItemStack stack, FoodProperties foodProperties, CallbackInfoReturnable<ItemStack> cir) {
		Player self = (Player) (Object) this;
		RaceType race = ModAttachments.getRace(self);

		if (race == RaceType.ELF && RacePassiveHandler.isAnyMeat(stack)) {
			// Cancel hunger/saturation gain, consume 1 item if survival, deal immediate recoil damage + warning
			if (!level.isClientSide()) {
				self.hurt(self.damageSources().magic(), 4.0F);
				self.displayClientMessage(Component.translatable("message.chroniclekeeps.elf_no_meat").withStyle(ChatFormatting.RED), true);
			}
			stack.consume(1, self);
			cir.setReturnValue(stack);
			return;
		}

		if (race == RaceType.ANGEL && RacePassiveHandler.isRawOrRottenMeat(stack)) {
			if (!level.isClientSide()) {
				self.displayClientMessage(Component.translatable("message.chroniclekeeps.angel_no_raw_meat").withStyle(ChatFormatting.RED), true);
			}
			cir.setReturnValue(stack);
		}
	}

	// Undead: normal foods give 50% hunger & saturation
	@ModifyVariable(method = "eat", at = @At("HEAD"), argsOnly = true)
	private FoodProperties chroniclekeeps$halveUndeadFood(FoodProperties original) {
		Player self = (Player) (Object) this;
		if (ModAttachments.getRace(self) == RaceType.UNDEAD && original != null) {
			int halfNutrition = Math.max(1, original.nutrition() / 2);
			float halfSaturation = original.saturation() * 0.5F;
			return new FoodProperties(
				halfNutrition,
				halfSaturation,
				original.canAlwaysEat(),
				original.eatSeconds(),
				original.usingConvertsTo(),
				original.effects()
			);
		}
		return original;
	}

	// Orc: eating cooked meat restores +2 food & +2.0 saturation
	@Inject(method = "eat", at = @At("TAIL"))
	private void chroniclekeeps$orcCookedMeatBonus(Level level, ItemStack stack, FoodProperties foodProperties, CallbackInfoReturnable<ItemStack> cir) {
		Player self = (Player) (Object) this;
		if (ModAttachments.getRace(self) == RaceType.ORC && RacePassiveHandler.isCookedMeat(stack)) {
			int newFood = Math.min(20, this.foodData.getFoodLevel() + 2);
			this.foodData.setFoodLevel(newFood);
			this.foodData.setSaturation(Math.min(newFood, this.foodData.getSaturationLevel() + 2.0F));
		}
	}

	// Melee attack hooks: track crit/heavy state, adjust Beastkin unarmed & Goblin base floor, apply race multipliers
	@Inject(method = "attack", at = @At("HEAD"))
	private void chroniclekeeps$captureAttackContext(Entity target, CallbackInfo ci) {
		Player self = (Player) (Object) this;
		this.chroniclekeeps$currentAttackTarget = target;
		float strength = self.getAttackStrengthScale(0.5F);
		boolean fullCharge = strength > 0.9F;
		boolean crit = fullCharge
			&& self.fallDistance > 0.0F
			&& !self.onGround()
			&& !self.onClimbable()
			&& !self.isInWater()
			&& !self.hasEffect(MobEffects.BLINDNESS)
			&& !self.isPassenger()
			&& target instanceof LivingEntity
			&& !self.isSprinting();
		double baseDmg = self.getAttributeValue(Attributes.ATTACK_DAMAGE);
		this.chroniclekeeps$lastCrit = crit;
		this.chroniclekeeps$lastHeavy = fullCharge && (baseDmg >= 6.0 || self.getMainHandItem().getDamageValue() >= 0 && baseDmg >= 5.5);
	}

	@ModifyVariable(method = "attack", at = @At("STORE"), ordinal = 0)
	private float chroniclekeeps$adjustBaseMeleeDamage(float baseDamage) {
		Player self = (Player) (Object) this;
		RaceType race = ModAttachments.getRace(self);
		if (race == RaceType.BEASTKIN && self.getMainHandItem().isEmpty()) {
			// Unarmed hits match stone sword (5.0 damage)
			return Math.max(baseDamage, 5.0F);
		}
		if (race == RaceType.GOBLIN && baseDamage < 0.5F) {
			// Keep bare-hand attacks functional while preserving -1.0 weapon penalty
			return 0.5F;
		}
		return baseDamage;
	}

	@ModifyArg(
		method = "attack",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"),
		index = 1
	)
	private float chroniclekeeps$applyRaceMeleeMultiplier(float damage) {
		Player self = (Player) (Object) this;
		if (this.chroniclekeeps$currentAttackTarget == null) return damage;
		return RacePassiveHandler.modifyMeleeDamage(self, this.chroniclekeeps$currentAttackTarget, damage);
	}

	// Rooted true-immobilization + Movement physics: Avian glide, Angel slow-fall, Dragonborn heavy swimming
	@Inject(method = "travel", at = @At("HEAD"))
	private void chroniclekeeps$freezeTravelWhileRootedHead(Vec3 travelVector, CallbackInfo ci) {
		Player self = (Player) (Object) this;
		if (self.hasEffect(ModEffects.ROOTED)) {
			self.setSprinting(false);
			Vec3 vel = self.getDeltaMovement();
			self.setDeltaMovement(0.0, Math.min(0.0, vel.y), 0.0);
		}
	}

	@Inject(method = "travel", at = @At("TAIL"))
	private void chroniclekeeps$applyRaceMovementPhysics(Vec3 travelVector, CallbackInfo ci) {
		Player self = (Player) (Object) this;
		if (self.hasEffect(ModEffects.ROOTED)) {
			self.setSprinting(false);
			Vec3 vel = self.getDeltaMovement();
			self.setDeltaMovement(0.0, Math.min(0.0, vel.y), 0.0);
			return;
		}
		if (self.isSpectator() || self.getAbilities().flying) return;

		RaceType race = ModAttachments.getRace(self);
		if (race == RaceType.NONE) return;

		boolean holdingJump = ((LivingEntityAccessor) self).chroniclekeeps$isJumping();
		Vec3 vel = self.getDeltaMovement();

		if (race == RaceType.AVIAN) {
			// Airborne gentle glide while holding Jump
			if (!self.onGround() && !self.isInWater() && !self.isInLava() && !self.onClimbable() && !self.isFallFlying() && holdingJump && vel.y < -0.10) {
				Vec3 look = self.getLookAngle();
				double horizLen = Math.hypot(look.x, look.z);
				double nx = vel.x;
				double nz = vel.z;
				if (horizLen > 1e-4) {
					double targetX = (look.x / horizLen) * 0.34;
					double targetZ = (look.z / horizLen) * 0.34;
					nx = vel.x * 0.85 + targetX * 0.15;
					nz = vel.z * 0.85 + targetZ * 0.15;
				}
				self.setDeltaMovement(nx, Math.max(vel.y, -0.12), nz);
				self.fallDistance = Math.min(self.fallDistance, 2.0F);
			}
		} else if (race == RaceType.ANGEL) {
			// Angelic wings: smooth slow-fall & gentle forward glide while holding Jump (works in heavy armor!)
			if (!self.onGround() && !self.isInWater() && !self.isInLava() && !self.onClimbable() && !self.isFallFlying()) {
				if (holdingJump && vel.y < -0.10) {
					Vec3 look = self.getLookAngle();
					double horizLen = Math.hypot(look.x, look.z);
					double nx = vel.x;
					double nz = vel.z;
					if (horizLen > 1e-4) {
						double targetX = (look.x / horizLen) * 0.28;
						double targetZ = (look.z / horizLen) * 0.28;
						nx = vel.x * 0.88 + targetX * 0.12;
						nz = vel.z * 0.88 + targetZ * 0.12;
					}
					self.setDeltaMovement(nx, Math.max(vel.y, -0.11), nz);
					self.fallDistance = Math.min(self.fallDistance, 1.5F);
				} else if (self.fallDistance > 4.0F && vel.y < -0.45) {
					// Subtle automatic wing-flare cushion on steep falls
					self.setDeltaMovement(vel.x, Math.max(vel.y, -0.45), vel.z);
				}
			}
		} else if (race == RaceType.DRAGONBORN) {
			// Draconic wings: heavy wing-brake & short glide while holding Jump during a fall
			if (!self.onGround() && !self.isInWater() && !self.isInLava() && !self.onClimbable() && !self.isFallFlying() && holdingJump && vel.y < -0.18) {
				Vec3 look = self.getLookAngle();
				double horizLen = Math.hypot(look.x, look.z);
				double nx = vel.x;
				double nz = vel.z;
				if (horizLen > 1e-4) {
					double targetX = (look.x / horizLen) * 0.24;
					double targetZ = (look.z / horizLen) * 0.24;
					nx = vel.x * 0.90 + targetX * 0.10;
					nz = vel.z * 0.90 + targetZ * 0.10;
				}
				self.setDeltaMovement(nx, Math.max(vel.y, -0.22), nz);
				self.fallDistance = Math.min(self.fallDistance, 3.0F);
			}
			// Slow swimming & tends to sink underwater (existing Dragonborn balance preserved)
			if (self.isInWater()) {
				double sinkY = holdingJump ? vel.y * 0.78 : vel.y - 0.022;
				self.setDeltaMovement(vel.x * 0.86, Math.max(sinkY, -0.35), vel.z * 0.86);
			}
		}
	}
}


package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Zero-griefing Wither Skull projectile fired by WytherBossEntity and MiniWytherEntity.
 *
 * Uses Level.ExplosionInteraction.NONE so impacts create full explosion visual/audio feedback
 * and Wither damage WITHOUT ever breaking blocks, torches, chests, carpets, or arena stonework.
 * Also ignores friendly WytherBoss and MiniWyther entities so the boss and its minions never hit each other.
 */
public class WytherSkullEntity extends WitherSkull {
	private float impactDamage = 7.0f;
	private int witherTicks = 120;
	private float explosionRadius = 1.0f;

	public WytherSkullEntity(EntityType<? extends WitherSkull> type, Level level) {
		super(type, level);
	}

	public WytherSkullEntity(
		Level level,
		LivingEntity owner,
		double x,
		double y,
		double z,
		Vec3 direction,
		float impactDamage,
		int witherTicks,
		float explosionRadius
	) {
		super(ModEntities.WYTHER_SKULL, level);
		this.setOwner(owner);
		this.moveTo(x, y, z, owner.getYRot(), owner.getXRot());
		this.reapplyPosition();
		Vec3 norm = direction.lengthSqr() > 1.0E-6 ? direction.normalize() : new Vec3(0.0, -0.1, 0.0);
		this.setDeltaMovement(norm.scale(this.accelerationPower));
		this.impactDamage = impactDamage;
		this.witherTicks = witherTicks;
		this.explosionRadius = explosionRadius;
	}

	@Override
	protected boolean canHitEntity(Entity target) {
		if (target instanceof WytherBossEntity || target instanceof MiniWytherEntity) {
			return false;
		}
		return super.canHitEntity(target);
	}

	@Override
	protected void onHitEntity(EntityHitResult hitResult) {
		if (this.level().isClientSide) {
			return;
		}
		Entity target = hitResult.getEntity();
		if (target instanceof WytherBossEntity || target instanceof MiniWytherEntity) {
			return;
		}

		Entity owner = this.getOwner();
		DamageSource source = owner instanceof LivingEntity livingOwner
			? this.damageSources().witherSkull(this, livingOwner)
			: this.damageSources().magic();

		boolean hurt = target.hurt(source, this.impactDamage);
		if (hurt && target instanceof LivingEntity livingTarget) {
			if (this.level() instanceof ServerLevel serverLevel) {
				EnchantmentHelper.doPostAttackEffects(serverLevel, target, source);
			}
			int amplifier = this.level().getDifficulty() == Difficulty.HARD ? 1 : 0;
			if (this.witherTicks > 0) {
				livingTarget.addEffect(new MobEffectInstance(MobEffects.WITHER, this.witherTicks, amplifier), this.getEffectSource());
			}
		}
	}

	@Override
	protected void onHit(HitResult hitResult) {
		// Dispatch entity/block hit callbacks without calling WitherSkull.onHit (which forces ExplosionInteraction.MOB)
		HitResult.Type type = hitResult.getType();
		if (type == HitResult.Type.ENTITY) {
			this.onHitEntity((EntityHitResult) hitResult);
		} else if (type == HitResult.Type.BLOCK) {
			this.onHitBlock((BlockHitResult) hitResult);
		}

		if (!this.level().isClientSide) {
			// ExplosionInteraction.NONE guarantees ZERO blocks are ever damaged or broken!
			this.level().explode(
				this,
				this.getX(),
				this.getY(),
				this.getZ(),
				this.explosionRadius,
				false,
				Level.ExplosionInteraction.NONE
			);
			this.discard();
		}
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putFloat("ImpactDamage", this.impactDamage);
		tag.putInt("WitherTicks", this.witherTicks);
		tag.putFloat("ExplosionRadius", this.explosionRadius);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (tag.contains("ImpactDamage")) {
			this.impactDamage = tag.getFloat("ImpactDamage");
		}
		if (tag.contains("WitherTicks")) {
			this.witherTicks = tag.getInt("WitherTicks");
		}
		if (tag.contains("ExplosionRadius")) {
			this.explosionRadius = tag.getFloat("ExplosionRadius");
		}
	}
}


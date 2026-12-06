package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * High-velocity molten gold projectile ({@code chroniclekeeps:molten_gold_projectile}) fired in a 3-way fan
 * from the tail stinger of {@link GildedScorpionEntity}.
 *
 * <ul>
 *   <li>Leaves a bright flame + molten gold-orange ({@code #FFB300}) particle trail.</li>
 *   <li>On living hit: deals magic damage, inflicts {@link MobEffects#POISON} II for {@code 80 ticks} (4.0s),
 *       and sets the victim ablaze for {@code 4.0s}.</li>
 *   <li>Discards cleanly on block/wall collision with ZERO block destruction.</li>
 * </ul>
 */
public class MoltenGoldProjectileEntity extends ThrowableProjectile {
	public static final float DEFAULT_DAMAGE = 11.0f;

	private static final DustParticleOptions MOLTEN_GOLD_DUST =
		new DustParticleOptions(new Vector3f(1.00f, 0.70f, 0.00f), 1.25f); // #FFB300
	private static final DustParticleOptions MOLTEN_CORE_DUST =
		new DustParticleOptions(new Vector3f(1.00f, 0.94f, 0.55f), 0.95f); // #FFF08C

	private float impactDamage = DEFAULT_DAMAGE;
	private boolean detonated = false;

	public MoltenGoldProjectileEntity(EntityType<? extends MoltenGoldProjectileEntity> type, Level level) {
		super(type, level);
	}

	public MoltenGoldProjectileEntity(Level level, LivingEntity shooter, float damage) {
		super(ModEntities.MOLTEN_GOLD_PROJECTILE, shooter, level);
		this.impactDamage = damage;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
	}

	@Override
	protected double getDefaultGravity() {
		return 0.015;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide) {
			this.level().addParticle(
				ParticleTypes.FLAME,
				this.getX(), this.getY() + 0.15, this.getZ(),
				(this.random.nextDouble() - 0.5) * 0.03,
				(this.random.nextDouble() - 0.5) * 0.03,
				(this.random.nextDouble() - 0.5) * 0.03
			);
			this.level().addParticle(
				MOLTEN_GOLD_DUST,
				this.getX() + (this.random.nextDouble() - 0.5) * 0.14,
				this.getY() + 0.18 + (this.random.nextDouble() - 0.5) * 0.14,
				this.getZ() + (this.random.nextDouble() - 0.5) * 0.14,
				0.0, 0.01, 0.0
			);
		} else if (this.tickCount > 90) {
			this.discard();
		}
	}

	@Override
	protected void onHitEntity(EntityHitResult result) {
		super.onHitEntity(result);
		if (this.level().isClientSide || this.detonated) {
			return;
		}
		Entity hit = result.getEntity();
		Entity owner = this.getOwner();
		if (hit == owner || hit instanceof GildedScorpionEntity) {
			return;
		}

		this.detonated = true;
		if (this.level() instanceof ServerLevel sl) {
			LivingEntity livingOwner = owner instanceof LivingEntity lo ? lo : null;
			if (hit instanceof LivingEntity victim && victim.isAlive() && !victim.isSpectator()) {
				victim.hurt(this.damageSources().indirectMagic(this, livingOwner), this.impactDamage);
				victim.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 1)); // Poison II (4.0s)
				victim.igniteForSeconds(4.0f);
			}
			burstMoltenSparks(sl, result.getLocation());
		}
		this.discard();
	}

	@Override
	protected void onHit(HitResult result) {
		super.onHit(result);
		if (!this.level().isClientSide && !this.detonated && result.getType() == HitResult.Type.BLOCK) {
			this.detonated = true;
			if (this.level() instanceof ServerLevel sl) {
				burstMoltenSparks(sl, result.getLocation());
			}
			this.discard();
		}
	}

	private void burstMoltenSparks(ServerLevel sl, Vec3 pos) {
		sl.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 0.1, pos.z, 12, 0.35, 0.35, 0.35, 0.08);
		sl.sendParticles(MOLTEN_GOLD_DUST, pos.x, pos.y + 0.15, pos.z, 14, 0.4, 0.4, 0.4, 0.05);
		sl.sendParticles(MOLTEN_CORE_DUST, pos.x, pos.y + 0.15, pos.z, 8, 0.25, 0.25, 0.25, 0.04);
		sl.playSound(null, this.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE, 0.85f, 1.35f);
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putFloat("ImpactDamage", this.impactDamage);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (tag.contains("ImpactDamage")) {
			this.impactDamage = tag.getFloat("ImpactDamage");
		}
	}
}


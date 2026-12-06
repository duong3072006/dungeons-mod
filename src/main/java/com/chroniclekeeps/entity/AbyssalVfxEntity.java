package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Lightweight, hitbox-free 3D emissive VFX entity ({@code chroniclekeeps:abyssal_vfx})
 * powering Abyssal Anchor Colossus's Cataclysm-grade ocean combat visuals:
 * <ul>
 *   <li>{@link #VARIANT_AQUA_CLEAVE_ARC} (0) — 3D curved aqua-white ocean cleave wave ({@code #E0FFFD -> #2EE6E0 -> #0E5E6E}).</li>
 *   <li>{@link #VARIANT_ABYSSAL_GEYSER_PILLAR} (1) — 4.5-block tall rotating spiral ancient rune geyser column.</li>
 *   <li>{@link #VARIANT_MAELSTROM_DOMAIN_RING} (2) — 9.0-block dual counter-rotating ocean rune floor seal at {@code Y + 0.08}.</li>
 *   <li>{@link #VARIANT_SHOCKWAVE_RING} (3) — Rapidly expanding aqua shockwave crest with 3D flared energy rim.</li>
 * </ul>
 * Strictly non-colliding ({@code noPhysics}), non-saved ({@code shouldBeSaved() == false}), and auto-discards cleanly.
 */
public class AbyssalVfxEntity extends Entity {
	public static final int VARIANT_AQUA_CLEAVE_ARC       = 0;
	public static final int VARIANT_ABYSSAL_GEYSER_PILLAR = 1;
	public static final int VARIANT_MAELSTROM_DOMAIN_RING = 2;
	public static final int VARIANT_SHOCKWAVE_RING        = 3;

	private static final DustParticleOptions CYAN_MIST_DUST =
		new DustParticleOptions(new Vector3f(0.18f, 0.90f, 0.88f), 1.2f);
	private static final DustParticleOptions CORE_AQUA_DUST =
		new DustParticleOptions(new Vector3f(0.85f, 1.00f, 0.99f), 1.0f);

	private static final EntityDataAccessor<Integer> DATA_VARIANT =
		SynchedEntityData.defineId(AbyssalVfxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_YAW =
		SynchedEntityData.defineId(AbyssalVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_PITCH =
		SynchedEntityData.defineId(AbyssalVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_ROLL =
		SynchedEntityData.defineId(AbyssalVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_RADIUS =
		SynchedEntityData.defineId(AbyssalVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_MAX_AGE =
		SynchedEntityData.defineId(AbyssalVfxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_DELAY =
		SynchedEntityData.defineId(AbyssalVfxEntity.class, EntityDataSerializers.INT);

	private boolean burstPlayed = false;

	public AbyssalVfxEntity(EntityType<? extends AbyssalVfxEntity> entityType, Level level) {
		super(entityType, level);
		this.noPhysics = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	public static AbyssalVfxEntity create(
		Level level,
		Vec3 pos,
		int variant,
		float yawDeg,
		float pitchDeg,
		float rollDeg,
		float radius,
		int maxAgeTicks,
		int delayTicks
	) {
		AbyssalVfxEntity vfx = new AbyssalVfxEntity(ModEntities.ABYSSAL_VFX, level);
		vfx.setPos(pos.x, pos.y, pos.z);
		vfx.entityData.set(DATA_VARIANT, variant);
		vfx.entityData.set(DATA_YAW, yawDeg);
		vfx.entityData.set(DATA_PITCH, pitchDeg);
		vfx.entityData.set(DATA_ROLL, rollDeg);
		vfx.entityData.set(DATA_RADIUS, radius);
		vfx.entityData.set(DATA_MAX_AGE, Math.max(4, maxAgeTicks));
		vfx.entityData.set(DATA_DELAY, Math.max(0, delayTicks));
		return vfx;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_VARIANT, VARIANT_AQUA_CLEAVE_ARC);
		builder.define(DATA_YAW, 0.0f);
		builder.define(DATA_PITCH, 0.0f);
		builder.define(DATA_ROLL, 0.0f);
		builder.define(DATA_RADIUS, 4.5f);
		builder.define(DATA_MAX_AGE, 10);
		builder.define(DATA_DELAY, 0);
	}

	public int getVariant() {
		return this.entityData.get(DATA_VARIANT);
	}

	public float getVfxYaw() {
		return this.entityData.get(DATA_YAW);
	}

	public float getVfxPitch() {
		return this.entityData.get(DATA_PITCH);
	}

	public float getVfxRoll() {
		return this.entityData.get(DATA_ROLL);
	}

	public float getRadius() {
		return this.entityData.get(DATA_RADIUS);
	}

	public int getMaxAge() {
		return this.entityData.get(DATA_MAX_AGE);
	}

	public int getDelay() {
		return this.entityData.get(DATA_DELAY);
	}

	@Override
	public void tick() {
		super.tick();
		int delay = this.getDelay();
		int maxAge = this.getMaxAge();
		int activeAge = this.tickCount - delay;

		if (this.level().isClientSide && activeAge >= 0 && activeAge < maxAge) {
			int variant = this.getVariant();
			if (variant == VARIANT_ABYSSAL_GEYSER_PILLAR && !this.burstPlayed && activeAge >= 1) {
				this.burstPlayed = true;
				for (int i = 0; i < 8; i++) {
					double a = (Math.PI * 2.0 * i) / 8.0;
					double r = 0.55 + this.random.nextDouble() * 0.45;
					this.level().addParticle(
						ParticleTypes.SPLASH,
						this.getX() + Math.cos(a) * r,
						this.getY() + 0.35 + this.random.nextDouble() * 1.4,
						this.getZ() + Math.sin(a) * r,
						Math.cos(a) * 0.14,
						0.36 + this.random.nextDouble() * 0.22,
						Math.sin(a) * 0.14
					);
				}
				for (int i = 0; i < 4; i++) {
					this.level().addParticle(
						CORE_AQUA_DUST,
						this.getX() + (this.random.nextDouble() - 0.5) * 0.7,
						this.getY() + 0.8 + this.random.nextDouble() * 2.8,
						this.getZ() + (this.random.nextDouble() - 0.5) * 0.7,
						0.0,
						0.18,
						0.0
					);
				}
			} else if (variant == VARIANT_MAELSTROM_DOMAIN_RING && activeAge % 2 == 0) {
				float r = this.getRadius();
				for (int i = 0; i < 3; i++) {
					double ang = this.random.nextDouble() * Math.PI * 2.0;
					double dist = r * (0.35 + this.random.nextDouble() * 0.62);
					double px = this.getX() + Math.cos(ang) * dist;
					double pz = this.getZ() + Math.sin(ang) * dist;
					// Swirl inward toward Boss center!
					double vx = -Math.cos(ang) * 0.18 - Math.sin(ang) * 0.14;
					double vz = -Math.sin(ang) * 0.18 + Math.cos(ang) * 0.14;
					this.level().addParticle(
						i == 0 ? ParticleTypes.BUBBLE_POP : CYAN_MIST_DUST,
						px,
						this.getY() + 0.22 + this.random.nextDouble() * 0.55,
						pz,
						vx,
						0.04,
						vz
					);
				}
			}
		}

		if (!this.level().isClientSide && this.tickCount >= maxAge + delay + 1) {
			this.discard();
		}
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean canBeCollidedWith() {
		return false;
	}

	@Override
	public boolean isAttackable() {
		return false;
	}

	@Override
	public boolean ignoreExplosion(Explosion explosion) {
		return true;
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 144.0 * 144.0;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}
}


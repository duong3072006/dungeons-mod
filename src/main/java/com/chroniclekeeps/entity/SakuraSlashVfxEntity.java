package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Lightweight, hitbox-free 3D slash &amp; spirit-blade VFX entity ({@code chroniclekeeps:sakura_slash_vfx})
 * powering Cherry Shogun's swordsmanship visuals:
 * <ul>
 *   <li>{@link #VARIANT_SWEEP_ARC} (0) — 155° 3D curved crescent sweep ribbon with 3-band sakura energy gradient.</li>
 *   <li>{@link #VARIANT_CROSS_SLASH} (1) — Intersecting spatial diamond cross-cut (Judgement Cut / impact burst).</li>
 *   <li>{@link #VARIANT_PHANTOM_BLADE} (2) — Translucent luminous Spirit Odachi plunging from +6.0b into the floor.</li>
 *   <li>{@link #VARIANT_LIGHT_PILLAR} (3) — Tall vertical spirit-sword pillar flaring upward on Domain activation.</li>
 * </ul>
 * Strictly non-colliding, non-saved ({@code shouldBeSaved() == false}), and auto-discards immediately on expiry.
 */
public class SakuraSlashVfxEntity extends Entity {
	public static final int VARIANT_SWEEP_ARC     = 0;
	public static final int VARIANT_CROSS_SLASH   = 1;
	public static final int VARIANT_PHANTOM_BLADE = 2;
	public static final int VARIANT_LIGHT_PILLAR  = 3;

	private static final EntityDataAccessor<Integer> DATA_VARIANT =
		SynchedEntityData.defineId(SakuraSlashVfxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_YAW =
		SynchedEntityData.defineId(SakuraSlashVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_PITCH =
		SynchedEntityData.defineId(SakuraSlashVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_ROLL =
		SynchedEntityData.defineId(SakuraSlashVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_RADIUS =
		SynchedEntityData.defineId(SakuraSlashVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_MAX_AGE =
		SynchedEntityData.defineId(SakuraSlashVfxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_DELAY =
		SynchedEntityData.defineId(SakuraSlashVfxEntity.class, EntityDataSerializers.INT);

	private boolean impactBurstPlayed = false;

	public SakuraSlashVfxEntity(EntityType<? extends SakuraSlashVfxEntity> entityType, Level level) {
		super(entityType, level);
		this.noPhysics = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	public static SakuraSlashVfxEntity create(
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
		SakuraSlashVfxEntity vfx = new SakuraSlashVfxEntity(ModEntities.SAKURA_SLASH_VFX, level);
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
		builder.define(DATA_VARIANT, VARIANT_SWEEP_ARC);
		builder.define(DATA_YAW, 0.0f);
		builder.define(DATA_PITCH, 0.0f);
		builder.define(DATA_ROLL, 0.0f);
		builder.define(DATA_RADIUS, 4.4f);
		builder.define(DATA_MAX_AGE, 8);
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

		if (this.level().isClientSide && this.getVariant() == VARIANT_PHANTOM_BLADE && !this.impactBurstPlayed) {
			int impactTick = Math.max(2, (int) (maxAge * 0.36f));
			if (activeAge >= impactTick) {
				this.impactBurstPlayed = true;
				for (int i = 0; i < 6; i++) {
					double a = (Math.PI * 2.0 * i) / 6.0;
					this.level().addParticle(
						ParticleTypes.CHERRY_LEAVES,
						this.getX() + Math.cos(a) * 0.45,
						this.getY() + 0.25,
						this.getZ() + Math.sin(a) * 0.45,
						Math.cos(a) * 0.14,
						0.12 + this.random.nextDouble() * 0.08,
						Math.sin(a) * 0.14
					);
				}
				for (int i = 0; i < 4; i++) {
					this.level().addParticle(
						ParticleTypes.END_ROD,
						this.getX() + (this.random.nextDouble() - 0.5) * 0.5,
						this.getY() + 0.35 + this.random.nextDouble() * 0.8,
						this.getZ() + (this.random.nextDouble() - 0.5) * 0.5,
						(this.random.nextDouble() - 0.5) * 0.08,
						0.09,
						(this.random.nextDouble() - 0.5) * 0.08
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
	public boolean ignoreExplosion(net.minecraft.world.level.Explosion explosion) {
		return true;
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 128.0 * 128.0;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}
}


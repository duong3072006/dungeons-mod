package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Lightweight, hitbox-free floor magic circle &amp; shockwave VFX entity ({@code chroniclekeeps:sakura_domain_vfx}):
 * <ul>
 *   <li>{@link #VARIANT_DOMAIN_CIRCLE} (0) — Dual-layer counter-rotating ancient cherry blossom temple seal (9.5b outer + 5.2b inner).</li>
 *   <li>{@link #VARIANT_SHOCKWAVE_RING} (1) — Rapidly expanding luminous floor ring + 3D flared energy rim.</li>
 *   <li>{@link #VARIANT_STRIKE_WARNING} (2) — Fast-spinning 1.8b crimson-pink ground telegraph rune ring for falling Phantom Blades.</li>
 * </ul>
 * Strictly non-colliding, non-saved ({@code shouldBeSaved() == false}), and auto-discards immediately on expiry.
 */
public class SakuraDomainVfxEntity extends Entity {
	public static final int VARIANT_DOMAIN_CIRCLE  = 0;
	public static final int VARIANT_SHOCKWAVE_RING = 1;
	public static final int VARIANT_STRIKE_WARNING = 2;
	public static final int VARIANT_VERTICAL_RING  = 3;

	public static final int STYLE_SAKURA   = 0;
	public static final int STYLE_GOLD     = 1;
	public static final int STYLE_CRIMSON  = 2;

	private static final EntityDataAccessor<Integer> DATA_VARIANT =
		SynchedEntityData.defineId(SakuraDomainVfxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_MAX_RADIUS =
		SynchedEntityData.defineId(SakuraDomainVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_MAX_AGE =
		SynchedEntityData.defineId(SakuraDomainVfxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_STYLE =
		SynchedEntityData.defineId(SakuraDomainVfxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_YAW =
		SynchedEntityData.defineId(SakuraDomainVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_PITCH =
		SynchedEntityData.defineId(SakuraDomainVfxEntity.class, EntityDataSerializers.FLOAT);

	public SakuraDomainVfxEntity(EntityType<? extends SakuraDomainVfxEntity> entityType, Level level) {
		super(entityType, level);
		this.noPhysics = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	public static SakuraDomainVfxEntity create(
		Level level,
		Vec3 pos,
		int variant,
		float maxRadius,
		int maxAgeTicks,
		int style
	) {
		SakuraDomainVfxEntity vfx = new SakuraDomainVfxEntity(ModEntities.SAKURA_DOMAIN_VFX, level);
		vfx.setPos(pos.x, pos.y, pos.z);
		vfx.entityData.set(DATA_VARIANT, variant);
		vfx.entityData.set(DATA_MAX_RADIUS, maxRadius);
		vfx.entityData.set(DATA_MAX_AGE, Math.max(6, maxAgeTicks));
		vfx.entityData.set(DATA_STYLE, style);
		return vfx;
	}

	public static SakuraDomainVfxEntity createVerticalRing(
		Level level,
		Vec3 pos,
		float yawDeg,
		float pitchDeg,
		float maxRadius,
		int maxAgeTicks,
		int style
	) {
		SakuraDomainVfxEntity vfx = create(level, pos, VARIANT_VERTICAL_RING, maxRadius, maxAgeTicks, style);
		vfx.entityData.set(DATA_YAW, yawDeg);
		vfx.entityData.set(DATA_PITCH, pitchDeg);
		return vfx;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_VARIANT, VARIANT_DOMAIN_CIRCLE);
		builder.define(DATA_MAX_RADIUS, 9.5f);
		builder.define(DATA_MAX_AGE, 48);
		builder.define(DATA_STYLE, STYLE_SAKURA);
		builder.define(DATA_YAW, 0.0f);
		builder.define(DATA_PITCH, 0.0f);
	}

	public float getVfxYaw() {
		return this.entityData.get(DATA_YAW);
	}

	public float getVfxPitch() {
		return this.entityData.get(DATA_PITCH);
	}

	public int getVariant() {
		return this.entityData.get(DATA_VARIANT);
	}

	public float getMaxRadius() {
		return this.entityData.get(DATA_MAX_RADIUS);
	}

	public int getMaxAge() {
		return this.entityData.get(DATA_MAX_AGE);
	}

	public int getStyle() {
		return this.entityData.get(DATA_STYLE);
	}

	@Override
	public void tick() {
		super.tick();
		if (!this.level().isClientSide && this.tickCount >= this.getMaxAge() + 1) {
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


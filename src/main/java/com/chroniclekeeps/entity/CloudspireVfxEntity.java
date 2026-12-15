package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Pure physical 3D crystal-wind VFX entity ({@code chroniclekeeps:cloudspire_vfx}) for {@link CloudspireWyvernEntity}:
 * <ul>
 *   <li>{@link #MODE_WIND_SLASH}: Razor-beveled 3D curved cyan-white wing-cleave arc (Skill 1).</li>
 *   <li>{@link #MODE_SHOCKWAVE_BURST}: Expanding 3D faceted crystal-gale burst wedges &amp; vertical wind crests (Skill 4).</li>
 * </ul>
 * Strictly 3D volumetric effects — ZERO flat floor magic circles, ZERO rune rings, ZERO client imports.
 */
public class CloudspireVfxEntity extends Entity {
	public static final int MODE_WIND_SLASH      = 0;
	public static final int MODE_SHOCKWAVE_BURST = 1;

	private static final EntityDataAccessor<Integer> DATA_MODE =
		SynchedEntityData.defineId(CloudspireVfxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_VFX_YAW =
		SynchedEntityData.defineId(CloudspireVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_VFX_PITCH =
		SynchedEntityData.defineId(CloudspireVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_VFX_ROLL =
		SynchedEntityData.defineId(CloudspireVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_RADIUS =
		SynchedEntityData.defineId(CloudspireVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_MAX_AGE =
		SynchedEntityData.defineId(CloudspireVfxEntity.class, EntityDataSerializers.INT);

	public CloudspireVfxEntity(EntityType<? extends CloudspireVfxEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.noCulling = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	public static CloudspireVfxEntity createWindSlash(
		Level level, Vec3 pos, float yawDeg, float pitchDeg, float rollDeg, float radius, int maxAgeTicks
	) {
		CloudspireVfxEntity e = new CloudspireVfxEntity(ModEntities.CLOUDSPIRE_VFX, level);
		e.setPos(pos.x, pos.y, pos.z);
		e.entityData.set(DATA_MODE, MODE_WIND_SLASH);
		e.entityData.set(DATA_VFX_YAW, yawDeg);
		e.entityData.set(DATA_VFX_PITCH, pitchDeg);
		e.entityData.set(DATA_VFX_ROLL, rollDeg);
		e.entityData.set(DATA_RADIUS, radius);
		e.entityData.set(DATA_MAX_AGE, Math.max(4, maxAgeTicks));
		return e;
	}

	public static CloudspireVfxEntity createShockwaveBurst(
		Level level, Vec3 pos, float maxRadius, int maxAgeTicks
	) {
		CloudspireVfxEntity e = new CloudspireVfxEntity(ModEntities.CLOUDSPIRE_VFX, level);
		e.setPos(pos.x, pos.y, pos.z);
		e.entityData.set(DATA_MODE, MODE_SHOCKWAVE_BURST);
		e.entityData.set(DATA_VFX_YAW, 0.0f);
		e.entityData.set(DATA_VFX_PITCH, 0.0f);
		e.entityData.set(DATA_VFX_ROLL, 0.0f);
		e.entityData.set(DATA_RADIUS, maxRadius);
		e.entityData.set(DATA_MAX_AGE, Math.max(6, maxAgeTicks));
		return e;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_MODE, MODE_WIND_SLASH);
		builder.define(DATA_VFX_YAW, 0.0f);
		builder.define(DATA_VFX_PITCH, 0.0f);
		builder.define(DATA_VFX_ROLL, 0.0f);
		builder.define(DATA_RADIUS, 5.5f);
		builder.define(DATA_MAX_AGE, 10);
	}

	public int getMode() { return this.entityData.get(DATA_MODE); }
	public float getVfxYaw() { return this.entityData.get(DATA_VFX_YAW); }
	public float getVfxPitch() { return this.entityData.get(DATA_VFX_PITCH); }
	public float getVfxRoll() { return this.entityData.get(DATA_VFX_ROLL); }
	public float getRadius() { return this.entityData.get(DATA_RADIUS); }
	public int getMaxAge() { return this.entityData.get(DATA_MAX_AGE); }

	@Override
	public AABB getBoundingBoxForCulling() {
		return this.getBoundingBox().inflate(10.0);
	}

	@Override
	public void tick() {
		super.tick();
		if (!this.level().isClientSide && this.tickCount >= this.getMaxAge() + 1) {
			this.discard();
		}
	}

	@Override
	public boolean isPickable() { return false; }

	@Override
	public boolean isPushable() { return false; }

	@Override
	public boolean shouldBeSaved() { return false; }

	@Override
	public boolean shouldRenderAtSqrDistance(double distanceSq) { return distanceSq < 128.0 * 128.0; }

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {}
}

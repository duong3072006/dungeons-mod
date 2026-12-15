package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Pure physical 3D crystal slash arc VFX entity ({@code chroniclekeeps:amethyst_vfx})
 * spawned by {@link AmethystArchonEntity}'s Resonance Spear sweep.
 * Strictly 3D slash ribbons only — ZERO floor magic circles or rune rings, ZERO client imports.
 */
public class AmethystVfxEntity extends Entity {
	private static final EntityDataAccessor<Float> DATA_VFX_YAW =
		SynchedEntityData.defineId(AmethystVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_VFX_PITCH =
		SynchedEntityData.defineId(AmethystVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_VFX_ROLL =
		SynchedEntityData.defineId(AmethystVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_RADIUS =
		SynchedEntityData.defineId(AmethystVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_MAX_AGE =
		SynchedEntityData.defineId(AmethystVfxEntity.class, EntityDataSerializers.INT);

	public AmethystVfxEntity(EntityType<? extends AmethystVfxEntity> entityType, Level level) {
		super(entityType, level);
		this.noPhysics = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	public static AmethystVfxEntity createSlashArc(
		Level level,
		Vec3 pos,
		float yawDeg,
		float pitchDeg,
		float rollDeg,
		float radius,
		int maxAgeTicks
	) {
		AmethystVfxEntity e = new AmethystVfxEntity(ModEntities.AMETHYST_VFX, level);
		e.setPos(pos.x, pos.y, pos.z);
		e.entityData.set(DATA_VFX_YAW, yawDeg);
		e.entityData.set(DATA_VFX_PITCH, pitchDeg);
		e.entityData.set(DATA_VFX_ROLL, rollDeg);
		e.entityData.set(DATA_RADIUS, radius);
		e.entityData.set(DATA_MAX_AGE, Math.max(4, maxAgeTicks));
		return e;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_VFX_YAW, 0.0f);
		builder.define(DATA_VFX_PITCH, 0.0f);
		builder.define(DATA_VFX_ROLL, 0.0f);
		builder.define(DATA_RADIUS, 4.4f);
		builder.define(DATA_MAX_AGE, 8);
	}

	public float getVfxYaw() {
		return this.entityData.get(DATA_VFX_YAW);
	}

	public float getVfxPitch() {
		return this.entityData.get(DATA_VFX_PITCH);
	}

	public float getVfxRoll() {
		return this.entityData.get(DATA_VFX_ROLL);
	}

	public float getRadius() {
		return this.entityData.get(DATA_RADIUS);
	}

	public int getMaxAge() {
		return this.entityData.get(DATA_MAX_AGE);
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
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distanceSq) {
		return distanceSq < 128.0 * 128.0;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}
}


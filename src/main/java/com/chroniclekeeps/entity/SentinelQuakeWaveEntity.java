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
 * Lightweight full-bright Mayan emerald floor shockwave rune entity ({@code chroniclekeeps:sentinel_quake_wave})
 * spawned strictly by {@link com.chroniclekeeps.item.SentinelGauntletsItem} ground slams.
 * Auto-discards cleanly, {@code shouldBeSaved() == false}, ZERO {@code net.minecraft.client.*} imports.
 */
public class SentinelQuakeWaveEntity extends Entity {
	private static final EntityDataAccessor<Float> DATA_RADIUS =
		SynchedEntityData.defineId(SentinelQuakeWaveEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_MAX_AGE =
		SynchedEntityData.defineId(SentinelQuakeWaveEntity.class, EntityDataSerializers.INT);

	public SentinelQuakeWaveEntity(EntityType<? extends SentinelQuakeWaveEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	public static void spawn(Level level, Vec3 pos, float maxRadius, int durationTicks) {
		SentinelQuakeWaveEntity wave = new SentinelQuakeWaveEntity(ModEntities.SENTINEL_QUAKE_WAVE, level);
		wave.setPos(pos.x, pos.y, pos.z);
		wave.entityData.set(DATA_RADIUS, maxRadius);
		wave.entityData.set(DATA_MAX_AGE, Math.max(6, durationTicks));
		level.addFreshEntity(wave);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_RADIUS, 3.5f);
		builder.define(DATA_MAX_AGE, 14);
	}

	public float getMaxRadius() { return this.entityData.get(DATA_RADIUS); }
	public int getMaxAge()      { return this.entityData.get(DATA_MAX_AGE); }

	@Override
	public void tick() {
		super.tick();
		if (!this.level().isClientSide && this.tickCount >= this.getMaxAge() + 1) {
			this.discard();
		}
	}

	@Override public boolean isPickable() { return false; }
	@Override public boolean isPushable() { return false; }
	@Override public boolean canBeCollidedWith() { return false; }
	@Override public boolean isAttackable() { return false; }
	@Override public boolean ignoreExplosion(Explosion explosion) { return true; }
	@Override public boolean shouldBeSaved() { return false; }
	@Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 96.0 * 96.0; }
	@Override protected void readAdditionalSaveData(CompoundTag tag) {}
	@Override protected void addAdditionalSaveData(CompoundTag tag) {}
}


package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.UUID;

/**
 * 3D GeckoLib Void-Mantis Space-Rift Crescent Slash ({@code chroniclekeeps:warped_void_mantis_rift_slash})
 * spawned at 4 diagonal aerial slash planes during {@link com.chroniclekeeps.item.VoidOmnislashManager}'s
 * <b>Tàn Ảnh Loạn Trảm (Void-Blink Omnislash)</b> combo, then detonating simultaneously in {@code shatter}.
 *
 * <ul>
 *   <li>Synchronizes exact 3D slash orientation ({@code slashYaw}, {@code slashPitch}, {@code slashRoll})
 *       and {@code isShattering} state via {@link SynchedEntityData}.</li>
 *   <li>Plays {@code appear} ({@code 0.12s}) -&gt; looping {@code hover} ({@code 0.60s}), then snaps cleanly
 *       into {@code shatter} ({@code 0.22s}) on detonation before discarding.</li>
 *   <li>Strictly ZERO {@code net.minecraft.client.*} imports, ZERO block modification, ZERO floor circles.</li>
 * </ul>
 */
public class WarpedVoidMantisRiftSlashEntity extends Entity implements GeoEntity {
	public static final int SHATTER_DURATION_TICKS   = 5;  // 0.25s (>= 0.22s shatter clip)
	public static final int DEFAULT_AUTO_SHATTER_AGE = 26; // Safety cap so orphan slashes never linger

	private static final EntityDataAccessor<Float> DATA_SLASH_YAW =
		SynchedEntityData.defineId(WarpedVoidMantisRiftSlashEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_SLASH_PITCH =
		SynchedEntityData.defineId(WarpedVoidMantisRiftSlashEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_SLASH_ROLL =
		SynchedEntityData.defineId(WarpedVoidMantisRiftSlashEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> DATA_SHATTERING =
		SynchedEntityData.defineId(WarpedVoidMantisRiftSlashEntity.class, EntityDataSerializers.BOOLEAN);

	private static final RawAnimation ANIM_APPEAR_HOVER = RawAnimation.begin()
		.thenPlay("animation.warped_void_mantis_rift_slash.appear")
		.thenLoop("animation.warped_void_mantis_rift_slash.hover");
	private static final RawAnimation ANIM_SHATTER = RawAnimation.begin()
		.thenPlayAndHold("animation.warped_void_mantis_rift_slash.shatter");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	private int ageTicks = 0;
	private int autoShatterTick = DEFAULT_AUTO_SHATTER_AGE;
	private int shatterTicks = 0;

	public WarpedVoidMantisRiftSlashEntity(EntityType<? extends WarpedVoidMantisRiftSlashEntity> entityType, Level level) {
		super(entityType, level);
		this.noPhysics = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	public static WarpedVoidMantisRiftSlashEntity spawn(
		ServerLevel sl,
		Vec3 centerPos,
		@Nullable UUID ownerUuid,
		float slashYaw,
		float slashPitch,
		float slashRoll,
		int autoShatterTick
	) {
		WarpedVoidMantisRiftSlashEntity slash = new WarpedVoidMantisRiftSlashEntity(
			ModEntities.WARPED_VOID_MANTIS_RIFT_SLASH, sl
		);
		slash.ownerUuid = ownerUuid;
		slash.autoShatterTick = Math.max(4, autoShatterTick);
		slash.setPos(centerPos.x, centerPos.y, centerPos.z);
		slash.setSlashOrientation(slashYaw, slashPitch, slashRoll);
		slash.setYRot(slashYaw);
		slash.yRotO = slashYaw;
		slash.setXRot(slashPitch);
		slash.xRotO = slashPitch;
		sl.addFreshEntity(slash);
		return slash;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_SLASH_YAW, 0.0f);
		builder.define(DATA_SLASH_PITCH, 0.0f);
		builder.define(DATA_SLASH_ROLL, 0.0f);
		builder.define(DATA_SHATTERING, false);
	}

	public void setSlashOrientation(float yaw, float pitch, float roll) {
		this.entityData.set(DATA_SLASH_YAW, yaw);
		this.entityData.set(DATA_SLASH_PITCH, pitch);
		this.entityData.set(DATA_SLASH_ROLL, roll);
	}

	public float getSlashYaw() {
		return this.entityData.get(DATA_SLASH_YAW);
	}

	public float getSlashPitch() {
		return this.entityData.get(DATA_SLASH_PITCH);
	}

	public float getSlashRoll() {
		return this.entityData.get(DATA_SLASH_ROLL);
	}

	public boolean isShattering() {
		return this.entityData.get(DATA_SHATTERING);
	}

	public void triggerShatter() {
		if (!this.isShattering()) {
			this.entityData.set(DATA_SHATTERING, true);
			this.shatterTicks = 0;
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide) {
			return;
		}

		this.ageTicks++;
		if (this.isShattering()) {
			this.shatterTicks++;
			if (this.shatterTicks >= SHATTER_DURATION_TICKS) {
				this.discard();
			}
		} else if (this.ageTicks >= this.autoShatterTick) {
			this.triggerShatter();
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
	public boolean fireImmune() {
		return true;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 128.0 * 128.0;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		if (tag.hasUUID("Owner")) {
			this.ownerUuid = tag.getUUID("Owner");
		}
		this.setSlashOrientation(tag.getFloat("SlashYaw"), tag.getFloat("SlashPitch"), tag.getFloat("SlashRoll"));
		if (tag.getBoolean("Shattering")) {
			this.triggerShatter();
		}
		this.ageTicks = tag.getInt("AgeTicks");
		this.autoShatterTick = tag.contains("AutoShatter") ? tag.getInt("AutoShatter") : DEFAULT_AUTO_SHATTER_AGE;
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		if (this.ownerUuid != null) {
			tag.putUUID("Owner", this.ownerUuid);
		}
		tag.putFloat("SlashYaw", this.getSlashYaw());
		tag.putFloat("SlashPitch", this.getSlashPitch());
		tag.putFloat("SlashRoll", this.getSlashRoll());
		tag.putBoolean("Shattering", this.isShattering());
		tag.putInt("AgeTicks", this.ageTicks);
		tag.putInt("AutoShatter", this.autoShatterTick);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "rift_controller", 0, state -> {
			if (this.isShattering()) {
				return state.setAndContinue(ANIM_SHATTER);
			}
			return state.setAndContinue(ANIM_APPEAR_HOVER);
		}));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


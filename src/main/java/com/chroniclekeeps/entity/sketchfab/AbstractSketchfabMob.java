package com.chroniclekeeps.entity.sketchfab;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Zero-Allocation 60+ FPS GeckoLib 4 base entity for faithful Sketchfab model &amp; animation recreations.
 */
public abstract class AbstractSketchfabMob extends Monster implements GeoEntity {
	public static final byte ACTION_NONE = 0;

	private static final EntityDataAccessor<Byte> DATA_ACTION =
		SynchedEntityData.defineId(AbstractSketchfabMob.class, EntityDataSerializers.BYTE);
	private static final EntityDataAccessor<Integer> DATA_ACTION_TICK =
		SynchedEntityData.defineId(AbstractSketchfabMob.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_DUR =
		SynchedEntityData.defineId(AbstractSketchfabMob.class, EntityDataSerializers.INT);

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private final RawAnimation baseAnim;

	// Server action state
	protected int actionTick = 0;
	protected int actionDuration = 0;
	protected boolean hitApplied = false;
	protected int customDeathTicks = 0;

	// Client 60+ FPS interpolation state (zero allocations per frame)
	private byte clientAction = ACTION_NONE;
	private float clientActionStart = -1000.0f;
	private int clientActionDur = 1;
	private float clientLastAge = -1.0f;
	private float clientWalkPhase = 0.0f;
	private float clientWalkBlend = 0.0f;
	private float clientDeathStart = -1.0f;

	protected AbstractSketchfabMob(EntityType<? extends Monster> type, Level level, String baseAnimName) {
		super(type, level);
		this.baseAnim = RawAnimation.begin().thenLoop(baseAnimName);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ACTION, ACTION_NONE);
		builder.define(DATA_ACTION_TICK, 0);
		builder.define(DATA_ACTION_DUR, 1);
	}

	public byte getActionType() { return this.entityData.get(DATA_ACTION); }
	public int getSyncedActionTick() { return this.entityData.get(DATA_ACTION_TICK); }
	public int getSyncedActionDur() { return Math.max(1, this.entityData.get(DATA_ACTION_DUR)); }

	public void startAction(byte type, int duration) {
		this.entityData.set(DATA_ACTION, type);
		this.entityData.set(DATA_ACTION_TICK, 0);
		this.entityData.set(DATA_ACTION_DUR, Math.max(1, duration));
		this.actionTick = 0;
		this.actionDuration = Math.max(1, duration);
		this.hitApplied = false;
		onActionStarted(type);
		if (this.level() instanceof ServerLevel sl) {
			SketchfabMobAnimS2CPacket.sendToNearby(sl, this, type, this.actionDuration);
		}
	}

	protected void onActionStarted(byte type) {
	}

	protected void endAction() {
		this.entityData.set(DATA_ACTION, ACTION_NONE);
		this.entityData.set(DATA_ACTION_TICK, 0);
		this.actionTick = 0;
		this.actionDuration = 0;
		this.hitApplied = false;
	}

	protected int getCustomDeathDurationTicks() {
		return 30;
	}

	@Override
	protected void tickDeath() {
		this.customDeathTicks++;
		this.deathTime = Math.min(20, this.customDeathTicks);
		if (this.customDeathTicks >= getCustomDeathDurationTicks() && !this.level().isClientSide() && !this.isRemoved()) {
			this.level().broadcastEntityEvent(this, (byte) 60);
			this.remove(RemovalReason.KILLED);
		}
	}

	protected final void advanceServerActionTick() {
		this.actionTick++;
		this.entityData.set(DATA_ACTION_TICK, this.actionTick);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "base", 0, state -> state.setAndContinue(this.baseAnim)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}

	// =========================================================================
	// CLIENT 60+ FPS INTERPOLATION HELPERS (ZERO ALLOCATION)
	// =========================================================================
	public void applyClientAnimPacket(byte actionType, int durationTicks) {
		this.clientAction = actionType;
		this.clientActionStart = (float) this.tickCount;
		this.clientActionDur = Math.max(1, durationTicks);
	}

	public float consumeClientDt(float pt) {
		float age = this.tickCount + pt;
		if (this.clientLastAge < 0.0f) {
			this.clientLastAge = age;
			return 0.016f;
		}
		float dt = Mth.clamp((age - this.clientLastAge) * 0.05f, 0.0f, 0.1f);
		this.clientLastAge = age;
		return dt;
	}

	public byte getClientAction() {
		byte synced = getActionType();
		if (synced != ACTION_NONE && this.clientAction != synced) {
			this.clientAction = synced;
			this.clientActionStart = this.tickCount - getSyncedActionTick();
			this.clientActionDur = getSyncedActionDur();
		} else if (synced == ACTION_NONE && this.clientAction != ACTION_NONE
			&& (this.tickCount - this.clientActionStart) > this.clientActionDur + 2) {
			this.clientAction = ACTION_NONE;
		}
		return this.clientAction;
	}

	public float getClientActionTickExact(float pt) {
		return Math.max(0.0f, (this.tickCount + pt) - this.clientActionStart);
	}

	public int getClientActionDur() {
		return Math.max(1, this.clientActionDur);
	}

	public float getClientDeathSecExact(float pt) {
		if (!this.isDeadOrDying()) {
			this.clientDeathStart = -1.0f;
			return -1.0f;
		}
		float age = this.tickCount + pt;
		if (this.clientDeathStart < 0.0f) {
			this.clientDeathStart = age - Math.max(0, this.deathTime);
		}
		return Math.max(0.0f, (age - this.clientDeathStart) * 0.05f);
	}

	public float stepWalkBlend(float target, float dt) {
		float alpha = 1.0f - (float) Math.exp(-10.0 * dt);
		this.clientWalkBlend += (target - this.clientWalkBlend) * alpha;
		return this.clientWalkBlend;
	}

	public float stepWalkPhase(float dt, float radPerSec) {
		this.clientWalkPhase = (this.clientWalkPhase + dt * radPerSec) % (Mth.TWO_PI * 100.0f);
		return this.clientWalkPhase;
	}

	public float getModelVisualScale() {
		return 1.0f;
	}

	// Math helpers for smooth 60+ FPS keyframe easing
	public static float smoothstep(float t) {
		float u = Mth.clamp(t, 0.0f, 1.0f);
		return u * u * (3.0f - 2.0f * u);
	}

	public static float easeOutBack(float t) {
		float u = Mth.clamp(t, 0.0f, 1.0f);
		float c1 = 1.70158f;
		float c3 = c1 + 1.0f;
		float d = u - 1.0f;
		return 1.0f + c3 * d * d * d + c1 * d * d;
	}

	public static float easeInOutCubic(float t) {
		float u = Mth.clamp(t, 0.0f, 1.0f);
		return u < 0.5f ? 4.0f * u * u * u : 1.0f - (float) Math.pow(-2.0f * u + 2.0f, 3.0) * 0.5f;
	}
}

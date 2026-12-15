package com.chroniclekeeps.entity.rogue;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.EnumSet;

/**
 * <b>Skeleton Rogue ({@code chroniclekeeps:skeleton_rogue})</b> — Faithful recreation of ArtsByKev's
 * <i>Infinite Dungeon</i> Skeleton Rogue model and all 6 Blockbench animations:
 * <ul>
 *   <li>{@code idle} (6.0s): low predator crouch with breathing &amp; periodic right-flank dagger check.</li>
 *   <li>{@code walk} (0.6s): aggressive Naruto-style ninja sprint with arms swept back &amp; high-knee drive.</li>
 *   <li>{@code attack_1} (0.6s / 12t): dual parallel forward poison-dagger lunge (inflicts Poison II).</li>
 *   <li>{@code attack_2} (0.6s / 12t): cross-chest X-rip wide outward scissor slash (cleave + Poison I).</li>
 *   <li>{@code vanish} (0.5s / 10t): airborne 360° whirlwind pirouette spin + smoke-bomb shadowstep flank!</li>
 *   <li>{@code death} (1.5s / 30t): dramatic backward knockback -> flat back-slam -> corpse hold exposing hollow ribcage.</li>
 * </ul>
 */
public class SkeletonRogueEntity extends Monster implements GeoEntity {
	public static final float HITBOX_WIDTH = 0.62f;
	public static final float HITBOX_HEIGHT = 1.98f;
	public static final float HITBOX_EYE_HEIGHT = 1.70f;

	public static final byte ACTION_NONE     = 0;
	public static final byte ACTION_ATTACK_1 = 1; // 12t (0.60s) dual forward poison lunge
	public static final byte ACTION_ATTACK_2 = 2; // 12t (0.60s) cross-chest X outward scissor slash
	public static final byte ACTION_VANISH   = 3; // 10t (0.50s) 360° airborne pirouette + smoke shadowstep

	private static final DustParticleOptions POISON_DUST =
		new DustParticleOptions(new Vector3f(0.16f, 1.0f, 0.22f), 0.85f);

	private static final EntityDataAccessor<Byte> DATA_ACTION =
		SynchedEntityData.defineId(SkeletonRogueEntity.class, EntityDataSerializers.BYTE);
	private static final EntityDataAccessor<Integer> DATA_ACTION_TICK =
		SynchedEntityData.defineId(SkeletonRogueEntity.class, EntityDataSerializers.INT);

	private static final RawAnimation BASE_ANIM =
		RawAnimation.begin().thenLoop("animation.skeleton_rogue.base");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	// Server combat & animation state
	private int actionTick = 0;
	private int actionDuration = 0;
	private boolean hitApplied = false;
	private int attackCd = 0;
	private int vanishCd = 100;
	private int customDeathTicks = 0;
	private boolean nextAttackCross = false;

	// Client 60+ FPS zero-allocation interpolation state
	private byte clientAction = ACTION_NONE;
	private float clientActionStart = -1000.0f;
	private int clientActionDur = 1;
	private float clientLastAge = -1.0f;
	private float clientWalkPhase = 0.0f;
	private float clientWalkBlend = 0.0f;
	private float clientDeathStart = -1.0f;

	public SkeletonRogueEntity(EntityType<? extends Monster> type, Level level) {
		super(type, level);
		this.xpReward = 10;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 44.0D)
			.add(Attributes.ATTACK_DAMAGE, 7.5D)
			.add(Attributes.MOVEMENT_SPEED, 0.36D)
			.add(Attributes.ARMOR, 3.0D)
			.add(Attributes.FOLLOW_RANGE, 32.0D)
			.add(Attributes.STEP_HEIGHT, 1.0D);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ACTION, ACTION_NONE);
		builder.define(DATA_ACTION_TICK, 0);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new RogueCombatGoal(this));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.78D));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10.0F));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	public byte getActionType() {
		return this.entityData.get(DATA_ACTION);
	}

	public int getSyncedActionTick() {
		return this.entityData.get(DATA_ACTION_TICK);
	}

	public void startAction(byte type, int duration) {
		this.entityData.set(DATA_ACTION, type);
		this.entityData.set(DATA_ACTION_TICK, 0);
		this.actionTick = 0;
		this.actionDuration = duration;
		this.hitApplied = false;

		if (type == ACTION_ATTACK_1) {
			this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.85f, 1.55f);
		} else if (type == ACTION_ATTACK_2) {
			this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.95f, 1.18f);
		} else if (type == ACTION_VANISH) {
			this.playSound(SoundEvents.ENDERMAN_TELEPORT, 0.65f, 1.48f);
			this.playSound(SoundEvents.FIRE_EXTINGUISH, 0.55f, 1.35f);
			if (this.level() instanceof ServerLevel sl) {
				sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, this.getX(), this.getY() + 0.9, this.getZ(), 7, 0.35, 0.45, 0.35, 0.03);
				sl.sendParticles(POISON_DUST, this.getX(), this.getY() + 1.0, this.getZ(), 6, 0.45, 0.45, 0.45, 0.02);
			}
		}

		if (this.level() instanceof ServerLevel sl) {
			SkeletonRogueAnimS2CPacket.sendToNearby(sl, this, type, duration);
		}
	}

	private void endAction() {
		this.entityData.set(DATA_ACTION, ACTION_NONE);
		this.entityData.set(DATA_ACTION_TICK, 0);
		this.actionTick = 0;
		this.actionDuration = 0;
		this.hitApplied = false;
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		boolean hurt = super.hurt(source, amount);
		// Reactive ninja Vanish escape when struck while cooldown is ready!
		if (hurt && !this.level().isClientSide && this.isAlive()
			&& this.getActionType() == ACTION_NONE && this.vanishCd <= 0 && this.getRandom().nextFloat() < 0.42f) {
			this.vanishCd = 180;
			this.startAction(ACTION_VANISH, 10);
		}
		return hurt;
	}

	@Override
	protected void tickDeath() {
		// Full 30-tick (1.50s) death playback matching ArtsByKev's exact Sketchfab death animation!
		this.customDeathTicks++;
		this.deathTime = Math.min(20, this.customDeathTicks);
		if (this.customDeathTicks >= 30 && !this.level().isClientSide() && !this.isRemoved()) {
			this.level().broadcastEntityEvent(this, (byte) 60);
			this.remove(RemovalReason.KILLED);
		}
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (this.level().isClientSide) {
			// Subtle poison drip from blades while alive
			if (this.isAlive() && !this.isInvisible() && this.tickCount % 12 == 0) {
				this.level().addParticle(POISON_DUST,
					this.getX() + (this.random.nextDouble() - 0.5) * 0.7,
					this.getY() + 0.85,
					this.getZ() + (this.random.nextDouble() - 0.5) * 0.7,
					0.0, -0.02, 0.0);
			}
			return;
		}

		if (this.attackCd > 0) this.attackCd--;
		if (this.vanishCd > 0) this.vanishCd--;

		byte act = getActionType();
		if (act == ACTION_NONE) return;
		if (!this.isAlive()) {
			endAction();
			return;
		}

		this.actionTick++;
		this.entityData.set(DATA_ACTION_TICK, this.actionTick);
		ServerLevel sl = (ServerLevel) this.level();
		LivingEntity tgt = this.getTarget();

		if (act == ACTION_ATTACK_1) {
			tickDualLunge(sl, tgt);
		} else if (act == ACTION_ATTACK_2) {
			tickCrossRip(sl, tgt);
		} else if (act == ACTION_VANISH) {
			tickVanishSpin(sl, tgt);
		}

		if (this.actionTick >= this.actionDuration) {
			endAction();
		}
	}

	private void tickDualLunge(ServerLevel sl, LivingEntity tgt) {
		this.getNavigation().stop();
		if (tgt != null && this.actionTick <= 5) {
			this.getLookControl().setLookAt(tgt, 45.0f, 30.0f);
		}
		if (this.actionTick == 4) {
			// Agile forward lunge step into target
			Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
			this.setDeltaMovement(fwd.x * 0.52, Math.max(this.getDeltaMovement().y, 0.08), fwd.z * 0.52);
		}
		if (this.actionTick == 7 && !this.hitApplied) {
			this.hitApplied = true;
			this.playSound(SoundEvents.PLAYER_ATTACK_CRIT, 0.9f, 1.42f);
			Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
			Vec3 center = this.position().add(fwd.scale(1.35)).add(0.0, 1.0, 0.0);
			sl.sendParticles(POISON_DUST, center.x, center.y, center.z, 7, 0.35, 0.25, 0.35, 0.05);

			AABB box = AABB.ofSize(center, 2.0, 1.9, 2.2);
			for (LivingEntity v : sl.getEntitiesOfClass(LivingEntity.class, box,
				e -> e.isAlive() && e != this && !(e instanceof SkeletonRogueEntity))) {
				if (v.hurt(this.damageSources().mobAttack(this), 8.5f)) {
					v.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 1)); // Poison II (4s)
					v.push(fwd.x * 0.32, 0.12, fwd.z * 0.32);
					v.hurtMarked = true;
				}
			}
		}
	}

	private void tickCrossRip(ServerLevel sl, LivingEntity tgt) {
		this.getNavigation().stop();
		if (tgt != null && this.actionTick <= 5) {
			this.getLookControl().setLookAt(tgt, 45.0f, 30.0f);
		}
		if (this.actionTick == 7 && !this.hitApplied) {
			this.hitApplied = true;
			this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 1.32f);
			Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
			Vec3 center = this.position().add(fwd.scale(1.25)).add(0.0, 1.05, 0.0);
			sl.sendParticles(ParticleTypes.SWEEP_ATTACK, center.x, center.y, center.z, 1, 0.0, 0.0, 0.0, 0.0);
			sl.sendParticles(POISON_DUST, center.x, center.y, center.z, 8, 0.65, 0.25, 0.65, 0.06);

			AABB box = AABB.ofSize(center, 2.8, 1.9, 2.6);
			for (LivingEntity v : sl.getEntitiesOfClass(LivingEntity.class, box,
				e -> e.isAlive() && e != this && !(e instanceof SkeletonRogueEntity))) {
				if (v.hurt(this.damageSources().mobAttack(this), 9.0f)) {
					v.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 0)); // Poison I (5s)
					Vec3 kb = v.position().subtract(this.position());
					Vec3 h = new Vec3(kb.x, 0.0, kb.z);
					if (h.lengthSqr() > 1.0E-4) h = h.normalize();
					v.push(h.x * 0.55, 0.20, h.z * 0.55);
					v.hurtMarked = true;
				}
			}
		}
	}

	private void tickVanishSpin(ServerLevel sl, LivingEntity tgt) {
		this.getNavigation().stop();
		if (this.actionTick == 5 && !this.hitApplied) {
			this.hitApplied = true;
			// Brief stealth smoke veil + agile flanking shadowstep behind/beside target!
			this.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 32, 0, false, false));
			this.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 45, 1, false, false));
			sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 0.9, this.getZ(), 8, 0.45, 0.45, 0.45, 0.04);

			if (tgt != null && tgt.isAlive()) {
				// Attempt clean safe shadowstep 3.5 blocks to the flank/rear of target
				double sideAngle = (tgt.getYRot() + 180.0 + (this.random.nextBoolean() ? 35.0 : -35.0)) * Mth.DEG_TO_RAD;
				double tx = tgt.getX() - Math.sin(sideAngle) * 3.2;
				double tz = tgt.getZ() + Math.cos(sideAngle) * 3.2;
				double ty = tgt.getY();
				BlockPos dest = BlockPos.containing(tx, ty, tz);
				if (sl.getBlockState(dest).isAir() && sl.getBlockState(dest.above()).isAir() && !sl.getBlockState(dest.below()).isAir()) {
					this.teleportTo(tx, ty + 0.05, tz);
					sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, tx, ty + 0.8, tz, 6, 0.3, 0.4, 0.3, 0.02);
					sl.sendParticles(POISON_DUST, tx, ty + 0.9, tz, 5, 0.35, 0.35, 0.35, 0.02);
				}
			}
		}
	}

	@Override protected SoundEvent getAmbientSound() { return SoundEvents.SKELETON_AMBIENT; }
	@Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.SKELETON_HURT; }
	@Override protected SoundEvent getDeathSound() { return SoundEvents.SKELETON_DEATH; }
	@Override protected void playStepSound(BlockPos pos, BlockState state) { this.playSound(SoundEvents.SKELETON_STEP, 0.18f, 1.15f); }
	@Override public float getVoicePitch() { return (this.random.nextFloat() - this.random.nextFloat()) * 0.15f + 0.86f; }

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "base", 0, state -> state.setAndContinue(BASE_ANIM)));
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
		if (synced != ACTION_NONE && this.clientAction == ACTION_NONE) {
			this.clientAction = synced;
			this.clientActionStart = this.tickCount - getSyncedActionTick();
			this.clientActionDur = synced == ACTION_VANISH ? 10 : 12;
		} else if (synced == ACTION_NONE && this.clientAction != ACTION_NONE
			&& (this.tickCount - this.clientActionStart) > this.clientActionDur + 2) {
			this.clientAction = ACTION_NONE;
		}
		return this.clientAction;
	}

	public float getClientActionTickExact(float pt) {
		return Math.max(0.0f, (this.tickCount + pt) - this.clientActionStart);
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
		float alpha = 1.0f - (float) Math.exp(-12.0 * dt);
		this.clientWalkBlend += (target - this.clientWalkBlend) * alpha;
		return this.clientWalkBlend;
	}

	public float stepWalkPhase(float dt, float radPerSec) {
		this.clientWalkPhase = (this.clientWalkPhase + dt * radPerSec) % (Mth.TWO_PI * 100.0f);
		return this.clientWalkPhase;
	}

	// =========================================================================
	// ROGUE ASSASSIN COMBAT AI
	// =========================================================================
	private static final class RogueCombatGoal extends Goal {
		private final SkeletonRogueEntity mob;
		private int repath = 0;

		RogueCombatGoal(SkeletonRogueEntity mob) {
			this.mob = mob;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override public boolean canUse() { return mob.getTarget() != null && mob.getTarget().isAlive(); }
		@Override public boolean canContinueToUse() { return canUse() || mob.getActionType() != ACTION_NONE; }

		@Override
		public void tick() {
			LivingEntity tgt = mob.getTarget();
			if (tgt == null || !tgt.isAlive() || mob.getActionType() != ACTION_NONE) return;
			mob.getLookControl().setLookAt(tgt, 38.0f, 30.0f);
			double dist = mob.distanceTo(tgt);

			// Opening stealth Vanish shadowstep when closing in from mid-range (5..10 blocks)
			if (mob.vanishCd <= 0 && dist >= 4.8 && dist <= 10.0 && mob.getSensing().hasLineOfSight(tgt)) {
				mob.vanishCd = 190;
				mob.startAction(ACTION_VANISH, 10);
				return;
			}

			// Alternate crisp Attack 1 (Dual Forward Lunge) and Attack 2 (Cross-Chest X-Rip)!
			if (mob.attackCd <= 0 && dist <= 2.65) {
				mob.attackCd = 20;
				if (mob.nextAttackCross) {
					mob.nextAttackCross = false;
					mob.startAction(ACTION_ATTACK_2, 12);
				} else {
					mob.nextAttackCross = true;
					mob.startAction(ACTION_ATTACK_1, 12);
				}
				return;
			}

			if (--repath <= 0) {
				repath = 4;
				mob.getNavigation().moveTo(tgt, 1.15D);
			}
		}
	}
}

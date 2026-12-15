package com.chroniclekeeps.entity.sketchfab;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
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

import java.util.EnumSet;

/**
 * <b>Mega Warden ({@code chroniclekeeps:mega_warden})</b> — Faithful recreation of littleroom's
 * hulking sculk juggernaut (Sketchfab {@code 6b97bc84e29e460e888b617b8372142a}).
 */
public class MegaWardenEntity extends AbstractSketchfabMob {
	public static final float HITBOX_WIDTH = 2.05f;
	public static final float HITBOX_HEIGHT = 3.50f;
	public static final float HITBOX_EYE_HEIGHT = 2.70f;

	public static final byte ACTION_SLAM = 1;       // 22t crushing overhead claw slam
	public static final byte ACTION_SONIC_ROAR = 2; // 36t ranged Sculk Sonic Boom roar (0 block breaking)

	private static final DustParticleOptions SCULK_CYAN =
		new DustParticleOptions(new Vector3f(0.18f, 0.96f, 0.98f), 1.25f);

	private int slamCd = 0;
	private int sonicCd = 80;

	public MegaWardenEntity(EntityType<? extends Monster> type, Level level) {
		super(type, level, "animation.mega_warden.base");
		this.xpReward = 40;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 320.0D)
			.add(Attributes.ATTACK_DAMAGE, 18.0D)
			.add(Attributes.MOVEMENT_SPEED, 0.30D)
			.add(Attributes.ARMOR, 10.0D)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.95D)
			.add(Attributes.FOLLOW_RANGE, 38.0D)
			.add(Attributes.STEP_HEIGHT, 1.5D);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new MegaWardenCombatGoal(this));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.72D));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override protected int getCustomDeathDurationTicks() { return 34; }

	@Override
	protected void onActionStarted(byte type) {
		if (type == ACTION_SLAM) {
			this.playSound(SoundEvents.WARDEN_ATTACK_IMPACT, 1.15f, 0.78f);
		} else if (type == ACTION_SONIC_ROAR) {
			this.playSound(SoundEvents.WARDEN_SONIC_CHARGE, 1.4f, 0.85f);
		}
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (this.level().isClientSide) {
			if (this.isAlive() && this.tickCount % 10 == 0) {
				this.level().addParticle(SCULK_CYAN,
					this.getX() + (this.random.nextDouble() - 0.5) * 2.1,
					this.getY() + 1.4 + this.random.nextDouble() * 1.8,
					this.getZ() + (this.random.nextDouble() - 0.5) * 2.1,
					0.0, 0.03, 0.0);
			}
			return;
		}

		if (this.slamCd > 0) this.slamCd--;
		if (this.sonicCd > 0) this.sonicCd--;

		byte act = getActionType();
		if (act == ACTION_NONE) return;
		if (!this.isAlive()) { endAction(); return; }

		advanceServerActionTick();
		ServerLevel sl = (ServerLevel) this.level();
		LivingEntity tgt = this.getTarget();

		if (act == ACTION_SLAM) {
			tickSlam(sl, tgt);
		} else if (act == ACTION_SONIC_ROAR) {
			tickSonicRoar(sl, tgt);
		}

		if (this.actionTick >= this.actionDuration) endAction();
	}

	private void tickSlam(ServerLevel sl, LivingEntity tgt) {
		this.getNavigation().stop();
		if (tgt != null && this.actionTick <= 10) this.getLookControl().setLookAt(tgt, 40.0f, 30.0f);
		if (this.actionTick == 13 && !this.hitApplied) {
			this.hitApplied = true;
			this.playSound(SoundEvents.WARDEN_ATTACK_IMPACT, 1.45f, 0.70f);
			Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
			Vec3 center = this.position().add(fwd.scale(2.1)).add(0.0, 1.0, 0.0);
			sl.sendParticles(SCULK_CYAN, center.x, center.y, center.z, 12, 1.3, 0.4, 1.3, 0.08);
			sl.sendParticles(ParticleTypes.SCULK_SOUL, center.x, center.y + 0.3, center.z, 6, 0.9, 0.3, 0.9, 0.05);

			AABB box = AABB.ofSize(center, 4.4, 3.0, 4.4);
			for (LivingEntity v : sl.getEntitiesOfClass(LivingEntity.class, box,
				e -> e.isAlive() && e != this && !(e instanceof MegaWardenEntity))) {
				if (v.hurt(this.damageSources().mobAttack(this), 18.0f)) {
					Vec3 kb = v.position().subtract(this.position());
					Vec3 h = new Vec3(kb.x, 0.0, kb.z);
					if (h.lengthSqr() > 1.0E-4) h = h.normalize();
					v.push(h.x * 1.05, 0.52, h.z * 1.05);
					v.hurtMarked = true;
				}
			}
		}
	}

	private void tickSonicRoar(ServerLevel sl, LivingEntity tgt) {
		this.getNavigation().stop();
		if (tgt != null && this.actionTick <= 20) this.getLookControl().setLookAt(tgt, 50.0f, 35.0f);
		if (this.actionTick < 21 && this.actionTick % 3 == 0) {
			sl.sendParticles(SCULK_CYAN, this.getX(), this.getY() + 2.2, this.getZ(), 5, 0.65, 0.55, 0.65, 0.04);
		}
		if (this.actionTick == 22 && !this.hitApplied) {
			this.hitApplied = true;
			this.playSound(SoundEvents.WARDEN_SONIC_BOOM, 1.8f, 0.85f);
			Vec3 origin = this.position().add(0.0, 2.2, 0.0);
			Vec3 dir = (tgt != null && tgt.isAlive())
				? tgt.getEyePosition().subtract(origin).normalize()
				: Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();

			for (int step = 1; step <= 15; step++) {
				Vec3 p = origin.add(dir.scale(step * 1.05));
				if (step % 2 == 1) sl.sendParticles(ParticleTypes.SONIC_BOOM, p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0);
				AABB beamBox = AABB.ofSize(p, 2.2, 2.2, 2.2);
				for (LivingEntity v : sl.getEntitiesOfClass(LivingEntity.class, beamBox,
					e -> e.isAlive() && e != this && !(e instanceof MegaWardenEntity))) {
					if (v.hurt(this.damageSources().sonicBoom(this), 16.0f)) {
						v.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0));
						v.push(dir.x * 1.2, 0.42, dir.z * 1.2);
						v.hurtMarked = true;
					}
				}
			}
		}
	}

	@Override protected SoundEvent getAmbientSound() { return SoundEvents.WARDEN_AMBIENT; }
	@Override protected SoundEvent getHurtSound(DamageSource s) { return SoundEvents.WARDEN_HURT; }
	@Override protected SoundEvent getDeathSound() { return SoundEvents.WARDEN_DEATH; }
	@Override protected void playStepSound(BlockPos pos, BlockState state) { this.playSound(SoundEvents.WARDEN_STEP, 0.9f, 0.72f); }
	@Override public float getVoicePitch() { return 0.72f + (this.random.nextFloat() - 0.5f) * 0.12f; }

	private static final class MegaWardenCombatGoal extends Goal {
		private final MegaWardenEntity mob;
		private int repath = 0;

		MegaWardenCombatGoal(MegaWardenEntity mob) {
			this.mob = mob;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override public boolean canUse() { return mob.getTarget() != null && mob.getTarget().isAlive(); }
		@Override public boolean canContinueToUse() { return canUse() || mob.getActionType() != ACTION_NONE; }

		@Override
		public void tick() {
			LivingEntity tgt = mob.getTarget();
			if (tgt == null || !tgt.isAlive() || mob.getActionType() != ACTION_NONE) return;
			mob.getLookControl().setLookAt(tgt, 34.0f, 30.0f);
			double dist = mob.distanceTo(tgt);

			if (mob.sonicCd <= 0 && dist >= 6.0 && dist <= 16.0 && mob.getSensing().hasLineOfSight(tgt)) {
				mob.sonicCd = 160;
				mob.startAction(ACTION_SONIC_ROAR, 36);
				return;
			}
			if (mob.slamCd <= 0 && dist <= 3.6) {
				mob.slamCd = 32;
				mob.startAction(ACTION_SLAM, 22);
				return;
			}
			if (--repath <= 0) {
				repath = 5;
				mob.getNavigation().moveTo(tgt, 1.08D);
			}
		}
	}
}

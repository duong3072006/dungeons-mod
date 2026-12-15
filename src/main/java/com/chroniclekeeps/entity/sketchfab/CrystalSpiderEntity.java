package com.chroniclekeeps.entity.sketchfab;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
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
 * <b>Crystal Spider / 结晶蜘蛛 ({@code chroniclekeeps:crystal_spider})</b> — Faithful recreation of dingou's
 * Sketchfab model ({@code affe4cd9db5d4eb5a537e32fd739e093}) including all animations
 * ({@code idle} 0.80s, {@code walk} 0.80s, {@code attack} 0.60s airborne pounce-lunge,
 * {@code boom} 0.73s crystal detonation pulse, and {@code 0.2}/{@code 0.4}/{@code 0.6} spiderling scales!).
 */
public class CrystalSpiderEntity extends AbstractSketchfabMob {
	public static final float HITBOX_WIDTH = 1.75f;
	public static final float HITBOX_HEIGHT = 1.35f;
	public static final float HITBOX_EYE_HEIGHT = 0.70f;

	public static final byte ACTION_ATTACK = 1; // 12t (0.60s) airborne rear-up & forward lunge
	public static final byte ACTION_BOOM   = 2; // 15t (0.73s) hunker + crystal pulse shockwave

	private static final EntityDataAccessor<Float> DATA_SCALE =
		SynchedEntityData.defineId(CrystalSpiderEntity.class, EntityDataSerializers.FLOAT);

	private static final DustParticleOptions ICE_DUST =
		new DustParticleOptions(new Vector3f(0.45f, 0.90f, 1.0f), 1.0f);

	private int attackCd = 0;
	private int boomCd = 90;
	private boolean splitTriggered = false;

	public CrystalSpiderEntity(EntityType<? extends Monster> type, Level level) {
		super(type, level, "animation.crystal_spider.base");
		this.xpReward = 14;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 72.0D)
			.add(Attributes.ATTACK_DAMAGE, 9.0D)
			.add(Attributes.MOVEMENT_SPEED, 0.37D)
			.add(Attributes.ARMOR, 6.0D)
			.add(Attributes.FOLLOW_RANGE, 30.0D)
			.add(Attributes.STEP_HEIGHT, 1.25D);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_SCALE, 1.0f);
	}

	public void setScaleVariant(float scale) {
		float clamped = Mth.clamp(scale, 0.2f, 1.0f);
		this.entityData.set(DATA_SCALE, clamped);
		this.refreshDimensions();
		if (clamped < 0.9f) {
			var hp = this.getAttribute(Attributes.MAX_HEALTH);
			if (hp != null) hp.setBaseValue(Math.max(12.0, 72.0 * clamped));
			this.setHealth(this.getMaxHealth());
			this.xpReward = 4;
		}
	}

	@Override
	public float getModelVisualScale() {
		return this.entityData.get(DATA_SCALE);
	}

	@Override
	public EntityDimensions getDefaultDimensions(Pose pose) {
		return super.getDefaultDimensions(pose).scale(getModelVisualScale());
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);
		if (DATA_SCALE.equals(key)) this.refreshDimensions();
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putFloat("CrystalScale", getModelVisualScale());
		tag.putBoolean("SplitDone", this.splitTriggered);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (tag.contains("CrystalScale")) setScaleVariant(tag.getFloat("CrystalScale"));
		this.splitTriggered = tag.getBoolean("SplitDone");
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new CrystalSpiderCombatGoal(this));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.80D));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10.0F));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override protected int getCustomDeathDurationTicks() { return 24; }

	@Override
	protected void onActionStarted(byte type) {
		if (type == ACTION_ATTACK) {
			this.playSound(SoundEvents.SPIDER_AMBIENT, 1.0f, 1.35f);
		} else if (type == ACTION_BOOM) {
			this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.35f, 1.45f);
		}
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (this.level().isClientSide) {
			if (this.isAlive() && this.tickCount % 14 == 0) {
				this.level().addParticle(ICE_DUST,
					this.getX() + (this.random.nextDouble() - 0.5) * 1.3 * getModelVisualScale(),
					this.getY() + 0.7 * getModelVisualScale(),
					this.getZ() + (this.random.nextDouble() - 0.5) * 1.3 * getModelVisualScale(),
					0.0, 0.02, 0.0);
			}
			return;
		}

		if (this.attackCd > 0) this.attackCd--;
		if (this.boomCd > 0) this.boomCd--;

		byte act = getActionType();
		if (act == ACTION_NONE) return;
		if (!this.isAlive()) { endAction(); return; }

		advanceServerActionTick();
		ServerLevel sl = (ServerLevel) this.level();
		LivingEntity tgt = this.getTarget();

		if (act == ACTION_ATTACK) {
			tickPounceAttack(sl, tgt);
		} else if (act == ACTION_BOOM) {
			tickCrystalBoom(sl);
		}

		if (this.actionTick >= this.actionDuration) endAction();
	}

	private void tickPounceAttack(ServerLevel sl, LivingEntity tgt) {
		this.getNavigation().stop();
		if (tgt != null && this.actionTick <= 5) this.getLookControl().setLookAt(tgt, 50.0f, 35.0f);
		if (this.actionTick == 5) {
			Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
			this.setDeltaMovement(fwd.x * 0.62, 0.34, fwd.z * 0.62);
		}
		if (this.actionTick == 8 && !this.hitApplied) {
			this.hitApplied = true;
			this.playSound(SoundEvents.GLASS_BREAK, 0.9f, 1.4f);
			Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
			Vec3 c = this.position().add(fwd.scale(1.5 * getModelVisualScale())).add(0.0, 0.65, 0.0);
			sl.sendParticles(ICE_DUST, c.x, c.y, c.z, 8, 0.45, 0.3, 0.45, 0.05);

			float dmg = 9.5f * Math.max(0.45f, getModelVisualScale());
			AABB box = AABB.ofSize(c, 2.4 * getModelVisualScale() + 0.6, 1.8, 2.4 * getModelVisualScale() + 0.6);
			for (LivingEntity v : sl.getEntitiesOfClass(LivingEntity.class, box,
				e -> e.isAlive() && e != this && !(e instanceof CrystalSpiderEntity))) {
				if (v.hurt(this.damageSources().mobAttack(this), dmg)) {
					v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0));
					v.push(fwd.x * 0.42, 0.16, fwd.z * 0.42);
					v.hurtMarked = true;
				}
			}
		}
	}

	private void tickCrystalBoom(ServerLevel sl) {
		this.getNavigation().stop();
		if (this.actionTick < 12 && this.actionTick % 2 == 0) {
			sl.sendParticles(ICE_DUST, this.getX(), this.getY() + 0.7, this.getZ(), 5, 0.6, 0.35, 0.6, 0.05);
		}
		if (this.actionTick == 12 && !this.hitApplied) {
			this.hitApplied = true;
			this.playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.5f, 0.92f);
			this.playSound(SoundEvents.GENERIC_EXPLODE.value(), 0.75f, 1.55f);
			sl.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 0.7, this.getZ(), 12, 1.6, 0.6, 1.6, 0.08);
			sl.sendParticles(ICE_DUST, this.getX(), this.getY() + 0.8, this.getZ(), 12, 1.8, 0.6, 1.8, 0.1);

			// AoE crystal burst (ZERO block destruction!)
			AABB box = this.getBoundingBox().inflate(3.6 * getModelVisualScale() + 1.0);
			float dmg = 12.0f * Math.max(0.5f, getModelVisualScale());
			for (LivingEntity v : sl.getEntitiesOfClass(LivingEntity.class, box,
				e -> e.isAlive() && e != this && !(e instanceof CrystalSpiderEntity))) {
				if (v.hurt(this.damageSources().mobAttack(this), dmg)) {
					v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
					Vec3 kb = v.position().subtract(this.position());
					Vec3 h = new Vec3(kb.x, 0.0, kb.z);
					if (h.lengthSqr() > 1.0E-4) h = h.normalize();
					v.push(h.x * 0.75, 0.35, h.z * 0.75);
					v.hurtMarked = true;
				}
			}

			// Adult crystal spider splits off 2 miniature 0.4x crystal spiderlings once below 50% HP (showcasing Sketchfab 0.4 scale clip!)
			if (!this.splitTriggered && getModelVisualScale() >= 0.9f && this.getHealth() <= this.getMaxHealth() * 0.55f) {
				this.splitTriggered = true;
				for (int i = 0; i < 2; i++) {
					CrystalSpiderEntity mini = ModEntities.CRYSTAL_SPIDER.create(sl);
					if (mini != null) {
						double ang = (i == 0 ? 1.1 : -1.1) + this.getYRot() * Mth.DEG_TO_RAD;
						mini.moveTo(this.getX() + Math.cos(ang) * 1.4, this.getY() + 0.2, this.getZ() + Math.sin(ang) * 1.4, this.getYRot(), 0.0f);
						mini.setScaleVariant(0.4f);
						mini.setTarget(this.getTarget());
						sl.addFreshEntity(mini);
					}
				}
			}
		}
	}

	@Override protected SoundEvent getAmbientSound() { return SoundEvents.SPIDER_AMBIENT; }
	@Override protected SoundEvent getHurtSound(DamageSource s) { return SoundEvents.AMETHYST_BLOCK_HIT; }
	@Override protected SoundEvent getDeathSound() { return SoundEvents.SPIDER_DEATH; }
	@Override protected void playStepSound(BlockPos pos, BlockState state) { this.playSound(SoundEvents.SPIDER_STEP, 0.22f, 1.25f); }

	private static final class CrystalSpiderCombatGoal extends Goal {
		private final CrystalSpiderEntity mob;
		private int repath = 0;

		CrystalSpiderCombatGoal(CrystalSpiderEntity mob) {
			this.mob = mob;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override public boolean canUse() { return mob.getTarget() != null && mob.getTarget().isAlive(); }
		@Override public boolean canContinueToUse() { return canUse() || mob.getActionType() != ACTION_NONE; }

		@Override
		public void tick() {
			LivingEntity tgt = mob.getTarget();
			if (tgt == null || !tgt.isAlive() || mob.getActionType() != ACTION_NONE) return;
			mob.getLookControl().setLookAt(tgt, 45.0f, 30.0f);
			double dist = mob.distanceTo(tgt);

			if (mob.boomCd <= 0 && dist <= 3.6 && mob.getModelVisualScale() >= 0.6f) {
				mob.boomCd = 140;
				mob.startAction(ACTION_BOOM, 15);
				return;
			}
			if (mob.attackCd <= 0 && dist <= 2.9 * mob.getModelVisualScale() + 1.0) {
				mob.attackCd = 20;
				mob.startAction(ACTION_ATTACK, 12);
				return;
			}
			if (--repath <= 0) {
				repath = 4;
				mob.getNavigation().moveTo(tgt, 1.15D);
			}
		}
	}
}

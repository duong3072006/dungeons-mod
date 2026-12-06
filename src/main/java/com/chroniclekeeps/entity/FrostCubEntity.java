package com.chroniclekeeps.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Hổ Băng Con ({@code chroniclekeeps:frost_cub}) — Agile Phase-2 summon of the Ice Tiger Boss.
 * 35 HP, high sprint speed, immune to freeze/slowness/ice-slip/powder-snow, freezing bite attack.
 */
public class FrostCubEntity extends Monster implements GeoEntity {
	private static final RawAnimation ANIM_IDLE  = RawAnimation.begin().thenLoop("animation.ice_tiger.idle");
	private static final RawAnimation ANIM_WALK  = RawAnimation.begin().thenLoop("animation.ice_tiger.walk");
	private static final RawAnimation ANIM_RUN   = RawAnimation.begin().thenLoop("animation.ice_tiger.run");
	private static final RawAnimation ANIM_BITE  = RawAnimation.begin().thenPlay("animation.ice_tiger.bite");
	private static final RawAnimation ANIM_DEATH = RawAnimation.begin().thenPlayAndHold("animation.ice_tiger.death");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public FrostCubEntity(EntityType<? extends Monster> type, Level level) {
		super(type, level);
		this.xpReward = 15;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "movement", 4, state -> {
			if (this.isDeadOrDying()) {
				return state.setAndContinue(ANIM_DEATH);
			}
			if (state.isMoving()) {
				if (this.getTarget() != null || this.getDeltaMovement().horizontalDistanceSqr() > 0.025) {
					return state.setAndContinue(ANIM_RUN);
				}
				return state.setAndContinue(ANIM_WALK);
			}
			return state.setAndContinue(ANIM_IDLE);
		}));
		controllers.add(new AnimationController<>(this, "attack", 2, state -> {
			if (this.isDeadOrDying()) {
				return PlayState.STOP;
			}
			if (this.swinging) {
				state.resetCurrentAnimation();
				return state.setAndContinue(ANIM_BITE);
			}
			return PlayState.STOP;
		}));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 35.0)
			.add(Attributes.ATTACK_DAMAGE, 6.0)
			.add(Attributes.MOVEMENT_SPEED, 0.38)
			.add(Attributes.ARMOR, 4.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.25)
			.add(Attributes.FOLLOW_RANGE, 36.0)
			.add(Attributes.STEP_HEIGHT, 1.0);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new LeapAtTargetGoal(this, 0.42f));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.85));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				LivingEntity attacker = FrostCubEntity.this.getLastHurtByMob();
				if (attacker instanceof IceTigerBossEntity || attacker instanceof FrostCubEntity) {
					return false;
				}
				return super.canUse();
			}
		});
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	public boolean doHurtTarget(Entity target) {
		if (target instanceof IceTigerBossEntity || target instanceof FrostCubEntity) {
			return false;
		}
		boolean hit = super.doHurtTarget(target);
		if (hit && target instanceof LivingEntity living) {
			living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0));
			living.setTicksFrozen(Math.min(300, living.getTicksFrozen() + 100));
		}
		return hit;
	}

	@Override
	public void aiStep() {
		super.aiStep();
		// Crisp ice traction: prevent sliding on blue_ice / packed_ice / ice
		if (this.onGround()) {
			BlockState below = this.level().getBlockState(this.getBlockPosBelowThatAffectsMyMovement());
			if (below.is(BlockTags.ICE)) {
				Vec3 vel = this.getDeltaMovement();
				this.setDeltaMovement(vel.x * 0.74, vel.y, vel.z * 0.74);
			}
		}
		if (this.level().isClientSide && this.tickCount % 6 == 0) {
			this.level().addParticle(
				ParticleTypes.SNOWFLAKE,
				this.getRandomX(0.6), this.getY() + 0.35 + this.random.nextDouble() * 0.4, this.getRandomZ(0.6),
				0.0, 0.02, 0.0
			);
		}
	}

	@Override
	public boolean canFreeze() {
		return false;
	}

	@Override
	public boolean canBeAffected(MobEffectInstance effect) {
		if (effect.getEffect() == MobEffects.MOVEMENT_SLOWDOWN) {
			return false;
		}
		return super.canBeAffected(effect);
	}

	@Override
	public void makeStuckInBlock(BlockState state, Vec3 motionMultiplier) {
		if (state.is(Blocks.POWDER_SNOW)) {
			return;
		}
		super.makeStuckInBlock(state, motionMultiplier);
	}

	@Override
	public boolean isInvulnerableTo(DamageSource source) {
		if (source.is(DamageTypeTags.IS_FREEZING) || source.is(DamageTypes.FREEZE)) {
			return true;
		}
		if (source.is(DamageTypes.IN_WALL) && this.level().getBlockState(this.blockPosition()).is(Blocks.POWDER_SNOW)) {
			return true;
		}
		return super.isInvulnerableTo(source);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.POLAR_BEAR_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.POLAR_BEAR_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.POLAR_BEAR_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		this.playSound(SoundEvents.POLAR_BEAR_STEP, 0.12f, 1.35f);
	}

	@Override
	public float getVoicePitch() {
		return 1.38f + (this.random.nextFloat() - 0.5f) * 0.15f;
	}
}


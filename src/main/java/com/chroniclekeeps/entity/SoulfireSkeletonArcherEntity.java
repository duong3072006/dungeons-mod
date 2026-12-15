package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FleeSunGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RestrictSunGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.EnumSet;

/**
 * Cung Thủ Xương Hồn Hỏa ({@code chroniclekeeps:soulfire_skeleton_archer}) — Hooded skeletal marksman
 * armed with a curved swamp-wood recurve bow and soulfire-fletched arrows.
 *
 * <ul>
 *   <li><b>Attributes:</b> 20.0 HP, 2.0 Armor, 0.25 Move Speed, 24.0 Follow Range.</li>
 *   <li><b>Undead:</b> Tagged in {@code minecraft:undead} &amp; {@code minecraft:skeletons}; burns in direct sunlight.</li>
 *   <li><b>Ranged Strafe AI:</b> Keeps 8–15 blocks from targets, strafes left/right to evade melee, draws with
 *       {@code attack_shoot} animation, and fires {@link SoulfireArrowEntity} (4.0 dmg + 3s Soul Fire + 2s Slowness I).</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports.</li>
 * </ul>
 */
public class SoulfireSkeletonArcherEntity extends Monster implements GeoEntity, RangedAttackMob {
	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.soulfire_skeleton_archer.idle");
	private static final RawAnimation ANIM_WALK =
		RawAnimation.begin().thenLoop("animation.soulfire_skeleton_archer.walk");
	private static final RawAnimation ANIM_ATTACK_SHOOT =
		RawAnimation.begin().thenPlay("animation.soulfire_skeleton_archer.attack_shoot");
	private static final RawAnimation ANIM_HURT =
		RawAnimation.begin().thenPlay("animation.soulfire_skeleton_archer.hurt");
	private static final RawAnimation ANIM_DEATH =
		RawAnimation.begin().thenPlayAndHold("animation.soulfire_skeleton_archer.death");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public SoulfireSkeletonArcherEntity(EntityType<? extends Monster> entityType, Level level) {
		super(entityType, level);
		this.xpReward = 7;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 20.0)
			.add(Attributes.ARMOR, 2.0)
			.add(Attributes.MOVEMENT_SPEED, 0.25)
			.add(Attributes.FOLLOW_RANGE, 24.0);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new RestrictSunGoal(this));
		this.goalSelector.addGoal(2, new FleeSunGoal(this, 1.05));
		this.goalSelector.addGoal(3, new SoulfireBowStrafeGoal(this, 1.05, 8.0f, 15.0f, 36));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.90));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10.0f));
		this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
		this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, AbstractVillager.class, true));
		this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, IronGolem.class, true));
	}

	@Override
	public void aiStep() {
		// Undead sunlight burning when exposed to daylight without an external head item
		if (this.isAlive() && !this.level().isClientSide && this.isSunBurnTick()) {
			if (this.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
				this.igniteForSeconds(8.0f);
			}
		}
		super.aiStep();
	}

	@Override
	public void performRangedAttack(LivingEntity target, float pullProgress) {
		if (this.level().isClientSide) {
			return;
		}
		SoulfireArrowEntity arrow = new SoulfireArrowEntity(
			this.level(),
			this,
			new ItemStack(ModItems.SOULFIRE_ARROW),
			null
		);
		// Tuned so release velocity 1.6f deals exact 4.0 base arrow damage
		arrow.setBaseDamage(2.5);
		arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;

		double dx = target.getX() - this.getX();
		double dy = target.getY(0.36) - arrow.getY();
		double dz = target.getZ() - this.getZ();
		double horizDist = Math.sqrt(dx * dx + dz * dz);
		float inaccuracy = (float) (12 - this.level().getDifficulty().getId() * 3);
		arrow.shoot(dx, dy + horizDist * 0.19, dz, 1.6f, Math.max(2.0f, inaccuracy));

		this.level().playSound(
			null,
			this.getX(), this.getY(), this.getZ(),
			SoundEvents.SKELETON_SHOOT,
			SoundSource.HOSTILE,
			1.0f,
			0.95f + this.random.nextFloat() * 0.15f
		);
		this.level().addFreshEntity(arrow);

		if (this.level() instanceof ServerLevel sl) {
			double yawRad = Math.toRadians(this.getYRot());
			double mx = this.getX() - Math.sin(yawRad) * 0.55;
			double my = this.getY() + 1.38;
			double mz = this.getZ() + Math.cos(yawRad) * 0.55;
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, mx, my, mz, 8, 0.18, 0.18, 0.18, 0.05);
			sl.sendParticles(ParticleTypes.SOUL, mx, my, mz, 3, 0.15, 0.15, 0.15, 0.02);
		}
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		boolean hurtResult = super.hurt(source, amount);
		if (hurtResult && this.level() instanceof ServerLevel sl) {
			if (this.isAlive()) {
				this.triggerAnim("action_controller", "hurt");
			}
			double px = this.getX();
			double py = this.getY() + this.getBbHeight() * 0.55;
			double pz = this.getZ();
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, px, py, pz, 5, 0.25, 0.30, 0.25, 0.04);
			sl.sendParticles(ParticleTypes.SOUL, px, py + 0.15, pz, 2, 0.20, 0.25, 0.20, 0.02);
		}
		return hurtResult;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.SKELETON_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource damageSource) {
		return SoundEvents.SKELETON_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.SKELETON_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		this.playSound(SoundEvents.SKELETON_STEP, 0.15f, 1.0f);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "movement_controller", 4, state -> {
			if (this.isDeadOrDying()) {
				return state.setAndContinue(ANIM_DEATH);
			}
			if (state.isMoving() || this.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4) {
				return state.setAndContinue(ANIM_WALK);
			}
			return state.setAndContinue(ANIM_IDLE);
		}));
		controllers.add(new AnimationController<>(this, "action_controller", 2, state -> PlayState.STOP)
			.triggerableAnim("attack_shoot", ANIM_ATTACK_SHOOT)
			.triggerableAnim("hurt", ANIM_HURT));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}

	/**
	 * Custom ranged kiting &amp; strafing AI keeping 8–15 blocks from targets, stepping back when pressured in melee,
	 * synchronizing GeckoLib {@code attack_shoot} draw timing (~14 ticks = 0.70s) with projectile release.
	 */
	private static final class SoulfireBowStrafeGoal extends Goal {
		private static final int DRAW_LEAD_TICKS = 14; // Matches 0.68s–0.74s release keyframe in animation JSON

		private final SoulfireSkeletonArcherEntity mob;
		private final double speedModifier;
		private final float minRangeSq;
		private final float maxRangeSq;
		private final float engageRangeSq;
		private final int attackIntervalTicks;

		private int seeTime;
		private int strafeTime = -1;
		private boolean strafeClockwise;
		private int attackCooldown = 20;
		private int drawCountdown = -1;

		SoulfireBowStrafeGoal(
			SoulfireSkeletonArcherEntity mob,
			double speedModifier,
			float minRange,
			float maxRange,
			int attackIntervalTicks
		) {
			this.mob = mob;
			this.speedModifier = speedModifier;
			this.minRangeSq = minRange * minRange;
			this.maxRangeSq = maxRange * maxRange;
			this.engageRangeSq = (maxRange + 2.0f) * (maxRange + 2.0f);
			this.attackIntervalTicks = attackIntervalTicks;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = this.mob.getTarget();
			return target != null && target.isAlive();
		}

		@Override
		public boolean canContinueToUse() {
			return this.canUse() || !this.mob.getNavigation().isDone();
		}

		@Override
		public void start() {
			super.start();
			this.mob.setAggressive(true);
			this.strafeClockwise = this.mob.getRandom().nextBoolean();
			this.attackCooldown = Math.min(this.attackCooldown, 18);
			this.drawCountdown = -1;
		}

		@Override
		public void stop() {
			super.stop();
			this.mob.setAggressive(false);
			this.seeTime = 0;
			this.strafeTime = -1;
			this.drawCountdown = -1;
			this.mob.getMoveControl().strafe(0.0f, 0.0f);
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			LivingEntity target = this.mob.getTarget();
			if (target == null || !target.isAlive()) {
				return;
			}

			double distSq = this.mob.distanceToSqr(target.getX(), target.getY(), target.getZ());
			boolean canSee = this.mob.getSensing().hasLineOfSight(target);
			boolean sawPreviously = this.seeTime > 0;
			if (canSee != sawPreviously) {
				this.seeTime = 0;
			}
			this.seeTime = canSee ? (this.seeTime + 1) : (this.seeTime - 1);

			// Range management: keep 8-15 blocks while strafing left/right
			if (distSq <= this.maxRangeSq && this.seeTime >= 10) {
				this.mob.getNavigation().stop();
				this.strafeTime++;
			} else if (distSq > this.maxRangeSq || !canSee) {
				this.mob.getNavigation().moveTo(target, this.speedModifier);
				this.strafeTime = -1;
			}

			if (this.strafeTime >= 22) {
				if (this.mob.getRandom().nextFloat() < 0.35f) {
					this.strafeClockwise = !this.strafeClockwise;
				}
				this.strafeTime = 0;
			}

			if (this.strafeTime > -1) {
				float forward = 0.0f;
				if (distSq < this.minRangeSq) {
					// Too close (< 8 blocks): actively backpedal to evade melee!
					forward = -0.65f;
				} else if (distSq > this.maxRangeSq * 0.85f) {
					// Drift slightly closer when near the 15-block outer limit
					forward = 0.45f;
				}
				float strafe = this.strafeClockwise ? 0.62f : -0.62f;
				this.mob.getMoveControl().strafe(forward, strafe);
				this.mob.lookAt(target, 30.0f, 30.0f);
			} else {
				this.mob.getLookControl().setLookAt(target, 30.0f, 30.0f);
			}

			// Draw animation & Soulfire arrow release cycle
			if (this.drawCountdown >= 0) {
				if (!canSee && this.seeTime < -20) {
					this.drawCountdown = -1;
					return;
				}
				// Soulfire draw charging wisps around the recurve bow
				if (this.drawCountdown % 4 == 0 && this.mob.level() instanceof ServerLevel sl) {
					double yawRad = Math.toRadians(this.mob.getYRot());
					double bx = this.mob.getX() - Math.sin(yawRad) * 0.45;
					double by = this.mob.getY() + 1.32;
					double bz = this.mob.getZ() + Math.cos(yawRad) * 0.45;
					sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, bx, by, bz, 2, 0.12, 0.12, 0.12, 0.01);
				}
				this.drawCountdown--;
				if (this.drawCountdown < 0) {
					this.mob.performRangedAttack(target, 1.0f);
					this.attackCooldown = this.attackIntervalTicks;
				}
			} else {
				if (this.attackCooldown > 0) {
					this.attackCooldown--;
				}
				if (this.attackCooldown <= 0 && canSee && distSq <= this.engageRangeSq) {
					this.mob.triggerAnim("action_controller", "attack_shoot");
					this.drawCountdown = DRAW_LEAD_TICKS;
				}
			}
		}
	}
}


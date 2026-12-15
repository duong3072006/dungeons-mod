package com.chroniclekeeps.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FleeSunGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RestrictSunGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Lính Xương Cổ Mộ ({@code chroniclekeeps:crypt_skeleton_soldier}) — Undead crypt foot-soldier armed with
 * a notched rusty iron short sword and wooden buckler shield.
 *
 * <ul>
 *   <li><b>Attributes:</b> 24.0 HP, 6.0 Armor, 0.22 Move Speed, 4.0 Attack Damage, 20.0 Follow Range.</li>
 *   <li><b>Undead:</b> Tagged in {@code minecraft:undead} &amp; {@code minecraft:skeletons}; burns in direct sunlight.</li>
 *   <li><b>Combat AI:</b> Aggressive {@link MeleeAttackGoal} targeting players, villagers, and iron golems;
 *       when hit by ranged attacks, has a 25% chance to raise its buckler shield for 1 second (20 ticks),
 *       reducing incoming damage by 50%.</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports.</li>
 * </ul>
 */
public class CryptSkeletonSoldierEntity extends Monster implements GeoEntity {
	private static final EntityDataAccessor<Boolean> DATA_BLOCKING =
		SynchedEntityData.defineId(CryptSkeletonSoldierEntity.class, EntityDataSerializers.BOOLEAN);

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.crypt_skeleton_soldier.idle");
	private static final RawAnimation ANIM_WALK =
		RawAnimation.begin().thenLoop("animation.crypt_skeleton_soldier.walk");
	private static final RawAnimation ANIM_BLOCK =
		RawAnimation.begin().thenLoop("animation.crypt_skeleton_soldier.block");
	private static final RawAnimation ANIM_ATTACK =
		RawAnimation.begin().thenPlay("animation.crypt_skeleton_soldier.attack");
	private static final RawAnimation ANIM_HURT =
		RawAnimation.begin().thenPlay("animation.crypt_skeleton_soldier.hurt");
	private static final RawAnimation ANIM_DEATH =
		RawAnimation.begin().thenPlayAndHold("animation.crypt_skeleton_soldier.death");

	private static final int SHIELD_BLOCK_DURATION_TICKS = 20; // 1.0 second
	private static final float RANGED_BLOCK_CHANCE = 0.25f;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private int shieldBlockTicks = 0;

	public CryptSkeletonSoldierEntity(EntityType<? extends Monster> entityType, Level level) {
		super(entityType, level);
		this.xpReward = 7;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 24.0)
			.add(Attributes.ARMOR, 6.0)
			.add(Attributes.MOVEMENT_SPEED, 0.22)
			.add(Attributes.ATTACK_DAMAGE, 4.0)
			.add(Attributes.FOLLOW_RANGE, 20.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_BLOCKING, false);
	}

	public boolean isShieldBlocking() {
		return this.entityData.get(DATA_BLOCKING);
	}

	private void setShieldBlocking(boolean blocking) {
		this.entityData.set(DATA_BLOCKING, blocking);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new RestrictSunGoal(this));
		this.goalSelector.addGoal(2, new FleeSunGoal(this, 1.05));
		this.goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.15, false));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.90));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0f));
		this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
		this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, AbstractVillager.class, true));
		this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, IronGolem.class, true));
	}

	@Override
	public void aiStep() {
		// Undead sunlight burning (ignites in direct daylight when not shielded by an external helmet item)
		if (this.isAlive() && !this.level().isClientSide && this.isSunBurnTick()) {
			if (this.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
				this.igniteForSeconds(8.0f);
			}
		}
		super.aiStep();
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (this.shieldBlockTicks > 0) {
			this.shieldBlockTicks--;
			if (this.shieldBlockTicks == 0) {
				this.setShieldBlocking(false);
			}
		}
	}

	@Override
	public boolean doHurtTarget(Entity target) {
		if (!this.level().isClientSide) {
			this.triggerAnim("action_controller", "attack");
			this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
				SoundEvents.PLAYER_ATTACK_WEAK, SoundSource.HOSTILE, 1.0f, 0.85f);
		}
		boolean hit = super.doHurtTarget(target);
		if (hit && this.level() instanceof ServerLevel sl) {
			double hx = target.getX();
			double hy = target.getY() + target.getBbHeight() * 0.55;
			double hz = target.getZ();
			sl.sendParticles(ParticleTypes.CRIT, hx, hy, hz, 7, 0.30, 0.30, 0.30, 0.10);
			sl.sendParticles(ParticleTypes.SMOKE, hx, hy, hz, 5, 0.25, 0.25, 0.25, 0.04);
		}
		return hit;
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		boolean blockedThisHit = false;
		if (!this.level().isClientSide && this.isAlive() && !source.is(DamageTypeTags.BYPASSES_SHIELD)) {
			boolean isRangedAttack = source.is(DamageTypeTags.IS_PROJECTILE)
				|| (source.getDirectEntity() != null && source.getDirectEntity() != source.getEntity())
				|| (source.getEntity() instanceof LivingEntity attacker && this.distanceToSqr(attacker) > 16.0);

			if (isRangedAttack && this.shieldBlockTicks <= 0 && this.random.nextFloat() < RANGED_BLOCK_CHANCE) {
				this.shieldBlockTicks = SHIELD_BLOCK_DURATION_TICKS;
				this.setShieldBlocking(true);
			}

			if (this.shieldBlockTicks > 0) {
				amount *= 0.5f;
				blockedThisHit = true;
			}
		}

		boolean hurtResult = super.hurt(source, amount);
		if (hurtResult && this.level() instanceof ServerLevel sl) {
			double px = this.getX();
			double py = this.getY() + this.getBbHeight() * 0.58;
			double pz = this.getZ();
			if (blockedThisHit) {
				sl.playSound(null, px, py, pz, SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, 1.0f, 0.90f);
				sl.sendParticles(ParticleTypes.CRIT, px, py, pz, 8, 0.35, 0.35, 0.35, 0.14);
			} else if (this.isAlive()) {
				this.triggerAnim("action_controller", "hurt");
			}
			// Bone dust & rust chips when struck
			sl.sendParticles(ParticleTypes.CRIT, px, py, pz, 5, 0.28, 0.32, 0.28, 0.08);
			sl.sendParticles(ParticleTypes.SMOKE, px, py, pz, 6, 0.25, 0.28, 0.25, 0.03);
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
			if (this.isShieldBlocking()) {
				return state.setAndContinue(ANIM_BLOCK);
			}
			if (state.isMoving() || this.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4) {
				return state.setAndContinue(ANIM_WALK);
			}
			return state.setAndContinue(ANIM_IDLE);
		}));
		controllers.add(new AnimationController<>(this, "action_controller", 2, state -> PlayState.STOP)
			.triggerableAnim("attack", ANIM_ATTACK)
			.triggerableAnim("hurt", ANIM_HURT));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


package com.chroniclekeeps.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.EnumSet;
import java.util.UUID;

/**
 * Shadow Clone summoned by {@link HollowStagEntity}'s {@code Cursed Lantern Howl}
 * ({@code chroniclekeeps:hollow_stag_clone}).
 *
 * <ul>
 *   <li>Fragile glass-cannon hunter ({@code 14.0 HP}, {@code 0.40} speed, {@code 40%} melee damage = {@code 6.4}).</li>
 *   <li>Reuses 100% of {@code hollow_stag.geo.json}, {@code hollow_stag.animation.json}, and emissive eyes/heart/lanterns
 *       rendered as a dark translucent shadow silhouette.</li>
 *   <li>NO ServerBossBar, NO Arena Lock, NO loot/XP drops, and guaranteed auto-dissipation after {@code 140 ticks}
 *       (7.0s) or immediately when its parent {@link HollowStagEntity} dies or is removed.</li>
 * </ul>
 */
public class HollowStagCloneEntity extends Monster implements GeoEntity {
	public static final int MAX_LIFETIME_TICKS = 140; // 7.0 seconds

	private static final EntityDataAccessor<Boolean> DATA_ATTACKING =
		SynchedEntityData.defineId(HollowStagCloneEntity.class, EntityDataSerializers.BOOLEAN);

	private static final DustParticleOptions SHADOW_CRIMSON_DUST =
		new DustParticleOptions(new Vector3f(0.77f, 0.06f, 0.13f), 0.90f);

	private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("animation.hollow_stag.idle");
	private static final RawAnimation ANIM_WALK = RawAnimation.begin().thenLoop("animation.hollow_stag.walk");
	private static final RawAnimation ANIM_CLAW = RawAnimation.begin().thenPlay("animation.hollow_stag.attack_claw");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid = null;
	private int lifeTicks = 0;
	private int attackTicks = 0;
	private int attackCooldown = 0;

	public HollowStagCloneEntity(EntityType<? extends Monster> entityType, Level level) {
		super(entityType, level);
		this.xpReward = 0;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 14.0)
			.add(Attributes.ATTACK_DAMAGE, 6.4) // 40% of HollowStagEntity's 16.0 melee attack
			.add(Attributes.MOVEMENT_SPEED, 0.40) // ~33% faster than parent boss for Blindness ambush pressure
			.add(Attributes.FOLLOW_RANGE, 36.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.25)
			.add(Attributes.STEP_HEIGHT, 1.25);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ATTACKING, false);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new CloneHuntGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0f));

		this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	public void setOwner(@Nullable HollowStagEntity owner) {
		this.ownerUuid = owner != null ? owner.getUUID() : null;
	}

	@Nullable
	public UUID getOwnerUuid() {
		return this.ownerUuid;
	}

	public int getLifeTicks() {
		return this.lifeTicks;
	}

	@Override
	public int getMaxHeadYRot() {
		return BaseDungeonBossEntity.MAX_HEAD_YAW_DEG;
	}

	@Override
	public int getMaxHeadXRot() {
		return BaseDungeonBossEntity.MAX_HEAD_PITCH_DEG;
	}

	@Override
	public boolean shouldDropExperience() {
		return false;
	}

	@Override
	protected boolean shouldDropLoot() {
		return false;
	}

	@Override
	public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide && this.isAlive()) {
			spawnClientShadowSmoke();
		}
	}

	private void spawnClientShadowSmoke() {
		for (int i = 0; i < 2; i++) {
			double px = this.getX() + (this.random.nextDouble() - 0.5) * 1.5;
			double py = this.getY() + 0.5 + this.random.nextDouble() * 3.1;
			double pz = this.getZ() + (this.random.nextDouble() - 0.5) * 1.5;
			this.level().addParticle(
				ParticleTypes.SMOKE,
				px, py, pz,
				(this.random.nextDouble() - 0.5) * 0.02,
				0.03 + this.random.nextDouble() * 0.03,
				(this.random.nextDouble() - 0.5) * 0.02
			);
		}
		if (this.tickCount % 3 == 0) {
			this.level().addParticle(
				SHADOW_CRIMSON_DUST,
				this.getX() + (this.random.nextDouble() - 0.5) * 1.2,
				this.getY() + 2.4 + (this.random.nextDouble() - 0.5) * 0.8,
				this.getZ() + (this.random.nextDouble() - 0.5) * 1.2,
				0.0, 0.02, 0.0
			);
		}
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (!(this.level() instanceof ServerLevel sl) || !this.isAlive()) {
			return;
		}

		this.lifeTicks++;
		if (this.attackCooldown > 0) {
			this.attackCooldown--;
		}

		// Auto-dissipate after 7.0 seconds (140 ticks)
		if (this.lifeTicks >= MAX_LIFETIME_TICKS) {
			dissipateInShadow(sl);
			return;
		}

		// Auto-dissipate immediately if parent HollowStagEntity dies, is removed, or vanishes
		if (this.ownerUuid != null) {
			Entity owner = sl.getEntity(this.ownerUuid);
			if (!(owner instanceof HollowStagEntity stag) || !stag.isAlive() || stag.isRemoved()) {
				dissipateInShadow(sl);
				return;
			}
		}

		// Tick active claw slash
		if (this.entityData.get(DATA_ATTACKING)) {
			this.attackTicks++;
			if (this.attackTicks == 10) {
				performCloneClawHit(sl);
			}
			if (this.attackTicks >= 20) {
				this.entityData.set(DATA_ATTACKING, false);
				this.attackTicks = 0;
			}
		}
	}

	public void dissipateInShadow(ServerLevel sl) {
		sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.9, this.getZ(), 22, 0.75, 1.1, 0.75, 0.04);
		sl.sendParticles(SHADOW_CRIMSON_DUST, this.getX(), this.getY() + 2.0, this.getZ(), 18, 0.7, 1.0, 0.7, 0.06);
		sl.playSound(null, this.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), this.getSoundSource(), 0.9f, 0.65f);
		this.discard();
	}

	@Override
	public void die(DamageSource source) {
		if (this.level() instanceof ServerLevel sl) {
			sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.9, this.getZ(), 26, 0.8, 1.1, 0.8, 0.05);
			sl.sendParticles(SHADOW_CRIMSON_DUST, this.getX(), this.getY() + 2.0, this.getZ(), 20, 0.8, 1.0, 0.8, 0.07);
			sl.playSound(null, this.blockPosition(), SoundEvents.GLASS_BREAK, this.getSoundSource(), 0.75f, 0.55f);
		}
		super.die(source);
		this.discard();
	}

	private void startClawAttack() {
		this.entityData.set(DATA_ATTACKING, true);
		this.attackTicks = 0;
		this.attackCooldown = 24;
		this.triggerAnim("action_controller", "attack_claw");
	}

	private void performCloneClawHit(ServerLevel sl) {
		LivingEntity target = this.getTarget();
		if (target == null || !target.isAlive() || target.isSpectator()) {
			return;
		}
		if (target instanceof HollowStagEntity || target instanceof HollowStagCloneEntity) {
			return;
		}
		if (this.distanceToSqr(target) <= 4.0 * 4.0) {
			float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
			if (target.hurt(this.damageSources().mobAttack(this), dmg)) {
				Vec3 push = target.position().subtract(this.position());
				Vec3 flat = new Vec3(push.x, 0.0, push.z);
				if (flat.lengthSqr() > 1e-4) {
					flat = flat.normalize();
					target.push(flat.x * 0.45, 0.16, flat.z * 0.45);
				}
			}
			sl.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_ATTACK, this.getSoundSource(), 0.85f, 1.05f);
			sl.sendParticles(SHADOW_CRIMSON_DUST, target.getX(), target.getY() + 1.1, target.getZ(), 10, 0.35, 0.35, 0.35, 0.04);
		}
	}

	private static final class CloneHuntGoal extends Goal {
		private final HollowStagCloneEntity clone;
		private int repathTicks = 0;

		private CloneHuntGoal(HollowStagCloneEntity clone) {
			this.clone = clone;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = this.clone.getTarget();
			return target != null && target.isAlive() && !target.isSpectator();
		}

		@Override
		public boolean canContinueToUse() {
			return canUse();
		}

		@Override
		public void tick() {
			LivingEntity target = this.clone.getTarget();
			if (target == null || !target.isAlive()) {
				return;
			}
			this.clone.getLookControl().setLookAt(target, 35.0f, 35.0f);

			if (!this.clone.entityData.get(DATA_ATTACKING)
				&& this.clone.attackCooldown <= 0
				&& this.clone.distanceToSqr(target) <= 3.7 * 3.7) {
				this.clone.startClawAttack();
			}

			if (--this.repathTicks <= 0) {
				this.repathTicks = 5;
				this.clone.getNavigation().moveTo(target, 1.12);
			}
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.WARDEN_HEARTBEAT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.PHANTOM_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.SOUL_ESCAPE.value();
	}

	@Override
	public float getVoicePitch() {
		return 0.72f;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "move_controller", 3, state -> {
			if (this.entityData.get(DATA_ATTACKING)) {
				return PlayState.STOP;
			}
			if (state.isMoving()) {
				return state.setAndContinue(ANIM_WALK);
			}
			return state.setAndContinue(ANIM_IDLE);
		}));

		controllers.add(new AnimationController<>(this, "action_controller", 2, state -> PlayState.STOP)
			.triggerableAnim("attack_claw", ANIM_CLAW));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putInt("LifeTicks", this.lifeTicks);
		if (this.ownerUuid != null) {
			tag.putUUID("OwnerUuid", this.ownerUuid);
		}
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.lifeTicks = tag.getInt("LifeTicks");
		this.ownerUuid = tag.hasUUID("OwnerUuid") ? tag.getUUID("OwnerUuid") : null;
	}
}


package com.chroniclekeeps.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.UUID;

/**
 * Miniature hovering 3-headed Wither minion ("Wither Con") summoned by WytherBossEntity.
 *
 * - Agile zero-gravity hovering AI that strafes and fires non-griefing WytherSkullEntity projectiles
 * - Never breaks blocks, never harms its summoner WytherBossEntity or sibling MiniWytherEntity minions
 * - Automatically decays cleanly after its summon duration or shortly after its summoner dies
 */
public class MiniWytherEntity extends Monster {
	private final BlockPos.MutableBlockPos scanCursor = new BlockPos.MutableBlockPos();
	private double cachedFloorY = Double.NaN;
	private double cachedCeilingY = Double.NaN;
	private boolean hasCachedSurface = false;
	private UUID ownerUuid;
	private boolean hasLimitedLife;
	private int limitedLifeTicks;

	public MiniWytherEntity(EntityType<? extends Monster> entityType, Level level) {
		super(entityType, level);
		this.xpReward = 8;
		this.moveControl = new FlyingMoveControl(this, 24, true);
		this.setNoGravity(true);
		this.setPathfindingMalus(PathType.DANGER_FIRE, -1.0f);
		this.setPathfindingMalus(PathType.WATER, -1.0f);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 26.0)
			.add(Attributes.ATTACK_DAMAGE, 5.0)
			.add(Attributes.ARMOR, 2.0)
			.add(Attributes.MOVEMENT_SPEED, 0.28)
			.add(Attributes.FLYING_SPEED, 0.42)
			.add(Attributes.FOLLOW_RANGE, 32.0);
	}

	public void setSummonedBy(WytherBossEntity owner, int lifeTicks) {
		this.ownerUuid = owner.getUUID();
		this.hasLimitedLife = true;
		this.limitedLifeTicks = lifeTicks;
	}

	@Override
	protected PathNavigation createNavigation(Level level) {
		FlyingPathNavigation nav = new FlyingPathNavigation(this, level);
		nav.setCanOpenDoors(false);
		nav.setCanFloat(true);
		nav.setCanPassDoors(true);
		return nav;
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(1, new MiniWytherCombatGoal(this));
		this.goalSelector.addGoal(5, new MiniWytherHoverGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				LivingEntity attacker = MiniWytherEntity.this.getLastHurtByMob();
				if (attacker instanceof WytherBossEntity || attacker instanceof MiniWytherEntity) {
					return false;
				}
				return super.canUse();
			}
		});
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	public void travel(Vec3 travelVector) {
		if (this.isControlledByLocalInstance()) {
			if (this.isInWater()) {
				this.moveRelative(0.02f, travelVector);
				this.move(MoverType.SELF, this.getDeltaMovement());
				this.setDeltaMovement(this.getDeltaMovement().scale(0.8));
			} else if (this.isInLava()) {
				this.moveRelative(0.02f, travelVector);
				this.move(MoverType.SELF, this.getDeltaMovement());
				this.setDeltaMovement(this.getDeltaMovement().scale(0.5));
			} else {
				float friction = 0.91f;
				if (this.onGround()) {
					friction = this.level().getBlockState(this.getBlockPosBelowThatAffectsMyMovement())
						.getBlock().getFriction() * 0.91f;
				}
				float speedFactor = 0.16277137f / (friction * friction * friction);
				this.moveRelative(this.onGround() ? 0.1f * speedFactor : 0.085f, travelVector);
				this.move(MoverType.SELF, this.getDeltaMovement());
				this.setDeltaMovement(this.getDeltaMovement().scale(friction));
			}
		}
		this.calculateEntityAnimation(false);
	}

	@Override
	public boolean onClimbable() {
		return false;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}

	@Override
	public void aiStep() {
		if (!this.isNoGravity()) {
			this.setNoGravity(true);
		}
		super.aiStep();

		if (this.level().isClientSide) {
			if (this.random.nextInt(2) == 0) {
				double px = this.getX() + (this.random.nextDouble() - 0.5) * 0.65;
				double py = this.getY() + 0.25 + this.random.nextDouble() * 0.9;
				double pz = this.getZ() + (this.random.nextDouble() - 0.5) * 0.65;
				this.level().addParticle(ParticleTypes.SMOKE, px, py, pz, 0.0, -0.015, 0.0);
			}
		} else {
			this.maintainHoverAltitude();

			// Clean summon lifecycle: decay when lifespan ends or shortly after owner boss dies
			if (this.hasLimitedLife) {
				if (this.ownerUuid != null && this.tickCount % 20 == 0 && this.level() instanceof ServerLevel serverLevel) {
					Entity owner = serverLevel.getEntity(this.ownerUuid);
					if (owner == null || !owner.isAlive()) {
						this.limitedLifeTicks = Math.min(this.limitedLifeTicks, 20);
					}
				}
				if (--this.limitedLifeTicks <= 0) {
					if (this.level() instanceof ServerLevel serverLevel) {
						serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 0.6, this.getZ(), 10, 0.35, 0.35, 0.35, 0.03);
					}
					this.discard();
				}
			}
		}
	}

	private void maintainHoverAltitude() {
		if (!this.hasCachedSurface || ((this.tickCount + this.getId()) & 3) == 0) {
			this.cachedFloorY = this.findSurfaceBelow(8);
			this.cachedCeilingY = this.findCeilingAbove(5);
			this.hasCachedSurface = true;
		}
		double floorY = this.cachedFloorY;
		double ceilingY = this.cachedCeilingY;

		LivingEntity target = this.getTarget();
		double desiredY;
		if (target != null && target.isAlive()) {
			double targetY = target.getY() + 1.45 + Mth.sin((this.tickCount + this.getId() * 7) * 0.11f) * 0.35;
			desiredY = Double.isNaN(floorY) ? targetY : Mth.clamp(targetY, floorY + 1.05, floorY + 3.0);
		} else {
			double bob = Mth.sin((this.tickCount + this.getId() * 7) * 0.09f) * 0.22;
			desiredY = Double.isNaN(floorY) ? this.getY() : floorY + 1.35 + bob;
		}

		if (!Double.isNaN(ceilingY)) {
			double maxY = ceilingY - this.getBbHeight() - 0.35;
			if (desiredY > maxY) {
				desiredY = Math.max(Double.isNaN(floorY) ? maxY : floorY + 0.4, maxY);
			}
		}

		double dy = desiredY - this.getY();
		Vec3 vel = this.getDeltaMovement();
		double targetVy = Mth.clamp(dy * 0.15, -0.10, 0.14);
		this.setDeltaMovement(vel.x, Mth.lerp(0.3, vel.y, targetVy), vel.z);
	}

	double findSurfaceBelow(int maxDepth) {
		this.scanCursor.set(this.getBlockX(), Mth.floor(this.getY()), this.getBlockZ());
		for (int i = 0; i <= maxDepth; i++) {
			BlockState state = this.level().getBlockState(this.scanCursor);
			if (!state.isAir() && (!state.getCollisionShape(this.level(), this.scanCursor).isEmpty() || !state.getFluidState().isEmpty())) {
				return this.scanCursor.getY() + 1.0;
			}
			this.scanCursor.move(0, -1, 0);
		}
		return Double.NaN;
	}

	private double findCeilingAbove(int maxHeight) {
		int startY = Mth.floor(this.getY() + this.getBbHeight());
		this.scanCursor.set(this.getBlockX(), startY, this.getBlockZ());
		for (int i = 0; i <= maxHeight; i++) {
			BlockState state = this.level().getBlockState(this.scanCursor);
			if (!state.isAir() && !state.getCollisionShape(this.level(), this.scanCursor).isEmpty()) {
				return this.scanCursor.getY();
			}
			this.scanCursor.move(0, 1, 0);
		}
		return Double.NaN;
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		Entity attacker = source.getEntity();
		if (attacker instanceof WytherBossEntity || attacker instanceof MiniWytherEntity) {
			return false;
		}
		return super.hurt(source, amount);
	}

	@Override
	public boolean canBeAffected(MobEffectInstance effect) {
		if (effect.getEffect() == MobEffects.WITHER || effect.getEffect() == MobEffects.POISON) {
			return false;
		}
		return super.canBeAffected(effect);
	}

	@Override
	public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		if (this.ownerUuid != null) {
			tag.putUUID("Owner", this.ownerUuid);
		}
		tag.putBoolean("LimitedLife", this.hasLimitedLife);
		tag.putInt("LifeTicks", this.limitedLifeTicks);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.setNoGravity(true);
		if (tag.hasUUID("Owner")) {
			this.ownerUuid = tag.getUUID("Owner");
		}
		this.hasLimitedLife = tag.getBoolean("LimitedLife");
		this.limitedLifeTicks = tag.getInt("LifeTicks");
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.WITHER_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.WITHER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.WITHER_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 1.50f + (this.random.nextFloat() - 0.5f) * 0.18f;
	}

	@Override
	protected float getSoundVolume() {
		return 0.55f;
	}

	void fireMiniSkull(LivingEntity target) {
		this.playSound(SoundEvents.WITHER_SHOOT, 0.65f, 1.45f);
		double ox = this.getX();
		double oy = this.getY() + 0.95;
		double oz = this.getZ();
		double dx = target.getX() - ox + (this.random.nextDouble() - 0.5) * 0.45;
		double dy = (target.getY() + target.getBbHeight() * 0.5) - oy;
		double dz = target.getZ() - oz + (this.random.nextDouble() - 0.5) * 0.45;
		Vec3 dir = new Vec3(dx, dy, dz).normalize();
		// Non-griefing WytherSkullEntity (ExplosionInteraction.NONE, zero block destruction!)
		WytherSkullEntity skull = new WytherSkullEntity(this.level(), this, ox, oy, oz, dir, 4.5f, 80, 0.65f);
		skull.setDangerous(false);
		this.level().addFreshEntity(skull);
	}

	private static final class MiniWytherHoverGoal extends Goal {
		private final MiniWytherEntity mini;
		private int nextMoveTick;

		MiniWytherHoverGoal(MiniWytherEntity mini) {
			this.mini = mini;
			this.setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			return this.mini.getTarget() == null
				&& this.mini.getNavigation().isDone()
				&& this.mini.tickCount >= this.nextMoveTick
				&& this.mini.random.nextInt(24) == 0;
		}

		@Override
		public boolean canContinueToUse() {
			return this.mini.getTarget() == null && !this.mini.getNavigation().isDone();
		}

		@Override
		public void start() {
			this.nextMoveTick = this.mini.tickCount + 35 + this.mini.random.nextInt(40);
			double tx = this.mini.getX() + (this.mini.random.nextDouble() - 0.5) * 8.0;
			double tz = this.mini.getZ() + (this.mini.random.nextDouble() - 0.5) * 8.0;
			double floorY = this.mini.findSurfaceBelow(8);
			double ty = Double.isNaN(floorY) ? this.mini.getY() : floorY + 1.2 + this.mini.random.nextDouble() * 1.1;
			BlockPos pos = BlockPos.containing(tx, ty, tz);
			if (this.mini.level().isEmptyBlock(pos)) {
				this.mini.getNavigation().moveTo(tx, ty, tz, 0.85);
			}
		}
	}

	private static final class MiniWytherCombatGoal extends Goal {
		private final MiniWytherEntity mini;
		private int shootCooldown;
		private int biteCooldown;
		private int repathCooldown;
		private float orbitAngle;

		MiniWytherCombatGoal(MiniWytherEntity mini) {
			this.mini = mini;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = this.mini.getTarget();
			return target != null && target.isAlive();
		}

		@Override
		public void start() {
			this.shootCooldown = 25 + this.mini.random.nextInt(20);
			this.biteCooldown = 12;
			this.repathCooldown = 0;
			this.orbitAngle = this.mini.random.nextFloat() * Mth.TWO_PI;
		}

		@Override
		public void tick() {
			LivingEntity target = this.mini.getTarget();
			if (target == null) {
				return;
			}
			this.mini.getLookControl().setLookAt(target, 35.0f, 35.0f);

			double distSq = this.mini.distanceToSqr(target);
			boolean hasLos = this.mini.hasLineOfSight(target);
			this.orbitAngle += 0.055f * (this.mini.getId() % 2 == 0 ? 1.0f : -1.0f);

			double desiredX = target.getX() + Math.cos(this.orbitAngle) * 5.0;
			double desiredZ = target.getZ() + Math.sin(this.orbitAngle) * 5.0;
			double desiredY = target.getY() + 1.5;

			if (this.repathCooldown > 0) this.repathCooldown--;
			if (hasLos && distSq <= 225.0) {
				// Direct lightweight orbital steering when unobstructed (avoids 20Hz 3D A* pathfinding!)
				this.mini.getNavigation().stop();
				this.mini.getMoveControl().setWantedPosition(desiredX, desiredY, desiredZ, 1.05);
			} else if (this.repathCooldown <= 0) {
				this.mini.getNavigation().moveTo(desiredX, desiredY, desiredZ, 1.05);
				this.repathCooldown = 10;
			}

			if (this.shootCooldown > 0) this.shootCooldown--;
			if (this.biteCooldown > 0) this.biteCooldown--;

			// Close-range spectral bite
			if (distSq <= 6.25 && this.biteCooldown <= 0) {
				if (target.hurt(this.mini.damageSources().mobAttack(this.mini), 5.0f)) {
					target.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0));
				}
				this.biteCooldown = 28;
				return;
			}

			// Ranged non-griefing Wither Skull shot
			if (distSq >= 9.0 && distSq <= 484.0 && this.shootCooldown <= 0 && hasLos) {
				this.mini.fireMiniSkull(target);
				this.shootCooldown = 46 + this.mini.random.nextInt(20);
			}
		}
	}
}


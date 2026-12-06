package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * Wyther Evolution Stage 2 — Sovereign Hovering Boss of the Gothic Taiga Castle Upper Arena.
 *
 * True levitating four-armed skeletal wither entity featuring:
 * - Zero-gravity 3D hovering navigation (floats ~1.1-1.6 blocks above terrain/floors, respects ceilings)
 * - Phase 1: Sweeping 4-arm claw rend (melee) + twin non-griefing shoulder-skull Wither volleys.
 * - Phase 2 (<50% HP): Enraged aura, 50% projectile resistance, triple Wither volleys, and Dark Shockwave Nova.
 * - Server-synced attack animation state driving WytherBossModel.
 */
public class WytherBossEntity extends BaseDungeonBossEntity {
	public static final int ATTACK_NONE = 0;
	public static final int ATTACK_CLAW_SLASH = 1;
	public static final int ATTACK_SKULL_VOLLEY = 2;
	public static final int ATTACK_NOVA = 3;
	public static final int ATTACK_SUMMON = 4;

	public static final int ATTACK_DURATION_TICKS = 22;
	public static final int ATTACK_SUMMON_TICKS = 30;

	private static final EntityDataAccessor<Integer> DATA_ATTACK_TICKS =
		SynchedEntityData.defineId(WytherBossEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ATTACK_TYPE =
		SynchedEntityData.defineId(WytherBossEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_PHASE_TWO =
		SynchedEntityData.defineId(WytherBossEntity.class, EntityDataSerializers.BOOLEAN);

	private static final double[][] FOOTPRINT_OFFSETS = {
		{ 0.0, 0.0 }, { 0.85, 0.85 }, { -0.85, 0.85 }, { 0.85, -0.85 }, { -0.85, -0.85 }
	};

	private final BlockPos.MutableBlockPos scanCursor = new BlockPos.MutableBlockPos();
	private double cachedFloorY = Double.NaN;
	private double cachedCeilingY = Double.NaN;
	private boolean hasCachedSurface = false;

	public WytherBossEntity(EntityType<? extends Monster> entityType, Level level) {
		super(entityType, level, entityType.getDescription(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.NOTCHED_10, true);
		this.xpReward = 250;
		this.moveControl = new FlyingMoveControl(this, 20, true);
		this.setNoGravity(true);
		this.setPathfindingMalus(PathType.DANGER_FIRE, -1.0f);
		this.setPathfindingMalus(PathType.WATER, -1.0f);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 300.0)
			.add(Attributes.ATTACK_DAMAGE, 12.0)
			.add(Attributes.ARMOR, 8.0)
			.add(Attributes.ARMOR_TOUGHNESS, 4.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.85)
			.add(Attributes.MOVEMENT_SPEED, 0.30)
			.add(Attributes.FLYING_SPEED, 0.36)
			.add(Attributes.FOLLOW_RANGE, 40.0);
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
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ATTACK_TICKS, 0);
		builder.define(DATA_ATTACK_TYPE, ATTACK_NONE);
		builder.define(DATA_PHASE_TWO, false);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(1, new WytherCombatGoal(this));
		this.goalSelector.addGoal(5, new WytherHoverWanderGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				LivingEntity attacker = WytherBossEntity.this.getLastHurtByMob();
				if (attacker instanceof MiniWytherEntity) {
					return false;
				}
				return super.canUse();
			}
		});
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	public int getAttackTicks() {
		return this.entityData.get(DATA_ATTACK_TICKS);
	}

	public int getAttackType() {
		return this.entityData.get(DATA_ATTACK_TYPE);
	}

	public boolean isPhaseTwo() {
		return this.entityData.get(DATA_PHASE_TWO);
	}

	public void triggerAttackAnimation(int attackType, int durationTicks) {
		this.entityData.set(DATA_ATTACK_TYPE, attackType);
		this.entityData.set(DATA_ATTACK_TICKS, durationTicks);
	}

	@Override
	public void setCustomName(Component name) {
		super.setCustomName(name);
		this.bossBar.setName(this.getDisplayName());
	}

	/**
	 * True 3D levitating movement (matching vanilla FlyingMob) so the boss glides smoothly
	 * through the air instead of walking on the ground.
	 */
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
		// Floating spectral entity produces no footsteps
	}

	@Override
	public void aiStep() {
		// Ensure zero-gravity persists across chunk reloads / NBT restores
		if (!this.isNoGravity()) {
			this.setNoGravity(true);
		}
		super.aiStep();

		if (this.level().isClientSide) {
			// Subtle smoky wisps beneath the hovering tail & torso to accentuate levitation
			if (this.random.nextInt(this.isPhaseTwo() ? 1 : 2) == 0) {
				double px = this.getX() + (this.random.nextDouble() - 0.5) * 1.4;
				double py = this.getY() + 0.3 + this.random.nextDouble() * 2.5;
				double pz = this.getZ() + (this.random.nextDouble() - 0.5) * 1.4;
				this.level().addParticle(ParticleTypes.SMOKE, px, py, pz, 0.0, -0.02, 0.0);
			}
			if (this.isPhaseTwo() && this.random.nextInt(2) == 0) {
				double px = this.getX() + (this.random.nextDouble() - 0.5) * 2.0;
				double py = this.getY() + 0.8 + this.random.nextDouble() * 2.4;
				double pz = this.getZ() + (this.random.nextDouble() - 0.5) * 2.0;
				this.level().addParticle(ParticleTypes.DRAGON_BREATH, px, py, pz, 0.0, 0.015, 0.0);
			}
		} else {
			this.maintainHoverAltitude();

			int ticks = this.getAttackTicks();
			if (ticks > 0) {
				this.entityData.set(DATA_ATTACK_TICKS, ticks - 1);
				if (ticks - 1 == 0) {
					this.entityData.set(DATA_ATTACK_TYPE, ATTACK_NONE);
				}
			}

			// Enter Phase 2 at 50% HP with roar, dark shockwave & bonus Mini-Wither reinforcements
			if (!this.isPhaseTwo() && this.getHealth() <= this.getMaxHealth() * 0.5f) {
				this.entityData.set(DATA_PHASE_TWO, true);
				this.bossBar.setColor(BossEvent.BossBarColor.PINK);
				this.playSound(SoundEvents.WITHER_SPAWN, 1.4f, 0.8f);
				this.performDarkNova();
				this.performSummonMiniWythers(this.getTarget());
			}

			// Slow passive regeneration in Phase 2 (1 HP every 3 seconds)
			if (this.isPhaseTwo() && this.tickCount % 60 == 0 && this.isAlive()) {
				this.heal(1.0f);
			}
		}
	}

	/**
	 * Smoothly stabilizes hover height ~1.1-1.5 blocks above terrain/floors (clamped below ceilings).
	 * Throttles 5-point collision scans to every 4 ticks (cached) with zero per-tick allocations.
	 */
	private void maintainHoverAltitude() {
		if (!this.hasCachedSurface || ((this.tickCount + this.getId()) & 3) == 0) {
			this.cachedFloorY = this.findSurfaceBelow(10);
			this.cachedCeilingY = this.findCeilingAbove(6);
			this.hasCachedSurface = true;
		}
		double floorY = this.cachedFloorY;
		double ceilingY = this.cachedCeilingY;

		double desiredY;
		LivingEntity target = this.getTarget();
		if (target != null && target.isAlive()) {
			double targetHoverY = target.getY() + 1.10;
			desiredY = Double.isNaN(floorY)
				? targetHoverY
				: Mth.clamp(targetHoverY, floorY + 1.15, floorY + 2.50);
		} else {
			double idleBob = Mth.sin(this.tickCount * 0.065f) * 0.18;
			desiredY = Double.isNaN(floorY)
				? this.getY()
				: floorY + 1.35 + idleBob;
		}

		// Respect ceilings so the crown never clips into roofs or chandeliers
		if (!Double.isNaN(ceilingY)) {
			double maxAllowedY = ceilingY - this.getBbHeight() - 0.45;
			if (desiredY > maxAllowedY) {
				desiredY = Math.max(Double.isNaN(floorY) ? maxAllowedY : floorY + 0.4, maxAllowedY);
			}
		}

		double dy = desiredY - this.getY();
		Vec3 vel = this.getDeltaMovement();
		double targetVy = Mth.clamp(dy * 0.14, -0.10, 0.14);
		double smoothedVy = Mth.lerp(0.28, vel.y, targetVy);
		this.setDeltaMovement(vel.x, smoothedVy, vel.z);
	}

	/**
	 * Scans downward across a 5-point footprint (center + 4 corners) reusing a single MutableBlockPos
	 * so hovering claws never clip into slopes or 1-block hills with zero per-tick GC allocations.
	 */
	double findSurfaceBelow(int maxDepth) {
		double highest = Double.NaN;
		int baseY = Mth.floor(this.getY());
		for (double[] off : FOOTPRINT_OFFSETS) {
			int bx = Mth.floor(this.getX() + off[0]);
			int bz = Mth.floor(this.getZ() + off[1]);
			this.scanCursor.set(bx, baseY, bz);
			for (int i = 0; i <= maxDepth; i++) {
				BlockState state = this.level().getBlockState(this.scanCursor);
				if (!state.isAir() && (!state.getCollisionShape(this.level(), this.scanCursor).isEmpty() || !state.getFluidState().isEmpty())) {
					double topY = this.scanCursor.getY() + 1.0;
					if (Double.isNaN(highest) || topY > highest) {
						highest = topY;
					}
					break;
				}
				this.scanCursor.move(0, -1, 0);
			}
		}
		return highest;
	}

	/**
	 * Scans upward from entity top to locate the underside Y of the nearest solid ceiling block.
	 */
	double findCeilingAbove(int maxHeight) {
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
		if (attacker instanceof MiniWytherEntity) {
			return false;
		}
		if (this.isPhaseTwo() && source.is(DamageTypeTags.IS_PROJECTILE)) {
			amount *= 0.5f;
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
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return false;
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.setNoGravity(true);
		if (this.hasCustomName()) {
			this.bossBar.setName(this.getDisplayName());
		}
		if (tag.contains("PhaseTwo")) {
			boolean p2 = tag.getBoolean("PhaseTwo");
			this.entityData.set(DATA_PHASE_TWO, p2);
			if (p2) {
				this.bossBar.setColor(BossEvent.BossBarColor.PINK);
			}
		}
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean("PhaseTwo", this.isPhaseTwo());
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
		return 0.72f + (this.random.nextFloat() - 0.5f) * 0.12f;
	}

	/**
	 * Launches 100% zero-block-breaking WytherSkullEntity projectiles from left/right armored shoulder skulls
	 * (and central head in Phase 2).
	 */
	void fireShoulderSkullVolley(LivingEntity target) {
		this.triggerAttackAnimation(ATTACK_SKULL_VOLLEY, ATTACK_DURATION_TICKS);
		this.playSound(SoundEvents.WITHER_SHOOT, 1.2f, 0.85f);

		float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		double sideX = Math.cos(yawRad) * 0.95;
		double sideZ = Math.sin(yawRad) * 0.95;

		boolean phase2 = this.isPhaseTwo();
		float dmg = phase2 ? 9.0f : 7.0f;
		int witherTicks = phase2 ? 160 : 120;

		double[][] origins = phase2
			? new double[][] {
				{ this.getX() + sideX, this.getY() + 2.55, this.getZ() + sideZ },
				{ this.getX() - sideX, this.getY() + 2.55, this.getZ() - sideZ },
				{ this.getX(), this.getY() + 3.05, this.getZ() }
			}
			: new double[][] {
				{ this.getX() + sideX, this.getY() + 2.55, this.getZ() + sideZ },
				{ this.getX() - sideX, this.getY() + 2.55, this.getZ() - sideZ }
			};

		for (int i = 0; i < origins.length; i++) {
			double[] orig = origins[i];
			double dx = target.getX() - orig[0] + (this.random.nextDouble() - 0.5) * 0.55;
			double dy = (target.getY() + target.getBbHeight() * 0.5) - orig[1];
			double dz = target.getZ() - orig[2] + (this.random.nextDouble() - 0.5) * 0.55;
			Vec3 dir = new Vec3(dx, dy, dz).normalize();
			WytherSkullEntity skull = new WytherSkullEntity(
				this.level(), this, orig[0], orig[1], orig[2], dir, dmg, witherTicks, 1.0f
			);
			// Phase 2 central skull gets glowing blue charge visually while STILL breaking zero blocks!
			skull.setDangerous(phase2 && i == 2);
			this.level().addFreshEntity(skull);
		}
	}

	/**
	 * Counts active Mini-Wither minions around the boss so summon waves stay balanced and lag-free.
	 */
	int countNearbyMiniWythers() {
		AABB box = this.getBoundingBox().inflate(32.0, 16.0, 32.0);
		return this.level().getEntitiesOfClass(MiniWytherEntity.class, box, Entity::isAlive).size();
	}

	/**
	 * Summons 2 (Phase 1) or 3 (Phase 2) hovering 3-headed Mini-Withers ("Wither Con") around the boss to fight.
	 */
	boolean performSummonMiniWythers(LivingEntity target) {
		int maxMinions = this.isPhaseTwo() ? 4 : 3;
		int existing = this.countNearbyMiniWythers();
		if (existing >= maxMinions) {
			return false;
		}

		int toSpawn = Math.min(this.isPhaseTwo() ? 3 : 2, maxMinions - existing);
		this.triggerAttackAnimation(ATTACK_SUMMON, ATTACK_SUMMON_TICKS);
		this.playSound(SoundEvents.EVOKER_PREPARE_SUMMON, 1.35f, 0.72f);
		this.playSound(SoundEvents.WITHER_AMBIENT, 1.1f, 1.25f);

		int spawned = 0;
		for (int i = 0; i < toSpawn; i++) {
			double baseAngle = (Mth.TWO_PI * i / toSpawn) + this.random.nextDouble() * 0.6;
			double sx = this.getX();
			double sy = this.getY() + 1.4;
			double sz = this.getZ();

			// Pick an open mid-air spot in a ring around the boss so minions never spawn inside arena walls/pillars
			for (int attempt = 0; attempt < 6; attempt++) {
				double angle = baseAngle + attempt * 0.85;
				double radius = 2.1 + this.random.nextDouble() * 1.1;
				double cx = this.getX() + Math.cos(angle) * radius;
				double cy = this.getY() + 1.1 + this.random.nextDouble() * 0.9;
				double cz = this.getZ() + Math.sin(angle) * radius;
				BlockPos check = BlockPos.containing(cx, cy, cz);
				if (this.level().isEmptyBlock(check) && this.level().isEmptyBlock(check.above())) {
					sx = cx;
					sy = cy;
					sz = cz;
					break;
				}
			}

			MiniWytherEntity mini = ModEntities.MINI_WYTHER.create(this.level());
			if (mini != null) {
				mini.moveTo(sx, sy, sz, this.getYRot(), 0.0f);
				mini.setSummonedBy(this, 900); // 45s lifespan, also decays if boss dies
				if (target != null && target.isAlive()) {
					mini.setTarget(target);
				}
				this.level().addFreshEntity(mini);
				spawned++;

				if (this.level() instanceof ServerLevel serverLevel) {
					serverLevel.sendParticles(ParticleTypes.DRAGON_BREATH, sx, sy + 0.6, sz, 18, 0.45, 0.45, 0.45, 0.04);
					serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, sx, sy + 0.6, sz, 10, 0.35, 0.35, 0.35, 0.03);
				}
			}
		}

		if (spawned > 0 && this.level() instanceof ServerLevel serverLevel) {
			serverLevel.sendParticles(
				ParticleTypes.DRAGON_BREATH,
				this.getX(), this.getY() + 2.0, this.getZ(),
				28, 1.2, 0.8, 1.2, 0.05
			);
		}
		return spawned > 0;
	}

	/**
	 * Wide 4-arm skeletal claw rend hitting target and nearby challengers below/around the hovering boss.
	 */
	void performClawRend(LivingEntity target) {
		this.triggerAttackAnimation(ATTACK_CLAW_SLASH, ATTACK_DURATION_TICKS);
		this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.3f, 0.65f);
		this.playSound(SoundEvents.WITHER_HURT, 0.9f, 0.7f);

		float dmg = this.isPhaseTwo() ? 15.0f : 12.0f;
		AABB sweepBox = this.getBoundingBox().inflate(2.4, 1.5, 2.4);
		List<LivingEntity> victims = this.level().getEntitiesOfClass(LivingEntity.class, sweepBox,
			e -> e != this && !(e instanceof MiniWytherEntity) && e.isAlive() && (e == target || e instanceof Player));

		for (LivingEntity victim : victims) {
			if (victim.hurt(this.damageSources().mobAttack(this), dmg)) {
				victim.addEffect(new MobEffectInstance(MobEffects.WITHER, 120, this.isPhaseTwo() ? 1 : 0));
				Vec3 push = victim.position().subtract(this.position()).normalize().scale(0.85);
				victim.push(push.x, 0.32, push.z);
			}
		}
	}

	/**
	 * AoE Dark Shockwave Nova triggered on Phase 2 transition or periodically when surrounded.
	 */
	void performDarkNova() {
		this.triggerAttackAnimation(ATTACK_NOVA, ATTACK_DURATION_TICKS);
		this.playSound(SoundEvents.WARDEN_SONIC_BOOM, 1.1f, 0.75f);

		AABB novaBox = this.getBoundingBox().inflate(6.0, 3.0, 6.0);
		List<Player> players = this.level().getEntitiesOfClass(Player.class, novaBox,
			p -> p.isAlive() && !p.isCreative() && !p.isSpectator());

		for (Player player : players) {
			player.hurt(this.damageSources().indirectMagic(this, this), 10.0f);
			player.addEffect(new MobEffectInstance(MobEffects.WITHER, 140, 1));
			player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0));
			Vec3 away = player.position().subtract(this.position()).normalize().scale(1.3);
			player.push(away.x, 0.42, away.z);
		}
	}

	/**
	 * Gentle mid-air hovering patrol when idle — keeps the boss levitating smoothly without dropping to ground.
	 */
	private static final class WytherHoverWanderGoal extends Goal {
		private final WytherBossEntity wyther;
		private int nextMoveTick;

		WytherHoverWanderGoal(WytherBossEntity wyther) {
			this.wyther = wyther;
			this.setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			return this.wyther.getTarget() == null
				&& this.wyther.getNavigation().isDone()
				&& this.wyther.tickCount >= this.nextMoveTick
				&& this.wyther.random.nextInt(35) == 0;
		}

		@Override
		public boolean canContinueToUse() {
			return this.wyther.getTarget() == null && !this.wyther.getNavigation().isDone();
		}

		@Override
		public void start() {
			this.nextMoveTick = this.wyther.tickCount + 50 + this.wyther.random.nextInt(60);
			for (int attempt = 0; attempt < 8; attempt++) {
				double tx = this.wyther.getX() + (this.wyther.random.nextDouble() - 0.5) * 12.0;
				double tz = this.wyther.getZ() + (this.wyther.random.nextDouble() - 0.5) * 12.0;
				double floorY = this.wyther.findSurfaceBelow(8);
				double ty = Double.isNaN(floorY)
					? this.wyther.getY() + (this.wyther.random.nextDouble() - 0.5) * 1.5
					: floorY + 1.1 + this.wyther.random.nextDouble() * 0.9;
				BlockPos targetPos = BlockPos.containing(tx, ty, tz);
				if (this.wyther.level().isEmptyBlock(targetPos) && this.wyther.level().isEmptyBlock(targetPos.above(2))) {
					this.wyther.getNavigation().moveTo(tx, ty, tz, 0.72);
					return;
				}
			}
		}
	}

	private static final class WytherCombatGoal extends Goal {
		private final WytherBossEntity wyther;
		private int meleeCooldown;
		private int volleyCooldown;
		private int novaCooldown;
		private int summonCooldown;
		private int repathCooldown;

		WytherCombatGoal(WytherBossEntity wyther) {
			this.wyther = wyther;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = this.wyther.getTarget();
			return target != null && target.isAlive();
		}

		@Override
		public void start() {
			this.meleeCooldown = 10;
			this.volleyCooldown = 35;
			this.novaCooldown = 120;
			this.summonCooldown = 85;
			this.repathCooldown = 0;
		}

		@Override
		public void tick() {
			LivingEntity target = this.wyther.getTarget();
			if (target == null) {
				return;
			}

			this.wyther.getLookControl().setLookAt(target, 30.0f, 30.0f);
			double dx = target.getX() - this.wyther.getX();
			double dz = target.getZ() - this.wyther.getZ();
			double horizDistSq = dx * dx + dz * dz;
			double distSq = this.wyther.distanceToSqr(target);
			boolean phase2 = this.wyther.isPhaseTwo();
			boolean hasLos = this.wyther.hasLineOfSight(target);

			double speed = phase2 ? 1.15 : 0.96;
			double hoverY = target.getY() + 1.05;
			if (this.repathCooldown > 0) this.repathCooldown--;
			if (horizDistSq > 7.5) {
				if (hasLos && distSq <= 256.0) {
					// Direct lightweight flying steering when unobstructed (avoids 20Hz 3D A* pathfinding!)
					this.wyther.getNavigation().stop();
					this.wyther.getMoveControl().setWantedPosition(target.getX(), hoverY, target.getZ(), speed);
				} else if (this.repathCooldown <= 0) {
					this.wyther.getNavigation().moveTo(target.getX(), hoverY, target.getZ(), speed);
					this.repathCooldown = 10;
				}
			} else {
				this.wyther.getNavigation().stop();
			}

			if (this.meleeCooldown > 0) this.meleeCooldown--;
			if (this.volleyCooldown > 0) this.volleyCooldown--;
			if (this.novaCooldown > 0) this.novaCooldown--;
			if (this.summonCooldown > 0) this.summonCooldown--;

			// Priority 1: Summon hovering 3-headed Mini-Withers ("Wither Con") on cooldown
			if (distSq <= 784.0 && this.summonCooldown <= 0) {
				if (this.wyther.performSummonMiniWythers(target)) {
					this.summonCooldown = phase2 ? 220 : 280;
					this.volleyCooldown = Math.max(this.volleyCooldown, 36);
					this.meleeCooldown = Math.max(this.meleeCooldown, 32);
					return;
				}
				this.summonCooldown = 60;
			}

			// Priority 2: Phase 2 Dark Shockwave Nova when player stays in close quarters
			if (phase2 && distSq <= 28.0 && this.novaCooldown <= 0) {
				this.wyther.performDarkNova();
				this.novaCooldown = 160;
				this.meleeCooldown = 26;
				return;
			}

			// Priority 3: 4-Arm Skeletal Claw Rend at hovering melee range
			if (distSq <= 16.5 && this.meleeCooldown <= 0) {
				this.wyther.performClawRend(target);
				this.meleeCooldown = phase2 ? 26 : 36;
				return;
			}

			// Priority 4: Zero-griefing Shoulder-Skull Wither Volley at mid-to-long range with line of sight
			if (distSq >= 16.0 && distSq <= 900.0 && this.volleyCooldown <= 0 && hasLos) {
				this.wyther.fireShoulderSkullVolley(target);
				this.volleyCooldown = phase2 ? 48 : 68;
			}
		}
	}
}

package com.chroniclekeeps.entity;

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
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Poseidon — Sovereign Boss of the Sunken City of Atlantis.
 *
 * Authentic Minecraft Sea-God Boss reigning over the Grand Abyssal Throne Rotunda:
 * - Amphibious Sea-God movement: glides effortlessly in 3D through Atlantis waters with zero A* stutter,
 *   and walks/charges cleanly on land when spawned outside water.
 * - Full 6-skill Ocean Boss kit driving synchronized animations on PoseidonModel:
 *     1. Trident Thrust (hydro-lunge stab with roaring voxel water swirl)
 *     2. Trident Slash (wide horizontal wave cleave knocking challengers back)
 *     3. Thrown Prismarine Trident (single spear in Phase 1; 3-trident fan volley in Phase 2)
 *     4. Tidal Wrath (AoE abyssal ocean wave slowing nearby challengers)
 *     5. Summon Sea Zombies (conjures waves of Atlantis-armored Drowned guards wielding golden swords & tridents!)
 *     6. Abyssal Shockwave (overhead Trident slam unleashing an expanding 360° ocean shockwave ring that blasts players back & deals damage!)
 * - Phase 2 (<50% HP): Enraged storm aura, faster attack cadence, triple trident volleys,
 *   stronger Sea Zombie summon waves, and 35% projectile resistance.
 */
public class PoseidonEntity extends BaseDungeonBossEntity {
	public static final String MINION_TAG = "PoseidonMinion";

	public static final int ATTACK_NONE = 0;
	public static final int ATTACK_THRUST = 1;
	public static final int ATTACK_SLASH = 2;
	public static final int ATTACK_THROW = 3;
	public static final int ATTACK_TIDAL_WAVE = 4;
	public static final int ATTACK_SUMMON_DROWNED = 5;
	public static final int ATTACK_SHOCKWAVE = 6;

	public static final int DURATION_THRUST = 18;     // 0.9s (animation.poseidon.attack_combo_1)
	public static final int DURATION_SLASH = 18;      // 0.9s (animation.poseidon.attack_combo_1)
	public static final int DURATION_THROW = 24;      // 1.2s (ranged Trident throw)
	public static final int DURATION_TIDAL_WAVE = 30; // 1.5s (animation.poseidon.skill_tsunami_slam)
	public static final int DURATION_SUMMON = 40;     // 2.0s (animation.poseidon.skill_summon_drowned)
	public static final int DURATION_SHOCKWAVE = 30;  // 1.5s (animation.poseidon.skill_tsunami_slam)

	private static final EntityDataAccessor<Integer> DATA_ATTACK_TYPE =
		SynchedEntityData.defineId(PoseidonEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ATTACK_TICKS =
		SynchedEntityData.defineId(PoseidonEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ATTACK_DURATION =
		SynchedEntityData.defineId(PoseidonEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_PHASE_TWO =
		SynchedEntityData.defineId(PoseidonEntity.class, EntityDataSerializers.BOOLEAN);

	private double homeX = Double.NaN;
	private double homeY = Double.NaN;
	private double homeZ = Double.NaN;

	// Server-side expanding Abyssal Shockwave & frame-synced combat cooldowns (ticked at exact 20 TPS)
	private static final int SHOCKWAVE_WAVE_TICKS = 11;
	private int shockwaveWaveStep = -1;
	private double shockwaveX;
	private double shockwaveY;
	private double shockwaveZ;
	private final Set<Integer> shockwaveHitIds = new HashSet<>();

	private int comboCooldown = 0;
	private int slamCooldown = 100;   // 5.0s initial delay before first Tsunami Shockwave Slam
	private int summonCooldown = 200; // 10.0s initial delay before first Summon Drowned
	private int throwCooldown = 60;   // 3.0s initial delay before ranged Trident Throw

	// Client-side silky animation accumulators (zero frame jumps)
	private float clientAnimPhase;
	private float prevClientAnimPhase;
	private float clientAttackTicks;
	private float prevClientAttackTicks;

	public PoseidonEntity(EntityType<? extends Monster> entityType, Level level) {
		super(entityType, level, entityType.getDescription(), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.NOTCHED_10, false);
		this.xpReward = 350;
		this.setPathfindingMalus(PathType.WATER, 0.0f);
		this.setPathfindingMalus(PathType.WATER_BORDER, 0.0f);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 1200.0)
			.add(Attributes.ATTACK_DAMAGE, 10.0)
			.add(Attributes.ARMOR, 10.0)
			.add(Attributes.ARMOR_TOUGHNESS, 4.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.90)
			.add(Attributes.MOVEMENT_SPEED, 0.34)
			.add(Attributes.FOLLOW_RANGE, 48.0);
	}

	/**
	 * Strictly restricts Poseidon spawning to inside the Sunken City of Atlantis (max 1 per Atlantis city),
	 * while still allowing structure placement, spawn eggs, and admin commands.
	 */
	public static boolean checkPoseidonSpawnRules(
		EntityType<PoseidonEntity> type,
		ServerLevelAccessor level,
		MobSpawnType spawnType,
		BlockPos pos,
		RandomSource random
	) {
		if (level.getDifficulty() == Difficulty.PEACEFUL) {
			return false;
		}
		if (spawnType == MobSpawnType.STRUCTURE || spawnType == MobSpawnType.SPAWN_EGG
			|| spawnType == MobSpawnType.COMMAND || spawnType == MobSpawnType.SPAWNER) {
			return true;
		}
		ServerLevel serverLevel = level.getLevel();
		StructureStart start = serverLevel.structureManager().getStructureWithPieceAt(
			pos, holder -> holder.is(MegalodonEntity.ATLANTIS_STRUCTURE_KEY)
		);
		if (!start.isValid()) {
			return false;
		}
		BoundingBox box = start.getBoundingBox();
		AABB searchBox = new AABB(
			box.minX(), box.minY(), box.minZ(),
			box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1
		);
		return serverLevel.getEntitiesOfClass(PoseidonEntity.class, searchBox).isEmpty();
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ATTACK_TYPE, ATTACK_NONE);
		builder.define(DATA_ATTACK_TICKS, 0);
		builder.define(DATA_ATTACK_DURATION, 22);
		builder.define(DATA_PHASE_TWO, false);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(1, new PoseidonSkillGoal(this));
		this.goalSelector.addGoal(2, new PoseidonComboGoal(this));
		this.goalSelector.addGoal(5, new PoseidonRegalPatrolGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 20.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				LivingEntity attacker = PoseidonEntity.this.getLastHurtByMob();
				if (isSeaAlly(attacker)) {
					return false;
				}
				return super.canUse();
			}
		});
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	public static boolean isSeaAlly(Entity entity) {
		return entity instanceof Drowned
			|| entity instanceof Guardian
			|| entity instanceof MegalodonEntity
			|| entity instanceof PoseidonEntity;
	}

	public int getAttackType() {
		return this.entityData.get(DATA_ATTACK_TYPE);
	}

	public int getAttackTicks() {
		return this.entityData.get(DATA_ATTACK_TICKS);
	}

	public int getAttackDuration() {
		return Math.max(1, this.entityData.get(DATA_ATTACK_DURATION));
	}

	public boolean isPhaseTwo() {
		return this.entityData.get(DATA_PHASE_TWO);
	}

	/**
	 * Smooth 0..1 normalized progress through the current attack animation (0 = start, 1 = end).
	 */
	public float getAttackProgress(float partialTick) {
		int type = this.getAttackType();
		if (type == ATTACK_NONE) {
			return 0.0f;
		}
		float dur = (float) this.getAttackDuration();
		float rem = Mth.lerp(partialTick, this.prevClientAttackTicks, this.clientAttackTicks);
		return Mth.clamp(1.0f - (rem / dur), 0.0f, 1.0f);
	}

	public float getAnimPhase(float partialTick) {
		return Mth.lerp(partialTick, this.prevClientAnimPhase, this.clientAnimPhase);
	}

	public void triggerAttackAnimation(int attackType, int durationTicks) {
		this.entityData.set(DATA_ATTACK_TYPE, attackType);
		this.entityData.set(DATA_ATTACK_DURATION, durationTicks);
		this.entityData.set(DATA_ATTACK_TICKS, durationTicks);
	}

	public void clearAttackAnimation() {
		this.entityData.set(DATA_ATTACK_TYPE, ATTACK_NONE);
		this.entityData.set(DATA_ATTACK_TICKS, 0);
	}

	public void setHomeAnchor(double x, double y, double z) {
		this.homeX = x;
		this.homeY = y;
		this.homeZ = z;
	}

	@Override
	public void setCustomName(Component name) {
		super.setCustomName(name);
		this.bossBar.setName(this.getDisplayName());
	}

	@Override
	public boolean isPushedByFluid() {
		return false;
	}

	@Override
	public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
	}

	@Override
	public float getWalkTargetValue(BlockPos pos, LevelReader level) {
		return level.getFluidState(pos).is(FluidTags.WATER)
			? 10.0f + level.getPathfindingCostFromLightLevels(pos)
			: super.getWalkTargetValue(pos, level);
	}

	@Override
	public boolean checkSpawnObstruction(LevelReader level) {
		return level.isUnobstructed(this);
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return false;
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		if (source.is(DamageTypeTags.IS_DROWNING) || source.is(DamageTypeTags.IS_LIGHTNING)) {
			return false;
		}
		Entity attacker = source.getEntity();
		if (isSeaAlly(attacker)) {
			return false;
		}
		if (this.isPhaseTwo() && source.is(DamageTypeTags.IS_PROJECTILE)) {
			amount *= 0.65f;
		}
		return super.hurt(source, amount);
	}

	@Override
	public boolean canBeAffected(MobEffectInstance effect) {
		if (effect.getEffect() == MobEffects.POISON || effect.getEffect() == MobEffects.WITHER) {
			return false;
		}
		return super.canBeAffected(effect);
	}

	@Override
	public void die(DamageSource damageSource) {
		this.shockwaveWaveStep = -1;
		this.shockwaveHitIds.clear();
		this.clearAttackAnimation();
		super.die(damageSource);
		if (this.level() instanceof ServerLevel serverLevel) {
			// Dissolve Poseidon's summoned Sea Zombie guards cleanly on victory
			AABB box = this.getBoundingBox().inflate(48.0, 24.0, 48.0);
			List<Drowned> minions = serverLevel.getEntitiesOfClass(Drowned.class, box,
				d -> d.isAlive() && d.getTags().contains(MINION_TAG));
			for (Drowned drowned : minions) {
				serverLevel.sendParticles(ParticleTypes.BUBBLE_POP, drowned.getX(), drowned.getY() + 1.0, drowned.getZ(), 14, 0.4, 0.6, 0.4, 0.05);
				drowned.discard();
			}
		}
	}

	/**
	 * Smooth amphibious movement: fluid 3D ocean-god swimming in water, clean responsive walking on land.
	 */
	@Override
	public void travel(Vec3 travelVector) {
		if (this.isControlledByLocalInstance() && this.isInWater()) {
			this.moveRelative(0.06f, travelVector);
			this.move(MoverType.SELF, this.getDeltaMovement());
			this.setDeltaMovement(this.getDeltaMovement().scale(0.86));
			this.calculateEntityAnimation(false);
		} else {
			super.travel(travelVector);
		}
	}

	@Override
	public void aiStep() {
		boolean inWater = this.isInWater();
		if (inWater != this.isNoGravity()) {
			this.setNoGravity(inWater);
		}
		if (this.getAirSupply() < this.getMaxAirSupply()) {
			this.setAirSupply(this.getMaxAirSupply());
		}
		super.aiStep();

		if (this.level().isClientSide) {
			this.prevClientAnimPhase = this.clientAnimPhase;
			float speed = (float) this.getDeltaMovement().length();
			this.clientAnimPhase += 0.085f + Mth.clamp(speed * 1.15f, 0.0f, 0.25f);

			this.prevClientAttackTicks = this.clientAttackTicks;
			int syncedTicks = this.getAttackTicks();
			if (syncedTicks > 0) {
				if (this.clientAttackTicks <= 0.0f || syncedTicks > this.clientAttackTicks + 2.0f) {
					this.clientAttackTicks = syncedTicks;
					this.prevClientAttackTicks = syncedTicks;
				} else {
					this.clientAttackTicks = Mth.lerp(0.55f, this.clientAttackTicks, (float) syncedTicks);
				}
			} else {
				this.clientAttackTicks = 0.0f;
			}

			// Ambient ocean-god aura particles (subtle sea bubbles + glowing conduit motes during Phase 2 or casting)
			boolean activeAura = this.isPhaseTwo() || this.getAttackType() != ATTACK_NONE;
			if (this.random.nextInt(activeAura ? 2 : 5) == 0) {
				double px = this.getX() + (this.random.nextDouble() - 0.5) * 1.4;
				double py = this.getY() + 0.4 + this.random.nextDouble() * 2.6;
				double pz = this.getZ() + (this.random.nextDouble() - 0.5) * 1.4;
				this.level().addParticle(
					inWater ? ParticleTypes.BUBBLE : ParticleTypes.SPLASH,
					px, py, pz, 0.0, 0.05, 0.0
				);
			}
			if (activeAura && this.random.nextInt(3) == 0) {
				double px = this.getX() + (this.random.nextDouble() - 0.5) * 1.8;
				double py = this.getY() + 0.6 + this.random.nextDouble() * 2.5;
				double pz = this.getZ() + (this.random.nextDouble() - 0.5) * 1.8;
				this.level().addParticle(ParticleTypes.GLOW, px, py, pz, 0.0, 0.03, 0.0);
			}
		} else {
			if (Double.isNaN(this.homeX)) {
				this.setHomeAnchor(this.getX(), this.getY(), this.getZ());
			}

			int ticks = this.getAttackTicks();
			if (ticks > 0) {
				this.entityData.set(DATA_ATTACK_TICKS, ticks - 1);
				if (ticks - 1 == 0) {
					this.entityData.set(DATA_ATTACK_TYPE, ATTACK_NONE);
				}
			}

			// Tick exact 20-TPS combat & skill cooldowns while engaged in battle
			if (this.getTarget() != null && this.getTarget().isAlive()) {
				if (this.comboCooldown > 0) this.comboCooldown--;
				if (this.slamCooldown > 0) this.slamCooldown--;
				if (this.summonCooldown > 0) this.summonCooldown--;
				if (this.throwCooldown > 0) this.throwCooldown--;
			}

			// Tick active expanding 360° Tsunami Shockwave wavefront
			this.tickShockwaveWavefront();

			// Enter Phase 2 at 50% HP: immediately prime Tsunami Shockwave Slam + reinforcement Drowned wave!
			if (!this.isPhaseTwo() && this.getHealth() <= this.getMaxHealth() * 0.5f) {
				this.entityData.set(DATA_PHASE_TWO, true);
				this.bossBar.setColor(BossEvent.BossBarColor.YELLOW);
				this.bossBar.setDarkenScreen(true);
				this.playSound(SoundEvents.CONDUIT_ACTIVATE, 1.4f, 0.78f);
				this.slamCooldown = 0;
				this.summonCooldown = Math.min(this.summonCooldown, 35);
			}

			// Gentle sea-god regeneration while submerged in Phase 2 (1 HP every 2.5s)
			if (this.isPhaseTwo() && inWater && this.tickCount % 50 == 0 && this.isAlive()) {
				this.heal(1.0f);
			}
		}
	}

	/**
	 * Smoothly steers Poseidon in 3D underwater without A* pathfinding jitters.
	 */
	void glideUnderwaterToward(double tx, double ty, double tz, double speed) {
		double dx = tx - this.getX();
		double dy = ty - this.getY();
		double dz = tz - this.getZ();
		double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (dist < 1.0E-3) {
			return;
		}
		Vec3 desired = new Vec3(dx / dist * speed, dy / dist * speed * 0.85, dz / dist * speed);
		Vec3 cur = this.getDeltaMovement();
		this.setDeltaMovement(
			Mth.lerp(0.22, cur.x, desired.x),
			Mth.lerp(0.22, cur.y, desired.y),
			Mth.lerp(0.22, cur.z, desired.z)
		);
		float targetYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
		this.setYRot(Mth.rotLerp(0.18f, this.getYRot(), targetYaw));
		this.yBodyRot = this.getYRot();
		this.yHeadRot = this.getYRot();
	}

	void faceTargetSmoothly(LivingEntity target) {
		double dx = target.getX() - this.getX();
		double dz = target.getZ() - this.getZ();
		float targetYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
		this.setYRot(Mth.rotLerp(0.25f, this.getYRot(), targetYaw));
		this.yBodyRot = this.getYRot();
		this.yHeadRot = this.getYRot();
	}

	// =========================================================================
	// COMBO HIT 1 (Tick 8 = 0.4s): Sweeping Horizontal Trident Cleave (10 DMG)
	// =========================================================================
	void executeComboSweepHit(LivingEntity target) {
		this.playSound(SoundEvents.TRIDENT_THROW.value(), 1.15f, 0.90f);
		this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.25f, 0.78f);

		float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
		AABB sweepBox = this.getBoundingBox().inflate(3.8, 1.8, 3.8);
		List<LivingEntity> victims = this.level().getEntitiesOfClass(LivingEntity.class, sweepBox,
			e -> !isSeaAlly(e) && e.isAlive() && (e == target
				|| (e instanceof Player p && !p.isCreative() && !p.isSpectator())));

		for (LivingEntity victim : victims) {
			if (this.distanceTo(victim) <= 4.7) {
				victim.hurt(this.damageSources().mobAttack(this), dmg);
			}
		}

		if (this.level() instanceof ServerLevel serverLevel) {
			for (int i = 0; i < 14; i++) {
				double ang = (Mth.TWO_PI * i) / 14.0;
				double px = this.getX() + Math.cos(ang) * 2.8;
				double pz = this.getZ() + Math.sin(ang) * 2.8;
				serverLevel.sendParticles(ParticleTypes.SPLASH, px, this.getY() + 1.4, pz, 3, 0.25, 0.20, 0.25, 0.08);
				serverLevel.sendParticles(ParticleTypes.GLOW, px, this.getY() + 1.4, pz, 1, 0.15, 0.15, 0.15, 0.02);
			}
		}
	}

	// =========================================================================
	// COMBO HIT 2 (Tick 15 = 0.75s): Forward Trident Thrust + Knockback + Splash (10 DMG)
	// =========================================================================
	void executeComboThrustHit(LivingEntity target) {
		this.playSound(SoundEvents.TRIDENT_RIPTIDE_2.value(), 1.20f, 1.05f);

		float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
		if (target != null && target.isAlive() && this.distanceTo(target) <= 5.0) {
			target.hurt(this.damageSources().mobAttack(this), dmg);
			target.knockback(0.85, this.getX() - target.getX(), this.getZ() - target.getZ());
			target.hurtMarked = true;
			if (this.level() instanceof ServerLevel serverLevel) {
				serverLevel.sendParticles(ParticleTypes.SPLASH, target.getX(), target.getY() + 1.0, target.getZ(), 20, 0.4, 0.4, 0.4, 0.20);
				serverLevel.sendParticles(ParticleTypes.BUBBLE_POP, target.getX(), target.getY() + 1.0, target.getZ(), 14, 0.4, 0.4, 0.4, 0.08);
			}
		}
	}

	// =========================================================================
	// RANGED SKILL: THROWN PRISMARINE TRIDENT (1 spear P1 / 3-trident fan P2!)
	// =========================================================================
	void launchThrownTridents(LivingEntity target) {
		if (target == null || !target.isAlive()) {
			return;
		}
		this.faceTargetSmoothly(target);
		this.playSound(SoundEvents.TRIDENT_THROW.value(), 1.35f, 0.88f);

		double dx = target.getX() - this.getX();
		double dy = target.getY(0.45) - (this.getY() + 2.2);
		double dz = target.getZ() - this.getZ();
		double horiz = Math.sqrt(dx * dx + dz * dz);

		float[] spreadDegs = this.isPhaseTwo() ? new float[] { -10.0f, 0.0f, 10.0f } : new float[] { 0.0f };
		for (float spread : spreadDegs) {
			double rad = Math.toRadians(spread);
			double rdx = dx * Math.cos(rad) - dz * Math.sin(rad);
			double rdz = dx * Math.sin(rad) + dz * Math.cos(rad);
			ThrownTrident trident = new ThrownTrident(this.level(), this, new ItemStack(Items.TRIDENT));
			trident.pickup = AbstractArrow.Pickup.DISALLOWED;
			trident.setPos(this.getX(), this.getY() + 2.2, this.getZ());
			trident.shoot(rdx, dy + horiz * (this.isInWater() ? 0.04 : 0.16), rdz, 1.95f, 1.8f);
			this.level().addFreshEntity(trident);
		}
	}

	// =========================================================================
	// SKILL 3: SUMMON SEA ZOMBIES (TRIỆU HỒI ZOMBIE BIỂN / DROWNED GUARDS — Tick 24 = 1.2s!)
	// =========================================================================
	int countNearbySummonedDrowned() {
		AABB box = this.getBoundingBox().inflate(36.0, 20.0, 36.0);
		return this.level().getEntitiesOfClass(Drowned.class, box,
			d -> d.isAlive() && d.getTags().contains(MINION_TAG)).size();
	}

	int getMaxSummonedDrowned() {
		return this.isPhaseTwo() ? 7 : 5;
	}

	boolean spawnSummonedDrownedWave(LivingEntity target) {
		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return false;
		}
		int maxMinions = this.getMaxSummonedDrowned();
		int existing = this.countNearbySummonedDrowned();
		if (existing >= maxMinions) {
			return false;
		}

		int waveCount = Math.min(this.isPhaseTwo() ? 4 : 3, maxMinions - existing);
		this.playSound(SoundEvents.DROWNED_AMBIENT_WATER, 1.3f, 0.85f);

		int spawned = 0;
		for (int i = 0; i < waveCount; i++) {
			double baseAngle = (Mth.TWO_PI * i / waveCount) + this.random.nextDouble() * 0.65;
			double sx = this.getX();
			double sy = this.getY() + 0.5;
			double sz = this.getZ();

			// Pick a clean open water or air position in a ring around Poseidon so Sea Zombies never suffocate in walls
			for (int attempt = 0; attempt < 8; attempt++) {
				double angle = baseAngle + attempt * 0.78;
				double radius = 3.0 + this.random.nextDouble() * 2.5;
				double cx = this.getX() + Math.cos(angle) * radius;
				double cy = this.getY() + (this.isInWater() ? (this.random.nextDouble() - 0.3) * 1.6 : 0.2);
				double cz = this.getZ() + Math.sin(angle) * radius;
				BlockPos check = BlockPos.containing(cx, cy, cz);
				if (isOpenSpawnSpace(check) && isOpenSpawnSpace(check.above())) {
					sx = cx;
					sy = cy;
					sz = cz;
					break;
				}
			}

			Drowned drowned = EntityType.DROWNED.create(serverLevel);
			if (drowned != null) {
				drowned.moveTo(sx, sy, sz, this.getYRot(), 0.0f);
				drowned.finalizeSpawn(
					serverLevel,
					serverLevel.getCurrentDifficultyAt(BlockPos.containing(sx, sy, sz)),
					MobSpawnType.MOB_SUMMONED,
					null
				);
				drowned.addTag(MINION_TAG);

				// Outfit as Atlantis Sea-Guard Drowned (Golden Helmet prevents sun burn on land; 1 Trident guard + Golden Sword rushers!)
				drowned.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
				drowned.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
				if (i == 0) {
					drowned.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
				} else {
					drowned.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_SWORD));
				}
				drowned.setDropChance(EquipmentSlot.HEAD, 0.0f);
				drowned.setDropChance(EquipmentSlot.MAINHAND, 0.0f);
				drowned.setDropChance(EquipmentSlot.OFFHAND, 0.0f);

				drowned.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 1200, 0));
				if (this.isPhaseTwo()) {
					drowned.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 1200, 0));
				}
				if (target != null && target.isAlive()) {
					drowned.setTarget(target);
				}

				serverLevel.addFreshEntity(drowned);
				spawned++;

				serverLevel.sendParticles(ParticleTypes.SPLASH, sx, sy + 1.0, sz, 30, 0.5, 0.8, 0.5, 0.25);
				serverLevel.sendParticles(ParticleTypes.BUBBLE_POP, sx, sy + 1.0, sz, 22, 0.5, 0.8, 0.5, 0.08);
				serverLevel.sendParticles(ParticleTypes.NAUTILUS, sx, sy + 1.2, sz, 14, 0.45, 0.65, 0.45, 0.15);
			}
		}

		if (spawned > 0) {
			serverLevel.sendParticles(ParticleTypes.NAUTILUS, this.getX(), this.getY() + 2.4, this.getZ(), 30, 1.1, 0.9, 1.1, 0.20);
			serverLevel.sendParticles(ParticleTypes.GLOW, this.getX(), this.getY() + 2.2, this.getZ(), 24, 1.0, 0.8, 1.0, 0.05);
		}
		return spawned > 0;
	}

	// =========================================================================
	// SKILL 2: TSUNAMI SHOCKWAVE SLAM (Tick 20 = 1.0s — 360° EXPANDING SHOCKWAVE + KNOCKBACK + 10 DMG!)
	// =========================================================================
	void unleashTsunamiShockwave() {
		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		this.shockwaveX = this.getX();
		this.shockwaveY = this.getY() + 1.0;
		this.shockwaveZ = this.getZ();
		this.shockwaveWaveStep = 0;
		this.shockwaveHitIds.clear();

		this.playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.35f, 0.65f);
		this.playSound(SoundEvents.WARDEN_SONIC_BOOM, 1.15f, 0.85f);
		this.playSound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 1.45f, 0.72f);
		serverLevel.sendParticles(ParticleTypes.SONIC_BOOM, this.shockwaveX, this.shockwaveY + 0.3, this.shockwaveZ, 1, 0.0, 0.0, 0.0, 0.0);

		// Immediate dense 60-point tsunami splash burst at slam impact!
		for (int i = 0; i < 60; i++) {
			double angle = (Mth.TWO_PI * i) / 60.0;
			double px = this.shockwaveX + Math.cos(angle) * 4.5;
			double pz = this.shockwaveZ + Math.sin(angle) * 4.5;
			serverLevel.sendParticles(ParticleTypes.SPLASH, px, this.getY() + 0.6, pz, 5, 0.3, 0.5, 0.3, 0.30);
			serverLevel.sendParticles(ParticleTypes.BUBBLE_POP, px, this.getY() + 0.9, pz, 3, 0.2, 0.3, 0.2, 0.10);
		}
	}

	private void tickShockwaveWavefront() {
		if (!(this.level() instanceof ServerLevel serverLevel) || !this.isAlive() || this.shockwaveWaveStep < 0) {
			if (!this.isAlive()) {
				this.shockwaveWaveStep = -1;
			}
			return;
		}

		double maxRadius = this.isPhaseTwo() ? 13.5 : 11.5;
		double progress = this.shockwaveWaveStep / (double) (SHOCKWAVE_WAVE_TICKS - 1);
		double radius = 2.0 + progress * (maxRadius - 2.0);
		int ringPoints = 24 + this.shockwaveWaveStep * 2;

		for (int i = 0; i < ringPoints; i++) {
			double ang = (Mth.TWO_PI * i) / ringPoints;
			double cos = Math.cos(ang);
			double sin = Math.sin(ang);
			double px = this.shockwaveX + cos * radius;
			double pz = this.shockwaveZ + sin * radius;
			serverLevel.sendParticles(ParticleTypes.CLOUD, px, this.shockwaveY, pz, 1, cos * 0.15, 0.04, sin * 0.15, 0.05);
			serverLevel.sendParticles(ParticleTypes.BUBBLE_POP, px, this.shockwaveY + 0.35, pz, 2, 0.18, 0.25, 0.18, 0.06);
			serverLevel.sendParticles(ParticleTypes.SPLASH, px, this.shockwaveY + 0.50, pz, 3, 0.20, 0.25, 0.20, 0.10);
			if ((i & 1) == 0) {
				serverLevel.sendParticles(ParticleTypes.GLOW, px, this.shockwaveY + 0.20, pz, 1, 0.10, 0.15, 0.10, 0.02);
			}
		}

		if (this.shockwaveWaveStep == 2 || this.shockwaveWaveStep == 6) {
			for (int k = 0; k < 6; k++) {
				double ang = (Mth.TWO_PI * k) / 6.0 + this.shockwaveWaveStep * 0.25;
				serverLevel.sendParticles(
					ParticleTypes.SONIC_BOOM,
					this.shockwaveX + Math.cos(ang) * radius,
					this.shockwaveY + 0.2,
					this.shockwaveZ + Math.sin(ang) * radius,
					1, 0.0, 0.0, 0.0, 0.0
				);
			}
		}

		float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
		double hitRadius = radius + 1.25;
		AABB waveBox = new AABB(
			this.shockwaveX - hitRadius, this.shockwaveY - 4.5, this.shockwaveZ - hitRadius,
			this.shockwaveX + hitRadius, this.shockwaveY + 5.0, this.shockwaveZ + hitRadius
		);
		LivingEntity currentTarget = this.getTarget();
		List<LivingEntity> victims = serverLevel.getEntitiesOfClass(LivingEntity.class, waveBox,
			e -> !isSeaAlly(e) && e.isAlive() && !this.shockwaveHitIds.contains(e.getId())
				&& (e == currentTarget || (e instanceof Player p && !p.isCreative() && !p.isSpectator())));

		for (LivingEntity victim : victims) {
			double dx = victim.getX() - this.shockwaveX;
			double dz = victim.getZ() - this.shockwaveZ;
			double horizSq = dx * dx + dz * dz;
			if (horizSq > hitRadius * hitRadius) {
				continue;
			}
			this.shockwaveHitIds.add(victim.getId());

			// Apply exact 10 DMG + unmistakable radial shockwave knockback + upward toss synced to client!
			victim.hurt(this.damageSources().mobAttack(this), dmg);
			victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0));

			double horiz = Math.sqrt(horizSq);
			if (horiz < 1.0E-3) {
				float yawRad = this.getYRot() * Mth.DEG_TO_RAD;
				dx = -Mth.sin(yawRad);
				dz = Mth.cos(yawRad);
				horiz = 1.0;
			}
			double knockPower = this.isPhaseTwo() ? 2.55 : 2.15;
			double liftY = victim.isInWater() ? 0.62 : 0.75;
			Vec3 cur = victim.getDeltaMovement();
			victim.setDeltaMovement(
				cur.x * 0.20 + (dx / horiz) * knockPower,
				Math.max(cur.y, 0.0) * 0.20 + liftY,
				cur.z * 0.20 + (dz / horiz) * knockPower
			);
			victim.hurtMarked = true;

			serverLevel.sendParticles(ParticleTypes.SONIC_BOOM, victim.getX(), victim.getY() + 1.0, victim.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
			serverLevel.sendParticles(ParticleTypes.SPLASH, victim.getX(), victim.getY() + 1.0, victim.getZ(), 18, 0.45, 0.55, 0.45, 0.14);
		}

		this.shockwaveWaveStep++;
		if (this.shockwaveWaveStep >= SHOCKWAVE_WAVE_TICKS) {
			this.shockwaveWaveStep = -1;
			this.shockwaveHitIds.clear();
		}
	}

	private boolean isOpenSpawnSpace(BlockPos pos) {
		BlockState state = this.level().getBlockState(pos);
		return state.isAir() || state.getFluidState().is(FluidTags.WATER) || state.getCollisionShape(this.level(), pos).isEmpty();
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (this.hasCustomName()) {
			this.bossBar.setName(this.getDisplayName());
		}
		if (tag.contains("PhaseTwo")) {
			boolean p2 = tag.getBoolean("PhaseTwo");
			this.entityData.set(DATA_PHASE_TWO, p2);
			if (p2) {
				this.bossBar.setColor(BossEvent.BossBarColor.YELLOW);
				this.bossBar.setDarkenScreen(true);
			}
		}
		if (tag.contains("HomeX")) {
			this.homeX = tag.getDouble("HomeX");
			this.homeY = tag.getDouble("HomeY");
			this.homeZ = tag.getDouble("HomeZ");
		}
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean("PhaseTwo", this.isPhaseTwo());
		if (!Double.isNaN(this.homeX)) {
			tag.putDouble("HomeX", this.homeX);
			tag.putDouble("HomeY", this.homeY);
			tag.putDouble("HomeZ", this.homeZ);
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.CONDUIT_AMBIENT_SHORT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ELDER_GUARDIAN_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ELDER_GUARDIAN_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 0.72f + (this.random.nextFloat() - 0.5f) * 0.10f;
	}

	// =========================================================================
	// AI GOAL 1: POSEIDON SKILL CONTROLLER (Tsunami Shockwave Slam @Tick 20, Summon Drowned @Tick 24, Ranged Throw)
	// =========================================================================
	private static final class PoseidonSkillGoal extends Goal {
		private final PoseidonEntity poseidon;
		private int skillTimer;
		private int activeSkill;

		PoseidonSkillGoal(PoseidonEntity poseidon) {
			this.poseidon = poseidon;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = this.poseidon.getTarget();
			if (target == null || !target.isAlive() || this.poseidon.getAttackType() != ATTACK_NONE) {
				return false;
			}
			double dist = this.poseidon.distanceTo(target);
			if (this.poseidon.summonCooldown <= 0 && dist < 18.0
				&& this.poseidon.countNearbySummonedDrowned() < this.poseidon.getMaxSummonedDrowned()) {
				this.activeSkill = ATTACK_SUMMON_DROWNED;
				return true;
			}
			if (this.poseidon.slamCooldown <= 0 && dist < 10.5) {
				this.activeSkill = ATTACK_SHOCKWAVE;
				return true;
			}
			if (this.poseidon.throwCooldown <= 0 && dist >= 8.5 && dist <= 32.0 && this.poseidon.hasLineOfSight(target)) {
				this.activeSkill = ATTACK_THROW;
				return true;
			}
			return false;
		}

		private int getSkillDuration() {
			return switch (this.activeSkill) {
				case ATTACK_SHOCKWAVE -> DURATION_SHOCKWAVE;      // 30 ticks = 1.5s (skill_tsunami_slam)
				case ATTACK_SUMMON_DROWNED -> DURATION_SUMMON;    // 40 ticks = 2.0s (skill_summon_drowned)
				case ATTACK_THROW -> DURATION_THROW;              // 24 ticks = 1.2s
				default -> 20;
			};
		}

		@Override
		public void start() {
			this.skillTimer = 0;
			this.poseidon.getNavigation().stop();
			this.poseidon.triggerAttackAnimation(this.activeSkill, this.getSkillDuration());
			if (this.activeSkill == ATTACK_SHOCKWAVE) {
				this.poseidon.playSound(SoundEvents.WARDEN_SONIC_CHARGE, 1.35f, 1.25f);
				this.poseidon.playSound(SoundEvents.TRIDENT_RIPTIDE_1.value(), 1.30f, 0.80f);
			} else if (this.activeSkill == ATTACK_SUMMON_DROWNED) {
				this.poseidon.playSound(SoundEvents.CONDUIT_ACTIVATE, 1.45f, 0.85f);
				this.poseidon.playSound(SoundEvents.EVOKER_PREPARE_SUMMON, 1.30f, 0.72f);
			}
		}

		@Override
		public void tick() {
			this.skillTimer++;
			LivingEntity target = this.poseidon.getTarget();
			if (target != null && target.isAlive()) {
				this.poseidon.getLookControl().setLookAt(target, 30.0f, 30.0f);
				this.poseidon.faceTargetSmoothly(target);
			}
			this.poseidon.setDeltaMovement(this.poseidon.getDeltaMovement().scale(0.68));

			if (!(this.poseidon.level() instanceof ServerLevel serverLevel)) {
				return;
			}

			// SKILL 2 — TSUNAMI SHOCKWAVE SLAM (1.5s): Pressurized charge (ticks 1..19) -> Slam Blast at Tick 20 (1.0s)!
			if (this.activeSkill == ATTACK_SHOCKWAVE) {
				if (this.skillTimer < 20) {
					double ringRad = 1.2 + ((20 - this.skillTimer) / 20.0) * 2.4;
					for (int i = 0; i < 8; i++) {
						double ang = (Mth.TWO_PI * i) / 8.0 + this.poseidon.tickCount * 0.35;
						double px = this.poseidon.getX() + Math.cos(ang) * ringRad;
						double pz = this.poseidon.getZ() + Math.sin(ang) * ringRad;
						serverLevel.sendParticles(ParticleTypes.NAUTILUS, px, this.poseidon.getY() + 2.2, pz, 1, 0.0, 0.1, 0.0, 0.08);
						serverLevel.sendParticles(ParticleTypes.GLOW, px, this.poseidon.getY() + 1.9, pz, 1, 0.08, 0.08, 0.08, 0.02);
					}
				} else if (this.skillTimer == 20) {
					this.poseidon.unleashTsunamiShockwave();
				}
			}

			// SKILL 3 — SUMMON DROWNED (2.0s): Skyward Trident invocation -> Spawn Sea Zombies at Tick 24 (1.2s)!
			if (this.activeSkill == ATTACK_SUMMON_DROWNED) {
				if (this.skillTimer < 24 && (this.skillTimer & 1) == 0) {
					serverLevel.sendParticles(ParticleTypes.NAUTILUS, this.poseidon.getX(), this.poseidon.getY() + 2.6, this.poseidon.getZ(), 5, 0.8, 0.6, 0.8, 0.12);
					serverLevel.sendParticles(ParticleTypes.BUBBLE_POP, this.poseidon.getX(), this.poseidon.getY() + 1.5, this.poseidon.getZ(), 4, 0.9, 0.8, 0.9, 0.06);
				} else if (this.skillTimer == 24) {
					this.poseidon.spawnSummonedDrownedWave(target);
				}
			}

			// RANGED THROW (1.2s): Release Trident(s) at Tick 11 (0.55s)
			if (this.activeSkill == ATTACK_THROW && this.skillTimer == 11) {
				this.poseidon.launchThrownTridents(target);
			}
		}

		@Override
		public boolean canContinueToUse() {
			return this.poseidon.isAlive() && this.skillTimer < this.getSkillDuration();
		}

		@Override
		public void stop() {
			boolean phase2 = this.poseidon.isPhaseTwo();
			if (this.activeSkill == ATTACK_SHOCKWAVE) {
				this.poseidon.slamCooldown = phase2 ? 120 : 160;   // 6s Phase 2 / 8s Phase 1
			} else if (this.activeSkill == ATTACK_SUMMON_DROWNED) {
				this.poseidon.summonCooldown = phase2 ? 220 : 300; // 11s Phase 2 / 15s Phase 1
			} else if (this.activeSkill == ATTACK_THROW) {
				this.poseidon.throwCooldown = phase2 ? 50 : 70;    // 2.5s Phase 2 / 3.5s Phase 1
			}
			this.poseidon.clearAttackAnimation();
			this.activeSkill = ATTACK_NONE;
		}
	}

	// =========================================================================
	// AI GOAL 2: POSEIDON 2-HIT MELEE COMBO (attack_combo_1 — Sweep @Tick 8 + Thrust @Tick 15!)
	// =========================================================================
	private static final class PoseidonComboGoal extends Goal {
		private final PoseidonEntity poseidon;
		private boolean inCombo;
		private int timer;
		private int repathCooldown;

		PoseidonComboGoal(PoseidonEntity poseidon) {
			this.poseidon = poseidon;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = this.poseidon.getTarget();
			return target != null && target.isAlive() && this.poseidon.getAttackType() == ATTACK_NONE;
		}

		@Override
		public void start() {
			this.inCombo = false;
			this.timer = 0;
			this.repathCooldown = 0;
		}

		@Override
		public void tick() {
			LivingEntity target = this.poseidon.getTarget();
			if (target == null || !target.isAlive()) {
				return;
			}

			this.poseidon.getLookControl().setLookAt(target, 30.0f, 30.0f);
			double dist = this.poseidon.distanceTo(target);
			boolean phase2 = this.poseidon.isPhaseTwo();
			if (this.repathCooldown > 0) this.repathCooldown--;

			// Pursue until within Trident reach (4.0 blocks), then trigger 2-hit 0.9s Combo!
			if (!this.inCombo) {
				if (dist > 4.0) {
					if (this.poseidon.isInWater()) {
						this.poseidon.getNavigation().stop();
						this.poseidon.glideUnderwaterToward(target.getX(), target.getY() + 0.45, target.getZ(), phase2 ? 0.44 : 0.36);
					} else if (this.repathCooldown <= 0) {
						this.poseidon.getNavigation().moveTo(target, phase2 ? 1.22 : 1.15);
						this.repathCooldown = 6;
					}
					return;
				}
				this.poseidon.getNavigation().stop();
				this.poseidon.faceTargetSmoothly(target);
				if (this.poseidon.comboCooldown <= 0 && this.poseidon.getAttackType() == ATTACK_NONE) {
					this.inCombo = true;
					this.timer = 0;
					this.poseidon.triggerAttackAnimation(ATTACK_THRUST, DURATION_THRUST); // 18 ticks = 0.9s
				}
				return;
			}

			// Execute frame-locked 2-hit Combo (attack_combo_1)
			this.poseidon.faceTargetSmoothly(target);
			this.timer++;

			// Hit 1 (Tick 8 = 0.4s): Wide horizontal Trident sweep (10 DMG)
			if (this.timer == 8) {
				this.poseidon.executeComboSweepHit(target);
			}

			// Hit 2 (Tick 15 = 0.75s): Forward Trident thrust + knockback + splash burst (10 DMG)
			if (this.timer == 15) {
				this.poseidon.executeComboThrustHit(target);
			}

			// End of combo (Tick 18 = 0.9s): brief 0.6s recovery (0.4s in Phase 2)
			if (this.timer >= DURATION_THRUST) {
				this.inCombo = false;
				this.timer = 0;
				this.poseidon.clearAttackAnimation();
				this.poseidon.comboCooldown = phase2 ? 8 : 12;
			}
		}

		@Override
		public boolean canContinueToUse() {
			LivingEntity target = this.poseidon.getTarget();
			if (target == null || !target.isAlive() || !this.poseidon.isAlive()) {
				return false;
			}
			// Keep running while executing the 2-hit combo or chasing when no higher-priority skill is active
			return this.inCombo || this.poseidon.getAttackType() == ATTACK_NONE;
		}

		@Override
		public void stop() {
			if (this.inCombo) {
				this.inCombo = false;
				this.poseidon.clearAttackAnimation();
			}
		}
	}

	// =========================================================================
	// AI GOAL 2: REGAL THRONE ROOM PATROL / FLOAT WHEN IDLE
	// =========================================================================
	private static final class PoseidonRegalPatrolGoal extends Goal {
		private final PoseidonEntity poseidon;
		private double targetX;
		private double targetY;
		private double targetZ;
		private int nextPickTick;

		PoseidonRegalPatrolGoal(PoseidonEntity poseidon) {
			this.poseidon = poseidon;
			this.setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			return this.poseidon.getTarget() == null && this.poseidon.isInWater();
		}

		@Override
		public void tick() {
			if (this.poseidon.tickCount >= this.nextPickTick || Double.isNaN(this.targetX)) {
				this.nextPickTick = this.poseidon.tickCount + 70 + this.poseidon.random.nextInt(50);
				double cx = Double.isNaN(this.poseidon.homeX) ? this.poseidon.getX() : this.poseidon.homeX;
				double cy = Double.isNaN(this.poseidon.homeY) ? this.poseidon.getY() : this.poseidon.homeY;
				double cz = Double.isNaN(this.poseidon.homeZ) ? this.poseidon.getZ() : this.poseidon.homeZ;
				double ang = this.poseidon.random.nextDouble() * Mth.TWO_PI;
				double rad = 2.0 + this.poseidon.random.nextDouble() * 5.0;
				this.targetX = cx + Math.cos(ang) * rad;
				this.targetY = cy + (this.poseidon.random.nextDouble() - 0.3) * 2.5;
				this.targetZ = cz + Math.sin(ang) * rad;
			}
			double distSq = this.poseidon.distanceToSqr(this.targetX, this.targetY, this.targetZ);
			if (distSq > 1.5) {
				this.poseidon.glideUnderwaterToward(this.targetX, this.targetY, this.targetZ, 0.14);
			} else {
				// Gentle regal hover bob in place
				Vec3 v = this.poseidon.getDeltaMovement();
				double bob = Mth.sin(this.poseidon.tickCount * 0.08f) * 0.018;
				this.poseidon.setDeltaMovement(v.x * 0.85, bob, v.z * 0.85);
			}
		}
	}
}


package com.chroniclekeeps.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The Ashen King (cathedral_king) — Grand Cathedral Boss with 4 Synchronized Radiant Greatsword Skills:
 *
 *   ATTACK_STATE = 0: IDLE / NONE
 *   ATTACK_STATE = 1: RADIANT_SLASH      (42t) — Dual X-cross radiant crescent projectiles (+25° / -25°)
 *   ATTACK_STATE = 2: GROUND_SLAM        (46t) — Heavy overhead greatsword slam + expanding shockwave ring (1.5->7.0 blocks)
 *   ATTACK_STATE = 3: SKYFALL_PLUNGE     (64t) — Leap toward target, downward plunge, 8.5-block radiant explosion + 3D dome & sky pillar
 *   ATTACK_STATE = 4: LIGHT_PILLAR_CLEAVE (70t) — 14.5-block 3D beacon beam blade charged overhead, fair locked-yaw telegraph & 15-block cleave
 */
public class CathedralKingEntity extends BaseDungeonBossEntity {
	public static final int ATTACK_NONE               = 0;
	public static final int ATTACK_RADIANT_SLASH      = 1;
	public static final int ATTACK_GROUND_SLAM        = 2;
	public static final int ATTACK_SKYFALL_PLUNGE     = 3;
	public static final int ATTACK_LIGHT_PILLAR_CLEAVE = 4;

	public static final int DURATION_RADIANT_SLASH       = 42;
	public static final int DURATION_GROUND_SLAM         = 46;
	public static final int DURATION_SKYFALL_PLUNGE      = 64;
	public static final int DURATION_LIGHT_PILLAR_CLEAVE = 72;

	private static final DustParticleOptions DUST_GOLD_WARM =
		new DustParticleOptions(new Vector3f(1.0f, 0.78f, 0.28f), 1.4f);
	private static final DustParticleOptions DUST_RADIANT_CORE =
		new DustParticleOptions(new Vector3f(1.0f, 0.95f, 0.70f), 1.85f); // #FFF2B2
	private static final DustParticleOptions DUST_RADIANT_FIRE =
		new DustParticleOptions(new Vector3f(1.0f, 0.62f, 0.17f), 1.65f); // #FF9E2C

	private static final EntityDataAccessor<Integer> DATA_ATTACK_STATE =
		SynchedEntityData.defineId(CathedralKingEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ATTACK_START_AGE =
		SynchedEntityData.defineId(CathedralKingEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_LOCKED_YAW =
		SynchedEntityData.defineId(CathedralKingEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> DATA_PLUNGE_LANDED =
		SynchedEntityData.defineId(CathedralKingEntity.class, EntityDataSerializers.BOOLEAN);

	private double homeX = Double.NaN;
	private double homeY = Double.NaN;
	private double homeZ = Double.NaN;

	// Per-skill cooldowns + global cooldown (15-25 ticks between skills)
	private int globalCooldown = 20;
	private int slashCooldown = 0;
	private int slamCooldown = 25;
	private int plungeCooldown = 70;
	private int pillarCooldown = 95;
	private int lastSkillUsed = ATTACK_NONE;

	// Client-side local start tick synced cleanly upon state packet arrival (prevents server/client age drift!)
	private int clientAttackStartAge = 0;
	private int lastSyncedAttackState = ATTACK_NONE;
	private int lastSyncedStartAge = -1;

	public CathedralKingEntity(EntityType<? extends Monster> entityType, Level level) {
		super(entityType, level, entityType.getDescription(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_10, false);
		this.xpReward = 400;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 1000.0)
			.add(Attributes.ATTACK_DAMAGE, 12.0)
			.add(Attributes.ARMOR, 14.0)
			.add(Attributes.ARMOR_TOUGHNESS, 6.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.92)
			.add(Attributes.MOVEMENT_SPEED, 0.30)
			.add(Attributes.FOLLOW_RANGE, 48.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ATTACK_STATE, ATTACK_NONE);
		builder.define(DATA_ATTACK_START_AGE, 0);
		builder.define(DATA_LOCKED_YAW, 0.0f);
		builder.define(DATA_PLUNGE_LANDED, false);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);
		if (this.level().isClientSide) {
			if (DATA_ATTACK_STATE.equals(key) || DATA_ATTACK_START_AGE.equals(key)) {
				int state = this.entityData.get(DATA_ATTACK_STATE);
				int srvStart = this.entityData.get(DATA_ATTACK_START_AGE);
				if (state != ATTACK_NONE && (state != this.lastSyncedAttackState || srvStart != this.lastSyncedStartAge)) {
					if (state == ATTACK_SKYFALL_PLUNGE && this.entityData.get(DATA_PLUNGE_LANDED)) {
						this.clientAttackStartAge = this.tickCount - 34;
					} else {
						this.clientAttackStartAge = this.tickCount;
					}
				}
				this.lastSyncedAttackState = state;
				this.lastSyncedStartAge = srvStart;
			} else if (DATA_PLUNGE_LANDED.equals(key)) {
				if (this.entityData.get(DATA_PLUNGE_LANDED) && this.entityData.get(DATA_ATTACK_STATE) == ATTACK_SKYFALL_PLUNGE) {
					// Immediately snap client animation to the ground-impact frame (t = 34) on exact touchdown tick!
					this.clientAttackStartAge = this.tickCount - 34;
				}
			}
		}
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new KingCombatGoal(this));
		this.goalSelector.addGoal(5, new KingThroneGuardGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 24.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				LivingEntity attacker = CathedralKingEntity.this.getLastHurtByMob();
				if (isCathedralAlly(attacker)) {
					return false;
				}
				return super.canUse();
			}
		});
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	public static boolean isCathedralAlly(Entity entity) {
		return entity instanceof CathedralKingEntity
			|| entity instanceof Zombie
			|| entity instanceof Skeleton
			|| entity instanceof WitherSkeleton;
	}

	public int getAttackState() {
		return this.entityData.get(DATA_ATTACK_STATE);
	}

	public int getAttackStartAge() {
		return this.level().isClientSide ? this.clientAttackStartAge : this.entityData.get(DATA_ATTACK_START_AGE);
	}

	public float getLockedYaw() {
		return this.entityData.get(DATA_LOCKED_YAW);
	}

	public void setLockedYaw(float yaw) {
		this.entityData.set(DATA_LOCKED_YAW, yaw);
	}

	public void beginAttackState(int state) {
		this.entityData.set(DATA_PLUNGE_LANDED, false);
		this.entityData.set(DATA_ATTACK_START_AGE, this.tickCount);
		this.entityData.set(DATA_ATTACK_STATE, state);
		this.setLockedYaw(this.getYRot());
	}

	public void markPlungeLanded() {
		this.entityData.set(DATA_ATTACK_START_AGE, this.tickCount - 34);
		this.entityData.set(DATA_PLUNGE_LANDED, true);
	}

	public void endAttackState() {
		this.entityData.set(DATA_PLUNGE_LANDED, false);
		this.entityData.set(DATA_ATTACK_STATE, ATTACK_NONE);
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
	public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	public boolean doHurtTarget(Entity target) {
		this.swing(InteractionHand.MAIN_HAND);
		return super.doHurtTarget(target);
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		if (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_FALL)) {
			return false;
		}
		if (isCathedralAlly(source.getEntity())) {
			return false;
		}
		// Zero skill-phase invulnerability or artificial hit delay — player attacks register immediately during all 4 skills!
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
	public void die(DamageSource damageSource) {
		this.endAttackState();
		super.die(damageSource);
	}

	@Override
	public void aiStep() {
		super.aiStep();

		if (this.level().isClientSide) {
			// Ambient ashen smoke & golden ember motes rising around the boss
			boolean active = this.getAttackState() != ATTACK_NONE;
			if (this.random.nextInt(active ? 2 : 5) == 0) {
				double px = this.getX() + (this.random.nextDouble() - 0.5) * 1.9;
				double py = this.getY() + 0.6 + this.random.nextDouble() * 2.4;
				double pz = this.getZ() + (this.random.nextDouble() - 0.5) * 1.9;
				this.level().addParticle(ParticleTypes.SMOKE, px, py, pz, 0.0, 0.03, 0.0);
			}
			if (this.random.nextInt(active ? 2 : 6) == 0) {
				double px = this.getX() + (this.random.nextDouble() - 0.5) * 1.9;
				double py = this.getY() + 0.9 + this.random.nextDouble() * 2.3;
				double pz = this.getZ() + (this.random.nextDouble() - 0.5) * 1.9;
				this.level().addParticle(ParticleTypes.END_ROD, px, py, pz, 0.0, 0.035, 0.0);
			}
			// Keep locked yaw crisp on client during Skill 4 telegraph + 160-deg arc cleave (ticks 20..56)
			if (this.getAttackState() == ATTACK_LIGHT_PILLAR_CLEAVE) {
				int elapsed = this.tickCount - this.clientAttackStartAge;
				if (elapsed >= 20 && elapsed <= 56) {
					float locked = this.getLockedYaw();
					this.setYRot(locked);
					this.yBodyRot = locked;
					this.yHeadRot = locked;
				}
			}
		} else {
			if (Double.isNaN(this.homeX)) {
				this.setHomeAnchor(this.getX(), this.getY(), this.getZ());
			}

			if (this.globalCooldown > 0) this.globalCooldown--;
			if (this.slashCooldown > 0) this.slashCooldown--;
			if (this.slamCooldown > 0) this.slamCooldown--;
			if (this.plungeCooldown > 0) this.plungeCooldown--;
			if (this.pillarCooldown > 0) this.pillarCooldown--;
		}
	}

	void faceTargetSmoothly(LivingEntity target, float lerpFactor) {
		double dx = target.getX() - this.getX();
		double dz = target.getZ() - this.getZ();
		float targetYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
		float newYaw = Mth.rotLerp(lerpFactor, this.getYRot(), targetYaw);
		this.setYRot(newYaw);
		this.yBodyRot = newYaw;
		this.yHeadRot = newYaw;
	}

	void lockFacingToYaw(float yaw) {
		this.setYRot(yaw);
		this.yBodyRot = yaw;
		this.yHeadRot = yaw;
		this.yRotO = yaw;
		this.yBodyRotO = yaw;
		this.yHeadRotO = yaw;
	}

	private List<LivingEntity> findValidTargets(AABB box) {
		return this.level().getEntitiesOfClass(
			LivingEntity.class,
			box,
			e -> e.isAlive()
				&& e != this
				&& !isCathedralAlly(e)
				&& (e == this.getTarget() || (e instanceof Player p && !p.isCreative() && !p.isSpectator()))
		);
	}

	/**
	 * Instant-registration boss skill damage helper:
	 * - Clears target.invulnerableTime = 0 (Yarn: timeUntilRegen) BEFORE hurt() so rapid multi-hit combos
	 *   and prior fire/knockback ticks NEVER swallow or delay boss skill damage!
	 * - Immediately applies knockback velocity and sets target.hurtMarked = true (Yarn: velocityModified)
	 *   so client receives instant knockback sync on the very same tick.
	 * - Applies fire strictly AFTER primary damage (never right before another combo hit).
	 */
	boolean dealBossSkillDamage(LivingEntity target, float amount, Vec3 knockback, int fireSecondsAfter) {
		if (target == null || !target.isAlive() || this.level().isClientSide) {
			return false;
		}
		target.invulnerableTime = 0;
		boolean applied = target.hurt(this.damageSources().mobAttack(this), amount);
		if (applied) {
			if (knockback != null) {
				target.setDeltaMovement(knockback);
				target.hurtMarked = true;
			}
			if (fireSecondsAfter > 0) {
				target.igniteForSeconds(fireSecondsAfter);
			}
		}
		return applied;
	}

	// =========================================================================
	// SKILL 1: RADIANT SLASH — Fast 1.95 b/t X-Cross Slash + Instant 4.5-Block Melee Cleave
	// =========================================================================
	void fireRadiantSlash(LivingEntity target, float slashRollDeg, boolean secondSlash) {
		this.swing(InteractionHand.MAIN_HAND);
		this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.45f, secondSlash ? 1.55f : 1.40f);
		this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.35f, secondSlash ? 1.35f : 1.15f);
		this.playSound(SoundEvents.BLAZE_SHOOT, 1.05f, secondSlash ? 1.25f : 1.10f);

		float yawRad = this.getYRot() * Mth.DEG_TO_RAD;
		Vec3 fwd = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		Vec3 spawnOrigin = this.position().add(fwd.scale(1.6)).add(0.0, 1.75, 0.0);

		Vec3 aimDir = fwd;
		if (target != null && target.isAlive()) {
			Vec3 targetMid = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
			Vec3 delta = targetMid.subtract(spawnOrigin);
			if (delta.lengthSqr() > 0.04) {
				aimDir = delta.normalize();
			}
		}

		float baseDmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
		RadiantSlashEntity slash = new RadiantSlashEntity(
			this.level(),
			this,
			spawnOrigin,
			aimDir,
			slashRollDeg,
			baseDmg * (secondSlash ? 1.05f : 0.95f)
		);
		this.level().addFreshEntity(slash);

		// Instant close-range melee cleave (r <= 4.5 blocks) right at slash ticks 11 & 21 (zero i-frame swallow!)
		AABB closeBox = this.getBoundingBox().inflate(4.5, 2.0, 4.5);
		for (LivingEntity victim : this.findValidTargets(closeBox)) {
			if (this.distanceTo(victim) > 4.5f) {
				continue;
			}
			Vec3 toV = victim.position().subtract(this.position());
			double horiz = Math.hypot(toV.x, toV.z);
			if (horiz > 0.1 && (toV.x / horiz) * fwd.x + (toV.z / horiz) * fwd.z < -0.15) {
				continue;
			}
			Vec3 kb = horiz > 0.05
				? victim.getDeltaMovement().add((toV.x / horiz) * 0.48, 0.18, (toV.z / horiz) * 0.48)
				: new Vec3(0.0, 0.18, 0.0);
			this.dealBossSkillDamage(victim, baseDmg * 0.85f, kb, 0);
		}
	}

	// =========================================================================
	// SKILL 2: GROUND SLAM — Instant 7.0-Block AoE at Tick 21 + Visual Shockwave Ring (<= 48 p/t)
	// =========================================================================
	void spawnGroundSlamChargeParticles() {
		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		double tipX = this.getX();
		double tipY = this.getY() + 3.8;
		double tipZ = this.getZ();
		for (int i = 0; i < 4; i++) {
			double ang = this.random.nextDouble() * Mth.TWO_PI;
			double rad = 1.2 + this.random.nextDouble() * 1.4;
			double sy = tipY + (this.random.nextDouble() - 0.5) * 1.2;
			double sx = tipX + Math.cos(ang) * rad;
			double sz = tipZ + Math.sin(ang) * rad;
			serverLevel.sendParticles(ParticleTypes.END_ROD, sx, sy, sz, 1, 0.0, 0.0, 0.0, 0.02);
			serverLevel.sendParticles(DUST_GOLD_WARM, sx, sy, sz, 1, 0.08, 0.08, 0.08, 0.01);
		}
	}

	void triggerGroundSlamInstantDamage(Vec3 center) {
		double maxRad = 7.0;
		float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.25f;
		AABB box = new AABB(
			center.x - maxRad - 0.5, center.y - 1.8, center.z - maxRad - 0.5,
			center.x + maxRad + 0.5, center.y + 3.2, center.z + maxRad + 0.5
		);
		for (LivingEntity victim : this.findValidTargets(box)) {
			double d = Math.hypot(victim.getX() - center.x, victim.getZ() - center.z);
			if (d <= maxRad) {
				double pushX = d > 0.05 ? ((victim.getX() - center.x) / d) * 0.78 : 0.0;
				double pushZ = d > 0.05 ? ((victim.getZ() - center.z) / d) * 0.78 : 0.0;
				Vec3 kb = new Vec3(pushX, 0.45, pushZ);
				this.dealBossSkillDamage(victim, dmg, kb, 0);
			}
		}
		if (this.level() instanceof ServerLevel serverLevel) {
			serverLevel.sendParticles(ParticleTypes.FLASH, center.x, center.y + 0.4, center.z, 1, 0.0, 0.0, 0.0, 0.0);
		}
	}

	void tickGroundSlamShockwaveVfx(Vec3 center, int waveTick) {
		// Pure visual expanding shockwave ring (ticks 21..28, <= 44 particles/tick)
		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		float prog = Mth.clamp(waveTick / 7.0f, 0.0f, 1.0f);
		double radius = Mth.lerp(prog, 1.6, 7.0);

		BlockPos groundPos = BlockPos.containing(center.x, center.y - 0.5, center.z);
		BlockState groundState = this.level().getBlockState(groundPos);
		if (groundState.isAir()) {
			groundState = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
		}
		BlockParticleOption blockDust = new BlockParticleOption(ParticleTypes.BLOCK, groundState);

		int ringPoints = 16;
		for (int i = 0; i < ringPoints; i++) {
			double ang = (Mth.TWO_PI * i) / ringPoints + waveTick * 0.18;
			double px = center.x + Math.cos(ang) * radius;
			double pz = center.z + Math.sin(ang) * radius;
			double py = center.y + 0.25;
			serverLevel.sendParticles(blockDust, px, py + 0.15, pz, 1, 0.14, 0.20, 0.14, 0.12);
			if ((i & 1) == 0) {
				serverLevel.sendParticles(ParticleTypes.FLAME, px, py + 0.10, pz, 1, 0.08, 0.12, 0.08, 0.03);
				serverLevel.sendParticles(ParticleTypes.END_ROD, px, py + 0.25, pz, 1, 0.06, 0.15, 0.06, 0.05);
			} else {
				serverLevel.sendParticles(DUST_GOLD_WARM, px, py + 0.30, pz, 1, 0.10, 0.10, 0.10, 0.02);
			}
		}
	}

	// =========================================================================
	// SKILL 3: SKYFALL PLUNGE — Instant Touchdown Explosion (r = 8.5) + Capped 3D Dome & Pillar (<= 54 p/t)
	// =========================================================================
	void spawnPlungeWarningCircle(Vec3 landingCenter, float chargeRatio) {
		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		double outerR = 8.0;
		double innerR = Mth.lerp(chargeRatio, 1.5, outerR);
		int pts = 24;
		for (int i = 0; i < pts; i++) {
			double ang = (Mth.TWO_PI * i) / pts;
			double ox = landingCenter.x + Math.cos(ang) * outerR;
			double oz = landingCenter.z + Math.sin(ang) * outerR;
			serverLevel.sendParticles(DUST_RADIANT_FIRE, ox, landingCenter.y + 0.18, oz, 1, 0.05, 0.02, 0.05, 0.0);
			if ((i & 1) == 0) {
				double ix = landingCenter.x + Math.cos(ang) * innerR;
				double iz = landingCenter.z + Math.sin(ang) * innerR;
				serverLevel.sendParticles(ParticleTypes.END_ROD, ix, landingCenter.y + 0.20, iz, 1, 0.03, 0.03, 0.03, 0.01);
			}
		}
	}

	void triggerSkyfallExplosion(Vec3 impactCenter) {
		this.playSound(SoundEvents.TRIDENT_THUNDER.value(), 1.6f, 0.85f);
		this.playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.45f, 0.72f);
		this.playSound(SoundEvents.BEACON_DEACTIVATE, 1.5f, 0.80f);

		if (this.level() instanceof ServerLevel serverLevel) {
			serverLevel.sendParticles(ParticleTypes.FLASH, impactCenter.x, impactCenter.y + 0.8, impactCenter.z, 1, 0.0, 0.0, 0.0, 0.0);
		}

		double maxRad = 8.5;
		float maxDmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.55f;
		AABB box = new AABB(
			impactCenter.x - maxRad, impactCenter.y - 2.0, impactCenter.z - maxRad,
			impactCenter.x + maxRad, impactCenter.y + 5.5, impactCenter.z + maxRad
		);
		for (LivingEntity victim : this.findValidTargets(box)) {
			double dist = victim.position().distanceTo(impactCenter);
			if (dist > maxRad) {
				continue;
			}
			float falloff = Mth.clamp(1.0f - (float) (dist / (maxRad * 1.45)), 0.45f, 1.0f);
			Vec3 away = victim.position().subtract(impactCenter);
			double horiz = Math.hypot(away.x, away.z);
			double kb = 1.65 * falloff;
			Vec3 kbVec = horiz > 0.05
				? new Vec3((away.x / horiz) * kb, 0.62 * falloff + 0.20, (away.z / horiz) * kb)
				: new Vec3(0.0, 0.75, 0.0);
			this.dealBossSkillDamage(victim, maxDmg * falloff, kbVec, 3);
			// Brief 1.5s blindness if standing very close (< 3.5 blocks)
			if (dist < 3.5) {
				victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, true));
			}
		}
	}

	void tickSkyfallDomeVfx(Vec3 center, int domeTick) {
		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		// 12-tick expanding 3D multi-layer light dome + 10-block radiant sky pillar (strictly <= 50 particles/tick!)
		float prog = Mth.clamp(domeTick / 12.0f, 0.0f, 1.0f);
		double domeRad = Mth.lerp(prog, 1.6, 8.5);

		// 3D hemisphere layers (3 clean elevation rings: 14 + 10 + 6 = 30 particles)
		int[] ringCounts = { 14, 10, 6 };
		for (int lat = 0; lat < ringCounts.length; lat++) {
			double elev = (lat / 2.4) * (Mth.HALF_PI * 0.90);
			double ringR = Math.cos(elev) * domeRad;
			double py = center.y + 0.25 + Math.sin(elev) * domeRad * 0.78;
			int pts = ringCounts[lat];
			for (int i = 0; i < pts; i++) {
				double ang = (Mth.TWO_PI * i) / pts + domeTick * 0.18 + lat * 0.40;
				double px = center.x + Math.cos(ang) * ringR;
				double pz = center.z + Math.sin(ang) * ringR;
				if ((i & 1) == 0) {
					serverLevel.sendParticles(DUST_RADIANT_CORE, px, py, pz, 1, 0.08, 0.08, 0.08, 0.02);
				} else {
					serverLevel.sendParticles(DUST_RADIANT_FIRE, px, py, pz, 1, 0.08, 0.08, 0.08, 0.02);
				}
			}
		}

		// 10-block tall sky pillar of golden light (16 particles total -> 46/tick total!)
		for (int h = 0; h <= 10; h += 2) {
			double py = center.y + 0.5 + h * 1.0;
			double spread = 0.28 + (1.0 - prog) * 0.40;
			serverLevel.sendParticles(ParticleTypes.END_ROD, center.x, py, center.z, 2, spread, 0.25, spread, 0.05);
			if ((h % 4) == 0) {
				serverLevel.sendParticles(DUST_RADIANT_CORE, center.x, py, center.z, 1, spread, 0.2, spread, 0.02);
			}
		}
	}

	// =========================================================================
	// SKILL 4: COLOSSAL 18-BLOCK RADIANT GREATSWORD — 4-TICK FAST SWEEP (Ticks 38-41, <= 58 p/t)
	// =========================================================================
	void spawnLightBladeChargeSwirl(int timer) {
		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		float grow = Mth.clamp(timer / 28.0f, 0.1f, 1.0f);
		for (int i = 0; i < 8; i++) {
			double h = 2.6 + this.random.nextDouble() * (15.5 * grow);
			double ang = timer * 0.45 + i * (Mth.TWO_PI / 8.0);
			double rad = 2.0 * (1.0 - 0.55 * (h / 18.5)) + 0.45;
			double px = this.getX() + Math.cos(ang) * rad;
			double pz = this.getZ() + Math.sin(ang) * rad;
			serverLevel.sendParticles(ParticleTypes.END_ROD, px, this.getY() + h, pz, 1, 0.0, 0.10, 0.0, 0.03);
			if ((i & 1) == 0) {
				serverLevel.sendParticles(DUST_GOLD_WARM, px, this.getY() + h, pz, 1, 0.14, 0.14, 0.14, 0.02);
			}
		}
	}

	/** Draws a 19.5-block radius, 220-deg (-110..+110 deg) ground telegraph fan (capped <= 52 particles/tick!). */
	void spawnArcFanTelegraph(float lockedYaw) {
		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		float baseYawRad = lockedYaw * Mth.DEG_TO_RAD;
		double maxR = 19.5;
		double midR = 12.5;
		double py = this.getY() + 0.20;
		// 220-deg rim (step 11 deg = 21 outer + 11 inner = 32 particles)
		for (int i = -10; i <= 10; i++) {
			float angRad = baseYawRad + (i * 11.0f) * Mth.DEG_TO_RAD;
			double dirX = -Mth.sin(angRad);
			double dirZ = Mth.cos(angRad);
			serverLevel.sendParticles(DUST_RADIANT_FIRE, this.getX() + dirX * maxR, py, this.getZ() + dirZ * maxR, 1, 0.12, 0.02, 0.12, 0.0);
			if ((i & 1) == 0) {
				serverLevel.sendParticles(DUST_RADIANT_CORE, this.getX() + dirX * midR, py, this.getZ() + dirZ * midR, 1, 0.12, 0.02, 0.12, 0.0);
			}
		}
		// Side boundary rays at -110 deg and +110 deg (16 particles -> 48 total!)
		for (float edgeDeg : new float[] { -110.0f, 110.0f }) {
			float angRad = baseYawRad + edgeDeg * Mth.DEG_TO_RAD;
			double dirX = -Mth.sin(angRad);
			double dirZ = Mth.cos(angRad);
			for (double d = 2.5; d <= maxR; d += 2.2) {
				serverLevel.sendParticles(DUST_RADIANT_FIRE, this.getX() + dirX * d, py, this.getZ() + dirZ * d, 1, 0.05, 0.02, 0.05, 0.0);
			}
		}
	}

	/**
	 * Tightened 4-tick explosive 220-deg arc sweep across ticks 38..41 (4 x 55 deg = full +110 -> -110 deg,
	 * radius 0..20.0 blocks, |dy| <= 4.5):
	 * - Matches CathedralKingModel's easeOutExpo sweep velocity 1:1 with zero late-hit lag!
	 * - Uses dealBossSkillDamage (invulnerableTime = 0, hurtMarked = true, 4s fire AFTER primary damage)
	 *   + Set<UUID> lightArcHitTargets for exact 1-hit guarantee.
	 * - Server sweep particles capped at ~49/tick (relying on CathedralKingRenderer's 3D world-space arc wave!).
	 */
	void tickArcSlashSweep(float lockedYaw, int sweepTick, Set<UUID> lightArcHitTargets) {
		// sweepTick = 0..3 (ticks 38..41) -> 4 explosive 55-deg slices from +110 deg (right) to -110 deg (left)
		float prog0 = Mth.clamp(sweepTick / 4.0f, 0.0f, 1.0f);
		float prog1 = Mth.clamp((sweepTick + 1) / 4.0f, 0.0f, 1.0f);
		float prevSweepDeg = Mth.lerp(prog0, 110.0f, -110.0f);
		float currentSweepDeg = Mth.lerp(prog1, 110.0f, -110.0f);

		float baseYawRad = lockedYaw * Mth.DEG_TO_RAD;
		// Compact high-impact sweep VFX (~49 particles/tick — zero network/TPS stall!)
		if (this.level() instanceof ServerLevel serverLevel) {
			for (int s = 0; s < 3; s++) {
				float angDeg = Mth.lerp((s + 0.5f) / 3.0f, prevSweepDeg, currentSweepDeg);
				float angRad = baseYawRad + angDeg * Mth.DEG_TO_RAD;
				double dirX = -Mth.sin(angRad);
				double dirZ = Mth.cos(angRad);
				double slashY = this.getY() + 1.35 + (angDeg / 110.0) * 0.85;
				for (double r : new double[] { 6.5, 11.5, 15.5, 19.5 }) {
					double px = this.getX() + dirX * r;
					double pz = this.getZ() + dirZ * r;
					serverLevel.sendParticles(ParticleTypes.END_ROD, px, slashY, pz, 1, 0.30, 0.22, 0.30, 0.08);
					serverLevel.sendParticles(DUST_RADIANT_CORE, px, slashY, pz, 1, 0.35, 0.20, 0.35, 0.03);
					if (r >= 11.5) {
						serverLevel.sendParticles(ParticleTypes.FLAME, px, this.getY() + 0.35, pz, 1, 0.35, 0.20, 0.35, 0.05);
					}
				}
			}
			float midRad = baseYawRad + ((prevSweepDeg + currentSweepDeg) * 0.5f) * Mth.DEG_TO_RAD;
			serverLevel.sendParticles(
				ParticleTypes.FLASH,
				this.getX() - Mth.sin(midRad) * 12.5,
				this.getY() + 1.45,
				this.getZ() + Mth.cos(midRad) * 12.5,
				1, 0.0, 0.0, 0.0, 0.0
			);
		}

		// Server-side hitbox matching 100% of colossal 20.0-block x 220-deg x +/-4.5-block visual arc!
		double maxHitRad = 20.0;
		AABB box = new AABB(
			this.getX() - maxHitRad, this.getY() - 4.8, this.getZ() - maxHitRad,
			this.getX() + maxHitRad, this.getY() + 5.8, this.getZ() + maxHitRad
		);
		float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.85f;
		double fwdX = -Mth.sin(baseYawRad);
		double fwdZ = Mth.cos(baseYawRad);
		double rightX = -fwdZ; // unit vector pointing right (+90 deg)
		double rightZ = fwdX;

		for (LivingEntity victim : this.findValidTargets(box)) {
			if (lightArcHitTargets.contains(victim.getUUID())) {
				continue;
			}
			double dx = victim.getX() - this.getX();
			double dz = victim.getZ() - this.getZ();
			double dy = Math.abs(victim.getY() - this.getY());
			double dist = Math.hypot(dx, dz);
			if (dist > maxHitRad || dy > 4.5) {
				continue;
			}
			double relFwd = dx * fwdX + dz * fwdZ;
			double relRight = dx * rightX + dz * rightZ;
			float relDeg = dist < 1.0 ? 0.0f : (float) (Mth.atan2(relRight, relFwd) * Mth.RAD_TO_DEG);
			if (relDeg <= 110.0f && relDeg >= -110.0f && relDeg >= currentSweepDeg - 16.0f) {
				lightArcHitTargets.add(victim.getUUID());

				// Strong tangential knockback along right -> left arc sweep + upward lift (vy = 0.45)!
				double invD = dist > 0.1 ? (1.0 / dist) : 1.0;
				double radX = dx * invD;
				double radZ = dz * invD;
				double tangLeftX = radZ;
				double tangLeftZ = -radX;
				Vec3 kbVec = new Vec3(
					tangLeftX * 1.35 + radX * 0.75,
					0.45,
					tangLeftZ * 1.35 + radZ * 0.75
				);
				this.dealBossSkillDamage(victim, dmg, kbVec, 4);

				// Immediate visceral hit feedback directly at the struck player's position (25 particles)!
				if (this.level() instanceof ServerLevel serverLevel) {
					double vx = victim.getX();
					double vy = victim.getY() + victim.getBbHeight() * 0.55;
					double vz = victim.getZ();
					serverLevel.sendParticles(ParticleTypes.FLASH, vx, vy, vz, 1, 0.0, 0.0, 0.0, 0.0);
					serverLevel.sendParticles(ParticleTypes.CRIT, vx, vy, vz, 10, 0.50, 0.50, 0.50, 0.25);
					serverLevel.sendParticles(ParticleTypes.END_ROD, vx, vy, vz, 8, 0.45, 0.45, 0.45, 0.18);
					serverLevel.sendParticles(DUST_RADIANT_CORE, vx, vy, vz, 6, 0.50, 0.45, 0.50, 0.05);
				}
				this.level().playSound(
					null, victim.getX(), victim.getY(), victim.getZ(),
					SoundEvents.PLAYER_ATTACK_CRIT, this.getSoundSource(), 1.45f, 0.90f
				);
				this.level().playSound(
					null, victim.getX(), victim.getY(), victim.getZ(),
					SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 1.10f, 1.20f
				);
			}
		}
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (this.hasCustomName()) {
			this.bossBar.setName(this.getDisplayName());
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
		if (!Double.isNaN(this.homeX)) {
			tag.putDouble("HomeX", this.homeX);
			tag.putDouble("HomeY", this.homeY);
			tag.putDouble("HomeZ", this.homeZ);
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.WITHER_SKELETON_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.IRON_GOLEM_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.WITHER_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		this.playSound(SoundEvents.IRON_GOLEM_STEP, 0.90f, 0.65f);
	}

	@Override
	public float getVoicePitch() {
		return 0.58f + (this.random.nextFloat() - 0.5f) * 0.08f;
	}

	// =========================================================================
	// UNIFIED DISTANCE-SMART 4-SKILL BOSS COMBAT AI
	// =========================================================================
	private static final class KingCombatGoal extends Goal {
		private final CathedralKingEntity king;
		private int activeState = ATTACK_NONE;
		private int timer = 0;
		private int repathCooldown = 0;
		private Vec3 impactCenter = Vec3.ZERO;
		private Vec3 plungeTarget = Vec3.ZERO;
		private boolean plungeImpacted = false;
		private int plungeImpactTick = -1;
		private final Set<Integer> skillHitIds = new HashSet<>();
		private final Set<UUID> lightArcHitTargets = new HashSet<>();

		KingCombatGoal(CathedralKingEntity king) {
			this.king = king;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = this.king.getTarget();
			return target != null && target.isAlive();
		}

		@Override
		public boolean canContinueToUse() {
			LivingEntity target = this.king.getTarget();
			return this.king.isAlive() && (this.activeState != ATTACK_NONE || (target != null && target.isAlive()));
		}

		@Override
		public void start() {
			this.activeState = ATTACK_NONE;
			this.timer = 0;
			this.repathCooldown = 0;
		}

		@Override
		public void stop() {
			this.activeState = ATTACK_NONE;
			this.timer = 0;
			this.skillHitIds.clear();
			this.lightArcHitTargets.clear();
			this.king.endAttackState();
		}

		private int pickSkillByDistance(double dist) {
			boolean canSlash  = this.king.slashCooldown <= 0;
			boolean canSlam   = this.king.slamCooldown <= 0;
			boolean canPlunge = this.king.plungeCooldown <= 0;
			boolean canPillar = this.king.pillarCooldown <= 0;
			int last = this.king.lastSkillUsed;

			// Close range (< 5 blocks): prioritize Skill 2 (Ground Slam) and Skill 1 (Radiant Slash)
			if (dist < 5.0) {
				if (canSlam && (last != ATTACK_GROUND_SLAM || !canSlash)) {
					return ATTACK_GROUND_SLAM;
				}
				if (canSlash) {
					return ATTACK_RADIANT_SLASH;
				}
				if (canPillar) {
					return ATTACK_LIGHT_PILLAR_CLEAVE;
				}
				return ATTACK_NONE;
			}

			// Far range (> 8 blocks): prioritize Skill 1 (Radiant Slash) or Skill 3 (Skyfall Plunge)
			if (dist > 8.0) {
				if (canPlunge && dist <= 22.0 && (last != ATTACK_SKYFALL_PLUNGE || !canSlash)) {
					return ATTACK_SKYFALL_PLUNGE;
				}
				if (canSlash && dist <= 26.0) {
					return ATTACK_RADIANT_SLASH;
				}
				if (canPillar && dist <= 14.5) {
					return ATTACK_LIGHT_PILLAR_CLEAVE;
				}
				return ATTACK_NONE;
			}

			// Mid range (5..8 blocks, overlapping 4..12): alternate Skill 4 (Light Pillar Cleave) and Skill 1 (Radiant Slash)
			if (canPillar && last != ATTACK_LIGHT_PILLAR_CLEAVE) {
				return ATTACK_LIGHT_PILLAR_CLEAVE;
			}
			if (canSlash && last != ATTACK_RADIANT_SLASH) {
				return ATTACK_RADIANT_SLASH;
			}
			if (canPillar) {
				return ATTACK_LIGHT_PILLAR_CLEAVE;
			}
			if (canSlash) {
				return ATTACK_RADIANT_SLASH;
			}
			if (canSlam && dist < 6.0) {
				return ATTACK_GROUND_SLAM;
			}
			if (canPlunge) {
				return ATTACK_SKYFALL_PLUNGE;
			}
			return ATTACK_NONE;
		}

		private void beginSkill(int state, LivingEntity target) {
			this.activeState = state;
			this.timer = 0;
			this.skillHitIds.clear();
			this.lightArcHitTargets.clear();
			this.plungeImpacted = false;
			this.plungeImpactTick = -1;
			this.impactCenter = this.king.position();
			this.plungeTarget = target != null ? target.position() : this.king.position();

			this.king.getNavigation().stop();
			if (target != null) {
				this.king.faceTargetSmoothly(target, 0.55f);
			}
			this.king.beginAttackState(state);
			this.king.lastSkillUsed = state;

			if (state == ATTACK_LIGHT_PILLAR_CLEAVE) {
				this.king.playSound(SoundEvents.BEACON_ACTIVATE, 1.45f, 0.90f);
			}
		}

		private void finishSkill() {
			switch (this.activeState) {
				case ATTACK_RADIANT_SLASH -> this.king.slashCooldown = 48;
				case ATTACK_GROUND_SLAM -> this.king.slamCooldown = 68;
				case ATTACK_SKYFALL_PLUNGE -> this.king.plungeCooldown = 130;
				case ATTACK_LIGHT_PILLAR_CLEAVE -> this.king.pillarCooldown = 125;
			}
			this.king.globalCooldown = 15 + this.king.random.nextInt(11); // 15..25 ticks between skills
			this.activeState = ATTACK_NONE;
			this.timer = 0;
			this.skillHitIds.clear();
			this.lightArcHitTargets.clear();
			this.king.endAttackState();
		}

		@Override
		public void tick() {
			LivingEntity target = this.king.getTarget();

			// Idle / Chasing phase between skills
			if (this.activeState == ATTACK_NONE) {
				if (target == null || !target.isAlive()) {
					return;
				}
				this.king.getLookControl().setLookAt(target, 30.0f, 30.0f);
				double dist = this.king.distanceTo(target);

				if (this.king.globalCooldown <= 0 && this.king.hasLineOfSight(target)) {
					int nextSkill = this.pickSkillByDistance(dist);
					if (nextSkill != ATTACK_NONE) {
						this.beginSkill(nextSkill, target);
						return;
					}
				}

				if (this.repathCooldown > 0) {
					this.repathCooldown--;
				}
				if (dist > 3.6 && this.repathCooldown <= 0) {
					this.king.getNavigation().moveTo(target, 1.12);
					this.repathCooldown = 6;
				} else if (dist <= 3.6) {
					this.king.getNavigation().stop();
					this.king.faceTargetSmoothly(target, 0.25f);
				}
				return;
			}

			// Active Skill Execution
			this.timer++;
			switch (this.activeState) {
				case ATTACK_RADIANT_SLASH -> this.tickRadiantSlash(target);
				case ATTACK_GROUND_SLAM -> this.tickGroundSlam(target);
				case ATTACK_SKYFALL_PLUNGE -> this.tickSkyfallPlunge(target);
				case ATTACK_LIGHT_PILLAR_CLEAVE -> this.tickLightPillarCleave(target);
			}
		}

		// Skill 1 (42 ticks): instant slash #1 (+25°) at tick 11, slash #2 (-25°) at tick 21
		private void tickRadiantSlash(LivingEntity target) {
			if (target != null && target.isAlive() && this.timer <= 22) {
				this.king.getLookControl().setLookAt(target, 30.0f, 30.0f);
				this.king.faceTargetSmoothly(target, 0.30f);
			}
			if (this.timer == 11) {
				this.king.fireRadiantSlash(target, 25.0f, false);
			} else if (this.timer == 21) {
				this.king.fireRadiantSlash(target, -25.0f, true);
			}
			if (this.timer >= DURATION_RADIANT_SLASH) {
				this.finishSkill();
			}
		}

		// Skill 2 (46 ticks): 0-17t charge, instant full 7.0-block AoE damage at tick 21, visual shockwave ring 21-28t
		private void tickGroundSlam(LivingEntity target) {
			if (this.timer < 18) {
				if (target != null && target.isAlive()) {
					this.king.getLookControl().setLookAt(target, 25.0f, 25.0f);
					this.king.faceTargetSmoothly(target, 0.22f);
				}
				this.king.spawnGroundSlamChargeParticles();
			} else if (this.timer == 18) {
				this.king.setLockedYaw(this.king.getYRot());
				this.king.playSound(SoundEvents.IRON_GOLEM_ATTACK, 1.35f, 0.72f);
			} else {
				this.king.lockFacingToYaw(this.king.getLockedYaw());
			}

			if (this.timer == 21) {
				float yawRad = this.king.getLockedYaw() * Mth.DEG_TO_RAD;
				this.impactCenter = this.king.position().add(-Mth.sin(yawRad) * 2.2, 0.0, Mth.cos(yawRad) * 2.2);
				this.king.swing(InteractionHand.MAIN_HAND);
				this.king.playSound(SoundEvents.ANVIL_LAND, 1.25f, 0.65f);
				this.king.playSound(SoundEvents.GENERIC_EXPLODE.value(), 0.85f, 0.82f);
				// Instant full-radius 7.0-block AoE hit right on sword ground contact (ZERO 8-tick lag!)
				this.king.triggerGroundSlamInstantDamage(this.impactCenter);
			}
			if (this.timer >= 21 && this.timer <= 28) {
				this.king.tickGroundSlamShockwaveVfx(this.impactCenter, this.timer - 21);
			}
			if (this.timer >= DURATION_GROUND_SLAM) {
				this.finishSkill();
			}
		}

		// Skill 3 (64 ticks): 0-10t crouch, 10-23t leap + warning ring, descent checks onGround() EVERY tick
		//   (timer >= 16 && vy <= 0) -> instant touchdown lock, client anim snap to t=34 & 8.5-block explosion!
		private void tickSkyfallPlunge(LivingEntity target) {
			this.king.fallDistance = 0.0f;

			if (this.timer < 10) {
				if (target != null && target.isAlive()) {
					this.king.faceTargetSmoothly(target, 0.35f);
					this.plungeTarget = target.position();
				}
			} else if (this.timer == 10) {
				if (target != null && target.isAlive()) {
					this.plungeTarget = target.position();
				}
				double dx = this.plungeTarget.x - this.king.getX();
				double dz = this.plungeTarget.z - this.king.getZ();
				double dist = Math.hypot(dx, dz);
				double speed = Mth.clamp(dist / 15.0, 0.25, 1.05);
				double vx = dist > 0.1 ? (dx / dist) * speed : 0.0;
				double vz = dist > 0.1 ? (dz / dist) * speed : 0.0;
				this.king.setDeltaMovement(vx, 1.15, vz);
				this.king.hasImpulse = true;
				this.king.playSound(SoundEvents.BLAZE_SHOOT, 1.35f, 0.85f);
				this.king.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.3f, 0.70f);
			} else if (!this.plungeImpacted) {
				if (this.timer < 24) {
					if (target != null && target.isAlive()) {
						this.king.faceTargetSmoothly(target, 0.20f);
						this.plungeTarget = this.plungeTarget.lerp(target.position(), 0.22);
					}
					this.king.spawnPlungeWarningCircle(this.plungeTarget, (this.timer - 10) / 14.0f);
				} else {
					// Plunge straight downward into landing point (24..34t)
					double dx = this.plungeTarget.x - this.king.getX();
					double dz = this.plungeTarget.z - this.king.getZ();
					double vx = Mth.clamp(dx * 0.22, -0.55, 0.55);
					double vz = Mth.clamp(dz * 0.22, -0.55, 0.55);
					this.king.setDeltaMovement(vx, -1.65, vz);
					this.king.hasImpulse = true;
					this.king.spawnPlungeWarningCircle(this.plungeTarget, 1.0f);
				}

				// Check ground touchdown EVERY tick during descent (or fallback at tick 34) -> ZERO landing hit delay!
				boolean touchedGround = this.timer >= 16 && this.king.getDeltaMovement().y <= 0.0 && this.king.onGround();
				if (touchedGround || this.timer >= 34) {
					this.plungeImpacted = true;
					this.timer = 34;
					this.plungeImpactTick = 34;
					this.impactCenter = this.king.position();
					this.king.setDeltaMovement(Vec3.ZERO);
					this.king.hasImpulse = false;
					this.king.markPlungeLanded();
					this.king.swing(InteractionHand.MAIN_HAND);
					this.king.triggerSkyfallExplosion(this.impactCenter);
				}
			} else {
				// Lock boss planted in kneeling plunge pose while 12-tick 3D radiant dome + sky pillar bursts!
				this.king.setDeltaMovement(0.0, Math.min(0.0, this.king.getDeltaMovement().y), 0.0);
				int domeTick = this.timer - this.plungeImpactTick;
				if (domeTick >= 0 && domeTick <= 12) {
					this.king.tickSkyfallDomeVfx(this.impactCenter, domeTick);
				}
			}

			if (this.timer >= DURATION_SKYFALL_PLUNGE) {
				this.finishSkill();
			}
		}

		// Skill 4 (72 ticks): 0-28t raise & charge (18-36t 19.5-block 220-deg fan telegraph + LOCK_YAW from t=20),
		//   28-38t right windup, 38-41t explosive 4-tick 220-deg sweep (4 x 55 deg, 20-block radius), 42-72t hold & recovery
		private void tickLightPillarCleave(LivingEntity target) {
			if (this.timer <= 20) {
				if (target != null && target.isAlive()) {
					this.king.getLookControl().setLookAt(target, 20.0f, 20.0f);
					this.king.faceTargetSmoothly(target, 0.16f);
				}
				this.king.setLockedYaw(this.king.getYRot());
				this.king.spawnLightBladeChargeSwirl(this.timer);
				if (this.timer >= 18) {
					this.king.spawnArcFanTelegraph(this.king.getLockedYaw());
				}
			} else {
				float locked = this.king.getLockedYaw();
				this.king.lockFacingToYaw(locked);
				if (this.timer <= 36) {
					if (this.timer < 28) {
						this.king.spawnLightBladeChargeSwirl(this.timer);
					}
					if ((this.timer & 1) == 0) {
						this.king.spawnArcFanTelegraph(locked);
					}
					if (this.timer == 30) {
						this.king.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.35f, 0.55f);
					}
				}
			}

			if (this.timer == 38) {
				this.king.swing(InteractionHand.MAIN_HAND);
				this.king.playSound(SoundEvents.WARDEN_SONIC_BOOM, 1.35f, 0.88f);
				this.king.playSound(SoundEvents.TRIDENT_THUNDER.value(), 1.55f, 1.00f);
				this.king.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.65f, 0.58f);
			}

			if (this.timer >= 38 && this.timer <= 41) {
				this.king.tickArcSlashSweep(this.king.getLockedYaw(), this.timer - 38, this.lightArcHitTargets);
			}

			if (this.timer >= DURATION_LIGHT_PILLAR_CLEAVE) {
				this.finishSkill();
			}
		}
	}

	// =========================================================================
	// RETURN TO GRAND CATHEDRAL CROSSING WHEN IDLE
	// =========================================================================
	private static final class KingThroneGuardGoal extends Goal {
		private final CathedralKingEntity king;

		KingThroneGuardGoal(CathedralKingEntity king) {
			this.king = king;
			this.setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			if (this.king.getTarget() != null || this.king.getAttackState() != ATTACK_NONE || Double.isNaN(this.king.homeX)) {
				return false;
			}
			return this.king.distanceToSqr(this.king.homeX, this.king.homeY, this.king.homeZ) > 16.0;
		}

		@Override
		public void start() {
			this.king.getNavigation().moveTo(this.king.homeX, this.king.homeY, this.king.homeZ, 0.92);
		}

		@Override
		public boolean canContinueToUse() {
			return this.king.getTarget() == null
				&& this.king.getAttackState() == ATTACK_NONE
				&& !this.king.getNavigation().isDone();
		}
	}
}

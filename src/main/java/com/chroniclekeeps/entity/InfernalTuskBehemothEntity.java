package com.chroniclekeeps.entity;

import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Sovereign Boss of {@code chroniclekeeps:crimson_citadel} (Crimson Forest — Nether) —
 * <b>Hỏa Ngục Hoglin Chiến Thú (Infernal Tusk Behemoth)</b> ({@code chroniclekeeps:infernal_tusk_behemoth}).
 *
 * <ul>
 *   <li>Single-phase grounded Nether Hoglin war-beast (NO Phase 2): {@code 2.0f} uniform scale, {@code 3.6f x 3.0f} hitbox, {@code inWall}, fall &amp; {@code fireImmune()} immunity.</li>
 *   <li>Strict Client/Server isolation: ZERO {@code net.minecraft.client.*} imports.</li>
 *   <li>ZERO block destruction, ZERO floor magic circles, ZERO keyframes on {@code head}.</li>
 *   <li>4 Pure-Physical Combat Skills interleaved with Vanilla 1.21.1 particles:
 *     <ol>
 *       <li><b>Húc Ngà Dung Nham (3-Hit Combo)</b> ({@code attack_tusk_gore}): Relentless 3-step advancing molten-tusk gore chain (L-gore {@code 0.5s} -> R-gore {@code 1.2s} -> deep-telegraph upward launch finisher {@code 1.9s} with {@code GUST} + {@code LAVA} + {@code SWEEP_ATTACK} + 3s fire + camera shake).</li>
 *       <li><b>Chiến Thú Húc Đổ</b> ({@code attack_crimson_charge}): {@code 0.7s} hoof-scrape telegraph ({@code FLAME} + {@code SMOKE}) -> high-speed 12–14b straight bull-charge knocking back targets in path ({@code GUST} + {@code FLAME}).</li>
 *       <li><b>Địa Chấn Hỏa Ngục</b> ({@code attack_magma_stomp}): Rear up &amp; double-forepaw smash ({@code GUST_EMITTER_LARGE} + {@code LAVA} + blackstone {@code BlockParticleOption} debris + camera shake) + 3-way fan of terrain-hugging 3D {@link InfernalMagmaSpikeEntity} pillars ({@code ±3} blocks, zero block breaking).</li>
 *       <li><b>Chùy Đuôi Quét 360°</b> ({@code attack_mace_tail_whip}): Full {@code 360°} body spin whipping the magma mace-tail ({@code SWEEP_ATTACK} + {@code FLAME} ring + heavy radial knockback).</li>
 *     </ol>
 *   </li>
 * </ul>
 */
public class InfernalTuskBehemothEntity extends BaseDungeonBossEntity implements GeoEntity {
	private static final EntityDataAccessor<Integer> DATA_ACTION_STATE =
		SynchedEntityData.defineId(InfernalTuskBehemothEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_NONCE =
		SynchedEntityData.defineId(InfernalTuskBehemothEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_SPRINTING_GAIT =
		SynchedEntityData.defineId(InfernalTuskBehemothEntity.class, EntityDataSerializers.BOOLEAN);

	public static final int ACTION_NONE           = 0;
	public static final int ACTION_TUSK_GORE      = 1;
	public static final int ACTION_CRIMSON_CHARGE = 2;
	public static final int ACTION_MAGMA_STOMP    = 3;
	public static final int ACTION_MACE_TAIL_WHIP = 4;

	// Skill timelines (1:1 synced with infernal_tusk_behemoth.animation.json)
	private static final int GORE_HIT1_TICK       = 10; // 0.50s 1st advancing gore (forward-left)
	private static final int GORE_HIT2_TICK       = 24; // 1.20s 2nd advancing gore (forward-right)
	private static final int GORE_FINISHER_WARN   = 32; // 1.60s 0.30s deep telegraph crouch before finisher
	private static final int GORE_HIT3_TICK       = 38; // 1.90s 3rd heavy center uppercut finisher
	private static final int GORE_TOTAL_TICKS     = 51; // 2.55s

	private static final int CHARGE_WINDUP_TICKS  = 14; // 0.70s hoof-scrape telegraph
	private static final int CHARGE_RUSH_END_TICK = 35; // 1.75s end of 12-14b bull-charge
	private static final int CHARGE_TOTAL_TICKS   = 44; // 2.20s

	private static final int STOMP_IMPACT_TICK    = 16; // 0.80s double-forepaw smash
	private static final int STOMP_TOTAL_TICKS    = 36; // 1.80s

	private static final int WHIP_HIT1_TICK       = 13; // 0.65s first half of 360° mace-tail sweep
	private static final int WHIP_HIT2_TICK       = 18; // 0.90s second half of 360° sweep
	private static final int WHIP_TOTAL_TICKS     = 31; // 1.55s

	// Cooldowns (ticks)
	private static final int CD_TUSK_GORE         = 95;  // 4.75s (3-hit advancing combo)
	private static final int CD_CRIMSON_CHARGE    = 175; // 8.75s
	private static final int CD_MAGMA_STOMP       = 185; // 9.25s
	private static final int CD_MACE_TAIL_WHIP    = 125; // 6.25s

	private static final BlockParticleOption BLACKSTONE_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLACKSTONE.defaultBlockState());
	private static final BlockParticleOption GILDED_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.GILDED_BLACKSTONE.defaultBlockState());

	// GeckoLib 4 Animations (ZERO keyframes on `head`)
	private static final RawAnimation ANIM_IDLE           = RawAnimation.begin().thenLoop("animation.infernal_tusk_behemoth.idle");
	private static final RawAnimation ANIM_WALK           = RawAnimation.begin().thenLoop("animation.infernal_tusk_behemoth.walk");
	private static final RawAnimation ANIM_RUN            = RawAnimation.begin().thenLoop("animation.infernal_tusk_behemoth.run");
	private static final RawAnimation ANIM_TUSK_GORE      = RawAnimation.begin().thenPlayAndHold("animation.infernal_tusk_behemoth.attack_tusk_gore");
	private static final RawAnimation ANIM_CRIMSON_CHARGE = RawAnimation.begin().thenPlayAndHold("animation.infernal_tusk_behemoth.attack_crimson_charge");
	private static final RawAnimation ANIM_MAGMA_STOMP    = RawAnimation.begin().thenPlayAndHold("animation.infernal_tusk_behemoth.attack_magma_stomp");
	private static final RawAnimation ANIM_MACE_TAIL_WHIP = RawAnimation.begin().thenPlayAndHold("animation.infernal_tusk_behemoth.attack_mace_tail_whip");
	private static final RawAnimation ANIM_DEATH          = RawAnimation.begin().thenPlayAndHold("animation.infernal_tusk_behemoth.death");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private int clientLastActionNonce = -1;

	// Single-phase combat state
	private int actionTimer = 0;
	private int globalSkillLock = 16;
	private int goreCooldown = 12;
	private int chargeCooldown = 70;
	private int stompCooldown = 100;
	private int whipCooldown = 48;

	// Skill 2 (Crimson Charge) state
	private Vec3 chargeDir = Vec3.ZERO;
	private final Set<UUID> chargeHits = new HashSet<>();

	// Skill 3 (Magma Stomp 3-way fan spikes) state
	private int magmaWaveCounter = 0;
	private int activeMagmaWaveId = 0;
	private Vec3 stompOrigin = Vec3.ZERO;
	private float stompCenterYaw = 0.0f;
	private int fanStepsSpawned = 0;
	private final Map<Integer, Set<UUID>> magmaWaveHits = new HashMap<>();

	// Skill 4 (360° Mace Tail Whip) state
	private final Set<UUID> tailWhipHits = new HashSet<>();

	// Crimson Citadel Boss Arena Lock metadata
	private boolean arenaConfigured = false;
	private boolean arenaLocked = false;
	private boolean rewardUnlocked = false;
	private int emptyArenaTicks = 0;
	@Nullable
	private BlockPos homePos = null;
	@Nullable
	private BlockPos arenaMin = null;
	@Nullable
	private BlockPos arenaMax = null;
	private final List<BlockPos> gateInnerBlocks = new ArrayList<>();
	private final List<BlockPos> gateOuterBlocks = new ArrayList<>();
	private final List<BlockPos> chestSealBlocks = new ArrayList<>();

	public InfernalTuskBehemothEntity(EntityType<? extends Monster> type, Level level) {
		super(
			type,
			level,
			Component.translatable("bossbar.chroniclekeeps.infernal_tusk_behemoth"),
			BossEvent.BossBarColor.RED,
			BossEvent.BossBarOverlay.NOTCHED_10,
			false
		);
		this.xpReward = 155;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 440.0)
			.add(Attributes.ATTACK_DAMAGE, 16.0)
			.add(Attributes.MOVEMENT_SPEED, 0.34)
			.add(Attributes.ARMOR, 14.0)
			.add(Attributes.ARMOR_TOUGHNESS, 8.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.92)
			.add(Attributes.FOLLOW_RANGE, 56.0)
			.add(Attributes.STEP_HEIGHT, 2.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ACTION_STATE, ACTION_NONE);
		builder.define(DATA_ACTION_NONCE, 0);
		builder.define(DATA_SPRINTING_GAIT, false);
	}

	public int getActionState() {
		return this.entityData.get(DATA_ACTION_STATE);
	}

	public boolean isSprintingGait() {
		return this.entityData.get(DATA_SPRINTING_GAIT);
	}

	@Override
	protected double getBossBarEnterRange() {
		return 34.0;
	}

	@Override
	protected double getBossBarExitRange() {
		return 44.0;
	}

	@Nullable
	@Override
	protected AABB getBossBarArenaBox() {
		if (this.arenaConfigured && this.arenaMin != null && this.arenaMax != null) {
			return new AABB(
				this.arenaMin.getX(), this.arenaMin.getY(), this.arenaMin.getZ(),
				this.arenaMax.getX() + 1.0, this.arenaMax.getY() + 1.0, this.arenaMax.getZ() + 1.0
			);
		}
		return null;
	}

	public void configureCrimsonArena(
		BlockPos home,
		BlockPos min,
		BlockPos max,
		List<BlockPos> gateInner,
		List<BlockPos> gateOuter,
		List<BlockPos> chestSeals
	) {
		this.arenaConfigured = true;
		this.homePos = home.immutable();
		this.arenaMin = min.immutable();
		this.arenaMax = max.immutable();
		this.gateInnerBlocks.clear();
		for (BlockPos bp : gateInner) this.gateInnerBlocks.add(bp.immutable());
		this.gateOuterBlocks.clear();
		for (BlockPos bp : gateOuter) this.gateOuterBlocks.add(bp.immutable());
		this.chestSealBlocks.clear();
		for (BlockPos bp : chestSeals) this.chestSealBlocks.add(bp.immutable());
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new InfernalTuskCombatGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 30.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	public boolean isInvulnerableTo(DamageSource source) {
		if (source.is(DamageTypes.IN_WALL)
			|| source.is(DamageTypes.FALL)
			|| source.is(DamageTypes.CACTUS)
			|| source.is(DamageTypes.SWEET_BERRY_BUSH)) {
			return true;
		}
		return super.isInvulnerableTo(source);
	}

	@Override
	public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	public boolean fireImmune() {
		return true;
	}

	public boolean markMagmaWaveHit(int waveId, UUID victimUuid) {
		return this.magmaWaveHits.computeIfAbsent(waveId, k -> new HashSet<>()).add(victimUuid);
	}

	private void startAction(int actionState) {
		this.entityData.set(DATA_ACTION_STATE, actionState);
		this.entityData.set(DATA_ACTION_NONCE, this.entityData.get(DATA_ACTION_NONCE) + 1);
		this.actionTimer = 0;
	}

	private void finishAction(int lockTicks) {
		this.entityData.set(DATA_ACTION_STATE, ACTION_NONE);
		this.actionTimer = 0;
		this.globalSkillLock = Math.max(this.globalSkillLock, lockTicks);
	}

	private Vec3 getForwardVec(float yawDeg) {
		float rad = yawDeg * Mth.DEG_TO_RAD;
		return new Vec3(-Mth.sin(rad), 0.0, Mth.cos(rad));
	}

	private Vec3 getTuskOrigin(float yawDeg) {
		Vec3 fwd = getForwardVec(yawDeg);
		return this.position().add(fwd.scale(2.65)).add(0.0, 1.65, 0.0);
	}

	private void faceTargetSmoothly(LivingEntity target, float maxTurnDeg) {
		double dx = target.getX() - this.getX();
		double dz = target.getZ() - this.getZ();
		if (dx * dx + dz * dz < 1.0E-4) {
			return;
		}
		float desiredYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
		float newYaw = Mth.approachDegrees(this.getYRot(), desiredYaw, maxTurnDeg);
		this.setYRot(newYaw);
		this.yBodyRot = newYaw;
		this.yHeadRot = newYaw;
	}

	private boolean isTargetBehindBoss(LivingEntity target) {
		Vec3 fwd = getForwardVec(this.getYRot());
		Vec3 toTgt = target.position().subtract(this.position());
		Vec3 flat = new Vec3(toTgt.x, 0.0, toTgt.z);
		if (flat.lengthSqr() < 1.0E-4) {
			return false;
		}
		return fwd.dot(flat.normalize()) < -0.20;
	}

	@Override
	protected void tickDeath() {
		super.tickDeath();
		if (this.level() instanceof ServerLevel sl && this.deathTime <= 20 && this.deathTime % 3 == 0) {
			sl.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.4, this.getZ(), 6, 1.3, 0.7, 1.3, 0.03);
			sl.sendParticles(ParticleTypes.ASH, this.getX(), this.getY() + 1.8, this.getZ(), 8, 1.5, 0.9, 1.5, 0.02);
		}
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}

		if (this.globalSkillLock > 0) this.globalSkillLock--;
		if (this.goreCooldown > 0) this.goreCooldown--;
		if (this.chargeCooldown > 0) this.chargeCooldown--;
		if (this.stompCooldown > 0) this.stompCooldown--;
		if (this.whipCooldown > 0) this.whipCooldown--;

		// Ambient molten sparks & ash drifting off molten tusks / shroomlight carapace
		if (this.isAlive() && this.tickCount % 7 == 0) {
			Vec3 tusks = getTuskOrigin(this.getYRot());
			sl.sendParticles(ParticleTypes.FLAME, tusks.x, tusks.y, tusks.z, 1, 0.45, 0.25, 0.45, 0.02);
			sl.sendParticles(ParticleTypes.ASH, this.getX(), this.getY() + 2.4, this.getZ(), 2, 1.2, 0.6, 1.2, 0.02);
		}

		// Heavy Hoglin 4-leg footstep ASH + Blackstone BlockParticleOption
		double horizSpeedSq = this.getDeltaMovement().horizontalDistanceSqr();
		boolean sprinting = horizSpeedSq > 0.032 && getActionState() == ACTION_NONE;
		this.entityData.set(DATA_SPRINTING_GAIT, sprinting);
		if (this.onGround() && horizSpeedSq > 0.004 && getActionState() == ACTION_NONE) {
			int stepPeriod = sprinting ? 6 : 10;
			if (this.tickCount % stepPeriod == 0) {
				sl.sendParticles(BLACKSTONE_DEBRIS, this.getX(), this.getY() + 0.14, this.getZ(), sprinting ? 8 : 4, 1.35, 0.12, 1.35, 0.09);
				sl.sendParticles(ParticleTypes.ASH, this.getX(), this.getY() + 0.25, this.getZ(), sprinting ? 10 : 5, 1.35, 0.20, 1.35, 0.03);
				sl.playSound(null, this.blockPosition(), SoundEvents.HOGLIN_STEP, this.getSoundSource(), sprinting ? 1.15f : 0.78f, 0.68f);
			}
		}

		// Tick active single-phase combat skill state machine
		int act = getActionState();
		if (act != ACTION_NONE) {
			this.actionTimer++;
			switch (act) {
				case ACTION_TUSK_GORE -> tickTuskGore(sl);
				case ACTION_CRIMSON_CHARGE -> tickCrimsonCharge(sl);
				case ACTION_MAGMA_STOMP -> tickMagmaStomp(sl);
				case ACTION_MACE_TAIL_WHIP -> tickMaceTailWhip(sl);
				default -> finishAction(10);
			}
		}

		tickCrimsonArena(sl);
	}

	// =========================================================================
	// SKILL 1: HÚC NGÀ DUNG NHAM — 3-HIT ADVANCING COMBO (attack_tusk_gore)
	// Hit 1 (0.50s, L) -> Hit 2 (1.20s, R) -> 0.30s Deep Crouch -> Hit 3 (1.90s, Center Uppercut Launch!)
	// Tracks & steps 2.5–3.5 blocks toward the player on every hit!
	// =========================================================================
	private void triggerTuskGore() {
		startAction(ACTION_TUSK_GORE);
		this.goreCooldown = CD_TUSK_GORE;
		this.getNavigation().stop();
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.HOGLIN_ANGRY, this.getSoundSource(), 1.75f, 0.64f);
		}
	}

	private void tickTuskGore(ServerLevel sl) {
		this.getNavigation().stop();
		LivingEntity target = this.getTarget();

		// Continuously turn to track dodging players between all 3 tusk gore beats!
		boolean trackingWindow = this.actionTimer < GORE_HIT1_TICK
			|| (this.actionTimer > GORE_HIT1_TICK + 2 && this.actionTimer < GORE_HIT2_TICK)
			|| (this.actionTimer > GORE_HIT2_TICK + 2 && this.actionTimer < GORE_HIT3_TICK);
		if (target != null && target.isAlive() && trackingWindow) {
			faceTargetSmoothly(target, 22.0f);
		}

		// Short 2.5–3.5 block closing lunge burst right into each of the 3 strikes (3-tick drive)
		if ((this.actionTimer >= 8 && this.actionTimer <= GORE_HIT1_TICK)
			|| (this.actionTimer >= 22 && this.actionTimer <= GORE_HIT2_TICK)
			|| (this.actionTimer >= 36 && this.actionTimer <= GORE_HIT3_TICK)) {
			applyGoreLungeStep(target, this.actionTimer >= 36);
		}

		// Telegraph sparks: flame/lava drip before Hit 1/2, intense molten flare during 0.30s Hit 3 deep crouch!
		if (this.actionTimer == GORE_FINISHER_WARN) {
			sl.playSound(null, this.blockPosition(), SoundEvents.HOGLIN_ANGRY, this.getSoundSource(), 1.95f, 0.54f);
		}
		if (this.actionTimer >= GORE_FINISHER_WARN && this.actionTimer < GORE_HIT3_TICK) {
			Vec3 tusk = getTuskOrigin(this.getYRot());
			sl.sendParticles(ParticleTypes.LAVA, tusk.x, tusk.y - 0.70, tusk.z, 3, 0.60, 0.25, 0.60, 0.05);
			sl.sendParticles(ParticleTypes.FLAME, tusk.x, tusk.y - 0.55, tusk.z, 6, 0.55, 0.30, 0.55, 0.06);
		} else if ((this.actionTimer < GORE_HIT1_TICK || (this.actionTimer >= 18 && this.actionTimer < GORE_HIT2_TICK))
			&& this.actionTimer % 2 == 0) {
			Vec3 tusk = getTuskOrigin(this.getYRot());
			sl.sendParticles(ParticleTypes.FLAME, tusk.x, tusk.y - 0.55, tusk.z, 3, 0.45, 0.22, 0.45, 0.04);
		}

		if (this.actionTimer == GORE_HIT1_TICK) {
			executeTuskGoreSweep(sl, true);
		} else if (this.actionTimer == GORE_HIT2_TICK) {
			executeTuskGoreSweep(sl, false);
		} else if (this.actionTimer == GORE_HIT3_TICK) {
			executeTuskGoreFinisher(sl);
		}

		if (this.actionTimer >= GORE_TOTAL_TICKS) {
			finishAction(16);
		}
	}

	/** Drives a smooth ~2.5–3.5 block forward step toward the player over 3 ticks without overshooting point-blank foes. */
	private void applyGoreLungeStep(@Nullable LivingEntity target, boolean isFinisher) {
		Vec3 fwd = getForwardVec(this.getYRot());
		double desiredSpeed = isFinisher ? 0.92 : 0.80;
		if (target != null && target.isAlive()) {
			double dist = this.distanceTo(target);
			if (dist < 2.8) {
				desiredSpeed = 0.36;
			} else if (dist > 5.0) {
				desiredSpeed = isFinisher ? 1.06 : 0.94;
			}
		}
		this.setDeltaMovement(fwd.x * desiredSpeed, this.getDeltaMovement().y, fwd.z * desiredSpeed);
		this.hasImpulse = true;
	}

	private void executeTuskGoreSweep(ServerLevel sl, boolean leftSwipe) {
		Vec3 fwd = getForwardVec(this.getYRot());
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
		double sideSign = leftSwipe ? -1.0 : 1.0;

		Vec3 gorePos = this.position().add(fwd.scale(3.05)).add(right.scale(sideSign * 0.55)).add(0.0, 1.75, 0.0);

		for (int i = -1; i <= 1; i++) {
			Vec3 pt = gorePos.add(right.scale(i * 1.15 * sideSign)).add(0.0, i * 0.18, 0.0);
			sl.sendParticles(ParticleTypes.SWEEP_ATTACK, pt.x, pt.y, pt.z, 1, 0.20, 0.18, 0.20, 0.0);
			sl.sendParticles(ParticleTypes.FLAME, pt.x, pt.y, pt.z, 6, 0.45, 0.35, 0.45, 0.08);
		}

		sl.playSound(null, BlockPos.containing(gorePos), SoundEvents.HOGLIN_ATTACK, this.getSoundSource(), 1.85f, leftSwipe ? 0.72f : 0.66f);

		AABB goreBox = new AABB(gorePos, gorePos).inflate(3.5, 2.8, 3.5);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, goreBox)) {
			if (!victim.isAlive() || victim.isSpectator() || victim == this || victim instanceof InfernalTuskBehemothEntity) {
				continue;
			}
			victim.invulnerableTime = 0;
			if (victim.hurt(this.damageSources().mobAttack(this), leftSwipe ? 13.0f : 14.0f)) {
				Vec3 push = fwd.scale(0.55).add(right.scale(-sideSign * 0.32));
				victim.setDeltaMovement(push.x, 0.34, push.z);
				victim.hurtMarked = true;
			}
		}
	}

	private void executeTuskGoreFinisher(ServerLevel sl) {
		Vec3 fwd = getForwardVec(this.getYRot());
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
		Vec3 gorePos = this.position().add(fwd.scale(3.35)).add(0.0, 2.05, 0.0);

		// Heavy combo finisher VFX: GUST + LAVA + SWEEP_ATTACK + FLAME + subtle camera shake!
		sl.sendParticles(ParticleTypes.GUST, gorePos.x, gorePos.y + 0.15, gorePos.z, 2, 0.75, 0.45, 0.75, 0.0);
		for (int i = -1; i <= 1; i++) {
			Vec3 pt = gorePos.add(right.scale(i * 1.15)).add(0.0, i == 0 ? 0.60 : 0.15, 0.0);
			sl.sendParticles(ParticleTypes.SWEEP_ATTACK, pt.x, pt.y, pt.z, 1, 0.24, 0.24, 0.24, 0.0);
		}
		sl.sendParticles(ParticleTypes.LAVA, gorePos.x, gorePos.y, gorePos.z, 22, 1.15, 0.90, 1.15, 0.16);
		sl.sendParticles(ParticleTypes.FLAME, gorePos.x, gorePos.y + 0.35, gorePos.z, 24, 1.15, 0.95, 1.15, 0.15);

		sl.playSound(null, BlockPos.containing(gorePos), SoundEvents.HOGLIN_ATTACK, this.getSoundSource(), 2.00f, 0.58f);
		sl.playSound(null, BlockPos.containing(gorePos), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.80f, 0.64f);
		sl.playSound(null, BlockPos.containing(gorePos), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), this.getSoundSource(), 1.45f, 0.80f);

		GauntletEffectsS2CPacket.sendToNearby(
			sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
			gorePos, 0.72f, 10, 32.0f
		);

		AABB goreBox = new AABB(gorePos, gorePos).inflate(4.1, 3.4, 4.1);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, goreBox)) {
			if (!victim.isAlive() || victim.isSpectator() || victim == this || victim instanceof InfernalTuskBehemothEntity) {
				continue;
			}
			victim.invulnerableTime = 0;
			if (victim.hurt(this.damageSources().mobAttack(this), 20.0f)) {
				// High upward launch + 3s fire burn!
				victim.igniteForSeconds(3.0f);
				victim.setDeltaMovement(fwd.x * 0.78, 0.98, fwd.z * 0.78);
				victim.hurtMarked = true;
			}
		}
	}

	// =========================================================================
	// SKILL 2: CHIẾN THÚ HÚC ĐỔ (attack_crimson_charge)
	// 0.70s hoof-scrape telegraph (FLAME + SMOKE) -> high-speed 12-14b bull-charge
	// knocking back all targets in path (GUST + FLAME)!
	// =========================================================================
	private void triggerCrimsonCharge() {
		startAction(ACTION_CRIMSON_CHARGE);
		this.chargeCooldown = CD_CRIMSON_CHARGE;
		this.chargeHits.clear();
		this.chargeDir = getForwardVec(this.getYRot());
		this.getNavigation().stop();
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.HOGLIN_ANGRY, this.getSoundSource(), 1.95f, 0.56f);
		}
	}

	private void tickCrimsonCharge(ServerLevel sl) {
		LivingEntity target = this.getTarget();

		// Ticks 1..14 (0.70s): Hoof-scrape warning telegraph (FLAME + SMOKE!)
		if (this.actionTimer <= CHARGE_WINDUP_TICKS) {
			this.getNavigation().stop();
			if (target != null && target.isAlive()) {
				faceTargetSmoothly(target, 16.0f);
			}
			Vec3 fwd = getForwardVec(this.getYRot());
			Vec3 hoofPos = this.position().add(fwd.scale(1.8)).add(0.0, 0.25, 0.0);
			sl.sendParticles(ParticleTypes.FLAME, hoofPos.x, hoofPos.y + 0.2, hoofPos.z, 5, 0.85, 0.25, 0.85, 0.06);
			sl.sendParticles(ParticleTypes.SMOKE, hoofPos.x, hoofPos.y + 0.35, hoofPos.z, 6, 0.95, 0.30, 0.95, 0.05);
			if (this.actionTimer == 4 || this.actionTimer == 10) {
				sl.sendParticles(BLACKSTONE_DEBRIS, hoofPos.x, hoofPos.y, hoofPos.z, 8, 0.65, 0.15, 0.65, 0.14);
				sl.playSound(null, this.blockPosition(), SoundEvents.HOGLIN_STEP, this.getSoundSource(), 1.55f, 0.60f);
			}
			if (this.actionTimer == CHARGE_WINDUP_TICKS) {
				// Lock straight charge vector for 12-14 block rampage!
				if (target != null && target.isAlive()) {
					faceTargetSmoothly(target, 180.0f);
					Vec3 diff = target.position().subtract(this.position());
					double d = Math.hypot(diff.x, diff.z);
					this.chargeDir = d > 0.2 ? new Vec3(diff.x / d, 0.0, diff.z / d) : getForwardVec(this.getYRot());
				} else {
					this.chargeDir = getForwardVec(this.getYRot());
				}
				sl.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_ROAR, this.getSoundSource(), 1.90f, 0.78f);
				sl.playSound(null, this.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), this.getSoundSource(), 1.65f, 0.84f);
				sl.sendParticles(ParticleTypes.GUST, this.getX(), this.getY() + 1.2, this.getZ(), 2, 0.9, 0.4, 0.9, 0.0);
			}
			return;
		}

		// Ticks 15..35 (21 ticks * ~0.64 b/t ≈ 13.4 blocks straight bull-charge!)
		if (this.actionTimer <= CHARGE_RUSH_END_TICK) {
			this.getNavigation().stop();
			double rushSpeed = 0.68;
			this.setDeltaMovement(this.chargeDir.x * rushSpeed, this.getDeltaMovement().y, this.chargeDir.z * rushSpeed);
			this.hasImpulse = true;

			// Trailing GUST + FLAME + ASH bull-charge wake
			Vec3 front = this.position().add(this.chargeDir.scale(2.2)).add(0.0, 1.35, 0.0);
			sl.sendParticles(ParticleTypes.FLAME, front.x, front.y, front.z, 8, 1.05, 0.70, 1.05, 0.08);
			if (this.actionTimer % 3 == 0) {
				sl.sendParticles(ParticleTypes.GUST, front.x, front.y, front.z, 1, 0.65, 0.45, 0.65, 0.0);
				sl.sendParticles(BLACKSTONE_DEBRIS, this.getX(), this.getY() + 0.2, this.getZ(), 6, 1.1, 0.14, 1.1, 0.14);
				sl.playSound(null, this.blockPosition(), SoundEvents.HOGLIN_STEP, this.getSoundSource(), 1.35f, 0.72f);
			}

			// Ram & violently knock back every living target along charge path!
			AABB ramBox = this.getBoundingBox().inflate(1.55, 0.85, 1.55).move(this.chargeDir.scale(0.85));
			Vec3 right = new Vec3(-this.chargeDir.z, 0.0, this.chargeDir.x);
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, ramBox)) {
				if (!victim.isAlive() || victim.isSpectator() || victim == this || victim instanceof InfernalTuskBehemothEntity) {
					continue;
				}
				if (!this.chargeHits.add(victim.getUUID())) {
					continue;
				}
				victim.invulnerableTime = 0;
				if (victim.hurt(this.damageSources().mobAttack(this), 20.0f)) {
					victim.igniteForSeconds(3.0f);
					double sideDot = victim.position().subtract(this.position()).dot(right) >= 0.0 ? 1.0 : -1.0;
					Vec3 launch = this.chargeDir.scale(1.35).add(right.scale(sideDot * 0.55));
					victim.setDeltaMovement(launch.x, 0.62, launch.z);
					victim.hurtMarked = true;

					sl.sendParticles(ParticleTypes.GUST, victim.getX(), victim.getY() + 1.0, victim.getZ(), 2, 0.5, 0.4, 0.5, 0.0);
					sl.sendParticles(ParticleTypes.FLAME, victim.getX(), victim.getY() + 1.0, victim.getZ(), 16, 0.7, 0.6, 0.7, 0.12);
					sl.playSound(null, victim.blockPosition(), SoundEvents.WARDEN_ATTACK_IMPACT, this.getSoundSource(), 1.65f, 0.76f);
					GauntletEffectsS2CPacket.sendToNearby(
						sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
						victim.position(), 0.82f, 10, 34.0f
					);
				}
			}
			return;
		}

		// Ticks 36..44: Skidding hoof brake throwing sparks & blackstone dust
		if (this.actionTimer == CHARGE_RUSH_END_TICK + 1) {
			this.setDeltaMovement(this.getDeltaMovement().multiply(0.28, 1.0, 0.28));
			sl.sendParticles(BLACKSTONE_DEBRIS, this.getX(), this.getY() + 0.25, this.getZ(), 14, 1.4, 0.25, 1.4, 0.18);
			sl.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 0.5, this.getZ(), 10, 1.2, 0.35, 1.2, 0.05);
		}

		if (this.actionTimer >= CHARGE_TOTAL_TICKS) {
			finishAction(18);
		}
	}

	// =========================================================================
	// SKILL 3: ĐỊA CHẤN HỎA NGỤC (attack_magma_stomp)
	// Rear up -> double forepaw smash (GUST_EMITTER_LARGE + LAVA + Blackstone debris + Shake)
	// + 3-Way Fan of Terrain-Hugging 3D Blackstone-Magma Spikes (±3 blocks, ZERO block breaking!)
	// =========================================================================
	private void triggerMagmaStomp() {
		startAction(ACTION_MAGMA_STOMP);
		this.stompCooldown = CD_MAGMA_STOMP;
		this.getNavigation().stop();
		this.fanStepsSpawned = 0;
		this.activeMagmaWaveId = ++this.magmaWaveCounter;
		if (this.magmaWaveHits.size() > 16) {
			this.magmaWaveHits.clear();
		}
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_ROAR, this.getSoundSource(), 1.90f, 0.68f);
		}
	}

	private void tickMagmaStomp(ServerLevel sl) {
		this.getNavigation().stop();
		LivingEntity target = this.getTarget();

		// Ticks 1..15 (0.75s): High rear-up telegraph — lava & flame swirl around raised forepaws
		if (this.actionTimer < STOMP_IMPACT_TICK) {
			if (target != null && target.isAlive()) {
				faceTargetSmoothly(target, 12.0f);
			}
			Vec3 fwd = getForwardVec(this.getYRot());
			Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
			double liftY = 1.2 + (this.actionTimer / (double) STOMP_IMPACT_TICK) * 1.9;
			Vec3 lp = this.position().add(fwd.scale(2.2)).add(right.scale(-1.25)).add(0.0, liftY, 0.0);
			Vec3 rp = this.position().add(fwd.scale(2.2)).add(right.scale(1.25)).add(0.0, liftY, 0.0);
			if (this.actionTimer % 2 == 0) {
				sl.sendParticles(ParticleTypes.FLAME, lp.x, lp.y, lp.z, 3, 0.40, 0.35, 0.40, 0.05);
				sl.sendParticles(ParticleTypes.FLAME, rp.x, rp.y, rp.z, 3, 0.40, 0.35, 0.40, 0.05);
				sl.sendParticles(ParticleTypes.LAVA, lp.x, lp.y, lp.z, 1, 0.30, 0.25, 0.30, 0.04);
				sl.sendParticles(ParticleTypes.LAVA, rp.x, rp.y, rp.z, 1, 0.30, 0.25, 0.30, 0.04);
			}
			return;
		}

		// Tick 16 (0.80s): DOUBLE FOREPAW INFERNAL EARTHQUAKE SMASH!
		if (this.actionTimer == STOMP_IMPACT_TICK) {
			Vec3 fwd = getForwardVec(this.getYRot());
			this.stompCenterYaw = this.getYRot();
			this.stompOrigin = this.position().add(fwd.scale(2.8));

			// GUST_EMITTER_LARGE + LAVA + Blackstone BlockParticleOption debris + camera shake (ZERO floor circles!)
			sl.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.stompOrigin.x, this.stompOrigin.y + 0.45, this.stompOrigin.z, 3, 1.05, 0.25, 1.05, 0.0);
			for (int i = 0; i < 24; i++) {
				double ang = (Math.PI * 2.0 * i) / 24.0;
				double rx = Math.cos(ang);
				double rz = Math.sin(ang);
				sl.sendParticles(BLACKSTONE_DEBRIS, this.stompOrigin.x + rx * 2.2, this.stompOrigin.y + 0.30, this.stompOrigin.z + rz * 2.2, 4, 0.45, 0.28, 0.45, 0.22);
				sl.sendParticles(ParticleTypes.LAVA, this.stompOrigin.x + rx * 2.6, this.stompOrigin.y + 0.35, this.stompOrigin.z + rz * 2.6, 2, 0.35, 0.25, 0.35, 0.12);
				if (i % 2 == 0) {
					sl.sendParticles(GILDED_DEBRIS, this.stompOrigin.x + rx * 2.4, this.stompOrigin.y + 0.35, this.stompOrigin.z + rz * 2.4, 3, 0.40, 0.28, 0.40, 0.20);
				}
			}

			sl.playSound(null, BlockPos.containing(this.stompOrigin), SoundEvents.WARDEN_ATTACK_IMPACT, this.getSoundSource(), 1.95f, 0.66f);
			sl.playSound(null, BlockPos.containing(this.stompOrigin), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), this.getSoundSource(), 1.75f, 0.74f);
			sl.playSound(null, BlockPos.containing(this.stompOrigin), SoundEvents.GILDED_BLACKSTONE_BREAK, this.getSoundSource(), 1.70f, 0.62f);

			GauntletEffectsS2CPacket.sendToNearby(
				sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
				this.stompOrigin, 1.00f, 16, 44.0f
			);

			// Direct close-range earthquake shockwave AoE
			double aoeR = 6.2;
			AABB slamBox = new AABB(this.stompOrigin, this.stompOrigin).inflate(aoeR, 4.0, aoeR);
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, slamBox)) {
				if (!victim.isAlive() || victim.isSpectator() || victim == this || victim instanceof InfernalTuskBehemothEntity) {
					continue;
				}
				if (victim.position().distanceToSqr(this.stompOrigin) > aoeR * aoeR) {
					continue;
				}
				if (victim.hurt(this.damageSources().mobAttack(this), 17.0f)) {
					victim.igniteForSeconds(2.5f);
					Vec3 away = victim.position().subtract(this.stompOrigin);
					Vec3 flat = new Vec3(away.x, 0.0, away.z);
					Vec3 push = flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(0.88) : fwd.scale(0.88);
					victim.setDeltaMovement(push.x, 0.68, push.z);
					victim.hurtMarked = true;
				}
			}
		}

		// Spawn 3-WAY FAN of terrain-hugging 3D Blackstone-Magma Spikes (-26°, 0°, +26°), 5 spikes per ray (15 total!)
		if (this.actionTimer >= STOMP_IMPACT_TICK && this.fanStepsSpawned < 5 && (this.actionTimer - STOMP_IMPACT_TICK) % 3 == 0) {
			int stepIdx = this.fanStepsSpawned++;
			double distOut = 2.4 + stepIdx * 2.8;
			double refY = (target != null && target.isAlive()) ? Mth.lerp(0.35, this.getY(), target.getY()) : this.getY();
			float[] fanAngles = {-26.0f, 0.0f, 26.0f};
			for (float deltaDeg : fanAngles) {
				float rayYaw = this.stompCenterYaw + deltaDeg;
				Vec3 dir = getForwardVec(rayYaw);
				double sx = this.stompOrigin.x + dir.x * distOut;
				double sz = this.stompOrigin.z + dir.z * distOut;
				float spikeYaw = rayYaw + (this.random.nextFloat() - 0.5f) * 28.0f;
				float spikeScale = 1.15f + stepIdx * 0.12f;
				InfernalMagmaSpikeEntity.spawnSnapped(
					sl, this, sx, refY, sz, spikeYaw, spikeScale, 7, this.activeMagmaWaveId
				);
			}
		}

		if (this.actionTimer >= STOMP_TOTAL_TICKS) {
			finishAction(18);
		}
	}

	// =========================================================================
	// SKILL 4: CHÙY ĐUÔI QUÉT 360° (attack_mace_tail_whip)
	// Full 360° spin whipping the molten spiked mace-tail -> SWEEP_ATTACK + FLAME ring + radial KB!
	// =========================================================================
	private void triggerMaceTailWhip() {
		startAction(ACTION_MACE_TAIL_WHIP);
		this.whipCooldown = CD_MACE_TAIL_WHIP;
		this.tailWhipHits.clear();
		this.getNavigation().stop();
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.HOGLIN_ANGRY, this.getSoundSource(), 1.80f, 0.58f);
		}
	}

	private void tickMaceTailWhip(ServerLevel sl) {
		this.getNavigation().stop();

		// Wind-up coil sparks on rear mace-tail
		if (this.actionTimer < WHIP_HIT1_TICK && this.actionTimer % 2 == 0) {
			Vec3 back = getForwardVec(this.getYRot()).scale(-2.6);
			Vec3 macePos = this.position().add(back).add(0.0, 1.5, 0.0);
			sl.sendParticles(ParticleTypes.FLAME, macePos.x, macePos.y, macePos.z, 5, 0.45, 0.35, 0.45, 0.06);
			sl.sendParticles(ParticleTypes.LAVA, macePos.x, macePos.y, macePos.z, 2, 0.35, 0.25, 0.35, 0.04);
		}

		if (this.actionTimer == WHIP_HIT1_TICK || this.actionTimer == WHIP_HIT2_TICK) {
			executeMaceWhip360(sl, this.actionTimer == WHIP_HIT1_TICK);
		}

		if (this.actionTimer >= WHIP_TOTAL_TICKS) {
			finishAction(16);
		}
	}

	private void executeMaceWhip360(ServerLevel sl, boolean firstHalf) {
		double ringR = 6.2;
		int count = 14;
		double startAng = firstHalf ? 0.0 : Math.PI;
		for (int i = 0; i < count; i++) {
			double ang = startAng + (Math.PI * 1.15 * i) / count;
			double rx = Math.cos(ang);
			double rz = Math.sin(ang);
			double px = this.getX() + rx * (ringR * 0.72);
			double pz = this.getZ() + rz * (ringR * 0.72);
			sl.sendParticles(ParticleTypes.SWEEP_ATTACK, px, this.getY() + 1.45, pz, 1, 0.22, 0.18, 0.22, 0.0);
			sl.sendParticles(ParticleTypes.FLAME, px, this.getY() + 1.35, pz, 4, 0.35, 0.25, 0.35, 0.08);
			if (i % 2 == 0) {
				sl.sendParticles(ParticleTypes.LAVA, px, this.getY() + 1.25, pz, 1, 0.30, 0.20, 0.30, 0.06);
			}
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.95f, firstHalf ? 0.66f : 0.76f);
		if (firstHalf) {
			sl.playSound(null, this.blockPosition(), SoundEvents.BLAZE_SHOOT, this.getSoundSource(), 1.70f, 0.70f);
			GauntletEffectsS2CPacket.sendToNearby(
				sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
				this.position(), 0.86f, 12, 36.0f
			);
		}

		AABB whipBox = new AABB(this.position(), this.position()).inflate(ringR, 3.6, ringR);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, whipBox)) {
			if (!victim.isAlive() || victim.isSpectator() || victim == this || victim instanceof InfernalTuskBehemothEntity) {
				continue;
			}
			if (victim.position().distanceToSqr(this.position()) > ringR * ringR) {
				continue;
			}
			if (!this.tailWhipHits.add(victim.getUUID())) {
				continue;
			}
			victim.invulnerableTime = 0;
			if (victim.hurt(this.damageSources().mobAttack(this), 19.0f)) {
				victim.igniteForSeconds(2.5f);
				Vec3 away = victim.position().subtract(this.position());
				Vec3 flat = new Vec3(away.x, 0.0, away.z);
				Vec3 push = flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(1.42) : new Vec3(1.42, 0.0, 0.0);
				victim.setDeltaMovement(push.x, 0.56, push.z);
				victim.hurtMarked = true;
			}
		}
	}

	// =========================================================================
	// CRIMSON CITADEL BOSS ARENA LOCK & REWARD CHEST UNLOCK
	// =========================================================================
	private void tickCrimsonArena(ServerLevel sl) {
		if (!this.arenaConfigured || this.arenaMin == null || this.arenaMax == null) {
			return;
		}
		if (this.tickCount % 10 != 0) {
			return;
		}
		AABB arenaBox = getBossBarArenaBox();
		if (arenaBox == null) {
			return;
		}

		if (!this.rewardUnlocked) {
			for (BlockPos seal : this.chestSealBlocks) {
				if (sl.getBlockState(seal).isAir()) {
					sl.setBlock(seal, Blocks.BARRIER.defaultBlockState(), 2);
				}
			}
		}

		List<ServerPlayer> challengers = sl.getEntitiesOfClass(ServerPlayer.class, arenaBox, p ->
			p.isAlive() && !p.isSpectator() && !p.isCreative()
		);

		if (!this.arenaLocked && !challengers.isEmpty()) {
			this.arenaLocked = true;
			this.emptyArenaTicks = 0;
			for (BlockPos bp : this.gateInnerBlocks) {
				sl.setBlock(bp, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 3);
			}
			for (BlockPos bp : this.gateOuterBlocks) {
				sl.setBlock(bp, Blocks.BARRIER.defaultBlockState(), 3);
			}
			for (ServerPlayer sp : challengers) {
				sp.displayClientMessage(Component.translatable("message.chroniclekeeps.crimson_citadel.arena_locked"), true);
			}
			sl.playSound(null, this.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, this.getSoundSource(), 1.6f, 0.55f);
		} else if (this.arenaLocked && challengers.isEmpty()) {
			this.emptyArenaTicks += 10;
			if (this.emptyArenaTicks >= 100) {
				this.arenaLocked = false;
				this.emptyArenaTicks = 0;
				openCrimsonGates(sl);
				this.setHealth(this.getMaxHealth());
				if (this.homePos != null) {
					this.moveTo(this.homePos.getX() + 0.5, this.homePos.getY(), this.homePos.getZ() + 0.5, this.getYRot(), 0.0f);
				}
			}
		} else {
			this.emptyArenaTicks = 0;
		}
	}

	private void openCrimsonGates(ServerLevel sl) {
		for (BlockPos bp : this.gateInnerBlocks) {
			if (sl.getBlockState(bp).is(Blocks.POLISHED_BLACKSTONE_BRICKS) || sl.getBlockState(bp).is(Blocks.BARRIER)) {
				sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
				sl.sendParticles(ParticleTypes.FLAME, bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, 3, 0.25, 0.25, 0.25, 0.03);
			}
		}
		for (BlockPos bp : this.gateOuterBlocks) {
			if (sl.getBlockState(bp).is(Blocks.BARRIER)) {
				sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
			}
		}
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel sl) {
			sl.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 1.8, this.getZ(), 28, 1.8, 1.2, 1.8, 0.10);
			sl.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 2.0, this.getZ(), 32, 1.8, 1.4, 1.8, 0.06);
			if (this.arenaConfigured && !this.rewardUnlocked) {
				this.rewardUnlocked = true;
				this.arenaLocked = false;
				openCrimsonGates(sl);
				for (BlockPos seal : this.chestSealBlocks) {
					if (sl.getBlockState(seal).is(Blocks.BARRIER)) {
						sl.setBlock(seal, Blocks.AIR.defaultBlockState(), 3);
					}
				}
				AABB msgBox = getBossBarArenaBox() != null ? getBossBarArenaBox().inflate(12.0) : this.getBoundingBox().inflate(32.0);
				for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, msgBox)) {
					sp.displayClientMessage(Component.translatable("message.chroniclekeeps.crimson_citadel.arena_unlocked"), false);
				}
			}
		}
	}

	// =========================================================================
	// SOUND DESIGN (HEAVY NETHER HOGLIN WAR-BEAST)
	// =========================================================================
	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.HOGLIN_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.HOGLIN_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.HOGLIN_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 0.62f;
	}

	// =========================================================================
	// GECKOLIB 4 ANIMATION CONTROLLER (ZERO KEYFRAMES ON `head`)
	// =========================================================================
	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "main_ctrl", 1, state -> {
			if (this.isDeadOrDying()) {
				return state.setAndContinue(ANIM_DEATH);
			}
			int nonce = this.entityData.get(DATA_ACTION_NONCE);
			int action = getActionState();
			if (action != ACTION_NONE) {
				if (nonce != this.clientLastActionNonce) {
					this.clientLastActionNonce = nonce;
					state.getController().forceAnimationReset();
				}
				return switch (action) {
					case ACTION_TUSK_GORE -> state.setAndContinue(ANIM_TUSK_GORE);
					case ACTION_CRIMSON_CHARGE -> state.setAndContinue(ANIM_CRIMSON_CHARGE);
					case ACTION_MAGMA_STOMP -> state.setAndContinue(ANIM_MAGMA_STOMP);
					case ACTION_MACE_TAIL_WHIP -> state.setAndContinue(ANIM_MACE_TAIL_WHIP);
					default -> state.setAndContinue(ANIM_IDLE);
				};
			}
			if (state.isMoving()) {
				return state.setAndContinue(isSprintingGait() ? ANIM_RUN : ANIM_WALK);
			}
			return state.setAndContinue(ANIM_IDLE);
		}));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}

	// =========================================================================
	// NBT PERSISTENCE
	// =========================================================================
	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean("CrimsonArenaConfigured", this.arenaConfigured);
		tag.putBoolean("CrimsonArenaLocked", this.arenaLocked);
		tag.putBoolean("CrimsonRewardUnlocked", this.rewardUnlocked);
		if (this.homePos != null) tag.put("CrimsonHome", NbtUtils.writeBlockPos(this.homePos));
		if (this.arenaMin != null) tag.put("CrimsonMin", NbtUtils.writeBlockPos(this.arenaMin));
		if (this.arenaMax != null) tag.put("CrimsonMax", NbtUtils.writeBlockPos(this.arenaMax));
		tag.put("CrimsonGateInner", writePosList(this.gateInnerBlocks));
		tag.put("CrimsonGateOuter", writePosList(this.gateOuterBlocks));
		tag.put("CrimsonChestSeals", writePosList(this.chestSealBlocks));
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.arenaConfigured = tag.getBoolean("CrimsonArenaConfigured");
		this.arenaLocked = tag.getBoolean("CrimsonArenaLocked");
		this.rewardUnlocked = tag.getBoolean("CrimsonRewardUnlocked");
		this.homePos = NbtUtils.readBlockPos(tag, "CrimsonHome").orElse(null);
		this.arenaMin = NbtUtils.readBlockPos(tag, "CrimsonMin").orElse(null);
		this.arenaMax = NbtUtils.readBlockPos(tag, "CrimsonMax").orElse(null);
		readPosList(tag, "CrimsonGateInner", this.gateInnerBlocks);
		readPosList(tag, "CrimsonGateOuter", this.gateOuterBlocks);
		readPosList(tag, "CrimsonChestSeals", this.chestSealBlocks);
	}

	private static ListTag writePosList(List<BlockPos> list) {
		ListTag lt = new ListTag();
		for (BlockPos bp : list) {
			CompoundTag c = new CompoundTag();
			c.putInt("x", bp.getX());
			c.putInt("y", bp.getY());
			c.putInt("z", bp.getZ());
			lt.add(c);
		}
		return lt;
	}

	private static void readPosList(CompoundTag tag, String key, List<BlockPos> out) {
		out.clear();
		if (!tag.contains(key, Tag.TAG_LIST)) {
			return;
		}
		ListTag lt = tag.getList(key, Tag.TAG_COMPOUND);
		for (int i = 0; i < lt.size(); i++) {
			CompoundTag c = lt.getCompound(i);
			out.add(new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z")));
		}
	}

	// =========================================================================
	// SINGLE-PHASE NETHER HOGLIN WAR-BEAST AI (4 PHYSICAL SKILLS)
	// =========================================================================
	private static final class InfernalTuskCombatGoal extends Goal {
		private final InfernalTuskBehemothEntity boss;
		private int repathTicks = 0;

		private InfernalTuskCombatGoal(InfernalTuskBehemothEntity boss) {
			this.boss = boss;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity tgt = this.boss.getTarget();
			return tgt != null && tgt.isAlive();
		}

		@Override
		public boolean canContinueToUse() {
			LivingEntity tgt = this.boss.getTarget();
			return tgt != null && tgt.isAlive() && this.boss.distanceToSqr(tgt) < 64.0 * 64.0;
		}

		@Override
		public void stop() {
			this.boss.getNavigation().stop();
		}

		@Override
		public void tick() {
			LivingEntity target = this.boss.getTarget();
			if (target == null || !target.isAlive()) {
				return;
			}
			this.boss.getLookControl().setLookAt(target, 35.0f, 30.0f);

			if (this.boss.getActionState() != ACTION_NONE) {
				return;
			}

			double dist = this.boss.distanceTo(target);
			boolean hasLos = this.boss.hasLineOfSight(target);
			boolean behind = this.boss.isTargetBehindBoss(target);

			if (this.boss.globalSkillLock <= 0) {
				// Skill 4: 360° Mace Tail Whip — anti-backstab or close-ring crowd sweep
				if (((behind && dist <= 6.8) || dist <= 5.5) && this.boss.whipCooldown <= 0) {
					this.boss.triggerMaceTailWhip();
					return;
				}
				// Skill 2: Crimson Bull-Charge (12-14b gap closer)
				if (dist >= 7.5 && dist <= 22.0 && hasLos && this.boss.chargeCooldown <= 0) {
					this.boss.triggerCrimsonCharge();
					return;
				}
				// Skill 1: 3-Hit Advancing Molten Tusk Gore Combo (L-gore -> R-gore -> heavy upward launch + 3s fire)
				if (dist <= 7.8 && this.boss.goreCooldown <= 0) {
					this.boss.triggerTuskGore();
					return;
				}
				// Skill 3: Infernal Magma Stomp (mid/close seismic smash + 3-way fan magma spikes!)
				if (dist <= 18.0 && this.boss.stompCooldown <= 0) {
					this.boss.triggerMagmaStomp();
					return;
				}
			}

			if (--this.repathTicks <= 0) {
				this.repathTicks = dist > 9.0 ? 8 : 4;
				double moveSpeed = dist > 7.5 ? 1.24 : 1.05;
				this.boss.getNavigation().moveTo(target, moveSpeed);
			}
		}
	}
}


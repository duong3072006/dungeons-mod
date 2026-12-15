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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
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
 * Sovereign Boss of {@code chroniclekeeps:underground_crypt} (Hầm Mộ Đá Phiến Sâu) —
 * <b>Hắc Khuyển Cổ Mộ (Crypt-Maw Behemoth)</b> ({@code chroniclekeeps:crypt_maw_behemoth}).
 *
 * <ul>
 *   <li>Single-phase grounded quadruped ({@code 4.0x} uniform render scale, {@code 6.2f x 6.4f} hitbox, {@code inWall}, fall &amp; fire immunity).</li>
 *   <li>Strict Client/Server isolation: ZERO {@code net.minecraft.client.*} imports.</li>
 *   <li>ZERO block destruction, ZERO floor magic circles, ZERO keyframes on {@code head}.</li>
 *   <li>4 Pure-Physical Combat Skills with clear telegraphs &amp; Vanilla 1.21.1 particles:
 *     <ol>
 *       <li><b>Liên Hoàn Ma Trảo &amp; Ngoạm Xé</b> ({@code attack_frenzy_combo}): Left claw swipe -> Right claw swipe -> Lunge jaw bite ({@code Wither} 3s + heavy knockback).</li>
 *       <li><b>Địa Chấn Phá Mộ</b> ({@code attack_tomb_slam}): {@code 0.7s} high rear roar telegraph ({@code SOUL} around paws) -> double smash ({@code GUST_EMITTER_LARGE} + deepslate debris + camera shake) + 3-way fan of terrain-hugging 3D {@link CryptBoneSpikeEntity} pillars.</li>
 *       <li><b>Hơi Thở U Minh</b> ({@code attack_soul_beam}): {@code 0.8s} wide-jaw inhale ({@code SCULK_SOUL} + {@code SOUL_FIRE_FLAME}) -> {@code 90°} left-to-right fan sweep ({@code SONIC_BOOM} + {@code SOUL_FIRE_FLAME} + {@code SOUL} + {@code WARDEN_SONIC_BOOM} + {@code BLAZE_SHOOT}).</li>
 *       <li><b>Hắc Khuyển Vồ Mồi &amp; Quét Đuôi</b> ({@code attack_chain_pounce}): Low crouch glow -> high-speed 12–14b ballistic pounce ({@code GUST} + {@code SOUL_FIRE_FLAME}) -> instant {@code 360°} anti-backstab spinning tail whip ({@code SWEEP_ATTACK} + deepslate debris ring).</li>
 *     </ol>
 *   </li>
 * </ul>
 */
public class CryptMawBehemothEntity extends BaseDungeonBossEntity implements GeoEntity {
	private static final EntityDataAccessor<Integer> DATA_ACTION_STATE =
		SynchedEntityData.defineId(CryptMawBehemothEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_NONCE =
		SynchedEntityData.defineId(CryptMawBehemothEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_SPRINTING_GAIT =
		SynchedEntityData.defineId(CryptMawBehemothEntity.class, EntityDataSerializers.BOOLEAN);

	public static final int ACTION_NONE          = 0;
	public static final int ACTION_FRENZY_COMBO  = 1;
	public static final int ACTION_TOMB_SLAM     = 2;
	public static final int ACTION_SOUL_BEAM     = 3;
	public static final int ACTION_CHAIN_POUNCE  = 4;

	// Skill timelines (1:1 synced with crypt_maw_behemoth.animation.json)
	private static final int FRENZY_SWIPE1_TICK  = 9;  // 0.45s left claw sweep
	private static final int FRENZY_SWIPE2_TICK  = 19; // 0.95s right claw counter-sweep
	private static final int FRENZY_BITE_TICK    = 30; // 1.50s lunge jaw chomp (Wither 3s)
	private static final int FRENZY_TOTAL_TICKS  = 38; // 1.90s

	private static final int SLAM_IMPACT_TICK    = 15; // 0.75s double-paw smash after 0.70s rear telegraph
	private static final int SLAM_TOTAL_TICKS    = 36; // 1.80s

	private static final int BEAM_CHARGE_TICKS   = 16; // 0.80s wide-jaw inhale
	private static final int BEAM_SWEEP_END_TICK = 50; // 2.50s end of 90° left->right fan sweep
	private static final int BEAM_TOTAL_TICKS    = 58; // 2.90s

	private static final int POUNCE_LAUNCH_TICK  = 10; // 0.50s explosive 12-14b pounce launch
	private static final int POUNCE_SPIN_START   = 21; // 1.05s landing -> instant 360° tail whip
	private static final int POUNCE_SPIN_HIT1    = 24; // 1.20s first half of 360° whip burst
	private static final int POUNCE_SPIN_HIT2    = 29; // 1.45s full 360° follow-through
	private static final int POUNCE_TOTAL_TICKS  = 41; // 2.05s

	// Cooldowns (ticks)
	private static final int CD_FRENZY_COMBO     = 80;  // 4.0s
	private static final int CD_TOMB_SLAM        = 180; // 9.0s
	private static final int CD_SOUL_BEAM        = 210; // 10.5s
	private static final int CD_CHAIN_POUNCE     = 170; // 8.5s

	private static final BlockParticleOption DEEPSLATE_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DEEPSLATE_TILES.defaultBlockState());
	private static final BlockParticleOption BONE_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BONE_BLOCK.defaultBlockState());

	// GeckoLib 4 Animations (ZERO keyframes on `head`)
	private static final RawAnimation ANIM_IDLE          = RawAnimation.begin().thenLoop("animation.crypt_maw_behemoth.idle");
	private static final RawAnimation ANIM_WALK          = RawAnimation.begin().thenLoop("animation.crypt_maw_behemoth.walk");
	private static final RawAnimation ANIM_RUN           = RawAnimation.begin().thenLoop("animation.crypt_maw_behemoth.run");
	private static final RawAnimation ANIM_FRENZY_COMBO  = RawAnimation.begin().thenPlayAndHold("animation.crypt_maw_behemoth.attack_frenzy_combo");
	private static final RawAnimation ANIM_TOMB_SLAM     = RawAnimation.begin().thenPlayAndHold("animation.crypt_maw_behemoth.attack_tomb_slam");
	private static final RawAnimation ANIM_SOUL_BEAM     = RawAnimation.begin().thenPlayAndHold("animation.crypt_maw_behemoth.attack_soul_beam");
	private static final RawAnimation ANIM_CHAIN_POUNCE  = RawAnimation.begin().thenPlayAndHold("animation.crypt_maw_behemoth.attack_chain_pounce");
	private static final RawAnimation ANIM_DEATH         = RawAnimation.begin().thenPlayAndHold("animation.crypt_maw_behemoth.death");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private int clientLastActionNonce = -1;

	// Server-side skill & combat state (Single Phase)
	private int actionTimer = 0;
	private int globalSkillLock = 16;
	private int frenzyCooldown = 10;
	private int tombSlamCooldown = 75;
	private int soulBeamCooldown = 115;
	private int chainPounceCooldown = 55;

	// Skill 2 (3-way fan bone spike eruption) state
	private int boneWaveCounter = 0;
	private int activeBoneWaveId = 0;
	private Vec3 slamOrigin = Vec3.ZERO;
	private float slamCenterYaw = 0.0f;
	private int fanStepsSpawned = 0;
	private final Map<Integer, Set<UUID>> boneWaveHits = new HashMap<>();

	// Skill 3 (90° sweeping soul beam) state
	private float beamBaseYaw = 0.0f;
	private float beamBasePitch = 6.0f;
	private final Map<UUID, Integer> beamHitTick = new HashMap<>();

	// Skill 4 (pounce + 360° tail whip) state
	private boolean pounceCrashDealt = false;
	private final Set<UUID> tailWhipHits = new HashSet<>();

	// Underground Crypt Boss Chamber Arena Lock metadata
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

	public CryptMawBehemothEntity(EntityType<? extends Monster> type, Level level) {
		super(
			type,
			level,
			Component.translatable("bossbar.chroniclekeeps.crypt_maw_behemoth"),
			BossEvent.BossBarColor.BLUE,
			BossEvent.BossBarOverlay.NOTCHED_10,
			false
		);
		this.xpReward = 140;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 420.0)
			.add(Attributes.ATTACK_DAMAGE, 16.0)
			.add(Attributes.MOVEMENT_SPEED, 0.34)
			.add(Attributes.ARMOR, 14.0)
			.add(Attributes.ARMOR_TOUGHNESS, 8.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.90)
			.add(Attributes.FOLLOW_RANGE, 56.0)
			.add(Attributes.STEP_HEIGHT, 2.5);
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
		return 28.0;
	}

	@Override
	protected double getBossBarExitRange() {
		return 36.0;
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

	public void configureCryptArena(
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
		this.goalSelector.addGoal(1, new CryptMawCombatGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 28.0f));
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

	public boolean markBoneWaveHit(int waveId, UUID victimUuid) {
		return this.boneWaveHits.computeIfAbsent(waveId, k -> new HashSet<>()).add(victimUuid);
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

	private Vec3 getMouthOrigin(float yawDeg) {
		float rad = yawDeg * Mth.DEG_TO_RAD;
		double fwdX = -Mth.sin(rad);
		double fwdZ = Mth.cos(rad);
		return this.position().add(fwdX * 4.60, 3.85, fwdZ * 4.60);
	}

	private Vec3 getForwardVec(float yawDeg) {
		float rad = yawDeg * Mth.DEG_TO_RAD;
		return new Vec3(-Mth.sin(rad), 0.0, Mth.cos(rad));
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
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}

		if (this.globalSkillLock > 0) this.globalSkillLock--;
		if (this.frenzyCooldown > 0) this.frenzyCooldown--;
		if (this.tombSlamCooldown > 0) this.tombSlamCooldown--;
		if (this.soulBeamCooldown > 0) this.soulBeamCooldown--;
		if (this.chainPounceCooldown > 0) this.chainPounceCooldown--;

		// Ambient soul-fire ember drifting from gaping jaws
		if (this.isAlive() && this.tickCount % 6 == 0) {
			Vec3 mouth = getMouthOrigin(this.getYRot());
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, mouth.x, mouth.y - 0.25, mouth.z, 1, 0.35, 0.20, 0.35, 0.02);
		}

		// Heavy grounded footstep BlockParticleOption dust
		double horizSpeedSq = this.getDeltaMovement().horizontalDistanceSqr();
		boolean sprinting = horizSpeedSq > 0.032 && getActionState() == ACTION_NONE;
		this.entityData.set(DATA_SPRINTING_GAIT, sprinting);
		if (this.onGround() && horizSpeedSq > 0.004 && getActionState() == ACTION_NONE) {
			int stepPeriod = sprinting ? 6 : 11;
			if (this.tickCount % stepPeriod == 0) {
				sl.sendParticles(DEEPSLATE_DEBRIS, this.getX(), this.getY() + 0.16, this.getZ(), sprinting ? 9 : 5, 1.85, 0.14, 1.85, 0.10);
				sl.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_STEP, this.getSoundSource(), sprinting ? 1.05f : 0.70f, 0.65f);
			}
		}

		// Tick active combat skill state machine
		int act = getActionState();
		if (act != ACTION_NONE) {
			this.actionTimer++;
			switch (act) {
				case ACTION_FRENZY_COMBO -> tickFrenzyCombo(sl);
				case ACTION_TOMB_SLAM -> tickTombSlam(sl);
				case ACTION_SOUL_BEAM -> tickSoulBeam(sl);
				case ACTION_CHAIN_POUNCE -> tickChainPounce(sl);
				default -> finishAction(10);
			}
		}

		tickCryptArena(sl);
	}

	// =========================================================================
	// SKILL 1: LIÊN HOÀN MA TRẢO & NGOẠM XÉ (attack_frenzy_combo)
	// Left Claw Swipe -> Right Claw Counter-Swipe -> Lunge Jaw Bite (Wither 3s + KB)
	// =========================================================================
	private void triggerFrenzyCombo() {
		startAction(ACTION_FRENZY_COMBO);
		this.frenzyCooldown = CD_FRENZY_COMBO;
		this.getNavigation().stop();
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.WOLF_GROWL, this.getSoundSource(), 1.65f, 0.56f);
		}
	}

	private void tickFrenzyCombo(ServerLevel sl) {
		this.getNavigation().stop();
		LivingEntity target = this.getTarget();
		if (target != null && target.isAlive()
			&& (this.actionTimer < FRENZY_SWIPE1_TICK
				|| (this.actionTimer > FRENZY_SWIPE1_TICK + 2 && this.actionTimer < FRENZY_SWIPE2_TICK)
				|| (this.actionTimer > FRENZY_SWIPE2_TICK + 2 && this.actionTimer < FRENZY_BITE_TICK))) {
			faceTargetSmoothly(target, 14.0f);
		}

		// Bite finisher telegraph: soul-fire erupts inside jaws right before lunge!
		if (this.actionTimer >= 24 && this.actionTimer < FRENZY_BITE_TICK && this.actionTimer % 2 == 0) {
			Vec3 mouth = getMouthOrigin(this.getYRot());
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, mouth.x, mouth.y, mouth.z, 6, 0.55, 0.45, 0.55, 0.06);
		}

		if (this.actionTimer == FRENZY_SWIPE1_TICK) {
			executeClawSwipe(sl, true);
		} else if (this.actionTimer == FRENZY_SWIPE2_TICK) {
			executeClawSwipe(sl, false);
		} else if (this.actionTimer == FRENZY_BITE_TICK) {
			executeFrenzyBiteFinisher(sl);
		}

		if (this.actionTimer >= FRENZY_TOTAL_TICKS) {
			finishAction(14);
		}
	}

	private void executeClawSwipe(ServerLevel sl, boolean leftClaw) {
		Vec3 fwd = getForwardVec(this.getYRot());
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
		// Short aggressive forward lunge step on each swipe
		this.setDeltaMovement(fwd.x * 0.42, this.getDeltaMovement().y, fwd.z * 0.42);
		this.hasImpulse = true;

		Vec3 swipeCenter = this.position().add(fwd.scale(4.6)).add(0.0, 2.35, 0.0);
		double sideSign = leftClaw ? -1.0 : 1.0;

		// Horizontal sweep arc of SWEEP_ATTACK + SOUL_FIRE_FLAME particles
		for (int i = -2; i <= 2; i++) {
			Vec3 pt = swipeCenter.add(right.scale(i * 1.45 * sideSign)).add(fwd.scale(0.8 - Math.abs(i) * 0.35));
			sl.sendParticles(ParticleTypes.SWEEP_ATTACK, pt.x, pt.y, pt.z, 1, 0.20, 0.15, 0.20, 0.0);
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pt.x, pt.y, pt.z, 5, 0.45, 0.35, 0.45, 0.08);
		}

		sl.playSound(null, BlockPos.containing(swipeCenter), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.85f, leftClaw ? 0.72f : 0.80f);
		sl.playSound(null, BlockPos.containing(swipeCenter), SoundEvents.RAVAGER_ATTACK, this.getSoundSource(), 1.35f, 0.82f);

		AABB hitBox = new AABB(swipeCenter, swipeCenter).inflate(5.4, 3.6, 5.4);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, hitBox)) {
			if (!victim.isAlive() || victim.isSpectator() || victim == this || victim instanceof CryptMawBehemothEntity) {
				continue;
			}
			victim.invulnerableTime = 0;
			if (victim.hurt(this.damageSources().mobAttack(this), 14.0f)) {
				Vec3 push = fwd.scale(0.55).add(right.scale(-sideSign * 0.45));
				victim.setDeltaMovement(push.x, 0.30, push.z);
				victim.hurtMarked = true;
			}
		}
	}

	private void executeFrenzyBiteFinisher(ServerLevel sl) {
		Vec3 fwd = getForwardVec(this.getYRot());
		this.setDeltaMovement(fwd.x * 0.72, this.getDeltaMovement().y, fwd.z * 0.72);
		this.hasImpulse = true;

		Vec3 bitePos = this.position().add(fwd.scale(5.4)).add(0.0, 2.75, 0.0);
		sl.sendParticles(ParticleTypes.SWEEP_ATTACK, bitePos.x, bitePos.y, bitePos.z, 3, 1.05, 0.65, 1.05, 0.0);
		sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, bitePos.x, bitePos.y, bitePos.z, 28, 1.35, 0.90, 1.35, 0.16);
		sl.sendParticles(ParticleTypes.SOUL, bitePos.x, bitePos.y + 0.4, bitePos.z, 14, 1.10, 0.80, 1.10, 0.08);
		sl.sendParticles(ParticleTypes.CRIT, bitePos.x, bitePos.y, bitePos.z, 18, 1.10, 0.80, 1.10, 0.24);

		sl.playSound(null, BlockPos.containing(bitePos), SoundEvents.EVOKER_FANGS_ATTACK, this.getSoundSource(), 1.90f, 0.60f);
		sl.playSound(null, BlockPos.containing(bitePos), SoundEvents.WARDEN_ATTACK_IMPACT, this.getSoundSource(), 1.75f, 0.72f);
		sl.playSound(null, BlockPos.containing(bitePos), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.65f, 0.62f);

		GauntletEffectsS2CPacket.sendToNearby(
			sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
			bitePos, 0.88f, 11, 34.0f
		);

		AABB biteBox = new AABB(bitePos, bitePos).inflate(5.8, 4.2, 5.8);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, biteBox)) {
			if (!victim.isAlive() || victim.isSpectator() || victim == this || victim instanceof CryptMawBehemothEntity) {
				continue;
			}
			victim.invulnerableTime = 0;
			if (victim.hurt(this.damageSources().mobAttack(this), 22.0f)) {
				// Short 3-second Wither curse + heavy forward knockback
				victim.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 1));
				victim.setDeltaMovement(fwd.x * 1.35, 0.52, fwd.z * 1.35);
				victim.hurtMarked = true;
			}
		}
	}

	// =========================================================================
	// SKILL 2: ĐỊA CHẤN PHÁ MỘ (attack_tomb_slam)
	// 0.7s High Rear Telegraph (SOUL around paws) -> Double Smash (GUST_EMITTER_LARGE
	// + Deepslate Debris + Shake) + 3-Way Fan of Terrain-Hugging 3D Bone Spikes!
	// =========================================================================
	private void triggerTombSlam() {
		startAction(ACTION_TOMB_SLAM);
		this.tombSlamCooldown = CD_TOMB_SLAM;
		this.getNavigation().stop();
		this.fanStepsSpawned = 0;
		this.activeBoneWaveId = ++this.boneWaveCounter;
		if (this.boneWaveHits.size() > 16) {
			this.boneWaveHits.clear();
		}
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ROAR, this.getSoundSource(), 1.90f, 0.70f);
		}
	}

	private void tickTombSlam(ServerLevel sl) {
		this.getNavigation().stop();
		LivingEntity target = this.getTarget();

		// 0.70s (ticks 1..14) rear-up telegraph: gather swirling ParticleTypes.SOUL around both raised forepaws!
		if (this.actionTimer < SLAM_IMPACT_TICK) {
			if (target != null && target.isAlive()) {
				faceTargetSmoothly(target, 11.0f);
			}
			Vec3 fwd = getForwardVec(this.getYRot());
			Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
			double liftY = 1.6 + (this.actionTimer / (double) SLAM_IMPACT_TICK) * 2.4;
			Vec3 leftPaw = this.position().add(fwd.scale(3.4)).add(right.scale(-2.1)).add(0.0, liftY, 0.0);
			Vec3 rightPaw = this.position().add(fwd.scale(3.4)).add(right.scale(2.1)).add(0.0, liftY, 0.0);

			if (this.actionTimer % 2 == 0) {
				for (Vec3 paw : new Vec3[] {leftPaw, rightPaw}) {
					for (int i = 0; i < 3; i++) {
						double a = this.random.nextDouble() * Math.PI * 2.0;
						double r = 1.5;
						double px = paw.x + Math.cos(a) * r;
						double py = paw.y + (this.random.nextDouble() - 0.5) * 0.9;
						double pz = paw.z + Math.sin(a) * r;
						Vec3 in = paw.subtract(px, py, pz).normalize().scale(0.24);
						sl.sendParticles(ParticleTypes.SOUL, px, py, pz, 0, in.x, in.y, in.z, 1.0);
						sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, paw.x, paw.y, paw.z, 1, 0.45, 0.45, 0.45, 0.03);
					}
				}
			}
			return;
		}

		// Tick 15 (0.75s): THUNDEROUS DOUBLE-PAW GROUND SMASH!
		if (this.actionTimer == SLAM_IMPACT_TICK) {
			Vec3 fwd = getForwardVec(this.getYRot());
			this.slamCenterYaw = this.getYRot();
			this.slamOrigin = this.position().add(fwd.scale(4.6));

			// GUST_EMITTER_LARGE + exploding deepslate & bone rubble + camera shake (ZERO floor magic circles!)
			sl.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.slamOrigin.x, this.slamOrigin.y + 0.55, this.slamOrigin.z, 3, 1.25, 0.25, 1.25, 0.0);
			for (int i = 0; i < 28; i++) {
				double ang = (Math.PI * 2.0 * i) / 28.0;
				double rx = Math.cos(ang);
				double rz = Math.sin(ang);
				sl.sendParticles(DEEPSLATE_DEBRIS, this.slamOrigin.x + rx * 2.8, this.slamOrigin.y + 0.35, this.slamOrigin.z + rz * 2.8, 4, 0.55, 0.30, 0.55, 0.25);
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.slamOrigin.x + rx * 3.8, this.slamOrigin.y + 0.40, this.slamOrigin.z + rz * 3.8, 0, rx * 0.52, 0.22, rz * 0.52, 1.0);
				if (i % 2 == 0) {
					sl.sendParticles(BONE_DEBRIS, this.slamOrigin.x + rx * 3.2, this.slamOrigin.y + 0.42, this.slamOrigin.z + rz * 3.2, 3, 0.48, 0.32, 0.48, 0.22);
				}
			}

			sl.playSound(null, BlockPos.containing(this.slamOrigin), SoundEvents.WARDEN_ATTACK_IMPACT, this.getSoundSource(), 1.95f, 0.64f);
			sl.playSound(null, BlockPos.containing(this.slamOrigin), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), this.getSoundSource(), 1.80f, 0.72f);
			sl.playSound(null, BlockPos.containing(this.slamOrigin), SoundEvents.DEEPSLATE_TILES_BREAK, this.getSoundSource(), 1.65f, 0.62f);

			GauntletEffectsS2CPacket.sendToNearby(
				sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
				this.slamOrigin, 1.00f, 16, 44.0f
			);

			// Direct close-range slam shockwave AoE
			double aoeR = 8.5;
			AABB slamBox = new AABB(this.slamOrigin, this.slamOrigin).inflate(aoeR, 5.2, aoeR);
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, slamBox)) {
				if (!victim.isAlive() || victim.isSpectator() || victim == this || victim instanceof CryptMawBehemothEntity) {
					continue;
				}
				if (victim.position().distanceToSqr(this.slamOrigin) > aoeR * aoeR) {
					continue;
				}
				if (victim.hurt(this.damageSources().mobAttack(this), 18.0f)) {
					Vec3 away = victim.position().subtract(this.slamOrigin);
					Vec3 flat = new Vec3(away.x, 0.0, away.z);
					Vec3 push = flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(0.95) : fwd.scale(0.95);
					victim.setDeltaMovement(push.x, 0.72, push.z);
					victim.hurtMarked = true;
				}
			}
		}

		// Spawn 3-WAY FAN of terrain-hugging 3D Bone/Deepslate Spikes (-26°, 0°, +26°), 5 spikes per ray (15 total!)
		if (this.actionTimer >= SLAM_IMPACT_TICK && this.fanStepsSpawned < 5 && (this.actionTimer - SLAM_IMPACT_TICK) % 3 == 0) {
			int stepIdx = this.fanStepsSpawned++;
			double distOut = 2.6 + stepIdx * 3.1;
			double refY = (target != null && target.isAlive()) ? Mth.lerp(0.35, this.getY(), target.getY()) : this.getY();
			float[] fanAngles = {-26.0f, 0.0f, 26.0f};
			for (float deltaDeg : fanAngles) {
				float rayYaw = this.slamCenterYaw + deltaDeg;
				Vec3 dir = getForwardVec(rayYaw);
				double sx = this.slamOrigin.x + dir.x * distOut;
				double sz = this.slamOrigin.z + dir.z * distOut;
				float spikeYaw = rayYaw + (this.random.nextFloat() - 0.5f) * 32.0f;
				float spikeScale = 1.60f + stepIdx * 0.14f;
				CryptBoneSpikeEntity.spawnSnapped(
					sl, this, sx, refY, sz, spikeYaw, spikeScale, 8, this.activeBoneWaveId
				);
			}
		}

		if (this.actionTimer >= SLAM_TOTAL_TICKS) {
			finishAction(18);
		}
	}

	// =========================================================================
	// SKILL 3: HƠI THỞ U MINH (attack_soul_beam)
	// 0.8s Wide-Jaw Inhale (SCULK_SOUL + SOUL_FIRE_FLAME) -> 90° Left-to-Right
	// Fan Sweep (SONIC_BOOM + SOUL_FIRE_FLAME + SOUL + WARDEN_SONIC_BOOM + BLAZE_SHOOT)
	// =========================================================================
	private void triggerSoulBeam(LivingEntity target) {
		startAction(ACTION_SOUL_BEAM);
		this.soulBeamCooldown = CD_SOUL_BEAM;
		this.beamHitTick.clear();
		this.getNavigation().stop();

		double dx = target.getX() - this.getX();
		double dz = target.getZ() - this.getZ();
		this.beamBaseYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
		this.beamBasePitch = 6.0f;
		this.setYRot(this.beamBaseYaw);
		this.yBodyRot = this.beamBaseYaw;
		this.yHeadRot = this.beamBaseYaw;

		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, this.getSoundSource(), 1.90f, 0.82f);
		}
	}

	private void tickSoulBeam(ServerLevel sl) {
		this.getNavigation().stop();
		LivingEntity target = this.getTarget();

		// 0.80s (16 ticks) wide-jaw charge inhaling SCULK_SOUL + SOUL_FIRE_FLAME into mouth
		if (this.actionTimer <= BEAM_CHARGE_TICKS) {
			if (target != null && target.isAlive()) {
				faceTargetSmoothly(target, 10.0f);
				this.beamBaseYaw = this.getYRot();
				Vec3 mouth = getMouthOrigin(this.beamBaseYaw);
				Vec3 aim = target.position().add(0.0, target.getBbHeight() * 0.45, 0.0).subtract(mouth);
				double horiz = Math.max(2.0, Math.hypot(aim.x, aim.z));
				this.beamBasePitch = Mth.clamp((float) (Mth.atan2(-aim.y, horiz) * Mth.RAD_TO_DEG), -22.0f, 28.0f);
			}
			Vec3 mouth = getMouthOrigin(this.beamBaseYaw);
			float frac = this.actionTimer / (float) BEAM_CHARGE_TICKS;
			for (int i = 0; i < 6; i++) {
				double a1 = this.random.nextDouble() * Math.PI * 2.0;
				double a2 = (this.random.nextDouble() - 0.5) * Math.PI;
				double r = 3.6 * (1.0 - 0.55 * frac) + 0.65;
				double px = mouth.x + Math.cos(a1) * Math.cos(a2) * r;
				double py = mouth.y + Math.sin(a2) * r;
				double pz = mouth.z + Math.sin(a1) * Math.cos(a2) * r;
				Vec3 in = mouth.subtract(px, py, pz).normalize().scale(0.38);
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, px, py, pz, 0, in.x, in.y, in.z, 1.0);
				if (i % 2 == 0) {
					sl.sendParticles(ParticleTypes.SCULK_SOUL, px, py, pz, 0, in.x * 0.72, in.y * 0.72, in.z * 0.72, 1.0);
				}
			}
			return;
		}

		// Ticks 17..50 (1.70s): 90° horizontal fan sweep (-45° left -> +45° right!)
		if (this.actionTimer <= BEAM_SWEEP_END_TICK) {
			int fireTick = this.actionTimer - BEAM_CHARGE_TICKS;
			float sweepFrac = Mth.clamp((fireTick - 1) / (float) Math.max(1, BEAM_SWEEP_END_TICK - BEAM_CHARGE_TICKS - 1), 0.0f, 1.0f);
			float curYaw = this.beamBaseYaw + Mth.lerp(sweepFrac, -45.0f, 45.0f);
			this.setYRot(curYaw);
			this.yBodyRot = curYaw;
			this.yHeadRot = curYaw;

			Vec3 origin = getMouthOrigin(curYaw);
			Vec3 dir = Vec3.directionFromRotation(this.beamBasePitch, curYaw).normalize();
			double maxLen = 28.0;
			Vec3 rawEnd = origin.add(dir.scale(maxLen));
			BlockHitResult hit = sl.clip(new ClipContext(
				origin, rawEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
			));
			Vec3 end = hit.getType() != HitResult.Type.MISS ? hit.getLocation() : rawEnd;
			double len = origin.distanceTo(end);

			// Dense volumetric 3D soul-fire stream + SOUL particles along ray
			for (double d = 1.0; d < len; d += 1.25) {
				Vec3 p = origin.add(dir.scale(d));
				double spread = 0.42 + 0.05 * d;
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.x, p.y, p.z, 3, spread, spread * 0.75, spread, 0.07);
				if (((int) d + fireTick) % 2 == 0) {
					sl.sendParticles(ParticleTypes.SOUL, p.x, p.y, p.z, 2, spread * 0.85, spread * 0.65, spread * 0.85, 0.05);
				}
			}

			// Interleaved SONIC_BOOM bursts + WARDEN_SONIC_BOOM + BLAZE_SHOOT audio!
			if (fireTick == 1 || fireTick % 6 == 0) {
				sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, this.getSoundSource(), 1.95f, 0.96f);
				for (double d = 3.0; d < Math.min(len, 26.0); d += 3.6) {
					Vec3 bp = origin.add(dir.scale(d));
					sl.sendParticles(ParticleTypes.SONIC_BOOM, bp.x, bp.y, bp.z, 1, 0.0, 0.0, 0.0, 0.0);
				}
				GauntletEffectsS2CPacket.sendToNearby(
					sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
					origin, 0.64f, 8, 38.0f
				);
			}
			if (fireTick % 4 == 1) {
				sl.playSound(null, this.blockPosition(), SoundEvents.BLAZE_SHOOT, this.getSoundSource(), 1.65f, 0.68f + this.random.nextFloat() * 0.16f);
			}

			// Cylindrical sweep damage along the 90° sweeping beam
			AABB rayBox = new AABB(origin, end).inflate(3.5);
			Vec3 seg = end.subtract(origin);
			double segLenSq = Math.max(1.0E-5, seg.lengthSqr());
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, rayBox)) {
				if (!victim.isAlive() || victim.isSpectator() || victim == this || victim instanceof CryptMawBehemothEntity) {
					continue;
				}
				Vec3 vMid = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0);
				double t = Mth.clamp(vMid.subtract(origin).dot(seg) / segLenSq, 0.0, 1.0);
				Vec3 closest = origin.add(seg.scale(t));
				double hitR = 2.65 + victim.getBbWidth() * 0.45;
				if (closest.distanceToSqr(vMid) > hitR * hitR) {
					continue;
				}
				int lastHit = this.beamHitTick.getOrDefault(victim.getUUID(), -999);
				if (this.actionTimer - lastHit < 5) {
					continue;
				}
				this.beamHitTick.put(victim.getUUID(), this.actionTimer);
				victim.invulnerableTime = 0;
				if (victim.hurt(this.damageSources().indirectMagic(this, this), 8.5f)) {
					victim.igniteForSeconds(4.0f);
					Vec3 push = new Vec3(dir.x, 0.0, dir.z);
					if (push.lengthSqr() > 1.0E-4) {
						push = push.normalize();
						victim.setDeltaMovement(victim.getDeltaMovement().add(push.x * 0.38, 0.16, push.z * 0.38));
						victim.hurtMarked = true;
					}
				}
			}
		}

		if (this.actionTimer >= BEAM_TOTAL_TICKS) {
			finishAction(18);
		}
	}

	// =========================================================================
	// SKILL 4: HẮC KHUYỂN VỒ MỒI & QUÉT ĐUÔI (attack_chain_pounce)
	// Low Crouch Glow -> High-Speed 12-14b Ballistic Pounce (GUST + SOUL_FIRE_FLAME)
	// -> Instant 360° Anti-Backstab Spinning Tail Whip (SWEEP_ATTACK + Debris Ring!)
	// =========================================================================
	private void triggerChainPounce() {
		startAction(ACTION_CHAIN_POUNCE);
		this.chainPounceCooldown = CD_CHAIN_POUNCE;
		this.pounceCrashDealt = false;
		this.tailWhipHits.clear();
		this.getNavigation().stop();
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.WOLF_GROWL, this.getSoundSource(), 1.80f, 0.48f);
		}
	}

	private void tickChainPounce(ServerLevel sl) {
		LivingEntity target = this.getTarget();

		// Ticks 1..9 (0.45s): Low crouch telegraph — back soul-fire fissures blaze intensely!
		if (this.actionTimer < POUNCE_LAUNCH_TICK) {
			this.getNavigation().stop();
			if (target != null && target.isAlive()) {
				faceTargetSmoothly(target, 18.0f);
			}
			// Blazing soul-fire bursting along the hunched back fissures
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 3.8, this.getZ(), 8, 1.55, 0.85, 1.55, 0.06);
			if (this.actionTimer % 3 == 0) {
				sl.sendParticles(DEEPSLATE_DEBRIS, this.getX(), this.getY() + 0.18, this.getZ(), 8, 1.8, 0.14, 1.8, 0.12);
			}
			return;
		}

		// Tick 10 (0.50s): Explosive 12-14 block ballistic pounce launch!
		if (this.actionTimer == POUNCE_LAUNCH_TICK) {
			Vec3 flatDir;
			double desiredDist = 13.0;
			if (target != null && target.isAlive()) {
				faceTargetSmoothly(target, 180.0f);
				Vec3 diff = target.position().subtract(this.position());
				double rawDist = Math.hypot(diff.x, diff.z);
				desiredDist = Mth.clamp(rawDist, 11.5, 14.5);
				flatDir = rawDist > 0.2 ? new Vec3(diff.x / rawDist, 0.0, diff.z / rawDist) : getForwardVec(this.getYRot());
			} else {
				flatDir = getForwardVec(this.getYRot());
			}
			// Calibrated high-speed launch impulse covering ~12-14 blocks over ~10 airborne ticks
			double horizSpeed = 0.145 * desiredDist + 0.58;
			this.setDeltaMovement(flatDir.x * horizSpeed, 0.68, flatDir.z * horizSpeed);
			this.hasImpulse = true;

			sl.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_ROAR, this.getSoundSource(), 1.85f, 0.82f);
			sl.playSound(null, this.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), this.getSoundSource(), 1.65f, 0.88f);
			sl.sendParticles(ParticleTypes.GUST, this.getX(), this.getY() + 1.8, this.getZ(), 3, 1.2, 0.6, 1.2, 0.0);
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 2.0, this.getZ(), 22, 1.4, 0.8, 1.4, 0.15);
			return;
		}

		// Ticks 11..20: High-speed airborne pounce trailing GUST + SOUL_FIRE_FLAME!
		if (this.actionTimer < POUNCE_SPIN_START) {
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 2.2, this.getZ(), 8, 1.3, 0.8, 1.3, 0.06);
			if (this.actionTimer % 2 == 0) {
				sl.sendParticles(ParticleTypes.GUST, this.getX(), this.getY() + 1.8, this.getZ(), 1, 0.8, 0.5, 0.8, 0.0);
			}
			boolean hitClose = target != null && target.isAlive() && this.distanceToSqr(target) <= 6.2 * 6.2;
			if (!this.pounceCrashDealt && (this.actionTimer >= 18 || (this.actionTimer >= 13 && (this.onGround() || hitClose)))) {
				this.pounceCrashDealt = true;
				executePounceLandingImpact(sl);
			}
			return;
		}

		// Ticks 21..33: Instant 360° anti-backstab spinning tail whip!
		if (this.actionTimer == POUNCE_SPIN_START && !this.pounceCrashDealt) {
			this.pounceCrashDealt = true;
			executePounceLandingImpact(sl);
		}
		if (this.actionTimer == POUNCE_SPIN_HIT1 || this.actionTimer == POUNCE_SPIN_HIT2) {
			executeSpinningTailWhip360(sl, this.actionTimer == POUNCE_SPIN_HIT1);
		}

		if (this.actionTimer >= POUNCE_TOTAL_TICKS) {
			finishAction(18);
		}
	}

	private void executePounceLandingImpact(ServerLevel sl) {
		this.setDeltaMovement(this.getDeltaMovement().multiply(0.25, 1.0, 0.25));
		sl.sendParticles(DEEPSLATE_DEBRIS, this.getX(), this.getY() + 0.25, this.getZ(), 20, 2.2, 0.25, 2.2, 0.20);
		sl.sendParticles(ParticleTypes.GUST, this.getX(), this.getY() + 1.0, this.getZ(), 2, 1.4, 0.3, 1.4, 0.0);
		sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ATTACK_IMPACT, this.getSoundSource(), 1.65f, 0.74f);

		AABB crashBox = this.getBoundingBox().inflate(3.2, 1.5, 3.2);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, crashBox)) {
			if (!victim.isAlive() || victim.isSpectator() || victim == this || victim instanceof CryptMawBehemothEntity) {
				continue;
			}
			if (victim.hurt(this.damageSources().mobAttack(this), 15.0f)) {
				Vec3 away = victim.position().subtract(this.position());
				Vec3 flat = new Vec3(away.x, 0.0, away.z);
				Vec3 push = flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(0.65) : getForwardVec(this.getYRot()).scale(0.65);
				victim.setDeltaMovement(push.x, 0.36, push.z);
				victim.hurtMarked = true;
			}
		}
	}

	private void executeSpinningTailWhip360(ServerLevel sl, boolean firstHalf) {
		double ringR = 8.2;
		int count = 14;
		double startAng = firstHalf ? 0.0 : Math.PI;
		for (int i = 0; i < count; i++) {
			double ang = startAng + (Math.PI * 1.15 * i) / count;
			double rx = Math.cos(ang);
			double rz = Math.sin(ang);
			double px = this.getX() + rx * (ringR * 0.72);
			double pz = this.getZ() + rz * (ringR * 0.72);
			sl.sendParticles(ParticleTypes.SWEEP_ATTACK, px, this.getY() + 1.85, pz, 1, 0.25, 0.20, 0.25, 0.0);
			sl.sendParticles(DEEPSLATE_DEBRIS, this.getX() + rx * (ringR * 0.58), this.getY() + 0.35, this.getZ() + rz * (ringR * 0.58), 3, 0.45, 0.30, 0.45, 0.22);
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, px, this.getY() + 1.65, pz, 2, 0.35, 0.25, 0.35, 0.06);
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.95f, firstHalf ? 0.68f : 0.78f);
		if (firstHalf) {
			sl.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_ATTACK, this.getSoundSource(), 1.70f, 0.70f);
			GauntletEffectsS2CPacket.sendToNearby(
				sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
				this.position(), 0.90f, 12, 38.0f
			);
		}

		AABB whipBox = new AABB(this.position(), this.position()).inflate(ringR, 4.4, ringR);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, whipBox)) {
			if (!victim.isAlive() || victim.isSpectator() || victim == this || victim instanceof CryptMawBehemothEntity) {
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
				Vec3 away = victim.position().subtract(this.position());
				Vec3 flat = new Vec3(away.x, 0.0, away.z);
				Vec3 push = flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(1.35) : new Vec3(1.35, 0.0, 0.0);
				victim.setDeltaMovement(push.x, 0.58, push.z);
				victim.hurtMarked = true;
			}
		}
	}

	// =========================================================================
	// UNDERGROUND CRYPT ARENA LOCK & REWARD CHEST UNLOCK
	// =========================================================================
	private void tickCryptArena(ServerLevel sl) {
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
				sl.setBlock(bp, Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState(), 3);
			}
			for (BlockPos bp : this.gateOuterBlocks) {
				sl.setBlock(bp, Blocks.BARRIER.defaultBlockState(), 3);
			}
			for (ServerPlayer sp : challengers) {
				sp.displayClientMessage(Component.translatable("message.chroniclekeeps.underground_crypt.arena_locked"), true);
			}
			sl.playSound(null, this.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, this.getSoundSource(), 1.6f, 0.55f);
		} else if (this.arenaLocked && challengers.isEmpty()) {
			this.emptyArenaTicks += 10;
			if (this.emptyArenaTicks >= 100) {
				this.arenaLocked = false;
				this.emptyArenaTicks = 0;
				openCryptGates(sl);
				this.setHealth(this.getMaxHealth());
				if (this.homePos != null) {
					this.moveTo(this.homePos.getX() + 0.5, this.homePos.getY(), this.homePos.getZ() + 0.5, this.getYRot(), 0.0f);
				}
			}
		} else {
			this.emptyArenaTicks = 0;
		}
	}

	private void openCryptGates(ServerLevel sl) {
		for (BlockPos bp : this.gateInnerBlocks) {
			if (sl.getBlockState(bp).is(Blocks.CRACKED_DEEPSLATE_TILES) || sl.getBlockState(bp).is(Blocks.BARRIER)) {
				sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, 3, 0.25, 0.25, 0.25, 0.03);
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
			sl.sendParticles(ParticleTypes.SOUL, this.getX(), this.getY() + 2.6, this.getZ(), 36, 2.2, 1.6, 2.2, 0.09);
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 2.0, this.getZ(), 32, 2.0, 1.4, 2.0, 0.07);
			if (this.arenaConfigured && !this.rewardUnlocked) {
				this.rewardUnlocked = true;
				this.arenaLocked = false;
				openCryptGates(sl);
				for (BlockPos seal : this.chestSealBlocks) {
					if (sl.getBlockState(seal).is(Blocks.BARRIER)) {
						sl.setBlock(seal, Blocks.AIR.defaultBlockState(), 3);
					}
				}
				AABB msgBox = getBossBarArenaBox() != null ? getBossBarArenaBox().inflate(12.0) : this.getBoundingBox().inflate(28.0);
				for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, msgBox)) {
					sp.displayClientMessage(Component.translatable("message.chroniclekeeps.underground_crypt.arena_unlocked"), false);
				}
			}
		}
	}

	// =========================================================================
	// SOUND DESIGN
	// =========================================================================
	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.WARDEN_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.WITHER_SKELETON_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.WARDEN_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 0.65f;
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
					case ACTION_FRENZY_COMBO -> state.setAndContinue(ANIM_FRENZY_COMBO);
					case ACTION_TOMB_SLAM -> state.setAndContinue(ANIM_TOMB_SLAM);
					case ACTION_SOUL_BEAM -> state.setAndContinue(ANIM_SOUL_BEAM);
					case ACTION_CHAIN_POUNCE -> state.setAndContinue(ANIM_CHAIN_POUNCE);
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
		tag.putBoolean("CryptArenaConfigured", this.arenaConfigured);
		tag.putBoolean("CryptArenaLocked", this.arenaLocked);
		tag.putBoolean("CryptRewardUnlocked", this.rewardUnlocked);
		if (this.homePos != null) tag.put("CryptHome", NbtUtils.writeBlockPos(this.homePos));
		if (this.arenaMin != null) tag.put("CryptMin", NbtUtils.writeBlockPos(this.arenaMin));
		if (this.arenaMax != null) tag.put("CryptMax", NbtUtils.writeBlockPos(this.arenaMax));
		tag.put("CryptGateInner", writePosList(this.gateInnerBlocks));
		tag.put("CryptGateOuter", writePosList(this.gateOuterBlocks));
		tag.put("CryptChestSeals", writePosList(this.chestSealBlocks));
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.arenaConfigured = tag.getBoolean("CryptArenaConfigured");
		this.arenaLocked = tag.getBoolean("CryptArenaLocked");
		this.rewardUnlocked = tag.getBoolean("CryptRewardUnlocked");
		this.homePos = NbtUtils.readBlockPos(tag, "CryptHome").orElse(null);
		this.arenaMin = NbtUtils.readBlockPos(tag, "CryptMin").orElse(null);
		this.arenaMax = NbtUtils.readBlockPos(tag, "CryptMax").orElse(null);
		readPosList(tag, "CryptGateInner", this.gateInnerBlocks);
		readPosList(tag, "CryptGateOuter", this.gateOuterBlocks);
		readPosList(tag, "CryptChestSeals", this.chestSealBlocks);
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
	// SINGLE-PHASE PREDATORY QUADRUPED BOSS AI (SMOOTH ROTATION OF 4 SKILLS)
	// =========================================================================
	private static final class CryptMawCombatGoal extends Goal {
		private final CryptMawBehemothEntity boss;
		private int repathTicks = 0;

		private CryptMawCombatGoal(CryptMawBehemothEntity boss) {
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
				// Anti-backstab punishment or long-range gap close: Skill 4 (Pounce + 360° Tail Whip!)
				if ((behind && dist <= 9.0 && this.boss.chainPounceCooldown <= 0)
					|| (dist >= 9.0 && dist <= 24.0 && hasLos && this.boss.chainPounceCooldown <= 0)) {
					this.boss.triggerChainPounce();
					return;
				}
				// Close-range relentless combo: Skill 1 (Frenzy Combo -> Wither bite!)
				if (dist <= 10.5 && this.boss.frenzyCooldown <= 0) {
					this.boss.triggerFrenzyCombo();
					return;
				}
				// Mid-to-close seismic 3-way spike fan: Skill 2 (Tomb Slam)
				if (dist <= 22.0 && this.boss.tombSlamCooldown <= 0) {
					this.boss.triggerTombSlam();
					return;
				}
				// Mid-to-long 90° horizontal soul-fire beam sweep: Skill 3 (Soul Beam)
				if (dist >= 6.5 && dist <= 28.0 && hasLos && this.boss.soulBeamCooldown <= 0) {
					this.boss.triggerSoulBeam(target);
					return;
				}
			}

			if (--this.repathTicks <= 0) {
				this.repathTicks = dist > 10.0 ? 8 : 4;
				double moveSpeed = dist > 8.0 ? 1.24 : 1.04;
				this.boss.getNavigation().moveTo(target, moveSpeed);
			}
		}
	}
}

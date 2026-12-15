package com.chroniclekeeps.entity;

import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import net.minecraft.core.BlockPos;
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
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Sovereign Boss of {@code chroniclekeeps:warped_sanctuary} (Warped Forest — Nether) —
 * <b>Bọ Ngựa Hư Không Quỷ Dị (Warped Void-Mantis)</b> ({@code chroniclekeeps:warped_void_mantis}).
 *
 * <ul>
 *   <li>Single-phase 6-limbed agile assassin boss (NO Phase 2): {@code 1.8f} scale, {@code 2.6f x 4.2f} hitbox,
 *       {@code inWall}, fall &amp; {@code fireImmune()} immunity.</li>
 *   <li>Strict Client/Server isolation: ZERO {@code net.minecraft.client.*} imports.</li>
 *   <li>ZERO block destruction, ZERO block placement, ZERO floor magic circles, ZERO keyframes on {@code head}.</li>
 *   <li>4 Exclusive Void-Assassin Combat Skills:
 *     <ol>
 *       <li><b>Biến Ảnh Chém Chữ Thập</b> ({@code attack_blink_cross_slash}, 4–14b):
 *           Blinks behind/flank of target ({@code 2.8b} safe check) -> {@code 0.4s} crossed-scythe telegraph
 *           -> giant 3D glowing X-slash followed {@code 0.4s} later by a secondary spatial aftershock detonation.</li>
 *       <li><b>Liên Hoàn Nguyệt Trảm Hư Không</b> ({@code attack_void_crescent_flurry}, 5–16b, ~11s CD):
 *           Fires 3 fast-flying Ender Crescent Blade Waves (left diagonal, right diagonal, tall vertical cleave,
 *           {@code 16b} range) applying knockback + {@code 2s Darkness}.</li>
 *       <li><b>Ảo Ảnh Khe Nứt Truy Sát</b> ({@code attack_phantom_mirage_ambush}, ~16s CD):
 *           Explodes wings into spore/portal mist turning briefly invisible &amp; invulnerable (NO burrowing)
 *           -> erects 3 sequential vertical {@code END_ROD}/{@code REVERSE_PORTAL} rift pillars around target
 *           ({@code 0.45s} telegraph each) -> 3 blitzing phantom slash passes leaving blazing purple ribbons.</li>
 *       <li><b>Cuồng Phong Bào Tử &amp; Không Kích Song Liềm</b> ({@code attack_warped_spore_tempest}, priority &lt;= 6b, ~15s CD):
 *           {@code 0.65s} violent 4-wing spore gale launching close foes skyward ({@code vy = +0.75})
 *           -> {@code 0.75s} leaping overhead dual-scythe dive slam detonating a void shockwave on impact.</li>
 *     </ol>
 *   </li>
 * </ul>
 */
public class WarpedVoidMantisEntity extends BaseDungeonBossEntity implements GeoEntity {
	private static final EntityDataAccessor<Integer> DATA_ACTION_STATE =
		SynchedEntityData.defineId(WarpedVoidMantisEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_NONCE =
		SynchedEntityData.defineId(WarpedVoidMantisEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_MOVING_GAIT =
		SynchedEntityData.defineId(WarpedVoidMantisEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_SPRINTING_GAIT =
		SynchedEntityData.defineId(WarpedVoidMantisEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_PHASED_OUT =
		SynchedEntityData.defineId(WarpedVoidMantisEntity.class, EntityDataSerializers.BOOLEAN);

	public static final int ACTION_NONE                  = 0;
	public static final int ACTION_BLINK_CROSS_SLASH     = 1;
	public static final int ACTION_VOID_CRESCENT_FLURRY  = 2;
	public static final int ACTION_PHANTOM_MIRAGE_AMBUSH = 3;
	public static final int ACTION_WARPED_SPORE_TEMPEST  = 4;

	// Skill timelines (1:1 synced with warped_void_mantis.animation.json)
	private static final int BLINK_SLASH_TICK            = 9;  // 0.45s (after 0.40s crossed-scythe telegraph)
	private static final int BLINK_AFTERSHOCK_TICK       = 17; // +0.40s mid-air X rift detonation
	private static final int BLINK_TOTAL_TICKS           = 32; // 1.60s

	private static final int FLURRY_SHOT1_TICK           = 7;  // 0.35s left diagonal crescent
	private static final int FLURRY_SHOT2_TICK           = 17; // 0.85s right diagonal crescent
	private static final int FLURRY_SHOT3_TICK           = 27; // 1.35s twin vertical cleave crescent
	private static final int FLURRY_TOTAL_TICKS          = 40; // 2.00s

	private static final int MIRAGE_VANISH_TICK          = 10; // 0.50s vanish in spore/portal burst
	private static final int MIRAGE_PASS1_MARK           = 11; // 0.45s pillar -> dash at tick 20
	private static final int MIRAGE_PASS1_DASH           = 20;
	private static final int MIRAGE_PASS2_MARK           = 24; // 0.45s pillar -> dash at tick 33
	private static final int MIRAGE_PASS2_DASH           = 33;
	private static final int MIRAGE_PASS3_MARK           = 37; // 0.45s pillar -> finisher dash at tick 46
	private static final int MIRAGE_PASS3_DASH           = 46;
	private static final int MIRAGE_TOTAL_TICKS          = 58; // 2.90s

	private static final int TEMPEST_FLAP_TICK           = 13; // 0.65s spore cyclone launch
	private static final int TEMPEST_DIVE_TICK           = 24; // begin plunging descent
	private static final int TEMPEST_SLAM_TICK           = 28; // 1.40s dual-scythe ground detonation
	private static final int TEMPEST_TOTAL_TICKS         = 42; // 2.10s

	// Cooldowns (ticks)
	private static final int CD_BLINK_CROSS_SLASH        = 110; // 5.5s
	private static final int CD_VOID_CRESCENT_FLURRY     = 220; // 11.0s
	private static final int CD_PHANTOM_MIRAGE_AMBUSH    = 320; // 16.0s
	private static final int CD_WARPED_SPORE_TEMPEST     = 300; // 15.0s

	// GeckoLib 4 Animations (STRICTLY ZERO KEYFRAMES ON `head`)
	private static final RawAnimation ANIM_IDLE           = RawAnimation.begin().thenLoop("animation.warped_void_mantis.idle");
	private static final RawAnimation ANIM_WALK           = RawAnimation.begin().thenLoop("animation.warped_void_mantis.walk");
	private static final RawAnimation ANIM_RUN            = RawAnimation.begin().thenLoop("animation.warped_void_mantis.run");
	private static final RawAnimation ANIM_BLINK_SLASH    = RawAnimation.begin().thenPlayAndHold("animation.warped_void_mantis.attack_blink_cross_slash");
	private static final RawAnimation ANIM_CRESCENT_FLURRY= RawAnimation.begin().thenPlayAndHold("animation.warped_void_mantis.attack_void_crescent_flurry");
	private static final RawAnimation ANIM_MIRAGE_AMBUSH  = RawAnimation.begin().thenPlayAndHold("animation.warped_void_mantis.attack_phantom_mirage_ambush");
	private static final RawAnimation ANIM_SPORE_TEMPEST  = RawAnimation.begin().thenPlayAndHold("animation.warped_void_mantis.attack_warped_spore_tempest");
	private static final RawAnimation ANIM_DEATH          = RawAnimation.begin().thenPlayAndHold("animation.warped_void_mantis.death");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private int clientLastActionNonce = -1;

	// Single-phase combat state
	private int actionTimer = 0;
	private int globalSkillLock = 16;
	private int blinkSlashCooldown = 25;
	private int crescentFlurryCooldown = 65;
	private int mirageAmbushCooldown = 130;
	private int sporeTempestCooldown = 50;

	// Skill 1 X-slash persistent anchor for delayed +0.4s aftershock
	private Vec3 xSlashCenter = Vec3.ZERO;
	private Vec3 xSlashRight = new Vec3(1.0, 0.0, 0.0);
	private Vec3 xSlashFwd = new Vec3(0.0, 0.0, 1.0);
	private boolean xSlashActive = false;

	// Skill 2 flying 3D Ender crescent blade waves
	private final List<VoidCrescentWave> activeWaves = new ArrayList<>();

	// Skill 3 phantom rift ambush anchors
	private Vec3 riftMarkPos = Vec3.ZERO;
	private Vec3 riftStartPos = Vec3.ZERO;
	private Vec3 riftEndPos = Vec3.ZERO;

	// Skill 4 airborne dive slam target
	private Vec3 tempestSlamTarget = Vec3.ZERO;
	private boolean tempestSlammed = false;

	// Warped Sanctuary Boss Arena Lock metadata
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

	public WarpedVoidMantisEntity(EntityType<? extends Monster> type, Level level) {
		super(
			type,
			level,
			Component.translatable("bossbar.chroniclekeeps.warped_void_mantis"),
			BossEvent.BossBarColor.PURPLE,
			BossEvent.BossBarOverlay.NOTCHED_10,
			false
		);
		this.xpReward = 175;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 440.0)
			.add(Attributes.ATTACK_DAMAGE, 16.0)
			.add(Attributes.MOVEMENT_SPEED, 0.34)
			.add(Attributes.ARMOR, 12.0)
			.add(Attributes.ARMOR_TOUGHNESS, 8.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.85)
			.add(Attributes.FOLLOW_RANGE, 56.0)
			.add(Attributes.STEP_HEIGHT, 2.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ACTION_STATE, ACTION_NONE);
		builder.define(DATA_ACTION_NONCE, 0);
		builder.define(DATA_MOVING_GAIT, false);
		builder.define(DATA_SPRINTING_GAIT, false);
		builder.define(DATA_PHASED_OUT, false);
	}

	public int getActionState() {
		return this.entityData.get(DATA_ACTION_STATE);
	}

	public boolean isMovingGait() {
		return this.entityData.get(DATA_MOVING_GAIT);
	}

	public boolean isSprintingGait() {
		return this.entityData.get(DATA_SPRINTING_GAIT);
	}

	public boolean isPhasedOut() {
		return this.entityData.get(DATA_PHASED_OUT);
	}

	private void setPhasedOut(boolean phased) {
		this.entityData.set(DATA_PHASED_OUT, phased);
		this.setInvisible(phased);
		this.setSilent(phased);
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

	public void configureSanctuaryArena(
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
		this.goalSelector.addGoal(1, new VoidMantisCombatGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 32.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	public boolean isInvulnerableTo(DamageSource source) {
		if (isPhasedOut()
			&& !source.is(DamageTypes.FELL_OUT_OF_WORLD)
			&& !source.is(DamageTypes.GENERIC_KILL)) {
			return true;
		}
		if (source.is(DamageTypes.IN_WALL)
			|| source.is(DamageTypes.FALL)
			|| source.is(DamageTypes.CACTUS)
			|| source.is(DamageTypes.SWEET_BERRY_BUSH)) {
			return true;
		}
		return super.isInvulnerableTo(source);
	}

	@Override
	public boolean isPickable() {
		return !isPhasedOut() && super.isPickable();
	}

	@Override
	public boolean isPushable() {
		return !isPhasedOut() && super.isPushable();
	}

	@Override
	public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	public boolean fireImmune() {
		return true;
	}

	private void startAction(int actionState) {
		this.entityData.set(DATA_ACTION_STATE, actionState);
		this.entityData.set(DATA_ACTION_NONCE, this.entityData.get(DATA_ACTION_NONCE) + 1);
		this.actionTimer = 0;
	}

	private void finishAction(int lockTicks) {
		if (isPhasedOut()) {
			setPhasedOut(false);
		}
		this.xSlashActive = false;
		this.entityData.set(DATA_ACTION_STATE, ACTION_NONE);
		this.actionTimer = 0;
		this.globalSkillLock = Math.max(this.globalSkillLock, lockTicks);
	}

	private Vec3 getForwardVec(float yawDeg) {
		float rad = yawDeg * Mth.DEG_TO_RAD;
		return new Vec3(-Mth.sin(rad), 0.0, Mth.cos(rad));
	}

	private void faceYawInstant(float yawDeg) {
		this.setYRot(yawDeg);
		this.yBodyRot = yawDeg;
		this.yHeadRot = yawDeg;
		this.setXRot(0.0f);
	}

	private void faceTargetSmoothly(LivingEntity target, float maxTurnDeg) {
		double dx = target.getX() - this.getX();
		double dz = target.getZ() - this.getZ();
		if (dx * dx + dz * dz < 1.0E-4) {
			return;
		}
		float desiredYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
		float newYaw = Mth.approachDegrees(this.getYRot(), desiredYaw, maxTurnDeg);
		faceYawInstant(newYaw);
	}

	private double clampArenaX(double x) {
		if (this.arenaConfigured && this.arenaMin != null && this.arenaMax != null) {
			return Mth.clamp(x, this.arenaMin.getX() + 2.5, this.arenaMax.getX() - 1.5);
		}
		return x;
	}

	private double clampArenaZ(double z) {
		if (this.arenaConfigured && this.arenaMin != null && this.arenaMax != null) {
			return Mth.clamp(z, this.arenaMin.getZ() + 2.5, this.arenaMax.getZ() - 1.5);
		}
		return z;
	}

	private double resolveGroundY(ServerLevel sl, double x, double refY, double z) {
		int bx = Mth.floor(x);
		int bz = Mth.floor(z);
		int baseY = Mth.floor(refY);
		for (int dy = 3; dy >= -4; dy--) {
			BlockPos check = new BlockPos(bx, baseY + dy, bz);
			if (!sl.getBlockState(check).getCollisionShape(sl, check).isEmpty()
				&& sl.getBlockState(check.above()).getCollisionShape(sl, check.above()).isEmpty()
				&& sl.getBlockState(check.above(2)).getCollisionShape(sl, check.above(2)).isEmpty()) {
				return check.getY() + 1.0;
			}
		}
		return refY;
	}

	@Nullable
	private Vec3 findSafeTeleportPos(ServerLevel sl, Vec3 anchor, double desiredAngleRad, double dist) {
		double[] offsets = {0.0, 0.55, -0.55, 1.15, -1.15, Math.PI * 0.5, -Math.PI * 0.5, Math.PI};
		for (double off : offsets) {
			double ang = desiredAngleRad + off;
			double cx = clampArenaX(anchor.x + Math.cos(ang) * dist);
			double cz = clampArenaZ(anchor.z + Math.sin(ang) * dist);
			double cy = resolveGroundY(sl, cx, anchor.y, cz);
			AABB testBox = this.getDimensions(this.getPose()).makeBoundingBox(cx, cy, cz);
			if (sl.noCollision(this, testBox.deflate(0.15))) {
				return new Vec3(cx, cy, cz);
			}
		}
		return null;
	}

	private boolean isValidVictim(LivingEntity entity) {
		return entity.isAlive()
			&& !entity.isSpectator()
			&& entity != this
			&& !(entity instanceof WarpedVoidMantisEntity);
	}

	private void sendCameraShake(ServerLevel sl, Vec3 origin, float intensity, int durationTicks, float maxRadius) {
		GauntletEffectsS2CPacket.sendToNearby(
			sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
			origin, intensity, durationTicks, maxRadius
		);
	}

	@Override
	protected void tickDeath() {
		super.tickDeath();
		if (this.level() instanceof ServerLevel sl && this.deathTime <= 28 && this.deathTime % 2 == 0) {
			Vec3 bodyMid = this.position().add(0.0, 1.6, 0.0);
			sl.sendParticles(ParticleTypes.PORTAL, bodyMid.x, bodyMid.y, bodyMid.z, 12, 1.1, 1.0, 1.1, 0.45);
			sl.sendParticles(ParticleTypes.WARPED_SPORE, bodyMid.x, bodyMid.y + 0.4, bodyMid.z, 8, 1.2, 0.9, 1.2, 0.04);
		}
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}

		if (this.globalSkillLock > 0) this.globalSkillLock--;
		if (this.blinkSlashCooldown > 0) this.blinkSlashCooldown--;
		if (this.crescentFlurryCooldown > 0) this.crescentFlurryCooldown--;
		if (this.mirageAmbushCooldown > 0) this.mirageAmbushCooldown--;
		if (this.sporeTempestCooldown > 0) this.sporeTempestCooldown--;

		// Ambient Warped Spore & Portal particles drifting gently off the Void-Mantis
		if (this.isAlive() && !isPhasedOut() && this.tickCount % 4 == 0) {
			sl.sendParticles(ParticleTypes.WARPED_SPORE, this.getX(), this.getY() + 2.1, this.getZ(), 4, 1.15, 1.10, 1.15, 0.02);
			sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 2.0, this.getZ(), 3, 0.85, 1.05, 0.85, 0.15);
		}

		// Sync agile mantis locomotion gait
		double horizSpeedSq = this.getDeltaMovement().horizontalDistanceSqr();
		double stepDeltaSq = (this.getX() - this.xo) * (this.getX() - this.xo) + (this.getZ() - this.zo) * (this.getZ() - this.zo);
		boolean navActive = !this.getNavigation().isDone() && this.getNavigation().isInProgress();
		boolean moving = getActionState() == ACTION_NONE && !isPhasedOut()
			&& (horizSpeedSq > 1.0E-4 || stepDeltaSq > 1.0E-4 || navActive);
		boolean sprinting = moving && (horizSpeedSq > 0.030 || stepDeltaSq > 0.036);
		this.entityData.set(DATA_MOVING_GAIT, moving);
		this.entityData.set(DATA_SPRINTING_GAIT, sprinting);

		// Always tick active flying Ender Crescent Blade Waves (Skill 2)
		tickVoidCrescentWaves(sl);

		// Tick active single-phase combat skill state machine
		int act = getActionState();
		if (act != ACTION_NONE) {
			this.actionTimer++;
			switch (act) {
				case ACTION_BLINK_CROSS_SLASH     -> tickBlinkCrossSlash(sl);
				case ACTION_VOID_CRESCENT_FLURRY  -> tickVoidCrescentFlurry(sl);
				case ACTION_PHANTOM_MIRAGE_AMBUSH -> tickPhantomMirageAmbush(sl);
				case ACTION_WARPED_SPORE_TEMPEST  -> tickWarpedSporeTempest(sl);
				default -> finishAction(14);
			}
		}

		tickSanctuaryArena(sl);
	}

	// =========================================================================
	// SKILL 1: BIẾN ẢNH CHÉM CHỮ THẬP (`attack_blink_cross_slash`, 4–14b)
	// Instant safe blink 2.8b behind/flank target (REVERSE_PORTAL + PORTAL + ENDERMAN_TELEPORT)
	// -> 0.40s crossed-scythe telegraph (DRAGON_BREATH + END_ROD)
	// -> 3D giant X-slash (DRAGON_BREATH + SWEEP_ATTACK + CRIT + high-pitch PLAYER_ATTACK_SWEEP)
	// -> +0.40s secondary mid-air X aftershock detonation (PORTAL + EXPLOSION + Camera Shake)!
	// =========================================================================
	private void triggerBlinkCrossSlash(ServerLevel sl, LivingEntity target) {
		startAction(ACTION_BLINK_CROSS_SLASH);
		this.blinkSlashCooldown = CD_BLINK_CROSS_SLASH;
		this.xSlashActive = false;
		this.getNavigation().stop();

		// Departure portal explosion
		Vec3 startPos = this.position().add(0.0, 2.0, 0.0);
		sl.sendParticles(ParticleTypes.REVERSE_PORTAL, startPos.x, startPos.y, startPos.z, 26, 0.85, 1.35, 0.85, 0.16);
		sl.sendParticles(ParticleTypes.PORTAL, startPos.x, startPos.y, startPos.z, 28, 0.90, 1.35, 0.90, 0.45);
		sl.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, this.getSoundSource(), 2.00f, 0.86f);

		// Compute target's rear or flank direction (~2.8 blocks away, verified wall-safe!)
		float targetLookRad = target.getYRot() * Mth.DEG_TO_RAD;
		// Behind target = opposite of target's forward (-sin, cos), angle in atan2(z, x)
		double rearX = Mth.sin(targetLookRad);
		double rearZ = -Mth.cos(targetLookRad);
		double baseAng = Math.atan2(rearZ, rearX);
		if (this.random.nextFloat() < 0.40f) {
			baseAng += (this.random.nextBoolean() ? 1.0 : -1.0) * (Math.PI * 0.42); // sudden flank!
		}
		Vec3 safeBlink = findSafeTeleportPos(sl, target.position(), baseAng, 2.8);
		if (safeBlink != null) {
			this.setPos(safeBlink.x, safeBlink.y, safeBlink.z);
			this.setDeltaMovement(Vec3.ZERO);
		}
		faceTargetSmoothly(target, 180.0f);

		// Arrival portal burst
		Vec3 arrPos = this.position().add(0.0, 2.0, 0.0);
		sl.sendParticles(ParticleTypes.REVERSE_PORTAL, arrPos.x, arrPos.y, arrPos.z, 28, 0.85, 1.35, 0.85, 0.18);
		sl.sendParticles(ParticleTypes.PORTAL, arrPos.x, arrPos.y, arrPos.z, 28, 0.90, 1.35, 0.90, 0.45);
		sl.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, this.getSoundSource(), 1.95f, 1.12f);
	}

	private void tickBlinkCrossSlash(ServerLevel sl) {
		this.getNavigation().stop();
		this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
		LivingEntity target = this.getTarget();

		// Ticks 1..8 (0.40s): Crossed scythes telegraph crackling DRAGON_BREATH + END_ROD in front of chest!
		if (this.actionTimer < BLINK_SLASH_TICK) {
			if (target != null && target.isAlive()) {
				faceTargetSmoothly(target, 32.0f);
			}
			Vec3 fwd = getForwardVec(this.getYRot());
			Vec3 chest = this.position().add(fwd.scale(1.65)).add(0.0, 2.15, 0.0);
			sl.sendParticles(ParticleTypes.DRAGON_BREATH, chest.x, chest.y, chest.z, 6, 0.45, 0.45, 0.45, 0.03);
			sl.sendParticles(ParticleTypes.END_ROD, chest.x, chest.y, chest.z, 4, 0.42, 0.42, 0.42, 0.03);
			return;
		}

		// Tick 9 (0.45s): GIANT 3D X-SLASH CUT!
		if (this.actionTimer == BLINK_SLASH_TICK) {
			if (target != null && target.isAlive()) {
				faceTargetSmoothly(target, 45.0f);
			}
			Vec3 fwd = getForwardVec(this.getYRot());
			Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
			this.xSlashFwd = fwd;
			this.xSlashRight = right;
			this.xSlashCenter = this.position().add(fwd.scale(2.55)).add(0.0, 1.90, 0.0);
			this.xSlashActive = true;

			render3DXSlash(sl, this.xSlashCenter, right, 2.25, false);
			sl.playSound(null, BlockPos.containing(this.xSlashCenter), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 2.00f, 1.38f);
			sl.playSound(null, BlockPos.containing(this.xSlashCenter), SoundEvents.ENDERMAN_SCREAM, this.getSoundSource(), 1.20f, 1.45f);

			AABB slashBox = new AABB(this.xSlashCenter, this.xSlashCenter).inflate(3.4, 2.9, 3.4);
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, slashBox)) {
				if (!isValidVictim(victim)) {
					continue;
				}
				victim.invulnerableTime = 0;
				if (victim.hurt(this.damageSources().mobAttack(this), 13.0f)) {
					victim.setDeltaMovement(fwd.x * 0.45, 0.20, fwd.z * 0.45);
					victim.hurtMarked = true;
				}
			}
			return;
		}

		// Ticks 10..16: Spatial X rift hovers crackling mid-air before secondary detonation (+0.40s)!
		if (this.actionTimer < BLINK_AFTERSHOCK_TICK && this.xSlashActive) {
			if (this.actionTimer % 2 == 0) {
				for (int arm = -1; arm <= 1; arm += 2) {
					for (int i = -4; i <= 4; i += 2) {
						double u = (i / 4.0) * 2.15;
						Vec3 pt = this.xSlashCenter.add(this.xSlashRight.scale(u)).add(0.0, arm * u * 0.85, 0.0);
						sl.sendParticles(ParticleTypes.END_ROD, pt.x, pt.y, pt.z, 1, 0.08, 0.08, 0.08, 0.01);
						sl.sendParticles(ParticleTypes.REVERSE_PORTAL, pt.x, pt.y, pt.z, 1, 0.12, 0.12, 0.12, 0.05);
					}
				}
			}
			return;
		}

		// Tick 17 (0.85s): SECONDARY SPATIAL X AFTERSHOCK EXPLOSION!
		if (this.actionTimer == BLINK_AFTERSHOCK_TICK && this.xSlashActive) {
			this.xSlashActive = false;
			render3DXSlash(sl, this.xSlashCenter, this.xSlashRight, 2.35, true);
			sl.playSound(null, BlockPos.containing(this.xSlashCenter), SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 1.90f, 1.25f);
			sl.playSound(null, BlockPos.containing(this.xSlashCenter), SoundEvents.ENDERMAN_TELEPORT, this.getSoundSource(), 1.65f, 0.72f);
			sendCameraShake(sl, this.xSlashCenter, 0.90f, 11, 38.0f);

			AABB afterBox = new AABB(this.xSlashCenter, this.xSlashCenter).inflate(3.8, 3.2, 3.8);
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, afterBox)) {
				if (!isValidVictim(victim)) {
					continue;
				}
				victim.invulnerableTime = 0;
				if (victim.hurt(this.damageSources().magic(), 14.0f)) {
					Vec3 push = this.xSlashFwd.scale(0.95);
					victim.setDeltaMovement(push.x, 0.42, push.z);
					victim.hurtMarked = true;
				}
			}
			return;
		}

		if (this.actionTimer >= BLINK_TOTAL_TICKS) {
			finishAction(15);
		}
	}

	private void render3DXSlash(ServerLevel sl, Vec3 center, Vec3 right, double halfSpan, boolean aftershock) {
		for (int arm = -1; arm <= 1; arm += 2) {
			for (int i = -6; i <= 6; i++) {
				double u = (i / 6.0) * halfSpan;
				Vec3 pt = center.add(right.scale(u)).add(0.0, arm * u * 0.85, 0.0);
				if (!aftershock) {
					sl.sendParticles(ParticleTypes.DRAGON_BREATH, pt.x, pt.y, pt.z, 2, 0.12, 0.12, 0.12, 0.03);
					sl.sendParticles(ParticleTypes.CRIT, pt.x, pt.y, pt.z, 2, 0.15, 0.15, 0.15, 0.08);
					if (i % 3 == 0) {
						sl.sendParticles(ParticleTypes.SWEEP_ATTACK, pt.x, pt.y, pt.z, 1, 0.10, 0.10, 0.10, 0.0);
						sl.sendParticles(ParticleTypes.END_ROD, pt.x, pt.y, pt.z, 1, 0.08, 0.08, 0.08, 0.02);
					}
				} else {
					sl.sendParticles(ParticleTypes.PORTAL, pt.x, pt.y, pt.z, 5, 0.25, 0.25, 0.25, 0.35);
					sl.sendParticles(ParticleTypes.DRAGON_BREATH, pt.x, pt.y, pt.z, 2, 0.20, 0.20, 0.20, 0.06);
					if (i % 3 == 0) {
						sl.sendParticles(ParticleTypes.EXPLOSION, pt.x, pt.y, pt.z, 1, 0.18, 0.18, 0.18, 0.0);
					}
				}
			}
		}
	}

	// =========================================================================
	// SKILL 2: LIÊN HOÀN NGUYỆT TRẢM HƯ KHÔNG (`attack_void_crescent_flurry`, 5–16b, ~11s CD)
	// Left scythe -> Right scythe -> Twin vertical overhead cleave launching 3 fast 16-block
	// 3D Ender Crescent Blade Waves (DRAGON_BREATH + END_ROD + REVERSE_PORTAL + WARPED_SPORE),
	// PLAYER_ATTACK_SWEEP + SHULKER_SHOOT, hitting with CRIT + knockback + 2s Darkness!
	// =========================================================================
	private void triggerVoidCrescentFlurry() {
		startAction(ACTION_VOID_CRESCENT_FLURRY);
		this.crescentFlurryCooldown = CD_VOID_CRESCENT_FLURRY;
		this.getNavigation().stop();
	}

	private void tickVoidCrescentFlurry(ServerLevel sl) {
		this.getNavigation().stop();
		this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
		LivingEntity target = this.getTarget();
		if (target != null && target.isAlive() && this.actionTimer <= FLURRY_SHOT3_TICK) {
			faceTargetSmoothly(target, 26.0f);
		}

		if (this.actionTimer == FLURRY_SHOT1_TICK) {
			launchCrescentWave(sl, target, 26.0f, 2.35, 11.0f, 0.85f);
		} else if (this.actionTimer == FLURRY_SHOT2_TICK) {
			launchCrescentWave(sl, target, -26.0f, 2.35, 11.0f, 0.98f);
		} else if (this.actionTimer == FLURRY_SHOT3_TICK) {
			launchCrescentWave(sl, target, 90.0f, 3.15, 14.0f, 0.72f);
			sendCameraShake(sl, this.position(), 0.55f, 7, 32.0f);
		}

		if (this.actionTimer >= FLURRY_TOTAL_TICKS) {
			finishAction(16);
		}
	}

	private void launchCrescentWave(ServerLevel sl, @Nullable LivingEntity target, float tiltDeg, double arcRadius, float damage, float pitch) {
		Vec3 origin = this.position().add(getForwardVec(this.getYRot()).scale(1.85)).add(0.0, 2.25, 0.0);
		Vec3 dir;
		if (target != null && target.isAlive()) {
			Vec3 aim = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
			Vec3 delta = aim.subtract(origin);
			dir = delta.lengthSqr() > 1.0E-4 ? delta.normalize() : getForwardVec(this.getYRot());
		} else {
			dir = getForwardVec(this.getYRot());
		}

		this.activeWaves.add(new VoidCrescentWave(origin, dir, tiltDeg, arcRadius, damage, 16.0, 1.25));
		sl.playSound(null, BlockPos.containing(origin), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.95f, pitch + 0.30f);
		sl.playSound(null, BlockPos.containing(origin), SoundEvents.SHULKER_SHOOT, this.getSoundSource(), 1.90f, pitch);
	}

	private void tickVoidCrescentWaves(ServerLevel sl) {
		if (this.activeWaves.isEmpty()) {
			return;
		}
		Iterator<VoidCrescentWave> it = this.activeWaves.iterator();
		while (it.hasNext()) {
			VoidCrescentWave w = it.next();
			Vec3 prev = w.pos;
			Vec3 next = prev.add(w.dir.scale(w.speed));

			BlockHitResult wallHit = sl.clip(new ClipContext(
				prev, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
			));
			if (wallHit.getType() != HitResult.Type.MISS) {
				Vec3 hp = wallHit.getLocation();
				sl.sendParticles(ParticleTypes.DRAGON_BREATH, hp.x, hp.y, hp.z, 12, 0.45, 0.45, 0.45, 0.08);
				sl.sendParticles(ParticleTypes.REVERSE_PORTAL, hp.x, hp.y, hp.z, 10, 0.40, 0.40, 0.40, 0.14);
				it.remove();
				continue;
			}

			w.pos = next;
			w.traveled += w.speed;

			// Compute tilted crescent arc basis perpendicular to travel direction
			Vec3 upRef = Math.abs(w.dir.y) > 0.92 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
			Vec3 baseRight = w.dir.cross(upRef).normalize();
			Vec3 baseUp = baseRight.cross(w.dir).normalize();
			float rad = w.tiltDeg * Mth.DEG_TO_RAD;
			Vec3 arcAxis = baseRight.scale(Mth.cos(rad)).add(baseUp.scale(Mth.sin(rad))).normalize();

			// Render thick curved crescent blade arc (9 curved stations)
			for (int i = -4; i <= 4; i++) {
				double frac = i / 4.0; // -1 .. +1
				double lat = frac * w.arcRadius;
				double curveBack = (1.0 - frac * frac) * 0.85; // forward-bowed crescent shape!
				Vec3 pt = w.pos.add(arcAxis.scale(lat)).add(w.dir.scale(curveBack));
				sl.sendParticles(ParticleTypes.DRAGON_BREATH, pt.x, pt.y, pt.z, 2, 0.10, 0.10, 0.10, 0.02);
				sl.sendParticles(ParticleTypes.END_ROD, pt.x, pt.y, pt.z, 1, 0.06, 0.06, 0.06, 0.01);
				if (i % 2 == 0) {
					sl.sendParticles(ParticleTypes.REVERSE_PORTAL, pt.x, pt.y, pt.z, 1, 0.14, 0.14, 0.14, 0.06);
					sl.sendParticles(ParticleTypes.WARPED_SPORE, pt.x, pt.y, pt.z, 1, 0.16, 0.16, 0.16, 0.02);
				}
			}

			// Entity hit detection along wave sweep
			AABB hitBox = new AABB(prev, next).inflate(w.arcRadius * 0.68, w.tiltDeg > 60.0f ? w.arcRadius * 0.90 : 1.55, w.arcRadius * 0.68);
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, hitBox)) {
				if (!isValidVictim(victim) || w.hitIds.contains(victim.getUUID())) {
					continue;
				}
				victim.invulnerableTime = 0;
				if (victim.hurt(this.damageSources().magic(), w.damage)) {
					w.hitIds.add(victim.getUUID());
					victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0)); // 2s Darkness!
					Vec3 push = new Vec3(w.dir.x, 0.0, w.dir.z);
					Vec3 flat = push.lengthSqr() > 1.0E-4 ? push.normalize().scale(0.68) : new Vec3(0.68, 0.0, 0.0);
					victim.setDeltaMovement(flat.x, 0.28, flat.z);
					victim.hurtMarked = true;
					sl.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY() + 1.1, victim.getZ(), 16, 0.45, 0.55, 0.45, 0.25);
				}
			}

			if (w.traveled >= w.maxRange) {
				it.remove();
			}
		}
	}

	// =========================================================================
	// SKILL 3: ẢO ẢNH KHE NỨT TRUY SÁT (`attack_phantom_mirage_ambush`, ~16s CD)
	// 0.50s wing burst vanish (WARPED_SPORE + PORTAL, brief invisibility + invulnerability — NEVER burrows!)
	// -> 3 sequential vertical END_ROD + REVERSE_PORTAL rift pillars around target (0.45s telegraph each, NO floor circles!)
	// -> 3 blitzing phantom slashes cutting across target leaving blazing purple ribbons + Camera Shake on 3rd finisher!
	// =========================================================================
	private void triggerPhantomMirageAmbush(ServerLevel sl) {
		startAction(ACTION_PHANTOM_MIRAGE_AMBUSH);
		this.mirageAmbushCooldown = CD_PHANTOM_MIRAGE_AMBUSH;
		this.getNavigation().stop();
		Vec3 mid = this.position().add(0.0, 2.0, 0.0);
		sl.sendParticles(ParticleTypes.WARPED_SPORE, mid.x, mid.y, mid.z, 45, 1.85, 1.50, 1.85, 0.14);
		sl.sendParticles(ParticleTypes.PORTAL, mid.x, mid.y, mid.z, 40, 1.50, 1.45, 1.50, 0.55);
		sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, this.getSoundSource(), 1.95f, 1.32f);
		sl.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, this.getSoundSource(), 2.00f, 0.72f);
	}

	private void tickPhantomMirageAmbush(ServerLevel sl) {
		this.getNavigation().stop();
		this.setDeltaMovement(Vec3.ZERO);
		LivingEntity target = this.getTarget();

		// Ticks 1..9 (0.50s): Wings burst wide in swirling spore/portal mist before vanishing
		if (this.actionTimer < MIRAGE_VANISH_TICK) {
			if (this.actionTimer % 2 == 0) {
				Vec3 mid = this.position().add(0.0, 2.0, 0.0);
				sl.sendParticles(ParticleTypes.WARPED_SPORE, mid.x, mid.y, mid.z, 16, 1.6, 1.2, 1.6, 0.10);
				sl.sendParticles(ParticleTypes.REVERSE_PORTAL, mid.x, mid.y, mid.z, 12, 1.2, 1.2, 1.2, 0.15);
			}
			return;
		}

		// Tick 10: Enter shadow-rift invisibility (invulnerable, ZERO burrowing!)
		if (this.actionTimer == MIRAGE_VANISH_TICK) {
			setPhasedOut(true);
			Vec3 mid = this.position().add(0.0, 2.0, 0.0);
			sl.sendParticles(ParticleTypes.PORTAL, mid.x, mid.y, mid.z, 42, 1.4, 1.4, 1.4, 0.50);
			sl.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, this.getSoundSource(), 2.00f, 0.65f);
			return;
		}

		// Mark 3 sequential vertical rift ambush pillars (0.45s telegraph each!)
		if (this.actionTimer == MIRAGE_PASS1_MARK || this.actionTimer == MIRAGE_PASS2_MARK || this.actionTimer == MIRAGE_PASS3_MARK) {
			int passIdx = this.actionTimer == MIRAGE_PASS1_MARK ? 0 : (this.actionTimer == MIRAGE_PASS2_MARK ? 1 : 2);
			preparePhantomRiftPass(sl, target, passIdx);
			return;
		}

		// Stream vertical slender END_ROD + REVERSE_PORTAL rift pillar during each 0.45s telegraph (NO floor circles!)
		if ((this.actionTimer > MIRAGE_PASS1_MARK && this.actionTimer < MIRAGE_PASS1_DASH)
			|| (this.actionTimer > MIRAGE_PASS2_MARK && this.actionTimer < MIRAGE_PASS2_DASH)
			|| (this.actionTimer > MIRAGE_PASS3_MARK && this.actionTimer < MIRAGE_PASS3_DASH)) {
			emitVerticalRiftPillar(sl, this.riftMarkPos);
			return;
		}

		// Execute 3 high-speed phantom blitz slashes across target!
		if (this.actionTimer == MIRAGE_PASS1_DASH || this.actionTimer == MIRAGE_PASS2_DASH || this.actionTimer == MIRAGE_PASS3_DASH) {
			boolean finisher = (this.actionTimer == MIRAGE_PASS3_DASH);
			executePhantomBlitzSlash(sl, finisher);
			return;
		}

		// Re-vanish briefly after passes 1 & 2 (remain visible after pass 3 finisher!)
		if (this.actionTimer == MIRAGE_PASS1_DASH + 3 || this.actionTimer == MIRAGE_PASS2_DASH + 3) {
			setPhasedOut(true);
			Vec3 mid = this.position().add(0.0, 2.0, 0.0);
			sl.sendParticles(ParticleTypes.REVERSE_PORTAL, mid.x, mid.y, mid.z, 22, 0.9, 1.2, 0.9, 0.18);
			return;
		}

		if (this.actionTimer >= MIRAGE_TOTAL_TICKS) {
			finishAction(22);
		}
	}

	private void preparePhantomRiftPass(ServerLevel sl, @Nullable LivingEntity target, int passIdx) {
		Vec3 center = (target != null && target.isAlive()) ? target.position() : this.position();
		double ang = (passIdx * 2.15) + this.random.nextDouble() * 0.55;
		double startX = clampArenaX(center.x + Math.cos(ang) * 4.2);
		double startZ = clampArenaZ(center.z + Math.sin(ang) * 4.2);
		double endX = clampArenaX(center.x - Math.cos(ang) * 3.8);
		double endZ = clampArenaZ(center.z - Math.sin(ang) * 3.8);
		double markY = resolveGroundY(sl, center.x, center.y, center.z);
		double startY = resolveGroundY(sl, startX, center.y, startZ);
		double endY = resolveGroundY(sl, endX, center.y, endZ);

		this.riftMarkPos = new Vec3(center.x, markY, center.z);
		this.riftStartPos = new Vec3(startX, startY, startZ);
		this.riftEndPos = new Vec3(endX, endY, endZ);

		emitVerticalRiftPillar(sl, this.riftMarkPos);
		sl.playSound(null, BlockPos.containing(this.riftMarkPos), SoundEvents.ENDERMAN_TELEPORT, this.getSoundSource(), 1.65f, 1.28f + passIdx * 0.12f);
	}

	private void emitVerticalRiftPillar(ServerLevel sl, Vec3 base) {
		for (int h = 0; h < 8; h++) {
			double py = base.y + 0.35 + h * 0.60; // Slender 4.6-block vertical spatial rift column (ZERO floor circles!)
			sl.sendParticles(ParticleTypes.END_ROD, base.x, py, base.z, 1, 0.14, 0.15, 0.14, 0.01);
			sl.sendParticles(ParticleTypes.REVERSE_PORTAL, base.x, py, base.z, 2, 0.22, 0.18, 0.22, 0.08);
		}
	}

	private void executePhantomBlitzSlash(ServerLevel sl, boolean finisher) {
		// Reappear cleanly at destination end of the blitz corridor
		Vec3 safeEnd = findSafeTeleportPos(sl, this.riftEndPos, 0.0, 0.0);
		Vec3 actualEnd = safeEnd != null ? safeEnd : this.riftEndPos;
		setPhasedOut(false);
		this.setPos(actualEnd.x, actualEnd.y, actualEnd.z);

		Vec3 delta = actualEnd.subtract(this.riftStartPos);
		Vec3 flatDir = new Vec3(delta.x, 0.0, delta.z);
		double len = Math.max(1.0, flatDir.length());
		Vec3 unitDir = flatDir.scale(1.0 / len);
		float dashYaw = (float) (Mth.atan2(unitDir.z, unitDir.x) * Mth.RAD_TO_DEG) - 90.0f;
		faceYawInstant(dashYaw);

		// Draw blazing violet-magenta phantom slash ribbon along the entire blitz path!
		int steps = Math.max(12, (int) (len * 2.4));
		for (int i = 0; i <= steps; i++) {
			double t = i / (double) steps;
			Vec3 pt = this.riftStartPos.lerp(actualEnd, t).add(0.0, 1.55 + Math.sin(t * Math.PI) * 0.45, 0.0);
			sl.sendParticles(ParticleTypes.DRAGON_BREATH, pt.x, pt.y, pt.z, finisher ? 4 : 3, 0.28, 0.30, 0.28, 0.04);
			sl.sendParticles(ParticleTypes.REVERSE_PORTAL, pt.x, pt.y, pt.z, 2, 0.25, 0.28, 0.25, 0.10);
			if (i % 3 == 0) {
				sl.sendParticles(ParticleTypes.SWEEP_ATTACK, pt.x, pt.y, pt.z, 1, 0.20, 0.20, 0.20, 0.0);
				sl.sendParticles(ParticleTypes.GUST, pt.x, pt.y, pt.z, 1, 0.25, 0.25, 0.25, 0.0);
			}
			if (finisher && i % 4 == 0) {
				sl.sendParticles(ParticleTypes.EXPLOSION, pt.x, pt.y, pt.z, 1, 0.25, 0.25, 0.25, 0.0);
			}
		}

		sl.playSound(null, BlockPos.containing(this.riftMarkPos), SoundEvents.ENDERMAN_TELEPORT, this.getSoundSource(), 2.00f, finisher ? 0.65f : 1.05f);
		sl.playSound(null, BlockPos.containing(this.riftMarkPos), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 2.00f, finisher ? 0.72f : 1.25f);
		if (finisher) {
			sl.playSound(null, BlockPos.containing(this.riftMarkPos), SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 1.90f, 1.15f);
			sendCameraShake(sl, this.riftMarkPos, 1.08f, 14, 44.0f);
		}

		// Hit every victim crossing the phantom slash corridor!
		AABB lineBox = new AABB(this.riftStartPos, actualEnd).inflate(2.35, 2.80, 2.35);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, lineBox)) {
			if (!isValidVictim(victim)) {
				continue;
			}
			Vec3 vPos = victim.position();
			Vec3 rel = vPos.subtract(this.riftStartPos);
			double proj = Mth.clamp(rel.x * unitDir.x + rel.z * unitDir.z, 0.0, len);
			Vec3 closest = this.riftStartPos.add(unitDir.scale(proj));
			double dx = vPos.x - closest.x;
			double dz = vPos.z - closest.z;
			if (dx * dx + dz * dz <= 2.45 * 2.45) {
				victim.invulnerableTime = 0;
				if (victim.hurt(this.damageSources().mobAttack(this), finisher ? 16.0f : 11.0f)) {
					if (finisher) {
						victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0));
					}
					double kb = finisher ? 1.15 : 0.45;
					victim.setDeltaMovement(unitDir.x * kb, finisher ? 0.48 : 0.22, unitDir.z * kb);
					victim.hurtMarked = true;
				}
			}
		}
	}

	// =========================================================================
	// SKILL 4: CUỒNG PHONG BÀO TỬ & KHÔNG KÍCH SONG LIỀM (`attack_warped_spore_tempest`, priority <= 6b, ~15s CD)
	// Phase 1 (0.65s): Spread all 4 wings wide -> violent flap cyclone (WARPED_SPORE + GUST_EMITTER_LARGE +
	//                  REVERSE_PORTAL + loud ENDER_DRAGON_FLAP) launching nearby foes skyward (vy = +0.75) + boss leaps up!
	// Phase 2 (0.75s): Dive straight down slamming both giant scythes into player's spot -> EXPLOSION_EMITTER +
	//                  DRAGON_BREATH + PORTAL + Camera Shake + GENERIC_EXPLODE (ZERO block breaking)!
	// =========================================================================
	private void triggerWarpedSporeTempest() {
		startAction(ACTION_WARPED_SPORE_TEMPEST);
		this.sporeTempestCooldown = CD_WARPED_SPORE_TEMPEST;
		this.tempestSlammed = false;
		LivingEntity target = this.getTarget();
		this.tempestSlamTarget = (target != null && target.isAlive()) ? target.position() : this.position();
		this.getNavigation().stop();
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, this.getSoundSource(), 1.85f, 1.18f);
		}
	}

	private void tickWarpedSporeTempest(ServerLevel sl) {
		this.getNavigation().stop();
		LivingEntity target = this.getTarget();

		// Phase 1 windup (ticks 1..12): Swirling upward warped spore cyclone gathering under spread wings
		if (this.actionTimer < TEMPEST_FLAP_TICK) {
			this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
			if (target != null && target.isAlive()) {
				faceTargetSmoothly(target, 28.0f);
			}
			for (int i = 0; i < 8; i++) {
				double ang = (this.actionTimer * 0.65) + (Math.PI * 2.0 * i / 8.0);
				double r = 2.8;
				sl.sendParticles(ParticleTypes.WARPED_SPORE, this.getX() + Math.cos(ang) * r, this.getY() + 1.0 + (i % 3) * 0.6, this.getZ() + Math.sin(ang) * r, 2, 0.25, 0.30, 0.25, 0.06);
				if (i % 2 == 0) {
					sl.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX() + Math.cos(ang) * r, this.getY() + 1.4, this.getZ() + Math.sin(ang) * r, 1, 0.20, 0.25, 0.20, 0.12);
				}
			}
			return;
		}

		// Tick 13 (0.65s): VIOLENT 4-WING SPORE CYCLONE — launch foes skyward (vy = +0.75) & Boss vaults up!
		if (this.actionTimer == TEMPEST_FLAP_TICK) {
			Vec3 center = this.position();
			sl.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, center.x, center.y + 1.2, center.z, 3, 1.8, 0.6, 1.8, 0.0);
			sl.sendParticles(ParticleTypes.WARPED_SPORE, center.x, center.y + 1.8, center.z, 55, 3.2, 1.6, 3.2, 0.16);
			sl.sendParticles(ParticleTypes.REVERSE_PORTAL, center.x, center.y + 1.6, center.z, 36, 2.8, 1.4, 2.8, 0.24);
			sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, this.getSoundSource(), 2.00f, 0.88f);
			sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, this.getSoundSource(), 1.85f, 1.28f);
			sendCameraShake(sl, center, 0.62f, 9, 36.0f);

			double galeR = 6.5;
			AABB galeBox = new AABB(center, center).inflate(galeR, 4.2, galeR);
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, galeBox)) {
				if (!isValidVictim(victim) || victim.position().distanceToSqr(center) > galeR * galeR) {
					continue;
				}
				victim.invulnerableTime = 0;
				if (victim.hurt(this.damageSources().mobAttack(this), 9.0f)) {
					Vec3 away = victim.position().subtract(center);
					Vec3 flat = new Vec3(away.x, 0.0, away.z);
					Vec3 push = flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(0.65) : new Vec3(0.65, 0.0, 0.0);
					victim.setDeltaMovement(push.x, 0.75, push.z);
					victim.hurtMarked = true;
				}
			}

			// Boss leaps skyward preparing aerial dual-scythe dive!
			Vec3 leapDir = Vec3.ZERO;
			if (target != null && target.isAlive()) {
				this.tempestSlamTarget = target.position();
				Vec3 toTgt = target.position().subtract(center);
				Vec3 flat = new Vec3(toTgt.x, 0.0, toTgt.z);
				double d = flat.length();
				if (d > 0.5) {
					leapDir = flat.scale(Math.min(0.65, d * 0.09) / d);
				}
			}
			this.setDeltaMovement(leapDir.x, 0.78, leapDir.z);
			this.hasImpulse = true;
			return;
		}

		// Phase 2 airborne tracking (ticks 14..23): hover & steer over player before plummeting!
		if (this.actionTimer < TEMPEST_DIVE_TICK) {
			if (target != null && target.isAlive()) {
				faceTargetSmoothly(target, 32.0f);
				this.tempestSlamTarget = new Vec3(
					clampArenaX(target.getX()),
					resolveGroundY(sl, target.getX(), target.getY(), target.getZ()),
					clampArenaZ(target.getZ())
				);
				Vec3 toAim = this.tempestSlamTarget.subtract(this.position());
				this.setDeltaMovement(
					Mth.clamp(toAim.x * 0.22, -0.75, 0.75),
					this.getDeltaMovement().y * 0.85,
					Mth.clamp(toAim.z * 0.22, -0.75, 0.75)
				);
				this.hasImpulse = true;
			}
			sl.sendParticles(ParticleTypes.DRAGON_BREATH, this.getX(), this.getY() + 1.8, this.getZ(), 5, 0.75, 0.75, 0.75, 0.04);
			sl.sendParticles(ParticleTypes.WARPED_SPORE, this.getX(), this.getY() + 1.8, this.getZ(), 6, 0.90, 0.80, 0.90, 0.05);
			return;
		}

		// Plunging dive (ticks 24..27): rocket straight down onto player's spot with dual scythes overhead!
		if (this.actionTimer < TEMPEST_SLAM_TICK && !this.tempestSlammed) {
			Vec3 toLand = this.tempestSlamTarget.subtract(this.position());
			this.setDeltaMovement(
				Mth.clamp(toLand.x * 0.35, -0.85, 0.85),
				-1.15,
				Mth.clamp(toLand.z * 0.35, -0.85, 0.85)
			);
			this.hasImpulse = true;
			sl.sendParticles(ParticleTypes.DRAGON_BREATH, this.getX(), this.getY() + 1.5, this.getZ(), 8, 0.65, 0.85, 0.65, 0.05);
			sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.5, this.getZ(), 8, 0.65, 0.85, 0.65, 0.25);
			if (this.onGround()) {
				executeTempestDiveSlam(sl);
			}
			return;
		}

		// Tick 28 (1.40s): Guaranteed dual-scythe dive impact detonation!
		if (!this.tempestSlammed && this.actionTimer >= TEMPEST_SLAM_TICK) {
			executeTempestDiveSlam(sl);
			return;
		}

		this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
		if (this.actionTimer >= TEMPEST_TOTAL_TICKS) {
			finishAction(20);
		}
	}

	private void executeTempestDiveSlam(ServerLevel sl) {
		this.tempestSlammed = true;
		this.setDeltaMovement(Vec3.ZERO);
		Vec3 impact = this.position();

		sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, impact.x, impact.y + 0.8, impact.z, 2, 0.95, 0.50, 0.95, 0.0);
		sl.sendParticles(ParticleTypes.PORTAL, impact.x, impact.y + 1.0, impact.z, 52, 2.20, 1.15, 2.20, 0.55);
		sl.sendParticles(ParticleTypes.WARPED_SPORE, impact.x, impact.y + 1.1, impact.z, 40, 2.50, 1.00, 2.50, 0.14);
		for (int i = 0; i < 28; i++) {
			double ang = (Math.PI * 2.0 * i) / 28.0;
			double rx = Math.cos(ang);
			double rz = Math.sin(ang);
			sl.sendParticles(ParticleTypes.DRAGON_BREATH, impact.x + rx * 1.4, impact.y + 0.45, impact.z + rz * 1.4, 0, rx * 0.52, 0.18, rz * 0.52, 1.0);
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 2.00f, 0.82f);
		sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 2.00f, 0.65f);
		sendCameraShake(sl, impact, 1.15f, 16, 46.0f);

		double slamR = 5.6;
		AABB slamBox = new AABB(impact, impact).inflate(slamR, 4.0, slamR);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, slamBox)) {
			if (!isValidVictim(victim) || victim.position().distanceToSqr(impact) > slamR * slamR) {
				continue;
			}
			victim.invulnerableTime = 0;
			if (victim.hurt(this.damageSources().mobAttack(this), 18.0f)) {
				victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0));
				Vec3 away = victim.position().subtract(impact);
				Vec3 flat = new Vec3(away.x, 0.0, away.z);
				Vec3 push = flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(1.25) : new Vec3(1.25, 0.0, 0.0);
				victim.setDeltaMovement(push.x, 0.52, push.z);
				victim.hurtMarked = true;
			}
		}
	}

	// =========================================================================
	// WARPED SANCTUARY BOSS ARENA LOCK & REWARD CHEST UNLOCK
	// =========================================================================
	private void tickSanctuaryArena(ServerLevel sl) {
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
				sl.setBlock(bp, Blocks.CRYING_OBSIDIAN.defaultBlockState(), 3);
			}
			for (BlockPos bp : this.gateOuterBlocks) {
				sl.setBlock(bp, Blocks.BARRIER.defaultBlockState(), 3);
			}
			for (ServerPlayer sp : challengers) {
				sp.displayClientMessage(Component.translatable("message.chroniclekeeps.warped_sanctuary.arena_locked"), true);
			}
			sl.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, this.getSoundSource(), 1.8f, 0.62f);
		} else if (this.arenaLocked && challengers.isEmpty()) {
			this.emptyArenaTicks += 10;
			if (this.emptyArenaTicks >= 100) {
				this.arenaLocked = false;
				this.emptyArenaTicks = 0;
				openSanctuaryGates(sl);
				finishAction(10);
				this.activeWaves.clear();
				this.setHealth(this.getMaxHealth());
				if (this.homePos != null) {
					this.moveTo(this.homePos.getX() + 0.5, this.homePos.getY(), this.homePos.getZ() + 0.5, this.getYRot(), 0.0f);
				}
			}
		} else {
			this.emptyArenaTicks = 0;
		}
	}

	private void openSanctuaryGates(ServerLevel sl) {
		for (BlockPos bp : this.gateInnerBlocks) {
			if (sl.getBlockState(bp).is(Blocks.CRYING_OBSIDIAN) || sl.getBlockState(bp).is(Blocks.BARRIER)) {
				sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
				sl.sendParticles(ParticleTypes.PORTAL, bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, 4, 0.25, 0.25, 0.25, 0.20);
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
		if (isPhasedOut()) {
			setPhasedOut(false);
		}
		super.die(source);
		if (this.level() instanceof ServerLevel sl) {
			this.activeWaves.clear();
			this.xSlashActive = false;
			Vec3 mid = this.position().add(0.0, 2.0, 0.0);
			sl.sendParticles(ParticleTypes.PORTAL, mid.x, mid.y, mid.z, 55, 1.8, 1.6, 1.8, 0.60);
			sl.sendParticles(ParticleTypes.WARPED_SPORE, mid.x, mid.y, mid.z, 35, 1.8, 1.4, 1.8, 0.10);
			if (this.arenaConfigured && !this.rewardUnlocked) {
				this.rewardUnlocked = true;
				this.arenaLocked = false;
				openSanctuaryGates(sl);
				for (BlockPos seal : this.chestSealBlocks) {
					if (sl.getBlockState(seal).is(Blocks.BARRIER)) {
						sl.setBlock(seal, Blocks.AIR.defaultBlockState(), 3);
					}
				}
				AABB msgBox = getBossBarArenaBox() != null ? getBossBarArenaBox().inflate(12.0) : this.getBoundingBox().inflate(32.0);
				for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, msgBox)) {
					sp.displayClientMessage(Component.translatable("message.chroniclekeeps.warped_sanctuary.arena_unlocked"), false);
				}
			}
		}
	}

	// =========================================================================
	// SOUND DESIGN
	// =========================================================================
	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.ENDERMAN_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ENDERMAN_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ENDERMAN_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 0.72f;
	}

	// =========================================================================
	// GECKOLIB 4 ANIMATION CONTROLLER (5-TICK SNAPPY BLEND, ZERO KEYFRAMES ON `head`)
	// =========================================================================
	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "main_ctrl", 5, state -> {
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
					case ACTION_BLINK_CROSS_SLASH     -> state.setAndContinue(ANIM_BLINK_SLASH);
					case ACTION_VOID_CRESCENT_FLURRY  -> state.setAndContinue(ANIM_CRESCENT_FLURRY);
					case ACTION_PHANTOM_MIRAGE_AMBUSH -> state.setAndContinue(ANIM_MIRAGE_AMBUSH);
					case ACTION_WARPED_SPORE_TEMPEST  -> state.setAndContinue(ANIM_SPORE_TEMPEST);
					default -> state.setAndContinue(ANIM_IDLE);
				};
			}
			boolean moving = state.isMoving()
				|| isMovingGait()
				|| this.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4
				|| this.walkAnimation.speed() > 0.02f;
			if (moving) {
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
		tag.putBoolean("SanctuaryArenaConfigured", this.arenaConfigured);
		tag.putBoolean("SanctuaryArenaLocked", this.arenaLocked);
		tag.putBoolean("SanctuaryRewardUnlocked", this.rewardUnlocked);
		if (this.homePos != null) tag.put("SanctuaryHome", NbtUtils.writeBlockPos(this.homePos));
		if (this.arenaMin != null) tag.put("SanctuaryMin", NbtUtils.writeBlockPos(this.arenaMin));
		if (this.arenaMax != null) tag.put("SanctuaryMax", NbtUtils.writeBlockPos(this.arenaMax));
		tag.put("SanctuaryGateInner", writePosList(this.gateInnerBlocks));
		tag.put("SanctuaryGateOuter", writePosList(this.gateOuterBlocks));
		tag.put("SanctuaryChestSeals", writePosList(this.chestSealBlocks));
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.arenaConfigured = tag.getBoolean("SanctuaryArenaConfigured");
		this.arenaLocked = tag.getBoolean("SanctuaryArenaLocked");
		this.rewardUnlocked = tag.getBoolean("SanctuaryRewardUnlocked");
		this.homePos = NbtUtils.readBlockPos(tag, "SanctuaryHome").orElse(null);
		this.arenaMin = NbtUtils.readBlockPos(tag, "SanctuaryMin").orElse(null);
		this.arenaMax = NbtUtils.readBlockPos(tag, "SanctuaryMax").orElse(null);
		readPosList(tag, "SanctuaryGateInner", this.gateInnerBlocks);
		readPosList(tag, "SanctuaryGateOuter", this.gateOuterBlocks);
		readPosList(tag, "SanctuaryChestSeals", this.chestSealBlocks);
		setPhasedOut(false);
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

	private static final class VoidCrescentWave {
		Vec3 pos;
		final Vec3 dir;
		final float tiltDeg;
		final double arcRadius;
		final float damage;
		final double maxRange;
		final double speed;
		double traveled = 0.0;
		final Set<UUID> hitIds = new HashSet<>();

		VoidCrescentWave(Vec3 origin, Vec3 dir, float tiltDeg, double arcRadius, float damage, double maxRange, double speed) {
			this.pos = origin;
			this.dir = dir;
			this.tiltDeg = tiltDeg;
			this.arcRadius = arcRadius;
			this.damage = damage;
			this.maxRange = maxRange;
			this.speed = speed;
		}
	}

	// =========================================================================
	// SINGLE-PHASE WARPED VOID-MANTIS ASSASSIN AI (4 EXCLUSIVE SKILLS)
	// =========================================================================
	private static final class VoidMantisCombatGoal extends Goal {
		private final WarpedVoidMantisEntity boss;
		private int repathTicks = 0;

		private VoidMantisCombatGoal(WarpedVoidMantisEntity boss) {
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
			if (this.boss.getActionState() != ACTION_NONE) {
				return;
			}

			this.boss.getLookControl().setLookAt(target, 36.0f, 30.0f);

			double dist = this.boss.distanceTo(target);
			boolean hasLos = this.boss.hasLineOfSight(target);

			if (this.boss.globalSkillLock <= 0 && this.boss.level() instanceof ServerLevel sl) {
				// Skill 4 (Priority <= 6b): Warped Spore Tempest Wing-Launch & Diving Dual-Scythe Slam (~15s CD)
				if (dist <= 6.0 && this.boss.sporeTempestCooldown <= 0) {
					this.boss.triggerWarpedSporeTempest();
					return;
				}
				// Skill 3 (Signature Assassin): 3-Pass Phantom Rift Ambush (~16s CD)
				if (dist <= 22.0 && this.boss.mirageAmbushCooldown <= 0) {
					this.boss.triggerPhantomMirageAmbush(sl);
					return;
				}
				// Skill 2 (Mid/Long 5–16b): 3-Wave Void Crescent Flurry (~11s CD)
				if (dist >= 5.0 && dist <= 16.0 && hasLos && this.boss.crescentFlurryCooldown <= 0) {
					this.boss.triggerVoidCrescentFlurry();
					return;
				}
				// Skill 1 (4–14b or close fallback when Skill 4 on CD): Blink Behind + 3D Cross X-Slash & Aftershock (~5.5s CD)
				if (dist <= 14.0 && this.boss.blinkSlashCooldown <= 0 && (dist >= 4.0 || this.boss.sporeTempestCooldown > 0)) {
					this.boss.triggerBlinkCrossSlash(sl, target);
					return;
				}
			}

			if (--this.repathTicks <= 0) {
				this.repathTicks = dist > 9.0 ? 7 : 4;
				double moveSpeed = dist > 7.5 ? 1.24 : 1.05;
				this.boss.getNavigation().moveTo(target, moveSpeed);
			}
		}
	}
}


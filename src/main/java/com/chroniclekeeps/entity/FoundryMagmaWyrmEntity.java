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
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Sovereign Boss of {@code chroniclekeeps:basalt_foundry} (Basalt Deltas &amp; Nether Wastes — Nether) —
 * <b>Hỏa Long Trùng Bazan (Foundry Magma-Wyrm)</b> ({@code chroniclekeeps:foundry_magma_wyrm}).
 *
 * <ul>
 *   <li>Single-phase colossal serpentine basalt drill-wyrm (NO Phase 2): {@code 3.6f} uniform scale (2x),
 *       {@code 5.4f x 6.8f} hitbox, expanded frustum culling box, {@code inWall}, fall &amp; {@code fireImmune()} immunity.</li>
 *   <li>Strict Client/Server isolation: ZERO {@code net.minecraft.client.*} imports.</li>
 *   <li>ZERO block destruction, ZERO lava/fire block placement, ZERO floor magic circles, ZERO keyframes on {@code head}.</li>
 *   <li>4 Exclusive Cinematic Combat Skills (scaled for 3.6f colossal wyrm &amp; extended 13-segment tail):
 *     <ol>
 *       <li><b>Mũi Khoan Xoáy Địa Ngục</b> ({@code attack_helical_drill_charge}, 5–18b):
 *           {@code 0.65s} inward lava/flame vortex telegraph -> {@code 0.85s} high-speed 16–18b drill charge
 *           wrapped in a 3D {@code FLAME}/{@code LAVA}/{@code CRIT} double helix ({@code r = 3.2b}) + {@code GUST} + basalt spray,
 *           4 multi-hits gently dragging victims, ending in an explosive camera-shaking knockback burst.</li>
 *       <li><b>Đại Pháo Dung Nham Quét Ngang</b> ({@code attack_molten_slag_beam}, 6–20b, ~13s CD):
 *           {@code 0.80s} maw convergence charge at x2 maw height -> {@code 1.80s} continuous 18-block 3-layer molten beam sweeping
 *           smoothly {@code -55° -> +55°} ({@code 110°}) with white-hot {@code END_ROD}/{@code SMALL_FLAME} core,
 *           thick spiraling {@code FLAME}/{@code LAVA} jacket, wall/floor explosive scour sparks, continuous light camera shake,
 *           and 5-tick multi-hit scorch + 4s fire.</li>
 *       <li><b>Độn Thổ Trồi Nổ Nham Thạch</b> ({@code attack_seismic_worm_breach}, any range, ~16s CD):
 *           {@code 0.60s} basalt-shattering dive -> {@code 1.50s} submerged invulnerable subterranean chase erupting
 *           dense basalt/magma debris + smoke + lava every 2 ticks -> {@code 0.45s} 7.5b vertical fire pillar telegraph
 *           -> skyward breach ({@code vy = +0.85}) launching nearby foes ({@code vy = +0.95}) + 6 radiating 13-block
 *           propagating magma fissure lines on touchdown.</li>
 *       <li><b>Quất Đuôi Khoan &amp; Quá Tải Lò Cao</b> ({@code attack_foundry_meltdown_whip}, priority &lt;= 8.5b, ~14s CD):
 *           {@code 0.70s} pressure hiss -> violent 360° giant drill-tail whip ({@code 9.2b} fiery arc knockback)
 *           -> {@code 1.40s} full-body overpressure detonation + 8 arcing 3D {@link FoundrySlagMortarEntity}
 *           bombs scattered evenly 360° ({@code 7.5–15b} radius).</li>
 *     </ol>
 *   </li>
 * </ul>
 */
public class FoundryMagmaWyrmEntity extends BaseDungeonBossEntity implements GeoEntity {
	private static final EntityDataAccessor<Integer> DATA_ACTION_STATE =
		SynchedEntityData.defineId(FoundryMagmaWyrmEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_NONCE =
		SynchedEntityData.defineId(FoundryMagmaWyrmEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_MOVING_GAIT =
		SynchedEntityData.defineId(FoundryMagmaWyrmEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_SPRINTING_GAIT =
		SynchedEntityData.defineId(FoundryMagmaWyrmEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_SUBMERGED =
		SynchedEntityData.defineId(FoundryMagmaWyrmEntity.class, EntityDataSerializers.BOOLEAN);

	public static final int ACTION_NONE                  = 0;
	public static final int ACTION_HELICAL_DRILL_CHARGE  = 1;
	public static final int ACTION_MOLTEN_SLAG_BEAM      = 2;
	public static final int ACTION_SEISMIC_WORM_BREACH   = 3;
	public static final int ACTION_FOUNDRY_MELTDOWN_WHIP = 4;

	// Skill timelines (1:1 synced with foundry_magma_wyrm.animation.json)
	// Skill 1: 2.00s (40t) = 0.65s (13t) charge + 0.85s (17t) drill dash + finale/recovery
	private static final int HELICAL_DASH_START_TICK     = 14; // 0.65s telegraph done -> launch
	private static final int HELICAL_DASH_END_TICK       = 30; // 0.85s dash (17 ticks * ~0.90 b/t = ~15.3 blocks)
	private static final int HELICAL_FINALE_TICK         = 31; // 1.55s explosive finale
	private static final int HELICAL_TOTAL_TICKS         = 40; // 2.00s

	// Skill 2: 2.80s (56t) = 0.80s (16t) charge + 1.80s (36t) -55 deg -> +55 deg beam sweep + 0.20s recovery
	private static final int BEAM_FIRE_START_TICK        = 17; // 0.80s charge complete
	private static final int BEAM_FIRE_END_TICK          = 52; // 2.60s (1.80s continuous sweep)
	private static final int BEAM_TOTAL_TICKS            = 56; // 2.80s
	private static final double BEAM_MAX_LENGTH          = 18.0; // Extended for 2x colossal scale

	// Skill 3: 3.40s (68t) = 0.60s (12t) dive + 1.50s (30t) chase + 0.45s (9t) fire pillar + breach + fissures
	private static final int BREACH_SUBMERGE_TICK        = 12; // 0.60s dive complete
	private static final int BREACH_LOCK_TICK            = 43; // 1.50s underground chase complete -> lock spot
	private static final int BREACH_ERUPT_TICK           = 52; // +0.45s (9t) fire pillar -> leap skyward!
	private static final int BREACH_FISSURE_FALLBACK     = 63; // guaranteed touchdown fissure launch
	private static final int BREACH_TOTAL_TICKS          = 68; // 3.40s

	// Skill 4: 2.60s (52t) = 0.70s (14t) 360 whip + 1.40s (28t) 10-segment meltdown & 8 slag bombs
	private static final int MELTDOWN_WHIP_TICK          = 14; // 0.70s 360 deg drill-tail sweep
	private static final int MELTDOWN_BLAST_TICK         = 28; // 1.40s overpressure blast + 8 bombs
	private static final int MELTDOWN_TOTAL_TICKS        = 52; // 2.60s

	// Cooldowns (ticks)
	private static final int CD_HELICAL_DRILL_CHARGE     = 110; // 5.5s
	private static final int CD_MOLTEN_SLAG_BEAM         = 260; // 13.0s
	private static final int CD_SEISMIC_WORM_BREACH      = 320; // 16.0s
	private static final int CD_FOUNDRY_MELTDOWN_WHIP    = 280; // 14.0s

	private static final BlockParticleOption BASALT_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BASALT.defaultBlockState());
	private static final BlockParticleOption MAGMA_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MAGMA_BLOCK.defaultBlockState());

	// GeckoLib 4 Animations (STRICTLY ZERO KEYFRAMES ON `head`)
	private static final RawAnimation ANIM_IDLE           = RawAnimation.begin().thenLoop("animation.foundry_magma_wyrm.idle");
	private static final RawAnimation ANIM_WALK           = RawAnimation.begin().thenLoop("animation.foundry_magma_wyrm.walk");
	private static final RawAnimation ANIM_RUN            = RawAnimation.begin().thenLoop("animation.foundry_magma_wyrm.run");
	private static final RawAnimation ANIM_HELICAL_CHARGE = RawAnimation.begin().thenPlayAndHold("animation.foundry_magma_wyrm.attack_helical_drill_charge");
	private static final RawAnimation ANIM_SLAG_BEAM      = RawAnimation.begin().thenPlayAndHold("animation.foundry_magma_wyrm.attack_molten_slag_beam");
	private static final RawAnimation ANIM_SEISMIC_BREACH = RawAnimation.begin().thenPlayAndHold("animation.foundry_magma_wyrm.attack_seismic_worm_breach");
	private static final RawAnimation ANIM_MELTDOWN_WHIP  = RawAnimation.begin().thenPlayAndHold("animation.foundry_magma_wyrm.attack_foundry_meltdown_whip");
	private static final RawAnimation ANIM_DEATH          = RawAnimation.begin().thenPlayAndHold("animation.foundry_magma_wyrm.death");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private int clientLastActionNonce = -1;

	// Single-phase combat state
	private int actionTimer = 0;
	private int globalSkillLock = 18;
	private int drillChargeCooldown = 20;
	private int slagBeamCooldown = 70;
	private int seismicBreachCooldown = 130;
	private int meltdownWhipCooldown = 45;

	// Skill runtime trackers
	private float lockedSkillYaw = 0.0f;
	private float lockedBeamPitch = 0.0f;
	private Vec3 lockedChargeDir = new Vec3(0.0, 0.0, 1.0);
	private final Map<UUID, Integer> drillHitCounts = new HashMap<>();
	private Vec3 lockedBreachPos = Vec3.ZERO;
	private boolean breachLandedFissures = false;
	private final List<MagmaFissureLine> activeFissures = new ArrayList<>();

	// Basalt Foundry Boss Arena Lock metadata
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

	public FoundryMagmaWyrmEntity(EntityType<? extends Monster> type, Level level) {
		super(
			type,
			level,
			Component.translatable("bossbar.chroniclekeeps.foundry_magma_wyrm"),
			BossEvent.BossBarColor.RED,
			BossEvent.BossBarOverlay.NOTCHED_10,
			false
		);
		this.xpReward = 170;
		this.noCulling = true;
	}

	@Override
	public AABB getBoundingBoxForCulling() {
		// Prevent colossal 3.6f-scale wyrm (~17-block tail, ~8.3-block tall head) from popping invisible at screen edges
		return this.getBoundingBox().inflate(20.0, 10.0, 20.0);
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distanceSq) {
		return distanceSq < 160.0 * 160.0;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 460.0)
			.add(Attributes.ATTACK_DAMAGE, 16.0)
			.add(Attributes.MOVEMENT_SPEED, 0.30)
			.add(Attributes.ARMOR, 14.0)
			.add(Attributes.ARMOR_TOUGHNESS, 8.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.94)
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
		builder.define(DATA_SUBMERGED, false);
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

	public boolean isSubmerged() {
		return this.entityData.get(DATA_SUBMERGED);
	}

	private void setSubmerged(boolean submerged) {
		this.entityData.set(DATA_SUBMERGED, submerged);
		this.setInvisible(submerged);
		this.setSilent(submerged);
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

	public void configureFoundryArena(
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
		this.goalSelector.addGoal(1, new MagmaWyrmCombatGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 32.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	public boolean isInvulnerableTo(DamageSource source) {
		if (isSubmerged()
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
		return !isSubmerged() && super.isPickable();
	}

	@Override
	public boolean isPushable() {
		return !isSubmerged() && super.isPushable();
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
		if (isSubmerged()) {
			setSubmerged(false);
		}
		this.entityData.set(DATA_ACTION_STATE, ACTION_NONE);
		this.actionTimer = 0;
		this.globalSkillLock = Math.max(this.globalSkillLock, lockTicks);
	}

	private Vec3 getForwardVec(float yawDeg) {
		float rad = yawDeg * Mth.DEG_TO_RAD;
		return new Vec3(-Mth.sin(rad), 0.0, Mth.cos(rad));
	}

	private Vec3 getMawWorldPos() {
		// Synced to 3.6f colossal scale: model maw sits at Y=29.8u (~6.70b) and Z=-10.9u (~2.45b ahead)
		return this.position().add(getForwardVec(this.getYRot()).scale(2.80)).add(0.0, 6.45, 0.0);
	}

	private void lockFacingYaw(float yawDeg) {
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
		lockFacingYaw(newYaw);
	}

	private double clampArenaX(double x) {
		if (this.arenaConfigured && this.arenaMin != null && this.arenaMax != null) {
			return Mth.clamp(x, this.arenaMin.getX() + 3.5, this.arenaMax.getX() - 2.5);
		}
		return x;
	}

	private double clampArenaZ(double z) {
		if (this.arenaConfigured && this.arenaMin != null && this.arenaMax != null) {
			return Mth.clamp(z, this.arenaMin.getZ() + 3.5, this.arenaMax.getZ() - 2.5);
		}
		return z;
	}

	private double resolveGroundY(ServerLevel sl, double x, double refY, double z) {
		int bx = Mth.floor(x);
		int bz = Mth.floor(z);
		int baseY = Mth.floor(refY);
		for (int dy = 2; dy >= -3; dy--) {
			BlockPos check = new BlockPos(bx, baseY + dy, bz);
			if (!sl.getBlockState(check).getCollisionShape(sl, check).isEmpty()
				&& sl.getBlockState(check.above()).getCollisionShape(sl, check.above()).isEmpty()) {
				return check.getY() + 1.0;
			}
		}
		return refY;
	}

	private boolean isValidVictim(LivingEntity entity) {
		return entity.isAlive()
			&& !entity.isSpectator()
			&& entity != this
			&& !(entity instanceof FoundryMagmaWyrmEntity);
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
		if (this.level() instanceof ServerLevel sl && this.deathTime <= 26 && this.deathTime % 2 == 0) {
			Vec3 bodyMid = this.position().add(0.0, 1.5, 0.0);
			sl.sendParticles(ParticleTypes.LARGE_SMOKE, bodyMid.x, bodyMid.y, bodyMid.z, 5, 1.3, 0.9, 1.3, 0.04);
			sl.sendParticles(ParticleTypes.ASH, bodyMid.x, bodyMid.y + 0.5, bodyMid.z, 8, 1.4, 1.0, 1.4, 0.02);
		}
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}

		if (this.globalSkillLock > 0) this.globalSkillLock--;
		if (this.drillChargeCooldown > 0) this.drillChargeCooldown--;
		if (this.slagBeamCooldown > 0) this.slagBeamCooldown--;
		if (this.seismicBreachCooldown > 0) this.seismicBreachCooldown--;
		if (this.meltdownWhipCooldown > 0) this.meltdownWhipCooldown--;

		// Ambient furnace ash & small flame sparks drifting off the colossal x2 body when above ground
		if (this.isAlive() && !isSubmerged() && this.tickCount % 5 == 0) {
			Vec3 maw = getMawWorldPos();
			sl.sendParticles(ParticleTypes.ASH, this.getX(), this.getY() + 4.4, this.getZ(), 5, 2.2, 2.2, 2.2, 0.01);
			sl.sendParticles(ParticleTypes.SMALL_FLAME, maw.x, maw.y, maw.z, 4, 0.80, 0.80, 0.80, 0.03);
		}

		// Grounded slither trail & sensitive locomotion sync so Boss immediately uncoils into walk/run
		double horizSpeedSq = this.getDeltaMovement().horizontalDistanceSqr();
		double stepDeltaSq = (this.getX() - this.xo) * (this.getX() - this.xo) + (this.getZ() - this.zo) * (this.getZ() - this.zo);
		boolean navActive = !this.getNavigation().isDone() && this.getNavigation().isInProgress();
		boolean moving = getActionState() == ACTION_NONE && !isSubmerged()
			&& (horizSpeedSq > 1.0E-4 || stepDeltaSq > 1.0E-4 || navActive);
		boolean sprinting = moving && (horizSpeedSq > 0.025 || stepDeltaSq > 0.032);
		this.entityData.set(DATA_MOVING_GAIT, moving);
		this.entityData.set(DATA_SPRINTING_GAIT, sprinting);
		if (!isSubmerged() && this.onGround() && moving) {
			if (this.tickCount % 5 == 0) {
				sl.sendParticles(ParticleTypes.WHITE_ASH, this.getX(), this.getY() + 0.35, this.getZ(), 8, 2.35, 0.25, 2.35, 0.02);
				sl.sendParticles(BASALT_DEBRIS, this.getX(), this.getY() + 0.25, this.getZ(), 8, 2.20, 0.20, 2.20, 0.12);
				if (this.tickCount % 10 == 0) {
					sl.playSound(null, this.blockPosition(), SoundEvents.BASALT_STEP, this.getSoundSource(), 1.45f, 0.56f);
				}
			}
		}

		// Always tick radiating magma fissure lines from Skill 3 touchdown
		tickMagmaFissures(sl);

		// Tick active single-phase combat skill state machine
		int act = getActionState();
		if (act != ACTION_NONE) {
			this.actionTimer++;
			switch (act) {
				case ACTION_HELICAL_DRILL_CHARGE  -> tickHelicalDrillCharge(sl);
				case ACTION_MOLTEN_SLAG_BEAM      -> tickMoltenSlagBeam(sl);
				case ACTION_SEISMIC_WORM_BREACH   -> tickSeismicWormBreach(sl);
				case ACTION_FOUNDRY_MELTDOWN_WHIP -> tickFoundryMeltdownWhip(sl);
				default -> finishAction(14);
			}
		}

		tickFoundryArena(sl);
	}

	// =========================================================================
	// SKILL 1: MŨI KHOAN XOÁY ĐỊA NGỤC (`attack_helical_drill_charge`, 4–14b)
	// 0.65s inward LAVA/FLAME/SMOKE vortex + GRINDSTONE_USE(0.6f) + BLAZE_SHOOT
	// -> 0.85s high-speed 14–16b drill charge wrapped in 3D FLAME/LAVA/CRIT double helix (r=1.8b)
	// + GUST + BASALT debris spray, up to 4 multi-hits (every 4t) dragging victims
	// -> explosive EXPLOSION + LAVA + strong knockback + camera shake + GENERIC_EXPLODE(0.85f).
	// =========================================================================
	private void triggerHelicalDrillCharge() {
		startAction(ACTION_HELICAL_DRILL_CHARGE);
		this.drillChargeCooldown = CD_HELICAL_DRILL_CHARGE;
		this.drillHitCounts.clear();
		this.getNavigation().stop();
		LivingEntity target = this.getTarget();
		if (target != null && target.isAlive()) {
			faceTargetSmoothly(target, 180.0f);
		}
		this.lockedSkillYaw = this.getYRot();
		this.lockedChargeDir = getForwardVec(this.lockedSkillYaw);
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.GRINDSTONE_USE, this.getSoundSource(), 2.00f, 0.60f);
			sl.playSound(null, this.blockPosition(), SoundEvents.BLAZE_SHOOT, this.getSoundSource(), 1.85f, 0.72f);
		}
	}

	private void tickHelicalDrillCharge(ServerLevel sl) {
		this.getNavigation().stop();
		LivingEntity target = this.getTarget();

		// Ticks 1..13 (0.65s): Telegraph — lock direction, spiral LAVA/FLAME/SMOKE inward into x2 drill jaws!
		if (this.actionTimer < HELICAL_DASH_START_TICK) {
			if (this.actionTimer <= 9 && target != null && target.isAlive()) {
				faceTargetSmoothly(target, 28.0f);
				this.lockedSkillYaw = this.getYRot();
				this.lockedChargeDir = getForwardVec(this.lockedSkillYaw);
			} else {
				lockFacingYaw(this.lockedSkillYaw);
			}
			this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);

			Vec3 maw = getMawWorldPos();
			Vec3 fwd = this.lockedChargeDir;
			Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
			for (int i = 0; i < 10; i++) {
				double ang = (this.actionTimer * 0.72) + (Math.PI * 2.0 * i / 10.0);
				double r = 3.85 - (this.actionTimer * 0.09);
				Vec3 offset = right.scale(Math.cos(ang) * r).add(0.0, Math.sin(ang) * r, 0.0).add(fwd.scale(1.85));
				Vec3 spawn = maw.add(offset);
				Vec3 pullVel = maw.subtract(spawn).scale(0.20);
				sl.sendParticles(ParticleTypes.FLAME, spawn.x, spawn.y, spawn.z, 0, pullVel.x, pullVel.y, pullVel.z, 1.0);
				if (i % 2 == 0) {
					sl.sendParticles(ParticleTypes.LAVA, spawn.x, spawn.y, spawn.z, 1, 0.18, 0.18, 0.18, 0.05);
					sl.sendParticles(ParticleTypes.SMOKE, spawn.x, spawn.y, spawn.z, 0, pullVel.x * 0.85, pullVel.y * 0.85, pullVel.z * 0.85, 1.0);
				}
			}
			if (this.actionTimer == 7) {
				sl.playSound(null, BlockPos.containing(maw), SoundEvents.GRINDSTONE_USE, this.getSoundSource(), 2.00f, 0.76f);
			}
			return;
		}

		// Ticks 14..30 (0.85s): High-speed 16–18 block grounded helical drill charge (2x colossal radius = 3.2b)!
		if (this.actionTimer <= HELICAL_DASH_END_TICK) {
			lockFacingYaw(this.lockedSkillYaw);
			Vec3 fwd = this.lockedChargeDir;
			Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);

			// Smooth high-speed ground velocity (~1.02 b/t * 17t ≈ 17.3 blocks; clamp inside arena interior)
			double dashSpeed = 1.02;
			double nextX = this.getX() + fwd.x * dashSpeed;
			double nextZ = this.getZ() + fwd.z * dashSpeed;
			boolean insideArena = Math.abs(nextX - clampArenaX(nextX)) < 0.05 && Math.abs(nextZ - clampArenaZ(nextZ)) < 0.05;
			if (insideArena) {
				this.setDeltaMovement(fwd.x * dashSpeed, Math.min(this.getDeltaMovement().y, 0.0), fwd.z * dashSpeed);
				this.hasImpulse = true;
			} else {
				this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
			}

			// 3D DOUBLE HELIX (2 opposite strands, r = 3.2b) spinning around colossal front drill body every tick!
			Vec3 drillBase = this.position().add(0.0, 3.20, 0.0);
			double helixRadius = 3.2;
			for (int station = 0; station < 4; station++) {
				double along = 0.8 + station * 1.55;
				Vec3 axisPt = drillBase.add(fwd.scale(along));
				for (int strand = 0; strand < 2; strand++) {
					double ang = (this.actionTimer * 0.90) + (station * 0.75) + (strand * Math.PI);
					double c = Math.cos(ang);
					double s = Math.sin(ang);
					Vec3 hPos = axisPt.add(right.scale(c * helixRadius)).add(0.0, s * helixRadius, 0.0);
					sl.sendParticles(ParticleTypes.FLAME, hPos.x, hPos.y, hPos.z, 3, 0.14, 0.14, 0.14, 0.03);
					sl.sendParticles(ParticleTypes.CRIT, hPos.x, hPos.y, hPos.z, 3, 0.16, 0.16, 0.16, 0.06);
					if (station % 2 == 0 || strand == 0) {
						sl.sendParticles(ParticleTypes.LAVA, hPos.x, hPos.y, hPos.z, 2, 0.12, 0.12, 0.12, 0.05);
					}
				}
			}

			// GUST jet at nose + wide BASALT debris spraying outward to both sides of the drill track!
			Vec3 nose = drillBase.add(fwd.scale(5.20));
			sl.sendParticles(ParticleTypes.GUST, nose.x, nose.y, nose.z, 2, 0.70, 0.70, 0.70, 0.0);
			Vec3 leftSpray = this.position().add(fwd.scale(2.4)).add(right.scale(-3.00)).add(0.0, 0.55, 0.0);
			Vec3 rightSpray = this.position().add(fwd.scale(2.4)).add(right.scale(3.00)).add(0.0, 0.55, 0.0);
			sl.sendParticles(BASALT_DEBRIS, leftSpray.x, leftSpray.y, leftSpray.z, 10, 0.55, 0.40, 0.55, 0.28);
			sl.sendParticles(BASALT_DEBRIS, rightSpray.x, rightSpray.y, rightSpray.z, 10, 0.55, 0.40, 0.55, 0.28);

			if ((this.actionTimer - HELICAL_DASH_START_TICK) % 4 == 0) {
				sl.playSound(null, BlockPos.containing(nose), SoundEvents.GRINDSTONE_USE, this.getSoundSource(), 1.95f, 1.02f);
				sl.playSound(null, this.blockPosition(), SoundEvents.BASALT_BREAK, this.getSoundSource(), 1.75f, 0.68f);
			}

			// Multi-hit drill grind every 4 ticks (ticks 15, 19, 23, 27 -> max 4 hits per target, gentle pull-along)
			if (this.actionTimer == 15 || this.actionTimer == 19 || this.actionTimer == 23 || this.actionTimer == 27) {
				AABB drillBox = new AABB(nose, this.position().add(0.0, 3.4, 0.0)).inflate(3.80, 3.60, 3.80);
				for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, drillBox)) {
					if (!isValidVictim(victim)) {
						continue;
					}
					int hits = this.drillHitCounts.getOrDefault(victim.getUUID(), 0);
					if (hits >= 4) {
						continue;
					}
					victim.invulnerableTime = 0;
					if (victim.hurt(this.damageSources().mobAttack(this), 5.5f)) {
						this.drillHitCounts.put(victim.getUUID(), hits + 1);
						victim.igniteForSeconds(2.5f);
						victim.setDeltaMovement(fwd.x * 0.65, 0.14, fwd.z * 0.65);
						victim.hurtMarked = true;
					}
				}
			}
			return;
		}

		// Tick 31 (1.55s): Explosive Charge Finale — EXPLOSION + LAVA + strong knockback + Camera Shake + GENERIC_EXPLODE(0.85f)
		if (this.actionTimer == HELICAL_FINALE_TICK) {
			lockFacingYaw(this.lockedSkillYaw);
			this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
			Vec3 fwd = this.lockedChargeDir;
			Vec3 blastPos = this.position().add(fwd.scale(4.80)).add(0.0, 2.60, 0.0);

			sl.sendParticles(ParticleTypes.EXPLOSION, blastPos.x, blastPos.y, blastPos.z, 8, 1.65, 1.25, 1.65, 0.0);
			sl.sendParticles(ParticleTypes.LAVA, blastPos.x, blastPos.y, blastPos.z, 42, 2.00, 1.45, 2.00, 0.26);
			sl.sendParticles(ParticleTypes.FLAME, blastPos.x, blastPos.y, blastPos.z, 44, 2.10, 1.55, 2.10, 0.22);
			sl.sendParticles(BASALT_DEBRIS, blastPos.x, blastPos.y - 1.2, blastPos.z, 36, 2.00, 0.85, 2.00, 0.30);

			sl.playSound(null, BlockPos.containing(blastPos), SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 2.00f, 0.85f);
			sendCameraShake(sl, blastPos, 1.10f, 14, 52.0f);

			double finaleR = 6.5;
			AABB finaleBox = new AABB(blastPos, blastPos).inflate(finaleR, 4.8, finaleR);
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, finaleBox)) {
				if (!isValidVictim(victim) || victim.position().distanceToSqr(blastPos) > finaleR * finaleR) {
					continue;
				}
				victim.invulnerableTime = 0;
				if (victim.hurt(this.damageSources().mobAttack(this), 8.5f)) {
					victim.igniteForSeconds(3.5f);
					Vec3 away = victim.position().subtract(this.position());
					Vec3 flat = new Vec3(away.x, 0.0, away.z);
					Vec3 push = flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(1.45) : fwd.scale(1.45);
					victim.setDeltaMovement(push.x, 0.62, push.z);
					victim.hurtMarked = true;
				}
			}
			return;
		}

		this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
		if (this.actionTimer >= HELICAL_TOTAL_TICKS) {
			finishAction(16);
		}
	}

	// =========================================================================
	// SKILL 2: ĐẠI PHÁO DUNG NHAM QUÉT NGANG (`attack_molten_slag_beam`, 5–15b, ~13s CD)
	// 0.80s standing maw convergence (FLAME + LAVA + WARDEN_SONIC_CHARGE 1.2f + BLASTFURNACE_FIRE_CRACKLE)
	// -> 1.80s continuous 14b molten beam sweeping -55 deg -> +55 deg (110 deg) synced with body_3..body_1:
	// 3 dense layers every 0.6b (END_ROD/SMALL_FLAME core + spiraling FLAME/LAVA jacket + EXPLOSION/
	// CAMPFIRE_COSY_SMOKE/high LAVA impact scour, ZERO fire blocks), 5t BLAZE_SHOOT + LAVA_EXTINGUISH
	// + light camera shake + 5t multi-hit + 4s fire + light knockback!
	// =========================================================================
	private void triggerMoltenSlagBeam() {
		startAction(ACTION_MOLTEN_SLAG_BEAM);
		this.slagBeamCooldown = CD_MOLTEN_SLAG_BEAM;
		this.getNavigation().stop();
		LivingEntity target = this.getTarget();
		if (target != null && target.isAlive()) {
			faceTargetSmoothly(target, 180.0f);
		}
		this.lockedSkillYaw = this.getYRot();
		this.lockedBeamPitch = computeBeamPitch(target);
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, this.getSoundSource(), 2.00f, 1.20f);
			sl.playSound(null, this.blockPosition(), SoundEvents.BLASTFURNACE_FIRE_CRACKLE, this.getSoundSource(), 2.00f, 0.85f);
		}
	}

	private float computeBeamPitch(@Nullable LivingEntity target) {
		if (target == null || !target.isAlive()) {
			return 14.0f;
		}
		// Compute downward aim cleanly from x2 colossal maw height (Y + 6.35)
		Vec3 origin = this.position().add(0.0, 6.35, 0.0);
		Vec3 aim = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
		double dy = aim.y - origin.y;
		double horiz = Math.max(3.5, Math.hypot(aim.x - origin.x, aim.z - origin.z));
		float pitchDeg = (float) (-Math.toDegrees(Math.atan2(dy, horiz)));
		return Mth.clamp(pitchDeg, -12.0f, 36.0f);
	}

	private Vec3 getBeamDirection(float yawDeg, float pitchDeg) {
		float yawRad = yawDeg * Mth.DEG_TO_RAD;
		float pitchRad = pitchDeg * Mth.DEG_TO_RAD;
		float cosP = Mth.cos(pitchRad);
		return new Vec3(-Mth.sin(yawRad) * cosP, -Mth.sin(pitchRad), Mth.cos(yawRad) * cosP).normalize();
	}

	private void tickMoltenSlagBeam(ServerLevel sl) {
		this.getNavigation().stop();
		this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
		LivingEntity target = this.getTarget();

		// Ticks 1..16 (0.80s): Charge phase — pull dense FLAME + LAVA streams from outside straight into x2 maw_core
		if (this.actionTimer < BEAM_FIRE_START_TICK) {
			if (this.actionTimer <= 11 && target != null && target.isAlive()) {
				faceTargetSmoothly(target, 22.0f);
				this.lockedSkillYaw = this.getYRot();
				this.lockedBeamPitch = computeBeamPitch(target);
			} else {
				lockFacingYaw(this.lockedSkillYaw);
			}
			float windFrac = Math.min(1.0f, this.actionTimer / 16.0f);
			Vec3 maw = this.position().add(getForwardVec(this.lockedSkillYaw - 55.0f * windFrac).scale(3.10)).add(0.0, 6.45, 0.0);

			for (int i = 0; i < 12; i++) {
				double theta = (this.actionTimer * 0.55) + (Math.PI * 2.0 * i / 12.0);
				double phi = ((i % 3) - 1) * 0.55;
				double r = 5.2 - windFrac * 1.4;
				Vec3 outer = maw.add(
					Math.cos(theta) * Math.cos(phi) * r,
					Math.sin(phi) * r,
					Math.sin(theta) * Math.cos(phi) * r
				);
				Vec3 inward = maw.subtract(outer).scale(0.22);
				sl.sendParticles(ParticleTypes.FLAME, outer.x, outer.y, outer.z, 0, inward.x, inward.y, inward.z, 1.0);
				if (i % 2 == 0) {
					sl.sendParticles(ParticleTypes.LAVA, outer.x, outer.y, outer.z, 1, 0.16, 0.16, 0.16, 0.06);
				}
			}
			sl.sendParticles(ParticleTypes.END_ROD, maw.x, maw.y, maw.z, 4, 0.45, 0.45, 0.45, 0.03);
			return;
		}

		// Ticks 17..52 (1.80s): Continuous 18-block 3-layer colossal molten beam sweeping -55 deg -> +55 deg!
		if (this.actionTimer <= BEAM_FIRE_END_TICK) {
			lockFacingYaw(this.lockedSkillYaw);
			float progress = (this.actionTimer - BEAM_FIRE_START_TICK) / (float) (BEAM_FIRE_END_TICK - BEAM_FIRE_START_TICK);
			float sweepDeg = Mth.lerp(progress, -55.0f, 55.0f);
			float beamYaw = this.lockedSkillYaw + sweepDeg;

			Vec3 beamDir = getBeamDirection(beamYaw, this.lockedBeamPitch);
			Vec3 beamOrigin = this.position().add(getForwardVec(beamYaw).scale(3.15)).add(0.0, 6.35, 0.0);
			Vec3 maxEnd = beamOrigin.add(beamDir.scale(BEAM_MAX_LENGTH));

			BlockHitResult hit = sl.clip(new ClipContext(
				beamOrigin, maxEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
			));
			Vec3 beamEnd = hit.getType() != HitResult.Type.MISS ? hit.getLocation() : maxEnd;
			double actualLen = beamOrigin.distanceTo(beamEnd);

			// Construct perpendicular basis around beamDir for thick spiraling fire/lava jacket
			Vec3 upRef = Math.abs(beamDir.y) > 0.95 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
			Vec3 perpA = beamDir.cross(upRef).normalize();
			Vec3 perpB = beamDir.cross(perpA).normalize();

			// 3 dense colossal layers sampled every 0.6 blocks along the 18-block beam
			int stepIdx = 0;
			for (double d = 0.6; d <= actualLen; d += 0.6) {
				Vec3 p = beamOrigin.add(beamDir.scale(d));
				// Layer 1: White-hot core (END_ROD + SMALL_FLAME)
				sl.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 2, 0.14, 0.14, 0.14, 0.0);
				sl.sendParticles(ParticleTypes.SMALL_FLAME, p.x, p.y, p.z, 3, 0.24, 0.24, 0.24, 0.02);

				// Layer 2: Thick spiraling FLAME + LAVA jacket wrapping the x2 cannon beam
				double ang = (this.actionTimer * 0.85) + (d * 1.10);
				double jRadius = 0.72;
				Vec3 spiralOff = perpA.scale(Math.cos(ang) * jRadius).add(perpB.scale(Math.sin(ang) * jRadius));
				Vec3 jPos1 = p.add(spiralOff);
				Vec3 jPos2 = p.subtract(spiralOff);
				sl.sendParticles(ParticleTypes.FLAME, jPos1.x, jPos1.y, jPos1.z, 3, 0.16, 0.16, 0.16, 0.03);
				sl.sendParticles(ParticleTypes.FLAME, jPos2.x, jPos2.y, jPos2.z, 2, 0.16, 0.16, 0.16, 0.03);
				if (stepIdx % 2 == 0) {
					sl.sendParticles(ParticleTypes.LAVA, jPos1.x, jPos1.y, jPos1.z, 2, 0.14, 0.14, 0.14, 0.05);
				}

				// Layer 3 (ground grazing scour): kick up smoke & lava sparks whenever beam skims near floor
				if (stepIdx % 4 == 0) {
					double floorY = resolveGroundY(sl, p.x, p.y, p.z);
					if (p.y - floorY <= 2.10 && p.y >= floorY - 0.6) {
						sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, p.x, floorY + 0.20, p.z, 2, 0.25, 0.15, 0.25, 0.05);
						sl.sendParticles(ParticleTypes.LAVA, p.x, floorY + 0.20, p.z, 2, 0.25, 0.15, 0.25, 0.30);
					}
				}
				stepIdx++;
			}

			// Layer 3: Wall / Ground Impact Scour — EXPLOSION + CAMPFIRE_COSY_SMOKE + high-flying LAVA sparks (ZERO fire blocks!)
			Vec3 scourPos = hit.getType() != HitResult.Type.MISS
				? beamEnd
				: new Vec3(beamEnd.x, resolveGroundY(sl, beamEnd.x, beamEnd.y, beamEnd.z) + 0.20, beamEnd.z);
			sl.sendParticles(ParticleTypes.EXPLOSION, scourPos.x, scourPos.y + 0.30, scourPos.z, 2, 0.45, 0.40, 0.45, 0.0);
			sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, scourPos.x, scourPos.y + 0.45, scourPos.z, 3, 0.48, 0.40, 0.48, 0.06);
			for (int k = 0; k < 5; k++) {
				double sx = (this.random.nextDouble() - 0.5) * 0.62;
				double sz = (this.random.nextDouble() - 0.5) * 0.62;
				double sy = 0.45 + this.random.nextDouble() * 0.40;
				sl.sendParticles(ParticleTypes.LAVA, scourPos.x, scourPos.y + 0.25, scourPos.z, 0, sx, sy, sz, 1.0);
			}

			// Every 5 ticks: layered sound + light continuous camera shake + wider beam hit tube (4s burn + light knockback)
			if ((this.actionTimer - BEAM_FIRE_START_TICK) % 5 == 0) {
				sl.playSound(null, BlockPos.containing(beamOrigin), SoundEvents.BLAZE_SHOOT, this.getSoundSource(), 2.00f, 0.72f);
				sl.playSound(null, BlockPos.containing(scourPos), SoundEvents.LAVA_EXTINGUISH, this.getSoundSource(), 1.85f, 0.85f);
				sendCameraShake(sl, beamOrigin, 0.42f, 6, 46.0f);

				AABB searchBox = new AABB(beamOrigin, beamEnd).inflate(3.0);
				for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, searchBox)) {
					if (!isValidVictim(victim)) {
						continue;
					}
					Vec3 vCenter = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0);
					Vec3 rel = vCenter.subtract(beamOrigin);
					double proj = Mth.clamp(rel.dot(beamDir), 0.0, actualLen);
					Vec3 closest = beamOrigin.add(beamDir.scale(proj));
					double hitR = 2.00 + victim.getBbWidth() * 0.45;
					if (vCenter.distanceToSqr(closest) <= hitR * hitR) {
						victim.invulnerableTime = 0;
						if (victim.hurt(this.damageSources().inFire(), 6.5f)) {
							victim.igniteForSeconds(4.0f);
							Vec3 push = new Vec3(beamDir.x, 0.0, beamDir.z);
							Vec3 flatPush = push.lengthSqr() > 1.0E-4 ? push.normalize().scale(0.48) : new Vec3(0.48, 0.0, 0.0);
							victim.setDeltaMovement(flatPush.x, 0.22, flatPush.z);
							victim.hurtMarked = true;
						}
					}
				}
			}
			return;
		}

		if (this.actionTimer >= BEAM_TOTAL_TICKS) {
			finishAction(18);
		}
	}

	// =========================================================================
	// SKILL 3: ĐỘN THỔ TRỒI NỔ NHAM THẠCH (`attack_seismic_worm_breach`, any range, ~16s CD)
	// Phase 1 (0.60s): Dive into floor (35 BASALT debris + GUST_EMITTER_LARGE + BASALT_BREAK + GENERIC_EXPLODE) -> submerge.
	// Phase 2 (1.50s): Fast underground pursuit; every 2t erupt dense BASALT & MAGMA_BLOCK debris + LARGE_SMOKE + LAVA
	//                  shooting 0.5-1.8b high + heavy BASALT_STEP (0.5f) + light camera shake when < 6b from player.
	// Phase 3 (0.45s): Lock breach spot, erect 4.5b vertical fire column (FLAME + LAVA + CAMPFIRE_SIGNAL_SMOKE, NO floor circles!)
	//                  + rapid LAVA_POP.
	// Phase 4: Emerge & leap skyward (vy = +0.75) amid EXPLOSION_EMITTER + GUST_EMITTER_LARGE + heavy camera shake +
	//          RAVAGER_ROAR + GENERIC_EXPLODE, launching nearby foes skyward (vy = +0.90); on landing, fire 6 radiating
	//          9-block magma fissure lines (60 deg apart, propagating over 0.60s) erupting FLAME + LAVA + BASALT debris!
	// =========================================================================
	private void triggerSeismicWormBreach() {
		startAction(ACTION_SEISMIC_WORM_BREACH);
		this.seismicBreachCooldown = CD_SEISMIC_WORM_BREACH;
		this.lockedBreachPos = this.position();
		this.breachLandedFissures = false;
		this.getNavigation().stop();
		if (this.level() instanceof ServerLevel sl) {
			sl.sendParticles(BASALT_DEBRIS, this.getX(), this.getY() + 0.65, this.getZ(), 55, 2.75, 0.85, 2.75, 0.32);
			sl.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY() + 1.00, this.getZ(), 4, 1.70, 0.60, 1.70, 0.0);
			sl.playSound(null, this.blockPosition(), SoundEvents.BASALT_BREAK, this.getSoundSource(), 2.00f, 0.48f);
			sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 2.00f, 0.68f);
		}
	}

	private void tickSeismicWormBreach(ServerLevel sl) {
		this.getNavigation().stop();
		LivingEntity target = this.getTarget();

		// Phase 1 (ticks 1..11 = 0.60s): Head dives straight down kicking up colossal basalt dust & debris
		if (this.actionTimer < BREACH_SUBMERGE_TICK) {
			this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
			if (this.actionTimer % 2 == 0) {
				sl.sendParticles(BASALT_DEBRIS, this.getX(), this.getY() + 0.55, this.getZ(), 24, 2.50, 0.55, 2.50, 0.28);
				sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 0.80, this.getZ(), 7, 1.90, 0.65, 1.90, 0.06);
				sl.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.65, this.getZ(), 6, 1.75, 0.55, 1.75, 0.12);
			}
			return;
		}

		// Tick 12: Fully submerged underground (invisible + invulnerable, ZERO block breaking!)
		if (this.actionTimer == BREACH_SUBMERGE_TICK) {
			setSubmerged(true);
			this.lockedBreachPos = this.position();
			sl.sendParticles(BASALT_DEBRIS, this.getX(), this.getY() + 0.65, this.getZ(), 55, 2.85, 0.80, 2.85, 0.34);
			sl.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY() + 0.85, this.getZ(), 4, 1.60, 0.55, 1.60, 0.0);
			sl.playSound(null, this.blockPosition(), SoundEvents.BASALT_BREAK, this.getSoundSource(), 2.00f, 0.45f);
			return;
		}

		// Phase 2 (ticks 13..42 = 1.50s): Fast boiling subterranean pursuit trail!
		if (this.actionTimer < BREACH_LOCK_TICK) {
			if (target != null && target.isAlive()) {
				Vec3 toTgt = target.position().subtract(this.position());
				double dist = Math.hypot(toTgt.x, toTgt.z);
				if (dist > 0.35) {
					double step = Math.min(0.64, dist);
					double nx = clampArenaX(this.getX() + (toTgt.x / dist) * step);
					double nz = clampArenaZ(this.getZ() + (toTgt.z / dist) * step);
					double ny = resolveGroundY(sl, nx, this.getY(), nz);
					this.setPos(nx, ny, nz);
					faceTargetSmoothly(target, 36.0f);
				}
			}
			this.setDeltaMovement(Vec3.ZERO);
			this.lockedBreachPos = this.position();

			// Every 2 ticks: colossal BASALT + MAGMA_BLOCK debris + LARGE_SMOKE + LAVA shooting 0.8–2.6 blocks high!
			if (this.actionTimer % 2 == 0) {
				double gx = this.getX();
				double gy = this.getY();
				double gz = this.getZ();
				sl.sendParticles(BASALT_DEBRIS, gx, gy + 0.60, gz, 28, 2.00, 0.75, 2.00, 0.30);
				sl.sendParticles(MAGMA_DEBRIS, gx, gy + 0.65, gz, 18, 1.80, 0.75, 1.80, 0.28);
				sl.sendParticles(ParticleTypes.LARGE_SMOKE, gx, gy + 1.00, gz, 10, 1.65, 0.75, 1.65, 0.07);
				for (int j = 0; j < 10; j++) {
					double ox = (this.random.nextDouble() - 0.5) * 3.10;
					double oz = (this.random.nextDouble() - 0.5) * 3.10;
					double oy = 0.70 + this.random.nextDouble() * 1.90;
					sl.sendParticles(ParticleTypes.LAVA, gx + ox, gy + oy, gz + oz, 1, 0.18, 0.24, 0.18, 0.16);
				}
				sl.playSound(null, this.blockPosition(), SoundEvents.BASALT_STEP, this.getSoundSource(), 2.00f, 0.48f);

				if (target != null && target.isAlive() && this.distanceToSqr(target) < 72.25 && this.actionTimer % 4 == 0) {
					sendCameraShake(sl, this.position(), 0.52f, 5, 32.0f);
				}
			}
			return;
		}

		// Phase 3 (ticks 43..51 = 0.45s): Lock breach coordinates & erect towering 7.5-block vertical fire column (NO floor circles!)
		if (this.actionTimer < BREACH_ERUPT_TICK) {
			this.setDeltaMovement(Vec3.ZERO);
			this.setPos(this.lockedBreachPos.x, this.lockedBreachPos.y, this.lockedBreachPos.z);

			double lx = this.lockedBreachPos.x;
			double ly = this.lockedBreachPos.y;
			double lz = this.lockedBreachPos.z;
			for (int h = 0; h < 10; h++) {
				double py = ly + 0.40 + h * 0.80; // 0.4 -> 7.6 blocks tall straight vertical column for x2 wyrm
				sl.sendParticles(ParticleTypes.FLAME, lx, py, lz, 6, 0.75, 0.28, 0.75, 0.08);
				sl.sendParticles(ParticleTypes.LAVA, lx, py, lz, 3, 0.65, 0.25, 0.65, 0.12);
				if (h % 2 == 0) {
					sl.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, lx, py + 0.25, lz, 2, 0.50, 0.22, 0.50, 0.09);
				}
			}
			if ((this.actionTimer - BREACH_LOCK_TICK) % 2 == 0) {
				float risePitch = 0.62f + (this.actionTimer - BREACH_LOCK_TICK) * 0.07f;
				sl.playSound(null, this.blockPosition(), SoundEvents.LAVA_POP, this.getSoundSource(), 2.00f, risePitch);
			}
			return;
		}

		// Phase 4a (tick 52 = 2.60s): UNSUBMERGE & LEAP SKYWARD (vy = +0.85) amid colossal eruption!
		if (this.actionTimer == BREACH_ERUPT_TICK) {
			setSubmerged(false);
			this.setPos(this.lockedBreachPos.x, this.lockedBreachPos.y, this.lockedBreachPos.z);
			if (target != null && target.isAlive()) {
				faceTargetSmoothly(target, 180.0f);
			}
			this.setDeltaMovement(0.0, 0.85, 0.0);
			this.hasImpulse = true;

			Vec3 impact = this.lockedBreachPos;
			sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, impact.x, impact.y + 1.8, impact.z, 4, 1.75, 1.15, 1.75, 0.0);
			sl.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, impact.x, impact.y + 1.4, impact.z, 5, 2.20, 0.85, 2.20, 0.0);
			for (int i = 0; i < 36; i++) {
				double ang = (Math.PI * 2.0 * i) / 36.0;
				double rx = Math.cos(ang);
				double rz = Math.sin(ang);
				sl.sendParticles(BASALT_DEBRIS, impact.x + rx * 3.6, impact.y + 0.65, impact.z + rz * 3.6, 6, 0.65, 0.55, 0.65, 0.34);
				sl.sendParticles(ParticleTypes.FLAME, impact.x + rx * 2.6, impact.y + 0.80, impact.z + rz * 2.6, 0, rx * 0.62, 0.68, rz * 0.62, 1.0);
				sl.sendParticles(ParticleTypes.LAVA, impact.x + rx * 2.2, impact.y + 0.90, impact.z + rz * 2.2, 3, 0.50, 0.70, 0.50, 0.26);
			}

			sl.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_ROAR, this.getSoundSource(), 2.00f, 0.56f);
			sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 2.00f, 0.62f);
			sendCameraShake(sl, impact, 1.35f, 20, 56.0f);

			double breachR = 7.8;
			AABB breachBox = new AABB(impact, impact).inflate(breachR, 6.2, breachR);
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, breachBox)) {
				if (!isValidVictim(victim) || victim.position().distanceToSqr(impact) > breachR * breachR) {
					continue;
				}
				victim.invulnerableTime = 0;
				if (victim.hurt(this.damageSources().mobAttack(this), 19.0f)) {
					victim.igniteForSeconds(4.0f);
					Vec3 away = victim.position().subtract(impact);
					Vec3 flat = new Vec3(away.x, 0.0, away.z);
					Vec3 push = flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(0.95) : new Vec3(0.95, 0.0, 0.0);
					victim.setDeltaMovement(push.x, 0.95, push.z);
					victim.hurtMarked = true;
				}
			}
			return;
		}

		// Phase 4b: On touchdown after leap -> launch 6 radiating 13-block magma fissure lines (propagating over 0.70s = 14t)!
		if (!this.breachLandedFissures
			&& this.actionTimer >= BREACH_ERUPT_TICK + 6
			&& (this.onGround() || this.actionTimer >= BREACH_FISSURE_FALLBACK)) {
			this.breachLandedFissures = true;
			launchSixMagmaFissures(sl);
		}

		if (this.actionTimer >= BREACH_TOTAL_TICKS) {
			finishAction(22);
		}
	}

	private void launchSixMagmaFissures(ServerLevel sl) {
		Vec3 center = new Vec3(this.getX(), resolveGroundY(sl, this.getX(), this.getY(), this.getZ()), this.getZ());
		double baseYawRad = this.getYRot() * Mth.DEG_TO_RAD;

		sl.sendParticles(BASALT_DEBRIS, center.x, center.y + 0.50, center.z, 42, 3.00, 0.65, 3.00, 0.30);
		sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 2.00f, 0.72f);
		sl.playSound(null, this.blockPosition(), SoundEvents.BASALT_BREAK, this.getSoundSource(), 2.00f, 0.48f);
		sendCameraShake(sl, center, 1.05f, 14, 52.0f);

		Set<UUID> sharedHitVictims = new HashSet<>();
		for (int i = 0; i < 6; i++) {
			double ang = baseYawRad + (Math.PI * 2.0 * i / 6.0);
			Vec3 dir = new Vec3(-Math.sin(ang), 0.0, Math.cos(ang));
			this.activeFissures.add(new MagmaFissureLine(center, dir, 13.0, 14, sharedHitVictims));
		}
	}

	private void tickMagmaFissures(ServerLevel sl) {
		if (this.activeFissures.isEmpty()) {
			return;
		}
		boolean playedFissureSound = false;
		Iterator<MagmaFissureLine> it = this.activeFissures.iterator();
		while (it.hasNext()) {
			MagmaFissureLine f = it.next();
			f.ageTicks++;
			double dist = (f.maxLength * f.ageTicks) / f.durationTicks;
			double fx = f.origin.x + f.dir.x * dist;
			double fz = f.origin.z + f.dir.z * dist;
			double fy = resolveGroundY(sl, fx, f.origin.y, fz);

			// Erupt towering vertical pillar of FLAME + LAVA + BASALT & MAGMA debris along fissure line (NO floor circles!)
			sl.sendParticles(ParticleTypes.FLAME, fx, fy + 0.65, fz, 12, 0.48, 0.95, 0.48, 0.11);
			sl.sendParticles(ParticleTypes.LAVA, fx, fy + 0.60, fz, 8, 0.42, 0.80, 0.42, 0.20);
			sl.sendParticles(BASALT_DEBRIS, fx, fy + 0.45, fz, 12, 0.55, 0.50, 0.55, 0.28);
			sl.sendParticles(MAGMA_DEBRIS, fx, fy + 0.45, fz, 6, 0.48, 0.50, 0.48, 0.24);

			if (!playedFissureSound && f.ageTicks % 2 == 1) {
				playedFissureSound = true;
				sl.playSound(null, BlockPos.containing(fx, fy, fz), SoundEvents.BASALT_BREAK, this.getSoundSource(), 1.50f, 0.68f);
				sl.playSound(null, BlockPos.containing(fx, fy, fz), SoundEvents.LAVA_POP, this.getSoundSource(), 1.60f, 0.82f);
			}

			AABB fissureBox = new AABB(fx - 1.85, fy - 0.5, fz - 1.85, fx + 1.85, fy + 3.4, fz + 1.85);
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, fissureBox)) {
				if (!isValidVictim(victim) || f.sharedHitVictims.contains(victim.getUUID())) {
					continue;
				}
				victim.invulnerableTime = 0;
				if (victim.hurt(this.damageSources().mobAttack(this), 13.0f)) {
					f.sharedHitVictims.add(victim.getUUID());
					victim.igniteForSeconds(3.5f);
					victim.setDeltaMovement(f.dir.x * 0.85, 0.62, f.dir.z * 0.85);
					victim.hurtMarked = true;
				}
			}

			if (f.ageTicks >= f.durationTicks) {
				it.remove();
			}
		}
	}

	// =========================================================================
	// SKILL 4: QUẤT ĐUÔI KHOAN & QUÁ TẢI LÒ CAO (`attack_foundry_meltdown_whip`, priority <= 6b, ~14s CD)
	// Phase 1 (0.70s): Pressure hiss (LAVA_EXTINGUISH + BLAZE_AMBIENT) -> violent 360 deg drill-tail whip
	//                  (5.8b radius fiery arc of SWEEP_ATTACK + FLAME + LAVA + PLAYER_ATTACK_SWEEP 0.55f)
	//                  blasting close targets far away.
	// Phase 2 (1.40s): All 10 segments erupt with boiler overpressure (CAMPFIRE_SIGNAL_SMOKE + FLAME +
	//                  GUST_EMITTER_LARGE + heavy camera shake + GENERIC_EXPLODE + ANVIL_LAND 0.5f)
	//                  + launch 8 arcing 3D Molten Slag Bombs evenly 360 deg (5–11b random landing distance)!
	// =========================================================================
	private void triggerFoundryMeltdownWhip() {
		startAction(ACTION_FOUNDRY_MELTDOWN_WHIP);
		this.meltdownWhipCooldown = CD_FOUNDRY_MELTDOWN_WHIP;
		this.getNavigation().stop();
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.LAVA_EXTINGUISH, this.getSoundSource(), 2.00f, 0.65f);
			sl.playSound(null, this.blockPosition(), SoundEvents.BLAZE_AMBIENT, this.getSoundSource(), 1.95f, 0.56f);
		}
	}

	private void tickFoundryMeltdownWhip(ServerLevel sl) {
		this.getNavigation().stop();
		this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);

		// Phase 1 windup (ticks 1..13): pressurized steam & embers hissing off the colossal x2 body before 360 whip
		if (this.actionTimer < MELTDOWN_WHIP_TICK) {
			if (this.actionTimer % 2 == 0) {
				for (int i = 0; i < 10; i++) {
					double ang = this.random.nextDouble() * Math.PI * 2.0;
					double r = 3.20;
					double py = this.getY() + 0.9 + this.random.nextDouble() * 5.2;
					sl.sendParticles(ParticleTypes.FLAME, this.getX() + Math.cos(ang) * r, py, this.getZ() + Math.sin(ang) * r, 3, 0.28, 0.28, 0.28, 0.05);
					sl.sendParticles(ParticleTypes.SMOKE, this.getX() + Math.cos(ang) * r, py, this.getZ() + Math.sin(ang) * r, 2, 0.24, 0.24, 0.24, 0.04);
				}
			}
			return;
		}

		// Tick 14 (0.70s): VIOLENT 360° GIANT DRILL-TAIL WHIP (radius 9.2 blocks matching x2 + elongated tail)!
		if (this.actionTimer == MELTDOWN_WHIP_TICK) {
			executeDrillTailWhip360(sl);
			return;
		}

		// Ticks 15..27: Boiler core builds up critical overpressure across full x2 body before 1.40s detonation
		if (this.actionTimer < MELTDOWN_BLAST_TICK) {
			if (this.actionTimer % 2 == 0) {
				for (int seg = 0; seg < 8; seg++) {
					double ang = (this.actionTimer * 0.50) + (Math.PI * 2.0 * seg / 8.0);
					double py = this.getY() + 0.80 + seg * 0.78;
					sl.sendParticles(ParticleTypes.LAVA, this.getX() + Math.cos(ang) * 2.8, py, this.getZ() + Math.sin(ang) * 2.8, 3, 0.25, 0.25, 0.25, 0.10);
					sl.sendParticles(ParticleTypes.FLAME, this.getX() + Math.cos(ang) * 2.8, py, this.getZ() + Math.sin(ang) * 2.8, 4, 0.35, 0.30, 0.35, 0.08);
				}
			}
			if (this.actionTimer == 20) {
				sl.playSound(null, this.blockPosition(), SoundEvents.BLASTFURNACE_FIRE_CRACKLE, this.getSoundSource(), 2.00f, 1.00f);
				sl.playSound(null, this.blockPosition(), SoundEvents.LAVA_EXTINGUISH, this.getSoundSource(), 1.95f, 0.76f);
			}
			return;
		}

		// Tick 28 (1.40s): COLOSSAL FULL-BODY BOILER OVERPRESSURE EXPLOSION + 8 ARCING MOLTEN SLAG BOMBS 360°!
		if (this.actionTimer == MELTDOWN_BLAST_TICK) {
			executeBoilerMeltdownAndSlagBarrage(sl);
			return;
		}

		if (this.actionTimer >= MELTDOWN_TOTAL_TICKS) {
			finishAction(20);
		}
	}

	private void executeDrillTailWhip360(ServerLevel sl) {
		Vec3 center = this.position();
		double whipRadius = 9.2; // Synced with 3.6f colossal scale & 1.85x extended tail!

		// Multi-band 360° fiery giant whip slash arc (r = 4.6, 6.9, 9.0b): SWEEP_ATTACK + FLAME + LAVA
		int ringPoints = 40;
		for (int i = 0; i < ringPoints; i++) {
			double ang = (Math.PI * 2.0 * i) / ringPoints;
			double rx = Math.cos(ang);
			double rz = Math.sin(ang);
			double tx = -rz;
			double tz = rx;
			double py = center.y + 1.85;
			if (i % 2 == 0) {
				sl.sendParticles(ParticleTypes.SWEEP_ATTACK, center.x + rx * 6.8, py, center.z + rz * 6.8, 1, 0.35, 0.25, 0.35, 0.0);
				sl.sendParticles(ParticleTypes.SWEEP_ATTACK, center.x + rx * 9.0, py, center.z + rz * 9.0, 1, 0.35, 0.25, 0.35, 0.0);
			}
			sl.sendParticles(ParticleTypes.FLAME, center.x + rx * 8.8, py, center.z + rz * 8.8, 0, tx * 0.58 + rx * 0.22, 0.08, tz * 0.58 + rz * 0.22, 1.0);
			sl.sendParticles(ParticleTypes.FLAME, center.x + rx * 5.6, py + 0.20, center.z + rz * 5.6, 3, 0.35, 0.25, 0.35, 0.10);
			sl.sendParticles(ParticleTypes.LAVA, center.x + rx * 7.8, py + 0.15, center.z + rz * 7.8, 3, 0.35, 0.28, 0.35, 0.16);
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 2.00f, 0.52f);
		sl.playSound(null, this.blockPosition(), SoundEvents.GRINDSTONE_USE, this.getSoundSource(), 2.00f, 0.68f);
		sendCameraShake(sl, center, 0.88f, 11, 48.0f);

		AABB whipBox = new AABB(center, center).inflate(whipRadius, 5.2, whipRadius);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, whipBox)) {
			if (!isValidVictim(victim)) {
				continue;
			}
			double dx = victim.getX() - center.x;
			double dz = victim.getZ() - center.z;
			if (dx * dx + dz * dz > whipRadius * whipRadius) {
				continue;
			}
			victim.invulnerableTime = 0;
			if (victim.hurt(this.damageSources().mobAttack(this), 15.0f)) {
				victim.igniteForSeconds(3.0f);
				Vec3 flat = new Vec3(dx, 0.0, dz);
				Vec3 push = flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(1.72) : new Vec3(1.72, 0.0, 0.0);
				victim.setDeltaMovement(push.x, 0.56, push.z);
				victim.hurtMarked = true;
			}
		}
	}

	private void executeBoilerMeltdownAndSlagBarrage(ServerLevel sl) {
		Vec3 center = this.position();

		// 13-segment colossal overpressure eruption spanning full x2 height (Y+0.8 -> Y+6.8): CAMPFIRE_SIGNAL_SMOKE + FLAME + GUST_EMITTER_LARGE
		sl.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, center.x, center.y + 3.0, center.z, 5, 2.40, 1.50, 2.40, 0.0);
		for (int seg = 0; seg < 13; seg++) {
			double py = center.y + 0.80 + (seg * 0.50);
			for (int k = 0; k < 4; k++) {
				double ang = (Math.PI * 2.0 * (seg * 4 + k)) / 52.0;
				double rx = Math.cos(ang);
				double rz = Math.sin(ang);
				double vx = rx * (0.68 + (seg % 3) * 0.10);
				double vy = 0.16 + (seg * 0.03);
				double vz = rz * (0.68 + (seg % 3) * 0.10);
				sl.sendParticles(ParticleTypes.FLAME, center.x + rx * 2.6, py, center.z + rz * 2.6, 0, vx, vy, vz, 1.0);
				if (k % 2 == 0) {
					sl.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, center.x + rx * 2.4, py, center.z + rz * 2.4, 0, vx * 0.62, vy + 0.15, vz * 0.62, 1.0);
					sl.sendParticles(ParticleTypes.LAVA, center.x + rx * 2.8, py, center.z + rz * 2.8, 2, 0.30, 0.30, 0.30, 0.22);
				}
			}
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 2.00f, 0.62f);
		sl.playSound(null, this.blockPosition(), SoundEvents.ANVIL_LAND, this.getSoundSource(), 2.00f, 0.48f);
		sendCameraShake(sl, center, 1.30f, 18, 56.0f);

		// Close colossal overpressure shockwave (8.0b)
		double shockR = 8.0;
		AABB shockBox = new AABB(center, center).inflate(shockR, 6.2, shockR);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, shockBox)) {
			if (!isValidVictim(victim) || victim.position().distanceToSqr(center) > shockR * shockR) {
				continue;
			}
			victim.invulnerableTime = 0;
			if (victim.hurt(this.damageSources().inFire(), 14.0f)) {
				victim.igniteForSeconds(4.0f);
				Vec3 away = victim.position().subtract(center);
				Vec3 flat = new Vec3(away.x, 0.0, away.z);
				Vec3 push = flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(1.35) : new Vec3(1.35, 0.0, 0.0);
				victim.setDeltaMovement(push.x, 0.52, push.z);
				victim.hurtMarked = true;
			}
		}

		// Simultaneously launch 8 arcing 3D Molten Slag Bombs evenly 360° (random landing distance 7.5–15.0 blocks around x2 Boss!)
		Vec3 launchOrigin = center.add(0.0, 5.80, 0.0);
		double baseOffset = this.random.nextDouble() * Math.PI * 2.0;
		double g = FoundrySlagMortarEntity.MORTAR_GRAVITY;
		int flightTicks = 22;
		for (int i = 0; i < 8; i++) {
			double ang = baseOffset + (Math.PI * 2.0 * i / 8.0) + (this.random.nextDouble() - 0.5) * 0.22;
			double dist = 7.5 + this.random.nextDouble() * 7.5; // 7.5 -> 15.0 blocks
			double lx = clampArenaX(center.x + Math.cos(ang) * dist);
			double lz = clampArenaZ(center.z + Math.sin(ang) * dist);
			double ly = resolveGroundY(sl, lx, center.y, lz);
			Vec3 landPos = new Vec3(lx, ly, lz);

			double vx = (landPos.x - launchOrigin.x) / flightTicks;
			double vz = (landPos.z - launchOrigin.z) / flightTicks;
			double vy = (landPos.y - launchOrigin.y + 0.5 * g * flightTicks * flightTicks) / flightTicks;

			FoundrySlagMortarEntity bomb = new FoundrySlagMortarEntity(sl, this, landPos, flightTicks);
			bomb.setPos(launchOrigin.x, launchOrigin.y, launchOrigin.z);
			bomb.setDeltaMovement(vx, vy, vz);
			sl.addFreshEntity(bomb);
		}
	}

	// =========================================================================
	// BASALT FOUNDRY BOSS ARENA LOCK & REWARD CHEST UNLOCK
	// =========================================================================
	private void tickFoundryArena(ServerLevel sl) {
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
				sl.setBlock(bp, Blocks.POLISHED_BASALT.defaultBlockState(), 3);
			}
			for (BlockPos bp : this.gateOuterBlocks) {
				sl.setBlock(bp, Blocks.BARRIER.defaultBlockState(), 3);
			}
			for (ServerPlayer sp : challengers) {
				sp.displayClientMessage(Component.translatable("message.chroniclekeeps.basalt_foundry.arena_locked"), true);
			}
			sl.playSound(null, this.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, this.getSoundSource(), 1.6f, 0.55f);
		} else if (this.arenaLocked && challengers.isEmpty()) {
			this.emptyArenaTicks += 10;
			if (this.emptyArenaTicks >= 100) {
				this.arenaLocked = false;
				this.emptyArenaTicks = 0;
				openFoundryGates(sl);
				finishAction(10);
				this.activeFissures.clear();
				this.setHealth(this.getMaxHealth());
				if (this.homePos != null) {
					this.moveTo(this.homePos.getX() + 0.5, this.homePos.getY(), this.homePos.getZ() + 0.5, this.getYRot(), 0.0f);
				}
			}
		} else {
			this.emptyArenaTicks = 0;
		}
	}

	private void openFoundryGates(ServerLevel sl) {
		for (BlockPos bp : this.gateInnerBlocks) {
			if (sl.getBlockState(bp).is(Blocks.POLISHED_BASALT) || sl.getBlockState(bp).is(Blocks.BARRIER)) {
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
		if (isSubmerged()) {
			setSubmerged(false);
		}
		super.die(source);
		if (this.level() instanceof ServerLevel sl) {
			this.activeFissures.clear();
			this.drillHitCounts.clear();
			Vec3 mid = this.position().add(0.0, 2.0, 0.0);
			sl.sendParticles(ParticleTypes.LARGE_SMOKE, mid.x, mid.y, mid.z, 36, 1.8, 1.4, 1.8, 0.08);
			sl.sendParticles(ParticleTypes.LAVA, mid.x, mid.y, mid.z, 18, 1.4, 1.0, 1.4, 0.08);
			if (this.arenaConfigured && !this.rewardUnlocked) {
				this.rewardUnlocked = true;
				this.arenaLocked = false;
				openFoundryGates(sl);
				for (BlockPos seal : this.chestSealBlocks) {
					if (sl.getBlockState(seal).is(Blocks.BARRIER)) {
						sl.setBlock(seal, Blocks.AIR.defaultBlockState(), 3);
					}
				}
				AABB msgBox = getBossBarArenaBox() != null ? getBossBarArenaBox().inflate(12.0) : this.getBoundingBox().inflate(32.0);
				for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, msgBox)) {
					sp.displayClientMessage(Component.translatable("message.chroniclekeeps.basalt_foundry.arena_unlocked"), false);
				}
			}
		}
	}

	// =========================================================================
	// SOUND DESIGN
	// =========================================================================
	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.BLAZE_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.MAGMA_CUBE_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.MAGMA_CUBE_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 0.52f;
	}

	// =========================================================================
	// GECKOLIB 4 ANIMATION CONTROLLER (7-TICK SMOOTH BLEND, ZERO KEYFRAMES ON `head`)
	// =========================================================================
	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "main_ctrl", 7, state -> {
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
					case ACTION_HELICAL_DRILL_CHARGE  -> state.setAndContinue(ANIM_HELICAL_CHARGE);
					case ACTION_MOLTEN_SLAG_BEAM      -> state.setAndContinue(ANIM_SLAG_BEAM);
					case ACTION_SEISMIC_WORM_BREACH   -> state.setAndContinue(ANIM_SEISMIC_BREACH);
					case ACTION_FOUNDRY_MELTDOWN_WHIP -> state.setAndContinue(ANIM_MELTDOWN_WHIP);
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
		tag.putBoolean("FoundryArenaConfigured", this.arenaConfigured);
		tag.putBoolean("FoundryArenaLocked", this.arenaLocked);
		tag.putBoolean("FoundryRewardUnlocked", this.rewardUnlocked);
		if (this.homePos != null) tag.put("FoundryHome", NbtUtils.writeBlockPos(this.homePos));
		if (this.arenaMin != null) tag.put("FoundryMin", NbtUtils.writeBlockPos(this.arenaMin));
		if (this.arenaMax != null) tag.put("FoundryMax", NbtUtils.writeBlockPos(this.arenaMax));
		tag.put("FoundryGateInner", writePosList(this.gateInnerBlocks));
		tag.put("FoundryGateOuter", writePosList(this.gateOuterBlocks));
		tag.put("FoundryChestSeals", writePosList(this.chestSealBlocks));
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.arenaConfigured = tag.getBoolean("FoundryArenaConfigured");
		this.arenaLocked = tag.getBoolean("FoundryArenaLocked");
		this.rewardUnlocked = tag.getBoolean("FoundryRewardUnlocked");
		this.homePos = NbtUtils.readBlockPos(tag, "FoundryHome").orElse(null);
		this.arenaMin = NbtUtils.readBlockPos(tag, "FoundryMin").orElse(null);
		this.arenaMax = NbtUtils.readBlockPos(tag, "FoundryMax").orElse(null);
		readPosList(tag, "FoundryGateInner", this.gateInnerBlocks);
		readPosList(tag, "FoundryGateOuter", this.gateOuterBlocks);
		readPosList(tag, "FoundryChestSeals", this.chestSealBlocks);
		setSubmerged(false);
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

	private static final class MagmaFissureLine {
		final Vec3 origin;
		final Vec3 dir;
		final double maxLength;
		final int durationTicks;
		final Set<UUID> sharedHitVictims;
		int ageTicks = 0;

		MagmaFissureLine(Vec3 origin, Vec3 dir, double maxLength, int durationTicks, Set<UUID> sharedHitVictims) {
			this.origin = origin;
			this.dir = dir;
			this.maxLength = maxLength;
			this.durationTicks = durationTicks;
			this.sharedHitVictims = sharedHitVictims;
		}
	}

	// =========================================================================
	// SINGLE-PHASE FOUNDRY MAGMA-WYRM AI (4 EXCLUSIVE CINEMATIC SKILLS)
	// =========================================================================
	private static final class MagmaWyrmCombatGoal extends Goal {
		private final FoundryMagmaWyrmEntity boss;
		private int repathTicks = 0;

		private MagmaWyrmCombatGoal(FoundryMagmaWyrmEntity boss) {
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

			this.boss.getLookControl().setLookAt(target, 32.0f, 30.0f);

			double dist = this.boss.distanceTo(target);
			boolean hasLos = this.boss.hasLineOfSight(target);

			if (this.boss.globalSkillLock <= 0) {
				// Skill 4 (Priority <= 8.5b for x2 colossal hitbox): 360° Giant Drill-Tail Whip (9.2b) & Boiler Meltdown + 8 Slag Bombs (~14s CD)
				if (dist <= 8.5 && this.boss.meltdownWhipCooldown <= 0) {
					this.boss.triggerFoundryMeltdownWhip();
					return;
				}
				// Skill 2 (6–20b): 110° Sweeping 18-Block Molten Slag Beam from x2 maw (~13s CD)
				if (dist >= 6.0 && dist <= 20.0 && hasLos && this.boss.slagBeamCooldown <= 0) {
					this.boss.triggerMoltenSlagBeam();
					return;
				}
				// Skill 3 (Any range): Seismic Subterranean Worm Breach & 6 Radiating 13-Block Magma Fissures (~16s CD)
				if (dist <= 32.0 && this.boss.seismicBreachCooldown <= 0) {
					this.boss.triggerSeismicWormBreach();
					return;
				}
				// Skill 1 (5–18b, or close fallback when Skill 4 on CD): Helical 3.2b Double-Helix Drill Charge (~5.5s CD)
				if (dist <= 18.0 && hasLos && this.boss.drillChargeCooldown <= 0 && (dist >= 5.0 || this.boss.meltdownWhipCooldown > 0)) {
					this.boss.triggerHelicalDrillCharge();
					return;
				}
			}

			if (--this.repathTicks <= 0) {
				this.repathTicks = dist > 9.0 ? 8 : 5;
				double moveSpeed = dist > 8.0 ? 1.18 : 1.00;
				this.boss.getNavigation().moveTo(target, moveSpeed);
			}
		}
	}
}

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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.CaveSpider;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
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
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Sovereign Boss of {@code chroniclekeeps:soul_catacombs} (Soul Sand Valley — Nether) —
 * <b>Nhện Lồng Hồn Cổ Mộ (Catacomb Soul-Weaver)</b> ({@code chroniclekeeps:catacomb_soul_weaver}).
 *
 * <ul>
 *   <li>Single-phase grounded 8-leg spider lantern boss (NO Phase 2): {@code 1.8f} uniform scale,
 *       {@code 3.6f x 2.6f} hitbox, {@code inWall}, fall &amp; {@code fireImmune()} immunity.</li>
 *   <li>Strict Client/Server isolation: ZERO {@code net.minecraft.client.*} imports.</li>
 *   <li>ZERO block destruction, ZERO cobweb placement, ZERO floor magic circles, ZERO keyframes on {@code head}.</li>
 *   <li>4 Exclusive Signature Combat Skills:
 *     <ol>
 *       <li><b>Xiềng Tơ Kéo Hồn</b> ({@code attack_soul_tether_pull}, 5–13b): {@code 0.5s} jaw telegraph
 *           -> high-speed soul-chain tether ({@code END_ROD} + {@code SOUL_FIRE_FLAME}) pulling target in
 *           -> {@code 0.45s} delayed heavy pincer crush ({@code Wither} 3s + {@code SWEEP_ATTACK}).</li>
 *       <li><b>Lùi Né Giăng Bẫy Tơ</b> ({@code attack_backstep_snare}, target &lt;= 5b): Backsteps 5–6b away
 *           while scattering 4 floating particle-strand soul-silk traps ({@code 5s} lifespan, {@code 1.4b} trigger ->
 *           {@code Slowness IV} 2s + soul-fire damage, zero cobweb blocks).</li>
 *       <li><b>Phóng Kén Nở Nhện Hồn</b> ({@code attack_cocoon_hatch}, mid/long, ~16s CD): Lobs 2 arcing 3D
 *           soul cocoons ({@link SoulWebOrbEntity}) flanking the player -> hatches after {@code 1.8s} into fast
 *           {@code 6.0 HP} zero-loot/zero-XP Soul Spiderlings (max 4 alive, self-immolate after {@code 8s}).</li>
 *       <li><b>Lồng Đèn Hút Hồn</b> ({@code attack_lantern_siphon}, 3–9b, ~18s CD): Rooted {@code 2.8s} lantern
 *           siphon pulling players within {@code 8.5b} every 4 ticks, reverse-streaming {@code SCULK_SOUL}/{@code SOUL}
 *           into the lantern and healing {@code 1.75 HP}/hit (capped at {@code 5%} max HP per cast).</li>
 *     </ol>
 *   </li>
 * </ul>
 */
public class CatacombSoulWeaverEntity extends BaseDungeonBossEntity implements GeoEntity {
	public static final String SOUL_SPIDERLING_TAG = "chroniclekeeps_soul_spiderling";
	public static final int MAX_LIVING_SPIDERLINGS = 4;
	private static final int SPIDERLING_LIFESPAN_TICKS = 160; // 8.0s

	private static final EntityDataAccessor<Integer> DATA_ACTION_STATE =
		SynchedEntityData.defineId(CatacombSoulWeaverEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_NONCE =
		SynchedEntityData.defineId(CatacombSoulWeaverEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_SPRINTING_GAIT =
		SynchedEntityData.defineId(CatacombSoulWeaverEntity.class, EntityDataSerializers.BOOLEAN);

	public static final int ACTION_NONE             = 0;
	public static final int ACTION_SOUL_TETHER_PULL = 1;
	public static final int ACTION_BACKSTEP_SNARE   = 2;
	public static final int ACTION_COCOON_HATCH     = 3;
	public static final int ACTION_LANTERN_SIPHON   = 4;

	// Skill timelines (1:1 synced with catacomb_soul_weaver.animation.json)
	private static final int TETHER_FIRE_TICK       = 10; // 0.50s telegraph complete -> fire tether hook
	private static final int TETHER_SNAP_TICK       = 19; // +0.45s (9t) heavy mandible crush snap
	private static final int TETHER_TOTAL_TICKS     = 36; // 1.80s

	private static final int BACKSTEP_LAUNCH_TICK   = 5;  // 0.25s explosive 5-6b backstep + 4 snares
	private static final int BACKSTEP_TOTAL_TICKS   = 27; // 1.35s

	private static final int COCOON_FIRE1_TICK      = 11; // 0.55s 1st arcing cocoon launch
	private static final int COCOON_FIRE2_TICK      = 20; // 1.00s 2nd arcing cocoon launch
	private static final int COCOON_TOTAL_TICKS     = 35; // 1.75s

	private static final int SIPHON_START_TICK      = 4;  // 0.20s siphon vortex begins
	private static final int SIPHON_END_TICK        = 60; // 3.00s (56t = 2.80s sustained channel)
	private static final int SIPHON_TOTAL_TICKS     = 62; // 3.10s

	// Cooldowns (ticks)
	private static final int CD_SOUL_TETHER_PULL    = 115; // 5.75s
	private static final int CD_BACKSTEP_SNARE      = 140; // 7.0s
	private static final int CD_COCOON_HATCH        = 320; // 16.0s
	private static final int CD_LANTERN_SIPHON      = 360; // 18.0s

	// Trap & siphon tuning
	private static final int SNARE_LIFESPAN_TICKS   = 100; // 5.0s
	private static final int SNARE_ARM_TICKS        = 8;   // 0.4s arming grace
	private static final double SNARE_TRIGGER_R     = 1.4;
	private static final double SIPHON_RADIUS       = 8.5;
	private static final float SIPHON_HEAL_PER_HIT  = 1.75f; // within 1.5–2.0 HP

	// GeckoLib 4 Animations (ZERO keyframes on `head`)
	private static final RawAnimation ANIM_IDLE             = RawAnimation.begin().thenLoop("animation.catacomb_soul_weaver.idle");
	private static final RawAnimation ANIM_WALK             = RawAnimation.begin().thenLoop("animation.catacomb_soul_weaver.walk");
	private static final RawAnimation ANIM_RUN              = RawAnimation.begin().thenLoop("animation.catacomb_soul_weaver.run");
	private static final RawAnimation ANIM_SOUL_TETHER_PULL = RawAnimation.begin().thenPlayAndHold("animation.catacomb_soul_weaver.attack_soul_tether_pull");
	private static final RawAnimation ANIM_BACKSTEP_SNARE   = RawAnimation.begin().thenPlayAndHold("animation.catacomb_soul_weaver.attack_backstep_snare");
	private static final RawAnimation ANIM_COCOON_HATCH     = RawAnimation.begin().thenPlayAndHold("animation.catacomb_soul_weaver.attack_cocoon_hatch");
	private static final RawAnimation ANIM_LANTERN_SIPHON   = RawAnimation.begin().thenPlayAndHold("animation.catacomb_soul_weaver.attack_lantern_siphon");
	private static final RawAnimation ANIM_DEATH            = RawAnimation.begin().thenPlayAndHold("animation.catacomb_soul_weaver.death");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private int clientLastActionNonce = -1;

	// Single-phase combat state
	private int actionTimer = 0;
	private int globalSkillLock = 16;
	private int tetherCooldown = 25;
	private int backstepCooldown = 20;
	private int cocoonCooldown = 120;
	private int siphonCooldown = 140;
	private int contactBiteCooldown = 0;

	@Nullable
	private UUID tetheredVictimId = null;
	private float siphonHealedThisCast = 0.0f;

	private final List<SoulSnareTrap> activeSnares = new ArrayList<>();
	private final List<TrackedSpiderling> activeSpiderlings = new ArrayList<>();

	// Soul Catacombs Boss Arena Lock metadata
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

	public CatacombSoulWeaverEntity(EntityType<? extends Monster> type, Level level) {
		super(
			type,
			level,
			Component.translatable("bossbar.chroniclekeeps.catacomb_soul_weaver"),
			BossEvent.BossBarColor.BLUE,
			BossEvent.BossBarOverlay.NOTCHED_10,
			false
		);
		this.xpReward = 155;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 430.0)
			.add(Attributes.ATTACK_DAMAGE, 15.0)
			.add(Attributes.MOVEMENT_SPEED, 0.36)
			.add(Attributes.ARMOR, 12.0)
			.add(Attributes.ARMOR_TOUGHNESS, 7.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.88)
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

	public void configureCatacombsArena(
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
		this.goalSelector.addGoal(1, new SoulWeaverCombatGoal(this));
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

	private void startAction(int actionState) {
		this.entityData.set(DATA_ACTION_STATE, actionState);
		this.entityData.set(DATA_ACTION_NONCE, this.entityData.get(DATA_ACTION_NONCE) + 1);
		this.actionTimer = 0;
	}

	private void finishAction(int lockTicks) {
		this.entityData.set(DATA_ACTION_STATE, ACTION_NONE);
		this.actionTimer = 0;
		this.tetheredVictimId = null;
		this.globalSkillLock = Math.max(this.globalSkillLock, lockTicks);
	}

	private Vec3 getForwardVec(float yawDeg) {
		float rad = yawDeg * Mth.DEG_TO_RAD;
		return new Vec3(-Mth.sin(rad), 0.0, Mth.cos(rad));
	}

	private Vec3 getJawOrigin() {
		return this.position().add(getForwardVec(this.getYRot()).scale(2.15)).add(0.0, 1.30, 0.0);
	}

	private Vec3 getLanternCoreOrigin() {
		Vec3 back = getForwardVec(this.getYRot()).scale(-1.45);
		return this.position().add(back).add(0.0, 2.05, 0.0);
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

	@Override
	protected void tickDeath() {
		super.tickDeath();
		if (this.level() instanceof ServerLevel sl && this.deathTime <= 20 && this.deathTime % 3 == 0) {
			Vec3 lantern = getLanternCoreOrigin();
			sl.sendParticles(ParticleTypes.SOUL, lantern.x, lantern.y, lantern.z, 5, 0.8, 0.6, 0.8, 0.04);
			sl.sendParticles(ParticleTypes.SMOKE, lantern.x, lantern.y, lantern.z, 6, 0.9, 0.5, 0.9, 0.03);
		}
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}

		if (this.globalSkillLock > 0) this.globalSkillLock--;
		if (this.tetherCooldown > 0) this.tetherCooldown--;
		if (this.backstepCooldown > 0) this.backstepCooldown--;
		if (this.cocoonCooldown > 0) this.cocoonCooldown--;
		if (this.siphonCooldown > 0) this.siphonCooldown--;
		if (this.contactBiteCooldown > 0) this.contactBiteCooldown--;

		// Ambient cyan soul-fire embers drifting gently out of the abdomen lantern
		if (this.isAlive() && this.tickCount % 6 == 0) {
			Vec3 lantern = getLanternCoreOrigin();
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, lantern.x, lantern.y, lantern.z, 1, 0.55, 0.45, 0.55, 0.02);
		}

		// Smooth 8-leg spider walk/run footsteps + trailing SOUL_FIRE_FLAME embers
		double horizSpeedSq = this.getDeltaMovement().horizontalDistanceSqr();
		boolean sprinting = horizSpeedSq > 0.036 && getActionState() == ACTION_NONE;
		this.entityData.set(DATA_SPRINTING_GAIT, sprinting);
		if (this.onGround() && horizSpeedSq > 0.004 && getActionState() == ACTION_NONE) {
			int stepPeriod = sprinting ? 5 : 8;
			if (this.tickCount % stepPeriod == 0) {
				Vec3 lantern = getLanternCoreOrigin();
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, lantern.x, lantern.y - 0.15, lantern.z, sprinting ? 3 : 2, 0.50, 0.35, 0.50, 0.02);
				sl.playSound(null, this.blockPosition(), SoundEvents.SPIDER_STEP, this.getSoundSource(), sprinting ? 1.10f : 0.72f, 0.72f);
			}
		}

		// Tick floating soul-silk snare traps (Skill 2) & summoned soul spiderlings (Skill 3)
		tickActiveSnares(sl);
		tickTrackedSpiderlings(sl);

		// Tick active single-phase combat skill state machine
		int act = getActionState();
		if (act != ACTION_NONE) {
			this.actionTimer++;
			switch (act) {
				case ACTION_SOUL_TETHER_PULL -> tickSoulTetherPull(sl);
				case ACTION_BACKSTEP_SNARE -> tickBackstepSnare(sl);
				case ACTION_COCOON_HATCH -> tickCocoonHatch(sl);
				case ACTION_LANTERN_SIPHON -> tickLanternSiphon(sl);
				default -> finishAction(10);
			}
		}

		tickCatacombsArena(sl);
	}

	// =========================================================================
	// SKILL 1: XIỀNG TƠ KÉO HỒN (attack_soul_tether_pull — range 5–13b)
	// 0.50s telegraph (SOUL_FIRE_FLAME + CHAIN_PLACE) -> high-speed END_ROD/SOUL_FIRE_FLAME hook
	// -> pulls victim sharply in front of jaws (FISHING_BOBBER_RETRIEVE) -> +0.45s heavy pincer crush (Wither 3s + SWEEP_ATTACK)!
	// =========================================================================
	private void triggerSoulTetherPull() {
		startAction(ACTION_SOUL_TETHER_PULL);
		this.tetherCooldown = CD_SOUL_TETHER_PULL;
		this.tetheredVictimId = null;
		this.getNavigation().stop();
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.CHAIN_PLACE, this.getSoundSource(), 1.85f, 0.72f);
		}
	}

	private void tickSoulTetherPull(ServerLevel sl) {
		this.getNavigation().stop();
		LivingEntity target = this.getTarget();

		// Ticks 1..9 (0.50s telegraph): open mandibles wide, emit soul flame at jaws
		if (this.actionTimer < TETHER_FIRE_TICK) {
			if (target != null && target.isAlive()) {
				faceTargetSmoothly(target, 20.0f);
			}
			Vec3 jaw = getJawOrigin();
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, jaw.x, jaw.y, jaw.z, 3, 0.42, 0.25, 0.42, 0.04);
			if (this.actionTimer == 5) {
				sl.playSound(null, BlockPos.containing(jaw), SoundEvents.CHAIN_PLACE, this.getSoundSource(), 1.50f, 0.92f);
			}
			return;
		}

		// Tick 10 (0.50s): Fire high-speed soul-chain tether hook toward target!
		if (this.actionTimer == TETHER_FIRE_TICK) {
			Vec3 jaw = getJawOrigin();
			Vec3 aimDir;
			if (target != null && target.isAlive()) {
				faceTargetSmoothly(target, 25.0f);
				Vec3 aimVec = target.position().add(0.0, target.getBbHeight() * 0.52, 0.0).subtract(jaw);
				aimDir = aimVec.lengthSqr() > 1.0E-4 ? aimVec.normalize() : getForwardVec(this.getYRot());
			} else {
				aimDir = getForwardVec(this.getYRot());
			}

			double maxRange = 14.5;
			LivingEntity hooked = null;
			double bestDist = maxRange + 1.0;

			AABB searchBox = new AABB(jaw, jaw.add(aimDir.scale(maxRange))).inflate(2.2);
			for (LivingEntity cand : sl.getEntitiesOfClass(LivingEntity.class, searchBox)) {
				if (!cand.isAlive() || cand.isSpectator() || cand == this
					|| cand instanceof CatacombSoulWeaverEntity
					|| cand.getTags().contains(SOUL_SPIDERLING_TAG)) {
					continue;
				}
				Vec3 cCenter = cand.position().add(0.0, cand.getBbHeight() * 0.5, 0.0);
				Vec3 rel = cCenter.subtract(jaw);
				double proj = rel.dot(aimDir);
				if (proj < 0.8 || proj > maxRange) {
					continue;
				}
				Vec3 closest = jaw.add(aimDir.scale(proj));
				double perpSq = cCenter.distanceToSqr(closest);
				double hitR = 1.65 + cand.getBbWidth() * 0.35;
				if (perpSq <= hitR * hitR && proj < bestDist) {
					bestDist = proj;
					hooked = cand;
				}
			}

			Vec3 endPos = hooked != null
				? hooked.position().add(0.0, hooked.getBbHeight() * 0.5, 0.0)
				: jaw.add(aimDir.scale(maxRange));

			drawTetherChainParticles(sl, jaw, endPos, 0.45);
			sl.playSound(null, BlockPos.containing(jaw), SoundEvents.CHAIN_PLACE, this.getSoundSource(), 1.90f, 1.18f);

			if (hooked != null) {
				this.tetheredVictimId = hooked.getUUID();
				// Yank victim sharply toward the front of Boss's jaws!
				Vec3 pullDest = this.position().add(getForwardVec(this.getYRot()).scale(2.75)).add(0.0, 0.35, 0.0);
				Vec3 pullVec = pullDest.subtract(hooked.position());
				double flatDist = Math.hypot(pullVec.x, pullVec.z);
				double pullSpeed = Mth.clamp(flatDist * 0.25 + 0.32, 0.55, 1.95);
				Vec3 flatDir = flatDist > 0.15 ? new Vec3(pullVec.x / flatDist, 0.0, pullVec.z / flatDist) : aimDir.scale(-1.0);
				hooked.setDeltaMovement(flatDir.x * pullSpeed, 0.44, flatDir.z * pullSpeed);
				hooked.hurtMarked = true;

				sl.playSound(null, hooked.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE, this.getSoundSource(), 1.95f, 0.78f);
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, endPos.x, endPos.y, endPos.z, 12, 0.35, 0.35, 0.35, 0.08);
			}
			return;
		}

		// Ticks 11..18: Retracting tether line visual tracking the hooked target
		if (this.actionTimer > TETHER_FIRE_TICK && this.actionTimer < TETHER_SNAP_TICK && this.tetheredVictimId != null) {
			Entity pulled = sl.getEntity(this.tetheredVictimId);
			if (pulled instanceof LivingEntity victim && victim.isAlive()) {
				faceTargetSmoothly(victim, 22.0f);
				drawTetherChainParticles(sl, getJawOrigin(), victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0), 0.65);
			}
			return;
		}

		// Tick 19 (+0.45s after hook): Heavy Pincer Crush Bite + Wither (3s) + SWEEP_ATTACK!
		if (this.actionTimer == TETHER_SNAP_TICK) {
			Vec3 fwd = getForwardVec(this.getYRot());
			Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
			Vec3 snapPos = this.position().add(fwd.scale(2.85)).add(0.0, 1.15, 0.0);

			for (int i = -1; i <= 1; i++) {
				Vec3 pt = snapPos.add(right.scale(i * 1.05));
				sl.sendParticles(ParticleTypes.SWEEP_ATTACK, pt.x, pt.y, pt.z, 1, 0.18, 0.14, 0.18, 0.0);
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pt.x, pt.y, pt.z, 8, 0.42, 0.32, 0.42, 0.09);
			}
			sl.playSound(null, BlockPos.containing(snapPos), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.95f, 0.72f);
			sl.playSound(null, BlockPos.containing(snapPos), SoundEvents.SPIDER_AMBIENT, this.getSoundSource(), 1.85f, 0.60f);

			GauntletEffectsS2CPacket.sendToNearby(
				sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
				snapPos, 0.72f, 9, 34.0f
			);

			AABB crushBox = new AABB(snapPos, snapPos).inflate(3.45, 2.7, 3.45);
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, crushBox)) {
				if (!victim.isAlive() || victim.isSpectator() || victim == this
					|| victim instanceof CatacombSoulWeaverEntity
					|| victim.getTags().contains(SOUL_SPIDERLING_TAG)) {
					continue;
				}
				victim.invulnerableTime = 0;
				if (victim.hurt(this.damageSources().mobAttack(this), 16.5f)) {
					victim.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 1)); // Wither 3s
					Vec3 knock = fwd.scale(0.65);
					victim.setDeltaMovement(knock.x, 0.36, knock.z);
					victim.hurtMarked = true;
				}
			}
			this.tetheredVictimId = null;
		}

		if (this.actionTimer >= TETHER_TOTAL_TICKS) {
			finishAction(16);
		}
	}

	private void drawTetherChainParticles(ServerLevel sl, Vec3 start, Vec3 end, double step) {
		Vec3 diff = end.subtract(start);
		double len = diff.length();
		if (len < 0.1) {
			return;
		}
		int steps = Math.max(2, (int) Math.ceil(len / step));
		for (int i = 0; i <= steps; i++) {
			double t = i / (double) steps;
			double px = Mth.lerp(t, start.x, end.x);
			double py = Mth.lerp(t, start.y, end.y);
			double pz = Mth.lerp(t, start.z, end.z);
			if (i % 2 == 0) {
				sl.sendParticles(ParticleTypes.END_ROD, px, py, pz, 1, 0.04, 0.04, 0.04, 0.0);
			} else {
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, px, py, pz, 1, 0.06, 0.06, 0.06, 0.01);
			}
		}
	}

	// =========================================================================
	// SKILL 2: LÙI NÉ GIĂNG BẪY TƠ (attack_backstep_snare — target <= 5b)
	// Leaps backward 5–6b away from player while scattering 4 floating particle-strand traps
	// around player (5s duration, 1.4b trigger -> COBWEB_BREAK + Slowness IV 2s + soul-fire dmg, ZERO cobwebs)!
	// =========================================================================
	private void triggerBackstepSnare() {
		startAction(ACTION_BACKSTEP_SNARE);
		this.backstepCooldown = CD_BACKSTEP_SNARE;
		this.getNavigation().stop();
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.SPIDER_AMBIENT, this.getSoundSource(), 1.70f, 0.86f);
		}
	}

	private void tickBackstepSnare(ServerLevel sl) {
		this.getNavigation().stop();
		LivingEntity target = this.getTarget();

		if (this.actionTimer < BACKSTEP_LAUNCH_TICK) {
			if (target != null && target.isAlive()) {
				faceTargetSmoothly(target, 28.0f);
			}
			return;
		}

		if (this.actionTimer == BACKSTEP_LAUNCH_TICK) {
			Vec3 awayDir;
			Vec3 playerAnchor;
			if (target != null && target.isAlive()) {
				faceTargetSmoothly(target, 180.0f);
				playerAnchor = target.position();
				Vec3 diff = this.position().subtract(playerAnchor);
				double dist = Math.hypot(diff.x, diff.z);
				awayDir = dist > 0.15 ? new Vec3(diff.x / dist, 0.0, diff.z / dist) : getForwardVec(this.getYRot()).scale(-1.0);
			} else {
				awayDir = getForwardVec(this.getYRot()).scale(-1.0);
				playerAnchor = this.position().add(getForwardVec(this.getYRot()).scale(3.5));
			}

			// Explosive 5–6 block evasive spider backstep leap!
			this.setDeltaMovement(awayDir.x * 1.38, 0.48, awayDir.z * 1.38);
			this.hasImpulse = true;

			sl.playSound(null, this.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), this.getSoundSource(), 1.40f, 1.08f);
			sl.playSound(null, this.blockPosition(), SoundEvents.COBWEB_PLACE, this.getSoundSource(), 1.65f, 0.78f);
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 1.2, this.getZ(), 14, 0.9, 0.5, 0.9, 0.08);

			// Scatter 4 invisible floating soul-silk snare traps around the player's position
			double baseAngle = this.random.nextDouble() * Math.PI * 2.0;
			for (int i = 0; i < 4; i++) {
				double ang = baseAngle + (Math.PI * 0.5 * i) + (this.random.nextDouble() - 0.5) * 0.35;
				double radius = 2.25 + this.random.nextDouble() * 1.15;
				double tx = playerAnchor.x + Math.cos(ang) * radius;
				double tz = playerAnchor.z + Math.sin(ang) * radius;
				double ty = resolveGroundY(sl, tx, playerAnchor.y, tz) + 0.18;
				Vec3 trapPos = new Vec3(tx, ty, tz);

				if (this.activeSnares.size() >= 8) {
					this.activeSnares.remove(0);
				}
				this.activeSnares.add(new SoulSnareTrap(trapPos));

				// Crisp spawn puff along the strand cluster
				sl.sendParticles(ParticleTypes.WHITE_ASH, tx, ty + 0.35, tz, 10, 0.38, 0.25, 0.38, 0.03);
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, tx, ty + 0.30, tz, 6, 0.32, 0.22, 0.32, 0.03);
			}
		}

		if (this.actionTimer >= BACKSTEP_TOTAL_TICKS) {
			finishAction(14);
		}
	}

	private void tickActiveSnares(ServerLevel sl) {
		if (this.activeSnares.isEmpty()) {
			return;
		}
		Iterator<SoulSnareTrap> it = this.activeSnares.iterator();
		while (it.hasNext()) {
			SoulSnareTrap trap = it.next();
			trap.ageTicks++;
			if (trap.ageTicks > SNARE_LIFESPAN_TICKS) {
				sl.sendParticles(ParticleTypes.WHITE_ASH, trap.pos.x, trap.pos.y + 0.3, trap.pos.z, 6, 0.30, 0.20, 0.30, 0.02);
				it.remove();
				continue;
			}

			// Criss-crossing 3D particle strands (SOUL_FIRE_FLAME + WHITE_ASH + SCULK_SOUL — ZERO flat floor circles!)
			if (trap.ageTicks % 3 == 0) {
				for (int s = -1; s <= 1; s++) {
					double off = s * 0.34;
					double h = 0.22 + (s + 1) * 0.16;
					sl.sendParticles(ParticleTypes.WHITE_ASH, trap.pos.x + off, trap.pos.y + h, trap.pos.z + off, 1, 0.06, 0.05, 0.06, 0.01);
					sl.sendParticles(ParticleTypes.WHITE_ASH, trap.pos.x + off, trap.pos.y + h, trap.pos.z - off, 1, 0.06, 0.05, 0.06, 0.01);
				}
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, trap.pos.x, trap.pos.y + 0.36, trap.pos.z, 2, 0.34, 0.20, 0.34, 0.01);
				if (trap.ageTicks % 6 == 0) {
					sl.sendParticles(ParticleTypes.SCULK_SOUL, trap.pos.x, trap.pos.y + 0.44, trap.pos.z, 1, 0.24, 0.18, 0.24, 0.01);
				}
			}

			if (trap.ageTicks < SNARE_ARM_TICKS) {
				continue;
			}

			// Trigger check: radius 1.4 blocks around trap center
			AABB triggerBox = new AABB(
				trap.pos.x - SNARE_TRIGGER_R, trap.pos.y - 0.6, trap.pos.z - SNARE_TRIGGER_R,
				trap.pos.x + SNARE_TRIGGER_R, trap.pos.y + 2.0, trap.pos.z + SNARE_TRIGGER_R
			);
			List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, triggerBox, e ->
				e.isAlive()
					&& !e.isSpectator()
					&& !(e instanceof Player p && p.isCreative())
					&& e != this
					&& !(e instanceof CatacombSoulWeaverEntity)
					&& !e.getTags().contains(SOUL_SPIDERLING_TAG)
					&& Math.hypot(e.getX() - trap.pos.x, e.getZ() - trap.pos.z) <= SNARE_TRIGGER_R
			);
			if (!victims.isEmpty()) {
				sl.playSound(null, BlockPos.containing(trap.pos), SoundEvents.COBWEB_BREAK, this.getSoundSource(), 1.75f, 0.80f);
				sl.playSound(null, BlockPos.containing(trap.pos), SoundEvents.SOUL_ESCAPE.value(), this.getSoundSource(), 1.35f, 1.02f);
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, trap.pos.x, trap.pos.y + 0.45, trap.pos.z, 16, 0.48, 0.35, 0.48, 0.09);
				sl.sendParticles(ParticleTypes.WHITE_ASH, trap.pos.x, trap.pos.y + 0.45, trap.pos.z, 18, 0.55, 0.40, 0.55, 0.06);
				sl.sendParticles(ParticleTypes.SCULK_SOUL, trap.pos.x, trap.pos.y + 0.50, trap.pos.z, 8, 0.42, 0.32, 0.42, 0.05);

				for (LivingEntity victim : victims) {
					victim.invulnerableTime = 0;
					victim.hurt(this.damageSources().indirectMagic(this, this), 10.0f);
					// Slowness IV (amplifier 3) for 2 seconds (40 ticks)
					victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3));
				}
				it.remove();
			}
		}
	}

	// =========================================================================
	// SKILL 3: PHÓNG KÉN NỞ NHỆN HỒN (attack_cocoon_hatch — mid/long, ~16s CD)
	// Lobs 2 arcing 3D soul cocoons to left/right of player -> hatches after 1.8s into
	// 2 fast 6.0 HP zero-loot/zero-XP Soul Spiderlings (max 4 alive, self-immolate after 8s)!
	// =========================================================================
	private void triggerCocoonHatch() {
		startAction(ACTION_COCOON_HATCH);
		this.cocoonCooldown = CD_COCOON_HATCH;
		this.getNavigation().stop();
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.SPIDER_AMBIENT, this.getSoundSource(), 1.85f, 0.58f);
			sl.playSound(null, this.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), this.getSoundSource(), 1.60f, 0.85f);
		}
	}

	private void tickCocoonHatch(ServerLevel sl) {
		this.getNavigation().stop();
		LivingEntity target = this.getTarget();
		if (target != null && target.isAlive() && this.actionTimer <= COCOON_FIRE2_TICK) {
			faceTargetSmoothly(target, 16.0f);
		}

		if (this.actionTimer <= COCOON_FIRE2_TICK && this.actionTimer % 2 == 0) {
			Vec3 lantern = getLanternCoreOrigin().add(0.0, 0.55, 0.0);
			sl.sendParticles(ParticleTypes.SOUL, lantern.x, lantern.y, lantern.z, 3, 0.55, 0.45, 0.55, 0.04);
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, lantern.x, lantern.y, lantern.z, 4, 0.60, 0.45, 0.60, 0.04);
		}

		if (this.actionTimer == COCOON_FIRE1_TICK) {
			launchArcingCocoon(sl, target, -1.0);
		} else if (this.actionTimer == COCOON_FIRE2_TICK) {
			launchArcingCocoon(sl, target, 1.0);
		}

		if (this.actionTimer >= COCOON_TOTAL_TICKS) {
			finishAction(18);
		}
	}

	private void launchArcingCocoon(ServerLevel sl, @Nullable LivingEntity target, double sideSign) {
		Vec3 origin = getLanternCoreOrigin().add(0.0, 0.70, 0.0);
		Vec3 fwd = getForwardVec(this.getYRot());
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);

		Vec3 landTarget;
		if (target != null && target.isAlive()) {
			Vec3 toTgt = target.position().subtract(this.position());
			double d = Math.hypot(toTgt.x, toTgt.z);
			Vec3 latRight = d > 0.2 ? new Vec3(-toTgt.z / d, 0.0, toTgt.x / d) : right;
			landTarget = target.position().add(latRight.scale(sideSign * 3.1));
		} else {
			landTarget = this.position().add(fwd.scale(10.0)).add(right.scale(sideSign * 3.1));
		}

		double g = 0.045;
		double flightTicks = 22.0;
		double vx = (landTarget.x - origin.x) / flightTicks;
		double vz = (landTarget.z - origin.z) / flightTicks;
		double vy = (landTarget.y - origin.y + 0.5 * g * flightTicks * flightTicks) / flightTicks;
		vy = Mth.clamp(vy, 0.36, 0.82);

		SoulWebOrbEntity cocoon = new SoulWebOrbEntity(sl, this);
		cocoon.setPos(origin.x, origin.y, origin.z);
		cocoon.setDeltaMovement(vx, vy, vz);
		sl.addFreshEntity(cocoon);

		sl.sendParticles(ParticleTypes.SOUL, origin.x, origin.y, origin.z, 10, 0.50, 0.45, 0.50, 0.08);
		sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, origin.x, origin.y, origin.z, 12, 0.50, 0.45, 0.50, 0.09);
		sl.playSound(null, BlockPos.containing(origin), SoundEvents.BLAZE_SHOOT, this.getSoundSource(), 1.45f, 0.82f);
		sl.playSound(null, BlockPos.containing(origin), SoundEvents.SPIDER_AMBIENT, this.getSoundSource(), 1.50f, 1.05f);
	}

	public static int countLivingSoulSpiderlings(ServerLevel sl, Vec3 center) {
		AABB box = new AABB(center, center).inflate(32.0, 16.0, 32.0);
		return sl.getEntitiesOfClass(
			CaveSpider.class,
			box,
			sp -> sp.isAlive() && sp.getTags().contains(SOUL_SPIDERLING_TAG)
		).size();
	}

	public static void tryHatchSoulSpiderling(ServerLevel sl, @Nullable CatacombSoulWeaverEntity boss, Vec3 hatchPos) {
		Vec3 capCenter = boss != null ? boss.position() : hatchPos;
		if (countLivingSoulSpiderlings(sl, capCenter) >= MAX_LIVING_SPIDERLINGS) {
			return;
		}
		CaveSpider spider = EntityType.CAVE_SPIDER.create(sl);
		if (spider == null) {
			return;
		}
		spider.moveTo(hatchPos.x, hatchPos.y + 0.1, hatchPos.z, sl.random.nextFloat() * 360.0f, 0.0f);
		spider.addTag(SOUL_SPIDERLING_TAG);
		spider.setCanPickUpLoot(false);

		// Disable loot table & XP completely
		CompoundTag nbt = new CompoundTag();
		spider.addAdditionalSaveData(nbt);
		nbt.putString("DeathLootTable", BuiltInLootTables.EMPTY.location().toString());
		spider.readAdditionalSaveData(nbt);
		spider.skipDropExperience();

		// 6.0 HP glass-cannon fast soul spiderling
		AttributeInstance maxHp = spider.getAttribute(Attributes.MAX_HEALTH);
		if (maxHp != null) maxHp.setBaseValue(6.0);
		spider.setHealth(6.0f);

		AttributeInstance spd = spider.getAttribute(Attributes.MOVEMENT_SPEED);
		if (spd != null) spd.setBaseValue(0.42);

		AttributeInstance atk = spider.getAttribute(Attributes.ATTACK_DAMAGE);
		if (atk != null) atk.setBaseValue(4.0);

		AttributeInstance follow = spider.getAttribute(Attributes.FOLLOW_RANGE);
		if (follow != null) follow.setBaseValue(36.0);

		if (boss != null && boss.getTarget() != null && boss.getTarget().isAlive()) {
			spider.setTarget(boss.getTarget());
		}

		sl.addFreshEntity(spider);
		if (boss != null) {
			boss.activeSpiderlings.add(new TrackedSpiderling(spider.getUUID()));
		}
	}

	private void tickTrackedSpiderlings(ServerLevel sl) {
		if (this.activeSpiderlings.isEmpty()) {
			return;
		}
		LivingEntity bossTarget = this.getTarget();
		Iterator<TrackedSpiderling> it = this.activeSpiderlings.iterator();
		while (it.hasNext()) {
			TrackedSpiderling entry = it.next();
			Entity e = sl.getEntity(entry.uuid);
			if (!(e instanceof CaveSpider spider) || !spider.isAlive()) {
				it.remove();
				continue;
			}
			entry.ageTicks++;

			// Continuous cyan SOUL_FIRE_FLAME aura around every Soul Spiderling
			if (entry.ageTicks % 2 == 0) {
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, spider.getX(), spider.getY() + 0.30, spider.getZ(), 2, 0.24, 0.16, 0.24, 0.02);
			}
			if (spider.getTarget() == null && bossTarget != null && bossTarget.isAlive()) {
				spider.setTarget(bossTarget);
			}

			// Self-immolate and vanish cleanly after 8.0 seconds (160 ticks)
			if (entry.ageTicks >= SPIDERLING_LIFESPAN_TICKS) {
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, spider.getX(), spider.getY() + 0.35, spider.getZ(), 14, 0.35, 0.25, 0.35, 0.07);
				sl.sendParticles(ParticleTypes.SMOKE, spider.getX(), spider.getY() + 0.35, spider.getZ(), 8, 0.30, 0.22, 0.30, 0.04);
				sl.playSound(null, spider.blockPosition(), SoundEvents.FIRE_EXTINGUISH, this.getSoundSource(), 0.75f, 1.35f);
				spider.discard();
				it.remove();
			}
		}
	}

	// =========================================================================
	// SKILL 4: LỒNG ĐÈN HÚT HỒN (attack_lantern_siphon — range 3–9b, ~18s CD)
	// Rooted 2.8s channel (BEACON_AMBIENT low pitch + SOUL_ESCAPE): every 4 ticks pulls players
	// within 8.5b gently inward, deals chip siphon damage, streams SCULK_SOUL + SOUL into lantern,
	// and heals 1.75 HP/hit (capped at 5% max HP per cast)!
	// =========================================================================
	private void triggerLanternSiphon() {
		startAction(ACTION_LANTERN_SIPHON);
		this.siphonCooldown = CD_LANTERN_SIPHON;
		this.siphonHealedThisCast = 0.0f;
		this.getNavigation().stop();
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_AMBIENT, this.getSoundSource(), 1.95f, 0.56f);
			sl.playSound(null, this.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), this.getSoundSource(), 1.75f, 0.72f);
		}
	}

	private void tickLanternSiphon(ServerLevel sl) {
		this.getNavigation().stop();
		this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);

		LivingEntity target = this.getTarget();
		if (target != null && target.isAlive()) {
			faceTargetSmoothly(target, 6.0f);
		}

		Vec3 lantern = getLanternCoreOrigin().add(0.0, 0.75, 0.0);

		if (this.actionTimer == 30) {
			sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_AMBIENT, this.getSoundSource(), 1.95f, 0.56f);
		}
		if (this.actionTimer >= SIPHON_START_TICK && this.actionTimer <= SIPHON_END_TICK && this.actionTimer % 12 == 0) {
			sl.playSound(null, this.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), this.getSoundSource(), 1.65f, 0.74f);
		}

		// Swirling soul glow around the raised lantern throughout the 2.8s channel
		if (this.actionTimer >= SIPHON_START_TICK && this.actionTimer <= SIPHON_END_TICK && this.actionTimer % 2 == 0) {
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, lantern.x, lantern.y, lantern.z, 4, 0.85, 0.70, 0.85, 0.04);
		}

		// Every 4 ticks during the 2.8s channel: siphon all players within 8.5 blocks!
		if (this.actionTimer >= SIPHON_START_TICK && this.actionTimer <= SIPHON_END_TICK && this.actionTimer % 4 == 0) {
			float maxHealCap = this.getMaxHealth() * 0.05f; // <= 5% max HP per cast (21.5 HP)
			AABB siphonBox = new AABB(this.position(), this.position()).inflate(SIPHON_RADIUS, 5.0, SIPHON_RADIUS);

			List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, siphonBox, e -> {
				if (!e.isAlive() || e.isSpectator() || e == this) {
					return false;
				}
				if (e instanceof Player p) {
					return !p.isCreative() && e.position().distanceToSqr(this.position()) <= SIPHON_RADIUS * SIPHON_RADIUS;
				}
				return e == target && e.position().distanceToSqr(this.position()) <= SIPHON_RADIUS * SIPHON_RADIUS;
			});

			for (LivingEntity victim : victims) {
				// Gentle pull toward the Boss (escapable by sprinting past 8.5b!)
				Vec3 toBoss = this.position().subtract(victim.position());
				double dist = Math.hypot(toBoss.x, toBoss.z);
				if (dist > 2.1) {
					Vec3 pullDir = new Vec3(toBoss.x / dist, 0.0, toBoss.z / dist);
					Vec3 curVel = victim.getDeltaMovement();
					victim.setDeltaMovement(curVel.x + pullDir.x * 0.22, curVel.y, curVel.z + pullDir.z * 0.22);
					victim.hurtMarked = true;
				}

				// Reverse-flowing SCULK_SOUL + SOUL particle stream from player -> Boss's lantern!
				Vec3 vChest = victim.position().add(0.0, victim.getBbHeight() * 0.55, 0.0);
				Vec3 flowDir = lantern.subtract(vChest);
				double flowLen = flowDir.length();
				if (flowLen > 0.2) {
					Vec3 unitFlow = flowDir.scale(1.0 / flowLen);
					for (int i = 0; i < 5; i++) {
						double frac = i / 5.0 + this.random.nextDouble() * 0.14;
						double px = Mth.lerp(frac, vChest.x, lantern.x) + (this.random.nextDouble() - 0.5) * 0.25;
						double py = Mth.lerp(frac, vChest.y, lantern.y) + (this.random.nextDouble() - 0.5) * 0.25;
						double pz = Mth.lerp(frac, vChest.z, lantern.z) + (this.random.nextDouble() - 0.5) * 0.25;
						if (i % 2 == 0) {
							sl.sendParticles(ParticleTypes.SCULK_SOUL, px, py, pz, 0, unitFlow.x * 0.34, unitFlow.y * 0.34, unitFlow.z * 0.34, 1.0);
						} else {
							sl.sendParticles(ParticleTypes.SOUL, px, py, pz, 0, unitFlow.x * 0.32, unitFlow.y * 0.32, unitFlow.z * 0.32, 1.0);
						}
					}
				}

				// Small siphon chip damage + capped self-heal (1.75 HP/hit, max 5% HP/cast)
				victim.invulnerableTime = 0;
				if (victim.hurt(this.damageSources().indirectMagic(this, this), 2.5f)) {
					if (this.siphonHealedThisCast < maxHealCap) {
						float healAmt = Math.min(SIPHON_HEAL_PER_HIT, maxHealCap - this.siphonHealedThisCast);
						this.heal(healAmt);
						this.siphonHealedThisCast += healAmt;
					}
				}
			}
		}

		if (this.actionTimer >= SIPHON_TOTAL_TICKS) {
			finishAction(20);
		}
	}

	// =========================================================================
	// SOUL CATACOMBS BOSS ARENA LOCK & REWARD CHEST UNLOCK
	// =========================================================================
	private void tickCatacombsArena(ServerLevel sl) {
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
				sl.setBlock(bp, Blocks.DEEPSLATE_TILES.defaultBlockState(), 3);
			}
			for (BlockPos bp : this.gateOuterBlocks) {
				sl.setBlock(bp, Blocks.BARRIER.defaultBlockState(), 3);
			}
			for (ServerPlayer sp : challengers) {
				sp.displayClientMessage(Component.translatable("message.chroniclekeeps.soul_catacombs.arena_locked"), true);
			}
			sl.playSound(null, this.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, this.getSoundSource(), 1.6f, 0.55f);
		} else if (this.arenaLocked && challengers.isEmpty()) {
			this.emptyArenaTicks += 10;
			if (this.emptyArenaTicks >= 100) {
				this.arenaLocked = false;
				this.emptyArenaTicks = 0;
				openCatacombsGates(sl);
				this.setHealth(this.getMaxHealth());
				if (this.homePos != null) {
					this.moveTo(this.homePos.getX() + 0.5, this.homePos.getY(), this.homePos.getZ() + 0.5, this.getYRot(), 0.0f);
				}
			}
		} else {
			this.emptyArenaTicks = 0;
		}
	}

	private void openCatacombsGates(ServerLevel sl) {
		for (BlockPos bp : this.gateInnerBlocks) {
			if (sl.getBlockState(bp).is(Blocks.DEEPSLATE_TILES) || sl.getBlockState(bp).is(Blocks.BARRIER)) {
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
			// Clean up active floating snares & summoned soul spiderlings on Boss death
			this.activeSnares.clear();
			for (TrackedSpiderling entry : this.activeSpiderlings) {
				Entity e = sl.getEntity(entry.uuid);
				if (e instanceof CaveSpider spider && spider.isAlive()) {
					sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, spider.getX(), spider.getY() + 0.35, spider.getZ(), 10, 0.30, 0.25, 0.30, 0.05);
					spider.discard();
				}
			}
			this.activeSpiderlings.clear();

			Vec3 lantern = getLanternCoreOrigin();
			sl.sendParticles(ParticleTypes.SOUL, lantern.x, lantern.y, lantern.z, 36, 1.6, 1.2, 1.6, 0.09);
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, lantern.x, lantern.y, lantern.z, 32, 1.6, 1.2, 1.6, 0.08);
			if (this.arenaConfigured && !this.rewardUnlocked) {
				this.rewardUnlocked = true;
				this.arenaLocked = false;
				openCatacombsGates(sl);
				for (BlockPos seal : this.chestSealBlocks) {
					if (sl.getBlockState(seal).is(Blocks.BARRIER)) {
						sl.setBlock(seal, Blocks.AIR.defaultBlockState(), 3);
					}
				}
				AABB msgBox = getBossBarArenaBox() != null ? getBossBarArenaBox().inflate(12.0) : this.getBoundingBox().inflate(32.0);
				for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, msgBox)) {
					sp.displayClientMessage(Component.translatable("message.chroniclekeeps.soul_catacombs.arena_unlocked"), false);
				}
			}
		}
	}

	// =========================================================================
	// SOUND DESIGN
	// =========================================================================
	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.SPIDER_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.SPIDER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.SPIDER_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 0.58f;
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
					case ACTION_SOUL_TETHER_PULL -> state.setAndContinue(ANIM_SOUL_TETHER_PULL);
					case ACTION_BACKSTEP_SNARE -> state.setAndContinue(ANIM_BACKSTEP_SNARE);
					case ACTION_COCOON_HATCH -> state.setAndContinue(ANIM_COCOON_HATCH);
					case ACTION_LANTERN_SIPHON -> state.setAndContinue(ANIM_LANTERN_SIPHON);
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
		tag.putBoolean("CatacombArenaConfigured", this.arenaConfigured);
		tag.putBoolean("CatacombArenaLocked", this.arenaLocked);
		tag.putBoolean("CatacombRewardUnlocked", this.rewardUnlocked);
		if (this.homePos != null) tag.put("CatacombHome", NbtUtils.writeBlockPos(this.homePos));
		if (this.arenaMin != null) tag.put("CatacombMin", NbtUtils.writeBlockPos(this.arenaMin));
		if (this.arenaMax != null) tag.put("CatacombMax", NbtUtils.writeBlockPos(this.arenaMax));
		tag.put("CatacombGateInner", writePosList(this.gateInnerBlocks));
		tag.put("CatacombGateOuter", writePosList(this.gateOuterBlocks));
		tag.put("CatacombChestSeals", writePosList(this.chestSealBlocks));
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.arenaConfigured = tag.getBoolean("CatacombArenaConfigured");
		this.arenaLocked = tag.getBoolean("CatacombArenaLocked");
		this.rewardUnlocked = tag.getBoolean("CatacombRewardUnlocked");
		this.homePos = NbtUtils.readBlockPos(tag, "CatacombHome").orElse(null);
		this.arenaMin = NbtUtils.readBlockPos(tag, "CatacombMin").orElse(null);
		this.arenaMax = NbtUtils.readBlockPos(tag, "CatacombMax").orElse(null);
		readPosList(tag, "CatacombGateInner", this.gateInnerBlocks);
		readPosList(tag, "CatacombGateOuter", this.gateOuterBlocks);
		readPosList(tag, "CatacombChestSeals", this.chestSealBlocks);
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

	private static final class SoulSnareTrap {
		final Vec3 pos;
		int ageTicks = 0;

		SoulSnareTrap(Vec3 pos) {
			this.pos = pos;
		}
	}

	private static final class TrackedSpiderling {
		final UUID uuid;
		int ageTicks = 0;

		TrackedSpiderling(UUID uuid) {
			this.uuid = uuid;
		}
	}

	// =========================================================================
	// SINGLE-PHASE CATACOMB SPIDER BOSS AI (4 EXCLUSIVE SIGNATURE SKILLS)
	// =========================================================================
	private static final class SoulWeaverCombatGoal extends Goal {
		private final CatacombSoulWeaverEntity boss;
		private int repathTicks = 0;

		private SoulWeaverCombatGoal(CatacombSoulWeaverEntity boss) {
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

			if (this.boss.globalSkillLock <= 0) {
				// Skill 2: Evasive 5-6b Backstep + 4 Floating Soul-Silk Traps when player closes within <= 5b
				if (dist <= 5.0 && this.boss.backstepCooldown <= 0) {
					this.boss.triggerBackstepSnare();
					return;
				}
				// Skill 4: 2.8s Rooted Lantern Siphon (range 3–9b, ~18s CD)
				if (dist >= 3.0 && dist <= 9.0 && this.boss.siphonCooldown <= 0) {
					this.boss.triggerLanternSiphon();
					return;
				}
				// Skill 1: Soul-Chain Tether Pull + Heavy Pincer Crush (range 5–13b)
				if (dist >= 5.0 && dist <= 13.0 && hasLos && this.boss.tetherCooldown <= 0) {
					this.boss.triggerSoulTetherPull();
					return;
				}
				// Skill 3: Arcing Soul Cocoon Hatch (mid/long range, ~16s CD, safety cap < 4 spiderlings)
				if (dist >= 6.5 && dist <= 24.0 && hasLos && this.boss.cocoonCooldown <= 0
					&& this.boss.level() instanceof ServerLevel sl
					&& countLivingSoulSpiderlings(sl, this.boss.position()) < MAX_LIVING_SPIDERLINGS) {
					this.boss.triggerCocoonHatch();
					return;
				}
			}

			// Basic spider contact bite if player hugs point-blank while Backstep & Siphon are on cooldown
			if (dist <= 3.3 && this.boss.contactBiteCooldown <= 0) {
				this.boss.contactBiteCooldown = 28;
				this.boss.doHurtTarget(target);
			}

			if (--this.repathTicks <= 0) {
				this.repathTicks = dist > 9.0 ? 8 : 4;
				double moveSpeed = dist > 7.5 ? 1.24 : 1.05;
				this.boss.getNavigation().moveTo(target, moveSpeed);
			}
		}
	}
}

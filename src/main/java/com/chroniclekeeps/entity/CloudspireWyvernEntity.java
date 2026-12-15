package com.chroniclekeeps.entity;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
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
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootTable;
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
import java.util.List;

/**
 * Sovereign Boss of {@code chroniclekeeps:sky_citadel} — <b>Cự Long Bạch Vân</b>
 * ({@code chroniclekeeps:cloudspire_wyvern}).
 * <ul>
 *   <li>Low-to-mid hovering aerial dragon AI with live vertical ceiling/floor raycasting so the
 *       {@code 1.6x}-scaled ({@code 2.8f x 3.8f}) Wyvern always holds {@code >= 2.0b} roof clearance.</li>
 *   <li>Single authoritative GeckoLib 4 {@link AnimationController} ({@code transitionTickTime = 1})
 *       with {@code DATA_ACTION_NONCE} reset ensuring instant, zero-stall combat clip transitions.</li>
 *   <li>4 Pure-Physical 3D Combat Skills — ZERO floor magic circles, ZERO block destruction, strict Client/Server split:
 *     <ol>
 *       <li><b>Liên Trảm Phong Dực</b> ({@code attack_wing_rend}, 0–6b, CD 3.5s): Dual cross-wing + claw slash + 2 curved 3D wind-crystal arcs ({@code 13.0} dmg + KB).</li>
 *       <li><b>Hơi Thở Thiên Lôi</b> ({@code attack_tempest_breath}, 6–26b, CD 10.5s): {@code 0.90s} storm-orb charge -> {@code 2.00s} {@code 28.0b} tracking volumetric 3D tempest beam ({@code 2.8°/tick}).</li>
 *       <li><b>Bão Vũ Lông Pha Lê</b> ({@code attack_feather_barrage}, 6–22b, CD 7.5s): Wide-wing spread -> fan of 8 gently-homing 3D {@link SkyFeatherShardEntity} darts ({@code 10.0} hit + {@code 0.70s} crackling embed shatter).</li>
 *       <li><b>Thiên Long Phá Không</b> ({@code attack_sky_dive}, 8–24b, CD 12.0s): Ceiling-safe {@code +4.5b} soar -> supersonic dive -> {@code 5.5b} 3D crystal-gale shockwave slam ({@code 18.0} dmg + camera shake).</li>
 *     </ol>
 *   </li>
 * </ul>
 */
public class CloudspireWyvernEntity extends BaseDungeonBossEntity implements GeoEntity {
	public static final ResourceKey<LootTable> SKY_CITADEL_REWARD_LOOT = ResourceKey.create(
		Registries.LOOT_TABLE,
		ChronicleKeepsMod.id("chests/sky_citadel_reward")
	);

	private static final EntityDataAccessor<Integer> DATA_ACTION_STATE =
		SynchedEntityData.defineId(CloudspireWyvernEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_TICK =
		SynchedEntityData.defineId(CloudspireWyvernEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_NONCE =
		SynchedEntityData.defineId(CloudspireWyvernEntity.class, EntityDataSerializers.INT);

	public static final int ACTION_NONE            = 0;
	public static final int ACTION_WING_REND       = 1;
	public static final int ACTION_TEMPEST_BREATH  = 2;
	public static final int ACTION_FEATHER_BARRAGE = 3;
	public static final int ACTION_SKY_DIVE        = 4;

	// Skill animation timings (1:1 aligned with cloudspire_wyvern.animation.json)
	private static final int WING_REND_HIT1_TICK      = 8;  // 0.40s right wing + claw cleave
	private static final int WING_REND_HIT2_TICK      = 17; // 0.85s left wing reverse cleave
	private static final int WING_REND_TOTAL_TICKS    = 26; // 1.30s
	private static final int BREATH_CHARGE_TICKS      = 18; // 0.90s charge -> fire 28b beam
	private static final int BREATH_FIRE_TICKS        = 40; // 2.00s active tracking breath
	private static final int BREATH_TOTAL_TICKS       = 66; // 3.30s total incl. recovery
	private static final int FEATHER_LAUNCH_TICK      = 10; // 0.50s wing tremble -> launch 8 shards
	private static final int FEATHER_TOTAL_TICKS      = 25; // 1.25s
	private static final int DIVE_LAUNCH_TICK         = 13; // 0.65s soar & wing tuck -> plunge!
	private static final int DIVE_IMPACT_MAX_TICK     = 23; // 1.15s slam cap
	private static final int DIVE_TOTAL_TICKS         = 35; // 1.75s

	// Skill Cooldowns (exact specification)
	private static final int CD_WING_REND_TICKS       = 70;  // 3.5s
	private static final int CD_TEMPEST_BREATH_TICKS  = 210; // 10.5s
	private static final int CD_FEATHER_BARRAGE_TICKS = 150; // 7.5s
	private static final int CD_SKY_DIVE_TICKS        = 240; // 12.0s

	private static final BlockParticleOption CRYSTAL_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState());
	private static final BlockParticleOption QUARTZ_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.QUARTZ_BLOCK.defaultBlockState());

	// GeckoLib 4 Animations (100% clip-name parity with cloudspire_wyvern.animation.json)
	private static final RawAnimation ANIM_IDLE            = RawAnimation.begin().thenLoop("animation.cloudspire_wyvern.idle");
	private static final RawAnimation ANIM_FLY             = RawAnimation.begin().thenLoop("animation.cloudspire_wyvern.fly");
	private static final RawAnimation ANIM_WING_REND       = RawAnimation.begin().thenPlayAndHold("animation.cloudspire_wyvern.attack_wing_rend");
	private static final RawAnimation ANIM_TEMPEST_BREATH  = RawAnimation.begin().thenPlayAndHold("animation.cloudspire_wyvern.attack_tempest_breath");
	private static final RawAnimation ANIM_FEATHER_BARRAGE = RawAnimation.begin().thenPlayAndHold("animation.cloudspire_wyvern.attack_feather_barrage");
	private static final RawAnimation ANIM_SKY_DIVE        = RawAnimation.begin().thenPlayAndHold("animation.cloudspire_wyvern.attack_sky_dive");
	private static final RawAnimation ANIM_DEATH           = RawAnimation.begin().thenPlayAndHold("animation.cloudspire_wyvern.death");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private int clientLastActionNonce = -1;

	// Combat state & cooldowns
	private int actionTimer = 0;
	private int globalSkillLock = 0;
	private int wingRendCooldown = 0;
	private int breathCooldown = 100;
	private int featherCooldown = 60;
	private int skyDiveCooldown = 140;

	private float lockedBreathYaw = 0.0f;
	private float lockedBreathPitch = 10.0f;
	private double diveSoarTargetY = 0.0;
	@Nullable
	private Vec3 diveTargetPos = null;
	private boolean diveImpacted = false;

	// Sky Citadel Boss Hall Arena Lock metadata
	private boolean arenaConfigured = false;
	private boolean arenaLocked = false;
	private boolean rewardUnlocked = false;
	@Nullable
	private BlockPos homePos = null;
	@Nullable
	private BlockPos arenaMin = null;
	@Nullable
	private BlockPos arenaMax = null;
	@Nullable
	private BlockPos rewardChestPos = null;
	private Direction rewardChestFacing = Direction.NORTH;
	private final List<BlockPos> gateInnerBlocks = new ArrayList<>();
	private final List<BlockPos> gateOuterBlocks = new ArrayList<>();
	private final List<BlockPos> chestSealBlocks = new ArrayList<>();

	public CloudspireWyvernEntity(EntityType<? extends Monster> entityType, Level level) {
		super(
			entityType,
			level,
			Component.translatable("bossbar.chroniclekeeps.cloudspire_wyvern"),
			BossEvent.BossBarColor.BLUE,
			BossEvent.BossBarOverlay.NOTCHED_10,
			false
		);
		this.xpReward = 480;
		this.setNoGravity(true);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 460.0)
			.add(Attributes.ARMOR, 13.0)
			.add(Attributes.ARMOR_TOUGHNESS, 4.5)
			.add(Attributes.ATTACK_DAMAGE, 13.0)
			.add(Attributes.ATTACK_KNOCKBACK, 1.60)
			.add(Attributes.MOVEMENT_SPEED, 0.34)
			.add(Attributes.FLYING_SPEED, 0.45)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.95)
			.add(Attributes.FOLLOW_RANGE, 52.0)
			.add(Attributes.STEP_HEIGHT, 2.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ACTION_STATE, ACTION_NONE);
		builder.define(DATA_ACTION_TICK, 0);
		builder.define(DATA_ACTION_NONCE, 0);
	}

	@Override
	protected double getBossBarEnterRange() { return 30.0; }

	@Override
	protected double getBossBarExitRange() { return 38.0; }

	@Override
	public int getMaxHeadYRot() { return 45; }

	@Override
	public int getMaxHeadXRot() { return 25; }

	@Override
	public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
	}

	@Override
	public boolean isInvulnerableTo(DamageSource source) {
		if (source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.LIGHTNING_BOLT)) {
			return true;
		}
		return super.isInvulnerableTo(source);
	}

	public int getActionState() {
		return this.entityData.get(DATA_ACTION_STATE);
	}

	public int getActionTick() {
		return this.entityData.get(DATA_ACTION_TICK);
	}

	public int getActionNonce() {
		return this.entityData.get(DATA_ACTION_NONCE);
	}

	/** Live dynamic dragon-mouth origin for Skill 2 (Tempest Breath) at 3.2x colossal scale. */
	public Vec3 getTempestMouthPos(float yawDeg) {
		Vec3 fwd = Vec3.directionFromRotation(0.0f, yawDeg).normalize();
		return this.position()
			.add(0.0, 6.80, 0.0)
			.add(fwd.scale(4.60));
	}

	/** Live world position of the floating Storm Pearl in front-right of the dragon's chest at 3.2x scale. */
	public Vec3 getStormPearlPos(float yawDeg) {
		Vec3 fwd = Vec3.directionFromRotation(0.0f, yawDeg).normalize();
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
		return this.position()
			.add(0.0, 4.35, 0.0)
			.add(fwd.scale(4.80))
			.add(right.scale(-1.65));
	}

	/** Live approximate undulating tail position behind the colossal 3.2x Eastern Dragon. */
	public Vec3 getTailTrailPos(float yawDeg) {
		Vec3 fwd = Vec3.directionFromRotation(0.0f, yawDeg).normalize();
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
		double sway = Math.sin(this.tickCount * 0.28) * 1.9;
		return this.position()
			.add(0.0, 3.20 + Math.cos(this.tickCount * 0.24) * 0.85, 0.0)
			.add(fwd.scale(-6.60))
			.add(right.scale(sway));
	}

	/** Hard-locks Wyvern body, root, and head orientation to live tracking Tempest Breath every tick. */
	public void forceSyncTempestBreathAim(float yawDeg, float pitchDeg) {
		this.lockedBreathYaw = yawDeg;
		this.lockedBreathPitch = pitchDeg;
		this.setYRot(yawDeg);
		this.setYBodyRot(yawDeg);
		this.setYHeadRot(yawDeg);
		Vec3 eye = this.getEyePosition();
		Vec3 dir = Vec3.directionFromRotation(pitchDeg, yawDeg);
		this.getLookControl().setLookAt(
			eye.x + dir.x * 16.0,
			eye.y + dir.y * 16.0,
			eye.z + dir.z * 16.0,
			180.0f,
			90.0f
		);
	}

	@Override
	public void tick() {
		super.tick();
		if (!this.level().isClientSide && this.isAlive() && this.getActionState() == ACTION_TEMPEST_BREATH) {
			this.setYRot(this.lockedBreathYaw);
			this.setYBodyRot(this.lockedBreathYaw);
			this.setYHeadRot(this.lockedBreathYaw);
		}
	}

	public void configureSkyCitadelArena(
		BlockPos home,
		BlockPos min,
		BlockPos max,
		List<BlockPos> gateInner,
		List<BlockPos> gateOuter,
		List<BlockPos> chestSeals,
		BlockPos rewardPos,
		Direction rewardFacing
	) {
		this.arenaConfigured = true;
		this.homePos = home.immutable();
		this.arenaMin = min.immutable();
		this.arenaMax = max.immutable();
		this.gateInnerBlocks.clear();
		for (BlockPos p : gateInner) this.gateInnerBlocks.add(p.immutable());
		this.gateOuterBlocks.clear();
		for (BlockPos p : gateOuter) this.gateOuterBlocks.add(p.immutable());
		this.chestSealBlocks.clear();
		for (BlockPos p : chestSeals) this.chestSealBlocks.add(p.immutable());
		this.rewardChestPos = rewardPos.immutable();
		this.rewardChestFacing = rewardFacing.getAxis().isHorizontal() ? rewardFacing : Direction.NORTH;
		this.setPersistenceRequired();
	}

	@Override
	@Nullable
	protected AABB getBossBarArenaBox() {
		if (!this.arenaConfigured || this.arenaMin == null || this.arenaMax == null) {
			return null;
		}
		return new AABB(
			this.arenaMin.getX(), this.arenaMin.getY(), this.arenaMin.getZ(),
			this.arenaMax.getX() + 1.0, this.arenaMax.getY() + 1.0, this.arenaMax.getZ() + 1.0
		);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new WyvernCombatGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 18.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(
			this, Player.class, 10, true, false,
			e -> e instanceof Player p && isValidCombatPlayer(p)
		));
	}

	private boolean isValidCombatPlayer(@Nullable LivingEntity e) {
		if (!(e instanceof Player p)) {
			return false;
		}
		return p.isAlive() && !p.isCreative() && !p.isSpectator();
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return false;
	}

	// =========================================================================
	// CEILING-SAFE LOW-TO-MID HOVERING FLIGHT (ALWAYS >= 2.0b BELOW SKY CITADEL ROOF!)
	// =========================================================================
	private double sampleFloorY(ServerLevel sl, double x, double refY, double z) {
		Vec3 from = new Vec3(x, refY + 2.0, z);
		Vec3 to = new Vec3(x, refY - 24.0, z);
		BlockHitResult hit = sl.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		if (hit.getType() != HitResult.Type.MISS) {
			return hit.getLocation().y;
		}
		return this.arenaMin != null ? this.arenaMin.getY() : refY - 2.0;
	}

	private double sampleCeilingY(ServerLevel sl, double x, double refY, double z) {
		Vec3 from = new Vec3(x, refY + 1.5, z);
		Vec3 to = new Vec3(x, refY + 26.0, z);
		BlockHitResult hit = sl.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		if (hit.getType() != HitResult.Type.MISS) {
			return hit.getLocation().y;
		}
		return this.arenaMax != null ? this.arenaMax.getY() : refY + 24.0;
	}

	/**
	 * Computes a safe flying Y coordinate keeping {@code >= minCeilingClearance} blocks between
	 * the top of the Wyvern's hitbox ({@code height = 3.8b}) and any roof/ceiling block above!
	 */
	private double clampFlightY(ServerLevel sl, double x, double desiredY, double z, double minCeilingClearance) {
		double floorY = sampleFloorY(sl, x, this.getY(), z);
		double ceilingY = sampleCeilingY(sl, x, this.getY(), z);
		double minSafeY = floorY + 1.2;
		double maxSafeY = ceilingY - (this.getBbHeight() + minCeilingClearance);
		if (maxSafeY < minSafeY) {
			return floorY + 0.8;
		}
		return Mth.clamp(desiredY, minSafeY, maxSafeY);
	}

	private void steerHoverVelocity(ServerLevel sl, double targetX, double targetY, double targetZ, double horizSpeed, double vertSpeed) {
		double safeY = clampFlightY(sl, this.getX(), targetY, this.getZ(), 2.0);
		double dx = targetX - this.getX();
		double dy = safeY - this.getY();
		double dz = targetZ - this.getZ();
		double distXZ = Math.sqrt(dx * dx + dz * dz);

		double vx = 0.0, vz = 0.0;
		if (distXZ > 0.35 && horizSpeed > 1.0E-4) {
			double scale = Math.min(horizSpeed, distXZ * 0.25);
			vx = (dx / distXZ) * scale;
			vz = (dz / distXZ) * scale;
		}
		double vy = Mth.clamp(dy * 0.18, -vertSpeed, vertSpeed);

		Vec3 cur = this.getDeltaMovement();
		this.setDeltaMovement(
			Mth.lerp(0.28, cur.x, vx),
			Mth.lerp(0.32, cur.y, vy),
			Mth.lerp(0.28, cur.z, vz)
		);
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}

		this.setNoGravity(this.isAlive());
		if (this.globalSkillLock > 0) this.globalSkillLock--;
		if (this.wingRendCooldown > 0) this.wingRendCooldown--;
		if (this.breathCooldown > 0) this.breathCooldown--;
		if (this.featherCooldown > 0) this.featherCooldown--;
		if (this.skyDiveCooldown > 0) this.skyDiveCooldown--;

		if (this.arenaConfigured) {
			tickCitadelArena(sl);
		} else if (this.getTarget() == null && this.tickCount % 40 == 0 && this.getHealth() < this.getMaxHealth()) {
			this.heal(3.0f);
		}

		// Ambient Eastern Cloud Dragon flight trail: CLOUD + END_ROD along undulating tail, ELECTRIC_SPARK around Storm Pearl!
		if (this.isAlive()) {
			if (this.tickCount % 3 == 0) {
				Vec3 tailPos = getTailTrailPos(this.getYRot());
				sl.sendParticles(ParticleTypes.CLOUD, tailPos.x, tailPos.y, tailPos.z, 2, 0.55, 0.45, 0.55, 0.02);
				sl.sendParticles(ParticleTypes.END_ROD, tailPos.x, tailPos.y + 0.25, tailPos.z, 1, 0.45, 0.40, 0.45, 0.02);
			}
			if (this.tickCount % 4 == 0) {
				Vec3 pearlPos = getStormPearlPos(this.getYRot());
				sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, pearlPos.x, pearlPos.y, pearlPos.z, 2, 0.45, 0.45, 0.45, 0.12);
			}
		}

		// Gentle idle hovering buoyancy when idle / no target (elevated for 3.2x colossal scale!)
		int act = this.getActionState();
		if (act == ACTION_NONE && this.getTarget() == null) {
			double floorY = sampleFloorY(sl, this.getX(), this.getY(), this.getZ());
			double hoverY = floorY + 3.0 + Math.sin(this.tickCount * 0.08) * 0.55;
			if (this.homePos != null && this.distanceToSqr(this.homePos.getX() + 0.5, hoverY, this.homePos.getZ() + 0.5) > 16.0) {
				steerHoverVelocity(sl, this.homePos.getX() + 0.5, hoverY, this.homePos.getZ() + 0.5, 0.36, 0.18);
			} else {
				steerHoverVelocity(sl, this.getX(), hoverY, this.getZ(), 0.0, 0.16);
			}
		}

		if (act != ACTION_NONE) {
			this.actionTimer++;
			this.entityData.set(DATA_ACTION_TICK, this.actionTimer);
			tickActiveSkill(sl, act, this.actionTimer);
		}
	}

	private void startAction(int action) {
		this.entityData.set(DATA_ACTION_STATE, action);
		this.entityData.set(DATA_ACTION_TICK, 0);
		this.entityData.set(DATA_ACTION_NONCE, this.getActionNonce() + 1);
		this.actionTimer = 0;
		this.getNavigation().stop();

		LivingEntity target = this.getTarget();
		if (target != null && target.isAlive()) {
			faceEntitySmooth(target, action == ACTION_TEMPEST_BREATH ? 28.0f : 55.0f);
		}
		this.lockedBreathYaw = this.getYRot();
		if (target != null && target.isAlive()) {
			Vec3 mouth = getTempestMouthPos(this.lockedBreathYaw);
			Vec3 tgtChest = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
			Vec3 d = tgtChest.subtract(mouth);
			this.lockedBreathPitch = Mth.clamp(
				(float) (Mth.atan2(-d.y, Math.max(1.5, Math.hypot(d.x, d.z))) * Mth.RAD_TO_DEG),
				-40.0f, 52.0f
			);
		} else {
			this.lockedBreathPitch = 10.0f;
		}

		if (this.level() instanceof ServerLevel sl) {
			switch (action) {
				case ACTION_WING_REND -> {
					sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, this.getSoundSource(), 1.45f, 1.18f);
				}
				case ACTION_TEMPEST_BREATH -> {
					sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_ACTIVATE, this.getSoundSource(), 1.55f, 1.45f);
					sl.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, this.getSoundSource(), 1.15f, 1.35f);
					TempestBreathBeamEntity.spawnTracking(
						sl, this, this.lockedBreathYaw, this.lockedBreathPitch,
						BREATH_CHARGE_TICKS - 1, BREATH_FIRE_TICKS
					);
				}
				case ACTION_FEATHER_BARRAGE -> {
					sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, this.getSoundSource(), 1.60f, 1.35f);
					sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, this.getSoundSource(), 1.45f, 1.42f);
				}
				case ACTION_SKY_DIVE -> {
					this.diveImpacted = false;
					this.diveTargetPos = target != null ? target.position() : this.position().add(Vec3.directionFromRotation(0.0f, this.getYRot()).scale(10.0));
					double ceilingY = sampleCeilingY(sl, this.getX(), this.getY(), this.getZ());
					double maxSoarY = ceilingY - (this.getBbHeight() + 2.5);
					this.diveSoarTargetY = Math.min(this.getY() + 6.5, maxSoarY);
					sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, this.getSoundSource(), 1.75f, 1.05f);
					sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, this.getSoundSource(), 1.75f, 0.90f);
				}
				default -> {}
			}
		}
	}

	private void finishAction(int recoveryLockTicks) {
		this.entityData.set(DATA_ACTION_STATE, ACTION_NONE);
		this.entityData.set(DATA_ACTION_TICK, 0);
		this.actionTimer = 0;
		this.globalSkillLock = Math.max(this.globalSkillLock, recoveryLockTicks);
	}

	private void tickActiveSkill(ServerLevel sl, int act, int tick) {
		LivingEntity target = this.getTarget();
		switch (act) {
			case ACTION_WING_REND -> tickWingRend(sl, target, tick);
			case ACTION_TEMPEST_BREATH -> tickTempestBreath(sl, tick);
			case ACTION_FEATHER_BARRAGE -> tickFeatherBarrage(sl, target, tick);
			case ACTION_SKY_DIVE -> tickSkyDive(sl, target, tick);
			default -> finishAction(6);
		}
	}

	// =========================================================================
	// SKILL 1: LONG TRẢO & QUẤT ĐUÔI BÃO TỐ (COLOSSAL SWEEP_ATTACK + GUST 1.21.1!)
	// =========================================================================
	private void tickWingRend(ServerLevel sl, @Nullable LivingEntity target, int tick) {
		double hoverY = sampleFloorY(sl, this.getX(), this.getY(), this.getZ()) + 2.6;
		if (target != null && target.isAlive()) {
			if (tick < WING_REND_HIT1_TICK || (tick > WING_REND_HIT1_TICK + 2 && tick < WING_REND_HIT2_TICK)) {
				faceEntitySmooth(target, 28.0f);
			}
			steerHoverVelocity(sl, target.getX(), hoverY, target.getZ(), 0.28, 0.18);
		} else {
			steerHoverVelocity(sl, this.getX(), hoverY, this.getZ(), 0.0, 0.16);
		}

		if (tick == WING_REND_HIT1_TICK) {
			executeWingSlashHit(sl, 18.0f);
		} else if (tick == WING_REND_HIT2_TICK) {
			executeWingSlashHit(sl, -18.0f);
		}

		if (tick >= WING_REND_TOTAL_TICKS) {
			finishAction(8);
		}
	}

	private void executeWingSlashHit(ServerLevel sl, float rollDeg) {
		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
		Vec3 arcOrigin = this.position().add(0.0, 3.40, 0.0).add(fwd.scale(2.40));
		sl.addFreshEntity(CloudspireVfxEntity.createWindSlash(
			sl, arcOrigin, this.getYRot(), 0.0f, rollDeg, 10.8f, 10
		));

		sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 2.0f, 0.80f);
		sl.playSound(null, this.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), this.getSoundSource(), 1.85f, 1.05f);
		sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, this.getSoundSource(), 1.35f, 1.30f);

		// Vanilla 1.21.1 SWEEP_ATTACK arc interleaved with Breeze GUST wind-bursts & CLOUD/END_ROD!
		float yawRad = this.getYRot() * Mth.DEG_TO_RAD;
		for (int i = -6; i <= 6; i++) {
			float ang = yawRad + (i * 12.0f) * Mth.DEG_TO_RAD;
			double radDist = 7.4 + (Math.abs(i) % 2) * 1.4;
			double sx = this.getX() - Math.sin(ang) * radDist;
			double sz = this.getZ() + Math.cos(ang) * radDist;
			double sy = this.getY() + 2.6 + (rollDeg > 0 ? i * 0.14 : -i * 0.14);
			sl.sendParticles(ParticleTypes.SWEEP_ATTACK, sx, sy, sz, 1, 0.0, 0.0, 0.0, 0.0);
			if (i % 2 == 0) {
				sl.sendParticles(ParticleTypes.GUST, sx, sy, sz, 1, 0.25, 0.20, 0.25, 0.06);
			}
			sl.sendParticles(ParticleTypes.CLOUD, sx, sy, sz, 2, 0.35, 0.25, 0.35, 0.14);
			sl.sendParticles(ParticleTypes.END_ROD, sx, sy + 0.15, sz, 2, 0.24, 0.24, 0.24, 0.18);
		}

		double reach = 10.5;
		double halfArcCos = Math.cos(74.0 * Mth.DEG_TO_RAD); // 148° wide colossal claw & tail sweep
		AABB box = this.getBoundingBox().inflate(reach, 4.0, reach);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			e != this && e.isAlive() && !e.isSpectator() && !(e instanceof CloudspireWyvernEntity)
		);
		for (LivingEntity victim : victims) {
			Vec3 toV = victim.position().subtract(this.position());
			Vec3 flat = new Vec3(toV.x, 0.0, toV.z);
			double dist = flat.length();
			if (dist > reach + 0.5) continue;
			if (dist > 1.2 && flat.normalize().dot(fwd) < halfArcCos) continue;
			victim.invulnerableTime = 0;
			if (victim.hurt(this.damageSources().mobAttack(this), 14.0f)) {
				Vec3 push = dist > 1.0E-4 ? flat.normalize() : fwd;
				victim.setDeltaMovement(victim.getDeltaMovement().add(push.x * 1.35, 0.42, push.z * 1.35));
				victim.hurtMarked = true;
				sl.sendParticles(ParticleTypes.SWEEP_ATTACK, victim.getX(), victim.getY() + 1.2, victim.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
				sl.sendParticles(ParticleTypes.GUST, victim.getX(), victim.getY() + 1.1, victim.getZ(), 1, 0.15, 0.15, 0.15, 0.05);
				sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, victim.getX(), victim.getY() + 1.1, victim.getZ(), 12, 0.32, 0.36, 0.32, 0.24);
			}
		}
	}

	// =========================================================================
	// SKILL 2: HƠI THỞ LÔI PHONG (0.90s CHARGE + 2.00s 34b SONIC_BOOM + SOUL_FIRE BEAM!)
	// =========================================================================
	private void tickTempestBreath(ServerLevel sl, int tick) {
		double hoverY = sampleFloorY(sl, this.getX(), this.getY(), this.getZ()) + 3.4;
		steerHoverVelocity(sl, this.getX(), hoverY, this.getZ(), 0.0, 0.16);
		this.setYRot(this.lockedBreathYaw);
		this.setYBodyRot(this.lockedBreathYaw);
		this.setYHeadRot(this.lockedBreathYaw);

		if (tick >= BREATH_TOTAL_TICKS) {
			finishAction(12);
		}
	}

	// =========================================================================
	// SKILL 3: MƯA MŨI PHA LÊ SẤM (STORM PEARL CHARGE -> 8 HOMING CRYSTAL SHARDS!)
	// =========================================================================
	private void tickFeatherBarrage(ServerLevel sl, @Nullable LivingEntity target, int tick) {
		double hoverY = sampleFloorY(sl, this.getX(), this.getY(), this.getZ()) + 3.8;
		steerHoverVelocity(sl, this.getX(), hoverY, this.getZ(), 0.0, 0.18);

		if (tick < FEATHER_LAUNCH_TICK) {
			if (target != null && target.isAlive()) {
				faceEntitySmooth(target, 30.0f);
			}
			if (tick % 2 == 0) {
				Vec3 pearl = getStormPearlPos(this.getYRot());
				sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, pearl.x, pearl.y, pearl.z, 8, 0.85, 0.85, 0.85, 0.22);
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pearl.x, pearl.y, pearl.z, 4, 0.65, 0.65, 0.65, 0.08);
				sl.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 4.4, this.getZ(), 4, 2.2, 0.8, 2.2, 0.08);
			}
			return;
		}

		if (tick == FEATHER_LAUNCH_TICK) {
			sl.playSound(null, this.blockPosition(), SoundEvents.BREEZE_SHOOT, this.getSoundSource(), 2.0f, 1.15f);
			sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, this.getSoundSource(), 1.70f, 1.38f);
			sl.playSound(null, this.blockPosition(), SoundEvents.TRIDENT_THROW.value(), this.getSoundSource(), 1.55f, 1.24f);

			Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
			Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
			Vec3 pearl = getStormPearlPos(this.getYRot());
			sl.sendParticles(ParticleTypes.GUST, pearl.x, pearl.y, pearl.z, 2, 0.4, 0.4, 0.4, 0.08);
			sl.sendParticles(ParticleTypes.FLASH, pearl.x, pearl.y, pearl.z, 1, 0.0, 0.0, 0.0, 0.0);

			Vec3 aimPoint = (target != null && target.isAlive())
				? target.position().add(0.0, target.getBbHeight() * 0.52, 0.0)
				: this.position().add(0.0, 2.6, 0.0).add(fwd.scale(18.0));

			// 8 fan-spread 3D crystal storm darts fanning out from colossal dragon's mane & Storm Pearl!
			float[] fanYawDeg = {-32.0f, -21.0f, -11.0f, -4.0f, 4.0f, 11.0f, 21.0f, 32.0f};
			double[] sideLat  = {-5.2, -4.0, -2.8, -1.6, 1.6, 2.8, 4.0, 5.2};
			double[] sideElev = {7.2, 6.5, 5.9, 5.3, 5.3, 5.9, 6.5, 7.2};

			for (int i = 0; i < 8; i++) {
				Vec3 spawn = this.position()
					.add(0.0, sideElev[i], 0.0)
					.add(right.scale(sideLat[i]))
					.add(fwd.scale(2.6));
				Vec3 baseDir = aimPoint.subtract(spawn);
				if (baseDir.lengthSqr() < 1.0E-4) baseDir = fwd;
				else baseDir = baseDir.normalize();

				// Rotate horizontally by fan spread angle so they fan dramatically then curve softly inward!
				double rad = fanYawDeg[i] * Mth.DEG_TO_RAD;
				double cos = Math.cos(rad), sin = Math.sin(rad);
				Vec3 dir = new Vec3(
					baseDir.x * cos - baseDir.z * sin,
					baseDir.y + (i % 2 == 0 ? 0.05 : -0.02),
					baseDir.x * sin + baseDir.z * cos
				).normalize();

				sl.addFreshEntity(new SkyFeatherShardEntity(sl, this, target, spawn, dir));
				sl.sendParticles(ParticleTypes.END_ROD, spawn.x, spawn.y, spawn.z, 3, 0.20, 0.20, 0.20, 0.14);
			}
		}

		if (tick >= FEATHER_TOTAL_TICKS) {
			finishAction(10);
		}
	}

	// =========================================================================
	// SKILL 4: THIÊN LONG PHÁ KHÔNG (CEILING-SAFE +4.5b SOAR -> SUPERSONIC DIVE -> 5.5b 3D SHOCKWAVE!)
	// =========================================================================
	private void tickSkyDive(ServerLevel sl, @Nullable LivingEntity target, int tick) {
		if (tick < DIVE_LAUNCH_TICK) {
			// 0.65s soar upward (+4.5b, strictly <= ceilingY - 2.5!) while trident crackles with lightning!
			if (target != null && target.isAlive()) {
				faceEntitySmooth(target, 35.0f);
				this.diveTargetPos = target.position();
			}
			double safeSoarY = clampFlightY(sl, this.getX(), this.diveSoarTargetY, this.getZ(), 2.5);
			double vy = Mth.clamp((safeSoarY - this.getY()) * 0.35, -0.25, 0.68);
			this.setDeltaMovement(this.getDeltaMovement().x * 0.5, vy, this.getDeltaMovement().z * 0.5);

			// Tail lightning trident crackle telegraph!
			Vec3 back = Vec3.directionFromRotation(0.0f, this.getYRot()).scale(-2.6);
			Vec3 tailPos = this.position().add(back.x, 2.2, back.z);
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, tailPos.x, tailPos.y, tailPos.z, 5, 0.45, 0.45, 0.45, 0.24);
			if (tick % 3 == 0) {
				sl.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 1.0, this.getZ(), 4, 1.6, 0.35, 1.6, 0.08);
			}
			return;
		}

		if (tick == DIVE_LAUNCH_TICK) {
			if (target != null && target.isAlive()) {
				this.diveTargetPos = target.position();
				faceEntitySmooth(target, 90.0f);
			}
			sl.playSound(null, this.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_3.value(), this.getSoundSource(), 1.85f, 1.15f);
			sl.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, this.getSoundSource(), 1.45f, 1.45f);
		}

		if (!this.diveImpacted && tick >= DIVE_LAUNCH_TICK && tick <= DIVE_IMPACT_MAX_TICK) {
			Vec3 dest = this.diveTargetPos != null
				? this.diveTargetPos
				: this.position().add(Vec3.directionFromRotation(20.0f, this.getYRot()).scale(8.0));

			// Clamp destination cleanly inside Sky Citadel arena if configured
			if (this.arenaConfigured && this.arenaMin != null && this.arenaMax != null) {
				dest = new Vec3(
					Mth.clamp(dest.x, this.arenaMin.getX() + 2.5, this.arenaMax.getX() - 1.5),
					Math.max(dest.y, this.arenaMin.getY() + 0.5),
					Mth.clamp(dest.z, this.arenaMin.getZ() + 2.5, this.arenaMax.getZ() - 1.5)
				);
			}

			Vec3 delta = dest.subtract(this.position());
			double dist = delta.length();
			if (dist > 1.0E-4) {
				Vec3 step = delta.normalize().scale(Math.min(2.05, dist));
				this.setDeltaMovement(step);
			}

			// Corkscrew spiral of CLOUD + SOUL_FIRE_FLAME + ELECTRIC_SPARK wrapping around plunging Azure Dragon!
			double spiralAng = tick * 1.15;
			for (int h = 0; h < 2; h++) {
				double a = spiralAng + h * Math.PI;
				double sx = this.getX() + Math.cos(a) * 2.8;
				double sy = this.getY() + 3.0 + (h == 0 ? 0.6 : -0.6);
				double sz = this.getZ() + Math.sin(a) * 2.8;
				sl.sendParticles(ParticleTypes.CLOUD, sx, sy, sz, 3, 0.35, 0.30, 0.35, 0.08);
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, sx, sy, sz, 3, 0.25, 0.25, 0.25, 0.06);
				sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, sx, sy, sz, 4, 0.35, 0.35, 0.35, 0.22);
			}

			double floorY = sampleFloorY(sl, this.getX(), this.getY(), this.getZ());
			boolean reached = dist <= 3.2 || (this.getY() <= floorY + 1.2 && tick >= DIVE_LAUNCH_TICK + 3) || tick >= DIVE_IMPACT_MAX_TICK;
			if (reached) {
				executeSkyDiveImpact(sl);
				this.diveImpacted = true;
			}
			return;
		}

		// Recovery hover after impact slam
		double hoverY = sampleFloorY(sl, this.getX(), this.getY(), this.getZ()) + 3.2;
		steerHoverVelocity(sl, this.getX(), hoverY, this.getZ(), 0.0, 0.18);
		if (tick >= DIVE_TOTAL_TICKS) {
			finishAction(14);
		}
	}

	private void executeSkyDiveImpact(ServerLevel sl) {
		this.setDeltaMovement(0.0, 0.24, 0.0);
		double floorY = sampleFloorY(sl, this.getX(), this.getY(), this.getZ());
		Vec3 impactPos = new Vec3(this.getX(), floorY + 0.25, this.getZ());

		// Pure 3D physical expanding crystal-gale shockwave wedges (ZERO floor magic circles, ZERO block destruction!)
		sl.addFreshEntity(CloudspireVfxEntity.createShockwaveBurst(sl, impactPos, 8.5f, 16));

		// Vanilla 1.21.1 GUST_EMITTER_LARGE + cosmetic visual-only LightningBolt (ZERO fire, ZERO block damage!)
		sl.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, impactPos.x, impactPos.y + 0.6, impactPos.z, 2, 0.6, 0.3, 0.6, 0.0);
		sl.sendParticles(ParticleTypes.FLASH, impactPos.x, impactPos.y + 1.2, impactPos.z, 1, 0.0, 0.0, 0.0, 0.0);
		LightningBolt cosmeticBolt = EntityType.LIGHTNING_BOLT.create(sl);
		if (cosmeticBolt != null) {
			cosmeticBolt.moveTo(impactPos.x, impactPos.y, impactPos.z);
			cosmeticBolt.setVisualOnly(true);
			sl.addFreshEntity(cosmeticBolt);
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 2.0f, 0.82f);
		sl.playSound(null, this.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), this.getSoundSource(), 2.0f, 0.78f);
		sl.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_IMPACT, this.getSoundSource(), 1.90f, 1.12f);
		sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, this.getSoundSource(), 1.75f, 1.02f);

		GauntletEffectsS2CPacket.sendToNearby(
			sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
			impactPos, 1.05f, 18, 44.0f
		);

		// Radial shockwave ring of EXPLOSION + ELECTRIC_SPARK + BlockParticleOption + CLOUD + SOUL_FIRE_FLAME (8.5b)!
		for (int i = 0; i < 24; i++) {
			double ang = (i / 24.0) * Math.PI * 2.0;
			double r = 2.4 + sl.random.nextDouble() * 5.8;
			double px = impactPos.x + Math.cos(ang) * r;
			double pz = impactPos.z + Math.sin(ang) * r;
			sl.sendParticles(CRYSTAL_DEBRIS, px, impactPos.y + 0.45, pz, 5, 0.35, 0.42, 0.35, 0.30);
			sl.sendParticles(QUARTZ_DEBRIS, px, impactPos.y + 0.30, pz, 4, 0.30, 0.32, 0.30, 0.24);
			sl.sendParticles(ParticleTypes.CLOUD, px, impactPos.y + 0.55, pz, 3, 0.40, 0.28, 0.40, 0.22);
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, px, impactPos.y + 0.75, pz, 5, 0.38, 0.45, 0.38, 0.32);
			if (i % 3 == 0) {
				sl.sendParticles(ParticleTypes.EXPLOSION, px, impactPos.y + 0.85, pz, 1, 0.20, 0.20, 0.20, 0.0);
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, px, impactPos.y + 0.65, pz, 3, 0.28, 0.35, 0.28, 0.14);
			}
		}

		double radius = 8.5;
		AABB box = new AABB(impactPos, impactPos).inflate(radius, 4.5, radius);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			e != this && e.isAlive() && !e.isSpectator() && !(e instanceof CloudspireWyvernEntity)
		);
		for (LivingEntity victim : victims) {
			Vec3 diff = victim.position().subtract(impactPos);
			Vec3 flat = new Vec3(diff.x, 0.0, diff.z);
			if (flat.lengthSqr() > radius * radius) continue;
			victim.invulnerableTime = 0;
			if (victim.hurt(this.damageSources().mobAttack(this), 20.0f)) {
				Vec3 push = flat.lengthSqr() > 1.0E-4 ? flat.normalize() : Vec3.directionFromRotation(0.0f, this.getYRot());
				victim.setDeltaMovement(victim.getDeltaMovement().add(push.x * 1.45, 0.72, push.z * 1.45));
				victim.hurtMarked = true;
				sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, victim.getX(), victim.getY() + 1.0, victim.getZ(), 16, 0.38, 0.48, 0.38, 0.28);
			}
		}
	}

	// =========================================================================
	// SKY CITADEL ARENA LOCK, ANTI-DRAG TETHER & SOVEREIGN REWARD CHEST
	// =========================================================================
	private void tickCitadelArena(ServerLevel sl) {
		AABB arenaBox = getBossBarArenaBox();
		if (arenaBox == null) return;

		if (this.homePos != null && !arenaBox.deflate(1.2, 0.0, 1.2).contains(this.position())) {
			this.teleportTo(this.homePos.getX() + 0.5, this.homePos.getY() + 1.8, this.homePos.getZ() + 0.5);
			this.setDeltaMovement(Vec3.ZERO);
		}

		LivingEntity curTarget = this.getTarget();
		if (curTarget != null && (!curTarget.isAlive() || !arenaBox.inflate(1.5).contains(curTarget.position()))) {
			this.setTarget(null);
		}

		if (this.tickCount % 10 != 0) return;

		List<ServerPlayer> challengers = sl.getEntitiesOfClass(
			ServerPlayer.class, arenaBox, sp -> isValidCombatPlayer(sp)
		);
		if (!challengers.isEmpty()) {
			if (!this.arenaLocked) {
				lockCitadelArena(sl, challengers);
			}
		} else {
			if (this.arenaLocked) {
				unlockCitadelArena(sl, false);
			}
			if (this.getHealth() < this.getMaxHealth()) {
				this.heal(4.0f);
			}
		}
	}

	private void lockCitadelArena(ServerLevel sl, List<ServerPlayer> challengers) {
		this.arenaLocked = true;
		for (int i = 0; i < this.gateInnerBlocks.size(); i++) {
			BlockPos p = this.gateInnerBlocks.get(i);
			if (sl.getBlockState(p).isAir()) {
				BlockState glass = (i % 2 == 0)
					? Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState()
					: Blocks.CYAN_STAINED_GLASS.defaultBlockState();
				sl.setBlock(p, glass, 3);
			}
		}
		for (BlockPos p : this.gateOuterBlocks) {
			if (sl.getBlockState(p).isAir()) {
				sl.setBlock(p, Blocks.BARRIER.defaultBlockState(), 3);
			}
		}
		for (BlockPos p : this.chestSealBlocks) {
			if (sl.getBlockState(p).isAir()) {
				sl.setBlock(p, Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState(), 3);
			}
		}
		sl.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, this.getSoundSource(), 1.4f, 1.25f);
		Component msg = Component.translatable("message.chroniclekeeps.sky_citadel.arena_locked");
		for (ServerPlayer sp : challengers) {
			sp.sendSystemMessage(msg);
		}
	}

	private void unlockCitadelArena(ServerLevel sl, boolean spawnReward) {
		this.arenaLocked = false;
		for (BlockPos p : this.gateInnerBlocks) {
			BlockState st = sl.getBlockState(p);
			if (st.is(Blocks.LIGHT_BLUE_STAINED_GLASS) || st.is(Blocks.CYAN_STAINED_GLASS)) {
				sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
			}
		}
		for (BlockPos p : this.gateOuterBlocks) {
			if (sl.getBlockState(p).is(Blocks.BARRIER)) {
				sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
			}
		}
		for (BlockPos p : this.chestSealBlocks) {
			BlockState st = sl.getBlockState(p);
			if (st.is(Blocks.LIGHT_BLUE_STAINED_GLASS) || st.is(Blocks.CYAN_STAINED_GLASS)) {
				sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
			}
		}

		if (spawnReward && !this.rewardUnlocked && this.rewardChestPos != null) {
			this.rewardUnlocked = true;
			BlockState chestState = Blocks.CHEST.defaultBlockState()
				.setValue(ChestBlock.FACING, this.rewardChestFacing.getAxis().isHorizontal() ? this.rewardChestFacing : Direction.NORTH);
			sl.setBlock(this.rewardChestPos, chestState, 3);
			BlockEntity be = sl.getBlockEntity(this.rewardChestPos);
			if (be instanceof ChestBlockEntity chest) {
				chest.setLootTable(SKY_CITADEL_REWARD_LOOT, sl.getRandom().nextLong());
				chest.setChanged();
			}
			sl.sendParticles(
				ParticleTypes.ELECTRIC_SPARK,
				this.rewardChestPos.getX() + 0.5, this.rewardChestPos.getY() + 1.0, this.rewardChestPos.getZ() + 0.5,
				28, 0.75, 0.65, 0.75, 0.22
			);
			sl.playSound(
				null,
				this.rewardChestPos.getX() + 0.5, this.rewardChestPos.getY() + 0.5, this.rewardChestPos.getZ() + 0.5,
				SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, this.getSoundSource(), 1.15f, 1.08f
			);
			AABB box = getBossBarArenaBox();
			if (box != null) {
				Component msg = Component.translatable("message.chroniclekeeps.sky_citadel.arena_unlocked");
				for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, box.inflate(8.0))) {
					sp.sendSystemMessage(msg);
				}
			}
		}
	}

	@Override
	public void die(DamageSource source) {
		this.entityData.set(DATA_ACTION_STATE, ACTION_NONE);
		this.setNoGravity(false);
		if (this.level() instanceof ServerLevel sl) {
			sl.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 2.0, this.getZ(), 32, 1.4, 1.2, 1.4, 0.16);
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 2.0, this.getZ(), 36, 1.3, 1.2, 1.3, 0.28);
			if (this.arenaConfigured) {
				unlockCitadelArena(sl, true);
			}
		}
		super.die(source);
	}

	private void faceEntitySmooth(LivingEntity target, float maxTurnDeg) {
		double dx = target.getX() - this.getX();
		double dz = target.getZ() - this.getZ();
		if (dx * dx + dz * dz < 1.0E-5) return;
		float desired = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
		float newYaw = Mth.approachDegrees(this.getYRot(), desired, maxTurnDeg);
		this.setYRot(newYaw);
		this.setYBodyRot(newYaw);
		this.setYHeadRot(newYaw);
	}

	// =========================================================================
	// DRAGON & STORM SOUNDS
	// =========================================================================
	@Override
	protected SoundEvent getAmbientSound() { return SoundEvents.ENDER_DRAGON_AMBIENT; }

	@Override
	protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.ENDER_DRAGON_HURT; }

	@Override
	protected SoundEvent getDeathSound() { return SoundEvents.ENDER_DRAGON_GROWL; }

	@Override
	public float getVoicePitch() { return 1.18f; }

	// =========================================================================
	// SINGLE AUTHORITATIVE GECKOLIB 4 CONTROLLER (transitionTickTime = 1, NONCE RESET)
	// =========================================================================
	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "main_controller", 1, state -> {
			if (this.isDeadOrDying()) {
				return state.setAndContinue(ANIM_DEATH);
			}
			int act = this.getActionState();
			if (act != ACTION_NONE) {
				int nonce = this.getActionNonce();
				if (nonce != this.clientLastActionNonce) {
					this.clientLastActionNonce = nonce;
					state.getController().forceAnimationReset();
				}
				return switch (act) {
					case ACTION_WING_REND -> state.setAndContinue(ANIM_WING_REND);
					case ACTION_TEMPEST_BREATH -> state.setAndContinue(ANIM_TEMPEST_BREATH);
					case ACTION_FEATHER_BARRAGE -> state.setAndContinue(ANIM_FEATHER_BARRAGE);
					case ACTION_SKY_DIVE -> state.setAndContinue(ANIM_SKY_DIVE);
					default -> state.setAndContinue(ANIM_IDLE);
				};
			}
			if (this.getDeltaMovement().horizontalDistanceSqr() > 0.012 || state.isMoving()) {
				return state.setAndContinue(ANIM_FLY);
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
		tag.putBoolean("ArenaConfigured", this.arenaConfigured);
		tag.putBoolean("ArenaLocked", this.arenaLocked);
		tag.putBoolean("RewardUnlocked", this.rewardUnlocked);
		if (this.homePos != null) tag.put("HomePos", NbtUtils.writeBlockPos(this.homePos));
		if (this.arenaMin != null) tag.put("ArenaMin", NbtUtils.writeBlockPos(this.arenaMin));
		if (this.arenaMax != null) tag.put("ArenaMax", NbtUtils.writeBlockPos(this.arenaMax));
		if (this.rewardChestPos != null) tag.put("RewardChestPos", NbtUtils.writeBlockPos(this.rewardChestPos));
		tag.putString("RewardFacing", this.rewardChestFacing.getName());
		tag.put("GateInner", writePosList(this.gateInnerBlocks));
		tag.put("GateOuter", writePosList(this.gateOuterBlocks));
		tag.put("ChestSeals", writePosList(this.chestSealBlocks));
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.arenaConfigured = tag.getBoolean("ArenaConfigured");
		this.arenaLocked = tag.getBoolean("ArenaLocked");
		this.rewardUnlocked = tag.getBoolean("RewardUnlocked");
		this.homePos = NbtUtils.readBlockPos(tag, "HomePos").orElse(null);
		this.arenaMin = NbtUtils.readBlockPos(tag, "ArenaMin").orElse(null);
		this.arenaMax = NbtUtils.readBlockPos(tag, "ArenaMax").orElse(null);
		this.rewardChestPos = NbtUtils.readBlockPos(tag, "RewardChestPos").orElse(null);
		Direction parsed = Direction.byName(tag.getString("RewardFacing"));
		this.rewardChestFacing = (parsed != null && parsed.getAxis().isHorizontal()) ? parsed : Direction.NORTH;
		readPosList(tag.getList("GateInner", Tag.TAG_INT_ARRAY), this.gateInnerBlocks);
		readPosList(tag.getList("GateOuter", Tag.TAG_INT_ARRAY), this.gateOuterBlocks);
		readPosList(tag.getList("ChestSeals", Tag.TAG_INT_ARRAY), this.chestSealBlocks);
		this.entityData.set(DATA_ACTION_STATE, ACTION_NONE);
		this.setNoGravity(true);
	}

	private static ListTag writePosList(List<BlockPos> list) {
		ListTag lt = new ListTag();
		for (BlockPos p : list) lt.add(NbtUtils.writeBlockPos(p));
		return lt;
	}

	private static void readPosList(ListTag lt, List<BlockPos> out) {
		out.clear();
		for (int i = 0; i < lt.size(); i++) {
			int[] arr = lt.getIntArray(i);
			if (arr.length == 3) out.add(new BlockPos(arr[0], arr[1], arr[2]));
		}
	}

	// =========================================================================
	// AERIAL HOVER COMBAT AI GOAL (CEILING-SAFE GLIDE + 4-SKILL PRIORITY)
	// =========================================================================
	private static final class WyvernCombatGoal extends Goal {
		private final CloudspireWyvernEntity boss;
		private int strafeDir = 1;
		private int strafeSwitchTick = 0;

		WyvernCombatGoal(CloudspireWyvernEntity boss) {
			this.boss = boss;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity t = this.boss.getTarget();
			return t != null && t.isAlive();
		}

		@Override
		public boolean canContinueToUse() {
			LivingEntity t = this.boss.getTarget();
			return t != null && t.isAlive();
		}

		@Override
		public void tick() {
			LivingEntity target = this.boss.getTarget();
			if (target == null || !target.isAlive() || !(this.boss.level() instanceof ServerLevel sl)) {
				return;
			}

			if (this.boss.getActionState() != ACTION_NONE) {
				if (this.boss.getActionState() != ACTION_TEMPEST_BREATH) {
					this.boss.getLookControl().setLookAt(target, 32.0f, 25.0f);
				}
				return;
			}

			this.boss.getLookControl().setLookAt(target, 32.0f, 25.0f);
			this.boss.faceEntitySmooth(target, 16.0f);

			double dist = this.boss.distanceTo(target);
			boolean hasLos = this.boss.hasLineOfSight(target);

			if (this.boss.globalSkillLock <= 0) {
				// Skill 4: Giáng Long Xoắn Ốc (10 - 30b, CD 12.0s)
				if (this.boss.skyDiveCooldown <= 0 && dist >= 10.0 && dist <= 30.0 && hasLos) {
					this.boss.skyDiveCooldown = CD_SKY_DIVE_TICKS;
					this.boss.startAction(ACTION_SKY_DIVE);
					return;
				}
				// Skill 2: Hơi Thở Lôi Phong (7 - 34b, CD 10.5s)
				if (this.boss.breathCooldown <= 0 && dist >= 7.0 && dist <= 34.0 && hasLos) {
					this.boss.breathCooldown = CD_TEMPEST_BREATH_TICKS;
					this.boss.startAction(ACTION_TEMPEST_BREATH);
					return;
				}
				// Skill 3: Mưa Mũi Pha Lê Sấm (7 - 28b, CD 7.5s)
				if (this.boss.featherCooldown <= 0 && dist >= 7.0 && dist <= 28.0 && hasLos) {
					this.boss.featherCooldown = CD_FEATHER_BARRAGE_TICKS;
					this.boss.startAction(ACTION_FEATHER_BARRAGE);
					return;
				}
				// Skill 1: Long Trảo & Quất Đuôi Bão Tố (Melee 0 - 9.5b, CD 3.5s)
				if (this.boss.wingRendCooldown <= 0 && dist <= 9.5) {
					this.boss.wingRendCooldown = CD_WING_REND_TICKS;
					this.boss.startAction(ACTION_WING_REND);
					return;
				}
			}

			// Graceful hovering aerial pursuit & orbiting at 3.2x colossal altitude (ceiling-safe!)
			if (++this.strafeSwitchTick > 55) {
				this.strafeSwitchTick = 0;
				this.strafeDir = -this.strafeDir;
			}
			double desiredY = target.getY() + 3.6 + Math.sin(this.boss.tickCount * 0.10) * 0.65;
			if (dist > 8.6) {
				this.boss.steerHoverVelocity(sl, target.getX(), desiredY, target.getZ(), 0.50, 0.24);
			} else {
				// Smooth lateral aerial strafe around target while keeping colossal claw/tail reach ready
				Vec3 toBoss = this.boss.position().subtract(target.position());
				Vec3 flat = new Vec3(toBoss.x, 0.0, toBoss.z);
				Vec3 dirOut = flat.lengthSqr() > 1.0E-4 ? flat.normalize() : new Vec3(1.0, 0.0, 0.0);
				Vec3 tang = new Vec3(-dirOut.z * this.strafeDir, 0.0, dirOut.x * this.strafeDir);
				Vec3 goalPos = target.position().add(dirOut.scale(7.6)).add(tang.scale(3.8));
				this.boss.steerHoverVelocity(sl, goalPos.x, desiredY, goalPos.z, 0.38, 0.20);
			}
		}
	}
}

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
import net.minecraft.world.level.block.state.BlockState;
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
 * Sovereign Boss of {@code chroniclekeeps:void_citadel} (The End) — <b>Hải Quỷ Tinh Không Thành Trì</b>
 * ({@code chroniclekeeps:void_leviathan_ray}).
 * <ul>
 *   <li>Single-phase regular Boss (NO Phase 2), {@code 2.0f} render scale, {@code 5.2f x 2.6f} hitbox.</li>
 *   <li>Abyssal Void-Ray soundscape (Elder Guardian + Phantom + Warden + Amethyst + Beacon — ZERO Dragon sounds!).</li>
 *   <li>Strict Client/Server separation: ZERO {@code net.minecraft.client.*} imports, ZERO block destruction,
 *       ZERO fire/lava/liquid placement, ZERO floor magic graphics.</li>
 *   <li>6 Exclusive Server-Side Combat Skills:
 *     <ol>
 *       <li><b>Tia Hủy Diệt Lõi Tinh Thể Quét Ngang</b> ({@code attack_prism_laser_sweep}, 6–18b, CD 13s)</li>
 *       <li><b>Hố Đen Trọng Lực Hư Không</b> ({@code attack_abyssal_gravity_well}, 5–16b, CD 14s)</li>
 *       <li><b>Lặn Khe Nứt &amp; Đâm Xuyên Bất Ngờ</b> ({@code attack_void_rift_ambush}, 8–18b, CD 15s)</li>
 *       <li><b>Lốc Xoáy Song Cánh Tinh Vân</b> ({@code attack_phantom_wing_vortex}, 4–14b, CD 12s)</li>
 *       <li><b>Lộn Nhào Giáng Đuôi &amp; 3 Rãnh Nứt Hư Không</b> ({@code attack_tail_anchor_slam}, 0–9b, CD 11s)</li>
 *       <li><b>Rải Mìn Tinh Thể Hư Không</b> ({@code attack_starlight_minefield}, 4–14b, CD 16s)</li>
 *     </ol>
 *   </li>
 * </ul>
 */
public class VoidLeviathanRayEntity extends BaseDungeonBossEntity implements GeoEntity {
	private static final EntityDataAccessor<Integer> DATA_ACTION_STATE =
		SynchedEntityData.defineId(VoidLeviathanRayEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_TICK =
		SynchedEntityData.defineId(VoidLeviathanRayEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_NONCE =
		SynchedEntityData.defineId(VoidLeviathanRayEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_DASHING =
		SynchedEntityData.defineId(VoidLeviathanRayEntity.class, EntityDataSerializers.BOOLEAN);

	public static final int ACTION_NONE               = 0;
	public static final int ACTION_PRISM_LASER_SWEEP  = 1;
	public static final int ACTION_GRAVITY_WELL       = 2;
	public static final int ACTION_VOID_RIFT_AMBUSH   = 3;
	public static final int ACTION_PHANTOM_VORTEX     = 4;
	public static final int ACTION_TAIL_ANCHOR_SLAM   = 5;
	public static final int ACTION_STARLIGHT_MINE     = 6;

	// Skill durations (1:1 aligned with void_leviathan_ray.animation.json)
	private static final int LASER_TELEGRAPH_TICKS    = 14; // 0.70s crystal charge
	private static final int LASER_SWEEP_END_TICK     = 36; // 1.80s (1.10s active 75-deg sweep)
	private static final int LASER_TOTAL_TICKS        = 38; // 1.90s

	private static final int GRAVITY_TELEGRAPH_TICKS  = 17; // 0.85s suspended black hole pull
	private static final int GRAVITY_TOTAL_TICKS      = 32; // 1.60s

	private static final int AMBUSH_DIVE_TICKS        = 11; // 0.55s tuck dive -> teleport flank
	private static final int AMBUSH_WARN_END_TICK     = 20; // 1.00s (0.45s vertical END_ROD warning pillar)
	private static final int AMBUSH_LUNGE_END_TICK    = 32; // 1.60s (0.60s lance skewer)
	private static final int AMBUSH_TOTAL_TICKS       = 36; // 1.80s

	private static final int VORTEX_TELEGRAPH_TICKS   = 11; // 0.55s banked double wing flap
	private static final int VORTEX_TOTAL_TICKS       = 28; // 1.40s (2 cyclones keep moving for 1.8s / 36t!)

	private static final int SLAM_TELEGRAPH_TICKS     = 11; // 0.55s aerial flip exposing tail_stinger
	private static final int SLAM_IMPACT_TICK         = 14; // 0.70s crushing slam + 3 fan rift lanes
	private static final int SLAM_TOTAL_TICKS         = 28; // 1.40s

	private static final int MINE_TELEGRAPH_TICKS     = 10; // 0.50s swift wing-orbit telegraph
	private static final int MINE_TOTAL_TICKS         = 33; // 1.65s (sows 6 crystal mines!)

	// Cooldowns (exact spec)
	private static final int CD_LASER_SWEEP_TICKS     = 260; // 13s
	private static final int CD_GRAVITY_WELL_TICKS    = 280; // 14s
	private static final int CD_RIFT_AMBUSH_TICKS     = 300; // 15s
	private static final int CD_PHANTOM_VORTEX_TICKS  = 240; // 12s
	private static final int CD_TAIL_SLAM_TICKS       = 220; // 11s
	private static final int CD_STARLIGHT_MINE_TICKS  = 320; // 16s

	private static final int LOW_HOVER_WINDOW_TICKS   = 44;  // 2.2s melee counterattack window

	private static final BlockParticleOption PURPUR_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PURPUR_BLOCK.defaultBlockState());
	private static final BlockParticleOption OBSIDIAN_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OBSIDIAN.defaultBlockState());

	// GeckoLib 4 RawAnimations (ZERO keyframes on `head`)
	private static final RawAnimation ANIM_IDLE           = RawAnimation.begin().thenLoop("animation.void_leviathan_ray.idle");
	private static final RawAnimation ANIM_FLY            = RawAnimation.begin().thenLoop("animation.void_leviathan_ray.fly");
	private static final RawAnimation ANIM_DASH           = RawAnimation.begin().thenLoop("animation.void_leviathan_ray.dash");
	private static final RawAnimation ANIM_LASER_SWEEP    = RawAnimation.begin().thenPlayAndHold("animation.void_leviathan_ray.attack_prism_laser_sweep");
	private static final RawAnimation ANIM_GRAVITY_WELL   = RawAnimation.begin().thenPlayAndHold("animation.void_leviathan_ray.attack_abyssal_gravity_well");
	private static final RawAnimation ANIM_RIFT_AMBUSH    = RawAnimation.begin().thenPlayAndHold("animation.void_leviathan_ray.attack_void_rift_ambush");
	private static final RawAnimation ANIM_PHANTOM_VORTEX = RawAnimation.begin().thenPlayAndHold("animation.void_leviathan_ray.attack_phantom_wing_vortex");
	private static final RawAnimation ANIM_TAIL_SLAM      = RawAnimation.begin().thenPlayAndHold("animation.void_leviathan_ray.attack_tail_anchor_slam");
	private static final RawAnimation ANIM_STARLIGHT_MINE = RawAnimation.begin().thenPlayAndHold("animation.void_leviathan_ray.attack_starlight_minefield");
	private static final RawAnimation ANIM_DEATH          = RawAnimation.begin().thenPlayAndHold("animation.void_leviathan_ray.death");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private int clientLastActionNonce = -1;

	// Combat cooldowns & skill runtime state
	private int actionTimer = 0;
	private int globalSkillLock = 0;
	private int laserSweepCooldown = 45;
	private int gravityWellCooldown = 95;
	private int riftAmbushCooldown = 140;
	private int phantomVortexCooldown = 65;
	private int tailSlamCooldown = 30;
	private int starlightMineCooldown = 165;
	private int lowHoverTicks = 0;

	// Skill 1: Prism Laser Sweep state
	private float laserBaseYaw = 0.0f;
	private float laserPitch = 8.0f;

	// Skill 2: Abyssal Gravity Well state
	@Nullable
	private Vec3 gravityWellPos = null;

	// Skill 3: Void Rift Ambush state
	private Vec3 ambushLungeDir = new Vec3(0.0, 0.0, 1.0);
	private double ambushFloorY = 0.0;
	private final Set<UUID> ambushHitSet = new HashSet<>();

	// Skill 6: Starlight Minefield state
	private int mineOrbitDir = 1;
	private int minesPlacedCount = 0;

	// Independent persistent 3D server hazards (keep ticking cleanly after cast finishes!)
	private final List<MovingVortexState> activeVortices = new ArrayList<>();
	private final List<GroundRiftWaveState> activeRiftWaves = new ArrayList<>();
	private final List<CrystalMineState> activeCrystalMines = new ArrayList<>();

	// Void Citadel Boss Chamber Arena Lock metadata
	private boolean arenaConfigured = false;
	private boolean arenaLocked = false;
	private boolean vaultUnlocked = false;
	@Nullable
	private BlockPos homePos = null;
	@Nullable
	private BlockPos arenaMin = null;
	@Nullable
	private BlockPos arenaMax = null;
	private final List<BlockPos> gateInnerBlocks = new ArrayList<>();
	private final List<BlockPos> gateOuterBlocks = new ArrayList<>();
	private final List<BlockPos> chestSealBlocks = new ArrayList<>();

	public VoidLeviathanRayEntity(EntityType<? extends Monster> entityType, Level level) {
		super(
			entityType,
			level,
			Component.translatable("bossbar.chroniclekeeps.void_leviathan_ray"),
			BossEvent.BossBarColor.PURPLE,
			BossEvent.BossBarOverlay.NOTCHED_10,
			false // Strictly single-phase regular Boss (NO Phase 2)
		);
		this.xpReward = 280;
		this.setNoGravity(true);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 540.0)
			.add(Attributes.ARMOR, 13.0)
			.add(Attributes.ARMOR_TOUGHNESS, 4.5)
			.add(Attributes.ATTACK_DAMAGE, 14.5)
			.add(Attributes.ATTACK_KNOCKBACK, 1.60)
			.add(Attributes.MOVEMENT_SPEED, 0.36)
			.add(Attributes.FLYING_SPEED, 0.48)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.92)
			.add(Attributes.FOLLOW_RANGE, 52.0)
			.add(Attributes.STEP_HEIGHT, 2.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ACTION_STATE, ACTION_NONE);
		builder.define(DATA_ACTION_TICK, 0);
		builder.define(DATA_ACTION_NONCE, 0);
		builder.define(DATA_DASHING, false);
	}

	@Override
	protected double getBossBarEnterRange() { return 36.0; }

	@Override
	protected double getBossBarExitRange() { return 44.0; }

	@Override
	public int getMaxHeadYRot() { return 45; }

	@Override
	public int getMaxHeadXRot() { return 25; }

	@Override
	public boolean fireImmune() { return true; }

	@Override
	public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
	}

	@Override
	public boolean isInvulnerableTo(DamageSource source) {
		if (source.is(DamageTypes.IN_WALL)
			|| source.is(DamageTypes.FALL)
			|| source.is(DamageTypes.DRAGON_BREATH)) {
			return true;
		}
		return super.isInvulnerableTo(source);
	}

	public int getActionState() { return this.entityData.get(DATA_ACTION_STATE); }
	public int getActionTick()  { return this.entityData.get(DATA_ACTION_TICK); }
	public int getActionNonce() { return this.entityData.get(DATA_ACTION_NONCE); }
	public boolean isDashing()  { return this.entityData.get(DATA_DASHING); }

	public Vec3 getCrystalCorePos() {
		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
		return this.position()
			.add(0.0, 1.35, 0.0)
			.add(fwd.scale(0.15));
	}

	public Vec3 getWingEdgePos(float yawDeg, int side, double lateralDist, double backOffset) {
		Vec3 fwd = Vec3.directionFromRotation(0.0f, yawDeg).normalize();
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
		return this.position()
			.add(0.0, 1.25, 0.0)
			.add(right.scale(-side * lateralDist))
			.add(fwd.scale(-backOffset));
	}

	public void configureVoidCitadelArena(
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
		for (BlockPos p : gateInner) this.gateInnerBlocks.add(p.immutable());
		this.gateOuterBlocks.clear();
		for (BlockPos p : gateOuter) this.gateOuterBlocks.add(p.immutable());
		this.chestSealBlocks.clear();
		for (BlockPos p : chestSeals) this.chestSealBlocks.add(p.immutable());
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
		this.goalSelector.addGoal(1, new VoidLeviathanCombatGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 24.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(
			this, Player.class, 10, true, false,
			e -> e instanceof Player p && isValidCombatPlayer(p)
		));
	}

	private boolean isValidCombatPlayer(@Nullable LivingEntity e) {
		if (!(e instanceof Player p)) return false;
		return p.isAlive() && !p.isCreative() && !p.isSpectator();
	}

	private boolean isValidCombatTarget(LivingEntity e) {
		if (e == this || !e.isAlive() || e instanceof VoidLeviathanRayEntity) return false;
		if (e instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
		return true;
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return false;
	}

	// =========================================================================
	// CEILING-SAFE & WALL-SAFE LOW-TO-MID HOVERING MANTA FLIGHT
	// =========================================================================
	private double sampleFloorY(ServerLevel sl, double x, double refY, double z) {
		Vec3 from = new Vec3(x, refY + 2.0, z);
		Vec3 to = new Vec3(x, refY - 22.0, z);
		BlockHitResult hit = sl.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		if (hit.getType() != HitResult.Type.MISS) {
			return hit.getLocation().y;
		}
		return this.arenaMin != null ? this.arenaMin.getY() + 1.0 : refY - 2.0;
	}

	private double sampleCeilingY(ServerLevel sl, double x, double refY, double z) {
		Vec3 from = new Vec3(x, refY + 1.5, z);
		Vec3 to = new Vec3(x, refY + 24.0, z);
		BlockHitResult hit = sl.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		if (hit.getType() != HitResult.Type.MISS) {
			return hit.getLocation().y;
		}
		return this.arenaMax != null ? this.arenaMax.getY() : refY + 22.0;
	}

	private double clampFlightY(ServerLevel sl, double x, double desiredY, double z, double minCeilingClearance) {
		double floorY = sampleFloorY(sl, x, this.getY(), z);
		double ceilingY = sampleCeilingY(sl, x, this.getY(), z);
		double minSafeY = floorY + 1.35;
		double maxSafeY = ceilingY - (this.getBbHeight() + minCeilingClearance);
		if (maxSafeY < minSafeY) {
			return floorY + 1.15;
		}
		return Mth.clamp(desiredY, minSafeY, maxSafeY);
	}

	private Vec3 clampToArenaXZ(double x, double y, double z) {
		if (this.arenaConfigured && this.arenaMin != null && this.arenaMax != null) {
			double minX = this.arenaMin.getX() + 4.0;
			double maxX = this.arenaMax.getX() - 3.0;
			double minZ = this.arenaMin.getZ() + 4.0;
			double maxZ = this.arenaMax.getZ() - 3.0;
			if (maxX > minX) x = Mth.clamp(x, minX, maxX);
			if (maxZ > minZ) z = Mth.clamp(z, minZ, maxZ);
		}
		return new Vec3(x, y, z);
	}

	private void steerHoverVelocity(ServerLevel sl, double goalX, double goalY, double goalZ, double horizSpeed, double vertSpeed) {
		Vec3 clampedGoal = clampToArenaXZ(goalX, goalY, goalZ);
		double safeY = clampFlightY(sl, this.getX(), clampedGoal.y, this.getZ(), 2.0);
		double dx = clampedGoal.x - this.getX();
		double dy = safeY - this.getY();
		double dz = clampedGoal.z - this.getZ();
		double distXZ = Math.sqrt(dx * dx + dz * dz);

		double vx = 0.0;
		double vz = 0.0;
		if (distXZ > 0.30 && horizSpeed > 1.0E-4) {
			double mag = Math.min(horizSpeed, distXZ * 0.25);
			vx = (dx / distXZ) * mag;
			vz = (dz / distXZ) * mag;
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
	public boolean hurt(DamageSource source, float amount) {
		boolean damaged = super.hurt(source, amount);
		if (damaged && this.level() instanceof ServerLevel sl) {
			// Subtle crystalline amethyst fracture layer paired with Elder Guardian hurt
			sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, this.getSoundSource(), 0.85f, 0.70f);
		}
		return damaged;
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}

		this.setNoGravity(this.isAlive());
		if (this.globalSkillLock > 0) this.globalSkillLock--;
		if (this.laserSweepCooldown > 0) this.laserSweepCooldown--;
		if (this.gravityWellCooldown > 0) this.gravityWellCooldown--;
		if (this.riftAmbushCooldown > 0) this.riftAmbushCooldown--;
		if (this.phantomVortexCooldown > 0) this.phantomVortexCooldown--;
		if (this.tailSlamCooldown > 0) this.tailSlamCooldown--;
		if (this.starlightMineCooldown > 0) this.starlightMineCooldown--;
		if (this.lowHoverTicks > 0) this.lowHoverTicks--;

		// Tick all active independent 3D hazards
		tickMovingVortices(sl);
		tickGroundRiftWaves(sl);
		tickCrystalMines(sl);

		if (this.arenaConfigured) {
			tickVoidCitadelArena(sl);
		} else if (this.getTarget() == null && this.tickCount % 40 == 0 && this.getHealth() < this.getMaxHealth()) {
			this.heal(3.0f);
		}

		// Ambient starry cosmic wake + periodic deep Phantom wing-flap sound
		if (this.isAlive() && !this.isInvisible()) {
			boolean fastGlide = this.isDashing();
			if (this.tickCount % (fastGlide ? 1 : 3) == 0) {
				Vec3 lw = getWingEdgePos(this.getYRot(), 1, 3.8, 0.9);
				Vec3 rw = getWingEdgePos(this.getYRot(), -1, 3.8, 0.9);
				sl.sendParticles(ParticleTypes.PORTAL, lw.x, lw.y, lw.z, 2, 0.25, 0.18, 0.25, 0.04);
				sl.sendParticles(ParticleTypes.PORTAL, rw.x, rw.y, rw.z, 2, 0.25, 0.18, 0.25, 0.04);
				sl.sendParticles(ParticleTypes.END_ROD, lw.x, lw.y, lw.z, 1, 0.16, 0.16, 0.16, 0.01);
				sl.sendParticles(ParticleTypes.END_ROD, rw.x, rw.y, rw.z, 1, 0.16, 0.16, 0.16, 0.01);
				if (fastGlide) {
					sl.sendParticles(ParticleTypes.DRAGON_BREATH, lw.x, lw.y, lw.z, 2, 0.22, 0.18, 0.22, 0.02);
					sl.sendParticles(ParticleTypes.DRAGON_BREATH, rw.x, rw.y, rw.z, 2, 0.22, 0.18, 0.22, 0.02);
				}
			}
			if (this.tickCount % 5 == 0) {
				Vec3 cry = getCrystalCorePos();
				sl.sendParticles(ParticleTypes.END_ROD, cry.x, cry.y + 0.15, cry.z, 1, 0.24, 0.24, 0.24, 0.01);
			}
			// Deep resonant abyssal wing beat every ~2.2s while flying
			if (this.tickCount % 44 == 0 && this.getActionState() == ACTION_NONE) {
				sl.playSound(null, this.blockPosition(), SoundEvents.PHANTOM_FLAP, this.getSoundSource(), 1.15f, 0.52f);
			}
		}

		int act = this.getActionState();
		if (act == ACTION_NONE && this.getTarget() == null) {
			this.entityData.set(DATA_DASHING, false);
			double floorY = sampleFloorY(sl, this.getX(), this.getY(), this.getZ());
			double hoverY = floorY + 2.4 + Math.sin(this.tickCount * 0.075) * 0.40;
			if (this.homePos != null && this.distanceToSqr(this.homePos.getX() + 0.5, hoverY, this.homePos.getZ() + 0.5) > 20.0) {
				steerHoverVelocity(sl, this.homePos.getX() + 0.5, hoverY, this.homePos.getZ() + 0.5, 0.36, 0.18);
			} else {
				steerHoverVelocity(sl, this.getX(), hoverY, this.getZ(), 0.0, 0.14);
			}
		}

		if (act != ACTION_NONE) {
			this.entityData.set(DATA_DASHING, false);
			this.actionTimer++;
			this.entityData.set(DATA_ACTION_TICK, this.actionTimer);
			tickActiveSkill(sl, act, this.actionTimer);
		}
	}

	private void startAction(int action) {
		this.entityData.set(DATA_ACTION_STATE, action);
		this.entityData.set(DATA_ACTION_TICK, 0);
		this.entityData.set(DATA_ACTION_NONCE, this.getActionNonce() + 1);
		this.entityData.set(DATA_DASHING, false);
		this.actionTimer = 0;
		this.getNavigation().stop();

		LivingEntity target = this.getTarget();
		if (target != null && target.isAlive()) {
			faceEntitySmooth(target, 75.0f);
		}

		if (this.level() instanceof ServerLevel sl) {
			switch (action) {
				case ACTION_PRISM_LASER_SWEEP -> {
					this.laserBaseYaw = this.getYRot();
					if (target != null && target.isAlive()) {
						Vec3 orig = getCrystalCorePos();
						Vec3 d = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0).subtract(orig);
						this.laserBaseYaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90.0f;
						this.laserPitch = Mth.clamp(
							(float) (Mth.atan2(-d.y, Math.max(1.2, Math.hypot(d.x, d.z))) * Mth.RAD_TO_DEG),
							-28.0f, 44.0f
						);
					} else {
						this.laserPitch = 8.0f;
					}
					sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_POWER_SELECT, this.getSoundSource(), 1.65f, 0.75f);
					sl.playSound(null, this.blockPosition(), SoundEvents.PHANTOM_FLAP, this.getSoundSource(), 1.30f, 0.55f);
				}
				case ACTION_GRAVITY_WELL -> {
					if (target != null && target.isAlive()) {
						double fy = sampleFloorY(sl, target.getX(), target.getY(), target.getZ());
						Vec3 clamped = clampToArenaXZ(target.getX(), fy + 1.5, target.getZ());
						this.gravityWellPos = new Vec3(clamped.x, fy + 1.5, clamped.z);
					} else {
						Vec3 ahead = this.position().add(Vec3.directionFromRotation(0.0f, this.getYRot()).scale(8.0));
						double fy = sampleFloorY(sl, ahead.x, this.getY(), ahead.z);
						this.gravityWellPos = new Vec3(ahead.x, fy + 1.5, ahead.z);
					}
					sl.playSound(null, this.gravityWellPos.x, this.gravityWellPos.y, this.gravityWellPos.z,
						SoundEvents.ELDER_GUARDIAN_CURSE, this.getSoundSource(), 1.50f, 0.60f);
				}
				case ACTION_VOID_RIFT_AMBUSH -> {
					this.ambushHitSet.clear();
					sl.playSound(null, this.blockPosition(), SoundEvents.SHULKER_TELEPORT, this.getSoundSource(), 1.60f, 0.55f);
					sl.playSound(null, this.blockPosition(), SoundEvents.PHANTOM_FLAP, this.getSoundSource(), 1.25f, 0.50f);
				}
				case ACTION_PHANTOM_VORTEX -> {
					sl.playSound(null, this.blockPosition(), SoundEvents.PHANTOM_FLAP, this.getSoundSource(), 1.65f, 0.50f);
					sl.playSound(null, this.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), this.getSoundSource(), 1.45f, 0.72f);
				}
				case ACTION_TAIL_ANCHOR_SLAM -> {
					sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, this.getSoundSource(), 1.55f, 0.60f);
					sl.playSound(null, this.blockPosition(), SoundEvents.PHANTOM_SWOOP, this.getSoundSource(), 1.35f, 0.55f);
				}
				case ACTION_STARLIGHT_MINE -> {
					this.mineOrbitDir = this.getRandom().nextBoolean() ? 1 : -1;
					this.minesPlacedCount = 0;
					sl.playSound(null, this.blockPosition(), SoundEvents.PHANTOM_FLAP, this.getSoundSource(), 1.50f, 0.58f);
					sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.50f, 0.85f);
				}
				default -> {}
			}
		}
	}

	private void endAction(int lockTicks, boolean enterLowHoverWindow) {
		this.entityData.set(DATA_ACTION_STATE, ACTION_NONE);
		this.entityData.set(DATA_ACTION_TICK, 0);
		this.actionTimer = 0;
		this.globalSkillLock = lockTicks;
		if (this.isInvisible()) {
			this.setInvisible(false);
		}
		if (enterLowHoverWindow) {
			this.lowHoverTicks = LOW_HOVER_WINDOW_TICKS;
		}
	}

	private void tickActiveSkill(ServerLevel sl, int act, int t) {
		LivingEntity target = this.getTarget();
		switch (act) {
			case ACTION_PRISM_LASER_SWEEP -> tickPrismLaserSweep(sl, target, t);
			case ACTION_GRAVITY_WELL -> tickAbyssalGravityWell(sl, t);
			case ACTION_VOID_RIFT_AMBUSH -> tickVoidRiftAmbush(sl, target, t);
			case ACTION_PHANTOM_VORTEX -> tickPhantomWingVortex(sl, target, t);
			case ACTION_TAIL_ANCHOR_SLAM -> tickTailAnchorSlam(sl, target, t);
			case ACTION_STARLIGHT_MINE -> tickStarlightMinefield(sl, target, t);
			default -> endAction(12, false);
		}
	}

	// =========================================================================
	// SKILL 1 — TIA HỦY DIỆT LÕI TINH THỂ QUÉT NGANG (`attack_prism_laser_sweep`, 6–18b)
	// =========================================================================
	private void tickPrismLaserSweep(ServerLevel sl, @Nullable LivingEntity target, int t) {
		double floorY = sampleFloorY(sl, this.getX(), this.getY(), this.getZ());
		steerHoverVelocity(sl, this.getX(), floorY + 2.75, this.getZ(), 0.04, 0.14);

		Vec3 origin = getCrystalCorePos().add(0.0, 0.25, 0.0);

		if (t <= LASER_TELEGRAPH_TICKS) {
			// 0.70s charge: crystal_core hyper-spins glowing with END_ROD + ELECTRIC_SPARK
			if (target != null && target.isAlive() && t <= 10) {
				Vec3 d = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0).subtract(origin);
				this.laserBaseYaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90.0f;
				this.laserPitch = Mth.clamp(
					(float) (Mth.atan2(-d.y, Math.max(1.2, Math.hypot(d.x, d.z))) * Mth.RAD_TO_DEG),
					-28.0f, 44.0f
				);
			}
			this.setYRot(this.laserBaseYaw);
			this.setYBodyRot(this.laserBaseYaw);
			this.setYHeadRot(this.laserBaseYaw);

			sl.sendParticles(ParticleTypes.END_ROD, origin.x, origin.y, origin.z, 5, 0.45, 0.35, 0.45, 0.08);
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, origin.x, origin.y, origin.z, 6, 0.55, 0.40, 0.55, 0.18);

			if (t == LASER_TELEGRAPH_TICKS) {
				sl.sendParticles(ParticleTypes.FLASH, origin.x, origin.y, origin.z, 1, 0.0, 0.0, 0.0, 0.0);
				sl.playSound(null, origin.x, origin.y, origin.z, SoundEvents.WARDEN_SONIC_BOOM, this.getSoundSource(), 1.65f, 1.20f);
				GauntletEffectsS2CPacket.sendToNearby(
					sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
					origin, 0.55f, 12, 30.0f
				);
			}
			return;
		}

		if (t <= LASER_SWEEP_END_TICK) {
			// 1.10s active 16-block white-purple laser sweeping horizontally across a 75-degree arc!
			double frac = (t - LASER_TELEGRAPH_TICKS) / (double) (LASER_SWEEP_END_TICK - LASER_TELEGRAPH_TICKS);
			float curYaw = this.laserBaseYaw - 37.5f + (float) (75.0 * frac);
			this.setYRot(this.laserBaseYaw);
			this.setYBodyRot(this.laserBaseYaw);
			this.setYHeadRot(curYaw);

			Vec3 dir = Vec3.directionFromRotation(this.laserPitch, curYaw).normalize();
			Vec3 maxEnd = origin.add(dir.scale(16.0));
			BlockHitResult hit = sl.clip(new ClipContext(
				origin, maxEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
			));
			Vec3 beamEnd = (hit.getType() != HitResult.Type.MISS) ? hit.getLocation() : maxEnd;
			double len = origin.distanceTo(beamEnd);

			Vec3 upRef = Math.abs(dir.y) > 0.92 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
			Vec3 right = dir.cross(upRef).normalize();
			Vec3 perpUp = right.cross(dir).normalize();

			for (double d = 0.5; d <= len; d += 0.50) {
				Vec3 p = origin.add(dir.scale(d));
				sl.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0.04, 0.04, 0.04, 0.0);
				double ang = d * 1.25 - t * 0.72;
				Vec3 off = right.scale(Math.cos(ang) * 0.34).add(perpUp.scale(Math.sin(ang) * 0.34));
				Vec3 pSheath = p.add(off);
				sl.sendParticles(ParticleTypes.DRAGON_BREATH, pSheath.x, pSheath.y, pSheath.z, 1, 0.06, 0.06, 0.06, 0.01);
				if ((int) (d * 2.0) % 2 == 0) {
					sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x - off.x, p.y - off.y, p.z - off.z, 1, 0.08, 0.08, 0.08, 0.06);
				}
			}
			// Impact point spark splash (ZERO block destruction!)
			sl.sendParticles(ParticleTypes.END_ROD, beamEnd.x, beamEnd.y, beamEnd.z, 3, 0.22, 0.22, 0.22, 0.12);
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, beamEnd.x, beamEnd.y, beamEnd.z, 4, 0.28, 0.28, 0.28, 0.16);

			if ((t - LASER_TELEGRAPH_TICKS) % 7 == 0) {
				sl.playSound(null, origin.x, origin.y, origin.z, SoundEvents.BEACON_AMBIENT, this.getSoundSource(), 1.15f, 1.40f);
				GauntletEffectsS2CPacket.sendToNearby(
					sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
					beamEnd, 0.26f, 5, 26.0f
				);
			}

			// Continuous beam damage every 4 ticks
			if ((t - LASER_TELEGRAPH_TICKS) % 4 == 0) {
				AABB segBox = new AABB(origin, beamEnd).inflate(1.4);
				for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, segBox, this::isValidCombatTarget)) {
					Vec3 vc = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0);
					double r = 1.25 + victim.getBbWidth() * 0.45;
					if (pointToSegmentDistanceSq(vc, origin, beamEnd) <= r * r) {
						if (victim.hurt(this.damageSources().indirectMagic(this, this), 7.5f)) {
							victim.setDeltaMovement(victim.getDeltaMovement().add(dir.x * 0.28, 0.12, dir.z * 0.28));
							victim.hurtMarked = true;
						}
						sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, vc.x, vc.y, vc.z, 8, 0.30, 0.30, 0.30, 0.15);
					}
				}
			}
			return;
		}

		if (t >= LASER_TOTAL_TICKS) {
			endAction(18, false);
		}
	}

	// =========================================================================
	// SKILL 2 — HỐ ĐEN TRỌNG LỰC HƯ KHÔNG (`attack_abyssal_gravity_well`, 5–16b)
	// =========================================================================
	private void tickAbyssalGravityWell(ServerLevel sl, int t) {
		double floorY = sampleFloorY(sl, this.getX(), this.getY(), this.getZ());
		steerHoverVelocity(sl, this.getX(), floorY + 3.0, this.getZ(), 0.05, 0.16);

		Vec3 well = this.gravityWellPos;
		if (well == null) {
			endAction(12, false);
			return;
		}

		if (t <= GRAVITY_TELEGRAPH_TICKS) {
			// 0.85s suspended mid-air black-hole core (1.5b above floor, NO floor graphics!) pulling inward within 6.5b!
			double pullR = 5.2 * (1.0 - (t / (double) (GRAVITY_TELEGRAPH_TICKS + 4)));
			for (int k = 0; k < 10; k++) {
				double theta = t * 0.52 + k * (Math.PI * 0.20);
				double phi = Math.sin(t * 0.38 + k * 1.15) * 0.90;
				double px = well.x + Math.cos(theta) * Math.cos(phi) * pullR;
				double py = well.y + Math.sin(phi) * pullR * 0.72;
				double pz = well.z + Math.sin(theta) * Math.cos(phi) * pullR;
				sl.sendParticles(ParticleTypes.REVERSE_PORTAL, px, py, pz, 2, 0.12, 0.12, 0.12, 0.06);
				sl.sendParticles(ParticleTypes.PORTAL, px, py, pz, 2, 0.14, 0.14, 0.14, 0.08);
			}
			// Dark pulsating singularity heart
			sl.sendParticles(ParticleTypes.SQUID_INK, well.x, well.y, well.z, 3, 0.22, 0.22, 0.22, 0.02);
			sl.sendParticles(ParticleTypes.REVERSE_PORTAL, well.x, well.y, well.z, 4, 0.25, 0.25, 0.25, 0.04);

			// Gentle gravitational pull toward the floating black hole within 6.5 blocks
			AABB pullBox = new AABB(well, well).inflate(6.5, 4.5, 6.5);
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, pullBox, this::isValidCombatTarget)) {
				Vec3 toWell = well.subtract(victim.position().add(0.0, victim.getBbHeight() * 0.45, 0.0));
				double dist = toWell.length();
				if (dist > 0.65 && dist <= 6.5) {
					double strength = 0.09 + 0.06 * (1.0 - dist / 6.5);
					Vec3 pull = toWell.normalize().scale(strength);
					victim.setDeltaMovement(victim.getDeltaMovement().add(pull.x, Mth.clamp(pull.y * 0.4, -0.05, 0.08), pull.z));
					victim.hurtMarked = true;
				}
			}

			if (t == GRAVITY_TELEGRAPH_TICKS) {
				// Implosion collapse! SONIC_BOOM + DRAGON_BREATH + WARDEN_SONIC_BOOM (pitch 0.75f) + camera shake!
				sl.sendParticles(ParticleTypes.SONIC_BOOM, well.x, well.y, well.z, 1, 0.0, 0.0, 0.0, 0.0);
				sl.sendParticles(ParticleTypes.DRAGON_BREATH, well.x, well.y, well.z, 42, 2.2, 1.5, 2.2, 0.12);
				sl.sendParticles(ParticleTypes.END_ROD, well.x, well.y, well.z, 26, 1.8, 1.2, 1.8, 0.18);
				sl.playSound(null, well.x, well.y, well.z, SoundEvents.WARDEN_SONIC_BOOM, this.getSoundSource(), 1.80f, 0.75f);
				GauntletEffectsS2CPacket.sendToNearby(
					sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
					well, 0.78f, 14, 30.0f
				);

				AABB blastBox = new AABB(well, well).inflate(6.5, 4.5, 6.5);
				for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, blastBox, this::isValidCombatTarget)) {
					double dist = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0).distanceTo(well);
					if (dist <= 6.5) {
						float falloff = (float) Mth.clamp(1.0 - (dist / 9.5), 0.55, 1.0);
						if (victim.hurt(this.damageSources().indirectMagic(this, this), 18.0f * falloff)) {
							Vec3 out = victim.position().subtract(well);
							Vec3 flatOut = new Vec3(out.x, 0.0, out.z);
							Vec3 push = flatOut.lengthSqr() > 0.04 ? flatOut.normalize() : Vec3.directionFromRotation(0.0f, this.getYRot());
							victim.setDeltaMovement(push.x * 1.75, 0.55, push.z * 1.75);
							victim.hurtMarked = true;
						}
					}
				}
			}
			return;
		}

		if (t >= GRAVITY_TOTAL_TICKS) {
			this.gravityWellPos = null;
			endAction(18, false);
		}
	}

	// =========================================================================
	// SKILL 3 — LẶN KHE NỨT & ĐÂM XUYÊN BẤT NGỜ (`attack_void_rift_ambush`, 8–18b)
	// =========================================================================
	private void tickVoidRiftAmbush(ServerLevel sl, @Nullable LivingEntity target, int t) {
		if (t < AMBUSH_DIVE_TICKS) {
			// 0.55s tuck dive into dark ink & portal rift!
			sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.2, this.getZ(), 14, 1.4, 0.8, 1.4, 0.14);
			sl.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 1.1, this.getZ(), 10, 1.1, 0.6, 1.1, 0.06);
			this.setDeltaMovement(this.getDeltaMovement().scale(0.65));
			return;
		}

		if (t == AMBUSH_DIVE_TICKS) {
			// Safely teleport to a collision-free flank/rear position 7–9b from target!
			sl.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 1.1, this.getZ(), 24, 1.5, 0.9, 1.5, 0.08);
			sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.1, this.getZ(), 28, 1.6, 0.9, 1.6, 0.16);

			Vec3 dest = findSafeAmbushPos(sl, target);
			if (dest != null) {
				this.setPos(dest.x, dest.y, dest.z);
				this.setDeltaMovement(Vec3.ZERO);
			}
			this.ambushFloorY = sampleFloorY(sl, this.getX(), this.getY(), this.getZ());
			this.ambushLungeDir = computeFlatDirToTarget(target);
			if (target != null && target.isAlive()) {
				faceEntitySmooth(target, 180.0f);
			}
			sl.playSound(null, this.blockPosition(), SoundEvents.SHULKER_TELEPORT, this.getSoundSource(), 1.50f, 0.68f);
			sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.2, this.getZ(), 26, 1.5, 0.9, 1.5, 0.16);
			return;
		}

		if (t <= AMBUSH_WARN_END_TICK) {
			// 0.45s crisp vertical END_ROD telegraph column (NO floor graphics!) before skewering lunge!
			if (target != null && target.isAlive()) {
				faceEntitySmooth(target, 45.0f);
				this.ambushLungeDir = computeFlatDirToTarget(target);
			}
			this.setDeltaMovement(Vec3.ZERO);
			for (double hy = 0.2; hy <= 5.6; hy += 0.65) {
				sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.ambushFloorY + hy, this.getZ(), 2, 0.12, 0.08, 0.12, 0.01);
			}
			if (t == AMBUSH_WARN_END_TICK) {
				sl.playSound(null, this.blockPosition(), SoundEvents.PHANTOM_SWOOP, this.getSoundSource(), 1.85f, 0.50f);
				GauntletEffectsS2CPacket.sendToNearby(
					sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
					this.position(), 0.42f, 8, 28.0f
				);
			}
			return;
		}

		if (t <= AMBUSH_LUNGE_END_TICK) {
			// 0.60s explosive horn-and-stinger skewer lunge straight through target!
			double safeY = clampFlightY(sl, this.getX(), this.ambushFloorY + 1.50, this.getZ(), 1.5);
			double vy = Mth.clamp((safeY - this.getY()) * 0.28, -0.35, 0.30);

			Vec3 nextPos = this.position().add(this.ambushLungeDir.scale(1.18));
			Vec3 clamped = clampToArenaXZ(nextPos.x, nextPos.y, nextPos.z);
			Vec3 step = clamped.subtract(this.position());
			double speed = step.horizontalDistanceSqr() > 0.04 ? 1.15 : 0.10;
			Vec3 hDir = step.horizontalDistanceSqr() > 1.0E-4
				? new Vec3(step.x, 0.0, step.z).normalize()
				: this.ambushLungeDir;

			this.setDeltaMovement(hDir.x * speed, vy, hDir.z * speed);
			float yaw = (float) (Mth.atan2(hDir.z, hDir.x) * Mth.RAD_TO_DEG) - 90.0f;
			this.setYRot(yaw);
			this.setYBodyRot(yaw);
			this.setYHeadRot(yaw);

			// Dense lance piercing streak (END_ROD + DRAGON_BREATH)
			Vec3 nose = this.position().add(0.0, 1.15, 0.0).add(hDir.scale(2.5));
			sl.sendParticles(ParticleTypes.END_ROD, nose.x, nose.y, nose.z, 5, 0.25, 0.22, 0.25, 0.04);
			sl.sendParticles(ParticleTypes.DRAGON_BREATH, this.getX(), this.getY() + 1.15, this.getZ(), 8, 0.95, 0.45, 0.95, 0.04);

			AABB pierceBox = this.getBoundingBox().inflate(1.6, 0.8, 1.6);
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, pierceBox, this::isValidCombatTarget)) {
				if (this.ambushHitSet.add(victim.getUUID())) {
					if (victim.hurt(this.damageSources().mobAttack(this), 18.0f)) {
						victim.setDeltaMovement(hDir.x * 1.55, 0.44, hDir.z * 1.55);
						victim.hurtMarked = true;
					}
					sl.sendParticles(ParticleTypes.DRAGON_BREATH, victim.getX(), victim.getY() + 1.0, victim.getZ(), 18, 0.55, 0.45, 0.55, 0.08);
					sl.sendParticles(ParticleTypes.END_ROD, victim.getX(), victim.getY() + 1.0, victim.getZ(), 12, 0.40, 0.35, 0.40, 0.14);
					sl.playSound(null, victim.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, this.getSoundSource(), 1.45f, 0.72f);
					GauntletEffectsS2CPacket.sendToNearby(
						sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
						victim.position(), 0.58f, 10, 28.0f
					);
				}
			}
			return;
		}

		this.setDeltaMovement(this.getDeltaMovement().scale(0.65));
		if (t >= AMBUSH_TOTAL_TICKS) {
			endAction(18, true);
		}
	}

	@Nullable
	private Vec3 findSafeAmbushPos(ServerLevel sl, @Nullable LivingEntity target) {
		if (target == null || !target.isAlive()) return null;
		float targetLookYaw = target.getYRot();
		// Try behind target (+180 deg) and both flanks (+115 deg, -115 deg, +85 deg, -85 deg) at 7.5–9.0b!
		float[] angleOffsets = {180.0f, 120.0f, -120.0f, 85.0f, -85.0f, 150.0f, -150.0f};
		double[] radii = {8.2, 7.2, 9.0};

		for (double r : radii) {
			for (float off : angleOffsets) {
				Vec3 dir = Vec3.directionFromRotation(0.0f, targetLookYaw + off).normalize();
				double cx = target.getX() + dir.x * r;
				double cz = target.getZ() + dir.z * r;
				Vec3 clamped = clampToArenaXZ(cx, target.getY(), cz);
				double fy = sampleFloorY(sl, clamped.x, target.getY(), clamped.z);
				double cy = clampFlightY(sl, clamped.x, fy + 1.75, clamped.z, 2.0);
				AABB testBox = this.getType().getDimensions().makeBoundingBox(clamped.x, cy, clamped.z);
				if (sl.noCollision(this, testBox)) {
					return new Vec3(clamped.x, cy, clamped.z);
				}
			}
		}
		return null;
	}

	// =========================================================================
	// SKILL 4 — LỐC XOÁY SONG CÁNH TINH VÂN (`attack_phantom_wing_vortex`, 4–14b)
	// =========================================================================
	private void tickPhantomWingVortex(ServerLevel sl, @Nullable LivingEntity target, int t) {
		if (target != null && target.isAlive()) {
			faceEntitySmooth(target, 24.0f);
		}
		double floorY = sampleFloorY(sl, this.getX(), this.getY(), this.getZ());
		steerHoverVelocity(sl, this.getX(), floorY + 2.8, this.getZ(), 0.08, 0.16);

		if (t < VORTEX_TELEGRAPH_TICKS) {
			if (t % 3 == 0) {
				for (int side : new int[]{-1, 1}) {
					Vec3 wp = getWingEdgePos(this.getYRot(), side, 3.4, 0.3);
					sl.sendParticles(ParticleTypes.GUST, wp.x, wp.y, wp.z, 1, 0.30, 0.25, 0.30, 0.04);
					sl.sendParticles(ParticleTypes.PORTAL, wp.x, wp.y, wp.z, 5, 0.35, 0.30, 0.35, 0.08);
				}
			}
			return;
		}

		if (t == VORTEX_TELEGRAPH_TICKS) {
			// Launch 2 mobile 3D cosmic cyclones (4b tall) weaving in zigzag toward target for 1.8s (36t)!
			Vec3 baseDir = computeFlatDirToTarget(target);
			sl.playSound(null, this.blockPosition(), SoundEvents.PHANTOM_SWOOP, this.getSoundSource(), 1.65f, 0.55f);
			sl.playSound(null, this.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), this.getSoundSource(), 1.55f, 0.65f);

			for (int side : new int[]{-1, 1}) {
				Vec3 spawnWing = getWingEdgePos(this.getYRot(), side, 3.0, -0.5);
				double sFloor = sampleFloorY(sl, spawnWing.x, this.getY(), spawnWing.z);
				Vec3 dir = rotateYaw(baseDir, side * 12.0f * Mth.DEG_TO_RAD);
				this.activeVortices.add(new MovingVortexState(
					new Vec3(spawnWing.x, sFloor + 0.2, spawnWing.z),
					dir,
					side,
					target != null ? target.getUUID() : null
				));
			}
		}

		if (t >= VORTEX_TOTAL_TICKS) {
			endAction(18, false);
		}
	}

	private void tickMovingVortices(ServerLevel sl) {
		if (this.activeVortices.isEmpty()) return;

		Iterator<MovingVortexState> it = this.activeVortices.iterator();
		while (it.hasNext()) {
			MovingVortexState v = it.next();
			v.ticks++;
			if (v.ticks > 36) { // 1.80s active cyclone lifetime!
				it.remove();
				continue;
			}

			// Gently home + weave in sinusoidal zigzag toward target!
			if (v.targetUuid != null && sl.getEntity(v.targetUuid) instanceof LivingEntity tgt && tgt.isAlive()) {
				Vec3 toT = new Vec3(tgt.getX() - v.pos.x, 0.0, tgt.getZ() - v.pos.z);
				if (toT.lengthSqr() > 1.0) {
					v.dir = v.dir.lerp(toT.normalize(), 0.06).normalize();
				}
			}
			Vec3 perp = new Vec3(-v.dir.z, 0.0, v.dir.x);
			double zig = Math.sin(v.ticks * 0.42) * 0.34 * v.phaseSign;
			Vec3 moveVec = v.dir.scale(0.46).add(perp.scale(zig));
			Vec3 nextXZ = v.pos.add(moveVec.x, 0.0, moveVec.z);

			// Stop cleanly if hitting solid wall
			BlockHitResult wallHit = sl.clip(new ClipContext(
				v.pos.add(0.0, 1.4, 0.0), nextXZ.add(0.0, 1.4, 0.0),
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
			));
			if (wallHit.getType() != HitResult.Type.MISS) {
				sl.sendParticles(ParticleTypes.GUST, v.pos.x, v.pos.y + 1.5, v.pos.z, 2, 0.4, 0.6, 0.4, 0.06);
				it.remove();
				continue;
			}

			double fy = sampleFloorY(sl, nextXZ.x, v.pos.y + 1.0, nextXZ.z);
			v.pos = new Vec3(nextXZ.x, fy, nextXZ.z);

			// Render 4-block tall spinning 3D cyclone funnel (GUST + PORTAL + DRAGON_BREATH, zero flat floor ring!)
			for (int h = 0; h < 6; h++) {
				double yOff = 0.45 + h * 0.68;
				double rad = 0.45 + h * 0.24;
				double ang = v.ticks * 0.85 + h * 1.15;
				double px = v.pos.x + Math.cos(ang) * rad;
				double pz = v.pos.z + Math.sin(ang) * rad;
				sl.sendParticles(ParticleTypes.DRAGON_BREATH, px, v.pos.y + yOff, pz, 1, 0.12, 0.12, 0.12, 0.02);
				sl.sendParticles(ParticleTypes.PORTAL, v.pos.x - Math.cos(ang) * rad, v.pos.y + yOff, v.pos.z - Math.sin(ang) * rad, 2, 0.14, 0.14, 0.14, 0.06);
			}
			if (v.ticks % 4 == 0) {
				sl.sendParticles(ParticleTypes.GUST, v.pos.x, v.pos.y + 1.8, v.pos.z, 1, 0.35, 0.70, 0.35, 0.04);
			}
			if (v.ticks % 9 == 0) {
				sl.playSound(null, v.pos.x, v.pos.y + 1.5, v.pos.z, SoundEvents.PHANTOM_FLAP, this.getSoundSource(), 0.75f, 0.65f);
			}

			// Continuous whirlwind lift & damage every 5 ticks
			if (v.ticks % 5 == 0) {
				AABB cycBox = new AABB(v.pos.x - 1.65, v.pos.y, v.pos.z - 1.65, v.pos.x + 1.65, v.pos.y + 4.2, v.pos.z + 1.65);
				for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, cycBox, this::isValidCombatTarget)) {
					if (victim.hurt(this.damageSources().indirectMagic(this, this), 6.5f)) {
						victim.setDeltaMovement(
							victim.getDeltaMovement().x * 0.6 + moveVec.x * 0.45,
							0.44,
							victim.getDeltaMovement().z * 0.6 + moveVec.z * 0.45
						);
						victim.hurtMarked = true;
					}
				}
			}
		}
	}

	// =========================================================================
	// SKILL 5 — LỘN NHÀO GIÁNG ĐUÔI & 3 RÃNH NỨT HƯ KHÔNG (`attack_tail_anchor_slam`, 0–9b)
	// =========================================================================
	private void tickTailAnchorSlam(ServerLevel sl, @Nullable LivingEntity target, int t) {
		if (target != null && target.isAlive() && t <= SLAM_TELEGRAPH_TICKS) {
			faceEntitySmooth(target, 32.0f);
		}
		double floorY = sampleFloorY(sl, this.getX(), this.getY(), this.getZ());

		if (t <= SLAM_TELEGRAPH_TICKS) {
			// 0.55s vertical aerial flip/rear-up charging tail_stinger!
			steerHoverVelocity(sl, this.getX(), floorY + 3.6, this.getZ(), 0.06, 0.24);
			Vec3 stinger = this.position().add(0.0, 2.8, 0.0);
			sl.sendParticles(ParticleTypes.DRAGON_BREATH, stinger.x, stinger.y, stinger.z, 6, 0.40, 0.40, 0.40, 0.04);
			sl.sendParticles(ParticleTypes.END_ROD, stinger.x, stinger.y, stinger.z, 3, 0.25, 0.25, 0.25, 0.04);
			return;
		}

		if (t < SLAM_IMPACT_TICK) {
			steerHoverVelocity(sl, this.getX(), floorY + 1.45, this.getZ(), 0.08, 0.36);
			return;
		}

		if (t == SLAM_IMPACT_TICK) {
			// Crushing tail anchor slam + 3 fan rift lanes across 50 deg (-25, 0, +25 deg), 9b length!
			Vec3 fwd = computeFlatDirToTarget(target);
			Vec3 slamPt = this.position().add(fwd.scale(2.4));
			double sFloor = sampleFloorY(sl, slamPt.x, this.getY(), slamPt.z);
			Vec3 groundOrigin = new Vec3(slamPt.x, sFloor, slamPt.z);

			sl.playSound(null, groundOrigin.x, groundOrigin.y, groundOrigin.z, SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 1.65f, 0.70f);
			sl.playSound(null, groundOrigin.x, groundOrigin.y, groundOrigin.z, SoundEvents.AMETHYST_CLUSTER_BREAK, this.getSoundSource(), 1.50f, 0.60f);
			GauntletEffectsS2CPacket.sendToNearby(
				sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
				groundOrigin, 0.72f, 12, 28.0f
			);
			sl.sendParticles(PURPUR_DEBRIS, groundOrigin.x, groundOrigin.y + 0.6, groundOrigin.z, 22, 0.9, 0.5, 0.9, 0.22);
			sl.sendParticles(OBSIDIAN_DEBRIS, groundOrigin.x, groundOrigin.y + 0.6, groundOrigin.z, 18, 0.9, 0.5, 0.9, 0.20);

			// Immediate close slam hit
			AABB slamBox = new AABB(groundOrigin, groundOrigin).inflate(3.2, 2.5, 3.2);
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, slamBox, this::isValidCombatTarget)) {
				if (victim.hurt(this.damageSources().mobAttack(this), 16.0f)) {
					victim.setDeltaMovement(fwd.x * 1.15, 0.68, fwd.z * 1.15);
					victim.hurtMarked = true;
				}
			}

			// Launch 3 traveling 9-block ground rift lanes across 50-degree fan!
			float[] fanDeg = {-25.0f, 0.0f, 25.0f};
			for (float deg : fanDeg) {
				Vec3 laneDir = rotateYaw(fwd, deg * Mth.DEG_TO_RAD);
				this.activeRiftWaves.add(new GroundRiftWaveState(groundOrigin, laneDir));
			}
			return;
		}

		if (t >= SLAM_TOTAL_TICKS) {
			endAction(18, true);
		}
	}

	private void tickGroundRiftWaves(ServerLevel sl) {
		if (this.activeRiftWaves.isEmpty()) return;

		Iterator<GroundRiftWaveState> it = this.activeRiftWaves.iterator();
		while (it.hasNext()) {
			GroundRiftWaveState r = it.next();
			r.step++;
			if (r.step > 9) { // 9-block ground wave length
				it.remove();
				continue;
			}

			Vec3 pt = r.origin.add(r.dir.scale(r.step * 1.0));
			double gy = sampleFloorY(sl, pt.x, r.origin.y + 1.5, pt.z);

			// Vertical 3D erupting rift plume (DRAGON_BREATH + END_ROD + Purpur/Obsidian debris — ZERO block breaks!)
			for (double hy = 0.2; hy <= 2.6; hy += 0.6) {
				sl.sendParticles(ParticleTypes.DRAGON_BREATH, pt.x, gy + hy, pt.z, 2, 0.20, 0.14, 0.20, 0.03);
				sl.sendParticles(ParticleTypes.END_ROD, pt.x, gy + hy, pt.z, 1, 0.12, 0.10, 0.12, 0.02);
			}
			sl.sendParticles(PURPUR_DEBRIS, pt.x, gy + 0.5, pt.z, 6, 0.30, 0.45, 0.30, 0.16);
			sl.sendParticles(OBSIDIAN_DEBRIS, pt.x, gy + 0.5, pt.z, 5, 0.30, 0.40, 0.30, 0.14);

			if (r.step % 3 == 1) {
				sl.playSound(null, pt.x, gy + 0.5, pt.z, SoundEvents.AMETHYST_BLOCK_BREAK, this.getSoundSource(), 0.85f, 0.72f);
			}

			AABB colBox = new AABB(pt.x - 1.25, gy, pt.z - 1.25, pt.x + 1.25, gy + 3.2, pt.z + 1.25);
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, colBox, this::isValidCombatTarget)) {
				if (r.hitEntities.add(victim.getUUID())) {
					if (victim.hurt(this.damageSources().indirectMagic(this, this), 14.5f)) {
						victim.setDeltaMovement(r.dir.x * 0.85, 0.68, r.dir.z * 0.85);
						victim.hurtMarked = true;
					}
				}
			}
		}
	}

	// =========================================================================
	// SKILL 6 — RẢI MÌN TINH THỂ HƯ KHÔNG (`attack_starlight_minefield`, 4–14b)
	// =========================================================================
	private void tickStarlightMinefield(ServerLevel sl, @Nullable LivingEntity target, int t) {
		double floorY = sampleFloorY(sl, this.getX(), this.getY(), this.getZ());
		if (target != null && target.isAlive()) {
			// Fast banked orbit swoop around target sowing 6 hovering crystal orbs!
			Vec3 toBoss = this.position().subtract(target.position());
			Vec3 flat = new Vec3(toBoss.x, 0.0, toBoss.z);
			Vec3 out = flat.lengthSqr() > 0.25 ? flat.normalize() : new Vec3(1.0, 0.0, 0.0);
			Vec3 tang = new Vec3(-out.z * this.mineOrbitDir, 0.0, out.x * this.mineOrbitDir);
			Vec3 orbitPt = target.position().add(out.scale(6.2)).add(tang.scale(4.6));
			steerHoverVelocity(sl, orbitPt.x, floorY + 2.45, orbitPt.z, 0.58, 0.20);
			faceEntitySmooth(target, 28.0f);
		} else {
			steerHoverVelocity(sl, this.getX(), floorY + 2.5, this.getZ(), 0.12, 0.16);
		}

		if (t < MINE_TELEGRAPH_TICKS) {
			if (t % 3 == 0) {
				Vec3 cry = getCrystalCorePos();
				sl.sendParticles(ParticleTypes.END_ROD, cry.x, cry.y, cry.z, 4, 0.35, 0.25, 0.35, 0.06);
			}
			return;
		}

		// Sow 6 hovering purple crystal mines at player chest height every 3 ticks (t = 11, 14, 17, 20, 23, 26)
		if (this.minesPlacedCount < 6 && (t - MINE_TELEGRAPH_TICKS - 1) % 3 == 0) {
			this.minesPlacedCount++;
			double myFloor = sampleFloorY(sl, this.getX(), this.getY(), this.getZ());
			Vec3 dropPos = new Vec3(this.getX(), myFloor + 1.35, this.getZ());
			this.activeCrystalMines.add(new CrystalMineState(dropPos));

			sl.sendParticles(ParticleTypes.END_ROD, dropPos.x, dropPos.y, dropPos.z, 8, 0.28, 0.28, 0.28, 0.06);
			sl.playSound(null, dropPos.x, dropPos.y, dropPos.z, SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.15f, 1.05f + this.minesPlacedCount * 0.08f);
		}

		if (t >= MINE_TOTAL_TICKS) {
			endAction(18, false);
		}
	}

	private void tickCrystalMines(ServerLevel sl) {
		if (this.activeCrystalMines.isEmpty()) return;

		Iterator<CrystalMineState> it = this.activeCrystalMines.iterator();
		while (it.hasNext()) {
			CrystalMineState m = it.next();
			m.ticks++;

			// Orbiting bright warning orb (END_ROD + PORTAL spinning clearly at chest height)
			double spin = m.ticks * 0.45;
			double rx = Math.cos(spin) * 0.55;
			double rz = Math.sin(spin) * 0.55;
			sl.sendParticles(ParticleTypes.END_ROD, m.pos.x + rx, m.pos.y, m.pos.z + rz, 1, 0.04, 0.04, 0.04, 0.0);
			sl.sendParticles(ParticleTypes.PORTAL, m.pos.x - rx, m.pos.y, m.pos.z - rz, 2, 0.14, 0.14, 0.14, 0.05);

			// Proximity trigger (< 2.0b after 6t arming grace) OR 1.4s (28t) fuse!
			boolean proxTriggered = false;
			if (m.ticks >= 6) {
				AABB trigBox = new AABB(m.pos, m.pos).inflate(2.0);
				for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, trigBox, this::isValidCombatTarget)) {
					if (e.position().add(0.0, e.getBbHeight() * 0.5, 0.0).distanceToSqr(m.pos) <= 2.0 * 2.0) {
						proxTriggered = true;
						break;
					}
				}
			}

			if (proxTriggered || m.ticks >= 28) {
				// Detonate: FIREWORK + DRAGON_BREATH + SHULKER_BULLET_HIT (pitch 0.65f), 2.5b AOE + 1.5s BLINDNESS!
				sl.sendParticles(ParticleTypes.FIREWORK, m.pos.x, m.pos.y, m.pos.z, 18, 0.45, 0.45, 0.45, 0.16);
				sl.sendParticles(ParticleTypes.DRAGON_BREATH, m.pos.x, m.pos.y, m.pos.z, 22, 0.70, 0.60, 0.70, 0.08);
				sl.playSound(null, m.pos.x, m.pos.y, m.pos.z, SoundEvents.SHULKER_BULLET_HIT, this.getSoundSource(), 1.45f, 0.65f);

				AABB aoeBox = new AABB(m.pos, m.pos).inflate(2.5);
				for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, aoeBox, this::isValidCombatTarget)) {
					if (victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0).distanceToSqr(m.pos) <= 2.6 * 2.6) {
						if (victim.hurt(this.damageSources().indirectMagic(this, this), 12.5f)) {
							victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0)); // 1.5s mild blindness
							Vec3 out = victim.position().subtract(m.pos);
							Vec3 flatOut = new Vec3(out.x, 0.0, out.z);
							Vec3 push = flatOut.lengthSqr() > 0.02 ? flatOut.normalize() : Vec3.ZERO;
							victim.setDeltaMovement(victim.getDeltaMovement().add(push.x * 0.75, 0.30, push.z * 0.75));
							victim.hurtMarked = true;
						}
					}
				}
				it.remove();
			}
		}
	}

	private static double pointToSegmentDistanceSq(Vec3 p, Vec3 a, Vec3 b) {
		Vec3 ab = b.subtract(a);
		double lenSq = ab.lengthSqr();
		if (lenSq < 1.0E-6) return p.distanceToSqr(a);
		double proj = Mth.clamp(p.subtract(a).dot(ab) / lenSq, 0.0, 1.0);
		return p.distanceToSqr(a.add(ab.scale(proj)));
	}

	private static Vec3 rotateYaw(Vec3 v, float rad) {
		double c = Math.cos(rad);
		double s = Math.sin(rad);
		return new Vec3(v.x * c - v.z * s, v.y, v.x * s + v.z * c).normalize();
	}

	private Vec3 computeFlatDirToTarget(@Nullable LivingEntity target) {
		if (target != null && target.isAlive()) {
			Vec3 d = new Vec3(target.getX() - this.getX(), 0.0, target.getZ() - this.getZ());
			if (d.lengthSqr() > 1.0E-4) return d.normalize();
		}
		return Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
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
	// VOID CITADEL BOSS CHAMBER ARENA SEALING & UNLOCKING
	// =========================================================================
	private void tickVoidCitadelArena(ServerLevel sl) {
		AABB arenaBox = getBossBarArenaBox();
		if (arenaBox == null) return;

		List<ServerPlayer> insidePlayers = sl.getEntitiesOfClass(
			ServerPlayer.class, arenaBox,
			p -> p.isAlive() && !p.isCreative() && !p.isSpectator()
		);

		if (!this.arenaLocked && !insidePlayers.isEmpty()) {
			lockVoidCitadelArena(sl, insidePlayers);
		} else if (this.arenaLocked && insidePlayers.isEmpty()) {
			unlockVoidCitadelArena(sl, false);
			this.setTarget(null);
			if (this.getHealth() < this.getMaxHealth()) {
				this.setHealth(this.getMaxHealth());
			}
			if (this.homePos != null) {
				this.moveTo(this.homePos.getX() + 0.5, this.homePos.getY() + 0.8, this.homePos.getZ() + 0.5, this.getYRot(), 0.0f);
			}
		}

		if (this.arenaMin != null && this.arenaMax != null && !arenaBox.inflate(1.5).contains(this.position())) {
			Vec3 clamped = clampToArenaXZ(this.getX(), this.getY(), this.getZ());
			double safeY = clampFlightY(sl, clamped.x, this.getY(), clamped.z, 2.0);
			this.setPos(clamped.x, safeY, clamped.z);
		}
	}

	private void lockVoidCitadelArena(ServerLevel sl, List<ServerPlayer> players) {
		this.arenaLocked = true;
		for (BlockPos p : this.gateInnerBlocks) {
			if (sl.getBlockState(p).isAir()) sl.setBlock(p, Blocks.IRON_BARS.defaultBlockState(), 3);
		}
		for (BlockPos p : this.gateOuterBlocks) {
			if (sl.getBlockState(p).isAir()) sl.setBlock(p, Blocks.BARRIER.defaultBlockState(), 3);
		}
		for (BlockPos p : this.chestSealBlocks) {
			if (sl.getBlockState(p).isAir()) sl.setBlock(p, Blocks.BARRIER.defaultBlockState(), 3);
		}
		Component msg = Component.translatable("message.chroniclekeeps.void_citadel.arena_locked");
		for (ServerPlayer sp : players) sp.sendSystemMessage(msg);
		// Deep Elder Guardian abyssal resonance (ZERO Dragon sounds!)
		sl.playSound(null, this.blockPosition(), SoundEvents.ELDER_GUARDIAN_CURSE, this.getSoundSource(), 1.40f, 0.55f);
	}

	private void unlockVoidCitadelArena(ServerLevel sl, boolean defeated) {
		this.arenaLocked = false;
		for (BlockPos p : this.gateInnerBlocks) {
			if (sl.getBlockState(p).is(Blocks.IRON_BARS)) sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
		}
		for (BlockPos p : this.gateOuterBlocks) {
			if (sl.getBlockState(p).is(Blocks.BARRIER)) sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
		}
		if (defeated && !this.vaultUnlocked) {
			this.vaultUnlocked = true;
			for (BlockPos p : this.chestSealBlocks) {
				if (sl.getBlockState(p).is(Blocks.BARRIER)) sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
			}
			sl.playSound(null, this.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, this.getSoundSource(), 1.20f, 1.05f);
			AABB box = getBossBarArenaBox();
			if (box != null) {
				Component msg = Component.translatable("message.chroniclekeeps.void_citadel.arena_unlocked");
				for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, box.inflate(10.0))) {
					sp.sendSystemMessage(msg);
				}
			}
		}
	}

	@Override
	protected void tickDeath() {
		++this.deathTime;
		if (this.level() instanceof ServerLevel sl) {
			if (this.deathTime % 4 == 0) {
				sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.2, this.getZ(), 18, 2.0, 0.9, 2.0, 0.14);
				sl.sendParticles(ParticleTypes.DRAGON_BREATH, this.getX(), this.getY() + 1.3, this.getZ(), 12, 1.8, 0.8, 1.8, 0.08);
			}
			if (this.deathTime == 34) {
				Vec3 cry = getCrystalCorePos();
				sl.sendParticles(ParticleTypes.DRAGON_BREATH, cry.x, cry.y, cry.z, 50, 2.4, 1.2, 2.4, 0.12);
				sl.sendParticles(ParticleTypes.PORTAL, cry.x, cry.y, cry.z, 40, 2.2, 1.1, 2.2, 0.16);
				sl.sendParticles(ParticleTypes.END_ROD, cry.x, cry.y, cry.z, 32, 1.8, 1.0, 1.8, 0.18);
				sl.sendParticles(ParticleTypes.FLASH, cry.x, cry.y, cry.z, 1, 0.0, 0.0, 0.0, 0.0);
				sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_DEACTIVATE, this.getSoundSource(), 1.65f, 0.60f);
			}
		}
		if (this.deathTime >= 36 && !this.level().isClientSide && !this.isRemoved()) {
			this.level().broadcastEntityEvent(this, (byte) 60);
			this.remove(RemovalReason.KILLED);
		}
	}

	@Override
	public void die(DamageSource source) {
		this.entityData.set(DATA_ACTION_STATE, ACTION_NONE);
		this.entityData.set(DATA_DASHING, false);
		this.activeVortices.clear();
		this.activeRiftWaves.clear();
		this.activeCrystalMines.clear();
		this.setNoGravity(false);
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_DEACTIVATE, this.getSoundSource(), 1.50f, 0.60f);
			sl.sendParticles(ParticleTypes.DRAGON_BREATH, this.getX(), this.getY() + 1.4, this.getZ(), 28, 1.8, 0.9, 1.8, 0.12);
			sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.4, this.getZ(), 28, 1.8, 0.9, 1.8, 0.16);
			if (this.arenaConfigured) {
				unlockVoidCitadelArena(sl, true);
			}
		}
		super.die(source);
	}

	// =========================================================================
	// ABYSSAL VOID-RAY SOUNDSCAPE (100% ELDER GUARDIAN + PHANTOM + AMETHYST + BEACON — ZERO DRAGON!)
	// =========================================================================
	@Override
	protected SoundEvent getAmbientSound() { return SoundEvents.ELDER_GUARDIAN_AMBIENT; }

	@Override
	protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.ELDER_GUARDIAN_HURT; }

	@Override
	protected SoundEvent getDeathSound() { return SoundEvents.ELDER_GUARDIAN_DEATH; }

	@Override
	protected float getSoundVolume() { return 1.40f; }

	@Override
	public float getVoicePitch() {
		if (this.isDeadOrDying()) return 0.45f;
		return 0.48f + this.getRandom().nextFloat() * 0.12f; // 0.48f–0.60f deep abyssal resonance
	}

	// =========================================================================
	// GECKOLIB 4 ANIMATION CONTROLLER (6 NEW ATTACK CLIPS, ZERO KEYFRAMES ON `head`)
	// =========================================================================
	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "main_controller", 4, state -> {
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
					case ACTION_PRISM_LASER_SWEEP -> state.setAndContinue(ANIM_LASER_SWEEP);
					case ACTION_GRAVITY_WELL -> state.setAndContinue(ANIM_GRAVITY_WELL);
					case ACTION_VOID_RIFT_AMBUSH -> state.setAndContinue(ANIM_RIFT_AMBUSH);
					case ACTION_PHANTOM_VORTEX -> state.setAndContinue(ANIM_PHANTOM_VORTEX);
					case ACTION_TAIL_ANCHOR_SLAM -> state.setAndContinue(ANIM_TAIL_SLAM);
					case ACTION_STARLIGHT_MINE -> state.setAndContinue(ANIM_STARLIGHT_MINE);
					default -> state.setAndContinue(ANIM_IDLE);
				};
			}
			if (this.isDashing()) {
				return state.setAndContinue(ANIM_DASH);
			}
			if (this.getDeltaMovement().horizontalDistanceSqr() > 0.010 || state.isMoving()) {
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
		tag.putBoolean("VaultUnlocked", this.vaultUnlocked);
		if (this.homePos != null) tag.put("HomePos", NbtUtils.writeBlockPos(this.homePos));
		if (this.arenaMin != null) tag.put("ArenaMin", NbtUtils.writeBlockPos(this.arenaMin));
		if (this.arenaMax != null) tag.put("ArenaMax", NbtUtils.writeBlockPos(this.arenaMax));
		tag.put("GateInner", writePosList(this.gateInnerBlocks));
		tag.put("GateOuter", writePosList(this.gateOuterBlocks));
		tag.put("ChestSeals", writePosList(this.chestSealBlocks));
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.arenaConfigured = tag.getBoolean("ArenaConfigured");
		this.arenaLocked = tag.getBoolean("ArenaLocked");
		this.vaultUnlocked = tag.getBoolean("VaultUnlocked");
		this.homePos = NbtUtils.readBlockPos(tag, "HomePos").orElse(null);
		this.arenaMin = NbtUtils.readBlockPos(tag, "ArenaMin").orElse(null);
		this.arenaMax = NbtUtils.readBlockPos(tag, "ArenaMax").orElse(null);
		readPosList(tag.getList("GateInner", Tag.TAG_INT_ARRAY), this.gateInnerBlocks);
		readPosList(tag.getList("GateOuter", Tag.TAG_INT_ARRAY), this.gateOuterBlocks);
		readPosList(tag.getList("ChestSeals", Tag.TAG_INT_ARRAY), this.chestSealBlocks);
		this.entityData.set(DATA_ACTION_STATE, ACTION_NONE);
		this.entityData.set(DATA_DASHING, false);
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
	// ACTIVE SERVER-SIDE 3D HAZARD STATE HOLDERS
	// =========================================================================
	private static final class MovingVortexState {
		Vec3 pos;
		Vec3 dir;
		final int phaseSign;
		@Nullable
		final UUID targetUuid;
		int ticks = 0;

		MovingVortexState(Vec3 pos, Vec3 dir, int phaseSign, @Nullable UUID targetUuid) {
			this.pos = pos;
			this.dir = dir;
			this.phaseSign = phaseSign;
			this.targetUuid = targetUuid;
		}
	}

	private static final class GroundRiftWaveState {
		final Vec3 origin;
		final Vec3 dir;
		int step = 0;
		final Set<UUID> hitEntities = new HashSet<>();

		GroundRiftWaveState(Vec3 origin, Vec3 dir) {
			this.origin = origin;
			this.dir = dir;
		}
	}

	private static final class CrystalMineState {
		final Vec3 pos;
		int ticks = 0;

		CrystalMineState(Vec3 pos) {
			this.pos = pos;
		}
	}

	// =========================================================================
	// HOVERING MANTA RAY 6-SKILL COMBAT AI GOAL
	// =========================================================================
	private static final class VoidLeviathanCombatGoal extends Goal {
		private final VoidLeviathanRayEntity boss;
		private int strafeDir = 1;
		private int strafeSwitchTick = 0;

		VoidLeviathanCombatGoal(VoidLeviathanRayEntity boss) {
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
				if (this.boss.getActionState() != ACTION_PRISM_LASER_SWEEP
					&& this.boss.getActionState() != ACTION_VOID_RIFT_AMBUSH) {
					this.boss.getLookControl().setLookAt(target, 32.0f, 25.0f);
				}
				return;
			}

			this.boss.getLookControl().setLookAt(target, 32.0f, 25.0f);
			this.boss.faceEntitySmooth(target, 16.0f);

			double dist = this.boss.distanceTo(target);
			boolean hasLos = this.boss.hasLineOfSight(target);

			if (this.boss.globalSkillLock <= 0) {
				// 1. Close-range Tail Anchor Slam & 3-Lane Fan Rifts (0–9b, CD 11s)
				if (this.boss.tailSlamCooldown <= 0 && dist <= 9.0) {
					this.boss.tailSlamCooldown = CD_TAIL_SLAM_TICKS;
					this.boss.startAction(ACTION_TAIL_ANCHOR_SLAM);
					return;
				}
				// 2. Void Rift Ambush Teleport Skewer (8–18b, CD 15s)
				if (this.boss.riftAmbushCooldown <= 0 && dist >= 8.0 && dist <= 18.0) {
					this.boss.riftAmbushCooldown = CD_RIFT_AMBUSH_TICKS;
					this.boss.startAction(ACTION_VOID_RIFT_AMBUSH);
					return;
				}
				// 3. Prism Crystal 75-deg Horizontal Laser Sweep (6–18b, CD 13s)
				if (this.boss.laserSweepCooldown <= 0 && dist >= 6.0 && dist <= 18.0 && hasLos) {
					this.boss.laserSweepCooldown = CD_LASER_SWEEP_TICKS;
					this.boss.startAction(ACTION_PRISM_LASER_SWEEP);
					return;
				}
				// 4. Abyssal Gravity Well Pull + Sonic Collapse (5–16b, CD 14s)
				if (this.boss.gravityWellCooldown <= 0 && dist >= 5.0 && dist <= 16.0 && hasLos) {
					this.boss.gravityWellCooldown = CD_GRAVITY_WELL_TICKS;
					this.boss.startAction(ACTION_GRAVITY_WELL);
					return;
				}
				// 5. Twin Zigzag Phantom Wing Cyclones (4–14b, CD 12s)
				if (this.boss.phantomVortexCooldown <= 0 && dist >= 4.0 && dist <= 14.0 && hasLos) {
					this.boss.phantomVortexCooldown = CD_PHANTOM_VORTEX_TICKS;
					this.boss.startAction(ACTION_PHANTOM_VORTEX);
					return;
				}
				// 6. Starlight Crystal Minefield Orbit (4–14b, CD 16s)
				if (this.boss.starlightMineCooldown <= 0 && dist >= 4.0 && dist <= 14.0) {
					this.boss.starlightMineCooldown = CD_STARLIGHT_MINE_TICKS;
					this.boss.startAction(ACTION_STARLIGHT_MINE);
					return;
				}
			}

			// Hovering flight & fast dash closing glide
			if (++this.strafeSwitchTick > 60) {
				this.strafeSwitchTick = 0;
				this.strafeDir = -this.strafeDir;
			}
			double floorY = this.boss.sampleFloorY(sl, this.boss.getX(), this.boss.getY(), this.boss.getZ());
			boolean lowWindow = this.boss.lowHoverTicks > 0;
			double desiredY = lowWindow
				? floorY + 1.60 + Math.sin(this.boss.tickCount * 0.12) * 0.22
				: floorY + 2.65 + Math.sin(this.boss.tickCount * 0.09) * 0.45;

			if (dist > 12.0) {
				this.boss.entityData.set(DATA_DASHING, true);
				this.boss.steerHoverVelocity(sl, target.getX(), desiredY, target.getZ(), 0.56, 0.22);
			} else {
				this.boss.entityData.set(DATA_DASHING, false);
				double orbitSpeed = lowWindow ? 0.24 : 0.40;
				Vec3 toBoss = this.boss.position().subtract(target.position());
				Vec3 flat = new Vec3(toBoss.x, 0.0, toBoss.z);
				Vec3 dirOut = flat.lengthSqr() > 1.0E-4 ? flat.normalize() : new Vec3(1.0, 0.0, 0.0);
				Vec3 tang = new Vec3(-dirOut.z * this.strafeDir, 0.0, dirOut.x * this.strafeDir);
				double orbitRadius = lowWindow ? 5.2 : 8.4;
				Vec3 goalPos = target.position().add(dirOut.scale(orbitRadius)).add(tang.scale(3.6));
				this.boss.steerHoverVelocity(sl, goalPos.x, desiredY, goalPos.z, orbitSpeed, 0.18);
			}
		}
	}
}

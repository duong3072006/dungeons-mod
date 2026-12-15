package com.chroniclekeeps.entity;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;

/**
 * Sovereign Boss of Sunken Temple ({@code chroniclekeeps:abyssal_anchor_colossus} —
 * "Khôi Lỗi Mỏ Neo Biển Sâu - Vệ Thần Sunken Temple").
 *
 * <ul>
 *   <li>Single-phase {@link net.minecraft.server.level.ServerBossEvent} ({@code BLUE}, {@code NOTCHED_10}),
 *       strictly gated to {@code <= 18.0b} enter / {@code > 24.0b} exit + arena box.</li>
 *   <li>Full Abyssal Sea-Floor Physics: immune to drowning, immune to fluid currents &amp; bubble columns,
 *       {@code KNOCKBACK_RESISTANCE = 0.95}, and custom underwater {@link #travel(Vec3)} that anchors the
 *       Colossus solidly to the temple floor at full steady ground walk speed without ever floating up.</li>
 *   <li>Strict head rotation clamp ({@code yaw [-45°, +45°]}, {@code pitch [-20°, +20°]}) with zero head
 *       keyframes in {@code abyssal_anchor_colossus.animation.json}.</li>
 *   <li>4 Cataclysm-grade skills with Global Skill Lock, synced {@code DATA_ANCHOR_THROWN} weapon hide/show,
 *       strict orphan-projectile cleanup on death, and zero terrain destruction:
 *       <ol>
 *         <li>Trọng Neo Phá Lãng — alternating 150° {@code attack_cleave} &amp; shield-cracking {@code attack_overhead}.</li>
 *         <li>Xích Neo Câu Hồn — 3-beat Chained Anchor Harpoon throw + 3.2b shockwave + violent player pull-in.</li>
 *         <li>Địa Chấn Triều Cường — 3-lane 14b fan ({@code 0°, ±24°}) of staggered 4.5b {@code ABYSSAL_GEYSER_PILLAR}s.</li>
 *         <li>Lò Hải Đăng Cuồng Lưu — 25t 9.0b Maelstrom vortex pull + 360° dual-arc explosion + 20t recovery window.</li>
 *       </ol>
 *   </li>
 * </ul>
 */
public class AbyssalAnchorColossusEntity extends BaseDungeonBossEntity implements GeoEntity {
	public static final ResourceKey<LootTable> SUNKEN_TEMPLE_REWARD_LOOT = ResourceKey.create(
		Registries.LOOT_TABLE,
		ChronicleKeepsMod.id("chests/sunken_temple_reward")
	);

	// Synced combat action states
	private static final EntityDataAccessor<Integer> DATA_ACTION_STATE =
		SynchedEntityData.defineId(AbyssalAnchorColossusEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_TICK =
		SynchedEntityData.defineId(AbyssalAnchorColossusEntity.class, EntityDataSerializers.INT);
	// Synced weapon hand visibility: true ONLY while AbyssalAnchorProjectileEntity is actively flying!
	private static final EntityDataAccessor<Boolean> DATA_ANCHOR_THROWN =
		SynchedEntityData.defineId(AbyssalAnchorColossusEntity.class, EntityDataSerializers.BOOLEAN);

	public static final int ACTION_NONE           = 0;
	public static final int ACTION_CLEAVE         = 1;
	public static final int ACTION_OVERHEAD       = 2;
	public static final int ACTION_ANCHOR_WINDUP  = 3;
	public static final int ACTION_ANCHOR_RELEASE = 4;
	public static final int ACTION_ANCHOR_PULL    = 5;
	public static final int ACTION_TIDAL_SLAM     = 6;
	public static final int ACTION_MAELSTROM      = 7;

	// Skill timing constants (aligned 1:1 with abyssal_anchor_colossus.animation.json)
	private static final int CLEAVE_HIT_TICK           = 11; // 0.55s
	private static final int CLEAVE_TOTAL_TICKS        = 24; // 1.20s
	private static final int OVERHEAD_HIT_TICK         = 13; // 0.65s
	private static final int OVERHEAD_TOTAL_TICKS      = 26; // 1.30s
	private static final int HARPOON_WINDUP_TICKS      = 12; // 0.60s
	private static final int HARPOON_MAX_FLIGHT_TICKS  = 34; // fail-safe max wait
	private static final int HARPOON_PULL_TICKS        = 17; // 0.85s
	private static final int TIDAL_SLAM_HIT_TICK       = 16; // 0.80s
	private static final int TIDAL_SLAM_TOTAL_TICKS    = 33; // 1.65s
	private static final int MAELSTROM_PULL_TICKS      = 25; // 1.25s vortex pull
	private static final int MAELSTROM_BURST_TICK      = 26; // 1.30s 360° anchor spin explosion
	private static final int MAELSTROM_TOTAL_TICKS     = 50; // 2.50s + 20t recovery lock!
	private static final double MAELSTROM_RADIUS       = 9.0;

	// Abyssal Ocean VFX dust palette
	private static final DustParticleOptions ABYSSAL_CYAN_DUST =
		new DustParticleOptions(new Vector3f(0.18f, 0.90f, 0.88f), 1.05f);
	private static final DustParticleOptions ABYSSAL_CORE_DUST =
		new DustParticleOptions(new Vector3f(0.85f, 1.00f, 0.99f), 0.95f);
	// Ultra-fine ambient cyan mote (#42FFF5, scale=0.6f) — strictly keeps model face & armor 100% clean!
	private static final DustParticleOptions AMBIENT_AQUA_SPARK =
		new DustParticleOptions(new Vector3f(0.26f, 1.00f, 0.96f), 0.60f);

	// GeckoLib 4 Animations
	private static final RawAnimation ANIM_IDLE           = RawAnimation.begin().thenLoop("animation.abyssal_anchor_colossus.idle");
	private static final RawAnimation ANIM_WALK           = RawAnimation.begin().thenLoop("animation.abyssal_anchor_colossus.walk");
	private static final RawAnimation ANIM_CLEAVE         = RawAnimation.begin().thenPlay("animation.abyssal_anchor_colossus.attack_cleave");
	private static final RawAnimation ANIM_OVERHEAD       = RawAnimation.begin().thenPlay("animation.abyssal_anchor_colossus.attack_overhead");
	private static final RawAnimation ANIM_ANCHOR_WINDUP  = RawAnimation.begin().thenPlayAndHold("animation.abyssal_anchor_colossus.anchor_throw_windup");
	private static final RawAnimation ANIM_ANCHOR_RELEASE = RawAnimation.begin().thenPlayAndHold("animation.abyssal_anchor_colossus.anchor_throw_release");
	private static final RawAnimation ANIM_ANCHOR_PULL    = RawAnimation.begin().thenPlay("animation.abyssal_anchor_colossus.anchor_pull");
	private static final RawAnimation ANIM_TIDAL_SLAM     = RawAnimation.begin().thenPlay("animation.abyssal_anchor_colossus.tidal_slam");
	private static final RawAnimation ANIM_MAELSTROM      = RawAnimation.begin().thenPlay("animation.abyssal_anchor_colossus.maelstrom_cast");
	private static final RawAnimation ANIM_DEATH          = RawAnimation.begin().thenPlayAndHold("animation.abyssal_anchor_colossus.death");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	// Combat cooldowns & Global Skill Lock
	private int actionTimer = 0;
	private int globalSkillLockTicks = 0;
	private int meleeCooldown = 0;
	private int harpoonCooldown = 100;
	private int tidalSlamCooldown = 140;
	private int maelstromCooldown = 210;
	private int meleeComboIndex = 0;
	private int activeAnchorId = -1;
	private int anchorThrownSafetyTicks = 0;
	private Vec3 lockedHarpoonAim = new Vec3(0.0, 0.0, 1.0);

	// Pending staggered Tidal Tremor Geyser eruptions (3 lanes x 5 pillars = 15 pillars!)
	private final List<PendingGeyser> pendingGeysers = new ArrayList<>();

	// Sunken Temple Boss Chamber Arena Lock metadata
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

	private static final class PendingGeyser {
		final Vec3 pos;
		int ticksLeft;

		PendingGeyser(Vec3 pos, int delayTicks) {
			this.pos = pos;
			this.ticksLeft = delayTicks;
		}
	}

	public AbyssalAnchorColossusEntity(EntityType<? extends Monster> entityType, Level level) {
		super(
			entityType,
			level,
			Component.translatable("bossbar.chroniclekeeps.abyssal_anchor_colossus"),
			BossEvent.BossBarColor.BLUE,
			BossEvent.BossBarOverlay.NOTCHED_10,
			false
		);
		this.xpReward = 450;
		// Sea-floor colossus: zero pathfinding penalty for walking through deep water!
		this.setPathfindingMalus(PathType.WATER, 0.0f);
		this.setPathfindingMalus(PathType.WATER_BORDER, 0.0f);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 460.0)
			.add(Attributes.ARMOR, 14.0)
			.add(Attributes.ARMOR_TOUGHNESS, 6.0)
			.add(Attributes.ATTACK_DAMAGE, 14.0)
			.add(Attributes.ATTACK_KNOCKBACK, 1.35)
			.add(Attributes.MOVEMENT_SPEED, 0.255)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.95)
			.add(Attributes.FOLLOW_RANGE, 42.0)
			.add(Attributes.STEP_HEIGHT, 1.5);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ACTION_STATE, ACTION_NONE);
		builder.define(DATA_ACTION_TICK, 0);
		builder.define(DATA_ANCHOR_THROWN, false);
	}

	// =========================================================================
	// BOSSBAR RANGE OVERRIDE (18.0b ENTER / 24.0b EXIT) & HEAD CLAMP (45° / 20°)
	// =========================================================================
	@Override
	protected double getBossBarEnterRange() {
		return 18.0;
	}

	@Override
	protected double getBossBarExitRange() {
		return 24.0;
	}

	@Override
	public int getMaxHeadYRot() {
		return 45;
	}

	@Override
	public int getMaxHeadXRot() {
		return 20;
	}

	@Override
	@Nullable
	protected AABB getBossBarArenaBox() {
		if (this.arenaMin == null || this.arenaMax == null) {
			return null;
		}
		return new AABB(
			this.arenaMin.getX(), this.arenaMin.getY(), this.arenaMin.getZ(),
			this.arenaMax.getX() + 1.0, this.arenaMax.getY() + 1.0, this.arenaMax.getZ() + 1.0
		);
	}

	public int getActionState() {
		return this.entityData.get(DATA_ACTION_STATE);
	}

	public int getActionTick() {
		return this.entityData.get(DATA_ACTION_TICK);
	}

	public boolean isAnchorThrown() {
		return this.entityData.get(DATA_ANCHOR_THROWN);
	}

	public void setAnchorThrown(boolean thrown) {
		this.entityData.set(DATA_ANCHOR_THROWN, thrown);
		if (!thrown) {
			this.anchorThrownSafetyTicks = 0;
			this.activeAnchorId = -1;
		}
	}

	/** World-space position of the Colossus's right gauntlet (anchor launch origin & chain attachment). */
	public Vec3 getRightHandAnchorPos() {
		return getRightHandAnchorPos(1.0f);
	}

	public Vec3 getRightHandAnchorPos(float partialTick) {
		float bodyYaw = Mth.lerp(partialTick, this.yBodyRotO, this.yBodyRot);
		float yawRad = bodyYaw * Mth.DEG_TO_RAD;
		double fwdX = -Mth.sin(yawRad);
		double fwdZ =  Mth.cos(yawRad);
		// Character's right side vector = cross(up, fwd) -> (-fwdZ, 0, fwdX)? Check: fwd=(0,0,1) [south] -> right is -X = (-1,0,0) = (-fwdZ, 0, fwdX)!
		double rightX = -fwdZ;
		double rightZ =  fwdX;

		double bx = Mth.lerp(partialTick, this.xo, this.getX());
		double by = Mth.lerp(partialTick, this.yo, this.getY());
		double bz = Mth.lerp(partialTick, this.zo, this.getZ());

		// Right gauntlet sits ~1.15b to the right, ~2.15b high, ~0.85b forward when throwing!
		return new Vec3(
			bx + rightX * 1.12 + fwdX * 0.88,
			by + 2.10,
			bz + rightZ * 1.12 + fwdZ * 0.88
		);
	}

	// =========================================================================
	// ABYSSAL SEA-FLOOR PHYSICS (ZERO DROWNING, ZERO FLOATING, ZERO BUBBLE DRIFT)
	// =========================================================================
	@Override
	public boolean isPushedByFluid() {
		return false;
	}

	@Override
	protected int decreaseAirSupply(int currentAir) {
		return currentAir;
	}

	@Override
	public int getAirSupply() {
		return this.getMaxAirSupply();
	}

	@Override
	public boolean isInvulnerableTo(DamageSource source) {
		return source.is(DamageTypes.DROWN) || super.isInvulnerableTo(source);
	}

	@Override
	public void travel(Vec3 travelVector) {
		if (this.isEffectiveAi() && this.isInWater()) {
			// Heavy iron & prismarine sea-floor locomotion: sinks solidly onto floor, walks at full steady ground speed!
			float groundSpeed = (float) this.getAttributeValue(Attributes.MOVEMENT_SPEED);
			float accel = this.onGround() ? groundSpeed * 0.96f : groundSpeed * 0.58f;
			this.moveRelative(accel, travelVector);

			Vec3 vel = this.getDeltaMovement();
			// Heavy downward anchor gravity keeps feet firmly planted on temple floor underwater
			double vy = this.onGround() ? Math.min(0.0, vel.y) : Math.max(-0.48, vel.y - 0.11);
			// Prevent stepping-up jitter while keeping smooth stair/slab climb
			this.setDeltaMovement(vel.x, vy, vel.z);
			this.move(MoverType.SELF, this.getDeltaMovement());

			Vec3 post = this.getDeltaMovement();
			// Crisp horizontal traction so colossus never slides aimlessly in water
			this.setDeltaMovement(post.x * 0.72, this.onGround() ? 0.0 : post.y * 0.92, post.z * 0.72);
			this.calculateEntityAnimation(false);
			return;
		}
		super.travel(travelVector);
	}

	// =========================================================================
	// AI GOALS REGISTRATION (STRICTLY NO FloatGoal SO BOSS NEVER SWIMS UP!)
	// =========================================================================
	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(1, new AbyssalColossusCombatGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 22.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(
			this, Player.class, 4, true, false,
			e -> e instanceof Player p && !p.isCreative() && !p.isSpectator()
		));
	}

	// =========================================================================
	// MAIN TICK & CLIENT AMBIENT PARTICLES
	// =========================================================================
	@Override
	public void aiStep() {
		super.aiStep();

		// Cancel any bubble-column upward/downward push completely!
		if (this.isInWater() && this.level().getBlockState(this.blockPosition()).is(Blocks.BUBBLE_COLUMN)) {
			Vec3 v = this.getDeltaMovement();
			if (v.y > 0.0) {
				this.setDeltaMovement(v.x, -0.14, v.z);
			}
		}

		// Client-side ambient underwater bubbles & lighthouse grate / runed anchor cyan sparks
		if (this.level().isClientSide && this.isAlive()) {
			spawnClientAmbientParticles();
		}
	}

	private void spawnClientAmbientParticles() {
		// Ultra-restrained ambient telemetry (1 mote every 11 ticks) — zero visual clutter over face or torso!
		if (this.tickCount % 11 != 0) {
			return;
		}
		float yawRad = this.yHeadRot * Mth.DEG_TO_RAD;
		double fwdX = -Mth.sin(yawRad);
		double fwdZ =  Mth.cos(yawRad);

		boolean emitOnAxe = !this.isAnchorThrown() && ((this.tickCount / 11) % 2 == 1);
		if (emitOnAxe) {
			Vec3 hand = this.getRightHandAnchorPos();
			double ax = hand.x + fwdX * 0.45 + (this.random.nextDouble() - 0.5) * 0.35;
			double ay = hand.y - 0.55 + (this.random.nextDouble() - 0.5) * 0.30;
			double az = hand.z + fwdZ * 0.45 + (this.random.nextDouble() - 0.5) * 0.35;
			this.level().addParticle(
				this.isInWater() ? ParticleTypes.BUBBLE : AMBIENT_AQUA_SPARK,
				ax, ay, az, 0.0, 0.02, 0.0
			);
		} else {
			double hx = this.getX() + fwdX * 0.65 + (this.random.nextDouble() - 0.5) * 0.28;
			double hy = this.getY() + 3.45 + (this.random.nextDouble() - 0.5) * 0.22;
			double hz = this.getZ() + fwdZ * 0.65 + (this.random.nextDouble() - 0.5) * 0.28;
			this.level().addParticle(
				this.isInWater() ? ParticleTypes.BUBBLE : AMBIENT_AQUA_SPARK,
				hx, hy, hz, fwdX * 0.02, 0.03, fwdZ * 0.02
			);
		}
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (!this.isAlive()) {
			return;
		}

		if (this.meleeCooldown > 0) this.meleeCooldown--;
		if (this.harpoonCooldown > 0) this.harpoonCooldown--;
		if (this.tidalSlamCooldown > 0) this.tidalSlamCooldown--;
		if (this.maelstromCooldown > 0) this.maelstromCooldown--;
		if (this.globalSkillLockTicks > 0) this.globalSkillLockTicks--;

		// Fail-safe: guarantee anchor NEVER stays permanently hidden if projectile somehow vanishes
		if (this.isAnchorThrown()) {
			this.anchorThrownSafetyTicks++;
			boolean projAlive = this.activeAnchorId >= 0 && this.level().getEntity(this.activeAnchorId) != null;
			if (!projAlive && this.anchorThrownSafetyTicks > 5) {
				this.setAnchorThrown(false);
			} else if (this.anchorThrownSafetyTicks > 65) {
				this.cleanupActiveAnchorProjectile();
				this.setAnchorThrown(false);
			}
		}

		// Tick staggered Tidal Tremor Geyser eruptions
		tickPendingGeysers();

		// Arena Lock & leash check
		tickArenaState();

		// Active combat technique state machine
		int action = this.getActionState();
		if (action != ACTION_NONE) {
			this.actionTimer++;
			this.entityData.set(DATA_ACTION_TICK, this.actionTimer);
			tickActiveSkill(action, this.actionTimer);
		}
	}

	// =========================================================================
	// SKILL DISPATCH & EXECUTION (GLOBAL SKILL LOCK, ZERO BLOCK DESTRUCTION)
	// =========================================================================
	private void startAction(int actionState) {
		this.entityData.set(DATA_ACTION_STATE, actionState);
		this.entityData.set(DATA_ACTION_TICK, 0);
		this.actionTimer = 0;
		this.getNavigation().stop();
	}

	private void finishAction(int recoveryLockTicks) {
		this.entityData.set(DATA_ACTION_STATE, ACTION_NONE);
		this.entityData.set(DATA_ACTION_TICK, 0);
		this.actionTimer = 0;
		this.globalSkillLockTicks = Math.max(this.globalSkillLockTicks, recoveryLockTicks);
	}

	private void tickActiveSkill(int action, int t) {
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}
		LivingEntity target = this.getTarget();

		switch (action) {
			case ACTION_CLEAVE -> {
				if (t <= 8 && target != null) {
					faceEntitySmooth(target, 22.0f);
				}
				if (t == CLEAVE_HIT_TICK) {
					performCleaveHit(sl);
				}
				if (t >= CLEAVE_TOTAL_TICKS) {
					this.meleeCooldown = 14;
					finishAction(6);
				}
			}
			case ACTION_OVERHEAD -> {
				if (t <= 10 && target != null) {
					faceEntitySmooth(target, 22.0f);
				}
				if (t == OVERHEAD_HIT_TICK) {
					performOverheadHit(sl);
				}
				if (t >= OVERHEAD_TOTAL_TICKS) {
					this.meleeCooldown = 16;
					finishAction(8);
				}
			}
			case ACTION_ANCHOR_WINDUP -> {
				if (target != null) {
					faceEntitySmooth(target, 26.0f);
					Vec3 aim = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0)
						.subtract(this.getRightHandAnchorPos());
					if (aim.lengthSqr() > 1.0E-4) {
						this.lockedHarpoonAim = aim.normalize();
					}
				}
				if (t == 1) {
					sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.CHAIN_PLACE, this.getSoundSource(), 1.25f, 0.75f);
					sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.IRON_GOLEM_REPAIR, this.getSoundSource(), 1.10f, 0.75f);
				}
				if (t >= HARPOON_WINDUP_TICKS) {
					launchChainedAnchor(sl);
				}
			}
			case ACTION_ANCHOR_RELEASE -> {
				// Holds firing stance while AbyssalAnchorProjectileEntity flies & reels back
				if (t >= HARPOON_MAX_FLIGHT_TICKS) {
					cleanupActiveAnchorProjectile();
					setAnchorThrown(false);
					startAction(ACTION_ANCHOR_PULL);
				}
			}
			case ACTION_ANCHOR_PULL -> {
				if (t == 1) {
					sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.CHAIN_STEP, this.getSoundSource(), 1.35f, 0.65f);
					sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.IRON_GOLEM_ATTACK, this.getSoundSource(), 1.15f, 0.65f);
				}
				if (t >= HARPOON_PULL_TICKS) {
					cleanupActiveAnchorProjectile();
					setAnchorThrown(false);
					finishAction(10);
				}
			}
			case ACTION_TIDAL_SLAM -> {
				if (t <= 12 && target != null) {
					faceEntitySmooth(target, 20.0f);
				}
				// Telegraph glowing rune flare at raised anchor overhead
				if (t == 4) {
					sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ELDER_GUARDIAN_CURSE, this.getSoundSource(), 0.75f, 0.72f);
				}
				if (t >= 6 && t <= 15 && t % 2 == 0) {
					Vec3 top = this.position().add(0.0, 4.4, 0.0);
					sl.sendParticles(ABYSSAL_CORE_DUST, top.x, top.y, top.z, 6, 0.45, 0.35, 0.45, 0.04);
				}
				if (t == TIDAL_SLAM_HIT_TICK) {
					performTidalTremorSlam(sl);
				}
				if (t >= TIDAL_SLAM_TOTAL_TICKS) {
					finishAction(12);
				}
			}
			case ACTION_MAELSTROM -> {
				if (t == 1) {
					// Plunge anchor into seabed: physical Prismarine debris + sea-foam whirlpool spray (zero floor rune circle!)
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PRISMARINE_BRICKS.defaultBlockState()),
						this.getX(), this.getY() + 0.35, this.getZ(), 28, 1.4, 0.45, 1.4, 0.22
					);
					sl.sendParticles(ParticleTypes.SPLASH, this.getX(), this.getY() + 0.65, this.getZ(), 36, 2.2, 0.55, 2.2, 0.28);
					sl.sendParticles(ParticleTypes.BUBBLE_POP, this.getX(), this.getY() + 0.50, this.getZ(), 22, 2.0, 0.45, 2.0, 0.14);
					sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.CONDUIT_ACTIVATE, this.getSoundSource(), 1.35f, 0.60f);
					sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ELDER_GUARDIAN_AMBIENT, this.getSoundSource(), 1.25f, 0.75f);
				}
				// Beat 1 (ticks 1..25): Swirling ocean vortex gently pulling targets inward!
				if (t <= MAELSTROM_PULL_TICKS) {
					pullTargetsIntoMaelstrom(sl, t);
				}
				// Beat 2 (tick 26): Explosive 360-degree Anchor Greataxe spin sweep!
				if (t == MAELSTROM_BURST_TICK) {
					performMaelstromExplosion(sl);
				}
				if (t >= MAELSTROM_TOTAL_TICKS) {
					// Fair 20-tick (1.0s) recovery counter-attack window!
					finishAction(20);
				}
			}
		}
	}

	/** Skill 1A — Wide 150° front ocean cleave. */
	private void performCleaveHit(ServerLevel sl) {
		float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		Vec3 fwd = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad)).normalize();

		// 3D curved AQUA_CLEAVE_ARC ribbon right at chest level!
		sl.addFreshEntity(AbyssalVfxEntity.create(
			sl,
			this.position().add(0.0, 1.85, 0.0),
			AbyssalVfxEntity.VARIANT_AQUA_CLEAVE_ARC,
			this.yBodyRot, 4.0f, 10.0f,
			4.8f, 9, 0
		));
		sl.sendParticles(ParticleTypes.SPLASH, this.getX() + fwd.x * 2.4, this.getY() + 1.7, this.getZ() + fwd.z * 2.4, 24, 1.4, 0.6, 1.4, 0.25);
		sl.sendParticles(ABYSSAL_CYAN_DUST, this.getX() + fwd.x * 2.6, this.getY() + 1.8, this.getZ() + fwd.z * 2.6, 14, 1.2, 0.5, 1.2, 0.08);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ANVIL_LAND, this.getSoundSource(), 0.72f, 0.55f);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, this.getSoundSource(), 1.25f, 0.70f);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.GENERIC_SPLASH, this.getSoundSource(), 0.95f, 0.80f);

		AABB box = this.getBoundingBox().inflate(5.0, 1.6, 5.0);
		double cosHalf = Math.cos(Math.toRadians(75.0)); // 150° wide arc
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidCombatTarget)) {
			Vec3 toV = victim.position().subtract(this.position());
			double dist = toV.horizontalDistance();
			if (dist > 4.95) continue;
			Vec3 hDir = dist > 1.0E-4 ? new Vec3(toV.x / dist, 0.0, toV.z / dist) : fwd;
			if (dist <= 2.1 || hDir.dot(fwd) >= cosHalf) {
				victim.hurt(this.damageSources().mobAttack(this), 14.0f);
				victim.setDeltaMovement(victim.getDeltaMovement().add(hDir.x * 0.78, 0.26, hDir.z * 0.78));
				victim.hurtMarked = true;
			}
		}
	}

	/** Skill 1B — Crushing overhead chop (cracks raised shields). */
	private void performOverheadHit(ServerLevel sl) {
		float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		Vec3 fwd = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad)).normalize();
		Vec3 slamPos = this.position().add(fwd.scale(2.85));

		// Vertical 3D AQUA_CLEAVE_ARC + physical sea-foam splash & Prismarine Brick shatter!
		sl.addFreshEntity(AbyssalVfxEntity.create(
			sl,
			this.position().add(0.0, 2.25, 0.0),
			AbyssalVfxEntity.VARIANT_AQUA_CLEAVE_ARC,
			this.yBodyRot, 0.0f, 88.0f,
			4.6f, 9, 0
		));
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PRISMARINE_BRICKS.defaultBlockState()),
			slamPos.x, slamPos.y + 0.35, slamPos.z, 24, 1.1, 0.45, 1.1, 0.22
		);
		sl.sendParticles(ParticleTypes.SPLASH, slamPos.x, slamPos.y + 0.5, slamPos.z, 34, 1.2, 0.65, 1.2, 0.30);
		sl.sendParticles(ParticleTypes.BUBBLE_POP, slamPos.x, slamPos.y + 0.45, slamPos.z, 18, 1.0, 0.45, 1.0, 0.14);
		sl.playSound(null, slamPos.x, slamPos.y, slamPos.z, SoundEvents.ANVIL_LAND, this.getSoundSource(), 0.90f, 0.52f);
		sl.playSound(null, slamPos.x, slamPos.y, slamPos.z, SoundEvents.PLAYER_ATTACK_STRONG, this.getSoundSource(), 1.25f, 0.65f);

		AABB box = new AABB(slamPos, slamPos).inflate(3.1, 2.4, 3.1);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidCombatTarget)) {
			if (victim instanceof Player player && player.isBlocking()) {
				// Shield crack on heavy overhead anchor chop!
				player.disableShield();
				sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SHIELD_BREAK, this.getSoundSource(), 1.0f, 0.85f);
			}
			victim.hurt(this.damageSources().mobAttack(this), 16.5f);
			Vec3 push = victim.position().subtract(this.position());
			Vec3 pDir = push.horizontalDistanceSqr() > 1.0E-4 ? new Vec3(push.x, 0.0, push.z).normalize() : fwd;
			victim.setDeltaMovement(victim.getDeltaMovement().add(pDir.x * 0.65, 0.34, pDir.z * 0.65));
			victim.hurtMarked = true;
		}
	}

	/** Skill 2 Beat 2 — Hides hand weapon and hurls chained 3D AbyssalAnchorProjectileEntity. */
	private void launchChainedAnchor(ServerLevel sl) {
		this.cleanupActiveAnchorProjectile();
		Vec3 handPos = this.getRightHandAnchorPos();
		LivingEntity target = this.getTarget();
		Vec3 aimDir = this.lockedHarpoonAim;
		if (target != null && target.isAlive()) {
			Vec3 toTarget = target.position().add(0.0, target.getBbHeight() * 0.52, 0.0).subtract(handPos);
			if (toTarget.lengthSqr() > 1.0E-4) {
				aimDir = toTarget.normalize();
			}
		}

		AbyssalAnchorProjectileEntity proj = new AbyssalAnchorProjectileEntity(sl, this, handPos, aimDir);
		sl.addFreshEntity(proj);
		this.activeAnchorId = proj.getId();
		this.setAnchorThrown(true);
		this.anchorThrownSafetyTicks = 0;

		sl.playSound(null, handPos.x, handPos.y, handPos.z, SoundEvents.TRIDENT_THROW.value(), this.getSoundSource(), 1.35f, 0.62f);
		sl.playSound(null, handPos.x, handPos.y, handPos.z, SoundEvents.CHAIN_BREAK, this.getSoundSource(), 1.20f, 0.80f);
		this.startAction(ACTION_ANCHOR_RELEASE);
	}

	/** Called by {@link AbyssalAnchorProjectileEntity} when anchor impacts target/wall/max-range to start reel-in yank. */
	public void onAnchorHitAndPull() {
		if (!this.level().isClientSide && this.isAlive() && this.getActionState() == ACTION_ANCHOR_RELEASE) {
			this.startAction(ACTION_ANCHOR_PULL);
		}
	}

	/** Called by {@link AbyssalAnchorProjectileEntity} when the reeled anchor arrives back in Boss's right hand. */
	public void onAnchorReturned() {
		this.setAnchorThrown(false);
	}

	private void cleanupActiveAnchorProjectile() {
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}
		if (this.activeAnchorId >= 0) {
			Entity e = sl.getEntity(this.activeAnchorId);
			if (e instanceof AbyssalAnchorProjectileEntity proj && !proj.isRemoved()) {
				proj.discard();
			}
			this.activeAnchorId = -1;
		}
		// Defensive sweep within 32b to catch any stray anchor owned by this Boss
		for (AbyssalAnchorProjectileEntity stray : sl.getEntitiesOfClass(
			AbyssalAnchorProjectileEntity.class,
			this.getBoundingBox().inflate(32.0),
			p -> p.getOwnerEntityId() == this.getId()
		)) {
			stray.discard();
		}
	}

	/** Skill 3 — Tidal Tremor Slam: 3 radiating 14b geyser waves (0°, +24°, -24°), staggered every 2.5b (2t/step). */
	private void performTidalTremorSlam(ServerLevel sl) {
		float baseYaw = this.yBodyRot;
		float rad = baseYaw * Mth.DEG_TO_RAD;
		Vec3 fwd = new Vec3(-Mth.sin(rad), 0.0, Mth.cos(rad)).normalize();
		Vec3 slamPos = this.position().add(fwd.scale(2.4));

		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PRISMARINE_BRICKS.defaultBlockState()),
			slamPos.x, slamPos.y + 0.35, slamPos.z, 26, 1.2, 0.45, 1.2, 0.22
		);
		sl.sendParticles(ParticleTypes.SPLASH, slamPos.x, slamPos.y + 0.55, slamPos.z, 36, 1.4, 0.7, 1.4, 0.30);
		sl.sendParticles(ParticleTypes.BUBBLE_POP, slamPos.x, slamPos.y + 0.45, slamPos.z, 20, 1.2, 0.45, 1.2, 0.14);
		sl.playSound(null, slamPos.x, slamPos.y, slamPos.z, SoundEvents.TRIDENT_THUNDER.value(), this.getSoundSource(), 0.90f, 0.80f);
		sl.playSound(null, slamPos.x, slamPos.y, slamPos.z, SoundEvents.ANVIL_LAND, this.getSoundSource(), 0.95f, 0.50f);
		sl.playSound(null, slamPos.x, slamPos.y, slamPos.z, SoundEvents.GENERIC_SPLASH, this.getSoundSource(), 1.25f, 0.75f);

		float[] laneOffsetsDeg = {0.0f, 24.0f, -24.0f};
		for (float angOff : laneOffsetsDeg) {
			float laneRad = (baseYaw + angOff) * Mth.DEG_TO_RAD;
			double dx = -Mth.sin(laneRad);
			double dz =  Mth.cos(laneRad);
			// Every 2.5 blocks along 14.0b lane (2.5, 5.0, 7.5, 10.0, 12.5) with 2t stagger per step!
			for (int step = 0; step < 5; step++) {
				double dist = 2.5 + step * 2.5;
				double gx = this.getX() + dx * dist;
				double gz = this.getZ() + dz * dist;
				double gy = findFloorY(sl, gx, this.getY(), gz);
				int delay = step * 2;
				Vec3 gPos = new Vec3(gx, gy, gz);
				sl.addFreshEntity(AbyssalVfxEntity.create(
					sl, gPos, AbyssalVfxEntity.VARIANT_ABYSSAL_GEYSER_PILLAR,
					baseYaw + angOff, 0.0f, 0.0f, 1.35f, 14, delay
				));
				if (delay == 0) {
					eruptGeyserAt(sl, gPos);
				} else {
					this.pendingGeysers.add(new PendingGeyser(gPos, delay));
				}
			}
		}
	}

	private void tickPendingGeysers() {
		if (this.pendingGeysers.isEmpty() || !(this.level() instanceof ServerLevel sl)) {
			return;
		}
		Iterator<PendingGeyser> it = this.pendingGeysers.iterator();
		while (it.hasNext()) {
			PendingGeyser pg = it.next();
			pg.ticksLeft--;
			if (pg.ticksLeft <= 0) {
				eruptGeyserAt(sl, pg.pos);
				it.remove();
			}
		}
	}

	private void eruptGeyserAt(ServerLevel sl, Vec3 pos) {
		sl.sendParticles(ParticleTypes.SPLASH, pos.x, pos.y + 1.2, pos.z, 18, 0.60, 1.4, 0.60, 0.26);
		sl.sendParticles(ParticleTypes.BUBBLE_POP, pos.x, pos.y + 0.8, pos.z, 10, 0.50, 0.9, 0.50, 0.12);
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PRISMARINE_BRICKS.defaultBlockState()),
			pos.x, pos.y + 0.35, pos.z, 12, 0.55, 0.35, 0.55, 0.18
		);
		sl.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_SPLASH, this.getSoundSource(), 0.72f, 0.90f);

		AABB colBox = new AABB(pos.x - 1.55, pos.y - 0.5, pos.z - 1.55, pos.x + 1.55, pos.y + 4.6, pos.z + 1.55);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, colBox, this::isValidCombatTarget)) {
			victim.hurt(this.damageSources().mobAttack(this), 12.0f);
			Vec3 cur = victim.getDeltaMovement();
			victim.setDeltaMovement(cur.x * 0.5, Math.max(cur.y, 0.72), cur.z * 0.5);
			victim.hurtMarked = true;
		}
	}

	/** Skill 4 Beat 1 — Gentle inward whirlpool pull inside the 9.0b Maelstrom Domain Ring. */
	private void pullTargetsIntoMaelstrom(ServerLevel sl, int t) {
		AABB box = this.getBoundingBox().inflate(MAELSTROM_RADIUS, 4.0, MAELSTROM_RADIUS);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidCombatTarget)) {
			Vec3 toBoss = this.position().subtract(victim.position());
			double dist = toBoss.horizontalDistance();
			if (dist > 2.4 && dist <= MAELSTROM_RADIUS) {
				double pull = 0.095;
				// Slight tangential swirl + steady inward pull toward the furnace!
				double nx = toBoss.x / dist;
				double nz = toBoss.z / dist;
				double sx = -nz * 0.045;
				double sz =  nx * 0.045;
				victim.setDeltaMovement(victim.getDeltaMovement().add(nx * pull + sx, 0.0, nz * pull + sz));
				victim.hurtMarked = true;
			}
		}
		if (t % 2 == 0) {
			for (int i = 0; i < 8; i++) {
				double a = (t * 0.32) + (i * Math.PI * 0.25) + (this.random.nextDouble() - 0.5) * 0.35;
				double r = 2.0 + this.random.nextDouble() * (MAELSTROM_RADIUS - 2.2);
				double px = this.getX() + Math.cos(a) * r;
				double pz = this.getZ() + Math.sin(a) * r;
				sl.sendParticles(
					(i % 2 == 0) ? ParticleTypes.SPLASH : ParticleTypes.BUBBLE_POP,
					px, this.getY() + 0.35 + (i % 3) * 0.35, pz, 2, 0.25, 0.18, 0.25, 0.14
				);
				if (i % 3 == 0) {
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PRISMARINE_BRICKS.defaultBlockState()),
						px, this.getY() + 0.20, pz, 2, 0.25, 0.12, 0.25, 0.08
					);
				}
			}
		}
	}

	/** Skill 4 Beat 2 — Explosive 360° Anchor Whirlwind: 2 opposing AQUA_CLEAVE_ARCs + sea spray & Prismarine shatter! */
	private void performMaelstromExplosion(ServerLevel sl) {
		sl.addFreshEntity(AbyssalVfxEntity.create(
			sl, this.position().add(0.0, 1.95, 0.0), AbyssalVfxEntity.VARIANT_AQUA_CLEAVE_ARC,
			this.yBodyRot, 0.0f, 4.0f, 6.8f, 12, 0
		));
		sl.addFreshEntity(AbyssalVfxEntity.create(
			sl, this.position().add(0.0, 1.95, 0.0), AbyssalVfxEntity.VARIANT_AQUA_CLEAVE_ARC,
			this.yBodyRot + 180.0f, 0.0f, -4.0f, 6.8f, 12, 0
		));

		sl.sendParticles(ParticleTypes.SPLASH, this.getX(), this.getY() + 1.4, this.getZ(), 64, 3.6, 1.0, 3.6, 0.36);
		sl.sendParticles(ParticleTypes.BUBBLE_POP, this.getX(), this.getY() + 1.2, this.getZ(), 36, 3.4, 0.9, 3.4, 0.18);
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PRISMARINE_BRICKS.defaultBlockState()),
			this.getX(), this.getY() + 0.5, this.getZ(), 42, 3.2, 0.6, 3.2, 0.26
		);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 1.20f, 0.65f);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.TRIDENT_THUNDER.value(), this.getSoundSource(), 1.15f, 0.72f);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.35f, 0.55f);

		AABB box = this.getBoundingBox().inflate(9.4, 3.6, 9.4);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidCombatTarget)) {
			Vec3 away = victim.position().subtract(this.position());
			double dist = away.horizontalDistance();
			if (dist > 9.4) continue;
			Vec3 dir = dist > 1.0E-4 ? new Vec3(away.x / dist, 0.0, away.z / dist) : new Vec3(1.0, 0.0, 0.0);
			victim.hurt(this.damageSources().mobAttack(this), 17.5f);
			victim.setDeltaMovement(dir.x * 1.25, 0.44, dir.z * 1.25);
			victim.hurtMarked = true;
			victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0));
		}
	}

	private double findFloorY(ServerLevel sl, double x, double refY, double z) {
		BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos(Mth.floor(x), Mth.floor(refY) + 2, Mth.floor(z));
		for (int dy = 0; dy < 8; dy++) {
			BlockState st = sl.getBlockState(mp);
			if (!st.isAir() && !st.is(Blocks.WATER) && st.isSolidRender(sl, mp)) {
				return mp.getY() + 1.0;
			}
			mp.move(Direction.DOWN);
		}
		return refY;
	}

	private boolean isValidCombatTarget(LivingEntity e) {
		if (!e.isAlive() || e == this || e instanceof AbyssalAnchorColossusEntity) {
			return false;
		}
		return !(e instanceof Player p) || (!p.isCreative() && !p.isSpectator());
	}

	private void faceEntitySmooth(LivingEntity target, float maxTurnDeg) {
		double dx = target.getX() - this.getX();
		double dz = target.getZ() - this.getZ();
		float desired = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
		float newYaw = Mth.approachDegrees(this.getYRot(), desired, maxTurnDeg);
		this.setYRot(newYaw);
		this.yBodyRot = newYaw;
		this.yHeadRot = newYaw;
	}

	// =========================================================================
	// SUNKEN TEMPLE ARENA LOCK & SOVEREIGN REWARD CHEST
	// =========================================================================
	public void configureSunkenArena(
		BlockPos homePos,
		BlockPos arenaMin,
		BlockPos arenaMax,
		List<BlockPos> gateInner,
		List<BlockPos> gateOuter,
		List<BlockPos> chestSeals,
		BlockPos rewardPos,
		Direction rewardFacing
	) {
		this.arenaConfigured = true;
		this.homePos = homePos.immutable();
		this.arenaMin = arenaMin.immutable();
		this.arenaMax = arenaMax.immutable();
		this.gateInnerBlocks.clear();
		for (BlockPos p : gateInner) this.gateInnerBlocks.add(p.immutable());
		this.gateOuterBlocks.clear();
		for (BlockPos p : gateOuter) this.gateOuterBlocks.add(p.immutable());
		this.chestSealBlocks.clear();
		for (BlockPos p : chestSeals) this.chestSealBlocks.add(p.immutable());
		this.rewardChestPos = rewardPos.immutable();
		this.rewardChestFacing = rewardFacing;
	}

	private void tickArenaState() {
		if (!this.arenaConfigured || !(this.level() instanceof ServerLevel sl)) {
			return;
		}

		// Keep Boss cleanly inside the temple hall if pushed/baited near doorway
		if (this.arenaMin != null && this.arenaMax != null && this.homePos != null && this.tickCount % 20 == 0) {
			if (this.getX() < this.arenaMin.getX() + 1.5 || this.getX() > this.arenaMax.getX() - 1.5
				|| this.getZ() < this.arenaMin.getZ() + 1.5 || this.getZ() > this.arenaMax.getZ() - 1.5) {
				this.moveTo(this.homePos.getX() + 0.5, this.homePos.getY(), this.homePos.getZ() + 0.5, this.getYRot(), 0.0f);
			}
		}

		boolean hasEngagedPlayer = this.getTarget() != null && this.getTarget().isAlive();
		if (!this.arenaLocked && hasEngagedPlayer) {
			lockTempleArena(sl);
		} else if (this.arenaLocked && !hasEngagedPlayer && this.tickCount % 40 == 0) {
			// If all players inside arena died/left, reopen entrance cleanly & heal back to full
			AABB box = this.getBossBarArenaBox();
			boolean anyPlayerInArena = box != null && !sl.getEntitiesOfClass(
				Player.class, box, p -> p.isAlive() && !p.isSpectator() && !p.isCreative()
			).isEmpty();
			if (!anyPlayerInArena) {
				unlockTempleArena(sl, false);
				this.setHealth(this.getMaxHealth());
			}
		}
	}

	private void lockTempleArena(ServerLevel sl) {
		this.arenaLocked = true;
		for (BlockPos p : this.gateInnerBlocks) {
			BlockState st = sl.getBlockState(p);
			if (st.isAir() || st.is(Blocks.WATER)) {
				sl.setBlock(p, Blocks.CYAN_STAINED_GLASS.defaultBlockState(), 3);
			}
		}
		for (BlockPos p : this.gateOuterBlocks) {
			BlockState st = sl.getBlockState(p);
			if (st.isAir() || st.is(Blocks.WATER)) {
				sl.setBlock(p, Blocks.BARRIER.defaultBlockState(), 3);
			}
		}
		for (BlockPos p : this.chestSealBlocks) {
			BlockState st = sl.getBlockState(p);
			if (st.isAir() || st.is(Blocks.WATER)) {
				sl.setBlock(p, Blocks.CYAN_STAINED_GLASS.defaultBlockState(), 3);
			}
		}
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.CONDUIT_ACTIVATE, this.getSoundSource(), 1.3f, 0.7f);
		AABB box = this.getBossBarArenaBox();
		if (box != null) {
			Component msg = Component.translatable("message.chroniclekeeps.sunken_temple.arena_locked");
			for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, box.inflate(4.0))) {
				sp.sendSystemMessage(msg);
			}
		}
	}

	private void unlockTempleArena(ServerLevel sl, boolean spawnReward) {
		this.arenaLocked = false;
		for (BlockPos p : this.gateInnerBlocks) {
			if (sl.getBlockState(p).is(Blocks.CYAN_STAINED_GLASS)) {
				sl.setBlock(p, getSurroundingOpenState(sl, p), 3);
			}
		}
		for (BlockPos p : this.gateOuterBlocks) {
			if (sl.getBlockState(p).is(Blocks.BARRIER)) {
				sl.setBlock(p, getSurroundingOpenState(sl, p), 3);
			}
		}
		for (BlockPos p : this.chestSealBlocks) {
			if (sl.getBlockState(p).is(Blocks.CYAN_STAINED_GLASS)) {
				sl.setBlock(p, getSurroundingOpenState(sl, p), 3);
			}
		}

		if (spawnReward && !this.rewardUnlocked && this.rewardChestPos != null) {
			this.rewardUnlocked = true;
			BlockState chestState = Blocks.CHEST.defaultBlockState()
				.setValue(ChestBlock.FACING, this.rewardChestFacing.getAxis().isHorizontal() ? this.rewardChestFacing : Direction.NORTH);
			sl.setBlock(this.rewardChestPos, chestState, 3);
			BlockEntity be = sl.getBlockEntity(this.rewardChestPos);
			if (be instanceof ChestBlockEntity chest) {
				chest.setLootTable(SUNKEN_TEMPLE_REWARD_LOOT, sl.getRandom().nextLong());
				chest.setChanged();
			}
			sl.sendParticles(
				ABYSSAL_CORE_DUST,
				this.rewardChestPos.getX() + 0.5, this.rewardChestPos.getY() + 1.0, this.rewardChestPos.getZ() + 0.5,
				28, 0.8, 0.7, 0.8, 0.08
			);
			sl.playSound(
				null,
				this.rewardChestPos.getX() + 0.5, this.rewardChestPos.getY() + 0.5, this.rewardChestPos.getZ() + 0.5,
				SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, this.getSoundSource(), 1.15f, 1.0f
			);
			AABB box = this.getBossBarArenaBox();
			if (box != null) {
				Component msg = Component.translatable("message.chroniclekeeps.sunken_temple.arena_unlocked");
				for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, box.inflate(8.0))) {
					sp.sendSystemMessage(msg);
				}
			}
		}
	}

	private static BlockState getSurroundingOpenState(ServerLevel sl, BlockPos pos) {
		int waterNeighbors = 0;
		for (Direction d : Direction.values()) {
			if (sl.getBlockState(pos.relative(d)).is(Blocks.WATER)) {
				waterNeighbors++;
			}
		}
		return waterNeighbors >= 2 ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
	}

	@Override
	public void die(DamageSource source) {
		this.pendingGeysers.clear();
		this.cleanupActiveAnchorProjectile();
		this.setAnchorThrown(false);
		this.entityData.set(DATA_ACTION_STATE, ACTION_NONE);
		if (this.level() instanceof ServerLevel sl && this.arenaConfigured) {
			unlockTempleArena(sl, true);
		}
		super.die(source);
	}

	@Override
	public void remove(RemovalReason reason) {
		this.cleanupActiveAnchorProjectile();
		super.remove(reason);
	}

	// =========================================================================
	// SOUNDS
	// =========================================================================
	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.CONDUIT_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.IRON_GOLEM_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.IRON_GOLEM_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		this.playSound(SoundEvents.IRON_GOLEM_STEP, 0.95f, 0.62f);
	}

	// =========================================================================
	// GECKOLIB 4 ANIMATION CONTROLLERS
	// =========================================================================
	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "main_controller", 3, state -> {
			if (this.isDeadOrDying()) {
				return state.setAndContinue(ANIM_DEATH);
			}
			int act = this.getActionState();
			if (act == ACTION_CLEAVE) {
				return state.setAndContinue(ANIM_CLEAVE);
			}
			if (act == ACTION_OVERHEAD) {
				return state.setAndContinue(ANIM_OVERHEAD);
			}
			if (act == ACTION_ANCHOR_WINDUP) {
				return state.setAndContinue(ANIM_ANCHOR_WINDUP);
			}
			if (act == ACTION_ANCHOR_RELEASE) {
				return state.setAndContinue(ANIM_ANCHOR_RELEASE);
			}
			if (act == ACTION_ANCHOR_PULL) {
				return state.setAndContinue(ANIM_ANCHOR_PULL);
			}
			if (act == ACTION_TIDAL_SLAM) {
				return state.setAndContinue(ANIM_TIDAL_SLAM);
			}
			if (act == ACTION_MAELSTROM) {
				return state.setAndContinue(ANIM_MAELSTROM);
			}
			if (state.isMoving() || this.getDeltaMovement().horizontalDistanceSqr() > 0.0025) {
				return state.setAndContinue(ANIM_WALK);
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
		// Always reset transient thrown-weapon state on chunk reload so Boss never reloads weaponless!
		this.setAnchorThrown(false);
		this.entityData.set(DATA_ACTION_STATE, ACTION_NONE);
	}

	private static ListTag writePosList(List<BlockPos> list) {
		ListTag lt = new ListTag();
		for (BlockPos p : list) {
			lt.add(NbtUtils.writeBlockPos(p));
		}
		return lt;
	}

	private static void readPosList(ListTag lt, List<BlockPos> out) {
		out.clear();
		for (int i = 0; i < lt.size(); i++) {
			int[] arr = lt.getIntArray(i);
			if (arr.length == 3) {
				out.add(new BlockPos(arr[0], arr[1], arr[2]));
			}
		}
	}

	// =========================================================================
	// COMBAT AI GOAL (GLOBAL SKILL LOCK + RANGE-AWARE 4-SKILL PRIORITY)
	// =========================================================================
	private static final class AbyssalColossusCombatGoal extends Goal {
		private final AbyssalAnchorColossusEntity boss;
		private int repathTicks = 0;

		AbyssalColossusCombatGoal(AbyssalAnchorColossusEntity boss) {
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
		public void stop() {
			this.boss.getNavigation().stop();
		}

		@Override
		public void tick() {
			LivingEntity target = this.boss.getTarget();
			if (target == null || !target.isAlive()) {
				return;
			}
			this.boss.getLookControl().setLookAt(target, 28.0f, 20.0f);

			// Global Skill Lock: never interrupt an active technique or recovery window!
			if (this.boss.getActionState() != ACTION_NONE) {
				this.boss.getNavigation().stop();
				return;
			}

			double dist = this.boss.distanceTo(target);
			boolean hasLos = this.boss.hasLineOfSight(target);

			// Select highest-priority ready skill when not recovery-locked
			if (this.boss.globalSkillLockTicks <= 0) {
				float hpFrac = this.boss.getHealth() / Math.max(1.0f, this.boss.getMaxHealth());

				// Skill 4: Abyssal Furnace Maelstrom (20-24s CD; prioritized <= 9.0b or < 75% HP)
				if (this.boss.maelstromCooldown <= 0 && (dist <= 9.0 || (hpFrac < 0.75f && dist <= 11.5))) {
					this.boss.maelstromCooldown = 400 + this.boss.getRandom().nextInt(81);
					this.boss.startAction(ACTION_MAELSTROM);
					return;
				}

				// Skill 2: Abyssal Chain Harpoon (11-14s CD; mid-far range 7.0 - 20.0b with LOS)
				if (this.boss.harpoonCooldown <= 0 && dist >= 7.0 && dist <= 20.0 && hasLos) {
					this.boss.harpoonCooldown = 220 + this.boss.getRandom().nextInt(61);
					this.boss.startAction(ACTION_ANCHOR_WINDUP);
					return;
				}

				// Skill 3: Tidal Tremor Slam (13-16s CD; range 4.0 - 15.0b)
				if (this.boss.tidalSlamCooldown <= 0 && dist >= 4.0 && dist <= 15.0) {
					this.boss.tidalSlamCooldown = 260 + this.boss.getRandom().nextInt(61);
					this.boss.startAction(ACTION_TIDAL_SLAM);
					return;
				}

				// Skill 1: Trọng Neo Phá Lãng (melee <= 4.6b alternating cleave & overhead)
				if (this.boss.meleeCooldown <= 0 && dist <= 4.6) {
					boolean overhead = (this.boss.meleeComboIndex % 2 == 1);
					this.boss.meleeComboIndex++;
					this.boss.startAction(overhead ? ACTION_OVERHEAD : ACTION_CLEAVE);
					return;
				}
			}

			// Steady menacing sea-floor advance toward target
			if (dist > 3.6) {
				if (--this.repathTicks <= 0) {
					this.repathTicks = 8;
					this.boss.getNavigation().moveTo(target, 1.05);
				}
			} else {
				this.boss.getNavigation().stop();
				this.boss.faceEntitySmooth(target, 14.0f);
			}
		}
	}
}

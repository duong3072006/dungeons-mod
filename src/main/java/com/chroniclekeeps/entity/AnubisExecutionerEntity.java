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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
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

/**
 * Sovereign Boss of Desert Tomb ({@code chroniclekeeps:anubis_executioner} —
 * "Thần Khuyển Cổ Mộ - Anubis").
 *
 * <ul>
 *   <li>Single-phase {@link net.minecraft.server.level.ServerBossEvent} ({@code YELLOW}, {@code NOTCHED_10}),
 *       strictly gated to {@code <= 18.0b} enter / {@code > 24.0b} exit + arena box.</li>
 *   <li>Strict head rotation clamp ({@code yaw [-45°, +45°]}, {@code pitch [-20°, +20°]}) with zero head
 *       keyframes in {@code anubis_executioner.animation.json}.</li>
 *   <li>4 Cataclysm-grade skills with Global Skill Lock, explicit 12-tick floor telegraph warnings before
 *       every Solar Obelisk eruption, fair 18-tick recovery window after Ultimate, and ZERO terrain destruction:
 *       <ol>
 *         <li>Thẩm Phán Khopesh — alternating horizontal 150° cleave ({@code +22°}) &amp; shield-breaking diagonal chop ({@code -22°}).</li>
 *         <li>Lướt Cát Trảm Hồn (Mirage Jackal Lunge) — 12t crouch charge + floor line telegraph -> high-speed dash -> X-cross dual Khopesh burst.</li>
 *         <li>Thái Dương Quang Trảm (Solar Halo Execution) — 14t halo spin windup -> 3 fan-spread 3D {@link AnubisKhopeshWaveEntity} waves ({@code 0°, ±20°}) + 3 delayed 6.0b {@code SOLAR_OBELISK_PILLAR}s.</li>
 *         <li>Phán Quyết Minh Giới (Tomb of Anubis Judgment) — 9.5b Egyptian Judgment Circle + 2 sequential waves of 4 {@code SOLAR_OBELISK_PILLAR}s + explosive 360° dual-arc spin + 18t recovery window.</li>
 *       </ol>
 *   </li>
 * </ul>
 */
public class AnubisExecutionerEntity extends BaseDungeonBossEntity implements GeoEntity {
	public static final ResourceKey<LootTable> DESERT_TOMB_REWARD_LOOT = ResourceKey.create(
		Registries.LOOT_TABLE,
		ChronicleKeepsMod.id("chests/desert_tomb_reward")
	);

	// Synced combat action states
	private static final EntityDataAccessor<Integer> DATA_ACTION_STATE =
		SynchedEntityData.defineId(AnubisExecutionerEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_TICK =
		SynchedEntityData.defineId(AnubisExecutionerEntity.class, EntityDataSerializers.INT);

	public static final int ACTION_NONE            = 0;
	public static final int ACTION_SLASH_1         = 1;
	public static final int ACTION_SLASH_2         = 2;
	public static final int ACTION_LUNGE_CHARGE    = 3;
	public static final int ACTION_LUNGE_DASH      = 4;
	public static final int ACTION_SOLAR_CAST      = 5;
	public static final int ACTION_JUDGMENT_DOMAIN = 6;

	// Skill timing constants (aligned 1:1 with anubis_executioner.animation.json)
	private static final int SLASH_1_HIT_TICK        = 10; // 0.50s
	private static final int SLASH_1_TOTAL_TICKS     = 20; // 1.00s
	private static final int SLASH_2_HIT_TICK        = 11; // 0.55s
	private static final int SLASH_2_TOTAL_TICKS     = 21; // 1.05s
	private static final int LUNGE_CHARGE_TICKS      = 12; // 0.60s
	private static final int LUNGE_DASH_MOVE_END     = 5;  // 0.25s explosive dash
	private static final int LUNGE_DASH_TOTAL_TICKS  = 17; // 0.85s
	private static final int SOLAR_CAST_FIRE_TICK    = 15; // 0.75s (after 14t windup)
	private static final int SOLAR_CAST_TOTAL_TICKS  = 28; // 1.40s
	private static final int JUDGMENT_SEAL_TICK      = 7;  // 0.35s khopesh plunge
	private static final int JUDGMENT_WAVE_1_WARN    = 14; // erupts at t=26 (12t warn)
	private static final int JUDGMENT_WAVE_2_WARN    = 28; // erupts at t=40 (12t warn)
	private static final int JUDGMENT_FINALE_TICK    = 47; // 2.35s 360° dual-arc burst
	private static final int JUDGMENT_TOTAL_TICKS    = 62; // 3.10s + 18t recovery lock!
	private static final int OBELISK_WARNING_TICKS   = 12; // 0.60s telegraph before eruption
	private static final double JUDGMENT_RADIUS      = 9.5;

	// Egyptian solar-sand VFX dust palette
	private static final DustParticleOptions SOLAR_GOLD_DUST =
		new DustParticleOptions(new Vector3f(1.00f, 0.82f, 0.30f), 1.05f);
	private static final DustParticleOptions ANUBIS_CYAN_DUST =
		new DustParticleOptions(new Vector3f(0.10f, 0.85f, 0.85f), 0.95f);
	// Ultra-restrained ambient telemetry (scale=0.55f every 9t — zero visual clutter over face/halo!)
	private static final DustParticleOptions AMBIENT_DESERT_SAND =
		new DustParticleOptions(new Vector3f(0.85f, 0.70f, 0.37f), 0.55f);
	private static final DustParticleOptions AMBIENT_CYAN_SPARK =
		new DustParticleOptions(new Vector3f(0.10f, 0.88f, 0.88f), 0.55f);

	// GeckoLib 4 Animations
	private static final RawAnimation ANIM_IDLE            = RawAnimation.begin().thenLoop("animation.anubis_executioner.idle");
	private static final RawAnimation ANIM_WALK            = RawAnimation.begin().thenLoop("animation.anubis_executioner.walk");
	private static final RawAnimation ANIM_SLASH_1         = RawAnimation.begin().thenPlay("animation.anubis_executioner.attack_slash_1");
	private static final RawAnimation ANIM_SLASH_2         = RawAnimation.begin().thenPlay("animation.anubis_executioner.attack_slash_2");
	private static final RawAnimation ANIM_LUNGE_CHARGE    = RawAnimation.begin().thenPlayAndHold("animation.anubis_executioner.lunge_charge");
	private static final RawAnimation ANIM_LUNGE_DASH      = RawAnimation.begin().thenPlay("animation.anubis_executioner.lunge_dash");
	private static final RawAnimation ANIM_SOLAR_CAST      = RawAnimation.begin().thenPlay("animation.anubis_executioner.solar_cast");
	private static final RawAnimation ANIM_JUDGMENT_DOMAIN = RawAnimation.begin().thenPlay("animation.anubis_executioner.judgment_domain");
	private static final RawAnimation ANIM_DEATH           = RawAnimation.begin().thenPlayAndHold("animation.anubis_executioner.death");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	// Combat cooldowns & Global Skill Lock
	private int actionTimer = 0;
	private int globalSkillLockTicks = 0;
	private int meleeCooldown = 0;
	private int lungeCooldown = 90;
	private int solarCastCooldown = 140;
	private int judgmentCooldown = 210;
	private int meleeComboIndex = 0;
	private Vec3 lockedLungeDir = new Vec3(0.0, 0.0, 1.0);
	private final Set<Integer> lungeHitIds = new HashSet<>();

	// Pending delayed Solar Obelisk eruptions (each preceded by a 12-tick floor OBELISK_WARNING!)
	private final List<PendingObelisk> pendingObelisks = new ArrayList<>();

	// Desert Tomb Boss Chamber Arena Lock metadata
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

	private static final class PendingObelisk {
		final Vec3 pos;
		final float damage;
		int ticksLeft;

		PendingObelisk(Vec3 pos, int delayTicks, float damage) {
			this.pos = pos;
			this.ticksLeft = delayTicks;
			this.damage = damage;
		}
	}

	public AnubisExecutionerEntity(EntityType<? extends Monster> entityType, Level level) {
		super(
			entityType,
			level,
			Component.translatable("bossbar.chroniclekeeps.anubis_executioner"),
			BossEvent.BossBarColor.YELLOW,
			BossEvent.BossBarOverlay.NOTCHED_10,
			false
		);
		this.xpReward = 480;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 480.0)
			.add(Attributes.ARMOR, 12.0)
			.add(Attributes.ARMOR_TOUGHNESS, 6.0)
			.add(Attributes.ATTACK_DAMAGE, 14.0)
			.add(Attributes.ATTACK_KNOCKBACK, 1.25)
			.add(Attributes.MOVEMENT_SPEED, 0.30)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.85)
			.add(Attributes.FOLLOW_RANGE, 42.0)
			.add(Attributes.STEP_HEIGHT, 1.5);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ACTION_STATE, ACTION_NONE);
		builder.define(DATA_ACTION_TICK, 0);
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

	// =========================================================================
	// AI GOALS REGISTRATION
	// =========================================================================
	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new AnubisCombatGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 22.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(
			this, Player.class, 4, true, false,
			e -> e instanceof Player p && !p.isCreative() && !p.isSpectator()
		));
	}

	// =========================================================================
	// MAIN TICK & RESTRAINED CLIENT AMBIENT PARTICLES
	// =========================================================================
	@Override
	public void aiStep() {
		super.aiStep();
		if (this.level().isClientSide && this.isAlive()) {
			spawnClientAmbientParticles();
		}
	}

	private void spawnClientAmbientParticles() {
		// Ultra-restrained desert telemetry: 1 fine mote (scale=0.55f) every 9 ticks — ZERO face/halo spam!
		if (this.tickCount % 9 != 0) {
			return;
		}
		float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		double fwdX = -Mth.sin(yawRad);
		double fwdZ =  Mth.cos(yawRad);
		double rightX = -fwdZ;
		double rightZ =  fwdX;

		boolean cyanRuneSpark = ((this.tickCount / 9) % 2 == 1);
		if (cyanRuneSpark) {
			double rx = this.getX() + rightX * 1.15 + fwdX * 0.75 + (this.random.nextDouble() - 0.5) * 0.35;
			double ry = this.getY() + 1.55 + (this.random.nextDouble() - 0.5) * 0.30;
			double rz = this.getZ() + rightZ * 1.15 + fwdZ * 0.75 + (this.random.nextDouble() - 0.5) * 0.35;
			this.level().addParticle(AMBIENT_CYAN_SPARK, rx, ry, rz, 0.0, 0.025, 0.0);
		} else {
			double sx = this.getX() + (this.random.nextDouble() - 0.5) * 1.1;
			double sy = this.getY() + 0.35 + this.random.nextDouble() * 0.65;
			double sz = this.getZ() + (this.random.nextDouble() - 0.5) * 1.1;
			this.level().addParticle(AMBIENT_DESERT_SAND, sx, sy, sz, -fwdX * 0.02, 0.015, -fwdZ * 0.02);
		}
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (!this.isAlive()) {
			return;
		}

		if (this.meleeCooldown > 0) this.meleeCooldown--;
		if (this.lungeCooldown > 0) this.lungeCooldown--;
		if (this.solarCastCooldown > 0) this.solarCastCooldown--;
		if (this.judgmentCooldown > 0) this.judgmentCooldown--;
		if (this.globalSkillLockTicks > 0) this.globalSkillLockTicks--;

		tickPendingObelisks();
		tickArenaState();

		int action = this.getActionState();
		if (action != ACTION_NONE) {
			this.actionTimer++;
			this.entityData.set(DATA_ACTION_TICK, this.actionTimer);
			tickActiveSkill(action, this.actionTimer);
		}
	}

	// =========================================================================
	// SKILL STATE MACHINE (GLOBAL SKILL LOCK, ZERO BLOCK DESTRUCTION)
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
			case ACTION_SLASH_1 -> {
				if (t <= 7 && target != null) {
					faceEntitySmooth(target, 24.0f);
				}
				if (t == SLASH_1_HIT_TICK) {
					performKhopeshCleave(sl);
				}
				if (t >= SLASH_1_TOTAL_TICKS) {
					this.meleeCooldown = 12;
					finishAction(5);
				}
			}
			case ACTION_SLASH_2 -> {
				if (t <= 8 && target != null) {
					faceEntitySmooth(target, 24.0f);
				}
				if (t == SLASH_2_HIT_TICK) {
					performKhopeshDiagonalChop(sl);
				}
				if (t >= SLASH_2_TOTAL_TICKS) {
					this.meleeCooldown = 14;
					finishAction(7);
				}
			}
			case ACTION_LUNGE_CHARGE -> {
				if (t <= 9 && target != null) {
					faceEntitySmooth(target, 28.0f);
					Vec3 toT = target.position().subtract(this.position());
					Vec3 flat = new Vec3(toT.x, 0.0, toT.z);
					if (flat.lengthSqr() > 1.0E-4) {
						this.lockedLungeDir = flat.normalize();
					}
				}
				if (t == 1) {
					sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.WOLF_GROWL, this.getSoundSource(), 1.20f, 0.72f);
					sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.SAND_BREAK, this.getSoundSource(), 1.00f, 0.88f);
				}
				// Physical desert sand-dust telegraph kicking up along the lunge path (no neon floor dots!)
				if (t % 2 == 0) {
					for (int step = 1; step <= 7; step++) {
						double dist = step * 1.25;
						double tx = this.getX() + this.lockedLungeDir.x * dist;
						double tz = this.getZ() + this.lockedLungeDir.z * dist;
						sl.sendParticles(
							new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()),
							tx, this.getY() + 0.18, tz, 3, 0.22, 0.10, 0.22, 0.06
						);
					}
				}
				if (t >= LUNGE_CHARGE_TICKS) {
					this.lungeHitIds.clear();
					sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.TRIDENT_THROW.value(), this.getSoundSource(), 1.30f, 0.92f);
					startAction(ACTION_LUNGE_DASH);
				}
			}
			case ACTION_LUNGE_DASH -> {
				if (t <= LUNGE_DASH_MOVE_END) {
					performLungeDashStep(sl, t);
				}
				if (t == LUNGE_DASH_MOVE_END) {
					performLungeEndpointCrossBurst(sl);
				}
				if (t >= LUNGE_DASH_TOTAL_TICKS) {
					finishAction(10);
				}
			}
			case ACTION_SOLAR_CAST -> {
				if (t <= 13 && target != null) {
					faceEntitySmooth(target, 24.0f);
				}
				if (t == 1) {
					sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BELL_RESONATE, this.getSoundSource(), 1.25f, 1.15f);
				}
				if (t >= 4 && t <= 14 && t % 2 == 0) {
					Vec3 haloPos = this.position().add(0.0, 3.3, 0.0);
					sl.sendParticles(SOLAR_GOLD_DUST, haloPos.x, haloPos.y, haloPos.z, 5, 0.85, 0.55, 0.85, 0.03);
				}
				if (t == SOLAR_CAST_FIRE_TICK) {
					performSolarHaloExecution(sl, target);
				}
				if (t >= SOLAR_CAST_TOTAL_TICKS) {
					finishAction(12);
				}
			}
			case ACTION_JUDGMENT_DOMAIN -> {
				// Beat 1 (t=1..22): Plunge Khopesh -> Erupting desert sandstorm & sandstone shatter (zero floor magic circle!)
				if (t == 1) {
					sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.WOLF_HOWL, this.getSoundSource(), 1.45f, 0.55f);
				}
				if (t == JUDGMENT_SEAL_TICK) {
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SANDSTONE.defaultBlockState()),
						this.getX(), this.getY() + 0.35, this.getZ(), 36, 1.8, 0.5, 1.8, 0.24
					);
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()),
						this.getX(), this.getY() + 0.50, this.getZ(), 48, 3.6, 0.7, 3.6, 0.22
					);
					sl.sendParticles(SOLAR_GOLD_DUST, this.getX(), this.getY() + 1.1, this.getZ(), 18, 2.2, 0.6, 2.2, 0.08);
					sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.SAND_BREAK, this.getSoundSource(), 1.45f, 0.65f);
					sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BELL_RESONATE, this.getSoundSource(), 1.15f, 0.82f);
				}
				// Swirling physical desert sand gusts rising across the arena while Judgment lasts
				if (t > JUDGMENT_SEAL_TICK && t < JUDGMENT_FINALE_TICK && t % 3 == 0) {
					for (int i = 0; i < 6; i++) {
						double a = this.random.nextDouble() * Math.PI * 2.0;
						double r = 2.0 + this.random.nextDouble() * (JUDGMENT_RADIUS - 2.0);
						double sx = this.getX() + Math.cos(a) * r;
						double sz = this.getZ() + Math.sin(a) * r;
						sl.sendParticles(
							new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()),
							sx, this.getY() + 0.30, sz, 3, 0.35, 0.30, 0.35, 0.12
						);
						if (i % 2 == 0) {
							sl.sendParticles(SOLAR_GOLD_DUST, sx, this.getY() + 0.75, sz, 1, 0.25, 0.35, 0.25, 0.04);
						}
					}
				}
				// Beat 2: Two sequential waves of 4 Solar Obelisk Pillars (each preceded by 12t floor warning!)
				if (t == JUDGMENT_WAVE_1_WARN) {
					scheduleJudgmentObeliskWave(sl, target, 4.3, 0.0, 12.5f);
				}
				if (t == JUDGMENT_WAVE_2_WARN) {
					scheduleJudgmentObeliskWave(sl, target, 6.9, Math.PI / 4.0, 13.5f);
				}
				// Finale: Explosive 360° Khopesh spin unleashing 2 ring-closing arcs + 9.5b shockwave!
				if (t == JUDGMENT_FINALE_TICK) {
					performJudgmentFinaleBurst(sl);
				}
				if (t >= JUDGMENT_TOTAL_TICKS) {
					// Fair 18-tick counter-attack recovery window!
					finishAction(18);
				}
			}
		}
	}

	/** Skill 1A — Wide 150° horizontal Khopesh cleave (+22° roll). */
	private void performKhopeshCleave(ServerLevel sl) {
		float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		Vec3 fwd = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad)).normalize();

		sl.addFreshEntity(AnubisVfxEntity.create(
			sl,
			this.position().add(0.0, 1.80, 0.0),
			AnubisVfxEntity.VARIANT_KHOPESH_SLASH_ARC,
			this.yBodyRot, 2.0f, 22.0f,
			4.75f, 9, 0
		));
		sl.sendParticles(SOLAR_GOLD_DUST, this.getX() + fwd.x * 2.5, this.getY() + 1.8, this.getZ() + fwd.z * 2.5, 12, 1.1, 0.45, 1.1, 0.06);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.25f, 0.85f);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.TRIDENT_THROW.value(), this.getSoundSource(), 0.95f, 1.10f);

		AABB box = this.getBoundingBox().inflate(4.9, 1.7, 4.9);
		double cosHalf = Math.cos(Math.toRadians(75.0));
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidCombatTarget)) {
			Vec3 toV = victim.position().subtract(this.position());
			double dist = toV.horizontalDistance();
			if (dist > 4.9) continue;
			Vec3 hDir = dist > 1.0E-4 ? new Vec3(toV.x / dist, 0.0, toV.z / dist) : fwd;
			if (dist <= 2.1 || hDir.dot(fwd) >= cosHalf) {
				victim.hurt(this.damageSources().mobAttack(this), 14.0f);
				victim.setDeltaMovement(victim.getDeltaMovement().add(hDir.x * 0.72, 0.24, hDir.z * 0.72));
				victim.hurtMarked = true;
			}
		}
	}

	/** Skill 1B — Diagonal overhead Khopesh chop (-22° roll, cracks shields). */
	private void performKhopeshDiagonalChop(ServerLevel sl) {
		float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		Vec3 fwd = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad)).normalize();
		Vec3 hitPos = this.position().add(fwd.scale(2.75));

		sl.addFreshEntity(AnubisVfxEntity.create(
			sl,
			this.position().add(0.0, 2.05, 0.0),
			AnubisVfxEntity.VARIANT_KHOPESH_SLASH_ARC,
			this.yBodyRot, 0.0f, -22.0f,
			4.65f, 9, 0
		));
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SANDSTONE.defaultBlockState()),
			hitPos.x, hitPos.y + 0.35, hitPos.z, 22, 0.95, 0.40, 0.95, 0.20
		);
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()),
			hitPos.x, hitPos.y + 0.45, hitPos.z, 18, 1.0, 0.45, 1.0, 0.16
		);
		sl.sendParticles(SOLAR_GOLD_DUST, hitPos.x, hitPos.y + 0.8, hitPos.z, 8, 0.7, 0.45, 0.7, 0.06);
		sl.playSound(null, hitPos.x, hitPos.y, hitPos.z, SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.25f, 0.85f);
		sl.playSound(null, hitPos.x, hitPos.y, hitPos.z, SoundEvents.TRIDENT_THROW.value(), this.getSoundSource(), 1.05f, 1.10f);

		AABB box = new AABB(hitPos, hitPos).inflate(3.0, 2.4, 3.0);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidCombatTarget)) {
			if (victim instanceof Player player && player.isBlocking()) {
				player.disableShield();
				sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SHIELD_BREAK, this.getSoundSource(), 1.0f, 0.90f);
			}
			victim.hurt(this.damageSources().mobAttack(this), 16.0f);
			Vec3 push = victim.position().subtract(this.position());
			Vec3 pDir = push.horizontalDistanceSqr() > 1.0E-4 ? new Vec3(push.x, 0.0, push.z).normalize() : fwd;
			victim.setDeltaMovement(victim.getDeltaMovement().add(pDir.x * 0.62, 0.30, pDir.z * 0.62));
			victim.hurtMarked = true;
		}
	}

	/** Skill 2 Beat 2 — High-speed golden sand mirage dash step. */
	private void performLungeDashStep(ServerLevel sl, int t) {
		double speed = 1.42;
		Vec3 dashVel = new Vec3(this.lockedLungeDir.x * speed, this.onGround() ? 0.06 : this.getDeltaMovement().y, this.lockedLungeDir.z * speed);
		this.setDeltaMovement(dashVel);
		this.hurtMarked = true;

		float dashYaw = (float) (Mth.atan2(this.lockedLungeDir.z, this.lockedLungeDir.x) * Mth.RAD_TO_DEG) - 90.0f;
		this.setYRot(dashYaw);
		this.yBodyRot = dashYaw;
		this.yHeadRot = dashYaw;

		sl.sendParticles(SOLAR_GOLD_DUST, this.getX(), this.getY() + 1.1, this.getZ(), 7, 0.55, 0.70, 0.55, 0.06);
		sl.sendParticles(ANUBIS_CYAN_DUST, this.getX(), this.getY() + 1.4, this.getZ(), 4, 0.45, 0.55, 0.45, 0.05);

		AABB pathBox = this.getBoundingBox().inflate(1.55, 0.6, 1.55);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, pathBox, this::isValidCombatTarget)) {
			if (this.lungeHitIds.add(victim.getId())) {
				victim.hurt(this.damageSources().mobAttack(this), 13.0f);
				victim.setDeltaMovement(victim.getDeltaMovement().add(this.lockedLungeDir.x * 0.75, 0.28, this.lockedLungeDir.z * 0.75));
				victim.hurtMarked = true;
			}
		}
	}

	/** Skill 2 Finale — Explosive X-cross dual Khopesh crescent burst at dash endpoint. */
	private void performLungeEndpointCrossBurst(ServerLevel sl) {
		this.setDeltaMovement(this.getDeltaMovement().multiply(0.18, 1.0, 0.18));
		Vec3 center = this.position().add(0.0, 1.85, 0.0);

		sl.addFreshEntity(AnubisVfxEntity.create(
			sl, center, AnubisVfxEntity.VARIANT_KHOPESH_SLASH_ARC,
			this.yBodyRot, 0.0f, 30.0f, 5.1f, 10, 0
		));
		sl.addFreshEntity(AnubisVfxEntity.create(
			sl, center, AnubisVfxEntity.VARIANT_KHOPESH_SLASH_ARC,
			this.yBodyRot, 0.0f, -30.0f, 5.1f, 10, 0
		));
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()),
			this.getX(), this.getY() + 0.35, this.getZ(), 28, 1.6, 0.45, 1.6, 0.22
		);
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SANDSTONE.defaultBlockState()),
			this.getX(), this.getY() + 0.30, this.getZ(), 18, 1.2, 0.40, 1.2, 0.18
		);
		sl.sendParticles(SOLAR_GOLD_DUST, this.getX(), this.getY() + 1.1, this.getZ(), 12, 1.1, 0.5, 1.1, 0.08);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.35f, 0.80f);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.TRIDENT_THROW.value(), this.getSoundSource(), 1.25f, 1.15f);

		AABB burstBox = this.getBoundingBox().inflate(4.4, 2.0, 4.4);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, burstBox, this::isValidCombatTarget)) {
			victim.hurt(this.damageSources().mobAttack(this), 15.0f);
			Vec3 away = victim.position().subtract(this.position());
			Vec3 dir = away.horizontalDistanceSqr() > 1.0E-4 ? new Vec3(away.x, 0.0, away.z).normalize() : this.lockedLungeDir;
			victim.setDeltaMovement(victim.getDeltaMovement().add(dir.x * 0.90, 0.34, dir.z * 0.90));
			victim.hurtMarked = true;
		}
	}

	/** Skill 3 — Launches 3 fan-spread 3D Khopesh waves (0°, ±20°) + 3 delayed Solar Obelisks under target! */
	private void performSolarHaloExecution(ServerLevel sl, @Nullable LivingEntity target) {
		Vec3 origin = this.position().add(0.0, 2.05, 0.0);
		float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		Vec3 baseDir = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad)).normalize();
		if (target != null && target.isAlive()) {
			Vec3 toT = target.position().add(0.0, target.getBbHeight() * 0.45, 0.0).subtract(origin);
			if (toT.lengthSqr() > 1.0E-4) {
				baseDir = toT.normalize();
			}
		}

		// 3 fan-spread golden-cyan 3D Khopesh energy waves (0°, +20°, -20°)
		float[] fanDegs = {0.0f, 20.0f, -20.0f};
		float[] rollDegs = {0.0f, 16.0f, -16.0f};
		for (int i = 0; i < fanDegs.length; i++) {
			Vec3 shotDir = baseDir.yRot(fanDegs[i] * Mth.DEG_TO_RAD);
			AnubisKhopeshWaveEntity wave = new AnubisKhopeshWaveEntity(
				sl, this, origin.add(shotDir.scale(1.1)), shotDir, rollDegs[i], 13.5f
			);
			sl.addFreshEntity(wave);
		}

		// Summon 3 Solar Obelisk Pillars around target (each preceded by 12t floor OBELISK_WARNING!)
		Vec3 anchor = target != null && target.isAlive()
			? target.position()
			: this.position().add(baseDir.x * 7.5, 0.0, baseDir.z * 7.5);
		double baseAng = this.random.nextDouble() * Math.PI * 2.0;
		scheduleObeliskWithWarning(sl, anchor.x, anchor.y, anchor.z, 13.0f);
		for (int k = 0; k < 2; k++) {
			double ang = baseAng + k * Math.PI + (this.random.nextDouble() - 0.5) * 0.4;
			double ox = anchor.x + Math.cos(ang) * 3.1;
			double oz = anchor.z + Math.sin(ang) * 3.1;
			scheduleObeliskWithWarning(sl, ox, anchor.y, oz, 13.0f);
		}

		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.30f, 0.90f);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.TRIDENT_THROW.value(), this.getSoundSource(), 1.25f, 1.10f);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BELL_RESONATE, this.getSoundSource(), 1.20f, 1.20f);
	}

	/** Skill 4 Wave Helper — Schedules 4 telegraphed Solar Obelisk Pillars inside the 9.5b Judgment Circle. */
	private void scheduleJudgmentObeliskWave(
		ServerLevel sl, @Nullable LivingEntity target, double ringRadius, double angleOffset, float damage
	) {
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BELL_RESONATE, this.getSoundSource(), 1.15f, 1.30f);
		for (int i = 0; i < 4; i++) {
			double ang = angleOffset + (i * Math.PI * 0.5);
			double ox = this.getX() + Math.cos(ang) * ringRadius;
			double oz = this.getZ() + Math.sin(ang) * ringRadius;
			// Slightly bias first pillar toward target if inside Judgment Circle so dodging stays lively!
			if (i == 0 && target != null && target.isAlive() && target.distanceToSqr(this) <= JUDGMENT_RADIUS * JUDGMENT_RADIUS) {
				ox = Mth.lerp(0.65, ox, target.getX());
				oz = Mth.lerp(0.65, oz, target.getZ());
			}
			scheduleObeliskWithWarning(sl, ox, this.getY(), oz, damage);
		}
	}

	private void scheduleObeliskWithWarning(ServerLevel sl, double x, double refY, double z, float damage) {
		double floorY = findFloorY(sl, x, refY, z);
		Vec3 pos = new Vec3(x, floorY, z);
		// Immediate physical sand/sandstone ground fracture warning (zero glowing Eye-of-Horus floor ring!)
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SANDSTONE.defaultBlockState()),
			pos.x, pos.y + 0.18, pos.z, 10, 0.65, 0.14, 0.65, 0.08
		);
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()),
			pos.x, pos.y + 0.22, pos.z, 10, 0.70, 0.18, 0.70, 0.10
		);
		sl.playSound(null, pos.x, pos.y, pos.z, SoundEvents.SAND_BREAK, this.getSoundSource(), 0.75f, 0.85f);
		this.pendingObelisks.add(new PendingObelisk(pos, OBELISK_WARNING_TICKS, damage));
	}

	private void tickPendingObelisks() {
		if (this.pendingObelisks.isEmpty() || !(this.level() instanceof ServerLevel sl)) {
			return;
		}
		Iterator<PendingObelisk> it = this.pendingObelisks.iterator();
		while (it.hasNext()) {
			PendingObelisk po = it.next();
			po.ticksLeft--;
			if (po.ticksLeft > 0) {
				// Continuous bubbling sand & sandstone rubble warning every 2 ticks before eruption!
				if (po.ticksLeft % 2 == 0) {
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()),
						po.pos.x, po.pos.y + 0.20, po.pos.z, 7, 0.60, 0.18, 0.60, 0.10
					);
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SANDSTONE.defaultBlockState()),
						po.pos.x, po.pos.y + 0.16, po.pos.z, 5, 0.55, 0.15, 0.55, 0.08
					);
				}
			} else {
				eruptSolarObelisk(sl, po.pos, po.damage);
				it.remove();
			}
		}
	}

	private void eruptSolarObelisk(ServerLevel sl, Vec3 pos, float damage) {
		sl.addFreshEntity(AnubisVfxEntity.create(
			sl, pos, AnubisVfxEntity.VARIANT_SOLAR_OBELISK_PILLAR,
			0.0f, 0.0f, 0.0f, 1.30f, 15, 0
		));
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SANDSTONE.defaultBlockState()),
			pos.x, pos.y + 0.45, pos.z, 18, 0.70, 0.55, 0.70, 0.20
		);
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()),
			pos.x, pos.y + 0.85, pos.z, 22, 0.75, 1.15, 0.75, 0.18
		);
		sl.sendParticles(SOLAR_GOLD_DUST, pos.x, pos.y + 1.8, pos.z, 10, 0.50, 1.6, 0.50, 0.06);
		sl.playSound(null, pos.x, pos.y, pos.z, SoundEvents.TRIDENT_THUNDER.value(), this.getSoundSource(), 0.85f, 1.15f);

		AABB colBox = new AABB(pos.x - 1.55, pos.y - 0.5, pos.z - 1.55, pos.x + 1.55, pos.y + 6.0, pos.z + 1.55);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, colBox, this::isValidCombatTarget)) {
			victim.hurt(this.damageSources().mobAttack(this), damage);
			Vec3 cur = victim.getDeltaMovement();
			victim.setDeltaMovement(cur.x * 0.45, Math.max(cur.y, 0.68), cur.z * 0.45);
			victim.hurtMarked = true;
		}
	}

	/** Skill 4 Finale — Explosive 360° Khopesh spin unleashing 2 ring-closing arcs + roaring desert sandstorm burst! */
	private void performJudgmentFinaleBurst(ServerLevel sl) {
		sl.addFreshEntity(AnubisVfxEntity.create(
			sl, this.position().add(0.0, 1.90, 0.0), AnubisVfxEntity.VARIANT_KHOPESH_SLASH_ARC,
			this.yBodyRot, 0.0f, 5.0f, 7.2f, 12, 0
		));
		sl.addFreshEntity(AnubisVfxEntity.create(
			sl, this.position().add(0.0, 1.90, 0.0), AnubisVfxEntity.VARIANT_KHOPESH_SLASH_ARC,
			this.yBodyRot + 180.0f, 0.0f, -5.0f, 7.2f, 12, 0
		));

		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()),
			this.getX(), this.getY() + 0.8, this.getZ(), 64, 3.8, 0.9, 3.8, 0.28
		);
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SANDSTONE.defaultBlockState()),
			this.getX(), this.getY() + 0.5, this.getZ(), 42, 3.2, 0.6, 3.2, 0.24
		);
		sl.sendParticles(SOLAR_GOLD_DUST, this.getX(), this.getY() + 1.5, this.getZ(), 24, 3.0, 0.9, 3.0, 0.10);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 1.15f, 0.72f);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.TRIDENT_THUNDER.value(), this.getSoundSource(), 1.10f, 0.85f);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.40f, 0.65f);

		AABB box = this.getBoundingBox().inflate(JUDGMENT_RADIUS, 3.5, JUDGMENT_RADIUS);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidCombatTarget)) {
			Vec3 away = victim.position().subtract(this.position());
			double dist = away.horizontalDistance();
			if (dist > JUDGMENT_RADIUS) continue;
			Vec3 dir = dist > 1.0E-4 ? new Vec3(away.x / dist, 0.0, away.z / dist) : new Vec3(1.0, 0.0, 0.0);
			victim.hurt(this.damageSources().mobAttack(this), 17.5f);
			victim.setDeltaMovement(dir.x * 1.18, 0.42, dir.z * 1.18);
			victim.hurtMarked = true;
			victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));
		}
	}

	private double findFloorY(ServerLevel sl, double x, double refY, double z) {
		BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos(Mth.floor(x), Mth.floor(refY) + 2, Mth.floor(z));
		for (int dy = 0; dy < 8; dy++) {
			BlockState st = sl.getBlockState(mp);
			if (!st.isAir() && st.isSolidRender(sl, mp)) {
				return mp.getY() + 1.0;
			}
			mp.move(Direction.DOWN);
		}
		return refY;
	}

	private boolean isValidCombatTarget(LivingEntity e) {
		if (!e.isAlive() || e == this || e instanceof AnubisExecutionerEntity) {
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
	// DESERT TOMB ARENA LOCK & SOVEREIGN REWARD CHEST
	// =========================================================================
	public void configureDesertTombArena(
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

		// Keep Boss cleanly inside the Desert Tomb sanctum
		if (this.arenaMin != null && this.arenaMax != null && this.homePos != null && this.tickCount % 20 == 0) {
			if (this.getX() < this.arenaMin.getX() + 1.5 || this.getX() > this.arenaMax.getX() - 1.5
				|| this.getZ() < this.arenaMin.getZ() + 1.5 || this.getZ() > this.arenaMax.getZ() - 1.5) {
				this.moveTo(this.homePos.getX() + 0.5, this.homePos.getY(), this.homePos.getZ() + 0.5, this.getYRot(), 0.0f);
			}
		}

		boolean hasEngagedPlayer = this.getTarget() != null && this.getTarget().isAlive();
		if (!this.arenaLocked && hasEngagedPlayer) {
			lockTombArena(sl);
		} else if (this.arenaLocked && !hasEngagedPlayer && this.tickCount % 40 == 0) {
			AABB box = this.getBossBarArenaBox();
			boolean anyPlayerInArena = box != null && !sl.getEntitiesOfClass(
				Player.class, box, p -> p.isAlive() && !p.isSpectator() && !p.isCreative()
			).isEmpty();
			if (!anyPlayerInArena) {
				unlockTombArena(sl, false);
				this.setHealth(this.getMaxHealth());
			}
		}
	}

	private void lockTombArena(ServerLevel sl) {
		this.arenaLocked = true;
		for (int i = 0; i < this.gateInnerBlocks.size(); i++) {
			BlockPos p = this.gateInnerBlocks.get(i);
			if (sl.getBlockState(p).isAir()) {
				BlockState seal = (i % 5 == 0)
					? Blocks.CYAN_STAINED_GLASS.defaultBlockState()
					: Blocks.YELLOW_STAINED_GLASS.defaultBlockState();
				sl.setBlock(p, seal, 3);
			}
		}
		for (BlockPos p : this.gateOuterBlocks) {
			if (sl.getBlockState(p).isAir()) {
				sl.setBlock(p, Blocks.BARRIER.defaultBlockState(), 3);
			}
		}
		for (BlockPos p : this.chestSealBlocks) {
			if (sl.getBlockState(p).isAir()) {
				sl.setBlock(p, Blocks.YELLOW_STAINED_GLASS.defaultBlockState(), 3);
			}
		}
		sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BEACON_ACTIVATE, this.getSoundSource(), 1.30f, 0.85f);
		AABB box = this.getBossBarArenaBox();
		if (box != null) {
			Component msg = Component.translatable("message.chroniclekeeps.desert_tomb.arena_locked");
			for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, box.inflate(4.0))) {
				sp.sendSystemMessage(msg);
			}
		}
	}

	private void unlockTombArena(ServerLevel sl, boolean spawnReward) {
		this.arenaLocked = false;
		for (BlockPos p : this.gateInnerBlocks) {
			BlockState st = sl.getBlockState(p);
			if (st.is(Blocks.YELLOW_STAINED_GLASS) || st.is(Blocks.CYAN_STAINED_GLASS)) {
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
			if (st.is(Blocks.YELLOW_STAINED_GLASS) || st.is(Blocks.CYAN_STAINED_GLASS)) {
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
				chest.setLootTable(DESERT_TOMB_REWARD_LOOT, sl.getRandom().nextLong());
				chest.setChanged();
			}
			sl.sendParticles(
				SOLAR_GOLD_DUST,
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
				Component msg = Component.translatable("message.chroniclekeeps.desert_tomb.arena_unlocked");
				for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, box.inflate(8.0))) {
					sp.sendSystemMessage(msg);
				}
			}
		}
	}

	@Override
	public void die(DamageSource source) {
		this.pendingObelisks.clear();
		this.lungeHitIds.clear();
		this.entityData.set(DATA_ACTION_STATE, ACTION_NONE);
		if (this.level() instanceof ServerLevel sl && this.arenaConfigured) {
			unlockTombArena(sl, true);
		}
		super.die(source);
	}

	// =========================================================================
	// SOUNDS
	// =========================================================================
	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.WOLF_GROWL;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.WOLF_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.WOLF_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 0.62f;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		this.playSound(SoundEvents.SAND_STEP, 0.85f, 0.78f);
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
			if (act == ACTION_SLASH_1) {
				return state.setAndContinue(ANIM_SLASH_1);
			}
			if (act == ACTION_SLASH_2) {
				return state.setAndContinue(ANIM_SLASH_2);
			}
			if (act == ACTION_LUNGE_CHARGE) {
				return state.setAndContinue(ANIM_LUNGE_CHARGE);
			}
			if (act == ACTION_LUNGE_DASH) {
				return state.setAndContinue(ANIM_LUNGE_DASH);
			}
			if (act == ACTION_SOLAR_CAST) {
				return state.setAndContinue(ANIM_SOLAR_CAST);
			}
			if (act == ACTION_JUDGMENT_DOMAIN) {
				return state.setAndContinue(ANIM_JUDGMENT_DOMAIN);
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
	private static final class AnubisCombatGoal extends Goal {
		private final AnubisExecutionerEntity boss;
		private int repathTicks = 0;

		AnubisCombatGoal(AnubisExecutionerEntity boss) {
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
			this.boss.getLookControl().setLookAt(target, 30.0f, 20.0f);

			// Global Skill Lock: never interrupt an active technique!
			if (this.boss.getActionState() != ACTION_NONE) {
				this.boss.getNavigation().stop();
				return;
			}

			double dist = this.boss.distanceTo(target);
			boolean hasLos = this.boss.hasLineOfSight(target);

			if (this.boss.globalSkillLockTicks <= 0) {
				float hpFrac = this.boss.getHealth() / Math.max(1.0f, this.boss.getMaxHealth());

				// Skill 4: Phán Quyết Minh Giới (CD 400-480t; prioritized <= 10.0b or HP < 75%)
				if (this.boss.judgmentCooldown <= 0 && (dist <= 10.0 || (hpFrac < 0.75f && dist <= 13.0))) {
					this.boss.judgmentCooldown = 400 + this.boss.getRandom().nextInt(81);
					this.boss.startAction(ACTION_JUDGMENT_DOMAIN);
					return;
				}

				// Skill 3: Thái Dương Quang Trảm (CD 240-300t; range 6.0-20.0b with LOS)
				if (this.boss.solarCastCooldown <= 0 && dist >= 6.0 && dist <= 20.0 && hasLos) {
					this.boss.solarCastCooldown = 240 + this.boss.getRandom().nextInt(61);
					this.boss.startAction(ACTION_SOLAR_CAST);
					return;
				}

				// Skill 2: Lướt Cát Trảm Hồn (CD 180-240t; range 5.5-15.0b with LOS)
				if (this.boss.lungeCooldown <= 0 && dist >= 5.5 && dist <= 15.0 && hasLos) {
					this.boss.lungeCooldown = 180 + this.boss.getRandom().nextInt(61);
					this.boss.startAction(ACTION_LUNGE_CHARGE);
					return;
				}

				// Skill 1: Thẩm Phán Khopesh (melee <= 4.6b alternating cleave & diagonal chop)
				if (this.boss.meleeCooldown <= 0 && dist <= 4.6) {
					boolean chop = (this.boss.meleeComboIndex % 2 == 1);
					this.boss.meleeComboIndex++;
					this.boss.startAction(chop ? ACTION_SLASH_2 : ACTION_SLASH_1);
					return;
				}
			}

			// Agile predatory digitigrade stalking toward target
			if (dist > 3.5) {
				if (--this.repathTicks <= 0) {
					this.repathTicks = 7;
					this.boss.getNavigation().moveTo(target, 1.12);
				}
			} else {
				this.boss.getNavigation().stop();
				this.boss.faceEntitySmooth(target, 16.0f);
			}
		}
	}
}


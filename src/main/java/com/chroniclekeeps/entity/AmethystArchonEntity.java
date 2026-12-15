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
 * Sovereign Boss of {@code chroniclekeeps:amethyst_vault} — <b>Vệ Thần Lăng Kính</b>
 * ({@code chroniclekeeps:amethyst_archon}).
 *
 * <ul>
 *   <li>Single-phase {@code PURPLE} {@link net.minecraft.server.level.ServerBossEvent}, HP {@code 420.0},
 *       Armor {@code 12.0}, Armor Toughness {@code 4.0}, KB Resistance {@code 0.9}, fall-damage immune.</li>
 *   <li>Strict Arena Lock (seals doorway &amp; 6 flanking vault chests, blocks leash-dragging outside chamber,
 *       regenerates HP when arena has no active challengers, unlocks &amp; spawns Sovereign Reward Chest on death).</li>
 *   <li>4 Purely Physical Crystal Skills — ZERO floor magic circles, ZERO rune seals, ZERO terrain destruction:
 *       <ol>
 *         <li><b>Lăng Kính Hoành Trảm</b> (CD 2.5s): 130° Resonance Spear sweep + 3D {@link AmethystVfxEntity} arc + amethyst shatter (`13.0` dmg).</li>
 *         <li><b>Thương Xuyên Cộng Hưởng</b> (CD 6.0s): 8-block rapid spear lunge trailing basalt/amethyst debris (`16.0` dmg + mild armor pierce + light camera shake).</li>
 *         <li><b>Địa Chấn Gai Thạch Anh</b> (CD 9.0s): vertical spear slam + seismic shake -> 0.6s pure stone/crystal floor debris telegraph -> 3 fan lanes × 3 3D {@link AmethystSpikeEntity} (`15.0` dmg + launch).</li>
 *         <li><b>Bão Mảnh Pha Lê</b> (CD 7.0s): ranged > 7b -> 5 spinning 3D {@link AmethystShardProjectileEntity} fan volley (`10.0` dmg each).</li>
 *       </ol>
 *   </li>
 * </ul>
 */
public class AmethystArchonEntity extends BaseDungeonBossEntity implements GeoEntity {
	public static final ResourceKey<LootTable> AMETHYST_VAULT_REWARD_LOOT = ResourceKey.create(
		Registries.LOOT_TABLE,
		ChronicleKeepsMod.id("chests/amethyst_vault_reward")
	);

	private static final EntityDataAccessor<Integer> DATA_ACTION_STATE =
		SynchedEntityData.defineId(AmethystArchonEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_TICK =
		SynchedEntityData.defineId(AmethystArchonEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_NONCE =
		SynchedEntityData.defineId(AmethystArchonEntity.class, EntityDataSerializers.INT);

	public static final int ACTION_NONE            = 0;
	public static final int ACTION_SWEEP           = 1;
	public static final int ACTION_JAVELIN_THROW   = 2;
	public static final int ACTION_STALACTITE_CALL = 3;
	public static final int ACTION_PRISM_BEAM      = 4;

	// Skill animation timings (aligned 1:1 with amethyst_archon.animation.json)
	private static final int SWEEP_HIT_TICK         = 9;  // 0.45s
	private static final int SWEEP_TOTAL_TICKS      = 20; // 1.00s
	private static final int JAVELIN_THROW_TICK     = 8;  // 0.40s wind-up -> throw
	private static final int JAVELIN_TOTAL_TICKS    = 22; // 1.10s
	private static final int STALACTITE_CALL_TICK   = 11; // 0.55s wind-up -> summon 6 overhead stalactites
	private static final int STALACTITE_TOTAL_TICKS = 26; // 1.30s
	private static final int BEAM_CHARGE_TICKS      = 19; // 0.95s charge -> fire 30b tracking prism beam
	private static final int BEAM_FIRE_TICKS        = 44; // 2.20s live angular tracking (0.95s -> 3.15s)
	private static final int BEAM_TOTAL_TICKS       = 72; // 3.60s total incl. cutoff recoil & recovery

	// Skill Cooldowns (exact specification)
	private static final int CD_SWEEP_TICKS      = 50;  // 2.5s
	private static final int CD_JAVELIN_TICKS    = 130; // 6.5s
	private static final int CD_STALACTITE_TICKS = 190; // 9.5s
	private static final int CD_BEAM_TICKS       = 220; // 11.0s

	// Physical Geode Block Debris Particles (ZERO glowing magic floor rings!)
	private static final BlockParticleOption AMETHYST_PARTICLE =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AMETHYST_BLOCK.defaultBlockState());
	private static final BlockParticleOption BASALT_PARTICLE =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BASALT.defaultBlockState());
	private static final BlockParticleOption CALCITE_PARTICLE =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CALCITE.defaultBlockState());

	// GeckoLib 4 Animations (thenPlayAndHold + DATA_ACTION_NONCE forceAnimationReset guarantees 100% reliable replay)
	private static final RawAnimation ANIM_IDLE            = RawAnimation.begin().thenLoop("animation.amethyst_archon.idle");
	private static final RawAnimation ANIM_WALK            = RawAnimation.begin().thenLoop("animation.amethyst_archon.walk");
	private static final RawAnimation ANIM_SWEEP           = RawAnimation.begin().thenPlayAndHold("animation.amethyst_archon.attack_sweep");
	private static final RawAnimation ANIM_JAVELIN_THROW   = RawAnimation.begin().thenPlayAndHold("animation.amethyst_archon.attack_javelin_throw");
	private static final RawAnimation ANIM_STALACTITE_CALL = RawAnimation.begin().thenPlayAndHold("animation.amethyst_archon.attack_stalactite_call");
	private static final RawAnimation ANIM_PRISM_BEAM      = RawAnimation.begin().thenPlayAndHold("animation.amethyst_archon.attack_prism_beam");
	private static final RawAnimation ANIM_DEATH           = RawAnimation.begin().thenPlayAndHold("animation.amethyst_archon.death");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private int clientLastActionNonce = -1;

	// Combat state & cooldowns
	private int actionTimer = 0;
	private int globalSkillLock = 0;
	private int sweepCooldown = 0;
	private int javelinCooldown = 50;
	private int stalactiteCooldown = 100;
	private int beamCooldown = 130;
	private float lockedBeamYaw = 0.0f;
	private float lockedBeamPitch = 8.0f;
	private final Map<Integer, Set<UUID>> spikeWaveHits = new HashMap<>();
	private final Map<UUID, Long> stalactiteLastHitGameTick = new HashMap<>();

	// Amethyst Vault Boss Chamber Arena Lock metadata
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

	public AmethystArchonEntity(EntityType<? extends Monster> entityType, Level level) {
		super(
			entityType,
			level,
			Component.translatable("bossbar.chroniclekeeps.amethyst_archon"),
			BossEvent.BossBarColor.PURPLE,
			BossEvent.BossBarOverlay.NOTCHED_10,
			false
		);
		this.xpReward = 440;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 420.0)
			.add(Attributes.ARMOR, 12.0)
			.add(Attributes.ARMOR_TOUGHNESS, 4.0)
			.add(Attributes.ATTACK_DAMAGE, 13.0)
			.add(Attributes.ATTACK_KNOCKBACK, 1.35)
			.add(Attributes.MOVEMENT_SPEED, 0.31)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.90)
			.add(Attributes.FOLLOW_RANGE, 42.0)
			.add(Attributes.STEP_HEIGHT, 1.5);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ACTION_STATE, ACTION_NONE);
		builder.define(DATA_ACTION_TICK, 0);
		builder.define(DATA_ACTION_NONCE, 0);
	}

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
	public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
		// Floating prism guardian is completely immune to fall damage
		return false;
	}

	@Override
	protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
		// No fall damage tracking needed
	}

	@Override
	public boolean isInvulnerableTo(DamageSource source) {
		// Prevent colossal 2.0x (5-block tall) boss from taking wall-suffocation ticks near dungeon pillars
		if (source.is(DamageTypes.IN_WALL)) {
			return true;
		}
		return super.isInvulnerableTo(source);
	}

	public int getActionState() {
		return this.entityData.get(DATA_ACTION_STATE);
	}

	public int getActionNonce() {
		return this.entityData.get(DATA_ACTION_NONCE);
	}

	public boolean markSpikeWaveHit(int waveId, UUID targetUuid) {
		if (this.spikeWaveHits.size() > 8) {
			this.spikeWaveHits.clear();
		}
		return this.spikeWaveHits.computeIfAbsent(waveId, k -> new HashSet<>()).add(targetUuid);
	}

	/** Anti-one-shot throttle for overlapping stalactites: at most 1 hit per victim within 6 ticks (0.30s). */
	public boolean tryMarkStalactiteHit(UUID targetUuid, long nowGameTick) {
		if (this.stalactiteLastHitGameTick.size() > 32) {
			this.stalactiteLastHitGameTick.clear();
		}
		Long prev = this.stalactiteLastHitGameTick.get(targetUuid);
		if (prev != null && (nowGameTick - prev) < 6L) {
			return false;
		}
		this.stalactiteLastHitGameTick.put(targetUuid, nowGameTick);
		return true;
	}

	/** Live world position of the Archon's extended 2.0x Resonance Lance muzzle for Skill 4 (Prismatic Beam). */
	public Vec3 getPrismBeamMuzzlePos(float yawDeg) {
		Vec3 fwd = Vec3.directionFromRotation(0.0f, yawDeg).normalize();
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
		return this.position()
			.add(0.0, 3.10, 0.0)
			.add(fwd.scale(3.05))
			.add(right.scale(0.90));
	}

	/**
	 * Hard-locks Boss body, root, and head orientation to the live tracking Prismatic Beam every tick
	 * so vanilla {@code LookControl} / {@code BodyRotationControl} can never desync the Archon from the ray.
	 */
	public void forceSyncPrismBeamAim(float yawDeg, float pitchDeg) {
		this.lockedBeamYaw = yawDeg;
		this.lockedBeamPitch = pitchDeg;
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
		if (!this.level().isClientSide && this.isAlive() && this.getActionState() == ACTION_PRISM_BEAM) {
			this.setYRot(this.lockedBeamYaw);
			this.setYBodyRot(this.lockedBeamYaw);
			this.setYHeadRot(this.lockedBeamYaw);
		}
	}

	public void configureAmethystVaultArena(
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
		this.goalSelector.addGoal(1, new ArchonCombatGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0f));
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

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}

		if (this.globalSkillLock > 0) this.globalSkillLock--;
		if (this.sweepCooldown > 0) this.sweepCooldown--;
		if (this.javelinCooldown > 0) this.javelinCooldown--;
		if (this.stalactiteCooldown > 0) this.stalactiteCooldown--;
		if (this.beamCooldown > 0) this.beamCooldown--;

		// Arena Lock, anti-drag tether & out-of-combat regeneration
		if (this.arenaConfigured) {
			tickVaultArena(sl);
		} else if (this.getTarget() == null && this.tickCount % 40 == 0 && this.getHealth() < this.getMaxHealth()) {
			this.heal(2.5f);
		}

		// Subtle ambient crystalline shimmer particles drifting off 2.0x floating shards (ultra-clean, zero clutter)
		if (this.tickCount % 10 == 0 && this.isAlive()) {
			double ox = (this.random.nextDouble() - 0.5) * 2.6;
			double oy = 2.0 + this.random.nextDouble() * 2.6;
			double oz = (this.random.nextDouble() - 0.5) * 2.6;
			sl.sendParticles(AMETHYST_PARTICLE, this.getX() + ox, this.getY() + oy, this.getZ() + oz, 1, 0.08, 0.08, 0.08, 0.02);
		}

		// Tick active skill action state machine
		int act = this.getActionState();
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
			faceEntitySmooth(target, action == ACTION_PRISM_BEAM ? 28.0f : 60.0f);
		}
		this.lockedBeamYaw = this.getYRot();
		if (target != null && target.isAlive()) {
			Vec3 muzzle = getPrismBeamMuzzlePos(this.lockedBeamYaw);
			Vec3 tgtChest = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
			Vec3 d = tgtChest.subtract(muzzle);
			double horiz = Math.max(1.5, Math.hypot(d.x, d.z));
			this.lockedBeamPitch = Mth.clamp((float) (Mth.atan2(-d.y, horiz) * Mth.RAD_TO_DEG), -42.0f, 48.0f);
		} else {
			this.lockedBeamPitch = 6.0f;
		}

		if (this.level() instanceof ServerLevel sl) {
			switch (action) {
				case ACTION_SWEEP ->
					sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.15f, 0.85f);
				case ACTION_JAVELIN_THROW -> {
					sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, this.getSoundSource(), 1.35f, 1.18f);
					sl.playSound(null, this.blockPosition(), SoundEvents.BASALT_BREAK, this.getSoundSource(), 0.90f, 0.78f);
				}
				case ACTION_STALACTITE_CALL ->
					sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, this.getSoundSource(), 1.55f, 0.62f);
				case ACTION_PRISM_BEAM -> {
					sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_ACTIVATE, this.getSoundSource(), 1.65f, 1.35f);
					sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.50f, 0.90f);
					// Spawn immediately so the blazing 1.4b 3D charge orb tracks at 6.0°/t during 0.95s charge,
					// then ignites on exact tick 19 (0.95s) for 44 ticks (2.20s -> 3.15s) of 30b tracking beam!
					AmethystPrismBeamEntity.spawnTracking(
						sl, this, this.lockedBeamYaw, this.lockedBeamPitch,
						BEAM_CHARGE_TICKS - 1, BEAM_FIRE_TICKS
					);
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
			case ACTION_SWEEP -> tickSweep(sl, target, tick);
			case ACTION_JAVELIN_THROW -> tickJavelinThrow(sl, target, tick);
			case ACTION_STALACTITE_CALL -> tickStalactiteCall(sl, target, tick);
			case ACTION_PRISM_BEAM -> tickPrismBeam(sl, target, tick);
			default -> finishAction(6);
		}
	}

	// =========================================================================
	// SKILL 1: LĂNG KÍNH HOÀNH TRẢM (130° SPEAR SWEEP + 3D SLASH ARC + 13.0 DMG)
	// =========================================================================
	private void tickSweep(ServerLevel sl, @Nullable LivingEntity target, int tick) {
		if (tick < SWEEP_HIT_TICK && target != null && target.isAlive()) {
			faceEntitySmooth(target, 22.0f);
		}
		if (tick == SWEEP_HIT_TICK) {
			Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
			// Scaled 1.6x to match colossal 2.0x Resonance Spear reach & chest height
			Vec3 arcOrigin = this.position().add(0.0, 2.55, 0.0).add(fwd.scale(1.10));
			sl.addFreshEntity(AmethystVfxEntity.createSlashArc(
				sl, arcOrigin, this.getYRot(), 0.0f, 12.0f, 7.2f, 9
			));

			sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.50f, 0.82f);
			sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, this.getSoundSource(), 1.30f, 1.05f);
			sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.20f, 1.28f);

			// Physical amethyst shatter shards flying along the colossal 130° horizontal cleave!
			float yawRad = this.getYRot() * Mth.DEG_TO_RAD;
			for (int i = -5; i <= 5; i++) {
				float ang = yawRad + (i * 12.5f) * Mth.DEG_TO_RAD;
				double sx = this.getX() - Math.sin(ang) * 5.8;
				double sz = this.getZ() + Math.cos(ang) * 5.8;
				sl.sendParticles(AMETHYST_PARTICLE, sx, this.getY() + 2.35, sz, 5, 0.32, 0.25, 0.32, 0.18);
				if (i % 2 == 0) {
					sl.sendParticles(ParticleTypes.CRIT, sx, this.getY() + 2.40, sz, 2, 0.22, 0.18, 0.22, 0.20);
				}
			}

			double reach = 7.4;
			double halfArcCos = Math.cos(65.0 * Mth.DEG_TO_RAD); // 130° total sweep arc
			AABB box = this.getBoundingBox().inflate(reach, 2.4, reach);
			List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
				e != this && e.isAlive() && !e.isSpectator() && !(e instanceof AmethystArchonEntity)
			);
			for (LivingEntity victim : victims) {
				Vec3 toV = victim.position().subtract(this.position());
				Vec3 flat = new Vec3(toV.x, 0.0, toV.z);
				double dist = flat.length();
				if (dist > reach + 0.3) {
					continue;
				}
				if (dist > 0.8 && flat.normalize().dot(fwd) < halfArcCos) {
					continue;
				}
				if (victim.hurt(this.damageSources().mobAttack(this), 13.0f)) {
					Vec3 push = dist > 1.0E-4 ? flat.normalize() : fwd;
					victim.setDeltaMovement(victim.getDeltaMovement().add(push.x * 0.78, 0.26, push.z * 0.78));
					victim.hurtMarked = true;
					sl.sendParticles(AMETHYST_PARTICLE, victim.getX(), victim.getY() + 1.0, victim.getZ(), 10, 0.3, 0.35, 0.3, 0.14);
				}
			}
		}
		if (tick >= SWEEP_TOTAL_TICKS) {
			finishAction(6);
		}
	}

	// =========================================================================
	// SKILL 2: PHI THƯƠNG TRẤN NGỤC (RESONANCE_JAVELIN — 14.0 HIT + 1.0s EMBED + 15.0 BLAST!)
	// =========================================================================
	private void tickJavelinThrow(ServerLevel sl, @Nullable LivingEntity target, int tick) {
		if (tick < JAVELIN_THROW_TICK) {
			if (target != null && target.isAlive()) {
				faceEntitySmooth(target, 32.0f);
			}
			if (tick % 2 == 0) {
				Vec3 shoulder = getRightShoulderLaunchPos();
				sl.sendParticles(AMETHYST_PARTICLE, shoulder.x, shoulder.y, shoulder.z, 5, 0.35, 0.35, 0.35, 0.10);
			}
			return;
		}

		if (tick == JAVELIN_THROW_TICK) {
			Vec3 launchPos = getRightShoulderLaunchPos();
			Vec3 dir;
			if (target != null && target.isAlive()) {
				Vec3 tgtPos = target.position().add(0.0, target.getBbHeight() * 0.52, 0.0);
				// Slight upward arc compensation for long-range precision
				double dist = launchPos.distanceTo(tgtPos);
				Vec3 aimed = tgtPos.add(0.0, dist * 0.055, 0.0).subtract(launchPos);
				dir = aimed.lengthSqr() > 1.0E-5 ? aimed.normalize() : Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
			} else {
				dir = Vec3.directionFromRotation(4.0f, this.getYRot()).normalize();
			}

			AmethystJavelinEntity javelin = new AmethystJavelinEntity(sl, this, launchPos, dir);
			sl.addFreshEntity(javelin);

			sl.playSound(null, this.blockPosition(), SoundEvents.TRIDENT_THROW.value(), this.getSoundSource(), 1.55f, 0.88f);
			sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, this.getSoundSource(), 1.35f, 1.15f);
			sl.sendParticles(AMETHYST_PARTICLE, launchPos.x, launchPos.y, launchPos.z, 14, 0.45, 0.45, 0.45, 0.18);
		}

		if (tick >= JAVELIN_TOTAL_TICKS) {
			finishAction(8);
		}
	}

	private Vec3 getRightShoulderLaunchPos() {
		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
		return this.position().add(0.0, 3.20, 0.0).add(fwd.scale(1.10)).add(right.scale(1.15));
	}

	// =========================================================================
	// SKILL 3: THIÊN THẠCH NHŨ PHA LÊ (GEODE_STALACTITE_DROP — 6 CEILING-SAFE METEORITES!)
	// =========================================================================
	private void tickStalactiteCall(ServerLevel sl, @Nullable LivingEntity target, int tick) {
		if (tick < STALACTITE_CALL_TICK) {
			if (target != null && target.isAlive()) {
				faceEntitySmooth(target, 22.0f);
			}
			if (tick % 3 == 0) {
				sl.sendParticles(CALCITE_PARTICLE, this.getX(), this.getY() + 4.4, this.getZ(), 6, 1.10, 0.45, 1.10, 0.08);
				sl.sendParticles(AMETHYST_PARTICLE, this.getX(), this.getY() + 4.1, this.getZ(), 5, 0.90, 0.45, 0.90, 0.10);
			}
			return;
		}

		if (tick == STALACTITE_CALL_TICK) {
			// Cavernous butt-slam echo + summon 6 ceiling-safe stalactites (ZERO floor magic circles!)
			sl.playSound(null, this.blockPosition(), SoundEvents.BASALT_BREAK, this.getSoundSource(), 1.75f, 0.52f);
			sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, this.getSoundSource(), 1.65f, 0.65f);
			sl.playSound(null, this.blockPosition(), SoundEvents.CALCITE_BREAK, this.getSoundSource(), 1.40f, 0.72f);

			GauntletEffectsS2CPacket.sendToNearby(
				sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
				this.position(), 0.55f, 10, 28.0f
			);

			Vec3 center = (target != null && target.isAlive())
				? target.position()
				: this.position().add(Vec3.directionFromRotation(0.0f, this.getYRot()).scale(6.0));
			double refY = center.y;

			// 1st stalactite directly over target (17t = 0.85s hover), then 5 staggered around radius 2.5 - 6.5b!
			int[] staggerHover = {17, 19, 22, 24, 27, 29};
			if (!this.arenaConfigured || isInsideArenaXZ(center.x, center.z, 1.2)) {
				AmethystStalactiteEntity.spawnCeilingSafe(sl, this, center.x, refY, center.z, staggerHover[0]);
			}

			double baseAngle = sl.random.nextDouble() * Math.PI * 2.0;
			for (int i = 0; i < 5; i++) {
				double ang = baseAngle + (i * (Math.PI * 2.0 / 5.0)) + (sl.random.nextDouble() - 0.5) * 0.42;
				double r = 2.6 + sl.random.nextDouble() * 3.8; // 2.6 .. 6.4 blocks
				double sx = center.x + Math.cos(ang) * r;
				double sz = center.z + Math.sin(ang) * r;
				if (this.arenaConfigured && !isInsideArenaXZ(sx, sz, 1.2)) {
					// Pull cleanly inside arena margin if near vault wall
					sx = Mth.clamp(sx, this.arenaMin.getX() + 1.5, this.arenaMax.getX() - 0.5);
					sz = Mth.clamp(sz, this.arenaMin.getZ() + 1.5, this.arenaMax.getZ() - 0.5);
				}
				AmethystStalactiteEntity.spawnCeilingSafe(sl, this, sx, refY, sz, staggerHover[i + 1]);
			}
		}

		if (tick >= STALACTITE_TOTAL_TICKS) {
			finishAction(10);
		}
	}

	// =========================================================================
	// SKILL 4: TIA LĂNG KÍNH KHÚC XẠ (PRISMATIC_BEAM — 0.95s CHARGE + 2.20s 30b TRACKING BEAM + 0.45s RECOVERY!)
	// =========================================================================
	private void tickPrismBeam(ServerLevel sl, @Nullable LivingEntity target, int tick) {
		// Hold hover position rock-steady while AmethystPrismBeamEntity drives 1:1 yaw/pitch lockstep!
		this.setDeltaMovement(0.0, this.getDeltaMovement().y * 0.2, 0.0);
		this.setYRot(this.lockedBeamYaw);
		this.setYBodyRot(this.lockedBeamYaw);
		this.setYHeadRot(this.lockedBeamYaw);

		if (tick >= BEAM_TOTAL_TICKS) {
			finishAction(12);
		}
	}

	// =========================================================================
	// ARENA LOCK, ANTI-LEASH DRAG, OUT-OF-COMBAT REGEN & SOVEREIGN REWARD CHEST
	// =========================================================================
	private boolean isInsideArenaXZ(double x, double z, double margin) {
		if (this.arenaMin == null || this.arenaMax == null) {
			return true;
		}
		return x >= this.arenaMin.getX() + margin
			&& x <= this.arenaMax.getX() + 1.0 - margin
			&& z >= this.arenaMin.getZ() + margin
			&& z <= this.arenaMax.getZ() + 1.0 - margin;
	}

	private void tickVaultArena(ServerLevel sl) {
		AABB arenaBox = getBossBarArenaBox();
		if (arenaBox == null) {
			return;
		}

		// Prevent dragging boss outside its Amethyst Vault sanctum
		if (this.homePos != null && !arenaBox.deflate(0.8, 0.0, 0.8).contains(this.position())) {
			this.teleportTo(this.homePos.getX() + 0.5, this.homePos.getY() + 0.1, this.homePos.getZ() + 0.5);
			this.setDeltaMovement(Vec3.ZERO);
			this.getNavigation().stop();
		}

		// Prune any combat target who somehow left the sanctum
		LivingEntity curTarget = this.getTarget();
		if (curTarget != null && (!curTarget.isAlive() || !arenaBox.inflate(1.5).contains(curTarget.position()))) {
			this.setTarget(null);
		}

		if (this.tickCount % 10 != 0) {
			return;
		}

		List<ServerPlayer> challengers = sl.getEntitiesOfClass(
			ServerPlayer.class, arenaBox, sp -> isValidCombatPlayer(sp)
		);

		if (!challengers.isEmpty()) {
			if (!this.arenaLocked) {
				lockVaultArena(sl, challengers);
			}
		} else {
			if (this.arenaLocked) {
				unlockVaultArena(sl, false);
			}
			// Out-of-combat regeneration + return smoothly to chamber center
			if (this.getHealth() < this.getMaxHealth()) {
				this.heal(4.0f);
			}
			if (this.homePos != null && this.distanceToSqr(this.homePos.getX() + 0.5, this.homePos.getY(), this.homePos.getZ() + 0.5) > 9.0) {
				this.getNavigation().moveTo(this.homePos.getX() + 0.5, this.homePos.getY(), this.homePos.getZ() + 0.5, 0.95);
			}
		}
	}

	private void lockVaultArena(ServerLevel sl, List<ServerPlayer> challengers) {
		this.arenaLocked = true;
		for (int i = 0; i < this.gateInnerBlocks.size(); i++) {
			BlockPos p = this.gateInnerBlocks.get(i);
			if (sl.getBlockState(p).isAir()) {
				BlockState glass = (i % 2 == 0)
					? Blocks.PURPLE_STAINED_GLASS.defaultBlockState()
					: Blocks.MAGENTA_STAINED_GLASS.defaultBlockState();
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
				sl.setBlock(p, Blocks.PURPLE_STAINED_GLASS.defaultBlockState(), 3);
			}
		}
		sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, this.getSoundSource(), 1.5f, 0.65f);
		Component msg = Component.translatable("message.chroniclekeeps.amethyst_vault.arena_locked");
		for (ServerPlayer sp : challengers) {
			sp.sendSystemMessage(msg);
		}
	}

	private void unlockVaultArena(ServerLevel sl, boolean spawnReward) {
		this.arenaLocked = false;
		for (BlockPos p : this.gateInnerBlocks) {
			BlockState st = sl.getBlockState(p);
			if (st.is(Blocks.PURPLE_STAINED_GLASS) || st.is(Blocks.MAGENTA_STAINED_GLASS)) {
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
			if (st.is(Blocks.PURPLE_STAINED_GLASS) || st.is(Blocks.MAGENTA_STAINED_GLASS)) {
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
				chest.setLootTable(AMETHYST_VAULT_REWARD_LOOT, sl.getRandom().nextLong());
				chest.setChanged();
			}
			sl.sendParticles(
				AMETHYST_PARTICLE,
				this.rewardChestPos.getX() + 0.5, this.rewardChestPos.getY() + 1.0, this.rewardChestPos.getZ() + 0.5,
				26, 0.75, 0.65, 0.75, 0.14
			);
			sl.playSound(
				null,
				this.rewardChestPos.getX() + 0.5, this.rewardChestPos.getY() + 0.5, this.rewardChestPos.getZ() + 0.5,
				SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, this.getSoundSource(), 1.15f, 1.05f
			);
			AABB box = getBossBarArenaBox();
			if (box != null) {
				Component msg = Component.translatable("message.chroniclekeeps.amethyst_vault.arena_unlocked");
				for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, box.inflate(8.0))) {
					sp.sendSystemMessage(msg);
				}
			}
		}
	}

	@Override
	public void die(DamageSource source) {
		this.spikeWaveHits.clear();
		this.stalactiteLastHitGameTick.clear();
		this.entityData.set(DATA_ACTION_STATE, ACTION_NONE);
		if (this.level() instanceof ServerLevel sl) {
			sl.sendParticles(AMETHYST_PARTICLE, this.getX(), this.getY() + 1.6, this.getZ(), 36, 0.9, 1.0, 0.9, 0.22);
			sl.sendParticles(BASALT_PARTICLE, this.getX(), this.getY() + 1.2, this.getZ(), 24, 0.8, 0.9, 0.8, 0.16);
			if (this.arenaConfigured) {
				unlockVaultArena(sl, true);
			}
		}
		super.die(source);
	}

	private void faceEntitySmooth(LivingEntity target, float maxTurnDeg) {
		double dx = target.getX() - this.getX();
		double dz = target.getZ() - this.getZ();
		if (dx * dx + dz * dz < 1.0E-5) {
			return;
		}
		float desired = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
		float newYaw = Mth.approachDegrees(this.getYRot(), desired, maxTurnDeg);
		this.setYRot(newYaw);
		this.setYBodyRot(newYaw);
		this.setYHeadRot(newYaw);
	}

	// =========================================================================
	// SOUNDS (AMETHYST RESONANCE + CRACKING BASALT)
	// =========================================================================
	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.AMETHYST_BLOCK_CHIME;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.AMETHYST_BLOCK_HIT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.AMETHYST_CLUSTER_BREAK;
	}

	@Override
	public float getVoicePitch() {
		return 0.72f;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		// Floating prism guardian glides silently with a soft crystalline hum
		if (this.tickCount % 16 == 0) {
			this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.28f, 0.85f);
		}
	}

	// =========================================================================
	// GECKOLIB 4 ANIMATION CONTROLLERS (SINGLE AUTHORITATIVE CONTROLLER + NONCE RESET)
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
					case ACTION_SWEEP -> state.setAndContinue(ANIM_SWEEP);
					case ACTION_JAVELIN_THROW -> state.setAndContinue(ANIM_JAVELIN_THROW);
					case ACTION_STALACTITE_CALL -> state.setAndContinue(ANIM_STALACTITE_CALL);
					case ACTION_PRISM_BEAM -> state.setAndContinue(ANIM_PRISM_BEAM);
					default -> state.setAndContinue(ANIM_IDLE);
				};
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
	// COMBAT AI GOAL (GLOBAL SKILL LOCK + 4-SKILL RANGE PRIORITY)
	// =========================================================================
	private static final class ArchonCombatGoal extends Goal {
		private final AmethystArchonEntity boss;
		private int repathTicks = 0;

		ArchonCombatGoal(AmethystArchonEntity boss) {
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
			if (this.boss.getActionState() != ACTION_NONE) {
				this.boss.getNavigation().stop();
				if (this.boss.getActionState() != ACTION_PRISM_BEAM) {
					this.boss.getLookControl().setLookAt(target, 32.0f, 20.0f);
				}
				return;
			}
			this.boss.getLookControl().setLookAt(target, 32.0f, 20.0f);

			double dist = this.boss.distanceTo(target);
			boolean hasLos = this.boss.hasLineOfSight(target);

			if (this.boss.globalSkillLock <= 0) {
				// Skill 4: Tia Lăng Kính Khúc Xạ (PRISMATIC_BEAM, CD 11.0s, range 4 - 26b -> 30b beam!)
				if (this.boss.beamCooldown <= 0 && dist >= 4.0 && dist <= 26.0 && hasLos) {
					this.boss.beamCooldown = CD_BEAM_TICKS;
					this.boss.startAction(ACTION_PRISM_BEAM);
					return;
				}

				// Skill 3: Thiên Thạch Nhũ Pha Lê (GEODE_STALACTITE_DROP, CD 9.5s, AoE 0 - 14b)
				if (this.boss.stalactiteCooldown <= 0 && dist <= 14.0 && hasLos) {
					this.boss.stalactiteCooldown = CD_STALACTITE_TICKS;
					this.boss.startAction(ACTION_STALACTITE_CALL);
					return;
				}

				// Skill 2: Phi Thương Trấn Ngục (RESONANCE_JAVELIN, CD 6.5s, range 5 - 16b)
				if (this.boss.javelinCooldown <= 0 && dist >= 5.0 && dist <= 16.0 && hasLos) {
					this.boss.javelinCooldown = CD_JAVELIN_TICKS;
					this.boss.startAction(ACTION_JAVELIN_THROW);
					return;
				}

				// Skill 1: Lăng Kính Hoành Trảm (Melee <= 6.8b @ 2.0x spear scale, CD 2.5s)
				if (this.boss.sweepCooldown <= 0 && dist <= 6.8) {
					this.boss.sweepCooldown = CD_SWEEP_TICKS;
					this.boss.startAction(ACTION_SWEEP);
					return;
				}
			}

			// Regal gliding pursuit (stops cleanly at 5.2b so 2.0x Colossus doesn't crowd target)
			if (dist > 5.2) {
				if (--this.repathTicks <= 0) {
					this.repathTicks = 7;
					this.boss.getNavigation().moveTo(target, 1.10);
				}
			} else {
				this.boss.getNavigation().stop();
				this.boss.faceEntitySmooth(target, 16.0f);
			}
		}
	}
}


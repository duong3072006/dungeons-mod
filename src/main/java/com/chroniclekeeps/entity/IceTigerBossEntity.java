package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import com.chroniclekeeps.registry.ModLootTables;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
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
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Bạch Hổ Băng Giá ({@code chroniclekeeps:ice_tiger_boss}) — Single-Phase Sovereign Boss of Frozen Keep.
 *
 * <ul>
 *   <li>Attributes: 350 HP (175 hearts), 14 ATK, 0.32 Move Speed, 12 Armor, 6 Toughness, 0.85 KB Res, 48 Follow Range, 100 XP.</li>
 *   <li>Single-Phase Fixed BLUE NOTCHED_10 BossBar ({@code §b§lBạch Hổ Băng Giá - Chúa Tể Frozen Keep}) synced in a 32-block radius.</li>
 *   <li>Single-Phase Combat Loop:
 *       <ul>
 *         <li>Frost Claw (Basic): 14 physical damage + Slowness II (4s) + 120 frozen ticks.</li>
 *         <li>Pounce Leap (CD 8s, 6–16b range): ballistic leap + 3b AoE ice shockwave + knockup + Slowness III (2s).</li>
 *         <li>Glacial Spikes ({@link IceTigerFrostSpikesGoal}, CD 12s): 23-tick giant 12.5-block circular ground
 *             telegraph followed by simultaneous eruption of ~46 floor-anchored ice pillars dealing 12.0 armor-piercing
 *             frost damage, Slowness III (3.5s), and light knockup.</li>
 *       </ul>
 *   </li>
 *   <li>Biological Immunities: 100% immune to Freeze damage, Slowness, Powder Snow sinking/suffocation, Fall damage, and Ice slipping.</li>
 *   <li>Frozen Keep Arena Lock: seals the boss room entrance with {@code packed_ice} + {@code barrier} on entry and unlocks
 *       the exclusive {@code chroniclekeeps:chests/frozen_keep_reward} vault chest upon defeat.</li>
 * </ul>
 */
public class IceTigerBossEntity extends BaseDungeonBossEntity implements GeoEntity {
	// GeckoLib 4 RawAnimations (assets/chroniclekeeps/animations/entity/ice_tiger.animation.json)
	private static final RawAnimation GEO_IDLE         = RawAnimation.begin().thenLoop("animation.ice_tiger.idle");
	private static final RawAnimation GEO_WALK         = RawAnimation.begin().thenLoop("animation.ice_tiger.walk");
	private static final RawAnimation GEO_RUN          = RawAnimation.begin().thenLoop("animation.ice_tiger.run");
	private static final RawAnimation GEO_LEAP         = RawAnimation.begin().thenPlay("animation.ice_tiger.leap");
	private static final RawAnimation GEO_ATTACK_SLASH = RawAnimation.begin().thenPlay("animation.ice_tiger.attack_slash");
	private static final RawAnimation GEO_BITE         = RawAnimation.begin().thenPlay("animation.ice_tiger.bite");
	private static final RawAnimation GEO_STOMP        = RawAnimation.begin().thenPlay("animation.ice_tiger.stomp");
	private static final RawAnimation GEO_DEATH        = RawAnimation.begin().thenPlayAndHold("animation.ice_tiger.death");

	// Synced Animation / Skill States
	public static final int ANIM_IDLE           = 0;
	public static final int ANIM_BITE_SLASH     = 1;
	public static final int ANIM_POUNCE_LEAP    = 2;
	public static final int ANIM_GLACIAL_SPIKES = 3;

	public static final int DUR_BITE_SLASH      = 22;
	public static final int DUR_POUNCE_LEAP     = 44;
	public static final int DUR_GLACIAL_SPIKES  = 36; // 1.8s (23t telegraph stomp + recovery)

	static final DustParticleOptions CYAN_FROST_DUST =
		new DustParticleOptions(new Vector3f(0.0f, 1.0f, 1.0f), 1.45f);
	private static final DustParticleOptions WHITE_MIST_DUST =
		new DustParticleOptions(new Vector3f(0.92f, 0.97f, 1.0f), 1.15f);

	private static final EntityDataAccessor<Integer> DATA_ANIM_STATE =
		SynchedEntityData.defineId(IceTigerBossEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ANIM_START =
		SynchedEntityData.defineId(IceTigerBossEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_LEAP_LANDED =
		SynchedEntityData.defineId(IceTigerBossEntity.class, EntityDataSerializers.BOOLEAN);

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private int lastGeoActionStart = -1;
	private int lastGeoActionState = ANIM_IDLE;

	// Single-phase combat skill cooldowns (server-side)
	private int globalCooldown = 16;
	private int meleeCooldown = 0;
	private int pounceCooldown = 60;
	private int spikeCooldown = 100;

	// Deduplicates per-wave Glacial Spike hits cleanly
	private int spikeWaveCounter = 0;
	private final Map<Integer, Set<UUID>> waveHits = new HashMap<>();

	// Frozen Keep Arena Encounter Lock data (persisted across server restarts!)
	private boolean hasArena = false;
	private BlockPos arenaCenter = BlockPos.ZERO;
	private BlockPos arenaMin = BlockPos.ZERO;
	private BlockPos arenaMax = BlockPos.ZERO;
	private boolean arenaLocked = false;
	private int emptyArenaTicks = 0;
	private final List<BlockPos> gateInnerBlocks = new ArrayList<>();
	private final List<BlockPos> gateOuterBlocks = new ArrayList<>();
	@Nullable
	private BlockPos rewardChestPos = null;
	private Direction rewardChestFacing = Direction.NORTH;

	public IceTigerBossEntity(EntityType<? extends Monster> type, Level level) {
		super(
			type,
			level,
			Component.translatable("bossbar.chroniclekeeps.ice_tiger"),
			BossEvent.BossBarColor.BLUE,
			BossEvent.BossBarOverlay.NOTCHED_10,
			false
		);
		this.xpReward = 100; // 100% drops 100 XP orbs
	}

	@Override
	@Nullable
	protected AABB getBossBarArenaBox() {
		if (!this.hasArena) {
			return null;
		}
		return new AABB(
			this.arenaMin.getX(), this.arenaMin.getY(), this.arenaMin.getZ(),
			this.arenaMax.getX() + 1.0, this.arenaMax.getY() + 1.0, this.arenaMax.getZ() + 1.0
		);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "movement", 5, state -> {
			if (this.isDeadOrDying()) {
				return state.setAndContinue(GEO_DEATH);
			}
			int activeAction = this.getAnimState();
			if (activeAction == ANIM_POUNCE_LEAP || activeAction == ANIM_GLACIAL_SPIKES) {
				return PlayState.STOP;
			}
			if (state.isMoving()) {
				boolean sprinting = this.getTarget() != null
					|| this.getDeltaMovement().horizontalDistanceSqr() > 0.022;
				return state.setAndContinue(sprinting ? GEO_RUN : GEO_WALK);
			}
			return state.setAndContinue(GEO_IDLE);
		}));

		controllers.add(new AnimationController<>(this, "action", 2, state -> {
			if (this.isDeadOrDying()) {
				return PlayState.STOP;
			}
			int animState = this.getAnimState();
			int animStart = this.entityData.get(DATA_ANIM_START);
			if (animState == ANIM_IDLE) {
				this.lastGeoActionState = ANIM_IDLE;
				return PlayState.STOP;
			}
			if (animState != this.lastGeoActionState || animStart != this.lastGeoActionStart) {
				state.resetCurrentAnimation();
				this.lastGeoActionState = animState;
				this.lastGeoActionStart = animStart;
			}
			return switch (animState) {
				case ANIM_BITE_SLASH -> state.setAndContinue((animStart & 1) == 0 ? GEO_ATTACK_SLASH : GEO_BITE);
				case ANIM_POUNCE_LEAP -> state.setAndContinue(GEO_LEAP);
				case ANIM_GLACIAL_SPIKES -> state.setAndContinue(GEO_STOMP);
				default -> PlayState.STOP;
			};
		}));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 350.0)
			.add(Attributes.ATTACK_DAMAGE, 14.0)
			.add(Attributes.MOVEMENT_SPEED, 0.32)
			.add(Attributes.ARMOR, 12.0)
			.add(Attributes.ARMOR_TOUGHNESS, 6.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.85)
			.add(Attributes.FOLLOW_RANGE, 48.0)
			.add(Attributes.STEP_HEIGHT, 1.2);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ANIM_STATE, ANIM_IDLE);
		builder.define(DATA_ANIM_START, 0);
		builder.define(DATA_LEAP_LANDED, false);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new IceTigerFrostSpikesGoal(this));
		this.goalSelector.addGoal(2, new IceTigerCombatGoal(this));
		this.goalSelector.addGoal(5, new ArenaPatrolGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 24.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				LivingEntity attacker = IceTigerBossEntity.this.getLastHurtByMob();
				if (attacker instanceof IceTigerBossEntity) {
					return false;
				}
				return super.canUse();
			}
		});
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	// =========================================================================
	// ARENA CONFIGURATION (CALLED BY FrozenKeepBossProcessor)
	// =========================================================================
	public void configureFrozenKeepArena(
		BlockPos center,
		BlockPos minBound,
		BlockPos maxBound,
		List<BlockPos> innerGate,
		List<BlockPos> outerGate,
		BlockPos rewardPos,
		Direction rewardFacing
	) {
		this.hasArena = true;
		this.arenaCenter = center.immutable();
		this.arenaMin = minBound.immutable();
		this.arenaMax = maxBound.immutable();
		this.gateInnerBlocks.clear();
		for (BlockPos bp : innerGate) this.gateInnerBlocks.add(bp.immutable());
		this.gateOuterBlocks.clear();
		for (BlockPos bp : outerGate) this.gateOuterBlocks.add(bp.immutable());
		this.rewardChestPos = rewardPos.immutable();
		this.rewardChestFacing = rewardFacing;
	}

	// =========================================================================
	// ANIMATION STATE HELPERS
	// =========================================================================
	public int getAnimState() {
		return this.entityData.get(DATA_ANIM_STATE);
	}

	public boolean isLeapLanded() {
		return this.entityData.get(DATA_LEAP_LANDED);
	}

	public void beginAnimState(int state) {
		this.entityData.set(DATA_LEAP_LANDED, false);
		this.entityData.set(DATA_ANIM_START, this.tickCount);
		this.entityData.set(DATA_ANIM_STATE, state);
	}

	public void markLeapLanded() {
		this.entityData.set(DATA_LEAP_LANDED, true);
	}

	public void endAnimState() {
		this.entityData.set(DATA_LEAP_LANDED, false);
		this.entityData.set(DATA_ANIM_STATE, ANIM_IDLE);
	}

	public boolean markWaveHit(int waveId, UUID victimId) {
		Set<UUID> hits = this.waveHits.computeIfAbsent(waveId, k -> new HashSet<>());
		return hits.add(victimId);
	}

	public int nextSpikeWaveId() {
		return ++this.spikeWaveCounter;
	}

	public int getGlobalCooldown() {
		return this.globalCooldown;
	}

	public void setGlobalCooldown(int cooldown) {
		this.globalCooldown = cooldown;
	}

	public int getSpikeCooldown() {
		return this.spikeCooldown;
	}

	public void setSpikeCooldown(int cooldown) {
		this.spikeCooldown = cooldown;
	}

	// =========================================================================
	// BIOLOGICAL IMMUNITIES & ICE TRACTION
	// =========================================================================
	@Override
	public boolean canFreeze() {
		return false;
	}

	@Override
	public boolean canBeAffected(MobEffectInstance effect) {
		if (effect.getEffect() == MobEffects.MOVEMENT_SLOWDOWN) {
			return false;
		}
		return super.canBeAffected(effect);
	}

	@Override
	public void makeStuckInBlock(BlockState state, Vec3 motionMultiplier) {
		if (state.is(Blocks.POWDER_SNOW)) {
			return;
		}
		super.makeStuckInBlock(state, motionMultiplier);
	}

	@Override
	public boolean isInvulnerableTo(DamageSource source) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		if (source.is(DamageTypeTags.IS_FREEZING) || source.is(DamageTypes.FREEZE)) {
			return true;
		}
		if (source.is(DamageTypeTags.IS_FALL)) {
			return true;
		}
		if (source.is(DamageTypes.IN_WALL) && this.level().getBlockState(this.blockPosition()).is(Blocks.POWDER_SNOW)) {
			return true;
		}
		return super.isInvulnerableTo(source);
	}

	// =========================================================================
	// TICK LIFECYCLE, SINGLE-PHASE BOSSBAR (32B RADIUS) & ARENA LOCK
	// =========================================================================
	@Override
	public void aiStep() {
		super.aiStep();

		// Zero slipping on blue_ice / packed_ice / ice
		if (this.onGround()) {
			BlockState below = this.level().getBlockState(this.getBlockPosBelowThatAffectsMyMovement());
			if (below.is(BlockTags.ICE)) {
				Vec3 vel = this.getDeltaMovement();
				this.setDeltaMovement(vel.x * 0.72, vel.y, vel.z * 0.72);
			}
		}

		if (this.level().isClientSide) {
			spawnClientAmbientParticles();
		}
	}

	private void spawnClientAmbientParticles() {
		// Frost breath mist exhaled in front of muzzle during idle/stalking
		if (this.isAlive() && this.tickCount % 5 == 0) {
			float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
			double mx = this.getX() - Math.sin(yawRad) * 2.05;
			double mz = this.getZ() + Math.cos(yawRad) * 2.05;
			double my = this.getY() + 1.82;
			this.level().addParticle(WHITE_MIST_DUST, mx, my, mz, -Math.sin(yawRad) * 0.04, -0.01, Math.cos(yawRad) * 0.04);
		}

		// Death crystal shatter & snow dissolution burst
		if (this.deathTime > 0 && this.deathTime <= 18) {
			for (int i = 0; i < 4; i++) {
				this.level().addParticle(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
					this.getRandomX(1.1), this.getY() + 1.0 + this.random.nextDouble() * 0.9, this.getRandomZ(1.1),
					(this.random.nextDouble() - 0.5) * 0.25, 0.18, (this.random.nextDouble() - 0.5) * 0.25
				);
				this.level().addParticle(
					ParticleTypes.SNOWFLAKE,
					this.getRandomX(1.2), this.getY() + 1.1 + this.random.nextDouble() * 0.8, this.getRandomZ(1.2),
					(this.random.nextDouble() - 0.5) * 0.15, 0.10, (this.random.nextDouble() - 0.5) * 0.15
				);
			}
		}
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();

		if (this.globalCooldown > 0) this.globalCooldown--;
		if (this.meleeCooldown > 0) this.meleeCooldown--;
		if (this.pounceCooldown > 0) this.pounceCooldown--;
		if (this.spikeCooldown > 0) this.spikeCooldown--;

		if (this.tickCount % 5 == 0) {
			if (this.hasArena && this.tickCount % 20 == 0 && pruneDuplicateArenaBoss()) {
				return;
			}
			if (this.hasArena) {
				tickFrozenKeepArenaLock();
			}
		}

		if (this.tickCount % 100 == 0 && this.waveHits.size() > 6) {
			this.waveHits.clear();
		}
	}

	/**
	 * Self-healing guard for pre-existing worlds where multi-chunk generation previously spawned duplicate
	 * Ice Tiger Bosses in the same Frozen Keep boss room: deterministically keeps strictly 1 boss (lowest UUID).
	 */
	private boolean pruneDuplicateArenaBoss() {
		if (!(this.level() instanceof ServerLevel sl)) return false;
		AABB arenaBox = new AABB(
			this.arenaMin.getX() - 4.0, this.arenaMin.getY() - 4.0, this.arenaMin.getZ() - 4.0,
			this.arenaMax.getX() + 5.0, this.arenaMax.getY() + 5.0, this.arenaMax.getZ() + 5.0
		);
		List<IceTigerBossEntity> peers = sl.getEntitiesOfClass(IceTigerBossEntity.class, arenaBox, IceTigerBossEntity::isAlive);
		if (peers.size() <= 1) {
			return false;
		}
		for (IceTigerBossEntity other : peers) {
			if (other != this && other.hasArena && other.arenaCenter.equals(this.arenaCenter)) {
				if (this.getUUID().compareTo(other.getUUID()) > 0) {
					this.bossBar.removeAllPlayers();
					this.discard();
					return true;
				}
			}
		}
		return false;
	}

	// =========================================================================
	// FROZEN KEEP ARENA ENCOUNTER LOCK (packed_ice + barrier) & REWARD CHEST
	// =========================================================================
	private void tickFrozenKeepArenaLock() {
		if (!(this.level() instanceof ServerLevel sl)) return;
		AABB arenaBox = new AABB(
			this.arenaMin.getX(), this.arenaMin.getY(), this.arenaMin.getZ(),
			this.arenaMax.getX() + 1.0, this.arenaMax.getY() + 1.0, this.arenaMax.getZ() + 1.0
		);
		List<ServerPlayer> challengers = sl.getEntitiesOfClass(
			ServerPlayer.class,
			arenaBox,
			p -> p.isAlive() && !p.isSpectator() && !p.isCreative()
		);

		if (!this.arenaLocked) {
			boolean trigger = false;
			for (ServerPlayer p : challengers) {
				if (!isNearGate(p.blockPosition())) {
					trigger = true;
					break;
				}
			}
			if (trigger) {
				engageArenaLock(sl, challengers);
			}
		} else {
			if (this.tickCount % 15 == 0 && !this.gateInnerBlocks.isEmpty()) {
				BlockPos sample = this.gateInnerBlocks.get(this.random.nextInt(this.gateInnerBlocks.size()));
				sl.sendParticles(CYAN_FROST_DUST, sample.getX() + 0.5, sample.getY() + 0.5, sample.getZ() + 0.5, 3, 0.3, 0.3, 0.3, 0.01);
			}

			if (challengers.isEmpty()) {
				this.emptyArenaTicks += 5;
				if (this.emptyArenaTicks >= 100) {
					releaseArenaLock(sl, false);
					this.setHealth(this.getMaxHealth());
					this.emptyArenaTicks = 0;
				}
			} else {
				this.emptyArenaTicks = 0;
			}
		}
	}

	private boolean isNearGate(BlockPos pos) {
		for (BlockPos g : this.gateInnerBlocks) {
			if (g.distSqr(pos) <= 4.0) return true;
		}
		for (BlockPos g : this.gateOuterBlocks) {
			if (g.distSqr(pos) <= 4.0) return true;
		}
		return false;
	}

	private void engageArenaLock(ServerLevel sl, List<ServerPlayer> challengers) {
		this.arenaLocked = true;
		this.emptyArenaTicks = 0;

		for (BlockPos bp : this.gateOuterBlocks) {
			if (sl.getBlockState(bp).isAir() || sl.getBlockState(bp).is(Blocks.PACKED_ICE) || sl.getBlockState(bp).is(Blocks.IRON_BARS)) {
				sl.setBlock(bp, Blocks.BARRIER.defaultBlockState(), 3);
			}
		}
		for (BlockPos bp : this.gateInnerBlocks) {
			if (sl.getBlockState(bp).isAir()) {
				sl.setBlock(bp, Blocks.PACKED_ICE.defaultBlockState(), 3);
				sl.sendParticles(ParticleTypes.SNOWFLAKE, bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, 3, 0.25, 0.25, 0.25, 0.03);
			}
		}
		if (this.rewardChestPos != null && sl.getBlockState(this.rewardChestPos).isAir()) {
			sl.setBlock(this.rewardChestPos, Blocks.BLUE_ICE.defaultBlockState(), 3);
		}

		sl.playSound(null, this.arenaCenter, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.35f, 0.72f);
		sl.playSound(null, this.arenaCenter, SoundEvents.GLASS_PLACE, SoundSource.HOSTILE, 1.4f, 0.65f);
		for (ServerPlayer p : challengers) {
			p.displayClientMessage(
				Component.translatable("message.chroniclekeeps.frozen_keep.arena_locked").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
				true
			);
		}
	}

	private void releaseArenaLock(ServerLevel sl, boolean unlockVictoryChest) {
		this.arenaLocked = false;
		for (BlockPos bp : this.gateInnerBlocks) {
			BlockState cur = sl.getBlockState(bp);
			if (cur.is(Blocks.PACKED_ICE) || cur.is(Blocks.BLUE_ICE) || cur.is(Blocks.IRON_BARS) || cur.is(Blocks.BARRIER)) {
				sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
				sl.sendParticles(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
					bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5,
					6, 0.28, 0.28, 0.28, 0.09
				);
			}
		}
		for (BlockPos bp : this.gateOuterBlocks) {
			BlockState cur = sl.getBlockState(bp);
			if (cur.is(Blocks.BARRIER) || cur.is(Blocks.PACKED_ICE) || cur.is(Blocks.IRON_BARS)) {
				sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
			}
		}

		if (unlockVictoryChest && this.rewardChestPos != null) {
			BlockState chestState = Blocks.CHEST.defaultBlockState()
				.setValue(ChestBlock.FACING, this.rewardChestFacing);
			sl.setBlock(this.rewardChestPos, chestState, 3);
			if (sl.getBlockEntity(this.rewardChestPos) instanceof ChestBlockEntity chestBe) {
				chestBe.setLootTable(ModLootTables.FROZEN_KEEP_REWARD, sl.random.nextLong());
				chestBe.setChanged();
			}
			sl.sendParticles(ParticleTypes.END_ROD, this.rewardChestPos.getX() + 0.5, this.rewardChestPos.getY() + 0.8, this.rewardChestPos.getZ() + 0.5, 28, 0.5, 0.8, 0.5, 0.06);
			sl.sendParticles(CYAN_FROST_DUST, this.rewardChestPos.getX() + 0.5, this.rewardChestPos.getY() + 0.6, this.rewardChestPos.getZ() + 0.5, 22, 0.6, 0.6, 0.6, 0.04);
			sl.playSound(null, this.rewardChestPos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.05f);
			sl.playSound(null, this.arenaCenter, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.35f, 0.85f);

			AABB announceBox = new AABB(this.arenaCenter).inflate(40.0);
			for (ServerPlayer p : sl.getEntitiesOfClass(ServerPlayer.class, announceBox)) {
				p.displayClientMessage(
					Component.translatable("message.chroniclekeeps.frozen_keep.arena_unlocked").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
					false
				);
			}
		}
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel sl) {
			despawnOwnedSpikes(sl);
			if (this.hasArena) {
				releaseArenaLock(sl, true);
			}
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
				this.getX(), this.getY() + 1.2, this.getZ(),
				65, 1.2, 0.9, 1.2, 0.16
			);
			sl.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 1.2, this.getZ(), 55, 1.4, 1.0, 1.4, 0.12);
			this.playSound(SoundEvents.GLASS_BREAK, 1.4f, 0.72f);
		}
	}

	@Override
	public void remove(Entity.RemovalReason reason) {
		if (this.level() instanceof ServerLevel sl) {
			despawnOwnedSpikes(sl);
		}
		super.remove(reason);
	}

	private void despawnOwnedSpikes(ServerLevel sl) {
		AABB cleanupBox = this.getBoundingBox().inflate(40.0);
		List<GlacialSpikeEntity> spikes = sl.getEntitiesOfClass(GlacialSpikeEntity.class, cleanupBox);
		UUID selfId = this.getUUID();
		for (GlacialSpikeEntity spike : spikes) {
			if (selfId.equals(spike.getOwnerUUID())) {
				spike.shatterImmediately();
			}
		}
	}

	// =========================================================================
	// NBT PERSISTENCE
	// =========================================================================
	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean("HasArena", this.hasArena);
		if (this.hasArena) {
			tag.put("ArenaCenter", NbtUtils.writeBlockPos(this.arenaCenter));
			tag.put("ArenaMin", NbtUtils.writeBlockPos(this.arenaMin));
			tag.put("ArenaMax", NbtUtils.writeBlockPos(this.arenaMax));
			tag.putBoolean("ArenaLocked", this.arenaLocked);
			tag.put("GateInner", writePosList(this.gateInnerBlocks));
			tag.put("GateOuter", writePosList(this.gateOuterBlocks));
			if (this.rewardChestPos != null) {
				tag.put("RewardChestPos", NbtUtils.writeBlockPos(this.rewardChestPos));
				tag.putString("RewardChestFacing", this.rewardChestFacing.getName());
			}
		}
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.hasArena = tag.getBoolean("HasArena");
		if (this.hasArena) {
			NbtUtils.readBlockPos(tag, "ArenaCenter").ifPresent(p -> this.arenaCenter = p);
			NbtUtils.readBlockPos(tag, "ArenaMin").ifPresent(p -> this.arenaMin = p);
			NbtUtils.readBlockPos(tag, "ArenaMax").ifPresent(p -> this.arenaMax = p);
			this.arenaLocked = tag.getBoolean("ArenaLocked");
			readPosList(tag.getList("GateInner", Tag.TAG_COMPOUND), this.gateInnerBlocks);
			readPosList(tag.getList("GateOuter", Tag.TAG_COMPOUND), this.gateOuterBlocks);
			NbtUtils.readBlockPos(tag, "RewardChestPos").ifPresent(p -> this.rewardChestPos = p);
			if (tag.contains("RewardChestFacing")) {
				Direction dir = Direction.byName(tag.getString("RewardChestFacing"));
				if (dir != null && dir.getAxis().isHorizontal()) {
					this.rewardChestFacing = dir;
				}
			}
		}
	}

	private static ListTag writePosList(List<BlockPos> list) {
		ListTag out = new ListTag();
		for (BlockPos p : list) {
			CompoundTag c = new CompoundTag();
			c.putInt("x", p.getX());
			c.putInt("y", p.getY());
			c.putInt("z", p.getZ());
			out.add(c);
		}
		return out;
	}

	private static void readPosList(ListTag list, List<BlockPos> dest) {
		dest.clear();
		for (int i = 0; i < list.size(); i++) {
			CompoundTag c = list.getCompound(i);
			dest.add(new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z")));
		}
	}

	// =========================================================================
	// SOUNDS
	// =========================================================================
	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.POLAR_BEAR_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.POLAR_BEAR_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.POLAR_BEAR_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		this.playSound(SoundEvents.POLAR_BEAR_STEP, 0.25f, 0.78f);
	}

	@Override
	public float getVoicePitch() {
		return 0.74f;
	}

	// =========================================================================
	// SINGLE-PHASE BOSS COMBAT AI GOAL
	// =========================================================================
	private static final class IceTigerCombatGoal extends Goal {
		private final IceTigerBossEntity boss;
		private int activeSkill = ANIM_IDLE;
		private int skillTick = 0;
		private boolean skillImpactDone = false;
		private Vec3 lockedTargetPos = Vec3.ZERO;

		IceTigerCombatGoal(IceTigerBossEntity boss) {
			this.boss = boss;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
		}

		@Override
		public boolean canUse() {
			if (this.boss.getAnimState() == ANIM_GLACIAL_SPIKES) {
				return false;
			}
			LivingEntity target = this.boss.getTarget();
			return target != null && target.isAlive();
		}

		@Override
		public boolean canContinueToUse() {
			if (this.activeSkill != ANIM_IDLE) return true;
			if (this.boss.getAnimState() == ANIM_GLACIAL_SPIKES) return false;
			LivingEntity target = this.boss.getTarget();
			return target != null && target.isAlive();
		}

		@Override
		public void stop() {
			this.activeSkill = ANIM_IDLE;
			this.skillTick = 0;
			this.skillImpactDone = false;
			if (this.boss.getAnimState() != ANIM_GLACIAL_SPIKES) {
				this.boss.endAnimState();
			}
			this.boss.getNavigation().stop();
		}

		@Override
		public void tick() {
			LivingEntity target = this.boss.getTarget();
			if (this.activeSkill != ANIM_IDLE) {
				tickActiveSkill(target);
				return;
			}
			if (target == null || !target.isAlive()) {
				return;
			}

			double dist = this.boss.distanceTo(target);
			this.boss.getLookControl().setLookAt(target, 32.0f, 32.0f);

			if (dist > 3.1) {
				this.boss.getNavigation().moveTo(target, 1.15);
			} else {
				this.boss.getNavigation().stop();
			}

			if (this.boss.globalCooldown <= 0) {
				// Skill 1 — Pounce Leap: 6..16 blocks range (Cooldown: 8s = 160 ticks)
				if (this.boss.pounceCooldown <= 0 && dist >= 6.0 && dist <= 16.5 && this.boss.hasLineOfSight(target)) {
					startSkill(ANIM_POUNCE_LEAP, target);
					return;
				}
			}

			// Basic Attack — Frost Claw (within 4.6 blocks, scaled for 3.08-wide hitbox)
			if (this.boss.meleeCooldown <= 0 && dist <= 4.6) {
				startSkill(ANIM_BITE_SLASH, target);
			}
		}

		private void startSkill(int skill, LivingEntity target) {
			this.activeSkill = skill;
			this.skillTick = 0;
			this.skillImpactDone = false;
			this.lockedTargetPos = target.position();
			this.boss.beginAnimState(skill);
			this.boss.getNavigation().stop();
		}

		private void tickActiveSkill(@Nullable LivingEntity target) {
			this.skillTick++;
			switch (this.activeSkill) {
				case ANIM_BITE_SLASH -> tickFrostClaw(target);
				case ANIM_POUNCE_LEAP -> tickPounceLeap(target);
				default -> finishSkill(10);
			}
		}

		/** Frost Claw: 14 physical damage + Slowness II (4s = 80t) + 120 frozen ticks */
		private void tickFrostClaw(@Nullable LivingEntity target) {
			if (target != null) {
				this.boss.getLookControl().setLookAt(target, 40.0f, 35.0f);
			}
			if (this.skillTick == 10 && !this.skillImpactDone) {
				this.skillImpactDone = true;
				this.boss.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.1f, 0.85f);
				this.boss.playSound(SoundEvents.POLAR_BEAR_WARNING, 0.9f, 0.85f);

				if (target != null && target.isAlive() && this.boss.distanceTo(target) <= 5.1) {
					float dmg = (float) this.boss.getAttributeValue(Attributes.ATTACK_DAMAGE);
					if (target.hurt(this.boss.damageSources().mobAttack(this.boss), dmg)) {
						target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1)); // Slowness II 4s
						target.setTicksFrozen(Math.min(300, target.getTicksFrozen() + 120));
						if (this.boss.level() instanceof ServerLevel sl) {
							sl.sendParticles(ParticleTypes.SNOWFLAKE, target.getX(), target.getY() + 1.0, target.getZ(), 14, 0.45, 0.45, 0.45, 0.07);
							sl.sendParticles(CYAN_FROST_DUST, target.getX(), target.getY() + 1.0, target.getZ(), 10, 0.4, 0.4, 0.4, 0.04);
						}
					}
				}
			}
			if (this.skillTick >= DUR_BITE_SLASH) {
				this.boss.meleeCooldown = 20;
				finishSkill(6);
			}
		}

		/** Pounce Leap (CD 8s = 160t): crouch windup -> ballistic leap -> 3b AoE ice blast + knockup + Slowness III (2s) */
		private void tickPounceLeap(@Nullable LivingEntity target) {
			if (this.skillTick <= 10) {
				if (target != null) {
					this.lockedTargetPos = target.position();
					this.boss.getLookControl().setLookAt(target, 45.0f, 35.0f);
				}
				if (this.skillTick == 1) {
					this.boss.playSound(SoundEvents.POLAR_BEAR_WARNING, 1.2f, 0.72f);
				}
				if (this.boss.level() instanceof ServerLevel sl && this.skillTick % 2 == 0) {
					sl.sendParticles(CYAN_FROST_DUST, this.boss.getX(), this.boss.getY() + 0.3, this.boss.getZ(), 6, 0.85, 0.15, 0.85, 0.02);
				}
			} else if (this.skillTick == 11) {
				Vec3 toTarget = this.lockedTargetPos.subtract(this.boss.position());
				Vec3 horiz = new Vec3(toTarget.x, 0.0, toTarget.z);
				double dist = Mth.clamp(horiz.length(), 4.0, 16.0);
				Vec3 dir = horiz.lengthSqr() > 1e-4 ? horiz.normalize() : this.boss.getLookAngle();
				double speed = Mth.clamp(dist * 0.145, 0.95, 1.95);
				this.boss.setDeltaMovement(dir.x * speed, 0.62, dir.z * speed);
				this.boss.hurtMarked = true;
				this.boss.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.0f, 1.35f);
			} else if (!this.skillImpactDone && this.skillTick >= 15) {
				boolean hitGround = this.boss.onGround() || this.skillTick >= 30;
				if (hitGround) {
					this.skillImpactDone = true;
					this.boss.markLeapLanded();
					this.boss.setDeltaMovement(0.0, this.boss.getDeltaMovement().y, 0.0);
					performPounceSlam();
				} else if (this.boss.level() instanceof ServerLevel sl) {
					sl.sendParticles(ParticleTypes.SNOWFLAKE, this.boss.getX(), this.boss.getY() + 0.7, this.boss.getZ(), 5, 0.6, 0.4, 0.6, 0.04);
				}
			}

			if (this.skillTick >= DUR_POUNCE_LEAP || (this.skillImpactDone && this.skillTick >= 38)) {
				this.boss.pounceCooldown = 160; // Exact 8s cooldown
				finishSkill(16);
			}
		}

		private void performPounceSlam() {
			this.boss.playSound(SoundEvents.GENERIC_EXPLODE.value(), 0.95f, 1.25f);
			this.boss.playSound(SoundEvents.GLASS_BREAK, 1.3f, 0.80f);

			if (this.boss.level() instanceof ServerLevel sl) {
				for (int i = 0; i < 36; i++) {
					double a = (Math.PI * 2.0 * i) / 36.0;
					double r = 1.2 + (i % 3) * 0.9;
					double px = this.boss.getX() + Math.cos(a) * r;
					double pz = this.boss.getZ() + Math.sin(a) * r;
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
						px, this.boss.getY() + 0.35, pz, 3, 0.15, 0.25, 0.15, 0.09
					);
					sl.sendParticles(CYAN_FROST_DUST, px, this.boss.getY() + 0.55, pz, 2, 0.15, 0.2, 0.15, 0.03);
				}
			}

			// 3-block AoE frost shockwave impact: knockup + Slowness III (2s = 40t) + physical damage
			AABB impactBox = this.boss.getBoundingBox().inflate(3.0, 1.8, 3.0);
			for (LivingEntity victim : this.boss.level().getEntitiesOfClass(LivingEntity.class, impactBox)) {
				if (victim == this.boss || !victim.isAlive()) continue;
				if (victim.distanceTo(this.boss) <= 4.1) {
					victim.hurt(this.boss.damageSources().mobAttack(this.boss), 15.0f);
					victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2)); // Slowness III 2s
					victim.setTicksFrozen(Math.min(300, victim.getTicksFrozen() + 120));
					double dx = victim.getX() - this.boss.getX();
					double dz = victim.getZ() - this.boss.getZ();
					double len = Math.max(0.05, Math.hypot(dx, dz));
					victim.setDeltaMovement(new Vec3((dx / len) * 0.65, 0.68, (dz / len) * 0.65));
					victim.hurtMarked = true;
				}
			}
		}

		private void finishSkill(int gcd) {
			this.activeSkill = ANIM_IDLE;
			this.skillTick = 0;
			this.skillImpactDone = false;
			this.boss.globalCooldown = gcd;
			this.boss.endAnimState();
		}
	}

	/** Calm stalking patrol around its summoning pedestal when no target is present. */
	private static final class ArenaPatrolGoal extends Goal {
		private final IceTigerBossEntity boss;
		private int nextPatrolTick = 0;

		ArenaPatrolGoal(IceTigerBossEntity boss) {
			this.boss = boss;
			this.setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			return this.boss.getTarget() == null
				&& this.boss.getAnimState() == ANIM_IDLE
				&& this.boss.tickCount >= this.nextPatrolTick;
		}

		@Override
		public void start() {
			this.nextPatrolTick = this.boss.tickCount + 70 + this.boss.random.nextInt(80);
			BlockPos anchor = this.boss.hasArena ? this.boss.arenaCenter : this.boss.blockPosition();
			double ox = (this.boss.random.nextDouble() - 0.5) * 14.0;
			double oz = (this.boss.random.nextDouble() - 0.5) * 14.0;
			this.boss.getNavigation().moveTo(anchor.getX() + 0.5 + ox, anchor.getY(), anchor.getZ() + 0.5 + oz, 0.72);
		}

		@Override
		public boolean canContinueToUse() {
			return this.boss.getTarget() == null && !this.boss.getNavigation().isDone();
		}
	}
}

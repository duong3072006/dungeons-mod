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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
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
import net.minecraft.world.level.block.VineBlock;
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
 * Lĩnh Chúa Đầm Lầy ({@code chroniclekeeps:swamp_bog_warden}) — 4-Headed Driftwood &amp; Glowing Mushroom Sovereign
 * exclusive to the Swamp Sanctum megadungeon ({@code chroniclekeeps:swamp_sanctum}).
 *
 * <ul>
 *   <li>Attributes: 360 HP (180 hearts), 15 ATK, 0.25 Move Speed, 14 Armor, 6 Toughness, 0.90 KB Res, 48 Follow Range, 100 XP.</li>
 *   <li>Single-Phase Fixed GREEN NOTCHED_10 BossBar ({@code §2§lLĩnh Chúa Đầm Lầy - Hộ Vệ Swamp Sanctum}) with strict
 *       16-block enter / 20-block exit + LineOfSight / Arena visibility gate (zero distance spam).</li>
 *   <li>Combat Loop (1 Phase):
 *       <ul>
 *         <li>Hydra Claw &amp; Bite (Melee &le; 4.8b): 15 physical damage + heavy knockback + Poison II (3s).</li>
 *         <li>Mire Slam &amp; Spore Eruption (CD 11s, &le; 10.5b): 0.9s telegraph ring -> double-forearm slam dealing 14 AoE magic/mire
 *             damage inside 7.5b + Slowness III (3.5s) + Poison II (4s) + knockup.</li>
 *         <li>Venomous Mire Salvo (CD 8.5s, 5.5..24b): 3-head fanned barrage of {@link VenomMireBoltEntity} projectiles.</li>
 *       </ul>
 *   </li>
 *   <li>Swamp Sanctum Arena Lock: seals the 35-block entrance with {@code mangrove_roots} + clinging {@code vine} + outer {@code barrier}
 *       on entry and unlocks the exclusive Sovereign Reward Chest ({@code chroniclekeeps:chests/swamp_sanctum_reward}) on defeat.</li>
 * </ul>
 */
public class SwampBogWardenEntity extends BaseDungeonBossEntity implements GeoEntity {
	// GeckoLib 4 RawAnimations (assets/chroniclekeeps/animations/entity/swamp_bog_warden.animation.json)
	private static final RawAnimation GEO_IDLE       = RawAnimation.begin().thenLoop("animation.swamp_bog_warden.idle");
	private static final RawAnimation GEO_WALK       = RawAnimation.begin().thenLoop("animation.swamp_bog_warden.walk");
	private static final RawAnimation GEO_MELEE      = RawAnimation.begin().thenPlay("animation.swamp_bog_warden.attack_melee");
	private static final RawAnimation GEO_MIRE_SLAM  = RawAnimation.begin().thenPlay("animation.swamp_bog_warden.mire_slam_or_spores");
	private static final RawAnimation GEO_DEATH      = RawAnimation.begin().thenPlayAndHold("animation.swamp_bog_warden.death");

	public static final int ANIM_IDLE      = 0;
	public static final int ANIM_MELEE     = 1;
	public static final int ANIM_MIRE_SLAM = 2;
	public static final int ANIM_SPIT      = 3;

	public static final int DUR_MELEE      = 23;
	public static final int DUR_MIRE_SLAM  = 36;
	public static final int DUR_SPIT       = 24;

	private static final DustParticleOptions JADE_SPORE_DUST =
		new DustParticleOptions(new Vector3f(0.18f, 0.91f, 0.54f), 1.55f); // #2EE88A
	private static final DustParticleOptions BOG_MIST_DUST =
		new DustParticleOptions(new Vector3f(0.30f, 0.90f, 0.66f), 1.25f); // #4CE6A8

	private static final EntityDataAccessor<Integer> DATA_ANIM_STATE =
		SynchedEntityData.defineId(SwampBogWardenEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ANIM_START =
		SynchedEntityData.defineId(SwampBogWardenEntity.class, EntityDataSerializers.INT);

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private int lastGeoActionStart = -1;
	private int lastGeoActionState = ANIM_IDLE;

	// Single-phase combat cooldowns (server-side)
	private int globalCooldown = 16;
	private int meleeCooldown = 0;
	private int mireSlamCooldown = 90;
	private int spitCooldown = 65;
	private int nextRootWaveId = 1;
	private final Map<Integer, Set<UUID>> rootWaveHitMap = new HashMap<>();

	// Swamp Sanctum Arena Encounter Lock (persisted to NBT)
	private boolean hasArena = false;
	private BlockPos arenaCenter = BlockPos.ZERO;
	private BlockPos arenaMin = BlockPos.ZERO;
	private BlockPos arenaMax = BlockPos.ZERO;
	private boolean arenaLocked = false;
	private int emptyArenaTicks = 0;
	private final List<BlockPos> gateInnerBlocks = new ArrayList<>();
	private final List<BlockPos> gateOuterBlocks = new ArrayList<>();
	private final List<BlockPos> gateVineBlocks  = new ArrayList<>();
	@Nullable
	private BlockPos rewardChestPos = null;
	private Direction rewardChestFacing = Direction.NORTH;

	public SwampBogWardenEntity(EntityType<? extends Monster> type, Level level) {
		super(
			type,
			level,
			Component.translatable("bossbar.chroniclekeeps.swamp_bog_warden"),
			BossEvent.BossBarColor.GREEN,
			BossEvent.BossBarOverlay.NOTCHED_10,
			false
		);
		this.xpReward = 100;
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
			if (activeAction == ANIM_MIRE_SLAM) {
				return PlayState.STOP;
			}
			if (state.isMoving()) {
				return state.setAndContinue(GEO_WALK);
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
				case ANIM_MELEE, ANIM_SPIT -> state.setAndContinue(GEO_MELEE);
				case ANIM_MIRE_SLAM -> state.setAndContinue(GEO_MIRE_SLAM);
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
			.add(Attributes.MAX_HEALTH, 360.0)
			.add(Attributes.ATTACK_DAMAGE, 15.0)
			.add(Attributes.MOVEMENT_SPEED, 0.25)
			.add(Attributes.ARMOR, 14.0)
			.add(Attributes.ARMOR_TOUGHNESS, 6.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.90)
			.add(Attributes.FOLLOW_RANGE, 48.0)
			.add(Attributes.STEP_HEIGHT, 1.2);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ANIM_STATE, ANIM_IDLE);
		builder.define(DATA_ANIM_START, 0);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new SwampBogWardenCombatGoal(this));
		this.goalSelector.addGoal(5, new ArenaPatrolGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 24.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				LivingEntity attacker = SwampBogWardenEntity.this.getLastHurtByMob();
				if (attacker instanceof SwampBogWardenEntity) {
					return false;
				}
				return super.canUse();
			}
		});
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	// =========================================================================
	// ARENA CONFIGURATION (CALLED BY SwampSanctumBossProcessor)
	// =========================================================================
	public void configureSwampSanctumArena(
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

	public void beginAnimState(int state) {
		this.entityData.set(DATA_ANIM_START, this.tickCount);
		this.entityData.set(DATA_ANIM_STATE, state);
	}

	public void endAnimState() {
		this.entityData.set(DATA_ANIM_STATE, ANIM_IDLE);
	}

	public boolean markRootWaveHit(int waveId, UUID victimId) {
		this.rootWaveHitMap.keySet().removeIf(id -> id < waveId - 8);
		return this.rootWaveHitMap.computeIfAbsent(waveId, k -> new HashSet<>()).add(victimId);
	}

	// =========================================================================
	// SWAMP MONSTER BIOLOGICAL IMMUNITIES
	// =========================================================================
	@Override
	public boolean canBeAffected(MobEffectInstance effect) {
		if (effect.getEffect() == MobEffects.POISON || effect.getEffect() == MobEffects.MOVEMENT_SLOWDOWN) {
			return false;
		}
		return super.canBeAffected(effect);
	}

	@Override
	public void makeStuckInBlock(BlockState state, Vec3 motionMultiplier) {
		if (state.is(Blocks.COBWEB) || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.VINE) || state.is(Blocks.MUD)) {
			return;
		}
		super.makeStuckInBlock(state, motionMultiplier);
	}

	@Override
	public boolean isInvulnerableTo(DamageSource source) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		if (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING)) {
			return true;
		}
		return super.isInvulnerableTo(source);
	}

	// =========================================================================
	// TICK LIFECYCLE, ANTI-SPAM BOSSBAR & ARENA LOCK
	// =========================================================================
	@Override
	public void aiStep() {
		super.aiStep();
		if (this.level().isClientSide) {
			spawnClientAmbientParticles();
		}
	}

	private void spawnClientAmbientParticles() {
		// Luminous jade spores drifting off dorsal mushrooms
		if (this.isAlive() && this.tickCount % 6 == 0) {
			this.level().addParticle(
				JADE_SPORE_DUST,
				this.getX() + (this.random.nextDouble() - 0.5) * 1.8,
				this.getY() + 2.3 + this.random.nextDouble() * 0.9,
				this.getZ() + (this.random.nextDouble() - 0.5) * 1.8,
				0.0, 0.02, 0.0
			);
		}
		// Swamp mud & glowing spore dissolution on death
		if (this.deathTime > 0 && this.deathTime <= 20) {
			for (int i = 0; i < 4; i++) {
				this.level().addParticle(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MANGROVE_LOG.defaultBlockState()),
					this.getRandomX(1.3), this.getY() + 0.9 + this.random.nextDouble() * 1.5, this.getRandomZ(1.3),
					(this.random.nextDouble() - 0.5) * 0.22, 0.14, (this.random.nextDouble() - 0.5) * 0.22
				);
				this.level().addParticle(
					BOG_MIST_DUST,
					this.getRandomX(1.2), this.getY() + 1.0 + this.random.nextDouble() * 1.5, this.getRandomZ(1.2),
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
		if (this.mireSlamCooldown > 0) this.mireSlamCooldown--;
		if (this.spitCooldown > 0) this.spitCooldown--;

		if (this.tickCount % 5 == 0) {
			if (this.hasArena && this.tickCount % 20 == 0 && pruneDuplicateArenaBoss()) {
				return;
			}
			if (this.hasArena) {
				tickSwampSanctumArenaLock();
			}
		}
	}

	private boolean pruneDuplicateArenaBoss() {
		if (!(this.level() instanceof ServerLevel sl)) return false;
		AABB arenaBox = new AABB(
			this.arenaMin.getX() - 4.0, this.arenaMin.getY() - 4.0, this.arenaMin.getZ() - 4.0,
			this.arenaMax.getX() + 5.0, this.arenaMax.getY() + 5.0, this.arenaMax.getZ() + 5.0
		);
		List<SwampBogWardenEntity> peers = sl.getEntitiesOfClass(SwampBogWardenEntity.class, arenaBox, SwampBogWardenEntity::isAlive);
		if (peers.size() <= 1) {
			return false;
		}
		for (SwampBogWardenEntity other : peers) {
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
	// SWAMP SANCTUM ARENA LOCK (mangrove_roots + vine + barrier) & REWARD CHEST
	// =========================================================================
	private void tickSwampSanctumArenaLock() {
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
				sl.sendParticles(JADE_SPORE_DUST, sample.getX() + 0.5, sample.getY() + 0.5, sample.getZ() + 0.5, 3, 0.3, 0.3, 0.3, 0.01);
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
			BlockState cur = sl.getBlockState(bp);
			if (cur.isAir() || cur.is(Blocks.MANGROVE_ROOTS) || cur.is(Blocks.VINE)) {
				sl.setBlock(bp, Blocks.BARRIER.defaultBlockState(), 3);
			}
		}
		for (BlockPos bp : this.gateInnerBlocks) {
			BlockState cur = sl.getBlockState(bp);
			if (cur.isAir() || cur.is(Blocks.VINE)) {
				sl.setBlock(bp, Blocks.MANGROVE_ROOTS.defaultBlockState(), 3);
				sl.sendParticles(JADE_SPORE_DUST, bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, 3, 0.25, 0.25, 0.25, 0.03);
			}
		}
		// Drape clinging bog vines along the mangrove root archway on the arena-facing side
		this.gateVineBlocks.clear();
		Direction inwardDir = this.rewardChestFacing.getOpposite();
		List<BlockPos> sortedInner = new ArrayList<>(this.gateInnerBlocks);
		sortedInner.sort((a, b) -> Integer.compare(b.getY(), a.getY()));
		for (BlockPos bp : sortedInner) {
			BlockPos vinePos = bp.relative(inwardDir);
			if (!sl.getBlockState(vinePos).isAir()) continue;
			BlockState vineState = Blocks.VINE.defaultBlockState();
			boolean attached = false;
			if (VineBlock.isAcceptableNeighbour(sl, vinePos.above(), Direction.UP)) {
				vineState = vineState.setValue(VineBlock.UP, true);
				attached = true;
			}
			for (Direction dir : Direction.Plane.HORIZONTAL) {
				if (VineBlock.isAcceptableNeighbour(sl, vinePos.relative(dir), dir)) {
					vineState = vineState.setValue(VineBlock.getPropertyForFace(dir), true);
					attached = true;
				}
			}
			if (attached) {
				sl.setBlock(vinePos, vineState, 3);
				this.gateVineBlocks.add(vinePos.immutable());
			}
		}

		if (this.rewardChestPos != null && sl.getBlockState(this.rewardChestPos).isAir()) {
			sl.setBlock(this.rewardChestPos, Blocks.MUD_BRICKS.defaultBlockState(), 3);
		}

		sl.playSound(null, this.arenaCenter, SoundEvents.MANGROVE_ROOTS_PLACE, SoundSource.HOSTILE, 1.55f, 0.60f);
		sl.playSound(null, this.arenaCenter, SoundEvents.VINE_PLACE, SoundSource.HOSTILE, 1.5f, 0.65f);
		for (ServerPlayer p : challengers) {
			p.displayClientMessage(
				Component.translatable("message.chroniclekeeps.swamp_sanctum.arena_locked").withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.BOLD),
				true
			);
		}
	}

	private void releaseArenaLock(ServerLevel sl, boolean unlockVictoryChest) {
		this.arenaLocked = false;
		for (BlockPos bp : this.gateVineBlocks) {
			if (sl.getBlockState(bp).is(Blocks.VINE)) {
				sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
			}
		}
		this.gateVineBlocks.clear();
		for (BlockPos bp : this.gateInnerBlocks) {
			BlockState cur = sl.getBlockState(bp);
			if (cur.is(Blocks.MANGROVE_ROOTS) || cur.is(Blocks.VINE) || cur.is(Blocks.BARRIER)) {
				sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
				sl.sendParticles(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MANGROVE_ROOTS.defaultBlockState()),
					bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5,
					5, 0.28, 0.28, 0.28, 0.09
				);
			}
		}
		for (BlockPos bp : this.gateOuterBlocks) {
			BlockState cur = sl.getBlockState(bp);
			if (cur.is(Blocks.BARRIER) || cur.is(Blocks.MANGROVE_ROOTS) || cur.is(Blocks.VINE)) {
				sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
			}
		}

		if (unlockVictoryChest && this.rewardChestPos != null) {
			BlockState chestState = Blocks.CHEST.defaultBlockState()
				.setValue(ChestBlock.FACING, this.rewardChestFacing);
			sl.setBlock(this.rewardChestPos, chestState, 3);
			if (sl.getBlockEntity(this.rewardChestPos) instanceof ChestBlockEntity chestBe) {
				chestBe.setLootTable(ModLootTables.SWAMP_SANCTUM_REWARD, sl.random.nextLong());
				chestBe.setChanged();
			}
			sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.rewardChestPos.getX() + 0.5, this.rewardChestPos.getY() + 0.9, this.rewardChestPos.getZ() + 0.5, 24, 0.55, 0.75, 0.55, 0.08);
			sl.sendParticles(JADE_SPORE_DUST, this.rewardChestPos.getX() + 0.5, this.rewardChestPos.getY() + 0.6, this.rewardChestPos.getZ() + 0.5, 24, 0.65, 0.65, 0.65, 0.04);
			sl.playSound(null, this.rewardChestPos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.05f);
			sl.playSound(null, this.arenaCenter, SoundEvents.MANGROVE_ROOTS_BREAK, SoundSource.HOSTILE, 1.5f, 0.70f);

			AABB announceBox = new AABB(this.arenaCenter).inflate(40.0);
			for (ServerPlayer p : sl.getEntitiesOfClass(ServerPlayer.class, announceBox)) {
				p.displayClientMessage(
					Component.translatable("message.chroniclekeeps.swamp_sanctum.arena_unlocked").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
					false
				);
			}
		}
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel sl) {
			wiltActiveRootSpikes(sl);
			if (this.hasArena) {
				releaseArenaLock(sl, true);
			}
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MANGROVE_LOG.defaultBlockState()),
				this.getX(), this.getY() + 1.4, this.getZ(),
				65, 1.2, 1.1, 1.2, 0.16
			);
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
				this.getX(), this.getY() + 1.2, this.getZ(),
				45, 1.3, 1.0, 1.3, 0.14
			);
			sl.sendParticles(JADE_SPORE_DUST, this.getX(), this.getY() + 1.8, this.getZ(), 32, 1.0, 0.9, 1.0, 0.08);
			this.playSound(SoundEvents.MANGROVE_ROOTS_BREAK, 1.5f, 0.60f);
		}
	}

	private void wiltActiveRootSpikes(ServerLevel sl) {
		AABB box = this.getBoundingBox().inflate(24.0, 10.0, 24.0);
		for (SwampRootSpikeEntity spike : sl.getEntitiesOfClass(SwampRootSpikeEntity.class, box)) {
			if (this.getUUID().equals(spike.getOwnerUUID())) {
				spike.wiltImmediately();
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
			tag.put("GateVines", writePosList(this.gateVineBlocks));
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
			readPosList(tag.getList("GateVines", Tag.TAG_COMPOUND), this.gateVineBlocks);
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
		return SoundEvents.WARDEN_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.MANGROVE_ROOTS_HIT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.RAVAGER_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		this.playSound(SoundEvents.MUD_STEP, 0.9f, 0.65f);
	}

	@Override
	public float getVoicePitch() {
		return 0.58f;
	}

	// =========================================================================
	// SINGLE-PHASE SWAMP HYDRA COMBAT AI GOAL
	// =========================================================================
	private static final class SwampBogWardenCombatGoal extends Goal {
		private final SwampBogWardenEntity boss;
		private int activeSkill = ANIM_IDLE;
		private int skillTick = 0;
		private int activeRootWaveId = 0;
		private boolean impactDone = false;
		private Vec3 lockedTargetPos = Vec3.ZERO;

		SwampBogWardenCombatGoal(SwampBogWardenEntity boss) {
			this.boss = boss;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = this.boss.getTarget();
			return target != null && target.isAlive();
		}

		@Override
		public boolean canContinueToUse() {
			if (this.activeSkill != ANIM_IDLE) return true;
			LivingEntity target = this.boss.getTarget();
			return target != null && target.isAlive();
		}

		@Override
		public void stop() {
			this.activeSkill = ANIM_IDLE;
			this.skillTick = 0;
			this.impactDone = false;
			this.boss.endAnimState();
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

			this.boss.getLookControl().setLookAt(target, 30.0f, 30.0f);
			double distSq = this.boss.distanceToSqr(target);
			boolean hasLos = this.boss.hasLineOfSight(target);

			if (this.boss.globalCooldown <= 0) {
				// Skill 1 — Floor-Stomp Erupting Poison Roots (CD 11s = 220t, <= 12.5b)
				if (this.boss.mireSlamCooldown <= 0 && distSq <= 12.5 * 12.5) {
					startSkill(ANIM_MIRE_SLAM, target);
					return;
				}
				// Skill 2 — 3-Head Venomous Mire Spit Salvo (CD 8.5s = 170t, 6.0..26.0b)
				if (this.boss.spitCooldown <= 0 && hasLos && distSq >= 6.0 * 6.0 && distSq <= 26.0 * 26.0) {
					startSkill(ANIM_SPIT, target);
					return;
				}
				// Basic Attack — Hydra Claw & Bite (<= 5.6b tuned for 2.0f titan scale)
				if (this.boss.meleeCooldown <= 0 && distSq <= 5.6 * 5.6) {
					startSkill(ANIM_MELEE, target);
					return;
				}
			}

			if (this.boss.tickCount % 6 == 0) {
				this.boss.getNavigation().moveTo(target, 1.05);
			}
		}

		private void startSkill(int skill, LivingEntity target) {
			this.activeSkill = skill;
			this.skillTick = 0;
			this.impactDone = false;
			this.lockedTargetPos = target.position();
			this.boss.getNavigation().stop();
			this.boss.beginAnimState(skill);

			if (skill == ANIM_MIRE_SLAM) {
				this.boss.playSound(SoundEvents.WARDEN_ROAR, 1.35f, 0.55f);
				this.boss.playSound(SoundEvents.MANGROVE_ROOTS_PLACE, 1.50f, 0.60f);
				this.boss.playSound(SoundEvents.GRAVEL_BREAK, 1.40f, 0.65f);
				if (this.boss.level() instanceof ServerLevel sl) {
					spawnPoisonRootField(sl, target);
				}
			} else if (skill == ANIM_SPIT) {
				this.boss.playSound(SoundEvents.RAVAGER_ROAR, 1.15f, 0.72f);
			}
		}

		private void spawnPoisonRootField(ServerLevel sl, LivingEntity primaryTarget) {
			int waveId = this.boss.nextRootWaveId++;
			this.activeRootWaveId = waveId;
			int warmupTicks = 18; // Beat 1: 0.9s green spore + mud warning telegraph before Beat 2 eruption
			float damage = 13.0f;

			// 1. Targeted 5-root cluster beneath & predicted slightly ahead of challengers within 14.5b
			AABB huntBox = this.boss.getBoundingBox().inflate(14.5, 5.0, 14.5);
			List<LivingEntity> challengers = sl.getEntitiesOfClass(
				LivingEntity.class,
				huntBox,
				e -> e.isAlive() && e != this.boss && !(e instanceof SwampBogWardenEntity) && (e instanceof Player || e == primaryTarget)
			);
			for (LivingEntity challenger : challengers) {
				Vec3 cPos = challenger.position();
				Vec3 cVel = challenger.getDeltaMovement();
				spawnSingleRootSpike(sl, cPos.x, cPos.z, warmupTicks, damage, 1.22f, waveId);
				spawnSingleRootSpike(sl, cPos.x + cVel.x * 5.0, cPos.z + cVel.z * 5.0, warmupTicks, damage, 1.15f, waveId);
				for (int j = 0; j < 3; j++) {
					double ang = (Math.PI * 2.0 * j) / 3.0 + this.boss.random.nextDouble() * 0.7;
					spawnSingleRootSpike(
						sl,
						cPos.x + Math.cos(ang) * 1.9,
						cPos.z + Math.sin(ang) * 1.9,
						warmupTicks,
						damage,
						0.95f + this.boss.random.nextFloat() * 0.25f,
						waveId
					);
				}
			}

			// 2. Three concentric spreading rings across the arena floor (r = 4.2b, 7.8b, 11.4b -> ~28 spikes)
			double[] ringRadii = {4.2, 7.8, 11.4};
			int[] ringCounts = {7, 10, 12};
			for (int rIdx = 0; rIdx < ringRadii.length; rIdx++) {
				double radius = ringRadii[rIdx];
				int count = ringCounts[rIdx];
				double offset = this.boss.random.nextDouble() * Math.PI * 2.0;
				for (int i = 0; i < count; i++) {
					double ang = offset + (Math.PI * 2.0 * i) / count + (this.boss.random.nextDouble() - 0.5) * 0.25;
					double r = radius + (this.boss.random.nextDouble() - 0.5) * 1.1;
					double rx = this.boss.getX() + Math.cos(ang) * r;
					double rz = this.boss.getZ() + Math.sin(ang) * r;
					float hScale = 0.90f + this.boss.random.nextFloat() * 0.42f;
					spawnSingleRootSpike(sl, rx, rz, warmupTicks, damage, hScale, waveId);
				}
			}
		}

		private void spawnSingleRootSpike(ServerLevel sl, double x, double z, int warmupTicks, float damage, float heightScale, int waveId) {
			if (this.boss.hasArena) {
				if (x < this.boss.arenaMin.getX() + 1.2 || x > this.boss.arenaMax.getX() - 0.2
					|| z < this.boss.arenaMin.getZ() + 1.2 || z > this.boss.arenaMax.getZ() - 0.2) {
					return;
				}
			}
			double floorY = snapToArenaFloor(sl, x, this.boss.getY(), z);
			SwampRootSpikeEntity spike = new SwampRootSpikeEntity(
				ModEntities.SWAMP_ROOT_SPIKE,
				sl,
				x,
				floorY,
				z,
				this.boss.random.nextFloat() * 360.0f,
				warmupTicks,
				damage,
				heightScale,
				waveId,
				this.boss
			);
			sl.addFreshEntity(spike);
		}

		private static double snapToArenaFloor(ServerLevel sl, double x, double refY, double z) {
			int bx = Mth.floor(x);
			int bz = Mth.floor(z);
			int baseY = Mth.floor(refY);
			for (int dy = 3; dy >= -4; dy--) {
				BlockPos check = new BlockPos(bx, baseY + dy, bz);
				BlockState below = sl.getBlockState(check.below());
				BlockState cur = sl.getBlockState(check);
				if (!below.getCollisionShape(sl, check.below()).isEmpty() && cur.getCollisionShape(sl, check).isEmpty()) {
					return check.getY();
				}
			}
			return refY;
		}

		private void tickActiveSkill(@Nullable LivingEntity target) {
			this.skillTick++;
			if (target != null && target.isAlive()) {
				this.boss.getLookControl().setLookAt(target, 30.0f, 30.0f);
			}
			switch (this.activeSkill) {
				case ANIM_MELEE -> tickMelee(target);
				case ANIM_MIRE_SLAM -> tickMireSlam();
				case ANIM_SPIT -> tickSpitSalvo(target);
				default -> finishSkill(14);
			}
		}

		private void tickMelee(@Nullable LivingEntity target) {
			if (this.skillTick == 11 && !this.impactDone) {
				this.impactDone = true;
				this.boss.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.3f, 0.65f);
				this.boss.playSound(SoundEvents.MANGROVE_ROOTS_BREAK, 1.25f, 0.75f);
				if (target != null && target.isAlive() && this.boss.distanceToSqr(target) <= 6.4 * 6.4) {
					float dmg = (float) this.boss.getAttributeValue(Attributes.ATTACK_DAMAGE);
					if (target.hurt(this.boss.damageSources().mobAttack(this.boss), dmg)) {
						target.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 1)); // Poison II 3s
						Vec3 push = target.position().subtract(this.boss.position());
						double horiz = Math.max(0.15, Math.hypot(push.x, push.z));
						target.push((push.x / horiz) * 1.40, 0.42, (push.z / horiz) * 1.40);
						target.hurtMarked = true;
					}
				}
			}
			if (this.skillTick >= DUR_MELEE) {
				this.boss.meleeCooldown = 24;
				finishSkill(10);
			}
		}

		private void tickMireSlam() {
			// Beat 1 (ticks 1..18): Physical bubbling mud, toxic swamp bubbles & slow drifting spores (no floor magic circle!)
			if (this.skillTick < 19 && this.skillTick % 2 == 1 && this.boss.level() instanceof ServerLevel sl) {
				sl.sendParticles(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
					this.boss.getX(), this.boss.getY() + 0.25, this.boss.getZ(),
					16, 4.2, 0.22, 4.2, 0.12
				);
				sl.sendParticles(ParticleTypes.BUBBLE_POP, this.boss.getX(), this.boss.getY() + 0.22, this.boss.getZ(), 12, 4.0, 0.18, 4.0, 0.06);
				sl.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, this.boss.getX(), this.boss.getY() + 1.2, this.boss.getZ(), 10, 3.8, 0.85, 3.8, 0.02);
				sl.sendParticles(BOG_MIST_DUST, this.boss.getX(), this.boss.getY() + 2.4, this.boss.getZ(), 8, 1.4, 0.6, 1.4, 0.03);
			}

			// Beat 2 (tick 19 = 0.95s stomp slam peak): ground impact + SwampRootSpikeEntity wave erupts!
			if (this.skillTick == 19 && !this.impactDone) {
				this.impactDone = true;
				if (this.boss.level() instanceof ServerLevel sl) {
					double slamRadius = 5.8;
					AABB area = this.boss.getBoundingBox().inflate(slamRadius, 3.0, slamRadius);
					List<LivingEntity> victims = sl.getEntitiesOfClass(
						LivingEntity.class,
						area,
						e -> e.isAlive() && e != this.boss && !(e instanceof SwampBogWardenEntity)
							&& e.distanceToSqr(this.boss) <= slamRadius * slamRadius
					);
					for (LivingEntity victim : victims) {
						this.boss.markRootWaveHit(this.activeRootWaveId, victim.getUUID());
						victim.hurt(this.boss.damageSources().mobAttack(this.boss), 14.0f);
						victim.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));            // Poison II 5.0s
						victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0));  // Slowness I 2.5s
						Vec3 away = victim.position().subtract(this.boss.position());
						double horiz = Math.max(0.2, Math.hypot(away.x, away.z));
						victim.push((away.x / horiz) * 1.05, 0.48, (away.z / horiz) * 1.05);
						victim.hurtMarked = true;
					}

					// Physical mud splashes, broken mangrove roots & rising bog spores (zero geometric floor rings!)
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
						this.boss.getX(), this.boss.getY() + 0.35, this.boss.getZ(),
						54, 4.2, 0.55, 4.2, 0.24
					);
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MANGROVE_ROOTS.defaultBlockState()),
						this.boss.getX(), this.boss.getY() + 0.40, this.boss.getZ(),
						28, 3.6, 0.45, 3.6, 0.18
					);
					sl.sendParticles(ParticleTypes.BUBBLE_POP, this.boss.getX(), this.boss.getY() + 0.35, this.boss.getZ(), 24, 3.8, 0.35, 3.8, 0.10);
					sl.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, this.boss.getX(), this.boss.getY() + 1.2, this.boss.getZ(), 20, 4.0, 0.85, 4.0, 0.03);
					sl.playSound(null, this.boss.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.45f, 0.62f);
					sl.playSound(null, this.boss.blockPosition(), SoundEvents.MANGROVE_ROOTS_BREAK, SoundSource.HOSTILE, 1.65f, 0.68f);
					sl.playSound(null, this.boss.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.45f, 0.58f);
				}
			}

			if (this.skillTick >= DUR_MIRE_SLAM) {
				this.boss.mireSlamCooldown = 220; // 11 seconds
				finishSkill(18);
			}
		}

		private void tickSpitSalvo(@Nullable LivingEntity target) {
			if (this.skillTick == 11 && !this.impactDone) {
				this.impactDone = true;
				if (this.boss.level() instanceof ServerLevel sl) {
					Vec3 aimPos = (target != null && target.isAlive())
						? target.position().add(0.0, target.getBbHeight() * 0.45, 0.0)
						: this.lockedTargetPos.add(0.0, 0.9, 0.0);

					float yawRad = this.boss.yBodyRot * Mth.DEG_TO_RAD;
					double sx = this.boss.getX() - Math.sin(yawRad) * 2.0;
					double sy = this.boss.getY() + 3.45;
					double sz = this.boss.getZ() + Math.cos(yawRad) * 2.0;

					double baseDx = aimPos.x - sx;
					double baseDz = aimPos.z - sz;
					double horiz = Math.hypot(baseDx, baseDz);
					double dy = (aimPos.y - sy) + horiz * 0.16;

					// 3-head hydra fan volley (-14 deg, 0 deg, +14 deg)
					for (float spreadDeg : new float[]{-14.0f, 0.0f, 14.0f}) {
						float sr = spreadDeg * Mth.DEG_TO_RAD;
						double cos = Math.cos(sr);
						double sin = Math.sin(sr);
						double rdx = baseDx * cos - baseDz * sin;
						double rdz = baseDx * sin + baseDz * cos;

						VenomMireBoltEntity bolt = new VenomMireBoltEntity(sl, this.boss, VenomMireBoltEntity.IMPACT_DAMAGE);
						bolt.setPos(sx, sy, sz);
						bolt.shoot(rdx, dy, rdz, 1.38f, 1.5f);
						sl.addFreshEntity(bolt);
					}
					sl.playSound(null, this.boss.blockPosition(), SoundEvents.SLIME_ATTACK, SoundSource.HOSTILE, 1.45f, 0.68f);
				}
			}

			if (this.skillTick >= DUR_SPIT) {
				this.boss.spitCooldown = 170; // 8.5 seconds
				finishSkill(16);
			}
		}

		private void finishSkill(int nextGcd) {
			this.activeSkill = ANIM_IDLE;
			this.skillTick = 0;
			this.impactDone = false;
			this.boss.globalCooldown = nextGcd;
			this.boss.endAnimState();
		}
	}

	private static final class ArenaPatrolGoal extends Goal {
		private final SwampBogWardenEntity boss;
		private int waitTicks = 50;

		ArenaPatrolGoal(SwampBogWardenEntity boss) {
			this.boss = boss;
			this.setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			if (!this.boss.hasArena || this.boss.getTarget() != null || this.boss.getAnimState() != ANIM_IDLE) {
				return false;
			}
			if (this.waitTicks > 0) {
				this.waitTicks--;
				return false;
			}
			return true;
		}

		@Override
		public void start() {
			this.waitTicks = 70 + this.boss.random.nextInt(80);
			double angle = this.boss.random.nextDouble() * Math.PI * 2.0;
			double r = 3.0 + this.boss.random.nextDouble() * 7.5;
			double tx = Mth.clamp(this.boss.arenaCenter.getX() + 0.5 + Math.cos(angle) * r, this.boss.arenaMin.getX() + 4.0, this.boss.arenaMax.getX() - 4.0);
			double tz = Mth.clamp(this.boss.arenaCenter.getZ() + 0.5 + Math.sin(angle) * r, this.boss.arenaMin.getZ() + 4.0, this.boss.arenaMax.getZ() - 4.0);
			this.boss.getNavigation().moveTo(tx, this.boss.arenaCenter.getY(), tz, 0.62);
		}

		@Override
		public boolean canContinueToUse() {
			return this.boss.getTarget() == null && !this.boss.getNavigation().isDone();
		}
	}
}

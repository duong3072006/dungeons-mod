package com.chroniclekeeps.entity;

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
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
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
import java.util.List;

/**
 * Thạch Thần Rừng Già ({@code chroniclekeeps:jungle_sentinel}) — Single-Phase Ancient Golem Sovereign
 * exclusive to the Jungle Ziggurat megadungeon ({@code chroniclekeeps:jungle_ziggurat}).
 *
 * <ul>
 *   <li>Attributes: 320 HP (160 hearts), 16 ATK, 0.22 Move Speed, 16 Armor, 8 Toughness, 1.0 KB Res (100% immune), 48 Follow Range, 100 XP.</li>
 *   <li>Damage Modifiers: -25% damage from projectiles/arrows; +50% bonus damage from Pickaxes.</li>
 *   <li>Single-Phase Fixed GREEN NOTCHED_10 BossBar ({@code §a§lThạch Thần Cổ Đại - Hộ Vệ Jungle Ziggurat}) with strict
 *       16-block enter / 20-block exit + LineOfSight / Arena visibility gate (zero distance spam).</li>
 *   <li>Combat Skills (1 Phase):
 *       <ul>
 *         <li>Stone Slam (Basic Melee): 16 physical damage + heavy 4-block knockback.</li>
 *         <li>All-Range Boulder Throw (CD 10–12s, 0..24 blocks): 2.2s choreographed monolith lift &amp; throw spawning
 *             {@link ThrownBoulderEntity} (1.8f straight slam &le; 4b / 1.4f arc &gt; 4b; 18 dmg, 3.5b AoE, 10–15b super-knockback, 4s shield break).</li>
 *         <li>Rumble Shockwave (CD 10s): double-fist ground slam triggering a 5-block AoE shockwave (12 dmg, 3-block knockup, Slowness III 2s).</li>
 *         <li>Entangling Roots ({@link JungleSentinelRootGoal}, CD 14s): 1.0s chest-rune charge + stomp spawning 3D
 *             {@link EntanglingRootEntity} cages around players within 24b in the Boss Room, locking coordinates &amp; jumping for 3.0s
 *             and dealing 3.0 armor-piercing magic damage per second.</li>
 *       </ul>
 *   </li>
 *   <li>Jungle Ziggurat Arena Lock: seals the 33-block arched entrance with {@code iron_bars} + clinging {@code vine} + outer {@code barrier}
 *       on entry and unlocks the Sovereign Reward Chest ({@code chroniclekeeps:chests/jungle_ziggurat_reward}) on defeat.</li>
 * </ul>
 */
public class JungleSentinelEntity extends BaseDungeonBossEntity implements GeoEntity {
	// GeckoLib 4 RawAnimations (assets/chroniclekeeps/animations/entity/jungle_sentinel.animation.json)
	private static final RawAnimation GEO_IDLE          = RawAnimation.begin().thenLoop("animation.jungle_sentinel.idle");
	private static final RawAnimation GEO_WALK          = RawAnimation.begin().thenLoop("animation.jungle_sentinel.walk");
	private static final RawAnimation GEO_ATTACK_PUNCH  = RawAnimation.begin().thenPlay("animation.jungle_sentinel.attack_punch");
	private static final RawAnimation GEO_ATTACK_SLAM   = RawAnimation.begin().thenPlay("animation.jungle_sentinel.attack_slam");
	private static final RawAnimation GEO_BOULDER_THROW = RawAnimation.begin().thenPlay("animation.jungle_sentinel.boulder_throw");
	private static final RawAnimation GEO_ROOT_BIND     = RawAnimation.begin().thenPlay("animation.jungle_sentinel.root_bind");
	private static final RawAnimation GEO_DEATH         = RawAnimation.begin().thenPlayAndHold("animation.jungle_sentinel.death");

	// Synced Animation / Skill States
	public static final int ANIM_IDLE          = 0;
	public static final int ANIM_PUNCH         = 1;
	public static final int ANIM_QUAKE_SLAM    = 2;
	public static final int ANIM_ROOT_BIND     = 3;
	public static final int ANIM_BOULDER_THROW = 4;

	public static final int DUR_PUNCH          = 22;
	public static final int DUR_QUAKE_SLAM     = 32;
	public static final int DUR_ROOT_BIND      = 30;
	public static final int DUR_BOULDER_THROW  = 44; // 2.2 seconds exact choreography

	// #00FF88 Emerald Rune & Moss Dust Particles (package-accessible for JungleSentinelRootGoal)
	static final DustParticleOptions EMERALD_RUNE_DUST =
		new DustParticleOptions(new Vector3f(0.0f, 1.0f, 0.533f), 1.55f);
	private static final DustParticleOptions MOSS_SPORE_DUST =
		new DustParticleOptions(new Vector3f(0.32f, 0.58f, 0.18f), 1.15f);

	private static final EntityDataAccessor<Integer> DATA_ANIM_STATE =
		SynchedEntityData.defineId(JungleSentinelEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ANIM_START =
		SynchedEntityData.defineId(JungleSentinelEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_HOLDING_BOULDER =
		SynchedEntityData.defineId(JungleSentinelEntity.class, EntityDataSerializers.BOOLEAN);

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private int lastGeoActionStart = -1;
	private int lastGeoActionState = ANIM_IDLE;

	// Combat cooldowns (server-side)
	private int globalCooldown = 18;
	private int punchCooldown = 0;
	private int slamCooldown = 80;
	private int rootCooldown = 120;
	private int boulderCooldown = 60;

	// Jungle Ziggurat Arena Encounter Lock (persisted to NBT)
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

	public JungleSentinelEntity(EntityType<? extends Monster> type, Level level) {
		super(
			type,
			level,
			Component.translatable("bossbar.chroniclekeeps.jungle_sentinel"),
			BossEvent.BossBarColor.GREEN,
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
			if (activeAction == ANIM_QUAKE_SLAM || activeAction == ANIM_BOULDER_THROW || activeAction == ANIM_ROOT_BIND) {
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
				case ANIM_PUNCH -> state.setAndContinue(GEO_ATTACK_PUNCH);
				case ANIM_QUAKE_SLAM -> state.setAndContinue(GEO_ATTACK_SLAM);
				case ANIM_ROOT_BIND -> state.setAndContinue(GEO_ROOT_BIND);
				case ANIM_BOULDER_THROW -> state.setAndContinue(GEO_BOULDER_THROW);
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
			.add(Attributes.MAX_HEALTH, 320.0)
			.add(Attributes.ATTACK_DAMAGE, 16.0)
			.add(Attributes.MOVEMENT_SPEED, 0.22)
			.add(Attributes.ARMOR, 16.0)
			.add(Attributes.ARMOR_TOUGHNESS, 8.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
			.add(Attributes.FOLLOW_RANGE, 48.0)
			.add(Attributes.STEP_HEIGHT, 1.2);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ANIM_STATE, ANIM_IDLE);
		builder.define(DATA_ANIM_START, 0);
		builder.define(DATA_HOLDING_BOULDER, false);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new JungleSentinelRootGoal(this));
		this.goalSelector.addGoal(2, new JungleSentinelCombatGoal(this));
		this.goalSelector.addGoal(5, new ArenaPatrolGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 24.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				LivingEntity attacker = JungleSentinelEntity.this.getLastHurtByMob();
				if (attacker instanceof JungleSentinelEntity) {
					return false;
				}
				return super.canUse();
			}
		});
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	// =========================================================================
	// ARENA CONFIGURATION (CALLED BY JungleZigguratBossProcessor)
	// =========================================================================
	public void configureJungleZigguratArena(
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
	// ANIMATION & HELD BOULDER STATE HELPERS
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
		this.setHoldingBoulder(false);
	}

	public boolean isHoldingBoulder() {
		return this.entityData.get(DATA_HOLDING_BOULDER);
	}

	public void setHoldingBoulder(boolean holding) {
		this.entityData.set(DATA_HOLDING_BOULDER, holding);
	}

	public int getGlobalCooldown() {
		return this.globalCooldown;
	}

	public void setGlobalCooldown(int cooldown) {
		this.globalCooldown = cooldown;
	}

	public int getRootCooldown() {
		return this.rootCooldown;
	}

	public void setRootCooldown(int cooldown) {
		this.rootCooldown = cooldown;
	}

	// =========================================================================
	// ANCIENT STONE GOLEM DAMAGE MODIFIERS & IMMUNITIES
	// =========================================================================
	@Override
	public boolean hurt(DamageSource source, float amount) {
		if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			// -25% damage from projectiles / arrows
			if (source.is(DamageTypeTags.IS_PROJECTILE)) {
				amount *= 0.75f;
			}
			// +50% bonus damage from Pickaxes (ancient stone body weakness!)
			Entity attacker = source.getEntity();
			if (attacker instanceof LivingEntity livingAttacker) {
				ItemStack weapon = livingAttacker.getMainHandItem();
				if (weapon.is(ItemTags.PICKAXES) || weapon.getItem() instanceof PickaxeItem) {
					amount *= 1.50f;
					if (this.level() instanceof ServerLevel sl) {
						sl.sendParticles(
							new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSSY_COBBLESTONE.defaultBlockState()),
							this.getX(), this.getY() + 1.8, this.getZ(),
							12, 0.55, 0.65, 0.55, 0.14
						);
						sl.playSound(null, this.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 1.15f, 0.85f);
					}
				}
			}
		}
		return super.hurt(source, amount);
	}
	@Override
	public boolean canBeAffected(MobEffectInstance effect) {
		if (effect.getEffect() == MobEffects.POISON || effect.getEffect() == MobEffects.MOVEMENT_SLOWDOWN) {
			return false;
		}
		return super.canBeAffected(effect);
	}

	@Override
	public void makeStuckInBlock(BlockState state, Vec3 motionMultiplier) {
		if (state.is(Blocks.COBWEB) || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.VINE)) {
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
		// Gentle moss dust & spores drifting off the left-shoulder bonsai tree during idle/patrol
		if (this.isAlive() && this.tickCount % 7 == 0) {
			float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
			double leftX = Math.cos(yawRad) * 1.15;
			double leftZ = Math.sin(yawRad) * 1.15;
			this.level().addParticle(
				MOSS_SPORE_DUST,
				this.getX() + leftX + (this.random.nextDouble() - 0.5) * 0.5,
				this.getY() + 3.45 + this.random.nextDouble() * 0.35,
				this.getZ() + leftZ + (this.random.nextDouble() - 0.5) * 0.5,
				0.0, -0.025, 0.0
			);
			// Subtle emerald chest rune shimmer
			if (this.tickCount % 14 == 0) {
				double fx = this.getX() - Math.sin(yawRad) * 0.95;
				double fz = this.getZ() + Math.cos(yawRad) * 0.95;
				this.level().addParticle(
					EMERALD_RUNE_DUST,
					fx + (this.random.nextDouble() - 0.5) * 0.25,
					this.getY() + 2.25 + (this.random.nextDouble() - 0.5) * 0.2,
					fz + (this.random.nextDouble() - 0.5) * 0.25,
					0.0, 0.015, 0.0
				);
			}
		}

		// Heavy emerald surge while channeling Verdant Root Bind
		if (this.isAlive() && this.getAnimState() == ANIM_ROOT_BIND && this.tickCount % 2 == 0) {
			float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
			double fx = this.getX() - Math.sin(yawRad) * 1.05;
			double fz = this.getZ() + Math.cos(yawRad) * 1.05;
			for (int i = 0; i < 3; i++) {
				this.level().addParticle(
					EMERALD_RUNE_DUST,
					fx + (this.random.nextDouble() - 0.5) * 0.7,
					this.getY() + 2.25 + (this.random.nextDouble() - 0.5) * 0.5,
					fz + (this.random.nextDouble() - 0.5) * 0.7,
					(this.random.nextDouble() - 0.5) * 0.08, 0.06, (this.random.nextDouble() - 0.5) * 0.08
				);
			}
		}

		// Crumbling mossy stone rubble during death collapse
		if (this.deathTime > 0 && this.deathTime <= 20) {
			for (int i = 0; i < 4; i++) {
				this.level().addParticle(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSSY_STONE_BRICKS.defaultBlockState()),
					this.getRandomX(1.2), this.getY() + 0.8 + this.random.nextDouble() * 1.8, this.getRandomZ(1.2),
					(this.random.nextDouble() - 0.5) * 0.22, 0.14, (this.random.nextDouble() - 0.5) * 0.22
				);
				this.level().addParticle(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSS_BLOCK.defaultBlockState()),
					this.getRandomX(1.1), this.getY() + 1.0 + this.random.nextDouble() * 1.5, this.getRandomZ(1.1),
					(this.random.nextDouble() - 0.5) * 0.16, 0.10, (this.random.nextDouble() - 0.5) * 0.16
				);
			}
		}
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();

		if (this.globalCooldown > 0) this.globalCooldown--;
		if (this.punchCooldown > 0) this.punchCooldown--;
		if (this.slamCooldown > 0) this.slamCooldown--;
		if (this.rootCooldown > 0) this.rootCooldown--;
		if (this.boulderCooldown > 0) this.boulderCooldown--;

		if (this.tickCount % 5 == 0) {
			if (this.hasArena && this.tickCount % 20 == 0 && pruneDuplicateArenaBoss()) {
				return;
			}
			if (this.hasArena) {
				tickJungleZigguratArenaLock();
			}
		}
	}

	/**
	 * Self-healing guard ensuring strictly ONE Jungle Sentinel Boss can ever occupy the same Jungle Ziggurat
	 * boss arena (deterministically retains the lowest UUID).
	 */
	private boolean pruneDuplicateArenaBoss() {
		if (!(this.level() instanceof ServerLevel sl)) return false;
		AABB arenaBox = new AABB(
			this.arenaMin.getX() - 4.0, this.arenaMin.getY() - 4.0, this.arenaMin.getZ() - 4.0,
			this.arenaMax.getX() + 5.0, this.arenaMax.getY() + 5.0, this.arenaMax.getZ() + 5.0
		);
		List<JungleSentinelEntity> peers = sl.getEntitiesOfClass(JungleSentinelEntity.class, arenaBox, JungleSentinelEntity::isAlive);
		if (peers.size() <= 1) {
			return false;
		}
		for (JungleSentinelEntity other : peers) {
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
	// JUNGLE ZIGGURAT ARENA LOCK (iron_bars + vine + barrier) & REWARD CHEST
	// =========================================================================
	private void tickJungleZigguratArenaLock() {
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
				sl.sendParticles(EMERALD_RUNE_DUST, sample.getX() + 0.5, sample.getY() + 0.5, sample.getZ() + 0.5, 3, 0.3, 0.3, 0.3, 0.01);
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
			if (cur.isAir() || cur.is(Blocks.MOSSY_STONE_BRICKS) || cur.is(Blocks.IRON_BARS) || cur.is(Blocks.VINE)) {
				sl.setBlock(bp, Blocks.BARRIER.defaultBlockState(), 3);
			}
		}
		for (BlockPos bp : this.gateInnerBlocks) {
			BlockState cur = sl.getBlockState(bp);
			if (cur.isAir() || cur.is(Blocks.MOSSY_STONE_BRICKS) || cur.is(Blocks.VINE)) {
				sl.setBlock(bp, Blocks.IRON_BARS.defaultBlockState(), 3);
				sl.sendParticles(MOSS_SPORE_DUST, bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, 3, 0.25, 0.25, 0.25, 0.03);
			}
		}
		// Second pass: resolve IronBarsBlock neighbor connections seamlessly across the entire archway
		for (BlockPos bp : this.gateInnerBlocks) {
			BlockState cur = sl.getBlockState(bp);
			if (cur.is(Blocks.IRON_BARS)) {
				BlockState connected = Block.updateFromNeighbourShapes(cur, sl, bp);
				if (connected != cur) {
					sl.setBlock(bp, connected, 3);
				}
			}
		}
		// Drape clinging jungle vines along the archway stone jambs & upper arch on the arena-facing side
		this.gateVineBlocks.clear();
		Direction inwardDir = this.rewardChestFacing.getOpposite();
		List<BlockPos> sortedInner = new ArrayList<>(this.gateInnerBlocks);
		sortedInner.sort((a, b) -> Integer.compare(b.getY(), a.getY()));
		for (BlockPos bp : sortedInner) {
			BlockPos vinePos = bp.relative(inwardDir);
			if (!sl.getBlockState(vinePos).isAir()) {
				continue;
			}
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
			sl.setBlock(this.rewardChestPos, Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), 3);
		}

		sl.playSound(null, this.arenaCenter, SoundEvents.IRON_DOOR_CLOSE, SoundSource.HOSTILE, 1.5f, 0.55f);
		sl.playSound(null, this.arenaCenter, SoundEvents.VINE_PLACE, SoundSource.HOSTILE, 1.6f, 0.65f);
		for (ServerPlayer p : challengers) {
			p.displayClientMessage(
				Component.translatable("message.chroniclekeeps.jungle_ziggurat.arena_locked").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
				true
			);
		}
	}

	private void releaseArenaLock(ServerLevel sl, boolean unlockVictoryChest) {
		this.arenaLocked = false;
		for (BlockPos bp : this.gateVineBlocks) {
			if (sl.getBlockState(bp).is(Blocks.VINE)) {
				sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
				sl.sendParticles(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.VINE.defaultBlockState()),
					bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5,
					5, 0.25, 0.25, 0.25, 0.08
				);
			}
		}
		this.gateVineBlocks.clear();
		for (BlockPos bp : this.gateInnerBlocks) {
			BlockState cur = sl.getBlockState(bp);
			if (cur.is(Blocks.IRON_BARS) || cur.is(Blocks.MOSSY_STONE_BRICKS) || cur.is(Blocks.CHISELED_STONE_BRICKS) || cur.is(Blocks.VINE) || cur.is(Blocks.BARRIER)) {
				sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
				sl.sendParticles(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.IRON_BARS.defaultBlockState()),
					bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5,
					6, 0.28, 0.28, 0.28, 0.09
				);
			}
		}
		for (BlockPos bp : this.gateOuterBlocks) {
			BlockState cur = sl.getBlockState(bp);
			if (cur.is(Blocks.BARRIER) || cur.is(Blocks.MOSSY_STONE_BRICKS) || cur.is(Blocks.IRON_BARS) || cur.is(Blocks.VINE)) {
				sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
			}
		}

		if (unlockVictoryChest && this.rewardChestPos != null) {
			BlockState chestState = Blocks.CHEST.defaultBlockState()
				.setValue(ChestBlock.FACING, this.rewardChestFacing);
			sl.setBlock(this.rewardChestPos, chestState, 3);
			if (sl.getBlockEntity(this.rewardChestPos) instanceof ChestBlockEntity chestBe) {
				chestBe.setLootTable(ModLootTables.JUNGLE_ZIGGURAT_REWARD, sl.random.nextLong());
				chestBe.setChanged();
			}
			sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.rewardChestPos.getX() + 0.5, this.rewardChestPos.getY() + 0.9, this.rewardChestPos.getZ() + 0.5, 24, 0.55, 0.75, 0.55, 0.08);
			sl.sendParticles(EMERALD_RUNE_DUST, this.rewardChestPos.getX() + 0.5, this.rewardChestPos.getY() + 0.6, this.rewardChestPos.getZ() + 0.5, 26, 0.65, 0.65, 0.65, 0.04);
			sl.playSound(null, this.rewardChestPos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.05f);
			sl.playSound(null, this.arenaCenter, SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 1.45f, 0.70f);

			AABB announceBox = new AABB(this.arenaCenter).inflate(40.0);
			for (ServerPlayer p : sl.getEntitiesOfClass(ServerPlayer.class, announceBox)) {
				p.displayClientMessage(
					Component.translatable("message.chroniclekeeps.jungle_ziggurat.arena_unlocked").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
					false
				);
			}
		}
	}

	@Override
	public void die(DamageSource source) {
		this.setHoldingBoulder(false);
		super.die(source);
		if (this.level() instanceof ServerLevel sl) {
			if (this.hasArena) {
				releaseArenaLock(sl, true);
			}
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSSY_STONE_BRICKS.defaultBlockState()),
				this.getX(), this.getY() + 1.6, this.getZ(),
				70, 1.3, 1.2, 1.3, 0.18
			);
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSS_BLOCK.defaultBlockState()),
				this.getX(), this.getY() + 1.5, this.getZ(),
				45, 1.4, 1.1, 1.4, 0.14
			);
			sl.sendParticles(EMERALD_RUNE_DUST, this.getX(), this.getY() + 2.0, this.getZ(), 32, 0.9, 0.9, 0.9, 0.08);
			this.playSound(SoundEvents.STONE_BREAK, 1.5f, 0.58f);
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
	// ANCIENT STONE COLOSSUS SOUNDS
	// =========================================================================
	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.WARDEN_AMBIENT;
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
		this.playSound(SoundEvents.IRON_GOLEM_STEP, 0.85f, 0.62f);
	}

	@Override
	public float getVoicePitch() {
		return 0.60f;
	}

	// =========================================================================
	// SINGLE-PHASE ANCIENT GOLEM COMBAT AI GOAL
	// =========================================================================
	private static final class JungleSentinelCombatGoal extends Goal {
		private final JungleSentinelEntity boss;
		private int activeSkill = ANIM_IDLE;
		private int skillTick = 0;
		private boolean impactDone = false;
		private Vec3 lockedTargetPos = Vec3.ZERO;

		JungleSentinelCombatGoal(JungleSentinelEntity boss) {
			this.boss = boss;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
		}

		@Override
		public boolean canUse() {
			if (this.boss.getAnimState() == ANIM_ROOT_BIND) {
				return false;
			}
			LivingEntity target = this.boss.getTarget();
			return target != null && target.isAlive();
		}

		@Override
		public boolean canContinueToUse() {
			if (this.activeSkill != ANIM_IDLE) return true;
			if (this.boss.getAnimState() == ANIM_ROOT_BIND) return false;
			LivingEntity target = this.boss.getTarget();
			return target != null && target.isAlive();
		}

		@Override
		public void stop() {
			this.activeSkill = ANIM_IDLE;
			this.skillTick = 0;
			this.impactDone = false;
			this.boss.setHoldingBoulder(false);
			if (this.boss.getAnimState() != ANIM_ROOT_BIND) {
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

			this.boss.getLookControl().setLookAt(target, 28.0f, 28.0f);
			double distSq = this.boss.distanceToSqr(target);
			boolean hasLos = this.boss.hasLineOfSight(target);

			if (this.boss.globalCooldown <= 0) {
				// 1. SPECIAL: All-Range Boulder Throw (CD 10-12s, ALL distances 0..24 blocks including point-blank!)
				if (this.boss.boulderCooldown <= 0 && distSq <= 24.0 * 24.0 && (hasLos || distSq <= 5.0 * 5.0)) {
					startSkill(ANIM_BOULDER_THROW, target);
					return;
				}
				// 2. Rumble Shockwave (CD 10s = 200t): close range <= 6.5b
				if (this.boss.slamCooldown <= 0 && distSq <= 6.5 * 6.5) {
					startSkill(ANIM_QUAKE_SLAM, target);
					return;
				}
				// 3. Stone Slam (Basic melee <= 4.8b): 16 dmg + 4-block knockback (Skill 3 Root handled by JungleSentinelRootGoal)
				if (this.boss.punchCooldown <= 0 && distSq <= 4.8 * 4.8) {
					startSkill(ANIM_PUNCH, target);
					return;
				}
			}

			// Steady lumbering pursuit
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

			if (skill == ANIM_QUAKE_SLAM) {
				this.boss.playSound(SoundEvents.RAVAGER_ROAR, 1.15f, 0.56f);
			} else if (skill == ANIM_BOULDER_THROW) {
				this.boss.playSound(SoundEvents.STONE_BREAK, 1.35f, 0.58f);
			}
		}

		private void tickActiveSkill(@Nullable LivingEntity target) {
			this.skillTick++;
			if (target != null && target.isAlive()) {
				this.boss.getLookControl().setLookAt(target, 30.0f, 30.0f);
			}

			switch (this.activeSkill) {
				case ANIM_PUNCH -> tickPunch(target);
				case ANIM_QUAKE_SLAM -> tickQuakeSlam();
				case ANIM_BOULDER_THROW -> tickBoulderThrow(target);
				default -> finishSkill(14);
			}
		}

		private void tickPunch(@Nullable LivingEntity target) {
			if (this.skillTick == 11 && !this.impactDone) {
				this.impactDone = true;
				this.boss.playSound(SoundEvents.IRON_GOLEM_ATTACK, 1.35f, 0.72f);
				if (target != null && target.isAlive() && this.boss.distanceToSqr(target) <= 5.4 * 5.4) {
					float dmg = (float) this.boss.getAttributeValue(Attributes.ATTACK_DAMAGE);
					if (target.hurt(this.boss.damageSources().mobAttack(this.boss), dmg)) {
						// Heavy 4-block knockback
						Vec3 push = target.position().subtract(this.boss.position());
						double horiz = Math.max(0.15, Math.hypot(push.x, push.z));
						target.push((push.x / horiz) * 1.55, 0.42, (push.z / horiz) * 1.55);
						target.hurtMarked = true;
						if (this.boss.level() instanceof ServerLevel sl) {
							sl.sendParticles(
								new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSSY_STONE_BRICKS.defaultBlockState()),
								target.getX(), target.getY() + 1.0, target.getZ(),
								16, 0.45, 0.45, 0.45, 0.14
							);
						}
					}
				}
			}
			if (this.skillTick >= DUR_PUNCH) {
				this.boss.punchCooldown = 26;
				finishSkill(12);
			}
		}

		private void tickQuakeSlam() {
			// Rumble Shockwave: impact at tick 17 (0.85s peak of attack_slam animation)
			if (this.skillTick == 17 && !this.impactDone) {
				this.impactDone = true;
				if (this.boss.level() instanceof ServerLevel sl) {
					double radius = 5.0;
					AABB area = this.boss.getBoundingBox().inflate(radius, 2.6, radius);
					List<LivingEntity> victims = sl.getEntitiesOfClass(
						LivingEntity.class,
						area,
						e -> e.isAlive() && e != this.boss && !(e instanceof JungleSentinelEntity)
							&& e.distanceToSqr(this.boss) <= radius * radius
					);
					for (LivingEntity victim : victims) {
						// 12.0 AoE damage + 3-block vertical knockup + Slowness III for 2.0s (40 ticks)
						victim.hurt(this.boss.damageSources().mobAttack(this.boss), 12.0f);
						Vec3 away = victim.position().subtract(this.boss.position());
						double horiz = Math.max(0.2, Math.hypot(away.x, away.z));
						victim.push((away.x / horiz) * 0.95, 0.82, (away.z / horiz) * 0.95);
						victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2, false, true, true));
						victim.hurtMarked = true;
					}

					// Radial ground shockwave ring of shattering temple bricks & moss
					for (int ring = 1; ring <= 5; ring++) {
						int pts = ring * 8;
						for (int i = 0; i < pts; i++) {
							double ang = (Math.PI * 2.0 * i) / pts;
							double px = this.boss.getX() + Math.cos(ang) * ring;
							double pz = this.boss.getZ() + Math.sin(ang) * ring;
							sl.sendParticles(
								new BlockParticleOption(ParticleTypes.BLOCK,
									(i % 3 == 0 ? Blocks.MOSS_BLOCK : Blocks.MOSSY_STONE_BRICKS).defaultBlockState()),
								px, this.boss.getY() + 0.2, pz,
								2, 0.18, 0.25, 0.18, 0.18
							);
						}
					}
					sl.sendParticles(EMERALD_RUNE_DUST, this.boss.getX(), this.boss.getY() + 0.6, this.boss.getZ(), 24, 2.2, 0.4, 2.2, 0.04);
					sl.playSound(null, this.boss.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.35f, 0.62f);
					sl.playSound(null, this.boss.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 1.6f, 0.55f);
				}
			}
			if (this.skillTick >= DUR_QUAKE_SLAM) {
				this.boss.slamCooldown = 200; // 10 seconds
				finishSkill(18);
			}
		}

		/**
		 * SPECIAL: All-Range Boulder Throw (2.2s = 44 ticks, triggers at ALL ranges 0..24 blocks).
		 * <ul>
		 *   <li>0.0s–1.0s (ticks 1..20): crouches, reveals {@code held_boulder}, rips boulder from earth with rock/dirt shatter.</li>
		 *   <li>1.0s–1.5s (ticks 21..29): holds boulder overhead tracking target, chest rune pulses emerald telegraph.</li>
		 *   <li>1.5s (tick 30): hides {@code held_boulder}, spawns {@link ThrownBoulderEntity}:
		 *       close (&le; 4b) = 1.8f straight meteor smash; far (&gt; 4b) = 1.4f parabolic arc.</li>
		 *   <li>1.5s–2.2s (ticks 31..44): follow-through recovery, CD = 10–12 seconds (200–240 ticks).</li>
		 * </ul>
		 */
		private void tickBoulderThrow(@Nullable LivingEntity target) {
			if (target != null && target.isAlive()) {
				this.lockedTargetPos = target.position();
				// Smoothly align body yaw toward target during lift & hold (ticks 1..30)
				if (this.skillTick <= 30) {
					double dx = target.getX() - this.boss.getX();
					double dz = target.getZ() - this.boss.getZ();
					float targetYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
					this.boss.setYRot(Mth.rotLerp(0.28f, this.boss.getYRot(), targetYaw));
					this.boss.yBodyRot = this.boss.getYRot();
					this.boss.yHeadRot = this.boss.getYRot();
				}
			}

			// Reveal held_boulder bone in hands at start of earth-rip phase
			if (this.skillTick == 2) {
				this.boss.setHoldingBoulder(true);
			}

			// 0.0s–1.0s (ticks 2..20): ripping giant mossy boulder from the ground with stone & dirt debris
			if (this.skillTick >= 2 && this.skillTick <= 20 && this.boss.level() instanceof ServerLevel sl) {
				if (this.skillTick % 2 == 0) {
					float yawRad = this.boss.yBodyRot * Mth.DEG_TO_RAD;
					double fx = this.boss.getX() - Math.sin(yawRad) * 1.45;
					double fz = this.boss.getZ() + Math.cos(yawRad) * 1.45;
					double liftY = this.boss.getY() + 0.3 + (this.skillTick / 20.0) * 2.5;
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSSY_COBBLESTONE.defaultBlockState()),
						fx, liftY, fz,
						8, 0.48, 0.36, 0.48, 0.14
					);
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState()),
						fx, this.boss.getY() + 0.25, fz,
						6, 0.55, 0.25, 0.55, 0.12
					);
				}
				if (this.skillTick == 10 || this.skillTick == 18) {
					sl.playSound(null, this.boss.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 1.35f, 0.55f);
				}
			}

			// 1.0s–1.5s (ticks 21..29): holding boulder overhead — emerald rune flare telegraph
			if (this.skillTick >= 21 && this.skillTick <= 29 && this.boss.level() instanceof ServerLevel sl) {
				if (this.skillTick == 21) {
					sl.playSound(null, this.boss.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.15f, 0.52f);
				}
				if (this.skillTick % 2 == 1) {
					float yawRad = this.boss.yBodyRot * Mth.DEG_TO_RAD;
					double fx = this.boss.getX() - Math.sin(yawRad) * 1.0;
					double fz = this.boss.getZ() + Math.cos(yawRad) * 1.0;
					sl.sendParticles(EMERALD_RUNE_DUST, fx, this.boss.getY() + 2.35, fz, 6, 0.45, 0.45, 0.45, 0.04);
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSSY_COBBLESTONE.defaultBlockState()),
						this.boss.getX(), this.boss.getY() + 3.8, this.boss.getZ(),
						5, 0.45, 0.3, 0.45, 0.08
					);
				}
			}

			// 1.5s (tick 30): HIDE held_boulder & HURL ThrownBoulderEntity (dual-range ballistics!)
			if (this.skillTick == 30 && !this.impactDone) {
				this.impactDone = true;
				this.boss.setHoldingBoulder(false);
				if (this.boss.level() instanceof ServerLevel sl) {
					Vec3 rawTargetPos = (target != null && target.isAlive()) ? target.position() : this.lockedTargetPos;
					double distToTarget = this.boss.position().distanceTo(rawTargetPos);

					ThrownBoulderEntity boulder = new ThrownBoulderEntity(sl, this.boss, ThrownBoulderEntity.IMPACT_DAMAGE);
					float yawRad = this.boss.yBodyRot * Mth.DEG_TO_RAD;
					double sx = this.boss.getX() - Math.sin(yawRad) * 1.25;
					double sy = this.boss.getY() + 3.45;
					double sz = this.boss.getZ() + Math.cos(yawRad) * 1.25;
					boulder.setPos(sx, sy, sz);

					if (distToTarget <= 4.0) {
						// POINT-BLANK (<= 4 blocks): straight meteor slam directly into target/feet at 1.8f velocity!
						Vec3 slamPos = rawTargetPos.add(0.0, 0.35, 0.0);
						double dx = slamPos.x - sx;
						double dy = slamPos.y - sy;
						double dz = slamPos.z - sz;
						boulder.shoot(dx, dy, dz, 1.8f, 0.5f);
					} else {
						// MEDIUM / FAR (> 4 blocks): accurate parabolic arc at 1.4f velocity!
						double targetH = (target != null && target.isAlive()) ? target.getBbHeight() * 0.45 : 0.9;
						Vec3 aimPos = rawTargetPos.add(0.0, targetH, 0.0);
						double dx = aimPos.x - sx;
						double dz = aimPos.z - sz;
						double horiz = Math.hypot(dx, dz);
						double dy = (aimPos.y - sy) + horiz * 0.21;
						boulder.shoot(dx, dy, dz, 1.4f, 1.2f);
					}

					sl.addFreshEntity(boulder);
					sl.playSound(null, this.boss.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.HOSTILE, 1.65f, 0.52f);
					sl.playSound(null, this.boss.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 1.55f, 0.58f);
				}
			}

			if (this.skillTick >= DUR_BOULDER_THROW) {
				this.boss.setHoldingBoulder(false);
				this.boss.boulderCooldown = 200 + this.boss.random.nextInt(41); // 10–12 seconds (200–240 ticks)
				finishSkill(18);
			}
		}

		private void finishSkill(int nextGlobalCd) {
			this.activeSkill = ANIM_IDLE;
			this.skillTick = 0;
			this.impactDone = false;
			this.boss.setHoldingBoulder(false);
			this.boss.globalCooldown = nextGlobalCd;
			this.boss.endAnimState();
		}
	}

	/** Slow solemn patrol inside the Jungle Ziggurat sanctum when idle. */
	private static final class ArenaPatrolGoal extends Goal {
		private final JungleSentinelEntity boss;
		private int waitTicks = 50;

		ArenaPatrolGoal(JungleSentinelEntity boss) {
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


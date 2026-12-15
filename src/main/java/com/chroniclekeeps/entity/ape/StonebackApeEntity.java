package com.chroniclekeeps.entity.ape;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.EnumSet;
import java.util.List;

/**
 * REGULAR MOB (NOT A BOSS): Stoneback Ape — Vượn Lưng Đá ({@code chroniclekeeps:stoneback_ape}).
 *
 * <ul>
 *   <li>Completely isolated module ({@code com.chroniclekeeps.entity.ape}): extends vanilla {@link Monster}
 *       directly + {@link GeoEntity}, with ZERO {@code ServerBossEvent}, ZERO BossBar, and ZERO coupling
 *       to any existing boss, wyvern, or weapon classes.</li>
 *   <li>Strong regular beast stats: {@code 90 HP}, {@code 8.0 ATK}, {@code 4.0 Armor}, {@code 0.4} knockback
 *       resistance, compact hunched hitbox ({@code 1.6f x 1.75f}), immune to fall damage from tall trees.</li>
 *   <li><b>Tree-Only Climbing &amp; Canopy Vault:</b> climbs exclusively on {@code BlockTags.LOGS},
 *       {@code BlockTags.LEAVES}, and {@code Blocks.VINE} (never stone walls/buildings), vaults cleanly over
 *       overhanging leaf canopies ({@code vy = 0.54D}), perches on treetops for 8–15s, and pounces onto prey below.</li>
 *   <li><b>Forest Troop Spawning &amp; Cohesion:</b> spawns in 3–4 ape troops across dense jungles, dark forests,
 *       and old-growth mega-tree forests with a 200-block Ring Density Cap, shared {@code troopHomePos} (24b radius),
 *       and mutual troop defense within 20 blocks.</li>
 * </ul>
 */
public class StonebackApeEntity extends Monster implements GeoEntity {
	public static final float RENDER_SCALE      = 1.00f;
	public static final float HITBOX_WIDTH      = 1.60f;
	public static final float HITBOX_HEIGHT     = 1.75f;
	public static final float HITBOX_EYE_HEIGHT = 1.38f;

	public static final double TROOP_TERRITORY_RADIUS = 24.0;
	public static final double TROOP_ALERT_RADIUS     = 20.0;

	// Synced regular-mob attack actions
	public static final int ACTION_NONE            = 0;
	public static final int ACTION_KNUCKLE_SLAM    = 1;
	public static final int ACTION_ARM_SWIPE_LEFT  = 2;
	public static final int ACTION_ARM_SWIPE_RIGHT = 3;

	public static final int SLAM_WINDUP_TICKS      = 13;
	public static final int SLAM_IMPACT_TICK       = 17;
	public static final int SLAM_TOTAL_TICKS       = 32;

	public static final int SWIPE_WINDUP_TICKS     = 9;
	public static final int SWIPE_IMPACT_TICK      = 13;
	public static final int SWIPE_TOTAL_TICKS      = 26;

	private static final RawAnimation BASE_ANIM = RawAnimation.begin().thenLoop("animation.stoneback_ape.base");

	private static final EntityDataAccessor<Integer> DATA_ACTION_TYPE =
		SynchedEntityData.defineId(StonebackApeEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_NONCE =
		SynchedEntityData.defineId(StonebackApeEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> IS_CLIMBING_TREE =
		SynchedEntityData.defineId(StonebackApeEntity.class, EntityDataSerializers.BOOLEAN);

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	/** Shared territory spawn-group payload for a natural forest troop of 3–4 Stoneback Apes. */
	public static final class TroopSpawnGroupData implements SpawnGroupData {
		public final BlockPos troopHomePos;

		public TroopSpawnGroupData(BlockPos troopHomePos) {
			this.troopHomePos = troopHomePos.immutable();
		}
	}

	// Shared forest troop territory anchor (null for Spawn Egg / /summon)
	@Nullable
	private BlockPos troopHomePos = null;

	// Server-side combat & tree-climbing state
	private int actionTick = 0;
	private boolean actionImpactDone = false;
	private int swipeCooldown = 0;
	private int slamCooldown = 45;
	private boolean nextSwipeLeft = true;
	private int canopyVaultCooldown = 0;
	private int climbHoldTicks = 0;
	private int climbReengageCooldown = 0;
	private int climbStuckTicks = 0;
	private double lastClimbProgressY = Double.NaN;
	private int treePounceCooldown = 0;
	private boolean perchingOnTree = false;
	private int recentVaultTicks = 0;
	@Nullable
	private BlockPos lastVaultLandingPos = null;
	private final ApeMoveControl apeMoveControl;

	// =========================================================================
	// ZERO-ALLOCATION CLIENT SUB-TICK ANIMATION STATE (60+ FPS)
	// =========================================================================
	private double clientLastTimeSec = Double.NaN;
	private float clientLastDtSec = 0.0f;
	private float clientWalkBlend = 0.0f;
	private float clientRunBlend = 0.0f;
	private float clientWalkPhase = 0.0f;
	private float clientLastWalkPos = Float.NaN;
	private float clientClimbBlend = 0.0f;
	private float clientClimbPhase = 0.0f;
	private double clientLastClimbY = Double.NaN;
	private float clientDeathBlend = 0.0f;
	private float clientHeadYawDeg = 0.0f;
	private float clientHeadPitchDeg = 0.0f;
	private int clientTrackedNonce = -1;
	private float clientActionStartTicks = -1.0f;
	private int clientActionType = ACTION_NONE;

	public StonebackApeEntity(EntityType<? extends Monster> entityType, Level level) {
		super(entityType, level);
		this.xpReward = 18;
		this.apeMoveControl = new ApeMoveControl(this);
		this.moveControl = this.apeMoveControl;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 90.0)
			.add(Attributes.ATTACK_DAMAGE, 8.0)
			.add(Attributes.ATTACK_KNOCKBACK, 0.9)
			.add(Attributes.ARMOR, 4.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.4)
			.add(Attributes.MOVEMENT_SPEED, 0.29)
			.add(Attributes.FOLLOW_RANGE, 28.0)
			.add(Attributes.STEP_HEIGHT, 1.1);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ACTION_TYPE, ACTION_NONE);
		builder.define(DATA_ACTION_NONCE, 0);
		builder.define(IS_CLIMBING_TREE, false);
	}

	@Override
	protected PathNavigation createNavigation(Level level) {
		return new TreeClimberNavigation(this, level);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new ApeCombatGoal(this));
		this.goalSelector.addGoal(2, new TreeClimbAndPerchGoal(this));
		this.goalSelector.addGoal(4, new TroopPatrolGoal(this, 0.88));
		this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 10.0f));
		this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new TroopHurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(
			this,
			Player.class,
			10,
			true,
			false,
			living -> living instanceof Player p && !p.isCreative() && !p.isSpectator()
		));
	}

	// =========================================================================
	// FOREST TROOP SPAWNING (3–4 CON, 200-BLOCK RING CAP, DAY & NIGHT)
	// =========================================================================
	@Override
	public int getMaxSpawnClusterSize() {
		return StonebackApeSpawning.MAX_GROUP_SIZE;
	}

	/**
	 * Allows both daytime and nighttime natural forest spawning
	 * (vanilla Monster returns negative values under sunlight, rejecting daytime spawns).
	 */
	@Override
	public float getWalkTargetValue(BlockPos pos, LevelReader level) {
		return 0.0f;
	}

	/** Checks solid forest footing (DIRT/LEAVES) and unobstructed 1.6x1.75 hitbox space (zero trunk suffocation). */
	public static boolean isClearForestFooting(
		ServerLevelAccessor level,
		EntityType<StonebackApeEntity> type,
		BlockPos pos
	) {
		BlockState below = level.getBlockState(pos.below());
		if (!below.is(BlockTags.DIRT) && !below.is(BlockTags.LEAVES)) {
			return false;
		}
		AABB spawnBox = type.getSpawnAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
		return level.noCollision(spawnBox) && !level.containsAnyLiquid(spawnBox);
	}

	/**
	 * Validates a genuine DENSE &amp; GIANT-TREE FOREST spawn spot:
	 * <ul>
	 *   <li>Overworld only, natural forest footing ({@code DIRT} or {@code LEAVES}), unobstructed hitbox.</li>
	 *   <li>Requires dense canopy &amp; big trees: inside {@code 9x10x9} around {@code pos}, at least
	 *       {@code 6} {@code BlockTags.LOGS} blocks, {@code 10} {@code BlockTags.LEAVES} blocks, AND at least
	 *       one tall contiguous vertical trunk ({@code >= 6} logs high) within {@code ±5} blocks.</li>
	 *   <li>Strict 200-block Ring Density Cap (max 4 apes; forbids overlapping troops &gt; 24b away).</li>
	 * </ul>
	 */
	public static boolean isValidDenseGiantForestSpot(
		ServerLevelAccessor level,
		EntityType<StonebackApeEntity> type,
		BlockPos pos,
		boolean requireEmptyRegion
	) {
		if (level.getLevel().dimension() != Level.OVERWORLD) {
			return false;
		}
		if (StonebackApeSpawning.isInKillRespawnCooldown(level.getLevel(), pos)) {
			return false;
		}
		if (!isClearForestFooting(level, type, pos)) {
			return false;
		}

		// Require genuine dense & tall forest foliage/timber (rejects sparse trees / open plains)
		int logCount = 0;
		int leafCount = 0;
		boolean hasTallTrunk = false;
		BlockPos.MutableBlockPos scan = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos trunkProbe = new BlockPos.MutableBlockPos();

		for (int dx = -4; dx <= 4; dx++) {
			for (int dz = -4; dz <= 4; dz++) {
				int colMinLogY = Integer.MAX_VALUE;
				int colMaxLogY = Integer.MIN_VALUE;
				for (int dy = 0; dy <= 9; dy++) {
					scan.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
					BlockState st = level.getBlockState(scan);
					if (st.is(BlockTags.LOGS)) {
						logCount++;
						int sy = scan.getY();
						if (sy < colMinLogY) colMinLogY = sy;
						if (sy > colMaxLogY) colMaxLogY = sy;
					} else if (st.is(BlockTags.LEAVES)) {
						leafCount++;
					}
				}
				if (!hasTallTrunk && colMinLogY != Integer.MAX_VALUE) {
					int topY = colMaxLogY;
					while (topY < pos.getY() + 18 && topY < level.getMaxBuildHeight() - 4
						&& level.getBlockState(trunkProbe.set(pos.getX() + dx, topY + 1, pos.getZ() + dz)).is(BlockTags.LOGS)) {
						topY++;
					}
					if ((topY - colMinLogY + 1) >= 6) {
						hasTallTrunk = true;
					}
				}
			}
		}
		if (logCount < 6 || leafCount < 10 || !hasTallTrunk) {
			return false;
		}

		// 200-block Ring Density Cap: max 4 apes in 200b radius; forbid any other troop (> 24b away) in 200b!
		AABB territoryBox = new AABB(pos).inflate(StonebackApeSpawning.TERRITORY_RING_RADIUS);
		List<StonebackApeEntity> nearby = level.getEntitiesOfClass(
			StonebackApeEntity.class,
			territoryBox,
			StonebackApeEntity::isAlive
		);
		if (requireEmptyRegion) {
			return nearby.isEmpty();
		}
		if (nearby.size() >= StonebackApeSpawning.MAX_GROUP_SIZE) {
			return false;
		}

		double cx = pos.getX() + 0.5;
		double cy = pos.getY();
		double cz = pos.getZ() + 0.5;
		double sameTroopSq = StonebackApeSpawning.SAME_TROOP_RADIUS * StonebackApeSpawning.SAME_TROOP_RADIUS;
		for (StonebackApeEntity other : nearby) {
			if (other.distanceToSqr(cx, cy, cz) > sameTroopSq) {
				return false;
			}
		}
		return true;
	}

	public static boolean checkForestTroopSpawnRules(
		EntityType<StonebackApeEntity> type,
		ServerLevelAccessor level,
		MobSpawnType spawnType,
		BlockPos pos,
		RandomSource random
	) {
		if (level.getDifficulty() == Difficulty.PEACEFUL) {
			return false;
		}
		if (spawnType == MobSpawnType.SPAWN_EGG || spawnType == MobSpawnType.COMMAND || spawnType == MobSpawnType.SPAWNER) {
			return true;
		}
		if (!isValidDenseGiantForestSpot(level, type, pos, false)) {
			return false;
		}
		// Moderate throttle when opening a brand-new troop naturally; subsequent troop members spawn full 3–4
		if (spawnType == MobSpawnType.NATURAL) {
			AABB checkBox = new AABB(pos).inflate(StonebackApeSpawning.SAME_TROOP_RADIUS);
			boolean isNewTroop = level.getEntitiesOfClass(StonebackApeEntity.class, checkBox, StonebackApeEntity::isAlive).isEmpty();
			if (isNewTroop && random.nextInt(2) != 0) {
				return false;
			}
		}
		return true;
	}

	@Override
	@Nullable
	public SpawnGroupData finalizeSpawn(
		ServerLevelAccessor level,
		DifficultyInstance difficulty,
		MobSpawnType spawnType,
		@Nullable SpawnGroupData spawnGroupData
	) {
		SpawnGroupData result = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);

		// Assign shared troopHomePos ONLY for natural/chunkgen spawns; keep Spawn Egg / /summon unmoved for testing
		if (spawnType == MobSpawnType.NATURAL || spawnType == MobSpawnType.CHUNK_GENERATION) {
			TroopSpawnGroupData troopData = (spawnGroupData instanceof TroopSpawnGroupData existing)
				? existing
				: new TroopSpawnGroupData(this.blockPosition());
			this.setTroopHomePos(troopData.troopHomePos);
			return troopData;
		}
		return result;
	}

	@Nullable
	public BlockPos getTroopHomePos() {
		return this.troopHomePos;
	}

	public boolean hasTroopHome() {
		return this.troopHomePos != null;
	}

	public void setTroopHomePos(@Nullable BlockPos pos) {
		this.troopHomePos = pos != null ? pos.immutable() : null;
	}

	// =========================================================================
	// TREE-ONLY CLIMBING & CANOPY VAULT (NEVER CLIMBS STONE WALLS/HOUSES)
	// =========================================================================
	public boolean isClimbingTree() {
		return this.entityData.get(IS_CLIMBING_TREE);
	}

	public void setClimbingTree(boolean climbing) {
		this.entityData.set(IS_CLIMBING_TREE, climbing);
	}

	@Override
	public boolean onClimbable() {
		return this.isClimbingTree();
	}

	@Override
	public boolean causeFallDamage(float fallDistance, float damageMultiplier, DamageSource source) {
		// Immune to fall damage so troops can leap freely from 15–25 block tall jungle/mega-taiga canopies
		return false;
	}

	@Override
	public int getMaxFallDistance() {
		// Since the ape takes zero fall damage, tell pathfinding it can cleanly step off tall tree canopies
		// (default vanilla value 3 traps wide mobs on treetops and causes endless spinning!).
		return 24;
	}

	private boolean isStandingOnTreeBlock() {
		BlockState below = this.level().getBlockState(this.blockPosition().below());
		return below.is(BlockTags.LOGS) || below.is(BlockTags.LEAVES);
	}

	private boolean isStandingOnElevatedTree() {
		if (!this.onGround() || !isStandingOnTreeBlock()) {
			return false;
		}
		BlockPos base = this.blockPosition();
		BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
		// Elevated if dirt/stone forest floor is at least 3 blocks below our current perch
		for (int dy = 1; dy <= 3; dy++) {
			probe.set(base.getX(), base.getY() - dy, base.getZ());
			BlockState st = this.level().getBlockState(probe);
			if (!st.isAir() && !st.is(BlockTags.LOGS) && !st.is(BlockTags.LEAVES) && !st.is(Blocks.VINE)) {
				return false;
			}
		}
		return true;
	}

	private void setPerchingOnTree(boolean perching) {
		this.perchingOnTree = perching;
	}

	private void stopAllMovement() {
		this.getNavigation().stop();
		this.apeMoveControl.stopMoving();
		Vec3 cur = this.getDeltaMovement();
		this.setDeltaMovement(0.0, Math.min(0.0, cur.y), 0.0);
	}

	private boolean hasRecentVaultLanding() {
		return this.recentVaultTicks > 0 && this.lastVaultLandingPos != null;
	}

	@Nullable
	private BlockPos getLastVaultLandingPos() {
		return this.lastVaultLandingPos;
	}

	private boolean isHeadingDownward() {
		LivingEntity target = this.getTarget();
		if (target != null && target.isAlive() && target.getY() < this.getY() - 2.0) {
			return true;
		}
		BlockPos navTarget = this.getNavigation().getTargetPos();
		return navTarget != null && !this.getNavigation().isDone() && navTarget.getY() < this.getY() - 2.0;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide) {
			return;
		}

		if (this.canopyVaultCooldown > 0) {
			this.canopyVaultCooldown--;
		}
		if (this.climbReengageCooldown > 0) {
			this.climbReengageCooldown--;
		}
		if (this.treePounceCooldown > 0) {
			this.treePounceCooldown--;
		}
		if (this.recentVaultTicks > 0) {
			this.recentVaultTicks--;
			if (this.recentVaultTicks == 0) {
				this.lastVaultLandingPos = null;
			}
		}

		if (!this.isAlive() || this.getActionType() != ACTION_NONE || this.perchingOnTree) {
			stopClimbingSmoothly(false);
			return;
		}

		boolean nearTree = hasClimbableTreeBlockNearby();
		boolean activelyMoving = this.zza > 0.01f || this.getMoveControl().hasWanted() || !this.getNavigation().isDone();
		boolean shouldClimb;

		if (this.climbReengageCooldown > 0 || isHeadingDownward()) {
			shouldClimb = false;
			this.climbHoldTicks = 0;
		} else if (this.horizontalCollision && activelyMoving
			&& (!this.onGround() ? nearTree : hasClimbableWallAtTorsoHeight())) {
			// Require a real torso-height tree wall when starting from ground so 1-block stepped leaves/logs
			// on treetops are simply walked over (STEP_HEIGHT 1.1) instead of triggering climb-spin jitter!
			shouldClimb = true;
			this.climbHoldTicks = 6;
		} else if (this.climbHoldTicks > 0 && nearTree && !this.onGround()) {
			this.climbHoldTicks--;
			shouldClimb = true;
		} else {
			this.climbHoldTicks = 0;
			shouldClimb = false;
		}

		if (this.isClimbingTree() != shouldClimb) {
			this.setClimbingTree(shouldClimb);
			if (!shouldClimb) {
				this.climbStuckTicks = 0;
				this.lastClimbProgressY = Double.NaN;
			}
		}

		if (shouldClimb) {
			this.fallDistance = 0.0f;

			// Track real vertical climbing progress to eliminate stuck/jitter loops under dense canopies!
			if (Double.isNaN(this.lastClimbProgressY) || this.getY() > this.lastClimbProgressY + 0.35) {
				this.lastClimbProgressY = this.getY();
				this.climbStuckTicks = 0;
			} else {
				this.climbStuckTicks++;
			}

			// Canopy Mantle / Vault: if overhanging leaves block the wide 1.6F head, vault cleanly onto
			// the nearest unobstructed canopy top instead of head-bonking repeatedly!
			if (this.canopyVaultCooldown <= 0 && (this.verticalCollision || this.climbStuckTicks >= 5)) {
				if (tryCanopyVaultOrMantle()) {
					return;
				}
			}

			// Anti-stuck watchdog: if still unable to gain height for 18 ticks (e.g., solid wood roof/interlocking trunk),
			// cleanly disengage climb and step slightly back from the trunk instead of vibrating!
			if (this.climbStuckTicks >= 18) {
				stopClimbingSmoothly(true);
				return;
			}

			// Lock facing smoothly toward tree trunk ONLY while ascending vertically (never snap yaw while standing on top!)
			if (!this.onGround()) {
				Vec3 hugDir = findTreeHugDirection();
				if (hugDir.horizontalDistanceSqr() > 0.04) {
					float trunkYaw = (float) (Mth.atan2(hugDir.z, hugDir.x) * Mth.RAD_TO_DEG) - 90.0f;
					float smoothYaw = Mth.approachDegrees(this.getYRot(), trunkYaw, 10.0f);
					this.setYRot(smoothYaw);
					this.yBodyRot = Mth.approachDegrees(this.yBodyRot, trunkYaw, 10.0f);
				}
			}
		}
	}

	/**
	 * Applies smooth, jitter-free climbing velocity INSIDE {@link #travel} (before collision resolution)
	 * so gravity never fights our climb velocity across ticks!
	 */
	@Override
	public void travel(Vec3 travelVector) {
		if (!this.level().isClientSide && this.isEffectiveAi() && this.isAlive() && this.isClimbingTree()) {
			Vec3 hugDir = findTreeHugDirection();
			Vec3 cur = this.getDeltaMovement();
			// Smoothly damp horizontal motion toward trunk and hold steady 0.24D climb ascent
			double nextVx = Mth.lerp(0.35, cur.x, hugDir.x * 0.11);
			double nextVz = Mth.lerp(0.35, cur.z, hugDir.z * 0.11);
			double nextVy = Mth.lerp(0.55, Math.max(0.0, cur.y), 0.24D);
			this.setDeltaMovement(nextVx, nextVy, nextVz);
			this.move(net.minecraft.world.entity.MoverType.SELF, this.getDeltaMovement());
			this.calculateEntityAnimation(false);
			return;
		}
		super.travel(travelVector);
	}

	private void stopClimbingSmoothly(boolean pushBackFromTrunk) {
		this.setClimbingTree(false);
		this.climbHoldTicks = 0;
		this.climbStuckTicks = 0;
		this.lastClimbProgressY = Double.NaN;
		if (pushBackFromTrunk) {
			this.climbReengageCooldown = 14;
			Vec3 hug = findTreeHugDirection();
			if (hug.horizontalDistanceSqr() > 0.04) {
				this.setDeltaMovement(-hug.x * 0.22, 0.08, -hug.z * 0.22);
				this.hurtMarked = true;
			}
		}
	}

	/**
	 * Checks within 1 block around/in front of the ape's torso for {@code BlockTags.LOGS},
	 * {@code BlockTags.LEAVES}, or {@code Blocks.VINE}. Strictly excludes stone, bricks, planks, etc.
	 */
	private boolean hasClimbableTreeBlockNearby() {
		AABB box = this.getBoundingBox();
		int minX = Mth.floor(box.minX - 0.65);
		int maxX = Mth.floor(box.maxX + 0.65);
		int minY = Mth.floor(box.minY + 0.35);
		int maxY = Mth.floor(box.maxY + 0.35);
		int minZ = Mth.floor(box.minZ - 0.65);
		int maxZ = Mth.floor(box.maxZ + 0.65);

		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int y = minY; y <= maxY; y++) {
			for (int x = minX; x <= maxX; x++) {
				for (int z = minZ; z <= maxZ; z++) {
					p.set(x, y, z);
					if (isTreeClimbBlock(this.level().getBlockState(p))) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/**
	 * Requires a genuine vertical tree wall at chest/head height ({@code >= minY + 1.05}) before initiating
	 * a climb from standing ground, so 1-block leaf/log steps on treetops never false-trigger climbing.
	 */
	private boolean hasClimbableWallAtTorsoHeight() {
		AABB box = this.getBoundingBox();
		int minX = Mth.floor(box.minX - 0.55);
		int maxX = Mth.floor(box.maxX + 0.55);
		int minY = Mth.floor(box.minY + 1.05);
		int maxY = Mth.floor(box.maxY + 0.25);
		int minZ = Mth.floor(box.minZ - 0.55);
		int maxZ = Mth.floor(box.maxZ + 0.55);

		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int y = minY; y <= maxY; y++) {
			for (int x = minX; x <= maxX; x++) {
				for (int z = minZ; z <= maxZ; z++) {
					p.set(x, y, z);
					if (isTreeClimbBlock(this.level().getBlockState(p))) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private static boolean isTreeClimbBlock(BlockState state) {
		return state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.is(Blocks.VINE);
	}

	private Vec3 findTreeHugDirection() {
		float yawRad = this.getYRot() * Mth.DEG_TO_RAD;
		Vec3 fwd = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		BlockPos ahead = BlockPos.containing(this.getX() + fwd.x * 1.15, this.getY() + 1.05, this.getZ() + fwd.z * 1.15);
		if (isTreeClimbBlock(this.level().getBlockState(ahead))) {
			return fwd;
		}
		// Pick the adjacent torso-height tree block best aligned with current facing (avoids fixed +X yaw snaps!)
		BlockPos base = this.blockPosition();
		int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
		Vec3 bestDir = Vec3.ZERO;
		double bestDot = -2.0;
		for (int[] d : dirs) {
			if (isTreeClimbBlock(this.level().getBlockState(base.offset(d[0], 1, d[1])))
				|| isTreeClimbBlock(this.level().getBlockState(base.offset(d[0] * 2, 1, d[1] * 2)))) {
				double dot = d[0] * fwd.x + d[1] * fwd.z;
				if (dot > bestDot) {
					bestDot = dot;
					bestDir = new Vec3(d[0], 0.0, d[1]);
				}
			}
		}
		return bestDir;
	}

	/**
	 * Smooth Canopy Vault / Foliage Mantle for the wide {@code 1.60F x 1.75F} hitbox:
	 * <ol>
	 *   <li>Detects overhanging {@code BlockTags.LEAVES} blocking the ape's head during climbing.</li>
	 *   <li>Finds the nearest verified unobstructed {@code 1.60x1.75} landing pad ({@code noCollision})
	 *       on top of the leaf canopy within {@code ±2} blocks horizontally and {@code +1..+4} vertically.</li>
	 *   <li>If path upward is clear (edge lip), leaps up ({@code vy = 0.54D} + forward thrust); if completely
	 *       roofed by thin {@code BlockTags.LEAVES} foliage, smoothly mantles up onto the clear canopy top
	 *       with leaf particles &amp; sound — eliminating infinite head-bonk jitter under Jungle/Dark Oak canopies!</li>
	 * </ol>
	 */
	private boolean tryCanopyVaultOrMantle() {
		AABB box = this.getBoundingBox();
		int headMinY = Mth.floor(box.maxY - 0.15);
		int headMaxY = Mth.floor(box.maxY + 0.65);

		BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
		BlockPos blockingLeaf = null;

		outer:
		for (int y = headMinY; y <= headMaxY; y++) {
			for (int x = Mth.floor(box.minX - 0.25); x <= Mth.floor(box.maxX + 0.25); x++) {
				for (int z = Mth.floor(box.minZ - 0.25); z <= Mth.floor(box.maxZ + 0.25); z++) {
					probe.set(x, y, z);
					if (this.level().getBlockState(probe).is(BlockTags.LEAVES)) {
						blockingLeaf = probe.immutable();
						break outer;
					}
				}
			}
		}

		if (blockingLeaf == null) {
			return false;
		}

		// Search nearest unobstructed 1.6x1.75 canopy-top landing spot above the blocking leaves
		BlockPos bestLanding = null;
		double bestDistSq = Double.MAX_VALUE;
		for (int dy = 1; dy <= 4; dy++) {
			int candY = blockingLeaf.getY() + dy;
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					int cx = blockingLeaf.getX() + dx;
					int cz = blockingLeaf.getZ() + dz;
					BlockPos cand = new BlockPos(cx, candY, cz);
					BlockState floor = this.level().getBlockState(cand.below());
					if (!floor.is(BlockTags.LEAVES) && !floor.is(BlockTags.LOGS)) {
						continue;
					}
					AABB fitBox = this.getType().getSpawnAABB(cx + 0.5, candY, cz + 0.5);
					if (!this.level().noCollision(fitBox)) {
						continue;
					}
					double dSq = this.distanceToSqr(cx + 0.5, candY, cz + 0.5);
					if (dSq < bestDistSq) {
						bestDistSq = dSq;
						bestLanding = cand;
					}
				}
			}
		}

		if (bestLanding == null) {
			return false;
		}

		double lx = bestLanding.getX() + 0.5;
		double ly = bestLanding.getY();
		double lz = bestLanding.getZ() + 0.5;
		Vec3 toLanding = new Vec3(lx - this.getX(), 0.0, lz - this.getZ());
		Vec3 horiz = toLanding.horizontalDistanceSqr() > 0.04 ? toLanding.normalize() : findTreeHugDirection();

		// Check if our current column directly overhead is blocked by leaves (roofed canopy vs open rim)
		AABB directLiftBox = box.move(0.0, Math.min(1.4, ly - this.getY()), 0.0);
		boolean roofedByLeaves = !this.level().noCollision(directLiftBox);

		this.setClimbingTree(false);
		this.climbHoldTicks = 0;
		this.climbStuckTicks = 0;
		this.lastClimbProgressY = Double.NaN;
		this.canopyVaultCooldown = 20;
		this.climbReengageCooldown = 16;
		this.lastVaultLandingPos = bestLanding.immutable();
		this.recentVaultTicks = 18;
		this.getNavigation().stop();
		this.apeMoveControl.stopMoving();

		if (roofedByLeaves) {
			// Smooth foliage mantle directly onto verified unobstructed canopy top + small settle hop
			this.moveTo(lx, ly + 0.05, lz, this.getYRot(), this.getXRot());
			this.setDeltaMovement(0.0, 0.22D, 0.0);
		} else {
			// Open leaf edge: clean athletic vault arc (vy = 0.54D + forward thrust)
			this.setDeltaMovement(horiz.x * 0.34D, 0.54D, horiz.z * 0.34D);
		}
		this.hurtMarked = true;

		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, blockingLeaf, SoundEvents.AZALEA_LEAVES_BREAK, SoundSource.HOSTILE, 0.80f, 0.85f);
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, sl.getBlockState(blockingLeaf)),
				blockingLeaf.getX() + 0.5, blockingLeaf.getY() + 0.8, blockingLeaf.getZ() + 0.5,
				12, 0.55, 0.25, 0.55, 0.08
			);
		}
		return true;
	}

	@Override
	public int getMaxHeadYRot() {
		return 42;
	}

	@Override
	public int getMaxHeadXRot() {
		return 24;
	}

	// =========================================================================
	// SERVER AI & COMBAT ACTION TIMING
	// =========================================================================
	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();

		if (this.swipeCooldown > 0) {
			this.swipeCooldown--;
		}
		if (this.slamCooldown > 0) {
			this.slamCooldown--;
		}

		int action = getActionType();
		if (action == ACTION_NONE) {
			return;
		}

		if (!this.isAlive()) {
			clearActionState();
			return;
		}

		this.actionTick++;
		LivingEntity target = this.getTarget();
		if (target != null && target.isAlive()) {
			boolean inWindup = (action == ACTION_KNUCKLE_SLAM && this.actionTick <= SLAM_WINDUP_TICKS)
				|| ((action == ACTION_ARM_SWIPE_LEFT || action == ACTION_ARM_SWIPE_RIGHT) && this.actionTick <= SWIPE_WINDUP_TICKS);
			if (inWindup) {
				faceEntitySmooth(target, 16.0f);
			}
		}

		if (action == ACTION_KNUCKLE_SLAM) {
			if (this.actionTick == 2 && this.level() instanceof ServerLevel sl) {
				sl.playSound(null, this.blockPosition(), SoundEvents.POLAR_BEAR_WARNING, SoundSource.HOSTILE, 0.95f, 0.62f);
			}
			if (this.actionTick == SLAM_IMPACT_TICK && !this.actionImpactDone) {
				this.actionImpactDone = true;
				executeKnuckleSlamImpact();
			}
			if (this.actionTick >= SLAM_TOTAL_TICKS) {
				clearActionState();
			}
		} else if (action == ACTION_ARM_SWIPE_LEFT || action == ACTION_ARM_SWIPE_RIGHT) {
			if (this.actionTick == SWIPE_IMPACT_TICK && !this.actionImpactDone) {
				this.actionImpactDone = true;
				executeArmSwipeImpact(action == ACTION_ARM_SWIPE_LEFT);
			}
			if (this.actionTick >= SWIPE_TOTAL_TICKS) {
				clearActionState();
			}
		} else {
			clearActionState();
		}
	}

	private void startAction(int actionType) {
		this.actionTick = 0;
		this.actionImpactDone = false;
		this.setClimbingTree(false);
		this.setPerchingOnTree(false);
		this.entityData.set(DATA_ACTION_TYPE, actionType);
		this.entityData.set(DATA_ACTION_NONCE, this.entityData.get(DATA_ACTION_NONCE) + 1);
		this.stopAllMovement();
	}

	private void clearActionState() {
		this.actionTick = 0;
		this.actionImpactDone = false;
		this.entityData.set(DATA_ACTION_TYPE, ACTION_NONE);
	}

	private void executeKnuckleSlamImpact() {
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}
		float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		Vec3 fwd = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		Vec3 impactCenter = this.position().add(fwd.scale(1.45));

		sl.playSound(null, BlockPos.containing(impactCenter), SoundEvents.IRON_GOLEM_DAMAGE, SoundSource.HOSTILE, 0.95f, 0.62f);
		sl.playSound(null, BlockPos.containing(impactCenter), SoundEvents.DEEPSLATE_BREAK, SoundSource.HOSTILE, 1.0f, 0.72f);

		BlockPos belowPos = BlockPos.containing(impactCenter.x, this.getY() - 0.25, impactCenter.z);
		BlockState groundState = sl.getBlockState(belowPos);
		if (groundState.isAir()) {
			groundState = Blocks.COBBLESTONE.defaultBlockState();
		}
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, groundState),
			impactCenter.x, this.getY() + 0.15, impactCenter.z,
			22, 1.15, 0.18, 1.15, 0.14
		);
		sl.sendParticles(
			ParticleTypes.POOF,
			impactCenter.x, this.getY() + 0.20, impactCenter.z,
			8, 0.95, 0.15, 0.95, 0.04
		);

		float baseDmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
		float slamDmg = baseDmg * 1.25f;
		AABB area = new AABB(impactCenter, impactCenter).inflate(2.75, 1.65, 2.75);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, area, this::isValidAttackTarget);

		for (LivingEntity victim : victims) {
			Vec3 toVictim = victim.position().subtract(this.position());
			Vec3 horiz = new Vec3(toVictim.x, 0.0, toVictim.z);
			double dist = horiz.length();
			if (dist > 3.55) {
				continue;
			}
			if (dist > 0.35 && horiz.normalize().dot(fwd) < -0.25) {
				continue;
			}
			if (victim.hurt(this.damageSources().mobAttack(this), slamDmg)) {
				Vec3 pushDir = dist > 0.05 ? horiz.normalize() : fwd;
				double kbResist = Math.max(0.0, 1.0 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
				Vec3 vel = victim.getDeltaMovement();
				victim.setDeltaMovement(
					vel.x + pushDir.x * 0.78 * kbResist,
					Math.max(vel.y, 0.38 * kbResist),
					vel.z + pushDir.z * 0.78 * kbResist
				);
				victim.hurtMarked = true;
			}
		}
	}

	private void executeArmSwipeImpact(boolean leftArm) {
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}
		float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		Vec3 fwd = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		Vec3 rightVec = new Vec3(-fwd.z, 0.0, fwd.x);
		Vec3 sweepDir = leftArm ? rightVec.scale(0.55).add(fwd.scale(0.85)).normalize()
			: rightVec.scale(-0.55).add(fwd.scale(0.85)).normalize();

		sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.95f, 0.58f);
		sl.playSound(null, this.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.HOSTILE, 0.70f, 0.78f);

		Vec3 swipePos = this.position().add(fwd.scale(1.55)).add(0.0, 1.05, 0.0);
		sl.sendParticles(ParticleTypes.SWEEP_ATTACK, swipePos.x, swipePos.y, swipePos.z, 1, 0.0, 0.0, 0.0, 0.0);

		float swipeDmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
		AABB area = this.getBoundingBox().inflate(2.35, 0.95, 2.35);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, area, this::isValidAttackTarget);

		for (LivingEntity victim : victims) {
			Vec3 toVictim = victim.position().subtract(this.position());
			Vec3 horiz = new Vec3(toVictim.x, 0.0, toVictim.z);
			double dist = horiz.length();
			if (dist > 3.25) {
				continue;
			}
			if (dist > 0.35 && horiz.normalize().dot(fwd) < 0.08) {
				continue;
			}
			if (victim.hurt(this.damageSources().mobAttack(this), swipeDmg)) {
				double kbResist = Math.max(0.0, 1.0 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
				Vec3 vel = victim.getDeltaMovement();
				victim.setDeltaMovement(
					vel.x + sweepDir.x * 0.62 * kbResist,
					Math.max(vel.y, 0.24 * kbResist),
					vel.z + sweepDir.z * 0.62 * kbResist
				);
				victim.hurtMarked = true;
			}
		}
	}

	private boolean isValidAttackTarget(LivingEntity entity) {
		if (!entity.isAlive() || entity == this || entity instanceof StonebackApeEntity) {
			return false;
		}
		if (entity instanceof Player player && (player.isCreative() || player.isSpectator())) {
			return false;
		}
		return !this.isAlliedTo(entity);
	}

	private void faceEntitySmooth(LivingEntity target, float maxTurnDeg) {
		double dx = target.getX() - this.getX();
		double dz = target.getZ() - this.getZ();
		if (dx * dx + dz * dz < 1.0E-4) {
			return;
		}
		float desiredYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
		float newYaw = Mth.approachDegrees(this.getYRot(), desiredYaw, maxTurnDeg);
		this.setYRot(newYaw);
		this.yBodyRot = Mth.approachDegrees(this.yBodyRot, desiredYaw, maxTurnDeg);
		this.yHeadRot = newYaw;
		this.getLookControl().setLookAt(target, 30.0f, 24.0f);
	}

	// =========================================================================
	// SOUNDS & NBT PERSISTENCE
	// =========================================================================
	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel serverLevel) {
			StonebackApeSpawning.recordKillCooldown(serverLevel, this.blockPosition(), this.troopHomePos);
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.POLAR_BEAR_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.RAVAGER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.RAVAGER_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState block) {
		if (this.isClimbingTree()) {
			this.playSound(SoundEvents.WOOD_STEP, 0.52f, 0.72f);
		} else {
			this.playSound(SoundEvents.POLAR_BEAR_STEP, 0.42f, 0.68f);
		}
	}

	@Override
	public float getVoicePitch() {
		return 0.62f + (this.random.nextFloat() - 0.5f) * 0.14f;
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putInt("SlamCooldown", this.slamCooldown);
		tag.putInt("SwipeCooldown", this.swipeCooldown);
		if (this.troopHomePos != null) {
			tag.putInt("TroopHomeX", this.troopHomePos.getX());
			tag.putInt("TroopHomeY", this.troopHomePos.getY());
			tag.putInt("TroopHomeZ", this.troopHomePos.getZ());
		}
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.slamCooldown = tag.getInt("SlamCooldown");
		this.swipeCooldown = tag.getInt("SwipeCooldown");
		if (tag.contains("TroopHomeX") && tag.contains("TroopHomeY") && tag.contains("TroopHomeZ")) {
			this.troopHomePos = new BlockPos(
				tag.getInt("TroopHomeX"),
				tag.getInt("TroopHomeY"),
				tag.getInt("TroopHomeZ")
			);
		} else {
			this.troopHomePos = null;
		}
		clearActionState();
		this.setClimbingTree(false);
	}

	// =========================================================================
	// GECKOLIB 4 CONTROLLER & CLIENT 60+ FPS ANIMATION ACCESSORS
	// =========================================================================
	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "base_controller", 0, state -> state.setAndContinue(BASE_ANIM)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}

	public int getActionType() {
		return this.entityData.get(DATA_ACTION_TYPE);
	}

	public int getActionNonce() {
		return this.entityData.get(DATA_ACTION_NONCE);
	}

	public static int getActionDurationTicks(int actionType) {
		return switch (actionType) {
			case ACTION_KNUCKLE_SLAM -> SLAM_TOTAL_TICKS;
			case ACTION_ARM_SWIPE_LEFT, ACTION_ARM_SWIPE_RIGHT -> SWIPE_TOTAL_TICKS;
			default -> 1;
		};
	}

	public float consumeClientDtSec(float partialTick) {
		double nowSec = SmoothAnimMath.exactTime(this.tickCount, partialTick) * 0.05;
		if (Double.isNaN(this.clientLastTimeSec)) {
			this.clientLastTimeSec = nowSec;
			this.clientLastDtSec = 0.0f;
			return 0.0f;
		}
		double delta = nowSec - this.clientLastTimeSec;
		this.clientLastTimeSec = nowSec;
		if (delta < 0.0 || delta > 0.5) {
			delta = 0.0;
		}
		this.clientLastDtSec = (float) delta;
		return this.clientLastDtSec;
	}

	public float stepClientWalkBlend(float target, float dtSec) {
		this.clientWalkBlend = SmoothAnimMath.expDamp(this.clientWalkBlend, target, 7.0f, dtSec);
		return this.clientWalkBlend;
	}

	public float stepClientRunBlend(float target, float dtSec) {
		this.clientRunBlend = SmoothAnimMath.expDamp(this.clientRunBlend, target, 6.0f, dtSec);
		return this.clientRunBlend;
	}

	/**
	 * Delta-integrated sub-tick knuckle-walk phase so walk/run frequency transitions NEVER cause phase jumps
	 * and heavy gorilla strides stay slow, weighty, and grounded at 60+ FPS.
	 */
	public float stepClientWalkPhase(float partialTick, float strideFreq) {
		float pos = this.walkAnimation.position(partialTick);
		if (Float.isNaN(this.clientLastWalkPos)) {
			this.clientLastWalkPos = pos;
			return this.clientWalkPhase;
		}
		float delta = pos - this.clientLastWalkPos;
		this.clientLastWalkPos = pos;
		if (delta > 0.0f && delta < 4.0f) {
			this.clientWalkPhase += delta * strideFreq;
		}
		return this.clientWalkPhase;
	}

	/**
	 * Smooth ~4-tick (~0.20s) exponential cross-fade between Walk/Idle and Climbing.
	 */
	public float stepClientClimbBlend(boolean climbing, float dtSec) {
		float target = climbing ? 1.0f : 0.0f;
		this.clientClimbBlend = SmoothAnimMath.expDamp(this.clientClimbBlend, target, 10.0f, dtSec);
		return this.clientClimbBlend;
	}

	/**
	 * Continuous sub-tick climbing cycle driven smoothly by real vertical altitude gain at a heavy, deliberate pace.
	 */
	public float stepClientClimbPhase(float partialTick, float dtSec, boolean climbing) {
		double exactY = Mth.lerp(partialTick, this.yo, this.getY());
		if (Double.isNaN(this.clientLastClimbY)) {
			this.clientLastClimbY = exactY;
		}
		double dy = exactY - this.clientLastClimbY;
		this.clientLastClimbY = exactY;
		if (climbing) {
			float absDy = (float) Mth.clamp(Math.abs(dy), 0.0, 0.6);
			if (absDy > 0.004f) {
				this.clientClimbPhase += Math.max(absDy * 1.28f, dtSec * 2.1f);
			}
		}
		return this.clientClimbPhase;
	}

	public float stepClientDeathBlend(float dtSec) {
		float target = this.isDeadOrDying() ? 1.0f : 0.0f;
		this.clientDeathBlend = SmoothAnimMath.expDamp(this.clientDeathBlend, target, 4.2f, dtSec);
		return this.clientDeathBlend;
	}

	public void stepClientHeadLook(float targetYawDeg, float targetPitchDeg, float dtSec) {
		this.clientHeadYawDeg = SmoothAnimMath.expDamp(this.clientHeadYawDeg, targetYawDeg, 6.5f, dtSec);
		this.clientHeadPitchDeg = SmoothAnimMath.expDamp(this.clientHeadPitchDeg, targetPitchDeg, 6.5f, dtSec);
	}

	public float getClientHeadYawDeg() {
		return this.clientHeadYawDeg;
	}

	public float getClientHeadPitchDeg() {
		return this.clientHeadPitchDeg;
	}

	public float sampleClientActionProgress(float partialTick) {
		int syncedType = getActionType();
		int syncedNonce = getActionNonce();
		float exactNow = (float) SmoothAnimMath.exactTime(this.tickCount, partialTick);

		if (syncedNonce != this.clientTrackedNonce) {
			this.clientTrackedNonce = syncedNonce;
			if (syncedType != ACTION_NONE) {
				this.clientActionType = syncedType;
				this.clientActionStartTicks = exactNow;
			} else {
				this.clientActionType = ACTION_NONE;
				this.clientActionStartTicks = -1.0f;
			}
		}

		if (this.clientActionType == ACTION_NONE || this.clientActionStartTicks < 0.0f) {
			return -1.0f;
		}
		float elapsed = exactNow - this.clientActionStartTicks;
		int dur = getActionDurationTicks(this.clientActionType);
		if (elapsed < 0.0f || elapsed >= dur) {
			if (syncedType == ACTION_NONE) {
				this.clientActionType = ACTION_NONE;
				this.clientActionStartTicks = -1.0f;
			}
			return -1.0f;
		}
		return SmoothAnimMath.progress(elapsed, (float) dur);
	}

	public int getClientActionType() {
		return this.clientActionType;
	}

	// =========================================================================
	// ANTI-SPIN MOVE CONTROL (ELIMINATES DY != 0 MICRO-ORBIT SPINNING!)
	// =========================================================================
	private static final class ApeMoveControl extends MoveControl {
		private final StonebackApeEntity ape;

		ApeMoveControl(StonebackApeEntity ape) {
			super(ape);
			this.ape = ape;
		}

		void stopMoving() {
			this.operation = Operation.WAIT;
			this.mob.setZza(0.0f);
			this.mob.setXxa(0.0f);
			this.mob.setSpeed(0.0f);
		}

		@Override
		public void tick() {
			if (this.operation == Operation.MOVE_TO) {
				double dx = this.wantedX - this.mob.getX();
				double dz = this.wantedZ - this.mob.getZ();
				double dy = this.wantedY - this.mob.getY();
				double horizDistSq = dx * dx + dz * dz;

				// Vanilla MoveControl checks (dx^2 + dy^2 + dz^2 < 2.5E-7), so whenever a target is
				// directly above or below the ape (|dy| > 0) with tiny dx/dz, vanilla overshoots and
				// snaps yaw 90°/tick — spinning in tight circles on top of tree blocks!
				if (horizDistSq < 0.09 || (this.ape.onGround() && Math.abs(dy) > 1.25 && horizDistSq < 0.42)) {
					stopMoving();
					return;
				}
			}
			super.tick();
		}
	}

	// =========================================================================
	// CUSTOM TREE CLIMBER NAVIGATION (REPLACES BUGGY WallClimberNavigation!)
	// =========================================================================
	/**
	 * Clean tree-climbing {@link GroundPathNavigation} that fixes vanilla {@code WallClimberNavigation}'s
	 * notorious spinning bugs:
	 * <ul>
	 *   <li>Always clears {@code climbTargetPos} on {@link #stop()} (vanilla leaks {@code pathToPosition} forever!).</li>
	 *   <li>Rejects degenerate 1-node self-paths that make wide {@code 1.60F} mobs orbit their own block corner.</li>
	 *   <li>Uses centered coordinates ({@code +0.5}) and an anti-spin stall guard when standing on tree blocks.</li>
	 * </ul>
	 */
	private static final class TreeClimberNavigation extends GroundPathNavigation {
		private final StonebackApeEntity ape;
		@Nullable
		private BlockPos climbTargetPos;
		private int climbTargetTicks;
		private int treeStallTicks;
		private double lastTreeCheckX = Double.NaN;
		private double lastTreeCheckZ = Double.NaN;

		TreeClimberNavigation(StonebackApeEntity ape, Level level) {
			super(ape, level);
			this.ape = ape;
		}

		@Override
		public void stop() {
			super.stop();
			this.climbTargetPos = null;
			this.climbTargetTicks = 0;
			this.treeStallTicks = 0;
			this.lastTreeCheckX = Double.NaN;
			this.lastTreeCheckZ = Double.NaN;
		}

		@Override
		public boolean moveTo(@Nullable Path newPath, double speed) {
			if (newPath != null && newPath.getNodeCount() <= 1) {
				Node end = newPath.getEndNode();
				if (end != null) {
					double dx = (end.x + 0.5) - this.mob.getX();
					double dz = (end.z + 0.5) - this.mob.getZ();
					double dy = Math.abs(end.y - this.mob.getY());
					if (dx * dx + dz * dz < 1.5 * 1.5 && dy < 1.5) {
						this.stop();
						return false;
					}
				}
			}
			this.climbTargetPos = null;
			this.climbTargetTicks = 0;
			return super.moveTo(newPath, speed);
		}

		@Override
		public boolean moveTo(Entity entity, double speed) {
			this.climbTargetPos = null;
			this.climbTargetTicks = 0;
			Path path = this.createPath(entity, 0);
			if (path != null) {
				return this.moveTo(path, speed);
			}
			// Engage direct climb-assist ONLY when chasing an elevated target near a climbable tree
			if (entity.getY() > this.mob.getY() + 1.5 && this.ape.hasClimbableTreeBlockNearby()) {
				this.climbTargetPos = entity.blockPosition().immutable();
				this.climbTargetTicks = 0;
				this.speedModifier = speed;
				return true;
			}
			return false;
		}

		@Override
		public void tick() {
			if (!this.isDone()) {
				super.tick();
				// Anti-spin stall guard when walking on narrow tree blocks (1x1 trunks / uneven leaf crowns):
				// if a path makes zero horizontal progress for 14 ticks on a tree block, abort cleanly instead of spinning!
				if (this.ape.onGround() && !this.ape.isClimbingTree() && this.ape.isStandingOnTreeBlock()) {
					if (Double.isNaN(this.lastTreeCheckX)) {
						this.lastTreeCheckX = this.mob.getX();
						this.lastTreeCheckZ = this.mob.getZ();
						this.treeStallTicks = 0;
					} else {
						double dx = this.mob.getX() - this.lastTreeCheckX;
						double dz = this.mob.getZ() - this.lastTreeCheckZ;
						if (dx * dx + dz * dz >= 0.45 * 0.45) {
							this.lastTreeCheckX = this.mob.getX();
							this.lastTreeCheckZ = this.mob.getZ();
							this.treeStallTicks = 0;
						} else if (++this.treeStallTicks >= 14) {
							this.ape.stopAllMovement();
						}
					}
				} else {
					this.treeStallTicks = 0;
					this.lastTreeCheckX = Double.NaN;
					this.lastTreeCheckZ = Double.NaN;
				}
				return;
			}

			if (this.climbTargetPos != null) {
				this.climbTargetTicks++;
				double tx = this.climbTargetPos.getX() + 0.5;
				double ty = this.climbTargetPos.getY();
				double tz = this.climbTargetPos.getZ() + 0.5;
				double dx = tx - this.mob.getX();
				double dz = tz - this.mob.getZ();
				double horizDistSq = dx * dx + dz * dz;
				double reach = Math.max(1.25, this.mob.getBbWidth() * 0.85);
				if (this.climbTargetTicks > 60
					|| horizDistSq <= reach * reach
					|| this.mob.getY() >= ty - 0.5
					|| !this.ape.hasClimbableTreeBlockNearby()) {
					this.climbTargetPos = null;
					this.climbTargetTicks = 0;
					return;
				}
				this.mob.getMoveControl().setWantedPosition(tx, ty, tz, this.speedModifier);
			}
		}
	}

	// =========================================================================
	// TROOP DEFENSE ALERT GOAL (HurtByTargetGoal + 20-block troop solidarity)
	// =========================================================================
	private static final class TroopHurtByTargetGoal extends HurtByTargetGoal {
		private final StonebackApeEntity ape;

		TroopHurtByTargetGoal(StonebackApeEntity ape) {
			super(ape);
			this.ape = ape;
			this.setAlertOthers(StonebackApeEntity.class);
		}

		@Override
		protected void alertOthers() {
			LivingEntity attacker = this.ape.getLastHurtByMob();
			if (attacker == null || !this.ape.isValidAttackTarget(attacker)) {
				return;
			}
			AABB troopBox = this.ape.getBoundingBox().inflate(TROOP_ALERT_RADIUS, 14.0, TROOP_ALERT_RADIUS);
			List<StonebackApeEntity> peers = this.ape.level().getEntitiesOfClass(
				StonebackApeEntity.class,
				troopBox,
				other -> other != this.ape && other.isAlive() && other.getTarget() == null && !other.isAlliedTo(attacker)
			);
			for (StonebackApeEntity peer : peers) {
				if (peer.distanceToSqr(this.ape) <= TROOP_ALERT_RADIUS * TROOP_ALERT_RADIUS) {
					this.alertOther(peer, attacker);
				}
			}
		}
	}

	// =========================================================================
	// KNUCKLE-WALKING COMBAT GOAL (WITH TREE PURSUIT & CANOPY AMBUSH POUNCE!)
	// =========================================================================
	private static final class ApeCombatGoal extends Goal {
		private final StonebackApeEntity ape;
		private int repathTicks = 0;

		ApeCombatGoal(StonebackApeEntity ape) {
			this.ape = ape;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = this.ape.getTarget();
			return target != null && target.isAlive() && this.ape.isValidAttackTarget(target);
		}

		@Override
		public boolean canContinueToUse() {
			LivingEntity target = this.ape.getTarget();
			return target != null && target.isAlive() && this.ape.isValidAttackTarget(target);
		}

		@Override
		public void start() {
			this.repathTicks = 0;
			this.ape.setAggressive(true);
		}

		@Override
		public void stop() {
			this.ape.setAggressive(false);
			this.ape.stopAllMovement();
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			LivingEntity target = this.ape.getTarget();
			if (target == null) {
				return;
			}

			if (this.ape.getActionType() != ACTION_NONE) {
				this.ape.getNavigation().stop();
				return;
			}

			double distSq = this.ape.distanceToSqr(target);
			double hdx = target.getX() - this.ape.getX();
			double hdz = target.getZ() - this.ape.getZ();
			double horizDistSq = hdx * hdx + hdz * hdz;
			double heightAboveTarget = this.ape.getY() - target.getY();
			boolean canSee = this.ape.getSensing().hasLineOfSight(target);
			this.ape.getLookControl().setLookAt(target, 30.0f, 24.0f);

			// Canopy Ambush Pounce: perched high on a tree (>= 3 blocks above prey) & prey within 10 blocks -> LEAP DOWN!
			if (canSee && heightAboveTarget >= 3.0 && horizDistSq <= 10.0 * 10.0 && horizDistSq >= 2.25
				&& this.ape.onGround() && this.ape.treePounceCooldown <= 0) {
				double hDist = Math.sqrt(horizDistSq);
				double leapSpeed = Mth.clamp(hDist * 0.085, 0.34, 0.68);
				this.ape.setPerchingOnTree(false);
				this.ape.climbReengageCooldown = 20;
				this.ape.faceEntitySmooth(target, 45.0f);
				this.ape.stopAllMovement();
				this.ape.setDeltaMovement((hdx / hDist) * leapSpeed, 0.36D, (hdz / hDist) * leapSpeed);
				this.ape.hurtMarked = true;
				this.ape.treePounceCooldown = 50;
				if (this.ape.level() instanceof ServerLevel sl) {
					sl.playSound(null, this.ape.blockPosition(), SoundEvents.POLAR_BEAR_WARNING, SoundSource.HOSTILE, 0.90f, 0.66f);
				}
				return;
			}

			// Target elevated on a tree/wooden pillar: actively press toward trunk ONLY when horizontally separated & near a tree!
			if (target.getY() > this.ape.getY() + 1.8 && horizDistSq <= 16.0 * 16.0
				&& horizDistSq >= 0.85 * 0.85 && this.ape.hasClimbableTreeBlockNearby()) {
				this.ape.getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), 1.18);
			}

			if (--this.repathTicks <= 0) {
				this.repathTicks = distSq > 64.0 ? 8 : 4;
				double chaseSpeed = distSq > 20.0 ? 1.28 : 1.15;
				this.ape.getNavigation().moveTo(target, chaseSpeed);
			}

			if (!canSee || this.ape.isClimbingTree()) {
				return;
			}

			// Heavy Knuckle Slam when ready and in range
			if (this.ape.slamCooldown <= 0 && distSq <= 3.35 * 3.35) {
				this.ape.slamCooldown = 85 + this.ape.random.nextInt(31);
				this.ape.swipeCooldown = Math.max(this.ape.swipeCooldown, 36);
				this.ape.startAction(ACTION_KNUCKLE_SLAM);
				return;
			}

			// Close-range alternating Heavy Arm Swipe
			if (this.ape.swipeCooldown <= 0 && distSq <= 2.95 * 2.95) {
				int swipeAction = this.ape.nextSwipeLeft ? ACTION_ARM_SWIPE_LEFT : ACTION_ARM_SWIPE_RIGHT;
				this.ape.nextSwipeLeft = !this.ape.nextSwipeLeft;
				this.ape.swipeCooldown = 30 + this.ape.random.nextInt(10);
				this.ape.startAction(swipeAction);
			}
		}
	}

	// =========================================================================
	// IDLE TREE CLIMB & CANOPY PERCH OBSERVATION GOAL (8–15s PERCH!)
	// =========================================================================
	private static final class TreeClimbAndPerchGoal extends Goal {
		private static final int PHASE_APPROACH = 0;
		private static final int PHASE_CLIMB    = 1;
		private static final int PHASE_PERCH    = 2;

		private final StonebackApeEntity ape;
		private int cooldownTicks = 100;
		private int phase = PHASE_APPROACH;
		private int phaseTicks = 0;
		private int climbNoProgressTicks = 0;
		private double bestClimbY = Double.NEGATIVE_INFINITY;
		private int perchDurationTicks = 200;
		private int perchAirTicks = 0;
		private float perchBaseYaw = 0.0f;
		private float perchLookYaw = 0.0f;
		@Nullable
		private BlockPos trunkBasePos = null;
		@Nullable
		private BlockPos canopyPerchPos = null;
		private boolean abortedStuck = false;

		TreeClimbAndPerchGoal(StonebackApeEntity ape) {
			this.ape = ape;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (this.ape.getTarget() != null || this.ape.getActionType() != ACTION_NONE) {
				return false;
			}
			if (--this.cooldownTicks > 0) {
				return false;
			}
			// Never try to start climbing another tree while already standing high up on a treetop!
			if (this.ape.isStandingOnElevatedTree()) {
				this.cooldownTicks = 80 + this.ape.random.nextInt(60);
				return false;
			}
			if (!findNearbyTallTree()) {
				this.cooldownTicks = 80 + this.ape.random.nextInt(60);
				return false;
			}
			return true;
		}

		@Override
		public boolean canContinueToUse() {
			if (this.ape.getTarget() != null || this.ape.getActionType() != ACTION_NONE) {
				return false;
			}
			if (this.trunkBasePos == null || this.canopyPerchPos == null) {
				return false;
			}
			if (this.abortedStuck) {
				return false;
			}
			return switch (this.phase) {
				case PHASE_APPROACH -> this.phaseTicks < 140;
				case PHASE_CLIMB    -> this.phaseTicks < 140 && this.climbNoProgressTicks < 26;
				case PHASE_PERCH    -> this.phaseTicks < this.perchDurationTicks && this.perchAirTicks < 15;
				default -> false;
			};
		}

		@Override
		public void start() {
			this.phase = PHASE_APPROACH;
			this.phaseTicks = 0;
			this.climbNoProgressTicks = 0;
			this.bestClimbY = this.ape.getY();
			this.abortedStuck = false;
			this.perchDurationTicks = 160 + this.ape.random.nextInt(141); // 8.0–15.0 seconds
			this.perchAirTicks = 0;
			this.perchBaseYaw = this.ape.getYRot();
			this.perchLookYaw = this.perchBaseYaw;
			this.ape.setPerchingOnTree(false);
			if (this.trunkBasePos != null) {
				this.ape.getNavigation().moveTo(
					this.trunkBasePos.getX() + 0.5,
					this.trunkBasePos.getY(),
					this.trunkBasePos.getZ() + 0.5,
					1.05
				);
			}
		}

		@Override
		public void stop() {
			this.ape.setPerchingOnTree(false);
			if (this.abortedStuck) {
				this.ape.stopClimbingSmoothly(true);
				this.ape.stopAllMovement();
				this.cooldownTicks = 70 + this.ape.random.nextInt(50);
			} else {
				boolean shouldLeapOff = this.phase == PHASE_PERCH
					&& this.ape.getTarget() == null
					&& this.canopyPerchPos != null
					&& this.trunkBasePos != null
					&& this.ape.getY() > this.trunkBasePos.getY() + 3.0;
				this.ape.stopAllMovement();
				// When leaving a high treetop perch calmly, face outward and leap smoothly toward troop territory
				if (shouldLeapOff) {
					Vec3 jumpDir;
					if (this.ape.hasTroopHome()) {
						BlockPos home = this.ape.getTroopHomePos();
						Vec3 toHome = new Vec3(home.getX() + 0.5 - this.ape.getX(), 0.0, home.getZ() + 0.5 - this.ape.getZ());
						jumpDir = toHome.horizontalDistanceSqr() > 4.0 ? toHome.normalize()
							: Vec3.directionFromRotation(0.0f, this.ape.random.nextFloat() * 360.0f);
					} else {
						jumpDir = Vec3.directionFromRotation(0.0f, this.ape.random.nextFloat() * 360.0f);
					}
					float leapYaw = (float) (Mth.atan2(jumpDir.z, jumpDir.x) * Mth.RAD_TO_DEG) - 90.0f;
					this.ape.setYRot(leapYaw);
					this.ape.yBodyRot = leapYaw;
					this.ape.climbReengageCooldown = 20;
					this.ape.setDeltaMovement(jumpDir.x * 0.42D, 0.34D, jumpDir.z * 0.42D);
					this.ape.hurtMarked = true;
				}
				this.cooldownTicks = 140 + this.ape.random.nextInt(160);
			}
			this.trunkBasePos = null;
			this.canopyPerchPos = null;
		}

		private void enterPerchPhase() {
			this.phase = PHASE_PERCH;
			this.phaseTicks = 0;
			this.perchAirTicks = 0;
			this.perchBaseYaw = this.ape.getYRot();
			this.perchLookYaw = this.perchBaseYaw;
			this.ape.setPerchingOnTree(true);
			this.ape.stopClimbingSmoothly(false);
			this.ape.stopAllMovement();
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			if (this.trunkBasePos == null || this.canopyPerchPos == null) {
				return;
			}
			this.phaseTicks++;

			if (this.phase == PHASE_APPROACH) {
				double dx = (this.trunkBasePos.getX() + 0.5) - this.ape.getX();
				double dz = (this.trunkBasePos.getZ() + 0.5) - this.ape.getZ();
				double hDistSq = dx * dx + dz * dz;
				if (hDistSq <= 2.35 * 2.35 || this.ape.isClimbingTree()) {
					this.phase = PHASE_CLIMB;
					this.phaseTicks = 0;
					this.ape.getNavigation().stop();
				} else if (this.phaseTicks % 15 == 0) {
					this.ape.getNavigation().moveTo(
						this.trunkBasePos.getX() + 0.5,
						this.trunkBasePos.getY(),
						this.trunkBasePos.getZ() + 0.5,
						1.05
					);
				}
			} else if (this.phase == PHASE_CLIMB) {
				// Stop pathfinder fighting MoveControl during vertical trunk climb (eliminates yaw jitter!)
				if (!this.ape.getNavigation().isDone()) {
					this.ape.getNavigation().stop();
				}

				// If Canopy Mantle just lifted us onto a clear leaf pad, sync target and let us settle smoothly
				// without MoveControl pushing us back off the landing pad!
				if (this.ape.hasRecentVaultLanding()) {
					BlockPos vaultPad = this.ape.getLastVaultLandingPos();
					if (vaultPad != null) {
						this.canopyPerchPos = vaultPad;
					}
					if (this.ape.onGround() && this.ape.isStandingOnTreeBlock()) {
						enterPerchPhase();
					}
					return;
				}

				// Check arrival on ANY high tree block (LOGS or LEAVES) BEFORE issuing any MoveControl call!
				boolean landedOnHighCanopy = this.ape.onGround()
					&& this.ape.isStandingOnTreeBlock()
					&& (this.ape.getY() >= this.canopyPerchPos.getY() - 1.5
						|| this.ape.getY() >= this.trunkBasePos.getY() + 4.0);
				if (landedOnHighCanopy) {
					enterPerchPhase();
					return;
				}

				if (this.ape.getY() > this.bestClimbY + 0.35) {
					this.bestClimbY = this.ape.getY();
					this.climbNoProgressTicks = 0;
				} else {
					this.climbNoProgressTicks++;
					if (this.climbNoProgressTicks >= 24) {
						this.abortedStuck = true;
						return;
					}
				}

				double targetX = this.canopyPerchPos.getX() + 0.5;
				double targetY = this.canopyPerchPos.getY();
				double targetZ = this.canopyPerchPos.getZ() + 0.5;
				double dx = targetX - this.ape.getX();
				double dz = targetZ - this.ape.getZ();
				double hDistSq = dx * dx + dz * dz;

				// Only drive MoveControl when horizontally outside dead-zone (prevents treetop micro-orbiting!)
				if (hDistSq > 0.45 * 0.45) {
					this.ape.getMoveControl().setWantedPosition(targetX, targetY, targetZ, 1.02);
					if (hDistSq > 0.80 * 0.80) {
						this.ape.getLookControl().setLookAt(targetX, targetY + 1.2, targetZ, 12.0f, 20.0f);
					}
				} else if (this.ape.onGround()) {
					if (this.ape.isStandingOnTreeBlock() && this.ape.getY() >= this.trunkBasePos.getY() + 3.0) {
						enterPerchPhase();
					} else {
						this.abortedStuck = true;
					}
				}
			} else if (this.phase == PHASE_PERCH) {
				// Perch rock-solid still on treetop observing the forest for 8–15 seconds (head-only lookout, ZERO body spin!)
				this.ape.stopAllMovement();
				if (this.ape.onGround()) {
					this.perchAirTicks = 0;
				} else {
					this.perchAirTicks++;
				}
				if (this.phaseTicks % 50 == 0) {
					// Stay within ±40° of fixed perchBaseYaw (< maxHeadYRot 42°) so body stays completely steady!
					this.perchLookYaw = this.perchBaseYaw + (this.ape.random.nextFloat() - 0.5f) * 80.0f;
				}
				float rad = this.perchLookYaw * Mth.DEG_TO_RAD;
				this.ape.getLookControl().setLookAt(
					this.ape.getX() - Mth.sin(rad) * 12.0,
					this.ape.getEyeY() - 1.6,
					this.ape.getZ() + Mth.cos(rad) * 12.0,
					8.0f,
					16.0f
				);
			}
		}

		/**
		 * Samples up to 18 candidate columns within 16 blocks (and within 24 blocks of {@code troopHomePos})
		 * for a tall tree trunk ({@code >= 5} vertical {@code BlockTags.LOGS}) with open canopy air on top.
		 */
		private boolean findNearbyTallTree() {
			Level level = this.ape.level();
			BlockPos origin = this.ape.blockPosition();
			BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();

			for (int attempt = 0; attempt < 18; attempt++) {
				int dx = this.ape.random.nextInt(33) - 16;
				int dz = this.ape.random.nextInt(33) - 16;
				if (dx * dx + dz * dz < 9 || dx * dx + dz * dz > 16 * 16) {
					continue;
				}
				int tx = origin.getX() + dx;
				int tz = origin.getZ() + dz;

				if (this.ape.hasTroopHome()) {
					BlockPos home = this.ape.getTroopHomePos();
					double hdx = tx - home.getX();
					double hdz = tz - home.getZ();
					if (hdx * hdx + hdz * hdz > TROOP_TERRITORY_RADIUS * TROOP_TERRITORY_RADIUS) {
						continue;
					}
				}

				// Search near current ground Y for the bottom of a log trunk
				int baseLogY = Integer.MIN_VALUE;
				for (int dy = -3; dy <= 5; dy++) {
					probe.set(tx, origin.getY() + dy, tz);
					if (level.getBlockState(probe).is(BlockTags.LOGS)) {
						baseLogY = probe.getY();
						// Walk down to actual trunk root
						while (baseLogY > level.getMinBuildHeight() + 2
							&& level.getBlockState(probe.set(tx, baseLogY - 1, tz)).is(BlockTags.LOGS)) {
							baseLogY--;
						}
						break;
					}
				}
				if (baseLogY == Integer.MIN_VALUE) {
					continue;
				}

				// Count contiguous vertical trunk logs (require >= 5 blocks tall!)
				int topLogY = baseLogY;
				while (topLogY < level.getMaxBuildHeight() - 6
					&& level.getBlockState(probe.set(tx, topLogY + 1, tz)).is(BlockTags.LOGS)) {
					topLogY++;
				}
				// Require a genuinely tall trunk rooted near ground level whose canopy rises ABOVE our current height
				int trunkHeight = (topLogY - baseLogY) + 1;
				if (trunkHeight < 5 || Math.abs(baseLogY - origin.getY()) > 3) {
					continue;
				}

				// Climb up through any top leaves covering the crown to find the open canopy perch spot
				int canopyY = topLogY + 1;
				while (canopyY < topLogY + 8 && canopyY < level.getMaxBuildHeight() - 3
					&& level.getBlockState(probe.set(tx, canopyY, tz)).is(BlockTags.LEAVES)) {
					canopyY++;
				}
				if (canopyY < origin.getY() + 3) {
					continue;
				}

				BlockPos perch = new BlockPos(tx, canopyY, tz);
				BlockState perchFloor = level.getBlockState(perch.below());
				// Verify full 1.6x1.75 hitbox fits cleanly on top of the canopy (never targets a cramped 1x1 gap!)
				AABB perchFitBox = this.ape.getType().getSpawnAABB(tx + 0.5, canopyY, tz + 0.5);
				if ((perchFloor.is(BlockTags.LEAVES) || perchFloor.is(BlockTags.LOGS))
					&& level.noCollision(perchFitBox)) {
					this.trunkBasePos = new BlockPos(tx, baseLogY, tz);
					this.canopyPerchPos = perch;
					return true;
				}
			}
			return false;
		}
	}

	// =========================================================================
	// TROOP TERRITORY PATROL GOAL (KEEPS 3–4 APES WITHIN 24B OF TROOP HOME!)
	// =========================================================================
	private static final class TroopPatrolGoal extends WaterAvoidingRandomStrollGoal {
		private final StonebackApeEntity ape;

		TroopPatrolGoal(StonebackApeEntity ape, double speedModifier) {
			super(ape, speedModifier);
			this.ape = ape;
		}

		@Override
		public boolean canUse() {
			if (this.ape.isClimbingTree() || this.ape.perchingOnTree || this.ape.getActionType() != ACTION_NONE) {
				return false;
			}
			return super.canUse();
		}

		@Override
		@Nullable
		protected Vec3 getPosition() {
			Vec3 chosen;
			if (!this.ape.hasTroopHome()) {
				chosen = super.getPosition();
			} else {
				BlockPos home = this.ape.getTroopHomePos();
				Vec3 homeVec = Vec3.atBottomCenterOf(home);
				double distSq = this.ape.distanceToSqr(homeVec);
				// If drifted outside 24-block troop territory, steer calmly back toward the troop's forest home
				if (distSq > TROOP_TERRITORY_RADIUS * TROOP_TERRITORY_RADIUS) {
					chosen = DefaultRandomPos.getPosTowards(this.ape, 14, 7, homeVec, Mth.HALF_PI);
				} else {
					Vec3 candidate = super.getPosition();
					if (candidate != null && candidate.distanceToSqr(homeVec) <= TROOP_TERRITORY_RADIUS * TROOP_TERRITORY_RADIUS) {
						chosen = candidate;
					} else {
						chosen = DefaultRandomPos.getPosTowards(this.ape, 10, 6, homeVec, Mth.HALF_PI);
					}
				}
			}
			// Reject tiny micro-strolls when standing on tree blocks so wide 1.60F apes never pace in circles on treetops!
			if (chosen != null && this.ape.isStandingOnTreeBlock()) {
				double dx = chosen.x - this.ape.getX();
				double dz = chosen.z - this.ape.getZ();
				if (dx * dx + dz * dz < 3.25 * 3.25) {
					return null;
				}
			}
			return chosen;
		}
	}
}

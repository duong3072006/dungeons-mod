package com.chroniclekeeps.entity;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * Colossal Abyssal Megalodon aquatic predator patrolling the waters of the Sunken City of Atlantis.
 *
 * - Non-boss natural ocean predator (no boss bar, 250 HP, 15 DMG, despawns/respawns naturally).
 * - Custom butter-smooth 3D fluid shark propulsion (eliminates A* start-stop stutter & SmoothSwimming pitch nodding!).
 * - Fierce predatory AI: hunts players anywhere in Atlantis waters (abyss floor up to sea surface),
 *   charges with wide-open jaw lunge telegraph, snaps shut with jaw-position hit detection & crunch burst,
 *   then sweeps into a predatory shark pass before lunging again.
 * - Strictly confined inside Atlantis (X, Z) perimeter: never patrols, drifts, or chases outside Atlantis.
 */
public class MegalodonEntity extends Monster {
	public static final ResourceKey<Structure> ATLANTIS_STRUCTURE_KEY = ResourceKey.create(
		Registries.STRUCTURE, ChronicleKeepsMod.id("atlantis_city")
	);

	private static final EntityDataAccessor<Boolean> DATA_LUNGING =
		SynchedEntityData.defineId(MegalodonEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_BITE_SNAP =
		SynchedEntityData.defineId(MegalodonEntity.class, EntityDataSerializers.INT);

	private static final int BITE_SNAP_DURATION = 14;
	private static final int MAX_MEGALODONS_PER_ATLANTIS = 6;
	private static final int HORIZONTAL_EDGE_MARGIN = 12;
	private static final int SOFT_TURN_BUFFER = 12;

	private boolean hasTerritory;
	private boolean boundToAtlantis;
	private int territoryMinX;
	private int territoryMinY;
	private int territoryMinZ;
	private int territoryMaxX;
	private int territoryMaxY;
	private int territoryMaxZ;

	// Direct smooth fluid steering target & smoothed obstacle avoidance (ZERO stutter / ZERO rubber-band!)
	private double steerX;
	private double steerY;
	private double steerZ;
	private double steerSpeed;
	private double currentSwimSpeed = 0.22;
	private float avoidanceYawBias;
	private float avoidancePitchBias;
	private boolean hasSteerTarget;
	private float maxYawTurnDeg = 8.0f;

	// Client-side silky dead-reckoning & constant-alpha interpolation (ZERO singleplayer/network tick-phase stutter!)
	private boolean hasClientSync;
	private double lastServerX;
	private double lastServerY;
	private double lastServerZ;
	private double syncTargetX;
	private double syncTargetY;
	private double syncTargetZ;
	private double syncVelX;
	private double syncVelY;
	private double syncVelZ;
	private float syncTargetYRot;
	private float syncTargetXRot;
	private int ticksSinceSync;

	// Client-side smoothed animation accumulators (monotonically integrated swimPhase + damped swimEffort)
	private float clientJawOpen;
	private float prevClientJawOpen;
	private int clientBiteSnap;
	private int prevClientBiteSnap;
	private float swimPhase;
	private float prevSwimPhase;
	private float clientSwimEffort = 0.45f;
	private float prevClientSwimEffort = 0.45f;
	private final BlockPos.MutableBlockPos waterCheckPos = new BlockPos.MutableBlockPos();

	public MegalodonEntity(EntityType<? extends Monster> entityType, Level level) {
		super(entityType, level);
		this.xpReward = 25;
		this.setPathfindingMalus(PathType.WATER, 0.0f);
		this.setPathfindingMalus(PathType.WATER_BORDER, 8.0f);
		// Disable vanilla LookControl/MoveControl tick overrides so nothing fights our smooth 3D fluid steering (ZERO pitch nodding!)
		this.lookControl = new LookControl(this) {
			@Override
			public void tick() {
			}
		};
		this.moveControl = new MoveControl(this) {
			@Override
			public void tick() {
			}
		};
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 250.0)
			.add(Attributes.ATTACK_DAMAGE, 15.0)
			.add(Attributes.ARMOR, 6.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.85)
			.add(Attributes.MOVEMENT_SPEED, 0.40)
			.add(Attributes.FOLLOW_RANGE, 56.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_LUNGING, false);
		builder.define(DATA_BITE_SNAP, 0);
	}

	public boolean isLunging() {
		return this.entityData.get(DATA_LUNGING);
	}

	public void setLunging(boolean lunging) {
		this.entityData.set(DATA_LUNGING, lunging);
	}

	public float getJawOpenAmount(float partialTick) {
		return Mth.lerp(partialTick, this.prevClientJawOpen, this.clientJawOpen);
	}

	/**
	 * Returns 0..1 snap intensity immediately after jaw impact (1.0 right at slam, easing cleanly back to 0.0).
	 */
	public float getBiteSnapIntensity(float partialTick) {
		float ticks = Mth.lerp(partialTick, this.prevClientBiteSnap, this.clientBiteSnap);
		if (ticks <= 0.0f) {
			return 0.0f;
		}
		return Mth.clamp(ticks / (float) BITE_SNAP_DURATION, 0.0f, 1.0f);
	}

	public float getSwimPhase(float partialTick) {
		return Mth.lerp(partialTick, this.prevSwimPhase, this.swimPhase);
	}

	public float getSwimEffort(float partialTick) {
		return Mth.lerp(partialTick, this.prevClientSwimEffort, this.clientSwimEffort);
	}

	@Override
	public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
		if (!this.hasClientSync) {
			this.lastServerX = x;
			this.lastServerY = y;
			this.lastServerZ = z;
			this.syncTargetX = x;
			this.syncTargetY = y;
			this.syncTargetZ = z;
			this.syncTargetYRot = yRot;
			this.syncTargetXRot = xRot;
			this.syncVelX = 0.0;
			this.syncVelY = 0.0;
			this.syncVelZ = 0.0;
			this.hasClientSync = true;
			this.ticksSinceSync = 0;
			this.lerpSteps = 0;
			return;
		}
		double dx = x - this.lastServerX;
		double dy = y - this.lastServerY;
		double dz = z - this.lastServerZ;
		double distSq = dx * dx + dy * dy + dz * dz;
		if (distSq > 16.0) {
			this.syncVelX = 0.0;
			this.syncVelY = 0.0;
			this.syncVelZ = 0.0;
			this.setPos(x, y, z);
		} else if (distSq > 1.0e-5) {
			double div = Math.max(1, this.ticksSinceSync);
			this.syncVelX = Mth.lerp(0.45, this.syncVelX, Mth.clamp(dx / div, -0.60, 0.60));
			this.syncVelY = Mth.lerp(0.45, this.syncVelY, Mth.clamp(dy / div, -0.45, 0.45));
			this.syncVelZ = Mth.lerp(0.45, this.syncVelZ, Mth.clamp(dz / div, -0.60, 0.60));
		}
		this.lastServerX = x;
		this.lastServerY = y;
		this.lastServerZ = z;
		this.syncTargetX = x;
		this.syncTargetY = y;
		this.syncTargetZ = z;
		this.syncTargetYRot = yRot;
		this.syncTargetXRot = xRot;
		this.ticksSinceSync = 0;
		this.lerpSteps = 0;
	}

	@Override
	public double lerpTargetX() {
		return this.hasClientSync ? this.syncTargetX : super.lerpTargetX();
	}

	@Override
	public double lerpTargetY() {
		return this.hasClientSync ? this.syncTargetY : super.lerpTargetY();
	}

	@Override
	public double lerpTargetZ() {
		return this.hasClientSync ? this.syncTargetZ : super.lerpTargetZ();
	}

	@Override
	public float lerpTargetYRot() {
		return this.hasClientSync ? this.syncTargetYRot : super.lerpTargetYRot();
	}

	@Override
	public float lerpTargetXRot() {
		return this.hasClientSync ? this.syncTargetXRot : super.lerpTargetXRot();
	}

	@Override
	public void lerpHeadTo(float yRot, int steps) {
		// Suppress competing head-only packet snaps; client yaw smoothly drives unified shark hull rotation
		this.lerpHeadSteps = 0;
	}

	/**
	 * Natural aquatic spawning rule: strictly inside open Atlantis deep-ocean water,
	 * light-independent (like Ocean Monument Guardians), capped at MAX_MEGALODONS_PER_ATLANTIS.
	 */
	public static boolean checkMegalodonSpawnRules(
		EntityType<MegalodonEntity> type,
		ServerLevelAccessor level,
		MobSpawnType spawnType,
		BlockPos pos,
		RandomSource random
	) {
		if (level.getDifficulty() == Difficulty.PEACEFUL) {
			return false;
		}
		if (spawnType == MobSpawnType.SPAWNER || spawnType == MobSpawnType.SPAWN_EGG || spawnType == MobSpawnType.COMMAND) {
			return true;
		}
		if (pos.getY() > level.getSeaLevel() - 3 || !level.getFluidState(pos).is(FluidTags.WATER)) {
			return false;
		}
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		for (int dy = 0; dy <= 2; dy++) {
			for (int dz = -1; dz <= 1; dz++) {
				for (int dx = -1; dx <= 1; dx++) {
					cursor.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
					if (!level.getFluidState(cursor).is(FluidTags.WATER) || !level.getBlockState(cursor).getCollisionShape(level, cursor).isEmpty()) {
						return false;
					}
				}
			}
		}

		ServerLevel serverLevel = level.getLevel();
		StructureStart start = serverLevel.structureManager().getStructureWithPieceAt(
			pos, holder -> holder.is(ATLANTIS_STRUCTURE_KEY)
		);
		if (!start.isValid()) {
			return false;
		}

		BoundingBox box = start.getBoundingBox();
		AABB searchBox = new AABB(
			box.minX(), box.minY(), box.minZ(),
			box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1
		);
		int existing = serverLevel.getEntitiesOfClass(MegalodonEntity.class, searchBox).size();
		return existing < MAX_MEGALODONS_PER_ATLANTIS;
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(1, new MegalodonHuntAndBiteGoal(this));
		this.goalSelector.addGoal(2, new MegalodonReturnToTerritoryGoal(this));
		this.goalSelector.addGoal(3, new MegalodonPatrolAtlantisGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				LivingEntity attacker = MegalodonEntity.this.getLastHurtByMob();
				if (attacker == null || attacker instanceof MegalodonEntity || attacker instanceof Guardian || attacker instanceof PoseidonEntity) {
					return false;
				}
				if (!MegalodonEntity.this.isTargetHuntable(attacker)) {
					return false;
				}
				return super.canUse();
			}
		});
		// Aggressive instant targeting of any player swimming in Atlantis waters (mustSee=false so coral/kelp never hides players!)
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(
			this,
			Player.class,
			4,
			false,
			false,
			this::isTargetHuntable
		));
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
		if (!this.hasTerritory && level instanceof ServerLevelAccessor) {
			this.tryBindAtlantisOrFallback(level.getLevel());
		}
		return result;
	}

	public void setAtlantisTerritory(BoundingBox box, int seaLevel) {
		int minX = box.minX() + HORIZONTAL_EDGE_MARGIN;
		int maxX = box.maxX() - HORIZONTAL_EDGE_MARGIN;
		int minZ = box.minZ() + HORIZONTAL_EDGE_MARGIN;
		int maxZ = box.maxZ() - HORIZONTAL_EDGE_MARGIN;
		if (minX >= maxX) {
			minX = box.minX();
			maxX = box.maxX();
		}
		if (minZ >= maxZ) {
			minZ = box.minZ();
			maxZ = box.maxZ();
		}
		int minY = box.minY() + 8;
		int maxY = Math.max(minY + 12, seaLevel - 2);
		this.territoryMinX = minX;
		this.territoryMinY = minY;
		this.territoryMinZ = minZ;
		this.territoryMaxX = maxX;
		this.territoryMaxY = maxY;
		this.hasTerritory = true;
		this.boundToAtlantis = true;
	}

	private void tryBindAtlantisOrFallback(ServerLevel serverLevel) {
		StructureStart start = serverLevel.structureManager().getStructureWithPieceAt(
			this.blockPosition(), holder -> holder.is(ATLANTIS_STRUCTURE_KEY)
		);
		if (start.isValid()) {
			this.setAtlantisTerritory(start.getBoundingBox(), serverLevel.getSeaLevel());
			return;
		}
		// Generous ocean territory if spawned manually outside Atlantis via Spawn Egg or /summon
		int r = 72;
		int cx = this.getBlockX();
		int cz = this.getBlockZ();
		int seaMaxY = serverLevel.getSeaLevel() - 2;
		int minY = Math.max(serverLevel.getMinBuildHeight() + 8, this.getBlockY() - 32);
		int maxY = Math.max(minY + 12, seaMaxY);
		this.territoryMinX = cx - r;
		this.territoryMaxX = cx + r;
		this.territoryMinZ = cz - r;
		this.territoryMaxZ = cz + r;
		this.territoryMinY = minY;
		this.territoryMaxY = maxY;
		this.hasTerritory = true;
		this.boundToAtlantis = false;
	}

	public boolean hasTerritory() {
		return this.hasTerritory;
	}

	public boolean isWithinHorizontalTerritory(double x, double z, double inwardMargin) {
		if (!this.hasTerritory) {
			return true;
		}
		return x >= this.territoryMinX + inwardMargin
			&& x <= this.territoryMaxX - inwardMargin
			&& z >= this.territoryMinZ + inwardMargin
			&& z <= this.territoryMaxZ - inwardMargin;
	}

	/**
	 * Players anywhere inside Atlantis waters (from abyss floor ALL THE WAY up to ocean surface!) are valid prey.
	 * Players who escape outside the horizontal Atlantis perimeter are immediately safe.
	 */
	public boolean isTargetHuntable(LivingEntity target) {
		if (target == null || !target.isAlive() || target.isSpectator()) {
			return false;
		}
		if (target instanceof Player player && player.isCreative()) {
			return false;
		}
		if (!this.isWithinHorizontalTerritory(target.getX(), target.getZ(), 0.0)) {
			return false;
		}
		// Hunt players swimming underwater OR treading water right at the ocean surface!
		return target.isInWaterOrBubble() || target.getY() <= this.level().getSeaLevel() + 1.2;
	}

	public Vec3 getTerritoryCenter() {
		if (!this.hasTerritory) {
			return this.position();
		}
		return new Vec3(
			(this.territoryMinX + this.territoryMaxX) * 0.5,
			Mth.lerp(0.68, this.territoryMinY, this.territoryMaxY),
			(this.territoryMinZ + this.territoryMaxZ) * 0.5
		);
	}

	/**
	 * World-space center of the Megalodon's colossal protruding jaws (aligned with 3.15x model snout!).
	 */
	public Vec3 getJawWorldPos() {
		Vec3 forward = Vec3.directionFromRotation(Mth.clamp(this.getXRot(), -35.0f, 35.0f), this.getYRot());
		return new Vec3(this.getX(), this.getY() + this.getBbHeight() * 0.45, this.getZ()).add(forward.scale(5.4));
	}

	public void setSteerTarget(double x, double y, double z, double speed, float maxYawTurnDeg) {
		if (this.hasTerritory) {
			x = Mth.clamp(x, this.territoryMinX + 4.0, this.territoryMaxX - 4.0);
			z = Mth.clamp(z, this.territoryMinZ + 4.0, this.territoryMaxZ - 4.0);
			y = Mth.clamp(y, this.territoryMinY + 2.0, this.territoryMaxY);
		}
		this.steerX = x;
		this.steerY = y;
		this.steerZ = z;
		this.steerSpeed = speed;
		this.maxYawTurnDeg = maxYawTurnDeg;
		this.hasSteerTarget = true;
	}

	public void clearSteerTarget() {
		this.hasSteerTarget = false;
	}

	@Override
	public boolean doHurtTarget(Entity target) {
		this.entityData.set(DATA_BITE_SNAP, BITE_SNAP_DURATION);
		this.setLunging(false);
		this.playSound(SoundEvents.EVOKER_FANGS_ATTACK, 1.8f, 0.48f);
		this.playSound(SoundEvents.RAVAGER_ATTACK, 1.4f, 0.55f);
		boolean hit = super.doHurtTarget(target);
		if (hit) {
			// Ferocious shark bite knockback & water explosion
			Vec3 push = target.position().subtract(this.position()).normalize();
			target.setDeltaMovement(target.getDeltaMovement().add(push.x * 0.85, 0.25, push.z * 0.85));
			target.hurtMarked = true;
			if (this.level() instanceof ServerLevel serverLevel) {
				Vec3 jaw = this.getJawWorldPos();
				serverLevel.sendParticles(ParticleTypes.BUBBLE, jaw.x, jaw.y, jaw.z, 26, 0.9, 0.7, 0.9, 0.14);
				serverLevel.sendParticles(ParticleTypes.SPLASH, jaw.x, jaw.y, jaw.z, 18, 0.8, 0.6, 0.8, 0.12);
			}
		}
		return hit;
	}

	@Override
	public void baseTick() {
		int air = this.getAirSupply();
		super.baseTick();
		this.handleSharkAirSupply(air);
	}

	private void handleSharkAirSupply(int air) {
		if (this.isAlive() && !this.isInWaterOrBubble()) {
			this.setAirSupply(air - 1);
			if (this.getAirSupply() == -20) {
				this.setAirSupply(0);
				this.hurt(this.damageSources().drown(), 2.0f);
			}
		} else {
			this.setAirSupply(300);
		}
	}

	@Override
	public boolean isPushedByFluid() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void doPush(Entity entity) {
		// Colossal Megalodon glides cleanly through prey instead of jittering sideways on player collision
	}

	@Override
	public float getWalkTargetValue(BlockPos pos, LevelReader level) {
		// Required for aquatic Monster subclasses (mirrors vanilla Guardian): prevents PathfinderMob.checkSpawnRules
		// from rejecting natural spawns in daytime ocean water or near Atlantis Sea Lanterns!
		return level.getFluidState(pos).is(FluidTags.WATER)
			? 10.0f + level.getPathfindingCostFromLightLevels(pos)
			: super.getWalkTargetValue(pos, level);
	}

	@Override
	public boolean checkSpawnObstruction(LevelReader level) {
		return level.isUnobstructed(this);
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return true;
	}

	@Override
	public int getMaxSpawnClusterSize() {
		return 2;
	}

	@Override
	public AABB getBoundingBoxForCulling() {
		// Prevent colossal ~17-block Megalodon from popping invisible at screen edges
		return this.getBoundingBox().inflate(6.0, 2.5, 6.0);
	}

	@Override
	protected float tickHeadTurn(float yRot, float animStep) {
		this.yBodyRot = this.getYRot();
		this.yHeadRot = this.getYRot();
		return animStep;
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (this.isInWater()) {
			this.applySmoothSharkSteering();
		}
		this.enforceAtlantisTerritory();
	}

	@Override
	public void travel(Vec3 travelVector) {
		if (this.isEffectiveAi() && this.isInWater()) {
			// Silky continuous 3D fluid glide (light 0.94 water damping prevents velocity snaps)
			this.move(MoverType.SELF, this.getDeltaMovement());
			this.setDeltaMovement(this.getDeltaMovement().scale(0.94));
			this.calculateEntityAnimation(false);
		} else {
			super.travel(travelVector);
		}
	}

	@Override
	public void aiStep() {
		// Update smooth client-side jaw open, bite snap, swim effort & monotonically integrated swim phase
		this.prevClientJawOpen = this.clientJawOpen;
		this.prevClientBiteSnap = this.clientBiteSnap;
		this.prevSwimPhase = this.swimPhase;
		this.prevClientSwimEffort = this.clientSwimEffort;
		int syncedSnap = this.entityData.get(DATA_BITE_SNAP);
		this.clientBiteSnap = syncedSnap;

		float targetJaw = this.isLunging() ? 1.0f : 0.0f;
		if (syncedSnap > BITE_SNAP_DURATION - 4) {
			this.clientJawOpen = Mth.lerp(0.68f, this.clientJawOpen, 0.0f);
		} else {
			float rate = targetJaw > this.clientJawOpen ? 0.25f : 0.14f;
			this.clientJawOpen = Mth.lerp(rate, this.clientJawOpen, targetJaw);
		}

		// Silky constant-alpha client position & rotation tracking with 1-tick missed-packet dead-reckoning!
		if (this.level().isClientSide && this.hasClientSync) {
			if (this.ticksSinceSync > 0 && this.ticksSinceSync <= 3) {
				// Smoothly bridge single-tick client/server phase drift with zero speed dip or lurch
				double decay = Math.pow(0.82, this.ticksSinceSync);
				this.syncTargetX += this.syncVelX * decay;
				this.syncTargetY += this.syncVelY * decay;
				this.syncTargetZ += this.syncVelZ * decay;
			}
			this.ticksSinceSync++;

			double nx = Mth.lerp(0.42, this.getX(), this.syncTargetX);
			double ny = Mth.lerp(0.42, this.getY(), this.syncTargetY);
			double nz = Mth.lerp(0.42, this.getZ(), this.syncTargetZ);
			this.setPos(nx, ny, nz);

			float nyRot = Mth.rotLerp(0.38f, this.getYRot(), this.syncTargetYRot);
			float nxRot = Mth.rotLerp(0.32f, this.getXRot(), this.syncTargetXRot);
			this.setYRot(nyRot);
			this.setXRot(nxRot);
			this.yBodyRot = nyRot;
			this.yHeadRot = nyRot;
		}

		double actualSpeed = this.level().isClientSide
			? Math.sqrt((this.getX() - this.xo) * (this.getX() - this.xo)
				+ (this.getY() - this.yo) * (this.getY() - this.yo)
				+ (this.getZ() - this.zo) * (this.getZ() - this.zo))
			: this.getDeltaMovement().length();
		float snapNorm = syncedSnap / (float) BITE_SNAP_DURATION;
		float targetEffort = Mth.clamp(0.42f + (float) actualSpeed * 1.9f + Math.max(this.clientJawOpen, snapNorm) * 0.45f, 0.42f, 1.48f);
		this.clientSwimEffort = Mth.lerp(0.16f, this.clientSwimEffort, targetEffort);

		float phaseStep = this.isInWater()
			? (0.13f + this.clientSwimEffort * 0.085f)
			: 0.40f;
		this.swimPhase += phaseStep;

		super.aiStep();

		if (this.level().isClientSide) {
			if (this.isInWater() && actualSpeed > 0.14 && this.random.nextInt(2) == 0) {
				Vec3 back = Vec3.directionFromRotation(this.getXRot(), this.getYRot()).scale(-4.2);
				this.level().addParticle(
					ParticleTypes.BUBBLE,
					this.getX() + back.x + (this.random.nextDouble() - 0.5) * 1.4,
					this.getY() + 1.2 + (this.random.nextDouble() - 0.5) * 0.9,
					this.getZ() + back.z + (this.random.nextDouble() - 0.5) * 1.4,
					0.0, 0.04, 0.0
				);
			}
		} else if (this.level() instanceof ServerLevel serverLevel) {
			if (syncedSnap > 0) {
				this.entityData.set(DATA_BITE_SNAP, syncedSnap - 1);
			}

			if (!this.hasTerritory && (this.tickCount % 20 == 0 || this.tickCount == 1)) {
				this.tryBindAtlantisOrFallback(serverLevel);
			}

			// Drop aggro if target exits Atlantis horizontally or leaves ocean
			if ((this.tickCount & 3) == 0) {
				LivingEntity target = this.getTarget();
				if (target != null && !this.isTargetHuntable(target)) {
					this.setTarget(null);
					this.setLunging(false);
				}
			}

			if (!this.isInWater() && this.onGround() && this.verticalCollision) {
				this.setDeltaMovement(this.getDeltaMovement().add(
					(this.random.nextFloat() * 2.0f - 1.0f) * 0.10,
					0.32,
					(this.random.nextFloat() * 2.0f - 1.0f) * 0.10
				));
				this.setYRot(this.random.nextFloat() * 360.0f);
				this.playSound(SoundEvents.ELDER_GUARDIAN_FLOP, 1.1f, 0.55f);
			}
		}
	}

	/**
	 * Smooth, continuous 3D hydrodynamic steering with hysteresis-damped obstacle & seabed avoidance.
	 * Eliminates ALL yaw/pitch oscillation, seabed scraping stalls, and attack-speed rubber-banding!
	 */
	private void applySmoothSharkSteering() {
		if (!this.hasSteerTarget || !this.isAlive()) {
			return;
		}
		double dx = this.steerX - this.getX();
		double dy = this.steerY - (this.getY() + this.getBbHeight() * 0.45);
		double dz = this.steerZ - this.getZ();
		double horizSq = dx * dx + dz * dz;
		if (horizSq < 0.25 && Math.abs(dy) < 0.4) {
			return;
		}

		float desiredYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
		float desiredPitch = (float) (-(Mth.atan2(dy, Math.sqrt(horizSq)) * Mth.RAD_TO_DEG));
		desiredPitch = Mth.clamp(desiredPitch, -30.0f, 30.0f);

		// 3-ray wide-hull obstacle feeler (center + left shoulder + right shoulder + belly seabed cushion)
		float yawRad = this.getYRot() * Mth.DEG_TO_RAD;
		double fwdX = -Mth.sin(yawRad);
		double fwdZ = Mth.cos(yawRad);
		double rightX = fwdZ;
		double rightZ = -fwdX;
		int probeY = Mth.floor(this.getY() + 1.2);

		boolean centerBlocked = this.isSolidObstacle(Mth.floor(this.getX() + fwdX * 5.0), probeY, Mth.floor(this.getZ() + fwdZ * 5.0));
		boolean leftBlocked = this.isSolidObstacle(Mth.floor(this.getX() + fwdX * 4.2 - rightX * 2.1), probeY, Mth.floor(this.getZ() + fwdZ * 4.2 - rightZ * 2.1));
		boolean rightBlocked = this.isSolidObstacle(Mth.floor(this.getX() + fwdX * 4.2 + rightX * 2.1), probeY, Mth.floor(this.getZ() + fwdZ * 4.2 + rightZ * 2.1));

		float targetAvoidYaw = 0.0f;
		float targetAvoidPitch = 0.0f;
		if (centerBlocked || leftBlocked || rightBlocked || this.horizontalCollision) {
			if (leftBlocked && !rightBlocked) {
				targetAvoidYaw = 38.0f;
			} else if (rightBlocked && !leftBlocked) {
				targetAvoidYaw = -38.0f;
			} else {
				int farLeftX = Mth.floor(this.getX() - rightX * 5.5);
				int farLeftZ = Mth.floor(this.getZ() - rightZ * 5.5);
				int farRightX = Mth.floor(this.getX() + rightX * 5.5);
				int farRightZ = Mth.floor(this.getZ() + rightZ * 5.5);
				boolean farLeftOpen = !this.isSolidObstacle(farLeftX, probeY, farLeftZ);
				boolean farRightOpen = !this.isSolidObstacle(farRightX, probeY, farRightZ);
				if (farLeftOpen && !farRightOpen) {
					targetAvoidYaw = -45.0f;
				} else if (farRightOpen && !farLeftOpen) {
					targetAvoidYaw = 45.0f;
				} else {
					targetAvoidYaw = ((this.getId() & 1) == 0 ? 45.0f : -45.0f);
				}
			}
			if (this.getY() < this.territoryMaxY - 3.0) {
				targetAvoidPitch = -16.0f;
			}
		}
		// Keep giant belly smoothly clear of seabed ridges so collisions never kill forward speed
		if (desiredPitch > -2.0f && this.isSolidObstacle(this.getBlockX(), Mth.floor(this.getY() - 1.0), this.getBlockZ())) {
			targetAvoidPitch = Math.min(targetAvoidPitch, -14.0f);
		}

		this.avoidanceYawBias = Mth.lerp(0.20f, this.avoidanceYawBias, targetAvoidYaw);
		this.avoidancePitchBias = Mth.lerp(0.20f, this.avoidancePitchBias, targetAvoidPitch);
		desiredYaw += this.avoidanceYawBias;
		desiredPitch = Mth.clamp(desiredPitch + this.avoidancePitchBias, -28.0f, 28.0f);

		// Silky smooth yaw & pitch interpolation
		float newYaw = Mth.approachDegrees(this.getYRot(), desiredYaw, this.maxYawTurnDeg);
		float newPitch = Mth.approachDegrees(this.getXRot(), desiredPitch, 2.5f);
		this.setYRot(newYaw);
		this.yBodyRot = newYaw;
		this.yHeadRot = newYaw;
		this.setXRot(newPitch);

		// Smooth speed ramp (silky torpedo glide with zero velocity spikes or rubber-banding!)
		this.currentSwimSpeed = Mth.lerp(0.16, this.currentSwimSpeed, this.steerSpeed);
		Vec3 dir = Vec3.directionFromRotation(newPitch, newYaw);
		Vec3 targetVel = dir.scale(this.currentSwimSpeed);
		Vec3 curVel = this.getDeltaMovement();
		this.setDeltaMovement(
			Mth.lerp(0.35, curVel.x, targetVel.x),
			Mth.lerp(0.30, curVel.y, targetVel.y),
			Mth.lerp(0.35, curVel.z, targetVel.z)
		);
	}

	private boolean isSolidObstacle(int x, int y, int z) {
		this.waterCheckPos.set(x, y, z);
		return !this.level().getBlockState(this.waterCheckPos).getCollisionShape(this.level(), this.waterCheckPos).isEmpty();
	}

	private void enforceAtlantisTerritory() {
		if (!this.hasTerritory || !this.isAlive()) {
			return;
		}
		double x = this.getX();
		double y = this.getY();
		double z = this.getZ();
		Vec3 vel = this.getDeltaMovement();
		double vx = vel.x;
		double vy = vel.y;
		double vz = vel.z;
		boolean clamped = false;

		if (x < this.territoryMinX) {
			vx = Math.max(vx, 0.0) + 0.14;
			clamped = true;
		} else if (x > this.territoryMaxX) {
			vx = Math.min(vx, 0.0) - 0.14;
			clamped = true;
		}

		if (z < this.territoryMinZ) {
			vz = Math.max(vz, 0.0) + 0.14;
			clamped = true;
		} else if (z > this.territoryMaxZ) {
			vz = Math.min(vz, 0.0) - 0.14;
			clamped = true;
		}

		// Keep shark submerged cleanly under sea surface without vertical bouncing
		if (y > this.territoryMaxY) {
			vy = Math.min(vy, -0.04);
			clamped = true;
		} else if (y < this.territoryMinY) {
			vy = Math.max(vy, 0.04);
			clamped = true;
		}

		if (clamped) {
			this.setDeltaMovement(vx, vy, vz);
			if (this.getTarget() != null && !this.isTargetHuntable(this.getTarget())) {
				this.setTarget(null);
				this.setLunging(false);
			}
			double clampedX = Mth.clamp(x, this.territoryMinX - 2.0, this.territoryMaxX + 2.0);
			double clampedZ = Mth.clamp(z, this.territoryMinZ - 2.0, this.territoryMaxZ + 2.0);
			if (clampedX != x || clampedZ != z) {
				this.setPos(clampedX, y, clampedZ);
			}
		}
	}

	boolean isOpenWaterPos(int x, int y, int z) {
		if (!this.hasTerritory) {
			return this.level().getFluidState(this.waterCheckPos.set(x, y, z)).is(FluidTags.WATER);
		}
		if (x < this.territoryMinX + 6 || x > this.territoryMaxX - 6
			|| z < this.territoryMinZ + 6 || z > this.territoryMaxZ - 6
			|| y < this.territoryMinY + 2 || y > this.territoryMaxY - 2) {
			return false;
		}
		for (int dy = 0; dy <= 2; dy++) {
			this.waterCheckPos.set(x, y + dy, z);
			if (!this.level().getFluidState(this.waterCheckPos).is(FluidTags.WATER)
				|| !this.level().getBlockState(this.waterCheckPos).getCollisionShape(this.level(), this.waterCheckPos).isEmpty()) {
				return false;
			}
		}
		return true;
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean("HasTerritory", this.hasTerritory);
		tag.putBoolean("BoundToAtlantis", this.boundToAtlantis);
		if (this.hasTerritory) {
			tag.putInt("TerrMinX", this.territoryMinX);
			tag.putInt("TerrMinY", this.territoryMinY);
			tag.putInt("TerrMinZ", this.territoryMinZ);
			tag.putInt("TerrMaxX", this.territoryMaxX);
			tag.putInt("TerrMaxY", this.territoryMaxY);
			tag.putInt("TerrMaxZ", this.territoryMaxZ);
		}
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.hasTerritory = tag.getBoolean("HasTerritory");
		this.boundToAtlantis = tag.getBoolean("BoundToAtlantis");
		if (this.hasTerritory) {
			this.territoryMinX = tag.getInt("TerrMinX");
			this.territoryMinY = tag.getInt("TerrMinY");
			this.territoryMinZ = tag.getInt("TerrMinZ");
			this.territoryMaxX = tag.getInt("TerrMaxX");
			this.territoryMaxY = tag.getInt("TerrMaxY");
			this.territoryMaxZ = tag.getInt("TerrMaxZ");
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return this.isInWater() ? SoundEvents.ELDER_GUARDIAN_AMBIENT : SoundEvents.ELDER_GUARDIAN_AMBIENT_LAND;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return this.isInWater() ? SoundEvents.ELDER_GUARDIAN_HURT : SoundEvents.ELDER_GUARDIAN_HURT_LAND;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return this.isInWater() ? SoundEvents.ELDER_GUARDIAN_DEATH : SoundEvents.ELDER_GUARDIAN_DEATH_LAND;
	}

	@Override
	public float getVoicePitch() {
		return 0.50f + (this.random.nextFloat() - 0.5f) * 0.08f;
	}

	@Override
	protected float getSoundVolume() {
		return 1.15f;
	}

	/**
	 * Priority 1: Aggressive Megalodon predator hunt, open-jaw lunge, jaw-position crunch bite, & shark attack pass!
	 */
	private static final class MegalodonHuntAndBiteGoal extends Goal {
		private final MegalodonEntity shark;
		private int biteCooldown;
		private int circlePassTicks;
		private double passTargetX;
		private double passTargetY;
		private double passTargetZ;

		MegalodonHuntAndBiteGoal(MegalodonEntity shark) {
			this.shark = shark;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = this.shark.getTarget();
			return this.shark.isInWater() && this.shark.isTargetHuntable(target);
		}

		@Override
		public boolean canContinueToUse() {
			LivingEntity target = this.shark.getTarget();
			return this.shark.isInWater()
				&& this.shark.isTargetHuntable(target)
				&& this.shark.isWithinHorizontalTerritory(this.shark.getX(), this.shark.getZ(), 1.0);
		}

		@Override
		public void start() {
			this.biteCooldown = 4;
			this.circlePassTicks = 0;
		}

		@Override
		public void tick() {
			LivingEntity target = this.shark.getTarget();
			if (target == null) {
				return;
			}
			if (this.biteCooldown > 0) {
				this.biteCooldown--;
			}

			// Brief sweeping shark turn-away after a bite so it wheels smoothly around instead of vibrating on top of prey!
			if (this.circlePassTicks > 0) {
				this.circlePassTicks--;
				this.shark.setLunging(false);
				this.shark.setSteerTarget(this.passTargetX, this.passTargetY, this.passTargetZ, 0.36, 9.0f);
				return;
			}

			// Aim directly at prey's rock-steady position (avoids erratic ServerPlayer deltaMovement noise!)
			double aimX = target.getX();
			double aimY = Mth.clamp(
				target.getY() + target.getBbHeight() * 0.4,
				this.shark.hasTerritory() ? this.shark.territoryMinY + 2.5 : target.getY(),
				this.shark.hasTerritory() ? this.shark.territoryMaxY - 0.8 : target.getY()
			);
			double aimZ = target.getZ();

			Vec3 jawPos = this.shark.getJawWorldPos();
			Vec3 preyCenter = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ());
			double jawDistSq = jawPos.distanceToSqr(preyCenter);
			double bodyDistSq = this.shark.distanceToSqr(target);

			// Open jaws WIDE in a terrifying lunge telegraph when closing within 18 blocks!
			boolean lunging = bodyDistSq <= 324.0 && this.biteCooldown <= 8;
			this.shark.setLunging(lunging);
			double chaseSpeed = lunging ? 0.46 : 0.37;
			this.shark.setSteerTarget(aimX, aimY, aimZ, chaseSpeed, 13.0f);

			// Jaw-accurate bite trigger: hits the moment the giant jaws engulf the player!
			if (this.biteCooldown <= 0 && (jawDistSq <= 17.5 || bodyDistSq <= 44.0)) {
				this.shark.doHurtTarget(target);
				this.biteCooldown = 26;
				this.circlePassTicks = 18;
				// Compute smooth curving pass-by point 12 blocks past/beside the player
				float passYaw = (this.shark.getYRot() + (this.shark.random.nextBoolean() ? 55.0f : -55.0f)) * Mth.DEG_TO_RAD;
				this.passTargetX = target.getX() - Mth.sin(passYaw) * 14.0;
				this.passTargetZ = target.getZ() + Mth.cos(passYaw) * 14.0;
				this.passTargetY = Mth.clamp(aimY - 2.0, this.shark.territoryMinY + 4.0, this.shark.territoryMaxY - 2.0);
			}
		}

		@Override
		public void stop() {
			this.shark.setLunging(false);
		}
	}

	/**
	 * Priority 2: Smoothly turns the Megalodon back inside Atlantis if idle near the perimeter edge.
	 */
	private static final class MegalodonReturnToTerritoryGoal extends Goal {
		private final MegalodonEntity shark;
		private double returnX;
		private double returnY;
		private double returnZ;
		private int ticksLeft;

		MegalodonReturnToTerritoryGoal(MegalodonEntity shark) {
			this.shark = shark;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			return this.shark.hasTerritory()
				&& this.shark.isInWater()
				&& !this.shark.isWithinHorizontalTerritory(this.shark.getX(), this.shark.getZ(), SOFT_TURN_BUFFER);
		}

		@Override
		public boolean canContinueToUse() {
			return this.ticksLeft > 0
				&& this.shark.isInWater()
				&& this.shark.getTarget() == null
				&& !this.shark.isWithinHorizontalTerritory(this.shark.getX(), this.shark.getZ(), SOFT_TURN_BUFFER + 10.0);
		}

		@Override
		public void start() {
			Vec3 center = this.shark.getTerritoryCenter();
			this.returnX = Mth.lerp(0.45, this.shark.getX(), center.x);
			this.returnZ = Mth.lerp(0.45, this.shark.getZ(), center.z);
			this.returnY = Mth.clamp(center.y, this.shark.territoryMinY + 6, this.shark.territoryMaxY - 4);
			this.ticksLeft = 90;
		}

		@Override
		public void tick() {
			this.ticksLeft--;
			this.shark.setLunging(false);
			this.shark.setSteerTarget(this.returnX, this.returnY, this.returnZ, 0.28, 7.5f);
		}
	}

	/**
	 * Priority 3: Silky continuous orbital prowling around Atlantis's deep-ocean perimeter.
	 */
	private static final class MegalodonPatrolAtlantisGoal extends Goal {
		private final MegalodonEntity shark;
		private double targetX;
		private double targetY;
		private double targetZ;
		private float orbitAngle;
		private final float orbitDirection;
		private int waypointTicks;

		MegalodonPatrolAtlantisGoal(MegalodonEntity shark) {
			this.shark = shark;
			this.orbitAngle = shark.random.nextFloat() * Mth.TWO_PI;
			this.orbitDirection = shark.random.nextBoolean() ? 1.0f : -1.0f;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			return this.shark.isInWater() && this.shark.getTarget() == null;
		}

		@Override
		public boolean canContinueToUse() {
			return this.shark.isInWater()
				&& this.shark.getTarget() == null
				&& this.shark.isWithinHorizontalTerritory(this.shark.getX(), this.shark.getZ(), SOFT_TURN_BUFFER * 0.7);
		}

		@Override
		public void start() {
			this.pickNextAtlantisWaypoint();
		}

		@Override
		public void tick() {
			this.shark.setLunging(false);
			double dx = this.targetX - this.shark.getX();
			double dy = this.targetY - this.shark.getY();
			double dz = this.targetZ - this.shark.getZ();
			double distSq = dx * dx + dy * dy + dz * dz;

			this.waypointTicks++;
			if (distSq < 81.0 || this.waypointTicks > 200) {
				this.pickNextAtlantisWaypoint();
			}
			this.shark.setSteerTarget(this.targetX, this.targetY, this.targetZ, 0.24, 5.5f);
		}

		private void pickNextAtlantisWaypoint() {
			this.waypointTicks = 0;
			Vec3 center = this.shark.getTerritoryCenter();
			double halfX = this.shark.hasTerritory()
				? Math.max(20.0, (this.shark.territoryMaxX - this.shark.territoryMinX) * 0.5 - 14.0)
				: 45.0;
			double halfZ = this.shark.hasTerritory()
				? Math.max(20.0, (this.shark.territoryMaxZ - this.shark.territoryMinZ) * 0.5 - 14.0)
				: 45.0;

			for (int attempt = 0; attempt < 12; attempt++) {
				this.orbitAngle += this.orbitDirection * (0.45f + this.shark.random.nextFloat() * 0.30f);
				double ringFraction = 0.45 + this.shark.random.nextDouble() * 0.44;
				int wx = Mth.floor(center.x + Math.cos(this.orbitAngle) * halfX * ringFraction);
				int wz = Mth.floor(center.z + Math.sin(this.orbitAngle) * halfZ * ringFraction);
				int minY = this.shark.hasTerritory() ? Math.max(this.shark.territoryMinY + 20, this.shark.territoryMaxY - 34) : this.shark.getBlockY() - 8;
				int maxY = this.shark.hasTerritory() ? this.shark.territoryMaxY - 4 : this.shark.getBlockY() + 6;
				if (minY > maxY) {
					minY = this.shark.hasTerritory() ? this.shark.territoryMinY + 4 : this.shark.getBlockY() - 4;
				}
				int wy = minY + this.shark.random.nextInt(Math.max(1, maxY - minY + 1));

				if (this.shark.isOpenWaterPos(wx, wy, wz)) {
					this.targetX = wx + 0.5;
					this.targetY = wy + 0.5;
					this.targetZ = wz + 0.5;
					return;
				}
			}

			this.targetX = center.x + (this.shark.random.nextDouble() - 0.5) * 40.0;
			this.targetZ = center.z + (this.shark.random.nextDouble() - 0.5) * 40.0;
			this.targetY = this.shark.hasTerritory() ? this.shark.territoryMaxY - 6.0 : this.shark.getY();
		}
	}
}

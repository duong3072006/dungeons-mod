package com.chroniclekeeps.entity;

import com.chroniclekeeps.item.ArchonPrismGreatswordItem;
import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Pure-Crystal 3D GeckoLib Diamond Spear ({@code chroniclekeeps:archon_crystal_shard}) summoned by
 * {@link ArchonPrismGreatswordItem}'s {@code Mưa Tinh Thể Vệ Thần} ({@code Archon Crystal Rain}).
 *
 * <ul>
 *   <li><b>Same-Direction Diagonal Barrage ({@code 24°–32°} + {@code ±5°}):</b> Plunges obliquely along the
 *       caster's forward gaze at {@code ~1.5} blocks/tick with randomized synced scale ({@code 0.75f–1.35f})
 *       and axial spin ({@code 0°–360°}), leaving only a crisp thin white-violet tail streak ({@code #F0A6FF},
 *       size {@code 0.55f}).</li>
 *   <li><b>True Solid-Block Collision Only:</b> Strictly ignores tall grass, flowers, leaves, thin snow layers,
 *       water, and non-solid plants ({@code !state.getCollisionShape(level, pos).isEmpty()}). Direct mob hits
 *       deal damage mid-flight while the crystal keeps plunging until burying into solid earth below — ZERO
 *       mid-air floating shards!</li>
 *   <li><b>Deep 35%–45% Earth Burial ({@code 0.55–0.75} blocks along plunge vector):</b> Embeds deeply into the
 *       ground with amethyst + matching ground block debris ({@code 6–8} particles), 2-tick impact tremor, and
 *       holds its dramatic diagonal impalement for {@code 14} ticks before shattering cleanly into real
 *       {@link Blocks#AMETHYST_CLUSTER} fragments + {@link SoundEvents#AMETHYST_CLUSTER_BREAK}.</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaks/placements,
 *       ZERO floor magic circles, hard safety discard at {@code tickCount > 60}.</li>
 * </ul>
 */
public class ArchonCrystalShardEntity extends Entity implements GeoEntity {
	public static final int STATE_HOVERING = 0;
	public static final int STATE_FALLING  = 1;
	public static final int STATE_IMPALED  = 2;

	public static final int HOVER_DURATION_TICKS  = 6;
	public static final int IMPALE_DURATION_TICKS = 14;
	private static final int MAX_LIFETIME_TICKS   = 60;

	private static final double IMPACT_RADIUS             = 2.3;
	private static final float SHARD_BASE_DAMAGE          = 4.5f;
	private static final float PER_CAST_TARGET_DAMAGE_CAP = 15.0f;
	private static final float RESONANCE_BONUS_PER_STACK  = 2.5f;

	// Crisp slender white-violet tail streak (#F0A6FF, size 0.55f — ZERO smoke spam, ZERO END_ROD/ENTITY_EFFECT!)
	private static final DustParticleOptions TRAIL_STREAK_DUST =
		new DustParticleOptions(new Vector3f(0.941f, 0.651f, 1.000f), 0.55f);

	// Real physical amethyst cluster shatter fragments
	private static final BlockParticleOption AMETHYST_SHATTER_PARTICLE =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AMETHYST_CLUSTER.defaultBlockState());

	private static final EntityDataAccessor<Integer> DATA_STATE =
		SynchedEntityData.defineId(ArchonCrystalShardEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_STATE_TICKS =
		SynchedEntityData.defineId(ArchonCrystalShardEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_DIR_X =
		SynchedEntityData.defineId(ArchonCrystalShardEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_DIR_Y =
		SynchedEntityData.defineId(ArchonCrystalShardEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_DIR_Z =
		SynchedEntityData.defineId(ArchonCrystalShardEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_SPIN_YAW =
		SynchedEntityData.defineId(ArchonCrystalShardEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_MODEL_SCALE =
		SynchedEntityData.defineId(ArchonCrystalShardEntity.class, EntityDataSerializers.FLOAT);

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.archon_crystal_shard.idle");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	@Nullable
	private Map<UUID, Float> sharedCastDamageMap;
	@Nullable
	private Vec3 surfaceImpactPos;
	private double fallSpeed = 1.50;
	private int serverStateTicks = 0;
	private boolean hasDealtImpactDamage = false;

	public ArchonCrystalShardEntity(EntityType<? extends ArchonCrystalShardEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	/**
	 * Spawns a single pure-crystal 3D spear plunging obliquely along {@code playerHorizForward}
	 * ({@code 24°–32°} tilt off vertical, {@code ±5°} natural yaw variation), with randomized synced
	 * scale ({@code 0.75f–1.35f}) and axial spin ({@code 0°–360°}), safely respecting dungeon ceilings.
	 */
	public static ArchonCrystalShardEntity spawnDiagonal(
		ServerLevel sl,
		Player owner,
		Vec3 groundTarget,
		Vec3 playerHorizForward,
		double spawnHeightAboveGround,
		Map<UUID, Float> sharedCastDamageMap
	) {
		// Diagonal crystal rain angle: 24°–32° off vertical -Y, aligned with player's horizontal forward ±5°!
		double tiltRad = Math.toRadians(24.0 + sl.random.nextDouble() * 8.0);
		double yawPerturbRad = Math.toRadians((sl.random.nextDouble() - 0.5) * 10.0);

		double cosY = Math.cos(yawPerturbRad);
		double sinY = Math.sin(yawPerturbRad);
		Vec3 horizPlunge = new Vec3(
			playerHorizForward.x * cosY - playerHorizForward.z * sinY,
			0.0,
			playerHorizForward.x * sinY + playerHorizForward.z * cosY
		).normalize();

		double sinT = Math.sin(tiltRad);
		double cosT = Math.cos(tiltRad);
		Vec3 plungeDir = new Vec3(
			horizPlunge.x * sinT,
			-cosT,
			horizPlunge.z * sinT
		).normalize();

		// Backtrack along -plungeDir from groundTarget using true solid-block raycast (ignores grass/leaves!)
		double desiredBackDist = spawnHeightAboveGround / Math.max(0.5, cosT);
		Vec3 startCheck = groundTarget.add(0.0, 0.45, 0.0);
		Vec3 desiredSpawn = groundTarget.subtract(plungeDir.scale(desiredBackDist));
		BlockHitResult ceilHit = findFirstSolidBlockHit(sl, startCheck, desiredSpawn);

		Vec3 actualSpawn;
		if (ceilHit != null) {
			double clearance = ceilHit.getLocation().distanceTo(startCheck);
			double safeDist = Math.max(2.8, clearance - 1.25);
			actualSpawn = startCheck.subtract(plungeDir.scale(safeDist));
		} else {
			actualSpawn = desiredSpawn;
		}

		float randomScale = 0.75f + sl.random.nextFloat() * 0.60f; // 0.75f to 1.35f varied crystal sizes!

		ArchonCrystalShardEntity shard = new ArchonCrystalShardEntity(ModEntities.ARCHON_CRYSTAL_SHARD, sl);
		shard.ownerUuid = owner.getUUID();
		shard.sharedCastDamageMap = sharedCastDamageMap;
		shard.fallSpeed = 1.46 + sl.random.nextDouble() * 0.08; // ~1.50 blocks/tick crisp visible plunge
		shard.setPos(actualSpawn.x, actualSpawn.y, actualSpawn.z);
		shard.xo = actualSpawn.x;
		shard.yo = actualSpawn.y;
		shard.zo = actualSpawn.z;

		shard.entityData.set(DATA_STATE, STATE_HOVERING);
		shard.entityData.set(DATA_STATE_TICKS, 0);
		shard.entityData.set(DATA_DIR_X, (float) plungeDir.x);
		shard.entityData.set(DATA_DIR_Y, (float) plungeDir.y);
		shard.entityData.set(DATA_DIR_Z, (float) plungeDir.z);
		shard.entityData.set(DATA_SPIN_YAW, sl.random.nextFloat() * 360.0f);
		shard.entityData.set(DATA_MODEL_SCALE, randomScale);

		sl.addFreshEntity(shard);
		return shard;
	}

	/**
	 * Marches {@code from -> to} and returns the closest intersection against a TRUE solid block
	 * ({@code !state.getCollisionShape(level, pos).isEmpty()}), strictly ignoring tall grass, ferns,
	 * flowers, vines, thin snow layers ({@code <= 2} layers), leaf litter, and fluids.
	 */
	@Nullable
	public static BlockHitResult findFirstSolidBlockHit(ServerLevel sl, Vec3 from, Vec3 to) {
		Vec3 delta = to.subtract(from);
		double totalLen = delta.length();
		if (totalLen < 1.0E-4) {
			return null;
		}

		int steps = Math.max(2, (int) Math.ceil(totalLen / 0.20));
		Set<Long> visited = new HashSet<>();
		BlockHitResult bestHit = null;
		double bestDistSq = Double.MAX_VALUE;

		for (int i = 0; i <= steps; i++) {
			double t = i / (double) steps;
			Vec3 sample = from.add(delta.scale(t));
			BlockPos pos = BlockPos.containing(sample.x, sample.y, sample.z);
			if (!visited.add(pos.asLong())) {
				continue;
			}
			BlockHitResult hit = clipIfTrueSolid(sl, pos, from, to);
			if (hit != null) {
				double dSq = from.distanceToSqr(hit.getLocation());
				if (dSq < bestDistSq) {
					bestDistSq = dSq;
					bestHit = hit;
				}
			}
		}
		return bestHit;
	}

	@Nullable
	private static BlockHitResult clipIfTrueSolid(ServerLevel sl, BlockPos pos, Vec3 from, Vec3 to) {
		BlockState state = sl.getBlockState(pos);
		if (state.isAir() || !state.getFluidState().isEmpty()) {
			return null;
		}
		// Skip thin snow layers (1–2 layers) so crystals bury cleanly into the earth underneath
		if (state.is(Blocks.SNOW) && state.hasProperty(SnowLayerBlock.LAYERS) && state.getValue(SnowLayerBlock.LAYERS) <= 2) {
			return null;
		}
		VoxelShape shape = state.getCollisionShape(sl, pos);
		if (shape.isEmpty()) {
			return null;
		}
		if (state.canBeReplaced() && shape.max(Direction.Axis.Y) < 0.25) {
			return null;
		}
		BlockHitResult hit = shape.clip(from, to, pos);
		return (hit != null && hit.getType() == HitResult.Type.BLOCK) ? hit : null;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_STATE, STATE_HOVERING);
		builder.define(DATA_STATE_TICKS, 0);
		builder.define(DATA_DIR_X, 0.0f);
		builder.define(DATA_DIR_Y, -1.0f);
		builder.define(DATA_DIR_Z, 0.0f);
		builder.define(DATA_SPIN_YAW, 0.0f);
		builder.define(DATA_MODEL_SCALE, 1.0f);
	}

	public int getShardState() {
		return this.entityData.get(DATA_STATE);
	}

	public int getStateTicks() {
		return this.entityData.get(DATA_STATE_TICKS);
	}

	public float getDirX() {
		return this.entityData.get(DATA_DIR_X);
	}

	public float getDirY() {
		return this.entityData.get(DATA_DIR_Y);
	}

	public float getDirZ() {
		return this.entityData.get(DATA_DIR_Z);
	}

	public float getSpinYaw() {
		return this.entityData.get(DATA_SPIN_YAW);
	}

	public float getModelScale() {
		return this.entityData.get(DATA_MODEL_SCALE);
	}

	@Override
	public void tick() {
		super.tick();

		if (this.level().isClientSide) {
			return;
		}

		// Hard leak-prevention timeout (> 60 ticks)
		if (this.tickCount > MAX_LIFETIME_TICKS) {
			this.discard();
			return;
		}

		ServerLevel sl = (ServerLevel) this.level();
		int state = this.getShardState();
		this.serverStateTicks++;
		this.entityData.set(DATA_STATE_TICKS, this.serverStateTicks);

		if (state == STATE_HOVERING) {
			this.setDeltaMovement(Vec3.ZERO);
			if (this.serverStateTicks >= HOVER_DURATION_TICKS) {
				this.entityData.set(DATA_STATE, STATE_FALLING);
				this.serverStateTicks = 0;
				this.entityData.set(DATA_STATE_TICKS, 0);
				sl.playSound(null, this.getX(), this.getY(), this.getZ(),
					SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS,
					0.55f, 1.35f + sl.random.nextFloat() * 0.25f);
			}
			return;
		}

		if (state == STATE_FALLING) {
			tickFalling(sl);
			return;
		}

		if (state == STATE_IMPALED) {
			this.setDeltaMovement(Vec3.ZERO);
			if (this.serverStateTicks >= IMPALE_DURATION_TICKS) {
				shatterAndDiscard(sl);
			}
		}
	}

	private void tickFalling(ServerLevel sl) {
		Vec3 dir = new Vec3(this.getDirX(), this.getDirY(), this.getDirZ());
		if (dir.lengthSqr() < 1.0E-4) {
			dir = new Vec3(0.0, -1.0, 0.0);
		} else {
			dir = dir.normalize();
		}

		Vec3 curPos = this.position();
		Vec3 step = dir.scale(this.fallSpeed);
		Vec3 nextPos = curPos.add(step);
		float scale = this.getModelScale();

		// Crisp razor-thin white-violet tail streak directly behind the falling crystal (size 0.55f!)
		Vec3 tailA = curPos.subtract(dir.scale(1.25 * scale));
		Vec3 tailB = curPos.subtract(dir.scale(1.65 * scale));
		sl.sendParticles(TRAIL_STREAK_DUST, tailA.x, tailA.y, tailA.z, 1, 0.02, 0.02, 0.02, 0.0);
		sl.sendParticles(TRAIL_STREAK_DUST, tailB.x, tailB.y, tailB.z, 1, 0.02, 0.02, 0.02, 0.0);

		LivingEntity owner = resolveOwner(sl);

		// 1. Check direct enemy pierce mid-flight: triggers AoE hit immediately while crystal continues
		//    straight down to bury firmly into solid earth (prevents shards ever freezing mid-air!)
		if (!this.hasDealtImpactDamage) {
			AABB sweepBox = new AABB(curPos, nextPos).inflate(0.55);
			for (LivingEntity candidate : sl.getEntitiesOfClass(LivingEntity.class, sweepBox, e -> isValidTarget(e, owner))) {
				Optional<Vec3> hitOpt = candidate.getBoundingBox().inflate(0.32).clip(curPos, nextPos);
				if (hitOpt.isPresent()) {
					applyImpactDamageOnce(sl, owner, hitOpt.get());
					break;
				}
			}
		}

		// 2. Stop ONLY on a TRUE solid block with real collision shape (100% skips grass, flowers, snow, water!)
		BlockHitResult solidHit = findFirstSolidBlockHit(sl, curPos, nextPos);
		if (solidHit != null) {
			impaleIntoGround(sl, owner, solidHit, dir);
		} else {
			this.setDeltaMovement(step);
			this.setPos(nextPos.x, nextPos.y, nextPos.z);
			if (nextPos.y < sl.getMinBuildHeight() - 8) {
				this.discard();
			}
		}
	}

	private void impaleIntoGround(ServerLevel sl, @Nullable LivingEntity owner, BlockHitResult solidHit, Vec3 dir) {
		Vec3 surfacePos = solidHit.getLocation();
		BlockState groundState = sl.getBlockState(solidHit.getBlockPos());
		this.surfaceImpactPos = surfacePos;

		// Bury needle tip + 35%–45% of the lower crystal body deep INSIDE the solid ground block (0.55–0.75b scaled!)
		double embedDepth = (0.55 + sl.random.nextDouble() * 0.20) * this.getModelScale();
		Vec3 buriedPos = surfacePos.add(dir.scale(embedDepth));

		this.setDeltaMovement(Vec3.ZERO);
		this.setPos(buriedPos.x, buriedPos.y, buriedPos.z);
		this.entityData.set(DATA_STATE, STATE_IMPALED);
		this.serverStateTicks = 0;
		this.entityData.set(DATA_STATE_TICKS, 0);

		// Crisp physical impale burst right at ground entry point (6–8 particles: amethyst shards + ground soil/stone!)
		sl.playSound(null, surfacePos.x, surfacePos.y, surfacePos.z,
			SoundEvents.AMETHYST_CLUSTER_PLACE, SoundSource.PLAYERS,
			0.92f, 0.88f + sl.random.nextFloat() * 0.22f);
		sl.playSound(null, surfacePos.x, surfacePos.y, surfacePos.z,
			SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS,
			0.60f, 1.25f + sl.random.nextFloat() * 0.15f);

		sl.sendParticles(AMETHYST_SHATTER_PARTICLE, surfacePos.x, surfacePos.y + 0.12, surfacePos.z, 4, 0.18, 0.12, 0.18, 0.11);
		if (!groundState.isAir()) {
			BlockParticleOption soilBurst = new BlockParticleOption(ParticleTypes.BLOCK, groundState);
			sl.sendParticles(soilBurst, surfacePos.x, surfacePos.y + 0.10, surfacePos.z, 3, 0.22, 0.12, 0.22, 0.09);
		}

		// Deal AoE damage once if not already triggered on direct mob pierce mid-flight
		applyImpactDamageOnce(sl, owner, surfacePos);
	}

	private void applyImpactDamageOnce(ServerLevel sl, @Nullable LivingEntity owner, Vec3 center) {
		if (this.hasDealtImpactDamage) {
			return;
		}
		this.hasDealtImpactDamage = true;

		DamageSource source = (owner instanceof Player p)
			? sl.damageSources().indirectMagic(p, p)
			: sl.damageSources().magic();
		long now = sl.getServer().overworld().getGameTime();
		boolean playedResonanceShatter = false;

		AABB aoeBox = new AABB(
			center.x - IMPACT_RADIUS - 0.8, center.y - 1.5, center.z - IMPACT_RADIUS - 0.8,
			center.x + IMPACT_RADIUS + 0.8, center.y + 2.6, center.z + IMPACT_RADIUS + 0.8
		);
		for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, aoeBox, e -> isValidTarget(e, owner))) {
			double dx = target.getX() - center.x;
			double dz = target.getZ() - center.z;
			double allowedR = IMPACT_RADIUS + target.getBbWidth() * 0.5;
			if (dx * dx + dz * dz > allowedR * allowedR) {
				continue;
			}

			// 4.5f armor-piercing magic damage per shard, capped at 15.0f total base damage per target per cast
			float dmgToDeal = SHARD_BASE_DAMAGE;
			if (this.sharedCastDamageMap != null) {
				float alreadyDealt = this.sharedCastDamageMap.getOrDefault(target.getUUID(), 0.0f);
				float remaining = Math.max(0.0f, PER_CAST_TARGET_DAMAGE_CAP - alreadyDealt);
				dmgToDeal = Math.min(SHARD_BASE_DAMAGE, remaining);
				if (dmgToDeal > 0.0f) {
					this.sharedCastDamageMap.put(target.getUUID(), alreadyDealt + dmgToDeal);
				}
			}

			if (dmgToDeal > 0.0f && target.isAlive()) {
				target.invulnerableTime = 0;
				target.hurt(source, dmgToDeal);
			}

			// Inflict SLOWNESS III (2.5s / 50t) + WEAKNESS I (3.0s / 60t)
			target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 2));
			target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));

			// Consume all Amethyst Resonance stacks on FIRST shard hit (+2.5f magic damage/stack + big shatter!)
			int consumedStacks = ArchonPrismGreatswordItem.consumeResonanceStacks(target.getUUID(), now);
			if (consumedStacks > 0) {
				float resonanceBonus = consumedStacks * RESONANCE_BONUS_PER_STACK;
				if (target.isAlive()) {
					target.invulnerableTime = 0;
					target.hurt(source, resonanceBonus);
				}
				double tx = target.getX();
				double ty = target.getY() + target.getBbHeight() * 0.55;
				double tz = target.getZ();
				if (!playedResonanceShatter) {
					playedResonanceShatter = true;
					sl.playSound(null, tx, ty, tz,
						SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 1.30f, 1.05f);
					sl.playSound(null, tx, ty, tz,
						SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.15f, 1.25f);
				}
				sl.sendParticles(AMETHYST_SHATTER_PARTICLE, tx, ty, tz, 10 + consumedStacks * 3, 0.42, 0.45, 0.42, 0.16);
				sl.sendParticles(ParticleTypes.CRIT, tx, ty, tz, 6 + consumedStacks * 2, 0.35, 0.35, 0.35, 0.18);
			}
		}
	}

	private void shatterAndDiscard(ServerLevel sl) {
		Vec3 dir = new Vec3(this.getDirX(), this.getDirY(), this.getDirZ());
		if (dir.lengthSqr() > 1.0E-4) {
			dir = dir.normalize();
		} else {
			dir = new Vec3(0.0, -1.0, 0.0);
		}
		// Shatter right along the exposed above-ground crystal shaft!
		Vec3 origin = (this.surfaceImpactPos != null) ? this.surfaceImpactPos : this.position();
		Vec3 exposedMid = origin.subtract(dir.scale(0.55 * this.getModelScale()));

		sl.sendParticles(AMETHYST_SHATTER_PARTICLE, exposedMid.x, exposedMid.y, exposedMid.z, 12, 0.28, 0.40, 0.28, 0.14);
		float pitch = 1.00f + sl.random.nextFloat() * 0.35f;
		sl.playSound(null, exposedMid.x, exposedMid.y, exposedMid.z,
			SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.00f, pitch);
		this.discard();
	}

	@Nullable
	private LivingEntity resolveOwner(ServerLevel sl) {
		if (this.ownerUuid == null) {
			return null;
		}
		Player p = sl.getPlayerByUUID(this.ownerUuid);
		if (p != null) {
			return p;
		}
		Entity e = sl.getEntity(this.ownerUuid);
		return e instanceof LivingEntity le ? le : null;
	}

	private boolean isValidTarget(LivingEntity e, @Nullable LivingEntity owner) {
		if (!e.isAlive() || e.isSpectator()) {
			return false;
		}
		if (this.ownerUuid != null && e.getUUID().equals(this.ownerUuid)) {
			return false;
		}
		return owner == null || !e.isAlliedTo(owner);
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 128.0 * 128.0;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		if (tag.hasUUID("Owner")) {
			this.ownerUuid = tag.getUUID("Owner");
		}
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		if (this.ownerUuid != null) {
			tag.putUUID("Owner", this.ownerUuid);
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "shard_controller", 0, state -> state.setAndContinue(ANIM_IDLE)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}

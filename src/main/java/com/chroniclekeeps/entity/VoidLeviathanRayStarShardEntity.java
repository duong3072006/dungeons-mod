package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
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
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.UUID;

/**
 * 3D GeckoLib Falling Star-Shard Meteor ({@code chroniclekeeps:void_leviathan_ray_star_shard}) summoned
 * in 5-shard staggered waves by {@link com.chroniclekeeps.item.VoidLeviathanRayBowItem}'s Full-Charge skill
 * <b>Sao Băng Hải Quỷ Giáng Thế (Leviathan Starfall Barrage)</b>.
 *
 * <ul>
 *   <li>Spawns at {@code +11.0} blocks altitude (safely clamped below indoor dungeon ceilings), plunging obliquely
 *       at blazing speed ({@code ~1.95} b/t) with varied synced scale ({@code 0.85f–1.18f}) and axial spin.</li>
 *   <li>Strictly ignores tall grass, flowers, leaves, thin snow, and water via
 *       {@link ArchonCrystalShardEntity#findFirstSolidBlockHit}.</li>
 *   <li>On impact: explodes in a {@code 2.8}-block Astral Void shockwave dealing {@code 6.5f} AoE Void Magic damage
 *       with gentle inward gravity clustering pull and exact 3-layer celestial SFX ({@code ENDER_EYE_DEATH} +
 *       {@code AMETHYST_BLOCK_CHIME} + {@code GENERIC_EXPLODE}), burying deeply into solid rock for {@code 10} ticks
 *       before shattering cleanly. ZERO block breaking, ZERO fire, ZERO floor magic circles, 0 client imports.</li>
 * </ul>
 */
public class VoidLeviathanRayStarShardEntity extends Entity implements GeoEntity {
	public static final int STATE_FALLING = 0;
	public static final int STATE_IMPALED = 1;

	private static final int IMPALE_DURATION_TICKS = 10;
	private static final int MAX_LIFETIME_TICKS    = 50;
	private static final double EXPLOSION_RADIUS   = 2.80;
	private static final float EXPLOSION_DAMAGE    = 6.5f;

	private static final DustParticleOptions CYAN_COMET_DUST =
		new DustParticleOptions(new Vector3f(0.361f, 0.902f, 0.902f), 0.78f);
	private static final DustParticleOptions VIOLET_SHOCK_DUST =
		new DustParticleOptions(new Vector3f(0.482f, 0.247f, 0.894f), 1.00f);
	private static final BlockParticleOption CRYSTAL_SHATTER_PARTICLE =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AMETHYST_CLUSTER.defaultBlockState());

	private static final EntityDataAccessor<Integer> DATA_STATE =
		SynchedEntityData.defineId(VoidLeviathanRayStarShardEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_STATE_TICKS =
		SynchedEntityData.defineId(VoidLeviathanRayStarShardEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_DIR_X =
		SynchedEntityData.defineId(VoidLeviathanRayStarShardEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_DIR_Y =
		SynchedEntityData.defineId(VoidLeviathanRayStarShardEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_DIR_Z =
		SynchedEntityData.defineId(VoidLeviathanRayStarShardEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_SPIN_YAW =
		SynchedEntityData.defineId(VoidLeviathanRayStarShardEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_MODEL_SCALE =
		SynchedEntityData.defineId(VoidLeviathanRayStarShardEntity.class, EntityDataSerializers.FLOAT);

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.void_leviathan_ray_star_shard.idle");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	@Nullable
	private Vec3 surfaceImpactPos;
	private double targetFloorY = 0.0;
	private double plungeSpeed = 1.95;
	private int serverStateTicks = 0;

	public VoidLeviathanRayStarShardEntity(EntityType<? extends VoidLeviathanRayStarShardEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	/**
	 * Spawns a single 3D Void Star-Shard meteor at {@code +11.0} blocks altitude plunging obliquely
	 * toward {@code targetPoint} (clamped cleanly beneath solid ceilings).
	 */
	public static VoidLeviathanRayStarShardEntity spawnMeteor(
		ServerLevel sl,
		UUID ownerUuid,
		Vec3 targetPoint,
		Vec3 horizForward,
		double spawnAltitude
	) {
		double tiltRad = Math.toRadians(20.0 + sl.random.nextDouble() * 10.0);
		double yawPerturbRad = Math.toRadians((sl.random.nextDouble() - 0.5) * 18.0);

		double cosY = Math.cos(yawPerturbRad);
		double sinY = Math.sin(yawPerturbRad);
		Vec3 horizPlunge = new Vec3(
			horizForward.x * cosY - horizForward.z * sinY,
			0.0,
			horizForward.x * sinY + horizForward.z * cosY
		).normalize();

		double sinT = Math.sin(tiltRad);
		double cosT = Math.cos(tiltRad);
		Vec3 plungeDir = new Vec3(
			horizPlunge.x * sinT,
			-cosT,
			horizPlunge.z * sinT
		).normalize();

		// Backtrack from targetPoint to +11.0 blocks altitude along -plungeDir, respecting solid dungeon ceilings
		double backDist = spawnAltitude / Math.max(0.55, cosT);
		Vec3 checkOrigin = targetPoint.add(0.0, 0.50, 0.0);
		Vec3 desiredSpawn = targetPoint.subtract(plungeDir.scale(backDist));
		BlockHitResult ceilHit = ArchonCrystalShardEntity.findFirstSolidBlockHit(sl, checkOrigin, desiredSpawn);

		Vec3 actualSpawn;
		if (ceilHit != null) {
			double clearance = ceilHit.getLocation().distanceTo(checkOrigin);
			double safeDist = Math.max(3.2, clearance - 1.25);
			actualSpawn = checkOrigin.subtract(plungeDir.scale(safeDist));
		} else {
			actualSpawn = desiredSpawn;
		}

		float scale = 0.85f + sl.random.nextFloat() * 0.33f;

		VoidLeviathanRayStarShardEntity shard = new VoidLeviathanRayStarShardEntity(
			ModEntities.VOID_LEVIATHAN_RAY_STAR_SHARD, sl
		);
		shard.ownerUuid = ownerUuid;
		shard.targetFloorY = targetPoint.y - 0.25;
		shard.plungeSpeed = 1.90 + sl.random.nextDouble() * 0.16;
		shard.setPos(actualSpawn.x, actualSpawn.y, actualSpawn.z);
		shard.xo = actualSpawn.x;
		shard.yo = actualSpawn.y;
		shard.zo = actualSpawn.z;

		shard.entityData.set(DATA_STATE, STATE_FALLING);
		shard.entityData.set(DATA_STATE_TICKS, 0);
		shard.entityData.set(DATA_DIR_X, (float) plungeDir.x);
		shard.entityData.set(DATA_DIR_Y, (float) plungeDir.y);
		shard.entityData.set(DATA_DIR_Z, (float) plungeDir.z);
		shard.entityData.set(DATA_SPIN_YAW, sl.random.nextFloat() * 360.0f);
		shard.entityData.set(DATA_MODEL_SCALE, scale);

		sl.addFreshEntity(shard);
		return shard;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_STATE, STATE_FALLING);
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

		if (this.tickCount > MAX_LIFETIME_TICKS) {
			this.discard();
			return;
		}

		ServerLevel sl = (ServerLevel) this.level();
		this.serverStateTicks++;
		this.entityData.set(DATA_STATE_TICKS, this.serverStateTicks);

		if (this.getShardState() == STATE_IMPALED) {
			this.setDeltaMovement(Vec3.ZERO);
			if (this.serverStateTicks >= IMPALE_DURATION_TICKS) {
				shatterAndDiscard(sl);
			}
			return;
		}

		Vec3 dir = new Vec3(this.getDirX(), this.getDirY(), this.getDirZ()).normalize();
		Vec3 curPos = this.position();
		Vec3 nextPos = curPos.add(dir.scale(this.plungeSpeed));

		// Sleek falling comet trail (no screen spam, no floor circles)
		for (int i = 0; i < 3; i++) {
			double t = i / 3.0;
			double px = Mth.lerp(t, curPos.x, nextPos.x);
			double py = Mth.lerp(t, curPos.y, nextPos.y);
			double pz = Mth.lerp(t, curPos.z, nextPos.z);
			sl.sendParticles(CYAN_COMET_DUST, px, py, pz, 1, 0.04, 0.04, 0.04, 0.0);
			if (i == 1) {
				sl.sendParticles(ParticleTypes.END_ROD, px, py, pz, 1, 0.05, 0.05, 0.05, 0.01);
			}
		}

		// 1. Check true solid-block hit ONLY (skips tall grass, flowers, snow layers, fluids)
		BlockHitResult solidHit = ArchonCrystalShardEntity.findFirstSolidBlockHit(sl, curPos, nextPos);
		if (solidHit != null) {
			detonateAndImpale(sl, solidHit.getLocation(), dir, true);
			return;
		}

		// 2. Fallback aerial detonation when plunging over open void past target altitude (e.g. End void fights!)
		if (nextPos.y <= this.targetFloorY && this.tickCount >= 4) {
			detonateAndImpale(sl, nextPos, dir, false);
			return;
		}

		this.setDeltaMovement(dir.scale(this.plungeSpeed));
		this.setPos(nextPos.x, nextPos.y, nextPos.z);
	}

	private void detonateAndImpale(ServerLevel sl, Vec3 impactPos, Vec3 plungeDir, boolean solidBlock) {
		this.surfaceImpactPos = impactPos;
		LivingEntity owner = resolveOwner(sl);
		DamageSource shockSrc = (owner != null)
			? sl.damageSources().indirectMagic(this, owner)
			: sl.damageSources().magic();

		// Astral Void Shockwave Explosion (2.8b radius, 6.5f AoE Magic DMG + gentle inward gravity pull; 0 block breaks!)
		AABB area = new AABB(
			impactPos.x - EXPLOSION_RADIUS, impactPos.y - 1.5, impactPos.z - EXPLOSION_RADIUS,
			impactPos.x + EXPLOSION_RADIUS, impactPos.y + 3.0, impactPos.z + EXPLOSION_RADIUS
		);
		double radSq = EXPLOSION_RADIUS * EXPLOSION_RADIUS;

		for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, area, e -> isValidTarget(e, owner))) {
			Vec3 tc = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			if (tc.distanceToSqr(impactPos) > radSq) {
				continue;
			}
			if (owner != null) {
				target.setLastHurtByMob(owner);
				if (owner instanceof Player p) {
					target.setLastHurtByPlayer(p);
				}
			}

			target.invulnerableTime = 0;
			target.hurt(shockSrc, EXPLOSION_DAMAGE);

			if (target.isAlive()) {
				// Gentle inward gravity pull clustering nearby foes toward the meteor epicenter
				Vec3 toCenter = impactPos.subtract(target.position());
				Vec3 horizPull = new Vec3(toCenter.x, 0.0, toCenter.z);
				double dist = horizPull.length();
				if (dist > 0.25) {
					double pullStrength = Math.min(0.40, dist * 0.22);
					Vec3 pullVec = horizPull.scale(pullStrength / dist);
					Vec3 curVel = target.getDeltaMovement();
					target.setDeltaMovement(
						curVel.x * 0.45 + pullVec.x,
						Math.max(curVel.y, 0.14),
						curVel.z * 0.45 + pullVec.z
					);
					target.hurtMarked = true;
				}
			}
		}

		// Exact requested 3-layer impact SFX: ENDER_EYE_DEATH + AMETHYST_BLOCK_CHIME (0.75f) + GENERIC_EXPLODE (0.45f, 1.45f)
		sl.playSound(null, impactPos.x, impactPos.y, impactPos.z,
			SoundEvents.ENDER_EYE_DEATH, SoundSource.PLAYERS, 0.90f, 0.95f);
		sl.playSound(null, impactPos.x, impactPos.y, impactPos.z,
			SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.15f, 0.75f);
		sl.playSound(null, impactPos.x, impactPos.y, impactPos.z,
			SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.45f, 1.45f);

		// Clean 3D mid-air shockwave burst (ZERO floor decals!)
		sl.sendParticles(VIOLET_SHOCK_DUST, impactPos.x, impactPos.y + 0.5, impactPos.z, 10, 0.85, 0.45, 0.85, 0.0);
		sl.sendParticles(ParticleTypes.END_ROD, impactPos.x, impactPos.y + 0.5, impactPos.z, 8, 0.70, 0.50, 0.70, 0.08);
		sl.sendParticles(ParticleTypes.REVERSE_PORTAL, impactPos.x, impactPos.y + 0.4, impactPos.z, 12, 0.75, 0.45, 0.75, 0.12);
		sl.sendParticles(CRYSTAL_SHATTER_PARTICLE, impactPos.x, impactPos.y + 0.25, impactPos.z, 6, 0.35, 0.25, 0.35, 0.12);

		if (solidBlock) {
			// Embed 35%–42% of the 1.60b meteor spear deeply into solid earth along plunge vector
			double buryDepth = 0.62 * this.getModelScale();
			Vec3 buriedPos = impactPos.add(plungeDir.scale(buryDepth));
			this.setPos(buriedPos.x, buriedPos.y, buriedPos.z);
			this.setDeltaMovement(Vec3.ZERO);
			this.entityData.set(DATA_STATE, STATE_IMPALED);
			this.serverStateTicks = 0;
			this.entityData.set(DATA_STATE_TICKS, 0);
		} else {
			this.discard();
		}
	}

	private void shatterAndDiscard(ServerLevel sl) {
		Vec3 p = (this.surfaceImpactPos != null) ? this.surfaceImpactPos : this.position();
		sl.sendParticles(CRYSTAL_SHATTER_PARTICLE, p.x, p.y + 0.3, p.z, 6, 0.25, 0.25, 0.25, 0.10);
		sl.sendParticles(ParticleTypes.END_ROD, p.x, p.y + 0.3, p.z, 3, 0.20, 0.20, 0.20, 0.05);
		sl.playSound(null, p.x, p.y, p.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.65f, 1.35f);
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
		return distance < 144.0 * 144.0;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		if (tag.hasUUID("Owner")) {
			this.ownerUuid = tag.getUUID("Owner");
		}
		this.targetFloorY = tag.getDouble("TargetFloorY");
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		if (this.ownerUuid != null) {
			tag.putUUID("Owner", this.ownerUuid);
		}
		tag.putDouble("TargetFloorY", this.targetFloorY);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "star_shard_controller", 0, state -> state.setAndContinue(ANIM_IDLE)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


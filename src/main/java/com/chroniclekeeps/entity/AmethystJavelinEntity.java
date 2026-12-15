package com.chroniclekeeps.entity;

import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Skill 2 — <b>Phi Thương Trấn Ngục</b> ({@code RESONANCE_JAVELIN}).
 * High-velocity 3D crystal javelin that deals {@code 14.0} direct impact damage, embeds slanted
 * into the target surface/floor for {@code 1.0s} ({@code 20} ticks) vibrating with rising amethyst
 * chime &amp; basalt/calcite rubble crumbs (zero floor magic circles), then detonates in a pure
 * physical {@code 4.2}-block resonance shockwave ({@code 15.0} dmg, zero block destruction) and discards cleanly.
 */
public class AmethystJavelinEntity extends Entity implements GeoEntity {
	private static final EntityDataAccessor<Boolean> DATA_STUCK =
		SynchedEntityData.defineId(AmethystJavelinEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_STUCK_TICKS =
		SynchedEntityData.defineId(AmethystJavelinEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_LOCKED_YAW =
		SynchedEntityData.defineId(AmethystJavelinEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_LOCKED_PITCH =
		SynchedEntityData.defineId(AmethystJavelinEntity.class, EntityDataSerializers.FLOAT);

	public static final int RESONANCE_DURATION_TICKS = 20; // 1.00s embedded vibration warning
	private static final int MAX_FLIGHT_TICKS = 45;
	private static final float DIRECT_HIT_DAMAGE = 14.0f;
	private static final float DETONATION_DAMAGE = 15.0f;
	private static final double DETONATION_RADIUS = 4.2;

	private static final BlockParticleOption AMETHYST_PARTICLE =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AMETHYST_BLOCK.defaultBlockState());
	private static final BlockParticleOption BASALT_PARTICLE =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BASALT.defaultBlockState());
	private static final BlockParticleOption CALCITE_PARTICLE =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CALCITE.defaultBlockState());

	private static final RawAnimation ANIM_FLY = RawAnimation.begin().thenLoop("animation.amethyst_javelin.fly");
	private static final RawAnimation ANIM_STUCK = RawAnimation.begin().thenLoop("animation.amethyst_javelin.stuck");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	@Nullable
	private LivingEntity cachedOwner;
	private Vec3 velocity = Vec3.ZERO;
	private int flightTicks = 0;
	private int stuckTicks = 0;

	public AmethystJavelinEntity(EntityType<? extends AmethystJavelinEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	public AmethystJavelinEntity(Level level, LivingEntity owner, Vec3 origin, Vec3 direction) {
		this(ModEntities.AMETHYST_JAVELIN, level);
		this.ownerUuid = owner.getUUID();
		this.cachedOwner = owner;
		this.setPos(origin.x, origin.y, origin.z);
		Vec3 dir = direction.lengthSqr() > 1.0E-6 ? direction.normalize() : new Vec3(0.0, 0.0, 1.0);
		this.velocity = dir.scale(1.62);
		syncOrientationFromVelocity(dir);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_STUCK, false);
		builder.define(DATA_STUCK_TICKS, 0);
		builder.define(DATA_LOCKED_YAW, 0.0f);
		builder.define(DATA_LOCKED_PITCH, 0.0f);
	}

	public boolean isStuck() {
		return this.entityData.get(DATA_STUCK);
	}

	public int getStuckTicks() {
		return this.entityData.get(DATA_STUCK_TICKS);
	}

	public float getLockedYaw() {
		return this.entityData.get(DATA_LOCKED_YAW);
	}

	public float getLockedPitch() {
		return this.entityData.get(DATA_LOCKED_PITCH);
	}

	private void syncOrientationFromVelocity(Vec3 dir) {
		double horiz = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
		float yaw = (float) (Mth.atan2(dir.x, dir.z) * Mth.RAD_TO_DEG);
		float pitch = (float) (Mth.atan2(-dir.y, Math.max(1.0E-4, horiz)) * Mth.RAD_TO_DEG);
		this.setYRot(yaw);
		this.setXRot(pitch);
		this.yRotO = yaw;
		this.xRotO = pitch;
		this.entityData.set(DATA_LOCKED_YAW, yaw);
		this.entityData.set(DATA_LOCKED_PITCH, pitch);
	}

	@Nullable
	private LivingEntity resolveOwner(ServerLevel sl) {
		if (this.cachedOwner != null && this.cachedOwner.isAlive()) {
			return this.cachedOwner;
		}
		if (this.ownerUuid != null) {
			Entity e = sl.getEntity(this.ownerUuid);
			if (e instanceof LivingEntity le) {
				this.cachedOwner = le;
				return le;
			}
		}
		return null;
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}

		if (this.isStuck()) {
			tickEmbeddedResonance(sl);
		} else {
			tickFlight(sl);
		}
	}

	private void tickFlight(ServerLevel sl) {
		this.flightTicks++;
		if (this.flightTicks > MAX_FLIGHT_TICKS) {
			embedAt(sl, this.position(), this.velocity.normalize(), false);
			return;
		}

		// Slight natural gravity arc for imposing javelin weight
		this.velocity = this.velocity.add(0.0, -0.018, 0.0);
		Vec3 curPos = this.position();
		Vec3 nextPos = curPos.add(this.velocity);
		syncOrientationFromVelocity(this.velocity);

		// Trail crisp physical amethyst shatter shards along flight line
		sl.sendParticles(AMETHYST_PARTICLE, curPos.x, curPos.y, curPos.z, 3, 0.14, 0.14, 0.14, 0.06);

		// 1. Check block impact first along flight segment
		BlockHitResult blockHit = sl.clip(new ClipContext(
			curPos, nextPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
		));
		Vec3 entitySweepEnd = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : nextPos;

		// 2. Check direct entity impact along [curPos, entitySweepEnd]
		LivingEntity owner = resolveOwner(sl);
		AABB sweepBox = this.getBoundingBox().expandTowards(entitySweepEnd.subtract(curPos)).inflate(0.85);
		List<LivingEntity> candidates = sl.getEntitiesOfClass(LivingEntity.class, sweepBox, e ->
			e.isAlive() && !e.isSpectator()
				&& (owner == null || e != owner)
				&& !(e instanceof AmethystArchonEntity)
		);

		LivingEntity bestTarget = null;
		Vec3 bestHitPos = null;
		double bestDistSq = Double.MAX_VALUE;
		for (LivingEntity cand : candidates) {
			AABB box = cand.getBoundingBox().inflate(0.55);
			Optional<Vec3> hit = box.clip(curPos, entitySweepEnd);
			if (hit.isPresent()) {
				double d2 = curPos.distanceToSqr(hit.get());
				if (d2 < bestDistSq) {
					bestDistSq = d2;
					bestTarget = cand;
					bestHitPos = hit.get();
				}
			}
		}

		if (bestTarget != null && bestHitPos != null) {
			// Direct hit: 14.0 damage + light knockback, then embed slanted into floor/impact point!
			boolean hurt = owner != null
				? bestTarget.hurt(this.damageSources().mobAttack(owner), DIRECT_HIT_DAMAGE)
				: bestTarget.hurt(this.damageSources().generic(), DIRECT_HIT_DAMAGE);
			if (hurt) {
				Vec3 push = new Vec3(this.velocity.x, 0.0, this.velocity.z);
				if (push.lengthSqr() > 1.0E-5) {
					push = push.normalize();
					bestTarget.setDeltaMovement(bestTarget.getDeltaMovement().add(push.x * 0.55, 0.24, push.z * 0.55));
					bestTarget.hurtMarked = true;
				}
			}
			sl.sendParticles(AMETHYST_PARTICLE, bestHitPos.x, bestHitPos.y, bestHitPos.z, 14, 0.35, 0.35, 0.35, 0.16);
			// Snap embedded anchor smoothly onto solid floor right beneath impact if within 3.5 blocks
			Vec3 embedPos = snapToNearbyFloor(sl, bestHitPos);
			embedAt(sl, embedPos, this.velocity.normalize(), true);
			return;
		}

		if (blockHit.getType() != HitResult.Type.MISS) {
			embedAt(sl, blockHit.getLocation(), this.velocity.normalize(), false);
			return;
		}

		this.setPos(nextPos.x, nextPos.y, nextPos.z);
	}

	private Vec3 snapToNearbyFloor(ServerLevel sl, Vec3 impactPos) {
		BlockHitResult down = sl.clip(new ClipContext(
			impactPos.add(0.0, 0.3, 0.0),
			impactPos.add(0.0, -3.5, 0.0),
			ClipContext.Block.COLLIDER,
			ClipContext.Fluid.NONE,
			this
		));
		return down.getType() != HitResult.Type.MISS ? down.getLocation() : impactPos;
	}

	private void embedAt(ServerLevel sl, Vec3 pos, Vec3 dir, boolean fromEntityHit) {
		this.setPos(pos.x, pos.y, pos.z);
		this.velocity = Vec3.ZERO;
		this.stuckTicks = 0;

		// Ensure embedded javelin sticks in at a clean dramatic downward slant (28°..62°)
		double horiz = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
		float yaw = (float) (Mth.atan2(dir.x, dir.z) * Mth.RAD_TO_DEG);
		float pitch = (float) (Mth.atan2(-dir.y, Math.max(1.0E-4, horiz)) * Mth.RAD_TO_DEG);
		if (fromEntityHit || pitch < 26.0f) {
			pitch = Mth.clamp(pitch + 24.0f, 34.0f, 58.0f);
		}
		this.setYRot(yaw);
		this.setXRot(pitch);
		this.entityData.set(DATA_LOCKED_YAW, yaw);
		this.entityData.set(DATA_LOCKED_PITCH, pitch);
		this.entityData.set(DATA_STUCK, true);
		this.entityData.set(DATA_STUCK_TICKS, 0);

		sl.playSound(null, BlockPos.containing(pos), SoundEvents.BASALT_BREAK, this.getSoundSource(), 1.25f, 0.78f);
		sl.playSound(null, BlockPos.containing(pos), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.25f, 0.80f);
		sl.sendParticles(BASALT_PARTICLE, pos.x, pos.y + 0.15, pos.z, 10, 0.35, 0.15, 0.35, 0.12);
		sl.sendParticles(CALCITE_PARTICLE, pos.x, pos.y + 0.15, pos.z, 6, 0.30, 0.12, 0.30, 0.10);
	}

	private void tickEmbeddedResonance(ServerLevel sl) {
		this.stuckTicks++;
		this.entityData.set(DATA_STUCK_TICKS, this.stuckTicks);
		float frac = Mth.clamp((float) this.stuckTicks / (float) RESONANCE_DURATION_TICKS, 0.0f, 1.0f);

		// Rising harmonic amethyst chime (pitch 0.8 -> 1.8) warning of imminent detonation
		if (this.stuckTicks == 4 || this.stuckTicks == 8 || this.stuckTicks == 12 || this.stuckTicks == 15 || this.stuckTicks == 18) {
			float pitch = 0.80f + 1.00f * frac;
			sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.20f + 0.35f * frac, pitch);
		}

		// Pure physical rubble telegraph: basalt & calcite crumbs skittering outward around base (ZERO magic rings!)
		if (this.stuckTicks % 2 == 0) {
			double spread = 0.55 + frac * 1.45;
			sl.sendParticles(BASALT_PARTICLE, this.getX(), this.getY() + 0.18, this.getZ(), 4, spread, 0.12, spread, 0.10 + frac * 0.08);
			sl.sendParticles(CALCITE_PARTICLE, this.getX(), this.getY() + 0.18, this.getZ(), 3, spread, 0.10, spread, 0.08 + frac * 0.08);
			sl.sendParticles(AMETHYST_PARTICLE, this.getX(), this.getY() + 0.85, this.getZ(), 2, 0.30, 0.50, 0.30, 0.08);
		}

		if (this.stuckTicks >= RESONANCE_DURATION_TICKS) {
			detonate(sl);
		}
	}

	private void detonate(ServerLevel sl) {
		LivingEntity owner = resolveOwner(sl);
		Vec3 center = this.position();

		// Pure physical 4.2b shockwave — ZERO block destruction!
		sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, this.getSoundSource(), 1.75f, 0.82f);
		sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 1.25f, 0.62f);

		GauntletEffectsS2CPacket.sendToNearby(
			sl, owner != null ? owner.getId() : this.getId(),
			GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
			center, 0.62f, 10, 26.0f
		);

		// 28 crisp physical crystal & rock fragments bursting outward
		sl.sendParticles(AMETHYST_PARTICLE, center.x, center.y + 0.65, center.z, 16, 1.35, 0.75, 1.35, 0.28);
		sl.sendParticles(BASALT_PARTICLE, center.x, center.y + 0.45, center.z, 8, 1.45, 0.55, 1.45, 0.24);
		sl.sendParticles(CALCITE_PARTICLE, center.x, center.y + 0.45, center.z, 5, 1.20, 0.50, 1.20, 0.22);
		sl.sendParticles(ParticleTypes.CRIT, center.x, center.y + 0.75, center.z, 8, 1.25, 0.60, 1.25, 0.30);

		AABB blastBox = new AABB(
			center.x - DETONATION_RADIUS, center.y - 1.5, center.z - DETONATION_RADIUS,
			center.x + DETONATION_RADIUS, center.y + 3.6, center.z + DETONATION_RADIUS
		);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, blastBox, e ->
			e.isAlive() && !e.isSpectator()
				&& (owner == null || e != owner)
				&& !(e instanceof AmethystArchonEntity)
		);

		double maxR2 = DETONATION_RADIUS * DETONATION_RADIUS;
		for (LivingEntity victim : victims) {
			double dx = victim.getX() - center.x;
			double dz = victim.getZ() - center.z;
			if (dx * dx + dz * dz > maxR2) {
				continue;
			}
			boolean hurt = owner != null
				? victim.hurt(this.damageSources().mobAttack(owner), DETONATION_DAMAGE)
				: victim.hurt(this.damageSources().generic(), DETONATION_DAMAGE);
			if (hurt) {
				Vec3 push = new Vec3(dx, 0.0, dz);
				Vec3 norm = push.lengthSqr() > 1.0E-4 ? push.normalize() : new Vec3(0.0, 0.0, 1.0);
				victim.setDeltaMovement(victim.getDeltaMovement().add(norm.x * 0.68, 0.42, norm.z * 0.68));
				victim.hurtMarked = true;
			}
		}

		this.discard();
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "javelin_ctrl", 0, state ->
			state.setAndContinue(this.isStuck() ? ANIM_STUCK : ANIM_FLY)
		));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


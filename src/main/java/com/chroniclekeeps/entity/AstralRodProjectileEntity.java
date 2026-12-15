package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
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
import java.util.UUID;

/**
 * 3D GeckoLib Astral End-Rod bolt fired by {@link VoidLeviathanRayEntity} during
 * <b>Loạt Pháo End-Rod Tinh Vân</b> ({@code attack_endrod_starfall_barrage}) and radial burst of
 * <b>Xung Nổ Lõi Hư Không &amp; Bão Cánh</b> ({@code attack_void_maelstrom_pulse}).
 * Curves gently toward target when homing is enabled (cleanly dodgeable), trails {@code END_ROD} +
 * {@code REVERSE_PORTAL}, and bursts with {@code DRAGON_BREATH} + {@code SHULKER_BULLET_HIT} on hit.
 * ZERO client imports, ZERO block destruction, ZERO block placement.
 */
public class AstralRodProjectileEntity extends Entity implements GeoEntity {
	private static final EntityDataAccessor<Float> DATA_FLIGHT_YAW =
		SynchedEntityData.defineId(AstralRodProjectileEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_FLIGHT_PITCH =
		SynchedEntityData.defineId(AstralRodProjectileEntity.class, EntityDataSerializers.FLOAT);

	private static final RawAnimation ANIM_SPIN = RawAnimation.begin().thenLoop("animation.astral_rod.spin");

	private static final double FLIGHT_SPEED    = 1.32;
	private static final double HOMING_TURN_RAD = 3.6 * Mth.DEG_TO_RAD; // gentle dodgeable curve
	private static final int HOMING_TICKS       = 14;
	private static final int MAX_FLIGHT_TICKS   = 60;
	private static final float DIRECT_DAMAGE    = 10.0f;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	@Nullable
	private VoidLeviathanRayEntity cachedOwner;
	@Nullable
	private UUID targetUuid;
	private Vec3 velocity = Vec3.ZERO;
	private int flightTicks = 0;

	public AstralRodProjectileEntity(EntityType<? extends AstralRodProjectileEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	public AstralRodProjectileEntity(
		ServerLevel sl,
		VoidLeviathanRayEntity owner,
		@Nullable LivingEntity target,
		Vec3 spawnPos,
		Vec3 initDir
	) {
		this(ModEntities.ASTRAL_ROD, sl);
		this.ownerUuid = owner.getUUID();
		this.cachedOwner = owner;
		this.targetUuid = target != null ? target.getUUID() : null;
		this.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
		this.velocity = initDir.normalize().scale(FLIGHT_SPEED);
		updateOrientationFromVelocity(this.velocity);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_FLIGHT_YAW, 0.0f);
		builder.define(DATA_FLIGHT_PITCH, 0.0f);
	}

	public float getFlightYaw() {
		return this.entityData.get(DATA_FLIGHT_YAW);
	}

	public float getFlightPitch() {
		return this.entityData.get(DATA_FLIGHT_PITCH);
	}

	@Override
	public boolean fireImmune() {
		return true;
	}

	private void updateOrientationFromVelocity(Vec3 v) {
		double horiz = Math.sqrt(v.x * v.x + v.z * v.z);
		float yaw = (float) (Mth.atan2(v.z, v.x) * Mth.RAD_TO_DEG) - 90.0f;
		float pitch = (float) (Mth.atan2(-v.y, Math.max(1.0E-4, horiz)) * Mth.RAD_TO_DEG);
		this.setYRot(yaw);
		this.setXRot(pitch);
		this.entityData.set(DATA_FLIGHT_YAW, yaw);
		this.entityData.set(DATA_FLIGHT_PITCH, pitch);
	}

	@Nullable
	private VoidLeviathanRayEntity resolveOwner(ServerLevel sl) {
		if (this.cachedOwner != null && this.cachedOwner.isAlive()) {
			return this.cachedOwner;
		}
		if (this.ownerUuid != null) {
			Entity e = sl.getEntity(this.ownerUuid);
			if (e instanceof VoidLeviathanRayEntity boss) {
				this.cachedOwner = boss;
				return boss;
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

		VoidLeviathanRayEntity owner = resolveOwner(sl);
		this.flightTicks++;
		if (this.flightTicks > MAX_FLIGHT_TICKS || this.velocity.lengthSqr() < 1.0E-5) {
			this.discard();
			return;
		}

		// Gentle curved homing toward target during early flight (dodgeable!)
		if (this.targetUuid != null && this.flightTicks <= HOMING_TICKS) {
			Entity te = sl.getEntity(this.targetUuid);
			if (te instanceof LivingEntity target && target.isAlive()) {
				Vec3 aimPoint = target.position().add(0.0, target.getBbHeight() * 0.52, 0.0);
				Vec3 toTarget = aimPoint.subtract(this.position());
				if (toTarget.lengthSqr() > 1.2) {
					Vec3 curDir = this.velocity.normalize();
					Vec3 desDir = toTarget.normalize();
					double dot = Mth.clamp(curDir.dot(desDir), -1.0, 1.0);
					double ang = Math.acos(dot);
					if (ang > 1.0E-4) {
						double blend = Math.min(1.0, HOMING_TURN_RAD / ang);
						this.velocity = curDir.lerp(desDir, blend).normalize().scale(FLIGHT_SPEED);
					}
				}
			}
		}

		Vec3 from = this.position();
		Vec3 to = from.add(this.velocity);

		// 1. Direct living entity hit along swept segment
		AABB sweepBox = new AABB(from, to).inflate(0.65);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, sweepBox, e ->
			e.isAlive() && !e.isSpectator() && e != owner && !(e instanceof VoidLeviathanRayEntity)
		);
		for (LivingEntity victim : victims) {
			if (victim.getBoundingBox().inflate(0.45).clip(from, to).isPresent()
				|| victim.getBoundingBox().inflate(0.45).contains(from)) {
				if (victim.hurt(this.damageSources().indirectMagic(this, owner), DIRECT_DAMAGE)) {
					Vec3 kb = this.velocity.normalize();
					victim.setDeltaMovement(victim.getDeltaMovement().add(kb.x * 0.45, 0.22, kb.z * 0.45));
					victim.hurtMarked = true;
				}
				burstImpact(sl, victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0));
				this.discard();
				return;
			}
		}

		// 2. Solid collider block impact (ZERO block destruction, ZERO block placement)
		BlockHitResult hit = sl.clip(new ClipContext(
			from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
		));
		if (hit.getType() != HitResult.Type.MISS) {
			burstImpact(sl, hit.getLocation());
			this.discard();
			return;
		}

		this.setPos(to.x, to.y, to.z);
		updateOrientationFromVelocity(this.velocity);

		// Starry End Rod + Reverse Portal curved flight wake every tick
		Vec3 mid = from.lerp(to, 0.5);
		sl.sendParticles(ParticleTypes.END_ROD, from.x, from.y, from.z, 2, 0.06, 0.06, 0.06, 0.02);
		sl.sendParticles(ParticleTypes.END_ROD, mid.x, mid.y, mid.z, 1, 0.04, 0.04, 0.04, 0.01);
		sl.sendParticles(ParticleTypes.REVERSE_PORTAL, from.x, from.y, from.z, 3, 0.14, 0.14, 0.14, 0.05);
	}

	private void burstImpact(ServerLevel sl, Vec3 center) {
		sl.sendParticles(ParticleTypes.DRAGON_BREATH, center.x, center.y, center.z, 18, 0.45, 0.45, 0.45, 0.08);
		sl.sendParticles(ParticleTypes.END_ROD, center.x, center.y, center.z, 14, 0.35, 0.35, 0.35, 0.14);
		sl.sendParticles(ParticleTypes.REVERSE_PORTAL, center.x, center.y, center.z, 10, 0.30, 0.30, 0.30, 0.10);
		sl.playSound(null, center.x, center.y, center.z, SoundEvents.SHULKER_BULLET_HIT, this.getSoundSource(), 1.15f, 1.25f);
		sl.playSound(null, center.x, center.y, center.z, SoundEvents.AMETHYST_CLUSTER_BREAK, this.getSoundSource(), 0.90f, 1.40f);
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		if (tag.hasUUID("Owner")) this.ownerUuid = tag.getUUID("Owner");
		if (tag.hasUUID("Target")) this.targetUuid = tag.getUUID("Target");
		this.flightTicks = tag.getInt("FlightTicks");
		this.velocity = new Vec3(tag.getDouble("Vx"), tag.getDouble("Vy"), tag.getDouble("Vz"));
		if (this.velocity.lengthSqr() > 1.0E-5) {
			updateOrientationFromVelocity(this.velocity);
		}
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		if (this.ownerUuid != null) tag.putUUID("Owner", this.ownerUuid);
		if (this.targetUuid != null) tag.putUUID("Target", this.targetUuid);
		tag.putInt("FlightTicks", this.flightTicks);
		tag.putDouble("Vx", this.velocity.x);
		tag.putDouble("Vy", this.velocity.y);
		tag.putDouble("Vz", this.velocity.z);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "spin", 0, state -> state.setAndContinue(ANIM_SPIN)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}

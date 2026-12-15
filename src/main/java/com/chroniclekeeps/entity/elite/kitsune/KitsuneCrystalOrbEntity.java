package com.chroniclekeeps.entity.elite.kitsune;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Faceted Amethyst Crystal Orb projectile fired during {@link SilverKitsuneEntity}'s
 * {@code Amethyst Orb Barrage} skill:
 * <ul>
 *   <li>Gentle angular homing ({@code ~2.3°/tick}) during the first 36 ticks so agile players can sidestep cleanly.</li>
 *   <li>Controlled-density vanilla {@code WITCH} and {@code DRAGON_BREATH} particle trails with Distance LOD.</li>
 *   <li>Zero block destruction — shatters cleanly into glowing crystal sparks on hit.</li>
 * </ul>
 */
public final class KitsuneCrystalOrbEntity extends Projectile {
	private static final int MAX_LIFETIME_TICKS = 76;
	private static final double FLIGHT_SPEED = 0.72;
	private static final double MAX_HOMING_TURN_RAD = 0.040; // ~2.3 deg/tick: fair & dodgeable by strafing!
	private static final float IMPACT_DAMAGE = 7.5f;

	private static final EntityDataAccessor<Float> DATA_ORB_SCALE =
		SynchedEntityData.defineId(KitsuneCrystalOrbEntity.class, EntityDataSerializers.FLOAT);

	@Nullable
	private UUID homingTargetUuid = null;
	private int ageTicks = 0;

	public KitsuneCrystalOrbEntity(EntityType<? extends KitsuneCrystalOrbEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	public KitsuneCrystalOrbEntity(
		Level level,
		LivingEntity owner,
		@Nullable LivingEntity target,
		Vec3 spawnPos,
		Vec3 initialDir
	) {
		this(ModEntities.SILVER_KITSUNE_ORB, level);
		this.setOwner(owner);
		this.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
		if (target != null && target.isAlive()) {
			this.homingTargetUuid = target.getUUID();
		}
		Vec3 dir = initialDir.lengthSqr() > 1.0E-6 ? initialDir.normalize() : new Vec3(0.0, 0.0, 1.0);
		this.setDeltaMovement(dir.scale(FLIGHT_SPEED));
		this.setOrbScale(0.32f);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_ORB_SCALE, 0.32f);
	}

	public float getOrbScale() {
		return this.entityData.get(DATA_ORB_SCALE);
	}

	public void setOrbScale(float scale) {
		this.entityData.set(DATA_ORB_SCALE, Mth.clamp(scale, 0.16f, 0.75f));
	}

	@Override
	public void tick() {
		super.tick();
		this.ageTicks++;

		if (!this.level().isClientSide && this.ageTicks > MAX_LIFETIME_TICKS) {
			shatter(false);
			return;
		}

		// Gentle dodgeable homing during first 36 ticks on server
		if (!this.level().isClientSide
			&& this.ageTicks <= 36
			&& this.homingTargetUuid != null
			&& this.level() instanceof ServerLevel serverLevel) {
			Entity targetEntity = serverLevel.getEntity(this.homingTargetUuid);
			if (targetEntity instanceof LivingEntity living
				&& living.isAlive()
				&& !(living instanceof Player p && (p.isCreative() || p.isSpectator()))) {
				Vec3 curVel = this.getDeltaMovement();
				double speed = curVel.length();
				if (speed > 0.05) {
					Vec3 curDir = curVel.scale(1.0 / speed);
					Vec3 aimPos = living.position().add(0.0, living.getBbHeight() * 0.52, 0.0);
					Vec3 desiredDir = aimPos.subtract(this.position());
					if (desiredDir.lengthSqr() > 0.04) {
						desiredDir = desiredDir.normalize();
						double dot = Mth.clamp(curDir.dot(desiredDir), -1.0, 1.0);
						double angle = Math.acos(dot);
						if (angle > 1.0E-4) {
							double step = Math.min(angle, MAX_HOMING_TURN_RAD);
							Vec3 steered = curDir.lerp(desiredDir, step / angle).normalize();
							this.setDeltaMovement(steered.scale(FLIGHT_SPEED));
						}
					}
				}
			}
		}

		Vec3 vel = this.getDeltaMovement();
		HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
		if (hit.getType() != HitResult.Type.MISS) {
			this.onHit(hit);
			return;
		}

		this.setPos(this.getX() + vel.x, this.getY() + vel.y, this.getZ() + vel.z);

		// Lightweight controlled-density trail with 44-block Distance LOD on client
		if (this.level().isClientSide && (this.tickCount & 1) == 0) {
			Player nearest = this.level().getNearestPlayer(this, 44.0);
			if (nearest != null) {
				this.level().addParticle(
					ParticleTypes.WITCH,
					this.getX() + (this.random.nextDouble() - 0.5) * 0.16,
					this.getY() + (this.random.nextDouble() - 0.5) * 0.16,
					this.getZ() + (this.random.nextDouble() - 0.5) * 0.16,
					-vel.x * 0.10, -vel.y * 0.10, -vel.z * 0.10
				);
				if ((this.tickCount & 3) == 0) {
					this.level().addParticle(
						ParticleTypes.DRAGON_BREATH,
						this.getX(), this.getY(), this.getZ(),
						0.0, 0.01, 0.0
					);
				}
			}
		}
	}

	@Override
	protected boolean canHitEntity(Entity entity) {
		if (!super.canHitEntity(entity)) {
			return false;
		}
		Entity owner = this.getOwner();
		if (entity == owner || entity instanceof SilverKitsuneEntity) {
			return false;
		}
		return !(entity instanceof Player p && (p.isCreative() || p.isSpectator()));
	}

	@Override
	protected void onHitEntity(EntityHitResult result) {
		super.onHitEntity(result);
		if (this.level().isClientSide) {
			return;
		}
		Entity hit = result.getEntity();
		Entity owner = this.getOwner();
		if (hit instanceof LivingEntity living && living.isAlive()) {
			var src = (owner instanceof LivingEntity livingOwner)
				? this.damageSources().indirectMagic(this, livingOwner)
				: this.damageSources().magic();
			if (living.hurt(src, IMPACT_DAMAGE)) {
				Vec3 push = this.getDeltaMovement().normalize();
				living.push(push.x * 0.34, 0.15, push.z * 0.34);
				living.hurtMarked = true;
			}
		}
		shatter(true);
	}

	@Override
	protected void onHitBlock(BlockHitResult result) {
		super.onHitBlock(result);
		if (!this.level().isClientSide) {
			shatter(false);
		}
	}

	private void shatter(boolean hitTarget) {
		if (this.level() instanceof ServerLevel serverLevel) {
			serverLevel.playSound(
				null, this.getX(), this.getY(), this.getZ(),
				SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE,
				hitTarget ? 0.95f : 0.68f, 1.12f + this.random.nextFloat() * 0.22f
			);
			serverLevel.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY(), this.getZ(), 10, 0.25, 0.25, 0.25, 0.08);
			serverLevel.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY(), this.getZ(), 4, 0.18, 0.18, 0.18, 0.08);
		}
		this.discard();
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putInt("OrbAge", this.ageTicks);
		if (this.homingTargetUuid != null) {
			tag.putUUID("HomingTarget", this.homingTargetUuid);
		}
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.ageTicks = tag.getInt("OrbAge");
		if (tag.hasUUID("HomingTarget")) {
			this.homingTargetUuid = tag.getUUID("HomingTarget");
		}
	}
}

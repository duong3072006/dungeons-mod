package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.particles.DustParticleOptions;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 3D Golden-Cyan Khopesh Crescent Wave projectile ({@code chroniclekeeps:anubis_khopesh_wave})
 * fired in a 3-way solar fan ({@code 0°, ±20°}) by Anubis Executioner's Skill 3 (Thái Dương Quang Trảm).
 *
 * <p>Zero gravity, swept substep collision (no tunneling), golden-cyan wingtip trails, crisp 3D burst on hit,
 * and strictly ZERO block destruction upon wall impact.</p>
 */
public class AnubisKhopeshWaveEntity extends Projectile {
	public static final int MAX_LIFETIME_TICKS = 38;
	public static final double WAVE_SPEED = 1.45;

	private static final DustParticleOptions SOLAR_GOLD_DUST =
		new DustParticleOptions(new Vector3f(1.00f, 0.82f, 0.30f), 0.95f);
	private static final DustParticleOptions ANUBIS_CYAN_DUST =
		new DustParticleOptions(new Vector3f(0.10f, 0.85f, 0.85f), 0.85f);

	private static final EntityDataAccessor<Float> DATA_SLASH_ROLL =
		SynchedEntityData.defineId(AnubisKhopeshWaveEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_DAMAGE =
		SynchedEntityData.defineId(AnubisKhopeshWaveEntity.class, EntityDataSerializers.FLOAT);

	private final Set<Integer> hitEntityIds = new HashSet<>();
	private int lifeTicks = 0;

	public AnubisKhopeshWaveEntity(EntityType<? extends AnubisKhopeshWaveEntity> entityType, Level level) {
		super(entityType, level);
		this.setNoGravity(true);
	}

	public AnubisKhopeshWaveEntity(
		Level level,
		LivingEntity owner,
		Vec3 origin,
		Vec3 direction,
		float slashRollDegrees,
		float damage
	) {
		this(ModEntities.ANUBIS_KHOPESH_WAVE, level);
		this.setOwner(owner);
		this.setPos(origin.x, origin.y, origin.z);
		this.setSlashRoll(slashRollDegrees);
		this.setDamage(damage);

		Vec3 norm = direction.lengthSqr() > 1.0E-6
			? direction.normalize()
			: Vec3.directionFromRotation(0.0f, owner.getYRot());
		Vec3 velocity = norm.scale(WAVE_SPEED);
		this.setDeltaMovement(velocity);
		this.syncRotationFromVelocity(velocity);
		this.yRotO = this.getYRot();
		this.xRotO = this.getXRot();
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_SLASH_ROLL, 0.0f);
		builder.define(DATA_DAMAGE, 13.0f);
	}

	public float getSlashRoll() {
		return this.entityData.get(DATA_SLASH_ROLL);
	}

	public void setSlashRoll(float degrees) {
		this.entityData.set(DATA_SLASH_ROLL, degrees);
	}

	public float getDamage() {
		return this.entityData.get(DATA_DAMAGE);
	}

	public void setDamage(float damage) {
		this.entityData.set(DATA_DAMAGE, damage);
	}

	private void syncRotationFromVelocity(Vec3 vel) {
		double horiz = vel.horizontalDistance();
		if (horiz > 1.0E-5 || Math.abs(vel.y) > 1.0E-5) {
			this.setYRot((float) (Mth.atan2(vel.x, vel.z) * Mth.RAD_TO_DEG));
			this.setXRot((float) (Mth.atan2(vel.y, horiz) * Mth.RAD_TO_DEG));
		}
	}

	@Override
	public void tick() {
		super.tick();
		this.lifeTicks++;

		Vec3 vel = this.getDeltaMovement();
		if (vel.lengthSqr() < 1.0E-5) {
			if (this.lifeTicks > 30 && !this.level().isClientSide) {
				this.discard();
			}
			return;
		}
		if (this.lifeTicks > MAX_LIFETIME_TICKS) {
			if (!this.level().isClientSide) {
				this.discard();
			}
			return;
		}

		this.syncRotationFromVelocity(vel);
		Vec3 curPos = this.position();
		Vec3 nextPos = curPos.add(vel);

		// Solid wall collision — ZERO terrain destruction!
		BlockHitResult blockHit = this.level().clip(new ClipContext(
			curPos,
			nextPos,
			ClipContext.Block.COLLIDER,
			ClipContext.Fluid.NONE,
			this
		));
		if (blockHit.getType() != HitResult.Type.MISS) {
			if (!this.level().isClientSide) {
				this.spawnImpactBurst(blockHit.getLocation());
				this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 1.30f);
				this.discard();
			}
			return;
		}

		this.setPos(nextPos.x, nextPos.y, nextPos.z);
		this.checkInsideBlocks();

		if (this.level().isClientSide) {
			this.spawnClientTrail(vel);
		} else {
			this.checkEntityCollisions(curPos, nextPos, vel);
		}
	}

	private void spawnClientTrail(Vec3 vel) {
		Vec3 fwd = vel.normalize();
		Vec3 worldUp = Math.abs(fwd.y) > 0.92 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 right = fwd.cross(worldUp).normalize();
		Vec3 up = right.cross(fwd).normalize();

		float rollRad = this.getSlashRoll() * Mth.DEG_TO_RAD;
		float cr = Mth.cos(rollRad);
		float sr = Mth.sin(rollRad);
		Vec3 tiltedRight = right.scale(cr).add(up.scale(sr));

		for (int side : new int[]{-1, 1}) {
			Vec3 tip = this.position()
				.add(tiltedRight.scale(side * 1.95))
				.add(fwd.scale(-0.55));
			this.level().addParticle(
				side < 0 ? SOLAR_GOLD_DUST : ANUBIS_CYAN_DUST,
				tip.x, tip.y, tip.z,
				-fwd.x * 0.06, 0.01, -fwd.z * 0.06
			);
		}
	}

	private void checkEntityCollisions(Vec3 from, Vec3 to, Vec3 vel) {
		Entity owner = this.getOwner();
		AABB sweepBox = new AABB(from, to).inflate(1.75, 1.15, 1.75);
		List<LivingEntity> targets = this.level().getEntitiesOfClass(
			LivingEntity.class,
			sweepBox,
			e -> e.isAlive()
				&& e != owner
				&& !(e instanceof AnubisExecutionerEntity)
				&& !this.hitEntityIds.contains(e.getId())
				&& (!(e instanceof Player p) || (!p.isCreative() && !p.isSpectator()))
		);

		if (targets.isEmpty()) {
			return;
		}

		Vec3 dir = vel.normalize();
		float dmg = this.getDamage();
		for (LivingEntity victim : targets) {
			AABB hitVol = victim.getBoundingBox().inflate(1.55, 0.85, 1.55);
			boolean intersected = hitVol.clip(from, to).isPresent() || hitVol.contains(from) || hitVol.contains(to);
			if (!intersected) {
				for (int s = 1; s <= 3; s++) {
					if (hitVol.contains(from.lerp(to, s * 0.25))) {
						intersected = true;
						break;
					}
				}
			}
			if (!intersected) {
				continue;
			}

			this.hitEntityIds.add(victim.getId());
			boolean hurt = victim.hurt(
				owner instanceof LivingEntity livingOwner
					? this.damageSources().indirectMagic(this, livingOwner)
					: this.damageSources().magic(),
				dmg
			);
			if (hurt) {
				victim.setDeltaMovement(victim.getDeltaMovement().add(dir.x * 0.55, 0.20, dir.z * 0.55));
				victim.hurtMarked = true;
				this.spawnImpactBurst(victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0));
				this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.10f, 1.15f);
				this.playSound(SoundEvents.BELL_RESONATE, 0.65f, 1.45f);
			}
		}
	}

	private void spawnImpactBurst(Vec3 pos) {
		if (this.level() instanceof ServerLevel sl) {
			sl.addFreshEntity(AnubisVfxEntity.create(
				sl,
				pos,
				AnubisVfxEntity.VARIANT_KHOPESH_SLASH_ARC,
				this.getYRot(),
				0.0f,
				this.getSlashRoll() + 35.0f,
				2.35f,
				7,
				0
			));
			sl.sendParticles(SOLAR_GOLD_DUST, pos.x, pos.y, pos.z, 8, 0.35, 0.30, 0.35, 0.06);
			sl.sendParticles(ANUBIS_CYAN_DUST, pos.x, pos.y, pos.z, 5, 0.30, 0.25, 0.30, 0.05);
		}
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
	protected void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putFloat("SlashRoll", this.getSlashRoll());
		tag.putFloat("Damage", this.getDamage());
		tag.putInt("LifeTicks", this.lifeTicks);
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (tag.contains("SlashRoll")) {
			this.setSlashRoll(tag.getFloat("SlashRoll"));
		}
		if (tag.contains("Damage")) {
			this.setDamage(tag.getFloat("Damage"));
		}
		this.lifeTicks = tag.getInt("LifeTicks");
	}
}


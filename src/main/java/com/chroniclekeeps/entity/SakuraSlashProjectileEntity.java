package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.particles.DustParticleOptions;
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
 * Sakura Crescent Slash wave projectile ({@code chroniclekeeps:sakura_slash_projectile})
 * launched by the Cherry Shogun's Skill 3 (Bán Nguyệt Anh Đào Trảm).
 *
 * <p>Travels swiftly ({@code 1.85 blocks/tick}) with zero gravity, swept multi-substep hit
 * detection (zero tunneling), trailing {@link ParticleTypes#CHERRY_LEAVES} and cherry-pink dust,
 * and discards cleanly upon solid block collision with zero terrain destruction.</p>
 */
public class SakuraSlashProjectileEntity extends Projectile {
	public static final int MAX_LIFETIME_TICKS = 36;
	public static final double SLASH_SPEED = 1.85;

	private static final DustParticleOptions SAKURA_AURA_DUST =
		new DustParticleOptions(new Vector3f(1.00f, 0.33f, 0.66f), 1.05f);
	private static final DustParticleOptions SAKURA_CORE_DUST =
		new DustParticleOptions(new Vector3f(1.00f, 0.94f, 0.97f), 0.90f);

	private static final EntityDataAccessor<Float> DATA_SLASH_ROLL =
		SynchedEntityData.defineId(SakuraSlashProjectileEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_DAMAGE =
		SynchedEntityData.defineId(SakuraSlashProjectileEntity.class, EntityDataSerializers.FLOAT);

	private final Set<Integer> hitEntityIds = new HashSet<>();
	private int lifeTicks = 0;

	public SakuraSlashProjectileEntity(EntityType<? extends SakuraSlashProjectileEntity> entityType, Level level) {
		super(entityType, level);
		this.setNoGravity(true);
	}

	public SakuraSlashProjectileEntity(
		Level level,
		LivingEntity owner,
		Vec3 origin,
		Vec3 direction,
		float slashRollDegrees,
		float damage
	) {
		this(ModEntities.SAKURA_SLASH_PROJECTILE, level);
		this.setOwner(owner);
		this.setPos(origin.x, origin.y, origin.z);
		this.setSlashRoll(slashRollDegrees);
		this.setDamage(damage);

		Vec3 norm = direction.lengthSqr() > 1.0E-6
			? direction.normalize()
			: Vec3.directionFromRotation(0.0f, owner.getYRot());
		Vec3 velocity = norm.scale(SLASH_SPEED);
		this.setDeltaMovement(velocity);
		this.syncRotationFromVelocity(velocity);
		this.yRotO = this.getYRot();
		this.xRotO = this.getXRot();
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_SLASH_ROLL, 0.0f);
		builder.define(DATA_DAMAGE, 15.0f);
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
			if (this.lifeTicks > 40 && !this.level().isClientSide) {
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

		// Solid block hit check (ZERO block damage!)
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
				this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.05f, 1.55f);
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
		Vec3 tiltedUp = up.scale(cr).subtract(right.scale(sr));

		// Twin crisp energy trails tracking the two outer crescent horn tips!
		for (int side : new int[]{-1, 1}) {
			Vec3 tip = this.position()
				.add(tiltedRight.scale(side * 2.05))
				.add(fwd.scale(-0.65));
			this.level().addParticle(SAKURA_CORE_DUST, tip.x, tip.y, tip.z, -fwd.x * 0.05, 0.005, -fwd.z * 0.05);
			this.level().addParticle(SAKURA_AURA_DUST, tip.x, tip.y, tip.z, -fwd.x * 0.09, 0.01, -fwd.z * 0.09);
		}

		// Gentle spiraling cherry blossom petals behind the crescent wake
		double spin = this.tickCount * 0.65;
		Vec3 spiralPos = this.position()
			.add(tiltedRight.scale(Math.cos(spin) * 1.35))
			.add(tiltedUp.scale(Math.sin(spin) * 0.45))
			.add(fwd.scale(-0.35));
		this.level().addParticle(
			ParticleTypes.CHERRY_LEAVES,
			spiralPos.x, spiralPos.y, spiralPos.z,
			-fwd.x * 0.08, 0.025, -fwd.z * 0.08
		);
	}

	private void checkEntityCollisions(Vec3 from, Vec3 to, Vec3 vel) {
		Entity owner = this.getOwner();
		AABB sweepBox = new AABB(from, to).inflate(1.85, 1.15, 1.85);
		List<LivingEntity> targets = this.level().getEntitiesOfClass(
			LivingEntity.class,
			sweepBox,
			e -> e.isAlive()
				&& e != owner
				&& !(e instanceof CherryShogunEntity)
				&& !this.hitEntityIds.contains(e.getId())
				&& (!(e instanceof Player p) || (!p.isCreative() && !p.isSpectator()))
		);

		if (targets.isEmpty()) {
			return;
		}

		Vec3 dir = vel.normalize();
		float dmg = this.getDamage();
		for (LivingEntity victim : targets) {
			AABB hitVol = victim.getBoundingBox().inflate(1.65, 0.85, 1.65);
			boolean intersected = hitVol.clip(from, to).isPresent() || hitVol.contains(from) || hitVol.contains(to);
			if (!intersected) {
				for (int s = 1; s <= 3; s++) {
					Vec3 sample = from.lerp(to, s * 0.25);
					if (hitVol.contains(sample)) {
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
				victim.setDeltaMovement(victim.getDeltaMovement().add(dir.x * 0.56, 0.22, dir.z * 0.56));
				victim.hurtMarked = true;
				this.spawnImpactBurst(victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0));
				this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.15f, 1.35f);
				this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.1f, 1.45f);
			}
		}
	}

	private void spawnImpactBurst(Vec3 pos) {
		if (this.level() instanceof ServerLevel sl) {
			// Crisp 3D spatial CROSS_SLASH on hit/wall impact + 10 cherry blossom petals!
			sl.addFreshEntity(SakuraSlashVfxEntity.create(
				sl,
				pos,
				SakuraSlashVfxEntity.VARIANT_CROSS_SLASH,
				this.getYRot(),
				(this.random.nextFloat() - 0.5f) * 24.0f,
				this.getSlashRoll() + (this.random.nextFloat() - 0.5f) * 30.0f,
				2.15f,
				8,
				0
			));
			sl.sendParticles(ParticleTypes.CHERRY_LEAVES, pos.x, pos.y, pos.z, 10, 0.40, 0.35, 0.40, 0.14);
			sl.sendParticles(SAKURA_CORE_DUST, pos.x, pos.y, pos.z, 4, 0.22, 0.20, 0.22, 0.04);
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


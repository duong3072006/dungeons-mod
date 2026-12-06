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
 * Radiant Crescent Slash projectile launched by The Ashen King (Skill 1: Radiant Slash).
 *
 * Travels rapidly (1.95 blocks/tick) with an adjustable roll angle (+25° / -25° X-cross),
 * swept multi-substep collision (zero tunneling), and instant hit registration (invulnerableTime = 0,
 * hurtMarked = true, zero mid-combo fire lock).
 */
public class RadiantSlashEntity extends Projectile {
	public static final int MAX_LIFETIME_TICKS = 34;
	public static final double SLASH_SPEED = 1.95;
	private static final DustParticleOptions GOLDEN_TRAIL_DUST =
		new DustParticleOptions(new Vector3f(1.0f, 0.78f, 0.28f), 1.4f);

	private static final EntityDataAccessor<Float> DATA_SLASH_ROLL =
		SynchedEntityData.defineId(RadiantSlashEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_DAMAGE =
		SynchedEntityData.defineId(RadiantSlashEntity.class, EntityDataSerializers.FLOAT);

	private final Set<Integer> hitEntityIds = new HashSet<>();
	private int lifeTicks = 0;

	public RadiantSlashEntity(EntityType<? extends RadiantSlashEntity> entityType, Level level) {
		super(entityType, level);
		this.setNoGravity(true);
	}

	public RadiantSlashEntity(
		Level level,
		LivingEntity owner,
		Vec3 origin,
		Vec3 direction,
		float slashRollDegrees,
		float damage
	) {
		this(ModEntities.RADIANT_SLASH, level);
		this.setOwner(owner);
		this.setPos(origin.x, origin.y, origin.z);
		this.setSlashRoll(slashRollDegrees);
		this.setDamage(damage);

		Vec3 norm = direction.lengthSqr() > 1.0E-6 ? direction.normalize() : Vec3.directionFromRotation(0.0f, owner.getYRot());
		Vec3 velocity = norm.scale(SLASH_SPEED);
		this.setDeltaMovement(velocity);
		this.syncRotationFromVelocity(velocity);
		this.yRotO = this.getYRot();
		this.xRotO = this.getXRot();
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_SLASH_ROLL, 0.0f);
		builder.define(DATA_DAMAGE, 11.0f);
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
		if (vel.lengthSqr() < 1.0E-5 || this.lifeTicks > MAX_LIFETIME_TICKS) {
			if (!this.level().isClientSide) {
				this.discard();
			}
			return;
		}

		this.syncRotationFromVelocity(vel);
		Vec3 curPos = this.position();
		Vec3 nextPos = curPos.add(vel);

		// Check solid block collision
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
				this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.1f, 1.35f);
				this.discard();
			}
			return;
		}

		// Move cleanly without drag or gravity
		this.setPos(nextPos.x, nextPos.y, nextPos.z);
		this.checkInsideBlocks();

		// Ribbon trail along the tilted crescent arc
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

		// Scatter END_ROD & golden dust across the sweeping 3.4-block crescent span
		for (int i = -2; i <= 2; i++) {
			double frac = i * 0.5;
			double sweepBack = -(frac * frac) * 0.45;
			Vec3 p = this.position()
				.add(tiltedRight.scale(frac * 1.55))
				.add(fwd.scale(sweepBack));
			if (i == 0 || this.random.nextBoolean()) {
				this.level().addParticle(
					GOLDEN_TRAIL_DUST,
					p.x, p.y, p.z,
					-fwd.x * 0.04, 0.01, -fwd.z * 0.04
				);
			}
			if (this.random.nextInt(2) == 0) {
				this.level().addParticle(
					ParticleTypes.END_ROD,
					p.x, p.y, p.z,
					(this.random.nextDouble() - 0.5) * 0.06,
					(this.random.nextDouble() - 0.5) * 0.06,
					(this.random.nextDouble() - 0.5) * 0.06
				);
			}
		}
	}

	private void checkEntityCollisions(Vec3 from, Vec3 to, Vec3 vel) {
		Entity owner = this.getOwner();
		// Enlarged swept AABB covering entire prevPos -> nextPos motion at 1.95 blocks/tick
		AABB sweepBox = new AABB(from, to).inflate(1.75, 1.15, 1.75);
		List<LivingEntity> targets = this.level().getEntitiesOfClass(
			LivingEntity.class,
			sweepBox,
			e -> e.isAlive()
				&& e != owner
				&& !CathedralKingEntity.isCathedralAlly(e)
				&& !this.hitEntityIds.contains(e.getId())
				&& (!(e instanceof Player p) || (!p.isCreative() && !p.isSpectator()))
		);

		if (targets.isEmpty()) {
			return;
		}

		Vec3 dir = vel.normalize();
		float dmg = this.getDamage();
		for (LivingEntity victim : targets) {
			// Verify swept segment intersection across 4 sub-steps against crescent hit volume (zero tunneling)
			AABB hitVol = victim.getBoundingBox().inflate(1.55, 0.85, 1.55);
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
			// Instant hit registration: clear invulnerableTime (timeUntilRegen) so X-cross slash #1 + #2 BOTH land immediately!
			victim.invulnerableTime = 0;
			boolean hurt = victim.hurt(
				owner instanceof LivingEntity livingOwner
					? this.damageSources().mobProjectile(this, livingOwner)
					: this.damageSources().magic(),
				dmg
			);
			if (hurt) {
				victim.setDeltaMovement(victim.getDeltaMovement().add(dir.x * 0.58, 0.22, dir.z * 0.58));
				victim.hurtMarked = true;
				// Zero mid-combo burn DOT so Slash #1 never triggers burn i-frames before Slash #2!
				this.spawnImpactBurst(victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0));
				this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.25f, 1.25f);
				this.playSound(SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 1.15f);
			}
		}
	}

	private void spawnImpactBurst(Vec3 pos) {
		if (this.level() instanceof ServerLevel serverLevel) {
			serverLevel.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 8, 0.40, 0.40, 0.40, 0.14);
			serverLevel.sendParticles(ParticleTypes.FLAME, pos.x, pos.y, pos.z, 6, 0.32, 0.32, 0.32, 0.08);
			serverLevel.sendParticles(GOLDEN_TRAIL_DUST, pos.x, pos.y, pos.z, 6, 0.45, 0.35, 0.45, 0.05);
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


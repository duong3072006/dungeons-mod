package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;

/**
 * 3D Eastern Sakura Spirit Dragon Head projectile ({@code chroniclekeeps:sakura_dragon_projectile})
 * unleashed by Cherry Shogun's Skill 5 — Cư Hợp Long Ngâm Trảm (Sakura Dragon Iaijutsu).
 *
 * <ul>
 *   <li>Flies at {@code 1.45 blocks/tick} with gentle soft-homing ({@code max 4.0°/tick}) during its first
 *       {@code 12 ticks} so players can dodge laterally, then locks strictly straight up to {@code 60 ticks}.</li>
 *   <li>Trails a sinusoidal double-helix spectral dragon body (client particles) and perpendicular vertical
 *       sonic-boom {@link SakuraDomainVfxEntity} rings every {@code 4 ticks}.</li>
 *   <li>Detonates on entity or solid-block hit with hybrid physical+magic damage, knockback, brief Slowness,
 *       {@code 3.2b} splash, 3D shockwave + crossed spatial slashes, and zero block destruction.</li>
 * </ul>
 */
public class SakuraDragonProjectileEntity extends Projectile implements GeoEntity {
	public static final double DRAGON_SPEED = 1.45;
	public static final int MAX_LIFETIME_TICKS = 60;
	private static final int HOMING_TICKS = 12;
	private static final float MAX_TURN_PER_TICK_RAD = 4.0f * Mth.DEG_TO_RAD;
	private static final double SPLASH_RADIUS = 3.2;

	private static final DustParticleOptions DRAGON_PINK_DUST =
		new DustParticleOptions(new Vector3f(1.00f, 0.33f, 0.66f), 1.35f);
	private static final DustParticleOptions DRAGON_CRIMSON_DUST =
		new DustParticleOptions(new Vector3f(0.60f, 0.06f, 0.21f), 1.25f);
	private static final DustParticleOptions DRAGON_CORE_DUST =
		new DustParticleOptions(new Vector3f(1.00f, 0.94f, 0.97f), 1.05f);

	private static final RawAnimation ANIM_ROAR_FLY =
		RawAnimation.begin().thenLoop("animation.sakura_dragon.roar_fly");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	private int lifeTicks = 0;
	private int targetEntityId = -1;
	private boolean detonated = false;

	public SakuraDragonProjectileEntity(EntityType<? extends SakuraDragonProjectileEntity> entityType, Level level) {
		super(entityType, level);
		this.setNoGravity(true);
	}

	public SakuraDragonProjectileEntity(
		Level level,
		LivingEntity owner,
		@Nullable LivingEntity target,
		Vec3 origin,
		Vec3 initialDir
	) {
		this(ModEntities.SAKURA_DRAGON_PROJECTILE, level);
		this.setOwner(owner);
		this.setPos(origin.x, origin.y, origin.z);
		this.targetEntityId = (target != null && target.isAlive()) ? target.getId() : -1;

		Vec3 dir = initialDir.lengthSqr() > 1.0E-6
			? initialDir.normalize()
			: Vec3.directionFromRotation(0.0f, owner.getYRot()).normalize();
		Vec3 vel = dir.scale(DRAGON_SPEED);
		this.setDeltaMovement(vel);
		this.syncRotationFromVelocity(vel);
		this.yRotO = this.getYRot();
		this.xRotO = this.getXRot();
	}

	@Override
	protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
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
				if (!this.detonated && this.lifeTicks > MAX_LIFETIME_TICKS) {
					this.detonateAt(this.position(), null);
				} else {
					this.discard();
				}
			}
			return;
		}

		// Soft homing (max 4.0°/tick) strictly during the first 12 ticks!
		if (!this.level().isClientSide && this.lifeTicks <= HOMING_TICKS && this.targetEntityId >= 0) {
			Entity targetEnt = this.level().getEntity(this.targetEntityId);
			if (targetEnt instanceof LivingEntity livingTarget && livingTarget.isAlive()
				&& (!(livingTarget instanceof Player p) || (!p.isCreative() && !p.isSpectator()))) {
				Vec3 targetCenter = livingTarget.position().add(0.0, livingTarget.getBbHeight() * 0.52, 0.0);
				Vec3 toTarget = targetCenter.subtract(this.position());
				if (toTarget.lengthSqr() > 0.25) {
					Vec3 curDir = vel.normalize();
					Vec3 desiredDir = toTarget.normalize();
					double dot = Mth.clamp(curDir.dot(desiredDir), -1.0, 1.0);
					double angle = Math.acos(dot);
					if (angle > 1.0E-4) {
						double frac = Math.min(1.0, MAX_TURN_PER_TICK_RAD / angle);
						Vec3 newDir = curDir.lerp(desiredDir, frac).normalize();
						vel = newDir.scale(DRAGON_SPEED);
						this.setDeltaMovement(vel);
						this.hasImpulse = true;
					}
				}
			}
		}

		this.syncRotationFromVelocity(vel);
		Vec3 curPos = this.position();
		Vec3 nextPos = curPos.add(vel);

		// Solid block hit check (ZERO block destruction!)
		BlockHitResult blockHit = this.level().clip(new ClipContext(
			curPos, nextPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
		));
		if (blockHit.getType() != HitResult.Type.MISS) {
			if (!this.level().isClientSide) {
				this.detonateAt(blockHit.getLocation(), null);
			}
			return;
		}

		if (!this.level().isClientSide) {
			LivingEntity directHit = findDirectVictim(curPos, nextPos);
			if (directHit != null) {
				this.detonateAt(directHit.position().add(0.0, directHit.getBbHeight() * 0.5, 0.0), directHit);
				return;
			}
			// Every 4 ticks, spawn a perpendicular vertical sonic-boom shockwave ring behind the roaring dragon head!
			if (this.lifeTicks % 4 == 0 && this.level() instanceof ServerLevel sl) {
				Vec3 backPos = curPos.subtract(vel.normalize().scale(0.85));
				sl.addFreshEntity(SakuraDomainVfxEntity.createVerticalRing(
					sl, backPos, this.getYRot(), this.getXRot(), 1.85f, 8, SakuraDomainVfxEntity.STYLE_SAKURA
				));
			}
		}

		this.setPos(nextPos.x, nextPos.y, nextPos.z);
		this.checkInsideBlocks();

		if (this.level().isClientSide) {
			spawnDoubleHelixDragonTail(vel);
		}
	}

	private void spawnDoubleHelixDragonTail(Vec3 vel) {
		Vec3 fwd = vel.normalize();
		Vec3 worldUp = Math.abs(fwd.y) > 0.92 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 right = fwd.cross(worldUp).normalize();
		Vec3 up = right.cross(fwd).normalize();

		// Sinuous double-helix spectral dragon body trailing behind the dragon's neck!
		for (int s = 0; s < 3; s++) {
			double backDist = 0.75 + s * 0.50;
			double phase = (this.tickCount * 0.85) - s * 0.65;
			double rad = 0.68 + 0.14 * Math.sin(phase * 0.7);
			Vec3 spine = this.position().subtract(fwd.scale(backDist));

			Vec3 offA = right.scale(Math.cos(phase) * rad).add(up.scale(Math.sin(phase) * rad));
			Vec3 offB = offA.scale(-1.0);

			Vec3 pA = spine.add(offA);
			Vec3 pB = spine.add(offB);
			this.level().addParticle(DRAGON_PINK_DUST, pA.x, pA.y, pA.z, -fwd.x * 0.04, 0.01, -fwd.z * 0.04);
			this.level().addParticle(DRAGON_CRIMSON_DUST, pB.x, pB.y, pB.z, -fwd.x * 0.04, 0.01, -fwd.z * 0.04);
			if (s == 0) {
				this.level().addParticle(DRAGON_CORE_DUST, spine.x, spine.y, spine.z, -fwd.x * 0.03, 0.0, -fwd.z * 0.03);
			}
		}

		// Swirling cherry leaves & sparse END_ROD dragon aura sparks
		double pAng = this.tickCount * 1.1;
		Vec3 leafPos = this.position()
			.subtract(fwd.scale(1.1))
			.add(right.scale(Math.cos(pAng) * 0.95))
			.add(up.scale(Math.sin(pAng) * 0.85));
		this.level().addParticle(ParticleTypes.CHERRY_LEAVES, leafPos.x, leafPos.y, leafPos.z, -fwd.x * 0.10, 0.02, -fwd.z * 0.10);
		if (this.tickCount % 2 == 0) {
			this.level().addParticle(ParticleTypes.END_ROD, leafPos.x, leafPos.y, leafPos.z, 0.0, 0.01, 0.0);
		}
	}

	@Nullable
	private LivingEntity findDirectVictim(Vec3 from, Vec3 to) {
		Entity owner = this.getOwner();
		AABB sweep = new AABB(from, to).inflate(1.25, 1.10, 1.25);
		List<LivingEntity> list = this.level().getEntitiesOfClass(
			LivingEntity.class,
			sweep,
			e -> e.isAlive()
				&& e != owner
				&& !(e instanceof CherryShogunEntity)
				&& (!(e instanceof Player p) || (!p.isCreative() && !p.isSpectator()))
		);
		for (LivingEntity cand : list) {
			AABB vol = cand.getBoundingBox().inflate(1.05, 0.95, 1.05);
			if (vol.clip(from, to).isPresent() || vol.contains(from) || vol.contains(to)) {
				return cand;
			}
		}
		return null;
	}

	private void detonateAt(Vec3 pos, @Nullable LivingEntity directVictim) {
		if (this.detonated) {
			return;
		}
		this.detonated = true;

		if (this.level() instanceof ServerLevel sl) {
			Entity owner = this.getOwner();
			LivingEntity livingOwner = owner instanceof LivingEntity le ? le : null;
			Vec3 dir = this.getDeltaMovement().lengthSqr() > 1.0E-5 ? this.getDeltaMovement().normalize() : new Vec3(0, 0, 1);

			// Splash & direct hybrid physical + armor-piercing magic damage in 3.2b radius!
			AABB splashBox = new AABB(pos, pos).inflate(SPLASH_RADIUS, 2.8, SPLASH_RADIUS);
			List<LivingEntity> victims = sl.getEntitiesOfClass(
				LivingEntity.class,
				splashBox,
				e -> e.isAlive()
					&& e != owner
					&& !(e instanceof CherryShogunEntity)
					&& (!(e instanceof Player p) || (!p.isCreative() && !p.isSpectator()))
			);
			for (LivingEntity victim : victims) {
				boolean isDirect = (victim == directVictim);
				double dist = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0).distanceTo(pos);
				if (!isDirect && dist > SPLASH_RADIUS) {
					continue;
				}
				float physDmg = isDirect ? 14.0f : 7.5f;
				float magicDmg = isDirect ? 8.0f : 4.5f;

				if (livingOwner != null) {
					victim.hurt(this.damageSources().mobAttack(livingOwner), physDmg);
					victim.invulnerableTime = 0;
					victim.hurt(this.damageSources().indirectMagic(this, livingOwner), magicDmg);
				} else {
					victim.hurt(this.damageSources().magic(), physDmg + magicDmg);
				}

				Vec3 push = victim.position().subtract(pos);
				Vec3 pushDir = push.horizontalDistanceSqr() > 1.0E-4
					? new Vec3(push.x, 0.0, push.z).normalize()
					: new Vec3(dir.x, 0.0, dir.z).normalize();
				double kb = isDirect ? 0.95 : 0.62;
				victim.setDeltaMovement(victim.getDeltaMovement().add(pushDir.x * kb, 0.36, pushDir.z * kb));
				victim.hurtMarked = true;
				victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1));
			}

			// Grand Impact VFX: 4.5b golden-sakura SHOCKWAVE_RING + 2 crossed 3D CROSS_SLASH tears + 25 CHERRY_LEAVES!
			sl.addFreshEntity(SakuraDomainVfxEntity.create(
				sl, new Vec3(pos.x, Math.max(pos.y - 0.85, this.getY() - 0.5), pos.z),
				SakuraDomainVfxEntity.VARIANT_SHOCKWAVE_RING, 4.5f, 13, SakuraDomainVfxEntity.STYLE_GOLD
			));
			sl.addFreshEntity(SakuraSlashVfxEntity.create(
				sl, pos, SakuraSlashVfxEntity.VARIANT_CROSS_SLASH, this.getYRot(), 10.0f, 24.0f, 3.4f, 9, 0
			));
			sl.addFreshEntity(SakuraSlashVfxEntity.create(
				sl, pos, SakuraSlashVfxEntity.VARIANT_CROSS_SLASH, this.getYRot() + 55.0f, -18.0f, -32.0f, 3.2f, 9, 1
			));
			sl.sendParticles(ParticleTypes.CHERRY_LEAVES, pos.x, pos.y, pos.z, 25, 1.05, 0.95, 1.05, 0.22);
			sl.sendParticles(DRAGON_CORE_DUST, pos.x, pos.y, pos.z, 10, 0.55, 0.55, 0.55, 0.08);
			sl.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 8, 0.65, 0.65, 0.65, 0.14);

			// Layered Dragon Roar + crisp spirit explosion audio
			sl.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ENDER_DRAGON_GROWL, this.getSoundSource(), 1.15f, 1.45f);
			sl.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 0.95f, 1.35f);
			sl.playSound(null, pos.x, pos.y, pos.z, SoundEvents.AMETHYST_CLUSTER_BREAK, this.getSoundSource(), 1.15f, 1.25f);
		}
		this.discard();
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "dragon_controller", 0, state -> state.setAndContinue(ANIM_ROAR_FLY)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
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
	protected void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putInt("LifeTicks", this.lifeTicks);
		tag.putInt("TargetId", this.targetEntityId);
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.lifeTicks = tag.getInt("LifeTicks");
		this.targetEntityId = tag.getInt("TargetId");
	}
}


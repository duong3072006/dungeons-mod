package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;

/**
 * 3D Spinning Amethyst Crystal Shard projectile ({@code chroniclekeeps:amethyst_shard})
 * fired in a 5-shard fan volley by {@link AmethystArchonEntity}'s Skill 4 (Bão Mảnh Pha Lê).
 *
 * <ul>
 *   <li>High-speed aerodynamic flight ({@code 1.55 blocks/tick}) spinning along its roll axis.</li>
 *   <li>Deals {@code 10.0} damage on impact and shatters physically into {@code AMETHYST_BLOCK} fragments.</li>
 *   <li>ZERO block destruction, ZERO floor magic circles, strictly server-safe.</li>
 * </ul>
 */
public class AmethystShardProjectileEntity extends Projectile implements GeoEntity {
	public static final double SHARD_SPEED     = 1.55;
	public static final float  SHARD_DAMAGE    = 10.0f;
	public static final int    MAX_LIFE_TICKS  = 46;

	private static final RawAnimation ANIM_SPIN =
		RawAnimation.begin().thenLoop("animation.amethyst_shard.spin");

	private static final BlockParticleOption AMETHYST_SHATTER =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AMETHYST_BLOCK.defaultBlockState());
	private static final BlockParticleOption BASALT_SPARK =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BASALT.defaultBlockState());

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private int lifeTicks = 0;

	public AmethystShardProjectileEntity(EntityType<? extends AmethystShardProjectileEntity> type, Level level) {
		super(type, level);
		this.setNoGravity(true);
	}

	public AmethystShardProjectileEntity(Level level, LivingEntity owner, Vec3 origin, Vec3 dir) {
		this(ModEntities.AMETHYST_SHARD, level);
		this.setOwner(owner);
		this.setPos(origin.x, origin.y, origin.z);
		Vec3 norm = dir.lengthSqr() > 1.0E-6
			? dir.normalize()
			: Vec3.directionFromRotation(0.0f, owner.getYRot()).normalize();
		Vec3 vel = norm.scale(SHARD_SPEED);
		this.setDeltaMovement(vel);
		syncOrientation(vel);
		this.yRotO = this.getYRot();
		this.xRotO = this.getXRot();
	}

	@Override
	protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
	}

	private void syncOrientation(Vec3 vel) {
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
		if (vel.lengthSqr() < 1.0E-5 || this.lifeTicks > MAX_LIFE_TICKS) {
			if (!this.level().isClientSide) {
				shatter((ServerLevel) this.level(), this.position());
			}
			return;
		}

		syncOrientation(vel);
		Vec3 from = this.position();
		Vec3 to = from.add(vel);

		if (this.level().isClientSide) {
			if (this.tickCount % 2 == 0) {
				this.level().addParticle(AMETHYST_SHATTER, from.x, from.y, from.z,
					(this.random.nextDouble() - 0.5) * 0.08,
					(this.random.nextDouble() - 0.5) * 0.08,
					(this.random.nextDouble() - 0.5) * 0.08);
			}
			this.setPos(to.x, to.y, to.z);
			return;
		}

		ServerLevel sl = (ServerLevel) this.level();
		Entity owner = this.getOwner();

		// 1. Check solid block impact (ZERO block breaking!)
		BlockHitResult blockHit = sl.clip(new ClipContext(
			from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
		));
		Vec3 searchEnd = (blockHit.getType() != HitResult.Type.MISS) ? blockHit.getLocation() : to;

		// 2. Check entity hit along swept segment
		AABB sweepBox = this.getBoundingBox().expandTowards(searchEnd.subtract(from)).inflate(0.55);
		List<LivingEntity> candidates = sl.getEntitiesOfClass(LivingEntity.class, sweepBox, e ->
			e.isAlive() && !e.isSpectator() && e != owner && !(e instanceof AmethystArchonEntity)
		);

		LivingEntity bestTarget = null;
		double bestDistSq = Double.MAX_VALUE;
		for (LivingEntity cand : candidates) {
			AABB box = cand.getBoundingBox().inflate(0.38);
			var clip = box.clip(from, searchEnd);
			if (clip.isPresent()) {
				double d2 = from.distanceToSqr(clip.get());
				if (d2 < bestDistSq) {
					bestDistSq = d2;
					bestTarget = cand;
				}
			} else if (box.contains(from)) {
				bestTarget = cand;
				break;
			}
		}

		if (bestTarget != null) {
			var src = (owner instanceof LivingEntity le)
				? this.damageSources().mobProjectile(this, le)
				: this.damageSources().magic();
			if (bestTarget.hurt(src, SHARD_DAMAGE)) {
				Vec3 push = vel.normalize().scale(0.36);
				bestTarget.setDeltaMovement(bestTarget.getDeltaMovement().add(push.x, 0.12, push.z));
				bestTarget.hurtMarked = true;
			}
			shatter(sl, bestTarget.position().add(0.0, bestTarget.getBbHeight() * 0.5, 0.0));
			return;
		}

		if (blockHit.getType() != HitResult.Type.MISS) {
			shatter(sl, blockHit.getLocation());
			return;
		}

		this.setPos(to.x, to.y, to.z);
		if (this.lifeTicks % 3 == 0) {
			sl.sendParticles(AMETHYST_SHATTER, to.x, to.y, to.z, 2, 0.08, 0.08, 0.08, 0.04);
		}
	}

	private void shatter(ServerLevel sl, Vec3 at) {
		sl.playSound(null, at.x, at.y, at.z,
			SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 0.90f, 1.18f + this.random.nextFloat() * 0.25f);
		sl.sendParticles(AMETHYST_SHATTER, at.x, at.y, at.z, 14, 0.28, 0.28, 0.28, 0.18);
		sl.sendParticles(BASALT_SPARK, at.x, at.y, at.z, 4, 0.20, 0.20, 0.20, 0.12);
		sl.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 6, 0.22, 0.22, 0.22, 0.16);
		this.discard();
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "spin_ctrl", 0, state -> state.setAndContinue(ANIM_SPIN)));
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
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distanceSq) {
		return distanceSq < 128.0 * 128.0;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}
}


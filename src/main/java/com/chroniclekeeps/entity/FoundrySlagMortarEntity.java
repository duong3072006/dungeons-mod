package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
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
 * 3D GeckoLib Molten Slag Bomb ({@code chroniclekeeps:foundry_slag_mortar}) launched in a
 * 360° 8-bomb rainbow scatter by {@link FoundryMagmaWyrmEntity}'s Skill 4 ({@code attack_foundry_meltdown_whip}).
 *
 * <ul>
 *   <li>ZERO block destruction, ZERO lava/fire block placement, ZERO floor magic circles.</li>
 *   <li>Leaves a crisp mid-air {@link ParticleTypes#LAVA} + {@link ParticleTypes#LARGE_SMOKE} trail.</li>
 *   <li>Explodes on impact with {@link ParticleTypes#EXPLOSION} + {@link ParticleTypes#FLAME} +
 *       {@link ParticleTypes#LAVA} ({@code 2.6b} AoE damage + {@code 3s} burn).</li>
 * </ul>
 */
public class FoundrySlagMortarEntity extends ThrowableProjectile implements GeoEntity {
	public static final double MORTAR_GRAVITY = 0.07;
	public static final double BLAST_RADIUS   = 2.6;
	public static final float  BLAST_DAMAGE   = 12.0f;

	private static final RawAnimation ANIM_TUMBLE =
		RawAnimation.begin().thenLoop("animation.foundry_slag_mortar.tumble");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	private Vec3 targetLandPos = Vec3.ZERO;
	private int maxFlightTicks = 24;
	private boolean detonated = false;

	public FoundrySlagMortarEntity(EntityType<? extends FoundrySlagMortarEntity> type, Level level) {
		super(type, level);
	}

	public FoundrySlagMortarEntity(Level level, LivingEntity shooter, Vec3 landPos, int flightTicks) {
		super(ModEntities.FOUNDRY_SLAG_MORTAR, shooter, level);
		this.targetLandPos = landPos;
		this.maxFlightTicks = flightTicks + 5;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
	}

	@Override
	protected double getDefaultGravity() {
		return MORTAR_GRAVITY;
	}

	@Override
	public boolean fireImmune() {
		return true;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide) {
			return;
		}
		ServerLevel sl = (ServerLevel) this.level();
		sl.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.25, this.getZ(), 2, 0.14, 0.14, 0.14, 0.03);
		sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 0.25, this.getZ(), 2, 0.16, 0.16, 0.16, 0.02);
		if (this.tickCount >= this.maxFlightTicks) {
			detonateSlag(this.targetLandPos.lengthSqr() > 1.0 ? this.targetLandPos : this.position());
		}
	}

	@Override
	protected void onHitEntity(EntityHitResult result) {
		if (this.level().isClientSide) {
			return;
		}
		Entity hit = result.getEntity();
		Entity owner = this.getOwner();
		if (hit == owner || hit instanceof FoundryMagmaWyrmEntity) {
			return;
		}
		detonateSlag(result.getLocation());
	}

	@Override
	protected void onHit(HitResult result) {
		super.onHit(result);
		if (!this.level().isClientSide && result.getType() == HitResult.Type.BLOCK) {
			detonateSlag(result.getLocation());
		}
	}

	private void detonateSlag(Vec3 impactPos) {
		if (this.detonated || this.isRemoved()) {
			return;
		}
		this.detonated = true;

		if (this.level() instanceof ServerLevel sl) {
			Entity owner = this.getOwner();
			LivingEntity livingOwner = owner instanceof LivingEntity lo ? lo : null;

			AABB blastBox = new AABB(
				impactPos.x - BLAST_RADIUS, impactPos.y - BLAST_RADIUS, impactPos.z - BLAST_RADIUS,
				impactPos.x + BLAST_RADIUS, impactPos.y + BLAST_RADIUS, impactPos.z + BLAST_RADIUS
			);
			List<LivingEntity> victims = sl.getEntitiesOfClass(
				LivingEntity.class,
				blastBox,
				e -> e.isAlive() && !e.isSpectator() && e != owner && !(e instanceof FoundryMagmaWyrmEntity)
					&& e.position().distanceToSqr(impactPos) <= (BLAST_RADIUS + 0.35) * (BLAST_RADIUS + 0.35)
			);
			for (LivingEntity victim : victims) {
				if (victim.hurt(this.damageSources().mobProjectile(this, livingOwner), BLAST_DAMAGE)) {
					victim.igniteForSeconds(3.0f);
				}
			}

			// Explosive slag detonation: EXPLOSION + FLAME + LAVA (ZERO block destruction, ZERO fire blocks!)
			sl.sendParticles(ParticleTypes.EXPLOSION, impactPos.x, impactPos.y + 0.45, impactPos.z, 3, 0.45, 0.35, 0.45, 0.0);
			sl.sendParticles(ParticleTypes.FLAME, impactPos.x, impactPos.y + 0.35, impactPos.z, 22, 0.70, 0.50, 0.70, 0.14);
			sl.sendParticles(ParticleTypes.LAVA, impactPos.x, impactPos.y + 0.35, impactPos.z, 16, 0.60, 0.45, 0.60, 0.16);
			sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.35f, 1.32f);
		}
		this.discard();
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "tumble_ctrl", 0, state -> state.setAndContinue(ANIM_TUMBLE)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putInt("MaxFlight", this.maxFlightTicks);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (tag.contains("MaxFlight")) {
			this.maxFlightTicks = tag.getInt("MaxFlight");
		}
	}
}


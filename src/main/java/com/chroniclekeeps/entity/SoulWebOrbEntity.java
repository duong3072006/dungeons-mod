package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * 3D GeckoLib Soul Cocoon Projectile ({@code chroniclekeeps:soul_web_orb}) lobbed in a ballistic arc
 * by {@link CatacombSoulWeaverEntity}'s Skill 3 (Phóng Kén Nở Nhện Hồn — {@code attack_cocoon_hatch}).
 *
 * <ul>
 *   <li>Trails Vanilla 1.21.1 {@link ParticleTypes#SOUL} + {@link ParticleTypes#SOUL_FIRE_FLAME} while airborne.</li>
 *   <li>On touching the floor, settles cleanly for {@code 1.8s} ({@code 36} ticks) pulsing with soul fire,
 *       then bursts and hatches a fast {@code 6.0 HP} Soul Spiderling ({@code EntityType.CAVE_SPIDER}) if the
 *       Boss has fewer than 4 living spiderlings nearby.</li>
 *   <li>ZERO block destruction, ZERO cobweb placement, ZERO floor magic circles, ZERO client imports.</li>
 * </ul>
 */
public class SoulWebOrbEntity extends ThrowableProjectile implements GeoEntity {
	public static final int HATCH_DELAY_TICKS = 36; // 1.80s incubation on ground

	private static final EntityDataAccessor<Boolean> DATA_GROUNDED =
		SynchedEntityData.defineId(SoulWebOrbEntity.class, EntityDataSerializers.BOOLEAN);

	private static final RawAnimation ANIM_SPIN =
		RawAnimation.begin().thenLoop("animation.soul_web_orb.spin");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	private int hatchTimer = 0;

	public SoulWebOrbEntity(EntityType<? extends SoulWebOrbEntity> type, Level level) {
		super(type, level);
	}

	public SoulWebOrbEntity(Level level, LivingEntity shooter) {
		super(ModEntities.SOUL_WEB_ORB, shooter, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_GROUNDED, false);
	}

	public boolean isGroundedCocoon() {
		return this.entityData.get(DATA_GROUNDED);
	}

	private void setGroundedCocoon(boolean value) {
		this.entityData.set(DATA_GROUNDED, value);
	}

	@Override
	protected double getDefaultGravity() {
		return isGroundedCocoon() ? 0.0 : 0.045;
	}

	@Override
	public boolean fireImmune() {
		return true;
	}

	@Override
	public void tick() {
		if (isGroundedCocoon()) {
			this.setDeltaMovement(Vec3.ZERO);
			this.baseTick();
		} else {
			super.tick();
		}

		if (this.level().isClientSide) {
			return;
		}
		ServerLevel sl = (ServerLevel) this.level();

		// Discard cleanly if owning boss is dead
		Entity owner = this.getOwner();
		if (owner instanceof CatacombSoulWeaverEntity boss && !boss.isAlive()) {
			sl.sendParticles(ParticleTypes.SOUL, this.getX(), this.getY() + 0.3, this.getZ(), 6, 0.25, 0.25, 0.25, 0.04);
			this.discard();
			return;
		}

		if (!isGroundedCocoon()) {
			// Airborne arc trail: SOUL + SOUL_FIRE_FLAME
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 0.25, this.getZ(), 2, 0.14, 0.14, 0.14, 0.02);
			sl.sendParticles(ParticleTypes.SOUL, this.getX(), this.getY() + 0.25, this.getZ(), 1, 0.12, 0.12, 0.12, 0.02);
			if (this.tickCount > 80) {
				settleOnGround(this.position());
			}
			return;
		}

		// Grounded 1.8s incubation pulse before hatching
		this.hatchTimer++;
		if (this.hatchTimer % 2 == 0) {
			int count = this.hatchTimer >= 24 ? 4 : 2;
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 0.32, this.getZ(), count, 0.26, 0.22, 0.26, 0.03);
			if (this.hatchTimer % 4 == 0) {
				sl.sendParticles(ParticleTypes.SOUL, this.getX(), this.getY() + 0.42, this.getZ(), 2, 0.22, 0.20, 0.22, 0.03);
			}
		}
		if (this.hatchTimer == 12 || this.hatchTimer == 24) {
			sl.playSound(null, this.blockPosition(), SoundEvents.SPIDER_STEP, SoundSource.HOSTILE, 0.95f, 1.32f);
		}
		if (this.hatchTimer >= HATCH_DELAY_TICKS) {
			hatchCocoon(sl);
		}
	}

	@Override
	protected void onHitEntity(EntityHitResult result) {
		if (this.level().isClientSide || isGroundedCocoon()) {
			return;
		}
		Entity hit = result.getEntity();
		Entity owner = this.getOwner();
		if (hit == owner || hit instanceof CatacombSoulWeaverEntity || hit.getTags().contains(CatacombSoulWeaverEntity.SOUL_SPIDERLING_TAG)) {
			return;
		}
		// Light grazing bump & settle onto the floor beneath the hit position
		Vec3 p = result.getLocation();
		settleOnGround(new Vec3(p.x, hit.getY() + 0.05, p.z));
	}

	@Override
	protected void onHit(HitResult result) {
		if (isGroundedCocoon()) {
			return;
		}
		super.onHit(result);
		if (!this.level().isClientSide && result.getType() == HitResult.Type.BLOCK) {
			settleOnGround(result.getLocation());
		}
	}

	private void settleOnGround(Vec3 landingPos) {
		if (isGroundedCocoon() || this.isRemoved()) {
			return;
		}
		setGroundedCocoon(true);
		this.hatchTimer = 0;
		this.setNoGravity(true);
		this.setDeltaMovement(Vec3.ZERO);
		this.setPos(landingPos.x, landingPos.y + 0.05, landingPos.z);

		if (this.level() instanceof ServerLevel sl) {
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 0.25, this.getZ(), 8, 0.30, 0.18, 0.30, 0.04);
			sl.playSound(null, this.blockPosition(), SoundEvents.COBWEB_PLACE, SoundSource.HOSTILE, 1.10f, 0.85f);
		}
	}

	private void hatchCocoon(ServerLevel sl) {
		if (this.isRemoved()) {
			return;
		}
		Vec3 hatchPos = this.position();
		sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, hatchPos.x, hatchPos.y + 0.40, hatchPos.z, 18, 0.45, 0.35, 0.45, 0.08);
		sl.sendParticles(ParticleTypes.SOUL, hatchPos.x, hatchPos.y + 0.45, hatchPos.z, 10, 0.40, 0.30, 0.40, 0.05);
		sl.playSound(null, this.blockPosition(), SoundEvents.SPIDER_AMBIENT, SoundSource.HOSTILE, 1.55f, 1.38f);
		sl.playSound(null, this.blockPosition(), SoundEvents.COBWEB_BREAK, SoundSource.HOSTILE, 1.15f, 0.92f);

		CatacombSoulWeaverEntity boss = this.getOwner() instanceof CatacombSoulWeaverEntity b && b.isAlive() ? b : null;
		CatacombSoulWeaverEntity.tryHatchSoulSpiderling(sl, boss, hatchPos);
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
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean("CocoonGrounded", isGroundedCocoon());
		tag.putInt("CocoonHatchTimer", this.hatchTimer);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		boolean g = tag.getBoolean("CocoonGrounded");
		setGroundedCocoon(g);
		this.hatchTimer = tag.getInt("CocoonHatchTimer");
		if (g) {
			this.setNoGravity(true);
		}
	}
}

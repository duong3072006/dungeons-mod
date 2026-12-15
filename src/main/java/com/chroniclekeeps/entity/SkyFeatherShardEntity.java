package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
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
import java.util.UUID;

/**
 * Skill 3 of {@link CloudspireWyvernEntity} — <b>Bão Vũ Lông Pha Lê</b> ({@code FEATHER_BARRAGE}).
 * 3D GeckoLib crystal-gold feather dart that tracks gently toward target during flight, deals
 * {@code 10.0} dmg on direct hit, or embeds slanted into solid terrain for {@code 0.70s} ({@code 14} ticks)
 * crackling with {@code ELECTRIC_SPARK} before shattering in a {@code 2.2}-block physical burst (ZERO block
 * destruction, ZERO floor magic circles, ZERO client imports).
 */
public class SkyFeatherShardEntity extends Entity implements GeoEntity {
	private static final EntityDataAccessor<Boolean> DATA_EMBEDDED =
		SynchedEntityData.defineId(SkyFeatherShardEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_EMBED_TICKS =
		SynchedEntityData.defineId(SkyFeatherShardEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_FLIGHT_YAW =
		SynchedEntityData.defineId(SkyFeatherShardEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_FLIGHT_PITCH =
		SynchedEntityData.defineId(SkyFeatherShardEntity.class, EntityDataSerializers.FLOAT);

	private static final RawAnimation ANIM_FLY   = RawAnimation.begin().thenLoop("animation.sky_feather_shard.fly");
	private static final RawAnimation ANIM_EMBED = RawAnimation.begin().thenLoop("animation.sky_feather_shard.embed");

	private static final double FLIGHT_SPEED      = 1.48;
	private static final double HOMING_TURN_RAD   = 2.2 * Mth.DEG_TO_RAD; // gentle curve, dodgeable!
	private static final float DIRECT_HIT_DAMAGE  = 10.0f;
	private static final float SHATTER_AOE_DAMAGE = 8.5f;
	private static final double SHATTER_RADIUS    = 3.2;
	private static final int EMBED_DETONATE_TICKS = 14; // 0.70s crackling telegraph -> shatter!
	private static final int MAX_FLIGHT_TICKS     = 52;

	private static final BlockParticleOption CRYSTAL_PARTICLE =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState());

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	@Nullable
	private CloudspireWyvernEntity cachedOwner;
	@Nullable
	private UUID targetUuid;
	private Vec3 velocity = Vec3.ZERO;
	private int flightTicks = 0;
	private int embedTicks = 0;

	public SkyFeatherShardEntity(EntityType<? extends SkyFeatherShardEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	public SkyFeatherShardEntity(
		ServerLevel sl,
		CloudspireWyvernEntity owner,
		@Nullable LivingEntity target,
		Vec3 spawnPos,
		Vec3 initDir
	) {
		this(ModEntities.SKY_FEATHER_SHARD, sl);
		this.ownerUuid = owner.getUUID();
		this.cachedOwner = owner;
		this.targetUuid = target != null ? target.getUUID() : null;
		this.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
		this.velocity = initDir.normalize().scale(FLIGHT_SPEED);
		updateOrientationFromVelocity(this.velocity);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_EMBEDDED, false);
		builder.define(DATA_EMBED_TICKS, 0);
		builder.define(DATA_FLIGHT_YAW, 0.0f);
		builder.define(DATA_FLIGHT_PITCH, 0.0f);
	}

	public boolean isEmbedded() { return this.entityData.get(DATA_EMBEDDED); }
	public int getEmbedTicks() { return this.entityData.get(DATA_EMBED_TICKS); }
	public float getFlightYaw() { return this.entityData.get(DATA_FLIGHT_YAW); }
	public float getFlightPitch() { return this.entityData.get(DATA_FLIGHT_PITCH); }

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
	private CloudspireWyvernEntity resolveOwner(ServerLevel sl) {
		if (this.cachedOwner != null && this.cachedOwner.isAlive()) {
			return this.cachedOwner;
		}
		if (this.ownerUuid != null) {
			Entity e = sl.getEntity(this.ownerUuid);
			if (e instanceof CloudspireWyvernEntity boss) {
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

		CloudspireWyvernEntity owner = resolveOwner(sl);

		if (this.isEmbedded()) {
			this.embedTicks++;
			this.entityData.set(DATA_EMBED_TICKS, this.embedTicks);
			if (this.embedTicks % 2 == 0) {
				sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 0.15, this.getZ(), 3, 0.24, 0.24, 0.24, 0.16);
			}
			if (this.embedTicks == 4 || this.embedTicks == 9) {
				float p = 1.25f + (this.embedTicks / (float) EMBED_DETONATE_TICKS) * 0.75f;
				sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 0.72f, p);
			}
			if (this.embedTicks >= EMBED_DETONATE_TICKS) {
				shatterEmbedded(sl, owner);
				this.discard();
			}
			return;
		}

		this.flightTicks++;
		if (this.flightTicks > MAX_FLIGHT_TICKS || this.velocity.lengthSqr() < 1.0E-5) {
			this.discard();
			return;
		}

		// Gentle homing pull toward target during first 24 ticks of flight
		if (this.targetUuid != null && this.flightTicks <= 24) {
			Entity te = sl.getEntity(this.targetUuid);
			if (te instanceof LivingEntity target && target.isAlive()) {
				Vec3 toTgt = target.position().add(0.0, target.getBbHeight() * 0.52, 0.0).subtract(this.position());
				if (toTgt.lengthSqr() > 1.0) {
					Vec3 curDir = this.velocity.normalize();
					Vec3 desDir = toTgt.normalize();
					double dot = Mth.clamp(curDir.dot(desDir), -1.0, 1.0);
					double ang = Math.acos(dot);
					if (ang > 1.0E-4) {
						double blend = Math.min(1.0, HOMING_TURN_RAD / ang);
						Vec3 newDir = curDir.lerp(desDir, blend).normalize();
						this.velocity = newDir.scale(FLIGHT_SPEED);
					}
				}
			}
		}

		Vec3 from = this.position();
		Vec3 to = from.add(this.velocity);

		// 1. Direct entity hit check along flight step
		AABB sweepBox = new AABB(from, to).inflate(0.65);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, sweepBox, e ->
			e.isAlive() && !e.isSpectator() && e != owner && !(e instanceof CloudspireWyvernEntity)
		);
		for (LivingEntity victim : victims) {
			if (victim.getBoundingBox().inflate(0.45).clip(from, to).isPresent()
				|| victim.getBoundingBox().inflate(0.45).contains(from)) {
				if (victim.hurt(this.damageSources().indirectMagic(this, owner), DIRECT_HIT_DAMAGE)) {
					Vec3 kb = this.velocity.normalize();
					victim.setDeltaMovement(victim.getDeltaMovement().add(kb.x * 0.48, 0.20, kb.z * 0.48));
					victim.hurtMarked = true;
				}
				sl.sendParticles(ParticleTypes.FLASH, victim.getX(), victim.getY() + 1.0, victim.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
				sl.sendParticles(ParticleTypes.GUST, victim.getX(), victim.getY() + 1.0, victim.getZ(), 1, 0.18, 0.18, 0.18, 0.06);
				sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, victim.getX(), victim.getY() + 1.0, victim.getZ(), 14, 0.32, 0.36, 0.32, 0.26);
				sl.sendParticles(CRYSTAL_PARTICLE, victim.getX(), victim.getY() + 1.0, victim.getZ(), 12, 0.28, 0.32, 0.28, 0.18);
				sl.playSound(null, victim.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), this.getSoundSource(), 1.15f, 1.38f);
				sl.playSound(null, victim.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, this.getSoundSource(), 1.25f, 1.42f);
				this.discard();
				return;
			}
		}

		// 2. Solid collider block impact -> embed slanted & crackle for 0.70s before shattering!
		BlockHitResult hit = sl.clip(new ClipContext(
			from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
		));
		if (hit.getType() != HitResult.Type.MISS) {
			Vec3 hitLoc = hit.getLocation();
			this.setPos(hitLoc.x, hitLoc.y, hitLoc.z);
			this.entityData.set(DATA_EMBEDDED, true);
			this.entityData.set(DATA_EMBED_TICKS, 0);
			this.embedTicks = 0;
			sl.playSound(null, this.blockPosition(), SoundEvents.TRIDENT_HIT_GROUND, this.getSoundSource(), 0.95f, 1.38f);
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, hitLoc.x, hitLoc.y + 0.15, hitLoc.z, 10, 0.24, 0.24, 0.24, 0.22);
			return;
		}

		this.setPos(to.x, to.y, to.z);
		updateOrientationFromVelocity(this.velocity);

		// Crisp continuous END_ROD + ELECTRIC_SPARK trail every tick during flight!
		sl.sendParticles(ParticleTypes.END_ROD, from.x, from.y, from.z, 1, 0.05, 0.05, 0.05, 0.02);
		sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, from.x, from.y, from.z, 2, 0.08, 0.08, 0.08, 0.05);
	}

	private void shatterEmbedded(ServerLevel sl, @Nullable CloudspireWyvernEntity owner) {
		Vec3 center = this.position();
		sl.playSound(null, this.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), this.getSoundSource(), 1.10f, 1.42f);
		sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, this.getSoundSource(), 1.20f, 1.55f);
		sl.playSound(null, this.blockPosition(), SoundEvents.GLASS_BREAK, this.getSoundSource(), 0.85f, 1.30f);

		sl.sendParticles(ParticleTypes.FLASH, center.x, center.y + 0.35, center.z, 1, 0.0, 0.0, 0.0, 0.0);
		sl.sendParticles(ParticleTypes.GUST, center.x, center.y + 0.35, center.z, 1, 0.25, 0.20, 0.25, 0.06);
		sl.sendParticles(CRYSTAL_PARTICLE, center.x, center.y + 0.25, center.z, 18, 0.50, 0.38, 0.50, 0.26);
		sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y + 0.30, center.z, 16, 0.55, 0.42, 0.55, 0.34);
		sl.sendParticles(ParticleTypes.CLOUD, center.x, center.y + 0.25, center.z, 6, 0.38, 0.25, 0.38, 0.12);

		AABB box = new AABB(center, center).inflate(SHATTER_RADIUS);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			e.isAlive() && !e.isSpectator() && e != owner && !(e instanceof CloudspireWyvernEntity)
		);
		for (LivingEntity victim : victims) {
			if (victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0).distanceToSqr(center) > SHATTER_RADIUS * SHATTER_RADIUS) {
				continue;
			}
			if (victim.hurt(this.damageSources().indirectMagic(this, owner), SHATTER_AOE_DAMAGE)) {
				Vec3 out = victim.position().subtract(center);
				Vec3 flat = new Vec3(out.x, 0.0, out.z);
				Vec3 push = flat.lengthSqr() > 1.0E-4 ? flat.normalize() : new Vec3(0.0, 0.0, 1.0);
				victim.setDeltaMovement(victim.getDeltaMovement().add(push.x * 0.45, 0.24, push.z * 0.45));
				victim.hurtMarked = true;
			}
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "feather_controller", 0, state ->
			state.setAndContinue(this.isEmbedded() ? ANIM_EMBED : ANIM_FLY)
		));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}

	@Override
	public boolean isPickable() { return false; }

	@Override
	public boolean shouldBeSaved() { return false; }

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {}
}

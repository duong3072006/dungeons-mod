package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Lightweight, hitbox-free 3D emissive VFX entity ({@code chroniclekeeps:anubis_vfx})
 * powering Anubis Executioner's Cataclysm-grade Egyptian solar-sand combat visuals:
 * <ul>
 *   <li>{@link #VARIANT_KHOPESH_SLASH_ARC} (0) — 150° 3-layer beveled golden-cyan Khopesh crescent ({@code #FFFBF0 -> #FFD04D -> #1AD9D9}).</li>
 *   <li>{@link #VARIANT_SOLAR_OBELISK_PILLAR} (1) — 6.0-block tall rotating spiral golden-cyan solar obelisk beam.</li>
 *   <li>{@link #VARIANT_JUDGMENT_CIRCLE} (2) — 9.5-block dual counter-rotating Egyptian hieroglyph &amp; Eye of Horus floor seal at {@code Y + 0.08}.</li>
 *   <li>{@link #VARIANT_SHOCKWAVE_RING} (3) — Rapidly expanding golden-cyan shockwave crest with 3D flared energy lip.</li>
 *   <li>{@link #VARIANT_OBELISK_WARNING} (4) — 12-tick floor telegraph warning ring contracting toward eruption point.</li>
 * </ul>
 * Strictly non-colliding ({@code noPhysics}), non-saved ({@code shouldBeSaved() == false}), and auto-discards cleanly.
 */
public class AnubisVfxEntity extends Entity {
	public static final int VARIANT_KHOPESH_SLASH_ARC     = 0;
	public static final int VARIANT_SOLAR_OBELISK_PILLAR  = 1;
	public static final int VARIANT_JUDGMENT_CIRCLE       = 2;
	public static final int VARIANT_SHOCKWAVE_RING        = 3;
	public static final int VARIANT_OBELISK_WARNING       = 4;

	private static final DustParticleOptions SOLAR_GOLD_DUST =
		new DustParticleOptions(new Vector3f(1.00f, 0.82f, 0.30f), 1.05f);
	private static final DustParticleOptions ANUBIS_CYAN_DUST =
		new DustParticleOptions(new Vector3f(0.10f, 0.85f, 0.85f), 0.95f);
	private static final DustParticleOptions DESERT_SAND_DUST =
		new DustParticleOptions(new Vector3f(0.85f, 0.70f, 0.37f), 0.90f);

	private static final EntityDataAccessor<Integer> DATA_VARIANT =
		SynchedEntityData.defineId(AnubisVfxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_YAW =
		SynchedEntityData.defineId(AnubisVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_PITCH =
		SynchedEntityData.defineId(AnubisVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_ROLL =
		SynchedEntityData.defineId(AnubisVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_RADIUS =
		SynchedEntityData.defineId(AnubisVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_MAX_AGE =
		SynchedEntityData.defineId(AnubisVfxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_DELAY =
		SynchedEntityData.defineId(AnubisVfxEntity.class, EntityDataSerializers.INT);

	private boolean burstPlayed = false;

	public AnubisVfxEntity(EntityType<? extends AnubisVfxEntity> entityType, Level level) {
		super(entityType, level);
		this.noPhysics = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	public static AnubisVfxEntity create(
		Level level,
		Vec3 pos,
		int variant,
		float yawDeg,
		float pitchDeg,
		float rollDeg,
		float radius,
		int maxAgeTicks,
		int delayTicks
	) {
		AnubisVfxEntity vfx = new AnubisVfxEntity(ModEntities.ANUBIS_VFX, level);
		vfx.setPos(pos.x, pos.y, pos.z);
		vfx.entityData.set(DATA_VARIANT, variant);
		vfx.entityData.set(DATA_YAW, yawDeg);
		vfx.entityData.set(DATA_PITCH, pitchDeg);
		vfx.entityData.set(DATA_ROLL, rollDeg);
		vfx.entityData.set(DATA_RADIUS, radius);
		vfx.entityData.set(DATA_MAX_AGE, Math.max(4, maxAgeTicks));
		vfx.entityData.set(DATA_DELAY, Math.max(0, delayTicks));
		return vfx;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_VARIANT, VARIANT_KHOPESH_SLASH_ARC);
		builder.define(DATA_YAW, 0.0f);
		builder.define(DATA_PITCH, 0.0f);
		builder.define(DATA_ROLL, 0.0f);
		builder.define(DATA_RADIUS, 4.5f);
		builder.define(DATA_MAX_AGE, 10);
		builder.define(DATA_DELAY, 0);
	}

	public int getVariant() {
		return this.entityData.get(DATA_VARIANT);
	}

	public float getVfxYaw() {
		return this.entityData.get(DATA_YAW);
	}

	public float getVfxPitch() {
		return this.entityData.get(DATA_PITCH);
	}

	public float getVfxRoll() {
		return this.entityData.get(DATA_ROLL);
	}

	public float getRadius() {
		return this.entityData.get(DATA_RADIUS);
	}

	public int getMaxAge() {
		return this.entityData.get(DATA_MAX_AGE);
	}

	public int getDelay() {
		return this.entityData.get(DATA_DELAY);
	}

	@Override
	public void tick() {
		super.tick();
		int delay = this.getDelay();
		int maxAge = this.getMaxAge();
		int activeAge = this.tickCount - delay;

		if (this.level().isClientSide && activeAge >= 0 && activeAge < maxAge) {
			int variant = this.getVariant();
			if (variant == VARIANT_SOLAR_OBELISK_PILLAR && !this.burstPlayed && activeAge >= 1) {
				this.burstPlayed = true;
				for (int i = 0; i < 8; i++) {
					double a = (Math.PI * 2.0 * i) / 8.0;
					double r = 0.50 + this.random.nextDouble() * 0.45;
					this.level().addParticle(
						i % 2 == 0 ? SOLAR_GOLD_DUST : ANUBIS_CYAN_DUST,
						this.getX() + Math.cos(a) * r,
						this.getY() + 0.40 + this.random.nextDouble() * 2.4,
						this.getZ() + Math.sin(a) * r,
						Math.cos(a) * 0.08,
						0.26 + this.random.nextDouble() * 0.16,
						Math.sin(a) * 0.08
					);
				}
			} else if (variant == VARIANT_JUDGMENT_CIRCLE && activeAge % 2 == 0) {
				float r = this.getRadius();
				for (int i = 0; i < 3; i++) {
					double ang = this.random.nextDouble() * Math.PI * 2.0;
					double dist = r * (0.72 + this.random.nextDouble() * 0.28);
					double px = this.getX() + Math.cos(ang) * dist;
					double pz = this.getZ() + Math.sin(ang) * dist;
					double vx = -Math.sin(ang) * 0.16;
					double vz = Math.cos(ang) * 0.16;
					this.level().addParticle(
						i == 0 ? ANUBIS_CYAN_DUST : DESERT_SAND_DUST,
						px,
						this.getY() + 0.20 + this.random.nextDouble() * 0.55,
						pz,
						vx,
						0.04,
						vz
					);
				}
			} else if (variant == VARIANT_OBELISK_WARNING && activeAge % 3 == 0) {
				double ang = this.random.nextDouble() * Math.PI * 2.0;
				double r = this.getRadius() * 0.85;
				this.level().addParticle(
					ANUBIS_CYAN_DUST,
					this.getX() + Math.cos(ang) * r,
					this.getY() + 0.16,
					this.getZ() + Math.sin(ang) * r,
					-Math.cos(ang) * 0.05,
					0.06,
					-Math.sin(ang) * 0.05
				);
			}
		}

		if (!this.level().isClientSide && this.tickCount >= maxAge + delay + 1) {
			this.discard();
		}
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean canBeCollidedWith() {
		return false;
	}

	@Override
	public boolean isAttackable() {
		return false;
	}

	@Override
	public boolean ignoreExplosion(Explosion explosion) {
		return true;
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 144.0 * 144.0;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}
}


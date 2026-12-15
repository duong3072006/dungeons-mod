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
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 3D GeckoLib Wind Crystal Arrow ({@code chroniclekeeps:cloudspire_gale_arrow}) fired by
 * {@link com.chroniclekeeps.item.CloudspireWindWingGreatbowItem}.
 *
 * <ul>
 *   <li><b>Normal Shot ({@code IS_TEMPEST = false}):</b> High-velocity ({@code 2.8} b/t), ultra-low gravity,
 *       pierces up to {@code 2} enemies dealing {@code 10.5f} armor-piercing damage (scaled by draw power),
 *       leaving a sleek thin cyan trail ({@code #8CE6FF}, size {@code 0.55f}).</li>
 *   <li><b>Full-Charge Ultimate ({@code IS_TEMPEST = true} — Thương Long Xuyên Vân Tiễn):</b> {@code 1.6f} scale,
 *       zero gravity, dead-straight {@code 3.2} b/t up to {@code 28} blocks piercing ALL enemies along a
 *       {@code 2.2}-block 3D helical wind-cyclone corridor ({@code 16.5f} armor-piercing damage, skyward launch
 *       {@code vy = +0.68}, gentle inward pull into the wind axis, {@code SLOWNESS II} 2.5s; ZERO floor circles!).</li>
 *   <li><b>True Solid-Block Impalement:</b> Strictly ignores tall grass, flowers, leaves, thin snow, and water
 *       via {@link ArchonCrystalShardEntity#findFirstSolidBlockHit}. Buries {@code 35%–40%} of the crystal tip
 *       deep into solid blocks, holds for {@code 40} ticks, and cleanly shatters into {@code 6–8} wind-crystal
 *       particles ({@link ParticleTypes#CLOUD} + {@code #4DD8FF} dust). ZERO block breaking/placing, 0 client imports.</li>
 * </ul>
 */
public class CloudspireGaleArrowEntity extends Entity implements GeoEntity {
	private static final int IMPALE_LIFETIME_TICKS      = 40;
	private static final int MAX_FLIGHT_TICKS           = 80;
	private static final int NORMAL_MAX_PIERCE          = 2;
	private static final double NORMAL_SPEED            = 2.80;
	private static final double NORMAL_GRAVITY          = 0.012;
	private static final double TEMPEST_SPEED           = 3.20;
	private static final double TEMPEST_MAX_RANGE       = 28.0;
	private static final double TEMPEST_CORRIDOR_RADIUS = 2.20;
	private static final float TEMPEST_DAMAGE           = 16.5f;

	// Safe Server-Side Heavenly Lightning constants (visual-only bolt: ZERO fire blocks, ZERO griefing)
	private static final float NORMAL_LIGHTNING_MIN_PULL     = 0.45f;
	private static final float NORMAL_LIGHTNING_DIRECT_DMG   = 4.0f;
	private static final float NORMAL_LIGHTNING_SPLASH_DMG   = 2.5f;
	private static final double NORMAL_LIGHTNING_SPLASH_RAD  = 2.20;
	private static final int NORMAL_LIGHTNING_GLOW_TICKS     = 60;    // 3.0s GLOWING
	private static final float TEMPEST_LIGHTNING_DMG         = 6.0f;
	private static final double TEMPEST_LIGHTNING_SPLASH_RAD = 2.80;
	private static final int TEMPEST_MAX_VISUAL_BOLTS        = 6;
	private static final float RAIN_STORM_LIGHTNING_MULT     = 1.25f;

	// Sleek thin flight trail (#8CE6FF, size 0.55f) & Tempest cyclone strands (#E8FFFF / #4DD8FF)
	private static final DustParticleOptions GALE_TRAIL_DUST =
		new DustParticleOptions(new Vector3f(0.549f, 0.902f, 1.000f), 0.55f);
	private static final DustParticleOptions TEMPEST_WHITE_DUST =
		new DustParticleOptions(new Vector3f(0.910f, 1.000f, 1.000f), 0.95f);
	private static final DustParticleOptions TEMPEST_CYAN_DUST =
		new DustParticleOptions(new Vector3f(0.302f, 0.847f, 1.000f), 1.00f);
	private static final DustParticleOptions SHATTER_CYAN_DUST =
		new DustParticleOptions(new Vector3f(0.302f, 0.847f, 1.000f), 0.72f);

	private static final EntityDataAccessor<Boolean> DATA_IS_TEMPEST =
		SynchedEntityData.defineId(CloudspireGaleArrowEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_IMPALED =
		SynchedEntityData.defineId(CloudspireGaleArrowEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Float> DATA_LOCKED_YAW =
		SynchedEntityData.defineId(CloudspireGaleArrowEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_LOCKED_PITCH =
		SynchedEntityData.defineId(CloudspireGaleArrowEntity.class, EntityDataSerializers.FLOAT);

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.cloudspire_gale_arrow.idle");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	private final Set<UUID> hitEntities = new HashSet<>();
	private final Set<UUID> lightningStruckEntities = new HashSet<>();
	private Vec3 flightVelocity = Vec3.ZERO;
	private Vec3 surfaceImpactPos;
	private float normalDamage = 10.5f;
	private float pullProgress = 1.0f;
	private int tempestVisualBoltsSpawned = 0;
	private double distanceTraveled = 0.0;
	private int impaledTicks = 0;

	public CloudspireGaleArrowEntity(EntityType<? extends CloudspireGaleArrowEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	/**
	 * Spawns a real 3D {@link CloudspireGaleArrowEntity} right in front of the archer's eye line.
	 */
	public static CloudspireGaleArrowEntity spawnShot(
		ServerLevel sl,
		Player owner,
		Vec3 aimDir,
		float damage,
		boolean tempest
	) {
		return spawnShot(sl, owner, aimDir, damage, tempest, 1.0f);
	}

	/**
	 * Spawns a real 3D {@link CloudspireGaleArrowEntity} with recorded bow draw {@code pullProgress}
	 * ({@code 0.0f..1.0f}) governing safe Heavenly Lightning strikes on impact.
	 */
	public static CloudspireGaleArrowEntity spawnShot(
		ServerLevel sl,
		Player owner,
		Vec3 aimDir,
		float damage,
		boolean tempest,
		float pullProgress
	) {
		Vec3 dir = aimDir.normalize();
		Vec3 spawnPos = owner.getEyePosition().add(0.0, -0.10, 0.0).add(dir.scale(0.65));

		CloudspireGaleArrowEntity arrow = new CloudspireGaleArrowEntity(ModEntities.CLOUDSPIRE_GALE_ARROW, sl);
		arrow.ownerUuid = owner.getUUID();
		arrow.normalDamage = damage;
		arrow.pullProgress = Mth.clamp(pullProgress, 0.0f, 1.0f);
		arrow.flightVelocity = dir.scale(tempest ? TEMPEST_SPEED : NORMAL_SPEED);

		float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
		float pitch = (float) Math.toDegrees(Math.asin(Mth.clamp(-dir.y, -1.0, 1.0)));

		arrow.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
		arrow.xo = spawnPos.x;
		arrow.yo = spawnPos.y;
		arrow.zo = spawnPos.z;
		arrow.setYRot(yaw);
		arrow.yRotO = yaw;
		arrow.setXRot(pitch);
		arrow.xRotO = pitch;
		arrow.setDeltaMovement(arrow.flightVelocity);

		arrow.entityData.set(DATA_IS_TEMPEST, tempest);
		arrow.entityData.set(DATA_IMPALED, false);
		arrow.entityData.set(DATA_LOCKED_YAW, yaw);
		arrow.entityData.set(DATA_LOCKED_PITCH, pitch);

		sl.addFreshEntity(arrow);
		return arrow;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_IS_TEMPEST, false);
		builder.define(DATA_IMPALED, false);
		builder.define(DATA_LOCKED_YAW, 0.0f);
		builder.define(DATA_LOCKED_PITCH, 0.0f);
	}

	public boolean isTempest() {
		return this.entityData.get(DATA_IS_TEMPEST);
	}

	public boolean isImpaled() {
		return this.entityData.get(DATA_IMPALED);
	}

	public float getLockedYaw() {
		return this.entityData.get(DATA_LOCKED_YAW);
	}

	public float getLockedPitch() {
		return this.entityData.get(DATA_LOCKED_PITCH);
	}

	@Override
	public void tick() {
		super.tick();

		if (this.level().isClientSide) {
			return;
		}

		ServerLevel sl = (ServerLevel) this.level();

		if (this.isImpaled()) {
			this.setDeltaMovement(Vec3.ZERO);
			this.impaledTicks++;
			if (this.impaledTicks >= IMPALE_LIFETIME_TICKS) {
				shatterAndDiscard(sl);
			}
			return;
		}

		if (this.tickCount > MAX_FLIGHT_TICKS) {
			shatterAndDiscard(sl);
			return;
		}

		boolean tempest = this.isTempest();
		if (!tempest) {
			// Very low gravity for crisp flat Gale Crystal Shot arc
			this.flightVelocity = this.flightVelocity.add(0.0, -NORMAL_GRAVITY, 0.0);
		}

		double stepSpeed = this.flightVelocity.length();
		if (stepSpeed < 1.0E-4) {
			this.discard();
			return;
		}

		Vec3 dir = this.flightVelocity.scale(1.0 / stepSpeed);
		Vec3 curPos = this.position();
		double allowedStep = tempest ? Math.min(stepSpeed, Math.max(0.05, TEMPEST_MAX_RANGE - this.distanceTraveled)) : stepSpeed;
		Vec3 nextPos = curPos.add(dir.scale(allowedStep));

		// Update synced flight rotation cleanly along current tangent
		float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
		float pitch = (float) Math.toDegrees(Math.asin(Mth.clamp(-dir.y, -1.0, 1.0)));
		this.setYRot(yaw);
		this.setXRot(pitch);
		this.entityData.set(DATA_LOCKED_YAW, yaw);
		this.entityData.set(DATA_LOCKED_PITCH, pitch);

		// 1. Check true solid-block collision ONLY (100% skips tall grass, flowers, thin snow, water!)
		BlockHitResult solidHit = ArchonCrystalShardEntity.findFirstSolidBlockHit(sl, curPos, nextPos);
		Vec3 travelEnd = (solidHit != null) ? solidHit.getLocation() : nextPos;

		// 2. Render in-flight wind trail (normal: razor-thin streak; tempest: 3D helical wind cyclone!)
		if (tempest) {
			renderTempestHelicalCyclone(sl, curPos, travelEnd, dir);
		} else {
			renderSleekGaleTrail(sl, curPos, travelEnd);
		}

		// 3. Entity hit checks along curPos -> travelEnd
		LivingEntity owner = resolveOwner(sl);
		if (tempest) {
			hitTempestCorridorTargets(sl, owner, curPos, travelEnd, dir);
		} else {
			boolean exhaustedPierce = hitNormalPierceTargets(sl, owner, curPos, travelEnd);
			if (exhaustedPierce) {
				shatterAndDiscard(sl);
				return;
			}
		}

		// 4. Advance or impale deeply into solid block
		if (solidHit != null) {
			impaleIntoSolidBlock(sl, solidHit.getLocation(), dir, tempest);
			return;
		}

		this.distanceTraveled += curPos.distanceTo(travelEnd);
		this.setDeltaMovement(this.flightVelocity);
		this.setPos(travelEnd.x, travelEnd.y, travelEnd.z);

		if (tempest && this.distanceTraveled >= TEMPEST_MAX_RANGE) {
			shatterAndDiscard(sl);
		} else if (travelEnd.y < sl.getMinBuildHeight() - 16) {
			this.discard();
		}
	}

	/** Sleek thin cyan wind streak (#8CE6FF, size 0.55f) behind normal Gale Crystal Shot — zero screen clutter! */
	private static void renderSleekGaleTrail(ServerLevel sl, Vec3 start, Vec3 end) {
		for (int i = 0; i < 3; i++) {
			double t = (i + 0.5) / 3.0;
			double px = Mth.lerp(t, start.x, end.x);
			double py = Mth.lerp(t, start.y, end.y);
			double pz = Mth.lerp(t, start.z, end.z);
			sl.sendParticles(GALE_TRAIL_DUST, px, py, pz, 1, 0.02, 0.02, 0.02, 0.0);
		}
	}

	/**
	 * Draws a dynamic 3D helical wind-cyclone spiraling cleanly around the Tempest arrow's flight axis
	 * (pure mid-air 3D helix — ZERO floor magic circles!).
	 */
	private void renderTempestHelicalCyclone(ServerLevel sl, Vec3 start, Vec3 end, Vec3 dir) {
		Vec3 refUp = Math.abs(dir.y) > 0.92 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 sideA = dir.cross(refUp).normalize();
		Vec3 sideB = dir.cross(sideA).normalize();

		int steps = 6;
		double basePhase = this.tickCount * 1.65;
		for (int i = 0; i < steps; i++) {
			double t = i / (double) steps;
			Vec3 axisPt = start.lerp(end, t);
			double angle = basePhase + i * 0.95;
			double r = 0.72 + 0.25 * Math.sin(angle * 0.5);

			// Primary twin opposing white-cyan helical wind ribbons
			Vec3 off1 = sideA.scale(Math.cos(angle) * r).add(sideB.scale(Math.sin(angle) * r));
			Vec3 p1 = axisPt.add(off1);
			Vec3 p2 = axisPt.subtract(off1);

			sl.sendParticles(TEMPEST_CYAN_DUST, p1.x, p1.y, p1.z, 1, 0.03, 0.03, 0.03, 0.0);
			sl.sendParticles(TEMPEST_WHITE_DUST, p2.x, p2.y, p2.z, 1, 0.03, 0.03, 0.03, 0.0);

			if (i == 2) {
				sl.sendParticles(ParticleTypes.CLOUD, axisPt.x, axisPt.y, axisPt.z, 1, 0.16, 0.16, 0.16, 0.02);
			}
			if (i == 4 && (this.tickCount % 2 == 0)) {
				sl.sendParticles(ParticleTypes.SWEEP_ATTACK, axisPt.x, axisPt.y, axisPt.z, 1, 0.0, 0.0, 0.0, 0.0);
			}
		}
	}

	/**
	 * Summons a strictly server-side cosmetic Vanilla {@link LightningBolt} ({@code setVisualOnly(true)} —
	 * ZERO fire blocks, ZERO item destruction, ZERO villager/creeper conversion) and computes armor-piercing
	 * lightning damage directly on the server with {@code invulnerableTime = 0} so arrow damage never swallows
	 * the strike. Gains {@code +25%} damage during rain or thunderstorms and emits clean mid-air sparks.
	 */
	private void summonSafeLightning(
		ServerLevel sl,
		@Nullable LivingEntity owner,
		LivingEntity primaryTarget,
		float directLightningDamage,
		float splashLightningDamage,
		double splashRadius,
		boolean spawnVisualBolt,
		boolean applyGlowing
	) {
		double sx = primaryTarget.getX();
		double sy = primaryTarget.getY();
		double sz = primaryTarget.getZ();

		if (spawnVisualBolt) {
			LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(sl);
			if (bolt != null) {
				// Pure cosmetic visual-only bolt: setVisualOnly(true) strictly BEFORE addFreshEntity (ZERO fire blocks, ZERO mob/item damage!)
				bolt.setVisualOnly(true);
				bolt.moveTo(sx, sy, sz);
				bolt.setVisualOnly(true);
				sl.addFreshEntity(bolt);
			}
		}

		float weatherMult = (sl.isRaining() || sl.isThundering()) ? RAIN_STORM_LIGHTNING_MULT : 1.0f;
		DamageSource lightningSrc = (owner != null)
			? sl.damageSources().indirectMagic(this, owner)
			: sl.damageSources().lightningBolt();

		// 1. Direct lightning strike on struck target (reset i-frames so it never collides with arrow hurtTime)
		if (primaryTarget.isAlive()) {
			primaryTarget.invulnerableTime = 0;
			primaryTarget.hurt(lightningSrc, directLightningDamage * weatherMult);
			if (applyGlowing && primaryTarget.isAlive()) {
				primaryTarget.addEffect(new MobEffectInstance(MobEffects.GLOWING, NORMAL_LIGHTNING_GLOW_TICKS, 0));
			}
		}

		// 2. Clean mid-air electric sparks around the struck target (ZERO floor circles!)
		sl.sendParticles(
			ParticleTypes.ELECTRIC_SPARK,
			sx, sy + primaryTarget.getBbHeight() * 0.5, sz,
			10, 0.4, 0.8, 0.4, 0.15
		);

		// 3. Splash lightning damage to nearby hostile targets within splashRadius
		if (splashRadius > 0.0 && splashLightningDamage > 0.0f) {
			Vec3 strikeCenter = new Vec3(sx, sy + primaryTarget.getBbHeight() * 0.5, sz);
			double radSq = splashRadius * splashRadius;
			AABB splashBox = new AABB(
				sx - splashRadius, sy - 1.0, sz - splashRadius,
				sx + splashRadius, sy + primaryTarget.getBbHeight() + splashRadius, sz + splashRadius
			);

			for (LivingEntity splashTarget : sl.getEntitiesOfClass(LivingEntity.class, splashBox, e ->
				e != primaryTarget && isValidTarget(e, owner)
			)) {
				Vec3 tc = splashTarget.position().add(0.0, splashTarget.getBbHeight() * 0.5, 0.0);
				if (tc.distanceToSqr(strikeCenter) > radSq) {
					continue;
				}
				splashTarget.invulnerableTime = 0;
				splashTarget.hurt(lightningSrc, splashLightningDamage * weatherMult);
				if (applyGlowing && splashTarget.isAlive()) {
					splashTarget.addEffect(new MobEffectInstance(MobEffects.GLOWING, NORMAL_LIGHTNING_GLOW_TICKS, 0));
				}
			}
		}
	}

	/** Normal Gale Crystal Shot: pierces up to 2 enemies, calling down safe Heavenly Lightning when pull >= 45%. */
	private boolean hitNormalPierceTargets(ServerLevel sl, @Nullable LivingEntity owner, Vec3 start, Vec3 end) {
		DamageSource src = (owner instanceof Player p)
			? sl.damageSources().indirectMagic(this, p)
			: sl.damageSources().magic();

		AABB sweep = new AABB(start, end).inflate(0.50);
		for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, sweep, e ->
			isValidTarget(e, owner) && !this.hitEntities.contains(e.getUUID())
		)) {
			Optional<Vec3> hitOpt = target.getBoundingBox().inflate(0.32).clip(start, end);
			if (hitOpt.isEmpty()) {
				continue;
			}
			this.hitEntities.add(target.getUUID());
			target.invulnerableTime = 0;
			target.hurt(src, this.normalDamage);

			// Heavenly Lightning strike on normal shot hit (requires pullProgress >= 0.45f, max 1 bolt/target/arrow)
			if (this.pullProgress >= NORMAL_LIGHTNING_MIN_PULL && this.lightningStruckEntities.add(target.getUUID())) {
				summonSafeLightning(
					sl, owner, target,
					NORMAL_LIGHTNING_DIRECT_DMG,
					NORMAL_LIGHTNING_SPLASH_DMG,
					NORMAL_LIGHTNING_SPLASH_RAD,
					true,
					true
				);
			}

			Vec3 hp = hitOpt.get();
			sl.playSound(null, hp.x, hp.y, hp.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.85f, 1.40f);
			sl.sendParticles(SHATTER_CYAN_DUST, hp.x, hp.y, hp.z, 6, 0.25, 0.25, 0.25, 0.0);
			sl.sendParticles(ParticleTypes.CLOUD, hp.x, hp.y, hp.z, 2, 0.14, 0.14, 0.14, 0.04);

			if (this.hitEntities.size() >= NORMAL_MAX_PIERCE) {
				this.surfaceImpactPos = hp;
				return true;
			}
		}
		return false;
	}

	/**
	 * Ultimate Thương Long Xuyên Vân Tiễn: pierces ALL enemies inside a 2.2b wind corridor,
	 * deals 16.5f armor-piercing damage + chained Heavenly Lightning (+6.0f armor-piercing in 2.8b radius,
	 * max 6 visual bolts/shot for rock-solid FPS), launches targets skyward (+0.68 Y), pulls gently inward
	 * toward the cyclone axis, and inflicts SLOWNESS II (2.5s).
	 */
	private void hitTempestCorridorTargets(
		ServerLevel sl,
		@Nullable LivingEntity owner,
		Vec3 start,
		Vec3 end,
		Vec3 dir
	) {
		DamageSource src = (owner instanceof Player p)
			? sl.damageSources().indirectMagic(this, p)
			: sl.damageSources().magic();

		AABB corridorBox = new AABB(start, end).inflate(TEMPEST_CORRIDOR_RADIUS + 0.8);
		Vec3 seg = end.subtract(start);
		double segLenSq = Math.max(1.0E-5, seg.lengthSqr());

		for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, corridorBox, e ->
			isValidTarget(e, owner) && !this.hitEntities.contains(e.getUUID())
		)) {
			Vec3 tc = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			double t = Mth.clamp(tc.subtract(start).dot(seg) / segLenSq, 0.0, 1.0);
			Vec3 closestOnAxis = start.add(seg.scale(t));
			double allowedR = TEMPEST_CORRIDOR_RADIUS + target.getBbWidth() * 0.45;
			if (tc.distanceToSqr(closestOnAxis) > allowedR * allowedR) {
				continue;
			}

			this.hitEntities.add(target.getUUID());
			target.invulnerableTime = 0;
			target.hurt(src, TEMPEST_DAMAGE);

			// Chained Thiên Lôi Bạch Vân strike down on every swept target (visual bolts capped at 6/shot; full DMG for all)
			if (this.lightningStruckEntities.add(target.getUUID())) {
				boolean spawnVisual = this.tempestVisualBoltsSpawned < TEMPEST_MAX_VISUAL_BOLTS;
				if (spawnVisual) {
					this.tempestVisualBoltsSpawned++;
				}
				summonSafeLightning(
					sl, owner, target,
					TEMPEST_LIGHTNING_DMG,
					TEMPEST_LIGHTNING_DMG,
					TEMPEST_LIGHTNING_SPLASH_RAD,
					spawnVisual,
					false
				);
			}

			if (target.isAlive()) {
				target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1)); // Slowness II (2.5s)

				// Gentle inward wind pull toward the cyclone axis + skyward launch (vy = +0.68) applied AFTER damage!
				Vec3 toAxis = closestOnAxis.subtract(tc);
				Vec3 horizPull = new Vec3(toAxis.x, 0.0, toAxis.z);
				double pullLen = horizPull.length();
				Vec3 pullVel = (pullLen > 0.15) ? horizPull.scale(Math.min(0.42, pullLen * 0.25) / pullLen) : Vec3.ZERO;
				Vec3 curVel = target.getDeltaMovement();
				target.setDeltaMovement(
					curVel.x * 0.35 + pullVel.x + dir.x * 0.18,
					Math.max(curVel.y, 0.68),
					curVel.z * 0.35 + pullVel.z + dir.z * 0.18
				);
				target.hurtMarked = true;
			}

			sl.playSound(null, tc.x, tc.y, tc.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.05f, 1.25f);
			sl.sendParticles(TEMPEST_WHITE_DUST, tc.x, tc.y, tc.z, 7, 0.35, 0.40, 0.35, 0.0);
			sl.sendParticles(ParticleTypes.CLOUD, tc.x, tc.y, tc.z, 4, 0.28, 0.32, 0.28, 0.06);
		}
	}

	/** Buries 35%–40% of the arrow's 1.35b length straight into the struck true-solid block! */
	private void impaleIntoSolidBlock(ServerLevel sl, Vec3 surfacePos, Vec3 dir, boolean tempest) {
		float scale = tempest ? 1.6f : 1.0f;
		// 35%–40% of 1.35b length = ~0.50b * scale buried cleanly into the solid surface!
		double embedDepth = 0.50 * scale;
		Vec3 buriedTipPos = surfacePos.add(dir.scale(embedDepth));

		this.surfaceImpactPos = surfacePos;
		this.setDeltaMovement(Vec3.ZERO);
		this.setPos(buriedTipPos.x, buriedTipPos.y, buriedTipPos.z);
		this.entityData.set(DATA_IMPALED, true);
		this.impaledTicks = 0;

		sl.playSound(null, surfacePos.x, surfacePos.y, surfacePos.z,
			SoundEvents.AMETHYST_CLUSTER_PLACE, SoundSource.PLAYERS, 0.90f, tempest ? 0.95f : 1.25f);
		sl.sendParticles(SHATTER_CYAN_DUST, surfacePos.x, surfacePos.y, surfacePos.z, 4, 0.14, 0.14, 0.14, 0.0);
		sl.sendParticles(ParticleTypes.CLOUD, surfacePos.x, surfacePos.y, surfacePos.z, 2, 0.12, 0.12, 0.12, 0.03);
	}

	private void shatterAndDiscard(ServerLevel sl) {
		Vec3 p = (this.surfaceImpactPos != null) ? this.surfaceImpactPos : this.position();
		// Crisp 7-particle (6–8 spec) wind-crystal dissipation burst!
		sl.sendParticles(ParticleTypes.CLOUD, p.x, p.y, p.z, 3, 0.18, 0.18, 0.18, 0.05);
		sl.sendParticles(SHATTER_CYAN_DUST, p.x, p.y, p.z, 4, 0.22, 0.22, 0.22, 0.0);
		sl.playSound(null, p.x, p.y, p.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.65f, 1.45f);
		this.discard();
	}

	@Nullable
	private LivingEntity resolveOwner(ServerLevel sl) {
		if (this.ownerUuid == null) {
			return null;
		}
		Player p = sl.getPlayerByUUID(this.ownerUuid);
		if (p != null) {
			return p;
		}
		Entity e = sl.getEntity(this.ownerUuid);
		return e instanceof LivingEntity le ? le : null;
	}

	private boolean isValidTarget(LivingEntity e, @Nullable LivingEntity owner) {
		if (!e.isAlive() || e.isSpectator()) {
			return false;
		}
		if (this.ownerUuid != null && e.getUUID().equals(this.ownerUuid)) {
			return false;
		}
		return owner == null || !e.isAlliedTo(owner);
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
	protected void readAdditionalSaveData(CompoundTag tag) {
		if (tag.hasUUID("Owner")) {
			this.ownerUuid = tag.getUUID("Owner");
		}
		if (tag.contains("NormalDamage")) {
			this.normalDamage = tag.getFloat("NormalDamage");
		}
		if (tag.contains("PullProgress")) {
			this.pullProgress = Mth.clamp(tag.getFloat("PullProgress"), 0.0f, 1.0f);
		}
		if (tag.contains("TempestVisualBolts")) {
			this.tempestVisualBoltsSpawned = tag.getInt("TempestVisualBolts");
		}
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		if (this.ownerUuid != null) {
			tag.putUUID("Owner", this.ownerUuid);
		}
		tag.putFloat("NormalDamage", this.normalDamage);
		tag.putFloat("PullProgress", this.pullProgress);
		tag.putInt("TempestVisualBolts", this.tempestVisualBoltsSpawned);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "gale_arrow_controller", 0, state -> state.setAndContinue(ANIM_IDLE)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


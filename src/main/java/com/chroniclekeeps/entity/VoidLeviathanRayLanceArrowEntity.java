package com.chroniclekeeps.entity;

import com.chroniclekeeps.item.VoidLeviathanRayBowItem;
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
 * 3D GeckoLib Void-Crystal Lance Arrow ({@code chroniclekeeps:void_leviathan_ray_lance_arrow}) fired by
 * {@link VoidLeviathanRayBowItem} on draws {@code >= 70%}.
 *
 * <ul>
 *   <li><b>Flat Zero-Gravity Corridor:</b> Flies at {@code 3.6} b/t with ZERO gravity for the first {@code 24.0} blocks,
 *       transitioning to gentle arc drop beyond {@code 24.0} blocks.</li>
 *   <li><b>Armor-Piercing Penetration:</b> Pierces up to {@code 3} enemies (passive) or {@code 5} enemies (Full-Charge
 *       Starfall), crediting {@code owner} properly for kill/loot drops while skipping self and allies.</li>
 *   <li><b>Astral Gravity Mark:</b> Applies {@code SLOWNESS II} + {@code GLOWING} ({@code 4.0s}); striking an already
 *       marked enemy detonates for {@code +3.5f} bonus Void Magic damage with clean mid-air {@code END_ROD} +
 *       {@code REVERSE_PORTAL} sparks.</li>
 *   <li><b>Starfall Trigger:</b> Empowered {@code 100%} shots summon 5 staggered 3D
 *       {@link VoidLeviathanRayStarShardEntity} meteors on first enemy hit (or solid block impact if missed).</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaking/fire, ZERO floor circles.</li>
 * </ul>
 */
public class VoidLeviathanRayLanceArrowEntity extends Entity implements GeoEntity {
	public static final double FLIGHT_SPEED          = 3.60;
	public static final double ZERO_GRAVITY_RANGE    = 24.0;
	private static final double POST_RANGE_GRAVITY   = 0.025;
	private static final int PASSIVE_MAX_PIERCE      = 3;
	private static final int STARFALL_MAX_PIERCE     = 5;
	private static final int MAX_FLIGHT_TICKS        = 80;
	private static final int IMPALE_LIFETIME_TICKS   = 35;

	private static final DustParticleOptions CYAN_STREAK_DUST =
		new DustParticleOptions(new Vector3f(0.361f, 0.902f, 0.902f), 0.58f);
	private static final DustParticleOptions VIOLET_STARFALL_DUST =
		new DustParticleOptions(new Vector3f(0.482f, 0.247f, 0.894f), 0.85f);

	private static final EntityDataAccessor<Boolean> DATA_STARFALL =
		SynchedEntityData.defineId(VoidLeviathanRayLanceArrowEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_IMPALED =
		SynchedEntityData.defineId(VoidLeviathanRayLanceArrowEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Float> DATA_LOCKED_YAW =
		SynchedEntityData.defineId(VoidLeviathanRayLanceArrowEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_LOCKED_PITCH =
		SynchedEntityData.defineId(VoidLeviathanRayLanceArrowEntity.class, EntityDataSerializers.FLOAT);

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.void_leviathan_ray_lance_arrow.idle");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	private final Set<UUID> hitEntities = new HashSet<>();
	private Vec3 flightVelocity = Vec3.ZERO;
	@Nullable
	private Vec3 surfaceImpactPos;
	private float shotDamage = VoidLeviathanRayBowItem.LANCE_BASE_DAMAGE;
	private int punchLevel = 0;
	private int flameLevel = 0;
	private double distanceTraveled = 0.0;
	private int impaledTicks = 0;
	private boolean starfallTriggered = false;

	public VoidLeviathanRayLanceArrowEntity(EntityType<? extends VoidLeviathanRayLanceArrowEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	public static VoidLeviathanRayLanceArrowEntity spawnShot(
		ServerLevel sl,
		Player owner,
		Vec3 aimDir,
		float damage,
		int punchLevel,
		int flameLevel,
		boolean starfall
	) {
		Vec3 dir = aimDir.normalize();
		Vec3 spawnPos = owner.getEyePosition().add(0.0, -0.10, 0.0).add(dir.scale(0.68));

		VoidLeviathanRayLanceArrowEntity arrow = new VoidLeviathanRayLanceArrowEntity(
			ModEntities.VOID_LEVIATHAN_RAY_LANCE_ARROW, sl
		);
		arrow.ownerUuid = owner.getUUID();
		arrow.shotDamage = damage;
		arrow.punchLevel = Math.max(0, punchLevel);
		arrow.flameLevel = Math.max(0, flameLevel);
		arrow.flightVelocity = dir.scale(FLIGHT_SPEED);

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

		arrow.entityData.set(DATA_STARFALL, starfall);
		arrow.entityData.set(DATA_IMPALED, false);
		arrow.entityData.set(DATA_LOCKED_YAW, yaw);
		arrow.entityData.set(DATA_LOCKED_PITCH, pitch);

		sl.addFreshEntity(arrow);
		return arrow;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_STARFALL, false);
		builder.define(DATA_IMPALED, false);
		builder.define(DATA_LOCKED_YAW, 0.0f);
		builder.define(DATA_LOCKED_PITCH, 0.0f);
	}

	public boolean isStarfall() {
		return this.entityData.get(DATA_STARFALL);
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

		// Zero gravity for the first 24.0 blocks; subtle realistic drop past 24.0 blocks
		if (this.distanceTraveled > ZERO_GRAVITY_RANGE) {
			this.flightVelocity = this.flightVelocity.add(0.0, -POST_RANGE_GRAVITY, 0.0);
		}

		double stepSpeed = this.flightVelocity.length();
		if (stepSpeed < 1.0E-4) {
			this.discard();
			return;
		}

		Vec3 dir = this.flightVelocity.scale(1.0 / stepSpeed);
		Vec3 curPos = this.position();
		Vec3 nextPos = curPos.add(this.flightVelocity);

		float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
		float pitch = (float) Math.toDegrees(Math.asin(Mth.clamp(-dir.y, -1.0, 1.0)));
		this.setYRot(yaw);
		this.setXRot(pitch);
		this.entityData.set(DATA_LOCKED_YAW, yaw);
		this.entityData.set(DATA_LOCKED_PITCH, pitch);

		// 1. True solid-block check (strictly skips tall grass, flowers, snow layers, water)
		BlockHitResult solidHit = ArchonCrystalShardEntity.findFirstSolidBlockHit(sl, curPos, nextPos);
		Vec3 travelEnd = (solidHit != null) ? solidHit.getLocation() : nextPos;

		// 2. Clean aerial astral streak (empowered meteor wake for Starfall shots)
		boolean starfall = this.isStarfall();
		renderFlightTrail(sl, curPos, travelEnd, starfall);

		// 3. Piercing entity hit sweep along curPos -> travelEnd
		LivingEntity owner = resolveOwner(sl);
		boolean exhaustedPierce = hitPiercedTargets(sl, owner, curPos, travelEnd, dir, starfall);
		if (exhaustedPierce) {
			shatterAndDiscard(sl);
			return;
		}

		// 4. Solid block impact -> trigger Starfall if empowered & not yet triggered, then impale deeply
		if (solidHit != null) {
			Vec3 hitLoc = solidHit.getLocation();
			if (starfall && !this.starfallTriggered) {
				this.starfallTriggered = true;
				VoidLeviathanRayBowItem.scheduleStarfallBarrage(sl, owner, hitLoc, dir);
			}
			impaleIntoSolidBlock(sl, hitLoc, dir, starfall);
			return;
		}

		this.distanceTraveled += curPos.distanceTo(travelEnd);
		this.setDeltaMovement(this.flightVelocity);
		this.setPos(travelEnd.x, travelEnd.y, travelEnd.z);

		if (travelEnd.y < sl.getMinBuildHeight() - 16) {
			this.discard();
		}
	}

	private static void renderFlightTrail(ServerLevel sl, Vec3 start, Vec3 end, boolean starfall) {
		int steps = starfall ? 5 : 3;
		for (int i = 0; i < steps; i++) {
			double t = (i + 0.5) / steps;
			double px = Mth.lerp(t, start.x, end.x);
			double py = Mth.lerp(t, start.y, end.y);
			double pz = Mth.lerp(t, start.z, end.z);
			sl.sendParticles(CYAN_STREAK_DUST, px, py, pz, 1, 0.02, 0.02, 0.02, 0.0);
			if (starfall) {
				sl.sendParticles(VIOLET_STARFALL_DUST, px, py, pz, 1, 0.08, 0.08, 0.08, 0.0);
				if (i % 2 == 0) {
					sl.sendParticles(ParticleTypes.END_ROD, px, py, pz, 1, 0.05, 0.05, 0.05, 0.01);
					sl.sendParticles(ParticleTypes.REVERSE_PORTAL, px, py, pz, 1, 0.08, 0.08, 0.08, 0.02);
				}
			}
		}
	}

	private boolean hitPiercedTargets(
		ServerLevel sl,
		@Nullable LivingEntity owner,
		Vec3 start,
		Vec3 end,
		Vec3 dir,
		boolean starfall
	) {
		int maxPierce = starfall ? STARFALL_MAX_PIERCE : PASSIVE_MAX_PIERCE;
		DamageSource pierceSrc = (owner != null)
			? sl.damageSources().indirectMagic(this, owner)
			: sl.damageSources().magic();

		long now = sl.getServer().overworld().getGameTime();
		AABB sweep = new AABB(start, end).inflate(0.55);

		for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, sweep, e ->
			isValidTarget(e, owner) && !this.hitEntities.contains(e.getUUID())
		)) {
			Optional<Vec3> hitOpt = target.getBoundingBox().inflate(0.35).clip(start, end);
			if (hitOpt.isEmpty()) {
				continue;
			}
			this.hitEntities.add(target.getUUID());
			Vec3 hp = hitOpt.get();

			// Properly attribute kill credit & loot to the archer
			if (owner != null) {
				target.setLastHurtByMob(owner);
				if (owner instanceof Player p) {
					target.setLastHurtByPlayer(p);
				}
			}

			// 1. Primary armor-piercing lance damage
			target.invulnerableTime = 0;
			target.hurt(pierceSrc, this.shotDamage);

			// 2. Apply PUNCH knockback & FLAME direct burn (ZERO terrain fire!)
			if (target.isAlive() && this.punchLevel > 0) {
				Vec3 horiz = new Vec3(dir.x, 0.0, dir.z);
				if (horiz.lengthSqr() > 1.0E-4) {
					horiz = horiz.normalize().scale(0.45 * this.punchLevel);
					target.push(horiz.x, 0.10, horiz.z);
					target.hurtMarked = true;
				}
			}
			if (target.isAlive() && this.flameLevel > 0) {
				target.igniteForSeconds(4.0f);
			}

			// 3. Astral Gravity Mark (SLOWNESS II + GLOWING 4.0s) & +3.5f Void Magic Detonation if pre-marked!
			boolean alreadyMarked = VoidLeviathanRayBowItem.checkAndRefreshAstralMark(target.getUUID(), now);
			if (target.isAlive()) {
				target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, VoidLeviathanRayBowItem.ASTRAL_MARK_DURATION_TICKS, 1));
				target.addEffect(new MobEffectInstance(MobEffects.GLOWING, VoidLeviathanRayBowItem.ASTRAL_MARK_DURATION_TICKS, 0));
			}

			if (alreadyMarked && target.isAlive()) {
				target.invulnerableTime = 0;
				target.hurt(pierceSrc, VoidLeviathanRayBowItem.MARK_DETONATION_DAMAGE);
				sl.sendParticles(ParticleTypes.END_ROD, hp.x, hp.y, hp.z, 7, 0.30, 0.35, 0.30, 0.06);
				sl.sendParticles(ParticleTypes.REVERSE_PORTAL, hp.x, hp.y, hp.z, 12, 0.32, 0.38, 0.32, 0.08);
				sl.playSound(null, hp.x, hp.y, hp.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.95f, 1.45f);
			} else {
				sl.sendParticles(CYAN_STREAK_DUST, hp.x, hp.y, hp.z, 5, 0.22, 0.22, 0.22, 0.0);
				sl.sendParticles(ParticleTypes.REVERSE_PORTAL, hp.x, hp.y, hp.z, 4, 0.20, 0.20, 0.20, 0.04);
				sl.playSound(null, hp.x, hp.y, hp.z, SoundEvents.AMETHYST_CLUSTER_HIT, SoundSource.PLAYERS, 0.85f, 1.35f);
			}

			// 4. Trigger 3D Starfall Barrage cleanly on first struck enemy!
			if (starfall && !this.starfallTriggered) {
				this.starfallTriggered = true;
				VoidLeviathanRayBowItem.scheduleStarfallBarrage(sl, owner, target.position(), dir);
			}

			if (this.hitEntities.size() >= maxPierce) {
				this.surfaceImpactPos = hp;
				return true;
			}
		}
		return false;
	}

	private void impaleIntoSolidBlock(ServerLevel sl, Vec3 surfacePos, Vec3 dir, boolean starfall) {
		float scale = starfall ? 1.25f : 1.0f;
		double embedDepth = 0.52 * scale;
		Vec3 buriedPos = surfacePos.add(dir.scale(embedDepth));

		this.surfaceImpactPos = surfacePos;
		this.setDeltaMovement(Vec3.ZERO);
		this.setPos(buriedPos.x, buriedPos.y, buriedPos.z);
		this.entityData.set(DATA_IMPALED, true);
		this.impaledTicks = 0;

		sl.playSound(null, surfacePos.x, surfacePos.y, surfacePos.z,
			SoundEvents.AMETHYST_CLUSTER_PLACE, SoundSource.PLAYERS, 0.90f, starfall ? 0.90f : 1.20f);
		sl.sendParticles(CYAN_STREAK_DUST, surfacePos.x, surfacePos.y, surfacePos.z, 4, 0.14, 0.14, 0.14, 0.0);
		sl.sendParticles(ParticleTypes.REVERSE_PORTAL, surfacePos.x, surfacePos.y, surfacePos.z, 4, 0.16, 0.16, 0.16, 0.04);
	}

	private void shatterAndDiscard(ServerLevel sl) {
		Vec3 p = (this.surfaceImpactPos != null) ? this.surfaceImpactPos : this.position();
		sl.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 3, 0.18, 0.18, 0.18, 0.04);
		sl.sendParticles(ParticleTypes.REVERSE_PORTAL, p.x, p.y, p.z, 5, 0.22, 0.22, 0.22, 0.05);
		sl.playSound(null, p.x, p.y, p.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.60f, 1.40f);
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
		if (tag.contains("ShotDamage")) {
			this.shotDamage = tag.getFloat("ShotDamage");
		}
		this.punchLevel = tag.getInt("PunchLevel");
		this.flameLevel = tag.getInt("FlameLevel");
		this.starfallTriggered = tag.getBoolean("StarfallTriggered");
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		if (this.ownerUuid != null) {
			tag.putUUID("Owner", this.ownerUuid);
		}
		tag.putFloat("ShotDamage", this.shotDamage);
		tag.putInt("PunchLevel", this.punchLevel);
		tag.putInt("FlameLevel", this.flameLevel);
		tag.putBoolean("StarfallTriggered", this.starfallTriggered);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "lance_arrow_controller", 0, state -> state.setAndContinue(ANIM_IDLE)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


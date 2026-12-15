package com.chroniclekeeps.entity;

import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Skill 2 of {@link CloudspireWyvernEntity} — <b>Hơi Thở Thiên Lôi</b> ({@code TEMPEST_BREATH}).
 * <ul>
 *   <li><b>0.90s Charge (18t):</b> Renders a blazing rotating 3D storm-lightning orb directly inside the
 *       dragon's open jaws while rapidly tracking target at {@code 5.5°/tick}.</li>
 *   <li><b>2.00s Active Breath (40t):</b> Fires a colossal {@code 28.0}-block 3D tempest-lightning beam
 *       ({@code 0.65b} blazing white-cyan core + {@code 1.40b} spinning vortex crystal casing + sliding 3D
 *       wind-crystal rings) tracking smoothly at {@code 2.8°/tick} yaw &amp; {@code 1.8°/tick} pitch while
 *       forcing Boss &amp; head orientation in 1:1 lockstep every tick.</li>
 *   <li><b>Collider-Only Raycast:</b> {@link ClipContext.Block#COLLIDER} &amp; {@link ClipContext.Fluid#NONE}
 *       (pierces tall grass/flowers/vines/water, stops on real solid blocks, zero block destruction).</li>
 *   <li><b>60+ FPS Client Interpolation &amp; Anti-Culling:</b> {@code noCulling = true}, 32-block culling box,
 *       synced {@code BEAM_YAW / BEAM_PITCH / BEAM_LENGTH / ORIGIN_X/Y/Z} with {@code Mth.rotLerp}.</li>
 * </ul>
 */
public class TempestBreathBeamEntity extends Entity {
	private static final EntityDataAccessor<Float> DATA_BEAM_YAW =
		SynchedEntityData.defineId(TempestBreathBeamEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_BEAM_PITCH =
		SynchedEntityData.defineId(TempestBreathBeamEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_BEAM_LENGTH =
		SynchedEntityData.defineId(TempestBreathBeamEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_ORIGIN_X =
		SynchedEntityData.defineId(TempestBreathBeamEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_ORIGIN_Y =
		SynchedEntityData.defineId(TempestBreathBeamEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_ORIGIN_Z =
		SynchedEntityData.defineId(TempestBreathBeamEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> DATA_FIRING =
		SynchedEntityData.defineId(TempestBreathBeamEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_HIT_SURFACE =
		SynchedEntityData.defineId(TempestBreathBeamEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_AGE =
		SynchedEntityData.defineId(TempestBreathBeamEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_CHARGE_TICKS =
		SynchedEntityData.defineId(TempestBreathBeamEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_FIRE_TICKS =
		SynchedEntityData.defineId(TempestBreathBeamEntity.class, EntityDataSerializers.INT);

	public static final double MAX_BEAM_RANGE       = 34.0;
	public static final int DEFAULT_CHARGE_TICKS    = 18;   // 0.90s charge
	public static final int DEFAULT_FIRE_TICKS      = 40;   // 2.00s active tracking breath
	public static final float CHARGE_YAW_TURN_RATE  = 5.5f; // deg/tick
	public static final float CHARGE_PITCH_TURN_RATE = 4.2f;
	public static final float FIRE_YAW_TURN_RATE    = 2.8f; // exact spec: 2.8°/tick smooth tracking
	public static final float FIRE_PITCH_TURN_RATE  = 1.8f;
	public static final double BEAM_HIT_RADIUS      = 1.45;
	private static final float TICK_DAMAGE          = 5.0f;
	private static final int DAMAGE_INTERVAL_TICKS  = 4;

	@Nullable
	private UUID ownerUuid;
	@Nullable
	private CloudspireWyvernEntity cachedOwner;
	private float beamYaw;
	private float beamPitch;
	private int chargeTicks = DEFAULT_CHARGE_TICKS;
	private int fireTicks = DEFAULT_FIRE_TICKS;
	private int ageTicks = 0;
	private final Map<UUID, Integer> lastVictimHitTick = new HashMap<>();

	// Client 60+ FPS interpolation state
	private boolean clientInterpInit = false;
	private float prevBeamYaw;
	private float currBeamYaw;
	private float prevBeamPitch;
	private float currBeamPitch;
	private float prevBeamLength;
	private float currBeamLength;
	private Vec3 prevOrigin = Vec3.ZERO;
	private Vec3 currOrigin = Vec3.ZERO;

	public TempestBreathBeamEntity(EntityType<? extends TempestBreathBeamEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.noCulling = true;
	}

	public static TempestBreathBeamEntity spawnTracking(
		ServerLevel sl,
		CloudspireWyvernEntity owner,
		float initYawDeg,
		float initPitchDeg,
		int chargeTicks,
		int fireTicks
	) {
		TempestBreathBeamEntity beam = new TempestBreathBeamEntity(ModEntities.TEMPEST_BREATH_BEAM, sl);
		beam.ownerUuid = owner.getUUID();
		beam.cachedOwner = owner;
		beam.beamYaw = initYawDeg;
		beam.beamPitch = Mth.clamp(initPitchDeg, -40.0f, 52.0f);
		beam.chargeTicks = Math.max(4, chargeTicks);
		beam.fireTicks = Math.max(10, fireTicks);

		beam.entityData.set(DATA_CHARGE_TICKS, beam.chargeTicks);
		beam.entityData.set(DATA_FIRE_TICKS, beam.fireTicks);
		beam.entityData.set(DATA_FIRING, false);
		beam.entityData.set(DATA_HIT_SURFACE, false);
		beam.entityData.set(DATA_BEAM_YAW, beam.beamYaw);
		beam.entityData.set(DATA_BEAM_PITCH, beam.beamPitch);
		beam.entityData.set(DATA_BEAM_LENGTH, 0.0f);
		beam.entityData.set(DATA_AGE, 0);

		Vec3 origin = computeWallSafeMouth(sl, owner, beam.beamYaw);
		beam.setPos(origin.x, origin.y, origin.z);
		beam.syncOrigin(origin);
		owner.forceSyncTempestBreathAim(beam.beamYaw, beam.beamPitch);

		sl.addFreshEntity(beam);
		return beam;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_BEAM_YAW, 0.0f);
		builder.define(DATA_BEAM_PITCH, 10.0f);
		builder.define(DATA_BEAM_LENGTH, 0.0f);
		builder.define(DATA_ORIGIN_X, 0.0f);
		builder.define(DATA_ORIGIN_Y, 0.0f);
		builder.define(DATA_ORIGIN_Z, 0.0f);
		builder.define(DATA_FIRING, false);
		builder.define(DATA_HIT_SURFACE, false);
		builder.define(DATA_AGE, 0);
		builder.define(DATA_CHARGE_TICKS, DEFAULT_CHARGE_TICKS);
		builder.define(DATA_FIRE_TICKS, DEFAULT_FIRE_TICKS);
	}

	public float getBeamYaw() { return this.entityData.get(DATA_BEAM_YAW); }
	public float getBeamPitch() { return this.entityData.get(DATA_BEAM_PITCH); }
	public float getBeamLength() { return this.entityData.get(DATA_BEAM_LENGTH); }
	public boolean isFiring() { return this.entityData.get(DATA_FIRING); }
	public boolean hasHitSurface() { return this.entityData.get(DATA_HIT_SURFACE); }
	public int getBeamAge() { return this.entityData.get(DATA_AGE); }
	public int getChargeTicks() { return Math.max(1, this.entityData.get(DATA_CHARGE_TICKS)); }
	public int getFireTicks() { return Math.max(1, this.entityData.get(DATA_FIRE_TICKS)); }

	public Vec3 getSyncedOrigin() {
		return new Vec3(
			this.entityData.get(DATA_ORIGIN_X),
			this.entityData.get(DATA_ORIGIN_Y),
			this.entityData.get(DATA_ORIGIN_Z)
		);
	}

	public float getLerpedBeamYaw(float pt) {
		return this.clientInterpInit ? Mth.rotLerp(pt, this.prevBeamYaw, this.currBeamYaw) : getBeamYaw();
	}

	public float getLerpedBeamPitch(float pt) {
		return this.clientInterpInit ? Mth.lerp(pt, this.prevBeamPitch, this.currBeamPitch) : getBeamPitch();
	}

	public float getLerpedBeamLength(float pt) {
		return this.clientInterpInit ? Mth.lerp(pt, this.prevBeamLength, this.currBeamLength) : getBeamLength();
	}

	public Vec3 getLerpedOrigin(float pt) {
		if (!this.clientInterpInit) {
			Vec3 so = getSyncedOrigin();
			return so.lengthSqr() > 1.0E-4 ? so : this.getPosition(pt);
		}
		return new Vec3(
			Mth.lerp(pt, this.prevOrigin.x, this.currOrigin.x),
			Mth.lerp(pt, this.prevOrigin.y, this.currOrigin.y),
			Mth.lerp(pt, this.prevOrigin.z, this.currOrigin.z)
		);
	}

	@Override
	public AABB getBoundingBoxForCulling() {
		Vec3 o = this.position();
		return new AABB(o.x - 32.0, o.y - 32.0, o.z - 32.0, o.x + 32.0, o.y + 32.0, o.z + 32.0);
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 128.0 * 128.0;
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

	private void syncOrigin(Vec3 origin) {
		this.entityData.set(DATA_ORIGIN_X, (float) origin.x);
		this.entityData.set(DATA_ORIGIN_Y, (float) origin.y);
		this.entityData.set(DATA_ORIGIN_Z, (float) origin.z);
	}

	private static Vec3 computeWallSafeMouth(ServerLevel sl, CloudspireWyvernEntity owner, float yawDeg) {
		Vec3 desired = owner.getTempestMouthPos(yawDeg);
		Vec3 neckBase = owner.position().add(0.0, 6.20, 0.0);
		BlockHitResult preHit = sl.clip(new ClipContext(
			neckBase, desired, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner
		));
		if (preHit.getType() != HitResult.Type.MISS) {
			Vec3 seg = preHit.getLocation().subtract(neckBase);
			double d = seg.length();
			if (d > 0.35) {
				return neckBase.add(seg.scale((d - 0.25) / d));
			}
			return neckBase;
		}
		return desired;
	}

	@Override
	public void tick() {
		super.tick();

		if (this.level().isClientSide) {
			float sy = getBeamYaw();
			float sp = getBeamPitch();
			float slen = getBeamLength();
			Vec3 so = getSyncedOrigin();
			if (so.lengthSqr() < 1.0E-4) {
				so = this.position();
			}
			if (!this.clientInterpInit) {
				this.prevBeamYaw = sy; this.currBeamYaw = sy;
				this.prevBeamPitch = sp; this.currBeamPitch = sp;
				this.prevBeamLength = slen; this.currBeamLength = slen;
				this.prevOrigin = so; this.currOrigin = so;
				this.clientInterpInit = true;
			} else {
				this.prevBeamYaw = this.currBeamYaw; this.currBeamYaw = sy;
				this.prevBeamPitch = this.currBeamPitch; this.currBeamPitch = sp;
				this.prevBeamLength = this.currBeamLength; this.currBeamLength = slen;
				this.prevOrigin = this.currOrigin; this.currOrigin = so;
			}
			return;
		}

		ServerLevel sl = (ServerLevel) this.level();
		CloudspireWyvernEntity owner = resolveOwner(sl);
		int totalTicks = this.chargeTicks + this.fireTicks;
		if (owner == null || !owner.isAlive() || owner.isDeadOrDying()
			|| owner.getActionState() != CloudspireWyvernEntity.ACTION_TEMPEST_BREATH
			|| this.ageTicks >= totalTicks) {
			this.discard();
			return;
		}

		boolean firing = this.ageTicks >= this.chargeTicks;
		LivingEntity target = owner.getTarget();

		// Smooth angular pursuit every tick (5.5°/t during charge, 2.8°/t yaw + 1.8°/t pitch during fire!)
		if (target != null && target.isAlive()) {
			Vec3 tgtChest = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
			double dx = tgtChest.x - owner.getX();
			double dz = tgtChest.z - owner.getZ();
			double distXZ = Math.sqrt(dx * dx + dz * dz);
			if (distXZ > 0.25) {
				float desiredYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
				float yawRate = firing ? FIRE_YAW_TURN_RATE : CHARGE_YAW_TURN_RATE;
				this.beamYaw = Mth.approachDegrees(this.beamYaw, desiredYaw, yawRate);
			}

			Vec3 approxMouth = owner.getTempestMouthPos(this.beamYaw);
			double horiz = distXZ > 3.2
				? Math.hypot(tgtChest.x - approxMouth.x, tgtChest.z - approxMouth.z)
				: Math.max(2.2, distXZ);
			double dy = tgtChest.y - approxMouth.y;
			float desiredPitch = Mth.clamp(
				(float) (Mth.atan2(-dy, Math.max(1.2, horiz)) * Mth.RAD_TO_DEG),
				-40.0f, 52.0f
			);
			float pitchRate = firing ? FIRE_PITCH_TURN_RATE : CHARGE_PITCH_TURN_RATE;
			this.beamPitch = Mth.approach(this.beamPitch, desiredPitch, pitchRate);
		}

		// Sync Wyvern body/head rotation 1:1 with live beam yaw & recalculate dynamic mouth origin!
		owner.forceSyncTempestBreathAim(this.beamYaw, this.beamPitch);
		Vec3 origin = computeWallSafeMouth(sl, owner, this.beamYaw);
		this.setPos(origin.x, origin.y, origin.z);
		syncOrigin(origin);
		this.entityData.set(DATA_BEAM_YAW, this.beamYaw);
		this.entityData.set(DATA_BEAM_PITCH, this.beamPitch);
		this.entityData.set(DATA_FIRING, firing);

		if (!firing) {
			tickChargePhase(sl, owner, origin);
		} else {
			tickFirePhase(sl, owner, origin);
		}

		this.ageTicks++;
		this.entityData.set(DATA_AGE, this.ageTicks);
	}

	private void tickChargePhase(ServerLevel sl, CloudspireWyvernEntity owner, Vec3 origin) {
		this.entityData.set(DATA_BEAM_LENGTH, 0.0f);
		this.entityData.set(DATA_HIT_SURFACE, false);

		float frac = Mth.clamp((float) this.ageTicks / (float) Math.max(1, this.chargeTicks), 0.0f, 1.0f);
		int count = frac > 0.55f ? 6 : 4;
		for (int i = 0; i < count; i++) {
			double a1 = sl.random.nextDouble() * Math.PI * 2.0;
			double a2 = (sl.random.nextDouble() - 0.5) * Math.PI;
			double rad = 2.6 * (1.0 - 0.55 * frac) + 0.55;
			double px = origin.x + Math.cos(a1) * Math.cos(a2) * rad;
			double py = origin.y + Math.sin(a2) * rad;
			double pz = origin.z + Math.sin(a1) * Math.cos(a2) * rad;
			Vec3 inward = origin.subtract(px, py, pz).normalize().scale(0.36);
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, px, py, pz, 0, inward.x, inward.y, inward.z, 1.0);
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, px, py, pz, 0, inward.x * 0.85, inward.y * 0.85, inward.z * 0.85, 1.0);
			if (i % 2 == 0) {
				sl.sendParticles(ParticleTypes.CLOUD, px, py, pz, 0, inward.x * 0.6, inward.y * 0.6, inward.z * 0.6, 1.0);
			}
		}

		if (this.ageTicks == 4 || this.ageTicks == 9 || this.ageTicks == 14) {
			sl.playSound(null, owner.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, this.getSoundSource(), 0.95f + 0.55f * frac, 1.15f + 0.65f * frac);
		}
	}

	private void tickFirePhase(ServerLevel sl, CloudspireWyvernEntity owner, Vec3 origin) {
		int fireTick = this.ageTicks - this.chargeTicks;

		if (fireTick == 0) {
			sl.playSound(null, owner.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, this.getSoundSource(), 2.20f, 1.48f);
			sl.playSound(null, owner.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, this.getSoundSource(), 1.75f, 1.12f);
			sl.playSound(null, owner.blockPosition(), SoundEvents.LIGHTNING_BOLT_IMPACT, this.getSoundSource(), 1.85f, 1.15f);
			GauntletEffectsS2CPacket.sendToNearby(
				sl, owner.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
				origin, 0.78f, 14, 42.0f
			);
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, origin.x, origin.y, origin.z, 22, 0.55, 0.55, 0.55, 0.34);
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, origin.x, origin.y, origin.z, 16, 0.45, 0.45, 0.45, 0.16);
			sl.sendParticles(ParticleTypes.CLOUD, origin.x, origin.y, origin.z, 14, 0.45, 0.45, 0.45, 0.18);
		}

		// Collider-only 34.0-block raycast (pierces grass/flowers/vines/water cleanly!)
		Vec3 dir = Vec3.directionFromRotation(this.beamPitch, this.beamYaw).normalize();
		Vec3 rawEnd = origin.add(dir.scale(MAX_BEAM_RANGE));
		BlockHitResult hit = sl.clip(new ClipContext(
			origin, rawEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner
		));
		boolean hitSurface = hit.getType() != HitResult.Type.MISS;
		Vec3 end = hitSurface ? hit.getLocation() : rawEnd;
		float beamLen = (float) origin.distanceTo(end);

		this.entityData.set(DATA_BEAM_LENGTH, beamLen);
		this.entityData.set(DATA_HIT_SURFACE, hitSurface);

		// Rhythmic Vanilla 1.21.1 SONIC_BOOM rings interleaved with SOUL_FIRE_FLAME + SNOWFLAKE + END_ROD along the beam!
		if (fireTick % 4 == 0) {
			double step = 3.2;
			int offsetPhase = (fireTick / 4) % 2;
			for (double d = 2.0 + offsetPhase * 1.4; d < beamLen - 0.5; d += step) {
				Vec3 bp = origin.add(dir.scale(d));
				sl.sendParticles(ParticleTypes.SONIC_BOOM, bp.x, bp.y, bp.z, 1, 0.0, 0.0, 0.0, 0.0);
			}
			if (fireTick > 0 && fireTick % 12 == 0) {
				sl.playSound(null, owner.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, this.getSoundSource(), 1.35f, 1.56f);
			}
		}
		if (fireTick % 2 == 0) {
			for (double d = 1.4; d < beamLen; d += 2.2) {
				Vec3 bp = origin.add(dir.scale(d));
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, bp.x, bp.y, bp.z, 1, 0.35, 0.35, 0.35, 0.05);
				sl.sendParticles(ParticleTypes.SNOWFLAKE, bp.x, bp.y, bp.z, 1, 0.42, 0.42, 0.42, 0.04);
				sl.sendParticles(ParticleTypes.END_ROD, bp.x, bp.y, bp.z, 1, 0.28, 0.28, 0.28, 0.04);
			}
		}

		if (hitSurface) {
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, end.x, end.y + 0.16, end.z, 8, 0.34, 0.30, 0.34, 0.30);
			sl.sendParticles(ParticleTypes.END_ROD, end.x, end.y + 0.18, end.z, 5, 0.28, 0.28, 0.28, 0.24);
			sl.sendParticles(ParticleTypes.CLOUD, end.x, end.y + 0.22, end.z, 4, 0.32, 0.22, 0.32, 0.12);
			if (fireTick % 4 == 0) {
				BlockPos hitBp = BlockPos.containing(end);
				sl.playSound(null, hitBp, SoundEvents.TRIDENT_THUNDER.value(), this.getSoundSource(), 0.72f, 1.45f);
				GauntletEffectsS2CPacket.sendToNearby(
					sl, owner.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
					end, 0.26f, 5, 26.0f
				);
			}
		}

		if (fireTick % 2 == 0) {
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, origin.x, origin.y, origin.z, 3, 0.30, 0.30, 0.30, 0.18);
		}
		if (fireTick % 6 == 0) {
			sl.playSound(null, owner.blockPosition(), SoundEvents.BREEZE_IDLE_AIR, this.getSoundSource(), 1.45f, 0.85f);
		}

		// Cylindrical hitbox sweep along full 28b beam (radius 0.95b, 5.0 dmg every 4 ticks, no self-damage)
		AABB rayBox = new AABB(origin, end).inflate(BEAM_HIT_RADIUS + 1.25);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, rayBox, e ->
			e.isAlive() && !e.isSpectator() && e != owner && !(e instanceof CloudspireWyvernEntity)
		);

		Vec3 seg = end.subtract(origin);
		double segLenSq = Math.max(1.0E-5, seg.lengthSqr());
		for (LivingEntity victim : victims) {
			Vec3 vMid = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0);
			double t = Mth.clamp(vMid.subtract(origin).dot(seg) / segLenSq, 0.0, 1.0);
			Vec3 closest = origin.add(seg.scale(t));
			double clampedY = Mth.clamp(closest.y, victim.getY(), victim.getY() + victim.getBbHeight());
			double dx = closest.x - victim.getX();
			double dy = closest.y - clampedY;
			double dz = closest.z - victim.getZ();
			double hitR = BEAM_HIT_RADIUS + victim.getBbWidth() * 0.45;
			if (dx * dx + dy * dy + dz * dz > hitR * hitR) {
				continue;
			}
			int prevTick = this.lastVictimHitTick.getOrDefault(victim.getUUID(), -999);
			if (this.ageTicks - prevTick < DAMAGE_INTERVAL_TICKS) {
				continue;
			}
			this.lastVictimHitTick.put(victim.getUUID(), this.ageTicks);
			victim.invulnerableTime = 0;
			if (victim.hurt(this.damageSources().indirectMagic(this, owner), TICK_DAMAGE)) {
				Vec3 push = new Vec3(dir.x, 0.0, dir.z);
				if (push.lengthSqr() > 1.0E-4) {
					push = push.normalize();
					victim.setDeltaMovement(victim.getDeltaMovement().add(push.x * 0.36, 0.14, push.z * 0.36));
					victim.hurtMarked = true;
				}
				sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, vMid.x, vMid.y, vMid.z, 10, 0.28, 0.35, 0.28, 0.24);
				sl.playSound(null, victim.blockPosition(), SoundEvents.AMETHYST_CLUSTER_HIT, this.getSoundSource(), 1.15f, 1.65f);
			}
		}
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

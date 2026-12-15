package com.chroniclekeeps.entity;

import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.BlockPos;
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

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Skill 4 — <b>Tia Lăng Kính Khúc Xạ</b> ({@code PRISMATIC_BEAM}).
 * <p>
 * Pure 3D volumetric prismatic laser beam with continuous tick-by-tick angular target tracking:
 * <ul>
 *   <li><b>Charge Phase ({@code 0.95s / 19t}):</b> Spawns a blazing rotating 3D energy orb
 *       ({@code ~1.4b} dia) locked to the Grand Resonance Lance muzzle while tracking the target
 *       swiftly at {@code 6.0°/tick}.</li>
 *   <li><b>Fire Phase ({@code 2.20s / 44t}):</b> Fires a colossal 30-block volumetric 3D prism beam
 *       tracking the target smoothly at {@code 3.1°/tick} yaw &amp; {@code 1.8°/tick} pitch,
 *       forcing Boss body/head rotation and dynamic muzzle origin in 1:1 lockstep every tick.</li>
 *   <li><b>Collider-Only Raycast:</b> Uses {@link ClipContext.Block#COLLIDER} &amp;
 *       {@link ClipContext.Fluid#NONE} so tall grass, flowers, vines, and water never shorten the
 *       beam — only real solid geometry stops it (zero block destruction, zero floor magic circles).</li>
 *   <li><b>60+ FPS Client Interpolation:</b> Syncs {@code BEAM_YAW}, {@code BEAM_PITCH},
 *       {@code BEAM_LENGTH}, and live {@code ORIGIN_X/Y/Z} every tick with {@code Mth.rotLerp}
 *       interpolation and triple anti-culling lock ({@code noCulling}, 32b culling AABB, renderer override).</li>
 * </ul>
 */
public class AmethystPrismBeamEntity extends Entity {
	private static final EntityDataAccessor<Float> DATA_BEAM_YAW =
		SynchedEntityData.defineId(AmethystPrismBeamEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_BEAM_PITCH =
		SynchedEntityData.defineId(AmethystPrismBeamEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_BEAM_LENGTH =
		SynchedEntityData.defineId(AmethystPrismBeamEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_ORIGIN_X =
		SynchedEntityData.defineId(AmethystPrismBeamEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_ORIGIN_Y =
		SynchedEntityData.defineId(AmethystPrismBeamEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_ORIGIN_Z =
		SynchedEntityData.defineId(AmethystPrismBeamEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> DATA_FIRING =
		SynchedEntityData.defineId(AmethystPrismBeamEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_HIT_SURFACE =
		SynchedEntityData.defineId(AmethystPrismBeamEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_AGE =
		SynchedEntityData.defineId(AmethystPrismBeamEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_CHARGE_TICKS =
		SynchedEntityData.defineId(AmethystPrismBeamEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_FIRE_TICKS =
		SynchedEntityData.defineId(AmethystPrismBeamEntity.class, EntityDataSerializers.INT);

	public static final double MAX_BEAM_RANGE       = 30.0;
	public static final int DEFAULT_CHARGE_TICKS    = 19;    // 0.95s charge
	public static final int DEFAULT_FIRE_TICKS      = 44;    // 2.20s active tracking beam (0.95s -> 3.15s)
	public static final float CHARGE_YAW_TURN_RATE  = 6.0f;  // deg/tick rapid charge lock-on
	public static final float CHARGE_PITCH_TURN_RATE = 4.5f; // deg/tick charge vertical lock
	public static final float FIRE_YAW_TURN_RATE    = 3.1f;  // deg/tick (~62 deg/s) tense dodgeable tracking
	public static final float FIRE_PITCH_TURN_RATE  = 1.8f;  // deg/tick smooth vertical tracking
	public static final double BEAM_HIT_RADIUS      = 0.95;  // cylindrical hitbox radius (blocks)
	private static final float TICK_DAMAGE          = 5.0f;
	private static final int DAMAGE_INTERVAL_TICKS  = 4;     // 0.20s per damage pulse

	private static final BlockParticleOption AMETHYST_PARTICLE =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AMETHYST_BLOCK.defaultBlockState());
	private static final BlockParticleOption BASALT_PARTICLE =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BASALT.defaultBlockState());

	// Server tracking state
	@Nullable
	private UUID ownerUuid;
	@Nullable
	private AmethystArchonEntity cachedOwner;
	private float beamYaw;
	private float beamPitch;
	private int chargeTicks = DEFAULT_CHARGE_TICKS;
	private int fireTicks = DEFAULT_FIRE_TICKS;
	private int ageTicks = 0;
	private final Map<UUID, Integer> lastVictimHitTick = new HashMap<>();

	// Client 60+ FPS smooth interpolation state (no client-class imports!)
	private boolean clientInterpInit = false;
	private float prevBeamYaw;
	private float currBeamYaw;
	private float prevBeamPitch;
	private float currBeamPitch;
	private float prevBeamLength;
	private float currBeamLength;
	private Vec3 prevOrigin = Vec3.ZERO;
	private Vec3 currOrigin = Vec3.ZERO;

	public AmethystPrismBeamEntity(EntityType<? extends AmethystPrismBeamEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.noCulling = true;
	}

	public static AmethystPrismBeamEntity spawnTracking(
		ServerLevel sl,
		AmethystArchonEntity owner,
		float initYawDeg,
		float initPitchDeg,
		int chargeTicks,
		int fireTicks
	) {
		AmethystPrismBeamEntity beam = new AmethystPrismBeamEntity(ModEntities.AMETHYST_PRISM_BEAM, sl);
		beam.ownerUuid = owner.getUUID();
		beam.cachedOwner = owner;
		beam.beamYaw = initYawDeg;
		beam.beamPitch = Mth.clamp(initPitchDeg, -42.0f, 48.0f);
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

		Vec3 origin = computeWallSafeMuzzle(sl, owner, beam.beamYaw);
		beam.setPos(origin.x, origin.y, origin.z);
		beam.syncOrigin(origin);
		owner.forceSyncPrismBeamAim(beam.beamYaw, beam.beamPitch);

		sl.addFreshEntity(beam);
		return beam;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_BEAM_YAW, 0.0f);
		builder.define(DATA_BEAM_PITCH, 6.0f);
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

	// =========================================================================
	// SYNCHED ACCESSORS & 60+ FPS CLIENT INTERPOLATION
	// =========================================================================
	public float getBeamYaw() {
		return this.entityData.get(DATA_BEAM_YAW);
	}

	public float getBeamPitch() {
		return this.entityData.get(DATA_BEAM_PITCH);
	}

	public float getBeamLength() {
		return this.entityData.get(DATA_BEAM_LENGTH);
	}

	public Vec3 getSyncedOrigin() {
		return new Vec3(
			this.entityData.get(DATA_ORIGIN_X),
			this.entityData.get(DATA_ORIGIN_Y),
			this.entityData.get(DATA_ORIGIN_Z)
		);
	}

	public boolean isFiring() {
		return this.entityData.get(DATA_FIRING);
	}

	public boolean hasHitSurface() {
		return this.entityData.get(DATA_HIT_SURFACE);
	}

	public int getBeamAge() {
		return this.entityData.get(DATA_AGE);
	}

	public int getChargeTicks() {
		return Math.max(1, this.entityData.get(DATA_CHARGE_TICKS));
	}

	public int getFireTicks() {
		return Math.max(1, this.entityData.get(DATA_FIRE_TICKS));
	}

	public float getLerpedBeamYaw(float partialTick) {
		if (!this.clientInterpInit) {
			return getBeamYaw();
		}
		return Mth.rotLerp(partialTick, this.prevBeamYaw, this.currBeamYaw);
	}

	public float getLerpedBeamPitch(float partialTick) {
		if (!this.clientInterpInit) {
			return getBeamPitch();
		}
		return Mth.lerp(partialTick, this.prevBeamPitch, this.currBeamPitch);
	}

	public float getLerpedBeamLength(float partialTick) {
		if (!this.clientInterpInit) {
			return getBeamLength();
		}
		return Mth.lerp(partialTick, this.prevBeamLength, this.currBeamLength);
	}

	public Vec3 getLerpedOrigin(float partialTick) {
		if (!this.clientInterpInit) {
			Vec3 so = getSyncedOrigin();
			return so.lengthSqr() > 1.0E-4 ? so : this.getPosition(partialTick);
		}
		return new Vec3(
			Mth.lerp(partialTick, this.prevOrigin.x, this.currOrigin.x),
			Mth.lerp(partialTick, this.prevOrigin.y, this.currOrigin.y),
			Mth.lerp(partialTick, this.prevOrigin.z, this.currOrigin.z)
		);
	}

	// =========================================================================
	// ANTI-CULLING OVERRIDES (32-BLOCK CULL BOX + 128-BLOCK RENDER DISTANCE)
	// =========================================================================
	@Override
	public AABB getBoundingBoxForCulling() {
		Vec3 o = this.position();
		return new AABB(
			o.x - 32.0, o.y - 32.0, o.z - 32.0,
			o.x + 32.0, o.y + 32.0, o.z + 32.0
		);
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 128.0 * 128.0;
	}

	@Nullable
	private AmethystArchonEntity resolveOwner(ServerLevel sl) {
		if (this.cachedOwner != null && this.cachedOwner.isAlive()) {
			return this.cachedOwner;
		}
		if (this.ownerUuid != null) {
			Entity e = sl.getEntity(this.ownerUuid);
			if (e instanceof AmethystArchonEntity boss) {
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

	/**
	 * Computes the dynamic lance-tip origin for {@code yawDeg} while clipping cleanly against
	 * any solid wall between the Boss's right shoulder and the extended lance muzzle so the beam
	 * never originates inside or on the far side of a dungeon pillar.
	 */
	private static Vec3 computeWallSafeMuzzle(ServerLevel sl, AmethystArchonEntity owner, float yawDeg) {
		Vec3 desired = owner.getPrismBeamMuzzlePos(yawDeg);
		Vec3 fwd = Vec3.directionFromRotation(0.0f, yawDeg).normalize();
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
		Vec3 shoulder = owner.position().add(0.0, 3.10, 0.0).add(right.scale(0.90));

		BlockHitResult preHit = sl.clip(new ClipContext(
			shoulder, desired, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner
		));
		if (preHit.getType() != HitResult.Type.MISS) {
			Vec3 seg = preHit.getLocation().subtract(shoulder);
			double dist = seg.length();
			if (dist > 0.35) {
				return shoulder.add(seg.scale((dist - 0.25) / dist));
			}
			return shoulder;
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
				this.prevBeamYaw = sy;
				this.currBeamYaw = sy;
				this.prevBeamPitch = sp;
				this.currBeamPitch = sp;
				this.prevBeamLength = slen;
				this.currBeamLength = slen;
				this.prevOrigin = so;
				this.currOrigin = so;
				this.clientInterpInit = true;
			} else {
				this.prevBeamYaw = this.currBeamYaw;
				this.currBeamYaw = sy;
				this.prevBeamPitch = this.currBeamPitch;
				this.currBeamPitch = sp;
				this.prevBeamLength = this.currBeamLength;
				this.currBeamLength = slen;
				this.prevOrigin = this.currOrigin;
				this.currOrigin = so;
			}
			return;
		}

		ServerLevel sl = (ServerLevel) this.level();
		AmethystArchonEntity owner = resolveOwner(sl);
		int totalTicks = this.chargeTicks + this.fireTicks;
		if (owner == null || !owner.isAlive() || owner.isDeadOrDying()
			|| owner.getActionState() != AmethystArchonEntity.ACTION_PRISM_BEAM
			|| this.ageTicks >= totalTicks) {
			this.discard();
			return;
		}

		boolean firing = this.ageTicks >= this.chargeTicks;
		LivingEntity target = owner.getTarget();

		// 1. Live tick-by-tick angular target tracking (6.0°/t charge, 3.1°/t yaw + 1.8°/t pitch fire)
		if (target != null && target.isAlive()) {
			Vec3 tgtChest = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
			double dxCenter = tgtChest.x - owner.getX();
			double dzCenter = tgtChest.z - owner.getZ();
			double distXZ = Math.sqrt(dxCenter * dxCenter + dzCenter * dzCenter);

			if (distXZ > 0.25) {
				float baseYaw = (float) (Mth.atan2(dzCenter, dxCenter) * Mth.RAD_TO_DEG) - 90.0f;
				// Exact right-hand offset parallax correction (right = 0.90b) blended smoothly above 3.5b
				// so the right-hand lance ray intersects the target's chest cleanly without close-range flip!
				float corrScale = Mth.clamp((float) ((distXZ - 3.5) / 2.0), 0.0f, 1.0f);
				float rightParallaxDeg = (float) (Math.asin(Mth.clamp(0.90 / Math.max(1.5, distXZ), 0.0, 0.30)) * Mth.RAD_TO_DEG);
				float desiredYaw = baseYaw - rightParallaxDeg * corrScale;

				float yawRate = firing ? FIRE_YAW_TURN_RATE : CHARGE_YAW_TURN_RATE;
				this.beamYaw = Mth.approachDegrees(this.beamYaw, desiredYaw, yawRate);
			}

			Vec3 approxOrigin = owner.getPrismBeamMuzzlePos(this.beamYaw);
			double horizForPitch = distXZ > 4.0
				? Math.hypot(tgtChest.x - approxOrigin.x, tgtChest.z - approxOrigin.z)
				: Math.max(2.6, distXZ);
			double dy = tgtChest.y - approxOrigin.y;
			float desiredPitch = Mth.clamp(
				(float) (Mth.atan2(-dy, Math.max(1.2, horizForPitch)) * Mth.RAD_TO_DEG),
				-42.0f, 48.0f
			);
			float pitchRate = firing ? FIRE_PITCH_TURN_RATE : CHARGE_PITCH_TURN_RATE;
			this.beamPitch = Mth.approach(this.beamPitch, desiredPitch, pitchRate);
		}

		// 2. Lock Boss rotation 100% to beamYaw & recompute dynamic lance muzzle origin every tick!
		owner.forceSyncPrismBeamAim(this.beamYaw, this.beamPitch);
		Vec3 origin = computeWallSafeMuzzle(sl, owner, this.beamYaw);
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

	private void tickChargePhase(ServerLevel sl, AmethystArchonEntity owner, Vec3 origin) {
		this.entityData.set(DATA_BEAM_LENGTH, 0.0f);
		this.entityData.set(DATA_HIT_SURFACE, false);

		float chargeFrac = Mth.clamp((float) this.ageTicks / (float) Math.max(1, this.chargeTicks), 0.0f, 1.0f);
		// Pure physical implosion telegraph: crystalline shards & sparks pulled inward into the glowing 1.4b orb!
		int count = chargeFrac > 0.6f ? 6 : 4;
		for (int i = 0; i < count; i++) {
			double a1 = sl.random.nextDouble() * Math.PI * 2.0;
			double a2 = (sl.random.nextDouble() - 0.5) * Math.PI;
			double rad = 2.8 * (1.0 - 0.55 * chargeFrac) + 0.65;
			double px = origin.x + Math.cos(a1) * Math.cos(a2) * rad;
			double py = origin.y + Math.sin(a2) * rad;
			double pz = origin.z + Math.sin(a1) * Math.cos(a2) * rad;
			Vec3 inward = origin.subtract(px, py, pz).normalize().scale(0.38);
			sl.sendParticles(ParticleTypes.END_ROD, px, py, pz, 0, inward.x, inward.y, inward.z, 1.0);
			if (i % 2 == 0) {
				sl.sendParticles(AMETHYST_PARTICLE, px, py, pz, 1, 0.06, 0.06, 0.06, 0.05);
			}
		}

		if (this.ageTicks == 5 || this.ageTicks == 10 || this.ageTicks == 14 || this.ageTicks == 17) {
			sl.playSound(null, owner.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.45f, 0.90f + 1.05f * chargeFrac);
		}
	}

	private void tickFirePhase(ServerLevel sl, AmethystArchonEntity owner, Vec3 origin) {
		int fireTick = this.ageTicks - this.chargeTicks;

		// Ignition shock on exact fire frame (0.95s = tick 19)!
		if (fireTick == 0) {
			sl.playSound(null, owner.blockPosition(), SoundEvents.BEACON_POWER_SELECT, this.getSoundSource(), 1.85f, 1.22f);
			sl.playSound(null, owner.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, this.getSoundSource(), 1.75f, 1.05f);
			sl.playSound(null, owner.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 1.15f, 1.38f);
			GauntletEffectsS2CPacket.sendToNearby(
				sl, owner.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
				origin, 0.65f, 12, 34.0f
			);
			sl.sendParticles(AMETHYST_PARTICLE, origin.x, origin.y, origin.z, 18, 0.45, 0.45, 0.45, 0.28);
			sl.sendParticles(ParticleTypes.END_ROD, origin.x, origin.y, origin.z, 14, 0.35, 0.35, 0.35, 0.25);
		}

		// Collider-only 30.0-block raycast (shoots straight through tall grass, flowers, vines & water!)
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

		// Heavy physical impact eruption at ground/wall scorch point EVERY tick (ZERO block destruction!)
		if (hitSurface) {
			sl.sendParticles(AMETHYST_PARTICLE, end.x, end.y + 0.16, end.z, 7, 0.30, 0.30, 0.30, 0.24);
			sl.sendParticles(BASALT_PARTICLE, end.x, end.y + 0.14, end.z, 6, 0.32, 0.24, 0.32, 0.22);
			sl.sendParticles(ParticleTypes.END_ROD, end.x, end.y + 0.18, end.z, 4, 0.26, 0.26, 0.26, 0.26);
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, end.x, end.y + 0.18, end.z, 4, 0.28, 0.28, 0.28, 0.30);
			if (fireTick % 2 == 0) {
				sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, end.x, end.y + 0.22, end.z, 1, 0.14, 0.12, 0.14, 0.04);
			}
			if (fireTick % 4 == 0) {
				BlockPos hitBp = BlockPos.containing(end);
				sl.playSound(null, hitBp, SoundEvents.BASALT_BREAK, this.getSoundSource(), 0.88f, 1.12f);
				sl.playSound(null, hitBp, SoundEvents.AMETHYST_BLOCK_HIT, this.getSoundSource(), 0.85f, 1.35f);
				GauntletEffectsS2CPacket.sendToNearby(
					sl, owner.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
					end, 0.28f, 5, 26.0f
				);
			}
		}

		// Muzzle crackling sparks & harmonic beam hum
		if (fireTick % 2 == 0) {
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, origin.x, origin.y, origin.z, 3, 0.32, 0.32, 0.32, 0.18);
		}
		if (fireTick % 6 == 0) {
			sl.playSound(null, owner.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, this.getSoundSource(), 1.35f, 1.32f);
		}
		if (fireTick == this.fireTicks - 1) {
			sl.playSound(null, owner.blockPosition(), SoundEvents.BEACON_DEACTIVATE, this.getSoundSource(), 1.40f, 1.25f);
		}

		// Cylindrical hitbox sweep along full beam segment (origin -> end, radius 0.95b, 5.0 dmg every 4 ticks)
		AABB rayBox = new AABB(origin, end).inflate(BEAM_HIT_RADIUS + 1.25);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, rayBox, e ->
			e.isAlive() && !e.isSpectator() && e != owner && !(e instanceof AmethystArchonEntity)
		);

		Vec3 seg = end.subtract(origin);
		double segLenSq = Math.max(1.0E-5, seg.lengthSqr());
		for (LivingEntity victim : victims) {
			Vec3 vMid = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0);
			double t = Mth.clamp(vMid.subtract(origin).dot(seg) / segLenSq, 0.0, 1.0);
			Vec3 closest = origin.add(seg.scale(t));

			// Clamp Y onto victim's vertical body span for true cylindrical intersection from feet to head!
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
					victim.setDeltaMovement(victim.getDeltaMovement().add(push.x * 0.34, 0.14, push.z * 0.34));
					victim.hurtMarked = true;
				}
				sl.sendParticles(AMETHYST_PARTICLE, vMid.x, vMid.y, vMid.z, 9, 0.28, 0.36, 0.28, 0.18);
				sl.sendParticles(ParticleTypes.END_ROD, vMid.x, vMid.y, vMid.z, 5, 0.22, 0.30, 0.22, 0.18);
				sl.playSound(null, victim.blockPosition(), SoundEvents.AMETHYST_CLUSTER_HIT, this.getSoundSource(), 1.15f, 1.45f);
			}
		}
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
	protected void readAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}
}

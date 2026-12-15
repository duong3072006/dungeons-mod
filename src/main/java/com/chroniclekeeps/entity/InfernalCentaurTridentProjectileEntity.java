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
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 3D Thrown Infernal Centaur War-Trident ({@code chroniclekeeps:infernal_centaur_trident_projectile})
 * launched by {@link com.chroniclekeeps.item.InfernalCentaurTridentItem}'s right-click skill
 * <b>Tam Xoa Phần Thiên (Infernal War-Trident Hurl)</b>.
 *
 * <ul>
 *   <li>Reuses the crisp 3D trident model &amp; selective molten {@code _glowmask.png} pointing nose-first
 *       strictly along velocity; never removes or risks losing the player's held item.</li>
 *   <li><b>Outbound Pierce ({@code <= 16.0} blocks):</b> High-speed straight piercing flight through all
 *       valid foes ({@code 13.5f} pierce + fire damage attributed to owner, {@code 4s} direct entity burn,
 *       {@code WEAKNESS I 3.0s}, deduplicated via {@code Set<UUID>}).</li>
 *   <li><b>3-Cluster Staggered Magma Spike Cascade:</b> Upon hitting max {@code 16.0b} range or a solid
 *       block (ZERO block breaking / ZERO fire placement), erupts 3 staggered
 *       {@link InfernalCentaurMagmaSpikeEntity} clusters ({@code 0.1s} = {@code 2t} apart) at the pierced
 *       enemies (or along the final 3 points before impact if thrown into terrain).</li>
 *   <li><b>Swift Homing Return:</b> Immediately curves back to the thrower dealing {@code 5.0f} slashing
 *       damage to new enemies clipped on the return path, vanishing cleanly with {@code TRIDENT_RETURN}.</li>
 * </ul>
 */
public class InfernalCentaurTridentProjectileEntity extends Entity implements GeoEntity {
	public static final double MAX_OUTBOUND_RANGE    = 16.0;
	public static final double OUTBOUND_SPEED        = 1.95; // blocks/tick (~8t to reach 16b)
	public static final double RETURN_SPEED          = 2.15; // swift homing recall
	public static final float  OUTBOUND_DAMAGE       = 13.5f;
	public static final float  RETURN_DAMAGE         = 5.0f;
	public static final float  OUTBOUND_BURN_SECONDS = 4.0f;
	public static final int    WEAKNESS_TICKS        = 60;   // 3.0s Weakness I
	public static final int    MAX_RETURN_TICKS      = 32;

	private static final EntityDataAccessor<Boolean> DATA_RETURNING =
		SynchedEntityData.defineId(InfernalCentaurTridentProjectileEntity.class, EntityDataSerializers.BOOLEAN);

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.infernal_centaur_trident.idle");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private final Set<UUID> outboundHits = new HashSet<>();
	private final Set<UUID> returnHits = new HashSet<>();
	private final List<Vec3> piercedPositions = new ArrayList<>(4);

	@Nullable
	private UUID ownerUuid;
	private Vec3 launchOrigin = Vec3.ZERO;
	private Vec3 flightDir = new Vec3(0.0, 0.0, 1.0);
	private double traveledDistance = 0.0;
	private int returnTicks = 0;
	private boolean spikesTriggered = false;

	public InfernalCentaurTridentProjectileEntity(EntityType<? extends InfernalCentaurTridentProjectileEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	public static InfernalCentaurTridentProjectileEntity launch(ServerLevel sl, Player owner) {
		InfernalCentaurTridentProjectileEntity proj = new InfernalCentaurTridentProjectileEntity(
			ModEntities.INFERNAL_CENTAUR_TRIDENT_PROJECTILE, sl
		);
		proj.ownerUuid = owner.getUUID();
		Vec3 dir = owner.getLookAngle().normalize();
		Vec3 start = owner.getEyePosition().add(dir.scale(0.65)).add(0.0, -0.10, 0.0);

		proj.launchOrigin = start;
		proj.flightDir = dir;
		proj.setPos(start.x, start.y, start.z);
		proj.setDeltaMovement(dir.scale(OUTBOUND_SPEED));
		proj.alignRotationToVector(dir);
		proj.yRotO = proj.getYRot();
		proj.xRotO = proj.getXRot();

		sl.addFreshEntity(proj);
		return proj;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_RETURNING, false);
	}

	public boolean isReturning() {
		return this.entityData.get(DATA_RETURNING);
	}

	private void alignRotationToVector(Vec3 vec) {
		double horiz = Math.hypot(vec.x, vec.z);
		float yaw = (float) (Mth.atan2(-vec.x, vec.z) * Mth.RAD_TO_DEG);
		float pitch = (float) (Mth.atan2(-vec.y, Math.max(1.0E-4, horiz)) * Mth.RAD_TO_DEG);
		this.setYRot(yaw);
		this.setXRot(pitch);
	}

	@Nullable
	private LivingEntity resolveOwner(ServerLevel sl) {
		if (this.ownerUuid == null) {
			return null;
		}
		Entity e = sl.getEntity(this.ownerUuid);
		return (e instanceof LivingEntity le && le.isAlive()) ? le : null;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide || !(this.level() instanceof ServerLevel sl)) {
			return;
		}

		LivingEntity owner = resolveOwner(sl);
		if (!this.isReturning()) {
			tickOutbound(sl, owner);
		} else {
			tickReturning(sl, owner);
		}
	}

	private void tickOutbound(ServerLevel sl, @Nullable LivingEntity owner) {
		Vec3 start = this.position();
		double remaining = Math.max(0.0, MAX_OUTBOUND_RANGE - this.traveledDistance);
		double stepDist = Math.min(OUTBOUND_SPEED, remaining);
		Vec3 targetPos = start.add(this.flightDir.scale(stepDist));

		// Check solid block collision along the flight step (ZERO block breaking, ZERO fire placement!)
		BlockHitResult blockHit = sl.clip(new ClipContext(
			start, targetPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
		));
		boolean hitSolidBlock = blockHit.getType() == HitResult.Type.BLOCK;
		Vec3 actualEnd = hitSolidBlock ? blockHit.getLocation() : targetPos;

		// Pierce EVERY valid living enemy along [start -> actualEnd]
		pierceEnemiesAlongSegment(sl, owner, start, actualEnd, true);
		spawnFlightTrail(sl, start, actualEnd, false);

		this.traveledDistance += start.distanceTo(actualEnd);
		this.setPos(actualEnd.x, actualEnd.y, actualEnd.z);
		this.alignRotationToVector(this.flightDir);

		if (hitSolidBlock || this.traveledDistance >= MAX_OUTBOUND_RANGE - 0.05) {
			if (hitSolidBlock) {
				sl.playSound(null, actualEnd.x, actualEnd.y, actualEnd.z,
					SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 0.90f, 0.85f);
			}
			triggerStaggeredMagmaSpikes(sl, owner, actualEnd);
			this.entityData.set(DATA_RETURNING, true);
			this.returnTicks = 0;
		}
	}

	private void tickReturning(ServerLevel sl, @Nullable LivingEntity owner) {
		this.returnTicks++;
		if (owner == null || !owner.isAlive() || owner.level() != sl || this.returnTicks > MAX_RETURN_TICKS) {
			this.discard();
			return;
		}

		Vec3 start = this.position();
		Vec3 handPos = owner.getEyePosition().add(0.0, -0.25, 0.0);
		Vec3 toOwner = handPos.subtract(start);
		double dist = toOwner.length();

		if (dist <= 1.55) {
			sl.playSound(null, owner.getX(), owner.getEyeY(), owner.getZ(),
				SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 0.95f, 1.00f);
			sl.sendParticles(ParticleTypes.FLAME, handPos.x, handPos.y, handPos.z, 6, 0.20, 0.20, 0.20, 0.04);
			this.discard();
			return;
		}

		Vec3 dir = toOwner.scale(1.0 / dist);
		Vec3 nextPos = start.add(dir.scale(Math.min(RETURN_SPEED, dist)));

		// Return pass grazes any new enemy on the way back for 5.0f sweeping cut damage!
		pierceEnemiesAlongSegment(sl, owner, start, nextPos, false);
		spawnFlightTrail(sl, start, nextPos, true);

		this.setPos(nextPos.x, nextPos.y, nextPos.z);
		this.setDeltaMovement(dir.scale(RETURN_SPEED));
		this.alignRotationToVector(dir);
	}

	private void pierceEnemiesAlongSegment(
		ServerLevel sl,
		@Nullable LivingEntity owner,
		Vec3 from,
		Vec3 to,
		boolean outbound
	) {
		AABB sweepBox = new AABB(from, to).inflate(1.15);
		List<LivingEntity> candidates = sl.getEntitiesOfClass(LivingEntity.class, sweepBox, e -> isValidEnemy(e, owner));
		if (candidates.isEmpty()) {
			return;
		}

		Set<UUID> hitSet = outbound ? this.outboundHits : this.returnHits;
		for (LivingEntity victim : candidates) {
			UUID vid = victim.getUUID();
			if (hitSet.contains(vid)) {
				continue;
			}
			// On return trip, only graze new targets not already impaled on outbound (or allow clean return slice)
			if (!outbound && this.outboundHits.contains(vid)) {
				continue;
			}
			AABB inflatedTarget = victim.getBoundingBox().inflate(0.68);
			if (!inflatedTarget.contains(from) && !inflatedTarget.contains(to) && inflatedTarget.clip(from, to).isEmpty()) {
				continue;
			}

			hitSet.add(vid);
			int prevInvuln = victim.invulnerableTime;
			victim.invulnerableTime = 0;

			var dmgSrc = owner != null
				? sl.damageSources().trident(this, owner)
				: sl.damageSources().magic();
			float dmg = outbound ? OUTBOUND_DAMAGE : RETURN_DAMAGE;
			boolean dealt = victim.hurt(dmgSrc, dmg);
			victim.invulnerableTime = Math.max(victim.invulnerableTime, Math.min(prevInvuln, 3));

			if (dealt) {
				if (outbound) {
					victim.igniteForSeconds(OUTBOUND_BURN_SECONDS);
					victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, WEAKNESS_TICKS, 0, false, true, true));
					this.piercedPositions.add(victim.position());
				}
				Vec3 vc = victim.position().add(0.0, victim.getBbHeight() * 0.55, 0.0);
				sl.sendParticles(ParticleTypes.FLAME, vc.x, vc.y, vc.z, outbound ? 10 : 6, 0.30, 0.28, 0.30, 0.08);
				sl.sendParticles(ParticleTypes.LAVA, vc.x, vc.y, vc.z, outbound ? 5 : 2, 0.24, 0.22, 0.24, 0.05);
				sl.playSound(null, vc.x, vc.y, vc.z,
					SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.90f, outbound ? 0.88f : 1.18f);
			}
		}
	}

	/**
	 * Erupts 3 staggered 3D {@link InfernalCentaurMagmaSpikeEntity} clusters ({@code 0.1s} = {@code 2t} apart)
	 * at the pierced enemies' locations, or along the final 3 points leading into the impact point when thrown
	 * into terrain/ground.
	 */
	private void triggerStaggeredMagmaSpikes(ServerLevel sl, @Nullable LivingEntity owner, Vec3 endPos) {
		if (this.spikesTriggered) {
			return;
		}
		this.spikesTriggered = true;

		List<Vec3> spikeSpots = new ArrayList<>(3);
		if (!this.piercedPositions.isEmpty()) {
			for (int i = 0; i < Math.min(3, this.piercedPositions.size()); i++) {
				spikeSpots.add(this.piercedPositions.get(i));
			}
			// If fewer than 3 distinct enemies were pierced, complete the 3-cluster cascade smoothly along the impact line
			Vec3 anchor = spikeSpots.get(spikeSpots.size() - 1);
			Vec3 flatDir = new Vec3(this.flightDir.x, 0.0, this.flightDir.z);
			if (flatDir.lengthSqr() < 1.0E-4) {
				flatDir = new Vec3(1.0, 0.0, 0.0);
			} else {
				flatDir = flatDir.normalize();
			}
			Vec3 sideDir = new Vec3(-flatDir.z, 0.0, flatDir.x);
			int fillIdx = 0;
			while (spikeSpots.size() < 3) {
				double side = (fillIdx == 0) ? 1.55 : -1.55;
				double fwd = (fillIdx == 0) ? 1.15 : -0.95;
				spikeSpots.add(anchor.add(flatDir.scale(fwd)).add(sideDir.scale(side)));
				fillIdx++;
			}
		} else {
			// Terrain / miss fallback: 3 staggered clusters along the final 3 points before the impact point
			double dist = Math.max(1.2, this.launchOrigin.distanceTo(endPos));
			double[] backOffsets = { Math.min(4.2, dist * 0.50), Math.min(2.1, dist * 0.25), 0.35 };
			for (double back : backOffsets) {
				spikeSpots.add(endPos.subtract(this.flightDir.scale(back)));
			}
		}

		float[] scales = { 0.96f, 1.08f, 1.18f };
		for (int i = 0; i < 3; i++) {
			InfernalCentaurMagmaSpikeEntity.spawnCluster(sl, owner, spikeSpots.get(i), i * 2, scales[i]);
		}
	}

	private static void spawnFlightTrail(ServerLevel sl, Vec3 from, Vec3 to, boolean returning) {
		int samples = returning ? 3 : 5;
		for (int i = 0; i <= samples; i++) {
			double t = i / (double) samples;
			double px = Mth.lerp(t, from.x, to.x);
			double py = Mth.lerp(t, from.y, to.y);
			double pz = Mth.lerp(t, from.z, to.z);
			sl.sendParticles(ParticleTypes.FLAME, px, py, pz, 1, 0.08, 0.08, 0.08, 0.02);
			if ((i & 1) == 0) {
				sl.sendParticles(ParticleTypes.SMOKE, px, py, pz, 1, 0.06, 0.06, 0.06, 0.01);
			}
			if (!returning && i == samples) {
				sl.sendParticles(ParticleTypes.LAVA, px, py, pz, 1, 0.10, 0.10, 0.10, 0.03);
			}
		}
	}

	private static boolean isValidEnemy(LivingEntity target, @Nullable LivingEntity owner) {
		if (!target.isAlive() || target == owner || target instanceof ArmorStand) {
			return false;
		}
		if (target instanceof Player p && (p.isCreative() || p.isSpectator())) {
			return false;
		}
		if (owner != null) {
			if (owner.isAlliedTo(target)) {
				return false;
			}
			if (target instanceof OwnableEntity ownable && owner.getUUID().equals(ownable.getOwnerUUID())) {
				return false;
			}
			if (target instanceof CryptMawSoulHoundEntity) {
				return false;
			}
		}
		return true;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "flight_idle_controller", 0, state -> state.setAndContinue(ANIM_IDLE)));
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
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean fireImmune() {
		return true;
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


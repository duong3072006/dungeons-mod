package com.chroniclekeeps.entity;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.GildedVenomLanceItem;
import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import com.chroniclekeeps.registry.ModEntities;
import com.chroniclekeeps.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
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

import java.util.Optional;
import java.util.Set;

/**
 * 3D Thrown GeckoLib Projectile Entity for {@link GildedVenomLanceItem}
 * ({@code chroniclekeeps:gilded_venom_lance_projectile}) — powers {@code Độc Nha Câu Hồn}
 * ({@code Venom-Fang Grapple}).
 *
 * <ul>
 *   <li><b>States (SynchedEntityData):</b> {@code 0 = FLYING}, {@code 1 = IMPALED_ENTITY},
 *       {@code 2 = STUCK_BLOCK}, {@code 3 = RETURNING}.</li>
 *   <li><b>Visible Flight &amp; Return:</b> Spawns offset cleanly from the thrower's hand
 *       ({@code +0.28} right, {@code -0.15} down, {@code +0.90} forward), flies at {@code 1.85} b/t
 *       ({@code gravity = 0.02}), embeds cleanly tip-first into walls ({@code 8} ticks) or mobs ({@code 10} ticks),
 *       and reels visibly back to hand at {@code 1.75} b/t while clearing {@code is_thrown} on return/removal.</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaks/placements, ZERO floor circles.</li>
 * </ul>
 */
public class GildedVenomLanceEntity extends AbstractArrow implements GeoEntity {
	public static final int STATE_FLYING         = 0;
	public static final int STATE_IMPALED_ENTITY = 1;
	public static final int STATE_STUCK_BLOCK    = 2;
	public static final int STATE_RETURNING      = 3;

	public static final double LAUNCH_SPEED            = 1.85;
	public static final double FLIGHT_GRAVITY          = 0.02;
	public static final double MAX_FLIGHT_RANGE        = 22.0;
	public static final double TETHER_BREAK_RANGE      = 28.0;
	public static final double RETURN_SPEED            = 1.75;
	public static final int STUCK_BLOCK_TICKS          = 8;
	public static final int IMPALE_TETHER_TICKS        = 10;
	public static final int BOSS_ZIP_MAX_TICKS         = 8;
	public static final int BOSS_FALL_IMMUNITY_TICKS   = 25;
	public static final double BOSS_IMPACT_DIST        = 3.2;
	public static final int MAX_LIFETIME_TICKS         = 70;

	private static final float IMPALE_DAMAGE           = 6.0f;
	private static final float MOB_YANK_DAMAGE         = 8.0f;
	private static final float BOSS_RIP_DAMAGE         = 11.5f;
	private static final float BOSS_POISON_BONUS       = 4.0f;
	private static final float BOSS_RIP_HEAL           = 3.0f;

	private static final Set<String> NON_BOSS_MOD_ENTITIES = Set.of(
		"crypt_skeleton_soldier",
		"soulfire_skeleton_archer",
		"frost_cub",
		"hollow_stag_clone"
	);

	private static final EntityDataAccessor<Integer> DATA_STATE =
		SynchedEntityData.defineId(GildedVenomLanceEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_OWNER_ID =
		SynchedEntityData.defineId(GildedVenomLanceEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_TARGET_ID =
		SynchedEntityData.defineId(GildedVenomLanceEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_MAIN_HAND =
		SynchedEntityData.defineId(GildedVenomLanceEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Float> DATA_LOCKED_YAW =
		SynchedEntityData.defineId(GildedVenomLanceEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_LOCKED_PITCH =
		SynchedEntityData.defineId(GildedVenomLanceEntity.class, EntityDataSerializers.FLOAT);

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.gilded_venom_lance.idle");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	private Vec3 launchOrigin = Vec3.ZERO;
	private Vec3 impaleLocalOffset = Vec3.ZERO;
	private int lifeTicks = 0;
	private int stateTicks = 0;
	private boolean bossZipping = false;
	private int bossZipTicks = 0;
	private boolean clearedOwnerStack = false;

	public GildedVenomLanceEntity(EntityType<? extends GildedVenomLanceEntity> entityType, Level level) {
		super(entityType, level);
		this.pickup = Pickup.DISALLOWED;
		this.setNoGravity(true);
		this.noPhysics = true;
	}

	public GildedVenomLanceEntity(Level level, Player owner, InteractionHand hand) {
		this(ModEntities.GILDED_VENOM_LANCE_PROJECTILE, level);
		this.setOwner(owner);
		boolean isMain = (hand == InteractionHand.MAIN_HAND);
		this.pickup = Pickup.DISALLOWED;
		this.entityData.set(DATA_OWNER_ID, owner.getId());
		this.entityData.set(DATA_STATE, STATE_FLYING);
		this.entityData.set(DATA_TARGET_ID, -1);
		this.entityData.set(DATA_MAIN_HAND, isMain);

		Vec3 lookDir = owner.getLookAngle().normalize();
		Vec3 flatRight = new Vec3(-lookDir.z, 0.0, lookDir.x);
		if (flatRight.lengthSqr() > 1.0E-4) {
			flatRight = flatRight.normalize();
		} else {
			flatRight = new Vec3(1.0, 0.0, 0.0);
		}
		double side = isMain ? 0.28 : -0.28;

		// Spawn offset naturally out of the right/left hand: +0.28 right, -0.15 down, +0.90 forward
		Vec3 spawnPos = owner.getEyePosition()
			.add(flatRight.scale(side))
			.add(0.0, -0.15, 0.0)
			.add(lookDir.scale(0.90));
		this.launchOrigin = spawnPos;
		this.setPos(spawnPos.x, spawnPos.y, spawnPos.z);

		// Aim slightly converging from hand spawn toward the crosshair line 16 blocks out
		Vec3 aimPoint = owner.getEyePosition().add(lookDir.scale(16.0));
		Vec3 fireDir = aimPoint.subtract(spawnPos).normalize();

		Vec3 velocity = fireDir.scale(LAUNCH_SPEED);
		this.setDeltaMovement(velocity);
		syncOrientationFromDirection(fireDir);
		this.yRotO = this.getYRot();
		this.xRotO = this.getXRot();
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_STATE, STATE_FLYING);
		builder.define(DATA_OWNER_ID, -1);
		builder.define(DATA_TARGET_ID, -1);
		builder.define(DATA_MAIN_HAND, true);
		builder.define(DATA_LOCKED_YAW, Float.NaN);
		builder.define(DATA_LOCKED_PITCH, Float.NaN);
	}

	@Override
	public void recreateFromPacket(ClientboundAddEntityPacket packet) {
		super.recreateFromPacket(packet);
		// Ensure tick-0 orientation on client matches exact flight direction before SynchedEntityData arrives!
		Vec3 vel = this.getDeltaMovement();
		if (vel.lengthSqr() > 1.0E-5) {
			syncOrientationFromDirection(vel);
		}
		this.yRotO = this.getYRot();
		this.xRotO = this.getXRot();
	}

	public int getLanceState() {
		return this.entityData.get(DATA_STATE);
	}

	public int getOwnerEntityId() {
		return this.entityData.get(DATA_OWNER_ID);
	}

	public int getTargetEntityId() {
		return this.entityData.get(DATA_TARGET_ID);
	}

	public boolean isMainHandThrow() {
		return this.entityData.get(DATA_MAIN_HAND);
	}

	public float getLockedYaw() {
		float v = this.entityData.get(DATA_LOCKED_YAW);
		return Float.isNaN(v) ? this.getYRot() : v;
	}

	public float getLockedPitch() {
		float v = this.entityData.get(DATA_LOCKED_PITCH);
		return Float.isNaN(v) ? this.getXRot() : v;
	}

	@Nullable
	public Player getOwnerPlayer() {
		Entity owner = this.getOwner();
		if (owner instanceof Player p) {
			return p;
		}
		int oid = this.getOwnerEntityId();
		if (oid >= 0) {
			Entity byId = this.level().getEntity(oid);
			if (byId instanceof Player p) {
				return p;
			}
		}
		return null;
	}

	@Nullable
	public LivingEntity getImpaledTarget() {
		int tid = this.getTargetEntityId();
		if (tid >= 0) {
			Entity e = this.level().getEntity(tid);
			if (e instanceof LivingEntity le) {
				return le;
			}
		}
		return null;
	}

	/**
	 * Computes exact Minecraft yaw/pitch so local {@code +Y} (the golden spear apex)
	 * aligns 100% along {@code dir} under {@code Ry(-yaw) * Rx(pitch + 90)}.
	 */
	private void syncOrientationFromDirection(Vec3 dir) {
		if (dir.lengthSqr() < 1.0E-6) {
			return;
		}
		Vec3 n = dir.normalize();
		double horiz = Math.hypot(n.x, n.z);
		float yaw = (float) (Mth.atan2(-n.x, n.z) * Mth.RAD_TO_DEG);
		float pitch = (float) (Mth.atan2(-n.y, horiz) * Mth.RAD_TO_DEG);
		this.setYRot(yaw);
		this.setXRot(pitch);
		if (!this.level().isClientSide) {
			this.entityData.set(DATA_LOCKED_YAW, yaw);
			this.entityData.set(DATA_LOCKED_PITCH, pitch);
		}
	}

	@Override
	public void tick() {
		this.baseTick();
		this.lifeTicks++;

		if (this.level().isClientSide) {
			tickClient();
			return;
		}

		// Strict server fail-safe cleanup (max 70 ticks or missing/dead/cross-dimension owner)
		Player owner = getOwnerPlayer();
		if (this.lifeTicks > MAX_LIFETIME_TICKS
			|| owner == null
			|| !owner.isAlive()
			|| owner.level() != this.level()
		) {
			clearOwnerStackIfNeeded(false);
			this.discard();
			return;
		}

		ServerLevel sl = (ServerLevel) this.level();
		switch (getLanceState()) {
			case STATE_FLYING -> tickFlyingServer(sl, owner);
			case STATE_STUCK_BLOCK -> tickStuckBlockServer(sl, owner);
			case STATE_IMPALED_ENTITY -> tickImpaledEntityServer(sl, owner);
			case STATE_RETURNING -> tickReturningServer(sl, owner);
			default -> {
				clearOwnerStackIfNeeded(false);
				this.discard();
			}
		}
	}

	private void tickClient() {
		int state = getLanceState();
		this.xo = this.getX();
		this.yo = this.getY();
		this.zo = this.getZ();
		this.yRotO = this.getYRot();
		this.xRotO = this.getXRot();

		float syncedYaw = getLockedYaw();
		float syncedPitch = getLockedPitch();
		this.setYRot(syncedYaw);
		this.setXRot(syncedPitch);

		if (state == STATE_FLYING) {
			Vec3 vel = this.getDeltaMovement();
			this.setPos(this.getX() + vel.x, this.getY() + vel.y, this.getZ() + vel.z);
			if (this.lifeTicks % 2 == 0) {
				Vec3 fwd = Vec3.directionFromRotation(syncedPitch, syncedYaw);
				Vec3 tail = this.position().subtract(fwd.scale(1.45));
				this.level().addParticle(ParticleTypes.CRIT, tail.x, tail.y, tail.z, 0.0, 0.0, 0.0);
			}
		} else if (state == STATE_RETURNING) {
			Vec3 vel = this.getDeltaMovement();
			this.setPos(this.getX() + vel.x, this.getY() + vel.y, this.getZ() + vel.z);
		} else if (state == STATE_IMPALED_ENTITY) {
			LivingEntity target = getImpaledTarget();
			if (target != null && target.isAlive()) {
				Vec3 c = target.position().add(0.0, target.getBbHeight() * 0.52, 0.0);
				this.setPos(c.x, c.y, c.z);
			}
		}
	}

	private void tickFlyingServer(ServerLevel sl, Player owner) {
		Vec3 curPos = this.position();
		Vec3 vel = this.getDeltaMovement();
		if (vel.lengthSqr() < 1.0E-5) {
			enterStuckBlock(sl, owner, curPos);
			return;
		}

		// Light gravity (0.02) at visible 1.85 b/t speed so player clearly watches the 3D spear fly!
		vel = new Vec3(vel.x, vel.y - FLIGHT_GRAVITY, vel.z);
		this.setDeltaMovement(vel);
		syncOrientationFromDirection(vel);

		Vec3 nextPos = curPos.add(vel);

		// 1. Solid block collision (ZERO block destruction or placement)
		BlockHitResult blockHit = sl.clip(new ClipContext(
			curPos, nextPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
		));
		Vec3 effectiveEnd = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : nextPos;
		double maxDistSq = curPos.distanceToSqr(effectiveEnd);

		// 2. First LivingEntity hit along [curPos .. effectiveEnd]
		LivingEntity victim = null;
		Vec3 victimHitPos = effectiveEnd;
		double bestDistSq = maxDistSq;
		AABB sweep = new AABB(curPos, effectiveEnd).inflate(0.85);

		for (LivingEntity cand : sl.getEntitiesOfClass(LivingEntity.class, sweep, e ->
			e.isAlive()
				&& !e.isSpectator()
				&& !e.getUUID().equals(owner.getUUID())
				&& !e.isAlliedTo(owner)
		)) {
			AABB box = cand.getBoundingBox().inflate(0.42);
			Optional<Vec3> clip = box.clip(curPos, effectiveEnd);
			Vec3 hitLoc = box.contains(curPos) ? curPos : clip.orElse(null);
			if (hitLoc != null) {
				double dSq = curPos.distanceToSqr(hitLoc);
				if (dSq < bestDistSq) {
					bestDistSq = dSq;
					victim = cand;
					victimHitPos = hitLoc;
				}
			}
		}

		if (victim != null) {
			enterImpaledEntity(sl, owner, victim, victimHitPos);
			return;
		}

		if (blockHit.getType() != HitResult.Type.MISS) {
			enterStuckBlock(sl, owner, effectiveEnd);
			return;
		}

		// Minimal sparse wind CRIT spark behind tail (ZERO flame/lava spam)
		if (this.lifeTicks % 2 == 0) {
			Vec3 tail = curPos.subtract(vel.normalize().scale(1.2));
			sl.sendParticles(ParticleTypes.CRIT, tail.x, tail.y, tail.z, 1, 0.03, 0.03, 0.03, 0.01);
		}

		this.setPos(nextPos.x, nextPos.y, nextPos.z);

		if (nextPos.distanceToSqr(this.launchOrigin) >= MAX_FLIGHT_RANGE * MAX_FLIGHT_RANGE) {
			enterStuckBlock(sl, owner, nextPos);
		}
	}

	private void enterStuckBlock(ServerLevel sl, Player owner, Vec3 hitPos) {
		this.setPos(hitPos.x, hitPos.y, hitPos.z);
		this.setDeltaMovement(Vec3.ZERO);
		this.entityData.set(DATA_STATE, STATE_STUCK_BLOCK);
		this.stateTicks = 0;

		sl.playSound(null, hitPos.x, hitPos.y, hitPos.z,
			SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 1.10f, 0.95f);
		sl.sendParticles(ParticleTypes.CRIT, hitPos.x, hitPos.y, hitPos.z, 6, 0.16, 0.16, 0.16, 0.10);

		// 50% cooldown refund (3.5s) on miss!
		owner.getCooldowns().addCooldown(ModItems.GILDED_VENOM_LANCE, GildedVenomLanceItem.MISS_COOLDOWN_TICKS);
	}

	private void enterImpaledEntity(ServerLevel sl, Player owner, LivingEntity victim, Vec3 hitPos) {
		Vec3 center = victim.position().add(0.0, victim.getBbHeight() * 0.52, 0.0);
		this.impaleLocalOffset = center.subtract(victim.position());
		this.setPos(center.x, center.y, center.z);
		this.setDeltaMovement(Vec3.ZERO);
		this.entityData.set(DATA_STATE, STATE_IMPALED_ENTITY);
		this.entityData.set(DATA_TARGET_ID, victim.getId());
		this.stateTicks = 0;

		// Impale damage: 6.0f armor-piercing + POISON II (4s) + SLOWNESS III (1.5s)
		DamageSource impaleSource = sl.damageSources().indirectMagic(owner, owner);
		victim.hurt(impaleSource, IMPALE_DAMAGE);
		victim.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 1));             // Poison II (4s)
		victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2));  // Slowness III (1.5s)

		sl.playSound(null, center.x, center.y, center.z,
			SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 1.20f, 0.85f);
		sl.playSound(null, center.x, center.y, center.z,
			SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.15f, 1.20f);
		sl.sendParticles(ParticleTypes.CRIT, hitPos.x, hitPos.y, hitPos.z, 8, 0.24, 0.24, 0.24, 0.12);
		sl.sendParticles(ParticleTypes.WAX_ON, hitPos.x, hitPos.y, hitPos.z, 6, 0.22, 0.22, 0.22, 0.04);

		if (!victim.isAlive()) {
			startReturning();
		}
	}

	private void tickStuckBlockServer(ServerLevel sl, Player owner) {
		this.stateTicks++;
		if (this.stateTicks >= STUCK_BLOCK_TICKS) {
			startReturning();
		}
	}

	private void tickImpaledEntityServer(ServerLevel sl, Player owner) {
		LivingEntity target = getImpaledTarget();
		if (target == null || !target.isAlive() || target.isRemoved() || target.level() != sl) {
			startReturning();
			return;
		}
		if (owner.distanceToSqr(target) > TETHER_BREAK_RANGE * TETHER_BREAK_RANGE) {
			startReturning();
			return;
		}

		// Pin the 3D lance tightly to the moving target's torso!
		Vec3 pinPos = target.position().add(this.impaleLocalOffset);
		this.setPos(pinPos.x, pinPos.y, pinPos.z);

		if (!this.bossZipping) {
			this.stateTicks++;
			if (this.stateTicks == 5) {
				sl.playSound(null, pinPos.x, pinPos.y, pinPos.z,
					SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 0.65f, 1.45f);
			}
			if (this.stateTicks >= IMPALE_TETHER_TICKS) {
				if (isBossOrHeavyTarget(target)) {
					this.bossZipping = true;
					this.bossZipTicks = 0;
					launchPlayerToBoss(sl, owner, target);
				} else {
					executeRegularMobYank(sl, owner, target);
					startReturning();
				}
			}
		} else {
			this.bossZipTicks++;
			owner.fallDistance = 0.0f;
			Vec3 playerCenter = owner.position().add(0.0, owner.getBbHeight() * 0.5, 0.0);
			double surfaceDist = distancePointToAABB(playerCenter, target.getBoundingBox());

			if (surfaceDist <= BOSS_IMPACT_DIST || this.bossZipTicks >= BOSS_ZIP_MAX_TICKS) {
				executeBossRipStrike(sl, owner, target);
				clearOwnerStackIfNeeded(true);
				this.discard();
			} else if (this.bossZipTicks <= 5) {
				Vec3 toBoss = pinPos.subtract(playerCenter);
				double dist = toBoss.length();
				if (dist > 0.25) {
					Vec3 dir = toBoss.scale(1.0 / dist);
					double speed = Mth.clamp(dist * 0.28, 0.95, 1.95);
					double vy = Mth.clamp(dir.y * speed + 0.14, 0.08, 0.62);
					owner.setDeltaMovement(dir.x * speed, vy, dir.z * speed);
					owner.hurtMarked = true;
				}
			}
		}
	}

	private void executeRegularMobYank(ServerLevel sl, Player owner, LivingEntity target) {
		Vec3 flatFwd = computeHorizontalLook(owner);
		Vec3 dest = owner.position().add(flatFwd.scale(2.0));
		Vec3 delta = dest.subtract(target.position());

		double hDist = Math.hypot(delta.x, delta.z);
		double pullSpeed = Mth.clamp(hDist * 0.23, 0.55, 1.85);
		double vx = hDist > 0.05 ? (delta.x / hDist) * pullSpeed : 0.0;
		double vz = hDist > 0.05 ? (delta.z / hDist) * pullSpeed : 0.0;

		target.setDeltaMovement(vx, 0.35, vz);
		target.hurtMarked = true;

		DamageSource ripSource = sl.damageSources().indirectMagic(owner, owner);
		target.invulnerableTime = 0;
		target.hurt(ripSource, MOB_YANK_DAMAGE);
		target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1)); // Weakness II (3s)

		Vec3 c = target.position().add(0.0, target.getBbHeight() * 0.52, 0.0);
		sl.playSound(null, c.x, c.y, c.z,
			SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.PLAYERS, 1.20f, 0.60f);
		sl.playSound(null, c.x, c.y, c.z,
			SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.15f, 0.80f);

		sl.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 12, 0.34, 0.36, 0.34, 0.15);
		sl.sendParticles(ParticleTypes.WAX_ON, c.x, c.y, c.z, 10, 0.32, 0.34, 0.32, 0.06);
	}

	private void launchPlayerToBoss(ServerLevel sl, Player owner, LivingEntity target) {
		Vec3 playerCenter = owner.position().add(0.0, owner.getBbHeight() * 0.5, 0.0);
		Vec3 bossCenter = target.position().add(0.0, target.getBbHeight() * 0.52, 0.0);
		Vec3 toBoss = bossCenter.subtract(playerCenter);
		double dist = toBoss.length();

		GildedVenomLanceItem.grantFallImmunity(owner.getUUID(), BOSS_FALL_IMMUNITY_TICKS);
		owner.fallDistance = 0.0f;

		if (dist > 0.25) {
			Vec3 dir = toBoss.scale(1.0 / dist);
			double speed = Mth.clamp(dist * 0.26, 1.00, 2.05);
			double vy = Mth.clamp(dir.y * speed + 0.26, 0.18, 0.72);
			owner.setDeltaMovement(dir.x * speed, vy, dir.z * speed);
			owner.hurtMarked = true;
		}

		sl.playSound(null, owner.getX(), owner.getY() + 0.8, owner.getZ(),
			SoundEvents.TRIDENT_RIPTIDE_3.value(), SoundSource.PLAYERS, 1.15f, 1.10f);
	}

	private void executeBossRipStrike(ServerLevel sl, Player owner, LivingEntity target) {
		owner.fallDistance = 0.0f;
		Vec3 vel = owner.getDeltaMovement();
		owner.setDeltaMovement(vel.x * 0.22, Math.min(vel.y, 0.14), vel.z * 0.22);
		owner.hurtMarked = true;

		boolean poisoned = target.hasEffect(MobEffects.POISON);
		DamageSource ripSource = sl.damageSources().indirectMagic(owner, owner);

		target.invulnerableTime = 0;
		target.hurt(ripSource, BOSS_RIP_DAMAGE);
		if (poisoned && target.isAlive()) {
			target.invulnerableTime = 0;
			target.hurt(ripSource, BOSS_POISON_BONUS);
		}

		owner.heal(BOSS_RIP_HEAL);

		Vec3 c = target.position().add(0.0, target.getBbHeight() * 0.52, 0.0);
		sl.playSound(null, c.x, c.y, c.z,
			SoundEvents.TRIDENT_RIPTIDE_3.value(), SoundSource.PLAYERS, 1.05f, 1.10f);
		sl.playSound(null, c.x, c.y, c.z,
			SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.25f, 0.75f);

		if (owner instanceof ServerPlayer sp) {
			GauntletEffectsS2CPacket.sendToNearby(
				sl, sp.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
				c, 0.34f, 6, 16.0f
			);
		}

		sl.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 16, 0.42, 0.42, 0.42, 0.18);
		sl.sendParticles(ParticleTypes.WAX_ON, c.x, c.y, c.z, 14, 0.40, 0.40, 0.40, 0.08);
	}

	private void startReturning() {
		this.entityData.set(DATA_STATE, STATE_RETURNING);
		this.entityData.set(DATA_TARGET_ID, -1);
		this.stateTicks = 0;
		this.bossZipping = false;
	}

	private void tickReturningServer(ServerLevel sl, Player owner) {
		this.stateTicks++;
		Vec3 handPos = getOwnerHandAnchor(owner);
		Vec3 toHand = handPos.subtract(this.position());
		double dist = toHand.length();

		// Smooth visible return speed (1.75 b/t) until lance reaches owner's hand!
		if (dist <= 1.55 || this.stateTicks >= 22) {
			clearOwnerStackIfNeeded(true);
			this.discard();
			return;
		}

		Vec3 dir = toHand.scale(1.0 / dist);
		Vec3 step = dir.scale(Math.min(dist, RETURN_SPEED));
		this.setDeltaMovement(step);
		this.setPos(this.getX() + step.x, this.getY() + step.y, this.getZ() + step.z);
		// Keep spearhead pointing forward away from hand while the chain reels it back by the pommel!
		syncOrientationFromDirection(dir.scale(-1.0));
	}

	private void clearOwnerStackIfNeeded(boolean playReturnSound) {
		if (this.clearedOwnerStack || this.level().isClientSide) {
			return;
		}
		this.clearedOwnerStack = true;
		Player owner = getOwnerPlayer();
		if (owner != null) {
			GildedVenomLanceItem.clearThrownStateForEntity(owner, this.getId());
			if (playReturnSound && this.level() instanceof ServerLevel sl) {
				sl.playSound(null, owner.getX(), owner.getY() + 1.0, owner.getZ(),
					SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 0.95f, 1.10f);
			}
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		// Guaranteed recovery on ANY discard/removal path!
		clearOwnerStackIfNeeded(false);
		super.remove(reason);
	}

	public Vec3 getOwnerHandAnchor(Player owner) {
		Vec3 eye = owner.getEyePosition();
		Vec3 fwd = owner.getLookAngle().normalize();
		Vec3 worldUp = Math.abs(fwd.y) > 0.94 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 right = fwd.cross(worldUp).normalize();
		Vec3 up = right.cross(fwd).normalize();
		double side = isMainHandThrow() ? 0.34 : -0.34;
		return eye.add(right.scale(side)).add(up.scale(-0.28)).add(fwd.scale(0.55));
	}

	private static boolean isBossOrHeavyTarget(LivingEntity target) {
		if (target.getMaxHealth() >= 80.0f) {
			return true;
		}
		if (target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) >= 0.6) {
			return true;
		}
		ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
		return ChronicleKeepsMod.MOD_ID.equals(id.getNamespace())
			&& !NON_BOSS_MOD_ENTITIES.contains(id.getPath());
	}

	private static Vec3 computeHorizontalLook(Player player) {
		Vec3 look = player.getLookAngle();
		Vec3 flatFwd = new Vec3(look.x, 0.0, look.z);
		if (flatFwd.lengthSqr() < 1.0E-4) {
			float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
			return new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		}
		return flatFwd.normalize();
	}

	private static double distancePointToAABB(Vec3 p, AABB box) {
		double cx = Mth.clamp(p.x, box.minX, box.maxX);
		double cy = Mth.clamp(p.y, box.minY, box.maxY);
		double cz = Mth.clamp(p.z, box.minZ, box.maxZ);
		return p.distanceTo(new Vec3(cx, cy, cz));
	}

	@Override
	protected ItemStack getDefaultPickupItem() {
		return new ItemStack(ModItems.GILDED_VENOM_LANCE);
	}

	@Override
	protected boolean tryPickup(Player player) {
		return false;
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
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 128.0 * 128.0;
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putInt("LifeTicks", this.lifeTicks);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.lifeTicks = tag.getInt("LifeTicks");
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "lance_proj_controller", 0, state -> state.setAndContinue(ANIM_IDLE)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}

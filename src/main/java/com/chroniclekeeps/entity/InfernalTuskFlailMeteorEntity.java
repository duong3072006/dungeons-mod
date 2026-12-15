package com.chroniclekeeps.entity;

import com.chroniclekeeps.item.InfernalTuskFlailItem;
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
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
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
import net.minecraft.world.level.block.state.BlockState;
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

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 3D Thrown Meteor Flail Entity ({@code chroniclekeeps:infernal_tusk_flail_meteor}) for
 * {@link InfernalTuskFlailItem}'s right-click active skill {@code Phần Thiên Tỏa Trùy} ({@code Infernal Meteor Flail}).
 *
 * <ul>
 *   <li><b>Phase 1 — Outbound Launch (up to {@code 8.5} blocks):</b> Violently spinning 4-tusk volcanic
 *       magma sphere pierces regular mobs along flight path ({@code 6.0f} owner-credited damage + gentle pull)
 *       and detonates immediately on solid block hit, heavy/large mob hit, or max {@code 8.5}-block reach.</li>
 *   <li><b>Phase 2 — Volcanic Shockwave ({@code 3.6}-block AoE):</b> Deals {@code 15.0f} combined impact +
 *       thermal damage (owner-credited for XP &amp; loot, skips caster &amp; allies), launches foes lightly upward,
 *       inflicts {@code SLOWNESS II} ({@code 2.5s}) and {@code igniteForSeconds(4.0f)}. Aerial lava/flame/smoke
 *       particles only — ZERO block breaks, ZERO {@code Blocks.FIRE}, ZERO floor magic circles.</li>
 *   <li><b>Phase 3 — High-Speed Chain Recall ({@code ~0.35s} / {@code 7} ticks):</b> Yanks rapidly back to
 *       the wielder's hand along a dynamic 3D molten-iron chain, sweeping enemies along the return line for
 *       {@code 5.0f} bonus damage before cleanly discarding.</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports.</li>
 * </ul>
 */
public class InfernalTuskFlailMeteorEntity extends Entity implements GeoEntity {
	public static final int STATE_OUTBOUND     = 0;
	public static final int STATE_IMPACT_PAUSE = 1;
	public static final int STATE_RETURNING    = 2;

	private static final double OUTBOUND_SPEED      = 1.20;  // Blocks/tick (~7 ticks to reach 8.5b)
	private static final double MAX_RANGE           = 8.5;   // Max flight distance in blocks
	private static final double PIERCE_RADIUS       = 1.15;  // Swept outbound pierce radius
	private static final double IMPACT_RADIUS       = 3.6;   // Shockwave AoE radius
	private static final double RETURN_SWEEP_RADIUS = 1.25;  // Swept recall hit radius
	private static final int IMPACT_PAUSE_TICKS     = 2;     // Brief dramatic hitstop on impact
	private static final int RECALL_DURATION_TICKS  = 7;     // ~0.35s snappy chain recall
	private static final int MAX_LIFETIME_TICKS     = 36;    // Hard safety cap (~1.8s)

	private static final float OUTBOUND_PIERCE_DMG  = 6.0f;
	private static final float IMPACT_PHYSICAL_DMG  = 11.0f; // 11.0f physical + 4.0f thermal = 15.0f total
	private static final float IMPACT_THERMAL_DMG   = 4.0f;
	private static final float RETURN_SWEEP_DMG     = 5.0f;

	private static final EntityDataAccessor<Integer> DATA_OWNER_ID =
		SynchedEntityData.defineId(InfernalTuskFlailMeteorEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_STATE =
		SynchedEntityData.defineId(InfernalTuskFlailMeteorEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_MAIN_HAND =
		SynchedEntityData.defineId(InfernalTuskFlailMeteorEntity.class, EntityDataSerializers.BOOLEAN);

	private static final RawAnimation ANIM_SPIN =
		RawAnimation.begin().thenLoop("animation.infernal_tusk_flail_meteor.spin");

	// Tracks active meteor entity UUID per caster so Creative rapid-clicks never stack duplicate meteors
	private static final Map<UUID, UUID> ACTIVE_METEOR_BY_OWNER = new ConcurrentHashMap<>();

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	private Vec3 launchOrigin = Vec3.ZERO;
	private Vec3 launchDir = new Vec3(0.0, 0.0, 1.0);
	private int lifeTicks = 0;
	private int stateTicks = 0;
	private boolean detonated = false;
	private boolean clearedOwnerStack = false;
	private final Set<Integer> outboundHitIds = new HashSet<>();
	private final Set<Integer> returnHitIds = new HashSet<>();

	public InfernalTuskFlailMeteorEntity(EntityType<? extends InfernalTuskFlailMeteorEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	public InfernalTuskFlailMeteorEntity(Level level, Player owner, InteractionHand hand) {
		this(ModEntities.INFERNAL_TUSK_FLAIL_METEOR, level);
		this.ownerUuid = owner.getUUID();
		boolean isMain = (hand == InteractionHand.MAIN_HAND);
		this.entityData.set(DATA_OWNER_ID, owner.getId());
		this.entityData.set(DATA_STATE, STATE_OUTBOUND);
		this.entityData.set(DATA_MAIN_HAND, isMain);

		Vec3 look = owner.getLookAngle().normalize();
		Vec3 flatRight = new Vec3(-look.z, 0.0, look.x);
		if (flatRight.lengthSqr() > 1.0E-4) {
			flatRight = flatRight.normalize();
		} else {
			flatRight = new Vec3(1.0, 0.0, 0.0);
		}
		double side = isMain ? 0.32 : -0.32;

		Vec3 startPos = owner.getEyePosition()
			.add(flatRight.scale(side))
			.add(0.0, -0.22, 0.0)
			.add(look.scale(0.85));
		this.launchOrigin = startPos;

		// Aim cleanly toward crosshair target at 8.5 blocks out
		Vec3 aimPoint = owner.getEyePosition().add(look.scale(MAX_RANGE));
		Vec3 dir = aimPoint.subtract(startPos);
		this.launchDir = dir.lengthSqr() > 1.0E-4 ? dir.normalize() : look;

		this.setPos(startPos.x, startPos.y, startPos.z);
		this.setDeltaMovement(this.launchDir.scale(OUTBOUND_SPEED));
		this.updateFacingFromDir(this.launchDir);
	}

	public static void replaceExistingForOwner(ServerLevel sl, Player owner, InfernalTuskFlailMeteorEntity incoming) {
		UUID prevId = ACTIVE_METEOR_BY_OWNER.put(owner.getUUID(), incoming.getUUID());
		if (prevId != null && !prevId.equals(incoming.getUUID())) {
			Entity old = sl.getEntity(prevId);
			if (old instanceof InfernalTuskFlailMeteorEntity oldMeteor && !oldMeteor.isRemoved()) {
				oldMeteor.discard();
			}
		}
	}

	public static void pruneInactive() {
		if (ACTIVE_METEOR_BY_OWNER.size() > 256) {
			ACTIVE_METEOR_BY_OWNER.clear();
		}
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_OWNER_ID, -1);
		builder.define(DATA_STATE, STATE_OUTBOUND);
		builder.define(DATA_MAIN_HAND, true);
	}

	public int getMeteorState() {
		return this.entityData.get(DATA_STATE);
	}

	public boolean isMainHandCast() {
		return this.entityData.get(DATA_MAIN_HAND);
	}

	@Nullable
	public Player getOwnerPlayer() {
		int id = this.entityData.get(DATA_OWNER_ID);
		if (id >= 0) {
			Entity e = this.level().getEntity(id);
			if (e instanceof Player p) {
				return p;
			}
		}
		if (this.ownerUuid != null && this.level() instanceof ServerLevel sl) {
			Entity e = sl.getEntity(this.ownerUuid);
			if (e instanceof Player p) {
				this.entityData.set(DATA_OWNER_ID, p.getId());
				return p;
			}
		}
		return null;
	}

	private void updateFacingFromDir(Vec3 dir) {
		double horiz = Math.hypot(dir.x, dir.z);
		float yaw = (float) (Mth.atan2(-dir.x, dir.z) * (180.0 / Math.PI));
		float pitch = (float) (Mth.atan2(-dir.y, Math.max(1.0E-5, horiz)) * (180.0 / Math.PI));
		this.setYRot(yaw);
		this.setXRot(pitch);
		this.yRotO = yaw;
		this.xRotO = pitch;
	}

	@Override
	public void tick() {
		super.tick();
		this.lifeTicks++;

		if (this.level().isClientSide) {
			// Client keeps interpolation smooth; position arrives via server tracking packets
			return;
		}

		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}

		Player owner = this.getOwnerPlayer();
		if (owner == null || !owner.isAlive() || owner.level() != this.level() || this.lifeTicks > MAX_LIFETIME_TICKS) {
			this.finishAndDiscard(owner);
			return;
		}

		int state = this.getMeteorState();
		if (state == STATE_OUTBOUND) {
			this.tickOutbound(sl, owner);
		} else if (state == STATE_IMPACT_PAUSE) {
			this.stateTicks++;
			this.setDeltaMovement(Vec3.ZERO);
			if (this.stateTicks >= IMPACT_PAUSE_TICKS) {
				this.stateTicks = 0;
				this.entityData.set(DATA_STATE, STATE_RETURNING);
				sl.playSound(null, this.getX(), this.getY(), this.getZ(),
					SoundEvents.CHAIN_STEP, SoundSource.PLAYERS, 1.0f, 0.85f);
			}
		} else {
			this.tickReturning(sl, owner);
		}
	}

	private void tickOutbound(ServerLevel sl, Player owner) {
		Vec3 curPos = this.position();
		double traveled = curPos.distanceTo(this.launchOrigin);
		double remainingDist = Math.max(0.05, MAX_RANGE - traveled);
		double stepLen = Math.min(OUTBOUND_SPEED, remainingDist);
		Vec3 nextPos = curPos.add(this.launchDir.scale(stepLen));

		// 1. Solid block collision check (ignores air, tall grass, flowers, fluids -> checks true collision shape!)
		BlockHitResult blockHit = sl.clip(new ClipContext(
			curPos, nextPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
		));
		boolean hitSolidBlock = false;
		if (blockHit.getType() == HitResult.Type.BLOCK) {
			BlockPos bp = blockHit.getBlockPos();
			BlockState bstate = sl.getBlockState(bp);
			if (!bstate.getCollisionShape(sl, bp).isEmpty()) {
				nextPos = blockHit.getLocation().subtract(this.launchDir.scale(0.28));
				hitSolidBlock = true;
			}
		}

		// 2. Swept entity collision check along curPos -> nextPos
		AABB sweepBox = new AABB(curPos, nextPos).inflate(PIERCE_RADIUS);
		List<LivingEntity> swept = sl.getEntitiesOfClass(LivingEntity.class, sweepBox,
			target -> this.isValidTarget(target, owner));

		boolean hitHeavyTarget = false;
		Vec3 heavyHitPoint = nextPos;
		for (LivingEntity target : swept) {
			if (this.outboundHitIds.add(target.getId())) {
				if (this.isLargeOrBossTarget(target)) {
					hitHeavyTarget = true;
					heavyHitPoint = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
					break;
				}
				// Pierce regular mob along flight path: 6.0f owner-credited damage + gentle pull along trajectory!
				this.dealOwnerDamage(sl, owner, target, OUTBOUND_PIERCE_DMG, 0.0f);
				target.igniteForSeconds(2.0f);
				Vec3 pull = this.launchDir.scale(0.32).add(0.0, 0.14, 0.0);
				target.setDeltaMovement(target.getDeltaMovement().scale(0.45).add(pull));
				target.hurtMarked = true;

				sl.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY() + target.getBbHeight() * 0.5,
					target.getZ(), 6, 0.25, 0.25, 0.25, 0.06);
			}
		}

		// Move meteor sphere forward
		Vec3 finalPos = hitHeavyTarget ? heavyHitPoint : nextPos;
		this.setPos(finalPos.x, finalPos.y, finalPos.z);
		this.setDeltaMovement(this.launchDir.scale(OUTBOUND_SPEED));

		// Crisp molten ember trail while flying (pure aerial particles, ZERO floor circles!)
		sl.sendParticles(ParticleTypes.FLAME, finalPos.x, finalPos.y, finalPos.z, 4, 0.28, 0.28, 0.28, 0.04);
		sl.sendParticles(ParticleTypes.SMOKE, finalPos.x, finalPos.y, finalPos.z, 2, 0.22, 0.22, 0.22, 0.02);
		if ((this.lifeTicks & 1) == 0) {
			sl.sendParticles(ParticleTypes.LAVA, finalPos.x, finalPos.y, finalPos.z, 2, 0.20, 0.20, 0.20, 0.04);
		}

		// Detonate upon hitting solid block, hitting large/heavy target, or reaching max 8.5-block reach
		boolean reachedMaxRange = (finalPos.distanceTo(this.launchOrigin) >= MAX_RANGE - 0.12);
		if (hitSolidBlock || hitHeavyTarget || reachedMaxRange) {
			this.triggerMeteorImpact(sl, owner, finalPos);
		}
	}

	private void triggerMeteorImpact(ServerLevel sl, Player owner, Vec3 center) {
		if (this.detonated) {
			return;
		}
		this.detonated = true;
		this.stateTicks = 0;
		this.entityData.set(DATA_STATE, STATE_IMPACT_PAUSE);
		this.setDeltaMovement(Vec3.ZERO);

		// Authoritative Volcanic Impact Audio: Explosive shockwave + brutal Hoglin crunch
		sl.playSound(null, center.x, center.y, center.z,
			SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.70f, 0.85f);
		sl.playSound(null, center.x, center.y, center.z,
			SoundEvents.HOGLIN_ATTACK, SoundSource.PLAYERS, 1.15f, 0.72f);

		// Pure aerial 3D magma burst (ZERO block breaks, ZERO Blocks.FIRE, ZERO floor magic circles!)
		sl.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y + 0.15, center.z, 2, 0.35, 0.25, 0.35, 0.0);
		sl.sendParticles(ParticleTypes.LAVA, center.x, center.y + 0.25, center.z, 18, 0.95, 0.65, 0.95, 0.12);
		sl.sendParticles(ParticleTypes.FLAME, center.x, center.y + 0.25, center.z, 28, 1.15, 0.70, 1.15, 0.14);
		sl.sendParticles(ParticleTypes.LARGE_SMOKE, center.x, center.y + 0.30, center.z, 14, 0.95, 0.55, 0.95, 0.07);

		// Tactile impact screen-shake for nearby players
		GauntletEffectsS2CPacket.sendToNearby(
			sl,
			owner.getId(),
			GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
			center,
			0.48f,
			8,
			16.0f
		);

		// 3.6-block shockwave damage: 15.0f combined impact + thermal, light upward launch, Slowness II (2.5s), ignite (4s)
		AABB blastBox = new AABB(
			center.x - IMPACT_RADIUS, center.y - IMPACT_RADIUS, center.z - IMPACT_RADIUS,
			center.x + IMPACT_RADIUS, center.y + IMPACT_RADIUS, center.z + IMPACT_RADIUS
		);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, blastBox,
			target -> this.isValidTarget(target, owner));

		for (LivingEntity target : victims) {
			Vec3 tCenter = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			if (tCenter.distanceToSqr(center) > (IMPACT_RADIUS + target.getBbWidth() * 0.5) * (IMPACT_RADIUS + target.getBbWidth() * 0.5)) {
				continue;
			}

			this.dealOwnerDamage(sl, owner, target, IMPACT_PHYSICAL_DMG, IMPACT_THERMAL_DMG);
			target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1, false, true, true)); // Slowness II 2.5s
			target.igniteForSeconds(4.0f);

			// Light upward launch + outward shockwave impulse
			Vec3 away = target.position().subtract(center);
			Vec3 horizAway = new Vec3(away.x, 0.0, away.z);
			if (horizAway.lengthSqr() > 1.0E-4) {
				horizAway = horizAway.normalize().scale(0.45);
			}
			Vec3 curVel = target.getDeltaMovement();
			target.setDeltaMovement(curVel.x * 0.35 + horizAway.x, Math.max(0.42, curVel.y + 0.36), curVel.z * 0.35 + horizAway.z);
			target.hurtMarked = true;
		}
	}

	private void tickReturning(ServerLevel sl, Player owner) {
		this.stateTicks++;
		Vec3 handTarget = this.getOwnerHandWorldPos(owner);
		Vec3 curPos = this.position();
		Vec3 toHand = handTarget.subtract(curPos);
		double dist = toHand.length();

		if (dist < 1.15 || this.stateTicks > RECALL_DURATION_TICKS) {
			this.finishAndDiscard(owner);
			return;
		}

		int ticksLeft = Math.max(1, RECALL_DURATION_TICKS - this.stateTicks + 1);
		double stepSpeed = Math.max(1.25, dist / ticksLeft);
		Vec3 dir = toHand.scale(1.0 / dist);
		Vec3 nextPos = dist <= stepSpeed ? handTarget : curPos.add(dir.scale(stepSpeed));

		// Return sweep hits enemies along recall line for 5.0f bonus damage + yank toward caster!
		AABB sweepBox = new AABB(curPos, nextPos).inflate(RETURN_SWEEP_RADIUS);
		List<LivingEntity> swept = sl.getEntitiesOfClass(LivingEntity.class, sweepBox,
			target -> this.isValidTarget(target, owner));
		for (LivingEntity target : swept) {
			if (this.returnHitIds.add(target.getId())) {
				this.dealOwnerDamage(sl, owner, target, RETURN_SWEEP_DMG, 0.0f);
				target.igniteForSeconds(2.0f);
				Vec3 yank = dir.scale(0.42).add(0.0, 0.16, 0.0);
				target.setDeltaMovement(target.getDeltaMovement().scale(0.4).add(yank));
				target.hurtMarked = true;
				sl.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY() + target.getBbHeight() * 0.5,
					target.getZ(), 6, 0.25, 0.25, 0.25, 0.05);
			}
		}

		this.setPos(nextPos.x, nextPos.y, nextPos.z);
		this.setDeltaMovement(dir.scale(stepSpeed));
		sl.sendParticles(ParticleTypes.FLAME, nextPos.x, nextPos.y, nextPos.z, 3, 0.22, 0.22, 0.22, 0.03);
	}

	private Vec3 getOwnerHandWorldPos(Player owner) {
		Vec3 look = owner.getLookAngle().normalize();
		Vec3 flatRight = new Vec3(-look.z, 0.0, look.x);
		if (flatRight.lengthSqr() > 1.0E-4) {
			flatRight = flatRight.normalize();
		} else {
			flatRight = new Vec3(1.0, 0.0, 0.0);
		}
		double side = this.isMainHandCast() ? 0.34 : -0.34;
		return owner.getEyePosition()
			.add(flatRight.scale(side))
			.add(0.0, -0.28, 0.0)
			.add(look.scale(0.55));
	}

	private boolean isLargeOrBossTarget(LivingEntity target) {
		return target.getBbWidth() >= 1.25f || target.getMaxHealth() >= 60.0f;
	}

	private boolean isValidTarget(LivingEntity target, Player owner) {
		if (!target.isAlive() || target.isSpectator() || target instanceof ArmorStand) {
			return false;
		}
		if (target == owner || target.getUUID().equals(owner.getUUID())) {
			return false;
		}
		if (target.isAlliedTo(owner)) {
			return false;
		}
		if (target instanceof Player p && (p.isCreative() || p.isSpectator())) {
			return false;
		}
		if (target instanceof OwnableEntity ownable && owner.getUUID().equals(ownable.getOwnerUUID())) {
			return false;
		}
		if (target instanceof CryptMawSoulHoundEntity) {
			return false;
		}
		return true;
	}

	private void dealOwnerDamage(ServerLevel sl, Player owner, LivingEntity target, float physDmg, float thermalDmg) {
		// Always attribute kill credit to owner so XP & player-only loot tables trigger cleanly
		target.setLastHurtByPlayer(owner);
		int prevInvuln = target.invulnerableTime;
		target.invulnerableTime = 0;
		if (physDmg > 0.0f) {
			target.hurt(sl.damageSources().playerAttack(owner), physDmg);
		}
		if (thermalDmg > 0.0f && target.isAlive()) {
			target.invulnerableTime = 0;
			target.hurt(sl.damageSources().indirectMagic(this, owner), thermalDmg);
		}
		target.invulnerableTime = Math.max(target.invulnerableTime, prevInvuln);
	}

	private void finishAndDiscard(@Nullable Player owner) {
		this.clearOwnerFlag(owner);
		this.discard();
	}

	private void clearOwnerFlag(@Nullable Player owner) {
		if (this.clearedOwnerStack) {
			return;
		}
		this.clearedOwnerStack = true;
		if (owner != null) {
			InfernalTuskFlailItem.clearLaunchedStateForEntity(owner, this.getId());
			ACTIVE_METEOR_BY_OWNER.remove(owner.getUUID(), this.getUUID());
		} else if (this.ownerUuid != null) {
			ACTIVE_METEOR_BY_OWNER.remove(this.ownerUuid, this.getUUID());
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		if (!this.level().isClientSide) {
			this.clearOwnerFlag(this.getOwnerPlayer());
		}
		super.remove(reason);
	}

	@Override
	public boolean fireImmune() {
		return true;
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 64.0 * 64.0;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		if (tag.hasUUID("Owner")) {
			this.ownerUuid = tag.getUUID("Owner");
		}
		this.lifeTicks = tag.getInt("LifeTicks");
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		if (this.ownerUuid != null) {
			tag.putUUID("Owner", this.ownerUuid);
		}
		tag.putInt("LifeTicks", this.lifeTicks);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "spin", 0, state -> state.setAndContinue(ANIM_SPIN)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


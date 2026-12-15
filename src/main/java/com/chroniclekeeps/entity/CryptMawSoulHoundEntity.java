package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hắc Khuyển Hồn Hỏa ({@code chroniclekeeps:crypt_maw_soul_hound}) — Spectral 3D GeckoLib War-Hound
 * summoned in pairs by {@link com.chroniclekeeps.item.CryptMawScytheItem}'s right-click skill
 * {@code Luyện Ngục Hắc Khuyển} ({@code Crypt-Hound Hunt}).
 *
 * <ul>
 *   <li><b>Lifespan &amp; Anti-Spam Cap:</b> Hunts for {@code 6.5s} ({@code 130} ticks) before dissolving into
 *       ascending {@code SOUL_FIRE_FLAME} + {@code SOUL} wisps; summoning a new pair automatically dissolves
 *       any previous hounds owned by that player (hard cap {@code 2} active hounds/player).</li>
 *   <li><b>Spectral Invulnerability:</b> Immune to normal/fire/fall/wither/AoE damage, never pushes players,
 *       fast sprint ({@code 0.46}), {@code stepHeight = 1.1f}, vaults 1-block obstacles cleanly.</li>
 *   <li><b>Smart Target Priority ({@code 14}-block radius):</b> Locks aimed crosshair target / player's most
 *       recent melee target -> auto-switches to nearest hostile enemy -> flanks owner when idle. Never harms
 *       owner, owner's tamed pets, allies, or fellow Soul Hounds.</li>
 *   <li><b>Bite &amp; Soul Siphon ({@code 0.75s} / {@code 15t} CD, {@code 2.2b} reach):</b> Deals {@code 5.5f}
 *       owner-attributed damage (preserving XP &amp; player-kill loot), inflicts {@code WITHER I} ({@code 3s}) +
 *       {@code WEAKNESS I} ({@code 2.5s}), and siphons {@code 1.0f} HP/bite to owner (capped at {@code 3.0f} HP
 *       per hound = {@code 6.0f} HP total per cast).</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaks,
 *       ZERO fire placements, ZERO floor magic circles.</li>
 * </ul>
 */
public class CryptMawSoulHoundEntity extends PathfinderMob implements GeoEntity {
	public static final int LIFETIME_TICKS          = 130;   // 6.5 seconds
	private static final double HUNT_RANGE          = 14.0;  // 14-block target lock radius
	private static final double BITE_RANGE          = 2.2;   // 2.2-block melee bite reach
	private static final int BITE_COOLDOWN_TICKS    = 15;    // 0.75 seconds between bites
	private static final float BITE_DAMAGE          = 5.5f;  // 5.5f damage per bite
	private static final int BITE_WITHER_TICKS      = 60;    // 3.0s Wither I
	private static final int BITE_WEAKNESS_TICKS    = 50;    // 2.5s Weakness I
	private static final float HEAL_PER_BITE        = 1.0f;  // 1.0f HP healed to owner per bite
	private static final float MAX_HEAL_PER_HOUND   = 3.0f;  // Max 3.0f HP per hound (6.0f total per pair)

	private static final DustParticleOptions SOUL_CYAN_DUST =
		new DustParticleOptions(new Vector3f(0.298f, 0.910f, 1.000f), 0.78f);

	private static final RawAnimation ANIM_IDLE  =
		RawAnimation.begin().thenLoop("animation.crypt_maw_soul_hound.idle");
	private static final RawAnimation ANIM_RUN   =
		RawAnimation.begin().thenLoop("animation.crypt_maw_soul_hound.run");
	private static final RawAnimation ANIM_SPAWN =
		RawAnimation.begin().thenPlay("animation.crypt_maw_soul_hound.spawn");
	private static final RawAnimation ANIM_BITE  =
		RawAnimation.begin().thenPlay("animation.crypt_maw_soul_hound.bite");

	// Tracks active Soul Hound UUIDs per player to guarantee max 2 active hounds per owner (even in Creative!)
	private static final Map<UUID, List<UUID>> ACTIVE_PACKS_BY_OWNER = new ConcurrentHashMap<>();

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	private int remainingTicks = LIFETIME_TICKS;
	private int biteCooldown = 4;
	private int navRefreshTicks = 0;
	private int retargetTicks = 0;
	private float healedForOwner = 0.0f;
	private float flankSign = 1.0f; // -1.0f left flank, +1.0f right flank

	public CryptMawSoulHoundEntity(EntityType<? extends PathfinderMob> type, Level level) {
		super(type, level);
		this.xpReward = 0;
		this.setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes()
			.add(Attributes.MAX_HEALTH, 40.0)
			.add(Attributes.MOVEMENT_SPEED, 0.46)
			.add(Attributes.ATTACK_DAMAGE, BITE_DAMAGE)
			.add(Attributes.FOLLOW_RANGE, 20.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.70)
			.add(Attributes.STEP_HEIGHT, 1.1);
	}

	/**
	 * Dissolves any existing Soul Hounds owned by {@code owner} and summons a fresh hunting pair
	 * {@code 1.2} blocks forward and {@code ±1.1} blocks left/right facing the player's gaze.
	 */
	public static void summonPack(ServerLevel sl, Player owner, @Nullable LivingEntity recentMeleeTarget) {
		dismissOwnerPack(sl, owner.getUUID());

		Vec3 look = owner.getLookAngle();
		Vec3 flatFwd = new Vec3(look.x, 0.0, look.z);
		if (flatFwd.lengthSqr() < 1.0E-4) {
			float yawRad = (float) Math.toRadians(owner.getYRot());
			flatFwd = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		}
		flatFwd = flatFwd.normalize();
		Vec3 right = new Vec3(-flatFwd.z, 0.0, flatFwd.x);

		// Priority 1: enemy nearest to player's crosshair ray within 14b, else recent melee target, else nearest hostile!
		LivingEntity initialTarget = findAimedTarget(sl, owner, look);
		if (initialTarget == null && recentMeleeTarget != null
			&& isValidHuntTarget(recentMeleeTarget, owner)
			&& recentMeleeTarget.distanceToSqr(owner) <= HUNT_RANGE * HUNT_RANGE) {
			initialTarget = recentMeleeTarget;
		}
		if (initialTarget == null) {
			initialTarget = findNearestHostile(sl, owner, owner.position(), HUNT_RANGE);
		}

		float facingYaw = owner.getYRot();
		List<UUID> spawnedIds = new ArrayList<>(2);
		for (float side : new float[] { -1.0f, 1.0f }) {
			double desiredX = owner.getX() + flatFwd.x * 1.2 + right.x * (side * 1.1);
			double desiredZ = owner.getZ() + flatFwd.z * 1.2 + right.z * (side * 1.1);
			double spawnY = findSafeSpawnY(sl, desiredX, owner.getY(), desiredZ);

			CryptMawSoulHoundEntity hound = new CryptMawSoulHoundEntity(ModEntities.CRYPT_MAW_SOUL_HOUND, sl);
			hound.ownerUuid = owner.getUUID();
			hound.remainingTicks = LIFETIME_TICKS;
			hound.flankSign = side;
			hound.moveTo(desiredX, spawnY, desiredZ, facingYaw, 0.0f);
			hound.setYHeadRot(facingYaw);
			hound.setYBodyRot(facingYaw);

			// Crisp pounce momentum forward out of Soulfire wisps
			hound.setDeltaMovement(flatFwd.x * 0.34, 0.16, flatFwd.z * 0.34);

			if (initialTarget != null) {
				hound.setTarget(initialTarget);
			}

			sl.addFreshEntity(hound);
			hound.triggerAnim("action", "spawn");
			spawnAscendingSoulBurst(sl, desiredX, spawnY + 0.35, desiredZ, 12);
			spawnedIds.add(hound.getUUID());
		}

		ACTIVE_PACKS_BY_OWNER.put(owner.getUUID(), spawnedIds);
	}

	/** Dissolves any active Soul Hounds belonging to {@code ownerId} cleanly. */
	public static void dismissOwnerPack(ServerLevel sl, UUID ownerId) {
		List<UUID> prev = ACTIVE_PACKS_BY_OWNER.remove(ownerId);
		if (prev != null) {
			for (UUID id : prev) {
				Entity ent = sl.getEntity(id);
				if (ent instanceof CryptMawSoulHoundEntity hound && hound.isAlive()) {
					hound.dissolveAndDiscard(sl);
				}
			}
		}
	}

	/** Cleans up stale owner pack references periodically from server tick cleanup. */
	public static void pruneInactivePacks() {
		ACTIVE_PACKS_BY_OWNER.entrySet().removeIf(e -> e.getValue() == null || e.getValue().isEmpty());
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}

		if (--this.remainingTicks <= 0) {
			this.dissolveAndDiscard(sl);
			return;
		}

		Player owner = this.ownerUuid != null ? sl.getPlayerByUUID(this.ownerUuid) : null;
		if (owner != null && (!owner.isAlive() || owner.isRemoved())) {
			this.dissolveAndDiscard(sl);
			return;
		}

		if (this.biteCooldown > 0) {
			this.biteCooldown--;
		}

		// Maintain valid target lock within 14 blocks (re-check every 4 ticks or instantly if target dies)
		LivingEntity target = this.getTarget();
		boolean targetInvalid = target == null
			|| !isValidHuntTarget(target, owner)
			|| (this.distanceToSqr(target) > (HUNT_RANGE + 3.0) * (HUNT_RANGE + 3.0)
				&& (owner == null || owner.distanceToSqr(target) > (HUNT_RANGE + 2.0) * (HUNT_RANGE + 2.0)));

		if (targetInvalid) {
			this.setTarget(null);
			target = null;
			if (--this.retargetTicks <= 0) {
				this.retargetTicks = 4;
				Vec3 anchor = owner != null ? owner.position() : this.position();
				LivingEntity next = findNearestHostile(sl, owner, anchor, HUNT_RANGE);
				if (next == null && owner != null) {
					next = findNearestHostile(sl, owner, this.position(), HUNT_RANGE);
				}
				if (next != null) {
					this.setTarget(next);
					target = next;
				}
			}
		}

		if (target != null) {
			this.pursueAndBite(sl, owner, target);
		} else if (owner != null) {
			this.escortOwnerFlank(owner);
		}

		// Crisp ascending mid-air Soulfire stride wisps (ZERO floor magic circles!)
		if ((this.tickCount & 1) == 0 && this.getDeltaMovement().horizontalDistanceSqr() > 0.01) {
			sl.sendParticles(
				ParticleTypes.SOUL_FIRE_FLAME,
				this.getX(), this.getY() + 0.52, this.getZ(),
				1, 0.22, 0.16, 0.22, 0.015
			);
		}
	}

	private void pursueAndBite(ServerLevel sl, @Nullable Player owner, LivingEntity target) {
		this.getLookControl().setLookAt(target, 36.0f, 36.0f);

		double distSq = this.distanceToSqr(target);
		double reach = BITE_RANGE + target.getBbWidth() * 0.45;

		if (distSq <= reach * reach) {
			this.getNavigation().stop();
			facePoint(target.getX(), target.getZ());
			if (this.biteCooldown <= 0) {
				this.performSoulBite(sl, owner, target);
			}
		} else {
			if (--this.navRefreshTicks <= 0) {
				this.navRefreshTicks = 3;
				this.getNavigation().moveTo(target, 1.18);
			}
			// Agile 1-block obstacle hop when chasing across dungeon terrain
			if (this.horizontalCollision && this.onGround()) {
				Vec3 toTarget = new Vec3(target.getX() - this.getX(), 0.0, target.getZ() - this.getZ());
				if (toTarget.lengthSqr() > 1.0E-4) {
					toTarget = toTarget.normalize().scale(0.32);
					this.setDeltaMovement(toTarget.x, 0.44, toTarget.z);
				}
			}
		}
	}

	private void performSoulBite(ServerLevel sl, @Nullable Player owner, LivingEntity target) {
		this.biteCooldown = BITE_COOLDOWN_TICKS;
		this.triggerAnim("action", "bite");

		// Small predatory bite lunge impulse
		Vec3 toTarget = new Vec3(target.getX() - this.getX(), 0.0, target.getZ() - this.getZ());
		if (toTarget.lengthSqr() > 1.0E-4) {
			Vec3 dir = toTarget.normalize();
			this.setDeltaMovement(dir.x * 0.22, this.getDeltaMovement().y, dir.z * 0.22);
		}

		// Attribute damage directly to owner so player receives kill credit, XP, and player-kill loot!
		DamageSource biteSource = owner != null
			? sl.damageSources().playerAttack(owner)
			: sl.damageSources().mobAttack(this);
		if (owner != null) {
			target.setLastHurtByPlayer(owner);
		}

		// Ensure twin hounds biting in rapid cadence don't lose hits to short vanilla melee i-frames
		int prevInvuln = target.invulnerableTime;
		if (prevInvuln > 4) {
			target.invulnerableTime = 0;
		}
		boolean dealt = target.hurt(biteSource, BITE_DAMAGE);
		if (!dealt && prevInvuln > 0) {
			target.invulnerableTime = prevInvuln;
		}

		// Always apply Wither I (3s) + Weakness I (2.5s) on successful bite
		if (dealt) {
			target.addEffect(new MobEffectInstance(MobEffects.WITHER, BITE_WITHER_TICKS, 0, false, true, true));
			target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, BITE_WEAKNESS_TICKS, 0, false, true, true));

			// Soul Siphon heal: +1.0f HP to owner per bite (hard-capped at 3.0f HP per hound = 6.0f per pair!)
			if (owner != null && owner.isAlive() && this.healedForOwner < MAX_HEAL_PER_HOUND) {
				float healAmt = Math.min(HEAL_PER_BITE, MAX_HEAL_PER_HOUND - this.healedForOwner);
				this.healedForOwner += healAmt;
				owner.heal(healAmt);
				spawnSoulSiphonSpark(sl, target, owner);
			}
		}

		// Crisp bite burst SFX + mid-air Soulfire sparks directly at bite contact point
		double bx = target.getX();
		double by = target.getY() + target.getBbHeight() * 0.55;
		double bz = target.getZ();
		sl.playSound(null, bx, by, bz, SoundEvents.WOLF_GROWL, SoundSource.PLAYERS, 0.85f, 1.10f);
		sl.playSound(null, bx, by, bz, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.88f, 1.15f);
		sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, bx, by, bz, 8, 0.28, 0.26, 0.28, 0.06);
		sl.sendParticles(SOUL_CYAN_DUST, bx, by, bz, 5, 0.26, 0.24, 0.26, 0.02);
	}

	private void escortOwnerFlank(Player owner) {
		float yawRad = (float) Math.toRadians(owner.getYRot());
		Vec3 fwd = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
		double goalX = owner.getX() - fwd.x * 0.6 + right.x * (this.flankSign * 1.65);
		double goalY = owner.getY();
		double goalZ = owner.getZ() - fwd.z * 0.6 + right.z * (this.flankSign * 1.65);

		double distSq = this.distanceToSqr(goalX, goalY, goalZ);
		if (distSq > 2.25) {
			if (--this.navRefreshTicks <= 0) {
				this.navRefreshTicks = 4;
				this.getNavigation().moveTo(goalX, goalY, goalZ, 1.12);
			}
			if (this.horizontalCollision && this.onGround()) {
				this.setDeltaMovement(this.getDeltaMovement().x, 0.42, this.getDeltaMovement().z);
			}
		} else {
			this.getNavigation().stop();
			this.getLookControl().setLookAt(owner.getX() + fwd.x * 6.0, owner.getEyeY(), owner.getZ() + fwd.z * 6.0, 28.0f, 24.0f);
		}
	}

	private void facePoint(double tx, double tz) {
		double dx = tx - this.getX();
		double dz = tz - this.getZ();
		if (dx * dx + dz * dz > 1.0E-4) {
			float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
			this.setYRot(yaw);
			this.setYHeadRot(yaw);
			this.setYBodyRot(yaw);
		}
	}

	private void dissolveAndDiscard(ServerLevel sl) {
		spawnAscendingSoulBurst(sl, this.getX(), this.getY() + 0.55, this.getZ(), 10);
		sl.playSound(null, this.getX(), this.getY() + 0.55, this.getZ(), SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 0.72f, 1.35f);
		if (this.ownerUuid != null) {
			List<UUID> list = ACTIVE_PACKS_BY_OWNER.get(this.ownerUuid);
			if (list != null) {
				list.remove(this.getUUID());
			}
		}
		this.discard();
	}

	private static void spawnAscendingSoulBurst(ServerLevel sl, double x, double y, double z, int count) {
		// Pure mid-air ascending Soulfire + Soul wisps (ZERO floor magic circle!)
		for (int i = 0; i < count; i++) {
			double ox = (sl.random.nextDouble() - 0.5) * 0.70;
			double oy = sl.random.nextDouble() * 0.75;
			double oz = (sl.random.nextDouble() - 0.5) * 0.70;
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, x + ox, y + oy, z + oz, 1, 0.02, 0.08, 0.02, 0.04);
			if ((i & 1) == 0) {
				sl.sendParticles(ParticleTypes.SOUL, x + ox, y + oy + 0.15, z + oz, 1, 0.03, 0.10, 0.03, 0.03);
			}
		}
	}

	private static void spawnSoulSiphonSpark(ServerLevel sl, LivingEntity target, Player owner) {
		Vec3 start = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
		Vec3 end = owner.position().add(0.0, 1.15, 0.0);
		for (int s = 1; s <= 4; s++) {
			double t = s / 5.0;
			double px = Mth.lerp(t, start.x, end.x);
			double py = Mth.lerp(t, start.y, end.y) + Math.sin(t * Math.PI) * 0.30;
			double pz = Mth.lerp(t, start.z, end.z);
			sl.sendParticles(SOUL_CYAN_DUST, px, py, pz, 1, 0.04, 0.04, 0.04, 0.01);
		}
	}

	@Nullable
	private static LivingEntity findAimedTarget(ServerLevel sl, Player owner, Vec3 lookDir) {
		Vec3 eye = owner.getEyePosition();
		AABB box = owner.getBoundingBox().inflate(HUNT_RANGE);
		List<LivingEntity> list = sl.getEntitiesOfClass(
			LivingEntity.class,
			box,
			e -> isValidHuntTarget(e, owner) && isHostileCandidate(e, owner)
		);

		LivingEntity best = null;
		double bestScore = Double.MAX_VALUE;
		for (LivingEntity e : list) {
			Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
			double dist = to.length();
			if (dist > HUNT_RANGE || dist < 0.1) {
				continue;
			}
			double dot = to.normalize().dot(lookDir);
			if (dot < 0.72) { // ~44 deg forward aim cone
				continue;
			}
			double score = (1.0 - dot) * 14.0 + dist * 0.35;
			if (score < bestScore) {
				bestScore = score;
				best = e;
			}
		}
		return best;
	}

	@Nullable
	private static LivingEntity findNearestHostile(ServerLevel sl, @Nullable Player owner, Vec3 center, double range) {
		AABB box = new AABB(
			center.x - range, center.y - 6.0, center.z - range,
			center.x + range, center.y + 6.0, center.z + range
		);
		double rangeSq = range * range;
		return sl.getEntitiesOfClass(
				LivingEntity.class,
				box,
				e -> isValidHuntTarget(e, owner)
					&& isHostileCandidate(e, owner)
					&& e.distanceToSqr(center) <= rangeSq
			)
			.stream()
			.min(Comparator.comparingDouble(e -> e.distanceToSqr(center)))
			.orElse(null);
	}

	private static boolean isValidHuntTarget(LivingEntity candidate, @Nullable Player owner) {
		if (!candidate.isAlive() || candidate.isSpectator() || candidate instanceof ArmorStand) {
			return false;
		}
		if (candidate instanceof CryptMawSoulHoundEntity) {
			return false;
		}
		if (owner != null) {
			if (candidate == owner || candidate.getUUID().equals(owner.getUUID())) {
				return false;
			}
			if (candidate.isAlliedTo(owner)) {
				return false;
			}
			if (candidate instanceof OwnableEntity ownable) {
				UUID petOwner = ownable.getOwnerUUID();
				if (petOwner != null && petOwner.equals(owner.getUUID())) {
					return false;
				}
			}
			if (candidate instanceof Player p && (p.isCreative() || p.isSpectator())) {
				return false;
			}
		}
		return true;
	}

	private static boolean isHostileCandidate(LivingEntity candidate, @Nullable Player owner) {
		if (candidate instanceof Enemy) {
			return true;
		}
		if (owner != null && candidate instanceof Mob mob && mob.getTarget() == owner) {
			return true;
		}
		return false;
	}

	private static double findSafeSpawnY(ServerLevel sl, double x, double baseY, double z) {
		int bx = Mth.floor(x);
		int bz = Mth.floor(z);
		int startY = Mth.floor(baseY);
		for (int dy = 1; dy >= -2; dy--) {
			BlockPos pos = new BlockPos(bx, startY + dy, bz);
			BlockPos below = pos.below();
			boolean feetClear = sl.getBlockState(pos).getCollisionShape(sl, pos).isEmpty();
			boolean headClear = sl.getBlockState(pos.above()).getCollisionShape(sl, pos.above()).isEmpty();
			boolean floorSolid = !sl.getBlockState(below).getCollisionShape(sl, below).isEmpty();
			if (feetClear && headClear && floorSolid) {
				return startY + dy;
			}
		}
		return baseY + 0.1;
	}

	// Spectral spirit immunities: cannot be killed prematurely by fire/fall/wither/mob AoE, never shoves player!
	@Override
	public boolean hurt(DamageSource source, float amount) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return super.hurt(source, amount);
		}
		return false;
	}

	@Override
	public boolean fireImmune() {
		return true;
	}

	@Override
	public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	public boolean canBeAffected(MobEffectInstance effect) {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void doPush(Entity entity) {
		// Spectral spirit passes cleanly past players and teammates without shoving
	}

	@Override
	public boolean canCollideWith(Entity entity) {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return false;
	}

	@Override
	public boolean shouldDropExperience() {
		return false;
	}

	@Override
	protected boolean shouldDropLoot() {
		return false;
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		if (this.ownerUuid != null) {
			tag.putUUID("Owner", this.ownerUuid);
		}
		tag.putInt("RemainingTicks", this.remainingTicks);
		tag.putFloat("HealedForOwner", this.healedForOwner);
		tag.putFloat("FlankSign", this.flankSign);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (tag.hasUUID("Owner")) {
			this.ownerUuid = tag.getUUID("Owner");
		}
		if (tag.contains("RemainingTicks")) {
			this.remainingTicks = Math.max(1, tag.getInt("RemainingTicks"));
		}
		this.healedForOwner = tag.getFloat("HealedForOwner");
		if (tag.contains("FlankSign")) {
			this.flankSign = tag.getFloat("FlankSign");
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "movement", 3, state -> {
			if (state.isMoving() || this.getDeltaMovement().horizontalDistanceSqr() > 0.008) {
				return state.setAndContinue(ANIM_RUN);
			}
			return state.setAndContinue(ANIM_IDLE);
		}));
		controllers.add(new AnimationController<>(this, "action", 1, state -> PlayState.STOP)
			.triggerableAnim("spawn", ANIM_SPAWN)
			.triggerableAnim("bite", ANIM_BITE));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


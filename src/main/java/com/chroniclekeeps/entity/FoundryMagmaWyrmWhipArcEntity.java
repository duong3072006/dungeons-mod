package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.entity.ai.attributes.Attributes;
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

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 3D GeckoLib Horizontal Sweeping 6-Segment Basalt &amp; Molten Chain Whip ({@code chroniclekeeps:foundry_magma_wyrm_whip_arc})
 * unleashed by {@link com.chroniclekeeps.item.FoundryMagmaWyrmWhipbladeItem}'s right-click active
 * <b>Quất Xích Long Trùng (Wyrm-Spine Whip Lash)</b>.
 *
 * <ul>
 *   <li>Extends and lashes across a {@code 115°} horizontal sweep up to {@code 8.0} blocks over {@code 11} ticks
 *       ({@code 0.55s}), then cleanly retracts and discards.</li>
 *   <li>Server-side 100% combat: deals {@code 14.5f} slash+fire damage attributed to owner, ignites entities directly
 *       for {@code 4s} (ZERO {@code Blocks.FIRE} placed!), triggers a {@code +3.5f} thermal detonation against
 *       already-burning enemies, yanks foes toward {@code ~2.8} blocks ahead of the wielder ({@code 50%} reduced pull
 *       vs high-KB-resist Bosses), and inflicts {@code SLOWNESS II} ({@code 2.0s}).</li>
 *   <li>Strictly ZERO {@code net.minecraft.client.*} imports, ZERO block breaks, ZERO fire placement, ZERO floor rings.</li>
 * </ul>
 */
public class FoundryMagmaWyrmWhipArcEntity extends Entity implements GeoEntity {
	public static final int MAX_LIFETIME_TICKS      = 11;    // 0.55 seconds
	public static final double WHIP_REACH_BLOCKS    = 8.0;   // 8.0-block forward whip reach
	public static final double HALF_SWEEP_COS       = Math.cos(Math.toRadians(57.5)); // 115° full sweep arc!
	public static final float BASE_DAMAGE           = 14.5f;
	public static final float BURNING_DETONATE_DMG  = 3.5f;
	public static final float IGNITE_SECONDS        = 4.0f;
	public static final int SLOWNESS_TICKS          = 40;    // 2.0s Slowness II (amp 1)
	public static final double PULL_ANCHOR_DIST     = 2.8;

	private static final RawAnimation ANIM_LASH =
		RawAnimation.begin().thenPlayAndHold("animation.foundry_magma_wyrm_whip_arc.lash");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private final Set<Integer> hitEntityIds = new HashSet<>();

	@Nullable
	private UUID ownerUuid;
	private double dirX = 0.0;
	private double dirZ = 1.0;
	private int ageTicks = 0;

	public FoundryMagmaWyrmWhipArcEntity(EntityType<? extends FoundryMagmaWyrmWhipArcEntity> entityType, Level level) {
		super(entityType, level);
		this.noPhysics = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	public static FoundryMagmaWyrmWhipArcEntity create(ServerLevel level, LivingEntity owner) {
		FoundryMagmaWyrmWhipArcEntity whip = new FoundryMagmaWyrmWhipArcEntity(ModEntities.FOUNDRY_MAGMA_WYRM_WHIP_ARC, level);
		whip.ownerUuid = owner.getUUID();

		Vec3 look = owner.getLookAngle();
		double hx = look.x;
		double hz = look.z;
		double hl = Math.hypot(hx, hz);
		if (hl < 1.0E-4) {
			float rad = owner.getYRot() * Mth.DEG_TO_RAD;
			hx = -Mth.sin(rad);
			hz = Mth.cos(rad);
			hl = 1.0;
		}
		whip.dirX = hx / hl;
		whip.dirZ = hz / hl;

		float yaw = (float) (Mth.atan2(whip.dirX, whip.dirZ) * Mth.RAD_TO_DEG);
		whip.setYRot(yaw);
		whip.yRotO = yaw;
		whip.setXRot(0.0f);
		whip.xRotO = 0.0f;
		whip.setPos(owner.getX(), owner.getY() + owner.getBbHeight() * 0.56, owner.getZ());
		return whip;
	}

	@Override
	protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
	}

	@Nullable
	private LivingEntity resolveOwner(ServerLevel sl) {
		if (this.ownerUuid == null) {
			return null;
		}
		Entity e = sl.getEntity(this.ownerUuid);
		return (e instanceof LivingEntity living && living.isAlive()) ? living : null;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide || !(this.level() instanceof ServerLevel sl)) {
			return;
		}

		this.ageTicks++;
		LivingEntity owner = this.resolveOwner(sl);
		if (owner != null) {
			this.setPos(owner.getX(), owner.getY() + owner.getBbHeight() * 0.56, owner.getZ());
		}

		// Active whip sweep hits during lash expansion ticks 1..6
		if (this.ageTicks >= 1 && this.ageTicks <= 6) {
			double activeRange = Math.min(WHIP_REACH_BLOCKS, 3.6 + this.ageTicks * 1.15);
			this.sweepArcTargets(sl, owner, activeRange);
		}

		// Crisp aerial FLAME + LAVA sparks tracing the sweeping molten whip (ZERO floor circles!)
		if (this.ageTicks >= 1 && this.ageTicks <= 8) {
			this.spawnAerialWhipSparks(sl);
		}

		if (this.ageTicks >= MAX_LIFETIME_TICKS) {
			this.discard();
		}
	}

	private void sweepArcTargets(ServerLevel sl, @Nullable LivingEntity owner, double maxDist) {
		Vec3 origin = this.position();
		AABB box = AABB.ofSize(origin, (maxDist + 1.0) * 2.0, 4.8, (maxDist + 1.0) * 2.0);
		List<LivingEntity> candidates = sl.getEntitiesOfClass(
			LivingEntity.class,
			box,
			e -> isValidTarget(e, owner)
		);
		if (candidates.isEmpty()) {
			return;
		}

		Vec3 fwd = new Vec3(this.dirX, 0.0, this.dirZ);
		for (LivingEntity victim : candidates) {
			Vec3 vCenter = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0);
			double dx = vCenter.x - origin.x;
			double dz = vCenter.z - origin.z;
			double dy = Math.abs(vCenter.y - origin.y);
			double horizDist = Math.hypot(dx, dz);
			double effectiveMax = maxDist + victim.getBbWidth() * 0.5;
			if (horizDist > effectiveMax || dy > 2.4 + victim.getBbHeight() * 0.5) {
				continue;
			}
			// Enforce 115° sweeping forward cone (allow point-blank enemies within 1.4b)
			if (horizDist > 1.4) {
				double dot = (dx * this.dirX + dz * this.dirZ) / horizDist;
				if (dot < HALF_SWEEP_COS) {
					continue;
				}
			}
			// Respect solid walls without breaking any block
			BlockHitResult wallCheck = sl.clip(new ClipContext(
				origin,
				vCenter,
				ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE,
				this
			));
			if (wallCheck.getType() != HitResult.Type.MISS) {
				continue;
			}

			this.hitEntityIds.add(victim.getId());

			// Capture burning state BEFORE refreshing 4s entity-only ignition (ZERO Blocks.FIRE!)
			boolean wasBurning = victim.isOnFire();
			victim.igniteForSeconds(IGNITE_SECONDS);

			float totalDamage = BASE_DAMAGE + (wasBurning ? BURNING_DETONATE_DMG : 0.0f);
			victim.hurt(
				owner != null ? this.damageSources().indirectMagic(this, owner) : this.damageSources().magic(),
				totalDamage
			);

			// Slowness II (2.0s) for easy melee follow-up
			victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOWNESS_TICKS, 1, false, true, true));

			// Chain yank pull toward ~2.8 blocks in front of the wielder (50% reduced vs heavy KB-resist Bosses)
			if (owner != null && owner.isAlive()) {
				Vec3 pullAnchor = owner.position().add(fwd.scale(PULL_ANCHOR_DIST));
				Vec3 toAnchor = new Vec3(pullAnchor.x - victim.getX(), 0.0, pullAnchor.z - victim.getZ());
				double distToAnchor = toAnchor.length();
				if (distToAnchor > 0.50) {
					double kbResist = Mth.clamp(victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
					double bossMult = kbResist >= 0.45 ? 0.50 : (1.0 - kbResist * 0.40);
					double pullStrength = Math.min(1.15, 0.38 + distToAnchor * 0.14) * bossMult;
					Vec3 pullDir = toAnchor.scale(1.0 / distToAnchor);
					Vec3 curV = victim.getDeltaMovement();
					victim.setDeltaMovement(
						curV.x * 0.30 + pullDir.x * pullStrength,
						Math.max(curV.y, 0.22 * bossMult),
						curV.z * 0.30 + pullDir.z * pullStrength
					);
					victim.hurtMarked = true;
				}
			}

			// Crisp aerial fire + thermal detonation sparks
			sl.sendParticles(ParticleTypes.FLAME, vCenter.x, vCenter.y, vCenter.z, wasBurning ? 14 : 7, 0.35, 0.32, 0.35, 0.08);
			sl.sendParticles(ParticleTypes.LAVA, vCenter.x, vCenter.y + 0.10, vCenter.z, wasBurning ? 7 : 3, 0.28, 0.25, 0.28, 0.05);
			if (wasBurning) {
				sl.playSound(null, vCenter.x, vCenter.y, vCenter.z,
					SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.72f, 1.12f);
			}
		}
	}

	private void spawnAerialWhipSparks(ServerLevel sl) {
		Vec3 origin = this.position();
		double baseYaw = Math.atan2(this.dirX, this.dirZ);
		double progress = (this.ageTicks - 1) / 7.0;
		double sweepDeg = -56.0 + 112.0 * progress;
		for (int k = 0; k < 3; k++) {
			double rad = baseYaw + Math.toRadians(sweepDeg - k * 14.0);
			double r = 3.2 + k * 2.1;
			double px = origin.x + Math.sin(rad) * r;
			double pz = origin.z + Math.cos(rad) * r;
			sl.sendParticles(ParticleTypes.FLAME, px, origin.y, pz, 2, 0.14, 0.12, 0.14, 0.03);
			if (k == 2) {
				sl.sendParticles(ParticleTypes.LAVA, px, origin.y, pz, 1, 0.12, 0.10, 0.12, 0.04);
			}
		}
	}

	private boolean isValidTarget(LivingEntity target, @Nullable LivingEntity owner) {
		if (!target.isAlive() || target == owner || this.hitEntityIds.contains(target.getId())) {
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
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 128.0 * 128.0;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		if (tag.hasUUID("Owner")) {
			this.ownerUuid = tag.getUUID("Owner");
		}
		this.dirX = tag.getDouble("DirX");
		this.dirZ = tag.getDouble("DirZ");
		this.ageTicks = tag.getInt("AgeTicks");
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		if (this.ownerUuid != null) {
			tag.putUUID("Owner", this.ownerUuid);
		}
		tag.putDouble("DirX", this.dirX);
		tag.putDouble("DirZ", this.dirZ);
		tag.putInt("AgeTicks", this.ageTicks);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "lash_controller", 0, state -> state.setAndContinue(ANIM_LASH)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


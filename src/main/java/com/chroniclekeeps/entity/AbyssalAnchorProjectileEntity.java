package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;

/**
 * Chained 3D Runed Anchor Greataxe projectile ({@code chroniclekeeps:abyssal_anchor_projectile})
 * thrown by {@link AbyssalAnchorColossusEntity} during Skill 2 — Xích Neo Câu Hồn (Abyssal Chain Harpoon).
 *
 * <ul>
 *   <li>Flies outward at {@code 1.35 blocks/tick} up to {@code 20.0} blocks with a continuous 3D rusted iron chain
 *       rendered from the Boss's right hand to the anchor pommel shackle.</li>
 *   <li>On direct hit, wall collision, or max range: detonates a {@code 3.2b} {@code SHOCKWAVE_RING} dealing heavy damage;
 *       if a target was directly hooked, violently yanks the target back toward the Boss ({@code +0.35} lift) and reels
 *       the anchor swiftly back into the Boss's right fist ({@code setAnchorThrown(false)}).</li>
 *   <li>Strict fail-safe: immediately discards if the owner Boss dies or is removed so zero orphan anchors ever linger.</li>
 * </ul>
 */
public class AbyssalAnchorProjectileEntity extends Projectile implements GeoEntity {
	public static final double OUTBOUND_SPEED  = 1.35;
	public static final double RETURN_SPEED    = 2.15;
	public static final double MAX_RANGE       = 20.0;
	public static final double SHOCKWAVE_RADIUS = 3.2;

	private static final DustParticleOptions RUNE_AQUA_DUST =
		new DustParticleOptions(new Vector3f(0.22f, 0.95f, 0.93f), 1.15f);

	private static final EntityDataAccessor<Integer> DATA_OWNER_ID =
		SynchedEntityData.defineId(AbyssalAnchorProjectileEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_RETURNING =
		SynchedEntityData.defineId(AbyssalAnchorProjectileEntity.class, EntityDataSerializers.BOOLEAN);

	private static final RawAnimation ANIM_SPIN =
		RawAnimation.begin().thenLoop("animation.abyssal_anchor_projectile.spin");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	private Vec3 launchOrigin = Vec3.ZERO;
	private int lifeTicks = 0;
	private int returnTicks = 0;
	private boolean impacted = false;

	public AbyssalAnchorProjectileEntity(EntityType<? extends AbyssalAnchorProjectileEntity> entityType, Level level) {
		super(entityType, level);
		this.setNoGravity(true);
		this.noPhysics = true;
	}

	public AbyssalAnchorProjectileEntity(
		Level level,
		AbyssalAnchorColossusEntity owner,
		Vec3 origin,
		Vec3 aimDir
	) {
		this(ModEntities.ABYSSAL_ANCHOR_PROJECTILE, level);
		this.setOwner(owner);
		this.entityData.set(DATA_OWNER_ID, owner.getId());
		this.launchOrigin = origin;
		this.setPos(origin.x, origin.y, origin.z);

		Vec3 dir = aimDir.lengthSqr() > 1.0E-6
			? aimDir.normalize()
			: Vec3.directionFromRotation(0.0f, owner.getYRot()).normalize();
		Vec3 vel = dir.scale(OUTBOUND_SPEED);
		this.setDeltaMovement(vel);
		syncRotationFromDir(dir);
		this.yRotO = this.getYRot();
		this.xRotO = this.getXRot();
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_OWNER_ID, -1);
		builder.define(DATA_RETURNING, false);
	}

	public int getOwnerEntityId() {
		return this.entityData.get(DATA_OWNER_ID);
	}

	public boolean isReturning() {
		return this.entityData.get(DATA_RETURNING);
	}

	@Nullable
	public AbyssalAnchorColossusEntity getColossusOwner() {
		int oid = this.getOwnerEntityId();
		if (oid >= 0) {
			Entity e = this.level().getEntity(oid);
			if (e instanceof AbyssalAnchorColossusEntity boss) {
				return boss;
			}
		}
		Entity fallback = this.getOwner();
		return fallback instanceof AbyssalAnchorColossusEntity boss ? boss : null;
	}

	private void syncRotationFromDir(Vec3 dir) {
		double horiz = dir.horizontalDistance();
		if (horiz > 1.0E-5 || Math.abs(dir.y) > 1.0E-5) {
			this.setYRot((float) (Mth.atan2(dir.x, dir.z) * Mth.RAD_TO_DEG));
			this.setXRot((float) (Mth.atan2(dir.y, horiz) * Mth.RAD_TO_DEG));
		}
	}

	@Override
	public void tick() {
		super.tick();
		this.lifeTicks++;

		AbyssalAnchorColossusEntity boss = this.getColossusOwner();
		if (!this.level().isClientSide) {
			// Strict orphan/death cleanup: NEVER leave a floating anchor if Boss dies or despawns!
			if (boss == null || !boss.isAlive() || boss.isRemoved() || this.lifeTicks > 60) {
				if (boss != null) {
					boss.onAnchorReturned();
				}
				this.discard();
				return;
			}
		}

		if (this.isReturning()) {
			this.returnTicks++;
			Vec3 handPos = boss != null ? boss.getRightHandAnchorPos() : this.launchOrigin;
			Vec3 toHand = handPos.subtract(this.position());
			double dist = toHand.length();
			if (!this.level().isClientSide && (dist <= 2.35 || this.returnTicks >= 16)) {
				if (boss != null) {
					boss.onAnchorReturned();
				}
				this.discard();
				return;
			}
			if (dist > 1.0E-4) {
				Vec3 dir = toHand.scale(1.0 / dist);
				Vec3 step = dir.scale(Math.min(dist, RETURN_SPEED));
				this.setDeltaMovement(step);
				this.setPos(this.getX() + step.x, this.getY() + step.y, this.getZ() + step.z);
				// Keep anchor head oriented outward away from Boss while reeling back!
				syncRotationFromDir(dir.scale(-1.0));
			}
			if (this.level().isClientSide) {
				spawnFlightParticles();
			}
			return;
		}

		// Outbound high-speed flight (1.35 blocks/tick)
		Vec3 vel = this.getDeltaMovement();
		if (vel.lengthSqr() < 1.0E-5) {
			if (!this.level().isClientSide) {
				triggerImpactAndPull(this.position(), null, boss);
			}
			return;
		}
		syncRotationFromDir(vel.normalize());

		Vec3 curPos = this.position();
		Vec3 nextPos = curPos.add(vel);

		// Check solid wall hit (ZERO block destruction!)
		BlockHitResult blockHit = this.level().clip(new ClipContext(
			curPos, nextPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
		));
		if (blockHit.getType() != HitResult.Type.MISS) {
			if (!this.level().isClientSide) {
				Vec3 hitPos = blockHit.getLocation();
				this.setPos(hitPos.x, hitPos.y, hitPos.z);
				triggerImpactAndPull(hitPos, null, boss);
			}
			return;
		}

		if (!this.level().isClientSide) {
			LivingEntity victim = findDirectVictim(curPos, nextPos, boss);
			if (victim != null) {
				Vec3 hitPos = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0);
				this.setPos(hitPos.x, hitPos.y, hitPos.z);
				triggerImpactAndPull(hitPos, victim, boss);
				return;
			}
			double traveledSq = nextPos.distanceToSqr(this.launchOrigin);
			if (traveledSq >= MAX_RANGE * MAX_RANGE) {
				this.setPos(nextPos.x, nextPos.y, nextPos.z);
				triggerImpactAndPull(nextPos, null, boss);
				return;
			}
		}

		this.setPos(nextPos.x, nextPos.y, nextPos.z);
		if (this.level().isClientSide) {
			spawnFlightParticles();
		}
	}

	private void spawnFlightParticles() {
		this.level().addParticle(
			RUNE_AQUA_DUST,
			this.getX() + (this.random.nextDouble() - 0.5) * 0.4,
			this.getY() + (this.random.nextDouble() - 0.5) * 0.4,
			this.getZ() + (this.random.nextDouble() - 0.5) * 0.4,
			0.0, 0.02, 0.0
		);
		this.level().addParticle(
			this.isInWater() ? ParticleTypes.BUBBLE : ParticleTypes.SPLASH,
			this.getX(), this.getY(), this.getZ(),
			(this.random.nextDouble() - 0.5) * 0.15,
			0.08,
			(this.random.nextDouble() - 0.5) * 0.15
		);
	}

	@Nullable
	private LivingEntity findDirectVictim(Vec3 from, Vec3 to, @Nullable AbyssalAnchorColossusEntity boss) {
		AABB sweep = new AABB(from, to).inflate(1.25, 1.15, 1.25);
		List<LivingEntity> cands = this.level().getEntitiesOfClass(
			LivingEntity.class,
			sweep,
			e -> e.isAlive()
				&& e != boss
				&& !(e instanceof AbyssalAnchorColossusEntity)
				&& (!(e instanceof Player p) || (!p.isCreative() && !p.isSpectator()))
		);
		for (LivingEntity cand : cands) {
			AABB box = cand.getBoundingBox().inflate(0.95, 0.85, 0.95);
			if (box.clip(from, to).isPresent() || box.contains(from) || box.contains(to)) {
				return cand;
			}
		}
		return null;
	}

	private void triggerImpactAndPull(
		Vec3 impactPos,
		@Nullable LivingEntity directVictim,
		@Nullable AbyssalAnchorColossusEntity boss
	) {
		if (this.impacted) {
			return;
		}
		this.impacted = true;
		this.entityData.set(DATA_RETURNING, true);

		if (this.level() instanceof ServerLevel sl) {
			// Physical anchor slam burst: sea spray + bubbles + Prismarine Brick debris (zero magic floor ring!)
			sl.sendParticles(ParticleTypes.SPLASH, impactPos.x, impactPos.y, impactPos.z, 32, 1.1, 0.75, 1.1, 0.28);
			sl.sendParticles(ParticleTypes.BUBBLE_POP, impactPos.x, impactPos.y, impactPos.z, 18, 0.95, 0.65, 0.95, 0.14);
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PRISMARINE_BRICKS.defaultBlockState()),
				impactPos.x, impactPos.y, impactPos.z, 22, 0.95, 0.55, 0.95, 0.22
			);

			sl.playSound(null, impactPos.x, impactPos.y, impactPos.z, SoundEvents.ANVIL_LAND, this.getSoundSource(), 0.95f, 0.55f);
			sl.playSound(null, impactPos.x, impactPos.y, impactPos.z, SoundEvents.TRIDENT_HIT_GROUND, this.getSoundSource(), 1.15f, 0.72f);
			sl.playSound(null, impactPos.x, impactPos.y, impactPos.z, SoundEvents.CHAIN_BREAK, this.getSoundSource(), 1.25f, 0.68f);

			// Damage all targets within 3.2b shockwave radius + pull direct hooked target violently toward Boss!
			AABB splashBox = new AABB(impactPos, impactPos).inflate(SHOCKWAVE_RADIUS, 2.6, SHOCKWAVE_RADIUS);
			List<LivingEntity> victims = sl.getEntitiesOfClass(
				LivingEntity.class,
				splashBox,
				e -> e.isAlive()
					&& e != boss
					&& !(e instanceof AbyssalAnchorColossusEntity)
					&& (!(e instanceof Player p) || (!p.isCreative() && !p.isSpectator()))
			);
			for (LivingEntity v : victims) {
				boolean isDirect = (v == directVictim);
				double d = v.position().add(0.0, v.getBbHeight() * 0.5, 0.0).distanceTo(impactPos);
				if (!isDirect && d > SHOCKWAVE_RADIUS) {
					continue;
				}
				float dmg = isDirect ? 15.0f : 9.5f;
				if (boss != null) {
					v.hurt(this.damageSources().mobAttack(boss), dmg);
				} else {
					v.hurt(this.damageSources().magic(), dmg);
				}

				if (boss != null && (isDirect || d <= 2.1)) {
					// Pull hooked player strongly back right in front of the Colossus (+0.35 vertical lift)!
					Vec3 bossFwd = Vec3.directionFromRotation(0.0f, boss.getYRot()).normalize();
					Vec3 pullDest = boss.position().add(bossFwd.scale(2.8));
					Vec3 pullVec = pullDest.subtract(v.position());
					double horizDist = Math.hypot(pullVec.x, pullVec.z);
					if (horizDist > 0.5) {
						double strength = Mth.clamp(horizDist * 0.165, 0.85, 2.05);
						v.setDeltaMovement(
							(pullVec.x / horizDist) * strength,
							0.35,
							(pullVec.z / horizDist) * strength
						);
						v.hurtMarked = true;
					}
					v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 35, 1));
				}
			}

			if (boss != null) {
				boss.onAnchorHitAndPull();
			}
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "spin_controller", 0, state -> state.setAndContinue(ANIM_SPIN)));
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
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 144.0 * 144.0;
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putInt("LifeTicks", this.lifeTicks);
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.lifeTicks = tag.getInt("LifeTicks");
	}
}


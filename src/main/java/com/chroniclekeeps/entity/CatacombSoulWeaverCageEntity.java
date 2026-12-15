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
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.UUID;

/**
 * 3D GeckoLib Spider-Bone Soul Cage ({@code chroniclekeeps:catacomb_soul_weaver_cage}) summoned by
 * {@link com.chroniclekeeps.item.CatacombSoulWeaverCleaverItem}'s right-click active
 * <b>Lồng Xương Phệ Hồn (Soul-Cage Snare)</b>.
 *
 * <ul>
 *   <li><b>Snare Phase ({@code 2.2s} / {@code 44} ticks):</b> Snaps shut for {@code 4.0f} initial damage,
 *       tethers normal mobs gently to the cage center (or hugs high-KB-resistance Bosses smoothly without
 *       jarring pulls), and continuously applies {@code SLOWNESS V} ({@code 10t}) + {@code WITHER II} ({@code 3.5s}).
 *       If placed on bare ground, automatically snares the first valid foe stepping within {@code 2.0} blocks.</li>
 *   <li><b>Early Detonation Combo:</b> Striking the trapped target with {@code catacomb_soul_weaver_cleaver}
 *       (after {@code >= 4} ticks) shatters the cage instantly in a {@code 3.5}-block Soul-Fire shockwave
 *       dealing {@code 16.0f} damage, {@code WITHER II} ({@code 4.0s}), {@code SLOWNESS III} ({@code 2.0s}),
 *       and healing the wielder {@code 4.0f} HP (2 hearts).</li>
 *   <li><b>Natural Timeout Shatter ({@code 44} ticks):</b> Light {@code 2.8}-block burst dealing {@code 8.0f}
 *       damage and healing {@code 1.5f} HP if at least one foe is struck, then discards after {@code 5} ticks.</li>
 *   <li><b>Strict Safety:</b> 100% Server-side combat, ZERO {@code net.minecraft.client.*} imports,
 *       ZERO block breaks, ZERO fire/cobweb placement, ZERO 2D floor circles.</li>
 * </ul>
 */
public class CatacombSoulWeaverCageEntity extends Entity implements GeoEntity {
	public static final int STATE_ERUPT   = 0;
	public static final int STATE_HOLD    = 1;
	public static final int STATE_SHATTER = 2;

	public static final int HOLD_DURATION_TICKS      = 44;   // 2.2 seconds
	public static final int EARLY_DETONATE_MIN_TICKS = 4;    // Prevent same-frame cast/hit detonation
	public static final int SHATTER_DURATION_TICKS   = 5;    // 0.25s shatter animation before discard
	public static final double GROUND_TRIGGER_RADIUS = 2.0;  // Auto-lock enemy stepping into empty cage

	public static final float INITIAL_SNAP_DAMAGE    = 4.0f;
	public static final float EARLY_BLAST_DAMAGE     = 16.0f;
	public static final double EARLY_BLAST_RADIUS    = 3.5;
	public static final float EARLY_BLAST_HEAL       = 4.0f;
	public static final float TIMEOUT_BLAST_DAMAGE   = 8.0f;
	public static final double TIMEOUT_BLAST_RADIUS  = 2.8;
	public static final float TIMEOUT_BLAST_HEAL     = 1.5f;

	private static final RawAnimation ANIM_ERUPT =
		RawAnimation.begin().thenPlayAndHold("animation.catacomb_soul_weaver_cage.erupt");
	private static final RawAnimation ANIM_HOLD =
		RawAnimation.begin().thenLoop("animation.catacomb_soul_weaver_cage.hold");
	private static final RawAnimation ANIM_SHATTER =
		RawAnimation.begin().thenPlayAndHold("animation.catacomb_soul_weaver_cage.shatter");

	private static final EntityDataAccessor<Integer> DATA_STATE =
		SynchedEntityData.defineId(CatacombSoulWeaverCageEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_SCALE =
		SynchedEntityData.defineId(CatacombSoulWeaverCageEntity.class, EntityDataSerializers.FLOAT);

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	@Nullable
	private UUID trappedTargetUuid;
	private double anchorX;
	private double anchorY;
	private double anchorZ;
	private int ageTicks = 0;
	private int shatterTicks = 0;
	private boolean initialSnapApplied = false;
	private boolean detonated = false;

	public CatacombSoulWeaverCageEntity(EntityType<? extends CatacombSoulWeaverCageEntity> entityType, Level level) {
		super(entityType, level);
		this.noPhysics = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	public static CatacombSoulWeaverCageEntity create(
		ServerLevel level,
		LivingEntity owner,
		@Nullable LivingEntity target,
		Vec3 spawnPos
	) {
		CatacombSoulWeaverCageEntity cage = new CatacombSoulWeaverCageEntity(ModEntities.CATACOMB_SOUL_WEAVER_CAGE, level);
		cage.ownerUuid = owner.getUUID();
		if (target != null && target.isAlive()) {
			cage.trappedTargetUuid = target.getUUID();
			cage.anchorX = target.getX();
			cage.anchorY = target.getY();
			cage.anchorZ = target.getZ();
			cage.setCageScale(computeScaleFor(target));
		} else {
			cage.trappedTargetUuid = null;
			cage.anchorX = spawnPos.x;
			cage.anchorY = spawnPos.y;
			cage.anchorZ = spawnPos.z;
			cage.setCageScale(1.0f);
		}
		cage.setPos(cage.anchorX, cage.anchorY, cage.anchorZ);
		cage.setYRot(owner.getYRot());
		cage.setCageState(STATE_ERUPT);
		return cage;
	}

	private static float computeScaleFor(LivingEntity target) {
		float widthScale = target.getBbWidth() / 1.10f;
		float heightScale = target.getBbHeight() / 2.00f;
		return Mth.clamp(Math.max(widthScale, heightScale), 0.95f, 2.25f);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_STATE, STATE_ERUPT);
		builder.define(DATA_SCALE, 1.0f);
	}

	public int getCageState() {
		return this.entityData.get(DATA_STATE);
	}

	public void setCageState(int state) {
		this.entityData.set(DATA_STATE, state);
	}

	public float getCageScale() {
		return this.entityData.get(DATA_SCALE);
	}

	public void setCageScale(float scale) {
		this.entityData.set(DATA_SCALE, scale);
	}

	@Nullable
	public UUID getOwnerUuid() {
		return this.ownerUuid;
	}

	@Nullable
	public UUID getTrappedTargetUuid() {
		return this.trappedTargetUuid;
	}

	public boolean isActivelyTrapping(UUID attackerUuid, LivingEntity struckTarget) {
		if (this.detonated || this.isRemoved() || this.ageTicks < EARLY_DETONATE_MIN_TICKS) {
			return false;
		}
		if (this.ownerUuid == null || !this.ownerUuid.equals(attackerUuid)) {
			return false;
		}
		if (this.trappedTargetUuid != null && this.trappedTargetUuid.equals(struckTarget.getUUID())) {
			return true;
		}
		// Also detonate if an enemy is squarely inside a ground-placed cage when struck
		return this.position().distanceToSqr(struckTarget.position()) <= (GROUND_TRIGGER_RADIUS * GROUND_TRIGGER_RADIUS);
	}

	@Nullable
	public static CatacombSoulWeaverCageEntity findActiveCageFor(
		ServerLevel level,
		UUID attackerUuid,
		LivingEntity struckTarget
	) {
		List<CatacombSoulWeaverCageEntity> nearby = level.getEntitiesOfClass(
			CatacombSoulWeaverCageEntity.class,
			struckTarget.getBoundingBox().inflate(5.5),
			cage -> cage.isActivelyTrapping(attackerUuid, struckTarget)
		);
		return nearby.isEmpty() ? null : nearby.get(0);
	}

	public static boolean isValidEnemy(LivingEntity candidate, @Nullable LivingEntity owner) {
		if (!candidate.isAlive() || candidate == owner) {
			return false;
		}
		if (candidate instanceof Player p && (p.isCreative() || p.isSpectator())) {
			return false;
		}
		if (owner != null) {
			if (owner.isAlliedTo(candidate)) {
				return false;
			}
			if (candidate instanceof OwnableEntity ownable && owner.getUUID().equals(ownable.getOwnerUUID())) {
				return false;
			}
			if (candidate instanceof CryptMawSoulHoundEntity) {
				return false;
			}
		}
		return true;
	}

	@Nullable
	private LivingEntity resolveOwner(ServerLevel sl) {
		if (this.ownerUuid == null) {
			return null;
		}
		Entity e = sl.getEntity(this.ownerUuid);
		return e instanceof LivingEntity living ? living : null;
	}

	@Nullable
	private LivingEntity resolveTrappedTarget(ServerLevel sl) {
		if (this.trappedTargetUuid == null) {
			return null;
		}
		Entity e = sl.getEntity(this.trappedTargetUuid);
		return (e instanceof LivingEntity living && living.isAlive()) ? living : null;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide || !(this.level() instanceof ServerLevel sl)) {
			return;
		}

		// Shatter animation countdown before clean discard
		if (this.detonated) {
			this.shatterTicks++;
			if (this.shatterTicks >= SHATTER_DURATION_TICKS) {
				this.discard();
			}
			return;
		}

		this.ageTicks++;
		if (this.ageTicks >= 5 && this.getCageState() == STATE_ERUPT) {
			this.setCageState(STATE_HOLD);
		}

		LivingEntity owner = this.resolveOwner(sl);
		LivingEntity target = this.resolveTrappedTarget(sl);

		// If placed on ground without a locked target, snare the first valid enemy stepping within 2.0b!
		if (this.trappedTargetUuid == null) {
			if (!this.initialSnapApplied) {
				this.initialSnapApplied = true;
				this.playSnapSound(sl, this.position());
			}
			AABB trapBox = AABB.ofSize(this.position().add(0.0, 1.0, 0.0), GROUND_TRIGGER_RADIUS * 2.0, 2.4, GROUND_TRIGGER_RADIUS * 2.0);
			List<LivingEntity> stepped = sl.getEntitiesOfClass(
				LivingEntity.class,
				trapBox,
				e -> isValidEnemy(e, owner) && e.position().distanceToSqr(this.position()) <= GROUND_TRIGGER_RADIUS * GROUND_TRIGGER_RADIUS
			);
			if (!stepped.isEmpty()) {
				target = stepped.get(0);
				this.trappedTargetUuid = target.getUUID();
				this.anchorX = target.getX();
				this.anchorY = target.getY();
				this.anchorZ = target.getZ();
				this.setPos(this.anchorX, this.anchorY, this.anchorZ);
				this.setCageScale(computeScaleFor(target));
				this.applyInitialSnapDamage(sl, owner, target);
			}
		} else if (!this.initialSnapApplied) {
			this.initialSnapApplied = true;
			if (target != null) {
				this.applyInitialSnapDamage(sl, owner, target);
			} else {
				this.playSnapSound(sl, this.position());
			}
		}

		// Maintain snare on trapped target
		if (target != null) {
			double kbResist = Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
			if (kbResist >= 0.55) {
				// Respect Boss knockback immunity: move the bone cage smoothly to embrace the Boss!
				this.anchorX = target.getX();
				this.anchorY = target.getY();
				this.anchorZ = target.getZ();
				this.setPos(this.anchorX, this.anchorY, this.anchorZ);
			} else {
				// Gently tether regular enemies back inside the cage center if they try to escape
				double dx = this.anchorX - target.getX();
				double dz = this.anchorZ - target.getZ();
				double horizDist = Math.hypot(dx, dz);
				if (horizDist > 0.35 && horizDist < 5.5) {
					double pull = Math.min(0.42, horizDist * 0.32) * (1.0 - kbResist * 0.4);
					Vec3 curV = target.getDeltaMovement();
					target.setDeltaMovement(
						curV.x * 0.25 + (dx / horizDist) * pull,
						Math.min(curV.y, 0.04),
						curV.z * 0.25 + (dz / horizDist) * pull
					);
					target.hurtMarked = true;
				} else if (horizDist >= 5.5) {
					// If target teleported (e.g. Enderman), re-anchor cleanly onto them
					this.anchorX = target.getX();
					this.anchorY = target.getY();
					this.anchorZ = target.getZ();
				}
				this.setPos(this.anchorX, target.getY(), this.anchorZ);
			}

			// Continuous Slowness V (10t) + Wither II (3.5s) while imprisoned
			target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 4, false, true, true));
			if (this.ageTicks % 5 == 1) {
				target.addEffect(new MobEffectInstance(MobEffects.WITHER, 70, 1, false, true, true));
			}
		} else if (this.trappedTargetUuid != null) {
			// Locked target died mid-snare -> shatter naturally right away!
			this.triggerTimeoutDetonation(sl, owner);
			return;
		}

		// Aerial spiraling Soul-Fire & Soul particles rising around the 3D cage ribs (ZERO floor rings!)
		if (this.ageTicks % 2 == 0) {
			double ang = this.ageTicks * 0.42;
			double rad = 0.92 * this.getCageScale();
			double py = this.getY() + 0.55 + ((this.ageTicks % 16) / 16.0) * (1.45 * this.getCageScale());
			for (int s = 0; s < 2; s++) {
				double a = ang + s * Math.PI;
				double px = this.getX() + Math.cos(a) * rad;
				double pz = this.getZ() + Math.sin(a) * rad;
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, px, py, pz, 1, 0.04, 0.06, 0.04, 0.015);
			}
			if (this.ageTicks % 4 == 0) {
				sl.sendParticles(ParticleTypes.SOUL, this.getX(), this.getY() + 1.15 * this.getCageScale(), this.getZ(), 1, 0.35, 0.35, 0.35, 0.02);
			}
		}

		// Natural timeout shatter after 2.2s (44 ticks)
		if (this.ageTicks >= HOLD_DURATION_TICKS) {
			this.triggerTimeoutDetonation(sl, owner);
		}
	}

	private void playSnapSound(ServerLevel sl, Vec3 pos) {
		sl.playSound(null, pos.x, pos.y + 1.0, pos.z, SoundEvents.SKELETON_HURT, SoundSource.PLAYERS, 1.00f, 0.60f);
		sl.playSound(null, pos.x, pos.y + 1.0, pos.z, SoundEvents.BONE_BLOCK_PLACE, SoundSource.PLAYERS, 1.10f, 0.80f);
	}

	private void applyInitialSnapDamage(ServerLevel sl, @Nullable LivingEntity owner, LivingEntity target) {
		this.playSnapSound(sl, target.position());
		target.hurt(
			owner != null ? this.damageSources().indirectMagic(this, owner) : this.damageSources().magic(),
			INITIAL_SNAP_DAMAGE
		);
		target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 4, false, true, true));
		target.addEffect(new MobEffectInstance(MobEffects.WITHER, 70, 1, false, true, true));
		sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 10, 0.45, 0.45, 0.45, 0.06);
	}

	/**
	 * Combo Early Detonation triggered when the owner slashes the caged target with
	 * {@link com.chroniclekeeps.item.CatacombSoulWeaverCleaverItem}.
	 */
	public boolean triggerEarlyDetonation(LivingEntity detonator) {
		if (this.detonated || this.isRemoved() || !(this.level() instanceof ServerLevel sl)) {
			return false;
		}
		if (this.ageTicks < EARLY_DETONATE_MIN_TICKS) {
			return false;
		}
		this.detonated = true;
		this.shatterTicks = 0;
		this.setCageState(STATE_SHATTER);

		Vec3 center = this.position().add(0.0, 1.0 * this.getCageScale(), 0.0);
		AABB blastBox = AABB.ofSize(center, EARLY_BLAST_RADIUS * 2.0, EARLY_BLAST_RADIUS * 1.6, EARLY_BLAST_RADIUS * 2.0);
		List<LivingEntity> victims = sl.getEntitiesOfClass(
			LivingEntity.class,
			blastBox,
			e -> isValidEnemy(e, detonator) && e.position().add(0.0, e.getBbHeight() * 0.5, 0.0).distanceToSqr(center) <= EARLY_BLAST_RADIUS * EARLY_BLAST_RADIUS
		);

		for (LivingEntity victim : victims) {
			// Bypass the melee swing's instant invulnerableTime cleanly so the 16.0f detonation ALWAYS lands!
			int prevInvuln = victim.invulnerableTime;
			victim.invulnerableTime = 0;
			victim.hurt(this.damageSources().indirectMagic(this, detonator), EARLY_BLAST_DAMAGE);
			victim.invulnerableTime = Math.max(victim.invulnerableTime, prevInvuln);

			victim.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1, false, true, true));
			victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2, false, true, true));

			// Crisp light outward radial shudder (never breaks blocks)
			double dx = victim.getX() - center.x;
			double dz = victim.getZ() - center.z;
			double h = Math.hypot(dx, dz);
			double kbResist = Mth.clamp(victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 0.90);
			if (h > 1.0E-4) {
				double push = 0.36 * (1.0 - kbResist);
				victim.setDeltaMovement(victim.getDeltaMovement().add((dx / h) * push, 0.18 * (1.0 - kbResist), (dz / h) * push));
				victim.hurtMarked = true;
			}
		}

		// Soul-siphon heal: +4.0 HP (2 hearts) to detonator immediately!
		if (detonator.isAlive()) {
			detonator.heal(EARLY_BLAST_HEAL);
		}

		// Signature bone-shatter & soul-detonation audio trio
		sl.playSound(null, center.x, center.y, center.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.15f, 0.70f);
		sl.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.65f, 1.15f);
		sl.playSound(null, center.x, center.y, center.z, SoundEvents.WITHER_AMBIENT, SoundSource.PLAYERS, 0.45f, 1.05f);

		// Crisp aerial soul-fire explosion particles (ZERO floor circles, ZERO block changes!)
		sl.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y, center.z, 2, 0.40, 0.35, 0.40, 0.0);
		sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, center.x, center.y, center.z, 24, 0.95, 0.70, 0.95, 0.14);
		sl.sendParticles(ParticleTypes.SOUL, center.x, center.y + 0.15, center.z, 12, 0.85, 0.65, 0.85, 0.08);
		return true;
	}

	private void triggerTimeoutDetonation(ServerLevel sl, @Nullable LivingEntity owner) {
		if (this.detonated) {
			return;
		}
		this.detonated = true;
		this.shatterTicks = 0;
		this.setCageState(STATE_SHATTER);

		Vec3 center = this.position().add(0.0, 0.95 * this.getCageScale(), 0.0);
		AABB blastBox = AABB.ofSize(center, TIMEOUT_BLAST_RADIUS * 2.0, TIMEOUT_BLAST_RADIUS * 1.5, TIMEOUT_BLAST_RADIUS * 2.0);
		List<LivingEntity> victims = sl.getEntitiesOfClass(
			LivingEntity.class,
			blastBox,
			e -> isValidEnemy(e, owner) && e.position().add(0.0, e.getBbHeight() * 0.5, 0.0).distanceToSqr(center) <= TIMEOUT_BLAST_RADIUS * TIMEOUT_BLAST_RADIUS
		);

		int hitCount = 0;
		for (LivingEntity victim : victims) {
			boolean hurt = victim.hurt(
				owner != null ? this.damageSources().indirectMagic(this, owner) : this.damageSources().magic(),
				TIMEOUT_BLAST_DAMAGE
			);
			if (hurt) {
				hitCount++;
			}
		}

		if (hitCount > 0 && owner != null && owner.isAlive()) {
			owner.heal(TIMEOUT_BLAST_HEAL);
		}

		sl.playSound(null, center.x, center.y, center.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.90f, 0.85f);
		sl.playSound(null, center.x, center.y, center.z, SoundEvents.BONE_BLOCK_BREAK, SoundSource.PLAYERS, 1.00f, 0.75f);
		sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, center.x, center.y, center.z, 14, 0.70, 0.55, 0.70, 0.10);
		sl.sendParticles(ParticleTypes.SOUL, center.x, center.y + 0.10, center.z, 7, 0.65, 0.50, 0.65, 0.05);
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
	public boolean canBeCollidedWith() {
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
		if (tag.hasUUID("TrappedTarget")) {
			this.trappedTargetUuid = tag.getUUID("TrappedTarget");
		}
		this.anchorX = tag.getDouble("AnchorX");
		this.anchorY = tag.getDouble("AnchorY");
		this.anchorZ = tag.getDouble("AnchorZ");
		this.ageTicks = tag.getInt("AgeTicks");
		this.shatterTicks = tag.getInt("ShatterTicks");
		this.initialSnapApplied = tag.getBoolean("InitialSnapApplied");
		this.detonated = tag.getBoolean("Detonated");
		if (tag.contains("CageState")) {
			this.setCageState(tag.getInt("CageState"));
		}
		if (tag.contains("CageScale")) {
			this.setCageScale(tag.getFloat("CageScale"));
		}
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		if (this.ownerUuid != null) {
			tag.putUUID("Owner", this.ownerUuid);
		}
		if (this.trappedTargetUuid != null) {
			tag.putUUID("TrappedTarget", this.trappedTargetUuid);
		}
		tag.putDouble("AnchorX", this.anchorX);
		tag.putDouble("AnchorY", this.anchorY);
		tag.putDouble("AnchorZ", this.anchorZ);
		tag.putInt("AgeTicks", this.ageTicks);
		tag.putInt("ShatterTicks", this.shatterTicks);
		tag.putBoolean("InitialSnapApplied", this.initialSnapApplied);
		tag.putBoolean("Detonated", this.detonated);
		tag.putInt("CageState", this.getCageState());
		tag.putFloat("CageScale", this.getCageScale());
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "cage_controller", 1, state -> {
			int cageState = this.getCageState();
			if (cageState == STATE_SHATTER) {
				return state.setAndContinue(ANIM_SHATTER);
			}
			if (cageState == STATE_HOLD) {
				return state.setAndContinue(ANIM_HOLD);
			}
			return state.setAndContinue(ANIM_ERUPT);
		}));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


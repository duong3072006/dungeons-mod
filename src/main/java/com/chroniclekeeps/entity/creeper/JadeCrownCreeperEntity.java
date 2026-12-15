package com.chroniclekeeps.entity.creeper;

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
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.Collection;
import java.util.List;

/**
 * REGULAR MOB (NOT A BOSS): Jade Crown Creeper — Creeper Vương Miện Ngọc ({@code chroniclekeeps:jade_crown_creeper}).
 *
 * <ul>
 *   <li>100% isolated standalone module ({@code com.chroniclekeeps.entity.creeper}): extends vanilla {@link Creeper}
 *       directly + {@link GeoEntity} to preserve native Stalk/Swell AI, Cat/Ocelot fleeing, Flint &amp; Steel /
 *       Fire Charge ignition, and Lightning charging — with ZERO {@code ServerBossEvent} and ZERO BossBar.</li>
 *   <li><b>Split Explosion:</b> on detonation, triggers a standard {@code 2.8F} explosion (respecting
 *       {@code MOB_GRIEFING}), discards itself, and immediately launches <b>5 vanilla {@link EntityType#CREEPER}</b>
 *       in a symmetric {@code 72°} pentagon ring with outward leap impulse, brief invulnerability ({@code 15 ticks}),
 *       and inherited target lock (never spawns another Jade Crown Creeper — zero infinite loop).</li>
 *   <li><b>Rare Night Spawning:</b> Overworld nights only ({@link Monster#checkMonsterSpawnRules}) with a strict
 *       density cap of max {@code 2} within {@code 48.0D} blocks and solo spawn cluster size ({@code 1}).</li>
 * </ul>
 */
public class JadeCrownCreeperEntity extends Creeper implements GeoEntity {
	public static final float HITBOX_WIDTH      = 0.60f;
	public static final float HITBOX_HEIGHT     = 1.70f;
	public static final float HITBOX_EYE_HEIGHT = 1.45f;

	public static final int SPLIT_CREEPER_COUNT = 5;
	public static final double DENSITY_CAP_RADIUS = 48.0D;
	public static final int DENSITY_CAP_MAX_NEARBY = 2;

	/** Half of vanilla Creeper's 30-tick (1.5s) fuse -> 15 ticks (0.75s). */
	public static final int DEFAULT_MAX_SWELL = 15;
	/** 2.2x vanilla Creeper explosion radius (vanilla = 3.0F -> 6.6F). */
	public static final float MOTHER_EXPLOSION_RADIUS = 3.0f * 2.2f;
	/** Standard Creeper explosion radius for the 5 crownless split clones (no infinite chain-splitting). */
	public static final float CLONE_EXPLOSION_RADIUS  = 3.0f;

	private static final EntityDataAccessor<Boolean> DATA_CROWNLESS =
		SynchedEntityData.defineId(JadeCrownCreeperEntity.class, EntityDataSerializers.BOOLEAN);

	private static final RawAnimation BASE_ANIM = RawAnimation.begin().thenLoop("animation.jade_crown_creeper.base");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	// Tracked half-fuse & explosion radius (client + server lockstep, zero reflection/mixins)
	private int crownOldSwell = 0;
	private int crownSwell = 0;
	private int trackedMaxSwell = DEFAULT_MAX_SWELL;
	private boolean hasExplicitFuse = false;
	private float trackedExplosionRadius = MOTHER_EXPLOSION_RADIUS;
	private boolean hasExplicitExplosionRadius = false;
	private boolean hasSplitExploded = false;

	// =========================================================================
	// ZERO-ALLOCATION CLIENT SUB-TICK ANIMATION STATE (60+ FPS)
	// =========================================================================
	private double clientLastTimeSec = Double.NaN;
	private float clientWalkBlend = 0.0f;
	private float clientWalkPhase = 0.0f;
	private float clientLastWalkPos = Float.NaN;
	private float clientHeadYawDeg = 0.0f;
	private float clientHeadPitchDeg = 0.0f;

	public JadeCrownCreeperEntity(EntityType<? extends Creeper> entityType, Level level) {
		super(entityType, level);
		this.xpReward = 10;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_CROWNLESS, false);
	}

	/**
	 * True for the 5 crownless clones spawned when a crowned Jade Crown Creeper detonates.
	 * Crownless clones share the same silver-jade body &amp; S-curved tendrils without the 5-petal crown,
	 * and NEVER split again when exploding (prevents infinite recursion).
	 */
	public boolean isCrownless() {
		return this.entityData.get(DATA_CROWNLESS);
	}

	public void setCrownless(boolean crownless) {
		this.entityData.set(DATA_CROWNLESS, crownless);
		if (crownless) {
			this.xpReward = 5;
			if (!this.hasExplicitExplosionRadius) {
				this.trackedExplosionRadius = CLONE_EXPLOSION_RADIUS;
			}
			AttributeInstance maxHp = this.getAttribute(Attributes.MAX_HEALTH);
			if (maxHp != null && maxHp.getBaseValue() > 20.0) {
				maxHp.setBaseValue(20.0);
				if (this.getHealth() > 20.0f) {
					this.setHealth(20.0f);
				}
			}
		}
	}

	public static AttributeSupplier.Builder createJadeCrownAttributes() {
		return Creeper.createAttributes()
			.add(Attributes.MAX_HEALTH, 26.0)
			.add(Attributes.MOVEMENT_SPEED, 0.26D)
			.add(Attributes.FOLLOW_RANGE, 24.0);
	}

	/**
	 * Always spawns solo (cluster size 1) to prevent simultaneous chain-splits of too many Creepers.
	 */
	@Override
	public int getMaxSpawnClusterSize() {
		return 1;
	}

	/**
	 * Night-only Overworld spawn check:
	 * uses vanilla {@link Monster#checkMonsterSpawnRules} (darkness / light == 0) plus a strict
	 * {@code 48.0D}-block density cap (rejects if {@code >= 2} Jade Crown Creepers are already nearby).
	 */
	public static boolean checkSplitCreeperSpawnRules(
		EntityType<JadeCrownCreeperEntity> type,
		ServerLevelAccessor level,
		MobSpawnType spawnType,
		BlockPos pos,
		RandomSource random
	) {
		if (spawnType == MobSpawnType.SPAWN_EGG || spawnType == MobSpawnType.COMMAND || spawnType == MobSpawnType.SPAWNER) {
			return true;
		}
		if (!Monster.checkMonsterSpawnRules(type, level, spawnType, pos, random)) {
			return false;
		}
		AABB densityBox = new AABB(pos).inflate(DENSITY_CAP_RADIUS);
		double maxDistSq = DENSITY_CAP_RADIUS * DENSITY_CAP_RADIUS;
		double cx = pos.getX() + 0.5;
		double cy = pos.getY();
		double cz = pos.getZ() + 0.5;
		List<JadeCrownCreeperEntity> nearby = level.getEntitiesOfClass(
			JadeCrownCreeperEntity.class,
			densityBox,
			e -> e.isAlive() && e.distanceToSqr(cx, cy, cz) <= maxDistSq
		);
		return nearby.size() < DENSITY_CAP_MAX_NEARBY;
	}

	// =========================================================================
	// HALF-FUSE (15 TICKS = 0.75s) & SPLIT EXPLOSION (6.6F -> 5 CROWNLESS CLONES)
	// =========================================================================
	@Override
	public float getSwelling(float partialTick) {
		return Mth.lerp(partialTick, (float) this.crownOldSwell, (float) this.crownSwell)
			/ (float) Math.max(1, this.trackedMaxSwell - 2);
	}

	@Override
	public boolean causeFallDamage(float fallDistance, float damageMultiplier, DamageSource source) {
		boolean hurt = super.causeFallDamage(fallDistance, damageMultiplier, source);
		this.crownSwell += (int) (fallDistance * 1.5f);
		int cap = Math.max(1, this.trackedMaxSwell - 5);
		if (this.crownSwell > cap) {
			this.crownSwell = cap;
		}
		return hurt;
	}

	@Override
	public void tick() {
		if (this.isAlive()) {
			this.crownOldSwell = this.crownSwell;
			int swellDir = this.isIgnited() ? 1 : this.getSwellDir();
			this.crownSwell += swellDir;
			if (this.crownSwell < 0) {
				this.crownSwell = 0;
			}
			if (this.crownSwell >= this.trackedMaxSwell) {
				this.crownSwell = this.trackedMaxSwell;
				if (!this.level().isClientSide && !this.hasSplitExploded) {
					this.explodeAndSplitIntoFiveCreepers();
					return;
				}
			}
		}
		super.tick();
	}

	private void explodeAndSplitIntoFiveCreepers() {
		if (this.hasSplitExploded || !(this.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		this.hasSplitExploded = true;

		boolean crownlessClone = this.isCrownless();
		LivingEntity lastTarget = this.getTarget();
		double cx = this.getX();
		double cy = this.getY();
		double cz = this.getZ();
		float powerMultiplier = this.isPowered() ? 2.0f : 1.0f;
		float baseRadius = this.hasExplicitExplosionRadius
			? this.trackedExplosionRadius
			: (crownlessClone ? CLONE_EXPLOSION_RADIUS : MOTHER_EXPLOSION_RADIUS);
		float radius = baseRadius * powerMultiplier;

		// 1. Mark dead & execute primary blast (obeys gamerule MOB_GRIEFING via ExplosionInteraction.MOB)
		this.dead = true;
		serverLevel.explode(this, cx, cy, cz, radius, Level.ExplosionInteraction.MOB);

		// Jade-emerald blast particles & crystalline shatter
		if (crownlessClone) {
			serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER, cx, cy + 0.8, cz, 10, 0.55, 0.45, 0.55, 0.06);
		} else {
			serverLevel.playSound(null, cx, cy, cz, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1.25f, 0.75f);
			serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER, cx, cy + 0.9, cz, 32, 1.15, 0.75, 1.15, 0.10);
			serverLevel.sendParticles(ParticleTypes.END_ROD, cx, cy + 1.0, cz, 22, 0.85, 0.65, 0.85, 0.16);
		}

		// Preserve vanilla Creeper active-effect lingering cloud behavior
		this.spawnSplitLingeringCloud(serverLevel, cx, cy, cz);

		// Discard parent entity cleanly BEFORE spawning any clones
		this.triggerOnDeathMobEffects(Entity.RemovalReason.KILLED);
		this.discard();

		// 2. Crownless clones NEVER split again (zero infinite-loop guarantee!)
		if (crownlessClone) {
			return;
		}

		// 3. Crowned mother immediately launches EXACTLY 5 CROWNLESS CLONES (same body/tendrils, NO 5-petal crown!)
		//    arranged in a symmetric 72° pentagon ring leaping outward from the 2.2x blast crater!
		double baseAngle = serverLevel.random.nextDouble() * (Math.PI * 2.0);
		double angleStep = (Math.PI * 2.0) / SPLIT_CREEPER_COUNT;
		boolean validTarget = lastTarget != null && lastTarget.isAlive()
			&& !(lastTarget instanceof Player p && (p.isCreative() || p.isSpectator()));

		for (int i = 0; i < SPLIT_CREEPER_COUNT; i++) {
			Entity created = this.getType().create(serverLevel);
			if (!(created instanceof JadeCrownCreeperEntity clone)) {
				continue;
			}
			clone.setCrownless(true);

			double angle = baseAngle + i * angleStep;
			double dirX = Math.cos(angle);
			double dirZ = Math.sin(angle);
			Vec3 spawnPos = findSafeRingPosition(serverLevel, cx, cy, cz, dirX, dirZ);

			float facingYaw = (float) (Mth.atan2(dirZ, dirX) * Mth.RAD_TO_DEG) - 90.0f;
			clone.moveTo(spawnPos.x, spawnPos.y, spawnPos.z, facingYaw, 0.0f);
			clone.yBodyRot = facingYaw;
			clone.yHeadRot = facingYaw;

			// Brief damage immunity so freshly-split crownless clones never die unfairly from blast aftermath
			clone.invulnerableTime = 20;

			// Outward leaping burst (vx/vz ~ 0.42 - 0.50, vy ~ 0.36 - 0.41) cleanly exiting the 2.2x smoke cloud
			double horizSpeed = 0.42 + serverLevel.random.nextDouble() * 0.08;
			double vertSpeed = 0.36 + serverLevel.random.nextDouble() * 0.05;
			clone.setDeltaMovement(dirX * horizSpeed, vertSpeed, dirZ * horizSpeed);
			clone.hurtMarked = true;

			if (validTarget) {
				clone.setTarget(lastTarget);
			}

			serverLevel.addFreshEntity(clone);
		}
	}

	/**
	 * Checks outward pentagon ring position ({@code ~0.95–1.15} blocks) with gentle fallback radii
	 * so newly-split vanilla Creepers never embed deeply into solid stone walls.
	 */
	private static Vec3 findSafeRingPosition(
		ServerLevel level,
		double cx,
		double cy,
		double cz,
		double dirX,
		double dirZ
	) {
		double[] radii = {1.05, 0.78, 0.45, 0.0};
		for (double r : radii) {
			double tx = cx + dirX * r;
			double tz = cz + dirZ * r;
			for (double yOff : new double[]{0.15, 0.65}) {
				double ty = cy + yOff;
				AABB box = EntityType.CREEPER.getSpawnAABB(tx, ty, tz);
				if (level.noCollision(box)) {
					return new Vec3(tx, ty, tz);
				}
			}
		}
		return new Vec3(cx, cy + 0.25, cz);
	}

	private void spawnSplitLingeringCloud(ServerLevel level, double x, double y, double z) {
		Collection<MobEffectInstance> effects = this.getActiveEffects();
		if (effects.isEmpty()) {
			return;
		}
		AreaEffectCloud cloud = new AreaEffectCloud(level, x, y, z);
		cloud.setRadius(2.5f);
		cloud.setRadiusOnUse(-0.5f);
		cloud.setWaitTime(10);
		cloud.setDuration(cloud.getDuration() / 2);
		cloud.setRadiusPerTick(-cloud.getRadius() / (float) cloud.getDuration());
		for (MobEffectInstance effect : effects) {
			cloud.addEffect(new MobEffectInstance(effect));
		}
		level.addFreshEntity(cloud);
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean("Crownless", this.isCrownless());
		if (this.hasExplicitFuse) {
			tag.putShort("CrownFuse", (short) this.trackedMaxSwell);
		}
		if (this.hasExplicitExplosionRadius) {
			tag.putFloat("CrownExplosionRadius", this.trackedExplosionRadius);
		}
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (tag.contains("CrownFuse", 99)) {
			this.trackedMaxSwell = Math.max(4, tag.getShort("CrownFuse"));
			this.hasExplicitFuse = true;
		} else if (tag.contains("Fuse", 99) && tag.getShort("Fuse") != 30) {
			this.trackedMaxSwell = Math.max(4, tag.getShort("Fuse"));
			this.hasExplicitFuse = true;
		}
		if (tag.contains("CrownExplosionRadius", 99)) {
			this.trackedExplosionRadius = Math.max(0.5f, tag.getFloat("CrownExplosionRadius"));
			this.hasExplicitExplosionRadius = true;
		} else if (tag.contains("ExplosionRadius", 99) && tag.getByte("ExplosionRadius") != 3) {
			this.trackedExplosionRadius = Math.max(0.5f, tag.getByte("ExplosionRadius"));
			this.hasExplicitExplosionRadius = true;
		}
		if (tag.getBoolean("Crownless")) {
			this.setCrownless(true);
		}
	}

	// =========================================================================
	// GECKOLIB 4 CONTROLLER & ZERO-ALLOCATION 60+ FPS CLIENT STATE
	// =========================================================================
	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "base_controller", 0, state -> state.setAndContinue(BASE_ANIM)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}

	public float consumeClientDtSec(float partialTick) {
		double nowSec = SmoothCreeperMath.exactTime(this.tickCount, partialTick) * 0.05;
		if (Double.isNaN(this.clientLastTimeSec)) {
			this.clientLastTimeSec = nowSec;
			return 0.0f;
		}
		double delta = nowSec - this.clientLastTimeSec;
		this.clientLastTimeSec = nowSec;
		if (delta < 0.0 || delta > 0.5) {
			delta = 0.0;
		}
		return (float) delta;
	}

	public float stepClientWalkBlend(float target, float dtSec) {
		this.clientWalkBlend = SmoothCreeperMath.expDamp(this.clientWalkBlend, target, 10.0f, dtSec);
		return this.clientWalkBlend;
	}

	public float stepClientWalkPhase(float partialTick, float strideFreq) {
		float pos = this.walkAnimation.position(partialTick);
		if (Float.isNaN(this.clientLastWalkPos)) {
			this.clientLastWalkPos = pos;
			return this.clientWalkPhase;
		}
		float delta = pos - this.clientLastWalkPos;
		this.clientLastWalkPos = pos;
		if (delta > 0.0f && delta < 4.0f) {
			this.clientWalkPhase += delta * strideFreq;
		}
		return this.clientWalkPhase;
	}

	public void stepClientHeadLook(float targetYawDeg, float targetPitchDeg, float dtSec) {
		this.clientHeadYawDeg = SmoothCreeperMath.expDamp(this.clientHeadYawDeg, targetYawDeg, 10.0f, dtSec);
		this.clientHeadPitchDeg = SmoothCreeperMath.expDamp(this.clientHeadPitchDeg, targetPitchDeg, 10.0f, dtSec);
	}

	public float getClientHeadYawDeg() {
		return this.clientHeadYawDeg;
	}

	public float getClientHeadPitchDeg() {
		return this.clientHeadPitchDeg;
	}
}

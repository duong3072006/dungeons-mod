package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 3D GeckoLib Ancient Temple Stone Earth Spike ({@code chroniclekeeps:sentinel_earth_spike}) summoned by
 * {@link com.chroniclekeeps.item.SentinelGauntletsItem}.
 *
 * <ul>
 *   <li>Snaps cleanly to actual terrain floor within {@code ±3} blocks vertically (climbs stairs/slopes seamlessly).</li>
 *   <li>4-tick explosive Cubic Ease-Out eruption -> 10-tick hold -> 6-tick smooth retraction -> guaranteed {@code discard()}.</li>
 *   <li>Deals {@code 13.0} physical/seismic damage, launches targets skyward ({@code vy = +0.62}), and applies
 *       {@code Slowness II (2.0s)} within {@code 1.8} blocks while NEVER harming its caster or breaking any block.</li>
 *   <li>Strictly server-safe: ZERO {@code net.minecraft.client.*} imports, {@code shouldBeSaved() == false}.</li>
 * </ul>
 */
public class SentinelEarthSpikeEntity extends Entity implements GeoEntity {
	public static final float  SPIKE_DAMAGE     = 13.0f;
	public static final double HIT_RADIUS       = 1.8;
	public static final double LAUNCH_VY        = 0.62;
	public static final int    LIFETIME_TICKS   = 20; // 4t erupt + 10t hold + 6t retract

	private static final RawAnimation ANIM_ERUPT =
		RawAnimation.begin().thenPlayAndHold("animation.sentinel_earth_spike.erupt");

	private static final DustParticleOptions EMERALD_DUST =
		new DustParticleOptions(new Vector3f(0.13f, 0.98f, 0.53f), 1.15f);

	private static final EntityDataAccessor<Float> DATA_SCALE =
		SynchedEntityData.defineId(SentinelEarthSpikeEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_YAW =
		SynchedEntityData.defineId(SentinelEarthSpikeEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_WARMUP =
		SynchedEntityData.defineId(SentinelEarthSpikeEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_ERUPTED =
		SynchedEntityData.defineId(SentinelEarthSpikeEntity.class, EntityDataSerializers.BOOLEAN);

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	private int ownerEntityId = -1;
	private int activeAge = 0;
	private boolean damageDealt = false;
	private float radialPushX = 0.0f;
	private float radialPushZ = 0.0f;
	private final Set<UUID> hitEntities = new HashSet<>();

	public SentinelEarthSpikeEntity(EntityType<? extends SentinelEarthSpikeEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	/**
	 * Spawns a floor-snapped 3D Earth Spike. Returns {@code null} if no valid floor exists within ±3 blocks vertically.
	 */
	@Nullable
	public static SentinelEarthSpikeEntity spawnSnapped(
		ServerLevel level,
		LivingEntity caster,
		double x,
		double refY,
		double z,
		float yawDeg,
		float scale,
		int warmupTicks,
		float pushDirX,
		float pushDirZ
	) {
		double floorY = findTerrainFloorY(level, x, refY, z);
		if (Double.isNaN(floorY)) {
			return null;
		}
		SentinelEarthSpikeEntity spike = new SentinelEarthSpikeEntity(ModEntities.SENTINEL_EARTH_SPIKE, level);
		spike.setPos(x, floorY, z);
		spike.setYRot(yawDeg);
		spike.yRotO = yawDeg;
		spike.entityData.set(DATA_SCALE, Mth.clamp(scale, 0.65f, 1.65f));
		spike.entityData.set(DATA_YAW, yawDeg);
		spike.entityData.set(DATA_WARMUP, Math.max(0, warmupTicks));
		spike.entityData.set(DATA_ERUPTED, warmupTicks <= 0);
		spike.ownerUuid = caster.getUUID();
		spike.ownerEntityId = caster.getId();
		spike.radialPushX = pushDirX;
		spike.radialPushZ = pushDirZ;
		level.addFreshEntity(spike);
		return spike;
	}

	/**
	 * Scans ±3 blocks vertically around {@code refY} for a solid sturdy top surface with clear headroom above.
	 */
	public static double findTerrainFloorY(ServerLevel level, double x, double refY, double z) {
		int bx = Mth.floor(x);
		int bz = Mth.floor(z);
		int centerY = Mth.floor(refY);
		BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();

		// Prefer closest vertical match to caster height first: 0, +1, -1, +2, -2, +3, -3
		int[] dyOrder = {0, 1, -1, 2, -2, 3, -3};
		for (int dy : dyOrder) {
			int y = centerY + dy;
			mp.set(bx, y - 1, bz);
			BlockState below = level.getBlockState(mp);
			if (below.isAir() || !below.isFaceSturdy(level, mp, Direction.UP)) {
				continue;
			}
			BlockPos feet = new BlockPos(bx, y, bz);
			BlockState atFeet = level.getBlockState(feet);
			if (!atFeet.getCollisionShape(level, feet).isEmpty()) {
				continue;
			}
			// Also allow steps/slabs by reading actual top collision Y of supporting block
			double topY = (y - 1) + Math.max(0.0, below.getCollisionShape(level, mp).max(Direction.Axis.Y));
			return topY;
		}
		return Double.NaN;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_SCALE, 1.0f);
		builder.define(DATA_YAW, 0.0f);
		builder.define(DATA_WARMUP, 0);
		builder.define(DATA_ERUPTED, false);
	}

	public float getSpikeScale() { return this.entityData.get(DATA_SCALE); }
	public float getSpikeYaw()   { return this.entityData.get(DATA_YAW); }
	public int getWarmupTicks()  { return this.entityData.get(DATA_WARMUP); }
	public boolean hasErupted()  { return this.entityData.get(DATA_ERUPTED); }

	@Override
	public void tick() {
		super.tick();
		int warmup = this.getWarmupTicks();

		if (!this.level().isClientSide) {
			if (this.tickCount <= warmup) {
				// Pre-eruption ground fracture tremor spark (1 tick before erupting)
				if (this.tickCount == warmup && this.level() instanceof ServerLevel sl) {
					sl.sendParticles(EMERALD_DUST, this.getX(), this.getY() + 0.14, this.getZ(), 4, 0.35, 0.06, 0.35, 0.02);
				}
				return;
			}

			if (!this.hasErupted()) {
				this.entityData.set(DATA_ERUPTED, true);
			}
			this.activeAge++;

			if (!this.damageDealt && this.activeAge == 1 && this.level() instanceof ServerLevel sl) {
				this.damageDealt = true;
				triggerEruptionImpact(sl);
			}

			// Retracting dust burst at tick 15
			if (this.activeAge == 15 && this.level() instanceof ServerLevel sl) {
				sl.sendParticles(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSS_BLOCK.defaultBlockState()),
					this.getX(), this.getY() + 0.35, this.getZ(),
					7, 0.38, 0.25, 0.38, 0.08
				);
			}

			if (this.activeAge >= LIFETIME_TICKS) {
				this.discard();
			}
			return;
		}

		// Client-side: subtle rising emerald motes while spike is standing
		if (this.hasErupted() && this.tickCount % 3 == 0) {
			this.level().addParticle(
				EMERALD_DUST,
				this.getX() + (this.random.nextDouble() - 0.5) * 0.65,
				this.getY() + 0.4 + this.random.nextDouble() * 1.1 * this.getSpikeScale(),
				this.getZ() + (this.random.nextDouble() - 0.5) * 0.65,
				0.0, 0.06, 0.0
			);
		}
	}

	private void triggerEruptionImpact(ServerLevel sl) {
		float scale = this.getSpikeScale();
		// Punchy stone-fracture + crisp light seismic pop audio
		sl.playSound(null, this.getX(), this.getY(), this.getZ(),
			SoundEvents.DRIPSTONE_BLOCK_BREAK, SoundSource.PLAYERS, 1.05f, 0.65f + this.random.nextFloat() * 0.10f);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(),
			SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.45f, 1.30f + this.random.nextFloat() * 0.12f);

		// Burst of mossy temple bricks + emerald energy shards (ZERO block destruction!)
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSSY_STONE_BRICKS.defaultBlockState()),
			this.getX(), this.getY() + 0.45, this.getZ(),
			14, 0.42 * scale, 0.45 * scale, 0.42 * scale, 0.20
		);
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSS_BLOCK.defaultBlockState()),
			this.getX(), this.getY() + 0.35, this.getZ(),
			6, 0.38 * scale, 0.35 * scale, 0.38 * scale, 0.14
		);
		sl.sendParticles(
			EMERALD_DUST,
			this.getX(), this.getY() + 0.85 * scale, this.getZ(),
			8, 0.35 * scale, 0.55 * scale, 0.35 * scale, 0.06
		);

		LivingEntity caster = resolveCaster(sl);
		double hitR = HIT_RADIUS * Math.max(0.95, Math.min(1.25, scale));
		AABB box = new AABB(
			this.getX() - hitR, this.getY() - 0.5, this.getZ() - hitR,
			this.getX() + hitR, this.getY() + 2.8 * scale, this.getZ() + hitR
		);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !e.isSpectator());

		for (LivingEntity victim : victims) {
			// STRICTLY NEVER damage the caster (or caster's UUID)
			if (this.ownerUuid != null && this.ownerUuid.equals(victim.getUUID())) {
				continue;
			}
			if (caster != null && (victim == caster || victim.isAlliedTo(caster))) {
				continue;
			}
			double dx = victim.getX() - this.getX();
			double dz = victim.getZ() - this.getZ();
			if ((dx * dx + dz * dz) > (hitR + 0.35) * (hitR + 0.35)) {
				continue;
			}
			if (!this.hitEntities.add(victim.getUUID())) {
				continue;
			}

			DamageSource src;
			if (caster instanceof Player player) {
				src = sl.damageSources().playerAttack(player);
			} else if (caster != null) {
				src = sl.damageSources().mobAttack(caster);
			} else {
				src = sl.damageSources().magic();
			}

			// 13.0 damage (10.0 physical + 3.0 slight armor-piercing seismic shock) with player kill credit!
			boolean hit = victim.hurt(src, SPIKE_DAMAGE);
			if (hit) {
				// Light armor-piercing tremor bonus when target wears heavy armor (>= 10 armor)
				if (victim.getArmorValue() >= 10 && victim.isAlive()) {
					int prevInvuln = victim.invulnerableTime;
					victim.invulnerableTime = 0;
					victim.hurt(sl.damageSources().indirectMagic(this, caster), 2.5f);
					victim.invulnerableTime = prevInvuln;
				}
				victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1)); // Slowness II 2.0s

				double len = Math.hypot(dx, dz);
				double pushX = (Math.abs(this.radialPushX) > 0.01 || Math.abs(this.radialPushZ) > 0.01)
					? this.radialPushX * 0.42
					: (len > 0.05 ? (dx / len) * 0.28 : 0.0);
				double pushZ = (Math.abs(this.radialPushX) > 0.01 || Math.abs(this.radialPushZ) > 0.01)
					? this.radialPushZ * 0.42
					: (len > 0.05 ? (dz / len) * 0.28 : 0.0);
				Vec3 cur = victim.getDeltaMovement();
				victim.setDeltaMovement(cur.x * 0.45 + pushX, LAUNCH_VY, cur.z * 0.45 + pushZ);
				victim.hurtMarked = true;
			}
		}
	}

	@Nullable
	private LivingEntity resolveCaster(ServerLevel sl) {
		if (this.ownerEntityId >= 0) {
			Entity e = sl.getEntity(this.ownerEntityId);
			if (e instanceof LivingEntity le) {
				return le;
			}
		}
		if (this.ownerUuid != null) {
			Entity e = sl.getEntity(this.ownerUuid);
			if (e instanceof LivingEntity le) {
				return le;
			}
		}
		return null;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "erupt_controller", 0, state -> {
			if (!this.hasErupted()) {
				return PlayState.STOP;
			}
			return state.setAndContinue(ANIM_ERUPT);
		}));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}

	@Override public boolean isPickable() { return false; }
	@Override public boolean isPushable() { return false; }
	@Override public boolean canBeCollidedWith() { return false; }
	@Override public boolean isAttackable() { return false; }
	@Override public boolean ignoreExplosion(Explosion explosion) { return true; }
	@Override public boolean shouldBeSaved() { return false; }
	@Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 96.0 * 96.0; }
	@Override protected void readAdditionalSaveData(CompoundTag tag) {}
	@Override protected void addAdditionalSaveData(CompoundTag tag) {}
}


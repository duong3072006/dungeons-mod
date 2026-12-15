package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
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
 * 3D GeckoLib Faceted Amethyst Crystal Spike ({@code chroniclekeeps:amethyst_spike})
 * erupted by {@link AmethystArchonEntity}'s Skill 3 (Địa Chấn Gai Thạch Anh).
 *
 * <ul>
 *   <li>Auto-snaps to sturdy floor surface within {@code ±3} blocks vertically (ZERO block destruction).</li>
 *   <li>During warmup telegraph ({@code 0.6s / 12t}): emits ONLY physical Basalt, Calcite &amp; Amethyst stone
 *       rubble churning upward from the floor (ZERO floor magic circles!).</li>
 *   <li>Erupts violently for {@code 15.0} damage + vertical launch ({@code vy = +0.58}), holds briefly,
 *       then shatters into amethyst block chunks when despawning.</li>
 * </ul>
 */
public class AmethystSpikeEntity extends Entity implements GeoEntity {
	public static final float  SPIKE_DAMAGE   = 15.0f;
	public static final double HIT_RADIUS     = 1.55;
	public static final double LAUNCH_VY      = 0.58;
	public static final int    LIFETIME_TICKS = 22; // 4t erupt + 12t hold + 6t shatter/retract

	private static final RawAnimation ANIM_ERUPT =
		RawAnimation.begin().thenPlayAndHold("animation.amethyst_spike.erupt");

	private static final BlockParticleOption BASALT_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BASALT.defaultBlockState());
	private static final BlockParticleOption CALCITE_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CALCITE.defaultBlockState());
	private static final BlockParticleOption AMETHYST_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AMETHYST_BLOCK.defaultBlockState());

	private static final EntityDataAccessor<Float> DATA_SCALE =
		SynchedEntityData.defineId(AmethystSpikeEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_YAW =
		SynchedEntityData.defineId(AmethystSpikeEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_WARMUP =
		SynchedEntityData.defineId(AmethystSpikeEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_ERUPTED =
		SynchedEntityData.defineId(AmethystSpikeEntity.class, EntityDataSerializers.BOOLEAN);

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	private int ownerEntityId = -1;
	private int waveId = 0;
	private int activeAge = 0;
	private boolean damageDealt = false;
	private final Set<UUID> localHits = new HashSet<>();

	public AmethystSpikeEntity(EntityType<? extends AmethystSpikeEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	@Nullable
	public static AmethystSpikeEntity spawnSnapped(
		ServerLevel level,
		LivingEntity caster,
		double x,
		double refY,
		double z,
		float yawDeg,
		float scale,
		int warmupTicks,
		int waveId
	) {
		double floorY = findFloorY(level, x, refY, z);
		if (Double.isNaN(floorY)) {
			return null;
		}
		AmethystSpikeEntity spike = new AmethystSpikeEntity(ModEntities.AMETHYST_SPIKE, level);
		spike.setPos(x, floorY, z);
		spike.setYRot(yawDeg);
		spike.yRotO = yawDeg;
		spike.entityData.set(DATA_SCALE, Mth.clamp(scale, 0.70f, 1.85f));
		spike.entityData.set(DATA_YAW, yawDeg);
		spike.entityData.set(DATA_WARMUP, Math.max(0, warmupTicks));
		spike.entityData.set(DATA_ERUPTED, warmupTicks <= 0);
		spike.ownerUuid = caster.getUUID();
		spike.ownerEntityId = caster.getId();
		spike.waveId = waveId;
		level.addFreshEntity(spike);
		return spike;
	}

	public static double findFloorY(ServerLevel level, double x, double refY, double z) {
		int bx = Mth.floor(x);
		int bz = Mth.floor(z);
		int baseY = Mth.floor(refY);
		BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
		int[] dyOrder = {0, 1, -1, 2, -2, 3, -3};
		for (int dy : dyOrder) {
			int y = baseY + dy;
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
			double topY = (y - 1) + Math.max(0.0, below.getCollisionShape(level, mp).max(Direction.Axis.Y));
			return topY;
		}
		return Double.NaN;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_SCALE, 1.0f);
		builder.define(DATA_YAW, 0.0f);
		builder.define(DATA_WARMUP, 12);
		builder.define(DATA_ERUPTED, false);
	}

	public float getSpikeScale() {
		return this.entityData.get(DATA_SCALE);
	}

	public float getSpikeYaw() {
		return this.entityData.get(DATA_YAW);
	}

	public boolean hasErupted() {
		return this.entityData.get(DATA_ERUPTED);
	}

	@Nullable
	private LivingEntity resolveOwner(ServerLevel level) {
		if (this.ownerEntityId >= 0) {
			Entity e = level.getEntity(this.ownerEntityId);
			if (e instanceof LivingEntity le) {
				return le;
			}
		}
		if (this.ownerUuid != null) {
			Entity e = level.getEntity(this.ownerUuid);
			if (e instanceof LivingEntity le) {
				return le;
			}
		}
		return null;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide) {
			return;
		}
		ServerLevel sl = (ServerLevel) this.level();

		// Cleanly shatter if boss died before eruption completes
		LivingEntity owner = resolveOwner(sl);
		if (this.ownerUuid != null && (owner == null || !owner.isAlive() || owner.isRemoved())) {
			shatterAndDiscard(sl);
			return;
		}

		int warmup = this.entityData.get(DATA_WARMUP);
		if (warmup > 0) {
			this.entityData.set(DATA_WARMUP, warmup - 1);
			// Purely physical Basalt / Calcite / Amethyst rubble telegraph bubbling from floor (ZERO magic circles!)
			if (warmup % 2 == 0) {
				sl.sendParticles(BASALT_DEBRIS, this.getX(), this.getY() + 0.14, this.getZ(), 4, 0.42, 0.10, 0.42, 0.08);
				sl.sendParticles(CALCITE_DEBRIS, this.getX(), this.getY() + 0.18, this.getZ(), 3, 0.36, 0.12, 0.36, 0.06);
				sl.sendParticles(AMETHYST_DEBRIS, this.getX(), this.getY() + 0.22, this.getZ(), 2, 0.28, 0.16, 0.28, 0.07);
			}
			if (warmup == 1) {
				this.entityData.set(DATA_ERUPTED, true);
				onErupt(sl, owner);
			}
			return;
		}

		if (!this.entityData.get(DATA_ERUPTED)) {
			this.entityData.set(DATA_ERUPTED, true);
			onErupt(sl, owner);
		}

		this.activeAge++;
		if (!this.damageDealt && this.activeAge >= 1 && this.activeAge <= 4) {
			this.damageDealt = true;
			applyEruptionHit(sl, owner);
		}

		if (this.activeAge >= LIFETIME_TICKS) {
			shatterAndDiscard(sl);
		}
	}

	private void onErupt(ServerLevel sl, @Nullable LivingEntity owner) {
		sl.playSound(null, this.getX(), this.getY(), this.getZ(),
			SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1.05f, 0.85f + this.random.nextFloat() * 0.28f);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(),
			SoundEvents.BASALT_BREAK, SoundSource.HOSTILE, 0.85f, 0.72f + this.random.nextFloat() * 0.20f);
		sl.sendParticles(AMETHYST_DEBRIS, this.getX(), this.getY() + 0.85, this.getZ(), 14, 0.42, 0.65, 0.42, 0.18);
		sl.sendParticles(BASALT_DEBRIS, this.getX(), this.getY() + 0.35, this.getZ(), 10, 0.48, 0.28, 0.48, 0.14);
		sl.sendParticles(CALCITE_DEBRIS, this.getX(), this.getY() + 0.45, this.getZ(), 6, 0.38, 0.25, 0.38, 0.12);
		applyEruptionHit(sl, owner);
		this.damageDealt = true;
	}

	private void applyEruptionHit(ServerLevel sl, @Nullable LivingEntity attacker) {
		float sc = getSpikeScale();
		double r = HIT_RADIUS * sc;
		AABB hitBox = new AABB(
			this.getX() - r, this.getY() - 0.3, this.getZ() - r,
			this.getX() + r, this.getY() + 2.8 * sc, this.getZ() + r
		);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, hitBox);
		for (LivingEntity target : victims) {
			if (!target.isAlive() || target.isSpectator() || target == attacker) {
				continue;
			}
			if (target instanceof AmethystArchonEntity) {
				continue;
			}
			if (!this.localHits.add(target.getUUID())) {
				continue;
			}
			if (attacker instanceof AmethystArchonEntity boss && !boss.markSpikeWaveHit(this.waveId, target.getUUID())) {
				continue;
			}
			var src = (attacker != null)
				? this.damageSources().mobAttack(attacker)
				: this.damageSources().magic();
			if (target.hurt(src, SPIKE_DAMAGE)) {
				Vec3 away = target.position().subtract(this.position());
				Vec3 flat = new Vec3(away.x, 0.0, away.z);
				Vec3 push = flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(0.32) : Vec3.ZERO;
				Vec3 cur = target.getDeltaMovement();
				target.setDeltaMovement(cur.x + push.x, Math.max(cur.y, LAUNCH_VY), cur.z + push.z);
				target.hurtMarked = true;
			}
		}
	}

	private void shatterAndDiscard(ServerLevel sl) {
		sl.playSound(null, this.getX(), this.getY() + 0.8, this.getZ(),
			SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 0.70f, 1.15f + this.random.nextFloat() * 0.25f);
		sl.sendParticles(AMETHYST_DEBRIS, this.getX(), this.getY() + 0.95, this.getZ(), 12, 0.38, 0.55, 0.38, 0.14);
		sl.sendParticles(BASALT_DEBRIS, this.getX(), this.getY() + 0.35, this.getZ(), 6, 0.35, 0.22, 0.35, 0.08);
		this.discard();
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "erupt_ctrl", 0, state -> {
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

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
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


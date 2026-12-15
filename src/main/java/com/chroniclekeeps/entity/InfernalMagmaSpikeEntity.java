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
 * Terrain-hugging 3D GeckoLib Gilded Blackstone &amp; Molten Magma Spike
 * ({@code chroniclekeeps:infernal_magma_spike}) erupted by
 * {@link InfernalTuskBehemothEntity}'s Skill 3 (Địa Chấn Hỏa Ngục).
 *
 * <ul>
 *   <li>Scans strictly {@code ±3} blocks vertically for a sturdy surface without breaking or modifying any blocks.</li>
 *   <li>Purely physical blackstone debris + lava/flame sparks (ZERO floor magic circles).</li>
 *   <li>Deals eruption damage + upward launch + short 2.5s fire burn, immune to self-damage, and cleanly {@code discard()}s.</li>
 * </ul>
 */
public class InfernalMagmaSpikeEntity extends Entity implements GeoEntity {
	public static final float  SPIKE_DAMAGE   = 15.0f;
	public static final double HIT_RADIUS     = 1.45;
	public static final double LAUNCH_VY      = 0.64;
	public static final int    LIFETIME_TICKS = 27;

	private static final RawAnimation ANIM_ERUPT =
		RawAnimation.begin().thenPlayAndHold("animation.infernal_magma_spike.erupt");

	private static final BlockParticleOption BLACKSTONE_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLACKSTONE.defaultBlockState());
	private static final BlockParticleOption GILDED_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.GILDED_BLACKSTONE.defaultBlockState());

	private static final EntityDataAccessor<Float> DATA_SCALE =
		SynchedEntityData.defineId(InfernalMagmaSpikeEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_YAW =
		SynchedEntityData.defineId(InfernalMagmaSpikeEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_WARMUP =
		SynchedEntityData.defineId(InfernalMagmaSpikeEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_ERUPTED =
		SynchedEntityData.defineId(InfernalMagmaSpikeEntity.class, EntityDataSerializers.BOOLEAN);

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	private int ownerEntityId = -1;
	private int waveId = 0;
	private int activeAge = 0;
	private boolean damageDealt = false;
	private final Set<UUID> localHits = new HashSet<>();

	public InfernalMagmaSpikeEntity(EntityType<? extends InfernalMagmaSpikeEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	@Nullable
	public static InfernalMagmaSpikeEntity spawnSnapped(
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
		InfernalMagmaSpikeEntity spike = new InfernalMagmaSpikeEntity(ModEntities.INFERNAL_MAGMA_SPIKE, level);
		spike.setPos(x, floorY, z);
		spike.setYRot(yawDeg);
		spike.yRotO = yawDeg;
		spike.entityData.set(DATA_SCALE, Mth.clamp(scale, 0.70f, 2.20f));
		spike.entityData.set(DATA_YAW, yawDeg);
		spike.entityData.set(DATA_WARMUP, Math.max(0, warmupTicks));
		spike.entityData.set(DATA_ERUPTED, warmupTicks <= 0);
		spike.ownerUuid = caster.getUUID();
		spike.ownerEntityId = caster.getId();
		spike.waveId = waveId;
		level.addFreshEntity(spike);
		return spike;
	}

	/** Scans strictly ±3 blocks vertically for a sturdy top floor without breaking or modifying any blocks. */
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
			return (y - 1) + Math.max(0.0, below.getCollisionShape(level, mp).max(Direction.Axis.Y));
		}
		return Double.NaN;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_SCALE, 1.0f);
		builder.define(DATA_YAW, 0.0f);
		builder.define(DATA_WARMUP, 8);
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

		LivingEntity owner = resolveOwner(sl);
		if (this.ownerUuid != null && (owner == null || !owner.isAlive() || owner.isRemoved())) {
			shatterAndDiscard(sl);
			return;
		}

		int warmup = this.entityData.get(DATA_WARMUP);
		if (warmup > 0) {
			this.entityData.set(DATA_WARMUP, warmup - 1);
			if (warmup % 2 == 0) {
				sl.sendParticles(BLACKSTONE_DEBRIS, this.getX(), this.getY() + 0.14, this.getZ(), 5, 0.42, 0.10, 0.42, 0.08);
				sl.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.18, this.getZ(), 2, 0.25, 0.10, 0.25, 0.04);
				sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.20, this.getZ(), 2, 0.28, 0.12, 0.28, 0.03);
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
			SoundEvents.GILDED_BLACKSTONE_BREAK, SoundSource.HOSTILE, 1.20f, 0.72f + this.random.nextFloat() * 0.22f);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(),
			SoundEvents.BASALT_BREAK, SoundSource.HOSTILE, 0.95f, 0.65f + this.random.nextFloat() * 0.20f);
		sl.sendParticles(GILDED_DEBRIS, this.getX(), this.getY() + 0.95, this.getZ(), 12, 0.42, 0.70, 0.42, 0.18);
		sl.sendParticles(BLACKSTONE_DEBRIS, this.getX(), this.getY() + 0.35, this.getZ(), 12, 0.48, 0.30, 0.48, 0.15);
		sl.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.65, this.getZ(), 7, 0.36, 0.45, 0.36, 0.08);
		sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.55, this.getZ(), 8, 0.36, 0.45, 0.36, 0.08);
		applyEruptionHit(sl, owner);
		this.damageDealt = true;
	}

	private void applyEruptionHit(ServerLevel sl, @Nullable LivingEntity attacker) {
		float sc = getSpikeScale();
		double r = HIT_RADIUS * sc;
		AABB hitBox = new AABB(
			this.getX() - r, this.getY() - 0.35, this.getZ() - r,
			this.getX() + r, this.getY() + 2.8 * sc, this.getZ() + r
		);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, hitBox);
		for (LivingEntity target : victims) {
			if (!target.isAlive() || target.isSpectator() || target == attacker) {
				continue;
			}
			if (target instanceof InfernalTuskBehemothEntity) {
				continue;
			}
			if (!this.localHits.add(target.getUUID())) {
				continue;
			}
			if (attacker instanceof InfernalTuskBehemothEntity boss && !boss.markMagmaWaveHit(this.waveId, target.getUUID())) {
				continue;
			}
			var src = (attacker != null)
				? this.damageSources().mobAttack(attacker)
				: this.damageSources().lava();
			if (target.hurt(src, SPIKE_DAMAGE)) {
				target.igniteForSeconds(2.5f);
				Vec3 away = target.position().subtract(this.position());
				Vec3 flat = new Vec3(away.x, 0.0, away.z);
				Vec3 push = flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(0.42) : Vec3.ZERO;
				Vec3 cur = target.getDeltaMovement();
				target.setDeltaMovement(cur.x + push.x, Math.max(cur.y, LAUNCH_VY), cur.z + push.z);
				target.hurtMarked = true;
			}
		}
	}

	private void shatterAndDiscard(ServerLevel sl) {
		sl.playSound(null, this.getX(), this.getY() + 0.8, this.getZ(),
			SoundEvents.BASALT_BREAK, SoundSource.HOSTILE, 0.72f, 1.05f + this.random.nextFloat() * 0.20f);
		sl.sendParticles(BLACKSTONE_DEBRIS, this.getX(), this.getY() + 0.85, this.getZ(), 10, 0.36, 0.52, 0.36, 0.14);
		sl.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 0.50, this.getZ(), 6, 0.32, 0.32, 0.32, 0.04);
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


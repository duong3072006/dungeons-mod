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
 * 3D GeckoLib Bone &amp; Deepslate Spike ({@code chroniclekeeps:crypt_bone_spike})
 * erupted by {@link CryptMawBehemothEntity}'s Skill 4 (Gai Xương Cổ Mộ).
 * <ul>
 *   <li>Terrain-hugging {@code ±3}-block sturdy floor scan (ZERO block destruction).</li>
 *   <li>Purely physical deepslate/bone debris + soul-fire telegraph (ZERO floor magic circles).</li>
 *   <li>Deals physical eruption damage + upward launch, immune to self-damage, and cleanly {@code discard()}s.</li>
 * </ul>
 */
public class CryptBoneSpikeEntity extends Entity implements GeoEntity {
	public static final float  SPIKE_DAMAGE   = 16.0f;
	public static final double HIT_RADIUS     = 1.55;
	public static final double LAUNCH_VY      = 0.62;
	public static final int    LIFETIME_TICKS = 23;

	private static final RawAnimation ANIM_ERUPT =
		RawAnimation.begin().thenPlayAndHold("animation.crypt_bone_spike.erupt");

	private static final BlockParticleOption DEEPSLATE_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DEEPSLATE_TILES.defaultBlockState());
	private static final BlockParticleOption BONE_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BONE_BLOCK.defaultBlockState());

	private static final EntityDataAccessor<Float> DATA_SCALE =
		SynchedEntityData.defineId(CryptBoneSpikeEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_YAW =
		SynchedEntityData.defineId(CryptBoneSpikeEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_WARMUP =
		SynchedEntityData.defineId(CryptBoneSpikeEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_ERUPTED =
		SynchedEntityData.defineId(CryptBoneSpikeEntity.class, EntityDataSerializers.BOOLEAN);

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	private int ownerEntityId = -1;
	private int waveId = 0;
	private int activeAge = 0;
	private boolean damageDealt = false;
	private final Set<UUID> localHits = new HashSet<>();

	public CryptBoneSpikeEntity(EntityType<? extends CryptBoneSpikeEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	@Nullable
	public static CryptBoneSpikeEntity spawnSnapped(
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
		CryptBoneSpikeEntity spike = new CryptBoneSpikeEntity(ModEntities.CRYPT_BONE_SPIKE, level);
		spike.setPos(x, floorY, z);
		spike.setYRot(yawDeg);
		spike.yRotO = yawDeg;
		spike.entityData.set(DATA_SCALE, Mth.clamp(scale, 0.75f, 2.40f));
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
		builder.define(DATA_WARMUP, 10);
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
				sl.sendParticles(DEEPSLATE_DEBRIS, this.getX(), this.getY() + 0.14, this.getZ(), 5, 0.42, 0.10, 0.42, 0.08);
				sl.sendParticles(BONE_DEBRIS, this.getX(), this.getY() + 0.18, this.getZ(), 3, 0.34, 0.12, 0.34, 0.07);
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 0.20, this.getZ(), 2, 0.25, 0.12, 0.25, 0.03);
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
			SoundEvents.BONE_BLOCK_BREAK, SoundSource.HOSTILE, 1.15f, 0.72f + this.random.nextFloat() * 0.25f);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(),
			SoundEvents.DEEPSLATE_TILES_BREAK, SoundSource.HOSTILE, 0.95f, 0.68f + this.random.nextFloat() * 0.20f);
		sl.sendParticles(BONE_DEBRIS, this.getX(), this.getY() + 0.95, this.getZ(), 14, 0.42, 0.72, 0.42, 0.18);
		sl.sendParticles(DEEPSLATE_DEBRIS, this.getX(), this.getY() + 0.35, this.getZ(), 12, 0.48, 0.30, 0.48, 0.15);
		sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 0.55, this.getZ(), 8, 0.36, 0.45, 0.36, 0.08);
		applyEruptionHit(sl, owner);
		this.damageDealt = true;
	}

	private void applyEruptionHit(ServerLevel sl, @Nullable LivingEntity attacker) {
		float sc = getSpikeScale();
		double r = HIT_RADIUS * sc;
		AABB hitBox = new AABB(
			this.getX() - r, this.getY() - 0.35, this.getZ() - r,
			this.getX() + r, this.getY() + 3.0 * sc, this.getZ() + r
		);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, hitBox);
		for (LivingEntity target : victims) {
			if (!target.isAlive() || target.isSpectator() || target == attacker) {
				continue;
			}
			if (target instanceof CryptMawBehemothEntity) {
				continue;
			}
			if (!this.localHits.add(target.getUUID())) {
				continue;
			}
			if (attacker instanceof CryptMawBehemothEntity boss && !boss.markBoneWaveHit(this.waveId, target.getUUID())) {
				continue;
			}
			var src = (attacker != null)
				? this.damageSources().mobAttack(attacker)
				: this.damageSources().magic();
			if (target.hurt(src, SPIKE_DAMAGE)) {
				Vec3 away = target.position().subtract(this.position());
				Vec3 flat = new Vec3(away.x, 0.0, away.z);
				Vec3 push = flat.lengthSqr() > 1.0E-4 ? flat.normalize().scale(0.38) : Vec3.ZERO;
				Vec3 cur = target.getDeltaMovement();
				target.setDeltaMovement(cur.x + push.x, Math.max(cur.y, LAUNCH_VY), cur.z + push.z);
				target.hurtMarked = true;
			}
		}
	}

	private void shatterAndDiscard(ServerLevel sl) {
		sl.playSound(null, this.getX(), this.getY() + 0.8, this.getZ(),
			SoundEvents.BONE_BLOCK_BREAK, SoundSource.HOSTILE, 0.72f, 1.08f + this.random.nextFloat() * 0.22f);
		sl.sendParticles(BONE_DEBRIS, this.getX(), this.getY() + 0.90, this.getZ(), 10, 0.36, 0.55, 0.36, 0.14);
		sl.sendParticles(DEEPSLATE_DEBRIS, this.getX(), this.getY() + 0.32, this.getZ(), 6, 0.34, 0.22, 0.34, 0.09);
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


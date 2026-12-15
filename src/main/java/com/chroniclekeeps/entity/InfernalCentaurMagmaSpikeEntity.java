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
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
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
 * 3D GeckoLib Infernal Centaur Magma Spike Cluster ({@code chroniclekeeps:infernal_centaur_magma_spike})
 * erupted in a staggered 3-pillar cascade ({@code 0.1s} = {@code 2t} apart) by
 * {@link InfernalCentaurTridentProjectileEntity}'s right-click active <b>Tam Xoa Phần Thiên</b>.
 *
 * <ul>
 *   <li>Snaps cleanly to solid terrain within {@code ±3} blocks without breaking or placing any blocks.</li>
 *   <li>Deals {@code 6.5f} AoE fire damage in a {@code 2.6}-block radius, gently launches enemies upward
 *       ({@code vy = +0.42}), and ignites entities directly for {@code 3s} (ZERO {@code Blocks.FIRE},
 *       ZERO 2D floor magic circles).</li>
 *   <li>Plays {@code erupt} ({@code 0.22s}) -&gt; brief hold -&gt; {@code recede} ({@code 0.28s}) over
 *       {@code 16} active ticks ({@code 0.8s}), then cleanly {@code discard()}s.</li>
 * </ul>
 */
public class InfernalCentaurMagmaSpikeEntity extends Entity implements GeoEntity {
	public static final float  ERUPT_DAMAGE       = 6.5f;
	public static final double ERUPT_RADIUS       = 2.6;
	public static final double LAUNCH_VY          = 0.42;
	public static final float  IGNITE_SECONDS     = 3.0f;
	public static final int    RECEDE_START_TICK  = 10; // 0.50s visible erupt/hold
	public static final int    LIFETIME_TICKS     = 16; // 0.80s total (0.22s erupt + hold + 0.28s recede)

	public static final int STATE_WAITING         = 0;
	public static final int STATE_ERUPTED         = 1;
	public static final int STATE_RECEDING        = 2;

	private static final RawAnimation ANIM_ERUPT =
		RawAnimation.begin().thenPlayAndHold("animation.infernal_centaur_magma_spike.erupt");
	private static final RawAnimation ANIM_RECEDE =
		RawAnimation.begin().thenPlayAndHold("animation.infernal_centaur_magma_spike.recede");

	private static final BlockParticleOption BLACKSTONE_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLACKSTONE.defaultBlockState());
	private static final BlockParticleOption GILDED_DEBRIS =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.GILDED_BLACKSTONE.defaultBlockState());

	private static final EntityDataAccessor<Float> DATA_SCALE =
		SynchedEntityData.defineId(InfernalCentaurMagmaSpikeEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_YAW =
		SynchedEntityData.defineId(InfernalCentaurMagmaSpikeEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_STATE =
		SynchedEntityData.defineId(InfernalCentaurMagmaSpikeEntity.class, EntityDataSerializers.INT);

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private final Set<UUID> damagedTargets = new HashSet<>();

	@Nullable
	private UUID ownerUuid;
	private int delayTicks = 0;
	private int activeTicks = 0;

	public InfernalCentaurMagmaSpikeEntity(EntityType<? extends InfernalCentaurMagmaSpikeEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	public static InfernalCentaurMagmaSpikeEntity spawnCluster(
		ServerLevel sl,
		@Nullable LivingEntity owner,
		Vec3 targetPos,
		int delayTicks,
		float scale
	) {
		double floorY = findFloorY(sl, targetPos.x, targetPos.y, targetPos.z);
		double spawnY = Double.isNaN(floorY) ? targetPos.y : floorY;
		float yaw = sl.random.nextFloat() * 360.0f;

		InfernalCentaurMagmaSpikeEntity spike = new InfernalCentaurMagmaSpikeEntity(
			ModEntities.INFERNAL_CENTAUR_MAGMA_SPIKE, sl
		);
		spike.ownerUuid = owner != null ? owner.getUUID() : null;
		spike.delayTicks = Math.max(0, delayTicks);
		spike.setPos(targetPos.x, spawnY, targetPos.z);
		spike.setYRot(yaw);
		spike.yRotO = yaw;
		spike.entityData.set(DATA_YAW, yaw);
		spike.entityData.set(DATA_SCALE, Mth.clamp(scale, 0.80f, 1.45f));
		spike.entityData.set(DATA_STATE, STATE_WAITING);
		sl.addFreshEntity(spike);
		return spike;
	}

	/** Scans strictly ±3 blocks vertically for a sturdy top floor without breaking or modifying any blocks. */
	private static double findFloorY(ServerLevel level, double x, double refY, double z) {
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
			if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()) {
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
		builder.define(DATA_STATE, STATE_WAITING);
	}

	public float getSpikeScale() {
		return this.entityData.get(DATA_SCALE);
	}

	public float getSpikeYaw() {
		return this.entityData.get(DATA_YAW);
	}

	public int getSpikeState() {
		return this.entityData.get(DATA_STATE);
	}

	@Nullable
	private LivingEntity resolveOwner(ServerLevel sl) {
		if (this.ownerUuid == null) {
			return null;
		}
		Entity e = sl.getEntity(this.ownerUuid);
		return (e instanceof LivingEntity le && le.isAlive()) ? le : null;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide || !(this.level() instanceof ServerLevel sl)) {
			return;
		}

		if (this.getSpikeState() == STATE_WAITING) {
			if (this.delayTicks > 0) {
				this.delayTicks--;
				// Subtle physical rock/ember crack rumble right before eruption (ZERO 2D floor circle!)
				sl.sendParticles(BLACKSTONE_DEBRIS, this.getX(), this.getY() + 0.14, this.getZ(), 4, 0.38, 0.08, 0.38, 0.08);
				sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.18, this.getZ(), 2, 0.25, 0.10, 0.25, 0.03);
				return;
			}
			this.entityData.set(DATA_STATE, STATE_ERUPTED);
			this.eruptNow(sl);
		}

		this.activeTicks++;
		if (this.activeTicks == RECEDE_START_TICK && this.getSpikeState() == STATE_ERUPTED) {
			this.entityData.set(DATA_STATE, STATE_RECEDING);
			sl.sendParticles(BLACKSTONE_DEBRIS, this.getX(), this.getY() + 0.55, this.getZ(), 8, 0.38, 0.35, 0.38, 0.10);
		}

		if (this.activeTicks >= LIFETIME_TICKS) {
			this.discard();
		}
	}

	private void eruptNow(ServerLevel sl) {
		LivingEntity owner = resolveOwner(sl);

		// Heavy volcanic impact audio: GENERIC_EXPLODE (vol 0.5f, pitch 1.25f) + BASALT_BREAK
		sl.playSound(null, this.getX(), this.getY() + 0.5, this.getZ(),
			SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.50f, 1.25f);
		sl.playSound(null, this.getX(), this.getY() + 0.5, this.getZ(),
			SoundEvents.BASALT_BREAK, SoundSource.PLAYERS, 1.05f, 0.72f + this.random.nextFloat() * 0.16f);

		// Pure physical 3D rock debris + molten embers
		sl.sendParticles(BLACKSTONE_DEBRIS, this.getX(), this.getY() + 0.45, this.getZ(), 14, 0.55, 0.45, 0.55, 0.16);
		sl.sendParticles(GILDED_DEBRIS, this.getX(), this.getY() + 0.85, this.getZ(), 8, 0.42, 0.55, 0.42, 0.14);
		sl.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.70, this.getZ(), 8, 0.45, 0.50, 0.45, 0.09);
		sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.60, this.getZ(), 12, 0.50, 0.52, 0.50, 0.08);

		// 2.6-block AoE fire eruption damage + upward launch (+0.42) + 3s entity-only burn
		double r = ERUPT_RADIUS;
		AABB box = new AABB(
			this.getX() - r, this.getY() - 0.8, this.getZ() - r,
			this.getX() + r, this.getY() + 3.2, this.getZ() + r
		);
		List<LivingEntity> candidates = sl.getEntitiesOfClass(LivingEntity.class, box, e -> isValidEnemy(e, owner));
		double rSq = r * r;
		for (LivingEntity victim : candidates) {
			double dx = victim.getX() - this.getX();
			double dz = victim.getZ() - this.getZ();
			if (dx * dx + dz * dz > (r + victim.getBbWidth() * 0.5) * (r + victim.getBbWidth() * 0.5)) {
				continue;
			}
			if (!this.damagedTargets.add(victim.getUUID())) {
				continue;
			}

			int prevInvuln = victim.invulnerableTime;
			victim.invulnerableTime = 0;
			var dmgSrc = owner != null
				? sl.damageSources().indirectMagic(this, owner)
				: sl.damageSources().lava();
			boolean hit = victim.hurt(dmgSrc, ERUPT_DAMAGE);
			victim.invulnerableTime = Math.max(victim.invulnerableTime, Math.min(prevInvuln, 4));

			if (hit) {
				victim.igniteForSeconds(IGNITE_SECONDS);
				Vec3 curV = victim.getDeltaMovement();
				victim.setDeltaMovement(curV.x * 0.65, Math.max(curV.y, LAUNCH_VY), curV.z * 0.65);
				victim.hurtMarked = true;
			}
		}
	}

	private static boolean isValidEnemy(LivingEntity target, @Nullable LivingEntity owner) {
		if (!target.isAlive() || target == owner || target instanceof ArmorStand) {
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
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "spike_controller", 0, state -> {
			int st = this.getSpikeState();
			if (st == STATE_RECEDING) {
				return state.setAndContinue(ANIM_RECEDE);
			}
			if (st == STATE_ERUPTED) {
				return state.setAndContinue(ANIM_ERUPT);
			}
			return PlayState.STOP;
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
	public boolean fireImmune() {
		return true;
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


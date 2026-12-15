package com.chroniclekeeps.weapon.frostdragon.greatsword;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.UUID;

/**
 * Floor-snapped 3D GeckoLib Obsidian-Ice Pillar ({@code chroniclekeeps:eclipse_ice_spike})
 * erupted by Combo 4 (<i>Liệt Địa Băng Trụ</i>), Skill 2 (<i>Trấn Địa Song Liệt</i> — V-formation with inward pull),
 * and Ultimate (<i>Hắc Long Diệt Thế Trảm</i> — 7 colossal armor-piercing pillars along 18 blocks).
 *
 * <p>NEVER breaks blocks, NEVER harms caster, and uses zero 2D floor magic circles.
 */
public class EclipseIceSpikeEntity extends Entity implements GeoEntity {
	private static final int ERUPTED_LIFETIME_TICKS = 26; // Matches 1.25s erupt animation cleanly

	private static final RawAnimation ANIM_ERUPT =
		RawAnimation.begin().thenPlayAndHold("animation.eclipse_ice_spike.erupt");

	private static final DustParticleOptions FROST_DUST =
		new DustParticleOptions(new Vector3f(0.52f, 0.84f, 1.0f), 1.15f);
	private static final DustParticleOptions OBSIDIAN_DUST =
		new DustParticleOptions(new Vector3f(0.28f, 0.07f, 0.14f), 1.05f);

	private static final EntityDataAccessor<Boolean> DATA_ERUPTED =
		SynchedEntityData.defineId(EclipseIceSpikeEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Float> DATA_YAW =
		SynchedEntityData.defineId(EclipseIceSpikeEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_CLUSTER_SPIN =
		SynchedEntityData.defineId(EclipseIceSpikeEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_FORWARD_TILT =
		SynchedEntityData.defineId(EclipseIceSpikeEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_SCALE =
		SynchedEntityData.defineId(EclipseIceSpikeEntity.class, EntityDataSerializers.FLOAT);

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	private float damage = 18.0f;
	private int warmupTicks = 0;
	private double launchVy = 0.58D;
	private boolean pullInward = false;
	private double pullOriginX = 0.0D;
	private double pullOriginZ = 0.0D;
	private float armorPierceRatio = 0.0f;
	private boolean damageDealt = false;

	public EclipseIceSpikeEntity(EntityType<? extends EclipseIceSpikeEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	/**
	 * Spawns an obsidian-ice pillar snapped cleanly onto the nearest solid ground surface around {@code refY}
	 * (scanning +4 down to -7 blocks without modifying any terrain blocks).
	 */
	public static EclipseIceSpikeEntity spawnSnapped(
		ServerLevel level,
		LivingEntity caster,
		double x,
		double z,
		double refY,
		float yawDeg,
		float clusterSpinDeg,
		float forwardTiltDeg,
		float damage,
		float scale,
		int warmupTicks,
		double launchVy,
		boolean pullInward,
		double pullOriginX,
		double pullOriginZ,
		float armorPierceRatio
	) {
		double groundY = findSurfaceY(level, x, z, refY);
		EclipseIceSpikeEntity spike = new EclipseIceSpikeEntity(EclipseGreatswordRegistry.ECLIPSE_ICE_SPIKE, level);
		spike.setPos(x, groundY, z);
		spike.setYRot(yawDeg);
		spike.yRotO = yawDeg;
		spike.ownerUuid = caster.getUUID();
		spike.damage = damage;
		spike.warmupTicks = Math.max(0, warmupTicks);
		spike.launchVy = launchVy;
		spike.pullInward = pullInward;
		spike.pullOriginX = pullOriginX;
		spike.pullOriginZ = pullOriginZ;
		spike.armorPierceRatio = Mth.clamp(armorPierceRatio, 0.0f, 0.85f);
		spike.entityData.set(DATA_YAW, yawDeg);
		spike.entityData.set(DATA_CLUSTER_SPIN, clusterSpinDeg);
		spike.entityData.set(DATA_FORWARD_TILT, forwardTiltDeg);
		spike.entityData.set(DATA_SCALE, scale);
		spike.entityData.set(DATA_ERUPTED, warmupTicks <= 0);
		level.addFreshEntity(spike);
		return spike;
	}

	private static double findSurfaceY(ServerLevel level, double x, double z, double refY) {
		int bx = Mth.floor(x);
		int bz = Mth.floor(z);
		int startY = Mth.floor(refY) + 4;
		int minY = Math.max(level.getMinBuildHeight(), Mth.floor(refY) - 7);
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(bx, startY, bz);

		for (int y = startY; y >= minY; y--) {
			cursor.setY(y);
			BlockState state = level.getBlockState(cursor);
			if (state.isAir() || !state.getFluidState().isEmpty()) {
				continue;
			}
			VoxelShape shape = state.getCollisionShape(level, cursor);
			if (!shape.isEmpty()) {
				double topY = y + shape.max(Direction.Axis.Y);
				// Ensure space above top block isn't solid ceiling
				BlockPos above = cursor.above();
				if (level.getBlockState(above).getCollisionShape(level, above).isEmpty()) {
					return topY;
				}
			}
		}
		return refY;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_ERUPTED, false);
		builder.define(DATA_YAW, 0.0f);
		builder.define(DATA_CLUSTER_SPIN, 0.0f);
		builder.define(DATA_FORWARD_TILT, 12.0f);
		builder.define(DATA_SCALE, 1.0f);
	}

	public boolean hasErupted() {
		return this.entityData.get(DATA_ERUPTED);
	}

	public float getSpikeYaw() {
		return this.entityData.get(DATA_YAW);
	}

	public float getClusterSpin() {
		return this.entityData.get(DATA_CLUSTER_SPIN);
	}

	public float getForwardTilt() {
		return this.entityData.get(DATA_FORWARD_TILT);
	}

	public float getSpikeScale() {
		return this.entityData.get(DATA_SCALE);
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide) {
			return;
		}
		ServerLevel sl = (ServerLevel) this.level();

		if (this.tickCount < this.warmupTicks) {
			// Subtle floor fracture glint before pillar erupts (<= 3 particles)
			if (this.tickCount % 2 == 0) {
				sl.sendParticles(FROST_DUST, this.getX(), this.getY() + 0.12, this.getZ(), 2, 0.25, 0.04, 0.25, 0.01);
			}
			return;
		}

		if (!this.hasErupted()) {
			this.entityData.set(DATA_ERUPTED, true);
		}

		if (!this.damageDealt) {
			this.damageDealt = true;
			triggerEruptionImpact(sl);
		}

		if (this.tickCount >= this.warmupTicks + ERUPTED_LIFETIME_TICKS) {
			this.discard();
		}
	}

	private void triggerEruptionImpact(ServerLevel sl) {
		float s = this.getSpikeScale();
		sl.playSound(null, this.getX(), this.getY(), this.getZ(),
			SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.75f + 0.18f * s, 0.78f);
		sl.playSound(null, this.getX(), this.getY(), this.getZ(),
			SoundEvents.DEEPSLATE_BREAK, SoundSource.PLAYERS, 0.85f, 0.65f);

		// Clean minimal impact dust (strictly <= 4 particles, ZERO snowflake spam!)
		sl.sendParticles(FROST_DUST, this.getX(), this.getY() + 0.85 * s, this.getZ(), 2, 0.35 * s, 0.55 * s, 0.35 * s, 0.04);
		sl.sendParticles(OBSIDIAN_DUST, this.getX(), this.getY() + 0.35 * s, this.getZ(), 2, 0.30 * s, 0.25 * s, 0.30 * s, 0.03);

		LivingEntity owner = resolveOwner(sl);
		double r = 1.25D * s;
		double h = 3.25D * s;
		AABB box = new AABB(
			this.getX() - r, this.getY() - 0.5, this.getZ() - r,
			this.getX() + r, this.getY() + h, this.getZ() + r
		);

		List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			e.isAlive()
				&& !e.isSpectator()
				&& (this.ownerUuid == null || !this.ownerUuid.equals(e.getUUID()))
		);

		for (LivingEntity target : targets) {
			if (owner != null && owner.isAlliedTo(target)) {
				continue;
			}
			applyDamage(sl, owner, target);
			target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));

			double vx = 0.0D;
			double vz = 0.0D;
			if (this.pullInward) {
				Vec3 toCenter = new Vec3(this.pullOriginX - target.getX(), 0.0, this.pullOriginZ - target.getZ());
				double dist = toCenter.length();
				if (dist > 0.25D) {
					double pull = Math.min(0.55D, dist * 0.16D);
					vx = (toCenter.x / dist) * pull;
					vz = (toCenter.z / dist) * pull;
				}
			}
			target.setDeltaMovement(
				target.getDeltaMovement().x * 0.4 + vx,
				Math.max(target.getDeltaMovement().y, this.launchVy),
				target.getDeltaMovement().z * 0.4 + vz
			);
			target.hurtMarked = true;
		}
	}

	private void applyDamage(ServerLevel sl, @Nullable LivingEntity owner, LivingEntity target) {
		DamageSource physicalSrc = (owner instanceof Player p)
			? sl.damageSources().playerAttack(p)
			: (owner != null ? sl.damageSources().mobAttack(owner) : sl.damageSources().magic());

		if (this.armorPierceRatio <= 0.01f) {
			target.hurt(physicalSrc, this.damage);
			return;
		}

		// Split damage: (1 - pierce) physical + pierce armor-ignoring indirectMagic credited to caster
		float physDmg = this.damage * (1.0f - this.armorPierceRatio);
		float trueDmg = this.damage * this.armorPierceRatio;
		target.hurt(physicalSrc, physDmg);
		if (target.isAlive() && trueDmg > 0.05f) {
			int savedInvuln = target.invulnerableTime;
			target.invulnerableTime = 0;
			target.hurt(sl.damageSources().indirectMagic(this, owner), trueDmg);
			target.invulnerableTime = Math.max(target.invulnerableTime, savedInvuln);
		}
	}

	@Nullable
	private LivingEntity resolveOwner(ServerLevel sl) {
		if (this.ownerUuid == null) {
			return null;
		}
		Entity e = sl.getEntity(this.ownerUuid);
		return e instanceof LivingEntity le ? le : null;
	}

	@Override public boolean isPickable() { return false; }
	@Override public boolean isPushable() { return false; }
	@Override public boolean shouldBeSaved() { return false; }
	@Override public boolean ignoreExplosion(Explosion explosion) { return true; }
	@Override protected void readAdditionalSaveData(CompoundTag tag) {}
	@Override protected void addAdditionalSaveData(CompoundTag tag) {}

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
}

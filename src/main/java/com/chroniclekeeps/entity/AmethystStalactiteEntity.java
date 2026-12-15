package com.chroniclekeeps.entity;

import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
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

import java.util.List;
import java.util.UUID;

/**
 * Skill 3 — <b>Thiên Thạch Nhũ Pha Lê</b> ({@code GEODE_STALACTITE_DROP}).
 * Colossal vertical volcanic basalt + cream calcite + glowing amethyst stalactite monolith.
 * Raycasts dungeon ceiling safely ({@code min(groundY + 7.0, ceilingY - 1.5)}), vibrates in
 * mid-air raining pure physical calcite &amp; amethyst crumbs straight onto the floor below
 * (zero magic circles!), then accelerates downward under heavy gravity dealing {@code 15.0}
 * AoE damage ({@code 2.8}-block radius, 0.3s anti-one-shot damage lock), shattering without
 * breaking any world blocks.
 */
public class AmethystStalactiteEntity extends Entity implements GeoEntity {
	private static final EntityDataAccessor<Integer> DATA_PHASE =
		SynchedEntityData.defineId(AmethystStalactiteEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_HOVER_TICKS =
		SynchedEntityData.defineId(AmethystStalactiteEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_HOVER_DURATION =
		SynchedEntityData.defineId(AmethystStalactiteEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_MODEL_YAW =
		SynchedEntityData.defineId(AmethystStalactiteEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_MODEL_SCALE =
		SynchedEntityData.defineId(AmethystStalactiteEntity.class, EntityDataSerializers.FLOAT);

	public static final int PHASE_HOVER = 0;
	public static final int PHASE_FALL = 1;

	private static final float IMPACT_DAMAGE = 15.0f;
	private static final double IMPACT_RADIUS = 2.8;

	private static final BlockParticleOption AMETHYST_PARTICLE =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AMETHYST_BLOCK.defaultBlockState());
	private static final BlockParticleOption BASALT_PARTICLE =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BASALT.defaultBlockState());
	private static final BlockParticleOption CALCITE_PARTICLE =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CALCITE.defaultBlockState());

	private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("animation.amethyst_stalactite.idle");
	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID ownerUuid;
	@Nullable
	private AmethystArchonEntity cachedOwner;
	private double groundY;
	private double fallVy = 0.0;
	private int hoverCounter = 0;
	private int fallTicks = 0;

	public AmethystStalactiteEntity(EntityType<? extends AmethystStalactiteEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	/**
	 * Safely spawns a ceiling-aware 3D geode stalactite over {@code (x, refY, z)}.
	 * Automatically probes floor height and raycasts ceiling height inside {@code amethyst_vault}
	 * so the stalactite hovers at {@code min(groundY + 7.0, ceilingY - 1.5)} and never clips the roof!
	 */
	public static AmethystStalactiteEntity spawnCeilingSafe(
		ServerLevel sl,
		AmethystArchonEntity owner,
		double x,
		double refY,
		double z,
		int hoverDurationTicks
	) {
		// 1. Locate solid floor around refY (+/- 4 blocks)
		BlockHitResult floorClip = sl.clip(new ClipContext(
			new Vec3(x, refY + 4.0, z),
			new Vec3(x, refY - 5.0, z),
			ClipContext.Block.COLLIDER,
			ClipContext.Fluid.NONE,
			owner
		));
		double floorY = floorClip.getType() != HitResult.Type.MISS ? floorClip.getLocation().y : refY;

		// 2. Raycast straight UP to detect dungeon roof height (amethyst_vault ceiling safety)
		BlockHitResult ceilClip = sl.clip(new ClipContext(
			new Vec3(x, floorY + 1.2, z),
			new Vec3(x, floorY + 12.0, z),
			ClipContext.Block.COLLIDER,
			ClipContext.Fluid.NONE,
			owner
		));
		double ceilY = ceilClip.getType() != HitResult.Type.MISS ? ceilClip.getLocation().y : (floorY + 12.0);
		double hoverY = Math.max(floorY + 2.6, Math.min(floorY + 7.0, ceilY - 1.5));

		AmethystStalactiteEntity ent = new AmethystStalactiteEntity(ModEntities.AMETHYST_STALACTITE, sl);
		ent.ownerUuid = owner.getUUID();
		ent.cachedOwner = owner;
		ent.groundY = floorY;
		ent.setPos(x, hoverY, z);
		ent.entityData.set(DATA_PHASE, PHASE_HOVER);
		ent.entityData.set(DATA_HOVER_TICKS, 0);
		ent.entityData.set(DATA_HOVER_DURATION, Math.max(12, hoverDurationTicks));
		ent.entityData.set(DATA_MODEL_YAW, sl.random.nextFloat() * 360.0f);
		ent.entityData.set(DATA_MODEL_SCALE, 1.12f + sl.random.nextFloat() * 0.22f);
		sl.addFreshEntity(ent);

		// Materialization crystal crack particles in mid-air
		sl.sendParticles(CALCITE_PARTICLE, x, hoverY + 1.4, z, 8, 0.65, 0.55, 0.65, 0.08);
		sl.sendParticles(AMETHYST_PARTICLE, x, hoverY + 0.5, z, 8, 0.50, 0.55, 0.50, 0.10);
		return ent;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_PHASE, PHASE_HOVER);
		builder.define(DATA_HOVER_TICKS, 0);
		builder.define(DATA_HOVER_DURATION, 17);
		builder.define(DATA_MODEL_YAW, 0.0f);
		builder.define(DATA_MODEL_SCALE, 1.22f);
	}

	public int getPhase() {
		return this.entityData.get(DATA_PHASE);
	}

	public int getHoverTicks() {
		return this.entityData.get(DATA_HOVER_TICKS);
	}

	public int getHoverDuration() {
		return Math.max(1, this.entityData.get(DATA_HOVER_DURATION));
	}

	public float getModelYaw() {
		return this.entityData.get(DATA_MODEL_YAW);
	}

	public float getModelScale() {
		return this.entityData.get(DATA_MODEL_SCALE);
	}

	@Nullable
	private AmethystArchonEntity resolveOwner(ServerLevel sl) {
		if (this.cachedOwner != null && this.cachedOwner.isAlive()) {
			return this.cachedOwner;
		}
		if (this.ownerUuid != null) {
			Entity e = sl.getEntity(this.ownerUuid);
			if (e instanceof AmethystArchonEntity boss) {
				this.cachedOwner = boss;
				return boss;
			}
		}
		return null;
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}

		if (this.getPhase() == PHASE_HOVER) {
			this.hoverCounter++;
			this.entityData.set(DATA_HOVER_TICKS, this.hoverCounter);
			int dur = this.getHoverDuration();

			// Pure physical downward falling calcite + amethyst crumbs showing exact drop zone (ZERO floor circles!)
			if (this.hoverCounter % 2 == 0) {
				double dropSpan = Math.max(1.0, this.getY() - this.groundY);
				double sampleY = this.getY() - sl.random.nextDouble() * dropSpan;
				sl.sendParticles(CALCITE_PARTICLE, this.getX(), this.getY() + 0.25, this.getZ(), 3, 0.55, 0.15, 0.55, 0.04);
				sl.sendParticles(AMETHYST_PARTICLE, this.getX(), sampleY, this.getZ(), 2, 0.40, 0.35, 0.40, 0.02);
				// Tiny fallen crumbs scattering directly on the stone floor beneath
				sl.sendParticles(CALCITE_PARTICLE, this.getX(), this.groundY + 0.12, this.getZ(), 2, 0.70, 0.06, 0.70, 0.03);
			}
			if (this.hoverCounter == dur - 5) {
				sl.playSound(null, this.blockPosition(), SoundEvents.CALCITE_BREAK, this.getSoundSource(), 0.95f, 0.85f);
			}

			if (this.hoverCounter >= dur) {
				this.entityData.set(DATA_PHASE, PHASE_FALL);
				this.fallVy = -0.35;
				sl.playSound(null, this.blockPosition(), SoundEvents.POINTED_DRIPSTONE_FALL, this.getSoundSource(), 1.35f, 0.72f);
			}
			return;
		}

		// PHASE_FALL: heavy gravity drop straight down!
		this.fallTicks++;
		if (this.fallTicks > 30) {
			impactAndShatter(sl, new Vec3(this.getX(), this.groundY, this.getZ()));
			return;
		}

		this.fallVy = Math.max(-2.35, this.fallVy - 0.26);
		Vec3 cur = this.position();
		Vec3 next = cur.add(0.0, this.fallVy, 0.0);

		sl.sendParticles(AMETHYST_PARTICLE, cur.x, cur.y + 0.8, cur.z, 3, 0.45, 0.40, 0.45, 0.06);

		BlockHitResult hit = sl.clip(new ClipContext(
			cur.add(0.0, 0.35, 0.0), next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
		));
		if (hit.getType() != HitResult.Type.MISS) {
			impactAndShatter(sl, hit.getLocation());
			return;
		}
		if (next.y <= this.groundY) {
			impactAndShatter(sl, new Vec3(cur.x, this.groundY, cur.z));
			return;
		}

		this.setPos(next.x, next.y, next.z);
	}

	private void impactAndShatter(ServerLevel sl, Vec3 hitPos) {
		AmethystArchonEntity owner = resolveOwner(sl);
		BlockPos bp = BlockPos.containing(hitPos);

		// Heavy stone crash + crisp crystal shatter — ZERO block destruction!
		sl.playSound(null, bp, SoundEvents.BASALT_BREAK, this.getSoundSource(), 1.65f, 0.56f);
		sl.playSound(null, bp, SoundEvents.AMETHYST_CLUSTER_BREAK, this.getSoundSource(), 1.55f, 0.78f);
		sl.playSound(null, bp, SoundEvents.POINTED_DRIPSTONE_LAND, this.getSoundSource(), 1.30f, 0.65f);

		GauntletEffectsS2CPacket.sendToNearby(
			sl, owner != null ? owner.getId() : this.getId(),
			GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
			hitPos, 0.46f, 8, 22.0f
		);

		// Rich volcanic geode shatter rubble (Basalt + Calcite + Amethyst)
		sl.sendParticles(BASALT_PARTICLE, hitPos.x, hitPos.y + 0.35, hitPos.z, 14, 1.05, 0.45, 1.05, 0.24);
		sl.sendParticles(CALCITE_PARTICLE, hitPos.x, hitPos.y + 0.40, hitPos.z, 10, 0.95, 0.45, 0.95, 0.22);
		sl.sendParticles(AMETHYST_PARTICLE, hitPos.x, hitPos.y + 0.55, hitPos.z, 16, 1.00, 0.65, 1.00, 0.25);

		AABB box = new AABB(
			hitPos.x - IMPACT_RADIUS, hitPos.y - 1.2, hitPos.z - IMPACT_RADIUS,
			hitPos.x + IMPACT_RADIUS, hitPos.y + 3.2, hitPos.z + IMPACT_RADIUS
		);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			e.isAlive() && !e.isSpectator()
				&& (owner == null || e != owner)
				&& !(e instanceof AmethystArchonEntity)
		);

		double maxR2 = IMPACT_RADIUS * IMPACT_RADIUS;
		long nowTick = sl.getGameTime();
		for (LivingEntity victim : victims) {
			double dx = victim.getX() - hitPos.x;
			double dz = victim.getZ() - hitPos.z;
			if (dx * dx + dz * dz > maxR2) {
				continue;
			}
			// Anti-one-shot guard: at most 1 stalactite impact hit per victim within 6 ticks (0.30s)!
			if (owner != null && !owner.tryMarkStalactiteHit(victim.getUUID(), nowTick)) {
				continue;
			}
			boolean hurt = owner != null
				? victim.hurt(this.damageSources().mobAttack(owner), IMPACT_DAMAGE)
				: victim.hurt(this.damageSources().generic(), IMPACT_DAMAGE);
			if (hurt) {
				Vec3 push = new Vec3(dx, 0.0, dz);
				Vec3 norm = push.lengthSqr() > 1.0E-4 ? push.normalize() : new Vec3(0.0, 0.0, 1.0);
				victim.setDeltaMovement(victim.getDeltaMovement().add(norm.x * 0.48, 0.36, norm.z * 0.48));
				victim.hurtMarked = true;
			}
		}

		this.discard();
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
	protected void readAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "stalactite_ctrl", 0, state ->
			state.setAndContinue(ANIM_IDLE)
		));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


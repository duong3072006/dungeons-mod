package com.chroniclekeeps.entity;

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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.UUID;

/**
 * Visual &amp; tactile 3D root cage entity ({@code chroniclekeeps:entangling_root}) that erupts beneath a snared
 * target's feet, clamps tightly for 60 ticks (3.0 seconds), and withers/splinters away on expiry.
 *
 * <ul>
 *   <li>No gravity ({@code setNoGravity(true)}), zero knockback/collision blocking ({@code noPhysics = true},
 *       not pickable/pushable so players can still freely aim &amp; swing weapons against nearby foes).</li>
 *   <li>Synchronized 3-stage GeckoLib lifecycle:
 *       {@code grow} (0.0–0.3s, ticks 0–5), {@code hold} (0.3–2.7s, ticks 6–53), {@code wither} (2.7–3.0s, ticks 54–60).</li>
 * </ul>
 */
public class EntanglingRootEntity extends Entity implements GeoEntity {
	public static final int LIFETIME_TICKS = 60; // 3.0 seconds exact
	private static final int GROW_END_TICK   = 6;  // 0.30s
	private static final int WITHER_START_TICK = 54; // 2.70s

	private static final RawAnimation GEO_GROW   = RawAnimation.begin().thenPlayAndHold("animation.root_trap.grow");
	private static final RawAnimation GEO_HOLD   = RawAnimation.begin().thenLoop("animation.root_trap.hold");
	private static final RawAnimation GEO_WITHER = RawAnimation.begin().thenPlayAndHold("animation.root_trap.wither");

	private static final DustParticleOptions MOSS_SPORE_DUST =
		new DustParticleOptions(new Vector3f(0.18f, 0.30f, 0.14f), 1.15f); // #2E4D24
	private static final DustParticleOptions THORN_GLINT_DUST =
		new DustParticleOptions(new Vector3f(0.0f, 1.0f, 0.533f), 0.95f);  // #00FF88

	private static final EntityDataAccessor<Integer> DATA_BOUND_ENTITY_ID =
		SynchedEntityData.defineId(EntanglingRootEntity.class, EntityDataSerializers.INT);

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	@Nullable
	private UUID boundVictimUuid;
	private double rootX;
	private double rootZ;
	private int remainingTicks = LIFETIME_TICKS;
	private boolean witherShattered = false;

	public EntanglingRootEntity(EntityType<? extends EntanglingRootEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
		this.setInvulnerable(true);
	}

	public EntanglingRootEntity(EntityType<? extends EntanglingRootEntity> type, Level level, LivingEntity victim) {
		this(type, level);
		this.boundVictimUuid = victim.getUUID();
		this.rootX = victim.getX();
		this.rootZ = victim.getZ();
		this.entityData.set(DATA_BOUND_ENTITY_ID, victim.getId());
		this.setPos(this.rootX, victim.getY(), this.rootZ);
		this.setYRot(victim.getYRot());
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_BOUND_ENTITY_ID, -1);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "root_trap_cycle", 2, state -> {
			int age = this.tickCount;
			if (age < GROW_END_TICK) {
				return state.setAndContinue(GEO_GROW);
			}
			if (age < WITHER_START_TICK) {
				return state.setAndContinue(GEO_HOLD);
			}
			return state.setAndContinue(GEO_WITHER);
		}));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}

	@Override
	public boolean isPickable() {
		return false; // Players attacking enemies inside melee range never click the root trap hitbox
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
	public boolean isInvulnerableTo(DamageSource source) {
		return true;
	}

	@Override
	public void push(Entity entity) {
		// Knockback immune static snare cage
	}

	@Override
	public void tick() {
		super.tick();
		this.setDeltaMovement(0.0, 0.0, 0.0);

		if (this.level().isClientSide()) {
			spawnClientParticles();
			return;
		}

		// Keep Y flush with ground if the bound victim settled downward onto the floor during tick 1..4
		if (this.boundVictimUuid != null && this.level() instanceof ServerLevel sl) {
			Entity target = sl.getEntity(this.boundVictimUuid);
			if (target instanceof LivingEntity victim && victim.isAlive()) {
				this.setPos(this.rootX, Math.min(this.getY(), victim.getY()), this.rootZ);
			}
		}

		if (this.tickCount >= WITHER_START_TICK && !this.witherShattered && this.level() instanceof ServerLevel sl) {
			this.witherShattered = true;
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.JUNGLE_LOG.defaultBlockState()),
				this.getX(), this.getY() + 0.45, this.getZ(),
				18, 0.42, 0.35, 0.42, 0.14
			);
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSS_BLOCK.defaultBlockState()),
				this.getX(), this.getY() + 0.35, this.getZ(),
				14, 0.45, 0.25, 0.45, 0.10
			);
			sl.playSound(null, this.blockPosition(), SoundEvents.WOOD_BREAK, SoundSource.HOSTILE, 0.9f, 0.85f);
		}

		this.remainingTicks--;
		if (this.remainingTicks <= 0 || this.tickCount >= LIFETIME_TICKS) {
			this.discard();
		}
	}

	private void spawnClientParticles() {
		// Erupting dirt/wood crumbs while surging out of floor (0.0 - 0.3s)
		if (this.tickCount < GROW_END_TICK) {
			for (int i = 0; i < 3; i++) {
				this.level().addParticle(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState()),
					this.getX() + (this.random.nextDouble() - 0.5) * 0.85,
					this.getY() + 0.15,
					this.getZ() + (this.random.nextDouble() - 0.5) * 0.85,
					(this.random.nextDouble() - 0.5) * 0.12, 0.14, (this.random.nextDouble() - 0.5) * 0.12
				);
			}
		} else if (this.tickCount < WITHER_START_TICK && this.tickCount % 3 == 0) {
			// Constricted moss spores & venomous thorn sparks during hold (0.3 - 2.7s)
			double ang = this.random.nextDouble() * Math.PI * 2.0;
			double rad = 0.35 + this.random.nextDouble() * 0.25;
			this.level().addParticle(
				MOSS_SPORE_DUST,
				this.getX() + Math.cos(ang) * rad,
				this.getY() + 0.35 + this.random.nextDouble() * 0.55,
				this.getZ() + Math.sin(ang) * rad,
				0.0, 0.02, 0.0
			);
			if (this.tickCount % 6 == 0) {
				this.level().addParticle(
					THORN_GLINT_DUST,
					this.getX() + Math.cos(ang) * 0.32,
					this.getY() + 0.45 + this.random.nextDouble() * 0.4,
					this.getZ() + Math.sin(ang) * 0.32,
					0.0, 0.015, 0.0
				);
			}
		}
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		this.remainingTicks = tag.contains("RemainingTicks") ? tag.getInt("RemainingTicks") : LIFETIME_TICKS;
		if (tag.hasUUID("BoundVictim")) {
			this.boundVictimUuid = tag.getUUID("BoundVictim");
		}
		if (tag.contains("RootX")) this.rootX = tag.getDouble("RootX");
		if (tag.contains("RootZ")) this.rootZ = tag.getDouble("RootZ");
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		tag.putInt("RemainingTicks", this.remainingTicks);
		if (this.boundVictimUuid != null) {
			tag.putUUID("BoundVictim", this.boundVictimUuid);
		}
		tag.putDouble("RootX", this.rootX);
		tag.putDouble("RootZ", this.rootZ);
	}
}


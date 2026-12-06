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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.List;
import java.util.UUID;

/**
 * Erupting thorny swamp mangrove root spike spawned by {@link SwampBogWardenEntity}'s Floor-Stomp skill.
 * Shows green toxic spore telegraph on the floor during warmup, bursts violently upward on Beat 2,
 * deals physical/mire pierce damage + {@link MobEffects#POISON}, and wilts away cleanly.
 */
public class SwampRootSpikeEntity extends Entity {
	public static final int ERUPT_TICK       = 4;
	public static final int HOLD_TICKS       = 32;
	public static final int RETRACT_TICKS    = 8;
	public static final int TOTAL_LIFE_TICKS = ERUPT_TICK + HOLD_TICKS + RETRACT_TICKS; // 44 ticks

	private static final DustParticleOptions TOXIC_WARN_DUST =
		new DustParticleOptions(new Vector3f(0.18f, 0.91f, 0.54f), 1.45f); // #2EE88A

	private static final EntityDataAccessor<Integer> DATA_WARMUP =
		SynchedEntityData.defineId(SwampRootSpikeEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_AGE =
		SynchedEntityData.defineId(SwampRootSpikeEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_HEIGHT_SCALE =
		SynchedEntityData.defineId(SwampRootSpikeEntity.class, EntityDataSerializers.FLOAT);

	@Nullable
	private LivingEntity owner;
	@Nullable
	private UUID ownerUUID;
	private float damage = 13.0f;
	private int waveId = 0;
	private boolean dealtDamage = false;

	public SwampRootSpikeEntity(EntityType<? extends SwampRootSpikeEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	public SwampRootSpikeEntity(
		EntityType<? extends SwampRootSpikeEntity> type,
		Level level,
		double x,
		double y,
		double z,
		float yRot,
		int warmupTicks,
		float damage,
		float heightScale,
		int waveId,
		@Nullable LivingEntity owner
	) {
		this(type, level);
		this.setPos(x, y, z);
		this.setYRot(yRot);
		this.entityData.set(DATA_WARMUP, Math.max(0, warmupTicks));
		this.entityData.set(DATA_HEIGHT_SCALE, heightScale);
		this.damage = damage;
		this.waveId = waveId;
		this.owner = owner;
		this.ownerUUID = (owner != null) ? owner.getUUID() : null;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_WARMUP, 0);
		builder.define(DATA_AGE, 0);
		builder.define(DATA_HEIGHT_SCALE, 1.0f);
	}

	public int getWarmupTicks() {
		return this.entityData.get(DATA_WARMUP);
	}

	public int getSpikeAge() {
		return this.entityData.get(DATA_AGE);
	}

	public float getHeightScale() {
		return this.entityData.get(DATA_HEIGHT_SCALE);
	}

	@Nullable
	public UUID getOwnerUUID() {
		return this.ownerUUID;
	}

	public float getAnimationProgress(float partialTick) {
		if (getWarmupTicks() > 0) {
			return 0.0f;
		}
		float age = getSpikeAge() + partialTick;
		if (age < ERUPT_TICK) {
			float t = age / (float) ERUPT_TICK;
			return 1.0f - (1.0f - t) * (1.0f - t);
		}
		if (age < ERUPT_TICK + HOLD_TICKS) {
			return 1.0f;
		}
		float out = (TOTAL_LIFE_TICKS - age) / (float) RETRACT_TICKS;
		return Math.max(0.0f, Math.min(1.0f, out));
	}

	@Nullable
	public LivingEntity getOwner() {
		if (this.owner == null && this.ownerUUID != null && this.level() instanceof ServerLevel sl) {
			Entity found = sl.getEntity(this.ownerUUID);
			if (found instanceof LivingEntity le) {
				this.owner = le;
			}
		}
		return this.owner;
	}

	public void wiltImmediately() {
		if (this.level() instanceof ServerLevel sl) {
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MANGROVE_ROOTS.defaultBlockState()),
				this.getX(), this.getY() + 0.8, this.getZ(),
				5, 0.24, 0.42, 0.24, 0.08
			);
		}
		this.discard();
	}

	@Override
	public void tick() {
		super.tick();

		if (!this.level().isClientSide && this.ownerUUID != null) {
			LivingEntity boss = getOwner();
			if (boss == null || !boss.isAlive() || boss.isRemoved()) {
				wiltImmediately();
				return;
			}
		}

		int warmup = getWarmupTicks();
		if (warmup > 0) {
			if (!this.level().isClientSide) {
				this.entityData.set(DATA_WARMUP, warmup - 1);
				if (this.level() instanceof ServerLevel sl && warmup % 2 == 0) {
					sl.sendParticles(TOXIC_WARN_DUST, this.getX(), this.getY() + 0.14, this.getZ(), 2, 0.24, 0.05, 0.24, 0.01);
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
						this.getX(), this.getY() + 0.08, this.getZ(),
						1, 0.20, 0.04, 0.20, 0.02
					);
				}
			}
			return;
		}

		int age = getSpikeAge();
		if (!this.level().isClientSide) {
			if (age == 0) {
				if (this.random.nextFloat() < 0.30f) {
					this.playSound(SoundEvents.MANGROVE_ROOTS_BREAK, 0.65f, 0.75f + this.random.nextFloat() * 0.28f);
				}
				if (this.level() instanceof ServerLevel sl) {
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
						this.getX(), this.getY() + 0.55, this.getZ(),
						5, 0.24, 0.38, 0.24, 0.09
					);
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MANGROVE_ROOTS.defaultBlockState()),
						this.getX(), this.getY() + 0.70, this.getZ(),
						4, 0.24, 0.42, 0.24, 0.08
					);
					sl.sendParticles(ParticleTypes.ITEM_SLIME, this.getX(), this.getY() + 0.85, this.getZ(), 3, 0.25, 0.45, 0.25, 0.05);
				}
			}

			if (!this.dealtDamage && age >= 1 && age <= 8) {
				this.dealtDamage = true;
				applyRootHit();
			}

			// Ambient glowing green poison spore wisps while root cluster stands erupted
			if (age >= ERUPT_TICK && age < ERUPT_TICK + HOLD_TICKS && age % 5 == 0 && this.level() instanceof ServerLevel sl) {
				sl.sendParticles(TOXIC_WARN_DUST, this.getX(), this.getY() + 0.9 * getHeightScale(), this.getZ(), 1, 0.28, 0.35, 0.28, 0.01);
			}

			if (age >= TOTAL_LIFE_TICKS) {
				if (this.level() instanceof ServerLevel sl) {
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
						this.getX(), this.getY() + 0.45, this.getZ(),
						3, 0.20, 0.28, 0.20, 0.05
					);
				}
				this.discard();
				return;
			}
			this.entityData.set(DATA_AGE, age + 1);
		}
	}

	private void applyRootHit() {
		LivingEntity attacker = getOwner();
		AABB hitBox = this.getBoundingBox().inflate(0.55, 0.65, 0.55);
		List<LivingEntity> victims = this.level().getEntitiesOfClass(LivingEntity.class, hitBox);
		for (LivingEntity target : victims) {
			if (!target.isAlive() || target == attacker) continue;
			if (target instanceof SwampBogWardenEntity) continue;
			if (attacker instanceof SwampBogWardenEntity boss && !boss.markRootWaveHit(this.waveId, target.getUUID())) {
				continue;
			}
			var src = (attacker != null)
				? this.damageSources().mobAttack(attacker)
				: this.damageSources().magic();
			if (target.hurt(src, this.damage)) {
				target.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));           // Poison II (5.0s)
				target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0)); // Slowness I (2.0s)
				Vec3 curVel = target.getDeltaMovement();
				target.setDeltaMovement(curVel.x, Math.max(curVel.y, 0.42), curVel.z);
				target.hurtMarked = true;
			}
		}
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		this.entityData.set(DATA_WARMUP, tag.getInt("Warmup"));
		this.entityData.set(DATA_AGE, tag.getInt("SpikeAge"));
		this.entityData.set(DATA_HEIGHT_SCALE, tag.contains("HeightScale") ? tag.getFloat("HeightScale") : 1.0f);
		this.damage = tag.contains("Damage") ? tag.getFloat("Damage") : 13.0f;
		this.waveId = tag.getInt("WaveId");
		this.dealtDamage = tag.getBoolean("DealtDamage");
		if (tag.hasUUID("Owner")) {
			this.ownerUUID = tag.getUUID("Owner");
		}
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		tag.putInt("Warmup", getWarmupTicks());
		tag.putInt("SpikeAge", getSpikeAge());
		tag.putFloat("HeightScale", getHeightScale());
		tag.putFloat("Damage", this.damage);
		tag.putInt("WaveId", this.waveId);
		tag.putBoolean("DealtDamage", this.dealtDamage);
		if (this.ownerUUID != null) {
			tag.putUUID("Owner", this.ownerUUID);
		}
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}
}


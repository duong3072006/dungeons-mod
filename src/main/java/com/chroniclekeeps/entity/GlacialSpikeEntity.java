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
 * Erupting jagged glacial ice crystal spike spawned by {@link IceTigerBossEntity}'s circular frost spike storm.
 * Erupts rapidly over 4 ticks, holds at full height for 32 ticks (~1.6s), and shatters cleanly or immediately upon Boss death.
 */
public class GlacialSpikeEntity extends Entity {
	public static final int ERUPT_TICK       = 4;  // Fast scale Y 0.0 -> 1.0 in ~3-4 ticks
	public static final int HOLD_TICKS       = 32; // Held for 30-35 ticks (~1.6s)
	public static final int RETRACT_TICKS    = 6;
	public static final int TOTAL_LIFE_TICKS = ERUPT_TICK + HOLD_TICKS + RETRACT_TICKS; // 42 ticks

	private static final DustParticleOptions CYAN_FROST_DUST =
		new DustParticleOptions(new Vector3f(0.0f, 1.0f, 1.0f), 1.35f);

	private static final EntityDataAccessor<Integer> DATA_WARMUP =
		SynchedEntityData.defineId(GlacialSpikeEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_AGE =
		SynchedEntityData.defineId(GlacialSpikeEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_HEIGHT_SCALE =
		SynchedEntityData.defineId(GlacialSpikeEntity.class, EntityDataSerializers.FLOAT);

	@Nullable
	private LivingEntity owner;
	@Nullable
	private UUID ownerUUID;
	private float damage = 12.0f;
	private int waveId = 0;
	private boolean dealtDamage = false;

	public GlacialSpikeEntity(EntityType<? extends GlacialSpikeEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	public GlacialSpikeEntity(
		EntityType<? extends GlacialSpikeEntity> type,
		Level level,
		double x,
		double y,
		double z,
		float yRot,
		int warmupTicks,
		float damage,
		int waveId,
		@Nullable LivingEntity owner
	) {
		this(type, level, x, y, z, yRot, warmupTicks, damage, 1.0f, waveId, owner);
	}

	public GlacialSpikeEntity(
		EntityType<? extends GlacialSpikeEntity> type,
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

	/**
	 * Normalized vertical emergence [0.0 .. 1.0] used by the client renderer:
	 * rapid rise over 4 ticks, 32-tick full lock, smooth 6-tick sink/shatter.
	 */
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

	public void shatterImmediately() {
		if (this.level() instanceof ServerLevel sl) {
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
				this.getX(), this.getY() + 0.75, this.getZ(),
				6, 0.24, 0.42, 0.24, 0.08
			);
		}
		this.discard();
	}

	@Override
	public void tick() {
		super.tick();

		// Automatically clean up all spikes if the owning Boss died or was removed
		if (!this.level().isClientSide && this.ownerUUID != null) {
			LivingEntity boss = getOwner();
			if (boss == null || !boss.isAlive() || boss.isRemoved()) {
				shatterImmediately();
				return;
			}
		}

		int warmup = getWarmupTicks();
		if (warmup > 0) {
			if (!this.level().isClientSide) {
				this.entityData.set(DATA_WARMUP, warmup - 1);
				if (this.level() instanceof ServerLevel sl && warmup % 2 == 0) {
					sl.sendParticles(CYAN_FROST_DUST, this.getX(), this.getY() + 0.12, this.getZ(), 2, 0.22, 0.05, 0.22, 0.01);
				}
			}
			return;
		}

		int age = getSpikeAge();
		if (!this.level().isClientSide) {
			if (age == 0) {
				if (this.random.nextFloat() < 0.35f) {
					this.playSound(SoundEvents.GLASS_BREAK, 0.55f, 1.25f + this.random.nextFloat() * 0.30f);
				}
				if (this.level() instanceof ServerLevel sl) {
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
						this.getX(), this.getY() + 0.55, this.getZ(),
						5, 0.24, 0.38, 0.24, 0.09
					);
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
						this.getX(), this.getY() + 0.65, this.getZ(),
						4, 0.24, 0.40, 0.24, 0.08
					);
					sl.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 0.85, this.getZ(), 3, 0.25, 0.45, 0.25, 0.04);
				}
			}

			if (!this.dealtDamage && age >= 1 && age <= 8) {
				this.dealtDamage = true;
				applySpikeHit();
			}

			if (age >= TOTAL_LIFE_TICKS) {
				if (this.level() instanceof ServerLevel sl) {
					sl.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
						this.getX(), this.getY() + 0.65, this.getZ(),
						4, 0.20, 0.32, 0.20, 0.06
					);
				}
				this.discard();
				return;
			}
			this.entityData.set(DATA_AGE, age + 1);
		}
	}

	private void applySpikeHit() {
		LivingEntity attacker = getOwner();
		AABB hitBox = this.getBoundingBox().inflate(0.55, 0.55, 0.55);
		List<LivingEntity> victims = this.level().getEntitiesOfClass(LivingEntity.class, hitBox);
		for (LivingEntity target : victims) {
			if (!target.isAlive() || target == attacker) continue;
			if (target instanceof IceTigerBossEntity || target instanceof FrostCubEntity) continue;
			if (attacker instanceof IceTigerBossEntity boss && !boss.markWaveHit(this.waveId, target.getUUID())) {
				continue;
			}
			var src = (attacker != null)
				? this.damageSources().indirectMagic(this, attacker)
				: this.damageSources().magic();
			if (target.hurt(src, this.damage)) {
				target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 2)); // Slowness III 3.5s
				target.setTicksFrozen(Math.min(300, target.getTicksFrozen() + 140));
				Vec3 curVel = target.getDeltaMovement();
				target.setDeltaMovement(curVel.x, Math.max(curVel.y, 0.44), curVel.z);
				target.hurtMarked = true;
			}
		}
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		this.entityData.set(DATA_WARMUP, tag.getInt("Warmup"));
		this.entityData.set(DATA_AGE, tag.getInt("SpikeAge"));
		this.entityData.set(DATA_HEIGHT_SCALE, tag.contains("HeightScale") ? tag.getFloat("HeightScale") : 1.0f);
		this.damage = tag.contains("Damage") ? tag.getFloat("Damage") : 12.0f;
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

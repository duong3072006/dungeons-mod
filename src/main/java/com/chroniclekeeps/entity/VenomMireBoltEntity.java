package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

/**
 * Toxic mud &amp; bioluminescent spore volley ({@code chroniclekeeps:venom_mire_bolt}) spat by the 4-headed
 * {@link SwampBogWardenEntity}. Splashes a 2.8-block mire burst inflicting 10.0 damage, Slowness II (3s), and Poison II (3s).
 */
public class VenomMireBoltEntity extends ThrowableProjectile {
	public static final double SPLASH_RADIUS = 2.8;
	public static final float  IMPACT_DAMAGE = 10.0f;

	private static final DustParticleOptions JADE_SPORE_DUST =
		new DustParticleOptions(new Vector3f(0.18f, 0.91f, 0.54f), 1.35f); // #2EE88A

	private float impactDamage = IMPACT_DAMAGE;
	private boolean detonated = false;

	public VenomMireBoltEntity(EntityType<? extends VenomMireBoltEntity> type, Level level) {
		super(type, level);
	}

	public VenomMireBoltEntity(Level level, LivingEntity shooter, float damage) {
		super(ModEntities.VENOM_MIRE_BOLT, shooter, level);
		this.impactDamage = damage;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
	}

	@Override
	protected double getDefaultGravity() {
		return 0.038;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide) {
			if (this.tickCount % 2 == 0) {
				this.level().addParticle(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
					this.getX(), this.getY() + 0.2, this.getZ(),
					(this.random.nextDouble() - 0.5) * 0.08, 0.04, (this.random.nextDouble() - 0.5) * 0.08
				);
				this.level().addParticle(JADE_SPORE_DUST, this.getX(), this.getY() + 0.25, this.getZ(), 0.0, 0.02, 0.0);
				this.level().addParticle(ParticleTypes.ITEM_SLIME, this.getX(), this.getY() + 0.2, this.getZ(), 0.0, 0.0, 0.0);
			}
		} else if (this.tickCount > 120) {
			this.discard();
		}
	}

	@Override
	protected void onHitEntity(EntityHitResult result) {
		super.onHitEntity(result);
		if (this.level().isClientSide) return;
		Entity hit = result.getEntity();
		Entity owner = this.getOwner();
		if (hit == owner || hit instanceof SwampBogWardenEntity) {
			return;
		}
		detonateMire(result.getLocation());
	}

	@Override
	protected void onHit(HitResult result) {
		super.onHit(result);
		if (!this.level().isClientSide && result.getType() == HitResult.Type.BLOCK) {
			detonateMire(result.getLocation());
		}
	}

	private void detonateMire(Vec3 impactPos) {
		if (this.detonated || this.isRemoved()) return;
		this.detonated = true;

		if (this.level() instanceof ServerLevel sl) {
			Entity owner = this.getOwner();
			LivingEntity livingOwner = owner instanceof LivingEntity lo ? lo : null;

			AABB splashBox = new AABB(
				impactPos.x - SPLASH_RADIUS, impactPos.y - SPLASH_RADIUS, impactPos.z - SPLASH_RADIUS,
				impactPos.x + SPLASH_RADIUS, impactPos.y + SPLASH_RADIUS, impactPos.z + SPLASH_RADIUS
			);
			List<LivingEntity> victims = sl.getEntitiesOfClass(
				LivingEntity.class,
				splashBox,
				e -> e.isAlive() && e != owner && !(e instanceof SwampBogWardenEntity)
					&& e.position().distanceToSqr(impactPos) <= (SPLASH_RADIUS + 0.5) * (SPLASH_RADIUS + 0.5)
			);
			for (LivingEntity victim : victims) {
				victim.hurt(this.damageSources().mobProjectile(this, livingOwner), this.impactDamage);
				victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1)); // Slowness II 3s
				victim.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 1));            // Poison II 3s
			}

			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
				impactPos.x, impactPos.y + 0.35, impactPos.z,
				24, 0.75, 0.45, 0.75, 0.14
			);
			sl.sendParticles(JADE_SPORE_DUST, impactPos.x, impactPos.y + 0.45, impactPos.z, 20, 0.8, 0.45, 0.8, 0.05);
			sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, impactPos.x, impactPos.y + 0.5, impactPos.z, 10, 0.65, 0.4, 0.65, 0.04);
			sl.playSound(null, this.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.35f, 0.68f);
			sl.playSound(null, this.blockPosition(), SoundEvents.MUD_BREAK, SoundSource.HOSTILE, 1.45f, 0.72f);
		}
		this.discard();
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putFloat("ImpactDamage", this.impactDamage);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (tag.contains("ImpactDamage")) {
			this.impactDamage = tag.getFloat("ImpactDamage");
		}
	}
}


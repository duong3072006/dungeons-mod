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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

/**
 * Colossal mossy monolith boulder ({@code chroniclekeeps:thrown_boulder}) ripped from the floor and hurled
 * by {@link JungleSentinelEntity} at any range (0..24 blocks).
 *
 * <ul>
 *   <li>Impact Shockwave Radius: {@code 3.5} blocks, dealing {@code 18.0} physical damage.</li>
 *   <li>Massive Super-Knockback: {@code horizontalForce = 2.4} (flings players 10–15 blocks) +
 *       {@code verticalForce = 0.85} (launches 3–5 blocks skyward).</li>
 *   <li>Shield Break: instantly shatters raised player shields and applies a 4-second (80-tick) cooldown.</li>
 * </ul>
 */
public class ThrownBoulderEntity extends ThrowableProjectile {
	public static final double IMPACT_RADIUS    = 3.5;
	public static final float  IMPACT_DAMAGE    = 18.0f;
	public static final double HORIZONTAL_FORCE = 2.4;
	public static final double VERTICAL_FORCE   = 0.85;
	public static final int    SHIELD_BREAK_TICKS = 80; // 4.0 seconds

	private static final DustParticleOptions MOSS_TRAIL =
		new DustParticleOptions(new Vector3f(0.32f, 0.56f, 0.18f), 1.45f);
	private static final DustParticleOptions EMERALD_SPARK =
		new DustParticleOptions(new Vector3f(0.0f, 1.0f, 0.533f), 1.35f);

	private float impactDamage = IMPACT_DAMAGE;
	private boolean detonated = false;

	public ThrownBoulderEntity(EntityType<? extends ThrownBoulderEntity> type, Level level) {
		super(type, level);
	}

	public ThrownBoulderEntity(Level level, LivingEntity shooter, float damage) {
		super(ModEntities.THROWN_BOULDER, shooter, level);
		this.impactDamage = damage;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		// No extra synced state required
	}

	@Override
	protected double getDefaultGravity() {
		return 0.048;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide) {
			if (this.tickCount % 2 == 0) {
				this.level().addParticle(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSSY_COBBLESTONE.defaultBlockState()),
					this.getX(), this.getY() + 0.45, this.getZ(),
					(this.random.nextDouble() - 0.5) * 0.10, 0.05, (this.random.nextDouble() - 0.5) * 0.10
				);
				this.level().addParticle(MOSS_TRAIL, this.getX(), this.getY() + 0.45, this.getZ(), 0.0, 0.01, 0.0);
			}
		} else if (this.tickCount > 140) {
			this.discard();
		}
	}

	@Override
	protected void onHitEntity(EntityHitResult result) {
		super.onHitEntity(result);
		if (this.level().isClientSide) {
			return;
		}
		Entity hit = result.getEntity();
		Entity owner = this.getOwner();
		if (hit == owner || hit instanceof JungleSentinelEntity) {
			return;
		}
		detonateBoulder(result.getLocation());
	}

	@Override
	protected void onHit(HitResult result) {
		super.onHit(result);
		if (!this.level().isClientSide && result.getType() == HitResult.Type.BLOCK) {
			detonateBoulder(result.getLocation());
		}
	}

	private void detonateBoulder(Vec3 impactPos) {
		if (this.detonated || this.isRemoved()) {
			return;
		}
		this.detonated = true;

		if (this.level() instanceof ServerLevel sl) {
			Entity owner = this.getOwner();
			LivingEntity livingOwner = owner instanceof LivingEntity lo ? lo : null;
			Vec3 flightDir = this.getDeltaMovement();
			double flightHoriz = Math.hypot(flightDir.x, flightDir.z);
			Vec3 fallbackDir = (flightHoriz > 1.0E-4)
				? new Vec3(flightDir.x / flightHoriz, 0.0, flightDir.z / flightHoriz)
				: new Vec3(1.0, 0.0, 0.0);

			AABB blastBox = new AABB(
				impactPos.x - IMPACT_RADIUS, impactPos.y - IMPACT_RADIUS, impactPos.z - IMPACT_RADIUS,
				impactPos.x + IMPACT_RADIUS, impactPos.y + IMPACT_RADIUS, impactPos.z + IMPACT_RADIUS
			);
			List<LivingEntity> victims = sl.getEntitiesOfClass(
				LivingEntity.class,
				blastBox,
				e -> e.isAlive() && e != owner && !(e instanceof JungleSentinelEntity)
					&& e.position().distanceToSqr(impactPos) <= (IMPACT_RADIUS + 0.6) * (IMPACT_RADIUS + 0.6)
			);

			for (LivingEntity victim : victims) {
				// Shield Break: instantly shatter raised shields & enforce 4-second (80t) cooldown!
				if (victim instanceof Player player && player.isBlocking()) {
					player.stopUsingItem();
					player.getCooldowns().addCooldown(Items.SHIELD, SHIELD_BREAK_TICKS);
					sl.broadcastEntityEvent(player, (byte) 30);
					sl.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BREAK, SoundSource.PLAYERS, 1.25f, 0.85f);
				}

				// 18.0 physical impact damage (bypasses newly broken shield!)
				victim.hurt(this.damageSources().mobProjectile(this, livingOwner), this.impactDamage);

				// Massive Super-Knockback: horizontalForce = 2.4 (10-15 block launch!) + verticalForce = 0.85 (3-5 blocks up!)
				Vec3 away = victim.position().subtract(impactPos);
				double distHoriz = Math.hypot(away.x, away.z);
				double nx = (distHoriz > 0.15) ? (away.x / distHoriz) : fallbackDir.x;
				double nz = (distHoriz > 0.15) ? (away.z / distHoriz) : fallbackDir.z;
				victim.setDeltaMovement(nx * HORIZONTAL_FORCE, VERTICAL_FORCE, nz * HORIZONTAL_FORCE);
				victim.hurtMarked = true;
			}

			// Massive temple rock explosion visual & audio feedback
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSSY_COBBLESTONE.defaultBlockState()),
				impactPos.x, impactPos.y + 0.5, impactPos.z,
				48, 1.35, 0.85, 1.35, 0.24
			);
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSS_BLOCK.defaultBlockState()),
				impactPos.x, impactPos.y + 0.5, impactPos.z,
				24, 1.2, 0.6, 1.2, 0.16
			);
			sl.sendParticles(EMERALD_SPARK, impactPos.x, impactPos.y + 0.6, impactPos.z, 16, 1.1, 0.6, 1.1, 0.05);
			sl.sendParticles(ParticleTypes.EXPLOSION, impactPos.x, impactPos.y + 0.6, impactPos.z, 2, 0.4, 0.4, 0.4, 0.0);
			sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.45f, 0.64f);
			sl.playSound(null, this.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 1.75f, 0.56f);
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


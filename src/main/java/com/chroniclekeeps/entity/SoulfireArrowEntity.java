package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import com.chroniclekeeps.registry.ModItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mũi Tên Hồn Hỏa ({@code chroniclekeeps:soulfire_arrow}) — Projectile fired by
 * {@link SoulfireSkeletonArcherEntity} or players wielding {@link com.chroniclekeeps.item.SoulfireArrowItem}.
 *
 * <ul>
 *   <li>Deals ~4.0 damage at archer release velocity ({@code baseDamage = 2.5}, speed {@code 1.6f}).</li>
 *   <li>Ignites living targets with Soul Fire for 3 seconds (60 ticks) accompanied by server-side
 *       {@code SOUL_FIRE_FLAME} + {@code SOUL} particle wisps.</li>
 *   <li>Applies {@code SLOWNESS I} for 2 seconds (40 ticks).</li>
 *   <li>Strictly Server-Safe: ZERO {@code net.minecraft.client.*} imports.</li>
 * </ul>
 */
public class SoulfireArrowEntity extends AbstractArrow {
	private static final int SOULFIRE_BURN_TICKS = 60; // 3.0 seconds
	private static final int SLOWNESS_TICKS = 40; // 2.0 seconds (Slowness I = amp 0)
	private static final Map<UUID, Integer> ACTIVE_SOUL_BURNS = new ConcurrentHashMap<>();
	private static boolean serverTickRegistered = false;

	public SoulfireArrowEntity(EntityType<? extends SoulfireArrowEntity> entityType, Level level) {
		super(entityType, level);
		this.setBaseDamage(2.5);
	}

	public SoulfireArrowEntity(
		Level level,
		LivingEntity shooter,
		ItemStack pickupItemStack,
		@Nullable ItemStack firedFromWeapon
	) {
		super(ModEntities.SOULFIRE_ARROW, shooter, level, pickupItemStack, firedFromWeapon);
		this.setBaseDamage(2.5);
	}

	public SoulfireArrowEntity(
		Level level,
		double x,
		double y,
		double z,
		ItemStack pickupItemStack,
		@Nullable ItemStack firedFromWeapon
	) {
		super(ModEntities.SOULFIRE_ARROW, x, y, z, level, pickupItemStack, firedFromWeapon);
		this.setBaseDamage(2.5);
	}

	public static void registerServerEvents() {
		if (serverTickRegistered) {
			return;
		}
		serverTickRegistered = true;
		ServerTickEvents.END_SERVER_TICK.register(SoulfireArrowEntity::tickActiveSoulBurns);
	}

	private static void tickActiveSoulBurns(MinecraftServer server) {
		if (ACTIVE_SOUL_BURNS.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, Integer>> it = ACTIVE_SOUL_BURNS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Integer> entry = it.next();
			int remaining = entry.getValue() - 1;
			if (remaining <= 0) {
				it.remove();
				continue;
			}
			LivingEntity target = findLivingEntity(server, entry.getKey());
			if (target == null || !target.isAlive() || !target.isOnFire()) {
				it.remove();
				continue;
			}
			entry.setValue(remaining);
			if (remaining % 3 == 0 && target.level() instanceof ServerLevel sl) {
				double px = target.getX();
				double py = target.getY() + target.getBbHeight() * 0.50;
				double pz = target.getZ();
				sl.sendParticles(
					ParticleTypes.SOUL_FIRE_FLAME,
					px, py, pz,
					3,
					target.getBbWidth() * 0.35, target.getBbHeight() * 0.30, target.getBbWidth() * 0.35,
					0.02
				);
				if (remaining % 6 == 0) {
					sl.sendParticles(
						ParticleTypes.SOUL,
						px, py + 0.25, pz,
						1,
						0.22, 0.22, 0.22,
						0.015
					);
				}
			}
		}
	}

	@Nullable
	private static LivingEntity findLivingEntity(MinecraftServer server, UUID uuid) {
		for (ServerLevel sl : server.getAllLevels()) {
			Entity found = sl.getEntity(uuid);
			if (found instanceof LivingEntity living) {
				return living;
			}
		}
		return null;
	}

	@Override
	public void tick() {
		super.tick();
		if (!this.level().isClientSide && !this.inGround && this.level() instanceof ServerLevel sl) {
			sl.sendParticles(
				ParticleTypes.SOUL_FIRE_FLAME,
				this.getX(), this.getY(), this.getZ(),
				1,
				0.04, 0.04, 0.04,
				0.008
			);
			if (this.tickCount % 3 == 0) {
				sl.sendParticles(
					ParticleTypes.SOUL,
					this.getX(), this.getY(), this.getZ(),
					1,
					0.05, 0.05, 0.05,
					0.005
				);
			}
		}
	}

	@Override
	protected void doPostHurtEffects(LivingEntity target) {
		super.doPostHurtEffects(target);
		// Soul Fire ignition (3s) + Slowness I (2s)
		target.igniteForSeconds(3.0f);
		target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOWNESS_TICKS, 0), this.getEffectSource());
		ACTIVE_SOUL_BURNS.put(target.getUUID(), SOULFIRE_BURN_TICKS);

		if (this.level() instanceof ServerLevel sl) {
			double hx = target.getX();
			double hy = target.getY() + target.getBbHeight() * 0.55;
			double hz = target.getZ();
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, hx, hy, hz, 12, 0.30, 0.35, 0.30, 0.07);
			sl.sendParticles(ParticleTypes.SOUL, hx, hy + 0.15, hz, 5, 0.25, 0.30, 0.25, 0.03);
			sl.playSound(null, hx, hy, hz, SoundEvents.SOUL_ESCAPE.value(), SoundSource.HOSTILE, 0.65f, 1.30f);
		}
	}

	@Override
	protected void onHitBlock(BlockHitResult result) {
		super.onHitBlock(result);
		if (this.level() instanceof ServerLevel sl) {
			sl.sendParticles(
				ParticleTypes.SOUL_FIRE_FLAME,
				result.getLocation().x, result.getLocation().y, result.getLocation().z,
				6, 0.15, 0.15, 0.15, 0.04
			);
			sl.sendParticles(
				ParticleTypes.SOUL,
				result.getLocation().x, result.getLocation().y, result.getLocation().z,
				2, 0.12, 0.12, 0.12, 0.02
			);
		}
	}

	@Override
	protected ItemStack getDefaultPickupItem() {
		return new ItemStack(ModItems.SOULFIRE_ARROW);
	}
}


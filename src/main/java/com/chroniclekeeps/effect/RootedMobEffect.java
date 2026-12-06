package com.chroniclekeeps.effect;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.RootedAnchorAccess;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.UUID;

/**
 * Custom status effect {@code chroniclekeeps:rooted}:
 * <ul>
 *   <li>Hard-locks movement speed and jump strength attributes to {@code 0.0} on both Server &amp; Client.</li>
 *   <li>Cancels horizontal &amp; upward velocity every tick and anchors {@code (X, Z)} coordinates server-side
 *       using relative rotation preservation ({@link RelativeMovement#Y_ROT}, {@link RelativeMovement#X_ROT})
 *       so players keep full 360° camera/combat control with zero visual rubberbanding.</li>
 *   <li>Deals {@code 3.0} armor-piercing magic damage every {@code 20} ticks (1.0 second) paired with
 *       {@code minecraft:block.wood.break} constricting sounds.</li>
 * </ul>
 */
public class RootedMobEffect extends MobEffect {
	public static final int DURATION_TICKS = 60; // 3.0 seconds
	public static final float THORN_DAMAGE_PER_SECOND = 3.0f;

	public RootedMobEffect() {
		super(MobEffectCategory.HARMFUL, 0x2E4D24);
		this.addAttributeModifier(
			Attributes.MOVEMENT_SPEED,
			ChronicleKeepsMod.id("effect.rooted_speed"),
			-1.0,
			AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
		);
		this.addAttributeModifier(
			Attributes.JUMP_STRENGTH,
			ChronicleKeepsMod.id("effect.rooted_jump"),
			-1.0,
			AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
		);
	}

	@Override
	public void onEffectStarted(LivingEntity entity, int amplifier) {
		super.onEffectStarted(entity, amplifier);
		if (entity instanceof RootedAnchorAccess access && !access.chroniclekeeps$hasRootAnchor()) {
			access.chroniclekeeps$setRootAnchor(entity.getX(), entity.getZ(), null);
		}
		// Immediately zero horizontal & upward motion at snare onset
		Vec3 vel = entity.getDeltaMovement();
		entity.setDeltaMovement(0.0, Math.min(0.0, vel.y), 0.0);
		if (!entity.level().isClientSide()) {
			entity.hurtMarked = true;
		}
	}

	@Override
	public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
		return true; // Run every single tick (20 TPS) for 100% continuous immobilization
	}

	@Override
	public boolean applyEffectTick(LivingEntity entity, int amplifier) {
		if (!entity.isAlive()) {
			return false;
		}

		// Always cancel horizontal momentum and upward jump impulse
		Vec3 vel = entity.getDeltaMovement();
		if (vel.x != 0.0 || vel.z != 0.0 || vel.y > 0.0) {
			entity.setDeltaMovement(0.0, Math.min(0.0, vel.y), 0.0);
			if (!entity.level().isClientSide()) {
				entity.hurtMarked = true;
			}
		}

		if (!(entity.level() instanceof ServerLevel sl)) {
			return true;
		}

		if (entity instanceof RootedAnchorAccess access) {
			if (!access.chroniclekeeps$hasRootAnchor()) {
				access.chroniclekeeps$setRootAnchor(entity.getX(), entity.getZ(), null);
			}
			double rootX = access.chroniclekeeps$getRootX();
			double rootZ = access.chroniclekeeps$getRootZ();

			// Anchor X/Z coordinates strictly onto the trap center without touching camera yaw/pitch or Y settling
			if (Math.abs(entity.getX() - rootX) > 1.0E-4 || Math.abs(entity.getZ() - rootZ) > 1.0E-4) {
				if (entity instanceof ServerPlayer sp && sp.connection != null) {
					sp.connection.teleport(
						rootX,
						sp.getY(),
						rootZ,
						sp.getYRot(),
						sp.getXRot(),
						EnumSet.of(RelativeMovement.Y, RelativeMovement.Y_ROT, RelativeMovement.X_ROT)
					);
				} else {
					entity.setPos(rootX, entity.getY(), rootZ);
				}
			}

			// Every 1.0 second (20 ticks): 3.0 armor-piercing magic damage + constricting wood-break sound
			int elapsed = access.chroniclekeeps$incrementRootTicks();
			if (elapsed % 20 == 0) {
				UUID casterUuid = access.chroniclekeeps$getRootCasterUuid();
				Entity caster = casterUuid != null ? sl.getEntity(casterUuid) : null;
				DamageSource magicSrc = caster != null
					? entity.damageSources().indirectMagic(caster, caster)
					: entity.damageSources().magic();
				entity.hurt(magicSrc, THORN_DAMAGE_PER_SECOND);
				sl.playSound(null, entity.blockPosition(), SoundEvents.WOOD_BREAK, SoundSource.HOSTILE, 1.15f, 0.72f);
				sl.sendParticles(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.JUNGLE_LOG.defaultBlockState()),
					rootX, entity.getY() + 0.45, rootZ,
					8, 0.35, 0.25, 0.35, 0.08
				);
			}
		}
		return true;
	}
}


package com.chroniclekeeps.entity;

import com.chroniclekeeps.effect.RootedMobEffect;
import com.chroniclekeeps.registry.ModEffects;
import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * Skill 3 AI Goal for {@link JungleSentinelEntity}: <b>Rễ Cây Trói Chân (Entangling Roots)</b>.
 *
 * <p>Two-beat choreography (cooldown 14 seconds = 280 ticks):</p>
 * <ol>
 *   <li><b>Nhịp 1 — Energy Charge (0.0s–1.0s, ticks 1–20):</b> halts movement, clenches fists at chest level,
 *       blazes eyes &amp; chest rune {@code #00FF88} with green magic/villager sparkles and forest tremor roar.</li>
 *   <li><b>Nhịp 2 — Root Cast (1.0s, tick 20 stomp):</b> stomps right foot into stone floor, scans every alive
 *       player within 24 blocks inside the Boss Room (or arena bounds), spawns {@link EntanglingRootEntity} under
 *       each foot, applies {@code chroniclekeeps:rooted} + {@code Jump Boost 128} for 60 ticks (3.0s) true
 *       immobilization, and erupts shattering earth particles ({@code block_crack:dirt}).</li>
 * </ol>
 */
public class JungleSentinelRootGoal extends Goal {
	public static final double CAST_RADIUS = 24.0;
	public static final int COOLDOWN_TICKS = 280; // 14.0 seconds
	private static final int CHARGE_CAST_TICK = 20; // 1.0s stomp cast!

	private final JungleSentinelEntity boss;
	private final List<LivingEntity> rootTargets = new ArrayList<>();
	private int skillTick = 0;
	private boolean castCompleted = false;

	public JungleSentinelRootGoal(JungleSentinelEntity boss) {
		this.boss = boss;
		this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
	}

	@Override
	public boolean canUse() {
		if (!this.boss.isAlive()) {
			return false;
		}
		// Never interrupt another active attack skill (Punch, Quake Slam, Boulder Throw)
		if (this.boss.getAnimState() != JungleSentinelEntity.ANIM_IDLE) {
			return false;
		}
		if (this.boss.getGlobalCooldown() > 0 || this.boss.getRootCooldown() > 0) {
			return false;
		}
		LivingEntity target = this.boss.getTarget();
		if (target == null || !target.isAlive()) {
			return false;
		}
		if (this.boss.distanceToSqr(target) > CAST_RADIUS * CAST_RADIUS) {
			return false;
		}
		AABB arena = this.boss.getBossBarArenaBox();
		return arena == null || arena.contains(target.position());
	}

	@Override
	public boolean canContinueToUse() {
		return this.boss.isAlive() && this.skillTick < JungleSentinelEntity.DUR_ROOT_BIND;
	}

	@Override
	public void start() {
		this.skillTick = 0;
		this.castCompleted = false;
		this.boss.getNavigation().stop();
		this.boss.beginAnimState(JungleSentinelEntity.ANIM_ROOT_BIND);
		collectRoomTargets();

		// Nhịp 1 sound: forest tremor roar + arcane emerald hum
		this.boss.playSound(SoundEvents.RAVAGER_ROAR, 1.35f, 0.54f);
		this.boss.playSound(SoundEvents.ENCHANTMENT_TABLE_USE, 1.4f, 0.65f);
	}

	@Override
	public void stop() {
		this.skillTick = 0;
		this.castCompleted = false;
		this.rootTargets.clear();
		this.boss.setRootCooldown(COOLDOWN_TICKS);
		this.boss.setGlobalCooldown(20);
		if (this.boss.getAnimState() == JungleSentinelEntity.ANIM_ROOT_BIND) {
			this.boss.endAnimState();
		}
	}

	@Override
	public void tick() {
		this.skillTick++;
		LivingEntity lookTarget = this.boss.getTarget();
		if (lookTarget != null && lookTarget.isAlive()) {
			this.boss.getLookControl().setLookAt(lookTarget, 30.0f, 30.0f);
		}

		if (!(this.boss.level() instanceof ServerLevel sl)) {
			return;
		}

		// Nhịp 1 (0.0s - 1.0s, ticks 1..20): chest rune + eyes blaze emerald green, radial ring sparkles
		if (this.skillTick <= CHARGE_CAST_TICK) {
			if (this.skillTick % 2 == 1) {
				emitChargeParticles(sl);
			}
			if (this.skillTick >= 8 && this.skillTick % 3 == 0) {
				collectRoomTargets();
				emitFloorWarningRings(sl);
			}
		}

		// Nhịp 2 (1.0s = tick 20): right foot stomps ground -> spawn EntanglingRootEntity + true immobilize 60t
		if (this.skillTick == CHARGE_CAST_TICK && !this.castCompleted) {
			this.castCompleted = true;
			collectRoomTargets();
			castRootsUnderTargets(sl);
		}
	}

	private void emitChargeParticles(ServerLevel sl) {
		float yawRad = this.boss.yBodyRot * ((float) Math.PI / 180.0f);
		double fx = this.boss.getX() - Math.sin(yawRad) * 1.15;
		double fz = this.boss.getZ() + Math.cos(yawRad) * 1.15;
		double fy = this.boss.getY() + 2.35;

		// Expanding radial emerald magic + happy_villager sparkles around chest rune & fists
		int count = 12;
		double ringRadius = 0.6 + (this.skillTick / (double) CHARGE_CAST_TICK) * 2.2;
		for (int i = 0; i < count; i++) {
			double ang = (Math.PI * 2.0 * i) / count + this.skillTick * 0.22;
			sl.sendParticles(
				ParticleTypes.HAPPY_VILLAGER,
				this.boss.getX() + Math.cos(ang) * ringRadius,
				this.boss.getY() + 1.15 + (i % 2) * 0.4,
				this.boss.getZ() + Math.sin(ang) * ringRadius,
				1, 0.1, 0.15, 0.1, 0.02
			);
		}
		sl.sendParticles(JungleSentinelEntity.EMERALD_RUNE_DUST, fx, fy, fz, 8, 0.45, 0.45, 0.45, 0.04);
		// Eye-level emerald surge at Y + 2.95
		sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, fx, this.boss.getY() + 2.95, fz, 5, 0.35, 0.25, 0.35, 0.03);
	}

	private void emitFloorWarningRings(ServerLevel sl) {
		for (LivingEntity victim : this.rootTargets) {
			if (!victim.isAlive()) continue;
			Vec3 pos = victim.position();
			for (int i = 0; i < 8; i++) {
				double ang = (Math.PI * 2.0 * i) / 8.0 + this.skillTick * 0.25;
				sl.sendParticles(
					JungleSentinelEntity.EMERALD_RUNE_DUST,
					pos.x + Math.cos(ang) * 1.15,
					pos.y + 0.12,
					pos.z + Math.sin(ang) * 1.15,
					1, 0.03, 0.03, 0.03, 0.01
				);
			}
		}
	}

	private void collectRoomTargets() {
		this.rootTargets.clear();
		if (!(this.boss.level() instanceof ServerLevel sl)) {
			return;
		}
		AABB bossRoom = this.boss.getBossBarArenaBox();
		AABB scanBox = bossRoom != null
			? bossRoom
			: this.boss.getBoundingBox().inflate(CAST_RADIUS, 12.0, CAST_RADIUS);

		List<ServerPlayer> players = sl.getEntitiesOfClass(
			ServerPlayer.class,
			scanBox,
			p -> p.isAlive() && !p.isSpectator() && !p.isCreative()
				&& p.distanceToSqr(this.boss) <= CAST_RADIUS * CAST_RADIUS
		);
		this.rootTargets.addAll(players);

		LivingEntity primary = this.boss.getTarget();
		if (primary != null && primary.isAlive()
			&& primary != this.boss
			&& !(primary instanceof JungleSentinelEntity)
			&& !(primary instanceof ServerPlayer sp && (sp.isSpectator() || sp.isCreative()))
			&& primary.distanceToSqr(this.boss) <= CAST_RADIUS * CAST_RADIUS
			&& (bossRoom == null || bossRoom.contains(primary.position()))
			&& !this.rootTargets.contains(primary)) {
			this.rootTargets.add(primary);
		}
	}

	private void castRootsUnderTargets(ServerLevel sl) {
		// Stomp thunder at boss foot
		sl.playSound(null, this.boss.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.HOSTILE, 1.55f, 0.50f);
		sl.playSound(null, this.boss.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 1.55f, 0.58f);
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSSY_STONE_BRICKS.defaultBlockState()),
			this.boss.getX(), this.boss.getY() + 0.25, this.boss.getZ(),
			28, 1.2, 0.35, 1.2, 0.18
		);

		for (LivingEntity victim : this.rootTargets) {
			if (!victim.isAlive() || victim == this.boss || victim instanceof JungleSentinelEntity) {
				continue;
			}
			double vx = victim.getX();
			double vy = victim.getY();
			double vz = victim.getZ();

			// 1. Lock server X/Z anchor right on current feet position
			if (victim instanceof RootedAnchorAccess access) {
				access.chroniclekeeps$setRootAnchor(vx, vz, this.boss.getUUID());
			}

			// 2. Apply True-Immobilize custom effect Rooted (60t = 3.0s) + Jump Boost 128 (locks Spacebar)
			victim.addEffect(new MobEffectInstance(ModEffects.ROOTED, RootedMobEffect.DURATION_TICKS, 0, false, true, true));
			victim.addEffect(new MobEffectInstance(MobEffects.JUMP, RootedMobEffect.DURATION_TICKS, 128, false, false, true));

			// 3. Zero horizontal & upward velocity immediately
			victim.setDeltaMovement(0.0, Math.min(0.0, victim.getDeltaMovement().y), 0.0);
			victim.hurtMarked = true;

			// 4. Spawn 3D GeckoLib EntanglingRootEntity visibly clamping legs for exact 60 ticks
			EntanglingRootEntity rootCage = new EntanglingRootEntity(ModEntities.ENTANGLING_ROOT, sl, victim);
			sl.addFreshEntity(rootCage);

			// 5. Erupting dirt/stone/moss debris (block_crack:dirt equivalent + jungle vine snap sound)
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState()),
				vx, vy + 0.25, vz,
				28, 0.55, 0.35, 0.55, 0.18
			);
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSS_BLOCK.defaultBlockState()),
				vx, vy + 0.4, vz,
				14, 0.5, 0.4, 0.5, 0.12
			);
			sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, vx, vy + 0.75, vz, 14, 0.55, 0.55, 0.55, 0.05);
			sl.sendParticles(JungleSentinelEntity.EMERALD_RUNE_DUST, vx, vy + 0.5, vz, 14, 0.45, 0.45, 0.45, 0.04);

			sl.playSound(null, victim.blockPosition(), SoundEvents.VINE_PLACE, SoundSource.HOSTILE, 1.65f, 0.62f);
			sl.playSound(null, victim.blockPosition(), SoundEvents.WOOD_BREAK, SoundSource.HOSTILE, 1.35f, 0.68f);
		}
	}
}


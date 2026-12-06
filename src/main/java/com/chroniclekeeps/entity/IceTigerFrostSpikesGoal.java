package com.chroniclekeeps.entity;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * Skill 2 AI Goal for {@link IceTigerBossEntity}: <b>Giant Glacial Spike Circle (Gai Băng Trồi Đất)</b>.
 *
 * <ul>
 *   <li><b>Radius:</b> Configurable within {@code [10.0 .. 15.0]} blocks (default {@link #SPIKE_RADIUS} {@code = 12.5}).</li>
 *   <li><b>Cooldown:</b> 12 seconds ({@code 240} ticks).</li>
 *   <li><b>Two-Beat Execution:</b>
 *       <ol>
 *         <li><i>Beat 1 — Giant Ground Telegraph ({@link #TELEGRAPH_TICKS} = 23 ticks / ~1.15s):</i> rears forepaws,
 *             emits frost warning roar + amethyst resonance/ice cracks, and traces the outer perimeter circle and
 *             concentric interior rings in {@code SNOWFLAKE}, {@code END_ROD}, and {@code BLUE_ICE} particles.</li>
 *         <li><i>Beat 2 — Simultaneous Eruption (tick 23):</i> forepaw slam spawns ~46 floor-snapped
 *             {@link GlacialSpikeEntity} pillars across the entire circle, triggers ice-shatter bursts, and strikes all
 *             enemies in the 12.5-block radius with armor-piercing frost damage, Slowness III (3.5s), freeze ticks, and light knockup.</li>
 *       </ol>
 *   </li>
 * </ul>
 */
public class IceTigerFrostSpikesGoal extends Goal {
	/** Configurable circle radius in [10.0, 15.0] blocks (default 12.5 blocks). */
	public static final double SPIKE_RADIUS    = 12.5;
	public static final int COOLDOWN_TICKS     = 240; // 12 seconds
	public static final int TELEGRAPH_TICKS    = 23;  // ~1.15s clear ground warning (22-24 ticks)
	public static final float SPIKE_DAMAGE     = 12.0f;
	public static final int MAX_SPIKE_COUNT    = 50;  // Performance cap (35-55 spikes across ~490 block^2)

	private static final double[] RING_RADII = {0.0, 2.8, 5.5, 8.4, 11.6};
	private static final int[]    RING_COUNTS = {1,   6,   10,  13,  16}; // Total = 46 balanced pillars

	private final IceTigerBossEntity boss;
	private final List<SpikeSlot> plannedSpikes = new ArrayList<>(MAX_SPIKE_COUNT);
	private final List<PerimeterSlot> ringTelegraphPts = new ArrayList<>(64);
	private Vec3 circleCenter = Vec3.ZERO;
	private int skillTick = 0;
	private boolean erupted = false;

	private record SpikeSlot(double x, double y, double z, float yaw, int warmup, float heightScale) {}
	private record PerimeterSlot(double x, double y, double z, boolean isOuterRim) {}

	public IceTigerFrostSpikesGoal(IceTigerBossEntity boss) {
		this.boss = boss;
		this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
	}

	@Override
	public boolean canUse() {
		if (!this.boss.isAlive()) {
			return false;
		}
		if (this.boss.getAnimState() != IceTigerBossEntity.ANIM_IDLE) {
			return false;
		}
		if (this.boss.getGlobalCooldown() > 0 || this.boss.getSpikeCooldown() > 0) {
			return false;
		}
		LivingEntity target = this.boss.getTarget();
		if (target == null || !target.isAlive()) {
			return false;
		}
		double dist = this.boss.distanceTo(target);
		return dist <= 16.0 && this.boss.hasLineOfSight(target);
	}

	@Override
	public boolean canContinueToUse() {
		return this.boss.isAlive() && this.skillTick < IceTigerBossEntity.DUR_GLACIAL_SPIKES;
	}

	@Override
	public void start() {
		this.skillTick = 0;
		this.erupted = false;
		this.boss.getNavigation().stop();
		this.boss.beginAnimState(IceTigerBossEntity.ANIM_GLACIAL_SPIKES);

		LivingEntity target = this.boss.getTarget();
		if (target != null && this.boss.distanceTo(target) > 4.0) {
			this.circleCenter = target.position();
		} else {
			this.circleCenter = this.boss.position();
		}

		if (this.boss.level() instanceof ServerLevel sl) {
			double centerY = findFloorY(sl, this.circleCenter.x, this.circleCenter.y, this.circleCenter.z);
			if (!Double.isNaN(centerY)) {
				this.circleCenter = new Vec3(this.circleCenter.x, centerY, this.circleCenter.z);
			}
			planConcentricLayout(sl);
		}

		// Beat 1 Warning Roar & Resonance
		this.boss.playSound(SoundEvents.POLAR_BEAR_WARNING, 1.35f, 0.72f);
		this.boss.playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.75f, 0.55f);
		this.boss.playSound(SoundEvents.GLASS_BREAK, 1.25f, 0.48f);
	}

	@Override
	public void stop() {
		this.skillTick = 0;
		this.erupted = false;
		this.plannedSpikes.clear();
		this.ringTelegraphPts.clear();
		this.boss.setSpikeCooldown(COOLDOWN_TICKS);
		this.boss.setGlobalCooldown(18);
		if (this.boss.getAnimState() == IceTigerBossEntity.ANIM_GLACIAL_SPIKES) {
			this.boss.endAnimState();
		}
	}

	@Override
	public void tick() {
		this.skillTick++;
		LivingEntity target = this.boss.getTarget();
		if (target != null && target.isAlive() && this.skillTick < TELEGRAPH_TICKS) {
			this.boss.getLookControl().setLookAt(target, 32.0f, 30.0f);
		}

		if (!(this.boss.level() instanceof ServerLevel sl)) {
			return;
		}

		// Beat 1 (ticks 1 .. 22): giant 12.5-block circle telegraph on floor
		if (this.skillTick < TELEGRAPH_TICKS) {
			if (this.skillTick % 2 == 1) {
				emitTelegraphParticles(sl);
			}
			if (this.skillTick == 12) {
				sl.playSound(null, BlockPos.containing(this.circleCenter), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.8f, 0.65f);
				sl.playSound(null, BlockPos.containing(this.circleCenter), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.3f, 0.54f);
			}
			return;
		}

		// Beat 2 (tick 23): Forepaws slam floor -> erupt all spikes & strike entire circle
		if (this.skillTick == TELEGRAPH_TICKS && !this.erupted) {
			this.erupted = true;
			triggerEruption(sl);
		}
	}

	private void planConcentricLayout(ServerLevel sl) {
		this.plannedSpikes.clear();
		this.ringTelegraphPts.clear();

		double cx = this.circleCenter.x;
		double cy = this.circleCenter.y;
		double cz = this.circleCenter.z;
		double activeRadius = Mth.clamp(SPIKE_RADIUS, 10.0, 15.0);

		// 1. Pre-resolve floor points for smooth visual perimeter + inner warning rings
		int rimSamples = 48;
		for (int i = 0; i < rimSamples; i++) {
			double ang = (Math.PI * 2.0 * i) / rimSamples;
			double px = cx + Math.cos(ang) * activeRadius;
			double pz = cz + Math.sin(ang) * activeRadius;
			double py = findFloorY(sl, px, cy, pz);
			if (!Double.isNaN(py)) {
				this.ringTelegraphPts.add(new PerimeterSlot(px, py, pz, true));
			}
		}
		for (double r : new double[]{activeRadius * 0.34, activeRadius * 0.67}) {
			int pts = r < 5.0 ? 16 : 28;
			for (int i = 0; i < pts; i++) {
				double ang = (Math.PI * 2.0 * i) / pts;
				double px = cx + Math.cos(ang) * r;
				double pz = cz + Math.sin(ang) * r;
				double py = findFloorY(sl, px, cy, pz);
				if (!Double.isNaN(py)) {
					this.ringTelegraphPts.add(new PerimeterSlot(px, py, pz, false));
				}
			}
		}

		// 2. Plan 46 FPS-friendly spike columns evenly distributed from center to rim (scaled to activeRadius)
		double scale = activeRadius / 12.5;
		for (int rIdx = 0; rIdx < RING_RADII.length && this.plannedSpikes.size() < MAX_SPIKE_COUNT; rIdx++) {
			double baseR = RING_RADII[rIdx] * scale;
			int count = RING_COUNTS[rIdx];
			double phase = (rIdx % 2 == 1) ? (Math.PI / count) : 0.0;

			for (int i = 0; i < count && this.plannedSpikes.size() < MAX_SPIKE_COUNT; i++) {
				double jitterR = (rIdx == 0) ? 0.0 : (this.boss.getRandom().nextDouble() - 0.5) * 0.75;
				double r = Mth.clamp(baseR + jitterR, 0.0, activeRadius - 0.35);
				double ang = phase + (Math.PI * 2.0 * i) / count + (this.boss.getRandom().nextDouble() - 0.5) * 0.14;
				double sx = cx + Math.cos(ang) * r;
				double sz = cz + Math.sin(ang) * r;
				double sy = findFloorY(sl, sx, cy, sz);
				if (Double.isNaN(sy)) {
					continue;
				}
				float yaw = (float) (ang * Mth.RAD_TO_DEG) + (this.boss.getRandom().nextFloat() - 0.5f) * 35.0f;
				int warmup = (r > activeRadius * 0.65) ? 1 : 0; // Near-simultaneous wave
				float heightScale = 0.90f + this.boss.getRandom().nextFloat() * 0.42f;
				this.plannedSpikes.add(new SpikeSlot(sx, sy, sz, yaw, warmup, heightScale));
			}
		}
	}

	private void emitTelegraphParticles(ServerLevel sl) {
		double spin = this.skillTick * 0.08;
		for (int i = 0; i < this.ringTelegraphPts.size(); i++) {
			PerimeterSlot pt = this.ringTelegraphPts.get(i);
			if (pt.isOuterRim) {
				// Crisp high-visibility perimeter circle markers
				if ((i + this.skillTick) % 2 == 0) {
					sl.sendParticles(ParticleTypes.END_ROD, pt.x, pt.y + 0.18, pt.z, 1, 0.05, 0.08, 0.05, 0.01);
				}
				sl.sendParticles(ParticleTypes.SNOWFLAKE, pt.x, pt.y + 0.15, pt.z, 1, 0.12, 0.08, 0.12, 0.02);
			} else if ((i + this.skillTick) % 3 == 0) {
				sl.sendParticles(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
					pt.x, pt.y + 0.12, pt.z,
					2, 0.14, 0.05, 0.14, 0.03
				);
			}
		}

		// Swirling frost mist & cyan crystal sparks around the boss forepaws while charging
		float yawRad = this.boss.yBodyRot * Mth.DEG_TO_RAD;
		double pawX = this.boss.getX() - Math.sin(yawRad) * 1.4;
		double pawZ = this.boss.getZ() + Math.cos(yawRad) * 1.4;
		sl.sendParticles(IceTigerBossEntity.CYAN_FROST_DUST, pawX, this.boss.getY() + 0.45, pawZ, 5, 0.65, 0.25, 0.65, 0.03);
		for (int k = 0; k < 4; k++) {
			double a = spin + k * (Math.PI * 0.5);
			double r = 2.0 + (this.skillTick / (double) TELEGRAPH_TICKS) * 8.0;
			double px = this.circleCenter.x + Math.cos(a) * r;
			double pz = this.circleCenter.z + Math.sin(a) * r;
			sl.sendParticles(ParticleTypes.SNOWFLAKE, px, this.circleCenter.y + 0.2, pz, 2, 0.25, 0.15, 0.25, 0.02);
		}
	}

	private void triggerEruption(ServerLevel sl) {
		int waveId = this.boss.nextSpikeWaveId();

		// Strong shattering ice-eruption audio at center & boss
		BlockPos centerBlock = BlockPos.containing(this.circleCenter);
		sl.playSound(null, centerBlock, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.35f, 1.15f);
		sl.playSound(null, centerBlock, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.75f, 0.72f);
		sl.playSound(null, centerBlock, SoundEvents.PLAYER_HURT_FREEZE, SoundSource.HOSTILE, 1.45f, 0.75f);
		sl.playSound(null, this.boss.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.HOSTILE, 0.9f, 1.55f);

		// 1. Spawn all floor-anchored GlacialSpikeEntity columns
		for (SpikeSlot slot : this.plannedSpikes) {
			GlacialSpikeEntity spike = new GlacialSpikeEntity(
				ModEntities.GLACIAL_SPIKE,
				sl,
				slot.x, slot.y, slot.z,
				slot.yaw,
				slot.warmup,
				SPIKE_DAMAGE,
				slot.heightScale,
				waveId,
				this.boss
			);
			sl.addFreshEntity(spike);
		}

		// 2. Burst ice shatter particles on outer perimeter
		for (int i = 0; i < this.ringTelegraphPts.size(); i += 2) {
			PerimeterSlot pt = this.ringTelegraphPts.get(i);
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
				pt.x, pt.y + 0.35, pt.z,
				3, 0.25, 0.35, 0.25, 0.14
			);
		}

		// 3. Area-wide frost eruption scan inside circle radius (10-15b, default 12.5b)
		double activeRadius = Mth.clamp(SPIKE_RADIUS, 10.0, 15.0);
		double radiusSq = activeRadius * activeRadius;
		AABB sweepBox = new AABB(
			this.circleCenter.x - activeRadius, this.circleCenter.y - 3.5, this.circleCenter.z - activeRadius,
			this.circleCenter.x + activeRadius, this.circleCenter.y + 4.5, this.circleCenter.z + activeRadius
		);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, sweepBox);
		for (LivingEntity victim : victims) {
			if (!victim.isAlive() || victim == this.boss) continue;
			if (victim instanceof IceTigerBossEntity || victim instanceof FrostCubEntity) continue;

			double dx = victim.getX() - this.circleCenter.x;
			double dz = victim.getZ() - this.circleCenter.z;
			if ((dx * dx + dz * dz) > radiusSq) {
				continue;
			}
			if (!this.boss.markWaveHit(waveId, victim.getUUID())) {
				continue;
			}

			if (victim.hurt(this.boss.damageSources().indirectMagic(this.boss, this.boss), SPIKE_DAMAGE)) {
				// Slowness III (amp = 2) for 3.5 seconds (70 ticks) + freeze + gentle vertical knockup
				victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 2));
				victim.setTicksFrozen(Math.min(300, victim.getTicksFrozen() + 140));
				Vec3 curVel = victim.getDeltaMovement();
				victim.setDeltaMovement(curVel.x, Math.max(curVel.y, 0.44), curVel.z);
				victim.hurtMarked = true;

				sl.sendParticles(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
					victim.getX(), victim.getY() + 0.7, victim.getZ(),
					12, 0.35, 0.45, 0.35, 0.12
				);
			}
		}
	}

	/**
	 * Searches within ±3 blocks vertically for a solid top floor surface with headroom, avoiding air-floating
	 * spikes or spikes clipping through low ceilings. Returns {@link Double#NaN} if no floor exists.
	 */
	private static double findFloorY(ServerLevel sl, double x, double refY, double z) {
		int bx = Mth.floor(x);
		int bz = Mth.floor(z);
		int startY = Mth.floor(refY) + 3;
		int minY = Mth.floor(refY) - 3;
		BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos(bx, startY, bz);

		for (int y = startY; y >= minY; y--) {
			mpos.set(bx, y, bz);
			BlockState floor = sl.getBlockState(mpos);
			if (floor.isAir() || !floor.isFaceSturdy(sl, mpos, Direction.UP)) {
				continue;
			}
			BlockPos abovePos = mpos.above();
			BlockState above = sl.getBlockState(abovePos);
			BlockState above2 = sl.getBlockState(abovePos.above());
			if (!above.isSolidRender(sl, abovePos) && !above2.isSolidRender(sl, abovePos.above())) {
				return y + 1.0;
			}
		}
		return Double.NaN;
	}
}

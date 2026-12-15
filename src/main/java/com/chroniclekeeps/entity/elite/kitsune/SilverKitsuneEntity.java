package com.chroniclekeeps.entity.elite.kitsune;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * ELITE BOSS: Silver Nine-Tailed Kitsune — Bạch Ngân Cửu Vĩ – Yêu Hồ Tinh Thể
 * ({@code chroniclekeeps:silver_kitsune}).
 *
 * <ul>
 *   <li>Completely isolated module ({@code com.chroniclekeeps.entity.elite.kitsune}): extends vanilla
 *       {@link Monster} + {@link GeoEntity} with zero dependency on existing bosses, wyverns, apes, creepers, or weapons.</li>
 *   <li><b>Elite BossBar:</b> {@link BossEvent.BossBarColor#RED}, {@link BossEvent.BossBarOverlay#NOTCHED_10},
 *       bold dark crimson ({@code 0xB80000}) title, tracking players within {@code 44.0} blocks.</li>
 *   <li><b>3 Balanced Non-Griefing Combat Skills:</b>
 *       (1) {@code Cursed Pounce &amp; Sweep} (6t crouch -> forward lunge bite + 9-tail knockback sweep);
 *       (2) {@code Amethyst Orb Barrage} (6–20b, 10s CD: 12t glowing roar -> 4 dodgeable homing orbs 4t apart,
 *           each hides from back &amp; smoothly regrows after 2.5s);
 *       (3) {@code Sigil Eruption} (15s CD: 16t stomp roar -> 3 telegraphed small ground sigils warning 20t / 1.0s
 *           before erupting into violet pillars with Slowness I 3s).</li>
 * </ul>
 */
public class SilverKitsuneEntity extends Monster implements GeoEntity {
	public static final float RENDER_SCALE      = 1.80f;
	public static final float HITBOX_WIDTH      = 2.55f;
	public static final float HITBOX_HEIGHT     = 2.60f;
	public static final float HITBOX_EYE_HEIGHT = 1.88f;

	public static final double BOSSBAR_RANGE = 44.0D;

	// Synced Elite Boss Combat Skills (5 distinct Kitsune skills!)
	public static final int ACTION_NONE           = 0;
	public static final int ACTION_POUNCE_SWEEP   = 1;
	public static final int ACTION_ORB_BARRAGE    = 2;
	public static final int ACTION_SIGIL_ERUPTION = 3;
	public static final int ACTION_PHANTOM_DASH   = 4;
	public static final int ACTION_SAKURA_TEMPEST = 5;

	public static final int POUNCE_TOTAL_TICKS       = 26;
	public static final int BARRAGE_TOTAL_TICKS      = 30;
	public static final int SIGIL_TOTAL_TICKS        = 24;
	public static final int PHANTOM_DASH_TOTAL_TICKS = 34;
	public static final int TEMPEST_TOTAL_TICKS      = 42;

	private static final int ORB_REGROW_TICKS = 50; // 2.5s smooth orb regeneration on back

	private static final RawAnimation BASE_ANIM = RawAnimation.begin().thenLoop("animation.silver_kitsune.base");

	private static final EntityDataAccessor<Integer> DATA_ACTION_TYPE =
		SynchedEntityData.defineId(SilverKitsuneEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_NONCE =
		SynchedEntityData.defineId(SilverKitsuneEntity.class, EntityDataSerializers.INT);

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	// Elite BossBar: RED + NOTCHED_10 + Bold Dark Crimson (0xB80000) "[Tên] – [Danh Hiệu]"
	private final ServerBossEvent bossEvent = new ServerBossEvent(
		Component.literal("Bạch Ngân Cửu Vĩ – Yêu Hồ Tinh Thể")
			.withStyle(style -> style.withColor(0xB80000).withBold(true)),
		BossEvent.BossBarColor.RED,
		BossEvent.BossBarOverlay.NOTCHED_10
	);

	// Server skill state & cooldowns
	private int actionTick = 0;
	private int pounceCooldown = 20;
	private int barrageCooldown = 80;       // 10s (200 ticks)
	private int sigilCooldown = 130;        // 15s (300 ticks)
	private int phantomDashCooldown = 100;  // 12s (240 ticks)
	private int tempestCooldown = 170;      // 18s (360 ticks)
	private Vec3 dashDir = Vec3.ZERO;
	private final Set<Integer> dashHitIds = new HashSet<>(4);
	private final List<PendingSigil> pendingSigils = new ArrayList<>(6);

	// =========================================================================
	// ZERO-ALLOCATION CLIENT SUB-TICK ANIMATION STATE (60+ FPS)
	// =========================================================================
	private double clientLastTimeSec = Double.NaN;
	private float clientWalkBlend = 0.0f;
	private float clientRunBlend = 0.0f;
	private float clientWalkPhase = 0.0f;
	private float clientLastWalkPos = Float.NaN;
	private float clientHeadYawDeg = 0.0f;
	private float clientHeadPitchDeg = 0.0f;
	private float clientDeathBlend = 0.0f;
	private int clientTrackedNonce = -1;
	private float clientActionStartTicks = -1.0f;
	private int clientActionType = ACTION_NONE;

	private static final class PendingSigil {
		final double x;
		final double y;
		final double z;
		int ticksRemaining;

		PendingSigil(double x, double y, double z, int warningTicks) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.ticksRemaining = warningTicks;
		}
	}

	public SilverKitsuneEntity(EntityType<? extends Monster> entityType, Level level) {
		super(entityType, level);
		this.xpReward = 95;
		this.bossEvent.setDarkenScreen(false);
		this.bossEvent.setPlayBossMusic(false);
		this.bossEvent.setCreateWorldFog(false);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 260.0)
			.add(Attributes.ATTACK_DAMAGE, 10.0)
			.add(Attributes.MOVEMENT_SPEED, 0.34D)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.6)
			.add(Attributes.ARMOR, 6.0)
			.add(Attributes.FOLLOW_RANGE, 44.0)
			.add(Attributes.STEP_HEIGHT, 1.50);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ACTION_TYPE, ACTION_NONE);
		builder.define(DATA_ACTION_NONCE, 0);
	}

	@Override
	public AABB getBoundingBoxForCulling() {
		// Prevent frustum pop-out of the 1.8x Silver Nine-Tailed Kitsune & soaring 9-tail halo
		return super.getBoundingBoxForCulling().inflate(3.5, 2.8, 3.5);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new KitsuneCombatGoal(this));
		this.goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.80));
		this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 16.0f));
		this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(
			this,
			Player.class,
			10,
			true,
			false,
			living -> living instanceof Player p && !p.isCreative() && !p.isSpectator()
		));
	}

	// =========================================================================
	// ELITE BOSSBAR MANAGEMENT (44-BLOCK TRACKING + CLEAN REMOVAL)
	// =========================================================================
	@Override
	public void startSeenByPlayer(ServerPlayer player) {
		super.startSeenByPlayer(player);
		if (this.isAlive() && player.distanceToSqr(this) <= BOSSBAR_RANGE * BOSSBAR_RANGE) {
			this.bossEvent.addPlayer(player);
		}
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		this.bossEvent.removePlayer(player);
	}

	@Override
	public void setCustomName(@Nullable Component name) {
		super.setCustomName(name);
		if (name != null) {
			this.bossEvent.setName(name.copy().withStyle(style -> style.withColor(0xB80000).withBold(true)));
		}
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		this.bossEvent.setProgress(0.0f);
		this.bossEvent.removeAllPlayers();
		this.pendingSigils.clear();
		clearActionState();
	}

	@Override
	public void remove(Entity.RemovalReason reason) {
		super.remove(reason);
		this.bossEvent.removeAllPlayers();
		this.pendingSigils.clear();
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return false;
	}

	// =========================================================================
	// SERVER AI STEP: BOSSBAR SYNC, ORB REGROWTH, SIGILS & 3 ELITE SKILLS
	// =========================================================================
	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();

		// 1. Update Elite BossBar progress & 44-block player tracking
		this.bossEvent.setProgress(Mth.clamp(this.getHealth() / this.getMaxHealth(), 0.0f, 1.0f));
		if (this.tickCount % 5 == 0 && this.level() instanceof ServerLevel serverLevel) {
			syncBossBarPlayers(serverLevel);
		}

		// 2. Cooldowns
		if (this.pounceCooldown > 0) this.pounceCooldown--;
		if (this.barrageCooldown > 0) this.barrageCooldown--;
		if (this.sigilCooldown > 0) this.sigilCooldown--;
		if (this.phantomDashCooldown > 0) this.phantomDashCooldown--;
		if (this.tempestCooldown > 0) this.tempestCooldown--;

		// 3. Process telegraphed ground Sigil Eruptions (zero block griefing!)
		if (!this.pendingSigils.isEmpty() && this.level() instanceof ServerLevel serverLevel) {
			tickPendingSigils(serverLevel);
		}

		// 4. Execute active skill timeline
		int action = getActionType();
		if (action == ACTION_NONE) {
			return;
		}
		if (!this.isAlive()) {
			clearActionState();
			return;
		}

		this.actionTick++;
		LivingEntity target = this.getTarget();

		if (action == ACTION_POUNCE_SWEEP) {
			tickPounceSweep(target);
		} else if (action == ACTION_ORB_BARRAGE) {
			tickOrbBarrage(target);
		} else if (action == ACTION_SIGIL_ERUPTION) {
			tickSigilEruption(target);
		} else if (action == ACTION_PHANTOM_DASH) {
			tickPhantomDash(target);
		} else if (action == ACTION_SAKURA_TEMPEST) {
			tickSakuraTempest(target);
		} else {
			clearActionState();
		}
	}

	private void syncBossBarPlayers(ServerLevel serverLevel) {
		if (!this.isAlive()) {
			this.bossEvent.removeAllPlayers();
			return;
		}
		double rangeSq = BOSSBAR_RANGE * BOSSBAR_RANGE;
		for (ServerPlayer player : serverLevel.players()) {
			boolean inRange = player.isAlive() && !player.isSpectator() && player.distanceToSqr(this) <= rangeSq;
			if (inRange) {
				this.bossEvent.addPlayer(player);
			} else {
				this.bossEvent.removePlayer(player);
			}
		}
	}

	private void startAction(int actionType) {
		this.actionTick = 0;
		this.dashHitIds.clear();
		this.dashDir = Vec3.ZERO;
		this.entityData.set(DATA_ACTION_TYPE, actionType);
		this.entityData.set(DATA_ACTION_NONCE, this.entityData.get(DATA_ACTION_NONCE) + 1);
		this.getNavigation().stop();
	}

	private void clearActionState() {
		this.actionTick = 0;
		this.dashHitIds.clear();
		this.dashDir = Vec3.ZERO;
		this.entityData.set(DATA_ACTION_TYPE, ACTION_NONE);
	}

	// -------------------------------------------------------------------------
	// SKILL 1: CURSED POUNCE & SWEEP (6t crouch -> pounce bite -> 9-tail knockback sweep)
	// -------------------------------------------------------------------------
	private void tickPounceSweep(@Nullable LivingEntity target) {
		if (this.actionTick <= 6 && target != null && target.isAlive()) {
			faceEntitySmooth(target, 22.0f);
		}
		if (this.actionTick == 2 && this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.FOX_AGGRO, SoundSource.HOSTILE, 1.10f, 0.94f);
		}
		if (this.actionTick == 7) {
			Vec3 dir = computeForwardVector(target);
			this.setDeltaMovement(dir.x * 0.84, 0.26, dir.z * 0.84);
			this.hurtMarked = true;
			if (this.level() instanceof ServerLevel sl) {
				sl.playSound(null, this.blockPosition(), SoundEvents.FOX_AGGRO, SoundSource.HOSTILE, 1.15f, 1.05f);
				sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 0.6, this.getZ(), 10, 0.45, 0.20, 0.45, 0.06);
			}
		}
		if (this.actionTick == 11) {
			executePounceBiteImpact();
		}
		if (this.actionTick == 15) {
			executeNineTailSweepImpact();
		}
		if (this.actionTick >= POUNCE_TOTAL_TICKS) {
			clearActionState();
		}
	}

	private void executePounceBiteImpact() {
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}
		float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		Vec3 fwd = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		Vec3 bitePos = this.position().add(fwd.scale(2.30)).add(0.0, 1.28, 0.0);

		sl.playSound(null, this.blockPosition(), SoundEvents.FOX_BITE, SoundSource.HOSTILE, 1.20f, 0.96f);
		sl.playSound(null, this.blockPosition(), SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.HOSTILE, 0.55f, 1.12f);
		float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
		AABB area = new AABB(bitePos, bitePos).inflate(2.15, 1.55, 2.15);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, area, this::isValidCombatVictim)) {
			victim.hurt(this.damageSources().mobAttack(this), dmg);
		}
	}

	private void executeNineTailSweepImpact() {
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}
		float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		Vec3 fwd = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));

		sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.10f, 0.64f);
		Vec3 sweepPos = this.position().add(fwd.scale(1.80)).add(0.0, 1.35, 0.0);
		sl.sendParticles(ParticleTypes.SWEEP_ATTACK, sweepPos.x, sweepPos.y, sweepPos.z, 3, 0.60, 0.22, 0.60, 0.0);
		sl.sendParticles(ParticleTypes.WITCH, sweepPos.x, sweepPos.y, sweepPos.z, 16, 1.50, 0.45, 1.50, 0.08);

		float sweepDmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.85f;
		AABB area = this.getBoundingBox().inflate(3.15, 1.25, 3.15);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, area, this::isValidCombatVictim)) {
			Vec3 diff = victim.position().subtract(this.position());
			Vec3 horiz = new Vec3(diff.x, 0.0, diff.z);
			double dist = horiz.length();
			if (dist > 4.75) {
				continue;
			}
			if (victim.hurt(this.damageSources().mobAttack(this), sweepDmg)) {
				Vec3 pushDir = dist > 0.05 ? horiz.normalize() : fwd;
				double kbScale = Math.max(0.15, 1.0 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
				Vec3 v = victim.getDeltaMovement();
				victim.setDeltaMovement(
					v.x + pushDir.x * 0.95 * kbScale,
					Math.max(v.y, 0.38 * kbScale),
					v.z + pushDir.z * 0.95 * kbScale
				);
				victim.hurtMarked = true;
			}
		}
	}

	// -------------------------------------------------------------------------
	// SKILL 2: AMETHYST ORB BARRAGE (12t glow roar -> 4 crystal orbs conjured & fired every 4t)
	// -------------------------------------------------------------------------
	private void tickOrbBarrage(@Nullable LivingEntity target) {
		if (target != null && target.isAlive()) {
			faceEntitySmooth(target, 18.0f);
		}
		if (this.actionTick == 1 && this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.25f, 0.78f);
			sl.playSound(null, this.blockPosition(), SoundEvents.FOX_SCREECH, SoundSource.HOSTILE, 1.05f, 0.96f);
		}
		if (this.actionTick <= 12 && (this.actionTick & 1) == 0 && this.level() instanceof ServerLevel sl) {
			sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 2.40, this.getZ(), 5, 1.20, 0.55, 1.20, 0.06);
		}

		// Launch 4 orbs sequentially at ticks 12, 16, 20, 24 (4 ticks apart!)
		if (this.actionTick == 12 || this.actionTick == 16 || this.actionTick == 20 || this.actionTick == 24) {
			int orbIndex = (this.actionTick - 12) / 4;
			launchAmethystOrb(orbIndex, target);
		}

		if (this.actionTick >= BARRAGE_TOTAL_TICKS) {
			clearActionState();
		}
	}

	private void launchAmethystOrb(int orbIndex, @Nullable LivingEntity target) {
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}
		float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		Vec3 fwd = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		Vec3 left = new Vec3(fwd.z, 0.0, -fwd.x);

		// Conjure crystal orbs directly out from the 1.8x Kitsune's flanks/mouth arc
		double sideOff = (orbIndex == 0) ? -1.40 : (orbIndex == 1) ? -0.90 : (orbIndex == 2) ? 1.40 : 0.90;
		double upOff   = (orbIndex == 0 || orbIndex == 2) ? 2.40 : 3.05;
		double fwdOff  = (orbIndex == 0 || orbIndex == 2) ? 1.45 : 1.15;

		Vec3 spawnPos = this.position()
			.add(left.scale(sideOff))
			.add(fwd.scale(fwdOff))
			.add(0.0, upOff, 0.0);

		Vec3 aimDir;
		if (target != null && target.isAlive()) {
			Vec3 aimPos = target.position().add(0.0, target.getBbHeight() * 0.50, 0.0);
			aimDir = aimPos.subtract(spawnPos);
			if (aimDir.lengthSqr() < 1.0E-4) {
				aimDir = fwd;
			}
		} else {
			aimDir = fwd;
		}

		KitsuneCrystalOrbEntity orb = new KitsuneCrystalOrbEntity(sl, this, target, spawnPos, aimDir);
		orb.setOrbScale(0.42f);
		sl.addFreshEntity(orb);
		sl.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z, SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.HOSTILE, 1.0f, 1.12f + orbIndex * 0.08f);
		sl.sendParticles(ParticleTypes.END_ROD, spawnPos.x, spawnPos.y, spawnPos.z, 6, 0.25, 0.25, 0.25, 0.08);
	}

	// -------------------------------------------------------------------------
	// SKILL 3: SIGIL ERUPTION (16t stomp roar -> 3 warning sigils [20t/1.0s] -> violet pillar + Slowness I 3s)
	// -------------------------------------------------------------------------
	private void tickSigilEruption(@Nullable LivingEntity target) {
		if (this.actionTick <= 15 && target != null && target.isAlive()) {
			faceEntitySmooth(target, 16.0f);
		}
		if (this.actionTick == 2 && this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.FOX_SCREECH, SoundSource.HOSTILE, 1.15f, 0.88f);
		}
		if (this.actionTick <= 16 && (this.actionTick & 1) == 0 && this.level() instanceof ServerLevel sl) {
			double ang = this.actionTick * 0.68;
			double r = 1.85;
			sl.sendParticles(ParticleTypes.END_ROD, this.getX() + Math.cos(ang) * r, this.getY() + 0.12, this.getZ() + Math.sin(ang) * r, 2, 0.08, 0.05, 0.08, 0.02);
			sl.sendParticles(ParticleTypes.WITCH, this.getX() - Math.cos(ang) * r, this.getY() + 0.12, this.getZ() - Math.sin(ang) * r, 3, 0.12, 0.05, 0.12, 0.02);
		}
		if (this.actionTick == 16) {
			spawnThreeTelegraphedSigils(target);
		}
		if (this.actionTick >= SIGIL_TOTAL_TICKS) {
			clearActionState();
		}
	}

	private void spawnThreeTelegraphedSigils(@Nullable LivingEntity target) {
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}
		sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.25f, 0.68f);
		sl.playSound(null, this.blockPosition(), SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 1.0f, 0.90f);

		Vec3 center = (target != null && target.isAlive())
			? target.position()
			: this.position().add(computeForwardVector(null).scale(5.5));

		// 3 small arcane sigil zones: 1 directly beneath target + 2 flanking at 3.8 blocks (clean dodge gaps!)
		double baseAng = this.random.nextDouble() * Mth.TWO_PI;
		addGroundSigil(sl, center.x, center.y, center.z);
		addGroundSigil(sl, center.x + Math.cos(baseAng) * 3.8, center.y, center.z + Math.sin(baseAng) * 3.8);
		addGroundSigil(sl, center.x + Math.cos(baseAng + Math.PI) * 3.8, center.y, center.z + Math.sin(baseAng + Math.PI) * 3.8);
	}

	private void addGroundSigil(ServerLevel sl, double x, double refY, double z) {
		int bx = Mth.floor(x);
		int bz = Mth.floor(z);
		double groundY = refY;
		if (sl.hasChunkAt(new BlockPos(bx, Mth.floor(refY), bz))) {
			int h = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
			if (Math.abs(h - refY) <= 5.0) {
				groundY = h;
			}
		}
		this.pendingSigils.add(new PendingSigil(x, groundY, z, 20)); // Exact 20 ticks (1.0s) telegraph warning!
	}

	private void tickPendingSigils(ServerLevel sl) {
		Iterator<PendingSigil> it = this.pendingSigils.iterator();
		while (it.hasNext()) {
			PendingSigil sigil = it.next();
			sigil.ticksRemaining--;

			if (sigil.ticksRemaining > 0) {
				// Crisp rotating purple-white warning ring every 2 ticks with 44-block Distance LOD
				if ((sigil.ticksRemaining & 1) == 0 && hasPlayerWithin(sl, sigil.x, sigil.y, sigil.z, 44.0)) {
					float prog = 1.0f - (sigil.ticksRemaining / 20.0f);
					double ringR = 2.05;
					int pts = 10;
					double spin = prog * 2.2;
					for (int k = 0; k < pts; k++) {
						double a = spin + (k * Mth.TWO_PI) / pts;
						double px = sigil.x + Math.cos(a) * ringR;
						double pz = sigil.z + Math.sin(a) * ringR;
						sl.sendParticles((k & 1) == 0 ? ParticleTypes.WITCH : ParticleTypes.END_ROD, px, sigil.y + 0.08, pz, 1, 0.0, 0.0, 0.0, 0.0);
					}
					double innerR = Math.max(0.15, (1.0 - prog) * 1.4);
					sl.sendParticles(ParticleTypes.DRAGON_BREATH, sigil.x + Math.cos(-spin * 2.0) * innerR, sigil.y + 0.10, sigil.z + Math.sin(-spin * 2.0) * innerR, 1, 0.04, 0.02, 0.04, 0.0);
				}
			} else {
				// ERUPTION! Tall violet-white energy pillar (zero block destruction!) + damage + Slowness I (3s)
				sl.playSound(null, sigil.x, sigil.y, sigil.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1.15f, 0.62f);
				sl.playSound(null, sigil.x, sigil.y, sigil.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.62f, 1.35f);

				for (int h = 0; h < 6; h++) {
					double py = sigil.y + 0.35 + h * 0.68;
					sl.sendParticles(ParticleTypes.WITCH, sigil.x, py, sigil.z, 5, 0.52, 0.24, 0.52, 0.06);
					sl.sendParticles(ParticleTypes.DRAGON_BREATH, sigil.x, py, sigil.z, 4, 0.42, 0.18, 0.42, 0.04);
					if ((h & 1) == 0) {
						sl.sendParticles(ParticleTypes.END_ROD, sigil.x, py, sigil.z, 3, 0.32, 0.18, 0.32, 0.09);
					}
				}

				AABB hitBox = new AABB(sigil.x - 2.2, sigil.y - 0.6, sigil.z - 2.2, sigil.x + 2.2, sigil.y + 3.8, sigil.z + 2.2);
				for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, hitBox, this::isValidCombatVictim)) {
					double dx = victim.getX() - sigil.x;
					double dz = victim.getZ() - sigil.z;
					if (dx * dx + dz * dz <= 2.25 * 2.25) {
						if (victim.hurt(this.damageSources().indirectMagic(this, this), 11.0f)) {
							victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0)); // Slowness I (3s)
							Vec3 v = victim.getDeltaMovement();
							victim.setDeltaMovement(v.x, Math.max(v.y, 0.36), v.z);
							victim.hurtMarked = true;
						}
					}
				}
				it.remove();
			}
		}
	}

	// -------------------------------------------------------------------------
	// SKILL 4: PHANTOM KITSUNE BLINK-DASH (10t coiled aim line -> 8t blitz dash slash + Weakness I -> brake burst)
	// -------------------------------------------------------------------------
	private void tickPhantomDash(@Nullable LivingEntity target) {
		if (this.actionTick <= 8 && target != null && target.isAlive()) {
			faceEntitySmooth(target, 24.0f);
		}
		if (this.actionTick == 2 && this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.FOX_AGGRO, SoundSource.HOSTILE, 1.15f, 1.12f);
			sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.15f, 1.35f);
		}
		if (this.actionTick == 8) {
			// Lock dash vector at tick 8 so agile players can sidestep cleanly!
			this.dashDir = computeForwardVector(target);
		}
		if (this.actionTick <= 10 && (this.actionTick & 1) == 0 && this.level() instanceof ServerLevel sl) {
			Vec3 previewDir = this.dashDir.lengthSqr() > 0.01 ? this.dashDir : computeForwardVector(target);
			for (int s = 1; s <= 7; s++) {
				Vec3 pt = this.position().add(previewDir.scale(s * 1.45)).add(0.0, 0.35, 0.0);
				sl.sendParticles((s & 1) == 0 ? ParticleTypes.END_ROD : ParticleTypes.WITCH, pt.x, pt.y, pt.z, 1, 0.06, 0.05, 0.06, 0.0);
			}
			sl.sendParticles(ParticleTypes.CHERRY_LEAVES, this.getX(), this.getY() + 1.1, this.getZ(), 4, 0.65, 0.35, 0.65, 0.04);
		}
		if (this.actionTick == 11 && this.level() instanceof ServerLevel sl) {
			if (this.dashDir.lengthSqr() < 0.01) {
				this.dashDir = computeForwardVector(target);
			}
			sl.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.78f, 1.45f);
			sl.playSound(null, this.blockPosition(), SoundEvents.FOX_SCREECH, SoundSource.HOSTILE, 1.05f, 1.15f);
			sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.10f, 1.08f);
		}
		if (this.actionTick >= 11 && this.actionTick <= 18 && this.level() instanceof ServerLevel sl) {
			double vy = this.onGround() ? 0.14 : Math.max(this.getDeltaMovement().y, 0.02);
			this.setDeltaMovement(this.dashDir.x * 1.18, vy, this.dashDir.z * 1.18);
			this.hurtMarked = true;

			// Spirit afterimage cherry-violet ribbon trail
			sl.sendParticles(ParticleTypes.CHERRY_LEAVES, this.getX(), this.getY() + 1.1, this.getZ(), 5, 0.55, 0.45, 0.55, 0.05);
			sl.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 1.0, this.getZ(), 4, 0.45, 0.35, 0.45, 0.04);
			if ((this.actionTick & 1) == 0) {
				sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.15, this.getZ(), 2, 0.25, 0.25, 0.25, 0.03);
			}

			// Slice every enemy passed along the dash path at most once
			AABB slashBox = this.getBoundingBox().inflate(1.30, 0.65, 1.30);
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, slashBox, this::isValidCombatVictim)) {
				if (this.dashHitIds.add(victim.getId())) {
					if (victim.hurt(this.damageSources().mobAttack(this), 9.5f)) {
						victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0)); // Weakness I (3s)
						Vec3 v = victim.getDeltaMovement();
						victim.setDeltaMovement(v.x + this.dashDir.x * 0.45, Math.max(v.y, 0.32), v.z + this.dashDir.z * 0.45);
						victim.hurtMarked = true;
						sl.sendParticles(ParticleTypes.SWEEP_ATTACK, victim.getX(), victim.getY() + 1.0, victim.getZ(), 2, 0.30, 0.20, 0.30, 0.0);
					}
				}
			}
		}
		if (this.actionTick == 20 && this.level() instanceof ServerLevel sl) {
			// Graceful spinning tail-brake shock ring
			this.setDeltaMovement(this.getDeltaMovement().scale(0.25));
			this.hurtMarked = true;
			sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.95f, 0.92f);
			sl.sendParticles(ParticleTypes.CHERRY_LEAVES, this.getX(), this.getY() + 1.1, this.getZ(), 18, 1.45, 0.45, 1.45, 0.08);
			sl.sendParticles(ParticleTypes.SWEEP_ATTACK, this.getX(), this.getY() + 1.1, this.getZ(), 3, 0.85, 0.20, 0.85, 0.0);
		}
		if (this.actionTick >= 21 && this.actionTick <= 28 && target != null && target.isAlive()) {
			faceEntitySmooth(target, 28.0f);
		}
		if (this.actionTick >= PHANTOM_DASH_TOTAL_TICKS) {
			clearActionState();
		}
	}

	// -------------------------------------------------------------------------
	// SKILL 5: NINE-TAIL SAKURA TEMPEST (14t celestial halo charge -> 360° blossom pushback -> 5-orb crescent crystal fan!)
	// -------------------------------------------------------------------------
	private void tickSakuraTempest(@Nullable LivingEntity target) {
		if (this.actionTick <= 14 && target != null && target.isAlive()) {
			faceEntitySmooth(target, 18.0f);
		}
		if (this.actionTick == 2 && this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.FOX_SCREECH, SoundSource.HOSTILE, 1.25f, 0.86f);
			sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.25f, 0.82f);
		}
		if (this.actionTick <= 14 && (this.actionTick & 1) == 0 && this.level() instanceof ServerLevel sl) {
			// Converging sakura-violet vortex clearly telegraphing the whirlwind burst
			double r = Mth.lerp(this.actionTick / 14.0, 4.4, 1.4);
			double spin = this.actionTick * 0.58;
			for (int k = 0; k < 6; k++) {
				double a = spin + k * (Mth.TWO_PI / 6.0);
				double px = this.getX() + Math.cos(a) * r;
				double pz = this.getZ() + Math.sin(a) * r;
				sl.sendParticles((k & 1) == 0 ? ParticleTypes.CHERRY_LEAVES : ParticleTypes.WITCH, px, this.getY() + 0.6 + (k % 3) * 0.45, pz, 1, 0.06, 0.06, 0.06, 0.02);
			}
		}
		if (this.actionTick == 15) {
			executeSakuraWhirlwindBurst();
		}
		if (this.actionTick == 18) {
			launchCrescentCrystalFan(target, 0.0);
		}
		// Phase 2 Enraged Flair (HP <= 55%): second staggered 5-orb crescent fan volley at tick 26!
		if (this.actionTick == 26 && this.getHealth() <= this.getMaxHealth() * 0.55f) {
			if (target != null && target.isAlive()) {
				faceEntitySmooth(target, 32.0f);
			}
			launchCrescentCrystalFan(target, 12.0);
		}
		if (this.actionTick >= TEMPEST_TOTAL_TICKS) {
			clearActionState();
		}
	}

	private void executeSakuraWhirlwindBurst() {
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}
		sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.25f, 0.78f);
		sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1.15f, 0.85f);

		for (int k = 0; k < 16; k++) {
			double a = (k * Mth.TWO_PI) / 16.0;
			double px = this.getX() + Math.cos(a) * 3.4;
			double pz = this.getZ() + Math.sin(a) * 3.4;
			sl.sendParticles(ParticleTypes.CHERRY_LEAVES, px, this.getY() + 1.15, pz, 2, 0.35, 0.35, 0.35, 0.08);
			if ((k & 1) == 0) {
				sl.sendParticles(ParticleTypes.DRAGON_BREATH, px, this.getY() + 1.0, pz, 2, 0.25, 0.20, 0.25, 0.05);
			}
			if ((k & 3) == 0) {
				sl.sendParticles(ParticleTypes.SWEEP_ATTACK, px, this.getY() + 1.25, pz, 1, 0.15, 0.10, 0.15, 0.0);
			}
		}

		AABB area = this.getBoundingBox().inflate(4.4, 1.6, 4.4);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, area, this::isValidCombatVictim)) {
			Vec3 diff = victim.position().subtract(this.position());
			Vec3 horiz = new Vec3(diff.x, 0.0, diff.z);
			double dist = horiz.length();
			if (dist > 5.5) {
				continue;
			}
			if (victim.hurt(this.damageSources().indirectMagic(this, this), 8.5f)) {
				Vec3 pushDir = dist > 0.05 ? horiz.normalize() : computeForwardVector(null);
				double kbScale = Math.max(0.20, 1.0 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
				Vec3 v = victim.getDeltaMovement();
				victim.setDeltaMovement(
					v.x + pushDir.x * 1.15 * kbScale,
					Math.max(v.y, 0.42 * kbScale),
					v.z + pushDir.z * 1.15 * kbScale
				);
				victim.hurtMarked = true;
			}
		}
	}

	private void launchCrescentCrystalFan(@Nullable LivingEntity target, double offsetDeg) {
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}
		Vec3 baseFwd = computeForwardVector(target);
		Vec3 origin = this.position().add(baseFwd.scale(1.5)).add(0.0, 1.65, 0.0);
		double aimPitchY = 0.0;
		if (target != null && target.isAlive()) {
			Vec3 toTarget = target.position().add(0.0, target.getBbHeight() * 0.50, 0.0).subtract(origin);
			double horizLen = Math.max(1.0, Math.hypot(toTarget.x, toTarget.z));
			aimPitchY = Mth.clamp(toTarget.y / horizLen, -0.35, 0.35);
		}

		sl.playSound(null, origin.x, origin.y, origin.z, SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.HOSTILE, 1.10f, 1.18f);
		sl.playSound(null, origin.x, origin.y, origin.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.15f, 1.25f);

		double[] fanAnglesDeg = {-48.0, -24.0, 0.0, 24.0, 48.0};
		for (double deg : fanAnglesDeg) {
			double rad = (deg + offsetDeg) * Mth.DEG_TO_RAD;
			double cos = Math.cos(rad);
			double sin = Math.sin(rad);
			Vec3 dir = new Vec3(
				baseFwd.x * cos - baseFwd.z * sin,
				aimPitchY,
				baseFwd.x * sin + baseFwd.z * cos
			).normalize();
			Vec3 orbPos = origin.add(dir.scale(0.85));
			// Non-homing (target = null) crisp radial crescent fan with fair dodge gaps!
			KitsuneCrystalOrbEntity orb = new KitsuneCrystalOrbEntity(sl, this, null, orbPos, dir);
			orb.setOrbScale(0.36f);
			sl.addFreshEntity(orb);
			sl.sendParticles(ParticleTypes.END_ROD, orbPos.x, orbPos.y, orbPos.z, 3, 0.14, 0.14, 0.14, 0.04);
		}
	}

	private static boolean hasPlayerWithin(ServerLevel sl, double x, double y, double z, double maxDist) {
		double maxSq = maxDist * maxDist;
		for (ServerPlayer p : sl.players()) {
			if (p.distanceToSqr(x, y, z) <= maxSq) {
				return true;
			}
		}
		return false;
	}

	private Vec3 computeForwardVector(@Nullable LivingEntity target) {
		if (target != null && target.isAlive()) {
			Vec3 diff = new Vec3(target.getX() - this.getX(), 0.0, target.getZ() - this.getZ());
			if (diff.horizontalDistanceSqr() > 0.04) {
				return diff.normalize();
			}
		}
		float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		return new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
	}

	private boolean isValidCombatVictim(LivingEntity entity) {
		if (!entity.isAlive() || entity == this || entity instanceof SilverKitsuneEntity) {
			return false;
		}
		if (entity instanceof Player p && (p.isCreative() || p.isSpectator())) {
			return false;
		}
		return !this.isAlliedTo(entity);
	}

	private void faceEntitySmooth(LivingEntity target, float maxTurnDeg) {
		double dx = target.getX() - this.getX();
		double dz = target.getZ() - this.getZ();
		if (dx * dx + dz * dz < 1.0E-4) {
			return;
		}
		float desiredYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
		float newYaw = Mth.approachDegrees(this.getYRot(), desiredYaw, maxTurnDeg);
		this.setYRot(newYaw);
		this.yBodyRot = Mth.approachDegrees(this.yBodyRot, desiredYaw, maxTurnDeg);
		this.yHeadRot = newYaw;
		this.getLookControl().setLookAt(target, 30.0f, 24.0f);
	}

	// =========================================================================
	// SOUNDS & NBT PERSISTENCE
	// =========================================================================
	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.FOX_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.FOX_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.FOX_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState block) {
		super.playStepSound(pos, block);
	}

	@Override
	public float getVoicePitch() {
		return 0.94f + (this.random.nextFloat() - 0.5f) * 0.14f;
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putInt("BarrageCooldown", this.barrageCooldown);
		tag.putInt("SigilCooldown", this.sigilCooldown);
		tag.putInt("PhantomDashCooldown", this.phantomDashCooldown);
		tag.putInt("TempestCooldown", this.tempestCooldown);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		if (tag.contains("BarrageCooldown")) this.barrageCooldown = tag.getInt("BarrageCooldown");
		if (tag.contains("SigilCooldown")) this.sigilCooldown = tag.getInt("SigilCooldown");
		if (tag.contains("PhantomDashCooldown")) this.phantomDashCooldown = tag.getInt("PhantomDashCooldown");
		if (tag.contains("TempestCooldown")) this.tempestCooldown = tag.getInt("TempestCooldown");
		clearActionState();
		if (this.hasCustomName()) {
			this.bossEvent.setName(this.getDisplayName().copy().withStyle(style -> style.withColor(0xB80000).withBold(true)));
		}
	}

	// =========================================================================
	// GECKOLIB 4 CONTROLLER & ZERO-ALLOCATION 60+ FPS CLIENT ANIMATION ACCESSORS
	// =========================================================================
	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "base_controller", 0, state -> state.setAndContinue(BASE_ANIM)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}

	public int getActionType() {
		return this.entityData.get(DATA_ACTION_TYPE);
	}

	public int getActionNonce() {
		return this.entityData.get(DATA_ACTION_NONCE);
	}

	public static int getActionDurationTicks(int actionType) {
		return switch (actionType) {
			case ACTION_POUNCE_SWEEP   -> POUNCE_TOTAL_TICKS;
			case ACTION_ORB_BARRAGE    -> BARRAGE_TOTAL_TICKS;
			case ACTION_SIGIL_ERUPTION -> SIGIL_TOTAL_TICKS;
			case ACTION_PHANTOM_DASH   -> PHANTOM_DASH_TOTAL_TICKS;
			case ACTION_SAKURA_TEMPEST -> TEMPEST_TOTAL_TICKS;
			default -> 1;
		};
	}

	public float consumeClientDtSec(float partialTick) {
		double nowSec = SmoothAnimMath.exactTime(this.tickCount, partialTick) * 0.05;
		if (Double.isNaN(this.clientLastTimeSec)) {
			this.clientLastTimeSec = nowSec;
			return 0.0f;
		}
		double delta = nowSec - this.clientLastTimeSec;
		this.clientLastTimeSec = nowSec;
		if (delta < 0.0 || delta > 0.5) {
			delta = 0.0;
		}
		return (float) delta;
	}

	public float stepClientWalkBlend(float target, float dtSec) {
		this.clientWalkBlend = SmoothAnimMath.expDamp(this.clientWalkBlend, target, 9.0f, dtSec);
		return this.clientWalkBlend;
	}

	public float stepClientRunBlend(float target, float dtSec) {
		this.clientRunBlend = SmoothAnimMath.expDamp(this.clientRunBlend, target, 8.0f, dtSec);
		return this.clientRunBlend;
	}

	public float stepClientWalkPhase(float partialTick, float strideFreq) {
		float pos = this.walkAnimation.position(partialTick);
		if (Float.isNaN(this.clientLastWalkPos)) {
			this.clientLastWalkPos = pos;
			return this.clientWalkPhase;
		}
		float delta = pos - this.clientLastWalkPos;
		this.clientLastWalkPos = pos;
		if (delta > 0.0f && delta < 4.0f) {
			this.clientWalkPhase += delta * strideFreq;
		}
		return this.clientWalkPhase;
	}

	public float stepClientDeathBlend(float dtSec) {
		float target = this.isDeadOrDying() ? 1.0f : 0.0f;
		this.clientDeathBlend = SmoothAnimMath.expDamp(this.clientDeathBlend, target, 4.5f, dtSec);
		return this.clientDeathBlend;
	}

	public void stepClientHeadLook(float targetYawDeg, float targetPitchDeg, float dtSec) {
		this.clientHeadYawDeg = SmoothAnimMath.expDamp(this.clientHeadYawDeg, targetYawDeg, 9.0f, dtSec);
		this.clientHeadPitchDeg = SmoothAnimMath.expDamp(this.clientHeadPitchDeg, targetPitchDeg, 9.0f, dtSec);
	}

	public float getClientHeadYawDeg() {
		return this.clientHeadYawDeg;
	}

	public float getClientHeadPitchDeg() {
		return this.clientHeadPitchDeg;
	}

	/**
	 * Returns continuous sub-tick progress in {@code [0, 1]} for the active combat skill,
	 * or {@code -1.0f} when idle/moving normally.
	 */
	public float sampleClientActionProgress(float partialTick) {
		int syncedType = getActionType();
		int syncedNonce = getActionNonce();
		float nowTicks = (float) SmoothAnimMath.exactTime(this.tickCount, partialTick);

		if (syncedNonce != this.clientTrackedNonce) {
			this.clientTrackedNonce = syncedNonce;
			if (syncedType != ACTION_NONE) {
				this.clientActionType = syncedType;
				this.clientActionStartTicks = nowTicks;
			} else {
				this.clientActionType = ACTION_NONE;
				this.clientActionStartTicks = -1.0f;
			}
		} else if (syncedType == ACTION_NONE && this.clientActionStartTicks >= 0.0f) {
			float elapsed = nowTicks - this.clientActionStartTicks;
			if (elapsed >= getActionDurationTicks(this.clientActionType)) {
				this.clientActionType = ACTION_NONE;
				this.clientActionStartTicks = -1.0f;
			}
		}

		if (this.clientActionType == ACTION_NONE || this.clientActionStartTicks < 0.0f) {
			return -1.0f;
		}
		float dur = (float) getActionDurationTicks(this.clientActionType);
		float prog = (nowTicks - this.clientActionStartTicks) / dur;
		if (prog >= 1.0f || prog < -0.5f) {
			this.clientActionType = ACTION_NONE;
			this.clientActionStartTicks = -1.0f;
			return -1.0f;
		}
		return Mth.clamp(prog, 0.0f, 1.0f);
	}

	public int getClientActionType() {
		return this.clientActionType;
	}

	// =========================================================================
	// ELITE BOSS COMBAT AI GOAL (ORCHESTRATES POUNCE, ORB BARRAGE & SIGIL ERUPTION)
	// =========================================================================
	private static final class KitsuneCombatGoal extends Goal {
		private final SilverKitsuneEntity boss;
		private int repathTicks = 0;

		KitsuneCombatGoal(SilverKitsuneEntity boss) {
			this.boss = boss;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = this.boss.getTarget();
			return target != null && target.isAlive();
		}

		@Override
		public boolean canContinueToUse() {
			LivingEntity target = this.boss.getTarget();
			return target != null && target.isAlive() && this.boss.distanceToSqr(target) < 42.0 * 42.0;
		}

		@Override
		public void start() {
			this.repathTicks = 0;
		}

		@Override
		public void stop() {
			this.boss.getNavigation().stop();
		}

		@Override
		public void tick() {
			LivingEntity target = this.boss.getTarget();
			if (target == null || !target.isAlive()) {
				return;
			}

			this.boss.getLookControl().setLookAt(target, 30.0f, 26.0f);

			// Do not interrupt active skill animations
			if (this.boss.getActionType() != ACTION_NONE) {
				return;
			}

			double distSq = this.boss.distanceToSqr(target);
			boolean hasLineOfSight = this.boss.getSensing().hasLineOfSight(target);

			// Priority 1: Nine-Tail Sakura Tempest (18s CD, close-mid <= 11.5b when pressured or HP <= 85%)
			if (this.boss.tempestCooldown <= 0
				&& hasLineOfSight
				&& distSq <= 11.5 * 11.5
				&& (distSq <= 6.2 * 6.2 || this.boss.getHealth() <= this.boss.getMaxHealth() * 0.85f)) {
				this.boss.tempestCooldown = 360; // 18 seconds
				this.boss.pounceCooldown = Math.max(this.boss.pounceCooldown, 46);
				this.boss.startAction(ACTION_SAKURA_TEMPEST);
				return;
			}

			// Priority 2: Sigil Eruption (15s CD, range 4.0..22 blocks)
			if (this.boss.sigilCooldown <= 0 && hasLineOfSight && distSq >= 4.0 * 4.0 && distSq <= 22.0 * 22.0) {
				this.boss.sigilCooldown = 300; // 15 seconds
				this.boss.pounceCooldown = Math.max(this.boss.pounceCooldown, 36);
				this.boss.startAction(ACTION_SIGIL_ERUPTION);
				return;
			}

			// Priority 3: Phantom Kitsune Blink-Dash (12s CD, mid-range 5.5..18 blocks)
			if (this.boss.phantomDashCooldown <= 0
				&& hasLineOfSight
				&& distSq >= 5.5 * 5.5
				&& distSq <= 18.0 * 18.0) {
				this.boss.phantomDashCooldown = 240; // 12 seconds
				this.boss.pounceCooldown = Math.max(this.boss.pounceCooldown, 40);
				this.boss.startAction(ACTION_PHANTOM_DASH);
				return;
			}

			// Priority 4: Amethyst Orb Barrage (10s CD, mid-range 6.5..22 blocks)
			if (this.boss.barrageCooldown <= 0
				&& hasLineOfSight
				&& distSq >= 6.5 * 6.5
				&& distSq <= 22.0 * 22.0) {
				this.boss.barrageCooldown = 200; // 10 seconds
				this.boss.pounceCooldown = Math.max(this.boss.pounceCooldown, 38);
				this.boss.startAction(ACTION_ORB_BARRAGE);
				return;
			}

			// Priority 5: Cursed Pounce & Sweep (melee <= 5.8 blocks for 1.8x scale!)
			if (this.boss.pounceCooldown <= 0 && distSq <= 5.8 * 5.8 && hasLineOfSight) {
				this.boss.pounceCooldown = 34;
				this.boss.startAction(ACTION_POUNCE_SWEEP);
				return;
			}

			// Agile predator stalking / sprint chase toward target
			if (--this.repathTicks <= 0) {
				this.repathTicks = distSq > 100.0 ? 10 : 5;
				double chaseSpeed = distSq > 49.0 ? 1.18 : 1.02;
				this.boss.getNavigation().moveTo(target, chaseSpeed);
			}
		}
	}
}

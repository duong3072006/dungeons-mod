package com.chroniclekeeps.entity;

import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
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
import java.util.UUID;

/**
 * Sovereign Boss of {@code chroniclekeeps:nether_dungeon} (Infernal Bastion — Nether) —
 * <b>Chiến Thần Nhân Mã Hỏa Ngục (Infernal Bastion Centaur)</b> ({@code chroniclekeeps:bastion_centaur}).
 *
 * <ul>
 *   <li>Single-phase Infernal Warhorse-Knight boss (NO Phase 2): {@code 1.8f} scale, {@code 3.2f x 4.6f} hitbox,
 *       {@code inWall}, fall &amp; {@code fireImmune()} immunity.</li>
 *   <li>Strict Client/Server isolation: ZERO {@code net.minecraft.client.*} imports.</li>
 *   <li>ZERO block destruction, ZERO lava/fire block placement, ZERO floor magic circles, ZERO keyframes on {@code head}.</li>
 *   <li>4 Exclusive Infernal Centaur Combat Skills:
 *     <ol>
 *       <li><b>Thiết Kỵ Xung Phong Hỏa Thương</b> ({@code attack_hellfire_lance_charge}, 6–15b):
 *           0.65s rearing lance-charge telegraph (Hoglin Angry 0.6f) -> 0.85s high-speed 14–16b gallop
 *           wrapped in a conical hellfire vortex, piercing foes (+4s fire + knockback) and ending with an explosion + Camera Shake.</li>
 *       <li><b>Pháo Đài Khiên Giáng &amp; Sóng Lửa Hình Quạt</b> ({@code attack_bastion_shield_ram_wave}, 3–8b, ~12s CD):
 *           0.55s greatshield charge telegraph -> devastating ground slam launching 5 propagating 9-block lava &amp;
 *           blackstone shockwave columns across a 90° frontal fan launching hit targets skyward.</li>
 *       <li><b>Chồm Móng Lửa &amp; Mưa Thương Nhiệt</b> ({@code attack_pyre_hoof_barrage}, 6–16b, ~15s CD):
 *           0.70s dramatic rear-up &amp; hoof slam (Ravager Roar + Camera Shake) -> summons 6 arcing magma javelins
 *           with 0.65s vertical lava-drip/end-rod warning columns that detonate for 2.5b AoE damage + 3s fire.</li>
 *       <li><b>Vòng Quét Hỏa Thương 360°</b> ({@code attack_infernal_whirl_cleave}, anti-flank, ~13s CD):
 *           0.55s shield-tuck telegraph -> 360° dual-layer blazing lance cleave across 6.5b radius knocking back &amp; igniting foes.</li>
 *     </ol>
 *   </li>
 * </ul>
 */
public class BastionCentaurEntity extends BaseDungeonBossEntity implements GeoEntity {
	private static final EntityDataAccessor<Integer> DATA_ACTION_STATE =
		SynchedEntityData.defineId(BastionCentaurEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_NONCE =
		SynchedEntityData.defineId(BastionCentaurEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_MOVING_GAIT =
		SynchedEntityData.defineId(BastionCentaurEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_SPRINTING_GAIT =
		SynchedEntityData.defineId(BastionCentaurEntity.class, EntityDataSerializers.BOOLEAN);

	public static final int ACTION_NONE             = 0;
	public static final int ACTION_LANCE_CHARGE     = 1;
	public static final int ACTION_SHIELD_RAM_WAVE  = 2;
	public static final int ACTION_PYRE_BARRAGE     = 3;
	public static final int ACTION_WHIRL_CLEAVE     = 4;

	// Skill timelines (1:1 synced with bastion_centaur.animation.json)
	private static final int CHARGE_GO_TICK         = 13; // 0.65s telegraph -> gallop
	private static final int CHARGE_END_TICK        = 29; // 0.80s high-speed gallop -> explosive finish
	private static final int CHARGE_TOTAL_TICKS     = 32; // 1.60s total recovery

	private static final int SHIELD_SLAM_TICK       = 13; // 0.65s impact (after 0.55s telegraph)
	private static final int SHIELD_TOTAL_TICKS     = 30; // 1.50s

	private static final int PYRE_STOMP_TICK        = 14; // 0.70s rear-up & hoof slam -> first javelin
	private static final int PYRE_SHOT_INTERVAL     = 3;  // 6 arcing javelins at ticks 14, 17, 20, 23, 26, 29
	private static final int PYRE_SHOT_COUNT        = 6;
	private static final int PYRE_TOTAL_TICKS       = 36; // 1.80s

	private static final int WHIRL_START_TICK       = 11; // 0.55s telegraph -> begin 360 sweep
	private static final int WHIRL_END_TICK         = 21; // 10-tick spinning lance sweep
	private static final int WHIRL_TOTAL_TICKS      = 28; // 1.40s

	// Skill cooldowns (ticks)
	private static final int CD_LANCE_CHARGE        = 180; // 9.0s
	private static final int CD_SHIELD_RAM_WAVE     = 240; // 12.0s
	private static final int CD_PYRE_BARRAGE        = 300; // 15.0s
	private static final int CD_WHIRL_CLEAVE        = 260; // 13.0s

	// GeckoLib 4 Animations (STRICTLY ZERO KEYFRAMES ON `head`)
	private static final RawAnimation ANIM_IDLE          = RawAnimation.begin().thenLoop("animation.bastion_centaur.idle");
	private static final RawAnimation ANIM_WALK          = RawAnimation.begin().thenLoop("animation.bastion_centaur.walk");
	private static final RawAnimation ANIM_RUN           = RawAnimation.begin().thenLoop("animation.bastion_centaur.run");
	private static final RawAnimation ANIM_LANCE_CHARGE  = RawAnimation.begin().thenPlayAndHold("animation.bastion_centaur.attack_hellfire_lance_charge");
	private static final RawAnimation ANIM_SHIELD_WAVE   = RawAnimation.begin().thenPlayAndHold("animation.bastion_centaur.attack_bastion_shield_ram_wave");
	private static final RawAnimation ANIM_PYRE_BARRAGE  = RawAnimation.begin().thenPlayAndHold("animation.bastion_centaur.attack_pyre_hoof_barrage");
	private static final RawAnimation ANIM_WHIRL_CLEAVE  = RawAnimation.begin().thenPlayAndHold("animation.bastion_centaur.attack_infernal_whirl_cleave");
	private static final RawAnimation ANIM_DEATH         = RawAnimation.begin().thenPlayAndHold("animation.bastion_centaur.death");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
	private int clientLastActionNonce = -1;

	// Single-phase combat state
	private int actionTimer = 0;
	private int globalSkillLock = 18;
	private int chargeCooldown = 35;
	private int shieldWaveCooldown = 80;
	private int pyreBarrageCooldown = 140;
	private int whirlCleaveCooldown = 60;
	private int meleeBasicCooldown = 0;

	// Skill 1 Lance Charge state
	private Vec3 chargeDir = new Vec3(0.0, 0.0, 1.0);
	private boolean chargeExploded = false;
	private final Set<UUID> chargeHitEntities = new HashSet<>();

	// Skill 4 Whirl Cleave state
	private final Set<UUID> whirlHitEntities = new HashSet<>();

	// Active server-authoritative 3D skill trackers (zero block modification!)
	private final List<FanLavaRay> activeFanRays = new ArrayList<>();
	private final List<PyreJavelinArc> activePyreJavelins = new ArrayList<>();

	// Nether Dungeon (Infernal Bastion) Boss Arena Lock metadata
	private boolean arenaConfigured = false;
	private boolean arenaLocked = false;
	private boolean rewardUnlocked = false;
	private int emptyArenaTicks = 0;
	@Nullable
	private BlockPos homePos = null;
	@Nullable
	private BlockPos arenaMin = null;
	@Nullable
	private BlockPos arenaMax = null;
	private final List<BlockPos> gateInnerBlocks = new ArrayList<>();
	private final List<BlockPos> gateOuterBlocks = new ArrayList<>();
	private final List<BlockPos> chestSealBlocks = new ArrayList<>();

	public BastionCentaurEntity(EntityType<? extends Monster> type, Level level) {
		super(
			type,
			level,
			Component.translatable("bossbar.chroniclekeeps.bastion_centaur"),
			BossEvent.BossBarColor.RED,
			BossEvent.BossBarOverlay.NOTCHED_10,
			false
		);
		this.xpReward = 200;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 480.0)
			.add(Attributes.ATTACK_DAMAGE, 17.0)
			.add(Attributes.MOVEMENT_SPEED, 0.34)
			.add(Attributes.ARMOR, 16.0)
			.add(Attributes.ARMOR_TOUGHNESS, 10.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.95)
			.add(Attributes.FOLLOW_RANGE, 64.0)
			.add(Attributes.STEP_HEIGHT, 3.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ACTION_STATE, ACTION_NONE);
		builder.define(DATA_ACTION_NONCE, 0);
		builder.define(DATA_MOVING_GAIT, false);
		builder.define(DATA_SPRINTING_GAIT, false);
	}

	public int getActionState() {
		return this.entityData.get(DATA_ACTION_STATE);
	}

	public boolean isMovingGait() {
		return this.entityData.get(DATA_MOVING_GAIT);
	}

	public boolean isSprintingGait() {
		return this.entityData.get(DATA_SPRINTING_GAIT);
	}

	@Override
	protected double getBossBarEnterRange() {
		return 42.0;
	}

	@Override
	protected double getBossBarExitRange() {
		return 50.0;
	}

	@Override
	@Nullable
	protected AABB getBossBarArenaBox() {
		if (!this.arenaConfigured || this.arenaMin == null || this.arenaMax == null) {
			return null;
		}
		return new AABB(
			this.arenaMin.getX() - 1.0, this.arenaMin.getY() - 1.0, this.arenaMin.getZ() - 1.0,
			this.arenaMax.getX() + 2.0, this.arenaMax.getY() + 2.0, this.arenaMax.getZ() + 2.0
		);
	}

	@Override
	public boolean fireImmune() {
		return true;
	}

	@Override
	public boolean isInvulnerableTo(DamageSource source) {
		if (source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.FALL) || source.is(DamageTypes.LAVA)
			|| source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.ON_FIRE)) {
			return true;
		}
		return super.isInvulnerableTo(source);
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return false;
	}

	@Override
	protected boolean shouldDespawnInPeaceful() {
		return false;
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new CentaurCombatGoal(this));
		this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 24.0f));
		this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	// =========================================================================
	// ARENA CONFIGURATION & GATE / CHEST LOCKING
	// =========================================================================
	public void configureBastionArena(
		BlockPos home,
		BlockPos minCorner,
		BlockPos maxCorner,
		List<BlockPos> gateInner,
		List<BlockPos> gateOuter,
		List<BlockPos> chestSeals
	) {
		this.arenaConfigured = true;
		this.homePos = home.immutable();
		this.arenaMin = minCorner.immutable();
		this.arenaMax = maxCorner.immutable();
		this.gateInnerBlocks.clear();
		this.gateInnerBlocks.addAll(gateInner);
		this.gateOuterBlocks.clear();
		this.gateOuterBlocks.addAll(gateOuter);
		this.chestSealBlocks.clear();
		this.chestSealBlocks.addAll(chestSeals);
	}

	private void setArenaGateLocked(ServerLevel sl, boolean locked) {
		if (this.arenaLocked == locked) {
			return;
		}
		this.arenaLocked = locked;
		for (BlockPos p : this.gateInnerBlocks) {
			sl.setBlock(p, locked ? Blocks.IRON_BARS.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
		}
		for (BlockPos p : this.gateOuterBlocks) {
			sl.setBlock(p, locked ? Blocks.BARRIER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
		}
		for (BlockPos p : this.chestSealBlocks) {
			sl.setBlock(p, locked ? Blocks.BARRIER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
		}
		this.playSound(locked ? SoundEvents.IRON_DOOR_CLOSE : SoundEvents.IRON_DOOR_OPEN, 1.5f, 0.65f);
		AABB box = this.getBossBarArenaBox();
		if (box != null) {
			Component msg = Component.translatable(locked
				? "message.chroniclekeeps.infernal_bastion.arena_locked"
				: "message.chroniclekeeps.infernal_bastion.arena_unlocked");
			for (ServerPlayer sp : sl.players()) {
				if (box.inflate(8.0).contains(sp.position())) {
					sp.displayClientMessage(msg, false);
				}
			}
		}
	}

	private void tickBastionArena(ServerLevel sl) {
		if (!this.arenaConfigured || this.arenaMin == null || this.arenaMax == null) {
			return;
		}
		AABB arenaBox = this.getBossBarArenaBox();
		if (arenaBox == null) {
			return;
		}
		boolean anyPlayerInside = false;
		for (ServerPlayer sp : sl.players()) {
			if (!sp.isSpectator() && sp.isAlive() && arenaBox.contains(sp.position())) {
				anyPlayerInside = true;
				break;
			}
		}

		if (anyPlayerInside && !this.rewardUnlocked) {
			this.emptyArenaTicks = 0;
			if (!this.arenaLocked) {
				setArenaGateLocked(sl, true);
			}
		} else if (this.arenaLocked) {
			this.emptyArenaTicks++;
			if (this.emptyArenaTicks >= 100) {
				setArenaGateLocked(sl, false);
				if (this.homePos != null && this.isAlive()) {
					this.setHealth(this.getMaxHealth());
					this.setTarget(null);
					this.moveTo(this.homePos.getX() + 0.5, this.homePos.getY(), this.homePos.getZ() + 0.5, this.getYRot(), 0.0f);
				}
			}
		}

		if (this.homePos != null && !arenaBox.inflate(1.5).contains(this.position())) {
			this.moveTo(this.homePos.getX() + 0.5, this.homePos.getY(), this.homePos.getZ() + 0.5, this.getYRot(), 0.0f);
			this.setDeltaMovement(Vec3.ZERO);
		}
	}

	@Override
	public void die(DamageSource cause) {
		super.die(cause);
		this.activeFanRays.clear();
		this.activePyreJavelins.clear();
		this.setActionState(ACTION_NONE);
		if (this.level() instanceof ServerLevel sl) {
			this.rewardUnlocked = true;
			setArenaGateLocked(sl, false);
			sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 4.4, this.getZ(), 56, 2.6, 2.2, 2.6, 0.05);
			sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 3.6, this.getZ(), 42, 2.2, 1.8, 2.2, 0.06);
			sl.sendParticles(ParticleTypes.ASH, this.getX(), this.getY() + 4.8, this.getZ(), 52, 2.8, 2.4, 2.8, 0.04);
		}
	}

	@Override
	protected void tickDeath() {
		++this.deathTime;
		if (this.deathTime >= 36 && !this.level().isClientSide() && !this.isRemoved()) {
			this.level().broadcastEntityEvent(this, (byte) 60);
			this.remove(RemovalReason.KILLED);
		}
	}

	// =========================================================================
	// SERVER TICK: COOLDOWNS, HOOF GAIT VFX, FAN RAYS & PYRE JAVELINS
	// =========================================================================
	@Override
	public void aiStep() {
		super.aiStep();
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}
		if (!this.isAlive()) {
			return;
		}

		tickBastionArena(sl);

		if (this.globalSkillLock > 0) this.globalSkillLock--;
		if (this.chargeCooldown > 0) this.chargeCooldown--;
		if (this.shieldWaveCooldown > 0) this.shieldWaveCooldown--;
		if (this.pyreBarrageCooldown > 0) this.pyreBarrageCooldown--;
		if (this.whirlCleaveCooldown > 0) this.whirlCleaveCooldown--;
		if (this.meleeBasicCooldown > 0) this.meleeBasicCooldown--;

		double hSpeedSq = this.getDeltaMovement().horizontalDistanceSqr();
		boolean moving = this.getActionState() == ACTION_NONE && hSpeedSq > 0.0018;
		boolean sprinting = moving && this.getTarget() != null && this.distanceToSqr(this.getTarget()) > 36.0;
		this.entityData.set(DATA_MOVING_GAIT, moving);
		this.entityData.set(DATA_SPRINTING_GAIT, sprinting);

		if (moving && this.tickCount % 3 == 0) {
			// Blazing colossal hoof prints: FLAME + WHITE_ASH
			sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.25, this.getZ(), 6, 1.85, 0.18, 1.85, 0.03);
			sl.sendParticles(ParticleTypes.WHITE_ASH, this.getX(), this.getY() + 0.55, this.getZ(), 10, 2.1, 0.55, 2.1, 0.02);
		} else if (!moving && this.getActionState() == ACTION_NONE && this.tickCount % 6 == 0) {
			// Furnace chest embers & ash scaled to 2x boss height
			sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 5.2, this.getZ(), 4, 1.4, 1.3, 1.4, 0.015);
			sl.sendParticles(ParticleTypes.ASH, this.getX(), this.getY() + 4.6, this.getZ(), 6, 1.9, 1.5, 1.9, 0.015);
		}

		tickActiveFanRays(sl);
		tickActivePyreJavelins(sl);
	}

	private void setActionState(int state) {
		this.entityData.set(DATA_ACTION_STATE, state);
		this.entityData.set(DATA_ACTION_NONCE, this.entityData.get(DATA_ACTION_NONCE) + 1);
		this.actionTimer = 0;
	}

	private Vec3 getFlatForward() {
		float rad = this.getYRot() * Mth.DEG_TO_RAD;
		return new Vec3(-Mth.sin(rad), 0.0, Mth.cos(rad)).normalize();
	}

	private Vec3 getFlatRight() {
		Vec3 fwd = getFlatForward();
		return new Vec3(-fwd.z, 0.0, fwd.x).normalize();
	}

	private void faceTargetImmediate(@Nullable LivingEntity target) {
		if (target == null) return;
		double dx = target.getX() - this.getX();
		double dz = target.getZ() - this.getZ();
		float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
		this.setYRot(yaw);
		this.setYBodyRot(yaw);
		this.setYHeadRot(yaw);
		this.getLookControl().setLookAt(target, 45.0f, 30.0f);
	}

	private float getBaseAttackDamage() {
		return (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
	}

	// =========================================================================
	// SKILL 1: THIẾT KỴ XUNG PHONG HỎA THƯƠNG (`attack_hellfire_lance_charge`)
	// =========================================================================
	private void tickChargeTelegraph(ServerLevel sl, @Nullable LivingEntity target, int tick) {
		faceTargetImmediate(target);
		this.chargeDir = getFlatForward();
		if (tick == 1) {
			this.chargeHitEntities.clear();
			this.chargeExploded = false;
			this.playSound(SoundEvents.HOGLIN_ANGRY, 1.75f, 0.60f);
		}
		// Converging flames onto the colossal 2x couched Hellfire War Lance
		Vec3 right = getFlatRight();
		Vec3 lanceFocus = this.position().add(this.chargeDir.scale(4.6)).add(right.scale(-1.9)).add(0.0, 4.4, 0.0);
		sl.sendParticles(ParticleTypes.FLAME, lanceFocus.x, lanceFocus.y, lanceFocus.z, 12, 0.85, 0.65, 0.85, 0.05);
		if (tick % 2 == 0) {
			sl.sendParticles(ParticleTypes.LAVA, lanceFocus.x, lanceFocus.y, lanceFocus.z, 6, 0.65, 0.65, 0.65, 0.0);
		}
	}

	private void tickChargeGallop(ServerLevel sl, int tick) {
		if (this.chargeExploded) {
			this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
			return;
		}
		if (tick == CHARGE_GO_TICK) {
			this.playSound(SoundEvents.HORSE_GALLOP, 1.95f, 0.62f);
			this.playSound(SoundEvents.BLAZE_SHOOT, 1.8f, 0.68f);
		}

		// High-speed colossal gallop (~1.16 blocks/tick * 16 ticks ~= 18.5 blocks)
		double speed = 1.16;
		Vec3 vel = new Vec3(this.chargeDir.x * speed, this.getDeltaMovement().y, this.chargeDir.z * speed);
		this.setDeltaMovement(vel);
		this.hurtMarked = true;

		// Colossal conical spiraling hellfire vortex wrapping the 2x couched lance tip ahead of boss!
		Vec3 right = new Vec3(-this.chargeDir.z, 0.0, this.chargeDir.x).normalize();
		Vec3 tipOrigin = this.position().add(this.chargeDir.scale(4.8)).add(0.0, 3.8, 0.0);
		double phase = tick * 0.95;
		for (int ring = 0; ring < 4; ring++) {
			double along = ring * 1.45;
			double rad = 2.40 - ring * 0.52;
			Vec3 ringCenter = tipOrigin.add(this.chargeDir.scale(along));
			for (int k = 0; k < 6; k++) {
				double a = phase + ring * 0.8 + (2.0 * Math.PI * k) / 6.0;
				Vec3 p = ringCenter.add(right.scale(Math.cos(a) * rad)).add(0.0, Math.sin(a) * rad, 0.0);
				sl.sendParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 1, 0.08, 0.08, 0.08, 0.03);
				if (k % 2 == 0) {
					sl.sendParticles(ParticleTypes.LAVA, p.x, p.y, p.z, 1, 0.08, 0.08, 0.08, 0.0);
					sl.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 1, 0.12, 0.12, 0.12, 0.06);
				}
			}
		}
		if (tick % 3 == 0) {
			sl.sendParticles(ParticleTypes.GUST, tipOrigin.x, tipOrigin.y, tipOrigin.z, 2, 0.55, 0.55, 0.55, 0.0);
			this.playSound(SoundEvents.HORSE_GALLOP, 1.5f, 0.72f);
		}
		// Blazing colossal 4-hoof sprint fire sparks behind boss
		sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.35, this.getZ(), 12, 2.0, 0.25, 2.0, 0.05);
		sl.sendParticles(ParticleTypes.WHITE_ASH, this.getX(), this.getY() + 0.7, this.getZ(), 10, 2.2, 0.5, 2.2, 0.03);

		// Piercing ram collision check scaled to 2x colossal lance & body
		float dmg = getBaseAttackDamage() * 1.45f;
		AABB ramBox = this.getBoundingBox().move(this.chargeDir.scale(3.2)).inflate(2.2, 0.8, 2.2);
		for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, ramBox, this::isValidCombatTarget)) {
			if (this.chargeHitEntities.add(e.getUUID())) {
				if (e.hurt(this.damageSources().mobAttack(this), dmg)) {
					e.setDeltaMovement(this.chargeDir.x * 1.65, 0.62, this.chargeDir.z * 1.65);
					e.igniteForSeconds(4.0f);
					e.hurtMarked = true;
					sl.sendParticles(ParticleTypes.EXPLOSION, e.getX(), e.getY() + 1.2, e.getZ(), 3, 0.6, 0.6, 0.6, 0.0);
				}
			}
		}

		// End cleanly if hitting a solid wall or reaching charge finale tick
		BlockPos ahead = BlockPos.containing(this.getX() + this.chargeDir.x * 3.8, this.getY() + 2.0, this.getZ() + this.chargeDir.z * 3.8);
		boolean hitWall = sl.getBlockState(ahead).isSolidRender(sl, ahead);
		if (tick >= CHARGE_END_TICK || hitWall) {
			detonateChargeFinale(sl);
		}
	}

	private void detonateChargeFinale(ServerLevel sl) {
		if (this.chargeExploded) return;
		this.chargeExploded = true;
		this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
		Vec3 burstPos = this.position().add(this.chargeDir.scale(4.6)).add(0.0, 2.6, 0.0);

		this.playSound(SoundEvents.GENERIC_EXPLODE.value(), 2.1f, 0.80f);
		sl.sendParticles(ParticleTypes.EXPLOSION, burstPos.x, burstPos.y, burstPos.z, 7, 1.6, 1.1, 1.6, 0.0);
		sl.sendParticles(ParticleTypes.FLAME, burstPos.x, burstPos.y, burstPos.z, 64, 2.6, 1.6, 2.6, 0.20);
		sl.sendParticles(ParticleTypes.LAVA, burstPos.x, burstPos.y, burstPos.z, 32, 2.0, 1.2, 2.0, 0.0);

		GauntletEffectsS2CPacket.sendToNearby(
			sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
			burstPos, 1.05f, 15, 42.0f
		);

		float finDmg = getBaseAttackDamage() * 1.10f;
		AABB finBox = new AABB(burstPos, burstPos).inflate(6.2, 3.6, 6.2);
		for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, finBox, this::isValidCombatTarget)) {
			if (this.chargeHitEntities.add(e.getUUID()) && e.distanceToSqr(burstPos) <= 6.4 * 6.4) {
				if (e.hurt(this.damageSources().mobAttack(this), finDmg)) {
					e.setDeltaMovement(this.chargeDir.x * 1.35, 0.56, this.chargeDir.z * 1.35);
					e.igniteForSeconds(3.5f);
					e.hurtMarked = true;
				}
			}
		}
	}

	// =========================================================================
	// SKILL 2: PHÁO ĐÀI KHIÊN GIÁNG & SÓNG LỬA HÌNH QUẠT (`attack_bastion_shield_ram_wave`)
	// =========================================================================
	private void tickShieldTelegraph(ServerLevel sl, @Nullable LivingEntity target, int tick) {
		faceTargetImmediate(target);
		if (tick == 1) {
			this.playSound(SoundEvents.ANVIL_PLACE, 1.85f, 0.62f);
		}
		Vec3 fwd = getFlatForward();
		Vec3 right = getFlatRight();
		Vec3 shieldCore = this.position().add(fwd.scale(3.2)).add(right.scale(2.6)).add(0.0, 6.0, 0.0);
		sl.sendParticles(ParticleTypes.FLAME, shieldCore.x, shieldCore.y, shieldCore.z, 12, 0.85, 1.05, 0.85, 0.05);
		if (tick % 2 == 0) {
			sl.sendParticles(ParticleTypes.LAVA, shieldCore.x, shieldCore.y, shieldCore.z, 6, 0.70, 0.85, 0.70, 0.0);
		}
	}

	private void performShieldRamWaveImpact(ServerLevel sl) {
		Vec3 fwd = getFlatForward();
		Vec3 slamOrigin = this.position().add(fwd.scale(4.4));
		BlockParticleOption blackstone = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLACKSTONE.defaultBlockState());

		this.playSound(SoundEvents.GENERIC_EXPLODE.value(), 2.2f, 0.72f);
		this.playSound(SoundEvents.ANVIL_LAND, 1.85f, 0.52f);

		sl.sendParticles(ParticleTypes.EXPLOSION, slamOrigin.x, slamOrigin.y + 1.0, slamOrigin.z, 6, 1.4, 0.8, 1.4, 0.0);
		sl.sendParticles(ParticleTypes.FLAME, slamOrigin.x, slamOrigin.y + 0.8, slamOrigin.z, 52, 2.2, 1.1, 2.2, 0.18);
		sl.sendParticles(ParticleTypes.LAVA, slamOrigin.x, slamOrigin.y + 0.8, slamOrigin.z, 28, 1.9, 0.9, 1.9, 0.0);
		sl.sendParticles(blackstone, slamOrigin.x, slamOrigin.y + 0.6, slamOrigin.z, 52, 2.2, 0.8, 2.2, 0.18);

		GauntletEffectsS2CPacket.sendToNearby(
			sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
			slamOrigin, 1.15f, 18, 42.0f
		);

		// Direct close-range colossal Greatshield slam damage
		float slamDmg = getBaseAttackDamage() * 1.20f;
		AABB closeBox = new AABB(slamOrigin, slamOrigin).inflate(5.8, 3.6, 5.8);
		for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, closeBox, this::isValidCombatTarget)) {
			if (e.distanceToSqr(slamOrigin) <= 6.0 * 6.0) {
				if (e.hurt(this.damageSources().mobAttack(this), slamDmg)) {
					e.setDeltaMovement(fwd.x * 1.15, 0.72, fwd.z * 1.15);
					e.igniteForSeconds(3.0f);
					e.hurtMarked = true;
				}
			}
		}

		// Launch 5 propagating 15.5-block lava shockwave rays across a 90° frontal fan (ZERO floor circles!)
		double baseYawRad = Math.atan2(fwd.z, fwd.x);
		double[] fanOffsetsDeg = { -45.0, -22.5, 0.0, 22.5, 45.0 };
		for (double deg : fanOffsetsDeg) {
			double a = baseYawRad + Math.toRadians(deg);
			Vec3 rayDir = new Vec3(Math.cos(a), 0.0, Math.sin(a)).normalize();
			this.activeFanRays.add(new FanLavaRay(slamOrigin, rayDir, 15.5));
		}
	}

	private void tickActiveFanRays(ServerLevel sl) {
		if (this.activeFanRays.isEmpty()) return;
		float rayDmg = getBaseAttackDamage() * 1.05f;
		BlockParticleOption blackstone = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLACKSTONE.defaultBlockState());

		Iterator<FanLavaRay> it = this.activeFanRays.iterator();
		while (it.hasNext()) {
			FanLavaRay r = it.next();
			r.dist += 1.0;
			if (r.dist > r.maxDist) {
				it.remove();
				continue;
			}
			double px = r.origin.x + r.dir.x * r.dist;
			double pz = r.origin.z + r.dir.z * r.dist;
			double py = resolveGroundY(sl, px, r.origin.y, pz);

			BlockPos wallCheck = BlockPos.containing(px, py + 1.0, pz);
			if (sl.getBlockState(wallCheck).isSolidRender(sl, wallCheck)) {
				it.remove();
				continue;
			}

			// Tall erupting 2x lava + blackstone debris column along the straight fan ray (NO block breaking!)
			for (int h = 0; h < 6; h++) {
				sl.sendParticles(ParticleTypes.FLAME, px, py + 0.30 + h * 0.65, pz, 5, 0.40, 0.24, 0.40, 0.05);
			}
			sl.sendParticles(ParticleTypes.LAVA, px, py + 0.85, pz, 4, 0.38, 0.45, 0.38, 0.0);
			sl.sendParticles(blackstone, px, py + 0.55, pz, 12, 0.48, 0.35, 0.48, 0.16);

			AABB colBox = new AABB(px - 1.75, py - 0.5, pz - 1.75, px + 1.75, py + 3.8, pz + 1.75);
			for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, colBox, this::isValidCombatTarget)) {
				if (r.hitEntities.add(e.getUUID())) {
					if (e.hurt(this.damageSources().mobAttack(this), rayDmg)) {
						e.setDeltaMovement(r.dir.x * 0.80, 0.78, r.dir.z * 0.80);
						e.igniteForSeconds(3.0f);
						e.hurtMarked = true;
					}
				}
			}
		}
	}

	// =========================================================================
	// SKILL 3: CHỒM MÓNG LỬA & MƯA THƯƠNG NHIỆT (`attack_pyre_hoof_barrage`)
	// =========================================================================
	private void tickPyreTelegraph(ServerLevel sl, @Nullable LivingEntity target, int tick) {
		faceTargetImmediate(target);
		// Embers streaming off raised colossal glowing front hooves & sky-pointed 2x Hellfire Lance
		Vec3 skyTip = this.position().add(0.0, 9.6, 0.0);
		sl.sendParticles(ParticleTypes.FLAME, skyTip.x, skyTip.y, skyTip.z, 10, 0.8, 1.0, 0.8, 0.06);
		if (tick % 2 == 0) {
			sl.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 2.6, this.getZ(), 8, 1.75, 0.65, 1.75, 0.0);
		}
	}

	private void performPyreHoofStomp(ServerLevel sl) {
		Vec3 stompPos = this.position().add(getFlatForward().scale(3.2));
		this.playSound(SoundEvents.RAVAGER_ROAR, 2.15f, 0.64f);
		this.playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.65f, 0.88f);

		sl.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, stompPos.x, stompPos.y + 0.8, stompPos.z, 2, 0.8, 0.2, 0.8, 0.0);
		sl.sendParticles(ParticleTypes.FLAME, stompPos.x, stompPos.y + 0.6, stompPos.z, 48, 2.4, 0.7, 2.4, 0.16);
		sl.sendParticles(ParticleTypes.LAVA, stompPos.x, stompPos.y + 0.6, stompPos.z, 24, 2.0, 0.7, 2.0, 0.0);

		GauntletEffectsS2CPacket.sendToNearby(
			sl, this.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
			stompPos, 1.10f, 16, 44.0f
		);
	}

	private void summonPyreJavelin(ServerLevel sl, @Nullable LivingEntity target, int shotIndex) {
		Vec3 launchOrigin = this.position().add(0.0, 9.8, 0.0);
		Vec3 center = target != null
			? target.position().add(target.getDeltaMovement().scale(4.5))
			: this.position().add(getFlatForward().scale(14.0));

		// Spread 6 colossal impacts around target
		double spreadR = (shotIndex == 0) ? 0.8 : (3.2 + (shotIndex % 3) * 1.65);
		double ang = (shotIndex * 1.25) + this.getRandom().nextDouble() * 0.55;
		double tx = center.x + Math.cos(ang) * spreadR;
		double tz = center.z + Math.sin(ang) * spreadR;
		double ty = resolveGroundY(sl, tx, center.y, tz);

		// Clamp cleanly inside boss chamber if configured
		if (this.arenaConfigured && this.arenaMin != null && this.arenaMax != null) {
			tx = Mth.clamp(tx, this.arenaMin.getX() + 1.2, this.arenaMax.getX() - 0.2);
			tz = Mth.clamp(tz, this.arenaMin.getZ() + 1.2, this.arenaMax.getZ() - 0.2);
			ty = resolveGroundY(sl, tx, this.getY(), tz);
		}

		// 13 ticks = 0.65s warning & rainbow arc flight
		this.activePyreJavelins.add(new PyreJavelinArc(launchOrigin, new Vec3(tx, ty, tz), 13));
		this.playSound(SoundEvents.BLAZE_SHOOT, 1.4f, 0.84f + shotIndex * 0.08f);
	}

	private void tickActivePyreJavelins(ServerLevel sl) {
		if (this.activePyreJavelins.isEmpty()) return;
		float dmg = getBaseAttackDamage() * 0.95f;

		Iterator<PyreJavelinArc> it = this.activePyreJavelins.iterator();
		while (it.hasNext()) {
			PyreJavelinArc jav = it.next();
			jav.age++;

			double u = Mth.clamp(jav.age / (double) jav.flightTicks, 0.0, 1.0);
			// Parabolic rainbow arc soaring high then plunging onto target ground!
			Vec3 curr = jav.start.lerp(jav.target, u).add(0.0, Math.sin(Math.PI * u) * 7.8, 0.0);

			// Blazing arcing colossal fire javelin streak in mid-air
			sl.sendParticles(ParticleTypes.FLAME, curr.x, curr.y, curr.z, 9, 0.30, 0.30, 0.30, 0.03);
			sl.sendParticles(ParticleTypes.LAVA, curr.x, curr.y, curr.z, 4, 0.24, 0.24, 0.24, 0.0);

			// Slender vertical warning column at landing spot (`DRIPPING_LAVA` + `END_ROD`, ZERO floor magic circles!)
			for (int h = 0; h < 6; h++) {
				double wy = jav.target.y + 0.4 + h * 1.15;
				sl.sendParticles(ParticleTypes.DRIPPING_LAVA, jav.target.x, wy, jav.target.z, 2, 0.14, 0.16, 0.14, 0.0);
				if (h % 2 == 0) {
					sl.sendParticles(ParticleTypes.END_ROD, jav.target.x, wy, jav.target.z, 1, 0.08, 0.10, 0.08, 0.01);
				}
			}

			if (jav.age >= jav.flightTicks) {
				// Ground detonation (ZERO block breaking, ZERO fire placement!)
				Vec3 hit = jav.target;
				sl.sendParticles(ParticleTypes.EXPLOSION, hit.x, hit.y + 0.7, hit.z, 4, 0.75, 0.60, 0.75, 0.0);
				sl.sendParticles(ParticleTypes.FLAME, hit.x, hit.y + 0.7, hit.z, 36, 1.5, 1.1, 1.5, 0.14);
				sl.sendParticles(ParticleTypes.LAVA, hit.x, hit.y + 0.7, hit.z, 18, 1.3, 0.9, 1.3, 0.0);
				sl.playSound(null, hit.x, hit.y, hit.z, SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 1.25f, 1.12f);

				AABB aoe = new AABB(hit, hit).inflate(3.8, 3.0, 3.8);
				for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, aoe, this::isValidCombatTarget)) {
					if (e.distanceToSqr(hit) <= 4.0 * 4.0) {
						if (e.hurt(this.damageSources().mobAttack(this), dmg)) {
							e.igniteForSeconds(3.0f);
							e.push(0.0, 0.40, 0.0);
							e.hurtMarked = true;
						}
					}
				}
				it.remove();
			}
		}
	}

	// =========================================================================
	// SKILL 4: VÒNG QUÉT HỎA THƯƠNG 360° (`attack_infernal_whirl_cleave`, 2x -> 11.2b radius!)
	// =========================================================================
	private void tickWhirlTelegraph(ServerLevel sl, int tick) {
		if (tick == 1) {
			this.whirlHitEntities.clear();
			this.playSound(SoundEvents.BLAZE_SHOOT, 1.75f, 0.68f);
		}
		Vec3 right = getFlatRight();
		Vec3 bladeSpark = this.position().add(right.scale(-5.0)).add(0.0, 3.8, 0.0);
		sl.sendParticles(ParticleTypes.FLAME, bladeSpark.x, bladeSpark.y, bladeSpark.z, 10, 0.65, 0.45, 0.65, 0.06);
	}

	private void tickWhirlSweep(ServerLevel sl, int tick) {
		int step = tick - WHIRL_START_TICK; // 0..10
		if (step == 0 || step == 5) {
			this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2.2f, 0.48f);
		}

		// Dense multi-ring mid-air horizontal weapon-slash arc sweeping 360 degrees (`radius = 11.2b`)!
		double startDeg = step * 36.0;
		for (int sub = 0; sub < 8; sub++) {
			double ang = Math.toRadians(startDeg + sub * 4.5);
			double dx = Math.cos(ang);
			double dz = Math.sin(ang);
			for (double r : new double[]{ 6.2, 8.8, 11.0 }) {
				double px = this.getX() + dx * r;
				double pz = this.getZ() + dz * r;
				sl.sendParticles(ParticleTypes.FLAME, px, this.getY() + 2.6, pz, 2, 0.22, 0.18, 0.22, 0.04);
				sl.sendParticles(ParticleTypes.FLAME, px, this.getY() + 4.4, pz, 2, 0.22, 0.18, 0.22, 0.04);
				if (sub % 2 == 0) {
					sl.sendParticles(ParticleTypes.LAVA, px, this.getY() + 3.5, pz, 1, 0.20, 0.30, 0.20, 0.0);
				}
				if (sub == 0 && r > 8.0) {
					sl.sendParticles(ParticleTypes.SWEEP_ATTACK, px, this.getY() + 3.4, pz, 1, 0.0, 0.0, 0.0, 0.0);
				}
			}
		}

		float dmg = getBaseAttackDamage() * 1.30f;
		AABB ringBox = this.getBoundingBox().inflate(11.4, 2.8, 11.4);
		for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, ringBox, this::isValidCombatTarget)) {
			double hDistSq = Mth.square(e.getX() - this.getX()) + Mth.square(e.getZ() - this.getZ());
			if (hDistSq <= 11.2 * 11.2 && this.whirlHitEntities.add(e.getUUID())) {
				if (e.hurt(this.damageSources().mobAttack(this), dmg)) {
					Vec3 out = e.position().subtract(this.position());
					Vec3 flatOut = new Vec3(out.x, 0.0, out.z);
					Vec3 dir = flatOut.lengthSqr() > 0.01 ? flatOut.normalize() : getFlatForward();
					e.setDeltaMovement(dir.x * 1.65, 0.58, dir.z * 1.65);
					e.igniteForSeconds(3.5f);
					e.hurtMarked = true;
				}
			}
		}
	}

	private double resolveGroundY(ServerLevel sl, double x, double refY, double z) {
		int bx = Mth.floor(x);
		int bz = Mth.floor(z);
		int startY = Mth.floor(refY) + 2;
		for (int y = startY; y >= startY - 5; y--) {
			BlockPos p = new BlockPos(bx, y, bz);
			if (sl.getBlockState(p).isSolidRender(sl, p) && !sl.getBlockState(p.above()).isSolidRender(sl, p.above())) {
				return y + 1.0;
			}
		}
		return refY;
	}

	private boolean isValidCombatTarget(LivingEntity entity) {
		if (entity == this || !entity.isAlive()) {
			return false;
		}
		if (entity instanceof Player p && (p.isCreative() || p.isSpectator())) {
			return false;
		}
		return !(entity instanceof BastionCentaurEntity);
	}

	// =========================================================================
	// COMBAT AI GOAL (SINGLE-PHASE, ALL 4 EXCLUSIVE CENTAUR SKILLS)
	// =========================================================================
	private static final class CentaurCombatGoal extends Goal {
		private final BastionCentaurEntity boss;

		CentaurCombatGoal(BastionCentaurEntity boss) {
			this.boss = boss;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = boss.getTarget();
			return target != null && target.isAlive() && boss.isAlive();
		}

		@Override
		public boolean canContinueToUse() {
			return boss.getActionState() != ACTION_NONE || canUse();
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			if (!(boss.level() instanceof ServerLevel sl)) {
				return;
			}
			LivingEntity target = boss.getTarget();
			int state = boss.getActionState();

			if (state != ACTION_NONE) {
				boss.getNavigation().stop();
				boss.actionTimer++;
				tickActiveSkill(sl, target, state, boss.actionTimer);
				return;
			}

			if (target == null || !target.isAlive()) {
				return;
			}

			double dist = boss.distanceTo(target);
			boss.getLookControl().setLookAt(target, 35.0f, 30.0f);

			if (boss.globalSkillLock <= 0) {
				// 1. Anti-flank 360° Whirl Cleave (scaled 2x close range <= 10.5b)
				if (boss.whirlCleaveCooldown <= 0 && dist <= 10.5) {
					boss.whirlCleaveCooldown = CD_WHIRL_CLEAVE;
					boss.globalSkillLock = 22;
					boss.faceTargetImmediate(target);
					boss.setActionState(ACTION_WHIRL_CLEAVE);
					return;
				}
				// 2. Bastion Shield Ram & 5-Ray Lava Fan (scaled 2x close/mid <= 12.5b)
				if (boss.shieldWaveCooldown <= 0 && dist <= 12.5) {
					boss.shieldWaveCooldown = CD_SHIELD_RAM_WAVE;
					boss.globalSkillLock = 22;
					boss.faceTargetImmediate(target);
					boss.setActionState(ACTION_SHIELD_RAM_WAVE);
					return;
				}
				// 3. Hellfire Lance Gallop Charge (scaled 2x mid/long 7.5-22.0b)
				if (boss.chargeCooldown <= 0 && dist >= 7.5 && dist <= 22.0) {
					boss.chargeCooldown = CD_LANCE_CHARGE;
					boss.globalSkillLock = 24;
					boss.faceTargetImmediate(target);
					boss.setActionState(ACTION_LANCE_CHARGE);
					return;
				}
				// 4. Pyre Hoof Slam & 6-Javelin Magma Rain (scaled 2x mid/long 7.0-24.0b)
				if (boss.pyreBarrageCooldown <= 0 && dist >= 7.0 && dist <= 24.0) {
					boss.pyreBarrageCooldown = CD_PYRE_BARRAGE;
					boss.globalSkillLock = 26;
					boss.faceTargetImmediate(target);
					boss.setActionState(ACTION_PYRE_BARRAGE);
					return;
				}
			}

			// Fallback colossal lance jab when close & all 4 skills are cooling down
			if (dist <= 8.0 && boss.meleeBasicCooldown <= 0) {
				boss.meleeBasicCooldown = 26;
				boss.faceTargetImmediate(target);
				if (target.hurt(boss.damageSources().mobAttack(boss), boss.getBaseAttackDamage() * 0.90f)) {
					target.igniteForSeconds(2.0f);
					boss.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.55f, 0.65f);
					sl.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY() + 1.2, target.getZ(), 16, 0.55, 0.55, 0.55, 0.08);
				}
			}

			// Galloping pursuit between skills
			double speedMod = dist > 10.0 ? 1.25 : 1.05;
			if (boss.tickCount % 4 == 0) {
				boss.getNavigation().moveTo(target, speedMod);
			}
		}

		private void tickActiveSkill(ServerLevel sl, @Nullable LivingEntity target, int state, int tick) {
			switch (state) {
				case ACTION_LANCE_CHARGE -> {
					if (tick < CHARGE_GO_TICK) {
						boss.tickChargeTelegraph(sl, target, tick);
					} else if (tick <= CHARGE_END_TICK) {
						boss.tickChargeGallop(sl, tick);
					}
					if (tick >= CHARGE_TOTAL_TICKS) {
						boss.setActionState(ACTION_NONE);
					}
				}
				case ACTION_SHIELD_RAM_WAVE -> {
					if (tick < SHIELD_SLAM_TICK) {
						boss.tickShieldTelegraph(sl, target, tick);
					} else if (tick == SHIELD_SLAM_TICK) {
						boss.performShieldRamWaveImpact(sl);
					}
					if (tick >= SHIELD_TOTAL_TICKS) {
						boss.setActionState(ACTION_NONE);
					}
				}
				case ACTION_PYRE_BARRAGE -> {
					if (tick < PYRE_STOMP_TICK) {
						boss.tickPyreTelegraph(sl, target, tick);
					} else {
						if (tick == PYRE_STOMP_TICK) {
							boss.performPyreHoofStomp(sl);
						}
						int rel = tick - PYRE_STOMP_TICK;
						if (rel % PYRE_SHOT_INTERVAL == 0) {
							int shotIdx = rel / PYRE_SHOT_INTERVAL;
							if (shotIdx < PYRE_SHOT_COUNT) {
								boss.summonPyreJavelin(sl, target, shotIdx);
							}
						}
					}
					if (tick >= PYRE_TOTAL_TICKS) {
						boss.setActionState(ACTION_NONE);
					}
				}
				case ACTION_WHIRL_CLEAVE -> {
					if (tick < WHIRL_START_TICK) {
						boss.tickWhirlTelegraph(sl, tick);
					} else if (tick <= WHIRL_END_TICK) {
						boss.tickWhirlSweep(sl, tick);
					}
					if (tick >= WHIRL_TOTAL_TICKS) {
						boss.setActionState(ACTION_NONE);
					}
				}
				default -> boss.setActionState(ACTION_NONE);
			}
		}
	}

	// =========================================================================
	// INTERNAL SERVER VFX & HITBOX RECORDS
	// =========================================================================
	private static final class FanLavaRay {
		final Vec3 origin;
		final Vec3 dir;
		final double maxDist;
		double dist = 0.8;
		final Set<UUID> hitEntities = new HashSet<>();

		FanLavaRay(Vec3 origin, Vec3 dir, double maxDist) {
			this.origin = origin;
			this.dir = dir;
			this.maxDist = maxDist;
		}
	}

	private static final class PyreJavelinArc {
		final Vec3 start;
		final Vec3 target;
		final int flightTicks;
		int age = 0;

		PyreJavelinArc(Vec3 start, Vec3 target, int flightTicks) {
			this.start = start;
			this.target = target;
			this.flightTicks = flightTicks;
		}
	}

	// =========================================================================
	// SOUNDS
	// =========================================================================
	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.BLAZE_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.RAVAGER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.RAVAGER_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 0.68f;
	}

	// =========================================================================
	// NBT PERSISTENCE
	// =========================================================================
	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean("ArenaConfigured", this.arenaConfigured);
		tag.putBoolean("ArenaLocked", this.arenaLocked);
		tag.putBoolean("RewardUnlocked", this.rewardUnlocked);
		if (this.homePos != null) tag.put("HomePos", NbtUtils.writeBlockPos(this.homePos));
		if (this.arenaMin != null) tag.put("ArenaMin", NbtUtils.writeBlockPos(this.arenaMin));
		if (this.arenaMax != null) tag.put("ArenaMax", NbtUtils.writeBlockPos(this.arenaMax));
		writePosList(tag, "GateInner", this.gateInnerBlocks);
		writePosList(tag, "GateOuter", this.gateOuterBlocks);
		writePosList(tag, "ChestSeals", this.chestSealBlocks);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.arenaConfigured = tag.getBoolean("ArenaConfigured");
		this.arenaLocked = tag.getBoolean("ArenaLocked");
		this.rewardUnlocked = tag.getBoolean("RewardUnlocked");
		this.homePos = NbtUtils.readBlockPos(tag, "HomePos").orElse(null);
		this.arenaMin = NbtUtils.readBlockPos(tag, "ArenaMin").orElse(null);
		this.arenaMax = NbtUtils.readBlockPos(tag, "ArenaMax").orElse(null);
		readPosList(tag, "GateInner", this.gateInnerBlocks);
		readPosList(tag, "GateOuter", this.gateOuterBlocks);
		readPosList(tag, "ChestSeals", this.chestSealBlocks);
	}

	private static void writePosList(CompoundTag parent, String key, List<BlockPos> list) {
		ListTag out = new ListTag();
		for (BlockPos p : list) {
			CompoundTag ct = new CompoundTag();
			ct.put("P", NbtUtils.writeBlockPos(p));
			out.add(ct);
		}
		parent.put(key, out);
	}

	private static void readPosList(CompoundTag parent, String key, List<BlockPos> dest) {
		dest.clear();
		if (!parent.contains(key, Tag.TAG_LIST)) return;
		ListTag lt = parent.getList(key, Tag.TAG_COMPOUND);
		for (int i = 0; i < lt.size(); i++) {
			NbtUtils.readBlockPos(lt.getCompound(i), "P").ifPresent(dest::add);
		}
	}

	// =========================================================================
	// GECKOLIB 4 ANIMATION CONTROLLER (0 KEYFRAMES ON `head`)
	// =========================================================================
	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "main_controller", 3, state -> {
			if (this.isDeadOrDying()) {
				return state.setAndContinue(ANIM_DEATH);
			}
			int action = this.getActionState();
			int nonce = this.entityData.get(DATA_ACTION_NONCE);
			if (action != ACTION_NONE) {
				if (nonce != this.clientLastActionNonce) {
					this.clientLastActionNonce = nonce;
					state.getController().forceAnimationReset();
				}
				return switch (action) {
					case ACTION_LANCE_CHARGE -> state.setAndContinue(ANIM_LANCE_CHARGE);
					case ACTION_SHIELD_RAM_WAVE -> state.setAndContinue(ANIM_SHIELD_WAVE);
					case ACTION_PYRE_BARRAGE -> state.setAndContinue(ANIM_PYRE_BARRAGE);
					case ACTION_WHIRL_CLEAVE -> state.setAndContinue(ANIM_WHIRL_CLEAVE);
					default -> state.setAndContinue(ANIM_IDLE);
				};
			}
			this.clientLastActionNonce = nonce;
			if (this.isMovingGait() || state.isMoving()) {
				return state.setAndContinue(this.isSprintingGait() ? ANIM_RUN : ANIM_WALK);
			}
			return state.setAndContinue(ANIM_IDLE);
		}));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


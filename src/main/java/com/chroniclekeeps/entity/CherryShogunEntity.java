package com.chroniclekeeps.entity;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;

/**
 * Sovereign Boss of Mountain Monastery ({@code chroniclekeeps:cherry_shogun} — "Tướng Quân Anh Đào Cổ Tự").
 *
 * <ul>
 *   <li>Single-phase {@link net.minecraft.server.level.ServerBossEvent} ({@code PINK}, {@code NOTCHED_10})
 *       inherited from {@link BaseDungeonBossEntity} with strict {@code 16b} enter / {@code 20b} exit + arena gate.</li>
 *   <li>Head rotation hard-clamped to {@code yaw [-45°, +45°]}, {@code pitch [-25°, +25°]}.</li>
 *   <li>Four-skill GeckoLib swordsmanship kit synchronized via {@link SynchedEntityData} with global skill lock
 *       and zero block destruction:
 *       <ol>
 *         <li>{@code attack_slash} — Thái Đao Trảm Anh Đào (4.5b wide front+flank cleave + cherry leaves).</li>
 *         <li>{@code iaijutsu_charge} → {@code iaijutsu_dash} — Tật Phong Cư Hợp Trảm (14t sheath warning &amp; pink floor
 *             line → swift 10–12b dash through target → 7t delayed sakura afterimage slash along path + brief shield break).</li>
 *         <li>{@code crescent_wave} — Bán Nguyệt Anh Đào Trảm (3-crescent horizontal fan of {@link SakuraSlashProjectileEntity}).</li>
 *         <li>{@code blossom_domain} — Lĩnh Vực Vạn Hoa Trảm (9.5b spinning sakura petal domain + Slowness II + inward wind +
 *             3 expanding circular slash waves + 5 telegraphed blossom strike zones + 5.0b knockback finale + 20t recovery window).</li>
 *       </ol>
 *   </li>
 *   <li>Seals the 35-block Mountain Monastery entrance doorway + 6 flanking chests with crimson-pink sakura barriers on
 *       engagement, unlocking all seals and spawning the Sovereign Reward Chest upon defeat.</li>
 * </ul>
 */
public class CherryShogunEntity extends BaseDungeonBossEntity implements GeoEntity {
	public static final ResourceKey<LootTable> MOUNTAIN_MONASTERY_REWARD_LOOT = ResourceKey.create(
		Registries.LOOT_TABLE,
		ChronicleKeepsMod.id("chests/mountain_monastery_reward")
	);

	// Synced action state (0=NONE, 1=SLASH, 2=IAIJUTSU_CHARGE, 3=IAIJUTSU_DASH, 4=CRESCENT_WAVE, 5=BLOSSOM_DOMAIN, 6=DRAGON_IAIJUTSU)
	private static final EntityDataAccessor<Integer> DATA_ACTION_STATE =
		SynchedEntityData.defineId(CherryShogunEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_TICK =
		SynchedEntityData.defineId(CherryShogunEntity.class, EntityDataSerializers.INT);
	// Synced sword draw/sheathe state (0=SHEATHED, 1=DRAWING, 2=DRAWN, 3=SHEATHING) + transition tick
	private static final EntityDataAccessor<Integer> SWORD_STATE =
		SynchedEntityData.defineId(CherryShogunEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> STATE_TICK =
		SynchedEntityData.defineId(CherryShogunEntity.class, EntityDataSerializers.INT);

	public static final int SWORD_SHEATHED      = 0;
	public static final int SWORD_DRAWING       = 1;
	public static final int SWORD_DRAWN         = 2;
	public static final int SWORD_SHEATHING     = 3;

	public static final int DRAW_DURATION_TICKS    = 20;  // 1.0s unsheathe
	public static final int DRAW_UNSHEATHE_TICK    = 8;   // Exact blade-free moment
	public static final int SHEATHE_DURATION_TICKS = 20;  // 1.0s resheathe
	public static final int SHEATHE_LOCK_TICK      = 12;  // Exact hilt-lock moment
	private static final int OUT_OF_COMBAT_SHEATHE_TICKS = 100; // 5.0s idle before sheathing
	private static final double DRAW_DETECT_RADIUS = 18.0;
	private static final double SHEATHE_CLEAR_RADIUS = 22.0;

	public static final int ACTION_NONE            = 0;
	public static final int ACTION_SLASH           = 1;
	public static final int ACTION_IAIJUTSU_CHARGE = 2;
	public static final int ACTION_IAIJUTSU_DASH   = 3;
	public static final int ACTION_CRESCENT_WAVE   = 4;
	public static final int ACTION_BLOSSOM_DOMAIN  = 5;
	public static final int ACTION_DRAGON_IAIJUTSU = 6;

	// Skill 5 (Cư Hợp Long Ngâm Trảm — 50 ticks / 2.5s) exact synced transitions
	public static final int DRAGON_SHEATHE_TICK    = 10; // 0.50s: Odachi locks into scabbard
	private static final int DRAGON_ROAR_TICK      = 20; // 1.00s: Deep temple dragon growl
	private static final int DRAGON_AIM_LOCK_TICK  = 30; // 1.50s: Stop aim tracking + tsuba cross-spark
	public static final int DRAGON_DRAW_FIRE_TICK  = 34; // 1.70s: Unsheathe slash + launch 3D Spirit Dragon
	private static final int DRAGON_TOTAL_TICKS    = 50; // 2.50s: Follow-through recovery

	// Skill timing constants (aligned 1:1 with cherry_shogun.animation.json)
	private static final int SLASH_HIT_TICK              = 10; // 0.50s
	private static final int SLASH_TOTAL_TICKS           = 20; // 1.00s
	private static final int IAIJUTSU_CHARGE_TICKS       = 14; // 0.70s sheath telegraph
	private static final int IAIJUTSU_DASH_MOVE_TICKS    = 4;  // 0.20s rapid 10-12b dash
	private static final int IAIJUTSU_AFTERIMAGE_TICK    = 8;  // 7 ticks after dash launch
	private static final int IAIJUTSU_DASH_TOTAL_TICKS   = 17; // 0.85s
	private static final int CRESCENT_FIRE_TICK          = 10; // 0.50s 3-wave horizontal fan
	private static final int CRESCENT_TOTAL_TICKS        = 26; // 1.30s
	private static final int DOMAIN_PLUNGE_TICK          = 18; // 0.90s Odachi plunges into floor
	private static final int DOMAIN_FINALE_TICK          = 56; // 2.80s upward petal eruption
	private static final int DOMAIN_TOTAL_TICKS          = 65; // 3.25s + 20t recovery opening

	private static final double DOMAIN_RADIUS            = 9.5;
	private static final double IAIJUTSU_DASH_DISTANCE   = 11.5;

	// Unified 4-tone Cataclysm-grade Sakura VFX palette (#FFF0F8 core, #FF54A8 blossom, #990F36 crimson, #FFD970 antique gold)
	private static final DustParticleOptions SAKURA_CORE_DUST =
		new DustParticleOptions(new Vector3f(1.00f, 0.94f, 0.97f), 0.95f);
	private static final DustParticleOptions SAKURA_PINK_DUST =
		new DustParticleOptions(new Vector3f(1.00f, 0.33f, 0.66f), 1.10f);
	private static final DustParticleOptions SAKURA_BRIGHT_DUST = SAKURA_CORE_DUST;
	private static final DustParticleOptions CRIMSON_ENERGY_DUST =
		new DustParticleOptions(new Vector3f(0.60f, 0.06f, 0.21f), 1.15f);
	private static final DustParticleOptions GOLD_GLINT_DUST =
		new DustParticleOptions(new Vector3f(1.00f, 0.85f, 0.44f), 0.85f);

	// GeckoLib 4 animations
	private static final RawAnimation ANIM_IDLE_SHEATHED   = RawAnimation.begin().thenLoop("animation.cherry_shogun.idle_sheathed");
	private static final RawAnimation ANIM_DRAW_SWORD      = RawAnimation.begin().thenPlayAndHold("animation.cherry_shogun.draw_sword");
	private static final RawAnimation ANIM_SHEATHE_SWORD   = RawAnimation.begin().thenPlayAndHold("animation.cherry_shogun.sheathe_sword");
	private static final RawAnimation ANIM_IDLE            = RawAnimation.begin().thenLoop("animation.cherry_shogun.idle");
	private static final RawAnimation ANIM_WALK            = RawAnimation.begin().thenLoop("animation.cherry_shogun.walk");
	private static final RawAnimation ANIM_SLASH           = RawAnimation.begin().thenPlay("animation.cherry_shogun.attack_slash");
	private static final RawAnimation ANIM_IAIJUTSU_CHARGE = RawAnimation.begin().thenPlayAndHold("animation.cherry_shogun.iaijutsu_charge");
	private static final RawAnimation ANIM_IAIJUTSU_DASH   = RawAnimation.begin().thenPlay("animation.cherry_shogun.iaijutsu_dash");
	private static final RawAnimation ANIM_CRESCENT_WAVE   = RawAnimation.begin().thenPlay("animation.cherry_shogun.crescent_wave");
	private static final RawAnimation ANIM_BLOSSOM_DOMAIN  = RawAnimation.begin().thenPlay("animation.cherry_shogun.blossom_domain");
	private static final RawAnimation ANIM_DRAGON_IAIJUTSU = RawAnimation.begin().thenPlay("animation.cherry_shogun.dragon_iaijutsu");
	private static final RawAnimation ANIM_DEATH           = RawAnimation.begin().thenPlayAndHold("animation.cherry_shogun.death");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	// Combat cooldowns, global skill lock, out-of-combat timer & active technique state
	private int outOfCombatTicks = 0;
	private int combatAggroGraceTicks = 0;
	private int actionTimer = 0;
	private int globalSkillLockTicks = 0;
	private int slashCooldown = 0;
	private int iaijutsuCooldown = 90;
	private int crescentCooldown = 110;
	private int domainCooldown = 190;
	private int dragonCooldown = 200;
	private int slashComboIndex = 0;

	// Skill 5 (Sakura Dragon Iaijutsu) locked launch vector (tracked ticks 1..30, frozen 31..34 for fair dodge window!)
	private Vec3 dragonAimDir = new Vec3(0.0, 0.0, 1.0);

	// Skill 2 (Iaijutsu) locked path for Beat 1 telegraph -> Beat 2 dash -> Beat 3 delayed afterimage slash
	private float lockedIaiYawDeg = 0.0f;
	private Vec3 iaiDashDir = new Vec3(0.0, 0.0, 1.0);
	private Vec3 iaiDashStart = Vec3.ZERO;
	private Vec3 iaiDashEnd = Vec3.ZERO;

	// Skill 4 (Blossom Domain) active telegraphed blossom strike zones
	private final List<BlossomStrikeZone> activeStrikeZones = new ArrayList<>();

	// Persistent Mountain Monastery boss hall arena lock / vault state
	private boolean hasArena = false;
	private BlockPos homePos = BlockPos.ZERO;
	private BlockPos arenaMin = BlockPos.ZERO;
	private BlockPos arenaMax = BlockPos.ZERO;
	private final List<BlockPos> gateInnerBlocks = new ArrayList<>();
	private final List<BlockPos> gateOuterBlocks = new ArrayList<>();
	private final List<BlockPos> chestSealBlocks = new ArrayList<>();
	private BlockPos rewardPos = BlockPos.ZERO;
	private Direction rewardFacing = Direction.NORTH;
	private boolean arenaLocked = false;
	private boolean arenaCleared = false;

	private static final class BlossomStrikeZone {
		final Vec3 center;
		int ticksLeft;

		BlossomStrikeZone(Vec3 center, int telegraphTicks) {
			this.center = center;
			this.ticksLeft = telegraphTicks;
		}
	}

	public CherryShogunEntity(EntityType<? extends Monster> entityType, Level level) {
		super(
			entityType,
			level,
			Component.translatable("bossbar.chroniclekeeps.cherry_shogun"),
			BossEvent.BossBarColor.PINK,
			BossEvent.BossBarOverlay.NOTCHED_10,
			false
		);
		this.xpReward = 200;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 480.0)
			.add(Attributes.ATTACK_DAMAGE, 18.0)
			.add(Attributes.MOVEMENT_SPEED, 0.30)
			.add(Attributes.FOLLOW_RANGE, 32.0)
			.add(Attributes.ARMOR, 16.0)
			.add(Attributes.ARMOR_TOUGHNESS, 10.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.92)
			.add(Attributes.STEP_HEIGHT, 1.25);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ACTION_STATE, ACTION_NONE);
		builder.define(DATA_ACTION_TICK, 0);
		builder.define(SWORD_STATE, SWORD_SHEATHED);
		builder.define(STATE_TICK, 0);
	}

	public int getSwordState() {
		return this.entityData.get(SWORD_STATE);
	}

	private void setSwordState(int state) {
		this.entityData.set(SWORD_STATE, state);
	}

	public int getStateTick() {
		return this.entityData.get(STATE_TICK);
	}

	private void setStateTick(int tick) {
		this.entityData.set(STATE_TICK, tick);
	}

	public int getActionTick() {
		return this.entityData.get(DATA_ACTION_TICK);
	}

	private void setActionTick(int tick) {
		this.entityData.set(DATA_ACTION_TICK, tick);
	}

	/**
	 * Single authoritative sword-in-scabbard invariant across all 4 sword states AND Skill 5 (Cư Hợp Long Ngâm Trảm).
	 * Guarantees strictly ONE Odachi visible at every tick (never double sword, never stuck invisible).
	 */
	public boolean isSwordInScabbard() {
		int s = this.getSwordState();
		int t = this.getStateTick();
		if (s == SWORD_SHEATHED
			|| (s == SWORD_DRAWING && t < DRAW_UNSHEATHE_TICK)
			|| (s == SWORD_SHEATHING && t >= SHEATHE_LOCK_TICK)) {
			return true;
		}
		int action = this.getActionState();
		int actTick = this.getActionTick();
		return action == ACTION_DRAGON_IAIJUTSU
			&& actTick >= DRAGON_SHEATHE_TICK
			&& actTick < DRAGON_DRAW_FIRE_TICK;
	}

	public boolean isBladePhysicallyDrawn() {
		return !this.isSwordInScabbard();
	}

	@Override
	public int getMaxHeadYRot() {
		return 45;
	}

	@Override
	public int getMaxHeadXRot() {
		return 25;
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new CherryShogunCombatGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 18.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this) {
			@Override
			public boolean canUse() {
				return CherryShogunEntity.this.getSwordState() == SWORD_DRAWN && super.canUse();
			}
		});

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	public int getActionState() {
		return this.entityData.get(DATA_ACTION_STATE);
	}

	private void setActionState(int state) {
		this.entityData.set(DATA_ACTION_STATE, state);
	}

	/**
	 * Configures Mountain Monastery boss chamber bounds, 35-block entrance sakura energy seal, 6 flanking
	 * chest seals, and central Sovereign Reward Chest pedestal during worldgen placement.
	 */
	public void configureMonasteryArena(
		BlockPos home,
		BlockPos min,
		BlockPos max,
		List<BlockPos> gateInner,
		List<BlockPos> gateOuter,
		List<BlockPos> chestSeals,
		BlockPos reward,
		Direction facing
	) {
		this.hasArena = true;
		this.homePos = home.immutable();
		this.arenaMin = min.immutable();
		this.arenaMax = max.immutable();
		this.gateInnerBlocks.clear();
		for (BlockPos p : gateInner) {
			this.gateInnerBlocks.add(p.immutable());
		}
		this.gateOuterBlocks.clear();
		for (BlockPos p : gateOuter) {
			this.gateOuterBlocks.add(p.immutable());
		}
		this.chestSealBlocks.clear();
		for (BlockPos p : chestSeals) {
			this.chestSealBlocks.add(p.immutable());
		}
		this.rewardPos = reward.immutable();
		this.rewardFacing = facing;
		this.arenaLocked = false;
		this.arenaCleared = false;
	}

	@Override
	@Nullable
	protected AABB getBossBarArenaBox() {
		if (!this.hasArena) {
			return null;
		}
		return new AABB(
			this.arenaMin.getX(), this.arenaMin.getY(), this.arenaMin.getZ(),
			this.arenaMax.getX() + 1.0, this.arenaMax.getY() + 1.0, this.arenaMax.getZ() + 1.0
		);
	}

	// =========================================================================
	// CLIENT-ONLY AMBIENT CHERRY LEAVES & ODACHI SPIRIT BLADE SHIMMER
	// =========================================================================
	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide && this.isAlive()) {
			spawnAmbientSakuraParticles();
		}
	}

	private void spawnAmbientSakuraParticles() {
		float bodyYawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		double fwdX = -Math.sin(bodyYawRad);
		double fwdZ = Math.cos(bodyYawRad);
		double leftX = Math.cos(bodyYawRad);
		double leftZ = Math.sin(bodyYawRad);

		// Drifting cherry blossom petals cascading softly from the left-shoulder ancient cherry branch (clean, minimal!)
		if (this.tickCount % 6 == 0) {
			double px = this.getX() + leftX * (1.10 + this.random.nextDouble() * 0.85) - fwdX * (0.45 + this.random.nextDouble() * 0.55);
			double py = this.getY() + 2.85 + this.random.nextDouble() * 1.45;
			double pz = this.getZ() + leftZ * (1.10 + this.random.nextDouble() * 0.85) - fwdZ * (0.45 + this.random.nextDouble() * 0.55);
			this.level().addParticle(
				ParticleTypes.CHERRY_LEAVES,
				px, py, pz,
				(this.random.nextDouble() - 0.5) * 0.025,
				-0.022,
				(this.random.nextDouble() - 0.5) * 0.025
			);
		}

		// Restrained 1-2 crisp luminous glints strictly near the drawn Odachi blade tip
		if (this.isBladePhysicallyDrawn() && this.tickCount % 5 == 0) {
			double along = 1.65 + this.random.nextDouble() * 1.35;
			double rightX = -leftX;
			double rightZ = -leftZ;
			double bx = this.getX() + rightX * (0.95 + along * 0.78) + fwdX * (0.25 + along * 0.46);
			double by = this.getY() + 1.85 - along * 0.34;
			double bz = this.getZ() + rightZ * (0.95 + along * 0.78) + fwdZ * (0.25 + along * 0.46);
			this.level().addParticle(
				this.random.nextBoolean() ? SAKURA_CORE_DUST : SAKURA_PINK_DUST,
				bx, by, bz,
				0.0, 0.012, 0.0
			);
		}
	}

	// =========================================================================
	// SERVER TICK: SWORD DRAW/SHEATHE STATE MACHINE, ARENA LOCK & 4-SKILL AI
	// =========================================================================
	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (!(this.level() instanceof ServerLevel sl) || !this.isAlive()) {
			return;
		}

		if (this.globalSkillLockTicks > 0) this.globalSkillLockTicks--;
		if (this.combatAggroGraceTicks > 0) this.combatAggroGraceTicks--;
		if (this.slashCooldown > 0) this.slashCooldown--;
		if (this.iaijutsuCooldown > 0) this.iaijutsuCooldown--;
		if (this.crescentCooldown > 0) this.crescentCooldown--;
		if (this.domainCooldown > 0) this.domainCooldown--;
		if (this.dragonCooldown > 0) this.dragonCooldown--;

		if (this.hasArena) {
			enforceArenaContainment(sl);
		}

		if (!this.activeStrikeZones.isEmpty()) {
			tickBlossomStrikeZones(sl);
		}

		tickSwordStateMachine(sl);

		int action = this.getActionState();
		if (action != ACTION_NONE) {
			if (this.getSwordState() != SWORD_DRAWN) {
				setActionState(ACTION_NONE);
				setActionTick(0);
				this.actionTimer = 0;
			} else {
				this.actionTimer++;
				setActionTick(this.actionTimer);
				tickActiveAction(sl, action, this.actionTimer);
			}
		}
	}

	@Nullable
	private Player findNearestValidChallenger(ServerLevel sl, double radius) {
		double bestSq = radius * radius;
		Player best = null;
		for (ServerPlayer sp : sl.players()) {
			if (!sp.isAlive() || sp.isCreative() || sp.isSpectator()) {
				continue;
			}
			double dSq = this.distanceToSqr(sp);
			if (dSq <= bestSq) {
				bestSq = dSq;
				best = sp;
			}
		}
		return best;
	}

	private void beginDrawingSword(@Nullable LivingEntity provocateur) {
		int cur = this.getSwordState();
		this.outOfCombatTicks = 0;
		if (cur == SWORD_DRAWN || cur == SWORD_DRAWING) {
			return;
		}
		// If still holding the blade during first half of sheathing, snap seamlessly back to DRAWN!
		if (cur == SWORD_SHEATHING && this.getStateTick() < SHEATHE_LOCK_TICK) {
			this.setSwordState(SWORD_DRAWN);
			this.setStateTick(0);
			return;
		}
		this.setSwordState(SWORD_DRAWING);
		this.setStateTick(0);
		this.getNavigation().stop();
		this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);
		if (provocateur != null && provocateur.isAlive()) {
			faceTargetYaw(provocateur);
		}
	}

	private void tickSwordStateMachine(ServerLevel sl) {
		int state = this.getSwordState();
		Player nearDrawPlayer = findNearestValidChallenger(sl, DRAW_DETECT_RADIUS);
		LivingEntity curTarget = this.getTarget();
		if (curTarget instanceof Player p && (!p.isAlive() || p.isCreative() || p.isSpectator())) {
			this.setTarget(null);
			curTarget = null;
		}

		if (state == SWORD_SHEATHED) {
			// Stoic stationary guardian stance: zero wandering, zero skills until drawn!
			this.getNavigation().stop();
			this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);
			this.outOfCombatTicks = 0;

			if (nearDrawPlayer != null) {
				if (curTarget == null) {
					this.setTarget(nearDrawPlayer);
				}
				beginDrawingSword(nearDrawPlayer);
			} else if (curTarget != null && curTarget.isAlive()) {
				beginDrawingSword(curTarget);
			}
		} else if (state == SWORD_DRAWING) {
			// 20-tick (1.0s) ceremonial Odachi draw with movement locked
			this.getNavigation().stop();
			this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);
			LivingEntity lookAt = (curTarget != null && curTarget.isAlive()) ? curTarget : nearDrawPlayer;
			if (lookAt != null) {
				faceTargetYaw(lookAt);
			}

			int nextTick = this.getStateTick() + 1;
			this.setStateTick(nextTick);

			if (nextTick == 2) {
				// Soft thumb-click unlocking koiguchi mouth right before draw
				sl.playSound(null, this.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(), this.getSoundSource(), 0.9f, 1.55f);
			}
			if (nextTick >= 4 && nextTick <= 7) {
				// Ticks 4-7: 8 crisp sakura-pink energy motes converging sharply inward to left-hip tsuba + gold glint!
				float bodyYawRad = this.yBodyRot * Mth.DEG_TO_RAD;
				double hiltX = this.getX() + Math.cos(bodyYawRad) * 0.85;
				double hiltY = this.getY() + 1.80;
				double hiltZ = this.getZ() + Math.sin(bodyYawRad) * 0.85;
				double a = (nextTick - 4) * 1.57;
				for (int i = 0; i < 2; i++) {
					double ang = a + i * Math.PI;
					double r = 1.65 - (nextTick - 4) * 0.35;
					sl.sendParticles(SAKURA_PINK_DUST, hiltX + Math.cos(ang) * r, hiltY + 0.25 * Math.sin(ang), hiltZ + Math.sin(ang) * r, 1, 0.0, 0.0, 0.0, 0.0);
				}
				if (nextTick == 7) {
					sl.sendParticles(GOLD_GLINT_DUST, hiltX, hiltY, hiltZ, 6, 0.12, 0.12, 0.12, 0.02);
					sl.sendParticles(ParticleTypes.END_ROD, hiltX, hiltY, hiltZ, 3, 0.06, 0.06, 0.06, 0.03);
				}
			}
			if (nextTick == DRAW_UNSHEATHE_TICK) {
				// Tick 8: Exact blade-free flash — crisp horizontal SWEEP_ARC + petal wind gust + steel sparks!
				sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.45f, 1.40f);
				sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.25f, 1.60f);

				sl.addFreshEntity(SakuraSlashVfxEntity.create(
					sl, this.position().add(0.0, 1.85, 0.0), SakuraSlashVfxEntity.VARIANT_SWEEP_ARC, this.getYRot(), 0.0f, -14.0f, 3.4f, 8, 0
				));
				sl.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY() + 1.65, this.getZ(), 14, 0.85, 0.45, 0.85, 0.22);
				sl.sendParticles(ParticleTypes.CHERRY_LEAVES, this.getX(), this.getY() + 1.45, this.getZ(), 28, 1.85, 0.55, 1.85, 0.14);
			}
			if (nextTick >= DRAW_DURATION_TICKS) {
				this.setSwordState(SWORD_DRAWN);
				this.setStateTick(0);
				this.outOfCombatTicks = 0;
				this.globalSkillLockTicks = Math.max(this.globalSkillLockTicks, 6);
			}
		} else if (state == SWORD_DRAWN) {
			// Active combat state: count out-of-combat ticks when no target & no valid player inside 22.0b
			boolean activeSkill = this.getActionState() != ACTION_NONE;
			double targetKeepRadius = this.combatAggroGraceTicks > 0 ? 32.0 : SHEATHE_CLEAR_RADIUS;
			boolean hasLiveTarget = curTarget != null && curTarget.isAlive()
				&& this.distanceToSqr(curTarget) <= targetKeepRadius * targetKeepRadius;
			Player nearClearPlayer = findNearestValidChallenger(sl, SHEATHE_CLEAR_RADIUS);

			if (activeSkill || hasLiveTarget || nearClearPlayer != null) {
				this.outOfCombatTicks = 0;
			} else {
				this.setTarget(null);
				this.outOfCombatTicks++;
				if (this.outOfCombatTicks >= OUT_OF_COMBAT_SHEATHE_TICKS) {
					this.outOfCombatTicks = 0;
					this.setSwordState(SWORD_SHEATHING);
					this.setStateTick(0);
					this.getNavigation().stop();
					this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);
				}
			}
		} else if (state == SWORD_SHEATHING) {
			// 20-tick (1.0s) chiburi flourish & clean resheathe into left-hip scabbard
			this.getNavigation().stop();
			this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);

			if (nearDrawPlayer != null || (curTarget != null && curTarget.isAlive())) {
				LivingEntity prov = nearDrawPlayer != null ? nearDrawPlayer : curTarget;
				if (curTarget == null && nearDrawPlayer != null) {
					this.setTarget(nearDrawPlayer);
				}
				beginDrawingSword(prov);
				return;
			}

			int nextTick = this.getStateTick() + 1;
			this.setStateTick(nextTick);

			if (nextTick == 4) {
				// Crisp chiburi petal shake sound
				sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 0.75f, 1.55f);
			}
			if (nextTick == SHEATHE_LOCK_TICK) {
				// Tick 12: Crisp metallic lock-in click + compact white-gold flash at koiguchi mouth!
				sl.playSound(null, this.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(), this.getSoundSource(), 1.30f, 1.45f);
				sl.playSound(null, this.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, this.getSoundSource(), 0.75f, 1.80f);

				float bodyYawRad = this.yBodyRot * Mth.DEG_TO_RAD;
				double mx = this.getX() + Math.cos(bodyYawRad) * 1.00;
				double my = this.getY() + 1.85;
				double mz = this.getZ() + Math.sin(bodyYawRad) * 1.00;
				sl.sendParticles(GOLD_GLINT_DUST, mx, my, mz, 7, 0.10, 0.10, 0.10, 0.02);
				sl.sendParticles(ParticleTypes.END_ROD, mx, my, mz, 4, 0.06, 0.06, 0.06, 0.04);
				sl.sendParticles(ParticleTypes.CHERRY_LEAVES, mx, my, mz, 8, 0.28, 0.24, 0.28, 0.06);
			}
			if (nextTick >= SHEATHE_DURATION_TICKS) {
				this.setSwordState(SWORD_SHEATHED);
				this.setStateTick(0);
				this.outOfCombatTicks = 0;
			}
		}
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		boolean damaged = super.hurt(source, amount);
		if (damaged && !this.level().isClientSide && this.isAlive()) {
			this.combatAggroGraceTicks = 100;
			LivingEntity attacker = source.getEntity() instanceof LivingEntity le ? le : null;
			if (attacker != null && (!(attacker instanceof Player p) || (!p.isCreative() && !p.isSpectator()))) {
				if (this.getTarget() == null) {
					this.setTarget(attacker);
				}
			}
			if (this.getSwordState() == SWORD_SHEATHED || this.getSwordState() == SWORD_SHEATHING) {
				beginDrawingSword(attacker);
			} else {
				this.outOfCombatTicks = 0;
			}
		}
		return damaged;
	}

	private void enforceArenaContainment(ServerLevel sl) {
		AABB arena = getBossBarArenaBox();
		if (arena == null) {
			return;
		}

		LivingEntity target = this.getTarget();
		if (!this.arenaLocked && !this.arenaCleared && target instanceof ServerPlayer sp
			&& sp.isAlive() && !sp.isSpectator() && arena.contains(sp.position())) {
			lockMonasteryArena(sl);
		}

		// Soft leash back to sanctum center if knocked outside arena bounds
		if (!arena.inflate(1.5).contains(this.position())) {
			this.teleportTo(this.homePos.getX() + 0.5, this.homePos.getY(), this.homePos.getZ() + 0.5);
			this.setDeltaMovement(Vec3.ZERO);
		}

		// Release entrance seal & recover HP if all live challengers leave or fall
		if (this.arenaLocked && this.tickCount % 40 == 0) {
			boolean anyChallenger = false;
			for (ServerPlayer sp : sl.players()) {
				if (sp.isAlive() && !sp.isSpectator() && arena.inflate(2.0).contains(sp.position())) {
					anyChallenger = true;
					break;
				}
			}
			if (!anyChallenger) {
				releaseGateOnly(sl);
				this.setTarget(null);
				if (this.getHealth() < this.getMaxHealth()) {
					this.setHealth(this.getMaxHealth());
				}
			}
		}
	}

	private void lockMonasteryArena(ServerLevel sl) {
		this.arenaLocked = true;
		for (int i = 0; i < this.gateInnerBlocks.size(); i++) {
			BlockPos pos = this.gateInnerBlocks.get(i);
			boolean isEdge = (i % 7 == 0) || (i % 7 == 6) || (i < 7) || (i >= this.gateInnerBlocks.size() - 7);
			BlockState sealState = isEdge
				? Blocks.RED_STAINED_GLASS.defaultBlockState()
				: Blocks.PINK_STAINED_GLASS.defaultBlockState();
			if (sl.getBlockState(pos).isAir() || sl.getBlockState(pos).is(Blocks.PINK_STAINED_GLASS)) {
				sl.setBlock(pos, sealState, 3);
			}
		}
		for (BlockPos pos : this.gateOuterBlocks) {
			if (sl.getBlockState(pos).isAir()) {
				sl.setBlock(pos, Blocks.BARRIER.defaultBlockState(), 3);
			}
		}
		for (BlockPos pos : this.chestSealBlocks) {
			if (sl.getBlockState(pos).isAir()) {
				sl.setBlock(pos, Blocks.PINK_STAINED_GLASS.defaultBlockState(), 3);
			}
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.4f, 0.72f);
		sl.playSound(null, this.blockPosition(), SoundEvents.ANVIL_PLACE, this.getSoundSource(), 1.1f, 1.35f);
		AABB notifyBox = getBossBarArenaBox();
		if (notifyBox != null) {
			for (ServerPlayer sp : sl.players()) {
				if (notifyBox.inflate(8.0).contains(sp.position())) {
					sp.sendSystemMessage(Component.translatable("message.chroniclekeeps.mountain_monastery.arena_locked"));
				}
			}
		}
	}

	private void releaseGateOnly(ServerLevel sl) {
		this.arenaLocked = false;
		for (BlockPos pos : this.gateInnerBlocks) {
			BlockState st = sl.getBlockState(pos);
			if (st.is(Blocks.PINK_STAINED_GLASS) || st.is(Blocks.RED_STAINED_GLASS)) {
				sl.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
			}
		}
		for (BlockPos pos : this.gateOuterBlocks) {
			if (sl.getBlockState(pos).is(Blocks.BARRIER)) {
				sl.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
			}
		}
	}

	private void unlockMonasteryArenaAndSpawnReward(ServerLevel sl) {
		if (!this.hasArena || this.arenaCleared) {
			return;
		}
		this.arenaCleared = true;
		releaseGateOnly(sl);

		for (BlockPos pos : this.chestSealBlocks) {
			if (sl.getBlockState(pos).is(Blocks.PINK_STAINED_GLASS)) {
				sl.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
				sl.sendParticles(ParticleTypes.CHERRY_LEAVES, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 14, 0.35, 0.35, 0.35, 0.08);
				sl.sendParticles(SAKURA_BRIGHT_DUST, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 10, 0.3, 0.3, 0.3, 0.05);
			}
		}

		if (!this.rewardPos.equals(BlockPos.ZERO)) {
			BlockState chestState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, this.rewardFacing);
			sl.setBlock(this.rewardPos, chestState, 3);
			BlockEntity be = sl.getBlockEntity(this.rewardPos);
			if (be instanceof ChestBlockEntity chest) {
				chest.setLootTable(MOUNTAIN_MONASTERY_REWARD_LOOT, sl.getRandom().nextLong());
				chest.setChanged();
			}
			sl.sendParticles(
				ParticleTypes.CHERRY_LEAVES,
				this.rewardPos.getX() + 0.5,
				this.rewardPos.getY() + 1.0,
				this.rewardPos.getZ() + 0.5,
				45, 0.75, 0.75, 0.75, 0.16
			);
			sl.sendParticles(
				ParticleTypes.TOTEM_OF_UNDYING,
				this.rewardPos.getX() + 0.5,
				this.rewardPos.getY() + 1.0,
				this.rewardPos.getZ() + 0.5,
				32, 0.65, 0.65, 0.65, 0.14
			);
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.GLASS_BREAK, this.getSoundSource(), 1.35f, 0.95f);
		sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.4f, 1.25f);
		AABB notifyBox = getBossBarArenaBox();
		if (notifyBox != null) {
			for (ServerPlayer sp : sl.players()) {
				if (notifyBox.inflate(16.0).contains(sp.position())) {
					sp.sendSystemMessage(Component.translatable("message.chroniclekeeps.mountain_monastery.arena_unlocked"));
				}
			}
		}
	}

	@Override
	public void die(DamageSource source) {
		this.activeStrikeZones.clear();
		if (this.level() instanceof ServerLevel sl) {
			unlockMonasteryArenaAndSpawnReward(sl);
			sl.sendParticles(ParticleTypes.CHERRY_LEAVES, this.getX(), this.getY() + 2.0, this.getZ(), 80, 1.8, 1.6, 1.8, 0.16);
			sl.sendParticles(SAKURA_BRIGHT_DUST, this.getX(), this.getY() + 1.8, this.getZ(), 45, 1.4, 1.4, 1.4, 0.10);
			sl.sendParticles(CRIMSON_ENERGY_DUST, this.getX(), this.getY() + 1.4, this.getZ(), 35, 1.2, 1.0, 1.2, 0.08);
		}
		setActionState(ACTION_NONE);
		setActionTick(0);
		this.actionTimer = 0;
		super.die(source);
	}

	// =========================================================================
	// COMBAT EXECUTION: 4-SKILL SWORDSMANSHIP STATE MACHINE
	// =========================================================================
	private void startAction(int action, @Nullable String triggerAnimName) {
		this.setActionState(action);
		this.setActionTick(0);
		this.actionTimer = 0;
		this.getNavigation().stop();

		if (action == ACTION_IAIJUTSU_CHARGE) {
			LivingEntity tgt = this.getTarget();
			if (tgt != null && tgt.isAlive()) {
				double dx = tgt.getX() - this.getX();
				double dz = tgt.getZ() - this.getZ();
				double len = Math.hypot(dx, dz);
				this.iaiDashDir = len > 1e-4
					? new Vec3(dx / len, 0.0, dz / len)
					: Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
				this.lockedIaiYawDeg = (float) (Mth.atan2(this.iaiDashDir.z, this.iaiDashDir.x) * Mth.RAD_TO_DEG) - 90.0f;
			} else {
				this.lockedIaiYawDeg = this.getYRot();
				this.iaiDashDir = Vec3.directionFromRotation(0.0f, this.lockedIaiYawDeg).normalize();
			}
			this.setYRot(this.lockedIaiYawDeg);
			this.yBodyRot = this.lockedIaiYawDeg;
			this.iaiDashStart = this.position();
			this.iaiDashEnd = this.position();
		} else if (action == ACTION_BLOSSOM_DOMAIN) {
			this.activeStrikeZones.clear();
		} else if (action == ACTION_DRAGON_IAIJUTSU) {
			LivingEntity tgt = this.getTarget();
			if (tgt != null && tgt.isAlive()) {
				faceTargetYaw(tgt);
				Vec3 from = this.position().add(0.0, 1.85, 0.0);
				Vec3 to = tgt.position().add(0.0, tgt.getBbHeight() * 0.52, 0.0);
				Vec3 d = to.subtract(from);
				this.dragonAimDir = d.lengthSqr() > 1.0E-5 ? d.normalize() : Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
			} else {
				this.dragonAimDir = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
			}
		}

		if (triggerAnimName != null) {
			this.triggerAnim("action_controller", triggerAnimName);
		}
	}

	private void finishAction(int globalRecoveryTicks) {
		this.setActionState(ACTION_NONE);
		this.setActionTick(0);
		this.actionTimer = 0;
		this.globalSkillLockTicks = Math.max(this.globalSkillLockTicks, globalRecoveryTicks);
	}

	private void tickActiveAction(ServerLevel sl, int action, int tick) {
		LivingEntity target = this.getTarget();

		if (action == ACTION_SLASH) {
			// Skill 1: Thái Đao Trảm Anh Đào (wide front + flanking cleave)
			this.getNavigation().stop();
			if (target != null && target.isAlive() && tick <= SLASH_HIT_TICK) {
				faceTargetYaw(target);
			}
			if (tick == 4) {
				sl.playSound(null, this.blockPosition(), SoundEvents.TRIDENT_THROW.value(), this.getSoundSource(), 0.9f, 1.45f);
			}
			if (tick == SLASH_HIT_TICK) {
				executeOdachiWideSlash(sl);
			}
			if (tick >= SLASH_TOTAL_TICKS) {
				finishAction(8);
			}
		} else if (action == ACTION_IAIJUTSU_CHARGE) {
			// Skill 2 Beat 1 (14t / 0.7s): sheath draw crouch + metallic flash + thin pink floor line telegraph
			this.getNavigation().stop();
			this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);
			// Gentle tracking for first 6 ticks, then hard-lock line for fair dodge window!
			if (tick <= 6 && target != null && target.isAlive()) {
				double dx = target.getX() - this.getX();
				double dz = target.getZ() - this.getZ();
				double len = Math.hypot(dx, dz);
				if (len > 1e-4) {
					this.iaiDashDir = new Vec3(dx / len, 0.0, dz / len);
					this.lockedIaiYawDeg = (float) (Mth.atan2(this.iaiDashDir.z, this.iaiDashDir.x) * Mth.RAD_TO_DEG) - 90.0f;
				}
			}
			this.setYRot(this.lockedIaiYawDeg);
			this.yBodyRot = this.lockedIaiYawDeg;

			if (tick == 1) {
				sl.playSound(null, this.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_1.value(), this.getSoundSource(), 0.85f, 1.60f);
				sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.15f, 1.55f);
			}
			// Spiral pink-crimson sword aura converging sharply into the left-hip Odachi hilt
			spawnIaijutsuChargeSpiral(sl, tick);
			if (tick == 8) {
				// Crisp gold-white glint at tsuba right before hyper-dash launch!
				sl.playSound(null, this.blockPosition(), SoundEvents.TRIDENT_RETURN, this.getSoundSource(), 1.10f, 1.65f);
				float bodyYawRad = this.yBodyRot * Mth.DEG_TO_RAD;
				double hx = this.getX() + Math.cos(bodyYawRad) * 0.95;
				double hz = this.getZ() + Math.sin(bodyYawRad) * 0.95;
				sl.sendParticles(GOLD_GLINT_DUST, hx, this.getY() + 1.65, hz, 8, 0.14, 0.14, 0.14, 0.03);
				sl.sendParticles(ParticleTypes.END_ROD, hx, this.getY() + 1.65, hz, 5, 0.10, 0.10, 0.10, 0.05);
			}
			if (tick % 2 == 0) {
				spawnIaijutsuTelegraphLine(sl);
			}
			if (tick >= IAIJUTSU_CHARGE_TICKS) {
				this.iaiDashStart = this.position();
				this.iaiDashEnd = this.position();
				this.setActionState(ACTION_IAIJUTSU_DASH);
				this.actionTimer = 0;
				this.triggerAnim("action_controller", "iaijutsu_dash");
				sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.5f, 0.85f);
				sl.playSound(null, this.blockPosition(), SoundEvents.WIND_CHARGE_BURST.value(), this.getSoundSource(), 1.2f, 1.35f);
			}
		} else if (action == ACTION_IAIJUTSU_DASH) {
			// Skill 2 Beat 2 (ticks 1..4): swift straight dash 10-12b through target (wall-safe & arena-clamped)
			this.getNavigation().stop();
			this.setYRot(this.lockedIaiYawDeg);
			this.yBodyRot = this.lockedIaiYawDeg;

			if (tick <= IAIJUTSU_DASH_MOVE_TICKS) {
				executeIaijutsuDashStep(sl, IAIJUTSU_DASH_DISTANCE / IAIJUTSU_DASH_MOVE_TICKS);
				this.iaiDashEnd = this.position();
			} else {
				this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);
			}

			// Faint lingering pink razor seam along dash path right before Beat 3 eruption
			if (tick > IAIJUTSU_DASH_MOVE_TICKS && tick < IAIJUTSU_AFTERIMAGE_TICK) {
				spawnIaijutsuSeamPreview(sl);
			}

			// Skill 2 Beat 3 (tick 8 — 7 ticks / 0.35s post-dash): delayed pink sakura slash eruption + shield disable!
			if (tick == IAIJUTSU_AFTERIMAGE_TICK) {
				executeIaijutsuAfterimageSlash(sl);
			}

			if (tick >= IAIJUTSU_DASH_TOTAL_TICKS) {
				finishAction(14);
			}
		} else if (action == ACTION_CRESCENT_WAVE) {
			// Skill 3: Bán Nguyệt Anh Đào Trảm (3-wave horizontal fan of SakuraSlashProjectileEntity)
			this.getNavigation().stop();
			if (target != null && target.isAlive() && tick <= CRESCENT_FIRE_TICK) {
				faceTargetYaw(target);
			}
			if (tick == 4) {
				sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.25f, 1.30f);
				sl.sendParticles(SAKURA_BRIGHT_DUST, this.getX(), this.getY() + 1.8, this.getZ(), 14, 0.55, 0.35, 0.55, 0.06);
			}
			if (tick == CRESCENT_FIRE_TICK) {
				executeCrescentWaveFan(sl, target);
			}
			if (tick == 20) {
				// Follow-through blade flourish petal swirl
				sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.1f, 1.35f);
				sl.sendParticles(ParticleTypes.CHERRY_LEAVES, this.getX(), this.getY() + 1.8, this.getZ(), 18, 1.4, 0.5, 1.4, 0.10);
			}
			if (tick >= CRESCENT_TOTAL_TICKS) {
				finishAction(12);
			}
		} else if (action == ACTION_BLOSSOM_DOMAIN) {
			// Skill 4: Lĩnh Vực Vạn Hoa Trảm (3-beat ultimate + 20t recovery window)
			this.getNavigation().stop();
			this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);
			tickBlossomDomain(sl, target, tick);
			if (tick >= DOMAIN_TOTAL_TICKS) {
				finishAction(20); // 1.0s recovery opening for player counterattack!
			}
		} else if (action == ACTION_DRAGON_IAIJUTSU) {
			// Skill 5: Cư Hợp Long Ngâm Trảm (Sheathe -> Crouch & Charge Dragon Qi -> Unsheathe 3D Spirit Dragon Head!)
			this.getNavigation().stop();
			tickDragonIaijutsu(sl, target, tick);
			if (tick >= DRAGON_TOTAL_TICKS) {
				finishAction(18);
			}
		}
	}

	private void faceTargetYaw(LivingEntity target) {
		double dx = target.getX() - this.getX();
		double dz = target.getZ() - this.getZ();
		float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
		this.setYRot(yaw);
		this.yBodyRot = yaw;
		this.getLookControl().setLookAt(target, 40.0f, 25.0f);
	}

	// =========================================================================
	// SKILL 1: THÁI ĐAO TRẢM ANH ĐÀO (WIDE 4.5b FRONT + FLANKING CLEAVE)
	// =========================================================================
	private void executeOdachiWideSlash(ServerLevel sl) {
		float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
		AABB box = this.getBoundingBox().inflate(4.7, 2.0, 4.7);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			e != this && e.isAlive() && !e.isSpectator() && !(e instanceof CherryShogunEntity)
		);

		for (LivingEntity victim : victims) {
			Vec3 toVictim = victim.position().subtract(this.position());
			Vec3 flat = new Vec3(toVictim.x, 0.0, toVictim.z);
			double dist = flat.length();
			if (dist > 4.6) {
				continue;
			}
			double dot = dist > 1e-4 ? flat.normalize().dot(fwd) : 1.0;
			// Wide >180° sweeping front & flanking arc so side-strafing melee players get caught cleanly
			if (dot >= -0.05 || dist <= 2.6) {
				if (victim.hurt(this.damageSources().mobAttack(this), dmg)) {
					Vec3 push = dist > 1e-4 ? flat.normalize() : fwd;
					victim.push(push.x * 0.45, 0.16, push.z * 0.45);
					victim.hurtMarked = true;
				}
			}
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.45f, 0.94f);
		sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_STRONG, this.getSoundSource(), 1.15f, 1.12f);

		// Alternating combo slash tilt (+18°, -22°, 0°) for crisp dynamic 3D SWEEP_ARC swordsmanship!
		float[] comboRolls = {18.0f, -22.0f, 0.0f};
		float rollDeg = comboRolls[this.slashComboIndex];
		this.slashComboIndex = (this.slashComboIndex + 1) % comboRolls.length;

		sl.addFreshEntity(SakuraSlashVfxEntity.create(
			sl,
			this.position().add(0.0, 1.85, 0.0),
			SakuraSlashVfxEntity.VARIANT_SWEEP_ARC,
			this.getYRot(),
			0.0f,
			rollDeg,
			4.4f,
			8,
			0
		));

		// Trigonometric 10-point arc launching cherry blossom petals tangentially along the cutting path + 5 bright sparks!
		float baseYawRad = this.getYRot() * Mth.DEG_TO_RAD;
		float rollRad = rollDeg * Mth.DEG_TO_RAD;
		for (int i = 0; i < 10; i++) {
			float f = (i / 9.0f) - 0.5f;
			float a = baseYawRad + f * (150.0f * Mth.DEG_TO_RAD);
			double r = 3.85;
			double px = this.getX() - Math.sin(a) * r;
			double py = this.getY() + 1.85 + Math.sin(f * 2.2) * Math.sin(rollRad) * 1.15;
			double pz = this.getZ() + Math.cos(a) * r;
			sl.sendParticles(ParticleTypes.CHERRY_LEAVES, px, py, pz, 2, 0.14, 0.12, 0.14, 0.11);
			if (i % 2 == 0) {
				sl.sendParticles(SAKURA_CORE_DUST, px, py, pz, 1, 0.08, 0.08, 0.08, 0.02);
				sl.sendParticles(ParticleTypes.END_ROD, px, py, pz, 1, 0.06, 0.06, 0.06, 0.04);
			}
		}
	}

	// =========================================================================
	// SKILL 2: TẬT PHONG CƯ HỢP TRẢM (IAIJUTSU CHARGE -> DASH -> JUDGEMENT CUT)
	// =========================================================================
	private void spawnIaijutsuChargeSpiral(ServerLevel sl, int tick) {
		float bodyYawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		double hx = this.getX() + Math.cos(bodyYawRad) * 0.90;
		double hy = this.getY() + 1.65;
		double hz = this.getZ() + Math.sin(bodyYawRad) * 0.90;
		double progress = tick / (double) IAIJUTSU_CHARGE_TICKS;
		double radius = 2.2 * (1.0 - progress * 0.80);
		for (int arm = 0; arm < 2; arm++) {
			double a = tick * 0.85 + arm * Math.PI;
			double px = hx + Math.cos(a) * radius;
			double py = hy + (0.5 - progress) * 0.9 * (arm == 0 ? 1.0 : -1.0);
			double pz = hz + Math.sin(a) * radius;
			sl.sendParticles(arm == 0 ? SAKURA_PINK_DUST : CRIMSON_ENERGY_DUST, px, py, pz, 1, 0.0, 0.0, 0.0, 0.0);
		}
	}

	private void spawnIaijutsuTelegraphLine(ServerLevel sl) {
		// Razor-straight 11-block crimson -> sakura-white ground aiming beam (zero messy scatter!)
		int pts = 22;
		for (int step = 1; step <= pts; step++) {
			double d = (step / (double) pts) * 11.0;
			double px = this.getX() + this.iaiDashDir.x * d;
			double pz = this.getZ() + this.iaiDashDir.z * d;
			if (this.hasArena) {
				if (px < this.arenaMin.getX() + 1.5 || px > this.arenaMax.getX() - 0.5
					|| pz < this.arenaMin.getZ() + 1.5 || pz > this.arenaMax.getZ() - 0.5) {
					break;
				}
			}
			DustParticleOptions dust = (step > 14) ? SAKURA_CORE_DUST : (step % 2 == 0 ? SAKURA_PINK_DUST : CRIMSON_ENERGY_DUST);
			sl.sendParticles(dust, px, this.getY() + 0.14, pz, 1, 0.01, 0.01, 0.01, 0.0);
		}
	}

	private void executeIaijutsuDashStep(ServerLevel sl, double stepDist) {
		Vec3 cur = this.position();
		Vec3 desired = cur.add(this.iaiDashDir.scale(stepDist));

		if (this.hasArena) {
			desired = new Vec3(
				Mth.clamp(desired.x, this.arenaMin.getX() + 2.2, this.arenaMax.getX() - 1.2),
				desired.y,
				Mth.clamp(desired.z, this.arenaMin.getZ() + 2.2, this.arenaMax.getZ() - 1.2)
			);
		}

		// Clip against solid blocks at torso & chest height so dash stops cleanly in front of pillars/walls!
		Vec3 rayFrom = cur.add(0.0, 1.2, 0.0);
		Vec3 rayTo = desired.add(0.0, 1.2, 0.0);
		BlockHitResult hit = sl.clip(new ClipContext(rayFrom, rayTo, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		Vec3 dest = desired;
		if (hit.getType() != HitResult.Type.MISS) {
			Vec3 backed = hit.getLocation().subtract(this.iaiDashDir.scale(1.15));
			dest = new Vec3(backed.x, cur.y, backed.z);
		}

		// Confirm solid footing so Shogun never dashes off ledges into void
		BlockPos feetPos = BlockPos.containing(dest.x, dest.y, dest.z);
		if (!sl.getBlockState(feetPos.below()).blocksMotion() && !sl.getBlockState(feetPos.below(2)).blocksMotion()) {
			dest = cur;
		}

		// Hypersonic dash afterimage: 1 crisp horizontal slash streak every ~1.5b + swirling backward petal slipstream!
		double moved = cur.distanceTo(dest);
		int streakCount = Math.max(1, (int) Math.round(moved / 1.5));
		for (int s = 1; s <= streakCount; s++) {
			Vec3 sample = cur.lerp(dest, s / (double) (streakCount + 1));
			sl.addFreshEntity(SakuraSlashVfxEntity.create(
				sl,
				sample.add(0.0, 1.55, 0.0),
				SakuraSlashVfxEntity.VARIANT_SWEEP_ARC,
				this.lockedIaiYawDeg,
				0.0f,
				(s % 2 == 0 ? 12.0f : -12.0f),
				2.05f,
				5,
				0
			));
		}
		for (int s = 0; s <= 3; s++) {
			Vec3 sample = cur.lerp(dest, s * 0.33);
			sl.sendParticles(ParticleTypes.CHERRY_LEAVES, sample.x, sample.y + 1.65, sample.z, 5, 0.35, 0.65, 0.35, 0.14);
			sl.sendParticles(SAKURA_CORE_DUST, sample.x, sample.y + 1.55, sample.z, 2, 0.18, 0.25, 0.18, 0.02);
		}

		this.teleportTo(dest.x, dest.y, dest.z);
		this.setDeltaMovement(Vec3.ZERO);
	}

	private void spawnIaijutsuSeamPreview(ServerLevel sl) {
		double dist = this.iaiDashStart.distanceTo(this.iaiDashEnd);
		int pts = Math.max(6, (int) (dist * 1.4));
		for (int i = 0; i <= pts; i++) {
			Vec3 p = this.iaiDashStart.lerp(this.iaiDashEnd, (double) i / pts);
			sl.sendParticles(SAKURA_CORE_DUST, p.x, p.y + 1.50, p.z, 1, 0.03, 0.03, 0.03, 0.0);
		}
	}

	private void executeIaijutsuAfterimageSlash(ServerLevel sl) {
		Vec3 segStart = this.iaiDashStart;
		Vec3 segEnd = this.iaiDashEnd;
		Vec3 seg = segEnd.subtract(segStart);
		double segLen = seg.length();

		// Cascading Judgement Cut chain: 6 staggered 3D CROSS_SLASH spatial tears detonating across 4 ticks!
		int cutCount = 6;
		int[] delays = {0, 1, 1, 2, 3, 4};
		for (int i = 0; i < cutCount; i++) {
			double frac = (i + 0.5) / (double) cutCount;
			Vec3 p = segStart.lerp(segEnd, frac).add(0.0, 1.45 + (i % 2 == 0 ? 0.25 : -0.15), 0.0);
			float yaw = this.lockedIaiYawDeg + (i % 2 == 0 ? 22.0f : -26.0f);
			float pitch = (this.random.nextFloat() - 0.5f) * 32.0f;
			float roll = (i * 37.0f) % 90.0f - 45.0f;
			sl.addFreshEntity(SakuraSlashVfxEntity.create(
				sl, p, SakuraSlashVfxEntity.VARIANT_CROSS_SLASH, yaw, pitch, roll, 2.55f, 8, delays[i]
			));
			sl.sendParticles(ParticleTypes.CHERRY_LEAVES, p.x, p.y, p.z, 6, 0.45, 0.50, 0.45, 0.14);
			sl.sendParticles(SAKURA_CORE_DUST, p.x, p.y, p.z, 3, 0.16, 0.22, 0.16, 0.04);
		}

		// Spatial-shatter layered Judgement Cut soundscape!
		sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, this.getSoundSource(), 1.45f, 1.30f);
		sl.playSound(null, this.blockPosition(), SoundEvents.GLASS_BREAK, this.getSoundSource(), 0.72f, 1.60f);
		sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, this.getSoundSource(), 1.25f, 1.35f);

		// Damage + brief shield disable to any enemy remaining within 2.3 blocks of the afterimage slash line!
		AABB searchBox = new AABB(segStart, segEnd).inflate(2.8, 2.5, 2.8);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, searchBox, e ->
			e != this && e.isAlive() && !e.isSpectator() && !(e instanceof CherryShogunEntity)
		);

		double segLenSq = seg.x * seg.x + seg.z * seg.z;
		for (LivingEntity victim : victims) {
			if (Math.abs(victim.getY() - segStart.y) > 2.8) {
				continue;
			}
			double vx = victim.getX() - segStart.x;
			double vz = victim.getZ() - segStart.z;
			double t = segLenSq > 1e-4 ? Mth.clamp((vx * seg.x + vz * seg.z) / segLenSq, 0.0, 1.0) : 0.0;
			double cx = segStart.x + seg.x * t;
			double cz = segStart.z + seg.z * t;
			double distToLine = Math.hypot(victim.getX() - cx, victim.getZ() - cz);
			if (distToLine <= 2.35) {
				// Piercing Iaijutsu draw briefly disables raised shields & applies durability wear
				if (victim instanceof Player player && player.isBlocking()) {
					ItemStack shield = player.getUseItem();
					if (!shield.isEmpty()) {
						EquipmentSlot slot = (player.getUsedItemHand() == InteractionHand.MAIN_HAND)
							? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
						shield.hurtAndBreak(6, player, slot);
						player.getCooldowns().addCooldown(shield.getItem(), 40);
						player.stopUsingItem();
						sl.broadcastEntityEvent(player, (byte) 30);
						sl.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BREAK, this.getSoundSource(), 1.15f, 1.05f);
					}
				}
				if (victim.hurt(this.damageSources().mobAttack(this), 22.0f)) {
					Vec3 push = new Vec3(this.iaiDashDir.x * 0.55, 0.28, this.iaiDashDir.z * 0.55);
					victim.setDeltaMovement(victim.getDeltaMovement().add(push));
					victim.hurtMarked = true;
				}
			}
		}
	}

	// =========================================================================
	// SKILL 3: BÁN NGUYỆT ANH ĐÀO TRẢM (3-WAVE HORIZONTAL CRESCENT FAN)
	// =========================================================================
	private void executeCrescentWaveFan(ServerLevel sl, @Nullable LivingEntity target) {
		Vec3 origin = this.position().add(0.0, 1.85, 0.0);
		Vec3 baseDir;
		if (target != null && target.isAlive()) {
			Vec3 targetCenter = target.position().add(0.0, target.getBbHeight() * 0.52, 0.0);
			baseDir = targetCenter.subtract(origin);
			// Keep horizontal fan mostly level so side crescents glide cleanly over arena floor
			baseDir = new Vec3(baseDir.x, Mth.clamp(baseDir.y, -0.25, 0.35), baseDir.z).normalize();
		} else {
			baseDir = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
		}

		float[] yawOffsetsDeg = {0.0f, -16.0f, 16.0f};
		float[] rollTiltsDeg  = {0.0f, 22.0f, -22.0f};

		for (int i = 0; i < yawOffsetsDeg.length; i++) {
			float yawRad = yawOffsetsDeg[i] * Mth.DEG_TO_RAD;
			float c = Mth.cos(yawRad);
			float s = Mth.sin(yawRad);
			Vec3 dir = new Vec3(
				baseDir.x * c - baseDir.z * s,
				baseDir.y,
				baseDir.x * s + baseDir.z * c
			).normalize();

			Vec3 spawnPos = origin.add(dir.scale(1.65));
			SakuraSlashProjectileEntity wave = new SakuraSlashProjectileEntity(
				sl,
				this,
				spawnPos,
				dir,
				rollTiltsDeg[i],
				15.0f
			);
			sl.addFreshEntity(wave);
		}

		// Launch 3D horizontal SWEEP_ARC ribbon framing the 3-crescent volley!
		sl.addFreshEntity(SakuraSlashVfxEntity.create(
			sl, origin, SakuraSlashVfxEntity.VARIANT_SWEEP_ARC, this.getYRot(), 0.0f, 0.0f, 4.1f, 7, 0
		));

		sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.50f, 1.15f);
		sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.20f, 1.45f);
		sl.sendParticles(ParticleTypes.CHERRY_LEAVES, origin.x, origin.y, origin.z, 16, 1.0, 0.4, 1.0, 0.14);
		sl.sendParticles(SAKURA_CORE_DUST, origin.x, origin.y, origin.z, 8, 0.7, 0.25, 0.7, 0.05);
	}

	// =========================================================================
	// SKILL 4: LĨNH VỰC VẠN HOA TRẢM (3-BEAT SAKURA DOMAIN + TELEGRAPHED STRIKES)
	// =========================================================================
	private void tickBlossomDomain(ServerLevel sl, @Nullable LivingEntity target, int tick) {
		if (tick == 1) {
			sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.5f, 0.85f);
			sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_ACTIVATE, this.getSoundSource(), 1.15f, 1.35f);
		}

		// Beat 1 (ticks 1..18): Overhead Odachi charge -> Plunge into floor at tick 18!
		if (tick < DOMAIN_PLUNGE_TICK) {
			if (tick % 2 == 0) {
				double chargeR = 1.5 + (tick / (double) DOMAIN_PLUNGE_TICK) * DOMAIN_RADIUS;
				spawnDomainPerimeterRing(sl, chargeR, tick * 0.25, 18);
			}
			return;
		}

		if (tick == DOMAIN_PLUNGE_TICK) {
			// Beat 1 Plunge Impact: steel plunge into floor -> erupting floor dust + swirling cherry blossom gale + vertical sword aura!
			sl.playSound(null, this.blockPosition(), SoundEvents.BELL_RESONATE, this.getSoundSource(), 1.65f, 0.70f);
			sl.playSound(null, this.blockPosition(), SoundEvents.ANVIL_LAND, this.getSoundSource(), 1.15f, 0.85f);

			Vec3 bladeFloor = this.position().add(Vec3.directionFromRotation(0.0f, this.getYRot()).scale(1.15));
			BlockState floorSt = sl.getBlockState(BlockPos.containing(bladeFloor.x, bladeFloor.y - 0.5, bladeFloor.z));
			if (floorSt.isAir()) floorSt = Blocks.STONE_BRICKS.defaultBlockState();
			sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, floorSt), bladeFloor.x, bladeFloor.y + 0.25, bladeFloor.z, 26, 1.2, 0.35, 1.2, 0.20);
			sl.sendParticles(ParticleTypes.CRIT, bladeFloor.x, bladeFloor.y + 0.6, bladeFloor.z, 16, 0.9, 0.4, 0.9, 0.24);
			sl.sendParticles(ParticleTypes.CHERRY_LEAVES, this.getX(), this.getY() + 0.85, this.getZ(), 46, 3.8, 0.65, 3.8, 0.16);
			sl.addFreshEntity(SakuraSlashVfxEntity.create(
				sl, bladeFloor, SakuraSlashVfxEntity.VARIANT_LIGHT_PILLAR, this.getYRot(), 0.0f, 0.0f, 0.75f, 14, 0
			));
			applyDomainSlownessAndPull(sl, true);
		}

		// Continuous parametric cylindrical sakura petal helix along 9.5b outer rim (clean visibility!) during Beat 2
		if (tick > DOMAIN_PLUNGE_TICK && tick < DOMAIN_FINALE_TICK) {
			if (tick % 2 == 0) {
				spawnDomainPerimeterRing(sl, DOMAIN_RADIUS, tick * 0.22, 12);
			}
			if (tick % 5 == 0) {
				applyDomainSlownessAndPull(sl, false);
			}

			// 3 expanding circular slash waves at ticks 24, 36, 48
			if (tick == 24 || tick == 36 || tick == 48) {
				executeDomainCircularSlashWave(sl, tick == 24 ? 1 : (tick == 36 ? 2 : 3));
			}

			// 5 targeted telegraphed Phantom Blade strikes inside 9.0b (10t warning ring -> falling Phantom Blade!)
			if (tick == 19 || tick == 25 || tick == 31 || tick == 37 || tick == 43) {
				spawnTelegraphedBlossomStrikeZone(sl, target);
			}
		}

		// Beat 3 (tick 56): rip Odachi upward in a 360° dual SWEEP_ARC + 9.5b gold-pink SHOCKWAVE_RING + rising petal shower!
		if (tick == DOMAIN_FINALE_TICK) {
			executeDomainFinaleExplosion(sl);
		}
	}

	private void spawnDomainPerimeterRing(ServerLevel sl, double radius, double phaseRad, int count) {
		// Natural swirling cherry blossom petal gusts drifting organically across the arena floor (no flat magic ring!)
		for (int i = 0; i < count; i++) {
			double a = phaseRad + (Math.PI * 2.0 * i) / count + (this.random.nextDouble() - 0.5) * 0.35;
			double r = radius * (0.45 + this.random.nextDouble() * 0.55);
			double px = this.getX() + Math.cos(a) * r;
			double pz = this.getZ() + Math.sin(a) * r;
			double py = this.getY() + 0.30 + this.random.nextDouble() * 2.4;
			sl.sendParticles(ParticleTypes.CHERRY_LEAVES, px, py, pz, 2, 0.35, 0.25, 0.35, 0.08);
		}
	}

	private void applyDomainSlownessAndPull(ServerLevel sl, boolean applyInitialSlowness) {
		AABB box = this.getBoundingBox().inflate(DOMAIN_RADIUS, 3.5, DOMAIN_RADIUS);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			e != this && e.isAlive() && !e.isSpectator() && !(e instanceof CherryShogunEntity)
		);
		for (LivingEntity victim : victims) {
			Vec3 toCenter = this.position().subtract(victim.position());
			Vec3 flat = new Vec3(toCenter.x, 0.0, toCenter.z);
			double dist = flat.length();
			if (dist > DOMAIN_RADIUS) {
				continue;
			}
			if (applyInitialSlowness) {
				victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
			}
			// Gentle inward sakura wind tug (only beyond 2.6b so player never clips inside boss hitbox)
			if (dist > 2.6) {
				Vec3 pull = flat.normalize().scale(0.14);
				victim.setDeltaMovement(victim.getDeltaMovement().add(pull.x, 0.0, pull.z));
				victim.hurtMarked = true;
			}
		}
	}

	private void executeDomainCircularSlashWave(ServerLevel sl, int waveIndex) {
		double minR = (waveIndex == 1) ? 1.5 : (waveIndex == 2 ? 3.5 : 5.5);
		double maxR = (waveIndex == 1) ? 5.2 : (waveIndex == 2 ? 7.6 : DOMAIN_RADIUS);
		double visR = (minR + maxR) * 0.5;

		// 2 opposing orbital 3D SWEEP_ARC sword blades + swirling cherry blossom wind & steel sparks (zero floor magic ring!)
		float spinYaw = this.getYRot() + waveIndex * 55.0f;
		sl.addFreshEntity(SakuraSlashVfxEntity.create(
			sl, this.position().add(0.0, 1.35, 0.0), SakuraSlashVfxEntity.VARIANT_SWEEP_ARC, spinYaw, 0.0f, 10.0f, (float) visR, 8, 0
		));
		sl.addFreshEntity(SakuraSlashVfxEntity.create(
			sl, this.position().add(0.0, 1.55, 0.0), SakuraSlashVfxEntity.VARIANT_SWEEP_ARC, spinYaw + 180.0f, 0.0f, -10.0f, (float) visR, 8, 0
		));

		for (int i = 0; i < 18; i++) {
			double a = (Math.PI * 2.0 * i) / 18.0;
			double px = this.getX() + Math.cos(a) * visR;
			double pz = this.getZ() + Math.sin(a) * visR;
			sl.sendParticles(ParticleTypes.CHERRY_LEAVES, px, this.getY() + 1.15, pz, 3, 0.35, 0.25, 0.35, 0.14);
			if (i % 3 == 0) {
				sl.sendParticles(ParticleTypes.CRIT, px, this.getY() + 1.25, pz, 2, 0.25, 0.20, 0.25, 0.18);
			}
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.45f, 1.05f + waveIndex * 0.12f);
		sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.05f, 1.35f + waveIndex * 0.10f);

		AABB box = this.getBoundingBox().inflate(DOMAIN_RADIUS + 0.5, 3.0, DOMAIN_RADIUS + 0.5);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			e != this && e.isAlive() && !e.isSpectator() && !(e instanceof CherryShogunEntity)
		);
		for (LivingEntity victim : victims) {
			if (Math.abs(victim.getY() - this.getY()) > 2.8) {
				continue;
			}
			double dist = Math.hypot(victim.getX() - this.getX(), victim.getZ() - this.getZ());
			if (dist >= minR - 0.6 && dist <= maxR + 0.4) {
				victim.hurt(this.damageSources().mobAttack(this), 12.0f);
			}
		}
	}

	private void spawnTelegraphedBlossomStrikeZone(ServerLevel sl, @Nullable LivingEntity target) {
		double cx;
		double cz;
		// Bias half of strike zones near target's position (with scatter) and half across the 9.0b sakura ring
		if (target != null && target.isAlive() && this.distanceToSqr(target) <= DOMAIN_RADIUS * DOMAIN_RADIUS
			&& this.random.nextFloat() < 0.60f) {
			cx = target.getX() + (this.random.nextDouble() - 0.5) * 3.4;
			cz = target.getZ() + (this.random.nextDouble() - 0.5) * 3.4;
		} else {
			double a = this.random.nextDouble() * Math.PI * 2.0;
			double r = 2.4 + this.random.nextDouble() * 6.4;
			cx = this.getX() + Math.cos(a) * r;
			cz = this.getZ() + Math.sin(a) * r;
		}
		if (this.hasArena) {
			cx = Mth.clamp(cx, this.arenaMin.getX() + 2.0, this.arenaMax.getX() - 1.0);
			cz = Mth.clamp(cz, this.arenaMin.getZ() + 2.0, this.arenaMax.getZ() - 1.0);
		}
		Vec3 zonePos = new Vec3(cx, this.getY(), cz);
		this.activeStrikeZones.add(new BlossomStrikeZone(zonePos, 10));
		// Physical telegraph: swirling petals + floor dust rising at strike point (zero magic floor circle!)
		BlockState below = sl.getBlockState(BlockPos.containing(cx, this.getY() - 0.5, cz));
		if (below.isAir()) below = Blocks.STONE_BRICKS.defaultBlockState();
		sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, below), cx, this.getY() + 0.15, cz, 8, 0.65, 0.12, 0.65, 0.08);
		sl.sendParticles(ParticleTypes.CHERRY_LEAVES, cx, this.getY() + 0.55, cz, 10, 0.65, 0.35, 0.65, 0.09);
		sl.playSound(null, BlockPos.containing(cx, this.getY(), cz), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 0.95f, 1.75f);
	}

	private void tickBlossomStrikeZones(ServerLevel sl) {
		Iterator<BlossomStrikeZone> it = this.activeStrikeZones.iterator();
		while (it.hasNext()) {
			BlossomStrikeZone zone = it.next();
			zone.ticksLeft--;

			if (zone.ticksLeft > 0) {
				// Natural rising dust + falling petals telegraphing the imminent sword drop
				if (zone.ticksLeft % 2 == 0) {
					BlockState below = sl.getBlockState(BlockPos.containing(zone.center.x, zone.center.y - 0.5, zone.center.z));
					if (below.isAir()) below = Blocks.STONE_BRICKS.defaultBlockState();
					sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, below), zone.center.x, zone.center.y + 0.16, zone.center.z, 5, 0.55, 0.14, 0.55, 0.06);
					sl.sendParticles(ParticleTypes.CHERRY_LEAVES, zone.center.x, zone.center.y + 0.65, zone.center.z, 6, 0.55, 0.40, 0.55, 0.08);
				}
			} else {
				// Detonate: 3D PHANTOM_BLADE plunging from +6.0b + CROSS_SLASH + physical debris & petal gust!
				it.remove();
				double cx = zone.center.x;
				double cy = zone.center.y;
				double cz = zone.center.z;
				Vec3 impactPos = new Vec3(cx, cy, cz);

				sl.addFreshEntity(SakuraSlashVfxEntity.create(
					sl, impactPos, SakuraSlashVfxEntity.VARIANT_PHANTOM_BLADE, this.random.nextFloat() * 360.0f, 0.0f, 0.0f, 3.6f, 10, 0
				));
				sl.addFreshEntity(SakuraSlashVfxEntity.create(
					sl, impactPos.add(0.0, 1.35, 0.0), SakuraSlashVfxEntity.VARIANT_CROSS_SLASH, this.random.nextFloat() * 360.0f, 0.0f, 15.0f, 2.2f, 8, 1
				));

				BlockState below = sl.getBlockState(BlockPos.containing(cx, cy - 0.5, cz));
				if (below.isAir()) below = Blocks.STONE_BRICKS.defaultBlockState();
				sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, below), cx, cy + 0.25, cz, 16, 0.85, 0.35, 0.85, 0.18);
				sl.sendParticles(ParticleTypes.CRIT, cx, cy + 0.85, cz, 10, 0.65, 0.45, 0.65, 0.20);
				sl.sendParticles(ParticleTypes.CHERRY_LEAVES, cx, cy + 1.1, cz, 16, 0.75, 0.85, 0.75, 0.16);
				sl.playSound(null, BlockPos.containing(cx, cy, cz), SoundEvents.TRIDENT_HIT_GROUND, this.getSoundSource(), 1.35f, 1.30f);
				sl.playSound(null, BlockPos.containing(cx, cy, cz), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.05f, 1.45f);

				AABB hitBox = new AABB(cx - 2.35, cy - 0.5, cz - 2.35, cx + 2.35, cy + 3.4, cz + 2.35);
				List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, hitBox, e ->
					e != this && e.isAlive() && !e.isSpectator() && !(e instanceof CherryShogunEntity)
				);
				for (LivingEntity victim : victims) {
					double dist = Math.hypot(victim.getX() - cx, victim.getZ() - cz);
					if (dist <= 2.4) {
						if (victim.hurt(this.damageSources().mobAttack(this), 16.0f)) {
							victim.setDeltaMovement(victim.getDeltaMovement().add(0.0, 0.30, 0.0));
							victim.hurtMarked = true;
						}
					}
				}
			}
		}
	}

	private void executeDomainFinaleExplosion(ServerLevel sl) {
		double radius = 5.0;
		AABB box = this.getBoundingBox().inflate(radius, 3.2, radius);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			e != this && e.isAlive() && !e.isSpectator() && !(e instanceof CherryShogunEntity)
		);

		for (LivingEntity victim : victims) {
			Vec3 away = victim.position().subtract(this.position());
			Vec3 flat = new Vec3(away.x, 0.0, away.z);
			double dist = flat.length();
			if (dist <= radius + 0.5) {
				if (victim.hurt(this.damageSources().mobAttack(this), 18.0f)) {
					Vec3 dir = dist > 1e-4 ? flat.normalize() : Vec3.directionFromRotation(0.0f, this.getYRot());
					victim.setDeltaMovement(victim.getDeltaMovement().add(dir.x * 0.85, 0.45, dir.z * 0.85));
					victim.hurtMarked = true;
				}
			}
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 1.20f, 1.20f);
		sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.55f, 0.88f);
		sl.playSound(null, this.blockPosition(), SoundEvents.BELL_RESONATE, this.getSoundSource(), 1.35f, 0.95f);

		// Beat 3 Finale: 2 joined SWEEP_ARC closing a full 360° sword cleave + rising cherry blossom wind & steel sparks!
		sl.addFreshEntity(SakuraSlashVfxEntity.create(
			sl, this.position().add(0.0, 1.75, 0.0), SakuraSlashVfxEntity.VARIANT_SWEEP_ARC, this.getYRot(), 0.0f, 0.0f, 5.6f, 9, 0
		));
		sl.addFreshEntity(SakuraSlashVfxEntity.create(
			sl, this.position().add(0.0, 1.75, 0.0), SakuraSlashVfxEntity.VARIANT_SWEEP_ARC, this.getYRot() + 180.0f, 0.0f, 0.0f, 5.6f, 9, 0
		));
		BlockState floorSt = sl.getBlockState(this.blockPosition().below());
		if (floorSt.isAir()) floorSt = Blocks.STONE_BRICKS.defaultBlockState();
		sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, floorSt), this.getX(), this.getY() + 0.35, this.getZ(), 28, 2.4, 0.45, 2.4, 0.22);
		sl.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY() + 1.5, this.getZ(), 24, 2.2, 0.6, 2.2, 0.28);

		// High fountain of cherry blossom leaves drifting gently back down across the entire 9.5b arena!
		for (int i = 0; i < 28; i++) {
			double a = (Math.PI * 2.0 * i) / 28.0;
			double r = 2.0 + (i % 4) * 2.1;
			double px = this.getX() + Math.cos(a) * r;
			double pz = this.getZ() + Math.sin(a) * r;
			sl.sendParticles(ParticleTypes.CHERRY_LEAVES, px, this.getY() + 3.2 + (i % 3) * 0.9, pz, 4, 0.55, 0.65, 0.55, 0.06);
			if (i % 3 == 0) {
				sl.sendParticles(GOLD_GLINT_DUST, px, this.getY() + 1.8, pz, 2, 0.25, 0.35, 0.25, 0.04);
			}
		}
	}

	// =========================================================================
	// SKILL 5: CƯ HỢP LONG NGÂM TRẢM (SHEATHE -> CHARGE QI -> 3D SPIRIT DRAGON)
	// =========================================================================
	private void tickDragonIaijutsu(ServerLevel sl, @Nullable LivingEntity target, int tick) {
		if (tick < DRAGON_DRAW_FIRE_TICK) {
			this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);
		}

		// Continuously face & track target up to tick 30; freeze direction ticks 31..34 so players can dodge!
		if (tick <= DRAGON_AIM_LOCK_TICK && target != null && target.isAlive()) {
			faceTargetYaw(target);
			Vec3 origin = this.position().add(0.0, 1.85, 0.0);
			Vec3 targetCenter = target.position().add(0.0, target.getBbHeight() * 0.52, 0.0);
			Vec3 d = targetCenter.subtract(origin);
			if (d.lengthSqr() > 1.0E-5) {
				this.dragonAimDir = d.normalize();
			}
		}

		float bodyYawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		double hiltX = this.getX() + Math.cos(bodyYawRad) * 1.05;
		double hiltY = this.getY() + 1.65;
		double hiltZ = this.getZ() + Math.sin(bodyYawRad) * 1.05;

		// Beat 1 (ticks 1..14): Chiburi flourish & crisp lock into left-hip scabbard at tick 10!
		if (tick == 4) {
			sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 0.85f, 1.50f);
		}
		if (tick == DRAGON_SHEATHE_TICK) {
			sl.playSound(null, this.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(), this.getSoundSource(), 1.35f, 1.50f);
			sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.15f, 1.40f);
			sl.sendParticles(GOLD_GLINT_DUST, hiltX, hiltY, hiltZ, 8, 0.12, 0.12, 0.12, 0.02);
			sl.sendParticles(ParticleTypes.END_ROD, hiltX, hiltY, hiltZ, 5, 0.08, 0.08, 0.08, 0.04);
		}

		// Beat 2 (ticks 14..33): Deep wide crouch gathering spiraling dragon qi into the scabbard mouth!
		if (tick >= 14 && tick < DRAGON_DRAW_FIRE_TICK) {
			double prog = (tick - 14.0) / 20.0;
			double spiralR = 2.8 * (1.0 - prog * 0.78);
			for (int arm = 0; arm < 3; arm++) {
				double a = tick * 0.72 + arm * (Math.PI * 2.0 / 3.0);
				double px = hiltX + Math.cos(a) * spiralR;
				double py = hiltY + Math.sin(a * 1.4) * 0.75 * (1.0 - prog * 0.65);
				double pz = hiltZ + Math.sin(a) * spiralR;
				DustParticleOptions dust = (arm == 0) ? SAKURA_PINK_DUST : (arm == 1 ? CRIMSON_ENERGY_DUST : GOLD_GLINT_DUST);
				sl.sendParticles(dust, px, py, pz, 1, 0.0, 0.0, 0.0, 0.0);
			}
			if (tick == 15 || tick == 24) {
				sl.sendParticles(ParticleTypes.CHERRY_LEAVES, this.getX(), this.getY() + 0.65, this.getZ(), 18, 1.8, 0.45, 1.8, 0.14);
				sl.sendParticles(ParticleTypes.CRIT, hiltX, hiltY, hiltZ, 6, 0.35, 0.25, 0.35, 0.15);
			}
			if (tick == DRAGON_ROAR_TICK) {
				// Resonant temple dragon growl warning!
				sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, this.getSoundSource(), 0.90f, 1.25f);
				sl.playSound(null, this.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_2.value(), this.getSoundSource(), 1.05f, 1.40f);
			}
			if (tick == DRAGON_AIM_LOCK_TICK) {
				// Sharp cross-spark flash directly on the tsuba 4 ticks before unsheathe!
				sl.addFreshEntity(SakuraSlashVfxEntity.create(
					sl, new Vec3(hiltX, hiltY, hiltZ), SakuraSlashVfxEntity.VARIANT_CROSS_SLASH, this.getYRot(), 0.0f, 0.0f, 1.55f, 5, 0
				));
				sl.sendParticles(GOLD_GLINT_DUST, hiltX, hiltY, hiltZ, 10, 0.14, 0.14, 0.14, 0.04);
				sl.sendParticles(ParticleTypes.END_ROD, hiltX, hiltY, hiltZ, 6, 0.10, 0.10, 0.10, 0.06);
				sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, this.getSoundSource(), 1.30f, 1.85f);
			}
		}

		// Beat 3 (tick 34): Explosive horizontal draw slash unleashing the 3D Sakura Spirit Dragon Head!
		if (tick == DRAGON_DRAW_FIRE_TICK) {
			Vec3 aim = this.dragonAimDir.lengthSqr() > 1.0E-5
				? this.dragonAimDir.normalize()
				: Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
			Vec3 spawnPos = this.position().add(0.0, 1.85, 0.0).add(aim.scale(1.45));

			SakuraDragonProjectileEntity dragon = new SakuraDragonProjectileEntity(sl, this, target, spawnPos, aim);
			sl.addFreshEntity(dragon);

			// Simultaneous explosive unsheathe VFX: 160° 4.8b SWEEP_ARC + forward petal gale & steel sparks!
			sl.addFreshEntity(SakuraSlashVfxEntity.create(
				sl, this.position().add(0.0, 1.85, 0.0), SakuraSlashVfxEntity.VARIANT_SWEEP_ARC, this.getYRot(), 0.0f, -8.0f, 4.8f, 9, 0
			));
			sl.sendParticles(ParticleTypes.CRIT, spawnPos.x, spawnPos.y, spawnPos.z, 18, 0.9, 0.5, 0.9, 0.25);
			for (int i = 0; i < 20; i++) {
				double spread = (this.random.nextDouble() - 0.5) * 1.4;
				Vec3 p = spawnPos.add(aim.scale(this.random.nextDouble() * 2.4)).add(spread, (this.random.nextDouble() - 0.5) * 0.9, spread);
				sl.sendParticles(ParticleTypes.CHERRY_LEAVES, p.x, p.y, p.z, 2, 0.25, 0.25, 0.25, 0.18);
			}

			// Subtle sword-qi recoil step back
			Vec3 horizAim = new Vec3(aim.x, 0.0, aim.z);
			if (horizAim.lengthSqr() > 1.0E-4) {
				Vec3 back = horizAim.normalize().scale(-0.42);
				this.setDeltaMovement(back.x, this.getDeltaMovement().y, back.z);
				this.hurtMarked = true;
			}

			// Layered Dragon Draw audio!
			sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, this.getSoundSource(), 1.60f, 0.85f);
			sl.playSound(null, this.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), this.getSoundSource(), 0.65f, 1.60f);
			sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, this.getSoundSource(), 1.25f, 1.30f);
		}
	}

	// =========================================================================
	// AI COMBAT GOAL (4-SKILL SWORDSMAN PRIORITY & GLOBAL LOCK)
	// =========================================================================
	private static final class CherryShogunCombatGoal extends Goal {
		private final CherryShogunEntity boss;
		private int repathTicks = 0;

		private CherryShogunCombatGoal(CherryShogunEntity boss) {
			this.boss = boss;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (this.boss.getSwordState() != SWORD_DRAWN) {
				return false;
			}
			LivingEntity target = this.boss.getTarget();
			return target != null && target.isAlive();
		}

		@Override
		public boolean canContinueToUse() {
			if (this.boss.getSwordState() != SWORD_DRAWN) {
				return false;
			}
			LivingEntity target = this.boss.getTarget();
			return target != null && target.isAlive();
		}

		@Override
		public void tick() {
			LivingEntity target = this.boss.getTarget();
			if (target == null || !target.isAlive()) {
				return;
			}

			if (this.boss.getActionState() != ACTION_NONE) {
				return;
			}

			this.boss.getLookControl().setLookAt(target, 35.0f, 25.0f);
			double distSq = this.boss.distanceToSqr(target);

			if (this.boss.globalSkillLockTicks <= 0) {
				// Priority 1: Lĩnh Vực Vạn Hoa Trảm (CD 360-440t; prioritized at <= 9.0b OR HP < 75%)
				boolean domainRange = distSq <= 9.0 * 9.0;
				boolean lowHpDomain = this.boss.getHealth() < this.boss.getMaxHealth() * 0.75f && distSq <= 13.0 * 13.0;
				if (this.boss.domainCooldown <= 0 && (domainRange || lowHpDomain)) {
					this.boss.domainCooldown = 360 + this.boss.random.nextInt(81);
					this.boss.startAction(ACTION_BLOSSOM_DOMAIN, "blossom_domain");
					return;
				}

				// Priority 2: Cư Hợp Long Ngâm Trảm — Sakura Dragon Iaijutsu (CD 320-400t; 6.0..22.0b with LoS)
				if (this.boss.dragonCooldown <= 0
					&& distSq >= 6.0 * 6.0 && distSq <= 22.0 * 22.0
					&& this.boss.hasLineOfSight(target)) {
					this.boss.dragonCooldown = 320 + this.boss.random.nextInt(81);
					this.boss.startAction(ACTION_DRAGON_IAIJUTSU, "dragon_iaijutsu");
					return;
				}

				// Priority 2: Tật Phong Cư Hợp Trảm — Iaijutsu Dash (CD 180-220t; 6.0..15.0b with LoS)
				if (this.boss.iaijutsuCooldown <= 0
					&& distSq >= 6.0 * 6.0 && distSq <= 15.0 * 15.0
					&& this.boss.hasLineOfSight(target)) {
					this.boss.iaijutsuCooldown = 180 + this.boss.random.nextInt(41);
					this.boss.startAction(ACTION_IAIJUTSU_CHARGE, "iaijutsu_charge");
					return;
				}

				// Priority 3: Bán Nguyệt Anh Đào Trảm — 3-wave Crescent Fan (CD 200-240t; 5.0..18.0b with LoS)
				if (this.boss.crescentCooldown <= 0
					&& distSq >= 5.0 * 5.0 && distSq <= 18.0 * 18.0
					&& this.boss.hasLineOfSight(target)) {
					this.boss.crescentCooldown = 200 + this.boss.random.nextInt(41);
					this.boss.startAction(ACTION_CRESCENT_WAVE, "crescent_wave");
					return;
				}

				// Priority 4: Thái Đao Trảm Anh Đào — Wide Odachi Melee Cleave (reach <= 4.5b)
				if (this.boss.slashCooldown <= 0 && distSq <= 4.5 * 4.5) {
					this.boss.slashCooldown = 24 + this.boss.random.nextInt(7);
					this.boss.startAction(ACTION_SLASH, "attack_slash");
					return;
				}
			}

			if (--this.repathTicks <= 0) {
				this.repathTicks = 7;
				this.boss.getNavigation().moveTo(target, 1.18);
			}
		}
	}

	// =========================================================================
	// SOUNDS & DAMAGE RULES
	// =========================================================================
	@Override
	public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.WITHER_SKELETON_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource damageSource) {
		return SoundEvents.IRON_GOLEM_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.WITHER_SKELETON_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 0.72f;
	}

	// =========================================================================
	// GECKOLIB 4 ANIMATION CONTROLLERS
	// =========================================================================
	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "move_controller", 3, state -> {
			if (this.isDeadOrDying()) {
				return state.setAndContinue(ANIM_DEATH);
			}
			int swordState = this.getSwordState();
			if (swordState == SWORD_DRAWING) {
				return state.setAndContinue(ANIM_DRAW_SWORD);
			}
			if (swordState == SWORD_SHEATHING) {
				return state.setAndContinue(ANIM_SHEATHE_SWORD);
			}
			if (swordState == SWORD_SHEATHED) {
				return state.setAndContinue(ANIM_IDLE_SHEATHED);
			}
			int action = this.getActionState();
			if (action != ACTION_NONE) {
				return PlayState.STOP;
			}
			if (state.isMoving()) {
				return state.setAndContinue(ANIM_WALK);
			}
			return state.setAndContinue(ANIM_IDLE);
		}));

		controllers.add(new AnimationController<>(this, "action_controller", 2, state -> PlayState.STOP)
			.triggerableAnim("attack_slash", ANIM_SLASH)
			.triggerableAnim("iaijutsu_charge", ANIM_IAIJUTSU_CHARGE)
			.triggerableAnim("iaijutsu_dash", ANIM_IAIJUTSU_DASH)
			.triggerableAnim("crescent_wave", ANIM_CRESCENT_WAVE)
			.triggerableAnim("blossom_domain", ANIM_BLOSSOM_DOMAIN)
			.triggerableAnim("dragon_iaijutsu", ANIM_DRAGON_IAIJUTSU));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}

	// =========================================================================
	// NBT PERSISTENCE
	// =========================================================================
	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putInt("SwordState", this.getSwordState());
		tag.putBoolean("HasArena", this.hasArena);
		if (this.hasArena) {
			tag.put("HomePos", NbtUtils.writeBlockPos(this.homePos));
			tag.put("ArenaMin", NbtUtils.writeBlockPos(this.arenaMin));
			tag.put("ArenaMax", NbtUtils.writeBlockPos(this.arenaMax));
			tag.put("RewardPos", NbtUtils.writeBlockPos(this.rewardPos));
			tag.putString("RewardFacing", this.rewardFacing.getName());
			tag.putBoolean("ArenaLocked", this.arenaLocked);
			tag.putBoolean("ArenaCleared", this.arenaCleared);
			tag.put("GateInner", writePosList(this.gateInnerBlocks));
			tag.put("GateOuter", writePosList(this.gateOuterBlocks));
			tag.put("ChestSeals", writePosList(this.chestSealBlocks));
		}
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		int savedSword = tag.contains("SwordState") ? tag.getInt("SwordState") : SWORD_SHEATHED;
		if (savedSword == SWORD_DRAWING) savedSword = SWORD_DRAWN;
		if (savedSword == SWORD_SHEATHING) savedSword = SWORD_SHEATHED;
		this.setSwordState(savedSword == SWORD_DRAWN ? SWORD_DRAWN : SWORD_SHEATHED);
		this.setStateTick(0);
		this.hasArena = tag.getBoolean("HasArena");
		if (this.hasArena) {
			this.homePos = NbtUtils.readBlockPos(tag, "HomePos").orElse(BlockPos.ZERO);
			this.arenaMin = NbtUtils.readBlockPos(tag, "ArenaMin").orElse(BlockPos.ZERO);
			this.arenaMax = NbtUtils.readBlockPos(tag, "ArenaMax").orElse(BlockPos.ZERO);
			this.rewardPos = NbtUtils.readBlockPos(tag, "RewardPos").orElse(BlockPos.ZERO);
			Direction parsedDir = Direction.byName(tag.getString("RewardFacing"));
			this.rewardFacing = (parsedDir != null && parsedDir.getAxis().isHorizontal()) ? parsedDir : Direction.NORTH;
			this.arenaLocked = tag.getBoolean("ArenaLocked");
			this.arenaCleared = tag.getBoolean("ArenaCleared");
			readPosList(tag, "GateInner", this.gateInnerBlocks);
			readPosList(tag, "GateOuter", this.gateOuterBlocks);
			readPosList(tag, "ChestSeals", this.chestSealBlocks);
		}
	}

	private static ListTag writePosList(List<BlockPos> positions) {
		ListTag list = new ListTag();
		for (BlockPos p : positions) {
			CompoundTag entry = new CompoundTag();
			entry.putInt("x", p.getX());
			entry.putInt("y", p.getY());
			entry.putInt("z", p.getZ());
			list.add(entry);
		}
		return list;
	}

	private static void readPosList(CompoundTag parent, String key, List<BlockPos> out) {
		out.clear();
		if (!parent.contains(key, Tag.TAG_LIST)) {
			return;
		}
		ListTag list = parent.getList(key, Tag.TAG_COMPOUND);
		for (int i = 0; i < list.size(); i++) {
			CompoundTag entry = list.getCompound(i);
			out.add(new BlockPos(entry.getInt("x"), entry.getInt("y"), entry.getInt("z")));
		}
	}
}


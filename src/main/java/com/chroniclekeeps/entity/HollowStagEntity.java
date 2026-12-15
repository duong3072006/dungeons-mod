package com.chroniclekeeps.entity;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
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
import java.util.List;

/**
 * Sovereign Boss of Cursed Manor ({@code chroniclekeeps:hollow_stag} — "Quái Thú Sừng Hươu Nguyền Rủa").
 *
 * <p>Hunched Wendigo stag beast armed with gnarled wood arms, triple hooked iron claws, open hollow ribcage
 * cradling a pulsing crimson cursed heart, and wide branching antlers suspending two glowing wrought-iron
 * crimson lanterns.</p>
 *
 * <ul>
 *   <li>Single-phase {@link net.minecraft.server.level.ServerBossEvent} ({@code RED}, {@code NOTCHED_10})
 *       inherited from {@link BaseDungeonBossEntity} with strict {@code 16b} enter / {@code 20b} exit + LoS/arena gate.</li>
 *   <li>Four-skill GeckoLib combat kit synchronized via {@link SynchedEntityData} with global skill lock:
 *       {@code attack_claw} (Wither I 2s), {@code lunge_pounce} (12t telegraph + shadow crimson leap),
 *       {@code howl_lantern_curse} (28b Blindness 5s + up to 5 flanking {@link HollowStagCloneEntity} shadow ambushes),
 *       and {@code siphon_channel} (12b 3D blood tether drain + Slowness III + pull, interruptible at {@code >= 18.0f}
 *       damage into 1.5s {@code stagger}).</li>
 *   <li>Client-side only ambient crimson embers ({@code #C41020}) and light smoke rising from both antler
 *       lanterns and the open chest heart cavity.</li>
 *   <li>Seals the 35-block Cursed Manor boss hall doorway + 6 flanking treasure chests on combat engagement,
 *       and shatters all seals + spawns the Sovereign Reward Chest on death.</li>
 * </ul>
 */
public class HollowStagEntity extends BaseDungeonBossEntity implements GeoEntity {
	public static final ResourceKey<LootTable> CURSED_MANOR_REWARD_LOOT = ResourceKey.create(
		Registries.LOOT_TABLE,
		ChronicleKeepsMod.id("chests/cursed_manor_reward")
	);

	// Synced action state (0=NONE, 1=CLAW, 2=LUNGE, 3=HOWL_CURSE, 4=SIPHON, 5=STAGGER)
	private static final EntityDataAccessor<Integer> DATA_ACTION_STATE =
		SynchedEntityData.defineId(HollowStagEntity.class, EntityDataSerializers.INT);

	public static final int ACTION_NONE       = 0;
	public static final int ACTION_CLAW       = 1;
	public static final int ACTION_LUNGE      = 2;
	public static final int ACTION_HOWL_CURSE = 3;
	public static final int ACTION_SIPHON     = 4;
	public static final int ACTION_STAGGER    = 5;

	// Skill timings & tuning constants
	private static final int CLAW_TICKS                = 22;  // 1.1s
	private static final int LUNGE_WINDUP_TICKS        = 12;  // 0.6s telegraph
	private static final int LUNGE_TICKS               = 28;  // 1.4s total
	private static final int HOWL_WINDUP_TICKS         = 20;  // 1.0s telegraph -> global blind + clone ambush
	private static final int HOWL_CURSE_TICKS          = 40;  // 2.0s total
	private static final int SIPHON_WINDUP_TICKS       = 20;  // 1.0s plant arms & heart convergence
	private static final int SIPHON_ACTIVE_TICKS       = 60;  // 3.0s blood tether drain
	private static final int SIPHON_TOTAL_TICKS        = SIPHON_WINDUP_TICKS + SIPHON_ACTIVE_TICKS; // 80 ticks (4.0s)
	private static final int STAGGER_TICKS             = 30;  // 1.5s interrupt stun
	private static final double HOWL_BLIND_RADIUS      = 28.0;
	private static final int MAX_ACTIVE_CLONES         = 5;
	private static final double SIPHON_RADIUS          = 12.0;
	private static final float SIPHON_TICK_DAMAGE      = 2.5f;
	private static final float SIPHON_HEAL_PER_HIT     = 4.0f;
	private static final float SIPHON_INTERRUPT_DAMAGE = 18.0f;

	// Muted dark twilight-violet & subtle cursed smoke mist (no loud glowing neon rings!)
	private static final DustParticleOptions CRIMSON_EMBER_DUST =
		new DustParticleOptions(new Vector3f(0.42f, 0.16f, 0.48f), 0.90f);
	private static final DustParticleOptions BRIGHT_CRIMSON_DUST =
		new DustParticleOptions(new Vector3f(0.54f, 0.18f, 0.58f), 1.00f);
	private static final DustParticleOptions SIPHON_BEAM_DUST =
		new DustParticleOptions(new Vector3f(0.68f, 0.14f, 0.28f), 1.00f);

	// GeckoLib 4 animations
	private static final RawAnimation ANIM_IDLE       = RawAnimation.begin().thenLoop("animation.hollow_stag.idle");
	private static final RawAnimation ANIM_WALK       = RawAnimation.begin().thenLoop("animation.hollow_stag.walk");
	private static final RawAnimation ANIM_CLAW       = RawAnimation.begin().thenPlay("animation.hollow_stag.attack_claw");
	private static final RawAnimation ANIM_LUNGE      = RawAnimation.begin().thenPlay("animation.hollow_stag.lunge_pounce");
	private static final RawAnimation ANIM_HOWL_CURSE = RawAnimation.begin().thenPlay("animation.hollow_stag.howl_lantern_curse");
	private static final RawAnimation ANIM_SIPHON     = RawAnimation.begin().thenLoop("animation.hollow_stag.siphon_channel");
	private static final RawAnimation ANIM_STAGGER    = RawAnimation.begin().thenPlayAndHold("animation.hollow_stag.stagger");
	private static final RawAnimation ANIM_DEATH      = RawAnimation.begin().thenPlayAndHold("animation.hollow_stag.death");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	// Combat cooldowns, global skill lock & live attack state
	private int actionTimer = 0;
	private int globalSkillLockTicks = 0;
	private int clawCooldown = 0;
	private int lungeCooldown = 80;
	private int howlCurseCooldown = 140;
	private int siphonCooldown = 180;
	private boolean lungeImpacted = false;
	private float channelDamageTaken = 0.0f;

	// Persistent Cursed Manor Boss Hall lock / vault state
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

	public HollowStagEntity(EntityType<? extends Monster> entityType, Level level) {
		super(
			entityType,
			level,
			Component.translatable("bossbar.chroniclekeeps.hollow_stag"),
			BossEvent.BossBarColor.RED,
			BossEvent.BossBarOverlay.NOTCHED_10,
			true
		);
		this.xpReward = 150;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 420.0)
			.add(Attributes.ATTACK_DAMAGE, 16.0)
			.add(Attributes.MOVEMENT_SPEED, 0.30)
			.add(Attributes.FOLLOW_RANGE, 32.0)
			.add(Attributes.ARMOR, 14.0)
			.add(Attributes.ARMOR_TOUGHNESS, 8.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.90)
			.add(Attributes.STEP_HEIGHT, 1.25);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ACTION_STATE, ACTION_NONE);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new HollowStagCombatGoal(this));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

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
	 * Configures the Cursed Manor boss chamber bounds, 35-block entrance doorway, 6 flanking chest seals,
	 * and central Sovereign Reward Chest anchor during worldgen placement.
	 */
	public void configureCursedManorArena(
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
	// AMBIENT CLIENT-ONLY CRIMSON EMBER & SMOKE PARTICLES (LANTERNS + HEART)
	// =========================================================================
	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide && this.isAlive()) {
			spawnAmbientLanternAndHeartParticles();
		}
	}

	private void spawnAmbientLanternAndHeartParticles() {
		int action = this.getActionState();
		boolean channeling = (action == ACTION_HOWL_CURSE || action == ACTION_SIPHON);
		boolean pouncing = (action == ACTION_LUNGE);
		boolean staggered = (action == ACTION_STAGGER);
		float bodyYawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		double fwdX = -Math.sin(bodyYawRad);
		double fwdZ = Math.cos(bodyYawRad);
		double rightX = Math.cos(bodyYawRad);
		double rightZ = Math.sin(bodyYawRad);

		// Antler cage lanterns at 2.0x scale (±1.98 blocks lateral, +3.65 blocks Y, +0.33 blocks forward — shoulder-aligned!)
		double lanternY = this.getY() + 3.65;
		double lanternForward = 0.33;
		double lanternSpread = 1.98;

		if (!staggered && (channeling || pouncing || this.tickCount % 3 == 0)) {
			for (int side = -1; side <= 1; side += 2) {
				double lx = this.getX() + fwdX * lanternForward + rightX * (side * lanternSpread) + (this.random.nextDouble() - 0.5) * 0.24;
				double lz = this.getZ() + fwdZ * lanternForward + rightZ * (side * lanternSpread) + (this.random.nextDouble() - 0.5) * 0.24;
				double ly = lanternY + (this.random.nextDouble() - 0.5) * 0.24;
				this.level().addParticle(
					channeling ? BRIGHT_CRIMSON_DUST : CRIMSON_EMBER_DUST,
					lx, ly, lz,
					0.0, 0.035 + this.random.nextDouble() * 0.03, 0.0
				);
				if (this.random.nextFloat() < (channeling ? 0.65f : 0.35f)) {
					this.level().addParticle(
						ParticleTypes.SMOKE,
						lx, ly + 0.16, lz,
						(this.random.nextDouble() - 0.5) * 0.016,
						0.025 + this.random.nextDouble() * 0.025,
						(this.random.nextDouble() - 0.5) * 0.016
					);
				}
			}
		}

		// Deep-set crimson cursed heart inside the open ribcage at 2.0x scale
		double heartY = this.getY() + (action == ACTION_SIPHON ? 2.65 : 3.14);
		if (action == ACTION_SIPHON) {
			// Converging blood-red vortex particles drawn into the chest heart
			for (int i = 0; i < 3; i++) {
				double angle = this.random.nextDouble() * Math.PI * 2.0;
				double r = 1.4 + this.random.nextDouble() * 1.4;
				double ox = Math.cos(angle) * r;
				double oy = (this.random.nextDouble() - 0.3) * 1.4;
				double oz = Math.sin(angle) * r;
				this.level().addParticle(
					SIPHON_BEAM_DUST,
					this.getX() + ox, heartY + oy, this.getZ() + oz,
					-ox * 0.12, -oy * 0.12, -oz * 0.12
				);
			}
		} else if (staggered) {
			if (this.tickCount % 2 == 0) {
				this.level().addParticle(
					ParticleTypes.SMOKE,
					this.getX() + fwdX * 0.22 + (this.random.nextDouble() - 0.5) * 0.6,
					this.getY() + 2.5 + (this.random.nextDouble() - 0.5) * 0.5,
					this.getZ() + fwdZ * 0.22 + (this.random.nextDouble() - 0.5) * 0.6,
					0.0, 0.04, 0.0
				);
			}
		} else if (channeling || pouncing || this.tickCount % 4 == 0) {
			double hx = this.getX() + fwdX * 0.22 + (this.random.nextDouble() - 0.5) * 0.26;
			double hy = heartY + (this.random.nextDouble() - 0.5) * 0.24;
			double hz = this.getZ() + fwdZ * 0.22 + (this.random.nextDouble() - 0.5) * 0.26;
			this.level().addParticle(
				channeling ? BRIGHT_CRIMSON_DUST : CRIMSON_EMBER_DUST,
				hx, hy, hz,
				fwdX * 0.015, 0.02 + this.random.nextDouble() * 0.02, fwdZ * 0.015
			);
			if (this.random.nextFloat() < (pouncing ? 0.65f : 0.25f)) {
				this.level().addParticle(ParticleTypes.SMOKE, hx, hy + 0.08, hz, 0.0, 0.02, 0.0);
			}
		}
	}

	// =========================================================================
	// SERVER TICK: ARENA LOCK, LEASH GUARD, COOLDOWNS & ACTIVE ATTACK EXECUTION
	// =========================================================================
	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (!(this.level() instanceof ServerLevel sl) || !this.isAlive()) {
			return;
		}

		if (this.globalSkillLockTicks > 0) this.globalSkillLockTicks--;
		if (this.clawCooldown > 0) this.clawCooldown--;
		if (this.lungeCooldown > 0) this.lungeCooldown--;
		if (this.howlCurseCooldown > 0) this.howlCurseCooldown--;
		if (this.siphonCooldown > 0) this.siphonCooldown--;

		// Keep boss cleanly anchored inside Cursed Manor boss hall if configured
		if (this.hasArena) {
			enforceArenaContainment(sl);
		}

		// Tick active combat skill state machine
		int action = this.getActionState();
		if (action != ACTION_NONE) {
			this.actionTimer++;
			tickActiveAction(sl, action, this.actionTimer);
		}
	}

	private void enforceArenaContainment(ServerLevel sl) {
		AABB arena = getBossBarArenaBox();
		if (arena == null) {
			return;
		}

		// Lock entrance & 6 vault chests on first engagement inside the boss hall
		LivingEntity target = this.getTarget();
		if (!this.arenaLocked && !this.arenaCleared && target instanceof ServerPlayer sp
			&& sp.isAlive() && !sp.isSpectator() && arena.contains(sp.position())) {
			lockCursedManorArena(sl);
		}

		// Soft leash back to hall center if knocked outside arena bounds
		if (!arena.inflate(1.5).contains(this.position())) {
			this.teleportTo(this.homePos.getX() + 0.5, this.homePos.getY(), this.homePos.getZ() + 0.5);
			this.setDeltaMovement(Vec3.ZERO);
		}

		// If arena is locked and no live survival/adventure challenger remains inside, release gate & recover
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

	private void lockCursedManorArena(ServerLevel sl) {
		this.arenaLocked = true;
		for (int i = 0; i < this.gateInnerBlocks.size(); i++) {
			BlockPos pos = this.gateInnerBlocks.get(i);
			// Dark crimson stained glass core framed by gilded/polished blackstone pillars
			boolean isEdge = (i % 7 == 0) || (i % 7 == 6) || (i < 7) || (i >= this.gateInnerBlocks.size() - 7);
			BlockState sealState = isEdge
				? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState()
				: Blocks.RED_STAINED_GLASS.defaultBlockState();
			if (sl.getBlockState(pos).isAir() || sl.getBlockState(pos).is(Blocks.RED_STAINED_GLASS)) {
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
				sl.setBlock(pos, Blocks.RED_STAINED_GLASS.defaultBlockState(), 3);
			}
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.WITHER_SPAWN, this.getSoundSource(), 1.15f, 0.65f);
		AABB notifyBox = getBossBarArenaBox();
		if (notifyBox != null) {
			for (ServerPlayer sp : sl.players()) {
				if (notifyBox.inflate(8.0).contains(sp.position())) {
					sp.sendSystemMessage(Component.translatable("message.chroniclekeeps.cursed_manor.arena_locked"));
				}
			}
		}
	}

	private void releaseGateOnly(ServerLevel sl) {
		this.arenaLocked = false;
		for (BlockPos pos : this.gateInnerBlocks) {
			BlockState st = sl.getBlockState(pos);
			if (st.is(Blocks.RED_STAINED_GLASS) || st.is(Blocks.POLISHED_BLACKSTONE_BRICKS)) {
				sl.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
			}
		}
		for (BlockPos pos : this.gateOuterBlocks) {
			if (sl.getBlockState(pos).is(Blocks.BARRIER)) {
				sl.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
			}
		}
		dissipateOwnedClones(sl);
	}

	private void unlockCursedManorArenaAndSpawnReward(ServerLevel sl) {
		if (!this.hasArena || this.arenaCleared) {
			return;
		}
		this.arenaCleared = true;
		releaseGateOnly(sl);

		for (BlockPos pos : this.chestSealBlocks) {
			if (sl.getBlockState(pos).is(Blocks.RED_STAINED_GLASS) || sl.getBlockState(pos).is(Blocks.PURPLE_STAINED_GLASS)) {
				sl.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
				sl.sendParticles(BRIGHT_CRIMSON_DUST, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 10, 0.3, 0.3, 0.3, 0.05);
			}
		}

		// Spawn central Sovereign Reward Chest at pedestal
		if (!this.rewardPos.equals(BlockPos.ZERO)) {
			BlockState chestState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, this.rewardFacing);
			sl.setBlock(this.rewardPos, chestState, 3);
			BlockEntity be = sl.getBlockEntity(this.rewardPos);
			if (be instanceof ChestBlockEntity chest) {
				chest.setLootTable(CURSED_MANOR_REWARD_LOOT, sl.getRandom().nextLong());
				chest.setChanged();
			}
			sl.sendParticles(
				ParticleTypes.TOTEM_OF_UNDYING,
				this.rewardPos.getX() + 0.5,
				this.rewardPos.getY() + 1.0,
				this.rewardPos.getZ() + 0.5,
				32, 0.6, 0.6, 0.6, 0.15
			);
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.GLASS_BREAK, this.getSoundSource(), 1.4f, 0.65f);
		AABB notifyBox = getBossBarArenaBox();
		if (notifyBox != null) {
			for (ServerPlayer sp : sl.players()) {
				if (notifyBox.inflate(16.0).contains(sp.position())) {
					sp.sendSystemMessage(Component.translatable("message.chroniclekeeps.cursed_manor.arena_unlocked"));
				}
			}
		}
	}

	@Override
	public void die(DamageSource source) {
		if (this.level() instanceof ServerLevel sl) {
			dissipateOwnedClones(sl);
			unlockCursedManorArenaAndSpawnReward(sl);
			sl.sendParticles(
				BRIGHT_CRIMSON_DUST,
				this.getX(), this.getY() + 2.0, this.getZ(),
				60, 1.3, 1.4, 1.3, 0.12
			);
			sl.sendParticles(
				ParticleTypes.SMOKE,
				this.getX(), this.getY() + 2.0, this.getZ(),
				40, 1.2, 1.2, 1.2, 0.06
			);
		}
		this.channelDamageTaken = 0.0f;
		setActionState(ACTION_NONE);
		super.die(source);
	}

	@Override
	public void remove(Entity.RemovalReason reason) {
		if (this.level() instanceof ServerLevel sl) {
			dissipateOwnedClones(sl);
		}
		super.remove(reason);
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		float hpBefore = this.getHealth();
		boolean wasHurt = super.hurt(source, amount);
		if (wasHurt && !this.level().isClientSide && this.isAlive() && this.getActionState() == ACTION_SIPHON) {
			float dealt = Math.max(0.0f, hpBefore - this.getHealth());
			this.channelDamageTaken += dealt;
			if (this.channelDamageTaken >= SIPHON_INTERRUPT_DAMAGE && this.level() instanceof ServerLevel sl) {
				triggerSiphonStagger(sl);
			}
		}
		return wasHurt;
	}

	// =========================================================================
	// SHADOW CLONE MANAGEMENT HELPERS
	// =========================================================================
	private int countActiveOwnedClones(ServerLevel sl) {
		AABB searchBox = this.getBoundingBox().inflate(64.0, 24.0, 64.0);
		List<HollowStagCloneEntity> clones = sl.getEntitiesOfClass(
			HollowStagCloneEntity.class,
			searchBox,
			c -> c.isAlive() && this.getUUID().equals(c.getOwnerUuid())
		);
		return clones.size();
	}

	private void dissipateOwnedClones(ServerLevel sl) {
		AABB searchBox = this.getBoundingBox().inflate(72.0, 32.0, 72.0);
		List<HollowStagCloneEntity> clones = sl.getEntitiesOfClass(
			HollowStagCloneEntity.class,
			searchBox,
			c -> c.isAlive() && this.getUUID().equals(c.getOwnerUuid())
		);
		for (HollowStagCloneEntity clone : clones) {
			clone.dissipateInShadow(sl);
		}
	}

	private static boolean isValidCombatPlayer(ServerPlayer sp) {
		return sp.isAlive() && !sp.isSpectator() && !sp.isCreative();
	}

	// =========================================================================
	// COMBAT ATTACK EXECUTION (4-SKILL KIT + STAGGER)
	// =========================================================================
	private void startAction(int action, @Nullable String triggerAnimName) {
		this.setActionState(action);
		this.actionTimer = 0;
		this.lungeImpacted = false;
		this.channelDamageTaken = 0.0f;
		this.getNavigation().stop();
		if (triggerAnimName != null) {
			this.triggerAnim("action_controller", triggerAnimName);
		}
	}

	private void triggerSiphonStagger(ServerLevel sl) {
		this.channelDamageTaken = 0.0f;
		this.setActionState(ACTION_STAGGER);
		this.actionTimer = 0;
		this.getNavigation().stop();
		this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);

		sl.playSound(null, this.blockPosition(), SoundEvents.GLASS_BREAK, this.getSoundSource(), 1.5f, 0.55f);
		sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_HURT, this.getSoundSource(), 1.5f, 0.52f);
		sl.sendParticles(SIPHON_BEAM_DUST, this.getX(), this.getY() + 2.6, this.getZ(), 48, 0.9, 0.9, 0.9, 0.14);
		sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 2.6, this.getZ(), 24, 0.8, 0.8, 0.8, 0.06);
	}

	private void tickActiveAction(ServerLevel sl, int action, int tick) {
		LivingEntity target = this.getTarget();
		if (action != ACTION_STAGGER && target != null && target.isAlive()) {
			this.getLookControl().setLookAt(target, 30.0f, 30.0f);
		}

		if (action == ACTION_CLAW) {
			if (tick == 5) {
				sl.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_ATTACK, this.getSoundSource(), 1.2f, 0.72f);
			}
			if (tick == 11) {
				executeClawCleave(sl);
			}
			if (tick >= CLAW_TICKS) {
				finishAction(6);
			}
		} else if (action == ACTION_LUNGE) {
			if (tick == 1) {
				sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ANGRY, this.getSoundSource(), 1.25f, 0.72f);
			}
			if (tick < LUNGE_WINDUP_TICKS) {
				// Beat 1 (12 ticks / 0.6s): crouch telegraph + gathering crimson trail
				this.getNavigation().stop();
				this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);
				if (tick % 3 == 0) {
					sl.sendParticles(CRIMSON_EMBER_DUST, this.getX(), this.getY() + 1.2, this.getZ(), 8, 0.7, 0.5, 0.7, 0.04);
				}
			} else if (tick == LUNGE_WINDUP_TICKS) {
				// Beat 2: high-speed pounce toward target
				Vec3 dir = (target != null && target.isAlive())
					? target.position().subtract(this.position())
					: Vec3.directionFromRotation(0.0f, this.getYRot());
				Vec3 flat = new Vec3(dir.x, 0.0, dir.z);
				if (flat.lengthSqr() > 1e-4) {
					flat = flat.normalize();
				}
				this.setDeltaMovement(flat.x * 1.55, 0.42, flat.z * 1.55);
				this.hurtMarked = true;
				sl.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_ROAR, this.getSoundSource(), 1.35f, 0.76f);
			}
			if (tick >= LUNGE_WINDUP_TICKS && tick <= LUNGE_WINDUP_TICKS + 10) {
				// Continuous dark smoke + #C41020 crimson dust trail along the pounce arc
				sl.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.4, this.getZ(), 6, 0.55, 0.5, 0.55, 0.03);
				sl.sendParticles(CRIMSON_EMBER_DUST, this.getX(), this.getY() + 1.5, this.getZ(), 8, 0.55, 0.5, 0.55, 0.05);
				if (!this.lungeImpacted && tick >= LUNGE_WINDUP_TICKS + 2) {
					boolean nearTarget = target != null && target.isAlive() && this.distanceToSqr(target) <= 11.0;
					if (nearTarget || tick == LUNGE_WINDUP_TICKS + 9) {
						this.lungeImpacted = true;
						executeLungeImpact(sl);
					}
				}
			}
			if (tick >= LUNGE_TICKS) {
				finishAction(10);
			}
		} else if (action == ACTION_HOWL_CURSE) {
			// Immobile while rearing antlers and unleashing Cursed Lantern Howl
			this.getNavigation().stop();
			this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);

			if (tick == 2) {
				sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ROAR, this.getSoundSource(), 1.5f, 0.60f);
			}
			if (tick == 6 || tick == 12 || tick == 18) {
				spawnHowlShockwaveRing(sl, tick * 0.28);
			}
			if (tick == HOWL_WINDUP_TICKS) {
				executeHowlBlindAndShadowAmbush(sl);
			}
			if (tick >= HOWL_CURSE_TICKS) {
				finishAction(12);
			}
		} else if (action == ACTION_SIPHON) {
			// Immobile with both clawed arms planted to the floor during Crimson Heart Siphon
			this.getNavigation().stop();
			this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);

			if (tick <= SIPHON_WINDUP_TICKS) {
				// Beat 1 (20 ticks / 1.0s): warning heartbeat + crimson convergence into chest
				if (tick == 1 || tick == 8 || tick == 15) {
					float pitch = 0.85f + (tick / 20.0f) * 0.55f;
					sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, this.getSoundSource(), 1.6f, pitch);
				}
				if (tick % 4 == 0) {
					spawnSiphonConvergencePulse(sl);
				}
			} else {
				// Beat 2 (60 ticks / 3.0s): continuous 12-block 3D blood tether drain
				executeCrimsonSiphonTick(sl, tick - SIPHON_WINDUP_TICKS);
			}
			if (tick >= SIPHON_TOTAL_TICKS) {
				finishAction(12);
			}
		} else if (action == ACTION_STAGGER) {
			// Interrupted stagger window (30 ticks / 1.5s): immobile, unable to attack
			this.getNavigation().stop();
			this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);
			if (tick % 6 == 0) {
				sl.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 2.4, this.getZ(), 6, 0.55, 0.45, 0.55, 0.03);
			}
			if (tick >= STAGGER_TICKS) {
				finishAction(10);
			}
		}
	}

	private void finishAction(int recoveryLockTicks) {
		this.setActionState(ACTION_NONE);
		this.actionTimer = 0;
		this.lungeImpacted = false;
		this.channelDamageTaken = 0.0f;
		this.globalSkillLockTicks = Math.max(this.globalSkillLockTicks, recoveryLockTicks);
	}

	// =========================================================================
	// SKILL 1: IRON CLAW SLASH (WITHER I 40 TICKS)
	// =========================================================================
	private void executeClawCleave(ServerLevel sl) {
		float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
		AABB box = this.getBoundingBox().inflate(4.2, 1.5, 4.2);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			e != this && e.isAlive() && !e.isSpectator()
				&& !(e instanceof HollowStagEntity)
				&& !(e instanceof HollowStagCloneEntity)
		);

		for (LivingEntity victim : victims) {
			Vec3 toVictim = victim.position().subtract(this.position());
			Vec3 flat = new Vec3(toVictim.x, 0.0, toVictim.z);
			double dist = flat.length();
			if (dist > 4.3) {
				continue;
			}
			double dot = dist > 1e-4 ? flat.normalize().dot(fwd) : 1.0;
			if (dot >= 0.22 || dist <= 2.3) {
				if (victim.hurt(this.damageSources().mobAttack(this), dmg)) {
					victim.addEffect(new MobEffectInstance(MobEffects.WITHER, 40, 0));
					Vec3 push = dist > 1e-4 ? flat.normalize() : fwd;
					victim.push(push.x * 0.72, 0.26, push.z * 0.72);
				}
			}
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, this.getSoundSource(), 1.2f, 0.68f);
		for (int i = -3; i <= 3; i++) {
			float ang = (this.getYRot() + i * 16.0f) * Mth.DEG_TO_RAD;
			double px = this.getX() - Math.sin(ang) * 2.8;
			double pz = this.getZ() + Math.cos(ang) * 2.8;
			sl.sendParticles(BRIGHT_CRIMSON_DUST, px, this.getY() + 1.55, pz, 5, 0.2, 0.2, 0.2, 0.04);
			if (i == 0) {
				sl.sendParticles(ParticleTypes.SWEEP_ATTACK, px, this.getY() + 1.55, pz, 2, 0.3, 0.1, 0.3, 0.0);
			}
		}
	}

	// =========================================================================
	// SKILL 2: SHADOW POUNCE IMPACT
	// =========================================================================
	private void executeLungeImpact(ServerLevel sl) {
		float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.35f;
		AABB box = this.getBoundingBox().inflate(4.2, 1.5, 4.2);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			e != this && e.isAlive() && !e.isSpectator()
				&& !(e instanceof HollowStagEntity)
				&& !(e instanceof HollowStagCloneEntity)
		);

		for (LivingEntity victim : victims) {
			if (victim.distanceToSqr(this) <= 21.0) {
				if (victim.hurt(this.damageSources().mobAttack(this), dmg)) {
					Vec3 away = victim.position().subtract(this.position());
					Vec3 flat = new Vec3(away.x, 0.0, away.z);
					if (flat.lengthSqr() > 1e-4) {
						flat = flat.normalize();
					}
					victim.push(flat.x * 1.25, 0.48, flat.z * 1.25);
					victim.hurtMarked = true;
				}
			}
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 0.95f, 0.70f);
		sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 0.55, this.getZ(), 24, 1.9, 0.35, 1.9, 0.06);
		sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 0.45, this.getZ(), 14, 1.6, 0.30, 1.6, 0.05);
		sl.sendParticles(CRIMSON_EMBER_DUST, this.getX(), this.getY() + 0.65, this.getZ(), 16, 1.7, 0.40, 1.7, 0.04);
	}

	// =========================================================================
	// SKILL 3: CURSED LANTERN HOWL (28b BLINDNESS 5s + SHADOW CLONE AMBUSH)
	// =========================================================================
	private void spawnHowlShockwaveRing(ServerLevel sl, double radius) {
		// Low ground-hugging shadow mist & sparse soul-fire wisps (zero magic floor ring!)
		double spread = Math.min(4.8, Math.max(1.2, radius * 0.72));
		sl.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 0.45, this.getZ(), 18, spread, 0.28, spread, 0.05);
		sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 0.35, this.getZ(), 6, spread * 0.85, 0.25, spread * 0.85, 0.03);
		sl.sendParticles(CRIMSON_EMBER_DUST, this.getX(), this.getY() + 0.60, this.getZ(), 10, spread * 0.85, 0.35, spread * 0.85, 0.03);
	}

	private void executeHowlBlindAndShadowAmbush(ServerLevel sl) {
		double radiusSq = HOWL_BLIND_RADIUS * HOWL_BLIND_RADIUS;
		List<ServerPlayer> victims = new ArrayList<>();
		for (ServerPlayer sp : sl.players()) {
			if (isValidCombatPlayer(sp) && this.distanceToSqr(sp) <= radiusSq) {
				victims.add(sp);
			}
		}

		// Beat 2: Global Blindness (100 ticks / 5.0s) + eerie curse howl
		for (ServerPlayer sp : victims) {
			sp.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 0));
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.ELDER_GUARDIAN_CURSE, this.getSoundSource(), 1.3f, 0.55f);
		sl.playSound(null, this.blockPosition(), SoundEvents.BELL_RESONATE, this.getSoundSource(), 1.4f, 0.50f);
		spawnHowlShockwaveRing(sl, 6.2);

		// Beat 3: Spawn 1 HollowStagCloneEntity per player behind/flanking (4.0..7.0b), capped at MAX_ACTIVE_CLONES (5)
		int activeClones = countActiveOwnedClones(sl);
		int slotsRemaining = Math.max(0, MAX_ACTIVE_CLONES - activeClones);
		for (ServerPlayer sp : victims) {
			if (slotsRemaining <= 0) {
				break;
			}
			Vec3 spawnPos = findSafeCloneSpawnPos(sl, sp);
			HollowStagCloneEntity clone = ModEntities.HOLLOW_STAG_CLONE.create(sl);
			if (clone != null) {
				double dx = sp.getX() - spawnPos.x;
				double dz = sp.getZ() - spawnPos.z;
				float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
				clone.moveTo(spawnPos.x, spawnPos.y, spawnPos.z, yaw, 0.0f);
				clone.setYHeadRot(yaw);
				clone.setYBodyRot(yaw);
				clone.setOwner(this);
				clone.setTarget(sp);
				sl.addFreshEntity(clone);
				slotsRemaining--;

				sl.sendParticles(ParticleTypes.LARGE_SMOKE, spawnPos.x, spawnPos.y + 1.8, spawnPos.z, 24, 0.75, 1.1, 0.75, 0.04);
				sl.sendParticles(CRIMSON_EMBER_DUST, spawnPos.x, spawnPos.y + 2.0, spawnPos.z, 20, 0.7, 1.0, 0.7, 0.06);
				sl.playSound(null, BlockPos.containing(spawnPos), SoundEvents.SOUL_ESCAPE.value(), this.getSoundSource(), 1.0f, 0.62f);
			}
		}
	}

	private Vec3 findSafeCloneSpawnPos(ServerLevel sl, ServerPlayer player) {
		float lookYaw = player.getYRot();
		// Prefer behind player (180° ± 30°), then left/right flanks (±110°, ±85°), then front offsets
		float[] angleOffsetsDeg = {180.0f, 150.0f, -150.0f, 115.0f, -115.0f, 85.0f, -85.0f, 45.0f, -45.0f};
		double[] distances = {5.5, 4.5, 6.5, 4.0, 7.0};
		AABB arenaBounds = getBossBarArenaBox();

		for (double dist : distances) {
			for (float offsetDeg : angleOffsetsDeg) {
				float angRad = (lookYaw + offsetDeg) * Mth.DEG_TO_RAD;
				double tx = player.getX() - Math.sin(angRad) * dist;
				double tz = player.getZ() + Math.cos(angRad) * dist;
				if (arenaBounds != null && !arenaBounds.contains(tx, player.getY() + 0.5, tz)) {
					continue;
				}
				Vec3 valid = resolveClearFloorPos(sl, tx, player.blockPosition().getY(), tz);
				if (valid != null) {
					return valid;
				}
			}
		}
		// Fallback near boss if player is wedged tightly into a corner
		Vec3 nearBoss = resolveClearFloorPos(sl, this.getX() + (this.random.nextDouble() - 0.5) * 4.0, this.blockPosition().getY(), this.getZ() + (this.random.nextDouble() - 0.5) * 4.0);
		return nearBoss != null ? nearBoss : this.position();
	}

	@Nullable
	private static Vec3 resolveClearFloorPos(ServerLevel sl, double x, int baseY, double z) {
		int bx = Mth.floor(x);
		int bz = Mth.floor(z);
		int[] dyOrder = {0, 1, -1, 2, -2};
		for (int dy : dyOrder) {
			BlockPos feet = new BlockPos(bx, baseY + dy, bz);
			BlockPos floor = feet.below();
			if (!sl.getBlockState(floor).blocksMotion()) {
				continue;
			}
			// Require 3 clear vertical blocks so the shadow clone never suffocates inside walls/ceilings
			if (!sl.getBlockState(feet).blocksMotion()
				&& !sl.getBlockState(feet.above()).blocksMotion()
				&& !sl.getBlockState(feet.above(2)).blocksMotion()) {
				return new Vec3(bx + 0.5, feet.getY(), bz + 0.5);
			}
		}
		return null;
	}

	// =========================================================================
	// SKILL 4: CRIMSON HEART SIPHON (12b 3D BLOOD TETHER + SLOWNESS III + PULL + HEAL)
	// =========================================================================
	private void spawnSiphonConvergencePulse(ServerLevel sl) {
		double hx = this.getX();
		double hy = this.getY() + 2.55;
		double hz = this.getZ();
		sl.sendParticles(ParticleTypes.SMOKE, hx, hy, hz, 14, 1.4, 0.85, 1.4, 0.04);
		sl.sendParticles(SIPHON_BEAM_DUST, hx, hy, hz, 12, 1.6, 0.75, 1.6, 0.02);
		sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, hx, hy - 0.3, hz, 6, 1.1, 0.5, 1.1, 0.03);
	}

	private void executeCrimsonSiphonTick(ServerLevel sl, int activeTick) {
		double radiusSq = SIPHON_RADIUS * SIPHON_RADIUS;
		List<LivingEntity> tethered = new ArrayList<>();
		for (ServerPlayer sp : sl.players()) {
			if (isValidCombatPlayer(sp) && this.distanceToSqr(sp) <= radiusSq) {
				tethered.add(sp);
			}
		}
		// Fallback for non-player mob targets during testing/summons
		if (tethered.isEmpty()) {
			LivingEntity tgt = this.getTarget();
			if (tgt != null && tgt.isAlive() && !(tgt instanceof Player) && !(tgt instanceof HollowStagCloneEntity)
				&& this.distanceToSqr(tgt) <= radiusSq) {
				tethered.add(tgt);
			}
		}

		float bodyYawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		double hx = this.getX() - Math.sin(bodyYawRad) * 0.25;
		double hy = this.getY() + 2.55;
		double hz = this.getZ() + Math.cos(bodyYawRad) * 0.25;
		Vec3 heartPos = new Vec3(hx, hy, hz);

		boolean damagePulse = (activeTick % 10 == 0);
		boolean beamPulse = (activeTick % 2 == 0);
		int drainedHits = 0;

		for (LivingEntity victim : tethered) {
			Vec3 torsoPos = new Vec3(victim.getX(), victim.getY() + victim.getBbHeight() * 0.55, victim.getZ());

			// Continuous blood-red tether beam (#E6192E) + reverse blood flow droplets toward boss heart
			if (beamPulse) {
				int segments = 14;
				for (int s = 1; s < segments; s++) {
					double t = (double) s / segments;
					double bx = Mth.lerp(t, heartPos.x, torsoPos.x);
					double by = Mth.lerp(t, heartPos.y, torsoPos.y);
					double bz = Mth.lerp(t, heartPos.z, torsoPos.z);
					sl.sendParticles(SIPHON_BEAM_DUST, bx, by, bz, 1, 0.04, 0.04, 0.04, 0.0);
				}
				// Reverse blood droplets flowing from victim back to boss heart
				double flowT = 1.0 - ((activeTick % 10) / 10.0);
				double fx = Mth.lerp(flowT, heartPos.x, torsoPos.x);
				double fy = Mth.lerp(flowT, heartPos.y, torsoPos.y);
				double fz = Mth.lerp(flowT, heartPos.z, torsoPos.z);
				sl.sendParticles(BRIGHT_CRIMSON_DUST, fx, fy, fz, 2, 0.08, 0.08, 0.08, 0.01);
			}

			// Continuous Slowness III (amplifier 2) while inside the 12.0-block tether
			if (activeTick % 4 == 1) {
				victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 14, 2));
			}

			// Gentle steady pull toward boss (safe against wall/floor clipping; pulls pillared targets down/inward)
			Vec3 toBoss = this.position().add(0.0, 0.5, 0.0).subtract(victim.position());
			double dist = toBoss.length();
			if (dist > 2.65) {
				Vec3 flatPull = new Vec3(toBoss.x, 0.0, toBoss.z);
				if (flatPull.lengthSqr() > 1e-4) {
					flatPull = flatPull.normalize().scale(0.068);
				}
				double pullY = (victim.getY() > this.getY() + 1.35) ? -0.045 : 0.0;
				BlockPos nextStep = BlockPos.containing(
					victim.getX() + flatPull.x * 4.5,
					victim.getY() + 0.5,
					victim.getZ() + flatPull.z * 4.5
				);
				if (!sl.getBlockState(nextStep).blocksMotion()) {
					Vec3 curVel = victim.getDeltaMovement();
					victim.setDeltaMovement(
						Mth.clamp(curVel.x + flatPull.x, -0.45, 0.45),
						Mth.clamp(curVel.y + pullY, -0.55, 0.45),
						Mth.clamp(curVel.z + flatPull.z, -0.45, 0.45)
					);
					victim.hurtMarked = true;
				}
			}

			// Every 10 ticks (0.5s): 2.5f magic damage per tethered player + 4.0f boss heal per hit
			if (damagePulse) {
				if (victim.hurt(this.damageSources().indirectMagic(this, this), SIPHON_TICK_DAMAGE)) {
					this.heal(SIPHON_HEAL_PER_HIT);
					drainedHits++;
					sl.sendParticles(SIPHON_BEAM_DUST, torsoPos.x, torsoPos.y, torsoPos.z, 8, 0.25, 0.35, 0.25, 0.05);
				}
			}
		}

		if (damagePulse && drainedHits > 0) {
			sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, this.getSoundSource(), 1.25f, 1.25f);
			sl.sendParticles(BRIGHT_CRIMSON_DUST, hx, hy, hz, 12, 0.35, 0.35, 0.35, 0.06);
		}
	}

	private boolean hasAnySiphonCandidate(ServerLevel sl) {
		double radiusSq = SIPHON_RADIUS * SIPHON_RADIUS;
		for (ServerPlayer sp : sl.players()) {
			if (isValidCombatPlayer(sp) && this.distanceToSqr(sp) <= radiusSq) {
				return true;
			}
		}
		LivingEntity target = this.getTarget();
		return target != null && target.isAlive() && !(target instanceof Player)
			&& !(target instanceof HollowStagCloneEntity) && this.distanceToSqr(target) <= radiusSq;
	}

	// =========================================================================
	// AI COMBAT GOAL (4-SKILL PRIORITY & GLOBAL LOCK)
	// =========================================================================
	private static final class HollowStagCombatGoal extends Goal {
		private final HollowStagEntity boss;
		private int repathTicks = 0;

		private HollowStagCombatGoal(HollowStagEntity boss) {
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
			return target != null && target.isAlive();
		}

		@Override
		public void tick() {
			LivingEntity target = this.boss.getTarget();
			if (target == null || !target.isAlive()) {
				return;
			}

			int currentAction = this.boss.getActionState();
			if (currentAction != ACTION_NONE) {
				if (currentAction != ACTION_STAGGER) {
					this.boss.getLookControl().setLookAt(target, 30.0f, 30.0f);
				}
				return;
			}

			this.boss.getLookControl().setLookAt(target, 30.0f, 30.0f);
			double distSq = this.boss.distanceToSqr(target);

			if (this.boss.globalSkillLockTicks <= 0 && this.boss.level() instanceof ServerLevel sl) {
				// Priority 1: Crimson Heart Siphon (CD 300-360t; prioritized when HP < 85%, target pillared/elevated, or 4..12b)
				boolean lowHp = this.boss.getHealth() < this.boss.getMaxHealth() * 0.85f;
				boolean targetElevated = (target.getY() - this.boss.getY()) >= 1.5;
				boolean siphonRange = distSq >= 4.0 * 4.0 && distSq <= SIPHON_RADIUS * SIPHON_RADIUS;
				if (this.boss.siphonCooldown <= 0
					&& (lowHp || targetElevated || siphonRange)
					&& this.boss.hasAnySiphonCandidate(sl)) {
					this.boss.siphonCooldown = 300 + this.boss.random.nextInt(61);
					this.boss.clawCooldown = Math.max(this.boss.clawCooldown, 25);
					this.boss.startAction(ACTION_SIPHON, null);
					return;
				}

				// Priority 2: Cursed Lantern Howl & Shadow Clones (CD 360-440t; gated on 0 existing owned clones)
				if (this.boss.howlCurseCooldown <= 0
					&& distSq <= HOWL_BLIND_RADIUS * HOWL_BLIND_RADIUS
					&& this.boss.countActiveOwnedClones(sl) == 0) {
					this.boss.howlCurseCooldown = 360 + this.boss.random.nextInt(81);
					this.boss.clawCooldown = Math.max(this.boss.clawCooldown, 30);
					this.boss.startAction(ACTION_HOWL_CURSE, "howl_lantern_curse");
					return;
				}

				// Priority 3: Shadow Pounce (CD 160-200t; range 5.0..13.0b with LoS)
				if (this.boss.lungeCooldown <= 0
					&& distSq >= 5.0 * 5.0 && distSq <= 13.0 * 13.0
					&& this.boss.hasLineOfSight(target)) {
					this.boss.lungeCooldown = 160 + this.boss.random.nextInt(41);
					this.boss.clawCooldown = Math.max(this.boss.clawCooldown, 24);
					this.boss.startAction(ACTION_LUNGE, "lunge_pounce");
					return;
				}

				// Priority 4: Iron Claw Slash (melee range <= 4.0b)
				if (this.boss.clawCooldown <= 0 && distSq <= 4.0 * 4.0) {
					this.boss.clawCooldown = 28 + this.boss.random.nextInt(7);
					this.boss.startAction(ACTION_CLAW, "attack_claw");
					return;
				}
			}

			// Relentless predatory stalk toward target
			if (--this.repathTicks <= 0) {
				this.repathTicks = 8;
				this.boss.getNavigation().moveTo(target, 1.15);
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
		return SoundEvents.WARDEN_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource damageSource) {
		return SoundEvents.WARDEN_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.WITHER_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 0.62f;
	}

	// =========================================================================
	// GECKOLIB 4 ANIMATION CONTROLLERS
	// =========================================================================
	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "move_controller", 4, state -> {
			if (this.isDeadOrDying()) {
				return state.setAndContinue(ANIM_DEATH);
			}
			int action = this.getActionState();
			if (action == ACTION_SIPHON) {
				return state.setAndContinue(ANIM_SIPHON);
			}
			if (action == ACTION_STAGGER) {
				return state.setAndContinue(ANIM_STAGGER);
			}
			if (action != ACTION_NONE) {
				return PlayState.STOP;
			}
			if (state.isMoving()) {
				return state.setAndContinue(ANIM_WALK);
			}
			return state.setAndContinue(ANIM_IDLE);
		}));

		controllers.add(new AnimationController<>(this, "action_controller", 2, state -> PlayState.STOP)
			.triggerableAnim("attack_claw", ANIM_CLAW)
			.triggerableAnim("lunge_pounce", ANIM_LUNGE)
			.triggerableAnim("howl_lantern_curse", ANIM_HOWL_CURSE));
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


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
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Sovereign Boss of Badlands Stronghold ({@code chroniclekeeps:gilded_scorpion} — "Bọ Cạp Đế Vương Mỏ Vàng").
 *
 * <ul>
 *   <li>Single-phase {@link net.minecraft.server.level.ServerBossEvent} ({@code YELLOW}, {@code NOTCHED_10})
 *       inherited from {@link BaseDungeonBossEntity} with strict {@code 16b} enter / {@code 20b} exit + arena gate.</li>
 *   <li>Head rotation hard-clamped to {@code yaw [-35°, +35°]}, {@code pitch [-20°, +20°]}.</li>
 *   <li>Four-skill GeckoLib combat kit synchronized via {@link SynchedEntityData} with global skill lock:
 *       {@code attack_pincer} (heavy clamp + shield crunch), {@code stinger_shot} (3-bolt molten gold Poison II + burn fan),
 *       {@code terracotta_slam} (16t telegraph + 9-block 55° shockwave cone knockup), and
 *       {@code burrow_down/travel/emerge} (safe subterranean ambush eruption).</li>
 *   <li>Seals the 35-block Badlands Stronghold entrance doorway + 6 flanking treasure chests with molten orange-gold
 *       barriers on engagement, unlocking all seals and spawning the Sovereign Reward Chest upon defeat.</li>
 * </ul>
 */
public class GildedScorpionEntity extends BaseDungeonBossEntity implements GeoEntity {
	public static final ResourceKey<LootTable> BADLANDS_STRONGHOLD_REWARD_LOOT = ResourceKey.create(
		Registries.LOOT_TABLE,
		ChronicleKeepsMod.id("chests/badlands_stronghold_reward")
	);

	// Synced action state (0=NONE, 1=PINCER, 2=STINGER_SHOT, 3=TERRACOTTA_SLAM, 4=BURROW_DOWN, 5=BURROW_TRAVEL, 6=BURROW_EMERGE)
	private static final EntityDataAccessor<Integer> DATA_ACTION_STATE =
		SynchedEntityData.defineId(GildedScorpionEntity.class, EntityDataSerializers.INT);

	public static final int ACTION_NONE            = 0;
	public static final int ACTION_PINCER          = 1;
	public static final int ACTION_STINGER_SHOT    = 2;
	public static final int ACTION_TERRACOTTA_SLAM = 3;
	public static final int ACTION_BURROW_DOWN     = 4;
	public static final int ACTION_BURROW_TRAVEL   = 5;
	public static final int ACTION_BURROW_EMERGE   = 6;

	// Skill timing constants (aligned with gilded_scorpion.animation.json)
	private static final int PINCER_TICKS          = 20; // 1.0s
	private static final int STINGER_FIRE_TICK     = 10; // 0.5s
	private static final int STINGER_SHOT_TICKS    = 22; // 1.1s
	private static final int SLAM_WINDUP_TICKS     = 16; // 0.8s warning
	private static final int SLAM_TOTAL_TICKS      = 32; // 1.6s total
	private static final int BURROW_DOWN_TICKS     = 15; // 0.75s
	private static final int BURROW_TRAVEL_TICKS   = 30; // 1.5s subterranean travel
	private static final int BURROW_EMERGE_TICKS   = 19; // 0.95s erupt

	// Molten gold (#FFB300) & bright ember (#FFE066) particles + terracotta/red sand debris
	private static final DustParticleOptions MOLTEN_GOLD_DUST =
		new DustParticleOptions(new Vector3f(1.00f, 0.70f, 0.00f), 1.10f);
	private static final DustParticleOptions BRIGHT_GOLD_DUST =
		new DustParticleOptions(new Vector3f(1.00f, 0.88f, 0.40f), 1.35f);
	private static final BlockParticleOption RED_TERRACOTTA_PARTICLE =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.RED_TERRACOTTA.defaultBlockState());
	private static final BlockParticleOption RED_SAND_PARTICLE =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.RED_SAND.defaultBlockState());
	private static final BlockParticleOption DESERT_SAND_PARTICLE =
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState());

	// GeckoLib 4 animations
	private static final RawAnimation ANIM_IDLE            = RawAnimation.begin().thenLoop("animation.gilded_scorpion.idle");
	private static final RawAnimation ANIM_WALK            = RawAnimation.begin().thenLoop("animation.gilded_scorpion.walk");
	private static final RawAnimation ANIM_PINCER          = RawAnimation.begin().thenPlay("animation.gilded_scorpion.attack_pincer");
	private static final RawAnimation ANIM_STINGER_SHOT    = RawAnimation.begin().thenPlay("animation.gilded_scorpion.stinger_shot");
	private static final RawAnimation ANIM_TERRACOTTA_SLAM = RawAnimation.begin().thenPlay("animation.gilded_scorpion.terracotta_slam");
	private static final RawAnimation ANIM_BURROW_DOWN     = RawAnimation.begin().thenPlayAndHold("animation.gilded_scorpion.burrow_down");
	private static final RawAnimation ANIM_BURROW_EMERGE   = RawAnimation.begin().thenPlay("animation.gilded_scorpion.burrow_emerge");
	private static final RawAnimation ANIM_DEATH           = RawAnimation.begin().thenPlayAndHold("animation.gilded_scorpion.death");

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	// Combat cooldowns, global skill lock & active move state
	private int actionTimer = 0;
	private int globalSkillLockTicks = 0;
	private int pincerCooldown = 0;
	private int stingerShotCooldown = 80;
	private int slamCooldown = 120;
	private int burrowCooldown = 180;
	private int rangedPokeMemoryTicks = 0;
	private float lockedSlamYawDeg = 0.0f;
	private final Set<UUID> slamHitEntities = new HashSet<>();
	private double burrowAnchorY = 0.0;

	// Persistent Badlands Stronghold boss hall arena lock / vault state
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

	public GildedScorpionEntity(EntityType<? extends Monster> entityType, Level level) {
		super(
			entityType,
			level,
			Component.translatable("bossbar.chroniclekeeps.gilded_scorpion"),
			BossEvent.BossBarColor.YELLOW,
			BossEvent.BossBarOverlay.NOTCHED_10,
			false
		);
		this.xpReward = 180;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 460.0)
			.add(Attributes.ATTACK_DAMAGE, 17.0)
			.add(Attributes.MOVEMENT_SPEED, 0.28)
			.add(Attributes.FOLLOW_RANGE, 32.0)
			.add(Attributes.ARMOR, 16.0)
			.add(Attributes.ARMOR_TOUGHNESS, 10.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.95)
			.add(Attributes.STEP_HEIGHT, 1.25);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ACTION_STATE, ACTION_NONE);
	}

	@Override
	public int getMaxHeadYRot() {
		return 35;
	}

	@Override
	public int getMaxHeadXRot() {
		return 20;
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new GildedScorpionCombatGoal(this));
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

	public boolean isBurrowed() {
		return this.getActionState() == ACTION_BURROW_TRAVEL;
	}

	/**
	 * Configures Badlands Stronghold boss chamber bounds, 35-block entrance energy gate, 6 flanking chest seals,
	 * and central Sovereign Reward Chest anchor during worldgen placement.
	 */
	public void configureBadlandsArena(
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
	// CLIENT-ONLY AMBIENT LAVA & MOLTEN GOLD PARTICLES (STINGER + CARAPACE SEAMS)
	// =========================================================================
	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide && this.isAlive() && !this.isBurrowed()) {
			spawnAmbientMoltenParticles();
		}
	}

	private void spawnAmbientMoltenParticles() {
		float bodyYawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		double fwdX = -Math.sin(bodyYawRad);
		double fwdZ = Math.cos(bodyYawRad);
		double rightX = Math.cos(bodyYawRad);
		double rightZ = Math.sin(bodyYawRad);

		// Molten stinger tip positioned overhead above front carapace (~2.65 blocks high at 2.0x scale)
		double sx = this.getX() + fwdX * 0.20 + (this.random.nextDouble() - 0.5) * 0.26;
		double sy = this.getY() + 2.65 + (this.random.nextDouble() - 0.5) * 0.18;
		double sz = this.getZ() + fwdZ * 0.20 + (this.random.nextDouble() - 0.5) * 0.26;

		if (this.tickCount % 4 == 0) {
			this.level().addParticle(MOLTEN_GOLD_DUST, sx, sy, sz, 0.0, -0.02, 0.0);
		}
		if (this.tickCount % 14 == 0) {
			this.level().addParticle(ParticleTypes.LAVA, sx, sy, sz, 0.0, 0.02, 0.0);
		}

		// Subtle molten gold sparks dripping from carapace flank seams
		if (this.tickCount % 6 == 0) {
			int side = this.random.nextBoolean() ? 1 : -1;
			double fx = this.getX() + rightX * (side * 0.90) + fwdX * ((this.random.nextDouble() - 0.5) * 1.6);
			double fy = this.getY() + 0.85 + this.random.nextDouble() * 0.35;
			double fz = this.getZ() + rightZ * (side * 0.90) + fwdZ * ((this.random.nextDouble() - 0.5) * 1.6);
			this.level().addParticle(MOLTEN_GOLD_DUST, fx, fy, fz, 0.0, 0.015, 0.0);
		}
	}

	// =========================================================================
	// SERVER TICK: ARENA LOCK, COOLDOWNS & ACTIVE 4-SKILL STATE MACHINE
	// =========================================================================
	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (!(this.level() instanceof ServerLevel sl) || !this.isAlive()) {
			return;
		}

		if (this.globalSkillLockTicks > 0) this.globalSkillLockTicks--;
		if (this.pincerCooldown > 0) this.pincerCooldown--;
		if (this.stingerShotCooldown > 0) this.stingerShotCooldown--;
		if (this.slamCooldown > 0) this.slamCooldown--;
		if (this.burrowCooldown > 0) this.burrowCooldown--;
		if (this.rangedPokeMemoryTicks > 0) this.rangedPokeMemoryTicks--;

		if (this.hasArena) {
			enforceArenaContainment(sl);
		}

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

		LivingEntity target = this.getTarget();
		if (!this.arenaLocked && !this.arenaCleared && target instanceof ServerPlayer sp
			&& sp.isAlive() && !sp.isSpectator() && arena.contains(sp.position())) {
			lockBadlandsArena(sl);
		}

		// Soft leash back to hall center if knocked outside arena bounds
		if (!arena.inflate(1.5).contains(this.position())) {
			this.teleportTo(this.homePos.getX() + 0.5, this.homePos.getY(), this.homePos.getZ() + 0.5);
			this.setDeltaMovement(Vec3.ZERO);
		}

		// Release gate & recover if all live challengers leave or die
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

	private void lockBadlandsArena(ServerLevel sl) {
		this.arenaLocked = true;
		for (int i = 0; i < this.gateInnerBlocks.size(); i++) {
			BlockPos pos = this.gateInnerBlocks.get(i);
			boolean isEdge = (i % 7 == 0) || (i % 7 == 6) || (i < 7) || (i >= this.gateInnerBlocks.size() - 7);
			BlockState sealState = isEdge
				? Blocks.GILDED_BLACKSTONE.defaultBlockState()
				: Blocks.ORANGE_STAINED_GLASS.defaultBlockState();
			if (sl.getBlockState(pos).isAir() || sl.getBlockState(pos).is(Blocks.ORANGE_STAINED_GLASS)) {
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
				sl.setBlock(pos, Blocks.ORANGE_STAINED_GLASS.defaultBlockState(), 3);
			}
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.BLAZE_AMBIENT, this.getSoundSource(), 1.3f, 0.55f);
		sl.playSound(null, this.blockPosition(), SoundEvents.ANVIL_LAND, this.getSoundSource(), 1.1f, 0.65f);
		AABB notifyBox = getBossBarArenaBox();
		if (notifyBox != null) {
			for (ServerPlayer sp : sl.players()) {
				if (notifyBox.inflate(8.0).contains(sp.position())) {
					sp.sendSystemMessage(Component.translatable("message.chroniclekeeps.badlands_stronghold.arena_locked"));
				}
			}
		}
	}

	private void releaseGateOnly(ServerLevel sl) {
		this.arenaLocked = false;
		for (BlockPos pos : this.gateInnerBlocks) {
			BlockState st = sl.getBlockState(pos);
			if (st.is(Blocks.ORANGE_STAINED_GLASS) || st.is(Blocks.GILDED_BLACKSTONE)) {
				sl.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
			}
		}
		for (BlockPos pos : this.gateOuterBlocks) {
			if (sl.getBlockState(pos).is(Blocks.BARRIER)) {
				sl.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
			}
		}
	}

	private void unlockBadlandsArenaAndSpawnReward(ServerLevel sl) {
		if (!this.hasArena || this.arenaCleared) {
			return;
		}
		this.arenaCleared = true;
		releaseGateOnly(sl);

		for (BlockPos pos : this.chestSealBlocks) {
			if (sl.getBlockState(pos).is(Blocks.ORANGE_STAINED_GLASS)) {
				sl.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
				sl.sendParticles(BRIGHT_GOLD_DUST, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.06);
			}
		}

		if (!this.rewardPos.equals(BlockPos.ZERO)) {
			BlockState chestState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, this.rewardFacing);
			sl.setBlock(this.rewardPos, chestState, 3);
			BlockEntity be = sl.getBlockEntity(this.rewardPos);
			if (be instanceof ChestBlockEntity chest) {
				chest.setLootTable(BADLANDS_STRONGHOLD_REWARD_LOOT, sl.getRandom().nextLong());
				chest.setChanged();
			}
			sl.sendParticles(
				ParticleTypes.TOTEM_OF_UNDYING,
				this.rewardPos.getX() + 0.5,
				this.rewardPos.getY() + 1.0,
				this.rewardPos.getZ() + 0.5,
				36, 0.65, 0.65, 0.65, 0.16
			);
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.GLASS_BREAK, this.getSoundSource(), 1.4f, 0.72f);
		AABB notifyBox = getBossBarArenaBox();
		if (notifyBox != null) {
			for (ServerPlayer sp : sl.players()) {
				if (notifyBox.inflate(16.0).contains(sp.position())) {
					sp.sendSystemMessage(Component.translatable("message.chroniclekeeps.badlands_stronghold.arena_unlocked"));
				}
			}
		}
	}

	@Override
	public void die(DamageSource source) {
		if (this.level() instanceof ServerLevel sl) {
			unlockBadlandsArenaAndSpawnReward(sl);
			sl.sendParticles(BRIGHT_GOLD_DUST, this.getX(), this.getY() + 1.4, this.getZ(), 55, 1.5, 1.0, 1.5, 0.12);
			sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.2, this.getZ(), 40, 1.4, 0.9, 1.4, 0.08);
			sl.sendParticles(RED_TERRACOTTA_PARTICLE, this.getX(), this.getY() + 1.0, this.getZ(), 45, 1.3, 0.8, 1.3, 0.12);
		}
		setActionState(ACTION_NONE);
		super.die(source);
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		// Temporarily immune to physical & combat damage while burrowed safely underground (still allows /kill / void)
		if (this.isBurrowed() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		if (!this.level().isClientSide && source.getEntity() instanceof LivingEntity attacker) {
			if (this.distanceToSqr(attacker) > 7.5 * 7.5) {
				this.rangedPokeMemoryTicks = 120;
			}
		}
		return super.hurt(source, amount);
	}

	@Override
	public boolean isPushable() {
		return !this.isBurrowed() && super.isPushable();
	}

	// =========================================================================
	// COMBAT EXECUTION: 4-SKILL STATE MACHINE
	// =========================================================================
	private void startAction(int action, @Nullable String triggerAnimName) {
		this.setActionState(action);
		this.actionTimer = 0;
		this.getNavigation().stop();
		if (action == ACTION_TERRACOTTA_SLAM) {
			this.slamHitEntities.clear();
			LivingEntity tgt = this.getTarget();
			if (tgt != null && tgt.isAlive()) {
				double dx = tgt.getX() - this.getX();
				double dz = tgt.getZ() - this.getZ();
				this.lockedSlamYawDeg = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
				this.setYRot(this.lockedSlamYawDeg);
				this.yBodyRot = this.lockedSlamYawDeg;
			} else {
				this.lockedSlamYawDeg = this.getYRot();
			}
		} else if (action == ACTION_BURROW_DOWN) {
			this.burrowAnchorY = this.getY();
		}
		if (triggerAnimName != null) {
			this.triggerAnim("action_controller", triggerAnimName);
		}
	}

	private void finishAction(int lockTicks) {
		this.setActionState(ACTION_NONE);
		this.actionTimer = 0;
		this.globalSkillLockTicks = Math.max(this.globalSkillLockTicks, lockTicks);
	}

	private void tickActiveAction(ServerLevel sl, int action, int tick) {
		LivingEntity target = this.getTarget();

		if (action == ACTION_PINCER) {
			if (target != null && target.isAlive()) {
				this.getLookControl().setLookAt(target, 30.0f, 20.0f);
			}
			if (tick == 5) {
				sl.playSound(null, this.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, this.getSoundSource(), 1.25f, 0.78f);
			}
			if (tick == 10) {
				executePincerClamp(sl);
			}
			if (tick >= PINCER_TICKS) {
				finishAction(6);
			}
		} else if (action == ACTION_STINGER_SHOT) {
			this.getNavigation().stop();
			this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);
			if (target != null && target.isAlive()) {
				this.getLookControl().setLookAt(target, 35.0f, 25.0f);
			}
			if (tick == 2) {
				sl.playSound(null, this.blockPosition(), SoundEvents.BLAZE_AMBIENT, this.getSoundSource(), 1.3f, 0.85f);
				sl.sendParticles(BRIGHT_GOLD_DUST, this.getX(), this.getY() + 2.65, this.getZ(), 14, 0.45, 0.35, 0.45, 0.06);
			}
			if (tick == STINGER_FIRE_TICK) {
				executeMoltenStingerVolley(sl, target);
			}
			if (tick >= STINGER_SHOT_TICKS) {
				finishAction(10);
			}
		} else if (action == ACTION_TERRACOTTA_SLAM) {
			this.getNavigation().stop();
			this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);
			this.setYRot(this.lockedSlamYawDeg);
			this.yBodyRot = this.lockedSlamYawDeg;

			if (tick == 1) {
				sl.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_ROAR, this.getSoundSource(), 1.3f, 0.65f);
			}
			if (tick <= SLAM_WINDUP_TICKS) {
				// Beat 1 (16 ticks / 0.8s): floor cone telegraph (9.0b long, 55° wide)
				if (tick % 2 == 0) {
					spawnSlamTelegraphCone(sl, tick / (double) SLAM_WINDUP_TICKS);
				}
			} else if (tick <= SLAM_WINDUP_TICKS + 7) {
				// Beat 2: progressive shockwave eruption running out to 9.0 blocks along the 55° cone (ZERO block damage!)
				int waveStep = tick - SLAM_WINDUP_TICKS; // 1..7
				if (waveStep == 1) {
					sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 1.3f, 0.68f);
					sl.playSound(null, this.blockPosition(), SoundEvents.ANVIL_LAND, this.getSoundSource(), 1.2f, 0.58f);
				}
				executeTerracottaSlamWave(sl, waveStep);
			}
			if (tick >= SLAM_TOTAL_TICKS) {
				finishAction(12);
			}
		} else if (action == ACTION_BURROW_DOWN) {
			// Beat 1 (15 ticks): plunge into the arena floor with terracotta & red sand spray
			this.getNavigation().stop();
			this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);
			if (tick == 1) {
				sl.playSound(null, this.blockPosition(), SoundEvents.SAND_BREAK, this.getSoundSource(), 1.5f, 0.65f);
				sl.playSound(null, this.blockPosition(), SoundEvents.STONE_BREAK, this.getSoundSource(), 1.4f, 0.62f);
			}
			if (tick % 2 == 0) {
				sl.sendParticles(RED_SAND_PARTICLE, this.getX(), this.getY() + 0.4, this.getZ(), 18, 1.3, 0.45, 1.3, 0.14);
				sl.sendParticles(RED_TERRACOTTA_PARTICLE, this.getX(), this.getY() + 0.5, this.getZ(), 14, 1.2, 0.4, 1.2, 0.12);
			}
			if (tick >= BURROW_DOWN_TICKS) {
				this.setActionState(ACTION_BURROW_TRAVEL);
				this.actionTimer = 0;
			}
		} else if (action == ACTION_BURROW_TRAVEL) {
			// Beat 2 (30 ticks / 1.5s): safe subterranean stalk toward target X/Z clamped within arena
			tickBurrowTravel(sl, target, tick);
			if (tick >= BURROW_TRAVEL_TICKS) {
				Vec3 emergePos = resolveSafeEmergePos(sl, this.getX(), this.burrowAnchorY, this.getZ());
				this.teleportTo(emergePos.x, emergePos.y, emergePos.z);
				this.setDeltaMovement(Vec3.ZERO);
				this.setActionState(ACTION_BURROW_EMERGE);
				this.actionTimer = 0;
				this.triggerAnim("action_controller", "burrow_emerge");
			}
		} else if (action == ACTION_BURROW_EMERGE) {
			// Beat 3: explosive surface ambush (4.5b AoE, velocity Y +0.75, 3s burn, ZERO block destruction!)
			this.getNavigation().stop();
			this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);
			if (tick == 4) {
				executeBurrowEmergeAmbush(sl);
			}
			if (tick >= BURROW_EMERGE_TICKS) {
				finishAction(12);
			}
		}
	}

	// =========================================================================
	// SKILL 1: GOLD-CRUSHING PINCER CLAMP (REACH 3.8-4.2b + BRIEF SHIELD DISABLE)
	// =========================================================================
	private void executePincerClamp(ServerLevel sl) {
		float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
		AABB box = this.getBoundingBox().inflate(4.4, 1.6, 4.4);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			e != this && e.isAlive() && !e.isSpectator() && !(e instanceof GildedScorpionEntity)
		);

		for (LivingEntity victim : victims) {
			Vec3 toVictim = victim.position().subtract(this.position());
			Vec3 flat = new Vec3(toVictim.x, 0.0, toVictim.z);
			double dist = flat.length();
			if (dist > 4.5) {
				continue;
			}
			double dot = dist > 1e-4 ? flat.normalize().dot(fwd) : 1.0;
			if (dot >= 0.25 || dist <= 2.4) {
				// Heavy pincer crunch briefly disables blocking shields & wears shield durability
				if (victim instanceof Player player && player.isBlocking()) {
					ItemStack shield = player.getUseItem();
					if (!shield.isEmpty()) {
						EquipmentSlot slot = (player.getUsedItemHand() == InteractionHand.MAIN_HAND)
							? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
						shield.hurtAndBreak(5, player, slot);
						player.getCooldowns().addCooldown(shield.getItem(), 40);
						player.stopUsingItem();
						sl.broadcastEntityEvent(player, (byte) 30);
						sl.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BREAK, this.getSoundSource(), 1.1f, 0.85f);
					}
				}
				if (victim.hurt(this.damageSources().mobAttack(this), dmg)) {
					Vec3 push = dist > 1e-4 ? flat.normalize() : fwd;
					victim.push(push.x * 0.62, 0.22, push.z * 0.62);
					victim.hurtMarked = true;
				}
			}
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.ANVIL_PLACE, this.getSoundSource(), 1.15f, 0.82f);
		double px = this.getX() + fwd.x * 2.8;
		double pz = this.getZ() + fwd.z * 2.8;
		sl.sendParticles(BRIGHT_GOLD_DUST, px, this.getY() + 1.0, pz, 14, 0.6, 0.35, 0.6, 0.05);
		sl.sendParticles(ParticleTypes.CRIT, px, this.getY() + 1.0, pz, 10, 0.5, 0.3, 0.5, 0.12);
	}

	// =========================================================================
	// SKILL 2: MOLTEN STINGER SHOT (3-BOLT FAN: 0°, -14°, +14°)
	// =========================================================================
	private void executeMoltenStingerVolley(ServerLevel sl, @Nullable LivingEntity target) {
		float bodyYawRad = this.yBodyRot * Mth.DEG_TO_RAD;
		double fwdX = -Math.sin(bodyYawRad);
		double fwdZ = Math.cos(bodyYawRad);

		// Originate from the glowing stinger tip hovering above the carapace (~Y + 2.65)
		double ox = this.getX() + fwdX * 0.25;
		double oy = this.getY() + 2.65;
		double oz = this.getZ() + fwdZ * 0.25;

		Vec3 aimVec;
		if (target != null && target.isAlive()) {
			aimVec = new Vec3(
				target.getX() - ox,
				(target.getY() + target.getBbHeight() * 0.45) - oy,
				target.getZ() - oz
			);
		} else {
			aimVec = new Vec3(fwdX, -0.08, fwdZ);
		}
		if (aimVec.lengthSqr() < 1e-4) {
			aimVec = new Vec3(fwdX, 0.0, fwdZ);
		}
		aimVec = aimVec.normalize();

		float[] spreadDegs = {0.0f, -14.0f, 14.0f};
		for (float deg : spreadDegs) {
			double rad = deg * Mth.DEG_TO_RAD;
			double cos = Math.cos(rad);
			double sin = Math.sin(rad);
			double rx = aimVec.x * cos - aimVec.z * sin;
			double rz = aimVec.x * sin + aimVec.z * cos;

			MoltenGoldProjectileEntity bolt = new MoltenGoldProjectileEntity(sl, this, MoltenGoldProjectileEntity.DEFAULT_DAMAGE);
			bolt.setPos(ox, oy, oz);
			bolt.shoot(rx, aimVec.y + 0.04, rz, 1.48f, 1.0f);
			sl.addFreshEntity(bolt);
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.BLAZE_SHOOT, this.getSoundSource(), 1.4f, 0.85f);
		sl.sendParticles(ParticleTypes.FLAME, ox, oy, oz, 18, 0.35, 0.35, 0.35, 0.09);
		sl.sendParticles(BRIGHT_GOLD_DUST, ox, oy, oz, 16, 0.4, 0.35, 0.4, 0.06);
	}

	// =========================================================================
	// SKILL 3: TERRACOTTA SLAM (9.0-BLOCK 55° CONE SHOCKWAVE + VELOCITY Y +0.65)
	// =========================================================================
	private void spawnSlamTelegraphCone(ServerLevel sl, double progress) {
		// Physical kicking golden sand & terracotta chunks rolling forward across the cone (no magic glow lines!)
		double maxR = 2.0 + 7.0 * progress;
		for (int i = 0; i < 9; i++) {
			double frac = (i / 8.0) - 0.5; // -0.5..+0.5 across 55° cone (±27.5°)
			float angRad = (this.lockedSlamYawDeg + (float) (frac * 55.0)) * Mth.DEG_TO_RAD;
			double r = 1.6 + this.random.nextDouble() * (maxR - 1.4);
			double px = this.getX() - Math.sin(angRad) * r;
			double pz = this.getZ() + Math.cos(angRad) * r;
			sl.sendParticles(DESERT_SAND_PARTICLE, px, this.getY() + 0.22, pz, 3, 0.24, 0.14, 0.24, 0.06);
			if (i % 2 == 0) {
				sl.sendParticles(RED_TERRACOTTA_PARTICLE, px, this.getY() + 0.20, pz, 2, 0.20, 0.12, 0.20, 0.05);
			}
		}
	}

	private void executeTerracottaSlamWave(ServerLevel sl, int waveStep) {
		double bandMin = 1.0 + (waveStep - 1) * 1.15;
		double bandMax = Math.min(9.2, bandMin + 1.6);
		double ringRadius = (bandMin + bandMax) * 0.5;
		float halfConeCos = (float) Math.cos(27.5 * Mth.DEG_TO_RAD); // 55° cone total width
		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.lockedSlamYawDeg).normalize();

		// Physical erupting terracotta & golden desert sand plumes + metallic sparks across the cone!
		int samples = 6 + waveStep;
		for (int i = 0; i < samples; i++) {
			double frac = samples > 1 ? ((double) i / (samples - 1)) - 0.5 : 0.0;
			float angRad = (this.lockedSlamYawDeg + (float) (frac * 55.0)) * Mth.DEG_TO_RAD;
			double px = this.getX() - Math.sin(angRad) * ringRadius;
			double pz = this.getZ() + Math.cos(angRad) * ringRadius;
			sl.sendParticles(RED_TERRACOTTA_PARTICLE, px, this.getY() + 0.55, pz, 6, 0.28, 0.55, 0.28, 0.16);
			sl.sendParticles(DESERT_SAND_PARTICLE, px, this.getY() + 0.45, pz, 6, 0.30, 0.45, 0.30, 0.14);
			if (i % 2 == 0) {
				sl.sendParticles(ParticleTypes.CRIT, px, this.getY() + 0.70, pz, 2, 0.20, 0.35, 0.20, 0.16);
			}
		}
		if (waveStep % 2 == 1) {
			sl.playSound(null, this.blockPosition(), SoundEvents.STONE_BREAK, this.getSoundSource(), 1.1f, 0.72f);
		}

		AABB box = this.getBoundingBox().inflate(9.5, 2.8, 9.5);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			e != this && e.isAlive() && !e.isSpectator()
				&& !(e instanceof GildedScorpionEntity)
				&& !this.slamHitEntities.contains(e.getUUID())
		);

		for (LivingEntity victim : victims) {
			if (Math.abs(victim.getY() - this.getY()) > 2.6) {
				continue;
			}
			Vec3 toV = victim.position().subtract(this.position());
			Vec3 flat = new Vec3(toV.x, 0.0, toV.z);
			double dist = flat.length();
			if (dist < bandMin - 0.8 || dist > bandMax + 0.6) {
				continue;
			}
			double dot = dist > 1e-4 ? flat.normalize().dot(fwd) : 1.0;
			if (dot >= halfConeCos || dist <= 2.4) {
				this.slamHitEntities.add(victim.getUUID());
				if (victim.hurt(this.damageSources().mobAttack(this), 20.0f)) {
					Vec3 away = dist > 1e-4 ? flat.normalize() : fwd;
					Vec3 cur = victim.getDeltaMovement();
					victim.setDeltaMovement(cur.x + away.x * 0.55, Math.max(cur.y, 0.0) + 0.65, cur.z + away.z * 0.55);
					victim.hurtMarked = true;
				}
			}
		}
	}

	// =========================================================================
	// SKILL 4: BADLANDS BURROW (SAFE SUBTERRANEAN AMBUSH + 4.5b ERUPTION)
	// =========================================================================
	private void tickBurrowTravel(ServerLevel sl, @Nullable LivingEntity target, int tick) {
		this.getNavigation().stop();

		// Move safely along X/Z toward target while locked at burrowAnchorY and strictly clamped inside arena
		if (target != null && target.isAlive()) {
			double dx = target.getX() - this.getX();
			double dz = target.getZ() - this.getZ();
			double flatDist = Math.hypot(dx, dz);
			if (flatDist > 1.2) {
				double step = Math.min(0.45, flatDist);
				double nx = this.getX() + (dx / flatDist) * step;
				double nz = this.getZ() + (dz / flatDist) * step;

				if (this.hasArena) {
					nx = Mth.clamp(nx, this.arenaMin.getX() + 2.5, this.arenaMax.getX() - 1.5);
					nz = Mth.clamp(nz, this.arenaMin.getZ() + 2.5, this.arenaMax.getZ() - 1.5);
				}

				// Verify target column has a solid floor below burrowAnchorY so boss never tunnels over void
				BlockPos floorBelow = BlockPos.containing(nx, this.burrowAnchorY - 0.5, nz);
				if (sl.getBlockState(floorBelow).blocksMotion() || sl.getBlockState(floorBelow.below()).blocksMotion()) {
					float moveYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
					this.setPos(nx, this.burrowAnchorY, nz);
					this.setYRot(moveYaw);
					this.yBodyRot = moveYaw;
				}
			}
		}
		this.setDeltaMovement(Vec3.ZERO);

		// Telegraph path along surface with red sand, red terracotta debris, and molten gold sparks
		sl.sendParticles(RED_SAND_PARTICLE, this.getX(), this.burrowAnchorY + 0.25, this.getZ(), 10, 0.85, 0.25, 0.85, 0.08);
		sl.sendParticles(RED_TERRACOTTA_PARTICLE, this.getX(), this.burrowAnchorY + 0.30, this.getZ(), 8, 0.75, 0.25, 0.75, 0.08);
		if (tick % 2 == 0) {
			sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.burrowAnchorY + 0.35, this.getZ(), 4, 0.65, 0.20, 0.65, 0.04);
			sl.sendParticles(BRIGHT_GOLD_DUST, this.getX(), this.burrowAnchorY + 0.45, this.getZ(), 5, 0.7, 0.25, 0.7, 0.04);
		}
		if (tick % 4 == 0) {
			sl.playSound(null, this.blockPosition(), SoundEvents.SAND_STEP, this.getSoundSource(), 1.3f, 0.62f);
		}
	}

	private Vec3 resolveSafeEmergePos(ServerLevel sl, double x, double baseY, double z) {
		double cx = x;
		double cz = z;
		if (this.hasArena) {
			cx = Mth.clamp(cx, this.arenaMin.getX() + 2.5, this.arenaMax.getX() - 1.5);
			cz = Mth.clamp(cz, this.arenaMin.getZ() + 2.5, this.arenaMax.getZ() - 1.5);
		}
		int bx = Mth.floor(cx);
		int bz = Mth.floor(cz);
		int by = Mth.floor(baseY);
		int[] dyOrder = {0, 1, -1, 2};
		for (int dy : dyOrder) {
			BlockPos feet = new BlockPos(bx, by + dy, bz);
			if (sl.getBlockState(feet.below()).blocksMotion()
				&& !sl.getBlockState(feet).blocksMotion()
				&& !sl.getBlockState(feet.above()).blocksMotion()
				&& !sl.getBlockState(feet.above(2)).blocksMotion()) {
				return new Vec3(cx, feet.getY(), cz);
			}
		}
		if (this.hasArena && !this.homePos.equals(BlockPos.ZERO)) {
			return new Vec3(this.homePos.getX() + 0.5, this.homePos.getY(), this.homePos.getZ() + 0.5);
		}
		return new Vec3(cx, baseY, cz);
	}

	private void executeBurrowEmergeAmbush(ServerLevel sl) {
		double radius = 4.5;
		AABB box = this.getBoundingBox().inflate(radius, 3.0, radius);
		List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			e != this && e.isAlive() && !e.isSpectator() && !(e instanceof GildedScorpionEntity)
		);

		for (LivingEntity victim : victims) {
			if (victim.distanceToSqr(this) <= (radius + 0.8) * (radius + 0.8)) {
				if (victim.hurt(this.damageSources().mobAttack(this), 21.0f)) {
					Vec3 away = victim.position().subtract(this.position());
					Vec3 flat = new Vec3(away.x, 0.0, away.z);
					if (flat.lengthSqr() > 1e-4) {
						flat = flat.normalize();
					}
					Vec3 cur = victim.getDeltaMovement();
					victim.setDeltaMovement(cur.x + flat.x * 0.70, Math.max(cur.y, 0.0) + 0.75, cur.z + flat.z * 0.70);
					victim.hurtMarked = true;
					victim.igniteForSeconds(3.0f);
				}
			}
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), this.getSoundSource(), 1.4f, 0.72f);
		sl.playSound(null, this.blockPosition(), SoundEvents.RAVAGER_ROAR, this.getSoundSource(), 1.35f, 0.68f);
		sl.playSound(null, this.blockPosition(), SoundEvents.BLAZE_SHOOT, this.getSoundSource(), 1.25f, 0.75f);

		sl.sendParticles(RED_TERRACOTTA_PARTICLE, this.getX(), this.getY() + 0.55, this.getZ(), 54, 2.6, 0.75, 2.6, 0.24);
		sl.sendParticles(DESERT_SAND_PARTICLE, this.getX(), this.getY() + 0.45, this.getZ(), 48, 2.8, 0.60, 2.8, 0.20);
		sl.sendParticles(RED_SAND_PARTICLE, this.getX(), this.getY() + 0.40, this.getZ(), 32, 2.4, 0.55, 2.4, 0.18);
		sl.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY() + 0.95, this.getZ(), 20, 1.8, 0.65, 1.8, 0.24);
	}

	// =========================================================================
	// AI COMBAT GOAL (4-SKILL PRIORITY & GLOBAL LOCK)
	// =========================================================================
	private static final class GildedScorpionCombatGoal extends Goal {
		private final GildedScorpionEntity boss;
		private int repathTicks = 0;

		private GildedScorpionCombatGoal(GildedScorpionEntity boss) {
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

			if (this.boss.getActionState() != ACTION_NONE) {
				return;
			}

			this.boss.getLookControl().setLookAt(target, 30.0f, 20.0f);
			double distSq = this.boss.distanceToSqr(target);

			if (this.boss.globalSkillLockTicks <= 0) {
				// Priority 1: Badlands Burrow Ambush (CD 360-440t; prioritized at > 8.0b or against kiting pokes)
				boolean kitingRange = distSq > 8.0 * 8.0 && distSq <= 24.0 * 24.0;
				boolean rangedPoke = this.boss.rangedPokeMemoryTicks > 0 && distSq > 6.5 * 6.5;
				if (this.boss.burrowCooldown <= 0 && (kitingRange || rangedPoke)) {
					this.boss.burrowCooldown = 360 + this.boss.random.nextInt(81);
					this.boss.rangedPokeMemoryTicks = 0;
					this.boss.startAction(ACTION_BURROW_DOWN, "burrow_down");
					return;
				}

				// Priority 2: Terracotta Slam Cone (CD 240-280t; close range <= 7.0b)
				if (this.boss.slamCooldown <= 0 && distSq <= 7.0 * 7.0) {
					this.boss.slamCooldown = 240 + this.boss.random.nextInt(41);
					this.boss.pincerCooldown = Math.max(this.boss.pincerCooldown, 28);
					this.boss.startAction(ACTION_TERRACOTTA_SLAM, "terracotta_slam");
					return;
				}

				// Priority 3: Molten Stinger Shot 3-bolt fan (CD 180-220t; 6.0..18.0b with LoS)
				if (this.boss.stingerShotCooldown <= 0
					&& distSq >= 6.0 * 6.0 && distSq <= 18.0 * 18.0
					&& this.boss.hasLineOfSight(target)) {
					this.boss.stingerShotCooldown = 180 + this.boss.random.nextInt(41);
					this.boss.startAction(ACTION_STINGER_SHOT, "stinger_shot");
					return;
				}

				// Priority 4: Gold-Crushing Pincer Clamp (melee reach <= 4.2b)
				if (this.boss.pincerCooldown <= 0 && distSq <= 4.2 * 4.2) {
					this.boss.pincerCooldown = 26 + this.boss.random.nextInt(7);
					this.boss.startAction(ACTION_PINCER, "attack_pincer");
					return;
				}
			}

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
		return SoundEvents.SPIDER_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource damageSource) {
		return SoundEvents.IRON_GOLEM_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.RAVAGER_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 0.56f;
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
			if (action != ACTION_NONE) {
				return PlayState.STOP;
			}
			if (state.isMoving()) {
				return state.setAndContinue(ANIM_WALK);
			}
			return state.setAndContinue(ANIM_IDLE);
		}));

		controllers.add(new AnimationController<>(this, "action_controller", 2, state -> PlayState.STOP)
			.triggerableAnim("attack_pincer", ANIM_PINCER)
			.triggerableAnim("stinger_shot", ANIM_STINGER_SHOT)
			.triggerableAnim("terracotta_slam", ANIM_TERRACOTTA_SLAM)
			.triggerableAnim("burrow_down", ANIM_BURROW_DOWN)
			.triggerableAnim("burrow_emerge", ANIM_BURROW_EMERGE));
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


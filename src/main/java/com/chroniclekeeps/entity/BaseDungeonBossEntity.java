package com.chroniclekeeps.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Standardized base class for all Chronicle Keeps dungeon &amp; world sovereign bosses
 * ({@code ice_tiger_boss}, {@code jungle_sentinel}, {@code cathedral_king}, {@code poseidon}, {@code wyther_boss}).
 *
 * <p>Enforces three core architectural invariants across every boss in the mod:</p>
 * <ol>
 *   <li><b>Single Anti-Leak {@link ServerBossEvent}:</b> strictly ONE {@code bossBar} instance created in the
 *       constructor (never re-instantiated in tick loops). Suppresses vanilla {@code startSeenByPlayer()}
 *       tracking-range leaks (which otherwise push boss bars 256 blocks through walls) and reveals the bar
 *       ONLY when a player enters the Boss Room bounding box OR stands within {@code 16.0} blocks with direct
 *       Line of Sight or active combat aggro. Immediately removes the bar beyond {@code 20.0} blocks, on player
 *       death/spectator, or upon Boss death/removal.</li>
 *   <li><b>Strict Head Rotation Clamping:</b> overrides {@link #getMaxHeadYRot()} to {@code 50°} and
 *       {@link #getMaxHeadXRot()} to {@code 30°} so vanilla {@code BodyRotationControl} rotates the torso
 *       instead of twisting the neck backwards.</li>
 *   <li><b>Persistent {@code WasSpawned} Tag:</b> tracks structure-originated bosses with {@code WasSpawned: 1b}
 *       for cross-restart auditability and duplication prevention.</li>
 * </ol>
 */
public abstract class BaseDungeonBossEntity extends Monster {
	public static final double BOSS_BAR_ENTER_RANGE = 16.0;
	public static final double BOSS_BAR_EXIT_RANGE  = 20.0;
	public static final int MAX_HEAD_YAW_DEG        = 50;
	public static final int MAX_HEAD_PITCH_DEG      = 30;

	/** Single authoritative BossBar instance initialized strictly once per boss entity. */
	protected final ServerBossEvent bossBar;

	private float lastSyncedBossBarProgress = -1.0f;
	private boolean wasSpawnedFromStructure = false;

	protected BaseDungeonBossEntity(
		EntityType<? extends Monster> entityType,
		Level level,
		Component bossBarTitle,
		BossEvent.BossBarColor color,
		BossEvent.BossBarOverlay overlay,
		boolean darkenScreen
	) {
		super(entityType, level);
		this.bossBar = (ServerBossEvent) new ServerBossEvent(bossBarTitle, color, overlay)
			.setDarkenScreen(darkenScreen);
	}

	/**
	 * Optional Boss Room bounding box (e.g. Frozen Keep / Jungle Ziggurat {@code room_boss.nbt}).
	 * When non-null, any alive non-spectator player physically inside this chamber sees the BossBar.
	 */
	@Nullable
	protected AABB getBossBarArenaBox() {
		return null;
	}

	/** Customizable BossBar enter radius (defaults to 16.0 blocks for all existing bosses). */
	protected double getBossBarEnterRange() {
		return BOSS_BAR_ENTER_RANGE;
	}

	/** Customizable BossBar exit radius (defaults to 20.0 blocks for all existing bosses). */
	protected double getBossBarExitRange() {
		return BOSS_BAR_EXIT_RANGE;
	}

	/**
	 * Marks this boss as spawned by an authoritative worldgen structure / marker processor
	 * ({@code WasSpawned: 1b} persisted in NBT).
	 */
	public void markStructureSpawned() {
		this.wasSpawnedFromStructure = true;
	}

	public boolean wasSpawnedFromStructure() {
		return this.wasSpawnedFromStructure;
	}

	// =========================================================================
	// STRICT HEAD / NECK ROTATION LIMITS (ZERO 360° BACKWARD NECK TWISTING)
	// =========================================================================
	@Override
	public int getMaxHeadYRot() {
		return MAX_HEAD_YAW_DEG;
	}

	@Override
	public int getMaxHeadXRot() {
		return MAX_HEAD_PITCH_DEG;
	}

	// =========================================================================
	// SINGLE-INSTANCE ANTI-LEAK SERVER BOSSBAR LIFECYCLE
	// =========================================================================
	@Override
	public void startSeenByPlayer(ServerPlayer player) {
		super.startSeenByPlayer(player);
		// Intentionally DO NOT call bossBar.addPlayer(player) here!
		// Tracking distance is up to 256 blocks through solid walls; visibility is strictly gated in syncBossBar().
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		this.bossBar.removePlayer(player);
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		syncBossBar();
	}

	/**
	 * Synchronizes BossBar progress &amp; player membership using strict proximity + LineOfSight/Combat/Arena rules.
	 */
	protected final void syncBossBar() {
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}
		if (!this.isAlive()) {
			this.bossBar.removeAllPlayers();
			return;
		}

		float progress = Mth.clamp(this.getHealth() / Math.max(1.0f, this.getMaxHealth()), 0.0f, 1.0f);
		if (Math.abs(progress - this.lastSyncedBossBarProgress) > 0.002f) {
			this.bossBar.setProgress(progress);
			this.lastSyncedBossBarProgress = progress;
		}

		if (this.tickCount % 5 != 0) {
			return;
		}

		double enterR = this.getBossBarEnterRange();
		double exitR  = this.getBossBarExitRange();
		double enterDistSq = enterR * enterR;
		double exitDistSq  = exitR * exitR;
		AABB arenaBox = this.getBossBarArenaBox();
		boolean engaged = this.getTarget() != null && this.getTarget().isAlive();

		// 1. Add eligible players strictly within Boss Room OR <= 16.0 blocks with LineOfSight / active aggro
		for (ServerPlayer player : sl.players()) {
			if (!player.isAlive() || player.isSpectator()) {
				continue;
			}
			if (this.bossBar.getPlayers().contains(player)) {
				continue;
			}

			boolean inArena = arenaBox != null && arenaBox.contains(player.position());
			double distSq = player.distanceToSqr(this);
			boolean within16 = distSq <= enterDistSq;

			boolean shouldShow = inArena
				|| (within16 && (this.hasLineOfSight(player) || engaged));

			if (shouldShow) {
				this.bossBar.addPlayer(player);
			}
		}

		// 2. Immediately prune dead, spectator, cross-dimension, or > 20.0-block / out-of-sight players
		List<ServerPlayer> toRemove = new ArrayList<>();
		for (ServerPlayer existing : this.bossBar.getPlayers()) {
			if (!existing.isAlive() || existing.isSpectator() || existing.level() != sl) {
				toRemove.add(existing);
				continue;
			}
			boolean inArena = arenaBox != null && arenaBox.contains(existing.position());
			if (inArena) {
				continue;
			}
			double distSq = existing.distanceToSqr(this);
			if (distSq > exitDistSq || (!engaged && !this.hasLineOfSight(existing))) {
				toRemove.add(existing);
			}
		}
		for (ServerPlayer p : toRemove) {
			this.bossBar.removePlayer(p);
		}
	}

	@Override
	public void die(DamageSource source) {
		this.bossBar.removeAllPlayers();
		super.die(source);
	}

	@Override
	public void remove(RemovalReason reason) {
		this.bossBar.removeAllPlayers();
		super.remove(reason);
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return false;
	}

	@Override
	public boolean isPersistenceRequired() {
		return true;
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean("WasSpawned", this.wasSpawnedFromStructure);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.wasSpawnedFromStructure = tag.getBoolean("WasSpawned");
	}
}


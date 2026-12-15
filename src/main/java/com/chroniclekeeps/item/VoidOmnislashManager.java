package com.chroniclekeeps.item;

import com.chroniclekeeps.entity.CryptMawSoulHoundEntity;
import com.chroniclekeeps.entity.WarpedVoidMantisRiftSlashEntity;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 100% Server-Side Orchestrator for {@link WarpedVoidMantisKusarigamaItem}'s active skill
 * <b>Tàn Ảnh Loạn Trảm (Void-Blink Omnislash)</b>:
 *
 * <ul>
 *   <li><b>Safe Dash Invulnerability ({@code 0.65s} = {@code 13} ticks):</b> Handled cleanly through
 *       {@link ServerLivingEntityEvents#ALLOW_DAMAGE} (never touches {@code player.setInvulnerable(true)},
 *       never blocks {@code OUT_OF_WORLD} / {@code GENERIC_KILL} / {@code BYPASSES_INVULNERABILITY}).</li>
 *   <li><b>4-Step Blink Slash ({@code ticks 0, 3, 6, 9}):</b> Scans valid living foes in {@code 9.0} blocks,
 *       alternating across multiple enemies or circling a single Boss across 4 opposite diagonal angles
 *       ({@code ~2.1–2.4b} radius, {@code +105°..+130°} angular sweep) with {@code findSafeBlinkPos} wall-safe
 *       headroom verification, {@code 4.5f} slash+Void damage, {@code SLOWNESS II (1.5s)}, passive Void Rift
 *       Mark stacking, aerial dash trail particles, rising-pitch teleport + sweep audio, and 4 diagonally-angled
 *       3D {@link WarpedVoidMantisRiftSlashEntity} cuts.</li>
 *   <li><b>Synchronized Delayed Shatter ({@code tick 15}, {@code 0.3s} after step 3):</b> Detonates all 4
 *       hovering 3D rift slashes simultaneously for {@code 6.0f} AoE Void magic damage in {@code 3.0b}
 *       (deduplicated per target via {@code Set<UUID>}, {@code +2.0f} bonus vs Rift-Marked foes -> {@code 24–26f}
 *       single-target burst) and grants the caster {@code SPEED II (2.0s)}.</li>
 *   <li><b>No-Target Fallback:</b> Smooth 1-step forward blink up to {@code 6.5b} leaving 1 3D rift slash along
 *       the dash line and refunding {@code 50%} cooldown ({@code 4.75s}).</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaks,
 *       ZERO fire/block placement, ZERO 2D floor magic circles.</li>
 * </ul>
 */
public final class VoidOmnislashManager {
	public static final double SCAN_RADIUS_BLOCKS        = 9.0;
	public static final double FALLBACK_DASH_BLOCKS      = 6.5;
	public static final int TOTAL_SLASH_STEPS            = 4;
	public static final int STEP_INTERVAL_TICKS          = 3;   // ticks 0, 3, 6, 9 (0.15s spacing)
	public static final int INVULN_DURATION_TICKS        = 13;  // 0.65s safe dash invulnerability
	public static final int SHATTER_TICK                 = 15;  // 0.30s (6 ticks) after step 3 (tick 9)
	public static final float STEP_SLASH_DAMAGE          = 4.5f;
	public static final int STEP_SLOWNESS_TICKS          = 30;  // 1.5s Slowness II
	public static final double SHATTER_RADIUS_BLOCKS     = 3.0;
	public static final float SHATTER_BASE_DAMAGE        = 6.0f;
	public static final float SHATTER_MARKED_BONUS       = 2.0f;
	public static final int FINISHER_SPEED_TICKS         = 40;  // 2.0s Speed II

	// 4 distinct 3D diagonal slash angles (/, \, tilted horizontal, steep reverse diagonal)
	private static final float[] SLASH_YAW_OFFSETS       = {  0.0f,  24.0f, -20.0f,  38.0f };
	private static final float[] SLASH_PITCHES           = { 12.0f, -14.0f,  24.0f, -18.0f };
	private static final float[] SLASH_ROLLS             = { 38.0f, -42.0f,  14.0f, -58.0f };
	private static final double[] SLASH_Y_OFFSETS        = {  0.14,  -0.12,   0.04,  -0.18 };
	private static final float[] STEP_TELEPORT_PITCHES   = { 1.15f,  1.30f,  1.45f,  1.60f };
	private static final double[] SINGLE_ANGLE_DELTAS    = { 108.0,  118.0,  126.0,  112.0 };

	private static final class OmnislashSession {
		final UUID playerUuid;
		final ResourceKey<Level> dimension;
		final InteractionHand hand;
		final WarpedVoidMantisKusarigamaItem item;
		final Set<UUID> visitedThisCycle = new HashSet<>();
		final List<WarpedVoidMantisRiftSlashEntity> spawnedSlashes = new ArrayList<>(4);
		final List<Vec3> slashCenters = new ArrayList<>(4);

		Vec3 combatCenter;
		@Nullable
		UUID lockedFirstTargetId;
		double currentOrbitAngleDeg;
		int elapsedTicks = 0;
		int nextStep = 0;

		OmnislashSession(
			UUID playerUuid,
			ResourceKey<Level> dimension,
			InteractionHand hand,
			WarpedVoidMantisKusarigamaItem item,
			Vec3 combatCenter,
			@Nullable UUID lockedFirstTargetId,
			double initialOrbitAngleDeg
		) {
			this.playerUuid = playerUuid;
			this.dimension = dimension;
			this.hand = hand;
			this.item = item;
			this.combatCenter = combatCenter;
			this.lockedFirstTargetId = lockedFirstTargetId;
			this.currentOrbitAngleDeg = initialOrbitAngleDeg;
		}
	}

	private static final Map<UUID, OmnislashSession> ACTIVE_SESSIONS = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> DASH_INVULN_UNTIL_TICK = new ConcurrentHashMap<>();
	private static boolean registered = false;

	private VoidOmnislashManager() {
	}

	public static void registerServerEvents() {
		if (registered) {
			return;
		}
		registered = true;

		ServerTickEvents.END_SERVER_TICK.register(VoidOmnislashManager::tickServer);

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			if (handler != null && handler.getPlayer() != null) {
				clearPlayerState(handler.getPlayer().getUUID());
			}
		});

		// Safe dash invulnerability (0.65s = 13t): blocks combat damage during Omnislash without setInvulnerable(true),
		// strictly excluding OUT_OF_WORLD / GENERIC_KILL / BYPASSES_INVULNERABILITY!
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (entity instanceof ServerPlayer player) {
				Long until = DASH_INVULN_UNTIL_TICK.get(player.getUUID());
				if (until != null) {
					long now = player.server.overworld().getGameTime();
					if (now <= until) {
						if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
							|| source.is(DamageTypes.FELL_OUT_OF_WORLD)
							|| source.is(DamageTypes.GENERIC_KILL)) {
							return true;
						}
						player.resetFallDistance();
						return false;
					}
					DASH_INVULN_UNTIL_TICK.remove(player.getUUID());
				}
			}
			return true;
		});
	}

	public static boolean isPlayerDashProtected(Player player) {
		if (!(player.level() instanceof ServerLevel sl)) {
			return false;
		}
		Long until = DASH_INVULN_UNTIL_TICK.get(player.getUUID());
		return until != null && sl.getServer().overworld().getGameTime() <= until;
	}

	public static boolean hasActiveSession(UUID playerUuid) {
		return ACTIVE_SESSIONS.containsKey(playerUuid);
	}

	public static void clearPlayerState(UUID playerUuid) {
		OmnislashSession removed = ACTIVE_SESSIONS.remove(playerUuid);
		DASH_INVULN_UNTIL_TICK.remove(playerUuid);
		if (removed != null) {
			for (WarpedVoidMantisRiftSlashEntity slash : removed.spawnedSlashes) {
				if (slash != null && !slash.isRemoved()) {
					slash.triggerShatter();
				}
			}
		}
	}

	/**
	 * Starts <b>Tàn Ảnh Loạn Trảm (Void-Blink Omnislash)</b> or executes the smooth 1-step forward blink
	 * fallback when zero valid enemies exist within {@code 9.0} blocks.
	 *
	 * @return {@code true} if the cast succeeded (either full 4-step combo or fallback blink).
	 */
	public static boolean startOmnislash(
		ServerLevel sl,
		ServerPlayer player,
		ItemStack stack,
		InteractionHand hand,
		WarpedVoidMantisKusarigamaItem item
	) {
		UUID playerId = player.getUUID();
		if (ACTIVE_SESSIONS.containsKey(playerId)) {
			return false;
		}

		long now = sl.getServer().overworld().getGameTime();
		List<LivingEntity> nearbyEnemies = scanValidEnemies(sl, player, player.position(), SCAN_RADIUS_BLOCKS);

		if (nearbyEnemies.isEmpty()) {
			executeFallbackForwardBlink(sl, player, stack, hand, item, now);
			return true;
		}

		// Prioritize enemy closest to the player's look vector as the dramatic opener
		LivingEntity opener = pickOpenerTarget(player, nearbyEnemies);
		double initAngleDeg = Math.toDegrees(Math.atan2(
			player.getZ() - opener.getZ(),
			player.getX() - opener.getX()
		));

		OmnislashSession session = new OmnislashSession(
			playerId,
			sl.dimension(),
			hand,
			item,
			opener.position(),
			opener.getUUID(),
			initAngleDeg
		);

		ACTIVE_SESSIONS.put(playerId, session);
		DASH_INVULN_UNTIL_TICK.put(playerId, now + INVULN_DURATION_TICKS);
		WarpedVoidMantisKusarigamaItem.grantFallImmunity(player, SHATTER_TICK + 16);
		player.getCooldowns().addCooldown(item, WarpedVoidMantisKusarigamaItem.SKILL_COOLDOWN_TICKS);

		// Execute Step 0 immediately on cast tick (zero-latency feel!)
		executeOmnislashStep(sl, player, session, 0);
		session.nextStep = 1;
		return true;
	}

	private static void tickServer(MinecraftServer server) {
		long now = server.overworld().getGameTime();
		if (!DASH_INVULN_UNTIL_TICK.isEmpty()) {
			DASH_INVULN_UNTIL_TICK.entrySet().removeIf(e -> now > e.getValue());
		}

		if (ACTIVE_SESSIONS.isEmpty()) {
			return;
		}

		Iterator<Map.Entry<UUID, OmnislashSession>> it = ACTIVE_SESSIONS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, OmnislashSession> entry = it.next();
			OmnislashSession session = entry.getValue();
			ServerPlayer player = server.getPlayerList().getPlayer(session.playerUuid);

			// Clean abort if player disconnected, died, or changed dimension
			if (player == null || !player.isAlive() || !player.level().dimension().equals(session.dimension)) {
				DASH_INVULN_UNTIL_TICK.remove(session.playerUuid);
				for (WarpedVoidMantisRiftSlashEntity slash : session.spawnedSlashes) {
					if (slash != null && !slash.isRemoved()) {
						slash.triggerShatter();
					}
				}
				it.remove();
				continue;
			}

			ServerLevel sl = player.serverLevel();
			session.elapsedTicks++;

			// Steps 1, 2, 3 execute cleanly at ticks 3, 6, 9 (0.15s apart)
			if (session.nextStep < TOTAL_SLASH_STEPS && session.elapsedTicks >= session.nextStep * STEP_INTERVAL_TICKS) {
				executeOmnislashStep(sl, player, session, session.nextStep);
				session.nextStep++;
			}

			// Tick 15 (0.3s = 6 ticks after step 3): synchronized detonation of all spawned 3D rift slashes!
			if (session.elapsedTicks >= SHATTER_TICK) {
				executeSynchronizedShatter(sl, player, session, now);
				it.remove();
			}
		}
	}

	/**
	 * Executes one blink-slash beat ({@code step = 0..3}): selects target (multi-target rotation or 4-corner
	 * Boss surround), teleports safely facing target, deals {@code 4.5f} damage, stacks passive Rift Mark,
	 * spawns 1 diagonally-angled 3D {@link WarpedVoidMantisRiftSlashEntity}, and emits aerial dash trail + SFX.
	 */
	private static void executeOmnislashStep(
		ServerLevel sl,
		ServerPlayer player,
		OmnislashSession session,
		int step
	) {
		LivingEntity target = selectStepTarget(sl, player, session, step);
		if (target == null || !target.isAlive()) {
			return;
		}

		Vec3 oldPos = player.position();
		Vec3 targetCenter = target.position().add(0.0, target.getBbHeight() * 0.52, 0.0);
		session.combatCenter = target.position();

		// Compute blink orbit angle: step 0 approaches opposite side (+108°), steps 1..3 sweep +112°..+126°
		session.currentOrbitAngleDeg = Mth.wrapDegrees(
			session.currentOrbitAngleDeg + SINGLE_ANGLE_DELTAS[step % SINGLE_ANGLE_DELTAS.length]
		);

		// Safe blink distance: ~2.1–2.4b around standard mobs; clears wide Boss hitboxes without clipping inside!
		double desiredRadius = Math.max(2.20, Math.min(2.40, target.getBbWidth() * 0.5 + 1.40));
		if (target.getBbWidth() > 2.0f) {
			desiredRadius = target.getBbWidth() * 0.5 + 1.45;
		}

		Vec3 blinkPos = findSafeBlinkPos(sl, player, target, session.currentOrbitAngleDeg, desiredRadius);

		// Face straight into the target's center mass from the landing eye height
		double eyeY = blinkPos.y + player.getEyeHeight();
		double dx = targetCenter.x - blinkPos.x;
		double dy = targetCenter.y - eyeY;
		double dz = targetCenter.z - blinkPos.z;
		double horiz = Math.hypot(dx, dz);
		float lookYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
		float lookPitch = (float) Mth.clamp(-(Mth.atan2(dy, Math.max(0.05, horiz)) * Mth.RAD_TO_DEG), -65.0, 65.0);

		// Safe teleport with fall reset
		player.resetFallDistance();
		player.setDeltaMovement(Vec3.ZERO);
		player.hurtMarked = true;
		player.teleportTo(sl, blinkPos.x, blinkPos.y, blinkPos.z, lookYaw, lookPitch);

		// Aerial dash trail connecting oldPos -> blinkPos (ZERO 2D floor circles!)
		spawnAerialDashTrail(sl, oldPos.add(0.0, 0.95, 0.0), blinkPos.add(0.0, 0.95, 0.0));

		// Reset i-frame briefly so all 4 rapid steps land cleanly on the same Boss!
		int prevInvuln = target.invulnerableTime;
		target.invulnerableTime = 0;
		target.hurt(sl.damageSources().playerAttack(player), STEP_SLASH_DAMAGE);
		target.invulnerableTime = Math.min(prevInvuln, 2);

		// Inflict SLOWNESS II (1.5s = 30 ticks)
		target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, STEP_SLOWNESS_TICKS, 1, false, true, true));

		// Stack / proc passive Răng Cưa Xé Không cleanly
		WarpedVoidMantisKusarigamaItem.applyPassiveRiftMarkAndProc(sl, target, player);

		// Trigger dual-kusarigama weapon swing animation
		ItemStack held = player.getItemInHand(session.hand);
		if (held.getItem() instanceof WarpedVoidMantisKusarigamaItem kusarigama) {
			kusarigama.triggerAttackSwing(sl, player, held);
		}
		player.swing(session.hand, true);

		// Spawn 1 dramatic 3D WarpedVoidMantisRiftSlashEntity slicing diagonally across target center
		Vec3 slashPos = targetCenter.add(0.0, SLASH_Y_OFFSETS[step % SLASH_Y_OFFSETS.length], 0.0);
		float slashYaw = Mth.wrapDegrees(lookYaw + SLASH_YAW_OFFSETS[step % SLASH_YAW_OFFSETS.length]);
		float slashPitch = SLASH_PITCHES[step % SLASH_PITCHES.length];
		float slashRoll = SLASH_ROLLS[step % SLASH_ROLLS.length];

		WarpedVoidMantisRiftSlashEntity slash = WarpedVoidMantisRiftSlashEntity.spawn(
			sl, slashPos, player.getUUID(), slashYaw, slashPitch, slashRoll, SHATTER_TICK + 10
		);
		session.spawnedSlashes.add(slash);
		session.slashCenters.add(slashPos);

		// Compact aerial impact sparks around the tear
		sl.sendParticles(ParticleTypes.REVERSE_PORTAL, slashPos.x, slashPos.y, slashPos.z, 8, 0.32, 0.28, 0.32, 0.08);
		sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, slashPos.x, slashPos.y, slashPos.z, 5, 0.28, 0.24, 0.28, 0.05);

		// Signature rising-pitch teleport + crisp blade sweep sound
		float telePitch = STEP_TELEPORT_PITCHES[Math.min(step, STEP_TELEPORT_PITCHES.length - 1)];
		sl.playSound(null, blinkPos.x, blinkPos.y + 1.0, blinkPos.z,
			SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.50f, telePitch);
		sl.playSound(null, slashPos.x, slashPos.y, slashPos.z,
			SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.85f, 1.35f);
	}

	/**
	 * Finale Beat ({@code tick 15}): Simultaneously detonates all spawned 3D rift slashes in a {@code 3.0b} AoE
	 * ({@code 6.0f} Void magic damage deduplicated per target + {@code +2.0f} bonus if Void-Rift Marked),
	 * grants {@code SPEED II (2.0s)} to the caster, and plays the crystalline dimensional shatter chord.
	 */
	private static void executeSynchronizedShatter(
		ServerLevel sl,
		ServerPlayer player,
		OmnislashSession session,
		long now
	) {
		Set<UUID> shatteredVictims = new HashSet<>();
		Vec3 audioAnchor = session.combatCenter;

		for (int i = 0; i < session.spawnedSlashes.size(); i++) {
			WarpedVoidMantisRiftSlashEntity slash = session.spawnedSlashes.get(i);
			Vec3 center = (slash != null && !slash.isRemoved())
				? slash.position()
				: session.slashCenters.get(i);
			audioAnchor = center;

			if (slash != null && !slash.isRemoved()) {
				slash.triggerShatter();
			}

			// Aerial Void shatter burst (ZERO 2D floor circles!)
			sl.sendParticles(ParticleTypes.REVERSE_PORTAL, center.x, center.y, center.z, 18, 0.65, 0.55, 0.65, 0.14);
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, center.x, center.y, center.z, 10, 0.55, 0.45, 0.55, 0.08);
			sl.sendParticles(ParticleTypes.PORTAL, center.x, center.y, center.z, 14, 0.70, 0.55, 0.70, 0.22);

			// 3.0-block AoE Void magic damage deduplicated via Set<UUID>
			List<LivingEntity> victims = scanValidEnemies(sl, player, center, SHATTER_RADIUS_BLOCKS);
			for (LivingEntity victim : victims) {
				if (!shatteredVictims.add(victim.getUUID())) {
					continue;
				}
				boolean hasMark = WarpedVoidMantisKusarigamaItem.hasActiveRiftMark(victim.getUUID(), now);
				float shatterDmg = SHATTER_BASE_DAMAGE + (hasMark ? SHATTER_MARKED_BONUS : 0.0f);

				victim.invulnerableTime = 0;
				victim.hurt(sl.damageSources().indirectMagic(player, player), shatterDmg);
			}
		}

		// Finisher agility buff: SPEED II for 2.0s (40 ticks)
		player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, FINISHER_SPEED_TICKS, 1, false, true, true));

		// Signature shattering glass + ender eye + crisp void implosion audio chord
		sl.playSound(null, audioAnchor.x, audioAnchor.y, audioAnchor.z,
			SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.95f, 0.70f);
		sl.playSound(null, audioAnchor.x, audioAnchor.y, audioAnchor.z,
			SoundEvents.ENDER_EYE_DEATH, SoundSource.PLAYERS, 0.95f, 1.00f);
		sl.playSound(null, audioAnchor.x, audioAnchor.y, audioAnchor.z,
			SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.55f, 1.35f);
	}

	/**
	 * Smooth Fallback when zero enemies exist within {@code 9.0} blocks:
	 * blinks forward up to {@code 6.5} blocks with solid-block collision safety, leaves 1 3D rift slash along
	 * the dash line, and refunds {@code 50%} cooldown ({@code 4.75s} = {@code 95} ticks).
	 */
	private static void executeFallbackForwardBlink(
		ServerLevel sl,
		ServerPlayer player,
		ItemStack stack,
		InteractionHand hand,
		WarpedVoidMantisKusarigamaItem item,
		long now
	) {
		Vec3 startPos = player.position();
		Vec3 rawLook = player.getLookAngle();
		// Keep forward dash agile while preventing accidental vertical burrowing into the ground
		Vec3 dashDir = new Vec3(rawLook.x, Mth.clamp(rawLook.y, -0.35, 0.45), rawLook.z);
		if (dashDir.lengthSqr() < 1.0E-4) {
			float rad = player.getYRot() * Mth.DEG_TO_RAD;
			dashDir = new Vec3(-Mth.sin(rad), 0.0, Mth.cos(rad));
		} else {
			dashDir = dashDir.normalize();
		}

		Vec3 destPos = startPos;
		// Walk outward in 0.4b steps so the player stops cleanly right before any solid wall
		double stepLen = 0.40;
		for (double d = stepLen; d <= FALLBACK_DASH_BLOCKS + 0.01; d += stepLen) {
			double dist = Math.min(d, FALLBACK_DASH_BLOCKS);
			Vec3 probe = startPos.add(dashDir.scale(dist));
			Vec3 safeAtDist = adjustVerticalSafeSpot(sl, player, probe);
			if (safeAtDist == null) {
				break;
			}
			destPos = safeAtDist;
		}

		DASH_INVULN_UNTIL_TICK.put(player.getUUID(), now + 8L);
		WarpedVoidMantisKusarigamaItem.grantFallImmunity(player, 24);
		player.getCooldowns().addCooldown(item, WarpedVoidMantisKusarigamaItem.FALLBACK_COOLDOWN_TICKS);

		player.resetFallDistance();
		player.setDeltaMovement(Vec3.ZERO);
		player.hurtMarked = true;
		player.teleportTo(sl, destPos.x, destPos.y, destPos.z, player.getYRot(), player.getXRot());

		spawnAerialDashTrail(sl, startPos.add(0.0, 0.95, 0.0), destPos.add(0.0, 0.95, 0.0));

		// Leave 1 diagonal 3D Rift Slash bisecting the midpoint of the dash path (auto-shatters after 8 ticks)
		Vec3 midPos = startPos.lerp(destPos, 0.52).add(0.0, 1.05, 0.0);
		WarpedVoidMantisRiftSlashEntity.spawn(
			sl, midPos, player.getUUID(),
			player.getYRot() + 18.0f, 10.0f, 34.0f, 8
		);

		item.triggerAttackSwing(sl, player, stack);
		player.swing(hand, true);

		sl.playSound(null, destPos.x, destPos.y + 1.0, destPos.z,
			SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.50f, 1.25f);
		sl.playSound(null, midPos.x, midPos.y, midPos.z,
			SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.80f, 1.35f);
	}

	@Nullable
	private static LivingEntity selectStepTarget(
		ServerLevel sl,
		ServerPlayer player,
		OmnislashSession session,
		int step
	) {
		if (step == 0 && session.lockedFirstTargetId != null) {
			if (sl.getEntity(session.lockedFirstTargetId) instanceof LivingEntity first
				&& isValidEnemy(first, player)) {
				session.visitedThisCycle.add(first.getUUID());
				return first;
			}
		}

		List<LivingEntity> candidates = scanValidEnemies(sl, player, session.combatCenter, SCAN_RADIUS_BLOCKS);
		if (candidates.isEmpty()) {
			candidates = scanValidEnemies(sl, player, player.position(), SCAN_RADIUS_BLOCKS);
		}
		if (candidates.isEmpty()) {
			return null;
		}
		if (candidates.size() == 1) {
			return candidates.get(0);
		}

		// Multi-target mode: cycle through distinct unvisited enemies first, wrapping cleanly when < 4 targets exist
		List<LivingEntity> unvisited = new ArrayList<>();
		for (LivingEntity e : candidates) {
			if (!session.visitedThisCycle.contains(e.getUUID())) {
				unvisited.add(e);
			}
		}
		if (unvisited.isEmpty()) {
			session.visitedThisCycle.clear();
			unvisited = candidates;
		}

		LivingEntity chosen = unvisited.stream()
			.min(Comparator.comparingDouble(e -> e.distanceToSqr(session.combatCenter)))
			.orElse(candidates.get(0));
		session.visitedThisCycle.add(chosen.getUUID());
		return chosen;
	}

	private static LivingEntity pickOpenerTarget(ServerPlayer player, List<LivingEntity> candidates) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle().normalize();

		LivingEntity best = candidates.get(0);
		double bestScore = Double.NEGATIVE_INFINITY;
		for (LivingEntity e : candidates) {
			Vec3 toTarget = e.position().add(0.0, e.getBbHeight() * 0.5, 0.0).subtract(eye);
			double dist = Math.max(0.1, toTarget.length());
			double alignment = toTarget.scale(1.0 / dist).dot(look); // -1..+1
			// Strong preference for enemy near crosshair, tie-broken smoothly by proximity
			double score = alignment * 4.0 - (dist * 0.14);
			if (score > bestScore) {
				bestScore = score;
				best = e;
			}
		}
		return best;
	}

	/**
	 * Wall-safe landing finder: checks 2 vertical blocks of non-colliding air at the desired blink corner,
	 * tries step-up/step-down for uneven terrain, shrinks radius if backed against a wall, and falls back to
	 * radial open faces around the target so the caster NEVER suffocates inside solid blocks.
	 */
	public static Vec3 findSafeBlinkPos(
		ServerLevel sl,
		ServerPlayer player,
		LivingEntity target,
		double preferredAngleDeg,
		double desiredRadius
	) {
		Vec3 tPos = target.position();
		double[] radiusFactors = { 1.0, 0.78, 0.56 };
		double[] angleOffsets  = { 0.0, 35.0, -35.0, 75.0, -75.0, 120.0, -120.0, 180.0 };

		for (double angleOff : angleOffsets) {
			double rad = Math.toRadians(preferredAngleDeg + angleOff);
			double cos = Math.cos(rad);
			double sin = Math.sin(rad);
			for (double rf : radiusFactors) {
				double r = Math.max(1.25, desiredRadius * rf);
				Vec3 candidate = new Vec3(tPos.x + cos * r, tPos.y, tPos.z + sin * r);
				Vec3 safe = adjustVerticalSafeSpot(sl, player, candidate);
				if (safe != null) {
					return safe;
				}
			}
		}

		// Last-resort safe fallback: directly at target feet if open, otherwise keep player's current safe spot
		Vec3 atTarget = adjustVerticalSafeSpot(sl, player, tPos);
		return atTarget != null ? atTarget : player.position();
	}

	@Nullable
	private static Vec3 adjustVerticalSafeSpot(ServerLevel sl, ServerPlayer player, Vec3 probe) {
		// Check target elevation first, then slight step-up / step-down for stairs, slabs, and hills
		double[] yShifts = { 0.0, 0.5, 1.0, -0.5, -1.0, 1.5 };
		for (double dy : yShifts) {
			double cx = probe.x;
			double cy = probe.y + dy;
			double cz = probe.z;
			if (isTwoBlockClear(sl, player, cx, cy, cz)) {
				return new Vec3(cx, cy, cz);
			}
		}
		return null;
	}

	private static boolean isTwoBlockClear(ServerLevel sl, ServerPlayer player, double x, double y, double z) {
		BlockPos feetPos = BlockPos.containing(x, y + 0.05, z);
		BlockPos headPos = feetPos.above();
		if (!sl.isInWorldBounds(feetPos) || !sl.isInWorldBounds(headPos)) {
			return false;
		}
		// Reject full-blocking solid blocks at feet or head, plus verify exact player AABB has zero block collisions
		if (!sl.getBlockState(feetPos).getCollisionShape(sl, feetPos).isEmpty()
			&& sl.getBlockState(feetPos).getCollisionShape(sl, feetPos).bounds().maxY > 0.55) {
			return false;
		}
		if (!sl.getBlockState(headPos).getCollisionShape(sl, headPos).isEmpty()) {
			return false;
		}
		AABB playerBox = player.getDimensions(player.getPose()).makeBoundingBox(x, y, z).deflate(0.03);
		return sl.noCollision(player, playerBox);
	}

	private static void spawnAerialDashTrail(ServerLevel sl, Vec3 from, Vec3 to) {
		int samples = 11;
		for (int i = 0; i <= samples; i++) {
			double t = i / (double) samples;
			double px = Mth.lerp(t, from.x, to.x);
			double py = Mth.lerp(t, from.y, to.y);
			double pz = Mth.lerp(t, from.z, to.z);
			sl.sendParticles(ParticleTypes.REVERSE_PORTAL, px, py, pz, 2, 0.14, 0.14, 0.14, 0.04);
			if ((i & 1) == 0) {
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, px, py, pz, 1, 0.10, 0.10, 0.10, 0.02);
			}
		}
	}

	private static List<LivingEntity> scanValidEnemies(ServerLevel sl, Player caster, Vec3 center, double radius) {
		double rSq = radius * radius;
		AABB box = AABB.ofSize(center, radius * 2.0 + 1.0, radius * 2.0 + 1.0, radius * 2.0 + 1.0);
		return sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			isValidEnemy(e, caster) && e.position().distanceToSqr(center) <= rSq + e.getBbWidth() * e.getBbWidth()
		);
	}

	private static boolean isValidEnemy(LivingEntity target, Player caster) {
		if (!target.isAlive() || target == caster || target instanceof ArmorStand) {
			return false;
		}
		if (target instanceof Player p && (p.isCreative() || p.isSpectator())) {
			return false;
		}
		if (caster.isAlliedTo(target)) {
			return false;
		}
		if (target instanceof OwnableEntity ownable && caster.getUUID().equals(ownable.getOwnerUUID())) {
			return false;
		}
		if (target instanceof CryptMawSoulHoundEntity) {
			return false;
		}
		return true;
	}
}


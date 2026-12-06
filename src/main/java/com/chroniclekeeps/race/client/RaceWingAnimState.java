package com.chroniclekeeps.race.client;

import com.chroniclekeeps.race.RaceType;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Client-only per-player continuous wing animation state machine.
 *
 * Guarantees:
 *  1. Frame-rate independent exponential smoothing (identical motion at 30 / 60 / 144 / 300 FPS).
 *  2. Monotonic phase accumulator (`flapPhase += dt * angularSpeed`) — completely eliminates phase jumps
 *     when transitioning between Idle -> Walk -> Sprint -> Jump -> Fall -> Glide after long sessions.
 *  3. Idempotent across multi-pass renders within the same tick (world + shadows + inventory paperdoll).
 *  4. Instant clean reset on race switch, wing toggle, or server disconnect (zero stale trails/blends).
 */
public final class RaceWingAnimState {
	private static final Map<UUID, RaceWingAnimState> STATES = new HashMap<>();

	public RaceType race;
	public boolean wingsVisible;
	public float lastAgeInTicks;
	public float flapPhase;

	public float moveBlend;
	public float sprintBlend;
	public float crouchBlend;
	public float airborneBlend;
	public float glideBlend;
	public float swimBlend;

	private RaceWingAnimState(RaceType race, boolean wingsVisible, float ageInTicks) {
		reset(race, wingsVisible, ageInTicks);
	}

	private void reset(RaceType newRace, boolean newVisible, float ageInTicks) {
		this.race = newRace;
		this.wingsVisible = newVisible;
		this.lastAgeInTicks = ageInTicks;
		this.flapPhase = 0.0F;
		this.moveBlend = 0.0F;
		this.sprintBlend = 0.0F;
		this.crouchBlend = 0.0F;
		this.airborneBlend = 0.0F;
		this.glideBlend = 0.0F;
		this.swimBlend = 0.0F;
	}

	/**
	 * Samples or advances the animation state for a player.
	 * Automatically resets immediately if the player changed race or toggled wing visibility.
	 */
	public static RaceWingAnimState sampleAndAdvance(
		AbstractClientPlayer player,
		RaceType race,
		boolean wingsVisible,
		float limbSwingAmount,
		float ageInTicks
	) {
		UUID id = player.getUUID();
		if (STATES.size() > 256) {
			STATES.clear();
		}

		RaceWingAnimState state = STATES.get(id);
		boolean needsReset = (state == null)
			|| (state.race != race)
			|| (state.wingsVisible != wingsVisible)
			|| (ageInTicks < state.lastAgeInTicks - 1.5F);

		float targetMove = Mth.clamp(limbSwingAmount, 0.0F, 1.0F);
		float targetSprint = (player.isSprinting() && targetMove > 0.15F) ? 1.0F : 0.0F;
		float targetCrouch = player.isCrouching() ? 1.0F : 0.0F;
		float targetSwim = (player.isVisuallySwimming() || player.isInWater()) ? 1.0F : 0.0F;

		boolean inAir = !player.onGround() && !player.isInWater() && !player.onClimbable();
		boolean creativeFly = player.getAbilities().flying;
		double vy = player.getDeltaMovement().y;
		float targetAirborne = (inAir || creativeFly) ? 1.0F : 0.0F;
		float targetGlide = 0.0F;
		if (creativeFly) {
			targetGlide = 0.85F;
		} else if (inAir) {
			if (vy < -0.05 || player.fallDistance > 0.45F) {
				targetGlide = 1.0F;
			} else {
				// Active upward jump lift
				targetGlide = 0.68F;
			}
		}

		if (needsReset) {
			if (state == null) {
				state = new RaceWingAnimState(race, wingsVisible, ageInTicks);
				STATES.put(id, state);
			} else {
				state.reset(race, wingsVisible, ageInTicks);
			}
			// Snap posture blends cleanly to current pose on first frame after race switch so there is no lag or ghost sweep
			state.moveBlend = targetMove;
			state.sprintBlend = targetSprint;
			state.crouchBlend = targetCrouch;
			state.swimBlend = targetSwim;
			state.airborneBlend = targetAirborne;
			state.glideBlend = targetGlide;
			return state;
		}

		float dt = ageInTicks - state.lastAgeInTicks;
		// Multi-pass same-tick renders (inventory preview / shadow pass) reuse the current state without double-advancing
		if (dt <= 0.0001F) {
			return state;
		}
		dt = Math.min(dt, 1.5F);
		state.lastAgeInTicks = ageInTicks;

		// Frame-rate independent exponential smoothing
		float alphaPosture = 1.0F - (float) Math.exp(-dt * 0.28F);
		float alphaAir = 1.0F - (float) Math.exp(-dt * 0.34F);

		state.moveBlend = Mth.lerp(alphaPosture, state.moveBlend, targetMove);
		state.sprintBlend = Mth.lerp(alphaPosture, state.sprintBlend, targetSprint);
		state.crouchBlend = Mth.lerp(alphaPosture, state.crouchBlend, targetCrouch);
		state.swimBlend = Mth.lerp(alphaPosture, state.swimBlend, targetSwim);
		state.airborneBlend = Mth.lerp(alphaAir, state.airborneBlend, targetAirborne);
		state.glideBlend = Mth.lerp(alphaAir, state.glideBlend, targetGlide);

		// Continuous angular velocity (rad per MC tick = 1/20 sec):
		// Angel: serene rhythmic idle (~0.11 rad/t) -> buoyant steady glide (~0.27 rad/t)
		// Dragon: deep heavy idle (~0.085 rad/t) -> powerful assertive wingbeat (~0.25 rad/t)
		float angularSpeed;
		if (race == RaceType.ANGEL) {
			float groundRate = 0.115F + state.moveBlend * 0.075F + state.sprintBlend * 0.035F;
			angularSpeed = Mth.lerp(state.airborneBlend, groundRate, 0.275F);
		} else {
			float groundRate = 0.085F + state.moveBlend * 0.085F + state.sprintBlend * 0.045F;
			angularSpeed = Mth.lerp(state.airborneBlend, groundRate, 0.255F);
		}
		// Slow folding motion gently while crouched or submerged
		angularSpeed *= Mth.lerp(Math.max(state.crouchBlend * 0.45F, state.swimBlend * 0.55F), 1.0F, 0.45F);

		state.flapPhase = (state.flapPhase + dt * angularSpeed) % Mth.TWO_PI;
		return state;
	}

	/** Immediately removes cached wing animation state for a specific player (on race switch / reset). */
	public static void resetPlayer(UUID playerId) {
		if (playerId != null) {
			STATES.remove(playerId);
		}
	}

	/** Clears all cached wing animation states (on client disconnect / world change). */
	public static void clearAll() {
		STATES.clear();
	}

	/** Drops entries belonging to players who left the client level or switched to a non-winged race. */
	public static void pruneInactive(Collection<? extends Player> levelPlayers) {
		if (STATES.isEmpty()) {
			return;
		}
		Set<UUID> active = new HashSet<>(levelPlayers.size());
		for (Player p : levelPlayers) {
			active.add(p.getUUID());
		}
		STATES.keySet().removeIf(uuid -> !active.contains(uuid));
	}
}


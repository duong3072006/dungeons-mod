package com.chroniclekeeps.client;

import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side controller for Sentinel Gauntlets:
 * <ul>
 *   <li>Receives {@link GauntletEffectsS2CPacket} to drive smooth distance-attenuated seismic camera shake.</li>
 *   <li>Tracks per-player dual-fist slam animations and alternating Left/Right melee punches across both
 *       First-Person and Third-Person renderers.</li>
 * </ul>
 */
public final class GauntletEffectsClient {
	public static final int SLAM_DURATION_TICKS = 14;

	private static float shakeIntensity = 0.0f;
	private static int shakeTicksLeft = 0;
	private static int shakeTotalTicks = 1;
	private static float shakePhase = 0.0f;

	private static final Map<Integer, PlayerAnimState> PLAYER_STATES = new ConcurrentHashMap<>();

	public static final class PlayerAnimState {
		public int slamTicksRemaining = 0;
		public int slamVariant = 0; // 1 = Line Slam, 2 = 360 Ring Slam
		public boolean currentPunchLeft = false;
		public float lastAttackAnim = 0.0f;
		public int idleCleanupTicks = 0;
	}

	private GauntletEffectsClient() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(GauntletEffectsS2CPacket.TYPE, (payload, context) ->
			context.client().execute(() -> handlePacket(payload))
		);

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.isPaused()) {
				return;
			}
			if (shakeTicksLeft > 0) {
				shakeTicksLeft--;
				shakePhase += 1.65f;
				if (shakeTicksLeft <= 0) {
					shakeIntensity = 0.0f;
				}
			}
			Iterator<Map.Entry<Integer, PlayerAnimState>> it = PLAYER_STATES.entrySet().iterator();
			while (it.hasNext()) {
				PlayerAnimState st = it.next().getValue();
				if (st.slamTicksRemaining > 0) {
					st.slamTicksRemaining--;
					st.idleCleanupTicks = 0;
				} else {
					st.idleCleanupTicks++;
					if (st.idleCleanupTicks > 600) {
						it.remove();
					}
				}
			}
		});
	}

	private static void handlePacket(GauntletEffectsS2CPacket pkt) {
		Minecraft mc = Minecraft.getInstance();
		PlayerAnimState st = getOrCreateState(pkt.casterEntityId());
		switch (pkt.actionType()) {
			case GauntletEffectsS2CPacket.ACTION_SLAM_LINE -> {
				st.slamTicksRemaining = SLAM_DURATION_TICKS;
				st.slamVariant = 1;
				st.idleCleanupTicks = 0;
			}
			case GauntletEffectsS2CPacket.ACTION_SLAM_RING -> {
				st.slamTicksRemaining = SLAM_DURATION_TICKS;
				st.slamVariant = 2;
				st.idleCleanupTicks = 0;
			}
			case GauntletEffectsS2CPacket.ACTION_PUNCH_LEFT -> {
				st.currentPunchLeft = true;
				st.idleCleanupTicks = 0;
			}
			case GauntletEffectsS2CPacket.ACTION_PUNCH_RIGHT -> {
				st.currentPunchLeft = false;
				st.idleCleanupTicks = 0;
			}
			default -> {}
		}

		if (pkt.shakeIntensity() > 0.0f && pkt.shakeDurationTicks() > 0 && mc.player != null) {
			Vec3 camPos = mc.player.getEyePosition();
			double dist = camPos.distanceTo(new Vec3(pkt.originX(), pkt.originY(), pkt.originZ()));
			if (dist < pkt.maxRadius()) {
				float falloff = (float) Math.pow(1.0 - (dist / pkt.maxRadius()), 1.45);
				float effective = pkt.shakeIntensity() * falloff;
				if (effective >= shakeIntensity * 0.65f) {
					shakeIntensity = Math.min(0.85f, effective);
					shakeTotalTicks = Math.max(2, pkt.shakeDurationTicks());
					shakeTicksLeft = shakeTotalTicks;
				}
			}
		}
	}

	public static PlayerAnimState getOrCreateState(int entityId) {
		return PLAYER_STATES.computeIfAbsent(entityId, k -> new PlayerAnimState());
	}

	/** Tracks local swing transitions smoothly so even air-punches alternate Right -> Left -> Right seamlessly. */
	public static boolean resolveAlternatingPunchLeft(Player player, float attackAnim) {
		PlayerAnimState st = getOrCreateState(player.getId());
		// Detect start of a fresh swing (attackAnim jumped up from near 0 or wrapped around)
		if (attackAnim > 0.01f && (st.lastAttackAnim <= 0.005f || attackAnim < st.lastAttackAnim - 0.35f)) {
			st.currentPunchLeft = !st.currentPunchLeft;
		}
		st.lastAttackAnim = attackAnim;
		return st.currentPunchLeft;
	}

	/** Returns normalized 0..1 progress through active dual-fist slam animation, or -1 if idle. */
	public static float getSlamProgress(Player player, float partialTick) {
		PlayerAnimState st = PLAYER_STATES.get(player.getId());
		if (st == null || st.slamTicksRemaining <= 0) {
			return -1.0f;
		}
		float elapsed = (SLAM_DURATION_TICKS - st.slamTicksRemaining) + partialTick;
		return Mth.clamp(elapsed / (float) SLAM_DURATION_TICKS, 0.0f, 1.0f);
	}

	public static float getYawShakeDegrees(float partialTick) {
		if (shakeTicksLeft <= 0 || shakeIntensity <= 0.001f) {
			return 0.0f;
		}
		float remain = Mth.clamp((shakeTicksLeft - partialTick) / (float) shakeTotalTicks, 0.0f, 1.0f);
		float amp = shakeIntensity * remain * remain * 2.4f;
		return Mth.sin((shakePhase + partialTick * 1.65f) * 3.1f) * amp;
	}

	public static float getPitchShakeDegrees(float partialTick) {
		if (shakeTicksLeft <= 0 || shakeIntensity <= 0.001f) {
			return 0.0f;
		}
		float remain = Mth.clamp((shakeTicksLeft - partialTick) / (float) shakeTotalTicks, 0.0f, 1.0f);
		float amp = shakeIntensity * remain * remain * 2.8f;
		return Mth.cos((shakePhase + partialTick * 1.65f) * 2.5f) * amp;
	}
}


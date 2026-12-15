package com.chroniclekeeps.weapon.claw.dravens_claw.client;

import com.chroniclekeeps.weapon.claw.dravens_claw.DravensClawItem;
import com.chroniclekeeps.weapon.claw.dravens_claw.DravensClawStateS2CPacket;
import com.chroniclekeeps.weapon.claw.dravens_claw.DravensClawTimeline;
import com.chroniclekeeps.weapon.claw.dravens_claw.client.DravensClawSlashRenderer.ClawArcSpec;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;

/**
 * Isolated Client Initializer for <b>Móng Vuốt Draven</b> ({@code chroniclekeeps:dravens_claw}):
 *
 * <ul>
 *   <li>Bridges {@link DravensClawItemRenderer} (GeckoLib 4.9.6 + selective cutting-edge glowmask).</li>
 *   <li>Drives {@link DravensClawSlashRenderer} (3-line parallel steel-claw slash arcs, 1:1 with exact {@code impactTick}).</li>
 *   <li>Manages Follow-Through Hold ({@code 0.85s}) + 5-tick smooth recovery and Skill {@code [V]} Ticks 24–33 movement lock.</li>
 *   <li>ZERO camera pan, ZERO camera rotation, ZERO FOV changes on ANY skill!</li>
 * </ul>
 */
public final class DravensClawClient {
	private static final Map<Integer, ClientAnimState> PLAYER_ANIMS = new HashMap<>();

	// =========================================================================
	// MULTI-CLAW 3-LINE SLASH ARC SPECS (CHEST-LEVEL ANCHOR: Y + 1.18F, FWD +0.55F, R = 1.45-1.80F, SPACING 0.09-0.11F)
	// =========================================================================
	// Combo 1: Diagonal UR->LL (planeTilt +36°, sweepDir +1, R = 1.55F, 128°, 0.095F spacing)
	private static final ClawArcSpec ARC_COMBO_1 = new ClawArcSpec(
		+36.0f, +1.0f, 128.0f, 1.55f, 0.115f, 0.095f, 2.2f, 4.0f, 0.55f, 1.18f, true, true);
	// Combo 2: Backhand rising LL->UR (STRICTLY OPPOSITE to Combo 1: planeTilt +36°, sweepDir -1, R = 1.55F)
	private static final ClawArcSpec ARC_COMBO_2 = new ClawArcSpec(
		+36.0f, -1.0f, 128.0f, 1.55f, 0.115f, 0.095f, 2.2f, 4.0f, 0.55f, 1.18f, true, true);
	// Combo 3: Flat chest-level horizontal sweep R->L (0°, R = 1.65F, 140°, 0.10F spacing)
	private static final ClawArcSpec ARC_COMBO_3 = new ClawArcSpec(
		  0.0f, +1.0f, 140.0f, 1.65f, 0.120f, 0.100f, 2.4f, 4.2f, 0.55f, 1.18f, true, false);
	// Combo 5: 360° PoseStack spin wide 190° horizontal claw rip (R = 1.80F, chest Y + 1.18F)
	private static final ClawArcSpec ARC_COMBO_5 = new ClawArcSpec(
		 -4.0f, +1.0f, 190.0f, 1.80f, 0.130f, 0.105f, 2.6f, 4.4f, 0.55f, 1.18f, true, false);
	// Parry Counter: Fierce chest-level -20° counter claw slash (R = 1.68F, 138°)
	private static final ClawArcSpec ARC_PARRY_COUNTER = new ClawArcSpec(
		+20.0f, +1.0f, 138.0f, 1.68f, 0.125f, 0.100f, 2.2f, 4.2f, 0.55f, 1.18f, true, false);

	// Skill [V] Cuồng Trảo Liên Kích — Beats 1..4 compact melee arcs (1.65-1.80F, Y + 1.18F; Beat 5 vertical R = 1.85F!)
	private static final ClawArcSpec ARC_ULT_1 = new ClawArcSpec(
		  0.0f, +1.0f, 138.0f, 1.65f, 0.120f, 0.100f, 2.2f, 4.0f, 0.55f, 1.18f, true, false);
	private static final ClawArcSpec ARC_ULT_2 = new ClawArcSpec(
		+36.0f, -1.0f, 134.0f, 1.65f, 0.120f, 0.100f, 2.2f, 4.0f, 0.55f, 1.18f, true, false);
	private static final ClawArcSpec ARC_ULT_3 = new ClawArcSpec(
		 -4.0f, +1.0f, 190.0f, 1.80f, 0.130f, 0.105f, 2.6f, 4.2f, 0.55f, 1.18f, true, false);
	private static final ClawArcSpec ARC_ULT_4 = new ClawArcSpec(
		+38.0f, +1.0f, 138.0f, 1.70f, 0.125f, 0.105f, 2.2f, 4.0f, 0.55f, 1.18f, true, false);

	private static int localCdV = 0;
	private static int localParryCounterTicks = 0;

	private DravensClawClient() {}

	public static void register() {
		DravensClawItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return DravensClawItemRenderer.getShared();
			}
		}));

		DravensClawSlashRenderer.register();

		ClientPlayNetworking.registerGlobalReceiver(DravensClawStateS2CPacket.TYPE, (pkt, ctx) ->
			ctx.client().execute(() -> handleServerPacket(ctx.client(), pkt))
		);

		ClientTickEvents.END_CLIENT_TICK.register(DravensClawClient::onClientTick);

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			PLAYER_ANIMS.clear();
			DravensClawPoseBlender.clearAll();
			DravensClawSlashRenderer.clear();
			localCdV = localParryCounterTicks = 0;
		});
	}

	private static void handleServerPacket(Minecraft mc, DravensClawStateS2CPacket pkt) {
		boolean isLocal = mc.player != null && pkt.playerEntityId() == mc.player.getId();
		if (isLocal) {
			localCdV = pkt.cdV();
			localParryCounterTicks = pkt.parryCounterWindowTicks();
		}

		byte id = pkt.animId();
		if (id == DravensClawStateS2CPacket.ANIM_COOLDOWNS_ONLY) return;
		if (id == DravensClawStateS2CPacket.ANIM_HITSTOP_ONLY) {
			ClientAnimState existing = PLAYER_ANIMS.get(pkt.playerEntityId());
			if (existing != null && pkt.hitstopTicks() > 0) {
				existing.hitstopTicks = Math.max(existing.hitstopTicks, pkt.hitstopTicks());
			}
			return;
		}
		if (id == DravensClawStateS2CPacket.ANIM_NONE) {
			PLAYER_ANIMS.remove(pkt.playerEntityId());
			return;
		}

		ClientAnimState st = PLAYER_ANIMS.computeIfAbsent(pkt.playerEntityId(), k -> new ClientAnimState());
		st.animId = id;
		st.tick = 0;
		st.duration = Math.max(1, pkt.durationTicks());
		st.hitstopTicks = Math.max(0, pkt.hitstopTicks());
		st.holdAnimId = DravensClawStateS2CPacket.ANIM_NONE;
		st.holdTicksRemaining = 0;
		st.recoverTicksRemaining = 0;
		st.firedBeatMask = 0;

		if (id == DravensClawStateS2CPacket.ANIM_PARRY_FLASH && mc.level != null) {
			Entity ent = mc.level.getEntity(pkt.playerEntityId());
			if (ent instanceof Player p) {
				DravensClawSlashRenderer.spawnParrySparkBurst(p);
			}
		}
	}

	private static void onClientTick(Minecraft mc) {
		if (localCdV > 0) localCdV--;
		if (localParryCounterTicks > 0) localParryCounterTicks--;

		Iterator<Map.Entry<Integer, ClientAnimState>> it = PLAYER_ANIMS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Integer, ClientAnimState> entry = it.next();
			ClientAnimState st = entry.getValue();

			if (st.animId == DravensClawStateS2CPacket.ANIM_NONE) {
				if (st.holdTicksRemaining > 0) {
					st.holdTicksRemaining--;
					st.holdElapsed++;
					if (st.holdTicksRemaining == 0) {
						st.recoverTicksRemaining = DravensClawTimeline.COMBO_RECOVER_TICKS;
					}
				} else if (st.recoverTicksRemaining > 0) {
					st.recoverTicksRemaining--;
					if (st.recoverTicksRemaining == 0) {
						it.remove();
					}
				} else {
					it.remove();
				}
				continue;
			}

			if (st.hitstopTicks > 0) {
				st.hitstopTicks--;
				continue;
			}

			st.tick++;

			if (mc.level != null) {
				Entity ent = mc.level.getEntity(entry.getKey());
				if (ent instanceof Player actor && DravensClawPoseController.isWieldingClaw(actor)) {
					triggerSyncedSlashArcs(actor, st);
				}
			}

			if (st.tick >= st.duration) {
				boolean isComboStep = st.animId >= DravensClawStateS2CPacket.ANIM_COMBO_1
					&& st.animId <= DravensClawStateS2CPacket.ANIM_COMBO_4;
				if (isComboStep) {
					// Smooth 0.85s Follow-Through Hold -> connects directly into next combo hit!
					st.holdAnimId = st.animId;
					st.holdTicksRemaining = DravensClawTimeline.COMBO_HOLD_TICKS;
					st.holdElapsed = 0;
					st.animId = DravensClawStateS2CPacket.ANIM_NONE;
				} else {
					it.remove();
				}
			}
		}
	}

	private static void triggerSyncedSlashArcs(Player actor, ClientAnimState st) {
		int t = st.tick;
		switch (st.animId) {
			case DravensClawStateS2CPacket.ANIM_COMBO_1 -> {
				if (t == DravensClawTimeline.COMBO_1.impactTick() && markBeat(st, 0)) {
					DravensClawSlashRenderer.spawnMultiClawArc(actor, ARC_COMBO_1);
				}
			}
			case DravensClawStateS2CPacket.ANIM_COMBO_2 -> {
				if (t == DravensClawTimeline.COMBO_2.impactTick() && markBeat(st, 0)) {
					DravensClawSlashRenderer.spawnMultiClawArc(actor, ARC_COMBO_2);
				}
			}
			case DravensClawStateS2CPacket.ANIM_COMBO_3 -> {
				if (t == DravensClawTimeline.COMBO_3.impactTick() && markBeat(st, 0)) {
					DravensClawSlashRenderer.spawnMultiClawArc(actor, ARC_COMBO_3);
				}
			}
			case DravensClawStateS2CPacket.ANIM_COMBO_4 -> {
				if (t == DravensClawTimeline.COMBO_4.impactTick() && markBeat(st, 0)) {
					DravensClawSlashRenderer.spawnTripleThrustProngs(actor, 1.8f);
				}
			}
			case DravensClawStateS2CPacket.ANIM_COMBO_5 -> {
				if (t == DravensClawTimeline.COMBO_5.impactTick() && markBeat(st, 0)) {
					DravensClawSlashRenderer.spawnMultiClawArc(actor, ARC_COMBO_5);
				}
			}
			case DravensClawStateS2CPacket.ANIM_PARRY_COUNTER -> {
				if (t == DravensClawTimeline.PARRY_COUNTER.impactTick() && markBeat(st, 0)) {
					DravensClawSlashRenderer.spawnMultiClawArc(actor, ARC_PARRY_COUNTER);
				}
			}
			case DravensClawStateS2CPacket.ANIM_SKILL_V -> {
				if (t == DravensClawTimeline.SKILL_V_HIT_1 && markBeat(st, 0)) {
					DravensClawSlashRenderer.spawnMultiClawArc(actor, ARC_ULT_1);
				} else if (t == DravensClawTimeline.SKILL_V_HIT_2 && markBeat(st, 1)) {
					DravensClawSlashRenderer.spawnMultiClawArc(actor, ARC_ULT_2);
				} else if (t == DravensClawTimeline.SKILL_V_HIT_3 && markBeat(st, 2)) {
					DravensClawSlashRenderer.spawnMultiClawArc(actor, ARC_ULT_3);
				} else if (t == DravensClawTimeline.SKILL_V_HIT_4 && markBeat(st, 3)) {
					DravensClawSlashRenderer.spawnMultiClawArc(actor, ARC_ULT_4);
				} else if (t == DravensClawTimeline.SKILL_V_HIT_5 && markBeat(st, 4)) {
					DravensClawSlashRenderer.spawnVerticalClawFinisher(actor);
				}
			}
			default -> {}
		}
	}

	private static boolean markBeat(ClientAnimState st, int bit) {
		int mask = 1 << bit;
		if ((st.firedBeatMask & mask) != 0) return false;
		st.firedBeatMask |= mask;
		return true;
	}

	@Nullable
	public static ClientAnimState getAnimState(int entityId) {
		return PLAYER_ANIMS.get(entityId);
	}

	/**
	 * Returns {@code true} ONLY during Skill {@code [V]} Ticks 24..33 (short grounded finisher lock
	 * so the final vertical claw slam plants with full weight and zero sliding!).
	 */
	public static boolean isLocalPlayerMovementLocked(Player player) {
		if (player == null || !DravensClawPoseController.isWieldingClaw(player)) {
			return false;
		}
		ClientAnimState st = PLAYER_ANIMS.get(player.getId());
		return st != null && st.isActive()
			&& st.animId == DravensClawStateS2CPacket.ANIM_SKILL_V
			&& st.tick >= DravensClawTimeline.SKILL_V_LOCK_START
			&& st.tick <= DravensClawTimeline.SKILL_V_LOCK_END;
	}

	public static int getLocalCdV() {
		return localCdV;
	}

	public static int getLocalParryCounterTicks() {
		return localParryCounterTicks;
	}

	public static boolean isUltActive(int entityId) {
		ClientAnimState st = PLAYER_ANIMS.get(entityId);
		return st != null && st.isActive() && st.animId == DravensClawStateS2CPacket.ANIM_SKILL_V;
	}

	public static final class ClientAnimState {
		public byte animId = DravensClawStateS2CPacket.ANIM_NONE;
		public int tick = 0;
		public int duration = 1;
		public int hitstopTicks = 0;
		public byte holdAnimId = DravensClawStateS2CPacket.ANIM_NONE;
		public int holdTicksRemaining = 0;
		public int holdElapsed = 0;
		public int recoverTicksRemaining = 0;
		public int firedBeatMask = 0;

		public boolean isActive() {
			return animId != DravensClawStateS2CPacket.ANIM_NONE && tick < duration;
		}

		public boolean isHoldingCombo() {
			return animId == DravensClawStateS2CPacket.ANIM_NONE
				&& holdAnimId != DravensClawStateS2CPacket.ANIM_NONE
				&& holdTicksRemaining > 0;
		}

		public boolean isRecoveringCombo() {
			return animId == DravensClawStateS2CPacket.ANIM_NONE
				&& holdAnimId != DravensClawStateS2CPacket.ANIM_NONE
				&& holdTicksRemaining <= 0
				&& recoverTicksRemaining > 0;
		}

		public float recoveryFraction(float partialTick) {
			float elapsed = (DravensClawTimeline.COMBO_RECOVER_TICKS - recoverTicksRemaining) + partialTick;
			return Mth.clamp(elapsed / (float) DravensClawTimeline.COMBO_RECOVER_TICKS, 0.0f, 1.0f);
		}

		public float exactTick(float partialTick) {
			float sub = (hitstopTicks > 0) ? 0.0f : partialTick;
			return Mth.clamp(tick + sub, 0.0f, duration);
		}

		public float progress(float partialTick) {
			return Mth.clamp(exactTick(partialTick) / (float) Math.max(1, duration), 0.0f, 1.0f);
		}
	}
}

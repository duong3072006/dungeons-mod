package com.chroniclekeeps.weapon.frostdragon.greatsword.client;

import com.chroniclekeeps.weapon.frostdragon.WeaponActionTimeline;
import com.chroniclekeeps.weapon.frostdragon.client.FrostSlashArcRenderer;
import com.chroniclekeeps.weapon.frostdragon.client.FrostSlashArcRenderer.SlashArcSpec;
import com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseFrostGreatswordItem;
import com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseGreatswordRegistry;
import com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseGreatswordStateS2CPacket;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Isolated Client Initializer for <b>Hắc Diệm Băng Long Trọng Kiếm</b> ({@code eclipse_frost_greatsword}):
 * manages Katana-fluid {@code Combo Follow-Through Hold} state, 1:1 synced heavy {@link FrostSlashArcRenderer}
 * crescent slash arcs (3.2–4.8b royal-blue/frost-white/obsidian-violet), 3D skill entity renderers, and HUD.
 */
public final class EclipseFrostGreatswordClient {
	private static final Map<Integer, ClientAnimState> PLAYER_ANIMS = new HashMap<>();

	// =========================================================================
	// HEAVY TWO-HANDED CRESCENT SLASH ARC SPECS (#EAFBFF -> #3874FF -> #5A248A)
	// =========================================================================
	private static final SlashArcSpec ARC_COMBO_1 = new SlashArcSpec(
		 -8.0f, +1.0f, 180.0f, 3.25f, 0.88f, 0.13f, 3.5f, 5.0f, 0.30f, 1.18f, true, false, FrostSlashArcRenderer.STYLE_GREATSWORD);
	private static final SlashArcSpec ARC_COMBO_2 = new SlashArcSpec(
		+40.0f, -1.0f, 165.0f, 3.25f, 0.88f, 0.13f, 3.5f, 5.0f, 0.30f, 1.20f, true, false, FrostSlashArcRenderer.STYLE_GREATSWORD);
	private static final SlashArcSpec ARC_COMBO_3 = new SlashArcSpec(
		  0.0f, +1.0f, 230.0f, 3.50f, 0.96f, 0.14f, 4.0f, 5.5f, 0.12f, 1.15f, true, false, FrostSlashArcRenderer.STYLE_GREATSWORD);
	private static final SlashArcSpec ARC_COMBO_4 = new SlashArcSpec(
		+90.0f, +1.0f, 158.0f, 3.40f, 0.94f, 0.14f, 3.5f, 5.5f, 0.45f, 1.32f, false, false, FrostSlashArcRenderer.STYLE_GREATSWORD);
	private static final SlashArcSpec ARC_PARRY_COUNTER = new SlashArcSpec(
		-10.0f, +1.0f, 190.0f, 3.40f, 0.92f, 0.14f, 3.0f, 5.0f, 0.32f, 1.18f, true, false, FrostSlashArcRenderer.STYLE_GREATSWORD);

	private static int localCdV = 0;
	private static int localParryCounterTicks = 0;
	private static boolean localMovementLocked = false;

	private EclipseFrostGreatswordClient() {}

	public static void register() {
		EclipseFrostGreatswordItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return EclipseFrostGreatswordItemRenderer.getShared();
			}
		}));

		EntityRendererRegistry.register(EclipseGreatswordRegistry.ECLIPSE_ICE_SPIKE, EclipseIceSpikeRenderer::new);

		ClientPlayNetworking.registerGlobalReceiver(EclipseGreatswordStateS2CPacket.TYPE, (pkt, ctx) ->
			ctx.client().execute(() -> handleServerStatePacket(ctx.client(), pkt))
		);

		ClientTickEvents.END_CLIENT_TICK.register(EclipseFrostGreatswordClient::onClientTick);

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			PLAYER_ANIMS.clear();
			localCdV = localParryCounterTicks = 0;
			localMovementLocked = false;
		});
	}

	private static void handleServerStatePacket(Minecraft mc, EclipseGreatswordStateS2CPacket pkt) {
		boolean isLocal = mc.player != null && pkt.playerEntityId() == mc.player.getId();
		if (isLocal) {
			localCdV = pkt.cdV();
			localParryCounterTicks = pkt.parryCounterWindowTicks();
			localMovementLocked = pkt.movementLocked();
		}

		byte id = pkt.animId();
		if (id == EclipseGreatswordStateS2CPacket.ANIM_COOLDOWNS_ONLY) return;
		if (id == EclipseGreatswordStateS2CPacket.ANIM_HITSTOP_ONLY) {
			ClientAnimState existing = PLAYER_ANIMS.get(pkt.playerEntityId());
			if (existing != null && pkt.hitstopTicks() > 0) {
				existing.hitstopTicks = Math.max(existing.hitstopTicks, pkt.hitstopTicks());
			}
			return;
		}
		if (id == EclipseGreatswordStateS2CPacket.ANIM_NONE) {
			PLAYER_ANIMS.remove(pkt.playerEntityId());
			if (isLocal) {
				localMovementLocked = false;
			}
			return;
		}

		ClientAnimState st = PLAYER_ANIMS.computeIfAbsent(pkt.playerEntityId(), k -> new ClientAnimState());
		st.animId = id;
		st.tick = 0;
		st.duration = Math.max(1, pkt.durationTicks());
		st.hitstopTicks = Math.max(0, pkt.hitstopTicks());
		st.holdAnimId = EclipseGreatswordStateS2CPacket.ANIM_NONE;
		st.holdTicksRemaining = 0;
		st.recoverTicksRemaining = 0;
		st.firedBeatMask = 0;

		if (mc.level != null) {
			Entity actor = mc.level.getEntity(pkt.playerEntityId());
			if (actor != null) {
				st.lockedYaw = actor.getYRot();
			}
		}
	}

	private static void onClientTick(Minecraft mc) {
		if (localCdV > 0) localCdV--;
		if (localParryCounterTicks > 0) localParryCounterTicks--;

		if (mc.player == null || !mc.player.isAlive()
			|| !(mc.player.getMainHandItem().getItem() instanceof EclipseFrostGreatswordItem)) {
			localMovementLocked = false;
		}

		Iterator<Map.Entry<Integer, ClientAnimState>> it = PLAYER_ANIMS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Integer, ClientAnimState> entry = it.next();
			ClientAnimState st = entry.getValue();

			// Handle heavy Combo Follow-Through Hold & 6-tick smooth recovery!
			if (st.animId == EclipseGreatswordStateS2CPacket.ANIM_NONE) {
				if (st.holdTicksRemaining > 0) {
					st.holdTicksRemaining--;
					if (st.holdTicksRemaining == 0) {
						st.recoverTicksRemaining = WeaponActionTimeline.GS_COMBO_RECOVER_TICKS;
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

			// Dispatch 1:1 synced Heavy 3D Crescent Slash Arcs!
			if (mc.level != null) {
				Entity ent = mc.level.getEntity(entry.getKey());
				if (ent instanceof Player actor) {
					dispatchTimelineVfx(actor, st);
				}
			}

			if (st.tick >= st.duration) {
				boolean enterHold = st.animId >= EclipseGreatswordStateS2CPacket.ANIM_COMBO_1
					&& st.animId <= EclipseGreatswordStateS2CPacket.ANIM_COMBO_3;
				if (enterHold) {
					st.holdAnimId = st.animId;
					st.holdTicksRemaining = WeaponActionTimeline.GS_COMBO_HOLD_TICKS;
					st.animId = EclipseGreatswordStateS2CPacket.ANIM_NONE;
				} else {
					it.remove();
				}
			}
		}
	}

	private static void dispatchTimelineVfx(Player actor, ClientAnimState st) {
		switch (st.animId) {
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_1 -> {
				if (st.tick == WeaponActionTimeline.GS_COMBO_1.impactTick() && st.markBeat(1)) {
					FrostSlashArcRenderer.spawnPlayerSlashArc(actor, ARC_COMBO_1);
				}
			}
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_2 -> {
				if (st.tick == WeaponActionTimeline.GS_COMBO_2.impactTick() && st.markBeat(1)) {
					FrostSlashArcRenderer.spawnPlayerSlashArc(actor, ARC_COMBO_2);
				}
			}
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_3 -> {
				if (st.tick == WeaponActionTimeline.GS_COMBO_3.impactTick() && st.markBeat(1)) {
					FrostSlashArcRenderer.spawnPlayerSlashArc(actor, ARC_COMBO_3);
				}
			}
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_4 -> {
				if (st.tick == WeaponActionTimeline.GS_COMBO_4.impactTick() - 1 && st.markBeat(1)) {
					FrostSlashArcRenderer.spawnPlayerSlashArc(actor, ARC_COMBO_4);
				}
			}
			case EclipseGreatswordStateS2CPacket.ANIM_PARRY_COUNTER -> {
				if (st.tick == WeaponActionTimeline.GS_PARRY_COUNTER.impactTick() && st.markBeat(1)) {
					FrostSlashArcRenderer.spawnPlayerSlashArc(actor, ARC_PARRY_COUNTER);
				}
			}
			case EclipseGreatswordStateS2CPacket.ANIM_SKILL_V -> {
				if (st.tick == WeaponActionTimeline.GS_SKILL_V_ARC_TICK && st.markBeat(1)) {
					FrostSlashArcRenderer.spawnGiantVerticalCleaveArc(actor, st.lockedYaw);
				}
			}
			default -> {}
		}
	}

	@Nullable
	public static ClientAnimState getAnimState(int playerEntityId) {
		return PLAYER_ANIMS.get(playerEntityId);
	}

	/**
	 * Returns {@code true} while the local player is strictly Movement Locked during Greatsword
	 * Skill {@code [V]} (Ticks {@code 0..38}).
	 * Auto-unlocks immediately on death, slot swap, disconnect, or after the lock window expires.
	 */
	public static boolean isLocalPlayerMovementLocked(Player player) {
		if (!localMovementLocked || player == null || !player.isAlive()) {
			return false;
		}
		if (!(player.getMainHandItem().getItem() instanceof EclipseFrostGreatswordItem)) {
			localMovementLocked = false;
			return false;
		}
		ClientAnimState st = PLAYER_ANIMS.get(player.getId());
		if (st == null || !st.isActive()) {
			localMovementLocked = false;
			return false;
		}
		if (st.animId == EclipseGreatswordStateS2CPacket.ANIM_SKILL_V) {
			return st.tick < WeaponActionTimeline.GS_SKILL_V_LOCK_TICKS;
		}
		localMovementLocked = false;
		return false;
	}

	public static int getLocalCdV() {
		return localCdV;
	}

	public static int getLocalParryCounterTicks() {
		return localParryCounterTicks;
	}

	public static boolean isUltActive(int playerEntityId) {
		ClientAnimState st = PLAYER_ANIMS.get(playerEntityId);
		return st != null && st.isActive() && st.animId == EclipseGreatswordStateS2CPacket.ANIM_SKILL_V;
	}

	public static final class ClientAnimState {
		public byte animId = EclipseGreatswordStateS2CPacket.ANIM_NONE;
		public int tick = 0;
		public int duration = 1;
		public int hitstopTicks = 0;
		public int firedBeatMask = 0;
		public float lockedYaw = 0.0f;

		// Katana Combo Follow-Through Hold state (eliminates upright snap between heavy hits!)
		public byte holdAnimId = EclipseGreatswordStateS2CPacket.ANIM_NONE;
		public int holdTicksRemaining = 0;
		public int recoverTicksRemaining = 0;

		public boolean isActive() {
			return animId != EclipseGreatswordStateS2CPacket.ANIM_NONE && tick < duration;
		}

		public boolean isHoldingCombo() {
			return !isActive() && holdAnimId != EclipseGreatswordStateS2CPacket.ANIM_NONE && holdTicksRemaining > 0;
		}

		public boolean isRecoveringCombo() {
			return !isActive() && holdTicksRemaining <= 0 && recoverTicksRemaining > 0
				&& holdAnimId != EclipseGreatswordStateS2CPacket.ANIM_NONE;
		}

		public float recoveryFraction(float partialTick) {
			float rem = Math.max(0.0f, recoverTicksRemaining - partialTick);
			return Mth.clamp(1.0f - rem / (float) WeaponActionTimeline.GS_COMBO_RECOVER_TICKS, 0.0f, 1.0f);
		}

		public boolean markBeat(int bit) {
			if ((firedBeatMask & bit) != 0) return false;
			firedBeatMask |= bit;
			return true;
		}

		public float exactTick(float partialTick) {
			return (hitstopTicks > 0) ? (float) tick : (tick + partialTick);
		}

		public float progress(float partialTick) {
			return Mth.clamp(exactTick(partialTick) / (float) Math.max(1, duration), 0.0f, 1.0f);
		}
	}
}

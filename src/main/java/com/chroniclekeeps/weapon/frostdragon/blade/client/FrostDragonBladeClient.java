package com.chroniclekeeps.weapon.frostdragon.blade.client;

import com.chroniclekeeps.weapon.frostdragon.WeaponActionTimeline;
import com.chroniclekeeps.weapon.frostdragon.blade.FrostBladeStateS2CPacket;
import com.chroniclekeeps.weapon.frostdragon.blade.FrostDragonBladeItem;
import com.chroniclekeeps.weapon.frostdragon.client.FrostSlashArcRenderer;
import com.chroniclekeeps.weapon.frostdragon.client.FrostSlashArcRenderer.SlashArcSpec;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Isolated Client Initializer for <b>Băng Long Tinh Kiếm</b> ({@code frost_dragon_blade} — pure melee frost sword):
 * manages Katana-smooth {@code Combo Follow-Through Hold} state, 1:1 synced {@link FrostSlashArcRenderer} crescent arcs,
 * 3D lunge vortex renderer, Raycasted Ultimate camera, and melee skill HUD.
 */
public final class FrostDragonBladeClient {
	private static final Map<Integer, ClientAnimState> PLAYER_ANIMS = new HashMap<>();

	// =========================================================================
	// KATANA-GRADE SINGLE-BLADE CRESCENT SLASH ARC SPECS (FULL_BRIGHT #F2FFFF -> #5CD8FF)
	// =========================================================================
	private static final SlashArcSpec ARC_COMBO_1 = new SlashArcSpec(
		+38.0f, +1.0f, 152.0f, 2.25f, 0.56f, 0.08f, 2.5f, 4.0f, 0.25f, 1.15f, true, true, FrostSlashArcRenderer.STYLE_SINGLE_BLADE);
	private static final SlashArcSpec ARC_COMBO_2 = new SlashArcSpec(
		+35.0f, -1.0f, 150.0f, 2.25f, 0.56f, 0.08f, 2.5f, 4.0f, 0.25f, 1.15f, true, true, FrostSlashArcRenderer.STYLE_SINGLE_BLADE);
	private static final SlashArcSpec ARC_COMBO_3 = new SlashArcSpec(
		  0.0f, +1.0f, 165.0f, 2.40f, 0.60f, 0.09f, 2.5f, 4.0f, 0.28f, 1.12f, true, false, FrostSlashArcRenderer.STYLE_SINGLE_BLADE);
	private static final SlashArcSpec ARC_COMBO_5 = new SlashArcSpec(
		+72.0f, +1.0f, 156.0f, 2.60f, 0.66f, 0.10f, 3.0f, 4.5f, 0.35f, 1.25f, true, false, FrostSlashArcRenderer.STYLE_SINGLE_BLADE);
	private static final SlashArcSpec ARC_PARRY_COUNTER = new SlashArcSpec(
		-12.0f, +1.0f, 172.0f, 2.45f, 0.62f, 0.09f, 2.5f, 4.5f, 0.30f, 1.15f, true, false, FrostSlashArcRenderer.STYLE_SINGLE_BLADE);

	// Skill [V] Liên Hoàn Kiếm Vũ — 5 Advancing Melee Crescent Cuts
	private static final SlashArcSpec ARC_ULT_1 = new SlashArcSpec(
		  0.0f, +1.0f, 160.0f, 2.35f, 0.58f, 0.09f, 2.5f, 4.0f, 0.25f, 1.12f, true, false, FrostSlashArcRenderer.STYLE_SINGLE_BLADE);
	private static final SlashArcSpec ARC_ULT_2 = new SlashArcSpec(
		+35.0f, -1.0f, 155.0f, 2.35f, 0.58f, 0.09f, 2.5f, 4.0f, 0.25f, 1.15f, true, false, FrostSlashArcRenderer.STYLE_SINGLE_BLADE);
	private static final SlashArcSpec ARC_ULT_3 = new SlashArcSpec(
		 -8.0f, +1.0f, 220.0f, 2.50f, 0.64f, 0.10f, 3.0f, 4.5f, 0.10f, 1.12f, true, false, FrostSlashArcRenderer.STYLE_SINGLE_BLADE);
	private static final SlashArcSpec ARC_ULT_4 = new SlashArcSpec(
		+45.0f, +1.0f, 160.0f, 2.40f, 0.60f, 0.09f, 2.5f, 4.0f, 0.28f, 1.18f, true, false, FrostSlashArcRenderer.STYLE_SINGLE_BLADE);
	private static final SlashArcSpec ARC_ULT_5 = new SlashArcSpec(
		+90.0f, +1.0f, 158.0f, 2.70f, 0.74f, 0.12f, 3.0f, 5.0f, 0.42f, 1.28f, false, false, FrostSlashArcRenderer.STYLE_SINGLE_BLADE);

	private static int localCdV = 0;
	private static int localParryCounterTicks = 0;

	private static float shakeIntensity = 0.0f;
	private static int shakeTicksRemaining = 0;
	private static int shakeDurationTotal = 1;

	private FrostDragonBladeClient() {}

	public static void register() {
		FrostDragonBladeItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return FrostDragonBladeItemRenderer.getShared();
			}
		}));

		LivingEntityFeatureRendererRegistrationCallback.EVENT.register((entityType, entityRenderer, registrationHelper, context) -> {
			if (entityRenderer instanceof PlayerRenderer playerRenderer) {
				registrationHelper.register(new FrostDragonBladeHipLayer(playerRenderer));
			}
		});

		ClientPlayNetworking.registerGlobalReceiver(FrostBladeStateS2CPacket.TYPE, (pkt, ctx) ->
			ctx.client().execute(() -> handleServerPacket(ctx.client(), pkt))
		);

		ClientTickEvents.END_CLIENT_TICK.register(FrostDragonBladeClient::onClientTick);

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			PLAYER_ANIMS.clear();
			localCdV = localParryCounterTicks = 0;
			shakeTicksRemaining = 0;
		});
	}

	private static void handleServerPacket(Minecraft mc, FrostBladeStateS2CPacket pkt) {
		boolean isLocal = mc.player != null && pkt.playerEntityId() == mc.player.getId();
		if (isLocal) {
			localCdV = pkt.cdV();
			localParryCounterTicks = pkt.parryCounterWindowTicks();
		}

		byte id = pkt.animId();
		boolean suppressCameraForUltV = (id == FrostBladeStateS2CPacket.ANIM_SKILL_V);
		if (!suppressCameraForUltV && mc.player != null) {
			ClientAnimState localSt = PLAYER_ANIMS.get(mc.player.getId());
			if (localSt != null && localSt.isActive() && localSt.animId == FrostBladeStateS2CPacket.ANIM_SKILL_V) {
				suppressCameraForUltV = true;
			}
		}
		if (!suppressCameraForUltV && pkt.shakeIntensity() > 0.01f && pkt.shakeDurationTicks() > 0 && mc.player != null) {
			double distSqr = mc.player.distanceToSqr(pkt.originX(), pkt.originY(), pkt.originZ());
			double maxDist = 24.0D;
			if (distSqr < maxDist * maxDist) {
				float atten = 1.0f - (float) (Math.sqrt(distSqr) / maxDist);
				float scaled = pkt.shakeIntensity() * atten;
				if (scaled >= shakeIntensity || shakeTicksRemaining <= 0) {
					shakeIntensity = scaled;
					shakeTicksRemaining = pkt.shakeDurationTicks();
					shakeDurationTotal = Math.max(1, pkt.shakeDurationTicks());
				}
			}
		}

		if (id == FrostBladeStateS2CPacket.ANIM_COOLDOWNS_ONLY) return;
		if (id == FrostBladeStateS2CPacket.ANIM_HITSTOP_ONLY) {
			ClientAnimState existing = PLAYER_ANIMS.get(pkt.playerEntityId());
			if (existing != null && pkt.hitstopTicks() > 0) {
				existing.hitstopTicks = Math.max(existing.hitstopTicks, pkt.hitstopTicks());
			}
			return;
		}
		if (id == FrostBladeStateS2CPacket.ANIM_NONE) {
			PLAYER_ANIMS.remove(pkt.playerEntityId());
			return;
		}

		ClientAnimState st = PLAYER_ANIMS.computeIfAbsent(pkt.playerEntityId(), k -> new ClientAnimState());
		st.animId = id;
		st.tick = 0;
		st.duration = Math.max(1, pkt.durationTicks());
		st.hitstopTicks = Math.max(0, pkt.hitstopTicks());
		st.holdAnimId = FrostBladeStateS2CPacket.ANIM_NONE;
		st.holdTicksRemaining = 0;
		st.recoverTicksRemaining = 0;
		st.firedBeatMask = 0;
		if (isLocal && id == FrostBladeStateS2CPacket.ANIM_SKILL_V) {
			// 100% pure player-controlled camera during Skill [V]: ZERO pan, ZERO rotation, ZERO shake, ZERO FOV!
			shakeTicksRemaining = 0;
		}
	}

	private static void onClientTick(Minecraft mc) {
		if (shakeTicksRemaining > 0) shakeTicksRemaining--;
		if (localCdV > 0) localCdV--;
		if (localParryCounterTicks > 0) localParryCounterTicks--;

		Iterator<Map.Entry<Integer, ClientAnimState>> it = PLAYER_ANIMS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Integer, ClientAnimState> entry = it.next();
			ClientAnimState st = entry.getValue();

			// Handle Combo Follow-Through Hold & 6-tick smooth recovery when active swing is complete!
			if (st.animId == FrostBladeStateS2CPacket.ANIM_NONE) {
				if (st.holdTicksRemaining > 0) {
					st.holdTicksRemaining--;
					st.holdElapsed++;
					if (st.holdTicksRemaining == 0) {
						st.recoverTicksRemaining = WeaponActionTimeline.FB_COMBO_RECOVER_TICKS;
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

			// Fire exact Parametric 3D Crescent Slash Arcs locked 1:1 to WeaponActionTimeline!
			if (mc.level != null) {
				Entity ent = mc.level.getEntity(entry.getKey());
				if (ent instanceof Player actor) {
					dispatchTimelineVfx(actor, st);
				}
			}

			if (st.tick >= st.duration) {
				boolean enterHold = st.animId >= FrostBladeStateS2CPacket.ANIM_COMBO_1
					&& st.animId <= FrostBladeStateS2CPacket.ANIM_COMBO_4;
				if (enterHold) {
					st.holdAnimId = st.animId;
					st.holdTicksRemaining = WeaponActionTimeline.FB_COMBO_HOLD_TICKS;
					st.holdElapsed = 0;
					st.animId = FrostBladeStateS2CPacket.ANIM_NONE;
				} else {
					it.remove();
				}
			}
		}
	}

	private static void dispatchTimelineVfx(Player actor, ClientAnimState st) {
		switch (st.animId) {
			case FrostBladeStateS2CPacket.ANIM_COMBO_1 -> {
				if (st.tick == WeaponActionTimeline.FB_COMBO_1.impactTick() && st.markBeat(1)) {
					FrostSlashArcRenderer.spawnPlayerSlashArc(actor, ARC_COMBO_1);
				}
			}
			case FrostBladeStateS2CPacket.ANIM_COMBO_2 -> {
				if (st.tick == WeaponActionTimeline.FB_COMBO_2.impactTick() && st.markBeat(1)) {
					FrostSlashArcRenderer.spawnPlayerSlashArc(actor, ARC_COMBO_2);
				}
			}
			case FrostBladeStateS2CPacket.ANIM_COMBO_3 -> {
				if (st.tick == WeaponActionTimeline.FB_COMBO_3.impactTick() && st.markBeat(1)) {
					FrostSlashArcRenderer.spawnPlayerSlashArc(actor, ARC_COMBO_3);
				}
			}
			case FrostBladeStateS2CPacket.ANIM_COMBO_4 -> {
				if (st.tick == WeaponActionTimeline.FB_COMBO_4.impactTick() && st.markBeat(1)) {
					FrostSlashArcRenderer.spawnThrustNeedle(actor, 2.80f);
				}
			}
			case FrostBladeStateS2CPacket.ANIM_COMBO_5 -> {
				if (st.tick == WeaponActionTimeline.FB_COMBO_5.impactTick() && st.markBeat(1)) {
					FrostSlashArcRenderer.spawnPlayerSlashArc(actor, ARC_COMBO_5);
				}
			}
			case FrostBladeStateS2CPacket.ANIM_PARRY_COUNTER -> {
				if (st.tick == WeaponActionTimeline.FB_PARRY_COUNTER.impactTick() && st.markBeat(1)) {
					FrostSlashArcRenderer.spawnPlayerSlashArc(actor, ARC_PARRY_COUNTER);
				}
			}
			case FrostBladeStateS2CPacket.ANIM_SKILL_V -> {
				if (st.tick == WeaponActionTimeline.FB_SKILL_V_HIT_1 && st.markBeat(1)) {
					FrostSlashArcRenderer.spawnPlayerSlashArc(actor, ARC_ULT_1);
				} else if (st.tick == WeaponActionTimeline.FB_SKILL_V_HIT_2 && st.markBeat(2)) {
					FrostSlashArcRenderer.spawnPlayerSlashArc(actor, ARC_ULT_2);
				} else if (st.tick == WeaponActionTimeline.FB_SKILL_V_HIT_3 && st.markBeat(4)) {
					FrostSlashArcRenderer.spawnPlayerSlashArc(actor, ARC_ULT_3);
				} else if (st.tick == WeaponActionTimeline.FB_SKILL_V_HIT_4 && st.markBeat(8)) {
					FrostSlashArcRenderer.spawnPlayerSlashArc(actor, ARC_ULT_4);
				} else if (st.tick == WeaponActionTimeline.FB_SKILL_V_HIT_5 && st.markBeat(16)) {
					FrostSlashArcRenderer.spawnPlayerSlashArc(actor, ARC_ULT_5);
					FrostSlashArcRenderer.spawnFinisherCrystalShards(actor);
				}
			}
			default -> {}
		}
	}

	@Nullable
	public static ClientAnimState getAnimState(int playerEntityId) {
		return PLAYER_ANIMS.get(playerEntityId);
	}

	public static float getYawShakeDegrees(float partialTick) {
		if (shakeTicksRemaining <= 0) return 0.0f;
		float decay = Math.max(0.0f, (shakeTicksRemaining - partialTick) / shakeDurationTotal);
		return Mth.sin((shakeTicksRemaining - partialTick) * 3.3f) * shakeIntensity * decay;
	}

	public static float getPitchShakeDegrees(float partialTick) {
		if (shakeTicksRemaining <= 0) return 0.0f;
		float decay = Math.max(0.0f, (shakeTicksRemaining - partialTick) / shakeDurationTotal);
		return Mth.cos((shakeTicksRemaining - partialTick) * 3.8f + 1.0f) * shakeIntensity * 0.68f * decay;
	}

	public static int getLocalCdV() {
		return localCdV;
	}

	public static int getLocalParryCounterTicks() {
		return localParryCounterTicks;
	}

	public static boolean isUltActive(int playerEntityId) {
		ClientAnimState st = PLAYER_ANIMS.get(playerEntityId);
		return st != null && st.isActive() && st.animId == FrostBladeStateS2CPacket.ANIM_SKILL_V;
	}

	public static final class ClientAnimState {
		public byte animId = FrostBladeStateS2CPacket.ANIM_NONE;
		public int tick = 0;
		public int duration = 1;
		public int hitstopTicks = 0;
		public int firedBeatMask = 0;

		// Katana Combo Follow-Through Hold state (eliminates upright snap between combo hits!)
		public byte holdAnimId = FrostBladeStateS2CPacket.ANIM_NONE;
		public int holdTicksRemaining = 0;
		public int holdElapsed = 0;
		public int recoverTicksRemaining = 0;

		public boolean isActive() {
			return animId != FrostBladeStateS2CPacket.ANIM_NONE && tick < duration;
		}

		public boolean isHoldingCombo() {
			return !isActive() && holdAnimId != FrostBladeStateS2CPacket.ANIM_NONE && holdTicksRemaining > 0;
		}

		public boolean isRecoveringCombo() {
			return !isActive() && holdTicksRemaining <= 0 && recoverTicksRemaining > 0
				&& holdAnimId != FrostBladeStateS2CPacket.ANIM_NONE;
		}

		public float recoveryFraction(float partialTick) {
			float rem = Math.max(0.0f, recoverTicksRemaining - partialTick);
			return Mth.clamp(1.0f - rem / (float) WeaponActionTimeline.FB_COMBO_RECOVER_TICKS, 0.0f, 1.0f);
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

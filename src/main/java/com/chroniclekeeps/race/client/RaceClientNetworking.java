package com.chroniclekeeps.race.client;

import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.RaceNetworking;
import com.chroniclekeeps.race.RaceWeightConfig;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/**
 * Client-side Fabric networking receivers for the Single-Race Roulette UI & live attachment sync.
 */
public final class RaceClientNetworking {
	private RaceClientNetworking() {
	}

	public static void registerClientReceivers() {
		ClientPlayNetworking.registerGlobalReceiver(RaceNetworking.OpenRaceRouletteS2CPayload.TYPE, (payload, context) -> {
			RaceWeightConfig.Snapshot syncedConfig = RaceWeightConfig.fromSyncedWeights(
				payload.orderedWeights(),
				payload.enablePity(),
				payload.pitySpinCount()
			);
			context.client().execute(() -> {
				Minecraft mc = context.client();
				mc.setScreen(new RaceRouletteScreen(syncedConfig, payload.playerPityCounter(), payload.pendingSpinRace()));
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(RaceNetworking.RaceSpinResultS2CPayload.TYPE, (payload, context) -> {
			context.client().execute(() -> {
				Minecraft mc = context.client();
				if (mc.screen instanceof RaceRouletteScreen rouletteScreen) {
					rouletteScreen.startSpinAnimation(payload.wonRace(), payload.newPityCounter(), payload.pityTriggered());
				}
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(RaceNetworking.SyncRaceS2CPayload.TYPE, (payload, context) -> {
			context.client().execute(() -> {
				Minecraft mc = context.client();
				if (mc.player != null) {
					var previous = ModAttachments.getData(mc.player);
					var incoming = payload.data();
					ModAttachments.setData(mc.player, incoming);
					if (previous.race() != incoming.race() || previous.wingsVisible() != incoming.wingsVisible()) {
						RaceWingsClientHandler.resetPlayerState(mc.player.getUUID());
					}
					// If the player just claimed their rolled race and the roulette screen is still open, close it smoothly
					if (incoming.hasChosenRace() && mc.screen instanceof RaceRouletteScreen) {
						mc.setScreen(null);
					}
				}
			});
		});
	}

	public static void sendRequestSpin() {
		ClientPlayNetworking.send(RaceNetworking.RequestRaceSpinC2SPayload.INSTANCE);
	}

	public static void sendClaimSpunRace() {
		ClientPlayNetworking.send(RaceNetworking.ClaimSpunRaceC2SPayload.INSTANCE);
	}

	public static void sendToggleWings() {
		ClientPlayNetworking.send(RaceNetworking.ToggleWingsC2SPayload.INSTANCE);
	}
}


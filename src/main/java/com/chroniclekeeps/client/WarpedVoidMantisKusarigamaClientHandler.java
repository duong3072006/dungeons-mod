package com.chroniclekeeps.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/**
 * Client-tick registration bootstrap for {@link KusarigamaDualWieldClient}.
 */
public final class WarpedVoidMantisKusarigamaClientHandler {
	private static boolean registered = false;

	private WarpedVoidMantisKusarigamaClientHandler() {
	}

	public static void register() {
		if (registered) {
			return;
		}
		registered = true;
		ClientTickEvents.END_CLIENT_TICK.register(KusarigamaDualWieldClient::tickClient);
	}
}

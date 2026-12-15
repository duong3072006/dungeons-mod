package com.chroniclekeeps.client.sketchfab;

import com.chroniclekeeps.entity.sketchfab.AbstractSketchfabMob;
import com.chroniclekeeps.entity.sketchfab.SketchfabMobAnimS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.world.entity.Entity;

public final class SketchfabClientNetworking {
	private SketchfabClientNetworking() {}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(SketchfabMobAnimS2CPacket.TYPE, (payload, context) ->
			context.client().execute(() -> {
				if (context.client().level == null) return;
				Entity e = context.client().level.getEntity(payload.entityId());
				if (e instanceof AbstractSketchfabMob mob) {
					mob.applyClientAnimPacket(payload.actionType(), payload.durationTicks());
				}
			})
		);
	}
}

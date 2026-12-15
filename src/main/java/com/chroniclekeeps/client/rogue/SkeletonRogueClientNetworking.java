package com.chroniclekeeps.client.rogue;

import com.chroniclekeeps.entity.rogue.SkeletonRogueAnimS2CPacket;
import com.chroniclekeeps.entity.rogue.SkeletonRogueEntity;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.world.entity.Entity;

/** Client receiver for {@link SkeletonRogueAnimS2CPacket}. */
public final class SkeletonRogueClientNetworking {
	private SkeletonRogueClientNetworking() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(SkeletonRogueAnimS2CPacket.TYPE, (payload, context) -> {
			context.client().execute(() -> {
				if (context.client().level == null) return;
				Entity e = context.client().level.getEntity(payload.entityId());
				if (e instanceof SkeletonRogueEntity rogue) {
					rogue.applyClientAnimPacket(payload.actionType(), payload.durationTicks());
				}
			});
		});
	}
}

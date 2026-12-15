package com.chroniclekeeps.entity.rogue;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Zero-lag Server->Client animation sync packet for {@link SkeletonRogueEntity}
 * (syncs {@code attack_1}, {@code attack_2}, and {@code vanish} cleanly to 60+ FPS clients).
 */
public record SkeletonRogueAnimS2CPacket(int entityId, byte actionType, int durationTicks) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<SkeletonRogueAnimS2CPacket> TYPE =
		new CustomPacketPayload.Type<>(ChronicleKeepsMod.id("skeleton_rogue_anim"));

	public static final StreamCodec<FriendlyByteBuf, SkeletonRogueAnimS2CPacket> CODEC = StreamCodec.of(
		(buf, pkt) -> {
			buf.writeVarInt(pkt.entityId);
			buf.writeByte(pkt.actionType);
			buf.writeVarInt(pkt.durationTicks);
		},
		buf -> new SkeletonRogueAnimS2CPacket(buf.readVarInt(), buf.readByte(), buf.readVarInt())
	);

	private static boolean registered = false;

	public static void registerPayloadType() {
		if (!registered) {
			PayloadTypeRegistry.playS2C().register(TYPE, CODEC);
			registered = true;
		}
	}

	public static void sendToNearby(ServerLevel level, SkeletonRogueEntity mob, byte actionType, int durationTicks) {
		SkeletonRogueAnimS2CPacket pkt = new SkeletonRogueAnimS2CPacket(mob.getId(), actionType, durationTicks);
		double maxDistSq = 64.0 * 64.0;
		for (ServerPlayer player : level.players()) {
			if (player.distanceToSqr(mob) <= maxDistSq) {
				ServerPlayNetworking.send(player, pkt);
			}
		}
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

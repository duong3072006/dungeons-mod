package com.chroniclekeeps.entity.sketchfab;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Shared S2C animation synchronization payload for all Sketchfab-recreated GeckoLib entities
 * (Mega Warden, Crystal Spider, End Wyvern, Glyphid Praetorian).
 */
public record SketchfabMobAnimS2CPacket(int entityId, byte actionType, int durationTicks) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<SketchfabMobAnimS2CPacket> TYPE =
		new CustomPacketPayload.Type<>(ChronicleKeepsMod.id("sketchfab_mob_anim"));

	public static final StreamCodec<FriendlyByteBuf, SketchfabMobAnimS2CPacket> STREAM_CODEC =
		StreamCodec.of(
			(buf, pkt) -> {
				buf.writeVarInt(pkt.entityId);
				buf.writeByte(pkt.actionType);
				buf.writeVarInt(pkt.durationTicks);
			},
			buf -> new SketchfabMobAnimS2CPacket(buf.readVarInt(), buf.readByte(), buf.readVarInt())
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void registerPayloadType() {
		PayloadTypeRegistry.playS2C().register(TYPE, STREAM_CODEC);
	}

	public static void sendToNearby(ServerLevel level, AbstractSketchfabMob mob, byte actionType, int durationTicks) {
		SketchfabMobAnimS2CPacket pkt = new SketchfabMobAnimS2CPacket(mob.getId(), actionType, durationTicks);
		for (ServerPlayer player : PlayerLookup.tracking(mob)) {
			ServerPlayNetworking.send(player, pkt);
		}
	}
}

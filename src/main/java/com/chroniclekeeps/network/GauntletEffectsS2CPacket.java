package com.chroniclekeeps.network;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Server-to-Client packet ({@code chroniclekeeps:gauntlet_effects}) synchronizing Sentinel Gauntlets
 * dual-hand slam/alternating-punch animations and distance-attenuated seismic camera shake.
 * Strictly server-safe: ZERO {@code net.minecraft.client.*} imports.
 */
public record GauntletEffectsS2CPacket(
	int casterEntityId,
	byte actionType,
	float shakeIntensity,
	int shakeDurationTicks,
	double originX,
	double originY,
	double originZ,
	float maxRadius
) implements CustomPacketPayload {
	public static final byte ACTION_SHAKE_ONLY   = 0;
	public static final byte ACTION_SLAM_LINE    = 1;
	public static final byte ACTION_SLAM_RING    = 2;
	public static final byte ACTION_PUNCH_LEFT   = 3;
	public static final byte ACTION_PUNCH_RIGHT  = 4;

	public static final CustomPacketPayload.Type<GauntletEffectsS2CPacket> TYPE =
		new CustomPacketPayload.Type<>(ChronicleKeepsMod.id("gauntlet_effects"));

	public static final StreamCodec<RegistryFriendlyByteBuf, GauntletEffectsS2CPacket> STREAM_CODEC =
		StreamCodec.of(GauntletEffectsS2CPacket::encode, GauntletEffectsS2CPacket::decode);

	private static void encode(RegistryFriendlyByteBuf buf, GauntletEffectsS2CPacket p) {
		ByteBufCodecs.VAR_INT.encode(buf, p.casterEntityId);
		buf.writeByte(p.actionType);
		buf.writeFloat(p.shakeIntensity);
		ByteBufCodecs.VAR_INT.encode(buf, p.shakeDurationTicks);
		buf.writeDouble(p.originX);
		buf.writeDouble(p.originY);
		buf.writeDouble(p.originZ);
		buf.writeFloat(p.maxRadius);
	}

	private static GauntletEffectsS2CPacket decode(RegistryFriendlyByteBuf buf) {
		int casterId = ByteBufCodecs.VAR_INT.decode(buf);
		byte action = buf.readByte();
		float intensity = buf.readFloat();
		int duration = ByteBufCodecs.VAR_INT.decode(buf);
		double ox = buf.readDouble();
		double oy = buf.readDouble();
		double oz = buf.readDouble();
		float maxR = buf.readFloat();
		return new GauntletEffectsS2CPacket(casterId, action, intensity, duration, ox, oy, oz, maxR);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void registerPayloadType() {
		PayloadTypeRegistry.playS2C().register(TYPE, STREAM_CODEC);
	}

	/** Broadcasts gauntlet animation + optional distance-attenuated seismic camera impulse to nearby players. */
	public static void sendToNearby(
		ServerLevel level,
		int casterEntityId,
		byte actionType,
		Vec3 origin,
		float shakeIntensity,
		int shakeDurationTicks,
		float maxRadius
	) {
		if (level == null) {
			return;
		}
		float clampedRadius = Math.max(6.0f, Math.min(32.0f, maxRadius));
		double sendRangeSq = Math.max(clampedRadius, 28.0f) * Math.max(clampedRadius, 28.0f);
		GauntletEffectsS2CPacket pkt = new GauntletEffectsS2CPacket(
			casterEntityId,
			actionType,
			Math.max(0.0f, Math.min(1.0f, shakeIntensity)),
			Math.max(0, Math.min(24, shakeDurationTicks)),
			origin.x, origin.y, origin.z,
			clampedRadius
		);
		for (ServerPlayer sp : level.players()) {
			if (sp.distanceToSqr(origin.x, origin.y, origin.z) <= sendRangeSq) {
				ServerPlayNetworking.send(sp, pkt);
			}
		}
	}
}


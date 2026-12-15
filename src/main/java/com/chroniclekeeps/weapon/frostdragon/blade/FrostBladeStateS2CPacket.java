package com.chroniclekeeps.weapon.frostdragon.blade;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Server -> Client synchronization packet for {@link FrostDragonBladeItem}:
 * syncs full-body animations, hitstop, Perfect Parry counter window, camera shake, and skill cooldowns.
 */
public record FrostBladeStateS2CPacket(
	int playerEntityId,
	byte animId,
	int durationTicks,
	int hitstopTicks,
	int parryCounterWindowTicks,
	float shakeIntensity,
	int shakeDurationTicks,
	int cdV,
	double originX,
	double originY,
	double originZ
) implements CustomPacketPayload {

	public static final byte ANIM_NONE           = 0;
	public static final byte ANIM_COMBO_1        = 1; // Sương Khởi Trảm (8t)
	public static final byte ANIM_COMBO_2        = 2; // Long Dực Phản Liêu (8t)
	public static final byte ANIM_COMBO_3        = 3; // Hàn Phong Hoành Tảo (9t)
	public static final byte ANIM_COMBO_4        = 4; // Tật Băng Song Thứ (9t)
	public static final byte ANIM_COMBO_5        = 5; // Ngưng Sương Liệt Trảm (12t)
	public static final byte ANIM_PARRY_FLASH    = 6; // Perfect Parry knock-aside burst (8t)
	public static final byte ANIM_PARRY_COUNTER  = 7; // Băng Nha Phản Kích (10t)
	public static final byte ANIM_SKILL_V        = 10; // Liên Hoàn Kiếm Vũ (40t)
	public static final byte ANIM_HITSTOP_ONLY   = 11;
	public static final byte ANIM_COOLDOWNS_ONLY = 12;

	public static final Type<FrostBladeStateS2CPacket> TYPE =
		new Type<>(ChronicleKeepsMod.id("frost_blade_state_s2c"));

	public static final StreamCodec<FriendlyByteBuf, FrostBladeStateS2CPacket> CODEC =
		StreamCodec.of(
			(buf, pkt) -> {
				buf.writeVarInt(pkt.playerEntityId);
				buf.writeByte(pkt.animId);
				buf.writeVarInt(pkt.durationTicks);
				buf.writeVarInt(pkt.hitstopTicks);
				buf.writeVarInt(pkt.parryCounterWindowTicks);
				buf.writeFloat(pkt.shakeIntensity);
				buf.writeVarInt(pkt.shakeDurationTicks);
				buf.writeVarInt(pkt.cdV);
				buf.writeDouble(pkt.originX);
				buf.writeDouble(pkt.originY);
				buf.writeDouble(pkt.originZ);
			},
			buf -> new FrostBladeStateS2CPacket(
				buf.readVarInt(),
				buf.readByte(),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readFloat(),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readDouble(),
				buf.readDouble(),
				buf.readDouble()
			)
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void registerPayloadType() {
		PayloadTypeRegistry.playS2C().register(TYPE, CODEC);
	}

	public static void sendToTrackingAndSelf(
		ServerPlayer actor,
		byte animId,
		int durationTicks,
		int hitstopTicks,
		int parryCounterWindowTicks,
		float shakeIntensity,
		int shakeDurationTicks,
		int cdV
	) {
		Vec3 pos = actor.position();
		FrostBladeStateS2CPacket pkt = new FrostBladeStateS2CPacket(
			actor.getId(), animId, durationTicks, hitstopTicks, parryCounterWindowTicks,
			shakeIntensity, shakeDurationTicks,
			cdV,
			pos.x, pos.y, pos.z
		);
		ServerPlayNetworking.send(actor, pkt);
		if (actor.level() instanceof ServerLevel) {
			for (ServerPlayer watcher : PlayerLookup.tracking(actor)) {
				if (watcher != actor) {
					ServerPlayNetworking.send(watcher, pkt);
				}
			}
		}
	}
}

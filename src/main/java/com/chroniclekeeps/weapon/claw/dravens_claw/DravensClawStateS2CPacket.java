package com.chroniclekeeps.weapon.claw.dravens_claw;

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
 * Isolated Server -&gt; Client synchronization packet for <b>Móng Vuốt Draven</b> ({@link DravensClawItem}).
 * Syncs exact timeline actions, hitstop, Perfect Parry counter window, subtle impact shake (zero camera cutscenes!),
 * and HUD skill cooldowns.
 */
public record DravensClawStateS2CPacket(
	int playerEntityId,
	byte animId,
	int durationTicks,
	int hitstopTicks,
	int parryCounterWindowTicks,
	float shakeIntensity,
	int shakeDurationTicks,
	int cdV
) implements CustomPacketPayload {

	public static final byte ANIM_NONE           = 0;
	public static final byte ANIM_COMBO_1        = 1;
	public static final byte ANIM_COMBO_2        = 2;
	public static final byte ANIM_COMBO_3        = 3;
	public static final byte ANIM_COMBO_4        = 4;
	public static final byte ANIM_COMBO_5        = 5;
	public static final byte ANIM_PARRY_FLASH    = 6;
	public static final byte ANIM_PARRY_COUNTER  = 7;
	public static final byte ANIM_SKILL_V        = 10;
	public static final byte ANIM_HITSTOP_ONLY   = 11;
	public static final byte ANIM_COOLDOWNS_ONLY = 12;

	public static final Type<DravensClawStateS2CPacket> TYPE =
		new Type<>(ChronicleKeepsMod.id("dravens_claw_state_s2c"));

	public static final StreamCodec<FriendlyByteBuf, DravensClawStateS2CPacket> CODEC =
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
			},
			buf -> new DravensClawStateS2CPacket(
				buf.readVarInt(),
				buf.readByte(),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readFloat(),
				buf.readVarInt(),
				buf.readVarInt()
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
		DravensClawStateS2CPacket pkt = new DravensClawStateS2CPacket(
			actor.getId(), animId, durationTicks, hitstopTicks, parryCounterWindowTicks,
			shakeIntensity, shakeDurationTicks,
			cdV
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

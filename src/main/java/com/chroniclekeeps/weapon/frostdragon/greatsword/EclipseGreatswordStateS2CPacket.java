package com.chroniclekeeps.weapon.frostdragon.greatsword;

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
 * Server -> Client synchronization payload for {@link EclipseFrostGreatswordItem}:
 * broadcasts active two-handed combo/skill/parry-counter animations, 2-tick Hitstop freezes,
 * Perfect Parry counter window, camera shake impulses, and Server-authoritative cooldowns (R / G / V).
 */
public record EclipseGreatswordStateS2CPacket(
	int playerEntityId,
	byte animId,
	int durationTicks,
	int hitstopTicks,
	int parryCounterWindowTicks,
	float shakeIntensity,
	int shakeDurationTicks,
	int cdV,
	boolean movementLocked,
	double originX,
	double originY,
	double originZ
) implements CustomPacketPayload {

	public static final byte ANIM_NONE           = 0;
	public static final byte ANIM_COMBO_1        = 1;  // Hắc Băng Hoành Phá (13t)
	public static final byte ANIM_COMBO_2        = 2;  // Nghịch Long Thượng Kích (13t)
	public static final byte ANIM_COMBO_3        = 3;  // Toàn Phong Trọng Trảm (15t)
	public static final byte ANIM_COMBO_4        = 4;  // Liệt Địa Băng Trụ (19t)
	public static final byte ANIM_SKILL_V        = 7;  // Hắc Long Diệt Thế Trảm (42t)
	public static final byte ANIM_PARRY_FLASH    = 8;  // Perfect Parry deflect recoil (10t)
	public static final byte ANIM_HITSTOP_ONLY   = 9;  // Apply hitstop + shake without resetting active anim
	public static final byte ANIM_COOLDOWNS_ONLY = 10; // Sync cooldown HUD only
	public static final byte ANIM_PARRY_COUNTER  = 11; // Hắc Long Phản Trảm (13t, 150% counter riposte!)

	public static final Type<EclipseGreatswordStateS2CPacket> TYPE =
		new Type<>(ChronicleKeepsMod.id("eclipse_greatsword_state_s2c"));

	public static final StreamCodec<FriendlyByteBuf, EclipseGreatswordStateS2CPacket> CODEC =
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
				buf.writeBoolean(pkt.movementLocked);
				buf.writeDouble(pkt.originX);
				buf.writeDouble(pkt.originY);
				buf.writeDouble(pkt.originZ);
			},
			buf -> new EclipseGreatswordStateS2CPacket(
				buf.readVarInt(),
				buf.readByte(),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readFloat(),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readBoolean(),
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
		sendToTrackingAndSelf(
			actor, animId, durationTicks, hitstopTicks, parryCounterWindowTicks,
			shakeIntensity, shakeDurationTicks, cdV, false
		);
	}

	public static void sendToTrackingAndSelf(
		ServerPlayer actor,
		byte animId,
		int durationTicks,
		int hitstopTicks,
		int parryCounterWindowTicks,
		float shakeIntensity,
		int shakeDurationTicks,
		int cdV,
		boolean movementLocked
	) {
		Vec3 pos = actor.position();
		EclipseGreatswordStateS2CPacket pkt = new EclipseGreatswordStateS2CPacket(
			actor.getId(), animId, durationTicks, hitstopTicks, parryCounterWindowTicks,
			shakeIntensity, shakeDurationTicks,
			cdV, movementLocked,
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

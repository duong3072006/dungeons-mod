package com.chroniclekeeps.weapon.frostdragon;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.weapon.claw.dravens_claw.DravensClawCombatManager;
import com.chroniclekeeps.weapon.claw.dravens_claw.DravensClawItem;
import com.chroniclekeeps.weapon.frostdragon.blade.FrostDragonBladeCombatManager;
import com.chroniclekeeps.weapon.frostdragon.blade.FrostDragonBladeItem;
import com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseFrostGreatswordItem;
import com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseGreatswordCombatManager;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;

/**
 * Unified Client -&gt; Server weapon action/skill payload for {@link FrostDragonBladeItem},
 * {@link EclipseFrostGreatswordItem}, and {@link DravensClawItem}.
 *
 * <ul>
 *   <li>{@code skillIndex = 0}: Left-Click Combo / Parry Counter</li>
 *   <li>{@code skillIndex = 3}: Ultimate ({@code V})</li>
 * </ul>
 *
 * <p>100% Server-Authoritative routing with ZERO {@code net.minecraft.client.*} imports.
 */
public record WeaponSkillC2SPayload(int skillIndex) implements CustomPacketPayload {
	public static final int SKILL_LIGHT_COMBO = 0;
	public static final int SKILL_3_V         = 3;

	public static final Type<WeaponSkillC2SPayload> TYPE =
		new Type<>(ChronicleKeepsMod.id("weapon_skill_c2s"));

	public static final StreamCodec<FriendlyByteBuf, WeaponSkillC2SPayload> CODEC =
		StreamCodec.of(
			(buf, pkt) -> buf.writeVarInt(pkt.skillIndex),
			buf -> new WeaponSkillC2SPayload(buf.readVarInt())
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void registerPayloadAndReceiver() {
		PayloadTypeRegistry.playC2S().register(TYPE, CODEC);
		ServerPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) ->
			context.server().execute(() -> {
				ServerPlayer player = context.player();
				if (!player.isAlive() || player.isSpectator()) {
					return;
				}
				int idx = payload.skillIndex();
				if (idx != SKILL_LIGHT_COMBO && idx != SKILL_3_V) {
					return;
				}
				Item mainHand = player.getMainHandItem().getItem();
				if (mainHand instanceof FrostDragonBladeItem) {
					FrostDragonBladeCombatManager.handleSkillRequest(player, idx);
				} else if (mainHand instanceof EclipseFrostGreatswordItem) {
					EclipseGreatswordCombatManager.handleSkillRequest(player, idx);
				} else if (mainHand instanceof DravensClawItem) {
					DravensClawCombatManager.handleSkillRequest(player, idx);
				}
			})
		);
	}
}

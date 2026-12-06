package com.chroniclekeeps.race;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.List;

/**
 * Fabric 1.21.1 CustomPayload networking for the Single-Race Roulette Spin System & Client-Server state sync.
 * Fully replaces the legacy 3-choice race selection protocol with a server-authoritative weighted roulette roll.
 */
public final class RaceNetworking {
	private RaceNetworking() {
	}

	/** S2C: Opens the Race Roulette screen with live server drop-rate weights, pity status, and any pending spun race. */
	public record OpenRaceRouletteS2CPayload(
		List<Integer> orderedWeights,
		boolean enablePity,
		int pitySpinCount,
		int playerPityCounter,
		RaceType pendingSpinRace
	) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<OpenRaceRouletteS2CPayload> TYPE =
			new CustomPacketPayload.Type<>(ChronicleKeepsMod.id("open_race_roulette"));

		public static final StreamCodec<RegistryFriendlyByteBuf, OpenRaceRouletteS2CPayload> STREAM_CODEC =
			StreamCodec.composite(
				ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(16)),
				OpenRaceRouletteS2CPayload::orderedWeights,
				ByteBufCodecs.BOOL,
				OpenRaceRouletteS2CPayload::enablePity,
				ByteBufCodecs.VAR_INT,
				OpenRaceRouletteS2CPayload::pitySpinCount,
				ByteBufCodecs.VAR_INT,
				OpenRaceRouletteS2CPayload::playerPityCounter,
				RaceType.STREAM_CODEC,
				OpenRaceRouletteS2CPayload::pendingSpinRace,
				OpenRaceRouletteS2CPayload::new
			);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** C2S: Player clicks SPIN on the Race Roulette screen; server rolls 1 weighted race authoritatively. */
	public record RequestRaceSpinC2SPayload() implements CustomPacketPayload {
		public static final RequestRaceSpinC2SPayload INSTANCE = new RequestRaceSpinC2SPayload();
		public static final CustomPacketPayload.Type<RequestRaceSpinC2SPayload> TYPE =
			new CustomPacketPayload.Type<>(ChronicleKeepsMod.id("request_race_spin"));
		public static final StreamCodec<RegistryFriendlyByteBuf, RequestRaceSpinC2SPayload> STREAM_CODEC =
			StreamCodec.unit(INSTANCE);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** S2C: Delivers the server-rolled winning race to animate the client roulette wheel to a precise landing. */
	public record RaceSpinResultS2CPayload(
		RaceType wonRace,
		int newPityCounter,
		boolean pityTriggered
	) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<RaceSpinResultS2CPayload> TYPE =
			new CustomPacketPayload.Type<>(ChronicleKeepsMod.id("race_spin_result"));

		public static final StreamCodec<RegistryFriendlyByteBuf, RaceSpinResultS2CPayload> STREAM_CODEC =
			StreamCodec.composite(
				RaceType.STREAM_CODEC,
				RaceSpinResultS2CPayload::wonRace,
				ByteBufCodecs.VAR_INT,
				RaceSpinResultS2CPayload::newPityCounter,
				ByteBufCodecs.BOOL,
				RaceSpinResultS2CPayload::pityTriggered,
				RaceSpinResultS2CPayload::new
			);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** C2S: Player accepts/claims the revealed spun race after the roulette animation completes. */
	public record ClaimSpunRaceC2SPayload() implements CustomPacketPayload {
		public static final ClaimSpunRaceC2SPayload INSTANCE = new ClaimSpunRaceC2SPayload();
		public static final CustomPacketPayload.Type<ClaimSpunRaceC2SPayload> TYPE =
			new CustomPacketPayload.Type<>(ChronicleKeepsMod.id("claim_spun_race"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ClaimSpunRaceC2SPayload> STREAM_CODEC =
			StreamCodec.unit(INSTANCE);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** S2C: Explicit sync payload ensuring client UI & wing renderers immediately reflect race changes. */
	public record SyncRaceS2CPayload(PlayerRaceData data) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<SyncRaceS2CPayload> TYPE =
			new CustomPacketPayload.Type<>(ChronicleKeepsMod.id("sync_race"));

		public static final StreamCodec<RegistryFriendlyByteBuf, SyncRaceS2CPayload> STREAM_CODEC =
			StreamCodec.composite(
				PlayerRaceData.STREAM_CODEC,
				SyncRaceS2CPayload::data,
				SyncRaceS2CPayload::new
			);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** C2S: Player toggles visibility of their racial wings (Angel / Dragonborn). */
	public record ToggleWingsC2SPayload() implements CustomPacketPayload {
		public static final ToggleWingsC2SPayload INSTANCE = new ToggleWingsC2SPayload();
		public static final CustomPacketPayload.Type<ToggleWingsC2SPayload> TYPE =
			new CustomPacketPayload.Type<>(ChronicleKeepsMod.id("toggle_wings"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ToggleWingsC2SPayload> STREAM_CODEC =
			StreamCodec.unit(INSTANCE);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public static void registerPayloadsAndServerReceivers() {
		PayloadTypeRegistry.playS2C().register(OpenRaceRouletteS2CPayload.TYPE, OpenRaceRouletteS2CPayload.STREAM_CODEC);
		PayloadTypeRegistry.playS2C().register(RaceSpinResultS2CPayload.TYPE, RaceSpinResultS2CPayload.STREAM_CODEC);
		PayloadTypeRegistry.playS2C().register(SyncRaceS2CPayload.TYPE, SyncRaceS2CPayload.STREAM_CODEC);
		PayloadTypeRegistry.playC2S().register(RequestRaceSpinC2SPayload.TYPE, RequestRaceSpinC2SPayload.STREAM_CODEC);
		PayloadTypeRegistry.playC2S().register(ClaimSpunRaceC2SPayload.TYPE, ClaimSpunRaceC2SPayload.STREAM_CODEC);
		PayloadTypeRegistry.playC2S().register(ToggleWingsC2SPayload.TYPE, ToggleWingsC2SPayload.STREAM_CODEC);

		ServerPlayNetworking.registerGlobalReceiver(RequestRaceSpinC2SPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> handleSpinRequest(player));
		});

		ServerPlayNetworking.registerGlobalReceiver(ClaimSpunRaceC2SPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> handleClaimSpunRace(player));
		});

		ServerPlayNetworking.registerGlobalReceiver(ToggleWingsC2SPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> toggleWings(player));
		});
	}

	public static void toggleWings(ServerPlayer player) {
		if (player == null) return;
		PlayerRaceData current = ModAttachments.getData(player);
		if (!current.race().hasWings()) {
			player.displayClientMessage(
				Component.translatable("message.chroniclekeeps.wings_not_available").withStyle(ChatFormatting.GRAY),
				true
			);
			return;
		}
		setWingsVisible(player, !current.wingsVisible());
	}

	public static void setWingsVisible(ServerPlayer player, boolean visible) {
		if (player == null) return;
		PlayerRaceData current = ModAttachments.getData(player);
		ModAttachments.setData(player, current.withWingsVisible(visible));
		syncToClient(player);
		player.displayClientMessage(
			Component.translatable(visible ? "message.chroniclekeeps.wings_shown" : "message.chroniclekeeps.wings_hidden")
				.withStyle(visible ? ChatFormatting.GOLD : ChatFormatting.GRAY),
			true
		);
		player.level().playSound(null, player.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 0.35F, visible ? 1.45F : 0.90F);
	}

	/**
	 * Server-authoritative weighted roulette roll:
	 * - Rejects if player already has a chosen race.
	 * - If player already has a persisted pendingSpinRace (anti-relog safeguard), replays that exact result instead of re-rolling.
	 * - Otherwise performs weighted roll (respecting config/chroniclekeeps/race_weights.json & Pity System), persists immediately, and sends result.
	 */
	private static void handleSpinRequest(ServerPlayer player) {
		if (player == null) return;
		PlayerRaceData current = ModAttachments.getData(player);
		if (current.hasChosenRace()) {
			ChronicleKeepsMod.LOGGER.warn("Rejected spin request from {} who already owns race '{}'",
				player.getGameProfile().getName(), current.race().id());
			syncToClient(player);
			return;
		}
		if (current.hasPendingSpin()) {
			ServerPlayNetworking.send(player, new RaceSpinResultS2CPayload(
				current.pendingSpinRace(),
				current.pityCounter(),
				false
			));
			return;
		}

		RaceWeightConfig.Snapshot cfg = RaceWeightConfig.get();
		RaceWeightConfig.RollOutcome outcome = cfg.rollSingleRace(player.getRandom(), current.pityCounter());
		PlayerRaceData updated = current.withPendingSpin(outcome.race(), outcome.newPityCounter(), current.totalSpins() + 1);
		ModAttachments.setData(player, updated);
		syncToClient(player);

		ChronicleKeepsMod.LOGGER.info("Race Roulette roll for {}: won={} (rarity={}, pityTriggered={}, pityCounter={}/{}, totalSpins={})",
			player.getGameProfile().getName(), outcome.race().id(), outcome.rarity().id(),
			outcome.pityTriggered(), outcome.newPityCounter(), cfg.pitySpinCount(), updated.totalSpins());

		ServerPlayNetworking.send(player, new RaceSpinResultS2CPayload(
			outcome.race(),
			outcome.newPityCounter(),
			outcome.pityTriggered()
		));
	}

	/** Finalizes the server-rolled pendingSpinRace onto the player when they press Claim. */
	private static void handleClaimSpunRace(ServerPlayer player) {
		if (player == null) return;
		PlayerRaceData current = ModAttachments.getData(player);
		if (current.hasChosenRace() || !current.hasPendingSpin()) {
			syncToClient(player);
			return;
		}
		applyNewRace(player, current.pendingSpinRace(), true);
	}

	/** Server-authoritative helper to assign a race, refresh attributes, enforce equipment rules, sync & announce. */
	public static void applyNewRace(ServerPlayer player, RaceType newRace) {
		applyNewRace(player, newRace, true);
	}

	public static void applyNewRace(ServerPlayer player, RaceType newRace, boolean announce) {
		PlayerRaceData prevData = ModAttachments.getData(player);
		RaceType oldRace = prevData.race();
		PlayerRaceData updated = prevData.withRace(newRace);
		ModAttachments.setData(player, updated);
		RacePassiveHandler.onRaceChanged(player, oldRace, newRace);
		RaceAttributeHandler.applyRaceAttributes(player, newRace, true);
		RacePassiveHandler.enforceAvianArmor(player);
		syncToClient(player);
		if (announce && newRace != null && newRace.isSelectable()) {
			announceRaceAwakening(player, newRace);
		}
	}

	/** Displays a large colored Title + Subtitle banner, plays rarity-scaled awakening sound, and posts a highlighted chat line. */
	public static void announceRaceAwakening(ServerPlayer player, RaceType race) {
		if (player == null || race == null || !race.isSelectable()) return;
		RaceRarity rarity = RaceWeightConfig.get().rarityOf(race);
		player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 65, 20));
		player.connection.send(new ClientboundSetTitleTextPacket(race.styledDisplayName()));
		player.connection.send(new ClientboundSetSubtitleTextPacket(
			rarity.badgeComponent()
				.append(Component.literal(" \u2022 ").withStyle(ChatFormatting.DARK_GRAY))
				.append(Component.translatable("title.chroniclekeeps.race_awakened.subtitle").withStyle(ChatFormatting.GRAY))
		));
		if (rarity == RaceRarity.LEGENDARY) {
			player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.85F, 1.05F);
		} else {
			player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.70F, 1.15F);
		}
		player.displayClientMessage(
			Component.translatable("message.chroniclekeeps.race_selected_with_rarity", rarity.badgeComponent(), race.chatBracketName())
				.withStyle(ChatFormatting.WHITE),
			false
		);
	}

	/** Opens the Single-Race Roulette Screen for a player with race == NONE (syncing live config weights & pity). */
	public static void openRouletteForPlayer(ServerPlayer player) {
		if (player == null) return;
		PlayerRaceData current = ModAttachments.getData(player);
		RaceWeightConfig.Snapshot cfg = RaceWeightConfig.get();
		if (current.race() == RaceType.NONE) {
			RaceAttributeHandler.applyRaceAttributes(player, RaceType.NONE, true);
		}
		syncToClient(player);
		ServerPlayNetworking.send(player, new OpenRaceRouletteS2CPayload(
			cfg.orderedWeightValues(),
			cfg.enablePitySystem(),
			cfg.pitySpinCount(),
			current.pityCounter(),
			current.pendingSpinRace()
		));
	}

	public static void syncToClient(ServerPlayer player) {
		ServerPlayNetworking.send(player, new SyncRaceS2CPayload(ModAttachments.getData(player)));
	}
}

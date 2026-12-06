package com.chroniclekeeps.race;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.world.entity.player.Player;

/**
 * Registers Fabric Data Attachments for the Race System with persistence, copyOnDeath, and sync.
 */
@SuppressWarnings("UnstableApiUsage")
public final class ModAttachments {
	public static final AttachmentType<PlayerRaceData> PLAYER_RACE = AttachmentRegistry.create(
		ChronicleKeepsMod.id("player_race"),
		builder -> builder
			.initializer(() -> PlayerRaceData.DEFAULT)
			.persistent(PlayerRaceData.CODEC)
			.copyOnDeath()
			.syncWith(PlayerRaceData.STREAM_CODEC, AttachmentSyncPredicate.all())
	);

	private ModAttachments() {
	}

	public static void register() {
		// Triggers static initialization during mod init
	}

	public static PlayerRaceData getData(Player player) {
		if (player == null) return PlayerRaceData.DEFAULT;
		PlayerRaceData data = player.getAttached(PLAYER_RACE);
		return data != null ? data : PlayerRaceData.DEFAULT;
	}

	public static RaceType getRace(Player player) {
		return getData(player).race();
	}

	public static void setData(Player player, PlayerRaceData data) {
		if (player == null) return;
		player.setAttached(PLAYER_RACE, data != null ? data : PlayerRaceData.DEFAULT);
	}
}


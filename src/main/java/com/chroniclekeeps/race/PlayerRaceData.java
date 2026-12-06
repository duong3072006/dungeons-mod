package com.chroniclekeeps.race;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Persistent & synced race state attached to every player via Fabric Data Attachment API.
 * Replaces the legacy 3-race choice offer with a single server-authoritative Roulette spin & Legendary Pity tracker.
 */
public record PlayerRaceData(
	RaceType race,
	RaceType pendingSpinRace,
	boolean wingsVisible,
	int pityCounter,
	int totalSpins
) {
	public static final PlayerRaceData DEFAULT = new PlayerRaceData(RaceType.NONE, RaceType.NONE, true, 0, 0);

	public static final Codec<PlayerRaceData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		RaceType.CODEC.optionalFieldOf("race", RaceType.NONE).forGetter(PlayerRaceData::race),
		RaceType.CODEC.optionalFieldOf("pending_spin_race", RaceType.NONE).forGetter(PlayerRaceData::pendingSpinRace),
		Codec.BOOL.optionalFieldOf("wings_visible", true).forGetter(PlayerRaceData::wingsVisible),
		Codec.INT.optionalFieldOf("pity_counter", 0).forGetter(PlayerRaceData::pityCounter),
		Codec.INT.optionalFieldOf("total_spins", 0).forGetter(PlayerRaceData::totalSpins)
	).apply(instance, PlayerRaceData::new));

	public static final StreamCodec<RegistryFriendlyByteBuf, PlayerRaceData> STREAM_CODEC = StreamCodec.composite(
		RaceType.STREAM_CODEC,
		PlayerRaceData::race,
		RaceType.STREAM_CODEC,
		PlayerRaceData::pendingSpinRace,
		ByteBufCodecs.BOOL,
		PlayerRaceData::wingsVisible,
		ByteBufCodecs.VAR_INT,
		PlayerRaceData::pityCounter,
		ByteBufCodecs.VAR_INT,
		PlayerRaceData::totalSpins,
		PlayerRaceData::new
	);

	public PlayerRaceData {
		race = (race == null) ? RaceType.NONE : race;
		pendingSpinRace = (pendingSpinRace == null) ? RaceType.NONE : pendingSpinRace;
		pityCounter = Math.max(0, pityCounter);
		totalSpins = Math.max(0, totalSpins);
	}

	public boolean hasChosenRace() {
		return this.race != RaceType.NONE && this.race.isSelectable();
	}

	public boolean hasPendingSpin() {
		return this.pendingSpinRace != RaceType.NONE && this.pendingSpinRace.isSelectable();
	}

	public PlayerRaceData withRace(RaceType newRace) {
		boolean resetWings = (this.race != newRace) ? true : this.wingsVisible;
		return new PlayerRaceData(newRace, RaceType.NONE, resetWings, this.pityCounter, this.totalSpins);
	}

	public PlayerRaceData withPendingSpin(RaceType spunRace, int newPityCounter, int newTotalSpins) {
		return new PlayerRaceData(RaceType.NONE, spunRace, this.wingsVisible, newPityCounter, newTotalSpins);
	}

	public PlayerRaceData resetForRoulette() {
		return new PlayerRaceData(RaceType.NONE, RaceType.NONE, true, this.pityCounter, this.totalSpins);
	}

	public PlayerRaceData withWingsVisible(boolean visible) {
		return new PlayerRaceData(this.race, this.pendingSpinRace, visible, this.pityCounter, this.totalSpins);
	}

	public PlayerRaceData withPityCounter(int newPityCounter) {
		return new PlayerRaceData(this.race, this.pendingSpinRace, this.wingsVisible, Math.max(0, newPityCounter), this.totalSpins);
	}
}

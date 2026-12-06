package com.chroniclekeeps.race;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;

/**
 * Rarity tier classification for the 11-Race Roulette system.
 * Derived dynamically from each race's configured drop percentage so external JSON edits stay visually accurate.
 */
public enum RaceRarity {
	LEGENDARY("legendary", 0xFFFACC15, 0xFF523C09, 0xFFFFF08A, "\u2605", 0),
	EPIC("epic", 0xFFC084FC, 0xFF341652, 0xFFE9D5FF, "\u25C6", 1),
	RARE("rare", 0xFF38BDF8, 0xFF0E324A, 0xFFBAE6FD, "\u25C8", 2),
	COMMON("common", 0xFFCBD5E1, 0xFF1F2937, 0xFFF1F5F9, "\u2022", 3);

	private final String id;
	private final int color;
	private final int bannerBg;
	private final int highlightColor;
	private final String symbol;
	private final int sortOrder;

	RaceRarity(String id, int color, int bannerBg, int highlightColor, String symbol, int sortOrder) {
		this.id = id;
		this.color = color;
		this.bannerBg = bannerBg;
		this.highlightColor = highlightColor;
		this.symbol = symbol;
		this.sortOrder = sortOrder;
	}

	public String id() {
		return this.id;
	}

	public int color() {
		return this.color;
	}

	public int rgb() {
		return this.color & 0x00FFFFFF;
	}

	public int bannerBg() {
		return this.bannerBg;
	}

	public int highlightColor() {
		return this.highlightColor;
	}

	public String symbol() {
		return this.symbol;
	}

	public int sortOrder() {
		return this.sortOrder;
	}

	public MutableComponent displayName() {
		return Component.translatable("rarity.chroniclekeeps." + this.id)
			.withStyle(style -> style.withColor(TextColor.fromRgb(this.rgb())).withBold(true));
	}

	public Component plainLabel() {
		return Component.translatable("rarity.chroniclekeeps." + this.id);
	}

	public MutableComponent badgeComponent() {
		return Component.literal(this.symbol + " ")
			.append(Component.translatable("rarity.chroniclekeeps." + this.id))
			.withStyle(style -> style.withColor(TextColor.fromRgb(this.rgb())).withBold(true));
	}

	public ChatFormatting chatFormatting() {
		return switch (this) {
			case LEGENDARY -> ChatFormatting.GOLD;
			case EPIC -> ChatFormatting.LIGHT_PURPLE;
			case RARE -> ChatFormatting.AQUA;
			case COMMON -> ChatFormatting.GRAY;
		};
	}

	/**
	 * Classifies a race's rarity tier based on its effective drop percentage (0.0 .. 100.0).
	 * With default 1000-weight config:
	 *   <= 1.0%  -> LEGENDARY (Angel 0.5%, Dragonborn 0.5%)
	 *   <= 6.0%  -> EPIC      (Avian 5.0%, Elf 5.0%, Undead 5.0%)
	 *   <= 12.0% -> RARE      (Dwarf 10.0%, Beastkin 10.0%, Lizardfolk 10.0%)
	 *   > 12.0%  -> COMMON    (Human 20.0%, Orc 17.0%, Goblin 17.0%)
	 */
	public static RaceRarity fromPercentage(double percent) {
		if (percent <= 1.0001) {
			return LEGENDARY;
		}
		if (percent <= 6.0001) {
			return EPIC;
		}
		if (percent <= 12.0001) {
			return RARE;
		}
		return COMMON;
	}
}


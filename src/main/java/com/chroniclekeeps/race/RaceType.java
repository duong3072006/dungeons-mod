package com.chroniclekeeps.race;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Pure physical 11-Race Lineage System (no magic, no mana, no stat-point allocation).
 */
public enum RaceType implements StringRepresentable {
	NONE("none", false, 0x8A8A8A, 0x3A3A3A, 0xCCCCCC, Items.COMPASS, 20, "1.0x"),
	HUMAN("human", true, 0xE6B84C, 0x4A3514, 0xFFE699, Items.GOLDEN_APPLE, 20, "1.0x"),
	ELF("elf", true, 0x4ED486, 0x133D29, 0xA8FFCA, Items.BOW, 16, "1.0x"),
	DWARF("dwarf", true, 0xD9822B, 0x47260D, 0xFFC580, Items.IRON_AXE, 20, "0.85x"),
	ORC("orc", true, 0xC94040, 0x421212, 0xFF8C8C, Items.COOKED_BEEF, 20, "1.3x"),
	UNDEAD("undead", true, 0x52C7B8, 0x123836, 0xA3FFF2, Items.WITHER_SKELETON_SKULL, 20, "1.0x"),
	BEASTKIN("beastkin", true, 0xE8953C, 0x45260C, 0xFFD299, Items.RABBIT_FOOT, 18, "1.0x"),
	LIZARDFOLK("lizardfolk", true, 0x2AB8C8, 0x0D3840, 0x99F3FF, Items.TRIDENT, 22, "1.0x"),
	DRAGONBORN("dragonborn", true, 0xE84C2B, 0x4A140B, 0xFFAA8A, Items.BLAZE_POWDER, 24, "1.1x"),
	AVIAN("avian", true, 0x5CB3FF, 0x132E4A, 0xC4E5FF, Items.FEATHER, 14, "1.0x"),
	ANGEL("angel", true, 0xF5E39B, 0x453B19, 0xFFF8D6, Items.NETHER_STAR, 20, "1.0x"),
	GOBLIN("goblin", true, 0x7ED93A, 0x223D0E, 0xC9FF99, Items.CROSSBOW, 14, "0.5x");

	public static final Codec<RaceType> CODEC = StringRepresentable.fromEnum(RaceType::values);
	public static final StreamCodec<ByteBuf, RaceType> STREAM_CODEC = ByteBufCodecs.idMapper(
		id -> (id >= 0 && id < values().length) ? values()[id] : NONE,
		Enum::ordinal
	);

	private static final List<RaceType> SELECTABLE;

	static {
		List<RaceType> list = new ArrayList<>();
		for (RaceType type : values()) {
			if (type.selectable) {
				list.add(type);
			}
		}
		SELECTABLE = Collections.unmodifiableList(list);
	}

	private final String id;
	private final boolean selectable;
	private final int accentColor;
	private final int bannerColor;
	private final int highlightColor;
	private final Item iconItem;
	private final int baseHp;
	private final String scaleLabel;
	private final Component cachedDisplayName;
	private final Component cachedBoldDisplayName;
	private final Component cachedStyledDisplayName;
	private final Component cachedChatBracketName;
	private final ResourceLocation cachedPortraitTexture;
	private final Component cachedEpithet;
	private final Component cachedStatsSummary;
	private final Component cachedPassivesSummary;
	private final Component cachedWeaknessesSummary;

	RaceType(String id, boolean selectable, int accentColor, int bannerColor, int highlightColor, Item iconItem, int baseHp, String scaleLabel) {
		this.id = id;
		this.selectable = selectable;
		this.accentColor = accentColor;
		this.bannerColor = bannerColor;
		this.highlightColor = highlightColor;
		this.iconItem = iconItem;
		this.baseHp = baseHp;
		this.scaleLabel = scaleLabel;
		this.cachedDisplayName = Component.translatable("race.chroniclekeeps." + id + ".name");
		this.cachedBoldDisplayName = Component.translatable("race.chroniclekeeps." + id + ".name").withStyle(ChatFormatting.BOLD);
		this.cachedStyledDisplayName = Component.translatable("race.chroniclekeeps." + id + ".name")
			.withStyle(style -> style.withColor(TextColor.fromRgb(accentColor)).withBold(true));
		this.cachedChatBracketName = Component.literal("[")
			.append(Component.translatable("race.chroniclekeeps." + id + ".name"))
			.append(Component.literal("]"))
			.withStyle(style -> style.withColor(TextColor.fromRgb(accentColor)).withBold(true));
		this.cachedPortraitTexture = ChronicleKeepsMod.id("textures/gui/races/" + (selectable ? id : "human") + ".png");
		this.cachedEpithet = Component.translatable("race.chroniclekeeps." + id + ".epithet");
		this.cachedStatsSummary = Component.translatable("race.chroniclekeeps." + id + ".stats");
		this.cachedPassivesSummary = Component.translatable("race.chroniclekeeps." + id + ".passives");
		this.cachedWeaknessesSummary = Component.translatable("race.chroniclekeeps." + id + ".weaknesses");
	}

	@Override
	public String getSerializedName() {
		return this.id;
	}

	public String id() {
		return this.id;
	}

	public boolean isSelectable() {
		return this.selectable;
	}

	public int accentColor() {
		return this.accentColor;
	}

	public int bannerColor() {
		return this.bannerColor;
	}

	public int highlightColor() {
		return this.highlightColor;
	}

	public Item iconItem() {
		return this.iconItem;
	}

	public int baseHp() {
		return this.baseHp;
	}

	public String scaleLabel() {
		return this.scaleLabel;
	}

	public Component displayName() {
		return this.cachedDisplayName;
	}

	public Component boldDisplayName() {
		return this.cachedBoldDisplayName;
	}

	public MutableComponent styledDisplayName() {
		return this.cachedStyledDisplayName.copy();
	}

	public Component chatBracketName() {
		return this.cachedChatBracketName;
	}

	public ResourceLocation portraitTexture() {
		return this.cachedPortraitTexture;
	}

	public Component epithet() {
		return this.cachedEpithet;
	}

	public Component statsSummary() {
		return this.cachedStatsSummary;
	}

	public Component passivesSummary() {
		return this.cachedPassivesSummary;
	}

	public Component weaknessesSummary() {
		return this.cachedWeaknessesSummary;
	}

	public static List<RaceType> selectableRaces() {
		return SELECTABLE;
	}

	public static RaceType byId(String raw) {
		if (raw == null) return null;
		String lower = raw.toLowerCase(Locale.ROOT).trim();
		if ("dragon".equals(lower)) {
			return DRAGONBORN;
		}
		for (RaceType type : values()) {
			if (type.id.equals(lower)) {
				return type;
			}
		}
		return null;
	}

	public boolean hasWings() {
		return this == ANGEL || this == DRAGONBORN;
	}
}


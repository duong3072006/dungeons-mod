package com.chroniclekeeps.ore;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/**
 * Isolated common/server registry for the 8 Chronicle Keeps 3D mineral ores
 * (16 blocks: Stone + Deepslate variants, 11 drop/ingot items, and Creative Tab integration).
 * <p>100% server-safe (ZERO {@code net.minecraft.client.*} imports).</p>
 */
public final class ModOres {
	// =========================================================================
	// 16 ORE BLOCKS (8 STONE + 8 DEEPSLATE)
	// =========================================================================

	public static final Block SAPPHIRE_ORE = registerOreBlock(
		"sapphire_ore", 3.2f, 3.5f, SoundType.STONE, MapColor.STONE, 3, 3, 7
	);
	public static final Block DEEPSLATE_SAPPHIRE_ORE = registerOreBlock(
		"deepslate_sapphire_ore", 4.8f, 4.0f, SoundType.DEEPSLATE, MapColor.DEEPSLATE, 3, 3, 7
	);

	public static final Block RUBY_ORE = registerOreBlock(
		"ruby_ore", 3.2f, 3.5f, SoundType.STONE, MapColor.STONE, 3, 3, 7
	);
	public static final Block DEEPSLATE_RUBY_ORE = registerOreBlock(
		"deepslate_ruby_ore", 4.8f, 4.0f, SoundType.DEEPSLATE, MapColor.DEEPSLATE, 3, 3, 7
	);

	public static final Block AQUAMARINE_ORE = registerOreBlock(
		"aquamarine_ore", 3.0f, 3.5f, SoundType.STONE, MapColor.STONE, 4, 3, 7
	);
	public static final Block DEEPSLATE_AQUAMARINE_ORE = registerOreBlock(
		"deepslate_aquamarine_ore", 4.6f, 4.0f, SoundType.DEEPSLATE, MapColor.DEEPSLATE, 4, 3, 7
	);

	public static final Block ADAMIRE_ORE = registerOreBlock(
		"adamire_ore", 4.2f, 5.5f, SoundType.STONE, MapColor.DEEPSLATE, 4, 4, 8
	);
	public static final Block DEEPSLATE_ADAMIRE_ORE = registerOreBlock(
		"deepslate_adamire_ore", 5.8f, 6.5f, SoundType.DEEPSLATE, MapColor.DEEPSLATE, 4, 4, 8
	);

	public static final Block TOPAZ_ORE = registerOreBlock(
		"topaz_ore", 3.0f, 3.5f, SoundType.STONE, MapColor.STONE, 4, 3, 7
	);
	public static final Block DEEPSLATE_TOPAZ_ORE = registerOreBlock(
		"deepslate_topaz_ore", 4.6f, 4.0f, SoundType.DEEPSLATE, MapColor.DEEPSLATE, 4, 3, 7
	);

	public static final Block MYTHRIL_ORE = registerOreBlock(
		"mythril_ore", 3.5f, 4.5f, SoundType.STONE, MapColor.STONE, 3, 3, 6
	);
	public static final Block DEEPSLATE_MYTHRIL_ORE = registerOreBlock(
		"deepslate_mythril_ore", 5.0f, 5.0f, SoundType.DEEPSLATE, MapColor.DEEPSLATE, 3, 3, 6
	);

	public static final Block ORICHALCUM_ORE = registerOreBlock(
		"orichalcum_ore", 4.5f, 6.0f, SoundType.STONE, MapColor.DEEPSLATE, 5, 4, 8
	);
	public static final Block DEEPSLATE_ORICHALCUM_ORE = registerOreBlock(
		"deepslate_orichalcum_ore", 6.0f, 7.0f, SoundType.DEEPSLATE, MapColor.DEEPSLATE, 5, 4, 8
	);

	public static final Block CELESTITE_ORE = registerOreBlock(
		"celestite_ore", 3.6f, 4.5f, SoundType.AMETHYST, MapColor.STONE, 6, 4, 9
	);
	public static final Block DEEPSLATE_CELESTITE_ORE = registerOreBlock(
		"deepslate_celestite_ore", 5.2f, 5.0f, SoundType.AMETHYST, MapColor.DEEPSLATE, 6, 4, 9
	);

	public static final Block RAINBOW_ORE = registerOreBlock(
		"rainbow_ore", 4.5f, 6.0f, SoundType.AMETHYST, MapColor.STONE, 7, 6, 12
	);
	public static final Block DEEPSLATE_RAINBOW_ORE = registerOreBlock(
		"deepslate_rainbow_ore", 6.0f, 7.5f, SoundType.AMETHYST, MapColor.DEEPSLATE, 7, 6, 12
	);

	public static final Block[] ALL_ORE_BLOCKS = {
		SAPPHIRE_ORE, DEEPSLATE_SAPPHIRE_ORE,
		RUBY_ORE, DEEPSLATE_RUBY_ORE,
		AQUAMARINE_ORE, DEEPSLATE_AQUAMARINE_ORE,
		ADAMIRE_ORE, DEEPSLATE_ADAMIRE_ORE,
		TOPAZ_ORE, DEEPSLATE_TOPAZ_ORE,
		MYTHRIL_ORE, DEEPSLATE_MYTHRIL_ORE,
		ORICHALCUM_ORE, DEEPSLATE_ORICHALCUM_ORE,
		CELESTITE_ORE, DEEPSLATE_CELESTITE_ORE,
		RAINBOW_ORE, DEEPSLATE_RAINBOW_ORE
	};

	// =========================================================================
	// 12 ORE GEMS, RAW METALS & SMELTED INGOTS
	// =========================================================================

	public static final Item SAPPHIRE = registerItem("sapphire", Rarity.UNCOMMON);
	public static final Item RUBY = registerItem("ruby", Rarity.UNCOMMON);
	public static final Item AQUAMARINE = registerItem("aquamarine", Rarity.UNCOMMON);
	public static final Item RAW_ADAMIRE = registerItem("raw_adamire", Rarity.RARE);
	public static final Item ADAMIRE_INGOT = registerItem("adamire_ingot", Rarity.RARE);
	public static final Item TOPAZ = registerItem("topaz", Rarity.UNCOMMON);
	public static final Item RAW_MYTHRIL = registerItem("raw_mythril", Rarity.UNCOMMON);
	public static final Item MYTHRIL_INGOT = registerItem("mythril_ingot", Rarity.RARE);
	public static final Item RAW_ORICHALCUM = registerItem("raw_orichalcum", Rarity.RARE);
	public static final Item ORICHALCUM_INGOT = registerItem("orichalcum_ingot", Rarity.RARE);
	public static final Item CELESTITE_SHARD = registerItem("celestite_shard", Rarity.RARE);
	public static final Item RAINBOW_CRYSTAL = registerItem("rainbow_crystal", Rarity.EPIC);

	public static final Item[] ALL_ORE_ITEMS = {
		SAPPHIRE, RUBY, AQUAMARINE,
		RAW_ADAMIRE, ADAMIRE_INGOT,
		TOPAZ,
		RAW_MYTHRIL, MYTHRIL_INGOT,
		RAW_ORICHALCUM, ORICHALCUM_INGOT,
		CELESTITE_SHARD,
		RAINBOW_CRYSTAL
	};

	public static final ResourceKey<CreativeModeTab> ORES_TAB_KEY = ResourceKey.create(
		Registries.CREATIVE_MODE_TAB, ChronicleKeepsMod.id("ores")
	);

	private ModOres() {}

	private static Block registerOreBlock(
		String id,
		float destroyTime,
		float explosionResistance,
		SoundType sound,
		MapColor mapColor,
		int lightEmission,
		int minXp,
		int maxXp
	) {
		BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
			.mapColor(mapColor)
			.requiresCorrectToolForDrops()
			.strength(destroyTime, explosionResistance)
			.sound(sound)
			.lightLevel(state -> lightEmission);
		Block block = Registry.register(
			BuiltInRegistries.BLOCK,
			ChronicleKeepsMod.id(id),
			new DropExperienceBlock(UniformInt.of(minXp, maxXp), props)
		);
		Registry.register(
			BuiltInRegistries.ITEM,
			ChronicleKeepsMod.id(id),
			new BlockItem(block, new Item.Properties())
		);
		return block;
	}

	private static Item registerItem(String id, Rarity rarity) {
		return Registry.register(
			BuiltInRegistries.ITEM,
			ChronicleKeepsMod.id(id),
			new Item(new Item.Properties().rarity(rarity))
		);
	}

	public static void register() {
		// Dedicated Chronicle Keeps Ores tab for instant Creative access
		Registry.register(
			BuiltInRegistries.CREATIVE_MODE_TAB,
			ORES_TAB_KEY,
			FabricItemGroup.builder()
				.icon(() -> new ItemStack(RAINBOW_ORE))
				.title(Component.translatable("itemGroup.chroniclekeeps.ores"))
				.displayItems((params, output) -> {
					for (Block block : ALL_ORE_BLOCKS) {
						output.accept(block);
					}
					for (Item item : ALL_ORE_ITEMS) {
						output.accept(item);
					}
				})
				.build()
		);

		// Also mirror into Vanilla Natural Blocks & Ingredients tabs
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.NATURAL_BLOCKS).register(entries -> {
			for (Block block : ALL_ORE_BLOCKS) {
				entries.accept(block);
			}
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(entries -> {
			for (Item item : ALL_ORE_ITEMS) {
				entries.accept(item);
			}
		});
	}
}

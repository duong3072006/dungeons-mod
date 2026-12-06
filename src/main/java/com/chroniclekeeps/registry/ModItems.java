package com.chroniclekeeps.registry;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.SentinelGauntletsItem;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;

public final class ModItems {
	public static final Item MEGALODON_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("megalodon_spawn_egg"),
		new SpawnEggItem(ModEntities.MEGALODON, 0x7A939B, 0x35E3BA, new Item.Properties())
	);

	public static final Item POSEIDON_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("poseidon_spawn_egg"),
		new SpawnEggItem(ModEntities.POSEIDON, 0x1B6B7F, 0xF2C230, new Item.Properties())
	);

	public static final Item CATHEDRAL_KING_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("cathedral_king_spawn_egg"),
		new SpawnEggItem(ModEntities.CATHEDRAL_KING, 0x252634, 0xF5B841, new Item.Properties())
	);

	public static final Item ICE_TIGER_BOSS_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("ice_tiger_boss_spawn_egg"),
		new SpawnEggItem(ModEntities.ICE_TIGER_BOSS, 0xE6F7FF, 0x00FFFF, new Item.Properties())
	);

	public static final Item FROST_CUB_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("frost_cub_spawn_egg"),
		new SpawnEggItem(ModEntities.FROST_CUB, 0xB7E4FA, 0x1B6691, new Item.Properties())
	);

	/** Trái Tim Băng Vĩnh Cửu — Boss material dropped 100% by the Ice Tiger Boss (1-2). */
	public static final Item ETERNAL_FROST_CORE = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("eternal_frost_core"),
		new Item(new Item.Properties().rarity(Rarity.EPIC).stacksTo(16)) {
			@Override
			public boolean isFoil(ItemStack stack) {
				return true;
			}
		}
	);

	/** Nanh Hổ Băng Giá — Boss material dropped 100% by the Ice Tiger Boss (2-4). */
	public static final Item FROST_TIGER_FANG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("frost_tiger_fang"),
		new Item(new Item.Properties().rarity(Rarity.RARE).stacksTo(64))
	);

	public static final Item JUNGLE_SENTINEL_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("jungle_sentinel_spawn_egg"),
		new SpawnEggItem(ModEntities.JUNGLE_SENTINEL, 0x5E6352, 0x00FF88, new Item.Properties())
	);

	/** Lõi Năng Lượng Rừng Già — Boss material dropped 100% by the Jungle Sentinel Boss (1-2). */
	public static final Item VERDANT_CORE = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("verdant_core"),
		new Item(new Item.Properties().rarity(Rarity.EPIC).stacksTo(16)) {
			@Override
			public boolean isFoil(ItemStack stack) {
				return true;
			}
		}
	);

	/** Phôi Đá Rêu Cổ — Boss material dropped 100% by the Jungle Sentinel Boss (2-4). */
	public static final Item ANCIENT_MOSSY_SCRAP = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("ancient_mossy_scrap"),
		new Item(new Item.Properties().rarity(Rarity.RARE).stacksTo(64))
	);

	/** Legacy alias retained for existing world compatibility. */
	public static final Item ANCIENT_MOSS_STONE = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("ancient_moss_stone"),
		new Item(new Item.Properties().rarity(Rarity.RARE).stacksTo(64))
	);

	public static final Item SWAMP_BOG_WARDEN_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("swamp_bog_warden_spawn_egg"),
		new SpawnEggItem(ModEntities.SWAMP_BOG_WARDEN, 0x3D3022, 0x2EE88A, new Item.Properties())
	);

	/** Trái Tim Đầm Lầy — Boss material dropped 100% by Swamp Bog Warden (1-2). */
	public static final Item BOG_HEART = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("bog_heart"),
		new Item(new Item.Properties().rarity(Rarity.EPIC).stacksTo(16)) {
			@Override
			public boolean isFoil(ItemStack stack) {
				return true;
			}
		}
	);

	/** Nấm Ngọc Bích Cổ Đại — Boss material dropped 100% by Swamp Bog Warden (2-4). */
	public static final Item GLOWING_MIRE_CAP = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("glowing_mire_cap"),
		new Item(new Item.Properties().rarity(Rarity.RARE).stacksTo(64))
	);

	public static final Item HOLLOW_STAG_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("hollow_stag_spawn_egg"),
		new SpawnEggItem(ModEntities.HOLLOW_STAG, 0x24262B, 0xE61428, new Item.Properties())
	);

	/** Trái Tim Sừng Hươu Nguyền Rủa — Boss material dropped 100% by Hollow Stag (1-2). */
	public static final Item CURSED_STAG_HEART = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("cursed_stag_heart"),
		new Item(new Item.Properties().rarity(Rarity.EPIC).stacksTo(16)) {
			@Override
			public boolean isFoil(ItemStack stack) {
				return true;
			}
		}
	);

	/** Mảnh Sừng Hươu Rỗng — Boss material dropped 100% by Hollow Stag (2-4). */
	public static final Item HOLLOW_ANTLER_FRAGMENT = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("hollow_antler_fragment"),
		new Item(new Item.Properties().rarity(Rarity.RARE).stacksTo(64))
	);

	public static final Item GILDED_SCORPION_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("gilded_scorpion_spawn_egg"),
		new SpawnEggItem(ModEntities.GILDED_SCORPION, 0xB85328, 0xFFD700, new Item.Properties())
	);

	/** Lõi Hoàng Kim Bọ Cạp Đế Vương — Boss material dropped 100% by Gilded Scorpion (1-2). */
	public static final Item GILDED_SCORPION_HEART = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("gilded_scorpion_heart"),
		new Item(new Item.Properties().rarity(Rarity.EPIC).stacksTo(16)) {
			@Override
			public boolean isFoil(ItemStack stack) {
				return true;
			}
		}
	);

	/** Mảnh Giáp Đất Nung Hoàng Kim — Boss material dropped 100% by Gilded Scorpion (2-4). */
	public static final Item GILDED_TERRACOTTA_CARAPACE = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("gilded_terracotta_carapace"),
		new Item(new Item.Properties().rarity(Rarity.RARE).stacksTo(64))
	);

	public static final Item CHERRY_SHOGUN_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("cherry_shogun_spawn_egg"),
		new SpawnEggItem(ModEntities.CHERRY_SHOGUN, 0x6A1923, 0xFF8AC6, new Item.Properties())
	);

	/** Ấn Tướng Quân Anh Đào — Boss material dropped 100% by Cherry Shogun (1-2). */
	public static final Item SAKURA_SHOGUN_SEAL = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("sakura_shogun_seal"),
		new Item(new Item.Properties().rarity(Rarity.EPIC).stacksTo(16)) {
			@Override
			public boolean isFoil(ItemStack stack) {
				return true;
			}
		}
	);

	/** Phiến Giáp O-Yoroi Đỏ Thẫm — Boss material dropped 100% by Cherry Shogun (2-4). */
	public static final Item CRIMSON_OYOROI_PLATE = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("crimson_oyoroi_plate"),
		new Item(new Item.Properties().rarity(Rarity.RARE).stacksTo(64))
	);

	public static final Item ABYSSAL_ANCHOR_COLOSSUS_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("abyssal_anchor_colossus_spawn_egg"),
		new SpawnEggItem(ModEntities.ABYSSAL_ANCHOR_COLOSSUS, 0x244F4D, 0x38F2ED, new Item.Properties())
	);

	/** Lõi Lò Hải Đăng Biển Sâu — Boss material dropped 100% by Abyssal Anchor Colossus (1-2). */
	public static final Item ABYSSAL_FURNACE_CORE = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("abyssal_furnace_core"),
		new Item(new Item.Properties().rarity(Rarity.EPIC).stacksTo(16)) {
			@Override
			public boolean isFoil(ItemStack stack) {
				return true;
			}
		}
	);

	/** Phiến Đồng Hà Biển Cổ — Boss material dropped 100% by Abyssal Anchor Colossus (2-4). */
	public static final Item BARNACLE_BRONZE_PLATE = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("barnacle_bronze_plate"),
		new Item(new Item.Properties().rarity(Rarity.RARE).stacksTo(64))
	);

	public static final Item ANUBIS_EXECUTIONER_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("anubis_executioner_spawn_egg"),
		new SpawnEggItem(ModEntities.ANUBIS_EXECUTIONER, 0x1E1B18, 0xF2C230, new Item.Properties())
	);

	/** Trái Tim Thái Dương Anubis — Boss material dropped 100% by Anubis Executioner (1-2). */
	public static final Item ANUBIS_SOLAR_HEART = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("anubis_solar_heart"),
		new Item(new Item.Properties().rarity(Rarity.EPIC).stacksTo(16)) {
			@Override
			public boolean isFoil(ItemStack stack) {
				return true;
			}
		}
	);

	/** Mảnh Sa Thạch Mạ Vàng Cổ — Boss material dropped 100% by Anubis Executioner (2-4). */
	public static final Item GILDED_SANDSTONE_SHARD = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("gilded_sandstone_shard"),
		new Item(new Item.Properties().rarity(Rarity.RARE).stacksTo(64))
	);

	/** Quyền Giáp Thạch Thần — Dual-wielded relic gauntlets dropped 100% by Jungle Sentinel. */
	public static final Item SENTINEL_GAUNTLETS = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("sentinel_gauntlets"),
		new SentinelGauntletsItem()
	);

	public static final Item MAGMA_WYVERN_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("magma_wyvern_spawn_egg"),
		new SpawnEggItem(ModEntities.MAGMA_WYVERN, 0x1E1924, 0xFF7A14, new Item.Properties())
	);

	private ModItems() {
	}

	public static void register() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> {
			entries.accept(MEGALODON_SPAWN_EGG);
			entries.accept(POSEIDON_SPAWN_EGG);
			entries.accept(CATHEDRAL_KING_SPAWN_EGG);
			entries.accept(ICE_TIGER_BOSS_SPAWN_EGG);
			entries.accept(FROST_CUB_SPAWN_EGG);
			entries.accept(JUNGLE_SENTINEL_SPAWN_EGG);
			entries.accept(SWAMP_BOG_WARDEN_SPAWN_EGG);
			entries.accept(HOLLOW_STAG_SPAWN_EGG);
			entries.accept(GILDED_SCORPION_SPAWN_EGG);
			entries.accept(CHERRY_SHOGUN_SPAWN_EGG);
			entries.accept(ABYSSAL_ANCHOR_COLOSSUS_SPAWN_EGG);
			entries.accept(ANUBIS_EXECUTIONER_SPAWN_EGG);
			entries.accept(MAGMA_WYVERN_SPAWN_EGG);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(entries -> {
			entries.accept(ETERNAL_FROST_CORE);
			entries.accept(FROST_TIGER_FANG);
			entries.accept(VERDANT_CORE);
			entries.accept(ANCIENT_MOSSY_SCRAP);
			entries.accept(ANCIENT_MOSS_STONE);
			entries.accept(BOG_HEART);
			entries.accept(GLOWING_MIRE_CAP);
			entries.accept(CURSED_STAG_HEART);
			entries.accept(HOLLOW_ANTLER_FRAGMENT);
			entries.accept(GILDED_SCORPION_HEART);
			entries.accept(GILDED_TERRACOTTA_CARAPACE);
			entries.accept(SAKURA_SHOGUN_SEAL);
			entries.accept(CRIMSON_OYOROI_PLATE);
			entries.accept(ABYSSAL_FURNACE_CORE);
			entries.accept(BARNACLE_BRONZE_PLATE);
			entries.accept(ANUBIS_SOLAR_HEART);
			entries.accept(GILDED_SANDSTONE_SHARD);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(entries -> {
			entries.accept(SENTINEL_GAUNTLETS);
		});
	}
}


package com.chroniclekeeps.registry;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.AbyssalColossusAnchorItem;
import com.chroniclekeeps.item.AnubisJudgmentKhopeshItem;
import com.chroniclekeeps.item.ArchonPrismGreatswordItem;
import com.chroniclekeeps.item.BogLordSporeStaffItem;
import com.chroniclekeeps.item.CatacombSoulWeaverCleaverItem;
import com.chroniclekeeps.item.CloudspireWindWingGreatbowItem;
import com.chroniclekeeps.item.CryptMawScytheItem;
import com.chroniclekeeps.item.FoundryMagmaWyrmWhipbladeItem;
import com.chroniclekeeps.item.GildedVenomLanceItem;
import com.chroniclekeeps.item.HollowStagHalberdItem;
import com.chroniclekeeps.item.InfernalCentaurTridentItem;
import com.chroniclekeeps.item.InfernalTuskFlailItem;
import com.chroniclekeeps.item.SakuraShogunOdachiItem;
import com.chroniclekeeps.item.SentinelGauntletsItem;
import com.chroniclekeeps.item.SoulfireArrowItem;
import com.chroniclekeeps.item.VoidLeviathanRayBowItem;
import com.chroniclekeeps.item.WarpedVoidMantisKusarigamaItem;
import com.chroniclekeeps.item.WhiteTigerFrostGlaiveItem;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;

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

	/** Đại Đao Bạch Hổ Băng Sương — 3D Boss Frost-Glaive dropped 100% by Ice Tiger Boss. */
	public static final Item WHITE_TIGER_FROST_GLAIVE = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("white_tiger_frost_glaive"),
		new WhiteTigerFrostGlaiveItem()
	);

	/** Pháp Trượng Bào Tử Đầm Lầy — 3D Boss Battle-Staff dropped 100% by Swamp Bog Warden. */
	public static final Item BOG_LORD_SPORE_STAFF = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("bog_lord_spore_staff"),
		new BogLordSporeStaffItem()
	);

	/** Trường Kích Sừng Hươu Hư Không — 3D Boss Halberd dropped 100% by Hollow Stag. */
	public static final Item HOLLOW_STAG_HALBERD = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("hollow_stag_halberd"),
		new HollowStagHalberdItem()
	);

	/** Trường Thương Độc Nha Hoàng Kim — 3D Boss Lance dropped 100% by Gilded Scorpion Sovereign. */
	public static final Item GILDED_VENOM_LANCE = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("gilded_venom_lance"),
		new GildedVenomLanceItem()
	);

	/** Thái Đao Anh Đào Tướng Quân — 3D Boss Odachi dropped 100% by Cherry Shogun. */
	public static final Item SAKURA_SHOGUN_ODACHI = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("sakura_shogun_odachi"),
		new SakuraShogunOdachiItem()
	);

	/** Đại Mỏ Neo Biển Sâu — 3D Boss Heavy Anchor dropped 100% by Abyssal Anchor Colossus. */
	public static final Item ABYSSAL_COLOSSUS_ANCHOR = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("abyssal_colossus_anchor"),
		new AbyssalColossusAnchorItem()
	);

	/** Loan Đao Phán Quyết Anubis — 3D Boss Khopesh dropped 100% by Anubis Executioner. */
	public static final Item ANUBIS_JUDGMENT_KHOPESH = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("anubis_judgment_khopesh"),
		new AnubisJudgmentKhopeshItem()
	);

	/** Trọng Kiếm Lăng Kính Thạch Anh — 3D Boss Greatsword dropped 100% by Amethyst Vault Archon. */
	public static final Item ARCHON_PRISM_GREATSWORD = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("archon_prism_greatsword"),
		new ArchonPrismGreatswordItem()
	);

	/** Thiên Dực Thần Cung Bạch Vân — 3D Boss Wind-Wing Greatbow dropped 100% by Cloudspire Wyvern. */
	public static final Item CLOUDSPIRE_WIND_WING_GREATBOW = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("cloudspire_wind_wing_greatbow"),
		new CloudspireWindWingGreatbowItem()
	);

	/** Tử Liêm Nanh Hắc Khuyển — 3D Boss Reaper Scythe dropped 100% by Crypt-Maw Behemoth. */
	public static final Item CRYPT_MAW_SCYTHE = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("crypt_maw_scythe"),
		new CryptMawScytheItem()
	);

	/** Chùy Xích Phần Thiên Nanh Đỏ — 3D Boss War Flail dropped 100% by Infernal Tusk Behemoth. */
	public static final Item INFERNAL_TUSK_FLAIL = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("infernal_tusk_flail"),
		new InfernalTuskFlailItem()
	);

	/** Trọng Đao Tơ Hồn Cổ Mộ — 3D Boss Heavy Cleaver dropped 100% by Catacomb Soul-Weaver. */
	public static final Item CATACOMB_SOUL_WEAVER_CLEAVER = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("catacomb_soul_weaver_cleaver"),
		new CatacombSoulWeaverCleaverItem()
	);

	/** Nhuyễn Kiếm Long Trùng Bazan — 3D Boss Segmented Whipblade dropped 100% by Foundry Magma-Wyrm. */
	public static final Item FOUNDRY_MAGMA_WYRM_WHIPBLADE = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("foundry_magma_wyrm_whipblade"),
		new FoundryMagmaWyrmWhipbladeItem()
	);

	/** Liêm Xích Hư Không — 3D Boss Kusarigama dropped 100% by Warped Void-Mantis. */
	public static final Item WARPED_VOID_MANTIS_KUSARIGAMA = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("warped_void_mantis_kusarigama"),
		new WarpedVoidMantisKusarigamaItem()
	);

	/** Hỏa Ngục Chiến Thần Tam Xoa — 3D Boss War-Trident dropped 100% by Bastion Centaur. */
	public static final Item INFERNAL_CENTAUR_TRIDENT = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("infernal_centaur_trident"),
		new InfernalCentaurTridentItem()
	);

	/** Trường Cung Tinh Hà Hải Quỷ — 3D Boss Celestial Greatbow dropped 100% by Void Leviathan-Ray. */
	public static final Item VOID_LEVIATHAN_RAY_BOW = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("void_leviathan_ray_bow"),
		new VoidLeviathanRayBowItem()
	);

	public static final Item AMETHYST_ARCHON_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("amethyst_archon_spawn_egg"),
		new SpawnEggItem(ModEntities.AMETHYST_ARCHON, 0x2B2733, 0xB84DFF, new Item.Properties())
	);

	/** Lõi Lăng Kính Thạch Anh — Boss material dropped 100% by Amethyst Vault Archon (1-2). */
	public static final Item PRISMATIC_AMETHYST_CORE = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("prismatic_amethyst_core"),
		new Item(new Item.Properties().rarity(Rarity.EPIC).stacksTo(16)) {
			@Override
			public boolean isFoil(ItemStack stack) {
				return true;
			}
		}
	);

	/** Mảnh Pha Lê Cộng Hưởng — Boss material dropped 100% by Amethyst Vault Archon (2-4). */
	public static final Item RESONANT_CRYSTAL_SHARD = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("resonant_crystal_shard"),
		new Item(new Item.Properties().rarity(Rarity.RARE).stacksTo(64))
	);

	public static final Item CLOUDSPIRE_WYVERN_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("cloudspire_wyvern_spawn_egg"),
		new SpawnEggItem(ModEntities.CLOUDSPIRE_WYVERN, 0xE6EEF7, 0x45D9FF, new Item.Properties())
	);

	/** Trái Tim Cự Long Bạch Vân — Boss material dropped 100% by Cloudspire Wyvern (1-2). */
	public static final Item TEMPEST_WYVERN_HEART = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("tempest_wyvern_heart"),
		new Item(new Item.Properties().rarity(Rarity.EPIC).stacksTo(16)) {
			@Override
			public boolean isFoil(ItemStack stack) {
				return true;
			}
		}
	);

	/** Lông Vũ Pha Lê Bạch Vân — Boss material dropped 100% by Cloudspire Wyvern (2-4). */
	public static final Item CLOUDSPIRE_CRYSTAL_PLUME = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("cloudspire_crystal_plume"),
		new Item(new Item.Properties().rarity(Rarity.RARE).stacksTo(64))
	);

	public static final Item CRYPT_MAW_BEHEMOTH_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("crypt_maw_behemoth_spawn_egg"),
		new SpawnEggItem(ModEntities.CRYPT_MAW_BEHEMOTH, 0x253038, 0x4DF2FF, new Item.Properties())
	);

	/** Trái Tim Hồn Hỏa Cổ Mộ — Boss material dropped 100% by Crypt-Maw Behemoth (1-2). */
	public static final Item CRYPT_SOUL_HEART = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("crypt_soul_heart"),
		new Item(new Item.Properties().rarity(Rarity.EPIC).stacksTo(16)) {
			@Override
			public boolean isFoil(ItemStack stack) {
				return true;
			}
		}
	);

	/** Nanh Xương Hắc Khuyển Cổ — Boss material dropped 100% by Crypt-Maw Behemoth (2-4). */
	public static final Item ANCIENT_CRYPT_FANG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("ancient_crypt_fang"),
		new Item(new Item.Properties().rarity(Rarity.RARE).stacksTo(64))
	);

	public static final Item INFERNAL_TUSK_BEHEMOTH_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("infernal_tusk_behemoth_spawn_egg"),
		new SpawnEggItem(ModEntities.INFERNAL_TUSK_BEHEMOTH, 0x4A2521, 0xFF7B1A, new Item.Properties())
	);

	/** Trái Tim Dung Nham Hỏa Ngục — Boss material dropped 100% by Infernal Tusk Behemoth (1-2). */
	public static final Item INFERNAL_MAGMA_HEART = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("infernal_magma_heart"),
		new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant().stacksTo(16)) {
			@Override
			public boolean isFoil(ItemStack stack) {
				return true;
			}
		}
	);

	/** Ngà Dung Nham Chiến Thú — Boss material dropped 100% by Infernal Tusk Behemoth (2-4). */
	public static final Item MOLTEN_HOGLIN_TUSK = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("molten_hoglin_tusk"),
		new Item(new Item.Properties().rarity(Rarity.RARE).fireResistant().stacksTo(64))
	);

	public static final Item CATACOMB_SOUL_WEAVER_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("catacomb_soul_weaver_spawn_egg"),
		new SpawnEggItem(ModEntities.CATACOMB_SOUL_WEAVER, 0x282A33, 0x2AE8FF, new Item.Properties())
	);

	/** Lõi Lồng Hồn Cổ Mộ — Boss material dropped 100% by Catacomb Soul-Weaver (1-2). */
	public static final Item CATACOMB_LANTERN_CORE = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("catacomb_lantern_core"),
		new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant().stacksTo(16)) {
			@Override
			public boolean isFoil(ItemStack stack) {
				return true;
			}
		}
	);

	/** Nanh Nhện Lồng Hồn — Boss material dropped 100% by Catacomb Soul-Weaver (2-4). */
	public static final Item SOUL_WEAVER_FANG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("soul_weaver_fang"),
		new Item(new Item.Properties().rarity(Rarity.RARE).fireResistant().stacksTo(64))
	);

	public static final Item FOUNDRY_MAGMA_WYRM_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("foundry_magma_wyrm_spawn_egg"),
		new SpawnEggItem(ModEntities.FOUNDRY_MAGMA_WYRM, 0x262831, 0xFF7B14, new Item.Properties())
	);

	/** Lõi Lò Luyện Bazan — Boss material dropped 100% by Foundry Magma-Wyrm (1-2). */
	public static final Item FOUNDRY_FURNACE_CORE = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("foundry_furnace_core"),
		new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant().stacksTo(16)) {
			@Override
			public boolean isFoil(ItemStack stack) {
				return true;
			}
		}
	);

	/** Càng Khoan Dung Nham — Boss material dropped 100% by Foundry Magma-Wyrm (2-4). */
	public static final Item MOLTEN_DRILL_MANDIBLE = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("molten_drill_mandible"),
		new Item(new Item.Properties().rarity(Rarity.RARE).fireResistant().stacksTo(64))
	);

	public static final Item WARPED_VOID_MANTIS_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("warped_void_mantis_spawn_egg"),
		new SpawnEggItem(ModEntities.WARPED_VOID_MANTIS, 0x1D1631, 0xFF2EDB, new Item.Properties())
	);

	/** Trái Tim Hư Không Quỷ Dị — Boss material dropped 100% by Warped Void-Mantis (1-2). */
	public static final Item WARPED_VOID_HEART = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("warped_void_heart"),
		new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant().stacksTo(16)) {
			@Override
			public boolean isFoil(ItemStack stack) {
				return true;
			}
		}
	);

	/** Mảnh Liềm Bọ Ngựa Hư Không — Boss material dropped 100% by Warped Void-Mantis (2-4). */
	public static final Item VOID_MANTIS_SCYTHE_SHARD = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("void_mantis_scythe_shard"),
		new Item(new Item.Properties().rarity(Rarity.RARE).fireResistant().stacksTo(64))
	);

	public static final Item BASTION_CENTAUR_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("bastion_centaur_spawn_egg"),
		new SpawnEggItem(ModEntities.BASTION_CENTAUR, 0x221C1E, 0xFF7714, new Item.Properties())
	);

	/** Lõi Lò Luyện Nhân Mã Hỏa Ngục — Boss material dropped 100% by Infernal Bastion Centaur (1-2). */
	public static final Item CENTAUR_HELLFIRE_CORE = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("centaur_hellfire_core"),
		new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant().stacksTo(16)) {
			@Override
			public boolean isFoil(ItemStack stack) {
				return true;
			}
		}
	);

	/** Sừng Dung Nham Nhân Mã — Boss material dropped 100% by Infernal Bastion Centaur (2-4). */
	public static final Item CENTAUR_BASTION_HORN = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("centaur_bastion_horn"),
		new Item(new Item.Properties().rarity(Rarity.RARE).fireResistant().stacksTo(64))
	);

	public static final Item VOID_LEVIATHAN_RAY_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("void_leviathan_ray_spawn_egg"),
		new SpawnEggItem(ModEntities.VOID_LEVIATHAN_RAY, 0x1B1329, 0xE040FB, new Item.Properties())
	);

	/** Trái Tim Pha Lê Tinh Không — Boss material dropped 100% by Void Citadel Leviathan-Ray (1-2). */
	public static final Item VOID_CITADEL_CRYSTAL_HEART = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("void_citadel_crystal_heart"),
		new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant().stacksTo(16)) {
			@Override
			public boolean isFoil(ItemStack stack) {
				return true;
			}
		}
	);

	/** Gai Đuôi Hải Quỷ Tinh Không — Boss material dropped 100% by Void Citadel Leviathan-Ray (2-4). */
	public static final Item ASTRAL_LEVIATHAN_SPINE = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("astral_leviathan_spine"),
		new Item(new Item.Properties().rarity(Rarity.RARE).fireResistant().stacksTo(64))
	);

	public static final Item CRYPT_SKELETON_SOLDIER_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("crypt_skeleton_soldier_spawn_egg"),
		new SpawnEggItem(ModEntities.CRYPT_SKELETON_SOLDIER, 0xB8A98E, 0x55FFDD, new Item.Properties())
	);

	/** Đoản Kiếm Sắt Gỉ — Notched rusty short sword dropped by Crypt Skeleton Soldiers. */
	public static final Item RUSTY_SWORD = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("rusty_sword"),
		new SwordItem(
			Tiers.STONE,
			new Item.Properties()
				.durability(110)
				.attributes(SwordItem.createAttributes(Tiers.STONE, 3, -2.4f))
		) {
			@Override
			public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
				return repairCandidate.is(Items.IRON_NUGGET) || repairCandidate.is(Items.IRON_INGOT);
			}
		}
	);

	public static final Item SOULFIRE_SKELETON_ARCHER_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("soulfire_skeleton_archer_spawn_egg"),
		new SpawnEggItem(ModEntities.SOULFIRE_SKELETON_ARCHER, 0x262C37, 0x00F0FF, new Item.Properties())
	);

	/** Mũi Tên Hồn Hỏa — Soulfire-tipped arrow dropped by Soulfire Skeleton Archers. */
	public static final Item SOULFIRE_ARROW = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("soulfire_arrow"),
		new SoulfireArrowItem(new Item.Properties())
	);

	public static final Item STONEBACK_APE_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("stoneback_ape_spawn_egg"),
		new SpawnEggItem(ModEntities.STONEBACK_APE, 0x3F3D4B, 0xC7947A, new Item.Properties())
	);

	public static final Item JADE_CROWN_CREEPER_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("jade_crown_creeper_spawn_egg"),
		new SpawnEggItem(ModEntities.JADE_CROWN_CREEPER, 0xEEF2F1, 0x1E8C6E, new Item.Properties())
	);

	public static final Item SILVER_KITSUNE_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("silver_kitsune_spawn_egg"),
		new SpawnEggItem(ModEntities.SILVER_KITSUNE, 0xF4F2F8, 0x6E2B85, new Item.Properties())
	);

	public static final Item SKELETON_ROGUE_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("skeleton_rogue_spawn_egg"),
		new SpawnEggItem(ModEntities.SKELETON_ROGUE, 0x35333E, 0x28FF28, new Item.Properties())
	);

	public static final Item MEGA_WARDEN_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("mega_warden_spawn_egg"),
		new SpawnEggItem(ModEntities.MEGA_WARDEN, 0x0B1E33, 0x35F6FF, new Item.Properties())
	);

	public static final Item CRYSTAL_SPIDER_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("crystal_spider_spawn_egg"),
		new SpawnEggItem(ModEntities.CRYSTAL_SPIDER, 0x2C3544, 0x7CE6FF, new Item.Properties())
	);

	public static final Item GLYPHID_PRAETORIAN_SPAWN_EGG = Registry.register(
		BuiltInRegistries.ITEM,
		ChronicleKeepsMod.id("glyphid_praetorian_spawn_egg"),
		new SpawnEggItem(ModEntities.GLYPHID_PRAETORIAN, 0x2B5E24, 0xB8FF2E, new Item.Properties())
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
			entries.accept(AMETHYST_ARCHON_SPAWN_EGG);
			entries.accept(CLOUDSPIRE_WYVERN_SPAWN_EGG);
			entries.accept(CRYPT_MAW_BEHEMOTH_SPAWN_EGG);
			entries.accept(INFERNAL_TUSK_BEHEMOTH_SPAWN_EGG);
			entries.accept(CATACOMB_SOUL_WEAVER_SPAWN_EGG);
			entries.accept(FOUNDRY_MAGMA_WYRM_SPAWN_EGG);
			entries.accept(WARPED_VOID_MANTIS_SPAWN_EGG);
			entries.accept(BASTION_CENTAUR_SPAWN_EGG);
			entries.accept(VOID_LEVIATHAN_RAY_SPAWN_EGG);
			entries.accept(CRYPT_SKELETON_SOLDIER_SPAWN_EGG);
			entries.accept(SOULFIRE_SKELETON_ARCHER_SPAWN_EGG);
			entries.accept(STONEBACK_APE_SPAWN_EGG);
			entries.accept(JADE_CROWN_CREEPER_SPAWN_EGG);
			entries.accept(SILVER_KITSUNE_SPAWN_EGG);
			entries.accept(SKELETON_ROGUE_SPAWN_EGG);
			entries.accept(MEGA_WARDEN_SPAWN_EGG);
			entries.accept(CRYSTAL_SPIDER_SPAWN_EGG);
			entries.accept(GLYPHID_PRAETORIAN_SPAWN_EGG);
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
			entries.accept(PRISMATIC_AMETHYST_CORE);
			entries.accept(RESONANT_CRYSTAL_SHARD);
			entries.accept(TEMPEST_WYVERN_HEART);
			entries.accept(CLOUDSPIRE_CRYSTAL_PLUME);
			entries.accept(CRYPT_SOUL_HEART);
			entries.accept(ANCIENT_CRYPT_FANG);
			entries.accept(INFERNAL_MAGMA_HEART);
			entries.accept(MOLTEN_HOGLIN_TUSK);
			entries.accept(CATACOMB_LANTERN_CORE);
			entries.accept(SOUL_WEAVER_FANG);
			entries.accept(FOUNDRY_FURNACE_CORE);
			entries.accept(MOLTEN_DRILL_MANDIBLE);
			entries.accept(WARPED_VOID_HEART);
			entries.accept(VOID_MANTIS_SCYTHE_SHARD);
			entries.accept(CENTAUR_HELLFIRE_CORE);
			entries.accept(CENTAUR_BASTION_HORN);
			entries.accept(VOID_CITADEL_CRYSTAL_HEART);
			entries.accept(ASTRAL_LEVIATHAN_SPINE);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(entries -> {
			entries.accept(SENTINEL_GAUNTLETS);
			entries.accept(WHITE_TIGER_FROST_GLAIVE);
			entries.accept(BOG_LORD_SPORE_STAFF);
			entries.accept(HOLLOW_STAG_HALBERD);
			entries.accept(GILDED_VENOM_LANCE);
			entries.accept(SAKURA_SHOGUN_ODACHI);
			entries.accept(ABYSSAL_COLOSSUS_ANCHOR);
			entries.accept(ANUBIS_JUDGMENT_KHOPESH);
			entries.accept(ARCHON_PRISM_GREATSWORD);
			entries.accept(CLOUDSPIRE_WIND_WING_GREATBOW);
			entries.accept(CRYPT_MAW_SCYTHE);
			entries.accept(INFERNAL_TUSK_FLAIL);
			entries.accept(CATACOMB_SOUL_WEAVER_CLEAVER);
			entries.accept(FOUNDRY_MAGMA_WYRM_WHIPBLADE);
			entries.accept(WARPED_VOID_MANTIS_KUSARIGAMA);
			entries.accept(INFERNAL_CENTAUR_TRIDENT);
			entries.accept(VOID_LEVIATHAN_RAY_BOW);
			entries.accept(RUSTY_SWORD);
			entries.accept(SOULFIRE_ARROW);
		});
	}
}


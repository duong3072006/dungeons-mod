package com.chroniclekeeps.registry;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootTable;

public final class ModLootTables {
	public static final ResourceKey<LootTable> WATCHTOWER_SUPPLIES = key("chests/watchtower_supplies");
	public static final ResourceKey<LootTable> WATCHTOWER_ARMORY = key("chests/watchtower_armory");
	public static final ResourceKey<LootTable> SHRINE_RELICS = key("chests/shrine_relics");
	public static final ResourceKey<LootTable> CRYPT_TREASURY = key("chests/crypt_treasury");
	public static final ResourceKey<LootTable> KEEP_TREASURY = key("chests/keep_treasury");
	public static final ResourceKey<LootTable> TEMPLE_BAZAAR = key("chests/temple_bazaar");
	public static final ResourceKey<LootTable> TEMPLE_SANCTUM = key("chests/temple_sanctum");
	public static final ResourceKey<LootTable> SAKURA_CITADEL = key("chests/sakura_citadel");
	public static final ResourceKey<LootTable> MERIDIAN_BASE = key("chests/meridian_base");
	public static final ResourceKey<LootTable> FROST_ISLE = key("chests/frost_isle");
	public static final ResourceKey<LootTable> GOTHIC_CASTLE = key("chests/gothic_castle");
	public static final ResourceKey<LootTable> GOTHIC_BOSS_VAULT = key("chests/gothic_boss_vault");
	public static final ResourceKey<LootTable> ATLANTIS_CITY = key("chests/atlantis_city");
	public static final ResourceKey<LootTable> GRAND_CATHEDRAL = key("chests/grand_cathedral");
	public static final ResourceKey<LootTable> ICE_CASTLE = key("chests/ice_castle");
	public static final ResourceKey<LootTable> HAVARA_ELVEN_VILLAGE = key("chests/havara_elven_village");
	public static final ResourceKey<LootTable> HAFSAH_OASIS = key("chests/hafsah_oasis");
	public static final ResourceKey<LootTable> SEWER_RUN = key("chests/sewer_run");
	public static final ResourceKey<LootTable> CRYPT_LOOT = key("chests/crypt_loot");
	public static final ResourceKey<LootTable> CRYPT_LOOT_DEEP = key("chests/crypt_loot_deep");
	public static final ResourceKey<LootTable> NETHER_DUNGEON_LOOT = key("chests/nether_dungeon_loot");
	public static final ResourceKey<LootTable> NETHER_DUNGEON_LOOT_DEEP = key("chests/nether_dungeon_loot_deep");
	public static final ResourceKey<LootTable> FROZEN_KEEP_REWARD = key("chests/frozen_keep_reward");
	public static final ResourceKey<LootTable> JUNGLE_ZIGGURAT_REWARD = key("chests/jungle_ziggurat_reward");
	public static final ResourceKey<LootTable> SWAMP_SANCTUM_REWARD = key("chests/swamp_sanctum_reward");
	public static final ResourceKey<LootTable> CURSED_MANOR_REWARD = key("chests/cursed_manor_reward");

	private ModLootTables() {
	}

	private static ResourceKey<LootTable> key(String path) {
		return ResourceKey.create(Registries.LOOT_TABLE, ChronicleKeepsMod.id(path));
	}

	public static void init() {
		// Ensures class loading of loot table keys during mod initialization.
	}
}


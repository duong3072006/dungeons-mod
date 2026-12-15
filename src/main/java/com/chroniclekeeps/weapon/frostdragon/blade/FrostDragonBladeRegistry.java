package com.chroniclekeeps.weapon.frostdragon.blade;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

/**
 * Isolated common/server registry for <b>Băng Long Tinh Kiếm</b> ({@code chroniclekeeps:frost_dragon_blade}).
 */
public final class FrostDragonBladeRegistry {
	public static Item FROST_DRAGON_BLADE;

	private FrostDragonBladeRegistry() {}

	public static void register() {
		FROST_DRAGON_BLADE = Registry.register(
			BuiltInRegistries.ITEM,
			ChronicleKeepsMod.id("frost_dragon_blade"),
			new FrostDragonBladeItem()
		);

		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(entries ->
			entries.accept(FROST_DRAGON_BLADE)
		);

		FrostBladeStateS2CPacket.registerPayloadType();
		FrostDragonBladeCombatManager.registerEvents();
	}
}

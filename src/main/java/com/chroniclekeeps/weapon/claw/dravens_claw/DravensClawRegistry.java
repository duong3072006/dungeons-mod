package com.chroniclekeeps.weapon.claw.dravens_claw;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

/**
 * Isolated common/server registry for <b>Móng Vuốt Draven</b> ({@code chroniclekeeps:dravens_claw}).
 * <p>100% Server-Safe (ZERO {@code net.minecraft.client.*} imports).</p>
 */
public final class DravensClawRegistry {
	public static Item DRAVENS_CLAW;

	private DravensClawRegistry() {}

	public static void register() {
		DRAVENS_CLAW = Registry.register(
			BuiltInRegistries.ITEM,
			ChronicleKeepsMod.id("dravens_claw"),
			new DravensClawItem()
		);

		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(entries ->
			entries.accept(DRAVENS_CLAW)
		);

		DravensClawStateS2CPacket.registerPayloadType();
		DravensClawCombatManager.registerEvents();
	}
}

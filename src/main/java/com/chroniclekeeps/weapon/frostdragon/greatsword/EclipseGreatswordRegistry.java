package com.chroniclekeeps.weapon.frostdragon.greatsword;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

/**
 * Isolated common/server registry entry-point for the <b>Hắc Diệm Băng Long Trọng Kiếm</b> module
 * ({@code chroniclekeeps:eclipse_frost_greatsword}) and its 3D GeckoLib skill entities.
 *
 * <p>Registered via a single isolated line in {@link ChronicleKeepsMod#onInitialize()}.
 */
public final class EclipseGreatswordRegistry {
	public static Item ECLIPSE_FROST_GREATSWORD;

	public static EntityType<EclipseIceSpikeEntity> ECLIPSE_ICE_SPIKE;

	private EclipseGreatswordRegistry() {}

	public static void register() {
		ECLIPSE_FROST_GREATSWORD = Registry.register(
			BuiltInRegistries.ITEM,
			ChronicleKeepsMod.id("eclipse_frost_greatsword"),
			new EclipseFrostGreatswordItem()
		);

		ECLIPSE_ICE_SPIKE = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			ChronicleKeepsMod.id("eclipse_ice_spike"),
			EntityType.Builder.<EclipseIceSpikeEntity>of(EclipseIceSpikeEntity::new, MobCategory.MISC)
				.sized(1.6f, 3.2f)
				.clientTrackingRange(64)
				.updateInterval(1)
				.fireImmune()
				.build()
		);

		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(entries ->
			entries.accept(ECLIPSE_FROST_GREATSWORD)
		);

		EclipseGreatswordStateS2CPacket.registerPayloadType();
		EclipseGreatswordCombatManager.registerEvents();
	}
}

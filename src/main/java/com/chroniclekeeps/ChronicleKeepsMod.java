package com.chroniclekeeps;

import com.chroniclekeeps.entity.SoulfireArrowEntity;
import com.chroniclekeeps.entity.rogue.SkeletonRogueAnimS2CPacket;
import com.chroniclekeeps.entity.sketchfab.SketchfabMobAnimS2CPacket;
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
import com.chroniclekeeps.item.VoidLeviathanRayBowItem;
import com.chroniclekeeps.item.WarpedVoidMantisKusarigamaItem;
import com.chroniclekeeps.item.WhiteTigerFrostGlaiveItem;
import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import com.chroniclekeeps.ore.ModOreWorldgen;
import com.chroniclekeeps.ore.ModOres;
import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.RaceCommand;
import com.chroniclekeeps.race.RaceNetworking;
import com.chroniclekeeps.race.RacePassiveHandler;
import com.chroniclekeeps.race.RaceWeightConfig;
import com.chroniclekeeps.registry.ModEffects;
import com.chroniclekeeps.registry.ModEntities;
import com.chroniclekeeps.registry.ModItems;
import com.chroniclekeeps.registry.ModLootTables;
import com.chroniclekeeps.registry.ModStructurePieces;
import com.chroniclekeeps.registry.ModStructurePlacements;
import com.chroniclekeeps.registry.ModStructureProcessors;
import com.chroniclekeeps.registry.ModStructures;
import com.chroniclekeeps.weapon.claw.dravens_claw.DravensClawRegistry;
import com.chroniclekeeps.weapon.frostdragon.WeaponSkillC2SPayload;
import com.chroniclekeeps.weapon.frostdragon.blade.FrostDragonBladeRegistry;
import com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseGreatswordRegistry;
import com.chroniclekeeps.worldgen.CanaryWorldSpawnHandler;
import com.chroniclekeeps.worldgen.structure.CherryDragonPavilionBellRitual;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ChronicleKeepsMod implements ModInitializer {
	public static final String MOD_ID = "chroniclekeeps";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		ModEffects.register();
		ModEntities.register();
		ModItems.register();
		ModOres.register();
		ModOreWorldgen.register();
		EclipseGreatswordRegistry.register();
		FrostDragonBladeRegistry.register();
		DravensClawRegistry.register();
		WeaponSkillC2SPayload.registerPayloadAndReceiver();
		ModLootTables.init();
		ModStructurePieces.register();
		ModStructurePlacements.register();
		ModStructureProcessors.register();
		ModStructures.register();
		CherryDragonPavilionBellRitual.register();
		ModAttachments.register();
		RaceWeightConfig.loadOrCreate();
		RaceNetworking.registerPayloadsAndServerReceivers();
		GauntletEffectsS2CPacket.registerPayloadType();
		WhiteTigerFrostGlaiveItem.registerServerEvents();
		BogLordSporeStaffItem.registerServerEvents();
		HollowStagHalberdItem.registerServerEvents();
		GildedVenomLanceItem.registerServerEvents();
		SakuraShogunOdachiItem.registerServerEvents();
		AbyssalColossusAnchorItem.registerServerEvents();
		AnubisJudgmentKhopeshItem.registerServerEvents();
		ArchonPrismGreatswordItem.registerServerEvents();
		CloudspireWindWingGreatbowItem.registerServerEvents();
		CryptMawScytheItem.registerServerEvents();
		InfernalTuskFlailItem.registerServerEvents();
		CatacombSoulWeaverCleaverItem.registerServerEvents();
		FoundryMagmaWyrmWhipbladeItem.registerServerEvents();
		WarpedVoidMantisKusarigamaItem.registerServerEvents();
		InfernalCentaurTridentItem.registerServerEvents();
		VoidLeviathanRayBowItem.registerServerEvents();
		SoulfireArrowEntity.registerServerEvents();
		CanaryWorldSpawnHandler.register();
		SkeletonRogueAnimS2CPacket.registerPayloadType();
		SketchfabMobAnimS2CPacket.registerPayloadType();
		RacePassiveHandler.registerEvents();
		RaceCommand.register();
		LOGGER.info("Chronicle Keeps initialized: registered 32 worldgen structures, 6 bosses (including Ice Tiger Boss in Frozen Keep & Jungle Sentinel in Jungle Ziggurat), and the 11-Race Lineage System.");
	}
}


package com.chroniclekeeps;

import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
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
		ModLootTables.init();
		ModStructurePieces.register();
		ModStructurePlacements.register();
		ModStructureProcessors.register();
		ModStructures.register();
		ModAttachments.register();
		RaceWeightConfig.loadOrCreate();
		RaceNetworking.registerPayloadsAndServerReceivers();
		GauntletEffectsS2CPacket.registerPayloadType();
		RacePassiveHandler.registerEvents();
		RaceCommand.register();
		LOGGER.info("Chronicle Keeps initialized: registered 32 worldgen structures, 6 bosses (including Ice Tiger Boss in Frozen Keep & Jungle Sentinel in Jungle Ziggurat), and the 11-Race Lineage System.");
	}
}


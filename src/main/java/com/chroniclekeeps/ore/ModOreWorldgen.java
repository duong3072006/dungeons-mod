package com.chroniclekeeps.ore;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * Registers strict Deepslate-only Overworld ore generation for Chronicle Keeps via Fabric {@link BiomeModifications}
 * (single source of truth — ZERO Stone/Tuff targets and ZERO duplicate biome registrations):
 * <ul>
 *   <li>4 Gem Ores ({@code deepslate_sapphire_ore}, {@code deepslate_ruby_ore}, {@code deepslate_aquamarine_ore}, {@code deepslate_topaz_ore}):
 *       {@code Y = -63 .. 0}, strict {@code block_match(Blocks.DEEPSLATE)}, {@code Feature.ORE size = 4, discard = 0.0F}, {@code count = 3}.</li>
 *   <li>4 Rare/Metal Ores ({@code deepslate_adamire_ore}, {@code deepslate_mythril_ore}, {@code deepslate_orichalcum_ore}, {@code deepslate_celestite_ore}):
 *       {@code Y = -63 .. 0}, strict {@code block_match(Blocks.DEEPSLATE)}, {@code Feature.ORE size = 4, discard = 0.0F}, {@code count = 2}.</li>
 *   <li>Rainbow Ore ({@code deepslate_rainbow_ore}):
 *       {@code Y = -63 .. -50}, strict {@code block_match(Blocks.DEEPSLATE)}, {@code Feature.REPLACE_SINGLE_BLOCK} (strictly 1 block),
 *       {@code rarity_filter = 10}, {@code count = 1}.</li>
 * </ul>
 * <p>100% server-safe (ZERO {@code net.minecraft.client.*} imports).</p>
 */
public final class ModOreWorldgen {
	private static final ResourceKey<PlacedFeature> ORE_SAPPHIRE = key("ore_sapphire");
	private static final ResourceKey<PlacedFeature> ORE_RUBY = key("ore_ruby");
	private static final ResourceKey<PlacedFeature> ORE_AQUAMARINE = key("ore_aquamarine");
	private static final ResourceKey<PlacedFeature> ORE_TOPAZ = key("ore_topaz");
	private static final ResourceKey<PlacedFeature> ORE_MYTHRIL = key("ore_mythril");
	private static final ResourceKey<PlacedFeature> ORE_ORICHALCUM = key("ore_orichalcum");
	private static final ResourceKey<PlacedFeature> ORE_CELESTITE = key("ore_celestite");
	private static final ResourceKey<PlacedFeature> ORE_ADAMIRE = key("ore_adamire");
	private static final ResourceKey<PlacedFeature> ORE_RAINBOW = key("ore_rainbow");

	private ModOreWorldgen() {}

	private static ResourceKey<PlacedFeature> key(String name) {
		return ResourceKey.create(Registries.PLACED_FEATURE, ChronicleKeepsMod.id(name));
	}

	public static void register() {
		// Gem group (Deepslate Y = -63 .. 0, size = 4, count = 3)
		BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.UNDERGROUND_ORES, ORE_SAPPHIRE);
		BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.UNDERGROUND_ORES, ORE_RUBY);
		BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.UNDERGROUND_ORES, ORE_AQUAMARINE);
		BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.UNDERGROUND_ORES, ORE_TOPAZ);

		// Metal & rare crystal group (Deepslate Y = -63 .. 0, size = 4, count = 2)
		BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.UNDERGROUND_ORES, ORE_MYTHRIL);
		BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.UNDERGROUND_ORES, ORE_ORICHALCUM);
		BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.UNDERGROUND_ORES, ORE_CELESTITE);
		BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.UNDERGROUND_ORES, ORE_ADAMIRE);

		// Rainbow Ore (Deep Deepslate Y = -63 .. -50, replace_single_block = strictly 1 block, rarity = 8, count = 1)
		BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.UNDERGROUND_ORES, ORE_RAINBOW);
	}
}

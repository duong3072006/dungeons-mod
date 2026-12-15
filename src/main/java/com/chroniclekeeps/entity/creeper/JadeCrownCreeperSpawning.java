package com.chroniclekeeps.entity.creeper;

import com.chroniclekeeps.registry.ModEntities;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.function.Predicate;

/**
 * Natural night-time Overworld spawning for {@code chroniclekeeps:jade_crown_creeper} (Fabric 1.21.1):
 * <ul>
 *   <li>Standard Overworld biomes ({@code #minecraft:is_overworld}) excluding {@link Biomes#MUSHROOM_FIELDS}
 *       and {@link Biomes#DEEP_DARK}, matching vanilla Creeper habitat.</li>
 *   <li>Significantly rarer than vanilla Creepers ({@code weight = 18} vs vanilla {@code 100}), solo spawns only
 *       ({@code minCount = 1, maxCount = 1}).</li>
 *   <li>Night/darkness-only {@link SpawnPlacements} using {@link JadeCrownCreeperEntity#checkSplitCreeperSpawnRules}
 *       with a {@code 48.0D}-block density cap (max {@code 2} nearby).</li>
 * </ul>
 */
public final class JadeCrownCreeperSpawning {
	public static final int SPAWN_WEIGHT = 18;
	public static final int MIN_GROUP_SIZE = 1;
	public static final int MAX_GROUP_SIZE = 1;

	private static final Predicate<BiomeSelectionContext> OVERWORLD_NIGHT_SELECTOR = ctx -> {
		if (!BiomeSelectors.tag(BiomeTags.IS_OVERWORLD).test(ctx) && !BiomeSelectors.foundInOverworld().test(ctx)) {
			return false;
		}
		return !ctx.getBiomeKey().equals(Biomes.MUSHROOM_FIELDS)
			&& !ctx.getBiomeKey().equals(Biomes.DEEP_DARK);
	};

	private static boolean initialized = false;

	private JadeCrownCreeperSpawning() {
	}

	public static void init() {
		if (initialized) {
			return;
		}
		initialized = true;

		SpawnPlacements.register(
			ModEntities.JADE_CROWN_CREEPER,
			SpawnPlacementTypes.ON_GROUND,
			Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
			JadeCrownCreeperEntity::checkSplitCreeperSpawnRules
		);

		BiomeModifications.addSpawn(
			OVERWORLD_NIGHT_SELECTOR,
			MobCategory.MONSTER,
			ModEntities.JADE_CROWN_CREEPER,
			SPAWN_WEIGHT,
			MIN_GROUP_SIZE,
			MAX_GROUP_SIZE
		);
	}
}

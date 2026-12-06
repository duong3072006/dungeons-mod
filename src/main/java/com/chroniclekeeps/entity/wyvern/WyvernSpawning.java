package com.chroniclekeeps.entity.wyvern;

import com.chroniclekeeps.registry.ModEntities;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Set;
import java.util.function.Predicate;

/**
 * Đăng ký sinh sản tự nhiên trên bầu trời vùng núi cho mob thường Hỏa Diệm Long Wyvern
 * (`chroniclekeeps:magma_wyvern`) trên Fabric 1.21.1:
 * - Spawn theo bầy 3–4 con (`weight = 1`, `minCount = 3`, `maxCount = 4`) tại `#minecraft:is_mountain`
 *   và các biome đồi núi cao (giãn cách thưa giữa các bầy vùng núi).
 * - Dùng `SpawnPlacementTypes.NO_RESTRICTIONS` + `Heightmap.Types.MOTION_BLOCKING_NO_LEAVES`
 *   kèm kiểm tra bầu trời lộ thiên, độ cao `Y >= 80`, khoảng không sạch block và cách ly vành khuyên 240 block.
 */
public final class WyvernSpawning {
    public static final int SPAWN_WEIGHT = 1;
    public static final int MIN_GROUP_SIZE = 3;
    public static final int MAX_GROUP_SIZE = 4;

    private static final Set<ResourceKey<Biome>> MOUNTAIN_BIOME_KEYS = Set.of(
            Biomes.JAGGED_PEAKS,
            Biomes.STONY_PEAKS,
            Biomes.FROZEN_PEAKS,
            Biomes.SNOWY_SLOPES,
            Biomes.GROVE,
            Biomes.MEADOW,
            Biomes.WINDSWEPT_HILLS,
            Biomes.WINDSWEPT_GRAVELLY_HILLS,
            Biomes.WINDSWEPT_FOREST
    );

    private static final Predicate<BiomeSelectionContext> MOUNTAIN_BIOME_SELECTOR =
            ctx -> ctx.hasTag(BiomeTags.IS_MOUNTAIN) || MOUNTAIN_BIOME_KEYS.contains(ctx.getBiomeKey());

    private static boolean initialized = false;

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;

        // 1. Điều kiện Spawn trên không lộ thiên & chống lag (cả ngày lẫn đêm)
        SpawnPlacements.register(
                ModEntities.MAGMA_WYVERN,
                SpawnPlacementTypes.NO_RESTRICTIONS,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                MagmaWyvernEntity::checkDragonSkySpawnRules
        );

        // 2. Đăng ký spawn tự nhiên theo bầy 3–4 con tại các vùng núi (Fabric BiomeModifications API)
        BiomeModifications.addSpawn(
                MOUNTAIN_BIOME_SELECTOR,
                MobCategory.MONSTER,
                ModEntities.MAGMA_WYVERN,
                SPAWN_WEIGHT,
                MIN_GROUP_SIZE,
                MAX_GROUP_SIZE
        );
    }

    private WyvernSpawning() {}
}

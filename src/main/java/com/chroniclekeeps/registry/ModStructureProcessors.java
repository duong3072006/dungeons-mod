package com.chroniclekeeps.registry;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.worldgen.processor.AmethystVaultBossProcessor;
import com.chroniclekeeps.worldgen.processor.BadlandsStrongholdBossProcessor;
import com.chroniclekeeps.worldgen.processor.BasaltFoundryBossProcessor;
import com.chroniclekeeps.worldgen.processor.CrimsonCitadelBossProcessor;
import com.chroniclekeeps.worldgen.processor.CursedManorBossProcessor;
import com.chroniclekeeps.worldgen.processor.DesertTombBossProcessor;
import com.chroniclekeeps.worldgen.processor.FrozenKeepBossProcessor;
import com.chroniclekeeps.worldgen.processor.InfernalBastionBossProcessor;
import com.chroniclekeeps.worldgen.processor.JungleZigguratBossProcessor;
import com.chroniclekeeps.worldgen.processor.MountainMonasteryBossProcessor;
import com.chroniclekeeps.worldgen.processor.SkyCitadelBossProcessor;
import com.chroniclekeeps.worldgen.processor.SoulCatacombsBossProcessor;
import com.chroniclekeeps.worldgen.processor.SunkenTempleBossProcessor;
import com.chroniclekeeps.worldgen.processor.SwampSanctumBossProcessor;
import com.chroniclekeeps.worldgen.processor.UndergroundCryptBossProcessor;
import com.chroniclekeeps.worldgen.processor.VoidCitadelBossProcessor;
import com.chroniclekeeps.worldgen.processor.WarpedSanctuaryBossProcessor;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;

public final class ModStructureProcessors {
	public static final StructureProcessorType<FrozenKeepBossProcessor> FROZEN_KEEP_BOSS =
		Registry.register(
			BuiltInRegistries.STRUCTURE_PROCESSOR,
			ChronicleKeepsMod.id("frozen_keep_boss_spawner"),
			() -> FrozenKeepBossProcessor.CODEC
		);

	public static final StructureProcessorType<JungleZigguratBossProcessor> JUNGLE_ZIGGURAT_BOSS =
		Registry.register(
			BuiltInRegistries.STRUCTURE_PROCESSOR,
			ChronicleKeepsMod.id("jungle_ziggurat_boss_spawner"),
			() -> JungleZigguratBossProcessor.CODEC
		);

	public static final StructureProcessorType<SwampSanctumBossProcessor> SWAMP_SANCTUM_BOSS =
		Registry.register(
			BuiltInRegistries.STRUCTURE_PROCESSOR,
			ChronicleKeepsMod.id("swamp_sanctum_boss_spawner"),
			() -> SwampSanctumBossProcessor.CODEC
		);

	public static final StructureProcessorType<CursedManorBossProcessor> CURSED_MANOR_BOSS =
		Registry.register(
			BuiltInRegistries.STRUCTURE_PROCESSOR,
			ChronicleKeepsMod.id("cursed_manor_boss_spawner"),
			() -> CursedManorBossProcessor.CODEC
		);

	public static final StructureProcessorType<BadlandsStrongholdBossProcessor> BADLANDS_STRONGHOLD_BOSS =
		Registry.register(
			BuiltInRegistries.STRUCTURE_PROCESSOR,
			ChronicleKeepsMod.id("badlands_stronghold_boss_spawner"),
			() -> BadlandsStrongholdBossProcessor.CODEC
		);

	public static final StructureProcessorType<MountainMonasteryBossProcessor> MOUNTAIN_MONASTERY_BOSS =
		Registry.register(
			BuiltInRegistries.STRUCTURE_PROCESSOR,
			ChronicleKeepsMod.id("mountain_monastery_boss_spawner"),
			() -> MountainMonasteryBossProcessor.CODEC
		);

	public static final StructureProcessorType<SunkenTempleBossProcessor> SUNKEN_TEMPLE_BOSS =
		Registry.register(
			BuiltInRegistries.STRUCTURE_PROCESSOR,
			ChronicleKeepsMod.id("sunken_temple_boss_spawner"),
			() -> SunkenTempleBossProcessor.CODEC
		);

	public static final StructureProcessorType<DesertTombBossProcessor> DESERT_TOMB_BOSS =
		Registry.register(
			BuiltInRegistries.STRUCTURE_PROCESSOR,
			ChronicleKeepsMod.id("desert_tomb_boss_spawner"),
			() -> DesertTombBossProcessor.CODEC
		);

	public static final StructureProcessorType<AmethystVaultBossProcessor> AMETHYST_VAULT_BOSS =
		Registry.register(
			BuiltInRegistries.STRUCTURE_PROCESSOR,
			ChronicleKeepsMod.id("amethyst_vault_boss_spawner"),
			() -> AmethystVaultBossProcessor.CODEC
		);

	public static final StructureProcessorType<SkyCitadelBossProcessor> SKY_CITADEL_BOSS =
		Registry.register(
			BuiltInRegistries.STRUCTURE_PROCESSOR,
			ChronicleKeepsMod.id("sky_citadel_boss_spawner"),
			() -> SkyCitadelBossProcessor.CODEC
		);

	public static final StructureProcessorType<UndergroundCryptBossProcessor> UNDERGROUND_CRYPT_BOSS =
		Registry.register(
			BuiltInRegistries.STRUCTURE_PROCESSOR,
			ChronicleKeepsMod.id("underground_crypt_boss_spawner"),
			() -> UndergroundCryptBossProcessor.CODEC
		);

	public static final StructureProcessorType<CrimsonCitadelBossProcessor> CRIMSON_CITADEL_BOSS =
		Registry.register(
			BuiltInRegistries.STRUCTURE_PROCESSOR,
			ChronicleKeepsMod.id("crimson_citadel_boss_spawner"),
			() -> CrimsonCitadelBossProcessor.CODEC
		);

	public static final StructureProcessorType<SoulCatacombsBossProcessor> SOUL_CATACOMBS_BOSS =
		Registry.register(
			BuiltInRegistries.STRUCTURE_PROCESSOR,
			ChronicleKeepsMod.id("soul_catacombs_boss_spawner"),
			() -> SoulCatacombsBossProcessor.CODEC
		);

	public static final StructureProcessorType<BasaltFoundryBossProcessor> BASALT_FOUNDRY_BOSS =
		Registry.register(
			BuiltInRegistries.STRUCTURE_PROCESSOR,
			ChronicleKeepsMod.id("basalt_foundry_boss_spawner"),
			() -> BasaltFoundryBossProcessor.CODEC
		);

	public static final StructureProcessorType<WarpedSanctuaryBossProcessor> WARPED_SANCTUARY_BOSS =
		Registry.register(
			BuiltInRegistries.STRUCTURE_PROCESSOR,
			ChronicleKeepsMod.id("warped_sanctuary_boss_spawner"),
			() -> WarpedSanctuaryBossProcessor.CODEC
		);

	public static final StructureProcessorType<InfernalBastionBossProcessor> INFERNAL_BASTION_BOSS =
		Registry.register(
			BuiltInRegistries.STRUCTURE_PROCESSOR,
			ChronicleKeepsMod.id("infernal_bastion_boss_spawner"),
			() -> InfernalBastionBossProcessor.CODEC
		);

	public static final StructureProcessorType<VoidCitadelBossProcessor> VOID_CITADEL_BOSS =
		Registry.register(
			BuiltInRegistries.STRUCTURE_PROCESSOR,
			ChronicleKeepsMod.id("void_citadel_boss_spawner"),
			() -> VoidCitadelBossProcessor.CODEC
		);

	private ModStructureProcessors() {
	}

	public static void register() {
		// Triggers static registration of custom structure processors.
	}
}


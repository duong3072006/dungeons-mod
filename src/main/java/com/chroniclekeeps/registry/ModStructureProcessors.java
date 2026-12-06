package com.chroniclekeeps.registry;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.worldgen.processor.BadlandsStrongholdBossProcessor;
import com.chroniclekeeps.worldgen.processor.CursedManorBossProcessor;
import com.chroniclekeeps.worldgen.processor.DesertTombBossProcessor;
import com.chroniclekeeps.worldgen.processor.FrozenKeepBossProcessor;
import com.chroniclekeeps.worldgen.processor.JungleZigguratBossProcessor;
import com.chroniclekeeps.worldgen.processor.MountainMonasteryBossProcessor;
import com.chroniclekeeps.worldgen.processor.SunkenTempleBossProcessor;
import com.chroniclekeeps.worldgen.processor.SwampSanctumBossProcessor;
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

	private ModStructureProcessors() {
	}

	public static void register() {
		// Triggers static registration of custom structure processors.
	}
}


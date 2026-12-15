package com.chroniclekeeps.registry;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.worldgen.structure.AtlantisCityStructure;
import com.chroniclekeeps.worldgen.structure.BanditKeepStructure;
import com.chroniclekeeps.worldgen.structure.BrokenHolySwordStructure;
import com.chroniclekeeps.worldgen.structure.FrostIsleStructure;
import com.chroniclekeeps.worldgen.structure.GothicCastleStructure;
import com.chroniclekeeps.worldgen.structure.GrandCathedralStructure;
import com.chroniclekeeps.worldgen.structure.HafsahOasisStructure;
import com.chroniclekeeps.worldgen.structure.HavaraElvenVillageStructure;
import com.chroniclekeeps.worldgen.structure.IceCastleStructure;
import com.chroniclekeeps.worldgen.structure.MeridianBaseStructure;
import com.chroniclekeeps.worldgen.structure.RuinedShrineStructure;
import com.chroniclekeeps.worldgen.structure.SakuraCitadelStructure;
import com.chroniclekeeps.worldgen.structure.SchematicStructure;
import com.chroniclekeeps.worldgen.structure.SunkenCryptStructure;
import com.chroniclekeeps.worldgen.structure.TempleOfSandStructure;
import com.chroniclekeeps.worldgen.structure.WatchtowerStructure;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

public final class ModStructures {
	public static final StructureType<WatchtowerStructure> WATCHTOWER = register("watchtower", WatchtowerStructure.CODEC);
	public static final StructureType<RuinedShrineStructure> RUINED_SHRINE = register("ruined_shrine", RuinedShrineStructure.CODEC);
	public static final StructureType<SunkenCryptStructure> SUNKEN_CRYPT = register("sunken_crypt", SunkenCryptStructure.CODEC);
	public static final StructureType<BanditKeepStructure> BANDIT_KEEP = register("bandit_keep", BanditKeepStructure.CODEC);
	public static final StructureType<TempleOfSandStructure> TEMPLE_OF_SAND = register("temple_of_sand", TempleOfSandStructure.CODEC);
	public static final StructureType<SakuraCitadelStructure> SAKURA_CITADEL = register("sakura_citadel", SakuraCitadelStructure.CODEC);
	public static final StructureType<MeridianBaseStructure> MERIDIAN_BASE = register("meridian_base", MeridianBaseStructure.CODEC);
	public static final StructureType<FrostIsleStructure> FROST_ISLE = register("frost_isle", FrostIsleStructure.CODEC);
	public static final StructureType<GothicCastleStructure> GOTHIC_CASTLE = register("gothic_castle", GothicCastleStructure.CODEC);
	public static final StructureType<AtlantisCityStructure> ATLANTIS_CITY = register("atlantis_city", AtlantisCityStructure.CODEC);
	public static final StructureType<GrandCathedralStructure> GRAND_CATHEDRAL = register("grand_cathedral", GrandCathedralStructure.CODEC);
	public static final StructureType<IceCastleStructure> ICE_CASTLE = register("ice_castle", IceCastleStructure.CODEC);
	public static final StructureType<HavaraElvenVillageStructure> HAVARA_ELVEN_VILLAGE = register("havara_elven_village", HavaraElvenVillageStructure.CODEC);
	public static final StructureType<HafsahOasisStructure> HAFSAH_OASIS = register("hafsah_oasis", HafsahOasisStructure.CODEC);
	public static final StructureType<SchematicStructure> SCHEMATIC_STRUCTURE = register("schematic_structure", SchematicStructure.CODEC);
	public static final StructureType<BrokenHolySwordStructure> BROKEN_HOLY_SWORD = register("broken_holy_sword", BrokenHolySwordStructure.CODEC);

	private ModStructures() {
	}

	private static <S extends Structure> StructureType<S> register(String id, MapCodec<S> codec) {
		return Registry.register(BuiltInRegistries.STRUCTURE_TYPE, ChronicleKeepsMod.id(id), () -> codec);
	}

	public static void register() {
		// Static fields perform registration when this class is loaded.
	}
}


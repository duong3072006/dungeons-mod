package com.chroniclekeeps.registry;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.worldgen.placement.HavaraQuadPlacement;
import com.chroniclekeeps.worldgen.placement.QuadSpreadPlacement;
import com.chroniclekeeps.worldgen.placement.SafeSpreadPlacement;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

public final class ModStructurePlacements {
	public static final StructurePlacementType<HavaraQuadPlacement> HAVARA_QUAD =
		register("havara_quad", HavaraQuadPlacement.CODEC);
	public static final StructurePlacementType<QuadSpreadPlacement> QUAD_SPREAD =
		register("quad_spread", QuadSpreadPlacement.CODEC);
	public static final StructurePlacementType<SafeSpreadPlacement> SAFE_SPREAD =
		register("safe_spread", SafeSpreadPlacement.CODEC);

	private ModStructurePlacements() {
	}

	private static <SP extends StructurePlacement> StructurePlacementType<SP> register(String id, MapCodec<SP> codec) {
		return Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT, ChronicleKeepsMod.id(id), () -> codec);
	}

	public static void register() {
		// Static fields perform registration when this class is loaded.
	}
}


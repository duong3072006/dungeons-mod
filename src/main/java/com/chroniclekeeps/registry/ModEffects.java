package com.chroniclekeeps.registry;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.effect.RootedMobEffect;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;

/**
 * Registers custom status effects for Chronicle Keeps.
 */
public final class ModEffects {
	public static final Holder<MobEffect> ROOTED = Registry.registerForHolder(
		BuiltInRegistries.MOB_EFFECT,
		ChronicleKeepsMod.id("rooted"),
		new RootedMobEffect()
	);

	private ModEffects() {
	}

	public static void register() {
		// Triggers static registration during mod initialization
	}
}


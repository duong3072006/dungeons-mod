package com.chroniclekeeps.race;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/**
 * Applies and cleans up all Minecraft 1.21+ ResourceLocation-keyed AttributeModifiers for the 11 Races.
 */
public final class RaceAttributeHandler {
	// Base race modifier IDs
	private static final ResourceLocation ID_MAX_HEALTH = ChronicleKeepsMod.id("race_max_health");
	private static final ResourceLocation ID_ARMOR = ChronicleKeepsMod.id("race_armor");
	private static final ResourceLocation ID_ATTACK_DAMAGE = ChronicleKeepsMod.id("race_attack_damage");
	private static final ResourceLocation ID_ATTACK_SPEED = ChronicleKeepsMod.id("race_attack_speed");
	private static final ResourceLocation ID_MOVEMENT_SPEED = ChronicleKeepsMod.id("race_movement_speed");
	private static final ResourceLocation ID_SCALE = ChronicleKeepsMod.id("race_scale");
	private static final ResourceLocation ID_KNOCKBACK_RES = ChronicleKeepsMod.id("race_knockback_resistance");
	private static final ResourceLocation ID_ENTITY_REACH = ChronicleKeepsMod.id("race_entity_reach");
	private static final ResourceLocation ID_BLOCK_REACH = ChronicleKeepsMod.id("race_block_reach");
	private static final ResourceLocation ID_STEP_HEIGHT = ChronicleKeepsMod.id("race_step_height");
	private static final ResourceLocation ID_GRAVITY = ChronicleKeepsMod.id("race_gravity");
	private static final ResourceLocation ID_JUMP_STRENGTH = ChronicleKeepsMod.id("race_jump_strength");
	private static final ResourceLocation ID_WATER_SPEED = ChronicleKeepsMod.id("race_water_movement_efficiency");

	// Dynamic conditional modifier IDs
	private static final ResourceLocation ID_COND_SPEED = ChronicleKeepsMod.id("race_conditional_speed");
	private static final ResourceLocation ID_COND_STEP = ChronicleKeepsMod.id("race_conditional_step");
	private static final ResourceLocation ID_COND_JUMP = ChronicleKeepsMod.id("race_conditional_jump");

	private record AttrKey(Holder<Attribute> attribute, ResourceLocation id) {}

	private static final List<AttrKey> ALL_KEYS = List.of(
		new AttrKey(Attributes.MAX_HEALTH, ID_MAX_HEALTH),
		new AttrKey(Attributes.ARMOR, ID_ARMOR),
		new AttrKey(Attributes.ATTACK_DAMAGE, ID_ATTACK_DAMAGE),
		new AttrKey(Attributes.ATTACK_SPEED, ID_ATTACK_SPEED),
		new AttrKey(Attributes.MOVEMENT_SPEED, ID_MOVEMENT_SPEED),
		new AttrKey(Attributes.MOVEMENT_SPEED, ID_COND_SPEED),
		new AttrKey(Attributes.SCALE, ID_SCALE),
		new AttrKey(Attributes.KNOCKBACK_RESISTANCE, ID_KNOCKBACK_RES),
		new AttrKey(Attributes.ENTITY_INTERACTION_RANGE, ID_ENTITY_REACH),
		new AttrKey(Attributes.BLOCK_INTERACTION_RANGE, ID_BLOCK_REACH),
		new AttrKey(Attributes.STEP_HEIGHT, ID_STEP_HEIGHT),
		new AttrKey(Attributes.STEP_HEIGHT, ID_COND_STEP),
		new AttrKey(Attributes.GRAVITY, ID_GRAVITY),
		new AttrKey(Attributes.JUMP_STRENGTH, ID_JUMP_STRENGTH),
		new AttrKey(Attributes.JUMP_STRENGTH, ID_COND_JUMP),
		new AttrKey(Attributes.WATER_MOVEMENT_EFFICIENCY, ID_WATER_SPEED)
	);

	private RaceAttributeHandler() {
	}

	/** Removes all race-related attribute modifiers from the player cleanly. */
	public static void clearAllRaceModifiers(Player player) {
		for (AttrKey key : ALL_KEYS) {
			AttributeInstance inst = player.getAttribute(key.attribute());
			if (inst != null) {
				inst.removeModifier(key.id());
			}
		}
	}

	/**
	 * Clears old modifiers, applies base + conditional modifiers for the race,
	 * and clamps current HP cleanly when max health changes.
	 */
	public static void applyRaceAttributes(Player player, RaceType race, boolean healToNewMaxIfHigher) {
		float prevMax = player.getMaxHealth();
		clearAllRaceModifiers(player);

		if (race != null && race != RaceType.NONE) {
			switch (race) {
				case HUMAN -> {
					// 20 HP, standard baseline
				}
				case ELF -> {
					addMod(player, Attributes.MAX_HEALTH, ID_MAX_HEALTH, -4.0, AttributeModifier.Operation.ADD_VALUE);
					addMod(player, Attributes.ATTACK_SPEED, ID_ATTACK_SPEED, 0.10, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
					// +10% speed is managed dynamically in refreshConditionalAttributes (suppressed by heavy armor)
				}
				case DWARF -> {
					addMod(player, Attributes.ARMOR, ID_ARMOR, 2.0, AttributeModifier.Operation.ADD_VALUE);
					addMod(player, Attributes.SCALE, ID_SCALE, -0.15, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
					addMod(player, Attributes.MOVEMENT_SPEED, ID_MOVEMENT_SPEED, -0.08, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
					addMod(player, Attributes.ENTITY_INTERACTION_RANGE, ID_ENTITY_REACH, -0.35, AttributeModifier.Operation.ADD_VALUE);
					addMod(player, Attributes.BLOCK_INTERACTION_RANGE, ID_BLOCK_REACH, -0.35, AttributeModifier.Operation.ADD_VALUE);
				}
				case ORC -> {
					// 20 HP standard baseline (no bonus max health modifier)
					addMod(player, Attributes.ATTACK_DAMAGE, ID_ATTACK_DAMAGE, 2.0, AttributeModifier.Operation.ADD_VALUE);
					addMod(player, Attributes.SCALE, ID_SCALE, 0.30, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
					addMod(player, Attributes.ATTACK_SPEED, ID_ATTACK_SPEED, -0.10, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
					addMod(player, Attributes.KNOCKBACK_RESISTANCE, ID_KNOCKBACK_RES, 0.30, AttributeModifier.Operation.ADD_VALUE);
				}
				case UNDEAD -> {
					addMod(player, Attributes.KNOCKBACK_RESISTANCE, ID_KNOCKBACK_RES, 0.10, AttributeModifier.Operation.ADD_VALUE);
				}
				case BEASTKIN -> {
					addMod(player, Attributes.MAX_HEALTH, ID_MAX_HEALTH, -2.0, AttributeModifier.Operation.ADD_VALUE);
					// +15% speed, step height 1.0, high jump, and Full Moon +10% speed are managed dynamically
				}
				case LIZARDFOLK -> {
					addMod(player, Attributes.MAX_HEALTH, ID_MAX_HEALTH, 2.0, AttributeModifier.Operation.ADD_VALUE);
					addMod(player, Attributes.ARMOR, ID_ARMOR, 3.0, AttributeModifier.Operation.ADD_VALUE);
					addMod(player, Attributes.WATER_MOVEMENT_EFFICIENCY, ID_WATER_SPEED, 0.85, AttributeModifier.Operation.ADD_VALUE);
				}
				case DRAGONBORN -> {
					addMod(player, Attributes.MAX_HEALTH, ID_MAX_HEALTH, 4.0, AttributeModifier.Operation.ADD_VALUE);
					addMod(player, Attributes.ARMOR, ID_ARMOR, 2.0, AttributeModifier.Operation.ADD_VALUE);
					addMod(player, Attributes.ATTACK_DAMAGE, ID_ATTACK_DAMAGE, 1.5, AttributeModifier.Operation.ADD_VALUE);
					addMod(player, Attributes.SCALE, ID_SCALE, 0.10, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
					addMod(player, Attributes.KNOCKBACK_RESISTANCE, ID_KNOCKBACK_RES, 0.40, AttributeModifier.Operation.ADD_VALUE);
				}
				case AVIAN -> {
					addMod(player, Attributes.MAX_HEALTH, ID_MAX_HEALTH, -6.0, AttributeModifier.Operation.ADD_VALUE);
					addMod(player, Attributes.MOVEMENT_SPEED, ID_MOVEMENT_SPEED, 0.15, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
					addMod(player, Attributes.GRAVITY, ID_GRAVITY, -0.25, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
					addMod(player, Attributes.JUMP_STRENGTH, ID_JUMP_STRENGTH, 0.16, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
				}
				case ANGEL -> {
					addMod(player, Attributes.ATTACK_DAMAGE, ID_ATTACK_DAMAGE, 1.5, AttributeModifier.Operation.ADD_VALUE);
					addMod(player, Attributes.ARMOR, ID_ARMOR, 1.0, AttributeModifier.Operation.ADD_VALUE);
				}
				case GOBLIN -> {
					addMod(player, Attributes.MAX_HEALTH, ID_MAX_HEALTH, -6.0, AttributeModifier.Operation.ADD_VALUE);
					addMod(player, Attributes.SCALE, ID_SCALE, -0.50, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
					addMod(player, Attributes.ATTACK_SPEED, ID_ATTACK_SPEED, 0.10, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
					addMod(player, Attributes.ATTACK_DAMAGE, ID_ATTACK_DAMAGE, -1.0, AttributeModifier.Operation.ADD_VALUE);
					addMod(player, Attributes.ENTITY_INTERACTION_RANGE, ID_ENTITY_REACH, -0.40, AttributeModifier.Operation.ADD_VALUE);
				}
				case NONE -> {}
			}
		}

		refreshConditionalAttributes(player, race);

		float newMax = player.getMaxHealth();
		if (player.getHealth() > newMax) {
			player.setHealth(newMax);
		} else if (healToNewMaxIfHigher && newMax > prevMax && player.getHealth() >= prevMax - 0.1F) {
			player.setHealth(newMax);
		}
	}

	/**
	 * Updates armor-dependent and environment-dependent speed/step/jump modifiers smoothly without churn.
	 */
	public static void refreshConditionalAttributes(Player player, RaceType race) {
		if (race == null || race == RaceType.NONE) {
			removeMod(player, Attributes.MOVEMENT_SPEED, ID_COND_SPEED);
			removeMod(player, Attributes.STEP_HEIGHT, ID_COND_STEP);
			removeMod(player, Attributes.JUMP_STRENGTH, ID_COND_JUMP);
			return;
		}

		double condSpeed = 0.0;
		double condStep = 0.0;
		double condJump = 0.0;

		switch (race) {
			case ELF -> {
				// Lose +10% movement speed when wearing heavy armor (Diamond / Netherite)
				if (!RacePassiveHandler.isWearingHeavyArmorForElf(player)) {
					condSpeed = 0.10;
				}
			}
			case BEASTKIN -> {
				// Lose ALL speed & jump/step bonuses when wearing ANY Iron+ armor
				boolean heavy = RacePassiveHandler.isWearingIronOrBetterArmor(player);
				if (!heavy) {
					condSpeed = 0.15;
					condStep = 0.40; // vanilla 0.60 + 0.40 = 1.00
					condJump = 0.10;
				}
				// Full Moon outdoors at night in Overworld: +10% movement speed (stacks cleanly)
				if (RacePassiveHandler.isBeastkinFullMoonActive(player)) {
					condSpeed += 0.10;
				}
			}
			case LIZARDFOLK -> {
				// Cold biome (< 0.15 temp) or Nether: -15% speed
				if (RacePassiveHandler.isLizardfolkColdOrNether(player)) {
					condSpeed = -0.15;
				}
			}
			default -> {}
		}

		syncMod(player, Attributes.MOVEMENT_SPEED, ID_COND_SPEED, condSpeed, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		syncMod(player, Attributes.STEP_HEIGHT, ID_COND_STEP, condStep, AttributeModifier.Operation.ADD_VALUE);
		syncMod(player, Attributes.JUMP_STRENGTH, ID_COND_JUMP, condJump, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
	}

	private static void addMod(Player player, Holder<Attribute> attr, ResourceLocation id, double amount, AttributeModifier.Operation op) {
		AttributeInstance inst = player.getAttribute(attr);
		if (inst != null) {
			inst.addOrReplacePermanentModifier(new AttributeModifier(id, amount, op));
		}
	}

	private static void removeMod(Player player, Holder<Attribute> attr, ResourceLocation id) {
		AttributeInstance inst = player.getAttribute(attr);
		if (inst != null && inst.hasModifier(id)) {
			inst.removeModifier(id);
		}
	}

	private static void syncMod(Player player, Holder<Attribute> attr, ResourceLocation id, double amount, AttributeModifier.Operation op) {
		AttributeInstance inst = player.getAttribute(attr);
		if (inst == null) return;
		if (Math.abs(amount) < 1e-6) {
			if (inst.hasModifier(id)) {
				inst.removeModifier(id);
			}
			return;
		}
		AttributeModifier existing = inst.getModifier(id);
		if (existing != null && Math.abs(existing.amount() - amount) < 1e-6 && existing.operation() == op) {
			return;
		}
		inst.addOrReplacePermanentModifier(new AttributeModifier(id, amount, op));
	}
}


package com.chroniclekeeps.race.client;

import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.PlayerRaceData;
import com.chroniclekeeps.race.RaceType;
import com.chroniclekeeps.weapon.frostdragon.client.WeaponSkillClientRouter;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Client-side controller for:
 *  1. Wing visibility toggle keybind (default: V -> sends C2S ToggleWings payload synced across multiplayer).
 *  2. Immediate per-player wing state reset whenever any local or remote player switches races or disconnects.
 *  3. Subtle, non-intrusive ambient wing particles strictly behind the player's back (never obstructing 1st-person view).
 */
public final class RaceWingsClientHandler {
	private static final Map<UUID, RaceType> LAST_SEEN_RACE = new HashMap<>();
	private static KeyMapping toggleWingsKey;

	private RaceWingsClientHandler() {
	}

	public static void register() {
		toggleWingsKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.chroniclekeeps.toggle_wings",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_V,
			"key.categories.chroniclekeeps"
		));

		ClientTickEvents.END_CLIENT_TICK.register(RaceWingsClientHandler::onClientTick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clearAllClientState());
	}

	public static KeyMapping getToggleWingsKey() {
		return toggleWingsKey;
	}

	public static boolean isToggleWingsKey(KeyMapping mapping) {
		return mapping != null && mapping == toggleWingsKey;
	}

	/** Called immediately when S2C race sync updates the local player's race or wing visibility. */
	public static void resetPlayerState(UUID playerId) {
		if (playerId == null) {
			return;
		}
		RaceWingAnimState.resetPlayer(playerId);
		LAST_SEEN_RACE.remove(playerId);
	}

	/** Clears all cached client wing timers/states on disconnect or world switch. */
	public static void clearAllClientState() {
		RaceWingAnimState.clearAll();
		LAST_SEEN_RACE.clear();
	}

	private static void onClientTick(Minecraft mc) {
		if (mc.player == null || mc.level == null) {
			return;
		}
		if (WeaponSkillClientRouter.isLocalPlayerHoldingManagedWeapon()) {
			while (toggleWingsKey.consumeClick()) {
				// Drain without toggling wings while casting Frost Dragon weapon skills
			}
		} else {
			while (toggleWingsKey.consumeClick()) {
				RaceClientNetworking.sendToggleWings();
			}
		}
		if (mc.isPaused()) {
			return;
		}

		ClientLevel level = mc.level;
		boolean localFirstPerson = mc.options.getCameraType().isFirstPerson();
		long tick = level.getGameTime();

		if ((tick % 100L) == 0L) {
			RaceWingAnimState.pruneInactive(level.players());
			if (LAST_SEEN_RACE.size() > 256) {
				LAST_SEEN_RACE.clear();
			}
		}

		for (Player player : level.players()) {
			UUID uuid = player.getUUID();
			PlayerRaceData data = ModAttachments.getData(player);
			RaceType race = data.race();

			// Detect race transitions immediately for BOTH local and remote players -> wipe stale wing state!
			RaceType previous = LAST_SEEN_RACE.put(uuid, race);
			if (previous != null && previous != race) {
				RaceWingAnimState.resetPlayer(uuid);
				// Skip spawning particles on the transition tick so zero old-race motes linger
				continue;
			}

			if (!player.isAlive() || player.isInvisible() || player.isSpectator()) {
				continue;
			}
			// Keep local player's 1st-person view 100% uncluttered
			if (player == mc.player && localFirstPerson) {
				continue;
			}
			if (!data.wingsVisible() || race == null || !race.hasWings()) {
				continue;
			}
			// Suppress ambient wing particles while submerged or Elytra-gliding
			if (player.isInWater() || player.isFallFlying()) {
				continue;
			}
			spawnSubtleWingParticles(level, player, race, tick);
		}
	}

	private static void spawnSubtleWingParticles(ClientLevel level, Player player, RaceType race, long tick) {
		boolean airborne = !player.onGround() && !player.onClimbable();
		int interval = (race == RaceType.ANGEL) ? (airborne ? 4 : 9) : (airborne ? 5 : 12);
		if (((tick + player.getId()) % interval) != 0) {
			return;
		}

		RandomSource rand = player.getRandom();
		float bodyYawRad = player.yBodyRot * Mth.DEG_TO_RAD;
		double backX = Math.sin(bodyYawRad);
		double backZ = -Math.cos(bodyYawRad);
		double rightX = Math.cos(bodyYawRad);
		double rightZ = Math.sin(bodyYawRad);

		// Spawn strictly behind the wingspan trailing edge so particles never drift across the player's camera
		double side = (rand.nextBoolean() ? 1.0 : -1.0) * (0.45 + rand.nextDouble() * 0.72);
		double distBack = 0.48 + rand.nextDouble() * 0.34;
		double px = player.getX() + backX * distBack + rightX * side;
		double py = player.getY() + player.getBbHeight() * (0.46 + rand.nextDouble() * 0.36);
		double pz = player.getZ() + backZ * distBack + rightZ * side;

		if (race == RaceType.ANGEL) {
			// Gentle holy radiance: mostly delicate END_ROD light motes + occasional soft GLOW sparkle
			var particle = (rand.nextInt(4) == 0) ? ParticleTypes.GLOW : ParticleTypes.END_ROD;
			level.addParticle(
				particle,
				px, py, pz,
				(rand.nextDouble() - 0.5) * 0.012,
				-0.010 + rand.nextDouble() * 0.014,
				(rand.nextDouble() - 0.5) * 0.012
			);
		} else {
			// Subtle volcanic draconic trail: light ASH + rare ember spark when airborne
			var particle = (airborne && rand.nextInt(3) == 0) ? ParticleTypes.SMALL_FLAME : ParticleTypes.ASH;
			level.addParticle(
				particle,
				px, py, pz,
				(rand.nextDouble() - 0.5) * 0.016,
				-0.014 + rand.nextDouble() * 0.016,
				(rand.nextDouble() - 0.5) * 0.016
			);
		}
	}
}

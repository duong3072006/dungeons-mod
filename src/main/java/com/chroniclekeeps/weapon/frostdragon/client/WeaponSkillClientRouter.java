package com.chroniclekeeps.weapon.frostdragon.client;

import com.chroniclekeeps.weapon.claw.dravens_claw.DravensClawItem;
import com.chroniclekeeps.weapon.frostdragon.WeaponSkillC2SPayload;
import com.chroniclekeeps.weapon.frostdragon.blade.FrostDragonBladeItem;
import com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseFrostGreatswordItem;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

/**
 * Unified conflict-free Client Input Router for the Chronicle Keeps weapon suite
 * ({@link FrostDragonBladeItem}, {@link EclipseFrostGreatswordItem} &amp; {@link DravensClawItem}).
 *
 * <ul>
 *   <li>Registers ONLY the shared {@code [R]} Active Skill {@code KeyMapping} under
 *       {@code key.categories.chroniclekeeps.weapons} — paired with {@code KeyMappingConflictMixin} so
 *       {@code Damascus Katana} and every other mod sharing {@code R} still receive it natively when not
 *       holding these 3 weapons.</li>
 *   <li>Polls BOTH {@link KeyMapping#consumeClick()} AND rising-edge hardware state of the bound {@code [R]} key
 *       so shared bindings never swallow weapon skills.</li>
 *   <li>Also registers the unified Katana-style {@link WeaponSkillHudOverlay} anchored left of the Vanilla Hotbar.</li>
 * </ul>
 */
public final class WeaponSkillClientRouter {
	public static final String KEY_CATEGORY = "key.categories.chroniclekeeps.weapons";

	private static final KeyMapping[] EMPTY_KEYS = new KeyMapping[0];

	private static KeyMapping keySkill;
	private static KeyMapping[] managedWeaponKeys = EMPTY_KEYS;

	private static boolean prevDownSkill = false;
	private static boolean prevAttackDown = false;

	private WeaponSkillClientRouter() {}

	public static void register() {
		keySkill = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.chroniclekeeps.weapon.active_skill",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_R,
			KEY_CATEGORY
		));
		managedWeaponKeys = new KeyMapping[] { keySkill };
		// Ensure any already-registered external mod keybind on R (e.g. Damascus Katana) keeps primary MAP ownership
		KeyMapping.resetMapping();

		FrostSlashArcRenderer.register();
		WeaponSkillHudOverlay.register();
		ClientTickEvents.END_CLIENT_TICK.register(WeaponSkillClientRouter::onClientTick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			resetInputState();
			WeaponPoseBlender.clearAll();
			FrostSlashArcRenderer.clear();
		});
	}

	private static void resetInputState() {
		prevDownSkill = false;
		prevAttackDown = false;
	}

	private static void onClientTick(Minecraft mc) {
		if (mc.player == null || mc.level == null || mc.screen != null) {
			drainClicks();
			resetInputState();
			return;
		}

		Item mainItem = mc.player.getMainHandItem().getItem();
		boolean holdingManagedWeapon = (mainItem instanceof FrostDragonBladeItem)
			|| (mainItem instanceof EclipseFrostGreatswordItem)
			|| (mainItem instanceof DravensClawItem);

		long window = mc.getWindow().getWindow();
		boolean downSkill = isBoundKeyDown(window, keySkill);
		boolean attackDown = mc.options.keyAttack.isDown();

		boolean clickSkill = drainClick(keySkill);

		if (holdingManagedWeapon) {
			if (clickSkill || (downSkill && !prevDownSkill)) {
				ClientPlayNetworking.send(new WeaponSkillC2SPayload(WeaponSkillC2SPayload.SKILL_3_V));
			}
			if (attackDown && !prevAttackDown) {
				boolean sneakingOnBlock = mc.player.isShiftKeyDown()
					&& mc.hitResult != null
					&& mc.hitResult.getType() == HitResult.Type.BLOCK;
				if (!sneakingOnBlock) {
					ClientPlayNetworking.send(new WeaponSkillC2SPayload(WeaponSkillC2SPayload.SKILL_LIGHT_COMBO));
				}
			}
		}

		prevDownSkill = downSkill;
		prevAttackDown = attackDown;
	}

	private static void drainClicks() {
		if (keySkill != null) while (keySkill.consumeClick()) {}
	}

	private static boolean drainClick(KeyMapping mapping) {
		if (mapping == null) return false;
		boolean pressed = false;
		while (mapping.consumeClick()) {
			pressed = true;
		}
		return pressed;
	}

	private static boolean isBoundKeyDown(long window, KeyMapping mapping) {
		if (mapping == null) return false;
		InputConstants.Key bound = KeyBindingHelper.getBoundKeyOf(mapping);
		if (bound == null || bound == InputConstants.UNKNOWN) return false;
		if (bound.getType() == InputConstants.Type.KEYSYM) {
			return InputConstants.isKeyDown(window, bound.getValue());
		}
		if (bound.getType() == InputConstants.Type.MOUSE) {
			return GLFW.glfwGetMouseButton(window, bound.getValue()) == GLFW.GLFW_PRESS;
		}
		return false;
	}

	public static KeyMapping[] getManagedWeaponKeys() {
		return managedWeaponKeys;
	}

	public static boolean isManagedWeaponKey(KeyMapping mapping) {
		return mapping != null && mapping == keySkill;
	}

	public static boolean isLocalPlayerHoldingManagedWeapon() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null || mc.level == null || mc.screen != null) {
			return false;
		}
		Item mainItem = mc.player.getMainHandItem().getItem();
		return (mainItem instanceof FrostDragonBladeItem)
			|| (mainItem instanceof EclipseFrostGreatswordItem)
			|| (mainItem instanceof DravensClawItem);
	}

	public static boolean matchesManagedWeaponKey(InputConstants.Key key) {
		if (key == null || key == InputConstants.UNKNOWN) return false;
		return keySkill != null && key.equals(KeyBindingHelper.getBoundKeyOf(keySkill));
	}

	public static String getUltimateKeyBadge() {
		if (keySkill == null) {
			return "R";
		}
		String raw = keySkill.getTranslatedKeyMessage().getString().toUpperCase();
		return raw.length() > 3 ? raw.substring(0, 3) : raw;
	}
}

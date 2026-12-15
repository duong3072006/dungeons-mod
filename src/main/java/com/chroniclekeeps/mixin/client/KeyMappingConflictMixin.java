package com.chroniclekeeps.mixin.client;

import com.chroniclekeeps.race.client.RaceWingsClientHandler;
import com.chroniclekeeps.weapon.frostdragon.client.WeaponSkillClientRouter;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Multi-mod keybinding conflict resolver for Chronicle Keeps client keys ({@code R / G / V} weapon skills
 * and {@code V} wings toggle):
 *
 * <ul>
 *   <li><b>Never hijacks {@code KeyMapping.MAP}:</b> In {@link KeyMapping#resetMapping()}, yields primary
 *       {@code MAP} ownership back to any third-party mod or Vanilla keybinding sharing the same key
 *       (e.g. {@code GLFW_KEY_R} from another weapon mod), and yields {@code keySkillV} back to
 *       {@code toggle_wings}.</li>
 *   <li><b>Context-aware routing:</b> When holding a Frost Dragon weapon, intercepts {@code R / G / V}
 *       for Chronicle Keeps weapon skills only (preventing accidental wing toggles or third-party global binds).
 *       When holding ANY other mod's weapon or item, lets third-party mods receive {@code click()} and
 *       {@code set(key, held)} 100% natively!</li>
 *   <li><b>Zero stuck keys:</b> Always forwards key-up ({@code held == false}) to all bindings sharing the key.</li>
 * </ul>
 */
@Mixin(KeyMapping.class)
public abstract class KeyMappingConflictMixin {
	@Shadow @Final private static Map<String, KeyMapping> ALL;
	@Shadow @Final private static Map<InputConstants.Key, KeyMapping> MAP;
	@Shadow private InputConstants.Key key;
	@Shadow private int clickCount;

	@Inject(method = "resetMapping", at = @At("TAIL"))
	private static void chroniclekeeps$yieldSharedKeysInMap(CallbackInfo ci) {
		// Pass 1: Yield MAP ownership from Chronicle Keeps contextual weapon keys (R/G/V)
		// to any external mod / Vanilla keybinding first, or toggle_wings as second choice.
		for (KeyMapping weaponKey : WeaponSkillClientRouter.getManagedWeaponKeys()) {
			if (weaponKey == null) continue;
			InputConstants.Key boundKey = chroniclekeeps$boundKeyOf(weaponKey);
			if (boundKey == null || boundKey == InputConstants.UNKNOWN) continue;
			if (MAP.get(boundKey) != weaponKey) continue;

			KeyMapping preferred = chroniclekeeps$findNonChronicleKeepsBinding(boundKey);
			if (preferred == null) {
				KeyMapping wings = RaceWingsClientHandler.getToggleWingsKey();
				if (wings != null && boundKey.equals(chroniclekeeps$boundKeyOf(wings))) {
					preferred = wings;
				}
			}
			if (preferred != null) {
				MAP.put(boundKey, preferred);
			}
		}

		// Pass 2: If toggle_wings shares a key with an external mod / Vanilla binding,
		// yield primary MAP slot to the external mod (toggle_wings still receives forwarded events below).
		KeyMapping wingsKey = RaceWingsClientHandler.getToggleWingsKey();
		if (wingsKey != null) {
			InputConstants.Key wingsBound = chroniclekeeps$boundKeyOf(wingsKey);
			if (wingsBound != null && wingsBound != InputConstants.UNKNOWN && MAP.get(wingsBound) == wingsKey) {
				KeyMapping external = chroniclekeeps$findNonChronicleKeepsBinding(wingsBound);
				if (external != null) {
					MAP.put(wingsBound, external);
				}
			}
		}
	}

	@Inject(method = "click", at = @At("HEAD"), cancellable = true)
	private static void chroniclekeeps$routeWeaponSkillClickHead(InputConstants.Key key, CallbackInfo ci) {
		if (key == null || key == InputConstants.UNKNOWN) return;
		if (WeaponSkillClientRouter.isLocalPlayerHoldingManagedWeapon()
			&& WeaponSkillClientRouter.matchesManagedWeaponKey(key)) {
			for (KeyMapping weaponKey : WeaponSkillClientRouter.getManagedWeaponKeys()) {
				if (weaponKey != null && key.equals(chroniclekeeps$boundKeyOf(weaponKey))) {
					((KeyMappingConflictMixin) (Object) weaponKey).clickCount++;
				}
			}
			ci.cancel();
		}
	}

	@Inject(method = "click", at = @At("TAIL"))
	private static void chroniclekeeps$forwardSharedClicksTail(InputConstants.Key key, CallbackInfo ci) {
		if (key == null || key == InputConstants.UNKNOWN) return;
		if (!chroniclekeeps$isSharedWithChronicleKeepsKey(key)) return;

		KeyMapping primary = MAP.get(key);
		for (KeyMapping candidate : ALL.values()) {
			if (candidate == primary || WeaponSkillClientRouter.isManagedWeaponKey(candidate)) continue;
			if (key.equals(chroniclekeeps$boundKeyOf(candidate))) {
				((KeyMappingConflictMixin) (Object) candidate).clickCount++;
			}
		}
	}

	@Inject(method = "set", at = @At("HEAD"), cancellable = true)
	private static void chroniclekeeps$routeWeaponSkillSetHead(InputConstants.Key key, boolean held, CallbackInfo ci) {
		if (!held || key == null || key == InputConstants.UNKNOWN) return;
		if (WeaponSkillClientRouter.isLocalPlayerHoldingManagedWeapon()
			&& WeaponSkillClientRouter.matchesManagedWeaponKey(key)) {
			for (KeyMapping weaponKey : WeaponSkillClientRouter.getManagedWeaponKeys()) {
				if (weaponKey != null && key.equals(chroniclekeeps$boundKeyOf(weaponKey))) {
					weaponKey.setDown(true);
				}
			}
			ci.cancel();
		}
	}

	@Inject(method = "set", at = @At("TAIL"))
	private static void chroniclekeeps$forwardSharedSetTail(InputConstants.Key key, boolean held, CallbackInfo ci) {
		if (key == null || key == InputConstants.UNKNOWN) return;
		if (!chroniclekeeps$isSharedWithChronicleKeepsKey(key)) return;

		KeyMapping primary = MAP.get(key);
		for (KeyMapping candidate : ALL.values()) {
			if (candidate == primary) continue;
			if (!key.equals(chroniclekeeps$boundKeyOf(candidate))) continue;
			if (!held) {
				// Always release every shared key so hotbar swaps can never leave any mod key stuck down
				candidate.setDown(false);
			} else if (!WeaponSkillClientRouter.isManagedWeaponKey(candidate)) {
				candidate.setDown(true);
			}
		}
	}

	@Unique
	private static InputConstants.Key chroniclekeeps$boundKeyOf(KeyMapping mapping) {
		return ((KeyMappingConflictMixin) (Object) mapping).key;
	}

	@Unique
	private static boolean chroniclekeeps$isChronicleKeepsKey(KeyMapping mapping) {
		return WeaponSkillClientRouter.isManagedWeaponKey(mapping)
			|| RaceWingsClientHandler.isToggleWingsKey(mapping);
	}

	@Unique
	private static boolean chroniclekeeps$isSharedWithChronicleKeepsKey(InputConstants.Key key) {
		for (KeyMapping weaponKey : WeaponSkillClientRouter.getManagedWeaponKeys()) {
			if (weaponKey != null && key.equals(chroniclekeeps$boundKeyOf(weaponKey))) {
				return true;
			}
		}
		KeyMapping wings = RaceWingsClientHandler.getToggleWingsKey();
		return wings != null && key.equals(chroniclekeeps$boundKeyOf(wings));
	}

	@Unique
	private static KeyMapping chroniclekeeps$findNonChronicleKeepsBinding(InputConstants.Key boundKey) {
		for (KeyMapping candidate : ALL.values()) {
			if (chroniclekeeps$isChronicleKeepsKey(candidate)) continue;
			if (boundKey.equals(chroniclekeeps$boundKeyOf(candidate))) {
				return candidate;
			}
		}
		return null;
	}
}

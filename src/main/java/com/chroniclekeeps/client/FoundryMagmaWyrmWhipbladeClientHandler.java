package com.chroniclekeeps.client;

import com.chroniclekeeps.item.FoundryMagmaWyrmWhipbladeItem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;

/**
 * Client-only air-swing watcher for {@link FoundryMagmaWyrmWhipbladeItem}.
 *
 * <p>Detects {@code player.swinging && player.swingTime == 1} so segmented whipblade extension reacts
 * with zero-tick latency across F1 and F5 on both air-swings and entity hits, working seamlessly with
 * server-side {@code SingletonGeoAnimatable} synchronization.</p>
 */
public final class FoundryMagmaWyrmWhipbladeClientHandler {
	private static boolean registered = false;

	private FoundryMagmaWyrmWhipbladeClientHandler() {
	}

	public static void register() {
		if (registered) {
			return;
		}
		registered = true;
		ClientTickEvents.END_CLIENT_TICK.register(FoundryMagmaWyrmWhipbladeClientHandler::onEndClientTick);
	}

	private static void onEndClientTick(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || !player.swinging || player.swingTime != 1) {
			return;
		}
		InteractionHand swingHand = player.swingingArm != null ? player.swingingArm : InteractionHand.MAIN_HAND;
		ItemStack stack = player.getItemInHand(swingHand);
		if (!(stack.getItem() instanceof FoundryMagmaWyrmWhipbladeItem whipblade)) {
			return;
		}
		// Never cut off a fresh right-click whip_cast animation
		if (player.getCooldowns().getCooldownPercent(whipblade, 0.0f) > 0.96f) {
			return;
		}

		long instanceId = GeoItem.getId(stack);
		AnimatableManager<?> manager = whipblade.getAnimatableInstanceCache().getManagerForId(instanceId);
		if (manager == null) {
			return;
		}
		AnimationController<?> actionCtrl = manager.getAnimationControllers().get(FoundryMagmaWyrmWhipbladeItem.CTRL_ACTION);
		if (actionCtrl != null && !actionCtrl.isPlayingTriggeredAnimation()) {
			whipblade.stopTriggeredAnim(player, instanceId, FoundryMagmaWyrmWhipbladeItem.CTRL_ACTION, null);
			whipblade.triggerAnim(player, instanceId, FoundryMagmaWyrmWhipbladeItem.CTRL_ACTION, FoundryMagmaWyrmWhipbladeItem.TRIGGER_SWING);
		}
	}
}


package com.chroniclekeeps.client;

import com.chroniclekeeps.item.InfernalCentaurTridentItem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;

/**
 * Client-only air-swing watcher for {@link InfernalCentaurTridentItem}.
 *
 * <p>Detects {@code player.swinging && player.swingTime == 1} so war-trident thrust/sweep animations
 * fire smoothly with zero latency in both F1 and F5 on air-thrusts and melee hits alike.</p>
 */
public final class InfernalCentaurTridentClientHandler {
	private static boolean registered = false;

	private InfernalCentaurTridentClientHandler() {
	}

	public static void register() {
		if (registered) {
			return;
		}
		registered = true;
		ClientTickEvents.END_CLIENT_TICK.register(InfernalCentaurTridentClientHandler::onEndClientTick);
	}

	private static void onEndClientTick(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || !player.swinging || player.swingTime != 1) {
			return;
		}
		InteractionHand swingHand = player.swingingArm != null ? player.swingingArm : InteractionHand.MAIN_HAND;
		ItemStack stack = player.getItemInHand(swingHand);
		if (!(stack.getItem() instanceof InfernalCentaurTridentItem trident)) {
			return;
		}
		// Never cut off a fresh right-click throw_cast animation
		if (player.getCooldowns().getCooldownPercent(trident, 0.0f) > 0.96f) {
			return;
		}

		long instanceId = GeoItem.getId(stack);
		AnimatableManager<?> manager = trident.getAnimatableInstanceCache().getManagerForId(instanceId);
		if (manager == null) {
			return;
		}
		AnimationController<?> actionCtrl = manager.getAnimationControllers().get(InfernalCentaurTridentItem.CTRL_ACTION);
		if (actionCtrl != null && !actionCtrl.isPlayingTriggeredAnimation()) {
			trident.stopTriggeredAnim(player, instanceId, InfernalCentaurTridentItem.CTRL_ACTION, null);
			trident.triggerAnim(player, instanceId, InfernalCentaurTridentItem.CTRL_ACTION, InfernalCentaurTridentItem.TRIGGER_SWING);
		}
	}
}


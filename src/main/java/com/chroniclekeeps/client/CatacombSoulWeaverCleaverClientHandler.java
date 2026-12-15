package com.chroniclekeeps.client;

import com.chroniclekeeps.item.CatacombSoulWeaverCleaverItem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;

/**
 * Client-only swing watcher for {@link CatacombSoulWeaverCleaverItem}.
 *
 * <p>Monitors {@code player.swinging && player.swingTime == 1} (Mojmap equivalent of
 * {@code handSwinging && handSwingTicks == 1}) so both air-swings ("chém gió") and melee hits respond
 * instantaneously with zero-tick latency across F1 and F5, working hand-in-hand with the server-side
 * {@code SingletonGeoAnimatable} synchronization.</p>
 */
public final class CatacombSoulWeaverCleaverClientHandler {
	private static boolean registered = false;

	private CatacombSoulWeaverCleaverClientHandler() {
	}

	public static void register() {
		if (registered) {
			return;
		}
		registered = true;
		ClientTickEvents.END_CLIENT_TICK.register(CatacombSoulWeaverCleaverClientHandler::onEndClientTick);
	}

	private static void onEndClientTick(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || !player.swinging || player.swingTime != 1) {
			return;
		}
		InteractionHand swingHand = player.swingingArm != null ? player.swingingArm : InteractionHand.MAIN_HAND;
		ItemStack stack = player.getItemInHand(swingHand);
		if (!(stack.getItem() instanceof CatacombSoulWeaverCleaverItem cleaver)) {
			return;
		}
		// Avoid cutting off a right-click skill_cast that just triggered cooldown
		if (player.getCooldowns().getCooldownPercent(cleaver, 0.0f) > 0.96f) {
			return;
		}

		long instanceId = GeoItem.getId(stack);
		AnimatableManager<?> manager = cleaver.getAnimatableInstanceCache().getManagerForId(instanceId);
		if (manager == null) {
			return;
		}
		AnimationController<?> actionCtrl = manager.getAnimationControllers().get(CatacombSoulWeaverCleaverItem.CTRL_ACTION);
		if (actionCtrl != null && !actionCtrl.isPlayingTriggeredAnimation()) {
			cleaver.stopTriggeredAnim(player, instanceId, CatacombSoulWeaverCleaverItem.CTRL_ACTION, null);
			cleaver.triggerAnim(player, instanceId, CatacombSoulWeaverCleaverItem.CTRL_ACTION, CatacombSoulWeaverCleaverItem.TRIGGER_SWING);
		}
	}
}


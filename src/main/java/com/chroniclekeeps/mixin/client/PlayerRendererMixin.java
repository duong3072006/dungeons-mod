package com.chroniclekeeps.mixin.client;

import com.chroniclekeeps.client.KusarigamaDualWieldClient;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Client-only Third-Person Player ArmPose Mixin:
 * elevates the player's empty offhand arm natively to {@link HumanoidModel.ArmPose#ITEM} whenever
 * virtual Dual-Wield Kusarigama mode is active, so the left arm bends forward cleanly holding the
 * second kusarigama across standing, walking, sprinting, sneaking, and riding!
 */
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {
	@Inject(
		method = "getArmPose(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/client/model/HumanoidModel$ArmPose;",
		at = @At("HEAD"),
		cancellable = true
	)
	private static void chroniclekeeps$dualKusarigamaOffhandArmPose(
		AbstractClientPlayer player,
		InteractionHand hand,
		CallbackInfoReturnable<HumanoidModel.ArmPose> cir
	) {
		if (hand == InteractionHand.OFF_HAND && KusarigamaDualWieldClient.shouldRenderVirtualOffhand(player)) {
			cir.setReturnValue(HumanoidModel.ArmPose.ITEM);
		}
	}
}


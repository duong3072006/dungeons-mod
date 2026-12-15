package com.chroniclekeeps.mixin.client;

import com.chroniclekeeps.weapon.claw.dravens_claw.client.DravensClawPoseController;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Isolated Whole-Body {@code 360°} PoseStack Spin Mixin for <b>Móng Vuốt Draven</b> ({@code dravens_claw}):
 * rotates the entire player rig cleanly during Combo 5 and Skill {@code [V]} Beat 3 with ZERO torso detachment!
 */
@Mixin(PlayerRenderer.class)
public abstract class DravensClawPlayerRendererMixin {
	@Inject(
		method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
		at = @At("TAIL")
	)
	private void chroniclekeeps$applyDravensClawWholeBodySpin(
		AbstractClientPlayer player,
		PoseStack poseStack,
		float bob,
		float yBodyRot,
		float partialTick,
		float scale,
		CallbackInfo ci
	) {
		if (player.isFallFlying() || player.isSwimming() || player.isAutoSpinAttack()) {
			return;
		}
		if (DravensClawPoseController.isWieldingClaw(player)) {
			float spinDeg = DravensClawPoseController.getWholeBodySpinDeg(player, partialTick);
			if (Math.abs(spinDeg) > 0.01f) {
				poseStack.mulPose(Axis.YP.rotationDegrees(spinDeg));
			}
		}
	}
}

package com.chroniclekeeps.mixin.client;

import com.chroniclekeeps.weapon.frostdragon.blade.client.FrostDragonBladePoseController;
import com.chroniclekeeps.weapon.frostdragon.greatsword.client.EclipseGreatswordPoseController;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Isolated Whole-Body {@code 360°} Spin Mixin for {@code eclipse_frost_greatsword} &amp;
 * {@code frost_dragon_blade} (Katana-style {@code PoseStack} spin architecture):
 *
 * <p>Rotates the entire rendered player matrix ({@code head + body + jacket + arms + legs + pants + held weapon})
 * as a single rigid unit during whirlwind/spin attacks (Greatsword Combo 3, Single Blade Combo 5 &amp;
 * Single Blade Skill {@code [V]} Beat 3), guaranteeing ZERO torso-from-hip detachment or backwards spine twist.
 */
@Mixin(PlayerRenderer.class)
public abstract class FrostWeaponPlayerRendererMixin {
	@Inject(
		method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
		at = @At("TAIL")
	)
	private void chroniclekeeps$applyFrostWeaponWholeBodySpin(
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
		float wholeBodySpinDeg = 0.0f;
		if (EclipseGreatswordPoseController.isWieldingGreatsword(player)) {
			wholeBodySpinDeg = EclipseGreatswordPoseController.getWholeBodySpinDeg(player, partialTick);
		} else if (FrostDragonBladePoseController.isWieldingBlade(player)) {
			wholeBodySpinDeg = FrostDragonBladePoseController.getWholeBodySpinDeg(player, partialTick);
		}
		if (Math.abs(wholeBodySpinDeg) > 0.01f) {
			poseStack.mulPose(Axis.YP.rotationDegrees(wholeBodySpinDeg));
		}
	}
}

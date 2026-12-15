package com.chroniclekeeps.mixin.client;

import com.chroniclekeeps.weapon.frostdragon.blade.FrostDragonBladeItem;
import com.chroniclekeeps.weapon.frostdragon.blade.client.FrostDragonBladePoseController;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Isolated First-Person Renderer Mixin for {@link FrostDragonBladeItem}.
 */
@Mixin(ItemInHandRenderer.class)
public abstract class FrostBladeFirstPersonMixin {
	@Shadow private float mainHandHeight;
	@Shadow private float oMainHandHeight;

	@Inject(
		method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void chroniclekeeps$renderFirstPersonFrostBlade(
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource.BufferSource bufferSource,
		LocalPlayer player,
		int combinedLight,
		CallbackInfo ci
	) {
		if (player == null || player.isScoping() || player.isInvisible()) {
			return;
		}
		ItemStack mainStack = player.getMainHandItem();
		if (!(mainStack.getItem() instanceof FrostDragonBladeItem)) {
			return;
		}

		float xBob = Mth.lerp(partialTick, player.xBobO, player.xBob);
		float yBob = Mth.lerp(partialTick, player.yBobO, player.yBob);
		poseStack.mulPose(Axis.XP.rotationDegrees((player.getViewXRot(partialTick) - xBob) * 0.1f));
		poseStack.mulPose(Axis.YP.rotationDegrees((player.getViewYRot(partialTick) - yBob) * 0.1f));

		float equipOff = 1.0f - Mth.lerp(partialTick, this.oMainHandHeight, this.mainHandHeight);
		FrostDragonBladePoseController.renderFirstPersonBlade(
			player, mainStack, partialTick, equipOff, poseStack, bufferSource, combinedLight
		);

		bufferSource.endBatch();
		ci.cancel();
	}
}

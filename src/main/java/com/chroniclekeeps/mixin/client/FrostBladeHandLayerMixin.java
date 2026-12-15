package com.chroniclekeeps.mixin.client;

import com.chroniclekeeps.weapon.frostdragon.blade.FrostDragonBladeItem;
import com.chroniclekeeps.weapon.frostdragon.blade.client.FrostDragonBladePoseController;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Isolated Third-Person Hand Attachment Mixin for {@link FrostDragonBladeItem}.
 */
@Mixin(ItemInHandLayer.class)
public abstract class FrostBladeHandLayerMixin {
	@Inject(
		method = "renderArmWithItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void chroniclekeeps$renderAlignedFrostDragonBlade(
		LivingEntity livingEntity,
		ItemStack itemStack,
		ItemDisplayContext displayContext,
		HumanoidArm arm,
		PoseStack poseStack,
		MultiBufferSource buffer,
		int packedLight,
		CallbackInfo ci
	) {
		if (!(livingEntity instanceof Player) || !(itemStack.getItem() instanceof FrostDragonBladeItem)) {
			return;
		}
		Object parentModel = ((RenderLayer<?, ?>) (Object) this).getParentModel();
		if (parentModel instanceof HumanoidModel<?> humanoidModel) {
			FrostDragonBladePoseController.renderThirdPersonBlade(
				humanoidModel, livingEntity, itemStack, arm, poseStack, buffer, packedLight
			);
			ci.cancel();
		}
	}
}

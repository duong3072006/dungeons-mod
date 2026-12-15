package com.chroniclekeeps.mixin.client;

import com.chroniclekeeps.client.KusarigamaDualWieldClient;
import com.chroniclekeeps.item.SentinelGauntletsItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Third-Person Hand-Item Layer Mixin:
 * <ul>
 *   <li>Suppresses vanilla floating rendering of {@link SentinelGauntletsItem} on Players (rendered coaxially
 *       by {@link com.chroniclekeeps.client.renderer.SentinelGauntletsFeatureRenderer}).</li>
 *   <li>Injects strictly BEFORE {@code PoseStack#popPose()} inside {@link ItemInHandLayer#render} so the
 *       virtual offhand Kusarigama inherits 100% of player/sneak/scale transforms cleanly without double-drawing
 *       over shields, blocks, or a real second Kusarigama.</li>
 * </ul>
 */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {
	@Shadow
	protected abstract void renderArmWithItem(
		LivingEntity livingEntity,
		ItemStack itemStack,
		ItemDisplayContext displayContext,
		HumanoidArm arm,
		PoseStack poseStack,
		MultiBufferSource buffer,
		int packedLight
	);

	@Inject(
		method = "renderArmWithItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void chroniclekeeps$skipVanillaPlayerGauntletRender(
		LivingEntity livingEntity,
		ItemStack itemStack,
		ItemDisplayContext displayContext,
		HumanoidArm arm,
		PoseStack poseStack,
		MultiBufferSource buffer,
		int packedLight,
		CallbackInfo ci
	) {
		if (livingEntity instanceof Player && itemStack.getItem() instanceof SentinelGauntletsItem) {
			ci.cancel();
		}
	}

	@Inject(
		method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
		at = @At(
			value = "INVOKE",
			target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"
		)
	)
	private void chroniclekeeps$renderVirtualDualKusarigamaOffhand(
		PoseStack poseStack,
		MultiBufferSource buffer,
		int packedLight,
		LivingEntity livingEntity,
		float limbSwing,
		float limbSwingAmount,
		float partialTicks,
		float ageInTicks,
		float netHeadYaw,
		float headPitch,
		CallbackInfo ci
	) {
		if (!livingEntity.isInvisible() && KusarigamaDualWieldClient.shouldRenderVirtualOffhand(livingEntity)) {
			HumanoidArm offArm = livingEntity.getMainArm().getOpposite();
			ItemDisplayContext offMode = (offArm == HumanoidArm.LEFT)
				? ItemDisplayContext.THIRD_PERSON_LEFT_HAND
				: ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
			this.renderArmWithItem(
				livingEntity,
				livingEntity.getMainHandItem(),
				offMode,
				offArm,
				poseStack,
				buffer,
				packedLight
			);
		}
	}
}

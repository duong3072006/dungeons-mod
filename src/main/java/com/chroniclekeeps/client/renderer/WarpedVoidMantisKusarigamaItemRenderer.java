package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.WarpedVoidMantisKusarigamaItemGeoModel;
import com.chroniclekeeps.item.WarpedVoidMantisKusarigamaItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Client-only GeckoLib 4 Item Renderer for {@link WarpedVoidMantisKusarigamaItem} with an explicit
 * fullbright {@link RenderType#eyes} glowmask pass ({@link LightTexture#FULL_BRIGHT}) illuminating ONLY
 * the cold warped-cyan cutting edge, inner mantis serrations, rear barb edge, 4-sided Void-Purple collar gems,
 * and Void-Purple flail crystal core (all obsidian iron, chains, warped chitin, and bronze remain {@code alpha=0}).
 */
public class WarpedVoidMantisKusarigamaItemRenderer extends GeoItemRenderer<WarpedVoidMantisKusarigamaItem> {
	private static WarpedVoidMantisKusarigamaItemRenderer sharedInstance;
	private final WarpedVoidMantisKusarigamaItemGeoModel kusarigamaModel;

	public WarpedVoidMantisKusarigamaItemRenderer() {
		this(new WarpedVoidMantisKusarigamaItemGeoModel());
	}

	private WarpedVoidMantisKusarigamaItemRenderer(WarpedVoidMantisKusarigamaItemGeoModel model) {
		super(model);
		this.kusarigamaModel = model;
		this.addRenderLayer(new GeoRenderLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				WarpedVoidMantisKusarigamaItem animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				RenderType eyesType = RenderType.eyes(WarpedVoidMantisKusarigamaItemGeoModel.EMISSIVE_TEXTURE);
				this.getRenderer().reRender(
					bakedModel,
					poseStack,
					bufferSource,
					animatable,
					eyesType,
					bufferSource.getBuffer(eyesType),
					partialTick,
					LightTexture.FULL_BRIGHT,
					OverlayTexture.NO_OVERLAY,
					0xFFFFFFFF
				);
			}
		});
	}

	public static WarpedVoidMantisKusarigamaItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new WarpedVoidMantisKusarigamaItemRenderer();
		}
		return sharedInstance;
	}

	@Override
	public void renderByItem(
		ItemStack stack,
		ItemDisplayContext displayContext,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight,
		int packedOverlay
	) {
		boolean staticIcon = displayContext == ItemDisplayContext.GUI
			|| displayContext == ItemDisplayContext.FIXED;
		boolean launched = !staticIcon && WarpedVoidMantisKusarigamaItem.isChainLaunched(stack);
		float[] savedPose = staticIcon ? this.kusarigamaModel.captureAnimatedPose() : null;
		this.kusarigamaModel.setActiveRenderState(displayContext, launched);
		try {
			super.renderByItem(stack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
		} finally {
			if (staticIcon && savedPose != null) {
				this.kusarigamaModel.restoreAnimatedPose(savedPose);
			}
		}
	}

	@Override
	public RenderType getRenderType(
		WarpedVoidMantisKusarigamaItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


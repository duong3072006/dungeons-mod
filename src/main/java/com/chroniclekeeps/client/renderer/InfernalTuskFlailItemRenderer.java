package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.InfernalTuskFlailItemGeoModel;
import com.chroniclekeeps.item.InfernalTuskFlailItem;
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
 * Client-only GeckoLib 4 Item Renderer for {@link InfernalTuskFlailItem} with an explicit fullbright
 * {@link RenderType#eyes} glowmask pass ({@link LightTexture#FULL_BRIGHT}) illuminating ONLY the molten
 * volcanic lava fissures on the flail sphere and the glowing red-orange heat seams along the forged chain.
 */
public class InfernalTuskFlailItemRenderer extends GeoItemRenderer<InfernalTuskFlailItem> {
	private static InfernalTuskFlailItemRenderer sharedInstance;
	private final InfernalTuskFlailItemGeoModel flailModel;

	public InfernalTuskFlailItemRenderer() {
		this(new InfernalTuskFlailItemGeoModel());
	}

	private InfernalTuskFlailItemRenderer(InfernalTuskFlailItemGeoModel model) {
		super(model);
		this.flailModel = model;
		this.addRenderLayer(new GeoRenderLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				InfernalTuskFlailItem animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				RenderType eyesType = RenderType.eyes(InfernalTuskFlailItemGeoModel.EMISSIVE_TEXTURE);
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

	public static InfernalTuskFlailItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new InfernalTuskFlailItemRenderer();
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
		float[] savedPose = staticIcon ? this.flailModel.captureAnimatedPose() : null;
		this.flailModel.setActiveRenderState(displayContext, InfernalTuskFlailItem.isMeteorLaunched(stack));
		try {
			super.renderByItem(stack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
		} finally {
			if (staticIcon && savedPose != null) {
				this.flailModel.restoreAnimatedPose(savedPose);
			}
		}
	}

	@Override
	public RenderType getRenderType(
		InfernalTuskFlailItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


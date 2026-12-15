package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.CloudspireWindWingGreatbowGeoModel;
import com.chroniclekeeps.item.CloudspireWindWingGreatbowItem;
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
 * GeckoLib 4 Item Renderer for {@link CloudspireWindWingGreatbowItem} with explicit fullbright
 * {@link RenderType#eyes} emissive pass ({@link LightTexture#FULL_BRIGHT}) and pure Vanilla
 * {@code UseAnim.BOW} first-person aiming (zero stale draw-compensation offsets; seamless Idle -> Full-Draw
 * framing matching Vanilla Bow 1:1 with live V-pulled bowstring and arrow pullback).
 */
public class CloudspireWindWingGreatbowItemRenderer extends GeoItemRenderer<CloudspireWindWingGreatbowItem> {
	private static CloudspireWindWingGreatbowItemRenderer sharedInstance;
	private final CloudspireWindWingGreatbowGeoModel bowModel;

	public CloudspireWindWingGreatbowItemRenderer() {
		this(new CloudspireWindWingGreatbowGeoModel());
	}

	private CloudspireWindWingGreatbowItemRenderer(CloudspireWindWingGreatbowGeoModel model) {
		super(model);
		this.bowModel = model;
		// Explicit fullbright eyes render layer so bowstring, dragon eyes, forehead gem, spine spikes,
		// and wingtip spires blaze vividly even at pitch-black midnight (LightTexture.FULL_BRIGHT = 15728880!)
		this.addRenderLayer(new GeoRenderLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				CloudspireWindWingGreatbowItem animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				RenderType eyesType = RenderType.eyes(CloudspireWindWingGreatbowGeoModel.EMISSIVE_TEXTURE);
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

	public static CloudspireWindWingGreatbowItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new CloudspireWindWingGreatbowItemRenderer();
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
		this.bowModel.setActiveDisplayContext(displayContext);
		super.renderByItem(stack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
	}

	@Override
	public RenderType getRenderType(
		CloudspireWindWingGreatbowItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


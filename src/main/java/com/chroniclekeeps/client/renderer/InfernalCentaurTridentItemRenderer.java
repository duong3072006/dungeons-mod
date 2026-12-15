package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.InfernalCentaurTridentItemGeoModel;
import com.chroniclekeeps.item.InfernalCentaurTridentItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Client-only GeckoLib 4 Item Renderer for {@link InfernalCentaurTridentItem} with an explicit fullbright
 * {@link RenderType#eyes} glowmask pass ({@link LightTexture#FULL_BRIGHT}) illuminating ONLY the molten
 * cutting edges, central spearhead fissure, furnace core, and 4 pommel sockets (all blackstone, antique
 * Piglin gold, crimson leather, and war banners remain {@code alpha = 0}).
 */
public class InfernalCentaurTridentItemRenderer extends GeoItemRenderer<InfernalCentaurTridentItem> {
	private static InfernalCentaurTridentItemRenderer sharedInstance;

	public InfernalCentaurTridentItemRenderer() {
		super(new InfernalCentaurTridentItemGeoModel());
		this.addRenderLayer(new GeoRenderLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				InfernalCentaurTridentItem animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				RenderType eyesType = RenderType.eyes(InfernalCentaurTridentItemGeoModel.EMISSIVE_TEXTURE);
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

	public static InfernalCentaurTridentItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new InfernalCentaurTridentItemRenderer();
		}
		return sharedInstance;
	}

	@Override
	public RenderType getRenderType(
		InfernalCentaurTridentItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.CryptMawSoulHoundGeoModel;
import com.chroniclekeeps.entity.CryptMawSoulHoundEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Client-only GeckoLib 4 Renderer for Hắc Khuyển Hồn Hỏa ({@code chroniclekeeps:crypt_maw_soul_hound})
 * with an explicit fullbright {@link RenderType#eyes} glowmask pass ({@link LightTexture#FULL_BRIGHT})
 * so the eyes, ribcage Soulfire heart, flank/ankle runes, and tail crystal spear blaze vividly even at midnight.
 */
public class CryptMawSoulHoundRenderer extends GeoEntityRenderer<CryptMawSoulHoundEntity> {
	public CryptMawSoulHoundRenderer(EntityRendererProvider.Context context) {
		super(context, new CryptMawSoulHoundGeoModel());
		this.shadowRadius = 0.55f;
		this.addRenderLayer(new GeoRenderLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				CryptMawSoulHoundEntity animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				RenderType eyesType = RenderType.eyes(CryptMawSoulHoundGeoModel.EMISSIVE_TEXTURE);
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

	@Override
	public RenderType getRenderType(
		CryptMawSoulHoundEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.CatacombSoulWeaverCageModel;
import com.chroniclekeeps.entity.CatacombSoulWeaverCageEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Client-only GeckoLib 4 Renderer for {@link CatacombSoulWeaverCageEntity} with an explicit fullbright
 * {@link RenderType#eyes} glowmask pass ({@link LightTexture#FULL_BRIGHT}) illuminating ONLY the woven
 * soul-silk web strands, etched leg runes, and floating {@code soul_apex} crystal lantern.
 */
public class CatacombSoulWeaverCageRenderer extends GeoEntityRenderer<CatacombSoulWeaverCageEntity> {
	public CatacombSoulWeaverCageRenderer(EntityRendererProvider.Context context) {
		super(context, new CatacombSoulWeaverCageModel());
		this.shadowRadius = 0.0f;
		this.addRenderLayer(new GeoRenderLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				CatacombSoulWeaverCageEntity animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				RenderType eyesType = RenderType.eyes(CatacombSoulWeaverCageModel.EMISSIVE_TEXTURE);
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
	public boolean shouldRender(CatacombSoulWeaverCageEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public RenderType getRenderType(
		CatacombSoulWeaverCageEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected void applyRotations(
		CatacombSoulWeaverCageEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		poseStack.mulPose(Axis.YP.rotationDegrees(-animatable.getYRot()));
		float s = animatable.getCageScale();
		poseStack.scale(s, s, s);
	}
}


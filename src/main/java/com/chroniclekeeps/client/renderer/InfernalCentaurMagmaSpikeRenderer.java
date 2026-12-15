package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.InfernalCentaurMagmaSpikeGeoModel;
import com.chroniclekeeps.entity.InfernalCentaurMagmaSpikeEntity;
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
 * Client-only 3D GeckoLib Renderer for {@link InfernalCentaurMagmaSpikeEntity} with an explicit fullbright
 * {@link RenderType#eyes} glowmask pass ({@link LightTexture#FULL_BRIGHT}) illuminating ONLY the jagged
 * molten lava veins &amp; glowing needle tips on the erupting volcanic blackstone cluster.
 */
public class InfernalCentaurMagmaSpikeRenderer extends GeoEntityRenderer<InfernalCentaurMagmaSpikeEntity> {
	public InfernalCentaurMagmaSpikeRenderer(EntityRendererProvider.Context context) {
		super(context, new InfernalCentaurMagmaSpikeGeoModel());
		this.shadowRadius = 0.0f;
		this.addRenderLayer(new GeoRenderLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				InfernalCentaurMagmaSpikeEntity animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				if (animatable.getSpikeState() == InfernalCentaurMagmaSpikeEntity.STATE_WAITING) {
					return;
				}
				RenderType eyesType = RenderType.eyes(InfernalCentaurMagmaSpikeGeoModel.EMISSIVE_TEXTURE);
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
	public boolean shouldRender(InfernalCentaurMagmaSpikeEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return entity.getSpikeState() != InfernalCentaurMagmaSpikeEntity.STATE_WAITING;
	}

	@Override
	public RenderType getRenderType(
		InfernalCentaurMagmaSpikeEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected void applyRotations(
		InfernalCentaurMagmaSpikeEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		poseStack.mulPose(Axis.YP.rotationDegrees(animatable.getSpikeYaw()));
		float sc = animatable.getSpikeScale();
		poseStack.scale(sc, sc, sc);
	}
}


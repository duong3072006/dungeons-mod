package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.FoundryMagmaWyrmWhipArcModel;
import com.chroniclekeeps.entity.FoundryMagmaWyrmWhipArcEntity;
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
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Client-only GeckoLib 4 Renderer for {@link FoundryMagmaWyrmWhipArcEntity} with an explicit fullbright
 * {@link RenderType#eyes} glowmask pass ({@link LightTexture#FULL_BRIGHT}) illuminating the blazing molten
 * chain links, magma vertebra cracks, and fiery outer lash trail.
 */
public class FoundryMagmaWyrmWhipArcRenderer extends GeoEntityRenderer<FoundryMagmaWyrmWhipArcEntity> {
	// 49.4u / 16 * 2.55 = 7.88 blocks (~8.0-block full horizontal whip lash reach!)
	private static final float WHIP_SCALE_XZ = 2.55f;
	private static final float WHIP_SCALE_Y  = 1.45f;

	public FoundryMagmaWyrmWhipArcRenderer(EntityRendererProvider.Context context) {
		super(context, new FoundryMagmaWyrmWhipArcModel());
		this.shadowRadius = 0.0f;
		this.addRenderLayer(new GeoRenderLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				FoundryMagmaWyrmWhipArcEntity animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				RenderType eyesType = RenderType.eyes(FoundryMagmaWyrmWhipArcModel.EMISSIVE_TEXTURE);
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
	public boolean shouldRender(FoundryMagmaWyrmWhipArcEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public RenderType getRenderType(
		FoundryMagmaWyrmWhipArcEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected void applyRotations(
		FoundryMagmaWyrmWhipArcEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		float yRot = Mth.rotLerp(partialTick, animatable.yRotO, animatable.getYRot());
		poseStack.mulPose(Axis.YP.rotationDegrees(yRot));
		poseStack.scale(WHIP_SCALE_XZ, WHIP_SCALE_Y, WHIP_SCALE_XZ);
	}
}


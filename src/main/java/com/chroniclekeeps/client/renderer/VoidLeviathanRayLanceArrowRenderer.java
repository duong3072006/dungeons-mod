package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.VoidLeviathanRayLanceArrowGeoModel;
import com.chroniclekeeps.entity.VoidLeviathanRayLanceArrowEntity;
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
 * Client-only 3D GeckoLib Renderer for {@link VoidLeviathanRayLanceArrowEntity} with explicit fullbright
 * {@link RenderType#eyes} glowmask pass ({@code void_leviathan_ray_lance_arrow_glowmask.png}).
 */
public class VoidLeviathanRayLanceArrowRenderer extends GeoEntityRenderer<VoidLeviathanRayLanceArrowEntity> {
	private static final float ARROW_TIP_LENGTH_BLOCKS = 22.80f / 16.0f; // 1.425b

	public VoidLeviathanRayLanceArrowRenderer(EntityRendererProvider.Context context) {
		super(context, new VoidLeviathanRayLanceArrowGeoModel());
		this.shadowRadius = 0.0f;
		this.addRenderLayer(new GeoRenderLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				VoidLeviathanRayLanceArrowEntity animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				RenderType eyesType = RenderType.eyes(VoidLeviathanRayLanceArrowGeoModel.EMISSIVE_TEXTURE);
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
	public boolean shouldRender(VoidLeviathanRayLanceArrowEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public RenderType getRenderType(
		VoidLeviathanRayLanceArrowEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected void applyRotations(
		VoidLeviathanRayLanceArrowEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		float yaw = animatable.isImpaled()
			? animatable.getLockedYaw()
			: Mth.rotLerp(partialTick, animatable.yRotO, animatable.getYRot());
		float pitch = animatable.isImpaled()
			? animatable.getLockedPitch()
			: Mth.lerp(partialTick, animatable.xRotO, animatable.getXRot());

		float scale = animatable.isStarfall() ? 1.25f : 1.0f;

		// Align local +Y (crystal spearhead apex) dead-on with exact flight/impale direction
		poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
		poseStack.mulPose(Axis.XP.rotationDegrees(pitch + 90.0f));
		poseStack.scale(scale, scale, scale);
		poseStack.translate(0.0f, -ARROW_TIP_LENGTH_BLOCKS, 0.0f);
	}
}


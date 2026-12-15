package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.VoidLeviathanRayStarShardGeoModel;
import com.chroniclekeeps.entity.VoidLeviathanRayStarShardEntity;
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
 * Client-only 3D GeckoLib Renderer for {@link VoidLeviathanRayStarShardEntity} with explicit fullbright
 * {@link RenderType#eyes} glowmask pass ({@code void_leviathan_ray_star_shard_glowmask.png}).
 * Aligns local {@code -Y} (the razor ice-cyan meteor apex at {@code Y = 0.0u}) directly along the
 * oblique plunge vector with randomized axial spin and brief impact tremor.
 */
public class VoidLeviathanRayStarShardRenderer extends GeoEntityRenderer<VoidLeviathanRayStarShardEntity> {
	public VoidLeviathanRayStarShardRenderer(EntityRendererProvider.Context context) {
		super(context, new VoidLeviathanRayStarShardGeoModel());
		this.shadowRadius = 0.22f;
		this.addRenderLayer(new GeoRenderLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				VoidLeviathanRayStarShardEntity animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				RenderType eyesType = RenderType.eyes(VoidLeviathanRayStarShardGeoModel.EMISSIVE_TEXTURE);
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
	public boolean shouldRender(VoidLeviathanRayStarShardEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public RenderType getRenderType(
		VoidLeviathanRayStarShardEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected void applyRotations(
		VoidLeviathanRayStarShardEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		float dx = animatable.getDirX();
		float dy = animatable.getDirY();
		float dz = animatable.getDirZ();
		float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
		if (len > 1.0E-4f) {
			dx /= len;
			dy /= len;
			dz /= len;
		} else {
			dx = 0.0f;
			dy = -1.0f;
			dz = 0.0f;
		}

		// Exact closed-form alignment: Ry(beta) * Rx(-tilt) maps local (0, -1, 0) -> (dx, dy, dz)
		float horiz = Mth.sqrt(dx * dx + dz * dz);
		float tiltDeg = (float) Math.toDegrees(Math.atan2(horiz, -dy));
		float betaDeg = (float) Math.toDegrees(Math.atan2(dx, dz));

		poseStack.mulPose(Axis.YP.rotationDegrees(betaDeg));
		poseStack.mulPose(Axis.XP.rotationDegrees(-tiltDeg));
		poseStack.mulPose(Axis.YP.rotationDegrees(animatable.getSpinYaw()));

		float scale = animatable.getModelScale();
		if (animatable.getShardState() == VoidLeviathanRayStarShardEntity.STATE_IMPALED) {
			float impaleT = animatable.getStateTicks() + partialTick;
			if (impaleT < 2.5f) {
				float decay = 1.0f - (impaleT / 2.5f);
				float amp = 0.045f * decay * scale;
				poseStack.translate(Mth.sin(impaleT * 32.0f) * amp, 0.0f, Mth.cos(impaleT * 36.0f) * amp);
			}
		}

		poseStack.scale(scale, scale, scale);
	}
}


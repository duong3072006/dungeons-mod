package com.chroniclekeeps.weapon.frostdragon.greatsword.client;

import com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseIceSpikeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * 3D GeckoLib Renderer for {@link EclipseIceSpikeEntity} (organic faceted obsidian-ice erupting cluster).
 * Applies exact forward quake tilt (+8°..+22° toward direction of travel) + per-cluster 0°..360° spin yaw
 * inside {@link #applyRotations} so spikes burst organically instead of looking like uniform fence posts!
 */
public class EclipseIceSpikeRenderer extends GeoEntityRenderer<EclipseIceSpikeEntity> {
	private final RenderType baseRenderType;
	private final RenderType glowRenderType;

	public EclipseIceSpikeRenderer(EntityRendererProvider.Context context) {
		super(context, new EclipseIceSpikeGeoModel());
		this.shadowRadius = 0.0f;
		this.baseRenderType = RenderType.entityCutoutNoCull(EclipseIceSpikeGeoModel.TEXTURE);
		this.glowRenderType = RenderType.entityTranslucentEmissive(EclipseIceSpikeGeoModel.GLOWMASK, false);

		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				EclipseIceSpikeEntity animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				if (!animatable.hasErupted()) return;
				getRenderer().reRender(
					bakedModel, poseStack, bufferSource, animatable,
					glowRenderType, bufferSource.getBuffer(glowRenderType),
					partialTick, LightTexture.FULL_BRIGHT, packedOverlay, 0xFFFFFFFF
				);
			}
		});
	}

	@Override
	public boolean shouldRender(EclipseIceSpikeEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return entity.hasErupted();
	}

	@Override
	public RenderType getRenderType(
		EclipseIceSpikeEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return EclipseIceSpikeGeoModel.TEXTURE.equals(texture) ? this.baseRenderType : RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected void applyRotations(
		EclipseIceSpikeEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		// 1) Align geo -Z straight along quake travel direction
		poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - animatable.getSpikeYaw()));
		// 2) Lean spire organically forward along travel axis (+8°..+22°)
		poseStack.mulPose(Axis.XP.rotationDegrees(-animatable.getForwardTilt()));
		// 3) Rotate crystal cluster freely around its own vertical axis (0°..360°) -> zero uniform fence look!
		poseStack.mulPose(Axis.YP.rotationDegrees(animatable.getClusterSpin()));
	}

	@Override
	public void render(
		EclipseIceSpikeEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		if (!entity.hasErupted()) {
			return;
		}
		float s = entity.getSpikeScale();
		poseStack.pushPose();
		poseStack.scale(s, s, s);
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
		poseStack.popPose();
	}
}

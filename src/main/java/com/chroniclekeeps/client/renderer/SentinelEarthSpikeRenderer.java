package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.SentinelEarthSpikeGeoModel;
import com.chroniclekeeps.entity.SentinelEarthSpikeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Full 3D GeckoLib Renderer for {@link SentinelEarthSpikeEntity} with glowing emerald fissure veins
 * ({@link AutoGlowingGeoLayer}), dynamic scale progression, and forward-leaning terrain alignment.
 */
public class SentinelEarthSpikeRenderer extends GeoEntityRenderer<SentinelEarthSpikeEntity> {
	public SentinelEarthSpikeRenderer(EntityRendererProvider.Context context) {
		super(context, new SentinelEarthSpikeGeoModel());
		this.shadowRadius = 0.0f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				SentinelEarthSpikeEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(SentinelEarthSpikeGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public boolean shouldRender(SentinelEarthSpikeEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return entity.hasErupted();
	}

	@Override
	public RenderType getRenderType(
		SentinelEarthSpikeEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void render(
		SentinelEarthSpikeEntity entity,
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
		// Map model's forward-leaning -Z crest straight onto entity's Minecraft yaw forward vector (-sin(y), cos(y))
		poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - entity.getSpikeYaw()));
		poseStack.scale(s, s, s);
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
		poseStack.popPose();
	}
}


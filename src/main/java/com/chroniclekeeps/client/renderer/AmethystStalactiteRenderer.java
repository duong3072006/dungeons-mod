package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.AmethystStalactiteGeoModel;
import com.chroniclekeeps.entity.AmethystStalactiteEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * 3D GeckoLib Renderer for {@link AmethystStalactiteEntity} (Thiên Thạch Nhũ Pha Lê).
 * Renders the jagged basalt/calcite/amethyst crystal meteorite with fast materialization
 * and escalating pre-drop tremor vibration while hovering overhead.
 */
public class AmethystStalactiteRenderer extends GeoEntityRenderer<AmethystStalactiteEntity> {
	public AmethystStalactiteRenderer(EntityRendererProvider.Context context) {
		super(context, new AmethystStalactiteGeoModel());
		this.shadowRadius = 0.85f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				AmethystStalactiteEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(AmethystStalactiteGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public boolean shouldRender(AmethystStalactiteEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public RenderType getRenderType(
		AmethystStalactiteEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected void applyRotations(
		AmethystStalactiteEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		float baseScale = animatable.getModelScale();
		float spawnScale = Mth.clamp((ageInTicks) / 4.0f, 0.25f, 1.0f);
		float s = baseScale * spawnScale;

		if (animatable.getPhase() == AmethystStalactiteEntity.PHASE_HOVER) {
			float frac = Mth.clamp((animatable.getHoverTicks() + partialTick) / (float) animatable.getHoverDuration(), 0.0f, 1.0f);
			float amp = 0.03f + frac * frac * 0.14f;
			float jx = Mth.sin(ageInTicks * (2.2f + frac * 3.0f)) * amp;
			float jz = Mth.cos(ageInTicks * (2.6f + frac * 2.8f)) * amp;
			poseStack.translate(jx, 0.0f, jz);
		}

		poseStack.scale(s, s, s);
		poseStack.mulPose(Axis.YP.rotationDegrees(animatable.getModelYaw()));
	}
}


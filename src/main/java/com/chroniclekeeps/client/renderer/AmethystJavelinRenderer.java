package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.AmethystJavelinGeoModel;
import com.chroniclekeeps.entity.AmethystJavelinEntity;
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
 * 3D GeckoLib Renderer for {@link AmethystJavelinEntity} (Phi Thương Trấn Ngục).
 * Renders the 3-prong crystal javelin scaled to match the 2.0x Archon, with accelerating
 * high-frequency resonance vibration when embedded prior to shockwave detonation.
 */
public class AmethystJavelinRenderer extends GeoEntityRenderer<AmethystJavelinEntity> {
	public AmethystJavelinRenderer(EntityRendererProvider.Context context) {
		super(context, new AmethystJavelinGeoModel());
		this.withScale(1.38f);
		this.shadowRadius = 0.0f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				AmethystJavelinEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(AmethystJavelinGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public boolean shouldRender(AmethystJavelinEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public RenderType getRenderType(
		AmethystJavelinEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected void applyRotations(
		AmethystJavelinEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		float yaw = animatable.getLockedYaw();
		float pitch = animatable.getLockedPitch();

		if (animatable.isStuck()) {
			float progress = Mth.clamp(
				(animatable.getStuckTicks() + partialTick) / (float) AmethystJavelinEntity.RESONANCE_DURATION_TICKS,
				0.0f, 1.0f
			);
			// Rapidly accelerating lateral resonance tremor signaling imminent blast!
			float freq = 1.8f + progress * 3.8f;
			float amp = 0.025f + progress * progress * 0.12f;
			float jx = Mth.sin(ageInTicks * freq * 1.37f) * amp;
			float jz = Mth.cos(ageInTicks * freq * 1.13f) * amp;
			float jAng = Mth.sin(ageInTicks * freq * 1.65f) * (1.8f + progress * 5.2f);
			poseStack.translate(jx, 0.35f, jz);
			poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 180.0f));
			poseStack.mulPose(Axis.XP.rotationDegrees(pitch + jAng));
			// Offset along shaft so blade tip sits impaled inside ground/wall cleanly
			poseStack.translate(0.0f, 0.0f, 0.85f);
		} else {
			poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 180.0f));
			poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
		}
	}
}


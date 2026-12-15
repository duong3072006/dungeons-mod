package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.SkyFeatherShardGeoModel;
import com.chroniclekeeps.entity.SkyFeatherShardEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class SkyFeatherShardRenderer extends GeoEntityRenderer<SkyFeatherShardEntity> {
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/cloudspire_wyvern/sky_feather_shard_emissive.png");

	public SkyFeatherShardRenderer(EntityRendererProvider.Context context) {
		super(context, new SkyFeatherShardGeoModel());
		this.withScale(1.25f);
		this.shadowRadius = 0.25f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				SkyFeatherShardEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				if (animatable.isInvisible()) {
					return null;
				}
				return RenderType.entityTranslucentEmissive(EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	protected void applyRotations(
		SkyFeatherShardEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		// Align -Z crystal dart tip straight along live flight vector!
		poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - animatable.getFlightYaw()));
		poseStack.mulPose(Axis.XP.rotationDegrees(-animatable.getFlightPitch()));
		if (animatable.isEmbedded()) {
			float t = animatable.getEmbedTicks() + partialTick;
			float intensity = Mth.clamp(t / 14.0f, 0.2f, 1.0f);
			float shake = Mth.sin(t * 2.8f) * 0.055f * intensity;
			poseStack.translate(shake, 0.0, shake * 0.5);
		}
	}

	@Override
	public RenderType getRenderType(
		SkyFeatherShardEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}

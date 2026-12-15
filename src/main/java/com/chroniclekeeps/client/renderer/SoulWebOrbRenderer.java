package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.SoulWebOrbGeoModel;
import com.chroniclekeeps.entity.SoulWebOrbEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * 3D GeckoLib Renderer for {@link SoulWebOrbEntity} (Skill 2: Phóng Cầu Tơ Hồn Hỏa)
 * with glowing cyan soul-fire heart core.
 */
public class SoulWebOrbRenderer extends GeoEntityRenderer<SoulWebOrbEntity> {
	public SoulWebOrbRenderer(EntityRendererProvider.Context context) {
		super(context, new SoulWebOrbGeoModel());
		this.shadowRadius = 0.0f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				SoulWebOrbEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(SoulWebOrbGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public RenderType getRenderType(
		SoulWebOrbEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void render(
		SoulWebOrbEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		poseStack.pushPose();
		poseStack.scale(1.15f, 1.15f, 1.15f);
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
		poseStack.popPose();
	}
}


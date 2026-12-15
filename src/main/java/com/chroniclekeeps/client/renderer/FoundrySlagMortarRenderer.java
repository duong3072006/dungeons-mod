package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.FoundrySlagMortarGeoModel;
import com.chroniclekeeps.entity.FoundrySlagMortarEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * 3D GeckoLib Renderer for {@link FoundrySlagMortarEntity} (Skill 2: Pháo Xỉ Quặng Cầu Vồng).
 */
public class FoundrySlagMortarRenderer extends GeoEntityRenderer<FoundrySlagMortarEntity> {
	public FoundrySlagMortarRenderer(EntityRendererProvider.Context context) {
		super(context, new FoundrySlagMortarGeoModel());
		this.shadowRadius = 0.0f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				FoundrySlagMortarEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(FoundrySlagMortarGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public RenderType getRenderType(
		FoundrySlagMortarEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void render(
		FoundrySlagMortarEntity entity,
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


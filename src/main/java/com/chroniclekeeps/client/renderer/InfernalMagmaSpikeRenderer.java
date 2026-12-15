package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.InfernalMagmaSpikeGeoModel;
import com.chroniclekeeps.entity.InfernalMagmaSpikeEntity;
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
 * 3D GeckoLib Renderer for {@link InfernalMagmaSpikeEntity} (Skill 3: Địa Chấn Hỏa Ngục)
 * with selective molten-lava emissive fissures and tips.
 */
public class InfernalMagmaSpikeRenderer extends GeoEntityRenderer<InfernalMagmaSpikeEntity> {
	public InfernalMagmaSpikeRenderer(EntityRendererProvider.Context context) {
		super(context, new InfernalMagmaSpikeGeoModel());
		this.shadowRadius = 0.0f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				InfernalMagmaSpikeEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(InfernalMagmaSpikeGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public boolean shouldRender(InfernalMagmaSpikeEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return entity.hasErupted();
	}

	@Override
	public RenderType getRenderType(
		InfernalMagmaSpikeEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void render(
		InfernalMagmaSpikeEntity entity,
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
		poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - entity.getSpikeYaw()));
		poseStack.scale(s, s, s);
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
		poseStack.popPose();
	}
}


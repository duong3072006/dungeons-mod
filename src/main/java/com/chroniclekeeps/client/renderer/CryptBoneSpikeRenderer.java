package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.CryptBoneSpikeGeoModel;
import com.chroniclekeeps.entity.CryptBoneSpikeEntity;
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
 * 3D GeckoLib Renderer for {@link CryptBoneSpikeEntity} (Skill 4: Gai Xương Cổ Mộ)
 * with selective cyan soul-fire emissive fissures.
 */
public class CryptBoneSpikeRenderer extends GeoEntityRenderer<CryptBoneSpikeEntity> {
	public CryptBoneSpikeRenderer(EntityRendererProvider.Context context) {
		super(context, new CryptBoneSpikeGeoModel());
		this.shadowRadius = 0.0f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				CryptBoneSpikeEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(CryptBoneSpikeGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public boolean shouldRender(CryptBoneSpikeEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return entity.hasErupted();
	}

	@Override
	public RenderType getRenderType(
		CryptBoneSpikeEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void render(
		CryptBoneSpikeEntity entity,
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


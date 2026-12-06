package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.SwampRootSpikeModel;
import com.chroniclekeeps.entity.SwampRootSpikeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Client renderer for erupting thorny poison swamp root spikes ({@code chroniclekeeps:swamp_root_spike}).
 */
public class SwampRootSpikeRenderer extends EntityRenderer<SwampRootSpikeEntity> {
	private static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/entity/swamp_bog_warden/swamp_root_spike.png");
	private static final ResourceLocation EMISSIVE =
		ChronicleKeepsMod.id("textures/entity/swamp_bog_warden/swamp_root_spike_emissive.png");

	private final SwampRootSpikeModel model;

	public SwampRootSpikeRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.model = new SwampRootSpikeModel(context.bakeLayer(SwampRootSpikeModel.LAYER_LOCATION));
	}

	@Override
	public void render(
		SwampRootSpikeEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		float progress = entity.getAnimationProgress(partialTick);
		if (progress <= 0.01f) {
			return;
		}
		float yScale = progress * entity.getHeightScale();

		poseStack.pushPose();
		poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - entity.getYRot()));
		poseStack.scale(-1.05f, -yScale, 1.05f);
		poseStack.translate(0.0f, -1.501f, 0.0f);

		VertexConsumer baseVc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
		this.model.renderToBuffer(poseStack, baseVc, packedLight, OverlayTexture.NO_OVERLAY);

		VertexConsumer glowVc = bufferSource.getBuffer(RenderType.eyes(EMISSIVE));
		this.model.renderToBuffer(poseStack, glowVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);

		poseStack.popPose();
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
	}

	@Override
	public ResourceLocation getTextureLocation(SwampRootSpikeEntity entity) {
		return TEXTURE;
	}
}


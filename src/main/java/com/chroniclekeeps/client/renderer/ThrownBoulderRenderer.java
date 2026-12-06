package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.entity.ThrownBoulderEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;

/**
 * Renders the colossal spinning mossy monolith boulder hurled by {@link com.chroniclekeeps.entity.JungleSentinelEntity}.
 */
public class ThrownBoulderRenderer extends EntityRenderer<ThrownBoulderEntity> {
	private final BlockRenderDispatcher blockRenderer;

	public ThrownBoulderRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.blockRenderer = context.getBlockRenderDispatcher();
		this.shadowRadius = 0.78f;
	}

	@Override
	public void render(
		ThrownBoulderEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.65f, 0.0f);
		float spin = (entity.tickCount + partialTick) * 20.0f;
		poseStack.mulPose(Axis.XP.rotationDegrees(spin));
		poseStack.mulPose(Axis.YP.rotationDegrees(spin * 0.65f));
		poseStack.scale(1.32f, 1.32f, 1.32f);
		poseStack.translate(-0.5f, -0.5f, -0.5f);
		this.blockRenderer.renderSingleBlock(
			Blocks.MOSSY_COBBLESTONE.defaultBlockState(),
			poseStack,
			bufferSource,
			packedLight,
			OverlayTexture.NO_OVERLAY
		);
		poseStack.popPose();
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
	}

	@SuppressWarnings("deprecation")
	@Override
	public ResourceLocation getTextureLocation(ThrownBoulderEntity entity) {
		return TextureAtlas.LOCATION_BLOCKS;
	}
}


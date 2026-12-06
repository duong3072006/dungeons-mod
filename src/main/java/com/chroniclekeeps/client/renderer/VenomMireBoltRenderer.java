package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.entity.VenomMireBoltEntity;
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
 * Client renderer for toxic mud-spore bolts ({@code chroniclekeeps:venom_mire_bolt}) spat by {@code SwampBogWardenEntity}.
 */
public class VenomMireBoltRenderer extends EntityRenderer<VenomMireBoltEntity> {
	private final BlockRenderDispatcher blockRenderer;

	public VenomMireBoltRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.35f;
		this.blockRenderer = context.getBlockRenderDispatcher();
	}

	@Override
	public void render(
		VenomMireBoltEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		float age = entity.tickCount + partialTick;
		poseStack.pushPose();
		poseStack.translate(0.0, 0.25, 0.0);
		poseStack.mulPose(Axis.YP.rotationDegrees(age * 18.0f));
		poseStack.mulPose(Axis.XP.rotationDegrees(age * 14.0f));

		// Outer swirling mangrove mud coat
		poseStack.pushPose();
		poseStack.scale(0.56f, 0.56f, 0.56f);
		poseStack.translate(-0.5, -0.5, -0.5);
		this.blockRenderer.renderSingleBlock(
			Blocks.MUD.defaultBlockState(),
			poseStack,
			bufferSource,
			packedLight,
			OverlayTexture.NO_OVERLAY
		);
		poseStack.popPose();

		// Inner glowing toxic spore slime core
		poseStack.pushPose();
		poseStack.scale(0.62f, 0.36f, 0.62f);
		poseStack.translate(-0.5, -0.5, -0.5);
		this.blockRenderer.renderSingleBlock(
			Blocks.SLIME_BLOCK.defaultBlockState(),
			poseStack,
			bufferSource,
			packedLight,
			OverlayTexture.NO_OVERLAY
		);
		poseStack.popPose();

		poseStack.popPose();
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
	}

	@Override
	@SuppressWarnings("deprecation")
	public ResourceLocation getTextureLocation(VenomMireBoltEntity entity) {
		return TextureAtlas.LOCATION_BLOCKS;
	}
}


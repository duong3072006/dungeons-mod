package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.entity.MoltenGoldProjectileEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;

/**
 * Full-bright Client Renderer for molten gold bolts ({@code chroniclekeeps:molten_gold_projectile})
 * launched by {@code GildedScorpionEntity}.
 */
public class MoltenGoldProjectileRenderer extends EntityRenderer<MoltenGoldProjectileEntity> {
	private final BlockRenderDispatcher blockRenderer;

	public MoltenGoldProjectileRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.25f;
		this.blockRenderer = context.getBlockRenderDispatcher();
	}

	@Override
	public void render(
		MoltenGoldProjectileEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		float age = entity.tickCount + partialTick;
		int fullBright = LightTexture.FULL_BRIGHT;

		poseStack.pushPose();
		poseStack.translate(0.0, 0.22, 0.0);
		poseStack.mulPose(Axis.YP.rotationDegrees(age * 24.0f));
		poseStack.mulPose(Axis.XP.rotationDegrees(age * 18.0f));

		// Radiant inner gold block core
		poseStack.pushPose();
		poseStack.scale(0.46f, 0.46f, 0.46f);
		poseStack.translate(-0.5, -0.5, -0.5);
		this.blockRenderer.renderSingleBlock(
			Blocks.GOLD_BLOCK.defaultBlockState(),
			poseStack,
			bufferSource,
			fullBright,
			OverlayTexture.NO_OVERLAY
		);
		poseStack.popPose();

		// Swirling magma crust outer shard
		poseStack.pushPose();
		poseStack.mulPose(Axis.ZP.rotationDegrees(45.0f));
		poseStack.scale(0.54f, 0.28f, 0.54f);
		poseStack.translate(-0.5, -0.5, -0.5);
		this.blockRenderer.renderSingleBlock(
			Blocks.MAGMA_BLOCK.defaultBlockState(),
			poseStack,
			bufferSource,
			fullBright,
			OverlayTexture.NO_OVERLAY
		);
		poseStack.popPose();

		poseStack.popPose();
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
	}

	@Override
	@SuppressWarnings("deprecation")
	public ResourceLocation getTextureLocation(MoltenGoldProjectileEntity entity) {
		return TextureAtlas.LOCATION_BLOCKS;
	}
}


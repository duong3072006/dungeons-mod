package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.WarpedVoidMantisRiftSlashGeoModel;
import com.chroniclekeeps.entity.WarpedVoidMantisRiftSlashEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Client-only 3D GeckoLib Renderer for {@link WarpedVoidMantisRiftSlashEntity}:
 * <ul>
 *   <li>Rotates the 3D beveled space-rift crescent around its exact geometric pivot ({@code Y = 10/16b})
 *       using synced {@code slashYaw}, {@code slashPitch}, and {@code slashRoll} so all 4 Omnislash cuts
 *       slice diagonally through the target in true 3D aerial space.</li>
 *   <li>Explicit fullbright {@link RenderType#eyes} glowmask pass ({@link LightTexture#FULL_BRIGHT})
 *       illuminates ONLY the Void-Purple jagged rift core and cold warped-cyan serrated edge, keeping all
 *       8 floating obsidian-iron &amp; chitin shards crisp and dark ({@code alpha = 0}) at night.</li>
 * </ul>
 */
public class WarpedVoidMantisRiftSlashRenderer extends GeoEntityRenderer<WarpedVoidMantisRiftSlashEntity> {
	// 40.44u / 16 * 1.18 = ~2.98 blocks dramatic aerial Void-Mantis crescent slash
	private static final float SLASH_SCALE = 1.18f;
	private static final float MODEL_CENTER_Y_BLOCKS = 10.0f / 16.0f;

	public WarpedVoidMantisRiftSlashRenderer(EntityRendererProvider.Context context) {
		super(context, new WarpedVoidMantisRiftSlashGeoModel());
		this.shadowRadius = 0.0f;
		this.addRenderLayer(new GeoRenderLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				WarpedVoidMantisRiftSlashEntity animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				RenderType eyesType = RenderType.eyes(WarpedVoidMantisRiftSlashGeoModel.EMISSIVE_TEXTURE);
				this.getRenderer().reRender(
					bakedModel,
					poseStack,
					bufferSource,
					animatable,
					eyesType,
					bufferSource.getBuffer(eyesType),
					partialTick,
					LightTexture.FULL_BRIGHT,
					OverlayTexture.NO_OVERLAY,
					0xFFFFFFFF
				);
			}
		});
	}

	@Override
	public boolean shouldRender(WarpedVoidMantisRiftSlashEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public RenderType getRenderType(
		WarpedVoidMantisRiftSlashEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected void applyRotations(
		WarpedVoidMantisRiftSlashEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		// Orient the 3D slash plane cleanly in world space around the entity's exact aerial impact center
		poseStack.mulPose(Axis.YP.rotationDegrees(-animatable.getSlashYaw()));
		poseStack.mulPose(Axis.XP.rotationDegrees(animatable.getSlashPitch()));
		poseStack.mulPose(Axis.ZP.rotationDegrees(animatable.getSlashRoll()));
		poseStack.scale(SLASH_SCALE, SLASH_SCALE, SLASH_SCALE);
		poseStack.translate(0.0f, -MODEL_CENTER_Y_BLOCKS, 0.0f);
	}
}


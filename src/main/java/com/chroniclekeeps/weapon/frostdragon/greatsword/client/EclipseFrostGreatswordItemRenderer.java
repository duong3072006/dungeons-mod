package com.chroniclekeeps.weapon.frostdragon.greatsword.client;

import com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseFrostGreatswordItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Zero-Allocation GeckoLib 4 Item Renderer for {@link EclipseFrostGreatswordItem}:
 * renders the double-sided cutout blade + selective FULL_BRIGHT {@code _glowmask.png} layer
 * (frost-cyan cutting edge, detached shards, Frost Dragon eyes, crescent pommel rim; obsidian spine stays dark).
 */
public class EclipseFrostGreatswordItemRenderer extends GeoItemRenderer<EclipseFrostGreatswordItem> {
	private static EclipseFrostGreatswordItemRenderer sharedInstance;

	private final RenderType baseRenderType;
	private final RenderType glowRenderType;

	public EclipseFrostGreatswordItemRenderer() {
		super(new EclipseFrostGreatswordGeoModel());
		this.baseRenderType = RenderType.entityCutoutNoCull(EclipseFrostGreatswordGeoModel.TEXTURE);
		this.glowRenderType = RenderType.entityTranslucentEmissive(EclipseFrostGreatswordGeoModel.GLOWMASK);

		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				EclipseFrostGreatswordItem animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				getRenderer().reRender(
					bakedModel, poseStack, bufferSource, animatable,
					glowRenderType, bufferSource.getBuffer(glowRenderType),
					partialTick, LightTexture.FULL_BRIGHT, packedOverlay, 0xFFFFFFFF
				);
			}
		});
	}

	public static EclipseFrostGreatswordItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new EclipseFrostGreatswordItemRenderer();
		}
		return sharedInstance;
	}

	@Override
	public RenderType getRenderType(
		EclipseFrostGreatswordItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return EclipseFrostGreatswordGeoModel.TEXTURE.equals(texture)
			? this.baseRenderType
			: RenderType.entityCutoutNoCull(texture);
	}

	/**
	 * Renders the greatsword strictly centered on the model's grip pivot {@code (0, 0, 0)}
	 * with the curved glowing frost cutting edge facing forward/down ({@code -Z}) and the dark
	 * obsidian spine facing up/back ({@code +Z}) identically in both F1 and F3/F5,
	 * while canceling {@link GeoItemRenderer}'s built-in {@code (0.5, 0.51, 0.5)} item-box translation.
	 */
	public void renderCenteredAtGrip(
		ItemStack stack,
		ItemDisplayContext displayContext,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight,
		int packedOverlay
	) {
		poseStack.pushPose();
		// Flip 180° strictly around blade longitudinal +Y axis at grip pivot (0, 0, 0) so the curved glowing
		// blue cutting edge (+Z_geo) leads forward/down (-Z) and dark obsidian spine + wings (-Z_geo) face back/up (+Z)
		// consistently in BOTH First-Person (F1) and Third-Person (F3/F5)!
		poseStack.mulPose(Axis.YP.rotationDegrees(180.0f));
		poseStack.translate(-0.5f, -0.51f, -0.5f);
		super.renderByItem(stack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
		poseStack.popPose();
	}
}

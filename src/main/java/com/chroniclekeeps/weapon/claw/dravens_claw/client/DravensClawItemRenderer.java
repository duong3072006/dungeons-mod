package com.chroniclekeeps.weapon.claw.dravens_claw.client;

import com.chroniclekeeps.weapon.claw.dravens_claw.DravensClawItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
 * Zero-Allocation GeckoLib 4.9.6 Item Renderer for <b>Móng Vuốt Draven</b> ({@link DravensClawItem})
 * with selective FULL_BRIGHT {@code dravens_claw_glowmask.png} on razor claw cutting edges only.
 */
public class DravensClawItemRenderer extends GeoItemRenderer<DravensClawItem> {
	private static DravensClawItemRenderer sharedInstance;

	private final RenderType baseRenderType;
	private final RenderType glowRenderType;

	public DravensClawItemRenderer() {
		super(new DravensClawGeoModel());
		this.baseRenderType = RenderType.entityCutoutNoCull(DravensClawGeoModel.TEXTURE);
		this.glowRenderType = RenderType.entityTranslucentEmissive(DravensClawGeoModel.GLOWMASK);

		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				DravensClawItem animatable,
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

	public static DravensClawItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new DravensClawItemRenderer();
		}
		return sharedInstance;
	}

	@Override
	public RenderType getRenderType(
		DravensClawItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return DravensClawGeoModel.TEXTURE.equals(texture)
			? this.baseRenderType
			: RenderType.entityCutoutNoCull(texture);
	}

	/** Renders Draven's Claw centered strictly on its {@code Hold} grip pivot {@code (0, 0, 0)}. */
	public void renderCenteredAtGrip(
		ItemStack stack,
		ItemDisplayContext displayContext,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight,
		int packedOverlay
	) {
		poseStack.pushPose();
		poseStack.translate(-0.5f, -0.5f, -0.5f);
		super.renderByItem(stack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
		poseStack.popPose();
	}
}

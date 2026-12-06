package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.SentinelGauntletGeoModel;
import com.chroniclekeeps.item.SentinelGauntletsItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Item Renderer for {@link SentinelGauntletsItem} with full-bright emerald {@link AutoGlowingGeoLayer}
 * and true symmetrical Left/Right model switching ({@code sentinel_gauntlet_left} vs {@code sentinel_gauntlet_right}).
 */
public class SentinelGauntletItemRenderer extends GeoItemRenderer<SentinelGauntletsItem> {
	private static SentinelGauntletItemRenderer sharedInstance;
	private final SentinelGauntletGeoModel gauntletModel;

	public SentinelGauntletItemRenderer() {
		this(new SentinelGauntletGeoModel());
	}

	private SentinelGauntletItemRenderer(SentinelGauntletGeoModel model) {
		super(model);
		this.gauntletModel = model;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				SentinelGauntletsItem animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(SentinelGauntletGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	public static SentinelGauntletItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new SentinelGauntletItemRenderer();
		}
		return sharedInstance;
	}

	@Override
	public RenderType getRenderType(
		SentinelGauntletsItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void renderByItem(
		ItemStack stack,
		ItemDisplayContext displayContext,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight,
		int packedOverlay
	) {
		boolean leftContext = displayContext == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
			|| displayContext == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
		this.gauntletModel.setUseLeftModel(leftContext);
		super.renderByItem(stack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
	}

	/**
	 * Renders either the Right or Left mirrored gauntlet strictly centered on the caller's PoseStack origin
	 * (canceling GeoItemRenderer's built-in {@code (0.5, 0.51, 0.5)} item-box shift for crisp arm attachment!).
	 */
	public void renderCenteredForHand(
		ItemStack stack,
		boolean leftHand,
		ItemDisplayContext displayContext,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight,
		int packedOverlay
	) {
		poseStack.pushPose();
		poseStack.translate(-0.5f, -0.51f, -0.5f);
		this.gauntletModel.setUseLeftModel(leftHand);
		super.renderByItem(stack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
		poseStack.popPose();
	}
}


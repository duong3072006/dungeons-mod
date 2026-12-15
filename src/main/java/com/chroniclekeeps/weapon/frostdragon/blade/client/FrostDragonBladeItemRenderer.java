package com.chroniclekeeps.weapon.frostdragon.blade.client;

import com.chroniclekeeps.weapon.frostdragon.blade.FrostDragonBladeItem;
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
 * Zero-Allocation GeckoLib 4 Item Renderer for {@link FrostDragonBladeItem}
 * with selective FULL_BRIGHT {@code frost_dragon_blade_glowmask.png} layer.
 */
public class FrostDragonBladeItemRenderer extends GeoItemRenderer<FrostDragonBladeItem> {
	private static FrostDragonBladeItemRenderer sharedInstance;

	private final RenderType baseRenderType;
	private final RenderType glowRenderType;

	public FrostDragonBladeItemRenderer() {
		super(new FrostDragonBladeGeoModel());
		this.baseRenderType = RenderType.entityCutoutNoCull(FrostDragonBladeGeoModel.TEXTURE);
		this.glowRenderType = RenderType.entityTranslucentEmissive(FrostDragonBladeGeoModel.GLOWMASK);

		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				FrostDragonBladeItem animatable,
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

	public static FrostDragonBladeItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new FrostDragonBladeItemRenderer();
		}
		return sharedInstance;
	}

	@Override
	public RenderType getRenderType(
		FrostDragonBladeItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return FrostDragonBladeGeoModel.TEXTURE.equals(texture)
			? this.baseRenderType
			: RenderType.entityCutoutNoCull(texture);
	}

	/**
	 * Renders the crystal sword centered strictly on its grip pivot {@code (0, 0, 0)}.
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
		poseStack.translate(-0.5f, -0.51f, -0.5f);
		super.renderByItem(stack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
		poseStack.popPose();
	}
}

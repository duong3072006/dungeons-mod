package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.CatacombSoulWeaverCleaverItemGeoModel;
import com.chroniclekeeps.item.CatacombSoulWeaverCleaverItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Client-only GeckoLib 4 Item Renderer for {@link CatacombSoulWeaverCleaverItem} with an explicit
 * fullbright {@link RenderType#eyes} glowmask pass ({@link LightTexture#FULL_BRIGHT}) illuminating ONLY
 * the soul-core lantern, spider eyes, glowing cyan blade bevel &amp; runes, soul-silk strands, shaft wrap,
 * and pommel crystal.
 */
public class CatacombSoulWeaverCleaverItemRenderer extends GeoItemRenderer<CatacombSoulWeaverCleaverItem> {
	private static CatacombSoulWeaverCleaverItemRenderer sharedInstance;
	private final CatacombSoulWeaverCleaverItemGeoModel cleaverModel;

	public CatacombSoulWeaverCleaverItemRenderer() {
		this(new CatacombSoulWeaverCleaverItemGeoModel());
	}

	private CatacombSoulWeaverCleaverItemRenderer(CatacombSoulWeaverCleaverItemGeoModel model) {
		super(model);
		this.cleaverModel = model;
		this.addRenderLayer(new GeoRenderLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				CatacombSoulWeaverCleaverItem animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				RenderType eyesType = RenderType.eyes(CatacombSoulWeaverCleaverItemGeoModel.EMISSIVE_TEXTURE);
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

	public static CatacombSoulWeaverCleaverItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new CatacombSoulWeaverCleaverItemRenderer();
		}
		return sharedInstance;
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
		boolean staticIcon = displayContext == ItemDisplayContext.GUI
			|| displayContext == ItemDisplayContext.FIXED;
		float[] savedPose = staticIcon ? this.cleaverModel.captureAnimatedPose() : null;
		this.cleaverModel.setActiveDisplayContext(displayContext);
		try {
			super.renderByItem(stack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
		} finally {
			if (staticIcon && savedPose != null) {
				this.cleaverModel.restoreAnimatedPose(savedPose);
			}
		}
	}

	@Override
	public RenderType getRenderType(
		CatacombSoulWeaverCleaverItem animatable,
		net.minecraft.resources.ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


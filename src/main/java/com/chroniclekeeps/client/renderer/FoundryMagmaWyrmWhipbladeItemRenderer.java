package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.FoundryMagmaWyrmWhipbladeItemGeoModel;
import com.chroniclekeeps.item.FoundryMagmaWyrmWhipbladeItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Client-only GeckoLib 4 Item Renderer for {@link FoundryMagmaWyrmWhipbladeItem} with an explicit
 * fullbright {@link RenderType#eyes} glowmask pass ({@link LightTexture#FULL_BRIGHT}) illuminating ONLY
 * the 6 molten segment cores, lava armor cracks, fang vein, crossguard heart &amp; fire fangs, twin furnace
 * vents, and pommel magma orb.
 */
public class FoundryMagmaWyrmWhipbladeItemRenderer extends GeoItemRenderer<FoundryMagmaWyrmWhipbladeItem> {
	private static FoundryMagmaWyrmWhipbladeItemRenderer sharedInstance;
	private final FoundryMagmaWyrmWhipbladeItemGeoModel whipModel;

	public FoundryMagmaWyrmWhipbladeItemRenderer() {
		this(new FoundryMagmaWyrmWhipbladeItemGeoModel());
	}

	private FoundryMagmaWyrmWhipbladeItemRenderer(FoundryMagmaWyrmWhipbladeItemGeoModel model) {
		super(model);
		this.whipModel = model;
		this.addRenderLayer(new GeoRenderLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				FoundryMagmaWyrmWhipbladeItem animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				RenderType eyesType = RenderType.eyes(FoundryMagmaWyrmWhipbladeItemGeoModel.EMISSIVE_TEXTURE);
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

	public static FoundryMagmaWyrmWhipbladeItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new FoundryMagmaWyrmWhipbladeItemRenderer();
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
		float[] savedPose = staticIcon ? this.whipModel.captureAnimatedPose() : null;
		this.whipModel.setActiveDisplayContext(displayContext);
		try {
			super.renderByItem(stack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
		} finally {
			if (staticIcon && savedPose != null) {
				this.whipModel.restoreAnimatedPose(savedPose);
			}
		}
	}

	@Override
	public RenderType getRenderType(
		FoundryMagmaWyrmWhipbladeItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


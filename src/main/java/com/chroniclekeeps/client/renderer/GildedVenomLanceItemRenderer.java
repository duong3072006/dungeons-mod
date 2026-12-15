package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.GildedVenomLanceGeoModel;
import com.chroniclekeeps.item.GildedVenomLanceItem;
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
 * GeckoLib 4 Item Renderer for {@link GildedVenomLanceItem} with selective amber-orange
 * {@link AutoGlowingGeoLayer} and Loyalty-style hand hiding while {@code is_thrown == true}
 * (keeps hotbar/inventory {@code GUI}, {@code GROUND}, and {@code FIXED} icons visible!).
 */
public class GildedVenomLanceItemRenderer extends GeoItemRenderer<GildedVenomLanceItem> {
	private static GildedVenomLanceItemRenderer sharedInstance;

	public GildedVenomLanceItemRenderer() {
		super(new GildedVenomLanceGeoModel());
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				GildedVenomLanceItem animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(GildedVenomLanceGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	public static GildedVenomLanceItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new GildedVenomLanceItemRenderer();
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
		if (GildedVenomLanceItem.isThrown(stack) && isInHandContext(displayContext)) {
			// Loyalty-trident feel: weapon visually left the player's hand while the 3D projectile is out!
			return;
		}
		super.renderByItem(stack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
	}

	private static boolean isInHandContext(ItemDisplayContext ctx) {
		return ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
			|| ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
			|| ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
			|| ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
	}

	@Override
	public RenderType getRenderType(
		GildedVenomLanceItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}

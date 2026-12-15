package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.WhiteTigerFrostGlaiveGeoModel;
import com.chroniclekeeps.item.WhiteTigerFrostGlaiveItem;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Item Renderer for {@link WhiteTigerFrostGlaiveItem} with full-bright glacial-cyan
 * {@link AutoGlowingGeoLayer} illuminating White Tiger eyes, blade frost runes, crescent edge, and pommel crystal.
 */
public class WhiteTigerFrostGlaiveItemRenderer extends GeoItemRenderer<WhiteTigerFrostGlaiveItem> {
	private static WhiteTigerFrostGlaiveItemRenderer sharedInstance;

	public WhiteTigerFrostGlaiveItemRenderer() {
		super(new WhiteTigerFrostGlaiveGeoModel());
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				WhiteTigerFrostGlaiveItem animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(WhiteTigerFrostGlaiveGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	public static WhiteTigerFrostGlaiveItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new WhiteTigerFrostGlaiveItemRenderer();
		}
		return sharedInstance;
	}

	@Override
	public RenderType getRenderType(
		WhiteTigerFrostGlaiveItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


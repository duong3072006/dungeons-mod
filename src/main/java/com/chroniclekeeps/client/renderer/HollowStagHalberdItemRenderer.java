package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.HollowStagHalberdGeoModel;
import com.chroniclekeeps.item.HollowStagHalberdItem;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Item Renderer for {@link HollowStagHalberdItem} with selective Void-Purple
 * {@link AutoGlowingGeoLayer} illuminating stag skull eyes, axe blade runes, and pommel crystal.
 */
public class HollowStagHalberdItemRenderer extends GeoItemRenderer<HollowStagHalberdItem> {
	private static HollowStagHalberdItemRenderer sharedInstance;

	public HollowStagHalberdItemRenderer() {
		super(new HollowStagHalberdGeoModel());
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				HollowStagHalberdItem animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(HollowStagHalberdGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	public static HollowStagHalberdItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new HollowStagHalberdItemRenderer();
		}
		return sharedInstance;
	}

	@Override
	public RenderType getRenderType(
		HollowStagHalberdItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


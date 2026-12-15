package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.AbyssalColossusAnchorGeoModel;
import com.chroniclekeeps.item.AbyssalColossusAnchorItem;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Item Renderer for {@link AbyssalColossusAnchorItem} with selective Abyssal-Cyan
 * {@link AutoGlowingGeoLayer} illuminating the hollow core crystal, twin fluke edges, runes, and pommel crystal.
 */
public class AbyssalColossusAnchorItemRenderer extends GeoItemRenderer<AbyssalColossusAnchorItem> {
	private static AbyssalColossusAnchorItemRenderer sharedInstance;

	public AbyssalColossusAnchorItemRenderer() {
		super(new AbyssalColossusAnchorGeoModel());
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				AbyssalColossusAnchorItem animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(AbyssalColossusAnchorGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	public static AbyssalColossusAnchorItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new AbyssalColossusAnchorItemRenderer();
		}
		return sharedInstance;
	}

	@Override
	public RenderType getRenderType(
		AbyssalColossusAnchorItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


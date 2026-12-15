package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.BogLordSporeStaffGeoModel;
import com.chroniclekeeps.item.BogLordSporeStaffItem;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Item Renderer for {@link BogLordSporeStaffItem} with full-bright toxic-emerald
 * {@link AutoGlowingGeoLayer} illuminating the floating spore core, arch shards, pommel tip, and mushrooms.
 */
public class BogLordSporeStaffItemRenderer extends GeoItemRenderer<BogLordSporeStaffItem> {
	private static BogLordSporeStaffItemRenderer sharedInstance;

	public BogLordSporeStaffItemRenderer() {
		super(new BogLordSporeStaffGeoModel());
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				BogLordSporeStaffItem animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(BogLordSporeStaffGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	public static BogLordSporeStaffItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new BogLordSporeStaffItemRenderer();
		}
		return sharedInstance;
	}

	@Override
	public RenderType getRenderType(
		BogLordSporeStaffItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


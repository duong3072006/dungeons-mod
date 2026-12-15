package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.ArchonPrismGreatswordGeoModel;
import com.chroniclekeeps.item.ArchonPrismGreatswordItem;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Item Renderer for {@link ArchonPrismGreatswordItem} with selective Prism-Magenta
 * {@link AutoGlowingGeoLayer} illuminating the hollow prism core, filigree gems, central blade vein, apex, and pommel crystal.
 */
public class ArchonPrismGreatswordItemRenderer extends GeoItemRenderer<ArchonPrismGreatswordItem> {
	private static ArchonPrismGreatswordItemRenderer sharedInstance;

	public ArchonPrismGreatswordItemRenderer() {
		super(new ArchonPrismGreatswordGeoModel());
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				ArchonPrismGreatswordItem animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(ArchonPrismGreatswordGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	public static ArchonPrismGreatswordItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new ArchonPrismGreatswordItemRenderer();
		}
		return sharedInstance;
	}

	@Override
	public RenderType getRenderType(
		ArchonPrismGreatswordItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


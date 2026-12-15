package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.SakuraShogunOdachiGeoModel;
import com.chroniclekeeps.item.SakuraShogunOdachiItem;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Item Renderer for {@link SakuraShogunOdachiItem} with selective Sakura-Pink
 * {@link AutoGlowingGeoLayer} illuminating the wavy hamon cutting edge and tsuba spirit jewel.
 */
public class SakuraShogunOdachiItemRenderer extends GeoItemRenderer<SakuraShogunOdachiItem> {
	private static SakuraShogunOdachiItemRenderer sharedInstance;

	public SakuraShogunOdachiItemRenderer() {
		super(new SakuraShogunOdachiGeoModel());
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				SakuraShogunOdachiItem animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(SakuraShogunOdachiGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	public static SakuraShogunOdachiItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new SakuraShogunOdachiItemRenderer();
		}
		return sharedInstance;
	}

	@Override
	public RenderType getRenderType(
		SakuraShogunOdachiItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


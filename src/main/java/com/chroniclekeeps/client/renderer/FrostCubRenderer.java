package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.IceTigerGeoModel;
import com.chroniclekeeps.entity.FrostCubEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Hổ Băng Con ({@code chroniclekeeps:frost_cub}).
 * Shares the 1:1 snow-tiger crystal GeoModel + {@link AutoGlowingGeoLayer} at agile cub scale.
 */
public class FrostCubRenderer extends GeoEntityRenderer<FrostCubEntity> {
	private static final float CUB_SCALE = 0.52f;

	public FrostCubRenderer(EntityRendererProvider.Context context) {
		super(context, new IceTigerGeoModel<>());
		this.shadowRadius = 0.52f;
		this.withScale(CUB_SCALE);
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}

	@Override
	protected float getDeathMaxRotation(FrostCubEntity animatable) {
		return 0.0f;
	}
}

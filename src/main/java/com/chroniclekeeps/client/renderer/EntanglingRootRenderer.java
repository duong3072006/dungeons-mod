package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.EntanglingRootGeoModel;
import com.chroniclekeeps.entity.EntanglingRootEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Client-side GeckoLib 4 renderer for {@link EntanglingRootEntity}.
 */
public class EntanglingRootRenderer extends GeoEntityRenderer<EntanglingRootEntity> {
	public EntanglingRootRenderer(EntityRendererProvider.Context context) {
		super(context, new EntanglingRootGeoModel());
		this.shadowRadius = 0.0f;
	}
}


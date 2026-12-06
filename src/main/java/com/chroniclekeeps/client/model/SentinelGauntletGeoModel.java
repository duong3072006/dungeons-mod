package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.SentinelGauntletsItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * Dual-hand GeckoLib 4 item model switching seamlessly between the true X-mirrored
 * {@code sentinel_gauntlet_right.geo.json} and {@code sentinel_gauntlet_left.geo.json} meshes.
 */
public class SentinelGauntletGeoModel extends GeoModel<SentinelGauntletsItem> {
	public static final ResourceLocation MODEL_RIGHT =
		ChronicleKeepsMod.id("geo/item/sentinel_gauntlet_right.geo.json");
	public static final ResourceLocation MODEL_LEFT =
		ChronicleKeepsMod.id("geo/item/sentinel_gauntlet_left.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/item/sentinel_gauntlet.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/item/sentinel_gauntlet_emissive.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/item/sentinel_gauntlets.animation.json");

	private boolean useLeftModel = false;

	public void setUseLeftModel(boolean useLeftModel) {
		this.useLeftModel = useLeftModel;
	}

	@Override
	public ResourceLocation getModelResource(SentinelGauntletsItem animatable) {
		return this.useLeftModel ? MODEL_LEFT : MODEL_RIGHT;
	}

	@Override
	public ResourceLocation getTextureResource(SentinelGauntletsItem animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(SentinelGauntletsItem animatable) {
		return ANIMATION;
	}
}


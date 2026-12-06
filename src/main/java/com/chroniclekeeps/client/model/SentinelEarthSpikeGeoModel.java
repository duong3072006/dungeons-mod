package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.SentinelEarthSpikeEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class SentinelEarthSpikeGeoModel extends GeoModel<SentinelEarthSpikeEntity> {
	public static final ResourceLocation MODEL =
		ChronicleKeepsMod.id("geo/entity/sentinel_earth_spike.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/entity/sentinel_earth_spike.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/sentinel_earth_spike_emissive.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/entity/sentinel_earth_spike.animation.json");

	@Override
	public ResourceLocation getModelResource(SentinelEarthSpikeEntity animatable) {
		return MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(SentinelEarthSpikeEntity animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(SentinelEarthSpikeEntity animatable) {
		return ANIMATION;
	}
}


package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.SkyFeatherShardEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class SkyFeatherShardGeoModel extends GeoModel<SkyFeatherShardEntity> {
	private static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/sky_feather_shard.geo.json");
	private static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/cloudspire_wyvern/sky_feather_shard.png");
	private static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/entity/sky_feather_shard.animation.json");

	@Override
	public ResourceLocation getModelResource(SkyFeatherShardEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(SkyFeatherShardEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(SkyFeatherShardEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(SkyFeatherShardEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}
}

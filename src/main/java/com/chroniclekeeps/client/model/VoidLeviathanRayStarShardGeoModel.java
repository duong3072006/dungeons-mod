package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.VoidLeviathanRayStarShardEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class VoidLeviathanRayStarShardGeoModel extends GeoModel<VoidLeviathanRayStarShardEntity> {
	public static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/void_leviathan_ray_star_shard.geo.json");
	public static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/void_leviathan_ray_star_shard.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/void_leviathan_ray_star_shard_glowmask.png");
	public static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/entity/void_leviathan_ray_star_shard.animation.json");

	@Override
	public ResourceLocation getModelResource(VoidLeviathanRayStarShardEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(VoidLeviathanRayStarShardEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(VoidLeviathanRayStarShardEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(VoidLeviathanRayStarShardEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


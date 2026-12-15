package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.InfernalTuskFlailMeteorEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * Client-only GeckoLib 4 {@link GeoModel} for {@link InfernalTuskFlailMeteorEntity}
 * ({@code chroniclekeeps:infernal_tusk_flail_meteor}).
 */
public class InfernalTuskFlailMeteorGeoModel extends GeoModel<InfernalTuskFlailMeteorEntity> {
	public static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/infernal_tusk_flail_meteor.geo.json");
	public static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/infernal_tusk_flail_meteor.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/infernal_tusk_flail_meteor_glowmask.png");
	public static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/entity/infernal_tusk_flail_meteor.animation.json");

	@Override
	public ResourceLocation getModelResource(InfernalTuskFlailMeteorEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(InfernalTuskFlailMeteorEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(InfernalTuskFlailMeteorEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(InfernalTuskFlailMeteorEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


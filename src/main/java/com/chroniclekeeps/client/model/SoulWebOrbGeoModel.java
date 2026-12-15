package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.SoulWebOrbEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class SoulWebOrbGeoModel extends GeoModel<SoulWebOrbEntity> {
	public static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/soul_web_orb.geo.json");
	public static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/soul_web_orb.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/soul_web_orb_emissive.png");
	public static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/soul_web_orb.animation.json");

	@Override
	public ResourceLocation getModelResource(SoulWebOrbEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(SoulWebOrbEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(SoulWebOrbEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(SoulWebOrbEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


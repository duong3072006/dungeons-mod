package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.InfernalMagmaSpikeEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class InfernalMagmaSpikeGeoModel extends GeoModel<InfernalMagmaSpikeEntity> {
	public static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/infernal_magma_spike.geo.json");
	public static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/infernal_magma_spike.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/infernal_magma_spike_emissive.png");
	public static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/infernal_magma_spike.animation.json");

	@Override
	public ResourceLocation getModelResource(InfernalMagmaSpikeEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(InfernalMagmaSpikeEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(InfernalMagmaSpikeEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(InfernalMagmaSpikeEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


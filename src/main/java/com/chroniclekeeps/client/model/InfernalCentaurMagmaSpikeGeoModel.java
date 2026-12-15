package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.InfernalCentaurMagmaSpikeEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * Client-only GeckoLib 4 {@link GeoModel} for {@link InfernalCentaurMagmaSpikeEntity}
 * (5-spire jagged blackstone &amp; molten magma fissure eruption cluster — ZERO 2D floor disc).
 */
public class InfernalCentaurMagmaSpikeGeoModel extends GeoModel<InfernalCentaurMagmaSpikeEntity> {
	public static final ResourceLocation MODEL =
		ChronicleKeepsMod.id("geo/entity/infernal_centaur_magma_spike.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/entity/infernal_centaur_magma_spike.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/infernal_centaur_magma_spike_glowmask.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/entity/infernal_centaur_magma_spike.animation.json");

	@Override
	public ResourceLocation getModelResource(InfernalCentaurMagmaSpikeEntity animatable) {
		return MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(InfernalCentaurMagmaSpikeEntity animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(InfernalCentaurMagmaSpikeEntity animatable) {
		return ANIMATION;
	}

	@Override
	public RenderType getRenderType(InfernalCentaurMagmaSpikeEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.GildedVenomLanceEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * GeckoLib 4 Entity Model for the thrown 3D {@link GildedVenomLanceEntity},
 * reusing the exact {@code gilded_venom_lance.geo.json}, diffuse, emissive, and idle pulse animation.
 */
public class GildedVenomLanceProjectileGeoModel extends GeoModel<GildedVenomLanceEntity> {
	public static final ResourceLocation MODEL =
		ChronicleKeepsMod.id("geo/item/gilded_venom_lance.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/item/gilded_venom_lance.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/item/gilded_venom_lance_emissive.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/item/gilded_venom_lance.animation.json");

	@Override
	public ResourceLocation getModelResource(GildedVenomLanceEntity animatable) {
		return MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(GildedVenomLanceEntity animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(GildedVenomLanceEntity animatable) {
		return ANIMATION;
	}
}


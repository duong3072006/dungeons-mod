package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.GildedVenomLanceItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * GeckoLib 4 Item Model for {@link GildedVenomLanceItem}
 * ({@code gilded_venom_lance.geo.json}, 2x Vanilla-HD diffuse &amp; molten amber emissive).
 */
public class GildedVenomLanceGeoModel extends GeoModel<GildedVenomLanceItem> {
	public static final ResourceLocation MODEL =
		ChronicleKeepsMod.id("geo/item/gilded_venom_lance.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/item/gilded_venom_lance.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/item/gilded_venom_lance_emissive.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/item/gilded_venom_lance.animation.json");

	@Override
	public ResourceLocation getModelResource(GildedVenomLanceItem animatable) {
		return MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(GildedVenomLanceItem animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(GildedVenomLanceItem animatable) {
		return ANIMATION;
	}
}


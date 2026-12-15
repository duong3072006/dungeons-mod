package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.WhiteTigerFrostGlaiveItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * GeckoLib 4 Item Model for {@link WhiteTigerFrostGlaiveItem}
 * ({@code white_tiger_frost_glaive.geo.json}, 4px/u Vanilla-HD diffuse &amp; frost-cyan emissive).
 */
public class WhiteTigerFrostGlaiveGeoModel extends GeoModel<WhiteTigerFrostGlaiveItem> {
	public static final ResourceLocation MODEL =
		ChronicleKeepsMod.id("geo/item/white_tiger_frost_glaive.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/item/white_tiger_frost_glaive.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/item/white_tiger_frost_glaive_emissive.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/item/white_tiger_frost_glaive.animation.json");

	@Override
	public ResourceLocation getModelResource(WhiteTigerFrostGlaiveItem animatable) {
		return MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(WhiteTigerFrostGlaiveItem animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(WhiteTigerFrostGlaiveItem animatable) {
		return ANIMATION;
	}
}


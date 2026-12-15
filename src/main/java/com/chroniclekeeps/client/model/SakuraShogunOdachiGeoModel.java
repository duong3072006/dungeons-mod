package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.SakuraShogunOdachiItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * GeckoLib 4 Item Model for {@link SakuraShogunOdachiItem}
 * ({@code sakura_shogun_odachi.geo.json}, 2x Vanilla-HD diffuse &amp; Sakura-Pink hamon emissive).
 */
public class SakuraShogunOdachiGeoModel extends GeoModel<SakuraShogunOdachiItem> {
	public static final ResourceLocation MODEL =
		ChronicleKeepsMod.id("geo/item/sakura_shogun_odachi.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/item/sakura_shogun_odachi.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/item/sakura_shogun_odachi_emissive.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/item/sakura_shogun_odachi.animation.json");

	@Override
	public ResourceLocation getModelResource(SakuraShogunOdachiItem animatable) {
		return MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(SakuraShogunOdachiItem animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(SakuraShogunOdachiItem animatable) {
		return ANIMATION;
	}
}


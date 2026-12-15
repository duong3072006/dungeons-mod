package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.HollowStagHalberdItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * GeckoLib 4 Item Model for {@link HollowStagHalberdItem}
 * ({@code hollow_stag_halberd.geo.json}, Vanilla-HD diffuse &amp; Void-Purple emissive).
 */
public class HollowStagHalberdGeoModel extends GeoModel<HollowStagHalberdItem> {
	public static final ResourceLocation MODEL =
		ChronicleKeepsMod.id("geo/item/hollow_stag_halberd.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/item/hollow_stag_halberd.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/item/hollow_stag_halberd_emissive.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/item/hollow_stag_halberd.animation.json");

	@Override
	public ResourceLocation getModelResource(HollowStagHalberdItem animatable) {
		return MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(HollowStagHalberdItem animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(HollowStagHalberdItem animatable) {
		return ANIMATION;
	}
}


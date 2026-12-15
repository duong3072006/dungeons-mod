package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.AbyssalColossusAnchorItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * GeckoLib 4 Item Model for {@link AbyssalColossusAnchorItem}
 * ({@code abyssal_colossus_anchor.geo.json}, 2x Vanilla-HD diffuse &amp; Abyssal-Cyan emissive).
 */
public class AbyssalColossusAnchorGeoModel extends GeoModel<AbyssalColossusAnchorItem> {
	public static final ResourceLocation MODEL =
		ChronicleKeepsMod.id("geo/item/abyssal_colossus_anchor.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/item/abyssal_colossus_anchor.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/item/abyssal_colossus_anchor_emissive.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/item/abyssal_colossus_anchor.animation.json");

	@Override
	public ResourceLocation getModelResource(AbyssalColossusAnchorItem animatable) {
		return MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(AbyssalColossusAnchorItem animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(AbyssalColossusAnchorItem animatable) {
		return ANIMATION;
	}
}


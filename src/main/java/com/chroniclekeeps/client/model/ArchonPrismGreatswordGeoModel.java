package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.ArchonPrismGreatswordItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * GeckoLib 4 Item Model for {@link ArchonPrismGreatswordItem}
 * ({@code archon_prism_greatsword.geo.json}, 2x Vanilla-HD diffuse &amp; Prism Magenta-Violet emissive).
 */
public class ArchonPrismGreatswordGeoModel extends GeoModel<ArchonPrismGreatswordItem> {
	public static final ResourceLocation MODEL =
		ChronicleKeepsMod.id("geo/item/archon_prism_greatsword.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/item/archon_prism_greatsword.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/item/archon_prism_greatsword_emissive.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/item/archon_prism_greatsword.animation.json");

	@Override
	public ResourceLocation getModelResource(ArchonPrismGreatswordItem animatable) {
		return MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(ArchonPrismGreatswordItem animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(ArchonPrismGreatswordItem animatable) {
		return ANIMATION;
	}
}


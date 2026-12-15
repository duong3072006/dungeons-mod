package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.BogLordSporeStaffItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * GeckoLib 4 Item Model for {@link BogLordSporeStaffItem}
 * ({@code bog_lord_spore_staff.geo.json}, 4px/u Vanilla-HD diffuse &amp; toxic-emerald emissive).
 */
public class BogLordSporeStaffGeoModel extends GeoModel<BogLordSporeStaffItem> {
	public static final ResourceLocation MODEL =
		ChronicleKeepsMod.id("geo/item/bog_lord_spore_staff.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/item/bog_lord_spore_staff.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/item/bog_lord_spore_staff_emissive.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/item/bog_lord_spore_staff.animation.json");

	@Override
	public ResourceLocation getModelResource(BogLordSporeStaffItem animatable) {
		return MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(BogLordSporeStaffItem animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(BogLordSporeStaffItem animatable) {
		return ANIMATION;
	}
}


package com.chroniclekeeps.weapon.frostdragon.greatsword.client;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseFrostGreatswordItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * GeckoLib 4 Item Model for <b>Hắc Diệm Băng Long Trọng Kiếm</b> ({@code eclipse_frost_greatsword}).
 */
public class EclipseFrostGreatswordGeoModel extends GeoModel<EclipseFrostGreatswordItem> {
	public static final ResourceLocation MODEL =
		ChronicleKeepsMod.id("geo/item/eclipse_frost_greatsword.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/item/eclipse_frost_greatsword.png");
	public static final ResourceLocation GLOWMASK =
		ChronicleKeepsMod.id("textures/item/eclipse_frost_greatsword_glowmask.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/item/eclipse_frost_greatsword.animation.json");

	@Override
	public ResourceLocation getModelResource(EclipseFrostGreatswordItem animatable) {
		return MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(EclipseFrostGreatswordItem animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(EclipseFrostGreatswordItem animatable) {
		return ANIMATION;
	}
}

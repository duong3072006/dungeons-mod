package com.chroniclekeeps.weapon.frostdragon.blade.client;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.weapon.frostdragon.blade.FrostDragonBladeItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class FrostDragonBladeGeoModel extends GeoModel<FrostDragonBladeItem> {
	public static final ResourceLocation MODEL =
		ChronicleKeepsMod.id("geo/item/frost_dragon_blade.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/item/frost_dragon_blade.png");
	public static final ResourceLocation GLOWMASK =
		ChronicleKeepsMod.id("textures/item/frost_dragon_blade_glowmask.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/item/frost_dragon_blade.animation.json");

	@Override public ResourceLocation getModelResource(FrostDragonBladeItem animatable) { return MODEL; }
	@Override public ResourceLocation getTextureResource(FrostDragonBladeItem animatable) { return TEXTURE; }
	@Override public ResourceLocation getAnimationResource(FrostDragonBladeItem animatable) { return ANIMATION; }
}

package com.chroniclekeeps.weapon.claw.dravens_claw.client;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.weapon.claw.dravens_claw.DravensClawItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class DravensClawGeoModel extends GeoModel<DravensClawItem> {
	public static final ResourceLocation MODEL =
		ChronicleKeepsMod.id("geo/item/dravens_claw.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/item/dravens_claw.png");
	public static final ResourceLocation GLOWMASK =
		ChronicleKeepsMod.id("textures/item/dravens_claw_glowmask.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/item/dravens_claw.animation.json");

	@Override public ResourceLocation getModelResource(DravensClawItem animatable) { return MODEL; }
	@Override public ResourceLocation getTextureResource(DravensClawItem animatable) { return TEXTURE; }
	@Override public ResourceLocation getAnimationResource(DravensClawItem animatable) { return ANIMATION; }
}

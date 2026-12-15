package com.chroniclekeeps.weapon.frostdragon.greatsword.client;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseIceSpikeEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class EclipseIceSpikeGeoModel extends GeoModel<EclipseIceSpikeEntity> {
	public static final ResourceLocation MODEL =
		ChronicleKeepsMod.id("geo/entity/eclipse_ice_spike.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/entity/eclipse_ice_spike.png");
	public static final ResourceLocation GLOWMASK =
		ChronicleKeepsMod.id("textures/entity/eclipse_ice_spike_glowmask.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/entity/eclipse_ice_spike.animation.json");

	@Override public ResourceLocation getModelResource(EclipseIceSpikeEntity animatable) { return MODEL; }
	@Override public ResourceLocation getTextureResource(EclipseIceSpikeEntity animatable) { return TEXTURE; }
	@Override public ResourceLocation getAnimationResource(EclipseIceSpikeEntity animatable) { return ANIMATION; }
}

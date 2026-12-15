package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.WarpedVoidMantisRiftSlashEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * Client-only GeckoLib 4 {@link GeoModel} for {@link WarpedVoidMantisRiftSlashEntity}
 * (3D Void-Mantis Space-Rift Crescent Slash + 8 floating non-emissive obsidian-iron &amp; chitin shards).
 */
public class WarpedVoidMantisRiftSlashGeoModel extends GeoModel<WarpedVoidMantisRiftSlashEntity> {
	public static final ResourceLocation MODEL =
		ChronicleKeepsMod.id("geo/entity/warped_void_mantis_rift_slash.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/entity/warped_void_mantis_rift_slash.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/warped_void_mantis_rift_slash_glowmask.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/entity/warped_void_mantis_rift_slash.animation.json");

	@Override
	public ResourceLocation getModelResource(WarpedVoidMantisRiftSlashEntity animatable) {
		return MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(WarpedVoidMantisRiftSlashEntity animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(WarpedVoidMantisRiftSlashEntity animatable) {
		return ANIMATION;
	}

	@Override
	public RenderType getRenderType(WarpedVoidMantisRiftSlashEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


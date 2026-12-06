package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.AbyssalAnchorProjectileEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * GeckoLib 4 GeoModel for {@link AbyssalAnchorProjectileEntity}:
 * renders the exact 1:1 3D Runed Anchor Greataxe sharing the Colossus's {@code 256×256} atlas &amp; emissive glowmask.
 */
public class AbyssalAnchorProjectileGeoModel extends GeoModel<AbyssalAnchorProjectileEntity> {
	private static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/abyssal_anchor_projectile.geo.json");
	private static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/abyssal_anchor_colossus/abyssal_anchor_colossus.png");
	private static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/entity/abyssal_anchor_projectile.animation.json");

	@Override
	public ResourceLocation getModelResource(AbyssalAnchorProjectileEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(AbyssalAnchorProjectileEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(AbyssalAnchorProjectileEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(AbyssalAnchorProjectileEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


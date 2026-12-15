package com.chroniclekeeps.client.model;

import com.chroniclekeeps.entity.InfernalCentaurTridentProjectileEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * Client-only GeckoLib 4 {@link GeoModel} for {@link InfernalCentaurTridentProjectileEntity},
 * directly reusing the sharp 1:1 3D war-trident model, 2X texture, and selective night {@code _glowmask.png}.
 */
public class InfernalCentaurTridentProjectileGeoModel extends GeoModel<InfernalCentaurTridentProjectileEntity> {
	@Override
	public ResourceLocation getModelResource(InfernalCentaurTridentProjectileEntity animatable) {
		return InfernalCentaurTridentItemGeoModel.MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(InfernalCentaurTridentProjectileEntity animatable) {
		return InfernalCentaurTridentItemGeoModel.TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(InfernalCentaurTridentProjectileEntity animatable) {
		return InfernalCentaurTridentItemGeoModel.ANIMATION;
	}

	@Override
	public RenderType getRenderType(InfernalCentaurTridentProjectileEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


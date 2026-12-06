package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.SakuraDragonProjectileEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * GeckoLib 4 GeoModel for {@link SakuraDragonProjectileEntity} ({@code chroniclekeeps:sakura_dragon_projectile}),
 * rendered with {@link RenderType#entityTranslucentEmissive} for luminous full-bright spirit energy in darkness.
 */
public class SakuraDragonGeoModel extends GeoModel<SakuraDragonProjectileEntity> {
	private static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/sakura_dragon_head.geo.json");
	private static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/sakura_dragon_head.png");
	private static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/entity/sakura_dragon_head.animation.json");

	@Override
	public ResourceLocation getModelResource(SakuraDragonProjectileEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(SakuraDragonProjectileEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(SakuraDragonProjectileEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(SakuraDragonProjectileEntity animatable, ResourceLocation texture) {
		return RenderType.entityTranslucentEmissive(texture);
	}
}


package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.InfernalCentaurTridentItem;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * Client-only GeckoLib 4 {@link GeoModel} for {@link InfernalCentaurTridentItem}
 * (3D Bastion Blackstone, Antique Piglin Gold Furnace, Twin Crimson Banners &amp; Molten 3-Prong War-Trident).
 */
public class InfernalCentaurTridentItemGeoModel extends GeoModel<InfernalCentaurTridentItem> {
	public static final ResourceLocation MODEL =
		ChronicleKeepsMod.id("geo/item/infernal_centaur_trident.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/item/infernal_centaur_trident.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/item/infernal_centaur_trident_glowmask.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/item/infernal_centaur_trident.animation.json");

	@Override
	public ResourceLocation getModelResource(InfernalCentaurTridentItem animatable) {
		return MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(InfernalCentaurTridentItem animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(InfernalCentaurTridentItem animatable) {
		return ANIMATION;
	}

	@Override
	public RenderType getRenderType(InfernalCentaurTridentItem animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


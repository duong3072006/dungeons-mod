package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.AnubisJudgmentKhopeshItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * GeckoLib 4 Item Model for {@link AnubisJudgmentKhopeshItem}
 * ({@code anubis_judgment_khopesh.geo.json}, 2x Vanilla-HD diffuse &amp; Soul Emerald emissive).
 */
public class AnubisJudgmentKhopeshGeoModel extends GeoModel<AnubisJudgmentKhopeshItem> {
	public static final ResourceLocation MODEL =
		ChronicleKeepsMod.id("geo/item/anubis_judgment_khopesh.geo.json");
	public static final ResourceLocation TEXTURE =
		ChronicleKeepsMod.id("textures/item/anubis_judgment_khopesh.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/item/anubis_judgment_khopesh_emissive.png");
	public static final ResourceLocation ANIMATION =
		ChronicleKeepsMod.id("animations/item/anubis_judgment_khopesh.animation.json");

	@Override
	public ResourceLocation getModelResource(AnubisJudgmentKhopeshItem animatable) {
		return MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(AnubisJudgmentKhopeshItem animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(AnubisJudgmentKhopeshItem animatable) {
		return ANIMATION;
	}
}


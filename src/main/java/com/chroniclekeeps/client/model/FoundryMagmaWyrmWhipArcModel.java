package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.FoundryMagmaWyrmWhipArcEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * Client-only GeckoLib 4 {@link GeoModel} for {@link FoundryMagmaWyrmWhipArcEntity}.
 */
public class FoundryMagmaWyrmWhipArcModel extends GeoModel<FoundryMagmaWyrmWhipArcEntity> {
	public static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/foundry_magma_wyrm_whip_arc.geo.json");
	public static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/foundry_magma_wyrm_whip_arc.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/foundry_magma_wyrm_whip_arc_glowmask.png");
	public static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/entity/foundry_magma_wyrm_whip_arc.animation.json");

	@Override
	public ResourceLocation getModelResource(FoundryMagmaWyrmWhipArcEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(FoundryMagmaWyrmWhipArcEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(FoundryMagmaWyrmWhipArcEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(FoundryMagmaWyrmWhipArcEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}
}


package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.HollowStagCloneEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * GeckoLib 4 GeoModel for {@code chroniclekeeps:hollow_stag_clone}.
 *
 * <p>Reuses 100% of {@code hollow_stag.geo.json}, {@code hollow_stag.png}, and
 * {@code hollow_stag.animation.json} using {@link RenderType#entityTranslucent(ResourceLocation)}
 * for a ghostly dark shadow silhouette while preserving clamped head tracking.</p>
 */
public class HollowStagCloneGeoModel extends GeoModel<HollowStagCloneEntity> {
	private static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/hollow_stag.geo.json");
	private static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/hollow_stag/hollow_stag.png");
	private static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/entity/hollow_stag.animation.json");

	@Override
	public ResourceLocation getModelResource(HollowStagCloneEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(HollowStagCloneEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(HollowStagCloneEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(HollowStagCloneEntity animatable, ResourceLocation texture) {
		return RenderType.entityTranslucent(texture);
	}

	@Override
	public void setCustomAnimations(
		HollowStagCloneEntity animatable,
		long instanceId,
		AnimationState<HollowStagCloneEntity> animationState
	) {
		super.setCustomAnimations(animatable, instanceId, animationState);
		EntityModelData modelData = animationState.getData(DataTickets.ENTITY_MODEL_DATA);
		if (modelData == null) {
			return;
		}
		GeoBone head = this.getAnimationProcessor().getBone("head");
		if (head == null) {
			return;
		}
		float clampedYaw = Mth.clamp(Mth.wrapDegrees(modelData.netHeadYaw()), -50.0f, 50.0f);
		float clampedPitch = Mth.clamp(Mth.wrapDegrees(modelData.headPitch()), -30.0f, 30.0f);
		head.setRotY(head.getInitialSnapshot().getRotY() + clampedYaw * Mth.DEG_TO_RAD);
		head.setRotX(head.getInitialSnapshot().getRotX() + clampedPitch * Mth.DEG_TO_RAD);
	}
}


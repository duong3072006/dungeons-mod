package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.FoundryMagmaWyrmEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * GeckoLib 4 GeoModel for Hỏa Long Trùng Bazan ({@code chroniclekeeps:foundry_magma_wyrm}).
 * Live-tracks {@code head} ({@code yaw [-40°, +40°]}, {@code pitch [-25°, +25°]}) while
 * {@code foundry_magma_wyrm.animation.json} keeps strictly ZERO keyframes on {@code head}.
 */
public class FoundryMagmaWyrmGeoModel extends GeoModel<FoundryMagmaWyrmEntity> {
	private static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/foundry_magma_wyrm.geo.json");
	private static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/foundry_magma_wyrm.png");
	private static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/foundry_magma_wyrm.animation.json");

	@Override
	public ResourceLocation getModelResource(FoundryMagmaWyrmEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(FoundryMagmaWyrmEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(FoundryMagmaWyrmEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(FoundryMagmaWyrmEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void setCustomAnimations(
		FoundryMagmaWyrmEntity animatable,
		long instanceId,
		AnimationState<FoundryMagmaWyrmEntity> animationState
	) {
		super.setCustomAnimations(animatable, instanceId, animationState);
		if (animatable.isDeadOrDying() || animatable.isSubmerged()) {
			return;
		}
		EntityModelData modelData = animationState.getData(DataTickets.ENTITY_MODEL_DATA);
		if (modelData == null) {
			return;
		}
		GeoBone head = this.getAnimationProcessor().getBone("head");
		if (head == null) {
			return;
		}
		float clampedYaw = Mth.clamp(Mth.wrapDegrees(modelData.netHeadYaw()), -40.0f, 40.0f);
		float clampedPitch = Mth.clamp(Mth.wrapDegrees(modelData.headPitch()), -25.0f, 25.0f);
		head.setRotY(head.getInitialSnapshot().getRotY() + clampedYaw * Mth.DEG_TO_RAD);
		head.setRotX(head.getInitialSnapshot().getRotX() + clampedPitch * Mth.DEG_TO_RAD);
	}
}


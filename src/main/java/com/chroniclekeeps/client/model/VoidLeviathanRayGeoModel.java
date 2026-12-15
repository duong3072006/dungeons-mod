package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.VoidLeviathanRayEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * GeckoLib 4 GeoModel for Hải Quỷ Tinh Không Thành Trì ({@code chroniclekeeps:void_leviathan_ray}).
 * Live-tracks {@code head} ({@code yaw [-45°, +45°]}, {@code pitch [-25°, +25°]}) while
 * {@code void_leviathan_ray.animation.json} keeps strictly ZERO keyframes on {@code head}.
 */
public class VoidLeviathanRayGeoModel extends GeoModel<VoidLeviathanRayEntity> {
	private static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/void_leviathan_ray.geo.json");
	private static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/void_leviathan_ray.png");
	private static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/void_leviathan_ray.animation.json");

	@Override
	public ResourceLocation getModelResource(VoidLeviathanRayEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(VoidLeviathanRayEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(VoidLeviathanRayEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(VoidLeviathanRayEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void setCustomAnimations(
		VoidLeviathanRayEntity animatable,
		long instanceId,
		AnimationState<VoidLeviathanRayEntity> animationState
	) {
		super.setCustomAnimations(animatable, instanceId, animationState);
		if (animatable.isDeadOrDying()) {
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
		float clampedYaw = Mth.clamp(Mth.wrapDegrees(modelData.netHeadYaw()), -45.0f, 45.0f);
		float clampedPitch = Mth.clamp(Mth.wrapDegrees(modelData.headPitch()), -25.0f, 25.0f);
		head.setRotY(head.getInitialSnapshot().getRotY() + clampedYaw * Mth.DEG_TO_RAD);
		head.setRotX(head.getInitialSnapshot().getRotX() + clampedPitch * Mth.DEG_TO_RAD);
	}
}


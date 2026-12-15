package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.BastionCentaurEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * GeckoLib 4 GeoModel for Chiến Thần Nhân Mã Hỏa Ngục ({@code chroniclekeeps:bastion_centaur}).
 * Live-tracks {@code head} ({@code yaw [-45°, +45°]}, {@code pitch [-25°, +25°]}) while
 * {@code bastion_centaur.animation.json} keeps strictly ZERO keyframes on {@code head}.
 */
public class BastionCentaurGeoModel extends GeoModel<BastionCentaurEntity> {
	private static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/bastion_centaur.geo.json");
	private static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/bastion_centaur.png");
	private static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/bastion_centaur.animation.json");

	@Override
	public ResourceLocation getModelResource(BastionCentaurEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(BastionCentaurEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(BastionCentaurEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(BastionCentaurEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void setCustomAnimations(
		BastionCentaurEntity animatable,
		long instanceId,
		AnimationState<BastionCentaurEntity> animationState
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


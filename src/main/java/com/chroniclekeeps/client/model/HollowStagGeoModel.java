package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.HollowStagEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * GeckoLib 4 GeoModel for Quái Thú Sừng Hươu Nguyền Rủa ({@code chroniclekeeps:hollow_stag}).
 *
 * <ul>
 *   <li>Uses {@link RenderType#entityCutoutNoCull} so crossed {@code 0.0}-thick alpha-cutout iron chain
 *       planes and tattered pelt cloak edges render double-sided with crisp pixel-art edges.</li>
 *   <li>Controls {@code head} look-tracking exclusively in Java using {@link Mth#wrapDegrees} and hard
 *       clamping ({@code [-50°, +50°]} yaw, {@code [-30°, +30°]} pitch); zero rotation keyframes exist
 *       on {@code head} inside {@code hollow_stag.animation.json}.</li>
 * </ul>
 */
public class HollowStagGeoModel extends GeoModel<HollowStagEntity> {
	private static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/hollow_stag.geo.json");
	private static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/hollow_stag/hollow_stag.png");
	private static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/entity/hollow_stag.animation.json");

	@Override
	public ResourceLocation getModelResource(HollowStagEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(HollowStagEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(HollowStagEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(HollowStagEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void setCustomAnimations(
		HollowStagEntity animatable,
		long instanceId,
		AnimationState<HollowStagEntity> animationState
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

		float clampedYaw = Mth.clamp(Mth.wrapDegrees(modelData.netHeadYaw()), -50.0f, 50.0f);
		float clampedPitch = Mth.clamp(Mth.wrapDegrees(modelData.headPitch()), -30.0f, 30.0f);

		head.setRotY(head.getInitialSnapshot().getRotY() + clampedYaw * Mth.DEG_TO_RAD);
		head.setRotX(head.getInitialSnapshot().getRotX() + clampedPitch * Mth.DEG_TO_RAD);
	}
}


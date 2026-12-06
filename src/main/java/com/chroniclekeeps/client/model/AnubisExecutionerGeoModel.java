package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.AnubisExecutionerEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * GeckoLib 4 GeoModel for Thần Khuyển Cổ Mộ - Anubis ({@code chroniclekeeps:anubis_executioner}).
 *
 * <ul>
 *   <li>Uses {@link RenderType#entityCutoutNoCull} so pixel-art bandages, Nemes lappets, crimson tabards,
 *       9-ray solar halo, and Khopesh halberd render crisp from every angle.</li>
 *   <li>Hard-clamps {@code head} look-tracking via {@link Mth#wrapDegrees} and {@link Mth#clamp}
 *       ({@code yaw [-45°, +45°]}, {@code pitch [-20°, +20°]}) with ZERO keyframes on {@code head} in animation JSON.</li>
 * </ul>
 */
public class AnubisExecutionerGeoModel extends GeoModel<AnubisExecutionerEntity> {
	private static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/anubis_executioner.geo.json");
	private static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/anubis_executioner/anubis_executioner.png");
	private static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/entity/anubis_executioner.animation.json");

	@Override
	public ResourceLocation getModelResource(AnubisExecutionerEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(AnubisExecutionerEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(AnubisExecutionerEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(AnubisExecutionerEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void setCustomAnimations(
		AnubisExecutionerEntity animatable,
		long instanceId,
		AnimationState<AnubisExecutionerEntity> animationState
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

		float clampedYaw   = Mth.clamp(Mth.wrapDegrees(modelData.netHeadYaw()), -45.0f, 45.0f);
		float clampedPitch = Mth.clamp(Mth.wrapDegrees(modelData.headPitch()),  -20.0f, 20.0f);

		head.setRotY(head.getInitialSnapshot().getRotY() + clampedYaw   * Mth.DEG_TO_RAD);
		head.setRotX(head.getInitialSnapshot().getRotX() + clampedPitch * Mth.DEG_TO_RAD);
	}
}


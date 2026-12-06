package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.GildedScorpionEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * GeckoLib 4 GeoModel for Bọ Cạp Đế Vương Mỏ Vàng ({@code chroniclekeeps:gilded_scorpion}).
 *
 * <ul>
 *   <li>Uses {@link RenderType#entityCutoutNoCull} for crisp nearest-neighbor pixel-art surfaces.</li>
 *   <li>Controls {@code head} look-tracking exclusively in Java using {@link Mth#wrapDegrees} and hard
 *       clamping ({@code yaw [-35°, +35°]}, {@code pitch [-20°, +20°]}); zero rotation keyframes exist
 *       on {@code head} in {@code gilded_scorpion.animation.json}.</li>
 * </ul>
 */
public class GildedScorpionGeoModel extends GeoModel<GildedScorpionEntity> {
	private static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/gilded_scorpion.geo.json");
	private static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/gilded_scorpion/gilded_scorpion.png");
	private static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/entity/gilded_scorpion.animation.json");

	@Override
	public ResourceLocation getModelResource(GildedScorpionEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(GildedScorpionEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(GildedScorpionEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(GildedScorpionEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void setCustomAnimations(
		GildedScorpionEntity animatable,
		long instanceId,
		AnimationState<GildedScorpionEntity> animationState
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

		float clampedYaw = Mth.clamp(Mth.wrapDegrees(modelData.netHeadYaw()), -35.0f, 35.0f);
		float clampedPitch = Mth.clamp(Mth.wrapDegrees(modelData.headPitch()), -20.0f, 20.0f);

		head.setRotY(head.getInitialSnapshot().getRotY() + clampedYaw * Mth.DEG_TO_RAD);
		head.setRotX(head.getInitialSnapshot().getRotX() + clampedPitch * Mth.DEG_TO_RAD);
	}
}


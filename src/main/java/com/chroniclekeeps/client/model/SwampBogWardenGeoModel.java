package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.SwampBogWardenEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * GeckoLib 4 GeoModel for Lĩnh Chúa Đầm Lầy ({@code chroniclekeeps:swamp_bog_warden}).
 *
 * <p>Manages head rotation exclusively in Java across all 4 hydra heads ({@code head_center},
 * {@code head_upper_left}, {@code head_lower_left}, {@code head_right}) using {@link Mth#wrapDegrees}
 * and hard clamping ({@code [-50°, +50°]} yaw, {@code [-30°, +30°]} pitch).</p>
 */
public class SwampBogWardenGeoModel extends GeoModel<SwampBogWardenEntity> {
	private static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/swamp_bog_warden.geo.json");
	private static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/swamp_bog_warden/swamp_bog_warden.png");
	private static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/entity/swamp_bog_warden.animation.json");

	private static final String[] HEAD_BONES = {
		"head_center", "head_upper_left", "head_lower_left", "head_right"
	};

	@Override
	public ResourceLocation getModelResource(SwampBogWardenEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(SwampBogWardenEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(SwampBogWardenEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(SwampBogWardenEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void setCustomAnimations(SwampBogWardenEntity animatable, long instanceId, AnimationState<SwampBogWardenEntity> animationState) {
		super.setCustomAnimations(animatable, instanceId, animationState);
		if (animatable.isDeadOrDying()) {
			return;
		}

		EntityModelData modelData = animationState.getData(DataTickets.ENTITY_MODEL_DATA);
		if (modelData == null) {
			return;
		}

		float clampedYaw = Mth.clamp(Mth.wrapDegrees(modelData.netHeadYaw()), -50.0f, 50.0f);
		float clampedPitch = Mth.clamp(Mth.wrapDegrees(modelData.headPitch()), -30.0f, 30.0f);

		float[] headWeights = {1.0f, 0.55f, 0.50f, 0.75f};
		for (int i = 0; i < HEAD_BONES.length; i++) {
			GeoBone head = this.getAnimationProcessor().getBone(HEAD_BONES[i]);
			if (head == null) {
				continue;
			}
			// Primary crown head tracks at 100%, angled flanking heads track smoothly without shoulder clipping
			float weight = headWeights[i];
			float yawRad = Mth.clamp(clampedYaw * weight, -50.0f, 50.0f) * Mth.DEG_TO_RAD;
			float pitchRad = Mth.clamp(clampedPitch * weight, -30.0f, 30.0f) * Mth.DEG_TO_RAD;

			head.setRotY(head.getInitialSnapshot().getRotY() + yawRad);
			head.setRotX(head.getInitialSnapshot().getRotX() + pitchRad);
		}
	}
}


package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.CherryShogunEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * GeckoLib 4 GeoModel for Tướng Quân Anh Đào Cổ Tự ({@code chroniclekeeps:cherry_shogun}).
 *
 * <ul>
 *   <li>Uses {@link RenderType#entityCutoutNoCull} for crisp nearest-neighbor hard-pixel armor &amp; cherry blossoms.</li>
 *   <li>Controls {@code head} look-tracking exclusively in Java using {@link Mth#wrapDegrees} and hard
 *       clamping ({@code yaw [-45°, +45°]}, {@code pitch [-25°, +25°]}); zero rotation keyframes exist
 *       on {@code head} in {@code cherry_shogun.animation.json}.</li>
 * </ul>
 */
public class CherryShogunGeoModel extends GeoModel<CherryShogunEntity> {
	private static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/cherry_shogun.geo.json");
	private static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/cherry_shogun/cherry_shogun.png");
	private static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/entity/cherry_shogun.animation.json");

	@Override
	public ResourceLocation getModelResource(CherryShogunEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(CherryShogunEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(CherryShogunEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(CherryShogunEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void setCustomAnimations(
		CherryShogunEntity animatable,
		long instanceId,
		AnimationState<CherryShogunEntity> animationState
	) {
		super.setCustomAnimations(animatable, instanceId, animationState);

		// Guarantee STRICTLY ONE Odachi visible across all 4 sword states AND Skill 5 (Sakura Dragon Iaijutsu)!
		GeoBone drawnBlade = this.getAnimationProcessor().getBone("odachi_root");
		GeoBone sheathedHilt = this.getAnimationProcessor().getBone("odachi_sheathed_hilt");
		boolean showSheathed = animatable.isSwordInScabbard();
		if (drawnBlade != null) {
			drawnBlade.setHidden(showSheathed);
		}
		if (sheathedHilt != null) {
			sheathedHilt.setHidden(!showSheathed);
		}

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


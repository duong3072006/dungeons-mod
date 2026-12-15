package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.CryptMawSoulHoundEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * Client-only GeckoLib 4 {@link GeoModel} for Hắc Khuyển Hồn Hỏa ({@code chroniclekeeps:crypt_maw_soul_hound}).
 * Live-tracks {@code head} ({@code yaw [-42°, +42°]}, {@code pitch [-22°, +22°]}) while
 * {@code crypt_maw_soul_hound.animation.json} maintains ZERO keyframes on {@code head}.
 */
public class CryptMawSoulHoundGeoModel extends GeoModel<CryptMawSoulHoundEntity> {
	public static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/crypt_maw_soul_hound.geo.json");
	public static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/crypt_maw_soul_hound.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/crypt_maw_soul_hound_glowmask.png");
	public static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/entity/crypt_maw_soul_hound.animation.json");

	@Override
	public ResourceLocation getModelResource(CryptMawSoulHoundEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(CryptMawSoulHoundEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(CryptMawSoulHoundEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(CryptMawSoulHoundEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void setCustomAnimations(
		CryptMawSoulHoundEntity animatable,
		long instanceId,
		AnimationState<CryptMawSoulHoundEntity> animationState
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
		float clampedYaw = Mth.clamp(Mth.wrapDegrees(modelData.netHeadYaw()), -42.0f, 42.0f);
		float clampedPitch = Mth.clamp(Mth.wrapDegrees(modelData.headPitch()), -22.0f, 22.0f);
		head.setRotY(head.getInitialSnapshot().getRotY() + clampedYaw * Mth.DEG_TO_RAD);
		head.setRotX(head.getInitialSnapshot().getRotX() + clampedPitch * Mth.DEG_TO_RAD);
	}
}


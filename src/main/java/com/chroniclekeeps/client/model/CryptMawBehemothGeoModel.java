package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.CryptMawBehemothEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * GeckoLib 4 GeoModel for Hắc Khuyển Cổ Mộ ({@code chroniclekeeps:crypt_maw_behemoth}).
 * Live-tracks {@code head} ({@code yaw [-48°, +48°]}, {@code pitch [-25°, +25°]}) while
 * {@code crypt_maw_behemoth.animation.json} keeps ZERO keyframes on {@code head}.
 */
public class CryptMawBehemothGeoModel extends GeoModel<CryptMawBehemothEntity> {
	private static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/crypt_maw_behemoth.geo.json");
	private static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/crypt_maw_behemoth.png");
	private static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/crypt_maw_behemoth.animation.json");

	@Override
	public ResourceLocation getModelResource(CryptMawBehemothEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(CryptMawBehemothEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(CryptMawBehemothEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(CryptMawBehemothEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void setCustomAnimations(
		CryptMawBehemothEntity animatable,
		long instanceId,
		AnimationState<CryptMawBehemothEntity> animationState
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
		float clampedYaw = Mth.clamp(Mth.wrapDegrees(modelData.netHeadYaw()), -48.0f, 48.0f);
		float clampedPitch = Mth.clamp(Mth.wrapDegrees(modelData.headPitch()), -25.0f, 25.0f);
		head.setRotY(head.getInitialSnapshot().getRotY() + clampedYaw * Mth.DEG_TO_RAD);
		head.setRotX(head.getInitialSnapshot().getRotX() + clampedPitch * Mth.DEG_TO_RAD);
	}
}


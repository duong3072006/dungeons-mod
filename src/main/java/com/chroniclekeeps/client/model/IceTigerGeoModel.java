package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.Monster;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * GeckoLib 4 GeoModel for Bạch Hổ Băng Giá ({@code chroniclekeeps:ice_tiger_boss})
 * and Hổ Băng Con ({@code chroniclekeeps:frost_cub}).
 *
 * <p>Binds the 1:1 4-view Bedrock geometry ({@code geo/entity/ice_tiger_boss.geo.json}),
 * 512x512 arctic-white HD snow-tiger texture ({@code textures/entity/ice_tiger_boss/ice_tiger_boss.png}
 * + automatic {@code _glowmask.png} emissive pass via {@code AutoGlowingGeoLayer}),
 * and smooth biological keyframe animations ({@code animations/entity/ice_tiger.animation.json}).</p>
 */
public class IceTigerGeoModel<T extends Monster & GeoEntity> extends GeoModel<T> {
	private static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/ice_tiger_boss.geo.json");
	private static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/ice_tiger_boss/ice_tiger_boss.png");
	private static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/entity/ice_tiger.animation.json");

	@Override
	public ResourceLocation getModelResource(T animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(T animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(T animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(T animatable, ResourceLocation texture) {
		return RenderType.entityTranslucent(texture);
	}

	private static final float MAX_HEAD_YAW_RAD   = 50.0f * Mth.DEG_TO_RAD;
	private static final float MAX_HEAD_PITCH_RAD = 30.0f * Mth.DEG_TO_RAD;

	@Override
	public void setCustomAnimations(T animatable, long instanceId, AnimationState<T> animationState) {
		super.setCustomAnimations(animatable, instanceId, animationState);
		if (animatable.isDeadOrDying()) {
			return;
		}

		GeoBone head = this.getAnimationProcessor().getBone("head");
		if (head != null) {
			EntityModelData modelData = animationState.getData(DataTickets.ENTITY_MODEL_DATA);
			if (modelData != null) {
				float netHeadYaw = Mth.wrapDegrees(modelData.netHeadYaw());
				float clampedHeadYaw = Mth.clamp(netHeadYaw, -50.0f, 50.0f);
				float clampedHeadPitch = Mth.clamp(Mth.wrapDegrees(modelData.headPitch()), -30.0f, 30.0f);

				float baseY = head.getInitialSnapshot().getRotY();
				float baseX = head.getInitialSnapshot().getRotX();
				float animDeltaY = head.getRotY() - baseY;
				float animDeltaX = head.getRotX() - baseX;

				float finalDeltaY = Mth.clamp(animDeltaY + clampedHeadYaw * Mth.DEG_TO_RAD, -MAX_HEAD_YAW_RAD, MAX_HEAD_YAW_RAD);
				float finalDeltaX = Mth.clamp(animDeltaX + clampedHeadPitch * Mth.DEG_TO_RAD, -MAX_HEAD_PITCH_RAD, MAX_HEAD_PITCH_RAD);
				head.setRotY(baseY + finalDeltaY);
				head.setRotX(baseX + finalDeltaX);
			}
		}
	}
}


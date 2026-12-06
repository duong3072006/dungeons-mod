package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.JungleSentinelEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * GeckoLib 4 GeoModel for Thạch Thần Rừng Già ({@code chroniclekeeps:jungle_sentinel}).
 *
 * <p>Binds the 1:1 6-view Bedrock geometry ({@code geo/entity/jungle_sentinel.geo.json}),
 * 512x512 ancient Mayan limestone/moss texture ({@code textures/entity/jungle_sentinel/jungle_sentinel.png}
 * + automatic {@code _glowmask.png} emissive pass illuminating strictly the #00FF88 emerald eyes and chest rune),
 * and keyframe combat animations ({@code animations/entity/jungle_sentinel.animation.json}).</p>
 */
public class JungleSentinelGeoModel extends GeoModel<JungleSentinelEntity> {
	private static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/jungle_sentinel.geo.json");
	private static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/jungle_sentinel/jungle_sentinel.png");
	private static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/entity/jungle_sentinel.animation.json");

	@Override
	public ResourceLocation getModelResource(JungleSentinelEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(JungleSentinelEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(JungleSentinelEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(JungleSentinelEntity animatable, ResourceLocation texture) {
		return RenderType.entityTranslucent(texture);
	}

	private static final float MAX_HEAD_YAW_RAD   = 50.0f * Mth.DEG_TO_RAD;
	private static final float MAX_HEAD_PITCH_RAD = 30.0f * Mth.DEG_TO_RAD;

	@Override
	public void setCustomAnimations(JungleSentinelEntity animatable, long instanceId, AnimationState<JungleSentinelEntity> animationState) {
		super.setCustomAnimations(animatable, instanceId, animationState);

		// Toggle held_boulder bone visibility strictly synced with boulder_throw lift/hold phase
		GeoBone heldBoulder = this.getAnimationProcessor().getBone("held_boulder");
		if (heldBoulder != null) {
			heldBoulder.setHidden(!animatable.isHoldingBoulder() || animatable.isDeadOrDying());
		}

		if (animatable.isDeadOrDying()) {
			return;
		}

		// Exclusive Java head-rotation management (0 head keyframes in animation JSON!):
		// Wraps degrees into [-180, +180] and strictly clamps Yaw [-50°, +50°], Pitch [-30°, +30°].
		GeoBone head = this.getAnimationProcessor().getBone("head");
		if (head != null) {
			EntityModelData modelData = animationState.getData(DataTickets.ENTITY_MODEL_DATA);
			if (modelData != null) {
				float netHeadYaw = Mth.wrapDegrees(modelData.netHeadYaw());
				float clampedHeadYaw = Mth.clamp(netHeadYaw, -50.0f, 50.0f);
				float clampedHeadPitch = Mth.clamp(Mth.wrapDegrees(modelData.headPitch()), -30.0f, 30.0f);

				float baseY = head.getInitialSnapshot().getRotY();
				float baseX = head.getInitialSnapshot().getRotX();
				head.setRotY(baseY + clampedHeadYaw * Mth.DEG_TO_RAD);
				head.setRotX(baseX + clampedHeadPitch * Mth.DEG_TO_RAD);
			}
		}
	}
}


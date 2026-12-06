package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.AbyssalAnchorColossusEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * GeckoLib 4 GeoModel for Khôi Lỗi Mỏ Neo Biển Sâu ({@code chroniclekeeps:abyssal_anchor_colossus}).
 *
 * <ul>
 *   <li>Uses {@link RenderType#entityCutoutNoCull} so all alpha-cutout pink &amp; blue coral clusters and
 *       crisp nearest-neighbor pixel-art armor render razor-sharp from both sides.</li>
 *   <li>Dynamically toggles {@code anchor_greataxe.setHidden(animatable.isAnchorThrown())} during Skill 2
 *       so strictly ONE Runed Anchor Greataxe ever renders in the world at a time.</li>
 *   <li>Hard-clamps {@code head} look-tracking via {@link Mth#wrapDegrees} and {@link Mth#clamp}
 *       ({@code yaw [-45°, +45°]}, {@code pitch [-20°, +20°]}) with zero head keyframes in animation JSON.</li>
 * </ul>
 */
public class AbyssalAnchorColossusGeoModel extends GeoModel<AbyssalAnchorColossusEntity> {
	private static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/entity/abyssal_anchor_colossus.geo.json");
	private static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/entity/abyssal_anchor_colossus/abyssal_anchor_colossus.png");
	private static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/entity/abyssal_anchor_colossus.animation.json");

	@Override
	public ResourceLocation getModelResource(AbyssalAnchorColossusEntity animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(AbyssalAnchorColossusEntity animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(AbyssalAnchorColossusEntity animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(AbyssalAnchorColossusEntity animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void setCustomAnimations(
		AbyssalAnchorColossusEntity animatable,
		long instanceId,
		AnimationState<AbyssalAnchorColossusEntity> animationState
	) {
		super.setCustomAnimations(animatable, instanceId, animationState);

		// Guarantee ZERO duplicate Anchor Greataxe while Skill 2 (Abyssal Chain Harpoon) is in flight!
		GeoBone anchorAxe = this.getAnimationProcessor().getBone("anchor_greataxe");
		if (anchorAxe != null) {
			anchorAxe.setHidden(animatable.isAnchorThrown());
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

		float clampedYaw   = Mth.clamp(Mth.wrapDegrees(modelData.netHeadYaw()), -45.0f, 45.0f);
		float clampedPitch = Mth.clamp(Mth.wrapDegrees(modelData.headPitch()),  -20.0f, 20.0f);

		head.setRotY(head.getInitialSnapshot().getRotY() + clampedYaw   * Mth.DEG_TO_RAD);
		head.setRotX(head.getInitialSnapshot().getRotX() + clampedPitch * Mth.DEG_TO_RAD);
	}
}


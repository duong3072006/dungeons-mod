package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.GauntletEffectsClient;
import com.chroniclekeeps.item.SentinelGauntletsItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Third-Person Player Feature Renderer locking {@code sentinel_gauntlet_right.geo.json} and
 * {@code sentinel_gauntlet_left.geo.json} coaxially around the player's forearms &amp; fists:
 * <ul>
 *   <li>Holding {@link SentinelGauntletsItem} in Main Hand with empty Offhand automatically wraps BOTH arms!</li>
 *   <li>Holding in Offhand (while Main Hand holds something else) wraps strictly the Offhand arm!</li>
 *   <li>Zero floating offset: aligned directly to {@link PlayerModel#rightArm} &amp; {@link PlayerModel#leftArm} pivots!</li>
 * </ul>
 */
public class SentinelGauntletsFeatureRenderer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
	public SentinelGauntletsFeatureRenderer(
		RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent
	) {
		super(parent);
	}

	@Override
	public void render(
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight,
		AbstractClientPlayer player,
		float limbSwing,
		float limbSwingAmount,
		float partialTick,
		float ageInTicks,
		float netHeadYaw,
		float headPitch
	) {
		if (player == null || player.isInvisible() || player.isSpectator()) {
			return;
		}

		ItemStack mainStack = player.getMainHandItem();
		ItemStack offStack = player.getOffhandItem();
		boolean mainIsGauntlet = mainStack.getItem() instanceof SentinelGauntletsItem;
		boolean offIsGauntlet = offStack.getItem() instanceof SentinelGauntletsItem;
		if (!mainIsGauntlet && !offIsGauntlet) {
			return;
		}

		boolean mainIsRight = player.getMainArm() == HumanoidArm.RIGHT;
		boolean renderRight;
		boolean renderLeft;
		ItemStack renderStack;

		if (mainIsGauntlet && offStack.isEmpty()) {
			// Single item in Main Hand with empty Offhand -> wear BOTH symmetrical Gauntlets!
			renderRight = true;
			renderLeft = true;
			renderStack = mainStack;
		} else if (mainIsGauntlet) {
			renderRight = mainIsRight;
			renderLeft = !mainIsRight;
			renderStack = mainStack;
		} else {
			// Held only in Offhand -> wear single matching Offhand gauntlet!
			renderRight = !mainIsRight;
			renderLeft = mainIsRight;
			renderStack = offStack;
		}

		float slamP = GauntletEffectsClient.getSlamProgress(player, partialTick);
		float slamPitchOffset = computeSlamArmPitch(slamP);
		boolean slimArms = player.getSkin().model() == PlayerSkin.Model.SLIM;

		if (renderRight) {
			renderAttachedGauntlet(poseStack, bufferSource, packedLight, renderStack, false, slimArms, slamPitchOffset);
		}
		if (renderLeft) {
			renderAttachedGauntlet(poseStack, bufferSource, packedLight, renderStack, true, slimArms, slamPitchOffset);
		}
	}

	private void renderAttachedGauntlet(
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight,
		ItemStack stack,
		boolean leftArm,
		boolean slimArms,
		float slamPitchOffset
	) {
		poseStack.pushPose();
		if (leftArm) {
			this.getParentModel().leftArm.translateAndRotate(poseStack);
		} else {
			this.getParentModel().rightArm.translateAndRotate(poseStack);
		}

		// Optional third-person dual-fist slam punch lift/smash motion
		if (Math.abs(slamPitchOffset) > 0.01f) {
			poseStack.mulPose(Axis.XP.rotationDegrees(slamPitchOffset));
		}

		// Exact 1:1 PlayerModel arm alignment (model is 5.2 x 5.2 x 9.0u centered at Z=0, rendered at scale=1.0f):
		// - Arm runs Y=-2u (shoulder top) to Y=+10u (hand tip).
		// - Placing gauntlet center at Y=+7.0u (+0.4375f) positions cuff opening at Y=+2.5u (mid-arm/elbow,
		//   exposing 4.5u of shoulder & upper bicep cleanly!) and fist front at Y=+11.5u (fully enclosing hand!).
		// - Wide 4px arm center is ±1.0u (±0.0625f) + 0.18u outward bias -> clears torso & cape cleanly!
		// - Slim 3px arm center is ±0.5u (±0.03125f) + 0.15u outward bias -> centered cleanly!
		float armCenterX = slimArms
			? (leftArm ? 0.0406f : -0.0406f)
			: (leftArm ? 0.0735f : -0.0735f);
		poseStack.translate(armCenterX, 0.4375f, 0.0f);

		// Verified exact anatomical alignment:
		// Fingertips (-Z) -> arm DOWN (+Y), Emerald Core (+Y) -> arm OUTER (±X), Thumb -> FORWARD (-Z)!
		poseStack.mulPose(Axis.YP.rotationDegrees(leftArm ? 90.0f : -90.0f));
		poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));

		// Strict 1.0f uniform scale matching Blockbench 16u = 1 block directly (no oversized scaling!)
		poseStack.scale(1.0f, 1.0f, 1.0f);

		SentinelGauntletItemRenderer.getShared().renderCenteredForHand(
			stack,
			leftArm,
			leftArm ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
			poseStack,
			bufferSource,
			packedLight,
			OverlayTexture.NO_OVERLAY
		);
		poseStack.popPose();
	}

	private static float computeSlamArmPitch(float p) {
		if (p < 0.0f) {
			return 0.0f;
		}
		if (p < 0.28f) {
			// Raise both fists high overhead
			float t = p / 0.28f;
			return Mth.lerp(t * t, 0.0f, -125.0f);
		}
		if (p < 0.62f) {
			// Violent downward earth smash!
			float t = (p - 0.28f) / 0.34f;
			return Mth.lerp(1.0f - (1.0f - t) * (1.0f - t), -125.0f, -22.0f);
		}
		float t = (p - 0.62f) / 0.38f;
		return Mth.lerp(t, -22.0f, 0.0f);
	}
}


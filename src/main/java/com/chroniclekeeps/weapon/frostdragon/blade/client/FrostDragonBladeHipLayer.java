package com.chroniclekeeps.weapon.frostdragon.blade.client;

import com.chroniclekeeps.weapon.frostdragon.blade.FrostDragonBladeItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Isolated Left-Hip Sheathed Sprint {@link RenderLayer} for <b>Băng Long Tinh Kiếm</b>
 * ({@link FrostDragonBladeItem}), modeled directly after {@code Damascus Katana}'s hip carry mount.
 *
 * <ul>
 *   <li><b>Zero-Duplicate Lock:</b> Queries the exact same {@link FrostDragonBladePoseController#isHipSheathedSprint}
 *       predicate that hides the main-hand blade inside {@code renderThirdPersonBlade}, guaranteeing strictly
 *       <b>1</b> blade is rendered on any frame across {@code Sprint <-> Idle <-> Guard <-> Combo <-> Skill R/G/V}.</li>
 *   <li><b>Left-Hip Anchor on {@code body}:</b> Hilt points forward-up directly under the player's lowered left hand
 *       ({@code gripToHand <= 0.06b}), pommel stays clear of the torso ({@code Left >= +0.28b}), and the crystal blade
 *       slants cleanly back-down-out-left with tip {@code >= 0.38b} above ground and clear of the left leg.</li>
 * </ul>
 */
public final class FrostDragonBladeHipLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

	public FrostDragonBladeHipLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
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
		if (player.isInvisible() || !FrostDragonBladePoseController.isHipSheathedSprint(player)) {
			return;
		}
		ItemStack mainStack = player.getMainHandItem();
		if (!(mainStack.getItem() instanceof FrostDragonBladeItem)) {
			return;
		}

		// Subtle +-1.5° stride pitch bob strictly IN-PHASE with WeaponPoseBlender's locked leftArm grip
		// so the left fist stays welded 0px onto the black hilt right behind the dragon crossguard!
		float pitchBobDeg = Mth.sin(limbSwing * 0.6662f) * 1.5f * Mth.clamp(limbSwingAmount, 0.0f, 1.0f);

		poseStack.pushPose();
		this.getParentModel().body.translateAndRotate(poseStack);
		// ModelPart body space: +X = player LEFT, +Y = DOWN, -Z = FORWARD, +Z = BACKWARD
		// Waist-height Katana-matched mount: hilt (Y_geo = -2.0) sits dead-center inside leftArm(-34°, +14°, -6°) palm
		// at Up = 0.94b (true waist, NOT thigh!), dragon guard clear of hip, crystal blade slants cleanly back-left (tip Up = +0.60b)!
		poseStack.translate(+0.3669f, +0.5677f, -0.2587f);
		poseStack.mulPose(Axis.YP.rotationDegrees(+4.0f));
		poseStack.mulPose(Axis.XP.rotationDegrees(74.0f + pitchBobDeg));
		poseStack.mulPose(Axis.ZP.rotationDegrees(-6.0f));
		poseStack.scale(
			FrostDragonBladePoseController.THIRD_PERSON_SCALE,
			FrostDragonBladePoseController.THIRD_PERSON_SCALE,
			FrostDragonBladePoseController.THIRD_PERSON_SCALE
		);

		FrostDragonBladeItemRenderer.getShared().renderCenteredAtGrip(
			mainStack,
			ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
			poseStack,
			bufferSource,
			packedLight,
			OverlayTexture.NO_OVERLAY
		);
		poseStack.popPose();
	}
}

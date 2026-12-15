package com.chroniclekeeps.weapon.claw.dravens_claw.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Zero-Allocation Strict Uniform {@code 1:1:1} First-Person Skin-Arm &amp; Sleeve Renderer for
 * <b>Móng Vuốt Draven</b> ({@code chroniclekeeps:dravens_claw}), matched to {@code Damascus Katana}.
 *
 * <ul>
 *   <li><b>Strict Uniform {@code 1:1:1} Scale ({@code 0.68F, 0.68F, 0.68F}):</b> ZERO non-uniform Y-axis
 *       stretching on either the coaxial right forearm or the supporting left arm — every sleeve pixel stays
 *       a true Minecraft square!</li>
 *   <li><b>Snug Coaxial Gauntlet Fit:</b> Right fist seats cleanly inside {@code Hold}, lower forearm wraps
 *       snugly inside {@code Gauntlet} &amp; {@code Back_Cover} ({@code 0.70F}), and compact Katana-depth
 *       framing keeps the rear forearm anchored cleanly off the bottom-right screen edge in 100% of frames.</li>
 *   <li><b>Supporting Left Arm:</b> Strict uniform {@code 0.68F} left arm + {@code leftSleeve} sliding from
 *       {@code (-0.56F, -0.84F, +0.02F)} up to brace the right wrist during {@code Guard} &amp; finishers.</li>
 * </ul>
 */
public final class DravensClawFirstPersonArmRenderer {
	/** Exact Damascus Katana uniform 1:1:1 first-person arm scale (ZERO Y-stretch!). */
	public static final float KATANA_ARM_SCALE = 0.68F;

	private static final float SHOULDER_L_X = -0.56F;
	private static final float SHOULDER_L_Y = -0.84F;
	private static final float SHOULDER_L_Z =  0.02F;

	private static boolean renderingFirstPersonArm = false;

	private static final Quaternionf CLAW_ROT = new Quaternionf();
	private static final Quaternionf ARM_ROT  = new Quaternionf();
	private static final Matrix3f    ARM_MAT3 = new Matrix3f();
	private static final Vector3f    CLAW_FWD   = new Vector3f();
	private static final Vector3f    CLAW_RIGHT = new Vector3f();
	private static final Vector3f    CLAW_UP    = new Vector3f();
	private static final Vector3f    GRIP_CAM   = new Vector3f();
	private static final Vector3f    SHOULDER_L = new Vector3f();
	private static final Vector3f    DELTA_CAM  = new Vector3f();
	private static final Vector3f    UP_HINT    = new Vector3f();
	private static final Vector3f    X_ARM      = new Vector3f();
	private static final Vector3f    Y_ARM      = new Vector3f();
	private static final Vector3f    Z_ARM      = new Vector3f();

	private DravensClawFirstPersonArmRenderer() {}

	public static boolean isRenderingFirstPersonArm() {
		return renderingFirstPersonArm;
	}

	public static void renderGauntletArms(
		LocalPlayer player,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight,
		float fpTx, float fpTy, float fpTz,
		float fpRxDeg, float fpRyDeg, float fpRzDeg,
		float leftHandWeight
	) {
		if (player == null || player.isInvisible()) {
			return;
		}
		EntityRenderer<? super AbstractClientPlayer> rawRenderer =
			Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
		if (!(rawRenderer instanceof PlayerRenderer playerRenderer)) {
			return;
		}

		boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
		PlayerModel<AbstractClientPlayer> pm = playerRenderer.getModel();

		CLAW_ROT.identity()
			.rotateY(fpRyDeg * Mth.DEG_TO_RAD)
			.rotateX(fpRxDeg * Mth.DEG_TO_RAD)
			.rotateZ(fpRzDeg * Mth.DEG_TO_RAD);

		CLAW_FWD.set(0.0F, 0.0F, -1.0F).rotate(CLAW_ROT);
		CLAW_RIGHT.set(1.0F, 0.0F, 0.0F).rotate(CLAW_ROT);
		CLAW_UP.set(0.0F, 1.0F, 0.0F).rotate(CLAW_ROT);

		HumanoidModel.ArmPose savedRightPose = pm.rightArmPose;
		HumanoidModel.ArmPose savedLeftPose  = pm.leftArmPose;
		boolean savedCrouching = pm.crouching;
		float savedSwim = pm.swimAmount;

		renderingFirstPersonArm = true;
		try {
			pm.rightArmPose = HumanoidModel.ArmPose.EMPTY;
			pm.leftArmPose  = HumanoidModel.ArmPose.EMPTY;
			pm.crouching    = false;
			pm.swimAmount   = 0.0F;

			// 1. RIGHT SKIN ARM — strict 1:1:1 uniform scale (0.68F) coaxially nested inside Hold + Gauntlet + Back_Cover!
			pm.rightArm.resetPose();
			pm.rightSleeve.resetPose();

			float rightOffX = slim ? (5.5F / 16.0F) : (6.0F / 16.0F);
			float rightOffY = -11.4F / 16.0F;
			float rightOffZ = -0.32F / 16.0F;

			poseStack.pushPose();
			poseStack.translate(fpTx, fpTy, fpTz);
			poseStack.mulPose(Axis.YP.rotationDegrees(fpRyDeg));
			poseStack.mulPose(Axis.XP.rotationDegrees(fpRxDeg));
			poseStack.mulPose(Axis.ZP.rotationDegrees(fpRzDeg));
			poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
			poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
			poseStack.translate(0.0F, 0.025F, 0.0F);
			// STRICT 1:1:1 UNIFORM SCALE — ZERO Y-stretch!
			poseStack.scale(KATANA_ARM_SCALE, KATANA_ARM_SCALE, KATANA_ARM_SCALE);
			poseStack.translate(rightOffX, rightOffY, rightOffZ);
			playerRenderer.renderRightHand(poseStack, bufferSource, packedLight, player);
			poseStack.popPose();

			// 2. SUPPORTING LEFT ARM — strict 1:1:1 uniform scale (0.68F) sliding from bottom-left corner up to brace wrist
			float lw = Mth.clamp(leftHandWeight, 0.0F, 1.0F);
			if (lw > 0.01F) {
				float retractFrac = 1.0F - DravensClawPoseBlender.easeOutCubic(lw);
				float targetLx = fpTx - CLAW_FWD.x * 0.20F - CLAW_RIGHT.x * 0.08F - CLAW_UP.x * 0.06F;
				float targetLy = fpTy - CLAW_FWD.y * 0.20F - CLAW_RIGHT.y * 0.08F - CLAW_UP.y * 0.06F;
				float targetLz = fpTz - CLAW_FWD.z * 0.20F - CLAW_RIGHT.z * 0.08F - CLAW_UP.z * 0.06F;

				drawUniformSupportLeftArm(
					playerRenderer, player, pm, slim, poseStack, bufferSource, packedLight,
					targetLx, targetLy, targetLz, retractFrac
				);
			}
		} finally {
			pm.rightArmPose = savedRightPose;
			pm.leftArmPose  = savedLeftPose;
			pm.crouching    = savedCrouching;
			pm.swimAmount   = savedSwim;
			renderingFirstPersonArm = false;
		}
	}

	private static void drawUniformSupportLeftArm(
		PlayerRenderer playerRenderer,
		AbstractClientPlayer player,
		PlayerModel<AbstractClientPlayer> pm,
		boolean slim,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight,
		float gx, float gy, float gz,
		float retractFrac
	) {
		if (retractFrac >= 0.99F) {
			return;
		}
		SHOULDER_L.set(SHOULDER_L_X, SHOULDER_L_Y, SHOULDER_L_Z);
		GRIP_CAM.set(gx, gy, gz);

		DELTA_CAM.set(GRIP_CAM).sub(SHOULDER_L);
		float dist = DELTA_CAM.length();
		if (dist < 1.0E-4F) {
			return;
		}
		Y_ARM.set(DELTA_CAM).div(dist);

		float retract = Mth.clamp(retractFrac, 0.0F, 1.0F);
		if (retract > 0.001F) {
			GRIP_CAM.fma(-retract * 0.36F, Y_ARM);
		}

		if (Math.abs(Y_ARM.y) > 0.92F) {
			UP_HINT.set(0.0F, 0.0F, -1.0F);
		} else {
			UP_HINT.set(0.0F, 1.0F, 0.0F);
		}
		X_ARM.set(UP_HINT).cross(Y_ARM).normalize();
		Z_ARM.set(X_ARM).cross(Y_ARM).normalize();

		ARM_MAT3.setColumn(0, X_ARM)
			.setColumn(1, Y_ARM)
			.setColumn(2, Z_ARM)
			.getNormalizedRotation(ARM_ROT);

		float fistOffX = -1.0F * (slim ? (5.5F / 16.0F) : (6.0F / 16.0F));
		float fistOffY = slim ? (-11.0F / 16.0F) : (-10.5F / 16.0F);

		pm.leftArm.resetPose();
		pm.leftSleeve.resetPose();

		poseStack.pushPose();
		poseStack.translate(GRIP_CAM.x, GRIP_CAM.y, GRIP_CAM.z);
		poseStack.mulPose(ARM_ROT);
		// STRICT 1:1:1 UNIFORM SCALE — ZERO Y-stretch!
		poseStack.scale(KATANA_ARM_SCALE, KATANA_ARM_SCALE, KATANA_ARM_SCALE);
		poseStack.translate(fistOffX, fistOffY, 0.0F);
		playerRenderer.renderLeftHand(poseStack, bufferSource, packedLight, player);
		poseStack.popPose();
	}
}

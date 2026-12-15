package com.chroniclekeeps.weapon.frostdragon.greatsword.client;

import com.chroniclekeeps.weapon.frostdragon.WeaponActionTimeline;
import com.chroniclekeeps.weapon.frostdragon.client.FrostWeaponFirstPersonArmRenderer;
import com.chroniclekeeps.weapon.frostdragon.client.WeaponPoseBlender;
import com.chroniclekeeps.weapon.frostdragon.client.WeaponPoseBlender.FpSnapshot;
import com.chroniclekeeps.weapon.frostdragon.client.WeaponPoseBlender.PoseSnapshot;
import com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseFrostGreatswordItem;
import com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseGreatswordStateS2CPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import static com.chroniclekeeps.weapon.frostdragon.client.WeaponPoseBlender.*;

/**
 * Katana-Fluid Heavy Two-Handed Pose &amp; Render Controller for <b>Hắc Diệm Băng Long Trọng Kiếm</b>
 * ({@link EclipseFrostGreatswordItem}).
 *
 * <ul>
 *   <li><b>Combo Follow-Through Hold &amp; Zero-Snap Chaining:</b> Holds Combo 1 (Left), Combo 2 (High-Right),
 *       and Combo 3 (Far-Left) across the {@code 0.90s} window so chaining Combo 1 -&gt; 2 -&gt; 3 -&gt; 4 flows seamlessly
 *       without EVER snapping upright; expires smoothly over 6 ticks via {@code easeInOutCubic}!</li>
 *   <li><b>Preserved Natural {@code Idle} &amp; {@code Sprint}:</b> Low-Right gravity {@code Idle} (48t breathing)
 *       and clamped {@code +16°} {@code Sprint} ({@code pelvisDropY <= 0.84F}) transition cleanly into 2-handed grip in 4 ticks!</li>
 *   <li><b>1:1 Full-Frame F1 &amp; F5 Sync:</b> Locked tick-for-tick to {@link WeaponActionTimeline}.</li>
 * </ul>
 */
public final class EclipseGreatswordPoseController {
	public static final int WEAPON_TAG = 202;
	/** Converted eagle_fang spans 47.41u (-10.21..+37.20) -> 0.745f yields exact ~2.21 blocks! */
	public static final float THIRD_PERSON_SCALE = 0.745f;
	private static final float IDLE_BREATH_OMEGA = Mth.TWO_PI / 48.0f;

	private static final PoseSnapshot TARGET_TP = new PoseSnapshot();
	private static final PoseSnapshot HOLD_SCRATCH = new PoseSnapshot();
	private static final PoseSnapshot IDLE_SCRATCH = new PoseSnapshot();
	private static final FpSnapshot TARGET_FP = new FpSnapshot();

	private EclipseGreatswordPoseController() {}

	public static boolean isWieldingGreatsword(LivingEntity entity) {
		return entity instanceof Player player
			&& player.getMainHandItem().getItem() instanceof EclipseFrostGreatswordItem;
	}

	/**
	 * Computes the smooth whole-body {@code PoseStack} Y-spin (in degrees) applied inside
	 * {@code FrostWeaponPlayerRendererMixin} so the entire player (head + body + jacket + arms + legs + sword)
	 * spins as ONE unified rigid body during Combo 3 (<i>Toàn Phong Trọng Trảm</i>).
	 */
	public static float getWholeBodySpinDeg(Player player, float partialTick) {
		EclipseFrostGreatswordClient.ClientAnimState anim = EclipseFrostGreatswordClient.getAnimState(player.getId());
		if (anim == null || !anim.isActive()) {
			return 0.0f;
		}
		float tTick = anim.exactTick(partialTick);
		if (anim.animId == EclipseGreatswordStateS2CPacket.ANIM_COMBO_3) {
			// 4..13t: continuous easeInOutCubic 0° -> +360° whole-body whirlwind cleave (seamlessly lands at 0° at Tick 13!)
			if (tTick >= 4.0f && tTick < 13.0f) {
				float u = Mth.clamp((tTick - 4.0f) / 9.0f, 0.0f, 1.0f);
				return 360.0f * easeInOutCubic(u);
			}
		}
		return 0.0f;
	}

	// =========================================================================
	// THIRD-PERSON HUMANOID KINEMATICS
	// =========================================================================

	public static void applyThirdPersonPose(
		HumanoidModel<?> model,
		LivingEntity entity,
		float limbSwing,
		float limbSwingAmount,
		float ageInTicks,
		float netHeadYaw,
		float headPitch
	) {
		if (!(entity instanceof Player player) || !isWieldingGreatsword(player)) return;
		if (player.isFallFlying() || player.isSwimming() || player.isAutoSpinAttack()) return;

		float partialTick = ageInTicks - player.tickCount;
		float vanillaRightLegX = model.rightLeg.xRot;
		float vanillaLeftLegX  = model.leftLeg.xRot;

		evaluateTargetPose(player, ageInTicks, partialTick, limbSwing, limbSwingAmount, TARGET_TP);
		PoseSnapshot blended = WeaponPoseBlender.stepThirdPerson(player.getId(), WEAPON_TAG, ageInTicks, TARGET_TP);

		WeaponPoseBlender.applyToHumanoidModel(
			model, blended, netHeadYaw, headPitch, vanillaRightLegX, vanillaLeftLegX, limbSwing, limbSwingAmount
		);
	}

	public static void renderThirdPersonGreatsword(
		HumanoidModel<?> parentModel,
		LivingEntity entity,
		ItemStack stack,
		HumanoidArm arm,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		if (!(entity instanceof Player player)) return;
		PoseSnapshot blended = WeaponPoseBlender.getCurrentThirdPerson(player.getId(), WEAPON_TAG);
		if (blended == null) {
			float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
			float ageInTicks = player.tickCount + partialTick;
			evaluateTargetPose(
				player, ageInTicks, partialTick,
				player.walkAnimation.position(partialTick),
				player.walkAnimation.speed(partialTick),
				TARGET_TP
			);
			blended = WeaponPoseBlender.stepThirdPerson(player.getId(), WEAPON_TAG, ageInTicks, TARGET_TP);
		}

		poseStack.pushPose();
		parentModel.translateToHand(arm, poseStack);
		poseStack.translate(blended.handOffX / 16.0f, blended.handOffY / 16.0f, blended.handOffZ / 16.0f);
		poseStack.mulPose(blended.swordRot);
		poseStack.scale(THIRD_PERSON_SCALE, THIRD_PERSON_SCALE, THIRD_PERSON_SCALE);

		EclipseFrostGreatswordItemRenderer.getShared().renderCenteredAtGrip(
			stack,
			ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
			poseStack,
			bufferSource,
			packedLight,
			OverlayTexture.NO_OVERLAY
		);
		poseStack.popPose();
	}

	// =========================================================================
	// FIRST-PERSON 1:1 FULL-FRAME HEAVY SWEEP + COMBO HOLD
	// =========================================================================

	public static void renderFirstPersonGreatsword(
		LocalPlayer player,
		ItemStack stack,
		float partialTick,
		float equipProgress,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		float age = player.tickCount + partialTick;
		float breathe = Mth.sin(age * IDLE_BREATH_OMEGA) * 0.011f;
		float armLag  = Mth.sin((age - 6.0f) * IDLE_BREATH_OMEGA) * 0.005f;

		// Raised compact Idle matching Damascus Katana: right fist clearly gripping upper handle in lower-right!
		float tx = 0.46f;
		float ty = -0.34f + breathe + armLag;
		float tz = -0.66f;
		float rx = -8.0f + breathe * 120.0f;
		float ry = 18.0f;
		float rz = 16.0f;
		float fpSpeed = SPEED_FP_STANCE;

		EclipseFrostGreatswordClient.ClientAnimState anim = EclipseFrostGreatswordClient.getAnimState(player.getId());
		boolean guarding = player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND;
		boolean sprinting = player.isSprinting() && !player.isCrouching() && !guarding && (anim == null || !anim.isActive());

		if (anim != null && anim.isActive()) {
			float tTick = anim.exactTick(partialTick);
			fpSpeed = SPEED_FP_COMBAT;
			switch (anim.animId) {
				case EclipseGreatswordStateS2CPacket.ANIM_COMBO_1 -> {
					// 13t: FLAT HORIZONTAL R->L sweep clamped to compact Katana Z-depth (zero arm stretch!)
					if (tTick < 4.0f) {
						float t = easeOutCubic(tTick / 4.0f);
						tx += 0.08f * t; ty += 0.04f * t; tz += 0.04f * t;
						rx += -74.0f * t; ry += -68.0f * t; rz += -22.0f * t;
					} else if (tTick < 9.0f) {
						float u = easeInOutQuint((tTick - 4.0f) / 5.0f);
						tx += Mth.lerp(u, 0.08f, -0.70f);
						ty += Mth.lerp(u, 0.04f, -0.06f);
						tz += Mth.lerp(u, 0.04f, -0.08f);
						rx -= 74.0f;
						ry += Mth.lerp(u, -68.0f, 82.0f);
						rz += Mth.lerp(u, -22.0f, 18.0f);
					} else {
						float os = Mth.sin(Mth.clamp((tTick - 9.0f) / 2.0f, 0.0f, 1.0f) * Mth.PI);
						tx -= 0.70f + 0.02f * os; ty -= 0.06f; tz -= 0.08f;
						rx -= 74.0f; ry += 82.0f + 5.0f * os; rz += 18.0f;
					}
				}
				case EclipseGreatswordStateS2CPacket.ANIM_COMBO_2 -> {
					// 13t: Rising +38° diagonal LL->UR sweep within compact Katana bounds
					if (tTick < 4.0f) {
						float t = easeOutCubic(tTick / 4.0f);
						tx += Mth.lerp(t, -0.70f, -0.62f);
						ty += Mth.lerp(t, -0.06f, -0.14f);
						tz += Mth.lerp(t, -0.08f, -0.04f);
						rx += Mth.lerp(t, -74.0f, -96.0f);
						ry += Mth.lerp(t,  82.0f,  58.0f);
						rz += Mth.lerp(t,  18.0f,  46.0f);
					} else if (tTick < 9.0f) {
						float u = easeInOutQuint((tTick - 4.0f) / 5.0f);
						tx += Mth.lerp(u, -0.62f, 0.06f);
						ty += Mth.lerp(u, -0.14f, 0.16f);
						tz += Mth.lerp(u, -0.04f, -0.02f);
						rx += Mth.lerp(u, -96.0f, -44.0f);
						ry += Mth.lerp(u,  58.0f, -54.0f);
						rz += Mth.lerp(u,  46.0f, -38.0f);
					} else {
						float os = Mth.sin(Mth.clamp((tTick - 9.0f) / 2.0f, 0.0f, 1.0f) * Mth.PI);
						tx += 0.06f + 0.02f * os; ty += 0.16f + 0.01f * os; tz -= 0.02f;
						rx -= 44.0f; ry -= 54.0f + 5.0f * os; rz -= 38.0f;
					}
				}
				case EclipseGreatswordStateS2CPacket.ANIM_COMBO_3 -> {
					// 15t: DEAD-FLAT HORIZONTAL 360° whirlwind cleave within compact Katana reach
					if (tTick < 4.0f) {
						float t = easeOutCubic(tTick / 4.0f);
						tx += 0.08f * t; ty += 0.02f * t; tz += 0.04f * t;
						rx -= 78.0f * t; ry -= 66.0f * t; rz -= 16.0f * t;
					} else if (tTick < 13.0f) {
						float u = easeInOutQuint((tTick - 4.0f) / 9.0f);
						tx += Mth.lerp(u, 0.08f, -0.70f);
						ty -= 0.04f * u;
						tz += Mth.lerp(u, 0.04f, -0.08f);
						rx -= 78.0f;
						ry += Mth.lerp(u, -66.0f, 92.0f);
						rz += Mth.lerp(u, -16.0f, 14.0f);
					} else {
						float os = Mth.sin(((tTick - 13.0f) / 2.0f) * Mth.PI);
						tx -= 0.70f + 0.02f * os; ty -= 0.04f; tz -= 0.08f;
						rx -= 78.0f; ry += 92.0f + 5.0f * os; rz += 14.0f;
					}
				}
				case EclipseGreatswordStateS2CPacket.ANIM_COMBO_4 -> {
					// 19t: compact Katana overhead hoist (ty <= -0.16) -> vertical plunge -> ground hold -> recover
					if (tTick < 5.0f) {
						float t = easeOutCubic(tTick / 5.0f);
						tx -= 0.12f * t; ty -= 0.04f * t; tz += 0.04f * t;
						rx += 12.0f * t; ry -= 10.0f * t; rz -= 12.0f * t;
					} else if (tTick < 10.5f) {
						float t = easeOutCubic((tTick - 5.0f) / 5.5f);
						tx += Mth.lerp(t, -0.12f, -0.22f);
						ty += Mth.lerp(t, -0.04f, 0.18f);
						tz += Mth.lerp(t, 0.04f, 0.06f);
						rx += Mth.lerp(t, 12.0f, 46.0f);
						ry += Mth.lerp(t, -10.0f, -18.0f);
						rz += Mth.lerp(t, -12.0f, -16.0f);
					} else if (tTick < 14.0f) {
						float u = easeInOutQuint((tTick - 10.5f) / 3.5f);
						tx -= 0.22f;
						ty += Mth.lerp(u, 0.18f, -0.18f);
						tz += Mth.lerp(u, 0.06f, -0.08f);
						rx += Mth.lerp(u, 46.0f, -104.0f);
						ry -= 18.0f; rz -= 16.0f;
					} else if (tTick < 17.0f) {
						float os = (tTick < 15.5f) ? Mth.sin(((tTick - 14.0f) / 1.5f) * Mth.PI) : 0.0f;
						tx -= 0.22f; ty -= 0.18f + 0.02f * os; tz -= 0.08f;
						rx -= 104.0f + 4.0f * os; ry -= 18.0f; rz -= 16.0f;
					} else {
						float r = easeInOutCubic((tTick - 17.0f) / 2.0f);
						tx += Mth.lerp(r, -0.22f, 0.0f); ty += Mth.lerp(r, -0.18f, 0.0f); tz += Mth.lerp(r, -0.08f, 0.0f);
						rx += Mth.lerp(r, -104.0f, 0.0f); ry += Mth.lerp(r, -18.0f, 0.0f); rz += Mth.lerp(r, -16.0f, 0.0f);
						fpSpeed = SPEED_FP_STANCE;
					}
				}
				case EclipseGreatswordStateS2CPacket.ANIM_PARRY_COUNTER -> {
					if (tTick < 3.0f) {
						float t = easeOutCubic(tTick / 3.0f);
						tx += 0.08f * t; ty += 0.06f * t; tz += 0.04f * t;
						ry -= 40.0f * t; rz -= 60.0f * t;
					} else if (tTick < 9.5f) {
						float u = easeInOutQuint((tTick - 3.0f) / 6.5f);
						tx += Mth.lerp(u, 0.08f, -0.70f);
						ty += Mth.lerp(u, 0.06f, -0.06f);
						tz += Mth.lerp(u, 0.04f, -0.08f);
						rx -= 48.0f * u;
						ry += Mth.lerp(u, -40.0f, 118.0f);
						rz += Mth.lerp(u, -60.0f, 88.0f);
					} else {
						float r = easeInOutCubic((tTick - 9.5f) / 3.5f);
						tx += Mth.lerp(r, -0.70f, 0.0f); ty += Mth.lerp(r, -0.06f, 0.0f); tz += Mth.lerp(r, -0.08f, 0.0f);
						rx += Mth.lerp(r, -48.0f, 0.0f); ry += Mth.lerp(r, 118.0f, 0.0f); rz += Mth.lerp(r, 88.0f, 0.0f);
						fpSpeed = SPEED_FP_STANCE;
					}
				}
				case EclipseGreatswordStateS2CPacket.ANIM_SKILL_V -> {
					// 42t: compact overhead charge -> vertical slam -> planted hold -> recover
					if (tTick < 14.0f) {
						float t = easeOutCubic(tTick / 14.0f);
						tx -= 0.22f * t - Mth.sin(age * 2.4f) * 0.008f * t;
						ty += 0.18f * t; tz += 0.06f * t;
						rx += 52.0f * t; rz -= 14.0f * t;
					} else if (tTick < 20.0f) {
						float u = easeInOutQuint((tTick - 14.0f) / 6.0f);
						tx -= 0.22f;
						ty += Mth.lerp(u, 0.18f, -0.18f);
						tz += Mth.lerp(u, 0.06f, -0.08f);
						rx += Mth.lerp(u, 52.0f, -104.0f);
						rz -= 14.0f;
					} else if (tTick < 32.0f) {
						float trem = (tTick < 22.0f) ? Mth.sin(((tTick - 20.0f) / 2.0f) * Mth.PI) : 0.0f;
						tx -= 0.22f; ty -= 0.18f + 0.02f * trem; tz -= 0.08f;
						rx -= 104.0f + 4.0f * trem; rz -= 14.0f;
					} else {
						float r = easeInOutCubic((tTick - 32.0f) / 10.0f);
						tx += Mth.lerp(r, -0.22f, 0.0f); ty += Mth.lerp(r, -0.18f, 0.0f); tz += Mth.lerp(r, -0.08f, 0.0f);
						rx += Mth.lerp(r, -104.0f, 0.0f); rz += Mth.lerp(r, -14.0f, 0.0f);
						fpSpeed = SPEED_FP_STANCE;
					}
				}
				case EclipseGreatswordStateS2CPacket.ANIM_PARRY_FLASH -> {
					float p = anim.progress(partialTick);
					float burst = Mth.sin(p * Mth.PI);
					tx += 0.08f * burst; ty += 0.08f * burst; tz -= 0.06f * burst;
					ry -= 38.0f * burst; rz -= 44.0f * burst;
				}
				default -> {}
			}
		} else if (!guarding && !sprinting && anim != null && (anim.isHoldingCombo() || anim.isRecoveringCombo())) {
			// KATANA HEAVY FOLLOW-THROUGH HOLD & 6-TICK RECOVERY IN FIRST-PERSON!
			float[] h = getFpComboHoldDelta(anim.holdAnimId, breathe);
			float weight = anim.isHoldingCombo() ? 1.0f : (1.0f - easeInOutCubic(anim.recoveryFraction(partialTick)));
			tx += h[0] * weight; ty += h[1] * weight; tz += h[2] * weight;
			rx += h[3] * weight; ry += h[4] * weight; rz += h[5] * weight;
			fpSpeed = anim.isHoldingCombo() ? 0.62f : SPEED_FP_STANCE;
		} else if (guarding) {
			tx = 0.26f;
			ty = -0.36f + breathe * 0.4f;
			tz = -0.70f;
			rx = -10.0f;
			ry = 42.0f;
			rz = 38.0f;
		} else if (sprinting) {
			// Right-Shoulder Carry Sprint in F1: smoothly leans heavy blade back-up toward right screen edge
			// with rhythmic stride bob while keeping center crosshair '+' 100% open & uniform 1:1:1 Katana arm!
			float stride = Mth.sin(age * 0.42f);
			tx = 0.50f + stride * 0.018f;
			ty = -0.36f + Math.abs(stride) * 0.022f;
			tz = -0.62f;
			rx = 24.0f + stride * 2.5f;
			ry = 8.0f;
			rz = -24.0f;
			fpSpeed = SPEED_FP_STANCE;
		}

		float fpLeftHand = 0.0f;
		if (guarding || (anim != null && (anim.isActive() || anim.isHoldingCombo()))) {
			fpLeftHand = 1.0f;
		}

		// Hard Z-Depth & Katana Viewport Envelope Clamp -> both uniform 1:1:1 arms NEVER stretch or expose shoulders!
		tx = Mth.clamp(tx, -0.24f, 0.54f);
		ty = Mth.clamp(ty, -0.52f, -0.16f);
		tz = Mth.clamp(tz, -0.76f, -0.56f);

		TARGET_FP.set(tx, ty, tz, rx, ry, rz, fpLeftHand, fpSpeed);
		FpSnapshot fp = WeaponPoseBlender.stepFirstPerson(WEAPON_TAG, age, TARGET_FP);

		boolean lockEquip = guarding || (anim != null && anim.isActive());
		float finalTy = fp.ty - (lockEquip ? 0.0f : equipProgress * 0.48f);

		poseStack.pushPose();
		poseStack.translate(fp.tx, finalTy, fp.tz);
		poseStack.mulPose(Axis.YP.rotationDegrees(fp.ry));
		poseStack.mulPose(Axis.XP.rotationDegrees(fp.rx));
		poseStack.mulPose(Axis.ZP.rotationDegrees(fp.rz));

		float fpScale = 0.42f;
		poseStack.scale(fpScale, fpScale, fpScale);

		EclipseFrostGreatswordItemRenderer.getShared().renderCenteredAtGrip(
			stack,
			ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
			poseStack,
			bufferSource,
			packedLight,
			OverlayTexture.NO_OVERLAY
		);
		poseStack.popPose();

		// Strict uniform 1:1:1 Katana-scale 2-hand player skin arms + Sleeves welded cleanly to upper & lower hilt!
		FrostWeaponFirstPersonArmRenderer.renderGripArms(
			player, poseStack, bufferSource, packedLight,
			fp.tx, finalTy, fp.tz,
			fp.rx, fp.ry, fp.rz,
			FrostWeaponFirstPersonArmRenderer.KATANA_ARM_SCALE,
			0.008f, -0.128f, fp.leftHandWeight
		);
	}

	private static float[] getFpComboHoldDelta(byte holdAnimId, float breathe) {
		return switch (holdAnimId) {
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_1 ->
				new float[]{-0.70f, -0.06f + breathe, -0.08f, -74.0f, 82.0f, 18.0f};
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_2 ->
				new float[]{ 0.06f,  0.16f + breathe, -0.02f, -44.0f, -54.0f, -38.0f};
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_3 ->
				new float[]{-0.70f, -0.04f + breathe, -0.08f, -78.0f, 92.0f, 14.0f};
			default -> new float[]{0, 0, 0, 0, 0, 0};
		};
	}

	// =========================================================================
	// TARGET POSE EVALUATION (F5 HUMANOID — KATANA HEAVY FOLLOW-THROUGH HOLD!)
	// =========================================================================

	private static void evaluateTargetPose(
		Player player, float ageInTicks, float partialTick, float limbSwing, float limbSwingAmount, PoseSnapshot out
	) {
		out.reset();
		float breathe    = Mth.sin(ageInTicks * IDLE_BREATH_OMEGA);
		float armBreathe = Mth.sin((ageInTicks - 6.0f) * IDLE_BREATH_OMEGA);
		boolean guarding = player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND;
		EclipseFrostGreatswordClient.ClientAnimState anim = EclipseFrostGreatswordClient.getAnimState(player.getId());

		if (anim != null && anim.isActive()) {
			float tTick = anim.exactTick(partialTick);
			out.isCombatAction = true;
			switch (anim.animId) {
				case EclipseGreatswordStateS2CPacket.ANIM_COMBO_1 -> evalCombo1(tTick, out);
				case EclipseGreatswordStateS2CPacket.ANIM_COMBO_2 -> evalCombo2(tTick, out);
				case EclipseGreatswordStateS2CPacket.ANIM_COMBO_3 -> evalCombo3(tTick, out);
				case EclipseGreatswordStateS2CPacket.ANIM_COMBO_4 -> evalCombo4(tTick, out);
				case EclipseGreatswordStateS2CPacket.ANIM_PARRY_COUNTER -> evalParryCounter(tTick, out);
				case EclipseGreatswordStateS2CPacket.ANIM_SKILL_V -> evalSkillV(tTick, ageInTicks, out);
				case EclipseGreatswordStateS2CPacket.ANIM_PARRY_FLASH -> evalParryFlash(anim.progress(partialTick), out);
				default -> evalIdleLowGravity(breathe, armBreathe, out);
			}
			return;
		}

		if (guarding) {
			// UPRIGHT 2-HANDED BROAD-BLADE DIAGONAL SHIELD GUARD (bodyX = 0°, ZERO forward lean, 38° flat face forward!)
			out.bodyX = 0.0f;
			out.bodyY = 18.0f * Mth.DEG_TO_RAD;
			out.pelvisDropY = 0.50f;
			out.setSymmetricVStance(7.0f);
			out.lockFullFootwork = true;
			out.stanceLeftLegX  = -10.0f * Mth.DEG_TO_RAD;
			out.stanceRightLegX =  10.0f * Mth.DEG_TO_RAD;
			out.rightArmX = -48.0f * Mth.DEG_TO_RAD;
			out.rightArmY = -18.0f * Mth.DEG_TO_RAD;
			out.rightArmZ =   8.0f * Mth.DEG_TO_RAD;
			out.leftArmX  = -56.0f * Mth.DEG_TO_RAD;
			out.leftArmY  =  28.0f * Mth.DEG_TO_RAD;
			out.leftArmZ  =  -6.0f * Mth.DEG_TO_RAD;
			out.handOffX = -0.5f;
			out.handOffY = 10.0f;
			out.handOffZ = -2.6f; // Tightly anchored in fist with >= 0.50b blade chest clearance!
			out.setWeaponAngles(-30.0f, -4.0f, -22.0f, -124.0f);
			out.twoHandBlend = 1.0f;
			out.blendSpeed = SPEED_STANCE;
			return;
		}

		if (player.isSprinting() && !player.isCrouching()) {
			// TIGHT RIGHT-SHOULDER CARRY SPRINT (upright spine preserved, blade truly resting on top of right shoulder!):
			//   - bodyX = 0.0° (strictly upright!), bodyY = +8.0° (head locked to crosshair), bodyZ = 0.0°, pelvisDropY = 0
			//   - rightArm tucked neatly in front of right shoulder (-46° ± 2° limbSwing, -4°, +6°)
			//   - leftArm damped natural counterbalance ([-18°..+22°], zRot = -6°)
			//   - broad blade runs nearly parallel to run axis (+9° slight right yaw, +29° back-up elevation),
			//     dark obsidian spine resting right over top of right shoulder & glowing blue cutting edge UP/OUT,
			//     clean head/hair clearance ~0.14b (zero head/torso clip, zero sideways floating!)
			float runBobDeg = Mth.sin(limbSwing * 0.6662f) * 2.0f * Mth.clamp(limbSwingAmount, 0.0f, 1.0f);
			out.isSprint = true;
			out.keepSprintBodyYaw = true;
			out.keepSprintLeftArm = false;
			out.bodyX = 0.0f;
			out.bodyY = 8.0f * Mth.DEG_TO_RAD;
			out.bodyZ = 0.0f;
			out.pelvisDropY = 0.0f;
			out.setSymmetricVStance(0.0f);
			out.rightArmX = (-46.0f + runBobDeg) * Mth.DEG_TO_RAD;
			out.rightArmY =  -4.0f * Mth.DEG_TO_RAD;
			out.rightArmZ =   6.0f * Mth.DEG_TO_RAD;
			out.leftArmX  =   4.0f * Mth.DEG_TO_RAD;
			out.leftArmY  =   0.0f;
			out.leftArmZ  =  -6.0f * Mth.DEG_TO_RAD;
			out.handOffX = -2.1f;
			out.handOffY =  6.2f;
			out.handOffZ = -2.5f;
			out.setWeaponAngles(0.0f, 172.5f, 105.7f, 161.2f);
			out.twoHandBlend = 0.0f;
			out.blendSpeed = SPEED_STANCE; // Smooth 4–5 tick Zero-Snap crossfade Idle <-> Shoulder-Rest Sprint!
			return;
		}

		// KATANA HEAVY COMBO FOLLOW-THROUGH HOLD (0.90s) & 6-TICK SMOOTH RECOVERY!
		if (anim != null && anim.isHoldingCombo()) {
			evalComboHoldPose(anim.holdAnimId, breathe, out);
			out.isCombatAction = true;
			out.blendSpeed = 0.56f;
			return;
		}
		if (anim != null && anim.isRecoveringCombo()) {
			float rec = easeInOutCubic(anim.recoveryFraction(partialTick));
			HOLD_SCRATCH.reset();
			IDLE_SCRATCH.reset();
			evalComboHoldPose(anim.holdAnimId, breathe, HOLD_SCRATCH);
			evalIdleLowGravity(breathe, armBreathe, IDLE_SCRATCH);
			lerpPoseSnapshot(HOLD_SCRATCH, IDLE_SCRATCH, rec, out);
			out.blendSpeed = SPEED_RECOVERY;
			return;
		}

		evalIdleLowGravity(breathe, armBreathe, out);
	}

	private static void evalIdleLowGravity(float breathe, float armBreathe, PoseSnapshot out) {
		// RIGHT-SIDE-UP FRONT-TO-BACK IDLE: upright spine 0°, blade angled forward-down (+12° out-right, tipY = 0.28b, bellyY = 0.26b >= 0.25b!),
		// bright curved frost cutting edge facing DOWN/OUT, dark obsidian spine UP/BACK, crescent pommel cleanly behind right wrist (R=+0.36 > hip +0.25)!
		out.bodyX = 0.0f;
		out.bodyY = 14.0f * Mth.DEG_TO_RAD;
		out.pelvisDropY = 0.20f + breathe * 0.04f;
		out.stanceLeftLegX  = -6.0f * Mth.DEG_TO_RAD;
		out.leftLegZ        = -5.0f * Mth.DEG_TO_RAD;
		out.stanceRightLegX =  6.0f * Mth.DEG_TO_RAD;
		out.rightLegZ       =  5.0f * Mth.DEG_TO_RAD;
		out.rightArmX = (6.0f + armBreathe * 0.9f) * Mth.DEG_TO_RAD;
		out.rightArmY = -6.0f * Mth.DEG_TO_RAD;
		out.rightArmZ = (12.0f + armBreathe * 0.4f) * Mth.DEG_TO_RAD;
		out.leftArmX  = (-4.0f - armBreathe * 0.8f) * Mth.DEG_TO_RAD;
		out.leftArmY  = 0.0f;
		out.leftArmZ  = (-10.0f - armBreathe * 0.4f) * Mth.DEG_TO_RAD;
		out.handOffX = -0.5f;
		out.handOffY = 9.5f;
		out.handOffZ = -0.6f;
		out.setWeaponAngles(0.0f, 44.0f, 19.4f, 48.0f);
		out.twoHandBlend = 0.0f;
		out.blendSpeed = SPEED_RECOVERY;
	}

	/** Holds the exact Blade-to-Arc locked 2-hand follow-through stance at the end of Combo 1..3! */
	private static void evalComboHoldPose(byte holdAnimId, float breathe, PoseSnapshot out) {
		out.setSymmetricVStance(11.0f);
		out.twoHandBlend = 1.0f;
		switch (holdAnimId) {
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_1 -> {
				// Upright proud follow-through on FAR-LEFT, blade held dead flat horizontal!
				out.stanceLeftLegX  = -18.0f * Mth.DEG_TO_RAD;
				out.stanceRightLegX =  18.0f * Mth.DEG_TO_RAD;
				out.bodyX = (7.0f + breathe * 0.8f) * Mth.DEG_TO_RAD;
				out.bodyY = -50.0f * Mth.DEG_TO_RAD;
				out.pelvisDropY = 1.15f + breathe * 0.05f;
				out.rightArmX = (-84.0f + breathe * 1.0f) * Mth.DEG_TO_RAD;
				out.rightArmY = -52.0f * Mth.DEG_TO_RAD;
				out.rightArmZ = 0.0f;
				out.setWeaponAngles(0.0f, -40.0f, 86.0f, 84.0f);
			}
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_2 -> {
				// Upright proud follow-through HIGH-RIGHT along exact +38° diagonal arc!
				out.stanceLeftLegX  =  16.0f * Mth.DEG_TO_RAD;
				out.stanceRightLegX = -18.0f * Mth.DEG_TO_RAD;
				out.bodyX = (4.0f + breathe * 0.8f) * Mth.DEG_TO_RAD;
				out.bodyY = 48.0f * Mth.DEG_TO_RAD;
				out.pelvisDropY = 0.85f + breathe * 0.05f;
				out.rightArmX = (-124.0f + breathe * 1.0f) * Mth.DEG_TO_RAD;
				out.rightArmY = 48.0f * Mth.DEG_TO_RAD;
				out.rightArmZ = 0.0f;
				out.setWeaponAngles(0.0f, 34.0f, 70.0f, -128.0f);
			}
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_3 -> {
				// Upright proud follow-through on FAR-LEFT after 360° flat whirlwind cleave!
				out.stanceLeftLegX  = -18.0f * Mth.DEG_TO_RAD;
				out.stanceRightLegX =  18.0f * Mth.DEG_TO_RAD;
				out.bodyX = (6.0f + breathe * 0.8f) * Mth.DEG_TO_RAD;
				out.bodyY = -36.0f * Mth.DEG_TO_RAD;
				out.pelvisDropY = 1.15f + breathe * 0.05f;
				out.rightArmX = (-88.0f + breathe * 1.0f) * Mth.DEG_TO_RAD;
				out.rightArmY = -46.0f * Mth.DEG_TO_RAD;
				out.rightArmZ = 0.0f;
				out.setWeaponAngles(0.0f, -36.0f, 88.0f, 90.0f);
			}
			default -> evalIdleLowGravity(breathe, breathe, out);
		}
	}

	private static void lerpPoseSnapshot(PoseSnapshot a, PoseSnapshot b, float t, PoseSnapshot out) {
		out.bodyX = Mth.lerp(t, a.bodyX, b.bodyX);
		out.bodyY = Mth.lerp(t, a.bodyY, b.bodyY);
		out.bodyZ = Mth.lerp(t, a.bodyZ, b.bodyZ);
		out.pelvisDropY = Mth.lerp(t, a.pelvisDropY, b.pelvisDropY);
		out.rightArmX = Mth.lerp(t, a.rightArmX, b.rightArmX);
		out.rightArmY = Mth.lerp(t, a.rightArmY, b.rightArmY);
		out.rightArmZ = Mth.lerp(t, a.rightArmZ, b.rightArmZ);
		out.leftArmX  = Mth.lerp(t, a.leftArmX,  b.leftArmX);
		out.leftArmY  = Mth.lerp(t, a.leftArmY,  b.leftArmY);
		out.leftArmZ  = Mth.lerp(t, a.leftArmZ,  b.leftArmZ);
		out.stanceRightLegX = Mth.lerp(t, a.stanceRightLegX, b.stanceRightLegX);
		out.stanceLeftLegX  = Mth.lerp(t, a.stanceLeftLegX,  b.stanceLeftLegX);
		out.rightLegZ = Mth.lerp(t, a.rightLegZ, b.rightLegZ);
		out.leftLegZ  = Mth.lerp(t, a.leftLegZ,  b.leftLegZ);
		out.handOffX = Mth.lerp(t, a.handOffX, b.handOffX);
		out.handOffY = Mth.lerp(t, a.handOffY, b.handOffY);
		out.handOffZ = Mth.lerp(t, a.handOffZ, b.handOffZ);
		out.swordRot.set(a.swordRot).slerp(b.swordRot, t);
		out.twoHandBlend = Mth.lerp(t, a.twoHandBlend, b.twoHandBlend);
	}

	/**
	 * Combo 1 — Hắc Băng Hoành Phá (13t, impact Tick 6):
	 * Upright spine (bodyX +5°..+8°), full horizontal arm reach, Blade-to-Arc locked DEAD FLAT (weaponPitch +86°,
	 * cutting edge leading LEFT along arcRoll -6°), crisp stop on far-left!
	 */
	private static void evalCombo1(float tTick, PoseSnapshot out) {
		out.setSymmetricVStance(11.0f);
		out.stanceLeftLegX  = -18.0f * Mth.DEG_TO_RAD;
		out.stanceRightLegX =  18.0f * Mth.DEG_TO_RAD;
		if (tTick < 4.0f) {
			float t = easeOutCubic(tTick / 4.0f);
			out.blendSpeed = SPEED_WINDUP;
			out.bodyX = Mth.lerp(t, 4.0f, 6.0f) * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(t, 16.0f, 48.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = Mth.lerp(t, 0.60f, 1.15f);
			out.rightArmX = Mth.lerp(t, 10.0f, -84.0f) * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(t, -6.0f, 52.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = Mth.lerp(t, 14.0f, 0.0f) * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, 36.0f, 86.0f, 84.0f);
			out.twoHandBlend = 1.0f;
		} else if (tTick < 9.0f) {
			float u = (tTick - 4.0f) / 5.0f;
			float tBody = easeInOutQuint(Mth.clamp(u * 1.10f, 0.0f, 1.0f));
			float tArm  = easeInOutQuint(Mth.clamp((u - 0.04f) / 0.96f, 0.0f, 1.0f));
			out.blendSpeed = SPEED_HEAVY_SLASH;
			out.bodyX = Mth.lerp(tBody, 6.0f, 8.0f) * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(tBody, 48.0f, -50.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = 1.20f;
			out.rightArmX = -84.0f * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(tArm, 52.0f, -52.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.setWeaponAngles(0.0f, Mth.lerp(tArm, 36.0f, -40.0f), 86.0f, 84.0f);
			out.twoHandBlend = 1.0f;
		} else {
			// Crisp damped stop + locked far-left follow-through (Ticks 9..13)
			float os = (tTick < 11.0f) ? Mth.sin(((tTick - 9.0f) / 2.0f) * Mth.PI) : 0.0f;
			out.blendSpeed = SPEED_HEAVY_SLASH;
			out.bodyX = 7.0f * Mth.DEG_TO_RAD;
			out.bodyY = (-50.0f - 4.0f * os) * Mth.DEG_TO_RAD;
			out.pelvisDropY = 1.15f + 0.08f * os;
			out.rightArmX = -84.0f * Mth.DEG_TO_RAD;
			out.rightArmY = (-52.0f - 4.0f * os) * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.setWeaponAngles(0.0f, -40.0f - 4.0f * os, 86.0f, 84.0f);
			out.twoHandBlend = 1.0f;
		}
	}

	/**
	 * Combo 2 — Nghịch Long Thượng Kích (13t, impact Tick 6):
	 * Flows directly from Combo 1 far-left -> drops blade low-left (weaponPitch +100°) -> erupts cleanly up-right
	 * along exact +38° diagonal crescent slope (blade tip + cutting edge strictly coplanar with +38° arc!), upright spine (+4°..+8°)!
	 */
	private static void evalCombo2(float tTick, PoseSnapshot out) {
		out.setSymmetricVStance(11.0f);
		out.stanceLeftLegX  =  16.0f * Mth.DEG_TO_RAD;
		out.stanceRightLegX = -18.0f * Mth.DEG_TO_RAD;
		if (tTick < 4.0f) {
			float t = easeOutCubic(tTick / 4.0f);
			out.blendSpeed = SPEED_WINDUP;
			out.bodyX = Mth.lerp(t, 7.0f, 9.0f) * Mth.DEG_TO_RAD;
			out.bodyY = -48.0f * Mth.DEG_TO_RAD;
			out.pelvisDropY = Mth.lerp(t, 1.15f, 1.45f);
			out.rightArmX = Mth.lerp(t, -84.0f, -52.0f) * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(t, -52.0f, -48.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.setWeaponAngles(0.0f, Mth.lerp(t, -40.0f, -34.0f), Mth.lerp(t, 86.0f, 100.0f), -128.0f);
			out.twoHandBlend = 1.0f;
		} else if (tTick < 9.0f) {
			float u = (tTick - 4.0f) / 5.0f;
			float tBody = easeInOutQuint(Mth.clamp(u * 1.10f, 0.0f, 1.0f));
			float tArm  = easeInOutQuint(Mth.clamp((u - 0.04f) / 0.96f, 0.0f, 1.0f));
			out.blendSpeed = SPEED_HEAVY_SLASH;
			out.bodyX = Mth.lerp(tBody, 9.0f, 4.0f) * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(tBody, -48.0f, 48.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = Mth.lerp(tBody, 1.45f, 0.85f);
			out.rightArmX = Mth.lerp(tArm, -52.0f, -124.0f) * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(tArm, -48.0f, 48.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.setWeaponAngles(0.0f, Mth.lerp(tArm, -34.0f, 34.0f), Mth.lerp(tArm, 100.0f, 70.0f), -128.0f);
			out.twoHandBlend = 1.0f;
		} else {
			float os = (tTick < 11.0f) ? Mth.sin(((tTick - 9.0f) / 2.0f) * Mth.PI) : 0.0f;
			out.blendSpeed = SPEED_HEAVY_SLASH;
			out.bodyX = 4.0f * Mth.DEG_TO_RAD;
			out.bodyY = (48.0f + 4.0f * os) * Mth.DEG_TO_RAD;
			out.pelvisDropY = 0.85f;
			out.rightArmX = (-124.0f - 4.0f * os) * Mth.DEG_TO_RAD;
			out.rightArmY = (48.0f + 4.0f * os) * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.setWeaponAngles(0.0f, 34.0f + 4.0f * os, 70.0f - 3.0f * os, -128.0f);
			out.twoHandBlend = 1.0f;
		}
	}

	/**
	 * Combo 3 — Toàn Phong Trọng Trảm (15t, impact Tick 8):
	 * Whole-body 360° PoseStack whirlwind spin with UPRIGHT commanding spine (bodyX +6°),
	 * 2 arms extended at chest level (rightArmX -88°), and blade locked DEAD FLAT parallel to ground
	 * (weaponPitch +88°, spin +90°, ZERO sky-pointing!).
	 */
	private static void evalCombo3(float tTick, PoseSnapshot out) {
		out.setSymmetricVStance(11.0f);
		out.stanceLeftLegX  = -18.0f * Mth.DEG_TO_RAD;
		out.stanceRightLegX =  18.0f * Mth.DEG_TO_RAD;
		if (tTick < 4.0f) {
			float t = easeOutCubic(tTick / 4.0f);
			out.blendSpeed = SPEED_WINDUP;
			out.bodyX = Mth.lerp(t, 4.0f, 6.0f) * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(t, 32.0f, 35.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = Mth.lerp(t, 0.85f, 1.15f);
			out.rightArmX = Mth.lerp(t, -124.0f, -88.0f) * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(t, 48.0f, 42.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.setWeaponAngles(0.0f, 34.0f, 88.0f, 90.0f);
			out.twoHandBlend = 1.0f;
		} else if (tTick < 13.0f) {
			float u = (tTick - 4.0f) / 9.0f;
			float tBody = easeInOutCubic(u);
			float tArm  = easeInOutQuint(u);
			out.blendSpeed = SPEED_HEAVY_SLASH;
			out.bodyX = 6.0f * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(tBody, 35.0f, -35.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = 1.15f;
			out.rightArmX = -88.0f * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(tArm, 42.0f, -46.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.setWeaponAngles(0.0f, Mth.lerp(tArm, 34.0f, -36.0f), 88.0f, 90.0f);
			out.twoHandBlend = 1.0f;
		} else {
			float os = Mth.sin(((tTick - 13.0f) / 2.0f) * Mth.PI);
			out.blendSpeed = SPEED_HEAVY_SLASH;
			out.bodyX = 6.0f * Mth.DEG_TO_RAD;
			out.bodyY = (-36.0f - 4.0f * os) * Mth.DEG_TO_RAD;
			out.pelvisDropY = 1.15f + 0.08f * os;
			out.rightArmX = -88.0f * Mth.DEG_TO_RAD;
			out.rightArmY = (-46.0f - 4.0f * os) * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.setWeaponAngles(0.0f, -36.0f - 4.0f * os, 88.0f, 90.0f);
			out.twoHandBlend = 1.0f;
		}
	}

	/**
	 * Combo 4 — Liệt Địa Băng Trụ (19t, jump Tick 5, impact Tick 13):
	 * Heroic combat leap (front leftLeg -28° raised forward, rear rightLeg +22° driving back, zRot ±8° —
	 * ZERO backward-tucked knees!), overhead back-laid greatsword (-155°, pitch -18°) -> violent vertical plunge
	 * into ground (rightArmX -28°, pitch +96°, bodyX +16°, pelvisDropY +2.2F, leftLeg -26°, rightLeg +24°, zRot ±13°),
	 * HELD firmly plunged into earth until Tick 17!
	 */
	private static void evalCombo4(float tTick, PoseSnapshot out) {
		out.lockFullFootwork = true;
		if (tTick < 5.0f) {
			float t = easeOutCubic(tTick / 5.0f);
			out.blendSpeed = SPEED_WINDUP;
			out.setSymmetricVStance(10.0f);
			out.bodyX = Mth.lerp(t, 4.0f, 6.0f) * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(t, -20.0f, 0.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = Mth.lerp(t, 1.0f, 1.35f);
			out.stanceLeftLegX  = Mth.lerp(t, -14.0f, -20.0f) * Mth.DEG_TO_RAD;
			out.stanceRightLegX = Mth.lerp(t,  14.0f,  20.0f) * Mth.DEG_TO_RAD;
			out.rightArmX = Mth.lerp(t, -64.0f, -54.0f) * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(t, -20.0f, -6.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.setWeaponAngles(0.0f, 0.0f, Mth.lerp(t, 52.0f, 12.0f), 0.0f);
			out.twoHandBlend = 1.0f;
		} else if (tTick < 10.5f) {
			float t = easeOutCubic((tTick - 5.0f) / 5.5f);
			out.blendSpeed = SPEED_WINDUP;
			out.setSymmetricVStance(8.0f);
			out.bodyX = Mth.lerp(t, 6.0f, -4.0f) * Mth.DEG_TO_RAD;
			out.bodyY = 0.0f;
			out.pelvisDropY = Mth.lerp(t, 1.35f, 0.30f);
			// Heroic airborne leap: front knee raised forward (-28°), rear leg driven straight back (+22°)!
			out.stanceLeftLegX  = Mth.lerp(t, -20.0f, -28.0f) * Mth.DEG_TO_RAD;
			out.stanceRightLegX = Mth.lerp(t,  20.0f,  22.0f) * Mth.DEG_TO_RAD;
			out.rightArmX = Mth.lerp(t, -54.0f, -155.0f) * Mth.DEG_TO_RAD;
			out.rightArmY = -6.0f * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.setWeaponAngles(0.0f, 0.0f, Mth.lerp(t, 12.0f, -18.0f), 0.0f);
			out.twoHandBlend = 1.0f;
		} else if (tTick < 14.0f) {
			float u = (tTick - 10.5f) / 3.5f;
			float tBody = easeInOutQuint(Mth.clamp(u * 1.10f, 0.0f, 1.0f));
			float tArm  = easeInOutQuint(Mth.clamp((u - 0.04f) / 0.96f, 0.0f, 1.0f));
			out.blendSpeed = SPEED_HEAVY_SLASH;
			out.setSymmetricVStance(Mth.lerp(tBody, 8.0f, 13.0f));
			out.bodyX = Mth.lerp(tBody, -4.0f, 8.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = Mth.lerp(tBody, 0.30f, 2.00f);
			out.stanceLeftLegX  = Mth.lerp(tBody, -28.0f, -26.0f) * Mth.DEG_TO_RAD;
			out.stanceRightLegX = Mth.lerp(tBody,  22.0f,  24.0f) * Mth.DEG_TO_RAD;
			out.rightArmX = Mth.lerp(tArm, -155.0f, -28.0f) * Mth.DEG_TO_RAD;
			out.rightArmY = -8.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, 0.0f, Mth.lerp(tArm, -18.0f, 96.0f), 0.0f);
			out.twoHandBlend = 1.0f;
		} else if (tTick < 17.0f) {
			// Heavy authoritative planted slam hold until Tick 17 (upright spine +8°, grounded pelvisDropY 2.0F!)
			float os = (tTick < 15.5f) ? Mth.sin(((tTick - 14.0f) / 1.5f) * Mth.PI) : 0.0f;
			out.blendSpeed = SPEED_HEAVY_SLASH;
			out.setSymmetricVStance(13.0f);
			out.bodyX = 8.0f * Mth.DEG_TO_RAD;
			out.pelvisDropY = 2.00f + 0.08f * os;
			out.stanceLeftLegX  = -26.0f * Mth.DEG_TO_RAD;
			out.stanceRightLegX =  24.0f * Mth.DEG_TO_RAD;
			out.rightArmX = (-28.0f + 3.0f * os) * Mth.DEG_TO_RAD;
			out.rightArmY = -8.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, 0.0f, 96.0f + 2.0f * os, 0.0f);
			out.twoHandBlend = 1.0f;
		} else {
			evalIdleLowGravity(0.0f, 0.0f, out);
			out.isCombatAction = true;
			out.blendSpeed = SPEED_RECOVERY;
		}
	}

	private static void evalParryCounter(float tTick, PoseSnapshot out) {
		out.setSymmetricVStance(12.0f);
		out.lockFullFootwork = true;
		out.stanceLeftLegX  = -20.0f * Mth.DEG_TO_RAD;
		out.stanceRightLegX =  20.0f * Mth.DEG_TO_RAD;
		if (tTick < 3.0f) {
			float t = easeOutCubic(tTick / 3.0f);
			out.blendSpeed = SPEED_WINDUP;
			out.bodyX = 7.0f * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(t, 26.0f, 50.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = 1.25f;
			out.rightArmX = -84.0f * Mth.DEG_TO_RAD;
			out.rightArmY = 50.0f * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.setWeaponAngles(0.0f, 36.0f, 86.0f, 90.0f);
			out.twoHandBlend = 1.0f;
		} else if (tTick < 9.5f) {
			float u = (tTick - 3.0f) / 6.5f;
			float tBody = easeInOutQuint(Mth.clamp(u * 1.12f, 0.0f, 1.0f));
			float tArm  = easeInOutQuint(Mth.clamp((u - 0.05f) / 0.95f, 0.0f, 1.0f));
			out.blendSpeed = SPEED_HEAVY_SLASH;
			out.bodyX = 8.0f * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(tBody, 50.0f, -50.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = 1.30f;
			out.rightArmX = -84.0f * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(tArm, 50.0f, -52.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.setWeaponAngles(0.0f, Mth.lerp(tArm, 36.0f, -40.0f), 86.0f, 90.0f);
			out.twoHandBlend = 1.0f;
		} else {
			evalIdleLowGravity(0.0f, 0.0f, out);
			out.isCombatAction = true;
			out.blendSpeed = SPEED_RECOVERY;
		}
	}

	/**
	 * Ultimate [V] — Hắc Long Diệt Thế Trảm (42t, Movement Locked 0..38t, REAL handheld greatsword):
	 * 0..14t upright overhead charge (bodyX -2°) -> 14..20t crushing vertical slam (Tick 18 4.5b 90° crescent, Tick 20 impact + 7 spikes)
	 * -> 20..32t grounded planted hold -> 32..42t smooth Zero-Snap pull back to Idle!
	 */
	private static void evalSkillV(float tTick, float ageInTicks, PoseSnapshot out) {
		out.setSymmetricVStance(13.0f);
		out.lockFullFootwork = true;
		out.stanceLeftLegX  = -22.0f * Mth.DEG_TO_RAD;
		out.stanceRightLegX =  22.0f * Mth.DEG_TO_RAD;
		if (tTick < 14.0f) {
			float t = easeOutCubic(tTick / 14.0f);
			float tremble = Mth.sin(ageInTicks * 2.4f) * 0.014f * t;
			out.blendSpeed = SPEED_WINDUP;
			out.bodyX = Mth.lerp(t, 0.0f, -2.0f) * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(t, 14.0f, 0.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = Mth.lerp(t, 0.25f, 0.60f);
			out.rightArmX = Mth.lerp(t, 6.0f, -162.0f) * Mth.DEG_TO_RAD + tremble;
			out.rightArmY = -8.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, 0.0f, -22.0f, 0.0f);
			out.twoHandBlend = 1.0f;
		} else if (tTick < 20.0f) {
			float u = (tTick - 14.0f) / 6.0f;
			float tBody = easeInOutQuint(Mth.clamp(u * 1.12f, 0.0f, 1.0f));
			float tArm  = easeInOutQuint(Mth.clamp((u - 0.04f) / 0.96f, 0.0f, 1.0f));
			out.blendSpeed = SPEED_HEAVY_SLASH;
			out.bodyX = Mth.lerp(tBody, -2.0f, 8.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = Mth.lerp(tBody, 0.60f, 2.00f);
			out.rightArmX = Mth.lerp(tArm, -162.0f, -28.0f) * Mth.DEG_TO_RAD;
			out.rightArmY = -8.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, 0.0f, Mth.lerp(tArm, -22.0f, 96.0f), 0.0f);
			out.twoHandBlend = 1.0f;
		} else if (tTick < 32.0f) {
			float trem = (tTick < 22.0f) ? Mth.sin(((tTick - 20.0f) / 2.0f) * Mth.PI) : 0.0f;
			out.blendSpeed = SPEED_HEAVY_SLASH;
			out.bodyX = 8.0f * Mth.DEG_TO_RAD;
			out.pelvisDropY = 2.00f + 0.08f * trem;
			out.rightArmX = (-28.0f + 3.0f * trem) * Mth.DEG_TO_RAD;
			out.rightArmY = -8.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, 0.0f, 96.0f + 2.0f * trem, 0.0f);
			out.twoHandBlend = 1.0f;
		} else {
			evalIdleLowGravity(0.0f, 0.0f, out);
			out.isCombatAction = true;
			out.blendSpeed = SPEED_RECOVERY;
		}
	}

	private static void evalParryFlash(float p, PoseSnapshot out) {
		out.setSymmetricVStance(16.0f);
		out.lockFullFootwork = true;
		out.stanceRightLegX =  0.26f;
		out.stanceLeftLegX  = -0.30f;
		float snap = Mth.sin(p * Mth.PI);
		out.blendSpeed = SPEED_HEAVY_SLASH;
		out.bodyX = 0.14f - 0.18f * snap;
		out.bodyY = (26.0f + 40.0f * snap) * Mth.DEG_TO_RAD;
		out.pelvisDropY = 1.8f - 0.45f * snap;
		out.rightArmX = (-48.0f - 28.0f * snap) * Mth.DEG_TO_RAD;
		out.rightArmY = (-18.0f + 56.0f * snap) * Mth.DEG_TO_RAD;
		out.rightArmZ = (10.0f + 32.0f * snap) * Mth.DEG_TO_RAD;
		out.leftArmX  = (-64.0f + 22.0f * snap) * Mth.DEG_TO_RAD;
		out.leftArmY  = (30.0f - 20.0f * snap) * Mth.DEG_TO_RAD;
		out.leftArmZ  = -10.0f * Mth.DEG_TO_RAD;
		out.setWeaponAngles(54.0f - 48.0f * snap, 80.0f - 108.0f * snap, -84.0f + 54.0f * snap, -38.0f + 38.0f * snap);
		out.twoHandBlend = 0.0f;
	}
}

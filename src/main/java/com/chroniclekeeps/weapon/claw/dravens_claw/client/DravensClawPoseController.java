package com.chroniclekeeps.weapon.claw.dravens_claw.client;

import com.chroniclekeeps.weapon.claw.dravens_claw.DravensClawItem;
import com.chroniclekeeps.weapon.claw.dravens_claw.DravensClawStateS2CPacket;
import com.chroniclekeeps.weapon.claw.dravens_claw.DravensClawTimeline;
import com.chroniclekeeps.weapon.claw.dravens_claw.client.DravensClawPoseBlender.FpSnapshot;
import com.chroniclekeeps.weapon.claw.dravens_claw.client.DravensClawPoseBlender.PoseSnapshot;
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

import static com.chroniclekeeps.weapon.claw.dravens_claw.client.DravensClawPoseBlender.*;

/**
 * Katana-Fluid Full-Body F5 &amp; First-Person F1 Pose Controller for <b>Móng Vuốt Draven</b> ({@link DravensClawItem}).
 *
 * <ul>
 *   <li><b>1:1 Unified Timeline:</b> F5, F1, and 3-line Multi-Claw Slash Arcs all read the same
 *       {@code exactTick = anim.exactTick(partialTick)} synced to {@link DravensClawTimeline}.</li>
 *   <li><b>Coaxial Gauntlet Fit:</b> Total claw length {@code 22.2u * 0.72f / 16 = 1.00 block} wrapping cleanly
 *       around the lower forearm in both F5 and F1 (zero backwards claws, zero 90° sideways twist!).</li>
 *   <li><b>Anatomical Safety:</b> Upright Spine Clamp {@code body.xRot ∈ [-4°..+8°]}, {@code body.yRot ∈ [-55°..+55°]},
 *       all {@code 360°} spins via {@code PoseStack} in {@code DravensClawPlayerRendererMixin}.</li>
 * </ul>
 */
public final class DravensClawPoseController {
	/** 0.78f concentrically encloses the 4.5px classic outer sleeve inside Gauntlet/Back_Cover with zero sleeve leak! */
	public static final float THIRD_PERSON_SCALE = 0.78f;
	/** 0.70f inner cavity (3.22–3.50u) snugly wraps Katana full-size 0.68F arm + outer Sleeve (3.06u)! */
	public static final float FIRST_PERSON_SCALE = 0.70f;
	private static final float IDLE_BREATH_OMEGA = Mth.TWO_PI / 42.0f;

	private static final PoseSnapshot TARGET_TP    = new PoseSnapshot();
	private static final PoseSnapshot HOLD_SCRATCH = new PoseSnapshot();
	private static final PoseSnapshot IDLE_SCRATCH = new PoseSnapshot();
	private static final FpSnapshot   TARGET_FP    = new FpSnapshot();

	private DravensClawPoseController() {}

	public static boolean isWieldingClaw(LivingEntity entity) {
		return entity instanceof Player player
			&& player.getMainHandItem().getItem() instanceof DravensClawItem;
	}

	/**
	 * Smooth whole-body {@code 360°} {@code PoseStack} spin (degrees) during Combo 5 and Skill {@code [V]} Beat 3.
	 */
	public static float getWholeBodySpinDeg(Player player, float partialTick) {
		DravensClawClient.ClientAnimState anim = DravensClawClient.getAnimState(player.getId());
		if (anim == null || !anim.isActive()) return 0.0f;
		float tTick = anim.exactTick(partialTick);
		if (anim.animId == DravensClawStateS2CPacket.ANIM_COMBO_5) {
			if (tTick < 6.5f) {
				return 360.0f * easeInOutCubic(tTick / 6.5f);
			}
		} else if (anim.animId == DravensClawStateS2CPacket.ANIM_SKILL_V) {
			if (tTick >= DravensClawTimeline.SKILL_V_SPIN_START && tTick < DravensClawTimeline.SKILL_V_SPIN_END) {
				float u = (tTick - DravensClawTimeline.SKILL_V_SPIN_START)
					/ (float) (DravensClawTimeline.SKILL_V_SPIN_END - DravensClawTimeline.SKILL_V_SPIN_START);
				return 360.0f * easeInOutCubic(u);
			}
		}
		return 0.0f;
	}

	// =========================================================================
	// THIRD-PERSON F5 KINEMATICS & GAUNTLET ATTACHMENT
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
		if (!(entity instanceof Player player) || !isWieldingClaw(player)) return;
		if (player.isFallFlying() || player.isSwimming() || player.isAutoSpinAttack()) return;

		float partialTick = ageInTicks - player.tickCount;
		float vanillaRightLegX = model.rightLeg.xRot;
		float vanillaLeftLegX  = model.leftLeg.xRot;

		evaluateTargetPose(player, ageInTicks, partialTick, netHeadYaw, limbSwing, limbSwingAmount, TARGET_TP);
		PoseSnapshot blended = DravensClawPoseBlender.stepThirdPerson(player.getId(), ageInTicks, TARGET_TP);
		DravensClawPoseBlender.applyToHumanoidModel(
			model, blended, netHeadYaw, headPitch, vanillaRightLegX, vanillaLeftLegX, limbSwing, limbSwingAmount
		);
	}

	public static void renderThirdPersonClaw(
		HumanoidModel<?> parentModel,
		LivingEntity entity,
		ItemStack stack,
		HumanoidArm arm,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		if (!(entity instanceof Player player)) return;
		PoseSnapshot blended = DravensClawPoseBlender.getCurrentThirdPerson(player.getId());
		if (blended == null) {
			float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
			float ageInTicks = player.tickCount + partialTick;
			float netHeadYaw = Mth.wrapDegrees(Mth.lerp(partialTick, player.yHeadRotO, player.yHeadRot)
				- Mth.lerp(partialTick, player.yBodyRotO, player.yBodyRot));
			evaluateTargetPose(
				player, ageInTicks, partialTick, netHeadYaw,
				player.walkAnimation.position(partialTick),
				player.walkAnimation.speed(partialTick),
				TARGET_TP
			);
			blended = DravensClawPoseBlender.stepThirdPerson(player.getId(), ageInTicks, TARGET_TP);
		}

		poseStack.pushPose();
		parentModel.translateToHand(arm, poseStack);
		// Position Hold pivot (0, 0, 0) snugly on the clenched fist (y = +9.4px along forearm) so Back_Cover
		// sleeves directly up the player's lower forearm and the 4 claws project straight past the knuckles!
		poseStack.translate(blended.handOffX / 16.0f, blended.handOffY / 16.0f, blended.handOffZ / 16.0f);
		poseStack.mulPose(blended.clawRot);
		poseStack.scale(THIRD_PERSON_SCALE, THIRD_PERSON_SCALE, THIRD_PERSON_SCALE);

		DravensClawItemRenderer.getShared().renderCenteredAtGrip(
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
	// FIRST-PERSON F1 (COAXIAL SKIN ARM + 1:1 TIMELINE SYNC!)
	// =========================================================================

	public static void renderFirstPersonClaw(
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
		float armLag  = Mth.sin((age - 5.0f) * IDLE_BREATH_OMEGA) * 0.006f;

		// Compact Katana-depth Idle: uniform 1:1:1 right forearm tucked cleanly behind Back_Cover off bottom-right!
		float tx = 0.44f;
		float ty = -0.34f + breathe + armLag;
		float tz = -0.58f;
		float rx = 16.0f;
		float ry = 18.0f;
		float rz = -10.0f;
		float fpSpeed = SPEED_FP_STANCE;
		float leftHandWeight = 0.0f;

		DravensClawClient.ClientAnimState anim = DravensClawClient.getAnimState(player.getId());
		boolean guarding = player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND;
		boolean sprinting = player.isSprinting() && !guarding && (anim == null || !anim.isActive());

		if (anim != null && anim.isActive()) {
			float tTick = anim.exactTick(partialTick);
			fpSpeed = SPEED_FP_COMBAT;
			switch (anim.animId) {
				case DravensClawStateS2CPacket.ANIM_COMBO_1 -> {
					// Combo 1 (8t): 0..2t UR windup -> 2..5t diagonal UR->LL rip -> 5..8t Follow-Through Hold
					if (tTick < 2.0f) {
						float u = easeOutCubic(tTick / 2.0f);
						tx += 0.10f * u; ty += 0.14f * u; tz += 0.04f * u;
						rx += 10.0f * u; ry -= 18.0f * u; rz -= 28.0f * u;
					} else if (tTick < 5.0f) {
						float u = easeInOutQuint((tTick - 2.0f) / 3.0f);
						tx += Mth.lerp(u, 0.10f, -0.58f);
						ty += Mth.lerp(u, 0.14f, -0.10f);
						tz += Mth.lerp(u, 0.04f, -0.06f);
						rx += Mth.lerp(u, 10.0f, -8.0f);
						ry += Mth.lerp(u, -18.0f, 30.0f);
						rz += Mth.lerp(u, -28.0f, 40.0f);
					} else {
						float os = Mth.sin(Mth.clamp((tTick - 5.0f) / 3.0f, 0.0f, 1.0f) * Mth.PI);
						tx -= 0.58f + 0.015f * os; ty -= 0.10f; tz -= 0.06f;
						rx -= 8.0f; ry += 30.0f + 2.0f * os; rz += 40.0f;
					}
				}
				case DravensClawStateS2CPacket.ANIM_COMBO_2 -> {
					// Combo 2 (8t): STRICTLY OPPOSITE LL->UR rising backhand -> 5..8t Follow-Through Hold
					if (tTick < 2.0f) {
						float u = easeOutCubic(tTick / 2.0f);
						tx += Mth.lerp(u, -0.56f, -0.60f);
						ty += Mth.lerp(u, -0.10f, -0.14f);
						tz -= 0.05f;
						rx -= 6.0f; ry += 30.0f; rz += Mth.lerp(u, 40.0f, 98.0f);
					} else if (tTick < 5.0f) {
						float u = easeInOutQuint((tTick - 2.0f) / 3.0f);
						tx += Mth.lerp(u, -0.60f, 0.10f);
						ty += Mth.lerp(u, -0.14f, 0.16f);
						tz += Mth.lerp(u, -0.05f, -0.02f);
						rx += Mth.lerp(u, -6.0f, 8.0f);
						ry += Mth.lerp(u, 30.0f, -30.0f);
						rz += Mth.lerp(u, 98.0f, 18.0f);
					} else {
						float os = Mth.sin(Mth.clamp((tTick - 5.0f) / 3.0f, 0.0f, 1.0f) * Mth.PI);
						tx += 0.10f + 0.015f * os; ty += 0.16f; tz -= 0.02f;
						rx += 8.0f; ry -= 30.0f; rz += 18.0f;
					}
				}
				case DravensClawStateS2CPacket.ANIM_COMBO_3 -> {
					// Combo 3 (9t): 0..3t right windup -> 3..6t dead-level chest sweep R->L -> 6..9t Hold
					if (tTick < 3.0f) {
						float u = easeOutCubic(tTick / 3.0f);
						tx += 0.10f * u; ty += 0.02f * u; tz += 0.04f * u;
						ry -= 24.0f * u; rz -= 64.0f * u;
					} else if (tTick < 6.0f) {
						float u = easeInOutQuint((tTick - 3.0f) / 3.0f);
						tx += Mth.lerp(u, 0.10f, -0.58f);
						ty += Mth.lerp(u, 0.02f, -0.02f);
						tz += Mth.lerp(u, 0.04f, -0.06f);
						rx -= 4.0f * u;
						ry += Mth.lerp(u, -24.0f, 32.0f);
						rz -= 66.0f;
					} else {
						float os = Mth.sin(Mth.clamp((tTick - 6.0f) / 3.0f, 0.0f, 1.0f) * Mth.PI);
						tx -= 0.58f + 0.015f * os; ty -= 0.02f; tz -= 0.06f;
						rx -= 4.0f; ry += 32.0f + 2.0f * os; rz -= 66.0f;
					}
				}
				case DravensClawStateS2CPacket.ANIM_COMBO_4 -> {
					// Combo 4 (9t): 0..2t retract to right hip -> 2..6t dead-straight forward crosshair thrust -> 6..9t Hold
					if (tTick < 2.0f) {
						float u = easeOutCubic(tTick / 2.0f);
						tx -= 0.02f * u; ty -= 0.08f * u; tz += 0.08f * u;
						rx -= 8.0f * u; ry -= 12.0f * u; rz += 6.0f * u;
					} else if (tTick < 6.0f) {
						float u = easeInOutQuint((tTick - 2.0f) / 4.0f);
						tx += Mth.lerp(u, -0.02f, -0.22f);
						ty += Mth.lerp(u, -0.08f,  0.04f);
						tz += Mth.lerp(u,  0.08f, -0.14f);
						rx += Mth.lerp(u, -8.0f,  -6.0f);
						ry += Mth.lerp(u, -12.0f, -16.0f); // cancels Idle +18° -> aims dead-straight at crosshair!
						rz += Mth.lerp(u,  6.0f,  10.0f);  // cancels Idle -10° -> level 0° claw prongs!
					} else {
						tx -= 0.22f; ty += 0.04f; tz -= 0.14f;
						rx -= 6.0f; ry -= 16.0f; rz += 10.0f;
					}
				}
				case DravensClawStateS2CPacket.ANIM_COMBO_5 -> {
					// Combo 5 (12t): 0..6.5t 360° spin extension -> 6.5..10t wide horizontal rip -> 10..12t settle
					if (tTick < 6.5f) {
						float u = easeInOutCubic(tTick / 6.5f);
						tx += Mth.lerp(u, 0.0f, 0.10f);
						ty += 0.06f * Mth.sin(u * Mth.PI);
						tz += 0.04f * u;
						ry -= 24.0f * u;
						rz -= 64.0f * u;
					} else if (tTick < 10.0f) {
						float u = easeInOutQuint((tTick - 6.5f) / 3.5f);
						tx += Mth.lerp(u, 0.10f, -0.58f);
						ty += Mth.lerp(u, 0.02f, -0.04f);
						tz += Mth.lerp(u, 0.04f, -0.06f);
						rx -= 6.0f * u;
						ry += Mth.lerp(u, -24.0f, 34.0f);
						rz -= 66.0f;
					} else {
						float r = easeInOutCubic((tTick - 10.0f) / 2.0f);
						tx += Mth.lerp(r, -0.58f, 0.0f); ty += Mth.lerp(r, -0.04f, 0.0f); tz += Mth.lerp(r, -0.06f, 0.0f);
						rx += Mth.lerp(r, -6.0f, 0.0f); ry += Mth.lerp(r, 34.0f, 0.0f); rz += Mth.lerp(r, -66.0f, 0.0f);
						fpSpeed = SPEED_FP_STANCE;
					}
				}
				case DravensClawStateS2CPacket.ANIM_PARRY_FLASH -> {
					float burst = Mth.sin(anim.progress(partialTick) * Mth.PI);
					tx -= 0.14f * burst; ty += 0.10f * burst; tz -= 0.04f * burst;
					ry += 22.0f * burst; rz += 28.0f * burst;
					leftHandWeight = 1.0f;
				}
				case DravensClawStateS2CPacket.ANIM_PARRY_COUNTER -> {
					if (tTick < 2.0f) {
						float u = easeOutCubic(tTick / 2.0f);
						tx += 0.10f * u; ty += 0.08f * u; ry -= 20.0f * u; rz -= 36.0f * u;
					} else if (tTick < 6.5f) {
						float u = easeInOutQuint((tTick - 2.0f) / 4.5f);
						tx += Mth.lerp(u, 0.10f, -0.60f);
						ty += Mth.lerp(u, 0.08f, -0.10f);
						tz -= 0.08f * u;
						rx -= 8.0f * u;
						ry += Mth.lerp(u, -20.0f, 32.0f);
						rz += Mth.lerp(u, -36.0f, 44.0f);
					} else {
						float r = easeInOutCubic((tTick - 6.5f) / 2.5f);
						tx += Mth.lerp(r, -0.60f, 0.0f); ty += Mth.lerp(r, -0.10f, 0.0f); tz += Mth.lerp(r, -0.08f, 0.0f);
						rx += Mth.lerp(r, -8.0f, 0.0f); ry += Mth.lerp(r, 32.0f, 0.0f); rz += Mth.lerp(r, 44.0f, 0.0f);
						fpSpeed = SPEED_FP_STANCE;
					}
				}
				case DravensClawStateS2CPacket.ANIM_SKILL_V -> {
					// Skill [V] (38t): 4 compact cuts (0..22t) -> 22..26t centered hoist -> 26..30t vertical chop -> 30..33t hold -> 33..38t recover
					if (tTick < 6.0f) {
						float u = easeInOutQuint(Mth.clamp((tTick - 1.5f) / 4.0f, 0.0f, 1.0f));
						tx += Mth.lerp(u, 0.10f, -0.58f); tz -= 0.06f * u;
						ry += Mth.lerp(u, -22.0f, 32.0f); rz -= 64.0f;
					} else if (tTick < 11.0f) {
						float u = easeInOutQuint((tTick - 6.0f) / 4.5f);
						tx += Mth.lerp(u, -0.58f, 0.10f); ty += Mth.lerp(u, -0.10f, 0.16f); tz -= 0.06f;
						ry += Mth.lerp(u, 32.0f, -30.0f); rz += Mth.lerp(u, 96.0f, 18.0f);
					} else if (tTick < 17.0f) {
						float u = easeInOutQuint((tTick - 11.0f) / 5.5f);
						tx += Mth.lerp(u, 0.10f, -0.58f); tz -= 0.08f;
						ry += Mth.lerp(u, -28.0f, 32.0f); rz -= 66.0f;
					} else if (tTick < 22.0f) {
						float u = easeInOutQuint((tTick - 17.0f) / 4.5f);
						tx += Mth.lerp(u, 0.10f, -0.58f); ty += Mth.lerp(u, 0.14f, -0.10f); tz -= 0.06f;
						rx += Mth.lerp(u, 8.0f, -8.0f);
						ry += Mth.lerp(u, -20.0f, 30.0f); rz += Mth.lerp(u, -32.0f, 40.0f);
					} else if (tTick < 33.0f) {
						leftHandWeight = 1.0f;
						if (tTick < 26.0f) {
							float u = easeOutCubic((tTick - 22.0f) / 4.0f);
							tx += Mth.lerp(u, -0.12f, -0.22f);
							ty += Mth.lerp(u, -0.04f,  0.20f);
							tz += 0.04f * u;
							rx += Mth.lerp(u,  0.0f,  24.0f);
							ry += Mth.lerp(u,  0.0f, -14.0f);
							rz += Mth.lerp(u,  0.0f,  10.0f);
						} else if (tTick < 30.0f) {
							float u = easeInOutQuint((tTick - 26.0f) / 4.0f);
							tx -= 0.22f;
							ty += Mth.lerp(u, 0.20f, -0.20f);
							tz += Mth.lerp(u, 0.04f, -0.06f);
							rx += Mth.lerp(u, 24.0f, -34.0f);
							ry -= 14.0f;
							rz += 10.0f;
						} else {
							float os = Mth.sin(((tTick - 30.0f) / 3.0f) * Mth.PI);
							tx -= 0.22f; ty -= 0.20f + 0.015f * os; tz -= 0.06f;
							rx -= 34.0f + 2.0f * os; ry -= 14.0f; rz += 10.0f;
						}
					} else {
						float r = easeInOutCubic((tTick - 33.0f) / 5.0f);
						tx += Mth.lerp(r, -0.22f, 0.0f); ty += Mth.lerp(r, -0.20f, 0.0f); tz += Mth.lerp(r, -0.06f, 0.0f);
						rx += Mth.lerp(r, -34.0f, 0.0f); ry += Mth.lerp(r, -14.0f, 0.0f); rz += Mth.lerp(r, 10.0f, 0.0f);
						fpSpeed = SPEED_FP_STANCE;
					}
				}
				default -> {}
			}
		} else if (!guarding && !sprinting && anim != null && (anim.isHoldingCombo() || anim.isRecoveringCombo())) {
			float[] h = getFpComboHoldDelta(anim.holdAnimId, breathe);
			float w = anim.isHoldingCombo() ? 1.0f : (1.0f - easeInOutCubic(anim.recoveryFraction(partialTick)));
			tx += h[0] * w; ty += h[1] * w; tz += h[2] * w;
			rx += h[3] * w; ry += h[4] * w; rz += h[5] * w;
			fpSpeed = anim.isHoldingCombo() ? 0.68f : SPEED_FP_STANCE;
		} else if (guarding) {
			// High-Chest Guard F1: Armored Back_Cover raised diagonally in lower-left/center-left with 4 claws
			// sweeping up-left past open crosshair '+' + supporting uniform 1:1:1 left arm bracing behind wrist!
			tx = -0.02f;
			ty = -0.28f + breathe * 0.35f;
			tz = -0.56f;
			rx = 26.0f;
			ry = 42.0f;
			rz = 18.0f;
			leftHandWeight = 1.0f;
			fpSpeed = SPEED_FP_STANCE;
		} else if (sprinting) {
			float stride = Mth.sin(age * 0.44f);
			tx = 0.50f + stride * 0.020f;
			ty = -0.40f + Math.abs(stride) * 0.024f;
			tz = -0.56f;
			rx = 10.0f;
			ry = 16.0f;
			rz = -14.0f;
		}

		// Hard Z-Depth & Katana Viewport Envelope Clamp -> uniform 1:1:1 coaxial arm NEVER stretches or exposes shoulder!
		tx = Mth.clamp(tx, -0.18f, 0.54f);
		ty = Mth.clamp(ty, -0.54f, -0.14f);
		tz = Mth.clamp(tz, -0.72f, -0.50f);

		TARGET_FP.set(tx, ty, tz, rx, ry, rz, leftHandWeight, fpSpeed);
		FpSnapshot fp = DravensClawPoseBlender.stepFirstPerson(age, TARGET_FP);
		boolean lockEquip = guarding || (anim != null && anim.isActive());
		float finalTy = fp.ty - (lockEquip ? 0.0f : equipProgress * 0.44f);

		// 1. Render Draven's Claw coaxially aligned (+Y_geo -> -Z_cam forward, -Z_geo dorsal spikes -> +Y_cam up via XP(-90°) * YP(180°)!)
		poseStack.pushPose();
		poseStack.translate(fp.tx, finalTy, fp.tz);
		poseStack.mulPose(Axis.YP.rotationDegrees(fp.ry));
		poseStack.mulPose(Axis.XP.rotationDegrees(fp.rx));
		poseStack.mulPose(Axis.ZP.rotationDegrees(fp.rz));
		poseStack.mulPose(Axis.XP.rotationDegrees(-90.0f));
		poseStack.mulPose(Axis.YP.rotationDegrees(180.0f));
		poseStack.scale(FIRST_PERSON_SCALE, FIRST_PERSON_SCALE, FIRST_PERSON_SCALE);

		DravensClawItemRenderer.getShared().renderCenteredAtGrip(
			stack,
			ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
			poseStack,
			bufferSource,
			packedLight,
			OverlayTexture.NO_OVERLAY
		);
		poseStack.popPose();

		// 2. Render actual player skin arm nested coaxially inside Gauntlet (+ supporting left hand when Guarding/Ult!)
		DravensClawFirstPersonArmRenderer.renderGauntletArms(
			player, poseStack, bufferSource, packedLight,
			fp.tx, finalTy, fp.tz,
			fp.rx, fp.ry, fp.rz,
			fp.leftHandWeight
		);
	}

	private static float[] getFpComboHoldDelta(byte holdAnimId, float breathe) {
		return switch (holdAnimId) {
			case DravensClawStateS2CPacket.ANIM_COMBO_1 ->
				new float[]{ -0.58f, -0.10f + breathe * 0.4f, -0.06f,  -8.0f,  30.0f,  40.0f };
			case DravensClawStateS2CPacket.ANIM_COMBO_2 ->
				new float[]{  0.10f,  0.16f + breathe * 0.4f, -0.02f,   8.0f, -30.0f,  18.0f };
			case DravensClawStateS2CPacket.ANIM_COMBO_3 ->
				new float[]{ -0.58f, -0.02f + breathe * 0.4f, -0.06f,  -4.0f,  32.0f, -66.0f };
			case DravensClawStateS2CPacket.ANIM_COMBO_4 ->
				new float[]{ -0.22f,  0.04f + breathe * 0.3f, -0.14f,  -6.0f, -16.0f,  10.0f };
			default -> new float[]{ 0, 0, 0, 0, 0, 0 };
		};
	}

	// =========================================================================
	// THIRD-PERSON F5 TARGET POSE EVALUATOR (100% PROMPT §4 SPEC!)
	// =========================================================================

	private static void evaluateTargetPose(
		Player player,
		float ageInTicks,
		float partialTick,
		float netHeadYaw,
		float limbSwing,
		float limbSwingAmount,
		PoseSnapshot out
	) {
		out.reset();
		float breath = Mth.sin(ageInTicks * IDLE_BREATH_OMEGA);

		DravensClawClient.ClientAnimState anim = DravensClawClient.getAnimState(player.getId());
		boolean guarding = player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND;
		boolean sprinting = player.isSprinting() && !player.isCrouching() && !guarding && (anim == null || !anim.isActive());

		if (anim != null && anim.isActive()) {
			evaluateActiveAction(anim, partialTick, netHeadYaw, out);
		} else if (!guarding && !sprinting && anim != null && (anim.isHoldingCombo() || anim.isRecoveringCombo())) {
			evaluateComboHoldPose(anim.holdAnimId, breath, HOLD_SCRATCH);
			if (anim.isHoldingCombo()) {
				out.copyFrom(HOLD_SCRATCH);
				out.blendSpeed = 0.65f;
			} else {
				float w = easeInOutCubic(anim.recoveryFraction(partialTick));
				evaluateIdlePose(breath, IDLE_SCRATCH);
				lerpPose(HOLD_SCRATCH, IDLE_SCRATCH, w, out);
				out.blendSpeed = SPEED_RECOVERY;
			}
		} else if (guarding) {
			evaluateGuardPose(breath, out);
		} else if (sprinting) {
			evaluateSprintPose(limbSwing, limbSwingAmount, out);
		} else {
			evaluateIdlePose(breath, out);
		}
	}

	private static void evaluateIdlePose(float breath, PoseSnapshot out) {
		// Dorsal Forearm-Locked Idle: upright spine (bodyX = 0° ± 1° over 42t), combat yaw +20°, pelvisDropY +0.4F,
		// natural leg stance (±10° / ±6°, leg.yRot = 0° damped by 1 - moveBlend), ZERO extra item rotation!
		out.bodyX = (0.0f + breath * 1.0f) * Mth.DEG_TO_RAD;
		out.bodyY =  20.0f * Mth.DEG_TO_RAD;
		out.bodyZ =   0.0f;
		out.pelvisDropY = 0.4f + breath * 0.05f;

		// rightArm (-16° ± 1.2°, -6°, +10°): relaxed & clear of right thigh; Back_Cover + Spikes sit on outer forearm!
		out.rightArmX = (-16.0f + breath * 1.2f) * Mth.DEG_TO_RAD;
		out.rightArmY =  -6.0f * Mth.DEG_TO_RAD;
		out.rightArmZ =  10.0f * Mth.DEG_TO_RAD;

		// leftArm (-18° ∓ 1.2°, +12°, -10°): poised balanced guard at left flank
		out.leftArmX = (-18.0f - breath * 1.2f) * Mth.DEG_TO_RAD;
		out.leftArmY =  12.0f * Mth.DEG_TO_RAD;
		out.leftArmZ = -10.0f * Mth.DEG_TO_RAD;

		out.stanceRightLegX =  10.0f * Mth.DEG_TO_RAD;
		out.stanceLeftLegX  = -10.0f * Mth.DEG_TO_RAD;
		out.setSymmetricVStance(6.0f);
		// ZERO ITEM DETACH: strict 0° coaxial dorsal lock on rightArm!
		out.setClawAngles(0.0f, 0.0f, 0.0f);
		out.blendSpeed = SPEED_STANCE;
	}

	private static void evaluateSprintPose(float limbSwing, float limbSwingAmount, PoseSnapshot out) {
		// Hunter Sprint: body.xRot = +4°, pelvisDropY = 0; leftArm keeps full-range blender swing;
		// rightArm sweeps cleanly back-out (+26° ± 5° opposite phase to leftArm, yRot -6°, zRot +14°) clear of right leg!
		float rightSwingRad = Mth.cos(limbSwing * 0.6662f) * (5.0f * Mth.DEG_TO_RAD) * limbSwingAmount;
		out.isSprint = true;
		out.bodyX = 4.0f * Mth.DEG_TO_RAD;
		out.bodyY = 0.0f;
		out.bodyZ = 0.0f;
		out.pelvisDropY = 0.0f;

		out.rightArmX = rightSwingRad + (26.0f * Mth.DEG_TO_RAD);
		out.rightArmY = -6.0f * Mth.DEG_TO_RAD;
		out.rightArmZ = 14.0f * Mth.DEG_TO_RAD;

		out.leftArmX = -10.0f * Mth.DEG_TO_RAD;
		out.leftArmY =   6.0f * Mth.DEG_TO_RAD;
		out.leftArmZ =  -8.0f * Mth.DEG_TO_RAD;

		// ZERO ITEM DETACH: strict 0° coaxial dorsal lock on rightArm!
		out.setClawAngles(0.0f, 0.0f, 0.0f);
		out.blendSpeed = SPEED_STANCE;
	}

	private static void evaluateGuardPose(float breath, PoseSnapshot out) {
		// Coaxial Dorsal Forearm-Shield Guard (ZERO item detach, ZERO hollow cuff leak, ZERO chest clipping!):
		//   - Upright spine body.xRot = 0°, body.yRot = +28° (head locked straight), pelvisDropY = +0.9F
		//   - Wide planted V-stance (±16° / ±9°, leg.yRot = 0°), smoothly blended via moveBlend while moving
		//   - rightArm (-68°, -28°, +20°) raises the coaxial dorsal Back_Cover + Spikes diagonally across right chest
		//   - leftArm (-50°, +22°, -12°) holds clean front-left martial support completely clear of chest & gauntlet!
		out.isGuardStance = true;
		out.bodyX = 0.0f;
		out.bodyY = 28.0f * Mth.DEG_TO_RAD;
		out.bodyZ = 0.0f;
		out.pelvisDropY = 0.9f;

		out.rightArmX = (-68.0f + breath * 0.6f) * Mth.DEG_TO_RAD;
		out.rightArmY = -28.0f * Mth.DEG_TO_RAD;
		out.rightArmZ =  20.0f * Mth.DEG_TO_RAD;

		out.leftArmX = (-50.0f + breath * 0.6f) * Mth.DEG_TO_RAD;
		out.leftArmY =  22.0f * Mth.DEG_TO_RAD;
		out.leftArmZ = -12.0f * Mth.DEG_TO_RAD;

		out.stanceRightLegX =  16.0f * Mth.DEG_TO_RAD;
		out.stanceLeftLegX  = -16.0f * Mth.DEG_TO_RAD;
		out.setSymmetricVStance(9.0f);
		// ZERO ITEM DETACH: strict 0° coaxial dorsal lock — Gauntlet NEVER peels off rightArm!
		out.setClawAngles(0.0f, 0.0f, 0.0f);
		out.blendSpeed = SPEED_STANCE; // Smooth ~4-tick Zero-Snap Idle <-> Guard crossfade!
	}

	private static void evaluateActiveAction(
		DravensClawClient.ClientAnimState anim,
		float partialTick,
		float netHeadYaw,
		PoseSnapshot out
	) {
		float tTick = anim.exactTick(partialTick);
		out.isCombatAction = true;
		out.blendSpeed = SPEED_SLASH;

		switch (anim.animId) {
			case DravensClawStateS2CPacket.ANIM_COMBO_1 -> {
				// Combo 1 (8t — Hoành Trảo UR->LL): 0..2t open-face UR windup -> 2..5t sweep UR->LL -> 5..8t Hold
				// Note on ModelPart Rz*Ry*Rx: on forward-raised rightArm (xRot < 0), +yRot points RIGHT (+R), -yRot points LEFT (-R)!
				float u = (tTick < 2.0f) ? 0.0f : easeInOutQuint(Mth.clamp((tTick - 2.0f) / 3.0f, 0.0f, 1.0f));
				out.bodyX = 4.0f * Mth.DEG_TO_RAD;
				out.bodyY = Mth.lerp(u, 38.0f, -42.0f) * Mth.DEG_TO_RAD;
				out.pelvisDropY = 0.7f;

				out.rightArmX = Mth.lerp(u, -116.0f, -32.0f) * Mth.DEG_TO_RAD;
				out.rightArmY = Mth.lerp(u,   26.0f, -38.0f) * Mth.DEG_TO_RAD;
				out.rightArmZ = Mth.lerp(u,  -14.0f, -16.0f) * Mth.DEG_TO_RAD;

				out.leftArmX  = Mth.lerp(u, -18.0f,  26.0f) * Mth.DEG_TO_RAD;
				out.leftArmY  = Mth.lerp(u,  -8.0f, -10.0f) * Mth.DEG_TO_RAD;
				out.leftArmZ  = Mth.lerp(u, -14.0f, -18.0f) * Mth.DEG_TO_RAD;

				out.stanceRightLegX =  14.0f * Mth.DEG_TO_RAD;
				out.stanceLeftLegX  = -14.0f * Mth.DEG_TO_RAD;
				out.setSymmetricVStance(11.0f);
				out.setClawAngles(0.0f, 0.0f, 0.0f);
			}
			case DravensClawStateS2CPacket.ANIM_COMBO_2 -> {
				// Combo 2 (8t — Nghịch Trảo LL->UR, STRICTLY OPPOSITE to Combo 1): 0..2t chain from LL -> 2..5t rip LL->UR -> 5..8t Hold
				float u = (tTick < 2.0f) ? 0.0f : easeInOutQuint(Mth.clamp((tTick - 2.0f) / 3.0f, 0.0f, 1.0f));
				out.bodyX = 3.0f * Mth.DEG_TO_RAD;
				out.bodyY = Mth.lerp(u, -42.0f, 44.0f) * Mth.DEG_TO_RAD;
				out.pelvisDropY = 0.7f;

				out.rightArmX = Mth.lerp(u, -30.0f, -114.0f) * Mth.DEG_TO_RAD;
				out.rightArmY = Mth.lerp(u, -38.0f,   32.0f) * Mth.DEG_TO_RAD;
				out.rightArmZ = Mth.lerp(u, -16.0f,  -16.0f) * Mth.DEG_TO_RAD;

				out.leftArmX  = Mth.lerp(u,  24.0f, -24.0f) * Mth.DEG_TO_RAD;
				out.leftArmY  = Mth.lerp(u, -10.0f,  -8.0f) * Mth.DEG_TO_RAD;
				out.leftArmZ  = Mth.lerp(u, -16.0f, -12.0f) * Mth.DEG_TO_RAD;

				out.stanceRightLegX = -14.0f * Mth.DEG_TO_RAD;
				out.stanceLeftLegX  =  14.0f * Mth.DEG_TO_RAD;
				out.setSymmetricVStance(11.0f);
				out.setClawAngles(0.0f, 0.0f, 0.0f);
			}
			case DravensClawStateS2CPacket.ANIM_COMBO_3 -> {
				// Combo 3 (9t — Hoành Tảo flat chest horizontal R->L): 0..3t windup R -> 3..6t chest sweep R->L -> 6..9t Hold
				float u = (tTick < 3.0f) ? 0.0f : easeInOutQuint(Mth.clamp((tTick - 3.0f) / 3.0f, 0.0f, 1.0f));
				out.bodyX = 4.0f * Mth.DEG_TO_RAD;
				out.bodyY = Mth.lerp(u, 46.0f, -48.0f) * Mth.DEG_TO_RAD;
				out.pelvisDropY = 0.9f;

				out.rightArmX = -84.0f * Mth.DEG_TO_RAD;
				out.rightArmY = Mth.lerp(u, 42.0f, -44.0f) * Mth.DEG_TO_RAD;
				out.rightArmZ = Mth.lerp(u,  8.0f,  -6.0f) * Mth.DEG_TO_RAD;

				out.leftArmX  = Mth.lerp(u, -26.0f,  22.0f) * Mth.DEG_TO_RAD;
				out.leftArmY  = Mth.lerp(u,  -8.0f, -10.0f) * Mth.DEG_TO_RAD;
				out.leftArmZ  = Mth.lerp(u, -14.0f, -16.0f) * Mth.DEG_TO_RAD;

				out.stanceRightLegX =  14.0f * Mth.DEG_TO_RAD;
				out.stanceLeftLegX  = -16.0f * Mth.DEG_TO_RAD;
				out.setSymmetricVStance(12.0f);
				out.setClawAngles(0.0f, 0.0f, 0.0f);
			}
			case DravensClawStateS2CPacket.ANIM_COMBO_4 -> {
				// Combo 4 (9t — Trực Thích dead-straight crosshair thrust): 0..2t right-hip retract -> 2..6t 0° forward piston thrust -> 6..9t Hold
				// rightArm is a sibling of body (NOT child!), so with xRot = -90°, zRot = 0°, yRot = netHeadYaw,
				// the arm & 4 steel claws point 100% dead-straight (R=0.00, U=0.00, F=+1.00) down the crosshair!
				float u = (tTick < 2.0f) ? 0.0f : easeInOutQuint(Mth.clamp((tTick - 2.0f) / 4.0f, 0.0f, 1.0f));
				float compYawDeg = Mth.clamp(netHeadYaw, -35.0f, 35.0f);
				out.bodyX = 4.0f * Mth.DEG_TO_RAD;
				out.bodyY = -30.0f * Mth.DEG_TO_RAD;
				out.pelvisDropY = 1.1f;

				out.rightArmX = Mth.lerp(u, -26.0f, -90.0f) * Mth.DEG_TO_RAD;
				out.rightArmY = Mth.lerp(u,  10.0f, compYawDeg) * Mth.DEG_TO_RAD;
				out.rightArmZ = Mth.lerp(u,   6.0f,   0.0f) * Mth.DEG_TO_RAD;

				out.leftArmX  = Mth.lerp(u,  18.0f,  32.0f) * Mth.DEG_TO_RAD;
				out.leftArmY  = Mth.lerp(u,   6.0f,  12.0f) * Mth.DEG_TO_RAD;
				out.leftArmZ  = Mth.lerp(u, -12.0f, -14.0f) * Mth.DEG_TO_RAD;

				out.stanceRightLegX =  16.0f * Mth.DEG_TO_RAD;
				out.stanceLeftLegX  = -18.0f * Mth.DEG_TO_RAD;
				out.setSymmetricVStance(12.0f);
				out.setClawAngles(0.0f, 0.0f, 0.0f);
			}
			case DravensClawStateS2CPacket.ANIM_COMBO_5 -> {
				// Combo 5 (12t — Toàn Phong Liệt Trảo): 0..6.5t PoseStack 360° spin -> 6.5..10t wide chest rip -> 10..12t settle
				out.lockFullFootwork = true;
				out.bodyX = 4.0f * Mth.DEG_TO_RAD;
				out.pelvisDropY = 0.9f;
				if (tTick < 6.5f) {
					float spinU = easeInOutCubic(tTick / 6.5f);
					out.bodyY = Mth.lerp(spinU, 25.0f, -20.0f) * Mth.DEG_TO_RAD;
					out.rightArmX = -84.0f * Mth.DEG_TO_RAD;
					out.rightArmY =  18.0f * Mth.DEG_TO_RAD;
					out.rightArmZ =   6.0f * Mth.DEG_TO_RAD;
					out.leftArmX  = -22.0f * Mth.DEG_TO_RAD;
					out.leftArmY  =  -8.0f * Mth.DEG_TO_RAD;
					out.leftArmZ  = -18.0f * Mth.DEG_TO_RAD;
				} else if (tTick < 10.0f) {
					float u = easeInOutQuint((tTick - 6.5f) / 3.5f);
					out.bodyY = Mth.lerp(u, -20.0f, -44.0f) * Mth.DEG_TO_RAD;
					out.rightArmX = -84.0f * Mth.DEG_TO_RAD;
					out.rightArmY = Mth.lerp(u, 18.0f, -42.0f) * Mth.DEG_TO_RAD;
					out.rightArmZ = Mth.lerp(u,  6.0f,  -8.0f) * Mth.DEG_TO_RAD;
					out.leftArmX  = Mth.lerp(u, -22.0f,  26.0f) * Mth.DEG_TO_RAD;
					out.leftArmY  = -10.0f * Mth.DEG_TO_RAD;
					out.leftArmZ  = -16.0f * Mth.DEG_TO_RAD;
				} else {
					float r = easeInOutCubic((tTick - 10.0f) / 2.0f);
					evaluateIdlePose(0.0f, IDLE_SCRATCH);
					HOLD_SCRATCH.reset();
					HOLD_SCRATCH.bodyX = 4.0f * Mth.DEG_TO_RAD;
					HOLD_SCRATCH.bodyY = -44.0f * Mth.DEG_TO_RAD;
					HOLD_SCRATCH.pelvisDropY = 0.9f;
					HOLD_SCRATCH.rightArmX = -84.0f * Mth.DEG_TO_RAD;
					HOLD_SCRATCH.rightArmY = -42.0f * Mth.DEG_TO_RAD;
					HOLD_SCRATCH.rightArmZ =  -8.0f * Mth.DEG_TO_RAD;
					HOLD_SCRATCH.leftArmX  =  26.0f * Mth.DEG_TO_RAD;
					HOLD_SCRATCH.leftArmY  = -10.0f * Mth.DEG_TO_RAD;
					HOLD_SCRATCH.leftArmZ  = -16.0f * Mth.DEG_TO_RAD;
					HOLD_SCRATCH.setClawAngles(0.0f, 0.0f, 0.0f);
					lerpPose(HOLD_SCRATCH, IDLE_SCRATCH, r, out);
					out.blendSpeed = SPEED_RECOVERY;
					return;
				}
				out.stanceRightLegX =  14.0f * Mth.DEG_TO_RAD;
				out.stanceLeftLegX  = -16.0f * Mth.DEG_TO_RAD;
				out.setSymmetricVStance(13.0f);
				out.setClawAngles(0.0f, 0.0f, 0.0f);
			}
			case DravensClawStateS2CPacket.ANIM_PARRY_FLASH -> {
				out.lockFullFootwork = true;
				float burst = Mth.sin(anim.progress(partialTick) * Mth.PI);
				out.bodyX = 0.0f;
				out.bodyY = (22.0f + 16.0f * burst) * Mth.DEG_TO_RAD;
				out.pelvisDropY = 0.6f;
				out.rightArmX = (-56.0f - 18.0f * burst) * Mth.DEG_TO_RAD;
				out.rightArmY = (-18.0f - 16.0f * burst) * Mth.DEG_TO_RAD;
				out.rightArmZ = ( 10.0f + 18.0f * burst) * Mth.DEG_TO_RAD;
				out.leftArmX  = -44.0f * Mth.DEG_TO_RAD;
				out.leftArmY  =  22.0f * Mth.DEG_TO_RAD;
				out.stanceRightLegX =  12.0f * Mth.DEG_TO_RAD;
				out.stanceLeftLegX  = -14.0f * Mth.DEG_TO_RAD;
				out.setSymmetricVStance(14.0f);
				out.setClawAngles(0.0f, 0.0f, 0.0f);
			}
			case DravensClawStateS2CPacket.ANIM_PARRY_COUNTER -> {
				out.lockFullFootwork = true;
				float u = (tTick < 2.0f) ? 0.0f : easeInOutQuint(Mth.clamp((tTick - 2.0f) / 4.5f, 0.0f, 1.0f));
				out.bodyX = 5.0f * Mth.DEG_TO_RAD;
				out.bodyY = Mth.lerp(u, 46.0f, -48.0f) * Mth.DEG_TO_RAD;
				out.pelvisDropY = 0.9f;
				out.rightArmX = Mth.lerp(u, -96.0f, -52.0f) * Mth.DEG_TO_RAD;
				out.rightArmY = Mth.lerp(u,  34.0f, -44.0f) * Mth.DEG_TO_RAD;
				out.rightArmZ = Mth.lerp(u, -10.0f, -14.0f) * Mth.DEG_TO_RAD;
				out.leftArmX  = Mth.lerp(u, -24.0f,  26.0f) * Mth.DEG_TO_RAD;
				out.leftArmY  = -10.0f * Mth.DEG_TO_RAD;
				out.leftArmZ  = -16.0f * Mth.DEG_TO_RAD;
				out.stanceRightLegX =  16.0f * Mth.DEG_TO_RAD;
				out.stanceLeftLegX  = -16.0f * Mth.DEG_TO_RAD;
				out.setSymmetricVStance(13.0f);
				out.setClawAngles(0.0f, 0.0f, 0.0f);
			}
			case DravensClawStateS2CPacket.ANIM_SKILL_V -> {
				// Skill [V] (38t — Cuồng Trảo Liên Kích): 4 chest-level cuts -> dead-center overhead vertical slam (Tick 28) -> 33..38t recover
				out.lockFullFootwork = true;
				if (tTick < 6.0f) {
					// Beat 1 (Hit 4): Flat chest horizontal R->L
					float u = easeInOutQuint(Mth.clamp((tTick - 1.5f) / 3.5f, 0.0f, 1.0f));
					out.bodyX = 4.0f * Mth.DEG_TO_RAD;
					out.bodyY = Mth.lerp(u, 44.0f, -46.0f) * Mth.DEG_TO_RAD;
					out.pelvisDropY = 0.8f;
					out.rightArmX = -84.0f * Mth.DEG_TO_RAD;
					out.rightArmY = Mth.lerp(u, 40.0f, -44.0f) * Mth.DEG_TO_RAD;
					out.rightArmZ = Mth.lerp(u,  8.0f,  -6.0f) * Mth.DEG_TO_RAD;
					out.leftArmX  = Mth.lerp(u, -24.0f, 22.0f) * Mth.DEG_TO_RAD;
					out.leftArmY  = -10.0f * Mth.DEG_TO_RAD;
					out.leftArmZ  = -16.0f * Mth.DEG_TO_RAD;
				} else if (tTick < 11.0f) {
					// Beat 2 (Hit 9): Rising backhand LL->UR
					float u = easeInOutQuint(Mth.clamp((tTick - 6.0f) / 4.0f, 0.0f, 1.0f));
					out.bodyX = 4.0f * Mth.DEG_TO_RAD;
					out.bodyY = Mth.lerp(u, -46.0f, 44.0f) * Mth.DEG_TO_RAD;
					out.pelvisDropY = 0.8f;
					out.rightArmX = Mth.lerp(u, -30.0f, -114.0f) * Mth.DEG_TO_RAD;
					out.rightArmY = Mth.lerp(u, -38.0f,   32.0f) * Mth.DEG_TO_RAD;
					out.rightArmZ = -16.0f * Mth.DEG_TO_RAD;
					out.leftArmX  = Mth.lerp(u,  22.0f,  -22.0f) * Mth.DEG_TO_RAD;
					out.leftArmY  =  -8.0f * Mth.DEG_TO_RAD;
					out.leftArmZ  = -14.0f * Mth.DEG_TO_RAD;
				} else if (tTick < 17.0f) {
					// Beat 3 (Hit 14): Whole-body 360° PoseStack spin + wide horizontal 190° chest rip
					float u = easeInOutQuint(Mth.clamp((tTick - 11.0f) / 5.5f, 0.0f, 1.0f));
					out.bodyX = 5.0f * Mth.DEG_TO_RAD;
					out.bodyY = Mth.lerp(u, 26.0f, -26.0f) * Mth.DEG_TO_RAD;
					out.pelvisDropY = 1.0f;
					out.rightArmX = -84.0f * Mth.DEG_TO_RAD;
					out.rightArmY = Mth.lerp(u, 20.0f, -16.0f) * Mth.DEG_TO_RAD;
					out.rightArmZ =   6.0f * Mth.DEG_TO_RAD;
					out.leftArmX  =  24.0f * Mth.DEG_TO_RAD;
					out.leftArmY  = -10.0f * Mth.DEG_TO_RAD;
					out.leftArmZ  = -18.0f * Mth.DEG_TO_RAD;
				} else if (tTick < 22.0f) {
					// Beat 4 (Hit 20): High diagonal UR->LL rip
					float u = easeInOutQuint(Mth.clamp((tTick - 17.0f) / 4.2f, 0.0f, 1.0f));
					out.bodyX = 4.0f * Mth.DEG_TO_RAD;
					out.bodyY = Mth.lerp(u, 44.0f, -42.0f) * Mth.DEG_TO_RAD;
					out.pelvisDropY = 0.9f;
					out.rightArmX = Mth.lerp(u, -116.0f, -30.0f) * Mth.DEG_TO_RAD;
					out.rightArmY = Mth.lerp(u,   28.0f, -38.0f) * Mth.DEG_TO_RAD;
					out.rightArmZ = Mth.lerp(u,  -14.0f, -16.0f) * Mth.DEG_TO_RAD;
					out.leftArmX  = Mth.lerp(u,  -20.0f,  24.0f) * Mth.DEG_TO_RAD;
					out.leftArmY  = -10.0f * Mth.DEG_TO_RAD;
					out.leftArmZ  = -16.0f * Mth.DEG_TO_RAD;
				} else if (tTick < 33.0f) {
					// Beat 5 Finisher (locked 24..33t, Hit Tick 28):
					// 22..26t hoist cleanly over right shoulder (yRot = 0°, zRot = -8° -> 0% face/head clip!)
					// -> 26..30t dead-center vertical chop down front (bodyY = 0°, rightArmY = 0°, xRot -152° -> -24°) -> 30..33t Hold!
					if (tTick < 26.0f) {
						float u = easeOutCubic((tTick - 22.0f) / 4.0f);
						out.pelvisDropY = Mth.lerp(u, 0.9f, 1.5f);
						out.bodyX = Mth.lerp(u, 2.0f, -2.0f) * Mth.DEG_TO_RAD;
						out.bodyY = Mth.lerp(u, -42.0f, 0.0f) * Mth.DEG_TO_RAD;
						out.rightArmX = Mth.lerp(u, -48.0f, -152.0f) * Mth.DEG_TO_RAD;
						out.rightArmY = Mth.lerp(u, -20.0f,    0.0f) * Mth.DEG_TO_RAD;
						out.rightArmZ = Mth.lerp(u, -12.0f,   -8.0f) * Mth.DEG_TO_RAD;
						out.leftArmX  = Mth.lerp(u,  10.0f,  -58.0f) * Mth.DEG_TO_RAD;
						out.leftArmY  = -14.0f * Mth.DEG_TO_RAD;
						out.leftArmZ  = -14.0f * Mth.DEG_TO_RAD;
					} else {
						float u = easeInOutQuint(Mth.clamp((tTick - 26.0f) / 4.0f, 0.0f, 1.0f));
						out.pelvisDropY = 1.6f;
						out.bodyX = Mth.lerp(u, -2.0f, 7.5f) * Mth.DEG_TO_RAD; // Strictly <= +8°!
						out.bodyY = 0.0f;
						out.rightArmX = Mth.lerp(u, -152.0f, -24.0f) * Mth.DEG_TO_RAD;
						out.rightArmY = 0.0f;
						out.rightArmZ = Mth.lerp(u,   -8.0f,   4.0f) * Mth.DEG_TO_RAD;
						out.leftArmX  = Mth.lerp(u,  -58.0f,  26.0f) * Mth.DEG_TO_RAD;
						out.leftArmY  = Mth.lerp(u,  -14.0f, -10.0f) * Mth.DEG_TO_RAD;
						out.leftArmZ  = Mth.lerp(u,  -14.0f, -16.0f) * Mth.DEG_TO_RAD;
					}
				} else {
					float r = easeInOutCubic((tTick - 33.0f) / 5.0f);
					evaluateIdlePose(0.0f, IDLE_SCRATCH);
					HOLD_SCRATCH.reset();
					HOLD_SCRATCH.bodyX = 7.5f * Mth.DEG_TO_RAD;
					HOLD_SCRATCH.bodyY = 0.0f;
					HOLD_SCRATCH.pelvisDropY = 1.6f;
					HOLD_SCRATCH.rightArmX = -24.0f * Mth.DEG_TO_RAD;
					HOLD_SCRATCH.rightArmY =   0.0f;
					HOLD_SCRATCH.rightArmZ =   4.0f * Mth.DEG_TO_RAD;
					HOLD_SCRATCH.leftArmX  =  26.0f * Mth.DEG_TO_RAD;
					HOLD_SCRATCH.leftArmY  = -10.0f * Mth.DEG_TO_RAD;
					HOLD_SCRATCH.leftArmZ  = -16.0f * Mth.DEG_TO_RAD;
					HOLD_SCRATCH.setClawAngles(0.0f, 0.0f, 0.0f);
					lerpPose(HOLD_SCRATCH, IDLE_SCRATCH, r, out);
					out.blendSpeed = SPEED_RECOVERY;
					return;
				}
				out.stanceRightLegX =  16.0f * Mth.DEG_TO_RAD;
				out.stanceLeftLegX  = -18.0f * Mth.DEG_TO_RAD;
				out.setSymmetricVStance(14.0f);
				out.setClawAngles(0.0f, 0.0f, 0.0f);
			}
			default -> evaluateIdlePose(0.0f, out);
		}
	}

	private static void evaluateComboHoldPose(byte holdAnimId, float breath, PoseSnapshot out) {
		out.reset();
		out.isCombatAction = true;
		out.bodyX = (3.5f + breath * 0.6f) * Mth.DEG_TO_RAD;
		out.pelvisDropY = 0.70f + breath * 0.06f;
		out.setSymmetricVStance(11.0f);

		switch (holdAnimId) {
			case DravensClawStateS2CPacket.ANIM_COMBO_1 -> {
				out.bodyY = -42.0f * Mth.DEG_TO_RAD;
				out.rightArmX = (-32.0f + breath) * Mth.DEG_TO_RAD;
				out.rightArmY = -38.0f * Mth.DEG_TO_RAD;
				out.rightArmZ = -16.0f * Mth.DEG_TO_RAD;
				out.leftArmX  =  26.0f * Mth.DEG_TO_RAD;
				out.leftArmY  = -10.0f * Mth.DEG_TO_RAD;
				out.leftArmZ  = -18.0f * Mth.DEG_TO_RAD;
				out.stanceRightLegX =  14.0f * Mth.DEG_TO_RAD;
				out.stanceLeftLegX  = -14.0f * Mth.DEG_TO_RAD;
				out.setClawAngles(0.0f, 0.0f, 0.0f);
			}
			case DravensClawStateS2CPacket.ANIM_COMBO_2 -> {
				out.bodyY =  44.0f * Mth.DEG_TO_RAD;
				out.rightArmX = (-114.0f + breath) * Mth.DEG_TO_RAD;
				out.rightArmY =   32.0f * Mth.DEG_TO_RAD;
				out.rightArmZ =  -16.0f * Mth.DEG_TO_RAD;
				out.leftArmX  =  -24.0f * Mth.DEG_TO_RAD;
				out.leftArmY  =   -8.0f * Mth.DEG_TO_RAD;
				out.leftArmZ  =  -12.0f * Mth.DEG_TO_RAD;
				out.stanceRightLegX = -14.0f * Mth.DEG_TO_RAD;
				out.stanceLeftLegX  =  14.0f * Mth.DEG_TO_RAD;
				out.setClawAngles(0.0f, 0.0f, 0.0f);
			}
			case DravensClawStateS2CPacket.ANIM_COMBO_3 -> {
				out.bodyY = -48.0f * Mth.DEG_TO_RAD;
				out.pelvisDropY = 0.90f + breath * 0.05f;
				out.rightArmX = (-84.0f + breath) * Mth.DEG_TO_RAD;
				out.rightArmY = -44.0f * Mth.DEG_TO_RAD;
				out.rightArmZ =  -6.0f * Mth.DEG_TO_RAD;
				out.leftArmX  =  22.0f * Mth.DEG_TO_RAD;
				out.leftArmY  = -10.0f * Mth.DEG_TO_RAD;
				out.leftArmZ  = -16.0f * Mth.DEG_TO_RAD;
				out.stanceRightLegX =  14.0f * Mth.DEG_TO_RAD;
				out.stanceLeftLegX  = -16.0f * Mth.DEG_TO_RAD;
				out.setClawAngles(0.0f, 0.0f, 0.0f);
			}
			case DravensClawStateS2CPacket.ANIM_COMBO_4 -> {
				out.bodyY = -30.0f * Mth.DEG_TO_RAD;
				out.pelvisDropY = 1.10f + breath * 0.05f;
				out.rightArmX = (-90.0f + breath * 0.6f) * Mth.DEG_TO_RAD;
				out.rightArmY =   0.0f;
				out.rightArmZ =   0.0f;
				out.leftArmX  =  32.0f * Mth.DEG_TO_RAD;
				out.leftArmY  =  12.0f * Mth.DEG_TO_RAD;
				out.leftArmZ  = -14.0f * Mth.DEG_TO_RAD;
				out.stanceRightLegX =  16.0f * Mth.DEG_TO_RAD;
				out.stanceLeftLegX  = -18.0f * Mth.DEG_TO_RAD;
				out.setClawAngles(0.0f, 0.0f, 0.0f);
			}
			default -> evaluateIdlePose(breath, out);
		}
	}

	private static void lerpPose(PoseSnapshot a, PoseSnapshot b, float t, PoseSnapshot out) {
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
		out.clawRot.set(a.clawRot).slerp(b.clawRot, t);
		out.lockFullFootwork = false;
		out.isCombatAction = t < 0.5f;
		out.isSprint = false;
	}
}

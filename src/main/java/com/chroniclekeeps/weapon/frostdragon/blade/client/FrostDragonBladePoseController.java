package com.chroniclekeeps.weapon.frostdragon.blade.client;

import com.chroniclekeeps.weapon.frostdragon.WeaponActionTimeline;
import com.chroniclekeeps.weapon.frostdragon.blade.FrostBladeStateS2CPacket;
import com.chroniclekeeps.weapon.frostdragon.blade.FrostDragonBladeItem;
import com.chroniclekeeps.weapon.frostdragon.client.FrostWeaponFirstPersonArmRenderer;
import com.chroniclekeeps.weapon.frostdragon.client.WeaponPoseBlender;
import com.chroniclekeeps.weapon.frostdragon.client.WeaponPoseBlender.FpSnapshot;
import com.chroniclekeeps.weapon.frostdragon.client.WeaponPoseBlender.PoseSnapshot;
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
 * Katana-Fluid Pure Melee Pose &amp; Render Controller for <b>Băng Long Tinh Kiếm</b> ({@link FrostDragonBladeItem}).
 *
 * <ul>
 *   <li><b>Combo Follow-Through Hold &amp; Zero-Snap Chaining:</b> Holds each Combo's follow-through stance smoothly
 *       across the {@code 0.80s} chain window (with gentle decelerating breath) so Combo 1 -&gt; 2 -&gt; 3 -&gt; 4 -&gt; 5
 *       flows directly end-to-end with ZERO snap back to upright Idle; when the window expires, returns via
 *       6-tick {@code easeInOutCubic}!</li>
 *   <li><b>1:1 Full-Frame F1 &amp; F5 Sync:</b> Both views read {@code exactTick = anim.exactTick(partialTick)}
 *       and sweep boldly across the entire viewport along the exact crescent plane!</li>
 *   <li><b>Dead-Level Skill {@code [R]} Thrust:</b> In both F5 and F1, the entire arm &amp; blade thrust dead parallel
 *       to the ground along the crosshair (NEVER pointing down into grass!).</li>
 * </ul>
 */
public final class FrostDragonBladePoseController {
	public static final int WEAPON_TAG = 101;
	/** Converted eagle_claw spans 41.16u (-8.66..+32.50) -> 0.59f yields exact ~1.52 blocks! */
	public static final float THIRD_PERSON_SCALE = 0.59f;
	private static final float IDLE_BREATH_OMEGA = Mth.TWO_PI / 44.0f;

	private static final PoseSnapshot TARGET_TP = new PoseSnapshot();
	private static final PoseSnapshot HOLD_SCRATCH = new PoseSnapshot();
	private static final PoseSnapshot IDLE_SCRATCH = new PoseSnapshot();
	private static final FpSnapshot TARGET_FP = new FpSnapshot();

	private FrostDragonBladePoseController() {}

	public static boolean isWieldingBlade(LivingEntity entity) {
		return entity instanceof Player player
			&& player.getMainHandItem().getItem() instanceof FrostDragonBladeItem;
	}

	/**
	 * Single authoritative predicate enforcing the <b>Zero-Duplicate Lock</b> between
	 * {@link #renderThirdPersonBlade} (right hand) and {@link FrostDragonBladeHipLayer} (left hip):
	 * returns {@code true} strictly while holding {@code frost_dragon_blade} in main hand AND sprinting
	 * outside Guard, Combo, Skill {@code R/G/V}, crouch, swim, or elytra flight.
	 */
	public static boolean isHipSheathedSprint(Player player) {
		if (player == null || !isWieldingBlade(player)) {
			return false;
		}
		if (!player.isSprinting() || player.isCrouching() || player.isFallFlying()
			|| player.isSwimming() || player.isAutoSpinAttack()) {
			return false;
		}
		if (player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND) {
			return false;
		}
		FrostDragonBladeClient.ClientAnimState anim = FrostDragonBladeClient.getAnimState(player.getId());
		return anim == null || !anim.isActive();
	}

	/**
	 * Computes the smooth whole-body {@code PoseStack} Y-spin (in degrees) applied inside
	 * {@code FrostWeaponPlayerRendererMixin} so the entire player (head + body + jacket + arms + legs + sword)
	 * spins as ONE unified rigid body during Combo 5 (<i>Ngưng Sương Liệt Trảm</i>) and Skill {@code [V]} Beat 3!
	 */
	public static float getWholeBodySpinDeg(Player player, float partialTick) {
		FrostDragonBladeClient.ClientAnimState anim = FrostDragonBladeClient.getAnimState(player.getId());
		if (anim == null || !anim.isActive()) {
			return 0.0f;
		}
		float tTick = anim.exactTick(partialTick);
		if (anim.animId == FrostBladeStateS2CPacket.ANIM_COMBO_5) {
			// 0..4.0t: graceful unified 360° PoseStack spin into overhead diagonal finisher (lands cleanly at 0° at Tick 4.0!)
			if (tTick < 4.0f) {
				float u = Mth.clamp(tTick / 4.0f, 0.0f, 1.0f);
				return 360.0f * easeInOutCubic(u);
			}
		} else if (anim.animId == FrostBladeStateS2CPacket.ANIM_SKILL_V) {
			// Beat 3 (13..19t): unified 360° PoseStack whirlwind slash!
			if (tTick >= 13.0f && tTick < 19.0f) {
				float u = Mth.clamp((tTick - 13.0f) / 6.0f, 0.0f, 1.0f);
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
		if (!(entity instanceof Player player) || !isWieldingBlade(player)) return;
		if (player.isFallFlying() || player.isSwimming() || player.isAutoSpinAttack()) return;

		float partialTick = ageInTicks - player.tickCount;
		float vanillaRightLegX = model.rightLeg.xRot;
		float vanillaLeftLegX  = model.leftLeg.xRot;

		evaluateTargetPose(player, ageInTicks, partialTick, netHeadYaw, limbSwing, limbSwingAmount, TARGET_TP);
		PoseSnapshot blended = WeaponPoseBlender.stepThirdPerson(player.getId(), WEAPON_TAG, ageInTicks, TARGET_TP);

		WeaponPoseBlender.applyToHumanoidModel(
			model, blended, netHeadYaw, headPitch, vanillaRightLegX, vanillaLeftLegX, limbSwing, limbSwingAmount
		);
	}

	public static void renderThirdPersonBlade(
		HumanoidModel<?> parentModel,
		LivingEntity entity,
		ItemStack stack,
		HumanoidArm arm,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		if (!(entity instanceof Player player)) return;
		// Zero-Duplicate Lock: during Sprint, main-hand blade renders exclusively at left_hip via FrostDragonBladeHipLayer!
		if (arm == player.getMainArm() && isHipSheathedSprint(player)) {
			return;
		}
		PoseSnapshot blended = WeaponPoseBlender.getCurrentThirdPerson(player.getId(), WEAPON_TAG);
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
			blended = WeaponPoseBlender.stepThirdPerson(player.getId(), WEAPON_TAG, ageInTicks, TARGET_TP);
		}

		poseStack.pushPose();
		parentModel.translateToHand(arm, poseStack);
		poseStack.translate(blended.handOffX / 16.0f, blended.handOffY / 16.0f, blended.handOffZ / 16.0f);
		poseStack.mulPose(blended.swordRot);
		poseStack.scale(THIRD_PERSON_SCALE, THIRD_PERSON_SCALE, THIRD_PERSON_SCALE);

		FrostDragonBladeItemRenderer.getShared().renderCenteredAtGrip(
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
	// FIRST-PERSON 1:1 FULL-FRAME KATANA SWEEP + COMBO HOLD
	// =========================================================================

	public static void renderFirstPersonBlade(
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
		float armLag  = Mth.sin((age - 6.0f) * IDLE_BREATH_OMEGA) * 0.006f;

		float idleTx = 0.44f;
		float idleTy = -0.34f + breathe + armLag;
		float idleTz = -0.64f;
		float idleRx = -15.0f;
		float idleRy = 12.0f;
		float idleRz = 10.0f;

		float tx = idleTx, ty = idleTy, tz = idleTz, rx = idleRx, ry = idleRy, rz = idleRz;
		float fpSpeed = SPEED_FP_STANCE;

		FrostDragonBladeClient.ClientAnimState anim = FrostDragonBladeClient.getAnimState(player.getId());
		boolean guarding = player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND;
		boolean sprinting = player.isSprinting() && !guarding && (anim == null || !anim.isActive());

		if (anim != null && anim.isActive()) {
			float tTick = anim.exactTick(partialTick);
			fpSpeed = SPEED_FP_COMBAT;
			switch (anim.animId) {
				case FrostBladeStateS2CPacket.ANIM_COMBO_1 -> {
					// 8t: compact Katana-reach UR->LL diagonal cut (hands stay within [-0.22..+0.56], tz >= -0.72)
					if (tTick < 1.5f) {
						float t = easeOutCubic(tTick / 1.5f);
						tx += 0.12f * t; ty += 0.16f * t; tz += 0.04f * t;
						rx -= 16.0f * t; ry -= 30.0f * t; rz -= 38.0f * t;
					} else if (tTick < 4.2f) {
						float u = easeInOutQuint((tTick - 1.5f) / 2.7f);
						tx += Mth.lerp(u, 0.12f, -0.64f);
						ty += Mth.lerp(u, 0.16f, -0.10f);
						tz += Mth.lerp(u, 0.04f, -0.08f);
						rx += Mth.lerp(u, -16.0f, -50.0f);
						ry += Mth.lerp(u, -30.0f, 100.0f);
						rz += Mth.lerp(u, -38.0f, 82.0f);
					} else {
						float os = (tTick < 5.8f) ? Mth.sin(((tTick - 4.2f) / 1.6f) * Mth.PI) : 0.0f;
						tx -= 0.64f + 0.02f * os; ty -= 0.10f; tz -= 0.08f;
						rx -= 50.0f + 3.0f * os; ry += 100.0f + 5.0f * os; rz += 82.0f + 4.0f * os;
					}
				}
				case FrostBladeStateS2CPacket.ANIM_COMBO_2 -> {
					// 8t: chains directly from left hold -> blazing rising LL->UR slash within compact Katana reach
					if (tTick < 1.5f) {
						float t = easeOutCubic(tTick / 1.5f);
						tx += Mth.lerp(t, -0.64f, -0.58f);
						ty += Mth.lerp(t, -0.10f, -0.14f);
						tz += Mth.lerp(t, -0.08f, -0.04f);
						rx += Mth.lerp(t, -50.0f, 20.0f);
						ry += Mth.lerp(t, 100.0f, 78.0f);
						rz += Mth.lerp(t, 82.0f, 92.0f);
					} else if (tTick < 4.2f) {
						float u = easeInOutQuint((tTick - 1.5f) / 2.7f);
						tx += Mth.lerp(u, -0.58f, 0.10f);
						ty += Mth.lerp(u, -0.14f, 0.16f);
						tz += Mth.lerp(u, -0.04f, -0.02f);
						rx += Mth.lerp(u, 20.0f, -32.0f);
						ry += Mth.lerp(u, 78.0f, -34.0f);
						rz += Mth.lerp(u, 92.0f, -54.0f);
					} else {
						float os = (tTick < 5.8f) ? Mth.sin(((tTick - 4.2f) / 1.6f) * Mth.PI) : 0.0f;
						tx += 0.10f + 0.02f * os; ty += 0.16f + 0.01f * os; tz -= 0.02f;
						rx -= 32.0f + 3.0f * os; ry -= 34.0f + 5.0f * os; rz -= 54.0f + 4.0f * os;
					}
				}
				case FrostBladeStateS2CPacket.ANIM_COMBO_3 -> {
					// 9t: dead-flat 165° R->L horizontal sweep within compact Katana reach
					if (tTick < 1.8f) {
						float t = easeOutCubic(tTick / 1.8f);
						tx += 0.12f * t; ty += 0.02f * t; tz += 0.04f * t;
						rx -= 72.0f * t; ry -= 64.0f * t; rz -= 16.0f * t;
					} else if (tTick < 4.8f) {
						float u = easeInOutQuint((tTick - 1.8f) / 3.0f);
						tx += Mth.lerp(u, 0.12f, -0.68f);
						ty -= 0.02f * u;
						tz += Mth.lerp(u, 0.04f, -0.08f);
						rx -= 72.0f;
						ry += Mth.lerp(u, -64.0f, 90.0f);
						rz += Mth.lerp(u, -16.0f, 16.0f);
					} else {
						float os = (tTick < 6.4f) ? Mth.sin(((tTick - 4.8f) / 1.6f) * Mth.PI) : 0.0f;
						tx -= 0.68f + 0.02f * os; ty -= 0.02f; tz -= 0.08f;
						rx -= 72.0f; ry += 90.0f + 4.0f * os; rz += 16.0f;
					}
				}
				case FrostBladeStateS2CPacket.ANIM_COMBO_4 -> {
					// 9t: Katana-style angled forward thrust from lower-right (tx=+0.20, tz=-0.80 — never over-extended!)
					if (tTick < 1.8f) {
						float t = easeOutCubic(tTick / 1.8f);
						tx += 0.06f * t; ty -= 0.06f * t; tz += 0.10f * t;
						rx -= 46.0f * t; ry -= 8.0f * t; rz -= 8.0f * t;
					} else if (tTick < 4.5f) {
						float u = easeOutCubic((tTick - 1.8f) / 2.7f);
						tx += Mth.lerp(u, 0.06f, -0.24f);
						ty += Mth.lerp(u, -0.06f, 0.08f);
						tz += Mth.lerp(u, 0.10f, -0.16f);
						rx += Mth.lerp(u, -46.0f, -75.0f);
						ry += Mth.lerp(u, -8.0f, -8.0f);
						rz += Mth.lerp(u, -8.0f, -10.0f);
					} else {
						tx -= 0.24f; ty += 0.08f; tz -= 0.16f;
						rx -= 75.0f; ry -= 8.0f; rz -= 10.0f;
					}
				}
				case FrostBladeStateS2CPacket.ANIM_COMBO_5 -> {
					// 12t: compact Katana overhead hoist (ty <= -0.16) -> crashing diagonal finisher -> smooth recover
					if (tTick < 4.0f) {
						float t = easeOutCubic(tTick / 4.0f);
						tx += -0.18f * t; ty += 0.18f * t; tz += 0.04f * t;
						rx += 44.0f * t; ry -= 16.0f * t; rz -= 22.0f * t;
					} else if (tTick < 7.2f) {
						float u = easeInOutQuint((tTick - 4.0f) / 3.2f);
						tx += Mth.lerp(u, -0.18f, -0.62f);
						ty += Mth.lerp(u, 0.18f, -0.16f);
						tz += Mth.lerp(u, 0.04f, -0.10f);
						rx += Mth.lerp(u, 44.0f, -88.0f);
						ry += Mth.lerp(u, -16.0f, 74.0f);
						rz += Mth.lerp(u, -22.0f, 52.0f);
					} else if (tTick < 9.5f) {
						float os = (tTick < 8.4f) ? Mth.sin(((tTick - 7.2f) / 1.2f) * Mth.PI) : 0.0f;
						tx -= 0.62f + 0.02f * os; ty -= 0.16f + 0.01f * os; tz -= 0.10f;
						rx -= 88.0f + 3.0f * os; ry += 74.0f; rz += 52.0f;
					} else {
						float r = easeInOutCubic((tTick - 9.5f) / 2.5f);
						tx += Mth.lerp(r, -0.62f, 0.0f); ty += Mth.lerp(r, -0.16f, 0.0f); tz += Mth.lerp(r, -0.10f, 0.0f);
						rx += Mth.lerp(r, -88.0f, 0.0f); ry += Mth.lerp(r, 74.0f, 0.0f); rz += Mth.lerp(r, 52.0f, 0.0f);
						fpSpeed = SPEED_FP_STANCE;
					}
				}
				case FrostBladeStateS2CPacket.ANIM_SKILL_V -> {
					// 40t: 5 compact Katana-reach synced melee cuts -> vertical finisher -> smooth recover
					if (tTick < 7.0f) {
						float u = easeInOutQuint(tTick / 7.0f);
						tx += Mth.lerp(u, 0.12f, -0.66f);
						ty += Mth.lerp(u, 0.04f, -0.04f);
						tz += Mth.lerp(u, 0.04f, -0.08f);
						rx -= 52.0f * u;
						ry += Mth.lerp(u, -38.0f, 110.0f);
						rz += Mth.lerp(u, -70.0f, 86.0f);
					} else if (tTick < 13.0f) {
						float u = easeInOutQuint((tTick - 7.0f) / 6.0f);
						tx += Mth.lerp(u, -0.66f, 0.12f);
						ty += Mth.lerp(u, -0.10f, 0.16f);
						tz -= 0.06f;
						rx += Mth.lerp(u, 18.0f, -34.0f);
						ry += Mth.lerp(u, 88.0f, -38.0f);
						rz += Mth.lerp(u, 84.0f, -58.0f);
					} else if (tTick < 19.0f) {
						float u = easeInOutQuint((tTick - 13.0f) / 6.0f);
						float arc = Mth.sin(u * Mth.PI);
						tx += Mth.lerp(u, 0.12f, -0.68f);
						ty += -0.04f - 0.06f * arc;
						tz += -0.06f - 0.04f * arc;
						rx += -54.0f - 10.0f * arc;
						ry += Mth.lerp(u, -44.0f, 130.0f);
						rz += Mth.lerp(u, -80.0f, 96.0f);
					} else if (tTick < 25.0f) {
						float u = easeInOutQuint((tTick - 19.0f) / 6.0f);
						tx += Mth.lerp(u, 0.12f, -0.66f);
						ty += Mth.lerp(u, 0.16f, -0.12f);
						tz += Mth.lerp(u, 0.04f, -0.08f);
						rx += Mth.lerp(u, -16.0f, -54.0f);
						ry += Mth.lerp(u, -30.0f, 102.0f);
						rz += Mth.lerp(u, -40.0f, 82.0f);
					} else if (tTick < 34.0f) {
						if (tTick < 28.0f) {
							float t = easeOutCubic((tTick - 25.0f) / 3.0f);
							tx += Mth.lerp(t, -0.16f, -0.20f);
							ty += Mth.lerp(t, 0.08f, 0.18f);
							tz += 0.04f;
							rx += Mth.lerp(t, 20.0f, 50.0f);
							ry -= 12.0f; rz -= 12.0f;
						} else if (tTick < 32.0f) {
							float u = easeInOutQuint((tTick - 28.0f) / 4.0f);
							tx -= 0.20f;
							ty += Mth.lerp(u, 0.18f, -0.18f);
							tz += Mth.lerp(u, 0.04f, -0.10f);
							rx += Mth.lerp(u, 50.0f, -88.0f);
							ry -= 12.0f; rz -= 12.0f;
						} else {
							float os = Mth.sin(((tTick - 32.0f) / 2.0f) * Mth.PI);
							tx -= 0.20f; ty -= 0.18f + 0.02f * os; tz -= 0.10f;
							rx -= 88.0f + 4.0f * os; ry -= 12.0f; rz -= 12.0f;
						}
					} else {
						float r = easeInOutCubic((tTick - 34.0f) / 6.0f);
						tx += Mth.lerp(r, -0.20f, 0.0f); ty += Mth.lerp(r, -0.18f, 0.0f); tz += Mth.lerp(r, -0.10f, 0.0f);
						rx += Mth.lerp(r, -88.0f, 0.0f); ry += Mth.lerp(r, -12.0f, 0.0f); rz += Mth.lerp(r, -12.0f, 0.0f);
						fpSpeed = SPEED_FP_STANCE;
					}
				}
				case FrostBladeStateS2CPacket.ANIM_PARRY_FLASH -> {
					float p = anim.progress(partialTick);
					float burst = Mth.sin(p * Mth.PI);
					tx += 0.10f * burst; ty += 0.10f * burst; tz -= 0.06f * burst;
					ry -= 44.0f * burst; rz -= 50.0f * burst;
				}
				case FrostBladeStateS2CPacket.ANIM_PARRY_COUNTER -> {
					if (tTick < 2.0f) {
						float t = easeOutCubic(tTick / 2.0f);
						tx += 0.10f * t; ry -= 28.0f * t; rz -= 44.0f * t;
					} else if (tTick < 7.0f) {
						float u = easeInOutQuint((tTick - 2.0f) / 5.0f);
						tx += Mth.lerp(u, 0.10f, -0.66f);
						ty += 0.04f * u; tz -= 0.10f * u;
						rx -= 40.0f * u;
						ry += Mth.lerp(u, -28.0f, 110.0f);
						rz += Mth.lerp(u, -44.0f, 74.0f);
					} else {
						float r = easeInOutCubic((tTick - 7.0f) / 3.0f);
						tx += Mth.lerp(r, -0.66f, 0.0f); ty += Mth.lerp(r, 0.04f, 0.0f); tz += Mth.lerp(r, -0.10f, 0.0f);
						rx += Mth.lerp(r, -40.0f, 0.0f); ry += Mth.lerp(r, 110.0f, 0.0f); rz += Mth.lerp(r, 74.0f, 0.0f);
						fpSpeed = SPEED_FP_STANCE;
					}
				}
				default -> {}
			}
		} else if (!guarding && !sprinting && anim != null && (anim.isHoldingCombo() || anim.isRecoveringCombo())) {
			// KATANA FOLLOW-THROUGH HOLD & 6-TICK SMOOTH RECOVERY IN FIRST-PERSON!
			float[] h = getFpComboHoldDelta(anim.holdAnimId, breathe);
			float weight = anim.isHoldingCombo() ? 1.0f : (1.0f - easeInOutCubic(anim.recoveryFraction(partialTick)));
			tx += h[0] * weight;
			ty += h[1] * weight;
			tz += h[2] * weight;
			rx += h[3] * weight;
			ry += h[4] * weight;
			rz += h[5] * weight;
			fpSpeed = anim.isHoldingCombo() ? 0.65f : SPEED_FP_STANCE;
		} else if (guarding) {
			// Firm 2-Handed Combat Guard in F1 (strict 1:1:1 uniform Katana arm scale for both hands!)
			tx = 0.22f;
			ty = -0.34f + breathe * 0.35f;
			tz = -0.68f;
			rx = -6.0f;
			ry = 28.0f;
			rz = 38.0f;
			fpSpeed = SPEED_FP_STANCE;
		} else if (sprinting) {
			// Damascus Katana F1 Sprint: lowered cleanly toward lower-right edge with gentle stride bob,
			// keeping strict uniform 1:1:1 Katana arm scale (0.68F) and 100% open center crosshair '+'!
			float stride = Mth.sin(age * 0.44f);
			tx = 0.48f + stride * 0.018f;
			ty = -0.46f + Math.abs(stride) * 0.022f;
			tz = -0.66f;
			rx = -22.0f + stride * 2.5f;
			ry = 18.0f;
			rz = -8.0f;
			fpSpeed = SPEED_FP_STANCE;
		}

		// Supporting left hand glides cleanly onto lower hilt for Guard, Combo 5 & Skill V overhead finisher!
		float fpLeftHand = 0.0f;
		if (guarding) {
			fpLeftHand = 1.0f;
		} else if (anim != null && anim.isActive()) {
			float tTick = anim.exactTick(partialTick);
			if (anim.animId == FrostBladeStateS2CPacket.ANIM_COMBO_5 && tTick < 9.2f) {
				fpLeftHand = 1.0f;
			} else if (anim.animId == FrostBladeStateS2CPacket.ANIM_SKILL_V && tTick >= 25.0f && tTick < 34.0f) {
				fpLeftHand = 1.0f;
			}
		}

		// Hard Z-Depth & Katana Viewport Envelope Clamp -> natural uniform 1:1:1 arm NEVER stretches or exposes shoulder!
		tx = Mth.clamp(tx, -0.24f, 0.56f);
		ty = Mth.clamp(ty, -0.52f, -0.16f);
		tz = Mth.clamp(tz, -0.84f, -0.54f);

		TARGET_FP.set(tx, ty, tz, rx, ry, rz, fpLeftHand, fpSpeed);
		FpSnapshot fp = WeaponPoseBlender.stepFirstPerson(WEAPON_TAG, age, TARGET_FP);

		boolean lockEquip = guarding || (anim != null && anim.isActive());
		float finalTy = fp.ty - (lockEquip ? 0.0f : equipProgress * 0.48f);

		poseStack.pushPose();
		poseStack.translate(fp.tx, finalTy, fp.tz);
		poseStack.mulPose(Axis.YP.rotationDegrees(fp.ry));
		poseStack.mulPose(Axis.XP.rotationDegrees(fp.rx));
		poseStack.mulPose(Axis.ZP.rotationDegrees(fp.rz));

		float fpScale = 0.40f;
		poseStack.scale(fpScale, fpScale, fpScale);

		FrostDragonBladeItemRenderer.getShared().renderCenteredAtGrip(
			stack,
			ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
			poseStack,
			bufferSource,
			packedLight,
			OverlayTexture.NO_OVERLAY
		);
		poseStack.popPose();

		// Strict uniform 1:1:1 Katana-scale player skin arm(s) + Sleeve welded to the black hilt!
		FrostWeaponFirstPersonArmRenderer.renderGripArms(
			player, poseStack, bufferSource, packedLight,
			fp.tx, finalTy, fp.tz,
			fp.rx, fp.ry, fp.rz,
			FrostWeaponFirstPersonArmRenderer.KATANA_ARM_SCALE,
			-0.012f, -0.092f, fp.leftHandWeight
		);
	}

	private static float[] getFpComboHoldDelta(byte holdAnimId, float breathe) {
		return switch (holdAnimId) {
			case FrostBladeStateS2CPacket.ANIM_COMBO_1 ->
				new float[]{-0.64f, -0.10f + breathe, -0.08f, -50.0f, 100.0f, 82.0f};
			case FrostBladeStateS2CPacket.ANIM_COMBO_2 ->
				new float[]{ 0.10f,  0.16f + breathe, -0.02f, -32.0f, -34.0f, -54.0f};
			case FrostBladeStateS2CPacket.ANIM_COMBO_3 ->
				new float[]{-0.68f, -0.02f + breathe, -0.08f, -72.0f,  90.0f,  16.0f};
			case FrostBladeStateS2CPacket.ANIM_COMBO_4 ->
				new float[]{-0.24f,  0.08f + breathe, -0.16f, -75.0f,  -8.0f, -10.0f};
			default -> new float[]{0, 0, 0, 0, 0, 0};
		};
	}

	// =========================================================================
	// TARGET POSE EVALUATION (F5 HUMANOID — KATANA FOLLOW-THROUGH HOLD!)
	// =========================================================================

	private static void evaluateTargetPose(
		Player player, float ageInTicks, float partialTick, float netHeadYawDeg,
		float limbSwing, float limbSwingAmount, PoseSnapshot out
	) {
		out.reset();
		float breathe    = Mth.sin(ageInTicks * IDLE_BREATH_OMEGA);
		float armBreathe = Mth.sin((ageInTicks - 6.0f) * IDLE_BREATH_OMEGA);
		float aimYawRad  = Mth.clamp(netHeadYawDeg * Mth.DEG_TO_RAD, -0.55f, 0.55f);
		boolean guarding = player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND;
		FrostDragonBladeClient.ClientAnimState anim = FrostDragonBladeClient.getAnimState(player.getId());

		if (anim != null && anim.isActive()) {
			float tTick = anim.exactTick(partialTick);
			out.isCombatAction = true;
			switch (anim.animId) {
				case FrostBladeStateS2CPacket.ANIM_COMBO_1 -> evalCombo1(tTick, out);
				case FrostBladeStateS2CPacket.ANIM_COMBO_2 -> evalCombo2(tTick, out);
				case FrostBladeStateS2CPacket.ANIM_COMBO_3 -> evalCombo3(tTick, out);
				case FrostBladeStateS2CPacket.ANIM_COMBO_4 -> evalThrust(tTick, aimYawRad, out);
				case FrostBladeStateS2CPacket.ANIM_COMBO_5 -> evalCombo5(tTick, out);
				case FrostBladeStateS2CPacket.ANIM_PARRY_FLASH -> evalParryFlash(anim.progress(partialTick), out);
				case FrostBladeStateS2CPacket.ANIM_PARRY_COUNTER -> evalParryCounter(tTick, out);
				case FrostBladeStateS2CPacket.ANIM_SKILL_V -> evalSkillV(tTick, out);
				default -> evalIdle(breathe, armBreathe, out);
			}
			return;
		}

		if (guarding) {
			// GROUNDED TWO-HANDED WIDE V-STANCE GUARD (upright spine bodyX = 0°, bodyY = +28°, pelvisDropY = +1.0F):
			//   - Wide planted V-stance when stationary (leftLeg -18°/-11°, rightLeg +18°/+11°, leg.yRot = 0°),
			//     smoothly blending into clean vanilla footwork via moveBlend when walking while guarding!
			//   - Right hand (-62°, -24°, +10°) + Left hand braced solidly onto lower hilt (twoHandBlend = 1.0F),
			//     slanted 38° bottom-right -> top-left at +0.42..0.45b in front of chest with face 100% open!
			out.isGuardStance = true;
			out.bodyX = 0.0f;
			out.bodyY = 28.0f * Mth.DEG_TO_RAD;
			out.bodyZ = 0.0f;
			out.pelvisDropY = 1.0f;
			out.setSymmetricVStance(11.0f);
			out.stanceLeftLegX  = -18.0f * Mth.DEG_TO_RAD;
			out.stanceRightLegX =  18.0f * Mth.DEG_TO_RAD;
			out.rightArmX = -62.0f * Mth.DEG_TO_RAD;
			out.rightArmY = -24.0f * Mth.DEG_TO_RAD;
			out.rightArmZ =  10.0f * Mth.DEG_TO_RAD;
			out.leftArmX  = -58.0f * Mth.DEG_TO_RAD;
			out.leftArmY  =  34.0f * Mth.DEG_TO_RAD;
			out.leftArmZ  =  -8.0f * Mth.DEG_TO_RAD;
			out.handOffX = -0.6f;
			out.handOffY = 10.6f;
			out.handOffZ = -3.2f;
			out.setWeaponAngles(0.0f, -116.0f, 26.7f, -58.7f);
			out.twoHandBlend = 1.0f;
			out.blendSpeed = SPEED_STANCE;
			return;
		}

		if (isHipSheathedSprint(player)) {
			// DAMASCUS KATANA 1:1 UPRIGHT LEFT-HIP WAIST SPRINT:
			//   - bodyX = 0.0°, bodyY = 0.0°, bodyZ = 0.0°, pelvisDropY = 0.0F (exact Katana KP_SHEATHED_IDLE upright spine!)
			//   - leftArm HARD-LOCKED onto black hilt right behind dragon crossguard at left waist (-34°, +14°, -6°),
			//     with ZERO limbSwing detachment (only +-1.5° in-phase bob synced 1:1 to FrostDragonBladeHipLayer!)
			//   - rightArm relaxed natural run rhythm along right flank (+8° ± 14° damped swing, 0°, +8°)
			//   - main-hand blade hidden & rendered exclusively on left_hip via FrostDragonBladeHipLayer!
			float rightSwingDeg = Mth.sin(limbSwing * 0.6662f) * 14.0f * Mth.clamp(limbSwingAmount, 0.0f, 1.0f);
			out.isSprint = true;
			out.keepSprintBodyYaw = true;
			out.keepSprintLeftArm = true;
			out.bodyX = 0.0f;
			out.bodyY = 0.0f;
			out.bodyZ = 0.0f;
			out.pelvisDropY = 0.0f;
			out.setSymmetricVStance(0.0f);
			out.rightArmX = (8.0f + rightSwingDeg) * Mth.DEG_TO_RAD;
			out.rightArmY = 0.0f;
			out.rightArmZ = 8.0f * Mth.DEG_TO_RAD;
			out.leftArmX  = -34.0f * Mth.DEG_TO_RAD;
			out.leftArmY  =  14.0f * Mth.DEG_TO_RAD;
			out.leftArmZ  =  -6.0f * Mth.DEG_TO_RAD;
			out.handOffX = -0.6f;
			out.handOffY =  9.5f;
			out.handOffZ = -0.6f;
			out.setWeaponAngles(50.0f, -14.0f, 48.0f, -50.0f);
			out.blendSpeed = SPEED_SPRINT_CLEAR;
			return;
		}

		// KATANA COMBO FOLLOW-THROUGH HOLD (0.80s) & 6-TICK SMOOTH RECOVERY!
		if (anim != null && anim.isHoldingCombo()) {
			evalComboHoldPose(anim.holdAnimId, breathe, aimYawRad, out);
			out.isCombatAction = true;
			out.blendSpeed = 0.58f;
			return;
		}
		if (anim != null && anim.isRecoveringCombo()) {
			float rec = easeInOutCubic(anim.recoveryFraction(partialTick));
			HOLD_SCRATCH.reset();
			IDLE_SCRATCH.reset();
			evalComboHoldPose(anim.holdAnimId, breathe, aimYawRad, HOLD_SCRATCH);
			evalIdle(breathe, armBreathe, IDLE_SCRATCH);
			lerpPoseSnapshot(HOLD_SCRATCH, IDLE_SCRATCH, rec, out);
			out.blendSpeed = SPEED_RECOVERY;
			return;
		}

		evalIdle(breathe, armBreathe, out);
	}

	private static void evalIdle(float breathe, float armBreathe, PoseSnapshot out) {
		// Alert Swordsman Idle: bodyY +18°, pelvisDropY +0.7F, 44t breath, sword angled down-forward-right!
		out.bodyX = (2.0f + breathe * 1.2f) * Mth.DEG_TO_RAD;
		out.bodyY = 18.0f * Mth.DEG_TO_RAD;
		out.pelvisDropY = 0.7f + breathe * 0.08f;
		out.stanceLeftLegX  = -8.0f * Mth.DEG_TO_RAD;
		out.leftLegZ        = -5.0f * Mth.DEG_TO_RAD;
		out.stanceRightLegX = 10.0f * Mth.DEG_TO_RAD;
		out.rightLegZ       =  6.0f * Mth.DEG_TO_RAD;
		out.rightArmX = (-16.0f + armBreathe * 1.5f) * Mth.DEG_TO_RAD;
		out.rightArmY = -6.0f * Mth.DEG_TO_RAD;
		out.rightArmZ = (14.0f + armBreathe * 0.7f) * Mth.DEG_TO_RAD;
		out.leftArmX  = (10.0f - armBreathe * 1.3f) * Mth.DEG_TO_RAD;
		out.leftArmY  = 0.0f;
		out.leftArmZ  = (-16.0f - armBreathe * 0.6f) * Mth.DEG_TO_RAD;
		out.handOffX = -0.6f;
		out.handOffY = 9.5f;
		out.handOffZ = -0.6f;
		out.setWeaponAngles(50.0f, -14.0f, 48.0f, -50.0f);
		out.blendSpeed = SPEED_RECOVERY;
	}

	/** Holds the exact upright, Blade-to-Arc locked follow-through pose at the end of Combo 1..4! */
	private static void evalComboHoldPose(byte holdAnimId, float breathe, float aimYawRad, PoseSnapshot out) {
		out.bodyZ = 0.0f;
		out.setSymmetricVStance(11.0f);
		switch (holdAnimId) {
			case FrostBladeStateS2CPacket.ANIM_COMBO_1 -> {
				// Proud follow-through on LEFT after UR->LL cut (bodyY -46°, active counterbalance leftArm back-left!)
				out.stanceLeftLegX  = -16.0f * Mth.DEG_TO_RAD;
				out.stanceRightLegX =  16.0f * Mth.DEG_TO_RAD;
				out.bodyX = (6.0f + breathe * 0.7f) * Mth.DEG_TO_RAD;
				out.bodyY = -46.0f * Mth.DEG_TO_RAD;
				out.pelvisDropY = 1.05f + breathe * 0.05f;
				out.rightArmX = (-46.0f + breathe * 1.0f) * Mth.DEG_TO_RAD;
				out.rightArmY = -50.0f * Mth.DEG_TO_RAD;
				out.rightArmZ = -6.0f * Mth.DEG_TO_RAD;
				out.leftArmX  = (26.0f - breathe * 1.0f) * Mth.DEG_TO_RAD;
				out.leftArmY  = -10.0f * Mth.DEG_TO_RAD;
				out.leftArmZ  = -20.0f * Mth.DEG_TO_RAD;
				out.setWeaponAngles(0.0f, -32.0f, 96.0f, 52.0f);
			}
			case FrostBladeStateS2CPacket.ANIM_COMBO_2 -> {
				// Proud follow-through HIGH-RIGHT after LL->UR cut (bodyY +48°, leftArm forward counterbalance!)
				out.stanceLeftLegX  =  16.0f * Mth.DEG_TO_RAD;
				out.stanceRightLegX = -16.0f * Mth.DEG_TO_RAD;
				out.bodyX = (4.0f + breathe * 0.7f) * Mth.DEG_TO_RAD;
				out.bodyY = 48.0f * Mth.DEG_TO_RAD;
				out.pelvisDropY = 0.85f + breathe * 0.05f;
				out.rightArmX = (-126.0f + breathe * 1.1f) * Mth.DEG_TO_RAD;
				out.rightArmY = 48.0f * Mth.DEG_TO_RAD;
				out.rightArmZ = 8.0f * Mth.DEG_TO_RAD;
				out.leftArmX  = (-26.0f - breathe * 1.0f) * Mth.DEG_TO_RAD;
				out.leftArmY  = 18.0f * Mth.DEG_TO_RAD;
				out.leftArmZ  = -18.0f * Mth.DEG_TO_RAD;
				out.setWeaponAngles(0.0f, 30.0f, 68.0f, -128.0f);
			}
			case FrostBladeStateS2CPacket.ANIM_COMBO_3 -> {
				// Proud follow-through FAR-LEFT with DEAD-FLAT HORIZONTAL blade (bodyY -52°, weaponPitch +86°)!
				out.setSymmetricVStance(12.0f);
				out.stanceLeftLegX  = -20.0f * Mth.DEG_TO_RAD;
				out.stanceRightLegX =  20.0f * Mth.DEG_TO_RAD;
				out.bodyX = (7.0f + breathe * 0.7f) * Mth.DEG_TO_RAD;
				out.bodyY = -52.0f * Mth.DEG_TO_RAD;
				out.pelvisDropY = 1.15f + breathe * 0.05f;
				out.rightArmX = (-88.0f + breathe * 0.9f) * Mth.DEG_TO_RAD;
				out.rightArmY = -52.0f * Mth.DEG_TO_RAD;
				out.rightArmZ = 0.0f;
				out.leftArmX  = (28.0f - breathe * 1.0f) * Mth.DEG_TO_RAD;
				out.leftArmY  = -14.0f * Mth.DEG_TO_RAD;
				out.leftArmZ  = -22.0f * Mth.DEG_TO_RAD;
				out.setWeaponAngles(0.0f, -38.0f, 86.0f, 90.0f);
			}
			case FrostBladeStateS2CPacket.ANIM_COMBO_4 -> {
				// Deep authoritative Fencing Lunge hold (pelvisDropY +1.50F, bodyY -40°, dead-straight aimYaw)!
				out.setSymmetricVStance(12.0f);
				out.stanceLeftLegX  = -22.0f * Mth.DEG_TO_RAD;
				out.stanceRightLegX =  22.0f * Mth.DEG_TO_RAD;
				out.bodyX = (6.0f + breathe * 0.6f) * Mth.DEG_TO_RAD;
				out.bodyY = -40.0f * Mth.DEG_TO_RAD;
				out.pelvisDropY = 1.50f + breathe * 0.05f;
				out.rightArmX = -Mth.HALF_PI;
				out.rightArmY = aimYawRad;
				out.rightArmZ = 0.0f;
				out.leftArmX  = 28.0f * Mth.DEG_TO_RAD;
				out.leftArmY  = -10.0f * Mth.DEG_TO_RAD;
				out.leftArmZ  = -20.0f * Mth.DEG_TO_RAD;
				out.setWeaponAngles(0.0f, 0.0f, 90.0f, 0.0f);
			}
			default -> evalIdle(breathe, breathe, out);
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
	 * Combo 1 (8t, impact Tick 3): Upright spine (bodyZ = 0°, bodyX +4°..+6°), crisp 1.5t windup ->
	 * razor-fast 2.7t diagonal UR->LL cut driven by hip torque (+44° -> -46°), counterbalance leftArm (+26°, -20°)!
	 */
	private static void evalCombo1(float tTick, PoseSnapshot out) {
		out.bodyZ = 0.0f;
		out.setSymmetricVStance(11.0f);
		out.stanceLeftLegX  = -16.0f * Mth.DEG_TO_RAD;
		out.stanceRightLegX =  16.0f * Mth.DEG_TO_RAD;
		if (tTick < 1.5f) {
			float t = easeOutCubic(tTick / 1.5f);
			out.blendSpeed = SPEED_WINDUP;
			out.bodyX = Mth.lerp(t, 3.0f, 4.0f) * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(t, 18.0f, 44.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = Mth.lerp(t, 0.70f, 0.90f);
			out.rightArmX = Mth.lerp(t, -16.0f, -124.0f) * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(t, -6.0f, 46.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = Mth.lerp(t, 14.0f, 8.0f) * Mth.DEG_TO_RAD;
			out.leftArmX  = Mth.lerp(t, 10.0f, -24.0f) * Mth.DEG_TO_RAD;
			out.leftArmY  = 16.0f * Mth.DEG_TO_RAD * t;
			out.leftArmZ  = Mth.lerp(t, -16.0f, -18.0f) * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, 30.0f, 68.0f, 52.0f);
		} else if (tTick < 4.2f) {
			float t = easeInOutQuint((tTick - 1.5f) / 2.7f);
			out.blendSpeed = SPEED_SLASH;
			out.bodyX = Mth.lerp(t, 4.0f, 6.0f) * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(t, 44.0f, -46.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = Mth.lerp(t, 0.90f, 1.05f);
			out.rightArmX = Mth.lerp(t, -124.0f, -46.0f) * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(t, 46.0f, -50.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = Mth.lerp(t, 8.0f, -6.0f) * Mth.DEG_TO_RAD;
			out.leftArmX  = Mth.lerp(t, -24.0f, 26.0f) * Mth.DEG_TO_RAD;
			out.leftArmY  = Mth.lerp(t, 16.0f, -10.0f) * Mth.DEG_TO_RAD;
			out.leftArmZ  = Mth.lerp(t, -18.0f, -20.0f) * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, Mth.lerp(t, 30.0f, -32.0f), Mth.lerp(t, 68.0f, 96.0f), 52.0f);
		} else {
			float os = (tTick < 5.8f) ? Mth.sin(((tTick - 4.2f) / 1.6f) * Mth.PI) : 0.0f;
			out.blendSpeed = SPEED_SLASH;
			out.bodyX = 6.0f * Mth.DEG_TO_RAD;
			out.bodyY = (-46.0f - 3.0f * os) * Mth.DEG_TO_RAD;
			out.pelvisDropY = 1.05f;
			out.rightArmX = (-46.0f + 2.0f * os) * Mth.DEG_TO_RAD;
			out.rightArmY = (-50.0f - 3.0f * os) * Mth.DEG_TO_RAD;
			out.rightArmZ = -6.0f * Mth.DEG_TO_RAD;
			out.leftArmX  = (26.0f + 3.0f * os) * Mth.DEG_TO_RAD;
			out.leftArmY  = -10.0f * Mth.DEG_TO_RAD;
			out.leftArmZ  = -20.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, -32.0f - 3.0f * os, 96.0f, 52.0f);
		}
	}

	/**
	 * Combo 2 (8t, impact Tick 3): Chains seamlessly from left (-46°) -> razor-fast 2.7t rising LL->UR slash
	 * (+48° hip torque, ZERO bodyZ, active forward-left counterbalance arm)!
	 */
	private static void evalCombo2(float tTick, PoseSnapshot out) {
		out.bodyZ = 0.0f;
		out.setSymmetricVStance(11.0f);
		out.stanceLeftLegX  =  16.0f * Mth.DEG_TO_RAD;
		out.stanceRightLegX = -16.0f * Mth.DEG_TO_RAD;
		if (tTick < 1.5f) {
			float t = easeOutCubic(tTick / 1.5f);
			out.blendSpeed = SPEED_WINDUP;
			out.bodyX = Mth.lerp(t, 6.0f, 7.0f) * Mth.DEG_TO_RAD;
			out.bodyY = -46.0f * Mth.DEG_TO_RAD;
			out.pelvisDropY = Mth.lerp(t, 1.05f, 1.15f);
			out.rightArmX = -46.0f * Mth.DEG_TO_RAD;
			out.rightArmY = -50.0f * Mth.DEG_TO_RAD;
			out.rightArmZ = -6.0f * Mth.DEG_TO_RAD;
			out.leftArmX  = 26.0f * Mth.DEG_TO_RAD;
			out.leftArmY  = -10.0f * Mth.DEG_TO_RAD;
			out.leftArmZ  = -20.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, -32.0f, 98.0f, -128.0f);
		} else if (tTick < 4.2f) {
			float t = easeInOutQuint((tTick - 1.5f) / 2.7f);
			out.blendSpeed = SPEED_SLASH;
			out.bodyX = Mth.lerp(t, 7.0f, 4.0f) * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(t, -46.0f, 48.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = Mth.lerp(t, 1.15f, 0.85f);
			out.rightArmX = Mth.lerp(t, -46.0f, -126.0f) * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(t, -50.0f, 48.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = Mth.lerp(t, -6.0f, 8.0f) * Mth.DEG_TO_RAD;
			out.leftArmX  = Mth.lerp(t, 26.0f, -26.0f) * Mth.DEG_TO_RAD;
			out.leftArmY  = Mth.lerp(t, -10.0f, 18.0f) * Mth.DEG_TO_RAD;
			out.leftArmZ  = Mth.lerp(t, -20.0f, -18.0f) * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, Mth.lerp(t, -32.0f, 30.0f), Mth.lerp(t, 98.0f, 68.0f), -128.0f);
		} else {
			float os = (tTick < 5.8f) ? Mth.sin(((tTick - 4.2f) / 1.6f) * Mth.PI) : 0.0f;
			out.blendSpeed = SPEED_SLASH;
			out.bodyX = 4.0f * Mth.DEG_TO_RAD;
			out.bodyY = (48.0f + 3.0f * os) * Mth.DEG_TO_RAD;
			out.pelvisDropY = 0.85f;
			out.rightArmX = (-126.0f - 3.0f * os) * Mth.DEG_TO_RAD;
			out.rightArmY = (48.0f + 3.0f * os) * Mth.DEG_TO_RAD;
			out.rightArmZ = 8.0f * Mth.DEG_TO_RAD;
			out.leftArmX  = (-26.0f - 3.0f * os) * Mth.DEG_TO_RAD;
			out.leftArmY  = 18.0f * Mth.DEG_TO_RAD;
			out.leftArmZ  = -18.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, 30.0f + 3.0f * os, 68.0f - 2.0f * os, -128.0f);
		}
	}

	/**
	 * Combo 3 — Hàn Phong Hoành Tảo (9t, impact Tick 4): Wide stance, explosive 3.0t flat 165° horizontal sweep
	 * (bodyY +50° -> -52°, ZERO bodyZ, blade flat at +86° pitch, counterbalance leftArm snapping back-left)!
	 */
	private static void evalCombo3(float tTick, PoseSnapshot out) {
		out.bodyZ = 0.0f;
		out.setSymmetricVStance(12.0f);
		out.stanceLeftLegX  = -20.0f * Mth.DEG_TO_RAD;
		out.stanceRightLegX =  20.0f * Mth.DEG_TO_RAD;
		if (tTick < 1.8f) {
			float t = easeOutCubic(tTick / 1.8f);
			out.blendSpeed = SPEED_WINDUP;
			out.bodyX = Mth.lerp(t, 4.0f, 5.0f) * Mth.DEG_TO_RAD;
			out.bodyY = 50.0f * Mth.DEG_TO_RAD;
			out.pelvisDropY = Mth.lerp(t, 0.85f, 1.15f);
			out.rightArmX = Mth.lerp(t, -124.0f, -88.0f) * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(t, 48.0f, 50.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.leftArmX  = -24.0f * Mth.DEG_TO_RAD;
			out.leftArmY  = 18.0f * Mth.DEG_TO_RAD;
			out.leftArmZ  = -18.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, 34.0f, 86.0f, 90.0f);
		} else if (tTick < 4.8f) {
			float t = easeInOutQuint((tTick - 1.8f) / 3.0f);
			out.blendSpeed = SPEED_SLASH;
			out.bodyX = Mth.lerp(t, 5.0f, 7.0f) * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(t, 50.0f, -52.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = 1.15f;
			out.rightArmX = -88.0f * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(t, 50.0f, -52.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.leftArmX  = Mth.lerp(t, -24.0f, 28.0f) * Mth.DEG_TO_RAD;
			out.leftArmY  = Mth.lerp(t, 18.0f, -14.0f) * Mth.DEG_TO_RAD;
			out.leftArmZ  = Mth.lerp(t, -18.0f, -22.0f) * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, Mth.lerp(t, 34.0f, -38.0f), 86.0f, 90.0f);
		} else {
			float os = (tTick < 6.4f) ? Mth.sin(((tTick - 4.8f) / 1.6f) * Mth.PI) : 0.0f;
			out.blendSpeed = SPEED_SLASH;
			out.bodyX = 7.0f * Mth.DEG_TO_RAD;
			out.bodyY = (-52.0f - 3.0f * os) * Mth.DEG_TO_RAD;
			out.pelvisDropY = 1.15f;
			out.rightArmX = -88.0f * Mth.DEG_TO_RAD;
			out.rightArmY = (-52.0f - 3.0f * os) * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.leftArmX  = (28.0f + 3.0f * os) * Mth.DEG_TO_RAD;
			out.leftArmY  = -14.0f * Mth.DEG_TO_RAD;
			out.leftArmZ  = -22.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, -38.0f - 3.0f * os, 86.0f, 90.0f);
		}
	}

	/**
	 * Combo 4 (9t, impact Tick 4): Deep lunge stance (pelvisDropY +1.50F, bodyY -40°, ZERO bodyZ),
	 * dead-straight Body Yaw Compensated piercing thrust right through player crosshair!
	 */
	private static void evalThrust(float tTick, float aimYawRad, PoseSnapshot out) {
		out.bodyZ = 0.0f;
		out.setSymmetricVStance(12.0f);
		out.stanceLeftLegX  = -22.0f * Mth.DEG_TO_RAD;
		out.stanceRightLegX =  22.0f * Mth.DEG_TO_RAD;
		if (tTick < 1.8f) {
			float t = easeOutCubic(tTick / 1.8f);
			out.blendSpeed = SPEED_WINDUP;
			out.bodyX = Mth.lerp(t, 4.0f, 5.0f) * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(t, -20.0f, 34.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = Mth.lerp(t, 1.05f, 1.35f);
			out.rightArmX = Mth.lerp(t, -60.0f, -44.0f) * Mth.DEG_TO_RAD;
			out.rightArmY = 14.0f * Mth.DEG_TO_RAD * t;
			out.rightArmZ = 12.0f * Mth.DEG_TO_RAD;
			out.leftArmX  = -18.0f * Mth.DEG_TO_RAD;
			out.leftArmY  =  12.0f * Mth.DEG_TO_RAD;
			out.leftArmZ  = -14.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, 0.0f, 88.0f, 0.0f);
		} else {
			float u = easeOutCubic(Mth.clamp((tTick - 1.8f) / 2.7f, 0.0f, 1.0f));
			out.blendSpeed = SPEED_SLASH;
			out.bodyX = 6.0f * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(u, 34.0f, -40.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = 1.50f;
			out.rightArmX = -Mth.HALF_PI;
			out.rightArmY = aimYawRad;
			out.rightArmZ = 0.0f;
			out.leftArmX  = 28.0f * Mth.DEG_TO_RAD;
			out.leftArmY  = -10.0f * Mth.DEG_TO_RAD;
			out.leftArmZ  = -20.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, 0.0f, 90.0f, 0.0f);
		}
	}

	/**
	 * Combo 5 — Ngưng Sương Liệt Trảm (12t, impact Tick 6):
	 * Unified 360° PoseStack spin (0..4.0t, ZERO body twist/split) with 2-hand overhead hoist ->
	 * explosive 3.2t diagonal downward finisher (bodyY +28° -> -44°, pelvisDropY +1.60F, ZERO bodyZ) -> smooth recovery!
	 */
	private static void evalCombo5(float tTick, PoseSnapshot out) {
		out.bodyZ = 0.0f;
		out.setSymmetricVStance(12.0f);
		out.stanceLeftLegX  = -20.0f * Mth.DEG_TO_RAD;
		out.stanceRightLegX =  20.0f * Mth.DEG_TO_RAD;
		if (tTick < 4.0f) {
			float t = easeInOutCubic(tTick / 4.0f);
			out.blendSpeed = SPEED_SLASH;
			out.bodyY = Mth.lerp(t, 16.0f, 28.0f) * Mth.DEG_TO_RAD;
			out.bodyX = Mth.lerp(t, 3.0f, 2.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = Mth.lerp(t, 1.00f, 0.80f);
			out.rightArmX = Mth.lerp(t, -40.0f, -152.0f) * Mth.DEG_TO_RAD;
			out.rightArmY = 12.0f * Mth.DEG_TO_RAD * t;
			out.rightArmZ = 8.0f * Mth.DEG_TO_RAD * t;
			out.leftArmX  = -140.0f * Mth.DEG_TO_RAD * t;
			out.leftArmY  =  14.0f * Mth.DEG_TO_RAD * t;
			out.leftArmZ  = -12.0f * Mth.DEG_TO_RAD;
			out.twoHandBlend = 0.85f;
			out.setWeaponAngles(0.0f, 0.0f, Mth.lerp(t, 48.0f, -18.0f), 0.0f);
		} else if (tTick < 7.2f) {
			float t = easeInOutQuint((tTick - 4.0f) / 3.2f);
			out.blendSpeed = SPEED_SLASH;
			out.bodyY = Mth.lerp(t, 28.0f, -44.0f) * Mth.DEG_TO_RAD;
			out.bodyX = Mth.lerp(t, 2.0f, 7.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = Mth.lerp(t, 0.80f, 1.60f);
			out.rightArmX = Mth.lerp(t, -152.0f, -32.0f) * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(t, 12.0f, -36.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = Mth.lerp(t, 8.0f, -6.0f) * Mth.DEG_TO_RAD;
			out.leftArmX  = Mth.lerp(t, -140.0f, 28.0f) * Mth.DEG_TO_RAD;
			out.leftArmY  = Mth.lerp(t, 14.0f, -12.0f) * Mth.DEG_TO_RAD;
			out.leftArmZ  = -22.0f * Mth.DEG_TO_RAD;
			out.twoHandBlend = 0.85f;
			out.setWeaponAngles(0.0f, 12.0f * t, Mth.lerp(t, -18.0f, 92.0f), 18.0f * t);
		} else if (tTick < 9.5f) {
			float os = (tTick < 8.4f) ? Mth.sin(((tTick - 7.2f) / 1.2f) * Mth.PI) : 0.0f;
			out.blendSpeed = SPEED_SLASH;
			out.bodyY = (-44.0f - 3.0f * os) * Mth.DEG_TO_RAD;
			out.bodyX = 7.0f * Mth.DEG_TO_RAD;
			out.pelvisDropY = 1.60f;
			out.rightArmX = (-32.0f + 2.0f * os) * Mth.DEG_TO_RAD;
			out.rightArmY = -36.0f * Mth.DEG_TO_RAD;
			out.rightArmZ = -6.0f * Mth.DEG_TO_RAD;
			out.leftArmX  = 28.0f * Mth.DEG_TO_RAD;
			out.leftArmY  = -12.0f * Mth.DEG_TO_RAD;
			out.leftArmZ  = -22.0f * Mth.DEG_TO_RAD;
			out.twoHandBlend = 0.0f;
			out.setWeaponAngles(0.0f, 12.0f, 92.0f, 18.0f);
		} else {
			evalIdle(0.0f, 0.0f, out);
			out.isCombatAction = true;
			out.blendSpeed = SPEED_RECOVERY;
		}
	}

	private static void evalParryFlash(float p, PoseSnapshot out) {
		out.setSymmetricVStance(14.0f);
		out.lockFullFootwork = true;
		out.stanceRightLegX = 0.24f;
		out.stanceLeftLegX  = -0.26f;
		float burst = Mth.sin(p * Mth.PI);
		out.blendSpeed = SPEED_SLASH;
		out.bodyY = (28.0f + 36.0f * burst) * Mth.DEG_TO_RAD;
		out.pelvisDropY = 1.4f - 0.35f * burst;
		out.rightArmX = (-58.0f - 22.0f * burst) * Mth.DEG_TO_RAD;
		out.rightArmY = (-24.0f + 62.0f * burst) * Mth.DEG_TO_RAD;
		out.rightArmZ = (12.0f + 34.0f * burst) * Mth.DEG_TO_RAD;
		out.leftArmX  = (-46.0f + 22.0f * burst) * Mth.DEG_TO_RAD;
		out.leftArmY  = (26.0f - 18.0f * burst) * Mth.DEG_TO_RAD;
		out.leftArmZ  = -12.0f * Mth.DEG_TO_RAD;
		out.setWeaponAngles(-38.0f + 56.0f * burst, 86.0f - 110.0f * burst, 14.0f - 26.0f * burst, -40.0f + 40.0f * burst);
	}

	private static void evalParryCounter(float tTick, PoseSnapshot out) {
		out.setSymmetricVStance(12.0f);
		out.lockFullFootwork = true;
		out.stanceLeftLegX  = -18.0f * Mth.DEG_TO_RAD;
		out.stanceRightLegX =  18.0f * Mth.DEG_TO_RAD;
		if (tTick < 2.0f) {
			float t = easeOutQuad(tTick / 2.0f);
			out.blendSpeed = SPEED_WINDUP;
			out.bodyX = 6.0f * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(t, 28.0f, 48.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = 1.15f;
			out.rightArmX = -88.0f * Mth.DEG_TO_RAD;
			out.rightArmY = 50.0f * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.leftArmX  = -24.0f * Mth.DEG_TO_RAD;
			out.leftArmZ  = -34.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, 34.0f, 86.0f, 90.0f);
		} else if (tTick < 7.0f) {
			float t = easeInOutQuint((tTick - 2.0f) / 5.0f);
			out.blendSpeed = SPEED_SLASH;
			out.bodyX = 7.0f * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(t, 48.0f, -50.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = 1.20f;
			out.rightArmX = -88.0f * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(t, 50.0f, -52.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.leftArmX  = Mth.lerp(t, -24.0f, 54.0f) * Mth.DEG_TO_RAD;
			out.leftArmY  = -16.0f * Mth.DEG_TO_RAD;
			out.leftArmZ  = -40.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, Mth.lerp(t, 34.0f, -38.0f), 86.0f, 90.0f);
		} else {
			evalIdle(0.0f, 0.0f, out);
			out.isCombatAction = true;
			out.blendSpeed = SPEED_RECOVERY;
		}
	}

	/** Skill [V] — Liên Hoàn Kiếm Vũ (40t): Upright spine (+2°..+6°) across all 5 cuts (Beat 5 slam pelvisDropY +1.6F, bodyX +6°)! */
	private static void evalSkillV(float tTick, PoseSnapshot out) {
		out.setSymmetricVStance(12.0f);
		out.lockFullFootwork = true;
		out.stanceLeftLegX  = -18.0f * Mth.DEG_TO_RAD;
		out.stanceRightLegX =  18.0f * Mth.DEG_TO_RAD;

		if (tTick < 7.0f) {
			float u = easeInOutQuint(tTick / 7.0f);
			out.blendSpeed = SPEED_SLASH;
			out.bodyX = 5.0f * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(u, 46.0f, -48.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = 1.05f;
			out.rightArmX = -88.0f * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(u, 50.0f, -52.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.leftArmX  = Mth.lerp(u, -18.0f, 46.0f) * Mth.DEG_TO_RAD;
			out.leftArmY  = Mth.lerp(u, 14.0f, -14.0f) * Mth.DEG_TO_RAD;
			out.leftArmZ  = -32.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, Mth.lerp(u, 34.0f, -38.0f), 86.0f, 90.0f);
		} else if (tTick < 13.0f) {
			float u = easeInOutQuint((tTick - 7.0f) / 6.0f);
			out.blendSpeed = SPEED_SLASH;
			out.bodyX = Mth.lerp(u, 5.0f, 2.0f) * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(u, -48.0f, 46.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = Mth.lerp(u, 1.10f, 0.75f);
			out.rightArmX = Mth.lerp(u, -46.0f, -128.0f) * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(u, -48.0f, 46.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = Mth.lerp(u, -8.0f, 8.0f) * Mth.DEG_TO_RAD;
			out.leftArmX  = Mth.lerp(u, 42.0f, -24.0f) * Mth.DEG_TO_RAD;
			out.leftArmY  = Mth.lerp(u, -12.0f, 16.0f) * Mth.DEG_TO_RAD;
			out.leftArmZ  = -30.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, Mth.lerp(u, -32.0f, 30.0f), Mth.lerp(u, 98.0f, 68.0f), -128.0f);
		} else if (tTick < 19.0f) {
			// Beat 3: Whole-body 360° PoseStack whirlwind spin; upright spine (+5°) & DEAD-FLAT blade (+86°)!
			float u = easeInOutCubic((tTick - 13.0f) / 6.0f);
			out.blendSpeed = SPEED_SLASH;
			out.bodyX = 5.0f * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(u, 34.0f, -34.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = 1.05f;
			out.rightArmX = -88.0f * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(u, 46.0f, -48.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = 0.0f;
			out.leftArmX  = Mth.lerp(u, -18.0f, 46.0f) * Mth.DEG_TO_RAD;
			out.leftArmY  = -14.0f * Mth.DEG_TO_RAD;
			out.leftArmZ  = -34.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, Mth.lerp(u, 32.0f, -36.0f), 86.0f, 90.0f);
		} else if (tTick < 25.0f) {
			// Beat 4: Upright diagonal UR->LL cut (+44° -> -44°, hit Tick 22!)
			float u = easeInOutQuint((tTick - 19.0f) / 6.0f);
			out.blendSpeed = SPEED_SLASH;
			out.bodyX = 5.0f * Mth.DEG_TO_RAD;
			out.bodyY = Mth.lerp(u, 44.0f, -44.0f) * Mth.DEG_TO_RAD;
			out.pelvisDropY = 1.05f;
			out.rightArmX = Mth.lerp(u, -126.0f, -44.0f) * Mth.DEG_TO_RAD;
			out.rightArmY = Mth.lerp(u, 46.0f, -50.0f) * Mth.DEG_TO_RAD;
			out.rightArmZ = Mth.lerp(u, 8.0f, -8.0f) * Mth.DEG_TO_RAD;
			out.leftArmX  = Mth.lerp(u, -22.0f, 46.0f) * Mth.DEG_TO_RAD;
			out.leftArmY  = Mth.lerp(u, 14.0f, -12.0f) * Mth.DEG_TO_RAD;
			out.leftArmZ  = -32.0f * Mth.DEG_TO_RAD;
			out.setWeaponAngles(0.0f, Mth.lerp(u, 30.0f, -32.0f), Mth.lerp(u, 68.0f, 96.0f), 52.0f);
		} else if (tTick < 34.0f) {
			// Beat 5: Athletic hop (bodyX -3°) -> upright vertical earth slam (bodyX +6°, pelvisDropY +1.6F)!
			if (tTick < 28.0f) {
				float t = easeOutCubic((tTick - 25.0f) / 3.0f);
				out.blendSpeed = SPEED_WINDUP;
				out.setSymmetricVStance(8.0f);
				out.bodyX = Mth.lerp(t, 2.0f, -3.0f) * Mth.DEG_TO_RAD;
				out.bodyY = Mth.lerp(t, -20.0f, 0.0f) * Mth.DEG_TO_RAD;
				out.pelvisDropY = Mth.lerp(t, 1.00f, 0.30f);
				out.stanceLeftLegX  = -26.0f * Mth.DEG_TO_RAD;
				out.stanceRightLegX =  20.0f * Mth.DEG_TO_RAD;
				out.rightArmX = Mth.lerp(t, -90.0f, -156.0f) * Mth.DEG_TO_RAD;
				out.rightArmY = -6.0f * Mth.DEG_TO_RAD;
				out.rightArmZ = 6.0f * Mth.DEG_TO_RAD;
				out.leftArmX  = -26.0f * Mth.DEG_TO_RAD;
				out.leftArmZ  = -28.0f * Mth.DEG_TO_RAD;
				out.setWeaponAngles(0.0f, 0.0f, -20.0f, 0.0f);
			} else if (tTick < 32.0f) {
				float u = easeInOutQuint((tTick - 28.0f) / 4.0f);
				out.blendSpeed = SPEED_SLASH;
				out.setSymmetricVStance(Mth.lerp(u, 8.0f, 13.0f));
				out.bodyX = Mth.lerp(u, -3.0f, 6.0f) * Mth.DEG_TO_RAD;
				out.bodyY = Mth.lerp(u, 0.0f, -24.0f) * Mth.DEG_TO_RAD;
				out.pelvisDropY = Mth.lerp(u, 0.30f, 1.60f);
				out.stanceLeftLegX  = -24.0f * Mth.DEG_TO_RAD;
				out.stanceRightLegX =  22.0f * Mth.DEG_TO_RAD;
				out.rightArmX = Mth.lerp(u, -156.0f, -28.0f) * Mth.DEG_TO_RAD;
				out.rightArmY = Mth.lerp(u, -6.0f, -22.0f) * Mth.DEG_TO_RAD;
				out.rightArmZ = Mth.lerp(u, 6.0f, -8.0f) * Mth.DEG_TO_RAD;
				out.leftArmX  = Mth.lerp(u, -26.0f, 44.0f) * Mth.DEG_TO_RAD;
				out.leftArmY  = -12.0f * Mth.DEG_TO_RAD;
				out.leftArmZ  = -32.0f * Mth.DEG_TO_RAD;
				out.setWeaponAngles(0.0f, 0.0f, Mth.lerp(u, -20.0f, 94.0f), 0.0f);
			} else {
				float os = Mth.sin(((tTick - 32.0f) / 2.0f) * Mth.PI);
				out.blendSpeed = SPEED_SLASH;
				out.setSymmetricVStance(13.0f);
				out.bodyX = 6.0f * Mth.DEG_TO_RAD;
				out.bodyY = (-24.0f - 3.0f * os) * Mth.DEG_TO_RAD;
				out.pelvisDropY = 1.60f + 0.08f * os;
				out.stanceLeftLegX  = -24.0f * Mth.DEG_TO_RAD;
				out.stanceRightLegX =  22.0f * Mth.DEG_TO_RAD;
				out.rightArmX = (-28.0f + 3.0f * os) * Mth.DEG_TO_RAD;
				out.rightArmY = -22.0f * Mth.DEG_TO_RAD;
				out.rightArmZ = -8.0f * Mth.DEG_TO_RAD;
				out.leftArmX  = 44.0f * Mth.DEG_TO_RAD;
				out.leftArmY  = -12.0f * Mth.DEG_TO_RAD;
				out.leftArmZ  = -32.0f * Mth.DEG_TO_RAD;
				out.setWeaponAngles(0.0f, 0.0f, 94.0f + 2.0f * os, 0.0f);
			}
		} else {
			evalIdle(0.0f, 0.0f, out);
			out.isCombatAction = true;
			out.blendSpeed = SPEED_RECOVERY;
		}
	}
}

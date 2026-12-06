package com.chroniclekeeps.mixin.client;

import com.chroniclekeeps.client.GauntletEffectsClient;
import com.chroniclekeeps.client.renderer.SentinelGauntletItemRenderer;
import com.chroniclekeeps.item.SentinelGauntletsItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * First-Person Dual-Wield Renderer Mixin for {@link SentinelGauntletsItem}:
 * when held in Main Hand with an empty Offhand, renders BOTH the symmetrical Right and Left 3D GeckoLib
 * gauntlets in a raised brawler/boxer guard stance (completely concealing bare skin arms), with smooth
 * alternating Left/Right melee punches and explosive Dual-Fist Overhead Seismic Slam animations!
 */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
	@Shadow private float mainHandHeight;
	@Shadow private float oMainHandHeight;

	@Inject(
		method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void chroniclekeeps$renderDualSentinelGauntlets(
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource.BufferSource bufferSource,
		LocalPlayer player,
		int combinedLight,
		CallbackInfo ci
	) {
		if (player == null || player.isScoping() || player.isInvisible()) {
			return;
		}
		ItemStack mainStack = player.getMainHandItem();
		ItemStack offStack = player.getOffhandItem();
		if (!(mainStack.getItem() instanceof SentinelGauntletsItem) || !offStack.isEmpty()) {
			return;
		}

		// Preserve exact vanilla hand inertia sway
		float xBob = Mth.lerp(partialTick, player.xBobO, player.xBob);
		float yBob = Mth.lerp(partialTick, player.yBobO, player.yBob);
		poseStack.mulPose(Axis.XP.rotationDegrees((player.getViewXRot(partialTick) - xBob) * 0.1f));
		poseStack.mulPose(Axis.YP.rotationDegrees((player.getViewYRot(partialTick) - yBob) * 0.1f));

		float equipOff = 1.0f - Mth.lerp(partialTick, this.oMainHandHeight, this.mainHandHeight);
		float attackAnim = player.getAttackAnim(partialTick);
		boolean leftPunchActive = GauntletEffectsClient.resolveAlternatingPunchLeft(player, attackAnim);
		float slamP = GauntletEffectsClient.getSlamProgress(player, partialTick);
		float idleTime = (player.tickCount + partialTick) * 0.08f;

		// Render BOTH symmetrical Right and Left 3D Gauntlets!
		chroniclekeeps$drawFirstPersonGauntlet(
			poseStack, bufferSource, combinedLight, mainStack,
			false, equipOff, attackAnim, !leftPunchActive, slamP, idleTime
		);
		chroniclekeeps$drawFirstPersonGauntlet(
			poseStack, bufferSource, combinedLight, mainStack,
			true, equipOff, attackAnim, leftPunchActive, slamP, idleTime
		);

		bufferSource.endBatch();
		ci.cancel();
	}

	@Unique
	private static void chroniclekeeps$drawFirstPersonGauntlet(
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight,
		ItemStack stack,
		boolean isLeft,
		float equipOff,
		float attackAnim,
		boolean isPunchingThisHand,
		float slamP,
		float idleTime
	) {
		float side = isLeft ? -1.0f : 1.0f;
		float breatheY = Mth.sin(idleTime + (isLeft ? 1.1f : 0.0f)) * 0.011f;

		// Cataclysm-style compact brawler guard in both bottom corners (wide clear center screen!):
		// - rx=+28 tilts back-of-hand (+Y: Emerald Core + Mayan Spiral) directly toward player's eyes
		//   while pointing cuff opening (+Z) down-back off the bottom edge!
		// - ry=+side*24 angles knuckles cleanly inward toward center crosshair.
		// - rz=+side*26 rolls both backs-of-hand inward so BOTH glowing emerald cores & spiral plaques shine clearly!
		float tx = side * 0.42f;
		float ty = -0.35f - equipOff * 0.42f + breatheY;
		float tz = -0.72f;
		float rx = 23.0f;
		float ry = side * 25.0f;
		float rz = side * 26.0f;

		// Dual-fist seismic slam: decisive recoil hoist -> violent downward earth smash -> recovery!
		if (slamP >= 0.0f) {
			if (slamP < 0.26f) {
				float t = slamP / 0.26f;
				float ease = 1.0f - (1.0f - t) * (1.0f - t);
				tx -= side * 0.06f * ease;
				ty += 0.30f * ease;
				tz += 0.14f * ease;
				rx += 34.0f * ease;
				ry -= side * 10.0f * ease;
			} else if (slamP < 0.56f) {
				float t = (slamP - 0.26f) / 0.30f;
				float ease = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
				tx -= side * Mth.lerp(ease, 0.06f, 0.13f);
				ty += Mth.lerp(ease, 0.30f, -0.26f);
				tz += Mth.lerp(ease, 0.14f, -0.34f);
				rx += Mth.lerp(ease, 34.0f, -46.0f);
				ry -= side * 12.0f;
			} else {
				float t = (slamP - 0.56f) / 0.44f;
				tx -= side * Mth.lerp(t, 0.13f, 0.0f);
				ty += Mth.lerp(t, -0.26f, 0.0f);
				tz += Mth.lerp(t, -0.34f, 0.0f);
				rx += Mth.lerp(t, -46.0f, 0.0f);
				ry -= side * Mth.lerp(t, 12.0f, 0.0f);
			}
		} else if (attackAnim > 0.001f) {
			if (isPunchingThisHand) {
				// Crisp 2-stage boxer punch: sharp wind-up recoil -> explosive forward cross-punch -> snap return!
				if (attackAnim < 0.20f) {
					float t = attackAnim / 0.20f;
					float ease = t * (2.0f - t);
					tx += side * 0.05f * ease;
					ty -= 0.03f * ease;
					tz += 0.11f * ease;
					rx += 10.0f * ease;
				} else if (attackAnim < 0.54f) {
					float t = (attackAnim - 0.20f) / 0.34f;
					float snap = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
					tx += side * Mth.lerp(snap, 0.05f, -0.24f);
					ty += Mth.lerp(snap, -0.03f, 0.11f);
					tz += Mth.lerp(snap, 0.11f, -0.46f);
					rx += Mth.lerp(snap, 10.0f, -24.0f);
					ry += side * 18.0f * snap;
					rz -= side * 14.0f * snap;
				} else {
					float t = (attackAnim - 0.54f) / 0.46f;
					float rec = t * t * (3.0f - 2.0f * t);
					tx += side * Mth.lerp(rec, -0.24f, 0.0f);
					ty += Mth.lerp(rec, 0.11f, 0.0f);
					tz += Mth.lerp(rec, -0.46f, 0.0f);
					rx += Mth.lerp(rec, -24.0f, 0.0f);
					ry += side * Mth.lerp(rec, 18.0f, 0.0f);
					rz -= side * Mth.lerp(rec, 14.0f, 0.0f);
				}
			} else {
				// Snappy opposite-hand guard recoil for weight and momentum
				float recoil = Mth.sin(attackAnim * Mth.PI);
				tx += side * 0.05f * recoil;
				ty -= 0.04f * recoil;
				tz += 0.09f * recoil;
			}
		}

		poseStack.pushPose();
		poseStack.translate(tx, ty, tz);
		poseStack.mulPose(Axis.YP.rotationDegrees(ry));
		poseStack.mulPose(Axis.XP.rotationDegrees(rx));
		poseStack.mulPose(Axis.ZP.rotationDegrees(rz));

		float scale = 0.65f;
		poseStack.scale(scale, scale, scale);

		SentinelGauntletItemRenderer.getShared().renderCenteredForHand(
			stack,
			isLeft,
			isLeft ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
			poseStack,
			bufferSource,
			packedLight,
			OverlayTexture.NO_OVERLAY
		);
		poseStack.popPose();
	}
}


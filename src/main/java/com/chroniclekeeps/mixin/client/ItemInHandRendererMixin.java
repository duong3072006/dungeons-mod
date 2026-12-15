package com.chroniclekeeps.mixin.client;

import com.chroniclekeeps.client.GauntletEffectsClient;
import com.chroniclekeeps.client.KusarigamaDualWieldClient;
import com.chroniclekeeps.client.renderer.SentinelGauntletItemRenderer;
import com.chroniclekeeps.item.SentinelGauntletsItem;
import com.chroniclekeeps.item.WarpedVoidMantisKusarigamaItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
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
	@Shadow private ItemStack mainHandItem;
	@Shadow private ItemStack offHandItem;
	@Shadow private float mainHandHeight;
	@Shadow private float oMainHandHeight;
	@Shadow private float offHandHeight;
	@Shadow private float oOffHandHeight;

	@Shadow
	private void renderArmWithItem(
		AbstractClientPlayer player,
		float partialTicks,
		float pitch,
		InteractionHand hand,
		float swingProgress,
		ItemStack stack,
		float equippedProgress,
		PoseStack poseStack,
		MultiBufferSource buffer,
		int combinedLight
	) {
		throw new AssertionError();
	}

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

		// Dual-Wield First-Person Kusarigama: handles BOTH 1-item virtual offhand AND physical 2-item dual-wield,
		// raising both weapons synchronously with mainHandHeight and alternating Left/Right slashes on every strike!
		if (KusarigamaDualWieldClient.isDualWielding(player)) {
			KusarigamaDualWieldClient.syncSwingState(player);

			float pitch = Mth.lerp(partialTick, player.xRotO, player.getXRot());
			float xBob = Mth.lerp(partialTick, player.xBobO, player.xBob);
			float yBob = Mth.lerp(partialTick, player.yBobO, player.yBob);
			poseStack.mulPose(Axis.XP.rotationDegrees((player.getViewXRot(partialTick) - xBob) * 0.1f));
			poseStack.mulPose(Axis.YP.rotationDegrees((player.getViewYRot(partialTick) - yBob) * 0.1f));

			boolean virtualOff = KusarigamaDualWieldClient.shouldRenderVirtualOffhand(player);
			ItemStack renderMain = (this.mainHandItem.getItem() instanceof WarpedVoidMantisKusarigamaItem)
				? this.mainHandItem
				: mainStack;
			ItemStack renderOff = virtualOff
				? renderMain
				: ((this.offHandItem.getItem() instanceof WarpedVoidMantisKusarigamaItem) ? this.offHandItem : offStack);

			float mainEquipOff = 1.0f - Mth.lerp(partialTick, this.oMainHandHeight, this.mainHandHeight);
			float offEquipOff  = virtualOff
				? mainEquipOff
				: (1.0f - Mth.lerp(partialTick, this.oOffHandHeight, this.offHandHeight));

			float attackAnim = player.getAttackAnim(partialTick);
			boolean swingLeft = KusarigamaDualWieldClient.isSwingLeftActive(player);
			float mainSwing = swingLeft ? 0.0f : attackAnim;
			float offSwing  = swingLeft ? attackAnim : 0.0f;

			// Render Main Hand Kusarigama (right-side display)
			this.renderArmWithItem(
				player, partialTick, pitch, InteractionHand.MAIN_HAND,
				mainSwing, renderMain, mainEquipOff, poseStack, bufferSource, combinedLight
			);
			// Render symmetrical Offhand Kusarigama (left-side mirrored display, never skipped when offStack is empty!)
			this.renderArmWithItem(
				player, partialTick, pitch, InteractionHand.OFF_HAND,
				offSwing, renderOff, offEquipOff, poseStack, bufferSource, combinedLight
			);

			bufferSource.endBatch();
			ci.cancel();
			return;
		}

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

		// Anatomically True Vertical Boxing Guard (VERTICAL RIGHT-WAY B) in both lower corners:
		// - rz = -side * 78° stands BOTH clenched fists vertically right-side-up:
		//   * Armored clenched thumb sits on the TOP crest of each fist.
		//   * 4 curled armored fingers face INWARD toward each other across the open crosshair '+'.
		//   * Dorsal emerald & carved spiral face OUTWARD & slightly UPWARD.
		// - rx = +52°, ry = +side * 20° raises both vertical knuckle columns cleanly toward '+' with cuffs grounded.
		float tx = side * 0.46f;
		float ty = -0.31f - equipOff * 0.42f + breatheY;
		float tz = -0.72f;
		float rx = 52.0f;
		float ry = side * 20.0f;
		float rz = -side * 78.0f;
		float scale = 0.60f;

		// Dual-fist seismic slam: decisive overhead guard hoist -> violent downward earth smash -> recovery!
		if (slamP >= 0.0f) {
			if (slamP < 0.26f) {
				float t = slamP / 0.26f;
				float ease = 1.0f - (1.0f - t) * (1.0f - t);
				tx -= side * 0.05f * ease;
				ty += 0.25f * ease;
				tz += 0.09f * ease;
				rx += 22.0f * ease;
				ry -= side * 8.0f * ease;
				rz += side * 20.0f * ease;
			} else if (slamP < 0.56f) {
				float t = (slamP - 0.26f) / 0.30f;
				float ease = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
				tx -= side * Mth.lerp(ease, 0.05f, 0.14f);
				ty += Mth.lerp(ease, 0.25f, -0.22f);
				tz += Mth.lerp(ease, 0.09f, -0.14f);
				rx += Mth.lerp(ease, 22.0f, -48.0f);
				ry -= side * Mth.lerp(ease, 8.0f, 12.0f);
				rz += side * Mth.lerp(ease, 20.0f, 44.0f);
			} else {
				float t = (slamP - 0.56f) / 0.44f;
				tx -= side * Mth.lerp(t, 0.14f, 0.0f);
				ty += Mth.lerp(t, -0.22f, 0.0f);
				tz += Mth.lerp(t, -0.14f, 0.0f);
				rx += Mth.lerp(t, -48.0f, 0.0f);
				ry -= side * Mth.lerp(t, 12.0f, 0.0f);
				rz += side * Mth.lerp(t, 44.0f, 0.0f);
			}
		} else if (attackAnim > 0.001f) {
			if (isPunchingThisHand) {
				// Crisp vertical straight punch from VERTICAL RIGHT-WAY B:
				// Pronates +12° (rz: -78° -> -66°) driving 4 vertical knuckles straight toward '+'!
				if (attackAnim < 0.18f) {
					float t = attackAnim / 0.18f;
					float ease = t * (2.0f - t);
					tx += side * 0.03f * ease;
					ty -= 0.03f * ease;
					tz += 0.06f * ease;
					rx += 6.0f * ease;
				} else if (attackAnim < 0.52f) {
					float t = (attackAnim - 0.18f) / 0.34f;
					float snap = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
					tx += side * Mth.lerp(snap, 0.03f, -0.16f);
					ty += Mth.lerp(snap, -0.03f, 0.06f);
					tz += Mth.lerp(snap, 0.06f, -0.06f);
					rx += Mth.lerp(snap, 6.0f, -20.0f);
					ry += side * Mth.lerp(snap, 0.0f, -4.0f);
					rz += side * 12.0f * snap;
					scale = Mth.lerp(snap, 0.60f, 0.64f);
				} else {
					float t = (attackAnim - 0.52f) / 0.48f;
					float rec = t * t * (3.0f - 2.0f * t);
					tx += side * Mth.lerp(rec, -0.16f, 0.0f);
					ty += Mth.lerp(rec, 0.06f, 0.0f);
					tz += Mth.lerp(rec, -0.06f, 0.0f);
					rx += Mth.lerp(rec, -20.0f, 0.0f);
					ry += side * Mth.lerp(rec, -4.0f, 0.0f);
					rz += side * Mth.lerp(rec, 12.0f, 0.0f);
					scale = Mth.lerp(rec, 0.64f, 0.60f);
				}
			} else {
				// Tight opposite-hand vertical guard tuck for real weight & momentum
				float recoil = Mth.sin(attackAnim * Mth.PI);
				tx += side * 0.04f * recoil;
				ty -= 0.03f * recoil;
				tz += 0.05f * recoil;
				rx += 4.0f * recoil;
			}
		}

		poseStack.pushPose();
		poseStack.translate(tx, ty, tz);
		poseStack.mulPose(Axis.YP.rotationDegrees(ry));
		poseStack.mulPose(Axis.XP.rotationDegrees(rx));
		poseStack.mulPose(Axis.ZP.rotationDegrees(rz));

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


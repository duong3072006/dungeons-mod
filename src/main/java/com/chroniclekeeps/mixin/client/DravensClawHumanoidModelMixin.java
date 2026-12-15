package com.chroniclekeeps.mixin.client;

import com.chroniclekeeps.weapon.claw.dravens_claw.client.DravensClawFirstPersonArmRenderer;
import com.chroniclekeeps.weapon.claw.dravens_claw.client.DravensClawPoseBlender;
import com.chroniclekeeps.weapon.claw.dravens_claw.client.DravensClawPoseController;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Isolated Third-Person Full-Body Pose Mixin for <b>Móng Vuốt Draven</b> ({@code dravens_claw}):
 * suppresses vanilla {@code attackTime = 0} at HEAD and applies smooth Zero-Snap claw stances at TAIL.
 */
@Mixin(HumanoidModel.class)
public abstract class DravensClawHumanoidModelMixin {
	@Inject(
		method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
		at = @At("HEAD")
	)
	private void chroniclekeeps$suppressVanillaSwingForDravensClaw(
		LivingEntity entity,
		float limbSwing,
		float limbSwingAmount,
		float ageInTicks,
		float netHeadYaw,
		float headPitch,
		CallbackInfo ci
	) {
		if (DravensClawFirstPersonArmRenderer.isRenderingFirstPersonArm()) {
			return;
		}
		HumanoidModel<?> hm = (HumanoidModel<?>) (Object) this;
		if (DravensClawPoseController.isWieldingClaw(entity)) {
			hm.attackTime = 0.0f;
			hm.rightArmPose = HumanoidModel.ArmPose.EMPTY;
			hm.leftArmPose = HumanoidModel.ArmPose.EMPTY;
		} else {
			DravensClawPoseBlender.restoreDefaultsIfNeeded(hm, entity.getId());
		}
	}

	@Inject(
		method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
		at = @At("TAIL")
	)
	private void chroniclekeeps$applyDravensClawPose(
		LivingEntity entity,
		float limbSwing,
		float limbSwingAmount,
		float ageInTicks,
		float netHeadYaw,
		float headPitch,
		CallbackInfo ci
	) {
		if (DravensClawFirstPersonArmRenderer.isRenderingFirstPersonArm()) {
			return;
		}
		if (DravensClawPoseController.isWieldingClaw(entity)) {
			DravensClawPoseController.applyThirdPersonPose(
				(HumanoidModel<?>) (Object) this,
				entity,
				limbSwing,
				limbSwingAmount,
				ageInTicks,
				netHeadYaw,
				headPitch
			);
		}
	}
}

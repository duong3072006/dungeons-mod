package com.chroniclekeeps.mixin.client;

import com.chroniclekeeps.weapon.frostdragon.blade.client.FrostDragonBladePoseController;
import com.chroniclekeeps.weapon.frostdragon.client.FrostWeaponFirstPersonArmRenderer;
import com.chroniclekeeps.weapon.frostdragon.client.WeaponPoseBlender;
import com.chroniclekeeps.weapon.frostdragon.greatsword.client.EclipseGreatswordPoseController;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Isolated Third-Person Full-Body Pose Mixin for {@code frost_dragon_blade}:
 * suppresses vanilla {@code attackTime = 0} at HEAD and applies smooth Zero-Snap stances at TAIL.
 */
@Mixin(HumanoidModel.class)
public abstract class FrostBladeHumanoidModelMixin {
	@Inject(
		method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
		at = @At("HEAD")
	)
	private void chroniclekeeps$suppressVanillaSwingForFrostBlade(
		LivingEntity entity,
		float limbSwing,
		float limbSwingAmount,
		float ageInTicks,
		float netHeadYaw,
		float headPitch,
		CallbackInfo ci
	) {
		if (FrostWeaponFirstPersonArmRenderer.isRenderingFirstPersonArm()) {
			return;
		}
		HumanoidModel<?> hm = (HumanoidModel<?>) (Object) this;
		if (FrostDragonBladePoseController.isWieldingBlade(entity)) {
			hm.attackTime = 0.0f;
			hm.rightArmPose = HumanoidModel.ArmPose.EMPTY;
			hm.leftArmPose = HumanoidModel.ArmPose.EMPTY;
		} else if (!EclipseGreatswordPoseController.isWieldingGreatsword(entity)) {
			WeaponPoseBlender.restoreDefaultsIfNeeded(hm, entity.getId());
		}
	}

	@Inject(
		method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
		at = @At("TAIL")
	)
	private void chroniclekeeps$applyFrostBladePose(
		LivingEntity entity,
		float limbSwing,
		float limbSwingAmount,
		float ageInTicks,
		float netHeadYaw,
		float headPitch,
		CallbackInfo ci
	) {
		if (FrostWeaponFirstPersonArmRenderer.isRenderingFirstPersonArm()) {
			return;
		}
		if (FrostDragonBladePoseController.isWieldingBlade(entity)) {
			FrostDragonBladePoseController.applyThirdPersonPose(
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

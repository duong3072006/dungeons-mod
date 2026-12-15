package com.chroniclekeeps.mixin.client;

import com.chroniclekeeps.weapon.frostdragon.client.FrostWeaponFirstPersonArmRenderer;
import com.chroniclekeeps.weapon.frostdragon.greatsword.client.EclipseGreatswordPoseController;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Isolated Third-Person Two-Handed Greatsword Humanoid Pose Mixin:
 * <ul>
 *   <li><b>HEAD:</b> suppresses vanilla {@code attackTime = 0} arm bob when wielding {@code eclipse_frost_greatsword}.</li>
 *   <li><b>TAIL:</b> applies full weighty two-handed kinematics (shoulder-rest Idle, low-drag Sprint,
 *       diagonal Guard, 4-Hit Combo, Skills R/G/V, 5.0F shoulder pivot sync, {@code pelvisDropY},
 *       analytical Left-Hand Grip Coupling, and {@code copyFrom} outer layers).</li>
 * </ul>
 */
@Mixin(HumanoidModel.class)
public abstract class EclipseGreatswordHumanoidModelMixin {
	@Inject(
		method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
		at = @At("HEAD")
	)
	private void chroniclekeeps$suppressVanillaSwingForGreatsword(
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
		if (EclipseGreatswordPoseController.isWieldingGreatsword(entity)) {
			HumanoidModel<?> hm = (HumanoidModel<?>) (Object) this;
			hm.attackTime = 0.0f;
			hm.rightArmPose = HumanoidModel.ArmPose.EMPTY;
			hm.leftArmPose = HumanoidModel.ArmPose.EMPTY;
		}
	}

	@Inject(
		method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
		at = @At("TAIL")
	)
	private void chroniclekeeps$applyTwoHandedGreatswordPose(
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
		if (EclipseGreatswordPoseController.isWieldingGreatsword(entity)) {
			EclipseGreatswordPoseController.applyThirdPersonPose(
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

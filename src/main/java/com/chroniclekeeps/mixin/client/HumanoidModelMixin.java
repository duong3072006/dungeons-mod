package com.chroniclekeeps.mixin.client;

import com.chroniclekeeps.client.KusarigamaDualWieldClient;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Client-only Third-Person Dual-Wield Combat Arm &amp; Alternating Slash Mixin:
 * <ul>
 *   <li>Redirects {@link HumanoidModel#getAttackArm} to the opposite arm on even dual-wield strikes so
 *       Minecraft's own {@code setupAttackAnimation} natively executes full alternating Right / Left slashes
 *       (including mirrored torso twist, shoulder pivot shift, pitch/yaw/roll swing arc, and synced sleeves!).</li>
 *   <li>Adds a subtle outward arm splay at the end of {@code setupAnim} so both kusarigama chains and spiked
 *       flail weights hang cleanly clear of the player's torso, legs, and cape!</li>
 * </ul>
 */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin<T extends LivingEntity> {
	@Shadow @Final public ModelPart rightArm;
	@Shadow @Final public ModelPart leftArm;

	@Inject(
		method = "getAttackArm(Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/entity/HumanoidArm;",
		at = @At("HEAD"),
		cancellable = true
	)
	private void chroniclekeeps$alternateDualKusarigamaAttackArm(
		T entity,
		CallbackInfoReturnable<HumanoidArm> cir
	) {
		if (entity instanceof Player player && KusarigamaDualWieldClient.isDualWielding(player)) {
			KusarigamaDualWieldClient.syncSwingState(player);
			if (KusarigamaDualWieldClient.isSwingLeftActive(player)) {
				cir.setReturnValue(player.getMainArm().getOpposite());
			}
		}
	}

	@Inject(
		method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
		at = @At("TAIL")
	)
	private void chroniclekeeps$applyDualKusarigamaArmClearance(
		T entity,
		float limbSwing,
		float limbSwingAmount,
		float ageInTicks,
		float netHeadYaw,
		float headPitch,
		CallbackInfo ci
	) {
		if (!(entity instanceof Player player) || !KusarigamaDualWieldClient.isDualWielding(player)) {
			return;
		}
		if (player.isUsingItem() || player.isFallFlying() || player.isSwimming()) {
			return;
		}

		boolean mainIsRight = player.getMainArm() == HumanoidArm.RIGHT;
		ModelPart mainArm = mainIsRight ? this.rightArm : this.leftArm;
		ModelPart offArm  = mainIsRight ? this.leftArm  : this.rightArm;

		// Subtle outward arm clearance on both arms so hanging kusarigama chains & weights NEVER clip into torso/cape
		mainArm.zRot += mainIsRight ? 0.08f : -0.08f;
		offArm.zRot  += mainIsRight ? -0.08f : 0.08f;
	}
}

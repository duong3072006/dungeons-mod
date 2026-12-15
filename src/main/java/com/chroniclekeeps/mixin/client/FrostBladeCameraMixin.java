package com.chroniclekeeps.mixin.client;

import com.chroniclekeeps.weapon.frostdragon.blade.client.FrostDragonBladeClient;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Isolated subtle impact Camera Shake Mixin for {@code frost_dragon_blade}.
 * Zero automatic camera panning, rotation, F5 forcing, position pull, or FOV zoom during Skill {@code [V]}.
 */
@Mixin(Camera.class)
public abstract class FrostBladeCameraMixin {
	@Shadow private float yRot;
	@Shadow private float xRot;
	@Shadow protected abstract void setRotation(float yRot, float xRot);

	@Inject(method = "setup(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V", at = @At("RETURN"))
	private void chroniclekeeps$applyFrostBladeShake(
		BlockGetter level,
		Entity entity,
		boolean detached,
		boolean thirdPersonReverse,
		float partialTick,
		CallbackInfo ci
	) {
		float yawOff = FrostDragonBladeClient.getYawShakeDegrees(partialTick);
		float pitchOff = FrostDragonBladeClient.getPitchShakeDegrees(partialTick);
		if (Math.abs(yawOff) > 0.001f || Math.abs(pitchOff) > 0.001f) {
			this.setRotation(this.yRot + yawOff, this.xRot + pitchOff);
		}
	}
}

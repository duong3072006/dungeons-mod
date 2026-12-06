package com.chroniclekeeps.mixin.client;

import com.chroniclekeeps.client.GauntletEffectsClient;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applies subtle distance-attenuated seismic camera shake when Sentinel Gauntlets slam the ground.
 */
@Mixin(Camera.class)
public abstract class CameraShakeMixin {
	@Shadow private float yRot;
	@Shadow private float xRot;
	@Shadow protected abstract void setRotation(float yRot, float xRot);

	@Inject(method = "setup(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V", at = @At("RETURN"))
	private void chroniclekeeps$applyGauntletShake(
		BlockGetter level,
		Entity entity,
		boolean detached,
		boolean thirdPersonReverse,
		float partialTick,
		CallbackInfo ci
	) {
		float yawOff = GauntletEffectsClient.getYawShakeDegrees(partialTick);
		float pitchOff = GauntletEffectsClient.getPitchShakeDegrees(partialTick);
		if (Math.abs(yawOff) > 0.001f || Math.abs(pitchOff) > 0.001f) {
			this.setRotation(this.yRot + yawOff, this.xRot + pitchOff);
		}
	}
}


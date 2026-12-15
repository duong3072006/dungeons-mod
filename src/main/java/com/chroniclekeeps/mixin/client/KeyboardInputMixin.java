package com.chroniclekeeps.mixin.client;

import com.chroniclekeeps.registry.ModEffects;
import com.chroniclekeeps.weapon.claw.dravens_claw.client.DravensClawClient;
import com.chroniclekeeps.weapon.frostdragon.greatsword.client.EclipseFrostGreatswordClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents client movement keystrokes and jump input from shifting local prediction while affected by
 * {@code chroniclekeeps:rooted} OR during Greatsword Skill {@code [G]}/{@code [V]} Movement Lock,
 * eliminating rubberbanding while retaining full mouse look.
 */
@Mixin(KeyboardInput.class)
public class KeyboardInputMixin {
	@Inject(method = "tick", at = @At("TAIL"))
	private void chroniclekeeps$lockMoveKeysWhileRooted(boolean isSneaking, float sneakSpeedMultiplier, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;

		boolean rooted = mc.player.hasEffect(ModEffects.ROOTED);
		boolean greatswordLocked = EclipseFrostGreatswordClient.isLocalPlayerMovementLocked(mc.player);
		boolean clawLocked = DravensClawClient.isLocalPlayerMovementLocked(mc.player);
		if (rooted || greatswordLocked || clawLocked) {
			Input self = (Input) (Object) this;
			self.up = false;
			self.down = false;
			self.left = false;
			self.right = false;
			self.forwardImpulse = 0.0F;
			self.leftImpulse = 0.0F;
			self.jumping = false;
			if (greatswordLocked || clawLocked) {
				self.shiftKeyDown = false;
				mc.player.setSprinting(false);
			}
		}
	}
}


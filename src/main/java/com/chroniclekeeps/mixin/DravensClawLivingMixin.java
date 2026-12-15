package com.chroniclekeeps.mixin;

import com.chroniclekeeps.weapon.claw.dravens_claw.DravensClawCombatManager;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Isolated Server Guard, Perfect Parry, and Skill-R Dash I-Frames Mixin for
 * {@link com.chroniclekeeps.weapon.claw.dravens_claw.DravensClawItem}.
 */
@Mixin(LivingEntity.class)
public abstract class DravensClawLivingMixin {
	@Unique
	private static final ThreadLocal<Boolean> CHRONICLEKEEPS_CLAW_RESCALE =
		ThreadLocal.withInitial(() -> Boolean.FALSE);

	@Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
	private void chroniclekeeps$dravensClawGuardParryAndIFrames(
		DamageSource source,
		float amount,
		CallbackInfoReturnable<Boolean> cir
	) {
		if (Boolean.TRUE.equals(CHRONICLEKEEPS_CLAW_RESCALE.get())) {
			return;
		}
		if (amount <= 0.0f || !((Object) this instanceof Player player)) {
			return;
		}

		float reduced = DravensClawCombatManager.handleIncomingDamage(player, source, amount);
		if (reduced < 0.0f) {
			return;
		}
		if (reduced <= 0.0001f) {
			cir.setReturnValue(false);
			return;
		}

		CHRONICLEKEEPS_CLAW_RESCALE.set(Boolean.TRUE);
		try {
			cir.setReturnValue(((LivingEntity) (Object) this).hurt(source, reduced));
		} finally {
			CHRONICLEKEEPS_CLAW_RESCALE.set(Boolean.FALSE);
		}
	}
}

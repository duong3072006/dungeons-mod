package com.chroniclekeeps.mixin;

import com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseGreatswordCombatManager;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Isolated Server Guard &amp; Perfect Parry Mixin for
 * {@link com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseFrostGreatswordItem}.
 *
 * <ul>
 *   <li><b>Perfect Parry (first 6 ticks of Right-Click):</b> 100% damage immunity, zero hurt flash,
 *       violent attacker knockback, and 3.0s shield break.</li>
 *   <li><b>Normal Two-Handed Guard:</b> reduces incoming frontal damage by 75% via recursion-safe rescale.</li>
 * </ul>
 */
@Mixin(LivingEntity.class)
public abstract class EclipseGreatswordLivingMixin {
	@Unique
	private static final ThreadLocal<Boolean> CHRONICLEKEEPS_ECLIPSE_GUARD_RESCALE =
		ThreadLocal.withInitial(() -> Boolean.FALSE);

	@Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
	private void chroniclekeeps$eclipseGreatswordGuardAndParry(
		DamageSource source,
		float amount,
		CallbackInfoReturnable<Boolean> cir
	) {
		if (Boolean.TRUE.equals(CHRONICLEKEEPS_ECLIPSE_GUARD_RESCALE.get())) {
			return;
		}
		if (amount <= 0.0f || !((Object) this instanceof Player player)) {
			return;
		}

		float reduced = EclipseGreatswordCombatManager.handleIncomingDamage(player, source, amount);
		if (reduced < 0.0f) {
			return;
		}
		if (reduced <= 0.0001f) {
			// Perfect Parry: 100% damage negated cleanly with no red screen tilt or damage tick
			cir.setReturnValue(false);
			return;
		}

		CHRONICLEKEEPS_ECLIPSE_GUARD_RESCALE.set(Boolean.TRUE);
		try {
			cir.setReturnValue(((LivingEntity) (Object) this).hurt(source, reduced));
		} finally {
			CHRONICLEKEEPS_ECLIPSE_GUARD_RESCALE.set(Boolean.FALSE);
		}
	}
}

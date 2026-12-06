package com.chroniclekeeps.mixin;

import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.RaceType;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.EnchantedCountIncreaseFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EnchantedCountIncreaseFunction.class)
public abstract class EnchantedCountIncreaseFunctionMixin {
	@Shadow
	@Final
	private Holder<Enchantment> enchantment;

	@Unique
	private static final ThreadLocal<LootContext> CHRONICLEKEEPS_LOOT_CTX = new ThreadLocal<>();

	@Inject(method = "run", at = @At("HEAD"))
	private void chroniclekeeps$captureLootContext(ItemStack stack, LootContext context, CallbackInfoReturnable<ItemStack> cir) {
		CHRONICLEKEEPS_LOOT_CTX.set(context);
	}

	// Goblin: +1 bonus Looting level on mob drops
	@ModifyVariable(method = "run", at = @At("STORE"), ordinal = 0)
	private int chroniclekeeps$grantGoblinLooting(int level) {
		LootContext ctx = CHRONICLEKEEPS_LOOT_CTX.get();
		if (ctx == null || !this.enchantment.is(Enchantments.LOOTING)) return level;
		Entity attacker = ctx.getParamOrNull(LootContextParams.ATTACKING_ENTITY);
		if (attacker instanceof Player player && ModAttachments.getRace(player) == RaceType.GOBLIN) {
			return level + 1;
		}
		return level;
	}

	@Inject(method = "run", at = @At("RETURN"))
	private void chroniclekeeps$clearLootContext(ItemStack stack, LootContext context, CallbackInfoReturnable<ItemStack> cir) {
		CHRONICLEKEEPS_LOOT_CTX.remove();
	}
}


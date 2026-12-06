package com.chroniclekeeps.mixin;

import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.RacePassiveHandler;
import com.chroniclekeeps.race.RaceType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.world.inventory.ArmorSlot")
public abstract class ArmorSlotMixin {
	@Shadow
	@Final
	private LivingEntity owner;

	// Avian: block dragging & shift-clicking Iron+ armor into armor slots
	@Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
	private void chroniclekeeps$blockAvianHeavyArmor(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
		if (this.owner instanceof Player player && ModAttachments.getRace(player) == RaceType.AVIAN) {
			if (RacePassiveHandler.isIronOrBetterArmor(stack)) {
				if (!player.level().isClientSide()) {
					player.displayClientMessage(Component.translatable("message.chroniclekeeps.avian_armor_blocked").withStyle(ChatFormatting.RED), true);
				}
				cir.setReturnValue(false);
			}
		}
	}
}

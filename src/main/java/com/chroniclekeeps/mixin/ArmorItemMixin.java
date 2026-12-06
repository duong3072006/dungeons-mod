package com.chroniclekeeps.mixin;

import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.RacePassiveHandler;
import com.chroniclekeeps.race.RaceType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(ArmorItem.class)
public abstract class ArmorItemMixin {
	// Avian: prevent Dispensers from equipping Iron+ armor onto an Avian player
	@Inject(method = "dispenseArmor", at = @At("HEAD"), cancellable = true)
	private static void chroniclekeeps$blockDispenserAvianArmor(BlockSource blockSource, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
		if (!RacePassiveHandler.isIronOrBetterArmor(stack)) return;
		BlockPos pos = blockSource.pos().relative(blockSource.state().getValue(DispenserBlock.FACING));
		List<LivingEntity> targets = blockSource.level().getEntitiesOfClass(
			LivingEntity.class,
			new AABB(pos),
			EntitySelector.NO_SPECTATORS.and(new EntitySelector.MobCanWearArmorEntitySelector(stack))
		);
		if (!targets.isEmpty() && targets.get(0) instanceof Player player && ModAttachments.getRace(player) == RaceType.AVIAN) {
			player.displayClientMessage(Component.translatable("message.chroniclekeeps.avian_armor_blocked").withStyle(ChatFormatting.RED), true);
			cir.setReturnValue(false);
		}
	}
}


package com.chroniclekeeps.mixin;

import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.RacePassiveHandler;
import com.chroniclekeeps.race.RaceType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Consumer;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin {

	// Human: 15% chance to negate durability loss on weapons & armor
	@Inject(
		method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;Ljava/util/function/Consumer;)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void chroniclekeeps$humanDurabilitySaveServer(int amount, ServerLevel level, @Nullable ServerPlayer player, Consumer<Item> onBreak, CallbackInfo ci) {
		if (amount <= 0 || player == null) return;
		ItemStack self = (ItemStack) (Object) this;
		if (ModAttachments.getRace(player) == RaceType.HUMAN && chroniclekeeps$isWeaponOrArmor(self)) {
			if (player.getRandom().nextFloat() < 0.15F) {
				ci.cancel();
			}
		}
	}

	@Inject(
		method = "hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void chroniclekeeps$humanDurabilitySaveLiving(int amount, LivingEntity entity, EquipmentSlot slot, CallbackInfo ci) {
		if (amount <= 0 || !(entity instanceof Player player)) return;
		ItemStack self = (ItemStack) (Object) this;
		if (ModAttachments.getRace(player) == RaceType.HUMAN && chroniclekeeps$isWeaponOrArmor(self)) {
			if (player.getRandom().nextFloat() < 0.15F) {
				ci.cancel();
			}
		}
	}

	// Block Avian right-click equipping Iron+ armor, and block Angel starting to eat raw/rotten meat
	@Inject(method = "use", at = @At("HEAD"), cancellable = true)
	private void chroniclekeeps$guardRaceItemUse(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
		ItemStack self = (ItemStack) (Object) this;
		RaceType race = ModAttachments.getRace(player);

		if (race == RaceType.AVIAN && RacePassiveHandler.isIronOrBetterArmor(self)) {
			if (!level.isClientSide()) {
				player.displayClientMessage(Component.translatable("message.chroniclekeeps.avian_armor_blocked").withStyle(ChatFormatting.RED), true);
			}
			cir.setReturnValue(InteractionResultHolder.fail(self));
			return;
		}

		if (race == RaceType.ANGEL && RacePassiveHandler.isRawOrRottenMeat(self)) {
			if (!level.isClientSide()) {
				player.displayClientMessage(Component.translatable("message.chroniclekeeps.angel_no_raw_meat").withStyle(ChatFormatting.RED), true);
			}
			cir.setReturnValue(InteractionResultHolder.fail(self));
		}
	}

	@Unique
	private static boolean chroniclekeeps$isWeaponOrArmor(ItemStack stack) {
		Item item = stack.getItem();
		return item instanceof ArmorItem
			|| item instanceof TieredItem
			|| item instanceof BowItem
			|| item instanceof CrossbowItem
			|| item instanceof TridentItem
			|| item instanceof MaceItem
			|| item instanceof ShieldItem;
	}
}


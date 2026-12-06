package com.chroniclekeeps.mixin;

import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.RaceType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Villager.class)
public abstract class VillagerMixin {
	// Human: friendly Villager trade discount (~15%, like light Hero of the Village)
	@Inject(method = "updateSpecialPrices", at = @At("TAIL"))
	private void chroniclekeeps$humanVillagerDiscount(Player player, CallbackInfo ci) {
		if (ModAttachments.getRace(player) != RaceType.HUMAN) return;
		Villager self = (Villager) (Object) this;
		for (MerchantOffer offer : self.getOffers()) {
			int baseCost = offer.getBaseCostA().getCount();
			if (baseCost > 1) {
				int discount = Math.max(1, Mth.floor(baseCost * 0.15F));
				offer.addToSpecialPriceDiff(-discount);
			}
		}
	}
}


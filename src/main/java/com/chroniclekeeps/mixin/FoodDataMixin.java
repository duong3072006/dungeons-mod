package com.chroniclekeeps.mixin;

import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.RacePassiveHandler;
import com.chroniclekeeps.race.RaceType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FoodData.class)
public abstract class FoodDataMixin {
	@Unique
	private Player chroniclekeeps$tickPlayer;

	@Inject(method = "tick", at = @At("HEAD"))
	private void chroniclekeeps$captureTickPlayer(Player player, CallbackInfo ci) {
		this.chroniclekeeps$tickPlayer = player;
	}

	// Natural HP regeneration modifiers:
	// - Undead: +10% natural healing speed/amount
	// - Angel: +35% outdoors daytime, -35% at Y < 0 or in Nether
	// - Lizardfolk: -40% in cold biomes or Nether
	@ModifyArg(
		method = "tick",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;heal(F)V"),
		index = 0
	)
	private float chroniclekeeps$scaleNaturalRegen(float amount) {
		Player player = this.chroniclekeeps$tickPlayer;
		if (player == null) return amount;
		RaceType race = ModAttachments.getRace(player);
		return switch (race) {
			case UNDEAD -> amount * 1.10F;
			case ANGEL -> {
				if (RacePassiveHandler.isAngelWeakenedEnvironment(player)) {
					yield amount * 0.65F;
				}
				if (RacePassiveHandler.isAngelDaytimeOutdoors(player)) {
					yield amount * 1.35F;
				}
				yield amount;
			}
			case LIZARDFOLK -> RacePassiveHandler.isLizardfolkColdOrNether(player) ? amount * 0.60F : amount;
			default -> amount;
		};
	}
}

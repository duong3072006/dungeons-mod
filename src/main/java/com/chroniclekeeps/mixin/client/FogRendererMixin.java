package com.chroniclekeeps.mixin.client;

import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.RaceType;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
	// Lizardfolk: crystal-clear underwater vision without murky water fog
	@Inject(method = "setupFog", at = @At("TAIL"))
	private static void chroniclekeeps$clearLizardfolkUnderwaterFog(
		Camera camera, FogRenderer.FogMode fogMode, float farPlaneDistance, boolean shouldCreateFog, float partialTick, CallbackInfo ci
	) {
		if (camera.getFluidInCamera() != FogType.WATER) return;
		Player player = Minecraft.getInstance().player;
		if (player != null && ModAttachments.getRace(player) == RaceType.LIZARDFOLK) {
			RenderSystem.setShaderFogStart(-4.0F);
			RenderSystem.setShaderFogEnd(Math.max(farPlaneDistance * 0.85F, 64.0F));
		}
	}
}


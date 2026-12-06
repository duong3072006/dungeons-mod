package com.chroniclekeeps.race.client;

import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.RaceType;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/**
 * Compact top-left HUD badge showing the player's current race portrait (16x16) and race name.
 * Automatically hides on F1 (hideGui), F3 (Debug overlay), or when race == NONE.
 */
public final class RaceHudRenderer {
	private static final int HUD_BG = 0xB0111622;
	private static final int PORTRAIT_BG = 0xFF141824;

	private static RaceType cachedRace;
	private static String cachedLangCode;
	private static int cachedTextWidth;

	private RaceHudRenderer() {
	}

	public static void register() {
		HudRenderCallback.EVENT.register(RaceHudRenderer::render);
	}

	private static void render(GuiGraphics g, DeltaTracker tickCounter) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) return;
		if (mc.screen instanceof RaceRouletteScreen) return;

		Player player = mc.player;
		if (player == null) return;

		RaceType race = ModAttachments.getRace(player);
		if (race == null || !race.isSelectable()) return;

		Font font = mc.font;
		Component nameComp = race.boldDisplayName();
		String langCode = mc.getLanguageManager().getSelected();
		if (race != cachedRace || !langCode.equals(cachedLangCode)) {
			cachedRace = race;
			cachedLangCode = langCode;
			cachedTextWidth = font.width(nameComp);
		}
		int textW = cachedTextWidth;

		int portraitSize = 16;
		int pad = 4;
		int x = 8;
		int y = 8;
		int boxH = portraitSize + pad * 2;
		int boxW = pad + portraitSize + 6 + textW + pad + 3;

		int accentCol = (0xFF << 24) | (race.accentColor() & 0x00FFFFFF);
		int highlightCol = (0xFF << 24) | (race.highlightColor() & 0x00FFFFFF);

		// 1. Semi-transparent slate panel & thin race-colored border
		g.fill(x, y, x + boxW, y + boxH, HUD_BG);
		g.fill(x + 1, y + 1, x + boxW - 1, y + 2, (0x55 << 24) | (race.accentColor() & 0x00FFFFFF));
		g.fill(x, y, x + boxW, y + 1, accentCol);
		g.fill(x, y + boxH - 1, x + boxW, y + boxH, accentCol);
		g.fill(x, y, x + 1, y + boxH, accentCol);
		g.fill(x + boxW - 1, y, x + boxW, y + boxH, accentCol);

		// Portrait slot dark frame
		int px = x + pad;
		int py = y + pad;
		g.fill(px - 1, py - 1, px + portraitSize + 1, py + portraitSize + 1, PORTRAIT_BG);
		g.fill(px - 1, py - 1, px + portraitSize + 1, py, accentCol);
		g.fill(px - 1, py + portraitSize, px + portraitSize + 1, py + portraitSize + 1, accentCol);
		g.fill(px - 1, py - 1, px, py + portraitSize + 1, accentCol);
		g.fill(px + portraitSize, py - 1, px + portraitSize + 1, py + portraitSize + 1, accentCol);

		// 2. Reset shader color & render crisp portrait + shadowed race name on top
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		RenderSystem.enableBlend();
		g.blit(race.portraitTexture(), px, py, 0.0F, 0.0F, portraitSize, portraitSize, portraitSize, portraitSize);

		int textX = px + portraitSize + 6;
		int textY = y + (boxH - 8) / 2;
		g.drawString(font, nameComp, textX, textY, highlightCol, true);
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
	}
}


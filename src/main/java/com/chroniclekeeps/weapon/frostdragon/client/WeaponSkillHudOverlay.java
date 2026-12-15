package com.chroniclekeeps.weapon.frostdragon.client;

import com.chroniclekeeps.weapon.claw.dravens_claw.DravensClawItem;
import com.chroniclekeeps.weapon.claw.dravens_claw.DravensClawTimeline;
import com.chroniclekeeps.weapon.claw.dravens_claw.client.DravensClawClient;
import com.chroniclekeeps.weapon.frostdragon.blade.FrostDragonBladeCombatManager;
import com.chroniclekeeps.weapon.frostdragon.blade.FrostDragonBladeItem;
import com.chroniclekeeps.weapon.frostdragon.blade.client.FrostDragonBladeClient;
import com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseFrostGreatswordItem;
import com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseGreatswordCombatManager;
import com.chroniclekeeps.weapon.frostdragon.greatsword.client.EclipseFrostGreatswordClient;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Item;

/**
 * Unified 2-Tier Combat Skill HUD anchored snugly to the left of the Vanilla Hotbar
 * — 1:1 visual parity with {@code Damascus Katana}'s HUD ({@code 1px} crisp border, semi-transparent
 * dark panel, auto offhand-slot dodging, top status pill + single {@code [R]} Active Skill row with smooth
 * horizontal cooldown progress bar).
 *
 * <p>Displays ONLY while the local player holds {@link FrostDragonBladeItem},
 * {@link EclipseFrostGreatswordItem}, or {@link DravensClawItem}; completely hidden on all other slots
 * so it never overlaps {@code Damascus Katana} or any other weapon HUD.</p>
 */
public final class WeaponSkillHudOverlay {
	private static final int PANEL_W = 140;
	private static final int PANEL_H = 19;
	private static final int PILL_H  = 11;
	private static final int PILL_GAP = 2;

	private static final WeaponTheme THEME_FROST_BLADE = new WeaponTheme(
		"hud.chroniclekeeps.frost_dragon_blade.title",
		"hud.chroniclekeeps.frost_dragon_blade.skill_v",
		FrostDragonBladeCombatManager.CD_SKILL_V,
		0xC8081018, // panelBg
		0xCC09121B, // pillBg
		0xEE4EE2FF, // borderReady (#4EE2FF)
		0xCC2B86A6, // borderCd
		0xAA0C1924, // barBg
		0xFF2896B8, // barLo
		0xFF4EE2FF, // barHi (#4EE2FF)
		0xFFB8FBFF, // textReady
		0xFF7FA6BC, // textCd
		0xFFC2F2FF  // pillText
	);

	private static final WeaponTheme THEME_ECLIPSE_GREATSWORD = new WeaponTheme(
		"hud.chroniclekeeps.eclipse_frost_greatsword.title",
		"hud.chroniclekeeps.eclipse_frost_greatsword.skill_v",
		EclipseGreatswordCombatManager.CD_SKILL_V,
		0xC8090D1A, // panelBg
		0xCC0A1020, // pillBg
		0xEE5B9BFF, // borderReady (#5B9BFF)
		0xCC345A9E, // borderCd
		0xAA0C1428, // barBg
		0xFF3E72D6, // barLo (#5B9BFF deep blue)
		0xFFA8D8FF, // barHi (#A8D8FF bright frost core)
		0xFFD4ECFF, // textReady
		0xFF839BC2, // textCd
		0xFFC6E2FF  // pillText
	);

	private static final WeaponTheme THEME_DRAVENS_CLAW = new WeaponTheme(
		"hud.chroniclekeeps.dravens_claw.title",
		"hud.chroniclekeeps.dravens_claw.skill_v",
		DravensClawTimeline.CD_SKILL_V,
		0xC814090E, // panelBg
		0xCC1A0B11, // pillBg
		0xEEE0485A, // borderReady (#E0485A crimson steel)
		0xCC8A2C38, // borderCd
		0xAA200D14, // barBg
		0xFFC43448, // barLo (#E0485A)
		0xFFFF6B7B, // barHi (#FF6B7B)
		0xFFFFCFD6, // textReady
		0xFFB58690, // textCd
		0xFFFFD4DA  // pillText
	);

	private WeaponSkillHudOverlay() {}

	public static void register() {
		HudRenderCallback.EVENT.register(WeaponSkillHudOverlay::render);
	}

	private static void render(GuiGraphics g, DeltaTracker deltaTracker) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) {
			return;
		}

		Item held = player.getMainHandItem().getItem();
		WeaponTheme theme;
		int cdTicks;
		int parryTicks;
		boolean ultActive;
		int pid = player.getId();

		if (held instanceof FrostDragonBladeItem) {
			theme = THEME_FROST_BLADE;
			cdTicks = FrostDragonBladeClient.getLocalCdV();
			parryTicks = FrostDragonBladeClient.getLocalParryCounterTicks();
			ultActive = FrostDragonBladeClient.isUltActive(pid);
		} else if (held instanceof EclipseFrostGreatswordItem) {
			theme = THEME_ECLIPSE_GREATSWORD;
			cdTicks = EclipseFrostGreatswordClient.getLocalCdV();
			parryTicks = EclipseFrostGreatswordClient.getLocalParryCounterTicks();
			ultActive = EclipseFrostGreatswordClient.isUltActive(pid);
		} else if (held instanceof DravensClawItem) {
			theme = THEME_DRAVENS_CLAW;
			cdTicks = DravensClawClient.getLocalCdV();
			parryTicks = DravensClawClient.getLocalParryCounterTicks();
			ultActive = DravensClawClient.isUltActive(pid);
		} else {
			return;
		}

		float pt = deltaTracker.getGameTimeDeltaPartialTick(true);
		float pulse = computePulse(mc.level.getGameTime(), pt);
		float cdRem = (cdTicks > 0) ? Math.max(0.0F, cdTicks - pt) : 0.0F;
		float parryRem = (parryTicks > 0) ? Math.max(0.0F, parryTicks - pt) : 0.0F;
		boolean ready = cdRem <= 0.05F;
		boolean parryReady = parryRem > 0.05F;

		int panelX = computePanelX(g, player, PANEL_W);
		int panelY = g.guiHeight() - PANEL_H;
		Font font = mc.font;

		// =====================================================================
		// TIER 2 (BOTTOM PANEL): Single [R] Active Skill + Smooth Cooldown Bar
		// =====================================================================
		int border = (parryReady || ultActive)
			? lerpArgb(theme.borderReady, 0xFFFFFFFF, pulse)
			: (ready ? theme.borderReady : theme.borderCd);
		g.fill(panelX, panelY, panelX + PANEL_W, panelY + PANEL_H, theme.panelBg);
		g.renderOutline(panelX, panelY, PANEL_W, PANEL_H, border);

		String keyV = WeaponSkillClientRouter.getUltimateKeyBadge();
		String skillName = Component.translatable(theme.skillKey).getString();
		String rowText;
		float rowFrac;
		int rowTextCol;

		if (ultActive) {
			rowText = "✦ " + skillName + "...";
			rowFrac = 1.0F;
			rowTextCol = lerpArgb(theme.barHi, 0xFFFFFFFF, pulse);
		} else if (ready) {
			rowText = "[" + keyV + "] " + skillName + " ★";
			rowFrac = 1.0F;
			rowTextCol = theme.textReady;
		} else {
			float maxCd = player.getAbilities().instabuild ? 40.0F : (float) theme.maxCdTicks;
			rowText = "[" + keyV + "] " + skillName + "  " + formatSeconds(cdRem);
			rowFrac = Mth.clamp(1.0F - cdRem / Math.max(1.0F, maxCd), 0.0F, 1.0F);
			rowTextCol = theme.textCd;
		}

		drawRowBar(
			g, font,
			panelX + 4, panelY + 4, PANEL_W - 8,
			rowText, rowFrac,
			rowTextCol, theme.barBg, theme.barLo, theme.barHi
		);

		// =====================================================================
		// TIER 1 (TOP STATUS PILL): Combat Stance + Guard/Parry [RMB]
		// =====================================================================
		int pillY = panelY - PILL_H - PILL_GAP;
		String pillText;
		int pillBg;
		int pillBorder;
		int pillTextCol;

		if (parryReady) {
			pillText = Component.translatable("hud.chroniclekeeps.weapon.parry_ready", formatSeconds(parryRem)).getString();
			pillBg = 0xCC2C2208;
			pillBorder = lerpArgb(0xFFFFCC38, 0xFFFFFFFF, pulse);
			pillTextCol = 0xFFFFF2B0;
		} else {
			pillText = Component.translatable(theme.titleKey).getString();
			pillBg = theme.pillBg;
			pillBorder = ready ? theme.borderReady : theme.borderCd;
			pillTextCol = theme.pillText;
		}

		drawPill(g, font, panelX, pillY, PANEL_W, PILL_H, pillText, pillBg, pillBorder, pillTextCol);
	}

	private static int computePanelX(GuiGraphics g, LocalPlayer player, int panelW) {
		int hotbarLeft = g.guiWidth() / 2 - 91;
		boolean offhandOnLeft = !player.getOffhandItem().isEmpty() && player.getMainArm() == HumanoidArm.RIGHT;
		int panelRight = offhandOnLeft ? (hotbarLeft - 33) : (hotbarLeft - 6);
		return Math.max(4, panelRight - panelW);
	}

	private static void drawPill(
		GuiGraphics g, Font font, int x, int y, int w, int h,
		String text, int bgArgb, int borderArgb, int textArgb
	) {
		g.fill(x, y, x + w, y + h, bgArgb);
		g.renderOutline(x, y, w, h, borderArgb);
		drawCenteredScaled(g, font, text, x + w * 0.5F, y + 2.6F, w - 6.0F, 0.65F, textArgb);
	}

	private static void drawRowBar(
		GuiGraphics g, Font font, int x, int y, int w, String label,
		float frac, int textCol, int barBg, int barLo, int barHi
	) {
		int rawW = Math.max(1, font.width(label));
		float scale = Math.min(0.72F, (float) w / (float) rawW);
		g.pose().pushPose();
		g.pose().translate(x, y, 0.0F);
		g.pose().scale(scale, scale, 1.0F);
		g.drawString(font, label, 0, 0, textCol, true);
		g.pose().popPose();

		int barY = y + 8;
		int barH = 3;
		g.fill(x, barY, x + w, barY + barH, barBg);
		int fillW = Mth.clamp(Math.round(w * Mth.clamp(frac, 0.0F, 1.0F)), 0, w);
		if (fillW > 0) {
			if (frac >= 0.99F) {
				g.fillGradient(x, barY, x + fillW, barY + barH, barHi, barLo);
				g.fill(x, barY, x + fillW, barY + 1, 0x99FFFFFF);
			} else {
				g.fill(x, barY, x + fillW, barY + barH, barLo);
			}
		}
	}

	private static void drawCenteredScaled(
		GuiGraphics g, Font font, String text,
		float centerX, float y, float maxWidth, float maxScale, int color
	) {
		int rawW = Math.max(1, font.width(text));
		float scale = Math.min(maxScale, maxWidth / (float) rawW);
		g.pose().pushPose();
		g.pose().translate(centerX, y, 0.0F);
		g.pose().scale(scale, scale, 1.0F);
		g.drawString(font, text, -rawW / 2, 0, color, true);
		g.pose().popPose();
	}

	private static float computePulse(long gameTime, float partialTick) {
		float t = (gameTime % 24000L) + partialTick;
		return 0.5F + 0.5F * Mth.sin(t * 0.25F);
	}

	private static String formatSeconds(float ticks) {
		return String.format(Locale.ROOT, "%.1fs", Math.max(0.0F, ticks) / 20.0F);
	}

	private static int lerpArgb(int c1, int c2, float t) {
		t = Mth.clamp(t, 0.0F, 1.0F);
		int a = (int) Mth.lerp(t, (c1 >>> 24) & 0xFF, (c2 >>> 24) & 0xFF);
		int r = (int) Mth.lerp(t, (c1 >> 16) & 0xFF, (c2 >> 16) & 0xFF);
		int gr = (int) Mth.lerp(t, (c1 >> 8) & 0xFF, (c2 >> 8) & 0xFF);
		int b = (int) Mth.lerp(t, c1 & 0xFF, c2 & 0xFF);
		return (a << 24) | (r << 16) | (gr << 8) | b;
	}

	private record WeaponTheme(
		String titleKey,
		String skillKey,
		int maxCdTicks,
		int panelBg,
		int pillBg,
		int borderReady,
		int borderCd,
		int barBg,
		int barLo,
		int barHi,
		int textReady,
		int textCd,
		int pillText
	) {}
}

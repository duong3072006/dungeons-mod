package com.chroniclekeeps.race.client;

import com.chroniclekeeps.race.RaceRarity;
import com.chroniclekeeps.race.RaceType;
import com.chroniclekeeps.race.RaceWeightConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Single-Race Roulette / Spin Screen with a Fixed Left-Side Drop-Rate Table.
 * - Replaces the legacy 3-choice selection UI completely.
 * - Left Panel (Fixed): displays all 11 races grouped by rarity (Legendary -> Epic -> Rare -> Common)
 *   with exact drop percentages synced from {@code config/chroniclekeeps/race_weights.json}, live
 *   pointer highlighting, interactive race inspection tooltips on hover, and the Legendary Pity progress bar.
 * - Right Stage: horizontal scissored roulette wheel with easing deceleration, pitch-shifting click sounds,
 *   central gold pointer needle, sparkle burst on reveal, full awakened race dossier, and Spin / Claim controls.
 * - Blocks ESC until the player spins and claims their single server-rolled lineage.
 */
public class RaceRouletteScreen extends Screen {
	private enum State {
		READY,
		WAITING_SERVER,
		SPINNING,
		REVEALED
	}

	private static final int STRIP_LENGTH = 72;
	private static final int TARGET_INDEX = 54;
	private static final float SPIN_DURATION_SEC = 4.35F;

	private static final int GOLD_BRIGHT = 0xFFFDE047;
	private static final int GOLD_MID = 0xFFD4A024;
	private static final int PANEL_BG = 0xEC0E1320;
	private static final int PANEL_BG_DARK = 0xF2090D16;
	private static final int PORTRAIT_FRAME_BG = 0xFF141824;

	private static final int HEADER_STATS_COLOR = 0xFF7DD3FC;
	private static final int HEADER_PASSIVES_COLOR = 0xFF4ADE80;
	private static final int HEADER_WEAKNESS_COLOR = 0xFFF87171;
	private static final int BODY_TEXT_COLOR = 0xFFF1F5F9;
	private static final int MUTED_TEXT_COLOR = 0xFFCBD5E1;

	private static final List<RaceType> IDLE_SHOWCASE = List.of(
		RaceType.HUMAN, RaceType.ELF, RaceType.ORC, RaceType.DWARF,
		RaceType.ANGEL, RaceType.GOBLIN, RaceType.BEASTKIN, RaceType.AVIAN,
		RaceType.LIZARDFOLK, RaceType.UNDEAD, RaceType.DRAGONBORN
	);

	private final RaceWeightConfig.Snapshot config;
	private final Map<RaceRarity, List<RaceWeightConfig.Entry>> groupedEntries;
	private final RandomSource visualRandom = RandomSource.create();
	private final List<RaceType> spinStrip = new ArrayList<>(STRIP_LENGTH);
	private final List<Sparkle> sparkles = new ArrayList<>();

	private State state = State.READY;
	private int playerPityCounter;
	private int pendingNewPity;
	private boolean pityTriggered = false;
	private RaceType wonRace = RaceType.NONE;
	private boolean claimSent = false;

	private long lastFrameMillis = 0L;
	private float animTime = 0.0F;
	private double idleScrollTile = 0.0;
	private double currentScrollTile = 0.0;
	private double startScrollTile = 0.0;
	private double targetScrollTile = TARGET_INDEX;
	private float spinElapsedSec = 0.0F;
	private int lastTickTileIndex = -1;
	private float needleKick = 0.0F;
	private float revealFlash = 0.0F;
	private float buttonHoverLerp = 0.0F;

	private float leftScroll = 0.0F;
	private float leftMaxScroll = 0.0F;
	private float dossierScroll = 0.0F;
	private float dossierMaxScroll = 0.0F;

	// Responsive layout geometry
	private int pad;
	private int leftX, leftY, leftW, leftH;
	private int tableTop, tableBot;
	private int rightX, rightY, rightW, rightH, stageCx;
	private int reelX, reelY, reelW, reelH;
	private int tileW, tileH, tileGap, tileStep, tilePortraitSize;
	private int infoX, infoY, infoW, infoH;
	private int btnX, btnY, btnW, btnH;

	public RaceRouletteScreen(RaceWeightConfig.Snapshot config, int playerPityCounter, RaceType pendingSpinRace) {
		super(Component.translatable("screen.chroniclekeeps.race_roulette.title"));
		this.config = (config != null) ? config : RaceWeightConfig.get();
		this.groupedEntries = this.config.entriesByRarity();
		this.playerPityCounter = Math.max(0, playerPityCounter);
		this.pendingNewPity = this.playerPityCounter;

		if (pendingSpinRace != null && pendingSpinRace.isSelectable()) {
			// Anti-relog resume: player already rolled before disconnecting, lock directly to their won lineage
			this.wonRace = pendingSpinRace;
			buildSpinStrip(pendingSpinRace);
			this.currentScrollTile = TARGET_INDEX;
			this.targetScrollTile = TARGET_INDEX;
			this.state = State.REVEALED;
		}
	}

	@Override
	protected void init() {
		super.init();
		this.lastFrameMillis = Util.getMillis();
		computeLayout();
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	@Override
	public boolean isPauseScreen() {
		return true;
	}

	/**
	 * Invoked by {@link RaceClientNetworking} when the server replies with the authoritative single rolled race.
	 */
	public void startSpinAnimation(RaceType rolledRace, int newPityCounter, boolean pityFired) {
		if (rolledRace == null || !rolledRace.isSelectable()) {
			this.state = State.READY;
			return;
		}
		this.wonRace = rolledRace;
		this.pendingNewPity = Math.max(0, newPityCounter);
		this.pityTriggered = pityFired;
		this.claimSent = false;
		this.dossierScroll = 0.0F;
		this.sparkles.clear();

		buildSpinStrip(rolledRace);

		this.startScrollTile = 3.0 + this.visualRandom.nextDouble() * 1.5;
		double subTileJitter = (this.visualRandom.nextDouble() * 0.42) - 0.21;
		this.targetScrollTile = TARGET_INDEX + subTileJitter;
		this.currentScrollTile = this.startScrollTile;
		this.spinElapsedSec = 0.0F;
		this.lastTickTileIndex = (int) Math.round(this.currentScrollTile);
		this.state = State.SPINNING;
		this.lastFrameMillis = Util.getMillis();

		playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.25F, 0.65F);
	}

	private void buildSpinStrip(RaceType targetRace) {
		this.spinStrip.clear();
		RaceType prev = null;
		for (int i = 0; i < STRIP_LENGTH; i++) {
			RaceType pick = sampleNonRepeating(prev);
			this.spinStrip.add(pick);
			prev = pick;
		}

		// Place purely visual high-tier suspense tiles occasionally nearby (never altering the locked targetRace)
		if (TARGET_INDEX - 2 >= 0 && this.visualRandom.nextFloat() < 0.55F) {
			RaceType tease = this.visualRandom.nextBoolean() ? RaceType.ANGEL : RaceType.DRAGONBORN;
			if (tease != targetRace) {
				this.spinStrip.set(TARGET_INDEX - 2, tease);
			}
		}
		if (TARGET_INDEX + 1 < STRIP_LENGTH && this.visualRandom.nextFloat() < 0.45F) {
			RaceType tease = switch (this.visualRandom.nextInt(4)) {
				case 0 -> RaceType.ANGEL;
				case 1 -> RaceType.DRAGONBORN;
				case 2 -> RaceType.AVIAN;
				default -> RaceType.ELF;
			};
			if (tease != targetRace) {
				this.spinStrip.set(TARGET_INDEX + 1, tease);
			}
		}

		this.spinStrip.set(TARGET_INDEX, targetRace);
		// Prevent adjacent duplicate touching the target tile so the landing frame pops cleanly
		if (TARGET_INDEX > 0 && this.spinStrip.get(TARGET_INDEX - 1) == targetRace) {
			this.spinStrip.set(TARGET_INDEX - 1, sampleDistinctFrom(targetRace));
		}
		if (TARGET_INDEX + 1 < STRIP_LENGTH && this.spinStrip.get(TARGET_INDEX + 1) == targetRace) {
			this.spinStrip.set(TARGET_INDEX + 1, sampleDistinctFrom(targetRace));
		}
	}

	private RaceType sampleNonRepeating(RaceType prev) {
		for (int attempt = 0; attempt < 6; attempt++) {
			RaceType candidate = this.config.sampleWeighted(this.visualRandom);
			if (candidate != prev) {
				return candidate;
			}
		}
		return this.config.sampleWeighted(this.visualRandom);
	}

	private RaceType sampleDistinctFrom(RaceType avoid) {
		for (int attempt = 0; attempt < 10; attempt++) {
			RaceType candidate = this.config.sampleWeighted(this.visualRandom);
			if (candidate != avoid) {
				return candidate;
			}
		}
		return avoid == RaceType.HUMAN ? RaceType.ORC : RaceType.HUMAN;
	}

	private void computeLayout() {
		this.pad = Mth.clamp(this.width / 64, 5, 10);

		int maxLeft = Math.max(130, (int) (this.width * 0.36F));
		this.leftW = Mth.clamp((int) (this.width * 0.30F), 132, Math.min(204, maxLeft));
		this.leftX = this.pad;
		this.leftY = this.pad;
		this.leftH = Math.max(140, this.height - this.pad * 2);

		this.rightX = this.leftX + this.leftW + this.pad;
		this.rightY = this.pad;
		this.rightW = Math.max(164, this.width - this.rightX - this.pad);
		this.rightH = this.leftH;
		this.stageCx = this.rightX + this.rightW / 2;

		int headerH = (this.height >= 265) ? 31 : 24;
		this.reelX = this.rightX + 4;
		this.reelW = Math.max(150, this.rightW - 8);
		this.reelY = this.rightY + headerH + 2;
		this.reelH = Mth.clamp((int) (this.height * 0.255F), 56, 80);

		this.tileGap = 4;
		this.tileW = Mth.clamp(this.reelW / 5, 50, 74);
		this.tileStep = this.tileW + this.tileGap;
		this.tileH = Math.max(44, this.reelH - 12);
		this.tilePortraitSize = (this.tileH >= 56 && this.tileW >= 58) ? 32 : 24;

		this.btnH = 24;
		this.btnW = Mth.clamp((int) (this.rightW * 0.66F), 146, 240);
		this.btnX = this.stageCx - this.btnW / 2;
		this.btnY = this.rightY + this.rightH - this.btnH - 2;

		this.infoX = this.rightX + 4;
		this.infoW = Math.max(150, this.rightW - 8);
		this.infoY = this.reelY + this.reelH + 6;
		this.infoH = Math.max(52, this.btnY - this.infoY - 6);
	}

	private void updateAnimation(float dtSec) {
		this.animTime += dtSec * 20.0F;
		if (this.needleKick > 0.0F) {
			this.needleKick = Math.max(0.0F, this.needleKick - dtSec * 9.0F);
		}
		if (this.revealFlash > 0.0F) {
			this.revealFlash = Math.max(0.0F, this.revealFlash - dtSec * 1.45F);
		}

		if (this.state == State.READY || this.state == State.WAITING_SERVER) {
			double speed = (this.state == State.WAITING_SERVER) ? 2.6 : 0.55;
			this.idleScrollTile = (this.idleScrollTile + dtSec * speed) % IDLE_SHOWCASE.size();
		} else if (this.state == State.SPINNING) {
			this.spinElapsedSec += dtSec;
			float t = Mth.clamp(this.spinElapsedSec / SPIN_DURATION_SEC, 0.0F, 1.0F);
			double eased = 1.0 - Math.pow(1.0 - t, 4.15);
			this.currentScrollTile = this.startScrollTile + (this.targetScrollTile - this.startScrollTile) * eased;

			int centerIdx = Mth.clamp((int) Math.round(this.currentScrollTile), 0, this.spinStrip.size() - 1);
			if (centerIdx != this.lastTickTileIndex) {
				this.lastTickTileIndex = centerIdx;
				this.needleKick = 1.0F;
				float pitch = Mth.lerp(t, 1.55F, 0.78F);
				playSound(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.48F);
			}

			if (t >= 1.0F) {
				this.currentScrollTile = this.targetScrollTile;
				this.state = State.REVEALED;
				this.playerPityCounter = this.pendingNewPity;
				this.revealFlash = 1.0F;
				spawnRevealSparkles(this.wonRace);
				playRevealFanfare(this.wonRace);
			}
		}

		if (!this.sparkles.isEmpty()) {
			for (int i = this.sparkles.size() - 1; i >= 0; i--) {
				Sparkle s = this.sparkles.get(i);
				s.x += s.vx * dtSec;
				s.y += s.vy * dtSec;
				s.vy += 95.0F * dtSec;
				s.life -= dtSec;
				if (s.life <= 0.0F) {
					this.sparkles.remove(i);
				}
			}
		}
	}

	private void spawnRevealSparkles(RaceType race) {
		RaceRarity rarity = this.config.rarityOf(race);
		int count = (rarity == RaceRarity.LEGENDARY) ? 44 : (rarity == RaceRarity.EPIC ? 30 : 20);
		int cx = this.stageCx;
		int cy = this.reelY + this.reelH / 2;
		for (int i = 0; i < count; i++) {
			double angle = this.visualRandom.nextDouble() * Math.PI * 2.0;
			float speed = 42.0F + this.visualRandom.nextFloat() * (rarity == RaceRarity.LEGENDARY ? 135.0F : 95.0F);
			float maxLife = 0.55F + this.visualRandom.nextFloat() * 0.85F;
			int col = (i % 3 == 0) ? GOLD_BRIGHT : (i % 2 == 0 ? rarity.color() : ((0xFF << 24) | race.highlightColor()));
			int sz = (rarity == RaceRarity.LEGENDARY && i % 3 == 0) ? 3 : 2;
			this.sparkles.add(new Sparkle(
				cx, cy,
				(float) Math.cos(angle) * speed,
				(float) Math.sin(angle) * speed - 26.0F,
				maxLife, maxLife, col & 0x00FFFFFF, sz
			));
		}
	}

	private void playRevealFanfare(RaceType race) {
		RaceRarity rarity = this.config.rarityOf(race);
		switch (rarity) {
			case LEGENDARY -> {
				playSound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.05F, 0.85F);
				playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.15F, 0.90F);
			}
			case EPIC -> {
				playSound(SoundEvents.PLAYER_LEVELUP, 1.20F, 0.72F);
				playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.35F, 0.65F);
			}
			case RARE -> playSound(SoundEvents.PLAYER_LEVELUP, 1.02F, 0.60F);
			case COMMON -> playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.08F, 0.72F);
		}
	}

	private RaceType getPointerRace() {
		if ((this.state == State.SPINNING || this.state == State.REVEALED) && !this.spinStrip.isEmpty()) {
			int idx = Mth.clamp((int) Math.round(this.currentScrollTile), 0, this.spinStrip.size() - 1);
			return this.spinStrip.get(idx);
		}
		int idx = Math.floorMod((int) Math.round(this.idleScrollTile), IDLE_SHOWCASE.size());
		return IDLE_SHOWCASE.get(idx);
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		// Deep slate-obsidian backdrop rendered FIRST underneath everything
		g.fillGradient(0, 0, this.width, this.height, 0xD2080C15, 0xE2101727);

		// Rarity-tinted ambient aura on reveal or spin
		RaceType focus = (this.state == State.REVEALED && this.wonRace.isSelectable()) ? this.wonRace : getPointerRace();
		if (focus != null && focus.isSelectable()) {
			RaceRarity rarity = this.config.rarityOf(focus);
			int auraRgb = (this.state == State.REVEALED) ? rarity.rgb() : (focus.accentColor() & 0x00FFFFFF);
			int baseAlpha = (this.state == State.REVEALED) ? 36 : 16;
			int pulse = (int) (8 * Math.sin(this.animTime * 0.10));
			int alpha = Mth.clamp(baseAlpha + pulse, 10, 56);
			g.fillGradient(this.rightX, 0, this.width, this.height * 2 / 3, (alpha << 24) | auraRgb, 0x00000000);
		}

		// Floating atmospheric motes
		int moteRgb = (this.state == State.REVEALED && this.wonRace.isSelectable())
			? this.config.rarityOf(this.wonRace).rgb()
			: (GOLD_BRIGHT & 0x00FFFFFF);
		for (int i = 0; i < 24; i++) {
			float seedX = ((i * 79 + 17) % 100) / 100.0F;
			float speed = 0.12F + (i % 5) * 0.045F;
			float phase = (i * 31.7F + this.animTime * speed) % (this.height + 20);
			int mx = (int) (seedX * this.width + Math.sin(this.animTime * 0.024 + i) * 8.0);
			int my = (int) (this.height + 10 - phase);
			float twinkle = 0.35F + 0.65F * (0.5F + 0.5F * Mth.sin(this.animTime * 0.07F + i * 1.9F));
			int alpha = Mth.clamp((int) (twinkle * 110.0F), 18, 125);
			int sz = (i % 4 == 0) ? 2 : 1;
			g.fill(mx, my, mx + sz, my + sz, (alpha << 24) | moteRgb);
		}

		g.fill(0, 0, this.width, 2, 0xCC8A6B2F);
		g.fill(0, this.height - 2, this.width, this.height, 0xCC8A6B2F);
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		long now = Util.getMillis();
		float dtSec = (this.lastFrameMillis == 0L) ? 0.016F : Mth.clamp((now - this.lastFrameMillis) / 1000.0F, 0.0F, 0.05F);
		this.lastFrameMillis = now;

		computeLayout();
		updateAnimation(dtSec);

		// 1. Backdrop FIRST
		super.render(g, mouseX, mouseY, partialTick);
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		RenderSystem.enableBlend();

		RaceType pointerRace = getPointerRace();

		// 2. Fixed Left-Side Drop-Rate Table Panel
		RaceWeightConfig.Entry hoveredTableEntry = renderLeftDropRatePanel(g, mouseX, mouseY, pointerRace);

		// 3. Right Stage Frame, Header, Roulette Wheel, Dossier, Action Button
		renderRightStageContainer(g);
		renderStageHeader(g);
		renderRouletteViewport(g, pointerRace);
		renderInfoOrResultPanel(g, pointerRace);

		boolean btnEnabled = (this.state == State.READY) || (this.state == State.REVEALED && !this.claimSent);
		boolean btnHovered = btnEnabled && isPointInRect(mouseX, mouseY, this.btnX, this.btnY, this.btnW, this.btnH);
		this.buttonHoverLerp += ((btnHovered ? 1.0F : 0.0F) - this.buttonHoverLerp) * Math.min(1.0F, dtSec * 12.0F);
		renderActionButton(g, btnEnabled, btnHovered);

		// 4. Reveal radial sparkles + soft flash
		renderSparkles(g);

		// 5. Hover Tooltip for any race row in the Fixed Left Drop-Rate Table (drawn strictly on top)
		if (hoveredTableEntry != null) {
			renderRaceInspectionTooltip(g, hoveredTableEntry, mouseX, mouseY);
		}

		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private RaceWeightConfig.Entry renderLeftDropRatePanel(GuiGraphics g, int mouseX, int mouseY, RaceType pointerRace) {
		int x = this.leftX;
		int y = this.leftY;
		int w = this.leftW;
		int h = this.leftH;

		// Outer shadow & slate panel surface
		g.fill(x + 3, y + 4, x + w + 3, y + h + 4, 0x66000000);
		g.fill(x, y, x + w, y + h, PANEL_BG);
		g.fillGradient(x + 1, y + 1, x + w - 1, y + 22, 0xDD2A2112, 0x00101624);
		drawOutline(g, x, y, w, h, 0xDD9A7732);
		drawOutline(g, x + 2, y + 2, w - 4, h - 4, 0x552E3B56);
		drawDiamond(g, x + 3, y + 3, 2, GOLD_BRIGHT);
		drawDiamond(g, x + w - 4, y + 3, 2, GOLD_BRIGHT);
		drawDiamond(g, x + 3, y + h - 4, 2, GOLD_BRIGHT);
		drawDiamond(g, x + w - 4, y + h - 4, 2, GOLD_BRIGHT);

		// Header title
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		Component headerComp = Component.translatable("screen.chroniclekeeps.race_roulette.drop_table_title")
			.withStyle(ChatFormatting.BOLD);
		g.drawCenteredString(this.font, headerComp, x + w / 2, y + 6, GOLD_BRIGHT);
		g.fill(x + 6, y + 18, x + w - 6, y + 19, 0xAA9A7732);

		// Reserve footer space for Pity Bar + hover hint
		int footerH = this.config.enablePitySystem()
			? ((this.height >= 265) ? 38 : 29)
			: 15;
		this.tableTop = y + 21;
		this.tableBot = y + h - footerH - 3;

		int rowH = (this.height >= 270) ? 16 : 15;
		int tierHeaderH = 12;

		// Measure total content height
		int contentH = 2;
		for (Map.Entry<RaceRarity, List<RaceWeightConfig.Entry>> grp : this.groupedEntries.entrySet()) {
			if (grp.getValue().isEmpty()) continue;
			contentH += tierHeaderH + 1 + grp.getValue().size() * rowH + 3;
		}
		int visibleH = Math.max(24, this.tableBot - this.tableTop);
		this.leftMaxScroll = Math.max(0.0F, contentH - visibleH);
		this.leftScroll = Mth.clamp(this.leftScroll, 0.0F, this.leftMaxScroll);

		RaceWeightConfig.Entry hoveredEntry = null;

		boolean hasScrollbar = this.leftMaxScroll > 1.0F;
		int contentRight = x + w - (hasScrollbar ? 8 : 5);
		int contentLeft = x + 5;
		int contentW = Math.max(60, contentRight - contentLeft);

		g.enableScissor(x + 3, this.tableTop, x + w - 3, this.tableBot);
		int drawY = this.tableTop + 1 - Math.round(this.leftScroll);

		for (Map.Entry<RaceRarity, List<RaceWeightConfig.Entry>> grp : this.groupedEntries.entrySet()) {
			List<RaceWeightConfig.Entry> tierEntries = grp.getValue();
			if (tierEntries.isEmpty()) continue;
			RaceRarity rarity = grp.getKey();

			// Tier section banner
			if (drawY + tierHeaderH >= this.tableTop - 2 && drawY <= this.tableBot + 2) {
				g.fill(contentLeft, drawY, contentRight, drawY + tierHeaderH, (0xD8 << 24) | (rarity.bannerBg() & 0x00FFFFFF));
				g.fill(contentLeft, drawY, contentLeft + 2, drawY + tierHeaderH, rarity.color());
				g.fill(contentLeft, drawY + tierHeaderH - 1, contentRight, drawY + tierHeaderH, (0x55 << 24) | rarity.rgb());

				RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
				Component tierLeft = rarity.badgeComponent();
				String tierPct = formatPercent(this.config.totalPercentForRarity(rarity));
				int pctW = this.font.width(tierPct);
				int maxTierW = Math.max(24, contentW - pctW - 10);
				if (this.font.width(tierLeft) <= maxTierW) {
					g.drawString(this.font, tierLeft, contentLeft + 5, drawY + 2, rarity.color(), true);
				} else {
					String clippedTier = clipText(tierLeft.getString(), maxTierW);
					g.drawString(this.font, Component.literal(clippedTier).withStyle(ChatFormatting.BOLD), contentLeft + 5, drawY + 2, rarity.color(), true);
				}
				g.drawString(this.font, tierPct, contentRight - pctW - 3, drawY + 2, rarity.highlightColor(), true);
			}
			drawY += tierHeaderH + 1;

			// Race rows inside tier
			for (RaceWeightConfig.Entry entry : tierEntries) {
				RaceType race = entry.race();
				if (drawY + rowH >= this.tableTop && drawY <= this.tableBot) {
					int hitTop = Math.max(drawY, this.tableTop);
					int hitBot = Math.min(drawY + rowH, this.tableBot);
					boolean rowHovered = hitBot > hitTop && isPointInRect(mouseX, mouseY, contentLeft, hitTop, contentW, hitBot - hitTop);
					if (rowHovered) {
						hoveredEntry = entry;
					}

					boolean isWon = (this.state == State.REVEALED && race == this.wonRace);
					boolean isPointer = (this.state == State.SPINNING && race == pointerRace);

					// Row background highlight
					if (isWon) {
						float pulse = 0.78F + 0.22F * Mth.sin(this.animTime * 0.16F);
						int bgA = (int) (135 * pulse);
						g.fill(contentLeft, drawY, contentRight, drawY + rowH - 1, (bgA << 24) | rarity.rgb());
						drawOutline(g, contentLeft, drawY, contentW, rowH - 1, GOLD_BRIGHT);
					} else if (isPointer) {
						g.fill(contentLeft, drawY, contentRight, drawY + rowH - 1, (0x66 << 24) | rarity.rgb());
						g.fill(contentLeft, drawY, contentLeft + 2, drawY + rowH - 1, rarity.color());
					} else if (rowHovered) {
						g.fill(contentLeft, drawY, contentRight, drawY + rowH - 1, 0x8824324D);
						g.fill(contentLeft, drawY, contentLeft + 2, drawY + rowH - 1, GOLD_BRIGHT);
					} else {
						g.fill(contentLeft, drawY, contentRight, drawY + rowH - 1, 0x44141B2B);
					}

					// 12x12 pixel-art race portrait
					int pSz = 12;
					int px = contentLeft + 4;
					int py = drawY + (rowH - 1 - pSz) / 2;
					g.fill(px - 1, py - 1, px + pSz + 1, py + pSz + 1, PORTRAIT_FRAME_BG);
					drawOutline(g, px - 1, py - 1, pSz + 2, pSz + 2, isWon ? GOLD_BRIGHT : ((0xCC << 24) | (race.accentColor() & 0x00FFFFFF)));

					RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
					RenderSystem.enableBlend();
					g.blit(race.portraitTexture(), px, py, 0.0F, 0.0F, pSz, pSz, pSz, pSz);

					// Percentage right-aligned
					String pctStr = entry.formattedPercent();
					int pctW = this.font.width(pctStr);
					int pctX = contentRight - pctW - 3;
					int textY = drawY + (rowH - 9) / 2;
					int pctCol = isWon ? 0xFFFFFFFF : rarity.highlightColor();
					g.drawString(this.font, pctStr, pctX, textY, pctCol, true);

					// Race name clipped cleanly so it never overlaps percentage
					int nameX = px + pSz + 4;
					int maxNameW = Math.max(20, pctX - nameX - 4);
					String rawName = race.displayName().getString();
					String clipped = clipText(rawName, maxNameW);
					Component nameComp = (isWon || isPointer || rarity == RaceRarity.LEGENDARY)
						? Component.literal(clipped).withStyle(ChatFormatting.BOLD)
						: Component.literal(clipped);
					int nameCol = isWon ? 0xFFFFFFFF : (isPointer ? GOLD_BRIGHT : (rarity == RaceRarity.LEGENDARY ? 0xFFFFF0A6 : BODY_TEXT_COLOR));
					g.drawString(this.font, nameComp, nameX, textY, nameCol, true);
				}
				drawY += rowH;
			}
			drawY += 3;
		}
		g.disableScissor();

		// Scrollbar when compact
		if (hasScrollbar) {
			int trackX = x + w - 6;
			int trackH = Math.max(12, this.tableBot - this.tableTop);
			g.fill(trackX, this.tableTop, trackX + 2, this.tableBot, 0x663B4763);
			int thumbH = Math.max(14, (int) (trackH * ((float) visibleH / Math.max(1, contentH))));
			int thumbY = this.tableTop + (int) ((trackH - thumbH) * (this.leftScroll / this.leftMaxScroll));
			g.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, GOLD_BRIGHT);
		}

		// Footer inside Left Panel: Pity System Progress Bar & Hover Hint
		int footY = this.tableBot + 2;
		g.fill(x + 5, footY, x + w - 5, footY + 1, 0x889A7732);
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		if (this.config.enablePitySystem()) {
			int pityMax = Math.max(1, this.config.pitySpinCount());
			int pityCur = Mth.clamp(this.playerPityCounter, 0, pityMax);
			Component pityLabel = Component.translatable("screen.chroniclekeeps.race_roulette.pity_label")
				.withStyle(ChatFormatting.BOLD);
			String countStr = pityCur + "/" + pityMax;
			int countW = this.font.width(countStr);

			int labelY = footY + 4;
			String clippedLabel = clipText(pityLabel.getString(), Math.max(30, w - 16 - countW));
			g.drawString(this.font, clippedLabel, x + 6, labelY, GOLD_BRIGHT, true);
			g.drawString(this.font, countStr, x + w - 6 - countW, labelY, 0xFFFFF5BA, true);

			int barX = x + 6;
			int barY = labelY + 11;
			int barW = w - 12;
			int barH = 6;
			g.fill(barX, barY, barX + barW, barY + barH, 0xEE141A29);
			drawOutline(g, barX, barY, barW, barH, 0xBB9A7732);
			float ratio = Mth.clamp((float) pityCur / (float) pityMax, 0.0F, 1.0F);
			int fillW = Math.round((barW - 2) * ratio);
			if (fillW > 0) {
				g.fillGradient(barX + 1, barY + 1, barX + 1 + fillW, barY + barH - 1, GOLD_BRIGHT, GOLD_MID);
			}

			if (this.height >= 265) {
				Component hint = Component.translatable("screen.chroniclekeeps.race_roulette.hover_hint");
				String clippedHint = clipText(hint.getString(), w - 12);
				g.drawCenteredString(this.font, clippedHint, x + w / 2, barY + 9, 0xFF94A3B8);
			}
		} else {
			Component hint = Component.translatable("screen.chroniclekeeps.race_roulette.hover_hint");
			String clippedHint = clipText(hint.getString(), w - 12);
			g.drawCenteredString(this.font, clippedHint, x + w / 2, footY + 4, 0xFF94A3B8);
		}

		return hoveredEntry;
	}

	private void renderRightStageContainer(GuiGraphics g) {
		int x = this.rightX;
		int y = this.rightY;
		int w = this.rightW;
		int h = this.rightH;

		g.fill(x + 3, y + 4, x + w + 3, y + h + 4, 0x66000000);
		g.fill(x, y, x + w, y + h, PANEL_BG);

		int borderCol = 0xCC9A7732;
		if (this.state == State.REVEALED && this.wonRace.isSelectable()) {
			RaceRarity rarity = this.config.rarityOf(this.wonRace);
			borderCol = rarity.color();
		}
		drawOutline(g, x, y, w, h, borderCol);
		drawOutline(g, x + 2, y + 2, w - 4, h - 4, 0x552E3B56);
		drawDiamond(g, x + 3, y + 3, 2, GOLD_BRIGHT);
		drawDiamond(g, x + w - 4, y + 3, 2, GOLD_BRIGHT);
		drawDiamond(g, x + 3, y + h - 4, 2, GOLD_BRIGHT);
		drawDiamond(g, x + w - 4, y + h - 4, 2, GOLD_BRIGHT);
	}

	private void renderStageHeader(GuiGraphics g) {
		int cx = this.stageCx;
		int topY = this.rightY + 5;
		int ruleHalf = Mth.clamp(this.rightW / 3, 55, 130);

		g.fillGradient(cx - ruleHalf, topY, cx, topY + 1, 0x00FDE047, 0xDDFDE047);
		g.fillGradient(cx, topY, cx + ruleHalf, topY + 1, 0xDDFDE047, 0x00FDE047);
		drawDiamond(g, cx, topY, 2, GOLD_BRIGHT);

		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		float scale = (this.rightW >= 290 && this.height >= 265) ? 1.18F : 1.02F;
		g.pose().pushPose();
		g.pose().translate(cx, topY + 4, 0);
		g.pose().scale(scale, scale, 1.0F);
		Component title = Component.translatable("screen.chroniclekeeps.race_roulette.title").withStyle(ChatFormatting.BOLD);
		g.drawCenteredString(this.font, title, 0, 0, GOLD_BRIGHT);
		g.pose().popPose();

		if (this.height >= 265) {
			Component subtitle;
			int subColor = MUTED_TEXT_COLOR;
			if (this.state == State.REVEALED && this.wonRace.isSelectable()) {
				RaceRarity rarity = this.config.rarityOf(this.wonRace);
				if (this.pityTriggered) {
					subtitle = Component.translatable("screen.chroniclekeeps.race_roulette.pity_triggered")
						.withStyle(ChatFormatting.BOLD);
					subColor = GOLD_BRIGHT;
				} else {
					subtitle = Component.translatable(
						"screen.chroniclekeeps.race_roulette.subtitle_revealed",
						rarity.badgeComponent(),
						this.wonRace.styledDisplayName()
					);
					subColor = rarity.highlightColor();
				}
			} else if (this.state == State.SPINNING || this.state == State.WAITING_SERVER) {
				subtitle = Component.translatable("screen.chroniclekeeps.race_roulette.subtitle_spinning");
				subColor = 0xFFFDE68A;
			} else {
				subtitle = Component.translatable("screen.chroniclekeeps.race_roulette.subtitle_ready");
			}
			String clippedSub = clipText(subtitle.getString(), this.rightW - 18);
			// Render rich styled component directly when it fits cleanly
			if (this.font.width(subtitle) <= this.rightW - 16) {
				g.drawCenteredString(this.font, subtitle, cx, topY + 16, subColor);
			} else {
				g.drawCenteredString(this.font, clippedSub, cx, topY + 16, subColor);
			}
		}
	}

	private void renderRouletteViewport(GuiGraphics g, RaceType pointerRace) {
		int vx = this.reelX;
		int vy = this.reelY;
		int vw = this.reelW;
		int vh = this.reelH;

		// Recessed obsidian slot well
		g.fill(vx, vy, vx + vw, vy + vh, PANEL_BG_DARK);
		g.fillGradient(vx + 1, vy + 1, vx + vw - 1, vy + 8, 0x99000000, 0x00000000);
		g.fillGradient(vx + 1, vy + vh - 8, vx + vw - 1, vy + vh - 1, 0x00000000, 0x99000000);

		int bezelCol = (this.state == State.REVEALED && this.wonRace.isSelectable())
			? this.config.rarityOf(this.wonRace).color()
			: 0xEEB38B32;
		drawOutline(g, vx, vy, vw, vh, bezelCol);
		drawOutline(g, vx + 1, vy + 1, vw - 2, vh - 2, 0x77253149);

		// Scissored horizontal tile strip
		g.enableScissor(vx + 2, vy + 2, vx + vw - 2, vy + vh - 2);
		int tileY = vy + (vh - this.tileH) / 2;

		if ((this.state == State.SPINNING || this.state == State.REVEALED) && !this.spinStrip.isEmpty()) {
			int visibleHalf = (vw / this.tileStep) / 2 + 2;
			int baseIdx = (int) Math.floor(this.currentScrollTile);
			int minI = Math.max(0, baseIdx - visibleHalf);
			int maxI = Math.min(this.spinStrip.size() - 1, baseIdx + visibleHalf);

			for (int i = minI; i <= maxI; i++) {
				double cx = this.stageCx + (i - this.currentScrollTile) * this.tileStep;
				int tx = (int) Math.round(cx - this.tileW * 0.5);
				if (tx + this.tileW < vx || tx > vx + vw) continue;
				boolean isWinnerTile = (this.state == State.REVEALED && i == TARGET_INDEX);
				boolean isCenterTile = (Math.abs(cx - this.stageCx) <= this.tileW * 0.52);
				renderReelTile(g, this.spinStrip.get(i), tx, tileY, isWinnerTile, isCenterTile);
			}
		} else {
			// Smooth infinitely wrapping idle showcase strip
			int count = IDLE_SHOWCASE.size();
			int visibleHalf = (vw / this.tileStep) / 2 + 2;
			int baseIdx = (int) Math.floor(this.idleScrollTile);
			for (int offset = -visibleHalf; offset <= visibleHalf; offset++) {
				int virtualIdx = baseIdx + offset;
				double cx = this.stageCx + (virtualIdx - this.idleScrollTile) * this.tileStep;
				int tx = (int) Math.round(cx - this.tileW * 0.5);
				if (tx + this.tileW < vx || tx > vx + vw) continue;
				RaceType race = IDLE_SHOWCASE.get(Math.floorMod(virtualIdx, count));
				boolean isCenterTile = (Math.abs(cx - this.stageCx) <= this.tileW * 0.52);
				renderReelTile(g, race, tx, tileY, false, isCenterTile);
			}
		}

		// Left & right vignette shadows inside viewport edges
		int fadeW = Math.min(28, vw / 6);
		int steps = 7;
		int sliceW = Math.max(1, fadeW / steps);
		for (int s = 0; s < steps; s++) {
			int alpha = (int) (210 * (1.0F - (float) s / steps));
			int col = (alpha << 24) | 0x060911;
			g.fill(vx + 2 + s * sliceW, vy + 2, vx + 2 + (s + 1) * sliceW, vy + vh - 2, col);
			g.fill(vx + vw - 2 - (s + 1) * sliceW, vy + 2, vx + vw - 2 - s * sliceW, vy + vh - 2, col);
		}

		// Reveal flash sweep across viewport
		if (this.revealFlash > 0.01F && this.wonRace.isSelectable()) {
			int flashA = Mth.clamp((int) (this.revealFlash * 140.0F), 0, 150);
			int flashRgb = this.config.rarityOf(this.wonRace).rgb();
			g.fill(vx + 2, vy + 2, vx + vw - 2, vy + vh - 2, (flashA << 24) | flashRgb);
		}

		g.disableScissor();

		// Central Gold Pointer Needle & Top/Bottom Triangles (drawn ON TOP of reel)
		int kickPx = Math.round(this.needleKick * 2.0F);
		int needleCol = (this.state == State.REVEALED && this.wonRace.isSelectable())
			? this.config.rarityOf(this.wonRace).color()
			: GOLD_BRIGHT;

		// Glowing center hairline
		g.fill(this.stageCx - 1, vy + 2, this.stageCx + 2, vy + vh - 2, (0x38 << 24) | (needleCol & 0x00FFFFFF));
		g.fill(this.stageCx, vy + 2, this.stageCx + 1, vy + vh - 2, (0xCC << 24) | (needleCol & 0x00FFFFFF));

		// Top downward pointer chevron
		drawDownTriangle(g, this.stageCx, vy - 1 + kickPx, 6, 0xFF0A0E17);
		drawDownTriangle(g, this.stageCx, vy - 1 + kickPx, 5, needleCol);

		// Bottom upward pointer chevron
		drawUpTriangle(g, this.stageCx, vy + vh + 1 - kickPx, 6, 0xFF0A0E17);
		drawUpTriangle(g, this.stageCx, vy + vh + 1 - kickPx, 5, needleCol);
	}

	private void renderReelTile(GuiGraphics g, RaceType race, int x, int y, boolean isWinner, boolean isCenter) {
		int w = this.tileW;
		int h = this.tileH;
		RaceRarity rarity = this.config.rarityOf(race);
		int rRgb = rarity.rgb();

		// Tile card surface tinted by rarity
		int bgTop = (0xE8 << 24) | (rarity.bannerBg() & 0x00FFFFFF);
		int bgBot = isWinner ? ((0xF4 << 24) | (race.bannerColor() & 0x00FFFFFF)) : 0xEE111725;
		g.fillGradient(x, y, x + w, y + h, bgTop, bgBot);

		// Rarity top accent strip (3px)
		g.fill(x + 1, y + 1, x + w - 1, y + 3, rarity.color());

		// Pulsing halo if landed winner
		if (isWinner) {
			float pulse = 0.72F + 0.28F * Mth.sin(this.animTime * 0.20F);
			int glowA = (int) (135 * pulse);
			g.fill(x - 2, y - 2, x + w + 2, y + h + 2, (glowA << 24) | rRgb);
			drawOutline(g, x - 1, y - 1, w + 2, h + 2, GOLD_BRIGHT);
		}
		int border = isWinner ? GOLD_BRIGHT : (isCenter ? rarity.highlightColor() : rarity.color());
		drawOutline(g, x, y, w, h, border);

		// Portrait square frame
		int pSz = this.tilePortraitSize;
		int px = x + (w - pSz) / 2;
		int py = y + 6;
		g.fill(px - 2, py - 2, px + pSz + 2, py + pSz + 2, PORTRAIT_FRAME_BG);
		drawOutline(g, px - 2, py - 2, pSz + 4, pSz + 4, isWinner ? GOLD_BRIGHT : rarity.color());

		// Reset shader color & draw portrait + text on top
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		RenderSystem.enableBlend();
		g.blit(race.portraitTexture(), px, py, 0.0F, 0.0F, pSz, pSz, pSz, pSz);

		// Tiny rarity symbol top-left corner inside tile
		g.drawString(this.font, rarity.symbol(), x + 3, y + 4, rarity.color(), true);

		// Clipped race name below portrait
		int nameY = py + pSz + 4;
		if (nameY + 8 <= y + h) {
			String clipped = clipText(race.displayName().getString(), w - 6);
			Component comp = isWinner
				? Component.literal(clipped).withStyle(ChatFormatting.BOLD)
				: Component.literal(clipped);
			g.drawCenteredString(this.font, comp, x + w / 2, nameY, isWinner ? 0xFFFFFFFF : rarity.highlightColor());
		}
	}

	private void renderInfoOrResultPanel(GuiGraphics g, RaceType pointerRace) {
		int x = this.infoX;
		int y = this.infoY;
		int w = this.infoW;
		int h = this.infoH;

		g.fill(x, y, x + w, y + h, 0xE60B101B);

		if (this.state == State.REVEALED && this.wonRace.isSelectable()) {
			renderRevealedDossier(g, this.wonRace, x, y, w, h);
		} else if (this.state == State.SPINNING && pointerRace != null && pointerRace.isSelectable()) {
			renderSpinningSpotlight(g, pointerRace, x, y, w, h);
		} else {
			renderReadyAltarPanel(g, pointerRace, x, y, w, h);
		}
	}

	private void renderReadyAltarPanel(GuiGraphics g, RaceType pointerRace, int x, int y, int w, int h) {
		drawOutline(g, x, y, w, h, 0xAA475569);
		drawOutline(g, x + 2, y + 2, w - 4, h - 4, 0x44253149);

		int cx = x + w / 2;
		int curY = y + 7;

		// Compact 4-tier rarity overview chips
		int chipGap = 4;
		int chipW = Math.min(72, (w - 16 - chipGap * 3) / 4);
		int totalChipW = chipW * 4 + chipGap * 3;
		int chipStartX = cx - totalChipW / 2;
		RaceRarity[] tiers = RaceRarity.values();
		for (int i = 0; i < tiers.length; i++) {
			RaceRarity tier = tiers[i];
			int tx = chipStartX + i * (chipW + chipGap);
			g.fill(tx, curY, tx + chipW, curY + 14, (0xDD << 24) | (tier.bannerBg() & 0x00FFFFFF));
			drawOutline(g, tx, curY, chipW, 14, tier.color());
			RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
			String label = tier.symbol() + " " + formatPercent(this.config.totalPercentForRarity(tier));
			g.drawCenteredString(this.font, label, tx + chipW / 2, curY + 3, tier.highlightColor());
		}
		curY += 20;

		// Explanation copy
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		Component body = Component.translatable("screen.chroniclekeeps.race_roulette.ready_info");
		List<FormattedCharSequence> wrapped = this.font.split(body, Math.max(80, w - 20));
		for (FormattedCharSequence line : wrapped) {
			if (curY + 9 > y + h - 22) break;
			g.drawCenteredString(this.font, line, cx, curY, BODY_TEXT_COLOR);
			curY += 10;
		}

		// Live mini-ticker showing the race drifting under the needle
		if (pointerRace != null && pointerRace.isSelectable() && curY + 18 <= y + h - 4) {
			RaceRarity r = this.config.rarityOf(pointerRace);
			int barY = y + h - 20;
			g.fill(x + 8, barY, x + w - 8, barY + 16, 0xCC121A2B);
			drawOutline(g, x + 8, barY, w - 16, 16, (0xBB << 24) | r.rgb());

			RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
			RenderSystem.enableBlend();
			g.blit(pointerRace.portraitTexture(), x + 12, barY + 2, 0.0F, 0.0F, 12, 12, 12, 12);

			Component ticker = Component.literal(r.symbol() + " ")
				.withStyle(r.chatFormatting())
				.append(pointerRace.styledDisplayName())
				.append(Component.literal(" — ").withStyle(ChatFormatting.DARK_GRAY))
				.append(pointerRace.epithet().copy().withStyle(ChatFormatting.GRAY));
			String clipped = clipText(ticker.getString(), Math.max(40, w - 38));
			if (this.font.width(ticker) <= w - 36) {
				g.drawString(this.font, ticker, x + 28, barY + 4, BODY_TEXT_COLOR, true);
			} else {
				g.drawString(this.font, clipped, x + 28, barY + 4, r.highlightColor(), true);
			}
		}
	}

	private void renderSpinningSpotlight(GuiGraphics g, RaceType pointerRace, int x, int y, int w, int h) {
		RaceRarity rarity = this.config.rarityOf(pointerRace);
		g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, (0x55 << 24) | (rarity.bannerBg() & 0x00FFFFFF), 0xE60B101B);
		drawOutline(g, x, y, w, h, rarity.color());

		int pSz = (h >= 72) ? 36 : 28;
		int px = x + 12;
		int py = y + (h - pSz) / 2;

		g.fill(px - 2, py - 2, px + pSz + 2, py + pSz + 2, PORTRAIT_FRAME_BG);
		drawOutline(g, px - 2, py - 2, pSz + 4, pSz + 4, rarity.color());

		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		RenderSystem.enableBlend();
		g.blit(pointerRace.portraitTexture(), px, py, 0.0F, 0.0F, pSz, pSz, pSz, pSz);

		int tx = px + pSz + 10;
		int maxW = Math.max(50, x + w - tx - 10);
		int ty = Math.max(y + 8, py);

		Component badge = rarity.badgeComponent()
			.append(Component.literal(" • " + formatPercent(this.config.percentOf(pointerRace))).withStyle(ChatFormatting.GRAY));
		g.drawString(this.font, badge, tx, ty, rarity.color(), true);

		Component name = pointerRace.boldDisplayName();
		g.drawString(this.font, clipText(name.getString(), maxW), tx, ty + 11, (0xFF << 24) | pointerRace.highlightColor(), true);

		if (ty + 23 <= y + h - 8) {
			g.drawString(this.font, clipText(pointerRace.epithet().getString(), maxW), tx, ty + 22, MUTED_TEXT_COLOR, true);
		}
	}

	private void renderRevealedDossier(GuiGraphics g, RaceType race, int x, int y, int w, int h) {
		RaceRarity rarity = this.config.rarityOf(race);
		int accentRgb = race.accentColor() & 0x00FFFFFF;
		int bannerRgb = race.bannerColor() & 0x00FFFFFF;

		int pSz = (h >= 108) ? 36 : 28;
		int headerBandH = pSz + 12;
		g.fillGradient(x + 1, y + 1, x + w - 1, y + headerBandH, (0xCC << 24) | bannerRgb, (0x18 << 24) | bannerRgb);
		g.fill(x + 1, y + 1, x + w - 1, y + 3, rarity.color());
		drawOutline(g, x, y, w, h, rarity.color());
		drawOutline(g, x + 2, y + 2, w - 4, h - 4, (0x66 << 24) | accentRgb);

		// Portrait frame on left of dossier header
		int px = x + 9;
		int py = y + 7;
		g.fill(px - 2, py - 2, px + pSz + 2, py + pSz + 2, PORTRAIT_FRAME_BG);
		drawOutline(g, px - 2, py - 2, pSz + 4, pSz + 4, GOLD_BRIGHT);

		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		RenderSystem.enableBlend();
		g.blit(race.portraitTexture(), px, py, 0.0F, 0.0F, pSz, pSz, pSz, pSz);

		// Right of portrait: Rarity + %, Bold Name, Epithet, HP/Scale pills
		int tx = px + pSz + 9;
		int rightLimit = x + w - 8;
		int maxTextW = Math.max(60, rightLimit - tx);

		Component rarityLine = rarity.badgeComponent()
			.append(Component.literal(" (" + formatPercent(this.config.percentOf(race)) + ")").withStyle(ChatFormatting.WHITE));
		g.drawString(this.font, rarityLine, tx, py, rarity.color(), true);

		Component nameComp = race.boldDisplayName();
		g.drawString(this.font, clipText(nameComp.getString(), maxTextW), tx, py + 11, (0xFF << 24) | race.highlightColor(), true);

		// HP & Scale pills (inline right on wide screens, or underneath name)
		String hpText = "\u2665 " + race.baseHp() + " HP";
		String scaleText = "\u2726 " + race.scaleLabel();
		int hpW = this.font.width(hpText) + 8;
		int scW = this.font.width(scaleText) + 8;

		int pillY = py + 22;
		g.fill(tx, pillY, tx + hpW, pillY + 11, 0xE036141C);
		drawOutline(g, tx, pillY, hpW, 11, 0xFFE05263);
		g.fill(tx + hpW + 4, pillY, tx + hpW + 4 + scW, pillY + 11, 0xE0142234);
		drawOutline(g, tx + hpW + 4, pillY, scW, 11, (0xEE << 24) | accentRgb);

		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		g.drawCenteredString(this.font, hpText, tx + hpW / 2, pillY + 2, 0xFFFFA3AE);
		g.drawCenteredString(this.font, scaleText, tx + hpW + 4 + scW / 2, pillY + 2, BODY_TEXT_COLOR);

		// Epithet to the right of pills if space allows
		int epX = tx + hpW + scW + 10;
		if (rightLimit - epX >= 52) {
			String ep = clipText(race.epithet().getString(), rightLimit - epX);
			g.drawString(this.font, Component.literal(ep).withStyle(ChatFormatting.ITALIC), epX, pillY + 2, MUTED_TEXT_COLOR, true);
		}

		// Divider under header
		int divY = y + headerBandH + 1;
		g.fill(x + 7, divY, x + w - 7, divY + 1, (0xAA << 24) | rarity.rgb());

		// Scissored scrollable RPG stats / passives / weaknesses body
		int bodyTop = divY + 4;
		int bodyBot = y + h - 5;
		int bodyLeft = x + 8;
		int bodyW = Math.max(60, w - 18);

		List<StyledLine> lines = buildRaceDetailLines(race, bodyW - 4);
		int contentH = 0;
		for (StyledLine line : lines) {
			contentH += line.height;
		}
		int visibleH = Math.max(16, bodyBot - bodyTop);
		this.dossierMaxScroll = Math.max(0.0F, contentH - visibleH + 2);
		this.dossierScroll = Mth.clamp(this.dossierScroll, 0.0F, this.dossierMaxScroll);

		g.enableScissor(x + 4, bodyTop, x + w - 4, bodyBot);
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		int drawY = bodyTop - Math.round(this.dossierScroll);
		for (StyledLine line : lines) {
			if (drawY + line.height >= bodyTop - 2 && drawY <= bodyBot + 2) {
				if (line.isHeader) {
					g.fill(bodyLeft - 1, drawY - 1, bodyLeft + bodyW - 2, drawY + 9, line.bgColor);
					g.drawString(this.font, line.seq, bodyLeft + 2, drawY, line.color, true);
				} else if (line.seq != FormattedCharSequence.EMPTY) {
					g.drawString(this.font, line.seq, bodyLeft + 2, drawY, line.color, true);
				}
			}
			drawY += line.height;
		}
		g.disableScissor();

		if (this.dossierMaxScroll > 1.0F) {
			int trackX = x + w - 6;
			int trackH = Math.max(12, bodyBot - bodyTop);
			g.fill(trackX, bodyTop, trackX + 2, bodyBot, 0x66404E6B);
			int thumbH = Math.max(14, (int) (trackH * ((float) visibleH / Math.max(1, contentH))));
			int thumbY = bodyTop + (int) ((trackH - thumbH) * (this.dossierScroll / this.dossierMaxScroll));
			g.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, rarity.color());
		}
	}

	private void renderActionButton(GuiGraphics g, boolean enabled, boolean hovered) {
		int x = this.btnX;
		int y = this.btnY;
		int w = this.btnW;
		int h = this.btnH;

		if (this.state == State.READY) {
			float pulse = 0.78F + 0.22F * Mth.sin(this.animTime * 0.14F);
			int glowA = Mth.clamp((int) ((72 + this.buttonHoverLerp * 62) * pulse), 40, 155);
			g.fill(x - 3, y - 3, x + w + 3, y + h + 3, (glowA << 24) | (GOLD_BRIGHT & 0x00FFFFFF));

			int bgTop = hovered ? 0xFF8C5B1A : 0xFF633D12;
			int bgBot = hovered ? 0xFF59340B : 0xFF3A2109;
			g.fillGradient(x, y, x + w, y + h, bgTop, bgBot);
			drawOutline(g, x, y, w, h, hovered ? 0xFFFFF4B8 : GOLD_BRIGHT);
			drawOutline(g, x + 2, y + 2, w - 4, h - 4, 0xCCEA9E28);
			drawDiamond(g, x + 6, y + h / 2, 2, GOLD_BRIGHT);
			drawDiamond(g, x + w - 7, y + h / 2, 2, GOLD_BRIGHT);

			RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
			Component label = Component.translatable("screen.chroniclekeeps.race_roulette.btn_spin")
				.withStyle(ChatFormatting.BOLD);
			g.drawCenteredString(this.font, label, x + w / 2, y + (h - 8) / 2, 0xFFFFF9DB);
		} else if (this.state == State.REVEALED && this.wonRace.isSelectable() && !this.claimSent) {
			RaceRarity rarity = this.config.rarityOf(this.wonRace);
			int accentRgb = rarity.rgb();
			float pulse = 0.78F + 0.22F * Mth.sin(this.animTime * 0.16F);
			int glowA = Mth.clamp((int) ((80 + this.buttonHoverLerp * 65) * pulse), 45, 165);
			g.fill(x - 3, y - 3, x + w + 3, y + h + 3, (glowA << 24) | accentRgb);

			int bgTop = hovered ? 0xFF236E45 : 0xFF174F32;
			int bgBot = hovered ? 0xFF15472C : 0xFF0E3220;
			g.fillGradient(x, y, x + w, y + h, bgTop, bgBot);
			g.fillGradient(x + 2, y + 2, x + w - 2, y + h / 2, (0x3A << 24) | accentRgb, 0x00000000);
			drawOutline(g, x, y, w, h, hovered ? 0xFFFFF4B8 : GOLD_BRIGHT);
			drawOutline(g, x + 2, y + 2, w - 4, h - 4, rarity.color());
			drawDiamond(g, x + 6, y + h / 2, 2, GOLD_BRIGHT);
			drawDiamond(g, x + w - 7, y + h / 2, 2, GOLD_BRIGHT);

			RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
			Component label = Component.translatable("screen.chroniclekeeps.race_roulette.btn_claim", this.wonRace.displayName())
				.withStyle(ChatFormatting.BOLD);
			String clipped = clipText(label.getString(), w - 20);
			if (this.font.width(label) <= w - 18) {
				g.drawCenteredString(this.font, label, x + w / 2, y + (h - 8) / 2, 0xFFFFFFFF);
			} else {
				g.drawCenteredString(this.font, Component.literal(clipped).withStyle(ChatFormatting.BOLD), x + w / 2, y + (h - 8) / 2, 0xFFFFFFFF);
			}
		} else {
			g.fillGradient(x, y, x + w, y + h, 0xE6182032, 0xEE101622);
			drawOutline(g, x, y, w, h, 0xBB64748B);
			RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
			int dots = ((int) (this.animTime / 6.0F)) % 4;
			String suffix = ".".repeat(dots);
			Component label = Component.translatable("screen.chroniclekeeps.race_roulette.btn_spinning")
				.append(Component.literal(suffix));
			g.drawCenteredString(this.font, label, x + w / 2, y + (h - 8) / 2, 0xFFFDE68A);
		}
	}

	private void renderSparkles(GuiGraphics g) {
		if (this.sparkles.isEmpty()) return;
		for (Sparkle s : this.sparkles) {
			float ratio = Mth.clamp(s.life / s.maxLife, 0.0F, 1.0F);
			int alpha = Mth.clamp((int) (ratio * 240.0F), 0, 255);
			int col = (alpha << 24) | s.rgb;
			int sx = Math.round(s.x);
			int sy = Math.round(s.y);
			g.fill(sx, sy, sx + s.size, sy + s.size, col);
		}
	}

	private void renderRaceInspectionTooltip(GuiGraphics g, RaceWeightConfig.Entry entry, int mouseX, int mouseY) {
		RaceType race = entry.race();
		RaceRarity rarity = entry.rarity();

		int tipW = Mth.clamp(this.rightW - 14, 172, 232);
		List<StyledLine> lines = buildRaceDetailLines(race, tipW - 16);
		int bodyH = 0;
		for (StyledLine l : lines) {
			bodyH += l.height;
		}
		int headerH = 34;
		int tipH = Math.min(this.height - 16, headerH + bodyH + 12);

		int tx = Math.min(this.width - tipW - 6, this.leftX + this.leftW + 6);
		int ty = Mth.clamp(mouseY - tipH / 3, 6, Math.max(6, this.height - tipH - 6));

		g.pose().pushPose();
		g.pose().translate(0.0F, 0.0F, 260.0F);

		// Shadow + tooltip background
		g.fill(tx + 3, ty + 4, tx + tipW + 3, ty + tipH + 4, 0x88000000);
		g.fill(tx, ty, tx + tipW, ty + tipH, 0xF50C111D);
		g.fillGradient(tx + 1, ty + 1, tx + tipW - 1, ty + headerH, (0xCC << 24) | (race.bannerColor() & 0x00FFFFFF), 0x00000000);
		drawOutline(g, tx, ty, tipW, tipH, rarity.color());

		// Portrait 22x22
		int px = tx + 7;
		int py = ty + 6;
		g.fill(px - 1, py - 1, px + 23, py + 23, PORTRAIT_FRAME_BG);
		drawOutline(g, px - 1, py - 1, 24, 24, rarity.color());

		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		RenderSystem.enableBlend();
		g.blit(race.portraitTexture(), px, py, 0.0F, 0.0F, 22, 22, 22, 22);

		int hx = px + 28;
		g.drawString(this.font, race.boldDisplayName(), hx, py, (0xFF << 24) | race.highlightColor(), true);
		Component tierInfo = rarity.badgeComponent()
			.append(Component.literal(" • " + entry.formattedPercent() + " • \u2665" + race.baseHp() + " • " + race.scaleLabel())
				.withStyle(ChatFormatting.GRAY));
		g.drawString(this.font, clipText(tierInfo.getString(), tipW - 40), hx, py + 11, rarity.color(), true);

		g.fill(tx + 6, ty + headerH, tx + tipW - 6, ty + headerH + 1, (0xAA << 24) | rarity.rgb());

		int drawY = ty + headerH + 4;
		int maxY = ty + tipH - 5;
		for (StyledLine line : lines) {
			if (drawY + line.height > maxY) break;
			if (line.isHeader) {
				g.fill(tx + 6, drawY - 1, tx + tipW - 6, drawY + 9, line.bgColor);
				g.drawString(this.font, line.seq, tx + 9, drawY, line.color, true);
			} else if (line.seq != FormattedCharSequence.EMPTY) {
				g.drawString(this.font, line.seq, tx + 9, drawY, line.color, true);
			}
			drawY += line.height;
		}

		g.pose().popPose();
	}

	private record StyledLine(FormattedCharSequence seq, int color, boolean isHeader, int bgColor, int height) {
	}

	private static final class Sparkle {
		float x, y, vx, vy, life;
		final float maxLife;
		final int rgb, size;

		Sparkle(float x, float y, float vx, float vy, float life, float maxLife, int rgb, int size) {
			this.x = x;
			this.y = y;
			this.vx = vx;
			this.vy = vy;
			this.life = life;
			this.maxLife = maxLife;
			this.rgb = rgb;
			this.size = size;
		}
	}

	private List<StyledLine> buildRaceDetailLines(RaceType race, int maxWidth) {
		List<StyledLine> out = new ArrayList<>();
		int lineH = 9;
		int safeW = Math.max(40, maxWidth);

		out.add(new StyledLine(
			Component.translatable("screen.chroniclekeeps.race_select.section_stats").withStyle(ChatFormatting.BOLD).getVisualOrderText(),
			HEADER_STATS_COLOR, true, 0x66123047, 11
		));
		for (FormattedCharSequence seq : this.font.split(race.statsSummary(), safeW)) {
			out.add(new StyledLine(seq, BODY_TEXT_COLOR, false, 0, lineH));
		}

		out.add(new StyledLine(FormattedCharSequence.EMPTY, 0, false, 0, 3));
		out.add(new StyledLine(
			Component.translatable("screen.chroniclekeeps.race_select.section_passives").withStyle(ChatFormatting.BOLD).getVisualOrderText(),
			HEADER_PASSIVES_COLOR, true, 0x660F3824, 11
		));
		for (String bullet : race.passivesSummary().getString().split("\\|")) {
			String trimmed = bullet.trim();
			if (trimmed.isEmpty()) continue;
			for (FormattedCharSequence seq : this.font.split(Component.literal("\u2022 " + trimmed), safeW)) {
				out.add(new StyledLine(seq, BODY_TEXT_COLOR, false, 0, lineH));
			}
		}

		out.add(new StyledLine(FormattedCharSequence.EMPTY, 0, false, 0, 3));
		out.add(new StyledLine(
			Component.translatable("screen.chroniclekeeps.race_select.section_weaknesses").withStyle(ChatFormatting.BOLD).getVisualOrderText(),
			HEADER_WEAKNESS_COLOR, true, 0x6645151E, 11
		));
		for (String bullet : race.weaknessesSummary().getString().split("\\|")) {
			String trimmed = bullet.trim();
			if (trimmed.isEmpty()) continue;
			for (FormattedCharSequence seq : this.font.split(Component.literal("\u2022 " + trimmed), safeW)) {
				out.add(new StyledLine(seq, BODY_TEXT_COLOR, false, 0, lineH));
			}
		}
		return out;
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			if (isPointInRect(mouseX, mouseY, this.btnX, this.btnY, this.btnW, this.btnH)) {
				triggerPrimaryAction();
				return true;
			}
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (isPointInRect(mouseX, mouseY, this.leftX, this.leftY, this.leftW, this.leftH) && this.leftMaxScroll > 0.0F) {
			this.leftScroll = Mth.clamp(this.leftScroll - (float) scrollY * 14.0F, 0.0F, this.leftMaxScroll);
			return true;
		}
		if (this.state == State.REVEALED
			&& isPointInRect(mouseX, mouseY, this.infoX, this.infoY, this.infoW, this.infoH)
			&& this.dossierMaxScroll > 0.0F) {
			this.dossierScroll = Mth.clamp(this.dossierScroll - (float) scrollY * 14.0F, 0.0F, this.dossierMaxScroll);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
			return true;
		}
		if (keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
			triggerPrimaryAction();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	private void triggerPrimaryAction() {
		if (this.state == State.READY) {
			this.state = State.WAITING_SERVER;
			playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.15F, 0.60F);
			RaceClientNetworking.sendRequestSpin();
		} else if (this.state == State.REVEALED && !this.claimSent && this.wonRace.isSelectable()) {
			this.claimSent = true;
			playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.18F, 0.78F);
			RaceClientNetworking.sendClaimSpunRace();
			this.onClose();
		}
	}

	private String clipText(String text, int maxWidth) {
		if (text == null || maxWidth <= 6) return "";
		if (this.font.width(text) <= maxWidth) return text;
		String ell = "..";
		int ellW = this.font.width(ell);
		return this.font.plainSubstrByWidth(text, Math.max(4, maxWidth - ellW)) + ell;
	}

	private static String formatPercent(double pct) {
		if (Math.abs(pct - Math.rint(pct)) < 0.005) {
			return String.format(java.util.Locale.ROOT, "%.1f%%", pct);
		}
		return String.format(java.util.Locale.ROOT, "%.2f%%", pct).replaceAll("0%$", "%");
	}

	private static void playSound(net.minecraft.sounds.SoundEvent event, float pitch, float volume) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
	}

	private static boolean isPointInRect(double px, double py, int x, int y, int w, int h) {
		return px >= x && px <= x + w && py >= y && py <= y + h;
	}

	private static void drawOutline(GuiGraphics g, int x, int y, int w, int h, int color) {
		g.fill(x, y, x + w, y + 1, color);
		g.fill(x, y + h - 1, x + w, y + h, color);
		g.fill(x, y, x + 1, y + h, color);
		g.fill(x + w - 1, y, x + w, y + h, color);
	}

	private static void drawDiamond(GuiGraphics g, int cx, int cy, int r, int color) {
		for (int dy = -r; dy <= r; dy++) {
			int span = r - Math.abs(dy);
			g.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, color);
		}
	}

	private static void drawDownTriangle(GuiGraphics g, int cx, int topY, int h, int color) {
		for (int row = 0; row < h; row++) {
			int half = h - 1 - row;
			g.fill(cx - half, topY + row, cx + half + 1, topY + row + 1, color);
		}
	}

	private static void drawUpTriangle(GuiGraphics g, int cx, int bottomY, int h, int color) {
		for (int row = 0; row < h; row++) {
			int half = h - 1 - row;
			g.fill(cx - half, bottomY - row - 1, cx + half + 1, bottomY - row, color);
		}
	}
}


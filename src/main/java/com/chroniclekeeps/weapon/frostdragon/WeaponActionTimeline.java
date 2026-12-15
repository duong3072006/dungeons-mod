package com.chroniclekeeps.weapon.frostdragon;

import com.chroniclekeeps.weapon.frostdragon.blade.FrostBladeStateS2CPacket;
import com.chroniclekeeps.weapon.frostdragon.greatsword.EclipseGreatswordStateS2CPacket;

/**
 * Unified Server-Authoritative Action Timeline ({@code Server <-> F5 HumanoidModel <-> F1 ItemInHandRenderer <-> FrostSlashArcRenderer})
 * for the Frost Dragon weapon suite ({@code frost_dragon_blade} &amp; {@code eclipse_frost_greatsword}).
 *
 * <ul>
 *   <li><b>Single Source of Truth:</b> Every action's total duration, anticipation window, exact {@code impactTick}
 *       (when Server deals damage/spawns skill entities and Client fires {@code SlashArcSpec}), and
 *       {@code Combo Follow-Through Hold} window are locked here.</li>
 *   <li><b>100% Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports.</li>
 * </ul>
 */
public final class WeaponActionTimeline {
	private WeaponActionTimeline() {}

	// =========================================================================
	// FROST DRAGON BLADE (Kiếm Đơn Cận Chiến — Katana Fluidity)
	// =========================================================================

	public static final int FB_COMBO_HOLD_TICKS    = 16; // 0.80s smooth follow-through hold between combo hits!
	public static final int FB_COMBO_RECOVER_TICKS = 6;  // 6t easeInOutCubic return to Idle when combo expires

	public static final ActionSpec FB_COMBO_1       = new ActionSpec( 8, 0, 2,  3,  2,  7,  8);
	public static final ActionSpec FB_COMBO_2       = new ActionSpec( 8, 0, 2,  3,  2,  7,  8);
	public static final ActionSpec FB_COMBO_3       = new ActionSpec( 9, 0, 2,  4,  2,  8,  9);
	public static final ActionSpec FB_COMBO_4       = new ActionSpec( 9, 0, 2,  4,  2,  8,  9);
	public static final ActionSpec FB_COMBO_5       = new ActionSpec(12, 0, 4,  6,  4, 10, 10);
	public static final ActionSpec FB_PARRY_COUNTER = new ActionSpec(10, 0, 2,  4,  2,  8,  8);

	/** Skill V (40t): 5 advancing cuts (Ticks 4, 10, 16, 22, hop 26, finisher 30) -> 34..40 Zero-Snap recover */
	public static final ActionSpec FB_SKILL_V       = new ActionSpec(40, 0, 2, 30,  1, 34, 34);
	public static final int FB_SKILL_V_HIT_1        = 4;
	public static final int FB_SKILL_V_HIT_2        = 10;
	public static final int FB_SKILL_V_HIT_3        = 16;
	public static final int FB_SKILL_V_HIT_4        = 22;
	public static final int FB_SKILL_V_HOP_TICK     = 26;
	public static final int FB_SKILL_V_HIT_5        = 30;

	// =========================================================================
	// ECLIPSE FROST GREATSWORD (Đại Kiếm 2 Tay — Heavy Katana Fluidity)
	// =========================================================================

	public static final int GS_COMBO_HOLD_TICKS    = 18; // 0.90s heavy follow-through hold between combo hits!
	public static final int GS_COMBO_RECOVER_TICKS = 6;  // 6t easeInOutCubic return to Idle when combo expires

	public static final ActionSpec GS_COMBO_1       = new ActionSpec(13, 0, 4,  6,  4, 11, 13);
	public static final ActionSpec GS_COMBO_2       = new ActionSpec(13, 0, 4,  6,  4, 11, 13);
	public static final ActionSpec GS_COMBO_3       = new ActionSpec(15, 0, 4,  8,  4, 13, 15);
	/** Combo 4 (19t): 0..5 crouch coil -> 5..11 dynamic bent-knee jump hoist -> 11..14 slam (Tick 13 + 3 spikes +1.8b ahead!) -> 15..19 recover */
	public static final ActionSpec GS_COMBO_4       = new ActionSpec(19, 0, 11, 13, 11, 15, 15);
	public static final ActionSpec GS_PARRY_COUNTER = new ActionSpec(13, 0, 3,  5,  3, 10, 10);

	/** Skill V (42t, locked 0..38t): 0..14 handheld overhead charge -> 14..20 vertical slam (Tick 18 4.5b 90° Arc, Tick 20 impact + 7 spikes!) -> 20..32 hold -> 32..42 recover */
	public static final ActionSpec GS_SKILL_V       = new ActionSpec(42, 0, 14, 20, 14, 22, 32);

	public static final int GS_COMBO_4_JUMP_TICK         = 5;
	public static final int GS_SKILL_V_LOCK_TICKS        = 38;
	public static final int GS_SKILL_V_CLEAVE_START_TICK = 14;
	public static final int GS_SKILL_V_ARC_TICK          = 18;

	public static ActionSpec forGreatsword(byte animId) {
		return switch (animId) {
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_1 -> GS_COMBO_1;
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_2 -> GS_COMBO_2;
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_3 -> GS_COMBO_3;
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_4 -> GS_COMBO_4;
			case EclipseGreatswordStateS2CPacket.ANIM_PARRY_COUNTER -> GS_PARRY_COUNTER;
			case EclipseGreatswordStateS2CPacket.ANIM_SKILL_V -> GS_SKILL_V;
			default -> GS_COMBO_1;
		};
	}

	public static ActionSpec forSingleBlade(byte animId) {
		return switch (animId) {
			case FrostBladeStateS2CPacket.ANIM_COMBO_1 -> FB_COMBO_1;
			case FrostBladeStateS2CPacket.ANIM_COMBO_2 -> FB_COMBO_2;
			case FrostBladeStateS2CPacket.ANIM_COMBO_3 -> FB_COMBO_3;
			case FrostBladeStateS2CPacket.ANIM_COMBO_4 -> FB_COMBO_4;
			case FrostBladeStateS2CPacket.ANIM_COMBO_5 -> FB_COMBO_5;
			case FrostBladeStateS2CPacket.ANIM_PARRY_COUNTER -> FB_PARRY_COUNTER;
			case FrostBladeStateS2CPacket.ANIM_SKILL_V -> FB_SKILL_V;
			default -> FB_COMBO_1;
		};
	}

	public record ActionSpec(
		int durationTicks,
		int windupStartTick,
		int windupEndTick,
		int impactTick,
		int trailStartTick,
		int trailEndTick,
		int recoveryStartTick
	) {}
}

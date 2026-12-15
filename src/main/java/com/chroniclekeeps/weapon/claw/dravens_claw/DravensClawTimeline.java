package com.chroniclekeeps.weapon.claw.dravens_claw;

/**
 * Unified Server-Authoritative Action Timeline ({@code Server <-> F5 HumanoidModel <-> F1 ItemInHandRenderer <-> Multi-Claw SlashArc})
 * for <b>Móng Vuốt Draven</b> ({@code chroniclekeeps:dravens_claw}).
 *
 * <p>100% Server-Safe (ZERO {@code net.minecraft.client.*} imports).</p>
 */
public final class DravensClawTimeline {
	private DravensClawTimeline() {}

	/** 0.85s smooth Follow-Through Hold between combo hits! */
	public static final int COMBO_HOLD_TICKS    = 17;
	/** 5t easeInOutCubic Zero-Snap return to Idle when combo expires. */
	public static final int COMBO_RECOVER_TICKS = 5;

	public static final int PERFECT_PARRY_TICKS = 6;
	public static final int PARRY_COUNTER_WIN   = 26;

	public static final int CD_SKILL_V = 360; // 18s

	// 5-Hit Melee Claw Combo (8t, 8t, 9t, 9t, 12t — exact active-slash impact ticks + smooth Follow-Through Hold)
	public static final ActionSpec COMBO_1       = new ActionSpec( 8, 0, 2, 3, 2, 6, 8);
	public static final ActionSpec COMBO_2       = new ActionSpec( 8, 0, 2, 3, 2, 6, 8);
	public static final ActionSpec COMBO_3       = new ActionSpec( 9, 0, 3, 4, 3, 7, 9);
	public static final ActionSpec COMBO_4       = new ActionSpec( 9, 0, 2, 4, 2, 7, 9);
	public static final ActionSpec COMBO_5       = new ActionSpec(12, 0, 4, 6, 4, 10, 10);
	public static final ActionSpec PARRY_COUNTER = new ActionSpec( 9, 0, 2, 3, 2, 7, 7);

	// Skill [V]: Cuồng Trảo Liên Kích (38t): 5 advancing cuts (Ticks 4, 9, 14, 20, 28) + Movement Lock 24..33 -> 33..38 recover
	public static final ActionSpec SKILL_V       = new ActionSpec(38, 0, 2, 28, 2, 33, 33);
	public static final int SKILL_V_HIT_1        = 4;
	public static final int SKILL_V_HIT_2        = 9;
	public static final int SKILL_V_SPIN_START   = 11;
	public static final int SKILL_V_HIT_3        = 14;
	public static final int SKILL_V_SPIN_END     = 17;
	public static final int SKILL_V_HIT_4        = 20;
	public static final int SKILL_V_LOCK_START   = 24;
	public static final int SKILL_V_HIT_5        = 28;
	public static final int SKILL_V_LOCK_END     = 33;

	public static ActionSpec forAnim(byte animId) {
		return switch (animId) {
			case DravensClawStateS2CPacket.ANIM_COMBO_1 -> COMBO_1;
			case DravensClawStateS2CPacket.ANIM_COMBO_2 -> COMBO_2;
			case DravensClawStateS2CPacket.ANIM_COMBO_3 -> COMBO_3;
			case DravensClawStateS2CPacket.ANIM_COMBO_4 -> COMBO_4;
			case DravensClawStateS2CPacket.ANIM_COMBO_5 -> COMBO_5;
			case DravensClawStateS2CPacket.ANIM_PARRY_COUNTER -> PARRY_COUNTER;
			case DravensClawStateS2CPacket.ANIM_SKILL_V -> SKILL_V;
			default -> COMBO_1;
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

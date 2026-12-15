package com.chroniclekeeps.weapon.frostdragon.blade;

import com.chroniclekeeps.weapon.frostdragon.WeaponActionTimeline;
import com.chroniclekeeps.weapon.frostdragon.WeaponSkillC2SPayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 100% Server-Authoritative Pure Melee Frost Swordsmanship State Machine for
 * <b>Băng Long Tinh Kiếm</b> ({@link FrostDragonBladeItem}) — zero flying projectiles or xianxia summons!
 *
 * <ul>
 *   <li><b>5-Hit Melee Combo (0.9s = 18t window):</b>
 *       <ol>
 *         <li>Diagonal R->L cut (8t, 100%)</li>
 *         <li>Rising L->R cut (8t, 105%)</li>
 *         <li>Horizontal 150° sweep (9t, 115%)</li>
 *         <li>Fast straight thrust 3.4b aligned to aim (9t, 120%)</li>
 *         <li>Spinning diagonal melee finisher (12t, 140% + Slowness II 1.5s)</li>
 *       </ol>
 *   </li>
 *   <li><b>Guard &amp; Perfect Parry (Right-Click):</b>
 *       Normal Guard reduces damage by 55% &amp; slices slow projectiles;
 *       first 6 ticks trigger Perfect Parry (100% negate, Slowness III 1.5s, unlocks instant Left-Click <i>Băng Nha Phản Kích</i> 145%).</li>
 *   <li><b>3 Pure Melee Sword Skills:</b>
 *       <ul>
 *         <li>{@code R} (CD 6s): <i>Lướt Đâm Băng Giá</i> — 6.5b I-Frame piercing thrust along aim (150% + Slowness II 2s).</li>
 *         <li>{@code G} (CD 9s): <i>Song Trảm Chữ Thập</i> — lightning 2-hit diagonal X-cut (3.8b, 95% x 2, breaks normal guard).</li>
 *         <li>{@code V} (CD 18s, 44t): <i>Liên Hoàn Kiếm Vũ</i> — 3b gap-close -> 5-hit melee sword dance (2 opening + 3 spinning + jumping diagonal finisher 185% + Slowness III 2.5s).</li>
 *       </ul>
 *   </li>
 * </ul>
 */
public final class FrostDragonBladeCombatManager {
	public static final int COMBO_WINDOW_TICKS  = WeaponActionTimeline.FB_COMBO_HOLD_TICKS; // 16t = 0.80s synced with Follow-Through Hold!
	public static final int HITSTOP_TICKS       = 2;
	public static final int PERFECT_PARRY_TICKS = 6;
	public static final int PARRY_COUNTER_WIN   = 26;

	public static final int CD_SKILL_V = 360; // 18s

	public static final int DUR_COMBO_1       = WeaponActionTimeline.FB_COMBO_1.durationTicks();       // 8t
	public static final int DUR_COMBO_2       = WeaponActionTimeline.FB_COMBO_2.durationTicks();       // 8t
	public static final int DUR_COMBO_3       = WeaponActionTimeline.FB_COMBO_3.durationTicks();       // 9t
	public static final int DUR_COMBO_4       = WeaponActionTimeline.FB_COMBO_4.durationTicks();       // 9t
	public static final int DUR_COMBO_5       = WeaponActionTimeline.FB_COMBO_5.durationTicks();       // 12t
	public static final int DUR_PARRY_COUNTER = WeaponActionTimeline.FB_PARRY_COUNTER.durationTicks(); // 10t
	public static final int DUR_SKILL_V       = WeaponActionTimeline.FB_SKILL_V.durationTicks();       // 40t

	private static final DustParticleOptions ICE_DUST =
		new DustParticleOptions(new Vector3f(0.54f, 0.84f, 1.0f), 1.0f);
	private static final DustParticleOptions ROYAL_DUST =
		new DustParticleOptions(new Vector3f(0.30f, 0.47f, 0.92f), 0.95f);

	private static final Map<UUID, CombatState> STATES = new HashMap<>();

	private FrostDragonBladeCombatManager() {}

	public static void registerEvents() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			Iterator<Map.Entry<UUID, CombatState>> it = STATES.entrySet().iterator();
			while (it.hasNext()) {
				Map.Entry<UUID, CombatState> entry = it.next();
				ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
				if (player == null) {
					it.remove();
					continue;
				}
				tickPlayerState(player, entry.getValue());
			}
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
			STATES.remove(handler.getPlayer().getUUID())
		);

		AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
			if (hand == InteractionHand.MAIN_HAND && isHoldingBlade(player)) {
				return InteractionResult.FAIL;
			}
			return InteractionResult.PASS;
		});
	}

	private static CombatState getState(Player player) {
		return STATES.computeIfAbsent(player.getUUID(), id -> new CombatState());
	}

	public static boolean isHoldingBlade(Player player) {
		return player != null && player.getMainHandItem().getItem() instanceof FrostDragonBladeItem;
	}

	public static boolean isActionLocked(Player player) {
		CombatState st = STATES.get(player.getUUID());
		if (st == null || st.activeAnim == FrostBladeStateS2CPacket.ANIM_NONE) {
			return false;
		}
		if (st.activeAnim == FrostBladeStateS2CPacket.ANIM_SKILL_V && st.animTick >= 36) {
			return false;
		}
		return true;
	}

	public static void onGuardStarted(Player player) {
		CombatState st = getState(player);
		st.guardActive = true;
		st.guardStartTick = player.tickCount;
	}

	public static void onGuardStopped(Player player) {
		CombatState st = STATES.get(player.getUUID());
		if (st != null) {
			st.guardActive = false;
		}
	}

	public static float handleIncomingDamage(Player player, DamageSource source, float amount) {
		if (player.level().isClientSide || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return -1.0f;
		}

		CombatState st = STATES.get(player.getUUID());
		if (!isHoldingBlade(player) || !player.isUsingItem() || player.getUsedItemHand() != InteractionHand.MAIN_HAND) {
			return -1.0f;
		}
		if (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING)) {
			return -1.0f;
		}

		if (st == null) st = getState(player);
		if (!st.guardActive) {
			st.guardActive = true;
			st.guardStartTick = player.tickCount;
		}

		Vec3 srcPos = source.getSourcePosition();
		if (srcPos != null) {
			Vec3 look = player.getLookAngle().multiply(1.0, 0.0, 1.0);
			Vec3 toSrc = srcPos.subtract(player.position()).multiply(1.0, 0.0, 1.0);
			if (look.lengthSqr() > 1.0E-4 && toSrc.lengthSqr() > 1.0E-4) {
				if (look.normalize().dot(toSrc.normalize()) < -0.35D) {
					return -1.0f;
				}
			}
		}

		int guardAge = player.tickCount - st.guardStartTick;
		ServerLevel sl = (ServerLevel) player.level();
		Entity direct = source.getDirectEntity();
		Entity root = source.getEntity();
		LivingEntity attacker = (direct instanceof LivingEntity le)
			? le : (root instanceof LivingEntity le2 ? le2 : null);

		if (guardAge <= PERFECT_PARRY_TICKS) {
			st.parryCounterTicks = PARRY_COUNTER_WIN;
			if (direct instanceof Projectile proj) {
				sl.sendParticles(ICE_DUST, proj.getX(), proj.getY(), proj.getZ(), 5, 0.22, 0.22, 0.22, 0.06);
				proj.discard();
			}
			sl.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.25f, 1.65f);
			sl.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.95f, 1.55f);
			sl.sendParticles(ICE_DUST, player.getX(), player.getY() + 1.15, player.getZ(), 8, 0.55, 0.45, 0.55, 0.08);

			if (attacker != null && attacker != player) {
				Vec3 push = attacker.position().subtract(player.position()).multiply(1.0, 0.0, 1.0);
				if (push.lengthSqr() < 1.0E-4) push = player.getLookAngle().multiply(1.0, 0.0, 1.0);
				push = push.normalize();
				attacker.push(push.x * 0.85D, 0.22D, push.z * 0.85D);
				attacker.hurtMarked = true;
				attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2)); // Slowness III 1.5s
			}

			if (player instanceof ServerPlayer sp) {
				FrostBladeStateS2CPacket.sendToTrackingAndSelf(
					sp, FrostBladeStateS2CPacket.ANIM_PARRY_FLASH, 8, HITSTOP_TICKS,
					st.parryCounterTicks, 1.8f, 5, st.cdV
				);
			}
			return 0.0f;
		}

		// Normal Guard: -55% dmg & slices slow incoming projectiles
		if (direct instanceof Projectile proj && proj.getDeltaMovement().lengthSqr() <= 5.5D) {
			sl.sendParticles(ICE_DUST, proj.getX(), proj.getY(), proj.getZ(), 5, 0.2, 0.2, 0.2, 0.05);
			proj.discard();
			sl.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85f, 1.55f);
			return 0.0f;
		}
		sl.playSound(null, player.getX(), player.getY(), player.getZ(),
			SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.85f, 1.15f);
		sl.sendParticles(ICE_DUST, player.getX(), player.getY() + 1.1, player.getZ(), 4, 0.3, 0.25, 0.3, 0.04);
		damageHeldBlade(player, 1);
		return amount * 0.45f;
	}

	public static void handleSkillRequest(ServerPlayer player, int skillIndex) {
		if (!player.isAlive() || player.isSpectator() || !isHoldingBlade(player)) {
			return;
		}
		CombatState st = getState(player);

		if (player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND) {
			player.stopUsingItem();
			st.guardActive = false;
		}

		switch (skillIndex) {
			case WeaponSkillC2SPayload.SKILL_LIGHT_COMBO -> tryStartLightOrCounter(player, st);
			case WeaponSkillC2SPayload.SKILL_3_V -> tryStartSkillV(player, st);
			default -> {}
		}
	}

	private static boolean canInterruptForSkill(CombatState st) {
		if (st.activeAnim == FrostBladeStateS2CPacket.ANIM_NONE) return true;
		if (st.activeAnim == FrostBladeStateS2CPacket.ANIM_PARRY_FLASH) return true;
		boolean inCombo = st.activeAnim >= FrostBladeStateS2CPacket.ANIM_COMBO_1
			&& st.activeAnim <= FrostBladeStateS2CPacket.ANIM_COMBO_5;
		return inCombo && st.animTick >= st.animDuration - 4;
	}

	private static void sendCooldownFeedback(ServerPlayer player, String skillKey, int cdTicks) {
		double secs = Math.ceil(cdTicks / 2.0) / 10.0;
		player.displayClientMessage(
			Component.translatable("message.chroniclekeeps.weapon_cooldown",
				Component.translatable(skillKey), String.format("%.1f", secs))
				.withStyle(ChatFormatting.AQUA),
			true
		);
	}

	private static void tryStartLightOrCounter(ServerPlayer player, CombatState st) {
		if (st.parryCounterTicks > 0 && (st.activeAnim == FrostBladeStateS2CPacket.ANIM_NONE || st.activeAnim == FrostBladeStateS2CPacket.ANIM_PARRY_FLASH)) {
			st.parryCounterTicks = 0;
			st.activeAnim = FrostBladeStateS2CPacket.ANIM_PARRY_COUNTER;
			st.animTick = 0;
			st.animDuration = DUR_PARRY_COUNTER;
			st.stepFlags = 0;
			st.queuedLightCombo = false;

			Vec3 fwd = horizontalLook(player);
			player.setDeltaMovement(fwd.x * 0.60, Math.max(player.getDeltaMovement().y, 0.08), fwd.z * 0.60);
			player.hurtMarked = true;

			player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 1.38f);

			FrostBladeStateS2CPacket.sendToTrackingAndSelf(
				player, FrostBladeStateS2CPacket.ANIM_PARRY_COUNTER, DUR_PARRY_COUNTER,
				0, 0, 1.4f, 5, st.cdV
			);
			return;
		}

		if (st.activeAnim != FrostBladeStateS2CPacket.ANIM_NONE) {
			boolean inCombo = st.activeAnim >= FrostBladeStateS2CPacket.ANIM_COMBO_1
				&& st.activeAnim <= FrostBladeStateS2CPacket.ANIM_COMBO_4;
			if (inCombo && st.animTick >= st.animDuration - 4) {
				st.queuedLightCombo = true;
			}
			return;
		}

		int step = (st.comboWindowTicks > 0 && st.nextComboStep >= 1 && st.nextComboStep <= 5)
			? st.nextComboStep : 1;
		beginComboStep(player, st, step);
	}

	private static void beginComboStep(ServerPlayer player, CombatState st, int step) {
		byte animId;
		int dur;
		switch (step) {
			case 2 -> { animId = FrostBladeStateS2CPacket.ANIM_COMBO_2; dur = DUR_COMBO_2; }
			case 3 -> { animId = FrostBladeStateS2CPacket.ANIM_COMBO_3; dur = DUR_COMBO_3; }
			case 4 -> { animId = FrostBladeStateS2CPacket.ANIM_COMBO_4; dur = DUR_COMBO_4; }
			case 5 -> { animId = FrostBladeStateS2CPacket.ANIM_COMBO_5; dur = DUR_COMBO_5; }
			default -> { animId = FrostBladeStateS2CPacket.ANIM_COMBO_1; dur = DUR_COMBO_1; step = 1; }
		}

		st.activeAnim = animId;
		st.animTick = 0;
		st.animDuration = dur;
		st.stepFlags = 0;
		st.queuedLightCombo = false;
		st.nextComboStep = (step >= 5) ? 1 : (step + 1);
		st.comboWindowTicks = dur + COMBO_WINDOW_TICKS;

		float pitch = 1.06f + (step - 1) * 0.09f;
		player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
			SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.85f, pitch);

		FrostBladeStateS2CPacket.sendToTrackingAndSelf(
			player, animId, dur, 0, st.parryCounterTicks, 0.0f, 0, st.cdV
		);
	}

	/**
	 * Ultimate (V, CD 18s, 40t) — <i>Liên Hoàn Kiếm Vũ</i>:
	 * advancing melee sword-dance combo (5 rapid cuts + jumping diagonal 185% finisher!).
	 */
	private static void tryStartSkillV(ServerPlayer player, CombatState st) {
		if (st.cdV > 0) {
			sendCooldownFeedback(player, "tooltip.chroniclekeeps.frost_dragon_blade.skill_v_name", st.cdV);
			return;
		}
		if (!canInterruptForSkill(st)) return;

		st.activeAnim = FrostBladeStateS2CPacket.ANIM_SKILL_V;
		st.animTick = 0;
		st.animDuration = DUR_SKILL_V;
		st.stepFlags = 0;
		st.queuedLightCombo = false;
		st.cdV = player.getAbilities().instabuild ? 40 : CD_SKILL_V;

		ServerLevel sl = player.serverLevel();
		// Beat 1 advancing gap-closer: 1.5b collision-safe melee dash!
		Vec3 startPos = player.position();
		Vec3 dashDir = horizontalLook(player);
		Vec3 dest = safeDashTarget(sl, player, startPos, dashDir, 1.5D);
		player.teleportTo(sl, dest.x, dest.y, dest.z, player.getYRot(), player.getXRot());
		player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 36, 1, false, false));

		sl.playSound(null, dest.x, dest.y, dest.z,
			SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.15f, 1.25f);
		sl.sendParticles(ICE_DUST, dest.x, dest.y + 1.0, dest.z, 3, 0.35, 0.35, 0.35, 0.03);

		FrostBladeStateS2CPacket.sendToTrackingAndSelf(
			player, FrostBladeStateS2CPacket.ANIM_SKILL_V, DUR_SKILL_V,
			0, 0, 1.2f, 6, st.cdV
		);
	}

	private static void tickPlayerState(ServerPlayer player, CombatState st) {
		boolean cdChanged = false;
		if (st.cdV > 0) { st.cdV--; cdChanged = true; }
		if (st.parryCounterTicks > 0) st.parryCounterTicks--;
		if (st.comboWindowTicks > 0) {
			st.comboWindowTicks--;
			if (st.comboWindowTicks == 0) st.nextComboStep = 1;
		}

		if (cdChanged && st.activeAnim == FrostBladeStateS2CPacket.ANIM_NONE && (player.tickCount % 10 == 0 || st.cdV == 0)) {
			FrostBladeStateS2CPacket.sendToTrackingAndSelf(
				player, FrostBladeStateS2CPacket.ANIM_COOLDOWNS_ONLY, 0, 0, st.parryCounterTicks,
				0.0f, 0, st.cdV
			);
		}

		if (st.activeAnim == FrostBladeStateS2CPacket.ANIM_NONE) return;

		if (!player.isAlive() || !isHoldingBlade(player)) {
			st.activeAnim = FrostBladeStateS2CPacket.ANIM_NONE;
			st.animTick = 0;
			st.queuedLightCombo = false;
			FrostBladeStateS2CPacket.sendToTrackingAndSelf(
				player, FrostBladeStateS2CPacket.ANIM_NONE, 0, 0, 0, 0.0f, 0, st.cdV
			);
			return;
		}

		if (st.hitstopTicks > 0) {
			st.hitstopTicks--;
			return;
		}

		st.animTick++;
		ServerLevel sl = player.serverLevel();
		double baseDmg = resolveBaseDamage(player);

		switch (st.activeAnim) {
			case FrostBladeStateS2CPacket.ANIM_COMBO_1 -> {
				if (st.animTick == WeaponActionTimeline.FB_COMBO_1.impactTick() && markFlag(st, 1)) {
					performArcSlash(sl, player, st, 3.5D, 120.0D, (float) (baseDmg * 1.00D), 0.10D, 0, 0, false, false, 0.7f, 3);
				}
			}
			case FrostBladeStateS2CPacket.ANIM_COMBO_2 -> {
				if (st.animTick == WeaponActionTimeline.FB_COMBO_2.impactTick() && markFlag(st, 1)) {
					performArcSlash(sl, player, st, 3.5D, 125.0D, (float) (baseDmg * 1.05D), 0.30D, 0, 0, false, false, 0.8f, 3);
				}
			}
			case FrostBladeStateS2CPacket.ANIM_COMBO_3 -> {
				if (st.animTick == WeaponActionTimeline.FB_COMBO_3.impactTick() && markFlag(st, 1)) {
					performArcSlash(sl, player, st, 3.9D, 150.0D, (float) (baseDmg * 1.15D), 0.14D, 0, 0, false, false, 1.1f, 4);
				}
			}
			case FrostBladeStateS2CPacket.ANIM_COMBO_4 -> {
				if (st.animTick == WeaponActionTimeline.FB_COMBO_4.impactTick() && markFlag(st, 1)) {
					performStraightThrust(sl, player, st, 3.4D, (float) (baseDmg * 1.20D));
				}
			}
			case FrostBladeStateS2CPacket.ANIM_COMBO_5 -> {
				if (st.animTick == WeaponActionTimeline.FB_COMBO_5.impactTick() && markFlag(st, 1)) {
					performArcSlash(sl, player, st, 4.0D, 155.0D, (float) (baseDmg * 1.40D), 0.32D, 30, 1, false, false, 1.6f, 5);
				}
			}
			case FrostBladeStateS2CPacket.ANIM_PARRY_COUNTER -> {
				if (st.animTick == WeaponActionTimeline.FB_PARRY_COUNTER.impactTick() && markFlag(st, 1)) {
					performArcSlash(sl, player, st, 4.1D, 150.0D, (float) (baseDmg * 1.45D), 0.30D, 40, 2, true, true, 2.0f, 6);
				}
			}
			case FrostBladeStateS2CPacket.ANIM_SKILL_V -> {
				// Liên Hoàn Kiếm Vũ (40t): 5 advancing melee beats (0.8..1.5b steps) synced 1:1 with Crescent Slash Arcs!
				//   Beat 1 (Tick 4):  1.5b dash + horizontal cut R->L (0°)
				//   Beat 2 (Tick 10): 0.9b step + rising cut LL->UR (+35°)
				//   Beat 3 (Tick 16): 0.9b step + 360° spinning sweep (-8°, 220° arc)
				//   Beat 4 (Tick 22): 0.9b step + fierce diagonal cut UR->LL (-45°)
				//   Beat 5 (Tick 26 hop vy +0.28, Tick 30): vertical earth finisher (90° + 6 compact 3D ice shards!)
				if (st.animTick == WeaponActionTimeline.FB_SKILL_V_HIT_1 && markFlag(st, 1)) {
					playDanceSlashSound(sl, player, 1.18f);
					performArcSlash(sl, player, st, 4.0D, 155.0D, (float) (baseDmg * 0.78D), 0.12D, 25, 0, false, true, 1.0f, 3);
				} else if (st.animTick == 7 && markFlag(st, 128)) {
					advanceSafeStep(sl, player, 0.90D);
				} else if (st.animTick == WeaponActionTimeline.FB_SKILL_V_HIT_2 && markFlag(st, 2)) {
					playDanceSlashSound(sl, player, 1.28f);
					performArcSlash(sl, player, st, 4.0D, 155.0D, (float) (baseDmg * 0.82D), 0.22D, 25, 1, false, true, 1.1f, 3);
				} else if (st.animTick == 13 && markFlag(st, 256)) {
					advanceSafeStep(sl, player, 0.90D);
				} else if (st.animTick == WeaponActionTimeline.FB_SKILL_V_HIT_3 && markFlag(st, 4)) {
					playDanceSlashSound(sl, player, 1.40f);
					performArcSlash(sl, player, st, 4.3D, 220.0D, (float) (baseDmg * 0.90D), 0.16D, 30, 1, false, true, 1.3f, 4);
				} else if (st.animTick == 19 && markFlag(st, 512)) {
					advanceSafeStep(sl, player, 0.90D);
				} else if (st.animTick == WeaponActionTimeline.FB_SKILL_V_HIT_4 && markFlag(st, 8)) {
					playDanceSlashSound(sl, player, 1.52f);
					performArcSlash(sl, player, st, 4.1D, 160.0D, (float) (baseDmg * 0.95D), 0.22D, 35, 1, false, true, 1.4f, 4);
				} else if (st.animTick == WeaponActionTimeline.FB_SKILL_V_HOP_TICK && markFlag(st, 32)) {
					Vec3 f = horizontalLook(player);
					player.setDeltaMovement(f.x * 0.34, 0.28D, f.z * 0.34);
					player.hurtMarked = true;
				} else if (st.animTick == WeaponActionTimeline.FB_SKILL_V_HIT_5 && markFlag(st, 64)) {
					sl.playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.15f, 1.25f);
					sl.playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.05f, 1.38f);
					sl.playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.15f, 1.32f);
					performArcSlash(sl, player, st, 4.5D, 175.0D, (float) (baseDmg * 1.85D), 0.48D, 50, 2, true, true, 2.2f, 6);
					damageHeldBlade(player, 3);
				}
			}
			default -> {}
		}

		if (st.animTick >= st.animDuration) {
			boolean triggerBuffered = st.queuedLightCombo
				&& st.activeAnim >= FrostBladeStateS2CPacket.ANIM_COMBO_1
				&& st.activeAnim <= FrostBladeStateS2CPacket.ANIM_COMBO_4;
			st.activeAnim = FrostBladeStateS2CPacket.ANIM_NONE;
			st.animTick = 0;
			st.queuedLightCombo = false;
			if (triggerBuffered) {
				beginComboStep(player, st, st.nextComboStep);
			}
		}
	}

	private static boolean markFlag(CombatState st, int bit) {
		if ((st.stepFlags & bit) != 0) return false;
		st.stepFlags |= bit;
		return true;
	}

	private static void stepForward(ServerPlayer player, double speed) {
		Vec3 f = horizontalLook(player);
		player.setDeltaMovement(f.x * speed, player.getDeltaMovement().y, f.z * speed);
		player.hurtMarked = true;
	}

	private static void advanceSafeStep(ServerLevel sl, ServerPlayer player, double dist) {
		Vec3 f = horizontalLook(player);
		Vec3 dest = safeDashTarget(sl, player, player.position(), f, dist);
		player.teleportTo(sl, dest.x, dest.y, dest.z, player.getYRot(), player.getXRot());
		player.setDeltaMovement(f.x * 0.24, player.getDeltaMovement().y, f.z * 0.24);
		player.hurtMarked = true;
	}

	private static void playDanceSlashSound(ServerLevel sl, ServerPlayer player, float pitch) {
		sl.playSound(null, player.getX(), player.getY(), player.getZ(),
			SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.95f, pitch);
		sl.playSound(null, player.getX(), player.getY(), player.getZ(),
			SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.55f, pitch + 0.15f);
	}

	private static void performArcSlash(
		ServerLevel sl,
		ServerPlayer player,
		CombatState st,
		double reach,
		double arcDegrees,
		float damage,
		double upwardVy,
		int slowTicks,
		int slowAmp,
		boolean breakGuard,
		boolean resetInvuln,
		float shakeIntensity,
		int shakeDuration
	) {
		Vec3 origin = player.position();
		Vec3 fwd = horizontalLook(player);
		double minCos = Math.cos(Math.toRadians(arcDegrees * 0.5D));

		AABB box = player.getBoundingBox().inflate(reach, 1.6D, reach);
		List<LivingEntity> candidates = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			e != player && e.isAlive() && !e.isSpectator() && !player.isAlliedTo(e)
		);

		int hits = 0;
		for (LivingEntity target : candidates) {
			Vec3 toTarget = target.position().subtract(origin);
			Vec3 horiz = new Vec3(toTarget.x, 0.0, toTarget.z);
			double dist = horiz.length();
			if (dist > reach + target.getBbWidth() * 0.5D) continue;
			if (dist > 0.35D && fwd.dot(horiz.scale(1.0 / dist)) < minCos) continue;

			if (breakGuard) {
				breakNormalGuard(target);
			}
			if (resetInvuln) {
				target.invulnerableTime = 0;
			}
			if (target.hurt(sl.damageSources().playerAttack(player), damage)) {
				hits++;
				Vec3 kb = dist > 0.05D ? horiz.scale(1.0 / dist) : fwd;
				target.setDeltaMovement(
					target.getDeltaMovement().x * 0.4 + kb.x * 0.34,
					Math.max(target.getDeltaMovement().y, upwardVy),
					target.getDeltaMovement().z * 0.4 + kb.z * 0.34
				);
				target.hurtMarked = true;
				if (slowTicks > 0) {
					target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, slowTicks, slowAmp));
				}
				sl.sendParticles(ICE_DUST, target.getX(), target.getY() + target.getBbHeight() * 0.55,
					target.getZ(), 4, 0.25, 0.25, 0.25, 0.05);
			}
		}

		// Crescent Slash Arc VFX is fired 1:1 on Client by FrostSlashArcRenderer!

		if (hits > 0) {
			st.hitstopTicks = (shakeIntensity >= 2.0f) ? HITSTOP_TICKS : 1;
			damageHeldBlade(player, 1);
			sl.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.55f, 1.55f);
			FrostBladeStateS2CPacket.sendToTrackingAndSelf(
				player, FrostBladeStateS2CPacket.ANIM_HITSTOP_ONLY, 0, st.hitstopTicks,
				st.parryCounterTicks, shakeIntensity, shakeDuration, st.cdV
			);
		}
	}

	private static void performStraightThrust(ServerLevel sl, ServerPlayer player, CombatState st, double reach, float damage) {
		Vec3 origin = player.position();
		Vec3 fwd = horizontalLook(player);
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);

		AABB box = player.getBoundingBox().inflate(reach, 1.4D, reach);
		int hits = 0;
		for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			e != player && e.isAlive() && !e.isSpectator() && !player.isAlliedTo(e))) {
			Vec3 rel = target.position().subtract(origin);
			double along = rel.x * fwd.x + rel.z * fwd.z;
			double across = Math.abs(rel.x * right.x + rel.z * right.z);
			if (along < 0.0 || along > reach + target.getBbWidth() * 0.5 || across > 1.10D) continue;
			if (target.hurt(sl.damageSources().playerAttack(player), damage)) {
				hits++;
				target.push(fwd.x * 0.35, 0.10, fwd.z * 0.35);
				target.hurtMarked = true;
				sl.sendParticles(ICE_DUST, target.getX(), target.getY() + target.getBbHeight() * 0.5,
					target.getZ(), 3, 0.2, 0.2, 0.2, 0.04);
			}
		}

		if (hits > 0) {
			st.hitstopTicks = 1;
			damageHeldBlade(player, 1);
			sl.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.85f, 1.45f);
		}
	}

	private static void breakNormalGuard(LivingEntity target) {
		if (target instanceof Player p) {
			p.getCooldowns().addCooldown(Items.SHIELD, 40);
			if (p.isBlocking()) {
				p.stopUsingItem();
				p.level().broadcastEntityEvent(p, (byte) 30);
			}
		} else if (target.isBlocking()) {
			target.stopUsingItem();
		}
	}

	private static Vec3 safeDashTarget(ServerLevel sl, ServerPlayer player, Vec3 startPos, Vec3 dashDir, double maxDist) {
		Vec3 dest = startPos;
		int steps = Math.max(2, (int) Math.round(maxDist / 0.5D));
		for (int i = 1; i <= steps; i++) {
			Vec3 probe = startPos.add(dashDir.scale(i * 0.5D));
			AABB probeBox = player.getBoundingBox().move(probe.x - startPos.x, probe.y - startPos.y, probe.z - startPos.z);
			if (sl.noCollision(player, probeBox)) {
				dest = probe;
			} else {
				AABB stepBox = probeBox.move(0.0, 1.05, 0.0);
				if (sl.noCollision(player, stepBox)) {
					dest = probe.add(0.0, 1.02, 0.0);
				} else {
					break;
				}
			}
		}
		return dest;
	}

	private static double resolveBaseDamage(Player player) {
		double attr = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
		return Math.max(FrostDragonBladeItem.BASE_BLADE_DAMAGE, attr);
	}

	private static void damageHeldBlade(Player player, int amount) {
		if (player.getAbilities().instabuild) return;
		ItemStack stack = player.getMainHandItem();
		if (stack.isDamageableItem()) {
			stack.hurtAndBreak(amount, player, EquipmentSlot.MAINHAND);
		}
	}

	private static Vec3 horizontalLook(Player player) {
		float rad = player.getYRot() * Mth.DEG_TO_RAD;
		return new Vec3(-Mth.sin(rad), 0.0, Mth.cos(rad)).normalize();
	}

	private static final class CombatState {
		byte activeAnim = FrostBladeStateS2CPacket.ANIM_NONE;
		int animTick = 0;
		int animDuration = 0;
		int hitstopTicks = 0;
		int stepFlags = 0;
		boolean queuedLightCombo = false;

		int nextComboStep = 1;
		int comboWindowTicks = 0;

		boolean guardActive = false;
		int guardStartTick = 0;
		int parryCounterTicks = 0;

		int cdV = 0;
	}
}

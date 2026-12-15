package com.chroniclekeeps.weapon.frostdragon.greatsword;

import com.chroniclekeeps.weapon.frostdragon.WeaponActionTimeline;
import com.chroniclekeeps.weapon.frostdragon.WeaponSkillC2SPayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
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
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 100% Server-Authoritative Two-Handed Greatsword Combat State Machine for {@link EclipseFrostGreatswordItem}.
 *
 * <ul>
 *   <li><b>4-Hit Armor-Breaking Heavy Combo</b> (1.2s = 24t chain window, 2t Hitstop on hit):
 *       <ol>
 *         <li><i>Hắc Băng Hoành Phá</i> (14t, 180° right->left sweep, 135%)</li>
 *         <li><i>Nghịch Long Thượng Kích</i> (14t, rising under-left->over-right slash, 140% + launch)</li>
 *         <li><i>Toàn Phong Trọng Trảm</i> (16t, 360° spinning 220° sweep, 155% + shield break)</li>
 *         <li><i>Liệt Địa Băng Trụ</i> (19t, hop + overhead slam, 180% AoE + 3 {@link EclipseIceSpikeEntity} along 6b)</li>
 *       </ol>
 *   </li>
 *   <li><b>Guard &amp; Heavy Deflect:</b> Right-click hold reduces incoming damage by 75%;
 *       first 6 ticks trigger Perfect Parry (100% immunity, heavy knockback, 3.0s shield break).</li>
 *   <li><b>Active Ultimate ({@code V}):</b>
 *       {@code V} (26s CD, 42t, Movement Locked 0..38t) crushing handheld vertical cleave (4.5b 90° crescent)
 *       + 7 colossal 45%-armor-piercing {@link EclipseIceSpikeEntity} along 16b.</li>
 * </ul>
 *
 * <p>ZERO {@code net.minecraft.client.*} imports, ZERO block breaking, ZERO fire, ZERO 2D floor circles.
 */
public final class EclipseGreatswordCombatManager {
	public static final int COMBO_WINDOW_TICKS  = WeaponActionTimeline.GS_COMBO_HOLD_TICKS; // 18t = 0.90s synced with Follow-Through Hold!
	public static final int HITSTOP_TICKS       = 2;   // Crisp 2-tick heavy impact freeze
	public static final int HITSTOP_ULT_TICKS   = 2;   // Crisp 2-tick Ultimate slam freeze (syncs 1:1 with Giant blade!)
	public static final int PERFECT_PARRY_TICKS = 6;   // First 6 ticks of Right-Click Guard
	public static final int PARRY_SHIELD_BREAK  = 60;  // 3.0s shield break
	public static final int PARRY_COUNTER_WIN   = 28;  // 1.4s window for Hắc Long Phản Trảm (150%)

	public static final int CD_SKILL_V = 520; // 26s

	public static final int DUR_COMBO_1       = WeaponActionTimeline.GS_COMBO_1.durationTicks();       // 13t
	public static final int DUR_COMBO_2       = WeaponActionTimeline.GS_COMBO_2.durationTicks();       // 13t
	public static final int DUR_COMBO_3       = WeaponActionTimeline.GS_COMBO_3.durationTicks();       // 15t
	public static final int DUR_COMBO_4       = WeaponActionTimeline.GS_COMBO_4.durationTicks();       // 19t
	public static final int DUR_PARRY_COUNTER = WeaponActionTimeline.GS_PARRY_COUNTER.durationTicks(); // 13t
	public static final int DUR_SKILL_V       = WeaponActionTimeline.GS_SKILL_V.durationTicks();       // 42t

	private static final DustParticleOptions FROST_DUST =
		new DustParticleOptions(new Vector3f(0.52f, 0.84f, 1.0f), 1.1f);
	private static final DustParticleOptions CRIMSON_DUST =
		new DustParticleOptions(new Vector3f(0.45f, 0.08f, 0.16f), 1.05f);

	private static final Map<UUID, CombatState> STATES = new HashMap<>();

	private EclipseGreatswordCombatManager() {}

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

		// Suppress vanilla instant attack hit when wielding the heavy two-handed greatsword
		// so our Server-authoritative 4-Hit Heavy Combo owns all damage & windups cleanly.
		AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
			if (hand == InteractionHand.MAIN_HAND && isHoldingGreatsword(player)) {
				return InteractionResult.FAIL;
			}
			return InteractionResult.PASS;
		});
	}

	private static CombatState getState(Player player) {
		return STATES.computeIfAbsent(player.getUUID(), id -> new CombatState());
	}

	public static boolean isHoldingGreatsword(Player player) {
		return player != null && player.getMainHandItem().getItem() instanceof EclipseFrostGreatswordItem;
	}

	public static boolean isActionLocked(Player player) {
		CombatState st = STATES.get(player.getUUID());
		if (st == null || st.activeAnim == EclipseGreatswordStateS2CPacket.ANIM_NONE) {
			return false;
		}
		// Allow slight early movement/guard exit during Ultimate recovery tail (after tick 38)
		if (st.activeAnim == EclipseGreatswordStateS2CPacket.ANIM_SKILL_V && st.animTick >= 37) {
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

	/**
	 * Intercepts incoming damage on Server when a player is holding Right-Click Guard with
	 * {@link EclipseFrostGreatswordItem}.
	 *
	 * @return {@code -1.0f} if not guarding / bypasses block; {@code 0.0f} on Perfect Parry;
	 *         otherwise {@code amount * 0.25f} (75% damage reduction).
	 */
	public static float handleIncomingDamage(Player player, DamageSource source, float amount) {
		if (player.level().isClientSide || !isHoldingGreatsword(player)) {
			return -1.0f;
		}
		if (!player.isUsingItem() || player.getUsedItemHand() != InteractionHand.MAIN_HAND) {
			return -1.0f;
		}
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
			|| source.is(DamageTypeTags.IS_FALL)
			|| source.is(DamageTypeTags.IS_DROWNING)) {
			return -1.0f;
		}

		CombatState st = getState(player);
		if (!st.guardActive) {
			st.guardActive = true;
			st.guardStartTick = player.tickCount;
		}

		// Directional check: allow wide 240° frontal-lateral guard arc
		Vec3 sourcePos = source.getSourcePosition();
		if (sourcePos != null) {
			Vec3 look = player.getLookAngle().multiply(1.0, 0.0, 1.0);
			Vec3 toSrc = sourcePos.subtract(player.position()).multiply(1.0, 0.0, 1.0);
			if (look.lengthSqr() > 1.0E-4 && toSrc.lengthSqr() > 1.0E-4) {
				double dot = look.normalize().dot(toSrc.normalize());
				if (dot < -0.45D) {
					return -1.0f; // Attacked directly from behind
				}
			}
		}

		int guardAge = player.tickCount - st.guardStartTick;
		ServerLevel sl = (ServerLevel) player.level();
		Entity directAttacker = source.getDirectEntity();
		Entity trueAttacker = source.getEntity();
		LivingEntity livingAttacker = (directAttacker instanceof LivingEntity le)
			? le
			: (trueAttacker instanceof LivingEntity le2 ? le2 : null);

		if (guardAge <= PERFECT_PARRY_TICKS) {
			// PERFECT PARRY: 100% negate, shatter slow projectiles, violent knockback, 3.0s shield break, unlock Hắc Long Phản Trảm!
			st.parryCounterTicks = PARRY_COUNTER_WIN;
			if (directAttacker instanceof Projectile proj) {
				sl.sendParticles(FROST_DUST, proj.getX(), proj.getY(), proj.getZ(), 5, 0.22, 0.22, 0.22, 0.06);
				proj.discard();
			}
			sl.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.85f, 1.65f);
			sl.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.9f, 1.55f);
			sl.sendParticles(FROST_DUST, player.getX(), player.getY() + 1.2, player.getZ(), 8, 0.55, 0.45, 0.55, 0.08);
			sl.sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + 1.2, player.getZ(), 6, 0.45, 0.35, 0.45, 0.2);

			if (livingAttacker != null && livingAttacker != player) {
				Vec3 push = livingAttacker.position().subtract(player.position()).multiply(1.0, 0.0, 1.0);
				if (push.lengthSqr() < 1.0E-4) {
					push = player.getLookAngle().multiply(1.0, 0.0, 1.0);
				}
				push = push.normalize();
				livingAttacker.push(push.x * 1.35D, 0.36D, push.z * 1.35D);
				livingAttacker.hurtMarked = true;
				applyShieldBreak(livingAttacker, PARRY_SHIELD_BREAK);
				livingAttacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2));
			}

			if (player instanceof ServerPlayer sp) {
				EclipseGreatswordStateS2CPacket.sendToTrackingAndSelf(
					sp,
					EclipseGreatswordStateS2CPacket.ANIM_PARRY_FLASH,
					10,
					HITSTOP_TICKS,
					st.parryCounterTicks,
					2.2f,
					6,
					st.cdV
				);
			}
			return 0.0f;
		}

		// NORMAL HEAVY GUARD: -75% incoming damage + slices down slow incoming projectiles!
		if (directAttacker instanceof Projectile proj && proj.getDeltaMovement().lengthSqr() <= 5.5D) {
			sl.sendParticles(FROST_DUST, proj.getX(), proj.getY(), proj.getZ(), 5, 0.2, 0.2, 0.2, 0.05);
			proj.discard();
			sl.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.95f, 1.15f);
			return 0.0f;
		}
		sl.playSound(null, player.getX(), player.getY(), player.getZ(),
			SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.9f, 0.78f);
		sl.sendParticles(FROST_DUST, player.getX(), player.getY() + 1.15, player.getZ(), 5, 0.35, 0.3, 0.35, 0.04);
		ItemStack held = player.getMainHandItem();
		if (held.isDamageableItem() && !player.getAbilities().instabuild) {
			held.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
		}
		return amount * 0.25f;
	}

	/**
	 * Disables shields on players for {@code disableTicks} (e.g., 60t = 3.0s) and cancels blocking on mobs.
	 */
	public static void applyShieldBreak(LivingEntity target, int disableTicks) {
		if (target instanceof Player p) {
			p.getCooldowns().addCooldown(Items.SHIELD, disableTicks);
			if (p.isBlocking()) {
				p.stopUsingItem();
				p.level().broadcastEntityEvent(p, (byte) 30);
			}
			// Also cancel Eclipse Greatsword guard if PvP
			CombatState targetSt = STATES.get(p.getUUID());
			if (targetSt != null && targetSt.guardActive) {
				targetSt.guardActive = false;
				p.stopUsingItem();
			}
		} else if (target.isBlocking()) {
			target.stopUsingItem();
		}
	}

	public static void handleSkillRequest(ServerPlayer player, int skillIndex) {
		if (!player.isAlive() || player.isSpectator() || !isHoldingGreatsword(player)) {
			return;
		}
		CombatState st = getState(player);

		// Cancel guard cleanly if player initiates a swing/skill
		if (player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND) {
			player.stopUsingItem();
			st.guardActive = false;
		}

		switch (skillIndex) {
			case WeaponSkillC2SPayload.SKILL_LIGHT_COMBO -> tryStartLightCombo(player, st);
			case WeaponSkillC2SPayload.SKILL_3_V -> tryStartSkillV(player, st);
			default -> {}
		}
	}

	private static boolean canInterruptForSkill(CombatState st) {
		if (st.activeAnim == EclipseGreatswordStateS2CPacket.ANIM_NONE) return true;
		if (st.activeAnim == EclipseGreatswordStateS2CPacket.ANIM_PARRY_FLASH) return true;
		boolean inCombo = st.activeAnim >= EclipseGreatswordStateS2CPacket.ANIM_COMBO_1
			&& st.activeAnim <= EclipseGreatswordStateS2CPacket.ANIM_COMBO_4;
		return inCombo && st.animTick >= st.animDuration - 5;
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

	private static void tryStartLightCombo(ServerPlayer player, CombatState st) {
		// Instant Hắc Long Phản Trảm (150% counter riposte + shield break) when triggered within Parry window!
		if (st.parryCounterTicks > 0 && (st.activeAnim == EclipseGreatswordStateS2CPacket.ANIM_NONE || st.activeAnim == EclipseGreatswordStateS2CPacket.ANIM_PARRY_FLASH)) {
			st.parryCounterTicks = 0;
			st.activeAnim = EclipseGreatswordStateS2CPacket.ANIM_PARRY_COUNTER;
			st.animTick = 0;
			st.animDuration = DUR_PARRY_COUNTER;
			st.impactTriggered = false;
			st.queuedLightCombo = false;
			st.lockedYaw = player.getYRot();

			Vec3 fwd = horizontalLook(player);
			player.setDeltaMovement(fwd.x * 0.58, Math.max(player.getDeltaMovement().y, 0.10), fwd.z * 0.58);
			player.hurtMarked = true;

			player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.15f, 0.65f);

			EclipseGreatswordStateS2CPacket.sendToTrackingAndSelf(
				player, EclipseGreatswordStateS2CPacket.ANIM_PARRY_COUNTER, DUR_PARRY_COUNTER,
				0, 0, 1.8f, 6, st.cdV
			);
			return;
		}

		if (st.activeAnim != EclipseGreatswordStateS2CPacket.ANIM_NONE) {
			// Buffer next combo click smoothly if pressed near the end of an active combo swing
			boolean inCombo = st.activeAnim >= EclipseGreatswordStateS2CPacket.ANIM_COMBO_1
				&& st.activeAnim <= EclipseGreatswordStateS2CPacket.ANIM_COMBO_3;
			if (inCombo && st.animTick >= st.animDuration - 5) {
				st.queuedLightCombo = true;
			}
			return;
		}

		int step = (st.comboWindowTicks > 0 && st.nextComboStep >= 1 && st.nextComboStep <= 4)
			? st.nextComboStep
			: 1;
		beginComboStep(player, st, step);
	}

	private static void beginComboStep(ServerPlayer player, CombatState st, int step) {
		byte animId;
		int dur;
		switch (step) {
			case 2 -> { animId = EclipseGreatswordStateS2CPacket.ANIM_COMBO_2; dur = DUR_COMBO_2; }
			case 3 -> { animId = EclipseGreatswordStateS2CPacket.ANIM_COMBO_3; dur = DUR_COMBO_3; }
			case 4 -> { animId = EclipseGreatswordStateS2CPacket.ANIM_COMBO_4; dur = DUR_COMBO_4; }
			default -> { animId = EclipseGreatswordStateS2CPacket.ANIM_COMBO_1; dur = DUR_COMBO_1; step = 1; }
		}

		st.activeAnim = animId;
		st.animTick = 0;
		st.animDuration = dur;
		st.impactTriggered = false;
		st.queuedLightCombo = false;
		st.lockedYaw = player.getYRot();
		st.nextComboStep = (step >= 4) ? 1 : (step + 1);
		st.comboWindowTicks = dur + COMBO_WINDOW_TICKS;

		// Crisp heavy whoosh audio on swing windup
		float pitch = 0.72f + (step - 1) * 0.08f;
		player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
			SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.9f, pitch);

		EclipseGreatswordStateS2CPacket.sendToTrackingAndSelf(
			player, animId, dur, 0, st.parryCounterTicks, 0.0f, 0, st.cdV
		);
	}

	private static void tryStartSkillV(ServerPlayer player, CombatState st) {
		if (st.cdV > 0) {
			sendCooldownFeedback(player, "tooltip.chroniclekeeps.eclipse_frost_greatsword.skill_v_name", st.cdV);
			return;
		}
		if (!canInterruptForSkill(st)) {
			return;
		}
		st.activeAnim = EclipseGreatswordStateS2CPacket.ANIM_SKILL_V;
		st.animTick = 0;
		st.animDuration = DUR_SKILL_V;
		st.movementLockedTicks = WeaponActionTimeline.GS_SKILL_V_LOCK_TICKS; // Locked Ticks 0..38
		st.impactTriggered = false;
		st.ultLeapTriggered = false;
		st.queuedLightCombo = false;
		st.lockedYaw = player.getYRot();
		st.cdV = player.getAbilities().instabuild ? 40 : CD_SKILL_V;

		applyServerMovementLock(player);

		ServerLevel sl = player.serverLevel();
		player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 40, 1, false, false));

		sl.playSound(null, player.getX(), player.getY(), player.getZ(),
			SoundEvents.WARDEN_ROAR, SoundSource.PLAYERS, 0.48f, 1.15f);
		sl.playSound(null, player.getX(), player.getY(), player.getZ(),
			SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.15f, 0.72f);

		EclipseGreatswordStateS2CPacket.sendToTrackingAndSelf(
			player, EclipseGreatswordStateS2CPacket.ANIM_SKILL_V, DUR_SKILL_V, 0, 0, 1.2f, 8, st.cdV, true
		);
	}

	private static void applyServerMovementLock(ServerPlayer player) {
		player.setSprinting(false);
		Vec3 vel = player.getDeltaMovement();
		player.setDeltaMovement(0.0D, Math.min(vel.y, 0.0D), 0.0D);
		player.hurtMarked = true;
	}

	private static void tickPlayerState(ServerPlayer player, CombatState st) {
		boolean cdChanged = false;
		if (st.cdV > 0) { st.cdV--; cdChanged = true; }
		if (st.parryCounterTicks > 0) st.parryCounterTicks--;
		if (st.comboWindowTicks > 0) {
			st.comboWindowTicks--;
			if (st.comboWindowTicks == 0) {
				st.nextComboStep = 1;
			}
		}

		// Sync cooldown HUD softly once per 10 ticks if idle & cooling down
		if (cdChanged && st.activeAnim == EclipseGreatswordStateS2CPacket.ANIM_NONE && (player.tickCount % 10 == 0 || st.cdV == 0)) {
			EclipseGreatswordStateS2CPacket.sendToTrackingAndSelf(
				player, EclipseGreatswordStateS2CPacket.ANIM_COOLDOWNS_ONLY, 0, 0, st.parryCounterTicks, 0.0f, 0, st.cdV
			);
		}

		if (st.activeAnim == EclipseGreatswordStateS2CPacket.ANIM_NONE) {
			return;
		}

		// Abort cleanly if player swapped away from the greatsword or died
		if (!player.isAlive() || !isHoldingGreatsword(player)) {
			st.activeAnim = EclipseGreatswordStateS2CPacket.ANIM_NONE;
			st.animTick = 0;
			st.movementLockedTicks = 0;
			st.queuedLightCombo = false;
			EclipseGreatswordStateS2CPacket.sendToTrackingAndSelf(
				player, EclipseGreatswordStateS2CPacket.ANIM_NONE, 0, 0, 0, 0.0f, 0, st.cdV, false
			);
			return;
		}

		// Server-authoritative Movement Lock for Skill [V] (0..38t) — stays locked through Hitstop too!
		if (st.movementLockedTicks > 0) {
			applyServerMovementLock(player);
			if (st.hitstopTicks <= 0) {
				st.movementLockedTicks--;
				if (st.movementLockedTicks == 0) {
					EclipseGreatswordStateS2CPacket.sendToTrackingAndSelf(
						player, EclipseGreatswordStateS2CPacket.ANIM_COOLDOWNS_ONLY, 0, 0, st.parryCounterTicks, 0.0f, 0, st.cdV, false
					);
				}
			}
		}

		// Hitstop pause freezes animation progression for crisp heavy impact feel
		if (st.hitstopTicks > 0) {
			st.hitstopTicks--;
			return;
		}

		st.animTick++;
		ServerLevel sl = player.serverLevel();
		double baseDmg = resolveBaseDamage(player);

		switch (st.activeAnim) {
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_1 -> {
				if (st.animTick == WeaponActionTimeline.GS_COMBO_1.impactTick() && !st.impactTriggered) {
					st.impactTriggered = true;
					performArcSweep(sl, player, st, 4.4D, 180.0D, (float) (baseDmg * 1.35D), 0.14D, false, 1.3f, 5);
				}
			}
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_2 -> {
				if (st.animTick == WeaponActionTimeline.GS_COMBO_2.impactTick() && !st.impactTriggered) {
					st.impactTriggered = true;
					performArcSweep(sl, player, st, 4.4D, 155.0D, (float) (baseDmg * 1.40D), 0.52D, false, 1.5f, 5);
				}
			}
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_3 -> {
				if (st.animTick == WeaponActionTimeline.GS_COMBO_3.impactTick() && !st.impactTriggered) {
					st.impactTriggered = true;
					performArcSweep(sl, player, st, 4.8D, 220.0D, (float) (baseDmg * 1.55D), 0.26D, true, 2.0f, 6);
				}
			}
			case EclipseGreatswordStateS2CPacket.ANIM_COMBO_4 -> {
				// 0..5t crouch coil -> Tick 5 bent-knee vault hop -> Tick 13 exact ground slam + 3 spikes (+1.8b ahead!)
				if (st.animTick == WeaponActionTimeline.GS_COMBO_4_JUMP_TICK) {
					Vec3 f = horizontalLook(player);
					player.setDeltaMovement(player.getDeltaMovement().x * 0.35 + f.x * 0.42, 0.34D, player.getDeltaMovement().z * 0.35 + f.z * 0.42);
					player.hurtMarked = true;
				}
				if (st.animTick == WeaponActionTimeline.GS_COMBO_4.impactTick() && !st.impactTriggered) {
					st.impactTriggered = true;
					executeCombo4Slam(sl, player, st, baseDmg);
				}
			}
			case EclipseGreatswordStateS2CPacket.ANIM_PARRY_COUNTER -> {
				if (st.animTick == WeaponActionTimeline.GS_PARRY_COUNTER.impactTick() && !st.impactTriggered) {
					st.impactTriggered = true;
					performArcSweep(sl, player, st, 4.9D, 195.0D, (float) (baseDmg * 1.50D), 0.42D, true, 2.5f, 7);
				}
			}
			case EclipseGreatswordStateS2CPacket.ANIM_SKILL_V -> {
				// 0..14t handheld overhead charge sparkles (<= 5 particles/tick) -> Tick 14 vertical cleave -> Tick 20 slam + 7 spikes!
				if (st.animTick <= WeaponActionTimeline.GS_SKILL_V_CLEAVE_START_TICK && st.animTick % 2 == 0) {
					Vec3 bladeChargePos = player.position().add(0.0, 2.55, 0.0);
					sl.sendParticles(FROST_DUST, bladeChargePos.x, bladeChargePos.y, bladeChargePos.z, 3, 0.25, 0.35, 0.25, 0.04);
					sl.sendParticles(CRIMSON_DUST, bladeChargePos.x, bladeChargePos.y, bladeChargePos.z, 2, 0.22, 0.30, 0.22, 0.03);
				}
				if (st.animTick == WeaponActionTimeline.GS_SKILL_V_CLEAVE_START_TICK && !st.ultLeapTriggered) {
					st.ultLeapTriggered = true;
					sl.playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.3f, 0.48f);
				}
				if (st.animTick == WeaponActionTimeline.GS_SKILL_V.impactTick() && !st.impactTriggered) {
					st.impactTriggered = true;
					executeUltimateCleave(sl, player, st, baseDmg);
				}
			}
			default -> {}
		}

		if (st.animTick >= st.animDuration) {
			boolean triggerBuffered = st.queuedLightCombo
				&& st.activeAnim >= EclipseGreatswordStateS2CPacket.ANIM_COMBO_1
				&& st.activeAnim <= EclipseGreatswordStateS2CPacket.ANIM_COMBO_3;
			st.activeAnim = EclipseGreatswordStateS2CPacket.ANIM_NONE;
			st.animTick = 0;
			st.movementLockedTicks = 0;
			st.queuedLightCombo = false;
			if (triggerBuffered) {
				beginComboStep(player, st, st.nextComboStep);
			}
		}
	}

	private static void performArcSweep(
		ServerLevel sl,
		ServerPlayer player,
		CombatState st,
		double reach,
		double arcDegrees,
		float damage,
		double upwardVy,
		boolean breakShield,
		float shakeIntensity,
		int shakeDuration
	) {
		Vec3 origin = player.position();
		Vec3 fwd = horizontalLook(player);
		double minCos = Math.cos(Math.toRadians(arcDegrees * 0.5D));

		AABB box = player.getBoundingBox().inflate(reach, 1.8D, reach);
		List<LivingEntity> candidates = sl.getEntitiesOfClass(LivingEntity.class, box, e ->
			e != player && e.isAlive() && !e.isSpectator() && !player.isAlliedTo(e)
		);

		int hits = 0;
		for (LivingEntity target : candidates) {
			Vec3 toTarget = target.position().subtract(origin);
			Vec3 horiz = new Vec3(toTarget.x, 0.0, toTarget.z);
			double dist = horiz.length();
			if (dist > reach + target.getBbWidth() * 0.5D) {
				continue;
			}
			if (dist > 0.35D) {
				double dot = fwd.dot(horiz.scale(1.0 / dist));
				if (dot < minCos) {
					continue;
				}
			}
			if (breakShield) {
				applyShieldBreak(target, PARRY_SHIELD_BREAK);
			}
			if (target.hurt(sl.damageSources().playerAttack(player), damage)) {
				hits++;
				Vec3 kb = dist > 0.05D ? horiz.scale(1.0 / dist) : fwd;
				target.setDeltaMovement(
					target.getDeltaMovement().x * 0.35 + kb.x * 0.52,
					Math.max(target.getDeltaMovement().y, upwardVy),
					target.getDeltaMovement().z * 0.35 + kb.z * 0.52
				);
				target.hurtMarked = true;
				target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0));

				sl.sendParticles(FROST_DUST, target.getX(), target.getY() + target.getBbHeight() * 0.55,
					target.getZ(), 4, 0.28, 0.28, 0.28, 0.05);
				sl.sendParticles(CRIMSON_DUST, target.getX(), target.getY() + target.getBbHeight() * 0.45,
					target.getZ(), 3, 0.25, 0.2, 0.25, 0.04);
			}
		}

		// Crescent Slash Arc VFX is fired 1:1 on Client by FrostSlashArcRenderer!

		if (hits > 0) {
			st.hitstopTicks = HITSTOP_TICKS;
			damageHeldGreatsword(player, 1);
			sl.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 0.78f);
			sl.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.65f, 1.45f);
			EclipseGreatswordStateS2CPacket.sendToTrackingAndSelf(
				player,
				EclipseGreatswordStateS2CPacket.ANIM_HITSTOP_ONLY,
				0, HITSTOP_TICKS, st.parryCounterTicks, shakeIntensity, shakeDuration,
				st.cdV
			);
		}
	}

	private static void executeCombo4Slam(ServerLevel sl, ServerPlayer player, CombatState st, double baseDmg) {
		Vec3 fwd = horizontalLook(player);
		float yaw = player.getYRot();
		Vec3 slamCenter = player.position().add(fwd.scale(2.4D));

		// Layered heavy impact audio (ZERO block breaking, ZERO fire!)
		sl.playSound(null, slamCenter.x, slamCenter.y, slamCenter.z,
			SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.PLAYERS, 0.78f, 0.78f);
		sl.playSound(null, slamCenter.x, slamCenter.y, slamCenter.z,
			SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.95f, 0.92f);

		// Heavy 180% AoE cleave slam
		AABB slamBox = new AABB(
			slamCenter.x - 3.1, slamCenter.y - 1.0, slamCenter.z - 3.1,
			slamCenter.x + 3.1, slamCenter.y + 2.6, slamCenter.z + 3.1
		);
		int hits = 0;
		for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, slamBox, e ->
			e != player && e.isAlive() && !e.isSpectator() && !player.isAlliedTo(e))) {
			applyShieldBreak(target, PARRY_SHIELD_BREAK);
			if (target.hurt(sl.damageSources().playerAttack(player), (float) (baseDmg * 1.80D))) {
				hits++;
				target.push(fwd.x * 0.45, 0.55, fwd.z * 0.45);
				target.hurtMarked = true;
			}
		}

		// Erupt 3 organically varied EclipseIceSpikeEntity starting strictly +1.8b ahead (NEVER under feet!)
		float spikeDmg = (float) (baseDmg * 1.15D);
		float[] c4Scales = {0.85f, 1.12f, 0.96f};
		for (int i = 0; i < 3; i++) {
			double dist = 1.8D + i * 2.0D;
			double sx = player.getX() + fwd.x * dist;
			double sz = player.getZ() + fwd.z * dist;
			float spin = sl.random.nextFloat() * 360.0f;
			float tilt = 9.0f + sl.random.nextFloat() * 11.0f;
			EclipseIceSpikeEntity.spawnSnapped(
				sl, player, sx, sz, player.getY(), yaw, spin, tilt,
				spikeDmg, c4Scales[i], i * 2, 0.56D,
				false, 0.0, 0.0, 0.0f
			);
		}

		damageHeldGreatsword(player, 2);
		if (hits > 0) {
			st.hitstopTicks = HITSTOP_TICKS;
		}
		EclipseGreatswordStateS2CPacket.sendToTrackingAndSelf(
			player,
			EclipseGreatswordStateS2CPacket.ANIM_HITSTOP_ONLY,
			0, hits > 0 ? HITSTOP_TICKS : 0, st.parryCounterTicks, 2.8f, 8,
			st.cdV
		);
	}

	private static void executeUltimateCleave(ServerLevel sl, ServerPlayer player, CombatState st, double baseDmg) {
		float yaw = st.lockedYaw;
		Vec3 fwd = horizontalFromYaw(yaw);
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);

		// Thunderous layered audio (ZERO block breaking, ZERO fire, ZERO vertical lightning bolt beams!)
		sl.playSound(null, player.getX(), player.getY(), player.getZ(),
			SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.PLAYERS, 1.15f, 0.58f);
		sl.playSound(null, player.getX(), player.getY(), player.getZ(),
			SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.65f, 0.78f);
		sl.playSound(null, player.getX(), player.getY(), player.getZ(),
			SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.10f, 0.82f);

		// Immediate colossal cleave hitbox (7.0b forward, 4.0b wide) ignoring 45% armor!
		Vec3 cleaveMid = player.position().add(fwd.scale(4.0D));
		AABB cleaveBox = new AABB(
			cleaveMid.x - 4.2, cleaveMid.y - 1.5, cleaveMid.z - 4.2,
			cleaveMid.x + 4.2, cleaveMid.y + 4.2, cleaveMid.z + 4.2
		);
		float cleaveDmg = (float) (baseDmg * 2.80D);
		for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, cleaveBox, e ->
			e != player && e.isAlive() && !e.isSpectator() && !player.isAlliedTo(e))) {
			Vec3 rel = target.position().subtract(player.position());
			double along = rel.x * fwd.x + rel.z * fwd.z;
			double across = Math.abs(rel.x * right.x + rel.z * right.z);
			if (along < -0.8D || along > 8.2D || across > 2.6D) {
				continue;
			}
			applyShieldBreak(target, 100);
			float phys = cleaveDmg * 0.55f;
			float pierce = cleaveDmg * 0.45f;
			target.hurt(sl.damageSources().playerAttack(player), phys);
			if (target.isAlive()) {
				int savedInvuln = target.invulnerableTime;
				target.invulnerableTime = 0;
				target.hurt(sl.damageSources().indirectMagic(player, player), pierce);
				target.invulnerableTime = Math.max(target.invulnerableTime, savedInvuln);
			}
			target.setDeltaMovement(fwd.x * 0.65, 0.78D, fwd.z * 0.65);
			target.hurtMarked = true;
			target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 2));
		}

		// Cascading seismic chain of 7 organically varied EclipseIceSpikeEntity along 16 blocks (45% armor pierce):
		// Bell-curve scale 0.75x -> 1.45x peak -> 0.90x end, random 0-360° cluster spin, varied +8°..+22° forward tilt!
		float spikeDmg = (float) (baseDmg * 2.35D);
		float[] ultScales = {0.75f, 1.05f, 1.32f, 1.45f, 1.36f, 1.12f, 0.90f};
		for (int i = 0; i < ultScales.length; i++) {
			double dist = 2.4D + i * 2.28D; // 2.4 .. 16.1 blocks (~16b seismic line)
			double jitter = (sl.random.nextDouble() - 0.5D) * 0.50D;
			double sx = player.getX() + fwd.x * dist + right.x * jitter;
			double sz = player.getZ() + fwd.z * dist + right.z * jitter;
			float spin = sl.random.nextFloat() * 360.0f;
			float tilt = 8.0f + sl.random.nextFloat() * 14.0f; // +8°..+22° forward seismic lean
			EclipseIceSpikeEntity.spawnSnapped(
				sl, player, sx, sz, player.getY(), yaw, spin, tilt,
				spikeDmg, ultScales[i], i * 2, 0.82D,
				false, 0.0, 0.0, 0.45f
			);
		}

		st.hitstopTicks = HITSTOP_ULT_TICKS;
		damageHeldGreatsword(player, 5);
		EclipseGreatswordStateS2CPacket.sendToTrackingAndSelf(
			player,
			EclipseGreatswordStateS2CPacket.ANIM_HITSTOP_ONLY,
			0, HITSTOP_ULT_TICKS, 0, 2.4f, 8,
			st.cdV, st.movementLockedTicks > 0
		);
	}

	private static double resolveBaseDamage(Player player) {
		double attr = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
		return Math.max(EclipseFrostGreatswordItem.BASE_GREATSWORD_DAMAGE, attr);
	}

	private static void damageHeldGreatsword(ServerPlayer player, int amount) {
		if (player.getAbilities().instabuild) {
			return;
		}
		ItemStack stack = player.getMainHandItem();
		if (stack.isDamageableItem()) {
			stack.hurtAndBreak(amount, player, EquipmentSlot.MAINHAND);
		}
	}

	private static Vec3 horizontalLook(Player player) {
		return horizontalFromYaw(player.getYRot());
	}

	private static Vec3 horizontalRight(Player player) {
		Vec3 fwd = horizontalFromYaw(player.getYRot());
		return new Vec3(-fwd.z, 0.0, fwd.x);
	}

	private static Vec3 horizontalFromYaw(float yawDeg) {
		float rad = yawDeg * Mth.DEG_TO_RAD;
		return new Vec3(-Mth.sin(rad), 0.0, Mth.cos(rad)).normalize();
	}

	private static final class CombatState {
		byte activeAnim = EclipseGreatswordStateS2CPacket.ANIM_NONE;
		int animTick = 0;
		int animDuration = 0;
		int hitstopTicks = 0;
		int movementLockedTicks = 0;
		boolean impactTriggered = false;
		boolean ultLeapTriggered = false;
		boolean queuedLightCombo = false;
		float lockedYaw = 0.0f;

		int nextComboStep = 1;
		int comboWindowTicks = 0;

		boolean guardActive = false;
		int guardStartTick = 0;
		int parryCounterTicks = 0;

		int cdV = 0;
	}
}

package com.chroniclekeeps.weapon.claw.dravens_claw;

import com.chroniclekeeps.weapon.frostdragon.WeaponSkillC2SPayload;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 100% Server-Authoritative Melee Combat Engine for <b>Móng Vuốt Draven</b> ({@link DravensClawItem}).
 *
 * <ul>
 *   <li><b>5-Hit Melee Claw Combo ({@code 0.85s} = 17t window):</b>
 *       <ol>
 *         <li>Combo 1 (7t, 95%): Diagonal UR->LL 3-claw rip</li>
 *         <li>Combo 2 (7t, 100%): Backhand rising LL->UR 3-claw tear</li>
 *         <li>Combo 3 (8t, 110%): Wide horizontal 3-claw sweep</li>
 *         <li>Combo 4 (8t, 115%): Piercing 3-prong straight claw thrust aligned to crosshair</li>
 *         <li>Combo 5 (11t, 135%): 360° PoseStack whirlwind 200° claw rip + 1.5s armor shred</li>
 *       </ol>
 *   </li>
 *   <li><b>Forearm Guard &amp; Perfect Parry:</b>
 *       Normal guard reduces frontal melee damage by 55%; first 6 ticks trigger Perfect Parry
 *       (100% negate, attacker knockback + shield disable + metallic sparks, unlocks 145% Counter).</li>
 *   <li><b>3 Melee Claw Skills (exact {@code impactTick} sync, ZERO block-break/fire/camera cuts):</b>
 *       <ul>
 *         <li>{@code [R]} <i>Vồ Xé Thần Tốc</i> (CD 6s, 15t): 0..3 coil -> 3..10 6.0b I-Frame dash -> Tick 9 slash (145% + Slowness I 1.5s).</li>
 *         <li>{@code [G]} <i>Song Trảo Phá Khiên</i> (CD 9s, 18t): Tick 4 (-40°) + Tick 10 (+40°) X-claw tear (90% x 2 + breaks shields).</li>
 *         <li>{@code [V]} <i>Cuồng Trảo Liên Kích</i> (CD 18s, 38t): 5 advancing cuts (Ticks 4, 9, 14 spin, 20, 28 locked slam 175%).</li>
 *       </ul>
 *   </li>
 * </ul>
 * <p>ZERO {@code net.minecraft.client.*} imports.</p>
 */
public final class DravensClawCombatManager {
	private static final int HITSTOP_TICKS = 2;

	private static final DustParticleOptions STEEL_SPARK =
		new DustParticleOptions(new Vector3f(0.75f, 0.90f, 1.0f), 0.90f);
	private static final DustParticleOptions CRIMSON_SPARK =
		new DustParticleOptions(new Vector3f(0.85f, 0.22f, 0.26f), 0.85f);

	private static final Map<UUID, CombatState> STATES = new HashMap<>();
	/** Armor-rend debuff expiry game-tick per target UUID (Combo 5 & Skill V finisher: +20% bonus damage for 1.5s!). */
	private static final Map<UUID, Long> ARMOR_SHRED_UNTIL = new HashMap<>();

	private DravensClawCombatManager() {}

	public static void registerEvents() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			long now = server.overworld().getGameTime();
			if ((now & 63L) == 0L && !ARMOR_SHRED_UNTIL.isEmpty()) {
				ARMOR_SHRED_UNTIL.values().removeIf(exp -> exp <= now);
			}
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
			if (hand == InteractionHand.MAIN_HAND && isHoldingClaw(player)) {
				return InteractionResult.FAIL;
			}
			return InteractionResult.PASS;
		});
	}

	private static CombatState getState(Player player) {
		return STATES.computeIfAbsent(player.getUUID(), id -> new CombatState());
	}

	public static boolean isHoldingClaw(Player player) {
		return player != null && player.getMainHandItem().getItem() instanceof DravensClawItem;
	}

	public static boolean isActionLocked(Player player) {
		CombatState st = STATES.get(player.getUUID());
		if (st == null || st.activeAnim == DravensClawStateS2CPacket.ANIM_NONE) {
			return false;
		}
		if (st.activeAnim == DravensClawStateS2CPacket.ANIM_SKILL_V && st.animTick >= DravensClawTimeline.SKILL_V_LOCK_END) {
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
	 * Server-side damage interception called from {@code DravensClawLivingMixin}:
	 * handles Skill R Dash I-Frames, Perfect Parry (6t window: 100% negate + metallic spark + counter unlock),
	 * and Normal Forearm Guard (-55% frontal melee damage).
	 *
	 * @return {@code < 0} if untouched; {@code 0} if fully negated; {@code > 0} rescaled damage.
	 */
	public static float handleIncomingDamage(Player player, DamageSource source, float amount) {
		if (player.level().isClientSide || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return -1.0f;
		}
		CombatState st = STATES.get(player.getUUID());
		if (st == null) {
			return -1.0f;
		}
		if (!isHoldingClaw(player)) {
			st.guardActive = false;
			return -1.0f;
		}
		boolean activelyGuarding = st.guardActive && player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND;
		if (!activelyGuarding) {
			return -1.0f;
		}
		if (!isFrontalAttack(player, source)) {
			return -1.0f;
		}

		int elapsedGuard = player.tickCount - st.guardStartTick;
		if (elapsedGuard <= DravensClawTimeline.PERFECT_PARRY_TICKS) {
			// PERFECT PARRY: 100% negate damage & knockback, knock attacker back, break shield, unlock 145% Counter!
			st.parryCounterTicks = DravensClawTimeline.PARRY_COUNTER_WIN;
			if (player instanceof ServerPlayer sp && sp.level() instanceof ServerLevel sl) {
				sl.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
					SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.85f, 1.85f);
				sl.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
					SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 0.8f, 1.55f);

				Vec3 sparkPos = sp.getEyePosition().add(sp.getLookAngle().scale(0.85));
				sl.sendParticles(ParticleTypes.CRIT, sparkPos.x, sparkPos.y - 0.15, sparkPos.z, 5, 0.22, 0.22, 0.22, 0.20);
				sl.sendParticles(STEEL_SPARK, sparkPos.x, sparkPos.y - 0.15, sparkPos.z, 4, 0.24, 0.20, 0.24, 0.04);

				if (source.getEntity() instanceof LivingEntity attacker && attacker != sp) {
					Vec3 away = attacker.position().subtract(sp.position());
					double len = Math.max(0.01, Math.hypot(away.x, away.z));
					attacker.push((away.x / len) * 0.65, 0.22, (away.z / len) * 0.65);
					attacker.hurtMarked = true;
					attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2, false, true));
					disableShield(attacker, 40);
				}

				DravensClawStateS2CPacket.sendToTrackingAndSelf(
					sp,
					DravensClawStateS2CPacket.ANIM_PARRY_FLASH,
					7,
					HITSTOP_TICKS,
					st.parryCounterTicks,
					0.16f,
					4,
					st.cdV
				);
				sp.displayClientMessage(
					Component.translatable("message.chroniclekeeps.dravens_claw.parry_ready")
						.withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
					true
				);
			}
			return 0.0f;
		}

		// Normal Forearm Guard: reduces frontal melee damage by 55% (takes 45%)
		if (!source.is(DamageTypeTags.IS_PROJECTILE) && !source.is(DamageTypeTags.IS_EXPLOSION)) {
			if (player.level() instanceof ServerLevel sl) {
				sl.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.85f, 1.35f);
				Vec3 sparkPos = player.getEyePosition().add(player.getLookAngle().scale(0.75));
				sl.sendParticles(STEEL_SPARK, sparkPos.x, sparkPos.y - 0.15, sparkPos.z, 3, 0.15, 0.15, 0.15, 0.02);
			}
			player.getMainHandItem().hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
			return amount * 0.45f;
		}
		return -1.0f;
	}

	private static boolean isFrontalAttack(Player player, DamageSource source) {
		Vec3 srcPos = source.getSourcePosition();
		if (srcPos == null && source.getEntity() != null) {
			srcPos = source.getEntity().position();
		}
		if (srcPos == null) return true;
		Vec3 toAttacker = srcPos.subtract(player.position());
		double horiz = Math.hypot(toAttacker.x, toAttacker.z);
		if (horiz < 1.0E-4) return true;
		Vec3 look = player.getLookAngle();
		double lookH = Math.max(1.0E-4, Math.hypot(look.x, look.z));
		double dot = (toAttacker.x * look.x + toAttacker.z * look.z) / (horiz * lookH);
		return dot >= -0.15;
	}

	// =========================================================================
	// UNIFIED C2S REQUEST ROUTER (CALLED FROM WeaponSkillC2SPayload!)
	// =========================================================================

	public static void handleSkillRequest(ServerPlayer player, int skillIndex) {
		if (!isHoldingClaw(player) || !(player.level() instanceof ServerLevel sl)) {
			return;
		}
		CombatState st = getState(player);
		switch (skillIndex) {
			case WeaponSkillC2SPayload.SKILL_LIGHT_COMBO -> tryPerformLightComboOrCounter(player, sl, st);
			case WeaponSkillC2SPayload.SKILL_3_V -> tryCastSkillV(player, sl, st);
			default -> {}
		}
	}

	private static void tryPerformLightComboOrCounter(ServerPlayer player, ServerLevel sl, CombatState st) {
		// Allow instant Perfect Parry Counter even right out of Guard!
		if (st.parryCounterTicks > 0 && (st.activeAnim == DravensClawStateS2CPacket.ANIM_NONE
			|| st.activeAnim == DravensClawStateS2CPacket.ANIM_PARRY_FLASH)) {
			stopGuarding(player, st);
			st.parryCounterTicks = 0;
			st.comboStep = 0;
			st.comboResetTimer = 0;
			startAction(player, st, DravensClawStateS2CPacket.ANIM_PARRY_COUNTER, DravensClawTimeline.PARRY_COUNTER.durationTicks(), 0.14f, 4);
			sl.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 1.38f);
			return;
		}

		if (st.attackCooldownTicks > 0) return;
		if (st.activeAnim != DravensClawStateS2CPacket.ANIM_NONE) {
			// Smooth early-buffer chaining right after active claw cut finishes!
			DravensClawTimeline.ActionSpec curSpec = DravensClawTimeline.forAnim(st.activeAnim);
			boolean isCombo = st.activeAnim >= DravensClawStateS2CPacket.ANIM_COMBO_1
				&& st.activeAnim <= DravensClawStateS2CPacket.ANIM_COMBO_5;
			if (!isCombo || st.animTick < curSpec.impactTick() + 2) {
				return;
			}
		}

		stopGuarding(player, st);
		int nextStep = (st.comboResetTimer > 0) ? ((st.comboStep % 5) + 1) : 1;
		st.comboStep = nextStep;
		st.comboResetTimer = DravensClawTimeline.COMBO_HOLD_TICKS + DravensClawTimeline.forAnim((byte) nextStep).durationTicks();

		byte animId = switch (nextStep) {
			case 1 -> DravensClawStateS2CPacket.ANIM_COMBO_1;
			case 2 -> DravensClawStateS2CPacket.ANIM_COMBO_2;
			case 3 -> DravensClawStateS2CPacket.ANIM_COMBO_3;
			case 4 -> DravensClawStateS2CPacket.ANIM_COMBO_4;
			default -> DravensClawStateS2CPacket.ANIM_COMBO_5;
		};
		DravensClawTimeline.ActionSpec spec = DravensClawTimeline.forAnim(animId);
		st.attackCooldownTicks = Math.max(4, spec.impactTick() + 2);

		startAction(player, st, animId, spec.durationTicks(), nextStep == 5 ? 0.14f : 0.05f, nextStep == 5 ? 4 : 2);
		float pitch = switch (nextStep) {
			case 1 -> 1.32f;
			case 2 -> 1.44f;
			case 3 -> 1.18f;
			case 4 -> 1.55f;
			default -> 0.96f;
		};
		sl.playSound(null, player.getX(), player.getY(), player.getZ(),
			SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.90f, pitch);
	}

	private static void tryCastSkillV(ServerPlayer player, ServerLevel sl, CombatState st) {
		if (st.cdV > 0) {
			sendCooldownWarning(player, "tooltip.chroniclekeeps.dravens_claw.skill_v_name", st.cdV);
			return;
		}
		if (st.activeAnim != DravensClawStateS2CPacket.ANIM_NONE && st.activeAnim > DravensClawStateS2CPacket.ANIM_COMBO_5) {
			return;
		}
		stopGuarding(player, st);
		st.cdV = player.getAbilities().instabuild ? 40 : DravensClawTimeline.CD_SKILL_V;
		st.comboStep = 0;
		st.comboResetTimer = 0;
		st.lockedYaw = player.getYRot();
		startAction(player, st, DravensClawStateS2CPacket.ANIM_SKILL_V, DravensClawTimeline.SKILL_V.durationTicks(), 0.12f, 4);
		sl.playSound(null, player.getX(), player.getY(), player.getZ(),
			SoundEvents.TRIDENT_RIPTIDE_2.value(), SoundSource.PLAYERS, 0.90f, 1.35f);
	}

	private static void startAction(ServerPlayer player, CombatState st, byte animId, int duration, float shake, int shakeTicks) {
		st.activeAnim = animId;
		st.animTick = 0;
		st.animDuration = duration;
		st.anchorPos = player.position();
		DravensClawStateS2CPacket.sendToTrackingAndSelf(
			player, animId, duration, 0, st.parryCounterTicks, shake, shakeTicks,
			st.cdV
		);
	}

	private static void stopGuarding(ServerPlayer player, CombatState st) {
		st.guardActive = false;
		if (player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND) {
			player.stopUsingItem();
		}
	}

	private static void sendCooldownWarning(ServerPlayer player, String skillKey, int ticksLeft) {
		double secs = Math.ceil(ticksLeft / 2.0) / 10.0;
		player.displayClientMessage(
			Component.translatable("message.chroniclekeeps.weapon_cooldown",
				Component.translatable(skillKey), String.format("%.1f", secs))
				.withStyle(ChatFormatting.RED),
			true
		);
	}

	// =========================================================================
	// SERVER TICK TIMELINE EXECUTION (1:1 WITH CLIENT IMPACT TICKS!)
	// =========================================================================

	private static void tickPlayerState(ServerPlayer player, CombatState st) {
		boolean cdChanged = false;
		if (st.cdV > 0) { st.cdV--; cdChanged = true; }
		if (st.attackCooldownTicks > 0) st.attackCooldownTicks--;
		if (st.comboResetTimer > 0) {
			st.comboResetTimer--;
			if (st.comboResetTimer == 0) st.comboStep = 0;
		}
		if (st.parryCounterTicks > 0) st.parryCounterTicks--;

		if (cdChanged && st.activeAnim == DravensClawStateS2CPacket.ANIM_NONE && (player.tickCount % 10 == 0 || st.cdV == 0)) {
			DravensClawStateS2CPacket.sendToTrackingAndSelf(
				player, DravensClawStateS2CPacket.ANIM_COOLDOWNS_ONLY, 0, 0, st.parryCounterTicks, 0.0f, 0, st.cdV
			);
		}

		if (!isHoldingClaw(player)) {
			st.guardActive = false;
			st.activeAnim = DravensClawStateS2CPacket.ANIM_NONE;
			st.animTick = 0;
			return;
		}

		if (st.activeAnim == DravensClawStateS2CPacket.ANIM_NONE) {
			return;
		}

		st.animTick++;
		ServerLevel sl = (ServerLevel) player.level();
		int t = st.animTick;

		switch (st.activeAnim) {
			case DravensClawStateS2CPacket.ANIM_COMBO_1 -> {
				if (t == DravensClawTimeline.COMBO_1.impactTick()) {
					int hits = performArcSlash(player, sl, 3.05, 118.0, 0.95f, 0.28f, false, false, false);
					triggerHitFeedback(player, st, hits, 0.08f);
				}
			}
			case DravensClawStateS2CPacket.ANIM_COMBO_2 -> {
				if (t == DravensClawTimeline.COMBO_2.impactTick()) {
					int hits = performArcSlash(player, sl, 3.10, 122.0, 1.00f, 0.28f, false, false, false);
					triggerHitFeedback(player, st, hits, 0.09f);
				}
			}
			case DravensClawStateS2CPacket.ANIM_COMBO_3 -> {
				if (t == DravensClawTimeline.COMBO_3.impactTick()) {
					int hits = performArcSlash(player, sl, 3.25, 150.0, 1.10f, 0.34f, false, false, false);
					triggerHitFeedback(player, st, hits, 0.11f);
				}
			}
			case DravensClawStateS2CPacket.ANIM_COMBO_4 -> {
				if (t == DravensClawTimeline.COMBO_4.impactTick()) {
					int hits = performStraightThrust(player, sl, 3.30, 0.85, 1.15f, 0.36f);
					triggerHitFeedback(player, st, hits, 0.12f);
				}
			}
			case DravensClawStateS2CPacket.ANIM_COMBO_5 -> {
				if (t == DravensClawTimeline.COMBO_5.impactTick()) {
					// 200° wide whirlwind claw finisher + 1.5s armor shred!
					int hits = performArcSlash(player, sl, 3.45, 200.0, 1.35f, 0.48f, false, false, true);
					sl.playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 1.05f);
					triggerHitFeedback(player, st, hits, 0.16f);
				}
			}
			case DravensClawStateS2CPacket.ANIM_PARRY_COUNTER -> {
				if (t == DravensClawTimeline.PARRY_COUNTER.impactTick()) {
					stepForward(player, 1.25);
					int hits = performArcSlash(player, sl, 3.35, 135.0, 1.45f, 0.55f, true, false, true);
					sl.playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 1.25f);
					triggerHitFeedback(player, st, hits, 0.18f);
				}
			}
			case DravensClawStateS2CPacket.ANIM_SKILL_V -> {
				// Skill [V]: Cuồng Trảo Liên Kích (38t) — 5 advancing cuts (Ticks 4, 9, 14 spin, 20, 28 locked finisher 175%)
				if (t == DravensClawTimeline.SKILL_V_HIT_1) {
					stepForward(player, 2.20);
					int hits = performArcSlash(player, sl, 3.30, 145.0, 0.70f, 0.20f, false, false, false);
					sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.95f, 1.35f);
					triggerHitFeedback(player, st, hits, 0.09f);
				} else if (t == DravensClawTimeline.SKILL_V_HIT_2) {
					stepForward(player, 0.90);
					int hits = performArcSlash(player, sl, 3.30, 140.0, 0.75f, 0.22f, false, false, false);
					sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.95f, 1.48f);
					triggerHitFeedback(player, st, hits, 0.09f);
				} else if (t == DravensClawTimeline.SKILL_V_HIT_3) {
					stepForward(player, 0.85);
					int hits = performArcSlash(player, sl, 3.55, 220.0, 0.85f, 0.26f, false, false, false);
					sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 1.12f);
					triggerHitFeedback(player, st, hits, 0.11f);
				} else if (t == DravensClawTimeline.SKILL_V_HIT_4) {
					stepForward(player, 0.75);
					int hits = performArcSlash(player, sl, 3.35, 145.0, 0.85f, 0.26f, true, false, false);
					sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 1.52f);
					triggerHitFeedback(player, st, hits, 0.11f);
				} else if (t == DravensClawTimeline.SKILL_V_LOCK_START) {
					// Record anchor for short movement lock (Ticks 24..33) so final vertical claw slam plants cleanly!
					st.anchorPos = player.position();
					player.setDeltaMovement(0.0, Math.min(0.0, player.getDeltaMovement().y), 0.0);
					player.hurtMarked = true;
				} else if (t > DravensClawTimeline.SKILL_V_LOCK_START && t <= DravensClawTimeline.SKILL_V_LOCK_END) {
					// Short movement lock during Ticks 24..33 (zero horizontal slip!)
					player.setDeltaMovement(0.0, Math.min(0.0, player.getDeltaMovement().y), 0.0);
					player.hurtMarked = true;
					if (t == DravensClawTimeline.SKILL_V_HIT_5) {
						int hits = performArcSlash(player, sl, 3.60, 125.0, 1.75f, 0.58f, true, false, true);
						sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 0.92f);
						sl.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.55f, 1.55f);
						Vec3 slamPos = player.position().add(player.getLookAngle().multiply(1.0, 0.0, 1.0).normalize().scale(1.85));
						sl.sendParticles(STEEL_SPARK, slamPos.x, player.getY() + 0.6, slamPos.z, 5, 0.35, 0.40, 0.35, 0.04);
						sl.sendParticles(CRIMSON_SPARK, slamPos.x, player.getY() + 0.6, slamPos.z, 3, 0.30, 0.35, 0.30, 0.03);
						triggerHitFeedback(player, st, hits, 0.22f);
					}
				}
			}
			default -> {}
		}

		if (st.animTick >= st.animDuration) {
			st.activeAnim = DravensClawStateS2CPacket.ANIM_NONE;
			st.animTick = 0;
		}
	}

	private static void stepForward(ServerPlayer player, double blocks) {
		float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
		double fx = -Mth.sin(yawRad);
		double fz =  Mth.cos(yawRad);
		double speed = Mth.clamp(blocks * 0.42, 0.28, 1.15);
		player.setDeltaMovement(fx * speed, Math.min(0.08, player.getDeltaMovement().y), fz * speed);
		player.hurtMarked = true;
	}

	private static int performArcSlash(
		ServerPlayer player,
		ServerLevel sl,
		double range,
		double coneDeg,
		float damageScale,
		float knockback,
		boolean breakShield,
		boolean applySlowI,
		boolean applyArmorShred
	) {
		Vec3 origin = player.position();
		float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
		double fx = -Mth.sin(yawRad);
		double fz =  Mth.cos(yawRad);
		double minDot = Math.cos(Math.toRadians(coneDeg * 0.5));

		AABB box = player.getBoundingBox().inflate(range, 1.4, range);
		List<LivingEntity> candidates = sl.getEntitiesOfClass(
			LivingEntity.class, box, e -> e != player && e.isAlive() && !e.isAlliedTo(player)
		);

		float baseDmg = computeAttackDamage(player) * damageScale;
		int hits = 0;
		for (LivingEntity target : candidates) {
			Vec3 to = target.position().subtract(origin);
			double dist = Math.hypot(to.x, to.z);
			if (dist > range + target.getBbWidth() * 0.55) continue;
			if (dist > 0.35) {
				double dot = (to.x * fx + to.z * fz) / dist;
				if (dot < minDot) continue;
			}
			if (applyHit(player, sl, target, baseDmg, knockback, breakShield, applySlowI, applyArmorShred)) {
				hits++;
			}
		}
		if (hits > 0) {
			player.getMainHandItem().hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
		}
		return hits;
	}

	private static int performStraightThrust(
		ServerPlayer player,
		ServerLevel sl,
		double length,
		double halfWidth,
		float damageScale,
		float knockback
	) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle().normalize();
		Vec3 end = eye.add(look.scale(length));
		AABB box = new AABB(eye, end).inflate(halfWidth + 0.65);

		List<LivingEntity> candidates = sl.getEntitiesOfClass(
			LivingEntity.class, box, e -> e != player && e.isAlive() && !e.isAlliedTo(player)
		);
		float baseDmg = computeAttackDamage(player) * damageScale;
		int hits = 0;
		for (LivingEntity target : candidates) {
			Vec3 center = target.getBoundingBox().getCenter();
			Vec3 rel = center.subtract(eye);
			double proj = rel.dot(look);
			if (proj < -0.25 || proj > length + 0.55) continue;
			double perpSq = rel.lengthSqr() - proj * proj;
			double rad = halfWidth + target.getBbWidth() * 0.5;
			if (perpSq > rad * rad) continue;
			if (applyHit(player, sl, target, baseDmg, knockback, false, false, false)) {
				hits++;
			}
		}
		if (hits > 0) {
			player.getMainHandItem().hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
		}
		return hits;
	}

	private static boolean applyHit(
		ServerPlayer attacker,
		ServerLevel sl,
		LivingEntity target,
		float rawDamage,
		float knockback,
		boolean breakShield,
		boolean applySlowI,
		boolean applyArmorShred
	) {
		if (breakShield) {
			disableShield(target, 60);
		}
		long now = sl.getGameTime();
		Long shredUntil = ARMOR_SHRED_UNTIL.get(target.getUUID());
		float dmg = (shredUntil != null && shredUntil > now) ? (rawDamage * 1.20f) : rawDamage;

		target.invulnerableTime = 0;
		boolean hurt = target.hurt(sl.damageSources().playerAttack(attacker), dmg);
		if (!hurt) return false;

		if (knockback > 0.01f) {
			Vec3 dir = target.position().subtract(attacker.position());
			double len = Math.max(0.01, Math.hypot(dir.x, dir.z));
			target.push((dir.x / len) * knockback, 0.14, (dir.z / len) * knockback);
			target.hurtMarked = true;
		}
		if (applySlowI) {
			target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0, false, true));
		}
		if (applyArmorShred) {
			ARMOR_SHRED_UNTIL.put(target.getUUID(), now + 30L); // 1.5s armor shred!
			target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30, 0, false, true));
		}
		// Crisp low-budget impact spark (<= 4 particles/hit!)
		Vec3 c = target.getBoundingBox().getCenter();
		sl.sendParticles(STEEL_SPARK, c.x, c.y, c.z, 3, 0.20, 0.22, 0.20, 0.03);
		return true;
	}

	private static void disableShield(LivingEntity target, int cooldownTicks) {
		if (target instanceof Player targetPlayer) {
			ItemStack useItem = targetPlayer.getUseItem();
			if (targetPlayer.isBlocking() || useItem.is(Items.SHIELD)) {
				targetPlayer.stopUsingItem();
				targetPlayer.getCooldowns().addCooldown(Items.SHIELD, cooldownTicks);
				if (targetPlayer.level() instanceof ServerLevel sl) {
					sl.playSound(null, targetPlayer.getX(), targetPlayer.getY(), targetPlayer.getZ(),
						SoundEvents.SHIELD_BREAK, SoundSource.PLAYERS, 1.0f, 1.10f);
				}
			}
		}
	}

	private static float computeAttackDamage(ServerPlayer player) {
		double val = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
		return (float) Math.max(DravensClawItem.BASE_CLAW_DAMAGE, val);
	}

	private static void triggerHitFeedback(ServerPlayer player, CombatState st, int hits, float shake) {
		if (hits <= 0) return;
		DravensClawStateS2CPacket.sendToTrackingAndSelf(
			player,
			DravensClawStateS2CPacket.ANIM_HITSTOP_ONLY,
			0,
			HITSTOP_TICKS,
			st.parryCounterTicks,
			shake,
			3,
			st.cdV
		);
	}

	private static final class CombatState {
		byte activeAnim = DravensClawStateS2CPacket.ANIM_NONE;
		int animTick = 0;
		int animDuration = 0;
		int attackCooldownTicks = 0;
		int comboStep = 0;
		int comboResetTimer = 0;
		boolean guardActive = false;
		int guardStartTick = 0;
		int parryCounterTicks = 0;
		int cdV = 0;
		float lockedYaw = 0.0f;
		Vec3 anchorPos = Vec3.ZERO;
	}
}

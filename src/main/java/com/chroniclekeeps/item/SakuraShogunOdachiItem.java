package com.chroniclekeeps.item;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import com.chroniclekeeps.registry.ModItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Thái Đao Anh Đào Tướng Quân ({@code chroniclekeeps:sakura_shogun_odachi}) — 3D Boss Odachi
 * dropped 100% by {@link com.chroniclekeeps.entity.CherryShogunEntity} in Mountain Monastery.
 *
 * <ul>
 *   <li><b>Stats:</b> 2600 durability, {@code 11.5} Attack Damage ({@code +10.5} modifier), {@code 1.45} Attack Speed
 *       ({@code -2.55} modifier), {@code +1.0} block Melee Reach, {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Melee Passive — Lạc Anh Trảm:</b> Bursts {@code CHERRY_LEAVES} &amp; {@code SWEEP_ATTACK} petals,
 *       builds attack tempo ({@code HASTE I}), and deals {@code +1.5f} bonus armor-piercing magic damage every 3rd
 *       strike with crisp steel chime ({@code PLAYER_ATTACK_CRIT} pitch {@code 1.3f}).</li>
 *   <li><b>Right-Click Active — Thiên Hoa Thăng Long / Sakura Ascension (CD 7s / 140t):</b>
 *       <ul>
 *         <li><b>Phase 1 (Rising Crescent):</b> Sweeps a vertical 110° upward crescent slash ({@code 4.5b} range)
 *             dealing {@code 6.0f} damage, launching foes skyward ({@code vy = +0.82}; Bosses resisting knockback
 *             still take full damage + {@code SLOWNESS II} 2s), and vaulting the player upward ({@code vy = +0.78},
 *             {@code +0.35} forward, {@code 35t} fall immunity).</li>
 *         <li><b>Phase 2 (Heavenly Blossom Cleave — after 9 ticks / 0.45s):</b> Unleashes a blazing aerial X-cross
 *             double cleave ({@code 5.0b} reach, {@code 3.2b} sweep radius centered {@code 2.0b} ahead) dealing
 *             {@code 11.0f} armor-piercing damage; airborne targets ({@code !onGround}) take {@code +45%} critical
 *             damage ({@code 15.95f}), slam straight down ({@code vy = -0.95}), and suffer {@code SLOWNESS III} (2.5s)
 *             + {@code WEAKNESS I} (3s).</li>
 *       </ul>
 *   </li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaks,
 *       ZERO block placements, ZERO floor magic circles.</li>
 * </ul>
 */
public class SakuraShogunOdachiItem extends Item implements GeoItem {
	public static final int SKILL_COOLDOWN_TICKS       = 140;  // 7.0 seconds
	private static final double RISING_RANGE           = 4.5;
	private static final double RISING_CONE_COS        = 0.5736; // cos(55 deg) -> 110 deg cone
	private static final float RISING_DAMAGE           = 6.0f;
	private static final int ASCENSION_DELAY_TICKS     = 9;    // 0.45 seconds to apex
	private static final int FALL_IMMUNITY_DURATION    = 35;   // 1.75 seconds safe descent immunity
	private static final double CLEAVE_MAX_RANGE       = 5.0;
	private static final double CLEAVE_SWEEP_RADIUS    = 3.2;
	private static final float CLEAVE_BASE_DAMAGE      = 11.0f;
	private static final float AIRBORNE_CRIT_MULT      = 1.45f; // +45% vs airborne targets
	private static final long COMBO_WINDOW_TICKS       = 80L;
	private static final float THIRD_HIT_BONUS_DAMAGE  = 1.5f;

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.sakura_shogun_odachi.idle");
	private static final RawAnimation ANIM_IAIJUTSU =
		RawAnimation.begin().thenPlay("animation.sakura_shogun_odachi.iaijutsu");
	private static final RawAnimation ANIM_SHEATHE =
		RawAnimation.begin().thenPlay("animation.sakura_shogun_odachi.sheathe");

	// Client-only render bridge populated exclusively from ChronicleKeepsClientMod (ZERO client imports here!)
	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;

	private static final Map<UUID, ComboTracker> MELEE_COMBOS = new ConcurrentHashMap<>();
	private static final Map<UUID, Integer> FALL_IMMUNITY_TICKS = new ConcurrentHashMap<>();
	private static final Map<UUID, PendingAscensionCleave> PENDING_CLEAVES = new ConcurrentHashMap<>();
	private static boolean serverEventsRegistered = false;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public SakuraShogunOdachiItem() {
		super(new Item.Properties()
			.durability(2600)
			.rarity(Rarity.EPIC)
			.fireResistant()
			.attributes(createOdachiAttributes()));
		SingletonGeoAnimatable.registerSyncedAnimatable(this);
	}

	public static void registerClientRenderBridge(Consumer<Consumer<GeoRenderProvider>> bridge) {
		clientRenderBridge = bridge;
	}

	public static void registerServerEvents() {
		if (serverEventsRegistered) {
			return;
		}
		serverEventsRegistered = true;
		ServerTickEvents.END_SERVER_TICK.register(SakuraShogunOdachiItem::tickServerEffects);
	}

	public static ItemAttributeModifiers createOdachiAttributes() {
		return ItemAttributeModifiers.builder()
			.add(
				Attributes.ATTACK_DAMAGE,
				new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 10.5, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ATTACK_SPEED,
				new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.55, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ENTITY_INTERACTION_RANGE,
				new AttributeModifier(ChronicleKeepsMod.id("sakura_shogun_odachi_reach"), 1.0, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.SAKURA_SHOGUN_SEAL)
			|| repairCandidate.is(ModItems.CRIMSON_OYOROI_PLATE)
			|| repairCandidate.is(Items.NETHERITE_INGOT)
			|| repairCandidate.is(Items.GOLD_INGOT)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	@Override
	public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		if (attacker.level() instanceof ServerLevel sl) {
			// Passive — Lạc Anh Trảm: petal burst + combo tempo + 3rd-hit +1.5f armor-piercing bonus!
			double cx = target.getX();
			double cy = target.getY() + target.getBbHeight() * 0.55;
			double cz = target.getZ();

			sl.sendParticles(ParticleTypes.CHERRY_LEAVES, cx, cy, cz, 12, 0.42, 0.38, 0.42, 0.08);
			sl.sendParticles(ParticleTypes.SWEEP_ATTACK, cx, cy, cz, 1, 0.15, 0.10, 0.15, 0.0);

			long now = sl.getGameTime();
			ComboTracker combo = MELEE_COMBOS.compute(attacker.getUUID(), (k, prev) -> {
				if (prev == null || (now - prev.lastHitTick) > COMBO_WINDOW_TICKS) {
					return new ComboTracker(1, now);
				}
				int next = prev.count >= 3 ? 1 : prev.count + 1;
				return new ComboTracker(next, now);
			});

			attacker.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 50, 0, true, false, true));

			if (combo.count == 3 && target.isAlive()) {
				DamageSource magicSource = attacker instanceof Player p
					? sl.damageSources().indirectMagic(p, p)
					: sl.damageSources().magic();
				target.invulnerableTime = 0;
				target.hurt(magicSource, THIRD_HIT_BONUS_DAMAGE);

				sl.playSound(null, cx, cy, cz, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.15f, 1.30f);
				sl.sendParticles(ParticleTypes.CHERRY_LEAVES, cx, cy, cz, 18, 0.55, 0.48, 0.55, 0.12);
				sl.sendParticles(ParticleTypes.CRIT, cx, cy, cz, 10, 0.35, 0.35, 0.35, 0.16);
			} else {
				sl.playSound(null, cx, cy, cz, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.70f, 1.18f);
			}
		}
		return true;
	}

	@Override
	public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		stack.hurtAndBreak(1, attacker, EquipmentSlot.MAINHAND);
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand usedHand) {
		ItemStack stack = player.getItemInHand(usedHand);
		if (player.getCooldowns().isOnCooldown(this)) {
			return InteractionResultHolder.pass(stack);
		}

		if (!level.isClientSide && level instanceof ServerLevel sl) {
			long geoId = GeoItem.getOrAssignId(stack, sl);
			this.triggerAnim(player, geoId, "odachi_controller", "iaijutsu");

			executeRisingCrescent(sl, player, stack, usedHand, geoId);
			player.getCooldowns().addCooldown(this, SKILL_COOLDOWN_TICKS);
			player.swing(usedHand, true);
		} else {
			player.swing(usedHand, false);
		}

		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	/**
	 * Phase 1 — Trăng Khuyết Hất Tung (Rising Crescent):
	 * Sweeps a vertical 110° upward crescent slash (4.5b range) launching foes skyward (+0.82 Y)
	 * and vaulting the player after them (+0.78 Y, +0.35 forward) with 35 ticks of fall immunity.
	 */
	private void executeRisingCrescent(
		ServerLevel sl,
		Player player,
		ItemStack stack,
		InteractionHand hand,
		long geoId
	) {
		Vec3 flatFwd = computeHorizontalLook(player);
		Vec3 origin = player.position().add(0.0, 1.0, 0.0);

		// Layered rising slash sound (Sweep 1.25f + Riptide 1 1.45f)
		sl.playSound(null, origin.x, origin.y, origin.z,
			SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.35f, 1.25f);
		sl.playSound(null, origin.x, origin.y, origin.z,
			SoundEvents.TRIDENT_RIPTIDE_1.value(), SoundSource.PLAYERS, 1.10f, 1.45f);

		// Draw crisp vertical rising crescent arc in mid-air directly in front of player (ZERO floor circles!)
		Vec3 right = new Vec3(-flatFwd.z, 0.0, flatFwd.x).normalize();
		for (int i = -5; i <= 6; i++) {
			double pitchRad = Math.toRadians(i * 11.5);
			double reach = 2.15 + Math.cos(pitchRad) * 0.75;
			double sx = origin.x + flatFwd.x * reach + right.x * (Math.sin(pitchRad) * 0.25);
			double sy = origin.y + Math.sin(pitchRad) * 2.25;
			double sz = origin.z + flatFwd.z * reach + right.z * (Math.sin(pitchRad) * 0.25);

			sl.sendParticles(ParticleTypes.CHERRY_LEAVES, sx, sy, sz, 4, 0.22, 0.20, 0.22, 0.06);
			if (i % 3 == 0) {
				sl.sendParticles(ParticleTypes.SWEEP_ATTACK, sx, sy, sz, 1, 0.12, 0.12, 0.12, 0.0);
			}
			if (i % 4 == 0) {
				sl.sendParticles(ParticleTypes.END_ROD, sx, sy, sz, 1, 0.10, 0.10, 0.10, 0.02);
			}
		}

		// 110° forward cone sweep (4.5-block range, skip owner & allies)
		AABB coneBox = new AABB(
			origin.x - RISING_RANGE, origin.y - 2.0, origin.z - RISING_RANGE,
			origin.x + RISING_RANGE, origin.y + 3.2, origin.z + RISING_RANGE
		);
		DamageSource slashSource = sl.damageSources().playerAttack(player);

		for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, coneBox, e ->
			e.isAlive()
				&& !e.isSpectator()
				&& !e.getUUID().equals(player.getUUID())
				&& !e.isAlliedTo(player)
		)) {
			Vec3 toTarget = target.position().subtract(player.position());
			double horizDist = Math.hypot(toTarget.x, toTarget.z);
			if (horizDist > RISING_RANGE + target.getBbWidth() * 0.5) {
				continue;
			}
			if (horizDist > 0.25) {
				double dot = (toTarget.x * flatFwd.x + toTarget.z * flatFwd.z) / horizDist;
				if (dot < RISING_CONE_COS) {
					continue;
				}
			}

			target.hurt(slashSource, RISING_DAMAGE);

			boolean knockbackResistant = target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) >= 0.6
				|| target.getMaxHealth() >= 80.0f;
			if (knockbackResistant) {
				// Heavy Bosses resist launch: still take full damage + SLOWNESS II (2s)
				target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
			} else {
				// Launch enemy skyward (+0.82 Y) & gently forward to hang right in front of ascending player!
				target.setDeltaMovement(flatFwd.x * 0.28, 0.82, flatFwd.z * 0.28);
				target.hurtMarked = true;
			}

			Vec3 tc = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
			sl.sendParticles(ParticleTypes.CHERRY_LEAVES, tc.x, tc.y, tc.z, 10, 0.35, 0.35, 0.35, 0.08);
		}

		// Vault player upward (+0.78 Y, +0.35 forward) + 35 ticks of 100% fall-damage immunity!
		player.setDeltaMovement(flatFwd.x * 0.35, 0.78, flatFwd.z * 0.35);
		player.hurtMarked = true;
		player.fallDistance = 0.0f;
		FALL_IMMUNITY_TICKS.put(player.getUUID(), FALL_IMMUNITY_DURATION);

		// Queue Phase 2 aerial X-cleave at +9 ticks (0.45s)
		PENDING_CLEAVES.put(
			player.getUUID(),
			new PendingAscensionCleave(this, sl.dimension(), hand, geoId)
		);

		stack.hurtAndBreak(3, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
	}

	private static void tickServerEffects(MinecraftServer server) {
		// 1. 35-tick fall-damage immunity covering the entire aerial jump & landing
		if (!FALL_IMMUNITY_TICKS.isEmpty()) {
			Iterator<Map.Entry<UUID, Integer>> fit = FALL_IMMUNITY_TICKS.entrySet().iterator();
			while (fit.hasNext()) {
				Map.Entry<UUID, Integer> entry = fit.next();
				ServerPlayer sp = server.getPlayerList().getPlayer(entry.getKey());
				int remaining = entry.getValue() - 1;
				if (sp == null || !sp.isAlive() || remaining <= 0) {
					fit.remove();
					continue;
				}
				sp.fallDistance = 0.0f;
				entry.setValue(remaining);
			}
		}

		// 2. Count down 9 ticks to Phase 2 (Heavenly Blossom Cleave) — safely aborts on death/dimension switch
		if (PENDING_CLEAVES.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, PendingAscensionCleave>> cit = PENDING_CLEAVES.entrySet().iterator();
		while (cit.hasNext()) {
			Map.Entry<UUID, PendingAscensionCleave> entry = cit.next();
			UUID playerUuid = entry.getKey();
			PendingAscensionCleave pending = entry.getValue();

			ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
			if (player == null || !player.isAlive() || !player.level().dimension().equals(pending.dimension)) {
				cit.remove();
				continue;
			}

			ServerLevel sl = player.serverLevel();
			player.fallDistance = 0.0f;
			pending.ticksElapsed++;

			// Trailing floating cherry petals as player rises to peak altitude
			if (pending.ticksElapsed % 2 == 0) {
				sl.sendParticles(ParticleTypes.CHERRY_LEAVES,
					player.getX(), player.getY() + 0.6, player.getZ(),
					4, 0.32, 0.25, 0.32, 0.05);
			}

			if (pending.ticksElapsed >= ASCENSION_DELAY_TICKS) {
				cit.remove();
				executeHeavenlyBlossomCleave(sl, player, pending);
			}
		}
	}

	/**
	 * Phase 2 — Liên Trảm Không Trung &amp; Đập Xuống Đất (Heavenly Blossom Cleave — +9 ticks):
	 * Draws a bold airborne X-cross double cleave in front/below the player (5.0b reach, 3.2b sweep radius),
	 * dealing 11.0f armor-piercing damage (+45% critical + -0.95 Y slam + Slowness III &amp; Weakness I vs airborne foes).
	 */
	private static void executeHeavenlyBlossomCleave(
		ServerLevel sl,
		ServerPlayer player,
		PendingAscensionCleave pending
	) {
		player.fallDistance = 0.0f;
		pending.item.triggerAnim(player, pending.geoId, "odachi_controller", "iaijutsu");
		player.swing(pending.hand, true);

		Vec3 lookDir = player.getLookAngle().normalize();
		Vec3 flatFwd = computeHorizontalLook(player);
		Vec3 right = new Vec3(-flatFwd.z, 0.0, flatFwd.x).normalize();

		// Anchor point 2.0 blocks ahead of player, pitched slightly downward toward airborne/lower targets
		Vec3 anchor = player.position().add(flatFwd.scale(2.0)).add(0.0, 0.55 + Mth.clamp(lookDir.y, -0.55, 0.25), 0.0);

		// Crisp double X-slash audio + camera shake
		sl.playSound(null, anchor.x, anchor.y, anchor.z,
			SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.30f, 1.10f);
		sl.playSound(null, anchor.x, anchor.y, anchor.z,
			SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.40f, 0.85f);

		GauntletEffectsS2CPacket.sendToNearby(
			sl, player.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
			anchor, 0.36f, 6, 18.0f
		);

		// 1. Render TWO sharp intersecting 3D diagonal X-slashes mid-air + cherry petal storm (ZERO floor circles!)
		for (int diag : new int[]{-1, 1}) {
			for (int k = -7; k <= 7; k++) {
				double frac = k * 0.32;
				double sx = anchor.x + right.x * frac + flatFwd.x * (Math.abs(frac) * -0.18);
				double sy = anchor.y + (frac * diag * 0.85);
				double sz = anchor.z + right.z * frac + flatFwd.z * (Math.abs(frac) * -0.18);

				sl.sendParticles(ParticleTypes.CHERRY_LEAVES, sx, sy, sz, 3, 0.14, 0.14, 0.14, 0.08);
				if (k % 3 == 0) {
					sl.sendParticles(ParticleTypes.SWEEP_ATTACK, sx, sy, sz, 1, 0.10, 0.10, 0.10, 0.0);
				}
				if (k % 2 == 0) {
					sl.sendParticles(ParticleTypes.CRIT, sx, sy, sz, 1, 0.08, 0.08, 0.08, 0.14);
				}
			}
		}
		sl.sendParticles(ParticleTypes.CHERRY_LEAVES, anchor.x, anchor.y, anchor.z, 26, 1.45, 0.95, 1.45, 0.14);

		// 2. Hit detection (radius 3.2b around anchor, max 5.0b reach from player, skip owner & allies)
		AABB cleaveBox = new AABB(
			anchor.x - CLEAVE_SWEEP_RADIUS, anchor.y - 3.0, anchor.z - CLEAVE_SWEEP_RADIUS,
			anchor.x + CLEAVE_SWEEP_RADIUS, anchor.y + 3.0, anchor.z + CLEAVE_SWEEP_RADIUS
		);
		DamageSource cleaveSource = sl.damageSources().indirectMagic(player, player);
		boolean playedAirborneCritSound = false;

		for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, cleaveBox, e ->
			e.isAlive()
				&& !e.isSpectator()
				&& !e.getUUID().equals(player.getUUID())
				&& !e.isAlliedTo(player)
		)) {
			Vec3 tc = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			double distToAnchor = tc.distanceTo(anchor);
			double distToPlayer = tc.distanceTo(player.position().add(0.0, 1.0, 0.0));
			if (distToAnchor > CLEAVE_SWEEP_RADIUS + target.getBbWidth() * 0.5
				|| distToPlayer > CLEAVE_MAX_RANGE + target.getBbWidth() * 0.5) {
				continue;
			}

			boolean airborne = !target.onGround();
			float dmg = airborne ? (CLEAVE_BASE_DAMAGE * AIRBORNE_CRIT_MULT) : CLEAVE_BASE_DAMAGE;

			target.invulnerableTime = 0;
			target.hurt(cleaveSource, dmg);

			if (airborne) {
				if (!playedAirborneCritSound) {
					playedAirborneCritSound = true;
					sl.playSound(null, tc.x, tc.y, tc.z,
						SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.25f, 1.20f);
				}
				// Slam airborne target straight down into the earth + Slowness III (2.5s) & Weakness I (3s)!
				target.setDeltaMovement(flatFwd.x * 0.25, -0.95, flatFwd.z * 0.25);
				target.hurtMarked = true;
				target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 2)); // Slowness III (2.5s)
				target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));           // Weakness I (3s)

				sl.sendParticles(ParticleTypes.CRIT, tc.x, tc.y, tc.z, 16, 0.42, 0.42, 0.42, 0.20);
				sl.sendParticles(ParticleTypes.CHERRY_LEAVES, tc.x, tc.y, tc.z, 18, 0.50, 0.50, 0.50, 0.12);
			} else {
				sl.sendParticles(ParticleTypes.CRIT, tc.x, tc.y, tc.z, 8, 0.30, 0.30, 0.30, 0.14);
			}
		}

		// 3. Smooth controlled player descent (maintaining fall-damage immunity to landing)
		Vec3 curVel = player.getDeltaMovement();
		player.setDeltaMovement(curVel.x * 0.65, Math.min(curVel.y, -0.35), curVel.z * 0.65);
		player.hurtMarked = true;
	}

	private record ComboTracker(int count, long lastHitTick) {}

	private static final class PendingAscensionCleave {
		private final SakuraShogunOdachiItem item;
		private final ResourceKey<Level> dimension;
		private final InteractionHand hand;
		private final long geoId;
		private int ticksElapsed = 0;

		private PendingAscensionCleave(
			SakuraShogunOdachiItem item,
			ResourceKey<Level> dimension,
			InteractionHand hand,
			long geoId
		) {
			this.item = item;
			this.dimension = dimension;
			this.hand = hand;
			this.geoId = geoId;
		}
	}

	private static Vec3 computeHorizontalLook(Player player) {
		Vec3 look = player.getLookAngle();
		Vec3 flatFwd = new Vec3(look.x, 0.0, look.z);
		if (flatFwd.lengthSqr() < 1.0E-4) {
			float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
			return new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		}
		return flatFwd.normalize();
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.sakura_shogun_odachi.passive").withStyle(ChatFormatting.LIGHT_PURPLE));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.sakura_shogun_odachi.skill").withStyle(ChatFormatting.GOLD));
	}

	@Override
	public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
		if (clientRenderBridge != null) {
			clientRenderBridge.accept(consumer);
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "odachi_controller", 2, state -> state.setAndContinue(ANIM_IDLE))
			.triggerableAnim("iaijutsu", ANIM_IAIJUTSU)
			.triggerableAnim("sheathe", ANIM_SHEATHE));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}

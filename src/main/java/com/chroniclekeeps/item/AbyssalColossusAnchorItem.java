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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Đại Mỏ Neo Biển Sâu ({@code chroniclekeeps:abyssal_colossus_anchor}) — Heavy 3D Boss Anchor Greataxe
 * dropped 100% by {@link com.chroniclekeeps.entity.AbyssalAnchorColossusEntity} in Sunken Temple.
 *
 * <ul>
 *   <li><b>Stats:</b> 2800 durability, {@code 13.0} Attack Damage ({@code +12.0} modifier), {@code 0.95} Attack Speed
 *       ({@code -3.05} modifier), {@code +1.0} block Melee Reach, {@code +0.2} Knockback Resistance,
 *       {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Melee Passive — Áp Lực Thâm Uyên:</b> Hits inflict {@code SLOWNESS II} (2.5s) &amp;
 *       {@code MINING_FATIGUE I} (2.5s) with heavy oceanic knockback and {@code SPLASH}/{@code GLOW} bursts;
 *       deals {@code +2.5f} bonus damage when either attacker or target is in water or rain.</li>
 *   <li><b>Right-Click Active — Trọng Neo Cuốn Sóng / Abyssal Undertow Slam (CD 8s / 160t):</b>
 *       <ul>
 *         <li><b>Phase 1 — Vortex Pull (14 ticks / 0.7s):</b> Locks {@code pullCenter} {@code 3.0b} ahead of the player
 *             (wall-safe), spawning inward-spiraling mid-air water/cyan streams &amp; a {@code 3.0b} vertical water column
 *             (ZERO floor circles), smoothly pulling enemies within {@code 8.5b} into a tight cluster ({@code 0.65} speed
 *             + friction-breaking lift when {@code dist > 1.3b}; clamped to {@code 0.15} inside {@code 1.3b} to prevent
 *             overshoot) while inflicting {@code SLOWNESS III} (2s).</li>
 *         <li><b>Phase 2 — Colossus Anchor Slam (tick 14):</b> Slams the anchor down at {@code pullCenter}, erupting 6
 *             vertical 3D ocean-wave &amp; cyan columns {@code 4.5b} high with Anvil + Iron Golem + Splash impact audio,
 *             dealing {@code 15.0f} armor-piercing damage within {@code 4.8b} ({@code +1.5f} per extra clustered enemy
 *             up to {@code +6.0f}, plus {@code +25%} in water/rain), popping targets in place ({@code vy = +0.42}),
 *             inflicting {@code SLOWNESS IV} (3s) + {@code WEAKNESS II} (4s) + {@code MINING_FATIGUE II} (4s), and
 *             granting {@code ABSORPTION I} (+4 HP for 6s) on hit.</li>
 *       </ul>
 *   </li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaks,
 *       ZERO block/water placements, ZERO floor magic circles.</li>
 * </ul>
 */
public class AbyssalColossusAnchorItem extends Item implements GeoItem {
	public static final int SKILL_COOLDOWN_TICKS    = 160;   // 8.0 seconds
	private static final float WET_MELEE_BONUS      = 2.5f;  // +2.5 bonus melee dmg in water/rain
	private static final int PULL_DURATION_TICKS    = 14;    // 0.7 seconds vortex pull phase
	private static final double PULL_FORWARD_DIST   = 3.0;   // 3.0 blocks ahead of player
	private static final double PULL_RADIUS         = 8.5;   // 8.5 blocks undertow pull radius
	private static final double PULL_CORRAL_RADIUS  = 1.3;   // Tighten pull inside 1.3b so mobs cluster cleanly
	private static final double SLAM_HIT_RADIUS     = 4.8;   // 4.8 blocks slam AoE radius
	private static final float SLAM_BASE_DAMAGE     = 15.0f; // 15.0 armor-piercing base damage
	private static final float CLUSTER_BONUS_EACH   = 1.5f;  // +1.5 per extra clustered target (2nd+)
	private static final float CLUSTER_BONUS_CAP    = 6.0f;  // Max +6.0 cluster bonus
	private static final float SLAM_WET_MULTIPLIER  = 1.25f; // +25% in water or rain

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.abyssal_colossus_anchor.idle");
	private static final RawAnimation ANIM_UNDERTOW =
		RawAnimation.begin().thenPlay("animation.abyssal_colossus_anchor.undertow");
	private static final RawAnimation ANIM_SLAM =
		RawAnimation.begin().thenPlay("animation.abyssal_colossus_anchor.slam");

	// Client-only render bridge populated exclusively from ChronicleKeepsClientMod (ZERO client imports here!)
	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;

	private static final Map<UUID, ActiveUndertow> ACTIVE_UNDERTOWS = new ConcurrentHashMap<>();
	private static boolean serverEventsRegistered = false;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public AbyssalColossusAnchorItem() {
		super(new Item.Properties()
			.durability(2800)
			.rarity(Rarity.EPIC)
			.fireResistant()
			.attributes(createAnchorAttributes()));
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
		ServerTickEvents.END_SERVER_TICK.register(AbyssalColossusAnchorItem::tickActiveUndertows);
	}

	public static ItemAttributeModifiers createAnchorAttributes() {
		return ItemAttributeModifiers.builder()
			.add(
				Attributes.ATTACK_DAMAGE,
				new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 12.0, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ATTACK_SPEED,
				new AttributeModifier(BASE_ATTACK_SPEED_ID, -3.05, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ENTITY_INTERACTION_RANGE,
				new AttributeModifier(ChronicleKeepsMod.id("abyssal_colossus_anchor_reach"), 1.0, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.KNOCKBACK_RESISTANCE,
				new AttributeModifier(ChronicleKeepsMod.id("abyssal_colossus_anchor_kb_res"), 0.2, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.ABYSSAL_FURNACE_CORE)
			|| repairCandidate.is(ModItems.BARNACLE_BRONZE_PLATE)
			|| repairCandidate.is(Items.PRISMARINE_SHARD)
			|| repairCandidate.is(Items.NETHERITE_INGOT)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	@Override
	public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		if (attacker.level() instanceof ServerLevel sl) {
			// Passive — Áp Lực Thâm Uyên: Slowness II (2.5s) + Mining Fatigue I (2.5s) + heavy ocean knockback
			target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1));
			target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 50, 0));

			double dx = attacker.getX() - target.getX();
			double dz = attacker.getZ() - target.getZ();
			if (dx * dx + dz * dz < 1.0E-4) {
				Vec3 fwd = computeHorizontalLook(attacker);
				dx = -fwd.x;
				dz = -fwd.z;
			}
			target.knockback(0.55, dx, dz);

			double cx = target.getX();
			double cy = target.getY() + target.getBbHeight() * 0.52;
			double cz = target.getZ();
			sl.sendParticles(ParticleTypes.SPLASH, cx, cy, cz, 14, 0.45, 0.35, 0.45, 0.14);
			sl.sendParticles(ParticleTypes.GLOW, cx, cy, cz, 8, 0.38, 0.35, 0.38, 0.05);

			boolean wetBonus = attacker.isInWaterOrRain() || target.isInWaterOrRain();
			if (wetBonus && target.isAlive()) {
				DamageSource oceanBonusSource = attacker instanceof Player p
					? sl.damageSources().indirectMagic(p, p)
					: sl.damageSources().magic();
				target.invulnerableTime = 0;
				target.hurt(oceanBonusSource, WET_MELEE_BONUS);

				sl.sendParticles(ParticleTypes.BUBBLE_POP, cx, cy, cz, 12, 0.48, 0.42, 0.48, 0.08);
				sl.playSound(null, cx, cy, cz, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 1.05f, 0.72f);
			} else {
				sl.playSound(null, cx, cy, cz, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 0.75f, 0.85f);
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
		if (player.getCooldowns().isOnCooldown(this) || ACTIVE_UNDERTOWS.containsKey(player.getUUID())) {
			return InteractionResultHolder.pass(stack);
		}

		if (!level.isClientSide && level instanceof ServerLevel sl) {
			long geoId = GeoItem.getOrAssignId(stack, sl);
			this.triggerAnim(player, geoId, "anchor_controller", "undertow");

			Vec3 pullCenter = resolveWallSafePullCenter(sl, player);

			// Phase 1 Cast Audio — Churning Whirlpool (1.2f, 0.85f) + Abyssal Elder Guardian Pulse (0.6f, 0.75f)
			sl.playSound(null, pullCenter.x, pullCenter.y + 1.0, pullCenter.z,
				SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT, SoundSource.PLAYERS, 1.20f, 0.85f);
			sl.playSound(null, pullCenter.x, pullCenter.y + 1.0, pullCenter.z,
				SoundEvents.ELDER_GUARDIAN_AMBIENT, SoundSource.PLAYERS, 0.60f, 0.75f);

			ActiveUndertow undertow = new ActiveUndertow(this, sl.dimension(), usedHand, geoId, pullCenter);
			// Immediate first pull pulse on cast tick so enemies begin gliding inward with zero delay!
			tickVortexPullPhase(sl, player, undertow);

			ACTIVE_UNDERTOWS.put(player.getUUID(), undertow);
			player.getCooldowns().addCooldown(this, SKILL_COOLDOWN_TICKS);
			stack.hurtAndBreak(3, player, usedHand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
		}

		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	/**
	 * Computes {@code pullCenter} 3.0 blocks horizontally ahead of the player at feet Y,
	 * stepping cleanly back from any solid wall so gathered mobs are never wedged inside blocks.
	 */
	private static Vec3 resolveWallSafePullCenter(ServerLevel sl, Player player) {
		Vec3 flatFwd = computeHorizontalLook(player);
		double baseY = player.getY();
		Vec3 start = new Vec3(player.getX(), baseY + 0.9, player.getZ());
		Vec3 desiredEnd = start.add(flatFwd.scale(PULL_FORWARD_DIST));

		BlockHitResult hit = sl.clip(new ClipContext(
			start, desiredEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player
		));
		if (hit.getType() == HitResult.Type.BLOCK) {
			double hitDist = hit.getLocation().distanceTo(start);
			double safeDist = Math.max(0.85, hitDist - 0.65);
			return new Vec3(
				player.getX() + flatFwd.x * safeDist,
				baseY,
				player.getZ() + flatFwd.z * safeDist
			);
		}
		return new Vec3(
			player.getX() + flatFwd.x * PULL_FORWARD_DIST,
			baseY,
			player.getZ() + flatFwd.z * PULL_FORWARD_DIST
		);
	}

	private static void tickActiveUndertows(MinecraftServer server) {
		if (ACTIVE_UNDERTOWS.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, ActiveUndertow>> it = ACTIVE_UNDERTOWS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, ActiveUndertow> entry = it.next();
			UUID playerUuid = entry.getKey();
			ActiveUndertow undertow = entry.getValue();

			ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
			if (player == null || !player.isAlive() || !player.level().dimension().equals(undertow.dimension)) {
				it.remove();
				continue;
			}

			ServerLevel sl = player.serverLevel();
			undertow.ticksElapsed++;

			if (undertow.ticksElapsed < PULL_DURATION_TICKS) {
				tickVortexPullPhase(sl, player, undertow);
			} else {
				it.remove();
				executeColossusAnchorSlam(sl, player, undertow);
			}
		}
	}

	/**
	 * Phase 1 — Vortex Pull (14 ticks / 0.7s):
	 * Emits mid-air inward-spiraling water/cyan currents + a 3.0b vertical swirling column (ZERO floor circles!),
	 * smoothly dragging enemies within 8.5b over ground friction into a tight cluster right at {@code pullCenter}.
	 */
	private static void tickVortexPullPhase(ServerLevel sl, Player player, ActiveUndertow undertow) {
		Vec3 c = undertow.pullCenter;
		double spin = undertow.ticksElapsed * 0.65;

		// 1. Mid-air inward-rushing spiral streams pulling from outer ring (r=6.8 -> 1.2) into pullCenter (ZERO floor circles!)
		for (int stream = 0; stream < 4; stream++) {
			double baseAngle = spin + stream * (Math.PI * 0.5);
			for (int s = 0; s < 5; s++) {
				double t = s / 4.0; // 0 = outer edge, 1 = inner vortex core
				double r = 6.6 - t * 5.2;
				double angle = baseAngle + t * 1.45;
				double px = c.x + Math.cos(angle) * r;
				double py = c.y + 0.65 + (1.0 - t) * 1.25 + Math.sin(spin + s) * 0.18;
				double pz = c.z + Math.sin(angle) * r;

				sl.sendParticles(ParticleTypes.SPLASH, px, py, pz, 2, 0.08, 0.08, 0.08, 0.05);
				if (s % 2 == 0) {
					sl.sendParticles(ParticleTypes.NAUTILUS, px, py, pz, 1, 0.10, 0.10, 0.10, 0.12);
					sl.sendParticles(ParticleTypes.BUBBLE_POP, px, py, pz, 1, 0.06, 0.06, 0.06, 0.03);
				}
				if (s == 1 || s == 3) {
					sl.sendParticles(ParticleTypes.GLOW, px, py, pz, 1, 0.06, 0.06, 0.06, 0.02);
				}
			}
		}

		// 2. Central 3.0-block vertical swirling water column above pullCenter
		for (int step = 0; step < 8; step++) {
			double hFrac = step / 7.0;
			double y = c.y + 0.30 + hFrac * 2.70; // 0.30 -> 3.00 blocks high
			double r = 0.55 + hFrac * 1.15;
			double angle = spin * 1.35 + hFrac * Math.PI * 2.2;
			double px = c.x + Math.cos(angle) * r;
			double pz = c.z + Math.sin(angle) * r;

			sl.sendParticles(ParticleTypes.SPLASH, px, y, pz, 2, 0.07, 0.08, 0.07, 0.04);
			if (step % 2 == 0) {
				sl.sendParticles(ParticleTypes.BUBBLE_POP, px, y, pz, 1, 0.06, 0.07, 0.06, 0.03);
			}
			if (step % 3 == 1) {
				sl.sendParticles(ParticleTypes.GLOW, px, y, pz, 1, 0.05, 0.06, 0.05, 0.02);
			}
		}

		// 3. Smooth Ground-Friction-Breaking Undertow Pull within 8.5 blocks (skip owner, spectators, allies)
		AABB pullBox = new AABB(
			c.x - PULL_RADIUS, c.y - 4.0, c.z - PULL_RADIUS,
			c.x + PULL_RADIUS, c.y + 5.5, c.z + PULL_RADIUS
		);

		for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, pullBox, e ->
			e.isAlive()
				&& !e.isSpectator()
				&& !e.getUUID().equals(player.getUUID())
				&& !e.isAlliedTo(player)
		)) {
			Vec3 toCenter = new Vec3(c.x - target.getX(), 0.0, c.z - target.getZ());
			double horizDist = toCenter.length();
			if (horizDist > PULL_RADIUS + target.getBbWidth() * 0.5) {
				continue;
			}

			// Slowness III (2s / 40t) pins targets inside the slam zone (including heavy Bosses!)
			target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2));

			double dist = target.position().distanceTo(c);
			double kbRes = Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 0.90);
			boolean heavyBoss = kbRes >= 0.60 || target.getMaxHealth() >= 80.0f;
			double bossFactor = heavyBoss ? (1.0 - kbRes * 0.65) : 1.0;

			if (horizDist > 1.0E-4) {
				double dirX = toCenter.x / horizDist;
				double dirZ = toCenter.z / horizDist;

				if (dist > PULL_CORRAL_RADIUS) {
					double speed = 0.65 * bossFactor;
					double liftY = target.onGround() ? (heavyBoss ? 0.08 : 0.16) : (heavyBoss ? 0.02 : 0.05);
					target.setDeltaMovement(dirX * speed, liftY, dirZ * speed);
					target.hurtMarked = true;
				} else {
					// Corral tightly inside 1.3b so the pack clusters neatly right at pullCenter without overshooting!
					double holdSpeed = (horizDist < 0.25) ? 0.0 : (0.15 * bossFactor);
					double holdY = target.onGround() ? 0.04 : Math.min(target.getDeltaMovement().y, 0.04);
					target.setDeltaMovement(dirX * holdSpeed, holdY, dirZ * holdSpeed);
					target.hurtMarked = true;
				}
			}
		}
	}

	/**
	 * Phase 2 — Colossus Anchor Slam (Tick 14 / 0.7s):
	 * Slams the anchor down at {@code pullCenter}, erupting 6 tall vertical ocean/cyan columns (4.5b high),
	 * dealing 15.0f armor-piercing damage (+1.5f per extra clustered target up to +6.0f, +25% in water/rain)
	 * within 4.8b, popping enemies in place (+0.42 Y), inflicting Slowness IV (3s) + Weakness II (4s) +
	 * Mining Fatigue II (4s), and granting Absorption I (+4 HP for 6s) on hit.
	 */
	private static void executeColossusAnchorSlam(ServerLevel sl, ServerPlayer player, ActiveUndertow undertow) {
		Vec3 c = undertow.pullCenter;

		undertow.item.triggerAnim(player, undertow.geoId, "anchor_controller", "slam");
		player.swing(undertow.hand, true);

		// Heavy Layered Anchor Slam Audio + Camera Shake
		sl.playSound(null, c.x, c.y + 0.5, c.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.00f, 0.50f);
		sl.playSound(null, c.x, c.y + 0.5, c.z, SoundEvents.IRON_GOLEM_DAMAGE, SoundSource.PLAYERS, 1.25f, 0.55f);
		sl.playSound(null, c.x, c.y + 0.5, c.z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 1.35f, 0.65f);

		GauntletEffectsS2CPacket.sendToNearby(
			sl, player.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
			c, 0.48f, 8, 20.0f
		);

		// Erupt 6 Tall Vertical 3D Ocean-Wave & Abyssal-Cyan Columns shooting 4.5 blocks high (ZERO floor circles!)
		for (int col = 0; col < 6; col++) {
			double angle = col * (Math.PI * 2.0 / 6.0);
			double gx = c.x + Math.cos(angle) * 2.15;
			double gz = c.z + Math.sin(angle) * 2.15;
			for (int hStep = 0; hStep <= 9; hStep++) {
				double y = c.y + 0.25 + hStep * 0.47; // Reaches +4.48 blocks high!
				double spread = 0.16 + (hStep * 0.025);
				sl.sendParticles(ParticleTypes.SPLASH, gx, y, gz, 5, spread, 0.14, spread, 0.16);
				sl.sendParticles(ParticleTypes.BUBBLE_POP, gx, y, gz, 3, spread, 0.16, spread, 0.08);
				if (hStep % 2 == 0) {
					sl.sendParticles(ParticleTypes.GLOW, gx, y, gz, 2, spread, 0.12, spread, 0.04);
				}
				if (hStep % 3 == 0) {
					sl.sendParticles(ParticleTypes.CRIT, gx, y, gz, 2, spread, 0.14, spread, 0.18);
				}
			}
		}
		// Central anchor shockwave column & explosion burst
		for (int hStep = 0; hStep <= 8; hStep++) {
			double y = c.y + 0.35 + hStep * 0.52;
			sl.sendParticles(ParticleTypes.SPLASH, c.x, y, c.z, 6, 0.35, 0.18, 0.35, 0.20);
			sl.sendParticles(ParticleTypes.GLOW, c.x, y, c.z, 3, 0.28, 0.15, 0.28, 0.06);
		}
		sl.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y + 0.9, c.z, 4, 1.05, 0.48, 1.05, 0.0);
		sl.sendParticles(ParticleTypes.CRIT, c.x, c.y + 1.0, c.z, 24, 1.35, 0.65, 1.35, 0.22);

		// Collect all valid enemies inside 4.8-block slam radius first to compute cluster bonus!
		AABB slamBox = new AABB(
			c.x - SLAM_HIT_RADIUS, c.y - 2.5, c.z - SLAM_HIT_RADIUS,
			c.x + SLAM_HIT_RADIUS, c.y + 5.0, c.z + SLAM_HIT_RADIUS
		);
		List<LivingEntity> victims = new ArrayList<>();
		for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, slamBox, e ->
			e.isAlive()
				&& !e.isSpectator()
				&& !e.getUUID().equals(player.getUUID())
				&& !e.isAlliedTo(player)
		)) {
			Vec3 tc = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			double horizDist = Math.hypot(tc.x - c.x, tc.z - c.z);
			if (horizDist <= SLAM_HIT_RADIUS + target.getBbWidth() * 0.5) {
				victims.add(target);
			}
		}

		if (victims.isEmpty()) {
			return;
		}

		// Cluster Bonus: +1.5f per enemy beyond the 1st (capped at +6.0f -> up to 21.0f base before wet multiplier!)
		float clusterBonus = Math.min(CLUSTER_BONUS_CAP, Math.max(0, victims.size() - 1) * CLUSTER_BONUS_EACH);
		float preWetDamage = SLAM_BASE_DAMAGE + clusterBonus;
		DamageSource slamSource = sl.damageSources().indirectMagic(player, player);
		boolean playerWet = player.isInWaterOrRain();

		for (LivingEntity target : victims) {
			boolean wetBoost = playerWet || target.isInWaterOrRain();
			float dmg = wetBoost ? (preWetDamage * SLAM_WET_MULTIPLIER) : preWetDamage;

			target.invulnerableTime = 0;
			target.hurt(slamSource, dmg);

			// Concussive in-place pop (+0.42 Y, zero horizontal scatter!) + Slowness IV (3s) + Weakness II (4s) + Mining Fatigue II (4s)
			target.setDeltaMovement(0.0, 0.42, 0.0);
			target.hurtMarked = true;
			target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 3));  // Slowness IV (3s)
			target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 1));           // Weakness II (4s)
			target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 80, 1));       // Mining Fatigue II (4s)

			Vec3 tc = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			sl.sendParticles(ParticleTypes.SPLASH, tc.x, tc.y, tc.z, 18, 0.45, 0.45, 0.45, 0.18);
			sl.sendParticles(ParticleTypes.CRIT, tc.x, tc.y, tc.z, 12, 0.40, 0.40, 0.40, 0.18);
			sl.sendParticles(ParticleTypes.GLOW, tc.x, tc.y, tc.z, wetBoost ? 16 : 9, 0.42, 0.42, 0.42, 0.08);
		}

		// Abyssal Bulwark: hitting >= 1 enemy grants player Absorption I (+4.0 HP for 6s / 120t)!
		player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 120, 0, true, true, true));
		sl.sendParticles(ParticleTypes.GLOW,
			player.getX(), player.getY() + 1.0, player.getZ(),
			14, 0.45, 0.60, 0.45, 0.05);
	}

	private static final class ActiveUndertow {
		private final AbyssalColossusAnchorItem item;
		private final ResourceKey<Level> dimension;
		private final InteractionHand hand;
		private final long geoId;
		private final Vec3 pullCenter;
		private int ticksElapsed = 0;

		private ActiveUndertow(
			AbyssalColossusAnchorItem item,
			ResourceKey<Level> dimension,
			InteractionHand hand,
			long geoId,
			Vec3 pullCenter
		) {
			this.item = item;
			this.dimension = dimension;
			this.hand = hand;
			this.geoId = geoId;
			this.pullCenter = pullCenter;
		}
	}

	private static Vec3 computeHorizontalLook(LivingEntity entity) {
		Vec3 look = entity.getLookAngle();
		Vec3 flatFwd = new Vec3(look.x, 0.0, look.z);
		if (flatFwd.lengthSqr() < 1.0E-4) {
			float yawRad = entity.getYRot() * Mth.DEG_TO_RAD;
			return new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		}
		return flatFwd.normalize();
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.abyssal_colossus_anchor.passive").withStyle(ChatFormatting.AQUA));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.abyssal_colossus_anchor.skill").withStyle(ChatFormatting.GOLD));
	}

	@Override
	public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
		if (clientRenderBridge != null) {
			clientRenderBridge.accept(consumer);
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "anchor_controller", 2, state -> state.setAndContinue(ANIM_IDLE))
			.triggerableAnim("undertow", ANIM_UNDERTOW)
			.triggerableAnim("slam", ANIM_SLAM));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


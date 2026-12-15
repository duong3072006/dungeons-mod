package com.chroniclekeeps.item;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.ArchonCrystalShardEntity;
import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import com.chroniclekeeps.registry.ModItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Trọng Kiếm Lăng Kính Thạch Anh ({@code chroniclekeeps:archon_prism_greatsword}) — 3D Boss Greatsword
 * dropped 100% by {@link com.chroniclekeeps.entity.AmethystArchonEntity} in Amethyst Vault.
 *
 * <ul>
 *   <li><b>Stats:</b> 2700 durability, {@code 12.5} Attack Damage ({@code +11.5} modifier), {@code 1.1} Attack Speed
 *       ({@code -2.90} modifier), {@code +1.0} block Melee Reach, {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Melee Passive — Cộng Hưởng Thạch Anh (Amethyst Resonance):</b> Strikes chime with amethyst resonance,
 *       stacking {@code +1} Resonance Mark (max {@code 4} stacks, {@code 7s} / {@code 140t}) on targets; every 3rd
 *       consecutive hit unleashes a {@code 2.5b} crystalline echo dealing {@code +2.5f} magic splash damage.</li>
 *   <li><b>Right-Click Active — Mưa Tinh Thể Vệ Thần / Archon Crystal Rain (CD 8s / 160t):</b>
 *       Locks a wall-safe, ground-snapped {@code rainCenter} {@code 6.5b} ahead and summons {@code 12} real 3D
 *       GeckoLib {@link ArchonCrystalShardEntity} spears across {@code 12} ticks (1/tick, {@code y + 6.5..8.5b},
 *       radius {@code 4.2b}, prioritizing enemies in the zone). Each shard materializes overhead ({@code 6} ticks),
 *       plunges at an oblique {@code 10°–15°} angle, impales firmly into the earth for {@code 10} ticks dealing
 *       {@code 4.5f} armor-piercing magic AoE damage ({@code 2.3b} radius, capped at {@code 15.0f} base damage per
 *       target per cast, consuming stacked Resonance marks for {@code +2.5f}/stack + {@code SLOWNESS III} 2.5s +
 *       {@code WEAKNESS I} 3s), then shatters into real amethyst cluster debris!</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaks,
 *       ZERO block/water/fire placements, ZERO floor magic circles.</li>
 * </ul>
 */
public class ArchonPrismGreatswordItem extends Item implements GeoItem {
	public static final int SKILL_COOLDOWN_TICKS       = 160;   // 8.0 seconds
	private static final int MAX_RESONANCE_STACKS      = 4;
	private static final long RESONANCE_DURATION_TICKS = 140L;  // 7.0 seconds
	private static final long COMBO_WINDOW_TICKS       = 80L;
	private static final float THIRD_HIT_ECHO_DAMAGE   = 2.5f;  // +2.5f splash magic dmg on every 3rd hit
	private static final double THIRD_HIT_ECHO_RADIUS  = 2.5;
	private static final double RAIN_FORWARD_DISTANCE  = 6.5;   // 6.5 blocks horizontally ahead
	private static final double RAIN_RADIUS            = 4.2;   // 4.2-block crystal rain zone radius
	private static final int RAIN_SHARD_COUNT          = 10;    // 10 airy pure-crystal 3D spears across 10 ticks
	private static final double RAIN_MIN_SPACING       = 1.15;  // Clean breathing room between spears
	private static final double RAIN_MIN_HEIGHT        = 6.5;   // y + 6.5 to y + 8.5 blocks above ground
	private static final double RAIN_MAX_HEIGHT_EXTRA  = 2.0;

	// Melee Passive Resonance dust colors ONLY (right-click skill uses 3D ArchonCrystalShardEntity!)
	private static final DustParticleOptions PRISM_CORE_DUST =
		new DustParticleOptions(new Vector3f(0.878f, 0.251f, 0.984f), 1.05f);
	private static final DustParticleOptions PRISM_WHITE_DUST =
		new DustParticleOptions(new Vector3f(1.000f, 0.941f, 1.000f), 0.90f);
	private static final DustParticleOptions AMETHYST_SPARK_DUST =
		new DustParticleOptions(new Vector3f(0.878f, 0.400f, 1.000f), 0.78f);

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.archon_prism_greatsword.idle");
	private static final RawAnimation ANIM_REFRACT =
		RawAnimation.begin().thenPlay("animation.archon_prism_greatsword.refract");

	// Client-only render bridge populated exclusively from ChronicleKeepsClientMod (ZERO client imports here!)
	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;

	private static final Map<UUID, ResonanceMark> RESONANCE_MARKS = new ConcurrentHashMap<>();
	private static final Map<UUID, ComboTracker> MELEE_COMBOS = new ConcurrentHashMap<>();
	private static final List<ActiveCrystalRain> ACTIVE_CRYSTAL_RAINS = new ArrayList<>();
	private static boolean serverEventsRegistered = false;
	private static int cleanupCounter = 0;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public ArchonPrismGreatswordItem() {
		super(new Item.Properties()
			.durability(2700)
			.rarity(Rarity.EPIC)
			.fireResistant()
			.attributes(createGreatswordAttributes()));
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
		ServerTickEvents.END_SERVER_TICK.register(ArchonPrismGreatswordItem::tickServerEffects);
	}

	public static ItemAttributeModifiers createGreatswordAttributes() {
		return ItemAttributeModifiers.builder()
			.add(
				Attributes.ATTACK_DAMAGE,
				new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 11.5, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ATTACK_SPEED,
				new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.90, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ENTITY_INTERACTION_RANGE,
				new AttributeModifier(ChronicleKeepsMod.id("archon_prism_greatsword_reach"), 1.0, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.PRISMATIC_AMETHYST_CORE)
			|| repairCandidate.is(ModItems.RESONANT_CRYSTAL_SHARD)
			|| repairCandidate.is(Items.AMETHYST_SHARD)
			|| repairCandidate.is(Items.GOLD_INGOT)
			|| repairCandidate.is(Items.NETHERITE_INGOT)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	@Override
	public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		if (attacker.level() instanceof ServerLevel sl) {
			long now = sl.getServer().overworld().getGameTime();
			long expiry = now + RESONANCE_DURATION_TICKS;

			// Passive — Cộng Hưởng Thạch Anh: stack +1 up to 4 Resonance stacks (7s) + crystal chime!
			ResonanceMark updated = RESONANCE_MARKS.compute(target.getUUID(), (k, prev) -> {
				int next = (prev == null || now > prev.expiryTick)
					? 1
					: Math.min(MAX_RESONANCE_STACKS, prev.stacks + 1);
				return new ResonanceMark(next, expiry);
			});

			double cx = target.getX();
			double cy = target.getY() + target.getBbHeight() * 0.55;
			double cz = target.getZ();
			float chimePitch = 1.10f + (updated.stacks - 1) * 0.10f; // 1.1f -> 1.4f scaling!
			sl.playSound(null, cx, cy, cz, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.05f, chimePitch);
			sl.sendParticles(AMETHYST_SPARK_DUST, cx, cy, cz, 5 + updated.stacks * 2, 0.36, 0.38, 0.36, 0.02);

			// Every 3rd consecutive melee hit: resonant crystal echo deals +2.5f magic splash within 2.5 blocks!
			ComboTracker combo = MELEE_COMBOS.compute(attacker.getUUID(), (k, prev) -> {
				if (prev == null || (now - prev.lastHitTick) > COMBO_WINDOW_TICKS) {
					return new ComboTracker(1, now);
				}
				int next = prev.count >= 3 ? 1 : prev.count + 1;
				return new ComboTracker(next, now);
			});

			if (combo.count == 3) {
				DamageSource echoSource = attacker instanceof Player p
					? sl.damageSources().indirectMagic(p, p)
					: sl.damageSources().magic();
				AABB echoBox = new AABB(
					cx - THIRD_HIT_ECHO_RADIUS, cy - 2.0, cz - THIRD_HIT_ECHO_RADIUS,
					cx + THIRD_HIT_ECHO_RADIUS, cy + 2.5, cz + THIRD_HIT_ECHO_RADIUS
				);
				for (LivingEntity near : sl.getEntitiesOfClass(LivingEntity.class, echoBox, e ->
					e.isAlive()
						&& !e.isSpectator()
						&& !e.getUUID().equals(attacker.getUUID())
						&& !e.isAlliedTo(attacker)
				)) {
					if (near.position().distanceTo(target.position()) <= THIRD_HIT_ECHO_RADIUS + near.getBbWidth() * 0.5) {
						near.invulnerableTime = 0;
						near.hurt(echoSource, THIRD_HIT_ECHO_DAMAGE);
						sl.sendParticles(PRISM_CORE_DUST,
							near.getX(), near.getY() + near.getBbHeight() * 0.5, near.getZ(),
							7, 0.32, 0.32, 0.32, 0.0);
					}
				}
				sl.playSound(null, cx, cy, cz, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.90f, 1.35f);
				sl.sendParticles(ParticleTypes.CRIT, cx, cy, cz, 12, 0.65, 0.45, 0.65, 0.18);
				sl.sendParticles(PRISM_WHITE_DUST, cx, cy, cz, 10, 0.70, 0.45, 0.70, 0.0);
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
			this.triggerAnim(player, geoId, "prism_controller", "refract");

			startArchonCrystalRain(sl, player, stack, usedHand);
			player.getCooldowns().addCooldown(this, SKILL_COOLDOWN_TICKS);
			player.swing(usedHand, true);
		} else {
			player.swing(usedHand, false);
		}

		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	/**
	 * Atomically consumes and returns any active {@code 1–4} Amethyst Resonance stacks on {@code targetUuid}
	 * (called by {@link ArchonCrystalShardEntity} on the first shard strike). Returns {@code 0} if absent/expired.
	 */
	public static int consumeResonanceStacks(UUID targetUuid, long now) {
		ResonanceMark mark = RESONANCE_MARKS.remove(targetUuid);
		if (mark == null || now > mark.expiryTick || mark.stacks <= 0) {
			return 0;
		}
		return Math.min(MAX_RESONANCE_STACKS, mark.stacks);
	}

	/**
	 * Starts Mưa Tinh Thể Vệ Thần (Archon Crystal Rain): locks a wall-safe, true-solid-ground-snapped
	 * {@code rainCenter} 6.5 blocks ahead, sounds the amethyst resonance chime (pitch 1.15f),
	 * spawns diagonal crystal spear #0 immediately, and queues the remaining 9 spears (10 total across
	 * 10 ticks) plunging obliquely along the player's gaze ({@code 24°–32°} ± {@code 5°}).
	 */
	private void startArchonCrystalRain(
		ServerLevel sl,
		Player player,
		ItemStack stack,
		InteractionHand hand
	) {
		Vec3 rawLook = player.getLookAngle();
		Vec3 horizForward = new Vec3(rawLook.x, 0.0, rawLook.z);
		if (horizForward.lengthSqr() < 1.0E-4) {
			horizForward = Vec3.directionFromRotation(0.0f, player.getYRot());
		}
		horizForward = horizForward.normalize();

		Vec3 rainCenter = computeRainCenter(sl, player, horizForward);

		// Opening crystalline chime cue (AMETHYST_BLOCK_RESONATE pitch 1.15f) + subtle cast shake
		sl.playSound(null, rainCenter.x, rainCenter.y + 3.0, rainCenter.z,
			SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.25f, 1.15f);
		GauntletEffectsS2CPacket.sendToNearby(
			sl, player.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
			rainCenter, 0.24f, 4, 18.0f
		);

		ActiveCrystalRain cast = new ActiveCrystalRain(
			player.getUUID(),
			sl.dimension(),
			rainCenter,
			horizForward,
			sl.random.nextDouble() * Math.PI * 2.0
		);
		// Spawn spear #0 immediately on cast tick 0; remaining 9 spawn 1/tick over ticks 1..9
		spawnNextCrystalShard(sl, player, cast);

		synchronized (ACTIVE_CRYSTAL_RAINS) {
			ACTIVE_CRYSTAL_RAINS.add(cast);
		}

		stack.hurtAndBreak(3, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
	}

	/**
	 * Resolves {@code rainCenter} 6.5 blocks horizontally ahead of the player, backing cleanly out of
	 * solid walls and snapping Y onto true solid ground (strictly skipping grass, flowers, snow, water!).
	 */
	private static Vec3 computeRainCenter(ServerLevel sl, Player player, Vec3 horizDir) {
		Vec3 eyeStart = player.getEyePosition();
		Vec3 desiredEnd = eyeStart.add(horizDir.scale(RAIN_FORWARD_DISTANCE));
		BlockHitResult wallHit = ArchonCrystalShardEntity.findFirstSolidBlockHit(sl, eyeStart, desiredEnd);

		Vec3 targetXZ;
		if (wallHit != null) {
			Vec3 hitPos = wallHit.getLocation();
			double dist = hitPos.subtract(eyeStart).horizontalDistance();
			double safeBack = Math.min(0.75, Math.max(0.0, dist - 0.5));
			targetXZ = hitPos.subtract(horizDir.scale(safeBack));
		} else {
			targetXZ = desiredEnd;
		}

		return snapToSurface(sl, targetXZ.x, player.getY(), targetXZ.z);
	}

	/** Probes TRUE solid ground height around {@code refY} (+3.5 down to -6.0), ignoring grass/flowers/water. */
	private static Vec3 snapToSurface(ServerLevel sl, double x, double refY, double z) {
		Vec3 downStart = new Vec3(x, refY + 3.5, z);
		Vec3 downEnd = new Vec3(x, refY - 6.0, z);
		BlockHitResult floorHit = ArchonCrystalShardEntity.findFirstSolidBlockHit(sl, downStart, downEnd);
		double surfaceY = (floorHit != null) ? floorHit.getLocation().y : refY;
		return new Vec3(x, surfaceY, z);
	}

	private static void tickServerEffects(MinecraftServer server) {
		// 1. Periodic expired Resonance Mark cleanup (every 40 ticks)
		if (!RESONANCE_MARKS.isEmpty()) {
			cleanupCounter++;
			if (cleanupCounter >= 40) {
				cleanupCounter = 0;
				long now = server.overworld().getGameTime();
				RESONANCE_MARKS.entrySet().removeIf(e -> now > e.getValue().expiryTick);
			}
		}

		// 2. Step all active Mưa Tinh Thể Vệ Thần (Archon Crystal Rain) casts — 1 real 3D shard/tick!
		List<ActiveCrystalRain> activeSnapshot;
		synchronized (ACTIVE_CRYSTAL_RAINS) {
			if (ACTIVE_CRYSTAL_RAINS.isEmpty()) {
				return;
			}
			activeSnapshot = new ArrayList<>(ACTIVE_CRYSTAL_RAINS);
		}

		List<ActiveCrystalRain> toRemove = null;
		for (ActiveCrystalRain cast : activeSnapshot) {
			ServerPlayer player = server.getPlayerList().getPlayer(cast.playerUuid);
			if (player == null || !player.isAlive() || !player.level().dimension().equals(cast.dimension)) {
				if (toRemove == null) {
					toRemove = new ArrayList<>();
				}
				toRemove.add(cast);
				continue;
			}

			if (cast.shardsSpawned < RAIN_SHARD_COUNT) {
				spawnNextCrystalShard(player.serverLevel(), player, cast);
			}

			if (cast.shardsSpawned >= RAIN_SHARD_COUNT) {
				if (toRemove == null) {
					toRemove = new ArrayList<>();
				}
				toRemove.add(cast);
			}
		}

		if (toRemove != null) {
			synchronized (ACTIVE_CRYSTAL_RAINS) {
				ACTIVE_CRYSTAL_RAINS.removeAll(toRemove);
			}
		}
	}

	/**
	 * Summons 1 airy, non-cluttered pure-crystal 3D {@link ArchonCrystalShardEntity} plunging diagonally
	 * along {@code cast.horizForward} ({@code 24°–32°} ± {@code 5°}) inside the {@code 4.2b} zone,
	 * enforcing {@code >= 1.15b} spacing between non-locked spears while locking priority spears onto enemies.
	 */
	private static void spawnNextCrystalShard(ServerLevel sl, Player player, ActiveCrystalRain cast) {
		int idx = cast.shardsSpawned++;
		Vec3 center = cast.rainCenter;
		double targetX = center.x;
		double targetZ = center.z;
		double refY = center.y;

		// Prioritize locking up to 3 spears cleanly onto enemies standing in the 4.2b zone
		LivingEntity lockedEnemy = null;
		if (idx == 0 || idx == 3 || idx == 6) {
			AABB scanBox = new AABB(
				center.x - RAIN_RADIUS, center.y - 2.5, center.z - RAIN_RADIUS,
				center.x + RAIN_RADIUS, center.y + 4.5, center.z + RAIN_RADIUS
			);
			List<LivingEntity> foes = sl.getEntitiesOfClass(LivingEntity.class, scanBox, e ->
				e.isAlive()
					&& !e.isSpectator()
					&& !e.getUUID().equals(player.getUUID())
					&& !e.isAlliedTo(player)
					&& (e.getX() - center.x) * (e.getX() - center.x) + (e.getZ() - center.z) * (e.getZ() - center.z)
						<= (RAIN_RADIUS + 0.4) * (RAIN_RADIUS + 0.4)
			);
			if (!foes.isEmpty()) {
				lockedEnemy = foes.get((idx / 3) % foes.size());
			}
		}

		if (lockedEnemy != null) {
			double jitterAng = sl.random.nextDouble() * Math.PI * 2.0;
			double jitterR = 0.20 + sl.random.nextDouble() * 0.35;
			targetX = lockedEnemy.getX() + Math.cos(jitterAng) * jitterR;
			targetZ = lockedEnemy.getZ() + Math.sin(jitterAng) * jitterR;
			refY = lockedEnemy.getY();
		} else {
			// Airy golden-angle distribution with minimum separation >= 1.15b so spears never clump awkwardly
			boolean foundSpaced = false;
			for (int attempt = 0; attempt < 8; attempt++) {
				int probe = idx + attempt * 3;
				double frac = ((probe % RAIN_SHARD_COUNT) + 0.5) / (double) RAIN_SHARD_COUNT;
				double radius = Math.sqrt(frac) * (RAIN_RADIUS - 0.15);
				double angle = cast.baseAngle + probe * 2.399963229728653 + attempt * 0.45;
				double cx = center.x + Math.cos(angle) * radius;
				double cz = center.z + Math.sin(angle) * radius;
				if (isFarEnoughFromPrior(cast.spawnedSpots, cx, cz, RAIN_MIN_SPACING)) {
					targetX = cx;
					targetZ = cz;
					foundSpaced = true;
					break;
				}
			}
			if (!foundSpaced) {
				double frac = (idx + 0.5) / (double) RAIN_SHARD_COUNT;
				double radius = Math.sqrt(frac) * (RAIN_RADIUS - 0.15);
				double angle = cast.baseAngle + idx * 2.399963229728653;
				targetX = center.x + Math.cos(angle) * radius;
				targetZ = center.z + Math.sin(angle) * radius;
			}
		}

		Vec3 groundTarget = snapToSurface(sl, targetX, refY, targetZ);
		cast.spawnedSpots.add(groundTarget);
		double spawnHeight = RAIN_MIN_HEIGHT + sl.random.nextDouble() * RAIN_MAX_HEIGHT_EXTRA; // y + 6.5..8.5b
		ArchonCrystalShardEntity.spawnDiagonal(sl, player, groundTarget, cast.horizForward, spawnHeight, cast.damageTotals);
	}

	private static boolean isFarEnoughFromPrior(List<Vec3> spots, double x, double z, double minDist) {
		double minSq = minDist * minDist;
		for (Vec3 s : spots) {
			double dx = s.x - x;
			double dz = s.z - z;
			if (dx * dx + dz * dz < minSq) {
				return false;
			}
		}
		return true;
	}

	private record ResonanceMark(int stacks, long expiryTick) {}
	private record ComboTracker(int count, long lastHitTick) {}

	private static final class ActiveCrystalRain {
		private final UUID playerUuid;
		private final ResourceKey<Level> dimension;
		private final Vec3 rainCenter;
		private final Vec3 horizForward;
		private final double baseAngle;
		private final Map<UUID, Float> damageTotals = new HashMap<>();
		private final List<Vec3> spawnedSpots = new ArrayList<>();
		private int shardsSpawned = 0;

		private ActiveCrystalRain(
			UUID playerUuid,
			ResourceKey<Level> dimension,
			Vec3 rainCenter,
			Vec3 horizForward,
			double baseAngle
		) {
			this.playerUuid = playerUuid;
			this.dimension = dimension;
			this.rainCenter = rainCenter;
			this.horizForward = horizForward;
			this.baseAngle = baseAngle;
		}
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.archon_prism_greatsword.passive").withStyle(ChatFormatting.LIGHT_PURPLE));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.archon_prism_greatsword.skill").withStyle(ChatFormatting.GOLD));
	}

	@Override
	public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
		if (clientRenderBridge != null) {
			clientRenderBridge.accept(consumer);
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "prism_controller", 2, state -> state.setAndContinue(ANIM_IDLE))
			.triggerableAnim("refract", ANIM_REFRACT));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


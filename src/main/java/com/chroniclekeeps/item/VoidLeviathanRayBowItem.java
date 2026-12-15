package com.chroniclekeeps.item;

import com.chroniclekeeps.entity.VoidLeviathanRayLanceArrowEntity;
import com.chroniclekeeps.entity.VoidLeviathanRayStarShardEntity;
import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import com.chroniclekeeps.registry.ModItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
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
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Trường Cung Tinh Hà Hải Quỷ ({@code chroniclekeeps:void_leviathan_ray_bow}) — 3D Boss Celestial Greatbow
 * dropped 100% by {@link com.chroniclekeeps.entity.VoidLeviathanRayEntity} in {@code void_citadel}.
 *
 * <ul>
 *   <li><b>Stats &amp; Enchantments:</b> {@code 2900} durability, {@code EPIC} rarity, {@code 0.9s} ({@code 18} ticks)
 *       full draw, inherits {@link BowItem} with full support for {@code POWER}, {@code PUNCH}, {@code FLAME},
 *       {@code INFINITY}, {@code UNBREAKING}, and {@code MENDING}.</li>
 *   <li><b>Passive — Thương Tiễn Xuyên Tinh Hà (Astral Piercing Draw, {@code >= 70%} draw):</b>
 *       Replaces regular arrows with a 3D {@link VoidLeviathanRayLanceArrowEntity} flying at {@code 3.6} b/t with
 *       zero gravity for the first {@code 24.0} blocks, piercing up to {@code 3} foes for {@code 13.0f} armor-piercing
 *       damage (scaled by {@code POWER}), inflicting <b>Astral Gravity Mark</b> ({@code SLOWNESS II} + {@code GLOWING}
 *       for {@code 4.0s}); hitting an already-marked target detonates for {@code +3.5f} Void Magic damage.</li>
 *   <li><b>Full-Charge Skill ({@code 100%} draw / {@code 18}t, independent {@code 6.5s} / {@code 130}t CD) —
 *       Sao Băng Hải Quỷ Giáng Thế (Leviathan Starfall Barrage):</b> Empowered lance arrow pierces up to {@code 5}
 *       enemies and calls down {@code 5} staggered 3D {@link VoidLeviathanRayStarShardEntity} meteors from
 *       {@code +11.0} blocks altitude ({@code 2}t apart), each exploding in a {@code 2.8}b Void shockwave
 *       ({@code 6.5f} AoE Magic damage + gentle inward gravity pull; ZERO block breaking, ZERO fire, ZERO floor circles).</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports.</li>
 * </ul>
 */
public class VoidLeviathanRayBowItem extends BowItem implements GeoItem {
	public static final int FULL_DRAW_TICKS           = 18;    // 0.90 seconds
	public static final float PASSIVE_LANCE_MIN_PULL  = 0.70f; // >= 70% draw (>= 13t)
	public static final int STARFALL_COOLDOWN_TICKS   = 130;   // 6.50 seconds (skill-only CD; never stalls normal shots!)
	public static final int ASTRAL_MARK_DURATION_TICKS = 80;   // 4.00 seconds
	public static final float LANCE_BASE_DAMAGE       = 13.0f;
	public static final float MARK_DETONATION_DAMAGE  = 3.5f;
	public static final int STARFALL_SHARD_COUNT      = 5;
	public static final int STARFALL_STAGGER_TICKS    = 2;     // 0.10 seconds between meteors
	public static final double STARFALL_SPAWN_ALTITUDE = 11.0;

	private static final DustParticleOptions READY_ASTRAL_DUST =
		new DustParticleOptions(new Vector3f(0.361f, 0.902f, 0.902f), 0.72f);

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.void_leviathan_ray_bow.idle");

	// Client-only render bridge populated exclusively from ChronicleKeepsClientMod (ZERO client imports here!)
	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;

	private static final Map<UUID, Long> STARFALL_COOLDOWN_UNTIL = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> ASTRAL_MARK_UNTIL       = new ConcurrentHashMap<>();
	private static final List<StarfallBarrageTask> ACTIVE_BARRAGES = new CopyOnWriteArrayList<>();
	private static boolean serverEventsRegistered = false;
	private static int cleanupCounter = 0;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	private static final class StarfallBarrageTask {
		final ResourceKey<Level> dimension;
		final UUID ownerUuid;
		final Vec3 center;
		final Vec3 horizForward;
		int shardsSpawned = 0;
		int nextDelayTicks = 0;

		StarfallBarrageTask(ResourceKey<Level> dimension, UUID ownerUuid, Vec3 center, Vec3 horizForward) {
			this.dimension = dimension;
			this.ownerUuid = ownerUuid;
			this.center = center;
			this.horizForward = horizForward;
		}
	}

	public VoidLeviathanRayBowItem() {
		super(new Item.Properties()
			.durability(2900)
			.rarity(Rarity.EPIC)
			.fireResistant());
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
		ServerTickEvents.END_SERVER_TICK.register(VoidLeviathanRayBowItem::tickServerEffects);
	}

	/**
	 * Checks whether {@code targetUuid} already bears an active Astral Gravity Mark, and refreshes the
	 * {@code 4.0s} ({@code 80}-tick) mark window cleanly.
	 */
	public static boolean checkAndRefreshAstralMark(UUID targetUuid, long nowTick) {
		Long prevExpiry = ASTRAL_MARK_UNTIL.put(targetUuid, nowTick + ASTRAL_MARK_DURATION_TICKS);
		return prevExpiry != null && nowTick <= prevExpiry;
	}

	/**
	 * Schedules 5 staggered 3D {@link VoidLeviathanRayStarShardEntity} meteors ({@code 2} ticks apart)
	 * descending from {@code +11.0} blocks onto {@code impactCenter}.
	 */
	public static void scheduleStarfallBarrage(
		ServerLevel sl,
		@Nullable LivingEntity owner,
		Vec3 impactCenter,
		Vec3 shotDir
	) {
		if (owner == null) {
			return;
		}
		Vec3 horiz = new Vec3(shotDir.x, 0.0, shotDir.z);
		if (horiz.lengthSqr() < 1.0E-4) {
			horiz = new Vec3(0.0, 0.0, 1.0);
		} else {
			horiz = horiz.normalize();
		}
		ACTIVE_BARRAGES.add(new StarfallBarrageTask(sl.dimension(), owner.getUUID(), impactCenter, horiz));
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.VOID_CITADEL_CRYSTAL_HEART)
			|| repairCandidate.is(ModItems.ASTRAL_LEVIATHAN_SPINE)
			|| repairCandidate.is(Items.END_CRYSTAL)
			|| repairCandidate.is(Items.AMETHYST_SHARD)
			|| repairCandidate.is(Items.NETHERITE_INGOT)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity entity) {
		return 72000;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		// Always permits smooth draw (consumes vanilla arrow if carried & no Infinity; conjures astral energy otherwise)
		player.startUsingItem(hand);
		return InteractionResultHolder.consume(stack);
	}

	@Override
	public void onUseTick(Level level, LivingEntity livingEntity, ItemStack stack, int remainingUseDuration) {
		if (level.isClientSide || !(level instanceof ServerLevel sl) || !(livingEntity instanceof Player player)) {
			return;
		}
		int elapsed = this.getUseDuration(stack, livingEntity) - remainingUseDuration;
		if (elapsed == FULL_DRAW_TICKS) {
			long now = sl.getServer().overworld().getGameTime();
			long cdUntil = STARFALL_COOLDOWN_UNTIL.getOrDefault(player.getUUID(), 0L);
			Vec3 handPos = player.getEyePosition().add(player.getLookAngle().scale(0.85)).add(0.0, -0.14, 0.0);
			if (now >= cdUntil) {
				// Full-Charge Starfall Ready Cue!
				sl.playSound(null, handPos.x, handPos.y, handPos.z,
					SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.15f, 1.55f);
				sl.playSound(null, handPos.x, handPos.y, handPos.z,
					SoundEvents.ENDER_EYE_LAUNCH, SoundSource.PLAYERS, 0.55f, 1.30f);
				sl.sendParticles(READY_ASTRAL_DUST, handPos.x, handPos.y, handPos.z, 7, 0.22, 0.22, 0.22, 0.0);
				sl.sendParticles(ParticleTypes.END_ROD, handPos.x, handPos.y, handPos.z, 4, 0.16, 0.16, 0.16, 0.02);
			} else {
				// Subtle passive peak draw glint while Starfall cools down
				sl.sendParticles(READY_ASTRAL_DUST, handPos.x, handPos.y, handPos.z, 3, 0.14, 0.14, 0.14, 0.0);
			}
		}
	}

	@Override
	public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
		if (level.isClientSide || !(level instanceof ServerLevel sl) || !(entity instanceof Player player)) {
			return;
		}

		int heldTicks = this.getUseDuration(stack, entity) - timeLeft;
		if (heldTicks < 3) {
			return;
		}

		float pullProgress = Mth.clamp(heldTicks / (float) FULL_DRAW_TICKS, 0.0f, 1.0f);

		// Read full vanilla bow enchantments cleanly on MC 1.21.1
		HolderLookup.RegistryLookup<Enchantment> enchLookup = sl.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		int powerLvl    = EnchantmentHelper.getItemEnchantmentLevel(enchLookup.getOrThrow(Enchantments.POWER), stack);
		int punchLvl    = EnchantmentHelper.getItemEnchantmentLevel(enchLookup.getOrThrow(Enchantments.PUNCH), stack);
		int flameLvl    = EnchantmentHelper.getItemEnchantmentLevel(enchLookup.getOrThrow(Enchantments.FLAME), stack);
		int infinityLvl = EnchantmentHelper.getItemEnchantmentLevel(enchLookup.getOrThrow(Enchantments.INFINITY), stack);

		// Consume 1 vanilla arrow if present in Survival without Infinity (respects INFINITY natively!)
		ItemStack ammoStack = player.getProjectile(stack);
		boolean consumedRealArrow = false;
		if (!ammoStack.isEmpty() && !player.hasInfiniteMaterials() && infinityLvl <= 0) {
			ammoStack.shrink(1);
			if (ammoStack.isEmpty()) {
				player.getInventory().removeItem(ammoStack);
			}
			consumedRealArrow = true;
		}

		Vec3 lookDir = player.getLookAngle().normalize();
		Vec3 eyePos = player.getEyePosition();
		EquipmentSlot slot = (player.getUsedItemHand() == InteractionHand.OFF_HAND)
			? EquipmentSlot.OFFHAND
			: EquipmentSlot.MAINHAND;

		if (pullProgress < PASSIVE_LANCE_MIN_PULL) {
			// Quick-tap (< 70% draw): crisp scaled vanilla arrow so partial shots feel natural & responsive
			ItemStack arrowItem = consumedRealArrow ? new ItemStack(Items.ARROW) : new ItemStack(Items.ARROW);
			Arrow arrow = new Arrow(sl, player, arrowItem, stack);
			arrow.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, Math.max(0.75f, pullProgress * 2.85f), 0.75f);
			if (powerLvl > 0) {
				arrow.setBaseDamage(arrow.getBaseDamage() + (double) powerLvl * 0.5 + 0.5);
			}
			if (flameLvl > 0) {
				arrow.igniteForSeconds(100.0f);
			}
			arrow.pickup = (consumedRealArrow && !player.hasInfiniteMaterials() && infinityLvl <= 0)
				? AbstractArrow.Pickup.ALLOWED
				: AbstractArrow.Pickup.CREATIVE_ONLY;
			sl.addFreshEntity(arrow);

			sl.playSound(null, eyePos.x, eyePos.y, eyePos.z,
				SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.0f, 1.0f + pullProgress * 0.25f);
		} else {
			long now = sl.getServer().overworld().getGameTime();
			long cdUntil = STARFALL_COOLDOWN_UNTIL.getOrDefault(player.getUUID(), 0L);
			boolean triggerStarfall = (heldTicks >= FULL_DRAW_TICKS) && (now >= cdUntil);

			float powerBonus = (powerLvl > 0) ? (powerLvl + 1) * 1.25f : 0.0f;
			float shotDamage = LANCE_BASE_DAMAGE + powerBonus;

			if (triggerStarfall) {
				STARFALL_COOLDOWN_UNTIL.put(player.getUUID(), now + STARFALL_COOLDOWN_TICKS);
			}

			VoidLeviathanRayLanceArrowEntity.spawnShot(
				sl, player, lookDir, shotDamage, punchLvl, flameLvl, triggerStarfall
			);

			if (triggerStarfall) {
				// Exact requested Starfall release soundscape: ARROW_SHOOT (0.65f) + ILLUSIONER_CAST_SPELL (1.35f)
				sl.playSound(null, eyePos.x, eyePos.y, eyePos.z,
					SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.25f, 0.65f);
				sl.playSound(null, eyePos.x, eyePos.y, eyePos.z,
					SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 1.05f, 1.35f);
				GauntletEffectsS2CPacket.sendToNearby(
					sl, player.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
					eyePos.add(lookDir.scale(2.0)), 0.24f, 4, 16.0f
				);
				sl.sendParticles(ParticleTypes.END_ROD, eyePos.x + lookDir.x * 0.8, eyePos.y - 0.1 + lookDir.y * 0.8, eyePos.z + lookDir.z * 0.8,
					8, 0.22, 0.22, 0.22, 0.04);
			} else {
				// Passive Astral Piercing Draw release SFX
				sl.playSound(null, eyePos.x, eyePos.y, eyePos.z,
					SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.15f, 0.85f);
				sl.playSound(null, eyePos.x, eyePos.y, eyePos.z,
					SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.65f, 1.35f);
			}
		}

		stack.hurtAndBreak(1, player, slot);
	}

	private static void tickServerEffects(MinecraftServer server) {
		// 1. Staggered 5-shard 3D Starfall meteor barrage manager (2 ticks = 0.1s apart per shard)
		if (!ACTIVE_BARRAGES.isEmpty()) {
			Iterator<StarfallBarrageTask> it = ACTIVE_BARRAGES.iterator();
			while (it.hasNext()) {
				StarfallBarrageTask task = it.next();
				ServerLevel sl = server.getLevel(task.dimension);
				if (sl == null) {
					ACTIVE_BARRAGES.remove(task);
					continue;
				}
				if (task.nextDelayTicks > 0) {
					task.nextDelayTicks--;
					continue;
				}
				int idx = task.shardsSpawned;
				Vec3 targetPt;
				if (idx == 0) {
					// First meteor strikes dead-on the primary impact center
					targetPt = task.center;
				} else {
					// Remaining 4 meteors ring tightly around target center (radius 1.45..2.35b)
					double angle = (idx - 1) * (Math.PI * 0.5) + (sl.random.nextDouble() - 0.5) * 0.45;
					double rad = 1.45 + sl.random.nextDouble() * 0.90;
					targetPt = task.center.add(Math.cos(angle) * rad, 0.0, Math.sin(angle) * rad);
				}

				VoidLeviathanRayStarShardEntity.spawnMeteor(
					sl, task.ownerUuid, targetPt, task.horizForward, STARFALL_SPAWN_ALTITUDE
				);

				task.shardsSpawned++;
				if (task.shardsSpawned >= STARFALL_SHARD_COUNT) {
					ACTIVE_BARRAGES.remove(task);
				} else {
					task.nextDelayTicks = STARFALL_STAGGER_TICKS;
				}
			}
		}

		// 2. Periodic hygiene pruning expired cooldown & Astral Gravity Mark timestamps
		cleanupCounter++;
		if (cleanupCounter >= 100) {
			cleanupCounter = 0;
			long now = server.overworld().getGameTime();
			STARFALL_COOLDOWN_UNTIL.entrySet().removeIf(e -> now > e.getValue());
			ASTRAL_MARK_UNTIL.entrySet().removeIf(e -> now > e.getValue());
		}
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.void_leviathan_ray_bow.passive").withStyle(ChatFormatting.AQUA));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.void_leviathan_ray_bow.skill").withStyle(ChatFormatting.LIGHT_PURPLE));
	}

	@Override
	public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
		if (clientRenderBridge != null) {
			clientRenderBridge.accept(consumer);
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "void_greatbow_controller", 2, state -> state.setAndContinue(ANIM_IDLE)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


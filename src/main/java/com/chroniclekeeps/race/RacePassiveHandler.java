package com.chroniclekeeps.race;

import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Central gameplay & lifecycle coordinator for all 11 pure-physical Races.
 */
public final class RacePassiveHandler {
	private static final Set<Item> RAW_MEAT_ITEMS = Set.of(
		Items.BEEF, Items.PORKCHOP, Items.MUTTON, Items.CHICKEN, Items.RABBIT,
		Items.COD, Items.SALMON, Items.TROPICAL_FISH, Items.PUFFERFISH,
		Items.ROTTEN_FLESH, Items.SPIDER_EYE
	);

	private static final Set<Item> COOKED_MEAT_ITEMS = Set.of(
		Items.COOKED_BEEF, Items.COOKED_PORKCHOP, Items.COOKED_MUTTON,
		Items.COOKED_CHICKEN, Items.COOKED_RABBIT, Items.COOKED_COD,
		Items.COOKED_SALMON, Items.RABBIT_STEW
	);

	private static final EquipmentSlot[] ARMOR_SLOTS = {
		EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
	};
	private static final DustParticleOptions BLEED_PARTICLE = new DustParticleOptions(new Vector3f(0.75F, 0.05F, 0.08F), 1.0F);

	private static final class BleedEntry {
		final ServerLevel level;
		int ticksLeft;
		int tickCounter;

		BleedEntry(ServerLevel level, int ticksLeft) {
			this.level = level;
			this.ticksLeft = ticksLeft;
		}
	}

	private static final class HitStreak {
		UUID lastTarget;
		long lastHitTick;
	}

	private static final Map<UUID, BleedEntry> BLEEDING_ENTITIES = new ConcurrentHashMap<>();
	private static final Map<UUID, HitStreak> BEASTKIN_STREAKS = new ConcurrentHashMap<>();
	private static final ThreadLocal<Boolean> APPLYING_BLEED = ThreadLocal.withInitial(() -> Boolean.FALSE);

	private RacePassiveHandler() {
	}

	public static void registerEvents() {
		// 1. Player Join: open single-race Roulette UI if NONE, otherwise reapply & sync
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.player;
			server.execute(() -> {
				PlayerRaceData data = ModAttachments.getData(player);
				if (data.race() == RaceType.NONE) {
					RaceNetworking.openRouletteForPlayer(player);
				} else {
					RaceAttributeHandler.applyRaceAttributes(player, data.race(), false);
					enforceAvianArmor(player);
					RaceNetworking.syncToClient(player);
				}
			});
		});

		// 2. Player Respawn / Dimension Copy: preserve data, cleanly reapply race attributes & clamp HP
		ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
			PlayerRaceData data = ModAttachments.getData(oldPlayer);
			ModAttachments.setData(newPlayer, data);
			RaceAttributeHandler.applyRaceAttributes(newPlayer, data.race(), false);
		});

		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			PlayerRaceData data = ModAttachments.getData(newPlayer);
			RaceAttributeHandler.applyRaceAttributes(newPlayer, data.race(), true);
			enforceAvianArmor(newPlayer);
			RaceNetworking.syncToClient(newPlayer);
			if (data.race() == RaceType.NONE) {
				RaceNetworking.openRouletteForPlayer(newPlayer);
			}
		});

		// 3. Player Disconnect: prune temporary streak map cleanly
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
			BEASTKIN_STREAKS.remove(handler.player.getUUID())
		);

		// 4. Server Tick: periodic race passives, environmental effects, armor enforcement & bleed DoT
		ServerTickEvents.END_SERVER_TICK.register(RacePassiveHandler::onServerTick);
	}

	private static void onServerTick(MinecraftServer server) {
		long gameTime = server.overworld().getGameTime();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!player.isAlive()) continue;
			tickPlayerRace(player, gameTime);
		}
		if (!BLEEDING_ENTITIES.isEmpty() && (gameTime % 5 == 0)) {
			tickBleedingEntities();
		}
	}

	private static void tickPlayerRace(ServerPlayer player, long gameTime) {
		RaceType race = ModAttachments.getRace(player);
		if (race == RaceType.NONE) return;

		// Infinite underwater breathing for Undead & Lizardfolk
		if ((race == RaceType.UNDEAD || race == RaceType.LIZARDFOLK) && player.getAirSupply() < player.getMaxAirSupply()) {
			player.setAirSupply(player.getMaxAirSupply());
		}

		// Avian armor safety sweep every 4 ticks (ArmorItemMixin & ArmorSlotMixin already block direct equip immediately)
		if (race == RaceType.AVIAN && ((gameTime + player.getId()) & 3) == 0) {
			enforceAvianArmor(player);
		}

		// Periodic environmental/conditional checks every 10 ticks (0.5s — halves biome/skylight queries with zero UX lag)
		if ((gameTime + player.getId()) % 10 != 0) {
			return;
		}

		RaceAttributeHandler.refreshConditionalAttributes(player, race);

		switch (race) {
			case ELF -> {
				// Natural particle-free Night Vision
				MobEffectInstance existing = player.getEffect(MobEffects.NIGHT_VISION);
				if (existing == null || existing.getDuration() < 240) {
					player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 340, 0, true, false, false));
				}
			}
			case UNDEAD -> {
				// Direct daytime sunlight without a helmet -> Weakness
				if (isUndeadExposedToSunlight(player)) {
					player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0, true, false, true));
				}
			}
			case LIZARDFOLK -> {
				// Clear underwater vision when submerged
				if (player.isUnderWater()) {
					MobEffectInstance existing = player.getEffect(MobEffects.NIGHT_VISION);
					if (existing == null || existing.getDuration() < 220) {
						player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, true, false, false));
					}
				} else {
					MobEffectInstance existing = player.getEffect(MobEffects.NIGHT_VISION);
					// Only clear the short ambient underwater vision granted by Lizardfolk (never wipe real Night Vision potions)
					if (existing != null && existing.isAmbient() && !existing.isVisible() && existing.getDuration() <= 260) {
						player.removeEffect(MobEffects.NIGHT_VISION);
					}
				}
			}
			default -> {}
		}
	}

	private static void tickBleedingEntities() {
		if (BLEEDING_ENTITIES.isEmpty()) return;
		Iterator<Map.Entry<UUID, BleedEntry>> it = BLEEDING_ENTITIES.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, BleedEntry> e = it.next();
			BleedEntry bleed = e.getValue();
			Entity entity = bleed.level.getEntity(e.getKey());
			if (!(entity instanceof LivingEntity living) || !living.isAlive()) {
				it.remove();
				continue;
			}
			bleed.ticksLeft -= 5;
			bleed.tickCounter += 5;
			if (bleed.tickCounter % 15 == 0) {
				APPLYING_BLEED.set(Boolean.TRUE);
				try {
					living.hurt(living.damageSources().generic(), 1.0F);
					bleed.level.sendParticles(BLEED_PARTICLE,
						living.getX(), living.getY() + living.getBbHeight() * 0.5, living.getZ(),
						6, 0.25, 0.3, 0.25, 0.02);
				} finally {
					APPLYING_BLEED.set(Boolean.FALSE);
				}
			}
			if (bleed.ticksLeft <= 0) {
				it.remove();
			}
		}
	}

	public static boolean isApplyingBleed() {
		return Boolean.TRUE.equals(APPLYING_BLEED.get());
	}

	/**
	 * Immediately clears stale per-player passive timers & race-granted ambient effects whenever a player switches races.
	 * Preserves real player-brewed potions (only strips short particle-free ambient race effects).
	 */
	public static void onRaceChanged(ServerPlayer player, RaceType oldRace, RaceType newRace) {
		if (player == null || oldRace == newRace) {
			return;
		}
		BEASTKIN_STREAKS.remove(player.getUUID());
		player.fallDistance = 0.0F;

		if (oldRace == RaceType.ELF || oldRace == RaceType.LIZARDFOLK) {
			MobEffectInstance nv = player.getEffect(MobEffects.NIGHT_VISION);
			if (nv != null && nv.isAmbient() && !nv.isVisible() && nv.getDuration() <= 360) {
				player.removeEffect(MobEffects.NIGHT_VISION);
			}
		}
		if (oldRace == RaceType.UNDEAD) {
			MobEffectInstance weak = player.getEffect(MobEffects.WEAKNESS);
			if (weak != null && weak.isAmbient() && !weak.isVisible() && weak.getDuration() <= 60) {
				player.removeEffect(MobEffects.WEAKNESS);
			}
		}
	}

	// =========================================================================
	// MELEE DAMAGE & ON-HIT PASSIVES
	// =========================================================================

	public static float modifyMeleeDamage(Player attacker, Entity targetEntity, float damage) {
		RaceType race = ModAttachments.getRace(attacker);
		if (race == RaceType.NONE) return damage;

		ItemStack weapon = attacker.getMainHandItem();
		float result = damage;

		switch (race) {
			case DWARF -> {
				if (weapon.getItem() instanceof AxeItem || weapon.getItem() instanceof MaceItem) {
					result *= 1.10F;
				}
			}
			case ORC -> {
				// Berserk: linear increase as HP drops, up to +25% at <= 30% HP
				float maxHp = Math.max(1.0F, attacker.getMaxHealth());
				float hpPct = attacker.getHealth() / maxHp;
				float ratio = Math.clamp((1.0F - hpPct) / 0.70F, 0.0F, 1.0F);
				result *= (1.0F + 0.25F * ratio);
			}
			case BEASTKIN -> {
				// Full Moon outdoors at night in Overworld: +20% melee damage
				if (isBeastkinFullMoonActive(attacker)) {
					result *= 1.20F;
				}
			}
			case LIZARDFOLK -> {
				boolean holdingTrident = weapon.getItem() instanceof TridentItem;
				boolean inWaterOrRain = attacker.isInWaterRainOrBubble();
				if (holdingTrident || inWaterOrRain) {
					result *= 1.15F;
				}
			}
			case ANGEL -> {
				if (targetEntity.getType().is(EntityTypeTags.UNDEAD)) {
					result *= 1.15F;
				}
				if (attacker.fallDistance > 1.5F) {
					result *= 1.20F;
				}
				if (isAngelWeakenedEnvironment(attacker)) {
					result *= 0.90F;
				}
			}
			case GOBLIN -> {
				// Backstab: dot product between attacker look & target look > 0.35 (both facing same direction = attacking from behind!)
				if (targetEntity instanceof LivingEntity target && isBackstab(attacker, target)) {
					result *= 1.35F;
					if (attacker.level() instanceof ServerLevel sl) {
						sl.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + target.getBbHeight() * 0.65, target.getZ(),
							8, 0.25, 0.25, 0.25, 0.12);
						sl.playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.9F, 1.35F);
					}
				}
			}
			default -> {}
		}

		return result;
	}

	/** Invoked server-side when a player's melee attack actually lands damage on a LivingEntity. */
	public static void onMeleeHitLanded(Player attacker, LivingEntity target, boolean wasCritical, boolean wasHeavySwing) {
		if (attacker.level().isClientSide() || !(attacker.level() instanceof ServerLevel sl)) return;
		if (isApplyingBleed()) return;

		RaceType race = ModAttachments.getRace(attacker);
		if (race == RaceType.BEASTKIN) {
			long now = sl.getGameTime();
			HitStreak streak = BEASTKIN_STREAKS.computeIfAbsent(attacker.getUUID(), k -> new HitStreak());
			boolean consecutive = target.getUUID().equals(streak.lastTarget) && (now - streak.lastHitTick) <= 60;
			streak.lastTarget = target.getUUID();
			streak.lastHitTick = now;

			// Consecutive hits have 25% chance to inflict 3-second (60 tick) bleeding DoT
			if (consecutive && attacker.getRandom().nextFloat() < 0.25F) {
				BLEEDING_ENTITIES.put(target.getUUID(), new BleedEntry(sl, 60));
				sl.sendParticles(BLEED_PARTICLE, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
					10, 0.3, 0.3, 0.3, 0.04);
			}
		} else if (race == RaceType.DRAGONBORN) {
			// Critical or heavy strike: 30% chance to knock back nearby mobs
			if ((wasCritical || wasHeavySwing) && attacker.getRandom().nextFloat() < 0.30F) {
				AABB area = target.getBoundingBox().inflate(3.5, 1.5, 3.5);
				List<LivingEntity> nearby = sl.getEntitiesOfClass(LivingEntity.class, area,
					e -> e != attacker && e.isAlive() && !e.isAlliedTo(attacker));
				for (LivingEntity mob : nearby) {
					double dx = mob.getX() - attacker.getX();
					double dz = mob.getZ() - attacker.getZ();
					double dist = Math.max(0.05, Math.hypot(dx, dz));
					mob.knockback(0.75, -dx / dist, -dz / dist);
					mob.hurtMarked = true;
				}
				sl.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY() + 0.9, target.getZ(), 3, 0.6, 0.2, 0.6, 0.0);
				sl.playSound(null, target.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 0.55F, 1.35F);
			}
		}
	}

	private static boolean isBackstab(Player attacker, LivingEntity target) {
		Vec3 aLook = attacker.getLookAngle();
		Vec3 tLook = target.getLookAngle();
		double ax = aLook.x, az = aLook.z;
		double tx = tLook.x, tz = tLook.z;
		double aLen = Math.hypot(ax, az);
		double tLen = Math.hypot(tx, tz);
		if (aLen < 1e-4 || tLen < 1e-4) return false;
		double dot = (ax * tx + az * tz) / (aLen * tLen);
		// Also verify attacker is physically behind target's facing vector
		Vec3 toAttacker = attacker.position().subtract(target.position());
		double toLen = Math.hypot(toAttacker.x, toAttacker.z);
		double behindDot = (toLen < 1e-4) ? 0.0 : (toAttacker.x * tx + toAttacker.z * tz) / (toLen * tLen);
		return dot > 0.35 && behindDot < -0.15;
	}

	// =========================================================================
	// ENVIRONMENTAL & ARMOR CHECKS
	// =========================================================================

	public static boolean isBeastkinFullMoonActive(Player player) {
		Level level = player.level();
		if (level.dimension() != Level.OVERWORLD) return false;
		if (!level.isNight()) return false;
		if (level.getMoonPhase() != 0) return false;
		return level.canSeeSky(player.blockPosition());
	}

	public static boolean isLizardfolkColdOrNether(Player player) {
		Level level = player.level();
		if (level.dimension() == Level.NETHER) return true;
		Holder<Biome> biome = level.getBiome(player.blockPosition());
		return biome.value().getBaseTemperature() < 0.15F;
	}

	public static boolean isAngelWeakenedEnvironment(Player player) {
		return player.getY() < 0.0 || player.level().dimension() == Level.NETHER;
	}

	public static boolean isAngelDaytimeOutdoors(Player player) {
		Level level = player.level();
		return level.dimension() == Level.OVERWORLD && level.isDay() && level.canSeeSky(player.blockPosition());
	}

	public static boolean isUndeadExposedToSunlight(Player player) {
		Level level = player.level();
		if (level.dimension() != Level.OVERWORLD || !level.isDay() || level.isRaining()) return false;
		if (player.isInWaterRainOrBubble()) return false;
		if (!player.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) return false;
		BlockPos eyePos = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
		return level.canSeeSky(eyePos);
	}

	/** Elf heavy armor: Diamond or Netherite (or modded armor with toughness >= 2.0). */
	public static boolean isHeavyArmorForElf(ItemStack stack) {
		if (stack.isEmpty() || !(stack.getItem() instanceof ArmorItem armor)) return false;
		Holder<ArmorMaterial> mat = armor.getMaterial();
		if (mat.is(ArmorMaterials.DIAMOND) || mat.is(ArmorMaterials.NETHERITE)) return true;
		return armor.getToughness() >= 2.0F;
	}

	public static boolean isWearingHeavyArmorForElf(Player player) {
		for (ItemStack armor : player.getArmorSlots()) {
			if (isHeavyArmorForElf(armor)) return true;
		}
		return false;
	}

	/**
	 * Iron or stronger armor (blocks Iron, Diamond, Netherite, or modded armor of Iron-tier protection or above).
	 * Explicitly permits Leather, Chainmail, Gold, Turtle Shell, and non-armor wearables (Elytra, Pumpkin).
	 */
	public static boolean isIronOrBetterArmor(ItemStack stack) {
		if (stack.isEmpty() || !(stack.getItem() instanceof ArmorItem armor)) return false;
		Holder<ArmorMaterial> mat = armor.getMaterial();
		if (mat.is(ArmorMaterials.LEATHER) || mat.is(ArmorMaterials.CHAIN) || mat.is(ArmorMaterials.GOLD) || mat.is(ArmorMaterials.TURTLE)) {
			return false;
		}
		if (mat.is(ArmorMaterials.IRON) || mat.is(ArmorMaterials.DIAMOND) || mat.is(ArmorMaterials.NETHERITE)) {
			return true;
		}
		// Fallback for custom/modded armors: compare defense vs Iron per slot (Helmet>=2, Chest>=6, Legs>=5, Boots>=2) or toughness > 0
		if (armor.getToughness() > 0.0F) return true;
		int def = armor.getDefense();
		return switch (armor.getType()) {
			case HELMET -> def >= 2;
			case CHESTPLATE -> def >= 6;
			case LEGGINGS -> def >= 5;
			case BOOTS -> def >= 2;
			default -> def >= 5;
		};
	}

	public static boolean isWearingIronOrBetterArmor(Player player) {
		for (ItemStack armor : player.getArmorSlots()) {
			if (isIronOrBetterArmor(armor)) return true;
		}
		return false;
	}

	/** Immediately strips any forbidden Iron+ armor from an Avian player back into inventory (or drops safely). */
	public static void enforceAvianArmor(Player player) {
		if (player.level().isClientSide() || ModAttachments.getRace(player) != RaceType.AVIAN) return;
		boolean stripped = false;
		for (EquipmentSlot slot : ARMOR_SLOTS) {
			ItemStack stack = player.getItemBySlot(slot);
			if (isIronOrBetterArmor(stack)) {
				ItemStack removed = stack.copy();
				player.setItemSlot(slot, ItemStack.EMPTY);
				if (!player.getInventory().add(removed)) {
					player.drop(removed, false);
				}
				stripped = true;
			}
		}
		if (stripped) {
			player.displayClientMessage(Component.translatable("message.chroniclekeeps.avian_armor_blocked").withStyle(ChatFormatting.RED), true);
			player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.PLAYERS, 0.7F, 0.6F);
		}
	}

	// =========================================================================
	// FOOD CLASSIFICATION HELPERS
	// =========================================================================

	public static boolean isRawOrRottenMeat(ItemStack stack) {
		if (stack.isEmpty()) return false;
		return RAW_MEAT_ITEMS.contains(stack.getItem());
	}

	public static boolean isCookedMeat(ItemStack stack) {
		if (stack.isEmpty()) return false;
		return COOKED_MEAT_ITEMS.contains(stack.getItem());
	}

	public static boolean isAnyMeat(ItemStack stack) {
		if (stack.isEmpty()) return false;
		return RAW_MEAT_ITEMS.contains(stack.getItem())
			|| COOKED_MEAT_ITEMS.contains(stack.getItem())
			|| stack.is(ItemTags.MEAT)
			|| stack.is(ItemTags.FISHES);
	}
}

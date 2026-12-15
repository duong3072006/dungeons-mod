package com.chroniclekeeps.item;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.CryptMawSoulHoundEntity;
import com.chroniclekeeps.entity.FoundryMagmaWyrmWhipArcEntity;
import com.chroniclekeeps.registry.ModItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Nhuyễn Kiếm Long Trùng Bazan ({@code chroniclekeeps:foundry_magma_wyrm_whipblade}) — 3D Boss Segmented
 * Whipblade dropped by {@link com.chroniclekeeps.entity.FoundryMagmaWyrmEntity} in Basalt Foundry.
 *
 * <ul>
 *   <li><b>Stats ({@link SwordItem} — full sweeping &amp; melee weapon enchantments):</b>
 *       {@code 2800} durability, {@code 12.0} Attack Damage ({@code +11.0} modifier),
 *       {@code 1.25} Attack Speed ({@code -2.75} modifier), {@code +0.75} block whipblade reach,
 *       {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Melee Passive — Xích Nhiệt Bazan (Molten Spine):</b> Directly ignites target for {@code 3s}
 *       (ZERO {@code Blocks.FIRE} placed!). Every {@code 3rd} consecutive hit OR striking an already-burning
 *       enemy erupts a {@code 2.2}-block aerial thermal burst dealing {@code +3.0f} bonus fire damage
 *       with {@code LAVA} + {@code FLAME} sparks ({@code 1.5s} internal CD).</li>
 *   <li><b>Right-Click Active — Quất Xích Long Trùng / Wyrm-Spine Whip Lash (CD {@code 8.0s} / {@code 160t}):</b>
 *       Lashes out a horizontal 6-segment 3D basalt-chain whip ({@link FoundryMagmaWyrmWhipArcEntity}) across
 *       a {@code 115°} arc up to {@code 8.0} blocks: deals {@code 14.5f} slash+fire damage ({@code +3.5f} thermal
 *       detonation vs burning foes), ignites {@code 4s}, yanks enemies to {@code ~2.8b} ahead ({@code 50%} reduced
 *       pull vs high-KB-resist Bosses), and inflicts {@code SLOWNESS II} ({@code 2.0s}).</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaks,
 *       ZERO fire placement, ZERO floor magic circles.</li>
 * </ul>
 */
public class FoundryMagmaWyrmWhipbladeItem extends SwordItem implements GeoItem {
	public static final int SKILL_COOLDOWN_TICKS       = 160;  // 8.0 seconds
	private static final long PASSIVE_PROC_COOLDOWN    = 30L;  // 1.5s internal passive CD
	private static final long COMBO_RESET_TICKS        = 100L; // 5.0s combo window
	private static final float PASSIVE_IGNITE_SECONDS  = 3.0f; // Direct entity burn (ZERO Blocks.FIRE!)
	private static final float PASSIVE_BLAST_DAMAGE    = 3.0f; // +3.0f bonus fire splash
	private static final double PASSIVE_BLAST_RADIUS   = 2.2;  // 2.2-block thermal pulse

	public static final String CTRL_IDLE               = "idle_controller";
	public static final String CTRL_ACTION             = "action_controller";
	public static final String TRIGGER_SWING           = "swing";
	public static final String TRIGGER_CAST            = "cast";

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.foundry_magma_wyrm_whipblade.idle");
	private static final RawAnimation ANIM_ATTACK_SWING =
		RawAnimation.begin().thenPlay("animation.foundry_magma_wyrm_whipblade.attack_swing");
	private static final RawAnimation ANIM_WHIP_CAST =
		RawAnimation.begin().thenPlay("animation.foundry_magma_wyrm_whipblade.whip_cast");

	// Client-only render bridge populated exclusively from ChronicleKeepsClientMod (ZERO client imports here!)
	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;

	private static final Map<UUID, Long> PASSIVE_NEXT_READY_TICK = new ConcurrentHashMap<>();
	private static final Map<UUID, Integer> COMBO_HIT_COUNT      = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> COMBO_LAST_HIT_TICK     = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> LAST_SWING_ANIM_TICK    = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> LAST_CAST_ANIM_TICK     = new ConcurrentHashMap<>();
	private static boolean serverEventsRegistered = false;
	private static int cleanupCounter = 0;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public FoundryMagmaWyrmWhipbladeItem() {
		super(
			Tiers.NETHERITE,
			new Item.Properties()
				.durability(2800)
				.rarity(Rarity.EPIC)
				.fireResistant()
				.attributes(createWhipbladeAttributes())
		);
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
		ServerTickEvents.END_SERVER_TICK.register(FoundryMagmaWyrmWhipbladeItem::tickServerCleanup);
	}

	private static void tickServerCleanup(MinecraftServer server) {
		if (++cleanupCounter < 200) {
			return;
		}
		cleanupCounter = 0;
		long now = server.overworld().getGameTime();
		PASSIVE_NEXT_READY_TICK.entrySet().removeIf(e -> now > e.getValue() + 200L);
		COMBO_LAST_HIT_TICK.entrySet().removeIf(e -> {
			if (now > e.getValue() + 200L) {
				COMBO_HIT_COUNT.remove(e.getKey());
				return true;
			}
			return false;
		});
		LAST_SWING_ANIM_TICK.entrySet().removeIf(e -> now > e.getValue() + 200L);
		LAST_CAST_ANIM_TICK.entrySet().removeIf(e -> now > e.getValue() + 200L);
	}

	public static ItemAttributeModifiers createWhipbladeAttributes() {
		return ItemAttributeModifiers.builder()
			.add(
				Attributes.ATTACK_DAMAGE,
				new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 11.0, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ATTACK_SPEED,
				new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.75, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ENTITY_INTERACTION_RANGE,
				new AttributeModifier(ChronicleKeepsMod.id("foundry_magma_wyrm_whipblade_reach"), 0.75, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.FOUNDRY_FURNACE_CORE)
			|| repairCandidate.is(ModItems.MOLTEN_DRILL_MANDIBLE)
			|| repairCandidate.is(Items.NETHERITE_INGOT)
			|| repairCandidate.is(Items.COPPER_INGOT)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	/**
	 * Synchronizes the segmented whip-extension {@code attack_swing} animation across F1 and F5 for both
	 * air-swings and entity hits (called server-side from {@link #hurtEnemy} and
	 * {@link com.chroniclekeeps.mixin.LivingEntityMixin}).
	 */
	public void triggerAttackSwing(ServerLevel sl, LivingEntity wielder, ItemStack stack) {
		long now = sl.getServer().overworld().getGameTime();
		UUID uid = wielder.getUUID();
		Long lastCast = LAST_CAST_ANIM_TICK.get(uid);
		if (lastCast != null && now - lastCast <= 5L) {
			return;
		}
		Long lastSwing = LAST_SWING_ANIM_TICK.get(uid);
		if (lastSwing != null && now - lastSwing < 3L) {
			return;
		}
		LAST_SWING_ANIM_TICK.put(uid, now);

		long instanceId = GeoItem.getOrAssignId(stack, sl);
		this.stopTriggeredAnim(wielder, instanceId, CTRL_ACTION, null);
		this.triggerAnim(wielder, instanceId, CTRL_ACTION, TRIGGER_SWING);
	}

	@Override
	public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
		if (!level.isClientSide && level instanceof ServerLevel sl) {
			boolean isHeld = isSelected
				|| (entity instanceof LivingEntity living && living.getOffhandItem() == stack);
			if (isHeld && GeoItem.getId(stack) == Long.MAX_VALUE) {
				GeoItem.getOrAssignId(stack, sl);
			}
		}
	}

	@Override
	public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		if (attacker.level() instanceof ServerLevel sl) {
			this.triggerAttackSwing(sl, attacker, stack);

			long now = sl.getServer().overworld().getGameTime();
			UUID uid = attacker.getUUID();

			// Capture burning state BEFORE refreshing 3s entity-only ignition (ZERO Blocks.FIRE!)
			boolean wasBurning = target.isOnFire();
			target.igniteForSeconds(PASSIVE_IGNITE_SECONDS);

			// Update 3-hit consecutive combo counter
			Long lastHit = COMBO_LAST_HIT_TICK.get(uid);
			int hits = (lastHit != null && now - lastHit <= COMBO_RESET_TICKS)
				? COMBO_HIT_COUNT.getOrDefault(uid, 0) + 1
				: 1;
			COMBO_LAST_HIT_TICK.put(uid, now);
			COMBO_HIT_COUNT.put(uid, hits);

			double tx = target.getX();
			double ty = target.getY() + target.getBbHeight() * 0.55;
			double tz = target.getZ();
			sl.sendParticles(ParticleTypes.FLAME, tx, ty, tz, 4, 0.24, 0.22, 0.24, 0.04);

			// Passive — Xích Nhiệt Bazan: 3rd hit OR striking burning enemy erupts 2.2b thermal burst (+3.0f fire DMG, 1.5s CD)
			if (hits >= 3 || wasBurning) {
				Long readyAt = PASSIVE_NEXT_READY_TICK.get(uid);
				if (readyAt == null || now >= readyAt) {
					PASSIVE_NEXT_READY_TICK.put(uid, now + PASSIVE_PROC_COOLDOWN);
					if (hits >= 3) {
						COMBO_HIT_COUNT.put(uid, 0);
					}

					AABB burstBox = AABB.ofSize(target.position().add(0.0, target.getBbHeight() * 0.5, 0.0),
						PASSIVE_BLAST_RADIUS * 2.0, PASSIVE_BLAST_RADIUS * 1.6, PASSIVE_BLAST_RADIUS * 2.0);
					List<LivingEntity> splashTargets = sl.getEntitiesOfClass(
						LivingEntity.class,
						burstBox,
						e -> isValidSplashTarget(e, attacker)
							&& e.distanceToSqr(target) <= PASSIVE_BLAST_RADIUS * PASSIVE_BLAST_RADIUS + 0.5
					);
					for (LivingEntity victim : splashTargets) {
						int prevInvuln = victim.invulnerableTime;
						victim.invulnerableTime = 0;
						victim.hurt(sl.damageSources().indirectMagic(attacker, attacker), PASSIVE_BLAST_DAMAGE);
						victim.invulnerableTime = Math.max(victim.invulnerableTime, prevInvuln);
						victim.igniteForSeconds(2.0f);
					}

					sl.sendParticles(ParticleTypes.LAVA, tx, ty, tz, 7, 0.45, 0.32, 0.45, 0.06);
					sl.sendParticles(ParticleTypes.FLAME, tx, ty, tz, 12, 0.55, 0.35, 0.55, 0.08);
					sl.playSound(null, tx, ty, tz, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.72f, 1.15f);
				}
			}
		}
		return super.hurtEnemy(stack, target, attacker);
	}

	private static boolean isValidSplashTarget(LivingEntity target, LivingEntity attacker) {
		if (!target.isAlive() || target == attacker) {
			return false;
		}
		if (target instanceof Player p && (p.isCreative() || p.isSpectator())) {
			return false;
		}
		if (attacker.isAlliedTo(target)) {
			return false;
		}
		if (target instanceof OwnableEntity ownable && attacker.getUUID().equals(ownable.getOwnerUUID())) {
			return false;
		}
		return !(target instanceof CryptMawSoulHoundEntity);
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.getCooldowns().isOnCooldown(this)) {
			return InteractionResultHolder.pass(stack);
		}

		if (level instanceof ServerLevel sl) {
			player.getCooldowns().addCooldown(this, SKILL_COOLDOWN_TICKS);

			// Trigger dramatic segmented whip_cast animation on held whipblade
			LAST_CAST_ANIM_TICK.put(player.getUUID(), sl.getServer().overworld().getGameTime());
			long instanceId = GeoItem.getOrAssignId(stack, sl);
			this.stopTriggeredAnim(player, instanceId, CTRL_ACTION, null);
			this.triggerAnim(player, instanceId, CTRL_ACTION, TRIGGER_CAST);

			// Spawn sweeping 3D 6-segment Basalt & Molten-Chain Whip (8.0b reach, 115° arc, 0.55s)
			FoundryMagmaWyrmWhipArcEntity whip = FoundryMagmaWyrmWhipArcEntity.create(sl, player);
			sl.addFreshEntity(whip);

			// Signature audio trio: heavy molten chain break + low deep sweep + furnace ignition
			sl.playSound(null, player.getX(), player.getEyeY(), player.getZ(),
				SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 1.15f, 0.75f);
			sl.playSound(null, player.getX(), player.getEyeY(), player.getZ(),
				SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.15f, 0.65f);
			sl.playSound(null, player.getX(), player.getEyeY(), player.getZ(),
				SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.75f, 0.90f);

			EquipmentSlot slot = hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
			stack.hurtAndBreak(2, player, slot);
		}

		player.swing(hand, true);
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		super.appendHoverText(stack, context, tooltip, flag);
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.foundry_magma_wyrm_whipblade.passive")
			.withStyle(ChatFormatting.GOLD));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.foundry_magma_wyrm_whipblade.skill")
			.withStyle(ChatFormatting.RED));
	}

	@Override
	public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
		Consumer<Consumer<GeoRenderProvider>> bridge = clientRenderBridge;
		if (bridge != null) {
			bridge.accept(consumer);
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, CTRL_IDLE, 2, state -> state.setAndContinue(ANIM_IDLE)));
		controllers.add(new AnimationController<>(this, CTRL_ACTION, 1, state -> PlayState.STOP)
			.triggerableAnim(TRIGGER_SWING, ANIM_ATTACK_SWING)
			.triggerableAnim(TRIGGER_CAST, ANIM_WHIP_CAST));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


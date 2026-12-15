package com.chroniclekeeps.item;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.GildedVenomLanceEntity;
import com.chroniclekeeps.registry.ModItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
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
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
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
 * Trường Thương Độc Nha Hoàng Kim ({@code chroniclekeeps:gilded_venom_lance}) — 3D Boss Lance
 * dropped 100% by {@link com.chroniclekeeps.entity.GildedScorpionEntity} in Badlands Stronghold.
 *
 * <ul>
 *   <li><b>Stats:</b> 2600 durability, {@code 11.0} Attack Damage ({@code +10.0} modifier), {@code 1.25} Attack Speed
 *       ({@code -2.75} modifier), {@code +1.5} block Melee Reach, {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Loyalty-Style Hand Hiding:</b> Syncs {@code is_thrown} &amp; {@code thrown_entity_id} in MC 1.21.1
 *       {@link DataComponents#CUSTOM_DATA}; hides the held 3D weapon model while flying, blocks double-throws and
 *       melee strikes during flight, keeps the hotbar GUI icon visible, and self-heals every 5 ticks if the
 *       projectile is ever removed unexpectedly.</li>
 *   <li><b>Melee Passive — Độc Nha Chích Nhiệt:</b> Inflicts {@code POISON I} ({@code 3.0s}) + burn ({@code 2.0s})
 *       with {@code FLAME} &amp; {@code WAX_ON} sparks.</li>
 *   <li><b>Right-Click Active — Độc Nha Câu Hồn / Venom-Fang Grapple (CD 7s / 140t; 50% refund on miss):</b>
 *       Throws a real 3D {@link GildedVenomLanceEntity} spear projectile tethered by a thin golden 3D chain.</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaks,
 *       ZERO block placements, ZERO floor magic circles.</li>
 * </ul>
 */
public class GildedVenomLanceItem extends Item implements GeoItem {
	public static final int SKILL_COOLDOWN_TICKS = 140; // 7.0 seconds
	public static final int MISS_COOLDOWN_TICKS  = 70;  // 3.5 seconds (50% refund on miss)

	public static final String TAG_IS_THROWN        = "is_thrown";
	public static final String TAG_THROWN_ENTITY_ID = "thrown_entity_id";

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.gilded_venom_lance.idle");
	private static final RawAnimation ANIM_THRUST =
		RawAnimation.begin().thenPlay("animation.gilded_venom_lance.thrust");

	// Client-only render bridge populated exclusively from ChronicleKeepsClientMod (ZERO client imports here!)
	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;

	// Short-term fall-damage immunity granted during & right after Branch B Boss grapple-zip
	private static final Map<UUID, Integer> FALL_IMMUNITY_TICKS = new ConcurrentHashMap<>();
	private static boolean serverEventsRegistered = false;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public GildedVenomLanceItem() {
		super(new Item.Properties()
			.durability(2600)
			.rarity(Rarity.EPIC)
			.fireResistant()
			.attributes(createLanceAttributes()));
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
		ServerTickEvents.END_SERVER_TICK.register(GildedVenomLanceItem::tickFallImmunity);
		// Block melee attacks with the lance while it is currently thrown in mid-air!
		AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
			ItemStack held = player.getItemInHand(hand);
			if (held.getItem() instanceof GildedVenomLanceItem && isThrown(held)) {
				return InteractionResult.FAIL;
			}
			return InteractionResult.PASS;
		});
	}

	public static boolean isThrown(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null || data.isEmpty() || !data.contains(TAG_IS_THROWN)) {
			return false;
		}
		return data.copyTag().getBoolean(TAG_IS_THROWN);
	}

	public static int getThrownEntityId(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null || data.isEmpty() || !data.contains(TAG_THROWN_ENTITY_ID)) {
			return -1;
		}
		return data.copyTag().getInt(TAG_THROWN_ENTITY_ID);
	}

	public static void setThrownState(ItemStack stack, int entityId) {
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
			tag.putBoolean(TAG_IS_THROWN, true);
			tag.putInt(TAG_THROWN_ENTITY_ID, entityId);
		});
	}

	public static void clearThrownState(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null || data.isEmpty()) {
			return;
		}
		CompoundTag tag = data.copyTag();
		if (!tag.contains(TAG_IS_THROWN) && !tag.contains(TAG_THROWN_ENTITY_ID)) {
			return;
		}
		tag.remove(TAG_IS_THROWN);
		tag.remove(TAG_THROWN_ENTITY_ID);
		if (tag.isEmpty()) {
			stack.remove(DataComponents.CUSTOM_DATA);
		} else {
			stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		}
	}

	/**
	 * Clears {@code is_thrown} on the matching {@link GildedVenomLanceItem} stack in the owner's inventory
	 * so the weapon reappears smoothly in hand upon return or cleanup.
	 */
	public static void clearThrownStateForEntity(Player owner, int entityId) {
		if (owner == null) {
			return;
		}
		boolean clearedExact = false;
		for (int i = 0; i < owner.getInventory().getContainerSize(); i++) {
			ItemStack st = owner.getInventory().getItem(i);
			if (st.getItem() instanceof GildedVenomLanceItem && isThrown(st) && getThrownEntityId(st) == entityId) {
				clearThrownState(st);
				clearedExact = true;
			}
		}
		if (!clearedExact) {
			ItemStack main = owner.getMainHandItem();
			if (main.getItem() instanceof GildedVenomLanceItem && isThrown(main) && getThrownEntityId(main) == entityId) {
				clearThrownState(main);
			}
			ItemStack off = owner.getOffhandItem();
			if (off.getItem() instanceof GildedVenomLanceItem && isThrown(off) && getThrownEntityId(off) == entityId) {
				clearThrownState(off);
			}
		}
	}

	public static void grantFallImmunity(UUID playerUuid, int ticks) {
		FALL_IMMUNITY_TICKS.merge(playerUuid, ticks, Math::max);
	}

	private static void tickFallImmunity(MinecraftServer server) {
		if (FALL_IMMUNITY_TICKS.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, Integer>> it = FALL_IMMUNITY_TICKS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Integer> entry = it.next();
			ServerPlayer sp = server.getPlayerList().getPlayer(entry.getKey());
			int remaining = entry.getValue() - 1;
			if (sp == null || !sp.isAlive() || remaining <= 0) {
				it.remove();
				continue;
			}
			sp.fallDistance = 0.0f;
			entry.setValue(remaining);
		}
	}

	public static ItemAttributeModifiers createLanceAttributes() {
		return ItemAttributeModifiers.builder()
			.add(
				Attributes.ATTACK_DAMAGE,
				new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 10.0, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ATTACK_SPEED,
				new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.75, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ENTITY_INTERACTION_RANGE,
				new AttributeModifier(ChronicleKeepsMod.id("gilded_venom_lance_reach"), 1.5, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.GILDED_SCORPION_HEART)
			|| repairCandidate.is(ModItems.GILDED_TERRACOTTA_CARAPACE)
			|| repairCandidate.is(Items.NETHERITE_INGOT)
			|| repairCandidate.is(Items.GOLD_INGOT)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	@Override
	public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
		// 100% anti-stuck self-healing safety check every 5 server ticks!
		if (!level.isClientSide && (entity.tickCount % 5 == 0) && isThrown(stack)) {
			int thrownId = getThrownEntityId(stack);
			Entity proj = thrownId >= 0 ? level.getEntity(thrownId) : null;
			if (!(proj instanceof GildedVenomLanceEntity) || proj.isRemoved() || !proj.isAlive()) {
				clearThrownState(stack);
			}
		}
	}

	@Override
	public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		if (isThrown(stack)) {
			return false;
		}
		if (attacker.level() instanceof ServerLevel sl) {
			// Passive — Độc Nha Chích Nhiệt: POISON I (3s = 60t) + ignite (2s) + FLAME/WAX_ON burst
			target.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
			target.igniteForSeconds(2.0f);

			double cx = target.getX();
			double cy = target.getY() + target.getBbHeight() * 0.55;
			double cz = target.getZ();

			sl.playSound(null, cx, cy, cz, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.70f, 1.15f);
			sl.sendParticles(ParticleTypes.FLAME, cx, cy, cz, 8, 0.32, 0.35, 0.32, 0.05);
			sl.sendParticles(ParticleTypes.WAX_ON, cx, cy, cz, 10, 0.36, 0.38, 0.36, 0.06);
		}
		return true;
	}

	@Override
	public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		if (!isThrown(stack)) {
			stack.hurtAndBreak(1, attacker, EquipmentSlot.MAINHAND);
		}
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand usedHand) {
		ItemStack stack = player.getItemInHand(usedHand);
		if (player.getCooldowns().isOnCooldown(this) || isThrown(stack)) {
			return InteractionResultHolder.pass(stack);
		}

		if (!level.isClientSide && level instanceof ServerLevel sl) {
			// Spawn real 3D GildedVenomLanceEntity projectile (never consumes player's weapon!)
			GildedVenomLanceEntity lance = new GildedVenomLanceEntity(sl, player, usedHand);
			sl.addFreshEntity(lance);

			// Sync Loyalty-style hidden-in-hand state onto the ItemStack (GUI icon stays visible!)
			setThrownState(stack, lance.getId());

			sl.playSound(null, player.getX(), player.getEyeY(), player.getZ(),
				SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1.25f, 0.85f);

			player.getCooldowns().addCooldown(this, SKILL_COOLDOWN_TICKS);
			stack.hurtAndBreak(2, player, usedHand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
			player.swing(usedHand, true);
		} else {
			player.swing(usedHand, false);
		}

		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.gilded_venom_lance.passive").withStyle(ChatFormatting.GOLD));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.gilded_venom_lance.skill").withStyle(ChatFormatting.YELLOW));
	}

	@Override
	public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
		if (clientRenderBridge != null) {
			clientRenderBridge.accept(consumer);
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "lance_controller", 2, state -> state.setAndContinue(ANIM_IDLE))
			.triggerableAnim("thrust", ANIM_THRUST));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}

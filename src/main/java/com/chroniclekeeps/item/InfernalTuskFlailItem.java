package com.chroniclekeeps.item;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.InfernalTuskFlailMeteorEntity;
import com.chroniclekeeps.registry.ModItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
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
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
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
 * Chùy Xích Phần Thiên Nanh Đỏ ({@code chroniclekeeps:infernal_tusk_flail}) — 3D Boss War Flail
 * dropped by {@link com.chroniclekeeps.entity.InfernalTuskBehemothEntity} in Crimson Citadel.
 *
 * <ul>
 *   <li><b>Stats ({@link SwordItem} — retains full melee weapon enchantments):</b>
 *       {@code 2800} durability, {@code 12.0} Attack Damage ({@code +11.0} modifier),
 *       {@code 1.05} Attack Speed ({@code -2.95} modifier), heavy melee knockback impulse,
 *       {@code +0.5} block flail reach, {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Melee Passive — Liệt Diễm Phá Giáp (Infernal Sunder):</b> Directly ignites target entity
 *       for {@code 3s} (ZERO {@code Blocks.FIRE} placed!). Striking an already-burning enemy triggers a
 *       thermal burst ({@code 1.5s} internal CD): {@code +2.5f} bonus thermal damage, aerial
 *       {@code FLAME} + {@code LAVA} sparks, and {@code SLOWNESS I} ({@code 1.5s}).</li>
 *   <li><b>Right-Click Active — Phần Thiên Tỏa Trùy / Infernal Meteor Flail (CD {@code 8.0s} / {@code 160t}):</b>
 *       Launches a spinning 3D 4-tusk volcanic magma sphere ({@link InfernalTuskFlailMeteorEntity}) tethered
 *       by a live 3D molten-iron chain up to {@code 8.5} blocks: pierces mobs ({@code 6.0f} + pull),
 *       detonates in a {@code 3.6}-block lava shockwave ({@code 15.0f} fire+impact damage, light launch,
 *       {@code SLOWNESS II 2.5s}, ignite {@code 4s}), then yanks rapidly back to hand ({@code ~0.35s},
 *       sweeping {@code 5.0f} bonus damage).</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaks,
 *       ZERO fire placement, ZERO floor magic circles.</li>
 * </ul>
 */
public class InfernalTuskFlailItem extends SwordItem implements GeoItem {
	public static final int SKILL_COOLDOWN_TICKS        = 160;  // 8.0 seconds
	private static final long PASSIVE_PROC_COOLDOWN     = 30L;  // 1.5s internal passive CD per attacker
	private static final float PASSIVE_IGNITE_SECONDS   = 3.0f; // 3s entity-only burn (ZERO Blocks.FIRE!)
	private static final float PASSIVE_THERMAL_BONUS    = 2.5f; // +2.5f thermal blast vs burning enemy
	private static final int PASSIVE_SLOWNESS_TICKS     = 30;   // 1.5s Slowness I
	private static final double HEAVY_KNOCKBACK_IMPULSE = 0.48; // Heavy flail impact knockback

	private static final String TAG_LAUNCHED            = "flail_launched";
	private static final String TAG_LAUNCHED_ENTITY_ID  = "flail_meteor_id";

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.infernal_tusk_flail.idle");
	private static final RawAnimation ANIM_ATTACK_SWING =
		RawAnimation.begin().thenPlay("animation.infernal_tusk_flail.attack_swing");
	private static final RawAnimation ANIM_THROW_CAST =
		RawAnimation.begin().thenPlay("animation.infernal_tusk_flail.throw_cast");

	// Client-only render bridge populated exclusively from ChronicleKeepsClientMod (ZERO client imports here!)
	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;

	private static final Map<UUID, Long> PASSIVE_NEXT_READY_TICK = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> LAST_SWING_ANIM_TICK = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> LAST_CAST_ANIM_TICK = new ConcurrentHashMap<>();
	private static boolean serverEventsRegistered = false;
	private static int cleanupCounter = 0;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public InfernalTuskFlailItem() {
		super(
			Tiers.NETHERITE,
			new Item.Properties()
				.durability(2800)
				.rarity(Rarity.EPIC)
				.fireResistant()
				.attributes(createFlailAttributes())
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
		ServerTickEvents.END_SERVER_TICK.register(InfernalTuskFlailItem::tickServerCleanup);
	}

	private static void tickServerCleanup(MinecraftServer server) {
		if (++cleanupCounter < 200) {
			return;
		}
		cleanupCounter = 0;
		long now = server.overworld().getGameTime();
		PASSIVE_NEXT_READY_TICK.entrySet().removeIf(e -> now > e.getValue() + 200L);
		LAST_SWING_ANIM_TICK.entrySet().removeIf(e -> now > e.getValue() + 200L);
		LAST_CAST_ANIM_TICK.entrySet().removeIf(e -> now > e.getValue() + 200L);
		InfernalTuskFlailMeteorEntity.pruneInactive();
	}

	public static ItemAttributeModifiers createFlailAttributes() {
		return ItemAttributeModifiers.builder()
			.add(
				Attributes.ATTACK_DAMAGE,
				new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 11.0, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ATTACK_SPEED,
				new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.95, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ENTITY_INTERACTION_RANGE,
				new AttributeModifier(ChronicleKeepsMod.id("infernal_tusk_flail_reach"), 0.5, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	public static boolean isMeteorLaunched(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null || data.isEmpty() || !data.contains(TAG_LAUNCHED)) {
			return false;
		}
		return data.copyTag().getBoolean(TAG_LAUNCHED);
	}

	public static int getLaunchedEntityId(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null || data.isEmpty() || !data.contains(TAG_LAUNCHED_ENTITY_ID)) {
			return -1;
		}
		return data.copyTag().getInt(TAG_LAUNCHED_ENTITY_ID);
	}

	public static void setLaunchedState(ItemStack stack, int entityId) {
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
			tag.putBoolean(TAG_LAUNCHED, true);
			tag.putInt(TAG_LAUNCHED_ENTITY_ID, entityId);
		});
	}

	public static void clearLaunchedState(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null || data.isEmpty()) {
			return;
		}
		CompoundTag tag = data.copyTag();
		if (!tag.contains(TAG_LAUNCHED) && !tag.contains(TAG_LAUNCHED_ENTITY_ID)) {
			return;
		}
		tag.remove(TAG_LAUNCHED);
		tag.remove(TAG_LAUNCHED_ENTITY_ID);
		if (tag.isEmpty()) {
			stack.remove(DataComponents.CUSTOM_DATA);
		} else {
			stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		}
	}

	public static void clearLaunchedStateForEntity(Player owner, int entityId) {
		if (owner == null) {
			return;
		}
		for (int i = 0; i < owner.getInventory().getContainerSize(); i++) {
			ItemStack st = owner.getInventory().getItem(i);
			if (st.getItem() instanceof InfernalTuskFlailItem && isMeteorLaunched(st) && getLaunchedEntityId(st) == entityId) {
				clearLaunchedState(st);
			}
		}
		ItemStack off = owner.getOffhandItem();
		if (off.getItem() instanceof InfernalTuskFlailItem && isMeteorLaunched(off) && getLaunchedEntityId(off) == entityId) {
			clearLaunchedState(off);
		}
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.INFERNAL_MAGMA_HEART)
			|| repairCandidate.is(ModItems.MOLTEN_HOGLIN_TUSK)
			|| repairCandidate.is(Items.NETHERITE_INGOT)
			|| repairCandidate.is(Items.GOLD_INGOT)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	/**
	 * Triggers the synchronized {@code attack_swing} GeckoLib whip animation across F1 and F5 for both
	 * air-swings and entity hits (called strictly server-side from {@link #hurtEnemy} and
	 * {@link com.chroniclekeeps.mixin.LivingEntityMixin}).
	 */
	public void triggerAttackSwing(ServerLevel sl, LivingEntity wielder, ItemStack stack) {
		if (isMeteorLaunched(stack)) {
			return;
		}
		long now = sl.getServer().overworld().getGameTime();
		UUID uid = wielder.getUUID();
		// Never override an active right-click throw_cast swing within its initial 5 ticks
		Long lastCast = LAST_CAST_ANIM_TICK.get(uid);
		if (lastCast != null && now - lastCast <= 5L) {
			return;
		}
		// Deduplicate when hurtEnemy() and LivingEntity.swing() fire in the exact same server tick
		Long lastSwing = LAST_SWING_ANIM_TICK.get(uid);
		if (lastSwing != null && now - lastSwing < 3L) {
			return;
		}
		LAST_SWING_ANIM_TICK.put(uid, now);

		long instanceId = GeoItem.getOrAssignId(stack, sl);
		this.stopTriggeredAnim(wielder, instanceId, "action", null);
		this.triggerAnim(wielder, instanceId, "action", "attack_swing");
	}

	@Override
	public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
		if (!level.isClientSide && level instanceof ServerLevel sl) {
			// Pre-assign synced GeckoLib stack ID while held so even the very first left-click animates!
			boolean isHeld = isSelected
				|| (entity instanceof LivingEntity living && living.getOffhandItem() == stack);
			if (isHeld && GeoItem.getId(stack) == Long.MAX_VALUE) {
				GeoItem.getOrAssignId(stack, sl);
			}

			// Anti-stuck self-healing safety check every 5 server ticks
			if ((entity.tickCount % 5 == 0) && isMeteorLaunched(stack)) {
				int meteorId = getLaunchedEntityId(stack);
				Entity meteor = meteorId >= 0 ? level.getEntity(meteorId) : null;
				if (!(meteor instanceof InfernalTuskFlailMeteorEntity) || meteor.isRemoved() || !meteor.isAlive()) {
					clearLaunchedState(stack);
				}
			}
		}
	}

	@Override
	public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		if (attacker.level() instanceof ServerLevel sl) {
			// Ensure entity-hit melee strikes always play the synced flail whip animation
			this.triggerAttackSwing(sl, attacker, stack);

			long now = sl.getServer().overworld().getGameTime();

			// Capture burning state BEFORE refreshing 3s entity-only ignition (ZERO Blocks.FIRE!)
			boolean wasBurning = target.isOnFire();
			target.igniteForSeconds(PASSIVE_IGNITE_SECONDS);

			// Heavy war-flail impact knockback
			double dx = target.getX() - attacker.getX();
			double dz = target.getZ() - attacker.getZ();
			double horizLen = Math.hypot(dx, dz);
			if (horizLen > 1.0E-4) {
				double kbResist = Math.min(0.85, target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
				double kbScale = HEAVY_KNOCKBACK_IMPULSE * (1.0 - kbResist);
				Vec3 curVel = target.getDeltaMovement();
				target.setDeltaMovement(curVel.x + (dx / horizLen) * kbScale, Math.max(curVel.y, 0.22 * (1.0 - kbResist)), curVel.z + (dz / horizLen) * kbScale);
				target.hurtMarked = true;
			}

			double tx = target.getX();
			double ty = target.getY() + target.getBbHeight() * 0.55;
			double tz = target.getZ();
			sl.sendParticles(ParticleTypes.FLAME, tx, ty, tz, 4, 0.24, 0.24, 0.24, 0.04);

			// Passive — Liệt Diễm Phá Giáp: +2.5f thermal burst + SLOWNESS I (1.5s) vs burning target (1.5s CD)
			if (wasBurning) {
				Long readyAt = PASSIVE_NEXT_READY_TICK.get(attacker.getUUID());
				if (readyAt == null || now >= readyAt) {
					PASSIVE_NEXT_READY_TICK.put(attacker.getUUID(), now + PASSIVE_PROC_COOLDOWN);

					int prevInvuln = target.invulnerableTime;
					target.invulnerableTime = 0;
					target.hurt(sl.damageSources().indirectMagic(attacker, attacker), PASSIVE_THERMAL_BONUS);
					target.invulnerableTime = Math.max(target.invulnerableTime, prevInvuln);

					target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, PASSIVE_SLOWNESS_TICKS, 0, false, true, true));
					sl.sendParticles(ParticleTypes.FLAME, tx, ty, tz, 10, 0.34, 0.30, 0.34, 0.07);
					sl.sendParticles(ParticleTypes.LAVA, tx, ty, tz, 6, 0.28, 0.24, 0.28, 0.06);
					sl.playSound(null, tx, ty, tz, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.72f, 1.10f);
				}
			}
		}
		return super.hurtEnemy(stack, target, attacker);
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.getCooldowns().isOnCooldown(this) || isMeteorLaunched(stack)) {
			return InteractionResultHolder.pass(stack);
		}

		if (level instanceof ServerLevel sl) {
			player.getCooldowns().addCooldown(this, SKILL_COOLDOWN_TICKS);

			// Trigger GeckoLib throw_cast whip animation on held flail handle
			LAST_CAST_ANIM_TICK.put(player.getUUID(), sl.getServer().overworld().getGameTime());
			long instanceId = GeoItem.getOrAssignId(stack, sl);
			this.stopTriggeredAnim(player, instanceId, "action", null);
			this.triggerAnim(player, instanceId, "action", "throw_cast");

			// Spawn spinning 3D 4-tusk volcanic meteor flail linked to player's hand by dynamic 3D molten chain
			InfernalTuskFlailMeteorEntity meteor = new InfernalTuskFlailMeteorEntity(sl, player, hand);
			InfernalTuskFlailMeteorEntity.replaceExistingForOwner(sl, player, meteor);
			sl.addFreshEntity(meteor);
			setLaunchedState(stack, meteor.getId());

			// Heavy chain throw audio: low-pitched Trident Throw (0.65f) + forged Chain Break
			sl.playSound(null, player.getX(), player.getEyeY(), player.getZ(),
				SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1.15f, 0.65f);
			sl.playSound(null, player.getX(), player.getEyeY(), player.getZ(),
				SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 1.05f, 0.80f);

			EquipmentSlot slot = hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
			stack.hurtAndBreak(2, player, slot);
		}

		player.swing(hand, true);
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		super.appendHoverText(stack, context, tooltip, flag);
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.infernal_tusk_flail.passive")
			.withStyle(ChatFormatting.GOLD));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.infernal_tusk_flail.skill")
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
		controllers.add(new AnimationController<>(this, "idle", 2, state -> state.setAndContinue(ANIM_IDLE)));
		controllers.add(new AnimationController<>(this, "action", 1, state -> PlayState.STOP)
			.triggerableAnim("attack_swing", ANIM_ATTACK_SWING)
			.triggerableAnim("throw_cast", ANIM_THROW_CAST));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


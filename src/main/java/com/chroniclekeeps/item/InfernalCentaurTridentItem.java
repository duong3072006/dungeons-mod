package com.chroniclekeeps.item;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.InfernalCentaurTridentProjectileEntity;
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
 * Hỏa Ngục Chiến Thần Tam Xoa ({@code chroniclekeeps:infernal_centaur_trident}) — 3D Boss War-Trident
 * dropped by {@link com.chroniclekeeps.entity.BastionCentaurEntity} in the Nether Dungeon.
 *
 * <ul>
 *   <li><b>Stats ({@link SwordItem} — accepts all melee weapon enchantments):</b>
 *       {@code 2800} durability, {@code 12.0} Attack Damage ({@code +11.0} modifier),
 *       {@code 1.20} Attack Speed ({@code -2.80} modifier), {@code +1.0} block reach,
 *       {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Melee Passive — Thương Viêm Xuyên Giáp (Infernal Impale):</b>
 *       Melee hits ignite targets directly for {@code 3s} (ZERO {@code Blocks.FIRE}); every {@code 3rd}
 *       consecutive strike or striking an already-burning enemy triggers {@code +3.0f} armor-piercing fire
 *       damage with crisp aerial {@code FLAME} + {@code LAVA} sparks ({@code 1.5s} internal CD).</li>
 *   <li><b>Right-Click Active — Tam Xoa Phần Thiên (Infernal War-Trident Hurl, CD {@code 8.5s} / {@code 170t}):</b>
 *       Keeps the trident safely in the player's hotbar while launching a dedicated 3D piercing war-trident
 *       ({@link InfernalCentaurTridentProjectileEntity}) up to {@code 16.0b} ({@code 13.5f} pierce + fire DMG,
 *       {@code 4s} burn, {@code WEAKNESS I 3.0s}), erupting 3 staggered 3D
 *       {@link com.chroniclekeeps.entity.InfernalCentaurMagmaSpikeEntity} clusters ({@code 6.5f} AoE fire DMG
 *       in {@code 2.6b}, {@code vy = +0.42}, {@code 3s} burn), then boomeranging back ({@code 5.0f} slice).</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaks,
 *       ZERO fire placement, ZERO 2D floor circles.</li>
 * </ul>
 */
public class InfernalCentaurTridentItem extends SwordItem implements GeoItem {
	public static final int SKILL_COOLDOWN_TICKS          = 170;  // 8.5 seconds
	private static final float PASSIVE_BURN_SECONDS       = 3.0f; // 3s direct entity ignition (ZERO Blocks.FIRE!)
	private static final float PASSIVE_PIERCE_FIRE_DMG    = 3.0f; // +3.0f armor-piercing fire damage
	private static final long PASSIVE_COOLDOWN_TICKS      = 30L;  // 1.5s internal passive CD
	private static final long COMBO_WINDOW_TICKS          = 90L;  // 4.5s hit counter expiry

	public static final String CTRL_IDLE                  = "idle_controller";
	public static final String CTRL_ACTION                = "action_controller";
	public static final String TRIGGER_SWING              = "swing";
	public static final String TRIGGER_THROW              = "throw";

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.infernal_centaur_trident.idle");
	private static final RawAnimation ANIM_ATTACK_SWING =
		RawAnimation.begin().thenPlay("animation.infernal_centaur_trident.attack_swing");
	private static final RawAnimation ANIM_THROW_CAST =
		RawAnimation.begin().thenPlay("animation.infernal_centaur_trident.throw_cast");

	// Client-only render bridge populated exclusively from ChronicleKeepsClientMod (ZERO client imports here!)
	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;

	private static final class ComboTrack {
		UUID targetId;
		int hits;
		long expiresTick;

		ComboTrack(UUID targetId, int hits, long expiresTick) {
			this.targetId = targetId;
			this.hits = hits;
			this.expiresTick = expiresTick;
		}
	}

	private static final Map<UUID, ComboTrack> COMBO_TRACKS       = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> PASSIVE_NEXT_READY_TICK  = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> LAST_SWING_ANIM_TICK     = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> LAST_THROW_ANIM_TICK     = new ConcurrentHashMap<>();
	private static boolean serverEventsRegistered = false;
	private static int cleanupCounter = 0;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public InfernalCentaurTridentItem() {
		super(
			Tiers.NETHERITE,
			new Item.Properties()
				.durability(2800)
				.rarity(Rarity.EPIC)
				.fireResistant()
				.attributes(createTridentAttributes())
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
		ServerTickEvents.END_SERVER_TICK.register(InfernalCentaurTridentItem::tickServerCleanup);
	}

	private static void tickServerCleanup(MinecraftServer server) {
		if (++cleanupCounter < 200) {
			return;
		}
		cleanupCounter = 0;
		long now = server.overworld().getGameTime();
		COMBO_TRACKS.entrySet().removeIf(e -> now > e.getValue().expiresTick + 20L);
		PASSIVE_NEXT_READY_TICK.entrySet().removeIf(e -> now > e.getValue() + 200L);
		LAST_SWING_ANIM_TICK.entrySet().removeIf(e -> now > e.getValue() + 200L);
		LAST_THROW_ANIM_TICK.entrySet().removeIf(e -> now > e.getValue() + 200L);
	}

	public static ItemAttributeModifiers createTridentAttributes() {
		return ItemAttributeModifiers.builder()
			.add(
				Attributes.ATTACK_DAMAGE,
				new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 11.0, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ATTACK_SPEED,
				new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.80, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ENTITY_INTERACTION_RANGE,
				new AttributeModifier(ChronicleKeepsMod.id("infernal_centaur_trident_reach"), 1.0, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.CENTAUR_HELLFIRE_CORE)
			|| repairCandidate.is(ModItems.CENTAUR_BASTION_HORN)
			|| repairCandidate.is(Items.NETHERITE_INGOT)
			|| repairCandidate.is(Items.GILDED_BLACKSTONE)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	/**
	 * Synchronizes the powerful {@code attack_swing} thrust/sweep animation across F1 and F5 on both
	 * air-swings and entity hits (called server-side from {@link #hurtEnemy} and
	 * {@link com.chroniclekeeps.mixin.LivingEntityMixin}).
	 */
	public void triggerAttackSwing(ServerLevel sl, LivingEntity wielder, ItemStack stack) {
		long now = sl.getServer().overworld().getGameTime();
		UUID uid = wielder.getUUID();
		Long lastThrow = LAST_THROW_ANIM_TICK.get(uid);
		if (lastThrow != null && now - lastThrow <= 6L) {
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
			UUID attackerId = attacker.getUUID();
			UUID targetId = target.getUUID();

			// Capture burning status BEFORE applying 3s direct entity-only burn (ZERO Blocks.FIRE!)
			boolean wasBurning = target.isOnFire();
			target.igniteForSeconds(PASSIVE_BURN_SECONDS);

			ComboTrack prev = COMBO_TRACKS.get(attackerId);
			int hits = (prev != null && prev.targetId.equals(targetId) && now <= prev.expiresTick)
				? (prev.hits + 1)
				: 1;
			COMBO_TRACKS.put(attackerId, new ComboTrack(targetId, hits, now + COMBO_WINDOW_TICKS));

			double tx = target.getX();
			double ty = target.getY() + target.getBbHeight() * 0.55;
			double tz = target.getZ();

			// Passive — Thương Viêm Xuyên Giáp: 3rd consecutive hit OR hitting burning target -> +3.0f piercing fire (1.5s CD)
			if (hits >= 3 || wasBurning) {
				Long readyAt = PASSIVE_NEXT_READY_TICK.get(attackerId);
				if (readyAt == null || now >= readyAt) {
					PASSIVE_NEXT_READY_TICK.put(attackerId, now + PASSIVE_COOLDOWN_TICKS);
					if (hits >= 3) {
						COMBO_TRACKS.put(attackerId, new ComboTrack(targetId, 0, now + COMBO_WINDOW_TICKS));
					}

					int prevInvuln = target.invulnerableTime;
					target.invulnerableTime = 0;
					target.hurt(sl.damageSources().indirectMagic(attacker, attacker), PASSIVE_PIERCE_FIRE_DMG);
					target.invulnerableTime = Math.max(target.invulnerableTime, prevInvuln);

					sl.sendParticles(ParticleTypes.FLAME, tx, ty, tz, 9, 0.30, 0.28, 0.30, 0.08);
					sl.sendParticles(ParticleTypes.LAVA, tx, ty, tz, 5, 0.24, 0.22, 0.24, 0.05);
					sl.playSound(null, tx, ty, tz, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.55f, 1.28f);
				}
			}
		}
		return super.hurtEnemy(stack, target, attacker);
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.getCooldowns().isOnCooldown(this)) {
			return InteractionResultHolder.pass(stack);
		}

		if (level instanceof ServerLevel sl) {
			player.getCooldowns().addCooldown(this, SKILL_COOLDOWN_TICKS);

			// Trigger dramatic overhead war-trident throw_cast animation while keeping item safely in hotbar!
			LAST_THROW_ANIM_TICK.put(player.getUUID(), sl.getServer().overworld().getGameTime());
			long instanceId = GeoItem.getOrAssignId(stack, sl);
			this.stopTriggeredAnim(player, instanceId, CTRL_ACTION, null);
			this.triggerAnim(player, instanceId, CTRL_ACTION, TRIGGER_THROW);

			// Launch dedicated 3D piercing war-trident entity (never loses player's item!)
			InfernalCentaurTridentProjectileEntity.launch(sl, player);

			// Signature launch audio: TRIDENT_THROW (pitch 0.7f) + FIRECHARGE_USE
			sl.playSound(null, player.getX(), player.getEyeY(), player.getZ(),
				SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1.05f, 0.70f);
			sl.playSound(null, player.getX(), player.getEyeY(), player.getZ(),
				SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.85f, 0.92f);

			EquipmentSlot slot = hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
			stack.hurtAndBreak(2, player, slot);
		}

		player.swing(hand, true);
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		super.appendHoverText(stack, context, tooltip, flag);
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.infernal_centaur_trident.passive")
			.withStyle(ChatFormatting.GOLD));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.infernal_centaur_trident.skill")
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
			.triggerableAnim(TRIGGER_THROW, ANIM_THROW_CAST));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


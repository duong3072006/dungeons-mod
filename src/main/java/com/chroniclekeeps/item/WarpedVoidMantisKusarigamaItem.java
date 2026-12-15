package com.chroniclekeeps.item;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.registry.ModItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
 * Liêm Xích Hư Không ({@code chroniclekeeps:warped_void_mantis_kusarigama}) — 3D Dual-Wield Boss Kusarigama
 * dropped by {@link com.chroniclekeeps.entity.WarpedVoidMantisEntity} in Warped Sanctuary.
 *
 * <ul>
 *   <li><b>Stats ({@link SwordItem} — accepts all melee weapon enchantments):</b>
 *       {@code 2650} durability, {@code 10.5} Attack Damage ({@code +9.5} modifier),
 *       {@code 1.65} Attack Speed ({@code -2.35} modifier), {@code +0.5} block reach,
 *       {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Melee Passive — Răng Cưa Xé Không (Rift-Serrated Edge):</b>
 *       Each melee hit applies/refreshes a {@code 4.0s} ({@code 80}-tick) Void Rift Mark on the target
 *       with compact {@code PORTAL} sparks. The {@code 3rd} consecutive hit against a marked foe triggers
 *       Void Rend ({@code 1.5s} internal CD): {@code +3.5f} armor-piercing magic damage,
 *       {@code SLOWNESS I} ({@code 1.5s}), and {@code SOUL_FIRE_FLAME} + {@code REVERSE_PORTAL} burst.</li>
 *   <li><b>Right-Click Active — Tàn Ảnh Loạn Trảm / Void-Blink Omnislash (CD {@code 9.5s} / {@code 190t}):</b>
 *       Orchestrated 100% server-side by {@link VoidOmnislashManager}: grants {@code 0.65s} ({@code 13t})
 *       safe dash invulnerability via {@code ALLOW_DAMAGE} and blinks through foes within {@code 9.0b} across
 *       4 consecutive diagonal slashes ({@code 4.5f} DMG, {@code SLOWNESS II 1.5s}, passive mark stacking, and
 *       4 hovering 3D {@link com.chroniclekeeps.entity.WarpedVoidMantisRiftSlashEntity} cuts), then simultaneously
 *       shatters all 4 rifts {@code 0.3s} later for {@code 6.0f} AoE Void magic damage in {@code 3.0b}
 *       ({@code +2.0f} vs marked foes) and {@code SPEED II 2.0s}. With 0 targets in range, blinks 1 step forward
 *       up to {@code 6.5b} leaving 1 rift slash and refunding {@code 50%} cooldown ({@code 4.75s}).</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaks,
 *       ZERO fire/block placement, ZERO 2D floor circles.</li>
 * </ul>
 */
public class WarpedVoidMantisKusarigamaItem extends SwordItem implements GeoItem {
	public static final int SKILL_COOLDOWN_TICKS           = 190;  // 9.5 seconds
	public static final int FALLBACK_COOLDOWN_TICKS        = 95;   // 4.75 seconds (50% refund on no-target dash)
	private static final long RIFT_MARK_DURATION_TICKS     = 80L;  // 4.0s Void Rift Mark duration
	private static final long PASSIVE_PROC_COOLDOWN_TICKS  = 30L;  // 1.5s internal passive CD
	private static final float PASSIVE_REND_MAGIC_DMG      = 3.5f; // +3.5f armor-piercing magic damage on 3rd hit
	private static final int PASSIVE_SLOWNESS_TICKS        = 30;   // 1.5s Slowness I

	public static final String CTRL_IDLE                   = "idle_controller";
	public static final String CTRL_ACTION                 = "action_controller";
	public static final String TRIGGER_SWING               = "swing";
	public static final String TRIGGER_THROW               = "throw";

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.warped_void_mantis_kusarigama.idle");
	private static final RawAnimation ANIM_ATTACK_SWING =
		RawAnimation.begin().thenPlay("animation.warped_void_mantis_kusarigama.attack_swing");
	private static final RawAnimation ANIM_CHAIN_THROW =
		RawAnimation.begin().thenPlay("animation.warped_void_mantis_kusarigama.chain_throw");

	// Client-only render bridge populated exclusively from ChronicleKeepsClientMod (ZERO client imports here!)
	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;

	private static final class RiftMark {
		int hits;
		long expiresTick;

		RiftMark(int hits, long expiresTick) {
			this.hits = hits;
			this.expiresTick = expiresTick;
		}
	}

	private static final Map<UUID, RiftMark> RIFT_MARKS           = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> PASSIVE_NEXT_READY_TICK  = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> FALL_IMMUNE_UNTIL_TICK   = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> LAST_SWING_ANIM_TICK     = new ConcurrentHashMap<>();
	private static boolean serverEventsRegistered = false;
	private static int cleanupCounter = 0;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public WarpedVoidMantisKusarigamaItem() {
		super(
			Tiers.NETHERITE,
			new Item.Properties()
				.durability(2650)
				.rarity(Rarity.EPIC)
				.fireResistant()
				.attributes(createKusarigamaAttributes())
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
		ServerTickEvents.END_SERVER_TICK.register(WarpedVoidMantisKusarigamaItem::tickServerState);
		VoidOmnislashManager.registerServerEvents();
	}

	private static void tickServerState(MinecraftServer server) {
		long now = server.overworld().getGameTime();

		// Maintain crisp landing fall-damage cushion for players finishing an aerial Void-Blink Omnislash
		if (!FALL_IMMUNE_UNTIL_TICK.isEmpty()) {
			FALL_IMMUNE_UNTIL_TICK.entrySet().removeIf(entry -> {
				if (now > entry.getValue()) {
					return true;
				}
				ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
				if (player != null && player.isAlive()) {
					player.fallDistance = 0.0f;
				}
				return false;
			});
		}

		if (++cleanupCounter < 200) {
			return;
		}
		cleanupCounter = 0;
		RIFT_MARKS.entrySet().removeIf(e -> now > e.getValue().expiresTick + 20L);
		PASSIVE_NEXT_READY_TICK.entrySet().removeIf(e -> now > e.getValue() + 200L);
		LAST_SWING_ANIM_TICK.entrySet().removeIf(e -> now > e.getValue() + 200L);
	}

	public static void grantFallImmunity(Player player, int ticks) {
		if (player.level() instanceof ServerLevel sl) {
			long until = sl.getServer().overworld().getGameTime() + ticks;
			FALL_IMMUNE_UNTIL_TICK.put(player.getUUID(), until);
			player.fallDistance = 0.0f;
		}
	}

	public static boolean isFallImmune(Player player) {
		if (!(player.level() instanceof ServerLevel sl)) {
			return false;
		}
		if (VoidOmnislashManager.isPlayerDashProtected(player)) {
			return true;
		}
		Long until = FALL_IMMUNE_UNTIL_TICK.get(player.getUUID());
		return until != null && sl.getServer().overworld().getGameTime() <= until;
	}

	public static boolean hasActiveRiftMark(UUID targetUuid, long nowTick) {
		RiftMark mark = RIFT_MARKS.get(targetUuid);
		return mark != null && nowTick <= mark.expiresTick;
	}

	public static boolean consumeRiftMark(UUID targetUuid, long nowTick) {
		RiftMark mark = RIFT_MARKS.get(targetUuid);
		if (mark != null && nowTick <= mark.expiresTick) {
			RIFT_MARKS.remove(targetUuid);
			return true;
		}
		return false;
	}

	/**
	 * Retained compatibility accessor for locked Dual-Wield client renderers/mixins.
	 * Under Void-Blink Omnislash both Kusarigama chains stay visibly wielded at all times.
	 */
	public static boolean isChainLaunched(ItemStack stack) {
		return false;
	}

	public static ItemAttributeModifiers createKusarigamaAttributes() {
		return ItemAttributeModifiers.builder()
			.add(
				Attributes.ATTACK_DAMAGE,
				new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 9.5, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ATTACK_SPEED,
				new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.35, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ENTITY_INTERACTION_RANGE,
				new AttributeModifier(ChronicleKeepsMod.id("warped_void_mantis_kusarigama_reach"), 0.5, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.WARPED_VOID_HEART)
			|| repairCandidate.is(ModItems.VOID_MANTIS_SCYTHE_SHARD)
			|| repairCandidate.is(Items.NETHERITE_INGOT)
			|| repairCandidate.is(Items.CRYING_OBSIDIAN)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	/**
	 * Synchronizes the fast sickle-hook {@code attack_swing} animation across F1 and F5 on both air-swings,
	 * entity hits, and rapid Void-Blink Omnislash steps.
	 */
	public void triggerAttackSwing(ServerLevel sl, LivingEntity wielder, ItemStack stack) {
		long now = sl.getServer().overworld().getGameTime();
		UUID uid = wielder.getUUID();
		Long lastSwing = LAST_SWING_ANIM_TICK.get(uid);
		if (lastSwing != null && now - lastSwing < 2L) {
			return;
		}
		LAST_SWING_ANIM_TICK.put(uid, now);

		long instanceId = GeoItem.getOrAssignId(stack, sl);
		this.stopTriggeredAnim(wielder, instanceId, CTRL_ACTION, null);
		this.triggerAnim(wielder, instanceId, CTRL_ACTION, TRIGGER_SWING);
	}

	/**
	 * Shared Server-Side Passive — <b>Răng Cưa Xé Không (Rift-Serrated Edge)</b>:
	 * marks target for {@code 4.0s} ({@code 80t}) and triggers {@code +3.5f} armor-piercing Void Rend
	 * + {@code SLOWNESS I (1.5s)} on every 3rd consecutive hit ({@code 1.5s} internal CD).
	 */
	public static void applyPassiveRiftMarkAndProc(ServerLevel sl, LivingEntity target, LivingEntity attacker) {
		long now = sl.getServer().overworld().getGameTime();
		UUID attackerId = attacker.getUUID();
		UUID targetId = target.getUUID();

		double tx = target.getX();
		double ty = target.getY() + target.getBbHeight() * 0.55;
		double tz = target.getZ();

		// Compact Void Portal sparks on every serrated strike
		sl.sendParticles(ParticleTypes.PORTAL, tx, ty, tz, 6, 0.25, 0.25, 0.25, 0.14);

		RiftMark mark = RIFT_MARKS.get(targetId);
		boolean wasMarked = (mark != null && now <= mark.expiresTick);
		int nextHits = wasMarked ? (mark.hits + 1) : 1;
		RIFT_MARKS.put(targetId, new RiftMark(nextHits, now + RIFT_MARK_DURATION_TICKS));

		if (nextHits >= 3) {
			Long readyAt = PASSIVE_NEXT_READY_TICK.get(attackerId);
			if (readyAt == null || now >= readyAt) {
				PASSIVE_NEXT_READY_TICK.put(attackerId, now + PASSIVE_PROC_COOLDOWN_TICKS);
				// Reset combo count while preserving active mark window cleanly
				RIFT_MARKS.put(targetId, new RiftMark(0, now + RIFT_MARK_DURATION_TICKS));

				// +3.5f armor-piercing Void magic damage
				int prevInvuln = target.invulnerableTime;
				target.invulnerableTime = 0;
				target.hurt(sl.damageSources().indirectMagic(attacker, attacker), PASSIVE_REND_MAGIC_DMG);
				target.invulnerableTime = Math.max(target.invulnerableTime, prevInvuln);

				target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, PASSIVE_SLOWNESS_TICKS, 0, false, true, true));

				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, tx, ty, tz, 7, 0.28, 0.26, 0.28, 0.05);
				sl.sendParticles(ParticleTypes.REVERSE_PORTAL, tx, ty, tz, 11, 0.34, 0.32, 0.34, 0.08);
				sl.playSound(null, tx, ty, tz, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.45f, 1.65f);
			}
		}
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
			applyPassiveRiftMarkAndProc(sl, target, attacker);
		}
		return super.hurtEnemy(stack, target, attacker);
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.getCooldowns().isOnCooldown(this) || VoidOmnislashManager.hasActiveSession(player.getUUID())) {
			return InteractionResultHolder.pass(stack);
		}

		if (level instanceof ServerLevel sl && player instanceof ServerPlayer serverPlayer) {
			boolean started = VoidOmnislashManager.startOmnislash(sl, serverPlayer, stack, hand, this);
			if (!started) {
				return InteractionResultHolder.pass(stack);
			}
			EquipmentSlot slot = hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
			stack.hurtAndBreak(2, player, slot);
		}

		player.swing(hand, true);
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		super.appendHoverText(stack, context, tooltip, flag);
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.warped_void_mantis_kusarigama.passive")
			.withStyle(ChatFormatting.AQUA));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.warped_void_mantis_kusarigama.skill")
			.withStyle(ChatFormatting.LIGHT_PURPLE));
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
			.triggerableAnim(TRIGGER_THROW, ANIM_CHAIN_THROW));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}

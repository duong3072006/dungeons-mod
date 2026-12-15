package com.chroniclekeeps.item;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.CloudspireGaleArrowEntity;
import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import com.chroniclekeeps.registry.ModItems;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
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
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Thiên Dực Thần Cung Bạch Vân ({@code chroniclekeeps:cloudspire_wind_wing_greatbow}) — 3D Boss Greatbow
 * dropped 100% by {@link com.chroniclekeeps.entity.CloudspireWyvernEntity} in Sky Citadel.
 *
 * <ul>
 *   <li><b>Stats &amp; Passive — Ngự Phong Bạch Vân:</b> {@code 2700} durability, requires ZERO inventory arrows
 *       (conjures 3D {@link CloudspireGaleArrowEntity} wind crystal arrows directly, {@code 1} durability/shot),
 *       grants {@code +8%} Movement Speed and {@code -50%} Fall Damage while held in Main Hand.</li>
 *   <li><b>Normal Draw ({@code >= 0.65s} / {@code 13t}) — Phong Tinh Tiễn (Gale Crystal Shot):</b> Fires a
 *       high-speed ({@code 2.8} b/t), ultra-low-gravity 3D wind crystal arrow piercing up to {@code 2} enemies
 *       for {@code 10.5f} armor-piercing damage (scaled proportionally if released early).</li>
 *   <li><b>Full-Charge Ultimate ({@code >= 1.25s} / {@code 25t}, {@code 7s} / {@code 140t} CD) — Thương Long
 *       Xuyên Vân Tiễn (Cloudspire Piercing Tempest):</b> Fires a {@code 1.6f}-scale zero-gravity Tempest arrow
 *       ({@code 3.2} b/t, {@code 28}b range, infinite pierce) wrapped in a 3D helical wind cyclone ({@code 2.2}b
 *       corridor: {@code 16.5f} armor-piercing damage, {@code vy = +0.68} launch, inward axis pull,
 *       {@code SLOWNESS II} 2.5s), while triggering Wind Backstep ({@code 0.45} recoil + {@code +0.32} lift +
 *       {@code 30} ticks 100% fall-damage immunity).</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaking/placing,
 *       ZERO floor magic circles.</li>
 * </ul>
 */
public class CloudspireWindWingGreatbowItem extends Item implements GeoItem {
	public static final int NORMAL_FULL_DRAW_TICKS    = 13;    // 0.65 seconds
	public static final int TEMPEST_CHARGE_TICKS      = 25;    // 1.25 seconds
	public static final int TEMPEST_COOLDOWN_TICKS    = 140;   // 7.0 seconds
	private static final int WIND_SAFE_FALL_TICKS     = 30;    // 1.5 seconds 100% fall immunity on Wind Backstep
	private static final float NORMAL_FULL_DAMAGE     = 10.5f;
	private static final float TEMPEST_DAMAGE         = 16.5f;

	private static final DustParticleOptions READY_CYAN_DUST =
		new DustParticleOptions(new Vector3f(0.302f, 0.847f, 1.000f), 0.72f);

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.cloudspire_wind_wing_greatbow.idle");

	// Client-only render bridge populated exclusively from ChronicleKeepsClientMod (ZERO client imports here!)
	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;

	private static final Map<UUID, Long> TEMPEST_COOLDOWN_UNTIL = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> WIND_SAFE_FALL_UNTIL   = new ConcurrentHashMap<>();
	private static boolean serverEventsRegistered = false;
	private static int cleanupCounter = 0;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public CloudspireWindWingGreatbowItem() {
		super(new Item.Properties()
			.durability(2700)
			.rarity(Rarity.EPIC)
			.fireResistant()
			.attributes(createGreatbowAttributes()));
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

		// Maintain Wind Backstep fall cushion (reset fall distance cleanly across 30 ticks) + periodic map hygiene
		ServerTickEvents.END_SERVER_TICK.register(CloudspireWindWingGreatbowItem::tickServerEffects);

		// Hard 100% fall-damage immunity guard during the 30-tick Wind Backstep window
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (entity instanceof ServerPlayer player && source.is(DamageTypeTags.IS_FALL)) {
				Long expiry = WIND_SAFE_FALL_UNTIL.get(player.getUUID());
				if (expiry != null) {
					long now = player.server.overworld().getGameTime();
					if (now <= expiry) {
						player.resetFallDistance();
						return false;
					}
					WIND_SAFE_FALL_UNTIL.remove(player.getUUID());
				}
			}
			return true;
		});
	}

	/**
	 * Passive — Ngự Phong Bạch Vân: +8% Movement Speed &amp; -50% Fall Damage while held in Main Hand.
	 */
	public static ItemAttributeModifiers createGreatbowAttributes() {
		return ItemAttributeModifiers.builder()
			.add(
				Attributes.MOVEMENT_SPEED,
				new AttributeModifier(
					ChronicleKeepsMod.id("cloudspire_greatbow_wind_speed"),
					0.08,
					AttributeModifier.Operation.ADD_MULTIPLIED_BASE
				),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.FALL_DAMAGE_MULTIPLIER,
				new AttributeModifier(
					ChronicleKeepsMod.id("cloudspire_greatbow_wind_featherfall"),
					-0.50,
					AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
				),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.TEMPEST_WYVERN_HEART)
			|| repairCandidate.is(ModItems.CLOUDSPIRE_CRYSTAL_PLUME)
			|| repairCandidate.is(Items.BREEZE_ROD)
			|| repairCandidate.is(Items.GOLD_INGOT)
			|| repairCandidate.is(Items.NETHERITE_INGOT)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity entity) {
		return 72000;
	}

	@Override
	public UseAnim getUseAnimation(ItemStack stack) {
		return UseAnim.BOW;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand usedHand) {
		// Conjures 3D wind crystal arrows freely — ZERO vanilla inventory arrows required!
		ItemStack stack = player.getItemInHand(usedHand);
		player.startUsingItem(usedHand);
		return InteractionResultHolder.consume(stack);
	}

	@Override
	public void onUseTick(Level level, LivingEntity livingEntity, ItemStack stack, int remainingUseDuration) {
		if (level.isClientSide || !(level instanceof ServerLevel sl) || !(livingEntity instanceof Player player)) {
			return;
		}
		int elapsed = this.getUseDuration(stack, livingEntity) - remainingUseDuration;
		if (elapsed == TEMPEST_CHARGE_TICKS) {
			long now = sl.getServer().overworld().getGameTime();
			long cdUntil = TEMPEST_COOLDOWN_UNTIL.getOrDefault(player.getUUID(), 0L);
			if (now >= cdUntil) {
				// Exact 1.25s Full-Charge Ready Cue: AMETHYST_BLOCK_CHIME (pitch 1.5f) + BREEZE_IDLE_AIR!
				Vec3 handPos = player.getEyePosition().add(player.getLookAngle().scale(0.85)).add(0.0, -0.15, 0.0);
				sl.playSound(null, handPos.x, handPos.y, handPos.z,
					SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.20f, 1.50f);
				sl.playSound(null, handPos.x, handPos.y, handPos.z,
					SoundEvents.BREEZE_IDLE_AIR, SoundSource.PLAYERS, 0.95f, 1.20f);
				sl.sendParticles(READY_CYAN_DUST, handPos.x, handPos.y, handPos.z, 8, 0.24, 0.24, 0.24, 0.0);
				sl.sendParticles(ParticleTypes.CLOUD, handPos.x, handPos.y, handPos.z, 3, 0.16, 0.16, 0.16, 0.03);
			}
		}
	}

	@Override
	public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeCharged) {
		if (level.isClientSide || !(level instanceof ServerLevel sl) || !(entity instanceof Player player)) {
			return;
		}

		int heldTicks = this.getUseDuration(stack, entity) - timeCharged;
		if (heldTicks < 3) {
			return;
		}

		long now = sl.getServer().overworld().getGameTime();
		long cdUntil = TEMPEST_COOLDOWN_UNTIL.getOrDefault(player.getUUID(), 0L);
		boolean triggerTempest = heldTicks >= TEMPEST_CHARGE_TICKS && now >= cdUntil;

		Vec3 lookDir = player.getLookAngle().normalize();
		Vec3 eyePos = player.getEyePosition();
		EquipmentSlot slot = (player.getUsedItemHand() == InteractionHand.OFF_HAND)
			? EquipmentSlot.OFFHAND
			: EquipmentSlot.MAINHAND;

		if (triggerTempest) {
			// ULTIMATE — Thương Long Xuyên Vân Tiễn (Cloudspire Piercing Tempest, 7s CD)
			TEMPEST_COOLDOWN_UNTIL.put(player.getUUID(), now + TEMPEST_COOLDOWN_TICKS);

			CloudspireGaleArrowEntity.spawnShot(sl, player, lookDir, TEMPEST_DAMAGE, true, 1.0f);

			// Layered wind-cannon SFX: BREEZE_WIND_CHARGE_BURST (1.1f) + TRIDENT_RIPTIDE_3 (1.3f, vol 0.75f)
			sl.playSound(null, eyePos.x, eyePos.y, eyePos.z,
				SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 1.35f, 1.10f);
			sl.playSound(null, eyePos.x, eyePos.y, eyePos.z,
				SoundEvents.TRIDENT_RIPTIDE_3.value(), SoundSource.PLAYERS, 0.75f, 1.30f);

			GauntletEffectsS2CPacket.sendToNearby(
				sl, player.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
				eyePos.add(lookDir.scale(2.0)), 0.34f, 5, 18.0f
			);

			// Wind Backstep: recoil 0.45 opposite shot + lift vy = +0.32 + 30 ticks 100% fall immunity!
			Vec3 recoil = lookDir.scale(-0.45);
			Vec3 curVel = player.getDeltaMovement();
			player.setDeltaMovement(curVel.x * 0.35 + recoil.x, Math.max(curVel.y, 0.32), curVel.z * 0.35 + recoil.z);
			player.hurtMarked = true;
			player.resetFallDistance();
			WIND_SAFE_FALL_UNTIL.put(player.getUUID(), now + WIND_SAFE_FALL_TICKS);

			sl.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.35, player.getZ(), 7, 0.32, 0.14, 0.32, 0.06);
		} else {
			// NORMAL SHOT — Phong Tinh Tiễn (Gale Crystal Shot: full 10.5f at >= 0.65s, proportional if early; lightning at >= 45% pull)
			float pullProgress = Mth.clamp(heldTicks / (float) NORMAL_FULL_DRAW_TICKS, 0.0f, 1.0f);
			float drawPower = Mth.clamp(pullProgress, 0.25f, 1.0f);
			float shotDamage = NORMAL_FULL_DAMAGE * drawPower;

			CloudspireGaleArrowEntity.spawnShot(sl, player, lookDir, shotDamage, false, pullProgress);

			// Crisp wind-release SFX: ARROW_SHOOT (pitch 1.35f) + TRIDENT_THROW (pitch 1.5f)
			sl.playSound(null, eyePos.x, eyePos.y, eyePos.z,
				SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.15f, 1.35f);
			sl.playSound(null, eyePos.x, eyePos.y, eyePos.z,
				SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.75f, 1.50f);
		}

		stack.hurtAndBreak(1, player, slot);
	}

	private static void tickServerEffects(MinecraftServer server) {
		long now = server.overworld().getGameTime();

		if (!WIND_SAFE_FALL_UNTIL.isEmpty()) {
			WIND_SAFE_FALL_UNTIL.entrySet().removeIf(entry -> {
				if (now > entry.getValue()) {
					return true;
				}
				ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
				if (player == null || !player.isAlive()) {
					return true;
				}
				player.resetFallDistance();
				return false;
			});
		}

		cleanupCounter++;
		if (cleanupCounter >= 100) {
			cleanupCounter = 0;
			TEMPEST_COOLDOWN_UNTIL.entrySet().removeIf(e -> now > e.getValue());
		}
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.cloudspire_wind_wing_greatbow.passive").withStyle(ChatFormatting.AQUA));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.cloudspire_wind_wing_greatbow.normal").withStyle(ChatFormatting.WHITE));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.cloudspire_wind_wing_greatbow.skill").withStyle(ChatFormatting.GOLD));
	}

	@Override
	public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
		if (clientRenderBridge != null) {
			clientRenderBridge.accept(consumer);
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "greatbow_controller", 2, state -> state.setAndContinue(ANIM_IDLE)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


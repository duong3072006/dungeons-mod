package com.chroniclekeeps.item;

import com.chroniclekeeps.ChronicleKeepsMod;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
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

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Trường Kích Sừng Hươu Hư Không ({@code chroniclekeeps:hollow_stag_halberd}) — 3D Boss Halberd
 * dropped 100% by {@link com.chroniclekeeps.entity.HollowStagEntity} in Cursed Manor.
 *
 * <ul>
 *   <li><b>Stats:</b> 2600 durability, {@code 11.5} Attack Damage ({@code +10.5} modifier), {@code 1.15} Attack Speed
 *       ({@code -2.85} modifier), {@code +1.0} block Melee Reach, {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Melee Passive:</b> Inflicts {@code WITHER I} ({@code 3.0s}) &amp; {@code WEAKNESS I} ({@code 2.5s})
 *       with {@code WITCH} &amp; {@code REVERSE_PORTAL} sparks.</li>
 *   <li><b>Right-Click Active — Lộc Giác Phán Quyết / Antler Execution (CD 7s / 140t):</b>
 *       <ul>
 *         <li><b>Phase 1 (Leap):</b> Launches forward ({@code 0.85}) &amp; upward ({@code 0.52}) with fall-damage
 *             immunity and trailing purple Void wisps.</li>
 *         <li><b>Phase 2 (Impact Slam):</b> Triggers on landing (or after {@code 14} ticks max), erupting 6 vertical
 *             3.5-block Void energy pillars &amp; a 3D shockwave dome (5.0b radius) dealing {@code 14.0f} void magic
 *             damage, launching foes ({@code vy = +0.65}), and inflicting {@code WITHER II} (4s) + {@code SLOWNESS III} (3s).</li>
 *         <li><b>Execution &amp; Drain:</b> Enemies below {@code 35%} HP OR afflicted with {@code WITHER} suffer
 *             {@code +40%} execution damage ({@code 19.6f}) with {@code DRAGON_BREATH} bursts and heal the wielder
 *             {@code 3.0f} HP per target (capped at {@code 8.0f} HP per cast).</li>
 *       </ul>
 *   </li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaks,
 *       ZERO block placements, ZERO floor magic circles.</li>
 * </ul>
 */
public class HollowStagHalberdItem extends Item implements GeoItem {
	public static final int SKILL_COOLDOWN_TICKS = 140; // 7 seconds
	private static final int MAX_LEAP_TICKS = 14;
	private static final double SLAM_RADIUS = 5.0;
	private static final float SLAM_BASE_DAMAGE = 14.0f;
	private static final float EXECUTION_MULTIPLIER = 1.40f; // +40% bonus vs <35% HP or Withered
	private static final float EXECUTION_HEAL_PER_TARGET = 3.0f;
	private static final float EXECUTION_HEAL_CAP = 8.0f;

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.hollow_stag_halberd.idle");
	private static final RawAnimation ANIM_SLASH =
		RawAnimation.begin().thenPlay("animation.hollow_stag_halberd.slash");

	private static final DustParticleOptions VOID_PURPLE_DUST =
		new DustParticleOptions(new Vector3f(0.72f, 0.16f, 1.0f), 1.30f);

	// Client-only render bridge populated exclusively from ChronicleKeepsClientMod (ZERO client imports here!)
	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;

	// Server-authoritative active leap-slam states keyed by player UUID
	private static final Map<UUID, ActiveHalberdLeap> ACTIVE_LEAPS = new ConcurrentHashMap<>();
	private static boolean serverEventsRegistered = false;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public HollowStagHalberdItem() {
		super(new Item.Properties()
			.durability(2600)
			.rarity(Rarity.EPIC)
			.fireResistant()
			.attributes(createHalberdAttributes()));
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
		ServerTickEvents.END_SERVER_TICK.register(HollowStagHalberdItem::tickActiveLeaps);
	}

	public static ItemAttributeModifiers createHalberdAttributes() {
		return ItemAttributeModifiers.builder()
			.add(
				Attributes.ATTACK_DAMAGE,
				new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 10.5, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ATTACK_SPEED,
				new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.85, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ENTITY_INTERACTION_RANGE,
				new AttributeModifier(ChronicleKeepsMod.id("hollow_stag_halberd_reach"), 1.0, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.CURSED_STAG_HEART)
			|| repairCandidate.is(ModItems.HOLLOW_ANTLER_FRAGMENT)
			|| repairCandidate.is(Items.NETHERITE_INGOT)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	@Override
	public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		if (attacker.level() instanceof ServerLevel sl) {
			// Passive: WITHER I (3.0s = 60t) + WEAKNESS I (2.5s = 50t) + Void particle burst
			target.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0));
			target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 50, 0));

			double cx = target.getX();
			double cy = target.getY() + target.getBbHeight() * 0.55;
			double cz = target.getZ();

			sl.playSound(null, cx, cy, cz, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.70f, 0.80f);
			sl.sendParticles(ParticleTypes.WITCH, cx, cy, cz, 10, 0.38, 0.40, 0.38, 0.06);
			sl.sendParticles(ParticleTypes.REVERSE_PORTAL, cx, cy, cz, 12, 0.35, 0.38, 0.35, 0.08);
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
			this.triggerAnim(player, geoId, "halberd_controller", "slash");

			startAntlerExecutionLeap(sl, player, stack, usedHand, geoId);
			player.getCooldowns().addCooldown(this, SKILL_COOLDOWN_TICKS);
		}

		player.swing(usedHand, false);
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	/**
	 * Phase 1 — Tung Người Bổ Rìu (Leap):
	 * Launches the player forward (0.85) &amp; upward (0.52) with 100% fall-damage immunity and Void trail.
	 */
	private void startAntlerExecutionLeap(
		ServerLevel sl,
		Player player,
		ItemStack stack,
		InteractionHand hand,
		long geoId
	) {
		Vec3 flatFwd = computeHorizontalLook(player);

		player.setDeltaMovement(flatFwd.x * 0.85, 0.52, flatFwd.z * 0.85);
		player.hurtMarked = true;
		player.fallDistance = 0.0f;

		double px = player.getX();
		double py = player.getY() + 0.6;
		double pz = player.getZ();
		sl.playSound(null, px, py, pz, SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.25f, 0.65f);
		sl.playSound(null, px, py, pz, SoundEvents.WITHER_AMBIENT, SoundSource.PLAYERS, 0.50f, 1.35f);

		sl.sendParticles(ParticleTypes.WITCH, px, py, pz, 16, 0.55, 0.35, 0.55, 0.08);
		sl.sendParticles(ParticleTypes.REVERSE_PORTAL, px, py, pz, 18, 0.50, 0.35, 0.50, 0.10);

		ACTIVE_LEAPS.put(player.getUUID(), new ActiveHalberdLeap(this, sl.dimension(), geoId));
		stack.hurtAndBreak(3, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
	}

	private static void tickActiveLeaps(MinecraftServer server) {
		if (ACTIVE_LEAPS.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, ActiveHalberdLeap>> it = ACTIVE_LEAPS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, ActiveHalberdLeap> entry = it.next();
			UUID playerUuid = entry.getKey();
			ActiveHalberdLeap leap = entry.getValue();
			ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
			if (player == null || !player.isAlive() || !player.level().dimension().equals(leap.dimension)) {
				it.remove();
				continue;
			}

			ServerLevel sl = player.serverLevel();
			// Full fall-damage immunity throughout the entire leap & slam
			player.fallDistance = 0.0f;
			leap.ticksElapsed++;

			// Trailing purple Void particles behind the airborne wielder
			double tx = player.getX();
			double ty = player.getY() + player.getBbHeight() * 0.45;
			double tz = player.getZ();
			sl.sendParticles(ParticleTypes.WITCH, tx, ty, tz, 4, 0.25, 0.25, 0.25, 0.03);
			sl.sendParticles(ParticleTypes.REVERSE_PORTAL, tx, ty, tz, 5, 0.28, 0.25, 0.28, 0.05);

			boolean landed = leap.ticksElapsed >= 3 && player.onGround();
			boolean timedOut = leap.ticksElapsed >= MAX_LEAP_TICKS;
			if (landed || timedOut) {
				it.remove();
				executeAntlerSlam(sl, player, leap);
			}
		}
	}

	/**
	 * Phase 2 — Đập Chấn &amp; Bùng Nổ Cột Hư Không 3D (Impact Slam):
	 * Erupts 6 vertical 3.5-block Void energy pillars + 3D dome burst (ZERO floor circles, ZERO block edits),
	 * deals 14.0f void magic damage in 5.0b radius (+40% Execution &amp; 3.0 HP drain up to 8.0 HP vs &lt;35% HP or Withered).
	 */
	private static void executeAntlerSlam(ServerLevel sl, ServerPlayer player, ActiveHalberdLeap leap) {
		player.fallDistance = 0.0f;
		leap.item.triggerAnim(player, leap.geoId, "halberd_controller", "slash");

		Vec3 flatFwd = computeHorizontalLook(player);
		Vec3 impact = player.position().add(flatFwd.x * 1.5, 0.0, flatFwd.z * 1.5);

		// Heavy impact audio + camera shake
		sl.playSound(null, impact.x, impact.y + 0.5, impact.z,
			SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.60f, 0.55f);
		sl.playSound(null, impact.x, impact.y + 0.5, impact.z,
			SoundEvents.IRON_GOLEM_DAMAGE, SoundSource.PLAYERS, 1.25f, 0.60f);

		GauntletEffectsS2CPacket.sendToNearby(
			sl, player.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
			impact, 0.42f, 8, 18.0f
		);

		// 1. Six Vertical 3.5-block 3D Void Energy Pillars (1 center + 5 radial columns — ZERO floor circles!)
		spawnVerticalVoidPillar(sl, impact.x, impact.y, impact.z, 3.8);
		double baseYaw = Math.atan2(flatFwd.z, flatFwd.x);
		for (int i = 0; i < 5; i++) {
			double angle = baseYaw + (i * (Math.PI * 2.0 / 5.0));
			double dist = (i % 2 == 0) ? 2.55 : 3.75;
			double px = impact.x + Math.cos(angle) * dist;
			double pz = impact.z + Math.sin(angle) * dist;
			spawnVerticalVoidPillar(sl, px, impact.y, pz, 3.5);
		}

		// 2. 3D Hemispherical Dome Shockwave Burst rising mid-air above the impact point
		for (int ring = 1; ring <= 3; ring++) {
			double elev = ring * 0.72;
			double rad = Math.sqrt(Math.max(0.25, 9.0 - elev * elev * 1.35));
			int pts = 8 + ring * 2;
			for (int k = 0; k < pts; k++) {
				double a = (k / (double) pts) * Math.PI * 2.0 + ring * 0.4;
				double dx = impact.x + Math.cos(a) * rad;
				double dy = impact.y + 0.45 + elev;
				double dz = impact.z + Math.sin(a) * rad;
				sl.sendParticles(ParticleTypes.WITCH, dx, dy, dz, 2, 0.14, 0.12, 0.14, 0.04);
				sl.sendParticles(ParticleTypes.REVERSE_PORTAL, dx, dy, dz, 2, 0.16, 0.14, 0.16, 0.06);
			}
		}
		sl.sendParticles(ParticleTypes.EXPLOSION, impact.x, impact.y + 1.0, impact.z, 3, 1.35, 0.65, 1.35, 0.0);
		sl.sendParticles(ParticleTypes.CRIT, impact.x, impact.y + 1.1, impact.z, 26, 2.20, 0.90, 2.20, 0.25);

		// 3. Damage, Launch, Debuffs & Execution Life-Drain within 5.0-block radius (never harms owner/allies)
		DamageSource magicSource = sl.damageSources().indirectMagic(player, player);
		AABB slamBox = new AABB(
			impact.x - SLAM_RADIUS, impact.y - 2.0, impact.z - SLAM_RADIUS,
			impact.x + SLAM_RADIUS, impact.y + 4.2, impact.z + SLAM_RADIUS
		);
		float totalHealed = 0.0f;

		for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, slamBox, e ->
			e.isAlive()
				&& !e.isSpectator()
				&& !e.getUUID().equals(player.getUUID())
				&& !e.isAlliedTo(player)
		)) {
			double dx = target.getX() - impact.x;
			double dz = target.getZ() - impact.z;
			if (dx * dx + dz * dz > SLAM_RADIUS * SLAM_RADIUS) {
				continue;
			}

			// Evaluate Execution trigger BEFORE applying the slam's Wither II so combos with melee passive shine!
			boolean isExecuted = (target.getHealth() < target.getMaxHealth() * 0.35f)
				|| target.hasEffect(MobEffects.WITHER);
			float dmg = isExecuted ? (SLAM_BASE_DAMAGE * EXECUTION_MULTIPLIER) : SLAM_BASE_DAMAGE;

			target.hurt(magicSource, dmg);
			target.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1));             // Wither II (4s)
			target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));  // Slowness III (3s)

			// Launch upward (+0.65) & gently outward
			double dist = Math.sqrt(dx * dx + dz * dz);
			double outX = dist > 0.05 ? (dx / dist) * 0.42 : flatFwd.x * 0.42;
			double outZ = dist > 0.05 ? (dz / dist) * 0.42 : flatFwd.z * 0.42;
			target.setDeltaMovement(outX, 0.65, outZ);
			target.hurtMarked = true;

			if (isExecuted) {
				double ex = target.getX();
				double ey = target.getY() + target.getBbHeight() * 0.55;
				double ez = target.getZ();
				sl.playSound(null, ex, ey, ez, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.15f, 0.70f);
				sl.sendParticles(ParticleTypes.DRAGON_BREATH, ex, ey, ez, 22, 0.48, 0.55, 0.48, 0.09);

				// Life-drain: heal 3.0 HP per executed target, capped at 8.0 HP per cast
				if (totalHealed < EXECUTION_HEAL_CAP) {
					float heal = Math.min(EXECUTION_HEAL_PER_TARGET, EXECUTION_HEAL_CAP - totalHealed);
					player.heal(heal);
					totalHealed += heal;
				}

				// Siphon trail of WITCH particles flying from the executed enemy back into the player!
				Vec3 from = new Vec3(ex, ey, ez);
				Vec3 to = player.position().add(0.0, player.getBbHeight() * 0.55, 0.0);
				for (int step = 1; step <= 8; step++) {
					double t = step / 8.0;
					double sx = Mth.lerp(t, from.x, to.x);
					double sy = Mth.lerp(t, from.y, to.y) + Math.sin(t * Math.PI) * 0.55;
					double sz = Mth.lerp(t, from.z, to.z);
					sl.sendParticles(ParticleTypes.WITCH, sx, sy, sz, 2, 0.06, 0.06, 0.06, 0.01);
				}
			}
		}
	}

	private static void spawnVerticalVoidPillar(ServerLevel sl, double x, double baseY, double z, double height) {
		int steps = 9;
		for (int i = 0; i <= steps; i++) {
			double y = baseY + 0.15 + (i / (double) steps) * height;
			sl.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y, z, 3, 0.16, 0.12, 0.16, 0.03);
			sl.sendParticles(ParticleTypes.WITCH, x, y, z, 2, 0.18, 0.10, 0.18, 0.02);
			if (i % 2 == 0) {
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, x, y, z, 2, 0.14, 0.08, 0.14, 0.02);
				sl.sendParticles(VOID_PURPLE_DUST, x, y, z, 1, 0.14, 0.08, 0.14, 0.0);
			}
		}
	}

	private static Vec3 computeHorizontalLook(Player player) {
		Vec3 look = player.getLookAngle();
		Vec3 flatFwd = new Vec3(look.x, 0.0, look.z);
		if (flatFwd.lengthSqr() < 1.0E-4) {
			float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
			return new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		}
		return flatFwd.normalize();
	}

	private static final class ActiveHalberdLeap {
		private final HollowStagHalberdItem item;
		private final ResourceKey<Level> dimension;
		private final long geoId;
		private int ticksElapsed = 0;

		private ActiveHalberdLeap(HollowStagHalberdItem item, ResourceKey<Level> dimension, long geoId) {
			this.item = item;
			this.dimension = dimension;
			this.geoId = geoId;
		}
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.hollow_stag_halberd.passive").withStyle(ChatFormatting.DARK_PURPLE));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.hollow_stag_halberd.skill").withStyle(ChatFormatting.LIGHT_PURPLE));
	}

	@Override
	public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
		if (clientRenderBridge != null) {
			clientRenderBridge.accept(consumer);
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "halberd_controller", 2, state -> state.setAndContinue(ANIM_IDLE))
			.triggerableAnim("slash", ANIM_SLASH));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}

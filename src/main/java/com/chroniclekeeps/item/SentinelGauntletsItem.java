package com.chroniclekeeps.item;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.SentinelEarthSpikeEntity;
import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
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
import net.minecraft.world.level.block.Blocks;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Quyền Giáp Thạch Thần ({@code chroniclekeeps:sentinel_gauntlets}) — Dual-Wielded Stone &amp; Emerald Relic Gauntlets
 * dropped 100% by {@link com.chroniclekeeps.entity.JungleSentinelEntity}.
 *
 * <ul>
 *   <li><b>Stats:</b> 2500 durability (repairable with Emerald or Mossy Stone Bricks), {@code +10.0} Attack Damage
 *       (11.0 total), {@code 1.25} Attack Speed, {@code +1.5} Attack Knockback, {@code +2.0} Armor while held,
 *       {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Dual-Wielding (1 Slot):</b> Holding in Main Hand with empty Offhand automatically renders symmetrical
 *       Right &amp; Left 3D GeckoLib gauntlets in both First-Person and Third-Person.</li>
 *   <li><b>Alternating Punches:</b> Left-click melee strikes alternate Right -> Left punches with heavy stone impact
 *       audio and emerald sparks.</li>
 *   <li><b>Right-Click (CD 5s / 100t):</b> Linear Seismic Earth Spike Chain (7 staggered 3D spikes out to ~12b).</li>
 *   <li><b>Shift + Right-Click (CD 10s / 200t):</b> 360° Seismic Ring (Mayan floor seal + 8 radial outward 3D spikes
 *       at r=3.2b + knockback shockwave).</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports (client GeoRenderProvider bridged
 *       exclusively from {@code ChronicleKeepsClientMod}). ZERO block destruction.</li>
 * </ul>
 */
public class SentinelGauntletsItem extends Item implements GeoItem {
	public static final int COOLDOWN_LINE_TICKS = 100; // 5 seconds
	public static final int COOLDOWN_RING_TICKS = 200; // 10 seconds

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.sentinel_gauntlets.idle");
	private static final RawAnimation ANIM_SLAM =
		RawAnimation.begin().thenPlay("animation.sentinel_gauntlets.slam");

	private static final DustParticleOptions EMERALD_SPARK =
		new DustParticleOptions(new Vector3f(0.13f, 0.98f, 0.53f), 1.05f);

	// Client-only render provider bridge registered from ChronicleKeepsClientMod (keeps ZERO client imports here!)
	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;

	// Server-side alternating melee hand tracker per attacker UUID (true = next punch is Left)
	private static final Map<UUID, Boolean> NEXT_PUNCH_LEFT = new ConcurrentHashMap<>();

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public SentinelGauntletsItem() {
		super(new Item.Properties()
			.durability(2500)
			.rarity(Rarity.EPIC)
			.fireResistant()
			.attributes(createGauntletAttributes()));
		SingletonGeoAnimatable.registerSyncedAnimatable(this);
	}

	public static void registerClientRenderBridge(Consumer<Consumer<GeoRenderProvider>> bridge) {
		clientRenderBridge = bridge;
	}

	public static ItemAttributeModifiers createGauntletAttributes() {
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
				Attributes.ATTACK_KNOCKBACK,
				new AttributeModifier(ChronicleKeepsMod.id("sentinel_gauntlets_knockback"), 1.5, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ARMOR,
				new AttributeModifier(ChronicleKeepsMod.id("sentinel_gauntlets_armor"), 2.0, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.HAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(Items.EMERALD)
			|| repairCandidate.is(Items.MOSSY_STONE_BRICKS)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	@Override
	public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		if (attacker.level() instanceof ServerLevel sl) {
			boolean useLeft = NEXT_PUNCH_LEFT.merge(attacker.getUUID(), true, (prev, ignored) -> !prev);
			// Heavy stone knuckle punch sound + crisp 7-spark emerald impact burst
			sl.playSound(null, target.getX(), target.getY(), target.getZ(),
				SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 1.0f, 0.75f);
			sl.playSound(null, target.getX(), target.getY(), target.getZ(),
				SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.05f, 0.86f);
			sl.sendParticles(
				EMERALD_SPARK,
				target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
				7, 0.35, 0.35, 0.35, 0.08
			);
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSSY_STONE_BRICKS.defaultBlockState()),
				target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
				4, 0.25, 0.25, 0.25, 0.12
			);
			GauntletEffectsS2CPacket.sendToNearby(
				sl,
				attacker.getId(),
				useLeft ? GauntletEffectsS2CPacket.ACTION_PUNCH_LEFT : GauntletEffectsS2CPacket.ACTION_PUNCH_RIGHT,
				attacker.position(),
				0.12f,
				4,
				10.0f
			);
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

		boolean ringSlam = player.isShiftKeyDown();
		if (!level.isClientSide && level instanceof ServerLevel sl) {
			long geoId = GeoItem.getOrAssignId(stack, sl);
			this.triggerAnim(player, geoId, "gauntlet_controller", "slam");

			if (ringSlam) {
				executeSeismicRingSlam(sl, player, stack, usedHand);
				player.getCooldowns().addCooldown(this, COOLDOWN_RING_TICKS);
			} else {
				executeSeismicLineSlam(sl, player, stack, usedHand);
				player.getCooldowns().addCooldown(this, COOLDOWN_LINE_TICKS);
			}
		}

		player.swing(usedHand, false);
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	/**
	 * Right-Click — Linear Seismic Spike Chain (CD 5s):
	 * 7 staggered 3D earth spikes (2 ticks apart, 1.6b spacing out to ~12b, scale 0.85 -> 1.35, ±0.35b fissure zig-zag).
	 */
	private void executeSeismicLineSlam(ServerLevel sl, Player player, ItemStack stack, InteractionHand hand) {
		float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
		double fwdX = -Mth.sin(yawRad);
		double fwdZ =  Mth.cos(yawRad);
		double rightX = -fwdZ;
		double rightZ =  fwdX;

		Vec3 impactOrigin = player.position().add(fwdX * 1.55, 0.0, fwdZ * 1.55);
		double impactFloorY = SentinelEarthSpikeEntity.findTerrainFloorY(sl, impactOrigin.x, player.getY(), impactOrigin.z);
		if (!Double.isNaN(impactFloorY)) {
			impactOrigin = new Vec3(impactOrigin.x, impactFloorY, impactOrigin.z);
		}

		// Physical mossy-brick & dirt shattering burst at punch point + synced client dual-slam & camera shake (16b)
		GauntletEffectsS2CPacket.sendToNearby(
			sl, player.getId(), GauntletEffectsS2CPacket.ACTION_SLAM_LINE,
			impactOrigin, 0.44f, 9, 16.0f
		);

		sl.playSound(null, impactOrigin.x, impactOrigin.y, impactOrigin.z,
			SoundEvents.IRON_GOLEM_ATTACK, SoundSource.PLAYERS, 1.35f, 0.60f);
		sl.playSound(null, impactOrigin.x, impactOrigin.y, impactOrigin.z,
			SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 1.45f, 0.62f);
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSSY_STONE_BRICKS.defaultBlockState()),
			impactOrigin.x, impactOrigin.y + 0.35, impactOrigin.z,
			22, 0.85, 0.40, 0.85, 0.22
		);
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState()),
			impactOrigin.x, impactOrigin.y + 0.25, impactOrigin.z,
			14, 0.75, 0.30, 0.75, 0.16
		);
		sl.sendParticles(EMERALD_SPARK, impactOrigin.x, impactOrigin.y + 0.40, impactOrigin.z, 6, 0.55, 0.25, 0.55, 0.06);

		// Spawn 7 staggered 3D Earth Spikes along player's forward sight line (total reach ~12 blocks!)
		int count = 7;
		double refY = player.getY();
		for (int i = 0; i < count; i++) {
			double dist = 1.8 + i * 1.6;
			double zig = ((i % 2 == 0) ? 1.0 : -1.0) * (0.20 + sl.random.nextDouble() * 0.15);
			double sx = player.getX() + fwdX * dist + rightX * zig;
			double sz = player.getZ() + fwdZ * dist + rightZ * zig;
			float scale = 0.85f + (i / (float) (count - 1)) * 0.50f; // 0.85f -> 1.35f
			float yawJitter = player.getYRot() + (sl.random.nextFloat() - 0.5f) * 14.0f;
			int warmup = i * 2; // 2 ticks stagger per spike

			SentinelEarthSpikeEntity spike = SentinelEarthSpikeEntity.spawnSnapped(
				sl, player, sx, refY, sz, yawJitter, scale, warmup, (float) fwdX * 0.65f, (float) fwdZ * 0.65f
			);
			if (spike != null) {
				// Track terrain elevation seamlessly up/down stairs along the fissure!
				refY = spike.getY();
			}
		}

		stack.hurtAndBreak(3, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
	}

	/**
	 * Shift + Right-Click — 360° Seismic Ring Slam (CD 10s):
	 * Mayan emerald floor seal (r=5.5b) + simultaneous ring of 8 outward-pointing 3D Earth Spikes (r=3.2b) + AoE knockback.
	 */
	private void executeSeismicRingSlam(ServerLevel sl, Player player, ItemStack stack, InteractionHand hand) {
		Vec3 center = player.position();
		double floorY = SentinelEarthSpikeEntity.findTerrainFloorY(sl, center.x, center.y, center.z);
		if (!Double.isNaN(floorY)) {
			center = new Vec3(center.x, floorY, center.z);
		}

		// Heavy physical earth-shatter burst + synced client dual-fist smash & camera shake (18b)
		GauntletEffectsS2CPacket.sendToNearby(
			sl, player.getId(), GauntletEffectsS2CPacket.ACTION_SLAM_RING,
			center, 0.72f, 12, 18.0f
		);

		sl.playSound(null, center.x, center.y, center.z,
			SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.05f, 0.68f);
		sl.playSound(null, center.x, center.y, center.z,
			SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 1.65f, 0.55f);
		sl.playSound(null, center.x, center.y, center.z,
			SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 0.60f, 0.55f);

		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSSY_STONE_BRICKS.defaultBlockState()),
			center.x, center.y + 0.35, center.z,
			36, 2.1, 0.45, 2.1, 0.25
		);
		sl.sendParticles(
			new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState()),
			center.x, center.y + 0.28, center.z,
			24, 2.0, 0.35, 2.0, 0.20
		);
		sl.sendParticles(EMERALD_SPARK, center.x, center.y + 0.45, center.z, 10, 1.6, 0.35, 1.6, 0.06);

		// Immediate radial shockwave shove to break encirclements (never hurts caster!)
		AABB ringBox = player.getBoundingBox().inflate(5.2, 2.2, 5.2);
		for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, ringBox, e -> e.isAlive() && e != player && !e.isSpectator() && !e.isAlliedTo(player))) {
			Vec3 away = victim.position().subtract(center);
			double dist = Math.hypot(away.x, away.z);
			if (dist <= 5.2) {
				double nx = dist > 0.08 ? away.x / dist : 1.0;
				double nz = dist > 0.08 ? away.z / dist : 0.0;
				victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
				victim.setDeltaMovement(nx * 1.15, Math.max(victim.getDeltaMovement().y, 0.52), nz * 1.15);
				victim.hurtMarked = true;
			}
		}

		// Simultaneous 360° ring of 8 outward-angled 3D Earth Spikes at radius 3.2 blocks!
		int spikeCount = 8;
		double ringRadius = 3.2;
		for (int i = 0; i < spikeCount; i++) {
			double ang = (Math.PI * 2.0 * i) / spikeCount;
			double dirX = Math.cos(ang);
			double dirZ = Math.sin(ang);
			double sx = center.x + dirX * ringRadius;
			double sz = center.z + dirZ * ringRadius;
			// MC entity yaw where forward is (-sin(yaw), cos(yaw)) -> yaw = atan2(-dirX, dirZ)
			float outwardYaw = (float) (Mth.atan2(-dirX, dirZ) * Mth.RAD_TO_DEG);
			SentinelEarthSpikeEntity.spawnSnapped(
				sl, player, sx, center.y, sz, outwardYaw, 1.15f, i % 2, (float) dirX, (float) dirZ
			);
		}

		stack.hurtAndBreak(5, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.sentinel_gauntlets.dual").withStyle(ChatFormatting.GREEN));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.sentinel_gauntlets.line_skill").withStyle(ChatFormatting.AQUA));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.sentinel_gauntlets.ring_skill").withStyle(ChatFormatting.GOLD));
	}

	@Override
	public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
		if (clientRenderBridge != null) {
			clientRenderBridge.accept(consumer);
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "gauntlet_controller", 2, state -> state.setAndContinue(ANIM_IDLE))
			.triggerableAnim("slam", ANIM_SLAM));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


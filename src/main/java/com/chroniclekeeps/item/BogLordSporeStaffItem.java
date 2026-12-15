package com.chroniclekeeps.item;

import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import com.chroniclekeeps.registry.ModItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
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

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Pháp Trượng Bào Tử Đầm Lầy ({@code chroniclekeeps:bog_lord_spore_staff}) — 3D Boss Battle-Staff
 * dropped 100% by {@link com.chroniclekeeps.entity.SwampBogWardenEntity} in Swamp Sanctum.
 *
 * <ul>
 *   <li><b>Stats:</b> 2400 durability, {@code 8.5} Attack Damage ({@code +7.5} modifier), {@code 1.2} Attack Speed
 *       ({@code -2.8} modifier), {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Melee Passive:</b> Inflicts Poison II ({@code 3s}) + Slowness I ({@code 2s}) with spore blossom &amp;
 *       sneeze toxin bursts.</li>
 *   <li><b>Right-Click Active — Bão Bào Tử Đầm Lầy (CD 6s / 120t):</b> Launches a large toxic spore orb straight
 *       16 blocks; on entity/wall impact or max range, detonates into a volumetric 3D floating spore cloud
 *       (radius {@code 4.5} blocks, duration {@code 3.5s}) dealing {@code 12.0} instant damage + {@code 2.5} damage
 *       every {@code 0.5s}, plus Poison II ({@code 4s}) &amp; Slowness III ({@code 2.5s}).</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block destruction,
 *       ZERO water/poison/mushroom/root block placement, ZERO floor magic circles.</li>
 * </ul>
 */
public class BogLordSporeStaffItem extends Item implements GeoItem {
	public static final int SKILL_COOLDOWN_TICKS = 120; // 6 seconds
	private static final int ORB_RANGE_TICKS = 16;      // 1.0 block/tick -> 16 blocks straight
	private static final double CLOUD_RADIUS = 4.5;
	private static final int CLOUD_DURATION_TICKS = 70; // 3.5 seconds
	private static final float DETONATE_DAMAGE = 12.0f;
	private static final float CLOUD_TICK_DAMAGE = 2.5f;

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.bog_lord_spore_staff.idle");
	private static final RawAnimation ANIM_CAST =
		RawAnimation.begin().thenPlay("animation.bog_lord_spore_staff.cast");

	private static final DustParticleOptions SPORE_LIME_DUST =
		new DustParticleOptions(new Vector3f(0.33f, 1.0f, 0.13f), 1.35f);
	private static final DustParticleOptions SPORE_DEEP_DUST =
		new DustParticleOptions(new Vector3f(0.08f, 0.56f, 0.08f), 1.55f);

	// Client-only render provider bridge registered exclusively from ChronicleKeepsClientMod (ZERO client imports!)
	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;

	private static final List<SporeStormOrb> ACTIVE_ORBS = new CopyOnWriteArrayList<>();
	private static final List<SporeStormCloud> ACTIVE_CLOUDS = new CopyOnWriteArrayList<>();
	private static boolean serverEventsRegistered = false;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public BogLordSporeStaffItem() {
		super(new Item.Properties()
			.durability(2400)
			.rarity(Rarity.EPIC)
			.fireResistant()
			.attributes(createStaffAttributes()));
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
		ServerTickEvents.END_SERVER_TICK.register(BogLordSporeStaffItem::tickServerEffects);
	}

	public static ItemAttributeModifiers createStaffAttributes() {
		return ItemAttributeModifiers.builder()
			.add(
				Attributes.ATTACK_DAMAGE,
				new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 7.5, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ATTACK_SPEED,
				new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.8, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.BOG_HEART)
			|| repairCandidate.is(ModItems.GLOWING_MIRE_CAP)
			|| repairCandidate.is(Items.SLIME_BALL)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	@Override
	public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		if (attacker.level() instanceof ServerLevel sl) {
			// Passive: Poison II (3s = 60t) + Slowness I (2s = 40t) + light toxic spore burst
			target.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 1));
			target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0));

			double cx = target.getX();
			double cy = target.getY() + target.getBbHeight() * 0.55;
			double cz = target.getZ();

			sl.playSound(null, cx, cy, cz, SoundEvents.SPORE_BLOSSOM_BREAK, SoundSource.PLAYERS, 0.70f, 1.18f);
			sl.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, cx, cy, cz, 12, 0.45, 0.45, 0.45, 0.05);
			sl.sendParticles(ParticleTypes.SNEEZE, cx, cy, cz, 6, 0.32, 0.32, 0.32, 0.05);
			sl.sendParticles(SPORE_LIME_DUST, cx, cy, cz, 6, 0.35, 0.35, 0.35, 0.02);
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
			this.triggerAnim(player, geoId, "staff_controller", "cast");

			launchSporeStormOrb(sl, player, stack, usedHand);
			player.getCooldowns().addCooldown(this, SKILL_COOLDOWN_TICKS);
		}

		player.swing(usedHand, false);
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	/**
	 * Right-Click Active — Bão Bào Tử Đầm Lầy (CD 6s):
	 * Fires a large toxic spore orb straight 16 blocks that detonates into a 3D volumetric spore storm cloud.
	 */
	private void launchSporeStormOrb(ServerLevel sl, Player player, ItemStack stack, InteractionHand hand) {
		Vec3 dir = player.getLookAngle().normalize();
		Vec3 muzzle = player.getEyePosition().add(dir.scale(1.35)).add(0.0, -0.15, 0.0);

		sl.playSound(null, muzzle.x, muzzle.y, muzzle.z,
			SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 1.35f, 0.70f);
		sl.playSound(null, muzzle.x, muzzle.y, muzzle.z,
			SoundEvents.SPORE_BLOSSOM_BREAK, SoundSource.PLAYERS, 0.85f, 0.90f);

		GauntletEffectsS2CPacket.sendToNearby(
			sl, player.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
			muzzle, 0.22f, 5, 14.0f
		);

		// Cast flash at the staff's glowing crystal crown
		sl.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, muzzle.x, muzzle.y, muzzle.z, 18, 0.45, 0.45, 0.45, 0.08);
		sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, muzzle.x, muzzle.y, muzzle.z, 10, 0.40, 0.40, 0.40, 0.06);
		sl.sendParticles(ParticleTypes.ITEM_SLIME, muzzle.x, muzzle.y, muzzle.z, 8, 0.30, 0.30, 0.30, 0.10);

		ACTIVE_ORBS.add(new SporeStormOrb(sl.dimension(), player.getUUID(), muzzle, dir));
		stack.hurtAndBreak(3, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
	}

	private static void tickServerEffects(MinecraftServer server) {
		if (!ACTIVE_ORBS.isEmpty()) {
			for (SporeStormOrb orb : ACTIVE_ORBS) {
				ServerLevel sl = server.getLevel(orb.dimension);
				if (sl == null || !orb.step(sl)) {
					ACTIVE_ORBS.remove(orb);
				}
			}
		}
		if (!ACTIVE_CLOUDS.isEmpty()) {
			for (SporeStormCloud cloud : ACTIVE_CLOUDS) {
				ServerLevel sl = server.getLevel(cloud.dimension);
				if (sl == null || !cloud.step(sl)) {
					ACTIVE_CLOUDS.remove(cloud);
				}
			}
		}
	}

	private static boolean isValidHostileTarget(LivingEntity target, UUID ownerUuid, Player owner) {
		return target.isAlive()
			&& !target.isSpectator()
			&& !target.getUUID().equals(ownerUuid)
			&& (owner == null || !target.isAlliedTo(owner));
	}

	/**
	 * Server-authoritative toxic spore orb flying straight 16 blocks (0 block breaks, 0 block placements).
	 */
	private static final class SporeStormOrb {
		private final ResourceKey<Level> dimension;
		private final UUID ownerUuid;
		private Vec3 pos;
		private final Vec3 dir;
		private int ticksElapsed = 0;

		private SporeStormOrb(ResourceKey<Level> dimension, UUID ownerUuid, Vec3 startPos, Vec3 dir) {
			this.dimension = dimension;
			this.ownerUuid = ownerUuid;
			this.pos = startPos;
			this.dir = dir;
		}

		private boolean step(ServerLevel sl) {
			Player owner = sl.getServer().getPlayerList().getPlayer(this.ownerUuid);
			boolean hit = false;

			// Advance 1.0 block/tick in 2 clean half-steps so fast mobs & thin walls never tunnel
			for (int sub = 0; sub < 2; sub++) {
				Vec3 next = this.pos.add(this.dir.scale(0.5));
				BlockPos bp = BlockPos.containing(next.x, next.y, next.z);
				if (!sl.isLoaded(bp) || !sl.getBlockState(bp).getCollisionShape(sl, bp).isEmpty()) {
					hit = true;
					break;
				}
				this.pos = next;
				AABB hitBox = new AABB(
					this.pos.x - 1.10, this.pos.y - 1.10, this.pos.z - 1.10,
					this.pos.x + 1.10, this.pos.y + 1.10, this.pos.z + 1.10
				);
				List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class, hitBox,
					e -> isValidHostileTarget(e, this.ownerUuid, owner));
				if (!victims.isEmpty()) {
					hit = true;
					break;
				}
			}

			// Dense toxic orb core & trailing spore plumes
			sl.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, this.pos.x, this.pos.y, this.pos.z, 10, 0.36, 0.36, 0.36, 0.04);
			sl.sendParticles(ParticleTypes.ITEM_SLIME, this.pos.x, this.pos.y, this.pos.z, 8, 0.28, 0.28, 0.28, 0.06);
			sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.pos.x, this.pos.y, this.pos.z, 6, 0.34, 0.34, 0.34, 0.03);
			sl.sendParticles(SPORE_LIME_DUST, this.pos.x, this.pos.y, this.pos.z, 5, 0.24, 0.24, 0.24, 0.0);

			this.ticksElapsed++;
			if (hit || this.ticksElapsed >= ORB_RANGE_TICKS) {
				detonateIntoCloud(sl, owner);
				return false;
			}
			return true;
		}

		private void detonateIntoCloud(ServerLevel sl, Player owner) {
			sl.playSound(null, this.pos.x, this.pos.y, this.pos.z,
				SoundEvents.PUFFER_FISH_BLOW_UP, SoundSource.PLAYERS, 1.40f, 0.85f);
			sl.playSound(null, this.pos.x, this.pos.y, this.pos.z,
				SoundEvents.SPORE_BLOSSOM_BREAK, SoundSource.PLAYERS, 1.50f, 0.72f);

			if (owner != null) {
				GauntletEffectsS2CPacket.sendToNearby(
					sl, owner.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
					this.pos, 0.38f, 8, 18.0f
				);
			}

			// Dense 3D spherical spore detonation burst (ZERO floor circles, ZERO block edits!)
			sl.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, this.pos.x, this.pos.y, this.pos.z, 56, 2.2, 1.4, 2.2, 0.14);
			sl.sendParticles(ParticleTypes.ITEM_SLIME, this.pos.x, this.pos.y, this.pos.z, 34, 1.9, 1.2, 1.9, 0.20);
			sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.pos.x, this.pos.y, this.pos.z, 26, 2.1, 1.3, 2.1, 0.10);
			sl.sendParticles(ParticleTypes.SNEEZE, this.pos.x, this.pos.y, this.pos.z, 24, 1.8, 1.1, 1.8, 0.12);
			sl.sendParticles(SPORE_LIME_DUST, this.pos.x, this.pos.y, this.pos.z, 24, 1.8, 1.1, 1.8, 0.02);

			// Instant detonation toxic burst damage (12.0f) + Poison II (4s) + Slowness III (2.5s) within 4.5 blocks
			DamageSource burstSource = owner != null
				? sl.damageSources().indirectMagic(owner, owner)
				: sl.damageSources().magic();
			AABB burstBox = new AABB(
				this.pos.x - CLOUD_RADIUS, this.pos.y - 2.6, this.pos.z - CLOUD_RADIUS,
				this.pos.x + CLOUD_RADIUS, this.pos.y + 2.8, this.pos.z + CLOUD_RADIUS
			);
			double rSq = CLOUD_RADIUS * CLOUD_RADIUS;
			for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, burstBox,
				e -> isValidHostileTarget(e, this.ownerUuid, owner))) {
				double dx = target.getX() - this.pos.x;
				double dz = target.getZ() - this.pos.z;
				double dy = (target.getY() + target.getBbHeight() * 0.5) - this.pos.y;
				if (dx * dx + dz * dz <= rSq && Math.abs(dy) <= 3.0) {
					target.hurt(burstSource, DETONATE_DAMAGE);
					target.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 1));             // Poison II (4s)
					target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 2)); // Slowness III (2.5s)
				}
			}

			ACTIVE_CLOUDS.add(new SporeStormCloud(this.dimension, this.ownerUuid, this.pos));
		}
	}

	/**
	 * Floating 3D volumetric toxic spore cloud (radius 4.5b, duration 3.5s = 70t):
	 * deals 2.5 damage every 0.5s + Poison II (4s) &amp; Slowness III (2.5s). ZERO floor circles, ZERO block edits.
	 */
	private static final class SporeStormCloud {
		private final ResourceKey<Level> dimension;
		private final UUID ownerUuid;
		private final Vec3 center;
		private int ticksElapsed = 0;

		private SporeStormCloud(ResourceKey<Level> dimension, UUID ownerUuid, Vec3 center) {
			this.dimension = dimension;
			this.ownerUuid = ownerUuid;
			this.center = center;
		}

		private boolean step(ServerLevel sl) {
			if (this.ticksElapsed >= CLOUD_DURATION_TICKS) {
				return false;
			}

			// Volumetric 3D suspended spore haze (random interior ball points — strictly NO flat floor rings!)
			RandomSource rng = sl.random;
			for (int i = 0; i < 6; i++) {
				double u = rng.nextDouble();
				double r = CLOUD_RADIUS * Math.cbrt(u);
				double theta = rng.nextDouble() * Math.PI * 2.0;
				double phi = Math.acos(2.0 * rng.nextDouble() - 1.0);
				double px = this.center.x + r * Math.sin(phi) * Math.cos(theta);
				double py = this.center.y + r * Math.cos(phi) * 0.55;
				double pz = this.center.z + r * Math.sin(phi) * Math.sin(theta);

				if (i < 2) {
					sl.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, px, py, pz, 1, 0.25, 0.20, 0.25, 0.02);
				} else if (i == 2) {
					sl.sendParticles(ParticleTypes.SNEEZE, px, py, pz, 1, 0.20, 0.15, 0.20, 0.02);
				} else if (i == 3) {
					sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, px, py, pz, 1, 0.18, 0.15, 0.18, 0.02);
				} else if (i == 4) {
					sl.sendParticles(SPORE_LIME_DUST, px, py, pz, 1, 0.22, 0.18, 0.22, 0.0);
				} else {
					sl.sendParticles(SPORE_DEEP_DUST, px, py, pz, 1, 0.22, 0.18, 0.22, 0.0);
				}
			}
			if (this.ticksElapsed % 4 == 0) {
				sl.sendParticles(ParticleTypes.ITEM_SLIME,
					this.center.x, this.center.y + 0.25, this.center.z,
					4, CLOUD_RADIUS * 0.50, 0.75, CLOUD_RADIUS * 0.50, 0.04);
			}

			// Every 10 ticks (0.5s): deal 2.5f sustained spore damage + refresh Poison II (4s) & Slowness III (2.5s)
			if (this.ticksElapsed > 0 && this.ticksElapsed % 10 == 0) {
				Player owner = sl.getServer().getPlayerList().getPlayer(this.ownerUuid);
				DamageSource dotSource = owner != null
					? sl.damageSources().indirectMagic(owner, owner)
					: sl.damageSources().magic();

				AABB box = new AABB(
					this.center.x - CLOUD_RADIUS, this.center.y - 2.6, this.center.z - CLOUD_RADIUS,
					this.center.x + CLOUD_RADIUS, this.center.y + 2.8, this.center.z + CLOUD_RADIUS
				);
				double rSq = CLOUD_RADIUS * CLOUD_RADIUS;
				for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, box,
					e -> isValidHostileTarget(e, this.ownerUuid, owner))) {
					double dx = target.getX() - this.center.x;
					double dz = target.getZ() - this.center.z;
					double dy = (target.getY() + target.getBbHeight() * 0.5) - this.center.y;
					if (dx * dx + dz * dz <= rSq && Math.abs(dy) <= 3.0) {
						target.invulnerableTime = 0;
						target.hurt(dotSource, CLOUD_TICK_DAMAGE);
						target.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 1));             // Poison II (4s)
						target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 2)); // Slowness III (2.5s)
					}
				}
			}

			this.ticksElapsed++;
			return this.ticksElapsed < CLOUD_DURATION_TICKS;
		}
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.bog_lord_spore_staff.passive").withStyle(ChatFormatting.GREEN));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.bog_lord_spore_staff.skill").withStyle(ChatFormatting.DARK_GREEN));
	}

	@Override
	public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
		if (clientRenderBridge != null) {
			clientRenderBridge.accept(consumer);
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "staff_controller", 2, state -> state.setAndContinue(ANIM_IDLE))
			.triggerableAnim("cast", ANIM_CAST));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}

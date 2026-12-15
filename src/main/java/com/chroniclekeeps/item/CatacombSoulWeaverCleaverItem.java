package com.chroniclekeeps.item;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.CatacombSoulWeaverCageEntity;
import com.chroniclekeeps.registry.ModItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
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
 * Trọng Đao Tơ Hồn Cổ Mộ ({@code chroniclekeeps:catacomb_soul_weaver_cleaver}) — 3D Boss Heavy Cleaver
 * dropped by {@link com.chroniclekeeps.entity.CatacombSoulWeaverEntity} in Soul Catacombs.
 *
 * <ul>
 *   <li><b>Stats ({@link SwordItem} — full sweeping &amp; melee weapon enchantments):</b>
 *       {@code 2700} durability, {@code 12.5} Attack Damage ({@code +11.5} modifier),
 *       {@code 1.10} Attack Speed ({@code -2.90} modifier), {@code +0.75} block heavy cleaver reach,
 *       {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Melee Passive — Tơ Độc Hồn Hỏa (Soul-Silk Venom):</b> Inflicts {@code SLOWNESS I} ({@code 2.5s})
 *       and {@code WITHER I} ({@code 3.0s}). Striking an already-slowed foe deals {@code +2.5f} Soul-Fire
 *       magic damage with crisp {@code SOUL_FIRE_FLAME} sparks and heals {@code 1.0f} HP ({@code 1.5s} CD).</li>
 *   <li><b>Right-Click Active — Lồng Xương Phệ Hồn / Soul-Cage Snare (CD {@code 9.0s} / {@code 180t}):</b>
 *       Locks onto an enemy within {@code 9.0} blocks (or plants an armed bone trap on ground) and erupts an
 *       8-leg 3D spider-bone soul cage ({@link CatacombSoulWeaverCageEntity}) for {@code 2.2s} ({@code 4.0f} snap,
 *       {@code SLOWNESS V} + {@code WITHER II}). Slashing the trapped victim with this cleaver detonates the cage
 *       early in a {@code 3.5}-block Soul-Fire explosion ({@code 16.0f} DMG, {@code WITHER II 4s},
 *       {@code SLOWNESS III 2s}) and heals {@code 4.0f} HP!</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaks,
 *       ZERO cobweb/fire placement, ZERO floor magic circles.</li>
 * </ul>
 */
public class CatacombSoulWeaverCleaverItem extends SwordItem implements GeoItem {
	public static final int SKILL_COOLDOWN_TICKS       = 180;  // 9.0 seconds
	private static final double CAGE_TARGET_RANGE      = 9.0;  // 9.0-block smart targeting range
	private static final double CAGE_LOOK_CONE_RADIUS  = 1.8;  // Forgiving combat aim cone
	private static final double CAGE_GROUND_SNAP_RAD   = 2.5;  // Nearby enemy snap around ground hit
	private static final long PASSIVE_PROC_COOLDOWN    = 30L;  // 1.5s internal passive CD
	private static final int PASSIVE_SLOWNESS_TICKS    = 50;   // 2.5s Slowness I
	private static final int PASSIVE_WITHER_TICKS      = 60;   // 3.0s Wither I
	private static final float PASSIVE_BONUS_DAMAGE    = 2.5f; // +2.5f Soul-Fire magic dmg vs slowed foe
	private static final float PASSIVE_HEAL_AMOUNT     = 1.0f; // +1.0f HP heal on proc

	public static final String CTRL_IDLE               = "idle_controller";
	public static final String CTRL_ACTION             = "action_controller";
	public static final String TRIGGER_SWING           = "swing";
	public static final String TRIGGER_CAST            = "cast";

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.catacomb_soul_weaver_cleaver.idle");
	private static final RawAnimation ANIM_ATTACK_SWING =
		RawAnimation.begin().thenPlay("animation.catacomb_soul_weaver_cleaver.attack_swing");
	private static final RawAnimation ANIM_SKILL_CAST =
		RawAnimation.begin().thenPlay("animation.catacomb_soul_weaver_cleaver.skill_cast");

	// Client-only render bridge populated exclusively from ChronicleKeepsClientMod (ZERO client imports here!)
	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;

	private static final Map<UUID, Long> PASSIVE_NEXT_READY_TICK = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> LAST_SWING_ANIM_TICK    = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> LAST_CAST_ANIM_TICK     = new ConcurrentHashMap<>();
	private static boolean serverEventsRegistered = false;
	private static int cleanupCounter = 0;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public CatacombSoulWeaverCleaverItem() {
		super(
			Tiers.NETHERITE,
			new Item.Properties()
				.durability(2700)
				.rarity(Rarity.EPIC)
				.fireResistant()
				.attributes(createCleaverAttributes())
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
		ServerTickEvents.END_SERVER_TICK.register(CatacombSoulWeaverCleaverItem::tickServerCleanup);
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
	}

	public static ItemAttributeModifiers createCleaverAttributes() {
		return ItemAttributeModifiers.builder()
			.add(
				Attributes.ATTACK_DAMAGE,
				new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 11.5, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ATTACK_SPEED,
				new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.90, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ENTITY_INTERACTION_RANGE,
				new AttributeModifier(ChronicleKeepsMod.id("catacomb_soul_weaver_cleaver_reach"), 0.75, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.CATACOMB_LANTERN_CORE)
			|| repairCandidate.is(ModItems.SOUL_WEAVER_FANG)
			|| repairCandidate.is(Items.NETHERITE_INGOT)
			|| repairCandidate.is(Items.IRON_INGOT)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	/**
	 * Synchronizes the {@code attack_swing} cleave animation across F1 and F5 for both air-swings and
	 * entity hits (invoked strictly server-side from {@link #hurtEnemy} and
	 * {@link com.chroniclekeeps.mixin.LivingEntityMixin}).
	 */
	public void triggerAttackSwing(ServerLevel sl, LivingEntity wielder, ItemStack stack) {
		long now = sl.getServer().overworld().getGameTime();
		UUID uid = wielder.getUUID();
		// Never overwrite an active right-click skill_cast animation within its first 5 ticks
		Long lastCast = LAST_CAST_ANIM_TICK.get(uid);
		if (lastCast != null && now - lastCast <= 5L) {
			return;
		}
		// Deduplicate same-tick LivingEntity.swing + hurtEnemy calls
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
			// Pre-assign synced GeckoLib stack ID while held so even the very first left-click animates!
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

			// Capture slowed state BEFORE refreshing passive Slowness I (2.5s) + Wither I (3.0s)
			boolean wasSlowed = target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN);
			target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, PASSIVE_SLOWNESS_TICKS, 0, false, true, true));
			target.addEffect(new MobEffectInstance(MobEffects.WITHER, PASSIVE_WITHER_TICKS, 0, false, true, true));

			double tx = target.getX();
			double ty = target.getY() + target.getBbHeight() * 0.55;
			double tz = target.getZ();
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, tx, ty, tz, 4, 0.22, 0.22, 0.22, 0.03);

			// Passive — Tơ Độc Hồn Hỏa: +2.5f Soul-Fire magic damage + 1.0f HP heal vs already-slowed foe (1.5s CD)
			if (wasSlowed) {
				Long readyAt = PASSIVE_NEXT_READY_TICK.get(attacker.getUUID());
				if (readyAt == null || now >= readyAt) {
					PASSIVE_NEXT_READY_TICK.put(attacker.getUUID(), now + PASSIVE_PROC_COOLDOWN);

					int prevInvuln = target.invulnerableTime;
					target.invulnerableTime = 0;
					target.hurt(sl.damageSources().indirectMagic(attacker, attacker), PASSIVE_BONUS_DAMAGE);
					target.invulnerableTime = Math.max(target.invulnerableTime, prevInvuln);

					if (attacker.isAlive()) {
						attacker.heal(PASSIVE_HEAL_AMOUNT);
					}
					sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, tx, ty, tz, 9, 0.30, 0.28, 0.30, 0.06);
					sl.sendParticles(ParticleTypes.SOUL, tx, ty + 0.15, tz, 3, 0.22, 0.22, 0.22, 0.04);
					sl.playSound(null, tx, ty, tz, SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 0.80f, 1.35f);
				}
			}

			// Combo Early Detonation — Slashing a foe imprisoned in your own Soul-Cage shatters it explosively!
			CatacombSoulWeaverCageEntity cage = CatacombSoulWeaverCageEntity.findActiveCageFor(sl, attacker.getUUID(), target);
			if (cage != null) {
				cage.triggerEarlyDetonation(attacker);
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

			// Trigger GeckoLib skill_cast animation on held cleaver
			LAST_CAST_ANIM_TICK.put(player.getUUID(), sl.getServer().overworld().getGameTime());
			long instanceId = GeoItem.getOrAssignId(stack, sl);
			this.stopTriggeredAnim(player, instanceId, CTRL_ACTION, null);
			this.triggerAnim(player, instanceId, CTRL_ACTION, TRIGGER_CAST);

			// Smart 9.0-block targeting:
			//   1) Closest enemy to look ray within 9.0b (forgiving 1.8b cone)
			//   2) Fallback: block raycast up to 9.0b -> snap enemy within 2.5b of hit point
			//   3) Final fallback: plant armed bone cage directly at that ground point
			Vec3 eyePos = player.getEyePosition();
			Vec3 look = player.getLookAngle().normalize();
			LivingEntity lockedTarget = findLookConeTarget(sl, player, eyePos, look);
			Vec3 groundSpawnPos = player.position().add(look.x * 4.5, 0.0, look.z * 4.5);

			if (lockedTarget == null) {
				Vec3 rayEnd = eyePos.add(look.scale(CAGE_TARGET_RANGE));
				BlockHitResult hit = sl.clip(new ClipContext(
					eyePos,
					rayEnd,
					ClipContext.Block.COLLIDER,
					ClipContext.Fluid.NONE,
					player
				));
				Vec3 rawPoint = hit.getType() != HitResult.Type.MISS ? hit.getLocation() : rayEnd;
				groundSpawnPos = snapToGroundBelow(sl, player, rawPoint);
				lockedTarget = findNearestEnemyAround(sl, player, groundSpawnPos, CAGE_GROUND_SNAP_RAD);
			}

			CatacombSoulWeaverCageEntity cage = CatacombSoulWeaverCageEntity.create(
				sl,
				player,
				lockedTarget,
				groundSpawnPos
			);
			sl.addFreshEntity(cage);

			// Deep spider & bone-summoning cast audio
			sl.playSound(null, player.getX(), player.getEyeY(), player.getZ(),
				SoundEvents.SPIDER_AMBIENT, SoundSource.PLAYERS, 1.05f, 0.55f);
			sl.playSound(null, player.getX(), player.getEyeY(), player.getZ(),
				SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 0.55f, 0.85f);

			EquipmentSlot slot = hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
			stack.hurtAndBreak(2, player, slot);
		}

		player.swing(hand, true);
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	@Nullable
	private static LivingEntity findLookConeTarget(ServerLevel sl, Player player, Vec3 eyePos, Vec3 look) {
		Vec3 rayEnd = eyePos.add(look.scale(CAGE_TARGET_RANGE));
		AABB box = new AABB(eyePos, rayEnd).inflate(CAGE_LOOK_CONE_RADIUS + 1.0);
		List<LivingEntity> candidates = sl.getEntitiesOfClass(
			LivingEntity.class,
			box,
			e -> CatacombSoulWeaverCageEntity.isValidEnemy(e, player)
		);

		LivingEntity best = null;
		double bestScore = Double.MAX_VALUE;
		for (LivingEntity cand : candidates) {
			Vec3 center = cand.position().add(0.0, cand.getBbHeight() * 0.5, 0.0);
			Vec3 toCand = center.subtract(eyePos);
			double along = toCand.dot(look);
			if (along < 0.3 || along > CAGE_TARGET_RANGE + 0.5) {
				continue;
			}
			Vec3 closestOnRay = eyePos.add(look.scale(along));
			double perpDist = center.distanceTo(closestOnRay);
			double allowedRadius = CAGE_LOOK_CONE_RADIUS + cand.getBbWidth() * 0.45;
			if (perpDist > allowedRadius) {
				continue;
			}
			// Ensure line of sight isn't blocked by a solid wall
			BlockHitResult wallCheck = sl.clip(new ClipContext(
				eyePos,
				center,
				ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE,
				player
			));
			if (wallCheck.getType() != HitResult.Type.MISS) {
				continue;
			}
			double score = perpDist + along * 0.08;
			if (score < bestScore) {
				bestScore = score;
				best = cand;
			}
		}
		return best;
	}

	private static Vec3 snapToGroundBelow(ServerLevel sl, Player player, Vec3 point) {
		Vec3 downStart = point.add(0.0, 0.6, 0.0);
		Vec3 downEnd = point.add(0.0, -4.5, 0.0);
		BlockHitResult downHit = sl.clip(new ClipContext(
			downStart,
			downEnd,
			ClipContext.Block.COLLIDER,
			ClipContext.Fluid.NONE,
			player
		));
		if (downHit.getType() != HitResult.Type.MISS) {
			return downHit.getLocation();
		}
		return new Vec3(point.x, Mth.clamp(point.y, player.getY() - 2.0, player.getY() + 2.0), point.z);
	}

	@Nullable
	private static LivingEntity findNearestEnemyAround(ServerLevel sl, Player player, Vec3 center, double radius) {
		AABB box = AABB.ofSize(center.add(0.0, 1.0, 0.0), radius * 2.0, 3.2, radius * 2.0);
		List<LivingEntity> candidates = sl.getEntitiesOfClass(
			LivingEntity.class,
			box,
			e -> CatacombSoulWeaverCageEntity.isValidEnemy(e, player)
		);
		LivingEntity best = null;
		double bestDistSq = radius * radius;
		for (LivingEntity cand : candidates) {
			double dSq = cand.position().distanceToSqr(center);
			if (dSq <= bestDistSq) {
				bestDistSq = dSq;
				best = cand;
			}
		}
		return best;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		super.appendHoverText(stack, context, tooltip, flag);
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.catacomb_soul_weaver_cleaver.passive")
			.withStyle(ChatFormatting.AQUA));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.catacomb_soul_weaver_cleaver.skill")
			.withStyle(ChatFormatting.DARK_AQUA));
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
			.triggerableAnim(TRIGGER_CAST, ANIM_SKILL_CAST));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}

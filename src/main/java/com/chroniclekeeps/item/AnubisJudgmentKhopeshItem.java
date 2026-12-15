package com.chroniclekeeps.item;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import com.chroniclekeeps.registry.ModItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Loan Đao Phán Quyết Anubis ({@code chroniclekeeps:anubis_judgment_khopesh}) — 3D Boss Khopesh
 * dropped 100% by {@link com.chroniclekeeps.entity.AnubisExecutionerEntity} in Desert Tomb.
 *
 * <ul>
 *   <li><b>Stats:</b> 2600 durability, {@code 11.5} Attack Damage ({@code +10.5} modifier), {@code 1.5} Attack Speed
 *       ({@code -2.50} modifier), {@code +0.75} block Melee Reach, {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Melee Passive — Khắc Ấn Tội Lỗi (Brand of Sin):</b> Each melee hit brands the target with {@code +1} stack
 *       of Brand of Sin (max {@code 3} stacks, {@code 6s} / {@code 120t} duration) and deals {@code +1.5f} bonus
 *       armor-piercing damage if the target wears armor or suffers {@code WITHER}/{@code WEAKNESS}.</li>
 *   <li><b>Right-Click Active — Thiên Bình Đoạn Hồn (Verdict of Anubis, CD 8s / 160t):</b>
 *       <ul>
 *         <li>Unleashes twin crossing emerald-gold soul crescents in a {@code 7.5b}, {@code 115°} forward fan, dealing
 *             {@code 9.5f} armor-piercing damage + {@code WITHER II} (3s) + {@code WEAKNESS I} (3s).</li>
 *         <li><b>Brand Detonation:</b> Consumes all {@code 1–3} Brand of Sin stacks for {@code +3.0f} magic damage per
 *             stack (up to {@code +9.0f}) and calls down a vertical emerald soul beam from {@code y + 5.5} straight
 *             into the target (ZERO floor circles!).</li>
 *         <li><b>Execution:</b> Targets below {@code 35%} HP suffer {@code +45%} execution damage; killing any target
 *             instantly heals the wielder for {@code 4.0f} HP and cuts cooldown by {@code 50%} ({@code 4s}).</li>
 *       </ul>
 *   </li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaks,
 *       ZERO block/fire/lava placements, ZERO floor magic circles.</li>
 * </ul>
 */
public class AnubisJudgmentKhopeshItem extends Item implements GeoItem {
	public static final int SKILL_COOLDOWN_TICKS       = 160;    // 8.0 seconds
	private static final int KILL_REFUND_COOLDOWN      = 80;     // 4.0 seconds (50% cooldown reduction on kill!)
	private static final int MAX_SIN_STACKS            = 3;
	private static final long SIN_MARK_DURATION_TICKS  = 120L;   // 6.0 seconds
	private static final float PASSIVE_PIERCE_BONUS    = 1.5f;   // +1.5f vs armored or Wither/Weakness targets
	private static final double VERDICT_RANGE          = 7.5;    // 7.5-block forward fan reach
	private static final double VERDICT_CONE_COS       = 0.5373; // cos(57.5 deg) -> 115-degree forward fan
	private static final float VERDICT_BASE_DAMAGE     = 9.5f;   // 9.5f base armor-piercing slash damage
	private static final float SIN_DETONATE_PER_STACK  = 3.0f;   // +3.0f per consumed Brand of Sin stack (max +9.0f)
	private static final float EXECUTION_HP_THRESHOLD  = 0.35f;  // < 35% HP execution threshold
	private static final float EXECUTION_MULTIPLIER    = 1.45f;  // +45% execution damage
	private static final float KILL_HEAL_AMOUNT        = 4.0f;   // +4.0f HP heal on verdict kill

	// Soul Emerald (#1EFF8E) & Pharaoh Gold (#FFD24D) 3D dust particles
	private static final DustParticleOptions SOUL_EMERALD_DUST =
		new DustParticleOptions(new Vector3f(0.118f, 1.000f, 0.557f), 1.05f);
	private static final DustParticleOptions SOUL_EMERALD_SMALL =
		new DustParticleOptions(new Vector3f(0.118f, 1.000f, 0.557f), 0.72f);
	private static final DustParticleOptions PHARAOH_GOLD_DUST =
		new DustParticleOptions(new Vector3f(1.000f, 0.824f, 0.302f), 0.95f);

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.anubis_judgment_khopesh.idle");
	private static final RawAnimation ANIM_VERDICT =
		RawAnimation.begin().thenPlay("animation.anubis_judgment_khopesh.verdict");

	// Client-only render bridge populated exclusively from ChronicleKeepsClientMod (ZERO client imports here!)
	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;

	private static final Map<UUID, SinMark> SIN_MARKS = new ConcurrentHashMap<>();
	private static boolean serverEventsRegistered = false;
	private static int cleanupTickCounter = 0;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public AnubisJudgmentKhopeshItem() {
		super(new Item.Properties()
			.durability(2600)
			.rarity(Rarity.EPIC)
			.fireResistant()
			.attributes(createKhopeshAttributes()));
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
		ServerTickEvents.END_SERVER_TICK.register(AnubisJudgmentKhopeshItem::tickMarkCleanup);
	}

	private static void tickMarkCleanup(MinecraftServer server) {
		if (SIN_MARKS.isEmpty()) {
			return;
		}
		cleanupTickCounter++;
		if (cleanupTickCounter < 40) {
			return;
		}
		cleanupTickCounter = 0;
		long now = server.overworld().getGameTime();
		SIN_MARKS.entrySet().removeIf(e -> now > e.getValue().expiryTick);
	}

	public static ItemAttributeModifiers createKhopeshAttributes() {
		return ItemAttributeModifiers.builder()
			.add(
				Attributes.ATTACK_DAMAGE,
				new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 10.5, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ATTACK_SPEED,
				new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.50, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ENTITY_INTERACTION_RANGE,
				new AttributeModifier(ChronicleKeepsMod.id("anubis_judgment_khopesh_reach"), 0.75, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.ANUBIS_SOLAR_HEART)
			|| repairCandidate.is(ModItems.GILDED_SANDSTONE_SHARD)
			|| repairCandidate.is(Items.GOLD_INGOT)
			|| repairCandidate.is(Items.LAPIS_LAZULI)
			|| repairCandidate.is(Items.NETHERITE_INGOT)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	@Override
	public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		if (attacker.level() instanceof ServerLevel sl) {
			long now = sl.getServer().overworld().getGameTime();
			long expiry = now + SIN_MARK_DURATION_TICKS;

			// Passive — Khắc Ấn Tội Lỗi (Brand of Sin): stack +1 up to 3 stacks (6s duration)
			SinMark updated = SIN_MARKS.compute(target.getUUID(), (uuid, prev) -> {
				int nextStacks = (prev == null || now > prev.expiryTick)
					? 1
					: Math.min(MAX_SIN_STACKS, prev.stacks + 1);
				return new SinMark(nextStacks, expiry);
			});

			// Bonus +1.5f armor-piercing damage if target wears armor OR has WITHER / WEAKNESS!
			boolean armorOrCurse = target.getArmorValue() > 0
				|| target.hasEffect(MobEffects.WITHER)
				|| target.hasEffect(MobEffects.WEAKNESS);
			if (armorOrCurse && target.isAlive()) {
				DamageSource pierceSource = attacker instanceof Player p
					? sl.damageSources().indirectMagic(p, p)
					: sl.damageSources().magic();
				target.invulnerableTime = 0;
				target.hurt(pierceSource, PASSIVE_PIERCE_BONUS);
			}

			// Visual Emerald Brand Feedback (#1EFF8E dust + sparse SOUL wisps at higher/max stacks)
			double cx = target.getX();
			double cy = target.getY() + target.getBbHeight() * 0.58;
			double cz = target.getZ();
			int dustCount = 4 + updated.stacks * 3;
			sl.sendParticles(SOUL_EMERALD_SMALL, cx, cy, cz, dustCount, 0.36, 0.40, 0.36, 0.02);
			if (updated.stacks >= MAX_SIN_STACKS) {
				sl.sendParticles(ParticleTypes.SOUL, cx, cy + 0.25, cz, 3, 0.32, 0.30, 0.32, 0.04);
			}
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
			this.triggerAnim(player, geoId, "khopesh_controller", "verdict");

			boolean scoredKill = executeVerdictOfAnubis(sl, player, stack, usedHand);
			int appliedCooldown = scoredKill ? KILL_REFUND_COOLDOWN : SKILL_COOLDOWN_TICKS;
			player.getCooldowns().addCooldown(this, appliedCooldown);
			player.swing(usedHand, true);
		} else {
			player.swing(usedHand, false);
		}

		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	/**
	 * Right-Click Active — Thiên Bình Đoạn Hồn (Verdict of Anubis):
	 * Unleashes twin crossing 3D emerald-gold soul crescents in a 7.5b, 115° forward fan,
	 * dealing 9.5f armor-piercing damage + WITHER II (3s) + WEAKNESS I (3s), detonating
	 * Brand of Sin stacks (+3.0f each, max +9.0f) with vertical aerial soul beams from y+5.5,
	 * applying +45% execution damage vs <35% HP foes, and healing 4.0f HP + 50% CD refund on kill.
	 */
	private boolean executeVerdictOfAnubis(
		ServerLevel sl,
		Player player,
		ItemStack stack,
		InteractionHand hand
	) {
		Vec3 flatFwd = computeHorizontalLook(player);
		Vec3 right = new Vec3(-flatFwd.z, 0.0, flatFwd.x).normalize();
		Vec3 origin = player.position().add(0.0, 1.25, 0.0);

		// Sharp Verdict Slash Audio + Subtle Camera Shake
		sl.playSound(null, origin.x, origin.y, origin.z,
			SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.35f, 0.75f);
		sl.playSound(null, origin.x, origin.y, origin.z,
			SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 0.55f, 1.40f);

		GauntletEffectsS2CPacket.sendToNearby(
			sl, player.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
			origin.add(flatFwd.scale(3.0)), 0.32f, 5, 18.0f
		);

		// 1. Render TWO Intersecting Mid-Air 3D Emerald & Pharaoh-Gold Soul Crescents sweeping 7.5b ahead (ZERO floor circles!)
		for (int diag : new int[]{-1, 1}) {
			for (double dist = 2.0; dist <= 7.2; dist += 1.3) {
				for (int step = -6; step <= 6; step++) {
					double frac = step / 6.0; // -1.0 .. +1.0 across the 115° fan
					double yawAngle = frac * Math.toRadians(54.0);
					double cosA = Math.cos(yawAngle);
					double sinA = Math.sin(yawAngle);

					double dirX = flatFwd.x * cosA + right.x * sinA;
					double dirZ = flatFwd.z * cosA + right.z * sinA;
					double px = origin.x + dirX * dist;
					double py = origin.y + (frac * diag * 0.92) + (Math.cos(yawAngle) - 0.6) * 0.35;
					double pz = origin.z + dirZ * dist;

					sl.sendParticles(SOUL_EMERALD_DUST, px, py, pz, 1, 0.07, 0.07, 0.07, 0.0);
					if ((step + (int) dist) % 2 == 0) {
						sl.sendParticles(PHARAOH_GOLD_DUST, px, py + 0.10 * diag, pz, 1, 0.06, 0.06, 0.06, 0.0);
					}
					if (step % 4 == 0 && dist >= 3.2 && dist <= 6.2) {
						sl.sendParticles(ParticleTypes.SWEEP_ATTACK, px, py, pz, 1, 0.12, 0.12, 0.12, 0.0);
					}
					if (step % 3 == 0 && dist >= 4.0) {
						sl.sendParticles(ParticleTypes.SOUL, px, py, pz, 1, 0.10, 0.10, 0.10, 0.03);
					}
				}
			}
		}

		// 2. Hit Detection inside 7.5-block, 115° Forward Fan (skip owner, spectators, allies)
		AABB fanBox = new AABB(
			origin.x - VERDICT_RANGE, origin.y - 2.5, origin.z - VERDICT_RANGE,
			origin.x + VERDICT_RANGE, origin.y + 3.5, origin.z + VERDICT_RANGE
		);
		DamageSource verdictSource = sl.damageSources().indirectMagic(player, player);
		long now = sl.getServer().overworld().getGameTime();
		boolean detonatedAnyMark = false;
		boolean scoredAnyKill = false;

		for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, fanBox, e ->
			e.isAlive()
				&& !e.isSpectator()
				&& !e.getUUID().equals(player.getUUID())
				&& !e.isAlliedTo(player)
		)) {
			Vec3 toTarget = target.position().subtract(player.position());
			double horizDist = Math.hypot(toTarget.x, toTarget.z);
			if (horizDist > VERDICT_RANGE + target.getBbWidth() * 0.5) {
				continue;
			}
			if (horizDist > 0.35) {
				double dot = (toTarget.x * flatFwd.x + toTarget.z * flatFwd.z) / horizDist;
				if (dot < VERDICT_CONE_COS) {
					continue;
				}
			}

			// Consume Brand of Sin stacks (1..3 -> +3.0f magic damage per stack, max +9.0f!)
			int consumedStacks = 0;
			SinMark mark = SIN_MARKS.remove(target.getUUID());
			if (mark != null && now <= mark.expiryTick && mark.stacks > 0) {
				consumedStacks = Math.min(MAX_SIN_STACKS, mark.stacks);
			}

			float totalDamage = VERDICT_BASE_DAMAGE + (consumedStacks * SIN_DETONATE_PER_STACK);

			// Execution — targets below 35% HP take +45% execution damage!
			boolean executeCrit = target.getHealth() < (target.getMaxHealth() * EXECUTION_HP_THRESHOLD);
			if (executeCrit) {
				totalDamage *= EXECUTION_MULTIPLIER;
			}

			target.invulnerableTime = 0;
			target.hurt(verdictSource, totalDamage);

			// Apply WITHER II (3s / 60t) + WEAKNESS I (3s / 60t)
			target.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 1));
			target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));

			Vec3 tc = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			sl.sendParticles(SOUL_EMERALD_DUST, tc.x, tc.y, tc.z, 10, 0.38, 0.42, 0.38, 0.0);
			sl.sendParticles(ParticleTypes.SOUL, tc.x, tc.y, tc.z, 5, 0.30, 0.35, 0.30, 0.05);

			// Brand Detonation: vertical emerald soul pillar dropping from y + 5.5 down into target (ZERO floor circles!)
			if (consumedStacks > 0) {
				if (!detonatedAnyMark) {
					detonatedAnyMark = true;
					sl.playSound(null, tc.x, tc.y, tc.z,
						SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.70f, 1.30f);
				}
				for (int h = 0; h <= 14; h++) {
					double beamY = target.getY() + 0.4 + (h * (5.1 / 14.0)); // Vertical beam up to y + 5.5!
					sl.sendParticles(SOUL_EMERALD_DUST, tc.x, beamY, tc.z, 2, 0.14, 0.08, 0.14, 0.0);
					if (h % 2 == 0) {
						sl.sendParticles(PHARAOH_GOLD_DUST, tc.x, beamY, tc.z, 1, 0.16, 0.08, 0.16, 0.0);
					}
					if (h % 3 == 0) {
						sl.sendParticles(ParticleTypes.SOUL, tc.x, beamY, tc.z, 1, 0.12, 0.08, 0.12, 0.03);
					}
				}
			}

			if (executeCrit) {
				sl.sendParticles(PHARAOH_GOLD_DUST, tc.x, tc.y, tc.z, 12, 0.45, 0.45, 0.45, 0.0);
			}

			if (!target.isAlive() || target.isDeadOrDying()) {
				scoredAnyKill = true;
			}
		}

		// 3. Execution Kill Reward: heal 4.0f HP + 50% cooldown refund (4s) + chime!
		if (scoredAnyKill) {
			player.heal(KILL_HEAL_AMOUNT);
			sl.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
				SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.00f, 0.80f);
			sl.sendParticles(SOUL_EMERALD_DUST,
				player.getX(), player.getY() + 1.0, player.getZ(),
				16, 0.45, 0.65, 0.45, 0.0);
			sl.sendParticles(PHARAOH_GOLD_DUST,
				player.getX(), player.getY() + 1.1, player.getZ(),
				10, 0.45, 0.55, 0.45, 0.0);
		}

		stack.hurtAndBreak(3, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
		return scoredAnyKill;
	}

	private record SinMark(int stacks, long expiryTick) {}

	private static Vec3 computeHorizontalLook(LivingEntity entity) {
		Vec3 look = entity.getLookAngle();
		Vec3 flatFwd = new Vec3(look.x, 0.0, look.z);
		if (flatFwd.lengthSqr() < 1.0E-4) {
			float yawRad = entity.getYRot() * Mth.DEG_TO_RAD;
			return new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		}
		return flatFwd.normalize();
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.anubis_judgment_khopesh.passive").withStyle(ChatFormatting.GREEN));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.anubis_judgment_khopesh.skill").withStyle(ChatFormatting.GOLD));
	}

	@Override
	public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
		if (clientRenderBridge != null) {
			clientRenderBridge.accept(consumer);
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "khopesh_controller", 2, state -> state.setAndContinue(ANIM_IDLE))
			.triggerableAnim("verdict", ANIM_VERDICT));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


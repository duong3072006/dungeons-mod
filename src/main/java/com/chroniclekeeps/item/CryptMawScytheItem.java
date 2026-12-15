package com.chroniclekeeps.item;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.CryptMawSoulHoundEntity;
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
 * Tử Liêm Nanh Hắc Khuyển ({@code chroniclekeeps:crypt_maw_scythe}) — 3D Boss Reaper Scythe
 * dropped 100% by {@link com.chroniclekeeps.entity.CryptMawBehemothEntity} in Underground Crypt.
 *
 * <ul>
 *   <li><b>Stats ({@link SwordItem} — native sweeping attack &amp; full melee enchants):</b>
 *       {@code 2600} durability, {@code 11.5} Attack Damage ({@code +10.5} modifier),
 *       {@code 1.15} Attack Speed ({@code -2.85} modifier), {@code +1.0} block Melee Reach,
 *       {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Melee Passive — Hồn Hỏa Cổ Mộ (Crypt Soulfire):</b> Normal strikes inflict {@code WITHER I}
 *       ({@code 3s} / {@code 60t}). Hitting an enemy already afflicted with {@code WITHER} deals
 *       {@code +2.0f} bonus Soulfire magic damage and heals the wielder {@code 1.0f} HP
 *       (internal passive cooldown {@code 1.5s} / {@code 30t}).</li>
 *   <li><b>Right-Click Active — Luyện Ngục Hắc Khuyển / Crypt-Hound Hunt (CD {@code 10.0s} / {@code 200t}):</b>
 *       Summons {@code 2} 3D GeckoLib spectral Soul Hounds ({@link CryptMawSoulHoundEntity}) flanking ahead
 *       for {@code 6.5s} ({@code 130t}). They relentlessly hunt enemies within {@code 14} blocks, biting every
 *       {@code 0.75s} for {@code 5.5f} owner-credited damage, inflicting {@code WITHER I} ({@code 3s}) +
 *       {@code WEAKNESS I} ({@code 2.5s}), and siphoning {@code 1.0f} HP/bite back to the wielder
 *       (capped at {@code 3.0f} HP per hound = {@code 6.0f} HP per cast).</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block breaks,
 *       ZERO fire/lava placements, ZERO floor magic circles.</li>
 * </ul>
 */
public class CryptMawScytheItem extends SwordItem implements GeoItem {
	public static final int SKILL_COOLDOWN_TICKS         = 200;  // 10.0 seconds
	private static final int PASSIVE_WITHER_TICKS        = 60;   // 3.0s Wither I
	private static final long PASSIVE_PROC_COOLDOWN      = 30L;  // 1.5s internal passive CD per attacker
	private static final long RECENT_TARGET_WINDOW       = 120L; // 6.0s melee target memory for hound lock
	private static final float PASSIVE_SOULFIRE_DAMAGE   = 2.0f; // +2.0f Soulfire magic damage vs Withered
	private static final float PASSIVE_LIFESTEAL_HEAL    = 1.0f; // 1.0f HP heal on Soulfire siphon

	private static final DustParticleOptions SOULFIRE_SPARK_DUST =
		new DustParticleOptions(new Vector3f(0.298f, 0.910f, 1.000f), 0.85f);

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.crypt_maw_scythe.idle");
	private static final RawAnimation ANIM_REAP =
		RawAnimation.begin().thenPlay("animation.crypt_maw_scythe.reap");

	// Client-only render bridge populated exclusively from ChronicleKeepsClientMod (ZERO client imports here!)
	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;

	private record RecentTarget(UUID targetId, long expireTick) {}

	private static final Map<UUID, Long> PASSIVE_NEXT_READY_TICK = new ConcurrentHashMap<>();
	private static final Map<UUID, RecentTarget> LAST_MELEE_TARGETS = new ConcurrentHashMap<>();
	private static boolean serverEventsRegistered = false;
	private static int cleanupCounter = 0;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public CryptMawScytheItem() {
		super(
			Tiers.NETHERITE,
			new Item.Properties()
				.durability(2600)
				.rarity(Rarity.EPIC)
				.fireResistant()
				.attributes(createScytheAttributes())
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
		ServerTickEvents.END_SERVER_TICK.register(CryptMawScytheItem::tickServerCleanup);
	}

	private static void tickServerCleanup(MinecraftServer server) {
		if (++cleanupCounter < 200) {
			return;
		}
		cleanupCounter = 0;
		long now = server.overworld().getGameTime();
		PASSIVE_NEXT_READY_TICK.entrySet().removeIf(entry -> now > entry.getValue() + 200L);
		LAST_MELEE_TARGETS.entrySet().removeIf(entry -> now > entry.getValue().expireTick());
		CryptMawSoulHoundEntity.pruneInactivePacks();
	}

	public static ItemAttributeModifiers createScytheAttributes() {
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
				new AttributeModifier(ChronicleKeepsMod.id("crypt_maw_scythe_reach"), 1.0, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.CRYPT_SOUL_HEART)
			|| repairCandidate.is(ModItems.ANCIENT_CRYPT_FANG)
			|| repairCandidate.is(Items.NETHERITE_INGOT)
			|| repairCandidate.is(Items.BONE_BLOCK)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	@Override
	public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		if (attacker.level() instanceof ServerLevel sl) {
			long now = sl.getServer().overworld().getGameTime();
			LAST_MELEE_TARGETS.put(attacker.getUUID(), new RecentTarget(target.getUUID(), now + RECENT_TARGET_WINDOW));

			// Check whether target is ALREADY suffering from Wither BEFORE refreshing Wither I!
			boolean alreadyWithered = target.hasEffect(MobEffects.WITHER);
			target.addEffect(new MobEffectInstance(MobEffects.WITHER, PASSIVE_WITHER_TICKS, 0, false, true, true));

			double tx = target.getX();
			double ty = target.getY() + target.getBbHeight() * 0.55;
			double tz = target.getZ();
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, tx, ty, tz, 4, 0.25, 0.25, 0.25, 0.03);

			// Passive — Hồn Hỏa Cổ Mộ: +2.0f Soulfire magic damage + 1.0f HP heal vs Withered targets (1.5s CD)
			if (alreadyWithered) {
				Long readyAt = PASSIVE_NEXT_READY_TICK.get(attacker.getUUID());
				if (readyAt == null || now >= readyAt) {
					PASSIVE_NEXT_READY_TICK.put(attacker.getUUID(), now + PASSIVE_PROC_COOLDOWN);

					// Reset hurt immunity briefly so Soulfire proc registers cleanly right after melee hit
					int prevInvuln = target.invulnerableTime;
					target.invulnerableTime = 0;
					target.hurt(sl.damageSources().indirectMagic(attacker, attacker), PASSIVE_SOULFIRE_DAMAGE);
					target.invulnerableTime = Math.max(target.invulnerableTime, prevInvuln);

					attacker.heal(PASSIVE_LIFESTEAL_HEAL);
					sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, tx, ty, tz, 8, 0.30, 0.30, 0.30, 0.06);
					sl.sendParticles(SOULFIRE_SPARK_DUST, tx, ty, tz, 6, 0.30, 0.28, 0.30, 0.02);
					sl.playSound(null, tx, ty, tz, SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 0.85f, 1.25f);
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

			// Trigger GeckoLib scythe swing animation
			long instanceId = GeoItem.getOrAssignId(stack, sl);
			this.triggerAnim(player, instanceId, "action", "reap");

			// Resolve recent melee target (if still alive & fresh) for immediate pack target priority
			LivingEntity recentTarget = null;
			long now = sl.getServer().overworld().getGameTime();
			RecentTarget rec = LAST_MELEE_TARGETS.get(player.getUUID());
			if (rec != null && now <= rec.expireTick()) {
				Entity ent = sl.getEntity(rec.targetId());
				if (ent instanceof LivingEntity living && living.isAlive()) {
					recentTarget = living;
				}
			}

			// Summon pair of 3D Spectral Crypt-Maw Soul Hounds (auto-dissolves any old hounds of this owner!)
			CryptMawSoulHoundEntity.summonPack(sl, player, recentTarget);

			// Ascending Soulfire & Soul wisp stream around caster (ZERO floor magic circles!)
			double px = player.getX();
			double py = player.getY() + 0.9;
			double pz = player.getZ();
			for (int i = 0; i < 14; i++) {
				double ox = (sl.random.nextDouble() - 0.5) * 1.1;
				double oy = sl.random.nextDouble() * 0.9;
				double oz = (sl.random.nextDouble() - 0.5) * 1.1;
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, px + ox, py + oy, pz + oz, 1, 0.02, 0.12, 0.02, 0.05);
				if ((i & 1) == 0) {
					sl.sendParticles(ParticleTypes.SOUL, px + ox, py + oy + 0.15, pz + oz, 1, 0.03, 0.14, 0.03, 0.04);
				}
			}

			// Layered predatory summon howl: Deep Crypt-Hound Growl (pitch 0.6f) + Wither Shoot (vol 0.65f)
			sl.playSound(null, px, py, pz, SoundEvents.WOLF_GROWL, SoundSource.PLAYERS, 1.25f, 0.60f);
			sl.playSound(null, px, py, pz, SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 0.65f, 1.05f);

			// Subtle tactile summon impulse on nearby players
			GauntletEffectsS2CPacket.sendToNearby(
				sl,
				player.getId(),
				GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
				player.position(),
				0.24f,
				6,
				14.0f
			);

			EquipmentSlot slot = hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
			stack.hurtAndBreak(2, player, slot);
		}

		player.swing(hand, true);
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		super.appendHoverText(stack, context, tooltip, flag);
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.crypt_maw_scythe.passive")
			.withStyle(ChatFormatting.AQUA));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.crypt_maw_scythe.skill")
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
		controllers.add(new AnimationController<>(this, "idle", 0, state -> state.setAndContinue(ANIM_IDLE)));
		controllers.add(new AnimationController<>(this, "action", 0, state -> software.bernie.geckolib.animation.PlayState.STOP)
			.triggerableAnim("reap", ANIM_REAP));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


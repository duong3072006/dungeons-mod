package com.chroniclekeeps.item;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.network.GauntletEffectsS2CPacket;
import com.chroniclekeeps.registry.ModItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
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

import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Đại Đao Bạch Hổ Băng Sương ({@code chroniclekeeps:white_tiger_frost_glaive}) — 3D Boss Polearm
 * dropped 100% by {@link com.chroniclekeeps.entity.IceTigerBossEntity} in Frozen Keep.
 *
 * <ul>
 *   <li><b>Stats:</b> 2400 durability, {@code 11.5} Attack Damage ({@code +10.5} modifier), {@code 1.1} Attack Speed
 *       ({@code -2.9} modifier), {@code +1.0} block Melee Reach, {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Melee Passive:</b> Inflicts Slowness II ({@code 2.5s}) and mild frostbite freeze with crisp snowflake
 *       shards and light ice-shatter audio.</li>
 *   <li><b>Right-Click Active — Bạch Hổ Trảm Băng Nguyệt (CD 7s / 140t):</b> Smooth ~3-block forward dash and
 *       sweeping slash launching a giant 3D horizontal crescent frost-blade wave traveling straight 12 blocks,
 *       piercing all enemies in its path for {@code 16.0} damage, knockback, heavy freeze + Slowness III ({@code 3.5s}),
 *       and bursting into non-destructive frost crystals at terminus.</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports, ZERO block destruction,
 *       ZERO ice/water/fire block placement, ZERO floor magic circles.</li>
 * </ul>
 */
public class WhiteTigerFrostGlaiveItem extends Item implements GeoItem {
	public static final int SKILL_COOLDOWN_TICKS = 140; // 7 seconds
	private static final float CRESCENT_WAVE_DAMAGE = 16.0f;
	private static final int CRESCENT_WAVE_RANGE_TICKS = 12; // 1.0 block/tick -> 12 blocks straight

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.white_tiger_frost_glaive.idle");
	private static final RawAnimation ANIM_SLASH =
		RawAnimation.begin().thenPlay("animation.white_tiger_frost_glaive.slash");

	private static final DustParticleOptions FROST_CYAN_DUST =
		new DustParticleOptions(new Vector3f(0.22f, 0.91f, 1.0f), 1.20f);
	private static final DustParticleOptions FROST_WHITE_DUST =
		new DustParticleOptions(new Vector3f(0.91f, 1.0f, 1.0f), 1.05f);

	// Client-only render bridge populated exclusively from ChronicleKeepsClientMod (ZERO client imports here!)
	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;

	// Server-ticked crescent frost wave instances (no extra entity registration needed, 100% server-authoritative)
	private static final List<FrostCrescentWave> ACTIVE_WAVES = new CopyOnWriteArrayList<>();
	private static boolean serverEventsRegistered = false;

	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public WhiteTigerFrostGlaiveItem() {
		super(new Item.Properties()
			.durability(2400)
			.rarity(Rarity.EPIC)
			.fireResistant()
			.attributes(createGlaiveAttributes()));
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
		ServerTickEvents.END_SERVER_TICK.register(WhiteTigerFrostGlaiveItem::tickActiveWaves);
	}

	public static ItemAttributeModifiers createGlaiveAttributes() {
		return ItemAttributeModifiers.builder()
			.add(
				Attributes.ATTACK_DAMAGE,
				new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 10.5, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ATTACK_SPEED,
				new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.9, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ENTITY_INTERACTION_RANGE,
				new AttributeModifier(ChronicleKeepsMod.id("white_tiger_frost_glaive_reach"), 1.0, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.ETERNAL_FROST_CORE)
			|| repairCandidate.is(ModItems.FROST_TIGER_FANG)
			|| repairCandidate.is(Items.BLUE_ICE)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	@Override
	public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		if (attacker.level() instanceof ServerLevel sl) {
			// Passive: Slowness II (2.5s = 50t) + mild freezing + crisp frost impact burst
			target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1));
			int nextFreeze = Math.min(target.getTicksRequiredToFreeze() + 80, target.getTicksFrozen() + 65);
			target.setTicksFrozen(nextFreeze);

			double cx = target.getX();
			double cy = target.getY() + target.getBbHeight() * 0.55;
			double cz = target.getZ();

			sl.playSound(null, cx, cy, cz, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.45f, 1.35f);
			sl.playSound(null, cx, cy, cz, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.65f, 0.90f);

			sl.sendParticles(ParticleTypes.SNOWFLAKE, cx, cy, cz, 12, 0.42, 0.40, 0.42, 0.08);
			sl.sendParticles(FROST_CYAN_DUST, cx, cy, cz, 6, 0.35, 0.35, 0.35, 0.04);
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
				cx, cy, cz, 5, 0.28, 0.28, 0.28, 0.12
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

		if (!level.isClientSide && level instanceof ServerLevel sl) {
			long geoId = GeoItem.getOrAssignId(stack, sl);
			this.triggerAnim(player, geoId, "glaive_controller", "slash");

			executeFrostCrescentSlash(sl, player, stack, usedHand);
			player.getCooldowns().addCooldown(this, SKILL_COOLDOWN_TICKS);
		}

		player.swing(usedHand, false);
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	/**
	 * Right-Click Active — Bạch Hổ Trảm Băng Nguyệt (7s CD):
	 * Smooth ~3-block forward dash + giant 3D horizontal crescent frost-blade wave traveling straight 12 blocks.
	 */
	private void executeFrostCrescentSlash(ServerLevel sl, Player player, ItemStack stack, InteractionHand hand) {
		Vec3 look = player.getLookAngle();
		Vec3 flatFwd = new Vec3(look.x, 0.0, look.z);
		if (flatFwd.lengthSqr() < 1.0E-4) {
			float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
			flatFwd = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		} else {
			flatFwd = flatFwd.normalize();
		}

		// Clamp wave vertical pitch mildly (±25 deg) so player can cleave uphill/airborne targets cleanly
		double clampedY = Mth.clamp(look.y, -0.42, 0.42);
		Vec3 waveDir = new Vec3(flatFwd.x, clampedY, flatFwd.z).normalize();
		Vec3 waveRight = new Vec3(-flatFwd.z, 0.0, flatFwd.x).normalize();

		// Smooth forward dash (~3 blocks horizontal impulse without breaking terrain)
		Vec3 curVel = player.getDeltaMovement();
		player.setDeltaMovement(flatFwd.x * 1.15, Math.max(curVel.y, 0.16), flatFwd.z * 1.15);
		player.hurtMarked = true;
		player.fallDistance = 0.0f;

		// Layered slash & crystal-shatter audio + crisp camera impulse
		Vec3 origin = player.position().add(flatFwd.x * 1.4, player.getBbHeight() * 0.56, flatFwd.z * 1.4);
		sl.playSound(null, origin.x, origin.y, origin.z,
			SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.35f, 0.60f);
		sl.playSound(null, origin.x, origin.y, origin.z,
			SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.30f, 1.12f);
		sl.playSound(null, origin.x, origin.y, origin.z,
			SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.72f, 1.25f);

		GauntletEffectsS2CPacket.sendToNearby(
			sl, player.getId(), GauntletEffectsS2CPacket.ACTION_SHAKE_ONLY,
			origin, 0.34f, 7, 16.0f
		);

		// Initial sweeping crescent flash right off the White Tiger blade!
		sl.sendParticles(ParticleTypes.SWEEP_ATTACK, origin.x, origin.y, origin.z, 2, 0.45, 0.15, 0.45, 0.0);
		sl.sendParticles(ParticleTypes.SNOWFLAKE, origin.x, origin.y, origin.z, 18, 0.95, 0.30, 0.95, 0.12);
		sl.sendParticles(ParticleTypes.END_ROD, origin.x, origin.y, origin.z, 10, 0.85, 0.20, 0.85, 0.06);

		// Queue server-side 12-block crescent wave (ticks every server tick, 0 block edits, 0 floor circles)
		ACTIVE_WAVES.add(new FrostCrescentWave(
			sl.dimension(),
			player.getUUID(),
			origin,
			waveDir,
			waveRight
		));

		stack.hurtAndBreak(3, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
	}

	private static void tickActiveWaves(MinecraftServer server) {
		if (ACTIVE_WAVES.isEmpty()) {
			return;
		}
		Iterator<FrostCrescentWave> it = ACTIVE_WAVES.iterator();
		while (it.hasNext()) {
			FrostCrescentWave wave = it.next();
			ServerLevel sl = server.getLevel(wave.dimension);
			if (sl == null || !wave.step(sl)) {
				ACTIVE_WAVES.remove(wave);
			}
		}
	}

	/**
	 * Server-authoritative 3D horizontal crescent frost-blade wave traveling straight 12 blocks.
	 * Pierces all hostile/living targets along its wide sweeping arc; ZERO block breaks, ZERO block placements.
	 */
	private static final class FrostCrescentWave {
		private final net.minecraft.resources.ResourceKey<Level> dimension;
		private final UUID ownerUuid;
		private Vec3 pos;
		private final Vec3 dir;
		private final Vec3 right;
		private int ticksElapsed = 0;
		private final Set<UUID> hitTargets = new HashSet<>();

		private FrostCrescentWave(
			net.minecraft.resources.ResourceKey<Level> dimension,
			UUID ownerUuid,
			Vec3 startPos,
			Vec3 dir,
			Vec3 right
		) {
			this.dimension = dimension;
			this.ownerUuid = ownerUuid;
			this.pos = startPos;
			this.dir = dir;
			this.right = right;
		}

		private boolean step(ServerLevel sl) {
			if (this.ticksElapsed >= CRESCENT_WAVE_RANGE_TICKS) {
				spawnTerminusBurst(sl, this.pos);
				return false;
			}

			// Advance 1.0 block/tick cleanly (check 2 half-steps so fast enemies & thin walls never tunnel)
			boolean hitWall = false;
			for (int sub = 0; sub < 2; sub++) {
				Vec3 next = this.pos.add(this.dir.scale(0.5));
				BlockPos bp = BlockPos.containing(next.x, next.y, next.z);
				if (!sl.isLoaded(bp) || !sl.getBlockState(bp).getCollisionShape(sl, bp).isEmpty()) {
					hitWall = true;
					break;
				}
				this.pos = next;
				damageEntitiesAlongCrescent(sl);
			}

			renderCrescentParticles(sl);
			this.ticksElapsed++;

			if (hitWall || this.ticksElapsed >= CRESCENT_WAVE_RANGE_TICKS) {
				spawnTerminusBurst(sl, this.pos);
				return false;
			}
			return true;
		}

		private void damageEntitiesAlongCrescent(ServerLevel sl) {
			Player owner = sl.getServer().getPlayerList().getPlayer(this.ownerUuid);
			DamageSource source = owner != null
				? sl.damageSources().playerAttack(owner)
				: sl.damageSources().freeze();

			AABB sweepBox = new AABB(
				this.pos.x - 2.6, this.pos.y - 1.35, this.pos.z - 2.6,
				this.pos.x + 2.6, this.pos.y + 1.55, this.pos.z + 2.6
			);
			for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, sweepBox, e ->
				e.isAlive()
					&& !e.isSpectator()
					&& !e.getUUID().equals(this.ownerUuid)
					&& (owner == null || !e.isAlliedTo(owner))
			)) {
				if (!this.hitTargets.add(target.getUUID())) {
					continue;
				}
				// Verify target lies within the curved 2.5b half-width crescent corridor
				Vec3 rel = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0).subtract(this.pos);
				double lateral = Math.abs(rel.dot(this.right));
				double along = Math.abs(rel.dot(this.dir));
				if (lateral > 2.55 || along > 2.1) {
					this.hitTargets.remove(target.getUUID());
					continue;
				}

				target.hurt(source, CRESCENT_WAVE_DAMAGE);
				target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 2)); // Slowness III (3.5s)
				int freezeGoal = Math.min(target.getTicksRequiredToFreeze() + 140, target.getTicksFrozen() + 130);
				target.setTicksFrozen(freezeGoal);

				Vec3 kb = new Vec3(this.dir.x * 0.92, Math.max(target.getDeltaMovement().y, 0.36), this.dir.z * 0.92);
				target.setDeltaMovement(kb);
				target.hurtMarked = true;

				double tx = target.getX();
				double ty = target.getY() + target.getBbHeight() * 0.55;
				double tz = target.getZ();
				sl.playSound(null, tx, ty, tz, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.95f, 1.32f);
				sl.sendParticles(ParticleTypes.SNOWFLAKE, tx, ty, tz, 14, 0.45, 0.45, 0.45, 0.14);
				sl.sendParticles(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
					tx, ty, tz, 10, 0.35, 0.35, 0.35, 0.18
				);
			}
		}

		private void renderCrescentParticles(ServerLevel sl) {
			// Wide horizontal crescent arc (4.5 blocks wing-to-wing, curving boldly forward at center!)
			int halfSegments = 7;
			for (int i = -halfSegments; i <= halfSegments; i++) {
				double t = i / (double) halfSegments; // -1.0 .. +1.0
				double lateral = t * 2.25;
				double bowForward = (1.0 - t * t) * 1.15;
				double arcY = (1.0 - t * t) * 0.12;

				double px = this.pos.x + this.right.x * lateral + this.dir.x * bowForward;
				double py = this.pos.y + arcY;
				double pz = this.pos.z + this.right.z * lateral + this.dir.z * bowForward;

				// Leading razor ice-white gleam
				if (Math.abs(i) % 2 == 0) {
					sl.sendParticles(ParticleTypes.END_ROD, px, py, pz, 1, 0.04, 0.04, 0.04, 0.01);
				}
				// Dense luminous cyan crescent blade core
				sl.sendParticles(ParticleTypes.SNOWFLAKE, px, py, pz, 2, 0.10, 0.08, 0.10, 0.02);
				if (Math.abs(i) <= 5) {
					double backX = px - this.dir.x * 0.38;
					double backZ = pz - this.dir.z * 0.38;
					sl.sendParticles(FROST_CYAN_DUST, backX, py, backZ, 1, 0.08, 0.06, 0.08, 0.0);
				}
			}

			// Periodic giant sweep ribbon + flying packed-ice splinters in wake
			if (this.ticksElapsed % 2 == 0) {
				sl.sendParticles(ParticleTypes.SWEEP_ATTACK,
					this.pos.x + this.dir.x * 0.65, this.pos.y, this.pos.z + this.dir.z * 0.65,
					1, 0.15, 0.05, 0.15, 0.0);
				sl.sendParticles(
					new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
					this.pos.x, this.pos.y, this.pos.z,
					6, 1.15, 0.18, 1.15, 0.12
				);
			}
		}

		private void spawnTerminusBurst(ServerLevel sl, Vec3 endPos) {
			sl.playSound(null, endPos.x, endPos.y, endPos.z,
				SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.15f, 0.85f);
			sl.playSound(null, endPos.x, endPos.y, endPos.z,
				SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.05f, 0.92f);

			sl.sendParticles(ParticleTypes.SNOWFLAKE, endPos.x, endPos.y, endPos.z, 36, 1.35, 0.75, 1.35, 0.18);
			sl.sendParticles(ParticleTypes.END_ROD, endPos.x, endPos.y, endPos.z, 14, 1.10, 0.55, 1.10, 0.10);
			sl.sendParticles(FROST_WHITE_DUST, endPos.x, endPos.y, endPos.z, 16, 1.10, 0.60, 1.10, 0.04);
			sl.sendParticles(
				new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
				endPos.x, endPos.y, endPos.z, 22, 1.05, 0.65, 1.05, 0.22
			);
		}
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.white_tiger_frost_glaive.passive").withStyle(ChatFormatting.AQUA));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.white_tiger_frost_glaive.skill").withStyle(ChatFormatting.BLUE));
	}

	@Override
	public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
		if (clientRenderBridge != null) {
			clientRenderBridge.accept(consumer);
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "glaive_controller", 2, state -> state.setAndContinue(ANIM_IDLE))
			.triggerableAnim("slash", ANIM_SLASH));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}


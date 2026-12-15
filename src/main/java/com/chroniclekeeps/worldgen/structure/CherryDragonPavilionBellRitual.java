package com.chroniclekeeps.worldgen.structure;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.elite.kitsune.SilverKitsuneEntity;
import com.chroniclekeeps.registry.ModEntities;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Standalone Bell Summoning Ritual &amp; 30-Minute Persistent Cooldown Manager for
 * {@code chroniclekeeps:cherry_dragon_pavilion}.
 *
 * <ul>
 *   <li>Detects right-clicking {@link Blocks#BELL} strictly inside {@link #STRUCTURE_KEY}.</li>
 *   <li>Blocks summoning while an alive {@link SilverKitsuneEntity} is already within {@code 64} blocks of the bell.</li>
 *   <li>Enforces a persistent {@link SavedData} cooldown of <b>30 minutes ({@code 36,000 ticks})</b> per shrine bell,
 *       surviving world reloads &amp; server restarts.</li>
 *   <li>Plays a non-destructive 2-second ({@code 40-tick}) cherry-petal &amp; violet arcane ritual streaming from the
 *       Sanctuary Bell out onto the open North Gallery Plaza ({@code bellPos.offset(0, -3, -9)}), then summons
 *       {@link SilverKitsuneEntity} cleanly with {@code setPersistenceRequired()}.</li>
 * </ul>
 */
public final class CherryDragonPavilionBellRitual {
	public static final ResourceKey<Structure> STRUCTURE_KEY =
		ResourceKey.create(Registries.STRUCTURE, ChronicleKeepsMod.id("cherry_dragon_pavilion"));

	private static final double ACTIVE_BOSS_GUARD_RADIUS = 64.0;
	private static final long COOLDOWN_TICKS = 30L * 60L * 20L; // Exact 30 minutes (36,000 ticks)
	private static final int RITUAL_DURATION_TICKS = 40;        // 2.0 seconds

	private static final Map<ServerLevel, List<ActiveRitual>> ACTIVE_RITUALS = new HashMap<>();

	private CherryDragonPavilionBellRitual() {
	}

	public static void register() {
		UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
			if (world.isClientSide || hand != InteractionHand.MAIN_HAND || !(world instanceof ServerLevel serverLevel)) {
				return InteractionResult.PASS;
			}
			BlockPos pos = hitResult.getBlockPos();
			BlockState state = serverLevel.getBlockState(pos);
			if (!state.is(Blocks.BELL)) {
				return InteractionResult.PASS;
			}

			// Verify strictly that this bell sits inside chroniclekeeps:cherry_dragon_pavilion!
			StructureStart start = serverLevel.structureManager().getStructureWithPieceAt(
				pos, holder -> holder.is(STRUCTURE_KEY)
			);
			if (!start.isValid()) {
				return InteractionResult.PASS;
			}

			if (player instanceof ServerPlayer serverPlayer) {
				tryStartRitual(serverLevel, pos, serverPlayer);
			}
			// Return PASS so Minecraft still plays the physical bell swing & chime naturally!
			return InteractionResult.PASS;
		});

		ServerTickEvents.END_WORLD_TICK.register(CherryDragonPavilionBellRitual::tickWorldRituals);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> ACTIVE_RITUALS.clear());
	}

	private static void tryStartRitual(ServerLevel level, BlockPos bellPos, ServerPlayer player) {
		long now = level.getGameTime();
		long bellKey = bellPos.asLong();

		// 1. Active Boss Guard within 64 blocks
		AABB guardBox = new AABB(bellPos).inflate(ACTIVE_BOSS_GUARD_RADIUS);
		List<SilverKitsuneEntity> nearby = level.getEntitiesOfClass(
			SilverKitsuneEntity.class, guardBox, SilverKitsuneEntity::isAlive
		);
		if (!nearby.isEmpty()) {
			player.displayClientMessage(
				Component.literal("Linh hồn Bạch Ngân Cửu Vĩ đã thức tỉnh!")
					.withStyle(style -> style.withColor(0xD85CFF).withBold(true)),
				true
			);
			return;
		}

		// 2. Duplicate Ritual Guard
		List<ActiveRitual> list = ACTIVE_RITUALS.computeIfAbsent(level, k -> new ArrayList<>());
		for (ActiveRitual r : list) {
			if (r.bellPos.asLong() == bellKey) {
				player.displayClientMessage(
					Component.literal("Nghi thức triệu hồi Bạch Ngân Cửu Vĩ đang diễn ra...")
						.withStyle(style -> style.withColor(0xE0A0FF)),
					true
				);
				return;
			}
		}

		// 3. Persistent 30-Minute Cooldown Check (max 1 spawn per 30 minutes!)
		PavilionCooldownData cooldownData = PavilionCooldownData.get(level);
		long remainingTicks = cooldownData.getRemainingCooldown(bellKey, now);
		if (remainingTicks > 0L) {
			String timeText = formatRemainingTime(remainingTicks);
			player.displayClientMessage(
				Component.literal("Chuông linh cần tĩnh tâm thêm " + timeText + " trước khi triệu hồi lại!")
					.withStyle(style -> style.withColor(0xC878FF)),
				true
			);
			return;
		}

		// 4. Resolve safe unobstructed arena center on the North Gallery Plaza right before the Inner Sanctuary
		Vec3 arenaPos = resolveArenaSpawnPos(level, bellPos);
		cooldownData.setCooldown(bellKey, now + COOLDOWN_TICKS);

		list.add(new ActiveRitual(bellPos.immutable(), arenaPos));

		level.playSound(null, bellPos, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 1.8f, 0.72f);
		level.playSound(null, arenaPos.x, arenaPos.y, arenaPos.z, SoundEvents.FOX_SCREECH, SoundSource.HOSTILE, 1.35f, 0.92f);
		level.playSound(null, arenaPos.x, arenaPos.y, arenaPos.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.25f, 0.85f);

		player.displayClientMessage(
			Component.literal("Tiếng chuông thức tỉnh Bạch Ngân Cửu Vĩ – Yêu Hồ Tinh Thể!")
				.withStyle(style -> style.withColor(0xB80000).withBold(true)),
			true
		);
	}

	private static String formatRemainingTime(long remainingTicks) {
		long totalSecs = (remainingTicks + 19L) / 20L;
		long mins = totalSecs / 60L;
		long secs = totalSecs % 60L;
		if (mins > 0L) {
			return secs > 0L ? (mins + " phút " + secs + " giây") : (mins + " phút");
		}
		return secs + " giây";
	}

	/**
	 * Places the 1.8x Silver Kitsune cleanly on the open 7x6 North Gallery Plaza directly in front of the
	 * Inner Sanctuary entry bridge ({@code bellPos.offset(0, -3, -9)}, standing on solid y=4 quartz floor).
	 */
	private static Vec3 resolveArenaSpawnPos(ServerLevel level, BlockPos bellPos) {
		BlockPos ideal = bellPos.offset(0, -3, -9);
		if (isClearSpawnSpot(level, ideal)) {
			return new Vec3(ideal.getX() + 0.5, ideal.getY() + 0.05, ideal.getZ() + 0.5);
		}
		// Fallback search nearby if blocks were manually altered by players
		for (int dy = -2; dy <= 3; dy++) {
			BlockPos candidate = ideal.offset(0, dy, 0);
			if (isClearSpawnSpot(level, candidate)) {
				return new Vec3(candidate.getX() + 0.5, candidate.getY() + 0.05, candidate.getZ() + 0.5);
			}
		}
		int surfY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ideal.getX(), ideal.getZ());
		return new Vec3(ideal.getX() + 0.5, surfY + 0.05, ideal.getZ() + 0.5);
	}

	private static boolean isClearSpawnSpot(ServerLevel level, BlockPos feetPos) {
		if (level.getBlockState(feetPos.below()).getCollisionShape(level, feetPos.below()).isEmpty()) {
			return false;
		}
		for (int dy = 0; dy <= 2; dy++) {
			BlockPos p = feetPos.above(dy);
			if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) {
				return false;
			}
		}
		return true;
	}

	private static void tickWorldRituals(ServerLevel level) {
		List<ActiveRitual> list = ACTIVE_RITUALS.get(level);
		if (list == null || list.isEmpty()) {
			return;
		}

		Iterator<ActiveRitual> it = list.iterator();
		while (it.hasNext()) {
			ActiveRitual ritual = it.next();
			ritual.elapsedTicks++;
			float prog = Mth.clamp((float) ritual.elapsedTicks / (float) RITUAL_DURATION_TICKS, 0.0f, 1.0f);

			Vec3 bellCenter = Vec3.atCenterOf(ritual.bellPos);
			Vec3 target = ritual.arenaPos;

			// 1. Swirling cherry-petal & violet arcane stream flowing from Bell -> North Gallery Plaza
			if ((ritual.elapsedTicks & 1) == 0) {
				for (int s = 0; s < 3; s++) {
					float u = Mth.clamp(prog - s * 0.08f, 0.0f, 1.0f);
					double bx = Mth.lerp(u, bellCenter.x, target.x);
					double by = Mth.lerp(u, bellCenter.y, target.y + 1.2) + Math.sin(u * Math.PI) * 1.2;
					double bz = Mth.lerp(u, bellCenter.z, target.z);
					double swirlAng = ritual.elapsedTicks * 0.45 + s * 2.1;
					double swirlR = 0.55 * (1.0 - u * 0.5);
					level.sendParticles(
						ParticleTypes.CHERRY_LEAVES,
						bx + Math.cos(swirlAng) * swirlR, by, bz + Math.sin(swirlAng) * swirlR,
						1, 0.06, 0.06, 0.06, 0.02
					);
					level.sendParticles(
						ParticleTypes.WITCH,
						bx - Math.cos(swirlAng) * swirlR, by, bz - Math.sin(swirlAng) * swirlR,
						1, 0.05, 0.05, 0.05, 0.02
					);
				}
			}

			// 2. Converging arcane vortex at the summoning point
			int ringPts = 8;
			double ringR = Mth.lerp(prog, 2.8, 1.0);
			double spin = ritual.elapsedTicks * 0.34;
			for (int k = 0; k < ringPts; k++) {
				double a = spin + (k * Mth.TWO_PI) / ringPts;
				double px = target.x + Math.cos(a) * ringR;
				double pz = target.z + Math.sin(a) * ringR;
				double py = target.y + 0.15 + prog * 1.5 * ((k & 1) == 0 ? 1.0 : 0.35);
				level.sendParticles(
					(k % 3 == 0) ? ParticleTypes.END_ROD : ((k % 3 == 1) ? ParticleTypes.CHERRY_LEAVES : ParticleTypes.WITCH),
					px, py, pz,
					1, 0.02, 0.04, 0.02, 0.01
				);
			}

			if (ritual.elapsedTicks == 20) {
				level.playSound(null, target.x, target.y, target.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.35f, 0.78f);
			}

			// 3. Complete at tick 40 (2.0s): Spawn Silver Nine-Tailed Kitsune!
			if (ritual.elapsedTicks >= RITUAL_DURATION_TICKS) {
				spawnSilverKitsune(level, ritual);
				it.remove();
			}
		}
	}

	private static void spawnSilverKitsune(ServerLevel level, ActiveRitual ritual) {
		AABB guardBox = new AABB(ritual.bellPos).inflate(ACTIVE_BOSS_GUARD_RADIUS);
		if (!level.getEntitiesOfClass(SilverKitsuneEntity.class, guardBox, SilverKitsuneEntity::isAlive).isEmpty()) {
			return;
		}

		Vec3 pos = ritual.arenaPos;
		SilverKitsuneEntity boss = ModEntities.SILVER_KITSUNE.create(level);
		if (boss == null) {
			return;
		}

		// Face directly toward the Sanctuary Bell & player standing at the altar
		double dx = ritual.bellPos.getX() + 0.5 - pos.x;
		double dz = ritual.bellPos.getZ() + 0.5 - pos.z;
		float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;

		boss.moveTo(pos.x, pos.y, pos.z, yaw, 0.0f);
		boss.setYHeadRot(yaw);
		boss.yBodyRot = yaw;
		boss.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(pos)), MobSpawnType.TRIGGERED, null);
		boss.setPersistenceRequired();

		level.addFreshEntity(boss);

		// Non-destructive apparition burst (zero block damage!)
		level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1.4f, 0.65f);
		level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.FOX_SCREECH, SoundSource.HOSTILE, 1.45f, 0.90f);
		level.sendParticles(ParticleTypes.WITCH, pos.x, pos.y + 1.2, pos.z, 36, 1.30, 0.85, 1.30, 0.12);
		level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 1.2, pos.z, 24, 1.10, 0.85, 1.10, 0.14);
		level.sendParticles(ParticleTypes.CHERRY_LEAVES, pos.x, pos.y + 1.5, pos.z, 28, 1.50, 0.90, 1.50, 0.06);
	}

	private static final class ActiveRitual {
		final BlockPos bellPos;
		final Vec3 arenaPos;
		int elapsedTicks = 0;

		ActiveRitual(BlockPos bellPos, Vec3 arenaPos) {
			this.bellPos = bellPos;
			this.arenaPos = arenaPos;
		}
	}

	// =========================================================================
	// PERSISTENT SAVEDDATA: PER-BELL 30-MINUTE COOLDOWN SURVIVING WORLD RELOADS
	// =========================================================================
	private static final class PavilionCooldownData extends SavedData {
		private static final String DATA_NAME = "chroniclekeeps_cherry_dragon_pavilion_rituals";
		private final Map<Long, Long> cooldownUntilByBell = new HashMap<>();

		static PavilionCooldownData get(ServerLevel level) {
			return level.getDataStorage().computeIfAbsent(
				new Factory<>(PavilionCooldownData::new, PavilionCooldownData::load, DataFixTypes.LEVEL),
				DATA_NAME
			);
		}

		static PavilionCooldownData load(CompoundTag tag, HolderLookup.Provider registries) {
			PavilionCooldownData data = new PavilionCooldownData();
			ListTag list = tag.getList("Bells", Tag.TAG_COMPOUND);
			for (int i = 0; i < list.size(); i++) {
				CompoundTag entry = list.getCompound(i);
				data.cooldownUntilByBell.put(entry.getLong("Pos"), entry.getLong("Until"));
			}
			return data;
		}

		@Override
		public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
			ListTag list = new ListTag();
			for (Map.Entry<Long, Long> e : this.cooldownUntilByBell.entrySet()) {
				CompoundTag entry = new CompoundTag();
				entry.putLong("Pos", e.getKey());
				entry.putLong("Until", e.getValue());
				list.add(entry);
			}
			tag.put("Bells", list);
			return tag;
		}

		long getRemainingCooldown(long bellKey, long now) {
			Long until = this.cooldownUntilByBell.get(bellKey);
			if (until == null) {
				return 0L;
			}
			return Math.max(0L, until - now);
		}

		void setCooldown(long bellKey, long untilTick) {
			this.cooldownUntilByBell.put(bellKey, untilTick);
			this.setDirty();
		}
	}
}

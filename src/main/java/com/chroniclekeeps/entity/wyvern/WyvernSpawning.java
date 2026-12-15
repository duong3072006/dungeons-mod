package com.chroniclekeeps.entity.wyvern;

import com.chroniclekeeps.registry.ModEntities;
import com.chroniclekeeps.worldgen.CanarySanctuaryGuard;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Hệ thống sinh sản tự nhiên trên bầu trời các khu vực ĐỊA HÌNH CAO cho Hỏa Diệm Long Wyvern
 * ({@code chroniclekeeps:magma_wyvern}) trên Fabric 1.21.1:
 *
 * <ol>
 *   <li><b>Kênh 1 — NaturalSpawner ({@link BiomeModifications} + {@link SpawnPlacements}):</b>
 *       Đăng ký trên mọi biome núi/cao nguyên/vách đá/núi lửa (bao gồm Vanilla + Biomes O' Plenty)
 *       và toàn bộ biome mặt đất Overworld khi địa hình đạt độ cao tự nhiên {@code Y >= 92}.</li>
 *   <li><b>Kênh 2 — High-Terrain Sky Flock Spawner ({@link ServerTickEvents#END_WORLD_TICK}):</b>
 *       Khắc phục triệt để tình trạng mob hang động chiếm kín cap 70 {@code MONSTER} vào ban ngày!
 *       Chạy siêu nhẹ mỗi 160 ticks (8 giây), chỉ kiểm tra chunk đã load quanh người chơi (44–84 block),
 *       xác thực địa hình cao tự nhiên ({@code surfaceY >= 92}, trung bình vùng lân cận ±8 block {@code >= 84},
 *       khoảng không +14..+28 sạch block) và giới hạn mật độ 1 bầy / bán kính 160 block.</li>
 * </ol>
 */
public final class WyvernSpawning {
	// Trọng số sinh tự nhiên cho Vanilla NaturalSpawner
	public static final int SPAWN_WEIGHT_HIGHLAND = 12;
	public static final int SPAWN_WEIGHT_GENERAL_HIGH = 5;
	public static final int MIN_GROUP_SIZE = 2;
	public static final int MAX_GROUP_SIZE = 4;

	// Ngưỡng địa hình cao & giãn cách bầy đàn
	public static final int MIN_HIGH_TERRAIN_Y = 92;
	public static final int HIGH_PEAK_Y = 130;
	public static final int MIN_NEIGHBOR_AVG_Y = 84;
	public static final double FLOCK_EXCLUSION_RADIUS = 160.0;

	/** Thời gian chờ hồi sinh vùng núi sau khi Wyvern bị tiêu diệt: 5 phút (6000 ticks) trong bán kính 160 block. */
	public static final long KILL_RESPAWN_COOLDOWN_TICKS = 20L * 300L;
	public static final double KILL_COOLDOWN_RADIUS = FLOCK_EXCLUSION_RADIUS;

	// Cấu hình High-Terrain Sky Flock Spawner (chống nghẽn mob cap ban ngày, giữ 60+ FPS)
	private static final int SPAWN_TICK_INTERVAL = 160;        // 8 giây / lần kiểm tra
	private static final long PLAYER_FLOCK_COOLDOWN_TICKS = 1200L; // 60 giây giãn cách sau khi mở bầy gần 1 người chơi
	private static final int CANDIDATE_SAMPLES_PER_PLAYER = 6;
	private static final double MIN_SPAWN_DIST = 44.0;
	private static final double MAX_SPAWN_DIST = 84.0;
	private static final double MIN_PLAYER_SAFE_DIST_SQ = 36.0 * 36.0;

	private static final Set<ResourceKey<Biome>> HIGH_TERRAIN_BIOME_KEYS = Set.of(
		Biomes.JAGGED_PEAKS,
		Biomes.STONY_PEAKS,
		Biomes.FROZEN_PEAKS,
		Biomes.SNOWY_SLOPES,
		Biomes.GROVE,
		Biomes.MEADOW,
		Biomes.CHERRY_GROVE,
		Biomes.WINDSWEPT_HILLS,
		Biomes.WINDSWEPT_GRAVELLY_HILLS,
		Biomes.WINDSWEPT_FOREST,
		Biomes.WINDSWEPT_SAVANNA,
		Biomes.SAVANNA_PLATEAU,
		Biomes.BADLANDS,
		Biomes.ERODED_BADLANDS,
		Biomes.WOODED_BADLANDS,
		Biomes.STONY_SHORE
	);

	private static final Set<ResourceKey<Biome>> EXCLUDED_BIOME_KEYS = Set.of(
		Biomes.DEEP_DARK,
		Biomes.DRIPSTONE_CAVES,
		Biomes.LUSH_CAVES,
		Biomes.SWAMP,
		Biomes.MANGROVE_SWAMP
	);

	private static final String[] MODDED_HIGHLAND_KEYWORDS = {
		"mountain", "peak", "alps", "crag", "highland", "volcan",
		"cliff", "mesa", "ridge", "canyon", "rocky", "moor", "plateau", "summit"
	};

	private static final Predicate<BiomeSelectionContext> SURFACE_OVERWORLD_SELECTOR = ctx -> {
		if (!BiomeSelectors.foundInOverworld().test(ctx)) {
			return false;
		}
		if (EXCLUDED_BIOME_KEYS.contains(ctx.getBiomeKey())) {
			return false;
		}
		if (ctx.hasTag(BiomeTags.IS_OCEAN)
			|| ctx.hasTag(BiomeTags.IS_DEEP_OCEAN)
			|| ctx.hasTag(BiomeTags.IS_RIVER)
			|| ctx.hasTag(BiomeTags.IS_BEACH)) {
			return false;
		}
		String path = ctx.getBiomeKey().location().getPath().toLowerCase(Locale.ROOT);
		return !path.contains("cave") && !path.contains("ocean") && !path.contains("river") && !path.contains("deep_dark");
	};

	private static final Predicate<BiomeSelectionContext> HIGHLAND_BIOME_SELECTOR = ctx -> {
		if (!SURFACE_OVERWORLD_SELECTOR.test(ctx)) {
			return false;
		}
		if (ctx.hasTag(BiomeTags.IS_MOUNTAIN)
			|| ctx.hasTag(BiomeTags.IS_HILL)
			|| ctx.hasTag(BiomeTags.IS_BADLANDS)
			|| HIGH_TERRAIN_BIOME_KEYS.contains(ctx.getBiomeKey())) {
			return true;
		}
		String path = ctx.getBiomeKey().location().getPath().toLowerCase(Locale.ROOT);
		for (String kw : MODDED_HIGHLAND_KEYWORDS) {
			if (path.contains(kw)) {
				return true;
			}
		}
		return false;
	};

	private static final Predicate<BiomeSelectionContext> OTHER_OVERWORLD_HIGH_TERRAIN_SELECTOR =
		ctx -> SURFACE_OVERWORLD_SELECTOR.test(ctx) && !HIGHLAND_BIOME_SELECTOR.test(ctx);

	private static final Map<UUID, Long> PLAYER_LAST_SPAWN_TICK = new ConcurrentHashMap<>();
	private static boolean initialized = false;

	public static void init() {
		if (initialized) {
			return;
		}
		initialized = true;

		// 1. Điều kiện SpawnPlacements dựa theo độ cao & địa hình thực tế (cả ngày lẫn đêm)
		SpawnPlacements.register(
			ModEntities.MAGMA_WYVERN,
			SpawnPlacementTypes.NO_RESTRICTIONS,
			Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
			MagmaWyvernEntity::checkDragonSkySpawnRules
		);

		// 2A. Ưu tiên cao tại toàn bộ biome núi / cao nguyên / vách đá / núi lửa (Vanilla + Biomes O' Plenty)
		BiomeModifications.addSpawn(
			HIGHLAND_BIOME_SELECTOR,
			MobCategory.MONSTER,
			ModEntities.MAGMA_WYVERN,
			SPAWN_WEIGHT_HIGHLAND,
			MIN_GROUP_SIZE,
			MAX_GROUP_SIZE
		);

		// 2B. Cho phép xuất hiện ở bất kỳ biome mặt đất Overworld nào có địa hình nhô cao tự nhiên (Y >= 92)
		BiomeModifications.addSpawn(
			OTHER_OVERWORLD_HIGH_TERRAIN_SELECTOR,
			MobCategory.MONSTER,
			ModEntities.MAGMA_WYVERN,
			SPAWN_WEIGHT_GENERAL_HIGH,
			MIN_GROUP_SIZE,
			3
		);

		// 3. Bộ sinh bầy địa hình cao theo chu kỳ 8 giây (bảo đảm spawn ổn định cả ban ngày lẫn ban đêm)
		ServerTickEvents.END_WORLD_TICK.register(WyvernSpawning::tickHighTerrainSkySpawner);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> PLAYER_LAST_SPAWN_TICK.clear());
	}

	private static void tickHighTerrainSkySpawner(ServerLevel world) {
		if (world.dimension() != Level.OVERWORLD) {
			return;
		}
		long gameTime = world.getGameTime();
		if (gameTime % SPAWN_TICK_INTERVAL != 0L) {
			return;
		}
		if (world.getDifficulty() == Difficulty.PEACEFUL) {
			return;
		}
		if (!world.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) {
			return;
		}

		List<ServerPlayer> players = world.players();
		if (players.isEmpty()) {
			return;
		}

		RandomSource random = world.getRandom();
		for (ServerPlayer player : players) {
			if (!player.isAlive() || player.isSpectator()) {
				continue;
			}
			long lastSpawn = PLAYER_LAST_SPAWN_TICK.getOrDefault(player.getUUID(), Long.MIN_VALUE / 2);
			if (gameTime - lastSpawn < PLAYER_FLOCK_COOLDOWN_TICKS) {
				continue;
			}

			// Nếu khu vực quanh người chơi đang trong thời gian chờ hồi sinh sau khi hạ Wyvern thì bỏ qua ngay
			if (isInKillRespawnCooldown(world, player.blockPosition())) {
				continue;
			}

			// Kiểm tra nhanh quanh người chơi: nếu đã có bầy Wyvern trong vùng 160 block thì bỏ qua
			AABB playerVicinity = player.getBoundingBox().inflate(FLOCK_EXCLUSION_RADIUS);
			List<MagmaWyvernEntity> existingNearPlayer = world.getEntitiesOfClass(
				MagmaWyvernEntity.class,
				playerVicinity,
				MagmaWyvernEntity::isAlive
			);
			if (!existingNearPlayer.isEmpty()) {
				continue;
			}

			if (trySpawnHighTerrainFlockNearPlayer(world, player, players, random)) {
				PLAYER_LAST_SPAWN_TICK.put(player.getUUID(), gameTime);
				// Tối đa 1 bầy mới mỗi nhịp tick 8 giây toàn server để không bao giờ gây spike TPS
				return;
			}
		}
	}

	private static boolean trySpawnHighTerrainFlockNearPlayer(
		ServerLevel world,
		ServerPlayer anchorPlayer,
		List<ServerPlayer> allPlayers,
		RandomSource random
	) {
		for (int attempt = 0; attempt < CANDIDATE_SAMPLES_PER_PLAYER; attempt++) {
			double angle = random.nextDouble() * Mth.TWO_PI;
			double dist = MIN_SPAWN_DIST + random.nextDouble() * (MAX_SPAWN_DIST - MIN_SPAWN_DIST);
			int cx = Mth.floor(anchorPlayer.getX() + Math.cos(angle) * dist);
			int cz = Mth.floor(anchorPlayer.getZ() + Math.sin(angle) * dist);

			// Tránh ép load chunk chưa sinh và cấm tuyệt đối sinh quanh Vương Thành Canary
			if (CanarySanctuaryGuard.isInSanctuary(world, cx + 0.5, cz + 0.5)) {
				continue;
			}
			BlockPos probePos = new BlockPos(cx, MIN_HIGH_TERRAIN_Y, cz);
			if (!world.hasChunkAt(probePos)) {
				continue;
			}

			int surfaceY = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz);
			if (surfaceY < MIN_HIGH_TERRAIN_Y) {
				continue;
			}

			BlockPos surfacePos = new BlockPos(cx, surfaceY, cz);

			// Giữ khoảng cách an toàn tối thiểu 36 block với mọi người chơi (không bật ra ngay trước mặt)
			boolean tooCloseToAnyPlayer = false;
			for (ServerPlayer other : allPlayers) {
				if (other.isAlive() && !other.isSpectator()
					&& other.distanceToSqr(cx + 0.5, surfaceY + 22.0, cz + 0.5) < MIN_PLAYER_SAFE_DIST_SQ) {
					tooCloseToAnyPlayer = true;
					break;
				}
			}
			if (tooCloseToAnyPlayer) {
				continue;
			}

			// Xác thực địa hình cao tự nhiên (không phải cột đất/skybase) + bầu trời sạch block + mật độ vùng 160 block
			if (!MagmaWyvernEntity.isValidHighTerrainSpawnSpot(world, surfacePos, true)) {
				continue;
			}

			// Quy mô đàn tỷ lệ theo độ cao địa hình: đỉnh cao >= 130 sinh 3–4 con, sườn/cao nguyên 92–129 sinh 2–3 con
			int flockSize = surfaceY >= HIGH_PEAK_Y
				? (3 + random.nextInt(2))
				: (MIN_GROUP_SIZE + random.nextInt(2));

			int skyLift = 20 + random.nextInt(11); // +20..+30 block phía trên đỉnh/sườn cao
			int homeY = Mth.clamp(surfaceY + skyLift, world.getMinBuildHeight() + 32, world.getMaxBuildHeight() - 10);
			SpawnGroupData flockData = new MagmaWyvernEntity.FlockSpawnGroupData(
				new BlockPos(cx, homeY, cz),
				random.nextDouble() * Mth.TWO_PI
			);

			int spawned = 0;
			for (int i = 0; i < flockSize; i++) {
				MagmaWyvernEntity wyvern = ModEntities.MAGMA_WYVERN.create(world);
				if (wyvern == null) {
					break;
				}
				wyvern.moveTo(cx + 0.5, surfaceY, cz + 0.5, random.nextFloat() * 360.0f, 0.0f);
				flockData = wyvern.finalizeSpawn(
					world,
					world.getCurrentDifficultyAt(surfacePos),
					MobSpawnType.NATURAL,
					flockData
				);
				if (world.addFreshEntity(wyvern)) {
					spawned++;
				}
			}

			if (spawned > 0) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Ghi nhận vùng chờ hồi sinh ({@code 5 phút / 6000 ticks}, bán kính {@code 160 block}) khi một Wyvern bị tiêu diệt.
	 * Lưu bền vào {@link SavedData} nên không bị reset khi thoát/tải lại thế giới.
	 */
	public static void recordKillCooldown(ServerLevel world, BlockPos deathPos, @Nullable BlockPos flockHomePos) {
		if (world.dimension() != Level.OVERWORLD) {
			return;
		}
		long unlockTick = world.getGameTime() + KILL_RESPAWN_COOLDOWN_TICKS;
		WyvernCooldownSavedData data = WyvernCooldownSavedData.get(world);
		data.recordZone(deathPos.getX(), deathPos.getZ(), unlockTick, world.getGameTime());
		if (flockHomePos != null) {
			data.recordZone(flockHomePos.getX(), flockHomePos.getZ(), unlockTick, world.getGameTime());
		}
	}

	/**
	 * Kiểm tra tọa độ {@code pos} có đang nằm trong vùng chờ hồi sinh sau khi Wyvern bị đánh chết hay không.
	 * Áp dụng chung cho cả Vanilla NaturalSpawner lẫn bộ sinh bầy theo chu kỳ 8 giây.
	 */
	public static boolean isInKillRespawnCooldown(ServerLevel world, BlockPos pos) {
		if (world.dimension() != Level.OVERWORLD) {
			return false;
		}
		return WyvernCooldownSavedData.get(world).isBlocked(
			pos.getX(),
			pos.getZ(),
			world.getGameTime(),
			KILL_COOLDOWN_RADIUS
		);
	}

	private static final class WyvernCooldownSavedData extends SavedData {
		private static final String DATA_NAME = "chroniclekeeps_wyvern_respawn_cooldown";
		private static final double MERGE_DIST_SQ = 32.0 * 32.0;

		private static final SavedData.Factory<WyvernCooldownSavedData> FACTORY = new SavedData.Factory<>(
			WyvernCooldownSavedData::new,
			WyvernCooldownSavedData::load,
			null
		);

		private record CooldownZone(int x, int z, long unlockTick) {}

		private final List<CooldownZone> zones = new ArrayList<>();

		private static WyvernCooldownSavedData get(ServerLevel world) {
			return world.getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
		}

		private static WyvernCooldownSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
			WyvernCooldownSavedData data = new WyvernCooldownSavedData();
			ListTag list = tag.getList("Zones", Tag.TAG_COMPOUND);
			for (int i = 0; i < list.size(); i++) {
				CompoundTag c = list.getCompound(i);
				data.zones.add(new CooldownZone(c.getInt("X"), c.getInt("Z"), c.getLong("UnlockTick")));
			}
			return data;
		}

		@Override
		public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
			ListTag list = new ListTag();
			synchronized (this.zones) {
				for (CooldownZone zone : this.zones) {
					CompoundTag c = new CompoundTag();
					c.putInt("X", zone.x());
					c.putInt("Z", zone.z());
					c.putLong("UnlockTick", zone.unlockTick());
					list.add(c);
				}
			}
			tag.put("Zones", list);
			return tag;
		}

		void recordZone(int x, int z, long unlockTick, long nowTick) {
			synchronized (this.zones) {
				pruneExpiredLocked(nowTick);
				for (int i = 0; i < this.zones.size(); i++) {
					CooldownZone existing = this.zones.get(i);
					double dx = existing.x() - x;
					double dz = existing.z() - z;
					if (dx * dx + dz * dz <= MERGE_DIST_SQ) {
						this.zones.set(i, new CooldownZone(x, z, Math.max(existing.unlockTick(), unlockTick)));
						this.setDirty();
						return;
					}
				}
				this.zones.add(new CooldownZone(x, z, unlockTick));
				this.setDirty();
			}
		}

		boolean isBlocked(int x, int z, long nowTick, double radius) {
			double radiusSq = radius * radius;
			synchronized (this.zones) {
				if (pruneExpiredLocked(nowTick)) {
					this.setDirty();
				}
				for (CooldownZone zone : this.zones) {
					double dx = zone.x() - x;
					double dz = zone.z() - z;
					if (dx * dx + dz * dz <= radiusSq) {
						return true;
					}
				}
			}
			return false;
		}

		private boolean pruneExpiredLocked(long nowTick) {
			boolean removed = false;
			Iterator<CooldownZone> it = this.zones.iterator();
			while (it.hasNext()) {
				if (it.next().unlockTick() <= nowTick) {
					it.remove();
					removed = true;
				}
			}
			return removed;
		}
	}

	private WyvernSpawning() {
	}
}

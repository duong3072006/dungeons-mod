package com.chroniclekeeps.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Persistent per-dimension {@link SavedData} + thread-safe atomic guard that permanently records every
 * consumed {@code boss_spawn:<boss_id>} marker coordinate with {@code WasSpawned: 1b} on disk
 * ({@code world/data/chroniclekeeps_boss_spawns.dat}).
 *
 * <p>Eliminates boss duplication across multi-chunk structure placement, chunk reloads, and server restarts.</p>
 */
public final class BossSpawnSavedData extends SavedData {
	private static final String DATA_NAME = "chroniclekeeps_boss_spawns";
	private static final Object STORAGE_LOCK = new Object();

	private static final SavedData.Factory<BossSpawnSavedData> FACTORY = new SavedData.Factory<>(
		BossSpawnSavedData::new,
		BossSpawnSavedData::load,
		null
	);

	private final Set<String> spawnedKeys = ConcurrentHashMap.newKeySet();

	public BossSpawnSavedData() {
	}

	public static BossSpawnSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
		BossSpawnSavedData data = new BossSpawnSavedData();
		ListTag entries = tag.getList("SpawnedBossMarkers", Tag.TAG_COMPOUND);
		for (int i = 0; i < entries.size(); i++) {
			CompoundTag entry = entries.getCompound(i);
			if (entry.getBoolean("WasSpawned")) {
				String key = entry.getString("Key");
				if (!key.isEmpty()) {
					data.spawnedKeys.add(key);
				}
			}
		}
		return data;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		ListTag entries = new ListTag();
		for (String key : this.spawnedKeys) {
			CompoundTag entry = new CompoundTag();
			entry.putString("Key", key);
			entry.putBoolean("WasSpawned", true);
			entries.add(entry);
		}
		tag.put("SpawnedBossMarkers", entries);
		return tag;
	}

	private static BossSpawnSavedData get(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
	}

	private static String makeKey(ServerLevel level, String bossId, BlockPos worldPos) {
		return level.dimension().location() + "|" + bossId + "|" + worldPos.asLong();
	}

	/**
	 * Atomically claims a boss spawn marker coordinate ({@code WasSpawned: 1b}) scoped strictly to
	 * the owning {@link ServerLevel} and persisted to disk ({@code chroniclekeeps_boss_spawns.dat}).
	 *
	 * @return {@code true} ONLY on the very first claim; {@code false} on every subsequent chunk pass,
	 *         chunk reload, or post-restart placement at that coordinate.
	 */
	public static boolean tryClaim(ServerLevelAccessor levelAccessor, String bossId, BlockPos worldPos) {
		ServerLevel level = levelAccessor.getLevel();
		String key = makeKey(level, bossId, worldPos);
		synchronized (STORAGE_LOCK) {
			BossSpawnSavedData data = get(level);
			if (!data.spawnedKeys.add(key)) {
				return false;
			}
			data.setDirty();
			return true;
		}
	}

	/**
	 * Releases a previously acquired claim strictly if entity creation threw an unexpected exception.
	 */
	public static void releaseClaim(ServerLevelAccessor levelAccessor, String bossId, BlockPos worldPos) {
		ServerLevel level = levelAccessor.getLevel();
		String key = makeKey(level, bossId, worldPos);
		synchronized (STORAGE_LOCK) {
			BossSpawnSavedData data = get(level);
			if (data.spawnedKeys.remove(key)) {
				data.setDirty();
			}
		}
	}
}

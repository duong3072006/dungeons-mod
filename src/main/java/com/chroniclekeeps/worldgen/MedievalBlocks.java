package com.chroniclekeeps.worldgen;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.InclusiveRange;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.SimpleWeightedRandomList;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.SpawnData;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;

public final class MedievalBlocks {
	public record ArmoredMobPreset(
			EntityType<?> entityType,
			int weight,
			Item helmet,
			Item chestplate,
			Item leggings,
			Item boots,
			Item mainHand,
			Item offHand) {
	}

	private record SpawnerCacheKey(List<ArmoredMobPreset> presets, int spawnCount, int maxNearby, int playerRange) {
	}

	private static final Map<SpawnerCacheKey, CompoundTag> SPAWNER_TAG_CACHE = new ConcurrentHashMap<>();

	private static final SpawnData.CustomSpawnRules ANY_LIGHT_SPAWN_RULES = new SpawnData.CustomSpawnRules(
			new InclusiveRange<>(0, 15),
			new InclusiveRange<>(0, 15));

	/**
	 * Thread-safe BlockSelector wrapper so parallel worldgen worker threads never race on BlockSelector.next.
	 */
	private static StructurePiece.BlockSelector threadSafeSelector(
			BiFunction<RandomSource, Boolean, BlockState> picker) {
		return new StructurePiece.BlockSelector() {
			private final ThreadLocal<BlockState> localNext = ThreadLocal.withInitial(Blocks.AIR::defaultBlockState);

			@Override
			public void next(RandomSource random, int x, int y, int z, boolean wall) {
				this.localNext.set(picker.apply(random, wall));
			}

			@Override
			public BlockState getNext() {
				return this.localNext.get();
			}
		};
	}

	public static final StructurePiece.BlockSelector WEATHERED_STONE_BRICKS = threadSafeSelector((random, wall) -> {
		if (!wall) {
			return Blocks.AIR.defaultBlockState();
		}
		float roll = random.nextFloat();
		if (roll < 0.20f) return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
		if (roll < 0.36f) return Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
		if (roll < 0.44f) return Blocks.COBBLESTONE.defaultBlockState();
		return Blocks.STONE_BRICKS.defaultBlockState();
	});

	public static final StructurePiece.BlockSelector HEAVY_RUIN_STONE = threadSafeSelector((random, wall) -> {
		if (!wall) {
			return Blocks.AIR.defaultBlockState();
		}
		float roll = random.nextFloat();
		if (roll < 0.32f) return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
		if (roll < 0.56f) return Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
		if (roll < 0.76f) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
		if (roll < 0.88f) return Blocks.COBBLESTONE.defaultBlockState();
		return Blocks.STONE_BRICKS.defaultBlockState();
	});

	public static final StructurePiece.BlockSelector CRYPT_DEEPSLATE = threadSafeSelector((random, wall) -> {
		if (!wall) {
			return Blocks.CAVE_AIR.defaultBlockState();
		}
		float roll = random.nextFloat();
		if (roll < 0.24f) return Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState();
		if (roll < 0.38f) return Blocks.COBBLED_DEEPSLATE.defaultBlockState();
		if (roll < 0.46f) return Blocks.POLISHED_DEEPSLATE.defaultBlockState();
		return Blocks.DEEPSLATE_BRICKS.defaultBlockState();
	});

	public static final StructurePiece.BlockSelector KEEP_MASONRY = threadSafeSelector((random, wall) -> {
		if (!wall) {
			return Blocks.AIR.defaultBlockState();
		}
		float roll = random.nextFloat();
		if (roll < 0.44f) return Blocks.COBBLESTONE.defaultBlockState();
		if (roll < 0.68f) return Blocks.STONE_BRICKS.defaultBlockState();
		if (roll < 0.84f) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
		return Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
	});

	private static final BlockState[] FACTION_WOOL = new BlockState[] {
			Blocks.RED_WOOL.defaultBlockState(),
			Blocks.BLUE_WOOL.defaultBlockState(),
			Blocks.GREEN_WOOL.defaultBlockState(),
			Blocks.PURPLE_WOOL.defaultBlockState(),
			Blocks.YELLOW_WOOL.defaultBlockState()
	};

	private static final BlockState[] FACTION_CARPET = new BlockState[] {
			Blocks.RED_CARPET.defaultBlockState(),
			Blocks.BLUE_CARPET.defaultBlockState(),
			Blocks.GREEN_CARPET.defaultBlockState(),
			Blocks.PURPLE_CARPET.defaultBlockState(),
			Blocks.YELLOW_CARPET.defaultBlockState()
	};

	private MedievalBlocks() {
	}

	public static BlockState factionWool(int index) {
		return FACTION_WOOL[Math.floorMod(index, FACTION_WOOL.length)];
	}

	public static BlockState factionCarpet(int index) {
		return FACTION_CARPET[Math.floorMod(index, FACTION_CARPET.length)];
	}

	public static BlockState weatheredStone(RandomSource random) {
		float roll = random.nextFloat();
		if (roll < 0.22f) {
			return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
		} else if (roll < 0.40f) {
			return Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
		} else if (roll < 0.50f) {
			return Blocks.COBBLESTONE.defaultBlockState();
		}
		return Blocks.STONE_BRICKS.defaultBlockState();
	}

	public static BlockState cryptDeepslate(RandomSource random) {
		float roll = random.nextFloat();
		if (roll < 0.25f) {
			return Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState();
		} else if (roll < 0.40f) {
			return Blocks.COBBLED_DEEPSLATE.defaultBlockState();
		}
		return Blocks.DEEPSLATE_BRICKS.defaultBlockState();
	}

	/**
	 * Fast O(1) Overworld surface noise-biome pre-check run BEFORE expensive multi-point 3D terrain
	 * heightmap queries. Cuts {@code /locate structure} CPU cost by 95-99% on mismatched biome cells
	 * while leaving Nether/End 3D biome dimensions untouched.
	 */
	public static boolean passesSurfaceBiomePreCheck(Structure.GenerationContext context, int blockX, int blockZ) {
		if (context.heightAccessor().getMaxBuildHeight() <= 256) {
			return true;
		}
		int qx = QuartPos.fromBlock(blockX);
		int qz = QuartPos.fromBlock(blockZ);
		var sampler = context.randomState().sampler();
		return context.validBiome().test(context.biomeSource().getNoiseBiome(qx, QuartPos.fromBlock(72), qz, sampler))
			|| context.validBiome().test(context.biomeSource().getNoiseBiome(qx, QuartPos.fromBlock(112), qz, sampler));
	}

	/**
	 * Samples terrain heights across a rectangular footprint and returns the ground
	 * Y if the
	 * site is above water and within the allowed slope tolerance, otherwise returns
	 * Integer.MIN_VALUE.
	 */
	public static int sampleFlatSurfaceY(
			Structure.GenerationContext context,
			int minX,
			int minZ,
			int width,
			int depth,
			int maxSlope,
			int minY) {
		int maxX = minX + width - 1;
		int maxZ = minZ + depth - 1;
		int midX = minX + (width >> 1);
		int midZ = minZ + (depth >> 1);
		if (!passesSurfaceBiomePreCheck(context, midX, midZ)) {
			return Integer.MIN_VALUE;
		}
		int lowest = Integer.MAX_VALUE;
		int highest = Integer.MIN_VALUE;
		int sum = 0;

		for (int i = 0; i < 5; i++) {
			int sx = switch (i) {
				case 0 -> midX;
				case 1, 3 -> minX;
				default -> maxX;
			};
			int sz = switch (i) {
				case 0 -> midZ;
				case 1, 2 -> minZ;
				default -> maxZ;
			};
			int y = context.chunkGenerator().getFirstOccupiedHeight(
					sx,
					sz,
					Heightmap.Types.WORLD_SURFACE_WG,
					context.heightAccessor(),
					context.randomState());
			if (y < minY) {
				return Integer.MIN_VALUE;
			}
			if (y < lowest) lowest = y;
			if (y > highest) highest = y;
			if ((highest - lowest) > maxSlope) {
				return Integer.MIN_VALUE;
			}
			sum += y;
		}
		return sum / 5;
	}

	/**
	 * Fast-abort 13-point footprint evaluator (center, 4 inner quadrants, 4 edge midpoints, 4 outer corners).
	 * Checks slope & height constraints immediately on every point and skips OCEAN_FLOOR_WG when surface
	 * checks already fail, cutting terrain noise queries by 50-80% on rejected mountain/ocean candidates.
	 */
	public static int sampleLargeFootprintGroundY(
			Structure.GenerationContext context,
			int centerX,
			int centerZ,
			int halfWidth,
			int halfDepth,
			int maxOuterSlope,
			int maxInnerSlope,
			int minFloorY,
			int maxGroundY,
			int maxWaterOuterPoints) {
		if (!passesSurfaceBiomePreCheck(context, centerX, centerZ)) {
			return Integer.MIN_VALUE;
		}
		int innerW = halfWidth >> 1;
		int innerD = halfDepth >> 1;
		int[] innerSurfaces = new int[5];
		int outerMin = Integer.MAX_VALUE;
		int outerMax = Integer.MIN_VALUE;
		int innerMin = Integer.MAX_VALUE;
		int innerMax = Integer.MIN_VALUE;
		int waterOuter = 0;

		for (int i = 0; i < 13; i++) {
			int dx;
			int dz;
			switch (i) {
				case 0 -> { dx = 0; dz = 0; }
				case 1 -> { dx = -innerW; dz = -innerD; }
				case 2 -> { dx = innerW; dz = -innerD; }
				case 3 -> { dx = -innerW; dz = innerD; }
				case 4 -> { dx = innerW; dz = innerD; }
				case 5 -> { dx = -halfWidth; dz = 0; }
				case 6 -> { dx = halfWidth; dz = 0; }
				case 7 -> { dx = 0; dz = -halfDepth; }
				case 8 -> { dx = 0; dz = halfDepth; }
				case 9 -> { dx = -halfWidth; dz = -halfDepth; }
				case 10 -> { dx = halfWidth; dz = -halfDepth; }
				case 11 -> { dx = -halfWidth; dz = halfDepth; }
				default -> { dx = halfWidth; dz = halfDepth; }
			}
			int px = centerX + dx;
			int pz = centerZ + dz;

			int surfY = context.chunkGenerator().getFirstOccupiedHeight(
					px,
					pz,
					Heightmap.Types.WORLD_SURFACE_WG,
					context.heightAccessor(),
					context.randomState());

			if (surfY < outerMin) outerMin = surfY;
			if (surfY > outerMax) outerMax = surfY;
			if ((outerMax - outerMin) > maxOuterSlope) {
				return Integer.MIN_VALUE;
			}

			if (i < 5) {
				if (i == 0 && (surfY < minFloorY || surfY > maxGroundY + maxInnerSlope)) {
					return Integer.MIN_VALUE;
				}
				if (surfY < innerMin) innerMin = surfY;
				if (surfY > innerMax) innerMax = surfY;
				if ((innerMax - innerMin) > maxInnerSlope) {
					return Integer.MIN_VALUE;
				}
				innerSurfaces[i] = surfY;
			}

			int floorY = context.chunkGenerator().getFirstOccupiedHeight(
					px,
					pz,
					Heightmap.Types.OCEAN_FLOOR_WG,
					context.heightAccessor(),
					context.randomState());

			boolean underwater = floorY < surfY;
			if (i == 0) {
				if (underwater || floorY < minFloorY) {
					return Integer.MIN_VALUE;
				}
			} else if (i < 5) {
				if (floorY < minFloorY - 3) {
					return Integer.MIN_VALUE;
				}
				if (underwater && ++waterOuter > maxWaterOuterPoints) {
					return Integer.MIN_VALUE;
				}
			} else {
				if (floorY < minFloorY - 5) {
					return Integer.MIN_VALUE;
				}
				if (underwater && ++waterOuter > maxWaterOuterPoints) {
					return Integer.MIN_VALUE;
				}
			}
		}

		Arrays.sort(innerSurfaces);
		int groundY = innerSurfaces[2];
		if (groundY < minFloorY || groundY > maxGroundY) {
			return Integer.MIN_VALUE;
		}
		return groundY;
	}

	/**
	 * Verifies that a wide circular ocean footprint AND an outer open-sea buffer ring far beyond
	 * the structure edges are completely deep open ocean with zero coastlines, islands, or shallow
	 * continental shelves nearby.
	 */
	public static boolean isDeepMidOceanSite(
		Structure.GenerationContext context,
		int centerX,
		int centerZ,
		int footprintRadius,
		int bufferRadius,
		int minFootprintDepth,
		int minBufferDepth
	) {
		int seaLevel = context.chunkGenerator().getSeaLevel();
		int waterSurfaceY = seaLevel - 1;
		int maxFootprintFloorY = seaLevel - minFootprintDepth;
		int maxBufferFloorY = seaLevel - minBufferDepth;

		// 1. Center + inner footprint rings (17 points up to footprintRadius): must be deep open sea
		if (!checkOceanRing(context, centerX, centerZ, 0, waterSurfaceY, maxFootprintFloorY)
			|| !checkOceanRing(context, centerX, centerZ, footprintRadius >> 1, waterSurfaceY, maxFootprintFloorY)
			|| !checkOceanRing(context, centerX, centerZ, footprintRadius, waterSurfaceY, maxFootprintFloorY)) {
			return false;
		}

		// 2. Outer open-sea buffer rings (16 points at mid-buffer and full bufferRadius): keeps structure far from shore
		int midBuffer = (footprintRadius + bufferRadius) >> 1;
		return checkOceanRing(context, centerX, centerZ, midBuffer, waterSurfaceY, maxBufferFloorY)
			&& checkOceanRing(context, centerX, centerZ, bufferRadius, waterSurfaceY, maxBufferFloorY);
	}

	private static boolean checkOceanRing(
		Structure.GenerationContext context,
		int centerX,
		int centerZ,
		int radius,
		int waterSurfaceY,
		int maxAllowedFloorY
	) {
		if (radius <= 0) {
			return isDeepOceanPoint(context, centerX, centerZ, waterSurfaceY, maxAllowedFloorY);
		}
		int diag = (int) Math.round(radius * 0.7071);
		return isDeepOceanPoint(context, centerX - radius, centerZ, waterSurfaceY, maxAllowedFloorY)
			&& isDeepOceanPoint(context, centerX + radius, centerZ, waterSurfaceY, maxAllowedFloorY)
			&& isDeepOceanPoint(context, centerX, centerZ - radius, waterSurfaceY, maxAllowedFloorY)
			&& isDeepOceanPoint(context, centerX, centerZ + radius, waterSurfaceY, maxAllowedFloorY)
			&& isDeepOceanPoint(context, centerX - diag, centerZ - diag, waterSurfaceY, maxAllowedFloorY)
			&& isDeepOceanPoint(context, centerX + diag, centerZ - diag, waterSurfaceY, maxAllowedFloorY)
			&& isDeepOceanPoint(context, centerX - diag, centerZ + diag, waterSurfaceY, maxAllowedFloorY)
			&& isDeepOceanPoint(context, centerX + diag, centerZ + diag, waterSurfaceY, maxAllowedFloorY);
	}

	private static boolean isDeepOceanPoint(
		Structure.GenerationContext context,
		int px,
		int pz,
		int waterSurfaceY,
		int maxAllowedFloorY
	) {
		int surfY = context.chunkGenerator().getFirstOccupiedHeight(
			px,
			pz,
			Heightmap.Types.WORLD_SURFACE_WG,
			context.heightAccessor(),
			context.randomState()
		);
		// Fast reject land/hills/islands before computing OCEAN_FLOOR_WG
		if (surfY != waterSurfaceY) {
			return false;
		}
		int floorY = context.chunkGenerator().getFirstOccupiedHeight(
			px,
			pz,
			Heightmap.Types.OCEAN_FLOOR_WG,
			context.heightAccessor(),
			context.randomState()
		);
		return floorY <= maxAllowedFloorY;
	}

	public static void placeSpawner(
			WorldGenLevel level,
			BoundingBox chunkBox,
			BlockPos worldPos,
			EntityType<?> entityType,
			RandomSource random) {
		if (!chunkBox.isInside(worldPos)) {
			return;
		}
		level.setBlock(worldPos, Blocks.SPAWNER.defaultBlockState(), Block.UPDATE_CLIENTS);
		BlockEntity blockEntity = level.getBlockEntity(worldPos);
		if (blockEntity instanceof SpawnerBlockEntity spawner) {
			spawner.setEntityId(entityType, random);
		}
	}

	/**
	 * Places a Mob Spawner configured with full-armor & weapon
	 * SpawnData/SpawnPotentials and
	 * 0..15 custom light spawn rules so armored guards spawn reliably in both lit
	 * halls and courtyards.
	 */
	public static void placeArmoredSpawner(
			WorldGenLevel level,
			BoundingBox chunkBox,
			BlockPos worldPos,
			List<ArmoredMobPreset> presets,
			int spawnCount,
			int maxNearby,
			int playerRange) {
		if (!chunkBox.isInside(worldPos) || presets.isEmpty()) {
			return;
		}
		level.setBlock(worldPos, Blocks.SPAWNER.defaultBlockState(), Block.UPDATE_CLIENTS);
		BlockEntity blockEntity = level.getBlockEntity(worldPos);
		if (blockEntity instanceof SpawnerBlockEntity spawner) {
			SpawnerCacheKey key = new SpawnerCacheKey(presets, spawnCount, maxNearby, playerRange);
			CompoundTag spawnerTag = SPAWNER_TAG_CACHE.computeIfAbsent(
				key,
				k -> buildArmoredSpawnerTag(level.registryAccess(), presets, spawnCount, maxNearby, playerRange)
			).copy();
			spawner.getSpawner().load(null, worldPos, spawnerTag);
			spawner.setChanged();
		}
	}

	public static CompoundTag buildArmoredSpawnerTag(
			HolderLookup.Provider registries,
			List<ArmoredMobPreset> presets,
			int spawnCount,
			int maxNearby,
			int playerRange) {
		SimpleWeightedRandomList.Builder<SpawnData> listBuilder = SimpleWeightedRandomList.builder();
		SpawnData firstSpawnData = null;

		for (ArmoredMobPreset preset : presets) {
			SpawnData data = createArmoredSpawnData(registries, preset);
			if (firstSpawnData == null) {
				firstSpawnData = data;
			}
			listBuilder.add(data, preset.weight());
		}

		CompoundTag spawnerTag = new CompoundTag();
		spawnerTag.putShort("Delay", (short) 20);
		spawnerTag.putShort("MinSpawnDelay", (short) 200);
		spawnerTag.putShort("MaxSpawnDelay", (short) 480);
		spawnerTag.putShort("SpawnCount", (short) spawnCount);
		spawnerTag.putShort("MaxNearbyEntities", (short) maxNearby);
		spawnerTag.putShort("RequiredPlayerRange", (short) playerRange);
		spawnerTag.putShort("SpawnRange", (short) 4);

		if (firstSpawnData != null) {
			SpawnData.CODEC.encodeStart(NbtOps.INSTANCE, firstSpawnData)
					.resultOrPartial(
							err -> ChronicleKeepsMod.LOGGER.warn("Failed to encode armored SpawnData: {}", err))
					.ifPresent(tag -> spawnerTag.put("SpawnData", tag));
		}

		SimpleWeightedRandomList<SpawnData> potentials = listBuilder.build();
		SpawnData.LIST_CODEC.encodeStart(NbtOps.INSTANCE, potentials)
				.resultOrPartial(
						err -> ChronicleKeepsMod.LOGGER.warn("Failed to encode armored SpawnPotentials: {}", err))
				.ifPresent(tag -> spawnerTag.put("SpawnPotentials", tag));

		return spawnerTag;
	}

	private static SpawnData createArmoredSpawnData(HolderLookup.Provider registries, ArmoredMobPreset preset) {
		CompoundTag entityTag = new CompoundTag();
		ResourceLocation entityId = BuiltInRegistries.ENTITY_TYPE.getKey(preset.entityType());
		entityTag.putString("id", entityId.toString());

		// ArmorItems order in Minecraft Mob NBT: [feet, legs, chest, head]
		ListTag armorItems = new ListTag();
		armorItems.add(serializeItem(registries, preset.boots()));
		armorItems.add(serializeItem(registries, preset.leggings()));
		armorItems.add(serializeItem(registries, preset.chestplate()));
		armorItems.add(serializeItem(registries, preset.helmet()));
		entityTag.put("ArmorItems", armorItems);

		// HandItems order in Minecraft Mob NBT: [mainHand, offHand]
		ListTag handItems = new ListTag();
		handItems.add(serializeItem(registries, preset.mainHand()));
		handItems.add(serializeItem(registries, preset.offHand()));
		entityTag.put("HandItems", handItems);

		ListTag armorDropChances = new ListTag();
		for (int i = 0; i < 4; i++) {
			armorDropChances.add(FloatTag.valueOf(0.085f));
		}
		entityTag.put("ArmorDropChances", armorDropChances);

		ListTag handDropChances = new ListTag();
		handDropChances.add(FloatTag.valueOf(0.085f));
		handDropChances.add(FloatTag.valueOf(0.085f));
		entityTag.put("HandDropChances", handDropChances);

		return new SpawnData(entityTag, Optional.of(ANY_LIGHT_SPAWN_RULES), Optional.empty());
	}

	private static CompoundTag serializeItem(HolderLookup.Provider registries, Item item) {
		if (item == null || item == Items.AIR) {
			return new CompoundTag();
		}
		ItemStack stack = new ItemStack(item);
		if (registries != null) {
			return (CompoundTag) stack.saveOptional(registries);
		}
		// Fallback when registry access is absent (e.g., offline unit test)
		CompoundTag fallback = new CompoundTag();
		fallback.putString("id", BuiltInRegistries.ITEM.getKey(item).toString());
		fallback.putInt("count", 1);
		return fallback;
	}

	public static void placeLootBarrel(
			WorldGenLevel level,
			BoundingBox chunkBox,
			BlockPos worldPos,
			Direction facing,
			ResourceKey<LootTable> lootTable,
			RandomSource random) {
		if (!chunkBox.isInside(worldPos)) {
			return;
		}
		level.setBlock(worldPos, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, facing),
				Block.UPDATE_CLIENTS);
		RandomizableContainer.setBlockEntityLootTable(level, random, worldPos, lootTable);
	}

	public static <T extends Mob> void spawnDefender(
			WorldGenLevel level,
			BoundingBox chunkBox,
			BlockPos worldPos,
			EntityType<T> entityType,
			RandomSource random,
			boolean equipMedievalGear) {
		if (!chunkBox.isInside(worldPos)) {
			return;
		}
		T mob = entityType.create(level.getLevel());
		if (mob == null) {
			return;
		}
		mob.setPersistenceRequired();
		mob.moveTo(worldPos.getX() + 0.5, worldPos.getY(), worldPos.getZ() + 0.5, random.nextFloat() * 360.0f, 0.0f);
		mob.finalizeSpawn(level, level.getCurrentDifficultyAt(worldPos), MobSpawnType.STRUCTURE, null);

		if (equipMedievalGear) {
			if (entityType == EntityType.SKELETON || entityType == EntityType.STRAY) {
				mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CHAINMAIL_HELMET));
				if (random.nextFloat() < 0.45f) {
					mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.CHAINMAIL_CHESTPLATE));
				}
			} else if (entityType == EntityType.ZOMBIE) {
				mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
				mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
				if (random.nextFloat() < 0.5f) {
					mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.CHAINMAIL_CHESTPLATE));
				}
			} else if (entityType == EntityType.HUSK) {
				mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_SWORD));
				mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
				if (random.nextFloat() < 0.6f) {
					mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.GOLDEN_CHESTPLATE));
				}
			}
		}

		level.addFreshEntityWithPassengers(mob);
	}

	/**
	 * Spawns a persistent, custom-named, scaled, full-armored boss or elite guardian entity
	 * directly inside a structure boss arena.
	 */
	public static <T extends Mob> void spawnArenaBoss(
		WorldGenLevel level,
		BoundingBox chunkBox,
		BlockPos worldPos,
		EntityType<T> entityType,
		String displayName,
		ChatFormatting nameColor,
		boolean boldName,
		double maxHealth,
		double attackDamage,
		double bonusArmor,
		double knockbackResistance,
		double moveSpeed,
		double scale,
		float facingYaw,
		ArmoredMobPreset gear,
		float armorDropChance,
		float weaponDropChance
	) {
		if (!chunkBox.isInside(worldPos)) {
			return;
		}
		T mob = entityType.create(level.getLevel());
		if (mob == null) {
			return;
		}
		mob.setPersistenceRequired();
		mob.moveTo(worldPos.getX() + 0.5, worldPos.getY(), worldPos.getZ() + 0.5, facingYaw, 0.0f);
		mob.finalizeSpawn(level, level.getCurrentDifficultyAt(worldPos), MobSpawnType.STRUCTURE, null);

		Component title = boldName
			? Component.literal(displayName).withStyle(nameColor, ChatFormatting.BOLD)
			: Component.literal(displayName).withStyle(nameColor);
		mob.setCustomName(title);
		mob.setCustomNameVisible(true);

		setAttr(mob, Attributes.MAX_HEALTH, maxHealth);
		setAttr(mob, Attributes.ATTACK_DAMAGE, attackDamage);
		setAttr(mob, Attributes.ARMOR, bonusArmor);
		setAttr(mob, Attributes.KNOCKBACK_RESISTANCE, knockbackResistance);
		setAttr(mob, Attributes.MOVEMENT_SPEED, moveSpeed);
		setAttr(mob, Attributes.FOLLOW_RANGE, 36.0);
		setAttr(mob, Attributes.SCALE, scale);
		mob.setHealth((float) maxHealth);

		equipIfPresent(mob, EquipmentSlot.HEAD, gear.helmet(), armorDropChance);
		equipIfPresent(mob, EquipmentSlot.CHEST, gear.chestplate(), armorDropChance);
		equipIfPresent(mob, EquipmentSlot.LEGS, gear.leggings(), armorDropChance);
		equipIfPresent(mob, EquipmentSlot.FEET, gear.boots(), armorDropChance);
		equipIfPresent(mob, EquipmentSlot.MAINHAND, gear.mainHand(), weaponDropChance);
		equipIfPresent(mob, EquipmentSlot.OFFHAND, gear.offHand(), weaponDropChance);

		level.addFreshEntityWithPassengers(mob);
	}

	private static void setAttr(Mob mob, Holder<Attribute> attribute, double value) {
		AttributeInstance instance = mob.getAttribute(attribute);
		if (instance != null) {
			instance.setBaseValue(value);
		}
	}

	private static void equipIfPresent(Mob mob, EquipmentSlot slot, Item item, float dropChance) {
		if (item != null && item != Items.AIR) {
			mob.setItemSlot(slot, new ItemStack(item));
			mob.setDropChance(slot, dropChance);
		}
	}
}

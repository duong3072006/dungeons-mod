package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.registry.ModStructurePieces;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Reusable chunk-sliced placement piece for Sponge Schematic v2 (.schem) structures.
 *
 * Supports:
 * - Single-piece AND 2x2 Quadrant slicing (qx, qz in {0,1}; -1 for full single piece)
 * - Grounded placement with Beardifier alignment, organic column air clearing (preserves recessed rivers/canals),
 *   and themed downward foundation piers ("stone", "sandstone", "moss", "deepslate", "none")
 * - Floating sky placement (places only non-air blocks hovering above terrain, zero foundation/ground clearing)
 * - Ocean island placement (anchors waterline flush with seaLevel, seals submerged island skirt down to seabed)
 */
public class SchematicPiece extends StructurePiece {
	private static final int MAX_FOUNDATION_DEPTH = 48;
	private static final int WORLDGEN_SET_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	private static final Map<String, CompoundTag> ARMORED_SPAWNER_CACHE = new ConcurrentHashMap<>();

	private final String schematicPath;
	private final String lootTableId;
	private final int groundLocalY;
	private final String placementMode;
	private final float chestChance;
	private final String foundationStyle;
	private final int fullOriginX;
	private final int fullOriginZ;
	private final int placeY;

	public SchematicPiece(
		String schematicPath,
		String lootTableId,
		int groundLocalY,
		String placementMode,
		float chestChance,
		String foundationStyle,
		int fullOriginX,
		int placeY,
		int fullOriginZ,
		int fullWidth,
		int fullHeight,
		int fullLength,
		int qx,
		int qz
	) {
		super(
			ModStructurePieces.SCHEMATIC_PIECE,
			0,
			computeBoundingBox(fullOriginX, placeY, fullOriginZ, fullWidth, fullHeight, fullLength, groundLocalY, placementMode, qx, qz)
		);
		this.schematicPath = schematicPath;
		this.lootTableId = lootTableId;
		this.groundLocalY = groundLocalY;
		this.placementMode = placementMode;
		this.chestChance = chestChance;
		this.foundationStyle = foundationStyle;
		this.fullOriginX = fullOriginX;
		this.fullOriginZ = fullOriginZ;
		this.placeY = placeY;
		this.setOrientation(null);
	}

	private static BoundingBox computeBoundingBox(
		int fullOriginX,
		int placeY,
		int fullOriginZ,
		int fullWidth,
		int fullHeight,
		int fullLength,
		int groundLocalY,
		String placementMode,
		int qx,
		int qz
	) {
		int minX, maxX, minZ, maxZ;
		if (qx >= 0 && qz >= 0) {
			int halfW = fullWidth / 2;
			int halfL = fullLength / 2;
			minX = fullOriginX + (qx == 0 ? 0 : halfW);
			maxX = fullOriginX + (qx == 0 ? halfW - 1 : fullWidth - 1);
			minZ = fullOriginZ + (qz == 0 ? 0 : halfL);
			maxZ = fullOriginZ + (qz == 0 ? halfL - 1 : fullLength - 1);
		} else {
			minX = fullOriginX;
			maxX = fullOriginX + fullWidth - 1;
			minZ = fullOriginZ;
			maxZ = fullOriginZ + fullLength - 1;
		}

		int minY, maxY;
		if ("floating".equals(placementMode)) {
			minY = placeY;
			maxY = placeY + fullHeight - 1;
		} else if ("ocean".equals(placementMode) || "underground".equals(placementMode)) {
			minY = placeY - groundLocalY;
			maxY = placeY + (fullHeight - 1 - groundLocalY);
		} else {
			// Ground mode: minY = groundY + 1 so Minecraft Beardifier (beard_thin) levels edges flush with groundLocalY!
			minY = placeY + 1;
			maxY = placeY + (fullHeight - 1 - groundLocalY);
		}
		return new BoundingBox(minX, minY, minZ, maxX, Math.max(minY, maxY), maxZ);
	}

	public SchematicPiece(CompoundTag tag) {
		super(ModStructurePieces.SCHEMATIC_PIECE, tag);
		this.schematicPath = tag.getString("SchematicPath");
		this.lootTableId = tag.getString("LootTable");
		this.groundLocalY = tag.getInt("GroundLocalY");
		this.placementMode = tag.contains("PlacementMode") ? tag.getString("PlacementMode") : "ground";
		this.chestChance = tag.contains("ChestChance") ? tag.getFloat("ChestChance") : 0.65f;
		this.foundationStyle = tag.contains("FoundationStyle") ? tag.getString("FoundationStyle") : "stone";
		this.fullOriginX = tag.contains("FullOriginX") ? tag.getInt("FullOriginX") : this.boundingBox.minX();
		this.fullOriginZ = tag.contains("FullOriginZ") ? tag.getInt("FullOriginZ") : this.boundingBox.minZ();
		this.placeY = tag.contains("PlaceY") ? tag.getInt("PlaceY") : (this.boundingBox.minY() - 1);
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		tag.putString("SchematicPath", this.schematicPath);
		tag.putString("LootTable", this.lootTableId);
		tag.putInt("GroundLocalY", this.groundLocalY);
		tag.putString("PlacementMode", this.placementMode);
		tag.putFloat("ChestChance", this.chestChance);
		tag.putString("FoundationStyle", this.foundationStyle);
		tag.putInt("FullOriginX", this.fullOriginX);
		tag.putInt("FullOriginZ", this.fullOriginZ);
		tag.putInt("PlaceY", this.placeY);
	}

	@Override
	public void postProcess(
		WorldGenLevel level,
		StructureManager structureManager,
		ChunkGenerator generator,
		RandomSource random,
		BoundingBox chunkBox,
		ChunkPos chunkPos,
		BlockPos pivot
	) {
		if (this.schematicPath == null || this.schematicPath.isEmpty()) {
			return;
		}
		SpongeSchematic schematic = SpongeSchematic.load(this.schematicPath, false);

		boolean floating = "floating".equals(this.placementMode);
		boolean ocean = "ocean".equals(this.placementMode);
		boolean underground = "underground".equals(this.placementMode);
		int originY = floating ? this.placeY : (this.placeY - this.groundLocalY);

		int minX = Math.max(Math.max(this.boundingBox.minX(), this.fullOriginX), chunkBox.minX());
		int maxX = Math.min(Math.min(this.boundingBox.maxX(), this.fullOriginX + schematic.width() - 1), chunkBox.maxX());
		int minZ = Math.max(Math.max(this.boundingBox.minZ(), this.fullOriginZ), chunkBox.minZ());
		int maxZ = Math.min(Math.min(this.boundingBox.maxZ(), this.fullOriginZ + schematic.length() - 1), chunkBox.maxZ());
		if (minX > maxX || minZ > maxZ) {
			return;
		}

		int minWorldY = Math.max(originY, level.getMinBuildHeight() + 1);
		int maxWorldY = Math.min(originY + schematic.height() - 1, level.getMaxBuildHeight() - 1);
		if (minWorldY > maxWorldY) {
			return;
		}

		ResourceKey<LootTable> lootKey = null;
		if (this.lootTableId != null && !this.lootTableId.isEmpty()) {
			ResourceLocation loc = ResourceLocation.tryParse(this.lootTableId);
			if (loc != null) {
				lootKey = ResourceKey.create(Registries.LOOT_TABLE, loc);
			}
		}

		int spanX = maxX - minX + 1;
		int spanZ = maxZ - minZ + 1;
		boolean[] colActive = new boolean[spanX * spanZ];

		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		ChunkAccess chunk = level.getChunk(chunkPos.x, chunkPos.z);
		boolean directChunk = (minX >> 4) == chunkPos.x && (maxX >> 4) == chunkPos.x
			&& (minZ >> 4) == chunkPos.z && (maxZ >> 4) == chunkPos.z;
		int foundationLimitY = Math.max(level.getMinBuildHeight() + 1, originY - MAX_FOUNDATION_DEPTH);
		int chunkLocalMinY = schematic.height();
		int chunkLocalMaxY = -1;
		boolean doFoundation = !floating && !"none".equals(this.foundationStyle);

		// 1. Scan O(1) column envelopes & anchor foundation piers cleanly into terrain dips/seabed
		for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
			int localZ = worldZ - this.fullOriginZ;
			int rowIdx = (worldZ - minZ) * spanX;
			for (int worldX = minX; worldX <= maxX; worldX++) {
				int localX = worldX - this.fullOriginX;
				int colMin = schematic.getColMinY(localX, localZ);
				if (colMin < 0) {
					continue;
				}
				int colMax = schematic.getColMaxY(localX, localZ);
				if (colMin < chunkLocalMinY) chunkLocalMinY = colMin;
				if (colMax > chunkLocalMaxY) chunkLocalMaxY = colMax;
				colActive[rowIdx + (worldX - minX)] = true;

				if (doFoundation && colMin <= this.groundLocalY + 12) {
					int baseIdx = schematic.getRawPaletteIndex(localX, colMin, localZ);
					byte baseFlags = schematic.getPaletteFlags(baseIdx);
					BlockState baseState = schematic.getPaletteState(baseIdx);
					// Skip fluids & overhanging schematic tree leaves/plants so canopies never get stone pillars underneath
					if ((baseFlags & SpongeSchematic.FLAG_FLUID) != 0
						|| baseState.getBlock() instanceof LeavesBlock
						|| baseState.canBeReplaced()) {
						continue;
					}
					int startY = originY + colMin - 1;
					for (int y = startY; y >= foundationLimitY; y--) {
						cursor.set(worldX, y, worldZ);
						BlockState existing = directChunk ? chunk.getBlockState(cursor) : level.getBlockState(cursor);
						if (existing.isAir() || !existing.getFluidState().isEmpty() || existing.canBeReplaced()) {
							level.setBlock(cursor, pickFoundationBlock(random, startY - y, ocean), WORLDGEN_SET_FLAGS);
						} else {
							break;
						}
					}
				}
			}
		}

		if (chunkLocalMaxY < chunkLocalMinY) {
			return;
		}

		// 2. Place schematic blocks bottom-to-top within tight chunk Y bounds
		int placeMinWorldY = Math.max(minWorldY, originY + chunkLocalMinY);
		int placeMaxWorldY = Math.min(maxWorldY, originY + chunkLocalMaxY);
		BlockState airState = Blocks.AIR.defaultBlockState();
		boolean isCrimsonPrison = this.schematicPath.contains("crimson_pagoda_spire");
		List<int[]> prisonCellBeds = isCrimsonPrison ? new ArrayList<>() : null;

		for (int worldY = placeMinWorldY; worldY <= placeMaxWorldY; worldY++) {
			int localY = worldY - originY;
			for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
				int localZ = worldZ - this.fullOriginZ;
				int rowIdx = (worldZ - minZ) * spanX;
				for (int worldX = minX; worldX <= maxX; worldX++) {
					int localX = worldX - this.fullOriginX;
					if (!colActive[rowIdx + (worldX - minX)]) {
						continue;
					}
					int colMin = schematic.getColMinY(localX, localZ);
					int colMax = schematic.getColMaxY(localX, localZ);
					if (localY < colMin || localY > colMax) {
						continue;
					}

					int pIdx = schematic.getRawPaletteIndex(localX, localY, localZ);
					byte flags = schematic.getPaletteFlags(pIdx);
					cursor.set(worldX, worldY, worldZ);

					if ((flags & SpongeSchematic.FLAG_AIR) != 0) {
						// In ocean mode, NEVER carve ocean water at or below sea level (localY <= groundLocalY) to air!
						if (!floating && localY > colMin && (!ocean || localY > this.groundLocalY)) {
							BlockState existing = directChunk ? chunk.getBlockState(cursor) : level.getBlockState(cursor);
							if (!existing.isAir()) {
								level.setBlock(cursor, airState, WORLDGEN_SET_FLAGS);
							}
						}
						continue;
					}

					BlockState targetState = schematic.getPaletteState(pIdx);
					BlockState existing = directChunk ? chunk.getBlockState(cursor) : level.getBlockState(cursor);
					if (existing != targetState) {
						level.setBlock(cursor, targetState, WORLDGEN_SET_FLAGS);
					}

					if ((flags & SpongeSchematic.FLAG_SPAWNER) != 0) {
						if (level.getBlockEntity(cursor) instanceof SpawnerBlockEntity spawner) {
							configureArmoredSpawner(spawner, level, cursor, random);
							spawner.setChanged();
						}
					}

					if (isCrimsonPrison && (flags & SpongeSchematic.FLAG_BED_HEAD) != 0) {
						// Exclude East Guard Barracks & Upper Officers' Quarters beds on Tier 4 ((localY==121 || localY==127) && localX>58)
						if (localY >= 91 && !((localY == 121 || localY == 127) && localX > 58)) {
							prisonCellBeds.add(new int[]{ localX, localY, localZ });
						}
					}

					if (lootKey != null) {
						if ((flags & SpongeSchematic.FLAG_CHEST) != 0 && random.nextFloat() < this.chestChance) {
							RandomizableContainer.setBlockEntityLootTable(level, random, cursor.immutable(), lootKey);
						} else if ((flags & SpongeSchematic.FLAG_BARREL) != 0 && random.nextFloat() < this.chestChance * 0.65f) {
							RandomizableContainer.setBlockEntityLootTable(level, random, cursor.immutable(), lootKey);
						}
					}
				}
			}
		}

		// 2b. Full-sky terrain clearing in ground/ocean mode: remove ANY overlapping natural hills, cliffs,
		// overhanging trees, or waterfalls strictly above colMax all the way up to the actual chunk surface!
		if (!floating && !underground) {
			int worldCeiling = level.getMaxBuildHeight() - 1;
			for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
				int localZ = worldZ - this.fullOriginZ;
				int rowIdx = (worldZ - minZ) * spanX;
				for (int worldX = minX; worldX <= maxX; worldX++) {
					if (!colActive[rowIdx + (worldX - minX)]) {
						continue;
					}
					int localX = worldX - this.fullOriginX;
					int colMax = schematic.getColMaxY(localX, localZ);
					int clearStartY = originY + colMax + 1;
					if (ocean) {
						clearStartY = Math.max(clearStartY, originY + this.groundLocalY + 1);
					}
					int surfY = directChunk
						? Math.max(
							chunk.getHeight(Heightmap.Types.WORLD_SURFACE, worldX & 15, worldZ & 15),
							chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, worldX & 15, worldZ & 15)
						)
						: Math.max(
							level.getHeight(Heightmap.Types.WORLD_SURFACE, worldX, worldZ),
							level.getHeight(Heightmap.Types.MOTION_BLOCKING, worldX, worldZ)
						);
					int clearEndY = Math.min(worldCeiling, Math.max(surfY + 2, originY + this.groundLocalY + 14));
					if (clearStartY > clearEndY) {
						continue;
					}
					for (int y = clearStartY; y <= clearEndY; y++) {
						cursor.set(worldX, y, worldZ);
						BlockState existing = directChunk ? chunk.getBlockState(cursor) : level.getBlockState(cursor);
						if (!existing.isAir()) {
							level.setBlock(cursor, airState, WORLDGEN_SET_FLAGS);
						}
					}
				}
			}
		}

		// 3. Populate persistent Prisoners, Guards & Warden inside completed Crimson Pagoda Prison cells!
		if (isCrimsonPrison) {
			spawnPrisonInmatesAndStaff(level, schematic, random, originY, minX, maxX, minZ, maxZ, prisonCellBeds);
		}
	}

	private void spawnPrisonInmatesAndStaff(
		WorldGenLevel level,
		SpongeSchematic schematic,
		RandomSource random,
		int originY,
		int minX,
		int maxX,
		int minZ,
		int maxZ,
		List<int[]> cellBeds
	) {
		int[][] card = { {1, 0}, {-1, 0}, {0, 1}, {0, -1} };
		if (cellBeds != null) {
			for (int[] b : cellBeds) {
				if (random.nextFloat() >= 0.48f) {
					continue;
				}
				int lx = b[0], ly = b[1], lz = b[2];
				// Find clean open cell floor strictly adjacent to bed head inside the locked cell
				int sx = -1, sz = -1;
				for (int[] d : card) {
					int nx = lx + d[0], nz = lz + d[1];
					if (nx < 1 || nx >= schematic.width() - 1 || nz < 1 || nz >= schematic.length() - 1) continue;
					if (ly < 1 || ly >= schematic.height() - 2) continue;
					if (schematic.isAir(nx, ly, nz) && schematic.isAir(nx, ly + 1, nz) && !schematic.isAir(nx, ly - 1, nz)) {
						int wx = this.fullOriginX + nx;
						int wz = this.fullOriginZ + nz;
						if (wx >= minX && wx <= maxX && wz >= minZ && wz <= maxZ) {
							sx = wx;
							sz = wz;
							break;
						}
					}
				}
				if (sx < 0) continue;
				int sy = originY + ly;
				spawnPrisonerForTier(level, random, sx, sy, sz, ly);
			}
		}

		// Named Prison Warden in Tier 5 Warden's Office (local 26, 133, 48)
		trySpawnStaffAt(level, random, originY, minX, maxX, minZ, maxZ, 26, 133, 48, EntityType.EVOKER, "Prison Warden", false);
		// Prison Guards at Tier 1 Intake Desk (37, 91, 48), Tier 4 Lower Barracks (68, 121, 46), & Tier 4 NEW Upper Armory/Officers' Hall (66, 127, 45 & 71, 127, 50)
		trySpawnStaffAt(level, random, originY, minX, maxX, minZ, maxZ, 37, 91, 48, EntityType.VINDICATOR, "Prison Guard", false);
		trySpawnStaffAt(level, random, originY, minX, maxX, minZ, maxZ, 68, 121, 46, EntityType.PILLAGER, "Prison Guard", false);
		trySpawnStaffAt(level, random, originY, minX, maxX, minZ, maxZ, 66, 127, 45, EntityType.VINDICATOR, "Guard Captain", false);
		trySpawnStaffAt(level, random, originY, minX, maxX, minZ, maxZ, 71, 127, 50, EntityType.PILLAGER, "Prison Guard", false);
	}

	private void spawnPrisonerForTier(WorldGenLevel level, RandomSource random, int wx, int wy, int wz, int localY) {
		try {
			float roll = random.nextFloat();
			if (localY < 100) {
				// Tier 1 General Population: mostly friendly Nitwit Prisoner Villagers + occasional unarmed Outlaw/Zombie Villager
				if (roll < 0.60f) {
					spawnVillagerPrisoner(level, random, wx, wy, wz, "Prisoner");
				} else if (roll < 0.85f) {
					spawnHostilePrisoner(level, random, wx, wy, wz, EntityType.PILLAGER, "Outlaw Inmate", true);
				} else {
					spawnHostilePrisoner(level, random, wx, wy, wz, EntityType.ZOMBIE_VILLAGER, "Forgotten Prisoner", true);
				}
			} else if (localY < 120) {
				// Tier 2 & Tier 3 High-Security Cellblocks: mix of captives, bandits, convicts & forgotten skeletons
				if (roll < 0.35f) {
					spawnVillagerPrisoner(level, random, wx, wy, wz, "Prisoner");
				} else if (roll < 0.65f) {
					spawnHostilePrisoner(level, random, wx, wy, wz, EntityType.PILLAGER, "Outlaw Inmate", true);
				} else if (roll < 0.85f) {
					spawnHostilePrisoner(level, random, wx, wy, wz, EntityType.VINDICATOR, "Dangerous Convict", true);
				} else {
					spawnHostilePrisoner(level, random, wx, wy, wz, EntityType.SKELETON, "Forgotten Prisoner", true);
				}
			} else {
				// Tier 4 Elite Cells & Tier 6 Sky Isolation: dangerous high-security captives & noble prisoners
				if (roll < 0.40f) {
					spawnHostilePrisoner(level, random, wx, wy, wz, EntityType.VINDICATOR, "High-Security Captive", false);
				} else if (roll < 0.70f) {
					spawnHostilePrisoner(level, random, wx, wy, wz, EntityType.WITCH, "Cursed Prisoner", false);
				} else {
					spawnVillagerPrisoner(level, random, wx, wy, wz, "Noble Captive");
				}
			}
		} catch (Exception ignored) {
		}
	}

	private void spawnVillagerPrisoner(WorldGenLevel level, RandomSource random, int wx, int wy, int wz, String name) {
		Villager v = EntityType.VILLAGER.create(level.getLevel());
		if (v == null) return;
		v.setPersistenceRequired();
		v.moveTo(wx + 0.5, wy, wz + 0.5, random.nextFloat() * 360.0f, 0.0f);
		v.finalizeSpawn(level, level.getCurrentDifficultyAt(v.blockPosition()), MobSpawnType.STRUCTURE, null);
		v.setVillagerData(v.getVillagerData().setProfession(VillagerProfession.NITWIT));
		v.setCustomName(Component.literal(name));
		level.addFreshEntityWithPassengers(v);
	}

	private void spawnHostilePrisoner(WorldGenLevel level, RandomSource random, int wx, int wy, int wz, EntityType<? extends Mob> type, String name, boolean disarm) {
		Mob mob = type.create(level.getLevel());
		if (mob == null) return;
		mob.setPersistenceRequired();
		mob.moveTo(wx + 0.5, wy, wz + 0.5, random.nextFloat() * 360.0f, 0.0f);
		mob.finalizeSpawn(level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.STRUCTURE, null);
		if (disarm) {
			// Disarmed captive convicts (fighting bare-handed or with makeshift shiv until freed!)
			mob.setItemSlot(EquipmentSlot.MAINHAND, random.nextFloat() < 0.35f ? new ItemStack(Items.WOODEN_SWORD) : ItemStack.EMPTY);
			mob.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
		}
		mob.setCustomName(Component.literal(name));
		level.addFreshEntityWithPassengers(mob);
	}

	private void trySpawnStaffAt(
		WorldGenLevel level,
		RandomSource random,
		int originY,
		int minX,
		int maxX,
		int minZ,
		int maxZ,
		int lx,
		int ly,
		int lz,
		EntityType<? extends Mob> type,
		String name,
		boolean disarm
	) {
		int wx = this.fullOriginX + lx;
		int wz = this.fullOriginZ + lz;
		if (wx < minX || wx > maxX || wz < minZ || wz > maxZ) return;
		try {
			spawnHostilePrisoner(level, random, wx, originY + ly, wz, type, name, disarm);
		} catch (Exception ignored) {
		}
	}

	private void configureArmoredSpawner(SpawnerBlockEntity spawner, WorldGenLevel level, BlockPos pos, RandomSource random) {
		EntityType<?> type = pickSpawnerMob(random);
		ResourceLocation mobId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type);
		boolean elite = this.schematicPath != null && (this.schematicPath.contains("crimson_dungeon_castle") || this.schematicPath.contains("oni_horned_palace"));
		String tier = elite ? (random.nextFloat() < 0.45f ? "diamond" : "iron") : (random.nextBoolean() ? "iron" : "chainmail");
		String cacheKey = mobId + "|" + tier + "|" + elite;
		CompoundTag spawnerTag = ARMORED_SPAWNER_CACHE.computeIfAbsent(cacheKey, k -> buildArmoredSpawnerNbt(type, mobId, tier, elite)).copy();
		spawner.getSpawner().load(level.getLevel(), pos, spawnerTag);
	}

	private static CompoundTag buildArmoredSpawnerNbt(EntityType<?> type, ResourceLocation mobId, String tier, boolean elite) {
		boolean archer = (type == EntityType.SKELETON || type == EntityType.BOGGED || type == EntityType.STRAY);

		CompoundTag ent = new CompoundTag();
		ent.putString("id", mobId.toString());

		ListTag armor = new ListTag();
		armor.add(makeItemTag("minecraft:" + tier + "_boots", elite ? 2 : 1, "minecraft:protection"));
		armor.add(makeItemTag("minecraft:" + tier + "_leggings", elite ? 2 : 1, "minecraft:protection"));
		armor.add(makeItemTag("minecraft:" + tier + "_chestplate", elite ? 2 : 1, "minecraft:protection"));
		armor.add(makeItemTag("minecraft:" + tier + "_helmet", elite ? 2 : 1, "minecraft:protection"));
		ent.put("ArmorItems", armor);

		ListTag hands = new ListTag();
		if (archer) {
			hands.add(makeItemTag("minecraft:bow", elite ? 2 : 1, "minecraft:power"));
			hands.add(new CompoundTag());
		} else {
			String weapon = (type == EntityType.VINDICATOR) ? "minecraft:iron_axe"
				: (type == EntityType.PILLAGER ? "minecraft:crossbow"
				: ("minecraft:" + (tier.equals("chainmail") ? "iron" : tier) + "_sword"));
			hands.add(makeItemTag(weapon, elite ? 2 : 1, type == EntityType.PILLAGER ? "minecraft:quick_charge" : "minecraft:sharpness"));
			hands.add(type == EntityType.PILLAGER ? new CompoundTag() : makeItemTag("minecraft:shield", 0, null));
		}
		ent.put("HandItems", hands);

		ListTag armorDrops = new ListTag();
		for (int i = 0; i < 4; i++) armorDrops.add(FloatTag.valueOf(0.085f));
		ent.put("ArmorDropChances", armorDrops);
		ListTag handDrops = new ListTag();
		handDrops.add(FloatTag.valueOf(0.085f));
		handDrops.add(FloatTag.valueOf(0.085f));
		ent.put("HandDropChances", handDrops);

		CompoundTag spawnData = new CompoundTag();
		spawnData.put("entity", ent);
		CompoundTag rules = new CompoundTag();
		CompoundTag light = new CompoundTag();
		light.putInt("min_inclusive", 0);
		light.putInt("max_inclusive", 15);
		rules.put("block_light_limit", light);
		rules.put("sky_light_limit", light.copy());
		spawnData.put("custom_spawn_rules", rules);

		ListTag potentials = new ListTag();
		CompoundTag potEntry = new CompoundTag();
		potEntry.putInt("weight", 1);
		potEntry.put("data", spawnData.copy());
		potentials.add(potEntry);

		CompoundTag spawnerTag = new CompoundTag();
		spawnerTag.putShort("Delay", (short) 20);
		spawnerTag.putShort("MinSpawnDelay", (short) 200);
		spawnerTag.putShort("MaxSpawnDelay", (short) 600);
		spawnerTag.putShort("SpawnCount", (short) 3);
		spawnerTag.putShort("MaxNearbyEntities", (short) 6);
		spawnerTag.putShort("RequiredPlayerRange", (short) 18);
		spawnerTag.putShort("SpawnRange", (short) 4);
		spawnerTag.put("SpawnData", spawnData);
		spawnerTag.put("SpawnPotentials", potentials);
		return spawnerTag;
	}

	private static CompoundTag makeItemTag(String itemId, int enchLevel, String enchId) {
		CompoundTag item = new CompoundTag();
		item.putString("id", itemId);
		item.putInt("count", 1);
		if (enchLevel > 0 && enchId != null) {
			CompoundTag levels = new CompoundTag();
			levels.putInt(enchId, enchLevel);
			CompoundTag ench = new CompoundTag();
			ench.put("levels", levels);
			CompoundTag comps = new CompoundTag();
			comps.put("minecraft:enchantments", ench);
			item.put("components", comps);
		}
		return item;
	}

	private EntityType<?> pickSpawnerMob(RandomSource random) {
		if (this.schematicPath != null) {
			if (this.schematicPath.contains("sewer_run")) {
				return switch (random.nextInt(4)) {
					case 0 -> EntityType.DROWNED;
					case 1 -> EntityType.BOGGED;
					case 2 -> EntityType.SKELETON;
					default -> EntityType.ZOMBIE;
				};
			}
			if (this.schematicPath.contains("crimson_dungeon_castle")) {
				return switch (random.nextInt(4)) {
					case 0 -> EntityType.WITHER_SKELETON;
					case 1 -> EntityType.SKELETON;
					case 2 -> EntityType.ZOMBIE;
					default -> EntityType.BOGGED;
				};
			}
			if (this.schematicPath.contains("crystal_grotto_cavern")) {
				return switch (random.nextInt(3)) {
					case 0 -> EntityType.STRAY;
					case 1 -> EntityType.SKELETON;
					default -> EntityType.ZOMBIE;
				};
			}
			if (this.schematicPath.contains("oni_horned_palace")) {
				return switch (random.nextInt(3)) {
					case 0 -> EntityType.WITHER_SKELETON;
					case 1 -> EntityType.SKELETON;
					default -> EntityType.ZOMBIE;
				};
			}
			if (this.schematicPath.contains("stone_labyrinth")) {
				return switch (random.nextInt(4)) {
					case 0 -> EntityType.BOGGED;
					case 1 -> EntityType.SKELETON;
					case 2 -> EntityType.HUSK;
					default -> EntityType.ZOMBIE;
				};
			}
			if (this.schematicPath.contains("ancient_hollow_tree")) {
				return switch (random.nextInt(3)) {
					case 0 -> EntityType.SKELETON;
					case 1 -> EntityType.BOGGED;
					default -> EntityType.ZOMBIE;
				};
			}
			if (this.schematicPath.contains("hanging_gardens")) {
				return switch (random.nextInt(4)) {
					case 0 -> EntityType.HUSK;
					case 1 -> EntityType.BOGGED;
					case 2 -> EntityType.SKELETON;
					default -> EntityType.ZOMBIE;
				};
			}
		}
		return switch (random.nextInt(4)) {
			case 0 -> EntityType.SKELETON;
			case 1 -> EntityType.ZOMBIE;
			case 2 -> EntityType.BOGGED;
			default -> EntityType.HUSK;
		};
	}

	private BlockState pickFoundationBlock(RandomSource random, int depth, boolean ocean) {
		if (ocean && "stone".equals(this.foundationStyle)) {
			return depth <= 3
				? (random.nextInt(3) == 0 ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.ANDESITE.defaultBlockState())
				: Blocks.STONE.defaultBlockState();
		}
		return switch (this.foundationStyle) {
			case "sandstone" -> depth <= 4 ? Blocks.SANDSTONE.defaultBlockState() : Blocks.STONE.defaultBlockState();
			case "deepslate" -> depth <= 3 ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.STONE.defaultBlockState();
			case "moss" -> depth <= 2
				? (random.nextFloat() < 0.5f ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : Blocks.DIRT.defaultBlockState())
				: MedievalBlocks.weatheredStone(random);
			default -> depth <= 2 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState();
		};
	}
}


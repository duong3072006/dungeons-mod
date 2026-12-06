package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.registry.ModLootTables;
import com.chroniclekeeps.registry.ModStructurePieces;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.MedievalBlocks.ArmoredMobPreset;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.List;

/**
 * Chunk-sliced snowy-biome placement piece for the monumental 152x213x141 Glacial Crown Citadel (ice_castle.schem).
 *
 * - Seats its luminous crystalline Y=0 floor flush at worldY = groundY (BoundingBox.minY = groundY + 1 so
 *   Minecraft's Beardifier smoothly blends surrounding snow plains flush with the oval base).
 * - Anchors frost-stone & packed-ice foundation piers downward (up to 32 blocks) ONLY inside the organic oval
 *   footprint so surrounding snow hills & spruce trees outside the oval remain completely untouched.
 * - Opens grand arched crystal portals at the top of both North (Z=45..46) and South (Z=94..95) entrance terraces
 *   (Y=9), connects them via twin sweeping 9-step Quartz/Blue-Ice interior staircases down to the soaring 179-block
 *   hollow central nave (Y=0), and furnishes the interior with a Frost Starburst Promenade, 8 crystal-and-quartz
 *   columns, East Glacial Throne Dais, West Arcane Study, 8 Glacial Vault Chests, and 6 armored Frost Spawners.
 */
public class IceCastlePiece extends StructurePiece {
	public static final String SCHEMATIC_PATH = "/data/chroniclekeeps/schematics/ice_castle.schem";
	private static final int MAX_FOUNDATION_DEPTH = 32;

	private static final int HALL_CX = 76;
	private static final int HALL_CZ = 70;

	private record ChestSite(int localX, int localY, int localZ, Direction facing) {
	}

	private record SpawnerSite(int localX, int localY, int localZ, List<ArmoredMobPreset> presets, int spawnCount, int maxNearby, int playerRange) {
	}

	private static final List<ArmoredMobPreset> FROST_VANGUARD_POOL = List.of(
		new ArmoredMobPreset(
			EntityType.STRAY, 3,
			Items.IRON_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.IRON_BOOTS,
			Items.BOW, Items.AIR
		),
		new ArmoredMobPreset(
			EntityType.ZOMBIE, 2,
			Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS,
			Items.IRON_SWORD, Items.SHIELD
		)
	);

	private static final List<ArmoredMobPreset> GLACIAL_GUARD_POOL = List.of(
		new ArmoredMobPreset(
			EntityType.STRAY, 3,
			Items.DIAMOND_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS,
			Items.BOW, Items.AIR
		),
		new ArmoredMobPreset(
			EntityType.ZOMBIE, 3,
			Items.DIAMOND_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.DIAMOND_BOOTS,
			Items.DIAMOND_SWORD, Items.SHIELD
		)
	);

	private static final List<ChestSite> CHEST_SITES = List.of(
		// Twin Royal Glacial Vault Chests flanking the East Frost Throne Dais
		new ChestSite(97, 2, 66, Direction.WEST),
		new ChestSite(97, 2, 74, Direction.WEST),
		// Twin West Arcane Library Vault Chests
		new ChestSite(53, 1, 66, Direction.EAST),
		new ChestSite(53, 1, 74, Direction.EAST),
		// Four Corner Crystal Treasury Alcoves around the Grand Nave
		new ChestSite(60, 1, 56, Direction.SOUTH),
		new ChestSite(92, 1, 56, Direction.SOUTH),
		new ChestSite(60, 1, 84, Direction.NORTH),
		new ChestSite(92, 1, 84, Direction.NORTH)
	);

	private static final List<SpawnerSite> SPAWNER_SITES = List.of(
		// North & South Entrance Landing Guardians
		new SpawnerSite(76, 1, 58, FROST_VANGUARD_POOL, 3, 6, 18),
		new SpawnerSite(76, 1, 82, FROST_VANGUARD_POOL, 3, 6, 18),
		// West & East Promenade Flanks
		new SpawnerSite(60, 1, 70, FROST_VANGUARD_POOL, 3, 6, 18),
		new SpawnerSite(90, 1, 70, GLACIAL_GUARD_POOL, 3, 6, 20),
		// Twin Throne Approach Crystal Wardens
		new SpawnerSite(84, 1, 62, GLACIAL_GUARD_POOL, 3, 6, 20),
		new SpawnerSite(84, 1, 78, GLACIAL_GUARD_POOL, 3, 6, 20)
	);

	public IceCastlePiece(int originX, int groundY, int originZ, int width, int height, int length) {
		super(
			ModStructurePieces.ICE_CASTLE,
			0,
			new BoundingBox(
				originX,
				groundY + 1,
				originZ,
				originX + width - 1,
				groundY + height - 1,
				originZ + length - 1
			)
		);
		this.setOrientation(null);
	}

	public IceCastlePiece(CompoundTag tag) {
		super(ModStructurePieces.ICE_CASTLE, tag);
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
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
		SpongeSchematic schematic = SpongeSchematic.load(SCHEMATIC_PATH, false);

		int originX = this.boundingBox.minX();
		int originY = this.boundingBox.minY() - 1;
		int originZ = this.boundingBox.minZ();

		int minX = Math.max(originX, chunkBox.minX());
		int maxX = Math.min(originX + schematic.width() - 1, chunkBox.maxX());
		int minZ = Math.max(originZ, chunkBox.minZ());
		int maxZ = Math.min(originZ + schematic.length() - 1, chunkBox.maxZ());
		if (minX > maxX || minZ > maxZ) {
			return;
		}

		int schemH = schematic.height();
		int minWorldY = Math.max(originY, level.getMinBuildHeight());
		int maxWorldY = Math.min(originY + schemH - 1, level.getMaxBuildHeight() - 1);
		if (minWorldY > maxWorldY) {
			return;
		}

		int spanX = maxX - minX + 1;
		int spanZ = maxZ - minZ + 1;
		boolean[] columnInFootprint = new boolean[spanX * spanZ];

		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		BlockState packedIce = Blocks.PACKED_ICE.defaultBlockState();
		BlockState snowBlock = Blocks.SNOW_BLOCK.defaultBlockState();
		BlockState stoneState = Blocks.STONE.defaultBlockState();
		BlockState deepslateState = Blocks.DEEPSLATE.defaultBlockState();
		int floorLimitY = Math.max(level.getMinBuildHeight() + 1, originY - MAX_FOUNDATION_DEPTH);
		int chunkLocalMaxY = -1;

		// 1. Identify columns inside the castle's organic oval footprint & anchor frosted foundation piers downward
		for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
			int localZ = worldZ - originZ;
			int rowIdx = (worldZ - minZ) * spanX;
			for (int worldX = minX; worldX <= maxX; worldX++) {
				int localX = worldX - originX;
				int colMin = schematic.getColMinY(localX, localZ);
				if (colMin < 0) {
					continue;
				}
				int colMax = schematic.getColMaxY(localX, localZ);
				if (colMax > chunkLocalMaxY) {
					chunkLocalMaxY = colMax;
				}
				columnInFootprint[rowIdx + (worldX - minX)] = true;

				if (colMin <= 4) {
					int startY = originY + colMin - 1;
					for (int y = startY; y >= floorLimitY; y--) {
						cursor.set(worldX, y, worldZ);
						BlockState existing = level.getBlockState(cursor);
						if (existing.isAir() || !existing.getFluidState().isEmpty() || existing.canBeReplaced()) {
							int depth = startY - y;
							BlockState fill;
							if (depth == 0) {
								fill = random.nextFloat() < 0.55f ? packedIce : snowBlock;
							} else if (depth <= 4) {
								fill = random.nextFloat() < 0.35f ? packedIce : stoneState;
							} else {
								fill = random.nextFloat() < 0.40f ? deepslateState : stoneState;
							}
							level.setBlock(cursor, fill, Block.UPDATE_CLIENTS);
						} else {
							break;
						}
					}
				}
			}
		}

		if (chunkLocalMaxY < 0) {
			return;
		}

		// 2. Place schematic blocks bottom-to-top within this chunk's tight Y envelope (organic oval air-clearing only)
		int clearCapY = Math.max(chunkLocalMaxY, 24);
		int placeMaxWorldY = Math.min(maxWorldY, originY + clearCapY);
		BlockState airState = Blocks.AIR.defaultBlockState();
		for (int worldY = minWorldY; worldY <= placeMaxWorldY; worldY++) {
			int localY = worldY - originY;
			for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
				int localZ = worldZ - originZ;
				int rowIdx = (worldZ - minZ) * spanX;
				for (int worldX = minX; worldX <= maxX; worldX++) {
					int localX = worldX - originX;
					if (!columnInFootprint[rowIdx + (worldX - minX)]) {
						continue;
					}
					int colMax = schematic.getColMaxY(localX, localZ);
					if (localY > colMax && localY > 24) {
						continue;
					}

					int pIdx = schematic.getRawPaletteIndex(localX, localY, localZ);
					byte flags = schematic.getPaletteFlags(pIdx);
					cursor.set(worldX, worldY, worldZ);

					if ((flags & SpongeSchematic.FLAG_AIR) != 0) {
						if (localY > 0 && !level.getBlockState(cursor).isAir()) {
							level.setBlock(cursor, airState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
						}
						continue;
					}

					BlockState targetState = schematic.getPaletteState(pIdx);
					if (level.getBlockState(cursor) != targetState) {
						level.setBlock(cursor, targetState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
					}
				}
			}
		}

		// 3. Open North & South Grand Crystal Portals (Y=9..17) + furnish the soaring hollow Glacial Sanctuary inside!
		buildNorthSouthPortalsAndStairs(level, chunkBox, cursor, originX, originY, originZ);
		buildFrozenSanctuaryInterior(level, chunkBox, random, cursor, originX, originY, originZ);
	}

	/**
	 * Opens walkable grand arched portals through the 2-block entrance walls at the top of the North (Z=45..46)
	 * and South (Z=94..95) portico terraces (Y=9) and builds sweeping 9-step Quartz & Blue-Ice grand staircases
	 * descending smoothly down to the luminous Y=0 central crystal hall floor.
	 */
	private void buildNorthSouthPortalsAndStairs(
		WorldGenLevel level,
		BoundingBox chunkBox,
		BlockPos.MutableBlockPos cursor,
		int ox,
		int oy,
		int oz
	) {
		if (chunkBox.maxX() < ox + HALL_CX - 10 || chunkBox.minX() > ox + HALL_CX + 10
			|| chunkBox.maxZ() < oz + 42 || chunkBox.minZ() > oz + 98) {
			return;
		}

		BlockState air = Blocks.AIR.defaultBlockState();
		BlockState blueIce = Blocks.BLUE_ICE.defaultBlockState();
		BlockState packedIce = Blocks.PACKED_ICE.defaultBlockState();
		BlockState quartz = Blocks.QUARTZ_BLOCK.defaultBlockState();
		BlockState chiseledQuartz = Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState();
		BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
		BlockState soulLanternStand = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false);
		BlockState soulLanternHang = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);

		for (boolean northSide : new boolean[] { true, false }) {
			int wallZ0 = northSide ? 44 : 94;
			int wallZ1 = northSide ? 46 : 96;
			int dirIn = northSide ? 1 : -1;
			int stairTopZ = northSide ? 47 : 93;
			Direction stepFacing = northSide ? Direction.NORTH : Direction.SOUTH;

			// 3A. Carve Gothic Ice Archway through the portal wall (X=72..80, Y=10..17)
			for (int lz = wallZ0; lz <= wallZ1; lz++) {
				for (int dx = -4; dx <= 4; dx++) {
					int lx = HALL_CX + dx;
					int archTop = 17 - (Math.abs(dx) * Math.abs(dx)) / 4;
					for (int ly = 10; ly <= archTop; ly++) {
						boolean frame = (Math.abs(dx) == 4) || (ly == archTop);
						if (frame) {
							BlockState f = (ly == 13 || (dx == 0 && ly == archTop)) ? seaLantern
								: (Math.abs(dx) == 4 ? packedIce : blueIce);
							setLocal(level, chunkBox, cursor, ox, oy, oz, lx, ly, lz, f);
						} else {
							setLocal(level, chunkBox, cursor, ox, oy, oz, lx, ly, lz, air);
						}
					}
				}
				// Ensure solid glowing threshold at Y=9
				for (int dx = -4; dx <= 4; dx++) {
					setLocal(level, chunkBox, cursor, ox, oy, oz, HALL_CX + dx, 9, lz,
						Math.abs(dx) == 4 ? blueIce : (dx == 0 ? seaLantern : quartz));
				}
			}
			// Hanging frost lantern in the portal arch keystone
			setLocal(level, chunkBox, cursor, ox, oy, oz, HALL_CX, 16, northSide ? 45 : 95, soulLanternHang);

			// 3B. Sweeping 9-step Grand Crystal Staircase descending from Y=9 (stairTopZ) down to Y=1 (stairTopZ + 8*dirIn)
			for (int step = 0; step < 9; step++) {
				int lz = stairTopZ + step * dirIn;
				int stepY = 9 - step; // step 0 -> y=9 landing, step 1 -> y=8 ... step 8 -> y=1!
				// Clear headroom above the steps
				for (int dx = -4; dx <= 4; dx++) {
					for (int ly = stepY + 1; ly <= Math.min(18, stepY + 8); ly++) {
						setLocal(level, chunkBox, cursor, ox, oy, oz, HALL_CX + dx, ly, lz, air);
					}
				}
				// Solid vaulted under-support & marble stair treads
				for (int dx = -4; dx <= 4; dx++) {
					int lx = HALL_CX + dx;
					if (Math.abs(dx) == 4) {
						// Blue-ice & chiseled-quartz balustrades with glowing soul-lantern posts
						for (int ly = 1; ly <= stepY; ly++) {
							setLocal(level, chunkBox, cursor, ox, oy, oz, lx, ly, lz,
								(ly == stepY) ? blueIce : packedIce);
						}
						if (step == 0 || step == 4 || step == 8) {
							setLocal(level, chunkBox, cursor, ox, oy, oz, lx, stepY + 1, lz, chiseledQuartz);
							setLocal(level, chunkBox, cursor, ox, oy, oz, lx, stepY + 2, lz, soulLanternStand);
						}
					} else {
						for (int ly = 1; ly < stepY; ly++) {
							setLocal(level, chunkBox, cursor, ox, oy, oz, lx, ly, lz,
								(ly == stepY - 1) ? quartz : packedIce);
						}
						BlockState tread = (step == 0)
							? (dx == 0 ? seaLantern : quartz)
							: Blocks.QUARTZ_STAIRS.defaultBlockState()
								.setValue(StairBlock.FACING, stepFacing)
								.setValue(StairBlock.HALF, Half.BOTTOM);
						setLocal(level, chunkBox, cursor, ox, oy, oz, lx, stepY, lz, tread);
					}
				}
			}
		}
	}

	/**
	 * Furnishes the soaring hollow Grand Ice Nave (X=48..104, Z=54..86, Y=0..32) with a Starburst Ice Mosaic,
	 * 8 crystal colonnade pillars, East Glacial Throne Dais, West Arcane Library, 8 Glacial Vault Chests,
	 * and 6 armored Frost Guardian Spawners.
	 */
	private void buildFrozenSanctuaryInterior(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		BlockPos.MutableBlockPos cursor,
		int ox,
		int oy,
		int oz
	) {
		if (chunkBox.maxX() < ox + 46 || chunkBox.minX() > ox + 106
			|| chunkBox.maxZ() < oz + 52 || chunkBox.minZ() > oz + 88) {
			return;
		}

		BlockState packedIce = Blocks.PACKED_ICE.defaultBlockState();
		BlockState blueIce = Blocks.BLUE_ICE.defaultBlockState();
		BlockState quartz = Blocks.QUARTZ_BLOCK.defaultBlockState();
		BlockState chiseledQuartz = Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState();
		BlockState quartzPillar = Blocks.QUARTZ_PILLAR.defaultBlockState();
		BlockState prismarineBricks = Blocks.PRISMARINE_BRICKS.defaultBlockState();
		BlockState darkPrismarine = Blocks.DARK_PRISMARINE.defaultBlockState();
		BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
		BlockState soulLanternStand = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false);
		BlockState soulLanternHang = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
		BlockState amethystUp = Blocks.AMETHYST_CLUSTER.defaultBlockState().setValue(AmethystClusterBlock.FACING, Direction.UP);

		// 4A. Grand Ice-Crystal Starburst Mosaic Floor at Y=0 across central nave (X=52..100, Z=56..84)
		int minLx = Math.max(52, chunkBox.minX() - ox);
		int maxLx = Math.min(100, chunkBox.maxX() - ox);
		int minLz = Math.max(56, chunkBox.minZ() - oz);
		int maxLz = Math.min(84, chunkBox.maxZ() - oz);
		for (int lz = minLz; lz <= maxLz; lz++) {
			int dz = lz - HALL_CZ;
			for (int lx = minLx; lx <= maxLx; lx++) {
				int dx = lx - HALL_CX;
				double dist = Math.hypot(dx, dz);
				BlockState tile;
				if (dist <= 1.5) {
					tile = seaLantern;
				} else if (dist <= 3.6) {
					tile = blueIce;
				} else if (Math.abs(dist - 8.5) < 0.75 || Math.abs(dist - 14.0) < 0.75) {
					tile = ((dx + dz) & 1) == 0 ? seaLantern : blueIce;
				} else if (Math.abs(dx) <= 2 || Math.abs(dz) <= 2) {
					if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
						tile = ((dx + dz) % 4 == 0) ? seaLantern : blueIce;
					} else {
						tile = ((dx + dz) & 1) == 0 ? packedIce : quartz;
					}
				} else if (Math.abs(dx) == Math.abs(dz) && dist < 16.0) {
					tile = prismarineBricks;
				} else {
					tile = ((dx + dz) & 1) == 0 ? quartz : packedIce;
				}
				setLocal(level, chunkBox, cursor, ox, oy, oz, lx, 0, lz, tile);
			}
		}

		// 4B. 8 Towering Fluted Frost-Quartz & Blue-Ice Pillars (height 18 blocks) with Soul-Lantern sconces & Light-Blue Banners
		int[][] pillars = {
			{ 64, 60 }, { 88, 60 }, { 64, 80 }, { 88, 80 },
			{ 68, 56 }, { 84, 56 }, { 68, 84 }, { 84, 84 }
		};
		for (int[] p : pillars) {
			int px = p[0];
			int pz = p[1];
			Direction towardCenter = (pz < HALL_CZ) ? Direction.SOUTH : Direction.NORTH;
			setLocal(level, chunkBox, cursor, ox, oy, oz, px, 1, pz, darkPrismarine);
			setLocal(level, chunkBox, cursor, ox, oy, oz, px, 2, pz, chiseledQuartz);
			for (int ly = 3; ly <= 16; ly++) {
				BlockState st = (ly == 6 || ly == 11 || ly == 16) ? seaLantern
					: ((ly == 7 || ly == 12) ? blueIce : quartzPillar);
				setLocal(level, chunkBox, cursor, ox, oy, oz, px, ly, pz, st);
			}
			setLocal(level, chunkBox, cursor, ox, oy, oz, px, 17, pz, chiseledQuartz);
			setLocal(level, chunkBox, cursor, ox, oy, oz, px, 18, pz, amethystUp);

			int bz = pz + towardCenter.getStepZ();
			setLocal(level, chunkBox, cursor, ox, oy, oz, px, 4, bz,
				Blocks.LIGHT_BLUE_WALL_BANNER.defaultBlockState().setValue(WallBannerBlock.FACING, towardCenter));
			setLocal(level, chunkBox, cursor, ox, oy, oz, px, 8, bz, Blocks.PRISMARINE_WALL.defaultBlockState());
			setLocal(level, chunkBox, cursor, ox, oy, oz, px, 7, bz, soulLanternHang);
		}

		// 4C. East Glacial Sovereign Throne Dais (X=95..102, Z=65..75, facing West)
		for (int lz = 65; lz <= 75; lz++) {
			setLocal(level, chunkBox, cursor, ox, oy, oz, 95, 1, lz,
				Blocks.QUARTZ_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST).setValue(StairBlock.HALF, Half.BOTTOM));
			for (int lx = 96; lx <= 101; lx++) {
				BlockState p = (lx == 96 || lz == 65 || lz == 75) ? blueIce : quartz;
				setLocal(level, chunkBox, cursor, ox, oy, oz, lx, 1, lz, p);
			}
		}
		for (int lz = 67; lz <= 73; lz++) {
			setLocal(level, chunkBox, cursor, ox, oy, oz, 97, 2, lz,
				Blocks.QUARTZ_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST).setValue(StairBlock.HALF, Half.BOTTOM));
			for (int lx = 98; lx <= 101; lx++) {
				setLocal(level, chunkBox, cursor, ox, oy, oz, lx, 2, lz,
					(lx == 99 && lz == HALL_CZ) ? seaLantern : packedIce);
			}
		}
		// Throne seat & towering jagged Blue-Ice Crown Backrest (X=100..101, Z=68..72)
		setLocal(level, chunkBox, cursor, ox, oy, oz, 99, 3, HALL_CZ,
			Blocks.QUARTZ_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST).setValue(StairBlock.HALF, Half.BOTTOM));
		setLocal(level, chunkBox, cursor, ox, oy, oz, 99, 3, HALL_CZ - 1, blueIce);
		setLocal(level, chunkBox, cursor, ox, oy, oz, 99, 3, HALL_CZ + 1, blueIce);
		setLocal(level, chunkBox, cursor, ox, oy, oz, 99, 4, HALL_CZ - 1, amethystUp);
		setLocal(level, chunkBox, cursor, ox, oy, oz, 99, 4, HALL_CZ + 1, amethystUp);
		for (int lz = 68; lz <= 72; lz++) {
			int spikeH = (lz == HALL_CZ) ? 10 : ((Math.abs(lz - HALL_CZ) == 1) ? 8 : 6);
			for (int ly = 3; ly <= spikeH; ly++) {
				BlockState st = (lz == HALL_CZ && ly == 6) ? seaLantern
					: ((ly == spikeH) ? blueIce : ((Math.abs(lz - HALL_CZ) == 1) ? packedIce : darkPrismarine));
				setLocal(level, chunkBox, cursor, ox, oy, oz, 100, ly, lz, st);
			}
			setLocal(level, chunkBox, cursor, ox, oy, oz, 100, spikeH + 1, lz, amethystUp);
		}
		// Twin Soul-Fire Braziers flanking the Throne stairs
		for (int bz : new int[] { 65, 75 }) {
			setLocal(level, chunkBox, cursor, ox, oy, oz, 96, 2, bz, darkPrismarine);
			setLocal(level, chunkBox, cursor, ox, oy, oz, 96, 3, bz,
				Blocks.SOUL_CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
		}

		// 4D. West Frozen Arcane Study & Crystal Enchanting Alcove (X=50..54, Z=64..76)
		for (int lz = 64; lz <= 76; lz++) {
			if (Math.abs(lz - HALL_CZ) <= 1) continue;
			for (int ly = 1; ly <= 5; ly++) {
				BlockState st = (lz == 64 || lz == 76 || Math.abs(lz - HALL_CZ) == 2)
					? (ly == 3 ? seaLantern : darkPrismarine)
					: (ly == 5 ? blueIce : Blocks.BOOKSHELF.defaultBlockState());
				setLocal(level, chunkBox, cursor, ox, oy, oz, 51, ly, lz, st);
			}
		}
		setLocal(level, chunkBox, cursor, ox, oy, oz, 53, 1, HALL_CZ, Blocks.ENCHANTING_TABLE.defaultBlockState());
		setLocal(level, chunkBox, cursor, ox, oy, oz, 51, 1, HALL_CZ, blueIce);
		setLocal(level, chunkBox, cursor, ox, oy, oz, 51, 2, HALL_CZ, seaLantern);
		setLocal(level, chunkBox, cursor, ox, oy, oz, 51, 3, HALL_CZ, amethystUp);
		setLocal(level, chunkBox, cursor, ox, oy, oz, 53, 1, HALL_CZ - 2,
			Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.EAST));
		setLocal(level, chunkBox, cursor, ox, oy, oz, 53, 1, HALL_CZ + 2,
			Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.EAST));

		// 4E. Four Corner Crystal Treasury Pedestals + 8 Glacial Vault Chests
		for (int[] c : new int[][] { { 59, 55 }, { 93, 55 }, { 59, 85 }, { 93, 85 } }) {
			setLocal(level, chunkBox, cursor, ox, oy, oz, c[0], 1, c[1], blueIce);
			setLocal(level, chunkBox, cursor, ox, oy, oz, c[0], 2, c[1], seaLantern);
			setLocal(level, chunkBox, cursor, ox, oy, oz, c[0], 3, c[1], soulLanternStand);
		}
		for (ChestSite site : CHEST_SITES) {
			BlockPos chestPos = new BlockPos(ox + site.localX(), oy + site.localY(), oz + site.localZ());
			if (chunkBox.isInside(chestPos)) {
				level.setBlock(
					chestPos,
					Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, site.facing()),
					Block.UPDATE_CLIENTS
				);
				RandomizableContainer.setBlockEntityLootTable(level, random, chestPos, ModLootTables.ICE_CASTLE);
			}
		}

		// 4F. Six Armored Frost Guardian Spawners across the Grand Ice Nave
		for (SpawnerSite site : SPAWNER_SITES) {
			BlockPos spawnerPos = new BlockPos(ox + site.localX(), oy + site.localY(), oz + site.localZ());
			if (chunkBox.isInside(spawnerPos)) {
				MedievalBlocks.placeArmoredSpawner(
					level,
					chunkBox,
					spawnerPos,
					site.presets(),
					site.spawnCount(),
					site.maxNearby(),
					site.playerRange()
				);
			}
		}
	}

	private static void setLocal(
		WorldGenLevel level,
		BoundingBox chunkBox,
		BlockPos.MutableBlockPos cursor,
		int ox,
		int oy,
		int oz,
		int lx,
		int ly,
		int lz,
		BlockState state
	) {
		int wx = ox + lx;
		int wy = oy + ly;
		int wz = oz + lz;
		if (chunkBox.isInside(wx, wy, wz)) {
			cursor.set(wx, wy, wz);
			level.setBlock(cursor, state, Block.UPDATE_CLIENTS);
		}
	}
}


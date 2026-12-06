package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.entity.WytherBossEntity;
import com.chroniclekeeps.registry.ModEntities;
import com.chroniclekeeps.registry.ModLootTables;
import com.chroniclekeeps.registry.ModStructurePieces;
import com.chroniclekeeps.worldgen.BossSpawnSavedData;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Chunk-sliced placement piece for the monumental 148x215x180 Gothic Taiga Castle (26619.schem).
 *
 * - Anchors all stepped ground-level castle rooms/walls (lowest solid localY in 0..12) solidly into
 *   the taiga floor with weathered stone foundation piers, while leaving suspended sky-bridges and
 *   dangling gothic spire towers (lowest solid localY > 12) floating freely above the taiga canopy.
 * - Rebuilds the formerly empty upper cathedral hall (localX=38..68, localZ=70..86, localY=152..165)
 *   into a fully furnished Gothic Boss Arena with twin working spiral staircases down to Y=144,
 *   tactical stone pillars, soul-fire braziers, iron-chain chandeliers, a dark Boss Throne & Boss
 *   Victory Vault chests — left clear of pre-spawned bosses/spawners so custom bosses can be placed.
 */
public class GothicCastlePiece extends StructurePiece {
	public static final String SCHEMATIC_PATH = "/data/chroniclekeeps/schematics/gothic_castle.schem";
	private static final int MAX_GROUNDED_COL_MIN_Y = 12;
	private static final int MAX_FOUNDATION_DEPTH = 32;

	private static final int ARENA_FLOOR_Y = 152;

	public GothicCastlePiece(int originX, int groundY, int originZ, int width, int height, int length) {
		super(
			ModStructurePieces.GOTHIC_CASTLE,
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

	public GothicCastlePiece(CompoundTag tag) {
		super(ModStructurePieces.GOTHIC_CASTLE, tag);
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
		int groundY = this.boundingBox.minY() - 1;
		int originY = groundY;
		int originZ = this.boundingBox.minZ();

		int minX = Math.max(originX, chunkBox.minX());
		int maxX = Math.min(originX + schematic.width() - 1, chunkBox.maxX());
		int minZ = Math.max(originZ, chunkBox.minZ());
		int maxZ = Math.min(originZ + schematic.length() - 1, chunkBox.maxZ());
		if (minX > maxX || minZ > maxZ) {
			return;
		}

		int schemH = schematic.height();
		int minWorldY = Math.max(Math.max(originY, chunkBox.minY()), level.getMinBuildHeight());
		int maxWorldY = Math.min(Math.min(originY + schemH - 1, chunkBox.maxY()), level.getMaxBuildHeight() - 1);
		if (minWorldY > maxWorldY) {
			return;
		}

		int spanX = maxX - minX + 1;
		int spanZ = maxZ - minZ + 1;
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

		// 1. Use precomputed O(1) column bounds to anchor grounded castle columns (colMinY <= 12)
		//    and compute the tight vertical Y envelope for just this chunk slice (skipping empty sky layers!).
		int chunkLocalMinY = schemH;
		int chunkLocalMaxY = -1;
		int floorLimitY = Math.max(level.getMinBuildHeight() + 1, originY - MAX_FOUNDATION_DEPTH);
		for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
			int localZ = worldZ - originZ;
			for (int worldX = minX; worldX <= maxX; worldX++) {
				int localX = worldX - originX;
				int lo = schematic.getColMinY(localX, localZ);
				if (lo < 0) {
					continue;
				}
				int hi = schematic.getColMaxY(localX, localZ);
				if (lo < chunkLocalMinY) chunkLocalMinY = lo;
				if (hi > chunkLocalMaxY) chunkLocalMaxY = hi;

				if (lo <= MAX_GROUNDED_COL_MIN_Y) {
					int bottomIdx = schematic.getRawPaletteIndex(localX, lo, localZ);
					if ((schematic.getPaletteFlags(bottomIdx) & SpongeSchematic.FLAG_FLUID) == 0) {
						int startFillY = originY + lo - 1;
						for (int y = startFillY; y >= floorLimitY; y--) {
							cursor.set(worldX, y, worldZ);
							BlockState existing = level.getBlockState(cursor);
							if (existing.isAir() || !existing.getFluidState().isEmpty() || existing.canBeReplaced()) {
								level.setBlock(cursor, MedievalBlocks.weatheredStone(random), Block.UPDATE_CLIENTS);
							} else {
								break;
							}
						}
					}
				}
			}
		}

		// 2. Place castle blocks bottom-to-top within this chunk's tight [chunkLocalMinY..chunkLocalMaxY] range
		if (chunkLocalMaxY >= chunkLocalMinY) {
			int placeMinWorldY = Math.max(minWorldY, originY + chunkLocalMinY);
			int placeMaxWorldY = Math.min(maxWorldY, originY + chunkLocalMaxY);
			BlockState airState = Blocks.AIR.defaultBlockState();
			for (int worldY = placeMinWorldY; worldY <= placeMaxWorldY; worldY++) {
				int localY = worldY - originY;
				for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
					int localZ = worldZ - originZ;
					for (int worldX = minX; worldX <= maxX; worldX++) {
						int localX = worldX - originX;
						int lo = schematic.getColMinY(localX, localZ);
						if (lo < 0 || localY < lo || localY > schematic.getColMaxY(localX, localZ)) {
							continue;
						}

						int pIdx = schematic.getRawPaletteIndex(localX, localY, localZ);
						byte flags = schematic.getPaletteFlags(pIdx);
						cursor.set(worldX, worldY, worldZ);

						if ((flags & SpongeSchematic.FLAG_AIR) != 0) {
							if (!level.getBlockState(cursor).isAir()) {
								level.setBlock(cursor, airState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
							}
							continue;
						}

						BlockState targetState = schematic.getPaletteState(pIdx);
						if (level.getBlockState(cursor) != targetState) {
							level.setBlock(cursor, targetState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
						}

						if ((flags & SpongeSchematic.FLAG_CHEST) != 0 && random.nextFloat() < 0.50f) {
							RandomizableContainer.setBlockEntityLootTable(level, random, cursor.immutable(), ModLootTables.GOTHIC_CASTLE);
						} else if ((flags & SpongeSchematic.FLAG_BARREL) != 0 && random.nextFloat() < 0.35f) {
							RandomizableContainer.setBlockEntityLootTable(level, random, cursor.immutable(), ModLootTables.GOTHIC_CASTLE);
						}
					}
				}
			}
		}

		// 3. Transform the unfinished upper hall (localX=38..68, localZ=70..86, localY=152..165)
		//    into a furnished Gothic Boss Arena with working spiral stairs and Boss encounter.
		buildUpperBossArena(level, chunkBox, random, schematic, cursor, originX, originY, originZ);
	}

	private void buildUpperBossArena(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		SpongeSchematic schematic,
		BlockPos.MutableBlockPos cursor,
		int ox,
		int oy,
		int oz
	) {
		// Quick chunk-overlap reject before touching the upper hall
		if (chunkBox.maxX() < ox + 38 || chunkBox.minX() > ox + 68
			|| chunkBox.maxZ() < oz + 70 || chunkBox.minZ() > oz + 86) {
			return;
		}

		// 3A. Clear unfinished raw cobble partitions, stray torches, and log stubs inside this chunk's arena slice
		int clearMinX = Math.max(38, chunkBox.minX() - ox);
		int clearMaxX = Math.min(68, chunkBox.maxX() - ox);
		int clearMinZ = Math.max(70, chunkBox.minZ() - oz);
		int clearMaxZ = Math.min(86, chunkBox.maxZ() - oz);
		BlockState air = Blocks.AIR.defaultBlockState();
		for (int ly = ARENA_FLOOR_Y + 1; ly <= ARENA_FLOOR_Y + 7; ly++) {
			for (int lz = clearMinZ; lz <= clearMaxZ; lz++) {
				for (int lx = clearMinX; lx <= clearMaxX; lx++) {
					BlockState orig = schematic.getBlockState(lx, ly, lz);
					if (orig.isAir() || isRoofShell(orig)) {
						continue;
					}
					if (lx == 38 && ly >= 158) {
						continue;
					}
					setLocal(level, chunkBox, cursor, ox, oy, oz, lx, ly, lz, air);
				}
			}
		}

		// 3B. Complete BOTH twin 3x3 spiral staircases from Y=144 up to Y=152 (north at (46,72), south at (46,84))
		buildSpiralStaircase(level, chunkBox, ox, oy, oz, 46, 72, true);
		buildSpiralStaircase(level, chunkBox, ox, oy, oz, 46, 84, false);

		// 3C. Arena floor inlay: deepslate border trim, crimson runner carpet, and central Boss ritual circle
		for (int lx = 38; lx <= 68; lx++) {
			for (int lz = 70; lz <= 86; lz++) {
				// Skip the open spiral staircase wells (except their flush top exit landing)
				if (isInsideStairOpening(lx, lz)) {
					continue;
				}
				// Ensure a solid floor across the whole hall at Y=152
				if (lz == 70 || lz == 86) {
					setLocal(level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y, lz, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
				} else if (lz == 76 || lz == 80) {
					if (lx >= 43 && lx <= 67) {
						setLocal(level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y, lz, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
					}
				}
			}
		}

		// Crimson carpet walkway down the arena centerline (Z=77..79, X=44..68)
		for (int lx = 44; lx <= 68; lx++) {
			for (int lz = 77; lz <= 79; lz++) {
				BlockState carpet = (lz == 78) ? Blocks.RED_CARPET.defaultBlockState() : Blocks.BLACK_CARPET.defaultBlockState();
				setLocal(level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y + 1, lz, carpet);
			}
		}

		// Central Runic Boss Ritual Circle centered at (56, 152, 78)
		int rcx = 56;
		int rcz = 78;
		for (int dx = -4; dx <= 4; dx++) {
			for (int dz = -4; dz <= 4; dz++) {
				double dist = Math.sqrt(dx * dx + dz * dz);
				int lx = rcx + dx;
				int lz = rcz + dz;
				if (dist <= 4.5) {
					// Keep the ritual circle clean of carpet so its inlaid stone runes shine clearly
					setLocal(level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y + 1, lz, Blocks.AIR.defaultBlockState());
					BlockState tile;
					if (dx == 0 && dz == 0) {
						tile = Blocks.GOLD_BLOCK.defaultBlockState();
					} else if (dist <= 1.6) {
						tile = Blocks.CHISELED_DEEPSLATE.defaultBlockState();
					} else if (dist <= 2.7) {
						tile = ((dx + dz) & 1) == 0 ? Blocks.CRYING_OBSIDIAN.defaultBlockState() : Blocks.RED_TERRACOTTA.defaultBlockState();
					} else if (dist <= 3.6) {
						tile = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
					} else {
						tile = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
					}
					setLocal(level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y, lz, tile);
				}
			}
		}

		// 3D. Four tactical Gothic pillars with soul-lantern sconces and crimson banners (providing cover in combat)
		int[][] pillarCoords = { { 50, 74 }, { 50, 82 }, { 60, 74 }, { 60, 82 } };
		for (int[] p : pillarCoords) {
			int px = p[0];
			int pz = p[1];
			Direction towardCenter = (pz < 78) ? Direction.SOUTH : Direction.NORTH;
			int roofY = findInteriorCeilingY(schematic, px, pz, ARENA_FLOOR_Y + 1, 166);
			int capY = Math.max(ARENA_FLOOR_Y + 4, roofY - 1);

			setLocal(level, chunkBox, ox, oy, oz, px, ARENA_FLOOR_Y + 1, pz, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
			for (int ly = ARENA_FLOOR_Y + 2; ly <= capY; ly++) {
				BlockState col = (ly == capY) ? Blocks.CHISELED_DEEPSLATE.defaultBlockState() : Blocks.DEEPSLATE_BRICKS.defaultBlockState();
				setLocal(level, chunkBox, ox, oy, oz, px, ly, pz, col);
			}
			// Banner + glowing soul-lantern bracket facing the arena centerline
			int bz = pz + towardCenter.getStepZ();
			setLocal(
				level, chunkBox, ox, oy, oz, px, ARENA_FLOOR_Y + 3, bz,
				Blocks.RED_WALL_BANNER.defaultBlockState().setValue(WallBannerBlock.FACING, towardCenter)
			);
			if (ARENA_FLOOR_Y + 5 < roofY) {
				setLocal(level, chunkBox, ox, oy, oz, px, ARENA_FLOOR_Y + 5, bz, Blocks.DARK_OAK_FENCE.defaultBlockState());
				setLocal(
					level, chunkBox, ox, oy, oz, px, ARENA_FLOOR_Y + 4, bz,
					Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true)
				);
			}
		}

		// 3E. Side wall gothic wainscoting, soul-campfire braziers, bookshelves & twin Armored Spawner alcoves
		for (int lx = 49; lx <= 62; lx++) {
			for (boolean northSide : new boolean[] { true, false }) {
				int wallZ = northSide ? 70 : 86;
				Direction inward = northSide ? Direction.SOUTH : Direction.NORTH;
				int roofY = findInteriorCeilingY(schematic, lx, wallZ, ARENA_FLOOR_Y + 1, 162);
				if (roofY <= ARENA_FLOOR_Y + 2) {
					continue;
				}
				if (lx == 52 || lx == 60) {
					// Soul-fire brazier pedestal
					setLocal(level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y + 1, wallZ, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
					if (ARENA_FLOOR_Y + 2 < roofY) {
						setLocal(
							level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y + 2, wallZ,
							Blocks.SOUL_CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true)
						);
					}
				} else if (lx == 56) {
					// Decorative obsidian & soul-lantern shrine alcove (clean, no mob spawner)
					setLocal(level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y, wallZ, Blocks.CHISELED_DEEPSLATE.defaultBlockState());
					setLocal(level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y + 1, wallZ, Blocks.CRYING_OBSIDIAN.defaultBlockState());
					if (ARENA_FLOOR_Y + 2 < roofY) {
						setLocal(
							level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y + 2, wallZ,
							Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false)
						);
					}
					if (ARENA_FLOOR_Y + 3 < roofY) {
						setLocal(level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y + 3, wallZ, Blocks.DEEPSLATE_BRICK_SLAB.defaultBlockState());
					}
				} else if (lx == 50 || lx == 54 || lx == 58 || lx == 62) {
					// Stone-brick wall buttress + black gothic banner
					setLocal(level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y + 1, wallZ, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
					if (ARENA_FLOOR_Y + 2 < roofY) {
						setLocal(level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y + 2, wallZ, Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState());
					}
					if (ARENA_FLOOR_Y + 3 < roofY) {
						setLocal(
							level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y + 3, wallZ,
							Blocks.BLACK_WALL_BANNER.defaultBlockState().setValue(WallBannerBlock.FACING, inward)
						);
					}
				} else if (lx == 51 || lx == 53 || lx == 59 || lx == 61) {
					// Bookshelves & gothic candle ledges
					setLocal(level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y + 1, wallZ, Blocks.BOOKSHELF.defaultBlockState());
					if (ARENA_FLOOR_Y + 2 < roofY) {
						setLocal(
							level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y + 2, wallZ,
							Blocks.RED_CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true)
						);
					}
				} else if (lx == 55 || lx == 57) {
					// Iron-bar framing around the two spawner shrines
					setLocal(level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y + 1, wallZ, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
					if (ARENA_FLOOR_Y + 2 < roofY) {
						setLocal(level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y + 2, wallZ, Blocks.IRON_BARS.defaultBlockState());
					}
				}
			}
		}

		// 3F. West Boss Throne Dais, Grand Dark Throne, & Twin Boss Victory Vault Chests (X=38..43, Z=74..82)
		// Lower dais tier (Y=153, X=38..42, Z=74..82) + front steps at X=43
		for (int lz = 74; lz <= 82; lz++) {
			setLocal(
				level, chunkBox, ox, oy, oz, 43, ARENA_FLOOR_Y + 1, lz,
				Blocks.DEEPSLATE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST).setValue(StairBlock.HALF, Half.BOTTOM)
			);
			for (int lx = 38; lx <= 42; lx++) {
				BlockState floor = (lx == 42 || lz == 74 || lz == 82)
					? Blocks.DEEPSLATE_BRICKS.defaultBlockState()
					: Blocks.POLISHED_DEEPSLATE.defaultBlockState();
				setLocal(level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y + 1, lz, floor);
			}
		}
		// Upper throne tier (Y=154, X=38..40, Z=76..80) + front stairs at X=41
		for (int lz = 76; lz <= 80; lz++) {
			setLocal(
				level, chunkBox, ox, oy, oz, 41, ARENA_FLOOR_Y + 2, lz,
				Blocks.DEEPSLATE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST).setValue(StairBlock.HALF, Half.BOTTOM)
			);
			for (int lx = 38; lx <= 40; lx++) {
				setLocal(level, chunkBox, ox, oy, oz, lx, ARENA_FLOOR_Y + 2, lz, Blocks.POLISHED_BLACKSTONE.defaultBlockState());
			}
		}
		// Dark Throne seat & gothic backrest canopy at (38..39, 155..159, 76..80)
		setLocal(
			level, chunkBox, ox, oy, oz, 39, ARENA_FLOOR_Y + 3, 78,
			Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST).setValue(StairBlock.HALF, Half.BOTTOM)
		);
		setLocal(level, chunkBox, ox, oy, oz, 39, ARENA_FLOOR_Y + 3, 77, Blocks.POLISHED_BLACKSTONE.defaultBlockState());
		setLocal(level, chunkBox, ox, oy, oz, 39, ARENA_FLOOR_Y + 3, 79, Blocks.POLISHED_BLACKSTONE.defaultBlockState());
		setLocal(level, chunkBox, ox, oy, oz, 39, ARENA_FLOOR_Y + 4, 77, Blocks.WITHER_SKELETON_SKULL.defaultBlockState());
		setLocal(level, chunkBox, ox, oy, oz, 39, ARENA_FLOOR_Y + 4, 79, Blocks.WITHER_SKELETON_SKULL.defaultBlockState());

		for (int lz = 76; lz <= 80; lz++) {
			int maxBackY = (lz == 78) ? ARENA_FLOOR_Y + 7 : ((lz == 77 || lz == 79) ? ARENA_FLOOR_Y + 6 : ARENA_FLOOR_Y + 5);
			for (int ly = ARENA_FLOOR_Y + 3; ly <= maxBackY; ly++) {
				BlockState back = (lz == 78 && ly == ARENA_FLOOR_Y + 5)
					? Blocks.CRYING_OBSIDIAN.defaultBlockState()
					: ((ly == maxBackY) ? Blocks.CHISELED_DEEPSLATE.defaultBlockState() : Blocks.DEEPSLATE_BRICKS.defaultBlockState());
				setLocal(level, chunkBox, ox, oy, oz, 38, ly, lz, back);
			}
		}
		setLocal(
			level, chunkBox, ox, oy, oz, 39, ARENA_FLOOR_Y + 5, 76,
			Blocks.RED_WALL_BANNER.defaultBlockState().setValue(WallBannerBlock.FACING, Direction.EAST)
		);
		setLocal(
			level, chunkBox, ox, oy, oz, 39, ARENA_FLOOR_Y + 5, 80,
			Blocks.RED_WALL_BANNER.defaultBlockState().setValue(WallBannerBlock.FACING, Direction.EAST)
		);
		setLocal(
			level, chunkBox, ox, oy, oz, 39, ARENA_FLOOR_Y + 6, 78,
			Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true)
		);

		// Twin Boss Victory Treasure Chests flanking the throne on gold-trimmed pedestals
		for (int chestZ : new int[] { 74, 82 }) {
			setLocal(level, chunkBox, ox, oy, oz, 39, ARENA_FLOOR_Y + 2, chestZ, Blocks.GOLD_BLOCK.defaultBlockState());
			setLocal(level, chunkBox, ox, oy, oz, 39, ARENA_FLOOR_Y + 3, chestZ, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
			BlockPos chestPos = new BlockPos(ox + 40, oy + ARENA_FLOOR_Y + 2, oz + chestZ);
			if (chunkBox.isInside(chestPos)) {
				level.setBlock(
					chestPos,
					Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST),
					Block.UPDATE_CLIENTS
				);
				RandomizableContainer.setBlockEntityLootTable(level, random, chestPos, ModLootTables.GOTHIC_BOSS_VAULT);
			}
		}

		// 3G. Three hanging Gothic iron-chain chandeliers along the vaulted ridge centerline (Z=78)
		for (int cx : new int[] { 48, 55, 62 }) {
			int ceilY = findInteriorCeilingY(schematic, cx, 78, ARENA_FLOOR_Y + 6, 168);
			int hangY = Math.min(ceilY - 2, ARENA_FLOOR_Y + 8);
			if (hangY >= ARENA_FLOOR_Y + 7 && ceilY > hangY) {
				for (int ly = hangY + 1; ly < ceilY; ly++) {
					setLocal(level, chunkBox, ox, oy, oz, cx, ly, 78, Blocks.CHAIN.defaultBlockState());
				}
				setLocal(level, chunkBox, ox, oy, oz, cx, hangY, 78, Blocks.CHISELED_DEEPSLATE.defaultBlockState());
				for (int[] arm : new int[][] { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 } }) {
					setLocal(level, chunkBox, ox, oy, oz, cx + arm[0], hangY, 78 + arm[1], Blocks.DARK_OAK_FENCE.defaultBlockState());
					setLocal(
						level, chunkBox, ox, oy, oz, cx + arm[0], hangY - 1, 78 + arm[1],
						Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true)
					);
				}
			}
		}

		// 3H. East Grand Arena Entrance Arch framing the doorway at X=68, Z=76..80
		for (int lz : new int[] { 76, 80 }) {
			setLocal(level, chunkBox, ox, oy, oz, 68, ARENA_FLOOR_Y + 1, lz, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
			setLocal(level, chunkBox, ox, oy, oz, 68, ARENA_FLOOR_Y + 2, lz, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
			setLocal(level, chunkBox, ox, oy, oz, 68, ARENA_FLOOR_Y + 3, lz, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
			setLocal(
				level, chunkBox, ox, oy, oz, 67, ARENA_FLOOR_Y + 3, lz,
				Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false)
			);
		}
		for (int lz = 77; lz <= 79; lz++) {
			setLocal(level, chunkBox, ox, oy, oz, 68, ARENA_FLOOR_Y + 4, lz, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
		}

		// 3I. Spawn the custom Wyther Evolution Stage 2 Boss on the central runic ritual circle (atomic WasSpawned=1b guard)
		BlockPos bossPos = new BlockPos(ox + 56, oy + ARENA_FLOOR_Y + 1, oz + 78);
		if (chunkBox.isInside(bossPos) && BossSpawnSavedData.tryClaim(level, "chroniclekeeps:wyther_boss", bossPos)) {
			WytherBossEntity wyther = ModEntities.WYTHER_BOSS.create(level.getLevel());
			if (wyther != null) {
				wyther.setPersistenceRequired();
				wyther.markStructureSpawned();
				wyther.moveTo(bossPos.getX() + 0.5, bossPos.getY(), bossPos.getZ() + 0.5, -90.0f, 0.0f);
				wyther.finalizeSpawn(level, level.getCurrentDifficultyAt(bossPos), MobSpawnType.STRUCTURE, null);
				level.addFreshEntityWithPassengers(wyther);
			}
		}
	}

	/**
	 * Builds a walkable 3x3 stone-brick spiral staircase from localY=145 up to localY=152 around
	 * the central pillar (cx, cz), entering from the Y=144 hallway and landing flush at Y=152 with
	 * protective dark-oak railings around the shaft rim.
	 */
	private void buildSpiralStaircase(
		WorldGenLevel level,
		BoundingBox chunkBox,
		int ox,
		int oy,
		int oz,
		int cx,
		int cz,
		boolean northShaft
	) {
		// Clear shaft interior air (Y=145..152) and preserve central stone-brick column
		for (int ly = 145; ly <= 152; ly++) {
			for (int dz = -1; dz <= 1; dz++) {
				for (int dx = -1; dx <= 1; dx++) {
					BlockState st = (dx == 0 && dz == 0)
						? Blocks.STONE_BRICKS.defaultBlockState()
						: Blocks.AIR.defaultBlockState();
					setLocal(level, chunkBox, ox, oy, oz, cx + dx, ly, cz + dz, st);
				}
			}
		}

		int s = northShaft ? 1 : -1; // flips Z symmetrically between north shaft (cz=72) and south shaft (cz=84)
		Direction towardBack = northShaft ? Direction.NORTH : Direction.SOUTH;
		Direction towardExit = northShaft ? Direction.SOUTH : Direction.NORTH;

		// 8-step zero-jump spiral staircase (0.5-block rise per step from Y=144 floor up to Y=152 Boss Arena)
		setLocal(level, chunkBox, ox, oy, oz, cx, 145, cz + s,
			Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
		setLocal(level, chunkBox, ox, oy, oz, cx - 1, 146, cz + s,
			Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, towardBack));
		setLocal(level, chunkBox, ox, oy, oz, cx - 1, 147, cz,
			Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, towardBack));
		setLocal(level, chunkBox, ox, oy, oz, cx - 1, 148, cz - s,
			Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
		setLocal(level, chunkBox, ox, oy, oz, cx, 149, cz - s,
			Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
		setLocal(level, chunkBox, ox, oy, oz, cx + 1, 150, cz - s,
			Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, towardExit));
		setLocal(level, chunkBox, ox, oy, oz, cx + 1, 151, cz,
			Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, towardExit));
		setLocal(level, chunkBox, ox, oy, oz, cx + 1, 152, cz + s,
			Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, towardExit));

		// Cap the central pillar neatly at Y=153 with a chiseled block + lantern
		setLocal(level, chunkBox, ox, oy, oz, cx, 153, cz, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
		setLocal(level, chunkBox, ox, oy, oz, cx, 154, cz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));

		// Safety railings at Y=153 along the outer rim of the 3x3 opening (leaving the exit at (cx+1, cz+s) wide open!)
		int backRimZ = cz - 2 * s;
		int frontRimZ = cz + 2 * s;
		for (int dx = -2; dx <= 2; dx++) {
			if (backRimZ >= 70 && backRimZ <= 86) {
				setLocal(level, chunkBox, ox, oy, oz, cx + dx, 153, backRimZ, Blocks.DARK_OAK_FENCE.defaultBlockState());
			}
			// On the front rim (toward arena center), leave dx = 1, 2 open so players step smoothly out of the stairwell
			if (dx <= 0 && frontRimZ >= 70 && frontRimZ <= 86) {
				setLocal(level, chunkBox, ox, oy, oz, cx + dx, 153, frontRimZ, Blocks.DARK_OAK_FENCE.defaultBlockState());
			}
		}
		for (int dz = -1; dz <= 1; dz++) {
			setLocal(level, chunkBox, ox, oy, oz, cx - 2, 153, cz + dz, Blocks.DARK_OAK_FENCE.defaultBlockState());
			// On the East rim (cx + 2), leave exit cell (dz == s) open
			if (dz != s) {
				setLocal(level, chunkBox, ox, oy, oz, cx + 2, 153, cz + dz, Blocks.DARK_OAK_FENCE.defaultBlockState());
			}
		}
	}

	private static boolean isInsideStairOpening(int lx, int lz) {
		boolean inNorth = (lx >= 45 && lx <= 47 && lz >= 71 && lz <= 73);
		boolean inSouth = (lx >= 45 && lx <= 47 && lz >= 83 && lz <= 85);
		return inNorth || inSouth;
	}

	private static boolean isRoofShell(BlockState state) {
		return state.is(Blocks.DARK_OAK_STAIRS)
			|| state.is(Blocks.DARK_OAK_PLANKS)
			|| state.is(Blocks.DARK_OAK_SLAB)
			|| state.is(Blocks.SMOOTH_STONE_SLAB);
	}

	private static int findInteriorCeilingY(SpongeSchematic schematic, int lx, int lz, int startY, int maxY) {
		int limit = Math.min(maxY, schematic.height() - 1);
		for (int ly = startY; ly <= limit; ly++) {
			BlockState st = schematic.getBlockState(lx, ly, lz);
			if (isRoofShell(st) || (ly >= ARENA_FLOOR_Y + 7 && !st.isAir())) {
				return ly;
			}
		}
		return limit;
	}

	private static void setLocal(
		WorldGenLevel level,
		BoundingBox chunkBox,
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
			level.setBlock(new BlockPos(wx, wy, wz), state, Block.UPDATE_CLIENTS);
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

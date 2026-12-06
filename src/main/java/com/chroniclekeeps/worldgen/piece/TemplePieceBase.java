package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.registry.ModLootTables;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Shared architectural kit recreating AliensBuilds' "Temple of Sand" palette and signature motifs:
 * heavily textured sandstone masonry, bulbous acacia/red-sandstone onion domes, vertical
 * red-orange-yellow terracotta diamond tapestry towers, streaming crimson pennant flags,
 * end-stone/birch courtyard mosaic tiles, curved palm trees, citrus cypress spires, and striped bazaar stalls.
 */
public abstract class TemplePieceBase extends MedievalStructurePiece {
	protected static final StructurePiece.BlockSelector DESERT_MASONRY = new StructurePiece.BlockSelector() {
		private final ThreadLocal<BlockState> localNext = ThreadLocal.withInitial(Blocks.AIR::defaultBlockState);

		@Override
		public void next(RandomSource random, int x, int y, int z, boolean wall) {
			this.localNext.set(wall ? texturedSandstone(random) : Blocks.AIR.defaultBlockState());
		}

		@Override
		public BlockState getNext() {
			return this.localNext.get();
		}
	};

	protected static final BlockState PERSISTENT_JUNGLE_LEAVES = Blocks.JUNGLE_LEAVES.defaultBlockState()
		.setValue(LeavesBlock.PERSISTENT, true);
	protected static final BlockState PERSISTENT_OAK_LEAVES = Blocks.OAK_LEAVES.defaultBlockState()
		.setValue(LeavesBlock.PERSISTENT, true);

	protected TemplePieceBase(StructurePieceType type, int genDepth, BoundingBox boundingBox) {
		super(type, genDepth, boundingBox);
		this.setOrientation(Direction.SOUTH);
	}

	protected TemplePieceBase(StructurePieceType type, CompoundTag tag) {
		super(type, tag);
	}

	protected static BlockState texturedSandstone(RandomSource random) {
		float r = random.nextFloat();
		if (r < 0.45f) {
			return Blocks.SANDSTONE.defaultBlockState();
		} else if (r < 0.72f) {
			return Blocks.SMOOTH_SANDSTONE.defaultBlockState();
		} else if (r < 0.90f) {
			return Blocks.CUT_SANDSTONE.defaultBlockState();
		}
		return Blocks.CHISELED_SANDSTONE.defaultBlockState();
	}

	protected static BlockState domeBlock(RandomSource random) {
		float r = random.nextFloat();
		if (r < 0.62f) {
			return Blocks.ACACIA_PLANKS.defaultBlockState();
		} else if (r < 0.85f) {
			return Blocks.RED_SANDSTONE.defaultBlockState();
		}
		return Blocks.TERRACOTTA.defaultBlockState();
	}

	protected void placeDoublePlant(WorldGenLevel level, BoundingBox chunkBox, int x, int y, int z, Block plant) {
		this.placeBlock(level, plant.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER), x, y, z, chunkBox);
		this.placeBlock(level, plant.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), x, y + 1, z, chunkBox);
	}

	/**
	 * Courtyard paving matching AliensBuilds' Spawn 1 plaza: crisp smooth sandstone walkway grid
	 * framing recessed textured end_stone & birch_planks mosaic panels.
	 */
	protected void placeCourtyardGridFloor(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		int minX,
		int maxX,
		int minZ,
		int maxZ,
		int y
	) {
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				boolean gridLine = (Math.floorMod(x, 4) == 0 || Math.floorMod(z, 4) == 0);
				BlockState state;
				if (gridLine) {
					state = Blocks.SMOOTH_SANDSTONE.defaultBlockState();
				} else if ((Math.floorMod(x, 4) == 2 && Math.floorMod(z, 4) == 2)) {
					state = Blocks.CUT_SANDSTONE.defaultBlockState();
				} else {
					float roll = random.nextFloat();
					if (roll < 0.55f) {
						state = Blocks.END_STONE.defaultBlockState();
					} else if (roll < 0.85f) {
						state = Blocks.BIRCH_PLANKS.defaultBlockState();
					} else {
						state = Blocks.SANDSTONE.defaultBlockState();
					}
				}
				this.placeBlock(level, state, x, y, z, chunkBox);
			}
		}
	}

	/**
	 * Builds a bulbous Middle Eastern ribbed dome using acacia planks/stairs/slabs & red sandstone,
	 * crowned with a tapered sandstone spire finial and streaming crimson pennant flag.
	 */
	protected void buildRibbedDome(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		int cx,
		int baseY,
		int cz,
		int radius,
		int height,
		boolean addFlag
	) {
		for (int dy = 0; dy <= height; dy++) {
			double t = (double) dy / (double) Math.max(1, height);
			// Onion-dome profile: slightly swells near bottom (t ~ 0.2), then tapers cleanly to point
			double profile = Math.sin(Math.pow(1.0 - t, 0.85) * Math.PI * 0.52);
			if (t < 0.25) {
				profile = Math.min(1.05, profile + 0.08 * Math.sin(t / 0.25 * Math.PI));
			}
			double r = radius * profile;
			int rCeil = (int) Math.ceil(r) + 1;

			for (int dx = -rCeil; dx <= rCeil; dx++) {
				for (int dz = -rCeil; dz <= rCeil; dz++) {
					double dist = Math.sqrt(dx * dx + dz * dz);
					if (dist <= r + 0.35 && dist >= Math.max(0.0, r - 1.35)) {
						// Ribbing accent along cardinal/diagonal axes
						boolean rib = (dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz));
						BlockState state = rib
							? Blocks.RED_SANDSTONE.defaultBlockState()
							: domeBlock(random);
						this.placeBlock(level, state, cx + dx, baseY + dy, cz + dz, chunkBox);
					}
				}
			}
		}

		// Tapered sandstone finial atop dome
		int tipY = baseY + height + 1;
		this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), cx, tipY, cz, chunkBox);
		this.placeBlock(level, Blocks.SANDSTONE_WALL.defaultBlockState(), cx, tipY + 1, cz, chunkBox);
		if (addFlag) {
			this.buildCrimsonFlag(level, chunkBox, cx, tipY + 2, cz, Math.max(4, radius - 1));
		}
	}

	/**
	 * Builds the signature horizontal waving crimson pennant flag on a sandstone mast.
	 */
	protected void buildCrimsonFlag(WorldGenLevel level, BoundingBox chunkBox, int mx, int baseY, int mz, int length) {
		for (int dy = 0; dy < 4; dy++) {
			this.placeBlock(level, Blocks.SANDSTONE_WALL.defaultBlockState(), mx, baseY + dy, mz, chunkBox);
		}
		this.placeBlock(level, Blocks.GOLD_BLOCK.defaultBlockState(), mx, baseY + 4, mz, chunkBox);

		for (int i = 1; i <= length; i++) {
			int wave = (i % 3 == 2) ? 1 : 0;
			BlockState main = (i % 2 == 0) ? Blocks.RED_TERRACOTTA.defaultBlockState() : Blocks.RED_WOOL.defaultBlockState();
			this.placeBlock(level, main, mx + i, baseY + 3, mz + wave, chunkBox);
			if (i <= length - 2) {
				this.placeBlock(level, Blocks.RED_WOOL.defaultBlockState(), mx + i, baseY + 2, mz + wave, chunkBox);
			}
		}
	}

	/**
	 * Builds one of AliensBuilds' signature square Tapestry Watchtowers with flared crenellations,
	 * dark arrow-slits, inlaid red/orange/yellow terracotta diamond tapestry banners, interior floors,
	 * loot chest, and crimson flag.
	 */
	protected void buildTapestryTower(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		int minX,
		int baseY,
		int minZ,
		int size,
		int height,
		boolean tapestryNorth,
		boolean tapestrySouth,
		boolean tapestryWest,
		boolean tapestryEast
	) {
		int maxX = minX + size - 1;
		int maxZ = minZ + size - 1;
		int midX = (minX + maxX) / 2;
		int midZ = (minZ + maxZ) / 2;
		int topY = baseY + height;

		// Solid hollow sandstone tower shaft
		this.generateBox(level, chunkBox, minX, baseY, minZ, maxX, topY, maxZ, false, random, DESERT_MASONRY);
		this.generateAirBox(level, chunkBox, minX + 1, baseY + 1, minZ + 1, maxX - 1, topY - 1, maxZ - 1);

		// Reinforced stepped sandstone corner buttresses
		for (int y = baseY; y <= topY; y++) {
			BlockState col = (y % 5 == 0) ? Blocks.CHISELED_SANDSTONE.defaultBlockState() : Blocks.CUT_SANDSTONE.defaultBlockState();
			this.placeBlock(level, col, minX, y, minZ, chunkBox);
			this.placeBlock(level, col, maxX, y, minZ, chunkBox);
			this.placeBlock(level, col, minX, y, maxZ, chunkBox);
			this.placeBlock(level, col, maxX, y, maxZ, chunkBox);
		}

		// Inlaid signature red/orange/yellow terracotta & gold diamond tapestry along requested faces
		int tapBottom = baseY + 2;
		int tapTop = topY - 4;
		for (int y = tapBottom; y <= tapTop; y++) {
			int phase = Math.floorMod(y - tapBottom, 4);
			for (int off = -1; off <= 1; off++) {
				BlockState state;
				if (off == 0) {
					state = (phase == 1 || phase == 2)
						? Blocks.YELLOW_TERRACOTTA.defaultBlockState()
						: (phase == 0 ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.ORANGE_TERRACOTTA.defaultBlockState());
				} else {
					state = (phase == 1 || phase == 2)
						? Blocks.ORANGE_TERRACOTTA.defaultBlockState()
						: Blocks.RED_TERRACOTTA.defaultBlockState();
				}
				if (tapestryNorth) {
					this.placeBlock(level, state, midX + off, y, minZ, chunkBox);
				}
				if (tapestrySouth) {
					this.placeBlock(level, state, midX + off, y, maxZ, chunkBox);
				}
				if (tapestryWest) {
					this.placeBlock(level, state, minX, y, midZ + off, chunkBox);
				}
				if (tapestryEast) {
					this.placeBlock(level, state, maxX, y, midZ + off, chunkBox);
				}
			}
		}

		// Flared machicolation cornice & crenellated parapet crown (topY .. topY+3)
		for (int x = minX - 1; x <= maxX + 1; x++) {
			this.placeStair(level, chunkBox, x, topY - 1, minZ - 1, Blocks.SANDSTONE_STAIRS, Direction.SOUTH, Half.TOP);
			this.placeStair(level, chunkBox, x, topY - 1, maxZ + 1, Blocks.SANDSTONE_STAIRS, Direction.NORTH, Half.TOP);
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), x, topY, minZ - 1, chunkBox);
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), x, topY, maxZ + 1, chunkBox);
			if ((x - minX) % 2 == 0) {
				this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), x, topY + 1, minZ - 1, chunkBox);
				this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), x, topY + 1, maxZ + 1, chunkBox);
			}
		}
		for (int z = minZ - 1; z <= maxZ + 1; z++) {
			this.placeStair(level, chunkBox, minX - 1, topY - 1, z, Blocks.SANDSTONE_STAIRS, Direction.EAST, Half.TOP);
			this.placeStair(level, chunkBox, maxX + 1, topY - 1, z, Blocks.SANDSTONE_STAIRS, Direction.WEST, Half.TOP);
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), minX - 1, topY, z, chunkBox);
			this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), maxX + 1, topY, z, chunkBox);
			if ((z - minZ) % 2 == 0) {
				this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), minX - 1, topY + 1, z, chunkBox);
				this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), maxX + 1, topY + 1, z, chunkBox);
			}
		}

		// Recessed dark arrow slits right under the flared crown
		this.placeBlock(level, Blocks.AIR.defaultBlockState(), midX, topY - 2, minZ, chunkBox);
		this.placeBlock(level, Blocks.AIR.defaultBlockState(), midX, topY - 2, maxZ, chunkBox);
		this.placeBlock(level, Blocks.AIR.defaultBlockState(), minX, topY - 2, midZ, chunkBox);
		this.placeBlock(level, Blocks.AIR.defaultBlockState(), maxX, topY - 2, midZ, chunkBox);

		// Interior intermediate timber floors, ladder shaft & watchroom chest
		this.generateBox(level, chunkBox, minX + 1, baseY, minZ + 1, maxX - 1, baseY, maxZ - 1, Blocks.BIRCH_PLANKS.defaultBlockState(), Blocks.BIRCH_PLANKS.defaultBlockState(), false);
		this.generateBox(level, chunkBox, minX + 1, topY, minZ + 1, maxX - 1, topY, maxZ - 1, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState(), false);
		int midFloor = baseY + height / 2;
		this.generateBox(level, chunkBox, minX + 1, midFloor, minZ + 1, maxX - 1, midFloor, maxZ - 1, Blocks.BIRCH_PLANKS.defaultBlockState(), Blocks.BIRCH_PLANKS.defaultBlockState(), false);
		this.generateAirBox(level, chunkBox, minX + 1, midFloor, minZ + 1, minX + 1, topY, minZ + 1);
		for (int y = baseY + 1; y <= topY; y++) {
			this.placeBlock(level, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH), minX + 1, y, minZ + 1, chunkBox);
		}
		this.createChest(level, chunkBox, random, maxX - 1, midFloor + 1, maxZ - 1, ModLootTables.TEMPLE_BAZAAR);
		this.placeLantern(level, chunkBox, midX, midFloor - 1, midZ, true, false);
		this.placeLantern(level, chunkBox, minX - 1, topY + 2, minZ - 1, false, false);
		this.placeLantern(level, chunkBox, maxX + 1, topY + 2, maxZ + 1, false, false);

		// Crimson flag pole at center of turret roof
		this.buildCrimsonFlag(level, chunkBox, midX, topY + 1, midZ, 6);
	}

	/**
	 * Builds a tall desert oasis palm tree with gently curving jungle log trunk, drooping fronds,
	 * and hanging cocoa pods.
	 */
	protected void buildPalmTree(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		int px,
		int baseY,
		int pz,
		int trunkHeight,
		Direction lean
	) {
		int cx = px;
		int cz = pz;
		for (int y = 0; y < trunkHeight; y++) {
			if (y == trunkHeight / 2 || y == trunkHeight - 2) {
				cx += lean.getStepX();
				cz += lean.getStepZ();
			}
			this.placeBlock(level, Blocks.JUNGLE_LOG.defaultBlockState(), cx, baseY + y, cz, chunkBox);
		}

		int topY = baseY + trunkHeight;
		// Hanging cocoa pods directly beneath the frond crown
		for (Direction dir : Direction.Plane.HORIZONTAL) {
			if (random.nextFloat() < 0.65f) {
				this.placeBlock(
					level,
					Blocks.COCOA.defaultBlockState()
						.setValue(CocoaBlock.FACING, dir.getOpposite())
						.setValue(CocoaBlock.AGE, 2),
					cx + dir.getStepX(),
					topY - 1,
					cz + dir.getStepZ(),
					chunkBox
				);
			}
		}

		// Crown hub
		this.placeBlock(level, PERSISTENT_JUNGLE_LEAVES, cx, topY, cz, chunkBox);
		this.placeBlock(level, PERSISTENT_JUNGLE_LEAVES, cx, topY + 1, cz, chunkBox);

		// 4 long cardinal drooping fronds + 4 diagonal fronds
		for (Direction dir : Direction.Plane.HORIZONTAL) {
			int dx = dir.getStepX();
			int dz = dir.getStepZ();
			this.placeBlock(level, PERSISTENT_JUNGLE_LEAVES, cx + dx, topY, cz + dz, chunkBox);
			this.placeBlock(level, PERSISTENT_JUNGLE_LEAVES, cx + dx * 2, topY, cz + dz * 2, chunkBox);
			this.placeBlock(level, PERSISTENT_JUNGLE_LEAVES, cx + dx * 3, topY - 1, cz + dz * 3, chunkBox);
			this.placeBlock(level, PERSISTENT_JUNGLE_LEAVES, cx + dx * 3, topY - 2, cz + dz * 3, chunkBox);
		}
		int[][] diags = { { 1, 1 }, { -1, 1 }, { 1, -1 }, { -1, -1 } };
		for (int[] d : diags) {
			this.placeBlock(level, PERSISTENT_JUNGLE_LEAVES, cx + d[0], topY, cz + d[1], chunkBox);
			this.placeBlock(level, PERSISTENT_JUNGLE_LEAVES, cx + d[0] * 2, topY - 1, cz + d[1] * 2, chunkBox);
		}
	}

	/**
	 * Builds the iconic narrow ornamental citrus cypress tree studded with jack o'lantern globes
	 * seen across AliensBuilds' Spawn 1 courtyard and Market Zone.
	 */
	protected void buildCitrusTree(WorldGenLevel level, BoundingBox chunkBox, int px, int baseY, int pz, int height) {
		this.placeBlock(level, Blocks.GRASS_BLOCK.defaultBlockState(), px, baseY - 1, pz, chunkBox);
		this.placeBlock(level, Blocks.DARK_OAK_LOG.defaultBlockState(), px, baseY, pz, chunkBox);
		this.placeBlock(level, Blocks.DARK_OAK_LOG.defaultBlockState(), px, baseY + 1, pz, chunkBox);

		for (int dy = 1; dy <= height; dy++) {
			int radius = (dy <= height - 3) ? 1 : 0;
			for (int dx = -radius; dx <= radius; dx++) {
				for (int dz = -radius; dz <= radius; dz++) {
					if (radius == 1 && Math.abs(dx) == 1 && Math.abs(dz) == 1 && dy > height / 2) {
						continue;
					}
					boolean lanternSpot = (radius == 1 && (dx == 0 ^ dz == 0) && (dy % 3 == 2));
					BlockState state = lanternSpot
						? Blocks.JACK_O_LANTERN.defaultBlockState()
						: ((dx + dy + dz) % 2 == 0 ? PERSISTENT_OAK_LEAVES : PERSISTENT_JUNGLE_LEAVES);
					this.placeBlock(level, state, px + dx, baseY + dy, pz + dz, chunkBox);
				}
			}
		}
		this.placeBlock(level, PERSISTENT_OAK_LEAVES, px, baseY + height + 1, pz, chunkBox);
	}

	/**
	 * Builds a striped bazaar stall matching Market Zone: dark oak fence posts, alternating
	 * white + vibrant colored carpet roof, and merchant loot chest underneath.
	 */
	protected void buildMarketStall(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		int sx,
		int baseY,
		int sz,
		Block colorCarpet,
		boolean alongZ,
		ResourceKey<LootTable> lootTable
	) {
		int w = alongZ ? 2 : 4;
		int d = alongZ ? 4 : 2;
		// 4 corner dark oak fence posts (height 2)
		int[][] posts = { { 0, 0 }, { w, 0 }, { 0, d }, { w, d } };
		for (int[] p : posts) {
			this.placeBlock(level, Blocks.DARK_OAK_FENCE.defaultBlockState(), sx + p[0], baseY, sz + p[1], chunkBox);
			this.placeBlock(level, Blocks.DARK_OAK_FENCE.defaultBlockState(), sx + p[0], baseY + 1, sz + p[1], chunkBox);
		}
		// Striped carpet awning supported by spruce top slabs / stringless fence grid
		BlockState slabTop = Blocks.BIRCH_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
		for (int dx = 0; dx <= w; dx++) {
			for (int dz = 0; dz <= d; dz++) {
				boolean stripe = ((alongZ ? dz : dx) % 2 == 0);
				this.placeBlock(level, slabTop, sx + dx, baseY + 2, sz + dz, chunkBox);
				this.placeBlock(
					level,
					(stripe ? colorCarpet : Blocks.WHITE_CARPET).defaultBlockState(),
					sx + dx, baseY + 3, sz + dz, chunkBox
				);
			}
		}
		// Merchant counter props & loot chest
		int midX = sx + w / 2;
		int midZ = sz + d / 2;
		this.createChest(level, chunkBox, random, midX, baseY, midZ, lootTable);
		this.placeBlock(level, Blocks.CRAFTING_TABLE.defaultBlockState(), sx + (alongZ ? 1 : 1), baseY, sz + (alongZ ? 1 : 1), chunkBox);
		if (alongZ) {
			this.placeLootBarrel(level, chunkBox, random, midX, baseY, sz + d - 1, Direction.UP, lootTable);
		} else {
			this.placeLootBarrel(level, chunkBox, random, sx + w - 1, baseY, midZ, Direction.UP, lootTable);
		}
	}
}


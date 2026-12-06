package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.registry.ModLootTables;
import com.chroniclekeeps.registry.ModStructurePieces;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BlastFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

public class BanditKeepPiece extends MedievalStructurePiece {
	private final int factionColor;

	public BanditKeepPiece(RandomSource random, int x, int y, int z) {
		// 17 wide (x..x+16), 17 tall (y..y+16), 17 deep (z..z+16)
		super(ModStructurePieces.BANDIT_KEEP, 0, new BoundingBox(x, y, z, x + 16, y + 16, z + 16));
		this.setOrientation(getRandomHorizontalDirection(random));
		this.factionColor = random.nextInt(5);
	}

	public BanditKeepPiece(CompoundTag tag) {
		super(ModStructurePieces.BANDIT_KEEP, tag);
		this.factionColor = tag.getInt("FactionColor");
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		tag.putInt("FactionColor", this.factionColor);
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
		// Clear full fortress envelope above foundation
		this.generateAirBox(level, chunkBox, 0, 1, 0, 16, 16, 16);

		// Deep cobblestone foundation adapting to terrain slope
		this.fillFoundation(level, chunkBox, 0, 16, 0, 16, 0, Blocks.COBBLESTONE.defaultBlockState());

		// Courtyard ground layer (y=1): coarse dirt, gravel path, and cobble patches
		for (int x = 1; x <= 15; x++) {
			for (int z = 1; z <= 15; z++) {
				BlockState floor;
				if (x >= 7 && x <= 9 && z <= 8) {
					floor = random.nextFloat() < 0.45f ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
				} else {
					floor = random.nextFloat() < 0.35f ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
				}
				this.placeBlock(level, floor, x, 1, z, chunkBox);
			}
		}

		// === OUTER FORTIFIED CURTAIN WALL (x=0, x=16, z=0, z=16, y=1..5) ===
		this.generateBox(level, chunkBox, 0, 1, 0, 16, 5, 0, false, random, MedievalBlocks.KEEP_MASONRY);
		this.generateBox(level, chunkBox, 0, 1, 16, 16, 5, 16, false, random, MedievalBlocks.KEEP_MASONRY);
		this.generateBox(level, chunkBox, 0, 1, 0, 0, 5, 16, false, random, MedievalBlocks.KEEP_MASONRY);
		this.generateBox(level, chunkBox, 16, 1, 0, 16, 5, 16, false, random, MedievalBlocks.KEEP_MASONRY);

		// Battlement crenellations along curtain wall (y=6)
		for (int i = 3; i <= 13; i += 2) {
			this.placeBlock(level, MedievalBlocks.weatheredStone(random), i, 6, 0, chunkBox);
			this.placeBlock(level, MedievalBlocks.weatheredStone(random), i, 6, 16, chunkBox);
			this.placeBlock(level, MedievalBlocks.weatheredStone(random), 0, 6, i, chunkBox);
			this.placeBlock(level, MedievalBlocks.weatheredStone(random), 16, 6, i, chunkBox);
		}

		// Wooden interior wall-walk catwalk (y=4, along inner perimeter x=1,15 and z=1,15)
		for (int i = 1; i <= 15; i++) {
			this.placeBlock(level, Blocks.SPRUCE_PLANKS.defaultBlockState(), i, 4, 1, chunkBox);
			this.placeBlock(level, Blocks.SPRUCE_PLANKS.defaultBlockState(), i, 4, 15, chunkBox);
			this.placeBlock(level, Blocks.SPRUCE_PLANKS.defaultBlockState(), 1, 4, i, chunkBox);
			this.placeBlock(level, Blocks.SPRUCE_PLANKS.defaultBlockState(), 15, 4, i, chunkBox);
		}
		// Catwalk stairs ascending along West wall (x=2, z=3..5)
		this.placeStair(level, chunkBox, 2, 2, 5, Blocks.SPRUCE_STAIRS, Direction.NORTH, Half.BOTTOM);
		this.placeStair(level, chunkBox, 2, 3, 4, Blocks.SPRUCE_STAIRS, Direction.NORTH, Half.BOTTOM);
		this.placeStair(level, chunkBox, 2, 4, 3, Blocks.SPRUCE_STAIRS, Direction.NORTH, Half.BOTTOM);

		// === 4 CORNER WATCH TURRETS (3x3, rising to y=8) ===
		int[][] turrets = { { 0, 0 }, { 14, 0 }, { 0, 14 }, { 14, 14 } };
		for (int[] t : turrets) {
			int tx = t[0];
			int tz = t[1];
			this.generateBox(level, chunkBox, tx, 1, tz, tx + 2, 7, tz + 2, false, random, MedievalBlocks.KEEP_MASONRY);
			this.generateAirBox(level, chunkBox, tx + 1, 2, tz + 1, tx + 1, 6, tz + 1);
			this.generateBox(level, chunkBox, tx, 7, tz, tx + 2, 7, tz + 2, Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.SPRUCE_PLANKS.defaultBlockState(), false);
			// Dark oak corner logs on turret
			for (int y = 1; y <= 8; y++) {
				this.placeBlock(level, Blocks.DARK_OAK_LOG.defaultBlockState(), tx == 0 ? 0 : 16, y, tz == 0 ? 0 : 16, chunkBox);
			}
			// Corner battlements & beacon lantern
			this.placeBlock(level, Blocks.STONE_BRICKS.defaultBlockState(), tx, 8, tz, chunkBox);
			this.placeBlock(level, Blocks.STONE_BRICKS.defaultBlockState(), tx + 2, 8, tz, chunkBox);
			this.placeBlock(level, Blocks.STONE_BRICKS.defaultBlockState(), tx, 8, tz + 2, chunkBox);
			this.placeBlock(level, Blocks.STONE_BRICKS.defaultBlockState(), tx + 2, 8, tz + 2, chunkBox);
			this.placeLantern(level, chunkBox, tx == 0 ? 0 : 16, 9, tz == 0 ? 0 : 16, false, false);
		}

		// === FRONT PORTCULLIS GATEHOUSE (z=0, x=6..10, y=1..8) ===
		this.generateBox(level, chunkBox, 6, 1, 0, 10, 7, 1, false, random, MedievalBlocks.KEEP_MASONRY);
		this.generateAirBox(level, chunkBox, 7, 2, 0, 9, 4, 1);
		// Iron portcullis teeth hanging at top of archway
		BlockState gateBars = Blocks.IRON_BARS.defaultBlockState()
			.setValue(IronBarsBlock.EAST, true)
			.setValue(IronBarsBlock.WEST, true);
		for (int x = 7; x <= 9; x++) {
			this.placeBlock(level, gateBars, x, 4, 0, chunkBox);
			this.placeBlock(level, Blocks.COBBLESTONE.defaultBlockState(), x, 1, 0, chunkBox);
		}
		// Gatehouse battlements & hanging faction wool banners
		this.placeBlock(level, Blocks.STONE_BRICKS.defaultBlockState(), 6, 8, 0, chunkBox);
		this.placeBlock(level, Blocks.STONE_BRICKS.defaultBlockState(), 8, 8, 0, chunkBox);
		this.placeBlock(level, Blocks.STONE_BRICKS.defaultBlockState(), 10, 8, 0, chunkBox);
		this.placeLantern(level, chunkBox, 6, 9, 0, false, false);
		this.placeLantern(level, chunkBox, 10, 9, 0, false, false);
		BlockState wool = MedievalBlocks.factionWool(this.factionColor);
		this.placeBlock(level, wool, 6, 6, 0, chunkBox);
		this.placeBlock(level, wool, 6, 5, 0, chunkBox);
		this.placeBlock(level, wool, 10, 6, 0, chunkBox);
		this.placeBlock(level, wool, 10, 5, 0, chunkBox);

		// === COURTYARD FEATURES (z=2..7) ===
		// Campfire pit & hay bales on West side
		this.placeLitCampfire(level, chunkBox, 4, 2, 4, false);
		this.placeBlock(level, Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z), 3, 2, 4, chunkBox);
		this.placeBlock(level, Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X), 4, 2, 3, chunkBox);
		this.placeBlock(level, Blocks.HAY_BLOCK.defaultBlockState(), 3, 2, 6, chunkBox);
		this.placeBlock(level, Blocks.HAY_BLOCK.defaultBlockState(), 4, 2, 6, chunkBox);
		this.placeBlock(level, Blocks.HAY_BLOCK.defaultBlockState(), 3, 3, 6, chunkBox);
		this.placeLootBarrel(level, chunkBox, random, 5, 2, 6, Direction.UP, ModLootTables.WATCHTOWER_SUPPLIES);

		// Prisoner cage & archery target on East side
		this.placeBlock(level, Blocks.OAK_FENCE.defaultBlockState(), 11, 2, 3, chunkBox);
		this.placeBlock(level, Blocks.TARGET.defaultBlockState(), 11, 3, 3, chunkBox);
		this.generateBox(level, chunkBox, 12, 2, 4, 14, 4, 6, Blocks.IRON_BARS.defaultBlockState(), Blocks.AIR.defaultBlockState(), false);
		this.generateBox(level, chunkBox, 12, 4, 4, 14, 4, 6, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM), Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM), false);
		this.placeBlock(level, Blocks.HAY_BLOCK.defaultBlockState(), 13, 2, 5, chunkBox);

		// === INNER TWO-STORY STONE & TIMBER KEEP HALL (x=3..13, z=8..14, y=1..15) ===
		// Ground floor masonry shell (y=1..6)
		this.generateBox(level, chunkBox, 3, 1, 8, 13, 6, 14, false, random, MedievalBlocks.WEATHERED_STONE_BRICKS);
		this.generateAirBox(level, chunkBox, 4, 2, 9, 12, 6, 13);
		this.generateBox(level, chunkBox, 4, 1, 9, 12, 1, 13, Blocks.POLISHED_ANDESITE.defaultBlockState(), Blocks.POLISHED_ANDESITE.defaultBlockState(), false);

		// Timber corner & mid structural logs (y=1..11)
		int[] logX = { 3, 8, 13 };
		int[] logZ = { 8, 14 };
		for (int lx : logX) {
			for (int lz : logZ) {
				if (lx == 8 && lz == 8) {
					continue; // Leave front doorway clear
				}
				for (int y = 1; y <= 11; y++) {
					this.placeBlock(level, Blocks.DARK_OAK_LOG.defaultBlockState(), lx, y, lz, chunkBox);
				}
			}
		}

		// Keep main entrance door (x=8, z=8, y=2..3)
		this.generateAirBox(level, chunkBox, 8, 2, 8, 8, 3, 8);
		this.placeDoor(level, chunkBox, 8, 2, 8, Direction.SOUTH, Blocks.DARK_OAK_DOOR);
		this.placeLantern(level, chunkBox, 7, 3, 7, false, false);
		this.placeLantern(level, chunkBox, 9, 3, 7, false, false);

		// Ground floor windows (z=8 flanking door)
		this.placeBlock(level, gateBars, 5, 3, 8, chunkBox);
		this.placeBlock(level, gateBars, 11, 3, 8, chunkBox);

		// Hearth fireplace & stone chimney on South wall (x=7..9, z=14)
		this.generateBox(level, chunkBox, 7, 1, 14, 9, 16, 14, Blocks.COBBLESTONE.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(), false);
		this.generateAirBox(level, chunkBox, 8, 2, 14, 8, 3, 14);
		this.placeLitCampfire(level, chunkBox, 8, 2, 14, false);
		this.placeBlock(level, Blocks.IRON_BARS.defaultBlockState(), 8, 3, 13, chunkBox);

		// Ground floor war/feast table & blacksmith corner
		BlockState topDarkSlab = Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
		BlockState carpet = MedievalBlocks.factionCarpet(this.factionColor);
		for (int x = 6; x <= 10; x++) {
			this.placeBlock(level, topDarkSlab, x, 2, 11, chunkBox);
			this.placeBlock(level, carpet, x, 3, 11, chunkBox);
		}
		this.placeLitCandles(level, chunkBox, 8, 3, 11, Blocks.WHITE_CANDLE, 3);
		this.placeBlock(level, Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING, Direction.EAST), 4, 2, 10, chunkBox);
		this.placeBlock(level, Blocks.BLAST_FURNACE.defaultBlockState().setValue(BlastFurnaceBlock.FACING, Direction.EAST), 4, 2, 11, chunkBox);
		this.placeBlock(level, Blocks.ANVIL.defaultBlockState().setValue(AnvilBlock.FACING, Direction.NORTH), 4, 2, 12, chunkBox);
		this.placeLootBarrel(level, chunkBox, random, 4, 2, 13, Direction.UP, ModLootTables.WATCHTOWER_SUPPLIES);

		// Hanging chandeliers on ground floor
		this.placeBlock(level, Blocks.CHAIN.defaultBlockState(), 6, 6, 11, chunkBox);
		this.placeLantern(level, chunkBox, 6, 5, 11, true, false);
		this.placeBlock(level, Blocks.CHAIN.defaultBlockState(), 10, 6, 11, chunkBox);
		this.placeLantern(level, chunkBox, 10, 5, 11, true, false);

		// === UPPER FLOOR: WARLORD'S CHAMBER (y=7..11) ===
		this.generateBox(level, chunkBox, 3, 7, 8, 13, 11, 14, Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.AIR.defaultBlockState(), false);
		this.generateBox(level, chunkBox, 4, 7, 9, 12, 7, 13, Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.SPRUCE_PLANKS.defaultBlockState(), false);
		// Re-stamp upper timber framing logs and chimney flue
		for (int lx : logX) {
			for (int lz : logZ) {
				for (int y = 7; y <= 11; y++) {
					this.placeBlock(level, Blocks.DARK_OAK_LOG.defaultBlockState(), lx, y, lz, chunkBox);
				}
			}
		}
		for (int y = 7; y <= 16; y++) {
			this.placeBlock(level, Blocks.STONE_BRICKS.defaultBlockState(), 8, y, 14, chunkBox);
		}

		// Interior wooden staircase along East wall (x=12, z=13 -> z=9) + top turn onto Floor 2
		this.generateAirBox(level, chunkBox, 12, 7, 9, 12, 7, 13);
		for (int step = 0; step < 5; step++) {
			this.placeStair(level, chunkBox, 12, 2 + step, 13 - step, Blocks.SPRUCE_STAIRS, Direction.NORTH, Half.BOTTOM);
		}
		this.placeStair(level, chunkBox, 11, 7, 9, Blocks.SPRUCE_STAIRS, Direction.WEST, Half.BOTTOM);
		for (int z = 10; z <= 13; z++) {
			this.placeBlock(level, Blocks.DARK_OAK_FENCE.defaultBlockState(), 11, 8, z, chunkBox);
		}

		// Upper floor windows
		this.placeBlock(level, gateBars, 6, 9, 8, chunkBox);
		this.placeBlock(level, gateBars, 10, 9, 8, chunkBox);

		// Warlord's Chamber furnishings & 2 high-tier Treasury Chests
		this.placeBed(level, chunkBox, 5, 8, 12, Direction.WEST, Blocks.RED_BED);
		this.generateBox(level, chunkBox, 4, 8, 9, 6, 9, 9, Blocks.BOOKSHELF.defaultBlockState(), Blocks.BOOKSHELF.defaultBlockState(), false);
		this.generateBox(level, chunkBox, 6, 8, 10, 9, 8, 12, carpet, carpet, false);
		this.createChest(level, chunkBox, random, 7, 8, 13, ModLootTables.KEEP_TREASURY);
		this.createChest(level, chunkBox, random, 9, 8, 13, ModLootTables.KEEP_TREASURY);
		this.placeLitCandles(level, chunkBox, 8, 8, 13, Blocks.WHITE_CANDLE, 4);
		this.placeBlock(level, Blocks.CHAIN.defaultBlockState(), 8, 13, 11, chunkBox);
		this.placeBlock(level, Blocks.CHAIN.defaultBlockState(), 8, 12, 11, chunkBox);
		this.placeLantern(level, chunkBox, 8, 11, 11, true, false);

		// === PITCHED DARK OAK GABLE ROOF (y=11..15) ===
		for (int step = 0; step < 4; step++) {
			int ry = 11 + step;
			int northZ = 7 + step;
			int southZ = 15 - step;
			for (int x = 2; x <= 14; x++) {
				this.placeStair(level, chunkBox, x, ry, northZ, Blocks.DARK_OAK_STAIRS, Direction.SOUTH, Half.BOTTOM);
				this.placeStair(level, chunkBox, x, ry, southZ, Blocks.DARK_OAK_STAIRS, Direction.NORTH, Half.BOTTOM);
			}
			// Fill gable ends at x=3 and x=13
			for (int z = northZ + 1; z <= southZ - 1; z++) {
				this.placeBlock(level, Blocks.SPRUCE_PLANKS.defaultBlockState(), 3, ry, z, chunkBox);
				this.placeBlock(level, Blocks.SPRUCE_PLANKS.defaultBlockState(), 13, ry, z, chunkBox);
			}
		}
		// Roof ridge beam along z=11
		for (int x = 2; x <= 14; x++) {
			this.placeBlock(level, Blocks.DARK_OAK_PLANKS.defaultBlockState(), x, 14, 11, chunkBox);
			this.placeBlock(
				level,
				Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
				x, 15, 11, chunkBox
			);
		}
		// Chimney cap poking cleanly above roof
		this.placeBlock(level, Blocks.STONE_BRICK_WALL.defaultBlockState(), 8, 16, 14, chunkBox);

		// === BANDIT GARRISON DEFENDERS ===
		this.spawnDefender(level, chunkBox, random, 8, 2, 4, EntityType.PILLAGER, false);
		this.spawnDefender(level, chunkBox, random, 1, 5, 1, EntityType.PILLAGER, false);
		this.spawnDefender(level, chunkBox, random, 15, 5, 1, EntityType.PILLAGER, false);
		this.spawnDefender(level, chunkBox, random, 8, 2, 10, EntityType.VINDICATOR, false);
		this.spawnDefender(level, chunkBox, random, 8, 8, 11, EntityType.VINDICATOR, false);
	}
}

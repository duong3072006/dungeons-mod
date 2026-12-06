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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

public class WatchtowerPiece extends MedievalStructurePiece {
	private final int factionColor;
	private final boolean weatheredTop;

	public WatchtowerPiece(RandomSource random, int x, int y, int z) {
		super(ModStructurePieces.WATCHTOWER, 0, new BoundingBox(x, y, z, x + 10, y + 25, z + 10));
		this.setOrientation(getRandomHorizontalDirection(random));
		this.factionColor = random.nextInt(5);
		this.weatheredTop = random.nextFloat() < 0.25f;
	}

	public WatchtowerPiece(CompoundTag tag) {
		super(ModStructurePieces.WATCHTOWER, tag);
		this.factionColor = tag.getInt("FactionColor");
		this.weatheredTop = tag.getBoolean("WeatheredTop");
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		tag.putInt("FactionColor", this.factionColor);
		tag.putBoolean("WeatheredTop", this.weatheredTop);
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
		// Clear interior & exterior envelope cleanly
		this.generateAirBox(level, chunkBox, 0, 1, 0, 10, 25, 10);

		// Deep cobblestone/stone-brick foundation adapting to uneven hills
		this.fillFoundation(level, chunkBox, 1, 9, 1, 9, 0, Blocks.COBBLESTONE.defaultBlockState());
		int[][] buttresses = {
			{ 0, 1 }, { 0, 9 }, { 10, 1 }, { 10, 9 },
			{ 1, 0 }, { 9, 0 }, { 1, 10 }, { 9, 10 }
		};
		for (int[] b : buttresses) {
			this.fillColumnDown(level, Blocks.STONE_BRICKS.defaultBlockState(), b[0], 0, b[1], chunkBox);
		}
		for (int x = 4; x <= 6; x++) {
			this.fillColumnDown(level, Blocks.COBBLESTONE.defaultBlockState(), x, 0, 0, chunkBox);
		}

		// Main hollow tower shaft (x=1..9, z=1..9, y=1..17)
		this.generateBox(level, chunkBox, 1, 1, 1, 9, 17, 9, false, random, MedievalBlocks.WEATHERED_STONE_BRICKS);

		// Solid reinforced corners & exterior stone stringcourse bands
		for (int y = 1; y <= 17; y++) {
			BlockState corner = (y % 6 == 0) ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState();
			this.placeBlock(level, corner, 1, y, 1, chunkBox);
			this.placeBlock(level, corner, 9, y, 1, chunkBox);
			this.placeBlock(level, corner, 1, y, 9, chunkBox);
			this.placeBlock(level, corner, 9, y, 9, chunkBox);
		}

		// Corner exterior buttresses (y=1..5, capped with sloping stairs at y=6)
		for (int[] b : buttresses) {
			for (int y = 1; y <= 5; y++) {
				this.placeBlock(level, MedievalBlocks.weatheredStone(random), b[0], y, b[1], chunkBox);
			}
		}
		this.placeStair(level, chunkBox, 0, 6, 1, Blocks.STONE_BRICK_STAIRS, Direction.EAST, Half.BOTTOM);
		this.placeStair(level, chunkBox, 0, 6, 9, Blocks.STONE_BRICK_STAIRS, Direction.EAST, Half.BOTTOM);
		this.placeStair(level, chunkBox, 10, 6, 1, Blocks.STONE_BRICK_STAIRS, Direction.WEST, Half.BOTTOM);
		this.placeStair(level, chunkBox, 10, 6, 9, Blocks.STONE_BRICK_STAIRS, Direction.WEST, Half.BOTTOM);
		this.placeStair(level, chunkBox, 1, 6, 0, Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, Half.BOTTOM);
		this.placeStair(level, chunkBox, 9, 6, 0, Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, Half.BOTTOM);
		this.placeStair(level, chunkBox, 1, 6, 10, Blocks.STONE_BRICK_STAIRS, Direction.NORTH, Half.BOTTOM);
		this.placeStair(level, chunkBox, 9, 6, 10, Blocks.STONE_BRICK_STAIRS, Direction.NORTH, Half.BOTTOM);

		// Interior corner timber posts
		for (int y = 2; y <= 17; y++) {
			this.placeBlock(level, Blocks.DARK_OAK_LOG.defaultBlockState(), 2, y, 2, chunkBox);
			this.placeBlock(level, Blocks.DARK_OAK_LOG.defaultBlockState(), 8, y, 2, chunkBox);
			this.placeBlock(level, Blocks.DARK_OAK_LOG.defaultBlockState(), 2, y, 8, chunkBox);
			this.placeBlock(level, Blocks.DARK_OAK_LOG.defaultBlockState(), 8, y, 8, chunkBox);
		}

		// === FLOOR 1: GUARDROOM (y=1..5) ===
		this.generateBox(level, chunkBox, 2, 1, 2, 8, 1, 8, Blocks.POLISHED_ANDESITE.defaultBlockState(), Blocks.POLISHED_ANDESITE.defaultBlockState(), false);
		this.generateBox(level, chunkBox, 4, 1, 4, 6, 1, 6, Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.SPRUCE_PLANKS.defaultBlockState(), false);

		// Front arched entrance (z=1, centered x=5)
		this.generateAirBox(level, chunkBox, 5, 2, 1, 5, 4, 1);
		this.placeDoor(level, chunkBox, 5, 2, 1, Direction.SOUTH, Blocks.DARK_OAK_DOOR);
		this.placeStair(level, chunkBox, 4, 1, 0, Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, Half.BOTTOM);
		this.placeStair(level, chunkBox, 5, 1, 0, Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, Half.BOTTOM);
		this.placeStair(level, chunkBox, 6, 1, 0, Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, Half.BOTTOM);
		this.placeBlock(level, Blocks.STONE_BRICK_WALL.defaultBlockState(), 3, 2, 0, chunkBox);
		this.placeBlock(level, Blocks.STONE_BRICK_WALL.defaultBlockState(), 7, 2, 0, chunkBox);
		this.placeLantern(level, chunkBox, 3, 3, 0, false, false);
		this.placeLantern(level, chunkBox, 7, 3, 0, false, false);
		this.placeStair(level, chunkBox, 4, 4, 0, Blocks.STONE_BRICK_STAIRS, Direction.EAST, Half.TOP);
		this.placeBlock(level, Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), 5, 5, 0, chunkBox);
		this.placeStair(level, chunkBox, 6, 4, 0, Blocks.STONE_BRICK_STAIRS, Direction.WEST, Half.TOP);

		// Ground floor arrow slits (East/West/South)
		this.placeArrowSlit(level, chunkBox, 1, 3, 5, false);
		this.placeArrowSlit(level, chunkBox, 9, 3, 5, false);
		this.placeArrowSlit(level, chunkBox, 5, 3, 9, true);

		// Guardroom furnishings
		this.placeBlock(level, Blocks.CRAFTING_TABLE.defaultBlockState(), 2, 2, 3, chunkBox);
		this.placeBlock(level, Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING, Direction.EAST), 2, 2, 4, chunkBox);
		this.placeBlock(level, Blocks.ANVIL.defaultBlockState().setValue(AnvilBlock.FACING, Direction.SOUTH), 2, 2, 5, chunkBox);
		this.placeLootBarrel(level, chunkBox, random, 2, 2, 7, Direction.UP, ModLootTables.WATCHTOWER_SUPPLIES);
		this.placeBlock(level, Blocks.BARREL.defaultBlockState(), 3, 2, 7, chunkBox);
		this.placeBlock(level, Blocks.CHAIN.defaultBlockState(), 5, 5, 5, chunkBox);
		this.placeLantern(level, chunkBox, 5, 4, 5, true, false);

		// === FLOOR 2: BARRACKS (y=6..11) ===
		this.generateBox(level, chunkBox, 2, 6, 2, 8, 6, 8, Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.SPRUCE_PLANKS.defaultBlockState(), false);
		// Staircase from Floor 1 -> Floor 2 along East wall (x=8, z=2..6)
		this.generateAirBox(level, chunkBox, 8, 6, 2, 8, 6, 5);
		for (int step = 0; step < 5; step++) {
			this.placeStair(level, chunkBox, 8, 2 + step, 2 + step, Blocks.SPRUCE_STAIRS, Direction.SOUTH, Half.BOTTOM);
		}
		for (int z = 2; z <= 5; z++) {
			this.placeBlock(level, Blocks.SPRUCE_FENCE.defaultBlockState(), 7, 7, z, chunkBox);
		}

		// Floor 2 arrow slits on all 4 sides
		this.placeArrowSlit(level, chunkBox, 5, 8, 1, true);
		this.placeArrowSlit(level, chunkBox, 5, 8, 9, true);
		this.placeArrowSlit(level, chunkBox, 1, 8, 5, false);
		this.placeArrowSlit(level, chunkBox, 9, 8, 5, false);

		// Barracks interior
		this.placeBed(level, chunkBox, 3, 7, 3, Direction.WEST, Blocks.RED_BED);
		this.placeBed(level, chunkBox, 3, 7, 6, Direction.WEST, Blocks.BLUE_BED);
		this.generateBox(level, chunkBox, 3, 7, 2, 6, 8, 2, Blocks.BOOKSHELF.defaultBlockState(), Blocks.BOOKSHELF.defaultBlockState(), false);
		this.generateBox(level, chunkBox, 4, 7, 4, 6, 7, 6, MedievalBlocks.factionCarpet(this.factionColor), MedievalBlocks.factionCarpet(this.factionColor), false);
		this.createChest(level, chunkBox, random, 2, 7, 5, ModLootTables.WATCHTOWER_SUPPLIES);
		this.placeBlock(level, Blocks.CHAIN.defaultBlockState(), 5, 11, 5, chunkBox);
		this.placeLantern(level, chunkBox, 5, 10, 5, true, false);
		this.spawnDefender(level, chunkBox, random, 5, 7, 5, EntityType.SKELETON, true);

		// === FLOOR 3: CAPTAIN'S ARMORY (y=12..17) ===
		this.generateBox(level, chunkBox, 2, 12, 2, 8, 12, 8, Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.SPRUCE_PLANKS.defaultBlockState(), false);
		// Staircase from Floor 2 -> Floor 3 along South wall (z=8, x=7..2)
		this.generateAirBox(level, chunkBox, 3, 12, 8, 7, 12, 8);
		for (int step = 0; step < 6; step++) {
			this.placeStair(level, chunkBox, 7 - step, 7 + step, 8, Blocks.SPRUCE_STAIRS, Direction.WEST, Half.BOTTOM);
		}
		for (int x = 3; x <= 7; x++) {
			this.placeBlock(level, Blocks.SPRUCE_FENCE.defaultBlockState(), x, 13, 7, chunkBox);
		}

		// Mullioned upper windows
		this.placeWideWindow(level, chunkBox, 5, 14, 1, true);
		this.placeWideWindow(level, chunkBox, 5, 14, 9, true);
		this.placeWideWindow(level, chunkBox, 1, 14, 5, false);
		this.placeWideWindow(level, chunkBox, 9, 14, 5, false);

		// Captain's Armory interior
		this.placeBlock(level, Blocks.CARTOGRAPHY_TABLE.defaultBlockState(), 5, 13, 5, chunkBox);
		this.placeBlock(level, Blocks.FLETCHING_TABLE.defaultBlockState(), 6, 13, 5, chunkBox);
		this.placeBlock(level, Blocks.SMITHING_TABLE.defaultBlockState(), 8, 13, 5, chunkBox);
		this.placeBlock(level, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.SOUTH), 5, 13, 2, chunkBox);
		this.createChest(level, chunkBox, random, 3, 13, 2, ModLootTables.WATCHTOWER_ARMORY);
		this.placeLootBarrel(level, chunkBox, random, 7, 13, 2, Direction.UP, ModLootTables.WATCHTOWER_SUPPLIES);
		this.placeBlock(level, Blocks.CHAIN.defaultBlockState(), 5, 17, 5, chunkBox);
		this.placeLantern(level, chunkBox, 5, 16, 5, true, false);
		this.spawnDefender(level, chunkBox, random, 6, 13, 6, EntityType.PILLAGER, false);

		// === ROOF: OVERHANGING MACHICOLATIONS & BATTLEMENTS (y=17..25) ===
		for (int i = 0; i <= 10; i++) {
			this.placeStair(level, chunkBox, i, 17, 0, Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, Half.TOP);
			this.placeStair(level, chunkBox, i, 17, 10, Blocks.STONE_BRICK_STAIRS, Direction.NORTH, Half.TOP);
			this.placeStair(level, chunkBox, 0, 17, i, Blocks.STONE_BRICK_STAIRS, Direction.EAST, Half.TOP);
			this.placeStair(level, chunkBox, 10, 17, i, Blocks.STONE_BRICK_STAIRS, Direction.WEST, Half.TOP);
		}

		// Battlement stone deck (y=18)
		this.generateBox(level, chunkBox, 0, 18, 0, 10, 18, 10, false, random, MedievalBlocks.WEATHERED_STONE_BRICKS);
		this.generateBox(level, chunkBox, 1, 18, 1, 9, 18, 9, Blocks.STONE_BRICKS.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState(), false);

		// Staircase from Floor 3 -> Roof along West wall (x=2, z=7..2)
		this.generateAirBox(level, chunkBox, 2, 18, 3, 2, 18, 7);
		for (int step = 0; step < 6; step++) {
			this.placeStair(level, chunkBox, 2, 13 + step, 7 - step, Blocks.SPRUCE_STAIRS, Direction.NORTH, Half.BOTTOM);
		}
		for (int z = 3; z <= 7; z++) {
			this.placeBlock(level, Blocks.STONE_BRICK_WALL.defaultBlockState(), 3, 19, z, chunkBox);
		}

		// Parapet wall & merlon crenellations
		BlockState slabBottom = Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
		for (int i = 0; i <= 10; i++) {
			this.placeParapetBlock(level, chunkBox, random, i, 0, i % 2 == 0, slabBottom);
			this.placeParapetBlock(level, chunkBox, random, i, 10, i % 2 == 0, slabBottom);
			this.placeParapetBlock(level, chunkBox, random, 0, i, i % 2 == 0, slabBottom);
			this.placeParapetBlock(level, chunkBox, random, 10, i, i % 2 == 0, slabBottom);
		}

		// Corner watch lanterns
		this.placeLantern(level, chunkBox, 0, 21, 0, false, false);
		this.placeLantern(level, chunkBox, 10, 21, 0, false, false);
		this.placeLantern(level, chunkBox, 0, 21, 10, false, false);
		this.placeLantern(level, chunkBox, 10, 21, 10, false, false);

		// Signal fire brazier in roof center
		this.placeLitCampfire(level, chunkBox, 5, 19, 5, false);
		this.placeStair(level, chunkBox, 5, 19, 4, Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, Half.BOTTOM);
		this.placeStair(level, chunkBox, 5, 19, 6, Blocks.STONE_BRICK_STAIRS, Direction.NORTH, Half.BOTTOM);
		this.placeStair(level, chunkBox, 4, 19, 5, Blocks.STONE_BRICK_STAIRS, Direction.EAST, Half.BOTTOM);
		this.placeStair(level, chunkBox, 6, 19, 5, Blocks.STONE_BRICK_STAIRS, Direction.WEST, Half.BOTTOM);

		// Faction flag pole on NE corner of roof
		for (int y = 19; y <= 24; y++) {
			this.placeBlock(level, Blocks.OAK_FENCE.defaultBlockState(), 9, y, 1, chunkBox);
		}
		BlockState wool = MedievalBlocks.factionWool(this.factionColor);
		this.placeBlock(level, wool, 8, 24, 1, chunkBox);
		this.placeBlock(level, wool, 7, 24, 1, chunkBox);
		this.placeBlock(level, wool, 8, 23, 1, chunkBox);
		this.placeBlock(level, Blocks.WHITE_WOOL.defaultBlockState(), 7, 23, 1, chunkBox);

		// Roof sentry lookout
		this.spawnDefender(level, chunkBox, random, 7, 19, 7, EntityType.SKELETON, true);
	}

	private void placeParapetBlock(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		int x,
		int z,
		boolean merlon,
		BlockState slab
	) {
		if (this.weatheredTop && random.nextFloat() < 0.14f) {
			return;
		}
		this.placeBlock(level, MedievalBlocks.weatheredStone(random), x, 19, z, chunkBox);
		if (merlon) {
			if (!this.weatheredTop || random.nextFloat() > 0.25f) {
				this.placeBlock(level, MedievalBlocks.weatheredStone(random), x, 20, z, chunkBox);
				this.placeBlock(level, slab, x, 21, z, chunkBox);
			}
		}
	}

	private void placeArrowSlit(WorldGenLevel level, BoundingBox chunkBox, int x, int y, int z, boolean alongX) {
		BlockState bars = alongX
			? Blocks.IRON_BARS.defaultBlockState().setValue(IronBarsBlock.EAST, true).setValue(IronBarsBlock.WEST, true)
			: Blocks.IRON_BARS.defaultBlockState().setValue(IronBarsBlock.NORTH, true).setValue(IronBarsBlock.SOUTH, true);
		this.placeBlock(level, bars, x, y, z, chunkBox);
		this.placeBlock(level, bars, x, y + 1, z, chunkBox);
	}

	private void placeWideWindow(WorldGenLevel level, BoundingBox chunkBox, int centerX, int y, int centerZ, boolean alongX) {
		BlockState bars = alongX
			? Blocks.IRON_BARS.defaultBlockState().setValue(IronBarsBlock.EAST, true).setValue(IronBarsBlock.WEST, true)
			: Blocks.IRON_BARS.defaultBlockState().setValue(IronBarsBlock.NORTH, true).setValue(IronBarsBlock.SOUTH, true);
		for (int offset = -1; offset <= 1; offset++) {
			int wx = alongX ? centerX + offset : centerX;
			int wz = alongX ? centerZ : centerZ + offset;
			this.placeBlock(level, bars, wx, y, wz, chunkBox);
			this.placeBlock(level, bars, wx, y + 1, wz, chunkBox);
		}
	}
}


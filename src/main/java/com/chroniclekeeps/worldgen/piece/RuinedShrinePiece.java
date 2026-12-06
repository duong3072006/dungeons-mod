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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

public class RuinedShrinePiece extends MedievalStructurePiece {
	private final int[] pillarHeights;
	private final boolean skeletonSpawner;

	public RuinedShrinePiece(RandomSource random, int x, int y, int z) {
		super(ModStructurePieces.RUINED_SHRINE, 0, new BoundingBox(x, y, z, x + 12, y + 18, z + 12));
		this.setOrientation(getRandomHorizontalDirection(random));
		this.pillarHeights = new int[] {
			4 + random.nextInt(5),
			4 + random.nextInt(5),
			4 + random.nextInt(5),
			4 + random.nextInt(5)
		};
		this.skeletonSpawner = random.nextBoolean();
	}

	public RuinedShrinePiece(CompoundTag tag) {
		super(ModStructurePieces.RUINED_SHRINE, tag);
		int[] saved = tag.getIntArray("PillarHeights");
		this.pillarHeights = (saved.length == 4) ? saved : new int[] { 6, 5, 7, 5 };
		this.skeletonSpawner = tag.getBoolean("SkeletonSpawner");
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		tag.putIntArray("PillarHeights", this.pillarHeights);
		tag.putBoolean("SkeletonSpawner", this.skeletonSpawner);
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
		// Clear above-ground sanctuary footprint (y=7..18)
		this.generateAirBox(level, chunkBox, 0, 7, 0, 12, 18, 12);

		// === SUBTERRANEAN RELIC VAULT (y=0..6, x=2..10, z=2..10) ===
		this.generateBox(level, chunkBox, 2, 0, 2, 10, 6, 10, false, random, MedievalBlocks.CRYPT_DEEPSLATE);
		this.generateAirBox(level, chunkBox, 3, 1, 3, 9, 5, 9);

		// Anchor outer courtyard foundation downward so terrace never floats on hills
		for (int x = 0; x <= 12; x++) {
			for (int z = 0; z <= 12; z++) {
				if (x < 2 || x > 10 || z < 2 || z > 10) {
					this.fillColumnDown(level, Blocks.MOSSY_COBBLESTONE.defaultBlockState(), x, 5, z, chunkBox);
				} else {
					this.fillColumnDown(level, Blocks.COBBLED_DEEPSLATE.defaultBlockState(), x, -1, z, chunkBox);
				}
			}
		}

		// Vault floor & ceiling vaulted ribs
		this.generateBox(level, chunkBox, 3, 0, 3, 9, 0, 9, Blocks.POLISHED_DEEPSLATE.defaultBlockState(), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), false);
		for (int z = 3; z <= 9; z++) {
			this.placeStair(level, chunkBox, 3, 5, z, Blocks.DEEPSLATE_BRICK_STAIRS, Direction.WEST, Half.TOP);
			this.placeStair(level, chunkBox, 9, 5, z, Blocks.DEEPSLATE_BRICK_STAIRS, Direction.EAST, Half.TOP);
		}
		// Vault crystal & bone ritual niches
		this.placeBlock(level, Blocks.AMETHYST_BLOCK.defaultBlockState(), 3, 1, 5, chunkBox);
		this.placeBlock(level, Blocks.AMETHYST_CLUSTER.defaultBlockState(), 3, 2, 5, chunkBox);
		this.placeBlock(level, Blocks.AMETHYST_BLOCK.defaultBlockState(), 9, 1, 5, chunkBox);
		this.placeBlock(level, Blocks.AMETHYST_CLUSTER.defaultBlockState(), 9, 2, 5, chunkBox);
		this.placeBlock(level, Blocks.BONE_BLOCK.defaultBlockState(), 3, 1, 7, chunkBox);
		this.placeBlock(level, Blocks.BONE_BLOCK.defaultBlockState(), 9, 1, 7, chunkBox);

		// Spawner pedestal in vault center
		this.placeBlock(level, Blocks.CHISELED_DEEPSLATE.defaultBlockState(), 6, 1, 6, chunkBox);
		this.placeSpawner(level, chunkBox, random, 6, 2, 6, this.skeletonSpawner ? EntityType.SKELETON : EntityType.ZOMBIE);

		// Hanging soul lanterns & cobwebs
		this.placeBlock(level, Blocks.CHAIN.defaultBlockState(), 4, 5, 4, chunkBox);
		this.placeLantern(level, chunkBox, 4, 4, 4, true, true);
		this.placeBlock(level, Blocks.CHAIN.defaultBlockState(), 8, 5, 4, chunkBox);
		this.placeLantern(level, chunkBox, 8, 4, 4, true, true);
		this.placeBlock(level, Blocks.COBWEB.defaultBlockState(), 3, 4, 3, chunkBox);
		this.placeBlock(level, Blocks.COBWEB.defaultBlockState(), 9, 4, 3, chunkBox);
		this.placeBlock(level, Blocks.COBWEB.defaultBlockState(), 3, 4, 9, chunkBox);

		// Relic altar & treasure chest at North end of vault (z=3)
		this.placeBlock(level, Blocks.GILDED_BLACKSTONE.defaultBlockState(), 5, 1, 3, chunkBox);
		this.placeBlock(level, Blocks.GILDED_BLACKSTONE.defaultBlockState(), 7, 1, 3, chunkBox);
		this.placeLitCandles(level, chunkBox, 5, 2, 3, Blocks.PURPLE_CANDLE, 3);
		this.placeLitCandles(level, chunkBox, 7, 2, 3, Blocks.PURPLE_CANDLE, 2);
		this.createChest(level, chunkBox, random, 6, 1, 3, ModLootTables.SHRINE_RELICS);
		this.placeLootBarrel(level, chunkBox, random, 4, 1, 3, Direction.UP, ModLootTables.WATCHTOWER_SUPPLIES);

		// === SURFACE RUINED SANCTUARY COURTYARD (y=6..18) ===
		this.generateBox(level, chunkBox, 0, 6, 0, 12, 6, 12, false, random, MedievalBlocks.HEAVY_RUIN_STONE);

		// Hidden trapdoor hatch & ladder shaft behind altar descending into vault (x=6, z=9)
		this.generateAirBox(level, chunkBox, 6, 1, 9, 6, 6, 9);
		for (int y = 1; y <= 5; y++) {
			this.placeBlock(level, Blocks.LADDER.defaultBlockState(), 6, y, 9, chunkBox);
		}
		this.placeBlock(
			level,
			Blocks.SPRUCE_TRAPDOOR.defaultBlockState()
				.setValue(TrapDoorBlock.FACING, Direction.NORTH)
				.setValue(TrapDoorBlock.HALF, Half.TOP)
				.setValue(TrapDoorBlock.OPEN, false),
			6, 6, 9, chunkBox
		);

		// Raised central sanctuary dais (x=4..8, z=4..8, y=7)
		for (int x = 4; x <= 8; x++) {
			for (int z = 4; z <= 8; z++) {
				BlockState state = (x == 6 && z == 6)
					? Blocks.CHISELED_STONE_BRICKS.defaultBlockState()
					: MedievalBlocks.weatheredStone(random);
				this.placeBlock(level, state, x, 7, z, chunkBox);
			}
		}
		// Altar steps around dais (leave (6, 7, 9) open so hidden vault trapdoor at (6, 6, 9) stays accessible)
		for (int i = 5; i <= 7; i++) {
			this.placeStair(level, chunkBox, i, 7, 3, Blocks.MOSSY_STONE_BRICK_STAIRS, Direction.SOUTH, Half.BOTTOM);
			if (i != 6) {
				this.placeStair(level, chunkBox, i, 7, 9, Blocks.MOSSY_STONE_BRICK_STAIRS, Direction.NORTH, Half.BOTTOM);
			}
			this.placeStair(level, chunkBox, 3, 7, i, Blocks.MOSSY_STONE_BRICK_STAIRS, Direction.EAST, Half.BOTTOM);
			this.placeStair(level, chunkBox, 9, 7, i, Blocks.MOSSY_STONE_BRICK_STAIRS, Direction.WEST, Half.BOTTOM);
		}

		// Central glowing shrine altar
		this.placeBlock(level, Blocks.GILDED_BLACKSTONE.defaultBlockState(), 6, 8, 6, chunkBox);
		this.placeLantern(level, chunkBox, 6, 9, 6, false, true);
		this.placeStair(level, chunkBox, 6, 8, 5, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.SOUTH, Half.BOTTOM);
		this.placeStair(level, chunkBox, 6, 8, 7, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.NORTH, Half.BOTTOM);
		this.placeStair(level, chunkBox, 5, 8, 6, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.EAST, Half.BOTTOM);
		this.placeStair(level, chunkBox, 7, 8, 6, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.WEST, Half.BOTTOM);
		this.placeLitCandles(level, chunkBox, 4, 8, 4, Blocks.WHITE_CANDLE, 2);
		this.placeLitCandles(level, chunkBox, 8, 8, 4, Blocks.WHITE_CANDLE, 3);
		this.placeLitCandles(level, chunkBox, 4, 8, 8, Blocks.WHITE_CANDLE, 2);
		this.placeLitCandles(level, chunkBox, 8, 8, 8, Blocks.WHITE_CANDLE, 1);

		// 4 Broken fluted sanctuary columns with procedural ruin heights & vines
		int[][] columns = { { 2, 2 }, { 10, 2 }, { 2, 10 }, { 10, 10 } };
		for (int i = 0; i < 4; i++) {
			int cx = columns[i][0];
			int cz = columns[i][1];
			int h = this.pillarHeights[i];
			this.placeBlock(level, Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), cx, 7, cz, chunkBox);
			for (int dy = 1; dy < h; dy++) {
				this.placeBlock(level, MedievalBlocks.weatheredStone(random), cx, 7 + dy, cz, chunkBox);
			}
			this.placeBlock(
				level,
				(random.nextBoolean() ? Blocks.MOSSY_STONE_BRICK_SLAB : Blocks.MOSSY_STONE_BRICK_WALL).defaultBlockState(),
				cx, 7 + h, cz, chunkBox
			);
			// Drape hanging vines down one face of the column
			if (h >= 5) {
				BlockState vine = Blocks.VINE.defaultBlockState().setValue(VineBlock.SOUTH, true);
				for (int dy = 2; dy <= h - 1; dy++) {
					this.maybeGenerateBlock(level, chunkBox, random, 0.7f, cx, 7 + dy, cz - 1, vine);
				}
			}
		}

		// Ruined low perimeter wall with eroded openings
		for (int i = 1; i <= 11; i++) {
			if (i < 4 || i > 8) {
				this.placeRuinedWallSegment(level, chunkBox, random, i, 0);
				this.placeRuinedWallSegment(level, chunkBox, random, i, 12);
				this.placeRuinedWallSegment(level, chunkBox, random, 0, i);
				this.placeRuinedWallSegment(level, chunkBox, random, 12, i);
			}
		}

		// Grand ruined North entry archway (z=0, x=4..8)
		for (int y = 7; y <= 10; y++) {
			this.placeBlock(level, MedievalBlocks.weatheredStone(random), 4, y, 0, chunkBox);
			this.placeBlock(level, MedievalBlocks.weatheredStone(random), 8, y, 0, chunkBox);
		}
		this.placeStair(level, chunkBox, 5, 10, 0, Blocks.MOSSY_STONE_BRICK_STAIRS, Direction.WEST, Half.TOP);
		this.placeStair(level, chunkBox, 7, 10, 0, Blocks.MOSSY_STONE_BRICK_STAIRS, Direction.EAST, Half.TOP);
		this.placeBlock(level, Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), 5, 11, 0, chunkBox);
		this.placeBlock(level, Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 6, 11, 0, chunkBox);
		this.placeBlock(level, Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM), 7, 11, 0, chunkBox);

		// Scatter moss carpets on courtyard stones
		for (int x = 1; x <= 11; x++) {
			for (int z = 1; z <= 11; z++) {
				if ((x < 4 || x > 8 || z < 4 || z > 8) && !(x == 6 && z == 9) && random.nextFloat() < 0.16f) {
					if (this.getBlock(level, x, 7, z, chunkBox).isAir()) {
						this.placeBlock(level, Blocks.MOSS_CARPET.defaultBlockState(), x, 7, z, chunkBox);
					}
				}
			}
		}

		// Undead guardian patrolling the courtyard
		this.spawnDefender(level, chunkBox, random, 6, 7, 2, EntityType.SKELETON, true);
	}

	private void placeRuinedWallSegment(WorldGenLevel level, BoundingBox chunkBox, RandomSource random, int x, int z) {
		float roll = random.nextFloat();
		if (roll < 0.25f) {
			return;
		}
		this.placeBlock(level, MedievalBlocks.weatheredStone(random), x, 7, z, chunkBox);
		if (roll > 0.55f) {
			this.placeBlock(level, Blocks.MOSSY_STONE_BRICK_WALL.defaultBlockState(), x, 8, z, chunkBox);
		}
	}
}

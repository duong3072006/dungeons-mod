package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.registry.ModStructurePieces;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Piece 2 of Temple of Sand: Upper Citadel Courtyard (Spawn 1 octagonal gold dais, End-Stone/Birch
 * mosaic grid floor, Twin Front Flanking Tapestry Guard Towers with red-orange-yellow diamond
 * inlays, NPC Zone 5-pedestal crescent, LeaderBord 3-tier podiums beneath a lush hanging-garden
 * pergola, and ornamental citrus cypress spires).
 */
public class TempleCourtyardPiece extends TemplePieceBase {
	public TempleCourtyardPiece(int x, int baseY, int z) {
		// Width 41 (x..x+40, center localX=20), Height 54 (baseY-4..baseY+49; plateau floor at localY=18), Depth 21 (z..z+20)
		super(ModStructurePieces.TEMPLE_COURTYARD, 1, new BoundingBox(x, baseY - 4, z, x + 40, baseY + 49, z + 20));
	}

	public TempleCourtyardPiece(CompoundTag tag) {
		super(ModStructurePieces.TEMPLE_COURTYARD, tag);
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
		// Clear courtyard airspace above plateau (y=19..53)
		this.generateAirBox(level, chunkBox, 0, 19, 0, 40, 53, 20);

		// Solid fortified sandstone plateau & downward cliff foundation (y=0..18)
		this.fillFoundation(level, chunkBox, 0, 40, 0, 20, 0, Blocks.SANDSTONE.defaultBlockState());
		this.generateBox(level, chunkBox, 0, 1, 0, 40, 17, 20, false, random, DESERT_MASONRY);

		// Signature Spawn 1 courtyard mosaic grid floor (smooth sandstone + end_stone + birch_planks)
		this.placeCourtyardGridFloor(level, chunkBox, random, 0, 40, 0, 20, 18);

		// === PERIMETER CRENELLATED FORTIFICATION WALLS ===
		// Front parapet at z=0 (leaving x=13..27 open for the grand stairs!)
		for (int x = 0; x <= 40; x++) {
			if (x < 13 || x > 27) {
				this.placeBlock(level, texturedSandstone(random), x, 19, 0, chunkBox);
				if (x % 2 == 0) {
					this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), x, 20, 0, chunkBox);
				}
			}
		}
		// Side fortification walls at x=0 and x=40 with arched passages at z=11..15 into Market & Town!
		for (int z = 0; z <= 20; z++) {
			boolean archOpening = (z >= 11 && z <= 15);
			for (int y = 19; y <= 23; y++) {
				if (archOpening && y <= 22) {
					continue;
				}
				this.placeBlock(level, texturedSandstone(random), 0, y, z, chunkBox);
				this.placeBlock(level, texturedSandstone(random), 40, y, z, chunkBox);
			}
			if (z % 2 == 0) {
				this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 0, 24, z, chunkBox);
				this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 40, 24, z, chunkBox);
			}
		}
		// Acacia/red-sandstone arch accents framing the side courtyard passages (matching Screenshot 4/6)
		this.placeStair(level, chunkBox, 0, 22, 11, Blocks.ACACIA_STAIRS, Direction.SOUTH, Half.TOP);
		this.placeStair(level, chunkBox, 0, 22, 15, Blocks.ACACIA_STAIRS, Direction.NORTH, Half.TOP);
		this.placeStair(level, chunkBox, 40, 22, 11, Blocks.ACACIA_STAIRS, Direction.SOUTH, Half.TOP);
		this.placeStair(level, chunkBox, 40, 22, 15, Blocks.ACACIA_STAIRS, Direction.NORTH, Half.TOP);

		// === TWIN FRONT FLANKING TAPESTRY GUARD TOWERS (Iconic front silhouette of Temple of Sand!) ===
		// West Front Tower (x=2..10, z=1..9, y=18..41, flag to y=47)
		this.buildTapestryTower(level, chunkBox, random, 2, 18, 1, 9, 23, true, false, true, false);
		// Open ground doorway into West Tower from courtyard side
		this.generateAirBox(level, chunkBox, 10, 19, 5, 10, 21, 5);

		// East Front Tower (x=30..38, z=1..9, y=18..41, flag to y=47)
		this.buildTapestryTower(level, chunkBox, random, 30, 18, 1, 9, 23, true, false, false, true);
		// Open ground doorway into East Tower from courtyard side
		this.generateAirBox(level, chunkBox, 30, 19, 5, 30, 21, 5);

		// === SPAWN 1 CENTRAL OCTAGONAL GOLD DAIS (centered at x=20, z=10, y=18..21) ===
		BlockState sandSlab = Blocks.SMOOTH_SANDSTONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
		for (int dx = -4; dx <= 4; dx++) {
			for (int dz = -4; dz <= 4; dz++) {
				int manhattan = Math.abs(dx) + Math.abs(dz);
				if (manhattan <= 6) {
					BlockState base = (Math.abs(dx) <= 1 && Math.abs(dz) <= 1)
						? Blocks.CUT_SANDSTONE.defaultBlockState()
						: Blocks.SMOOTH_SANDSTONE.defaultBlockState();
					this.placeBlock(level, base, 20 + dx, 18, 10 + dz, chunkBox);
					if (manhattan == 6) {
						this.placeBlock(level, sandSlab, 20 + dx, 19, 10 + dz, chunkBox);
					}
				}
			}
		}
		// Gold centerpiece + 4 paired stepped corner pedestals
		this.placeBlock(level, Blocks.GOLD_BLOCK.defaultBlockState(), 20, 18, 10, chunkBox);
		this.placeBlock(level, Blocks.SMOOTH_SANDSTONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM), 20, 19, 10, chunkBox);
		int[][] daisPiers = { { 17, 7 }, { 23, 7 }, { 17, 13 }, { 23, 13 } };
		for (int[] p : daisPiers) {
			this.placeBlock(level, Blocks.CHISELED_SANDSTONE.defaultBlockState(), p[0], 19, p[1], chunkBox);
			this.placeBlock(level, Blocks.SANDSTONE_WALL.defaultBlockState(), p[0], 20, p[1], chunkBox);
			this.placeLantern(level, chunkBox, p[0], 21, p[1], false, false);
		}

		// === NPC ZONE: CRESCENT OF 5 STEPPED SANDSTONE PEDESTALS IN FRONT OF TEMPLE PORTAL ===
		int[][] npcPedestals = { { 13, 18 }, { 16, 19 }, { 20, 19 }, { 24, 19 }, { 27, 18 } };
		for (int[] p : npcPedestals) {
			int px = p[0];
			int pz = p[1];
			this.placeBlock(level, Blocks.CHISELED_SANDSTONE.defaultBlockState(), px, 19, pz, chunkBox);
			this.placeBlock(level, Blocks.GOLD_BLOCK.defaultBlockState(), px, 18, pz, chunkBox);
			this.placeStair(level, chunkBox, px, 19, pz - 1, Blocks.SANDSTONE_STAIRS, Direction.SOUTH, Half.BOTTOM);
		}

		// === LEADERBORD ZONE & OVERHEAD HANGING-GARDEN PERGOLA (West side: x=2..7, z=12..19) ===
		// 3 tiered sandstone podiums (Rank 1, 2, 3)
		this.placeLeaderboardPodium(level, chunkBox, 3, 19, 13, 1);
		this.placeLeaderboardPodium(level, chunkBox, 3, 19, 15, 2);
		this.placeLeaderboardPodium(level, chunkBox, 3, 19, 17, 1);
		// Elevated wooden & oak-fence pergola canopy covered in lush greenery (y=24..26)
		for (int z = 12; z <= 19; z += 3) {
			for (int y = 19; y <= 23; y++) {
				this.placeBlock(level, Blocks.OAK_FENCE.defaultBlockState(), 6, y, z, chunkBox);
				this.placeBlock(level, Blocks.OAK_FENCE.defaultBlockState(), 1, y, z, chunkBox);
			}
		}
		for (int x = 1; x <= 6; x++) {
			for (int z = 12; z <= 19; z++) {
				boolean beam = (x == 1 || x == 6 || z == 12 || z == 15 || z == 19);
				this.placeBlock(
					level,
					beam ? Blocks.DARK_OAK_PLANKS.defaultBlockState() : Blocks.OAK_TRAPDOOR.defaultBlockState(),
					x, 24, z, chunkBox
				);
				if (random.nextFloat() < 0.85f) {
					this.placeBlock(level, PERSISTENT_OAK_LEAVES, x, 25, z, chunkBox);
					if (random.nextFloat() < 0.45f) {
						this.placeBlock(level, Blocks.SHORT_GRASS.defaultBlockState(), x, 26, z, chunkBox);
					}
				}
			}
		}

		// === ORNAMENTAL CITRUS CYPRESS SPIRES FLANKING COURTYARD ===
		this.buildCitrusTree(level, chunkBox, 12, 19, 4, 9);
		this.buildCitrusTree(level, chunkBox, 28, 19, 4, 9);
		this.buildCitrusTree(level, chunkBox, 36, 19, 17, 7);
		this.buildCitrusTree(level, chunkBox, 10, 19, 16, 6);

		// Desert Temple Guardians patrolling the upper plaza
		this.spawnDefender(level, chunkBox, random, 16, 19, 10, EntityType.HUSK, true);
		this.spawnDefender(level, chunkBox, random, 24, 19, 10, EntityType.SKELETON, true);
	}

	private void placeLeaderboardPodium(WorldGenLevel level, BoundingBox chunkBox, int x, int y, int z, int height) {
		for (int dy = 0; dy < height; dy++) {
			this.placeBlock(level, Blocks.CHISELED_SANDSTONE.defaultBlockState(), x, y + dy, z, chunkBox);
		}
		this.placeBlock(level, Blocks.JACK_O_LANTERN.defaultBlockState(), x, y + height, z, chunkBox);
		this.placeStair(level, chunkBox, x + 1, y, z, Blocks.SANDSTONE_STAIRS, Direction.WEST, Half.BOTTOM);
	}
}


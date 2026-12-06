package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.registry.ModLootTables;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Piece 3 of Temple of Sand: The Crowning Main Temple Citadel!
 * Features the monumental pointed sandstone horseshoe arch filled with curved dark_oak_planks
 * and yellow_terracotta flanking bands, playable vaulted Inner Sanctum, hidden Pharaoh's Vault
 * below, bulbous ribbed acacia/red-sandstone central dome, extra-tall rear-center minaret spire,
 * two flanking corner minarets, fluted rear pilasters, and streaming crimson flags.
 */
public class TempleCitadelPiece extends TemplePieceBase {
	public TempleCitadelPiece(int x, int baseY, int z) {
		// Width 37 (x..x+36, center localX=18), Height 76 (baseY-4..baseY+71; courtyard floor at localY=18), Depth 26 (z..z+25)
		super(ModStructurePieces.TEMPLE_CITADEL, 2, new BoundingBox(x, baseY - 4, z, x + 36, baseY + 71, z + 25));
	}

	public TempleCitadelPiece(CompoundTag tag) {
		super(ModStructurePieces.TEMPLE_CITADEL, tag);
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
		int cx = 18;
		int cz = 12;

		// Clear airspace above citadel terrace
		this.generateAirBox(level, chunkBox, 0, 19, 0, 36, 75, 25);

		// Solid sandstone citadel plinth anchored down into desert dunes (y=0..18)
		this.fillFoundation(level, chunkBox, 1, 35, 0, 24, 0, Blocks.SANDSTONE.defaultBlockState());
		this.generateBox(level, chunkBox, 1, 1, 0, 35, 18, 24, false, random, DESERT_MASONRY);
		this.placeCourtyardGridFloor(level, chunkBox, random, 1, 35, 0, 24, 18);

		// === MAIN CYLINDRICAL/OCTAGONAL TEMPLE DRUM (cx=18, cz=12, outerR=12, y=19..41) ===
		for (int y = 19; y <= 41; y++) {
			boolean bandY = (y == 19 || y == 28 || y == 37 || y == 41);
			for (int dx = -13; dx <= 13; dx++) {
				for (int dz = -11; dz <= 11; dz++) {
					double dist = Math.sqrt(dx * dx + dz * dz);
					if (dist <= 12.6 && dist >= 9.6) {
						// External fluted pilasters around sides & rear matching Screenshot 7
						double angle = Math.atan2(dz, dx);
						boolean pilaster = dist > 11.4 && (Math.abs(Math.sin(angle * 6.0)) > 0.65);
						if (dist <= 11.6 || pilaster) {
							BlockState state = bandY
								? Blocks.CUT_SANDSTONE.defaultBlockState()
								: texturedSandstone(random);
							this.placeBlock(level, state, cx + dx, y, cz + dz, chunkBox);
						}
					} else if (dist < 9.6) {
						this.placeBlock(level, Blocks.AIR.defaultBlockState(), cx + dx, y, cz + dz, chunkBox);
					}
				}
			}
		}

		// Recessed dark clerestory slit windows around upper drum (y=39..40) & crenellation rim (y=42..43)
		for (int dx = -10; dx <= 10; dx++) {
			for (int dz = -10; dz <= 10; dz++) {
				double dist = Math.sqrt(dx * dx + dz * dz);
				if (dist <= 10.6 && dist >= 9.2) {
					boolean slit = (Math.abs(dx) % 3 == 0 ^ Math.abs(dz) % 3 == 0);
					this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), cx + dx, 41, cz + dz, chunkBox);
					this.placeBlock(
						level,
						slit ? Blocks.COAL_BLOCK.defaultBlockState() : Blocks.SMOOTH_SANDSTONE.defaultBlockState(),
						cx + dx, 42, cz + dz, chunkBox
					);
					this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), cx + dx, 43, cz + dz, chunkBox);
					if ((dx + dz) % 2 == 0) {
						this.placeBlock(level, Blocks.CUT_SANDSTONE.defaultBlockState(), cx + dx, 44, cz + dz, chunkBox);
					}
				}
			}
		}

		// === MONUMENTAL FRONT HORSESHOE ARCH PORTAL (z=0..4, x=10..26, y=19..38) ===
		// Thick front facade block with stepped archway & signature yellow_terracotta vertical side inlays
		for (int y = 19; y <= 38; y++) {
			// Flanking yellow/orange terracotta vertical recessed strips (matching Screenshot 3!)
			BlockState stripe = (y % 4 == 0) ? Blocks.ORANGE_TERRACOTTA.defaultBlockState() : Blocks.YELLOW_TERRACOTTA.defaultBlockState();
			this.placeBlock(level, stripe, cx - 8, y, 2, chunkBox);
			this.placeBlock(level, stripe, cx + 8, y, 2, chunkBox);

			// Stepped sandstone buttress framing outside the terracotta strips
			for (int z = 0; z <= 3; z++) {
				if (y <= 36 - z) {
					this.placeBlock(level, texturedSandstone(random), cx - 9, y, z, chunkBox);
					this.placeBlock(level, texturedSandstone(random), cx + 9, y, z, chunkBox);
				}
			}

			// Pointed horseshoe arch width narrows smoothly above y=29
			int archHalfWidth = (y <= 29) ? 6 : Math.max(1, 6 - (y - 29) * 6 / 9);
			for (int dx = -7; dx <= 7; dx++) {
				int ax = Math.abs(dx);
				if (ax > archHalfWidth) {
					this.placeBlock(level, texturedSandstone(random), cx + dx, y, 1, chunkBox);
					this.placeBlock(level, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), cx + dx, y, 2, chunkBox);
				} else {
					// Open recessed arch reveal at z=1..2 and curved dark_oak_planks monumental gate at z=3
					this.placeBlock(level, Blocks.AIR.defaultBlockState(), cx + dx, y, 1, chunkBox);
					this.placeBlock(level, Blocks.AIR.defaultBlockState(), cx + dx, y, 2, chunkBox);
					int curveZ = (ax <= 2) ? 4 : 3;
					this.placeBlock(level, Blocks.DARK_OAK_PLANKS.defaultBlockState(), cx + dx, y, curveZ, chunkBox);
					if (curveZ == 4) {
						this.placeBlock(level, Blocks.AIR.defaultBlockState(), cx + dx, y, 3, chunkBox);
					}
				}
			}
		}

		// Ornate 3x5 walkable sanctum entrance carved through base of dark oak portal (x=17..19, y=19..23)
		this.generateAirBox(level, chunkBox, cx - 1, 19, 1, cx + 1, 23, 6);
		this.placeStair(level, chunkBox, cx - 1, 23, 4, Blocks.DARK_OAK_STAIRS, Direction.WEST, Half.TOP);
		this.placeStair(level, chunkBox, cx + 1, 23, 4, Blocks.DARK_OAK_STAIRS, Direction.EAST, Half.TOP);
		this.placeLantern(level, chunkBox, cx - 2, 21, 2, false, false);
		this.placeLantern(level, chunkBox, cx + 2, 21, 2, false, false);

		// === CENTRAL BULBOUS RIBBED RUST-ORANGE DOME (y=44..58, flag to y=65!) ===
		this.buildRibbedDome(level, chunkBox, random, cx, 44, cz, 10, 14, true);

		// === EXTRA-TALL REAR-CENTER CYLINDRICAL MINARET (rises HIGHER than central dome!) ===
		this.buildMinaretSpire(level, chunkBox, random, cx, 18, 22, 3, 44, true);

		// === TWO SYMMETRICAL FLANKING CORNER MINARETS (left & right of main dome) ===
		this.buildMinaretSpire(level, chunkBox, random, 5, 18, 11, 3, 30, true);
		this.buildMinaretSpire(level, chunkBox, random, 31, 18, 11, 3, 30, true);

		// === TWO LOWER FRONT-CORNER MINI-DOME TURRETS FRAMING THE GRAND PORTAL ===
		this.buildMinaretSpire(level, chunkBox, random, 6, 18, 3, 2, 16, false);
		this.buildMinaretSpire(level, chunkBox, random, 30, 18, 3, 2, 16, false);

		// === PLAYABLE VAULTED INNER SANCTUM FLOOR & ALTAR (y=18..36) ===
		for (int dx = -9; dx <= 9; dx++) {
			for (int dz = -9; dz <= 9; dz++) {
				double dist = Math.sqrt(dx * dx + dz * dz);
				if (dist <= 9.2) {
					BlockState tile;
					if (dist <= 2.3) {
						tile = Blocks.GOLD_BLOCK.defaultBlockState();
					} else if (dist <= 4.3) {
						tile = Blocks.YELLOW_CONCRETE.defaultBlockState();
					} else if ((dx + dz) % 2 == 0) {
						tile = Blocks.SMOOTH_SANDSTONE.defaultBlockState();
					} else {
						tile = Blocks.RED_SANDSTONE.defaultBlockState();
					}
					this.placeBlock(level, tile, cx + dx, 18, cz + dz, chunkBox);
				}
			}
		}

		// Inner colonnade pillars & hanging chandelier chains
		int[][] innerCols = {
			{ cx - 5, cz - 4 }, { cx + 5, cz - 4 },
			{ cx - 5, cz + 4 }, { cx + 5, cz + 4 }
		};
		for (int[] c : innerCols) {
			for (int y = 19; y <= 38; y++) {
				this.placeBlock(level, Blocks.CUT_SANDSTONE.defaultBlockState(), c[0], y, c[1], chunkBox);
			}
			this.placeLantern(level, chunkBox, c[0], 24, c[1] > cz ? c[1] - 1 : c[1] + 1, false, false);
		}
		for (int y = 30; y <= 44; y++) {
			this.placeBlock(level, Blocks.CHAIN.defaultBlockState(), cx, y, cz, chunkBox);
		}
		this.placeBlock(level, Blocks.GOLD_BLOCK.defaultBlockState(), cx, 29, cz, chunkBox);
		this.placeLantern(level, chunkBox, cx - 1, 29, cz, true, false);
		this.placeLantern(level, chunkBox, cx + 1, 29, cz, true, false);
		this.placeLantern(level, chunkBox, cx, 29, cz - 1, true, false);
		this.placeLantern(level, chunkBox, cx, 29, cz + 1, true, false);

		// Sacred Sanctum Altar at rear of hall (z=18)
		this.generateBox(level, chunkBox, cx - 2, 19, cz + 5, cx + 2, 19, cz + 6, Blocks.RED_SANDSTONE.defaultBlockState(), Blocks.RED_SANDSTONE.defaultBlockState(), false);
		this.placeBlock(level, Blocks.GILDED_BLACKSTONE.defaultBlockState(), cx, 20, cz + 6, chunkBox);
		this.placeLitCandles(level, chunkBox, cx - 2, 20, cz + 6, Blocks.WHITE_CANDLE, 3);
		this.placeLitCandles(level, chunkBox, cx + 2, 20, cz + 6, Blocks.WHITE_CANDLE, 3);
		this.createChest(level, chunkBox, random, cx, 20, cz + 5, ModLootTables.TEMPLE_SANCTUM);

		// === SUB-SANCTUM PHARAOH'S TREASURE VAULT (y=7..16, directly beneath the temple floor!) ===
		this.generateBox(level, chunkBox, cx - 6, 7, cz - 5, cx + 6, 16, cz + 5, false, random, DESERT_MASONRY);
		this.generateAirBox(level, chunkBox, cx - 5, 8, cz - 4, cx + 5, 15, cz + 4);
		this.generateBox(level, chunkBox, cx - 5, 7, cz - 4, cx + 5, 7, cz + 4, Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState(), Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState(), false);

		// Descending stone staircase from Main Sanctum East side down into Pharaoh's Vault
		for (int step = 0; step < 10; step++) {
			int sy = 17 - step;
			int sz = cz - 3 + Math.min(7, step);
			int sx = cx + 4;
			this.generateAirBox(level, chunkBox, sx, sy + 1, sz, sx + 1, Math.min(20, sy + 4), sz);
			this.placeStair(level, chunkBox, sx, sy, sz, Blocks.SANDSTONE_STAIRS, Direction.NORTH, Half.BOTTOM);
			this.placeStair(level, chunkBox, sx + 1, sy, sz, Blocks.SANDSTONE_STAIRS, Direction.NORTH, Half.BOTTOM);
		}
		this.generateAirBox(level, chunkBox, cx + 4, 18, cz - 3, cx + 5, 20, cz + 1);

		// Pharaoh's Vault centerpiece: Spawner + Twin Sanctum Treasure Chests
		this.placeBlock(level, Blocks.GILDED_BLACKSTONE.defaultBlockState(), cx, 8, cz, chunkBox);
		this.placeSpawner(level, chunkBox, random, cx, 9, cz, EntityType.HUSK);
		this.createChest(level, chunkBox, random, cx - 4, 8, cz - 2, ModLootTables.TEMPLE_SANCTUM);
		this.createChest(level, chunkBox, random, cx - 4, 8, cz + 2, ModLootTables.TEMPLE_SANCTUM);
		this.placeBlock(level, Blocks.GOLD_BLOCK.defaultBlockState(), cx - 4, 8, cz, chunkBox);
		this.placeLantern(level, chunkBox, cx - 4, 9, cz, false, true);
		this.placeBlock(level, Blocks.CHAIN.defaultBlockState(), cx - 2, 15, cz, chunkBox);
		this.placeLantern(level, chunkBox, cx - 2, 14, cz, true, true);
		this.placeBlock(level, Blocks.CHAIN.defaultBlockState(), cx + 2, 15, cz, chunkBox);
		this.placeLantern(level, chunkBox, cx + 2, 14, cz, true, true);

		// Temple Sanctum Defenders
		this.spawnDefender(level, chunkBox, random, cx - 3, 19, cz, EntityType.HUSK, true);
		this.spawnDefender(level, chunkBox, random, cx + 3, 19, cz, EntityType.SKELETON, true);
		this.spawnDefender(level, chunkBox, random, cx - 2, 8, cz, EntityType.HUSK, true);
	}

	private void buildMinaretSpire(
		WorldGenLevel level,
		BoundingBox chunkBox,
		RandomSource random,
		int mx,
		int baseY,
		int mz,
		int radius,
		int height,
		boolean addFlag
	) {
		int topY = baseY + height;
		for (int y = baseY; y <= topY; y++) {
			boolean belfryBand = (y >= topY - 4 && y <= topY - 2);
			for (int dx = -radius; dx <= radius; dx++) {
				for (int dz = -radius; dz <= radius; dz++) {
					double dist = Math.sqrt(dx * dx + dz * dz);
					if (dist <= radius + 0.35) {
						boolean windowOpening = belfryBand && (dx == 0 ^ dz == 0) && dist >= radius - 0.8;
						if (windowOpening) {
							this.placeBlock(level, Blocks.COAL_BLOCK.defaultBlockState(), mx + dx, y, mz + dz, chunkBox);
						} else if (dist >= radius - 1.1 || y == baseY || y == topY) {
							this.placeBlock(level, texturedSandstone(random), mx + dx, y, mz + dz, chunkBox);
						}
					}
				}
			}
		}
		// Mini flared cornice & rust-orange acacia cupola dome + crimson pennant
		this.buildRibbedDome(level, chunkBox, random, mx, topY + 1, mz, radius, radius + 2, addFlag);
	}
}


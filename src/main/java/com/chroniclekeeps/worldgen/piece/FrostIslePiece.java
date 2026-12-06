package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.registry.ModLootTables;
import com.chroniclekeeps.registry.ModStructurePieces;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Chunk-sliced grounded placement piece for the 175x162x148 Frostpeak Isle schematic (31260.schem).
 *
 * - Trims away the sky-island underside cone (localY=0..73) and seats the snowy village plateau
 *   (localY=78..80) directly on snowy/ice terrain at worldY = groundY.
 * - Aligns BoundingBox.minY() to (groundY + 1) so Minecraft's Beardifier (beard_thin) smoothly
 *   blends surrounding snow terrain flush with localY=78.
 * - Only clears air & anchors foundation inside the island's organic non-empty column footprint,
 *   so empty rectangular corners outside the curved rim leave surrounding snow hills untouched.
 */
public class FrostIslePiece extends StructurePiece {
	public static final String SCHEMATIC_PATH = "/data/chroniclekeeps/schematics/frost_isle.schem";
	public static final int MIN_PLACED_LOCAL_Y = 74;
	public static final int GROUND_LOCAL_Y = 78;
	private static final int MAX_FOUNDATION_DEPTH = 32;

	public FrostIslePiece(int originX, int groundY, int originZ, int width, int height, int length) {
		super(
			ModStructurePieces.FROST_ISLE,
			0,
			new BoundingBox(
				originX,
				groundY + 1,
				originZ,
				originX + width - 1,
				groundY + (height - 1 - GROUND_LOCAL_Y),
				originZ + length - 1
			)
		);
		this.setOrientation(null);
	}

	public FrostIslePiece(CompoundTag tag) {
		super(ModStructurePieces.FROST_ISLE, tag);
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
		int originY = groundY - GROUND_LOCAL_Y;
		int originZ = this.boundingBox.minZ();

		int minX = Math.max(originX, chunkBox.minX());
		int maxX = Math.min(originX + schematic.width() - 1, chunkBox.maxX());
		int minZ = Math.max(originZ, chunkBox.minZ());
		int maxZ = Math.min(originZ + schematic.length() - 1, chunkBox.maxZ());
		if (minX > maxX || minZ > maxZ) {
			return;
		}

		int minWorldY = Math.max(Math.max(originY + MIN_PLACED_LOCAL_Y, chunkBox.minY()), level.getMinBuildHeight());
		int maxWorldY = Math.min(Math.min(originY + schematic.height() - 1, chunkBox.maxY()), level.getMaxBuildHeight() - 1);
		if (minWorldY > maxWorldY) {
			return;
		}

		int spanX = maxX - minX + 1;
		int spanZ = maxZ - minZ + 1;
		boolean[] columnInFootprint = new boolean[spanX * spanZ];

		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		int foundationStartY = originY + MIN_PLACED_LOCAL_Y - 1;
		int foundationLimitY = Math.max(level.getMinBuildHeight() + 1, foundationStartY - MAX_FOUNDATION_DEPTH);
		int chunkLocalMaxY = -1;

		// 1. Use O(1) precomputed colMaxY to identify island footprint columns and anchor dark stone foundation
		for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
			int localZ = worldZ - originZ;
			int rowIdx = (worldZ - minZ) * spanX;
			for (int worldX = minX; worldX <= maxX; worldX++) {
				int localX = worldX - originX;
				int colMax = schematic.getColMaxY(localX, localZ);
				if (colMax < MIN_PLACED_LOCAL_Y) {
					continue;
				}
				if (colMax > chunkLocalMaxY) {
					chunkLocalMaxY = colMax;
				}

				int baseIdx = schematic.getRawPaletteIndex(localX, MIN_PLACED_LOCAL_Y, localZ);
				byte baseFlags = schematic.getPaletteFlags(baseIdx);
				boolean hasColumn = (baseFlags & SpongeSchematic.FLAG_AIR) == 0;
				if (!hasColumn) {
					int checkMaxY = Math.min(colMax, GROUND_LOCAL_Y + 12);
					for (int ly = MIN_PLACED_LOCAL_Y + 1; ly <= checkMaxY; ly++) {
						if (!schematic.isAir(localX, ly, localZ)) {
							hasColumn = true;
							break;
						}
					}
				}
				columnInFootprint[rowIdx + (worldX - minX)] = hasColumn;

				if ((baseFlags & (SpongeSchematic.FLAG_AIR | SpongeSchematic.FLAG_FLUID)) == 0) {
					BlockState baseState = schematic.getPaletteState(baseIdx);
					BlockState fillBlock = baseState.is(Blocks.COAL_ORE)
						? Blocks.DEEPSLATE.defaultBlockState()
						: baseState;
					for (int y = foundationStartY; y >= foundationLimitY; y--) {
						cursor.set(worldX, y, worldZ);
						BlockState existing = level.getBlockState(cursor);
						if (existing.isAir() || !existing.getFluidState().isEmpty() || existing.canBeReplaced()) {
							level.setBlock(cursor, fillBlock, Block.UPDATE_CLIENTS);
						} else {
							break;
						}
					}
				}
			}
		}

		if (chunkLocalMaxY < MIN_PLACED_LOCAL_Y) {
			return;
		}

		// 2. Place grounded island blocks bottom-to-top up to this chunk's tight max height
		int placeMaxWorldY = Math.min(maxWorldY, originY + Math.max(chunkLocalMaxY, GROUND_LOCAL_Y + 14));
		BlockState airState = Blocks.AIR.defaultBlockState();
		for (int worldY = minWorldY; worldY <= placeMaxWorldY; worldY++) {
			int localY = worldY - originY;
			for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
				int localZ = worldZ - originZ;
				int rowIdx = (worldZ - minZ) * spanX;
				for (int worldX = minX; worldX <= maxX; worldX++) {
					int localX = worldX - originX;
					boolean inFootprint = columnInFootprint[rowIdx + (worldX - minX)];
					int colMax = schematic.getColMaxY(localX, localZ);
					if (localY > colMax && (!inFootprint || localY <= GROUND_LOCAL_Y)) {
						continue;
					}

					int pIdx = schematic.getRawPaletteIndex(localX, localY, localZ);
					byte flags = schematic.getPaletteFlags(pIdx);
					cursor.set(worldX, worldY, worldZ);

					if ((flags & SpongeSchematic.FLAG_AIR) != 0) {
						// Clear natural terrain/trees only inside the island's organic footprint above groundY
						if (localY > GROUND_LOCAL_Y && inFootprint) {
							if (!level.getBlockState(cursor).isAir()) {
								level.setBlock(cursor, airState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
							}
						}
						continue;
					}

					BlockState targetState = schematic.getPaletteState(pIdx);
					if (level.getBlockState(cursor) != targetState) {
						level.setBlock(cursor, targetState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
					}

					if ((flags & SpongeSchematic.FLAG_CHEST) != 0) {
						RandomizableContainer.setBlockEntityLootTable(level, random, cursor.immutable(), ModLootTables.FROST_ISLE);
					} else if ((flags & SpongeSchematic.FLAG_BARREL) != 0 && random.nextFloat() < 0.35f) {
						RandomizableContainer.setBlockEntityLootTable(level, random, cursor.immutable(), ModLootTables.FROST_ISLE);
					}
				}
			}
		}
	}
}

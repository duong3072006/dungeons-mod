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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Chunk-sliced ocean placement piece for the 213x95x213 Meridian Base schematic (by Kaizen87).
 *
 * - Strips the schematic's artificial studio water-tank border wall (outer 1-block perimeter at
 *   localX=0/212 and localZ=0/212), studio floor (localY=0..1), and empty upper air (localY=58..94).
 * - Aligns localY=5 (buoys & sea-level docks) flush with Overworld ocean surface (seaLevel - 1 = Y=62).
 * - Preserves real ocean water & seabed beneath the base, extending only the 414 real underwater
 *   structural pillar columns at localY=2 straight down to the ocean floor (with waterlogged walls/panes).
 */
public class MeridianBasePiece extends StructurePiece {
	public static final String SCHEMATIC_PATH = "/data/chroniclekeeps/schematics/meridian_base.schem";
	public static final int BORDER_MARGIN = 1;
	public static final int WATER_SURFACE_LOCAL_Y = 5;
	public static final int MIN_PLACED_LOCAL_Y = 2;
	public static final int MAX_PLACED_LOCAL_Y = 57;
	private static final int MAX_PILLAR_DEPTH = 64;

	public MeridianBasePiece(int originX, int seaLevel, int originZ, int width, int length) {
		super(
			ModStructurePieces.MERIDIAN_BASE,
			0,
			new BoundingBox(
				originX + BORDER_MARGIN,
				(seaLevel - 1) - WATER_SURFACE_LOCAL_Y + MIN_PLACED_LOCAL_Y,
				originZ + BORDER_MARGIN,
				originX + width - 1 - BORDER_MARGIN,
				(seaLevel - 1) - WATER_SURFACE_LOCAL_Y + MAX_PLACED_LOCAL_Y,
				originZ + length - 1 - BORDER_MARGIN
			)
		);
		this.setOrientation(null);
	}

	public MeridianBasePiece(CompoundTag tag) {
		super(ModStructurePieces.MERIDIAN_BASE, tag);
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

		int originX = this.boundingBox.minX() - BORDER_MARGIN;
		int originY = this.boundingBox.minY() - MIN_PLACED_LOCAL_Y;
		int originZ = this.boundingBox.minZ() - BORDER_MARGIN;

		// Exclude the 1-block studio tank perimeter wall (x=0, x=width-1, z=0, z=length-1)
		int minX = Math.max(originX + BORDER_MARGIN, chunkBox.minX());
		int maxX = Math.min(originX + schematic.width() - 1 - BORDER_MARGIN, chunkBox.maxX());
		int minZ = Math.max(originZ + BORDER_MARGIN, chunkBox.minZ());
		int maxZ = Math.min(originZ + schematic.length() - 1 - BORDER_MARGIN, chunkBox.maxZ());
		if (minX > maxX || minZ > maxZ) {
			return;
		}

		int maxLocalY = Math.min(MAX_PLACED_LOCAL_Y, schematic.height() - 1);
		int minWorldY = Math.max(Math.max(originY + MIN_PLACED_LOCAL_Y, chunkBox.minY()), level.getMinBuildHeight());
		int maxWorldY = Math.min(Math.min(originY + maxLocalY, chunkBox.maxY()), level.getMaxBuildHeight() - 1);
		if (minWorldY > maxWorldY) {
			return;
		}

		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

		// 1. Extend only the 414 interior structural pillars at localY=2 down to the real ocean floor
		//    and compute the tight per-chunk max localY (skips >75% of open ocean sky iterations!).
		int pillarStartY = originY + MIN_PLACED_LOCAL_Y - 1;
		int pillarLimitY = Math.max(level.getMinBuildHeight() + 1, pillarStartY - MAX_PILLAR_DEPTH);
		int chunkLocalMaxY = -1;
		for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
			int localZ = worldZ - originZ;
			for (int worldX = minX; worldX <= maxX; worldX++) {
				int localX = worldX - originX;
				int colMax = schematic.getColMaxY(localX, localZ);
				if (colMax > chunkLocalMaxY) {
					chunkLocalMaxY = colMax;
				}
				int pillarIdx = schematic.getRawPaletteIndex(localX, MIN_PLACED_LOCAL_Y, localZ);
				if ((schematic.getPaletteFlags(pillarIdx) & (SpongeSchematic.FLAG_AIR | SpongeSchematic.FLAG_WATER)) != 0) {
					continue;
				}
				BlockState pillarState = schematic.getPaletteState(pillarIdx);
				BlockState submergedPillar = pillarState.hasProperty(BlockStateProperties.WATERLOGGED)
					? pillarState.setValue(BlockStateProperties.WATERLOGGED, true)
					: pillarState;

				for (int y = pillarStartY; y >= pillarLimitY; y--) {
					cursor.set(worldX, y, worldZ);
					BlockState existing = level.getBlockState(cursor);
					if (existing.isAir() || !existing.getFluidState().isEmpty() || existing.canBeReplaced()) {
						BlockState toPlace = existing.is(Blocks.WATER) ? submergedPillar : pillarState;
						level.setBlock(cursor, toPlace, Block.UPDATE_CLIENTS);
					} else {
						break;
					}
				}
			}
		}

		if (chunkLocalMaxY < MIN_PLACED_LOCAL_Y) {
			return;
		}

		// 2. Place interior schematic blocks bottom-to-top up to this chunk's tight max height
		int placeMaxWorldY = Math.min(maxWorldY, originY + Math.min(chunkLocalMaxY, maxLocalY));
		BlockState waterState = Blocks.WATER.defaultBlockState();
		BlockState airState = Blocks.AIR.defaultBlockState();
		for (int worldY = minWorldY; worldY <= placeMaxWorldY; worldY++) {
			int localY = worldY - originY;
			for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
				int localZ = worldZ - originZ;
				for (int worldX = minX; worldX <= maxX; worldX++) {
					int localX = worldX - originX;
					// Open ocean air above the highest solid/water block in this column needs zero block lookups!
					if (localY > schematic.getColMaxY(localX, localZ)) {
						continue;
					}
					int pIdx = schematic.getRawPaletteIndex(localX, localY, localZ);
					byte flags = schematic.getPaletteFlags(pIdx);
					cursor.set(worldX, worldY, worldZ);

					if (localY <= WATER_SURFACE_LOCAL_Y && (flags & SpongeSchematic.FLAG_WATER) != 0) {
						BlockState existing = level.getBlockState(cursor);
						if (!existing.is(Blocks.WATER) && existing.getFluidState().isEmpty()) {
							level.setBlock(cursor, waterState, Block.UPDATE_CLIENTS);
						}
						continue;
					}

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

					if ((flags & SpongeSchematic.FLAG_CHEST) != 0 && random.nextFloat() < 0.45f) {
						RandomizableContainer.setBlockEntityLootTable(level, random, cursor.immutable(), ModLootTables.MERIDIAN_BASE);
					} else if ((flags & SpongeSchematic.FLAG_BARREL) != 0) {
						RandomizableContainer.setBlockEntityLootTable(level, random, cursor.immutable(), ModLootTables.MERIDIAN_BASE);
					}
				}
			}
		}
	}
}

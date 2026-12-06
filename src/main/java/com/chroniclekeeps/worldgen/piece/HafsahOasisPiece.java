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
 * Chunk-sliced placement piece for the 205x63x177 Hafsah Desert Oasis Citadel (hafsah_oasis.schem).
 *
 * - Seats localY = 9 (desert dune & walled bazaar street level) flush at worldY = groundY so Beardifier
 *   smoothly blends surrounding sand dunes into the perimeter while the deep blue oasis lake & wooden ships
 *   sit naturally recessed below the dunes.
 * - Seals sandstone & stone foundation piers downward under localY = 0 so oasis water never drains into caves.
 * - Populates the walled bazaar, ships, and northeast desert outpost chests with chroniclekeeps:chests/hafsah_oasis.
 */
public class HafsahOasisPiece extends StructurePiece {
	public static final String SCHEMATIC_PATH = "/data/chroniclekeeps/schematics/hafsah_oasis.schem";
	public static final int GROUND_LOCAL_Y = 9;
	private static final int MAX_FOUNDATION_DEPTH = 28;

	public HafsahOasisPiece(int originX, int groundY, int originZ, int width, int height, int length) {
		super(
			ModStructurePieces.HAFSAH_OASIS,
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

	public HafsahOasisPiece(CompoundTag tag) {
		super(ModStructurePieces.HAFSAH_OASIS, tag);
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

		int minWorldY = Math.max(originY, level.getMinBuildHeight() + 1);
		int maxWorldY = Math.min(originY + schematic.height() - 1, level.getMaxBuildHeight() - 1);
		if (minWorldY > maxWorldY) {
			return;
		}

		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		BlockState sandstone = Blocks.SANDSTONE.defaultBlockState();
		BlockState stone = Blocks.STONE.defaultBlockState();
		int foundationLimitY = Math.max(level.getMinBuildHeight() + 1, originY - MAX_FOUNDATION_DEPTH);
		int chunkLocalMaxY = -1;

		// 1. Seal foundation cleanly beneath localY=0 so the recessed oasis lake never drains into underground caves
		for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
			int localZ = worldZ - originZ;
			for (int worldX = minX; worldX <= maxX; worldX++) {
				int localX = worldX - originX;
				int colMax = schematic.getColMaxY(localX, localZ);
				if (colMax > chunkLocalMaxY) {
					chunkLocalMaxY = colMax;
				}
				for (int y = originY - 1; y >= foundationLimitY; y--) {
					cursor.set(worldX, y, worldZ);
					BlockState existing = level.getBlockState(cursor);
					if (existing.isAir() || !existing.getFluidState().isEmpty() || existing.canBeReplaced()) {
						level.setBlock(cursor, (originY - y <= 4) ? sandstone : stone, Block.UPDATE_CLIENTS);
					} else {
						break;
					}
				}
			}
		}

		if (chunkLocalMaxY < 0) {
			return;
		}

		// 2. Place Hafsah desert oasis blocks bottom-to-top & populate bazaar/outpost chests
		int placeMaxWorldY = Math.min(maxWorldY, originY + Math.max(chunkLocalMaxY, GROUND_LOCAL_Y + 14));
		BlockState airState = Blocks.AIR.defaultBlockState();
		for (int worldY = minWorldY; worldY <= placeMaxWorldY; worldY++) {
			int localY = worldY - originY;
			for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
				int localZ = worldZ - originZ;
				for (int worldX = minX; worldX <= maxX; worldX++) {
					int localX = worldX - originX;
					int colMin = schematic.getColMinY(localX, localZ);
					int colMax = schematic.getColMaxY(localX, localZ);
					if (colMin < 0 || localY < colMin) {
						continue;
					}
					if (localY > colMax && localY > GROUND_LOCAL_Y + 14) {
						continue;
					}

					int pIdx = schematic.getRawPaletteIndex(localX, localY, localZ);
					byte flags = schematic.getPaletteFlags(pIdx);
					cursor.set(worldX, worldY, worldZ);

					if ((flags & SpongeSchematic.FLAG_AIR) != 0) {
						// Clear natural sand above the oasis lake & sunken streets (localY > colMin) so the oasis water & ships stay 100% open!
						if (localY > colMin && !level.getBlockState(cursor).isAir()) {
							level.setBlock(cursor, airState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
						}
						continue;
					}

					BlockState targetState = schematic.getPaletteState(pIdx);
					if (level.getBlockState(cursor) != targetState) {
						level.setBlock(cursor, targetState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
					}

					if ((flags & SpongeSchematic.FLAG_CHEST) != 0 && random.nextFloat() < 0.75f) {
						RandomizableContainer.setBlockEntityLootTable(level, random, cursor.immutable(), ModLootTables.HAFSAH_OASIS);
					}
				}
			}
		}
	}
}

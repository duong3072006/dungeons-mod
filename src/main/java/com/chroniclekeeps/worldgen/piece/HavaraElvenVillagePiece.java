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
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Quadrant piece for the 320x119x360 Havara Elven Village (havara_elven_village.schem).
 *
 * - Each of the 4 disjoint quadrants (qx in {0,1}, qz in {0,1}) covers 160x180 blocks (+-6.5 chunks around
 *   its own StructureStart) and stitches flush along X=160 and Z=180 with zero gap or overlap.
 * - Aligns localY = 25 (outer grass & elven wall ground plane) flush with worldY = groundY so Beardifier
 *   smoothly ramps forest/meadow terrain to the perimeter walls while recessed river channels & lakes stay watertight.
 * - Populates furnished cottage, tower, and hall chests with chroniclekeeps:chests/havara_elven_village loot.
 */
public class HavaraElvenVillagePiece extends StructurePiece {
	public static final String SCHEMATIC_PATH = "/data/chroniclekeeps/schematics/havara_elven_village.schem";
	public static final int GROUND_LOCAL_Y = 25;
	private static final int MAX_FOUNDATION_DEPTH = 28;

	private final int fullOriginX;
	private final int fullOriginZ;

	public HavaraElvenVillagePiece(
		int fullOriginX,
		int groundY,
		int fullOriginZ,
		int fullWidth,
		int fullHeight,
		int fullLength,
		int qx,
		int qz
	) {
		super(
			ModStructurePieces.HAVARA_ELVEN_VILLAGE,
			0,
			quadrantBox(fullOriginX, groundY, fullOriginZ, fullWidth, fullHeight, fullLength, qx, qz)
		);
		this.fullOriginX = fullOriginX;
		this.fullOriginZ = fullOriginZ;
		this.setOrientation(null);
	}

	private static BoundingBox quadrantBox(
		int fullOriginX,
		int groundY,
		int fullOriginZ,
		int fullWidth,
		int fullHeight,
		int fullLength,
		int qx,
		int qz
	) {
		int halfW = fullWidth / 2;
		int halfL = fullLength / 2;
		int minX = fullOriginX + (qx == 0 ? 0 : halfW);
		int maxX = fullOriginX + (qx == 0 ? halfW - 1 : fullWidth - 1);
		int minZ = fullOriginZ + (qz == 0 ? 0 : halfL);
		int maxZ = fullOriginZ + (qz == 0 ? halfL - 1 : fullLength - 1);
		return new BoundingBox(
			minX,
			groundY + 1,
			minZ,
			maxX,
			groundY + (fullHeight - 1 - GROUND_LOCAL_Y),
			maxZ
		);
	}

	public HavaraElvenVillagePiece(CompoundTag tag) {
		super(ModStructurePieces.HAVARA_ELVEN_VILLAGE, tag);
		this.fullOriginX = tag.contains("FullOriginX") ? tag.getInt("FullOriginX") : this.boundingBox.minX();
		this.fullOriginZ = tag.contains("FullOriginZ") ? tag.getInt("FullOriginZ") : this.boundingBox.minZ();
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		tag.putInt("FullOriginX", this.fullOriginX);
		tag.putInt("FullOriginZ", this.fullOriginZ);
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

		int groundY = this.boundingBox.minY() - 1;
		int originY = groundY - GROUND_LOCAL_Y;

		// Clamp strictly to this quadrant's own BoundingBox intersected with the current chunk!
		int minX = Math.max(Math.max(this.boundingBox.minX(), this.fullOriginX), chunkBox.minX());
		int maxX = Math.min(Math.min(this.boundingBox.maxX(), this.fullOriginX + schematic.width() - 1), chunkBox.maxX());
		int minZ = Math.max(Math.max(this.boundingBox.minZ(), this.fullOriginZ), chunkBox.minZ());
		int maxZ = Math.min(Math.min(this.boundingBox.maxZ(), this.fullOriginZ + schematic.length() - 1), chunkBox.maxZ());
		if (minX > maxX || minZ > maxZ) {
			return;
		}

		int minWorldY = Math.max(originY, level.getMinBuildHeight() + 1);
		int maxWorldY = Math.min(originY + schematic.height() - 1, level.getMaxBuildHeight() - 1);
		if (minWorldY > maxWorldY) {
			return;
		}

		int spanX = maxX - minX + 1;
		int spanZ = maxZ - minZ + 1;
		boolean[] colActive = new boolean[spanX * spanZ];

		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		ChunkAccess chunk = level.getChunk(chunkPos.x, chunkPos.z);
		boolean directChunk = (minX >> 4) == chunkPos.x && (maxX >> 4) == chunkPos.x
			&& (minZ >> 4) == chunkPos.z && (maxZ >> 4) == chunkPos.z;
		final int setFlags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
		BlockState stoneState = Blocks.STONE.defaultBlockState();
		BlockState dirtState = Blocks.DIRT.defaultBlockState();
		int foundationLimitY = Math.max(level.getMinBuildHeight() + 1, originY - MAX_FOUNDATION_DEPTH);
		int chunkLocalMaxY = -1;

		// 1. Identify non-empty Elven city columns & seal underground base downward into terrain dips/caves
		for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
			int localZ = worldZ - this.fullOriginZ;
			int rowIdx = (worldZ - minZ) * spanX;
			for (int worldX = minX; worldX <= maxX; worldX++) {
				int localX = worldX - this.fullOriginX;
				int colMin = schematic.getColMinY(localX, localZ);
				if (colMin < 0) {
					continue;
				}
				int colMax = schematic.getColMaxY(localX, localZ);
				if (colMax > chunkLocalMaxY) {
					chunkLocalMaxY = colMax;
				}
				colActive[rowIdx + (worldX - minX)] = true;

				if (colMin <= GROUND_LOCAL_Y + 2) {
					int startY = originY + colMin - 1;
					for (int y = startY; y >= foundationLimitY; y--) {
						cursor.set(worldX, y, worldZ);
						BlockState existing = directChunk ? chunk.getBlockState(cursor) : level.getBlockState(cursor);
						if (existing.isAir() || !existing.getFluidState().isEmpty() || existing.canBeReplaced()) {
							level.setBlock(cursor, (startY - y < 3) ? dirtState : stoneState, setFlags);
						} else {
							break;
						}
					}
				}
			}
		}

		if (chunkLocalMaxY < 0) {
			return;
		}

		// 2. Place Elven village blocks bottom-to-top within this quadrant slice & stock furnished chests
		int placeMaxWorldY = Math.min(maxWorldY, originY + Math.max(chunkLocalMaxY, GROUND_LOCAL_Y + 18));
		BlockState airState = Blocks.AIR.defaultBlockState();
		for (int worldY = minWorldY; worldY <= placeMaxWorldY; worldY++) {
			int localY = worldY - originY;
			for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
				int localZ = worldZ - this.fullOriginZ;
				int rowIdx = (worldZ - minZ) * spanX;
				for (int worldX = minX; worldX <= maxX; worldX++) {
					int localX = worldX - this.fullOriginX;
					if (!colActive[rowIdx + (worldX - minX)]) {
						continue;
					}
					int colMin = schematic.getColMinY(localX, localZ);
					int colMax = schematic.getColMaxY(localX, localZ);
					if (localY < colMin) {
						continue;
					}
					if (localY > colMax && localY > GROUND_LOCAL_Y + 18) {
						continue;
					}

					int pIdx = schematic.getRawPaletteIndex(localX, localY, localZ);
					byte flags = schematic.getPaletteFlags(pIdx);
					cursor.set(worldX, worldY, worldZ);

					if ((flags & SpongeSchematic.FLAG_AIR) != 0) {
						// Clear natural terrain/trees above the schematic's own terrain/riverbed so recessed rivers & plazas stay open!
						if (localY > colMin) {
							BlockState existing = directChunk ? chunk.getBlockState(cursor) : level.getBlockState(cursor);
							if (!existing.isAir()) {
								level.setBlock(cursor, airState, setFlags);
							}
						}
						continue;
					}

					BlockState targetState = schematic.getPaletteState(pIdx);
					BlockState existing = directChunk ? chunk.getBlockState(cursor) : level.getBlockState(cursor);
					if (existing != targetState) {
						level.setBlock(cursor, targetState, setFlags);
					}

					if ((flags & SpongeSchematic.FLAG_CHEST) != 0 && random.nextFloat() < 0.50f) {
						RandomizableContainer.setBlockEntityLootTable(level, random, cursor.immutable(), ModLootTables.HAVARA_ELVEN_VILLAGE);
					}
				}
			}
		}
	}
}

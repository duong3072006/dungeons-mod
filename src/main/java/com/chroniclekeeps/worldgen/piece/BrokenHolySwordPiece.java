package com.chroniclekeeps.worldgen.piece;

import com.chroniclekeeps.registry.ModStructurePieces;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Chunk-sliced placement piece for the monumental Broken Holy Sword ({@code broken_holy_sword.schem}, 99x287x100).
 *
 * <ul>
 *   <li>Preserves 100% of all 30,808 schematic blocks uncropped by anchoring {@code originY <= maxBuildHeight - 287}
 *       (i.e. {@code originY = 33} in standard Overworld so the hilt pommel peaks cleanly at {@code Y = 319}).</li>
 *   <li>Carves an organic, stratified Badlands terracotta &amp; red-sandstone Divine Impact Crater smoothly down from
 *       the surrounding mesa surface to {@code originY}, sealing cave floors and wall aquifers cleanly so the base
 *       crystal burst erupts openly from the crater basin with zero chunk-border seams.</li>
 *   <li>Places every single schematic block (calcite, diorite, moss, foliage, stained glass, shroomlight, froglight,
 *       and invisible light blocks) after crater excavation for 100% block-for-block fidelity.</li>
 * </ul>
 */
public class BrokenHolySwordPiece extends StructurePiece {
	public static final String SCHEMATIC_PATH = "/data/chroniclekeeps/schematics/broken_holy_sword.schem";
	public static final int CRATER_PADDING = 24;
	private static final int CRATER_FLOOR_DEPTH = 10;
	private static final double CRATER_LOCAL_CX = 44.0;
	private static final double CRATER_LOCAL_CZ = 51.0;
	private static final double CRATER_INNER_RADIUS = 36.0;
	private static final double CRATER_OUTER_RADIUS = 68.0;
	private static final int WORLDGEN_SET_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	private final int schemOriginX;
	private final int schemOriginY;
	private final int schemOriginZ;
	private final int schemWidth;
	private final int schemHeight;
	private final int schemLength;
	private final int rimSeed;

	public BrokenHolySwordPiece(
		int schemOriginX,
		int schemOriginY,
		int schemOriginZ,
		int schemWidth,
		int schemHeight,
		int schemLength,
		int rimSeed
	) {
		super(
			ModStructurePieces.BROKEN_HOLY_SWORD,
			0,
			new BoundingBox(
				schemOriginX - CRATER_PADDING,
				schemOriginY - CRATER_FLOOR_DEPTH,
				schemOriginZ - CRATER_PADDING,
				schemOriginX + schemWidth - 1 + CRATER_PADDING,
				schemOriginY + schemHeight - 1,
				schemOriginZ + schemLength - 1 + CRATER_PADDING
			)
		);
		this.schemOriginX = schemOriginX;
		this.schemOriginY = schemOriginY;
		this.schemOriginZ = schemOriginZ;
		this.schemWidth = schemWidth;
		this.schemHeight = schemHeight;
		this.schemLength = schemLength;
		this.rimSeed = rimSeed;
		this.setOrientation(null);
	}

	public BrokenHolySwordPiece(CompoundTag tag) {
		super(ModStructurePieces.BROKEN_HOLY_SWORD, tag);
		this.schemOriginX = tag.getInt("SchemX");
		this.schemOriginY = tag.getInt("SchemY");
		this.schemOriginZ = tag.getInt("SchemZ");
		this.schemWidth = tag.getInt("SchemW");
		this.schemHeight = tag.getInt("SchemH");
		this.schemLength = tag.getInt("SchemL");
		this.rimSeed = tag.getInt("RimSeed");
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		tag.putInt("SchemX", this.schemOriginX);
		tag.putInt("SchemY", this.schemOriginY);
		tag.putInt("SchemZ", this.schemOriginZ);
		tag.putInt("SchemW", this.schemWidth);
		tag.putInt("SchemH", this.schemHeight);
		tag.putInt("SchemL", this.schemLength);
		tag.putInt("RimSeed", this.rimSeed);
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

		int minX = Math.max(this.boundingBox.minX(), chunkBox.minX());
		int maxX = Math.min(this.boundingBox.maxX(), chunkBox.maxX());
		int minZ = Math.max(this.boundingBox.minZ(), chunkBox.minZ());
		int maxZ = Math.min(this.boundingBox.maxZ(), chunkBox.maxZ());
		if (minX > maxX || minZ > maxZ) {
			return;
		}

		int minBuildY = level.getMinBuildHeight() + 1;
		int maxBuildY = level.getMaxBuildHeight() - 1;
		ChunkAccess chunk = level.getChunk(chunkPos.x, chunkPos.z);
		boolean directChunk = (minX >> 4) == chunkPos.x && (maxX >> 4) == chunkPos.x
			&& (minZ >> 4) == chunkPos.z && (maxZ >> 4) == chunkPos.z;

		double craterCenterX = this.schemOriginX + CRATER_LOCAL_CX;
		double craterCenterZ = this.schemOriginZ + CRATER_LOCAL_CZ;
		double phaseA = (this.rimSeed & 0xFF) * 0.02454369;
		double phaseB = ((this.rimSeed >>> 8) & 0xFF) * 0.02454369;

		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		BlockState airState = Blocks.AIR.defaultBlockState();

		// 1. Carve stratified Badlands Divine Impact Crater cleanly down to schemOriginY & seal caves/aquifers
		for (int worldZ = minZ; worldZ <= maxZ; worldZ++) {
			double dz = worldZ - craterCenterZ;
			for (int worldX = minX; worldX <= maxX; worldX++) {
				double dx = worldX - craterCenterX;
				double dist = Math.hypot(dx, dz);
				double angle = Math.atan2(dz, dx);
				double ripple = Math.sin(angle * 3.0 + phaseA) * 2.4
					+ Math.cos(angle * 5.0 - phaseB) * 1.5
					+ Math.sin(angle * 7.0 + phaseA * 1.7) * 0.8;

				double innerR = CRATER_INNER_RADIUS + ripple * 0.65;
				double outerR = CRATER_OUTER_RADIUS + ripple;
				if (dist > outerR + 2.0) {
					continue;
				}

				int surfY = directChunk
					? chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, worldX & 15, worldZ & 15)
					: level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, worldX, worldZ) - 1;
				int topFeatureY = directChunk
					? chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, worldX & 15, worldZ & 15)
					: level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, worldX, worldZ) - 1;

				// Only carve if natural ground sits above our crater floor
				if (dist <= outerR) {
					int targetFloorY;
					if (dist <= innerR) {
						targetFloorY = this.schemOriginY - 1;
					} else {
						double t = Mth.clamp((dist - innerR) / Math.max(1.0, outerR - innerR), 0.0, 1.0);
						double curve = Math.pow(t, 1.38);
						int baseSurf = Math.max(this.schemOriginY, surfY);
						targetFloorY = this.schemOriginY - 1 + (int) Math.round((baseSurf - (this.schemOriginY - 1)) * curve);
					}
					targetFloorY = Mth.clamp(targetFloorY, minBuildY + 2, maxBuildY - 1);

					// Carve everything above targetFloorY up past the natural mesa surface/trees
					int clearTopY = Math.min(maxBuildY, Math.max(topFeatureY + 8, this.schemOriginY + 75));
					for (int y = targetFloorY + 1; y <= clearTopY; y++) {
						cursor.set(worldX, y, worldZ);
						BlockState existing = directChunk ? chunk.getBlockState(cursor) : level.getBlockState(cursor);
						if (!existing.isAir()) {
							level.setBlock(cursor, airState, WORLDGEN_SET_FLAGS);
						}
					}

					// Seal & texture the crater floor/walls with authentic stratified Badlands terracotta + impact scorch
					int sealBottomY = (dist <= innerR)
						? Math.max(minBuildY, this.schemOriginY - CRATER_FLOOR_DEPTH)
						: Math.max(minBuildY, targetFloorY - 3);
					for (int y = targetFloorY; y >= sealBottomY; y--) {
						cursor.set(worldX, y, worldZ);
						int depthFromFace = targetFloorY - y;
						boolean needsFill = depthFromFace <= 2;
						if (!needsFill) {
							BlockState existing = directChunk ? chunk.getBlockState(cursor) : level.getBlockState(cursor);
							needsFill = existing.isAir() || !existing.getFluidState().isEmpty() || existing.canBeReplaced();
						}
						if (needsFill) {
							BlockState band = pickBadlandsStrataBlock(worldX, y, worldZ, depthFromFace, dist <= innerR, dist, innerR, random);
							level.setBlock(cursor, band, WORLDGEN_SET_FLAGS);
						}
					}
				} else {
					// 2-block outer crust guard around rim: seal any fluid/aquifer block right next to the carved wall
					int sealTop = Math.min(maxBuildY, Math.max(surfY, this.schemOriginY + 45));
					int sealBot = Math.max(minBuildY, this.schemOriginY - 2);
					for (int y = sealBot; y <= sealTop; y++) {
						cursor.set(worldX, y, worldZ);
						BlockState existing = directChunk ? chunk.getBlockState(cursor) : level.getBlockState(cursor);
						if (!existing.getFluidState().isEmpty()) {
							level.setBlock(cursor, pickBadlandsStrataBlock(worldX, y, worldZ, 1, false, dist, innerR, random), WORLDGEN_SET_FLAGS);
						}
					}
				}
			}
		}

		// 2. Place ALL 30,808 blocks of broken_holy_sword.schem (100% intact from Y=schemOriginY up to Y=319!)
		int sMinX = Math.max(this.schemOriginX, chunkBox.minX());
		int sMaxX = Math.min(this.schemOriginX + schematic.width() - 1, chunkBox.maxX());
		int sMinZ = Math.max(this.schemOriginZ, chunkBox.minZ());
		int sMaxZ = Math.min(this.schemOriginZ + schematic.length() - 1, chunkBox.maxZ());
		if (sMinX > sMaxX || sMinZ > sMaxZ) {
			return;
		}

		int sMinWorldY = Math.max(this.schemOriginY, minBuildY);
		int sMaxWorldY = Math.min(this.schemOriginY + schematic.height() - 1, maxBuildY);
		if (sMinWorldY > sMaxWorldY) {
			return;
		}

		for (int worldZ = sMinZ; worldZ <= sMaxZ; worldZ++) {
			int localZ = worldZ - this.schemOriginZ;
			for (int worldX = sMinX; worldX <= sMaxX; worldX++) {
				int localX = worldX - this.schemOriginX;
				int colMin = schematic.getColMinY(localX, localZ);
				if (colMin < 0) {
					continue;
				}
				int colMax = schematic.getColMaxY(localX, localZ);
				int colStartY = Math.max(sMinWorldY, this.schemOriginY + colMin);
				int colEndY = Math.min(sMaxWorldY, this.schemOriginY + colMax);
				for (int worldY = colStartY; worldY <= colEndY; worldY++) {
					int localY = worldY - this.schemOriginY;
					int pIdx = schematic.getRawPaletteIndex(localX, localY, localZ);
					if ((schematic.getPaletteFlags(pIdx) & SpongeSchematic.FLAG_AIR) != 0) {
						continue;
					}
					BlockState targetState = schematic.getPaletteState(pIdx);
					cursor.set(worldX, worldY, worldZ);
					BlockState existing = directChunk ? chunk.getBlockState(cursor) : level.getBlockState(cursor);
					if (existing != targetState) {
						level.setBlock(cursor, targetState, WORLDGEN_SET_FLAGS);
					}
				}
			}
		}
	}

	private static BlockState pickBadlandsStrataBlock(
		int x,
		int y,
		int z,
		int depthFromFace,
		boolean isBasinFloor,
		double dist,
		double innerR,
		RandomSource random
	) {
		if (isBasinFloor && depthFromFace == 0) {
			// Scorched Badlands basin floor with subtle shattered impact mineral flecks near the crystal crater
			float r = random.nextFloat();
			if (dist < innerR * 0.65 && r < 0.14f) {
				return Blocks.COARSE_DIRT.defaultBlockState();
			}
			if (r < 0.38f) {
				return Blocks.RED_SAND.defaultBlockState();
			}
			if (r < 0.72f) {
				return Blocks.RED_SANDSTONE.defaultBlockState();
			}
			return Blocks.RED_TERRACOTTA.defaultBlockState();
		}
		if (depthFromFace >= 3) {
			return Blocks.TERRACOTTA.defaultBlockState();
		}
		// Authentic horizontal Badlands mesa strata bands modulated subtly by x/z
		int band = Math.floorMod(y + ((x + z) >> 4), 16);
		return switch (band) {
			case 0, 1 -> Blocks.RED_TERRACOTTA.defaultBlockState();
			case 2, 3, 4 -> Blocks.ORANGE_TERRACOTTA.defaultBlockState();
			case 5 -> Blocks.YELLOW_TERRACOTTA.defaultBlockState();
			case 6, 7, 8 -> Blocks.TERRACOTTA.defaultBlockState();
			case 9 -> Blocks.LIGHT_GRAY_TERRACOTTA.defaultBlockState();
			case 10, 11 -> Blocks.RED_SANDSTONE.defaultBlockState();
			case 12, 13 -> Blocks.ORANGE_TERRACOTTA.defaultBlockState();
			case 14 -> Blocks.BROWN_TERRACOTTA.defaultBlockState();
			default -> Blocks.TERRACOTTA.defaultBlockState();
		};
	}
}


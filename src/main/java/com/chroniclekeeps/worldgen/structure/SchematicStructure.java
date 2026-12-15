package com.chroniclekeeps.worldgen.structure;

import com.chroniclekeeps.registry.ModStructures;
import com.chroniclekeeps.worldgen.MedievalBlocks;
import com.chroniclekeeps.worldgen.piece.SchematicPiece;
import com.chroniclekeeps.worldgen.placement.QuadSpreadPlacement;
import com.chroniclekeeps.worldgen.schematic.SpongeSchematic;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * Reusable data-driven Sponge Schematic Structure supporting:
 * - Standard single-piece placement (ground, floating sky island, or open ocean)
 * - Synchronized 2x2 Quadrant placement via QuadSpreadPlacement for monumental (>272-block) builds
 */
public class SchematicStructure extends Structure {
	public static final MapCodec<SchematicStructure> CODEC = RecordCodecBuilder.mapCodec(instance ->
		instance.group(
			settingsCodec(instance),
			Codec.STRING.fieldOf("schematic").forGetter(s -> s.schematicPath),
			Codec.STRING.optionalFieldOf("loot_table", "").forGetter(s -> s.lootTableId),
			Codec.INT.optionalFieldOf("ground_local_y", 0).forGetter(s -> s.groundLocalY),
			Codec.INT.optionalFieldOf("max_ground_y", 160).forGetter(s -> s.maxGroundY),
			Codec.STRING.optionalFieldOf("placement_mode", "ground").forGetter(s -> s.placementMode),
			Codec.INT.optionalFieldOf("float_height", 0).forGetter(s -> s.floatHeight),
			Codec.FLOAT.optionalFieldOf("chest_chance", 0.65f).forGetter(s -> s.chestChance),
			Codec.STRING.optionalFieldOf("foundation_style", "stone").forGetter(s -> s.foundationStyle),
			Codec.BOOL.optionalFieldOf("quad_mode", false).forGetter(s -> s.quadMode),
			Codec.INT.optionalFieldOf("quad_spacing", 64).forGetter(s -> s.quadSpacing),
			Codec.INT.optionalFieldOf("quad_separation", 42).forGetter(s -> s.quadSeparation),
			Codec.INT.optionalFieldOf("quad_salt", 0).forGetter(s -> s.quadSalt),
			Codec.INT.optionalFieldOf("quad_step_x", 10).forGetter(s -> s.quadStepX),
			Codec.INT.optionalFieldOf("quad_step_z", 10).forGetter(s -> s.quadStepZ),
			Codec.INT.optionalFieldOf("max_slope_outer", 0).forGetter(s -> s.customMaxSlopeOuter)
		).apply(instance, SchematicStructure::new)
	);

	private final String schematicPath;
	private final String lootTableId;
	private final int groundLocalY;
	private final int maxGroundY;
	private final String placementMode;
	private final int floatHeight;
	private final float chestChance;
	private final String foundationStyle;
	private final boolean quadMode;
	private final int quadSpacing;
	private final int quadSeparation;
	private final int quadSalt;
	private final int quadStepX;
	private final int quadStepZ;
	private final int customMaxSlopeOuter;

	public SchematicStructure(
		StructureSettings settings,
		String schematicPath,
		String lootTableId,
		int groundLocalY,
		int maxGroundY,
		String placementMode,
		int floatHeight,
		float chestChance,
		String foundationStyle,
		boolean quadMode,
		int quadSpacing,
		int quadSeparation,
		int quadSalt,
		int quadStepX,
		int quadStepZ,
		int customMaxSlopeOuter
	) {
		super(settings);
		this.schematicPath = schematicPath;
		this.lootTableId = lootTableId;
		this.groundLocalY = groundLocalY;
		this.maxGroundY = maxGroundY;
		this.placementMode = placementMode;
		this.floatHeight = floatHeight;
		this.chestChance = chestChance;
		this.foundationStyle = foundationStyle;
		this.quadMode = quadMode;
		this.quadSpacing = quadSpacing;
		this.quadSeparation = quadSeparation;
		this.quadSalt = quadSalt;
		this.quadStepX = quadStepX;
		this.quadStepZ = quadStepZ;
		this.customMaxSlopeOuter = customMaxSlopeOuter;
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		SpongeSchematic.Dimensions dims = SpongeSchematic.readDimensions(this.schematicPath);
		int fullW = dims.width();
		int fullH = dims.height();
		int fullL = dims.length();
		int seaLevel = context.chunkGenerator().getSeaLevel();

		int fullOriginX;
		int fullOriginZ;
		int centerX;
		int centerZ;
		int qx = -1;
		int qz = -1;

		if (this.quadMode) {
			ChunkPos pos = context.chunkPos();
			ChunkPos base = QuadSpreadPlacement.computeBaseChunk(
				context.seed(), this.quadSpacing, this.quadSeparation, this.quadSalt, pos.x, pos.z
			);
			int dx = pos.x - base.x;
			int dz = pos.z - base.z;
			if ((dx != 0 && dx != this.quadStepX) || (dz != 0 && dz != this.quadStepZ)) {
				return Optional.empty();
			}
			qx = (dx == 0) ? 0 : 1;
			qz = (dz == 0) ? 0 : 1;

			int halfW = fullW / 2;
			int halfL = fullL / 2;
			// Symmetric quadrant centering guarantees every quadrant stays <= +-7 chunks from its own StructureStart!
			fullOriginX = base.x * 16 + 8 - (halfW / 2);
			fullOriginZ = base.z * 16 + 8 - (halfL / 2);
			centerX = fullOriginX + halfW;
			centerZ = fullOriginZ + halfL;
		} else {
			centerX = context.chunkPos().getMiddleBlockX();
			centerZ = context.chunkPos().getMiddleBlockZ();
			fullOriginX = centerX - (fullW / 2);
			fullOriginZ = centerZ - (fullL / 2);
		}

		int placeY;
		if ("ocean".equals(this.placementMode)) {
			if (!isOpenOceanFootprint(context, centerX, centerZ, Math.max(48, Math.min(fullW, fullL) / 2 - 22), seaLevel)) {
				return Optional.empty();
			}
			// Overworld ocean water surface block sits at seaLevel - 1 (Y=62) -> flush waterline, zero step!
			placeY = seaLevel - 1;
		} else if ("floating".equals(this.placementMode)) {
			int groundY = MedievalBlocks.sampleLargeFootprintGroundY(
				context,
				centerX,
				centerZ,
				Math.max(16, (fullW / 2) - 16),
				Math.max(16, (fullL / 2) - 16),
				38,
				26,
				seaLevel - 2,
				this.maxGroundY,
				4
			);
			if (groundY == Integer.MIN_VALUE) {
				return Optional.empty();
			}
			int topLimit = Math.min(312, context.heightAccessor().getMaxBuildHeight() - 4);
			placeY = Math.min(groundY + this.floatHeight, topLimit - fullH);
		} else if ("underground".equals(this.placementMode)) {
			int minSafeGroundY = Math.max(seaLevel + 2, context.heightAccessor().getMinBuildHeight() + this.groundLocalY + 8);
			int groundY = MedievalBlocks.sampleLargeFootprintGroundY(
				context,
				centerX,
				centerZ,
				Math.max(16, (fullW / 2) - 10),
				Math.max(16, (fullL / 2) - 10),
				26,
				18,
				minSafeGroundY,
				this.maxGroundY,
				4
			);
			if (groundY == Integer.MIN_VALUE) {
				return Optional.empty();
			}
			placeY = groundY;
		} else {
			int maxSlopeOuter = this.customMaxSlopeOuter > 0 ? this.customMaxSlopeOuter : (this.quadMode ? 28 : 22);
			int maxSlopeInner = this.customMaxSlopeOuter > 0 ? Math.max(18, (this.customMaxSlopeOuter * 2) / 3) : (this.quadMode ? 18 : 14);
			int maxLowCount = this.customMaxSlopeOuter > 28 ? 6 : (this.quadMode ? 4 : 3);
			int minAllowedY = this.customMaxSlopeOuter > 28 ? (seaLevel - 3) : seaLevel;
			int groundY = MedievalBlocks.sampleLargeFootprintGroundY(
				context,
				centerX,
				centerZ,
				Math.max(16, (fullW / 2) - (this.quadMode ? 18 : 8)),
				Math.max(16, (fullL / 2) - (this.quadMode ? 18 : 8)),
				maxSlopeOuter,
				maxSlopeInner,
				minAllowedY,
				this.maxGroundY,
				maxLowCount
			);
			if (groundY == Integer.MIN_VALUE) {
				return Optional.empty();
			}
			placeY = groundY;
		}

		final int finalQx = qx;
		final int finalQz = qz;
		final int finalOriginX = fullOriginX;
		final int finalOriginZ = fullOriginZ;
		final int finalPlaceY = placeY;
		// Shared center anchor ensures all 4 quadrants evaluate the EXACT same biome in Structure.isValidBiome!
		BlockPos sharedAnchor = new BlockPos(centerX, finalPlaceY, centerZ);

		return Optional.of(new GenerationStub(sharedAnchor, builder ->
			builder.addPiece(new SchematicPiece(
				this.schematicPath,
				this.lootTableId,
				this.groundLocalY,
				this.placementMode,
				this.chestChance,
				this.foundationStyle,
				finalOriginX,
				finalPlaceY,
				finalOriginZ,
				fullW,
				fullH,
				fullL,
				finalQx,
				finalQz
			))
		));
	}

	private static boolean isOpenOceanFootprint(GenerationContext context, int cx, int cz, int radius, int seaLevel) {
		if (!MedievalBlocks.passesSurfaceBiomePreCheck(context, cx, cz)) {
			return false;
		}
		int[][] offsets = {
			{ 0, 0 },
			{ radius, 0 }, { -radius, 0 }, { 0, radius }, { 0, -radius },
			{ radius * 7 / 10, radius * 7 / 10 }, { -radius * 7 / 10, radius * 7 / 10 },
			{ radius * 7 / 10, -radius * 7 / 10 }, { -radius * 7 / 10, -radius * 7 / 10 }
		};
		for (int[] o : offsets) {
			int sx = cx + o[0];
			int sz = cz + o[1];
			int surf = context.chunkGenerator().getFirstOccupiedHeight(
				sx, sz, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState()
			);
			if (surf != seaLevel - 1) {
				return false;
			}
			int floor = context.chunkGenerator().getFirstOccupiedHeight(
				sx, sz, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState()
			);
			if (floor > seaLevel - 3) {
				return false;
			}
		}
		return true;
	}

	@Override
	public StructureType<?> type() {
		return ModStructures.SCHEMATIC_STRUCTURE;
	}
}

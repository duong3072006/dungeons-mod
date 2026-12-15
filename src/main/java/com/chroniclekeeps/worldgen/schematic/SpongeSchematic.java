package com.chroniclekeeps.worldgen.schematic;

import com.chroniclekeeps.ChronicleKeepsMod;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.Property;

import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.SoftReference;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe, memory-conscious cached loader for Sponge Schematic v2 & v3 (.schem) resources.
 *
 * Optimizations:
 * - SoftReference cache lets JVM reclaim ~30 MB of idle schematic arrays when not actively generating structures.
 * - Lightweight Dimensions header cache lets Structure.findGenerationPoint() query footprint sizes without
 *   holding full block arrays in RAM on rejected candidate chunks.
 * - Single-pass precomputed colMinY/colMaxY arrays eliminate per-chunk Y-major cache-thrashing scans.
 * - Precomputed paletteFlags bitmask avoids repeated BlockState.is(...) checks in inner chunk placement loops.
 */
public final class SpongeSchematic {
	public record Dimensions(int width, int height, int length) {
	}

	public static final byte FLAG_AIR = 1 << 0;
	public static final byte FLAG_WATER = 1 << 1;
	public static final byte FLAG_FLUID = 1 << 2;
	public static final byte FLAG_CHEST = 1 << 3;
	public static final byte FLAG_BARREL = 1 << 4;
	public static final byte FLAG_SPAWNER = 1 << 5;
	public static final byte FLAG_BED_HEAD = 1 << 6;

	private static final int STRONG_LRU_CAPACITY = 4;
	private static final Map<String, SoftReference<SpongeSchematic>> CACHE = new ConcurrentHashMap<>();
	private static final Map<String, SpongeSchematic> ACTIVE_LRU = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, SpongeSchematic> eldest) {
			return this.size() > STRONG_LRU_CAPACITY;
		}
	};
	private static final Map<String, Object> LOAD_LOCKS = new ConcurrentHashMap<>();
	private static final Map<String, Dimensions> DIMENSIONS_CACHE = new ConcurrentHashMap<>();

	/**
	 * Backport mapping for blocks introduced after Minecraft 1.21.1 (e.g., 1.21.4/1.21.5/1.21.9 schematics).
	 */
	private static final Map<String, String> COMPAT_BLOCK_MAP = Map.ofEntries(
		Map.entry("minecraft:pale_moss_block", "minecraft:clay"),
		Map.entry("minecraft:pale_moss_carpet", "minecraft:moss_carpet"),
		Map.entry("minecraft:pale_oak_planks", "minecraft:birch_planks"),
		Map.entry("minecraft:pale_oak_stairs", "minecraft:birch_stairs"),
		Map.entry("minecraft:pale_oak_slab", "minecraft:birch_slab"),
		Map.entry("minecraft:pale_oak_fence", "minecraft:birch_fence"),
		Map.entry("minecraft:pale_oak_fence_gate", "minecraft:birch_fence_gate"),
		Map.entry("minecraft:pale_oak_trapdoor", "minecraft:birch_trapdoor"),
		Map.entry("minecraft:pale_oak_door", "minecraft:birch_door"),
		Map.entry("minecraft:pale_oak_wall_sign", "minecraft:birch_wall_sign"),
		Map.entry("minecraft:pale_oak_sign", "minecraft:birch_sign"),
		Map.entry("minecraft:bush", "minecraft:azalea"),
		Map.entry("minecraft:firefly_bush", "minecraft:flowering_azalea"),
		Map.entry("minecraft:grass", "minecraft:short_grass"),
		Map.entry("minecraft:short_dry_grass", "minecraft:short_grass"),
		Map.entry("minecraft:tall_dry_grass", "minecraft:fern"),
		Map.entry("minecraft:wildflowers", "minecraft:pink_petals"),
		Map.entry("minecraft:leaf_litter", "minecraft:pink_petals"),
		Map.entry("minecraft:iron_chain", "minecraft:chain"),
		Map.entry("minecraft:oak_shelf", "minecraft:chiseled_bookshelf"),
		Map.entry("minecraft:exposed_lightning_rod", "minecraft:lightning_rod"),
		Map.entry("minecraft:weathered_lightning_rod", "minecraft:lightning_rod"),
		Map.entry("minecraft:oxidized_lightning_rod", "minecraft:lightning_rod"),
		Map.entry("minecraft:waxed_lightning_rod", "minecraft:lightning_rod"),
		Map.entry("minecraft:waxed_exposed_lightning_rod", "minecraft:lightning_rod"),
		Map.entry("minecraft:waxed_weathered_lightning_rod", "minecraft:lightning_rod"),
		Map.entry("minecraft:waxed_oxidized_lightning_rod", "minecraft:lightning_rod")
	);

	private final int width;
	private final int height;
	private final int length;
	private final BlockState[] palette;
	private final byte[] paletteFlags;
	private final short[] blocks;
	private final short[] colMinY;
	private final short[] colMaxY;
	private final int unresolvedCount;
	private final int sanitizedCount;
	private final int strippedPortalCount;

	private SpongeSchematic(
		int width,
		int height,
		int length,
		BlockState[] palette,
		byte[] paletteFlags,
		short[] blocks,
		short[] colMinY,
		short[] colMaxY,
		int unresolvedCount,
		int sanitizedCount,
		int strippedPortalCount
	) {
		this.width = width;
		this.height = height;
		this.length = length;
		this.palette = palette;
		this.paletteFlags = paletteFlags;
		this.blocks = blocks;
		this.colMinY = colMinY;
		this.colMaxY = colMaxY;
		this.unresolvedCount = unresolvedCount;
		this.sanitizedCount = sanitizedCount;
		this.strippedPortalCount = strippedPortalCount;
	}

	/**
	 * Lightweight metadata lookup for Structure.findGenerationPoint() so candidate-chunk checks
	 * never pin megabytes of block arrays in heap when a site is rejected.
	 */
	public static Dimensions readDimensions(String resourcePath) {
		Dimensions cached = DIMENSIONS_CACHE.get(resourcePath);
		if (cached != null) {
			return cached;
		}
		return DIMENSIONS_CACHE.computeIfAbsent(resourcePath, path -> {
			try (InputStream stream = SpongeSchematic.class.getResourceAsStream(path)) {
				if (stream == null) {
					throw new IllegalStateException("Schematic resource not found on classpath: " + path);
				}
				CompoundTag root = NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap());
				CompoundTag schematicTag = root.contains("Schematic", 10) ? root.getCompound("Schematic") : root;
				int w = Short.toUnsignedInt(schematicTag.getShort("Width"));
				int h = Short.toUnsignedInt(schematicTag.getShort("Height"));
				int l = Short.toUnsignedInt(schematicTag.getShort("Length"));
				if (w <= 0 || h <= 0 || l <= 0) {
					throw new IllegalStateException("Invalid schematic dimensions in " + path + ": " + w + "x" + h + "x" + l);
				}
				return new Dimensions(w, h, l);
			} catch (IOException e) {
				throw new IllegalStateException("Failed to read schematic header: " + path, e);
			}
		});
	}

	public static SpongeSchematic load(String resourcePath) {
		return load(resourcePath, false);
	}

	public static SpongeSchematic load(String resourcePath, boolean stripPortals) {
		String cacheKey = resourcePath + "|stripPortals=" + stripPortals;
		SoftReference<SpongeSchematic> ref = CACHE.get(cacheKey);
		SpongeSchematic cached = ref != null ? ref.get() : null;
		if (cached != null) {
			touchActiveLru(cacheKey, cached);
			return cached;
		}

		Object lock = LOAD_LOCKS.computeIfAbsent(cacheKey, k -> new Object());
		synchronized (lock) {
			ref = CACHE.get(cacheKey);
			cached = ref != null ? ref.get() : null;
			if (cached != null) {
				touchActiveLru(cacheKey, cached);
				return cached;
			}
			SpongeSchematic loaded = readFromResource(resourcePath, stripPortals);
			CACHE.put(cacheKey, new SoftReference<>(loaded));
			touchActiveLru(cacheKey, loaded);
			DIMENSIONS_CACHE.putIfAbsent(resourcePath, new Dimensions(loaded.width, loaded.height, loaded.length));
			return loaded;
		}
	}

	private static void touchActiveLru(String key, SpongeSchematic schematic) {
		synchronized (ACTIVE_LRU) {
			ACTIVE_LRU.put(key, schematic);
		}
	}

	public int width() {
		return this.width;
	}

	public int height() {
		return this.height;
	}

	public int length() {
		return this.length;
	}

	public int paletteSize() {
		return this.palette.length;
	}

	public int unresolvedCount() {
		return this.unresolvedCount;
	}

	public int sanitizedCount() {
		return this.sanitizedCount;
	}

	public int strippedPortalCount() {
		return this.strippedPortalCount;
	}

	public BlockState getBlockState(int x, int y, int z) {
		int index = (y * this.length + z) * this.width + x;
		return this.palette[Short.toUnsignedInt(this.blocks[index])];
	}

	public int getRawPaletteIndex(int x, int y, int z) {
		return Short.toUnsignedInt(this.blocks[(y * this.length + z) * this.width + x]);
	}

	public BlockState getPaletteState(int paletteIdx) {
		return this.palette[paletteIdx];
	}

	public byte getPaletteFlags(int paletteIdx) {
		return this.paletteFlags[paletteIdx];
	}

	public boolean isAir(int x, int y, int z) {
		int paletteIdx = Short.toUnsignedInt(this.blocks[(y * this.length + z) * this.width + x]);
		return (this.paletteFlags[paletteIdx] & FLAG_AIR) != 0;
	}

	/**
	 * Precomputed lowest non-air localY for column (x, z), or -1 if the entire column is air. O(1).
	 */
	public int getColMinY(int x, int z) {
		return this.colMinY[z * this.width + x];
	}

	/**
	 * Precomputed highest non-air localY for column (x, z), or -1 if the entire column is air. O(1).
	 */
	public int getColMaxY(int x, int z) {
		return this.colMaxY[z * this.width + x];
	}

	private static SpongeSchematic readFromResource(String resourcePath, boolean stripPortals) {
		try (InputStream stream = SpongeSchematic.class.getResourceAsStream(resourcePath)) {
			if (stream == null) {
				throw new IllegalStateException("Schematic resource not found on classpath: " + resourcePath);
			}
			CompoundTag root = NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap());
			return parse(root, resourcePath, stripPortals);
		} catch (IOException e) {
			throw new IllegalStateException("Failed to load schematic resource: " + resourcePath, e);
		}
	}

	private static SpongeSchematic parse(CompoundTag root, String sourceName, boolean stripPortals) {
		CompoundTag schematicTag = root.contains("Schematic", 10) ? root.getCompound("Schematic") : root;
		int width = Short.toUnsignedInt(schematicTag.getShort("Width"));
		int height = Short.toUnsignedInt(schematicTag.getShort("Height"));
		int length = Short.toUnsignedInt(schematicTag.getShort("Length"));
		if (width <= 0 || height <= 0 || length <= 0) {
			throw new IllegalStateException("Invalid schematic dimensions in " + sourceName + ": " + width + "x" + height + "x" + length);
		}

		CompoundTag blocksContainer = schematicTag.contains("Blocks", 10) ? schematicTag.getCompound("Blocks") : schematicTag;
		CompoundTag paletteTag = blocksContainer.getCompound("Palette");

		int maxId = 0;
		for (String key : paletteTag.getAllKeys()) {
			int id = paletteTag.getInt(key);
			if (id > maxId) {
				maxId = id;
			}
		}
		if (maxId >= 65535) {
			throw new IllegalStateException("Schematic palette exceeds 65535 entries: " + sourceName);
		}

		BlockState[] palette = new BlockState[maxId + 1];
		Arrays.fill(palette, Blocks.AIR.defaultBlockState());

		int[] unresolvedCounter = new int[1];
		int airPaletteIndex = -1;
		for (String stateStr : paletteTag.getAllKeys()) {
			int id = paletteTag.getInt(stateStr);
			if (id >= 0 && id < palette.length) {
				BlockState parsed = parseBlockState(stateStr, unresolvedCounter);
				palette[id] = parsed;
				if (airPaletteIndex < 0 && parsed.is(Blocks.AIR)) {
					airPaletteIndex = id;
				}
			}
		}

		if (airPaletteIndex < 0) {
			palette = Arrays.copyOf(palette, palette.length + 1);
			airPaletteIndex = palette.length - 1;
			palette[airPaletteIndex] = Blocks.AIR.defaultBlockState();
		}

		byte[] paletteFlags = new byte[palette.length];
		boolean[] isPortalPalette = stripPortals ? new boolean[palette.length] : null;
		for (int i = 0; i < palette.length; i++) {
			BlockState st = palette[i];
			byte flags = 0;
			if (st.isAir()) flags |= FLAG_AIR;
			if (st.is(Blocks.WATER)) flags |= FLAG_WATER;
			if (!st.getFluidState().isEmpty()) flags |= FLAG_FLUID;
			if (st.is(Blocks.CHEST)) flags |= FLAG_CHEST;
			if (st.is(Blocks.BARREL)) flags |= FLAG_BARREL;
			if (st.is(Blocks.SPAWNER)) flags |= FLAG_SPAWNER;
			if (st.getBlock() instanceof BedBlock && st.getValue(BedBlock.PART) == BedPart.HEAD) flags |= FLAG_BED_HEAD;
			paletteFlags[i] = flags;
			if (stripPortals && (st.is(Blocks.END_PORTAL_FRAME) || st.is(Blocks.END_PORTAL) || st.is(Blocks.NETHER_PORTAL))) {
				isPortalPalette[i] = true;
			}
		}

		byte[] rawData = blocksContainer.contains("Data", 7)
			? blocksContainer.getByteArray("Data")
			: blocksContainer.getByteArray("BlockData");
		int expectedCount = width * height * length;
		short[] blocks = new short[expectedCount];

		int outIdx = 0;
		int inIdx = 0;
		int dataLen = rawData.length;
		int strippedPortals = 0;
		short airShort = (short) airPaletteIndex;
		while (inIdx < dataLen && outIdx < expectedCount) {
			int value = 0;
			int shift = 0;
			while (inIdx < dataLen) {
				int b = rawData[inIdx++] & 0xFF;
				value |= (b & 0x7F) << shift;
				if ((b & 0x80) == 0) {
					break;
				}
				shift += 7;
				if (shift > 35) {
					throw new IllegalStateException("Malformed varint in schematic BlockData: " + sourceName);
				}
			}
			if (value < 0 || value >= palette.length) {
				blocks[outIdx++] = airShort;
			} else if (stripPortals && isPortalPalette[value]) {
				blocks[outIdx++] = airShort;
				strippedPortals++;
			} else {
				blocks[outIdx++] = (short) value;
			}
		}

		int sanitized = sanitizeFloatingAttachables(width, height, length, palette, paletteFlags, blocks, airShort);
		ChestPairResult chestPairResult = pairAdjacentSingleChests(width, height, length, palette, paletteFlags, blocks);
		palette = chestPairResult.palette;
		paletteFlags = chestPairResult.paletteFlags;

		// Single cache-friendly linear Y-outer, Z-mid, X-inner pass to precompute exact column bounds [colMinY..colMaxY]
		int colCount = width * length;
		short[] colMinY = new short[colCount];
		short[] colMaxY = new short[colCount];
		Arrays.fill(colMinY, (short) -1);
		Arrays.fill(colMaxY, (short) -1);
		for (int y = 0; y < height; y++) {
			short sy = (short) y;
			int layerOffset = y * colCount;
			for (int col = 0; col < colCount; col++) {
				int pIdx = Short.toUnsignedInt(blocks[layerOffset + col]);
				if ((paletteFlags[pIdx] & FLAG_AIR) == 0) {
					if (colMinY[col] < 0) {
						colMinY[col] = sy;
					}
					colMaxY[col] = sy;
				}
			}
		}

		ChronicleKeepsMod.LOGGER.info(
			"Loaded schematic {} ({}x{}x{}, palette={}, unresolved={}, sanitizedFloating={}, pairedDoubleChests={}, strippedPortals={})",
			sourceName, width, height, length, palette.length, unresolvedCounter[0], sanitized, chestPairResult.pairedCount, strippedPortals
		);
		return new SpongeSchematic(
			width, height, length, palette, paletteFlags, blocks, colMinY, colMaxY,
			unresolvedCounter[0], sanitized, strippedPortals
		);
	}

	private static int sanitizeFloatingAttachables(
		int width,
		int height,
		int length,
		BlockState[] palette,
		byte[] paletteFlags,
		short[] blocks,
		short airPaletteIndex
	) {
		// Pre-flag which palette entries are attachable types so 99% of blocks skip all instanceof checks!
		boolean[] needsCheck = new boolean[palette.length];
		boolean anyAttachable = false;
		for (int i = 0; i < palette.length; i++) {
			if ((paletteFlags[i] & FLAG_AIR) != 0) {
				continue;
			}
			Block b = palette[i].getBlock();
			if (b instanceof WallSignBlock
				|| b instanceof WallBannerBlock
				|| b instanceof WallTorchBlock
				|| b instanceof LadderBlock
				|| b instanceof TripWireHookBlock
				|| b instanceof FaceAttachedHorizontalDirectionalBlock
				|| b instanceof StandingSignBlock
				|| b instanceof CeilingHangingSignBlock
				|| b instanceof WallHangingSignBlock
				|| b instanceof LanternBlock) {
				needsCheck[i] = true;
				anyAttachable = true;
			}
		}
		if (!anyAttachable) {
			return 0;
		}

		int removed = 0;
		for (int y = 0; y < height; y++) {
			for (int z = 0; z < length; z++) {
				int rowOffset = (y * length + z) * width;
				for (int x = 0; x < width; x++) {
					int pIdx = Short.toUnsignedInt(blocks[rowOffset + x]);
					if (!needsCheck[pIdx]) {
						continue;
					}
					if (!hasValidAttachmentSupport(x, y, z, width, height, length, palette, paletteFlags, blocks, palette[pIdx])) {
						blocks[rowOffset + x] = airPaletteIndex;
						removed++;
					}
				}
			}
		}
		return removed;
	}

	private record ChestPairResult(BlockState[] palette, byte[] paletteFlags, int pairedCount) {
	}

	/**
	 * Automatically merges adjacent side-by-side single chests sharing the same block type, facing,
	 * and waterlogged state into proper Minecraft double chests (ChestType.LEFT + ChestType.RIGHT).
	 * Because SchematicPiece writes blocks with UPDATE_KNOWN_SHAPE, WorldEdit/Litematica schematics
	 * that exported rows of adjacent type=single chests would otherwise remain permanently unmerged.
	 */
	private static ChestPairResult pairAdjacentSingleChests(
		int width,
		int height,
		int length,
		BlockState[] palette,
		byte[] paletteFlags,
		short[] blocks
	) {
		boolean[] isSingleChest = new boolean[palette.length];
		boolean anySingleChest = false;
		for (int i = 0; i < palette.length; i++) {
			BlockState st = palette[i];
			if ((st.is(Blocks.CHEST) || st.is(Blocks.TRAPPED_CHEST))
				&& st.hasProperty(ChestBlock.TYPE)
				&& st.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
				isSingleChest[i] = true;
				anySingleChest = true;
			}
		}
		if (!anySingleChest) {
			return new ChestPairResult(palette, paletteFlags, 0);
		}

		java.util.List<BlockState> extPalette = new java.util.ArrayList<>(palette.length + 16);
		java.util.List<Byte> extFlags = new java.util.ArrayList<>(paletteFlags.length + 16);
		java.util.Map<BlockState, Integer> stateToIdx = new java.util.HashMap<>(palette.length * 2);
		for (int i = 0; i < palette.length; i++) {
			extPalette.add(palette[i]);
			extFlags.add(paletteFlags[i]);
			stateToIdx.putIfAbsent(palette[i], i);
		}

		// Precompute LEFT / RIGHT palette indices for every single-chest palette entry
		int[] leftIdxMap = new int[palette.length];
		int[] rightIdxMap = new int[palette.length];
		Arrays.fill(leftIdxMap, -1);
		Arrays.fill(rightIdxMap, -1);
		for (int i = 0; i < palette.length; i++) {
			if (!isSingleChest[i]) continue;
			BlockState st = palette[i];
			BlockState leftState = st.setValue(ChestBlock.TYPE, ChestType.LEFT);
			BlockState rightState = st.setValue(ChestBlock.TYPE, ChestType.RIGHT);
			leftIdxMap[i] = getOrAddChestPaletteIdx(leftState, paletteFlags[i], extPalette, extFlags, stateToIdx);
			rightIdxMap[i] = getOrAddChestPaletteIdx(rightState, paletteFlags[i], extPalette, extFlags, stateToIdx);
		}

		int paired = 0;
		for (int y = 0; y < height; y++) {
			int layerOffset = y * length * width;
			for (int z = 0; z < length; z++) {
				int rowOffset = layerOffset + z * width;
				for (int x = 0; x < width; x++) {
					int pIdx = Short.toUnsignedInt(blocks[rowOffset + x]);
					if (pIdx >= isSingleChest.length || !isSingleChest[pIdx]) {
						continue;
					}
					BlockState st = palette[pIdx];
					Direction cw = st.getValue(ChestBlock.FACING).getClockWise();
					int nx = x + cw.getStepX();
					int nz = z + cw.getStepZ();
					if (nx < 0 || nx >= width || nz < 0 || nz >= length) {
						continue;
					}
					int neighborOffset = layerOffset + nz * width + nx;
					int nIdx = Short.toUnsignedInt(blocks[neighborOffset]);
					if (nIdx == pIdx) {
						// Exact same chest block, facing, waterlogged, and both currently SINGLE -> merge into double chest!
						blocks[rowOffset + x] = (short) leftIdxMap[pIdx];
						blocks[neighborOffset] = (short) rightIdxMap[pIdx];
						paired++;
					}
				}
			}
		}

		if (paired == 0) {
			return new ChestPairResult(palette, paletteFlags, 0);
		}
		BlockState[] newPal = extPalette.toArray(new BlockState[0]);
		byte[] newFlags = new byte[extFlags.size()];
		for (int i = 0; i < extFlags.size(); i++) {
			newFlags[i] = extFlags.get(i);
		}
		return new ChestPairResult(newPal, newFlags, paired);
	}

	private static int getOrAddChestPaletteIdx(
		BlockState target,
		byte flags,
		java.util.List<BlockState> extPalette,
		java.util.List<Byte> extFlags,
		java.util.Map<BlockState, Integer> stateToIdx
	) {
		Integer existing = stateToIdx.get(target);
		if (existing != null) {
			return existing;
		}
		int idx = extPalette.size();
		extPalette.add(target);
		extFlags.add(flags);
		stateToIdx.put(target, idx);
		return idx;
	}

	private static boolean hasValidAttachmentSupport(
		int x,
		int y,
		int z,
		int width,
		int height,
		int length,
		BlockState[] palette,
		byte[] paletteFlags,
		short[] blocks,
		BlockState state
	) {
		Block block = state.getBlock();

		if (block instanceof WallSignBlock) {
			Direction supportDir = state.getValue(WallSignBlock.FACING).getOpposite();
			return isSolidSupport(x + supportDir.getStepX(), y, z + supportDir.getStepZ(), width, height, length, palette, paletteFlags, blocks);
		}
		if (block instanceof WallBannerBlock) {
			Direction supportDir = state.getValue(WallBannerBlock.FACING).getOpposite();
			return isSolidSupport(x + supportDir.getStepX(), y, z + supportDir.getStepZ(), width, height, length, palette, paletteFlags, blocks);
		}
		if (block instanceof WallTorchBlock) {
			Direction supportDir = state.getValue(WallTorchBlock.FACING).getOpposite();
			return isSolidSupport(x + supportDir.getStepX(), y, z + supportDir.getStepZ(), width, height, length, palette, paletteFlags, blocks);
		}
		if (block instanceof LadderBlock) {
			Direction supportDir = state.getValue(LadderBlock.FACING).getOpposite();
			if (isSolidSupport(x + supportDir.getStepX(), y, z + supportDir.getStepZ(), width, height, length, palette, paletteFlags, blocks)) {
				return true;
			}
			Direction left = state.getValue(LadderBlock.FACING).getClockWise();
			Direction right = left.getOpposite();
			return isSolidSupport(x + left.getStepX(), y, z + left.getStepZ(), width, height, length, palette, paletteFlags, blocks)
				&& isSolidSupport(x + right.getStepX(), y, z + right.getStepZ(), width, height, length, palette, paletteFlags, blocks);
		}
		if (block instanceof TripWireHookBlock) {
			Direction supportDir = state.getValue(TripWireHookBlock.FACING).getOpposite();
			return isSolidSupport(x + supportDir.getStepX(), y, z + supportDir.getStepZ(), width, height, length, palette, paletteFlags, blocks);
		}
		if (block instanceof FaceAttachedHorizontalDirectionalBlock) {
			AttachFace face = state.getValue(FaceAttachedHorizontalDirectionalBlock.FACE);
			if (face == AttachFace.FLOOR) {
				return isSolidSupport(x, y - 1, z, width, height, length, palette, paletteFlags, blocks);
			}
			if (face == AttachFace.CEILING) {
				return isSolidSupport(x, y + 1, z, width, height, length, palette, paletteFlags, blocks);
			}
			Direction supportDir = state.getValue(FaceAttachedHorizontalDirectionalBlock.FACING).getOpposite();
			return isSolidSupport(x + supportDir.getStepX(), y, z + supportDir.getStepZ(), width, height, length, palette, paletteFlags, blocks);
		}
		if (block instanceof StandingSignBlock) {
			return isSolidSupport(x, y - 1, z, width, height, length, palette, paletteFlags, blocks);
		}
		if (block instanceof CeilingHangingSignBlock) {
			return isSolidSupport(x, y + 1, z, width, height, length, palette, paletteFlags, blocks);
		}
		if (block instanceof WallHangingSignBlock) {
			return isSolidSupport(x + 1, y, z, width, height, length, palette, paletteFlags, blocks)
				|| isSolidSupport(x - 1, y, z, width, height, length, palette, paletteFlags, blocks)
				|| isSolidSupport(x, y, z + 1, width, height, length, palette, paletteFlags, blocks)
				|| isSolidSupport(x, y, z - 1, width, height, length, palette, paletteFlags, blocks)
				|| isSolidSupport(x, y + 1, z, width, height, length, palette, paletteFlags, blocks);
		}
		if (block instanceof LanternBlock) {
			int dy = state.getValue(LanternBlock.HANGING) ? 1 : -1;
			return isSolidSupport(x, y + dy, z, width, height, length, palette, paletteFlags, blocks);
		}

		return true;
	}

	private static boolean isSolidSupport(
		int x,
		int y,
		int z,
		int width,
		int height,
		int length,
		BlockState[] palette,
		byte[] paletteFlags,
		short[] blocks
	) {
		if (x < 0 || x >= width || y < 0 || y >= height || z < 0 || z >= length) {
			return false;
		}
		int pIdx = Short.toUnsignedInt(blocks[(y * length + z) * width + x]);
		if ((paletteFlags[pIdx] & (FLAG_AIR | FLAG_FLUID)) != 0) {
			return false;
		}
		return !palette[pIdx].is(Blocks.LIGHT);
	}

	private static BlockState parseBlockState(String raw, int[] unresolvedCounter) {
		int bracketIdx = raw.indexOf('[');
		String rawBlockId = bracketIdx >= 0 ? raw.substring(0, bracketIdx) : raw;
		String mappedBlockId = COMPAT_BLOCK_MAP.getOrDefault(rawBlockId, rawBlockId);
		ResourceLocation location = ResourceLocation.tryParse(mappedBlockId);
		Optional<Block> blockOpt = location != null ? BuiltInRegistries.BLOCK.getOptional(location) : Optional.empty();
		if (blockOpt.isEmpty()) {
			unresolvedCounter[0]++;
			ChronicleKeepsMod.LOGGER.warn("Unknown block in schematic palette: {}", raw);
			return Blocks.AIR.defaultBlockState();
		}

		Block block = blockOpt.get();
		BlockState state = block.defaultBlockState();

		if (bracketIdx >= 0 && raw.endsWith("]")) {
			String propsSegment = raw.substring(bracketIdx + 1, raw.length() - 1);
			if (!propsSegment.isEmpty()) {
				StateDefinition<Block, BlockState> definition = block.getStateDefinition();
				String[] pairs = propsSegment.split(",");
				for (String pair : pairs) {
					int eq = pair.indexOf('=');
					if (eq <= 0 || eq >= pair.length() - 1) {
						unresolvedCounter[0]++;
						ChronicleKeepsMod.LOGGER.warn("Malformed block property '{}' in '{}'", pair, raw);
						continue;
					}
					String propName = pair.substring(0, eq).trim();
					String propValue = pair.substring(eq + 1).trim();
					Property<?> property = definition.getProperty(propName);
					if (property == null) {
						if (!mappedBlockId.equals(rawBlockId)) {
							continue;
						}
						unresolvedCounter[0]++;
						ChronicleKeepsMod.LOGGER.warn("Unknown property '{}' on block '{}' in '{}'", propName, mappedBlockId, raw);
						continue;
					}
					state = applyProperty(state, property, propValue, raw, unresolvedCounter);
				}
			}
		}

		if (state.hasProperty(LeavesBlock.PERSISTENT)) {
			state = state.setValue(LeavesBlock.PERSISTENT, true);
		}

		return state;
	}

	private static <T extends Comparable<T>> BlockState applyProperty(
		BlockState state,
		Property<T> property,
		String valueStr,
		String raw,
		int[] unresolvedCounter
	) {
		Optional<T> parsed = property.getValue(valueStr);
		if (parsed.isEmpty()) {
			unresolvedCounter[0]++;
			ChronicleKeepsMod.LOGGER.warn("Invalid value '{}' for property '{}' in '{}'", valueStr, property.getName(), raw);
			return state;
		}
		return state.setValue(property, parsed.get());
	}
}

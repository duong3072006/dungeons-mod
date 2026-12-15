package com.chroniclekeeps.worldgen.placement;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.mixin.ChunkGeneratorStructureStateAccessor;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;

/**
 * O(1), zero-deadlock Vanilla & cross-set structure anti-overlap guard for all Chronicle Keeps structures.
 *
 * Strict acyclic priority DAG (zero mutual cancellation, zero CompletableFuture.join() deadlocks):
 *  - Overworld Megadungeons (`overworld_dungeons`) avoid all major Vanilla sets (10 chunks).
 *  - Grand Villages (`chroniclekeeps_villages`, radius ~5 chunks incl. gates) avoid Overworld megadungeons (12 chunks),
 *    Vanilla villages (10 chunks), and Woodland Mansions (12 chunks).
 *  - Minor Vanilla surface structures (`pillager_outposts`, `desert_pyramids`, `jungle_temples`, `swamp_huts`,
 *    `igloos`, `ruined_portals`, `trial_chambers`) yield cleanly within 10 chunks of `chroniclekeeps_villages`
 *    so they never overwrite village streets, gates, houses, or plazas.
 *  - Chronicle Keeps macro cities & keeps yield to both `overworld_dungeons` and `chroniclekeeps_villages` (16 chunks).
 *  - Micro Landmarks (`overworld_landmarks`) and Chill Photo Spots (`chill_photo_spots`) yield within 10 chunks
 *    of `chroniclekeeps_villages` (covering the full village diameter + entrance gates) and avoid megadungeons,
 *    vanilla villages, and macro cities.
 */
public final class VanillaStructureExclusion {
	public static final int VANILLA_EXCLUSION_CHUNKS = 10;
	public static final int DUNGEON_TO_KEEP_EXCLUSION_CHUNKS = 16;
	public static final int MACRO_CITY_EXCLUSION_CHUNKS = 16;

	public static final int GRAND_VILLAGE_DUNGEON_EXCLUSION_CHUNKS = 12;
	public static final int GRAND_VILLAGE_VANILLA_VILLAGE_EXCLUSION_CHUNKS = 10;
	public static final int GRAND_VILLAGE_MANSION_EXCLUSION_CHUNKS = 12;
	public static final int VANILLA_MINOR_TO_GRAND_VILLAGE_CHUNKS = 10;

	public static final int LANDMARK_GRAND_VILLAGE_EXCLUSION_CHUNKS = 10;
	public static final int LANDMARK_VANILLA_VILLAGE_EXCLUSION_CHUNKS = 5;
	public static final int LANDMARK_MACRO_EXCLUSION_CHUNKS = 8;

	public static final int PHOTO_SPOT_DUNGEON_EXCLUSION_CHUNKS = 6;
	public static final int PHOTO_SPOT_GRAND_VILLAGE_EXCLUSION_CHUNKS = 10;
	public static final int PHOTO_SPOT_VANILLA_VILLAGE_EXCLUSION_CHUNKS = 5;
	public static final int PHOTO_SPOT_MACRO_EXCLUSION_CHUNKS = 8;
	public static final int PHOTO_SPOT_LANDMARK_EXCLUSION_CHUNKS = 2;

	private static final ResourceLocation VANILLA_VILLAGES = ResourceLocation.withDefaultNamespace("villages");
	private static final ResourceLocation VANILLA_PILLAGER_OUTPOSTS = ResourceLocation.withDefaultNamespace("pillager_outposts");
	private static final ResourceLocation VANILLA_WOODLAND_MANSIONS = ResourceLocation.withDefaultNamespace("woodland_mansions");
	private static final ResourceLocation VANILLA_RUINED_PORTALS = ResourceLocation.withDefaultNamespace("ruined_portals");
	private static final ResourceLocation VANILLA_NETHER_COMPLEXES = ResourceLocation.withDefaultNamespace("nether_complexes");
	public static final int NETHER_LANDMARK_COMPLEX_EXCLUSION_CHUNKS = 6;

	private static final Set<ResourceLocation> VANILLA_OVERWORLD_SETS = Set.of(
		VANILLA_VILLAGES,
		ResourceLocation.withDefaultNamespace("ocean_monuments"),
		ResourceLocation.withDefaultNamespace("trial_chambers"),
		ResourceLocation.withDefaultNamespace("ancient_cities"),
		ResourceLocation.withDefaultNamespace("strongholds"),
		VANILLA_WOODLAND_MANSIONS,
		VANILLA_PILLAGER_OUTPOSTS,
		ResourceLocation.withDefaultNamespace("desert_pyramids"),
		ResourceLocation.withDefaultNamespace("jungle_temples"),
		ResourceLocation.withDefaultNamespace("swamp_huts"),
		ResourceLocation.withDefaultNamespace("igloos"),
		VANILLA_RUINED_PORTALS
	);

	/**
	 * Minor/isolated Vanilla sets that yield to Chronicle Keeps Grand Villages (one-way DAG edge, zero cycles)
	 * so pyramids, witch huts, igloos, outposts, jungle temples, and ruined portals never spawn inside our villages.
	 */
	private static final Set<ResourceLocation> VANILLA_SETS_YIELDING_TO_GRAND_VILLAGES = Set.of(
		VANILLA_PILLAGER_OUTPOSTS,
		ResourceLocation.withDefaultNamespace("desert_pyramids"),
		ResourceLocation.withDefaultNamespace("jungle_temples"),
		ResourceLocation.withDefaultNamespace("swamp_huts"),
		ResourceLocation.withDefaultNamespace("igloos"),
		VANILLA_RUINED_PORTALS,
		ResourceLocation.withDefaultNamespace("trial_chambers")
	);

	private static final ResourceLocation OVERWORLD_DUNGEONS = ChronicleKeepsMod.id("overworld_dungeons");
	private static final ResourceLocation NETHER_DUNGEONS = ChronicleKeepsMod.id("nether_dungeons");
	private static final ResourceLocation END_DUNGEONS = ChronicleKeepsMod.id("end_dungeons");
	private static final ResourceLocation OVERWORLD_LANDMARKS = ChronicleKeepsMod.id("overworld_landmarks");
	private static final ResourceLocation NETHER_LANDMARKS = ChronicleKeepsMod.id("nether_landmarks");
	private static final ResourceLocation CHILL_PHOTO_SPOTS = ChronicleKeepsMod.id("chill_photo_spots");
	private static final ResourceLocation NETHER_PHOTO_SPOTS = ChronicleKeepsMod.id("nether_photo_spots");
	private static final ResourceLocation CHRONICLEKEEPS_VILLAGES = ChronicleKeepsMod.id("chroniclekeeps_villages");
	private static final ResourceLocation CHRONICLE_KEEPS = ChronicleKeepsMod.id("chronicle_keeps");
	private static final ResourceLocation BROKEN_HOLY_SWORD = ChronicleKeepsMod.id("broken_holy_sword");
	private static final ResourceLocation CHERRY_DRAGON_PAVILION = ChronicleKeepsMod.id("cherry_dragon_pavilion");
	private static final ResourceLocation CANARY_CIV = ChronicleKeepsMod.id("canary_civ");
	public static final int CANARY_CIV_EXCLUSION_CHUNKS = 12;

	/**
	 * Ordered list of Overworld Chronicle Keeps macro sets (strict DAG: lower-priority sets yield to higher-priority sets).
	 */
	private static final List<ResourceLocation> OVERWORLD_PRIORITY_ORDER = List.of(
		OVERWORLD_DUNGEONS,
		CHRONICLEKEEPS_VILLAGES,
		CHRONICLE_KEEPS,
		ChronicleKeepsMod.id("havara_elven_village"),
		ChronicleKeepsMod.id("medieval_city"),
		ChronicleKeepsMod.id("ancient_grove_sanctuary"),
		ChronicleKeepsMod.id("volcanic_island"),
		ChronicleKeepsMod.id("imperial_japan_citadel")
	);

	private static final Map<ChunkGeneratorStructureState, WorldLookup> CACHE =
		Collections.synchronizedMap(new WeakHashMap<>());

	private VanillaStructureExclusion() {
	}

	private record GuardTarget(StructurePlacement placement, int chunkRadius) {
	}

	private static final class WorldLookup {
		final IdentityHashMap<StructurePlacement, ResourceLocation> placementToId = new IdentityHashMap<>();
		final IdentityHashMap<StructurePlacement, List<GuardTarget>> guardsByPlacement = new IdentityHashMap<>();
	}

	/**
	 * Returns true if (chunkX, chunkZ) is clear of all protected Vanilla and higher-priority Chronicle Keeps sets.
	 */
	public static boolean isChunkClear(
		StructurePlacement self,
		ChunkGeneratorStructureState state,
		int chunkX,
		int chunkZ
	) {
		WorldLookup lookup = getLookup(state);
		List<GuardTarget> guards = lookup.guardsByPlacement.get(self);
		if (guards == null || guards.isEmpty()) {
			return true;
		}
		for (int i = 0, n = guards.size(); i < n; i++) {
			GuardTarget target = guards.get(i);
			if (isNearPlacement(state, target.placement(), chunkX, chunkZ, target.chunkRadius())) {
				return false;
			}
		}
		return true;
	}

	private static WorldLookup getLookup(ChunkGeneratorStructureState state) {
		WorldLookup existing = CACHE.get(state);
		if (existing != null) {
			return existing;
		}
		WorldLookup built = buildLookup(state);
		synchronized (CACHE) {
			WorldLookup prev = CACHE.get(state);
			if (prev != null) {
				return prev;
			}
			CACHE.put(state, built);
			return built;
		}
	}

	private static WorldLookup buildLookup(ChunkGeneratorStructureState state) {
		WorldLookup lookup = new WorldLookup();
		List<StructurePlacement> vanillaPlacements = new ArrayList<>();
		Map<ResourceLocation, StructurePlacement> vanillaById = new java.util.HashMap<>();
		StructurePlacement villagesPlacement = null;
		StructurePlacement mansionsPlacement = null;
		StructurePlacement netherComplexesPlacement = null;
		Map<ResourceLocation, StructurePlacement> ckById = new java.util.HashMap<>();

		for (Holder<StructureSet> holder : state.possibleStructureSets()) {
			ResourceLocation id = holder.unwrapKey().map(ResourceKey::location).orElse(null);
			if (id == null) {
				continue;
			}
			StructurePlacement placement = holder.value().placement();
			lookup.placementToId.put(placement, id);
			if (id.equals(VANILLA_NETHER_COMPLEXES)) {
				netherComplexesPlacement = placement;
			} else if (VANILLA_OVERWORLD_SETS.contains(id)) {
				vanillaById.put(id, placement);
				if (!id.equals(VANILLA_RUINED_PORTALS)) {
					vanillaPlacements.add(placement);
				}
				if (id.equals(VANILLA_VILLAGES)) {
					villagesPlacement = placement;
				} else if (id.equals(VANILLA_WOODLAND_MANSIONS)) {
					mansionsPlacement = placement;
				}
			} else if (ChronicleKeepsMod.MOD_ID.equals(id.getNamespace())) {
				ckById.put(id, placement);
			}
		}

		// 1. Protect Chronicle Keeps Grand Villages & Canary Ring Citadel from minor Vanilla surface structures
		StructurePlacement ckVillagesPlacement = ckById.get(CHRONICLEKEEPS_VILLAGES);
		StructurePlacement canaryPlacement = ckById.get(CANARY_CIV);
		if (ckVillagesPlacement != null || canaryPlacement != null) {
			List<GuardTarget> minorVanillaGuards = new ArrayList<>(2);
			if (ckVillagesPlacement != null) {
				minorVanillaGuards.add(new GuardTarget(ckVillagesPlacement, VANILLA_MINOR_TO_GRAND_VILLAGE_CHUNKS));
			}
			if (canaryPlacement != null) {
				minorVanillaGuards.add(new GuardTarget(canaryPlacement, CANARY_CIV_EXCLUSION_CHUNKS));
			}
			List<GuardTarget> frozenMinorGuards = List.copyOf(minorVanillaGuards);
			for (ResourceLocation vId : VANILLA_SETS_YIELDING_TO_GRAND_VILLAGES) {
				StructurePlacement vPlacement = vanillaById.get(vId);
				if (vPlacement != null) {
					lookup.guardsByPlacement.put(vPlacement, frozenMinorGuards);
				}
			}
		}

		// Collect Chronicle Keeps macro cities/keeps (indices >= 2) + Canary Ring Citadel + Broken Holy Sword so landmarks & photo spots never touch them
		List<StructurePlacement> macroCityPlacements = new ArrayList<>(9);
		for (int p = 2; p < OVERWORLD_PRIORITY_ORDER.size(); p++) {
			StructurePlacement macro = ckById.get(OVERWORLD_PRIORITY_ORDER.get(p));
			if (macro != null) {
				macroCityPlacements.add(macro);
			}
		}
		if (canaryPlacement != null) {
			macroCityPlacements.add(canaryPlacement);
		}
		StructurePlacement brokenSwordPlacement = ckById.get(BROKEN_HOLY_SWORD);
		if (brokenSwordPlacement != null) {
			macroCityPlacements.add(brokenSwordPlacement);
		}

		// 2. Build O(1) guard lists for every Chronicle Keeps StructureSet
		for (Map.Entry<ResourceLocation, StructurePlacement> entry : ckById.entrySet()) {
			ResourceLocation id = entry.getKey();
			StructurePlacement self = entry.getValue();
			if (id.equals(NETHER_DUNGEONS) || id.equals(END_DUNGEONS)) {
				continue;
			}

			// Nether landmarks: avoid Nether Fortress & Bastion Remnant (minecraft:nether_complexes, 6 chunks)
			if (id.equals(NETHER_LANDMARKS)) {
				if (netherComplexesPlacement != null) {
					lookup.guardsByPlacement.put(
						self,
						List.of(new GuardTarget(netherComplexesPlacement, NETHER_LANDMARK_COMPLEX_EXCLUSION_CHUNKS))
					);
				}
				continue;
			}

			// Nether chill photo spots: keep clear of Nether megadungeons & micro landmarks
			if (id.equals(NETHER_PHOTO_SPOTS)) {
				List<GuardTarget> npGuards = new ArrayList<>(2);
				StructurePlacement nDungeons = ckById.get(NETHER_DUNGEONS);
				if (nDungeons != null) {
					npGuards.add(new GuardTarget(nDungeons, PHOTO_SPOT_DUNGEON_EXCLUSION_CHUNKS));
				}
				StructurePlacement nLandmarks = ckById.get(NETHER_LANDMARKS);
				if (nLandmarks != null) {
					npGuards.add(new GuardTarget(nLandmarks, PHOTO_SPOT_LANDMARK_EXCLUSION_CHUNKS));
				}
				if (!npGuards.isEmpty()) {
					lookup.guardsByPlacement.put(self, List.copyOf(npGuards));
				}
				continue;
			}

			// Overworld chill photo spots: full 10-chunk buffer around Grand Villages + megadungeons, vanilla villages, macros & landmarks
			if (id.equals(CHILL_PHOTO_SPOTS)) {
				List<GuardTarget> psGuards = new ArrayList<>(10);
				StructurePlacement owDungeons = ckById.get(OVERWORLD_DUNGEONS);
				if (owDungeons != null) {
					psGuards.add(new GuardTarget(owDungeons, PHOTO_SPOT_DUNGEON_EXCLUSION_CHUNKS));
				}
				if (ckVillagesPlacement != null) {
					psGuards.add(new GuardTarget(ckVillagesPlacement, PHOTO_SPOT_GRAND_VILLAGE_EXCLUSION_CHUNKS));
				}
				if (villagesPlacement != null) {
					psGuards.add(new GuardTarget(villagesPlacement, PHOTO_SPOT_VANILLA_VILLAGE_EXCLUSION_CHUNKS));
				}
				for (StructurePlacement macro : macroCityPlacements) {
					psGuards.add(new GuardTarget(macro, PHOTO_SPOT_MACRO_EXCLUSION_CHUNKS));
				}
				StructurePlacement owLandmarks = ckById.get(OVERWORLD_LANDMARKS);
				if (owLandmarks != null) {
					psGuards.add(new GuardTarget(owLandmarks, PHOTO_SPOT_LANDMARK_EXCLUSION_CHUNKS));
				}
				if (!psGuards.isEmpty()) {
					lookup.guardsByPlacement.put(self, List.copyOf(psGuards));
				}
				continue;
			}

			// Overworld micro landmarks: full 10-chunk exclusion around Grand Villages (covers entire village + entrance gates!)
			if (id.equals(OVERWORLD_LANDMARKS)) {
				List<GuardTarget> lmGuards = new ArrayList<>(8);
				if (ckVillagesPlacement != null) {
					lmGuards.add(new GuardTarget(ckVillagesPlacement, LANDMARK_GRAND_VILLAGE_EXCLUSION_CHUNKS));
				}
				if (villagesPlacement != null) {
					lmGuards.add(new GuardTarget(villagesPlacement, LANDMARK_VANILLA_VILLAGE_EXCLUSION_CHUNKS));
				}
				for (StructurePlacement macro : macroCityPlacements) {
					lmGuards.add(new GuardTarget(macro, LANDMARK_MACRO_EXCLUSION_CHUNKS));
				}
				if (!lmGuards.isEmpty()) {
					lookup.guardsByPlacement.put(self, List.copyOf(lmGuards));
				}
				continue;
			}

			// Broken Holy Sword (rare Badlands monument): only guard against megadungeons (8), CK villages (8), and Vanilla villages (6)
			// Avoids false-blocking from 15+ unrelated ocean/snow/jungle/macro potential grids so /locate finds it reliably in Badlands!
			if (id.equals(BROKEN_HOLY_SWORD)) {
				List<GuardTarget> swordGuards = new ArrayList<>(3);
				StructurePlacement owDungeons = ckById.get(OVERWORLD_DUNGEONS);
				if (owDungeons != null) {
					swordGuards.add(new GuardTarget(owDungeons, 8));
				}
				if (ckVillagesPlacement != null) {
					swordGuards.add(new GuardTarget(ckVillagesPlacement, 8));
				}
				if (villagesPlacement != null) {
					swordGuards.add(new GuardTarget(villagesPlacement, 6));
				}
				if (!swordGuards.isEmpty()) {
					lookup.guardsByPlacement.put(self, List.copyOf(swordGuards));
				}
				continue;
			}

			// Cherry Dragon Pavilion (Cherry Grove mountain schematic):
			// Keep clear of surface villages & megadungeons ONLY — never cancel due to underground Ancient Cities or Trial Chambers!
			if (id.equals(CHERRY_DRAGON_PAVILION)) {
				List<GuardTarget> cpGuards = new ArrayList<>(4);
				if (canaryPlacement != null) {
					cpGuards.add(new GuardTarget(canaryPlacement, CANARY_CIV_EXCLUSION_CHUNKS));
				}
				StructurePlacement owDungeons = ckById.get(OVERWORLD_DUNGEONS);
				if (owDungeons != null) {
					cpGuards.add(new GuardTarget(owDungeons, 6));
				}
				if (ckVillagesPlacement != null) {
					cpGuards.add(new GuardTarget(ckVillagesPlacement, 6));
				}
				if (villagesPlacement != null) {
					cpGuards.add(new GuardTarget(villagesPlacement, 5));
				}
				if (!cpGuards.isEmpty()) {
					lookup.guardsByPlacement.put(self, List.copyOf(cpGuards));
				}
				continue;
			}

			// Canary Ring Citadel (World Spawn Capital): top DAG priority so it locates & generates reliably in <100ms
			// Guards only against Vanilla Villages & Woodland Mansions; minor Vanilla sets & all CK Overworld sets yield cleanly to it!
			if (id.equals(CANARY_CIV)) {
				List<GuardTarget> canaryGuards = new ArrayList<>(2);
				if (villagesPlacement != null) {
					canaryGuards.add(new GuardTarget(villagesPlacement, VANILLA_EXCLUSION_CHUNKS));
				}
				if (mansionsPlacement != null) {
					canaryGuards.add(new GuardTarget(mansionsPlacement, GRAND_VILLAGE_MANSION_EXCLUSION_CHUNKS));
				}
				if (!canaryGuards.isEmpty()) {
					lookup.guardsByPlacement.put(self, List.copyOf(canaryGuards));
				}
				continue;
			}

			// 6 Grand Villages: keep clear of Overworld megadungeons (12), Canary Ring Citadel (12), Vanilla villages (10), Woodland Mansions (12)
			// (Minor vanilla structures & all lower-priority CK sets yield to Grand Villages via the DAG above!)
			if (id.equals(CHRONICLEKEEPS_VILLAGES)) {
				List<GuardTarget> vGuards = new ArrayList<>(4);
				if (canaryPlacement != null) {
					vGuards.add(new GuardTarget(canaryPlacement, CANARY_CIV_EXCLUSION_CHUNKS));
				}
				StructurePlacement owDungeons = ckById.get(OVERWORLD_DUNGEONS);
				if (owDungeons != null) {
					vGuards.add(new GuardTarget(owDungeons, GRAND_VILLAGE_DUNGEON_EXCLUSION_CHUNKS));
				}
				if (villagesPlacement != null) {
					vGuards.add(new GuardTarget(villagesPlacement, GRAND_VILLAGE_VANILLA_VILLAGE_EXCLUSION_CHUNKS));
				}
				if (mansionsPlacement != null) {
					vGuards.add(new GuardTarget(mansionsPlacement, GRAND_VILLAGE_MANSION_EXCLUSION_CHUNKS));
				}
				if (!vGuards.isEmpty()) {
					lookup.guardsByPlacement.put(self, List.copyOf(vGuards));
				}
				continue;
			}

			List<GuardTarget> targets = new ArrayList<>(vanillaPlacements.size() + 9);
			if (canaryPlacement != null && canaryPlacement != self) {
				targets.add(new GuardTarget(canaryPlacement, CANARY_CIV_EXCLUSION_CHUNKS));
			}
			// Exclude all major Vanilla Overworld StructureSets within 10 chunks
			for (StructurePlacement vanilla : vanillaPlacements) {
				targets.add(new GuardTarget(vanilla, VANILLA_EXCLUSION_CHUNKS));
			}

			// Enforce strict DAG anti-overlap among Chronicle Keeps Overworld macro sets
			int myPriority = OVERWORLD_PRIORITY_ORDER.indexOf(id);
			if (myPriority > 0) {
				for (int p = 0; p < myPriority; p++) {
					ResourceLocation higherId = OVERWORLD_PRIORITY_ORDER.get(p);
					StructurePlacement higherPlacement = ckById.get(higherId);
					if (higherPlacement != null && higherPlacement != self) {
						int radius = (p <= 1) ? DUNGEON_TO_KEEP_EXCLUSION_CHUNKS : MACRO_CITY_EXCLUSION_CHUNKS;
						targets.add(new GuardTarget(higherPlacement, radius));
					}
				}
			}

			if (!targets.isEmpty()) {
				lookup.guardsByPlacement.put(self, List.copyOf(targets));
			}
		}
		return lookup;
	}

	/**
	 * O(1) non-recursive, non-blocking proximity check.
	 */
	private static boolean isNearPlacement(
		ChunkGeneratorStructureState state,
		StructurePlacement other,
		int chunkX,
		int chunkZ,
		int range
	) {
		if (other instanceof ConcentricRingsStructurePlacement concentric) {
			Map<ConcentricRingsStructurePlacement, CompletableFuture<List<ChunkPos>>> map =
				((ChunkGeneratorStructureStateAccessor) state).chroniclekeeps$getRingPositions();
			if (map == null) {
				return false;
			}
			CompletableFuture<List<ChunkPos>> future = map.get(concentric);
			if (future == null || !future.isDone() || future.isCompletedExceptionally()) {
				return false;
			}
			List<ChunkPos> positions = future.getNow(null);
			if (positions == null || positions.isEmpty()) {
				return false;
			}
			for (int i = 0, n = positions.size(); i < n; i++) {
				ChunkPos pos = positions.get(i);
				if (Math.abs(pos.x - chunkX) <= range && Math.abs(pos.z - chunkZ) <= range) {
					return true;
				}
			}
			return false;
		}

		if (other instanceof QuadSpreadPlacement quad) {
			return isNearQuadSpread(state.getLevelSeed(), quad, quad.quadStepX(), quad.quadStepZ(), chunkX, chunkZ, range);
		}
		if (other instanceof HavaraQuadPlacement havara) {
			return isNearQuadSpread(state.getLevelSeed(), havara, HavaraQuadPlacement.QUAD_STEP_X, HavaraQuadPlacement.QUAD_STEP_Z, chunkX, chunkZ, range);
		}

		if (other instanceof RandomSpreadStructurePlacement spread) {
			int spacing = Math.max(1, spread.spacing());
			long seed = state.getLevelSeed();
			int minRx = Math.floorDiv(chunkX - range, spacing);
			int maxRx = Math.floorDiv(chunkX + range, spacing);
			int minRz = Math.floorDiv(chunkZ - range, spacing);
			int maxRz = Math.floorDiv(chunkZ + range, spacing);
			for (int rx = minRx; rx <= maxRx; rx++) {
				for (int rz = minRz; rz <= maxRz; rz++) {
					ChunkPos cand = spread.getPotentialStructureChunk(seed, rx * spacing, rz * spacing);
					if (Math.abs(cand.x - chunkX) <= range
						&& Math.abs(cand.z - chunkZ) <= range
						&& spread.applyAdditionalChunkRestrictions(cand.x, cand.z, seed)) {
						return true;
					}
				}
			}
			return false;
		}

		return false;
	}

	private static boolean isNearQuadSpread(
		long seed,
		RandomSpreadStructurePlacement spread,
		int stepX,
		int stepZ,
		int chunkX,
		int chunkZ,
		int range
	) {
		int spacing = Math.max(1, spread.spacing());
		int searchX = range + stepX;
		int searchZ = range + stepZ;
		int minRx = Math.floorDiv(chunkX - searchX, spacing);
		int maxRx = Math.floorDiv(chunkX + searchX, spacing);
		int minRz = Math.floorDiv(chunkZ - searchZ, spacing);
		int maxRz = Math.floorDiv(chunkZ + searchZ, spacing);
		int halfX = stepX / 2;
		int halfZ = stepZ / 2;
		for (int rx = minRx; rx <= maxRx; rx++) {
			for (int rz = minRz; rz <= maxRz; rz++) {
				ChunkPos base = spread.getPotentialStructureChunk(seed, rx * spacing, rz * spacing);
				int centerX = base.x + halfX;
				int centerZ = base.z + halfZ;
				if (Math.abs(centerX - chunkX) <= (range + halfX)
					&& Math.abs(centerZ - chunkZ) <= (range + halfZ)
					&& spread.applyAdditionalChunkRestrictions(base.x, base.z, seed)) {
					return true;
				}
			}
		}
		return false;
	}
}

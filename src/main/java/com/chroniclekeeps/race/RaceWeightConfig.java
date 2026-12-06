package com.chroniclekeeps.race;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.RandomSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * External JSON configuration for the 11-Race Roulette Drop Weights & Legendary Pity System.
 * Stored at: {@code config/chroniclekeeps/race_weights.json}.
 *
 * Default total_weight = 1000:
 *   - LEGENDARY (1.0% total): angel = 5 (0.5%), dragonborn = 5 (0.5%)
 *   - EPIC     (15.0% total): avian = 50 (5.0%), elf = 50 (5.0%), undead = 50 (5.0%)
 *   - RARE     (30.0% total): dwarf = 100 (10.0%), beastkin = 100 (10.0%), lizardfolk = 100 (10.0%)
 *   - COMMON   (54.0% total): human = 200 (20.0%), orc = 170 (17.0%), goblin = 170 (17.0%)
 */
public final class RaceWeightConfig {
	public static final int DEFAULT_TOTAL_WEIGHT = 1000;
	public static final boolean DEFAULT_ENABLE_PITY = true;
	public static final int DEFAULT_PITY_SPIN_COUNT = 50;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	/** Canonical order matching rarity tiers from Legendary -> Epic -> Rare -> Common. */
	public static final List<RaceType> CANONICAL_ORDER = List.of(
		RaceType.ANGEL,
		RaceType.DRAGONBORN,
		RaceType.AVIAN,
		RaceType.ELF,
		RaceType.UNDEAD,
		RaceType.DWARF,
		RaceType.BEASTKIN,
		RaceType.LIZARDFOLK,
		RaceType.HUMAN,
		RaceType.ORC,
		RaceType.GOBLIN
	);

	private static final Map<RaceType, Integer> DEFAULT_WEIGHTS = createDefaultWeights();

	private static volatile Snapshot current = createDefaultSnapshot();

	private RaceWeightConfig() {
	}

	private static Map<RaceType, Integer> createDefaultWeights() {
		Map<RaceType, Integer> m = new EnumMap<>(RaceType.class);
		m.put(RaceType.ANGEL, 5);
		m.put(RaceType.DRAGONBORN, 5);
		m.put(RaceType.AVIAN, 50);
		m.put(RaceType.ELF, 50);
		m.put(RaceType.UNDEAD, 50);
		m.put(RaceType.DWARF, 100);
		m.put(RaceType.BEASTKIN, 100);
		m.put(RaceType.LIZARDFOLK, 100);
		m.put(RaceType.HUMAN, 200);
		m.put(RaceType.ORC, 170);
		m.put(RaceType.GOBLIN, 170);
		return Collections.unmodifiableMap(m);
	}

	private static Snapshot createDefaultSnapshot() {
		return buildSnapshot(DEFAULT_WEIGHTS, DEFAULT_ENABLE_PITY, DEFAULT_PITY_SPIN_COUNT);
	}

	public static Path configPath() {
		return FabricLoader.getInstance()
			.getConfigDir()
			.resolve(ChronicleKeepsMod.MOD_ID)
			.resolve("race_weights.json");
	}

	/** Loads or generates {@code config/chroniclekeeps/race_weights.json}. Safe to invoke for hot-reload. */
	public static Snapshot loadOrCreate() {
		Path path = configPath();
		try {
			Files.createDirectories(path.getParent());
			if (!Files.exists(path)) {
				writeDefaultConfig(path);
				current = createDefaultSnapshot();
				ChronicleKeepsMod.LOGGER.info("Created default race weights config at {} (total_weight={}, pity={}@{})",
					path, current.effectiveTotalWeight(), current.enablePitySystem(), current.pitySpinCount());
				return current;
			}

			String raw = Files.readString(path, StandardCharsets.UTF_8);
			JsonObject root = JsonParser.parseString(raw).getAsJsonObject();

			boolean enablePity = root.has("enable_pity_system")
				? root.get("enable_pity_system").getAsBoolean()
				: DEFAULT_ENABLE_PITY;
			int pityCount = root.has("pity_spin_count")
				? Math.max(1, root.get("pity_spin_count").getAsInt())
				: DEFAULT_PITY_SPIN_COUNT;

			Map<RaceType, Integer> parsedWeights = new EnumMap<>(RaceType.class);
			JsonObject weightsObj = root.has("weights") && root.get("weights").isJsonObject()
				? root.getAsJsonObject("weights")
				: null;

			for (RaceType race : CANONICAL_ORDER) {
				int fallback = DEFAULT_WEIGHTS.getOrDefault(race, 0);
				if (weightsObj != null && weightsObj.has(race.id())) {
					JsonElement el = weightsObj.get(race.id());
					if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) {
						parsedWeights.put(race, Math.max(0, el.getAsInt()));
					} else {
						parsedWeights.put(race, fallback);
					}
				} else {
					parsedWeights.put(race, fallback);
				}
			}

			int sum = 0;
			for (int w : parsedWeights.values()) {
				sum += w;
			}
			if (sum <= 0) {
				ChronicleKeepsMod.LOGGER.warn("Invalid race_weights.json (sum <= 0); falling back to default 1000-weight table.");
				parsedWeights = new EnumMap<>(DEFAULT_WEIGHTS);
			}

			current = buildSnapshot(parsedWeights, enablePity, pityCount);
			ChronicleKeepsMod.LOGGER.info("Loaded race weights config from {} (effective_total={}, pity={}@{})",
				path, current.effectiveTotalWeight(), current.enablePitySystem(), current.pitySpinCount());
			return current;
		} catch (Exception ex) {
			ChronicleKeepsMod.LOGGER.error("Failed to load {} — using built-in defaults.", path, ex);
			current = createDefaultSnapshot();
			return current;
		}
	}

	private static void writeDefaultConfig(Path path) throws IOException {
		JsonObject root = new JsonObject();
		root.addProperty("total_weight", DEFAULT_TOTAL_WEIGHT);
		root.addProperty("enable_pity_system", DEFAULT_ENABLE_PITY);
		root.addProperty("pity_spin_count", DEFAULT_PITY_SPIN_COUNT);
		JsonObject weights = new JsonObject();
		for (RaceType race : CANONICAL_ORDER) {
			weights.addProperty(race.id(), DEFAULT_WEIGHTS.get(race));
		}
		root.add("weights", weights);
		Files.writeString(path, GSON.toJson(root) + System.lineSeparator(), StandardCharsets.UTF_8);
	}

	public static Snapshot get() {
		return current;
	}

	public static Snapshot buildSnapshot(Map<RaceType, Integer> weightsIn, boolean enablePity, int pityCount) {
		Map<RaceType, Integer> clean = new EnumMap<>(RaceType.class);
		int sum = 0;
		for (RaceType race : CANONICAL_ORDER) {
			int w = Math.max(0, weightsIn.getOrDefault(race, DEFAULT_WEIGHTS.getOrDefault(race, 0)));
			clean.put(race, w);
			sum += w;
		}
		if (sum <= 0) {
			clean.clear();
			clean.putAll(DEFAULT_WEIGHTS);
			sum = DEFAULT_TOTAL_WEIGHT;
		}

		List<Entry> entries = new ArrayList<>(CANONICAL_ORDER.size());
		List<RaceType> legendaryPool = new ArrayList<>();
		for (RaceType race : CANONICAL_ORDER) {
			int w = clean.get(race);
			double pct = (w * 100.0) / sum;
			RaceRarity rarity = RaceRarity.fromPercentage(pct);
			entries.add(new Entry(race, w, pct, rarity));
			if (w > 0 && rarity == RaceRarity.LEGENDARY) {
				legendaryPool.add(race);
			}
		}
		// Fallback if admin raised angel/dragonborn above 1%: guarantee Angel & Dragonborn remain pity targets if positive weight
		if (legendaryPool.isEmpty()) {
			if (clean.getOrDefault(RaceType.ANGEL, 0) > 0) legendaryPool.add(RaceType.ANGEL);
			if (clean.getOrDefault(RaceType.DRAGONBORN, 0) > 0) legendaryPool.add(RaceType.DRAGONBORN);
		}
		if (legendaryPool.isEmpty()) {
			legendaryPool.add(RaceType.ANGEL);
			legendaryPool.add(RaceType.DRAGONBORN);
		}

		// Sort display entries strictly from rarest -> most common (tie-broken by canonical order)
		entries.sort((a, b) -> {
			int cmp = Integer.compare(a.rarity().sortOrder(), b.rarity().sortOrder());
			if (cmp != 0) return cmp;
			cmp = Integer.compare(a.weight(), b.weight());
			if (cmp != 0) return cmp;
			return Integer.compare(CANONICAL_ORDER.indexOf(a.race()), CANONICAL_ORDER.indexOf(b.race()));
		});

		return new Snapshot(
			Collections.unmodifiableMap(clean),
			Collections.unmodifiableList(entries),
			Collections.unmodifiableList(legendaryPool),
			sum,
			enablePity,
			Math.max(1, pityCount)
		);
	}

	/** Reconstructs a client-side Snapshot directly from server-synced weight list (in CANONICAL_ORDER). */
	public static Snapshot fromSyncedWeights(List<Integer> orderedWeights, boolean enablePity, int pityCount) {
		Map<RaceType, Integer> map = new EnumMap<>(RaceType.class);
		for (int i = 0; i < CANONICAL_ORDER.size(); i++) {
			RaceType race = CANONICAL_ORDER.get(i);
			int w = (orderedWeights != null && i < orderedWeights.size())
				? Math.max(0, orderedWeights.get(i))
				: DEFAULT_WEIGHTS.getOrDefault(race, 0);
			map.put(race, w);
		}
		return buildSnapshot(map, enablePity, pityCount);
	}

	public record Entry(RaceType race, int weight, double percent, RaceRarity rarity) {
		public String formattedPercent() {
			if (Math.abs(percent - Math.rint(percent)) < 0.005) {
				return String.format(java.util.Locale.ROOT, "%.1f%%", percent);
			}
			return String.format(java.util.Locale.ROOT, "%.2f%%", percent).replaceAll("0%$", "%");
		}
	}

	public record RollOutcome(RaceType race, RaceRarity rarity, int newPityCounter, boolean pityTriggered) {
	}

	public record Snapshot(
		Map<RaceType, Integer> weights,
		List<Entry> sortedEntries,
		List<RaceType> legendaryPool,
		int effectiveTotalWeight,
		boolean enablePitySystem,
		int pitySpinCount
	) {
		public int weightOf(RaceType race) {
			return this.weights.getOrDefault(race, 0);
		}

		public double percentOf(RaceType race) {
			if (this.effectiveTotalWeight <= 0) return 0.0;
			return (weightOf(race) * 100.0) / this.effectiveTotalWeight;
		}

		public RaceRarity rarityOf(RaceType race) {
			return RaceRarity.fromPercentage(percentOf(race));
		}

		public boolean isLegendary(RaceType race) {
			return this.legendaryPool.contains(race) || rarityOf(race) == RaceRarity.LEGENDARY;
		}

		/** Serializes weights strictly in CANONICAL_ORDER for compact S2C packet sync. */
		public List<Integer> orderedWeightValues() {
			List<Integer> out = new ArrayList<>(CANONICAL_ORDER.size());
			for (RaceType race : CANONICAL_ORDER) {
				out.add(weightOf(race));
			}
			return out;
		}

		/** Groups sorted entries by rarity tier for the fixed left-side Drop-Rate Table. */
		public Map<RaceRarity, List<Entry>> entriesByRarity() {
			Map<RaceRarity, List<Entry>> grouped = new LinkedHashMap<>();
			for (RaceRarity tier : RaceRarity.values()) {
				grouped.put(tier, new ArrayList<>());
			}
			for (Entry entry : this.sortedEntries) {
				grouped.get(entry.rarity()).add(entry);
			}
			return grouped;
		}

		public double totalPercentForRarity(RaceRarity rarity) {
			double sum = 0.0;
			for (Entry e : this.sortedEntries) {
				if (e.rarity() == rarity) {
					sum += e.percent();
				}
			}
			return sum;
		}

		/**
		 * Server-authoritative single-race weighted roll with optional Legendary Pity protection.
		 *
		 * @param random             Server RandomSource
		 * @param currentPityCounter Player's spins since their last Legendary
		 * @return RollOutcome containing the rolled race, its rarity, updated pity counter, and whether pity fired
		 */
		public RollOutcome rollSingleRace(RandomSource random, int currentPityCounter) {
			int nextCount = Math.max(0, currentPityCounter) + 1;
			boolean pityTriggered = this.enablePitySystem && nextCount >= this.pitySpinCount;

			RaceType rolled;
			if (pityTriggered) {
				rolled = rollFromPool(random, this.legendaryPool);
			} else {
				rolled = rollFromPool(random, CANONICAL_ORDER);
			}

			RaceRarity rarity = rarityOf(rolled);
			boolean hitLegendary = pityTriggered || isLegendary(rolled);
			int updatedPity = hitLegendary ? 0 : nextCount;
			return new RollOutcome(rolled, rarity, updatedPity, pityTriggered);
		}

		/** Pure weighted random visual sample (used by client to populate non-target reel tiles realistically). */
		public RaceType sampleWeighted(RandomSource random) {
			return rollFromPool(random, CANONICAL_ORDER);
		}

		private RaceType rollFromPool(RandomSource random, List<RaceType> pool) {
			int total = 0;
			for (RaceType r : pool) {
				total += Math.max(0, weightOf(r));
			}
			if (total <= 0) {
				return pool.get(random.nextInt(pool.size()));
			}
			int roll = random.nextInt(total);
			int acc = 0;
			for (RaceType r : pool) {
				acc += Math.max(0, weightOf(r));
				if (roll < acc) {
					return r;
				}
			}
			return pool.get(pool.size() - 1);
		}
	}
}


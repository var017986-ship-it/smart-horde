package com.smarthorde.system;

import com.smarthorde.entity.SymbioteEntity;
import net.minecraft.util.RandomSource;

import java.util.Locale;

/**
 * Unified 11-Variant Symbiote Species Registry (0..10, backward compatible with 0..4):
 *   0  = BLACK  (Веном)           — 45% meteor, balanced, web, cloak
 *   1  = RED    (Карнаж)          — 16% / Venom split at 15+ kills, arrow-immune, high bell resist
 *   2  = WHITE  (Анти-Веном)      — 0% natural (FEAST synthesis only!), fire+bell+chem immune
 *   3  = GREEN  (Лэшер)           — 9% / Life Foundation, multi-tentacle crowd control
 *   4  = PURPLE (Агония)          — 6% / Life Foundation, acid + chem-immune
 *   5  = TOXIN  (Токсин)          — rare Carnage split at 40+ kills / hiveStage 3, strongest natural stats
 *   6  = SCREAM (Крик)            — 10% / Life Foundation, hair-whips + speed
 *   7  = RIOT   (Бунт)            — 9% / Life Foundation, heavy armor & hammers
 *   8  = PHAGE  (Фэйдж)           — 7% / Life Foundation, serrated saws + armor pierce
 *   9  = SCORN  (Скорн)           — 0% natural (Cyber-Core / Sector-X only!), tech-hijack, fire resist, water/lightning weak
 *   10 = HYBRID (Гибрид 4-в-1)    — 0% natural (fusion of Riot+Lasher+Phage+Agony!), ultra stats + gliding
 */
public final class SymbioteSpecies {
	public static final int VAR_NONE = -1;
	public static final int VAR_BLACK = 0;
	public static final int VAR_RED = 1;
	public static final int VAR_WHITE = 2;
	public static final int VAR_GREEN = 3;
	public static final int VAR_PURPLE = 4;
	public static final int VAR_TOXIN = 5;
	public static final int VAR_SCREAM = 6;
	public static final int VAR_RIOT = 7;
	public static final int VAR_PHAGE = 8;
	public static final int VAR_SCORN = 9;
	public static final int VAR_HYBRID = 10;
	public static final int COUNT = 11;

	private static final int[] LIFE_FOUNDATION = {VAR_SCREAM, VAR_RIOT, VAR_GREEN, VAR_PHAGE, VAR_PURPLE};
	private static final int[] HYBRID_COMPONENTS = {VAR_RIOT, VAR_GREEN, VAR_PHAGE, VAR_PURPLE};

	private SymbioteSpecies() {
	}

	public static int clamp(int v) {
		return Math.max(0, Math.min(COUNT - 1, v));
	}

	public static String slug(int v) {
		return switch (clamp(v)) {
			case VAR_RED -> "red";
			case VAR_WHITE -> "white";
			case VAR_GREEN -> "green";
			case VAR_PURPLE -> "purple";
			case VAR_TOXIN -> "toxin";
			case VAR_SCREAM -> "scream";
			case VAR_RIOT -> "riot";
			case VAR_PHAGE -> "phage";
			case VAR_SCORN -> "scorn";
			case VAR_HYBRID -> "hybrid";
			default -> "black";
		};
	}

	public static String nameRu(int v) {
		return switch (clamp(v)) {
			case VAR_RED -> "Красный (Карнаж)";
			case VAR_WHITE -> "Бело-чёрный (Анти-Веном)";
			case VAR_GREEN -> "Зелёный (Лэшер)";
			case VAR_PURPLE -> "Фиолетовый (Агония)";
			case VAR_TOXIN -> "Красно-чёрный (Токсин)";
			case VAR_SCREAM -> "Жёлтый (Крик)";
			case VAR_RIOT -> "Серый (Бунт)";
			case VAR_PHAGE -> "Оранж-золотой (Фэйдж)";
			case VAR_SCORN -> "Фиол-чёрный (Скорн)";
			case VAR_HYBRID -> "Бордовый (Гибрид 4-в-1)";
			default -> "Чёрный (Веном)";
		};
	}

	public static int colorHex(int v) {
		return switch (clamp(v)) {
			case VAR_RED -> 0xFFC8141E;
			case VAR_WHITE -> 0xFFF2F6FF;
			case VAR_GREEN -> 0xFF28B84A;
			case VAR_PURPLE -> 0xFF8C32D6;
			case VAR_TOXIN -> 0xFFB81A28;
			case VAR_SCREAM -> 0xFFE8C820;
			case VAR_RIOT -> 0xFF7D8594;
			case VAR_PHAGE -> 0xFFE87A18;
			case VAR_SCORN -> 0xFF5A2AD4;
			case VAR_HYBRID -> 0xFF7E1032;
			default -> 0xFF141824;
		};
	}

	public static double hpBonus(int v) {
		return switch (clamp(v)) {
			case VAR_RED -> 120.0;
			case VAR_WHITE -> 95.0;
			case VAR_GREEN -> 110.0;
			case VAR_PURPLE -> 90.0;
			case VAR_TOXIN -> 165.0;
			case VAR_SCREAM -> 100.0;
			case VAR_RIOT -> 150.0;
			case VAR_PHAGE -> 115.0;
			case VAR_SCORN -> 125.0;
			case VAR_HYBRID -> 210.0;
			default -> 95.0;
		};
	}

	public static double dmgBonus(int v) {
		return switch (clamp(v)) {
			case VAR_RED -> 10.0;
			case VAR_WHITE -> 7.5;
			case VAR_GREEN -> 7.5;
			case VAR_PURPLE -> 8.0;
			case VAR_TOXIN -> 14.0;
			case VAR_SCREAM -> 8.5;
			case VAR_RIOT -> 9.5;
			case VAR_PHAGE -> 11.5;
			case VAR_SCORN -> 9.0;
			case VAR_HYBRID -> 17.0;
			default -> 7.0;
		};
	}

	public static double armorBonus(int v) {
		return switch (clamp(v)) {
			case VAR_RED -> 8.0;
			case VAR_WHITE -> 9.0;
			case VAR_GREEN -> 10.0;
			case VAR_PURPLE -> 8.0;
			case VAR_TOXIN -> 14.0;
			case VAR_SCREAM -> 7.0;
			case VAR_RIOT -> 16.0;
			case VAR_PHAGE -> 11.0;
			case VAR_SCORN -> 12.0;
			case VAR_HYBRID -> 20.0;
			default -> 8.0;
		};
	}

	public static double speedBonus(int v) {
		return switch (clamp(v)) {
			case VAR_SCREAM, VAR_HYBRID -> 0.10;
			case VAR_TOXIN -> 0.09;
			case VAR_PURPLE, VAR_PHAGE -> 0.07;
			case VAR_RIOT -> 0.03;
			default -> 0.06;
		};
	}

	public static float fireMult(int v) {
		return switch (clamp(v)) {
			case VAR_WHITE -> 0.0f;
			case VAR_SCORN -> 0.8f;
			case VAR_HYBRID -> 1.2f;
			case VAR_TOXIN -> 1.3f;
			case VAR_RIOT -> 1.8f;
			case VAR_RED -> 2.1f;
			case VAR_PURPLE, VAR_PHAGE -> 2.2f;
			case VAR_GREEN -> 2.3f;
			default -> 2.5f;
		};
	}

	public static boolean isWaterWeak(int v) {
		return clamp(v) == VAR_SCORN;
	}

	public static float bellResist(int v) {
		return switch (clamp(v)) {
			case VAR_WHITE -> 1.0f;
			case VAR_RED, VAR_TOXIN, VAR_HYBRID -> 0.7f;
			case VAR_SCORN -> 0.5f;
			default -> 0.0f;
		};
	}

	public static boolean isBellImmune(int v) {
		return clamp(v) == VAR_WHITE;
	}

	public static boolean isArrowImmune(int v) {
		int c = clamp(v);
		return c == VAR_RED || c == VAR_TOXIN || c == VAR_RIOT || c == VAR_HYBRID;
	}

	public static boolean isChemImmune(int v) {
		int c = clamp(v);
		return c == VAR_WHITE || c == VAR_PURPLE || c == VAR_HYBRID;
	}

	public static int parseSlug(String s) {
		if (s == null) return -1;
		String key = s.trim().toLowerCase(Locale.ROOT);
		if (key.isEmpty()) return -1;
		return switch (key) {
			case "black", "venom" -> VAR_BLACK;
			case "red", "carnage" -> VAR_RED;
			case "white", "antivenom", "anti-venom", "anti_venom" -> VAR_WHITE;
			case "green", "lasher" -> VAR_GREEN;
			case "purple", "agony" -> VAR_PURPLE;
			case "toxin" -> VAR_TOXIN;
			case "scream", "yellow" -> VAR_SCREAM;
			case "riot", "grey", "gray" -> VAR_RIOT;
			case "phage", "orange" -> VAR_PHAGE;
			case "scorn" -> VAR_SCORN;
			case "hybrid" -> VAR_HYBRID;
			default -> -1;
		};
	}

	/**
	 * Raw meteor roll (weights: Black 45, Red 16, Scream 10, Riot 9, Lasher 9, Phage 7, Agony 6).
	 * NEVER rolls White, Toxin, Scorn, or Hybrid!
	 */
	public static int rollMeteorVariant(RandomSource rng) {
		int r = rng.nextInt(102);
		if (r < 45) return VAR_BLACK;
		if (r < 61) return VAR_RED;
		if (r < 71) return VAR_SCREAM;
		if (r < 80) return VAR_RIOT;
		if (r < 89) return VAR_GREEN;
		if (r < 96) return VAR_PHAGE;
		return VAR_PURPLE;
	}

	/**
	 * Biological division / mutation roll when a symbiote splits at high biomass.
	 * - Venom at kills>=15 / hiveStage>=2 can mutate into Carnage or one of the 5 Life Foundation strains.
	 * - Carnage at kills>=40 / hiveStage>=3 has a rare chance (~6% at stage 3+, 1.5% at 40+ kills) to spawn Toxin (5).
	 * - Never produces White (2), Scorn (9), or Hybrid (10) from dark parents!
	 */
	public static int rollSplitVariant(int parent, int hiveStage, RandomSource rng) {
		return rollSplitVariant(parent, hiveStage, SymbioteEntity.GLOBAL_INFECTION_KILLS, rng);
	}

	public static int rollSplitVariant(int parent, int hiveStage, int kills, RandomSource rng) {
		int p = clamp(parent);
		if (p == VAR_WHITE) return VAR_WHITE;

		if (p == VAR_RED) {
			if (hiveStage >= 3) {
				if (rng.nextFloat() < 0.05f) return VAR_TOXIN;
			} else if (kills >= 40) {
				if (rng.nextFloat() < 0.015f) return VAR_TOXIN;
			}
			// Strongly mutate into a different offspring (75% different strain, 25% same Red)
			if (rng.nextFloat() < 0.25f) return VAR_RED;
			return rng.nextFloat() < 0.30f ? VAR_BLACK : LIFE_FOUNDATION[rng.nextInt(LIFE_FOUNDATION.length)];
		}

		if (p == VAR_BLACK) {
			// Venom strongly mutates into Carnage or one of the 5 Life Foundation descendants (85% different!)
			float roll = rng.nextFloat();
			if (roll < 0.15f) return VAR_BLACK;
			if (roll < 0.38f) return VAR_RED;
			return LIFE_FOUNDATION[rng.nextInt(LIFE_FOUNDATION.length)];
		}

		if (p == VAR_TOXIN) {
			return rng.nextFloat() < 0.20f ? VAR_TOXIN : (rng.nextFloat() < 0.55f ? VAR_RED : LIFE_FOUNDATION[rng.nextInt(LIFE_FOUNDATION.length)]);
		}

		if (p == VAR_SCORN) {
			return rng.nextFloat() < 0.20f ? VAR_SCORN : (rng.nextBoolean() ? VAR_BLACK : VAR_PURPLE);
		}

		if (p == VAR_HYBRID) {
			return HYBRID_COMPONENTS[rng.nextInt(HYBRID_COMPONENTS.length)];
		}

		// Life Foundation strains: 80% mutate into a DIFFERENT sibling strain (or rare Black/Red)!
		if (rng.nextFloat() < 0.20f) return p;
		if (rng.nextFloat() < 0.18f) return rng.nextBoolean() ? VAR_BLACK : VAR_RED;
		int pick = LIFE_FOUNDATION[rng.nextInt(LIFE_FOUNDATION.length)];
		if (pick == p) {
			pick = LIFE_FOUNDATION[(rng.nextInt(LIFE_FOUNDATION.length - 1) + 1) % LIFE_FOUNDATION.length];
			if (pick == p) pick = VAR_BLACK;
		}
		return pick;
	}
}

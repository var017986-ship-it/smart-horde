package com.smarthorde.arcade;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure server-side wager/prize policy for arcade modes. No Minecraft types are used here so the
 * arithmetic and allowlist rules can be unit-tested without bootstrapping a game registry.
 *
 * <p>The server never trusts a client-provided price. A stack must be on the configured allowlist,
 * plain (no custom components/data) and no larger than the configured per-offer limit. The prize's
 * total price divided by the wager's total price decides the minimum allowed difficulty.</p>
 */
public final class WagerRules {
	public static final long MAX_RATIO = 8L;

	public static final String REASON_WAGER_INVALID = "arcade.reject.wager_invalid";
	public static final String REASON_ITEM_NOT_ALLOWED = "arcade.reject.item_not_allowed";
	public static final String REASON_CUSTOM_DATA = "arcade.reject.custom_data";
	public static final String REASON_COUNT_INVALID = "arcade.reject.count_invalid";
	public static final String REASON_COUNT_TOO_LARGE = "arcade.reject.count_too_large";
	public static final String REASON_PRIZE_INVALID = "arcade.reject.prize_invalid";
	public static final String REASON_RATIO_TOO_HIGH = "arcade.reject.ratio_too_high";
	public static final String REASON_DIFFICULTY_TOO_LOW = "arcade.reject.difficulty_too_low";

	public enum Difficulty {
		EASY("easy", 1, 1L),
		NORMAL("normal", 2, 2L),
		HARD("hard", 3, 4L),
		EXTREME("extreme", 4, 8L);

		public final String id;
		public final int rank;
		public final long maxRatio;

		Difficulty(String id, int rank, long maxRatio) {
			this.id = id;
			this.rank = rank;
			this.maxRatio = maxRatio;
		}

		public boolean satisfies(Difficulty required) {
			return required != null && this.rank >= required.rank;
		}

		public static Difficulty byId(String id) {
			if (id == null) return null;
			for (Difficulty d : values()) {
				if (d.id.equalsIgnoreCase(id)) return d;
			}
			return null;
		}
	}

	public record CatalogEntry(String itemId, int price, int maxCount) {
		public CatalogEntry {
			if (itemId == null || itemId.isBlank()) throw new IllegalArgumentException("itemId");
			if (price <= 0) throw new IllegalArgumentException("price must be positive");
			if (maxCount <= 0) throw new IllegalArgumentException("maxCount must be positive");
		}
	}

	/**
	 * Facts about one concrete stack offered as a wager. {@code itemId} is a namespaced item ID and
	 * {@code hasCustomData} is true when the stack carries any non-default components/NBT.
	 */
	public record WagerStack(String itemId, int count, boolean hasCustomData) {}

	public record Decision(
			boolean accepted,
			String reasonKey,
			int wagerPrice,
			int prizePrice,
			Difficulty requiredDifficulty
	) {
		public static Decision reject(String reasonKey) {
			return new Decision(false, reasonKey, 0, 0, null);
		}

		public boolean satisfiesDifficulty(Difficulty chosen) {
			return accepted && chosen != null && chosen.satisfies(requiredDifficulty);
		}

		public int requiredDifficultyRank() {
			return requiredDifficulty == null ? 0 : requiredDifficulty.rank;
		}
	}

	private final Map<String, CatalogEntry> catalog;

	public WagerRules(Map<String, CatalogEntry> entries) {
		if (entries == null) throw new IllegalArgumentException("entries");
		Map<String, CatalogEntry> copy = new LinkedHashMap<>();
		for (CatalogEntry e : entries.values()) {
			copy.put(e.itemId(), e);
		}
		this.catalog = Collections.unmodifiableMap(copy);
	}

	public boolean isAllowed(String itemId) {
		return itemId != null && catalog.containsKey(itemId);
	}

	public CatalogEntry entry(String itemId) {
		return itemId == null ? null : catalog.get(itemId);
	}

	public Map<String, CatalogEntry> catalog() {
		return catalog;
	}

	/**
	 * Validates a wager stack and a prize against the allowlist and difficulty-ratio policy.
	 * Does not mutate the passed facts (they are immutable); the server adapter performs the actual
	 * inventory removal only after this returns an accepted decision.
	 */
	public Decision validate(WagerStack wagerStack, int requestedCount, String prizeItemId, int prizeCount) {
		if (wagerStack == null || wagerStack.itemId() == null || wagerStack.itemId().isBlank()) {
			return Decision.reject(REASON_WAGER_INVALID);
		}
		CatalogEntry wagerEntry = catalog.get(wagerStack.itemId());
		if (wagerEntry == null) {
			return Decision.reject(REASON_ITEM_NOT_ALLOWED);
		}
		if (wagerStack.hasCustomData()) {
			return Decision.reject(REASON_CUSTOM_DATA);
		}
		if (requestedCount <= 0 || wagerStack.count() <= 0) {
			return Decision.reject(REASON_COUNT_INVALID);
		}
		if (requestedCount > wagerStack.count()) {
			return Decision.reject(REASON_COUNT_INVALID);
		}
		if (requestedCount > wagerEntry.maxCount()) {
			return Decision.reject(REASON_COUNT_TOO_LARGE);
		}
		CatalogEntry prizeEntry = prizeItemId == null ? null : catalog.get(prizeItemId);
		if (prizeEntry == null || prizeCount <= 0 || prizeCount > prizeEntry.maxCount()) {
			return Decision.reject(REASON_PRIZE_INVALID);
		}

		long wagerTotal = (long) wagerEntry.price() * requestedCount;
		long prizeTotal = (long) prizeEntry.price() * prizeCount;
		if (wagerTotal <= 0 || wagerTotal > Integer.MAX_VALUE || prizeTotal > Integer.MAX_VALUE) {
			return Decision.reject(REASON_WAGER_INVALID);
		}
		Difficulty required = requiredDifficulty((int) wagerTotal, (int) prizeTotal);
		if (required == null) {
			return Decision.reject(REASON_RATIO_TOO_HIGH);
		}
		return new Decision(true, "", (int) wagerTotal, (int) prizeTotal, required);
	}

	/**
	 * Returns the minimum difficulty needed for the given prices, or {@code null} when the prize is
	 * more than {@value #MAX_RATIO}x the wager value. Uses ceiling division to avoid float drift.
	 */
	public static Difficulty requiredDifficulty(int wagerPrice, int prizePrice) {
		if (wagerPrice <= 0 || prizePrice <= 0) {
			throw new IllegalArgumentException("prices must be positive");
		}
		long ratio = ((long) prizePrice + wagerPrice - 1L) / wagerPrice;
		if (ratio <= 1L) return Difficulty.EASY;
		if (ratio <= 2L) return Difficulty.NORMAL;
		if (ratio <= 4L) return Difficulty.HARD;
		if (ratio <= MAX_RATIO) return Difficulty.EXTREME;
		return null;
	}

	public Decision validateForDifficulty(WagerStack stack, int wagerCount, String prizeItemId, int prizeCount, Difficulty chosen) {
		Decision decision = validate(stack, wagerCount, prizeItemId, prizeCount);
		if (!decision.accepted()) return decision;
		if (!decision.satisfiesDifficulty(chosen)) {
			return Decision.reject(REASON_DIFFICULTY_TOO_LOW);
		}
		return decision;
	}
}

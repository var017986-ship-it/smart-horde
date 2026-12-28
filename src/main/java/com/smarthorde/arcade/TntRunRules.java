package com.smarthorde.arcade;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Pure TNT Run rules: difficulty parameters, result evaluation and floor-collapse scheduling. */
public final class TntRunRules {
	public enum Outcome {
		NONE,
		WIN,
		LOSS,
		DRAW
	}

	public record Params(
			WagerRules.Difficulty difficulty,
			int topRadius,
			int floors,
			int bots,
			int collapseDelayTicks,
			int roundTimeTicks
	) {}

	private TntRunRules() {}

	public static Params params(WagerRules.Difficulty difficulty) {
		if (difficulty == null) difficulty = WagerRules.Difficulty.EASY;
		return switch (difficulty) {
			// Middle floor diameters: 31 (easy), 27, 23, 19; each lower floor shrinks by 4 per side.
			case EASY -> new Params(difficulty, 19, 3, 3, 12, 3600);
			case NORMAL -> new Params(difficulty, 17, 3, 4, 10, 3000);
			case HARD -> new Params(difficulty, 15, 3, 5, 8, 2400);
			case EXTREME -> new Params(difficulty, 13, 3, 6, 6, 1800);
		};
	}

	/**
	 * Evaluates the match from the human player's perspective.
	 * <ul>
	 *   <li>Human eliminated while bots remain → LOSS immediately.</li>
	 *   <li>Human and last opponents eliminated together (nobody alive) → DRAW.</li>
	 *   <li>Human is the last survivor → WIN.</li>
	 *   <li>Timer expires with the human and at least one bot alive → DRAW.</li>
	 * </ul>
	 */
	public static Outcome evaluate(Set<String> alive, String humanId, boolean timeExpired) {
		boolean humanAlive = alive != null && humanId != null && alive.contains(humanId);
		int total = alive == null ? 0 : alive.size();
		if (!humanAlive) {
			return total == 0 ? Outcome.DRAW : Outcome.LOSS;
		}
		if (total == 1) return Outcome.WIN;
		if (timeExpired) return Outcome.DRAW;
		return Outcome.NONE;
	}

	public static ArcadeSession.Result toResult(Outcome outcome) {
		return switch (outcome) {
			case WIN -> ArcadeSession.Result.WIN;
			case LOSS -> ArcadeSession.Result.LOSS;
			case DRAW -> ArcadeSession.Result.DRAW;
			case NONE -> null;
		};
	}

	/**
	 * Pure collapse scheduler: each arena block position can be queued at most once and becomes
	 * due exactly at its scheduled tick. Positions are packed with {@link ArenaOwnership#pack}.
	 */
	public static final class CollapseScheduler {
		private final Map<Long, Integer> dueByPos = new TreeMap<>(Comparator.naturalOrder());

		/** Returns true only for the first scheduling of this position. */
		public boolean schedule(long packedPos, int dueTick) {
			if (dueByPos.containsKey(packedPos)) return false;
			dueByPos.put(packedPos, dueTick);
			return true;
		}

		public boolean isScheduled(long packedPos) {
			return dueByPos.containsKey(packedPos);
		}

		public int dueTick(long packedPos) {
			Integer due = dueByPos.get(packedPos);
			return due == null ? -1 : due;
		}

		public List<Long> collectDue(int currentTick) {
			List<Long> due = new ArrayList<>();
			var it = dueByPos.entrySet().iterator();
			while (it.hasNext()) {
				var e = it.next();
				if (e.getValue() <= currentTick) {
					due.add(e.getKey());
					it.remove();
				}
			}
			return due;
		}

		public int pendingCount() {
			return dueByPos.size();
		}

		public void clear() {
			dueByPos.clear();
		}
	}
}

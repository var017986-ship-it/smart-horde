package com.smarthorde.arcade;

/** Pure classification of dimension IDs so game-mode routing stays testable without a Level. */
public final class DimensionClassifier {
	public enum Kind {
		HUB,
		FUN,
		FULL,
		ARCADE
	}

	public static final String HUB_DIM = "smarthorde:hub";
	public static final String ARCADE_DIM = "smarthorde:arcade";
	public static final String FUN_OVERWORLD = "smarthorde:fun_overworld";
	public static final String FUN_NETHER = "smarthorde:fun_nether";
	public static final String FUN_END = "smarthorde:fun_end";

	private DimensionClassifier() {}

	/** Unknown dimensions keep the legacy default of FULL so existing worlds are never re-routed. */
	public static Kind classify(String dimensionId) {
		if (dimensionId == null) return Kind.FULL;
		return switch (dimensionId) {
			case HUB_DIM -> Kind.HUB;
			case ARCADE_DIM -> Kind.ARCADE;
			case FUN_OVERWORLD, FUN_NETHER, FUN_END -> Kind.FUN;
			default -> Kind.FULL;
		};
	}

	public static boolean isArcade(String dimensionId) {
		return ARCADE_DIM.equals(dimensionId);
	}
}

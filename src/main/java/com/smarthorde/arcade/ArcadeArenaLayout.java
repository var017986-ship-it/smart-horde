package com.smarthorde.arcade;

/**
 * Deterministic, non-overlapping arena slots in the isolated arcade dimension. Every slot owns a
 * square region around its center; slots are separated by {@link #SLOT_SPACING} blocks so a cleanup
 * or build can never touch another session's arena.
 */
public final class ArcadeArenaLayout {
	public static final int MAX_SLOTS = 8;
	public static final int SLOT_SPACING = 256;
	/** Half-size of the reserved square around each arena center (inclusive bounds below). */
	public static final int REGION_HALF = 64;
	public static final int REGION_MIN_Y = 80;
	public static final int REGION_MAX_Y = 176;

	public record Bounds(int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
		public boolean contains(int x, int y, int z) {
			return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
		}

		public boolean intersects(Bounds other) {
			return minX <= other.maxX && maxX >= other.minX
					&& minY <= other.maxY && maxY >= other.minY
					&& minZ <= other.maxZ && maxZ >= other.minZ;
		}
	}

	private ArcadeArenaLayout() {}

	public static int centerX(int slot) {
		checkSlot(slot);
		return slot * SLOT_SPACING;
	}

	public static int centerZ(int slot) {
		checkSlot(slot);
		return 0;
	}

	public static Bounds bounds(int slot) {
		int cx = centerX(slot);
		return new Bounds(cx - REGION_HALF, cx + REGION_HALF, REGION_MIN_Y, REGION_MAX_Y,
				-REGION_HALF, REGION_HALF);
	}

	public static void checkSlot(int slot) {
		if (slot < 0 || slot >= MAX_SLOTS) {
			throw new IllegalArgumentException("Arena slot out of range: " + slot);
		}
	}

	// TNT Run shared geometry — three shrinking floors with a waiting pad above them.
	public static final int WAITING_PAD_Y = 154;
	public static final int TOP_FLOOR_Y = 122;
	public static final int MIDDLE_FLOOR_Y = 114;
	public static final int BOTTOM_FLOOR_Y = 106;
	/** Falling below this Y counts as elimination. */
	public static final int ELIMINATION_Y = 101;
	/** Bots/player are teleported here on elimination (spectator viewpoint). */
	public static final int SPECTATOR_Y = 136;

	public static int waitingSpawnX(int slot) { return centerX(slot); }
	public static int waitingSpawnZ(int slot) { return centerZ(slot); }

	public static int floorRadius(int topRadius, int floorIndex) {
		// floorIndex 0 = top, 1 = middle, 2 = bottom (each lower floor shrinks by 4 blocks per side)
		return Math.max(4, topRadius - floorIndex * 4);
	}

	public static int floorY(int floorIndex) {
		return switch (floorIndex) {
			case 0 -> TOP_FLOOR_Y;
			case 1 -> MIDDLE_FLOOR_Y;
			case 2 -> BOTTOM_FLOOR_Y;
			default -> throw new IllegalArgumentException("floorIndex " + floorIndex);
		};
	}
}

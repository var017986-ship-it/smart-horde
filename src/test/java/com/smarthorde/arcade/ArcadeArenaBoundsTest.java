package com.smarthorde.arcade;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ArcadeArenaBoundsTest {
	@Test
	void dimensionClassificationKeepsExistingModesAndSeparatesArcade() {
		assertEquals(DimensionClassifier.Kind.HUB, DimensionClassifier.classify("smarthorde:hub"));
		assertEquals(DimensionClassifier.Kind.ARCADE, DimensionClassifier.classify("smarthorde:arcade"));
		assertEquals(DimensionClassifier.Kind.FUN, DimensionClassifier.classify("smarthorde:fun_overworld"));
		assertEquals(DimensionClassifier.Kind.FUN, DimensionClassifier.classify("smarthorde:fun_nether"));
		assertEquals(DimensionClassifier.Kind.FUN, DimensionClassifier.classify("smarthorde:fun_end"));
		assertEquals(DimensionClassifier.Kind.FULL, DimensionClassifier.classify("minecraft:overworld"));
		assertEquals(DimensionClassifier.Kind.FULL, DimensionClassifier.classify("minecraft:the_nether"));
		assertEquals(DimensionClassifier.Kind.FULL, DimensionClassifier.classify("minecraft:the_end"));
		assertEquals(DimensionClassifier.Kind.FULL, DimensionClassifier.classify("some_mod:custom_dim"));
		assertEquals(DimensionClassifier.Kind.FULL, DimensionClassifier.classify(null));
		assertTrue(DimensionClassifier.isArcade("smarthorde:arcade"));
		assertFalse(DimensionClassifier.isArcade("smarthorde:hub"));
	}

	@Test
	void allArenaSlotsAreNonOverlappingAndInsideRegionLimits() {
		ArcadeArenaLayout.Bounds previous = null;
		for (int i = 0; i < ArcadeArenaLayout.MAX_SLOTS; i++) {
			ArcadeArenaLayout.Bounds b = ArcadeArenaLayout.bounds(i);
			assertTrue(b.minX() < b.maxX() && b.minZ() < b.maxZ());
			assertTrue(b.minY() < b.maxY());
			assertTrue(b.contains(ArcadeArenaLayout.centerX(i), ArcadeArenaLayout.TOP_FLOOR_Y, ArcadeArenaLayout.centerZ(i)));
			if (previous != null) {
				assertFalse(previous.intersects(b), "slots overlap: " + previous + " vs " + b);
				assertTrue(b.minX() - previous.maxX() >= 64, "insufficient separation margin");
			}
			previous = b;
		}
		assertThrows(IllegalArgumentException.class, () -> ArcadeArenaLayout.bounds(-1));
		assertThrows(IllegalArgumentException.class, () -> ArcadeArenaLayout.bounds(ArcadeArenaLayout.MAX_SLOTS));
	}

	@Test
	void floorsShrinkDownwardAndStayAboveEliminationLine() {
		int topRadius = 15;
		for (int f = 0; f < 3; f++) {
			int y = ArcadeArenaLayout.floorY(f);
			assertTrue(y > ArcadeArenaLayout.ELIMINATION_Y);
			if (f > 0) {
				assertTrue(ArcadeArenaLayout.floorRadius(topRadius, f) < ArcadeArenaLayout.floorRadius(topRadius, f - 1));
				assertTrue(y < ArcadeArenaLayout.floorY(f - 1));
			}
			assertTrue(ArcadeArenaLayout.floorRadius(topRadius, f) >= 4);
		}
		assertTrue(ArcadeArenaLayout.WAITING_PAD_Y > ArcadeArenaLayout.TOP_FLOOR_Y);
	}

	@Test
	void reservationPreventsSlotCollisionAndReleaseFreesSlot() {
		ArenaOwnership own = new ArenaOwnership();
		UUID s1 = UUID.randomUUID();
		UUID s2 = UUID.randomUUID();
		assertTrue(own.reserve(s1, 0));
		assertFalse(own.reserve(s2, 0));
		assertTrue(own.reserve(s2, 1));
		assertFalse(own.reserve(s1, 2));
		assertEquals(0, own.slotOf(s1));
		assertEquals(1, own.slotOf(s2));
		assertEquals(s1, own.ownerOfSlot(0));
		assertFalse(own.isSlotBusy(2));
		assertEquals(2, own.firstFreeSlot());
		ArenaOwnership.Release r = own.release(s1);
		assertEquals(0, r.slot());
		assertFalse(own.isSlotBusy(0));
		assertTrue(own.isSlotBusy(1));
		assertTrue(own.reserve(s1, 0));
	}

	@Test
	void releaseOnlyReturnsBlocksAndEntitiesOwnedByThatSession() {
		ArenaOwnership own = new ArenaOwnership();
		UUID s1 = UUID.randomUUID();
		UUID s2 = UUID.randomUUID();
		own.reserve(s1, 0);
		own.reserve(s2, 1);
		long b1 = ArenaOwnership.pack(5, 122, 7);
		long b2 = ArenaOwnership.pack(261, 122, 3);
		long b3 = ArenaOwnership.pack(-30, 106, -40);
		assertTrue(own.addBlock(s1, b1));
		assertTrue(own.addBlock(s1, b3));
		assertTrue(own.addBlock(s2, b2));
		UUID e1 = UUID.randomUUID();
		UUID e2 = UUID.randomUUID();
		assertTrue(own.addEntity(s1, e1));
		assertTrue(own.addEntity(s2, e2));
		assertFalse(own.addBlock(UUID.randomUUID(), b1));

		ArenaOwnership.Release r1 = own.release(s1);
		assertEquals(List.of(b1, b3), r1.blocks());
		assertEquals(List.of(e1), r1.entities());
		assertEquals(List.of(b2), own.ownedBlocks(s2));
		assertEquals(List.of(e2), own.ownedEntities(s2));
		assertTrue(own.ownsBlock(s2, b2));
		assertFalse(own.ownsBlock(s1, b1));
		own.release(s2);
		assertFalse(own.isSlotBusy(1));
		assertTrue(own.ownedBlocks(s2).isEmpty());
		assertTrue(own.release(s2).blocks().isEmpty());
	}

	@Test
	void packingRoundTripsNegativeAndPositiveCoordinates() {
		int[][] samples = {{0, 0, 0}, {5, 122, 7}, {-30, 106, -40}, {2047, 175, -2048}, {-2048, 80, 2047}};
		for (int[] s : samples) {
			long p = ArenaOwnership.pack(s[0], s[1], s[2]);
			assertEquals(s[0], ArenaOwnership.unpackX(p), "x " + p);
			assertEquals(s[1], ArenaOwnership.unpackY(p), "y " + p);
			assertEquals(s[2], ArenaOwnership.unpackZ(p), "z " + p);
		}
	}
}

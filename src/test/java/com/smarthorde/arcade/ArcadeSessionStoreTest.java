package com.smarthorde.arcade;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ArcadeSessionStoreTest {
	@TempDir
	Path tempDir;

	private static ArcadeSession sample(String id, String player, ArcadeSession.Origin origin, String source) {
		return ArcadeSession.create(
				id, player, "tnt_run", origin, source,
				"minecraft:emerald", 2, "minecraft:emerald", 1,
				16, 8, "easy", 1000L
		);
	}

	private static void runToComplete(ArcadeSessionStore store, String id, ArcadeSession.Result result) {
		store.update(id, s -> {
			if (s.state() == ArcadeSession.State.PREPARED) s.markSnapshotSaved(1L);
			if (s.state() == ArcadeSession.State.PREPARED) s.transitionTo(ArcadeSession.State.WAGER_RESERVED, 2L);
			if (s.state() == ArcadeSession.State.WAGER_RESERVED && result != ArcadeSession.Result.CANCELLED) {
				s.transitionTo(ArcadeSession.State.RUNNING, 3L);
			}
			if (s.state() == ArcadeSession.State.RUNNING || s.state() == ArcadeSession.State.WAGER_RESERVED) {
				s.recordResult(result, 4L);
			}
			if (s.state() == ArcadeSession.State.RESULT_RECORDED) {
				s.transitionTo(ArcadeSession.State.PROFILE_RESTORED, 5L);
			}
			if (s.state() == ArcadeSession.State.PROFILE_RESTORED) {
				s.transitionTo(ArcadeSession.State.PAYOUT_COMPLETE, 6L);
			}
			return s;
		});
	}

	@Test
	void roundTripPersistsAllFields() {
		ArcadeSessionStore store = new ArcadeSessionStore(tempDir);
		ArcadeSession s = sample("s1", "p1", ArcadeSession.Origin.LIVE, "full");
		s.setArenaSlot(3, 1001L);
		store.create(s);

		ArcadeSessionStore reloaded = new ArcadeSessionStore(tempDir);
		ArcadeSession got = reloaded.get("s1").orElseThrow();
		assertEquals("s1", got.id());
		assertEquals("p1", got.playerId());
		assertEquals("tnt_run", got.mode());
		assertEquals(ArcadeSession.Origin.LIVE, got.origin());
		assertEquals("full", got.sourceMode());
		assertEquals(3, got.arenaSlot());
		assertEquals("minecraft:emerald", got.wagerItemId());
		assertEquals(2, got.wagerCount());
		assertEquals("minecraft:emerald", got.prizeItemId());
		assertEquals(1, got.prizeCount());
		assertEquals(16, got.wagerPrice());
		assertEquals(8, got.prizePrice());
		assertEquals("easy", got.difficulty());
		assertEquals(ArcadeSession.State.PREPARED, got.state());
		assertNull(got.result());
		assertEquals(1000L, got.createdAtMs());
	}

	@Test
	void illegalTransitionsAreRejected() {
		ArcadeSession s = sample("s1", "p1", ArcadeSession.Origin.HUB, "fun");
		assertThrows(IllegalStateException.class, () -> s.transitionTo(ArcadeSession.State.RUNNING, 1L));
		assertThrows(IllegalStateException.class, () -> s.transitionTo(ArcadeSession.State.PROFILE_RESTORED, 1L));
		assertThrows(IllegalStateException.class, () -> s.recordResult(ArcadeSession.Result.WIN, 1L));
		s.markSnapshotSaved(2L);
		s.transitionTo(ArcadeSession.State.WAGER_RESERVED, 3L);
		assertThrows(IllegalStateException.class, () -> s.recordResult(ArcadeSession.Result.WIN, 4L));
		assertThrows(IllegalStateException.class, () -> s.transitionTo(ArcadeSession.State.PROFILE_RESTORED, 4L));
		s.transitionTo(ArcadeSession.State.RUNNING, 5L);
		s.recordResult(ArcadeSession.Result.WIN, 6L);
		assertThrows(IllegalStateException.class, () -> s.recordResult(ArcadeSession.Result.LOSS, 7L));
		assertThrows(IllegalStateException.class, () -> s.transitionTo(ArcadeSession.State.PAYOUT_COMPLETE, 7L));
		s.transitionTo(ArcadeSession.State.PROFILE_RESTORED, 8L);
		s.transitionTo(ArcadeSession.State.PAYOUT_COMPLETE, 9L);
		assertThrows(IllegalStateException.class, () -> s.transitionTo(ArcadeSession.State.PAYOUT_COMPLETE, 10L));
	}

	@Test
	void secondResultCannotReplaceRecordedResult() {
		ArcadeSessionStore store = new ArcadeSessionStore(tempDir);
		store.create(sample("s1", "p1", ArcadeSession.Origin.HUB, "fun"));
		store.update("s1", s -> {
			s.markSnapshotSaved(1L);
			s.transitionTo(ArcadeSession.State.WAGER_RESERVED, 2L);
			s.transitionTo(ArcadeSession.State.RUNNING, 3L);
			s.recordResult(ArcadeSession.Result.WIN, 4L);
			return s;
		});
		assertThrows(IllegalStateException.class, () -> store.update("s1", s -> {
			s.recordResult(ArcadeSession.Result.LOSS, 5L);
			return s;
		}));
		ArcadeSession after = store.get("s1").orElseThrow();
		assertEquals(ArcadeSession.Result.WIN, after.result());
		assertEquals(ArcadeSession.State.RESULT_RECORDED, after.state());
	}

	@Test
	void unfinishedSessionsReturnedAfterReloadAndCompletedCanBeRemoved() {
		ArcadeSessionStore store = new ArcadeSessionStore(tempDir);
		store.create(sample("s1", "p1", ArcadeSession.Origin.HUB, "fun"));
		ArcadeSession setup = sample("s2", "p2", ArcadeSession.Origin.LIVE, "full");
		setup.markSnapshotSaved(1L);
		setup.transitionTo(ArcadeSession.State.WAGER_RESERVED, 2L);
		setup.transitionTo(ArcadeSession.State.RUNNING, 3L);
		setup.recordResult(ArcadeSession.Result.LOSS, 4L);
		setup.transitionTo(ArcadeSession.State.PROFILE_RESTORED, 5L);
		setup.transitionTo(ArcadeSession.State.PAYOUT_COMPLETE, 6L);
		store.create(setup);

		ArcadeSessionStore reloaded = new ArcadeSessionStore(tempDir);
		List<ArcadeSession> unfinished = reloaded.unfinished();
		assertEquals(1, unfinished.size());
		assertEquals("s1", unfinished.get(0).id());
		assertThrows(IllegalStateException.class, () -> reloaded.removeCompleted("s1"));
		assertTrue(reloaded.removeCompleted("s2"));
		assertTrue(reloaded.get("s2").isEmpty());
	}

	@Test
	void repeatedCompleteIsNoOpInServiceState() {
		ArcadeSessionStore store = new ArcadeSessionStore(tempDir);
		store.create(sample("s1", "p1", ArcadeSession.Origin.HUB, "fun"));
		runToComplete(store, "s1", ArcadeSession.Result.WIN);
		ArcadeSession done = store.get("s1").orElseThrow();
		assertEquals(ArcadeSession.State.PAYOUT_COMPLETE, done.state());
		long stamp = done.updatedAtMs();
		assertThrows(IllegalStateException.class, () -> store.update("s1", s -> {
			s.transitionTo(ArcadeSession.State.PAYOUT_COMPLETE, 99L);
			return s;
		}));
		assertEquals(stamp, store.get("s1").orElseThrow().updatedAtMs());
	}

	@Test
	void arenaSlotBusyIgnoresTerminalSessions() {
		ArcadeSessionStore store = new ArcadeSessionStore(tempDir);
		ArcadeSession s = sample("s1", "p1", ArcadeSession.Origin.HUB, "fun");
		s.setArenaSlot(0, 1L);
		store.create(s);
		assertTrue(store.isArenaSlotBusy(0));
		assertFalse(store.isArenaSlotBusy(1));
		runToComplete(store, "s1", ArcadeSession.Result.WIN);
		assertFalse(store.isArenaSlotBusy(0));
	}

	@Test
	void tempFileIsReplacedAtomicallyAndNoTempLeftBehind() throws Exception {
		ArcadeSessionStore store = new ArcadeSessionStore(tempDir);
		store.create(sample("s1", "p1", ArcadeSession.Origin.HUB, "fun"));
		assertTrue(Files.exists(store.file()));
		assertFalse(Files.exists(tempDir.resolve("sessions.json.tmp")));
	}

	@Test
	void corruptFileIsBackedUpNotSilentlyOverwritten() throws Exception {
		Files.writeString(tempDir.resolve("sessions.json"), "{ definitely not json");
		ArcadeSessionStore store = new ArcadeSessionStore(tempDir);
		assertTrue(store.all().isEmpty());
		long backups;
		try (var stream = Files.list(tempDir)) {
			backups = stream.filter(p -> p.getFileName().toString().startsWith("sessions.json.corrupt-")).count();
		}
		assertEquals(1, backups);
		store.create(sample("s1", "p1", ArcadeSession.Origin.HUB, "fun"));
		assertTrue(Files.exists(store.file()));
	}

	@Test
	void playerIndexFindsOnlyUnfinishedSessions() {
		ArcadeSessionStore store = new ArcadeSessionStore(tempDir);
		store.create(sample("s1", "p1", ArcadeSession.Origin.HUB, "fun"));
		store.create(sample("s2", "p2", ArcadeSession.Origin.HUB, "fun"));
		runToComplete(store, "s2", ArcadeSession.Result.LOSS);
		List<ArcadeSession> list = store.unfinishedForPlayer("p1");
		assertEquals(1, list.size());
		assertEquals("s1", list.get(0).id());
		assertTrue(store.unfinishedForPlayer("p2").isEmpty());
	}
}

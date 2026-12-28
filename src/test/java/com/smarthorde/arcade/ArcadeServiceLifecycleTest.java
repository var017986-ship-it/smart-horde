package com.smarthorde.arcade;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ArcadeServiceLifecycleTest {
	private static final String PLAYER = "player-1";
	private static final String SOURCE = "fun";
	private static final String EMERALD = "minecraft:emerald";
	private static final String DIAMOND = "minecraft:diamond";

	@TempDir
	Path dir;

	private ArcadeSessionStore store;
	private FakeEscrow escrow;
	private ArcadeService service;
	private long clock = 10_000L;

	private static WagerRules rules() {
		return new WagerRules(Map.of(
				EMERALD, new WagerRules.CatalogEntry(EMERALD, 8, 16),
				DIAMOND, new WagerRules.CatalogEntry(DIAMOND, 20, 4)
		));
	}

	@BeforeEach
	void setUp() {
		store = new ArcadeSessionStore(dir);
		escrow = new FakeEscrow();
		service = newService();
		escrow.seed(PLAYER, SOURCE, EMERALD, 5);
		escrow.seed(PLAYER, SOURCE, DIAMOND, 0);
	}

	private ArcadeService newService() {
		return new ArcadeService(store, rules(), escrow, () -> clock++);
	}

	private ArcadeSession prepare(int wagerCount, String prizeId, int prizeCount, WagerRules.Difficulty diff) {
		ArcadeService.PrepareResult r = service.prepare(
				PLAYER, ArcadeService.MODE_TNT_RUN, ArcadeSession.Origin.HUB, SOURCE,
				new WagerRules.WagerStack(EMERALD, 5, false), wagerCount,
				prizeId, prizeCount, diff);
		assertTrue(r.accepted(), r.reasonKey());
		return r.session();
	}

	private ArcadeSession confirmedRunning(int wagerCount, String prizeId, int prizeCount, WagerRules.Difficulty diff) {
		ArcadeSession s = prepare(wagerCount, prizeId, prizeCount, diff);
		ArcadeService.ConfirmResult c = service.confirm(s.id());
		assertTrue(c.accepted(), c.reasonKey());
		assertTrue(service.start(s.id()));
		return store.get(s.id()).orElseThrow();
	}

	@Test
	void prepareDoesNotMutateProfile() {
		ArcadeSession s = prepare(3, DIAMOND, 1, WagerRules.Difficulty.EXTREME);
		assertEquals(5, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(0, escrow.removeCalls);
		assertEquals(0, escrow.captureCalls);
		assertEquals(ArcadeSession.State.PREPARED, s.state());
		// wager 3 emeralds = 24, prize 1 diamond = 20 -> ratio 1 -> EASY required
		assertEquals(24, s.wagerPrice());
		assertEquals(20, s.prizePrice());
		assertEquals(WagerRules.Difficulty.EXTREME.id, s.difficulty());
		assertTrue(rules().validate(new WagerRules.WagerStack(EMERALD, 5, false), 3, DIAMOND, 1).accepted());
	}

	@Test
	void prepareRejectsSecondSessionForSamePlayer() {
		prepare(1, EMERALD, 1, WagerRules.Difficulty.EASY);
		ArcadeService.PrepareResult second = service.prepare(
				PLAYER, ArcadeService.MODE_TNT_RUN, ArcadeSession.Origin.HUB, SOURCE,
				new WagerRules.WagerStack(EMERALD, 5, false), 1, EMERALD, 1, WagerRules.Difficulty.EASY);
		assertFalse(second.accepted());
		assertEquals("arcade.reject.session_exists", second.reasonKey());
	}

	@Test
	void confirmRemovesWagerOnceAndDuplicateConfirmIsNoOp() {
		ArcadeSession s = prepare(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		assertTrue(service.confirm(s.id()).accepted());
		assertEquals(2, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(1, escrow.removeCalls);
		assertEquals(ArcadeSession.State.WAGER_RESERVED, store.get(s.id()).orElseThrow().state());
		ArcadeService.ConfirmResult again = service.confirm(s.id());
		assertTrue(again.accepted());
		assertEquals(1, escrow.removeCalls);
		assertEquals(2, escrow.count(PLAYER, SOURCE, EMERALD));
	}

	@Test
	void rejectedConfirmDoesNotMutateInventory() {
		ArcadeSession s = prepare(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		// Simulate the profile changing after prepare so the atomic removal cannot be satisfied.
		escrow.profile(PLAYER, SOURCE).items.put(EMERALD, 1);
		ArcadeService.ConfirmResult c = service.confirm(s.id());
		assertFalse(c.accepted());
		assertEquals(1, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(ArcadeSession.State.CANCELLED, store.get(s.id()).orElseThrow().state());
		assertEquals(1, escrow.profile(PLAYER, SOURCE).items.getOrDefault(EMERALD, 0));
	}

	@Test
	void winReturnsWagerAndGivesPrize() {
		// wager 3 emeralds (5 -> 2), prize 1 emerald. After win original 5 restored + 1 prize = 6.
		ArcadeSession s = confirmedRunning(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		assertEquals(2, escrow.count(PLAYER, SOURCE, EMERALD));
		assertTrue(service.finishWithResult(s.id(), ArcadeSession.Result.WIN));
		assertEquals(6, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(ArcadeSession.State.PAYOUT_COMPLETE, store.get(s.id()).orElseThrow().state());
	}

	@Test
	void lossConsumesWagerAndNeverGivesPrize() {
		ArcadeSession s = confirmedRunning(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		assertTrue(service.finishWithResult(s.id(), ArcadeSession.Result.LOSS));
		assertEquals(2, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(0, escrow.deliverCalls);
		assertEquals(1, escrow.deductCalls);
		ArcadeSession done = store.get(s.id()).orElseThrow();
		assertEquals(ArcadeSession.Result.LOSS, done.result());
		assertEquals(ArcadeSession.State.PAYOUT_COMPLETE, done.state());
	}

	@Test
	void drawRefundsWagerWithoutPrize() {
		ArcadeSession s = confirmedRunning(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		assertTrue(service.finishWithResult(s.id(), ArcadeSession.Result.DRAW));
		assertEquals(5, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(0, escrow.deliverCalls);
		assertEquals(0, escrow.deductCalls);
		assertEquals(ArcadeSession.State.PAYOUT_COMPLETE, store.get(s.id()).orElseThrow().state());
	}

	@Test
	void cancelBeforeStartRefundsWager() {
		ArcadeSession s = prepare(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		assertTrue(service.confirm(s.id()).accepted());
		assertTrue(service.finishWithResult(s.id(), ArcadeSession.Result.CANCELLED));
		assertEquals(5, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(0, escrow.deliverCalls);
		assertEquals(ArcadeSession.State.PAYOUT_COMPLETE, store.get(s.id()).orElseThrow().state());
	}

	@Test
	void cancelPreparedBeforeConfirmLeavesInventoryUntouched() {
		ArcadeSession s = prepare(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		assertTrue(service.cancelPrepared(s.id()));
		assertEquals(5, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(0, escrow.removeCalls);
		assertEquals(ArcadeSession.State.CANCELLED, store.get(s.id()).orElseThrow().state());
	}

	@Test
	void restoreHappensBeforePrizeDelivery() {
		ArcadeSession s = confirmedRunning(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		assertTrue(service.finishWithResult(s.id(), ArcadeSession.Result.WIN));
		int restore = escrow.events.indexOf("restore:" + s.id());
		int prize = escrow.events.indexOf("prize:" + s.id());
		assertTrue(restore >= 0 && prize > restore, escrow.events.toString());
		assertEquals(1, escrow.deliverCalls);
	}

	@Test
	void repeatedSettlementNeverDuplicatesPrize() {
		ArcadeSession s = confirmedRunning(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		assertTrue(service.finishWithResult(s.id(), ArcadeSession.Result.WIN));
		assertEquals(6, escrow.count(PLAYER, SOURCE, EMERALD));
		assertTrue(service.settle(s.id()));
		assertTrue(service.settle(s.id()));
		service.retryPending();
		assertEquals(6, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(1, escrow.deliverCalls);
		assertEquals(ArcadeSession.State.PAYOUT_COMPLETE, store.get(s.id()).orElseThrow().state());
	}

	@Test
	void duplicateResultCannotReplaceFirstResult() {
		ArcadeSession s = confirmedRunning(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		assertTrue(service.finishWithResult(s.id(), ArcadeSession.Result.WIN));
		assertFalse(service.finishWithResult(s.id(), ArcadeSession.Result.LOSS));
		assertEquals(ArcadeSession.Result.WIN, store.get(s.id()).orElseThrow().result());
		assertEquals(6, escrow.count(PLAYER, SOURCE, EMERALD));
	}

	@Test
	void pendingPayoutRetriesAndDeliversOnceWhenSpaceFrees() {
		ArcadeSession s = confirmedRunning(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		escrow.failDelivery = true;
		assertTrue(service.finishWithResult(s.id(), ArcadeSession.Result.WIN));
		ArcadeSession pending = store.get(s.id()).orElseThrow();
		assertEquals(ArcadeSession.State.PROFILE_RESTORED, pending.state());
		assertEquals(5, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(1, escrow.deliverCalls);
		service.retryPending();
		assertEquals(2, escrow.deliverCalls);
		escrow.failDelivery = false;
		service.retryPending();
		assertEquals(6, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(ArcadeSession.State.PAYOUT_COMPLETE, store.get(s.id()).orElseThrow().state());
		service.retryPending();
		assertEquals(6, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(3, escrow.deliverCalls);
	}

	@Test
	void offlinePlayerDefersRestoreUntilJoin() {
		ArcadeSession s = confirmedRunning(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		escrow.setOnline(PLAYER, false);
		assertTrue(service.finishWithResult(s.id(), ArcadeSession.Result.WIN));
		ArcadeSession waiting = store.get(s.id()).orElseThrow();
		assertEquals(ArcadeSession.State.RESULT_RECORDED, waiting.state());
		assertEquals(1, escrow.removeCalls);
		escrow.setOnline(PLAYER, true);
		service.onPlayerJoin(PLAYER);
		assertEquals(6, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(ArcadeSession.State.PAYOUT_COMPLETE, store.get(s.id()).orElseThrow().state());
		service.onPlayerJoin(PLAYER);
		assertEquals(6, escrow.count(PLAYER, SOURCE, EMERALD));
	}

	@Test
	void disconnectDuringRunningForfeitsAndRestoresOnJoin() {
		ArcadeSession s = confirmedRunning(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		escrow.setOnline(PLAYER, false);
		service.onPlayerDisconnect(PLAYER);
		ArcadeSession rec = store.get(s.id()).orElseThrow();
		assertEquals(ArcadeSession.Result.LOSS, rec.result());
		assertEquals(ArcadeSession.State.RESULT_RECORDED, rec.state());
		escrow.setOnline(PLAYER, true);
		service.onPlayerJoin(PLAYER);
		assertEquals(2, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(ArcadeSession.State.PAYOUT_COMPLETE, store.get(s.id()).orElseThrow().state());
	}

	@Test
	void disconnectWhileReservedCancelsWithRefund() {
		ArcadeSession s = prepare(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		assertTrue(service.confirm(s.id()).accepted());
		service.onPlayerDisconnect(PLAYER);
		ArcadeSession rec = store.get(s.id()).orElseThrow();
		assertEquals(ArcadeSession.Result.CANCELLED, rec.result());
		assertEquals(ArcadeSession.State.PAYOUT_COMPLETE, rec.state());
		assertEquals(5, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(0, escrow.deliverCalls);
	}

	@Test
	void reloadAfterReservedCancelsAndRefundsExactlyOnce() {
		ArcadeSession s = prepare(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		assertTrue(service.confirm(s.id()).accepted());
		assertEquals(2, escrow.count(PLAYER, SOURCE, EMERALD));

		ArcadeSessionStore reloadedStore = new ArcadeSessionStore(dir);
		ArcadeService recovered = new ArcadeService(reloadedStore, rules(), escrow, () -> clock++);
		recovered.recoverOnStartup();
		assertEquals(5, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(ArcadeSession.State.PAYOUT_COMPLETE, reloadedStore.get(s.id()).orElseThrow().state());
		assertEquals(ArcadeSession.Result.CANCELLED, reloadedStore.get(s.id()).orElseThrow().result());
		int removesBefore = escrow.removeCalls;
		recovered.recoverOnStartup();
		recovered.onPlayerJoin(PLAYER);
		assertEquals(5, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(removesBefore, escrow.removeCalls);
	}

	@Test
	void reloadAfterRunningRefundsAsInterruptedWithoutPrize() {
		ArcadeSession s = confirmedRunning(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		assertEquals(2, escrow.count(PLAYER, SOURCE, EMERALD));

		ArcadeSessionStore reloadedStore = new ArcadeSessionStore(dir);
		ArcadeService recovered = new ArcadeService(reloadedStore, rules(), escrow, () -> clock++);
		recovered.recoverOnStartup();
		assertEquals(5, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(0, escrow.deliverCalls);
		assertEquals(ArcadeSession.Result.CANCELLED, reloadedStore.get(s.id()).orElseThrow().result());
		assertEquals(ArcadeSession.State.PAYOUT_COMPLETE, reloadedStore.get(s.id()).orElseThrow().state());
		recovered.recoverOnStartup();
		assertEquals(5, escrow.count(PLAYER, SOURCE, EMERALD));
	}

	@Test
	void reloadAfterResultRecordedRestoresAndPaysOnce() {
		ArcadeSession s = confirmedRunning(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		escrow.setOnline(PLAYER, false);
		assertTrue(service.finishWithResult(s.id(), ArcadeSession.Result.WIN));
		assertEquals(ArcadeSession.State.RESULT_RECORDED, store.get(s.id()).orElseThrow().state());
		assertEquals(2, escrow.count(PLAYER, SOURCE, EMERALD));

		ArcadeSessionStore reloadedStore = new ArcadeSessionStore(dir);
		ArcadeService recovered = new ArcadeService(reloadedStore, rules(), escrow, () -> clock++);
		// Offline on startup: stays recorded, nothing delivered.
		escrow.setOnline(PLAYER, false);
		recovered.recoverOnStartup();
		assertEquals(ArcadeSession.State.RESULT_RECORDED, reloadedStore.get(s.id()).orElseThrow().state());
		escrow.setOnline(PLAYER, true);
		recovered.recoverOnStartup();
		assertEquals(6, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(ArcadeSession.State.PAYOUT_COMPLETE, reloadedStore.get(s.id()).orElseThrow().state());
		int deliveries = escrow.deliverCalls;
		recovered.recoverOnStartup();
		recovered.onPlayerJoin(PLAYER);
		assertEquals(6, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(deliveries, escrow.deliverCalls);
	}

	@Test
	void reloadAfterProfileRestoredWithPendingPayoutDeliversOnce() {
		ArcadeSession s = confirmedRunning(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		escrow.failDelivery = true;
		assertTrue(service.finishWithResult(s.id(), ArcadeSession.Result.WIN));
		assertEquals(ArcadeSession.State.PROFILE_RESTORED, store.get(s.id()).orElseThrow().state());
		assertEquals(5, escrow.count(PLAYER, SOURCE, EMERALD));

		ArcadeSessionStore reloadedStore = new ArcadeSessionStore(dir);
		ArcadeService recovered = new ArcadeService(reloadedStore, rules(), escrow, () -> clock++);
		escrow.failDelivery = false;
		recovered.recoverOnStartup();
		assertEquals(6, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(ArcadeSession.State.PAYOUT_COMPLETE, reloadedStore.get(s.id()).orElseThrow().state());
		recovered.recoverOnStartup();
		assertEquals(6, escrow.count(PLAYER, SOURCE, EMERALD));
	}

	@Test
	void reloadAfterPayoutCompleteIsIdempotent() {
		ArcadeSession s = confirmedRunning(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		assertTrue(service.finishWithResult(s.id(), ArcadeSession.Result.WIN));
		assertEquals(6, escrow.count(PLAYER, SOURCE, EMERALD));
		ArcadeSessionStore reloadedStore = new ArcadeSessionStore(dir);
		ArcadeService recovered = new ArcadeService(reloadedStore, rules(), escrow, () -> clock++);
		recovered.recoverOnStartup();
		recovered.onPlayerJoin(PLAYER);
		assertEquals(6, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(1, escrow.deliverCalls);
	}

	@Test
	void serverStoppingCancelsRunningWithRefund() {
		ArcadeSession s = confirmedRunning(3, DIAMOND, 1, WagerRules.Difficulty.EASY);
		service.onServerStopping();
		assertEquals(5, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(ArcadeSession.Result.CANCELLED, store.get(s.id()).orElseThrow().result());
		assertEquals(ArcadeSession.State.PAYOUT_COMPLETE, store.get(s.id()).orElseThrow().state());
		assertEquals(0, escrow.deliverCalls);
	}

	@Test
	void preparedSnapshotRecoveryRestoresThenCancels() {
		ArcadeSession s = prepare(3, EMERALD, 1, WagerRules.Difficulty.EASY);
		// Emulate a crash right after the snapshot flag was persisted and the wager was removed.
		store.update(s.id(), x -> {
			x.markSnapshotSaved(clock++);
			return x;
		});
		escrow.captureOriginal(store.get(s.id()).orElseThrow());
		escrow.removeWager(store.get(s.id()).orElseThrow());
		assertEquals(2, escrow.count(PLAYER, SOURCE, EMERALD));

		ArcadeSessionStore reloadedStore = new ArcadeSessionStore(dir);
		ArcadeService recovered = new ArcadeService(reloadedStore, rules(), escrow, () -> clock++);
		recovered.recoverOnStartup();
		assertEquals(5, escrow.count(PLAYER, SOURCE, EMERALD));
		assertEquals(ArcadeSession.State.CANCELLED, reloadedStore.get(s.id()).orElseThrow().state());
		recovered.recoverOnStartup();
		assertEquals(5, escrow.count(PLAYER, SOURCE, EMERALD));
	}
}

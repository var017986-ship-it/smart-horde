package com.smarthorde.arcade;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Pure, server-authoritative arcade session coordinator. Handles admission, confirmation,
 * result fixing, restoration and idempotent payout without touching Minecraft classes directly;
 * all world mutation goes through {@link ProfileEscrow}.
 */
public final class ArcadeService {
	public static final String MODE_TNT_RUN = "tnt_run";

	public record PrepareResult(boolean accepted, String reasonKey, ArcadeSession session) {
		public static PrepareResult reject(String reasonKey) {
			return new PrepareResult(false, reasonKey, null);
		}
	}

	public record ConfirmResult(boolean accepted, String reasonKey, ArcadeSession session) {
		public static ConfirmResult reject(String reasonKey) {
			return new ConfirmResult(false, reasonKey, null);
		}
	}

	private final ArcadeSessionStore store;
	private final WagerRules rules;
	private final ProfileEscrow escrow;
	private final LongSupplier clock;

	public ArcadeService(ArcadeSessionStore store, WagerRules rules, ProfileEscrow escrow, LongSupplier clock) {
		this.store = Objects.requireNonNull(store);
		this.rules = Objects.requireNonNull(rules);
		this.escrow = Objects.requireNonNull(escrow);
		this.clock = Objects.requireNonNull(clock);
	}

	public ArcadeSessionStore store() {
		return store;
	}

	public WagerRules rules() {
		return rules;
	}

	public ProfileEscrow escrow() {
		return escrow;
	}

	private long now() {
		return clock.getAsLong();
	}

	/**
	 * Validates a prospective solo TNT Run session and stores it as PREPARED. Does not touch the
	 * player's items or profile; confirmation is a separate step.
	 */
	public PrepareResult prepare(
			String playerId, String mode, ArcadeSession.Origin origin, String sourceMode,
			WagerRules.WagerStack wagerStack, int wagerCount,
			String prizeItemId, int prizeCount, WagerRules.Difficulty chosenDifficulty
	) {
		if (playerId == null || playerId.isBlank()) return PrepareResult.reject("arcade.reject.player");
		if (mode == null || mode.isBlank()) return PrepareResult.reject("arcade.reject.mode");
		if (origin == null) return PrepareResult.reject("arcade.reject.origin");
		if (sourceMode == null || sourceMode.isBlank()) return PrepareResult.reject("arcade.reject.source");
		if (chosenDifficulty == null) return PrepareResult.reject("arcade.reject.difficulty_too_low");
		if (!store.unfinishedForPlayer(playerId).isEmpty()) {
			return PrepareResult.reject("arcade.reject.session_exists");
		}
		WagerRules.Decision decision = rules.validateForDifficulty(
				wagerStack, wagerCount, prizeItemId, prizeCount, chosenDifficulty);
		if (!decision.accepted()) {
			return PrepareResult.reject(decision.reasonKey());
		}
		WagerRules.CatalogEntry wagerEntry = rules.entry(wagerStack.itemId());
		WagerRules.CatalogEntry prizeEntry = rules.entry(prizeItemId);
		if (wagerEntry == null || prizeEntry == null) {
			return PrepareResult.reject(WagerRules.REASON_ITEM_NOT_ALLOWED);
		}
		ArcadeSession session = ArcadeSession.create(
				UUID.randomUUID().toString(), playerId, mode, origin, sourceMode,
				wagerStack.itemId(), wagerCount, prizeItemId, prizeCount,
				decision.wagerPrice(), decision.prizePrice(), chosenDifficulty.id, now());
		ArcadeSession stored = store.create(session);
		return new PrepareResult(true, "", stored);
	}

	/**
	 * Captures the untouched profile, removes the wager exactly once and enters WAGER_RESERVED.
	 * A repeated confirm for an already-confirmed session is a no-op success.
	 */
	public ConfirmResult confirm(String sessionId) {
		Optional<ArcadeSession> opt = store.get(sessionId);
		if (opt.isEmpty()) return ConfirmResult.reject("arcade.reject.session_missing");
		ArcadeSession current = opt.get();
		if (current.state() == ArcadeSession.State.WAGER_RESERVED
				|| current.state() == ArcadeSession.State.RUNNING) {
			return new ConfirmResult(true, "", current);
		}
		if (current.state() != ArcadeSession.State.PREPARED) {
			return ConfirmResult.reject(current.state() == ArcadeSession.State.CANCELLED
					? "arcade.reject.cancelled" : "arcade.reject.already_finished");
		}

		ArcadeSession snapshotDraft = current.copy();
		if (!escrow.captureOriginal(snapshotDraft)) {
			cancelPrepared(sessionId);
			return ConfirmResult.reject("arcade.reject.snapshot_failed");
		}
		ArcadeSession saved = store.update(sessionId, s -> {
			s.markSnapshotSaved(now());
			return s;
		});

		if (!escrow.removeWager(saved)) {
			// Atomic remove failed; restore from the untouched original snapshot before cancelling.
			escrow.restoreOriginal(saved);
			escrow.discardSnapshot(saved);
			store.update(sessionId, s -> {
				s.transitionTo(ArcadeSession.State.CANCELLED, now());
				return s;
			});
			return ConfirmResult.reject("arcade.reject.wager_unavailable");
		}
		ArcadeSession confirmed = store.update(sessionId, s -> {
			s.transitionTo(ArcadeSession.State.WAGER_RESERVED, now());
			return s;
		});
		return new ConfirmResult(true, "", confirmed);
	}

	/** Moves WAGER_RESERVED to RUNNING. Repeated start for a running session is a no-op success. */
	public boolean start(String sessionId) {
		Optional<ArcadeSession> opt = store.get(sessionId);
		if (opt.isEmpty()) return false;
		ArcadeSession s = opt.get();
		if (s.state() == ArcadeSession.State.RUNNING) return true;
		if (s.state() != ArcadeSession.State.WAGER_RESERVED) return false;
		store.update(sessionId, x -> {
			x.transitionTo(ArcadeSession.State.RUNNING, now());
			return x;
		});
		return true;
	}

	public void setArenaSlot(String sessionId, int slot) {
		store.update(sessionId, s -> {
			s.setArenaSlot(slot, now());
			return s;
		});
	}

	/**
	 * Fixes the result of a running session (or cancels a reserved pre-start session). Duplicate
	 * results are ignored and never replace the first recorded result. Settlement runs immediately
	 * when possible and retries later for offline players.
	 */
	public boolean finishWithResult(String sessionId, ArcadeSession.Result result) {
		if (result == null) return false;
		Optional<ArcadeSession> opt = store.get(sessionId);
		if (opt.isEmpty()) return false;
		ArcadeSession s = opt.get();
		if (s.state() == ArcadeSession.State.RESULT_RECORDED
				|| s.state() == ArcadeSession.State.PROFILE_RESTORED
				|| s.state() == ArcadeSession.State.PAYOUT_COMPLETE) {
			boolean same = s.result() == result;
			if (same) settle(sessionId);
			return same;
		}
		if (s.state() == ArcadeSession.State.CANCELLED || s.state() == ArcadeSession.State.PREPARED) {
			return false;
		}
		if (s.state() == ArcadeSession.State.WAGER_RESERVED && result != ArcadeSession.Result.CANCELLED) {
			return false;
		}
		try {
			store.update(sessionId, x -> {
				x.recordResult(result, now());
				return x;
			});
		} catch (IllegalStateException e) {
			return false;
		}
		settle(sessionId);
		return true;
	}

	/**
	 * Cancels a session that has not started. If a snapshot was already captured, the original
	 * profile is restored first. Returns false if restoration is still pending (offline player).
	 */
	public boolean cancelPrepared(String sessionId) {
		Optional<ArcadeSession> opt = store.get(sessionId);
		if (opt.isEmpty()) return false;
		ArcadeSession s = opt.get();
		if (s.state() == ArcadeSession.State.CANCELLED) return true;
		if (s.state() != ArcadeSession.State.PREPARED) return false;
		if (s.snapshotSaved()) {
			ProfileEscrow.RestoreResult rr = escrow.restoreOriginal(s);
			if (rr == ProfileEscrow.RestoreResult.PENDING) return false;
			// RESTORED or FAILED (original untouched): the snapshot has served its purpose.
		}
		escrow.discardSnapshot(s);
		store.update(sessionId, x -> {
			x.transitionTo(ArcadeSession.State.CANCELLED, now());
			return x;
		});
		return true;
	}

	/**
	 * Drives restoration and payout for sessions that already have a fixed result.
	 * Safe to call repeatedly: every step is persisted before the next one and terminal sessions
	 * are ignored.
	 */
	public boolean settle(String sessionId) {
		Optional<ArcadeSession> opt = store.get(sessionId);
		if (opt.isEmpty()) return false;
		ArcadeSession s = opt.get();
		if (s.isTerminal() || s.state() == ArcadeSession.State.PREPARED
				|| s.state() == ArcadeSession.State.WAGER_RESERVED
				|| s.state() == ArcadeSession.State.RUNNING) {
			return s.isTerminal();
		}

		if (s.state() == ArcadeSession.State.RESULT_RECORDED) {
			ProfileEscrow.RestoreResult rr = escrow.restoreOriginal(s);
			if (rr == ProfileEscrow.RestoreResult.PENDING) return false;
			if (rr != ProfileEscrow.RestoreResult.RESTORED) return false;
			if (s.result() == ArcadeSession.Result.LOSS) {
				if (!escrow.deductLostWager(s)) {
					// Original snapshot is still authoritative; next retry repeats restore+deduct.
					return false;
				}
			}
			s = store.update(sessionId, x -> {
				x.transitionTo(ArcadeSession.State.PROFILE_RESTORED, now());
				return x;
			});
		}

		if (s.state() == ArcadeSession.State.PROFILE_RESTORED) {
			if (s.needsPrizePayout()) {
				ProfileEscrow.PayoutResult pr = escrow.deliverPrize(s);
				if (pr == ProfileEscrow.PayoutResult.PENDING) return false;
				if (pr != ProfileEscrow.PayoutResult.DELIVERED) return false;
			}
			s = store.update(sessionId, x -> {
				x.transitionTo(ArcadeSession.State.PAYOUT_COMPLETE, now());
				return x;
			});
			escrow.discardSnapshot(s);
			return true;
		}
		return false;
	}

	/** Retries pending restores/payouts for every unfinished session. */
	public void retryPending() {
		for (ArcadeSession s : store.unfinished()) {
			switch (s.state()) {
				case PREPARED -> {
					if (s.snapshotSaved()) cancelPrepared(s.id());
				}
				case RESULT_RECORDED, PROFILE_RESTORED -> settle(s.id());
				default -> {
				}
			}
		}
	}

	/**
	 * Runtime disconnect: a running match is forfeited (LOSS), a reserved pre-start session is
	 * cancelled with refund. Restoration may stay pending until the player rejoins.
	 */
	public void onPlayerDisconnect(String playerId) {
		for (ArcadeSession s : store.unfinishedForPlayer(playerId)) {
			switch (s.state()) {
				case PREPARED -> {
					if (s.snapshotSaved()) cancelPrepared(s.id());
					else cancelPrepared(s.id());
				}
				case WAGER_RESERVED -> finishWithResult(s.id(), ArcadeSession.Result.CANCELLED);
				case RUNNING -> finishWithResult(s.id(), ArcadeSession.Result.LOSS);
				case RESULT_RECORDED, PROFILE_RESTORED -> settle(s.id());
				default -> {
				}
			}
		}
	}

	/**
	 * Called when a player joins. Retries pending restoration/payout for their unfinished sessions,
	 * including cancellation of a half-confirmed PREPARED snapshot.
	 */
	public void onPlayerJoin(String playerId) {
		for (ArcadeSession s : store.unfinishedForPlayer(playerId)) {
			switch (s.state()) {
				case PREPARED -> cancelPrepared(s.id());
				case WAGER_RESERVED -> finishWithResult(s.id(), ArcadeSession.Result.CANCELLED);
				case RUNNING -> {
					// A live running session does not survive a disconnect; recovery treats it as
					// an interrupted match only when the server itself restarted. On join recovery
					// the match is no longer ticking, so refund as CANCELLED.
					finishWithResult(s.id(), ArcadeSession.Result.CANCELLED);
				}
				case RESULT_RECORDED, PROFILE_RESTORED -> settle(s.id());
				default -> {
				}
			}
		}
	}

	/**
	 * Explicit server stop: active matches and reserved pre-start sessions are refunded
	 * (CANCELLED), then settlement is attempted while players may still be online. Anything that
	 * cannot restore now remains persisted and is retried on next join/startup.
	 */
	public void onServerStopping() {
		for (ArcadeSession s : store.unfinished()) {
			switch (s.state()) {
				case PREPARED -> cancelPrepared(s.id());
				case WAGER_RESERVED, RUNNING -> finishWithResult(s.id(), ArcadeSession.Result.CANCELLED);
				case RESULT_RECORDED, PROFILE_RESTORED -> settle(s.id());
				default -> {
				}
			}
		}
	}

	/**
	 * Startup recovery: anything that was PREPARED/RESERVED/RUNNING without a fixed result was
	 * interrupted by a crash or shutdown and is refunded; recorded results are settled.
	 */
	public void recoverOnStartup() {
		for (ArcadeSession s : store.unfinished()) {
			switch (s.state()) {
				case PREPARED -> {
					if (s.snapshotSaved()) cancelPrepared(s.id());
					else {
						escrow.discardSnapshot(s);
						store.update(s.id(), x -> {
							x.transitionTo(ArcadeSession.State.CANCELLED, now());
							return x;
						});
					}
				}
				case WAGER_RESERVED -> finishWithResult(s.id(), ArcadeSession.Result.CANCELLED);
				case RUNNING -> finishWithResult(s.id(), ArcadeSession.Result.CANCELLED);
				case RESULT_RECORDED, PROFILE_RESTORED -> settle(s.id());
				default -> {
				}
			}
		}
	}
}

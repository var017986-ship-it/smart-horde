package com.smarthorde.arcade;

/**
 * Adapter between the pure arcade session state machine and the concrete player/world storage.
 * The snapshot always represents the ORIGINAL profile (including the wager). Restoring that
 * snapshot brings the wager back; a LOSS is implemented by restoring and then deducting the wager,
 * while a WIN restores the snapshot and additionally delivers the prize. This makes every recovery
 * step derivable from the original snapshot and the session record, so retries are idempotent.
 */
public interface ProfileEscrow {
	enum RestoreResult {
		RESTORED,
		/** Player is offline or the destination is temporarily unavailable; retry later. */
		PENDING,
		FAILED
	}

	enum PayoutResult {
		DELIVERED,
		/** No inventory space yet; keep the session pending and retry. */
		PENDING,
		FAILED
	}

	boolean isPlayerOnline(String playerId);

	/** Captures the untouched original profile. Must not mutate the player. */
	boolean captureOriginal(ArcadeSession session);

	/** Atomically removes the wager from the profile source (live or saved NBT). */
	boolean removeWager(ArcadeSession session);

	/**
	 * Restores the original profile snapshot and returns the player to the origin state if online.
	 * PENDING means the player is offline and restoration must be retried when they join.
	 */
	RestoreResult restoreOriginal(ArcadeSession session);

	/** After a successful restore for a LOSS: deducts the lost wager from the restored profile. */
	boolean deductLostWager(ArcadeSession session);

	/**
	 * Delivers the session's prize after restoration. Returns PENDING when the profile/inventory
	 * cannot hold it yet; callers retry later. Must not deliver twice once it returns DELIVERED.
	 */
	PayoutResult deliverPrize(ArcadeSession session);

	/** Releases snapshot files/bookkeeping once no recovery is needed anymore. */
	void discardSnapshot(ArcadeSession session);
}

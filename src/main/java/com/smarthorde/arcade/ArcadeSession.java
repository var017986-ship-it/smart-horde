package com.smarthorde.arcade;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * One arcade match attempt and its durable escrow state. The session is the single authority for
 * which wager was reserved, which result was fixed, and how far restoration/payout has progressed.
 *
 * <p>State machine:</p>
 * <pre>
 * PREPARED --confirm--> WAGER_RESERVED --start--> RUNNING --recordResult--> RESULT_RECORDED
 *                                  \--recordResult(CANCELLED)------------> RESULT_RECORDED
 * PREPARED --cancel--> CANCELLED
 * RESULT_RECORDED --restore--> PROFILE_RESTORED --payout--> PAYOUT_COMPLETE
 * </pre>
 */
public final class ArcadeSession {
	public enum State {
		PREPARED,
		WAGER_RESERVED,
		RUNNING,
		RESULT_RECORDED,
		PROFILE_RESTORED,
		PAYOUT_COMPLETE,
		CANCELLED
	}

	public enum Result {
		WIN,
		LOSS,
		DRAW,
		CANCELLED
	}

	public enum Origin {
		/** Player started in Hub; wager/payout live in the saved Fun/Full profile NBT. */
		HUB,
		/** Player started in Fun/Full; the live player profile was snapshotted and is restored. */
		LIVE
	}

	static final int SCHEMA_VERSION = 1;

	private static final Map<State, Set<State>> ALLOWED_TRANSITIONS = buildTransitions();

	int schema = SCHEMA_VERSION;
	String id;
	String playerId;
	String mode = "tnt_run";
	Origin origin = Origin.HUB;
	String sourceMode = "fun";
	int arenaSlot = -1;
	String wagerItemId;
	int wagerCount;
	String prizeItemId;
	int prizeCount;
	int wagerPrice;
	int prizePrice;
	String difficulty = "easy";
	State state = State.PREPARED;
	Result result;
	boolean snapshotSaved = false;
	long createdAtMs;
	long updatedAtMs;

	/** For Gson only. */
	ArcadeSession() {
	}

	public static ArcadeSession create(
			String id, String playerId, String mode, Origin origin, String sourceMode,
			String wagerItemId, int wagerCount, String prizeItemId, int prizeCount,
			int wagerPrice, int prizePrice, String difficulty, long nowMs
	) {
		if (id == null || id.isBlank()) throw new IllegalArgumentException("id");
		if (playerId == null || playerId.isBlank()) throw new IllegalArgumentException("playerId");
		if (mode == null || mode.isBlank()) throw new IllegalArgumentException("mode");
		if (origin == null) throw new IllegalArgumentException("origin");
		if (sourceMode == null || sourceMode.isBlank()) throw new IllegalArgumentException("sourceMode");
		ArcadeSession s = new ArcadeSession();
		s.id = id;
		s.playerId = playerId;
		s.mode = mode;
		s.origin = origin;
		s.sourceMode = sourceMode;
		s.wagerItemId = wagerItemId;
		s.wagerCount = wagerCount;
		s.prizeItemId = prizeItemId;
		s.prizeCount = prizeCount;
		s.wagerPrice = wagerPrice;
		s.prizePrice = prizePrice;
		s.difficulty = difficulty;
		s.createdAtMs = nowMs;
		s.updatedAtMs = nowMs;
		return s;
	}

	private static Map<State, Set<State>> buildTransitions() {
		Map<State, Set<State>> m = new EnumMap<>(State.class);
		m.put(State.PREPARED, EnumSet.of(State.WAGER_RESERVED, State.CANCELLED));
		m.put(State.WAGER_RESERVED, EnumSet.of(State.RUNNING, State.RESULT_RECORDED));
		m.put(State.RUNNING, EnumSet.of(State.RESULT_RECORDED));
		m.put(State.RESULT_RECORDED, EnumSet.of(State.PROFILE_RESTORED));
		m.put(State.PROFILE_RESTORED, EnumSet.of(State.PAYOUT_COMPLETE));
		m.put(State.PAYOUT_COMPLETE, EnumSet.noneOf(State.class));
		m.put(State.CANCELLED, EnumSet.noneOf(State.class));
		return m;
	}

	ArcadeSession copy() {
		ArcadeSession c = new ArcadeSession();
		c.schema = schema;
		c.id = id;
		c.playerId = playerId;
		c.mode = mode;
		c.origin = origin;
		c.sourceMode = sourceMode;
		c.arenaSlot = arenaSlot;
		c.wagerItemId = wagerItemId;
		c.wagerCount = wagerCount;
		c.prizeItemId = prizeItemId;
		c.prizeCount = prizeCount;
		c.wagerPrice = wagerPrice;
		c.prizePrice = prizePrice;
		c.difficulty = difficulty;
		c.state = state;
		c.result = result;
		c.snapshotSaved = snapshotSaved;
		c.createdAtMs = createdAtMs;
		c.updatedAtMs = updatedAtMs;
		return c;
	}

	public String id() { return id; }
	public String playerId() { return playerId; }
	public String mode() { return mode; }
	public Origin origin() { return origin; }
	public String sourceMode() { return sourceMode; }
	public int arenaSlot() { return arenaSlot; }
	public String wagerItemId() { return wagerItemId; }
	public int wagerCount() { return wagerCount; }
	public String prizeItemId() { return prizeItemId; }
	public int prizeCount() { return prizeCount; }
	public int wagerPrice() { return wagerPrice; }
	public int prizePrice() { return prizePrice; }
	public String difficulty() { return difficulty; }
	public State state() { return state; }
	public Result result() { return result; }
	public boolean snapshotSaved() { return snapshotSaved; }
	public long createdAtMs() { return createdAtMs; }
	public long updatedAtMs() { return updatedAtMs; }

	public boolean isTerminal() {
		return state == State.PAYOUT_COMPLETE || state == State.CANCELLED;
	}

	public boolean isRunning() {
		return state == State.RUNNING;
	}

	public boolean needsPrizePayout() {
		return result == Result.WIN && prizeItemId != null && prizeCount > 0;
	}

	void markSnapshotSaved(long nowMs) {
		if (state != State.PREPARED) {
			throw new IllegalStateException("Only prepared sessions can capture a snapshot: " + state);
		}
		snapshotSaved = true;
		updatedAtMs = nowMs;
	}

	void transitionTo(State next, long nowMs) {
		if (next == null) throw new IllegalArgumentException("next");
		if (next == State.RESULT_RECORDED) {
			throw new IllegalStateException("Use recordResult to enter RESULT_RECORDED");
		}
		if (!ALLOWED_TRANSITIONS.getOrDefault(state, Set.of()).contains(next)) {
			throw new IllegalStateException("Illegal arcade transition " + state + " -> " + next);
		}
		state = next;
		updatedAtMs = nowMs;
	}

	void recordResult(Result r, long nowMs) {
		if (r == null) throw new IllegalArgumentException("result");
		if (result != null || state == State.RESULT_RECORDED || state == State.PROFILE_RESTORED || state == State.PAYOUT_COMPLETE) {
			throw new IllegalStateException("Result already recorded: " + result);
		}
		if (state != State.RUNNING && state != State.WAGER_RESERVED) {
			throw new IllegalStateException("Cannot record result in state " + state);
		}
		if (state == State.WAGER_RESERVED && r != Result.CANCELLED) {
			throw new IllegalStateException("Pre-start session can only be cancelled");
		}
		if (state == State.RUNNING && r == Result.CANCELLED) {
			// Server shutdown/interrupted matches refund as CANCELLED from RUNNING as well.
			result = r;
			state = State.RESULT_RECORDED;
			updatedAtMs = nowMs;
			return;
		}
		if (!ALLOWED_TRANSITIONS.getOrDefault(state, Set.of()).contains(State.RESULT_RECORDED)) {
			throw new IllegalStateException("Illegal transition " + state + " -> RESULT_RECORDED");
		}
		result = r;
		state = State.RESULT_RECORDED;
		updatedAtMs = nowMs;
	}

	void setArenaSlot(int slot, long nowMs) {
		arenaSlot = slot;
		updatedAtMs = nowMs;
	}

	@Override
	public String toString() {
		return "ArcadeSession{" + id + ", player=" + playerId + ", mode=" + mode + ", origin=" + origin
				+ ", source=" + sourceMode + ", wager=" + wagerItemId + "x" + wagerCount
				+ ", prize=" + prizeItemId + "x" + prizeCount + ", state=" + state + ", result=" + result
				+ ", snapshotSaved=" + snapshotSaved + "}";
	}
}

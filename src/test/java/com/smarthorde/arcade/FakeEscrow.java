package com.smarthorde.arcade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** In-memory ProfileEscrow used to verify the pure session lifecycle and crash recovery. */
final class FakeEscrow implements ProfileEscrow {
	static final class Profile {
		Map<String, Integer> items = new LinkedHashMap<>();

		Profile copy() {
			Profile p = new Profile();
			p.items.putAll(items);
			return p;
		}
	}

	final Map<String, Profile> profiles = new HashMap<>();
	final Map<String, Profile> snapshots = new HashMap<>();
	final Map<String, Boolean> online = new HashMap<>();
	boolean failDelivery = false;
	final List<String> events = new ArrayList<>();
	int captureCalls;
	int removeCalls;
	int restoreCalls;
	int deductCalls;
	int deliverCalls;
	int discardCalls;

	private String profileKey(ArcadeSession s) {
		return s.playerId() + ":" + s.sourceMode();
	}

	Profile profile(String playerId, String sourceMode) {
		return profiles.computeIfAbsent(playerId + ":" + sourceMode, k -> new Profile());
	}

	void seed(String playerId, String sourceMode, String itemId, int count) {
		profile(playerId, sourceMode).items.put(itemId, count);
	}

	int count(String playerId, String sourceMode, String itemId) {
		return profile(playerId, sourceMode).items.getOrDefault(itemId, 0);
	}

	void setOnline(String playerId, boolean value) {
		online.put(playerId, value);
	}

	boolean isOnline(String playerId) {
		return online.getOrDefault(playerId, true);
	}

	@Override
	public boolean isPlayerOnline(String playerId) {
		return isOnline(playerId);
	}

	@Override
	public boolean captureOriginal(ArcadeSession session) {
		captureCalls++;
		events.add("capture:" + session.id());
		snapshots.put(session.id(), profile(session.playerId(), session.sourceMode()).copy());
		return true;
	}

	@Override
	public boolean removeWager(ArcadeSession session) {
		removeCalls++;
		Profile p = profile(session.playerId(), session.sourceMode());
		int have = p.items.getOrDefault(session.wagerItemId(), 0);
		if (have < session.wagerCount()) return false;
		if (have == session.wagerCount()) p.items.remove(session.wagerItemId());
		else p.items.put(session.wagerItemId(), have - session.wagerCount());
		events.add("remove:" + session.id());
		return true;
	}

	@Override
	public RestoreResult restoreOriginal(ArcadeSession session) {
		restoreCalls++;
		if (!isOnline(session.playerId())) return RestoreResult.PENDING;
		Profile snap = snapshots.get(session.id());
		if (snap == null) return RestoreResult.FAILED;
		profiles.put(profileKey(session), snap.copy());
		events.add("restore:" + session.id());
		return RestoreResult.RESTORED;
	}

	@Override
	public boolean deductLostWager(ArcadeSession session) {
		deductCalls++;
		Profile p = profile(session.playerId(), session.sourceMode());
		int have = p.items.getOrDefault(session.wagerItemId(), 0);
		if (have < session.wagerCount()) return false;
		if (have == session.wagerCount()) p.items.remove(session.wagerItemId());
		else p.items.put(session.wagerItemId(), have - session.wagerCount());
		events.add("deduct:" + session.id());
		return true;
	}

	@Override
	public PayoutResult deliverPrize(ArcadeSession session) {
		deliverCalls++;
		if (failDelivery) return PayoutResult.PENDING;
		Profile p = profile(session.playerId(), session.sourceMode());
		p.items.merge(session.prizeItemId(), session.prizeCount(), Integer::sum);
		events.add("prize:" + session.id());
		return PayoutResult.DELIVERED;
	}

	@Override
	public void discardSnapshot(ArcadeSession session) {
		discardCalls++;
		snapshots.remove(session.id());
		events.add("discard:" + session.id());
	}
}

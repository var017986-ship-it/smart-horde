package com.smarthorde.arcade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pure bookkeeping for arena ownership: which session reserved which slot, and exactly which blocks
 * and entities belong to that session. Releasing one session can only ever return its own items.
 */
public final class ArenaOwnership {
	public record Release(UUID sessionId, int slot, List<Long> blocks, List<UUID> entities) {}

	private final Map<Integer, UUID> slotOwners = new HashMap<>();
	private final Map<UUID, Integer> sessionSlots = new HashMap<>();
	private final Map<UUID, Set<Long>> blocks = new LinkedHashMap<>();
	private final Map<UUID, Set<UUID>> entities = new LinkedHashMap<>();

	public boolean reserve(UUID sessionId, int slot) {
		if (sessionId == null) throw new IllegalArgumentException("sessionId");
		ArcadeArenaLayout.checkSlot(slot);
		if (sessionSlots.containsKey(sessionId)) return false;
		UUID owner = slotOwners.get(slot);
		if (owner != null) return false;
		slotOwners.put(slot, sessionId);
		sessionSlots.put(sessionId, slot);
		blocks.put(sessionId, new LinkedHashSet<>());
		entities.put(sessionId, new LinkedHashSet<>());
		return true;
	}

	public boolean isSlotBusy(int slot) {
		return slotOwners.containsKey(slot);
	}

	public UUID ownerOfSlot(int slot) {
		return slotOwners.get(slot);
	}

	public Integer slotOf(UUID sessionId) {
		return sessionSlots.get(sessionId);
	}

	public boolean addBlock(UUID sessionId, long packedPos) {
		Set<Long> set = blocks.get(sessionId);
		if (set == null) return false;
		set.add(packedPos);
		return true;
	}

	public boolean ownsBlock(UUID sessionId, long packedPos) {
		Set<Long> set = blocks.get(sessionId);
		return set != null && set.contains(packedPos);
	}

	public boolean addEntity(UUID sessionId, UUID entityId) {
		Set<UUID> set = entities.get(sessionId);
		if (set == null) return false;
		set.add(entityId);
		return true;
	}

	public List<Long> ownedBlocks(UUID sessionId) {
		Set<Long> set = blocks.get(sessionId);
		return set == null ? List.of() : new ArrayList<>(set);
	}

	public List<UUID> ownedEntities(UUID sessionId) {
		Set<UUID> set = entities.get(sessionId);
		return set == null ? List.of() : new ArrayList<>(set);
	}

	/** Removes only this session's ownership record and returns its owned blocks/entities. */
	public Release release(UUID sessionId) {
		Integer slot = sessionSlots.remove(sessionId);
		if (slot == null) {
			return new Release(sessionId, -1, List.of(), List.of());
		}
		slotOwners.remove(slot, sessionId);
		List<Long> owned = new ArrayList<>(blocks.getOrDefault(sessionId, Set.of()));
		List<UUID> ownedEnts = new ArrayList<>(entities.getOrDefault(sessionId, Set.of()));
		blocks.remove(sessionId);
		entities.remove(sessionId);
		return new Release(sessionId, slot, owned, ownedEnts);
	}

	public int firstFreeSlot() {
		for (int i = 0; i < ArcadeArenaLayout.MAX_SLOTS; i++) {
			if (!slotOwners.containsKey(i)) return i;
		}
		return -1;
	}

	public int reservedCount() {
		return slotOwners.size();
	}

	/** Session IDs that currently hold an arena reservation (including ones still being cleaned). */
	public Set<UUID> sessionIds() {
		return Set.copyOf(sessionSlots.keySet());
	}

	// BlockPos-compatible packing (same bit layout as BlockPos.asLong).
	public static long pack(int x, int y, int z) {
		return ((long) (x & 0x3FFFFFF) << 38) | ((long) (y & 0xFFF) << 26) | (long) (z & 0x3FFFFFF);
	}

	public static int unpackX(long packed) {
		return (int) (packed >> 38);
	}

	public static int unpackY(long packed) {
		return (int) ((packed >> 26) & 0xFFF);
	}

	public static int unpackZ(long packed) {
		long z = packed & 0x3FFFFFFL;
		if (z >= 0x2000000L) z -= 0x4000000L; // sign-extend 26-bit coordinate
		return (int) z;
	}
}

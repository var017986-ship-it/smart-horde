package com.smarthorde.arcade;

import com.smarthorde.SmartHordeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Owns the Minecraft-side arena slots in the isolated {@code smarthorde:arcade} dimension:
 * slot reservation, bounded batched build/cleanup of the deterministic TNT Run layout and
 * session-owned entity tracking. Cleanup only ever touches positions belonging to the known
 * arena shape of the slot and only blocks made of arena materials.
 */
public final class ArcadeArenaManager {
	public static final int MAX_TOP_RADIUS = 19;
	private static final int BLOCKS_PER_TICK = 512;
	private static final int PAD_RADIUS = 2;
	private static final int STAND_RADIUS = 2;
	private static final int STAND_OFFSET_X = 24;

	private record BuildOp(long packed, BlockState state) {}

	private final MinecraftServer server;
	private final ServerLevel level;
	private final ArenaOwnership ownership = new ArenaOwnership();
	private final Map<UUID, Deque<BuildOp>> builds = new HashMap<>();
	private final Map<UUID, Deque<Long>> cleanups = new HashMap<>();
	private final Map<UUID, Integer> cleanupSlots = new HashMap<>();
	private final Set<Integer> cleaningSlots = new HashSet<>();
	private final Set<UUID> cleanupStarted = new HashSet<>();
	private final Deque<Long> startupSweep = new ArrayDeque<>();

	public ArcadeArenaManager(MinecraftServer server, ServerLevel level) {
		this.server = server;
		this.level = level;
		// Sweep every slot's deterministic arena shape once on startup to remove leftovers from a
		// crash that interrupted cleanup. The arcade dimension is dedicated exclusively to arenas.
		for (int slot = 0; slot < ArcadeArenaLayout.MAX_SLOTS; slot++) {
			startupSweep.addAll(shape(slot, MAX_TOP_RADIUS));
		}
	}

	public ArenaOwnership ownership() {
		return ownership;
	}

	public static BlockState padBlock() {
		return Blocks.SMOOTH_QUARTZ.defaultBlockState();
	}

	public static BlockState floorBlock(int floorIndex) {
		return switch (floorIndex) {
			case 0 -> Blocks.CONCRETE.white().defaultBlockState();
			case 1 -> Blocks.CONCRETE.lightGray().defaultBlockState();
			default -> Blocks.CONCRETE.gray().defaultBlockState();
		};
	}

	public static BlockState standBlock() {
		return Blocks.GLASS.defaultBlockState();
	}

	private static boolean isArenaMaterial(BlockState state) {
		Block b = state.getBlock();
		return b == Blocks.SMOOTH_QUARTZ || b == Blocks.SEA_LANTERN || b == Blocks.GLASS
				|| b == Blocks.CONCRETE.white() || b == Blocks.CONCRETE.lightGray() || b == Blocks.CONCRETE.gray();
	}

	/** Deterministic arena shape (pad + floors + spectator stand), pad first. */
	public static List<Long> shape(int slot, int topRadius) {
		List<Long> out = new ArrayList<>();
		int cx = ArcadeArenaLayout.centerX(slot);
		int cz = ArcadeArenaLayout.centerZ(slot);
		// Waiting pad first so it is always the first thing built.
		for (int dx = -PAD_RADIUS; dx <= PAD_RADIUS; dx++) {
			for (int dz = -PAD_RADIUS; dz <= PAD_RADIUS; dz++) {
				out.add(ArenaOwnership.pack(cx + dx, ArcadeArenaLayout.WAITING_PAD_Y, cz + dz));
			}
		}
		for (int floor = 0; floor < 3; floor++) {
			int y = ArcadeArenaLayout.floorY(floor);
			int r = ArcadeArenaLayout.floorRadius(topRadius, floor);
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					if (dx * dx + dz * dz <= r * r) {
						out.add(ArenaOwnership.pack(cx + dx, y, cz + dz));
					}
				}
			}
		}
		int sx = cx + STAND_OFFSET_X;
		int sy = ArcadeArenaLayout.SPECTATOR_Y - 1;
		for (int dx = -STAND_RADIUS; dx <= STAND_RADIUS; dx++) {
			for (int dz = -STAND_RADIUS; dz <= STAND_RADIUS; dz++) {
				out.add(ArenaOwnership.pack(sx + dx, sy, cz + dz));
			}
		}
		return out;
	}

	private static boolean isPadPos(int slot, long packed) {
		int cx = ArcadeArenaLayout.centerX(slot);
		int cz = ArcadeArenaLayout.centerZ(slot);
		int x = ArenaOwnership.unpackX(packed);
		int y = ArenaOwnership.unpackY(packed);
		int z = ArenaOwnership.unpackZ(packed);
		return y == ArcadeArenaLayout.WAITING_PAD_Y
				&& Math.abs(x - cx) <= PAD_RADIUS && Math.abs(z - cz) <= PAD_RADIUS;
	}

	private static BlockState stateForPos(int slot, int topRadius, long packed) {
		int cx = ArcadeArenaLayout.centerX(slot);
		int cz = ArcadeArenaLayout.centerZ(slot);
		int x = ArenaOwnership.unpackX(packed);
		int y = ArenaOwnership.unpackY(packed);
		if (y == ArcadeArenaLayout.WAITING_PAD_Y) return padBlock();
		if (y == ArcadeArenaLayout.SPECTATOR_Y - 1) return standBlock();
		for (int floor = 0; floor < 3; floor++) {
			if (y == ArcadeArenaLayout.floorY(floor)) return floorBlock(floor);
		}
		return padBlock();
	}

	// ---------------------------------------------------------------- reservation

	/**
	 * Reserves the first free arena slot for the session. Slots whose previous session is still
	 * being cleaned are treated as busy so re-entry cannot overlap a reset. Returns -1 when full.
	 */
	public int reserve(UUID sessionId) {
		for (int slot = 0; slot < ArcadeArenaLayout.MAX_SLOTS; slot++) {
			if (cleaningSlots.contains(slot) || ownership.isSlotBusy(slot)) continue;
			if (ownership.reserve(sessionId, slot)) {
				cleanupStarted.remove(sessionId);
				return slot;
			}
		}
		return -1;
	}

	public boolean hasFreeSlot() {
		for (int slot = 0; slot < ArcadeArenaLayout.MAX_SLOTS; slot++) {
			if (!cleaningSlots.contains(slot) && !ownership.isSlotBusy(slot)) return true;
		}
		return false;
	}

	public int slotOf(UUID sessionId) {
		Integer slot = ownership.slotOf(sessionId);
		return slot == null ? -1 : slot;
	}

	public boolean trackEntity(UUID sessionId, UUID entityId) {
		return ownership.addEntity(sessionId, entityId);
	}

	public boolean recordBlock(UUID sessionId, long packed) {
		return ownership.addBlock(sessionId, packed);
	}

	// ---------------------------------------------------------------- build

	/** Synchronously places the waiting pad so a teleported player can never fall into the void. */
	public void ensurePadBuilt(UUID sessionId, int slot) {
		int cx = ArcadeArenaLayout.centerX(slot);
		int cz = ArcadeArenaLayout.centerZ(slot);
		for (int dx = -PAD_RADIUS; dx <= PAD_RADIUS; dx++) {
			for (int dz = -PAD_RADIUS; dz <= PAD_RADIUS; dz++) {
				long packed = ArenaOwnership.pack(cx + dx, ArcadeArenaLayout.WAITING_PAD_Y, cz + dz);
				placeBlock(sessionId, slot, packed, padBlock());
			}
		}
		// Small light on the corner edge of the pad (not underfoot).
		long light = ArenaOwnership.pack(cx + PAD_RADIUS, ArcadeArenaLayout.WAITING_PAD_Y, cz + PAD_RADIUS);
		placeBlock(sessionId, slot, light, Blocks.SEA_LANTERN.defaultBlockState());
	}

	public void enqueueBuild(UUID sessionId, int slot, int topRadius) {
		Deque<BuildOp> q = new ArrayDeque<>();
		for (long packed : shape(slot, Math.min(MAX_TOP_RADIUS, Math.max(4, topRadius)))) {
			q.add(new BuildOp(packed, stateForPos(slot, topRadius, packed)));
		}
		builds.put(sessionId, q);
		cleanupStarted.remove(sessionId);
	}

	public boolean isBuildComplete(UUID sessionId) {
		Deque<BuildOp> q = builds.get(sessionId);
		return q != null && q.isEmpty();
	}

	private void placeBlock(UUID sessionId, int slot, long packed, BlockState state) {
		int x = ArenaOwnership.unpackX(packed);
		int y = ArenaOwnership.unpackY(packed);
		int z = ArenaOwnership.unpackZ(packed);
		BlockPos pos = new BlockPos(x, y, z);
		BlockState existing = level.getBlockState(pos);
		if (existing.equals(state)) {
			if (sessionId != null) ownership.addBlock(sessionId, packed);
			return;
		}
		level.getChunk(x >> 4, z >> 4);
		level.setBlock(pos, state, Block.UPDATE_CLIENTS);
		if (sessionId != null) ownership.addBlock(sessionId, packed);
	}

	// ---------------------------------------------------------------- collapse / cleanup

	/** Removes one floor block that belongs to this session's arena. */
	public boolean collapseBlock(UUID sessionId, int slot, long packed) {
		if (!ownership.ownsBlock(sessionId, packed) && !ownership.addBlock(sessionId, packed)) {
			return false;
		}
		int x = ArenaOwnership.unpackX(packed);
		int y = ArenaOwnership.unpackY(packed);
		int z = ArenaOwnership.unpackZ(packed);
		BlockPos pos = new BlockPos(x, y, z);
		BlockState existing = level.getBlockState(pos);
		if (existing.isAir()) return false;
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		return true;
	}

	public boolean isSolidFloor(int x, int y, int z) {
		return !level.getBlockState(new BlockPos(x, y, z)).isAir();
	}

	public void enqueueCleanup(UUID sessionId, int slot) {
		builds.remove(sessionId);
		cleanupStarted.add(sessionId);
		if (slot >= 0) {
			cleanupSlots.put(sessionId, slot);
			cleaningSlots.add(slot);
		}
		ArenaOwnership.Release release = ownership.release(sessionId);
		if (!release.entities().isEmpty()) {
			Set<UUID> ids = new HashSet<>(release.entities());
			List<Entity> toDiscard = new ArrayList<>();
			for (Entity e : level.getAllEntities()) {
				if (e != null && ids.contains(e.getUUID())) toDiscard.add(e);
			}
			for (Entity e : toDiscard) e.discard();
			// Also cover entities that might not be in the loaded entity list yet.
			for (UUID id : ids) {
				Entity e = level.getEntity(id);
				if (e != null) e.discard();
			}
		}
		if (slot < 0) {
			cleanups.put(sessionId, new ArrayDeque<>());
			return;
		}
		cleanups.put(sessionId, new ArrayDeque<>(shape(slot, MAX_TOP_RADIUS)));
	}

	private void finishCleanup(UUID sessionId) {
		Integer slot = cleanupSlots.remove(sessionId);
		if (slot != null) cleaningSlots.remove(slot);
	}

	public boolean isCleanupComplete(UUID sessionId) {
		return cleanupStarted.contains(sessionId) && !cleanups.containsKey(sessionId);
	}

	// ---------------------------------------------------------------- tick

	public void tick() {
		int budget = BLOCKS_PER_TICK;
		// Startup sweep of deterministic arena shapes.
		while (budget > 0 && !startupSweep.isEmpty()) {
			long packed = startupSweep.pollFirst();
			budget--;
			clearIfArenaMaterial(packed);
		}
		// Cleanups first (free blocks for other slots).
		var cit = cleanups.entrySet().iterator();
		while (budget > 0 && cit.hasNext()) {
			var e = cit.next();
			Deque<Long> q = e.getValue();
			while (budget > 0 && !q.isEmpty()) {
				long packed = q.pollFirst();
				budget--;
				clearIfArenaMaterial(packed);
			}
			if (q.isEmpty()) {
				cit.remove();
				finishCleanup(e.getKey());
			}
		}
		// Zero-position cleanups (e.g. no slot) complete immediately.
		for (var it = cleanups.entrySet().iterator(); it.hasNext(); ) {
			var e = it.next();
			if (e.getValue().isEmpty()) {
				it.remove();
				finishCleanup(e.getKey());
			}
		}
		// Builds.
		var bit = builds.entrySet().iterator();
		while (budget > 0 && bit.hasNext()) {
			var e = bit.next();
			Deque<BuildOp> q = e.getValue();
			UUID sessionId = e.getKey();
			Integer slot = ownership.slotOf(sessionId);
			while (budget > 0 && !q.isEmpty()) {
				BuildOp op = q.pollFirst();
				budget--;
				placeBlock(sessionId, slot == null ? -1 : slot, op.packed(), op.state());
			}
		}
	}

	private void clearIfArenaMaterial(long packed) {
		int x = ArenaOwnership.unpackX(packed);
		int y = ArenaOwnership.unpackY(packed);
		int z = ArenaOwnership.unpackZ(packed);
		BlockPos pos = new BlockPos(x, y, z);
		BlockState existing = level.getBlockState(pos);
		if (!existing.isAir() && isArenaMaterial(existing)) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	public void clear() {
		builds.clear();
		cleanups.clear();
		cleanupStarted.clear();
		startupSweep.clear();
	}

	public MinecraftServer server() {
		return server;
	}

	public ServerLevel level() {
		return level;
	}

	public static void log(String msg) {
		SmartHordeMod.LOGGER.info("[Arcade] {}", msg);
	}
}

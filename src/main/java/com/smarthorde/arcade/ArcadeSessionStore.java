package com.smarthorde.arcade;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Durable, world-scoped session store. Writes a versioned JSON envelope to a temp file and
 * atomically replaces the live file so a crash during save leaves the previous complete snapshot.
 * All mutating methods are synchronous and not thread-safe; the server must call them on its tick
 * thread.
 */
public final class ArcadeSessionStore {
	private static final Logger LOGGER = Logger.getLogger("smarthorde.arcade.store");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE_NAME = "sessions.json";
	private static final int ENVELOPE_SCHEMA = 1;

	static final class Envelope {
		int schema = ENVELOPE_SCHEMA;
		Map<String, ArcadeSession> sessions = new LinkedHashMap<>();
	}

	private final Path directory;
	private final Path file;
	private final Map<String, ArcadeSession> sessions = new LinkedHashMap<>();

	public ArcadeSessionStore(Path directory) {
		if (directory == null) throw new IllegalArgumentException("directory");
		this.directory = directory;
		this.file = directory.resolve(FILE_NAME);
		load();
	}

	public Path file() {
		return file;
	}

	private void load() {
		if (!Files.exists(file)) return;
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			Envelope env = GSON.fromJson(reader, Envelope.class);
			if (env == null) {
				throw new IOException("Empty arcade session envelope");
			}
			if (env.schema != ENVELOPE_SCHEMA) {
				throw new IOException("Unsupported arcade session schema " + env.schema);
			}
			if (env.sessions != null) {
				for (Map.Entry<String, ArcadeSession> e : env.sessions.entrySet()) {
					ArcadeSession s = e.getValue();
					if (s == null || s.id == null || !s.id.equals(e.getKey()) || s.state == null) {
						throw new IOException("Malformed arcade session record: key=" + e.getKey());
					}
					s.schema = ArcadeSession.SCHEMA_VERSION;
					sessions.put(e.getKey(), s);
				}
			}
		} catch (Exception ex) {
			// Retain the malformed file for diagnosis instead of silently overwriting it.
			Path backup = directory.resolve(FILE_NAME + ".corrupt-" + Instant.now().toEpochMilli());
			try {
				Files.createDirectories(directory);
				Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException copyEx) {
				LOGGER.log(Level.WARNING, "Failed to back up corrupt arcade session store", copyEx);
			}
			LOGGER.log(Level.SEVERE, "Failed to load arcade session store; original kept at " + backup, ex);
			sessions.clear();
		}
	}

	private void save() {
		Envelope env = new Envelope();
		env.sessions.putAll(sessions);
		Path tmp = directory.resolve(FILE_NAME + ".tmp");
		try {
			Files.createDirectories(directory);
			try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
				GSON.toJson(env, writer);
			}
			try {
				Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			LOGGER.log(Level.SEVERE, "Failed to save arcade session store", e);
			try {
				Files.deleteIfExists(tmp);
			} catch (IOException ignored) {
			}
			throw new IllegalStateException("Failed to persist arcade session store", e);
		}
	}

	public synchronized ArcadeSession create(ArcadeSession session) {
		if (session == null) throw new IllegalArgumentException("session");
		if (sessions.containsKey(session.id)) {
			throw new IllegalArgumentException("Duplicate session id " + session.id);
		}
		ArcadeSession copy = session.copy();
		sessions.put(copy.id, copy);
		save();
		return copy.copy();
	}

	public synchronized Optional<ArcadeSession> get(String id) {
		ArcadeSession s = sessions.get(id);
		return s == null ? Optional.empty() : Optional.of(s.copy());
	}

	/** Applies a transition to a copy and persists it only if the transition succeeds. */
	public synchronized ArcadeSession update(String id, UnaryOperator<ArcadeSession> transition) {
		if (transition == null) throw new IllegalArgumentException("transition");
		ArcadeSession existing = sessions.get(id);
		if (existing == null) throw new IllegalArgumentException("Unknown session " + id);
		ArcadeSession draft = existing.copy();
		ArcadeSession updated = transition.apply(draft);
		ArcadeSession result = updated == null ? draft : updated;
		if (result.id == null || !result.id.equals(id)) {
			throw new IllegalArgumentException("Session id cannot change");
		}
		sessions.put(id, result.copy());
		save();
		return result.copy();
	}

	public synchronized List<ArcadeSession> all() {
		List<ArcadeSession> list = new ArrayList<>();
		for (ArcadeSession s : sessions.values()) list.add(s.copy());
		list.sort(Comparator.comparingLong((ArcadeSession s) -> s.createdAtMs).thenComparing(s -> s.id));
		return list;
	}

	public synchronized List<ArcadeSession> unfinished() {
		List<ArcadeSession> list = new ArrayList<>();
		for (ArcadeSession s : sessions.values()) {
			if (!s.isTerminal()) list.add(s.copy());
		}
		list.sort(Comparator.comparingLong((ArcadeSession s) -> s.createdAtMs).thenComparing(s -> s.id));
		return list;
	}

	public synchronized List<ArcadeSession> unfinishedForPlayer(String playerId) {
		List<ArcadeSession> list = new ArrayList<>();
		for (ArcadeSession s : sessions.values()) {
			if (!s.isTerminal() && s.playerId != null && s.playerId.equals(playerId)) list.add(s.copy());
		}
		list.sort(Comparator.comparingLong((ArcadeSession s) -> s.createdAtMs).thenComparing(s -> s.id));
		return list;
	}

	public synchronized boolean removeCompleted(String id) {
		ArcadeSession s = sessions.get(id);
		if (s == null) return false;
		if (!s.isTerminal()) {
			throw new IllegalStateException("Cannot remove unfinished session " + id + " in state " + s.state);
		}
		sessions.remove(id);
		save();
		return true;
	}

	/** Number of sessions currently allocated to an arena slot (terminal ones already cleaned). */
	public synchronized boolean isArenaSlotBusy(int slot) {
		for (ArcadeSession s : sessions.values()) {
			if (!s.isTerminal() && s.arenaSlot == slot) return true;
		}
		return false;
	}
}

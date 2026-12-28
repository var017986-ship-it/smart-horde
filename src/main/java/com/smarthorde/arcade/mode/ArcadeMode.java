package com.smarthorde.arcade.mode;

import com.smarthorde.arcade.ArcadeSession;

import java.util.Optional;

/**
 * Server-tick contract for one arcade game mode. Implementations own only transient match state;
 * durable session/escrow transitions stay in {@code ArcadeService} and arena blocks/entities are
 * always released through {@code ArcadeArenaManager}.
 */
public interface ArcadeMode {
	enum Id {
		TNT_RUN("tnt_run");

		public final String id;

		Id(String id) {
			this.id = id;
		}

		public static Id byId(String id) {
			if (id == null) return null;
			for (Id value : values()) {
				if (value.id.equalsIgnoreCase(id)) return value;
			}
			return null;
		}
	}

	Id id();

	void prepare(ArcadeSession session);

	void start(ArcadeSession session);

	void tick(ArcadeSession session);

	Optional<ArcadeSession.Result> result(ArcadeSession session);

	void cleanup(ArcadeSession session);
}

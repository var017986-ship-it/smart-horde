package com.smarthorde.system;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class CombatStateTracker {
	private record CharmEntry(UUID owner, long expireTick) {
	}

	private static final Map<UUID, Long> ANTI_TELEPORT = new ConcurrentHashMap<>();
	private static final Map<UUID, CharmEntry> CHARMED_MOBS = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> PARRY_START = new ConcurrentHashMap<>();

	private CombatStateTracker() {
	}

	public static void lockTeleport(UUID entityId, long currentTick, int durationTicks) {
		ANTI_TELEPORT.put(entityId, currentTick + durationTicks);
	}

	public static boolean isTeleportLocked(UUID entityId, long currentTick) {
		Long until = ANTI_TELEPORT.get(entityId);
		if (until == null) return false;
		if (currentTick >= until) {
			ANTI_TELEPORT.remove(entityId);
			return false;
		}
		return true;
	}

	public static void charmMob(UUID mobId, UUID ownerId, long currentTick, int durationTicks) {
		CHARMED_MOBS.put(mobId, new CharmEntry(ownerId, currentTick + durationTicks));
	}

	public static UUID getCharmOwner(UUID mobId, long currentTick) {
		CharmEntry entry = CHARMED_MOBS.get(mobId);
		if (entry == null) return null;
		if (currentTick >= entry.expireTick()) {
			CHARMED_MOBS.remove(mobId);
			return null;
		}
		return entry.owner();
	}

	public static void recordParryRaise(UUID playerId, long currentTick) {
		PARRY_START.put(playerId, currentTick);
	}

	public static boolean isPerfectParry(UUID playerId, long currentTick) {
		Long start = PARRY_START.get(playerId);
		return start != null && (currentTick - start) <= 8L; // ~0.4s crisp parry window
	}

	public static void tick(ServerLevel level) {
		if (level.getGameTime() % 10 != 0) return;
		long now = level.getGameTime();
		ANTI_TELEPORT.entrySet().removeIf(e -> now >= e.getValue());

		Iterator<Map.Entry<UUID, CharmEntry>> it = CHARMED_MOBS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, CharmEntry> e = it.next();
			if (now >= e.getValue().expireTick()) {
				it.remove();
				continue;
			}
			Entity ent = level.getEntity(e.getKey());
			if (ent instanceof Mob mob && mob.isAlive()) {
				// Find a nearby hostile mob for the charmed ally to attack!
				Mob enemy = level.getEntitiesOfClass(
						Mob.class,
						mob.getBoundingBox().inflate(14.0),
						other -> other != mob && other instanceof Enemy && !AllyHelper.isPeacefulVillageDefender(other) && other.isAlive() && getCharmOwner(other.getUUID(), now) == null
				).stream().findFirst().orElse(null);
				if (enemy != null) {
					mob.setTarget(enemy);
				}
			}
		}
	}
}

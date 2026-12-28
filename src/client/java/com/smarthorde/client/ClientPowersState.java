package com.smarthorde.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ClientPowersState {
	private static final Map<Integer, Integer> SYMBIOTE = new ConcurrentHashMap<>();
	private static final Map<Integer, Integer> SPIDER = new ConcurrentHashMap<>();
	private static final Map<Integer, Boolean> BERSERK = new ConcurrentHashMap<>();
	private static final Map<Integer, Boolean> SUIT_ACTIVE = new ConcurrentHashMap<>();
	private static final Map<Integer, Integer> HOST_VARIANTS = new ConcurrentHashMap<>();

	private ClientPowersState() {}

	public static void update(int entityId, int symbioteVariant, int spiderPower, boolean berserk, boolean suitActive) {
		if (symbioteVariant < 0) SYMBIOTE.remove(entityId);
		else SYMBIOTE.put(entityId, symbioteVariant);
		if (spiderPower <= 0) SPIDER.remove(entityId);
		else SPIDER.put(entityId, spiderPower);
		BERSERK.put(entityId, berserk);
		SUIT_ACTIVE.put(entityId, suitActive);
	}

	public static void updateHost(int entityId, int variant) {
		if (variant < 0) HOST_VARIANTS.remove(entityId);
		else HOST_VARIANTS.put(entityId, variant);
	}

	public static int getSymbiote(int entityId) { return SYMBIOTE.getOrDefault(entityId, -1); }
	public static int getSpider(int entityId) { return SPIDER.getOrDefault(entityId, 0); }
	public static boolean isBerserk(int entityId) { return BERSERK.getOrDefault(entityId, false); }
	public static boolean isSuitActive(int entityId) { return SUIT_ACTIVE.getOrDefault(entityId, false); }
	public static int getHostVariant(int entityId) { return HOST_VARIANTS.getOrDefault(entityId, -1); }

	public static void clear() {
		SYMBIOTE.clear();
		SPIDER.clear();
		BERSERK.clear();
		SUIT_ACTIVE.clear();
		HOST_VARIANTS.clear();
	}
}
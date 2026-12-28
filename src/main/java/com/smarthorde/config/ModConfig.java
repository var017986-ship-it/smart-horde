package com.smarthorde.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.smarthorde.SmartHordeMod;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ModConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("smarthorde.json");

	public static ModConfig INSTANCE = new ModConfig();

	// Creeper stealth rework
	public int stealthCreeperFuseTicks = 18; // ~0.9s vs vanilla 1.5s
	public float stealthCreeperSoundVolume = 0.14f;
	public double stealthCreeperStalkSpeed = 1.18;
	public double johnCenaSpawnChance = 0.12; // chance to replace a natural creeper spawn
	public float johnCenaExplosionPower = 8.0f; // ~2.67x vanilla 3.0
	public double johnCenaRevealDistance = 3.8;
	public boolean protectChests = false; // vanilla explosion resistance holds obsidian/bedrock naturally

	// Skeleton rework & weapons
	public double skeletonArrowInaccuracy = 1.2; // tighter than vanilla 14 - difficulty*4
	public double skeletonArrowSpeed = 1.85;
	public boolean skeletonLeadPrediction = true;
	public double skeletonBowWeight = 0.45;
	public double skeletonCrossbowWeight = 0.25;
	public double skeletonTridentWeight = 0.15;
	public double skeletonMeleeWeight = 0.15;
	public double carrierSkeletonSpawnChance = 0.18;

	// Cave Miner Zombie
	public int minerZombieMaxY = 50;
	public double minerZombieSpawnChance = 0.35;
	public int minerZombieBreakIntervalTicks = 28;
	public float minerZombieMaxHardness = 45.0f; // breaks stone, deepslate, planks, cobble, doors; cannot break obsidian (50) or bedrock

	// Zombie Livestock & Cavalry
	public double livestockInfectionChance = 0.50;
	public double livestockHuntRange = 20.0;
	public boolean zombieAnimalsBurnInDay = false;
	public double cavalrySpeedMultiplier = 1.22;

	// Hearing through walls
	public double noiseWalkRadius = 16.0;
	public double noiseSprintRadius = 22.0;
	public double noiseJumpRadius = 18.0;
	public double noiseBlockRadius = 24.0;
	public double noiseInteractRadius = 20.0;
	public double noiseAttackRadius = 24.0;
	public int noiseMemoryTicks = 220; // 11 seconds

	// Siege & Raids
	public boolean enableDynamicSieges = true;
	public boolean enableNightSieges = true;
	public int dynamicSiegeMinMobs = 3;
	public int dynamicSiegeCooldownTicks = 2400; // 2 minutes
	public int nightSiegeIntervalDays = 4;
	public int nightSiegeBaseMobs = 10;

	// Post-Ender-Dragon Boss: The Last Ancient Builder
	public double ancientBuilderEncounterChance = 0.35; // chance per night siege after Ender Dragon dies
	public boolean ancientBuilderUnlocked = false;      // set to true automatically when Ender Dragon dies

	// Zombie shields
	public double zombieShieldChance = 0.35;

	// Rare half-infected villager (8% drop for 15-DMG Infection Scythe)
	public double halfInfectedVillagerSpawnChance = 0.05;

	// 1% Super Saiyan Gigachad Zombie second life awakening!
	public double zombieGigachadSecondLifeChance = 0.01;

	// Natural Abyssal Kraken Dungeons in deep oceans
	public boolean enableKrakenDungeons = true;
	public int krakenDungeonGridSize = 512;
	public double krakenDungeonChance = 0.38;

	// Natural Fortified Buff Villager Citadels ("Деревня-Качалка")
	public boolean enableBuffVillages = true;
	public int buffVillageGridSize = 640;
	public double buffVillageChance = 0.25;

	// Buff Bodybuilder Villager (50% when player kills a Villager, 70% when a hostile mob kills one)
	public double villagerBuffChance = 0.50;
	public double villagerBuffByMobChance = 0.70;
	// Spartan Villager (10% chance to spawn on any Villager death, 100 HP PvP master with shield, spear & mace)
	public double spartanVillagerChance = 0.10;

	// Backrooms Stalker (deep caves Y < 0) & subtle wooden-wall "hello" haunting
	public boolean enableBackroomsStalker = true;
	public boolean enableHouseHaunting = true;

	// Doppelganger fake player & rare night Black Merchant
	public boolean enableDoppelganger = true;
	public boolean enableBlackMerchant = true;

	// Bomber Zombie & Spider distress call
	public double bomberZombieSpawnChance = 0.08;
	public double spiderDeathCallChance = 0.60;
	public boolean enableStickySpiderWall = true;

	// Symbiotes, Rare Spiders, Mimic, Gigachad & Feature Toggles (v2.3.0)
	public double redSpiderChance = 0.01;
	public double organicSpiderChance = 0.001;
	public double mimicSpawnChance = 0.022;
	public double gigachadNaturalChance = 0.05;
	public boolean enableDisasters = true;
	public boolean enableSymbioteBosses = true;
	public boolean enableVehicles = true;

	// Mega update events
	public double obsidianGolemChance = 0.30;
	public double cowStampedeChance = 0.25;
	public boolean enableBedNightmare = true;
	public boolean enableCaveEchoes = true;

	// Arcade (first slice: solo TNT Run with item wagers)
	public boolean enableArcade = true;
	/** Plain-item allowlist: namespaced item id -> integer price used for wager/prize ratio checks. */
	public Map<String, Integer> arcadeItemPrices = defaultArcadeItemPrices();
	/** Maximum count of one allowlisted item accepted in a single wager or prize offer. */
	public int arcadeMaxOfferCount = 32;
	/** Unconfirmed PREPARED sessions are cancelled automatically after this many seconds. */
	public int arcadePrepareTimeoutSeconds = 120;
	/** Waiting-pad pause (after arena build, before round starts) in seconds. */
	public int arcadeWaitingSeconds = 4;

	public static Map<String, Integer> defaultArcadeItemPrices() {
		Map<String, Integer> m = new LinkedHashMap<>();
		m.put("minecraft:cooked_beef", 1);
		m.put("minecraft:iron_ingot", 3);
		m.put("minecraft:gold_ingot", 5);
		m.put("minecraft:emerald", 8);
		m.put("minecraft:diamond", 20);
		m.put("minecraft:netherite_ingot", 50);
		return m;
	}

	public static void load() {
		try {
			if (Files.exists(CONFIG_PATH)) {
				String json = Files.readString(CONFIG_PATH);
				ModConfig loaded = GSON.fromJson(json, ModConfig.class);
				if (loaded != null) {
					INSTANCE = loaded;
				}
			}
			save();
		} catch (IOException e) {
			SmartHordeMod.LOGGER.error("Failed to load Smart Horde config, using defaults.", e);
		}
	}

	public static void save() {
		try {
			Files.createDirectories(CONFIG_PATH.getParent());
			Files.writeString(CONFIG_PATH, GSON.toJson(INSTANCE));
		} catch (IOException e) {
			SmartHordeMod.LOGGER.error("Failed to save Smart Horde config.", e);
		}
	}
}

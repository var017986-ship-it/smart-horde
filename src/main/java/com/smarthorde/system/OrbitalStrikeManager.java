package com.smarthorde.system;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.OrbitalBeamEntity;
import com.smarthorde.registry.ModEntities;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Tracks launched Moon Orbital Satellites per world & coordinates Orbital Laser Strikes!
 */
public final class OrbitalStrikeManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String STATE_FILE = "smarthorde_orbital.json";
	private static final long STRIKE_COOLDOWN_TICKS = 12000L; // 10 min cooldown (5x stronger beam!)

	private static class OrbitalState {
		int satellitesInOrbit = 0;
	}

	private static final Map<String, OrbitalState> WORLD_STATES = new HashMap<>();
	private static final Map<UUID, Long> PLAYER_COOLDOWNS = new HashMap<>();

	private OrbitalStrikeManager() {
	}

	public static void clear() {
		WORLD_STATES.clear();
		PLAYER_COOLDOWNS.clear();
	}

	private static Path getStatePath(ServerLevel level) {
		return level.getServer().getWorldPath(LevelResource.DATA).resolve(STATE_FILE);
	}

	private static OrbitalState getState(ServerLevel level) {
		String key = level.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().toString();
		return WORLD_STATES.computeIfAbsent(key, k -> load(level));
	}

	private static OrbitalState load(ServerLevel level) {
		Path path = getStatePath(level);
		if (Files.exists(path)) {
			try {
				OrbitalState st = GSON.fromJson(Files.readString(path), OrbitalState.class);
				if (st != null) return st;
			} catch (Exception e) {
				SmartHordeMod.LOGGER.warn("Failed to load orbital state.", e);
			}
		}
		return new OrbitalState();
	}

	private static void save(ServerLevel level, OrbitalState state) {
		try {
			Files.createDirectories(getStatePath(level).getParent());
			Files.writeString(getStatePath(level), GSON.toJson(state));
		} catch (IOException e) {
			SmartHordeMod.LOGGER.warn("Failed to save orbital state.", e);
		}
	}

	public static int getSatelliteCount(ServerLevel level) {
		return getState(level).satellitesInOrbit;
	}

	public static boolean hasActiveSatellite(ServerLevel level) {
		return getSatelliteCount(level) > 0;
	}

	public static void registerSatelliteInOrbit(ServerLevel level, ServerPlayer launcher) {
		OrbitalState st = getState(level);
		st.satellitesInOrbit++;
		save(level, st);
		Component msg = Component.literal("§b§l[ЛУННАЯ ОРБИТА] §aСпутник №" + st.satellitesInOrbit
				+ " вышел на орбиту Луны! §fОрбитальная пушка §bАКТИВНА§f!");
		for (ServerPlayer sp : level.getServer().getPlayerList().getPlayers()) {
			sp.sendSystemMessage(msg);
			sp.level().playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.4f, 1.25f);
		}
	}

	public static long getRemainingCooldownTicks(ServerLevel level, ServerPlayer player) {
		if (player.isCreative()) return 0L;
		long now = level.getGameTime();
		long readyAt = PLAYER_COOLDOWNS.getOrDefault(player.getUUID(), 0L);
		return Math.max(0L, readyAt - now);
	}

	public static boolean requestStrike(ServerLevel level, ServerPlayer player, Vec3 targetPos) {
		if (!hasActiveSatellite(level)) {
			player.sendSystemMessage(Component.literal("§c§l[ОРБИТА] §eНа орбите Луны нет спутника! Сначала скрафти и запусти §bОрбитальный Спутник§e под открытым небом."));
			level.playSound(null, player.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1.0f, 0.8f);
			return false;
		}
		long now = level.getGameTime();
		long leftTicks = getRemainingCooldownTicks(level, player);
		if (leftTicks > 0L) {
			long leftSec = Math.max(1L, (leftTicks + 19L) / 20L);
			String mmss = String.format("%02d:%02d", leftSec / 60L, leftSec % 60L);
			player.sendOverlayMessage(Component.literal("§b[Орбитальная пушка] §eПерезарядка конденсатора: §f" + mmss));
			level.playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.9f, 0.6f);
			return false;
		}

		OrbitalBeamEntity beam = ModEntities.ORBITAL_BEAM.create(level, EntitySpawnReason.EVENT);
		if (beam == null) return false;
		beam.setPos(targetPos.x, targetPos.y, targetPos.z);
		beam.setOwner(player);
		level.addFreshEntity(beam);

		if (!player.isCreative()) {
			PLAYER_COOLDOWNS.put(player.getUUID(), now + STRIKE_COOLDOWN_TICKS);
		}
		level.playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.5f, 1.35f);

		Component warn = Component.literal("§b§l[ОРБИТАЛЬНЫЙ УДАР ×5!] §cСверхмощный луч нацелен! §eОтойдите на 45 бл. — удар через 3 секунды!");
		for (ServerPlayer sp : level.players()) {
			if (sp.position().distanceToSqr(targetPos) < 240.0 * 240.0) {
				sp.sendSystemMessage(warn);
			}
		}
		return true;
	}
}

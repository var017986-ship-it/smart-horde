package com.smarthorde.system;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.TurretDroneEntity;
import com.smarthorde.network.DroneSyncPayload;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Dedicated Persistent Drone Slot (Слот Дрона):
 * - Once you deploy a Bullet Turret Drone, it is PERMANENTLY bound to your personal slot!
 * - Survives drone destruction (auto-rebuilds & redeploys in 10 seconds with full 40 HP!).
 * - Survives player death & server restarts (persisted in data/smarthorde_drones.json)!
 */
public final class DroneSlotManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String STATE_FILE = "smarthorde_drones.json";
	private static final long RESPAWN_TICKS = 200L; // 10 seconds

	private static class SlotEntry {
		boolean owned = false;
		int mode = TurretDroneEntity.MODE_GUARD;
		long respawnReadyAt = 0L;
	}

	private static final Map<String, Map<String, SlotEntry>> WORLD_SLOTS = new HashMap<>();

	private DroneSlotManager() {
	}

	public static void clear() {
		WORLD_SLOTS.clear();
	}

	private static Map<String, SlotEntry> getSlots(ServerLevel level) {
		String key = level.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().toString();
		return WORLD_SLOTS.computeIfAbsent(key, k -> load(level));
	}

	private static Path getStatePath(ServerLevel level) {
		return level.getServer().getWorldPath(LevelResource.DATA).resolve(STATE_FILE);
	}

	private static Map<String, SlotEntry> load(ServerLevel level) {
		Path path = getStatePath(level);
		if (Files.exists(path)) {
			try {
				Type t = new TypeToken<Map<String, SlotEntry>>() {}.getType();
				Map<String, SlotEntry> m = GSON.fromJson(Files.readString(path), t);
				if (m != null) return m;
			} catch (Exception e) {
				SmartHordeMod.LOGGER.warn("Failed to load drone slots.", e);
			}
		}
		return new HashMap<>();
	}

	private static void save(ServerLevel level, Map<String, SlotEntry> map) {
		try {
			Files.createDirectories(getStatePath(level).getParent());
			Files.writeString(getStatePath(level), GSON.toJson(map));
		} catch (IOException e) {
			SmartHordeMod.LOGGER.warn("Failed to save drone slots.", e);
		}
	}

	public static void bindAndDeploy(ServerLevel level, ServerPlayer player) {
		Map<String, SlotEntry> slots = getSlots(level);
		SlotEntry entry = slots.computeIfAbsent(player.getUUID().toString(), k -> new SlotEntry());
		entry.owned = true;
		entry.respawnReadyAt = 0L;
		save(level, slots);

		// Remove any duplicate drone already owned by this player so slot holds exactly 1 clean drone!
		for (TurretDroneEntity d : level.getEntities(ModEntities.TURRET_DRONE, e -> e.isAlive() && player.getUUID().equals(e.getOwnerId()))) {
			d.discard();
		}
		spawnDrone(level, player, entry.mode);
		syncTo(level, player);
	}

	public static void syncTo(ServerLevel level, ServerPlayer player) {
		SlotEntry entry = getSlots(level).get(player.getUUID().toString());
		boolean owned = entry != null && entry.owned;
		int secs = 0;
		if (owned && entry.respawnReadyAt > level.getGameTime()) {
			secs = (int) Math.max(1L, (entry.respawnReadyAt - level.getGameTime()) / 20L);
		}
		ServerPlayNetworking.send(player, new DroneSyncPayload(owned, secs));
	}

	public static void handleSlotClick(ServerLevel level, ServerPlayer player) {
		Map<String, SlotEntry> slots = getSlots(level);
		SlotEntry entry = slots.get(player.getUUID().toString());
		boolean owned = entry != null && entry.owned;
		ItemStack carried = player.containerMenu.getCarried();

		if (!owned) {
			// Equip from cursor first, or pull 1 drone from inventory!
			if (carried.is(ModItems.TURRET_DRONE_ITEM)) {
				if (!player.isCreative()) carried.shrink(1);
				bindAndDeploy(level, player);
				player.sendOverlayMessage(Component.literal("§b[Слот Дрона] §aЭкипирован! §7При гибели сам вернётся за 10с."));
				return;
			}
			for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
				ItemStack st = player.getInventory().getItem(i);
				if (st.is(ModItems.TURRET_DRONE_ITEM)) {
					if (!player.isCreative()) st.shrink(1);
					bindAndDeploy(level, player);
					player.sendOverlayMessage(Component.literal("§b[Слот Дрона] §aЭкипирован! §7При гибели сам вернётся за 10с."));
					return;
				}
			}
			player.sendOverlayMessage(Component.literal("§7Возьми Дрон-Турель, чтобы положить его в слот!"));
			syncTo(level, player);
		} else {
			// Unequip drone safely back to player's inventory/cursor!
			entry.owned = false;
			entry.respawnReadyAt = 0L;
			save(level, slots);
			for (ServerLevel sl : level.getServer().getAllLevels()) {
				for (TurretDroneEntity d : sl.getEntities(ModEntities.TURRET_DRONE, e -> e.isAlive() && player.getUUID().equals(e.getOwnerId()))) {
					d.discard();
				}
			}
			ItemStack ret = new ItemStack(ModItems.TURRET_DRONE_ITEM);
			if (carried.isEmpty()) {
				player.containerMenu.setCarried(ret);
			} else if (!player.getInventory().add(ret)) {
				player.spawnAtLocation(level, ret);
			}
			level.playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 1.0f, 0.9f);
			syncTo(level, player);
		}
	}

	public static void updateMode(ServerLevel level, UUID ownerId, int mode) {
		Map<String, SlotEntry> slots = getSlots(level);
		SlotEntry entry = slots.get(ownerId.toString());
		if (entry != null) {
			entry.mode = mode;
			save(level, slots);
		}
	}

	public static void onDroneDestroyed(ServerLevel level, UUID ownerId) {
		if (ownerId == null) return;
		Map<String, SlotEntry> slots = getSlots(level);
		SlotEntry entry = slots.get(ownerId.toString());
		if (entry == null || !entry.owned) return;
		entry.respawnReadyAt = level.getGameTime() + RESPAWN_TICKS;
		save(level, slots);
		ServerPlayer owner = level.getServer().getPlayerList().getPlayer(ownerId);
		if (owner != null) {
			owner.sendOverlayMessage(Component.literal("§b[Слот Дрона] §eДрон сбит! Авто-сборка через §f10 сек."));
			level.playSound(null, owner.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.9f, 1.3f);
		}
	}

	public static void tick(ServerLevel level) {
		if (level.getGameTime() % 20 != 0) {
			return;
		}
		Map<String, SlotEntry> slots = getSlots(level);
		long now = level.getGameTime();
		for (ServerPlayer player : level.players()) {
			if (!player.isAlive()) continue;
			SlotEntry entry = slots.get(player.getUUID().toString());
			if (entry == null || !entry.owned) continue;

			// Check if player already has a live drone anywhere in this world
			boolean hasLive = false;
			for (ServerLevel sl : level.getServer().getAllLevels()) {
				if (!sl.getEntities(ModEntities.TURRET_DRONE, e -> e.isAlive() && player.getUUID().equals(e.getOwnerId())).isEmpty()) {
					hasLive = true;
					break;
				}
			}
			if (hasLive) continue;

			if (now < entry.respawnReadyAt) {
				long left = Math.max(1L, (entry.respawnReadyAt - now) / 20L);
				player.sendOverlayMessage(Component.literal("§b[Слот Дрона] §7Восстановление: §f" + left + " сек."));
				syncTo(level, player);
				continue;
			}

			// Rebuild & redeploy right at owner's shoulder!
			entry.respawnReadyAt = 0L;
			save(level, slots);
			spawnDrone(level, player, entry.mode);
			syncTo(level, player);
			player.sendOverlayMessage(Component.literal("§b[Слот Дрона] §aДрон восстановлен и вернулся в строй!"));
		}
	}

	private static void spawnDrone(ServerLevel level, ServerPlayer player, int mode) {
		TurretDroneEntity drone = ModEntities.TURRET_DRONE.create(level, EntitySpawnReason.EVENT);
		if (drone != null) {
			Vec3 right = Vec3.directionFromRotation(0.0f, player.getYRot() + 90.0f);
			Vec3 spawn = player.position().add(right.scale(1.5)).add(0.0, 2.1, 0.0);
			drone.setPos(spawn.x, spawn.y, spawn.z);
			drone.setOwner(player);
			drone.setMode(mode);
			level.addFreshEntity(drone);
			level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.1f, 1.55f);
			level.sendParticles(ParticleTypes.END_ROD, spawn.x, spawn.y, spawn.z, 12, 0.3, 0.3, 0.3, 0.05);
		}
	}
}

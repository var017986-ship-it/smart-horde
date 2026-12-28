package com.smarthorde.arcade;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.system.DroneSlotManager;
import com.smarthorde.system.GameModeManager;
import com.smarthorde.system.SymbiotePlayerManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Concrete {@link ProfileEscrow} for the Minecraft server. HUB-origin sessions edit only the saved
 * Fun/Full profile NBT (never the live Hub player inventory); LIVE-origin sessions snapshot and
 * restore the full live player state. Snapshots and payout receipts are stored under
 * {@code <world>/data/smarthorde_arcade/} and written atomically so crash recovery stays idempotent.
 */
public final class ServerEscrowAdapter implements ProfileEscrow {
	private static final int SNAPSHOT_VERSION = 1;
	private static final String DIR = "smarthorde_arcade";
	/** Main inventory + hotbar only; armor/offhand slots are never wager or payout storage. */
	private static final int MAX_STORAGE_SLOT = Inventory.INVENTORY_SIZE - 1;

	private final MinecraftServer server;
	private final WagerRules rules;

	public ServerEscrowAdapter(MinecraftServer server, WagerRules rules) {
		this.server = server;
		this.rules = rules;
	}

	public MinecraftServer server() {
		return server;
	}

	// ---------------------------------------------------------------- files

	private Path dir() {
		return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.DATA).resolve(DIR);
	}

	private Path snapshotDir() {
		return dir().resolve("snapshots");
	}

	private Path snapshotPath(String sessionId) {
		return snapshotDir().resolve(sessionId + ".nbt");
	}

	private Path receiptPath(String sessionId) {
		return snapshotDir().resolve(sessionId + ".paid");
	}

	private RegistryOps<Tag> ops() {
		return RegistryOps.create(NbtOps.INSTANCE, server.registryAccess());
	}

	private static void writeAtomic(Path target, CompoundTag tag) throws IOException {
		Files.createDirectories(target.getParent());
		Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
		NbtIo.writeCompressed(tag, tmp);
		try {
			Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	private static void writeTextAtomic(Path target, String text) throws IOException {
		Files.createDirectories(target.getParent());
		Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
		Files.writeString(tmp, text, StandardCharsets.UTF_8);
		try {
			Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	private static CompoundTag readNbt(Path p) throws IOException {
		return NbtIo.readCompressed(p, NbtAccounter.unlimitedHeap());
	}

	// ---------------------------------------------------------------- player lookup

	public boolean isDisconnecting(UUID uuid) {
		return ArcadeManager.isDisconnecting(uuid);
	}

	private ServerPlayer onlinePlayer(ArcadeSession session) {
		UUID uuid;
		try {
			uuid = UUID.fromString(session.playerId());
		} catch (Exception e) {
			return null;
		}
		if (isDisconnecting(uuid)) return null;
		ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
		if (sp == null || sp.hasDisconnected() || sp.isRemoved() || !sp.isAlive()) return null;
		return sp;
	}

	@Override
	public boolean isPlayerOnline(String playerId) {
		try {
			UUID uuid = UUID.fromString(playerId);
			if (isDisconnecting(uuid)) return false;
			ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
			return sp != null && !sp.hasDisconnected() && !sp.isRemoved() && sp.isAlive();
		} catch (Exception e) {
			return false;
		}
	}

	private static GameModeManager.Mode sourceModeEnum(String sourceMode) {
		return "full".equalsIgnoreCase(sourceMode) ? GameModeManager.Mode.FULL : GameModeManager.Mode.FUN;
	}

	private static UUID uuidOf(ArcadeSession session) {
		return UUID.fromString(session.playerId());
	}

	// ---------------------------------------------------------------- stack helpers

	private static String itemId(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return "";
		Identifier key = BuiltInRegistries.ITEM.getKey(stack.getItem());
		return key == null ? "" : key.toString();
	}

	private static boolean isPlain(ItemStack stack) {
		return stack != null && !stack.isEmpty() && stack.getComponentsPatch().isEmpty();
	}

	private static Item itemById(String id) {
		try {
			Identifier key = Identifier.tryParse(id);
			if (key == null) return null;
			Item item = BuiltInRegistries.ITEM.getValue(key);
			return item == null ? null : item;
		} catch (Exception e) {
			return null;
		}
	}

	// ---------------------------------------------------------------- inventory (de)serialization

	private ListTag encodeInventory(Inventory inv, RegistryOps<Tag> ops) {
		ListTag list = new ListTag();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			if (st.isEmpty()) continue;
			var enc = ItemStack.OPTIONAL_CODEC.encodeStart(ops, st);
			if (enc.result().isPresent()) {
				CompoundTag entry = new CompoundTag();
				entry.putByte("Slot", (byte) i);
				entry.put("Item", enc.result().get());
				list.add(entry);
			}
		}
		return list;
	}

	private ListTag encodeContainer(PlayerEnderChestContainer ec, RegistryOps<Tag> ops) {
		ListTag list = new ListTag();
		for (int i = 0; i < ec.getContainerSize(); i++) {
			ItemStack st = ec.getItem(i);
			if (st.isEmpty()) continue;
			var enc = ItemStack.OPTIONAL_CODEC.encodeStart(ops, st);
			if (enc.result().isPresent()) {
				CompoundTag entry = new CompoundTag();
				entry.putByte("Slot", (byte) i);
				entry.put("Item", enc.result().get());
				list.add(entry);
			}
		}
		return list;
	}

	private static TreeMap<Integer, ItemStack> decodeSlots(ListTag list, RegistryOps<Tag> ops) {
		TreeMap<Integer, ItemStack> slots = new TreeMap<>();
		if (list == null) return slots;
		for (int i = 0; i < list.size(); i++) {
			CompoundTag entry = list.getCompoundOrEmpty(i);
			int slot = entry.getByteOr("Slot", (byte) -1) & 0xFF;
			if (slot < 0 || slot > 200 || !entry.contains("Item")) continue;
			var dec = ItemStack.OPTIONAL_CODEC.parse(ops, entry.get("Item"));
			dec.result().ifPresent(st -> {
				if (!st.isEmpty()) slots.put(slot, st);
			});
		}
		return slots;
	}

	private static ListTag encodeSlots(TreeMap<Integer, ItemStack> slots, RegistryOps<Tag> ops) {
		ListTag list = new ListTag();
		for (Map.Entry<Integer, ItemStack> e : slots.entrySet()) {
			ItemStack st = e.getValue();
			if (st == null || st.isEmpty()) continue;
			var enc = ItemStack.OPTIONAL_CODEC.encodeStart(ops, st);
			if (enc.result().isPresent()) {
				CompoundTag entry = new CompoundTag();
				entry.putByte("Slot", (byte) (int) e.getKey());
				entry.put("Item", enc.result().get());
				list.add(entry);
			}
		}
		return list;
	}

	/** Total plain count of {@code itemId} in slots 0..maxSlot (inclusive) of a decoded slot map. */
	private static int plainCount(TreeMap<Integer, ItemStack> slots, String itemId, int maxSlot) {
		int total = 0;
		for (Map.Entry<Integer, ItemStack> e : slots.entrySet()) {
			if (e.getKey() > maxSlot) continue;
			ItemStack st = e.getValue();
			if (isPlain(st) && itemId.equals(itemId(st))) {
				total += st.getCount();
			}
		}
		return total;
	}

	private static boolean hasCustom(TreeMap<Integer, ItemStack> slots, String itemId, int maxSlot) {
		for (Map.Entry<Integer, ItemStack> e : slots.entrySet()) {
			if (e.getKey() > maxSlot) continue;
			ItemStack st = e.getValue();
			if (st != null && !st.isEmpty() && itemId.equals(itemId(st)) && !isPlain(st)) return true;
		}
		return false;
	}

	/** Removes exactly {@code count} plain items across slots; returns false without mutating if short. */
	private static boolean removePlain(TreeMap<Integer, ItemStack> slots, String itemId, int count, int maxSlot) {
		if (count <= 0) return false;
		if (plainCount(slots, itemId, maxSlot) < count) return false;
		int left = count;
		for (var it = slots.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<Integer, ItemStack> e = it.next();
			if (e.getKey() > maxSlot || left <= 0) continue;
			ItemStack st = e.getValue();
			if (!isPlain(st) || !itemId.equals(itemId(st))) continue;
			int take = Math.min(left, st.getCount());
			int remaining = st.getCount() - take;
			left -= take;
			if (remaining <= 0) {
				it.remove();
			} else {
				st.setCount(remaining);
			}
		}
		return left == 0;
	}

	/**
	 * Merges {@code count} of a plain item into main storage slots 0..{@link Inventory#INVENTORY_SIZE}-1.
	 * Returns false without mutating when capacity is insufficient.
	 */
	private static boolean addPlainToMain(TreeMap<Integer, ItemStack> slots, Item item, int count, int maxStackSize) {
		if (count <= 0) return true;
		int capacity = 0;
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			ItemStack st = slots.get(slot);
			if (st == null || st.isEmpty()) {
				capacity += maxStackSize;
			} else if (isPlain(st) && st.getItem() == item) {
				capacity += Math.max(0, maxStackSize - st.getCount());
			}
		}
		if (capacity < count) return false;
		int left = count;
		// 1) top up existing matching plain stacks
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE && left > 0; slot++) {
			ItemStack st = slots.get(slot);
			if (st != null && !st.isEmpty() && isPlain(st) && st.getItem() == item && st.getCount() < maxStackSize) {
				int add = Math.min(left, maxStackSize - st.getCount());
				st.grow(add);
				left -= add;
			}
		}
		// 2) fill empty main slots
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE && left > 0; slot++) {
			ItemStack st = slots.get(slot);
			if (st == null || st.isEmpty()) {
				int add = Math.min(left, maxStackSize);
				slots.put(slot, new ItemStack(item, add));
				left -= add;
			}
		}
		return left == 0;
	}

	// ---------------------------------------------------------------- source inspection (menu)

	private TreeMap<Integer, ItemStack> readSourceSlots(ArcadeSession.Origin origin, String sourceMode, UUID uuid) {
		TreeMap<Integer, ItemStack> slots = new TreeMap<>();
		if (origin == ArcadeSession.Origin.HUB) {
			Path p = GameModeManager.profileNbtPath(server, uuid, sourceModeEnum(sourceMode));
			if (!Files.exists(p)) return slots;
			try {
				CompoundTag root = readNbt(p);
				return decodeSlots(root.getListOrEmpty("inv"), ops());
			} catch (Exception e) {
				SmartHordeMod.LOGGER.warn("Failed to read saved profile for arcade availability", e);
				return slots;
			}
		}
		ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
		if (sp == null) return slots;
		Inventory inv = sp.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			if (!st.isEmpty()) slots.put(i, st);
		}
		return slots;
	}

	/** Total plain count of an allowlisted item in the wager source (saved NBT for HUB, live for LIVE). */
	public int availablePlain(ArcadeSession.Origin origin, String sourceMode, UUID uuid, String itemId) {
		TreeMap<Integer, ItemStack> slots = readSourceSlots(origin, sourceMode, uuid);
		return plainCount(slots, itemId, MAX_STORAGE_SLOT);
	}

	/** True when the wager source holds a stack of this item carrying non-default components. */
	public boolean hasCustomOfType(ArcadeSession.Origin origin, String sourceMode, UUID uuid, String itemId) {
		TreeMap<Integer, ItemStack> slots = readSourceSlots(origin, sourceMode, uuid);
		return hasCustom(slots, itemId, MAX_STORAGE_SLOT);
	}

	// ---------------------------------------------------------------- capture

	@Override
	public boolean captureOriginal(ArcadeSession session) {
		try {
			UUID uuid = uuidOf(session);
			CompoundTag snap = new CompoundTag();
			snap.putInt("version", SNAPSHOT_VERSION);
			snap.putString("sessionId", session.id());
			snap.putString("playerId", session.playerId());
			snap.putString("origin", session.origin().name());
			snap.putString("sourceMode", session.sourceMode());
			RegistryOps<Tag> ops = ops();

			if (session.origin() == ArcadeSession.Origin.HUB) {
				GameModeManager.Mode mode = sourceModeEnum(session.sourceMode());
				Path profile = GameModeManager.profileNbtPath(server, uuid, mode);
				if (!Files.exists(profile)) {
					SmartHordeMod.LOGGER.warn("Arcade capture failed: saved profile missing for {} ({})", uuid, mode.id);
					return false;
				}
				CompoundTag hubProfile = readNbt(profile);
				snap.put("hubProfile", hubProfile);
				CompoundTag meta = GameModeManager.exportModeSnapshotMeta(server, uuid, mode);
				if (meta != null) snap.put("modeMeta", meta);
				writeAtomic(snapshotPath(session.id()), snap);
				return true;
			}

			// LIVE origin: snapshot the full live player profile without mutating the player.
			ServerPlayer sp = onlinePlayer(session);
			if (sp == null) return false;
			GameModeManager.Mode levelMode = GameModeManager.getMode(sp.level());
			if (levelMode != GameModeManager.Mode.FUN && levelMode != GameModeManager.Mode.FULL) {
				return false;
			}
			if (!levelMode.id.equals(session.sourceMode())) {
				return false;
			}
			CompoundTag meta = captureLiveMeta(sp);
			snap.put("modeMeta", meta);

			CompoundTag profile = new CompoundTag();
			profile.put("inv", encodeInventory(sp.getInventory(), ops));
			profile.put("ender", encodeContainer(sp.getEnderChestInventory(), ops));

			ListTag effects = new ListTag();
			for (MobEffectInstance inst : sp.getActiveEffects()) {
				var enc = MobEffectInstance.CODEC.encodeStart(ops, inst);
				if (enc.result().isPresent()) effects.add(enc.result().get());
			}
			profile.put("effects", effects);
			profile.putFloat("absorption", sp.getAbsorptionAmount());
			profile.putInt("selectedSlot", sp.getInventory().getSelectedSlot());
			profile.putInt("remainingFireTicks", sp.getRemainingFireTicks());
			try {
				if (sp.getRespawnConfig() != null) {
					var enc = ServerPlayer.RespawnConfig.CODEC.encodeStart(ops, sp.getRespawnConfig());
					if (enc.result().isPresent()) profile.put("respawn", enc.result().get());
				}
			} catch (Exception e) {
				SmartHordeMod.LOGGER.warn("Arcade capture: failed to encode respawn config for {}", uuid, e);
			}
			snap.put("profile", profile);
			writeAtomic(snapshotPath(session.id()), snap);
			return true;
		} catch (Exception e) {
			SmartHordeMod.LOGGER.error("Arcade capture failed for session {}", session.id(), e);
			return false;
		}
	}

	private static CompoundTag captureLiveMeta(ServerPlayer sp) {
		CompoundTag meta = new CompoundTag();
		meta.putBoolean("initialized", true);
		meta.putString("dim", sp.level().dimension().identifier().toString());
		meta.putDouble("x", sp.getX());
		meta.putDouble("y", sp.getY());
		meta.putDouble("z", sp.getZ());
		meta.putFloat("yaw", sp.getYRot());
		meta.putFloat("pitch", sp.getXRot());
		meta.putString("gameMode", sp.gameMode().getName());
		meta.putFloat("health", sp.getHealth());
		meta.putInt("food", sp.getFoodData().getFoodLevel());
		meta.putFloat("saturation", sp.getFoodData().getSaturationLevel());
		meta.putInt("xpLevel", sp.experienceLevel);
		meta.putInt("xpTotal", sp.totalExperience);
		meta.putFloat("xpProgress", sp.experienceProgress);
		return meta;
	}

	// ---------------------------------------------------------------- wager removal

	@Override
	public boolean removeWager(ArcadeSession session) {
		try {
			if ("tnt_run".equals(session.mode()) && !isKnownAllowlistedItem(session.wagerItemId())) {
				return false;
			}
			if (session.wagerCount() <= 0 || !isKnownAllowlistedItem(session.wagerItemId())) return false;
			if (session.origin() == ArcadeSession.Origin.HUB) {
				Path profile = GameModeManager.profileNbtPath(server, uuidOf(session), sourceModeEnum(session.sourceMode()));
				if (!Files.exists(profile)) return false;
				CompoundTag root = readNbt(profile);
				RegistryOps<Tag> ops = ops();
				TreeMap<Integer, ItemStack> slots = decodeSlots(root.getListOrEmpty("inv"), ops);
				if (!removePlain(slots, session.wagerItemId(), session.wagerCount(), MAX_STORAGE_SLOT)) return false;
				root.put("inv", encodeSlots(slots, ops));
				writeAtomic(profile, root);
				return true;
			}
			ServerPlayer sp = onlinePlayer(session);
			if (sp == null) return false;
			Inventory inv = sp.getInventory();
			TreeMap<Integer, ItemStack> slots = new TreeMap<>();
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack st = inv.getItem(i);
				if (!st.isEmpty()) slots.put(i, st);
			}
			if (!removePlain(slots, session.wagerItemId(), session.wagerCount(), MAX_STORAGE_SLOT)) {
				return false;
			}
			// Apply removal back onto the live inventory.
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack updated = slots.get(i);
				if (updated == null) {
					if (!inv.getItem(i).isEmpty()) inv.setItem(i, ItemStack.EMPTY);
				} else {
					inv.setItem(i, updated);
				}
			}
			sp.inventoryMenu.broadcastChanges();
			return true;
		} catch (Exception e) {
			SmartHordeMod.LOGGER.error("Arcade removeWager failed for session {}", session.id(), e);
			return false;
		}
	}

	private boolean isKnownAllowlistedItem(String id) {
		if (id == null || id.isBlank()) return false;
		return rules.isAllowed(id) && itemById(id) != null;
	}

	// ---------------------------------------------------------------- restore

	@Override
	public RestoreResult restoreOriginal(ArcadeSession session) {
		try {
			Path snapPath = snapshotPath(session.id());
			if (!Files.exists(snapPath)) {
				SmartHordeMod.LOGGER.error("Arcade snapshot missing for session {}; cannot restore", session.id());
				return RestoreResult.FAILED;
			}
			ServerPlayer sp = onlinePlayer(session);
			if (sp == null) return RestoreResult.PENDING;
			CompoundTag snap = readNbt(snapPath);
			UUID uuid = uuidOf(session);
			RegistryOps<Tag> ops = ops();
			CompoundTag meta = snap.getCompoundOrEmpty("modeMeta");
			GameModeManager.Mode sourceMode = sourceModeEnum(session.sourceMode());

			if (session.origin() == ArcadeSession.Origin.HUB) {
				Path profile = GameModeManager.profileNbtPath(server, uuid, sourceMode);
				if (!snap.contains("hubProfile")) {
					SmartHordeMod.LOGGER.error("Arcade HUB snapshot incomplete for session {}", session.id());
					return RestoreResult.FAILED;
				}
				writeAtomic(profile, snap.getCompoundOrEmpty("hubProfile"));
				GameModeManager.importModeSnapshotMeta(server, uuid, sourceMode, meta);
				GameModeManager.setCurrentModeId(server, uuid, GameModeManager.Mode.HUB);
				// If the player is still physically in the arcade dimension, return them to the Hub
				// on the next tick (never synchronously inside a JOIN/respawn callback).
				ArcadeManager.scheduleDeferred(uuid, () -> {
					ServerPlayer p = server.getPlayerList().getPlayer(uuid);
					if (p != null && !p.hasDisconnected() && GameModeManager.isArcade(p.level())) {
						GameModeManager.returnToHubFromArcade(server, p);
					}
				});
				return RestoreResult.RESTORED;
			}

			// LIVE origin: restore full live profile.
			CompoundTag profile = snap.getCompoundOrEmpty("profile");
			GameModeManager.clearLivePlayerState(sp);
			TreeMap<Integer, ItemStack> invSlots = decodeSlots(profile.getListOrEmpty("inv"), ops);
			Inventory inv = sp.getInventory();
			for (Map.Entry<Integer, ItemStack> e : invSlots.entrySet()) {
				if (e.getKey() >= 0 && e.getKey() < inv.getContainerSize()) {
					inv.setItem(e.getKey(), e.getValue());
				}
			}
			TreeMap<Integer, ItemStack> enderSlots = decodeSlots(profile.getListOrEmpty("ender"), ops);
			PlayerEnderChestContainer ec = sp.getEnderChestInventory();
			for (Map.Entry<Integer, ItemStack> e : enderSlots.entrySet()) {
				if (e.getKey() >= 0 && e.getKey() < ec.getContainerSize()) {
					ec.setItem(e.getKey(), e.getValue());
				}
			}
			ListTag effects = profile.getListOrEmpty("effects");
			for (int i = 0; i < effects.size(); i++) {
				Tag effectTag = effects.get(i);
				var dec = MobEffectInstance.CODEC.parse(ops, effectTag);
				dec.result().ifPresent(inst -> sp.forceAddEffect(inst, sp));
			}
			sp.setAbsorptionAmount(Math.max(0.0f, profile.getFloatOr("absorption", 0.0f)));
			sp.getInventory().setSelectedSlot(Math.max(0, Math.min(inv.getContainerSize() - 1, profile.getIntOr("selectedSlot", 0))));
			sp.setRemainingFireTicks(profile.getIntOr("remainingFireTicks", 0));

			int xpLevel = meta.getIntOr("xpLevel", 0);
			int xpTotal = meta.getIntOr("xpTotal", 0);
			float xpProgress = meta.getFloatOr("xpProgress", 0.0f);
			sp.setExperienceLevels(xpLevel);
			sp.setExperiencePoints(0);
			sp.experienceProgress = Math.max(0.0f, Math.min(0.9999f, xpProgress));
			sp.totalExperience = xpTotal;
			sp.getFoodData().setFoodLevel(Math.max(0, Math.min(20, meta.getIntOr("food", 20))));
			sp.getFoodData().setSaturation(Math.max(0.0f, meta.getFloatOr("saturation", 5.0f)));

			GameType gm = GameModeManager.parseGameMode(meta.getStringOr("gameMode", "survival"));
			sp.setGameMode(gm);

			String dimId = meta.getStringOr("dim", "");
			ServerLevel dest = GameModeManager.resolveSourceLevel(server, sourceMode, dimId);
			if (profile.contains("respawn")) {
				var dec = ServerPlayer.RespawnConfig.CODEC.parse(ops, profile.get("respawn"));
				dec.result().ifPresent(cfg -> sp.setRespawnPosition(cfg, false));
			}

			// The restored live inventory/stats belong to sourceMode. Import the captured source
			// snapshot metadata so switching away before the deferred teleport persists the restored
			// profile at its original source-mode position, not at the temporary arcade coordinates.
			GameModeManager.importModeSnapshotMeta(server, uuid, sourceMode, meta);
			GameModeManager.setCurrentModeId(server, uuid, sourceMode);
			if (sourceMode == GameModeManager.Mode.FULL) {
				SymbiotePlayerManager.restoreForFull(dest, sp);
			} else {
				SymbiotePlayerManager.neutralizeForNonFull(sp);
			}
			float hp = meta.getFloatOr("health", sp.getMaxHealth());
			sp.setHealth(Math.max(1.0f, Math.min(sp.getMaxHealth(), hp)));
			sp.inventoryMenu.broadcastChanges();

			double x = meta.getDoubleOr("x", 0.5);
			double y = meta.getDoubleOr("y", 70.0);
			double z = meta.getDoubleOr("z", 0.5);
			float yaw = meta.getFloatOr("yaw", 0.0f);
			float pitch = meta.getFloatOr("pitch", 0.0f);
			ArcadeManager.scheduleDeferred(uuid, () -> {
				ServerPlayer p = server.getPlayerList().getPlayer(uuid);
				if (p == null || p.hasDisconnected() || p.isRemoved()) return;
				// Only move the player if they are still inside the temporary arcade dimension;
				// a concurrent /hub or /mode switch owns its own teleport.
				if (!GameModeManager.isArcade(p.level())) return;
				p.stopRiding();
				p.teleportTo(dest, x, y, z, java.util.Set.of(), yaw, pitch, false);
				p.resetFallDistance();
				if (sourceMode == GameModeManager.Mode.FULL) {
					SymbiotePlayerManager.restoreForFull(dest, p);
				} else {
					SymbiotePlayerManager.neutralizeForNonFull(p);
				}
				DroneSlotManager.syncTo(dest, p);
			});
			return RestoreResult.RESTORED;
		} catch (Exception e) {
			SmartHordeMod.LOGGER.error("Arcade restore failed for session {}", session.id(), e);
			return RestoreResult.FAILED;
		}
	}

	// ---------------------------------------------------------------- loss deduction

	@Override
	public boolean deductLostWager(ArcadeSession session) {
		try {
			if (session.origin() == ArcadeSession.Origin.HUB) {
				Path profile = GameModeManager.profileNbtPath(server, uuidOf(session), sourceModeEnum(session.sourceMode()));
				if (!Files.exists(profile)) return false;
				CompoundTag root = readNbt(profile);
				RegistryOps<Tag> ops = ops();
				TreeMap<Integer, ItemStack> slots = decodeSlots(root.getListOrEmpty("inv"), ops);
				if (!removePlain(slots, session.wagerItemId(), session.wagerCount(), 200)) return false;
				root.put("inv", encodeSlots(slots, ops));
				writeAtomic(profile, root);
				return true;
			}
			ServerPlayer sp = onlinePlayer(session);
			if (sp == null) return false;
			Inventory inv = sp.getInventory();
			TreeMap<Integer, ItemStack> slots = new TreeMap<>();
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack st = inv.getItem(i);
				if (!st.isEmpty()) slots.put(i, st);
			}
			if (!removePlain(slots, session.wagerItemId(), session.wagerCount(), Inventory.INVENTORY_SIZE - 1)) {
				return false;
			}
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack updated = slots.get(i);
				if (updated == null) {
					if (!inv.getItem(i).isEmpty()) inv.setItem(i, ItemStack.EMPTY);
				} else {
					inv.setItem(i, updated);
				}
			}
			sp.inventoryMenu.broadcastChanges();
			return true;
		} catch (Exception e) {
			SmartHordeMod.LOGGER.error("Arcade deductLostWager failed for session {}", session.id(), e);
			return false;
		}
	}

	// ---------------------------------------------------------------- prize payout

	@Override
	public PayoutResult deliverPrize(ArcadeSession session) {
		try {
			if (session.prizeItemId() == null || session.prizeCount() <= 0) return PayoutResult.DELIVERED;
			if (Files.exists(receiptPath(session.id()))) {
				// A previous attempt already delivered this prize; never deliver twice.
				return PayoutResult.DELIVERED;
			}
			Item prizeItem = itemById(session.prizeItemId());
			if (prizeItem == null) {
				SmartHordeMod.LOGGER.error("Arcade prize item {} is not available for session {}",
						session.prizeItemId(), session.id());
				return PayoutResult.FAILED;
			}
			int maxStack = new ItemStack(prizeItem).getMaxStackSize();
			int count = session.prizeCount();

			if (session.origin() == ArcadeSession.Origin.HUB) {
				Path profile = GameModeManager.profileNbtPath(server, uuidOf(session), sourceModeEnum(session.sourceMode()));
				if (!Files.exists(profile)) {
					SmartHordeMod.LOGGER.warn("Arcade payout pending: saved profile missing for session {}", session.id());
					return PayoutResult.PENDING;
				}
				CompoundTag root = readNbt(profile);
				RegistryOps<Tag> ops = ops();
				TreeMap<Integer, ItemStack> slots = decodeSlots(root.getListOrEmpty("inv"), ops);
				if (!addPlainToMain(slots, prizeItem, count, maxStack)) return PayoutResult.PENDING;
				root.put("inv", encodeSlots(slots, ops));
				writeAtomic(profile, root);
				writeTextAtomic(receiptPath(session.id()), session.prizeItemId() + ":" + count);
				return PayoutResult.DELIVERED;
			}

			ServerPlayer sp = onlinePlayer(session);
			if (sp == null) return PayoutResult.PENDING;
			// A LIVE pending prize belongs to the live source-mode profile. Only deliver while the
			// player is still in the arcade dimension (just restored) or back in its source mode;
			// delivering into another mode's live inventory (e.g. Hub or the other Fun/Full mode)
			// would lose the prize on the next mode switch.
			GameModeManager.Mode where = GameModeManager.getMode(sp.level());
			if (where != GameModeManager.Mode.ARCADE && !where.id.equals(session.sourceMode())) {
				return PayoutResult.PENDING;
			}
			Inventory inv = sp.getInventory();
			TreeMap<Integer, ItemStack> slots = new TreeMap<>();
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack st = inv.getItem(i);
				if (!st.isEmpty()) slots.put(i, st);
			}
			if (!addPlainToMain(slots, prizeItem, count, maxStack)) return PayoutResult.PENDING;
			for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
				ItemStack updated = slots.get(i);
				if (updated == null) {
					if (!inv.getItem(i).isEmpty()) inv.setItem(i, ItemStack.EMPTY);
				} else {
					inv.setItem(i, updated);
				}
			}
			sp.inventoryMenu.broadcastChanges();
			writeTextAtomic(receiptPath(session.id()), session.prizeItemId() + ":" + count);
			return PayoutResult.DELIVERED;
		} catch (Exception e) {
			SmartHordeMod.LOGGER.error("Arcade deliverPrize failed for session {}", session.id(), e);
			return PayoutResult.FAILED;
		}
	}

	// ---------------------------------------------------------------- cleanup

	@Override
	public void discardSnapshot(ArcadeSession session) {
		try {
			Files.deleteIfExists(snapshotPath(session.id()));
			Files.deleteIfExists(receiptPath(session.id()));
		} catch (IOException e) {
			SmartHordeMod.LOGGER.warn("Failed to discard arcade snapshot for session {}", session.id(), e);
		}
	}
}

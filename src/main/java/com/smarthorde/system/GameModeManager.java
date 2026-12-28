package com.smarthorde.system;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.arcade.ArcadeManager;
import com.smarthorde.entity.TurretDroneEntity;
import com.smarthorde.network.OpenModeMenuPayload;
import com.smarthorde.network.SelectModePayload;
import com.smarthorde.registry.ModEntities;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Multi-Mode Server System (v2.2.0):
 *   - HUB  (smarthorde:hub)           -> Safe indestructible lobby with 2 glowing portals + GUI chooser
 *   - FUN  (smarthorde:fun_overworld) -> "Обычный / Приколы": clean world + fun gadgets only, NO apocalypse/symbiotes
 *   - FULL (minecraft:overworld/...)  -> "С дополнениями": 100% Smart Horde (existing server world preserved!)
 *
 * Keeps FULL lossless NBT inventory + ender chest + XP + HP + food + coords + drone slot + powers separated per mode!
 */
public final class GameModeManager {
	public enum Mode {
		HUB("hub", "Хаб"),
		FUN("fun", "Обычный / Приколы"),
		FULL("full", "С дополнениями"),
		ARCADE("arcade", "Аркада");

		public final String id;
		public final String labelRu;

		Mode(String id, String labelRu) {
			this.id = id;
			this.labelRu = labelRu;
		}

		public static Mode byId(String s) {
			if (s == null) return HUB;
			return switch (s.toLowerCase()) {
				case "fun", "classic", "normal" -> FUN;
				case "full", "addons", "mod", "apocalypse" -> FULL;
				case "arcade" -> ARCADE;
				default -> HUB;
			};
		}
	}

	public static final ResourceKey<Level> HUB_DIM = ResourceKey.create(Registries.DIMENSION, SmartHordeMod.id("hub"));
	public static final ResourceKey<Level> ARCADEDIM = ResourceKey.create(Registries.DIMENSION, SmartHordeMod.id("arcade"));
	public static final ResourceKey<Level> FUN_OVERWORLD = ResourceKey.create(Registries.DIMENSION, SmartHordeMod.id("fun_overworld"));
	public static final ResourceKey<Level> FUN_NETHER = ResourceKey.create(Registries.DIMENSION, SmartHordeMod.id("fun_nether"));
	public static final ResourceKey<Level> FUN_END = ResourceKey.create(Registries.DIMENSION, SmartHordeMod.id("fun_end"));

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String STATE_FILE = "smarthorde_gamemodes.json";
	private static final Type MAP_TYPE = new TypeToken<Map<String, PlayerRecord>>() {}.getType();

	private static final class ModeSnapshot {
		boolean initialized = false;
		String dim = "minecraft:overworld";
		double x = 0.5;
		double y = 70.0;
		double z = 0.5;
		float yaw = 0.0f;
		float pitch = 0.0f;
		String gameMode = "survival";
		float health = 20.0f;
		int food = 20;
		float saturation = 5.0f;
		int xpLevel = 0;
		int xpTotal = 0;
		float xpProgress = 0.0f;
	}

	private static final class PlayerRecord {
		String currentMode = "hub";
		boolean everChoseMode = false;
		ModeSnapshot full = new ModeSnapshot();
		ModeSnapshot fun = new ModeSnapshot();
	}

	private static final Map<String, Map<String, PlayerRecord>> WORLD_RECORDS = new HashMap<>();
	private static final Map<UUID, Long> PORTAL_COOLDOWNS = new HashMap<>();
	private static final Map<UUID, Long> PENDING_HUB_JOIN = new HashMap<>();
	private static final Map<UUID, Long> PENDING_MENU_TICK = new HashMap<>();
	private static final Map<UUID, Boolean> PENDING_MENU_FIRST = new HashMap<>();
	private static final Map<UUID, Long> ARCADEPAD_COOLDOWNS = new HashMap<>();

	private GameModeManager() {}

	public static void clear() {
		WORLD_RECORDS.clear();
		PORTAL_COOLDOWNS.clear();
		PENDING_HUB_JOIN.clear();
		PENDING_MENU_TICK.clear();
		PENDING_MENU_FIRST.clear();
		ARCADEPAD_COOLDOWNS.clear();
	}

	public static Mode getMode(Level level) {
		if (level == null) return Mode.FULL;
		ResourceKey<Level> dim = level.dimension();
		if (dim.equals(HUB_DIM)) return Mode.HUB;
		if (dim.equals(ARCADEDIM)) return Mode.ARCADE;
		if (dim.equals(FUN_OVERWORLD) || dim.equals(FUN_NETHER) || dim.equals(FUN_END)) return Mode.FUN;
		return Mode.FULL;
	}

	public static boolean isHub(Level level) {
		return level != null && level.dimension().equals(HUB_DIM);
	}

	public static boolean isArcade(Level level) {
		return level != null && level.dimension().equals(ARCADEDIM);
	}

	public static boolean isProtectedLobby(Level level) {
		return isHub(level) || isArcade(level);
	}

	public static boolean isFunMode(Level level) {
		return getMode(level) == Mode.FUN;
	}

	public static boolean isFullMode(Level level) {
		return getMode(level) == Mode.FULL;
	}

	/** Returns the per-mode drone slot key suffix ("_fun" in Fun mode, "" in Full so old drones stay intact!). */
	public static String droneScopeKey(Level level, UUID uuid) {
		return getMode(level) == Mode.FUN ? (uuid + "_fun") : uuid.toString();
	}

	public static void init() {
		// Hub / Arcade protection: block breaking/placing/interacting inside protected lobbies
		PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> !isProtectedLobby(world));
		AttackBlockCallback.EVENT.register((player, world, hand, pos, dir) ->
				isProtectedLobby(world) ? InteractionResult.FAIL : InteractionResult.PASS);
		UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
			if (isArcade(world) && player.getItemInHand(hand).is(com.smarthorde.registry.ModItems.AUTO_TURRET_ITEM)) {
				if (world instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
					return com.smarthorde.arcade.ArcadeExpansionManager.tryPlaceSiegeTurret(sl, sp, hit, hand);
				}
				return InteractionResult.SUCCESS;
			}
			return isArcade(world) || (isHub(world) && !player.isCreative()) ? InteractionResult.FAIL : InteractionResult.PASS;
		});

		// Networking: Client selected mode from GUI
		ServerPlayNetworking.registerGlobalReceiver(SelectModePayload.TYPE, (payload, ctx) -> {
			ServerPlayer sp = ctx.player();
			ctx.server().execute(() -> {
				Mode target = Mode.byId(payload.mode());
				if (target == Mode.ARCADE) return; // arcade is entered only through the validated menu
				switchMode(ctx.server(), sp, target, true);
			});
		});

		// Player join: recover arcade sessions first, then migrate/route as usual.
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer sp = handler.getPlayer();
			server.execute(() -> {
				ArcadeManager.onPlayerJoin(server, sp);
				onPlayerJoin(server, sp);
			});
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ServerPlayer sp = handler.getPlayer();
			PORTAL_COOLDOWNS.remove(sp.getUUID());
			ARCADEPAD_COOLDOWNS.remove(sp.getUUID());
			PENDING_HUB_JOIN.remove(sp.getUUID());
			PENDING_MENU_TICK.remove(sp.getUUID());
			PENDING_MENU_FIRST.remove(sp.getUUID());
			Mode active = getMode(sp.level());
			if (active == Mode.ARCADE) {
				// NEVER save the temporary arcade playerdata into Fun/Full profiles.
				ArcadeManager.onPlayerDisconnect(server, sp);
				return;
			}
			if (active == Mode.FUN || active == Mode.FULL) {
				PlayerRecord rec = getRecord(server, sp.getUUID());
				saveLiveSnapshot(server, sp, rec, active);
				saveRecords(server);
			}
			ArcadeManager.onPlayerDisconnect(server, sp);
		});

		// Keep respawn inside the player's active mode (never leak FUN deaths into FULL overworld!)
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			MinecraftServer server = newPlayer.level().getServer();
			PlayerRecord rec = getRecord(server, newPlayer.getUUID());
			Mode intended = Mode.byId(rec.currentMode);
			if (com.smarthorde.arcade.ArcadeExpansionManager.isPendingRespawnRestore(newPlayer.getUUID())) {
				com.smarthorde.arcade.ArcadeExpansionManager.handlePlayerRespawn(server, newPlayer);
			} else if (intended == Mode.ARCADE || ArcadeManager.hasUnfinishedSession(server, newPlayer.getUUID())) {
				ArcadeManager.onPlayerRespawn(server, oldPlayer, newPlayer);
			} else if (intended == Mode.HUB) {
				sendToHubRaw(server, newPlayer);
			} else if (intended == Mode.FUN && isFullMode(newPlayer.level())) {
				ServerLevel funOver = server.getLevel(FUN_OVERWORLD);
				if (funOver != null) {
					BlockPos spPos = findSafeSurface(funOver, 0, 0);
					newPlayer.teleportTo(funOver, spPos.getX() + 0.5, spPos.getY() + 0.1, spPos.getZ() + 0.5, Set.of(), 0.0f, 0.0f, false);
				}
			}
		});

		// Global commands accessible to EVERY player (no OP needed!)
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, env) -> {
			dispatcher.register(Commands.literal("hub").executes(ctx -> {
				ServerPlayer sp = ctx.getSource().getPlayerOrException();
				switchMode(ctx.getSource().getServer(), sp, Mode.HUB, true);
				return 1;
			}));
			dispatcher.register(Commands.literal("mode")
					.executes(ctx -> {
						ServerPlayer sp = ctx.getSource().getPlayerOrException();
						PlayerRecord rec = getRecord(ctx.getSource().getServer(), sp.getUUID());
						ServerPlayNetworking.send(sp, new OpenModeMenuPayload(rec.currentMode, false));
						return 1;
					})
					.then(Commands.literal("fun").executes(ctx -> {
						ServerPlayer sp = ctx.getSource().getPlayerOrException();
						switchMode(ctx.getSource().getServer(), sp, Mode.FUN, true);
						return 1;
					}))
					.then(Commands.literal("full").executes(ctx -> {
						ServerPlayer sp = ctx.getSource().getPlayerOrException();
						switchMode(ctx.getSource().getServer(), sp, Mode.FULL, true);
						return 1;
					}))
					.then(Commands.literal("hub").executes(ctx -> {
						ServerPlayer sp = ctx.getSource().getPlayerOrException();
						switchMode(ctx.getSource().getServer(), sp, Mode.HUB, true);
						return 1;
					}))
			);
			dispatcher.register(Commands.literal("arcade").executes(ctx -> {
				ServerPlayer sp = ctx.getSource().getPlayerOrException();
				ArcadeManager.openMenuRequest(ctx.getSource().getServer(), sp);
				return 1;
			}));
		});

		// Enforce keep_inventory = true across ALL dimensions (Full, Fun, Nether, End, Hub) and prebuild Hub!
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			for (ServerLevel sl : server.getAllLevels()) {
				sl.getGameRules().set(GameRules.KEEP_INVENTORY, true, server);
				if (isProtectedLobby(sl)) {
					sl.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
					sl.getGameRules().set(GameRules.SPAWN_MONSTERS, false, server);
					sl.getGameRules().set(GameRules.SPAWN_PHANTOMS, false, server);
					sl.getGameRules().set(GameRules.SPAWN_PATROLS, false, server);
				}
			}
			ServerLevel hub = server.getLevel(HUB_DIM);
			if (hub != null) {
				HubWorldBuilder.ensureBuilt(hub);
				HubWorldBuilder.ensureArcadeEntrance(hub);
			}
		});

		// Tick Hub lobby portals, void safety, hunger/saturation, and delayed first-join menu popup
		ServerTickEvents.END_SERVER_TICK.register(GameModeManager::tickServer);
	}

	private static void onPlayerJoin(MinecraftServer server, ServerPlayer sp) {
		Map<String, PlayerRecord> records = getRecords(server);
		String key = sp.getUUID().toString();
		boolean brandNewRecord = !records.containsKey(key);
		PlayerRecord rec = records.computeIfAbsent(key, k -> new PlayerRecord());

		if (brandNewRecord) {
			// Seamless migration: preserve 100% of existing Play2GO inventory/coords/XP inside FULL mode!
			Mode startDim = getMode(sp.level());
			if (startDim == Mode.FULL) {
				saveLiveSnapshot(server, sp, rec, Mode.FULL);
			} else if (startDim == Mode.FUN) {
				saveLiveSnapshot(server, sp, rec, Mode.FUN);
			}
			rec.everChoseMode = false;
			rec.currentMode = Mode.HUB.id;
			saveRecords(server);

			// NEVER cross-dimension teleport synchronously inside JOIN (prevents DistanceManager chunkPlayers NPE + phantom chunks!)
			PENDING_HUB_JOIN.put(sp.getUUID(), server.overworld().getGameTime() + 4L);
			PENDING_MENU_TICK.put(sp.getUUID(), server.overworld().getGameTime() + 26L);
			PENDING_MENU_FIRST.put(sp.getUUID(), true);
			sp.sendSystemMessage(Component.literal("§b§l[Smart Horde] §fДобро пожаловать! Выбери режим игры: §aОбычный / Приколы §fили §dС дополнениями §7(порталы перед тобой или §f/mode§7)."));
			return;
		}

		Mode saved = Mode.byId(rec.currentMode);
		boolean arcadePending = ArcadeManager.hasUnfinishedSession(server, sp.getUUID());
		if (saved == Mode.ARCADE) {
			// Recovery is owned by ArcadeManager; never apply Fun/Full powers to temporary arcade state.
			return;
		}
		if (saved == Mode.HUB || isHub(sp.level())) {
			PENDING_HUB_JOIN.put(sp.getUUID(), server.overworld().getGameTime() + 4L);
			if (!arcadePending) {
				PENDING_MENU_TICK.put(sp.getUUID(), server.overworld().getGameTime() + 26L);
				PENDING_MENU_FIRST.put(sp.getUUID(), !rec.everChoseMode);
			}
		} else if (saved == Mode.FUN) {
			SymbiotePlayerManager.neutralizeForNonFull(sp);
			DroneSlotManager.syncTo(sp.level(), sp);
		} else {
			SymbiotePlayerManager.restoreForFull(sp.level(), sp);
			DroneSlotManager.syncTo(sp.level(), sp);
		}
	}

	private static void tickServer(MinecraftServer server) {
		long gt = server.overworld().getGameTime();

		// Execute deferred login teleports cleanly AFTER MC finishes registering player chunk tracking!
		if (!PENDING_HUB_JOIN.isEmpty()) {
			var jit = PENDING_HUB_JOIN.entrySet().iterator();
			while (jit.hasNext()) {
				var e = jit.next();
				if (gt >= e.getValue()) {
					UUID uuid = e.getKey();
					jit.remove();
					ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
					if (sp != null && sp.isAlive() && !sp.hasDisconnected() && !sp.isRemoved()) {
						sendToHubRaw(server, sp);
					}
				}
			}
		}

		// Open delayed GUI choice popup smoothly after client finishes loading terrain
		if (!PENDING_MENU_TICK.isEmpty()) {
			var it = PENDING_MENU_TICK.entrySet().iterator();
			while (it.hasNext()) {
				var e = it.next();
				if (gt >= e.getValue()) {
					UUID uuid = e.getKey();
					boolean first = Boolean.TRUE.equals(PENDING_MENU_FIRST.remove(uuid));
					it.remove();
					ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
					if (sp != null) {
						PlayerRecord rec = getRecord(server, uuid);
						ServerPlayNetworking.send(sp, new OpenModeMenuPayload(rec.currentMode, first));
					}
				}
			}
		}

		ServerLevel hub = server.getLevel(HUB_DIM);
		if (hub == null) return;
		if (hub.players().isEmpty()) return;

		HubWorldBuilder.ensureBuilt(hub);
		HubWorldBuilder.ensureArcadeEntrance(hub);
		ArcadePlazaBuilder.ensureBuilt(hub);
		HubWorldBuilder.tickParticles(hub);
		ArcadePlazaBuilder.tickParticles(hub);

		List<java.util.AbstractMap.SimpleEntry<ServerPlayer, Mode>> pendingSwitches = null;
		for (ServerPlayer sp : List.copyOf(hub.players())) {
			if (sp.isRemoved() || sp.hasDisconnected()) continue;
			// Keep Hub comfy, safe, fed, and inside the arena
			sp.clearFire();
			sp.fallDistance = 0.0f;
			if (sp.getFoodData().getFoodLevel() < 20) {
				sp.getFoodData().setFoodLevel(20);
				sp.getFoodData().setSaturation(5.0f);
			}
			if (sp.getHealth() < sp.getMaxHealth()) {
				sp.setHealth(sp.getMaxHealth());
			}
			if (sp.getY() < HubWorldBuilder.FLOOR_Y - 12 || sp.getY() > HubWorldBuilder.FLOOR_Y + 30) {
				sp.teleportTo(hub, HubWorldBuilder.SPAWN_X, HubWorldBuilder.SPAWN_Y, HubWorldBuilder.SPAWN_Z, Set.of(), 0.0f, 4.0f, false);
				continue;
			}

			long cd = PORTAL_COOLDOWNS.getOrDefault(sp.getUUID(), 0L);
			Vec3 pos = sp.position();
			if (gt >= cd) {
				if (HubWorldBuilder.FUN_PORTAL_BOX.contains(pos)) {
					PORTAL_COOLDOWNS.put(sp.getUUID(), gt + 60L);
					if (pendingSwitches == null) pendingSwitches = new java.util.ArrayList<>();
					pendingSwitches.add(new java.util.AbstractMap.SimpleEntry<>(sp, Mode.FUN));
					continue;
				} else if (HubWorldBuilder.FULL_PORTAL_BOX.contains(pos)) {
					PORTAL_COOLDOWNS.put(sp.getUUID(), gt + 60L);
					if (pendingSwitches == null) pendingSwitches = new java.util.ArrayList<>();
					pendingSwitches.add(new java.util.AbstractMap.SimpleEntry<>(sp, Mode.FULL));
					continue;
				}
			}

			long padCd = ARCADEPAD_COOLDOWNS.getOrDefault(sp.getUUID(), 0L);
			if (gt >= padCd) {
				if (HubWorldBuilder.ARCADE_PAD_BOX.contains(pos)) {
					ARCADEPAD_COOLDOWNS.put(sp.getUUID(), gt + 50L);
					com.smarthorde.arcade.ArcadeExpansionManager.sendToPlaza(server, sp);
				} else if (ArcadePlazaBuilder.RETURN_TO_HUB_BOX.contains(pos)) {
					ARCADEPAD_COOLDOWNS.put(sp.getUUID(), gt + 50L);
					com.smarthorde.arcade.ArcadeExpansionManager.sendMusic(sp, "stop");
					sp.teleportTo(hub, HubWorldBuilder.SPAWN_X, HubWorldBuilder.SPAWN_Y, HubWorldBuilder.SPAWN_Z, Set.of(), 0.0f, 4.0f, false);
				} else if (ArcadePlazaBuilder.PORTAL_TNT_BOX.contains(pos)) {
					ARCADEPAD_COOLDOWNS.put(sp.getUUID(), gt + 40L);
					// Nudge player cleanly outside the portal box so the menu NEVER re-opens or resets selection!
					sp.teleportTo(hub, 6.5, ArcadePlazaBuilder.SPAWN_Y, 200.5, Set.of(), -90.0f, 4.0f, false);
					ArcadeManager.openMenuRequest(server, sp);
				} else if (ArcadePlazaBuilder.PORTAL_DUEL_BOX.contains(pos)) {
					ARCADEPAD_COOLDOWNS.put(sp.getUUID(), gt + 40L);
					// Nudge player cleanly outside the portal box and open Fighter / PvP Style setup GUI!
					sp.teleportTo(hub, 5.2, ArcadePlazaBuilder.SPAWN_Y, 207.2, Set.of(), -45.0f, 4.0f, false);
					com.smarthorde.arcade.ArcadeExpansionManager.openDuelSetup(sp);
				} else if (ArcadePlazaBuilder.PORTAL_RACE_BOX.contains(pos)) {
					ARCADEPAD_COOLDOWNS.put(sp.getUUID(), gt + 60L);
					com.smarthorde.arcade.ArcadeExpansionManager.startRace(server, List.of(sp), "normal");
				} else if (ArcadePlazaBuilder.PORTAL_SIEGE_BOX.contains(pos)) {
					ARCADEPAD_COOLDOWNS.put(sp.getUUID(), gt + 60L);
					com.smarthorde.arcade.ArcadeExpansionManager.startSiege(server, List.of(sp));
				}
			}
		}
		if (pendingSwitches != null) {
			for (var sw : pendingSwitches) {
				switchMode(server, sw.getKey(), sw.getValue(), true);
			}
		}
	}

	public static void switchMode(MinecraftServer server, ServerPlayer sp, Mode target, boolean saveCurrent) {
		if (sp == null || sp.isRemoved() || sp.hasDisconnected()) return;
		if (target == null || target == Mode.ARCADE) return;
		// Active arcade sessions must be settled/refunded/forfeited through ArcadeService first.
		if (com.smarthorde.arcade.ArcadeExpansionManager.isInExpansionMatch(sp.getUUID())) {
			com.smarthorde.arcade.ArcadeExpansionManager.leaveArcade(server, sp, false);
			return;
		}
		if (!ArcadeManager.beforeModeSwitch(server, sp, target)) return;
		PlayerRecord rec = getRecord(server, sp.getUUID());
		Mode current = getMode(sp.level());
		if (current == target && rec.currentMode.equals(target.id)) {
			if (target == Mode.HUB) {
				sendToHubRaw(server, sp);
			} else {
				sp.sendOverlayMessage(Component.literal("§7Ты уже в режиме: §f" + target.labelRu));
			}
			return;
		}

		// After an arcade session the live profile may already be restored while the player is
		// still physically inside the temporary arcade dimension (deferred exit not run yet).
		// Persist that restored live profile into its source mode snapshot before switching away.
		if (current == Mode.ARCADE && (rec.currentMode.equals(Mode.FUN.id) || rec.currentMode.equals(Mode.FULL.id))) {
			Mode restoredSource = Mode.byId(rec.currentMode);
			if (restoredSource == Mode.FUN || restoredSource == Mode.FULL) {
				// The player is still physically in the temporary arcade dimension while the restored
				// live inventory already belongs to the source mode. Persist only the inventory/ender
				// contents; the restored source snapshot metadata (dimension/coords/stats) was imported
				// from the escrow snapshot during restoreOriginal and must not be overwritten with the
				// arcade waiting-pad position.
				saveInventoryNbt(server, sp.level(), sp, restoredSource);
				saveRecords(server);
			}
		}

		// Stop riding anything before cross-world mode switch
		sp.stopRiding();

		// 1. Save outgoing playable mode cleanly (lossless NBT + coords + XP + HP/food)
		if (saveCurrent && (current == Mode.FUN || current == Mode.FULL)) {
			saveLiveSnapshot(server, sp, rec, current);
		}
		discardPlayerDrones(server, sp.getUUID());

		// 2. Neutralize symbiote & spider attributes before leaving FULL
		SymbiotePlayerManager.neutralizeForNonFull(sp);

		// 3. Enter target mode
		if (target == Mode.HUB) {
			rec.currentMode = Mode.HUB.id;
			saveRecords(server);
			sendToHubRaw(server, sp);
			sp.level().playSound(null, sp.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9f, 1.25f);
			sp.sendOverlayMessage(Component.literal("§b[Хаб] §fВыбери портал или введи §e/mode"));
			return;
		}

		rec.currentMode = target.id;
		rec.everChoseMode = true;
		saveRecords(server);

		ModeSnapshot snap = (target == Mode.FUN) ? rec.fun : rec.full;
		ServerLevel destLevel = resolveDestinationLevel(server, target, snap);
		double tx, ty, tz;
		float tyaw, tpitch;
		if (snap.initialized) {
			tx = snap.x;
			ty = snap.y;
			tz = snap.z;
			tyaw = snap.yaw;
			tpitch = snap.pitch;
		} else {
			BlockPos safe = (target == Mode.FUN)
					? findSafeSurface(destLevel, 0, 0)
					: findSafeSurface(destLevel, destLevel.getRespawnData().pos().getX(), destLevel.getRespawnData().pos().getZ());
			tx = safe.getX() + 0.5;
			ty = safe.getY() + 0.1;
			tz = safe.getZ() + 0.5;
			tyaw = 0.0f;
			tpitch = 0.0f;
		}

		// Clear live inventory before restoring target mode's NBT snapshot
		clearLivePlayerState(sp);
		sp.teleportTo(destLevel, tx, ty, tz, Set.of(), tyaw, tpitch, false);

		// Restore target mode's game mode, inventory, ender chest, HP, food, XP
		if (snap.initialized) {
			loadInventoryNbt(server, destLevel, sp, target);
			sp.setGameMode(parseGameMode(snap.gameMode));
			sp.setExperienceLevels(snap.xpLevel);
			sp.setExperiencePoints(0);
			sp.experienceProgress = Math.max(0.0f, Math.min(0.9999f, snap.xpProgress));
			sp.totalExperience = snap.xpTotal;
			sp.getFoodData().setFoodLevel(Math.max(0, Math.min(20, snap.food)));
			sp.getFoodData().setSaturation(Math.max(0.0f, snap.saturation));
			if (target == Mode.FULL) {
				SymbiotePlayerManager.restoreForFull(destLevel, sp);
			}
			sp.setHealth(Math.max(1.0f, Math.min(sp.getMaxHealth(), snap.health)));
		} else {
			sp.setGameMode(GameType.SURVIVAL);
			sp.setExperienceLevels(0);
			sp.setExperiencePoints(0);
			sp.experienceProgress = 0.0f;
			sp.totalExperience = 0;
			sp.getFoodData().setFoodLevel(20);
			sp.getFoodData().setSaturation(5.0f);
			if (target == Mode.FULL) {
				SymbiotePlayerManager.restoreForFull(destLevel, sp);
			}
			sp.setHealth(sp.getMaxHealth());
			if (target == Mode.FUN) {
				// Anchor fun respawn safely inside fun_overworld
				sp.setRespawnPosition(new ServerPlayer.RespawnConfig(
						LevelData.RespawnData.of(FUN_OVERWORLD, BlockPos.containing(tx, ty, tz), 0.0f, 0.0f), false), false);
			}
		}

		sp.inventoryMenu.broadcastChanges();
		DroneSlotManager.syncTo(destLevel, sp);
		destLevel.playSound(null, sp.blockPosition(), SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.65f, target == Mode.FUN ? 1.35f : 0.78f);
		destLevel.sendParticles(target == Mode.FUN ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.PORTAL,
				sp.getX(), sp.getY() + 1.0, sp.getZ(), 24, 0.6, 0.8, 0.6, 0.12);

		if (target == Mode.FUN) {
			sp.sendOverlayMessage(Component.literal("§a§l[Обычный / Приколы] §fЧистый мир + фановые гаджеты! §7(/hub — сменить)"));
		} else {
			sp.sendOverlayMessage(Component.literal("§d§l[С дополнениями] §fПолный режим Smart Horde! §7(/hub — сменить)"));
		}
	}

	public static void sendToHubRaw(MinecraftServer server, ServerPlayer sp) {
		ServerLevel hub = server.getLevel(HUB_DIM);
		if (hub == null) return;
		HubWorldBuilder.ensureBuilt(hub);
		PORTAL_COOLDOWNS.put(sp.getUUID(), server.overworld().getGameTime() + 45L);
		SymbiotePlayerManager.neutralizeForNonFull(sp);
		clearLivePlayerState(sp);
		sp.setGameMode(GameType.ADVENTURE);
		sp.setHealth(sp.getMaxHealth());
		sp.getFoodData().setFoodLevel(20);
		sp.getFoodData().setSaturation(5.0f);
		sp.teleportTo(hub, HubWorldBuilder.SPAWN_X, HubWorldBuilder.SPAWN_Y, HubWorldBuilder.SPAWN_Z, Set.of(), 0.0f, 4.0f, false);
		sp.inventoryMenu.broadcastChanges();
	}

	public static void clearLivePlayerState(ServerPlayer sp) {
		sp.getInventory().clearContent();
		sp.getEnderChestInventory().clearContent();
		sp.containerMenu.setCarried(ItemStack.EMPTY);
		sp.removeAllEffects();
		sp.clearFire();
		sp.fallDistance = 0.0f;
	}

	private static void discardPlayerDrones(MinecraftServer server, UUID owner) {
		for (ServerLevel sl : server.getAllLevels()) {
			for (TurretDroneEntity d : sl.getEntities(ModEntities.TURRET_DRONE, e -> e.isAlive() && owner.equals(e.getOwnerId()))) {
				d.discard();
			}
		}
	}

	private static ServerLevel resolveDestinationLevel(MinecraftServer server, Mode target, ModeSnapshot snap) {
		if (snap.initialized && snap.dim != null) {
			try {
				ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, Identifier.parse(snap.dim));
				ServerLevel sl = server.getLevel(key);
				if (sl != null && getMode(sl) == target) {
					return sl;
				}
			} catch (Exception ignored) {}
		}
		return target == Mode.FUN ? server.getLevel(FUN_OVERWORLD) : server.overworld();
	}

	public static BlockPos findSafeSurface(ServerLevel level, int x, int z) {
		level.getChunk(x >> 4, z >> 4);
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		if (y < level.getMinY() + 2) y = 72;
		return new BlockPos(x, y, z);
	}

	public static GameType parseGameMode(String name) {
		if (name == null) return GameType.SURVIVAL;
		return switch (name.toLowerCase()) {
			case "creative" -> GameType.CREATIVE;
			case "adventure" -> GameType.ADVENTURE;
			case "spectator" -> GameType.SPECTATOR;
			default -> GameType.SURVIVAL;
		};
	}

	private static void saveLiveSnapshot(MinecraftServer server, ServerPlayer sp, PlayerRecord rec, Mode mode) {
		if (mode != Mode.FUN && mode != Mode.FULL) return;
		ModeSnapshot snap = (mode == Mode.FUN) ? rec.fun : rec.full;
		snap.initialized = true;
		snap.dim = sp.level().dimension().identifier().toString();
		snap.x = sp.getX();
		snap.y = sp.getY();
		snap.z = sp.getZ();
		snap.yaw = sp.getYRot();
		snap.pitch = sp.getXRot();
		snap.gameMode = sp.gameMode().getName();
		snap.health = sp.getHealth();
		snap.food = sp.getFoodData().getFoodLevel();
		snap.saturation = sp.getFoodData().getSaturationLevel();
		snap.xpLevel = sp.experienceLevel;
		snap.xpTotal = sp.totalExperience;
		snap.xpProgress = sp.experienceProgress;
		saveInventoryNbt(server, sp.level(), sp, mode);
	}

	public static Path profileNbtPath(MinecraftServer server, UUID uuid, Mode mode) {
		return server.getWorldPath(LevelResource.DATA)
				.resolve("smarthorde_profiles")
				.resolve(uuid + "_" + mode.id + ".nbt");
	}

	private static void saveInventoryNbt(MinecraftServer server, ServerLevel sl, ServerPlayer sp, Mode mode) {
		try {
			Path p = profileNbtPath(server, sp.getUUID(), mode);
			Files.createDirectories(p.getParent());
			RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, sl.registryAccess());
			CompoundTag root = new CompoundTag();

			ListTag invTag = new ListTag();
			Inventory inv = sp.getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack st = inv.getItem(i);
				if (st.isEmpty()) continue;
				var enc = ItemStack.OPTIONAL_CODEC.encodeStart(ops, st);
				if (enc.result().isPresent()) {
					CompoundTag entry = new CompoundTag();
					entry.putByte("Slot", (byte) i);
					entry.put("Item", enc.result().get());
					invTag.add(entry);
				}
			}
			root.put("inv", invTag);

			ListTag enderTag = new ListTag();
			PlayerEnderChestContainer ec = sp.getEnderChestInventory();
			for (int i = 0; i < ec.getContainerSize(); i++) {
				ItemStack st = ec.getItem(i);
				if (st.isEmpty()) continue;
				var enc = ItemStack.OPTIONAL_CODEC.encodeStart(ops, st);
				if (enc.result().isPresent()) {
					CompoundTag entry = new CompoundTag();
					entry.putByte("Slot", (byte) i);
					entry.put("Item", enc.result().get());
					enderTag.add(entry);
				}
			}
			root.put("ender", enderTag);

			NbtIo.writeCompressed(root, p);
		} catch (Exception e) {
			SmartHordeMod.LOGGER.warn("Failed to save profile NBT for {} ({})", sp.getUUID(), mode.id, e);
		}
	}

	private static void loadInventoryNbt(MinecraftServer server, ServerLevel sl, ServerPlayer sp, Mode mode) {
		Path p = profileNbtPath(server, sp.getUUID(), mode);
		if (!Files.exists(p)) return;
		try {
			CompoundTag root = NbtIo.readCompressed(p, NbtAccounter.unlimitedHeap());
			RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, sl.registryAccess());

			Inventory inv = sp.getInventory();
			ListTag invTag = root.getListOrEmpty("inv");
			for (int i = 0; i < invTag.size(); i++) {
				CompoundTag entry = invTag.getCompoundOrEmpty(i);
				int slot = entry.getByteOr("Slot", (byte) -1) & 0xFF;
				if (slot >= 0 && slot < inv.getContainerSize() && entry.contains("Item")) {
					var dec = ItemStack.OPTIONAL_CODEC.parse(ops, entry.get("Item"));
					dec.result().ifPresent(st -> inv.setItem(slot, st));
				}
			}

			PlayerEnderChestContainer ec = sp.getEnderChestInventory();
			ListTag enderTag = root.getListOrEmpty("ender");
			for (int i = 0; i < enderTag.size(); i++) {
				CompoundTag entry = enderTag.getCompoundOrEmpty(i);
				int slot = entry.getByteOr("Slot", (byte) -1) & 0xFF;
				if (slot >= 0 && slot < ec.getContainerSize() && entry.contains("Item")) {
					var dec = ItemStack.OPTIONAL_CODEC.parse(ops, entry.get("Item"));
					dec.result().ifPresent(st -> ec.setItem(slot, st));
				}
			}
		} catch (Exception e) {
			SmartHordeMod.LOGGER.warn("Failed to load profile NBT for {} ({})", sp.getUUID(), mode.id, e);
		}
	}

	public static String getCurrentModeId(MinecraftServer server, UUID uuid) {
		return getRecord(server, uuid).currentMode;
	}

	/** Exports the saved Fun/Full snapshot metadata so the arcade escrow can snapshot it durably. */
	public static CompoundTag exportModeSnapshotMeta(MinecraftServer server, UUID uuid, Mode mode) {
		if (mode != Mode.FUN && mode != Mode.FULL) return null;
		PlayerRecord rec = getRecord(server, uuid);
		ModeSnapshot snap = mode == Mode.FULL ? rec.full : rec.fun;
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("initialized", snap.initialized);
		tag.putString("dim", snap.dim);
		tag.putDouble("x", snap.x);
		tag.putDouble("y", snap.y);
		tag.putDouble("z", snap.z);
		tag.putFloat("yaw", snap.yaw);
		tag.putFloat("pitch", snap.pitch);
		tag.putString("gameMode", snap.gameMode);
		tag.putFloat("health", snap.health);
		tag.putInt("food", snap.food);
		tag.putFloat("saturation", snap.saturation);
		tag.putInt("xpLevel", snap.xpLevel);
		tag.putInt("xpTotal", snap.xpTotal);
		tag.putFloat("xpProgress", snap.xpProgress);
		return tag;
	}

	/** Restores saved Fun/Full snapshot metadata from an arcade escrow snapshot. */
	public static boolean importModeSnapshotMeta(MinecraftServer server, UUID uuid, Mode mode, CompoundTag tag) {
		if (mode != Mode.FUN && mode != Mode.FULL || tag == null) return false;
		PlayerRecord rec = getRecord(server, uuid);
		ModeSnapshot snap = mode == Mode.FULL ? rec.full : rec.fun;
		snap.initialized = tag.getBooleanOr("initialized", false);
		snap.dim = tag.getStringOr("dim", "minecraft:overworld");
		snap.x = tag.getDoubleOr("x", 0.5);
		snap.y = tag.getDoubleOr("y", 70.0);
		snap.z = tag.getDoubleOr("z", 0.5);
		snap.yaw = tag.getFloatOr("yaw", 0.0f);
		snap.pitch = tag.getFloatOr("pitch", 0.0f);
		snap.gameMode = tag.getStringOr("gameMode", "survival");
		snap.health = tag.getFloatOr("health", 20.0f);
		snap.food = tag.getIntOr("food", 20);
		snap.saturation = tag.getFloatOr("saturation", 5.0f);
		snap.xpLevel = tag.getIntOr("xpLevel", 0);
		snap.xpTotal = tag.getIntOr("xpTotal", 0);
		snap.xpProgress = tag.getFloatOr("xpProgress", 0.0f);
		saveRecords(server);
		return true;
	}

	public static void setCurrentModeId(MinecraftServer server, UUID uuid, Mode mode) {
		PlayerRecord rec = getRecord(server, uuid);
		rec.currentMode = mode.id;
		saveRecords(server);
	}

	public static void markModeChosen(MinecraftServer server, UUID uuid) {
		PlayerRecord rec = getRecord(server, uuid);
		rec.everChoseMode = true;
		saveRecords(server);
	}

	/**
	 * Moves an online player into the isolated arcade waiting pad with a clean temporary profile.
	 * HUB-origin sessions keep rec.currentMode="hub" and edit the saved source profile; LIVE-origin
	 * sessions mark rec.currentMode="arcade" so join/disconnect can never persist arcade items into
	 * Fun/Full.
	 */
	public static void beginArcade(ServerPlayer sp, double x, double y, double z, boolean liveOrigin) {
		MinecraftServer server = sp.level().getServer();
		if (server == null) return;
		ServerLevel arcade = server.getLevel(ARCADEDIM);
		if (arcade == null) return;
		PlayerRecord rec = getRecord(server, sp.getUUID());
		rec.currentMode = liveOrigin ? Mode.ARCADE.id : Mode.HUB.id;
		saveRecords(server);

		sp.stopRiding();
		discardPlayerDrones(server, sp.getUUID());
		SymbiotePlayerManager.neutralizeForNonFull(sp);
		clearLivePlayerState(sp);
		sp.setGameMode(GameType.ADVENTURE);
		sp.setHealth(sp.getMaxHealth());
		sp.getFoodData().setFoodLevel(20);
		sp.getFoodData().setSaturation(5.0f);
		sp.setExperienceLevels(0);
		sp.setExperiencePoints(0);
		sp.experienceProgress = 0.0f;
		sp.totalExperience = 0;
		sp.resetFallDistance();
		sp.teleportTo(arcade, x, y, z, Set.of(), 0.0f, 0.0f, false);
		sp.inventoryMenu.broadcastChanges();
	}

	public static void saveLiveProfileIfInLiveMode(MinecraftServer server, ServerPlayer sp) {
		Mode m = getMode(sp.level());
		if (m == Mode.FUN || m == Mode.FULL) {
			PlayerRecord rec = getRecord(server, sp.getUUID());
			saveLiveSnapshot(server, sp, rec, m);
			saveRecords(server);
		}
	}

	/** Returns an online arcade player to the Hub with a clean Hub profile. */
	public static void returnToHubFromArcade(MinecraftServer server, ServerPlayer sp) {
		setCurrentModeId(server, sp.getUUID(), Mode.HUB);
		sendToHubRaw(server, sp);
	}

	/** Resolves the destination level for a saved Fun/Full profile dimension, with a safe fallback. */
	public static ServerLevel resolveSourceLevel(MinecraftServer server, Mode sourceMode, String dimId) {
		Mode target = sourceMode == Mode.FUN ? Mode.FUN : Mode.FULL;
		if (dimId != null) {
			try {
				ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, Identifier.parse(dimId));
				ServerLevel sl = server.getLevel(key);
				if (sl != null && getMode(sl) == target) return sl;
			} catch (Exception ignored) {}
		}
		return target == Mode.FUN ? server.getLevel(FUN_OVERWORLD) : server.overworld();
	}

	private static String worldKey(MinecraftServer server) {
		return server.getWorldPath(LevelResource.ROOT).toAbsolutePath().toString();
	}

	private static Path statePath(MinecraftServer server) {
		return server.getWorldPath(LevelResource.DATA).resolve(STATE_FILE);
	}

	private static Map<String, PlayerRecord> getRecords(MinecraftServer server) {
		return WORLD_RECORDS.computeIfAbsent(worldKey(server), k -> {
			Path p = statePath(server);
			if (Files.exists(p)) {
				try {
					Map<String, PlayerRecord> m = GSON.fromJson(Files.readString(p), MAP_TYPE);
					if (m != null) return new HashMap<>(m);
				} catch (Exception e) {
					SmartHordeMod.LOGGER.warn("Failed to load gamemodes JSON", e);
				}
			}
			return new HashMap<>();
		});
	}

	private static PlayerRecord getRecord(MinecraftServer server, UUID uuid) {
		return getRecords(server).computeIfAbsent(uuid.toString(), k -> new PlayerRecord());
	}

	private static void saveRecords(MinecraftServer server) {
		try {
			Files.createDirectories(statePath(server).getParent());
			Files.writeString(statePath(server), GSON.toJson(getRecords(server)));
		} catch (IOException e) {
			SmartHordeMod.LOGGER.warn("Failed to save gamemodes JSON", e);
		}
	}
}

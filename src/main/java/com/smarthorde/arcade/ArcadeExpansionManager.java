package com.smarthorde.arcade;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.config.ModConfig;
import com.smarthorde.entity.boss.GrendelEntity;
import com.smarthorde.entity.boss.HybridBossEntity;
import com.smarthorde.entity.boss.MegaScornEntity;
import com.smarthorde.entity.meme.SpartanVillagerEntity;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import com.smarthorde.system.ArcadePlazaBuilder;
import com.smarthorde.system.GameModeManager;
import com.smarthorde.system.SymbiotePlayerManager;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Expansion Mini-Games & Social Hub System built on the isolated smarthorde:arcade dimension:
 *   1. AI Duel (ai_duel)         — 4-difficulty gladiator colosseum + cover pillars + item wager/prize!
 *   2. Pig Race (pig_race)       — Huge elevated circuit (bridge, stone tunnel, split fork, boost pads,
 *                                  6 ordered anti-shortcut checkpoints, 2 laps, 3 AI pig racers + head-to-head)!
 *   3. Arena Siege (arena_siege) — Co-op wave defense, in-match coins per kill, between-wave shop
 *                                  (food, weapons, armor, auto-turret, temporary match-only symbiotes!),
 *                                  bosses every 3rd wave (Hybrid -> Mega-Scorn -> Grendel)!
 *   4. Friend Invites & Safe Spectator Gallery (/arcade invite|accept|decline|spectate|leave|plaza|buy).
 *
 * Strictly isolates player inventories via GameModeManager.Mode snapshot/restore so match gear and
 * temporary symbiotes NEVER leak into Fun or Full worlds!
 */
public final class ArcadeExpansionManager {
	public static final String TAG_MINIGAME_ENTITY = "smarthorde_arcade_ext";
	private static final int BASE_Y = 80;

	// Dedicated non-overlapping regions inside smarthorde:arcade (far from TNT Run at x=0)
	private static final int DUEL_X = 1200;
	private static final int RACE_X = 2400;
	private static final int SIEGE_X = 3600;

	private record PendingInvite(UUID from, String mode, String difficulty, long expireTick) {}

	private record SavedOrigin(GameModeManager.Mode mode, boolean restored) {}

	private static final class DuelSession {
		final Set<UUID> players = new HashSet<>();
		final Set<UUID> spectators = new HashSet<>();
		final String difficulty;
		final int diffLevel; // 1=easy, 2=normal, 3=hard, 4=extreme
		final UUID wagerOwner;
		final Item wagerItem;
		final int wagerCount;
		final Item prizeItem;
		final int prizeCount;
		UUID botId;
		int countdown = 60;
		int elapsed = 0;
		int botHealCharges;
		int botSwapCd = 0;
		boolean finished = false;

		DuelSession(String difficulty, int diffLevel, UUID wagerOwner, Item wagerItem, int wagerCount, Item prizeItem, int prizeCount) {
			this.difficulty = difficulty;
			this.diffLevel = diffLevel;
			this.wagerOwner = wagerOwner;
			this.wagerItem = wagerItem;
			this.wagerCount = wagerCount;
			this.prizeItem = prizeItem;
			this.prizeCount = prizeCount;
			this.botHealCharges = diffLevel >= 4 ? 3 : (diffLevel >= 3 ? 2 : (diffLevel >= 2 ? 1 : 0));
		}
	}

	private static final class RacerState {
		final UUID id;
		final boolean isBot;
		UUID pigId;
		int nextCheckpoint = 0;
		int lap = 1;
		int totalProgress = 0;
		long finishTick = -1L;
		Vec3 lastSafePos;

		RacerState(UUID id, boolean isBot, Vec3 start) {
			this.id = id;
			this.isBot = isBot;
			this.lastSafePos = start;
		}
	}

	private static final class RaceSession {
		final List<RacerState> racers = new ArrayList<>();
		final Set<UUID> spectators = new HashSet<>();
		final int totalLaps = 2;
		final String difficulty;
		final int diffLevel;
		final Map<UUID, String> wagerItems = new HashMap<>();
		final Map<UUID, Integer> wagerCounts = new HashMap<>();
		int countdown = 80;
		int elapsed = 0;
		boolean finished = false;

		RaceSession(String difficulty, int diffLevel) {
			this.difficulty = difficulty;
			this.diffLevel = diffLevel;
		}
	}

	private static final class SiegeSession {
		final Set<UUID> players = new HashSet<>();
		final Set<UUID> spectators = new HashSet<>();
		final Map<UUID, Integer> coins = new HashMap<>();
		final Map<UUID, Integer> tempSymbiote = new HashMap<>();
		final Set<UUID> activeEnemies = new HashSet<>();
		int wave = 0;
		int breakTicks = 100; // 5s prep before wave 1, 20s shop between waves
		boolean inBreak = true;
		int wavesCleared = 0;
		boolean finished = false;
	}

	// Pig Race Circuit Checkpoints (relative to RACE_X, BASE_Y, 0): huge scenic loop (~300 blocks/lap!)
	private static final int[][] RACE_CHECKPOINTS = {
			{0, 0, 22},     // 0: straightaway after start
			{34, 4, 24},    // 1: wooden suspension bridge apex
			{62, 0, 0},     // 2: East curve toward stone tunnel
			{34, -2, -28},  // 3: illuminated tunnel mid
			{0, 2, -26},    // 4: split fork rejoin (high/low)
			{-24, 0, 0}     // 5: West final bend back to finish
	};

	private static final Map<UUID, PendingInvite> INVITES = new HashMap<>();
	private static final Map<UUID, GameModeManager.Mode> PLAYER_ORIGINS = new HashMap<>();
	private static final Map<UUID, String> PLAYER_ACTIVE = new HashMap<>(); // "duel" | "race" | "siege" | "spectate"

	private static DuelSession activeDuel;
	private static RaceSession activeRace;
	private static SiegeSession activeSiege;

	private ArcadeExpansionManager() {}

	public static void clear() {
		INVITES.clear();
		PLAYER_ORIGINS.clear();
		PLAYER_ACTIVE.clear();
		activeDuel = null;
		activeRace = null;
		activeSiege = null;
	}

	public static boolean isInExpansionMatch(UUID uuid) {
		return PLAYER_ACTIVE.containsKey(uuid);
	}

	public static boolean isCombatAllowed(Entity entity) {
		if (entity == null) return false;
		if (activeDuel != null && !activeDuel.finished && activeDuel.countdown <= 0) {
			if ((activeDuel.players.contains(entity.getUUID()) || entity.getUUID().equals(activeDuel.botId))
					&& !activeDuel.spectators.contains(entity.getUUID())) {
				return true;
			}
		}
		if (activeSiege != null && !activeSiege.finished) {
			if ((activeSiege.players.contains(entity.getUUID()) || activeSiege.activeEnemies.contains(entity.getUUID()))
					&& !activeSiege.spectators.contains(entity.getUUID())) {
				return true;
			}
		}
		return false;
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(ArcadeExpansionManager::tick);

		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (!(entity.level() instanceof ServerLevel sl) || !GameModeManager.isArcade(sl)) return;
			MinecraftServer server = sl.getServer();

			// Handle Duel bot or player death
			if (activeDuel != null && !activeDuel.finished) {
				if (entity.getUUID().equals(activeDuel.botId)) {
					finishDuel(server, true);
				} else if (activeDuel.players.contains(entity.getUUID())) {
					finishDuel(server, false);
				}
			}

			// Handle Siege enemy kill coins
			if (activeSiege != null && !activeSiege.finished && activeSiege.activeEnemies.remove(entity.getUUID())) {
				int reward = 12;
				if (entity instanceof HybridBossEntity || entity instanceof MegaScornEntity || entity instanceof GrendelEntity) {
					reward = 140;
				} else if (entity instanceof com.smarthorde.entity.ZombieScientistEntity) {
					reward = 45;
				} else if (entity instanceof Skeleton || entity instanceof Spider) {
					reward = 18;
				}
				ServerPlayer killer = source.getEntity() instanceof ServerPlayer sp ? sp : null;
				if (killer != null && activeSiege.players.contains(killer.getUUID())) {
					activeSiege.coins.merge(killer.getUUID(), reward, Integer::sum);
					killer.sendOverlayMessage(Component.literal("§e+" + reward + " монет §7| Баланс: §6" + activeSiege.coins.get(killer.getUUID())));
				} else {
					for (UUID uid : activeSiege.players) {
						activeSiege.coins.merge(uid, Math.max(5, reward / 2), Integer::sum);
					}
				}
			}
		});

		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (!GameModeManager.isArcade(entity.level())) return true;
			// Allow real combat inside Duel and Siege matches (protected everywhere else in smarthorde:arcade!)
			if (activeDuel != null && !activeDuel.finished) {
				boolean targetInDuel = activeDuel.players.contains(entity.getUUID()) || entity.getUUID().equals(activeDuel.botId);
				if (targetInDuel && !activeDuel.spectators.contains(entity.getUUID()) && activeDuel.countdown <= 0) {
					return true;
				}
			}
			if (activeSiege != null && !activeSiege.finished) {
				boolean targetInSiege = activeSiege.players.contains(entity.getUUID()) || activeSiege.activeEnemies.contains(entity.getUUID());
				if (targetInSiege && !activeSiege.spectators.contains(entity.getUUID())) {
					return true;
				}
			}
			return false;
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			UUID uid = handler.getPlayer().getUUID();
			INVITES.remove(uid);
			if (PLAYER_ACTIVE.containsKey(uid)) {
				leaveArcade(server, handler.getPlayer(), true);
			}
		});

		CommandRegistrationCallback.EVENT.register((dispatcher, reg, env) -> {
			dispatcher.register(Commands.literal("arcade")
					.then(Commands.literal("plaza").executes(ctx -> {
						ServerPlayer sp = ctx.getSource().getPlayerOrException();
						if (PLAYER_ACTIVE.containsKey(sp.getUUID())) {
							sp.sendSystemMessage(Component.literal("§cСначала выйди из текущего матча: §f/arcade leave"));
							return 0;
						}
						sendToPlaza(ctx.getSource().getServer(), sp);
						return 1;
					}))
					.then(Commands.literal("duel")
							.executes(ctx -> startDuel(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException(), "normal", null, 0, null))
							.then(Commands.argument("difficulty", StringArgumentType.word())
									.executes(ctx -> startDuel(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException(),
											StringArgumentType.getString(ctx, "difficulty"), null, 0, null))
									.then(Commands.argument("wagerItem", StringArgumentType.word())
											.then(Commands.argument("prizeItem", StringArgumentType.word())
													.executes(ctx -> startDuel(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException(),
															StringArgumentType.getString(ctx, "difficulty"),
															StringArgumentType.getString(ctx, "wagerItem"), 1,
															StringArgumentType.getString(ctx, "prizeItem")))))))
					.then(Commands.literal("race")
							.executes(ctx -> startRace(ctx.getSource().getServer(), List.of(ctx.getSource().getPlayerOrException()), "normal"))
							.then(Commands.argument("difficulty", StringArgumentType.word())
									.executes(ctx -> startRace(ctx.getSource().getServer(), List.of(ctx.getSource().getPlayerOrException()),
											StringArgumentType.getString(ctx, "difficulty")))))
					.then(Commands.literal("siege")
							.executes(ctx -> startSiege(ctx.getSource().getServer(), List.of(ctx.getSource().getPlayerOrException()))))
					.then(Commands.literal("buy")
							.then(Commands.argument("offer", StringArgumentType.word())
									.executes(ctx -> buySiegeItem(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException(),
											StringArgumentType.getString(ctx, "offer")))))
					.then(Commands.literal("invite")
							.then(Commands.argument("player", EntityArgument.player())
									.then(Commands.argument("mode", StringArgumentType.word())
											.executes(ctx -> sendInvite(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException(),
													EntityArgument.getPlayer(ctx, "player"),
													StringArgumentType.getString(ctx, "mode"))))))
					.then(Commands.literal("accept").executes(ctx -> acceptInvite(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException())))
					.then(Commands.literal("decline").executes(ctx -> declineInvite(ctx.getSource().getPlayerOrException())))
					.then(Commands.literal("spectate")
							.then(Commands.argument("player", EntityArgument.player())
									.executes(ctx -> spectatePlayer(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException(),
											EntityArgument.getPlayer(ctx, "player")))))
					.then(Commands.literal("leave").executes(ctx -> {
						leaveArcade(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException(), false);
						return 1;
					}))
			);
		});
	}

	public static void sendToPlaza(MinecraftServer server, ServerPlayer sp) {
		ServerLevel hub = server.getLevel(GameModeManager.HUB_DIM);
		if (hub == null) return;
		ArcadePlazaBuilder.ensureBuilt(hub);
		if (!GameModeManager.isHub(sp.level())) {
			GameModeManager.switchMode(server, sp, GameModeManager.Mode.HUB, true);
		}
		sp.teleportTo(hub, ArcadePlazaBuilder.SPAWN_X, ArcadePlazaBuilder.SPAWN_Y, ArcadePlazaBuilder.SPAWN_Z, Set.of(), 0.0f, 3.0f, false);
		hub.playSound(null, sp.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.85f, 1.35f);
		sp.sendOverlayMessage(Component.literal("§b§l[Площадь Мини-Игр] §fВыбери портал или пригласи друга: §e/arcade invite <ник> <режим>"));
	}

	// =========================================================================
	// Invites & Spectators
	// =========================================================================

	private static int sendInvite(MinecraftServer server, ServerPlayer from, ServerPlayer to, String rawMode) {
		if (from.getUUID().equals(to.getUUID())) {
			from.sendSystemMessage(Component.literal("§cНельзя пригласить самого себя."));
			return 0;
		}
		String mode = normalizeMode(rawMode);
		long expire = server.overworld().getGameTime() + 1200L; // 60s
		INVITES.put(to.getUUID(), new PendingInvite(from.getUUID(), mode, "normal", expire));
		from.sendSystemMessage(Component.literal("§a[Аркада] §fПриглашение в §e" + mode + " §fотправлено игроку §b" + to.getName().getString() + "§7 (60 сек)."));
		Component msg = Component.literal("§b§l[Аркада] §f" + from.getName().getString() + " зовёт тебя в §e" + mode + " §7— ")
				.append(Component.literal("§a§l[ПРИНЯТЬ]")
						.withStyle(s -> s.withClickEvent(new ClickEvent.RunCommand("/arcade accept"))
								.withHoverEvent(new HoverEvent.ShowText(Component.literal("Войти в матч с другом")))))
				.append(Component.literal(" "))
				.append(Component.literal("§c[ОТКЛОНИТЬ]")
						.withStyle(s -> s.withClickEvent(new ClickEvent.RunCommand("/arcade decline"))));
		to.sendSystemMessage(msg);
		return 1;
	}

	private static int acceptInvite(MinecraftServer server, ServerPlayer to) {
		PendingInvite inv = INVITES.remove(to.getUUID());
		if (inv == null || server.overworld().getGameTime() > inv.expireTick()) {
			to.sendSystemMessage(Component.literal("§cПриглашение не найдено или истекло."));
			return 0;
		}
		ServerPlayer host = server.getPlayerList().getPlayer(inv.from());
		if (host == null) {
			to.sendSystemMessage(Component.literal("§cИгрок, который пригласил, уже вышел."));
			return 0;
		}
		return switch (inv.mode()) {
			case "arena_siege", "siege" -> startSiege(server, List.of(host, to));
			case "pig_race", "race" -> startRace(server, List.of(host, to), inv.difficulty());
			case "ai_duel", "duel" -> {
				to.sendSystemMessage(Component.literal("§eПодключаю тебя на трибуны дуэли с ИИ!"));
				if (activeDuel == null) startDuel(server, host, inv.difficulty(), null, 0, null);
				yield spectatePlayer(server, to, host);
			}
			default -> {
				host.sendSystemMessage(Component.literal("§b[Аркада] §f" + to.getName().getString() + " принял приглашение в TNT Run! Введи §e/arcade §fдля запуска."));
				to.sendSystemMessage(Component.literal("§b[Аркада] §fОткрой §e/arcade §fили зайди в портал TNT Run!"));
				yield 1;
			}
		};
	}

	private static int declineInvite(ServerPlayer to) {
		if (INVITES.remove(to.getUUID()) != null) {
			to.sendSystemMessage(Component.literal("§7Приглашение отклонено."));
			return 1;
		}
		to.sendSystemMessage(Component.literal("§7Нет активных приглашений."));
		return 0;
	}

	private static int spectatePlayer(MinecraftServer server, ServerPlayer viewer, ServerPlayer target) {
		ServerLevel arcade = server.getLevel(GameModeManager.ARCADEDIM);
		if (arcade == null) return 0;
		String mode = PLAYER_ACTIVE.get(target.getUUID());
		if (mode == null) {
			viewer.sendSystemMessage(Component.literal("§cИгрок сейчас не в аркадном матче."));
			return 0;
		}
		stashAndEnterArcade(server, viewer, viewer.getX(), BASE_Y + 9, viewer.getZ(), "spectate");
		viewer.setGameMode(GameType.SPECTATOR);
		if ("duel".equals(mode) && activeDuel != null) {
			activeDuel.spectators.add(viewer.getUUID());
			viewer.teleportTo(arcade, DUEL_X + 0.5, BASE_Y + 8.5, 13.5, Set.of(), 180.0f, 30.0f, false);
		} else if ("race".equals(mode) && activeRace != null) {
			activeRace.spectators.add(viewer.getUUID());
			viewer.teleportTo(arcade, RACE_X + 0.5, BASE_Y + 12.0, 0.5, Set.of(), 0.0f, 35.0f, false);
		} else if ("siege".equals(mode) && activeSiege != null) {
			activeSiege.spectators.add(viewer.getUUID());
			viewer.teleportTo(arcade, SIEGE_X + 0.5, BASE_Y + 11.0, 18.5, Set.of(), 180.0f, 32.0f, false);
		}
		viewer.sendSystemMessage(Component.literal("§b[Зритель] §fНаблюдаешь за §e" + target.getName().getString() + "§7. Выход: §f/arcade leave"));
		return 1;
	}

	public static void leaveArcade(MinecraftServer server, ServerPlayer sp, boolean disconnect) {
		UUID uid = sp.getUUID();
		String role = PLAYER_ACTIVE.remove(uid);
		if (role == null) return;

		if (activeDuel != null) {
			if (activeDuel.spectators.remove(uid)) {
				restorePlayer(server, sp, null, 0, null, 0, false);
				return;
			}
			if (activeDuel.players.contains(uid) && !activeDuel.finished) {
				finishDuel(server, false);
				return;
			}
		}
		if (activeRace != null) {
			if (activeRace.spectators.remove(uid)) {
				restorePlayer(server, sp, null, 0, null, 0, false);
				return;
			}
			activeRace.racers.removeIf(r -> r.id.equals(uid));
			if (activeRace.racers.stream().noneMatch(r -> !r.isBot)) {
				cleanupRace(server);
			}
		}
		if (activeSiege != null) {
			if (activeSiege.spectators.remove(uid)) {
				restorePlayer(server, sp, null, 0, null, 0, false);
				return;
			}
			if (activeSiege.players.remove(uid)) {
				SymbiotePlayerManager.neutralizeForNonFull(sp);
				int bonus = Math.min(24, activeSiege.wavesCleared * 2);
				restorePlayer(server, sp, null, 0, bonus > 0 ? Items.EMERALD : null, bonus, !disconnect);
				if (activeSiege.players.isEmpty()) {
					cleanupSiege(server);
				}
				return;
			}
		}
		restorePlayer(server, sp, null, 0, null, 0, !disconnect);
	}

	private static void stashAndEnterArcade(MinecraftServer server, ServerPlayer sp, double tx, double ty, double tz, String tag) {
		GameModeManager.Mode origin = GameModeManager.getMode(sp.level());
		if (origin == GameModeManager.Mode.ARCADE) {
			origin = PLAYER_ORIGINS.getOrDefault(sp.getUUID(), GameModeManager.Mode.HUB);
		}
		PLAYER_ORIGINS.put(sp.getUUID(), origin);
		PLAYER_ACTIVE.put(sp.getUUID(), tag);
		if (origin == GameModeManager.Mode.FUN || origin == GameModeManager.Mode.FULL) {
			GameModeManager.switchMode(server, sp, GameModeManager.Mode.HUB, true);
		}
		GameModeManager.beginArcade(sp, tx, ty, tz, false);
	}

	private static void restorePlayer(MinecraftServer server, ServerPlayer sp,
									  Item refundItem, int refundCount,
									  Item prizeItem, int prizeCount, boolean showMsg) {
		PLAYER_ACTIVE.remove(sp.getUUID());
		GameModeManager.Mode origin = PLAYER_ORIGINS.remove(sp.getUUID());
		if (origin == null) origin = GameModeManager.Mode.HUB;
		sp.stopRiding();
		SymbiotePlayerManager.neutralizeForNonFull(sp);
		if (origin == GameModeManager.Mode.FUN || origin == GameModeManager.Mode.FULL) {
			GameModeManager.switchMode(server, sp, origin, false);
			if (refundItem != null && refundCount > 0) {
				giveSafe(sp, new ItemStack(refundItem, refundCount));
			}
			if (prizeItem != null && prizeCount > 0) {
				giveSafe(sp, new ItemStack(prizeItem, prizeCount));
			}
		} else {
			GameModeManager.returnToHubFromArcade(server, sp);
		}
		if (showMsg && prizeItem != null && prizeCount > 0) {
			sp.sendSystemMessage(Component.literal("§a§l[Аркада] §fНаграда выдана в профиль: §e" + prizeCount + "× " + new ItemStack(prizeItem).getHoverName().getString()));
		}
	}

	private static void giveSafe(ServerPlayer sp, ItemStack st) {
		if (!sp.getInventory().add(st)) {
			sp.spawnAtLocation(sp.level(), st);
		}
	}

	// =========================================================================
	// 1. AI DUEL (4 difficulties + real tactical shield/spear/mace fighter + wager!)
	// =========================================================================

	public static int startDuel(MinecraftServer server, ServerPlayer sp, String rawDiff, String wagerId, int wagerCount, String prizeId) {
		if (activeDuel != null && !activeDuel.finished) {
			sp.sendSystemMessage(Component.literal("§cДуэль уже идёт! Наблюдать: §f/arcade spectate"));
			return 0;
		}
		ServerLevel arcade = server.getLevel(GameModeManager.ARCADEDIM);
		if (arcade == null) return 0;

		String diff = normalizeDiff(rawDiff);
		int level = diffLevel(diff);

		Item wagerItem = null, prizeItem = null;
		int finalWager = 0, finalPrize = 0;
		if (wagerId != null && prizeId != null) {
			wagerItem = resolveAllowlisted(wagerId);
			prizeItem = resolveAllowlisted(prizeId);
			if (wagerItem == null || prizeItem == null) {
				sp.sendSystemMessage(Component.literal("§cРазрешены только предметы из списка ставок (cooked_beef, iron_ingot, gold_ingot, emerald, diamond, netherite_ingot)."));
				return 0;
			}
			if (countPlainItem(sp, wagerItem) < Math.max(1, wagerCount)) {
				sp.sendSystemMessage(Component.literal("§cУ тебя нет обычной ставки: §f" + wagerId));
				return 0;
			}
			removePlainItem(sp, wagerItem, Math.max(1, wagerCount));
			finalWager = Math.max(1, wagerCount);
			finalPrize = 1;
		}

		buildDuelArena(arcade);
		activeDuel = new DuelSession(diff, level, finalWager > 0 ? sp.getUUID() : null, wagerItem, finalWager, prizeItem, finalPrize);
		activeDuel.players.add(sp.getUUID());
		stashAndEnterArcade(server, sp, DUEL_X + 0.5, BASE_Y + 1.1, -9.5, "duel");
		sp.setGameMode(GameType.ADVENTURE);
		equipDuelKit(sp, level);

		// Spawn tactical AI Gladiator Bot
		SpartanVillagerEntity bot = ModEntities.SPARTAN_VILLAGER.create(arcade, EntitySpawnReason.EVENT);
		if (bot != null) {
			bot.addTag(TAG_MINIGAME_ENTITY);
			bot.setAppeased(false);
			double hp = switch (level) {
				case 1 -> 34.0;
				case 2 -> 64.0;
				case 3 -> 115.0;
				default -> 175.0;
			};
			var maxHp = bot.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
			if (maxHp != null) maxHp.setBaseValue(hp);
			bot.setHealth((float) hp);
			bot.setPos(DUEL_X + 0.5, BASE_Y + 1.1, 9.5);
			bot.setYRot(180.0f);
			bot.setCustomName(Component.literal("§6§lГладиатор [" + diffRu(level) + "]"));
			bot.setCustomNameVisible(true);
			bot.setItemSlot(EquipmentSlot.HEAD, new ItemStack(level >= 4 ? Items.NETHERITE_HELMET : (level >= 3 ? Items.DIAMOND_HELMET : (level >= 2 ? Items.IRON_HELMET : Items.LEATHER_HELMET))));
			bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(level >= 4 ? Items.NETHERITE_CHESTPLATE : (level >= 3 ? Items.DIAMOND_CHESTPLATE : (level >= 2 ? Items.IRON_CHESTPLATE : Items.LEATHER_CHESTPLATE))));
			bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(level >= 4 ? Items.NETHERITE_SWORD : (level >= 3 ? Items.DIAMOND_SWORD : (level >= 2 ? Items.IRON_SWORD : Items.STONE_SWORD))));
			if (level >= 2) bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
			arcade.addFreshEntity(bot);
			activeDuel.botId = bot.getUUID();
		}
		sp.sendSystemMessage(Component.literal("§6§l[ДУЭЛЬ С ИИ] §fСложность: §e" + diffRu(level)
				+ (finalWager > 0 ? " §7| Ставка: §f" + finalWager + "× " + new ItemStack(wagerItem).getHoverName().getString() + " §7→ Приз: §a" + new ItemStack(prizeItem).getHoverName().getString() : "")));
		return 1;
	}

	private static void equipDuelKit(ServerPlayer sp, int level) {
		sp.getInventory().setItem(0, new ItemStack(level >= 4 ? Items.NETHERITE_SWORD : (level >= 3 ? Items.DIAMOND_SWORD : Items.IRON_SWORD)));
		sp.getInventory().setItem(1, new ItemStack(Items.BOW));
		sp.getInventory().setItem(2, new ItemStack(Items.ARROW, 16));
		sp.getInventory().setItem(3, new ItemStack(Items.GOLDEN_APPLE, Math.max(2, level)));
		sp.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		sp.setItemSlot(EquipmentSlot.HEAD, new ItemStack(level >= 3 ? Items.DIAMOND_HELMET : Items.IRON_HELMET));
		sp.setItemSlot(EquipmentSlot.CHEST, new ItemStack(level >= 3 ? Items.DIAMOND_CHESTPLATE : Items.IRON_CHESTPLATE));
		sp.setItemSlot(EquipmentSlot.LEGS, new ItemStack(level >= 3 ? Items.DIAMOND_LEGGINGS : Items.IRON_LEGGINGS));
		sp.setItemSlot(EquipmentSlot.FEET, new ItemStack(level >= 3 ? Items.DIAMOND_BOOTS : Items.IRON_BOOTS));
	}

	private static void finishDuel(MinecraftServer server, boolean won) {
		DuelSession ds = activeDuel;
		if (ds == null || ds.finished) return;
		ds.finished = true;
		ServerLevel arcade = server.getLevel(GameModeManager.ARCADEDIM);
		if (arcade != null && ds.botId != null) {
			Entity b = arcade.getEntity(ds.botId);
			if (b != null) b.discard();
		}
		for (UUID uid : new HashSet<>(ds.players)) {
			ServerPlayer sp = server.getPlayerList().getPlayer(uid);
			if (sp == null) continue;
			boolean isOwner = uid.equals(ds.wagerOwner);
			Item ref = (won && isOwner) ? ds.wagerItem : null;
			int refC = (won && isOwner) ? ds.wagerCount : 0;
			Item pr = (won && isOwner) ? ds.prizeItem : null;
			int prC = (won && isOwner) ? ds.prizeCount : 0;
			sp.sendSystemMessage(Component.literal(won ? "§a§l[ПОБЕДА В ДУЭЛИ!] §fТы одолел гладиатора §e" + diffRu(ds.diffLevel) + "§a!"
					: "§c§l[ПОРАЖЕНИЕ] §fСтавка сгорела. Попробуй снова!"));
			restorePlayer(server, sp, ref, refC, pr, prC, true);
		}
		for (UUID sid : new HashSet<>(ds.spectators)) {
			ServerPlayer spec = server.getPlayerList().getPlayer(sid);
			if (spec != null) restorePlayer(server, spec, null, 0, null, 0, false);
		}
		activeDuel = null;
	}

	private static void buildDuelArena(ServerLevel arcade) {
		BlockPos marker = new BlockPos(DUEL_X, BASE_Y - 1, 0);
		if (arcade.getBlockState(marker).is(Blocks.GOLD_BLOCK)) return;
		for (int dx = -14; dx <= 14; dx++) {
			for (int dz = -14; dz <= 14; dz++) {
				double d = Math.sqrt(dx * dx + dz * dz);
				if (d > 14.5) continue;
				for (int y = BASE_Y + 1; y <= BASE_Y + 10; y++) {
					arcade.setBlock(new BlockPos(DUEL_X + dx, y, dz), Blocks.AIR.defaultBlockState(), 3);
				}
				boolean wall = d >= 13.0;
				arcade.setBlock(new BlockPos(DUEL_X + dx, BASE_Y, dz),
						wall ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState()
								: ((dx + dz) % 2 == 0 ? Blocks.SANDSTONE.defaultBlockState() : Blocks.SMOOTH_SANDSTONE.defaultBlockState()), 3);
				if (wall) {
					for (int y = BASE_Y + 1; y <= BASE_Y + 6; y++) {
						arcade.setBlock(new BlockPos(DUEL_X + dx, y, dz),
								y >= BASE_Y + 4 ? Blocks.TINTED_GLASS.defaultBlockState() : Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
					}
					arcade.setBlock(new BlockPos(DUEL_X + dx, BASE_Y + 7, dz), Blocks.SEA_LANTERN.defaultBlockState(), 3);
				}
			}
		}
		// 4 tactical cover pillars!
		for (int[] p : new int[][]{{5, 5}, {-5, 5}, {5, -5}, {-5, -5}}) {
			for (int y = BASE_Y + 1; y <= BASE_Y + 4; y++) {
				arcade.setBlock(new BlockPos(DUEL_X + p[0], y, p[1]), Blocks.QUARTZ_PILLAR.defaultBlockState(), 3);
			}
		}
		arcade.setBlock(marker, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
	}

	// =========================================================================
	// 2. PIG RACE (Huge scenic track, bridge, tunnel, fork, boost pads, 6 checkpoints!)
	// =========================================================================

	public static int startRace(MinecraftServer server, List<ServerPlayer> humans, String rawDiff) {
		if (activeRace != null && !activeRace.finished) {
			for (ServerPlayer sp : humans) sp.sendSystemMessage(Component.literal("§cГонка уже идёт! Наблюдать: §f/arcade spectate"));
			return 0;
		}
		ServerLevel arcade = server.getLevel(GameModeManager.ARCADEDIM);
		if (arcade == null) return 0;

		String diff = normalizeDiff(rawDiff);
		int level = diffLevel(diff);
		buildPigRaceTrack(arcade);

		RaceSession rs = new RaceSession(diff, level);
		activeRace = rs;
		int lane = 0;
		for (ServerPlayer sp : humans) {
			double lx = RACE_X - 3.0 + lane * 2.4;
			Vec3 start = new Vec3(lx, BASE_Y + 1.1, 0.5);
			stashAndEnterArcade(server, sp, start.x, start.y, start.z, "race");
			sp.setGameMode(GameType.ADVENTURE);
			sp.getInventory().setItem(0, new ItemStack(Items.CARROT_ON_A_STICK));
			Pig pig = EntityTypes.PIG.create(arcade, EntitySpawnReason.EVENT);
			RacerState st = new RacerState(sp.getUUID(), false, start);
			if (pig != null) {
				pig.addTag(TAG_MINIGAME_ENTITY);
				pig.setPos(start.x, start.y, start.z);
				pig.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
				pig.setNoAi(false);
				arcade.addFreshEntity(pig);
				sp.startRiding(pig, true, false);
				st.pigId = pig.getUUID();
			}
			rs.racers.add(st);
			sp.sendSystemMessage(Component.literal("§a§l[ГОНКИ НА СВИНЬЯХ] §f2 круга • 6 чекпоинтов • мост • тоннель • развилка! Держи удочку с морковкой!"));
			lane++;
		}

		// Spawn AI Pig Racers (up to 4 total participants)
		int bots = Math.max(1, 4 - humans.size());
		for (int i = 0; i < bots; i++) {
			double lx = RACE_X - 3.0 + (lane + i) * 2.4;
			Vec3 start = new Vec3(lx, BASE_Y + 1.1, 0.5);
			Pig pig = EntityTypes.PIG.create(arcade, EntitySpawnReason.EVENT);
			if (pig != null) {
				pig.addTag(TAG_MINIGAME_ENTITY);
				pig.setPos(start.x, start.y, start.z);
				pig.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
				pig.setCustomName(Component.literal("§eГонщик #" + (i + 1)));
				pig.setCustomNameVisible(true);
				arcade.addFreshEntity(pig);
				RacerState bst = new RacerState(UUID.randomUUID(), true, start);
				bst.pigId = pig.getUUID();
				rs.racers.add(bst);
			}
		}
		return 1;
	}

	private static void cleanupRace(MinecraftServer server) {
		RaceSession rs = activeRace;
		if (rs == null) return;
		ServerLevel arcade = server.getLevel(GameModeManager.ARCADEDIM);
		if (arcade != null) {
			for (RacerState r : rs.racers) {
				if (r.pigId != null) {
					Entity pig = arcade.getEntity(r.pigId);
					if (pig != null) pig.discard();
				}
			}
		}
		for (UUID sid : new HashSet<>(rs.spectators)) {
			ServerPlayer spec = server.getPlayerList().getPlayer(sid);
			if (spec != null) restorePlayer(server, spec, null, 0, null, 0, false);
		}
		activeRace = null;
	}

	private static void buildPigRaceTrack(ServerLevel arcade) {
		BlockPos marker = new BlockPos(RACE_X, BASE_Y - 2, 0);
		if (arcade.getBlockState(marker).is(Blocks.EMERALD_BLOCK)) return;

		// Build wide connected elevated scenic circuit using waypoints!
		int[][] wp = {
				{0, 0, 0}, {0, 0, 22}, {16, 2, 26}, {34, 4, 24},
				{54, 2, 16}, {62, 0, 0}, {52, -1, -18}, {34, -2, -28},
				{16, 0, -28}, {0, 2, -26}, {-18, 1, -16}, {-24, 0, 0},
				{-16, 0, 10}, {0, 0, 0}
		};
		for (int i = 0; i < wp.length - 1; i++) {
			buildTrackSegment(arcade, wp[i][0], wp[i][1], wp[i][2], wp[i + 1][0], wp[i + 1][1], wp[i + 1][2], i == 2 || i == 3, i == 6 || i == 7, i % 3 == 1);
		}
		// Upper high-speed shortcut fork between (34, -2, -28) and (0, 2, -26)!
		buildTrackSegment(arcade, 34, 3, -18, 17, 5, -18, true, false, true);
		buildTrackSegment(arcade, 17, 5, -18, 0, 2, -26, true, false, true);

		// Checkered Start/Finish Arch at (RACE_X, BASE_Y, 0)
		for (int dx = -4; dx <= 4; dx++) {
			arcade.setBlock(new BlockPos(RACE_X + dx, BASE_Y, 0),
					(dx & 1) == 0 ? Blocks.CONCRETE.white().defaultBlockState() : Blocks.CONCRETE.black().defaultBlockState(), 3);
		}
		for (int dy = 1; dy <= 5; dy++) {
			arcade.setBlock(new BlockPos(RACE_X - 4, BASE_Y + dy, 0), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
			arcade.setBlock(new BlockPos(RACE_X + 4, BASE_Y + dy, 0), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
		}
		for (int dx = -4; dx <= 4; dx++) {
			arcade.setBlock(new BlockPos(RACE_X + dx, BASE_Y + 5, 0), Blocks.EMERALD_BLOCK.defaultBlockState(), 3);
		}
		arcade.setBlock(marker, Blocks.EMERALD_BLOCK.defaultBlockState(), 3);
	}

	private static void buildTrackSegment(ServerLevel arcade, int x0, int y0, int z0, int x1, int y1, int z1,
										  boolean bridge, boolean tunnel, boolean boostPad) {
		double dist = Math.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0) + (z1 - z0) * (z1 - z0));
		int steps = Math.max(4, (int) Math.ceil(dist * 1.4));
		double dx = x1 - x0, dz = z1 - z0;
		double horiz = Math.max(1.0, Math.sqrt(dx * dx + dz * dz));
		double rx = -dz / horiz, rz = dx / horiz;

		for (int s = 0; s <= steps; s++) {
			double t = s / (double) steps;
			double cx = RACE_X + x0 + dx * t;
			double cy = BASE_Y + y0 + (y1 - y0) * t;
			double cz = z0 + dz * t;
			int iy = (int) Math.round(cy);

			for (int w = -3; w <= 3; w++) {
				int bx = (int) Math.round(cx + rx * w);
				int bz = (int) Math.round(cz + rz * w);
				boolean edge = Math.abs(w) == 3;
				BlockState floor;
				if (edge) {
					floor = bridge ? Blocks.OAK_PLANKS.defaultBlockState() : Blocks.DEEPSLATE_BRICKS.defaultBlockState();
				} else if (boostPad && Math.abs(w) <= 1 && s >= steps / 2 - 1 && s <= steps / 2 + 1) {
					floor = Blocks.EMERALD_BLOCK.defaultBlockState();
				} else if (bridge) {
					floor = Blocks.SPRUCE_PLANKS.defaultBlockState();
				} else {
					floor = Math.abs(w) <= 1 ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState();
				}
				arcade.setBlock(new BlockPos(bx, iy, bz), floor, 3);
				if (edge) {
					arcade.setBlock(new BlockPos(bx, iy + 1, bz),
							bridge ? Blocks.OAK_FENCE.defaultBlockState() : Blocks.IRON_BARS.defaultBlockState(), 3);
				}
				if (tunnel && s % 2 == 0) {
					arcade.setBlock(new BlockPos(bx, iy + 4, bz), Blocks.STONE_BRICKS.defaultBlockState(), 3);
					if (edge) {
						arcade.setBlock(new BlockPos(bx, iy + 2, bz), Blocks.STONE_BRICKS.defaultBlockState(), 3);
						arcade.setBlock(new BlockPos(bx, iy + 3, bz), Blocks.STONE_BRICKS.defaultBlockState(), 3);
					}
					if (w == 0 && s % 6 == 0) {
						arcade.setBlock(new BlockPos(bx, iy + 3, bz), Blocks.SEA_LANTERN.defaultBlockState(), 3);
					}
				}
			}
		}
	}

	// =========================================================================
	// 3. ARENA SIEGE (Co-op waves, in-match coins, shop w/ temp symbiotes, bosses!)
	// =========================================================================

	public static int startSiege(MinecraftServer server, List<ServerPlayer> team) {
		if (activeSiege != null && !activeSiege.finished) {
			for (ServerPlayer sp : team) sp.sendSystemMessage(Component.literal("§cОсада Арены уже идёт! Наблюдать: §f/arcade spectate"));
			return 0;
		}
		ServerLevel arcade = server.getLevel(GameModeManager.ARCADEDIM);
		if (arcade == null) return 0;

		buildSiegeArena(arcade);
		SiegeSession ss = new SiegeSession();
		activeSiege = ss;
		for (ServerPlayer sp : team) {
			ss.players.add(sp.getUUID());
			ss.coins.put(sp.getUUID(), 60); // starter coins!
			stashAndEnterArcade(server, sp, SIEGE_X + 0.5, BASE_Y + 1.1, 0.5, "siege");
			sp.setGameMode(GameType.ADVENTURE);
			sp.getInventory().setItem(0, new ItemStack(Items.STONE_SWORD));
			sp.getInventory().setItem(1, new ItemStack(Items.BREAD, 6));
			sp.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
			sp.sendSystemMessage(Component.literal("§d§l[ОСАДА АРЕНЫ] §fКопи монеты за убийства! Магазин между волнами: §e/arcade buy <food|gapple|iron|diamond|netherite|bow|armor_iron|armor_diamond|turret|venom|carnage|scorn|hybrid>"));
		}
		return 1;
	}

	private static int buySiegeItem(MinecraftServer server, ServerPlayer sp, String raw) {
		SiegeSession ss = activeSiege;
		if (ss == null || ss.finished || !ss.players.contains(sp.getUUID())) {
			sp.sendSystemMessage(Component.literal("§cМагазин работает только внутри матча «Осада Арены»!"));
			return 0;
		}
		String key = raw.toLowerCase(Locale.ROOT);
		int bal = ss.coins.getOrDefault(sp.getUUID(), 0);
		int cost = switch (key) {
			case "food" -> 15;
			case "gapple" -> 40;
			case "iron" -> 35;
			case "diamond" -> 80;
			case "netherite" -> 140;
			case "bow" -> 45;
			case "armor_iron" -> 50;
			case "armor_diamond" -> 110;
			case "potion" -> 25;
			case "turret" -> 90;
			case "venom" -> 120;
			case "carnage" -> 170;
			case "scorn" -> 220;
			case "hybrid" -> 300;
			default -> -1;
		};
		if (cost < 0) {
			sp.sendSystemMessage(Component.literal("§eТовары: food(15) potion(25) iron(35) gapple(40) bow(45) armor_iron(50) diamond(80) turret(90) armor_diamond(110) venom(120) netherite(140) carnage(170) scorn(220) hybrid(300)"));
			return 0;
		}
		if (bal < cost) {
			sp.sendSystemMessage(Component.literal("§cНедостаточно монет! Нужно §e" + cost + "§c, у тебя §f" + bal));
			return 0;
		}
		ss.coins.put(sp.getUUID(), bal - cost);
		ServerLevel arcade = sp.level();
		switch (key) {
			case "food" -> giveSafe(sp, new ItemStack(Items.COOKED_BEEF, 8));
			case "gapple" -> giveSafe(sp, new ItemStack(Items.GOLDEN_APPLE, 3));
			case "potion" -> sp.addEffect(new MobEffectInstance(MobEffects.INSTANT_HEALTH, 1, 1));
			case "iron" -> giveSafe(sp, new ItemStack(Items.IRON_SWORD));
			case "diamond" -> giveSafe(sp, new ItemStack(Items.DIAMOND_SWORD));
			case "netherite" -> giveSafe(sp, new ItemStack(Items.NETHERITE_SWORD));
			case "bow" -> { giveSafe(sp, new ItemStack(Items.BOW)); giveSafe(sp, new ItemStack(Items.ARROW, 32)); }
			case "armor_iron" -> {
				sp.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
				sp.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
				sp.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
				sp.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
			}
			case "armor_diamond" -> {
				sp.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
				sp.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
				sp.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
				sp.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
			}
			case "turret" -> giveSafe(sp, new ItemStack(ModItems.AUTO_TURRET_ITEM));
			case "venom" -> applyTempSiegeSymbiote(sp, 0, ss);
			case "carnage" -> applyTempSiegeSymbiote(sp, 1, ss);
			case "scorn" -> applyTempSiegeSymbiote(sp, 9, ss);
			case "hybrid" -> applyTempSiegeSymbiote(sp, 10, ss);
		}
		arcade.playSound(null, sp.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0f, 1.35f);
		sp.sendSystemMessage(Component.literal("§a[Магазин] §fКуплено §e" + key + "§7! Осталось монет: §6" + (bal - cost)));
		return 1;
	}

	/** Temporary match-only symbiote buffs (never saved to Fun/Full profile!). */
	private static void applyTempSiegeSymbiote(ServerPlayer sp, int variant, SiegeSession ss) {
		ss.tempSymbiote.put(sp.getUUID(), variant);
		sp.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 20 * 180, variant >= 9 ? 2 : 1));
		sp.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 20 * 180, variant >= 10 ? 1 : 0));
		sp.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 180, 1));
		sp.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * 180, 0));
		sp.sendSystemMessage(Component.literal("§d[СИМБИОТ НА МАТЧ] §fАктивирован временный усиленный режим (пропадёт после выхода из Осады!)."));
	}

	private static void spawnSiegeWave(ServerLevel arcade, SiegeSession ss) {
		ss.wave++;
		ss.inBreak = false;
		int count = 4 + ss.wave * 2;
		for (int i = 0; i < count; i++) {
			double ang = (Math.PI * 2.0 * i) / count;
			double sx = SIEGE_X + Math.cos(ang) * 16.0;
			double sz = Math.sin(ang) * 16.0;
			Mob mob;
			if (i % 5 == 0 && ss.wave >= 2) {
				mob = ModEntities.ZOMBIE_SCIENTIST.create(arcade, EntitySpawnReason.EVENT);
			} else if (i % 3 == 0) {
				mob = EntityTypes.SKELETON.create(arcade, EntitySpawnReason.EVENT);
			} else if (i % 4 == 0) {
				mob = EntityTypes.SPIDER.create(arcade, EntitySpawnReason.EVENT);
			} else {
				mob = EntityTypes.ZOMBIE.create(arcade, EntitySpawnReason.EVENT);
			}
			if (mob != null) {
				mob.addTag(TAG_MINIGAME_ENTITY);
				mob.setPos(sx, BASE_Y + 1.1, sz);
				arcade.addFreshEntity(mob);
				ss.activeEnemies.add(mob.getUUID());
			}
		}

		// Boss every 3rd wave!
		if (ss.wave % 3 == 0) {
			Mob boss;
			if (ss.wave == 3) boss = ModEntities.HYBRID_BOSS.create(arcade, EntitySpawnReason.EVENT);
			else if (ss.wave == 6) boss = ModEntities.MEGA_SCORN.create(arcade, EntitySpawnReason.EVENT);
			else boss = ModEntities.GRENDEL.create(arcade, EntitySpawnReason.EVENT);
			if (boss != null) {
				boss.addTag(TAG_MINIGAME_ENTITY);
				boss.setPos(SIEGE_X + 0.5, BASE_Y + 2.0, 15.0);
				arcade.addFreshEntity(boss);
				ss.activeEnemies.add(boss.getUUID());
			}
		}

		for (UUID uid : ss.players) {
			ServerPlayer sp = arcade.getServer().getPlayerList().getPlayer(uid);
			if (sp != null) {
				sp.sendSystemMessage(Component.literal("§c§l[ВОЛНА " + ss.wave + "] §fВрагов: §e" + ss.activeEnemies.size()
						+ (ss.wave % 3 == 0 ? " §4+ БОСС!" : "")));
				arcade.playSound(null, sp.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 1.4f, 0.9f);
			}
		}
	}

	private static void cleanupSiege(MinecraftServer server) {
		SiegeSession ss = activeSiege;
		if (ss == null) return;
		ServerLevel arcade = server.getLevel(GameModeManager.ARCADEDIM);
		if (arcade != null) {
			for (UUID eid : ss.activeEnemies) {
				Entity e = arcade.getEntity(eid);
				if (e != null) e.discard();
			}
		}
		for (UUID sid : new HashSet<>(ss.spectators)) {
			ServerPlayer spec = server.getPlayerList().getPlayer(sid);
			if (spec != null) restorePlayer(server, spec, null, 0, null, 0, false);
		}
		activeSiege = null;
	}

	private static void buildSiegeArena(ServerLevel arcade) {
		BlockPos marker = new BlockPos(SIEGE_X, BASE_Y - 1, 0);
		if (arcade.getBlockState(marker).is(Blocks.AMETHYST_BLOCK)) return;
		for (int dx = -22; dx <= 22; dx++) {
			for (int dz = -22; dz <= 22; dz++) {
				double d = Math.sqrt(dx * dx + dz * dz);
				if (d > 22.4) continue;
				for (int y = BASE_Y + 1; y <= BASE_Y + 9; y++) {
					arcade.setBlock(new BlockPos(SIEGE_X + dx, y, dz), Blocks.AIR.defaultBlockState(), 3);
				}
				boolean wall = d >= 20.5;
				arcade.setBlock(new BlockPos(SIEGE_X + dx, BASE_Y, dz),
						wall ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState()
								: (d < 4.0 ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.DEEPSLATE_TILES.defaultBlockState()), 3);
				if (wall) {
					for (int y = BASE_Y + 1; y <= BASE_Y + 5; y++) {
						arcade.setBlock(new BlockPos(SIEGE_X + dx, y, dz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
					}
					if ((dx + dz) % 5 == 0) {
						arcade.setBlock(new BlockPos(SIEGE_X + dx, BASE_Y + 6, dz), Blocks.LANTERN.defaultBlockState(), 3);
					}
				}
			}
		}
		arcade.setBlock(marker, Blocks.AMETHYST_BLOCK.defaultBlockState(), 3);
	}

	// =========================================================================
	// Master Tick Loop
	// =========================================================================

	private static void tick(MinecraftServer server) {
		ServerLevel arcade = server.getLevel(GameModeManager.ARCADEDIM);
		if (arcade == null) return;

		// 1. AI Duel tick
		if (activeDuel != null && !activeDuel.finished) {
			DuelSession ds = activeDuel;
			if (ds.countdown > 0) {
				ds.countdown--;
				if (ds.countdown % 20 == 0 || ds.countdown == 0) {
					for (UUID uid : ds.players) {
						ServerPlayer sp = server.getPlayerList().getPlayer(uid);
						if (sp != null) sp.sendOverlayMessage(Component.literal(ds.countdown == 0 ? "§a§lБОЙ!" : "§eСтарт дуэли через: §f" + (ds.countdown / 20 + 1)));
					}
				}
			} else {
				ds.elapsed++;
				if (ds.botId != null && arcade.getEntity(ds.botId) instanceof Mob bot && bot.isAlive()) {
					if (ds.botHealCharges > 0 && bot.getHealth() < bot.getMaxHealth() * 0.42f && ds.botSwapCd <= 0) {
						ds.botHealCharges--;
						ds.botSwapCd = 140;
						bot.heal(16.0f + ds.diffLevel * 6.0f);
						arcade.sendParticles(ParticleTypes.HEART, bot.getX(), bot.getY() + 2.0, bot.getZ(), 8, 0.3, 0.3, 0.3, 0.04);
					}
					if (ds.botSwapCd > 0) ds.botSwapCd--;
					for (UUID uid : ds.players) {
						ServerPlayer sp = server.getPlayerList().getPlayer(uid);
						if (sp != null && sp.isAlive()) {
							bot.setTarget(sp);
							if (ds.elapsed % 20 == 0) {
								sp.sendOverlayMessage(Component.literal("§6Дуэль [" + diffRu(ds.diffLevel) + "] §7| Враг: §c"
										+ Math.round(bot.getHealth()) + "/" + Math.round(bot.getMaxHealth()) + " HP"));
							}
						}
					}
				} else if (ds.elapsed > 40) {
					finishDuel(server, true);
				}
			}
		}

		// 2. Pig Race tick
		if (activeRace != null && !activeRace.finished) {
			RaceSession rs = activeRace;
			if (rs.countdown > 0) {
				rs.countdown--;
				if (rs.countdown % 20 == 0 || rs.countdown == 0) {
					for (RacerState r : rs.racers) {
						if (r.isBot) continue;
						ServerPlayer sp = server.getPlayerList().getPlayer(r.id);
						if (sp != null) sp.sendOverlayMessage(Component.literal(rs.countdown == 0 ? "§a§lСТАРТ!" : "§eСтарт гонки через: §f" + (rs.countdown / 20 + 1)));
					}
				}
			} else {
				rs.elapsed++;
				for (RacerState r : rs.racers) {
					if (r.finishTick >= 0) continue;
					Entity pig = r.pigId != null ? arcade.getEntity(r.pigId) : null;
					if (pig == null) continue;

					// Boost pad check (Emerald block directly below pig!)
					if (arcade.getBlockState(pig.blockPosition().below()).is(Blocks.EMERALD_BLOCK) && pig instanceof LivingEntity le) {
						le.addEffect(new MobEffectInstance(MobEffects.SPEED, 35, 3, false, false, false));
						if (rs.elapsed % 10 == 0) {
							arcade.sendParticles(ParticleTypes.HAPPY_VILLAGER, pig.getX(), pig.getY() + 0.5, pig.getZ(), 5, 0.3, 0.1, 0.3, 0.05);
						}
					}

					// Fall-back to last checkpoint if fallen below track
					if (pig.getY() < BASE_Y - 12) {
						pig.teleportTo(arcade, r.lastSafePos.x, r.lastSafePos.y, r.lastSafePos.z, Set.of(), pig.getYRot(), 0.0f, false);
						pig.setDeltaMovement(Vec3.ZERO);
					}

					// Ordered Checkpoint Gate validation (anti-shortcut!)
					int[] cp = RACE_CHECKPOINTS[r.nextCheckpoint];
					double cx = RACE_X + cp[0], cy = BASE_Y + cp[1], cz = cp[2];
					if (pig.position().distanceToSqr(cx, cy + 1.0, cz) <= 9.5 * 9.5) {
						r.lastSafePos = new Vec3(cx + 0.5, cy + 1.2, cz + 0.5);
						r.nextCheckpoint++;
						r.totalProgress++;
						if (r.nextCheckpoint >= RACE_CHECKPOINTS.length) {
							r.nextCheckpoint = 0;
							if (r.lap >= rs.totalLaps) {
								r.finishTick = rs.elapsed;
								finishRace(server, r);
								break;
							}
							r.lap++;
						}
					}

					// Simple smooth AI Pig Racer steering along checkpoints
					if (r.isBot && pig instanceof Mob botPig) {
						double spd = 1.15 + rs.diffLevel * 0.22;
						botPig.getNavigation().moveTo(cx + 0.5, cy + 1.0, cz + 0.5, spd);
						Vec3 to = new Vec3(cx + 0.5 - pig.getX(), 0.0, cz + 0.5 - pig.getZ());
						if (to.lengthSqr() > 0.25) {
							Vec3 d = to.normalize().scale(0.18 + rs.diffLevel * 0.055);
							pig.setDeltaMovement(d.x, pig.getDeltaMovement().y, d.z);
						}
					}
				}

				if (activeRace != null && rs.elapsed % 10 == 0) {
					List<RacerState> sorted = new ArrayList<>(rs.racers);
					sorted.sort(Comparator.comparingInt((RacerState a) -> -a.totalProgress)
							.thenComparingDouble(a -> {
								int[] cp = RACE_CHECKPOINTS[a.nextCheckpoint];
								Entity p = a.pigId != null ? arcade.getEntity(a.pigId) : null;
								return p == null ? 9999 : p.position().distanceToSqr(RACE_X + cp[0], BASE_Y + cp[1], cp[2]);
							}));
					for (int i = 0; i < sorted.size(); i++) {
						RacerState r = sorted.get(i);
						if (r.isBot) continue;
						ServerPlayer sp = server.getPlayerList().getPlayer(r.id);
						if (sp != null) {
							sp.sendOverlayMessage(Component.literal("§aКруг §f" + r.lap + "/" + rs.totalLaps
									+ " §7| Чекпоинт §f" + r.nextCheckpoint + "/" + RACE_CHECKPOINTS.length
									+ " §7| Место §e" + (i + 1) + "/" + sorted.size()));
						}
					}
				}
			}
		}

		// 3. Arena Siege tick
		if (activeSiege != null && !activeSiege.finished) {
			SiegeSession ss = activeSiege;
			ss.activeEnemies.removeIf(eid -> {
				Entity e = arcade.getEntity(eid);
				return e == null || !e.isAlive();
			});

			if (ss.inBreak) {
				ss.breakTicks--;
				if (ss.breakTicks % 20 == 0) {
					for (UUID uid : ss.players) {
						ServerPlayer sp = server.getPlayerList().getPlayer(uid);
						if (sp != null) {
							sp.sendOverlayMessage(Component.literal("§e[Магазин] §fВолна " + (ss.wave + 1) + " через §c"
									+ (ss.breakTicks / 20) + "с §7| Монеты: §6" + ss.coins.getOrDefault(uid, 0)));
						}
					}
				}
				if (ss.breakTicks <= 0) {
					spawnSiegeWave(arcade, ss);
				}
			} else if (ss.activeEnemies.isEmpty()) {
				ss.wavesCleared = ss.wave;
				ss.inBreak = true;
				ss.breakTicks = 400; // 20s shop break!
				for (UUID uid : ss.players) {
					ServerPlayer sp = server.getPlayerList().getPlayer(uid);
					if (sp != null) {
						int bonusCoins = 30 + ss.wave * 10;
						ss.coins.merge(uid, bonusCoins, Integer::sum);
						sp.sendSystemMessage(Component.literal("§a§l[ВОЛНА " + ss.wave + " ПРОЙДЕНА!] §e+" + bonusCoins + " монет §7| 20 сек на магазин: §f/arcade buy ..."));
					}
				}
			}
		}
	}

	private static void finishRace(MinecraftServer server, RacerState winner) {
		RaceSession rs = activeRace;
		if (rs == null || rs.finished) return;
		rs.finished = true;
		String winName = winner.isBot ? "ИИ-гонщик" : "Игрок";
		if (!winner.isBot) {
			ServerPlayer wp = server.getPlayerList().getPlayer(winner.id);
			if (wp != null) winName = wp.getName().getString();
		}
		for (RacerState r : new ArrayList<>(rs.racers)) {
			if (r.isBot) continue;
			ServerPlayer sp = server.getPlayerList().getPlayer(r.id);
			if (sp == null) continue;
			boolean won = r.id.equals(winner.id);
			sp.sendSystemMessage(Component.literal(won ? "§a§l[ФИНИШ — 1 МЕСТО!] §fТы выиграл гонку на свиньях!"
					: "§e[ФИНИШ] §fПобедитель: §a" + winName));
			restorePlayer(server, sp, null, 0, won ? Items.EMERALD : null, won ? 3 : 0, won);
		}
		cleanupRace(server);
	}

	// =========================================================================
	// Helpers
	// =========================================================================

	private static String normalizeMode(String raw) {
		String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
		return switch (s) {
			case "duel", "ai_duel", "pvp" -> "ai_duel";
			case "race", "pig_race", "pig" -> "pig_race";
			case "siege", "arena_siege", "waves" -> "arena_siege";
			default -> "tnt_run";
		};
	}

	private static String normalizeDiff(String raw) {
		String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
		return switch (s) {
			case "easy", "novice" -> "easy";
			case "hard", "veteran" -> "hard";
			case "extreme", "champion" -> "extreme";
			default -> "normal";
		};
	}

	private static int diffLevel(String d) {
		return switch (d) {
			case "easy" -> 1;
			case "hard" -> 3;
			case "extreme" -> 4;
			default -> 2;
		};
	}

	private static String diffRu(int level) {
		return switch (level) {
			case 1 -> "Новичок";
			case 3 -> "Ветеран";
			case 4 -> "Чемпион";
			default -> "Боец";
		};
	}

	private static Item resolveAllowlisted(String idStr) {
		String full = idStr.contains(":") ? idStr : "minecraft:" + idStr;
		if (!ModConfig.INSTANCE.arcadeItemPrices.containsKey(full)) return null;
		Identifier id = Identifier.tryParse(full);
		if (id == null) return null;
		return BuiltInRegistries.ITEM.getOptional(id).orElse(null);
	}

	private static int countPlainItem(ServerPlayer sp, Item item) {
		int c = 0;
		for (int i = 0; i < sp.getInventory().getContainerSize(); i++) {
			ItemStack st = sp.getInventory().getItem(i);
			if (st.is(item) && st.getComponentsPatch().isEmpty()) c += st.getCount();
		}
		return c;
	}

	private static void removePlainItem(ServerPlayer sp, Item item, int count) {
		int left = count;
		for (int i = 0; i < sp.getInventory().getContainerSize() && left > 0; i++) {
			ItemStack st = sp.getInventory().getItem(i);
			if (!st.is(item) || !st.getComponentsPatch().isEmpty()) continue;
			int take = Math.min(left, st.getCount());
			st.shrink(take);
			left -= take;
		}
	}
}

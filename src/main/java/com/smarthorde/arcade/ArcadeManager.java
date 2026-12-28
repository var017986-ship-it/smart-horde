package com.smarthorde.arcade;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.arcade.mode.ArcadeMode;
import com.smarthorde.arcade.mode.TntRunMode;
import com.smarthorde.config.ModConfig;
import com.smarthorde.network.ArcadeActionPayload;
import com.smarthorde.network.ArcadeStatePayload;
import com.smarthorde.system.GameModeManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Server-side facade for the arcade slice: wires the pure {@link ArcadeService} state machine and
 * {@link ServerEscrowAdapter} escrow to the isolated arena dimension, the menu network protocol
 * and the TNT Run mode tick. All menu prices, counts, availability, difficulty and results are
 * computed here on the server; client payload fields are treated as untrusted selections.
 */
public final class ArcadeManager {
	private static final String SOURCE_FUN = "fun";
	private static final String SOURCE_FULL = "full";
	private static final String MODE_ARCADE = "arcade";
	private static final String MODE_HUB = "hub";

	private static ArcadeManager INSTANCE;
	private static final Set<UUID> DISCONNECTING = new HashSet<>();
	private static final Deque<DeferredTask> DEFERRED = new ArrayDeque<>();

	private record DeferredTask(long dueTick, Runnable task) {}

	private record OriginContext(ArcadeSession.Origin origin, List<String> sources, String defaultSource) {}

	private final MinecraftServer server;
	private final WagerRules rules;
	private final ServerEscrowAdapter escrow;
	private final ArcadeService service;
	private final ArcadeArenaManager arenas;
	private final TntRunMode tntRun;

	private final Map<String, Long> prepareDeadlines = new HashMap<>();
	private final Map<String, String> lastLiveState = new HashMap<>();
	private final Map<String, String> lastNotifiedState = new HashMap<>();
	private long tickCounter = 0L;

	private ArcadeManager(MinecraftServer server, ServerLevel arcadeLevel) {
		this.server = server;
		this.rules = buildRules();
		this.escrow = new ServerEscrowAdapter(server, rules);
		Path storeDir = server.getWorldPath(LevelResource.DATA).resolve("smarthorde_arcade");
		this.service = new ArcadeService(new ArcadeSessionStore(storeDir), rules, escrow, System::currentTimeMillis);
		this.arenas = new ArcadeArenaManager(server, arcadeLevel);
		this.tntRun = new TntRunMode(server, arenas, service);
	}

	// ---------------------------------------------------------------- lifecycle / registration

	public static void init() {
		PayloadTypeRegistry.serverboundPlay().register(ArcadeActionPayload.TYPE, ArcadeActionPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ArcadeStatePayload.TYPE, ArcadeStatePayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(ArcadeActionPayload.TYPE, (payload, ctx) -> {
			ServerPlayer sp = ctx.player();
			ctx.server().execute(() -> handleAction(ctx.server(), sp, payload));
		});

		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			if (!ModConfig.INSTANCE.enableArcade) {
				SmartHordeMod.LOGGER.info("[Arcade] Disabled in config; skipping startup.");
				return;
			}
			ServerLevel arcade = server.getLevel(GameModeManager.ARCADEDIM);
			if (arcade == null) {
				SmartHordeMod.LOGGER.error("[Arcade] Dimension smarthorde:arcade is missing; arcade disabled this session.");
				return;
			}
			try {
				ArcadeManager manager = new ArcadeManager(server, arcade);
				INSTANCE = manager;
				manager.service.recoverOnStartup();
				manager.service.retryPending();
				SmartHordeMod.LOGGER.info("[Arcade] Started; unfinished sessions after recovery: {}",
						manager.service.store().unfinished().size());
			} catch (Exception e) {
				INSTANCE = null;
				SmartHordeMod.LOGGER.error("[Arcade] Failed to initialize arcade", e);
			}
		});

		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			ArcadeManager manager = INSTANCE;
			if (manager != null && manager.server == server) {
				manager.onServerStopping();
			}
		});

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			ArcadeManager manager = INSTANCE;
			if (manager != null && manager.server == server) {
				manager.onTick();
			}
		});
	}

	/** Called from the mod's SERVER_STOPPED cleanup, before GameModeManager.clear. */
	public static void clear() {
		ArcadeManager manager = INSTANCE;
		if (manager != null) {
			try {
				manager.arenas.clear();
				manager.tntRun.clear();
				manager.prepareDeadlines.clear();
				manager.lastLiveState.clear();
				manager.lastNotifiedState.clear();
			} catch (Exception e) {
				SmartHordeMod.LOGGER.warn("[Arcade] Error during clear", e);
			}
		}
		INSTANCE = null;
		DISCONNECTING.clear();
		DEFERRED.clear();
	}

	private void onServerStopping() {
		try {
			service.onServerStopping();
		} catch (Exception e) {
			SmartHordeMod.LOGGER.error("[Arcade] Error while stopping sessions", e);
		}
		// Try to finish any deferred exit teleports while players are still online so nobody is
		// saved standing in the temporary arcade dimension after a clean shutdown.
		while (!DEFERRED.isEmpty()) {
			DeferredTask task = DEFERRED.pollFirst();
			try {
				task.task().run();
			} catch (Exception e) {
				SmartHordeMod.LOGGER.warn("[Arcade] Deferred stop task failed", e);
			}
		}
	}

	// ---------------------------------------------------------------- helpers

	private static void send(ServerPlayer sp, ArcadeStatePayload payload) {
		if (sp == null) return;
		try {
			if (ServerPlayNetworking.canSend(sp, ArcadeStatePayload.TYPE)) {
				ServerPlayNetworking.send(sp, payload);
			}
		} catch (Exception e) {
			SmartHordeMod.LOGGER.warn("[Arcade] Failed to send arcade state to {}", sp.getUUID(), e);
		}
	}

	private static String normalizeItemId(String raw) {
		if (raw == null) return null;
		String s = raw.trim().toLowerCase();
		if (s.isEmpty()) return null;
		if (!s.contains(":")) s = "minecraft:" + s;
		try {
			Identifier id = Identifier.tryParse(s);
			return id == null ? null : id.toString();
		} catch (Exception e) {
			return null;
		}
	}

	private static Item itemById(String id) {
		if (id == null) return null;
		try {
			Identifier key = Identifier.tryParse(id);
			if (key == null) return null;
			return BuiltInRegistries.ITEM.getValue(key);
		} catch (Exception e) {
			return null;
		}
	}

	private static WagerRules buildRules() {
		Map<String, WagerRules.CatalogEntry> entries = new LinkedHashMap<>();
		Map<String, Integer> prices = ModConfig.INSTANCE.arcadeItemPrices;
		int capConfig = Math.max(1, ModConfig.INSTANCE.arcadeMaxOfferCount);
		if (prices != null) {
			for (Map.Entry<String, Integer> e : prices.entrySet()) {
				String id = normalizeItemId(e.getKey());
				if (id == null || e.getValue() == null || e.getValue() <= 0) continue;
				Item item = itemById(id);
				if (item == null) continue;
				int stackSize = Math.max(1, new ItemStack(item).getMaxStackSize());
				int cap = Math.min(capConfig, stackSize);
				entries.put(id, new WagerRules.CatalogEntry(id, e.getValue(), cap));
			}
		}
		if (entries.isEmpty()) {
			// Keep the menu usable even if a hand-edited config dropped every valid entry.
			for (Map.Entry<String, Integer> e : ModConfig.defaultArcadeItemPrices().entrySet()) {
				String id = normalizeItemId(e.getKey());
				Item item = itemById(id);
				if (id == null || item == null) continue;
				int stackSize = Math.max(1, new ItemStack(item).getMaxStackSize());
				entries.put(id, new WagerRules.CatalogEntry(id, e.getValue(), Math.min(capConfig, stackSize)));
			}
		}
		return new WagerRules(entries);
	}

	private static boolean isSourceModeId(String source) {
		return SOURCE_FUN.equals(source) || SOURCE_FULL.equals(source);
	}

	private OriginContext contextFor(ServerPlayer sp) {
		GameModeManager.Mode levelMode = GameModeManager.getMode(sp.level());
		if (levelMode == GameModeManager.Mode.HUB) {
			List<String> sources = new ArrayList<>();
			if (Files.exists(GameModeManager.profileNbtPath(server, sp.getUUID(), GameModeManager.Mode.FUN))) {
				sources.add(SOURCE_FUN);
			}
			if (Files.exists(GameModeManager.profileNbtPath(server, sp.getUUID(), GameModeManager.Mode.FULL))) {
				sources.add(SOURCE_FULL);
			}
			return new OriginContext(ArcadeSession.Origin.HUB, List.copyOf(sources),
					sources.isEmpty() ? "" : sources.get(0));
		}
		if (levelMode == GameModeManager.Mode.FUN || levelMode == GameModeManager.Mode.FULL) {
			return new OriginContext(ArcadeSession.Origin.LIVE, List.of(levelMode.id), levelMode.id);
		}
		return null;
	}

	private ServerPlayer playerOf(ArcadeSession s) {
		try {
			ServerPlayer sp = server.getPlayerList().getPlayer(UUID.fromString(s.playerId()));
			if (sp == null || sp.hasDisconnected() || sp.isRemoved()) return null;
			return sp;
		} catch (Exception e) {
			return null;
		}
	}

	private static boolean samePlayer(ArcadeSession s, ServerPlayer sp) {
		return s != null && sp != null && s.playerId().equals(sp.getUUID().toString());
	}

	private ArcadeSession resolveOwnedSession(ServerPlayer sp, String sessionId) {
		String playerId = sp.getUUID().toString();
		if (sessionId != null && !sessionId.isBlank()) {
			Optional<ArcadeSession> opt = service.store().get(sessionId);
			if (opt.isPresent() && opt.get().playerId().equals(playerId)) return opt.get();
			return null;
		}
		List<ArcadeSession> unfinished = service.store().unfinishedForPlayer(playerId);
		return unfinished.isEmpty() ? null : unfinished.get(0);
	}

	private long prepareTimeoutTicks() {
		int seconds = Math.max(5, Math.min(3600, ModConfig.INSTANCE.arcadePrepareTimeoutSeconds));
		return seconds * 20L;
	}

	// ---------------------------------------------------------------- payload builders

	private String requiredPreview(ArcadeSession.Origin origin, String source, UUID uuid,
			String wagerId, int wagerCount, String prizeId, int prizeCount) {
		if (origin == null || source == null || source.isBlank()) return "";
		if (!rules.isAllowed(wagerId) || !rules.isAllowed(prizeId)) return "";
		if (wagerCount <= 0 || prizeCount <= 0) return "";
		int available = escrow.availablePlain(origin, source, uuid, wagerId);
		boolean customOnly = available == 0 && escrow.hasCustomOfType(origin, source, uuid, wagerId);
		WagerRules.Decision d = rules.validate(
				new WagerRules.WagerStack(wagerId, Math.max(0, available), customOnly),
				wagerCount, prizeId, prizeCount);
		if (d.accepted() && d.requiredDifficulty() != null) return d.requiredDifficulty().id;
		return "";
	}

	private ArcadeStatePayload buildMenu(ServerPlayer sp, OriginContext ctx, String requestedSource,
			String wagerId, int wagerCount, String prizeId, int prizeCount, String difficulty, String messageKey) {
		String source = requestedSource != null && ctx.sources().contains(requestedSource)
				? requestedSource : ctx.defaultSource();
		UUID uuid = sp.getUUID();
		List<ArcadeStatePayload.Offer> wagers = new ArrayList<>();
		for (WagerRules.CatalogEntry e : rules.catalog().values()) {
			Item item = itemById(e.itemId());
			if (item == null) continue;
			int avail = source.isBlank() ? 0 : escrow.availablePlain(ctx.origin(), source, uuid, e.itemId());
			wagers.add(new ArcadeStatePayload.Offer(e.itemId(), item.getDescriptionId(), e.price(), e.maxCount(),
					Math.max(0, avail)));
		}
		List<ArcadeStatePayload.Offer> prizes = new ArrayList<>();
		for (WagerRules.CatalogEntry e : rules.catalog().values()) {
			Item item = itemById(e.itemId());
			if (item == null) continue;
			prizes.add(new ArcadeStatePayload.Offer(e.itemId(), item.getDescriptionId(), e.price(), e.maxCount(),
					e.maxCount()));
		}

		String wId = wagerId == null ? "" : wagerId;
		String pId = prizeId == null ? "" : prizeId;
		int wCount = wagerCount;
		int pCount = prizeCount;
		if (wId.isBlank() || !rules.isAllowed(wId)) {
			wId = "";
			for (ArcadeStatePayload.Offer o : wagers) {
				if (o.available() > 0) {
					wId = o.id();
					break;
				}
			}
			if (wId.isBlank() && !wagers.isEmpty()) wId = wagers.get(0).id();
			wCount = 1;
		}
		if (wCount <= 0) wCount = 1;
		if (pId.isBlank() || !rules.isAllowed(pId)) {
			pId = prizes.isEmpty() ? "" : prizes.get(0).id();
			pCount = 1;
		}
		if (pCount <= 0) pCount = 1;

		String req = requiredPreview(ctx.origin(), source, uuid, wId, wCount, pId, pCount);
		String diff = difficulty == null ? "" : difficulty;
		if (diff.isBlank() || WagerRules.Difficulty.byId(diff) == null) {
			diff = req.isBlank() ? WagerRules.Difficulty.EASY.id : req;
		}
		return new ArcadeStatePayload(
				"menu", "", ArcadeService.MODE_TNT_RUN, source,
				wId, wCount, pId, pCount, diff, req,
				messageKey == null ? "" : messageKey,
				0, 0, 0,
				List.copyOf(wagers), List.copyOf(prizes), ctx.sources());
	}

	private ArcadeStatePayload preparedPayload(ArcadeSession s, String messageKey) {
		long now = server.overworld().getGameTime();
		long deadline = prepareDeadlines.getOrDefault(s.id(), now);
		int leftSeconds = (int) Math.max(0L, (deadline - now + 19L) / 20L);
		String req = "";
		if (s.wagerPrice() > 0 && s.prizePrice() > 0) {
			WagerRules.Difficulty required = WagerRules.requiredDifficulty(s.wagerPrice(), s.prizePrice());
			if (required != null) req = required.id;
		}
		return new ArcadeStatePayload(
				"prepared", s.id(), s.mode(), s.sourceMode(),
				s.wagerItemId(), s.wagerCount(), s.prizeItemId(), s.prizeCount(),
				s.difficulty(), req, messageKey == null ? "" : messageKey,
				0, 0, leftSeconds, List.of(), List.of(), List.of(s.sourceMode()));
	}

	private ArcadeStatePayload waitingPayload(ArcadeSession s) {
		int countdown = tntRun.countdownSeconds(s.id());
		return new ArcadeStatePayload(
				"waiting", s.id(), s.mode(), s.sourceMode(),
				s.wagerItemId(), s.wagerCount(), s.prizeItemId(), s.prizeCount(),
				s.difficulty(), "", "", countdown, 0, 0, List.of(), List.of(), List.of(s.sourceMode()));
	}

	private ArcadeStatePayload runningPayload(ArcadeSession s) {
		int timeLeft = tntRun.timeLeftSeconds(s.id());
		return new ArcadeStatePayload(
				"running", s.id(), s.mode(), s.sourceMode(),
				s.wagerItemId(), s.wagerCount(), s.prizeItemId(), s.prizeCount(),
				s.difficulty(), "", "", 0, timeLeft, 0, List.of(), List.of(), List.of(s.sourceMode()));
	}

	private ArcadeStatePayload resultPayload(ArcadeSession s, String messageKey) {
		return new ArcadeStatePayload(
				"result", s.id(), s.mode(), s.sourceMode(),
				s.wagerItemId(), s.wagerCount(), s.prizeItemId(), s.prizeCount(),
				s.difficulty(), "", messageKey == null ? "" : messageKey,
				0, 0, 0, List.of(), List.of(), List.of(s.sourceMode()));
	}

	private static String resultMessageKey(ArcadeSession s) {
		if (s.result() == null) return "arcade.result.cancelled";
		return switch (s.result()) {
			case WIN -> "arcade.result.win";
			case LOSS -> "arcade.result.loss";
			case DRAW -> "arcade.result.draw";
			case CANCELLED -> "arcade.result.cancelled";
		};
	}

	// ---------------------------------------------------------------- public hooks (GameModeManager)

	public static boolean hasUnfinishedSession(MinecraftServer server, UUID uuid) {
		ArcadeManager manager = INSTANCE;
		if (manager == null || manager.server != server || uuid == null) return false;
		return !manager.service.store().unfinishedForPlayer(uuid.toString()).isEmpty();
	}

	public static boolean isDisconnecting(UUID uuid) {
		return uuid != null && DISCONNECTING.contains(uuid);
	}

	public static void scheduleDeferred(UUID uuid, Runnable task) {
		ArcadeManager manager = INSTANCE;
		long now = manager != null ? manager.server.overworld().getGameTime() : 0L;
		DEFERRED.addLast(new DeferredTask(now + 1L, task));
	}

	public static void openMenuRequest(MinecraftServer server, ServerPlayer sp) {
		ArcadeManager manager = INSTANCE;
		if (manager == null || manager.server != server) {
			send(sp, ArcadeStatePayload.empty("menu", "arcade.reject.unavailable"));
			return;
		}
		if (!ModConfig.INSTANCE.enableArcade) {
			send(sp, ArcadeStatePayload.empty("menu", "arcade.reject.disabled"));
			return;
		}
		manager.handleOpenMenu(sp, null);
	}

	public static void onPlayerJoin(MinecraftServer server, ServerPlayer sp) {
		DISCONNECTING.remove(sp.getUUID());
		ArcadeManager manager = INSTANCE;
		if (manager == null || manager.server != server) return;
		manager.handleJoin(sp);
	}

	public static void onPlayerDisconnect(MinecraftServer server, ServerPlayer sp) {
		ArcadeManager manager = INSTANCE;
		if (manager == null || manager.server != server) return;
		manager.handleDisconnect(sp);
	}

	public static void onPlayerRespawn(MinecraftServer server, ServerPlayer oldPlayer, ServerPlayer newPlayer) {
		ArcadeManager manager = INSTANCE;
		if (manager == null || manager.server != server || newPlayer == null) return;
		manager.handleRespawn(oldPlayer, newPlayer);
	}

	public static boolean beforeModeSwitch(MinecraftServer server, ServerPlayer sp, GameModeManager.Mode target) {
		ArcadeManager manager = INSTANCE;
		if (manager == null || manager.server != server) return true;
		if (!ModConfig.INSTANCE.enableArcade) return true;
		return manager.handleBeforeModeSwitch(sp, target);
	}

	// ---------------------------------------------------------------- join / disconnect / respawn / switch

	private void handleJoin(ServerPlayer sp) {
		String playerId = sp.getUUID().toString();
		UUID uuid = sp.getUUID();
		List<ArcadeSession> before = service.store().unfinishedForPlayer(playerId);
		List<String> beforeIds = new ArrayList<>();
		for (ArcadeSession s : before) beforeIds.add(s.id());

		try {
			service.onPlayerJoin(playerId);
		} catch (Exception e) {
			SmartHordeMod.LOGGER.error("[Arcade] Join recovery failed for {}", uuid, e);
		}

		// Clean transient runtimes of sessions that are no longer live, and report the outcome.
		for (String id : beforeIds) {
			ArcadeSession cur = service.store().get(id).orElse(null);
			if (cur == null) continue;
			ArcadeSession.State state = cur.state();
			if (state == ArcadeSession.State.PREPARED) {
				// Snapshot restore still pending; keep runtime for timeout/retry; report pending.
				send(sp, resultPayload(cur, "arcade.result.restoring"));
				continue;
			}
			if (state != ArcadeSession.State.WAGER_RESERVED && state != ArcadeSession.State.RUNNING) {
				tntRun.cleanup(cur);
				prepareDeadlines.remove(id);
				lastLiveState.remove(id);
			}
			notifyResultState(cur, true);
		}

		List<ArcadeSession> remaining = service.store().unfinishedForPlayer(playerId);
		boolean blockingPending = false;
		for (ArcadeSession s : remaining) {
			if (s.state() == ArcadeSession.State.PREPARED || s.state() == ArcadeSession.State.WAGER_RESERVED
					|| s.state() == ArcadeSession.State.RUNNING) {
				blockingPending = true;
			}
		}
		if (!blockingPending) {
			if (GameModeManager.isArcade(sp.level())) {
				scheduleFallbackExit(uuid);
			} else if (MODE_ARCADE.equals(GameModeManager.getCurrentModeId(server, uuid))) {
				// Saved currentMode still "arcade" but player is not in the arcade level and has no
				// active session: route them to the Hub via the regular join flow.
				GameModeManager.setCurrentModeId(server, uuid, GameModeManager.Mode.HUB);
			}
		} else if (remaining.isEmpty() && GameModeManager.isArcade(sp.level())) {
			scheduleFallbackExit(uuid);
		}
	}

	private void scheduleFallbackExit(UUID uuid) {
		scheduleDeferred(uuid, () -> {
			ServerPlayer p = server.getPlayerList().getPlayer(uuid);
			if (p == null || p.hasDisconnected() || p.isRemoved()) return;
			if (!GameModeManager.isArcade(p.level())) return;
			if (!service.store().unfinishedForPlayer(uuid.toString()).isEmpty()) return;
			String cm = GameModeManager.getCurrentModeId(server, uuid);
			if (MODE_HUB.equals(cm)) {
				GameModeManager.returnToHubFromArcade(server, p);
			} else if (isSourceModeId(cm)) {
				GameModeManager.Mode target = GameModeManager.Mode.byId(cm);
				GameModeManager.switchMode(server, p, target, false);
			} else {
				GameModeManager.setCurrentModeId(server, uuid, GameModeManager.Mode.HUB);
				GameModeManager.returnToHubFromArcade(server, p);
			}
		});
	}

	private void handleDisconnect(ServerPlayer sp) {
		UUID uuid = sp.getUUID();
		String playerId = uuid.toString();
		List<ArcadeSession> before = service.store().unfinishedForPlayer(playerId);
		List<String> ids = new ArrayList<>();
		for (ArcadeSession s : before) ids.add(s.id());
		DISCONNECTING.add(uuid);
		try {
			service.onPlayerDisconnect(playerId);
		} catch (Exception e) {
			SmartHordeMod.LOGGER.error("[Arcade] Disconnect handling failed for {}", uuid, e);
		} finally {
			DISCONNECTING.remove(uuid);
		}
		for (String id : ids) {
			ArcadeSession cur = service.store().get(id).orElse(null);
			if (cur == null) {
				// Session vanished (should not happen); clean any runtime defensively.
				continue;
			}
			ArcadeSession.State state = cur.state();
			if (state != ArcadeSession.State.PREPARED) {
				tntRun.cleanup(cur);
				prepareDeadlines.remove(id);
				lastLiveState.remove(id);
			}
		}
		// Any pending DELAYED exit for this player is harmless (guards check online/level).
	}

	private void handleRespawn(ServerPlayer oldPlayer, ServerPlayer newPlayer) {
		UUID uuid = newPlayer.getUUID();
		String playerId = uuid.toString();
		List<ArcadeSession> before = service.store().unfinishedForPlayer(playerId);
		for (ArcadeSession s : before) {
			try {
				switch (s.state()) {
					case PREPARED -> {
						if (service.cancelPrepared(s.id())) {
							tntRun.cleanup(s);
							prepareDeadlines.remove(s.id());
						}
					}
					case WAGER_RESERVED -> {
						tntRun.forceResult(s, ArcadeSession.Result.CANCELLED);
						service.finishWithResult(s.id(), ArcadeSession.Result.CANCELLED);
						tntRun.cleanup(s);
						prepareDeadlines.remove(s.id());
					}
					case RUNNING -> {
						tntRun.forceResult(s, ArcadeSession.Result.LOSS);
						service.finishWithResult(s.id(), ArcadeSession.Result.LOSS);
						tntRun.cleanup(s);
						prepareDeadlines.remove(s.id());
					}
					case RESULT_RECORDED, PROFILE_RESTORED -> service.settle(s.id());
					default -> {}
				}
			} catch (Exception e) {
				SmartHordeMod.LOGGER.error("[Arcade] Respawn handling failed for session {}", s.id(), e);
			}
		}
		boolean unfinished = !service.store().unfinishedForPlayer(playerId).isEmpty();
		if (!unfinished) {
			scheduleFallbackExit(uuid);
		} else {
			for (ArcadeSession s : service.store().unfinishedForPlayer(playerId)) {
				notifyResultState(s, true);
			}
		}
	}

	private boolean handleBeforeModeSwitch(ServerPlayer sp, GameModeManager.Mode target) {
		if (target == GameModeManager.Mode.ARCADE) return false;
		String playerId = sp.getUUID().toString();
		List<ArcadeSession> before = service.store().unfinishedForPlayer(playerId);
		for (ArcadeSession s : before) {
			try {
				switch (s.state()) {
					case PREPARED -> {
						if (!service.cancelPrepared(s.id())) return false;
						tntRun.cleanup(s);
						prepareDeadlines.remove(s.id());
					}
					case WAGER_RESERVED -> {
						tntRun.forceResult(s, ArcadeSession.Result.CANCELLED);
						service.finishWithResult(s.id(), ArcadeSession.Result.CANCELLED);
						tntRun.cleanup(s);
						prepareDeadlines.remove(s.id());
					}
					case RUNNING -> {
						tntRun.forceResult(s, ArcadeSession.Result.LOSS);
						service.finishWithResult(s.id(), ArcadeSession.Result.LOSS);
						tntRun.cleanup(s);
						prepareDeadlines.remove(s.id());
					}
					case RESULT_RECORDED -> service.settle(s.id());
					default -> {}
				}
			} catch (Exception e) {
				SmartHordeMod.LOGGER.error("[Arcade] Mode-switch handling failed for session {}", s.id(), e);
			}
		}
		for (ArcadeSession s : service.store().unfinishedForPlayer(playerId)) {
			// Pending prize payouts may stay unfinished across a mode switch; anything whose
			// profile restoration is still incomplete must finish first.
			if (s.state() == ArcadeSession.State.PROFILE_RESTORED) continue;
			return false;
		}
		lastLiveState.keySet().removeIf(id -> service.store().get(id).map(ArcadeSession::isTerminal).orElse(true));
		return true;
	}

	// ---------------------------------------------------------------- network actions

	private static void handleAction(MinecraftServer server, ServerPlayer sp, ArcadeActionPayload payload) {
		ArcadeManager manager = INSTANCE;
		if (manager == null || manager.server != server) return;
		if (sp == null || sp.hasDisconnected() || sp.isRemoved()) return;
		if (!ModConfig.INSTANCE.enableArcade) {
			send(sp, ArcadeStatePayload.empty("menu", "arcade.reject.disabled"));
			return;
		}
		ArcadeActionPayload.Action action = payload == null ? null : payload.actionType();
		if (action == null) {
			send(sp, ArcadeStatePayload.empty("reject", "arcade.reject.unknown_action"));
			return;
		}
		try {
			switch (action) {
				case OPEN_MENU -> manager.handleOpenMenu(sp, payload);
				case PREPARE_SOLO -> manager.handlePrepare(sp, payload);
				case CONFIRM -> manager.handleConfirm(sp, payload);
				case CANCEL -> manager.handleCancel(sp, payload);
				case LEAVE -> manager.handleLeave(sp, payload);
			}
		} catch (Exception e) {
			SmartHordeMod.LOGGER.error("[Arcade] Action {} failed for {}", action, sp.getUUID(), e);
			send(sp, ArcadeStatePayload.empty("reject", "arcade.reject.internal"));
		}
	}

	private void handleOpenMenu(ServerPlayer sp, ArcadeActionPayload selection) {
		String playerId = sp.getUUID().toString();
		List<ArcadeSession> unfinished = service.store().unfinishedForPlayer(playerId);
		if (!unfinished.isEmpty()) {
			ArcadeSession s = unfinished.get(0);
			switch (s.state()) {
				case PREPARED -> send(sp, preparedPayload(s, ""));
				case WAGER_RESERVED -> send(sp, waitingPayload(s));
				case RUNNING -> send(sp, runningPayload(s));
				default -> notifyResultState(s, true);
			}
			return;
		}
		if (GameModeManager.isArcade(sp.level())) {
			send(sp, ArcadeStatePayload.empty("menu", "arcade.reject.in_arcade"));
			return;
		}
		OriginContext ctx = contextFor(sp);
		if (ctx == null) {
			send(sp, ArcadeStatePayload.empty("menu", "arcade.reject.unavailable"));
			return;
		}
		if (ctx.sources().isEmpty()) {
			send(sp, ArcadeStatePayload.empty("menu", "arcade.reject.no_source"));
			return;
		}
		if (selection == null) {
			send(sp, buildMenu(sp, ctx, "", "", 0, "", 0, "", ""));
		} else {
			send(sp, buildMenu(sp, ctx, selection.sourceMode(),
					selection.wagerId(), selection.wagerCount(), selection.prizeId(), selection.prizeCount(),
					selection.difficulty(), ""));
		}
	}

	private void showMenuOrMessage(ServerPlayer sp, String messageKey) {
		OriginContext ctx = contextFor(sp);
		if (ctx != null && !ctx.sources().isEmpty() && !GameModeManager.isArcade(sp.level())) {
			send(sp, buildMenu(sp, ctx, "", "", 0, "", 0, "", messageKey));
		} else {
			send(sp, ArcadeStatePayload.empty("menu", messageKey));
		}
	}

	private void handlePrepare(ServerPlayer sp, ArcadeActionPayload p) {
		String playerId = sp.getUUID().toString();
		if (!service.store().unfinishedForPlayer(playerId).isEmpty()) {
			send(sp, ArcadeStatePayload.empty("reject", "arcade.reject.session_exists"));
			return;
		}
		OriginContext ctx = contextFor(sp);
		if (ctx == null || ctx.sources().isEmpty()) {
			send(sp, ArcadeStatePayload.empty("menu", ctx == null ? "arcade.reject.unavailable" : "arcade.reject.no_source"));
			return;
		}
		String source = p.sourceMode() == null ? "" : p.sourceMode();
		if (source.isBlank()) source = ctx.defaultSource();
		if (!ctx.sources().contains(source)) {
			send(sp, buildMenu(sp, ctx, ctx.defaultSource(), p.wagerId(), p.wagerCount(), p.prizeId(), p.prizeCount(),
					p.difficulty(), "arcade.reject.source_unavailable"));
			return;
		}
		ArcadeMode.Id modeId = ArcadeMode.Id.byId(p.mode());
		if (modeId != ArcadeMode.Id.TNT_RUN) {
			send(sp, buildMenu(sp, ctx, source, p.wagerId(), p.wagerCount(), p.prizeId(), p.prizeCount(),
					p.difficulty(), "arcade.reject.mode"));
			return;
		}
		WagerRules.Difficulty chosen = WagerRules.Difficulty.byId(p.difficulty());
		if (chosen == null) {
			send(sp, buildMenu(sp, ctx, source, p.wagerId(), p.wagerCount(), p.prizeId(), p.prizeCount(),
					"", "arcade.reject.difficulty_too_low"));
			return;
		}
		if (!arenas.hasFreeSlot()) {
			send(sp, buildMenu(sp, ctx, source, p.wagerId(), p.wagerCount(), p.prizeId(), p.prizeCount(),
					p.difficulty(), "arcade.reject.arena_full"));
			return;
		}

		String wagerId = p.wagerId() == null ? "" : p.wagerId();
		String prizeId = p.prizeId() == null ? "" : p.prizeId();
		int available = escrow.availablePlain(ctx.origin(), source, sp.getUUID(), wagerId);
		boolean customOnly = available == 0 && escrow.hasCustomOfType(ctx.origin(), source, sp.getUUID(), wagerId);
		WagerRules.WagerStack stack = new WagerRules.WagerStack(wagerId, Math.max(0, available), customOnly);

		ArcadeService.PrepareResult result = service.prepare(
				playerId, modeId.id, ctx.origin(), source, stack, p.wagerCount(),
				prizeId, p.prizeCount(), chosen);
		if (!result.accepted()) {
			send(sp, buildMenu(sp, ctx, source, wagerId, p.wagerCount(), prizeId, p.prizeCount(),
					p.difficulty(), result.reasonKey()));
			return;
		}
		ArcadeSession session = result.session();
		tntRun.prepare(session);
		if (!tntRun.isPrepared(session.id())) {
			service.cancelPrepared(session.id());
			tntRun.cleanup(session);
			send(sp, buildMenu(sp, ctx, source, wagerId, p.wagerCount(), prizeId, p.prizeCount(),
					p.difficulty(), "arcade.reject.arena_full"));
			return;
		}
		ArcadeSession stored = service.store().get(session.id()).orElse(session);
		prepareDeadlines.put(stored.id(), server.overworld().getGameTime() + prepareTimeoutTicks());
		send(sp, preparedPayload(stored, ""));
	}

	private void handleConfirm(ServerPlayer sp, ArcadeActionPayload p) {
		ArcadeSession s = resolveOwnedSession(sp, p.sessionId());
		if (s == null) {
			send(sp, ArcadeStatePayload.empty("reject", "arcade.reject.session_missing"));
			return;
		}
		if (s.state() == ArcadeSession.State.WAGER_RESERVED && tntRun.isPrepared(s.id())
				&& GameModeManager.isArcade(sp.level())) {
			send(sp, waitingPayload(s));
			return;
		}
		if (s.state() != ArcadeSession.State.PREPARED) {
			String key = s.state() == ArcadeSession.State.CANCELLED
					? "arcade.reject.cancelled" : "arcade.reject.already_finished";
			send(sp, ArcadeStatePayload.empty("reject", key));
			return;
		}

		GameModeManager.Mode levelMode = GameModeManager.getMode(sp.level());
		boolean contextOk;
		if (s.origin() == ArcadeSession.Origin.HUB) {
			contextOk = levelMode == GameModeManager.Mode.HUB;
		} else {
			contextOk = (levelMode == GameModeManager.Mode.FUN || levelMode == GameModeManager.Mode.FULL)
					&& levelMode.id.equals(s.sourceMode());
		}
		if (!contextOk) {
			if (service.cancelPrepared(s.id())) {
				tntRun.cleanup(s);
				prepareDeadlines.remove(s.id());
			}
			showMenuOrMessage(sp, "arcade.reject.source_unavailable");
			return;
		}
		if (!tntRun.isPrepared(s.id())) {
			if (service.cancelPrepared(s.id())) {
				tntRun.cleanup(s);
				prepareDeadlines.remove(s.id());
			}
			showMenuOrMessage(sp, "arcade.reject.arena_missing");
			return;
		}

		ArcadeService.ConfirmResult result = service.confirm(s.id());
		if (!result.accepted()) {
			ArcadeSession cur = service.store().get(s.id()).orElse(s);
			if (cur.state() == ArcadeSession.State.CANCELLED || cur.state() == ArcadeSession.State.PREPARED) {
				tntRun.cleanup(s);
				prepareDeadlines.remove(s.id());
			}
			showMenuOrMessage(sp, result.reasonKey());
			return;
		}
		ArcadeSession confirmed = result.session();
		int slot = confirmed.arenaSlot() >= 0 ? confirmed.arenaSlot() : tntRun.slotOf(confirmed.id());
		if (slot < 0 || !tntRun.isPrepared(confirmed.id())) {
			service.finishWithResult(confirmed.id(), ArcadeSession.Result.CANCELLED);
			tntRun.cleanup(confirmed);
			prepareDeadlines.remove(confirmed.id());
			showMenuOrMessage(sp, "arcade.reject.arena_missing");
			return;
		}

		UUID sessionUuid = UUID.fromString(confirmed.id());
		arenas.ensurePadBuilt(sessionUuid, slot);
		prepareDeadlines.remove(confirmed.id());
		lastLiveState.put(confirmed.id(), confirmed.state().name());

		double wx = ArcadeArenaLayout.waitingSpawnX(slot) + 0.5;
		double wy = ArcadeArenaLayout.WAITING_PAD_Y + 1.0;
		double wz = ArcadeArenaLayout.waitingSpawnZ(slot) + 0.5;
		GameModeManager.beginArcade(sp, wx, wy, wz, confirmed.origin() == ArcadeSession.Origin.LIVE);
		send(sp, waitingPayload(confirmed));
	}

	private void handleCancel(ServerPlayer sp, ArcadeActionPayload p) {
		ArcadeSession s = resolveOwnedSession(sp, p.sessionId());
		if (s == null) {
			send(sp, ArcadeStatePayload.empty("reject", "arcade.reject.session_missing"));
			return;
		}
		if (s.state() == ArcadeSession.State.CANCELLED) {
			send(sp, resultPayload(s, "arcade.result.cancelled"));
			return;
		}
		if (s.state() != ArcadeSession.State.PREPARED) {
			String key = (s.state() == ArcadeSession.State.WAGER_RESERVED || s.state() == ArcadeSession.State.RUNNING)
					? "arcade.reject.already_started" : "arcade.reject.already_finished";
			send(sp, ArcadeStatePayload.empty("reject", key));
			return;
		}
		if (!service.cancelPrepared(s.id())) {
			send(sp, ArcadeStatePayload.empty("reject", "arcade.reject.pending"));
			return;
		}
		prepareDeadlines.remove(s.id());
		tntRun.cleanup(s);
		lastLiveState.remove(s.id());
		ArcadeSession cur = service.store().get(s.id()).orElse(s);
		lastNotifiedState.put(s.id(), "terminal:cancelled");
		send(sp, resultPayload(cur, "arcade.result.cancelled"));
	}

	private void handleLeave(ServerPlayer sp, ArcadeActionPayload p) {
		ArcadeSession s = resolveOwnedSession(sp, p.sessionId());
		if (s == null) {
			handleOpenMenu(sp, null);
			return;
		}
		String id = s.id();
		ArcadeSession.State original = s.state();
		switch (original) {
			case PREPARED -> {
				if (!service.cancelPrepared(id)) {
					send(sp, ArcadeStatePayload.empty("reject", "arcade.reject.pending"));
					return;
				}
			}
			case WAGER_RESERVED -> {
				tntRun.forceResult(s, ArcadeSession.Result.CANCELLED);
				service.finishWithResult(id, ArcadeSession.Result.CANCELLED);
			}
			case RUNNING -> {
				tntRun.forceResult(s, ArcadeSession.Result.LOSS);
				service.finishWithResult(id, ArcadeSession.Result.LOSS);
			}
			case RESULT_RECORDED, PROFILE_RESTORED -> service.settle(id);
			default -> {}
		}
		prepareDeadlines.remove(id);
		lastLiveState.remove(id);
		tntRun.cleanup(s);
		ArcadeSession cur = service.store().get(id).orElse(s);
		if (cur.state() == ArcadeSession.State.RESULT_RECORDED) {
			send(sp, resultPayload(cur, "arcade.result.restoring"));
		} else if (cur.state() == ArcadeSession.State.PROFILE_RESTORED) {
			send(sp, resultPayload(cur, "arcade.result.payout_pending"));
		} else if (cur.state() == ArcadeSession.State.CANCELLED
				|| cur.state() == ArcadeSession.State.PAYOUT_COMPLETE) {
			notifyResultState(cur, true);
		} else {
			// Still PREPARED/WAGER_RESERVED/RUNNING after a failed/refused transition.
			send(sp, resultPayload(cur, "arcade.result.restoring"));
		}
	}

	// ---------------------------------------------------------------- notifications

	private void notifyResultState(ArcadeSession s, boolean force) {
		if (s == null) return;
		ArcadeSession.State state = s.state();
		String key;
		String message;
		if (state == ArcadeSession.State.RESULT_RECORDED) {
			key = "RESULT_RECORDED";
			message = "arcade.result.restoring";
		} else if (state == ArcadeSession.State.PROFILE_RESTORED) {
			if (!s.needsPrizePayout()) return;
			key = "PROFILE_RESTORED";
			message = "arcade.result.payout_pending";
		} else if (state == ArcadeSession.State.PAYOUT_COMPLETE || state == ArcadeSession.State.CANCELLED) {
			key = "terminal:" + (s.result() == null ? "cancelled" : s.result().name());
			message = resultMessageKey(s);
		} else {
			return;
		}
		String prev = lastNotifiedState.get(s.id());
		if (!force && key.equals(prev)) return;
		lastNotifiedState.put(s.id(), key);
		ServerPlayer sp = playerOf(s);
		if (sp != null) send(sp, resultPayload(s, message));
	}

	// ---------------------------------------------------------------- server tick

	private void onTick() {
		arenas.tick();
		tickCounter++;
		long now = server.overworld().getGameTime();

		// Run deferred exits (teleports/cleanup scheduled outside callbacks).
		while (!DEFERRED.isEmpty()) {
			DeferredTask next = DEFERRED.peekFirst();
			if (next.dueTick() > now) break;
			DEFERRED.pollFirst();
			try {
				next.task().run();
			} catch (Exception e) {
				SmartHordeMod.LOGGER.warn("[Arcade] Deferred task failed", e);
			}
		}

		for (ArcadeSession session : new ArrayList<>(service.store().unfinished())) {
			String id = session.id();
			ArcadeSession.State state = session.state();
			if (state == ArcadeSession.State.PREPARED) {
				Long deadline = prepareDeadlines.get(id);
				if (deadline == null) {
					deadline = now + prepareTimeoutTicks();
					prepareDeadlines.put(id, deadline);
				}
				boolean timeout = now >= deadline;
				boolean retrySnapshot = session.snapshotSaved() && tickCounter % 20L == 0L;
				if (timeout || retrySnapshot) {
					try {
						if (service.cancelPrepared(id)) {
							prepareDeadlines.remove(id);
							tntRun.cleanup(session);
							ArcadeSession cur = service.store().get(id).orElse(session);
							ArcadeSession.State cs = cur.state();
							String key = "terminal:" + (cur.result() == null ? "cancelled" : cur.result().name());
							lastNotifiedState.put(id, key);
							ServerPlayer sp = playerOf(cur);
							if (sp != null) {
								send(sp, resultPayload(cur, timeout ? "arcade.result.cancelled_timeout" : "arcade.result.cancelled"));
							}
						}
					} catch (Exception e) {
						SmartHordeMod.LOGGER.error("[Arcade] Failed to cancel prepared session {}", id, e);
					}
				}
				continue;
			}

			if (state == ArcadeSession.State.WAGER_RESERVED || state == ArcadeSession.State.RUNNING) {
				if (!tntRun.isPrepared(id)) {
					// Orphaned active session without a runtime (e.g. arena init failed): refund once.
					if (tickCounter % 20L == 0L) {
						try {
							service.finishWithResult(id, ArcadeSession.Result.CANCELLED);
							tntRun.cleanup(session);
							prepareDeadlines.remove(id);
							ArcadeSession cur = service.store().get(id).orElse(session);
							notifyResultState(cur, false);
						} catch (Exception e) {
							SmartHordeMod.LOGGER.error("[Arcade] Failed to refund orphan session {}", id, e);
						}
					}
					continue;
				}
				try {
					tntRun.tick(session);
				} catch (Exception e) {
					SmartHordeMod.LOGGER.error("[Arcade] Mode tick failed for session {}", id, e);
					tntRun.forceResult(session, ArcadeSession.Result.CANCELLED);
					tntRun.cleanup(session);
					service.finishWithResult(id, ArcadeSession.Result.CANCELLED);
					ArcadeSession cur = service.store().get(id).orElse(null);
					if (cur != null) notifyResultState(cur, false);
					continue;
				}
				Optional<ArcadeSession.Result> outcome = tntRun.result(session);
				if (outcome.isPresent()) {
					try {
						boolean ok = service.finishWithResult(id, outcome.get());
						if (ok) {
							tntRun.cleanup(session);
							prepareDeadlines.remove(id);
							lastLiveState.remove(id);
							ArcadeSession cur = service.store().get(id).orElse(null);
							if (cur != null) notifyResultState(cur, false);
						}
					} catch (Exception e) {
						SmartHordeMod.LOGGER.error("[Arcade] Failed to finish session {}", id, e);
					}
					continue;
				}
				ArcadeSession cur = service.store().get(id).orElse(session);
				if (cur.state() == ArcadeSession.State.WAGER_RESERVED || cur.state() == ArcadeSession.State.RUNNING) {
					ServerPlayer sp = playerOf(cur);
					if (sp != null) {
						String liveKey = cur.state().name();
						boolean changed = !liveKey.equals(lastLiveState.get(id));
						if (changed || tickCounter % 20L == 0L) {
							lastLiveState.put(id, liveKey);
							send(sp, cur.state() == ArcadeSession.State.WAGER_RESERVED
									? waitingPayload(cur) : runningPayload(cur));
						}
					}
				}
				continue;
			}

			if (state == ArcadeSession.State.RESULT_RECORDED || state == ArcadeSession.State.PROFILE_RESTORED) {
				if (tntRun.isPrepared(id)) {
					tntRun.cleanup(session);
					prepareDeadlines.remove(id);
					lastLiveState.remove(id);
				}
				if (tickCounter % 20L == 0L) {
					try {
						service.settle(id);
						ArcadeSession cur = service.store().get(id).orElse(session);
						notifyResultState(cur, false);
					} catch (Exception e) {
						SmartHordeMod.LOGGER.error("[Arcade] Settlement retry failed for session {}", id, e);
					}
				}
			}
		}

		// Prune notification bookkeeping for sessions that no longer exist or are long finished.
		if (tickCounter % 600L == 0L) {
			lastNotifiedState.keySet().removeIf(id -> service.store().get(id).isEmpty());
		}
	}
}

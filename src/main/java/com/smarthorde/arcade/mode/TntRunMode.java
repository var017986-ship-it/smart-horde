package com.smarthorde.arcade.mode;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.arcade.ArcadeArenaLayout;
import com.smarthorde.arcade.ArcadeArenaManager;
import com.smarthorde.arcade.ArcadeService;
import com.smarthorde.arcade.ArcadeSession;
import com.smarthorde.arcade.ArenaOwnership;
import com.smarthorde.arcade.TntRunRules;
import com.smarthorde.arcade.WagerRules;
import com.smarthorde.config.ModConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Solo TNT Run: one human against server-side bots on three shrinking floor layers.
 *
 * <p>Rules are authoritative on the server: stepping on a floor tile queues exactly one delayed
 * collapse for that position (no TNT entity, no explosion). Eliminated players become spectators
 * on the observation stand; eliminated bots are discarded. The result is derived by
 * {@link TntRunRules#evaluate} and surfaced to {@code ArcadeManager} through {@link #result}.</p>
 */
public final class TntRunMode implements ArcadeMode {
	public static final String BOT_TAG = "smarthorde_arcade_bot";

	private enum Phase {
		WAITING_BUILD,
		WAITING_COUNTDOWN,
		RUNNING,
		CLEANING
	}

	private static final class BotState {
		final String botId;
		final UUID entityId;
		int bx;
		int bz;
		double y;
		double vy;
		float yaw;
		long nextMoveTick;
		int jumpTicks;
		int jumpDuration;
		double jumpStartX, jumpStartY, jumpStartZ;
		double jumpEndX, jumpEndY, jumpEndZ;

		BotState(String botId, UUID entityId, int bx, int bz, double y, long nextMoveTick) {
			this.botId = botId;
			this.entityId = entityId;
			this.bx = bx;
			this.bz = bz;
			this.y = y;
			this.nextMoveTick = nextMoveTick;
		}
	}

	private static final class Runtime {
		final UUID sessionId;
		final int slot;
		final TntRunRules.Params params;
		final TntRunRules.CollapseScheduler scheduler = new TntRunRules.CollapseScheduler();
		final Map<String, BotState> bots = new LinkedHashMap<>();
		final Set<String> alive = new LinkedHashSet<>();
		Phase phase = Phase.WAITING_BUILD;
		long readyTick = -1L;
		long startTick = 0L;
		long endTick = 0L;
		int elapsed = 0;
		ArcadeSession.Result pendingResult;

		Runtime(UUID sessionId, int slot, TntRunRules.Params params) {
			this.sessionId = sessionId;
			this.slot = slot;
			this.params = params;
		}
	}

	private final MinecraftServer server;
	private final ServerLevel level;
	private final ArcadeArenaManager arenas;
	private final ArcadeService service;
	private final Map<String, Runtime> runtimes = new HashMap<>();

	public TntRunMode(MinecraftServer server, ArcadeArenaManager arenas, ArcadeService service) {
		this.server = server;
		this.level = arenas.level();
		this.arenas = arenas;
		this.service = service;
	}

	@Override
	public Id id() {
		return Id.TNT_RUN;
	}

	@Override
	public void prepare(ArcadeSession session) {
		UUID sid;
		try {
			sid = UUID.fromString(session.id());
		} catch (Exception e) {
			SmartHordeMod.LOGGER.warn("TNT Run prepare: invalid session id {}", session.id());
			return;
		}
		int slot = arenas.reserve(sid);
		if (slot < 0) {
			SmartHordeMod.LOGGER.warn("TNT Run prepare: no free arena slot for {}", session.id());
			return;
		}
		WagerRules.Difficulty difficulty = WagerRules.Difficulty.byId(session.difficulty());
		TntRunRules.Params params = TntRunRules.params(difficulty);
		service.setArenaSlot(session.id(), slot);
		Runtime rt = new Runtime(sid, slot, params);
		runtimes.put(session.id(), rt);
		arenas.enqueueBuild(sid, slot, params.topRadius());
	}

	public boolean isPrepared(String sessionId) {
		return runtimes.containsKey(sessionId);
	}

	public int slotOf(String sessionId) {
		Runtime rt = runtimes.get(sessionId);
		return rt == null ? -1 : rt.slot;
	}

	/** Milliseconds-scale tick loop: waits for build + countdown, runs collapse logic, detects result. */
	@Override
	public void tick(ArcadeSession session) {
		Runtime rt = runtimes.get(session.id());
		if (rt == null) return;
		long now = level.getGameTime();
		ServerPlayer human = human(session);

		if (rt.phase == Phase.WAITING_BUILD) {
			keepWaiting(rt, human);
			if (arenas.isBuildComplete(rt.sessionId)) {
				rt.phase = Phase.WAITING_COUNTDOWN;
				int waitSeconds = Math.max(1, Math.min(30, ModConfig.INSTANCE.arcadeWaitingSeconds));
				rt.readyTick = now + waitSeconds * 20L;
			}
			return;
		}
		if (rt.phase == Phase.WAITING_COUNTDOWN) {
			keepWaiting(rt, human);
			if (rt.readyTick < 0 || now >= rt.readyTick) {
				start(session);
			}
			return;
		}
		if (rt.phase != Phase.RUNNING) return;

		if (human == null || human.hasDisconnected() || human.isRemoved()) {
			// Disconnect/disconnect-like loss is handled by ArcadeManager; avoid mutating state here.
			return;
		}

		rt.elapsed = (int) Math.max(0L, now - rt.startTick);
		String humanId = session.playerId();

		// Human: queue floor collapse under feet or detect elimination.
		if (rt.alive.contains(humanId)) {
			if (human.getY() < ArcadeArenaLayout.ELIMINATION_Y) {
				eliminateHuman(rt, human);
			} else {
				scheduleStanding(rt, human.getX(), human.getY(), human.getZ());
			}
		}

		// Bots: bounded movement on existing floor tiles, fall detection, tile collapse.
		List<String> deadBots = new ArrayList<>();
		for (Map.Entry<String, BotState> entry : rt.bots.entrySet()) {
			String botId = entry.getKey();
			if (!rt.alive.contains(botId)) continue;
			BotState bot = entry.getValue();
			Entity entity = level.getEntity(bot.entityId);
			if (entity == null || entity.isRemoved()) {
				// Reload/recovery removed the entity: treat as eliminated only if the match is live.
				// (A missing entity while the chunk is unloaded should not falsely end the match.)
				if (level.isLoaded(new BlockPos(bot.bx, ArcadeArenaLayout.TOP_FLOOR_Y, bot.bz))) {
					deadBots.add(botId);
				}
				continue;
			}
			if (entity.getY() < ArcadeArenaLayout.ELIMINATION_Y || bot.y < ArcadeArenaLayout.ELIMINATION_Y) {
				deadBots.add(botId);
				entity.discard();
				continue;
			}
			tickBot(rt, bot, entity, now);
			if (bot.y < ArcadeArenaLayout.ELIMINATION_Y) {
				deadBots.add(botId);
				entity.discard();
				continue;
			}
			if (bot.jumpTicks <= 0) {
				scheduleStanding(rt, entity.getX(), entity.getY(), entity.getZ());
			}
		}
		if (!deadBots.isEmpty()) {
			for (String id : deadBots) rt.alive.remove(id);
		}

		// Collapse due floor tiles (only positions scheduled inside this arena).
		for (long packed : rt.scheduler.collectDue(rt.elapsed)) {
			if (!arenas.collapseBlock(rt.sessionId, rt.slot, packed)) {
				// Already air or not owned; nothing to do.
			}
		}

		boolean timeExpired = now >= rt.endTick;
		TntRunRules.Outcome outcome = TntRunRules.evaluate(rt.alive, humanId, timeExpired);
		if (outcome != TntRunRules.Outcome.NONE) {
			rt.pendingResult = TntRunRules.toResult(outcome);
			rt.phase = Phase.CLEANING;
		}
	}

	private ServerPlayer human(ArcadeSession session) {
		try {
			ServerPlayer sp = server.getPlayerList().getPlayer(UUID.fromString(session.playerId()));
			if (sp == null || sp.hasDisconnected() || sp.isRemoved()) return null;
			return sp;
		} catch (Exception e) {
			return null;
		}
	}

	private void keepWaiting(Runtime rt, ServerPlayer human) {
		if (human == null) return;
		human.fallDistance = 0.0f;
		double px = ArcadeArenaLayout.waitingSpawnX(rt.slot) + 0.5;
		double pz = ArcadeArenaLayout.waitingSpawnZ(rt.slot) + 0.5;
		if (human.getY() < ArcadeArenaLayout.WAITING_PAD_Y - 3.0
				|| Math.abs(human.getX() - px) > 4.0 || Math.abs(human.getZ() - pz) > 4.0) {
			if (human.level() == level) {
				human.teleportTo(level, px, ArcadeArenaLayout.WAITING_PAD_Y + 1.0, pz, Set.of(), 0.0f, 0.0f, false);
				human.fallDistance = 0.0f;
			}
		}
	}

	@Override
	public void start(ArcadeSession session) {
		Runtime rt = runtimes.get(session.id());
		if (rt == null) return;
		if (rt.phase == Phase.RUNNING) return;
		ServerPlayer human = human(session);
		if (human == null) return;
		if (!service.start(session.id())) return;

		long now = level.getGameTime();
		rt.phase = Phase.RUNNING;
		rt.startTick = now;
		rt.endTick = now + rt.params.roundTimeTicks();
		rt.elapsed = 0;

		int cx = ArcadeArenaLayout.centerX(rt.slot);
		int cz = ArcadeArenaLayout.centerZ(rt.slot);
		double hy = ArcadeArenaLayout.TOP_FLOOR_Y + 1.0;

		// Avoid instantly dropping through where the player lands: start them at the centre.
		human.teleportTo(level, cx + 0.5, hy, cz + 0.5, Set.of(), 0.0f, 0.0f, false);
		human.setGameMode(GameType.ADVENTURE);
		human.setHealth(human.getMaxHealth());
		human.getFoodData().setFoodLevel(20);
		human.fallDistance = 0.0f;

		rt.alive.clear();
		rt.alive.add(session.playerId());

		int botCount = Math.max(0, rt.params.bots());
		int ring = Math.max(3, rt.params.topRadius() / 3);
		for (int i = 0; i < botCount; i++) {
			double angle = (Math.PI * 2.0 * i) / Math.max(1, botCount) + 0.35;
			int bx = cx + (int) Math.round(Math.cos(angle) * ring);
			int bz = cz + (int) Math.round(Math.sin(angle) * ring);
			if (Math.abs(bx - cx) > rt.params.topRadius() || Math.abs(bz - cz) > rt.params.topRadius()) {
				bx = cx + i - botCount / 2;
				bz = cz + 1;
			}
			Husk husk = EntityTypes.HUSK.create(level, EntitySpawnReason.EVENT);
			if (husk == null) continue;
			husk.setNoAi(true);
			husk.setPermanentlyInvulnerable(true);
			husk.setSilent(true);
			husk.setPersistenceRequired();
			husk.addTag(BOT_TAG);
			husk.setCustomName(Component.translatable("arcade.tnt_run.bot"));
			husk.setCustomNameVisible(true);
			husk.snapTo(bx + 0.5, hy, bz + 0.5, 0.0f, 0.0f);
			husk.setDeltaMovement(Vec3.ZERO);
			if (!level.addFreshEntity(husk)) {
				husk.discard();
				continue;
			}
			arenas.trackEntity(rt.sessionId, husk.getUUID());
			String botId = "bot:" + i;
			rt.bots.put(botId, new BotState(botId, husk.getUUID(), bx, bz, hy, now + 4L + i * 2L));
			rt.alive.add(botId);
		}
	}

	private void eliminateHuman(Runtime rt, ServerPlayer human) {
		rt.alive.remove(human.getUUID().toString());
		human.setGameMode(GameType.SPECTATOR);
		human.fallDistance = 0.0f;
		double sx = ArcadeArenaLayout.centerX(rt.slot) + 24 + 0.5;
		double sz = ArcadeArenaLayout.centerZ(rt.slot) + 0.5;
		human.teleportTo(level, sx, ArcadeArenaLayout.SPECTATOR_Y, sz, Set.of(), 0.0f, 35.0f, false);
	}

	private void tickBot(Runtime rt, BotState bot, Entity entity, long now) {
		// 1. Active jump arc over collapsed gaps — looks like a real player sprint-jumping!
		if (bot.jumpTicks > 0) {
			bot.jumpTicks--;
			double t = 1.0 - (bot.jumpTicks / (double) Math.max(1, bot.jumpDuration));
			double px = Mth.lerp(t, bot.jumpStartX, bot.jumpEndX);
			double pz = Mth.lerp(t, bot.jumpStartZ, bot.jumpEndZ);
			double py = Mth.lerp(t, bot.jumpStartY, bot.jumpEndY) + Math.sin(t * Math.PI) * 1.15;
			bot.y = py;
			entity.snapTo(px, py, pz, bot.yaw, 0.0f);
			entity.setDeltaMovement(Vec3.ZERO);
			if (bot.jumpTicks == 0) {
				bot.bx = Mth.floor(bot.jumpEndX);
				bot.bz = Mth.floor(bot.jumpEndZ);
				bot.y = bot.jumpEndY;
				bot.vy = 0.0;
				scheduleStanding(rt, bot.jumpEndX, bot.jumpEndY, bot.jumpEndZ);
			}
			return;
		}

		// 2. Manual gravity fall because setNoAi(true) disables Mob.aiStep() gravity in MC 26.3!
		int standY = standingFloorY(bot.y);
		boolean supported = standY != -1 && arenas.isSolidFloor(bot.bx, standY, bot.bz);
		if (!supported) {
			bot.vy = Math.max(-0.9, bot.vy - 0.08);
			double prevY = bot.y;
			double nextY = prevY + bot.vy;
			for (int layerY : new int[]{ArcadeArenaLayout.TOP_FLOOR_Y, ArcadeArenaLayout.MIDDLE_FLOOR_Y, ArcadeArenaLayout.BOTTOM_FLOOR_Y}) {
				double surface = layerY + 1.0;
				if (prevY >= surface - 0.15 && nextY <= surface && arenas.isSolidFloor(bot.bx, layerY, bot.bz)) {
					bot.y = surface;
					bot.vy = 0.0;
					entity.snapTo(bot.bx + 0.5, bot.y, bot.bz + 0.5, bot.yaw, 0.0f);
					entity.setDeltaMovement(Vec3.ZERO);
					bot.nextMoveTick = now + 3L;
					scheduleStanding(rt, bot.bx + 0.5, bot.y, bot.bz + 0.5);
					return;
				}
			}
			bot.y = nextY;
			entity.snapTo(bot.bx + 0.5, bot.y, bot.bz + 0.5, bot.yaw, 0.0f);
			entity.setDeltaMovement(Vec3.ZERO);
			return;
		}

		bot.vy = 0.0;
		if (now < bot.nextMoveTick) return;

		int floorY = standY;
		int cx = ArcadeArenaLayout.centerX(rt.slot);
		int cz = ArcadeArenaLayout.centerZ(rt.slot);
		int floorIndex = floorIndexForY(floorY);
		int radius = ArcadeArenaLayout.floorRadius(rt.params.topRadius(), floorIndex);
		int rSq = radius * radius;
		int stepDelay = Math.max(3, 6 - (rt.params.bots() >= 4 ? 1 : 0));
		bot.nextMoveTick = now + stepDelay + level.getRandom().nextInt(3);

		// 3. Evaluate ALL 8 adjacent neighbors and prefer tiles with more intact floor around them!
		List<int[]> goodSteps = new ArrayList<>(8);
		int bestScore = -1;
		for (int ox = -1; ox <= 1; ox++) {
			for (int oz = -1; oz <= 1; oz++) {
				if (ox == 0 && oz == 0) continue;
				int nx = bot.bx + ox;
				int nz = bot.bz + oz;
				int dx = nx - cx, dz = nz - cz;
				if (dx * dx + dz * dz > rSq) continue;
				if (!arenas.isSolidFloor(nx, floorY, nz)) continue;
				int score = countSolidNeighbors(nx, floorY, nz, cx, cz, rSq);
				if (score > bestScore) {
					bestScore = score;
					goodSteps.clear();
					goodSteps.add(new int[]{nx, nz});
				} else if (score == bestScore || (bestScore >= 2 && score == bestScore - 1)) {
					goodSteps.add(new int[]{nx, nz});
				}
			}
		}

		if (!goodSteps.isEmpty()) {
			int[] pick = goodSteps.get(level.getRandom().nextInt(goodSteps.size()));
			double dx = pick[0] - bot.bx;
			double dz = pick[1] - bot.bz;
			bot.yaw = (float) (Math.atan2(-dx, dz) * Mth.RAD_TO_DEG);
			bot.bx = pick[0];
			bot.bz = pick[1];
			bot.y = floorY + 1.0;
			entity.snapTo(bot.bx + 0.5, bot.y, bot.bz + 0.5, bot.yaw, 0.0f);
			entity.setDeltaMovement(Vec3.ZERO);
			scheduleStanding(rt, bot.bx + 0.5, bot.y, bot.bz + 0.5);
			return;
		}

		// 4. Stranded on a 1x1 island -> sprint-jump across a 2-3 block gap to a solid tile!
		List<int[]> jumpTargets = new ArrayList<>();
		for (int ox = -3; ox <= 3; ox++) {
			for (int oz = -3; oz <= 3; oz++) {
				int distSq = ox * ox + oz * oz;
				if (distSq < 4 || distSq > 10) continue;
				int nx = bot.bx + ox;
				int nz = bot.bz + oz;
				int dx = nx - cx, dz = nz - cz;
				if (dx * dx + dz * dz > rSq) continue;
				if (!arenas.isSolidFloor(nx, floorY, nz)) continue;
				jumpTargets.add(new int[]{nx, nz, countSolidNeighbors(nx, floorY, nz, cx, cz, rSq)});
			}
		}
		if (!jumpTargets.isEmpty()) {
			jumpTargets.sort((a, b) -> Integer.compare(b[2], a[2]));
			int take = Math.min(3, jumpTargets.size());
			int[] pick = jumpTargets.get(level.getRandom().nextInt(take));
			bot.yaw = (float) (Math.atan2(-(pick[0] - bot.bx), pick[1] - bot.bz) * Mth.RAD_TO_DEG);
			bot.jumpStartX = bot.bx + 0.5;
			bot.jumpStartY = floorY + 1.0;
			bot.jumpStartZ = bot.bz + 0.5;
			bot.jumpEndX = pick[0] + 0.5;
			bot.jumpEndY = floorY + 1.0;
			bot.jumpEndZ = pick[1] + 0.5;
			bot.jumpDuration = 6;
			bot.jumpTicks = 6;
			scheduleStanding(rt, bot.jumpStartX, bot.jumpStartY, bot.jumpStartZ);
			return;
		}

		// 5. Completely isolated -> collapse tile beneath feet so bot drops onto lower layer!
		arenas.collapseBlock(rt.sessionId, rt.slot, ArenaOwnership.pack(bot.bx, floorY, bot.bz));
		bot.vy = -0.05;
	}

	private int countSolidNeighbors(int x, int floorY, int z, int cx, int cz, int rSq) {
		int n = 0;
		for (int ox = -1; ox <= 1; ox++) {
			for (int oz = -1; oz <= 1; oz++) {
				if (ox == 0 && oz == 0) continue;
				int nx = x + ox, nz = z + oz;
				int dx = nx - cx, dz = nz - cz;
				if (dx * dx + dz * dz <= rSq && arenas.isSolidFloor(nx, floorY, nz)) n++;
			}
		}
		return n;
	}

	private static int floorIndexForY(int floorY) {
		if (floorY == ArcadeArenaLayout.TOP_FLOOR_Y) return 0;
		if (floorY == ArcadeArenaLayout.MIDDLE_FLOOR_Y) return 1;
		if (floorY == ArcadeArenaLayout.BOTTOM_FLOOR_Y) return 2;
		return -1;
	}

	private static int standingFloorY(double entityY) {
		int by = Mth.floor(entityY - 0.05);
		return floorIndexForY(by) == -1 ? -1 : by;
	}

	/** Queues exactly one delayed collapse for the arena floor tile under the given feet position. */
	private void scheduleStanding(Runtime rt, double x, double y, double z) {
		int by = standingFloorY(y);
		if (by == -1) return;
		int floorIndex = floorIndexForY(by);
		int radius = ArcadeArenaLayout.floorRadius(rt.params.topRadius(), floorIndex);
		int bx = Mth.floor(x);
		int bz = Mth.floor(z);
		int cx = ArcadeArenaLayout.centerX(rt.slot);
		int cz = ArcadeArenaLayout.centerZ(rt.slot);
		int dx = bx - cx;
		int dz = bz - cz;
		if (dx * dx + dz * dz > radius * radius) return;
		if (!arenas.ownership().ownsBlock(rt.sessionId, ArenaOwnership.pack(bx, by, bz))
				&& !arenas.isSolidFloor(bx, by, bz)) {
			return;
		}
		long packed = ArenaOwnership.pack(bx, by, bz);
		if (rt.scheduler.isScheduled(packed)) return;
		rt.scheduler.schedule(packed, rt.elapsed + rt.params.collapseDelayTicks());
	}

	@Override
	public Optional<ArcadeSession.Result> result(ArcadeSession session) {
		Runtime rt = runtimes.get(session.id());
		if (rt == null || rt.pendingResult == null) return Optional.empty();
		return Optional.of(rt.pendingResult);
	}

	@Override
	public void cleanup(ArcadeSession session) {
		Runtime rt = runtimes.remove(session.id());
		if (rt == null) return;
		rt.phase = Phase.CLEANING;
		rt.scheduler.clear();
		rt.bots.clear();
		rt.alive.clear();
		arenas.enqueueCleanup(rt.sessionId, rt.slot);
	}

	/** Countdown before the round starts; -1 while the arena is still building, 0 while running. */
	public int countdownSeconds(String sessionId) {
		Runtime rt = runtimes.get(sessionId);
		if (rt == null) return 0;
		if (rt.phase == Phase.WAITING_BUILD) return -1;
		if (rt.phase == Phase.WAITING_COUNTDOWN) {
			long left = rt.readyTick - level.getGameTime();
			return (int) Math.max(0L, (left + 19L) / 20L);
		}
		return 0;
	}

	public int timeLeftSeconds(String sessionId) {
		Runtime rt = runtimes.get(sessionId);
		if (rt == null || rt.phase != Phase.RUNNING) return 0;
		long left = rt.endTick - level.getGameTime();
		return (int) Math.max(0L, (left + 19L) / 20L);
	}

	public boolean isWaiting(String sessionId) {
		Runtime rt = runtimes.get(sessionId);
		return rt != null && (rt.phase == Phase.WAITING_BUILD || rt.phase == Phase.WAITING_COUNTDOWN);
	}

	/** Marks a pending result during disconnect/forfeit paths so no further result is computed. */
	public void forceResult(ArcadeSession session, ArcadeSession.Result result) {
		Runtime rt = runtimes.get(session.id());
		if (rt != null) {
			rt.pendingResult = result;
			rt.phase = Phase.CLEANING;
		}
	}

	public void clear() {
		runtimes.clear();
	}
}

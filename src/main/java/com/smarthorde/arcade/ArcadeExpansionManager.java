package com.smarthorde.arcade;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.smarthorde.config.ModConfig;
import com.smarthorde.entity.AutoTurretEntity;
import com.smarthorde.entity.SymbioteEntity;
import com.smarthorde.entity.boss.GrendelEntity;
import com.smarthorde.entity.boss.HybridBossEntity;
import com.smarthorde.entity.boss.MegaScornEntity;
import com.smarthorde.entity.meme.BuffVillagerEntity;
import com.smarthorde.entity.meme.GigachadZombieEntity;
import com.smarthorde.entity.meme.SpartanVillagerEntity;
import com.smarthorde.network.ArcadeMusicPayload;
import com.smarthorde.network.BuySiegeItemPayload;
import com.smarthorde.network.OpenDuelSetupPayload;
import com.smarthorde.network.OpenSiegeShopPayload;
import com.smarthorde.network.StartDuelPayload;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import com.smarthorde.system.ArcadePlazaBuilder;
import com.smarthorde.system.GameModeManager;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Expansion Mini-Games & Social Hub System (v2.4.0 overhaul):
 *   1. AI Duel (ai_duel) — Interactive Fighter + PvP Style + Difficulty setup GUI, grand r=24 Colosseum,
 *                          frozen 3-2-1 countdown, clean death/win endings, battle music!
 *   2. Pig Race (pig_race) — Mario-Kart Turbo Edition: 100% void-proof 9-block wide walled circuit,
 *                            real starting gate + 3-2-1-GO countdown, turbo steering + RMB Nitro Boost,
 *                            emerald boost strips, slime jump ramps, blue-ice chicane, glowing power-up orbs,
 *                            and smooth waypoint-following AI racers!
 *   3. Arena Siege (arena_siege) — MASSIVE r=38 (77x77!) Colosseum Fortress with sniper towers, pillars,
 *                                  invincible Shopkeeper Villager (RMB -> visual SiegeShopScreen GUI!),
 *                                  immediate match end on death (zero post-death phantom waves!),
 *                                  and bosses every 3rd wave!
 *   4. Radio (/radio & [N]), Friend Invites & Spectators (/arcade invite|accept|decline|spectate|leave|plaza).
 */
public final class ArcadeExpansionManager {
	public static final String TAG_MINIGAME_ENTITY = "smarthorde_arcade_ext";
	public static final String TAG_SIEGE_SHOPKEEPER = "smarthorde_siege_shop";
	private static final int BASE_Y = 80;

	// Dedicated non-overlapping regions inside smarthorde:arcade (far from TNT Run at x=0)
	private static final int DUEL_X = 1200;
	private static final int RACE_X = 2400;
	private static final int SIEGE_X = 3600;

	private record PendingInvite(UUID from, String mode, String difficulty, long expireTick) {}

	private static final class DuelSession {
		final Set<UUID> players = new HashSet<>();
		final Set<UUID> spectators = new HashSet<>();
		final String fighter;
		final String kit;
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

		DuelSession(String fighter, String kit, String difficulty, int diffLevel,
					UUID wagerOwner, Item wagerItem, int wagerCount, Item prizeItem, int prizeCount) {
			this.fighter = fighter;
			this.kit = kit;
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
		final String botName;
		final Vec3 startPos;
		final double baseBotSpeed;
		UUID pigId;
		int nextWp = 0;       // index into RACE_WAYPOINTS for smooth AI & anti-shortcut progress
		int nextCheckpoint = 0;
		int lap = 1;
		int totalProgress = 0;
		long finishTick = -1L;
		int nitroCd = 0;
		int starTicks = 0;
		int rampCd = 0;
		Vec3 lastSafePos;

		RacerState(UUID id, boolean isBot, String botName, Vec3 start, double baseBotSpeed) {
			this.id = id;
			this.isBot = isBot;
			this.botName = botName;
			this.startPos = start;
			this.baseBotSpeed = baseBotSpeed;
			this.lastSafePos = start;
		}
	}

	private static final class RaceSession {
		final List<RacerState> racers = new ArrayList<>();
		final Set<UUID> spectators = new HashSet<>();
		final int totalLaps = 2;
		final String difficulty;
		final int diffLevel;
		final int[] orbCooldowns = new int[RACE_ORBS.length];
		int countdown = 80; // 4s Mario-Kart grid countdown
		int elapsed = 0;
		boolean gateOpen = false;
		boolean finished = false;

		RaceSession(String difficulty, int diffLevel) {
			this.difficulty = difficulty;
			this.diffLevel = diffLevel;
		}
	}

	private static final class SiegeSession {
		final Set<UUID> players = new HashSet<>();
		final Set<UUID> eliminated = new HashSet<>();
		final Set<UUID> spectators = new HashSet<>();
		final Map<UUID, Integer> coins = new HashMap<>();
		final Map<UUID, Integer> tempSymbiote = new HashMap<>();
		final Set<UUID> activeEnemies = new HashSet<>();
		UUID shopkeeperId;
		int wave = 0;
		int breakTicks = 200; // 10s prep before wave 1 so player can safely visit Shopkeeper Villager!
		boolean inBreak = true;
		int wavesCleared = 0;
		boolean finished = false;
	}

	// =========================================================================
	// Pig Race v2 Circuit (14 smooth wide waypoints, ~380 blocks/lap, zero overlap!)
	// Format: {x, y, z, type}: 0=road, 1=turbo_strip, 2=sky_bridge_ramp, 3=crystal_tunnel, 4=ice_chicane
	// =========================================================================
	private static final int[][] RACE_WAYPOINTS = {
			{0, 0, 14, 1},     // 0: Start straight + first emerald turbo
			{0, 0, 34, 0},     // 1: North bend entry
			{18, 1, 44, 1},    // 2: Northeast wide turn + turbo
			{42, 3, 40, 2},    // 3: Sky Bridge approach
			{62, 5, 22, 2},    // 4: Sky Bridge Jump Ramp!
			{68, 3, 0, 1},     // 5: East straight + turbo
			{60, 0, -24, 3},   // 6: Crystal Cavern Tunnel entry
			{38, -2, -40, 3},  // 7: Crystal Cavern mid
			{12, -1, -44, 1},  // 8: Tunnel exit + turbo
			{-14, 1, -36, 4},  // 9: Blue-Ice Drift Chicane entry
			{-30, 1, -18, 4},  // 10: West Ice Drift hairpin
			{-28, 0, 6, 1},    // 11: Final sprint bend + turbo
			{-14, 0, 18, 0},   // 12: Homestretch merge (back behind start arch!)
			{0, 0, 0, 0}       // 13: Start / Finish Arch!
	};

	// 6 ordered anti-shortcut checkpoint indices inside RACE_WAYPOINTS
	private static final int[] RACE_CP_INDICES = {1, 4, 6, 8, 10, 13};

	// 6 floating Mario-Kart Power-Up Orb positions (relative to RACE_X, BASE_Y, 0)
	private static final int[][] RACE_ORBS = {
			{0, 1, 24},
			{30, 3, 42},
			{65, 4, 10},
			{48, -1, -33},
			{-2, 0, -40},
			{-29, 1, -6}
	};

	private static final DustParticleOptions ORB_GOLD = new DustParticleOptions(0xFFFFD028, 1.8f);
	private static final DustParticleOptions ORB_CYAN = new DustParticleOptions(0xFF28F0FF, 1.8f);
	private static final DustParticleOptions NITRO_FLAME = new DustParticleOptions(0xFFFF5A18, 1.5f);

	private static final Map<UUID, PendingInvite> INVITES = new HashMap<>();
	private static final Map<UUID, GameModeManager.Mode> PLAYER_ORIGINS = new HashMap<>();
	private static final Map<UUID, String> PLAYER_ACTIVE = new HashMap<>(); // "duel" | "race" | "siege" | "spectate"
	private static final Set<UUID> PENDING_RESPAWN_PLAZA = new HashSet<>();

	private static DuelSession activeDuel;
	private static RaceSession activeRace;
	private static SiegeSession activeSiege;

	private ArcadeExpansionManager() {}

	public static void clear() {
		INVITES.clear();
		PLAYER_ORIGINS.clear();
		PLAYER_ACTIVE.clear();
		PENDING_RESPAWN_PLAZA.clear();
		activeDuel = null;
		activeRace = null;
		activeSiege = null;
	}

	public static boolean isInExpansionMatch(UUID uuid) {
		return PLAYER_ACTIVE.containsKey(uuid);
	}

	/** Strictly validates whether a Mob entity inside smarthorde:arcade belongs to an active Duel/Race/Siege match. */
	public static boolean isOwnedMinigameEntity(UUID id) {
		if (id == null) return false;
		if (activeDuel != null && !activeDuel.finished && id.equals(activeDuel.botId)) return true;
		if (activeRace != null && !activeRace.finished) {
			for (RacerState r : activeRace.racers) {
				if (id.equals(r.pigId)) return true;
			}
		}
		if (activeSiege != null && !activeSiege.finished) {
			if (id.equals(activeSiege.shopkeeperId) || activeSiege.activeEnemies.contains(id)) return true;
		}
		return false;
	}

	private static void preloadChunks(ServerLevel arcade, int centerX, int centerZ, int chunkRadius) {
		int cx = centerX >> 4;
		int cz = centerZ >> 4;
		for (int ox = -chunkRadius; ox <= chunkRadius; ox++) {
			for (int oz = -chunkRadius; oz <= chunkRadius; oz++) {
				arcade.getChunk(cx + ox, cz + oz);
			}
		}
	}

	private static void purgeArenaEntities(ServerLevel arcade, int cx, int cz, int radius) {
		AABB box = new AABB(cx - radius, BASE_Y - 16, cz - radius, cx + radius, BASE_Y + 32, cz + radius);
		for (Entity e : new ArrayList<>(arcade.getEntitiesOfClass(Entity.class, box, ent -> !(ent instanceof ServerPlayer)))) {
			e.discard();
		}
	}

	public static boolean isPendingRespawnRestore(UUID uuid) {
		return PENDING_RESPAWN_PLAZA.contains(uuid);
	}

	public static void handlePlayerRespawn(MinecraftServer server, ServerPlayer newPlayer) {
		if (PENDING_RESPAWN_PLAZA.remove(newPlayer.getUUID())) {
			restorePlayer(server, newPlayer, null, 0, null, 0, false);
		}
	}

	public static void sendMusic(ServerPlayer sp, String trackId) {
		if (sp != null && !sp.hasDisconnected() && ServerPlayNetworking.canSend(sp, ArcadeMusicPayload.TYPE)) {
			ServerPlayNetworking.send(sp, new ArcadeMusicPayload(trackId));
		}
	}

	public static boolean isCombatAllowed(Entity entity) {
		if (entity == null) return false;
		if (entity.entityTags().contains(TAG_SIEGE_SHOPKEEPER)) return false;
		if (activeDuel != null && !activeDuel.finished && activeDuel.countdown <= 0) {
			if ((activeDuel.players.contains(entity.getUUID()) || entity.getUUID().equals(activeDuel.botId))
					&& !activeDuel.spectators.contains(entity.getUUID())) {
				return true;
			}
		}
		if (activeSiege != null && !activeSiege.finished) {
			if ((activeSiege.players.contains(entity.getUUID()) || activeSiege.activeEnemies.contains(entity.getUUID()))
					&& !activeSiege.spectators.contains(entity.getUUID())
					&& !activeSiege.eliminated.contains(entity.getUUID())) {
				return true;
			}
		}
		return false;
	}

	public static void init() {
		// Register v2.4.0 interactive Arcade payloads
		PayloadTypeRegistry.clientboundPlay().register(OpenDuelSetupPayload.TYPE, OpenDuelSetupPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(StartDuelPayload.TYPE, StartDuelPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(OpenSiegeShopPayload.TYPE, OpenSiegeShopPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(BuySiegeItemPayload.TYPE, BuySiegeItemPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ArcadeMusicPayload.TYPE, ArcadeMusicPayload.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(StartDuelPayload.TYPE, (payload, ctx) -> {
			ServerPlayer sp = ctx.player();
			ctx.server().execute(() -> startDuelCustom(ctx.server(), sp, payload.fighter(), payload.kit(), payload.difficulty(), null, 0, null));
		});

		ServerPlayNetworking.registerGlobalReceiver(BuySiegeItemPayload.TYPE, (payload, ctx) -> {
			ServerPlayer sp = ctx.player();
			ctx.server().execute(() -> {
				buySiegeItem(ctx.server(), sp, payload.offerKey());
				if (activeSiege != null && !activeSiege.finished && activeSiege.players.contains(sp.getUUID())) {
					ServerPlayNetworking.send(sp, new OpenSiegeShopPayload(
							activeSiege.coins.getOrDefault(sp.getUUID(), 0),
							activeSiege.wave,
							activeSiege.inBreak));
				}
			});
		});

		// Right-clicking the Siege Shopkeeper Villager opens the visual Shop GUI!
		UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
			if (world instanceof ServerLevel sl && player instanceof ServerPlayer sp
					&& GameModeManager.isArcade(sl)
					&& entity.entityTags().contains(TAG_SIEGE_SHOPKEEPER)) {
				SiegeSession ss = activeSiege;
				if (ss != null && !ss.finished && ss.players.contains(sp.getUUID())) {
					ServerPlayNetworking.send(sp, new OpenSiegeShopPayload(
							ss.coins.getOrDefault(sp.getUUID(), 0), ss.wave, ss.inBreak));
					sl.playSound(null, entity.blockPosition(), SoundEvents.VILLAGER_TRADE, SoundSource.NEUTRAL, 1.0f, 1.05f);
				}
				return InteractionResult.SUCCESS;
			}
			return InteractionResult.PASS;
		});

		// Right-clicking Carrot on a Stick in Pig Race fires NITRO ROCKET BOOST!
		UseItemCallback.EVENT.register((player, world, hand) -> {
			if (world instanceof ServerLevel sl && player instanceof ServerPlayer sp
					&& GameModeManager.isArcade(sl)
					&& player.getItemInHand(hand).is(Items.CARROT_ON_A_STICK)) {
				if (tryTriggerRaceNitro(sl, sp)) {
					return InteractionResult.SUCCESS;
				}
			}
			return InteractionResult.PASS;
		});

		ServerTickEvents.END_SERVER_TICK.register(ArcadeExpansionManager::tick);

		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (!(entity.level() instanceof ServerLevel sl) || !GameModeManager.isArcade(sl)) return;
			MinecraftServer server = sl.getServer();

			// Handle Duel bot or player death
			if (activeDuel != null && !activeDuel.finished) {
				if (entity.getUUID().equals(activeDuel.botId)) {
					finishDuel(server, true);
				} else if (activeDuel.players.contains(entity.getUUID())) {
					PENDING_RESPAWN_PLAZA.add(entity.getUUID());
					finishDuel(server, false);
				}
			}

			// Handle Siege player death -> IMMEDIATELY eliminate & end match if all players fell!
			if (activeSiege != null && !activeSiege.finished) {
				SiegeSession ss = activeSiege;
				if (entity instanceof ServerPlayer deadSp && ss.players.contains(deadSp.getUUID())) {
					ss.eliminated.add(deadSp.getUUID());
					PENDING_RESPAWN_PLAZA.add(deadSp.getUUID());
					if (allSiegePlayersEliminated(server, ss)) {
						finishSiegeDefeat(server);
					} else {
						deadSp.sendSystemMessage(Component.literal("§cТы пал в бою! Жди конца волны или выхода команды."));
					}
					return;
				}

				// Handle Siege enemy kill coins
				if (ss.activeEnemies.remove(entity.getUUID())) {
					int reward = 15;
					if (entity instanceof HybridBossEntity || entity instanceof MegaScornEntity || entity instanceof GrendelEntity) {
						reward = 160;
					} else if (entity instanceof com.smarthorde.entity.ZombieScientistEntity) {
						reward = 50;
					} else if (entity instanceof Skeleton || entity instanceof Spider) {
						reward = 20;
					}
					ServerPlayer killer = source.getEntity() instanceof ServerPlayer sp ? sp : null;
					if (killer != null && ss.players.contains(killer.getUUID()) && !ss.eliminated.contains(killer.getUUID())) {
						ss.coins.merge(killer.getUUID(), reward, Integer::sum);
						killer.sendOverlayMessage(Component.literal("§e+" + reward + " монет §7| Баланс: §6" + ss.coins.get(killer.getUUID()) + " §7• Покупай у §eТорговца Арены"));
					} else {
						for (UUID uid : ss.players) {
							if (!ss.eliminated.contains(uid)) {
								ss.coins.merge(uid, Math.max(8, reward / 2), Integer::sum);
							}
						}
					}
				}
			}
		});

		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (!GameModeManager.isArcade(entity.level())) return true;
			return isCombatAllowed(entity);
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			UUID uid = handler.getPlayer().getUUID();
			INVITES.remove(uid);
			PENDING_RESPAWN_PLAZA.remove(uid);
			if (PLAYER_ACTIVE.containsKey(uid)) {
				leaveArcade(server, handler.getPlayer(), true);
			}
		});

		CommandRegistrationCallback.EVENT.register((dispatcher, reg, env) -> {
			// /radio command accessible everywhere (even mid-battle or mid-race!)
			dispatcher.register(Commands.literal("radio").executes(ctx -> {
				ServerPlayer sp = ctx.getSource().getPlayerOrException();
				sendMusic(sp, "open_radio");
				return 1;
			}));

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
					.then(Commands.literal("radio").executes(ctx -> {
						sendMusic(ctx.getSource().getPlayerOrException(), "open_radio");
						return 1;
					}))
					.then(Commands.literal("duel")
							.executes(ctx -> {
								openDuelSetup(ctx.getSource().getPlayerOrException());
								return 1;
							})
							.then(Commands.argument("difficulty", StringArgumentType.word())
									.executes(ctx -> startDuelCustom(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException(),
											"spartan", "classic", StringArgumentType.getString(ctx, "difficulty"), null, 0, null))
									.then(Commands.argument("wagerItem", StringArgumentType.word())
											.then(Commands.argument("prizeItem", StringArgumentType.word())
													.executes(ctx -> startDuelCustom(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException(),
															"spartan", "classic", StringArgumentType.getString(ctx, "difficulty"),
															StringArgumentType.getString(ctx, "wagerItem"), 1,
															StringArgumentType.getString(ctx, "prizeItem")))))))
					.then(Commands.literal("race")
							.executes(ctx -> startRace(ctx.getSource().getServer(), List.of(ctx.getSource().getPlayerOrException()), "normal"))
							.then(Commands.argument("difficulty", StringArgumentType.word())
									.executes(ctx -> startRace(ctx.getSource().getServer(), List.of(ctx.getSource().getPlayerOrException()),
											StringArgumentType.getString(ctx, "difficulty")))))
					.then(Commands.literal("siege")
							.executes(ctx -> startSiege(ctx.getSource().getServer(), List.of(ctx.getSource().getPlayerOrException()))))
					.then(Commands.literal("shop").executes(ctx -> {
						ServerPlayer sp = ctx.getSource().getPlayerOrException();
						SiegeSession ss = activeSiege;
						if (ss == null || ss.finished || !ss.players.contains(sp.getUUID())) {
							sp.sendSystemMessage(Component.literal("§cМагазин доступен только в Осаде Арены!"));
							return 0;
						}
						ServerPlayNetworking.send(sp, new OpenSiegeShopPayload(ss.coins.getOrDefault(sp.getUUID(), 0), ss.wave, ss.inBreak));
						return 1;
					}))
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

	public static void openDuelSetup(ServerPlayer sp) {
		if (activeDuel != null && !activeDuel.finished) {
			sp.sendSystemMessage(Component.literal("§cДуэль уже идёт! Наблюдать: §f/arcade spectate <ник>"));
			return;
		}
		if (ServerPlayNetworking.canSend(sp, OpenDuelSetupPayload.TYPE)) {
			ServerPlayNetworking.send(sp, new OpenDuelSetupPayload(1));
		}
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
		sendMusic(sp, "plaza");
		sp.sendOverlayMessage(Component.literal("§b§l[Площадь Мини-Игр] §fПорталы впереди §7| §d♪ Радио: [N] или /radio"));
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
		long expire = server.overworld().getGameTime() + 1200L;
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
				if (activeDuel == null) startDuelCustom(server, host, "spartan", "classic", inv.difficulty(), null, 0, null);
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
			viewer.teleportTo(arcade, DUEL_X + 0.5, BASE_Y + 12.0, 20.5, Set.of(), 180.0f, 30.0f, false);
		} else if ("race".equals(mode) && activeRace != null) {
			activeRace.spectators.add(viewer.getUUID());
			viewer.teleportTo(arcade, RACE_X + 20.0, BASE_Y + 18.0, 10.0, Set.of(), 0.0f, 40.0f, false);
		} else if ("siege".equals(mode) && activeSiege != null) {
			activeSiege.spectators.add(viewer.getUUID());
			viewer.teleportTo(arcade, SIEGE_X + 0.5, BASE_Y + 16.0, 28.0, Set.of(), 180.0f, 35.0f, false);
		}
		viewer.sendSystemMessage(Component.literal("§b[Наблюдатель] §fСмотришь матч игрока §e" + target.getName().getString() + "§7 • Выход: §f/arcade leave"));
		return 1;
	}

	public static void leaveArcade(MinecraftServer server, ServerPlayer sp, boolean disconnecting) {
		UUID uid = sp.getUUID();
		String kind = PLAYER_ACTIVE.remove(uid);
		if (kind == null) {
			if (!disconnecting) sp.sendSystemMessage(Component.literal("§7Ты не находишься в мини-игре."));
			return;
		}
		if (activeDuel != null) {
			activeDuel.spectators.remove(uid);
			if (activeDuel.players.remove(uid) && !activeDuel.finished) {
				finishDuel(server, false);
			}
		}
		if (activeRace != null) {
			activeRace.spectators.remove(uid);
			RacerState leaving = null;
			for (RacerState r : activeRace.racers) {
				if (r.id.equals(uid)) { leaving = r; break; }
			}
			if (leaving != null) {
				activeRace.racers.remove(leaving);
				ServerLevel arcade = server.getLevel(GameModeManager.ARCADEDIM);
				if (arcade != null && leaving.pigId != null) {
					Entity p = arcade.getEntity(leaving.pigId);
					if (p != null) p.discard();
				}
				boolean anyHuman = activeRace.racers.stream().anyMatch(r -> !r.isBot);
				if (!anyHuman) cleanupRace(server);
			}
		}
		if (activeSiege != null) {
			activeSiege.spectators.remove(uid);
			activeSiege.tempSymbiote.remove(uid);
			activeSiege.eliminated.add(uid);
			if (activeSiege.players.remove(uid) && activeSiege.players.isEmpty() && !activeSiege.finished) {
				cleanupSiege(server);
			}
		}
		if (!disconnecting) {
			restorePlayer(server, sp, null, 0, null, 0, false);
			sp.sendSystemMessage(Component.literal("§e[Аркада] §fТы вышел из мини-игры; профиль восстановлен."));
		} else {
			PLAYER_ORIGINS.remove(uid);
		}
	}

	// =========================================================================
	// Safe Profile Isolation Helper
	// =========================================================================

	private static void stashAndEnterArcade(MinecraftServer server, ServerPlayer sp, double x, double y, double z, String kind) {
		GameModeManager.Mode prev = GameModeManager.getMode(sp.level());
		GameModeManager.saveLiveProfileIfInLiveMode(server, sp);
		PLAYER_ORIGINS.put(sp.getUUID(), prev);
		PLAYER_ACTIVE.put(sp.getUUID(), kind);
		boolean fromLive = (prev == GameModeManager.Mode.FUN || prev == GameModeManager.Mode.FULL);
		GameModeManager.beginArcade(sp, x, y, z, fromLive);
	}

	private static void restorePlayer(MinecraftServer server, ServerPlayer sp, Item refundItem, int refundCount,
									  Item prizeItem, int prizeCount, boolean showMsg) {
		UUID uid = sp.getUUID();
		PLAYER_ACTIVE.remove(uid);
		GameModeManager.Mode origin = PLAYER_ORIGINS.remove(uid);
		sp.stopRiding();
		sp.removeAllEffects();
		sp.getInventory().clearContent();
		sp.setHealth(sp.getMaxHealth());
		if (origin == GameModeManager.Mode.FUN || origin == GameModeManager.Mode.FULL) {
			GameModeManager.switchMode(server, sp, origin, false);
			if (refundItem != null && refundCount > 0) {
				giveSafe(sp, new ItemStack(refundItem, refundCount));
			}
			if (prizeItem != null && prizeCount > 0) {
				giveSafe(sp, new ItemStack(prizeItem, prizeCount));
			}
			sendMusic(sp, "stop");
		} else {
			GameModeManager.returnToHubFromArcade(server, sp);
			ServerLevel hub = server.getLevel(GameModeManager.HUB_DIM);
			if (hub != null) {
				sp.teleportTo(hub, ArcadePlazaBuilder.SPAWN_X, ArcadePlazaBuilder.SPAWN_Y, ArcadePlazaBuilder.SPAWN_Z, Set.of(), 0.0f, 3.0f, false);
			}
			sendMusic(sp, "plaza");
		}
		if (showMsg && prizeItem != null && prizeCount > 0) {
			sp.sendSystemMessage(Component.literal("§a§l[Аркада] §fНаграда выдана: §e" + prizeCount + "× " + new ItemStack(prizeItem).getHoverName().getString()));
		}
	}

	private static void giveSafe(ServerPlayer sp, ItemStack st) {
		if (!sp.getInventory().add(st)) {
			sp.spawnAtLocation(sp.level(), st);
		}
	}

	// =========================================================================
	// 1. AI DUEL v2 (6 Fighters + 5 PvP Styles + 4 Difficulties + r=24 Colosseum!)
	// =========================================================================

	public static int startDuelCustom(MinecraftServer server, ServerPlayer sp, String rawFighter, String rawKit,
									  String rawDiff, String wagerId, int wagerCount, String prizeId) {
		if (activeDuel != null && !activeDuel.finished) {
			sp.sendSystemMessage(Component.literal("§cДуэль уже идёт! Наблюдать: §f/arcade spectate <ник>"));
			return 0;
		}
		ServerLevel arcade = server.getLevel(GameModeManager.ARCADEDIM);
		if (arcade == null) return 0;

		String diff = normalizeDiff(rawDiff);
		int level = diffLevel(diff);
		String fighter = normalizeFighter(rawFighter);
		String kit = normalizeKit(rawKit);

		Item wagerItem = null, prizeItem = null;
		int finalWager = 0, finalPrize = 0;
		if (wagerId != null && prizeId != null) {
			wagerItem = resolveAllowlisted(wagerId);
			prizeItem = resolveAllowlisted(prizeId);
			if (wagerItem == null || prizeItem == null) {
				sp.sendSystemMessage(Component.literal("§cРазрешены только предметы из списка ставок."));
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

		preloadChunks(arcade, DUEL_X, 0, 2);
		buildDuelArena(arcade);
		purgeArenaEntities(arcade, DUEL_X, 0, 28);
		activeDuel = new DuelSession(fighter, kit, diff, level, finalWager > 0 ? sp.getUUID() : null, wagerItem, finalWager, prizeItem, finalPrize);
		activeDuel.players.add(sp.getUUID());
		stashAndEnterArcade(server, sp, DUEL_X + 0.5, BASE_Y + 1.1, -15.5, "duel");
		sp.setYRot(0.0f);
		sp.setGameMode(GameType.ADVENTURE);
		equipDuelKit(sp, kit, level);

		Mob opponent = spawnDuelFighter(arcade, fighter, level);
		if (opponent != null) {
			opponent.addTag(TAG_MINIGAME_ENTITY);
			opponent.setPos(DUEL_X + 0.5, BASE_Y + 1.1, 15.5);
			opponent.setYRot(180.0f);
			opponent.setNoAi(true); // Frozen cleanly during 3-2-1 countdown!
			activeDuel.botId = opponent.getUUID();
			arcade.addFreshEntity(opponent);
		}

		sendMusic(sp, "battle");
		sp.sendSystemMessage(Component.literal("§6§l[ДУЭЛЬ С ИИ] §fПротивник: §e" + fighterNameRu(fighter)
				+ " §7| PvP: §b" + kitNameRu(kit) + " §7| Сложность: §c" + diffRu(level)
				+ " §7| §d♪ Радио: [N]"));
		return 1;
	}

	private static Mob spawnDuelFighter(ServerLevel arcade, String fighter, int level) {
		String actual = fighter;
		if ("random".equals(actual)) {
			String[] pool = {"spartan", "buff", "scientist", "gigachad", "symbiote"};
			actual = pool[arcade.getRandom().nextInt(pool.length)];
		}
		double hpMult = switch (level) {
			case 1 -> 0.65;
			case 3 -> 1.45;
			case 4 -> 2.10;
			default -> 1.0;
		};
		Mob mob;
		double baseHp;
		switch (actual) {
			case "buff" -> {
				BuffVillagerEntity b = ModEntities.BUFF_VILLAGER.create(arcade, EntitySpawnReason.EVENT);
				if (b != null) b.setAppeased(false);
				mob = b;
				baseHp = 75.0;
			}
			case "scientist" -> {
				mob = ModEntities.ZOMBIE_SCIENTIST.create(arcade, EntitySpawnReason.EVENT);
				baseHp = 90.0;
			}
			case "gigachad" -> {
				GigachadZombieEntity g = ModEntities.GIGACHAD_ZOMBIE.create(arcade, EntitySpawnReason.EVENT);
				if (g != null && level >= 4) g.setAscended(true);
				mob = g;
				baseHp = 85.0;
			}
			case "symbiote" -> {
				SymbioteEntity s = ModEntities.SYMBIOTE.create(arcade, EntitySpawnReason.EVENT);
				if (s != null) {
					int[] vars = {0, 1, 3, 9};
					s.setVariant(vars[arcade.getRandom().nextInt(vars.length)]);
				}
				mob = s;
				baseHp = 95.0;
			}
			default -> {
				SpartanVillagerEntity sp = ModEntities.SPARTAN_VILLAGER.create(arcade, EntitySpawnReason.EVENT);
				if (sp != null) sp.setAppeased(false);
				mob = sp;
				baseHp = 65.0;
			}
		}
		if (mob == null) return null;

		double hp = Math.round(baseHp * hpMult);
		var maxHp = mob.getAttribute(Attributes.MAX_HEALTH);
		if (maxHp != null) maxHp.setBaseValue(hp);
		mob.setHealth((float) hp);
		mob.setCustomName(Component.literal("§6§l" + fighterNameRu(actual) + " §7[" + diffRu(level) + "]"));
		mob.setCustomNameVisible(true);
		if ("spartan".equals(actual)) {
			mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(level >= 4 ? Items.NETHERITE_HELMET : (level >= 3 ? Items.DIAMOND_HELMET : (level >= 2 ? Items.IRON_HELMET : Items.LEATHER_HELMET))));
			mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(level >= 4 ? Items.NETHERITE_CHESTPLATE : (level >= 3 ? Items.DIAMOND_CHESTPLATE : (level >= 2 ? Items.IRON_CHESTPLATE : Items.LEATHER_CHESTPLATE))));
			mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(level >= 4 ? Items.NETHERITE_SWORD : (level >= 3 ? Items.DIAMOND_SWORD : (level >= 2 ? Items.IRON_SWORD : Items.STONE_SWORD))));
			if (level >= 2) mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		}
		return mob;
	}

	private static void equipDuelKit(ServerPlayer sp, String kit, int level) {
		switch (kit) {
			case "axe" -> {
				sp.getInventory().setItem(0, new ItemStack(level >= 3 ? Items.NETHERITE_AXE : Items.DIAMOND_AXE));
				sp.getInventory().setItem(1, new ItemStack(Items.CROSSBOW));
				sp.getInventory().setItem(2, new ItemStack(Items.ARROW, 24));
				sp.getInventory().setItem(3, new ItemStack(Items.GOLDEN_APPLE, 4));
				sp.getInventory().setItem(4, new ItemStack(Items.COOKED_BEEF, 12));
				sp.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
				equipArmor(sp, level >= 3 ? 2 : 1);
			}
			case "netherite" -> {
				sp.getInventory().setItem(0, new ItemStack(Items.NETHERITE_SWORD));
				sp.getInventory().setItem(1, new ItemStack(Items.NETHERITE_AXE));
				sp.getInventory().setItem(2, new ItemStack(Items.BOW));
				sp.getInventory().setItem(3, new ItemStack(Items.ARROW, 32));
				sp.getInventory().setItem(4, new ItemStack(Items.GOLDEN_APPLE, 6));
				sp.getInventory().setItem(5, new ItemStack(Items.COOKED_BEEF, 16));
				sp.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
				equipArmor(sp, 3);
				sp.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * 180, 1));
				sp.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 20 * 180, 0));
			}
			case "symbiote" -> {
				sp.getInventory().setItem(0, new ItemStack(ModItems.SHADOW_BLADE));
				sp.getInventory().setItem(1, new ItemStack(ModItems.VOID_HARPOON));
				sp.getInventory().setItem(2, new ItemStack(Items.GOLDEN_APPLE, 5));
				sp.getInventory().setItem(3, new ItemStack(Items.COOKED_BEEF, 12));
				equipArmor(sp, 2);
				sp.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 20 * 180, 1));
				sp.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * 180, 1));
				sp.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 20 * 180, 1));
				sp.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 180, 1));
				sp.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 20 * 180, 0));
			}
			case "ranged" -> {
				sp.getInventory().setItem(0, new ItemStack(Items.BOW));
				sp.getInventory().setItem(1, new ItemStack(Items.CROSSBOW));
				sp.getInventory().setItem(2, new ItemStack(Items.TRIDENT));
				sp.getInventory().setItem(3, new ItemStack(Items.IRON_SWORD));
				sp.getInventory().setItem(4, new ItemStack(Items.ARROW, 64));
				sp.getInventory().setItem(5, new ItemStack(Items.GOLDEN_APPLE, 4));
				sp.getInventory().setItem(6, new ItemStack(Items.COOKED_BEEF, 12));
				sp.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
				equipArmor(sp, 1);
				sp.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * 180, 1));
			}
			default -> { // classic
				sp.getInventory().setItem(0, new ItemStack(level >= 4 ? Items.NETHERITE_SWORD : (level >= 3 ? Items.DIAMOND_SWORD : Items.IRON_SWORD)));
				sp.getInventory().setItem(1, new ItemStack(Items.BOW));
				sp.getInventory().setItem(2, new ItemStack(Items.ARROW, 24));
				sp.getInventory().setItem(3, new ItemStack(Items.GOLDEN_APPLE, 4));
				sp.getInventory().setItem(4, new ItemStack(Items.COOKED_BEEF, 12));
				sp.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
				equipArmor(sp, level >= 4 ? 3 : (level >= 3 ? 2 : 1));
			}
		}
	}

	private static void equipArmor(ServerPlayer sp, int tier) {
		if (tier >= 3) {
			sp.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
			sp.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
			sp.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.NETHERITE_LEGGINGS));
			sp.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.NETHERITE_BOOTS));
		} else if (tier == 2) {
			sp.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
			sp.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
			sp.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
			sp.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
		} else {
			sp.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			sp.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
			sp.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
			sp.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
		}
	}

	private static void finishDuel(MinecraftServer server, boolean playerWon) {
		DuelSession ds = activeDuel;
		if (ds == null || ds.finished) return;
		ds.finished = true;
		ServerLevel arcade = server.getLevel(GameModeManager.ARCADEDIM);
		if (arcade != null) {
			if (ds.botId != null) {
				Entity bot = arcade.getEntity(ds.botId);
				if (bot != null) bot.discard();
			}
			purgeArenaEntities(arcade, DUEL_X, 0, 28);
		}
		for (UUID uid : new HashSet<>(ds.players)) {
			ServerPlayer sp = server.getPlayerList().getPlayer(uid);
			if (sp == null) continue;
			boolean isOwner = uid.equals(ds.wagerOwner);
			sp.sendSystemMessage(Component.literal(playerWon
					? "§a§l[ПОБЕДА В ДУЭЛИ!] §fТы одолел §e" + fighterNameRu(ds.fighter) + " §7[" + diffRu(ds.diffLevel) + "]!"
					: "§c§l[ПОРАЖЕНИЕ В ДУЭЛИ] §fПротивник оказался сильнее."));
			if (sp.isAlive()) {
				restorePlayer(server, sp,
						(playerWon && isOwner) ? ds.wagerItem : null, (playerWon && isOwner) ? ds.wagerCount : 0,
						(playerWon && isOwner) ? ds.prizeItem : null, (playerWon && isOwner) ? ds.prizeCount : 0,
						playerWon && isOwner);
			} else {
				PLAYER_ACTIVE.remove(uid);
			}
		}
		for (UUID sid : new HashSet<>(ds.spectators)) {
			ServerPlayer spec = server.getPlayerList().getPlayer(sid);
			if (spec != null) restorePlayer(server, spec, null, 0, null, 0, false);
		}
		activeDuel = null;
	}

	private static void buildDuelArena(ServerLevel arcade) {
		BlockPos marker = new BlockPos(DUEL_X, BASE_Y - 1, 0);
		// v2.4.2 marker = NETHERITE_BLOCK so it ALWAYS rebuilds over the tiny v2.3.0 r=14 GOLD_BLOCK arena!
		if (arcade.getBlockState(marker).is(Blocks.NETHERITE_BLOCK)) return;
		int rMax = 24;
		for (int dx = -rMax; dx <= rMax; dx++) {
			for (int dz = -rMax; dz <= rMax; dz++) {
				double d = Math.sqrt(dx * dx + dz * dz);
				if (d > rMax + 0.5) continue;
				for (int y = BASE_Y + 1; y <= BASE_Y + 14; y++) {
					arcade.setBlock(new BlockPos(DUEL_X + dx, y, dz), Blocks.AIR.defaultBlockState(), 3);
				}
				boolean wall = d >= rMax - 1.3;
				BlockState floor;
				if (wall) floor = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
				else if (d < 3.5) floor = Blocks.CHISELED_SANDSTONE.defaultBlockState();
				else if ((Math.abs(dx) + Math.abs(dz)) % 2 == 0) floor = Blocks.SMOOTH_SANDSTONE.defaultBlockState();
				else floor = Blocks.SANDSTONE.defaultBlockState();
				arcade.setBlock(new BlockPos(DUEL_X + dx, BASE_Y - 1, dz), Blocks.SMOOTH_BASALT.defaultBlockState(), 3);
				arcade.setBlock(new BlockPos(DUEL_X + dx, BASE_Y, dz), floor, 3);
				if (wall) {
					for (int y = BASE_Y + 1; y <= BASE_Y + 9; y++) {
						arcade.setBlock(new BlockPos(DUEL_X + dx, y, dz),
								y == BASE_Y + 9 ? Blocks.QUARTZ_SLAB.defaultBlockState()
										: (y % 3 == 0 ? Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState() : Blocks.DEEPSLATE_BRICKS.defaultBlockState()), 3);
					}
					if ((dx + dz) % 6 == 0) {
						arcade.setBlock(new BlockPos(DUEL_X + dx, BASE_Y + 6, dz), Blocks.SEA_LANTERN.defaultBlockState(), 3);
					}
				}
			}
		}
		// 8 tactical Colosseum cover pillars
		int[][] pillars = {{-9, -9}, {9, -9}, {-9, 9}, {9, 9}, {0, -8}, {0, 8}, {-12, 0}, {12, 0}};
		for (int[] p : pillars) {
			for (int y = BASE_Y + 1; y <= BASE_Y + 4; y++) {
				arcade.setBlock(new BlockPos(DUEL_X + p[0], y, p[1]),
						y == BASE_Y + 4 ? Blocks.LANTERN.defaultBlockState() : Blocks.QUARTZ_PILLAR.defaultBlockState(), 3);
			}
		}
		arcade.setBlock(marker, Blocks.NETHERITE_BLOCK.defaultBlockState(), 3);
	}

	// =========================================================================
	// 2. PIG RACE v2 — MARIO-KART TURBO EDITION (100% Void-Proof + Start Gate!)
	// =========================================================================

	public static int startRace(MinecraftServer server, List<ServerPlayer> humans, String rawDiff) {
		if (activeRace != null && !activeRace.finished) {
			for (ServerPlayer sp : humans) sp.sendSystemMessage(Component.literal("§cГонка уже идёт! Наблюдать: §f/arcade spectate <ник>"));
			return 0;
		}
		ServerLevel arcade = server.getLevel(GameModeManager.ARCADEDIM);
		if (arcade == null) return 0;

		preloadChunks(arcade, RACE_X + 16, 0, 4);
		buildPigRaceTrack(arcade);
		setRaceStartGate(arcade, true); // Solid RED stained glass starting gate!

		String diff = normalizeDiff(rawDiff);
		int level = diffLevel(diff);
		RaceSession rs = new RaceSession(diff, level);
		activeRace = rs;

		int lane = 0;
		for (ServerPlayer sp : humans) {
			double lx = RACE_X - 2.6 + lane * 1.8;
			Vec3 start = new Vec3(lx, BASE_Y + 1.05, -0.5);
			stashAndEnterArcade(server, sp, start.x, start.y, start.z, "race");
			sp.setGameMode(GameType.ADVENTURE);
			sp.getInventory().setItem(0, new ItemStack(Items.CARROT_ON_A_STICK));
			sp.setYRot(0.0f);

			RacerState st = new RacerState(sp.getUUID(), false, sp.getName().getString(), start, 0.36);
			rs.racers.add(st);
			Pig pig = spawnRacePig(arcade, start, null, st);
			if (pig != null) {
				sp.startRiding(pig, true, false);
			}
			sendMusic(sp, "race");
			sp.sendSystemMessage(Component.literal("§a§l[ТУРБО-ГОНКИ НА СВИНЬЯХ] §f2 круга • Управляй взглядом (держи удочку!) • §eПКМ — НИТРО-РЫВОК §7• Собирай §6орбы §7и жми §d[N] §7для радио!"));
			lane++;
		}

		// Spawn 3 named competitive AI Pig Racers (register pigId before addFreshEntity!)
		String[] botNames = {"§eТурбо-Хряк", "§bСвин-Молния", "§dКабан-Дрифтер"};
		double[] speedSpread = {0.295, 0.315, 0.330};
		int bots = Math.max(1, 4 - humans.size());
		for (int i = 0; i < bots; i++) {
			double lx = RACE_X - 2.6 + (lane + i) * 1.8;
			Vec3 start = new Vec3(lx, BASE_Y + 1.05, -0.5);
			String bName = botNames[i % botNames.length];
			double spd = speedSpread[i % speedSpread.length] + (level - 2) * 0.028;
			RacerState bst = new RacerState(UUID.randomUUID(), true, bName, start, Mth.clamp(spd, 0.24, 0.42));
			rs.racers.add(bst);
			Pig pig = spawnRacePig(arcade, start, bName, bst);
			if (pig == null) rs.racers.remove(bst);
		}
		return 1;
	}

	private static Pig spawnRacePig(ServerLevel arcade, Vec3 pos, String customName, RacerState owner) {
		Pig pig = EntityTypes.PIG.create(arcade, EntitySpawnReason.EVENT);
		if (pig == null) return null;
		pig.addTag(TAG_MINIGAME_ENTITY);
		pig.setPos(pos.x, pos.y, pos.z);
		pig.setYRot(0.0f);
		pig.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
		var step = pig.getAttribute(Attributes.STEP_HEIGHT);
		if (step != null) step.setBaseValue(1.6);
		var spd = pig.getAttribute(Attributes.MOVEMENT_SPEED);
		if (spd != null) spd.setBaseValue(0.38);
		if (customName != null) {
			pig.setCustomName(Component.literal(customName));
			pig.setCustomNameVisible(true);
		}
		owner.pigId = pig.getUUID();
		arcade.addFreshEntity(pig);
		return pig;
	}

	private static boolean tryTriggerRaceNitro(ServerLevel arcade, ServerPlayer sp) {
		RaceSession rs = activeRace;
		if (rs == null || rs.finished || rs.countdown > 0) return false;
		RacerState r = null;
		for (RacerState cand : rs.racers) {
			if (!cand.isBot && cand.id.equals(sp.getUUID())) { r = cand; break; }
		}
		if (r == null || r.pigId == null) return false;
		if (r.nitroCd > 0) {
			sp.sendOverlayMessage(Component.literal("§cНитро перезаряжается: §f" + String.format(Locale.ROOT, "%.1fс", r.nitroCd / 20.0)));
			return true;
		}
		Entity pig = arcade.getEntity(r.pigId);
		if (pig == null) return false;
		r.nitroCd = 70; // 3.5s cooldown!
		Vec3 look = sp.getLookAngle();
		Vec3 flat = new Vec3(look.x, 0.0, look.z);
		if (flat.lengthSqr() < 1e-4) flat = new Vec3(0, 0, 1);
		flat = flat.normalize();
		Vec3 surge = new Vec3(flat.x * 0.92, Math.max(0.12, pig.getDeltaMovement().y), flat.z * 0.92);
		pig.setDeltaMovement(surge);
		sp.connection.send(new ClientboundSetEntityMotionPacket(pig.getId(), surge));
		if (pig instanceof LivingEntity le) {
			le.addEffect(new MobEffectInstance(MobEffects.SPEED, 35, 3, false, false, false));
		}
		arcade.playSound(null, pig.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.4f, 1.35f);
		arcade.sendParticles(NITRO_FLAME, pig.getX(), pig.getY() + 0.4, pig.getZ(), 18, 0.35, 0.2, 0.35, 0.08);
		return true;
	}

	private static void setRaceStartGate(ServerLevel arcade, boolean closed) {
		BlockState state = closed ? Blocks.STAINED_GLASS.red().defaultBlockState() : Blocks.AIR.defaultBlockState();
		for (int dx = -4; dx <= 4; dx++) {
			for (int dy = 1; dy <= 4; dy++) {
				arcade.setBlock(new BlockPos(RACE_X + dx, BASE_Y + dy, 4), state, 3);
			}
		}
		if (!closed) {
			arcade.sendParticles(ParticleTypes.FIREWORK, RACE_X, BASE_Y + 2.5, 4.0, 32, 3.0, 1.2, 0.4, 0.14);
		}
	}

	private static void cleanupRace(MinecraftServer server) {
		RaceSession rs = activeRace;
		if (rs == null) return;
		ServerLevel arcade = server.getLevel(GameModeManager.ARCADEDIM);
		if (arcade != null) {
			for (RacerState r : rs.racers) {
				if (r.pigId != null) {
					Entity p = arcade.getEntity(r.pigId);
					if (p != null) p.discard();
				}
			}
			setRaceStartGate(arcade, false);
		}
		for (UUID sid : new HashSet<>(rs.spectators)) {
			ServerPlayer spec = server.getPlayerList().getPlayer(sid);
			if (spec != null) restorePlayer(server, spec, null, 0, null, 0, false);
		}
		activeRace = null;
	}

	/**
	 * Builds a 100% VOID-PROOF 9-block-wide Mario-Kart Race Circuit with dense 3x3 brush stamping,
	 * solid 3-block outer guardrails (ZERO gaps on curves!), jump ramps, crystal tunnel, blue-ice drift chicane,
	 * emerald turbo strips, and checkered start/finish arch!
	 */
	private static void buildPigRaceTrack(ServerLevel arcade) {
		BlockPos marker = new BlockPos(RACE_X, BASE_Y - 1, 0);
		if (arcade.getBlockState(marker).is(Blocks.DIAMOND_BLOCK)) return; // v2.4.0 Mario-Kart track!

		// 1. Wipe old track footprint cleanly first
		for (int dx = -38; dx <= 76; dx++) {
			for (int dz = -52; dz <= 52; dz++) {
				for (int dy = -6; dy <= 14; dy++) {
					BlockPos bp = new BlockPos(RACE_X + dx, BASE_Y + dy, dz);
					if (!arcade.getBlockState(bp).isAir()) {
						arcade.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
					}
				}
			}
		}

		// 2. First pass: build SOLID 3-block-tall outer guardrails & under-slab (w = -5..5)
		// 3. Second pass: carve road surface & headspace (w = -4..4) so walls NEVER block the road on tight bends!
		int count = RACE_WAYPOINTS.length;
		for (int pass = 0; pass < 2; pass++) {
			for (int i = 0; i < count; i++) {
				int[] a = RACE_WAYPOINTS[i];
				int[] b = RACE_WAYPOINTS[(i + 1) % count];
				stampTrackSegment(arcade, a[0], a[1], a[2], b[0], b[1], b[2], b[3], pass == 0);
			}
		}

		// 4. Grand Checkered Start/Finish Arch + Starting Grid at z = -3..4
		for (int dx = -4; dx <= 4; dx++) {
			for (int dz = -3; dz <= 3; dz++) {
				BlockState tile = ((dx + dz) & 1) == 0
						? Blocks.CONCRETE.white().defaultBlockState()
						: Blocks.CONCRETE.black().defaultBlockState();
				arcade.setBlock(new BlockPos(RACE_X + dx, BASE_Y, dz), dz == 0 ? tile
						: (Math.abs(dx) == 4 ? Blocks.CONCRETE.red().defaultBlockState() : Blocks.POLISHED_DEEPSLATE.defaultBlockState()), 3);
			}
		}
		for (int dy = 1; dy <= 6; dy++) {
			arcade.setBlock(new BlockPos(RACE_X - 5, BASE_Y + dy, 0), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
			arcade.setBlock(new BlockPos(RACE_X + 5, BASE_Y + dy, 0), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
		}
		for (int dx = -5; dx <= 5; dx++) {
			arcade.setBlock(new BlockPos(RACE_X + dx, BASE_Y + 6, 0),
					(dx & 1) == 0 ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.SEA_LANTERN.defaultBlockState(), 3);
		}
		arcade.setBlock(marker, Blocks.DIAMOND_BLOCK.defaultBlockState(), 3);
	}

	private static void stampTrackSegment(ServerLevel arcade, int x0, int y0, int z0, int x1, int y1, int z1,
										  int zoneType, boolean wallPass) {
		double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
		double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
		int steps = Math.max(8, (int) Math.ceil(dist * 2.8));
		double horiz = Math.max(1.0, Math.sqrt(dx * dx + dz * dz));
		double rx = -dz / horiz, rz = dx / horiz;

		for (int s = 0; s <= steps; s++) {
			double t = s / (double) steps;
			double cx = RACE_X + x0 + dx * t;
			double cy = BASE_Y + y0 + dy * t;
			double cz = z0 + dz * t;
			int iy = (int) Math.round(cy);

			if (wallPass) {
				// Thick outer safety walls at w = ±5 and ±6 (ZERO diagonal gaps!)
				for (int side : new int[]{-1, 1}) {
					for (int off = 5; off <= 6; off++) {
						int wx = (int) Math.round(cx + rx * side * off);
						int wz = (int) Math.round(cz + rz * side * off);
						arcade.setBlock(new BlockPos(wx, iy, wz), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 3);
						arcade.setBlock(new BlockPos(wx, iy + 1, wz),
								zoneType == 2 ? Blocks.QUARTZ_BRICKS.defaultBlockState() : Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
						arcade.setBlock(new BlockPos(wx, iy + 2, wz),
								zoneType == 3 ? Blocks.AMETHYST_BLOCK.defaultBlockState() : Blocks.DEEPSLATE_TILES.defaultBlockState(), 3);
						arcade.setBlock(new BlockPos(wx, iy + 3, wz),
								(s % 6 == 0) ? Blocks.SEA_LANTERN.defaultBlockState()
										: (side > 0 ? Blocks.STAINED_GLASS.cyan().defaultBlockState() : Blocks.STAINED_GLASS.orange().defaultBlockState()), 3);
					}
				}
				// Tunnel ceiling arch in Crystal Cavern
				if (zoneType == 3 && s % 2 == 0) {
					for (int w = -5; w <= 5; w++) {
						int tx = (int) Math.round(cx + rx * w);
						int tz = (int) Math.round(cz + rz * w);
						arcade.setBlock(new BlockPos(tx, iy + 5, tz),
								Math.abs(w) <= 1 && s % 6 == 0 ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
					}
				}
			} else {
				// Road surface & clear headspace (w = -4..4)
				boolean isTurboBand = (zoneType == 1) && s >= steps / 2 - 2 && s <= steps / 2 + 2;
				boolean isJumpRamp = (zoneType == 2) && s >= steps / 2 - 1 && s <= steps / 2 + 2;
				for (int w = -4; w <= 4; w++) {
					int bx = (int) Math.round(cx + rx * w);
					int bz = (int) Math.round(cz + rz * w);
					BlockState floor;
					if (Math.abs(w) == 4) {
						floor = ((s / 2) & 1) == 0 ? Blocks.CONCRETE.red().defaultBlockState() : Blocks.CONCRETE.white().defaultBlockState();
					} else if (isJumpRamp && Math.abs(w) <= 2) {
						floor = Blocks.SLIME_BLOCK.defaultBlockState();
					} else if (isTurboBand && Math.abs(w) <= 2) {
						floor = Blocks.EMERALD_BLOCK.defaultBlockState();
					} else if (zoneType == 4) {
						floor = Blocks.BLUE_ICE.defaultBlockState();
					} else if (zoneType == 2) {
						floor = Blocks.SMOOTH_QUARTZ.defaultBlockState();
					} else if (zoneType == 3) {
						floor = Math.abs(w) <= 1 ? Blocks.PURPUR_BLOCK.defaultBlockState() : Blocks.POLISHED_DEEPSLATE.defaultBlockState();
					} else {
						floor = Math.abs(w) <= 1 ? Blocks.POLISHED_ANDESITE.defaultBlockState() : Blocks.CONCRETE.gray().defaultBlockState();
					}
					// Stamp 2-block-thick floor so no pig clips through sloped steps
					arcade.setBlock(new BlockPos(bx, iy - 1, bz), Blocks.SMOOTH_BASALT.defaultBlockState(), 3);
					arcade.setBlock(new BlockPos(bx, iy, bz), floor, 3);
					for (int airY = 1; airY <= 4; airY++) {
						arcade.setBlock(new BlockPos(bx, iy + airY, bz), Blocks.AIR.defaultBlockState(), 3);
					}
				}
			}
		}
	}

	// =========================================================================
	// 3. ARENA SIEGE v2 — MASSIVE r=38 COLOSSEUM + SHOPKEEPER VILLAGER + DEATH END!
	// =========================================================================

	public static int startSiege(MinecraftServer server, List<ServerPlayer> team) {
		if (activeSiege != null && !activeSiege.finished) {
			for (ServerPlayer sp : team) sp.sendSystemMessage(Component.literal("§cОсада Арены уже идёт! Наблюдать: §f/arcade spectate <ник>"));
			return 0;
		}
		ServerLevel arcade = server.getLevel(GameModeManager.ARCADEDIM);
		if (arcade == null) return 0;

		preloadChunks(arcade, SIEGE_X, 0, 3);
		buildSiegeArena(arcade);
		// Purge ALL leftover mobs, old shopkeepers, turrets & stray entities from prior runs or restarts!
		purgeArenaEntities(arcade, SIEGE_X, 0, 48);
		SiegeSession ss = new SiegeSession();
		activeSiege = ss;

		// Spawn Invincible Shopkeeper Villager inside the North Pavilion!
		Villager shopkeeper = EntityTypes.VILLAGER.create(arcade, EntitySpawnReason.EVENT);
		if (shopkeeper != null) {
			shopkeeper.addTag(TAG_MINIGAME_ENTITY);
			shopkeeper.addTag(TAG_SIEGE_SHOPKEEPER);
			shopkeeper.setNoAi(true);
			shopkeeper.setPos(SIEGE_X + 0.5, BASE_Y + 1.0, -12.5);
			shopkeeper.setYRot(0.0f);
			shopkeeper.setYHeadRot(0.0f);
			shopkeeper.setCustomName(Component.literal("§6§lТорговец Арены §e[ПКМ — Магазин]"));
			shopkeeper.setCustomNameVisible(true);
			ss.shopkeeperId = shopkeeper.getUUID();
			arcade.addFreshEntity(shopkeeper);
		}

		for (ServerPlayer sp : team) {
			ss.players.add(sp.getUUID());
			ss.coins.put(sp.getUUID(), 80); // starter coins!
			stashAndEnterArcade(server, sp, SIEGE_X + 0.5, BASE_Y + 1.1, -6.5, "siege");
			sp.setYRot(180.0f);
			sp.setGameMode(GameType.ADVENTURE);
			sp.getInventory().setItem(0, new ItemStack(Items.IRON_SWORD));
			sp.getInventory().setItem(1, new ItemStack(Items.COOKED_BEEF, 8));
			sp.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
			sp.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
			sendMusic(sp, "battle");
			sp.sendSystemMessage(Component.literal("§d§l[ОСАДА АРЕНЫ] §fОгромная крепость! Покупай оружие, броню, турели и симбиотов у §6§lТорговца Арены (ПКМ) §fпрямо перед тобой! §7| ♪ Радио: §d[N]"));
		}
		return 1;
	}

	private static boolean allSiegePlayersEliminated(MinecraftServer server, SiegeSession ss) {
		for (UUID uid : ss.players) {
			if (ss.eliminated.contains(uid)) continue;
			ServerPlayer sp = server.getPlayerList().getPlayer(uid);
			if (sp != null && sp.isAlive() && !sp.hasDisconnected() && GameModeManager.isArcade(sp.level())) {
				return false;
			}
		}
		return true;
	}

	private static void finishSiegeDefeat(MinecraftServer server) {
		SiegeSession ss = activeSiege;
		if (ss == null || ss.finished) return;
		ss.finished = true;
		int cleared = ss.wavesCleared;
		int currentWave = Math.max(1, ss.wave);

		for (UUID uid : new HashSet<>(ss.players)) {
			ServerPlayer sp = server.getPlayerList().getPlayer(uid);
			if (sp == null) continue;
			sp.sendSystemMessage(Component.literal("§c§l[ОСАДА ОКОНЧЕНА — ПОРАЖЕНИЕ!] §fТы пал на волне §e" + currentWave + "§f (пройдено волн: §a" + cleared + "§f)."));
			if (sp.isAlive()) {
				restorePlayer(server, sp, null, 0, cleared >= 3 ? Items.EMERALD : null, cleared >= 3 ? cleared : 0, cleared >= 3);
			} else {
				PLAYER_ACTIVE.remove(uid);
			}
		}
		cleanupSiege(server);
	}

	private static int buySiegeItem(MinecraftServer server, ServerPlayer sp, String raw) {
		SiegeSession ss = activeSiege;
		if (ss == null || ss.finished || !ss.players.contains(sp.getUUID()) || ss.eliminated.contains(sp.getUUID())) {
			sp.sendSystemMessage(Component.literal("§cМагазин работает только внутри матча «Осада Арены»!"));
			return 0;
		}
		String key = raw.toLowerCase(Locale.ROOT);
		int bal = ss.coins.getOrDefault(sp.getUUID(), 0);
		int cost = switch (key) {
			case "food" -> 15;
			case "shield" -> 20;
			case "potion" -> 25;
			case "buff" -> 35;
			case "iron" -> 35;
			case "gapple" -> 40;
			case "bow" -> 45;
			case "armor_iron" -> 50;
			case "diamond" -> 80;
			case "turret" -> 90;
			case "egapple" -> 95;
			case "armor_diamond" -> 110;
			case "venom" -> 120;
			case "shadow" -> 130;
			case "netherite" -> 140;
			case "scythe" -> 160;
			case "carnage" -> 170;
			case "armor_netherite" -> 180;
			case "scorn" -> 220;
			case "hybrid" -> 300;
			default -> -1;
		};
		if (cost < 0) return 0;
		if (bal < cost) {
			sp.sendOverlayMessage(Component.literal("§cНедостаточно монет! Нужно §e" + cost + "§c, у тебя §f" + bal));
			sp.level().playSound(null, sp.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1.0f, 1.0f);
			return 0;
		}
		ss.coins.put(sp.getUUID(), bal - cost);
		ServerLevel arcade = sp.level();
		switch (key) {
			case "food" -> giveSafe(sp, new ItemStack(Items.COOKED_BEEF, 8));
			case "shield" -> sp.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
			case "potion" -> {
				sp.setHealth(sp.getMaxHealth());
				sp.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
			}
			case "buff" -> {
				sp.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 20 * 60, 1));
				sp.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * 60, 1));
			}
			case "gapple" -> giveSafe(sp, new ItemStack(Items.GOLDEN_APPLE, 3));
			case "egapple" -> giveSafe(sp, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 1));
			case "iron" -> giveSafe(sp, new ItemStack(Items.IRON_SWORD));
			case "diamond" -> giveSafe(sp, new ItemStack(Items.DIAMOND_SWORD));
			case "netherite" -> giveSafe(sp, new ItemStack(Items.NETHERITE_SWORD));
			case "shadow" -> giveSafe(sp, new ItemStack(ModItems.SHADOW_BLADE));
			case "scythe" -> giveSafe(sp, new ItemStack(ModItems.INFECTION_SCYTHE));
			case "bow" -> { giveSafe(sp, new ItemStack(Items.BOW)); giveSafe(sp, new ItemStack(Items.ARROW, 32)); }
			case "armor_iron" -> equipArmor(sp, 1);
			case "armor_diamond" -> equipArmor(sp, 2);
			case "armor_netherite" -> equipArmor(sp, 3);
			case "turret" -> giveSafe(sp, new ItemStack(ModItems.AUTO_TURRET_ITEM));
			case "venom" -> applyTempSiegeSymbiote(sp, 0, ss);
			case "carnage" -> applyTempSiegeSymbiote(sp, 1, ss);
			case "scorn" -> applyTempSiegeSymbiote(sp, 9, ss);
			case "hybrid" -> applyTempSiegeSymbiote(sp, 10, ss);
		}
		arcade.playSound(null, sp.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0f, 1.35f);
		arcade.playSound(null, sp.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.9f, 1.15f);
		sp.sendOverlayMessage(Component.literal("§aКуплено! §7Осталось монет: §6" + (bal - cost)));
		return 1;
	}

	private static void applyTempSiegeSymbiote(ServerPlayer sp, int variant, SiegeSession ss) {
		ss.tempSymbiote.put(sp.getUUID(), variant);
		sp.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 20 * 180, variant >= 9 ? 2 : 1));
		sp.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 20 * 180, variant >= 10 ? 1 : 0));
		sp.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 180, 1));
		sp.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * 180, 1));
		sp.sendSystemMessage(Component.literal("§d[СИМБИОТ НА МАТЧ] §fВременная боевая оболочка активирована (исчезнет после выхода из Осады!)."));
	}

	private static void spawnSiegeWave(ServerLevel arcade, SiegeSession ss) {
		ss.wave++;
		ss.inBreak = false;
		// Spawn waves through the 4 massive Colosseum spawn gates (radius 31!)
		int[][] gates = {{0, 31}, {0, -31}, {31, 0}, {-31, 0}};
		int count = 3 + ss.wave * 2; // Wave 1: 5, Wave 2: 7, Wave 3: 9+Boss (balanced!)
		for (int i = 0; i < count; i++) {
			int[] g = gates[i % gates.length];
			double jx = (arcade.getRandom().nextDouble() - 0.5) * 6.0;
			double jz = (arcade.getRandom().nextDouble() - 0.5) * 6.0;
			double sx = SIEGE_X + g[0] + jx;
			double sz = g[1] + jz;
			Mob mob;
			if (i % 6 == 0 && ss.wave >= 2) {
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
				ss.activeEnemies.add(mob.getUUID());
				arcade.addFreshEntity(mob);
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
				boss.setPos(SIEGE_X + 0.5, BASE_Y + 2.0, 29.0);
				ss.activeEnemies.add(boss.getUUID());
				arcade.addFreshEntity(boss);
			}
		}

		for (UUID uid : ss.players) {
			if (ss.eliminated.contains(uid)) continue;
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
			if (ss.shopkeeperId != null) {
				Entity shop = arcade.getEntity(ss.shopkeeperId);
				if (shop != null) shop.discard();
			}
			purgeArenaEntities(arcade, SIEGE_X, 0, 48);
		}
		for (UUID sid : new HashSet<>(ss.spectators)) {
			ServerPlayer spec = server.getPlayerList().getPlayer(sid);
			if (spec != null) restorePlayer(server, spec, null, 0, null, 0, false);
		}
		activeSiege = null;
	}

	/**
	 * MASSIVE r=38 (77x77!) Multi-Tier Colosseum Fortress for Arena Siege v2.4.0:
	 *  - 4 monster spawn gates (N/S/E/W), 4 climbable sniper towers, 8 tactical pillars & barricades,
	 *  - Illuminated North Shop Pavilion for the Shopkeeper Villager at (SIEGE_X, BASE_Y, -12)!
	 */
	private static void buildSiegeArena(ServerLevel arcade) {
		BlockPos marker = new BlockPos(SIEGE_X, BASE_Y - 1, 0);
		if (arcade.getBlockState(marker).is(Blocks.LODESTONE)) return; // v2.4.0 MASSIVE fortress!

		int rMax = 38;
		for (int dx = -rMax; dx <= rMax; dx++) {
			for (int dz = -rMax; dz <= rMax; dz++) {
				double d = Math.sqrt(dx * dx + dz * dz);
				if (d > rMax + 0.5) continue;
				for (int y = BASE_Y + 1; y <= BASE_Y + 14; y++) {
					arcade.setBlock(new BlockPos(SIEGE_X + dx, y, dz), Blocks.AIR.defaultBlockState(), 3);
				}
				boolean wall = d >= rMax - 1.4;
				BlockState floor;
				if (wall) floor = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
				else if (d < 5.0) floor = ((dx + dz) & 1) == 0 ? Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState() : Blocks.SEA_LANTERN.defaultBlockState();
				else if (Math.abs(dx) <= 2 || Math.abs(dz) <= 2) floor = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
				else floor = ((dx / 3 + dz / 3) & 1) == 0 ? Blocks.DEEPSLATE_TILES.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState();

				arcade.setBlock(new BlockPos(SIEGE_X + dx, BASE_Y - 1, dz), Blocks.SMOOTH_BASALT.defaultBlockState(), 3);
				arcade.setBlock(new BlockPos(SIEGE_X + dx, BASE_Y, dz), floor, 3);

				if (wall) {
					for (int y = BASE_Y + 1; y <= BASE_Y + 11; y++) {
						BlockState ws = (y == BASE_Y + 11)
								? (((dx + dz) & 1) == 0 ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState())
								: ((y == BASE_Y + 6 && (dx + dz) % 6 == 0) ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.DEEPSLATE_BRICKS.defaultBlockState());
						arcade.setBlock(new BlockPos(SIEGE_X + dx, y, dz), ws, 3);
					}
				}
			}
		}

		// 4 Grand Monster Spawn Gate Arches (N/S/E/W at dist 34)
		int[][] gates = {{0, 34}, {0, -34}, {34, 0}, {-34, 0}};
		for (int[] g : gates) {
			for (int off = -3; off <= 3; off++) {
				int gx = SIEGE_X + g[0] + (g[0] == 0 ? off : 0);
				int gz = g[1] + (g[1] == 0 ? off : 0);
				if (Math.abs(off) == 3) {
					for (int y = BASE_Y + 1; y <= BASE_Y + 6; y++) {
						arcade.setBlock(new BlockPos(gx, y, gz), Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState(), 3);
					}
					arcade.setBlock(new BlockPos(gx, BASE_Y + 7, gz), Blocks.SHROOMLIGHT.defaultBlockState(), 3);
				} else {
					arcade.setBlock(new BlockPos(gx, BASE_Y + 6, gz), Blocks.CRYING_OBSIDIAN.defaultBlockState(), 3);
				}
			}
		}

		// 4 Climbable Corner Sniper Towers (at ±19, ±19) with safe staircase access!
		int[][] towers = {{-19, -19}, {19, -19}, {-19, 19}, {19, 19}};
		for (int[] tw : towers) {
			int tx = SIEGE_X + tw[0], tz = tw[1];
			for (int ox = -2; ox <= 2; ox++) {
				for (int oz = -2; oz <= 2; oz++) {
					boolean edge = Math.abs(ox) == 2 || Math.abs(oz) == 2;
					arcade.setBlock(new BlockPos(tx + ox, BASE_Y + 4, tz + oz), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 3);
					if (edge && (Math.abs(ox) + Math.abs(oz)) % 2 == 0) {
						arcade.setBlock(new BlockPos(tx + ox, BASE_Y + 5, tz + oz), Blocks.STONE_BRICK_WALL.defaultBlockState(), 3);
					}
					if (Math.abs(ox) == 2 && Math.abs(oz) == 2) {
						for (int y = BASE_Y + 1; y <= BASE_Y + 3; y++) {
							arcade.setBlock(new BlockPos(tx + ox, y, tz + oz), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
						}
						arcade.setBlock(new BlockPos(tx + ox, BASE_Y + 6, tz + oz), Blocks.LANTERN.defaultBlockState(), 3);
					}
				}
			}
			// Walkable stepped ramp facing arena center
			int stepDirX = tw[0] > 0 ? -1 : 1;
			for (int st = 1; st <= 4; st++) {
				int sx = tx + stepDirX * (2 + (5 - st));
				for (int h = 1; h <= st; h++) {
					arcade.setBlock(new BlockPos(sx, BASE_Y + h, tz), Blocks.STONE_BRICKS.defaultBlockState(), 3);
					arcade.setBlock(new BlockPos(sx, BASE_Y + h, tz + (tw[1] > 0 ? -1 : 1)), Blocks.STONE_BRICKS.defaultBlockState(), 3);
				}
			}
		}

		// 8 Mid-field Tactical Pillars & Cover Barricades
		int[][] cover = {{-11, 0}, {11, 0}, {0, 13}, {-14, 10}, {14, 10}, {-14, -10}, {14, -10}, {0, 23}};
		for (int[] c : cover) {
			int cx = SIEGE_X + c[0], cz = c[1];
			for (int y = BASE_Y + 1; y <= BASE_Y + 4; y++) {
				arcade.setBlock(new BlockPos(cx, y, cz),
						y == BASE_Y + 4 ? Blocks.LANTERN.defaultBlockState() : Blocks.QUARTZ_PILLAR.defaultBlockState(), 3);
			}
			arcade.setBlock(new BlockPos(cx - 1, BASE_Y + 1, cz), Blocks.DEEPSLATE_TILE_WALL.defaultBlockState(), 3);
			arcade.setBlock(new BlockPos(cx + 1, BASE_Y + 1, cz), Blocks.DEEPSLATE_TILE_WALL.defaultBlockState(), 3);
		}

		// Illuminated Shopkeeper Pavilion at (SIEGE_X, BASE_Y, -12)
		int sx = SIEGE_X, sz = -12;
		for (int ox = -2; ox <= 2; ox++) {
			for (int oz = -2; oz <= 2; oz++) {
				arcade.setBlock(new BlockPos(sx + ox, BASE_Y, sz + oz), Blocks.SMOOTH_QUARTZ.defaultBlockState(), 3);
				arcade.setBlock(new BlockPos(sx + ox, BASE_Y + 4, sz + oz),
						(ox == 0 && oz == 0) ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.GOLD_BLOCK.defaultBlockState(), 3);
				if (Math.abs(ox) == 2 && Math.abs(oz) == 2) {
					for (int y = BASE_Y + 1; y <= BASE_Y + 3; y++) {
						arcade.setBlock(new BlockPos(sx + ox, y, sz + oz), Blocks.QUARTZ_PILLAR.defaultBlockState(), 3);
					}
				}
			}
		}
		// Front counter slab so the Villager looks like a real market merchant!
		arcade.setBlock(new BlockPos(sx - 1, BASE_Y + 1, sz + 1), Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState(), 3);
		arcade.setBlock(new BlockPos(sx, BASE_Y + 1, sz + 1), Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState(), 3);
		arcade.setBlock(new BlockPos(sx + 1, BASE_Y + 1, sz + 1), Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState(), 3);

		arcade.setBlock(marker, Blocks.LODESTONE.defaultBlockState(), 3);
	}

	// =========================================================================
	// Master Tick Loop
	// =========================================================================

	private static void tick(MinecraftServer server) {
		ServerLevel arcade = server.getLevel(GameModeManager.ARCADEDIM);
		if (arcade == null) return;

		tickDuel(server, arcade);
		tickRace(server, arcade);
		tickSiege(server, arcade);
	}

	private static void tickDuel(MinecraftServer server, ServerLevel arcade) {
		if (activeDuel == null || activeDuel.finished) return;
		DuelSession ds = activeDuel;

		// Safety: if all human players died or left arcade dimension, end immediately!
		// Also snap back inside the Colosseum if a player ever clips outside or drops below the floor!
		boolean anyAlive = false;
		for (UUID uid : ds.players) {
			ServerPlayer sp = server.getPlayerList().getPlayer(uid);
			if (sp != null && sp.isAlive() && !sp.hasDisconnected() && GameModeManager.isArcade(sp.level())) {
				anyAlive = true;
				double distSq = (sp.getX() - (DUEL_X + 0.5)) * (sp.getX() - (DUEL_X + 0.5)) + sp.getZ() * sp.getZ();
				if (sp.getY() < BASE_Y - 2.0 || distSq > 22.8 * 22.8) {
					sp.teleportTo(arcade, DUEL_X + 0.5, BASE_Y + 1.1, 0.5, Set.of(), sp.getYRot(), sp.getXRot(), false);
					sp.setDeltaMovement(Vec3.ZERO);
					sp.fallDistance = 0.0f;
				}
				break;
			}
		}
		if (!anyAlive) {
			finishDuel(server, false);
			return;
		}

		if (ds.countdown > 0) {
			ds.countdown--;
			if (ds.countdown % 20 == 0 || ds.countdown == 0) {
				int sec = ds.countdown / 20;
				for (UUID uid : ds.players) {
					ServerPlayer sp = server.getPlayerList().getPlayer(uid);
					if (sp != null) {
						sp.sendOverlayMessage(Component.literal(ds.countdown == 0 ? "§a§l⚔ БОЙ!" : "§e§lДуэль через: §f" + (sec + 1)));
						arcade.playSound(null, sp.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS,
								1.2f, ds.countdown == 0 ? 1.6f : (0.75f + (2 - sec) * 0.2f));
					}
				}
			}
			if (ds.countdown == 0 && ds.botId != null && arcade.getEntity(ds.botId) instanceof Mob bot) {
				bot.setNoAi(false);
				arcade.playSound(null, bot.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 1.3f, 1.05f);
			}
			return;
		}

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
					if (ds.elapsed % 10 == 0) {
						sp.sendOverlayMessage(Component.literal("§6" + fighterNameRu(ds.fighter) + " §7[" + diffRu(ds.diffLevel) + "] §c"
								+ Math.round(bot.getHealth()) + "/" + Math.round(bot.getMaxHealth()) + " HP  §8| §d♪ [N]"));
					}
				}
			}
		} else if (ds.elapsed > 30) {
			finishDuel(server, true);
		}
	}

	private static void tickRace(MinecraftServer server, ServerLevel arcade) {
		if (activeRace == null || activeRace.finished) return;
		RaceSession rs = activeRace;

		// Ensure at least one human player is still in the race
		boolean anyHuman = false;
		for (RacerState r : rs.racers) {
			if (!r.isBot) {
				ServerPlayer sp = server.getPlayerList().getPlayer(r.id);
				if (sp != null && sp.isAlive() && !sp.hasDisconnected() && GameModeManager.isArcade(sp.level())) {
					anyHuman = true;
					break;
				}
			}
		}
		if (!anyHuman) {
			cleanupRace(server);
			return;
		}

		// Render floating spinning Mario-Kart Power-Up Orbs along the track!
		for (int i = 0; i < RACE_ORBS.length; i++) {
			if (rs.orbCooldowns[i] > 0) {
				rs.orbCooldowns[i]--;
			} else if (server.getTickCount() % 4 == 0) {
				int[] o = RACE_ORBS[i];
				double ox = RACE_X + o[0] + 0.5;
				double oy = BASE_Y + o[1] + 0.9 + Math.sin(server.getTickCount() * 0.16 + i) * 0.25;
				double oz = o[2] + 0.5;
				arcade.sendParticles(i % 2 == 0 ? ORB_GOLD : ORB_CYAN, ox, oy, oz, 3, 0.25, 0.25, 0.25, 0.02);
			}
		}

		// Countdown grid lock + 3-2-1-GO!
		if (rs.countdown > 0) {
			rs.countdown--;
			for (RacerState r : rs.racers) {
				Entity pig = r.pigId != null ? arcade.getEntity(r.pigId) : null;
				if (pig != null) {
					pig.setPos(r.startPos.x, r.startPos.y, r.startPos.z);
					pig.setDeltaMovement(Vec3.ZERO);
					pig.setYRot(0.0f);
				}
			}
			if (rs.countdown == 60 || rs.countdown == 40 || rs.countdown == 20 || rs.countdown == 0) {
				int sec = rs.countdown / 20;
				for (RacerState r : rs.racers) {
					if (r.isBot) continue;
					ServerPlayer sp = server.getPlayerList().getPlayer(r.id);
					if (sp != null) {
						String txt = rs.countdown == 0 ? "§a§l🏁 СТАРТ! ЖМИ ПКМ ДЛЯ НИТРО!" : "§e§lСТАРТ ГОНКИ ЧЕРЕЗ: §c§l" + sec;
						sp.sendOverlayMessage(Component.literal(txt));
						arcade.playSound(null, sp.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS,
								1.4f, rs.countdown == 0 ? 1.8f : (0.65f + (3 - sec) * 0.22f));
					}
				}
				if (rs.countdown == 0 && !rs.gateOpen) {
					rs.gateOpen = true;
					setRaceStartGate(arcade, false);
					for (RacerState r : rs.racers) {
						Entity pig = r.pigId != null ? arcade.getEntity(r.pigId) : null;
						if (pig != null) {
							pig.setDeltaMovement(0.0, 0.05, 0.52);
						}
					}
				}
			}
			return;
		}

		rs.elapsed++;
		for (RacerState r : rs.racers) {
			if (r.finishTick >= 0) continue;
			if (r.nitroCd > 0) r.nitroCd--;
			if (r.starTicks > 0) r.starTicks--;
			if (r.rampCd > 0) r.rampCd--;

			Entity pig = r.pigId != null ? arcade.getEntity(r.pigId) : null;
			if (pig == null) continue;

			ServerPlayer rider = !r.isBot ? server.getPlayerList().getPlayer(r.id) : null;
			if (!r.isBot && rider != null && rider.getVehicle() != pig) {
				rider.startRiding(pig, true, false); // Keep player seated cleanly on their racing pig!
			}

			// 100% VOID-PROOF SAFETY CHECK: snap smoothly back onto road center if ever off-track!
			int[] nearest = nearestWaypointPos(pig.position());
			double distToTrackSq = pig.position().distanceToSqr(RACE_X + nearest[0] + 0.5, BASE_Y + nearest[1] + 1.0, nearest[2] + 0.5);
			if (pig.getY() < BASE_Y - 5 || distToTrackSq > 26.0 * 26.0) {
				pig.teleportTo(arcade, r.lastSafePos.x, r.lastSafePos.y, r.lastSafePos.z, Set.of(), pig.getYRot(), 0.0f, false);
				pig.setDeltaMovement(Vec3.ZERO);
				pig.fallDistance = 0.0f;
				if (rider != null) {
					rider.sendOverlayMessage(Component.literal("§e[Возврат на трассу]"));
				}
			}

			// Special Track Tiles under Pig!
			BlockState below = arcade.getBlockState(pig.blockPosition().below());
			if (below.is(Blocks.EMERALD_BLOCK) && pig instanceof LivingEntity le) {
				le.addEffect(new MobEffectInstance(MobEffects.SPEED, 35, 3, false, false, false));
				Vec3 cur = pig.getDeltaMovement();
				Vec3 h = new Vec3(cur.x, 0.0, cur.z);
				if (h.lengthSqr() > 1e-4) {
					Vec3 boost = h.normalize().scale(0.68);
					pig.setDeltaMovement(boost.x, cur.y, boost.z);
					if (rider != null) rider.connection.send(new ClientboundSetEntityMotionPacket(pig.getId(), pig.getDeltaMovement()));
				}
				if (rs.elapsed % 4 == 0) {
					arcade.sendParticles(ParticleTypes.HAPPY_VILLAGER, pig.getX(), pig.getY() + 0.4, pig.getZ(), 4, 0.3, 0.1, 0.3, 0.05);
				}
			} else if (below.is(Blocks.SLIME_BLOCK) && r.rampCd <= 0) {
				r.rampCd = 20;
				Vec3 cur = pig.getDeltaMovement();
				Vec3 h = new Vec3(cur.x, 0.0, cur.z);
				Vec3 fwd = h.lengthSqr() > 1e-4 ? h.normalize().scale(0.75) : new Vec3(0.0, 0.0, 0.65);
				Vec3 launch = new Vec3(fwd.x, 0.62, fwd.z);
				pig.setDeltaMovement(launch);
				if (rider != null) rider.connection.send(new ClientboundSetEntityMotionPacket(pig.getId(), launch));
				arcade.playSound(null, pig.blockPosition(), SoundEvents.SLIME_JUMP, SoundSource.PLAYERS, 1.3f, 1.15f);
				arcade.sendParticles(ParticleTypes.CLOUD, pig.getX(), pig.getY() + 0.2, pig.getZ(), 10, 0.4, 0.1, 0.4, 0.08);
			}

			// Mario-Kart Power-Up Orb Pickup!
			for (int oi = 0; oi < RACE_ORBS.length; oi++) {
				if (rs.orbCooldowns[oi] > 0) continue;
				int[] o = RACE_ORBS[oi];
				if (pig.position().distanceToSqr(RACE_X + o[0] + 0.5, BASE_Y + o[1] + 1.0, o[2] + 0.5) <= 2.8 * 2.8) {
					rs.orbCooldowns[oi] = 200; // 10s respawn
					triggerRacePowerUp(arcade, rs, r, pig, rider);
					break;
				}
			}

			// Turbo Player Steering (smooth, punchy, responsive when holding Carrot on a Stick!)
			if (!r.isBot && rider != null) {
				boolean holdingRod = rider.getMainHandItem().is(Items.CARROT_ON_A_STICK) || rider.getOffhandItem().is(Items.CARROT_ON_A_STICK);
				if (holdingRod) {
					Vec3 look = rider.getLookAngle();
					Vec3 flat = new Vec3(look.x, 0.0, look.z);
					if (flat.lengthSqr() > 1e-4) {
						flat = flat.normalize();
						double spd = (r.starTicks > 0 ? 0.56 : 0.39);
						if (below.is(Blocks.BLUE_ICE)) spd *= 1.24;
						Vec3 cur = pig.getDeltaMovement();
						double blend = below.is(Blocks.BLUE_ICE) ? 0.16 : 0.34;
						Vec3 nv = new Vec3(
								Mth.lerp(blend, cur.x, flat.x * spd),
								cur.y,
								Mth.lerp(blend, cur.z, flat.z * spd)
						);
						pig.setDeltaMovement(nv);
						pig.setYRot(rider.getYRot());
						if (r.starTicks > 0 && rs.elapsed % 3 == 0) {
							arcade.sendParticles(ParticleTypes.END_ROD, pig.getX(), pig.getY() + 0.5, pig.getZ(), 2, 0.3, 0.2, 0.3, 0.04);
						}
					}
				}
			}

			// Smooth Waypoint-Guided AI Racer Steering (stays squarely on the 9-block road!)
			if (r.isBot) {
				int[] wp = RACE_WAYPOINTS[r.nextWp];
				double wx = RACE_X + wp[0] + 0.5;
				double wy = BASE_Y + wp[1] + 1.0;
				double wz = wp[2] + 0.5;
				Vec3 to = new Vec3(wx - pig.getX(), 0.0, wz - pig.getZ());
				if (to.lengthSqr() < 5.5 * 5.5) {
					r.lastSafePos = new Vec3(wx, wy + 0.2, wz);
					r.nextWp = (r.nextWp + 1) % RACE_WAYPOINTS.length;
				}
				if (to.lengthSqr() > 0.25) {
					double spd = r.baseBotSpeed * (r.starTicks > 0 ? 1.35 : 1.0);
					if (below.is(Blocks.BLUE_ICE)) spd *= 1.18;
					Vec3 dir = to.normalize();
					Vec3 cur = pig.getDeltaMovement();
					double vy = (wy > pig.getY() + 0.35 && pig.onGround()) ? 0.44 : cur.y;
					pig.setDeltaMovement(Mth.lerp(0.32, cur.x, dir.x * spd), vy, Mth.lerp(0.32, cur.z, dir.z * spd));
					pig.setYRot((float) (Math.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG));
				}
			}

			// Ordered Anti-Shortcut Checkpoint Progression!
			int cpWpIdx = RACE_CP_INDICES[r.nextCheckpoint];
			int[] cp = RACE_WAYPOINTS[cpWpIdx];
			double cx = RACE_X + cp[0] + 0.5, cy = BASE_Y + cp[1] + 1.0, cz = cp[2] + 0.5;
			if (pig.position().distanceToSqr(cx, cy, cz) <= 8.5 * 8.5) {
				r.lastSafePos = new Vec3(cx, cy + 0.3, cz);
				r.nextCheckpoint++;
				r.totalProgress++;
				if (rider != null) {
					arcade.playSound(null, rider.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8f, 1.2f + r.nextCheckpoint * 0.08f);
				}
				if (r.nextCheckpoint >= RACE_CP_INDICES.length) {
					r.nextCheckpoint = 0;
					if (r.lap >= rs.totalLaps) {
						r.finishTick = rs.elapsed;
						finishRace(server, r);
						return;
					}
					r.lap++;
					if (rider != null) {
						rider.sendSystemMessage(Component.literal("§e§l[ФИНАЛЬНЫЙ КРУГ " + r.lap + "/" + rs.totalLaps + "!] §aЖми на полную!"));
						arcade.playSound(null, rider.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.2f, 1.35f);
					}
				}
			}
		}

		// Live Race HUD every 8 ticks
		if (activeRace != null && rs.elapsed % 8 == 0) {
			List<RacerState> sorted = new ArrayList<>(rs.racers);
			sorted.sort(Comparator.comparingInt((RacerState a) -> -a.totalProgress)
					.thenComparingDouble(a -> {
						int[] cp = RACE_WAYPOINTS[RACE_CP_INDICES[a.nextCheckpoint]];
						Entity p = a.pigId != null ? arcade.getEntity(a.pigId) : null;
						return p == null ? 9999 : p.position().distanceToSqr(RACE_X + cp[0], BASE_Y + cp[1], cp[2]);
					}));
			for (int i = 0; i < sorted.size(); i++) {
				RacerState r = sorted.get(i);
				if (r.isBot) continue;
				ServerPlayer sp = server.getPlayerList().getPlayer(r.id);
				if (sp != null) {
					String nitroTxt = r.nitroCd <= 0 ? "§aПКМ: НИТРО ГОТОВО" : ("§7Нитро: " + String.format(Locale.ROOT, "%.1fс", r.nitroCd / 20.0));
					sp.sendOverlayMessage(Component.literal("§eМесто §f" + (i + 1) + "/" + sorted.size()
							+ " §7| §aКруг §f" + r.lap + "/" + rs.totalLaps
							+ " §7| §bЧП §f" + r.nextCheckpoint + "/" + RACE_CP_INDICES.length
							+ " §7| " + nitroTxt));
				}
			}
		}
	}

	private static void triggerRacePowerUp(ServerLevel arcade, RaceSession rs, RacerState r, Entity pig, ServerPlayer rider) {
		int roll = arcade.getRandom().nextInt(3);
		arcade.playSound(null, pig.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.4f, 1.3f);
		if (roll == 0) {
			// Mega Star Speed!
			r.starTicks = 80;
			r.nitroCd = 0;
			if (rider != null) rider.sendSystemMessage(Component.literal("§6§l✨ [ЗВЕЗДА СКОРОСТИ!] §e4 сек турбо + сброс Нитро!"));
		} else if (roll == 1) {
			// Lightning strike on leading rival!
			RacerState target = null;
			for (RacerState other : rs.racers) {
				if (other == r) continue;
				if (target == null || other.totalProgress > target.totalProgress) target = other;
			}
			if (target != null && target.pigId != null && arcade.getEntity(target.pigId) instanceof LivingEntity tp) {
				tp.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 2, false, false, false));
				tp.setDeltaMovement(tp.getDeltaMovement().scale(0.3));
				LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(arcade, EntitySpawnReason.EVENT);
				if (bolt != null) {
					bolt.setPos(tp.getX(), tp.getY(), tp.getZ());
					bolt.setVisualOnly(true);
					arcade.addFreshEntity(bolt);
				}
				if (rider != null) rider.sendSystemMessage(Component.literal("§b§l⚡ [МОЛНИЯ!] §fЛидер §e" + target.botName + " §fзамедлен!"));
			}
		} else {
			// Instant Nitro Launch!
			Vec3 cur = pig.getDeltaMovement();
			Vec3 h = new Vec3(cur.x, 0.0, cur.z);
			Vec3 dir = h.lengthSqr() > 1e-4 ? h.normalize() : new Vec3(0, 0, 1);
			Vec3 boost = new Vec3(dir.x * 1.0, 0.25, dir.z * 1.0);
			pig.setDeltaMovement(boost);
			if (rider != null) {
				rider.connection.send(new ClientboundSetEntityMotionPacket(pig.getId(), boost));
				rider.sendSystemMessage(Component.literal("§a§l🚀 [ТУРБО-ЗАРЯД!] §fМощный рывок вперёд!"));
			}
		}
	}

	private static int[] nearestWaypointPos(Vec3 pos) {
		int[] best = RACE_WAYPOINTS[0];
		double bestSq = Double.MAX_VALUE;
		for (int[] wp : RACE_WAYPOINTS) {
			double sq = pos.distanceToSqr(RACE_X + wp[0] + 0.5, BASE_Y + wp[1] + 1.0, wp[2] + 0.5);
			if (sq < bestSq) {
				bestSq = sq;
				best = wp;
			}
		}
		return best;
	}

	private static void tickSiege(MinecraftServer server, ServerLevel arcade) {
		if (activeSiege == null || activeSiege.finished) return;
		SiegeSession ss = activeSiege;

		// CRITICAL BUG FIX: verify at least one player is STILL alive inside smarthorde:arcade!
		if (allSiegePlayersEliminated(server, ss)) {
			finishSiegeDefeat(server);
			return;
		}

		ss.activeEnemies.removeIf(eid -> {
			Entity e = arcade.getEntity(eid);
			return e == null || !e.isAlive();
		});

		if (ss.inBreak) {
			ss.breakTicks--;
			if (ss.breakTicks % 20 == 0) {
				for (UUID uid : ss.players) {
					if (ss.eliminated.contains(uid)) continue;
					ServerPlayer sp = server.getPlayerList().getPlayer(uid);
					if (sp != null) {
						sp.sendOverlayMessage(Component.literal("§6[Торговец Арены — ПКМ] §fВолна " + (ss.wave + 1) + " через §c"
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
			ss.breakTicks = 440; // 22s shop break!
			for (UUID uid : ss.players) {
				if (ss.eliminated.contains(uid)) continue;
				ServerPlayer sp = server.getPlayerList().getPlayer(uid);
				if (sp != null) {
					int bonusCoins = 40 + ss.wave * 15;
					ss.coins.merge(uid, bonusCoins, Integer::sum);
					sp.sendSystemMessage(Component.literal("§a§l[ВОЛНА " + ss.wave + " ПРОЙДЕНА!] §e+" + bonusCoins
							+ " монет §7| Покупай снаряжение у §6§lТорговца Арены (ПКМ)§7 в северном павильоне!"));
				}
			}
		}
	}

	private static void finishRace(MinecraftServer server, RacerState winner) {
		RaceSession rs = activeRace;
		if (rs == null || rs.finished) return;
		rs.finished = true;
		String winName = winner.botName;
		if (!winner.isBot) {
			ServerPlayer wp = server.getPlayerList().getPlayer(winner.id);
			if (wp != null) winName = wp.getName().getString();
		}
		for (RacerState r : new ArrayList<>(rs.racers)) {
			if (r.isBot) continue;
			ServerPlayer sp = server.getPlayerList().getPlayer(r.id);
			if (sp == null) continue;
			boolean won = r.id.equals(winner.id);
			sp.sendSystemMessage(Component.literal(won ? "§a§l[ФИНИШ — 1 МЕСТО! 🏆] §fТы выиграл Турбо-Гонки на свиньях!"
					: "§e[ФИНИШ] §fПобедитель: §a" + winName));
			restorePlayer(server, sp, null, 0, won ? Items.EMERALD : null, won ? 4 : 0, won);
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

	private static String normalizeFighter(String raw) {
		String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
		return switch (s) {
			case "buff", "scientist", "gigachad", "symbiote", "random" -> s;
			default -> "spartan";
		};
	}

	private static String normalizeKit(String raw) {
		String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
		return switch (s) {
			case "axe", "netherite", "symbiote", "ranged" -> s;
			default -> "classic";
		};
	}

	private static String fighterNameRu(String id) {
		return switch (id) {
			case "buff" -> "Качок-Житель";
			case "scientist" -> "Зомби-Учёный";
			case "gigachad" -> "Гигачад-Зомби";
			case "symbiote" -> "Симбиот-Охотник";
			case "random" -> "Случайный боец";
			default -> "Спартанец-Житель";
		};
	}

	private static String kitNameRu(String id) {
		return switch (id) {
			case "axe" -> "Топор и Щит";
			case "netherite" -> "Незерит Pro";
			case "symbiote" -> "Симбиот-Бой";
			case "ranged" -> "Дальний бой";
			default -> "Классика";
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

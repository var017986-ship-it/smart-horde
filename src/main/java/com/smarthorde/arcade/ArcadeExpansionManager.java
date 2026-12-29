package com.smarthorde.arcade;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.math.Transformation;
import com.smarthorde.config.ModConfig;
import com.smarthorde.entity.AutoTurretEntity;
import com.smarthorde.network.ArcadeMusicPayload;
import com.smarthorde.entity.boss.GrendelEntity;
import com.smarthorde.entity.boss.HybridBossEntity;
import com.smarthorde.entity.boss.MegaScornEntity;
import com.smarthorde.system.SymbiotePlayerManager;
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
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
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
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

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
		int botStrafeDir = 1;
		int botStrafeTimer = 0;
		int botJumpCd = 0;
		int botAttackCd = 0;
		int botShieldBreakCd = 0;
		int botRetreatTicks = 0;
		int botRangedCd = 0;
		int botWtapTicks = 0;
		boolean botGuarding = false;
		int botGuardTicks = 0;
		int botGuardCd = 0;
		int botWeaponMode = 0; // 0=primary melee, 1=bow, 2=axe, 3=gapple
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
		int nextWp = 0;
		int nextCheckpoint = 0;
		int lap = 1;
		int totalProgress = 0;
		long finishTick = -1L;
		int nitroCd = 0;
		int starTicks = 0;
		int shieldTicks = 0;
		int stunTicks = 0;
		int rampCd = 0;
		int giftPower = -1; // 0=speed, 1=stun, 2=swap, 3=lightning, 4=shield_dash
		int botGiftCd = 0;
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
		final UUID[] giftBlockIds = new UUID[RACE_ORBS.length];
		final UUID[] giftLabelIds = new UUID[RACE_ORBS.length];
		int countdown = 80; // 4s Mario-Kart grid countdown
		int elapsed = 0;
		boolean gateOpen = false;
		boolean finished = false;

		RaceSession(String difficulty, int diffLevel) {
			this.difficulty = difficulty;
			this.diffLevel = diffLevel;
		}
	}

	private record BarricadeWall(List<BlockPos> blocks, long expireTick) {}
	private record FrostTrap(Vec3 pos, UUID displayId) {}
	private record HealBeacon(Vec3 pos, long expireTick, UUID displayId) {}
	private record TeslaCoil(Vec3 pos, long expireTick, UUID displayId) {}

	private static final String TAG_SIEGE_HACKER = "smarthorde_siege_hacker";
	private static final int MAX_SIEGE_TURRETS = 3;
	private static final int MAX_SIEGE_TESLA = 2;
	private static final int MAX_SIEGE_GOLEMS = 2;

	private static final class SiegeSession {
		final Set<UUID> players = new HashSet<>();
		final Set<UUID> eliminated = new HashSet<>();
		final Set<UUID> spectators = new HashSet<>();
		final Map<UUID, Integer> coins = new HashMap<>();
		final Map<UUID, Integer> tempSymbiote = new HashMap<>();
		final Set<UUID> activeEnemies = new HashSet<>();
		final Set<UUID> rewardedEnemies = new HashSet<>();
		final Set<UUID> turrets = new HashSet<>();
		final Set<UUID> allyGolems = new HashSet<>();
		final List<BarricadeWall> barricades = new ArrayList<>();
		final List<FrostTrap> frostTraps = new ArrayList<>();
		final List<HealBeacon> healBeacons = new ArrayList<>();
		final List<TeslaCoil> teslaCoils = new ArrayList<>();
		UUID shopkeeperId;
		int wave = 0;
		int breakTicks = 260; // 13s prep before wave 1!
		boolean inBreak = true;
		int wavesCleared = 0;
		long lastCombatTick = 0L;
		boolean enemiesGlowing = false;
		boolean finished = false;
	}

	// =========================================================================
	// Pig Race v2.5 Circuit (flat glass-smooth ice chicane + 6 Gift Boxes right before boosts!)
	// Format: {x, y, z, type}: 0=road, 1=turbo_strip, 2=sky_bridge_ramp, 3=crystal_tunnel, 4=ice_chicane
	// =========================================================================
	private static final int[][] RACE_WAYPOINTS = {
			{0, 0, 20, 1},     // 0: Start straight + emerald turbo at z=10
			{0, 0, 38, 0},     // 1: North bend entry
			{20, 0, 46, 1},    // 2: Northeast wide turn + emerald turbo at (10,42)
			{44, 2, 40, 2},    // 3: Sky Bridge approach
			{62, 4, 22, 2},    // 4: Sky Bridge Jump Ramp!
			{68, 2, 0, 1},     // 5: East straight + emerald turbo at (65,11)
			{60, 0, -24, 3},   // 6: Crystal Cavern Tunnel entry
			{38, -2, -40, 3},  // 7: Crystal Cavern mid
			{12, -1, -44, 1},  // 8: Tunnel exit + emerald turbo at (25,-42)
			{-14, 0, -36, 4},  // 9: FLAT Blue-Ice Drift Chicane entry (y=0!)
			{-30, 0, -18, 4},  // 10: FLAT Blue-Ice Drift hairpin (y=0!)
			{-28, 0, 6, 1},    // 11: Final sprint bend + emerald turbo at (-29,-6)
			{-14, 0, 18, 0},   // 12: Homestretch merge (back behind start arch!)
			{0, 0, 0, 0}       // 13: Start / Finish Arch!
	};

	// 6 ordered anti-shortcut checkpoint indices inside RACE_WAYPOINTS
	private static final int[] RACE_CP_INDICES = {1, 4, 6, 8, 10, 13};

	// 6 floating Gift Boxes placed DIRECTLY BEFORE emerald boost strips & ice chicane!
	private static final int[][] RACE_ORBS = {
			{0, 0, 6},         // Right after start gate, before emerald strip at z=10
			{5, 0, 40},        // Right before NE emerald strip at (10,42)
			{63, 3, 16},       // Right before East emerald strip at (65,11)
			{31, -1, -41},     // Right before Tunnel exit emerald strip at (25,-42)
			{-10, 0, -37},     // At entry of the flat Blue-Ice chicane
			{-29, 0, -12}      // Right before final sprint emerald strip at (-29,-6)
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

	public static boolean isSiegeActiveFor(UUID uid) {
		return activeSiege != null && !activeSiege.finished
				&& activeSiege.players.contains(uid)
				&& !activeSiege.eliminated.contains(uid);
	}

	public static void registerSiegeTurret(UUID turretId) {
		if (activeSiege != null && !activeSiege.finished && turretId != null) {
			activeSiege.turrets.add(turretId);
		}
	}

	private static int countLiveSiegeTurrets(ServerLevel sl, SiegeSession ss) {
		ss.turrets.removeIf(tid -> {
			Entity e = sl.getEntity(tid);
			return e == null || !e.isAlive();
		});
		return ss.turrets.size();
	}

	/** Places an Auto-Turret inside Arena Siege directly from UseBlockCallback (bypasses Adventure mayBuild check!). */
	public static InteractionResult tryPlaceSiegeTurret(ServerLevel sl, ServerPlayer sp, BlockHitResult hit, InteractionHand hand) {
		if (!isSiegeActiveFor(sp.getUUID()) || activeSiege == null) {
			sp.sendOverlayMessage(Component.literal("§c[Авто-Турель] §fВ аркаде турель можно ставить только в Осаде Арены!"));
			return InteractionResult.FAIL;
		}
		int live = countLiveSiegeTurrets(sl, activeSiege);
		if (live >= MAX_SIEGE_TURRETS) {
			sp.sendOverlayMessage(Component.literal("§c[Авто-Турель] §fЛимит: максимум §e" + MAX_SIEGE_TURRETS + "§f турели на арену! (Shift+ПКМ — забрать старую)"));
			sl.playSound(null, sp.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1.0f, 1.0f);
			return InteractionResult.FAIL;
		}
		BlockPos place = hit.getBlockPos().relative(hit.getDirection());
		double dx = (place.getX() + 0.5) - (SIEGE_X + 0.5);
		double dz = place.getZ() + 0.5;
		if (dx * dx + dz * dz > 44.0 * 44.0 || place.getY() < BASE_Y || place.getY() > BASE_Y + 12) {
			sp.sendOverlayMessage(Component.literal("§c[Авто-Турель] §fСтавь турель на полу или башне внутри арены!"));
			return InteractionResult.FAIL;
		}
		if (!sl.getBlockState(place).canBeReplaced()) {
			sp.sendOverlayMessage(Component.literal("§c[Авто-Турель] §fЭто место занято блоком!"));
			return InteractionResult.FAIL;
		}
		AutoTurretEntity turret = ModEntities.AUTO_TURRET.create(sl, EntitySpawnReason.EVENT);
		if (turret == null) return InteractionResult.FAIL;
		turret.setPos(place.getX() + 0.5, place.getY(), place.getZ() + 0.5);
		turret.setOwner(sp);
		turret.setBaseYaw(sp.getYRot());
		turret.addTag(TAG_MINIGAME_ENTITY);
		registerSiegeTurret(turret.getUUID());
		sl.addFreshEntity(turret);
		sl.playSound(null, place, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 1.0f, 1.15f);
		if (!sp.isCreative()) {
			sp.getItemInHand(hand).shrink(1);
		}
		sp.sendOverlayMessage(Component.literal("§a[Авто-Турель] §fУстановлена (§e" + (live + 1) + "/" + MAX_SIEGE_TURRETS
				+ "§f)! Магазин 18 патр., перезарядка 3с. §7(Осторожно: взломщики!)"));
		return InteractionResult.SUCCESS;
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
			if (id.equals(activeSiege.shopkeeperId)
					|| activeSiege.activeEnemies.contains(id)
					|| activeSiege.turrets.contains(id)
					|| activeSiege.allyGolems.contains(id)) {
				return true;
			}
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

		// Right-clicking Carrot on a Stick fires NITRO; right-clicking any of the 5 Gift Box items uses its ability!
		UseItemCallback.EVENT.register((player, world, hand) -> {
			if (world instanceof ServerLevel sl && player instanceof ServerPlayer sp
					&& GameModeManager.isArcade(sl)) {
				ItemStack stack = player.getItemInHand(hand);
				if (stack.is(Items.CARROT_ON_A_STICK)) {
					if (tryTriggerRaceNitro(sl, sp)) {
						return InteractionResult.SUCCESS;
					}
				} else if (tryUseRaceGift(sl, sp, stack)) {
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

				// Handle Siege enemy kill coins (guaranteed once via rewardedEnemies!)
				if (ss.activeEnemies.remove(entity.getUUID())) {
					rewardSiegeEnemyKill(ss, entity, source.getEntity() instanceof ServerPlayer sp ? sp : null, server);
				}
			}
		});

		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (!GameModeManager.isArcade(entity.level())) return true;
			if (!isCombatAllowed(entity)) return false;

			// Track Siege combat activity so 5s idle glow turns OFF as soon as combat resumes!
			if (activeSiege != null && !activeSiege.finished && entity.level() instanceof ServerLevel sl) {
				boolean touchesSiege = activeSiege.players.contains(entity.getUUID()) || activeSiege.activeEnemies.contains(entity.getUUID());
				if (touchesSiege && source.getEntity() != null) {
					activeSiege.lastCombatTick = sl.getGameTime();
					if (activeSiege.enemiesGlowing) {
						setSiegeEnemiesGlow(sl, activeSiege, false);
					}
				}
			}

			// Duel reactive Shield Guard & player Axe shield-break!
			if (activeDuel != null && !activeDuel.finished && activeDuel.botGuarding
					&& entity.getUUID().equals(activeDuel.botId)
					&& source.getEntity() instanceof ServerPlayer attacker
					&& entity.level() instanceof ServerLevel sl) {
				Vec3 toAtk = attacker.position().subtract(entity.position());
				Vec3 look = entity.getLookAngle();
				double dot = new Vec3(toAtk.x, 0, toAtk.z).normalize().dot(new Vec3(look.x, 0, look.z).normalize());
				if (dot > 0.2) {
					ItemStack atkStack = attacker.getMainHandItem();
					boolean isAxe = atkStack.is(Items.NETHERITE_AXE) || atkStack.is(Items.DIAMOND_AXE)
							|| atkStack.is(Items.IRON_AXE) || atkStack.is(Items.STONE_AXE)
							|| atkStack.is(Items.GOLDEN_AXE) || atkStack.is(Items.WOODEN_AXE);
					if (isAxe) {
						activeDuel.botGuarding = false;
						activeDuel.botGuardTicks = 0;
						activeDuel.botGuardCd = 100;
						if (entity instanceof LivingEntity le) le.stopUsingItem();
						sl.playSound(null, entity.blockPosition(), SoundEvents.SHIELD_BREAK.value(), SoundSource.PLAYERS, 1.1f, 1.0f);
						attacker.sendOverlayMessage(Component.literal("§a§l⚔ ЩИТ ПРОБИТ!"));
						return true;
					}
					sl.playSound(null, entity.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 1.0f, 1.0f);
					sl.sendParticles(ParticleTypes.CRIT, entity.getX(), entity.getY() + 1.2, entity.getZ(), 5, 0.2, 0.2, 0.2, 0.1);
					activeDuel.botGuardTicks = Math.max(0, activeDuel.botGuardTicks - 8);
					return false;
				}
			}
			return true;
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
											"knight", "classic", StringArgumentType.getString(ctx, "difficulty"), null, 0, null))
									.then(Commands.argument("wagerItem", StringArgumentType.word())
											.then(Commands.argument("prizeItem", StringArgumentType.word())
													.executes(ctx -> startDuelCustom(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException(),
															"knight", "classic", StringArgumentType.getString(ctx, "difficulty"),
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
				if (activeDuel == null) startDuelCustom(server, host, "knight", "classic", inv.difficulty(), null, 0, null);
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
			SymbiotePlayerManager.clearTempSiegeSymbiote(server.getLevel(GameModeManager.ARCADEDIM), sp);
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
		SymbiotePlayerManager.clearTempSiegeSymbiote(server.getLevel(GameModeManager.ARCADEDIM), sp);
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

		Mob opponent = spawnDuelFighter(arcade, fighter, kit, level);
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

	/** Spawns a FAIR mirror-gear humanoid opponent wearing the EXACT same armor & weapon as the player! */
	private static Mob spawnDuelFighter(ServerLevel arcade, String fighter, String kit, int level) {
		String actual = fighter;
		if ("random".equals(actual)) {
			String[] pool = {"knight", "berserk", "archer", "ninja", "guard"};
			actual = pool[arcade.getRandom().nextInt(pool.length)];
		}

		Mob mob;
		if ("archer".equals(actual)) {
			mob = EntityTypes.SKELETON.create(arcade, EntitySpawnReason.EVENT);
		} else if ("ninja".equals(actual) || "berserk".equals(actual)) {
			mob = EntityTypes.HUSK.create(arcade, EntitySpawnReason.EVENT);
		} else {
			mob = EntityTypes.ZOMBIE.create(arcade, EntitySpawnReason.EVENT);
		}
		if (mob == null) return null;

		double baseHp = switch (level) {
			case 1 -> 20.0;
			case 3 -> 28.0;
			case 4 -> 34.0;
			default -> 22.0;
		};
		double baseDmg = switch (level) {
			case 1 -> 3.0;
			case 3 -> 4.5;
			case 4 -> 5.0;
			default -> 4.0;
		};
		double baseSpd = switch (level) {
			case 1 -> 0.22;
			case 3 -> 0.27;
			case 4 -> 0.29;
			default -> 0.25;
		};
		if ("ninja".equals(actual)) { baseHp -= 4.0; baseSpd += 0.03; }
		else if ("guard".equals(actual)) { baseHp += 6.0; baseSpd -= 0.02; }
		else if ("berserk".equals(actual)) { baseDmg += 0.75; }

		var maxHp = mob.getAttribute(Attributes.MAX_HEALTH);
		if (maxHp != null) maxHp.setBaseValue(Math.max(14.0, baseHp));
		var atk = mob.getAttribute(Attributes.ATTACK_DAMAGE);
		if (atk != null) atk.setBaseValue(baseDmg);
		var spd = mob.getAttribute(Attributes.MOVEMENT_SPEED);
		if (spd != null) spd.setBaseValue(baseSpd);
		var follow = mob.getAttribute(Attributes.FOLLOW_RANGE);
		if (follow != null) follow.setBaseValue(64.0);
		mob.setHealth((float) Math.max(14.0, baseHp));
		mob.setAggressive(true);
		mob.setCustomName(Component.literal("§6§l" + fighterNameRu(actual) + " §7[" + diffRu(level) + "]"));
		mob.setCustomNameVisible(true);
		mob.setCanPickUpLoot(false);
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			mob.setDropChance(slot, 0.0f);
		}
		equipMirrorGear(mob, kit, level, actual);
		return mob;
	}

	private static void equipMirrorGear(Mob mob, String kit, int level, String fighter) {
		int armorTier = switch (kit) {
			case "netherite" -> 3;
			case "axe" -> level >= 3 ? 2 : 1;
			case "iron_pure", "ranged" -> 1;
			default -> level >= 4 ? 3 : (level >= 3 ? 2 : 1);
		};
		if (armorTier >= 3) {
			mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
			mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
			mob.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.NETHERITE_LEGGINGS));
			mob.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.NETHERITE_BOOTS));
		} else if (armorTier == 2) {
			mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
			mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
			mob.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
			mob.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
		} else {
			mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
			mob.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
			mob.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
		}

		if ("archer".equals(fighter) || "ranged".equals(kit)) {
			mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
			if ("ranged".equals(kit)) {
				mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
			}
		} else if ("axe".equals(kit)) {
			mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(level >= 3 ? Items.NETHERITE_AXE : Items.DIAMOND_AXE));
			mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		} else if ("berserk".equals(fighter)) {
			mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(armorTier >= 3 ? Items.NETHERITE_AXE : (armorTier == 2 ? Items.DIAMOND_AXE : Items.IRON_AXE)));
			mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		} else if ("netherite".equals(kit)) {
			mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
			mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		} else {
			Item sword = armorTier >= 3 ? Items.NETHERITE_SWORD : (armorTier == 2 ? Items.DIAMOND_SWORD : Items.IRON_SWORD);
			mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(sword));
			mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		}
	}

	private static void equipDuelKit(ServerPlayer sp, String kit, int level) {
		switch (kit) {
			case "axe" -> {
				sp.getInventory().setItem(0, new ItemStack(level >= 3 ? Items.NETHERITE_AXE : Items.DIAMOND_AXE));
				sp.getInventory().setItem(1, new ItemStack(Items.CROSSBOW));
				sp.getInventory().setItem(2, new ItemStack(Items.ARROW, 24));
				sp.getInventory().setItem(3, new ItemStack(Items.GOLDEN_APPLE, 2));
				sp.getInventory().setItem(4, new ItemStack(Items.COOKED_BEEF, 8));
				sp.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
				equipArmor(sp, level >= 3 ? 2 : 1);
			}
			case "netherite" -> {
				sp.getInventory().setItem(0, new ItemStack(Items.NETHERITE_SWORD));
				sp.getInventory().setItem(1, new ItemStack(Items.NETHERITE_AXE));
				sp.getInventory().setItem(2, new ItemStack(Items.BOW));
				sp.getInventory().setItem(3, new ItemStack(Items.ARROW, 24));
				sp.getInventory().setItem(4, new ItemStack(Items.GOLDEN_APPLE, 4));
				sp.getInventory().setItem(5, new ItemStack(Items.COOKED_BEEF, 12));
				sp.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
				equipArmor(sp, 3);
				sp.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * 180, 0));
			}
			case "iron_pure" -> {
				sp.getInventory().setItem(0, new ItemStack(Items.IRON_SWORD));
				sp.getInventory().setItem(1, new ItemStack(Items.COOKED_BEEF, 4));
				sp.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
				equipArmor(sp, 1);
			}
			case "ranged" -> {
				sp.getInventory().setItem(0, new ItemStack(Items.BOW));
				sp.getInventory().setItem(1, new ItemStack(Items.IRON_SWORD));
				sp.getInventory().setItem(2, new ItemStack(Items.ARROW, 48));
				sp.getInventory().setItem(3, new ItemStack(Items.GOLDEN_APPLE, 2));
				sp.getInventory().setItem(4, new ItemStack(Items.COOKED_BEEF, 8));
				sp.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
				equipArmor(sp, 1);
			}
			default -> { // classic
				sp.getInventory().setItem(0, new ItemStack(level >= 4 ? Items.NETHERITE_SWORD : (level >= 3 ? Items.DIAMOND_SWORD : Items.IRON_SWORD)));
				sp.getInventory().setItem(1, new ItemStack(Items.BOW));
				sp.getInventory().setItem(2, new ItemStack(Items.ARROW, 24));
				sp.getInventory().setItem(3, new ItemStack(Items.GOLDEN_APPLE, 2));
				sp.getInventory().setItem(4, new ItemStack(Items.COOKED_BEEF, 8));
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
		purgeArenaEntities(arcade, RACE_X + 16, 0, 62);
		setRaceStartGate(arcade, true); // Solid RED stained glass starting gate!

		String diff = normalizeDiff(rawDiff);
		int level = diffLevel(diff);
		RaceSession rs = new RaceSession(diff, level);
		activeRace = rs;
		spawnAllRaceGiftBoxes(arcade, rs);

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
			sp.sendSystemMessage(Component.literal("§a§l[ТУРБО-ГОНКИ НА СВИНЬЯХ] §f2 круга • Управляй взглядом (удочка) • §eПКМ удочкой — НИТРО §7• §6🎁 Подарки перед ускорялками дают 1 из 5 способностей (ПКМ)! §7• ♪ §d[N]"));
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
		if (step != null) step.setBaseValue(1.0);
		var spd = pig.getAttribute(Attributes.MOVEMENT_SPEED);
		if (spd != null) spd.setBaseValue(0.36);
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

	private static void spawnAllRaceGiftBoxes(ServerLevel arcade, RaceSession rs) {
		for (int i = 0; i < RACE_ORBS.length; i++) {
			spawnRaceGiftBox(arcade, rs, i);
		}
	}

	private static void spawnRaceGiftBox(ServerLevel arcade, RaceSession rs, int i) {
		clearRaceGiftBox(arcade, rs, i);
		int[] o = RACE_ORBS[i];
		double ox = RACE_X + o[0] + 0.5;
		double oy = BASE_Y + o[1] + 1.25;
		double oz = o[2] + 0.5;

		Display.BlockDisplay box = EntityTypes.BLOCK_DISPLAY.create(arcade, EntitySpawnReason.EVENT);
		if (box != null) {
			box.addTag(TAG_MINIGAME_ENTITY);
			box.setBlockState((i & 1) == 0 ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.SHROOMLIGHT.defaultBlockState());
			box.setPos(ox, oy, oz);
			box.setBrightnessOverride(Brightness.FULL_BRIGHT);
			box.setGlowColorOverride((i & 1) == 0 ? 0xFFD028 : 0x28F0FF);
			box.setGlowingTag(true);
			box.setTransformation(new Transformation(
					new Vector3f(-0.42f, -0.42f, -0.42f),
					new Quaternionf().rotateY(i * 0.7f),
					new Vector3f(0.84f, 0.84f, 0.84f),
					new Quaternionf()
			));
			box.setTransformationInterpolationDuration(4);
			rs.giftBlockIds[i] = box.getUUID();
			arcade.addFreshEntity(box);
		}

		Display.TextDisplay lbl = EntityTypes.TEXT_DISPLAY.create(arcade, EntitySpawnReason.EVENT);
		if (lbl != null) {
			lbl.addTag(TAG_MINIGAME_ENTITY);
			lbl.setPos(ox, oy + 0.95, oz);
			lbl.setText(Component.literal("§6§l🎁 ПОДАРОК"));
			lbl.setBillboardConstraints(Display.BillboardConstraints.CENTER);
			lbl.setBackgroundColor(0x99301800);
			lbl.setFlags(Display.TextDisplay.FLAG_SHADOW);
			rs.giftLabelIds[i] = lbl.getUUID();
			arcade.addFreshEntity(lbl);
		}
	}

	private static void clearRaceGiftBox(ServerLevel arcade, RaceSession rs, int i) {
		if (rs.giftBlockIds[i] != null) {
			Entity e = arcade.getEntity(rs.giftBlockIds[i]);
			if (e != null) e.discard();
			rs.giftBlockIds[i] = null;
		}
		if (rs.giftLabelIds[i] != null) {
			Entity e = arcade.getEntity(rs.giftLabelIds[i]);
			if (e != null) e.discard();
			rs.giftLabelIds[i] = null;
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
			for (int i = 0; i < RACE_ORBS.length; i++) {
				clearRaceGiftBox(arcade, rs, i);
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
	 * Builds a 100% VOID-PROOF 9-block-wide Mario-Kart Race Circuit with flat glass-smooth Blue-Ice chicane,
	 * solid 3-block outer guardrails (ZERO gaps on curves!), jump ramps, crystal tunnel,
	 * emerald turbo strips, and checkered start/finish arch!
	 */
	private static void buildPigRaceTrack(ServerLevel arcade) {
		BlockPos marker = new BlockPos(RACE_X, BASE_Y - 1, 0);
		if (arcade.getBlockState(marker).is(Blocks.BEACON)) return; // v2.5.0 flat ice + gift boxes!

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
		arcade.setBlock(marker, Blocks.BEACON.defaultBlockState(), 3);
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

		preloadChunks(arcade, SIEGE_X, 0, 4);
		buildSiegeArena(arcade);
		// Purge ALL leftover mobs, old shopkeepers, turrets & stray entities from prior runs or restarts!
		purgeArenaEntities(arcade, SIEGE_X, 0, 56);
		SiegeSession ss = new SiegeSession();
		activeSiege = ss;

		// Spawn Invincible Shopkeeper Villager inside the North Market Square!
		Villager shopkeeper = EntityTypes.VILLAGER.create(arcade, EntitySpawnReason.EVENT);
		if (shopkeeper != null) {
			shopkeeper.addTag(TAG_MINIGAME_ENTITY);
			shopkeeper.addTag(TAG_SIEGE_SHOPKEEPER);
			shopkeeper.setNoAi(true);
			shopkeeper.setPos(SIEGE_X + 0.5, BASE_Y + 1.0, -14.5);
			shopkeeper.setYRot(0.0f);
			shopkeeper.setYHeadRot(0.0f);
			shopkeeper.setCustomName(Component.literal("§6§lТорговец Арены §e[ПКМ — Магазин]"));
			shopkeeper.setCustomNameVisible(true);
			ss.shopkeeperId = shopkeeper.getUUID();
			arcade.addFreshEntity(shopkeeper);
		}

		for (ServerPlayer sp : team) {
			ss.players.add(sp.getUUID());
			ss.coins.put(sp.getUUID(), 0); // Strictly start at 0 coins!
			stashAndEnterArcade(server, sp, SIEGE_X + 0.5, BASE_Y + 1.1, -8.5, "siege");
			sp.setYRot(180.0f);
			sp.setGameMode(GameType.ADVENTURE);
			sp.getInventory().setItem(0, new ItemStack(Items.IRON_SWORD));
			sp.getInventory().setItem(1, new ItemStack(Items.COOKED_BEEF, 6));
			sp.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
			sp.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
			sendMusic(sp, "battle");
			sp.sendSystemMessage(Component.literal("§d§l[ОСАДА АРЕНЫ r=46] §fСтарт: §e0 монет§f! 3 вкладки у §6Торговца (ПКМ)§f: Оружие, §bЗащита (турели ≤3, стены, ловушки, Тесла, големы, ЭМИ, авиаудар)§f и §dреальные Симбиоты§f! §7| ♪ §d[N]"));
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
		ServerLevel arcade = sp.level();
		String key = raw.toLowerCase(Locale.ROOT);
		int bal = ss.coins.getOrDefault(sp.getUUID(), 0);
		int cost = switch (key) {
			// Tab 0: Gear & Food
			case "food" -> 35;
			case "shield" -> 45;
			case "potion" -> 55;
			case "iron" -> 65;
			case "gapple" -> 85;
			case "buff" -> 90;
			case "bow" -> 95;
			case "diamond" -> 220;
			case "egapple" -> 260;
			case "netherite" -> 480;
			// Tab 1: Tactical Defense Gadgets
			case "barricade" -> 90;
			case "frost_trap" -> 100;
			case "emp_mine" -> 130;
			case "heal_beacon" -> 140;
			case "ammo_boost" -> 160;
			case "wall_repair" -> 180;
			case "airstrike" -> 210;
			case "turret" -> 240;
			case "golem" -> 260;
			case "tesla" -> 290;
			// Tab 2: Armor, Special Weapons & REAL Temporary Symbiotes
			case "armor_iron" -> 140;
			case "armor_diamond" -> 360;
			case "shadow" -> 380;
			case "venom" -> 420;
			case "scythe" -> 460;
			case "carnage" -> 620;
			case "armor_netherite" -> 680;
			case "scorn" -> 780;
			case "hybrid" -> 1100;
			default -> -1;
		};
		if (cost < 0) return 0;
		if ("tesla".equals(key) && ss.teslaCoils.size() >= MAX_SIEGE_TESLA) {
			sp.sendOverlayMessage(Component.literal("§cЛимит Катушек Тесла: §e" + MAX_SIEGE_TESLA + "/" + MAX_SIEGE_TESLA));
			arcade.playSound(null, sp.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1.0f, 1.0f);
			return 0;
		}
		if ("golem".equals(key)) {
			ss.allyGolems.removeIf(gid -> { Entity g = arcade.getEntity(gid); return g == null || !g.isAlive(); });
			if (ss.allyGolems.size() >= MAX_SIEGE_GOLEMS) {
				sp.sendOverlayMessage(Component.literal("§cЛимит Големов-Стражей: §e" + MAX_SIEGE_GOLEMS + "/" + MAX_SIEGE_GOLEMS));
				arcade.playSound(null, sp.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1.0f, 1.0f);
				return 0;
			}
		}
		if ("turret".equals(key) && countLiveSiegeTurrets(arcade, ss) >= MAX_SIEGE_TURRETS) {
			sp.sendOverlayMessage(Component.literal("§cНа арене уже максимум §e" + MAX_SIEGE_TURRETS + "§c турели!"));
			arcade.playSound(null, sp.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1.0f, 1.0f);
			return 0;
		}
		if (bal < cost) {
			sp.sendOverlayMessage(Component.literal("§cНедостаточно монет! Нужно §e" + cost + "§c, у тебя §f" + bal));
			arcade.playSound(null, sp.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1.0f, 1.0f);
			return 0;
		}
		ss.coins.put(sp.getUUID(), bal - cost);
		switch (key) {
			case "food" -> giveSafe(sp, new ItemStack(Items.COOKED_BEEF, 6));
			case "shield" -> sp.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
			case "potion" -> {
				sp.setHealth(sp.getMaxHealth());
				sp.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120, 1));
			}
			case "buff" -> {
				sp.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 20 * 60, 1));
				sp.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * 60, 1));
			}
			case "gapple" -> giveSafe(sp, new ItemStack(Items.GOLDEN_APPLE, 2));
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
			case "barricade" -> deployEnergyBarricade(arcade, ss, sp);
			case "frost_trap" -> deployFrostTrap(arcade, ss, sp);
			case "emp_mine" -> triggerEmpShockwave(arcade, ss, sp);
			case "heal_beacon" -> deployHealBeacon(arcade, ss, sp);
			case "tesla" -> deployTeslaCoil(arcade, ss, sp);
			case "golem" -> deployAllyGolem(arcade, ss, sp);
			case "ammo_boost" -> overclockAllTurrets(arcade, ss, sp);
			case "airstrike" -> triggerSiegeAirstrike(arcade, ss, sp);
			case "wall_repair" -> {
				sp.setHealth(sp.getMaxHealth());
				sp.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 20 * 30, 1));
				sp.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 80, 1));
				overclockAllTurrets(arcade, ss, sp);
			}
			case "venom" -> applyTempSiegeSymbiote(arcade, sp, 0, ss);
			case "carnage" -> applyTempSiegeSymbiote(arcade, sp, 1, ss);
			case "scorn" -> applyTempSiegeSymbiote(arcade, sp, 9, ss);
			case "hybrid" -> applyTempSiegeSymbiote(arcade, sp, 10, ss);
		}
		arcade.playSound(null, sp.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0f, 1.35f);
		arcade.playSound(null, sp.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.9f, 1.15f);
		sp.sendOverlayMessage(Component.literal("§aКуплено! §7Осталось монет: §6" + (bal - cost)));
		return 1;
	}

	private static void applyTempSiegeSymbiote(ServerLevel arcade, ServerPlayer sp, int variant, SiegeSession ss) {
		ss.tempSymbiote.put(sp.getUUID(), variant);
		SymbiotePlayerManager.bondTempSiegeSymbiote(arcade, sp, variant);
	}

	private static void deployEnergyBarricade(ServerLevel sl, SiegeSession ss, ServerPlayer sp) {
		Vec3 fwd = sp.getLookAngle();
		Vec3 flat = new Vec3(fwd.x, 0.0, fwd.z);
		if (flat.lengthSqr() < 1e-4) flat = new Vec3(0.0, 0.0, 1.0);
		flat = flat.normalize();
		Vec3 right = new Vec3(-flat.z, 0.0, flat.x);
		Vec3 center = sp.position().add(flat.scale(3.0));
		int by = Math.max(BASE_Y + 1, Mth.floor(sp.getY()));
		List<BlockPos> placed = new ArrayList<>();
		for (int w = -2; w <= 2; w++) {
			int bx = Mth.floor(center.x + right.x * w);
			int bz = Mth.floor(center.z + right.z * w);
			for (int h = 0; h < 2; h++) {
				BlockPos bp = new BlockPos(bx, by + h, bz);
				if (sl.getBlockState(bp).isAir()) {
					sl.setBlock(bp, Blocks.STAINED_GLASS_PANE.cyan().defaultBlockState(), 3);
					placed.add(bp);
				}
			}
		}
		if (!placed.isEmpty()) {
			ss.barricades.add(new BarricadeWall(placed, sl.getGameTime() + 600L)); // 30s
			sl.playSound(null, sp.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.2f, 1.3f);
			sp.sendSystemMessage(Component.literal("§b[Энерго-Стена] §fПоставлена на 30 сек!"));
		}
	}

	private static void deployFrostTrap(ServerLevel sl, SiegeSession ss, ServerPlayer sp) {
		Vec3 pos = sp.position();
		Display.BlockDisplay disp = EntityTypes.BLOCK_DISPLAY.create(sl, EntitySpawnReason.EVENT);
		UUID id = null;
		if (disp != null) {
			disp.addTag(TAG_MINIGAME_ENTITY);
			disp.setBlockState(Blocks.BLUE_ICE.defaultBlockState());
			disp.setPos(pos.x, pos.y + 0.1, pos.z);
			disp.setBrightnessOverride(Brightness.FULL_BRIGHT);
			disp.setGlowingTag(true);
			disp.setGlowColorOverride(0x40E8FF);
			disp.setTransformation(new Transformation(new Vector3f(-0.45f, 0.0f, -0.45f), new Quaternionf(), new Vector3f(0.9f, 0.18f, 0.9f), new Quaternionf()));
			id = disp.getUUID();
			sl.addFreshEntity(disp);
		}
		ss.frostTraps.add(new FrostTrap(pos, id));
		sl.playSound(null, sp.blockPosition(), SoundEvents.GLASS_PLACE, SoundSource.PLAYERS, 1.0f, 1.4f);
		sp.sendSystemMessage(Component.literal("§b[Крио-Ловушка] §fУстановлена! Заморозит толпу на 6 сек."));
	}

	private static void triggerEmpShockwave(ServerLevel sl, SiegeSession ss, ServerPlayer sp) {
		int cured = 0;
		for (UUID tid : ss.turrets) {
			if (sl.getEntity(tid) instanceof AutoTurretEntity t && t.isAlive() && t.isHacked()) {
				t.reboot(sl, sp);
				cured++;
			}
		}
		int stunned = 0;
		for (UUID eid : ss.activeEnemies) {
			if (sl.getEntity(eid) instanceof Mob m && m.isAlive() && m.distanceToSqr(sp) <= 16.0 * 16.0) {
				m.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 4));
				m.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 1));
				m.hurtServer(sl, sl.damageSources().playerAttack(sp), 8.0f);
				sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, m.getX(), m.getY() + 1.0, m.getZ(), 10, 0.3, 0.4, 0.3, 0.1);
				stunned++;
			}
		}
		sl.playSound(null, sp.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.5f, 0.8f);
		for (int k = 0; k < 24; k++) {
			double a = (Math.PI * 2.0 * k) / 24.0;
			sl.sendParticles(ORB_CYAN, sp.getX() + Math.cos(a) * 6.0, sp.getY() + 0.8, sp.getZ() + Math.sin(a) * 6.0, 2, 0.2, 0.2, 0.2, 0.05);
		}
		sp.sendSystemMessage(Component.literal("§b§l[ЭМИ-ШОКВОЛНА] §fОглушено врагов: §e" + stunned + " §7| Снят взлом турелей: §a" + cured));
	}

	private static void deployHealBeacon(ServerLevel sl, SiegeSession ss, ServerPlayer sp) {
		Vec3 pos = sp.position();
		Display.BlockDisplay disp = EntityTypes.BLOCK_DISPLAY.create(sl, EntitySpawnReason.EVENT);
		UUID id = null;
		if (disp != null) {
			disp.addTag(TAG_MINIGAME_ENTITY);
			disp.setBlockState(Blocks.EMERALD_BLOCK.defaultBlockState());
			disp.setPos(pos.x, pos.y + 0.8, pos.z);
			disp.setBrightnessOverride(Brightness.FULL_BRIGHT);
			disp.setGlowingTag(true);
			disp.setGlowColorOverride(0x32FF7E);
			disp.setTransformation(new Transformation(new Vector3f(-0.35f, -0.35f, -0.35f), new Quaternionf(), new Vector3f(0.7f, 0.7f, 0.7f), new Quaternionf()));
			id = disp.getUUID();
			sl.addFreshEntity(disp);
		}
		ss.healBeacons.add(new HealBeacon(pos, sl.getGameTime() + 500L, id)); // 25s
		sl.playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.1f, 1.3f);
		sp.sendSystemMessage(Component.literal("§a[Маяк Лечения] §fАктивен 25 сек (хил в радиусе 7 бл.)!"));
	}

	private static void deployTeslaCoil(ServerLevel sl, SiegeSession ss, ServerPlayer sp) {
		Vec3 pos = sp.position();
		Display.BlockDisplay disp = EntityTypes.BLOCK_DISPLAY.create(sl, EntitySpawnReason.EVENT);
		UUID id = null;
		if (disp != null) {
			disp.addTag(TAG_MINIGAME_ENTITY);
			disp.setBlockState(Blocks.SHROOMLIGHT.defaultBlockState());
			disp.setPos(pos.x, pos.y + 1.2, pos.z);
			disp.setBrightnessOverride(Brightness.FULL_BRIGHT);
			disp.setGlowingTag(true);
			disp.setGlowColorOverride(0x70D6FF);
			disp.setTransformation(new Transformation(new Vector3f(-0.3f, -0.6f, -0.3f), new Quaternionf(), new Vector3f(0.6f, 1.2f, 0.6f), new Quaternionf()));
			id = disp.getUUID();
			sl.addFreshEntity(disp);
		}
		ss.teslaCoils.add(new TeslaCoil(pos, sl.getGameTime() + 900L, id)); // 45s
		sl.playSound(null, sp.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.9f, 1.7f);
		sp.sendSystemMessage(Component.literal("§b[Катушка Тесла] §fБьёт цепной молнией 45 сек (§e" + ss.teslaCoils.size() + "/" + MAX_SIEGE_TESLA + "§f)!"));
	}

	private static void deployAllyGolem(ServerLevel sl, SiegeSession ss, ServerPlayer sp) {
		var golem = EntityTypes.IRON_GOLEM.create(sl, EntitySpawnReason.EVENT);
		if (golem == null) return;
		golem.addTag(TAG_MINIGAME_ENTITY);
		golem.setPos(sp.getX() + 1.2, sp.getY(), sp.getZ());
		golem.setCustomName(Component.literal("§f§lГолем-Страж"));
		golem.setCustomNameVisible(true);
		var maxHp = golem.getAttribute(Attributes.MAX_HEALTH);
		if (maxHp != null) maxHp.setBaseValue(110.0);
		golem.setHealth(110.0f);
		ss.allyGolems.add(golem.getUUID());
		sl.addFreshEntity(golem);
		sl.playSound(null, sp.blockPosition(), SoundEvents.IRON_GOLEM_REPAIR, SoundSource.PLAYERS, 1.2f, 1.0f);
		sp.sendSystemMessage(Component.literal("§f[Голем-Страж] §aПризван (§e" + ss.allyGolems.size() + "/" + MAX_SIEGE_GOLEMS + "§a)!"));
	}

	private static void overclockAllTurrets(ServerLevel sl, SiegeSession ss, ServerPlayer sp) {
		int count = 0;
		for (UUID tid : ss.turrets) {
			if (sl.getEntity(tid) instanceof AutoTurretEntity t && t.isAlive()) {
				t.applyOverclock(400); // 20s rapid fire + instant reload + heal + un-hack!
				t.setHealth(t.getMaxHealth());
				sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, t.getX(), t.getY() + 1.3, t.getZ(), 10, 0.35, 0.35, 0.35, 0.05);
				count++;
			}
		}
		sl.playSound(null, sp.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.2f, 1.5f);
		sp.sendSystemMessage(Component.literal("§e[Разгон Турелей] §aОбновлено турелей: §f" + count + " §7(быстрый огонь без перезарядки 20с)!"));
	}

	private static void triggerSiegeAirstrike(ServerLevel sl, SiegeSession ss, ServerPlayer sp) {
		Vec3 center = sp.position();
		LivingEntity cluster = null;
		int bestScore = -1;
		for (UUID eid : ss.activeEnemies) {
			if (!(sl.getEntity(eid) instanceof LivingEntity le) || !le.isAlive()) continue;
			int nearby = 0;
			for (UUID o : ss.activeEnemies) {
				if (sl.getEntity(o) instanceof LivingEntity oe && oe.isAlive() && oe.distanceToSqr(le) <= 9.0 * 9.0) nearby++;
			}
			if (nearby > bestScore) { bestScore = nearby; cluster = le; }
		}
		if (cluster != null) center = cluster.position();
		sl.playSound(null, BlockPos.containing(center), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2.2f, 0.72f);
		sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y + 0.8, center.z, 3, 2.0, 0.8, 2.0, 0.0);
		for (double y = 16.0; y >= 0.0; y -= 2.0) {
			sl.sendParticles(ORB_GOLD, center.x, center.y + y, center.z, 3, 1.2, 0.2, 1.2, 0.04);
		}
		int hit = 0;
		for (UUID eid : new ArrayList<>(ss.activeEnemies)) {
			if (sl.getEntity(eid) instanceof LivingEntity le && le.isAlive() && le.position().distanceToSqr(center) <= 10.0 * 10.0) {
				le.hurtServer(sl, sl.damageSources().playerAttack(sp), 34.0f);
				le.push(0.0, 0.55, 0.0);
				hit++;
			}
		}
		sp.sendSystemMessage(Component.literal("§6§l[ОРБИТАЛЬНЫЙ УДАР] §fЗадето врагов: §e" + hit));
	}

	private static void rewardSiegeEnemyKill(SiegeSession ss, Entity entity, ServerPlayer killer, MinecraftServer server) {
		if (!ss.rewardedEnemies.add(entity.getUUID())) return;
		int reward = 10;
		if (entity instanceof HybridBossEntity || entity instanceof MegaScornEntity || entity instanceof GrendelEntity) {
			reward = 120;
		} else if (entity instanceof com.smarthorde.entity.ZombieScientistEntity) {
			reward = 45;
		} else if (entity.entityTags().contains(TAG_SIEGE_HACKER)) {
			reward = 25;
		} else if (entity instanceof Skeleton) {
			reward = 15;
		} else if (entity instanceof Husk) {
			reward = 12;
		}
		if (killer != null && ss.players.contains(killer.getUUID()) && !ss.eliminated.contains(killer.getUUID())) {
			ss.coins.merge(killer.getUUID(), reward, Integer::sum);
			killer.sendOverlayMessage(Component.literal("§e+" + reward + " монет §7| Баланс: §6" + ss.coins.get(killer.getUUID()) + " §7• Покупай у §eТорговца Арены"));
		} else {
			for (UUID uid : ss.players) {
				if (!ss.eliminated.contains(uid)) {
					ss.coins.merge(uid, Math.max(6, reward / 2), Integer::sum);
				}
			}
		}
	}

	private static void setSiegeEnemiesGlow(ServerLevel arcade, SiegeSession ss, boolean glow) {
		ss.enemiesGlowing = glow;
		for (UUID eid : ss.activeEnemies) {
			Entity e = arcade.getEntity(eid);
			if (e != null && e.isAlive()) {
				e.setGlowingTag(glow);
			}
		}
	}

	private static void spawnSiegeWave(ServerLevel arcade, SiegeSession ss) {
		ss.wave++;
		ss.inBreak = false;
		ss.lastCombatTick = arcade.getGameTime();
		ss.enemiesGlowing = false;
		// Spawn grounded enemies through the 4 fortress gates (r = 39!) — NO Spiders, PLUS Turret Hackers on Wave 4+!
		int[][] gates = {{0, 39}, {0, -39}, {39, 0}, {-39, 0}};
		int zombies, husks, skeletons, hackers, scientists;
		switch (ss.wave) {
			case 1 -> { zombies = 4; husks = 0; skeletons = 0; hackers = 0; scientists = 0; }
			case 2 -> { zombies = 4; husks = 1; skeletons = 1; hackers = 0; scientists = 0; }
			case 3 -> { zombies = 4; husks = 2; skeletons = 2; hackers = 0; scientists = 0; }
			case 4 -> { zombies = 5; husks = 2; skeletons = 2; hackers = 1; scientists = 0; }
			case 5 -> { zombies = 3; husks = 2; skeletons = 2; hackers = 1; scientists = 1; }
			default -> {
				int total = Math.min(22, 6 + ss.wave);
				scientists = ss.wave >= 8 ? 2 : 1;
				hackers = Math.min(3, 1 + (ss.wave - 4) / 4);
				husks = Math.max(2, total / 4);
				skeletons = Math.max(2, total / 3);
				zombies = Math.max(2, total - scientists - hackers - husks - skeletons);
			}
		}

		int idx = 0;
		for (int i = 0; i < zombies; i++, idx++) spawnSiegeMob(arcade, ss, EntityTypes.ZOMBIE.create(arcade, EntitySpawnReason.EVENT), gates[idx % 4], 0.0);
		for (int i = 0; i < husks; i++, idx++) {
			Mob h = EntityTypes.HUSK.create(arcade, EntitySpawnReason.EVENT);
			if (h != null && ss.wave >= 4) h.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
			spawnSiegeMob(arcade, ss, h, gates[idx % 4], 24.0);
		}
		for (int i = 0; i < skeletons; i++, idx++) spawnSiegeMob(arcade, ss, EntityTypes.SKELETON.create(arcade, EntitySpawnReason.EVENT), gates[idx % 4], 0.0);
		for (int i = 0; i < hackers; i++, idx++) {
			Mob hk = EntityTypes.STRAY.create(arcade, EntitySpawnReason.EVENT);
			if (hk != null) {
				hk.addTag(TAG_SIEGE_HACKER);
				hk.setCustomName(Component.literal("§b⚡ Взломщик Турелей"));
				hk.setCustomNameVisible(true);
				hk.setGlowingTag(true);
				hk.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CHAINMAIL_HELMET));
				hk.setDropChance(EquipmentSlot.HEAD, 0.0f);
			}
			spawnSiegeMob(arcade, ss, hk, gates[idx % 4], 32.0);
		}
		for (int i = 0; i < scientists; i++, idx++) {
			Mob sci = ModEntities.ZOMBIE_SCIENTIST.create(arcade, EntitySpawnReason.EVENT);
			spawnSiegeMob(arcade, ss, sci, gates[idx % 4], 85.0); // Arena-nerfed 85 HP mini-boss!
		}

		// Bosses strictly at Waves 10, 15, 20+ (arena-balanced HP!)
		boolean bossWave = ss.wave >= 10 && ss.wave % 5 == 0;
		if (bossWave) {
			Mob boss;
			double bossHp;
			if (ss.wave == 10) {
				boss = ModEntities.HYBRID_BOSS.create(arcade, EntitySpawnReason.EVENT);
				bossHp = 260.0;
			} else if (ss.wave == 15) {
				boss = ModEntities.MEGA_SCORN.create(arcade, EntitySpawnReason.EVENT);
				bossHp = 300.0;
			} else {
				boss = ModEntities.GRENDEL.create(arcade, EntitySpawnReason.EVENT);
				bossHp = 520.0;
			}
			spawnSiegeMob(arcade, ss, boss, new int[]{0, 35}, bossHp);
		}

		for (UUID uid : ss.players) {
			if (ss.eliminated.contains(uid)) continue;
			ServerPlayer sp = arcade.getServer().getPlayerList().getPlayer(uid);
			if (sp != null) {
				String tag = bossWave ? " §4+ БОСС!" : (scientists > 0 ? " §6+ Зомби-Учёный!" : "") + (hackers > 0 ? " §b+ Взломщик!" : "");
				sp.sendSystemMessage(Component.literal("§c§l[ВОЛНА " + ss.wave + "] §fВрагов: §e" + ss.activeEnemies.size() + tag));
				arcade.playSound(null, sp.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 1.3f, 0.92f);
			}
		}
	}

	private static ServerPlayer findNearestSiegePlayer(MinecraftServer server, SiegeSession ss, Entity mob) {
		ServerPlayer best = null;
		double bestSq = Double.MAX_VALUE;
		for (UUID uid : ss.players) {
			if (ss.eliminated.contains(uid)) continue;
			ServerPlayer sp = server.getPlayerList().getPlayer(uid);
			if (sp == null || !sp.isAlive() || sp.hasDisconnected() || !GameModeManager.isArcade(sp.level())) continue;
			double d = mob.distanceToSqr(sp);
			if (d < bestSq) { bestSq = d; best = sp; }
		}
		return best;
	}

	private static void spawnSiegeMob(ServerLevel arcade, SiegeSession ss, Mob mob, int[] gate, double overrideHp) {
		if (mob == null) return;
		if (overrideHp > 0.0) {
			var maxHp = mob.getAttribute(Attributes.MAX_HEALTH);
			if (maxHp != null) maxHp.setBaseValue(overrideHp);
			mob.setHealth((float) overrideHp);
		}
		var follow = mob.getAttribute(Attributes.FOLLOW_RANGE);
		if (follow != null) follow.setBaseValue(96.0);
		mob.setCanPickUpLoot(false);
		mob.setAggressive(true);
		double jx = (arcade.getRandom().nextDouble() - 0.5) * 4.0;
		double jz = (arcade.getRandom().nextDouble() - 0.5) * 4.0;
		mob.addTag(TAG_MINIGAME_ENTITY);
		mob.setPos(SIEGE_X + gate[0] + jx, BASE_Y + 1.1, gate[1] + jz);
		ss.activeEnemies.add(mob.getUUID());
		arcade.addFreshEntity(mob);
		ServerPlayer nearest = findNearestSiegePlayer(arcade.getServer(), ss, mob);
		if (nearest != null) {
			mob.setTarget(nearest);
			mob.getNavigation().moveTo(nearest, 1.28);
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
			for (UUID tid : ss.turrets) {
				Entity t = arcade.getEntity(tid);
				if (t != null) t.discard();
			}
			for (UUID gid : ss.allyGolems) {
				Entity g = arcade.getEntity(gid);
				if (g != null) g.discard();
			}
			for (BarricadeWall w : ss.barricades) {
				for (BlockPos bp : w.blocks()) {
					if (arcade.getBlockState(bp).is(Blocks.STAINED_GLASS_PANE.cyan())) {
						arcade.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
					}
				}
			}
			for (FrostTrap tr : ss.frostTraps) {
				if (tr.displayId() != null && arcade.getEntity(tr.displayId()) instanceof Entity e) e.discard();
			}
			for (HealBeacon hb : ss.healBeacons) {
				if (hb.displayId() != null && arcade.getEntity(hb.displayId()) instanceof Entity e) e.discard();
			}
			for (TeslaCoil tc : ss.teslaCoils) {
				if (tc.displayId() != null && arcade.getEntity(tc.displayId()) instanceof Entity e) e.discard();
			}
			if (ss.shopkeeperId != null) {
				Entity shop = arcade.getEntity(ss.shopkeeperId);
				if (shop != null) shop.discard();
			}
			purgeArenaEntities(arcade, SIEGE_X, 0, 56);
		}
		for (UUID uid : ss.players) {
			ServerPlayer sp = server.getPlayerList().getPlayer(uid);
			if (sp != null) SymbiotePlayerManager.clearTempSiegeSymbiote(arcade, sp);
		}
		for (UUID sid : new HashSet<>(ss.spectators)) {
			ServerPlayer spec = server.getPlayerList().getPlayer(sid);
			if (spec != null) restorePlayer(server, spec, null, 0, null, 0, false);
		}
		activeSiege = null;
	}

	/**
	 * MASSIVE r=46 (93x93) Multi-Zone Citadel Fortress for Arena Siege v2.6.0:
	 *  - Raised central Citadel dais + glowing power conduits out to 4 distinct quadrants:
	 *      NE Foundry (magma grates + anvils + furnaces), NW Armory (crates + barrels + cover),
	 *      SE Crystal Garden (moss + amethyst spires), SW Command Trench (stone barricades + bridge)
	 *  - 2 Slime Jump Pads launching players onto the corner sniper towers!
	 *  - 4 flush recessed gatehouses with iron bars & soul lanterns (zero floating obsidian, no bare floor lanterns!)
	 *  - Expanded striped Red/White Wool Market Square at (SIEGE_X, BASE_Y, -14) for the Shopkeeper!
	 */
	private static void buildSiegeArena(ServerLevel arcade) {
		BlockPos marker = new BlockPos(SIEGE_X, BASE_Y - 1, 0);
		if (arcade.getBlockState(marker).is(Blocks.NETHER_GOLD_ORE)) return; // v2.6.0 r=46 multi-zone fortress!

		int rMax = 46;
		BlockState air = Blocks.AIR.defaultBlockState();
		BlockState basalt = Blocks.SMOOTH_BASALT.defaultBlockState();
		BlockState dsBrick = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
		BlockState dsCracked = Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState();
		BlockState dsTile = Blocks.DEEPSLATE_TILES.defaultBlockState();
		BlockState dsPolished = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
		BlockState blackBrick = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
		BlockState chiseledBlack = Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState();
		BlockState stoneBrick = Blocks.STONE_BRICKS.defaultBlockState();
		BlockState mossyBrick = Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
		BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
		BlockState lightBlueGlass = Blocks.STAINED_GLASS.lightBlue().defaultBlockState();
		BlockState cyanGlass = Blocks.STAINED_GLASS.cyan().defaultBlockState();

		for (int dx = -rMax; dx <= rMax; dx++) {
			for (int dz = -rMax; dz <= rMax; dz++) {
				double d = Math.sqrt(dx * dx + dz * dz);
				if (d > rMax + 0.5) continue;
				for (int y = BASE_Y + 1; y <= BASE_Y + 16; y++) {
					arcade.setBlock(new BlockPos(SIEGE_X + dx, y, dz), air, 3);
				}

				boolean wall = d >= rMax - 1.6;
				boolean trimRing = Math.abs(d - 18.0) < 0.7 || Math.abs(d - 32.0) < 0.7;
				boolean road = Math.abs(dx) <= 2 || Math.abs(dz) <= 2;
				boolean glowStrip = (Math.abs(dx) == 2 && Math.abs(dz) > 6 && Math.abs(dz) < 40 && Math.abs(dz) % 4 == 0)
						|| (Math.abs(dz) == 2 && Math.abs(dx) > 6 && Math.abs(dx) < 40 && Math.abs(dx) % 4 == 0);

				BlockState under = basalt;
				BlockState floor;
				if (wall) {
					floor = blackBrick;
				} else if (d < 5.0) {
					if (d < 1.8) { under = seaLantern; floor = cyanGlass; }
					else if (((Math.abs(dx) + Math.abs(dz)) & 1) == 0) floor = chiseledBlack;
					else floor = dsPolished;
				} else if (glowStrip) {
					under = seaLantern;
					floor = lightBlueGlass;
				} else if (trimRing) {
					floor = blackBrick;
				} else if (road) {
					floor = (Math.abs(dx) == 0 || Math.abs(dz) == 0) ? stoneBrick : dsPolished;
				} else {
					if (dx > 0 && dz < 0 && Math.abs(dx - 20) <= 5 && Math.abs(dz + 20) <= 5) {
						if (((dx + dz) & 1) == 0 && d < 30) { under = Blocks.MAGMA_BLOCK.defaultBlockState(); floor = Blocks.STAINED_GLASS.orange().defaultBlockState(); }
						else floor = dsTile;
					} else if (dx > 0 && dz > 0 && Math.abs(dx - 20) <= 5 && Math.abs(dz - 20) <= 5) {
						floor = ((dx + dz) % 3 == 0) ? Blocks.MOSS_BLOCK.defaultBlockState() : mossyBrick;
					} else if (dx < 0 && dz < 0 && Math.abs(dx + 20) <= 5 && Math.abs(dz + 20) <= 5) {
						floor = ((dx + dz) & 1) == 0 ? Blocks.SMOOTH_QUARTZ.defaultBlockState() : Blocks.SANDSTONE.defaultBlockState();
					} else {
						int h = Math.abs(dx * 7 + dz * 13) % 11;
						floor = ((dx / 3 + dz / 3) & 1) == 0
								? (h == 0 ? Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState() : dsTile)
								: (h == 1 ? mossyBrick : stoneBrick);
					}
				}

				arcade.setBlock(new BlockPos(SIEGE_X + dx, BASE_Y - 1, dz), under, 3);
				arcade.setBlock(new BlockPos(SIEGE_X + dx, BASE_Y, dz), floor, 3);

				if (wall) {
					double angle = Math.atan2(dz, dx);
					boolean buttress = Math.abs(Math.sin(angle * 8.0)) > 0.94;
					for (int y = BASE_Y + 1; y <= BASE_Y + 12; y++) {
						BlockState ws;
						if (y == BASE_Y + 12) {
							ws = ((dx + dz) & 1) == 0 ? blackBrick : air;
						} else if (y == BASE_Y + 11) {
							ws = Blocks.POLISHED_DEEPSLATE_SLAB.defaultBlockState();
						} else if (y == BASE_Y + 1 || y == BASE_Y + 6) {
							ws = chiseledBlack;
						} else if (buttress) {
							ws = blackBrick;
						} else if (y == BASE_Y + 8 && (Math.abs(dx) + Math.abs(dz)) % 7 == 0) {
							ws = seaLantern;
						} else {
							ws = ((dx * 3 + y * 5 + dz) % 9 == 0) ? dsCracked : dsBrick;
						}
						arcade.setBlock(new BlockPos(SIEGE_X + dx, y, dz), ws, 3);
					}
				}
			}
		}

		// 4 Flush Recessed Fortress Gatehouses at r = 44
		int[][] gates = {{0, 44, 0, 1}, {0, -44, 0, -1}, {44, 0, 1, 0}, {-44, 0, -1, 0}};
		for (int[] g : gates) {
			int gx0 = SIEGE_X + g[0], gz0 = g[1];
			int px = g[2] == 0 ? 1 : 0;
			int pz = g[3] == 0 ? 1 : 0;
			for (int off = -3; off <= 3; off++) {
				for (int depth = -2; depth <= 1; depth++) {
					int bx = gx0 + px * off + g[2] * depth;
					int bz = gz0 + pz * off + g[3] * depth;
					if (Math.abs(off) <= 2) {
						for (int y = BASE_Y + 1; y <= BASE_Y + 6; y++) {
							if (y == BASE_Y + 6 || (y == BASE_Y + 5 && Math.abs(off) == 2)) {
								arcade.setBlock(new BlockPos(bx, y, bz), chiseledBlack, 3);
							} else if (depth == 1 && y >= BASE_Y + 4) {
								arcade.setBlock(new BlockPos(bx, y, bz), Blocks.IRON_BARS.defaultBlockState(), 3);
							} else {
								arcade.setBlock(new BlockPos(bx, y, bz), air, 3);
							}
						}
					} else if (depth <= 0) {
						for (int y = BASE_Y + 1; y <= BASE_Y + 8; y++) {
							arcade.setBlock(new BlockPos(bx, y, bz), blackBrick, 3);
						}
						arcade.setBlock(new BlockPos(bx, BASE_Y + 4, bz), Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false), 3);
					}
				}
			}
			for (int off = -2; off <= 2; off++) {
				arcade.setBlock(new BlockPos(gx0 - g[2] * 3 + px * off, BASE_Y, gz0 - g[3] * 3 + pz * off), chiseledBlack, 3);
			}
		}

		// 4 Thematic Corner Sniper Towers (±24, ±24) with stairs & corner Soul Campfires
		int[][] towers = {{-24, -24}, {24, -24}, {-24, 24}, {24, 24}};
		for (int[] tw : towers) {
			int tx = SIEGE_X + tw[0], tz = tw[1];
			for (int ox = -2; ox <= 2; ox++) {
				for (int oz = -2; oz <= 2; oz++) {
					boolean edge = Math.abs(ox) == 2 || Math.abs(oz) == 2;
					boolean corner = Math.abs(ox) == 2 && Math.abs(oz) == 2;
					arcade.setBlock(new BlockPos(tx + ox, BASE_Y + 4, tz + oz), dsPolished, 3);
					if (edge) {
						if (corner) {
							for (int y = BASE_Y + 1; y <= BASE_Y + 4; y++) {
								arcade.setBlock(new BlockPos(tx + ox, y, tz + oz), blackBrick, 3);
							}
							arcade.setBlock(new BlockPos(tx + ox, BASE_Y + 5, tz + oz), Blocks.SOUL_CAMPFIRE.defaultBlockState(), 3);
						} else if ((Math.abs(ox) + Math.abs(oz)) % 2 == 0) {
							arcade.setBlock(new BlockPos(tx + ox, BASE_Y + 5, tz + oz), Blocks.STONE_BRICK_WALL.defaultBlockState(), 3);
						}
					}
				}
			}
			int stepDirX = tw[0] > 0 ? -1 : 1;
			for (int st = 1; st <= 4; st++) {
				int sx = tx + stepDirX * (2 + (5 - st));
				for (int h = 1; h <= st; h++) {
					arcade.setBlock(new BlockPos(sx, BASE_Y + h, tz), stoneBrick, 3);
					arcade.setBlock(new BlockPos(sx, BASE_Y + h, tz + (tw[1] > 0 ? -1 : 1)), stoneBrick, 3);
				}
			}
		}

		// Quadrant Landmarks: Forge Anvils, Armory Barrels, Crystal Spires & Slime Jump Pads!
		arcade.setBlock(new BlockPos(SIEGE_X + 20, BASE_Y + 1, -18), Blocks.ANVIL.defaultBlockState(), 3);
		arcade.setBlock(new BlockPos(SIEGE_X + 22, BASE_Y + 1, -18), Blocks.BARREL.defaultBlockState(), 3);
		arcade.setBlock(new BlockPos(SIEGE_X - 20, BASE_Y + 1, -18), Blocks.BARREL.defaultBlockState(), 3);
		arcade.setBlock(new BlockPos(SIEGE_X - 22, BASE_Y + 1, -18), Blocks.CHEST.defaultBlockState(), 3);
		arcade.setBlock(new BlockPos(SIEGE_X + 21, BASE_Y + 1, 21), Blocks.AMETHYST_BLOCK.defaultBlockState(), 3);
		arcade.setBlock(new BlockPos(SIEGE_X + 21, BASE_Y + 2, 21), Blocks.AMETHYST_CLUSTER.defaultBlockState(), 3);
		arcade.setBlock(new BlockPos(SIEGE_X + 19, BASE_Y + 1, 22), Blocks.AMETHYST_BLOCK.defaultBlockState(), 3);
		arcade.setBlock(new BlockPos(SIEGE_X - 20, BASE_Y + 1, 18), Blocks.DEEPSLATE_TILE_WALL.defaultBlockState(), 3);
		arcade.setBlock(new BlockPos(SIEGE_X - 19, BASE_Y + 1, 18), Blocks.DEEPSLATE_TILE_WALL.defaultBlockState(), 3);
		arcade.setBlock(new BlockPos(SIEGE_X - 8, BASE_Y, -6), Blocks.SLIME_BLOCK.defaultBlockState(), 3);
		arcade.setBlock(new BlockPos(SIEGE_X + 8, BASE_Y, -6), Blocks.SLIME_BLOCK.defaultBlockState(), 3);

		// 8 Mid-field Tactical Pillars with mounted hanging lanterns (NO bare floor lanterns!)
		int[][] cover = {{-13, 0}, {13, 0}, {0, 15}, {-15, 11}, {15, 11}, {-15, -10}, {15, -10}, {0, 27}};
		for (int[] c : cover) {
			int cx = SIEGE_X + c[0], cz = c[1];
			arcade.setBlock(new BlockPos(cx, BASE_Y + 1, cz), Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), 3);
			arcade.setBlock(new BlockPos(cx, BASE_Y + 2, cz), Blocks.QUARTZ_PILLAR.defaultBlockState(), 3);
			arcade.setBlock(new BlockPos(cx, BASE_Y + 3, cz), Blocks.QUARTZ_PILLAR.defaultBlockState(), 3);
			arcade.setBlock(new BlockPos(cx, BASE_Y + 4, cz), chiseledBlack, 3);
			arcade.setBlock(new BlockPos(cx, BASE_Y + 5, cz), Blocks.SPRUCE_FENCE.defaultBlockState(), 3);
			arcade.setBlock(new BlockPos(cx + (c[0] >= 0 ? -1 : 1), BASE_Y + 5, cz), Blocks.SPRUCE_FENCE.defaultBlockState(), 3);
			arcade.setBlock(new BlockPos(cx + (c[0] >= 0 ? -1 : 1), BASE_Y + 4, cz), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), 3);
			arcade.setBlock(new BlockPos(cx - 1, BASE_Y + 1, cz), Blocks.DEEPSLATE_TILE_WALL.defaultBlockState(), 3);
			arcade.setBlock(new BlockPos(cx + 1, BASE_Y + 1, cz), Blocks.DEEPSLATE_TILE_WALL.defaultBlockState(), 3);
		}

		// Expanded Striped Red/White Wool Market Stall at (SIEGE_X, BASE_Y, -14) for the Shopkeeper!
		int sx = SIEGE_X, sz = -14;
		BlockState redWool = Blocks.WOOL.red().defaultBlockState();
		BlockState whiteWool = Blocks.WOOL.white().defaultBlockState();
		BlockState sprucePlanks = Blocks.SPRUCE_PLANKS.defaultBlockState();
		BlockState spruceSlab = Blocks.SPRUCE_SLAB.defaultBlockState();
		BlockState spruceFence = Blocks.SPRUCE_FENCE.defaultBlockState();
		for (int ox = -4; ox <= 4; ox++) {
			for (int oz = -2; oz <= 2; oz++) {
				arcade.setBlock(new BlockPos(sx + ox, BASE_Y, sz + oz),
						(Math.abs(ox) == 4 || Math.abs(oz) == 2) ? sprucePlanks : Blocks.SMOOTH_QUARTZ.defaultBlockState(), 3);
				if (Math.abs(ox) <= 3 && Math.abs(oz) <= 1) {
					arcade.setBlock(new BlockPos(sx + ox, BASE_Y + 1, sz + oz),
							((ox + oz) & 1) == 0 ? Blocks.CARPET.red().defaultBlockState() : Blocks.CARPET.white().defaultBlockState(), 3);
				}
				int roofY = oz <= -1 ? BASE_Y + 5 : BASE_Y + 4;
				arcade.setBlock(new BlockPos(sx + ox, roofY, sz + oz), (Math.abs(ox) & 1) == 0 ? redWool : whiteWool, 3);
			}
		}
		for (int px : new int[]{-4, 4}) {
			for (int pz : new int[]{-2, 2}) {
				int topY = pz == -2 ? BASE_Y + 4 : BASE_Y + 3;
				for (int y = BASE_Y + 1; y <= topY; y++) {
					arcade.setBlock(new BlockPos(sx + px, y, sz + pz), spruceFence, 3);
				}
			}
		}
		for (int ox = -3; ox <= 3; ox++) {
			arcade.setBlock(new BlockPos(sx + ox, BASE_Y + 1, sz - 2), sprucePlanks, 3);
			arcade.setBlock(new BlockPos(sx + ox, BASE_Y + 2, sz - 2), Math.abs(ox) == 2 ? Blocks.CHEST.defaultBlockState() : (Math.abs(ox) == 1 ? Blocks.BARREL.defaultBlockState() : spruceFence), 3);
			arcade.setBlock(new BlockPos(sx + ox, BASE_Y + 1, sz + 1), spruceSlab, 3);
		}
		arcade.setBlock(new BlockPos(sx - 3, BASE_Y + 3, sz + 2), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), 3);
		arcade.setBlock(new BlockPos(sx + 3, BASE_Y + 3, sz + 2), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), 3);

		arcade.setBlock(marker, Blocks.NETHER_GOLD_ORE.defaultBlockState(), 3);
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
			ServerPlayer sp = null;
			for (UUID uid : ds.players) {
				ServerPlayer cand = server.getPlayerList().getPlayer(uid);
				if (cand != null && cand.isAlive()) { sp = cand; break; }
			}
			if (sp != null) {
				tickDuelBotAI(arcade, ds, bot, sp);
				if (ds.elapsed % 10 == 0) {
					String status = ds.botRetreatTicks > 0 ? " §e[Хил]" : (ds.botGuarding ? " §b[Щит]" : "");
					sp.sendOverlayMessage(Component.literal("§6" + fighterNameRu(ds.fighter) + " §7[" + diffRu(ds.diffLevel) + "]"
							+ status + " §c" + Math.round(bot.getHealth()) + "/" + Math.round(bot.getMaxHealth()) + " HP  §8| §d♪ [N]"));
				}
			}
		} else if (ds.elapsed > 30) {
			finishDuel(server, true);
		}
	}

	/** Smart Tactical PvP Brain for AI Duel — strafing, jump-crits, Axe shield-break, reactive guard, kiting & gapple heals! */
	private static void tickDuelBotAI(ServerLevel arcade, DuelSession ds, Mob bot, ServerPlayer sp) {
		int lvl = ds.diffLevel; // 1=easy, 2=normal, 3=hard, 4=extreme
		if (ds.botSwapCd > 0) ds.botSwapCd--;
		if (ds.botJumpCd > 0) ds.botJumpCd--;
		if (ds.botAttackCd > 0) ds.botAttackCd--;
		if (ds.botShieldBreakCd > 0) ds.botShieldBreakCd--;
		if (ds.botRangedCd > 0) ds.botRangedCd--;
		if (ds.botWtapTicks > 0) ds.botWtapTicks--;
		if (ds.botGuardCd > 0) ds.botGuardCd--;
		if (ds.botGuardTicks > 0) {
			ds.botGuardTicks--;
			if (ds.botGuardTicks == 0) {
				ds.botGuarding = false;
				bot.stopUsingItem();
			}
		}

		// Keep bot inside Colosseum walls
		double bDistSq = (bot.getX() - (DUEL_X + 0.5)) * (bot.getX() - (DUEL_X + 0.5)) + bot.getZ() * bot.getZ();
		if (bot.getY() < BASE_Y - 2.0 || bDistSq > 22.8 * 22.8) {
			bot.teleportTo(arcade, DUEL_X + 0.5, BASE_Y + 1.1, 0.5, Set.of(), bot.getYRot(), 0.0f, false);
			bot.setDeltaMovement(Vec3.ZERO);
		}

		Vec3 toPlayer = sp.position().subtract(bot.position());
		Vec3 flat = new Vec3(toPlayer.x, 0.0, toPlayer.z);
		double dist = Math.max(0.01, flat.length());
		Vec3 fwd = flat.scale(1.0 / dist);
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
		float targetYaw = (float) (-Math.atan2(fwd.x, fwd.z) * Mth.RAD_TO_DEG);
		bot.setYRot(targetYaw);
		bot.yHeadRot = targetYaw;
		bot.yBodyRot = targetYaw;
		bot.getLookControl().setLookAt(sp, 35.0f, 35.0f);
		bot.setTarget(sp);

		// 1. Tactical Retreat & Golden Apple heal (Normal/Hard/Extreme!)
		if (ds.botRetreatTicks > 0) {
			ds.botRetreatTicks--;
			Vec3 away = fwd.scale(-1.0).add(right.scale(ds.botStrafeDir * 0.45)).normalize();
			double rSpd = 0.28 + lvl * 0.015;
			Vec3 cur = bot.getDeltaMovement();
			bot.setDeltaMovement(Mth.lerp(0.35, cur.x, away.x * rSpd), cur.y, Mth.lerp(0.35, cur.z, away.z * rSpd));
			if (ds.botRetreatTicks % 7 == 0) {
				arcade.playSound(null, bot.blockPosition(), SoundEvents.GENERIC_EAT.value(), SoundSource.HOSTILE, 0.9f, 1.0f);
				arcade.sendParticles(ParticleTypes.HEART, bot.getX(), bot.getY() + 1.8, bot.getZ(), 2, 0.25, 0.2, 0.25, 0.02);
			}
			if (ds.botRetreatTicks == 0) {
				bot.heal(10.0f);
				bot.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 20 * 15, 0, false, false, false));
				bot.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 80, 0, false, false, false));
				arcade.playSound(null, bot.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.HOSTILE, 1.0f, 1.0f);
				arcade.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, bot.getX(), bot.getY() + 1.2, bot.getZ(), 8, 0.3, 0.3, 0.3, 0.08);
				setDuelBotHeldWeapon(bot, ds, 0);
			}
			return;
		}
		if (lvl >= 2 && ds.botHealCharges > 0 && ds.botSwapCd <= 0 && bot.getHealth() < bot.getMaxHealth() * 0.45f) {
			ds.botHealCharges--;
			ds.botSwapCd = lvl >= 4 ? 120 : 180;
			ds.botRetreatTicks = lvl >= 4 ? 22 : 28;
			ds.botStrafeDir = arcade.getRandom().nextBoolean() ? 1 : -1;
			setDuelBotHeldWeapon(bot, ds, 3);
			if (bot.onGround()) bot.setDeltaMovement(bot.getDeltaMovement().add(fwd.scale(-0.35)));
			return;
		}

		// 2. Dynamic strafe direction switching + Arrow Dodge!
		if (ds.botStrafeTimer <= 0) {
			ds.botStrafeDir = arcade.getRandom().nextBoolean() ? 1 : -1;
			ds.botStrafeTimer = switch (lvl) {
				case 4 -> 14 + arcade.getRandom().nextInt(14);
				case 3 -> 18 + arcade.getRandom().nextInt(18);
				case 2 -> 28 + arcade.getRandom().nextInt(22);
				default -> 40 + arcade.getRandom().nextInt(25);
			};
		} else {
			ds.botStrafeTimer--;
		}
		boolean playerDrawingBow = sp.isUsingItem() && (sp.getUseItem().is(Items.BOW) || sp.getUseItem().is(Items.CROSSBOW));
		if (playerDrawingBow && lvl >= 2 && ds.elapsed % 12 == 0) {
			ds.botStrafeDir = -ds.botStrafeDir;
		}

		// 3. Reactive Shield Guard against arrows or right after combo (Hard/Extreme!)
		boolean canShield = bot.getItemBySlot(EquipmentSlot.OFFHAND).is(Items.SHIELD);
		if (canShield && lvl >= 3 && !ds.botGuarding && ds.botGuardCd <= 0) {
			if ((playerDrawingBow && dist > 3.5) || (ds.botWtapTicks > 6 && dist < 4.5 && arcade.getRandom().nextInt(4) == 0)) {
				ds.botGuarding = true;
				ds.botGuardTicks = playerDrawingBow ? 22 : 14;
				ds.botGuardCd = lvl >= 4 ? 55 : 85;
				bot.startUsingItem(InteractionHand.OFF_HAND);
			}
		}

		// 4. Ranged / Bow switching for Archer, Classic & Ranged kits!
		boolean isRangedKit = "archer".equals(ds.fighter) || "ranged".equals(ds.kit) || "classic".equals(ds.kit);
		boolean preferBow = ("archer".equals(ds.fighter) || "ranged".equals(ds.kit)) ? dist > 4.2 : ("classic".equals(ds.kit) && dist > 7.5);
		if (isRangedKit && preferBow && lvl >= 2) {
			setDuelBotHeldWeapon(bot, ds, 1);
			// Kite & dodge while firing arrows with lead prediction!
			double moveFwd = dist < 6.5 ? -0.65 : (dist > 13.5 ? 0.85 : 0.0);
			double strafeWt = lvl >= 4 ? 0.95 : 0.72;
			Vec3 wish = fwd.scale(moveFwd).add(right.scale(ds.botStrafeDir * strafeWt));
			if (wish.lengthSqr() > 1e-4) wish = wish.normalize();
			double spd = 0.25 + lvl * 0.015;
			Vec3 cur = bot.getDeltaMovement();
			bot.setDeltaMovement(Mth.lerp(0.30, cur.x, wish.x * spd), cur.y, Mth.lerp(0.30, cur.z, wish.z * spd));

			if (ds.botRangedCd <= 0 && bot.hasLineOfSight(sp)) {
				ds.botRangedCd = switch (lvl) {
					case 4 -> 24;
					case 3 -> 32;
					default -> 44;
				};
				Arrow arrow = EntityTypes.ARROW.create(arcade, EntitySpawnReason.EVENT);
				if (arrow != null) {
					arrow.setOwner(bot);
					arrow.setPos(bot.getX(), bot.getEyeY() - 0.1, bot.getZ());
					double flightT = dist / 2.2;
					double tx = sp.getX() + sp.getDeltaMovement().x * flightT * (lvl >= 3 ? 0.9 : 0.3);
					double ty = sp.getY(0.55) + dist * 0.075;
					double tz = sp.getZ() + sp.getDeltaMovement().z * flightT * (lvl >= 3 ? 0.9 : 0.3);
					Vec3 shot = new Vec3(tx - arrow.getX(), ty - arrow.getY(), tz - arrow.getZ()).normalize();
					float spread = lvl >= 4 ? 1.2f : (lvl >= 3 ? 2.4f : 4.2f);
					arrow.shoot(shot.x, shot.y, shot.z, 2.2f, spread);
					arrow.setBaseDamage(2.5 + lvl * 0.5);
					arcade.addFreshEntity(arrow);
					arcade.playSound(null, bot.blockPosition(), SoundEvents.ARROW_SHOOT, SoundSource.HOSTILE, 1.0f, 1.0f);
				}
			}
			return;
		}

		// 5. Melee Smart Movement: Circle-Strafing, W-Tap Spacing & Timed Jump-Crits!
		boolean playerBlocking = sp.isBlocking();
		if (playerBlocking && lvl >= 2 && ds.botShieldBreakCd <= 0 && dist <= 3.8) {
			setDuelBotHeldWeapon(bot, ds, 2); // Equip matching Axe to break player's shield!
		} else {
			setDuelBotHeldWeapon(bot, ds, 0);
		}

		double strafeAmt = switch (lvl) {
			case 4 -> 0.92;
			case 3 -> 0.72;
			case 2 -> 0.48;
			default -> 0.18;
		};
		double fwdAmt;
		if (ds.botWtapTicks > 0) {
			fwdAmt = -0.35; // Crisp W-tap micro backstep for knockback combo!
		} else if (dist > 3.1) {
			fwdAmt = 1.0;
		} else if (dist < 1.9) {
			fwdAmt = -0.45;
		} else {
			fwdAmt = 0.25;
		}
		Vec3 wish = fwd.scale(fwdAmt).add(right.scale(ds.botStrafeDir * strafeAmt));
		if (wish.lengthSqr() > 1e-4) wish = wish.normalize();
		double baseSpd = 0.23 + lvl * 0.022 + ("ninja".equals(ds.fighter) ? 0.03 : 0.0);
		if (ds.botGuarding) baseSpd *= 0.6;
		Vec3 cur = bot.getDeltaMovement();
		double vy = cur.y;
		// Jump-Crit approach!
		if (lvl >= 2 && dist >= 2.3 && dist <= 4.7 && bot.onGround() && ds.botJumpCd <= 0 && !ds.botGuarding && ds.botWtapTicks <= 0) {
			int critChance = lvl >= 4 ? 2 : (lvl >= 3 ? 3 : 6);
			if (arcade.getRandom().nextInt(critChance) == 0) {
				vy = 0.42;
				ds.botJumpCd = lvl >= 4 ? 24 : (lvl >= 3 ? 34 : 50);
			}
		}
		bot.setDeltaMovement(Mth.lerp(0.38, cur.x, wish.x * baseSpd), vy, Mth.lerp(0.38, cur.z, wish.z * baseSpd));

		// 6. Active Melee Attack: Shield-Break + Jump-Crits!
		if (dist <= 3.35 && ds.botAttackCd <= 0 && !ds.botGuarding && bot.hasLineOfSight(sp)) {
			if (playerBlocking && lvl >= 2 && ds.botShieldBreakCd <= 0) {
				// REAL Axe Shield-Break!
				setDuelBotHeldWeapon(bot, ds, 2);
				sp.getCooldowns().addCooldown(new ItemStack(Items.SHIELD), lvl >= 4 ? 95 : 70);
				sp.stopUsingItem();
				ds.botShieldBreakCd = lvl >= 4 ? 55 : 85;
				ds.botAttackCd = lvl >= 4 ? 10 : 14;
				arcade.playSound(null, sp.blockPosition(), SoundEvents.SHIELD_BREAK.value(), SoundSource.PLAYERS, 1.2f, 1.0f);
				arcade.sendParticles(ParticleTypes.CRIT, sp.getX(), sp.getY() + 1.1, sp.getZ(), 10, 0.3, 0.3, 0.3, 0.15);
				sp.sendOverlayMessage(Component.literal("§c§l⚔ ТВОЙ ЩИТ ПРОБИТ ТОПОРОМ!"));
				return;
			}
			boolean isCrit = !bot.onGround() && bot.getDeltaMovement().y < -0.04;
			double dmg = 3.0 + lvl * 1.1 + ("berserk".equals(ds.fighter) ? 1.0 : 0.0);
			if (isCrit) dmg *= 1.45;
			sp.hurtServer(arcade, arcade.damageSources().mobAttack(bot), (float) dmg);
			if (isCrit) {
				arcade.playSound(null, sp.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 1.1f, 1.05f);
				arcade.sendParticles(ParticleTypes.CRIT, sp.getX(), sp.getY() + 1.2, sp.getZ(), 12, 0.3, 0.3, 0.3, 0.18);
			} else {
				arcade.playSound(null, sp.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.9f, 1.0f);
			}
			sp.push(fwd.x * (lvl >= 4 ? 0.38 : 0.28), 0.14, fwd.z * (lvl >= 4 ? 0.38 : 0.28));
			ds.botAttackCd = switch (lvl) {
				case 4 -> 11;
				case 3 -> 14;
				case 2 -> 18;
				default -> 24;
			};
			if (lvl >= 3) ds.botWtapTicks = 7; // Crisp W-tap after hit!
		}
	}

	private static void setDuelBotHeldWeapon(Mob bot, DuelSession ds, int mode) {
		if (ds.botWeaponMode == mode) return;
		ds.botWeaponMode = mode;
		int armorTier = switch (ds.kit) {
			case "netherite" -> 3;
			case "axe" -> ds.diffLevel >= 3 ? 2 : 1;
			case "iron_pure", "ranged" -> 1;
			default -> ds.diffLevel >= 4 ? 3 : (ds.diffLevel >= 3 ? 2 : 1);
		};
		Item item = switch (mode) {
			case 1 -> Items.BOW;
			case 2 -> armorTier >= 3 ? Items.NETHERITE_AXE : (armorTier == 2 ? Items.DIAMOND_AXE : Items.IRON_AXE);
			case 3 -> Items.GOLDEN_APPLE;
			default -> ("axe".equals(ds.kit) || "berserk".equals(ds.fighter))
					? (armorTier >= 3 ? Items.NETHERITE_AXE : (armorTier == 2 ? Items.DIAMOND_AXE : Items.IRON_AXE))
					: (armorTier >= 3 ? Items.NETHERITE_SWORD : (armorTier == 2 ? Items.DIAMOND_SWORD : Items.IRON_SWORD));
		};
		bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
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

		// Animate spinning 3D Gift Boxes placed right before emerald boost strips!
		for (int i = 0; i < RACE_ORBS.length; i++) {
			if (rs.orbCooldowns[i] > 0) {
				rs.orbCooldowns[i]--;
				if (rs.orbCooldowns[i] == 0) {
					spawnRaceGiftBox(arcade, rs, i);
				}
			} else if (server.getTickCount() % 4 == 0) {
				int[] o = RACE_ORBS[i];
				double ox = RACE_X + o[0] + 0.5;
				double bob = Math.sin(server.getTickCount() * 0.16 + i) * 0.22;
				double oy = BASE_Y + o[1] + 1.25 + bob;
				double oz = o[2] + 0.5;
				if (rs.giftBlockIds[i] != null && arcade.getEntity(rs.giftBlockIds[i]) instanceof Display.BlockDisplay bd) {
					bd.setPos(ox, oy, oz);
					bd.setTransformation(new Transformation(
							new Vector3f(-0.42f, -0.42f, -0.42f),
							new Quaternionf().rotateY((server.getTickCount() * 0.08f) + i),
							new Vector3f(0.84f, 0.84f, 0.84f),
							new Quaternionf()
					));
					bd.setTransformationInterpolationDuration(4);
				}
				if (rs.giftLabelIds[i] != null && arcade.getEntity(rs.giftLabelIds[i]) instanceof Display.TextDisplay td) {
					td.setPos(ox, oy + 0.95, oz);
				}
				arcade.sendParticles(i % 2 == 0 ? ORB_GOLD : ORB_CYAN, ox, oy, oz, 2, 0.35, 0.35, 0.35, 0.01);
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
			if (r.shieldTicks > 0) r.shieldTicks--;
			if (r.stunTicks > 0) r.stunTicks--;
			if (r.rampCd > 0) r.rampCd--;
			if (r.botGiftCd > 0) r.botGiftCd--;

			Entity pig = r.pigId != null ? arcade.getEntity(r.pigId) : null;
			if (pig == null) continue;

			ServerPlayer rider = !r.isBot ? server.getPlayerList().getPlayer(r.id) : null;
			if (!r.isBot && rider != null && rider.getVehicle() != pig) {
				rider.startRiding(pig, true, false); // Keep player seated cleanly on their racing pig!
			}

			// Active Shield glow particles
			if (r.shieldTicks > 0 && rs.elapsed % 4 == 0) {
				arcade.sendParticles(ParticleTypes.HAPPY_VILLAGER, pig.getX(), pig.getY() + 0.7, pig.getZ(), 3, 0.45, 0.3, 0.45, 0.02);
			}

			// Active Stun freeze (from Stun Grenade / Lightning!)
			if (r.stunTicks > 0) {
				pig.setDeltaMovement(0.0, Math.min(0.0, pig.getDeltaMovement().y), 0.0);
				if (rider != null) rider.connection.send(new ClientboundSetEntityMotionPacket(pig.getId(), pig.getDeltaMovement()));
				if (rs.elapsed % 4 == 0) {
					arcade.sendParticles(ParticleTypes.SNOWFLAKE, pig.getX(), pig.getY() + 0.9, pig.getZ(), 4, 0.35, 0.3, 0.35, 0.01);
				}
				continue;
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
			boolean onIce = below.is(Blocks.BLUE_ICE);
			if (below.is(Blocks.EMERALD_BLOCK) && pig instanceof LivingEntity le) {
				le.addEffect(new MobEffectInstance(MobEffects.SPEED, 35, 3, false, false, false));
				Vec3 cur = pig.getDeltaMovement();
				Vec3 h = new Vec3(cur.x, 0.0, cur.z);
				if (h.lengthSqr() > 1e-4) {
					Vec3 boost = h.normalize().scale(0.68);
					pig.setDeltaMovement(boost.x, Math.min(0.0, cur.y), boost.z);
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

			// Gift Box Pickup (right before every emerald boost strip!)
			for (int oi = 0; oi < RACE_ORBS.length; oi++) {
				if (rs.orbCooldowns[oi] > 0) continue;
				int[] o = RACE_ORBS[oi];
				if (pig.position().distanceToSqr(RACE_X + o[0] + 0.5, BASE_Y + o[1] + 1.0, o[2] + 0.5) <= 3.0 * 3.0) {
					rs.orbCooldowns[oi] = 160; // 8s respawn
					clearRaceGiftBox(arcade, rs, oi);
					giveRaceGift(arcade, rs, r, pig, rider);
					break;
				}
			}

			// AI bot uses collected gift power after a short natural delay!
			if (r.isBot && r.giftPower >= 0 && r.botGiftCd <= 0) {
				int gp = r.giftPower;
				r.giftPower = -1;
				executeRaceGiftAbility(arcade, rs, r, pig, null, gp);
			}

			// Turbo Player Steering (glass-smooth ice drift — ZERO random bouncing on ice!)
			if (!r.isBot && rider != null) {
				boolean holdingRod = rider.getMainHandItem().is(Items.CARROT_ON_A_STICK) || rider.getOffhandItem().is(Items.CARROT_ON_A_STICK);
				if (holdingRod) {
					Vec3 look = rider.getLookAngle();
					Vec3 flat = new Vec3(look.x, 0.0, look.z);
					if (flat.lengthSqr() > 1e-4) {
						flat = flat.normalize();
						double spd = (r.starTicks > 0 ? 0.58 : 0.39);
						if (onIce) spd *= 1.15;
						Vec3 cur = pig.getDeltaMovement();
						double blend = onIce ? 0.14 : 0.34;
						double vy = (onIce && r.rampCd <= 0 && cur.y > 0.02) ? 0.0 : cur.y;
						Vec3 nv = new Vec3(
								Mth.lerp(blend, cur.x, flat.x * spd),
								vy,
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

			// Smooth Waypoint-Guided AI Racer Steering (zero hopping on flat/ice segments!)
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
					double spd = r.baseBotSpeed * (r.starTicks > 0 ? 1.40 : 1.0);
					if (onIce) spd *= 1.12;
					Vec3 dir = to.normalize();
					Vec3 cur = pig.getDeltaMovement();
					double blend = onIce ? 0.16 : 0.32;
					double vy = (onIce && cur.y > 0.02) ? 0.0 : cur.y;
					pig.setDeltaMovement(Mth.lerp(blend, cur.x, dir.x * spd), vy, Mth.lerp(blend, cur.z, dir.z * spd));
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

	private static void giveRaceGift(ServerLevel arcade, RaceSession rs, RacerState r, Entity pig, ServerPlayer rider) {
		int power = arcade.getRandom().nextInt(5); // 5 Gift Box abilities!
		r.giftPower = power;
		arcade.playSound(null, pig.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.3f, 1.35f);
		arcade.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, pig.getX(), pig.getY() + 0.8, pig.getZ(), 10, 0.4, 0.4, 0.4, 0.12);
		if (r.isBot) {
			r.botGiftCd = 40 + arcade.getRandom().nextInt(60);
			return;
		}
		if (rider != null) {
			Item giftItem = switch (power) {
				case 0 -> Items.SUGAR;
				case 1 -> Items.SNOWBALL;
				case 2 -> Items.ENDER_PEARL;
				case 3 -> Items.BLAZE_ROD;
				default -> Items.GOLDEN_CARROT;
			};
			String title = switch (power) {
				case 0 -> "§e§lСУПЕР-СКОРОСТЬ §7(ПКМ: +60% на 4с!)";
				case 1 -> "§b§lСТАН-ГРАНАТА §7(ПКМ: заморозить врагов!)";
				case 2 -> "§d§lОБМЕН МЕСТАМИ §7(ПКМ: свап с впереди идущим!)";
				case 3 -> "§6§lУДАР МОЛНИИ §7(ПКМ: замедлить всех впереди!)";
				default -> "§a§lЩИТ-РЫВОК §7(ПКМ: иммунитет 4с + рывок!)";
			};
			rider.getInventory().setItem(1, new ItemStack(giftItem, 1));
			rider.sendSystemMessage(Component.literal("§6§l🎁 [ПОДАРОК] §f" + title));
		}
	}

	private static boolean tryUseRaceGift(ServerLevel arcade, ServerPlayer sp, ItemStack stack) {
		RaceSession rs = activeRace;
		if (rs == null || rs.finished || rs.countdown > 0) return false;
		int power = -1;
		if (stack.is(Items.SUGAR)) power = 0;
		else if (stack.is(Items.SNOWBALL)) power = 1;
		else if (stack.is(Items.ENDER_PEARL)) power = 2;
		else if (stack.is(Items.BLAZE_ROD)) power = 3;
		else if (stack.is(Items.GOLDEN_CARROT)) power = 4;
		if (power < 0) return false;

		RacerState r = null;
		for (RacerState cand : rs.racers) {
			if (!cand.isBot && cand.id.equals(sp.getUUID())) { r = cand; break; }
		}
		if (r == null || r.pigId == null) return false;
		Entity pig = arcade.getEntity(r.pigId);
		if (pig == null) return false;

		stack.shrink(1);
		r.giftPower = -1;
		executeRaceGiftAbility(arcade, rs, r, pig, sp, power);
		return true;
	}

	private static void executeRaceGiftAbility(ServerLevel arcade, RaceSession rs, RacerState r, Entity pig, ServerPlayer rider, int power) {
		switch (power) {
			case 0 -> { // Super Speed!
				r.starTicks = 80;
				r.shieldTicks = Math.max(r.shieldTicks, 40);
				r.nitroCd = 0;
				arcade.playSound(null, pig.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.3f, 1.5f);
				if (rider != null) rider.sendOverlayMessage(Component.literal("§e§l⚡ СУПЕР-СКОРОСТЬ АКТИВНА (4с)!"));
			}
			case 1 -> { // Stun Grenade (freezes nearby rivals within 10 blks!)
				int hit = 0;
				for (RacerState other : rs.racers) {
					if (other == r || other.finishTick >= 0 || other.shieldTicks > 0 || other.pigId == null) continue;
					Entity op = arcade.getEntity(other.pigId);
					if (op != null && op.distanceToSqr(pig) <= 12.0 * 12.0) {
						other.stunTicks = 50; // 2.5s freeze!
						if (op instanceof LivingEntity le) {
							le.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 3, false, false, false));
						}
						arcade.sendParticles(ParticleTypes.SNOWFLAKE, op.getX(), op.getY() + 0.8, op.getZ(), 18, 0.5, 0.4, 0.5, 0.06);
						hit++;
					}
				}
				arcade.playSound(null, pig.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.2f, 1.4f);
				if (rider != null) rider.sendOverlayMessage(Component.literal(hit > 0 ? "§b§l❄ СТАН! Заморожено врагов: §f" + hit : "§7Стан-граната: рядом никого не было."));
			}
			case 2 -> { // Swap Places with the racer immediately ahead!
				RacerState ahead = findRacerAhead(rs, r, arcade);
				if (ahead != null && ahead.pigId != null && arcade.getEntity(ahead.pigId) instanceof Entity ap) {
					Vec3 myPos = pig.position();
					Vec3 hisPos = ap.position();
					int tmpWp = r.nextWp, tmpCp = r.nextCheckpoint, tmpLap = r.lap, tmpProg = r.totalProgress;
					Vec3 tmpSafe = r.lastSafePos;
					r.nextWp = ahead.nextWp; r.nextCheckpoint = ahead.nextCheckpoint; r.lap = ahead.lap; r.totalProgress = ahead.totalProgress; r.lastSafePos = ahead.lastSafePos;
					ahead.nextWp = tmpWp; ahead.nextCheckpoint = tmpCp; ahead.lap = tmpLap; ahead.totalProgress = tmpProg; ahead.lastSafePos = tmpSafe;
					pig.teleportTo(arcade, hisPos.x, hisPos.y, hisPos.z, Set.of(), ap.getYRot(), 0.0f, false);
					ap.teleportTo(arcade, myPos.x, myPos.y, myPos.z, Set.of(), pig.getYRot(), 0.0f, false);
					arcade.playSound(null, pig.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.3f, 1.2f);
					arcade.sendParticles(ParticleTypes.PORTAL, myPos.x, myPos.y + 0.8, myPos.z, 20, 0.5, 0.5, 0.5, 0.2);
					arcade.sendParticles(ParticleTypes.PORTAL, hisPos.x, hisPos.y + 0.8, hisPos.z, 20, 0.5, 0.5, 0.5, 0.2);
					if (rider != null) rider.sendSystemMessage(Component.literal("§d§l⇄ [ОБМЕН МЕСТАМИ!] §fТы поменялся с §e" + ahead.botName + "§f!"));
				} else {
					r.starTicks = Math.max(r.starTicks, 40);
					if (rider != null) rider.sendOverlayMessage(Component.literal("§aТы уже первый! Бонус: +2с ускорения!"));
				}
			}
			case 3 -> { // Lightning Strike on all rivals ahead!
				int struck = 0;
				for (RacerState other : rs.racers) {
					if (other == r || other.finishTick >= 0 || other.shieldTicks > 0 || other.pigId == null) continue;
					if (other.totalProgress < r.totalProgress) continue;
					Entity op = arcade.getEntity(other.pigId);
					if (op instanceof LivingEntity tp) {
						other.stunTicks = 45;
						tp.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 2, false, false, false));
						LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(arcade, EntitySpawnReason.EVENT);
						if (bolt != null) {
							bolt.setPos(tp.getX(), tp.getY(), tp.getZ());
							bolt.setVisualOnly(true);
							arcade.addFreshEntity(bolt);
						}
						struck++;
					}
				}
				if (rider != null) rider.sendSystemMessage(Component.literal(struck > 0 ? "§6§l⚡ [МОЛНИЯ!] §fПоражено лидеров: §e" + struck : "§eТы впереди всех!"));
			}
			default -> { // Shield + Forward Dash!
				r.shieldTicks = 80;
				Vec3 look = rider != null ? rider.getLookAngle() : pig.getLookAngle();
				Vec3 flat = new Vec3(look.x, 0.0, look.z);
				Vec3 dir = flat.lengthSqr() > 1e-4 ? flat.normalize() : new Vec3(0, 0, 1);
				Vec3 boost = new Vec3(dir.x * 0.98, 0.0, dir.z * 0.98);
				pig.setDeltaMovement(boost);
				if (rider != null) {
					rider.connection.send(new ClientboundSetEntityMotionPacket(pig.getId(), boost));
					rider.sendOverlayMessage(Component.literal("§a§l🛡 ЩИТ-РЫВОК (4с иммунитета к стану и молниям)!"));
				}
				arcade.playSound(null, pig.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 1.3f, 1.4f);
			}
		}
	}

	private static RacerState findRacerAhead(RaceSession rs, RacerState self, ServerLevel arcade) {
		RacerState best = null;
		for (RacerState other : rs.racers) {
			if (other == self || other.finishTick >= 0) continue;
			if (other.totalProgress > self.totalProgress) {
				if (best == null || other.totalProgress < best.totalProgress) best = other;
			}
		}
		if (best != null) return best;
		// Tie on checkpoint -> pick rival with higher progress (closest ahead on same checkpoint)
		int[] cp = RACE_WAYPOINTS[RACE_CP_INDICES[self.nextCheckpoint]];
		Entity sp = self.pigId != null ? arcade.getEntity(self.pigId) : null;
		double myDist = sp == null ? 9999 : sp.position().distanceToSqr(RACE_X + cp[0], BASE_Y + cp[1], cp[2]);
		double bestDist = myDist;
		for (RacerState other : rs.racers) {
			if (other == self || other.finishTick >= 0 || other.totalProgress != self.totalProgress) continue;
			Entity op = other.pigId != null ? arcade.getEntity(other.pigId) : null;
			if (op == null) continue;
			double d = op.position().distanceToSqr(RACE_X + cp[0], BASE_Y + cp[1], cp[2]);
			if (d < bestDist) { bestDist = d; best = other; }
		}
		return best;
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

		// Clean up dead/missing enemies AND guarantee coin rewards if any death bypassed AFTER_DEATH!
		List<UUID> vanished = new ArrayList<>();
		for (UUID eid : ss.activeEnemies) {
			Entity e = arcade.getEntity(eid);
			if (e == null || !e.isAlive()) {
				if (e != null && !ss.rewardedEnemies.contains(eid)) {
					rewardSiegeEnemyKill(ss, e, null, server);
				}
				vanished.add(eid);
			}
		}
		ss.activeEnemies.removeAll(vanished);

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
			ss.enemiesGlowing = false;
			for (UUID uid : ss.players) {
				if (ss.eliminated.contains(uid)) continue;
				ServerPlayer sp = server.getPlayerList().getPlayer(uid);
				if (sp != null) {
					int bonusCoins = 20 + Math.min(ss.wave, 15) * 6; // Rebalanced max 110!
					ss.coins.merge(uid, bonusCoins, Integer::sum);
					sp.sendSystemMessage(Component.literal("§a§l[ВОЛНА " + ss.wave + " ПРОЙДЕНА!] §e+" + bonusCoins
							+ " монет §7| Баланс: §6" + ss.coins.getOrDefault(uid, 0) + " §7• Магазин: §6Торговец (ПКМ)"));
				}
			}
		} else {
			long now = arcade.getGameTime();
			// Tick tactical defense gadgets: barricades, frost traps, heal beacons, tesla coils & hackers!
			tickSiegeDefenseAndHackers(server, arcade, ss, now);

			// Auto-glow ALL remaining enemies after 5 seconds (100 ticks) with ZERO hits exchanged!
			boolean shouldGlow = (now - ss.lastCombatTick) >= 100L;
			if (shouldGlow && !ss.enemiesGlowing) {
				setSiegeEnemiesGlow(arcade, ss, true);
				for (UUID uid : ss.players) {
					if (ss.eliminated.contains(uid)) continue;
					ServerPlayer sp = server.getPlayerList().getPlayer(uid);
					if (sp != null) {
						sp.sendOverlayMessage(Component.literal("§e§l[ПОДСВЕТКА] §f5 сек без боя — враги подсвечены! (§e" + ss.activeEnemies.size() + "§f)"));
					}
				}
			}
			// Every 10 ticks: force aggressive target + pathfinding, prevent sunlight burning & wall escapes!
			if (now % 10L == 0L) {
				for (UUID eid : ss.activeEnemies) {
					if (!(arcade.getEntity(eid) instanceof Mob mob) || !mob.isAlive()) continue;
					if (mob.isOnFire() && mob.getLastHurtByMob() == null) {
						mob.clearFire();
					}
					double mdx = mob.getX() - (SIEGE_X + 0.5);
					double mdz = mob.getZ();
					double mDist = Math.hypot(mdx, mdz);
					if (mob.getY() > BASE_Y + 6.5 || mDist > 43.0) {
						double pull = 36.0 / Math.max(1.0, mDist);
						mob.teleportTo(arcade, SIEGE_X + 0.5 + mdx * pull, BASE_Y + 1.1, mdz * pull, Set.of(), mob.getYRot(), 0.0f, false);
						mob.setDeltaMovement(Vec3.ZERO);
					}
					// Hackers prioritize getting close to un-hacked player turrets!
					boolean isHacker = mob.entityTags().contains(TAG_SIEGE_HACKER)
							|| mob instanceof com.smarthorde.entity.ZombieScientistEntity
							|| mob instanceof MegaScornEntity;
					AutoTurretEntity hackTarget = null;
					if (isHacker) {
						double bestSq = 36.0 * 36.0;
						for (UUID tid : ss.turrets) {
							if (arcade.getEntity(tid) instanceof AutoTurretEntity t && t.isAlive() && !t.isHacked()) {
								double d = mob.distanceToSqr(t);
								if (d < bestSq) { bestSq = d; hackTarget = t; }
							}
						}
					}
					if (hackTarget != null && mob.entityTags().contains(TAG_SIEGE_HACKER)) {
						mob.getNavigation().moveTo(hackTarget, 1.32);
					} else {
						ServerPlayer nearest = findNearestSiegePlayer(server, ss, mob);
						if (nearest != null) {
							mob.setTarget(nearest);
							mob.setAggressive(true);
							double pDistSq = mob.distanceToSqr(nearest);
							if (mob.getNavigation().isDone() || pDistSq > 16.0 || shouldGlow) {
								mob.getNavigation().moveTo(nearest, (shouldGlow || pDistSq > 196.0) ? 1.35 : 1.18);
							}
						}
					}
				}
			}
		}
	}

	private static void tickSiegeDefenseAndHackers(MinecraftServer server, ServerLevel sl, SiegeSession ss, long now) {
		// 1. Expire temporary Energy Barricades
		ss.barricades.removeIf(w -> {
			if (now >= w.expireTick()) {
				for (BlockPos bp : w.blocks()) {
					if (sl.getBlockState(bp).is(Blocks.STAINED_GLASS_PANE.cyan())) {
						sl.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
					}
				}
				return true;
			}
			return false;
		});

		// 2. Frost Traps (trigger when enemies walk near -> freeze 6s!)
		ss.frostTraps.removeIf(tr -> {
			boolean triggered = false;
			for (UUID eid : ss.activeEnemies) {
				if (sl.getEntity(eid) instanceof Mob m && m.isAlive() && m.position().distanceToSqr(tr.pos()) <= 3.0 * 3.0) {
					triggered = true;
					break;
				}
			}
			if (!triggered) return false;
			for (UUID eid : ss.activeEnemies) {
				if (sl.getEntity(eid) instanceof Mob m && m.isAlive() && m.position().distanceToSqr(tr.pos()) <= 6.0 * 6.0) {
					m.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 120, 4));
					m.hurtServer(sl, sl.damageSources().freeze(), 6.0f);
					sl.sendParticles(ParticleTypes.SNOWFLAKE, m.getX(), m.getY() + 1.0, m.getZ(), 10, 0.35, 0.4, 0.35, 0.05);
				}
			}
			sl.playSound(null, BlockPos.containing(tr.pos()), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.3f, 1.3f);
			if (tr.displayId() != null && sl.getEntity(tr.displayId()) instanceof Entity e) e.discard();
			return true;
		});

		// 3. Heal Beacons (+1.5 HP/sec inside r=7)
		ss.healBeacons.removeIf(hb -> {
			if (now >= hb.expireTick()) {
				if (hb.displayId() != null && sl.getEntity(hb.displayId()) instanceof Entity e) e.discard();
				return true;
			}
			if (now % 20L == 0L) {
				sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, hb.pos().x, hb.pos().y + 1.0, hb.pos().z, 6, 1.4, 0.4, 1.4, 0.03);
				for (UUID uid : ss.players) {
					ServerPlayer sp = server.getPlayerList().getPlayer(uid);
					if (sp != null && sp.isAlive() && sp.position().distanceToSqr(hb.pos()) <= 7.0 * 7.0) {
						sp.heal(1.5f);
					}
				}
			}
			return false;
		});

		// 4. Tesla Coils (chain lightning up to 4 nearest enemies every 44t!)
		ss.teslaCoils.removeIf(tc -> {
			if (now >= tc.expireTick()) {
				if (tc.displayId() != null && sl.getEntity(tc.displayId()) instanceof Entity e) e.discard();
				return true;
			}
			if (now % 44L == 0L) {
				List<Mob> targets = new ArrayList<>();
				for (UUID eid : ss.activeEnemies) {
					if (sl.getEntity(eid) instanceof Mob m && m.isAlive() && m.position().distanceToSqr(tc.pos()) <= 16.0 * 16.0) {
						targets.add(m);
					}
				}
				targets.sort(Comparator.comparingDouble(m -> m.position().distanceToSqr(tc.pos())));
				int hits = Math.min(4, targets.size());
				if (hits > 0) {
					Vec3 prev = tc.pos().add(0.0, 1.8, 0.0);
					for (int i = 0; i < hits; i++) {
						Mob m = targets.get(i);
						Vec3 next = m.getBoundingBox().getCenter();
						for (int s = 1; s <= 10; s++) {
							Vec3 pt = prev.lerp(next, s / 10.0);
							sl.sendParticles(ORB_CYAN, pt.x, pt.y, pt.z, 1, 0.04, 0.04, 0.04, 0.0);
						}
						m.hurtServer(sl, sl.damageSources().lightningBolt(), 9.0f);
						m.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 25, 1));
						prev = next;
					}
					sl.playSound(null, BlockPos.containing(tc.pos()), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.8f, 1.8f);
				}
			}
			return false;
		});

		// 5. Allied Golems chase enemies (never touch Shopkeeper or players!)
		if (now % 15L == 0L) {
			ss.allyGolems.removeIf(gid -> { Entity g = sl.getEntity(gid); return g == null || !g.isAlive(); });
			for (UUID gid : ss.allyGolems) {
				if (!(sl.getEntity(gid) instanceof Mob golem)) continue;
				Mob closest = null;
				double bestSq = 36.0 * 36.0;
				for (UUID eid : ss.activeEnemies) {
					if (sl.getEntity(eid) instanceof Mob m && m.isAlive()) {
						double d = golem.distanceToSqr(m);
						if (d < bestSq) { bestSq = d; closest = m; }
					}
				}
				if (closest != null) golem.setTarget(closest);
			}
		}

		// 6. Turret Hacking beams from Hackers / ZombieScientist / MegaScorn!
		if (now % 10L == 0L) {
			countLiveSiegeTurrets(sl, ss);
			for (UUID eid : ss.activeEnemies) {
				if (!(sl.getEntity(eid) instanceof Mob mob) || !mob.isAlive()) continue;
				boolean canHack = mob.entityTags().contains(TAG_SIEGE_HACKER)
						|| mob instanceof com.smarthorde.entity.ZombieScientistEntity
						|| mob instanceof MegaScornEntity;
				if (!canHack) continue;
				for (UUID tid : ss.turrets) {
					if (!(sl.getEntity(tid) instanceof AutoTurretEntity t) || !t.isAlive() || t.isHacked()) continue;
					if (mob.distanceToSqr(t) <= 6.5 * 6.5) {
						Vec3 a = mob.getEyePosition();
						Vec3 b = t.position().add(0.0, 1.35, 0.0);
						for (int s = 1; s <= 10; s++) {
							Vec3 pt = a.lerp(b, s / 10.0);
							sl.sendParticles(ORB_CYAN, pt.x, pt.y, pt.z, 1, 0.03, 0.03, 0.03, 0.0);
						}
						t.addHackProgress(sl, 14); // Hacked in ~2.5-3s if ignored!
						break;
					}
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
			case "berserk", "archer", "ninja", "guard", "random" -> s;
			default -> "knight";
		};
	}

	private static String normalizeKit(String raw) {
		String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
		return switch (s) {
			case "axe", "netherite", "iron_pure", "ranged" -> s;
			default -> "classic";
		};
	}

	private static String fighterNameRu(String id) {
		return switch (id) {
			case "berserk" -> "Берсерк";
			case "archer" -> "Лучник-Стрелок";
			case "ninja" -> "Ловкий Боец";
			case "guard" -> "Страж-Танк";
			case "random" -> "Случайный боец";
			default -> "Дуэлянт-Мечник";
		};
	}

	private static String kitNameRu(String id) {
		return switch (id) {
			case "axe" -> "Топор и Щит";
			case "netherite" -> "Незерит Pro";
			case "iron_pure" -> "Чистый Железный";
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

package com.smarthorde;

import com.smarthorde.ai.HuntLivestockGoal;
import com.smarthorde.ai.InvestigateNoiseGoal;
import com.smarthorde.ai.MountZombieAnimalGoal;
import com.smarthorde.config.ModConfig;
import com.smarthorde.entity.CarrierSkeletonEntity;
import com.smarthorde.entity.JohnCenaCreeperEntity;
import com.smarthorde.entity.MinerZombieEntity;
import com.smarthorde.entity.MiniSkeletonEntity;
import com.smarthorde.entity.LimbMechEntity;
import com.smarthorde.entity.livestock.ZombieLivestockEntity;
import com.smarthorde.entity.meme.BuffVillagerEntity;
import com.smarthorde.entity.meme.GigachadZombieEntity;
import com.smarthorde.entity.meme.SpartanVillagerEntity;
import com.smarthorde.entity.meme.VillageGuardEntity;
import com.smarthorde.item.BuilderStaffItem;
import com.smarthorde.network.BlizzardSyncPayload;
import com.smarthorde.network.DroneSlotPayload;
import com.smarthorde.network.PlayerPowersSyncPayload;
import com.smarthorde.network.SymbioteHostSyncPayload;
import com.smarthorde.network.DroneSyncPayload;
import com.smarthorde.network.MechDrillPayload;
import com.smarthorde.network.MechJumpPayload;
import com.smarthorde.network.OpenModeMenuPayload;
import com.smarthorde.network.SelectModePayload;
import com.smarthorde.network.StaffActionPayload;
import com.smarthorde.system.GameModeManager;
import com.smarthorde.registry.ModBlocks;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import com.smarthorde.registry.ModSounds;
import com.smarthorde.system.AllyHelper;
import com.smarthorde.system.CombatStateTracker;
import com.smarthorde.system.LimbBlockRitual;
import com.smarthorde.system.NoiseManager;
import com.smarthorde.system.ShowcaseBuilder;
import com.smarthorde.system.SiegeManager;
import com.smarthorde.system.WorldEventsDirector;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biomes;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SmartHordeMod implements ModInitializer {
	public static final String MOD_ID = "smarthorde";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	private static final String TAG_PROCESSED = "smarthorde_processed";

	@Override
	public void onInitialize() {
		ModConfig.load();
		ModSounds.init();
		ModBlocks.init();
		ModItems.init();
		ModEntities.init();

		registerStaffNetworking();
		registerFriendlyFireBlock();
		registerInfectionHandler();
		registerDragonAwakening();
		registerNoiseEvents();
		registerMobEnhancementsAndVariants();
		ShowcaseBuilder.init();
		GameModeManager.init();
		com.smarthorde.arcade.ArcadeManager.init();
		com.smarthorde.arcade.ArcadeExpansionManager.init();

		// Rare natural spawn of the colossal Kraken in deep oceans
		BiomeModifications.addSpawn(
				BiomeSelectors.includeByKey(Biomes.DEEP_OCEAN, Biomes.DEEP_COLD_OCEAN, Biomes.DEEP_LUKEWARM_OCEAN),
				MobCategory.WATER_CREATURE,
				ModEntities.KRAKEN,
				1, 1, 1
		);
		// Natural spawn of the Magma Worm across Nether biomes
		BiomeModifications.addSpawn(
				BiomeSelectors.includeByKey(Biomes.NETHER_WASTES, Biomes.BASALT_DELTAS, Biomes.CRIMSON_FOREST, Biomes.SOUL_SAND_VALLEY),
				MobCategory.MONSTER,
				ModEntities.MAGMA_WORM,
				4, 1, 1
		);
		// Rare nocturnal / cave stalker spawn of the 2-block-tall Creepy Trapper!
		BiomeModifications.addSpawn(
				BiomeSelectors.foundInOverworld(),
				MobCategory.MONSTER,
				ModEntities.CREEPY_TRAPPER,
				2, 1, 1
		);

		// Natural spawns for Winter Horde in snowy biomes!
		BiomeModifications.addSpawn(
				BiomeSelectors.includeByKey(Biomes.SNOWY_PLAINS, Biomes.SNOWY_TAIGA, Biomes.FROZEN_PEAKS, Biomes.ICE_SPIKES, Biomes.GROVE),
				MobCategory.MONSTER,
				ModEntities.FROST_ZOMBIE,
				18, 1, 2
		);
		BiomeModifications.addSpawn(
				BiomeSelectors.includeByKey(Biomes.SNOWY_PLAINS, Biomes.SNOWY_TAIGA, Biomes.FROZEN_PEAKS, Biomes.ICE_SPIKES, Biomes.GROVE),
				MobCategory.MONSTER,
				ModEntities.FROST_SPIDER,
				14, 1, 2
		);
		BiomeModifications.addSpawn(
				BiomeSelectors.includeByKey(Biomes.SNOWY_PLAINS, Biomes.SNOWY_TAIGA, Biomes.FROZEN_PEAKS, Biomes.ICE_SPIKES, Biomes.GROVE),
				MobCategory.MONSTER,
				ModEntities.FROST_ARCHER,
				12, 1, 2
		);

		ServerTickEvents.END_LEVEL_TICK.register(SiegeManager::tick);
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			com.smarthorde.system.AbyssalTentacleManager.clear();
			WorldEventsDirector.clear();
			com.smarthorde.system.MinerHelmetManager.clear();
			com.smarthorde.system.ChainZiplineManager.clear();
			com.smarthorde.system.NetherMafiaManager.clear();
			com.smarthorde.system.StarkArmorManager.clear();
			com.smarthorde.system.DroneSlotManager.clear();
			com.smarthorde.system.OrbitalStrikeManager.clear();
			com.smarthorde.system.BlackHoleManager.clear();
			com.smarthorde.system.DisasterManager.clear();
			com.smarthorde.system.VillageWarManager.clear();
			com.smarthorde.system.SymbiotePlayerManager.clear();
			com.smarthorde.system.SymbioteHostManager.clear();
			com.smarthorde.system.SymbioteLabsBuilder.clear();
			com.smarthorde.system.EnderDragonPossessionManager.clear();
			com.smarthorde.entity.WebLineEntity.clearAll();
			com.smarthorde.entity.SymbioteEntity.GLOBAL_INFECTION_KILLS = 0;
			com.smarthorde.item.ShadowBladeItem.clear();
			com.smarthorde.system.VillageFortressManager.clear();
			com.smarthorde.arcade.ArcadeManager.clear();
			com.smarthorde.arcade.ArcadeExpansionManager.clear();
			GameModeManager.clear();
			LimbMechEntity.clearThrownVictims();
		});

		LOGGER.info("Smart Horde initialized for Minecraft 26.3!");
	}

	private void registerStaffNetworking() {
		PayloadTypeRegistry.serverboundPlay().register(StaffActionPayload.TYPE, StaffActionPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(MechDrillPayload.TYPE, MechDrillPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(MechJumpPayload.TYPE, MechJumpPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(DroneSlotPayload.TYPE, DroneSlotPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SelectModePayload.TYPE, SelectModePayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(com.smarthorde.network.SaveConfigPayload.TYPE, com.smarthorde.network.SaveConfigPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(DroneSyncPayload.TYPE, DroneSyncPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(BlizzardSyncPayload.TYPE, BlizzardSyncPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(PlayerPowersSyncPayload.TYPE, PlayerPowersSyncPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SymbioteHostSyncPayload.TYPE, SymbioteHostSyncPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(OpenModeMenuPayload.TYPE, OpenModeMenuPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(com.smarthorde.network.OpenConfigPayload.TYPE, com.smarthorde.network.OpenConfigPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(com.smarthorde.network.SaveConfigPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> {
				if (!net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack())) {
					player.sendSystemMessage(Component.literal("§c[Smart Horde] Настройки доступны только операторам (OP)!"));
					return;
				}
				payload.applyTo(ModConfig.INSTANCE);
				ModConfig.save();
				player.sendSystemMessage(Component.literal("§a[Smart Horde] Настройки сохранены и применены!"));
			});
		});
		ServerPlayNetworking.registerGlobalReceiver(DroneSlotPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> {
				if (!(player.level() instanceof ServerLevel sl)) return;
				if (payload.action() == 1) {
					com.smarthorde.system.DroneSlotManager.handleSlotClick(sl, player);
				} else {
					com.smarthorde.system.DroneSlotManager.syncTo(sl, player);
				}
			});
		});
		ServerPlayNetworking.registerGlobalReceiver(MechDrillPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> {
				if (!(player.level() instanceof ServerLevel sl)) {
					return;
				}
				int code = payload.dummy();
				if (code == 5) {
					com.smarthorde.system.StarkArmorManager.fireMissiles(sl, player);
				} else if (code == 14) {
					com.smarthorde.system.SymbiotePlayerManager.triggerSymbioteAbility(sl, player, false);
				} else if (code == 18) {
					com.smarthorde.system.SymbiotePlayerManager.triggerSymbioteAbility(sl, player, true);
				} else if (code == 15) {
					com.smarthorde.system.SymbiotePlayerManager.triggerWebShoot(sl, player, true);
				} else if (code == 16) {
					com.smarthorde.system.SymbiotePlayerManager.toggleSuit(sl, player);
				} else if (code == 17) {
					com.smarthorde.system.SymbiotePlayerManager.ejectSymbiote(sl, player);
				} else if (code == 6) {
					com.smarthorde.system.StarkArmorManager.launchNuke(sl, player);
				} else if (code == 7 && player.getVehicle() instanceof com.smarthorde.entity.LavaCruiserEntity cruiser) {
					cruiser.fireDeckCannon(sl, player);
				} else if (code == 12 && player.getVehicle() instanceof com.smarthorde.entity.CyborgWolfEntity wolf) {
					wolf.triggerJump(sl, player);
				} else if (player.getVehicle() instanceof com.smarthorde.entity.CustomVehicleEntity cv) {
					if (code == 8) cv.toggleDrill(sl, player);
					else if (code == 13) cv.triggerNitroBoost(sl, player);
				} else if (player.getVehicle() instanceof com.smarthorde.entity.MobileBaseEntity rv) {
					if (code == 8) rv.toggleDrill(sl, player);
					else if (code == 9) rv.openWorkbench(player);
					else if (code == 10) rv.openEnderChest(player);
					else if (code == 11) rv.useBuiltInBed(sl, player);
				} else if (player.getVehicle() instanceof LimbMechEntity mech) {
					if (mech.isGunner(player)) {
						if (code == 2 || code == 3) {
							mech.triggerGunnerShot(sl, player);
						}
					} else if (code == 1) {
						mech.triggerDrill(sl);
					} else if (code == 2) {
						mech.triggerCannon(sl, player);
					} else if (code == 3) {
						mech.triggerCrush(sl, player);
					} else if (code == 4) {
						mech.triggerGiantSword(sl, player);
					}
				}
			});
		});
		ServerPlayNetworking.registerGlobalReceiver(MechJumpPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> {
				if (player.getVehicle() instanceof LimbMechEntity mech && !mech.isGunner(player) && player.level() instanceof ServerLevel sl) {
					mech.triggerJump(sl, player, payload.chargePercent());
				}
			});
		});
		ServerPlayNetworking.registerGlobalReceiver(StaffActionPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> {
				boolean holdingStaff = player.getMainHandItem().is(ModItems.BUILDER_STAFF)
						|| player.getOffhandItem().is(ModItems.BUILDER_STAFF);
				if (!holdingStaff) {
					return;
				}
				if (payload.action() == StaffActionPayload.ACTION_ENDER_CHEST) {
					BuilderStaffItem.openPortableEnderChest(player);
				} else if (payload.action() == StaffActionPayload.ACTION_WORKBENCH) {
					BuilderStaffItem.openPortableWorkbench(player);
				}
			});
		});
	}

	private void registerDragonAwakening() {
		net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, world, hand) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (stack.is(ModItems.FEAST_SERUM) && world instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
				if (com.smarthorde.system.SymbiotePlayerManager.tryUseFeastSerum(sl, sp, stack)) {
					return InteractionResult.SUCCESS;
				}
			}
			return InteractionResult.PASS;
		});

		ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
			if (entity instanceof EnderDragon && entity.level() instanceof ServerLevel serverLevel
					&& GameModeManager.isFullMode(serverLevel)) {
				if (!ModConfig.INSTANCE.ancientBuilderUnlocked) {
					ModConfig.INSTANCE.ancientBuilderUnlocked = true;
					ModConfig.save();
				}
				for (ServerPlayer player : serverLevel.getServer().getPlayerList().getPlayers()) {
					player.level().playSound(null, player.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.5f, 0.7f);
				}
			}
		});
	}

	private void registerFriendlyFireBlock() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			// Protected lobbies (Hub and Arcade) are invulnerable, EXCEPT active Duel/Siege combat!
			if (GameModeManager.isProtectedLobby(entity.level())) {
				return GameModeManager.isArcade(entity.level())
						&& com.smarthorde.arcade.ArcadeExpansionManager.isCombatAllowed(entity);
			}
			// Un-skippable Ender Dragon Symbiote possession at <= 35% HP!
			if (entity instanceof EnderDragon dragon && entity.level() instanceof ServerLevel slDragon
					&& GameModeManager.isFullMode(slDragon)
					&& com.smarthorde.system.EnderDragonPossessionManager.interceptDragonDamage(slDragon, dragon, amount)) {
				return false;
			}
			// Symbiote 11-Variant Immunities: Arrows (Red/Toxin/Riot/Hybrid) & Full Fire (White/Scorn)
			if (entity instanceof ServerPlayer symP && symP.level() instanceof ServerLevel slSym) {
				if (source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)
						&& com.smarthorde.system.SymbiotePlayerManager.isArrowImmune(slSym, symP)) {
					slSym.sendParticles(ParticleTypes.CRIT, symP.getX(), symP.getY() + 1.0, symP.getZ(), 4, 0.25, 0.3, 0.25, 0.05);
					return false;
				}
				if (source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE)
						&& com.smarthorde.system.SymbiotePlayerManager.isFireImmune(slSym, symP)) {
					symP.clearFire();
					return false;
				}
			}
			// Symbiote-possessed host mob arrow/chem/fire immunities
			if (entity.level() instanceof ServerLevel slHost && com.smarthorde.system.SymbioteHostManager.getHostVariant(entity) >= 0) {
				if (source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)
						&& com.smarthorde.system.SymbioteHostManager.isArrowImmune(entity)) {
					return false;
				}
				if (source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE)
						&& com.smarthorde.system.SymbioteHostManager.getFireMultiplier(entity) <= 0.0f) {
					entity.clearFire();
					return false;
				}
			}
			// Symbiote 3D Armor Cocoon: blocks arrows/fire completely and cuts all other incoming damage by 75%!
			if (entity.level() instanceof ServerLevel sl && !entity.entityTags().contains("smarthorde_cocoon_pass")
					&& com.smarthorde.entity.SymbioteLimbEntity.isCocoonProtected(entity.getUUID())) {
				entity.clearFire();
				if (source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE) || source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE)) {
					sl.playSound(null, entity.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 1.0f, 0.7f);
					sl.sendParticles(ParticleTypes.CRIT, entity.getX(), entity.getY() + 1.1, entity.getZ(), 6, 0.4, 0.5, 0.4, 0.08);
					return false;
				}
				if (amount > 0.5f) {
					entity.addTag("smarthorde_cocoon_pass");
					try {
						entity.hurtServer(sl, source, amount * 0.25f);
					} finally {
						entity.removeTag("smarthorde_cocoon_pass");
					}
					sl.playSound(null, entity.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 0.9f, 0.55f);
					return false;
				}
			}
			// Seismic Shield Perfect Parry (within ~0.4s of raising shield!)
			if (entity instanceof Player player && player.level() instanceof ServerLevel serverLevel
					&& player.isUsingItem() && player.getUseItem().is(ModItems.SEISMIC_SHIELD)) {
				if (CombatStateTracker.isPerfectParry(player.getUUID(), serverLevel.getGameTime())) {
					serverLevel.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 1.5f, 1.5f);
					serverLevel.playSound(null, player.blockPosition(), SoundEvents.MACE_SMASH_AIR, SoundSource.PLAYERS, 1.3f, 1.2f);
					serverLevel.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, player.getX(), player.getY() + 1.0, player.getZ(), 2, 0.3, 0.2, 0.3, 0.0);
					if (source.getEntity() instanceof LivingEntity attacker) {
						attacker.hurtServer(serverLevel, serverLevel.damageSources().playerAttack(player), Math.max(4.0f, amount * 2.0f));
						attacker.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 2));
						attacker.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 50, 1));
					}
					for (LivingEntity near : serverLevel.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(4.5), e -> e != player && e.isAlive())) {
						Vec3 push = near.position().subtract(player.position()).normalize();
						near.push(push.x * 1.1, 0.35, push.z * 1.1);
					}
					return false;
				}
				// Holding longer still absorbs most damage like a sturdy shield!
				return amount > 6.0f;
			}

			long now = entity.level().getGameTime();
			Entity attacker = source.getEntity();
			boolean attackerCharmed = attacker != null && CombatStateTracker.getCharmOwner(attacker.getUUID(), now) != null;
			boolean targetCharmed = CombatStateTracker.getCharmOwner(entity.getUUID(), now) != null;

			if (!attackerCharmed && !targetCharmed) {
				if (attacker != null && AllyHelper.isHostileAlly(attacker, entity)) {
					return false;
				}
				Entity direct = source.getDirectEntity();
				if (direct != null && AllyHelper.isHostileAlly(direct, entity)) {
					return false;
				}
			}
			// Charmed mobs never damage their player owner!
			if (attacker != null && entity instanceof Player p && p.getUUID().equals(CombatStateTracker.getCharmOwner(attacker.getUUID(), now))) {
				return false;
			}
			return true;
		});
	}

	private void registerInfectionHandler() {
		// 1% Second Life: defeated regular Zombie awakens into a giant Super Saiyan Gigachad!
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, damageSource, damageAmount) -> {
			if (!GameModeManager.isFullMode(entity.level())) {
				return true;
			}
			if (entity instanceof EnderDragon dragon && entity.level() instanceof ServerLevel slDragon
					&& com.smarthorde.system.EnderDragonPossessionManager.interceptDragonDeath(slDragon, dragon)) {
				return false;
			}
			if (entity.level() instanceof ServerLevel serverLevel
					&& entity.getType() == EntityTypes.ZOMBIE
					&& entity instanceof Zombie deadZombie
					&& !deadZombie.isNoAi()
					&& !deadZombie.entityTags().contains("smarthorde_awakened")
					&& serverLevel.getRandom().nextDouble() < ModConfig.INSTANCE.zombieGigachadSecondLifeChance) {
				deadZombie.addTag("smarthorde_awakened");
				GigachadZombieEntity ascended = ModEntities.GIGACHAD_ZOMBIE.create(serverLevel, EntitySpawnReason.CONVERSION);
				if (ascended != null) {
					ascended.setPos(deadZombie.getX(), deadZombie.getY(), deadZombie.getZ());
					ascended.setYRot(deadZombie.getYRot());
					ascended.setAscended(true);
					if (damageSource.getEntity() instanceof LivingEntity attacker) {
						ascended.setTarget(attacker);
					}
					serverLevel.addFreshEntity(ascended);
					ascended.playAwakeningBlast(serverLevel);
					deadZombie.discard();
					return false;
				}
			}
			// 10% Spartan Villager awakening on ANY regular Villager death (100 HP PvP master with shield, spear & mace)!
			if (entity.level() instanceof ServerLevel serverLevel
					&& entity.getType() == EntityTypes.VILLAGER
					&& !entity.entityTags().contains("smarthorde_buffed")
					&& !entity.entityTags().contains("smarthorde_villager_minion")
					&& serverLevel.getRandom().nextDouble() < ModConfig.INSTANCE.spartanVillagerChance) {
				entity.addTag("smarthorde_buffed");
				SpartanVillagerEntity spartan = ModEntities.SPARTAN_VILLAGER.create(serverLevel, EntitySpawnReason.CONVERSION);
				if (spartan != null) {
					spartan.setPos(entity.getX(), entity.getY(), entity.getZ());
					spartan.setYRot(entity.getYRot());
					spartan.finalizeSpawn(serverLevel, serverLevel.getCurrentDifficultyAt(entity.blockPosition()), EntitySpawnReason.CONVERSION, null);
					LivingEntity killer = damageSource.getEntity() instanceof LivingEntity le ? le : null;
					if (killer instanceof Player && !(killer.isSpectator())) {
						spartan.setAppeased(false);
						spartan.setTarget(killer);
					} else {
						spartan.setAppeased(true);
						if (killer instanceof Enemy && killer.isAlive()) {
							spartan.setTarget(killer);
						}
					}
					serverLevel.addFreshEntity(spartan);
					serverLevel.playSound(null, entity.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.HOSTILE, 1.8f, 0.85f);
					serverLevel.playSound(null, entity.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.HOSTILE, 1.8f, 1.0f);
					serverLevel.sendParticles(ParticleTypes.CRIT, entity.getX(), entity.getY() + 1.2, entity.getZ(), 24, 0.6, 0.9, 0.6, 0.18);
					entity.discard();
					return false;
				}
			}
			// 50% Revenge of the Buff Villager when a player kills a regular Villager,
			// 70% Guardian Awakening when a hostile mob (skeleton, zombie, creeper, raider, etc.) kills one!
			if (entity.level() instanceof ServerLevel serverLevel
					&& entity.getType() == EntityTypes.VILLAGER
					&& !entity.entityTags().contains("smarthorde_buffed")
					&& !entity.entityTags().contains("smarthorde_villager_minion")
					&& damageSource.getEntity() instanceof LivingEntity killer
					&& !(killer instanceof BuffVillagerEntity)) {
				boolean killedByPlayer = killer instanceof Player;
				boolean killedByHostile = !killedByPlayer && killer instanceof Enemy;
				double chance = killedByPlayer
						? ModConfig.INSTANCE.villagerBuffChance
						: (killedByHostile ? ModConfig.INSTANCE.villagerBuffByMobChance : 0.0);
				if (chance > 0.0 && serverLevel.getRandom().nextDouble() < chance) {
					entity.addTag("smarthorde_buffed");
					BuffVillagerEntity buff = ModEntities.BUFF_VILLAGER.create(serverLevel, EntitySpawnReason.CONVERSION);
					if (buff != null) {
						buff.setPos(entity.getX(), entity.getY(), entity.getZ());
						buff.setYRot(entity.getYRot());
						if (killedByHostile) {
							// Awakened against monsters: defends the village and beats up nearby enemies!
							buff.setAppeased(true);
						} else {
							buff.setAppeased(false);
						}
						if (killer.isAlive()) {
							buff.setTarget(killer);
						}
						serverLevel.addFreshEntity(buff);
						serverLevel.playSound(null, entity.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.HOSTILE, 1.8f, 0.55f);
						serverLevel.playSound(null, entity.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.HOSTILE, 1.4f, 0.5f);
						serverLevel.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, entity.getX(), entity.getY() + 1.0, entity.getZ(), 2, 0.7, 0.4, 0.7, 0.0);
						serverLevel.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, entity.getX(), entity.getY() + 1.2, entity.getZ(), 35, 0.9, 1.4, 0.9, 0.25);
						entity.discard();
						return false;
					}
				}
			}
			return true;
		});

		// Hurting a regular Villager or Iron Golem near a calm Buff Villager re-provokes him!
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, damageSource, baseDamageTaken, damageTaken, blocked) -> {
			if (damageTaken <= 0.0f || !(entity.level() instanceof ServerLevel serverLevel)) {
				return;
			}
			// Shadow Blade: consume 10s stealth buff & play 2x shadow strike FX after the doubled hit lands!
			if (damageSource.getEntity() instanceof Player shadowAttacker) {
				com.smarthorde.item.ShadowBladeItem.finishShadowStrike(serverLevel, entity, shadowAttacker, damageTaken);
			}
			// Only trigger the 25-warrior village alarm when a player attacks a REAL Villager or Iron Golem!
			// (Never re-trigger alarms when fighting guards far away from any village!)
			if (GameModeManager.isFullMode(serverLevel)
					&& (entity.getType() == EntityTypes.VILLAGER || entity.getType() == EntityTypes.IRON_GOLEM)
					&& damageSource.getEntity() instanceof Player attacker
					&& !attacker.isCreative() && !attacker.isSpectator()) {
				com.smarthorde.system.VillageFortressManager.triggerAlarm(serverLevel, attacker, entity.blockPosition());
			}
			// Magma Armor (3+ pcs) ignites melee attackers for 4 seconds!
			if (entity instanceof Player wearer && damageSource.getEntity() instanceof LivingEntity attacker && attacker != wearer) {
				int mp = 0;
				if (wearer.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(ModItems.MAGMA_HELMET)) mp++;
				if (wearer.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(ModItems.MAGMA_CHESTPLATE)) mp++;
				if (wearer.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS).is(ModItems.MAGMA_LEGGINGS)) mp++;
				if (wearer.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET).is(ModItems.MAGMA_BOOTS)) mp++;
				if (mp >= 3) {
					attacker.igniteForSeconds(4.0f);
				}
			}
		});

		net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, world, hand) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (stack.is(ModItems.FEAST_SERUM) && world instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
				if (com.smarthorde.system.SymbiotePlayerManager.tryUseFeastSerum(sl, sp, stack)) {
					return InteractionResult.SUCCESS;
				}
			}
			return InteractionResult.PASS;
		});

		ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
			if (!(entity.level() instanceof ServerLevel serverLevel)) {
				return;
			}
			// BUTCHER KNIFE harvests 1-3 stackable Mob Limbs from killed monsters in BOTH playable modes!
			if (!GameModeManager.isProtectedLobby(serverLevel)
					&& damageSource.getEntity() instanceof Player killer
					&& killer.getMainHandItem().is(ModItems.BUTCHER_KNIFE)
					&& (entity instanceof Zombie || entity instanceof Skeleton || entity instanceof Creeper || entity instanceof Mob)
					&& !(entity instanceof Player)) {
				int dropCount = 1 + serverLevel.getRandom().nextInt(3);
				entity.spawnAtLocation(serverLevel, new ItemStack(ModItems.MOB_LIMB, dropCount));
			}
			if (!GameModeManager.isFullMode(serverLevel)) {
				return;
			}
			// After a hunted player dies, the Buff Villager & Spartan Villager stop hunting them until provoked again!
			if (entity instanceof ServerPlayer deadPlayer) {
				for (BuffVillagerEntity buff : serverLevel.getEntities(ModEntities.BUFF_VILLAGER, Entity::isAlive)) {
					buff.calmDownAfterPlayerDeath(serverLevel, deadPlayer.getUUID());
				}
				for (SpartanVillagerEntity spartan : serverLevel.getEntities(ModEntities.SPARTAN_VILLAGER, Entity::isAlive)) {
					spartan.calmDownAfterPlayerDeath(serverLevel, deadPlayer.getUUID());
				}
				for (VillageGuardEntity vg : serverLevel.getEntities(ModEntities.VILLAGE_GUARD, Entity::isAlive)) {
					vg.calmDownAfterPlayerDeath(deadPlayer.getUUID());
				}
			}
			// Any Villager killed near a Buff Villager triggers 2x damage & 2x speed rage stack!
			if (entity.getType() == EntityTypes.VILLAGER && damageSource.getEntity() instanceof Player killer) {
				for (BuffVillagerEntity buff : serverLevel.getEntitiesOfClass(BuffVillagerEntity.class, entity.getBoundingBox().inflate(32.0), Entity::isAlive)) {
					buff.addRageStack(serverLevel);
					buff.setTarget(killer);
				}
			}
			// Spider death distress screech: 60% chance nearby mobs rush to the spot!
			if (entity instanceof Spider) {
				serverLevel.playSound(null, entity.blockPosition(), SoundEvents.SPIDER_DEATH, SoundSource.HOSTILE, 2.4f, 0.55f);
				serverLevel.playSound(null, entity.blockPosition(), SoundEvents.SPIDER_AMBIENT, SoundSource.HOSTILE, 2.0f, 1.5f);
				serverLevel.sendParticles(ParticleTypes.SCULK_SOUL, entity.getX(), entity.getY() + 0.5, entity.getZ(), 10, 0.5, 0.3, 0.5, 0.04);
				if (serverLevel.getRandom().nextDouble() < ModConfig.INSTANCE.spiderDeathCallChance) {
					NoiseManager.emit(serverLevel, entity.blockPosition(), 42.0);
					Player spiderKiller = damageSource.getEntity() instanceof Player pk && !pk.isCreative() && !pk.isSpectator() ? pk : null;
					for (Monster nearby : serverLevel.getEntitiesOfClass(Monster.class, entity.getBoundingBox().inflate(36.0),
							m -> m.isAlive() && m != entity && !AllyHelper.isVillageDefender(m))) {
						nearby.getNavigation().moveTo(entity.getX(), entity.getY(), entity.getZ(), 1.22);
						if (spiderKiller != null && nearby.getTarget() == null) {
							nearby.setTarget(spiderKiller);
						}
					}
				}
			}
			// Iron Golem killed by player -> 30% chance Obsidian Mega-Golem avenger rises 15s later!
			if (entity.getType() == EntityTypes.IRON_GOLEM && damageSource.getEntity() instanceof ServerPlayer sp
					&& serverLevel.getRandom().nextDouble() < ModConfig.INSTANCE.obsidianGolemChance) {
				WorldEventsDirector.scheduleObsidianGolem(serverLevel, sp, entity.blockPosition());
			}
			// BUTCHER KNIFE harvests 1-3 stackable Mob Limbs from killed monsters!
			// (handled above for both FUN and FULL modes)
			if (!(damageSource.getEntity() instanceof Zombie killer)) {
				return;
			}
			if (!AllyHelper.isInfectableFarmAnimal(entity)) {
				return;
			}

			// Zombie heals a little from eating the animal
			killer.heal(4.0f);
			serverLevel.sendParticles(
					ParticleTypes.SNEEZE,
					entity.getX(), entity.getY() + 0.6, entity.getZ(),
					12, 0.35, 0.35, 0.35, 0.04
			);

			if (serverLevel.getRandom().nextDouble() > ModConfig.INSTANCE.livestockInfectionChance) {
				return;
			}

			EntityType<? extends ZombieLivestockEntity> zombieType = mapToZombieAnimal(entity);
			if (zombieType == null) {
				return;
			}
			ZombieLivestockEntity infected = zombieType.create(serverLevel, EntitySpawnReason.CONVERSION);
			if (infected == null) {
				return;
			}
			infected.setPos(entity.getX(), entity.getY(), entity.getZ());
			infected.setYRot(entity.getYRot());
			infected.finalizeSpawn(serverLevel, serverLevel.getCurrentDifficultyAt(entity.blockPosition()), EntitySpawnReason.CONVERSION, null);
			serverLevel.addFreshEntity(infected);

			// Automatically hop onto the newly converted mount if compatible!
			boolean isChicken = entity instanceof Chicken;
			if (!killer.isPassenger() && ((isChicken && killer.isBaby()) || (!isChicken && !killer.isBaby()))) {
				killer.startRiding(infected, true, false);
			}
		});
	}

	private EntityType<? extends ZombieLivestockEntity> mapToZombieAnimal(LivingEntity animal) {
		if (animal instanceof Cow) return ModEntities.ZOMBIE_COW;
		if (animal instanceof Sheep) return ModEntities.ZOMBIE_SHEEP;
		if (animal instanceof Pig) return ModEntities.ZOMBIE_PIG;
		if (animal instanceof Chicken) return ModEntities.ZOMBIE_CHICKEN;
		if (animal instanceof Horse) return ModEntities.ZOMBIE_HORSE;
		return null;
	}

	private void registerNoiseEvents() {
		PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
			if (world instanceof ServerLevel serverLevel && GameModeManager.isFullMode(serverLevel) && !player.isCreative() && !player.isSpectator()) {
				NoiseManager.emit(serverLevel, pos, ModConfig.INSTANCE.noiseBlockRadius);
			}
		});

		UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
			if (world instanceof ServerLevel serverLevel) {
				if (GameModeManager.isHub(serverLevel)) {
					return InteractionResult.PASS;
				}
				boolean isFull = GameModeManager.isFullMode(serverLevel);
				if (isFull && !player.isCreative() && !player.isSpectator()
						&& !player.isCrouching() && !player.isSteppingCarefully()) {
					NoiseManager.emit(serverLevel, hitResult.getBlockPos(), ModConfig.INSTANCE.noiseInteractRadius);
				}
				// Ringing a Bell purges non-White Symbiotes nearby!
				if (isFull && world.getBlockState(hitResult.getBlockPos()).is(net.minecraft.world.level.block.Blocks.BELL)) {
					com.smarthorde.system.SymbiotePlayerManager.onBellRungNear(serverLevel, hitResult.getBlockPos());
				}
				// Right-clicking Lodestone Altar of Knull with ABYSS_SEAL summons God Knull!
				if (isFull && world.getBlockState(hitResult.getBlockPos()).is(net.minecraft.world.level.block.Blocks.LODESTONE)
						&& player.getItemInHand(hand).is(ModItems.ABYSS_SEAL)) {
					if (!player.isCreative()) player.getItemInHand(hand).shrink(1);
					var knull = ModEntities.KNULL.create(serverLevel, EntitySpawnReason.EVENT);
					if (knull != null) {
						var bp = hitResult.getBlockPos();
						knull.setPos(bp.getX() + 0.5, bp.getY() + 1.5, bp.getZ() + 0.5);
						serverLevel.addFreshEntity(knull);
					}
					serverLevel.playSound(null, hitResult.getBlockPos(), ModSounds.KNULL_AWAKENING, SoundSource.HOSTILE, 3.2f, 1.0f);
					serverLevel.playSound(null, hitResult.getBlockPos(), ModSounds.WAR_HORN, SoundSource.HOSTILE, 2.2f, 0.55f);
					serverLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, hitResult.getBlockPos().getX() + 0.5, hitResult.getBlockPos().getY() + 2.0, hitResult.getBlockPos().getZ() + 0.5, 2, 0.5, 0.5, 0.5, 0.0);
					for (ServerPlayer spAll : serverLevel.getServer().getPlayerList().getPlayers()) {
						spAll.sendSystemMessage(Component.literal("§4§l[ПРОБУЖДЕНИЕ БЕЗДНЫ] §cНАЛЛ, Бог Симбиотов, спустился в мир!"));
					}
					return InteractionResult.SUCCESS;
				}
				// Allow right-clicking an already-built 6-block Limb Mech cross to assemble it too!
				if (world.getBlockState(hitResult.getBlockPos()).is(ModBlocks.LIMB_BLOCK)) {
					if (LimbBlockRitual.tryAssembleAt(serverLevel, hitResult.getBlockPos())) {
						return InteractionResult.SUCCESS;
					}
				}
				// Bed Nightmare check when using a bed at night inside an unlocked/open house!
				if (isFull && world.getBlockState(hitResult.getBlockPos()).is(BlockTags.BEDS) && player instanceof ServerPlayer sp) {
					long tod = serverLevel.getOverworldClockTime() % 24000L;
					if (tod >= 12500L && tod <= 23500L) {
						serverLevel.getServer().execute(() -> WorldEventsDirector.handleBedNightmare(serverLevel, sp, hitResult.getBlockPos()));
					}
				}
			}
			return InteractionResult.PASS;
		});

		net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, world, hand) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (stack.is(ModItems.FEAST_SERUM) && world instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
				if (com.smarthorde.system.SymbiotePlayerManager.tryUseFeastSerum(sl, sp, stack)) {
					return InteractionResult.SUCCESS;
				}
			}
			return InteractionResult.PASS;
		});

		ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
			if (entity.level() instanceof ServerLevel serverLevel && GameModeManager.isFullMode(serverLevel)) {
				com.smarthorde.system.SymbioteHostManager.onDeath(serverLevel, entity);
			}
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamageTaken, damageTaken, blocked) -> {
			if (entity.level() instanceof ServerLevel serverLevel && GameModeManager.isFullMode(serverLevel)) {
				if (com.smarthorde.system.SymbioteHostManager.getHostVariant(entity) >= 0
						&& (source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE) || source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION))) {
					float fMult = com.smarthorde.system.SymbioteHostManager.getFireMultiplier(entity);
					if (fMult > 1.0f && !entity.entityTags().contains("smarthorde_fire_bonus")) {
						entity.addTag("smarthorde_fire_bonus");
						entity.hurtServer(serverLevel, serverLevel.damageSources().onFire(), Math.max(1.5f, damageTaken * (fMult - 1.0f)));
						entity.removeTag("smarthorde_fire_bonus");
					}
				}
			}
			if (entity.level() instanceof ServerLevel serverLevel && GameModeManager.isFullMode(serverLevel) && source.getEntity() instanceof Player player) {
				if (!player.isCreative() && !player.isSpectator()) {
					NoiseManager.emit(serverLevel, player.blockPosition(), ModConfig.INSTANCE.noiseAttackRadius);
				}
				if (entity instanceof Cow cow && player instanceof ServerPlayer sp) {
					WorldEventsDirector.triggerCowStampede(serverLevel, sp, cow);
				}
			}
		});
	}

	private void registerMobEnhancementsAndVariants() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
			if (!(world instanceof ServerLevel serverLevel)) {
				return;
			}
			// In the arcade dimension: allow ONLY active TNT Run bots and entities owned by the running match!
			if (GameModeManager.isArcade(serverLevel)) {
				if (entity instanceof Mob
						&& !entity.entityTags().contains(com.smarthorde.arcade.mode.TntRunMode.BOT_TAG)) {
					serverLevel.getServer().execute(() -> {
						if (!entity.isRemoved()
								&& !com.smarthorde.arcade.ArcadeExpansionManager.isOwnedMinigameEntity(entity.getUUID())) {
							entity.discard();
						}
					});
				}
				return;
			}
			// In HUB: purge any stray mobs immediately!
			if (GameModeManager.isHub(serverLevel)) {
				if (entity instanceof Mob) {
					serverLevel.getServer().execute(entity::discard);
				}
				return;
			}
			// In FUN ("Обычный / Приколы"): block hardcore biome-mod mobs (Kraken, Magma Worm, Creepy Trapper, Frost Horde)
			// and skip all apocalypse/hardcore mob replacements!
			if (!GameModeManager.isFullMode(serverLevel)) {
				EntityType<?> t = entity.getType();
				if (t == ModEntities.KRAKEN || t == ModEntities.MAGMA_WORM || t == ModEntities.CREEPY_TRAPPER
						|| t == ModEntities.FROST_ZOMBIE || t == ModEntities.FROST_SPIDER || t == ModEntities.FROST_ARCHER) {
					serverLevel.getServer().execute(entity::discard);
				}
				return;
			}
			// One-time natural variant replacement on freshly spawned vanilla mobs
			if (entity.entityTags().contains(TAG_PROCESSED) || entity.tickCount > 2) {
				return;
			}
			if (entity instanceof Creeper creeper && creeper.getType() == EntityTypes.CREEPER) {
				creeper.addTag(TAG_PROCESSED);
				double roll = serverLevel.getRandom().nextDouble();
				if (roll < ModConfig.INSTANCE.johnCenaSpawnChance) {
					swapEntity(serverLevel, creeper, ModEntities.JOHN_CENA_CREEPER);
				} else if (roll < ModConfig.INSTANCE.johnCenaSpawnChance + 0.08) {
					swapEntity(serverLevel, creeper, ModEntities.SUS_CREEPER);
				}
			} else if (entity instanceof Skeleton skeleton && skeleton.getType() == EntityTypes.SKELETON) {
				skeleton.addTag(TAG_PROCESSED);
				double roll = serverLevel.getRandom().nextDouble();
				if (roll < ModConfig.INSTANCE.carrierSkeletonSpawnChance) {
					swapEntity(serverLevel, skeleton, ModEntities.CARRIER_SKELETON);
				} else if (roll < ModConfig.INSTANCE.carrierSkeletonSpawnChance + 0.04) {
					swapEntity(serverLevel, skeleton, ModEntities.BONK_DOGE);
				}
			} else if (entity instanceof Zombie zombie && zombie.getType() == EntityTypes.ZOMBIE) {
				zombie.addTag(TAG_PROCESSED);
				double roll = serverLevel.getRandom().nextDouble();
				if (zombie.blockPosition().getY() < ModConfig.INSTANCE.minerZombieMaxY
						&& !serverLevel.canSeeSky(zombie.blockPosition())
						&& roll < ModConfig.INSTANCE.minerZombieSpawnChance) {
					swapEntity(serverLevel, zombie, ModEntities.MINER_ZOMBIE);
				} else if (roll < ModConfig.INSTANCE.gigachadNaturalChance) {
					swapEntity(serverLevel, zombie, ModEntities.GIGACHAD_ZOMBIE);
				} else if (roll < ModConfig.INSTANCE.gigachadNaturalChance + ModConfig.INSTANCE.bomberZombieSpawnChance) {
					swapEntity(serverLevel, zombie, ModEntities.BOMBER_ZOMBIE);
				}
			} else if (entity instanceof ZombieVillager zv && zv.getType() == EntityTypes.ZOMBIE_VILLAGER) {
				zv.addTag(TAG_PROCESSED);
				if (serverLevel.getRandom().nextDouble() < ModConfig.INSTANCE.halfInfectedVillagerSpawnChance) {
					swapEntity(serverLevel, zv, ModEntities.HALF_INFECTED_VILLAGER);
				}
			} else if (entity instanceof Spider sp && sp.getType() == EntityTypes.SPIDER) {
				sp.addTag(TAG_PROCESSED);
				double roll = serverLevel.getRandom().nextDouble();
				double orgChance = Math.max(0.0, ModConfig.INSTANCE.organicSpiderChance);
				double redChance = Math.max(0.0, ModConfig.INSTANCE.redSpiderChance);
				if (roll < orgChance) { // Ultra-rare Organic Web Spider!
					serverLevel.getServer().execute(() -> {
						if (!sp.isAlive() || sp.isRemoved()) return;
						var os = ModEntities.MUTATED_SPIDER.create(serverLevel, EntitySpawnReason.NATURAL);
						if (os == null) return;
						os.addTag(TAG_PROCESSED);
						os.setOrganic(true);
						os.setPos(sp.getX(), sp.getY(), sp.getZ());
						sp.discard();
						serverLevel.addFreshEntity(os);
					});
				} else if (roll < orgChance + redChance) { // Rare Red Radioactive Spider!
					serverLevel.getServer().execute(() -> {
						if (!sp.isAlive() || sp.isRemoved()) return;
						var rs = ModEntities.MUTATED_SPIDER.create(serverLevel, EntitySpawnReason.NATURAL);
						if (rs == null) return;
						rs.addTag(TAG_PROCESSED);
						rs.setOrganic(false);
						rs.setPos(sp.getX(), sp.getY(), sp.getZ());
						sp.discard();
						serverLevel.addFreshEntity(rs);
					});
				}
			} else if ((entity instanceof Pig || entity instanceof Chicken)
					&& (entity.getType() == EntityTypes.PIG || entity.getType() == EntityTypes.CHICKEN)) {
				entity.addTag(TAG_PROCESSED);
				if (serverLevel.dimension() == Level.OVERWORLD && serverLevel.getRandom().nextDouble() < ModConfig.INSTANCE.mimicSpawnChance) {
					boolean isChicken = entity instanceof Chicken;
					serverLevel.getServer().execute(() -> {
						if (!entity.isAlive() || entity.isRemoved()) return;
						var mimic = ModEntities.MIMIC.create(serverLevel, EntitySpawnReason.NATURAL);
						if (mimic == null) return;
						mimic.addTag(TAG_PROCESSED);
						mimic.setDisguise(isChicken ? com.smarthorde.entity.MimicEntity.DISGUISE_CHICKEN : com.smarthorde.entity.MimicEntity.DISGUISE_PIG);
						mimic.setPos(entity.getX(), entity.getY(), entity.getZ());
						mimic.setYRot(entity.getYRot());
						entity.discard();
						serverLevel.addFreshEntity(mimic);
					});
				}
			}
		});
	}

	private <T extends Mob> void swapEntity(ServerLevel level, Mob original, EntityType<T> replacementType) {
		level.getServer().execute(() -> {
			if (!original.isAlive() || original.isRemoved()) {
				return;
			}
			T replacement = replacementType.create(level, EntitySpawnReason.NATURAL);
			if (replacement == null) {
				return;
			}
			replacement.addTag(TAG_PROCESSED);
			replacement.setPos(original.getX(), original.getY(), original.getZ());
			replacement.setYRot(original.getYRot());
			replacement.finalizeSpawn(level, level.getCurrentDifficultyAt(original.blockPosition()), EntitySpawnReason.NATURAL, null);
			original.discard();
			level.addFreshEntity(replacement);
		});
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}

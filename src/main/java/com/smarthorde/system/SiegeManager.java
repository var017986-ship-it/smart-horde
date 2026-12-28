package com.smarthorde.system;

import com.smarthorde.config.ModConfig;
import com.smarthorde.entity.BlackMerchantEntity;
import com.smarthorde.entity.CarrierSkeletonEntity;
import com.smarthorde.entity.JohnCenaCreeperEntity;
import com.smarthorde.entity.MinerZombieEntity;
import com.smarthorde.entity.livestock.ZombieCowEntity;
import com.smarthorde.entity.livestock.ZombieSmartHorseEntity;
import com.smarthorde.entity.meme.DoppelgangerEntity;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class SiegeManager {
	private static long lastNightSiegeDay = -1L;
	private static final Map<UUID, Long> DYNAMIC_COOLDOWNS = new HashMap<>();

	private SiegeManager() {
	}

	public static void tick(ServerLevel level) {
		if (GameModeManager.isHub(level)) {
			return;
		}
		boolean full = GameModeManager.isFullMode(level);

		// Fun/Base gadgets active in BOTH "Обычный / Приколы" and "С дополнениями"!
		TemporaryBlockManager.tick(level);
		CombatStateTracker.tick(level);
		GrappleManager.tick(level);
		MinerHelmetManager.tick(level);
		ChainZiplineManager.tick(level);
		StarkArmorManager.tick(level);
		DroneSlotManager.tick(level);
		SymbiotePlayerManager.tick(level); // Web-shooter cooldown + safety runs in FUN; symbiotes/spiders gated to FULL!
		com.smarthorde.entity.LimbMechEntity.tickThrownVictims(level);
		AbyssalTentacleManager.tick(level);
		if (level.getGameTime() % 20 == 0) {
			tickObsidianArmorWeight(level);
		}
		if (!full) {
			return;
		}

		// FULL ("С дополнениями") apocalypse, symbiote, disaster, siege & boss systems ONLY:
		NoiseManager.tickCleanup(level);
		NetherMafiaManager.tick(level);
		BlackHoleManager.tick(level);
		DisasterManager.tick(level);
		VillageWarManager.tick(level);
		SymbioteHostManager.tick(level);
		SymbioteLabsBuilder.tickNaturalGeneration(level);
		EnderDragonPossessionManager.tick(level);
		KrakenDungeonBuilder.tickNaturalGeneration(level);
		BuffVillageBuilder.tickNaturalGeneration(level);
		VillageFortressManager.tick(level);
		BackroomsStalkerManager.tick(level);
		WorldEventsDirector.tick(level);
		if (level.getGameTime() % 60 == 0) {
			tickSapperWitches(level);
		}
		if (level.dimension() == Level.OVERWORLD && level.getGameTime() % 600 == 0) {
			tickRareEncounters(level);
		}
		if (level.getGameTime() % 20 == 0) {
			tickSpiderFriends(level);
		}
		if (level.dimension() != Level.OVERWORLD) {
			return;
		}
		long gameTime = level.getGameTime();
		if (gameTime % 60 != 0) {
			return;
		}

		ModConfig cfg = ModConfig.INSTANCE;
		if (cfg.enableNightSieges && cfg.nightSiegeIntervalDays > 0) {
			long clock = level.getOverworldClockTime();
			long day = clock / 24000L;
			long timeOfDay = clock % 24000L;
			// Dusk window (13000..13600) on every Nth night
			if (day > 0 && day % cfg.nightSiegeIntervalDays == 0 && timeOfDay >= 13000L && timeOfDay <= 13600L && day != lastNightSiegeDay) {
				lastNightSiegeDay = day;
				for (ServerPlayer player : level.players()) {
					if (!player.isCreative() && !player.isSpectator()) {
						triggerNightSiege(level, player, day);
					}
				}
			}
		}

		if (cfg.enableDynamicSieges) {
			for (ServerPlayer player : level.players()) {
				if (player.isCreative() || player.isSpectator()) {
					continue;
				}
				Long nextAllowed = DYNAMIC_COOLDOWNS.get(player.getUUID());
				if (nextAllowed != null && gameTime < nextAllowed) {
					continue;
				}
				// Rally nearby mobs if the player made audible noise recently
				NoiseManager.NoiseEvent noise = NoiseManager.findNearestAudible(level, player.position());
				if (noise == null) {
					continue;
				}
				List<Mob> nearby = level.getEntitiesOfClass(
						Mob.class,
						player.getBoundingBox().inflate(36.0, 12.0, 36.0),
						mob -> mob instanceof Enemy && !AllyHelper.isVillageDefender(mob) && mob.isAlive()
				);
				if (nearby.size() >= cfg.dynamicSiegeMinMobs) {
					DYNAMIC_COOLDOWNS.put(player.getUUID(), gameTime + cfg.dynamicSiegeCooldownTicks);
					for (Mob mob : nearby) {
						mob.setTarget(player);
						mob.getNavigation().moveTo(player, 1.15);
					}
				}
			}
		}
	}

	private static void triggerNightSiege(ServerLevel level, ServerPlayer player, long day) {
		level.playSound(null, player.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 2.0f, 0.85f);

		RandomSource random = level.getRandom();
		int total = ModConfig.INSTANCE.nightSiegeBaseMobs + (int) Math.min(8, day / 4);
		double baseAngle = random.nextDouble() * Math.PI * 2.0;

		// After the Ender Dragon falls, the Last Ancient Builder has a chance to lead the siege!
		if (ModConfig.INSTANCE.ancientBuilderUnlocked && random.nextDouble() < ModConfig.INSTANCE.ancientBuilderEncounterChance) {
			int bx = (int) Math.round(player.getX() + Math.cos(baseAngle) * 28.0);
			int bz = (int) Math.round(player.getZ() + Math.sin(baseAngle) * 28.0);
			int by = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
			Mob boss = ModEntities.ANCIENT_BUILDER.create(level, EntitySpawnReason.EVENT);
			if (boss != null) {
				spawnSiegeMob(level, boss, new BlockPos(bx, by, bz), player);
			}
		}

		// 35% chance a single Zombie Scientist mini-boss joins the night siege to breach walls!
		if (random.nextDouble() < 0.35
				&& level.getEntitiesOfClass(com.smarthorde.entity.ZombieScientistEntity.class, player.getBoundingBox().inflate(96.0)).isEmpty()) {
			int sx = (int) Math.round(player.getX() + Math.cos(baseAngle + 0.35) * 26.0);
			int sz = (int) Math.round(player.getZ() + Math.sin(baseAngle + 0.35) * 26.0);
			int sy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
			Mob scientist = ModEntities.ZOMBIE_SCIENTIST.create(level, EntitySpawnReason.EVENT);
			if (scientist != null) {
				spawnSiegeMob(level, scientist, new BlockPos(sx, sy, sz), player);
			}
		}

		for (int i = 0; i < total; i++) {
			double angle = baseAngle + (random.nextDouble() - 0.5) * 0.9;
			double dist = 24.0 + random.nextDouble() * 10.0;
			int x = (int) Math.round(player.getX() + Math.cos(angle) * dist);
			int z = (int) Math.round(player.getZ() + Math.sin(angle) * dist);
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			BlockPos spawnPos = new BlockPos(x, y, z);

			Mob mob;
			if (i == 0) {
				mob = ModEntities.JOHN_CENA_CREEPER.create(level, EntitySpawnReason.EVENT);
			} else if (i == 1 || i == 2) {
				mob = EntityTypes.CREEPER.create(level, EntitySpawnReason.EVENT);
			} else if (i == 3 || i == 4) {
				mob = ModEntities.MINER_ZOMBIE.create(level, EntitySpawnReason.EVENT);
			} else if (i == 5) {
				mob = ModEntities.CARRIER_SKELETON.create(level, EntitySpawnReason.EVENT);
			} else if (i == 6) {
				ZombieSmartHorseEntity horse = ModEntities.ZOMBIE_HORSE.create(level, EntitySpawnReason.EVENT);
				Zombie rider = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.EVENT);
				if (horse != null && rider != null) {
					spawnSiegeMob(level, horse, spawnPos, player);
					spawnSiegeMob(level, rider, spawnPos, player);
					rider.startRiding(horse, true, false);
				}
				continue;
			} else if (i == 7) {
				ZombieCowEntity cow = ModEntities.ZOMBIE_COW.create(level, EntitySpawnReason.EVENT);
				Zombie rider = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.EVENT);
				if (cow != null && rider != null) {
					spawnSiegeMob(level, cow, spawnPos, player);
					spawnSiegeMob(level, rider, spawnPos, player);
					rider.startRiding(cow, true, false);
				}
				continue;
			} else if (i == 8) {
				// Sapper Witch: heals injured horde & traps base doorway with poison/weakness clouds!
				mob = EntityTypes.WITCH.create(level, EntitySpawnReason.EVENT);
			} else if (i % 2 == 0) {
				mob = EntityTypes.SKELETON.create(level, EntitySpawnReason.EVENT);
			} else {
				mob = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.EVENT);
			}

			if (mob != null) {
				spawnSiegeMob(level, mob, spawnPos, player);
			}
		}
	}

	private static void spawnSiegeMob(ServerLevel level, Mob mob, BlockPos pos, ServerPlayer target) {
		mob.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
		DifficultyInstance diff = level.getCurrentDifficultyAt(pos);
		mob.finalizeSpawn(level, diff, EntitySpawnReason.EVENT, null);
		mob.setTarget(target);
		mob.getNavigation().moveTo(target, 1.15);
		level.addFreshEntity(mob);
	}

	private static void tickRareEncounters(ServerLevel level) {
		RandomSource rng = level.getRandom();
		long dayTime = level.getOverworldClockTime() % 24000L;
		boolean isNight = dayTime >= 13000L && dayTime <= 23000L;

		for (ServerPlayer player : level.players()) {
			if (player.isCreative() || player.isSpectator()) {
				continue;
			}
			// 1. Rare fake player Doppelganger in caves or at night!
			if (ModConfig.INSTANCE.enableDoppelganger
					&& (player.getY() < 40 || isNight)
					&& rng.nextDouble() < 0.045
					&& level.getEntitiesOfClass(DoppelgangerEntity.class, player.getBoundingBox().inflate(48.0)).isEmpty()) {
				double ang = rng.nextDouble() * Math.PI * 2.0;
				int dx = (int) Math.round(player.getX() + Math.cos(ang) * 19.0);
				int dz = (int) Math.round(player.getZ() + Math.sin(ang) * 19.0);
				int dy = (player.getY() < 40) ? player.blockPosition().getY() : level.getHeight(Heightmap.Types.WORLD_SURFACE, dx, dz);
				BlockPos pos = new BlockPos(dx, dy, dz);
				if (level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir() && !level.getBlockState(pos.below()).isAir()) {
					DoppelgangerEntity dup = ModEntities.DOPPELGANGER.create(level, EntitySpawnReason.NATURAL);
					if (dup != null) {
						dup.setMimicPlayer(player);
						dup.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
						level.addFreshEntity(dup);
					}
				}
			}

			// 2. Rare nocturnal Black Merchant (every ~7-10 days mood)
			if (ModConfig.INSTANCE.enableBlackMerchant
					&& isNight
					&& rng.nextDouble() < 0.015
					&& level.getEntitiesOfClass(BlackMerchantEntity.class, player.getBoundingBox().inflate(64.0)).isEmpty()) {
				double ang = rng.nextDouble() * Math.PI * 2.0;
				int mx = (int) Math.round(player.getX() + Math.cos(ang) * 16.0);
				int mz = (int) Math.round(player.getZ() + Math.sin(ang) * 16.0);
				int my = level.getHeight(Heightmap.Types.WORLD_SURFACE, mx, mz);
				BlockPos pos = new BlockPos(mx, my, mz);
				if (level.getBlockState(pos).isAir() && !level.getBlockState(pos.below()).isAir()) {
					BlackMerchantEntity merchant = ModEntities.BLACK_MERCHANT.create(level, EntitySpawnReason.NATURAL);
					if (merchant != null) {
						merchant.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
						merchant.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.NATURAL, null);
						level.addFreshEntity(merchant);
					}
				}
			}
			// Rare cosmic encounter: Silver Surfer descends from the night sky!
			if (isNight && level.canSeeSky(player.blockPosition()) && rng.nextFloat() < 0.025f
					&& level.getEntitiesOfClass(com.smarthorde.entity.boss.SilverSurferEntity.class, player.getBoundingBox().inflate(140.0)).isEmpty()) {
				double ang = rng.nextDouble() * Math.PI * 2.0;
				double sx = player.getX() + Math.cos(ang) * 28.0;
				double sz = player.getZ() + Math.sin(ang) * 28.0;
				double sy = Math.max(player.getY() + 18.0, level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) sx, (int) sz) + 14.0);
				com.smarthorde.entity.boss.SilverSurferEntity surfer = ModEntities.SILVER_SURFER.create(level, EntitySpawnReason.NATURAL);
				if (surfer != null) {
					surfer.setPos(sx, sy, sz);
					surfer.setTarget(player);
					level.addFreshEntity(surfer);
					level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 2.2f, 1.35f);
				}
			}
			// Rare solo nocturnal spawn of the Zombie Scientist mini-boss (never piles up 2 boss bars!)
			if (isNight && rng.nextDouble() < 0.03
					&& level.getEntitiesOfClass(com.smarthorde.entity.ZombieScientistEntity.class, player.getBoundingBox().inflate(128.0)).isEmpty()) {
				double ang = rng.nextDouble() * Math.PI * 2.0;
				int zx = (int) Math.round(player.getX() + Math.cos(ang) * 22.0);
				int zz = (int) Math.round(player.getZ() + Math.sin(ang) * 22.0);
				int zy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, zx, zz);
				BlockPos zpos = new BlockPos(zx, zy, zz);
				if (level.getBlockState(zpos).isAir() && !level.getBlockState(zpos.below()).isAir()) {
					com.smarthorde.entity.ZombieScientistEntity sci = ModEntities.ZOMBIE_SCIENTIST.create(level, EntitySpawnReason.NATURAL);
					if (sci != null) {
						sci.setPos(zx + 0.5, zy, zz + 0.5);
						level.addFreshEntity(sci);
					}
				}
			}
		}
	}

	private static void tickSapperWitches(ServerLevel level) {
		for (ServerPlayer player : level.players()) {
			if (player.isCreative() || player.isSpectator()) continue;
			List<Witch> witches = level.getEntitiesOfClass(Witch.class, player.getBoundingBox().inflate(28.0), Witch::isAlive);
			for (Witch witch : witches) {
				// Heal nearby injured siege allies!
				for (Mob ally : level.getEntitiesOfClass(Mob.class, witch.getBoundingBox().inflate(10.0),
						m -> m instanceof Enemy && !AllyHelper.isVillageDefender(m) && m != witch && m.isAlive() && m.getHealth() < m.getMaxHealth())) {
					ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 80, 1));
				}
				// Drop poison/weakness trap cloud near player's feet/doorway occasionally
				if (witch.distanceToSqr(player) < 256.0 && level.getRandom().nextFloat() < 0.25f) {
					AreaEffectCloud cloud = new AreaEffectCloud(level, player.getX(), player.getY() + 0.1, player.getZ());
					cloud.setRadius(2.6f);
					cloud.setDuration(140);
					cloud.addEffect(new MobEffectInstance(
							level.getRandom().nextBoolean() ? MobEffects.POISON : MobEffects.WEAKNESS, 100, 0));
					level.addFreshEntity(cloud);
					level.playSound(null, witch.blockPosition(), SoundEvents.WITCH_THROW, SoundSource.HOSTILE, 1.4f, 0.9f);
				}
			}
		}
	}

	private static void tickObsidianArmorWeight(ServerLevel level) {
		for (ServerPlayer player : level.players()) {
			int pieces = 0;
			if (player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.OBSIDIAN_HELMET)) pieces++;
			if (player.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.OBSIDIAN_CHESTPLATE)) pieces++;
			if (player.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.OBSIDIAN_LEGGINGS)) pieces++;
			if (player.getItemBySlot(EquipmentSlot.FEET).is(ModItems.OBSIDIAN_BOOTS)) pieces++;

			if (pieces >= 1) {
				// Heavy obsidian weight slows the wearer dramatically!
				int slowAmp = pieces >= 4 ? 1 : 0; // Slowness II for full set, Slowness I otherwise
				player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 35, slowAmp, false, false, true));
			}
			if (pieces >= 3) {
				// Unstoppable walking tank resistance!
				player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 35, 0, false, false, true));
			}

			int magmaPieces = 0;
			if (player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.MAGMA_HELMET)) magmaPieces++;
			if (player.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.MAGMA_CHESTPLATE)) magmaPieces++;
			if (player.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.MAGMA_LEGGINGS)) magmaPieces++;
			if (player.getItemBySlot(EquipmentSlot.FEET).is(ModItems.MAGMA_BOOTS)) magmaPieces++;
			if (magmaPieces >= 3) {
				player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 40, 0, false, false, true));
			}

			int meteorPieces = 0;
			if (player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.METEOR_HELMET)) meteorPieces++;
			if (player.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.METEOR_CHESTPLATE)) meteorPieces++;
			if (player.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.METEOR_LEGGINGS)) meteorPieces++;
			if (player.getItemBySlot(EquipmentSlot.FEET).is(ModItems.METEOR_BOOTS)) meteorPieces++;
			if (meteorPieces >= 4) {
				player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 40, 0, false, false, true));
				player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 40, 0, false, false, true));
			}
		}
	}

	/**
	 * Spiders are friends with Creepers, Bomber Zombies, and Zombies:
	 * unmounted riders hop onto nearby spiders and ride together straight toward their target!
	 */
	private static void tickSpiderFriends(ServerLevel level) {
		long gt = level.getGameTime();
		boolean stickyWall = ModConfig.INSTANCE.enableStickySpiderWall && GameModeManager.isFullMode(level);
		for (ServerPlayer player : level.players()) {
			for (Spider spider : level.getEntitiesOfClass(Spider.class, player.getBoundingBox().inflate(36.0), Entity::isAlive)) {
				// Sticky spider wall ("липкая стена"): near a solid wall below an elevated target,
				// spiders silk-haul up to 2 small allies onto the ledge safely (no block clipping)!
				if (stickyWall && spider.getTarget() != null && spider.getTarget().isAlive()
						&& (gt + spider.getId() * 17L) % 160L < 20L
						&& spider.getTarget().getY() >= spider.getY() + 3.0
						&& spider.getTarget().getY() <= spider.getY() + 10.5
						&& !spider.entityTags().contains("smarthorde_wall_cd")) {
					BlockPos ledge = findStickyWallLedge(level, spider);
					if (ledge != null) {
						int pulled = 0;
						for (Mob ally : level.getEntitiesOfClass(Mob.class, spider.getBoundingBox().inflate(6.0),
								e -> e.isAlive() && e != spider && !e.isPassenger() && !e.isVehicle()
										&& (e instanceof com.smarthorde.entity.MiniSkeletonEntity
										|| e instanceof Spider
										|| (e instanceof Zombie z && z.isBaby())))) {
							if (pulled >= 2) break;
							Vec3 from = ally.position().add(0.0, ally.getBbHeight() * 0.5, 0.0);
							Vec3 to = Vec3.atBottomCenterOf(ledge);
							ally.teleportTo(to.x, to.y, to.z);
							ally.fallDistance = 0.0f;
							if (ally.getTarget() == null) ally.setTarget(spider.getTarget());
							for (double t = 0.0; t <= 1.0; t += 0.2) {
								Vec3 pt = from.lerp(to.add(0.0, 0.5, 0.0), t);
								level.sendParticles(ParticleTypes.CLOUD, pt.x, pt.y, pt.z, 1, 0.06, 0.06, 0.06, 0.01);
							}
							pulled++;
						}
						if (pulled > 0) {
							spider.addTag("smarthorde_wall_cd");
							level.playSound(null, spider.blockPosition(), SoundEvents.SPIDER_AMBIENT, SoundSource.HOSTILE, 1.15f, 1.45f);
						}
					}
				} else if (spider.entityTags().contains("smarthorde_wall_cd") && (gt + spider.getId() * 17L) % 160L >= 140L) {
					spider.removeTag("smarthorde_wall_cd");
				}
				if (spider.isVehicle()) {
					if (spider.getFirstPassenger() instanceof Mob rider && rider.isAlive()) {
						if (rider.getTarget() != null && rider.getTarget().isAlive() && spider.getTarget() == null) {
							spider.setTarget(rider.getTarget());
						} else if (spider.getTarget() != null && spider.getTarget().isAlive() && rider.getTarget() == null) {
							rider.setTarget(spider.getTarget());
						}
					}
					continue;
				}
				Mob candidate = null;
				double bestDist = Double.MAX_VALUE;
				for (Mob m : level.getEntitiesOfClass(Mob.class, spider.getBoundingBox().inflate(7.5),
						e -> e.isAlive() && !e.isPassenger() && !e.isVehicle()
								&& (e instanceof Creeper || e instanceof Zombie)
								&& !(e instanceof com.smarthorde.entity.MinerZombieEntity)
								&& !(e instanceof com.smarthorde.entity.meme.GigachadZombieEntity))) {
					double d = m.distanceToSqr(spider);
					if (d < bestDist) {
						bestDist = d;
						candidate = m;
					}
				}
				if (candidate != null) {
					candidate.startRiding(spider, true, false);
					if (candidate.getTarget() != null) {
						spider.setTarget(candidate.getTarget());
					} else if (spider.getTarget() != null) {
						candidate.setTarget(spider.getTarget());
					}
					level.playSound(null, spider.blockPosition(), SoundEvents.SPIDER_AMBIENT, SoundSource.HOSTILE, 1.0f, 1.25f);
					level.sendParticles(ParticleTypes.CLOUD, spider.getX(), spider.getY() + 0.6, spider.getZ(), 5, 0.3, 0.2, 0.3, 0.03);
				}
			}
		}
	}

	private static BlockPos findStickyWallLedge(ServerLevel level, Spider spider) {
		BlockPos base = spider.blockPosition();
		for (int dx = -5; dx <= 5; dx++) {
			for (int dz = -5; dz <= 5; dz++) {
				if (dx == 0 && dz == 0 || dx * dx + dz * dz > 25) continue;
				BlockPos col = base.offset(dx, 0, dz);
				// Must be a solid wall face next to open climb path
				if (!level.getBlockState(col.above()).isSolidRender()) continue;
				for (int dy = 3; dy <= 10; dy++) {
					BlockPos floor = col.above(dy - 1);
					BlockPos stand = col.above(dy);
					BlockPos head = stand.above();
					if (level.getBlockState(floor).isSolidRender()
							&& level.getBlockState(stand).isAir()
							&& level.getBlockState(head).isAir()) {
						return stand;
					}
				}
			}
		}
		return null;
	}
}

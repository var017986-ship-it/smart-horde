package com.smarthorde.system;

import com.smarthorde.entity.FrostArcherEntity;
import com.smarthorde.entity.FrostSpiderEntity;
import com.smarthorde.entity.FrostZombieEntity;
import com.smarthorde.entity.SiegeSapperEntity;
import com.smarthorde.entity.SkeletonShielderEntity;
import com.smarthorde.entity.WarCommanderEntity;
import com.smarthorde.entity.ZombieScientistEntity;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import com.smarthorde.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Smart 3-Wave Undead Village War Director (Война за деревню):
 * - Assaults a fortified village with tactical roles:
 *     * Wave 1 («Разведка»): Phalanx Skeleton Shielders + Frost Archers
 *     * Wave 2 («Прорыв стен»): Siege Sappers (ladders + breach kegs!) + Frost Zombies + Frost Spiders
 *     * Wave 3 («Штурм Генерала»): War Commander (140 HP) + Zombie Scientist (160 HP) + elite escort!
 * - Rewards victory with a War Trophy Chest at the village center (Meteor Shards, Core, Emeralds, Diamonds!).
 */
public final class VillageWarManager {
	private static boolean active = false;
	private static BlockPos center = null;
	private static int wave = 0;
	private static int cooldownTicks = 0;
	private static final List<UUID> ACTIVE_RAIDERS = new ArrayList<>();
	private static int autoCheckTimer = 6000;

	private VillageWarManager() {
	}

	public static void clear() {
		active = false;
		center = null;
		wave = 0;
		cooldownTicks = 0;
		ACTIVE_RAIDERS.clear();
		autoCheckTimer = 6000;
	}

	public static void startWar(ServerLevel level, BlockPos villageCenter, ServerPlayer triggerPlayer) {
		active = true;
		center = villageCenter;
		wave = 0;
		cooldownTicks = 20;
		ACTIVE_RAIDERS.clear();
		level.playSound(null, villageCenter, ModSounds.WAR_HORN, SoundSource.HOSTILE, 4.5f, 1.0f);
		level.playSound(null, villageCenter, SoundEvents.BELL_BLOCK, SoundSource.HOSTILE, 3.5f, 0.85f);
		for (ServerPlayer sp : level.players()) {
			if (sp.distanceToSqr(villageCenter.getX(), villageCenter.getY(), villageCenter.getZ()) < 96.0 * 96.0) {
				sp.sendSystemMessage(Component.literal("§4§l[ВОЙНА ЗА ДЕРЕВНЮ] §eАрмия нежити окружает стены! 3 волны штурма!"));
			}
		}
		if (triggerPlayer != null) {
			VillageFortressManager.triggerAlarm(level, triggerPlayer, villageCenter);
		}
	}

	public static void tick(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD) return;

		if (!active) {
			if (--autoCheckTimer <= 0 && !level.players().isEmpty()) {
				autoCheckTimer = 8000 + level.getRandom().nextInt(6000);
				// Only auto-trigger when a player is near a real fortified village at night!
				long tod = level.getOverworldClockTime() % 24000L;
				if (tod >= 12800L && tod <= 22000L) {
					for (ServerPlayer sp : level.players()) {
						if (sp.isCreative() || sp.isSpectator()) continue;
						if (VillageFortressManager.hasFortifiedNear(level, sp.blockPosition(), 64)) {
							startWar(level, sp.blockPosition(), null);
							break;
						}
					}
				}
			}
			return;
		}

		// Clean dead raiders
		Iterator<UUID> it = ACTIVE_RAIDERS.iterator();
		while (it.hasNext()) {
			Entity e = level.getEntity(it.next());
			if (e == null || !e.isAlive()) it.remove();
		}

		if (!ACTIVE_RAIDERS.isEmpty()) {
			return;
		}

		if (--cooldownTicks > 0) return;

		wave++;
		if (wave > 3) {
			finishVictory(level);
			return;
		}
		spawnWave(level, wave);
		cooldownTicks = 60;
	}

	private static void spawnWave(ServerLevel level, int w) {
		if (center == null) return;
		var rng = level.getRandom();
		level.playSound(null, center, ModSounds.WAR_HORN, SoundSource.HOSTILE, 4.0f, w == 3 ? 0.85f : 1.0f);
		String label = switch (w) {
			case 1 -> "§c§l[ВОЛНА 1/3] §fРазведка: щитоносцы и ледяные арбалетчики!";
			case 2 -> "§c§l[ВОЛНА 2/3] §fПрорыв стен: сапёры с лестницами и бочками + зимняя орда!";
			default -> "§4§l[ВОЛНА 3/3] §eШтурм Генерала: Скелет-Командир и Зомби-Учёный!";
		};
		for (ServerPlayer sp : level.players()) {
			if (sp.distanceToSqr(center.getX(), center.getY(), center.getZ()) < 96.0 * 96.0) {
				sp.sendSystemMessage(Component.literal(label));
			}
		}

		double ringDist = 28.0;
		double baseAng = rng.nextDouble() * Math.PI * 2.0;

		if (w == 1) {
			for (int i = 0; i < 4; i++) addRaider(level, ModEntities.SKELETON_SHIELDER.create(level, EntitySpawnReason.EVENT), baseAng + i * 0.25, ringDist);
			for (int i = 0; i < 4; i++) addRaider(level, ModEntities.FROST_ARCHER.create(level, EntitySpawnReason.EVENT), baseAng + 0.1 + i * 0.25, ringDist + 4.0);
		} else if (w == 2) {
			for (int i = 0; i < 3; i++) {
				SiegeSapperEntity sap = ModEntities.SIEGE_SAPPER.create(level, EntitySpawnReason.EVENT);
				if (sap != null) sap.setSiegeTarget(center);
				addRaider(level, sap, baseAng + i * 0.5, ringDist - 1.0);
			}
			for (int i = 0; i < 4; i++) addRaider(level, ModEntities.FROST_ZOMBIE.create(level, EntitySpawnReason.EVENT), baseAng + i * 0.35, ringDist + 2.0);
			for (int i = 0; i < 3; i++) addRaider(level, ModEntities.FROST_SPIDER.create(level, EntitySpawnReason.EVENT), baseAng + i * 0.45, ringDist + 3.0);
		} else {
			WarCommanderEntity cmd = ModEntities.WAR_COMMANDER.create(level, EntitySpawnReason.EVENT);
			addRaider(level, cmd, baseAng, ringDist);
			ZombieScientistEntity sci = ModEntities.ZOMBIE_SCIENTIST.create(level, EntitySpawnReason.EVENT);
			addRaider(level, sci, baseAng + 0.4, ringDist + 2.0);
			for (int i = 0; i < 4; i++) addRaider(level, ModEntities.SKELETON_SHIELDER.create(level, EntitySpawnReason.EVENT), baseAng - 0.5 + i * 0.3, ringDist - 1.0);
			for (int i = 0; i < 4; i++) addRaider(level, ModEntities.FROST_ARCHER.create(level, EntitySpawnReason.EVENT), baseAng - 0.4 + i * 0.25, ringDist + 5.0);
		}
	}

	private static void addRaider(ServerLevel level, Monster mob, double ang, double dist) {
		if (mob == null || center == null) return;
		int rx = Mth.floor(center.getX() + Math.cos(ang) * dist);
		int rz = Mth.floor(center.getZ() + Math.sin(ang) * dist);
		int ry = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, rx, rz);
		mob.setPos(rx + 0.5, ry, rz + 0.5);
		mob.setPersistenceRequired();
		mob.getNavigation().moveTo(center.getX(), center.getY(), center.getZ(), 1.15);
		level.addFreshEntity(mob);
		ACTIVE_RAIDERS.add(mob.getUUID());
	}

	private static void finishVictory(ServerLevel level) {
		active = false;
		BlockPos c = center;
		center = null;
		wave = 0;
		if (c == null) return;

		int gy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.getX(), c.getZ());
		BlockPos chestPos = new BlockPos(c.getX(), gy, c.getZ());
		level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
		if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
			chest.setItem(0, new ItemStack(ModItems.METEOR_CORE, 1));
			chest.setItem(1, new ItemStack(ModItems.METEOR_SHARD, 4));
			chest.setItem(2, new ItemStack(Items.EMERALD, 16));
			chest.setItem(3, new ItemStack(Items.DIAMOND, 6));
			chest.setItem(4, new ItemStack(Items.GOLDEN_APPLE, 4));
			chest.setItem(5, new ItemStack(ModItems.AUTO_TURRET_ITEM, 1));
			chest.setChanged();
		}
		level.playSound(null, chestPos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 2.5f, 1.0f);
		level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, chestPos.getX() + 0.5, chestPos.getY() + 1.5, chestPos.getZ() + 0.5, 45, 1.0, 1.0, 1.0, 0.25);
		for (ServerPlayer sp : level.players()) {
			if (sp.distanceToSqr(chestPos.getX(), chestPos.getY(), chestPos.getZ()) < 96.0 * 96.0) {
				sp.sendSystemMessage(Component.literal("§a§l[ПОБЕДА!] §eДеревня выстояла все 3 волны! В центре появился сундук трофеев!"));
			}
		}
	}
}
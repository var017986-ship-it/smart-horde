package com.smarthorde.system;

import com.smarthorde.entity.FrostArcherEntity;
import com.smarthorde.entity.FrostSpiderEntity;
import com.smarthorde.entity.FrostZombieEntity;
import com.smarthorde.entity.MeteorEntity;
import com.smarthorde.entity.TornadoEntity;
import com.smarthorde.network.BlizzardSyncPayload;
import com.smarthorde.registry.ModEntities;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Natural Disasters Director (Стихийные бедствия):
 * - Spawns rare dramatic 3D Tornadoes, blazing 3D Meteors, and howling arctic Blizzards!
 * - Blizzards push exposed players/mobs sideways, freeze surface water, chill exposed players,
 *   and summon packs of Frost Zombies, Frost Spiders, and Frost Archers!
 */
public final class DisasterManager {
	private static int blizzardTicks = 0;
	private static float windX = 0.08f;
	private static float windZ = 0.04f;
	private static int nextNaturalCheck = 2400;

	private DisasterManager() {
	}

	public static void clear() {
		blizzardTicks = 0;
		nextNaturalCheck = 2400;
	}

	public static boolean isBlizzardActive() {
		return blizzardTicks > 0;
	}

	public static void startBlizzard(ServerLevel level, int durationTicks) {
		blizzardTicks = durationTicks;
		double ang = level.getRandom().nextDouble() * Math.PI * 2.0;
		windX = (float) Math.cos(ang) * 0.075f;
		windZ = (float) Math.sin(ang) * 0.075f;
		var wd = level.getWeatherData();
		wd.setClearWeatherTime(0);
		wd.setRainTime(durationTicks);
		wd.setThunderTime(durationTicks);
		wd.setRaining(true);
		wd.setThundering(true);
		syncBlizzardAll(level);
	}

	public static void stopBlizzard(ServerLevel level) {
		blizzardTicks = 0;
		syncBlizzardAll(level);
	}

	private static void syncBlizzardAll(ServerLevel level) {
		float intensity = blizzardTicks > 0 ? Mth.clamp(blizzardTicks / 200.0f, 0.25f, 1.0f) : 0.0f;
		BlizzardSyncPayload pkt = new BlizzardSyncPayload(blizzardTicks > 0, windX, windZ, intensity);
		for (ServerPlayer sp : level.players()) {
			ServerPlayNetworking.send(sp, pkt);
		}
	}

	public static void spawnTornadoNear(ServerLevel level, Vec3 origin, double dist) {
		double ang = level.getRandom().nextDouble() * Math.PI * 2.0;
		double tx = origin.x + Math.cos(ang) * dist;
		double tz = origin.z + Math.sin(ang) * dist;
		int ty = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(tx), Mth.floor(tz));
		TornadoEntity t = ModEntities.TORNADO.create(level, EntitySpawnReason.EVENT);
		if (t != null) {
			t.setPos(tx, ty, tz);
			level.addFreshEntity(t);
		}
	}

	public static void spawnMeteorTargeting(ServerLevel level, Vec3 target) {
		var rng = level.getRandom();
		double ang = rng.nextDouble() * Math.PI * 2.0;
		Vec3 spawn = new Vec3(target.x + Math.cos(ang) * 34.0, target.y + 72.0, target.z + Math.sin(ang) * 34.0);
		Vec3 dir = target.subtract(spawn).normalize().scale(1.12);
		MeteorEntity m = ModEntities.METEOR.create(level, EntitySpawnReason.EVENT);
		if (m != null) {
			m.setPos(spawn.x, spawn.y, spawn.z);
			m.configureTrajectory(dir);
			level.addFreshEntity(m);
		}
	}

	public static void tick(ServerLevel level) {
		if (!com.smarthorde.config.ModConfig.INSTANCE.enableDisasters) {
			if (blizzardTicks > 0) {
				stopBlizzard(level);
			}
			return;
		}
		if (level.dimension() != Level.OVERWORLD || level.players().isEmpty()) {
			return;
		}
		long gt = level.getGameTime();

		// 1. Active Blizzard physics, freezing & winter horde spawns
		if (blizzardTicks > 0) {
			blizzardTicks--;
			if (gt % 20 == 0 || blizzardTicks == 0) {
				syncBlizzardAll(level);
			}
			for (ServerPlayer sp : level.players()) {
				if (sp.isCreative() || sp.isSpectator()) continue;
				if (level.canSeeSky(sp.blockPosition())) {
					// Gentle arctic wind push & chill!
					if (gt % 4 == 0) {
						sp.push(windX * 0.55, 0.0, windZ * 0.55);
					}
					if (gt % 10 == 0) {
						sp.setTicksFrozen(Math.min(180, sp.getTicksFrozen() + 18));
					}
				}
				// Freeze nearby exposed water patches into ice!
				if (gt % 30 == 0) {
					BlockPos base = sp.blockPosition();
					for (int i = 0; i < 4; i++) {
						int rx = base.getX() + level.getRandom().nextInt(25) - 12;
						int rz = base.getZ() + level.getRandom().nextInt(25) - 12;
						int ry = level.getHeight(Heightmap.Types.MOTION_BLOCKING, rx, rz) - 1;
						BlockPos wp = new BlockPos(rx, ry, rz);
						if (level.isLoaded(wp) && level.getBlockState(wp).is(Blocks.WATER)) {
							level.setBlock(wp, Blocks.ICE.defaultBlockState(), 2);
						}
					}
				}
			}
			// Spawn packs of winter mobs during blizzard!
			if (gt % 260 == 0) {
				ServerPlayer sp = level.players().get(level.getRandom().nextInt(level.players().size()));
				if (!sp.isCreative() && !sp.isSpectator()) {
					int roll = level.getRandom().nextInt(3);
					double a = level.getRandom().nextDouble() * Math.PI * 2.0;
					double sx = sp.getX() + Math.cos(a) * 20.0;
					double sz = sp.getZ() + Math.sin(a) * 20.0;
					int sy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(sx), Mth.floor(sz));
					if (roll == 0) {
						FrostZombieEntity fz = ModEntities.FROST_ZOMBIE.create(level, EntitySpawnReason.NATURAL);
						if (fz != null) { fz.setPos(sx, sy, sz); level.addFreshEntity(fz); }
					} else if (roll == 1) {
						FrostSpiderEntity fs = ModEntities.FROST_SPIDER.create(level, EntitySpawnReason.NATURAL);
						if (fs != null) { fs.setPos(sx, sy, sz); level.addFreshEntity(fs); }
					} else {
						FrostArcherEntity fa = ModEntities.FROST_ARCHER.create(level, EntitySpawnReason.NATURAL);
						if (fa != null) { fa.setPos(sx, sy, sz); level.addFreshEntity(fa); }
					}
				}
			}
		}

		// 2. Rare natural Overworld disaster checks (~every 2 minutes)
		if (--nextNaturalCheck <= 0) {
			nextNaturalCheck = 2400 + level.getRandom().nextInt(2400);
			var rng = level.getRandom();
			ServerPlayer pick = level.players().get(rng.nextInt(level.players().size()));
			if (pick.isCreative() || pick.isSpectator()) return;
			double r = rng.nextDouble();
			if (r < 0.14 && blizzardTicks == 0) {
				startBlizzard(level, 1800);
			} else if (r < 0.25) {
				spawnTornadoNear(level, pick.position(), 36.0 + rng.nextDouble() * 18.0);
			} else if (r < 0.36) {
				double a = rng.nextDouble() * Math.PI * 2.0;
				Vec3 impactPos = pick.position().add(Math.cos(a) * (28.0 + rng.nextDouble() * 24.0), 0.0, Math.sin(a) * (28.0 + rng.nextDouble() * 24.0));
				spawnMeteorTargeting(level, impactPos);
			}
		}
	}
}
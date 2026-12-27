package com.smarthorde.system;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.meme.BuffVillagerEntity;
import com.smarthorde.entity.meme.SpartanVillagerEntity;
import com.smarthorde.entity.meme.VillageGuardEntity;
import com.smarthorde.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Automatic Village Fortifications & 25-Warrior Garrison Alarm System:
 * - Every discovered vanilla village automatically receives:
 *     * Grounded stone-brick curtain walls (6 blocks tall) with crenellations & parapet walkways
 *     * 4 tall corner watchtowers (10 blocks tall) with lanterns & archer sentries
 *     * 4 fortified arched gatehouses (N/S/E/W) with iron-bar portcullises, double gates, campfires & alarm bell
 *     * An initial calm garrison (1 Spartan, 4 Spearmen, 4 Archers)
 * - Whenever a player hits ANY Villager / Golem / Guard, ALL nearby warriors swarm them,
 *   the alarm bell & raid horn sound, and a full 25-WARRIOR strike squad spawns:
 *     * 1 Buff Villager + 4 Spartans (100 HP) + 10 Spearmen + 10 Archers!
 */
public final class VillageFortressManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String STATE_FILE = "smarthorde_fortified_villages.json";
	private static final Map<String, List<int[]>> FORTIFIED = new HashMap<>();
	private static final Map<String, Long> ALARM_COOLDOWNS = new HashMap<>();

	private VillageFortressManager() {
	}

	public static void clear() {
		FORTIFIED.clear();
		ALARM_COOLDOWNS.clear();
	}

	private static List<int[]> getFortified(ServerLevel level) {
		String key = level.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().toString();
		return FORTIFIED.computeIfAbsent(key, k -> load(level));
	}

	private static Path getStatePath(ServerLevel level) {
		return level.getServer().getWorldPath(LevelResource.DATA).resolve(STATE_FILE);
	}

	private static List<int[]> load(ServerLevel level) {
		Path path = getStatePath(level);
		if (Files.exists(path)) {
			try {
				Type t = new TypeToken<List<int[]>>() {}.getType();
				List<int[]> list = GSON.fromJson(Files.readString(path), t);
				if (list != null) return list;
			} catch (Exception e) {
				SmartHordeMod.LOGGER.warn("Failed to read fortified villages list.", e);
			}
		}
		return new ArrayList<>();
	}

	private static void save(ServerLevel level, List<int[]> list) {
		try {
			Files.createDirectories(getStatePath(level).getParent());
			Files.writeString(getStatePath(level), GSON.toJson(list));
		} catch (IOException e) {
			SmartHordeMod.LOGGER.warn("Failed to save fortified villages list.", e);
		}
	}

	public static void tick(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD || level.getGameTime() % 60 != 0) {
			return;
		}
		List<int[]> list = getFortified(level);
		for (ServerPlayer player : level.players()) {
			AABB box = player.getBoundingBox().inflate(42.0);
			List<Villager> villagers = level.getEntitiesOfClass(Villager.class, box, Entity::isAlive);
			if (villagers.size() < 4) {
				continue;
			}
			double cx = 0, cz = 0;
			for (Villager v : villagers) {
				cx += v.getX();
				cz += v.getZ();
			}
			int x = (int) Math.round(cx / villagers.size());
			int z = (int) Math.round(cz / villagers.size());
			if (isAlreadyFortified(list, x, z, 160)) {
				continue;
			}
			// Never build fortresses underwater in oceans, rivers, or lakes!
			if (isMostlyWater(level, x, z, 20)) {
				continue;
			}
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			// Double check center itself is dry solid land
			if (!isRealGround(level.getBlockState(new BlockPos(x, y - 1, z)))) {
				continue;
			}
			fortifyAt(level, new BlockPos(x, y, z), 24, true);
			list.add(new int[]{x, y, z});
			save(level, list);
			break; // max 1 village fortified per tick to keep TPS buttery smooth!
		}
	}

	private static boolean isMostlyWater(ServerLevel level, int cx, int cz, int r) {
		int wet = 0;
		int samples = 0;
		for (int dx = -r; dx <= r; dx += 10) {
			for (int dz = -r; dz <= r; dz += 10) {
				samples++;
				int sy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx + dx, cz + dz);
				BlockPos p = new BlockPos(cx + dx, sy - 1, cz + dz);
				if (level.getFluidState(p).is(FluidTags.WATER) || level.getFluidState(p.above()).is(FluidTags.WATER)) {
					wet++;
				}
			}
		}
		return wet * 4 > samples; // >25% water -> skip!
	}

	private static boolean isAlreadyFortified(List<int[]> list, int x, int z, int minDist) {
		int minSq = minDist * minDist;
		for (int[] f : list) {
			int dx = f[0] - x, dz = f[2] - z;
			if (dx * dx + dz * dz < minSq) return true;
		}
		return false;
	}

	public static boolean hasFortifiedNear(ServerLevel level, BlockPos pos, int radius) {
		return isAlreadyFortified(getFortified(level), pos.getX(), pos.getZ(), radius);
	}

	public static void fortifyCommand(ServerLevel level, ServerPlayer player) {
		BlockPos c = player.blockPosition();
		fortifyAt(level, c, 22, true);
		List<int[]> list = getFortified(level);
		if (!isAlreadyFortified(list, c.getX(), c.getZ(), 50)) {
			list.add(new int[]{c.getX(), c.getY(), c.getZ()});
			save(level, list);
		}
		player.sendSystemMessage(Component.literal("§a[Smart Horde] Деревня укреплена: крепостные стены, 4 башни, 4 ворот с решётками и гарнизон!"));
	}

	/**
	 * Builds grounded Stone-Brick Curtain Walls, 4 Watchtowers, 4 Arched Gatehouses,
	 * alarm bell, lanterns & spawns the initial calm village garrison!
	 */
	public static void fortifyAt(ServerLevel level, BlockPos center, int r, boolean spawnGarrison) {
		int cx = center.getX();
		int cz = center.getZ();
		int refY = center.getY();

		// 1. Perimeter Curtain Walls (6 tall + battlement crenellations, grounded solidly to real terrain!)
		for (int i = -r; i <= r; i++) {
			buildWallColumn(level, cx + i, cz - r, refY, Math.abs(i) % 2 == 0, Math.abs(i) % 8 == 0);
			buildWallColumn(level, cx + i, cz + r, refY, Math.abs(i) % 2 == 0, Math.abs(i) % 8 == 0);
			buildWallColumn(level, cx - r, cz + i, refY, Math.abs(i) % 2 == 0, Math.abs(i) % 8 == 0);
			buildWallColumn(level, cx + r, cz + i, refY, Math.abs(i) % 2 == 0, Math.abs(i) % 8 == 0);
		}

		// 2. 4 Tall Corner Watchtowers (10 blocks tall, deep solid foundations!)
		int[][] corners = {{-r, -r}, {r, -r}, {-r, r}, {r, r}};
		for (int[] cn : corners) {
			BlockPos top = buildTower(level, cx + cn[0], cz + cn[1], refY);
			if (spawnGarrison) {
				spawnGuard(level, top.getX() + 0.5, top.getY(), top.getZ() + 0.5, true, true, null);
			}
		}

		// 3. 4 Fortified Arched Gatehouses (North, South, West, East)
		buildGate(level, cx, cz - r, refY, Direction.NORTH, false);
		buildGate(level, cx, cz + r, refY, Direction.SOUTH, true);
		buildGate(level, cx - r, cz, refY, Direction.WEST, false);
		buildGate(level, cx + r, cz, refY, Direction.EAST, false);

		// 4. Spawn calm interior patrol defenders (1 Spartan + 4 Spearmen)
		if (spawnGarrison) {
			int sy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz + 4);
			SpartanVillagerEntity sp = ModEntities.SPARTAN_VILLAGER.create(level, EntitySpawnReason.STRUCTURE);
			if (sp != null) {
				sp.setPos(cx + 0.5, sy, cz + 4.5);
				sp.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(cx, sy, cz + 4)), EntitySpawnReason.STRUCTURE, null);
				sp.setAppeased(true);
				sp.setPersistenceRequired();
				level.addFreshEntity(sp);
			}
			for (int i = 0; i < 4; i++) {
				int gx = cx + (i - 1) * 4;
				int gz = cz + ((i % 2 == 0) ? -4 : 5);
				int gy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, gx, gz);
				spawnGuard(level, gx + 0.5, gy, gz + 0.5, false, true, null);
			}
		}
	}

	private static int findSolidGroundY(ServerLevel level, int x, int z, int refY) {
		int startY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		int y = startY;
		while (y > level.getMinY() + 2 && y > startY - 48) {
			BlockState st = level.getBlockState(new BlockPos(x, y - 1, z));
			if (isRealGround(st)) {
				break;
			}
			y--;
		}
		// Never float above the terrain; follow natural hills smoothly within [-8, +6] of village center!
		return Math.max(refY - 8, Math.min(refY + 6, y));
	}

	private static boolean isRealGround(BlockState st) {
		return !st.isAir()
				&& st.getFluidState().isEmpty()
				&& !st.is(BlockTags.LEAVES)
				&& !st.is(BlockTags.LOGS)
				&& !st.is(BlockTags.FLOWERS)
				&& !st.is(BlockTags.REPLACEABLE)
				&& !st.is(Blocks.VINE)
				&& !st.is(Blocks.BAMBOO)
				&& !st.is(Blocks.SNOW);
	}

	private static void fillFoundationDown(ServerLevel level, int x, int topY, int z) {
		for (int fy = topY - 1; fy >= Math.max(level.getMinY() + 1, topY - 40); fy--) {
			BlockPos fp = new BlockPos(x, fy, z);
			BlockState st = level.getBlockState(fp);
			if (isRealGround(st)) {
				break;
			}
			level.setBlockAndUpdate(fp, Blocks.COBBLESTONE.defaultBlockState());
		}
	}

	private static void buildWallColumn(ServerLevel level, int x, int z, int refY, boolean merlon, boolean lantern) {
		int gy = findSolidGroundY(level, x, z, refY);
		fillFoundationDown(level, x, gy, z);
		for (int dy = 0; dy < 5; dy++) {
			BlockState st = (dy == 0) ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState();
			level.setBlockAndUpdate(new BlockPos(x, gy + dy, z), st);
		}
		level.setBlockAndUpdate(new BlockPos(x, gy + 5, z), merlon ? Blocks.STONE_BRICK_WALL.defaultBlockState() : Blocks.AIR.defaultBlockState());
		if (lantern) {
			level.setBlockAndUpdate(new BlockPos(x, gy + 6, z), Blocks.LANTERN.defaultBlockState());
		}
	}

	private static BlockPos buildTower(ServerLevel level, int cx, int cz, int refY) {
		int minGround = Integer.MAX_VALUE;
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				int gy = findSolidGroundY(level, cx + dx, cz + dz, refY);
				if (gy < minGround) minGround = gy;
			}
		}
		int base = minGround == Integer.MAX_VALUE ? refY : minGround;
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				fillFoundationDown(level, cx + dx, base, cz + dz);
				boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
				for (int dy = 0; dy < 9; dy++) {
					BlockPos p = new BlockPos(cx + dx, base + dy, cz + dz);
					if (dy == 0 || dy == 8 || edge) {
						level.setBlockAndUpdate(p, (dy == 0 || dy == 8) ? Blocks.POLISHED_DEEPSLATE.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState());
					} else {
						level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
					}
				}
				if (edge) {
					boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
					level.setBlockAndUpdate(new BlockPos(cx + dx, base + 9, cz + dz),
							corner ? Blocks.LANTERN.defaultBlockState()
									: ((dx + dz) % 2 == 0 ? Blocks.STONE_BRICK_WALL.defaultBlockState() : Blocks.AIR.defaultBlockState()));
				}
			}
		}
		return new BlockPos(cx, base + 9, cz);
	}

	private static void buildGate(ServerLevel level, int cx, int cz, int refY, Direction dir, boolean placeBell) {
		boolean ns = (dir == Direction.NORTH || dir == Direction.SOUTH);
		int minGround = Integer.MAX_VALUE;
		for (int w = -2; w <= 2; w++) {
			int gx = ns ? cx + w : cx;
			int gz = ns ? cz : cz + w;
			int g = findSolidGroundY(level, gx, gz, refY);
			if (g < minGround) minGround = g;
		}
		int gy = minGround == Integer.MAX_VALUE ? refY : minGround;
		for (int w = -2; w <= 2; w++) {
			int gx = ns ? cx + w : cx;
			int gz = ns ? cz : cz + w;
			fillFoundationDown(level, gx, gy, gz);
			boolean pillar = Math.abs(w) == 2;
			for (int dy = 0; dy <= 6; dy++) {
				BlockPos p = new BlockPos(gx, gy + dy, gz);
				if (pillar || dy >= 4) {
					level.setBlockAndUpdate(p, dy == 6 && !pillar ? Blocks.WOOL.red().defaultBlockState() : Blocks.DEEPSLATE_BRICKS.defaultBlockState());
				} else if (dy == 3) {
					level.setBlockAndUpdate(p, Blocks.IRON_BARS.defaultBlockState());
				} else if (dy == 0 && !pillar) {
					BlockState gate = Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, dir);
					level.setBlockAndUpdate(p, gate);
				} else {
					level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
				}
			}
			if (pillar) {
				level.setBlockAndUpdate(new BlockPos(gx, gy + 7, gz), Blocks.CAMPFIRE.defaultBlockState());
			}
		}
		if (placeBell) {
			level.setBlockAndUpdate(new BlockPos(cx, gy + 5, cz + (ns ? (dir == Direction.SOUTH ? -1 : 1) : 0)), Blocks.BELL.defaultBlockState());
		}
	}

	/**
	 * Alerts ALL existing defenders within 56 blocks AND (if off cooldown) spawns the full
	 * 25-WARRIOR VILLAGE STRIKE SQUAD (1 Buff Villager + 4 Spartans + 10 Spearmen + 10 Archers)!
	 */
	public static void triggerAlarm(ServerLevel level, Player offender, BlockPos site) {
		if (offender.isCreative() || offender.isSpectator()) {
			return;
		}
		// 1. Rally every existing defender within 56 blocks!
		AABB box = new AABB(site).inflate(56.0);
		for (BuffVillagerEntity bv : level.getEntitiesOfClass(BuffVillagerEntity.class, box, Entity::isAlive)) {
			bv.provoke(level, offender);
		}
		for (SpartanVillagerEntity sv : level.getEntitiesOfClass(SpartanVillagerEntity.class, box, Entity::isAlive)) {
			sv.provoke(level, offender);
		}
		for (VillageGuardEntity vg : level.getEntitiesOfClass(VillageGuardEntity.class, box, Entity::isAlive)) {
			vg.provoke(offender);
		}

		// 2. Only spawn the 25-warrior reinforcement squad inside a real village (never in ocean/wilderness!)
		boolean nearVillage = isAlreadyFortified(getFortified(level), site.getX(), site.getZ(), 52)
				|| level.getEntitiesOfClass(Villager.class, new AABB(site).inflate(40.0), Entity::isAlive).size() >= 2;
		if (!nearVillage) {
			return;
		}
		String key = (site.getX() >> 7) + "," + (site.getZ() >> 7);
		long now = level.getGameTime();
		if (now < ALARM_COOLDOWNS.getOrDefault(key, 0L)) {
			return;
		}
		ALARM_COOLDOWNS.put(key, now + 2400L); // 120s cooldown per village
		spawn25WarriorSquad(level, offender, site);
	}

	public static void spawn25WarriorSquad(ServerLevel level, Player offender, BlockPos site) {
		level.playSound(null, site, SoundEvents.BELL_BLOCK, SoundSource.HOSTILE, 3.0f, 0.9f);
		level.playSound(null, site, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 2.8f, 1.0f);
		level.sendParticles(ParticleTypes.ANGRY_VILLAGER, site.getX(), site.getY() + 2.2, site.getZ(), 20, 2.0, 1.0, 2.0, 0.05);
		for (ServerPlayer sp : level.players()) {
			if (sp.distanceToSqr(site.getX(), site.getY(), site.getZ()) < 64.0 * 64.0) {
				sp.sendSystemMessage(Component.literal("§c§l[ТРЕВОГА ДЕРЕВНИ!] §eОтряд из 25 воинов идёт в атаку!"));
			}
		}

		var rng = level.getRandom();
		// 1 Buff Villager Commander
		BuffVillagerEntity buff = ModEntities.BUFF_VILLAGER.create(level, EntitySpawnReason.REINFORCEMENT);
		if (buff != null) {
			double bx = site.getX() + (rng.nextDouble() - 0.5) * 10.0;
			double bz = site.getZ() + (rng.nextDouble() - 0.5) * 10.0;
			int by = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) bx, (int) bz);
			buff.setPos(bx, by, bz);
			buff.setAppeased(false);
			if (offender != null) buff.setTarget(offender);
			level.addFreshEntity(buff);
		}
		// 4 Elite Spartan Villagers (100 HP each!)
		for (int i = 0; i < 4; i++) {
			double ang = (Math.PI * 2.0 * i) / 4.0;
			double sx = site.getX() + Math.cos(ang) * 7.0;
			double sz = site.getZ() + Math.sin(ang) * 7.0;
			int sy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) sx, (int) sz);
			SpartanVillagerEntity sp = ModEntities.SPARTAN_VILLAGER.create(level, EntitySpawnReason.REINFORCEMENT);
			if (sp != null) {
				sp.setPos(sx, sy, sz);
				sp.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(sx, sy, sz)), EntitySpawnReason.REINFORCEMENT, null);
				sp.setAppeased(false);
				if (offender != null) sp.setTarget(offender);
				level.addFreshEntity(sp);
			}
		}
		// 10 Spearmen
		for (int i = 0; i < 10; i++) {
			double ang = (Math.PI * 2.0 * i) / 10.0;
			double wx = site.getX() + Math.cos(ang) * (9.0 + rng.nextDouble() * 4.0);
			double wz = site.getZ() + Math.sin(ang) * (9.0 + rng.nextDouble() * 4.0);
			int wy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) wx, (int) wz);
			spawnGuard(level, wx, wy, wz, false, false, offender);
		}
		// 10 Archers
		for (int i = 0; i < 10; i++) {
			double ang = (Math.PI * 2.0 * i) / 10.0 + 0.16;
			double ax = site.getX() + Math.cos(ang) * (13.0 + rng.nextDouble() * 4.0);
			double az = site.getZ() + Math.sin(ang) * (13.0 + rng.nextDouble() * 4.0);
			int ay = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) ax, (int) az);
			spawnGuard(level, ax, ay, az, true, false, offender);
		}
	}

	private static void spawnGuard(ServerLevel level, double x, double y, double z, boolean archer, boolean appeased, Player target) {
		VillageGuardEntity g = ModEntities.VILLAGE_GUARD.create(level, EntitySpawnReason.REINFORCEMENT);
		if (g != null) {
			g.setPos(x, y, z);
			g.setArcher(archer);
			g.setAppeased(appeased);
			if (appeased) g.setPersistenceRequired();
			if (target != null && !appeased) g.provoke(target);
			level.addFreshEntity(g);
		}
	}
}

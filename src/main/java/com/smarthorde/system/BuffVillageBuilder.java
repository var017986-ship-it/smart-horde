package com.smarthorde.system;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.config.ModConfig;
import com.smarthorde.entity.BlackMerchantEntity;
import com.smarthorde.entity.HalfInfectedVillagerEntity;
import com.smarthorde.entity.meme.BuffVillagerEntity;
import com.smarthorde.registry.ModBlocks;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fortified "Gym Citadel" Village (Цитадель Жителей / Деревня-Качалка):
 * - Double cobblestone/blackstone wall with crenellations, parapet walkways & 4 corner watchtowers
 * - South & North gatehouses with raised iron-bar portcullises & campfire braziers
 * - Central "Арена-Качалка": wool boxing ring, alarm bell arch, anvil dumbbells, brewing stand & chest
 * - NW "Сарай Мясника": ready Limb Bench + chest with Butcher Knife & starter Mob Limbs
 * - NE "Кузница и Казармы": caged lava forge, blast furnaces, smoking chimney & armory loot chest
 * - SW "Карантинный Лазарет": clinic above + barred basement holding a rare Half-Infected Villager
 * - SE "Статуя Обсидианового Голема" + dark-alley Black Merchant stall
 * - W & E cottages + 8 regular Villagers, 1 Iron Golem, and 1 peaceful defender Buff Villager!
 */
public final class BuffVillageBuilder {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String STATE_FILE = "smarthorde_buff_villages.json";
	private static final Map<String, VillageState> STATES = new HashMap<>();

	private BuffVillageBuilder() {
	}

	private static class VillageState {
		Set<String> checkedCells = new HashSet<>();
		List<int[]> villages = new ArrayList<>(); // [x, y, z]
	}

	private static VillageState getState(ServerLevel level) {
		String key = level.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().toString();
		return STATES.computeIfAbsent(key, k -> loadState(level));
	}

	private static Path getStatePath(ServerLevel level) {
		return level.getServer().getWorldPath(LevelResource.DATA).resolve(STATE_FILE);
	}

	private static VillageState loadState(ServerLevel level) {
		Path path = getStatePath(level);
		if (Files.exists(path)) {
			try {
				String json = Files.readString(path);
				Type type = new TypeToken<VillageState>() {}.getType();
				VillageState loaded = GSON.fromJson(json, type);
				if (loaded != null) {
					if (loaded.checkedCells == null) loaded.checkedCells = new HashSet<>();
					if (loaded.villages == null) loaded.villages = new ArrayList<>();
					return loaded;
				}
			} catch (Exception e) {
				SmartHordeMod.LOGGER.warn("Failed to read buff village state, resetting.", e);
			}
		}
		return new VillageState();
	}

	private static void saveState(ServerLevel level, VillageState state) {
		try {
			Path path = getStatePath(level);
			Files.createDirectories(path.getParent());
			Files.writeString(path, GSON.toJson(state));
		} catch (IOException e) {
			SmartHordeMod.LOGGER.warn("Failed to save buff village state.", e);
		}
	}

	public static void tickNaturalGeneration(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD || !ModConfig.INSTANCE.enableBuffVillages) {
			return;
		}
		if (level.getGameTime() % 120 != 0) {
			return;
		}
		int grid = Math.max(320, ModConfig.INSTANCE.buffVillageGridSize);
		VillageState state = getState(level);

		for (ServerPlayer player : level.players()) {
			BlockPos ppos = player.blockPosition();
			var biome = level.getBiome(ppos);
			if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER)) {
				continue;
			}
			int cx = Math.floorDiv(ppos.getX(), grid);
			int cz = Math.floorDiv(ppos.getZ(), grid);
			String cellKey = cx + ":" + cz;
			if (state.checkedCells.contains(cellKey)) {
				continue;
			}

			RandomSource rng = RandomSource.create(level.getSeed() ^ (cx * 7199369123L) ^ (cz * 9824516531L) ^ 0x51A7BEEFL);
			state.checkedCells.add(cellKey);
			if (rng.nextDouble() > ModConfig.INSTANCE.buffVillageChance) {
				saveState(level, state);
				continue;
			}

			int tx = ppos.getX() + (int) Math.round(player.getLookAngle().x * 52.0);
			int tz = ppos.getZ() + (int) Math.round(player.getLookAngle().z * 52.0);
			var targetBiome = level.getBiome(new BlockPos(tx, level.getSeaLevel(), tz));
			int groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz);
			if (targetBiome.is(BiomeTags.IS_OCEAN) || targetBiome.is(BiomeTags.IS_RIVER) || groundY <= level.getSeaLevel() + 1) {
				state.checkedCells.remove(cellKey);
				continue;
			}
			boolean tooClose = false;
			for (int[] v : state.villages) {
				if (Math.hypot(v[0] - tx, v[2] - tz) < 200.0) {
					tooClose = true;
					break;
				}
			}
			if (tooClose) {
				continue;
			}

			BlockPos origin = new BlockPos(tx, groundY - 1, tz);
			buildCitadel(level, origin);
			state.villages.add(new int[]{origin.getX(), origin.getY(), origin.getZ()});
			saveState(level, state);
			break;
		}
	}

	public static void spawnCommandVillage(ServerLevel level, ServerPlayer player) {
		double fx = player.getLookAngle().x;
		double fz = player.getLookAngle().z;
		double len = Math.max(0.01, Math.hypot(fx, fz));
		int tx = player.blockPosition().getX() + (int) Math.round((fx / len) * 28.0);
		int tz = player.blockPosition().getZ() + (int) Math.round((fz / len) * 28.0);
		int groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz);
		BlockPos origin = new BlockPos(tx, Math.max(level.getSeaLevel(), groundY - 1), tz);

		buildCitadel(level, origin);
		VillageState state = getState(level);
		state.villages.add(new int[]{origin.getX(), origin.getY(), origin.getZ()});
		saveState(level, state);

		// Position player right outside the South Gate looking into the citadel
		player.teleportTo(level, origin.getX() + 0.5, origin.getY() + 1.0, origin.getZ() + 26.5, Set.of(), 180.0f, 8.0f, false);
		level.playSound(null, origin, SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 2.0f, 0.9f);
		player.sendSystemMessage(Component.literal(
				"§6[Smart Horde] Цитадель Жителей («Деревня-Качалка») построена в §f"
						+ origin.getX() + ", " + (origin.getY() + 1) + ", " + origin.getZ() + "§6!"));
	}

	public static void reportNearestVillage(ServerLevel level, ServerPlayer player) {
		VillageState state = getState(level);
		if (state.villages.isEmpty()) {
			player.sendSystemMessage(Component.literal("§7[Smart Horde] Цитадель Жителей ещё не сгенерирована рядом. Используй §f/smarthorde village §7или исследуй мир."));
			return;
		}
		int[] best = null;
		double bestDist = Double.MAX_VALUE;
		for (int[] v : state.villages) {
			double d = Math.hypot(v[0] - player.getX(), v[2] - player.getZ());
			if (d < bestDist) {
				bestDist = d;
				best = v;
			}
		}
		if (best != null) {
			player.sendSystemMessage(Component.literal(
					"§e[Smart Horde] Ближайшая Цитадель Жителей: §f"
							+ best[0] + ", " + (best[1] + 1) + ", " + best[2]
							+ " §7(~" + Math.round(bestDist) + " бл.)"));
		}
	}

	public static void buildCitadel(ServerLevel level, BlockPos origin) {
		// 1. Flatten terrain & solid courtyard foundation (45x45, radius 22)
		for (int dx = -22; dx <= 22; dx++) {
			for (int dz = -22; dz <= 22; dz++) {
				// Clear headspace inside compound
				for (int dy = 1; dy <= 15; dy++) {
					set(level, origin, dx, dy, dz, Blocks.AIR);
				}
				// Skirt foundation down so walls never float on slopes
				for (int dy = -1; dy >= -9; dy--) {
					BlockPos p = origin.offset(dx, dy, dz);
					BlockState cur = level.getBlockState(p);
					if (cur.isAir() || !cur.getFluidState().isEmpty() || dy == -1) {
						boolean edge = Math.abs(dx) >= 20 || Math.abs(dz) >= 20;
						level.setBlock(p, (edge ? Blocks.COBBLESTONE : Blocks.DIRT).defaultBlockState(), 3);
					} else {
						break;
					}
				}
				boolean crossRoad = Math.abs(dx) <= 2 || Math.abs(dz) <= 2;
				boolean ringRoad = Math.max(Math.abs(dx), Math.abs(dz)) >= 18 && Math.max(Math.abs(dx), Math.abs(dz)) <= 20;
				boolean border = Math.abs(dx) == 22 || Math.abs(dz) == 22;
				Block floor = border ? Blocks.COBBLESTONE
						: (crossRoad || ringRoad ? Blocks.COBBLESTONE : Blocks.GRASS_BLOCK);
				if ((crossRoad || ringRoad) && ((dx * 3 + dz * 7) & 7) == 0) {
					floor = Blocks.MOSSY_COBBLESTONE;
				}
				set(level, origin, dx, 0, dz, floor);
			}
		}

		// 2. Fortified double wall + parapet walkway + crenellations
		for (int i = -21; i <= 21; i++) {
			buildWallColumn(level, origin, i, -21, true);
			buildWallColumn(level, origin, i, 21, true);
			if (Math.abs(i) < 21) {
				buildWallColumn(level, origin, -21, i, false);
				buildWallColumn(level, origin, 21, i, false);
			}
		}
		// Inner wooden parapet walkways
		for (int i = -18; i <= 18; i++) {
			set(level, origin, i, 3, -20, Blocks.OAK_PLANKS);
			set(level, origin, i, 3, 20, Blocks.OAK_PLANKS);
			set(level, origin, -20, 3, i, Blocks.OAK_PLANKS);
			set(level, origin, 20, 3, i, Blocks.OAK_PLANKS);
		}
		// Ladders up to the parapet near each side center
		for (int dy = 1; dy <= 3; dy++) {
			setState(level, origin, -19, dy, 5, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
			setState(level, origin, 19, dy, -5, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST));
		}

		// 3. Four corner watchtowers
		buildWatchtower(level, origin, -20, -20);
		buildWatchtower(level, origin, 20, -20);
		buildWatchtower(level, origin, -20, 20);
		buildWatchtower(level, origin, 20, 20);

		// 4. South & North Gatehouses (open archway + raised iron-bar portcullis)
		buildGatehouse(level, origin, 21, Direction.SOUTH);
		buildGatehouse(level, origin, -21, Direction.NORTH);

		// 5. Center: "Арена-Качалка" (Gym Boxing Ring + Bell Arch + Dumbbells + Loot)
		buildGymArena(level, origin);

		// 6. NW Quadrant: "Сарай Мясника" (Butcher's Workshop + Limb Bench)
		buildButcherWorkshop(level, origin);

		// 7. NE Quadrant: "Кузница и Казармы" (Forge + Armory)
		buildArmoryForge(level, origin);

		// 8. SW Quadrant: "Карантинный Лазарет" (Clinic + barred basement with Half-Infected Villager)
		buildQuarantineClinic(level, origin);

		// 9. SE Quadrant: "Статуя Обсидианового Голема" & Black Merchant Stall
		buildGolemMonumentAndAlley(level, origin);

		// 10. Two cozy villager cottages (West & East sides)
		buildCottage(level, origin, -16, -2, Direction.EAST);
		buildCottage(level, origin, 12, -2, Direction.WEST);

		// 11. Street lanterns along main cross paths
		int[][] lamps = {{-4, -10}, {4, -10}, {-4, 10}, {4, 10}, {-10, -4}, {10, -4}, {-10, 4}, {10, 4}};
		for (int[] l : lamps) {
			set(level, origin, l[0], 1, l[1], Blocks.COBBLESTONE_WALL);
			set(level, origin, l[0], 2, l[1], Blocks.OAK_FENCE);
			set(level, origin, l[0], 3, l[1], Blocks.OAK_FENCE);
			set(level, origin, l[0], 4, l[1], Blocks.LANTERN);
		}

		// 12. Spawn persistent inhabitants!
		spawnInhabitants(level, origin);
	}

	private static void buildWallColumn(ServerLevel level, BlockPos origin, int dx, int dz, boolean northSouth) {
		boolean gateGap = northSouth && Math.abs(dx) <= 2;
		if (gateGap) {
			return;
		}
		boolean pillar = northSouth ? (Math.abs(dx) % 4 == 0) : (Math.abs(dz) % 4 == 0);
		set(level, origin, dx, 0, dz, Blocks.POLISHED_BLACKSTONE_BRICKS);
		for (int dy = 1; dy <= 4; dy++) {
			Block b = pillar ? Blocks.OAK_LOG
					: ((dx + dz + dy) % 5 == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE);
			set(level, origin, dx, dy, dz, b);
		}
		// Battlements / crenellations
		boolean merlon = ((dx + dz) & 1) == 0;
		set(level, origin, dx, 5, dz, merlon ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.AIR);
		// Outer buttress at base
		if (pillar) {
			int ox = dx + (dx == 21 ? 1 : (dx == -21 ? -1 : 0));
			int oz = dz + (dz == 21 ? 1 : (dz == -21 ? -1 : 0));
			set(level, origin, ox, 1, oz, Blocks.POLISHED_BLACKSTONE_BRICKS);
			set(level, origin, ox, 2, oz, Blocks.COBBLESTONE);
		}
	}

	private static void buildWatchtower(ServerLevel level, BlockPos origin, int cx, int cz) {
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
				boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
				for (int dy = 1; dy <= 8; dy++) {
					if (edge) {
						if (dy == 6 && !corner && (dx == 0 || dz == 0)) {
							set(level, origin, cx + dx, dy, cz + dz, Blocks.IRON_BARS);
						} else {
							Block b = corner ? Blocks.POLISHED_BLACKSTONE_BRICKS
									: (dy == 4 ? Blocks.DARK_OAK_LOG : Blocks.COBBLESTONE);
							set(level, origin, cx + dx, dy, cz + dz, b);
						}
					} else {
						set(level, origin, cx + dx, dy, cz + dz, (dy == 4 || dy == 8) ? Blocks.OAK_PLANKS : Blocks.AIR);
					}
				}
				// Roof overhang
				set(level, origin, cx + dx, 9, cz + dz, edge ? Blocks.DARK_OAK_PLANKS : Blocks.SPRUCE_PLANKS);
			}
		}
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				set(level, origin, cx + dx, 10, cz + dz, Blocks.DARK_OAK_PLANKS);
			}
		}
		set(level, origin, cx, 11, cz, Blocks.LANTERN);
		set(level, origin, cx, 7, cz, Blocks.LANTERN);
		setState(level, origin, cx, 1, cz, Blocks.LANTERN.defaultBlockState());
	}

	private static void buildGatehouse(ServerLevel level, BlockPos origin, int gz, Direction side) {
		int outer = gz + (side == Direction.SOUTH ? 1 : -1);
		for (int dx = -3; dx <= 3; dx++) {
			boolean pillar = Math.abs(dx) == 3;
			for (int dy = 1; dy <= 7; dy++) {
				if (pillar) {
					set(level, origin, dx, dy, gz, Blocks.POLISHED_BLACKSTONE_BRICKS);
					set(level, origin, dx, dy, outer, Blocks.DARK_OAK_LOG);
				} else if (dy == 4 || dy == 5) {
					set(level, origin, dx, dy, gz, Blocks.IRON_BARS);
					set(level, origin, dx, dy, outer, Blocks.AIR);
				} else if (dy >= 6) {
					set(level, origin, dx, dy, gz, Blocks.POLISHED_BLACKSTONE_BRICKS);
					set(level, origin, dx, dy, outer, Blocks.POLISHED_BLACKSTONE_BRICKS);
				} else {
					set(level, origin, dx, dy, gz, Blocks.AIR);
					set(level, origin, dx, dy, outer, Blocks.AIR);
				}
			}
		}
		// Lit campfire braziers flanking the gate entrance
		set(level, origin, -3, 1, outer + (side == Direction.SOUTH ? 1 : -1), Blocks.POLISHED_BLACKSTONE_BRICKS);
		set(level, origin, -3, 2, outer + (side == Direction.SOUTH ? 1 : -1), Blocks.CAMPFIRE);
		set(level, origin, 3, 1, outer + (side == Direction.SOUTH ? 1 : -1), Blocks.POLISHED_BLACKSTONE_BRICKS);
		set(level, origin, 3, 2, outer + (side == Direction.SOUTH ? 1 : -1), Blocks.CAMPFIRE);
		setState(level, origin, 0, 5, outer, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
	}

	private static void buildGymArena(ServerLevel level, BlockPos origin) {
		// Elevated boxing/gym ring platform (-5..5)
		for (int dx = -6; dx <= 6; dx++) {
			for (int dz = -6; dz <= 6; dz++) {
				boolean curb = Math.abs(dx) == 6 || Math.abs(dz) == 6;
				boolean ringEdge = Math.abs(dx) == 5 || Math.abs(dz) == 5;
				if (curb) {
					set(level, origin, dx, 0, dz, Blocks.POLISHED_ANDESITE);
				} else {
					Block mat = ringEdge ? Blocks.POLISHED_BLACKSTONE
							: (((dx + dz) & 1) == 0 ? Blocks.WOOL.red() : Blocks.WOOL.white());
					set(level, origin, dx, 0, dz, mat);
				}
			}
		}
		// Ring corner posts + chains as ropes
		int[][] corners = {{-5, -5}, {5, -5}, {-5, 5}, {5, 5}};
		for (int[] c : corners) {
			set(level, origin, c[0], 1, c[1], Blocks.POLISHED_BLACKSTONE_BRICKS);
			set(level, origin, c[0], 2, c[1], Blocks.OAK_FENCE);
			set(level, origin, c[0], 3, c[1], Blocks.LANTERN);
		}
		for (int i = -4; i <= 4; i++) {
			if (Math.abs(i) <= 1) continue; // Walk-in openings at all 4 sides
			set(level, origin, i, 2, -5, Blocks.IRON_CHAIN);
			set(level, origin, i, 2, 5, Blocks.IRON_CHAIN);
			set(level, origin, -5, 2, i, Blocks.IRON_CHAIN);
			set(level, origin, 5, 2, i, Blocks.IRON_CHAIN);
		}
		// Overhead alarm-bell timber arch
		for (int dy = 1; dy <= 6; dy++) {
			set(level, origin, -5, dy, 0, Blocks.DARK_OAK_LOG);
			set(level, origin, 5, dy, 0, Blocks.DARK_OAK_LOG);
		}
		for (int dx = -5; dx <= 5; dx++) {
			set(level, origin, dx, 6, 0, Blocks.DARK_OAK_PLANKS);
		}
		set(level, origin, 0, 7, 0, Blocks.BELL);
		setState(level, origin, -3, 5, 0, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		setState(level, origin, 3, 5, 0, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));

		// Barbell & dumbbell racks (Anvils + Iron Bars)
		set(level, origin, -4, 1, -4, Blocks.ANVIL);
		set(level, origin, -3, 1, -4, Blocks.IRON_BARS);
		set(level, origin, -2, 1, -4, Blocks.ANVIL);
		set(level, origin, 2, 1, -4, Blocks.ANVIL);
		set(level, origin, 3, 1, -4, Blocks.IRON_BARS);
		set(level, origin, 4, 1, -4, Blocks.ANVIL);

		// Protein bar counter + brewing stand
		set(level, origin, -1, 1, 4, Blocks.OAK_PLANKS);
		set(level, origin, 0, 1, 4, Blocks.BREWING_STAND);
		set(level, origin, 1, 1, 4, Blocks.OAK_PLANKS);

		// Center gym supply chest
		BlockPos chestPos = origin.offset(0, 1, -4);
		level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
		if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
			chest.setItem(0, new ItemStack(Items.EMERALD, 16));
			chest.setItem(1, new ItemStack(Items.GOLDEN_APPLE, 4));
			chest.setItem(2, new ItemStack(Items.COOKED_BEEF, 32));
			chest.setItem(3, new ItemStack(Items.IRON_INGOT, 24));
			chest.setItem(4, new ItemStack(Items.BLAZE_POWDER, 6));
			chest.setItem(5, new ItemStack(Items.GLASS_BOTTLE, 9));
			chest.setChanged();
		}
	}

	private static void buildButcherWorkshop(ServerLevel level, BlockPos origin) {
		int x0 = -16, x1 = -8, z0 = -16, z1 = -9;
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				set(level, origin, x, 0, z, Blocks.STONE_BRICKS);
				boolean edge = x == x0 || x == x1 || z == z0 || z == z1;
				boolean corner = (x == x0 || x == x1) && (z == z0 || z == z1);
				for (int dy = 1; dy <= 4; dy++) {
					if (edge) {
						if (z == z1 && x == -12 && dy <= 2) {
							set(level, origin, x, dy, z, Blocks.AIR); // Entrance facing courtyard
						} else if (!corner && dy == 2 && (x == -10 || x == -14) && z == z1) {
							set(level, origin, x, dy, z, Blocks.GLASS);
						} else {
							set(level, origin, x, dy, z, corner ? Blocks.DARK_OAK_LOG : Blocks.SPRUCE_PLANKS);
						}
					}
				}
				set(level, origin, x, 5, z, Blocks.DARK_OAK_PLANKS);
			}
		}
		placeDoor(level, origin.offset(-12, 1, z1), Direction.SOUTH);
		// Ready-to-use Butcher Assembly Bench!
		set(level, origin, -12, 1, -12, ModBlocks.LIMB_BENCH);
		set(level, origin, -10, 1, -14, Blocks.CAULDRON);
		set(level, origin, -14, 1, -14, Blocks.SMITHING_TABLE);
		set(level, origin, -10, 3, -12, Blocks.IRON_BARS);
		setState(level, origin, -12, 4, -12, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));

		// Starter butcher chest (discovers the Mech organically without chat spoilers!)
		BlockPos chestPos = origin.offset(-14, 1, -11);
		level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
		if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
			chest.setItem(0, new ItemStack(ModItems.BUTCHER_KNIFE));
			chest.setItem(1, new ItemStack(ModItems.MOB_LIMB, 14));
			chest.setItem(2, new ItemStack(Items.ROTTEN_FLESH, 16));
			chest.setItem(3, new ItemStack(Items.BONE, 8));
			chest.setChanged();
		}
	}

	private static void buildArmoryForge(ServerLevel level, BlockPos origin) {
		int x0 = 8, x1 = 16, z0 = -16, z1 = -9;
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				set(level, origin, x, 0, z, Blocks.POLISHED_BLACKSTONE_BRICKS);
				boolean edge = x == x0 || x == x1 || z == z0 || z == z1;
				boolean corner = (x == x0 || x == x1) && (z == z0 || z == z1);
				for (int dy = 1; dy <= 4; dy++) {
					if (edge) {
						if (z == z1 && x == 12 && dy <= 2) {
							set(level, origin, x, dy, z, Blocks.AIR);
						} else if (!corner && dy == 2 && x == 10 && z == z1) {
							set(level, origin, x, dy, z, Blocks.IRON_BARS);
						} else {
							set(level, origin, x, dy, z, corner ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.COBBLESTONE);
						}
					}
				}
				set(level, origin, x, 5, z, Blocks.COBBLESTONE);
			}
		}
		// Forge lava pit & smoking chimney
		set(level, origin, 14, 1, -14, Blocks.LAVA);
		set(level, origin, 13, 1, -14, Blocks.IRON_BARS);
		set(level, origin, 14, 1, -13, Blocks.IRON_BARS);
		set(level, origin, 15, 6, -15, Blocks.COBBLESTONE);
		set(level, origin, 15, 7, -15, Blocks.CAMPFIRE);

		set(level, origin, 10, 1, -14, Blocks.BLAST_FURNACE);
		set(level, origin, 11, 1, -14, Blocks.BLAST_FURNACE);
		set(level, origin, 12, 1, -14, Blocks.ANVIL);
		set(level, origin, 10, 1, -11, Blocks.GRINDSTONE);
		set(level, origin, 14, 1, -11, Blocks.STONECUTTER);
		setState(level, origin, 12, 4, -12, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));

		// Armory chest
		BlockPos chestPos = origin.offset(12, 1, -12);
		level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
		if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
			chest.setItem(0, new ItemStack(Items.IRON_HELMET));
			chest.setItem(1, new ItemStack(Items.IRON_CHESTPLATE));
			chest.setItem(2, new ItemStack(Items.SHIELD));
			chest.setItem(3, new ItemStack(Items.IRON_SWORD));
			chest.setItem(4, new ItemStack(ModItems.GUNPOWDER_GRENADE, 8));
			chest.setItem(5, new ItemStack(Items.DIAMOND, 4));
			chest.setItem(6, new ItemStack(Items.IRON_INGOT, 16));
			chest.setItem(7, new ItemStack(Items.ARROW, 32));
			chest.setChanged();
		}
	}

	private static void buildQuarantineClinic(ServerLevel level, BlockPos origin) {
		int x0 = -16, x1 = -8, z0 = 8, z1 = 15;
		// Basement quarantine cell (dy = -4..0)
		for (int x = -15; x <= -9; x++) {
			for (int z = 9; z <= 14; z++) {
				set(level, origin, x, -4, z, Blocks.DEEPSLATE_TILES);
				for (int dy = -3; dy <= -1; dy++) {
					boolean wall = x == -15 || x == -9 || z == 9 || z == 14;
					set(level, origin, x, dy, z, wall ? Blocks.STONE_BRICKS : Blocks.AIR);
				}
			}
		}
		// Iron bar partition inside basement (sealed so the Half-Infected Villager stays quarantined!)
		for (int x = -14; x <= -10; x++) {
			for (int dy = -3; dy <= -1; dy++) {
				set(level, origin, x, dy, 12, Blocks.IRON_BARS);
			}
		}
		setState(level, origin, -12, -1, 10, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));

		// Upper clinic building
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				set(level, origin, x, 0, z, Blocks.CALCITE);
				boolean edge = x == x0 || x == x1 || z == z0 || z == z1;
				boolean corner = (x == x0 || x == x1) && (z == z0 || z == z1);
				for (int dy = 1; dy <= 4; dy++) {
					if (edge) {
						if (z == z0 && x == -12 && dy <= 2) {
							set(level, origin, x, dy, z, Blocks.AIR);
						} else if (!corner && dy == 2 && (x == -10 || x == -14) && z == z0) {
							set(level, origin, x, dy, z, Blocks.GLASS);
						} else {
							set(level, origin, x, dy, z, corner ? Blocks.STONE_BRICKS : Blocks.CONCRETE.white());
						}
					}
				}
				set(level, origin, x, 5, z, Blocks.STONE_BRICKS);
			}
		}
		placeDoor(level, origin.offset(-12, 1, z0), Direction.NORTH);
		// Open hatch shaft + ladder down into quarantine cell
		for (int dy = -3; dy <= 0; dy++) {
			set(level, origin, -10, dy, 10, Blocks.AIR);
			setState(level, origin, -10, dy, 10, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST));
		}
		setState(level, origin, -12, 4, 11, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));

		BlockPos chestPos = origin.offset(-14, 1, 13);
		level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
		if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
			chest.setItem(0, new ItemStack(Items.GOLDEN_APPLE, 2));
			chest.setItem(1, new ItemStack(Items.MILK_BUCKET, 1));
			chest.setItem(2, new ItemStack(Items.PAPER, 4));
			chest.setItem(3, new ItemStack(Items.BONE, 8));
			chest.setChanged();
		}
	}

	private static void buildGolemMonumentAndAlley(ServerLevel level, BlockPos origin) {
		// Tiered Obsidian pedestal at (13, 0, 12)
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				set(level, origin, 13 + dx, 1, 12 + dz,
						(Math.abs(dx) == 2 && Math.abs(dz) == 2) ? Blocks.CRYING_OBSIDIAN : Blocks.POLISHED_BLACKSTONE_BRICKS);
			}
		}
		set(level, origin, 11, 2, 10, Blocks.SOUL_LANTERN);
		set(level, origin, 15, 2, 10, Blocks.SOUL_LANTERN);
		set(level, origin, 11, 2, 14, Blocks.SOUL_LANTERN);
		set(level, origin, 15, 2, 14, Blocks.SOUL_LANTERN);

		// 5-block tall blocky Obsidian Mega-Golem statue!
		set(level, origin, 12, 2, 12, Blocks.OBSIDIAN); // Left leg
		set(level, origin, 14, 2, 12, Blocks.OBSIDIAN); // Right leg
		set(level, origin, 12, 3, 12, Blocks.OBSIDIAN);
		set(level, origin, 14, 3, 12, Blocks.OBSIDIAN);
		set(level, origin, 12, 4, 12, Blocks.OBSIDIAN); // Torso
		set(level, origin, 13, 4, 12, Blocks.IRON_BLOCK); // Reactor core
		set(level, origin, 14, 4, 12, Blocks.OBSIDIAN);
		set(level, origin, 11, 4, 12, Blocks.CRYING_OBSIDIAN); // Shoulders / arms
		set(level, origin, 15, 4, 12, Blocks.CRYING_OBSIDIAN);
		set(level, origin, 11, 3, 12, Blocks.OBSIDIAN);
		set(level, origin, 15, 3, 12, Blocks.OBSIDIAN);
		set(level, origin, 12, 5, 12, Blocks.OBSIDIAN);
		set(level, origin, 13, 5, 12, Blocks.OBSIDIAN);
		set(level, origin, 14, 5, 12, Blocks.OBSIDIAN);
		set(level, origin, 13, 6, 12, Blocks.REDSTONE_BLOCK); // Glowing angry eyes/head

		// Shadowy Black Merchant alley stall beside the statue (7..10, 12..16)
		for (int x = 7; x <= 10; x++) {
			for (int z = 13; z <= 16; z++) {
				set(level, origin, x, 0, z, Blocks.COBBLESTONE);
				set(level, origin, x, 3, z, Blocks.CONCRETE.black());
			}
		}
		for (int dy = 1; dy <= 2; dy++) {
			set(level, origin, 7, dy, 13, Blocks.DARK_OAK_FENCE);
			set(level, origin, 10, dy, 13, Blocks.DARK_OAK_FENCE);
			set(level, origin, 7, dy, 16, Blocks.DARK_OAK_LOG);
			set(level, origin, 10, dy, 16, Blocks.DARK_OAK_LOG);
		}
		set(level, origin, 8, 1, 13, Blocks.OAK_PLANKS);
		set(level, origin, 9, 1, 13, Blocks.OAK_PLANKS);
		set(level, origin, 7, 4, 13, Blocks.SOUL_LANTERN);
	}

	private static void buildCottage(ServerLevel level, BlockPos origin, int x0, int z0, Direction doorSide) {
		int x1 = x0 + 4, z1 = z0 + 5;
		int doorX = (doorSide == Direction.EAST) ? x1 : x0;
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				set(level, origin, x, 0, z, Blocks.OAK_PLANKS);
				boolean edge = x == x0 || x == x1 || z == z0 || z == z1;
				boolean corner = (x == x0 || x == x1) && (z == z0 || z == z1);
				for (int dy = 1; dy <= 3; dy++) {
					if (edge) {
						if (x == doorX && z == z0 + 2 && dy <= 2) {
							set(level, origin, x, dy, z, Blocks.AIR);
						} else if (!corner && dy == 2 && (z == z0 || z == z1) && x == x0 + 2) {
							set(level, origin, x, dy, z, Blocks.GLASS);
						} else {
							set(level, origin, x, dy, z, corner ? Blocks.OAK_LOG : Blocks.OAK_PLANKS);
						}
					}
				}
				set(level, origin, x, 4, z, Blocks.SPRUCE_PLANKS);
			}
		}
		placeDoor(level, origin.offset(doorX, 1, z0 + 2), doorSide);
		set(level, origin, x0 + 2, 1, z0 + 1, Blocks.BOOKSHELF);
		set(level, origin, x0 + 2, 1, z1 - 1, Blocks.CRAFTING_TABLE);
		setState(level, origin, x0 + 2, 3, z0 + 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
	}

	private static void spawnInhabitants(ServerLevel level, BlockPos origin) {
		// 1 peaceful Buff Villager defender patrolling the central Gym Arena!
		BuffVillagerEntity buff = ModEntities.BUFF_VILLAGER.create(level, EntitySpawnReason.STRUCTURE);
		if (buff != null) {
			buff.setPos(origin.getX() + 0.5, origin.getY() + 1.0, origin.getZ() + 0.5);
			buff.setAppeased(true);
			buff.setPersistenceRequired();
			level.addFreshEntity(buff);
		}
		// 1 regular Iron Golem guarding the South Gate inside
		IronGolem golem = EntityTypes.IRON_GOLEM.create(level, EntitySpawnReason.STRUCTURE);
		if (golem != null) {
			golem.setPos(origin.getX() + 0.5, origin.getY() + 1.0, origin.getZ() + 15.5);
			golem.setPersistenceRequired();
			level.addFreshEntity(golem);
		}
		// 8 regular Villagers scattered through ring, forge & cottages
		int[][] spots = {
				{-3, 1, 2}, {3, 1, 2}, {-3, 1, -2}, {3, 1, -2},
				{12, 1, -11}, {13, 1, -12},
				{-14, 1, 1}, {14, 1, 1}
		};
		for (int[] s : spots) {
			Villager v = EntityTypes.VILLAGER.create(level, EntitySpawnReason.STRUCTURE);
			if (v != null) {
				v.setPos(origin.getX() + s[0] + 0.5, origin.getY() + s[1], origin.getZ() + s[2] + 0.5);
				v.setPersistenceRequired();
				level.addFreshEntity(v);
			}
		}
		// 1 rare Half-Infected Villager inside the barred quarantine basement
		HalfInfectedVillagerEntity half = ModEntities.HALF_INFECTED_VILLAGER.create(level, EntitySpawnReason.STRUCTURE);
		if (half != null) {
			half.setPos(origin.getX() - 12.5, origin.getY() - 3.0, origin.getZ() + 13.5);
			half.setPersistenceRequired();
			level.addFreshEntity(half);
		}
		// 1 Black Merchant tucked inside the dark-alley stall
		BlackMerchantEntity merchant = ModEntities.BLACK_MERCHANT.create(level, EntitySpawnReason.STRUCTURE);
		if (merchant != null) {
			merchant.setPos(origin.getX() + 8.5, origin.getY() + 1.0, origin.getZ() + 14.5);
			merchant.setPersistenceRequired();
			level.addFreshEntity(merchant);
		}
	}

	private static void placeDoor(ServerLevel level, BlockPos bottom, Direction facing) {
		BlockState lower = Blocks.OAK_DOOR.defaultBlockState()
				.setValue(DoorBlock.FACING, facing)
				.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER);
		BlockState upper = Blocks.OAK_DOOR.defaultBlockState()
				.setValue(DoorBlock.FACING, facing)
				.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
		level.setBlock(bottom, lower, 3);
		level.setBlock(bottom.above(), upper, 3);
	}

	private static void set(ServerLevel level, BlockPos origin, int dx, int dy, int dz, Block block) {
		level.setBlock(origin.offset(dx, dy, dz), block.defaultBlockState(), 3);
	}

	private static void setState(ServerLevel level, BlockPos origin, int dx, int dy, int dz, BlockState state) {
		level.setBlock(origin.offset(dx, dy, dz), state, 3);
	}
}

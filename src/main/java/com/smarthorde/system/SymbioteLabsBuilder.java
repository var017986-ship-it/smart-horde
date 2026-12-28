package com.smarthorde.system;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.AutoTurretEntity;
import com.smarthorde.entity.SymbioteEntity;
import com.smarthorde.entity.TurretDroneEntity;
import com.smarthorde.entity.meme.VillageGuardEntity;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EndRodBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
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
 * Generates 5 unique, grounded Symbiote Laboratories & Ritual Dungeons:
 * - LAB_LIFE (25x10x25): Бункер «Life Foundation» — cryo-pods, central incubator, sealed boss vault
 * - LAB_RAVENCROFT (21x9x21): Био-тюрьма «Рейвенкрофт» — barred cells, shattered Carnage cell, observation lab
 * - LAB_FEAST (19x8x19): Стерильный комплекс «FEAST» — clean quartz dome, water channels, serums & defenders
 * - LAB_SECTOR_X (23x9x23): Кибер-лаба «Сектор-X» — observer server racks, amethyst nodes, turrets & Mega-Scorn
 * - LAB_ABYSS (27x14x27): Гнездо Живой Бездны — curved spiral obsidian/crimson ribs & Altar of Knull (Lodestone)
 */
public final class SymbioteLabsBuilder {
	public static final int LAB_LIFE = 0;       // Бункер «Life Foundation»
	public static final int LAB_RAVENCROFT = 1; // Био-тюрьма «Рейвенкрофт»
	public static final int LAB_FEAST = 2;      // Стерильный комплекс «FEAST»
	public static final int LAB_SECTOR_X = 3;   // Кибер-лаба «Сектор-X»
	public static final int LAB_ABYSS = 4;      // Гнездо Живой Бездны

	private static final int LAB_COUNT = 5;
	private static final int NATURAL_CHECK_INTERVAL = 1200;
	private static final int NATURAL_GRID_SIZE = 384;
	private static final double MIN_DIST_FROM_SPAWN = 360.0;
	private static final double MIN_DIST_BETWEEN_LABS = 420.0;
	private static final double NATURAL_CELL_CHANCE = 0.25;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String STATE_FILE = "smarthorde_labs.json";
	private static final Map<String, LabState> STATES = new HashMap<>();

	private SymbioteLabsBuilder() {
	}

	private static class LabState {
		Set<String> checkedCells = new HashSet<>();
		Set<Integer> generatedTypes = new HashSet<>();
		Set<Integer> hintedTypes = new HashSet<>();
		List<int[]> placedLabs = new ArrayList<>(); // [x, y, z, labType]
	}

	public static void clear() {
		STATES.clear();
	}

	private static LabState getState(ServerLevel sl) {
		String key = sl.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().toString();
		return STATES.computeIfAbsent(key, k -> loadState(sl));
	}

	private static Path getStatePath(ServerLevel sl) {
		return sl.getServer().getWorldPath(LevelResource.DATA).resolve(STATE_FILE);
	}

	private static LabState loadState(ServerLevel sl) {
		Path path = getStatePath(sl);
		if (Files.exists(path)) {
			try {
				String json = Files.readString(path);
				Type type = new TypeToken<LabState>() {}.getType();
				LabState loaded = GSON.fromJson(json, type);
				if (loaded != null) {
					if (loaded.checkedCells == null) loaded.checkedCells = new HashSet<>();
					if (loaded.generatedTypes == null) loaded.generatedTypes = new HashSet<>();
					if (loaded.hintedTypes == null) loaded.hintedTypes = new HashSet<>();
					if (loaded.placedLabs == null) loaded.placedLabs = new ArrayList<>();
					return loaded;
				}
			} catch (Exception e) {
				SmartHordeMod.LOGGER.warn("Failed to read symbiote labs state, resetting.", e);
			}
		}
		return new LabState();
	}

	private static void saveState(ServerLevel sl, LabState state) {
		try {
			Path path = getStatePath(sl);
			Files.createDirectories(path.getParent());
			Files.writeString(path, GSON.toJson(state));
		} catch (IOException e) {
			SmartHordeMod.LOGGER.warn("Failed to save symbiote labs state.", e);
		}
	}

	/**
	 * Checks rare once-per-world natural generation near exploring Overworld players.
	 * Enforces loaded chunks, >=360 blocks from spawn, >=420 blocks between labs, and zero chat spoilers.
	 */
	public static void tickNaturalGeneration(ServerLevel sl) {
		if (sl == null || sl.dimension() != Level.OVERWORLD) {
			return;
		}
		if (sl.getGameTime() % NATURAL_CHECK_INTERVAL != 0) {
			return;
		}

		LabState state = getState(sl);
		if (state.generatedTypes.size() >= LAB_COUNT) {
			return;
		}

		BlockPos spawn = sl.getRespawnData().pos();
		int seaY = sl.getSeaLevel();

		for (ServerPlayer player : sl.players()) {
			if (player.isSpectator()) {
				continue;
			}
			BlockPos ppos = player.blockPosition();
			if (!sl.isLoaded(ppos)) {
				continue;
			}
			if (Math.hypot(ppos.getX() - spawn.getX(), ppos.getZ() - spawn.getZ()) < MIN_DIST_FROM_SPAWN) {
				continue;
			}

			int cx = Math.floorDiv(ppos.getX(), NATURAL_GRID_SIZE);
			int cz = Math.floorDiv(ppos.getZ(), NATURAL_GRID_SIZE);
			String cellKey = cx + ":" + cz;
			if (state.checkedCells.contains(cellKey)) {
				continue;
			}

			double lookX = player.getLookAngle().x;
			double lookZ = player.getLookAngle().z;
			double lookLen = Math.max(0.01, Math.hypot(lookX, lookZ));
			int tx = ppos.getX() + (int) Math.round((lookX / lookLen) * 56.0);
			int tz = ppos.getZ() + (int) Math.round((lookZ / lookLen) * 56.0);

			if (Math.hypot(tx - spawn.getX(), tz - spawn.getZ()) < MIN_DIST_FROM_SPAWN) {
				continue;
			}
			if (isTooCloseToOtherLab(state, tx, tz)) {
				state.checkedCells.add(cellKey);
				saveState(sl, state);
				continue;
			}

			BlockPos sample = new BlockPos(tx, seaY, tz);
			if (!isAreaLoaded(sl, sample, 15, 15)) {
				continue; // retry once player moves / chunks finish loading
			}

			var biome = sl.getBiome(sample);
			if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_BEACH)) {
				continue;
			}

			int groundY = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz);
			if (groundY <= seaY || groundY + 18 >= sl.getMaxY() || groundY - 12 <= sl.getMinY()) {
				continue;
			}

			RandomSource rng = RandomSource.create(sl.getSeed() ^ (cx * 6129484723L) ^ (cz * 8349279129L) ^ 0x57B107E5L);
			state.checkedCells.add(cellKey);
			if (rng.nextDouble() > NATURAL_CELL_CHANCE) {
				saveState(sl, state);
				continue;
			}

			int labType = pickFittingLab(biome, state, rng);
			if (labType < 0) {
				saveState(sl, state);
				continue;
			}

			BlockPos origin = new BlockPos(tx, groundY - 1, tz);
			if (buildLabInternal(sl, origin, labType, false)) {
				state.generatedTypes.add(labType);
				state.placedLabs.add(new int[]{origin.getX(), origin.getY(), origin.getZ(), labType});
				saveState(sl, state);
				SmartHordeMod.LOGGER.info("Generated natural Symbiote Lab #{} at {}, {}, {}",
						labType, origin.getX(), origin.getY(), origin.getZ());
				break;
			}
		}
	}

	/**
	 * Immediately builds the requested lab centered at origin (origin.getY() is the main floor level).
	 * Returns true if built, false on invalid labType or out-of-bounds height.
	 */
	public static boolean buildLab(ServerLevel sl, BlockPos origin, int labType) {
		if (!buildLabInternal(sl, origin, labType, true)) {
			return false;
		}
		LabState state = getState(sl);
		state.placedLabs.add(new int[]{origin.getX(), origin.getY(), origin.getZ(), labType});
		saveState(sl, state);
		return true;
	}

	private static boolean buildLabInternal(ServerLevel sl, BlockPos origin, int labType, boolean announceHintOnFirstCommand) {
		if (sl == null || origin == null || labType < LAB_LIFE || labType > LAB_ABYSS) {
			return false;
		}
		if (origin.getY() - 10 <= sl.getMinY() || origin.getY() + 16 >= sl.getMaxY()) {
			return false;
		}

		switch (labType) {
			case LAB_LIFE -> buildLifeFoundation(sl, origin);
			case LAB_RAVENCROFT -> buildRavencroft(sl, origin);
			case LAB_FEAST -> buildFeastComplex(sl, origin);
			case LAB_SECTOR_X -> buildSectorX(sl, origin);
			case LAB_ABYSS -> buildAbyssNest(sl, origin);
			default -> {
				return false;
			}
		}

		if (announceHintOnFirstCommand) {
			LabState state = getState(sl);
			if (state.hintedTypes.add(labType)) {
				String hint = switch (labType) {
					case LAB_LIFE -> "§b[Smart Horde] §7За толстыми стёклами слышен скрежет — резервуары нарушены, а в глубине гудит запечатанный шлюз...";
					case LAB_RAVENCROFT -> "§4[Smart Horde] §7В коридорах старого изолятора пахнет железом. Центральная камера вскрыта изнутри...";
					case LAB_FEAST -> "§f[Smart Horde] §7Стерильный купол держит заражение снаружи. Внутри хранятся сыворотки и звон спасения...";
					case LAB_SECTOR_X -> "§d[Smart Horde] §7Серверные узлы гудят фиолетовым током. Автоматика периметра всё ещё активна...";
					case LAB_ABYSS -> "§5[Smart Horde] §7Живой камень пульсирует вокруг древнего магнетита. Алтарь ждёт печати Бездны...";
					default -> null;
				};
				if (hint != null) {
					double radiusSq = 96.0 * 96.0;
					for (ServerPlayer player : sl.players()) {
						if (player.distanceToSqr(origin.getX() + 0.5, origin.getY() + 1.0, origin.getZ() + 0.5) <= radiusSq) {
							player.sendSystemMessage(Component.literal(hint));
						}
					}
				}
				sl.playSound(null, origin, SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 1.4f, 0.7f);
			}
		}
		return true;
	}

	private static boolean isTooCloseToOtherLab(LabState state, int x, int z) {
		for (int[] lab : state.placedLabs) {
			if (Math.hypot(lab[0] - x, lab[2] - z) < MIN_DIST_BETWEEN_LABS) {
				return true;
			}
		}
		return false;
	}

	private static int pickFittingLab(net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome, LabState state, RandomSource rng) {
		List<Integer> candidates = new ArrayList<>();
		if (!state.generatedTypes.contains(LAB_LIFE)
				&& (biome.is(Biomes.PLAINS) || biome.is(Biomes.SUNFLOWER_PLAINS) || biome.is(BiomeTags.IS_FOREST)
				|| biome.is(BiomeTags.IS_SAVANNA) || biome.is(BiomeTags.IS_HILL))) {
			candidates.add(LAB_LIFE);
		}
		if (!state.generatedTypes.contains(LAB_RAVENCROFT)
				&& (biome.is(Biomes.DARK_FOREST) || biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP)
				|| biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_HILL))) {
			candidates.add(LAB_RAVENCROFT);
		}
		if (!state.generatedTypes.contains(LAB_FEAST)
				&& (biome.is(Biomes.PLAINS) || biome.is(Biomes.SUNFLOWER_PLAINS) || biome.is(Biomes.BIRCH_FOREST)
				|| biome.is(Biomes.FLOWER_FOREST) || biome.is(BiomeTags.IS_FOREST))) {
			candidates.add(LAB_FEAST);
		}
		if (!state.generatedTypes.contains(LAB_SECTOR_X)
				&& (biome.is(Biomes.DESERT) || biome.is(BiomeTags.IS_BADLANDS) || biome.is(BiomeTags.IS_SAVANNA)
				|| biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(BiomeTags.IS_TAIGA) || biome.is(Biomes.PLAINS))) {
			candidates.add(LAB_SECTOR_X);
		}
		if (!state.generatedTypes.contains(LAB_ABYSS)
				&& (biome.is(BiomeTags.IS_BADLANDS) || biome.is(Biomes.SWAMP) || biome.is(Biomes.DARK_FOREST)
				|| biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(BiomeTags.IS_TAIGA) || biome.is(Biomes.DESERT))) {
			candidates.add(LAB_ABYSS);
		}
		if (candidates.isEmpty()) {
			return -1;
		}
		return candidates.get(rng.nextInt(candidates.size()));
	}

	// =========================================================================
	// 1. LAB_LIFE — Бункер «Life Foundation» (25x10x25: dx -12..12, dz -12..12, dy 0..9)
	// =========================================================================
	private static void buildLifeFoundation(ServerLevel sl, BlockPos origin) {
		RandomSource rng = RandomSource.create(origin.asLong() ^ 0x11FE001L);
		clearHeadspace(sl, origin, 13, 13, 12);
		fillFoundation(sl, origin, 12, 12, 4, 8, Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES);

		// Base floor (dy = 0)
		for (int dx = -12; dx <= 12; dx++) {
			for (int dz = -12; dz <= 12; dz++) {
				boolean border = Math.abs(dx) == 12 || Math.abs(dz) == 12;
				boolean inVault = dz <= -5;
				Block floor;
				if (border) {
					floor = Blocks.POLISHED_DEEPSLATE;
				} else if (inVault) {
					floor = ((dx + dz) & 3) == 0 ? Blocks.SCULK : Blocks.DEEPSLATE_TILES;
				} else if (Math.abs(dx) <= 1 && dz >= 0) {
					floor = (dz % 2 == 0) ? Blocks.SMOOTH_QUARTZ : Blocks.CONCRETE.lightGray();
				} else if (Math.abs(dx) == 2 && dz >= 1 && dz <= 10) {
					floor = Blocks.CONCRETE.red(); // hazard lane marking
				} else {
					floor = ((dx + dz) & 1) == 0 ? Blocks.CONCRETE.white() : Blocks.QUARTZ_BLOCK;
				}
				set(sl, origin, dx, 0, dz, floor);
			}
		}

		// Exterior walls (dy = 1..7)
		for (int dx = -12; dx <= 12; dx++) {
			for (int dz = -12; dz <= 12; dz++) {
				boolean edge = Math.abs(dx) == 12 || Math.abs(dz) == 12;
				if (!edge) continue;
				boolean inVault = dz <= -5;
				boolean corner = Math.abs(dx) == 12 && Math.abs(dz) == 12;
				boolean rib = (Math.abs(dx) % 4 == 0 && Math.abs(dz) == 12) || (Math.abs(dz) % 4 == 0 && Math.abs(dx) == 12);
				for (int dy = 1; dy <= 7; dy++) {
					if (inVault) {
						Block b = (corner || dy == 1 || dy == 7) ? Blocks.REINFORCED_DEEPSLATE : Blocks.POLISHED_DEEPSLATE;
						set(sl, origin, dx, dy, dz, b);
					} else if (dz == 12 && Math.abs(dx) <= 2 && dy <= 4) {
						// Entrance vestibule frame carved below
						set(sl, origin, dx, dy, dz, dy == 4 ? Blocks.POLISHED_DEEPSLATE : Blocks.AIR);
					} else if (Math.abs(dx) == 12 && !rib && dy >= 2 && dy <= 4 && dz >= 0 && dz <= 9) {
						set(sl, origin, dx, dy, dz, (dy == 3) ? Blocks.STAINED_GLASS.cyan() : Blocks.CONCRETE.lightGray());
					} else if (corner || rib) {
						set(sl, origin, dx, dy, dz, dy == 1 ? Blocks.POLISHED_DEEPSLATE : Blocks.QUARTZ_PILLAR);
					} else if (dy == 1) {
						set(sl, origin, dx, dy, dz, Blocks.POLISHED_DEEPSLATE);
					} else if (dy == 5) {
						set(sl, origin, dx, dy, dz, Blocks.CONCRETE.cyan());
					} else {
						set(sl, origin, dx, dy, dz, Blocks.CONCRETE.white());
					}
				}
			}
		}

		// Sleek glass-skylight roof (dy = 7..9)
		for (int dx = -12; dx <= 12; dx++) {
			for (int dz = -12; dz <= 12; dz++) {
				if (dz <= -5) {
					// Heavy reinforced vault bunker cap
					set(sl, origin, dx, 7, dz, Blocks.POLISHED_DEEPSLATE);
					if (Math.abs(dx) <= 11 && dz <= -6 && dz >= -11) {
						set(sl, origin, dx, 8, dz, (Math.abs(dx) == 11 || dz == -6 || dz == -11)
								? Blocks.REINFORCED_DEEPSLATE : Blocks.DEEPSLATE_TILES);
					}
				} else {
					boolean rim = Math.abs(dx) == 12 || dz == 12;
					boolean beam = Math.abs(dx) == 6 || dz == -4 || dz == 3 || dz == 8;
					if (rim || beam) {
						set(sl, origin, dx, 7, dz, Blocks.SMOOTH_QUARTZ);
					} else if (Math.abs(dx) <= 5) {
						// Raised central cyan/clear skylight barrel
						set(sl, origin, dx, 7, dz, Blocks.AIR);
						int roofY = Math.abs(dx) <= 2 ? 9 : 8;
						Block glass = (Math.abs(dx) == 2 || dz % 3 == 0) ? Blocks.STAINED_GLASS.cyan() : Blocks.GLASS;
						set(sl, origin, dx, roofY, dz, glass);
						if (Math.abs(dx) == 3 || Math.abs(dx) == 5) {
							set(sl, origin, dx, 8, dz, Blocks.SMOOTH_QUARTZ);
						}
					} else {
						set(sl, origin, dx, 7, dz, Blocks.CONCRETE.white());
					}
				}
			}
		}
		// Seal sloped sides of raised skylight
		for (int dz = -4; dz <= 11; dz++) {
			set(sl, origin, -3, 9, dz, Blocks.SMOOTH_QUARTZ);
			set(sl, origin, 3, 9, dz, Blocks.SMOOTH_QUARTZ);
			set(sl, origin, -6, 8, dz, Blocks.SMOOTH_QUARTZ);
			set(sl, origin, 6, 8, dz, Blocks.SMOOTH_QUARTZ);
		}
		for (int dx = -2; dx <= 2; dx++) {
			set(sl, origin, dx, 8, 12, Blocks.STAINED_GLASS.cyan());
			set(sl, origin, dx, 9, 12, Blocks.SMOOTH_QUARTZ);
			set(sl, origin, dx, 8, -4, Blocks.SMOOTH_QUARTZ);
			set(sl, origin, dx, 9, -4, Blocks.SMOOTH_QUARTZ);
		}

		// South glass-skylight entrance hallway with redstone emergency lamps & iron doors
		for (int dx = -2; dx <= 2; dx++) {
			set(sl, origin, dx, 1, 12, Math.abs(dx) == 2 ? Blocks.POLISHED_DEEPSLATE : Blocks.AIR);
			set(sl, origin, dx, 2, 12, Math.abs(dx) == 2 ? Blocks.POLISHED_DEEPSLATE : Blocks.AIR);
			set(sl, origin, dx, 3, 12, Math.abs(dx) == 2 ? Blocks.POLISHED_DEEPSLATE : Blocks.STAINED_GLASS.cyan());
		}
		// Main iron door propped open + breached glass side panels
		placeDoor(sl, origin.offset(0, 1, 12), Blocks.IRON_DOOR, Direction.SOUTH, true);
		set(sl, origin, -1, 1, 12, Blocks.GLASS);
		set(sl, origin, -1, 2, 12, Blocks.AIR); // breached gap to enter effortlessly
		set(sl, origin, 1, 1, 12, Blocks.STAINED_GLASS.cyan());
		set(sl, origin, 1, 2, 12, Blocks.STAINED_GLASS.cyan());
		// Inner airlock frame at z = 9
		for (int dy = 1; dy <= 5; dy++) {
			set(sl, origin, -3, dy, 9, Blocks.QUARTZ_PILLAR);
			set(sl, origin, 3, dy, 9, Blocks.QUARTZ_PILLAR);
		}
		for (int dx = -3; dx <= 3; dx++) {
			set(sl, origin, dx, 5, 9, Blocks.CONCRETE.red());
		}
		placeLitLamp(sl, origin, -2, 5, 9, -2, 6, 9);
		placeLitLamp(sl, origin, 2, 5, 9, 2, 6, 9);
		placeLitLamp(sl, origin, -10, 6, 1, -10, 7, 1);
		placeLitLamp(sl, origin, 10, 6, 1, 10, 7, 1);
		placeLitLamp(sl, origin, -10, 6, 7, -10, 7, 7);
		placeLitLamp(sl, origin, 10, 6, 7, 10, 7, 7);

		// Sealed Back Boss Vault bulkhead (z = -5) — reinforced deepslate + cracked iron bars!
		for (int dx = -11; dx <= 11; dx++) {
			for (int dy = 1; dy <= 6; dy++) {
				boolean frame = Math.abs(dx) == 11 || Math.abs(dx) == 7 || Math.abs(dx) == 2 || dy == 1 || dy >= 5;
				if (Math.abs(dx) >= 3 && Math.abs(dx) <= 6 && dy >= 2 && dy <= 4) {
					setConnect(sl, origin, dx, dy, -5, Blocks.IRON_BARS);
				} else if (Math.abs(dx) <= 1 && dy >= 2 && dy <= 4) {
					setConnect(sl, origin, dx, dy, -5, Blocks.IRON_BARS);
				} else if (frame) {
					set(sl, origin, dx, dy, -5, (dy == 6 || Math.abs(dx) == 11) ? Blocks.REINFORCED_DEEPSLATE : Blocks.POLISHED_DEEPSLATE);
				} else {
					set(sl, origin, dx, dy, -5, Blocks.POLISHED_DEEPSLATE);
				}
			}
		}
		// Subtle cracked look around vault sill
		set(sl, origin, -4, 1, -5, Blocks.CRACKED_DEEPSLATE_BRICKS);
		set(sl, origin, 4, 1, -5, Blocks.CRACKED_DEEPSLATE_BRICKS);
		set(sl, origin, 0, 1, -5, Blocks.CRACKED_DEEPSLATE_BRICKS);
		placeLitLamp(sl, origin, -5, 6, -8, -5, 7, -8);
		placeLitLamp(sl, origin, 5, 6, -8, 5, 7, -8);
		placeLitLamp(sl, origin, 0, 6, -10, 0, 7, -10);

		// Central Lab Room: BIO_INCUBATOR on lit quartz pedestal + 2 rich loot chests
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = 3; dz <= 5; dz++) {
				boolean center = dx == 0 && dz == 4;
				set(sl, origin, dx, 1, dz, center ? Blocks.SEA_LANTERN : Blocks.SMOOTH_QUARTZ);
			}
		}
		set(sl, origin, 0, 2, 4, ModBlocks.BIO_INCUBATOR);
		setState(sl, origin, -1, 2, 3, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP));
		setState(sl, origin, 1, 2, 3, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP));
		setState(sl, origin, -1, 2, 5, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP));
		setState(sl, origin, 1, 2, 5, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP));

		// Side lab counters / microscopes
		set(sl, origin, -11, 1, 4, Blocks.SMOOTH_QUARTZ);
		set(sl, origin, -11, 2, 4, Blocks.BREWING_STAND);
		set(sl, origin, -11, 1, 5, Blocks.CAULDRON);
		set(sl, origin, 11, 1, 4, Blocks.SMOOTH_QUARTZ);
		set(sl, origin, 11, 2, 4, Blocks.BREWING_STAND);
		set(sl, origin, 11, 1, 5, Blocks.CRAFTING_TABLE);

		// 5 Colored Glass Containment Pods arranged symmetrically!
		buildLifePod(sl, origin, -8, 6, Blocks.STAINED_GLASS.yellow(), false, SymbioteSpecies.VAR_SCREAM, rng);
		buildLifePod(sl, origin, -8, 1, Blocks.STAINED_GLASS.lightGray(), true, SymbioteSpecies.VAR_RIOT, rng);
		buildLifePod(sl, origin, 8, 6, Blocks.STAINED_GLASS.lime(), true, SymbioteSpecies.VAR_GREEN, rng);
		buildLifePod(sl, origin, 8, 1, Blocks.STAINED_GLASS.orange(), false, SymbioteSpecies.VAR_PHAGE, rng);
		buildLifePod(sl, origin, 0, -1, Blocks.STAINED_GLASS.purple(), true, SymbioteSpecies.VAR_PURPLE, rng);

		// 2 Central Lab Loot Chests
		placeChest(sl, origin.offset(-3, 1, 4), Direction.EAST,
				new ItemStack(ModItems.SPORE_SCREAM, 1),
				new ItemStack(ModItems.SPORE_RIOT, 1),
				new ItemStack(ModItems.SPORE_GREEN, 1),
				new ItemStack(Items.SLIME_BALL, 8),
				new ItemStack(Items.GOLDEN_APPLE, 2));
		placeChest(sl, origin.offset(3, 1, 4), Direction.WEST,
				new ItemStack(ModItems.SPORE_PHAGE, 1),
				new ItemStack(ModItems.SPORE_PURPLE, 1),
				new ItemStack(ModItems.SPORE_TOXIN, 1),
				new ItemStack(ModItems.MOB_LIMB, 6),
				new ItemStack(Items.SLIME_BALL, 6),
				new ItemStack(Items.GOLDEN_APPLE, 2));

		// Boss Vault Chest + HYBRID_BOSS guarding it
		set(sl, origin, -1, 1, -10, Blocks.SCULK_CATALYST);
		set(sl, origin, 1, 1, -10, Blocks.SCULK_SENSOR);
		placeChest(sl, origin.offset(0, 1, -10), Direction.SOUTH,
				new ItemStack(ModItems.SPORE_BLACK, 2),
				new ItemStack(ModItems.SPORE_HYBRID, 1),
				new ItemStack(Items.NETHERITE_SCRAP, 3),
				new ItemStack(Items.DIAMOND, 6),
				new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 1));

		if (com.smarthorde.config.ModConfig.INSTANCE.enableSymbioteBosses) {
			var hybrid = ModEntities.HYBRID_BOSS.create(sl, EntitySpawnReason.STRUCTURE);
			if (hybrid != null) {
				hybrid.setPos(origin.getX() + 0.5, origin.getY() + 1.0, origin.getZ() - 7.5);
				hybrid.setPersistenceRequired();
				sl.addFreshEntity(hybrid);
			}
		}

		// 3 Security Village Guards fighting the escaped symbiotes
		spawnGuard(sl, origin, -3.5, 1.0, 8.5, false);
		spawnGuard(sl, origin, 3.5, 1.0, 8.5, false);
		spawnGuard(sl, origin, 0.5, 1.0, 9.5, true);
	}

	private static void buildLifePod(ServerLevel sl, BlockPos origin, int cx, int cz,
									 Block glass, boolean shattered, int species, RandomSource rng) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				boolean center = dx == 0 && dz == 0;
				set(sl, origin, cx + dx, 1, cz + dz, center ? Blocks.SEA_LANTERN : Blocks.POLISHED_DEEPSLATE);
				set(sl, origin, cx + dx, 5, cz + dz, center ? Blocks.SEA_LANTERN : Blocks.CONCRETE.cyan());
			}
		}
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (dx == 0 && dz == 0) {
					for (int dy = 2; dy <= 4; dy++) {
						set(sl, origin, cx, dy, cz, Blocks.AIR);
					}
					continue;
				}
				boolean corner = Math.abs(dx) == 1 && Math.abs(dz) == 1;
				for (int dy = 2; dy <= 4; dy++) {
					if (corner) {
						set(sl, origin, cx + dx, dy, cz + dz, Blocks.QUARTZ_PILLAR);
					} else if (shattered && (dz == 1 || (dx == 0 && dy <= 3) || rng.nextFloat() < 0.45f)) {
						set(sl, origin, cx + dx, dy, cz + dz, Blocks.AIR);
					} else {
						set(sl, origin, cx + dx, dy, cz + dz, glass);
					}
				}
			}
		}
		if (shattered) {
			// Scatter cracked glass & ooze just outside the broken pod
			set(sl, origin, cx, 1, cz + 2, glass);
			set(sl, origin, cx + (cx < 0 ? 1 : -1), 1, cz + 2, Blocks.SCULK);
			spawnSymbiote(sl, origin, cx + (cx < 0 ? 2.5 : (cx > 0 ? -2.5 : 0.5)), 1.0, cz + 2.5, species);
		} else {
			spawnSymbiote(sl, origin, cx + 0.5, 2.0, cz + 0.5, species);
		}
	}

	// =========================================================================
	// 2. LAB_RAVENCROFT — Био-тюрьма «Рейвенкрофт» (21x9x21: dx -10..10, dz -10..10, dy 0..8)
	// =========================================================================
	private static void buildRavencroft(ServerLevel sl, BlockPos origin) {
		RandomSource rng = RandomSource.create(origin.asLong() ^ 0x4A7E0C2L);
		clearHeadspace(sl, origin, 11, 11, 11);
		fillFoundation(sl, origin, 10, 10, 4, 8, Blocks.POLISHED_DEEPSLATE, Blocks.STONE_BRICKS);

		// Floor (dy = 0)
		for (int dx = -10; dx <= 10; dx++) {
			for (int dz = -10; dz <= 10; dz++) {
				boolean inObs = dz <= -5;
				boolean inCell = Math.abs(dx) >= 6 && dz >= -3 && dz <= 8;
				Block b;
				if (inObs) {
					b = ((dx + dz) & 1) == 0 ? Blocks.DEEPSLATE_TILES : Blocks.POLISHED_BASALT;
				} else if (inCell) {
					b = rng.nextFloat() < 0.25f ? Blocks.CRACKED_STONE_BRICKS : Blocks.DEEPSLATE_TILES;
				} else {
					b = rng.nextFloat() < 0.14f ? Blocks.NETHERRACK
							: (rng.nextFloat() < 0.25f ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS);
				}
				set(sl, origin, dx, 0, dz, b);
			}
		}

		// Perimeter walls & vaulted roof (dy = 1..8)
		for (int dx = -10; dx <= 10; dx++) {
			for (int dz = -10; dz <= 10; dz++) {
				boolean edge = Math.abs(dx) == 10 || Math.abs(dz) == 10;
				if (edge) {
					boolean corner = Math.abs(dx) == 10 && Math.abs(dz) == 10;
					boolean buttress = (Math.abs(dx) % 5 == 0 && Math.abs(dz) == 10) || (Math.abs(dz) % 5 == 0 && Math.abs(dx) == 10);
					for (int dy = 1; dy <= 7; dy++) {
						if (dz == 10 && Math.abs(dx) <= 1 && dy <= 3) {
							set(sl, origin, dx, dy, dz, dy == 3 ? Blocks.IRON_BARS : Blocks.AIR);
						} else if (dy == 4 && !corner && !buttress && (Math.abs(dx) == 10 || dz == -10)) {
							setConnect(sl, origin, dx, dy, dz, Blocks.IRON_BARS);
						} else if (corner || buttress) {
							set(sl, origin, dx, dy, dz, Blocks.POLISHED_BASALT);
						} else {
							float r = rng.nextFloat();
							set(sl, origin, dx, dy, dz, r < 0.2f ? Blocks.CRACKED_STONE_BRICKS
									: (r < 0.35f ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS));
						}
					}
					// Battlement cap at dy = 8
					boolean merlon = ((dx + dz) & 1) == 0 || corner;
					set(sl, origin, dx, 8, dz, merlon ? Blocks.POLISHED_BASALT : Blocks.AIR);
				} else {
					boolean skylight = Math.abs(dx) <= 2 && dz >= -1 && dz <= 3;
					set(sl, origin, dx, 7, dz, skylight ? Blocks.IRON_BARS : Blocks.DEEPSLATE_TILES);
					if (Math.abs(dx) <= 8 && Math.abs(dz) <= 8 && !skylight) {
						set(sl, origin, dx, 8, dz, (dx == 0 || dz == 0) ? Blocks.POLISHED_BASALT : Blocks.STONE_BRICKS);
					}
				}
			}
		}
		placeDoor(sl, origin.offset(0, 1, 10), Blocks.IRON_DOOR, Direction.SOUTH, true);
		setState(sl, origin, -2, 3, 10, Blocks.SOUL_LANTERN.defaultBlockState());
		setState(sl, origin, 2, 3, 10, Blocks.SOUL_LANTERN.defaultBlockState());

		// 4 Barred Cell Blocks (west & east wings)
		buildPrisonCell(sl, origin, -9, -6, 4, 8, true, false, rng);
		buildPrisonCell(sl, origin, -9, -6, -3, 1, true, true, rng);
		buildPrisonCell(sl, origin, 6, 9, 4, 8, false, false, rng);
		buildPrisonCell(sl, origin, 6, 9, -3, 1, false, false, rng);

		// Central Shattered Max-Security Carnage Cell (x = -2..2, z = -1..3)
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -1; dz <= 3; dz++) {
				boolean rim = Math.abs(dx) == 2 || dz == -1 || dz == 3;
				boolean corner = Math.abs(dx) == 2 && (dz == -1 || dz == 3);
				if (rim) {
					for (int dy = 1; dy <= 5; dy++) {
						if (corner) {
							set(sl, origin, dx, dy, dz, Blocks.POLISHED_BASALT);
						} else if (dy == 5) {
							set(sl, origin, dx, dy, dz, Blocks.POLISHED_DEEPSLATE);
						} else if (dz == 3 && dy <= 3 && dx >= -1 && dx <= 0) {
							set(sl, origin, dx, dy, dz, Blocks.AIR); // blown outward!
						} else if (dx == 2 && dz == 1 && dy <= 2) {
							set(sl, origin, dx, dy, dz, Blocks.AIR); // ripped breach!
						} else {
							setConnect(sl, origin, dx, dy, dz, Blocks.IRON_BARS);
						}
					}
				} else {
					// Glowing red spore puddle inside the Carnage Cell!
					set(sl, origin, dx, -1, dz, Blocks.REDSTONE_BLOCK);
					set(sl, origin, dx, 0, dz, (dx == 0 && dz == 1) ? Blocks.RED_NETHER_BRICKS
							: (((dx + dz) & 1) == 0 ? Blocks.STAINED_GLASS.red() : Blocks.NETHERRACK));
					if (rng.nextFloat() < 0.7f) {
						set(sl, origin, dx, 1, dz, Blocks.REDSTONE_WIRE);
					}
				}
			}
		}
		set(sl, origin, 0, 7, 1, Blocks.POLISHED_BASALT);
		placeHangingChainLantern(sl, origin, 0, 6, 1, 2, Blocks.SOUL_LANTERN);
		// Redstone gore trail leading out of the Carnage Cell
		int[][] goreSpots = {{-1, 4}, {0, 4}, {1, 5}, {0, 6}, {3, 1}, {4, 2}, {-3, 2}, {-4, 5}, {4, 6}};
		for (int[] g : goreSpots) {
			set(sl, origin, g[0], 0, g[1], Blocks.NETHERRACK);
			set(sl, origin, g[0], 1, g[1], Blocks.REDSTONE_WIRE);
		}
		// Hanging prison chains in the main wing
		placeHangingChainLantern(sl, origin, -4, 6, 2, 2, Blocks.SOUL_LANTERN);
		placeHangingChainLantern(sl, origin, 4, 6, 2, 2, Blocks.SOUL_LANTERN);
		set(sl, origin, -3, 6, 5, Blocks.IRON_CHAIN);
		set(sl, origin, -3, 5, 5, Blocks.IRON_CHAIN);
		set(sl, origin, 3, 6, 5, Blocks.IRON_CHAIN);
		set(sl, origin, 3, 5, 5, Blocks.IRON_CHAIN);

		// Back Observation Room behind Tinted Glass (z = -5)
		for (int dx = -9; dx <= 9; dx++) {
			for (int dy = 1; dy <= 6; dy++) {
				if (Math.abs(dx) == 8 && dy <= 2) {
					set(sl, origin, dx, dy, -5, Blocks.AIR); // side access doors
				} else if (Math.abs(dx) <= 5 && dy >= 2 && dy <= 4) {
					set(sl, origin, dx, dy, -5, Blocks.TINTED_GLASS);
				} else {
					set(sl, origin, dx, dy, -5, (dy == 1 || dy >= 5 || Math.abs(dx) == 6) ? Blocks.POLISHED_BASALT : Blocks.STONE_BRICKS);
				}
			}
		}
		placeDoor(sl, origin.offset(-8, 1, -5), Blocks.IRON_DOOR, Direction.SOUTH, true);
		placeDoor(sl, origin.offset(8, 1, -5), Blocks.IRON_DOOR, Direction.SOUTH, false);
		placeLitLamp(sl, origin, -5, 6, -8, -5, 7, -8);
		placeLitLamp(sl, origin, 5, 6, -8, 5, 7, -8);

		// BIO_INCUBATOR tucked behind tinted glass in observation room
		set(sl, origin, 0, 1, -7, Blocks.POLISHED_DEEPSLATE);
		set(sl, origin, 0, 2, -7, ModBlocks.BIO_INCUBATOR);
		set(sl, origin, -2, 1, -7, Blocks.BREWING_STAND);
		set(sl, origin, 2, 1, -7, Blocks.CAULDRON);
		set(sl, origin, -1, 1, -9, Blocks.LECTERN);
		set(sl, origin, 1, 1, -9, Blocks.ANVIL);

		// 2 Loot Chests in observation room
		placeChest(sl, origin.offset(-4, 1, -8), Direction.SOUTH,
				new ItemStack(ModItems.BLOOD_SPORE, 2),
				new ItemStack(ModItems.SPORE_RED, 2),
				new ItemStack(ModItems.SPORE_BLACK, 1),
				new ItemStack(ModItems.MOB_LIMB, 6),
				PotionContents.createItemStack(Items.POTION, Potions.STRONG_HEALING),
				PotionContents.createItemStack(Items.POTION, Potions.STRONG_HEALING));
		placeChest(sl, origin.offset(4, 1, -8), Direction.SOUTH,
				new ItemStack(ModItems.SPORE_TOXIN, 1),
				new ItemStack(ModItems.SPORE_RED, 1),
				new ItemStack(Items.GOLDEN_APPLE, 2),
				new ItemStack(Items.IRON_INGOT, 8),
				PotionContents.createItemStack(Items.SPLASH_POTION, Potions.STRONG_REGENERATION));

		// 2 live Red (Carnage) Symbiotes inside/escaping the central cell
		spawnSymbiote(sl, origin, 0.5, 1.0, 1.5, SymbioteSpecies.VAR_RED);
		spawnSymbiote(sl, origin, -0.5, 1.0, 4.5, SymbioteSpecies.VAR_RED);
	}

	private static void buildPrisonCell(ServerLevel sl, BlockPos origin, int x0, int x1, int z0, int z1,
										boolean facesEast, boolean breached, RandomSource rng) {
		int frontX = facesEast ? x1 : x0;
		for (int dz = z0; dz <= z1; dz++) {
			for (int dy = 1; dy <= 5; dy++) {
				if (dz == z0 || dz == z1 || dy == 5) {
					set(sl, origin, frontX, dy, dz, Blocks.POLISHED_BASALT);
				} else if (breached && dz == (z0 + z1) / 2 && dy <= 2) {
					set(sl, origin, frontX, dy, dz, Blocks.AIR);
				} else {
					setConnect(sl, origin, frontX, dy, dz, Blocks.IRON_BARS);
				}
			}
		}
		for (int dx = x0; dx <= x1; dx++) {
			for (int dy = 1; dy <= 5; dy++) {
				set(sl, origin, dx, dy, z0, dy == 1 ? Blocks.POLISHED_BASALT : Blocks.STONE_BRICKS);
				set(sl, origin, dx, dy, z1, dy == 1 ? Blocks.POLISHED_BASALT : Blocks.STONE_BRICKS);
			}
		}
		int midX = (x0 + x1) / 2;
		int midZ = (z0 + z1) / 2;
		placeHangingChainLantern(sl, origin, midX, 6, midZ, 2, Blocks.SOUL_LANTERN);
		set(sl, origin, midX, 0, midZ, Blocks.NETHERRACK);
		set(sl, origin, midX, 1, midZ, Blocks.REDSTONE_WIRE);
		if (rng.nextBoolean()) {
			set(sl, origin, midX + (facesEast ? -1 : 1), 1, midZ + 1, Blocks.REDSTONE_WIRE);
		}
	}

	// =========================================================================
	// 3. LAB_FEAST — Стерильный комплекс «FEAST» (19x8x19: dx -9..9, dz -9..9, dy 0..7)
	// =========================================================================
	private static void buildFeastComplex(ServerLevel sl, BlockPos origin) {
		clearHeadspace(sl, origin, 11, 11, 11);
		fillFoundation(sl, origin, 9, 9, 4, 8, Blocks.SMOOTH_QUARTZ, Blocks.STONE_BRICKS);

		// Protective sterile perimeter (zero sculk inside/around the clinic!)
		for (int dx = -11; dx <= 11; dx++) {
			for (int dz = -11; dz <= 11; dz++) {
				for (int dy = -2; dy <= 7; dy++) {
					BlockPos p = origin.offset(dx, dy, dz);
					BlockState cur = sl.getBlockState(p);
					if (cur.is(Blocks.SCULK) || cur.is(Blocks.SCULK_VEIN) || cur.is(Blocks.SCULK_CATALYST)
							|| cur.is(Blocks.SCULK_SENSOR) || cur.is(Blocks.SCULK_SHRIEKER)) {
						sl.setBlock(p, (dy <= 0 ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), 2);
					}
				}
				if (Math.abs(dx) > 9 || Math.abs(dz) > 9) {
					double d = Math.hypot(dx, dz);
					if (d <= 11.4) {
						set(sl, origin, dx, 0, dz, ((dx + dz) & 1) == 0 ? Blocks.SMOOTH_QUARTZ : Blocks.GRASS_BLOCK);
					}
				}
			}
		}

		// Clean white quartz floor + turquoise water/sea-lantern channels (dy = -1..0)
		for (int dx = -9; dx <= 9; dx++) {
			for (int dz = -9; dz <= 9; dz++) {
				boolean channel = (Math.abs(dx) == 0 || Math.abs(dz) == 0) && Math.hypot(dx, dz) >= 2.2 && Math.hypot(dx, dz) <= 7.8;
				boolean bridge = Math.abs(dx) == 0 && Math.abs(dz) >= 7 || Math.abs(dz) == 0 && Math.abs(dx) >= 7;
				if (channel && !bridge) {
					set(sl, origin, dx, -1, dz, Blocks.SEA_LANTERN);
					set(sl, origin, dx, 0, dz, Blocks.WATER);
				} else if (channel) {
					set(sl, origin, dx, -1, dz, Blocks.SEA_LANTERN);
					set(sl, origin, dx, 0, dz, Blocks.STAINED_GLASS.lightBlue());
				} else if (Math.abs(dx) == 9 || Math.abs(dz) == 9) {
					set(sl, origin, dx, 0, dz, Blocks.QUARTZ_BRICKS);
				} else {
					boolean accent = Math.hypot(dx, dz) <= 3.1 || (Math.abs(dx) == Math.abs(dz));
					set(sl, origin, dx, 0, dz, accent ? Blocks.QUARTZ_BLOCK : Blocks.SMOOTH_QUARTZ);
				}
			}
		}

		// Outer sterile circular/chamfered glass walls (dy = 1..4) & clean dome (dy = 4..7)
		for (int dx = -9; dx <= 9; dx++) {
			for (int dz = -9; dz <= 9; dz++) {
				double dist = Math.hypot(dx, dz);
				boolean outerWall = dist >= 8.2 && dist <= 9.2;
				if (outerWall) {
					boolean pillar = (Math.abs(dx) == 9 && Math.abs(dz) <= 1)
							|| (Math.abs(dz) == 9 && Math.abs(dx) <= 1)
							|| (Math.abs(dx) == 6 && Math.abs(dz) == 6);
					for (int dy = 1; dy <= 4; dy++) {
						if (dz >= 8 && Math.abs(dx) == 0 && dy <= 2) {
							set(sl, origin, dx, dy, dz, Blocks.AIR); // South main door
						} else if (pillar) {
							set(sl, origin, dx, dy, dz, dy == 4 ? Blocks.SEA_LANTERN : Blocks.QUARTZ_PILLAR);
						} else if (dy == 1) {
							set(sl, origin, dx, dy, dz, Blocks.CONCRETE.white());
						} else if (dy == 4) {
							set(sl, origin, dx, dy, dz, Blocks.SMOOTH_QUARTZ);
						} else {
							set(sl, origin, dx, dy, dz, Blocks.STAINED_GLASS.cyan());
						}
					}
				}
				// Graceful clean-dome canopy curving from dy = 4 up to dy = 7 peak
				if (dist <= 9.1) {
					double domeH = Math.sqrt(Math.max(0.0, 9.2 * 9.2 - dist * dist));
					int y = Math.min(7, Math.max(4, (int) Math.round(3.6 + domeH * 0.37)));
					if (dist >= 2.2) {
						boolean rib = Math.abs(dx) == 0 || Math.abs(dz) == 0 || Math.abs(Math.abs(dx) - Math.abs(dz)) <= 0;
						if (dist <= 2.9) {
							set(sl, origin, dx, 7, dz, Blocks.STAINED_GLASS.lightBlue());
						} else {
							set(sl, origin, dx, y, dz, rib ? Blocks.CONCRETE.white() : Blocks.STAINED_GLASS.lightBlue());
						}
					}
				}
			}
		}
		// Glowing sea lantern apex crowning the dome
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				set(sl, origin, dx, 7, dz, (dx == 0 && dz == 0) ? Blocks.SEA_LANTERN : Blocks.CONCRETE.white());
			}
		}
		placeDoor(sl, origin.offset(0, 1, 9), Blocks.IRON_DOOR, Direction.SOUTH, true);
		set(sl, origin, -1, 1, 9, Blocks.QUARTZ_PILLAR);
		set(sl, origin, 1, 1, 9, Blocks.QUARTZ_PILLAR);
		set(sl, origin, 0, 3, 9, Blocks.SEA_LANTERN);

		// Central Centrifuge with BIO_INCUBATOR + crafting table + brewing stand
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				set(sl, origin, dx, 1, dz, (dx == 0 && dz == 0) ? Blocks.CHISELED_QUARTZ_BLOCK
						: (Math.abs(dx) == Math.abs(dz) ? Blocks.SEA_LANTERN : Blocks.SMOOTH_QUARTZ));
			}
		}
		set(sl, origin, 0, 2, 0, ModBlocks.BIO_INCUBATOR);
		setState(sl, origin, -1, 2, -1, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP));
		setState(sl, origin, 1, 2, -1, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP));
		setState(sl, origin, -1, 2, 1, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP));
		setState(sl, origin, 1, 2, 1, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP));

		set(sl, origin, -2, 1, -2, Blocks.CRAFTING_TABLE);
		set(sl, origin, 2, 1, -2, Blocks.BREWING_STAND);
		set(sl, origin, -2, 1, 2, Blocks.QUARTZ_BLOCK);
		set(sl, origin, 2, 1, 2, Blocks.WATER_CAULDRON);

		// 2 Sterile Supply Chests
		placeChest(sl, origin.offset(-4, 1, -4), Direction.SOUTH,
				new ItemStack(ModItems.FEAST_SERUM, 3),
				new ItemStack(ModItems.ANTI_VENOM_SERUM, 2),
				new ItemStack(ModItems.SPORE_BLACK, 1),
				new ItemStack(Items.GOLDEN_APPLE, 3));
		placeChest(sl, origin.offset(4, 1, -4), Direction.SOUTH,
				new ItemStack(Items.MILK_BUCKET, 2),
				new ItemStack(Items.BELL, 1),
				new ItemStack(Items.GOLDEN_APPLE, 2),
				new ItemStack(Items.GLASS_BOTTLE, 8),
				PotionContents.createItemStack(Items.POTION, Potions.STRONG_HEALING));

		// 2 friendly Village Guard defenders protecting the clinic
		spawnGuard(sl, origin, -3.5, 1.0, 3.5, false);
		spawnGuard(sl, origin, 3.5, 1.0, 3.5, true);
	}

	// =========================================================================
	// 4. LAB_SECTOR_X — Кибер-лаба «Сектор-X» (23x9x23: dx -11..11, dz -11..11, dy 0..8)
	// =========================================================================
	private static void buildSectorX(ServerLevel sl, BlockPos origin) {
		clearHeadspace(sl, origin, 12, 12, 11);
		fillFoundation(sl, origin, 11, 11, 4, 8, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE);

		// Floor with glowing cyan/purple conduit inlays
		for (int dx = -11; dx <= 11; dx++) {
			for (int dz = -11; dz <= 11; dz++) {
				boolean conduit = Math.abs(dx) == 0 || Math.abs(dz) == 0;
				boolean edge = Math.abs(dx) == 11 || Math.abs(dz) == 11;
				if (edge) {
					set(sl, origin, dx, 0, dz, Blocks.CRYING_OBSIDIAN);
				} else if (conduit && ((dx + dz) & 3) == 0) {
					set(sl, origin, dx, 0, dz, Blocks.SEA_LANTERN);
				} else if (conduit) {
					set(sl, origin, dx, 0, dz, Blocks.AMETHYST_BLOCK);
				} else {
					set(sl, origin, dx, 0, dz, ((dx + dz) & 1) == 0 ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.BLACKSTONE);
				}
			}
		}

		// Walls (dy = 1..7) & Tinted-glass cyber roof (dy = 7..8)
		for (int dx = -11; dx <= 11; dx++) {
			for (int dz = -11; dz <= 11; dz++) {
				boolean edge = Math.abs(dx) == 11 || Math.abs(dz) == 11;
				if (edge) {
					boolean corner = Math.abs(dx) == 11 && Math.abs(dz) == 11;
					boolean strut = (Math.abs(dx) % 4 == 0 && Math.abs(dz) == 11) || (Math.abs(dz) % 4 == 0 && Math.abs(dx) == 11);
					for (int dy = 1; dy <= 7; dy++) {
						if (dz == 11 && Math.abs(dx) <= 1 && dy <= 4) {
							set(sl, origin, dx, dy, dz, dy == 4 ? Blocks.SEA_LANTERN : Blocks.AIR);
						} else if (corner) {
							set(sl, origin, dx, dy, dz, dy % 2 == 0 ? Blocks.AMETHYST_BLOCK : Blocks.CRYING_OBSIDIAN);
						} else if (strut) {
							set(sl, origin, dx, dy, dz, dy == 4 ? Blocks.SEA_LANTERN : Blocks.POLISHED_BLACKSTONE_BRICKS);
						} else if (dy >= 2 && dy <= 5) {
							set(sl, origin, dx, dy, dz, Blocks.TINTED_GLASS);
						} else {
							set(sl, origin, dx, dy, dz, Blocks.POLISHED_BLACKSTONE_BRICKS);
						}
					}
					set(sl, origin, dx, 8, dz, (corner || strut) ? Blocks.CRYING_OBSIDIAN : Blocks.POLISHED_BLACKSTONE);
				} else {
					boolean gridBeam = Math.abs(dx) % 5 == 0 || Math.abs(dz) % 5 == 0;
					set(sl, origin, dx, 7, dz, gridBeam ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.TINTED_GLASS);
					if (gridBeam && (Math.abs(dx) == Math.abs(dz))) {
						set(sl, origin, dx, 8, dz, Blocks.AMETHYST_BLOCK);
					}
				}
			}
		}
		placeDoor(sl, origin.offset(0, 1, 11), Blocks.IRON_DOOR, Direction.SOUTH, true);
		set(sl, origin, -2, 2, 11, Blocks.AMETHYST_BLOCK);
		set(sl, origin, 2, 2, 11, Blocks.AMETHYST_BLOCK);

		// Vertical glowing Observer Server Racks lining west & east walls
		int[] rackZs = {-6, -2, 2, 6};
		for (int rz : rackZs) {
			for (int dy = 1; dy <= 5; dy++) {
				if (dy == 3) {
					set(sl, origin, -10, dy, rz, Blocks.SEA_LANTERN);
					set(sl, origin, 10, dy, rz, Blocks.SEA_LANTERN);
				} else if (dy == 5) {
					set(sl, origin, -10, dy, rz, Blocks.AMETHYST_BLOCK);
					set(sl, origin, 10, dy, rz, Blocks.AMETHYST_BLOCK);
				} else {
					setState(sl, origin, -10, dy, rz, Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.EAST));
					setState(sl, origin, 10, dy, rz, Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.WEST));
				}
			}
		}

		// Central Cyber Core Pedestal with BIO_INCUBATOR
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				set(sl, origin, dx, 1, dz, (dx == 0 && dz == 0) ? Blocks.SEA_LANTERN : Blocks.CRYING_OBSIDIAN);
			}
		}
		set(sl, origin, 0, 2, 0, ModBlocks.BIO_INCUBATOR);
		setState(sl, origin, -1, 2, -1, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP));
		setState(sl, origin, 1, 2, -1, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP));
		setState(sl, origin, -1, 2, 1, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP));
		setState(sl, origin, 1, 2, 1, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP));

		// 3 Server Node Pillars (amethyst / crying obsidian / sea lantern beacons!)
		int[][] nodes = {{-6, 3}, {6, 3}, {0, -6}};
		for (int[] n : nodes) {
			for (int dy = 1; dy <= 5; dy++) {
				Block b = switch (dy) {
					case 1 -> Blocks.CRYING_OBSIDIAN;
					case 2, 4 -> Blocks.AMETHYST_BLOCK;
					case 3 -> Blocks.SEA_LANTERN;
					default -> Blocks.POLISHED_BLACKSTONE_BRICKS;
				};
				set(sl, origin, n[0], dy, n[1], b);
			}
			set(sl, origin, n[0], 6, n[1], Blocks.AMETHYST_CLUSTER);
			set(sl, origin, n[0] - 1, 1, n[1], Blocks.OBSERVER);
			set(sl, origin, n[0] + 1, 1, n[1], Blocks.OBSERVER);
		}

		// Raised corner turret pads
		set(sl, origin, -8, 1, 7, Blocks.POLISHED_BLACKSTONE);
		set(sl, origin, 8, 1, 7, Blocks.POLISHED_BLACKSTONE);

		// 2 Loot Chests behind server bays
		placeChest(sl, origin.offset(-8, 1, -8), Direction.SOUTH,
				new ItemStack(ModItems.CYBER_CORE, 2),
				new ItemStack(ModItems.SPORE_SCORN, 1),
				new ItemStack(Items.REDSTONE_BLOCK, 4),
				new ItemStack(Items.IRON_BLOCK, 1));
		placeChest(sl, origin.offset(8, 1, -8), Direction.SOUTH,
				new ItemStack(Items.IRON_BLOCK, 2),
				new ItemStack(Items.DIAMOND, 6),
				new ItemStack(Items.REDSTONE_BLOCK, 2),
				new ItemStack(Items.AMETHYST_SHARD, 12));

		// Spawn 2 AutoTurrets + 1 hovering Laser TurretDrone + MEGA_SCORN Boss
		AutoTurretEntity t1 = ModEntities.AUTO_TURRET.create(sl, EntitySpawnReason.STRUCTURE);
		if (t1 != null) {
			t1.setPos(origin.getX() - 7.5, origin.getY() + 2.0, origin.getZ() + 7.5);
			t1.setBaseYaw(-135.0f);
			t1.setPersistenceRequired();
			sl.addFreshEntity(t1);
		}
		AutoTurretEntity t2 = ModEntities.AUTO_TURRET.create(sl, EntitySpawnReason.STRUCTURE);
		if (t2 != null) {
			t2.setPos(origin.getX() + 8.5, origin.getY() + 2.0, origin.getZ() + 7.5);
			t2.setBaseYaw(135.0f);
			t2.setPersistenceRequired();
			sl.addFreshEntity(t2);
		}
		TurretDroneEntity drone = ModEntities.TURRET_DRONE.create(sl, EntitySpawnReason.STRUCTURE);
		if (drone != null) {
			drone.setPos(origin.getX() + 3.5, origin.getY() + 4.0, origin.getZ() - 1.5);
			drone.setDroneType(TurretDroneEntity.TYPE_LASER);
			drone.setMode(TurretDroneEntity.MODE_GUARD);
			drone.setPersistenceRequired();
			sl.addFreshEntity(drone);
		}
		if (com.smarthorde.config.ModConfig.INSTANCE.enableSymbioteBosses) {
			var scorn = ModEntities.MEGA_SCORN.create(sl, EntitySpawnReason.STRUCTURE);
			if (scorn != null) {
				scorn.setPos(origin.getX() + 0.5, origin.getY() + 1.0, origin.getZ() - 2.5);
				scorn.setPersistenceRequired();
				sl.addFreshEntity(scorn);
			}
		}
	}

	// =========================================================================
	// 5. LAB_ABYSS — Гнездо Живой Бездны (27x14x27: dx -13..13, dz -13..13, dy 0..13)
	// =========================================================================
	private static void buildAbyssNest(ServerLevel sl, BlockPos origin) {
		RandomSource rng = RandomSource.create(origin.asLong() ^ 0xAB755005L);
		clearHeadspace(sl, origin, 14, 14, 16);
		fillFoundation(sl, origin, 13, 13, 5, 9, Blocks.OBSIDIAN, Blocks.BLACKSTONE);

		// Recessed open-air circular ritual arena (sculk & crying obsidian floor!)
		for (int dx = -13; dx <= 13; dx++) {
			for (int dz = -13; dz <= 13; dz++) {
				double d = Math.hypot(dx, dz);
				if (d > 13.4) continue;
				if (d >= 10.6) {
					// Jagged volcanic obsidian/crimson rim
					Block rim = rng.nextFloat() < 0.25f ? Blocks.CRIMSON_NYLIUM
							: (rng.nextFloat() < 0.20f ? Blocks.MAGMA_BLOCK : Blocks.OBSIDIAN);
					set(sl, origin, dx, 0, dz, rim);
					if (d >= 12.0 && rng.nextFloat() < 0.45f) {
						set(sl, origin, dx, 1, dz, rng.nextFloat() < 0.35f ? Blocks.CRIMSON_NYLIUM : Blocks.OBSIDIAN);
					}
				} else {
					// Recessed ritual floor
					set(sl, origin, dx, 0, dz, Blocks.AIR);
					float r = rng.nextFloat();
					Block floor;
					if (r < 0.48f) {
						floor = Blocks.SCULK;
					} else if (r < 0.72f) {
						floor = Blocks.CRYING_OBSIDIAN;
					} else if (r < 0.86f) {
						floor = Blocks.OBSIDIAN;
					} else {
						floor = Blocks.MAGMA_BLOCK;
					}
					set(sl, origin, dx, -1, dz, floor);
					if (d > 4.0 && r < 0.22f) {
						setState(sl, origin, dx, 0, dz, Blocks.SCULK_VEIN.defaultBlockState()
								.setValue(MultifaceBlock.getFaceProperty(Direction.DOWN), true));
					} else if (d > 5.0 && d < 9.5 && rng.nextFloat() < 0.04f) {
						set(sl, origin, dx, 0, dz, Blocks.CRIMSON_ROOTS);
					}
				}
			}
		}

		// Central Altar of Knull (elevated obsidian / gilded-blackstone dais + Lodestone centerpiece!)
		for (int dx = -4; dx <= 4; dx++) {
			for (int dz = -4; dz <= 4; dz++) {
				double d = Math.hypot(dx, dz);
				if (d <= 4.1) {
					set(sl, origin, dx, 0, dz, (Math.abs(dx) == Math.abs(dz) || d > 3.2)
							? Blocks.GILDED_BLACKSTONE : Blocks.POLISHED_BLACKSTONE_BRICKS);
				}
				if (d <= 2.3) {
					set(sl, origin, dx, 1, dz, (dx == 0 && dz == 0) ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN);
				}
			}
		}
		// Cardinal steps onto the dais
		setState(sl, origin, 0, 0, 4, Blocks.POLISHED_BLACKSTONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
		setState(sl, origin, 0, 0, -4, Blocks.POLISHED_BLACKSTONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
		setState(sl, origin, 4, 0, 0, Blocks.POLISHED_BLACKSTONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
		setState(sl, origin, -4, 0, 0, Blocks.POLISHED_BLACKSTONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));

		// Right-click centerpiece LODESTONE (Knull summoning handled by SmartHordeMod)
		set(sl, origin, 0, 2, 0, Blocks.LODESTONE);

		// 4 Crimson & Soul Fire braziers framing the Altar
		int[][] braziers = {{-3, -3}, {3, -3}, {-3, 3}, {3, 3}};
		for (int i = 0; i < braziers.length; i++) {
			int bx = braziers[i][0];
			int bz = braziers[i][1];
			boolean soul = (i % 2 == 0);
			set(sl, origin, bx, 0, bz, Blocks.GILDED_BLACKSTONE);
			set(sl, origin, bx, 1, bz, soul ? Blocks.SOUL_SOIL : Blocks.NETHERRACK);
			set(sl, origin, bx, 2, bz, soul ? Blocks.SOUL_FIRE : Blocks.FIRE);
		}
		set(sl, origin, -5, 0, 0, Blocks.SCULK_CATALYST);
		set(sl, origin, 5, 0, 0, Blocks.SCULK_CATALYST);
		set(sl, origin, 0, 0, -5, Blocks.SCULK_SENSOR);
		set(sl, origin, 0, 0, 5, Blocks.SCULK_SENSOR);

		// 4 Sweeping Towering Curved Obsidian-and-Crimson-Nylium Spiral Ribs rising 13 blocks high!
		for (int i = 0; i < 4; i++) {
			double baseAng = i * Math.PI * 0.5 + Math.PI * 0.25;
			for (int s = 0; s <= 22; s++) {
				float f = s / 22.0f;
				double ang = baseAng + f * 0.72; // graceful twisting spiral!
				double r = 12.2 - f * 7.8;
				int rx = (int) Math.round(Math.cos(ang) * r);
				int rz = (int) Math.round(Math.sin(ang) * r);
				int ry = Math.min(13, (int) Math.round(1.0 + Math.pow(f, 0.85) * 12.2));
				Block core = (s % 4 == 0) ? Blocks.CRIMSON_HYPHAE
						: (s % 5 == 0 ? Blocks.MAGMA_BLOCK
						: (s % 3 == 0 ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN));
				set(sl, origin, rx, ry, rz, core);
				if (f < 0.72f) {
					// Thick sweeping tusk base tapering toward the sky
					set(sl, origin, rx + (rx < 0 ? 1 : -1), ry, rz, (s % 2 == 0) ? Blocks.CRIMSON_NYLIUM : Blocks.OBSIDIAN);
					if (f < 0.42f) {
						set(sl, origin, rx, ry + 1, rz, Blocks.OBSIDIAN);
						set(sl, origin, rx, ry, rz + (rz < 0 ? 1 : -1), Blocks.CRIMSON_NYLIUM);
					}
				}
				if (s == 22) {
					// Glowing tip crowning each monolith horn
					set(sl, origin, rx, ry, rz, Blocks.SHROOMLIGHT);
				} else if (s == 16) {
					// Hanging eerie chain/lantern beneath arch
					set(sl, origin, rx, ry - 1, rz, Blocks.IRON_CHAIN);
					setState(sl, origin, rx, ry - 2, rz, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
				}
			}
		}

		// 2 Hidden Bone-Rib Chest Alcoves tucked along the outer rim (NW and SE)
		buildBoneRibChest(sl, origin, -8, -8, Direction.SOUTH,
				new ItemStack(ModItems.SPORE_BLACK, 2),
				new ItemStack(ModItems.BLOOD_SPORE, 2),
				new ItemStack(ModItems.METEOR_SHARD, 6),
				new ItemStack(Items.GOLDEN_APPLE, 3));
		buildBoneRibChest(sl, origin, 8, 8, Direction.NORTH,
				new ItemStack(ModItems.METEOR_CORE, 1),
				new ItemStack(ModItems.METEOR_SHARD, 4),
				new ItemStack(ModItems.SPORE_BLACK, 1),
				new ItemStack(Items.ECHO_SHARD, 4),
				new ItemStack(Items.NETHERITE_SCRAP, 2));

		// 3 Wild Symbiote Guardians circling the Altar
		spawnSymbiote(sl, origin, -4.5, 0.0, 2.5, SymbioteSpecies.VAR_BLACK);
		spawnSymbiote(sl, origin, 4.5, 0.0, -2.5, SymbioteSpecies.VAR_RED);
		spawnSymbiote(sl, origin, 0.5, 0.0, -6.5, SymbioteSpecies.VAR_BLACK);
	}

	private static void buildBoneRibChest(ServerLevel sl, BlockPos origin, int cx, int cz, Direction facing, ItemStack... items) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = 1; dy <= 3; dy++) {
				set(sl, origin, cx + dx, dy, cz, Blocks.AIR);
			}
			set(sl, origin, cx + dx, 0, cz, Blocks.OBSIDIAN);
		}
		set(sl, origin, cx, 0, cz + facing.getStepZ(), Blocks.OBSIDIAN);
		set(sl, origin, cx, 1, cz + facing.getStepZ(), Blocks.AIR);
		set(sl, origin, cx, 2, cz + facing.getStepZ(), Blocks.AIR);
		setState(sl, origin, cx - 1, 1, cz, Blocks.BONE_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y));
		setState(sl, origin, cx + 1, 1, cz, Blocks.BONE_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y));
		setState(sl, origin, cx - 1, 2, cz, Blocks.BONE_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y));
		setState(sl, origin, cx + 1, 2, cz, Blocks.BONE_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y));
		setState(sl, origin, cx, 3, cz, Blocks.BONE_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
		placeChest(sl, origin.offset(cx, 1, cz), facing, items);
	}

	// =========================================================================
	// Shared Safe Grounding, Building & Entity Helpers
	// =========================================================================
	private static boolean isAreaLoaded(ServerLevel sl, BlockPos center, int rx, int rz) {
		int[] xs = {center.getX() - rx, center.getX(), center.getX() + rx};
		int[] zs = {center.getZ() - rz, center.getZ(), center.getZ() + rz};
		for (int x : xs) {
			for (int z : zs) {
				if (!sl.isLoaded(new BlockPos(x, center.getY(), z))) {
					return false;
				}
			}
		}
		return true;
	}

	private static void clearHeadspace(ServerLevel sl, BlockPos origin, int rx, int rz, int maxY) {
		BlockState air = Blocks.AIR.defaultBlockState();
		for (int dx = -rx; dx <= rx; dx++) {
			for (int dz = -rz; dz <= rz; dz++) {
				for (int dy = 1; dy <= maxY; dy++) {
					BlockPos p = origin.offset(dx, dy, dz);
					if (p.getY() >= sl.getMaxY() - 1) continue;
					if (!sl.getBlockState(p).is(Blocks.BEDROCK)) {
						sl.setBlock(p, air, 2);
					}
				}
			}
		}
	}

	private static void fillFoundation(ServerLevel sl, BlockPos origin, int rx, int rz, int minDepth, int maxDepth,
									   Block primary, Block accent) {
		for (int dx = -rx; dx <= rx; dx++) {
			for (int dz = -rz; dz <= rz; dz++) {
				boolean edge = Math.abs(dx) == rx || Math.abs(dz) == rz;
				for (int dy = -1; dy >= -maxDepth; dy--) {
					BlockPos p = origin.offset(dx, dy, dz);
					if (p.getY() <= sl.getMinY() + 1) break;
					BlockState cur = sl.getBlockState(p);
					if (cur.is(Blocks.BEDROCK)) break;
					if (dy >= -minDepth || cur.isAir() || !cur.getFluidState().isEmpty()) {
						Block b = (edge && dy % 2 == 0) ? accent : primary;
						sl.setBlock(p, b.defaultBlockState(), 2);
					} else {
						break;
					}
				}
			}
		}
	}

	private static void placeDoor(ServerLevel sl, BlockPos bottom, Block doorBlock, Direction facing, boolean open) {
		BlockState lower = doorBlock.defaultBlockState()
				.setValue(DoorBlock.FACING, facing)
				.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER)
				.setValue(DoorBlock.OPEN, open);
		BlockState upper = doorBlock.defaultBlockState()
				.setValue(DoorBlock.FACING, facing)
				.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER)
				.setValue(DoorBlock.OPEN, open);
		sl.setBlock(bottom, lower, 2);
		sl.setBlock(bottom.above(), upper, 2);
	}

	private static void placeLitLamp(ServerLevel sl, BlockPos origin, int lx, int ly, int lz, int px, int py, int pz) {
		set(sl, origin, px, py, pz, Blocks.REDSTONE_BLOCK);
		setState(sl, origin, lx, ly, lz, Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, true));
	}

	private static void placeHangingChainLantern(ServerLevel sl, BlockPos origin, int dx, int topY, int dz, int chainLen, Block lantern) {
		for (int i = 0; i < chainLen; i++) {
			set(sl, origin, dx, topY - i, dz, Blocks.IRON_CHAIN);
		}
		setState(sl, origin, dx, topY - chainLen, dz, lantern.defaultBlockState().setValue(LanternBlock.HANGING, true));
	}

	private static void placeChest(ServerLevel sl, BlockPos pos, Direction facing, ItemStack... items) {
		if (pos.getY() <= sl.getMinY() + 1 || pos.getY() >= sl.getMaxY() - 2) {
			return;
		}
		sl.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), 2);
		if (sl.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
			for (int i = 0; i < items.length && i < chest.getContainerSize(); i++) {
				if (items[i] != null && !items[i].isEmpty()) {
					chest.setItem(i, items[i]);
				}
			}
			chest.setChanged();
		}
	}

	private static void spawnSymbiote(ServerLevel sl, BlockPos origin, double ox, double oy, double oz, int variant) {
		SymbioteEntity sym = ModEntities.SYMBIOTE.create(sl, EntitySpawnReason.STRUCTURE);
		if (sym != null) {
			sym.setVariant(variant);
			sym.setPos(origin.getX() + ox, origin.getY() + oy, origin.getZ() + oz);
			sym.setPersistenceRequired();
			sl.addFreshEntity(sym);
		}
	}

	private static void spawnGuard(ServerLevel sl, BlockPos origin, double ox, double oy, double oz, boolean archer) {
		VillageGuardEntity guard = ModEntities.VILLAGE_GUARD.create(sl, EntitySpawnReason.STRUCTURE);
		if (guard != null) {
			guard.setPos(origin.getX() + ox, origin.getY() + oy, origin.getZ() + oz);
			guard.setArcher(archer);
			guard.setAppeased(true);
			guard.setPersistenceRequired();
			sl.addFreshEntity(guard);
		}
	}

	private static void set(ServerLevel sl, BlockPos origin, int dx, int dy, int dz, Block block) {
		setState(sl, origin, dx, dy, dz, block.defaultBlockState());
	}

	private static void setState(ServerLevel sl, BlockPos origin, int dx, int dy, int dz, BlockState state) {
		BlockPos p = origin.offset(dx, dy, dz);
		if (p.getY() <= sl.getMinY() + 1 || p.getY() >= sl.getMaxY() - 2) {
			return;
		}
		if (sl.getBlockState(p).is(Blocks.BEDROCK)) {
			return;
		}
		sl.setBlock(p, state, 2);
	}

	private static void setConnect(ServerLevel sl, BlockPos origin, int dx, int dy, int dz, Block block) {
		BlockPos p = origin.offset(dx, dy, dz);
		if (p.getY() <= sl.getMinY() + 1 || p.getY() >= sl.getMaxY() - 2) {
			return;
		}
		if (sl.getBlockState(p).is(Blocks.BEDROCK)) {
			return;
		}
		sl.setBlock(p, block.defaultBlockState(), 3);
	}
}

package com.smarthorde.system;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.config.ModConfig;
import com.smarthorde.entity.boss.KrakenEntity;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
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
 * Full procedural underwater boss dungeon for the Kraken:
 * - Abyssal trench crater carved out of deepslate & gilded blackstone
 * - Central whirlpool prismarine altar with bubble vents & sea lanterns
 * - Ruined cathedral colonnade & colossal arching Leviathan bone ribs
 * - 3 shattered dark-oak galleon wrecks with masts & soul lanterns rising ABOVE sea level
 * - Submerged Captain's Treasure Vault with iron bars & 3 rich loot chests
 * - Persistent Kraken boss + 3 trident Drowned wreck guards!
 */
public final class KrakenDungeonBuilder {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String STATE_FILE = "smarthorde_kraken_dungeons.json";

	private static final Map<String, DungeonState> STATES = new HashMap<>();

	private KrakenDungeonBuilder() {
	}

	private static class DungeonState {
		Set<String> checkedCells = new HashSet<>();
		List<int[]> dungeons = new ArrayList<>(); // [x, y, z]
	}

	private static DungeonState getState(ServerLevel level) {
		String key = level.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().toString();
		return STATES.computeIfAbsent(key, k -> loadState(level));
	}

	private static Path getStatePath(ServerLevel level) {
		return level.getServer().getWorldPath(LevelResource.DATA).resolve(STATE_FILE);
	}

	private static DungeonState loadState(ServerLevel level) {
		Path path = getStatePath(level);
		if (Files.exists(path)) {
			try {
				String json = Files.readString(path);
				Type type = new TypeToken<DungeonState>() {}.getType();
				DungeonState loaded = GSON.fromJson(json, type);
				if (loaded != null) {
					if (loaded.checkedCells == null) loaded.checkedCells = new HashSet<>();
					if (loaded.dungeons == null) loaded.dungeons = new ArrayList<>();
					return loaded;
				}
			} catch (Exception e) {
				SmartHordeMod.LOGGER.warn("Failed to read kraken dungeon state, resetting.", e);
			}
		}
		return new DungeonState();
	}

	private static void saveState(ServerLevel level, DungeonState state) {
		try {
			Path path = getStatePath(level);
			Files.createDirectories(path.getParent());
			Files.writeString(path, GSON.toJson(state));
		} catch (IOException e) {
			SmartHordeMod.LOGGER.warn("Failed to save kraken dungeon state.", e);
		}
	}

	public static void tickNaturalGeneration(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD || !ModConfig.INSTANCE.enableKrakenDungeons) {
			return;
		}
		if (level.getGameTime() % 100 != 0) {
			return;
		}
		int grid = Math.max(256, ModConfig.INSTANCE.krakenDungeonGridSize);
		DungeonState state = getState(level);

		for (ServerPlayer player : level.players()) {
			BlockPos ppos = player.blockPosition();
			var biome = level.getBiome(ppos);
			boolean deepOcean = biome.is(Biomes.DEEP_OCEAN)
					|| biome.is(Biomes.DEEP_COLD_OCEAN)
					|| biome.is(Biomes.DEEP_LUKEWARM_OCEAN);
			if (!deepOcean) {
				continue;
			}
			int cx = Math.floorDiv(ppos.getX(), grid);
			int cz = Math.floorDiv(ppos.getZ(), grid);
			String cellKey = cx + ":" + cz;
			if (state.checkedCells.contains(cellKey)) {
				continue;
			}

			// Deterministic roll per grid cell using world seed + cell coords
			RandomSource rng = RandomSource.create(level.getSeed() ^ (cx * 341873128712L) ^ (cz * 132897987541L));
			state.checkedCells.add(cellKey);
			if (rng.nextDouble() > ModConfig.INSTANCE.krakenDungeonChance) {
				saveState(level, state);
				continue;
			}

			// Pick center ~40-60 blocks ahead of player so all target chunks are already loaded!
			int tx = ppos.getX() + (int) Math.round(player.getLookAngle().x * 46.0);
			int tz = ppos.getZ() + (int) Math.round(player.getLookAngle().z * 46.0);
			BlockPos sample = new BlockPos(tx, level.getSeaLevel(), tz);
			int floorY = level.getHeight(Heightmap.Types.OCEAN_FLOOR, tx, tz);
			int seaY = level.getSeaLevel();
			if (seaY - floorY < 10) {
				// Not deep enough here — allow retrying later in another spot of this cell
				state.checkedCells.remove(cellKey);
				continue;
			}
			// Also avoid spawning directly on top of an existing dungeon
			boolean tooClose = false;
			for (int[] d : state.dungeons) {
				if (Math.hypot(d[0] - tx, d[2] - tz) < 160.0) {
					tooClose = true;
					break;
				}
			}
			if (tooClose) {
				continue;
			}
			if (!level.isLoaded(sample)) {
				state.checkedCells.remove(cellKey);
				continue;
			}

			BlockPos origin = new BlockPos(tx, Math.max(level.getMinY() + 8, floorY), tz);
			buildDungeon(level, origin, seaY, false);
			state.dungeons.add(new int[]{origin.getX(), origin.getY(), origin.getZ()});
			saveState(level, state);
			SmartHordeMod.LOGGER.info("Generated natural Kraken Dungeon at {}, {}, {}", origin.getX(), origin.getY(), origin.getZ());
		}
	}

	public static void spawnCommandDungeon(ServerLevel level, ServerPlayer player) {
		int tx = player.blockPosition().getX() + (int) Math.round(player.getLookAngle().x * 26.0);
		int tz = player.blockPosition().getZ() + (int) Math.round(player.getLookAngle().z * 26.0);
		int surfaceY = level.getHeight(Heightmap.Types.WORLD_SURFACE, tx, tz);
		int oceanFloor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, tx, tz);
		int seaY = level.getSeaLevel();

		boolean inRealOcean = (seaY - oceanFloor) >= 10 && Math.abs(surfaceY - seaY) <= 3;
		int waterTop = inRealOcean ? seaY : Math.max(level.getMinY() + 26, surfaceY);
		int floorY = inRealOcean ? oceanFloor : waterTop - 13;

		BlockPos origin = new BlockPos(tx, floorY, tz);
		buildDungeon(level, origin, waterTop, true);

		DungeonState state = getState(level);
		state.dungeons.add(new int[]{origin.getX(), origin.getY(), origin.getZ()});
		saveState(level, state);

		// Place player onto the North Shipwreck deck looking straight across the whirlpool at the Kraken!
		BlockPos perch = origin.offset(0, (waterTop - floorY) + 3, -18);
		player.teleportTo(level, perch.getX() + 0.5, perch.getY(), perch.getZ() + 0.5, Set.of(), 0.0f, 18.0f, false);
		level.playSound(null, origin, SoundEvents.ELDER_GUARDIAN_AMBIENT, SoundSource.HOSTILE, 2.0f, 0.45f);
		player.sendSystemMessage(Component.literal("§3§l[Smart Horde] Логово Кракена возведено! §7Сундуки спрятаны в затонувшей сокровищнице на юго-востоке."));
	}

	public static int[] getNearestDungeonCoords(ServerLevel level, double x, double z) {
		DungeonState state = getState(level);
		int[] best = null;
		double bestDist = Double.MAX_VALUE;
		for (int[] d : state.dungeons) {
			double dist = Math.hypot(d[0] - x, d[2] - z);
			if (dist < bestDist) {
				bestDist = dist;
				best = d;
			}
		}
		return best;
	}

	public static void reportNearestDungeon(ServerLevel level, ServerPlayer player) {
		DungeonState state = getState(level);
		if (state.dungeons.isEmpty()) {
			player.sendSystemMessage(Component.literal("§7[Smart Horde] В этом мире пока нет открытых логов Кракена. Исследуй глубокие океаны или введи §f/smarthorde dungeon§7."));
			return;
		}
		int[] best = null;
		double bestDist = Double.MAX_VALUE;
		for (int[] d : state.dungeons) {
			double dist = Math.hypot(d[0] - player.getX(), d[2] - player.getZ());
			if (dist < bestDist) {
				bestDist = dist;
				best = d;
			}
		}
		player.sendSystemMessage(Component.literal(String.format(
				"§b[Smart Horde] Ближайшее Логово Кракена: §f%d %d %d §7(%.0f бл.)",
				best[0], best[1], best[2], bestDist)));
	}

	public static void buildDungeon(ServerLevel level, BlockPos origin, int waterTopY, boolean carveAboveAir) {
		RandomSource rng = RandomSource.create(origin.asLong() ^ 0x5A3F19L);
		int waterHeight = Math.max(11, waterTopY - origin.getY());
		int outerR = 23;

		BlockState water = Blocks.WATER.defaultBlockState();
		BlockState air = Blocks.AIR.defaultBlockState();
		BlockState deepBricks = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
		BlockState crackedDeep = Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState();
		BlockState blackstone = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
		BlockState gilded = Blocks.GILDED_BLACKSTONE.defaultBlockState();
		BlockState prismarine = Blocks.PRISMARINE_BRICKS.defaultBlockState();
		BlockState darkPris = Blocks.DARK_PRISMARINE.defaultBlockState();
		BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
		BlockState cryingObs = Blocks.CRYING_OBSIDIAN.defaultBlockState();
		BlockState basalt = Blocks.POLISHED_BASALT.defaultBlockState();
		BlockState bone = Blocks.BONE_BLOCK.defaultBlockState();
		BlockState magma = Blocks.MAGMA_BLOCK.defaultBlockState();
		BlockState soulSand = Blocks.SOUL_SAND.defaultBlockState();

		// 1. CARVE & LINE THE ABYSSAL TRENCH CRATER + FILL WATER BASIN
		for (int x = -outerR; x <= outerR; x++) {
			for (int z = -outerR; z <= outerR; z++) {
				double dist = Math.hypot(x, z);
				if (dist > outerR + 0.5) {
					continue;
				}
				// Bowl depth slopes gently downward toward the central abyssal shaft
				int floorOff = 0;
				if (dist > 18) floorOff = 3;
				else if (dist > 14) floorOff = 2;
				else if (dist > 10) floorOff = 1;
				else if (dist < 6) floorOff = -1;

				for (int dy = floorOff - 2; dy <= floorOff; dy++) {
					BlockPos p = origin.offset(x, dy, z);
					BlockState wall;
					float r = rng.nextFloat();
					if (dist < 6 && dy == floorOff) {
						wall = r < 0.25f ? cryingObs : (r < 0.55f ? darkPris : blackstone);
					} else if (r < 0.10f) {
						wall = gilded;
					} else if (r < 0.35f) {
						wall = crackedDeep;
					} else if (r < 0.65f) {
						wall = deepBricks;
					} else {
						wall = blackstone;
					}
					set(level, p, wall);
				}

				// Water column up to waterTopY
				for (int dy = floorOff + 1; dy <= waterHeight; dy++) {
					set(level, origin.offset(x, dy, z), water);
				}
				// Clear head-space above water if spawned on land so masts/ribs silhouette cleanly against sky!
				if (carveAboveAir && dist <= outerR - 1) {
					for (int dy = waterHeight + 1; dy <= waterHeight + 14; dy++) {
						set(level, origin.offset(x, dy, z), air);
					}
				}
			}
		}

		// 2. CENTRAL WHIRLPOOL PRISMARINE ALTAR + BUBBLE VENTS
		for (int x = -6; x <= 6; x++) {
			for (int z = -6; z <= 6; z++) {
				double d = Math.hypot(x, z);
				BlockPos p = origin.offset(x, 0, z);
				if (d <= 2.3) {
					set(level, p, soulSand); // upward abyssal vortex column!
				} else if (d <= 4.0) {
					set(level, p, (Math.abs(x) == Math.abs(z) ? seaLantern : darkPris));
				} else if (d <= 5.8) {
					set(level, p, (rng.nextFloat() < 0.22f ? magma : (rng.nextFloat() < 0.4f ? cryingObs : prismarine)));
				}
			}
		}

		// 3. RAISED PERIMETER BATTLE RING + 4 BREATHABLE/GLOWING CORNER REST SANCTUMS
		for (int x = -18; x <= 18; x++) {
			for (int z = -18; z <= 18; z++) {
				double d = Math.hypot(x, z);
				if (d >= 13.5 && d <= 16.5) {
					BlockState ring = rng.nextFloat() < 0.14f ? seaLantern : (rng.nextFloat() < 0.55f ? prismarine : darkPris);
					set(level, origin.offset(x, 2, z), ring);
					if (rng.nextFloat() < 0.2f) {
						set(level, origin.offset(x, 1, z), deepBricks);
					}
				}
			}
		}
		// 8 Cathedral Colonnade Pillars around radius 12.5 rising high around the arena!
		for (int i = 0; i < 8; i++) {
			double ang = i * Math.PI * 0.25;
			int px = (int) Math.round(Math.cos(ang) * 12.5);
			int pz = (int) Math.round(Math.sin(ang) * 12.5);
			int topH = (i % 2 == 0) ? waterHeight + 4 : waterHeight - 1;
			for (int dy = 0; dy <= topH; dy++) {
				BlockState st = (dy == topH || dy == topH - 3) ? seaLantern : (dy % 2 == 0 ? darkPris : basalt);
				set(level, origin.offset(px, dy, pz), st);
			}
			// Hanging chains & lanterns on tall pillars
			if (i % 2 == 0) {
				set(level, origin.offset(px, topH + 1, pz), Blocks.IRON_CHAIN.defaultBlockState());
				set(level, origin.offset(px, topH + 2, pz), Blocks.SOUL_LANTERN.defaultBlockState());
			}
			// Breathable soul-sand column near base of every odd pillar
			if (i % 2 == 1) {
				set(level, origin.offset(px, 0, pz), soulSand);
			}
		}

		// 4. FOUR COLOSSAL ARCHING LEVIATHAN BONE RIBS framing the cathedral dome!
		for (int i = 0; i < 4; i++) {
			double ang = i * Math.PI * 0.5 + Math.PI * 0.25;
			for (int s = 0; s <= 12; s++) {
				float f = s / 12.0f;
				double r = 13.5 - f * 9.5;
				int rx = (int) Math.round(Math.cos(ang) * r);
				int rz = (int) Math.round(Math.sin(ang) * r);
				int ry = (int) Math.round(2 + Math.sin(f * Math.PI * 0.72) * (waterHeight + 8));
				BlockState rib = (s % 3 == 0) ? deepBricks : bone;
				set(level, origin.offset(rx, ry, rz), rib);
				set(level, origin.offset(rx, ry + 1, rz), bone);
			}
		}

		// 5. THREE SHATTERED GALLEON SHIPWRECKS pierced into the rim (masts rising above water!)
		buildShatteredWreck(level, origin.offset(0, waterHeight - 1, -18), Direction.SOUTH, waterHeight, true);
		buildShatteredWreck(level, origin.offset(-17, waterHeight - 3, 6), Direction.EAST, waterHeight, false);
		buildShatteredWreck(level, origin.offset(17, waterHeight - 2, 4), Direction.WEST, waterHeight, false);

		// 6. SUBMERGED CAPTAIN'S TREASURE VAULT (South-East crypt beneath the rim!)
		buildTreasureVault(level, origin.offset(10, 1, 10));

		// 7. KELP FOREST, RAW GOLD TREASURE PILES & BONE DEBRIS
		for (int i = 0; i < 65; i++) {
			double ang = rng.nextDouble() * Math.PI * 2.0;
			double rad = 16.5 + rng.nextDouble() * 5.0;
			int kx = (int) Math.round(Math.cos(ang) * rad);
			int kz = (int) Math.round(Math.sin(ang) * rad);
			int kH = 3 + rng.nextInt(Math.max(2, waterHeight - 4));
			for (int dy = 3; dy < 3 + kH && dy < waterHeight; dy++) {
				BlockPos kp = origin.offset(kx, dy, kz);
				if (level.getBlockState(kp).is(Blocks.WATER)) {
					set(level, kp, dy == 2 + kH ? Blocks.KELP.defaultBlockState() : Blocks.KELP_PLANT.defaultBlockState());
				}
			}
		}
		for (int i = 0; i < 10; i++) {
			double ang = rng.nextDouble() * Math.PI * 2.0;
			double rad = 7.0 + rng.nextDouble() * 5.0;
			int gx = (int) Math.round(Math.cos(ang) * rad);
			int gz = (int) Math.round(Math.sin(ang) * rad);
			set(level, origin.offset(gx, 1, gz), i % 3 == 0 ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.RAW_GOLD_BLOCK.defaultBlockState());
		}

		// 8. SPAWN THE COLOSSAL KRAKEN BOSS + 3 TRIDENT DROWNED WRECK GUARDS!
		KrakenEntity kraken = ModEntities.KRAKEN.create(level, EntitySpawnReason.STRUCTURE);
		if (kraken != null) {
			kraken.addTag("smarthorde_processed");
			kraken.setPersistenceRequired();
			kraken.setPos(origin.getX() + 0.5, origin.getY() + waterHeight - 2.0, origin.getZ() + 0.5);
			level.addFreshEntity(kraken);
		}
		int[][] guardOffsets = {{0, 2, -14}, {-14, 2, 5}, {14, 2, 4}};
		for (int[] off : guardOffsets) {
			Drowned drowned = EntityTypes.DROWNED.create(level, EntitySpawnReason.STRUCTURE);
			if (drowned != null) {
				drowned.setPersistenceRequired();
				drowned.setPos(origin.getX() + off[0] + 0.5, origin.getY() + waterHeight - off[1], origin.getZ() + off[2] + 0.5);
				drowned.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
				level.addFreshEntity(drowned);
			}
		}
	}

	private static void buildShatteredWreck(ServerLevel level, BlockPos center, Direction facing, int waterHeight, boolean intactLookoutDeck) {
		BlockState planks = Blocks.DARK_OAK_PLANKS.defaultBlockState();
		BlockState spruce = Blocks.SPRUCE_LOG.defaultBlockState();
		BlockState darkLog = Blocks.DARK_OAK_LOG.defaultBlockState();
		BlockState fence = Blocks.SPRUCE_FENCE.defaultBlockState();
		BlockState sailWhite = Blocks.WOOL.white().defaultBlockState();
		BlockState sailGray = Blocks.WOOL.lightGray().defaultBlockState();
		BlockState soulLantern = Blocks.SOUL_LANTERN.defaultBlockState();

		boolean alongX = (facing == Direction.EAST || facing == Direction.WEST);

		// Wooden hull (9 long x 5 wide x 3 deep)
		for (int l = -4; l <= 4; l++) {
			int halfW = (Math.abs(l) == 4) ? 1 : 2;
			for (int w = -halfW; w <= halfW; w++) {
				for (int dy = 0; dy <= 2; dy++) {
					boolean edge = (Math.abs(w) == halfW || Math.abs(l) == 4);
					if (dy == 0 || edge) {
						int ox = alongX ? l : w;
						int oz = alongX ? w : l;
						set(level, center.offset(ox, dy, oz), dy == 0 ? darkLog : planks);
					}
				}
			}
		}
		// Clean lookout platform deck for North spawn ship
		if (intactLookoutDeck) {
			for (int x = -2; x <= 2; x++) {
				for (int z = -2; z <= 2; z++) {
					set(level, center.offset(x, 2, z), planks);
					if (Math.abs(x) == 2 || z == -2) {
						set(level, center.offset(x, 3, z), fence);
					}
				}
			}
			set(level, center.offset(-2, 4, 2), soulLantern);
			set(level, center.offset(2, 4, 2), soulLantern);
		}

		// Tall ghostly broken mast jutting dramatically above the waves!
		int mastH = intactLookoutDeck ? 11 : 9;
		for (int dy = 1; dy <= mastH; dy++) {
			set(level, center.offset(0, dy, 0), spruce);
		}
		// Torn fluttering sails on cross-yard
		int yardY = mastH - 3;
		for (int s = -3; s <= 3; s++) {
			int ox = alongX ? 0 : s;
			int oz = alongX ? s : 0;
			set(level, center.offset(ox, yardY, oz), spruce);
			if (Math.abs(s) <= 2) {
				set(level, center.offset(ox, yardY - 1, oz), Math.abs(s) == 2 ? sailGray : sailWhite);
				if (Math.abs(s) <= 1) {
					set(level, center.offset(ox, yardY - 2, oz), sailWhite);
				}
			}
		}
		// Ghostly surface beacon lantern crowning the mast so ocean explorers spot the dungeon!
		set(level, center.offset(0, mastH + 1, 0), Blocks.IRON_CHAIN.defaultBlockState());
		set(level, center.offset(0, mastH + 2, 0), soulLantern);
	}

	private static void buildTreasureVault(ServerLevel level, BlockPos base) {
		BlockState blackstone = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
		BlockState gilded = Blocks.GILDED_BLACKSTONE.defaultBlockState();
		BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
		BlockState ironBars = Blocks.IRON_BARS.defaultBlockState();
		BlockState water = Blocks.WATER.defaultBlockState();

		for (int x = -4; x <= 4; x++) {
			for (int z = -3; z <= 3; z++) {
				for (int y = 0; y <= 4; y++) {
					boolean wall = (Math.abs(x) == 4 || Math.abs(z) == 3 || y == 0 || y == 4);
					BlockPos p = base.offset(x, y, z);
					if (wall) {
						if (z == -3 && Math.abs(x) <= 1 && y >= 1 && y <= 3) {
							// Iron bars portcullis facing the arena center!
							set(level, p, ironBars);
						} else if (y == 4 && x == 0 && z == 0) {
							set(level, p, seaLantern);
						} else if ((Math.abs(x) == 4 && Math.abs(z) == 3) && y == 2) {
							set(level, p, gilded);
						} else {
							set(level, p, blackstone);
						}
					} else {
						set(level, p, water);
					}
				}
			}
		}

		// Corner gilded treasure piles
		set(level, base.offset(-3, 1, 2), Blocks.GOLD_BLOCK.defaultBlockState());
		set(level, base.offset(3, 1, 2), Blocks.RAW_GOLD_BLOCK.defaultBlockState());
		set(level, base.offset(-3, 1, -2), Blocks.SOUL_LANTERN.defaultBlockState());
		set(level, base.offset(3, 1, -2), Blocks.SOUL_LANTERN.defaultBlockState());

		// 3 Rich Loot Chests inside the vault!
		placeLootChest(level, base.offset(-2, 1, 1), 0);
		placeLootChest(level, base.offset(0, 1, 2), 1);
		placeLootChest(level, base.offset(2, 1, 1), 2);
	}

	private static void placeLootChest(ServerLevel level, BlockPos pos, int variant) {
		set(level, pos, Blocks.CHEST.defaultBlockState());
		if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) {
			return;
		}
		if (variant == 0) {
			// Captain's Gold & Relics
			chest.setItem(0, new ItemStack(Items.HEART_OF_THE_SEA, 1));
			chest.setItem(1, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 2));
			chest.setItem(2, new ItemStack(Items.DIAMOND, 5));
			chest.setItem(3, new ItemStack(Items.EMERALD, 10));
			chest.setItem(4, new ItemStack(Items.GOLD_INGOT, 16));
			chest.setItem(5, new ItemStack(Items.NAUTILUS_SHELL, 3));
			chest.setItem(6, new ItemStack(Items.NETHERITE_SCRAP, 2));
		} else if (variant == 1) {
			// Deep Sea Arsenal
			chest.setItem(0, new ItemStack(ModItems.OBSIDIAN_CLEAVER));
			chest.setItem(1, new ItemStack(ModItems.VOID_HARPOON));
			chest.setItem(2, new ItemStack(ModItems.SCULK_SPEAR));
			chest.setItem(3, new ItemStack(ModItems.GUNPOWDER_GRENADE, 16));
			chest.setItem(4, new ItemStack(Items.PRISMARINE_CRYSTALS, 16));
			chest.setItem(5, new ItemStack(Items.PRISMARINE_SHARD, 24));
			chest.setItem(6, new ItemStack(Items.TRIDENT, 1));
		} else {
			// Sailor Supplies
			chest.setItem(0, new ItemStack(Items.COOKED_BEEF, 32));
			chest.setItem(1, new ItemStack(Items.GOLDEN_CARROT, 16));
			chest.setItem(2, new ItemStack(Items.ARROW, 64));
			chest.setItem(3, new ItemStack(Items.IRON_INGOT, 20));
			chest.setItem(4, new ItemStack(Items.OBSIDIAN, 8));
			chest.setItem(5, new ItemStack(Items.CRYING_OBSIDIAN, 4));
			chest.setItem(6, new ItemStack(Items.SPONGE, 4));
		}
		chest.setChanged();
	}

	private static void set(ServerLevel level, BlockPos pos, BlockState state) {
		if (pos.getY() <= level.getMinY() + 1 || pos.getY() >= level.getMaxY() - 2) {
			return;
		}
		Block existing = level.getBlockState(pos).getBlock();
		if (existing == Blocks.BEDROCK) {
			return;
		}
		level.setBlock(pos, state, 2);
	}
}

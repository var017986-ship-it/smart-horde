package com.smarthorde.system;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Grand Enclosed Hub Cathedral v2 (smarthorde:hub).
 * Completely wipes any legacy Hub platform and builds a cohesive, warm-lit hall:
 *   - Deepslate / basalt / smooth quartz floor with flush glowing neon strips (zero harsh checkerboard!)
 *   - Tall pillared colonnade walls + tinted glass bays + vaulted stepped roof + coffered skylight
 *   - Tiered central water fountain with End-Rod halo + crisp floating TextDisplay holograms
 *   - LEFT  (+X = +6, z = 7): Emerald Grove monumental portal -> "ОБЫЧНЫЙ / ПРИКОЛЫ" (FUN)
 *   - RIGHT (-X = -6, z = 7): Abyss / Symbiote monumental portal -> "С ДОПОЛНЕНИЯМИ" (FULL)
 */
public final class HubWorldBuilder {
	public static final int FLOOR_Y = 64;
	public static final double SPAWN_X = 0.5;
	public static final double SPAWN_Y = 65.0;
	public static final double SPAWN_Z = -6.5;

	public static final AABB FUN_PORTAL_BOX = new AABB(4.2, 64.5, 6.2, 8.8, 70.5, 8.9);
	public static final AABB FULL_PORTAL_BOX = new AABB(-7.8, 64.5, 6.2, -3.2, 70.5, 8.9);
	/** Marked arcade entrance pad beside the spawn promenade (first-slice entrance; plaza is a later slice). */
	public static final AABB ARCADE_PAD_BOX = new AABB(4.0, 64.5, -8.0, 9.0, 67.0, -3.0);
	private static final String ARCADE_LABEL_TAG = "smarthorde_arcade_label";
	private static final BlockPos ARCADE_MARKER = new BlockPos(6, FLOOR_Y - 2, -6);

	private static final int MIN_X = -13;
	private static final int MAX_X = 13;
	private static final int MIN_Z = -10;
	private static final int MAX_Z = 11;

	private HubWorldBuilder() {}

	public static void ensureBuilt(ServerLevel hub) {
		BlockPos marker = new BlockPos(0, FLOOR_Y - 1, -7);
		if (hub.getBlockState(marker).is(Blocks.CHISELED_POLISHED_BLACKSTONE)) {
			deduplicateHolograms(hub);
			return;
		}

		BlockState air = Blocks.AIR.defaultBlockState();
		BlockState baseFloor = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
		BlockState darkTile = Blocks.DEEPSLATE_TILES.defaultBlockState();
		BlockState basalt = Blocks.SMOOTH_BASALT.defaultBlockState();
		BlockState quartz = Blocks.SMOOTH_QUARTZ.defaultBlockState();
		BlockState quartzPillar = Blocks.QUARTZ_PILLAR.defaultBlockState();
		BlockState blackBrick = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
		BlockState chiseledBlack = Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState();
		BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
		BlockState cyanGlass = Blocks.STAINED_GLASS.cyan().defaultBlockState();
		BlockState limeGlass = Blocks.STAINED_GLASS.lime().defaultBlockState();
		BlockState greenGlass = Blocks.STAINED_GLASS.green().defaultBlockState();
		BlockState purpleGlass = Blocks.STAINED_GLASS.purple().defaultBlockState();
		BlockState magentaGlass = Blocks.STAINED_GLASS.magenta().defaultBlockState();
		BlockState darkGlass = Blocks.TINTED_GLASS.defaultBlockState();
		BlockState skyGlass = Blocks.STAINED_GLASS.lightBlue().defaultBlockState();
		BlockState prismarine = Blocks.DARK_PRISMARINE.defaultBlockState();

		// 1. Wipe old Hub volume completely (including any legacy slabs, walls, stray panes)
		for (int x = -18; x <= 18; x++) {
			for (int z = -14; z <= 15; z++) {
				for (int y = FLOOR_Y - 2; y <= FLOOR_Y + 13; y++) {
					hub.setBlock(new BlockPos(x, y, z), air, 3);
				}
			}
		}

		// 2. Sub-floor solid foundation + sleek cohesive floor design (NO checkerboard!)
		for (int x = MIN_X; x <= MAX_X; x++) {
			for (int z = MIN_Z; z <= MAX_Z; z++) {
				hub.setBlock(new BlockPos(x, FLOOR_Y - 1, z), basalt, 3);

				boolean isOuterRim = Math.abs(x) == MAX_X || z == MIN_Z || z == MAX_Z;
				BlockState floor = darkTile;
				if (isOuterRim) {
					floor = blackBrick;
				} else if (Math.abs(x) <= 2 && z >= -8 && z <= 4) {
					// Clean central smooth quartz promenade framed by deepslate bricks
					floor = Math.abs(x) == 2 ? Blocks.DEEPSLATE_BRICKS.defaultBlockState() : quartz;
				} else if (Math.abs(x) == 3 && z >= -8 && z <= 4) {
					// Recessed flush cyan light channels flanking the central carpet
					hub.setBlock(new BlockPos(x, FLOOR_Y - 1, z), seaLantern, 3);
					floor = cyanGlass;
				} else if (x >= 4 && x <= 8 && z >= 1 && z <= 7) {
					// Left emerald branch toward FUN portal
					if (x == 6 && z <= 6) {
						hub.setBlock(new BlockPos(x, FLOOR_Y - 1, z), seaLantern, 3);
						floor = limeGlass;
					} else {
						floor = (Math.abs(x - 6) == 2) ? prismarine : baseFloor;
					}
				} else if (x <= -4 && x >= -8 && z >= 1 && z <= 7) {
					// Right amethyst branch toward FULL portal
					if (x == -6 && z <= 6) {
						hub.setBlock(new BlockPos(x, FLOOR_Y - 1, z), seaLantern, 3);
						floor = purpleGlass;
					} else {
						floor = (Math.abs(x + 6) == 2) ? blackBrick : baseFloor;
					}
				} else if (z >= -1 && z <= 5 && Math.abs(x) <= 9) {
					floor = baseFloor;
				}

				hub.setBlock(new BlockPos(x, FLOOR_Y, z), floor, 3);
			}
		}

		// Spawn arrival compass pad around (0, FLOOR_Y, -6)
		hub.setBlock(new BlockPos(0, FLOOR_Y - 1, -6), seaLantern, 3);
		hub.setBlock(new BlockPos(0, FLOOR_Y, -6), cyanGlass, 3);
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (dx == 0 && dz == 0) continue;
				hub.setBlock(new BlockPos(dx, FLOOR_Y, -6 + dz), (dx == 0 || dz == 0) ? quartz : basalt, 3);
			}
		}

		// 3. Tall Grand Pillared Walls (y = 65..74) with recessed tinted glass windows
		for (int x = MIN_X; x <= MAX_X; x++) {
			for (int z = MIN_Z; z <= MAX_Z; z++) {
				boolean onWall = Math.abs(x) == MAX_X || z == MIN_Z || z == MAX_Z;
				if (!onWall) continue;

				boolean corner = Math.abs(x) == MAX_X && (z == MIN_Z || z == MAX_Z);
				boolean pillar = corner
						|| (Math.abs(x) == MAX_X && (z + 2) % 4 == 0)
						|| ((z == MIN_Z || z == MAX_Z) && x % 4 == 0);

				// Lower wainscot dado (solid & grounded)
				hub.setBlock(new BlockPos(x, FLOOR_Y + 1, z), pillar ? chiseledBlack : blackBrick, 3);
				hub.setBlock(new BlockPos(x, FLOOR_Y + 2, z), pillar ? quartzPillar : baseFloor, 3);
				hub.setBlock(new BlockPos(x, FLOOR_Y + 3, z), pillar ? quartzPillar : basalt, 3);

				// Tall window bays vs solid marble colonnade columns
				for (int y = FLOOR_Y + 4; y <= FLOOR_Y + 8; y++) {
					BlockState ws;
					if (pillar) {
						ws = quartzPillar;
					} else if (z == MAX_Z && Math.abs(x) <= 9) {
						// Solid monumental rear backdrop wall behind portals
						ws = darkTile;
					} else if (y == FLOOR_Y + 8) {
						ws = blackBrick;
					} else {
						ws = darkGlass;
					}
					hub.setBlock(new BlockPos(x, y, z), ws, 3);
				}
				hub.setBlock(new BlockPos(x, FLOOR_Y + 9, z), pillar ? chiseledBlack : blackBrick, 3);
			}
		}

		// 4. Stepped Vaulted Ceiling (FULLY enclosed — zero floating sticks!) + coffered skylight dome
		for (int x = MIN_X; x <= MAX_X; x++) {
			for (int z = MIN_Z; z <= MAX_Z; z++) {
				int distEdgeX = Math.min(x - MIN_X, MAX_X - x);
				int distEdgeZ = Math.min(z - MIN_Z, MAX_Z - z);
				int edgeDist = Math.min(distEdgeX, distEdgeZ);

				int roofY = edgeDist == 0 ? FLOOR_Y + 9
						: (edgeDist == 1 ? FLOOR_Y + 10 : FLOOR_Y + 11);

				// Keep outer band stepped smoothly down to meet top of walls
				if (edgeDist == 1) {
					hub.setBlock(new BlockPos(x, FLOOR_Y + 9, z), blackBrick, 3);
				}
				if (edgeDist == 2) {
					hub.setBlock(new BlockPos(x, FLOOR_Y + 10, z), darkTile, 3);
				}

				boolean skylight = Math.abs(x) <= 5 && z >= -5 && z <= 3;
				if (skylight) {
					boolean rib = (x == 0 || z == -1 || Math.abs(x) == 5 || z == -5 || z == 3);
					if (rib) {
						hub.setBlock(new BlockPos(x, FLOOR_Y + 11, z), quartz, 3);
						if ((x + z) % 2 == 0) {
							hub.setBlock(new BlockPos(x, FLOOR_Y + 12, z), seaLantern, 3);
						}
					} else {
						hub.setBlock(new BlockPos(x, FLOOR_Y + 11, z), skyGlass, 3);
						// Backlit ceiling glow hidden cleanly above glass so the room is bright & warm
						hub.setBlock(new BlockPos(x, FLOOR_Y + 12, z), seaLantern, 3);
					}
				} else {
					boolean crossBeam = (x % 6 == 0) || (z == -2 || z == 5);
					hub.setBlock(new BlockPos(x, roofY, z), crossBeam ? blackBrick : darkTile, 3);
					if (edgeDist >= 3 && (x % 6 == 0) && (z % 5 == 0)) {
						hub.setBlock(new BlockPos(x, FLOOR_Y + 10, z), seaLantern, 3);
					}
				}
			}
		}

		// 5. Suspended atmospheric chandeliers (warm left = FUN, soul blue right = FULL)
		buildChandelier(hub, 6, -2, false);
		buildChandelier(hub, -6, -2, true);

		// 6. Central Sculpted Water Fountain & Glowing Core Pedestal at (0, 65, 2)
		buildCentralFountain(hub, 0, 2);

		// 7. LEFT MONUMENTAL SANCTUM (+X = +6, z = 7..10): "ОБЫЧНЫЙ / ПРИКОЛЫ"
		buildPortalSanctum(
				hub, 6, 7,
				prismarine,
				Blocks.EMERALD_BLOCK.defaultBlockState(),
				quartzPillar,
				seaLantern,
				limeGlass,
				greenGlass,
				seaLantern,
				false
		);

		// 8. RIGHT MONUMENTAL SANCTUM (-X = -6, z = 7..10): "С ДОПОЛНЕНИЯМИ"
		buildPortalSanctum(
				hub, -6, 7,
				blackBrick,
				Blocks.CRYING_OBSIDIAN.defaultBlockState(),
				Blocks.AMETHYST_BLOCK.defaultBlockState(),
				Blocks.SHROOMLIGHT.defaultBlockState(),
				purpleGlass,
				magentaGlass,
				Blocks.AMETHYST_BLOCK.defaultBlockState(),
				true
		);

		// 9. Cozy Side Benches, Lush Planters & Wall Sconces
		for (int side : new int[]{-1, 1}) {
			int px = side * 11;
			// Lush greenery corner planters
			buildPlanter(hub, px, -8, side > 0);
			buildPlanter(hub, side * 11, 8, side > 0);

			// Clean architectural bench bays along side walls
			for (int z = -4; z <= 0; z++) {
				hub.setBlock(new BlockPos(px, FLOOR_Y + 1, z),
						side > 0 ? Blocks.SMOOTH_QUARTZ_STAIRS.defaultBlockState() : Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState(), 3);
			}
			// Warm wall sconces on colonnade pillars
			for (int z : new int[]{-6, -2, 2, 6}) {
				BlockState lantern = side > 0
						? Blocks.LANTERN.defaultBlockState()
						: Blocks.SOUL_LANTERN.defaultBlockState();
				hub.setBlock(new BlockPos(side * 12, FLOOR_Y + 4, z), lantern, 3);
			}
		}

		// Clean rear center divider wall panel between the two sanctums
		for (int y = FLOOR_Y + 1; y <= FLOOR_Y + 7; y++) {
			hub.setBlock(new BlockPos(0, y, 9), quartzPillar, 3);
			hub.setBlock(new BlockPos(-1, y, 9), blackBrick, 3);
			hub.setBlock(new BlockPos(1, y, 9), blackBrick, 3);
		}
		hub.setBlock(new BlockPos(0, FLOOR_Y + 4, 8), seaLantern, 3);
		hub.setBlock(new BlockPos(0, FLOOR_Y + 5, 8), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), 3);

		// Stamp v2 marker so ensureBuilt won't rebuild every tick
		hub.setBlock(marker, chiseledBlack, 3);

		// Spawn crisp holograms
		for (Display.TextDisplay old : hub.getEntitiesOfClass(Display.TextDisplay.class, new AABB(-20, 56, -18, 20, 86, 20))) {
			old.discard();
		}
		spawnHolograms(hub);
	}

	/**
	 * Adds a small marked Arcade entrance pad to an already-built Hub without rebuilding or
	 * relocating anything else. Guarded by its own marker so it runs once per world.
	 */
	public static void ensureArcadeEntrance(ServerLevel hub) {
		if (!hub.getBlockState(ARCADE_MARKER).is(Blocks.GOLD_BLOCK)) {
			BlockState border = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
			BlockState tileA = Blocks.CONCRETE.lightBlue().defaultBlockState();
			BlockState tileB = Blocks.CONCRETE.cyan().defaultBlockState();
			BlockState glow = Blocks.SEA_LANTERN.defaultBlockState();
			for (int x = 4; x <= 8; x++) {
				for (int z = -8; z <= -4; z++) {
					boolean rim = x == 4 || x == 8 || z == -8 || z == -4;
					BlockState floor;
					if (rim) floor = border;
					else if (x == 6 && z == -6) floor = glow;
					else floor = ((x + z) & 1) == 0 ? tileA : tileB;
					hub.setBlock(new BlockPos(x, FLOOR_Y, z), floor, 3);
				}
			}
			// Small arcade arch at the north edge of the pad
			BlockState pillar = Blocks.QUARTZ_PILLAR.defaultBlockState();
			hub.setBlock(new BlockPos(5, FLOOR_Y + 1, -8), pillar, 3);
			hub.setBlock(new BlockPos(5, FLOOR_Y + 2, -8), pillar, 3);
			hub.setBlock(new BlockPos(7, FLOOR_Y + 1, -8), pillar, 3);
			hub.setBlock(new BlockPos(7, FLOOR_Y + 2, -8), pillar, 3);
			hub.setBlock(new BlockPos(6, FLOOR_Y + 3, -8), Blocks.LANTERN.defaultBlockState(), 3);
			hub.setBlock(ARCADE_MARKER, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
		}
		boolean hasLabel = false;
		for (Display.TextDisplay td : hub.getEntitiesOfClass(Display.TextDisplay.class, new AABB(2, 64, -11, 11, 74, -2))) {
			if (td.entityTags().contains(ARCADE_LABEL_TAG)) {
				hasLabel = true;
				break;
			}
		}
		if (!hasLabel) {
			Display.TextDisplay td = EntityTypes.TEXT_DISPLAY.create(hub, EntitySpawnReason.EVENT);
			if (td != null) {
				td.setPos(6.5, FLOOR_Y + 4.6, -6.5);
				td.setText(Component.literal(
						"§b§lАРКАДНАЯ ПЛОЩАДЬ §7(200 бл.)\n§74 мини-игры: TNT Run • Дуэль • Гонки • Осада\n§a▶ Наступи на площадку или §f/arcade plaza"));
				td.setBillboardConstraints(Display.BillboardConstraints.CENTER);
				td.setLineWidth(240);
				td.setBackgroundColor(0xBB081A2E);
				td.setFlags(Display.TextDisplay.FLAG_SHADOW);
				td.addTag(ARCADE_LABEL_TAG);
				hub.addFreshEntity(td);
			}
		}
	}

	private static void buildChandelier(ServerLevel hub, int cx, int cz, boolean soul) {
		BlockState chain = Blocks.IRON_CHAIN.defaultBlockState();
		BlockState frame = soul ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState() : Blocks.DARK_PRISMARINE.defaultBlockState();
		BlockState lamp = (soul ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState().setValue(LanternBlock.HANGING, true);
		hub.setBlock(new BlockPos(cx, FLOOR_Y + 10, cz), chain, 3);
		hub.setBlock(new BlockPos(cx, FLOOR_Y + 9, cz), chain, 3);
		hub.setBlock(new BlockPos(cx, FLOOR_Y + 8, cz), frame, 3);
		for (int[] off : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
			hub.setBlock(new BlockPos(cx + off[0], FLOOR_Y + 8, cz + off[1]), frame, 3);
			hub.setBlock(new BlockPos(cx + off[0], FLOOR_Y + 7, cz + off[1]), lamp, 3);
		}
		hub.setBlock(new BlockPos(cx, FLOOR_Y + 7, cz), Blocks.END_ROD.defaultBlockState(), 3);
	}

	private static void buildCentralFountain(ServerLevel hub, int cx, int cz) {
		BlockState rim = Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState();
		BlockState water = Blocks.WATER.defaultBlockState();
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				int adx = Math.abs(dx);
				int adz = Math.abs(dz);
				if (adx == 2 && adz == 2) continue; // chamfered octagon!
				BlockPos p = new BlockPos(cx + dx, FLOOR_Y + 1, cz + dz);
				if (adx == 2 || adz == 2 || (adx == 1 && adz == 1)) {
					hub.setBlock(p, rim, 3);
				} else if (dx == 0 && dz == 0) {
					hub.setBlock(p, Blocks.QUARTZ_PILLAR.defaultBlockState(), 3);
				} else {
					hub.setBlock(new BlockPos(cx + dx, FLOOR_Y, cz + dz), Blocks.SEA_LANTERN.defaultBlockState(), 3);
					hub.setBlock(p, water, 3);
				}
			}
		}
		hub.setBlock(new BlockPos(cx, FLOOR_Y + 2, cz), Blocks.SEA_LANTERN.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(cx, FLOOR_Y + 3, cz), Blocks.END_ROD.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(cx, FLOOR_Y + 2, cz + 1), Blocks.WATER.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(cx, FLOOR_Y + 2, cz - 1), Blocks.WATER.defaultBlockState(), 3);
	}

	private static void buildPortalSanctum(
			ServerLevel hub, int cx, int frontZ,
			BlockState outer, BlockState accent, BlockState pillar,
			BlockState cornerGlow, BlockState glassA, BlockState glassB,
			BlockState backGlow, boolean abyss
	) {
		// Deep luminous alcove behind portal curtain (z = frontZ + 1 .. frontZ + 2)
		for (int dx = -3; dx <= 3; dx++) {
			for (int y = FLOOR_Y + 1; y <= FLOOR_Y + 7; y++) {
				if (Math.abs(dx) == 3 || y == FLOOR_Y + 7) {
					hub.setBlock(new BlockPos(cx + dx, y, frontZ), (Math.abs(dx) == 3 && y == FLOOR_Y + 7) ? cornerGlow : outer, 3);
					hub.setBlock(new BlockPos(cx + dx, y, frontZ + 1), outer, 3);
					hub.setBlock(new BlockPos(cx + dx, y, frontZ + 2), outer, 3);
					continue;
				}
				// Inner arched frame at frontZ (dx = ±2 or y = 70)
				boolean innerFrame = Math.abs(dx) == 2 || y == FLOOR_Y + 6;
				if (innerFrame) {
					boolean isCorner = Math.abs(dx) == 2 && (y == FLOOR_Y + 1 || y == FLOOR_Y + 6);
					hub.setBlock(new BlockPos(cx + dx, y, frontZ), isCorner ? cornerGlow : accent, 3);
					hub.setBlock(new BlockPos(cx + dx, y, frontZ + 1), accent, 3);
				} else {
					// Open walk-through curtain at frontZ!
					hub.setBlock(new BlockPos(cx + dx, y, frontZ), Blocks.AIR.defaultBlockState(), 3);
					// Stained glass energy veil at frontZ + 1
					hub.setBlock(new BlockPos(cx + dx, y, frontZ + 1), ((dx + y) & 1) == 0 ? glassA : glassB, 3);
				}
				// Glowing wall behind glass veil for intense radial depth!
				hub.setBlock(new BlockPos(cx + dx, y, frontZ + 2),
						(Math.abs(dx) <= 1 && y >= FLOOR_Y + 2 && y <= FLOOR_Y + 5) ? backGlow : accent, 3);
			}
			// Luminous sill threshold
			hub.setBlock(new BlockPos(cx + dx, FLOOR_Y, frontZ), Math.abs(dx) <= 1 ? cornerGlow : accent, 3);
			hub.setBlock(new BlockPos(cx + dx, FLOOR_Y, frontZ + 1), glassA, 3);
		}

		// Decorative flanking pedestals on both sides of the arch
		for (int side : new int[]{-1, 1}) {
			int px = cx + side * 3;
			hub.setBlock(new BlockPos(px, FLOOR_Y + 1, frontZ - 1), outer, 3);
			if (abyss) {
				hub.setBlock(new BlockPos(px, FLOOR_Y + 2, frontZ - 1),
						side > 0 ? Blocks.AMETHYST_CLUSTER.defaultBlockState() : Blocks.SOUL_LANTERN.defaultBlockState(), 3);
			} else {
				hub.setBlock(new BlockPos(px, FLOOR_Y + 2, frontZ - 1),
						side > 0 ? Blocks.LANTERN.defaultBlockState() : Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState(), 3);
			}
			hub.setBlock(new BlockPos(px, FLOOR_Y + 2, frontZ), pillar, 3);
			hub.setBlock(new BlockPos(px, FLOOR_Y + 3, frontZ), pillar, 3);
			hub.setBlock(new BlockPos(px, FLOOR_Y + 4, frontZ), pillar, 3);
		}
	}

	private static void buildPlanter(ServerLevel hub, int x, int z, boolean lush) {
		hub.setBlock(new BlockPos(x, FLOOR_Y + 1, z), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(x, FLOOR_Y + 1, z), lush ? Blocks.MOSS_BLOCK.defaultBlockState() : Blocks.SCULK.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(x, FLOOR_Y + 2, z),
				lush ? Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState() : Blocks.AMETHYST_CLUSTER.defaultBlockState(), 3);
		if (lush) {
			hub.setBlock(new BlockPos(x, FLOOR_Y + 3, z), Blocks.AZALEA_LEAVES.defaultBlockState(), 3);
		}
	}

	private static final String HUB_LABEL_TAG = "smarthorde_hub_label";

	private static void deduplicateHolograms(ServerLevel hub) {
		var list = hub.getEntitiesOfClass(Display.TextDisplay.class, new AABB(-18, 60, -14, 18, 84, 16),
				td -> !td.entityTags().contains(ARCADE_LABEL_TAG));
		int tagged = 0;
		for (var td : list) {
			if (td.entityTags().contains(HUB_LABEL_TAG)) tagged++;
		}
		if (list.size() != 3 || tagged != 3) {
			for (var td : list) {
				td.discard();
			}
			spawnHolograms(hub);
		}
	}

	private static void spawnHolograms(ServerLevel hub) {
		spawnLabel(hub, 0.5, FLOOR_Y + 5.1, 2.5, Component.literal(
				"§b§lSMART HORDE\n§7Выбери режим игры — войди в портал\n§8или введи §f/mode §8• §f/hub"
		), 0xBB091124);

		spawnLabel(hub, 6.5, FLOOR_Y + 8.3, 6.8, Component.literal(
				"§a§lОБЫЧНЫЙ / ПРИКОЛЫ\n§7Новый чистый мир + машины, дроны,\n§7веб-шутер (60), глайдер, волк, оружие\n§a▶ Зайди в портал"
		), 0xBB072415);

		spawnLabel(hub, -5.5, FLOOR_Y + 8.3, 6.8, Component.literal(
				"§d§lС ДОПОЛНЕНИЯМИ\n§7Новый полный мир: 11 симбиотов,\n§7улей, лабы, бедствия, боссы, чёрная дыра\n§d▶ Зайди в портал"
		), 0xBB230829);
	}

	private static void spawnLabel(ServerLevel hub, double x, double y, double z, Component text, int bgColor) {
		Display.TextDisplay td = EntityTypes.TEXT_DISPLAY.create(hub, EntitySpawnReason.EVENT);
		if (td == null) return;
		td.setPos(x, y, z);
		td.setText(text);
		td.setBillboardConstraints(Display.BillboardConstraints.CENTER);
		td.setLineWidth(260);
		td.setBackgroundColor(bgColor);
		td.setFlags(Display.TextDisplay.FLAG_SHADOW);
		td.addTag(HUB_LABEL_TAG);
		hub.addFreshEntity(td);
	}

	public static void tickParticles(ServerLevel hub) {
		long gt = hub.getGameTime();
		if (gt % 100 == 0) {
			deduplicateHolograms(hub);
		}
		if (gt % 4 != 0) return;

		double t = gt * 0.14;
		// Left Emerald Fun portal swirling veil
		for (int i = 0; i < 5; i++) {
			double px = 6.5 + (Math.sin(t + i * 1.25) * 1.45);
			double py = 65.5 + ((gt * 0.08 + i * 0.85) % 4.3);
			hub.sendParticles(new DustParticleOptions(0x28FF7E, 1.45f), px, py, 7.1, 1, 0.08, 0.08, 0.06, 0.0);
		}
		if (gt % 12 == 0) {
			hub.sendParticles(ParticleTypes.HAPPY_VILLAGER, 6.5, 67.5, 7.0, 4, 1.2, 1.4, 0.25, 0.02);
			hub.sendParticles(ParticleTypes.END_ROD, 0.5, 67.6, 2.5, 1, 0.45, 0.15, 0.45, 0.01);
		}

		// Right Abyss/Symbiote Full-Mod portal swirling veil
		for (int i = 0; i < 5; i++) {
			double px = -5.5 + (Math.cos(t + i * 1.25) * 1.45);
			double py = 65.5 + ((gt * 0.08 + i * 0.85) % 4.3);
			hub.sendParticles(new DustParticleOptions(0xC048FF, 1.45f), px, py, 7.1, 1, 0.08, 0.08, 0.06, 0.0);
		}
		if (gt % 12 == 0) {
			hub.sendParticles(ParticleTypes.PORTAL, -5.5, 67.5, 7.0, 8, 1.2, 1.4, 0.25, 0.14);
		}
		// Arcade pad soft cyan/red pulse
		if (gt % 8 == 0) {
			hub.sendParticles(new DustParticleOptions(0x35D6FF, 1.1f), 6.5, FLOOR_Y + 0.25, -5.5, 6, 1.6, 0.05, 1.6, 0.0);
			hub.sendParticles(new DustParticleOptions(0xFF4D5E, 1.1f), 6.5, FLOOR_Y + 0.35, -5.5, 3, 1.1, 0.05, 1.1, 0.0);
		}
	}
}

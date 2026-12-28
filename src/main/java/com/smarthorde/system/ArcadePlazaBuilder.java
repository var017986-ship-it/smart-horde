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
 * Option A Circular Arcade Plaza built inside smarthorde:hub at z = +200 (~206 blocks from Hub spawn!).
 * Features 4 monumental themed portals with recognizable 3D miniature voxel preview models:
 *   - (+12, 200): TNT Run          (miniature 3-layer crumbling TNT tower)
 *   - (+9,  212): Дуэль с ИИ       (miniature arena podium + sword/shield monolith)
 *   - (-9,  212): Гонки на свиньях (cute blocky pink voxel pig on checkered track)
 *   - (-12, 200): Осада Арены      (miniature fortified wall + iron bars + symbiote crystal)
 * Plus a glowing return pad at (0, 184) back to the main Hub hall!
 */
public final class ArcadePlazaBuilder {
	public static final int FLOOR_Y = 64;
	public static final int CENTER_X = 0;
	public static final int CENTER_Z = 200;
	public static final double SPAWN_X = 0.5;
	public static final double SPAWN_Y = 65.0;
	public static final double SPAWN_Z = 186.5;

	public static final AABB RETURN_TO_HUB_BOX = new AABB(-2.2, 64.5, 181.5, 2.8, 67.5, 184.5);
	public static final AABB PORTAL_TNT_BOX = new AABB(10.0, 64.5, 197.5, 14.5, 70.0, 202.5);
	public static final AABB PORTAL_DUEL_BOX = new AABB(6.5, 64.5, 209.5, 11.5, 70.0, 214.5);
	public static final AABB PORTAL_RACE_BOX = new AABB(-11.5, 64.5, 209.5, -6.5, 70.0, 214.5);
	public static final AABB PORTAL_SIEGE_BOX = new AABB(-14.5, 64.5, 197.5, -10.0, 70.0, 202.5);

	private static final BlockPos MARKER = new BlockPos(CENTER_X, FLOOR_Y - 2, CENTER_Z);
	private static final String LABEL_TAG = "smarthorde_plaza_label";

	private ArcadePlazaBuilder() {}

	public static void ensureBuilt(ServerLevel hub) {
		if (hub.getBlockState(MARKER).is(Blocks.EMERALD_BLOCK)) {
			if (hub.getEntitiesOfClass(Display.TextDisplay.class, new AABB(-22, 62, 178, 22, 82, 224)).isEmpty()) {
				spawnLabels(hub);
			}
			return;
		}

		BlockState air = Blocks.AIR.defaultBlockState();
		BlockState basalt = Blocks.SMOOTH_BASALT.defaultBlockState();
		BlockState deepslate = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
		BlockState tile = Blocks.DEEPSLATE_TILES.defaultBlockState();
		BlockState quartz = Blocks.SMOOTH_QUARTZ.defaultBlockState();
		BlockState blackBrick = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
		BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
		BlockState cyanGlass = Blocks.STAINED_GLASS.cyan().defaultBlockState();

		// 1. Clear circular volume & lay sleek concentric circular plaza (r = 19)
		int rMax = 19;
		for (int dx = -rMax - 2; dx <= rMax + 2; dx++) {
			for (int dz = -rMax - 2; dz <= rMax + 2; dz++) {
				double dist = Math.sqrt(dx * dx + dz * dz);
				int x = CENTER_X + dx;
				int z = CENTER_Z + dz;
				for (int y = FLOOR_Y + 1; y <= FLOOR_Y + 11; y++) {
					hub.setBlock(new BlockPos(x, y, z), air, 3);
				}
				if (dist > rMax + 0.4) continue;

				hub.setBlock(new BlockPos(x, FLOOR_Y - 1, z), basalt, 3);
				BlockState floor;
				if (dist >= rMax - 0.8) {
					floor = blackBrick;
					hub.setBlock(new BlockPos(x, FLOOR_Y + 1, z), blackBrick, 3);
					if ((Math.abs(dx) + Math.abs(dz)) % 4 == 0) {
						hub.setBlock(new BlockPos(x, FLOOR_Y + 2, z), Blocks.QUARTZ_PILLAR.defaultBlockState(), 3);
						hub.setBlock(new BlockPos(x, FLOOR_Y + 3, z), Blocks.LANTERN.defaultBlockState(), 3);
					} else {
						hub.setBlock(new BlockPos(x, FLOOR_Y + 2, z), Blocks.STAINED_GLASS_PANE.lightBlue().defaultBlockState(), 3);
					}
				} else if (dist >= 15.5) {
					floor = tile;
				} else if (Math.abs(dist - 10.5) < 0.85) {
					hub.setBlock(new BlockPos(x, FLOOR_Y - 1, z), seaLantern, 3);
					floor = cyanGlass;
				} else if (dist < 4.5) {
					floor = dist < 2.2 ? quartz : deepslate;
				} else {
					floor = (Math.abs(dx) <= 1 || Math.abs(dz) <= 1) ? quartz : deepslate;
				}
				hub.setBlock(new BlockPos(x, FLOOR_Y, z), floor, 3);
			}
		}

		// Radial walkway accents to all 4 portals
		layGlowStrip(hub, 4, 200, 11, 200, Blocks.STAINED_GLASS.red().defaultBlockState());
		layGlowStrip(hub, -11, 200, -4, 200, Blocks.STAINED_GLASS.purple().defaultBlockState());
		for (int i = 3; i <= 10; i++) {
			setGlowTile(hub, i, 200 + i, Blocks.STAINED_GLASS.orange().defaultBlockState());
			setGlowTile(hub, -i, 200 + i, Blocks.STAINED_GLASS.lime().defaultBlockState());
		}

		// Central Plaza Beacon Monument
		hub.setBlock(new BlockPos(0, FLOOR_Y, 200), seaLantern, 3);
		hub.setBlock(new BlockPos(0, FLOOR_Y + 1, 200), Blocks.QUARTZ_PILLAR.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(0, FLOOR_Y + 2, 200), Blocks.SEA_LANTERN.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(0, FLOOR_Y + 3, 200), Blocks.END_ROD.defaultBlockState(), 3);
		for (int[] off : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
			hub.setBlock(new BlockPos(off[0], FLOOR_Y + 1, 200 + off[1]), Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState(), 3);
		}

		// Return-to-Hub glowing pad at North edge (0, 64, 183)
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				int rx = dx, rz = 183 + dz;
				hub.setBlock(new BlockPos(rx, FLOOR_Y - 1, rz), seaLantern, 3);
				hub.setBlock(new BlockPos(rx, FLOOR_Y, rz),
						(dx == 0 && dz == 0) ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.STAINED_GLASS.lightBlue().defaultBlockState(), 3);
				hub.setBlock(new BlockPos(rx, FLOOR_Y + 1, rz), air, 3);
				hub.setBlock(new BlockPos(rx, FLOOR_Y + 2, rz), air, 3);
			}
		}
		hub.setBlock(new BlockPos(-2, FLOOR_Y + 1, 182), Blocks.QUARTZ_PILLAR.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(2, FLOOR_Y + 1, 182), Blocks.QUARTZ_PILLAR.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(-2, FLOOR_Y + 2, 182), Blocks.LANTERN.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(2, FLOOR_Y + 2, 182), Blocks.LANTERN.defaultBlockState(), 3);

		// 4 Monumental Portals + Distinct 3D Voxel Preview Models!
		buildArchNS(hub, 12, 200, Blocks.CONCRETE.red().defaultBlockState(), Blocks.CONCRETE.white().defaultBlockState(),
				Blocks.SEA_LANTERN.defaultBlockState(), Blocks.STAINED_GLASS.red().defaultBlockState());
		buildTntPreviewModel(hub, 10, 200);

		buildArchEW(hub, 9, 212, Blocks.GOLD_BLOCK.defaultBlockState(), Blocks.DEEPSLATE_BRICKS.defaultBlockState(),
				Blocks.SHROOMLIGHT.defaultBlockState(), Blocks.STAINED_GLASS.orange().defaultBlockState());
		buildDuelPreviewModel(hub, 7, 210);

		buildArchEW(hub, -9, 212, Blocks.EMERALD_BLOCK.defaultBlockState(), Blocks.CONCRETE.white().defaultBlockState(),
				Blocks.SEA_LANTERN.defaultBlockState(), Blocks.STAINED_GLASS.lime().defaultBlockState());
		buildPigPreviewModel(hub, -7, 210);

		buildArchNS(hub, -12, 200, Blocks.CRYING_OBSIDIAN.defaultBlockState(), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(),
				Blocks.AMETHYST_BLOCK.defaultBlockState(), Blocks.STAINED_GLASS.purple().defaultBlockState());
		buildSiegePreviewModel(hub, -10, 200);

		hub.setBlock(MARKER, Blocks.EMERALD_BLOCK.defaultBlockState(), 3);

		for (Display.TextDisplay old : hub.getEntitiesOfClass(Display.TextDisplay.class, new AABB(-22, 62, 178, 22, 82, 224))) {
			if (old.entityTags().contains(LABEL_TAG)) old.discard();
		}
		spawnLabels(hub);
	}

	private static void layGlowStrip(ServerLevel hub, int x0, int z0, int x1, int z1, BlockState glass) {
		for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
			for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
				setGlowTile(hub, x, z, glass);
			}
		}
	}

	private static void setGlowTile(ServerLevel hub, int x, int z, BlockState glass) {
		hub.setBlock(new BlockPos(x, FLOOR_Y - 1, z), Blocks.SEA_LANTERN.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(x, FLOOR_Y, z), glass, 3);
	}

	/** Portal opening faces West/East (along Z). */
	private static void buildArchNS(ServerLevel hub, int cx, int cz, BlockState primary, BlockState accent, BlockState glow, BlockState glass) {
		int backX = cx > 0 ? cx + 1 : cx - 1;
		for (int dz = -2; dz <= 2; dz++) {
			for (int dy = 1; dy <= 5; dy++) {
				boolean rim = Math.abs(dz) == 2 || dy == 5;
				BlockPos p = new BlockPos(cx, FLOOR_Y + dy, cz + dz);
				BlockPos pb = new BlockPos(backX, FLOOR_Y + dy, cz + dz);
				if (rim) {
					boolean corner = Math.abs(dz) == 2 && (dy == 1 || dy == 5);
					hub.setBlock(p, corner ? glow : primary, 3);
					hub.setBlock(pb, accent, 3);
				} else {
					hub.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
					hub.setBlock(pb, glass, 3);
				}
			}
			hub.setBlock(new BlockPos(cx, FLOOR_Y, cz + dz), Math.abs(dz) <= 1 ? glow : accent, 3);
		}
	}

	/** Portal opening faces North/South (along X). */
	private static void buildArchEW(ServerLevel hub, int cx, int cz, BlockState primary, BlockState accent, BlockState glow, BlockState glass) {
		int backZ = cz + 1;
		for (int dx = -2; dx <= 2; dx++) {
			for (int dy = 1; dy <= 5; dy++) {
				boolean rim = Math.abs(dx) == 2 || dy == 5;
				BlockPos p = new BlockPos(cx + dx, FLOOR_Y + dy, cz);
				BlockPos pb = new BlockPos(cx + dx, FLOOR_Y + dy, backZ);
				if (rim) {
					boolean corner = Math.abs(dx) == 2 && (dy == 1 || dy == 5);
					hub.setBlock(p, corner ? glow : primary, 3);
					hub.setBlock(pb, accent, 3);
				} else {
					hub.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
					hub.setBlock(pb, glass, 3);
				}
			}
			hub.setBlock(new BlockPos(cx + dx, FLOOR_Y, cz), Math.abs(dx) <= 1 ? glow : accent, 3);
		}
	}

	// --- Recognizable 3D Miniature Voxel Preview Models next to each Portal ---

	private static void buildTntPreviewModel(ServerLevel hub, int x, int z) {
		// Floating mini 3-tier TNT Run crumbling tower beside portal!
		hub.setBlock(new BlockPos(x, FLOOR_Y + 1, z - 2), Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(x, FLOOR_Y + 2, z - 2), Blocks.TNT.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(x, FLOOR_Y + 1, z + 2), Blocks.CONCRETE.red().defaultBlockState(), 3);
		hub.setBlock(new BlockPos(x, FLOOR_Y + 2, z + 2), Blocks.CONCRETE.white().defaultBlockState(), 3);
		hub.setBlock(new BlockPos(x, FLOOR_Y + 3, z + 2), Blocks.TNT.defaultBlockState(), 3);
	}

	private static void buildDuelPreviewModel(ServerLevel hub, int x, int z) {
		// Mini colosseum duel pedestal with glowing anvil/diamond blocks
		hub.setBlock(new BlockPos(x + 3, FLOOR_Y + 1, z), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(x + 3, FLOOR_Y + 2, z), Blocks.DIAMOND_BLOCK.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(x + 3, FLOOR_Y + 3, z), Blocks.SOUL_LANTERN.defaultBlockState(), 3);
	}

	private static void buildPigPreviewModel(ServerLevel hub, int x, int z) {
		// Cute mini pink pig voxel statue + checkered finish line!
		BlockState pink = Blocks.CONCRETE.pink().defaultBlockState();
		BlockState black = Blocks.CONCRETE.black().defaultBlockState();
		BlockState white = Blocks.CONCRETE.white().defaultBlockState();
		hub.setBlock(new BlockPos(x - 3, FLOOR_Y, z), black, 3);
		hub.setBlock(new BlockPos(x - 4, FLOOR_Y, z), white, 3);
		hub.setBlock(new BlockPos(x - 3, FLOOR_Y + 1, z), pink, 3);
		hub.setBlock(new BlockPos(x - 3, FLOOR_Y + 2, z), pink, 3);
		hub.setBlock(new BlockPos(x - 3, FLOOR_Y + 2, z - 1), Blocks.CONCRETE.magenta().defaultBlockState(), 3); // snout!
		hub.setBlock(new BlockPos(x - 3, FLOOR_Y + 3, z), Blocks.GOLD_BLOCK.defaultBlockState(), 3); // golden racing crown
	}

	private static void buildSiegePreviewModel(ServerLevel hub, int x, int z) {
		// Mini fortified bastion + glowing symbiote crystal
		hub.setBlock(new BlockPos(x, FLOOR_Y + 1, z - 2), Blocks.SCULK.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(x, FLOOR_Y + 2, z - 2), Blocks.IRON_BARS.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(x, FLOOR_Y + 3, z - 2), Blocks.AMETHYST_CLUSTER.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(x, FLOOR_Y + 1, z + 2), Blocks.CRYING_OBSIDIAN.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(x, FLOOR_Y + 2, z + 2), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false), 3);
	}

	private static void spawnLabels(ServerLevel hub) {
		addLabel(hub, 0.5, FLOOR_Y + 4.8, 200.5, "§b§lПЛОЩАДЬ МИНИ-ИГР\n§74 режима • ставки • приглашения друзей\n§8Команда: §f/arcade invite <ник> <режим>", 0xBB091224);
		addLabel(hub, 0.5, FLOOR_Y + 3.2, 183.0, "§e§l← НАЗАД В ХАБ\n§7Наступи или введи §f/hub", 0xBB201908);
		addLabel(hub, 11.5, FLOOR_Y + 6.4, 200.5, "§c§lTNT RUN\n§7Ставь предмет → выбирай приз\n§7Рушащиеся этажи + боты", 0xBB29080B);
		addLabel(hub, 9.5, FLOOR_Y + 6.4, 211.5, "§6§lДУЭЛЬ С ИИ\n§74 сложности (Новичок → Чемпион)\n§7Щит, лук, комбо • со ставкой", 0xBB261806);
		addLabel(hub, -8.5, FLOOR_Y + 6.4, 211.5, "§a§lГОНКИ НА СВИНЬЯХ\n§7Огромная трасса • мост • тоннель • развилка\n§7Чекпоинты • 2 круга • со ставкой", 0xBB082614);
		addLabel(hub, -11.5, FLOOR_Y + 6.4, 200.5, "§d§lОСАДА АРЕНЫ\n§7Кооп-волны • монеты • магазин\n§7Покупка оружия, еды и симбиотов + боссы!", 0xBB220829);
	}

	private static void addLabel(ServerLevel hub, double x, double y, double z, String text, int bg) {
		Display.TextDisplay td = EntityTypes.TEXT_DISPLAY.create(hub, EntitySpawnReason.EVENT);
		if (td == null) return;
		td.setPos(x, y, z);
		td.setText(Component.literal(text));
		td.setBillboardConstraints(Display.BillboardConstraints.CENTER);
		td.setLineWidth(250);
		td.setBackgroundColor(bg);
		td.setFlags(Display.TextDisplay.FLAG_SHADOW);
		td.addTag(LABEL_TAG);
		hub.addFreshEntity(td);
	}

	public static void tickParticles(ServerLevel hub) {
		long gt = hub.getGameTime();
		if (gt % 6 != 0) return;
		double t = gt * 0.12;
		hub.sendParticles(new DustParticleOptions(0xFF4254, 1.3f), 11.8, 66.8 + Math.sin(t) * 0.9, 200.5, 2, 0.2, 0.6, 1.1, 0.0);
		hub.sendParticles(new DustParticleOptions(0xFFB328, 1.3f), 9.5, 66.8 + Math.cos(t) * 0.9, 211.8, 2, 1.1, 0.6, 0.2, 0.0);
		hub.sendParticles(new DustParticleOptions(0x28FF7E, 1.3f), -8.5, 66.8 + Math.sin(t + 1) * 0.9, 211.8, 2, 1.1, 0.6, 0.2, 0.0);
		hub.sendParticles(new DustParticleOptions(0xC048FF, 1.3f), -11.8, 66.8 + Math.cos(t + 1) * 0.9, 200.5, 2, 0.2, 0.6, 1.1, 0.0);
		if (gt % 18 == 0) {
			hub.sendParticles(ParticleTypes.END_ROD, 0.5, 67.5, 200.5, 2, 0.5, 0.25, 0.5, 0.01);
		}
	}
}

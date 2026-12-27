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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Builds the sleek, indestructible Smart Horde Hub Lobby inside smarthorde:hub.
 * Facing South (+Z) from spawn (0.5, 65.0, -4.5):
 *   - LEFT  (+X = +6, z = +5): Emerald/Lime portal -> "ОБЫЧНЫЙ / ПРИКОЛЫ" (FUN mode)
 *   - RIGHT (-X = -6, z = +5): Crimson/Amethyst portal -> "С ДОПОЛНЕНИЯМИ" (FULL mode)
 */
public final class HubWorldBuilder {
	public static final int FLOOR_Y = 64;
	public static final double SPAWN_X = 0.5;
	public static final double SPAWN_Y = 65.0;
	public static final double SPAWN_Z = -4.5;

	public static final AABB FUN_PORTAL_BOX = new AABB(4.5, 64.5, 3.8, 7.5, 69.5, 6.2);
	public static final AABB FULL_PORTAL_BOX = new AABB(-7.5, 64.5, 3.8, -4.5, 69.5, 6.2);

	private HubWorldBuilder() {}

	public static void ensureBuilt(ServerLevel hub) {
		BlockPos marker = new BlockPos(0, FLOOR_Y, 0);
		if (hub.getBlockState(marker).is(Blocks.SEA_LANTERN)) {
			// Verify holograms exist (survives entity clears)
			if (hub.getEntitiesOfClass(Display.TextDisplay.class, new AABB(-14, 62, -10, 14, 75, 14)).isEmpty()) {
				spawnHolograms(hub);
			}
			return;
		}

		BlockState baseFloor = Blocks.SMOOTH_QUARTZ.defaultBlockState();
		BlockState darkFloor = Blocks.DEEPSLATE_TILES.defaultBlockState();
		BlockState border = Blocks.POLISHED_BLACKSTONE.defaultBlockState();
		BlockState glassWall = Blocks.STAINED_GLASS_PANE.lightBlue().defaultBlockState();
		BlockState barrier = Blocks.BARRIER.defaultBlockState();
		BlockState light = Blocks.SEA_LANTERN.defaultBlockState();

		// Clear interior air and lay symmetrical platform x=[-11..11], z=[-8..9]
		for (int x = -11; x <= 11; x++) {
			for (int z = -8; z <= 9; z++) {
				for (int y = FLOOR_Y + 1; y <= FLOOR_Y + 8; y++) {
					hub.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 3);
				}

				boolean isEdge = Math.abs(x) == 11 || z == -8 || z == 9;
				boolean isCorner = Math.abs(x) >= 10 && (z <= -7 || z >= 8);
				if (isCorner) {
					hub.setBlock(new BlockPos(x, FLOOR_Y, z), Blocks.AIR.defaultBlockState(), 3);
					continue;
				}

				if (isEdge) {
					hub.setBlock(new BlockPos(x, FLOOR_Y, z), border, 3);
					hub.setBlock(new BlockPos(x, FLOOR_Y + 1, z), border, 3);
					hub.setBlock(new BlockPos(x, FLOOR_Y + 2, z), glassWall, 3);
					hub.setBlock(new BlockPos(x, FLOOR_Y + 3, z), barrier, 3);
					hub.setBlock(new BlockPos(x, FLOOR_Y + 4, z), barrier, 3);
				} else {
					boolean checker = ((x + z) & 1) == 0;
					BlockState tile = checker ? baseFloor : darkFloor;
					// Subtle glowing runner lanes leading toward both portals
					if (x == 0 && z == 0) {
						tile = light;
					} else if (x >= 4 && x <= 8 && z >= -2 && z <= 7) {
						tile = (x == 6 && z < 4) ? light : Blocks.DEEPSLATE_TILES.defaultBlockState();
					} else if (x <= -4 && x >= -8 && z >= -2 && z <= 7) {
						tile = (x == -6 && z < 4) ? light : Blocks.DEEPSLATE_TILES.defaultBlockState();
					} else if ((Math.abs(x) == 2 && z >= -6 && z <= 3) || (z == -2 && Math.abs(x) <= 6)) {
						tile = Blocks.QUARTZ_BRICKS.defaultBlockState();
					}
					hub.setBlock(new BlockPos(x, FLOOR_Y, z), tile, 3);
				}
			}
		}

		// Accent floor strips under each portal
		for (int z = -2; z <= 4; z++) {
			hub.setBlock(new BlockPos(6, FLOOR_Y, z), (z % 2 == 0) ? Blocks.EMERALD_BLOCK.defaultBlockState() : Blocks.SEA_LANTERN.defaultBlockState(), 3);
			hub.setBlock(new BlockPos(-6, FLOOR_Y, z), (z % 2 == 0) ? Blocks.CRYING_OBSIDIAN.defaultBlockState() : Blocks.AMETHYST_BLOCK.defaultBlockState(), 3);
		}

		// Glowing spawn compass pad around (0, FLOOR_Y, -4)
		hub.setBlock(new BlockPos(0, FLOOR_Y, -4), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(1, FLOOR_Y, -4), light, 3);
		hub.setBlock(new BlockPos(-1, FLOOR_Y, -4), light, 3);
		hub.setBlock(new BlockPos(0, FLOOR_Y, -3), light, 3);
		hub.setBlock(new BlockPos(0, FLOOR_Y, -5), light, 3);

		// Center welcome pillar with subtle light
		hub.setBlock(new BlockPos(0, FLOOR_Y + 1, 6), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(0, FLOOR_Y + 2, 6), Blocks.LODESTONE.defaultBlockState(), 3);
		hub.setBlock(new BlockPos(0, FLOOR_Y + 3, 6), Blocks.BEACON.defaultBlockState(), 3);
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				hub.setBlock(new BlockPos(dx, FLOOR_Y + 2, 6 + dz), dx == 0 && dz == 0 ? Blocks.IRON_BLOCK.defaultBlockState() : Blocks.SMOOTH_QUARTZ.defaultBlockState(), 3);
			}
		}

		// Decorative glass skylight canopy beams (still shows starry/blue Hub sky!)
		for (int x = -10; x <= 10; x++) {
			if (Math.abs(x) == 10 || x == 0) {
				for (int z = -7; z <= 8; z++) {
					hub.setBlock(new BlockPos(x, FLOOR_Y + 7, z), Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState(), 3);
				}
			}
		}

		// LEFT PORTAL (+X = +6, z = 5): Emerald/Lime — "ОБЫЧНЫЙ / ПРИКОЛЫ"
		buildPortalArch(
				hub, 6, 5,
				Blocks.EMERALD_BLOCK.defaultBlockState(),
				Blocks.SEA_LANTERN.defaultBlockState(),
				Blocks.STAINED_GLASS_PANE.lime().defaultBlockState()
		);

		// RIGHT PORTAL (-X = -6, z = 5): Obsidian/Amethyst — "С ДОПОЛНЕНИЯМИ"
		buildPortalArch(
				hub, -6, 5,
				Blocks.CRYING_OBSIDIAN.defaultBlockState(),
				Blocks.AMETHYST_BLOCK.defaultBlockState(),
				Blocks.STAINED_GLASS_PANE.purple().defaultBlockState()
		);

		// Remove old holograms & spawn fresh crisp floating TextDisplays
		for (Display.TextDisplay old : hub.getEntitiesOfClass(Display.TextDisplay.class, new AABB(-20, 58, -20, 20, 80, 20))) {
			old.discard();
		}
		spawnHolograms(hub);
	}

	private static void buildPortalArch(ServerLevel hub, int cx, int z, BlockState frame, BlockState cornerLight, BlockState innerPane) {
		for (int dx = -2; dx <= 2; dx++) {
			for (int dy = 1; dy <= 5; dy++) {
				BlockPos p = new BlockPos(cx + dx, FLOOR_Y + dy, z);
				boolean outerX = Math.abs(dx) == 2;
				boolean topY = dy == 5;
				if (outerX || topY) {
					boolean isCorner = outerX && (dy == 1 || topY);
					hub.setBlock(p, isCorner ? cornerLight : frame, 3);
				} else {
					// Keep inner walk-through non-solid? Use light glow air so players step smoothly inside!
					// Side thin glow trim at dx==±1? No — pure glowing particle wall so player walks straight through!
					hub.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
				}
			}
			// Base sill glowing frame
			hub.setBlock(new BlockPos(cx + dx, FLOOR_Y, z), Math.abs(dx) <= 1 ? cornerLight : frame, 3);
		}
		// Side accent glass pillars behind the arch for depth
		for (int dy = 1; dy <= 4; dy++) {
			hub.setBlock(new BlockPos(cx - 2, FLOOR_Y + dy, z + 1), innerPane, 3);
			hub.setBlock(new BlockPos(cx + 2, FLOOR_Y + dy, z + 1), innerPane, 3);
		}
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = 1; dy <= 4; dy++) {
				hub.setBlock(new BlockPos(cx + dx, FLOOR_Y + dy, z + 1), innerPane, 3);
			}
		}
	}

	private static void spawnHolograms(ServerLevel hub) {
		spawnLabel(hub, 0.5, FLOOR_Y + 4.8, 6.5, Component.literal(
				"§b§lSMART HORDE\n§7Выбери режим игры — войди в портал\n§8или введи §f/mode §8/ §f/hub"
		), 0xAA0A1024);

		spawnLabel(hub, 6.5, FLOOR_Y + 6.4, 5.0, Component.literal(
				"§a§lОБЫЧНЫЙ / ПРИКОЛЫ\n§7Чистый мир + машины, дроны, паутина,\n§7глайдер, волк, оружие, броня Старка\n§a▶ Зайди в портал"
		), 0xAA082616);

		spawnLabel(hub, -5.5, FLOOR_Y + 6.4, 5.0, Component.literal(
				"§c§lС ДОПОЛНЕНИЯМИ\n§7Полный мод: симбиоты, пауки, мимики,\n§7бедствия, война, боссы и чёрная дыра\n§d▶ Зайди в портал"
		), 0xAA240A24);
	}

	private static void spawnLabel(ServerLevel hub, double x, double y, double z, Component text, int bgColor) {
		Display.TextDisplay td = EntityTypes.TEXT_DISPLAY.create(hub, EntitySpawnReason.EVENT);
		if (td == null) return;
		td.setPos(x, y, z);
		td.setText(text);
		td.setBillboardConstraints(Display.BillboardConstraints.CENTER);
		td.setLineWidth(260);
		td.setBackgroundColor(bgColor);
		td.setFlags((byte) (Display.TextDisplay.FLAG_SHADOW));
		hub.addFreshEntity(td);
	}

	public static void tickParticles(ServerLevel hub) {
		long gt = hub.getGameTime();
		if (gt % 4 != 0) return;

		double t = gt * 0.14;
		// Left Emerald/Lime Fun portal swirling particles
		for (int i = 0; i < 4; i++) {
			double px = 6.0 + (Math.sin(t + i * 1.57) * 1.15);
			double py = 65.5 + ((gt * 0.08 + i * 0.9) % 3.6);
			hub.sendParticles(new DustParticleOptions(0x28FF7E, 1.35f), px, py, 5.2, 1, 0.06, 0.06, 0.06, 0.0);
		}
		if (gt % 12 == 0) {
			hub.sendParticles(ParticleTypes.HAPPY_VILLAGER, 6.5, 67.0, 5.1, 3, 1.0, 1.2, 0.25, 0.02);
		}

		// Right Crimson/Purple Full-Mod portal swirling particles
		for (int i = 0; i < 4; i++) {
			double px = -6.0 + (Math.cos(t + i * 1.57) * 1.15);
			double py = 65.5 + ((gt * 0.08 + i * 0.9) % 3.6);
			hub.sendParticles(new DustParticleOptions(0xB832FF, 1.35f), px, py, 5.2, 1, 0.06, 0.06, 0.06, 0.0);
		}
		if (gt % 12 == 0) {
			hub.sendParticles(ParticleTypes.PORTAL, -5.5, 67.0, 5.1, 6, 1.0, 1.2, 0.25, 0.12);
		}
	}
}

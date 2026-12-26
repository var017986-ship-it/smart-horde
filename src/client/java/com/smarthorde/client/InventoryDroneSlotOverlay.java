package com.smarthorde.client;

import com.smarthorde.network.DroneSlotPayload;
import com.smarthorde.network.DroneSyncPayload;
import com.smarthorde.registry.ModItems;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Field;

/**
 * Adds a real clickable 18x18 Drone Equipment Slot directly inside the player's
 * Inventory Screen (above the Shield / offhand slot at leftPos+77, topPos+43!).
 */
public final class InventoryDroneSlotOverlay {
	public static boolean hasDrone = false;
	public static int droneType = 0;
	public static int respawnSecs = 0;

	private static Field leftPosField;
	private static Field topPosField;
	private static boolean reflectionReady = false;

	private InventoryDroneSlotOverlay() {
	}

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(DroneSyncPayload.TYPE, (payload, context) -> {
			context.client().execute(() -> {
				hasDrone = payload.hasDrone();
				droneType = payload.droneType();
				respawnSecs = payload.respawnSecs();
			});
		});

		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof InventoryScreen inv)) {
				return;
			}
			// Request fresh Drone Slot status whenever inventory opens
			ClientPlayNetworking.send(new DroneSlotPayload(0));

			ScreenEvents.afterExtract(screen).register((scr, g, mouseX, mouseY, tickDelta) -> {
				int sx = getLeftPos(inv) + 77;
				int sy = getTopPos(inv) + 43;
				drawDroneSlot(g, client, sx, sy, mouseX, mouseY);
			});

			ScreenMouseEvents.allowMouseClick(screen).register((scr, click) -> {
				int sx = getLeftPos(inv) + 77;
				int sy = getTopPos(inv) + 43;
				double mx = click.x();
				double my = click.y();
				if (mx >= sx && mx < sx + 18 && my >= sy && my < sy + 18) {
					ClientPlayNetworking.send(new DroneSlotPayload(1));
					return false; // consume click cleanly!
				}
				return true;
			});
		});
	}

	private static void drawDroneSlot(GuiGraphicsExtractor g, Minecraft client, int x, int y, int mouseX, int mouseY) {
		// Authentic beveled Minecraft 18x18 inventory slot frame!
		g.fill(x, y, x + 18, y + 18, 0xFF373737);
		g.fill(x + 1, y + 1, x + 18, y + 18, 0xFFFFFFFF);
		g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);

		boolean hovered = mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18;
		if (hovered) {
			g.fill(x + 1, y + 1, x + 17, y + 17, 0x80FFFFFF);
		}

		if (hasDrone) {
			var icon = switch (droneType) {
				case 1 -> ModItems.LASER_DRONE_ITEM;
				case 2 -> ModItems.GRENADE_DRONE_ITEM;
				case 3 -> ModItems.SAW_DRONE_ITEM;
				case 4 -> ModItems.HEALER_DRONE_ITEM;
				case 5 -> ModItems.MINER_DRONE_ITEM;
				default -> ModItems.TURRET_DRONE_ITEM;
			};
			g.item(new ItemStack(icon), x + 1, y + 1);
			if (respawnSecs > 0) {
				g.fill(x + 1, y + 1, x + 17, y + 17, 0x99201010);
				g.centeredText(client.font, String.valueOf(respawnSecs), x + 9, y + 5, 0xFFFFD84D);
			}
		} else {
			// Crisp mini drone silhouette placeholder icon inside empty slot!
			g.fill(x + 3, y + 5, x + 8, y + 6, 0xFF626262);   // left rotor
			g.fill(x + 10, y + 5, x + 15, y + 6, 0xFF626262); // right rotor
			g.fill(x + 6, y + 7, x + 12, y + 11, 0xFF5A5A5A); // chassis
			g.fill(x + 8, y + 8, x + 10, y + 10, 0xFF424242); // lens socket
			g.fill(x + 8, y + 11, x + 10, y + 14, 0xFF5A5A5A);// barrel
		}

		if (hovered) {
			String name = switch (droneType) {
				case 1 -> "§cЛазерный Дрон";
				case 2 -> "§6Дрон-Гранатомётчик";
				case 3 -> "§eДрон-Пила";
				case 4 -> "§aДрон-Хильщик";
				case 5 -> "§6Дрон-Добыватель";
				default -> "§bДрон-Турель";
			};
			Component tip = hasDrone
					? (respawnSecs > 0
					? Component.literal(name + " §e(сборка: " + respawnSecs + "с)")
					: Component.literal(name + " §a[Активен] §7(клик — снять)"))
					: Component.literal("§bСлот Дрона §7(кликни с дроном в руке/инвентаре)");
			int tw = client.font.width(tip) + 8;
			int tx = x + 22;
			int ty = y + 2;
			g.fill(tx - 2, ty - 2, tx + tw, ty + 12, 0xF0100010);
			g.fill(tx - 1, ty - 1, tx + tw - 1, ty + 11, 0xFF280050);
			g.fill(tx, ty, tx + tw - 2, ty + 10, 0xF0100010);
			g.text(client.font, tip, tx + 3, ty + 1, 0xFFFFFFFF);
		}
	}

	private static void initReflection() {
		if (reflectionReady) return;
		reflectionReady = true;
		try {
			leftPosField = AbstractContainerScreen.class.getDeclaredField("leftPos");
			leftPosField.setAccessible(true);
			topPosField = AbstractContainerScreen.class.getDeclaredField("topPos");
			topPosField.setAccessible(true);
		} catch (Exception ignored) {
		}
	}

	private static int getLeftPos(InventoryScreen screen) {
		initReflection();
		if (leftPosField != null) {
			try {
				return leftPosField.getInt(screen);
			} catch (Exception ignored) {
			}
		}
		return (screen.width - 176) / 2;
	}

	private static int getTopPos(InventoryScreen screen) {
		initReflection();
		if (topPosField != null) {
			try {
				return topPosField.getInt(screen);
			} catch (Exception ignored) {
			}
		}
		return (screen.height - 166) / 2;
	}
}

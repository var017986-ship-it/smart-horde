package com.smarthorde.client.arcade;

import com.smarthorde.network.BuySiegeItemPayload;
import com.smarthorde.network.OpenSiegeShopPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Visual Arena Siege Shopkeeper Villager GUI (right-click the Shopkeeper Villager in Siege!).
 * Replaces typing /arcade buy commands with instant clickable cards & live coin balance.
 */
public class SiegeShopScreen extends Screen {
	private record ShopOffer(String key, String name, int cost, String hint) {}

	private static final ShopOffer[] TAB_GEAR = {
			new ShopOffer("food", "Стейки ×6", 35, "Сытная еда"),
			new ShopOffer("potion", "Лечение + Реген", 55, "Полный хил"),
			new ShopOffer("buff", "Сила + Скорость", 90, "60 сек бафф"),
			new ShopOffer("gapple", "Золотые ябл. ×2", 85, "Реген + щит"),
			new ShopOffer("egapple", "Чар-яблоко ×1", 260, "Спасение"),
			new ShopOffer("shield", "Боевой щит", 45, "Блок урона"),
			new ShopOffer("iron", "Железный меч", 65, "База"),
			new ShopOffer("bow", "Лук + 32 стрелы", 95, "Дальний бой"),
			new ShopOffer("diamond", "Алмазный меч", 220, "Выше урон"),
			new ShopOffer("netherite", "Незерит. меч", 480, "Топ клинок")
	};

	private static final ShopOffer[] TAB_DEFENSE = {
			new ShopOffer("turret", "Турель (≤3, магаз.)", 240, "Перезарядка 3с"),
			new ShopOffer("barricade", "Энерго-Стена 30с", 90, "Барьер 5×2"),
			new ShopOffer("frost_trap", "Крио-Ловушка", 100, "Стан на 6с"),
			new ShopOffer("emp_mine", "ЭМИ-Шокволна", 130, "Снять взлом+стан"),
			new ShopOffer("heal_beacon", "Маяк Лечения 25с", 140, "+HP вокруг"),
			new ShopOffer("tesla", "Катушка Тесла ≤2", 290, "Цепная молния"),
			new ShopOffer("golem", "Голем-Страж ≤2", 260, "Союзник-танк"),
			new ShopOffer("ammo_boost", "Разгон Турелей", 160, "Починка+скорость"),
			new ShopOffer("airstrike", "Орбит. Удар", 210, "Сброс по толпе"),
			new ShopOffer("wall_repair", "Аптечка + Щит", 180, "Хил+Абсорб+рем.")
	};

	private static final ShopOffer[] TAB_SPECIAL = {
			new ShopOffer("armor_iron", "Железная броня", 140, "Полный сет"),
			new ShopOffer("armor_diamond", "Алмазная броня", 360, "Полный сет"),
			new ShopOffer("armor_netherite", "Незерит. броня", 680, "Макс. защита"),
			new ShopOffer("shadow", "Клинок Тени", 380, "Рывок x2"),
			new ShopOffer("scythe", "Коса Заражения", 460, "15 HP урона"),
			new ShopOffer("venom", "Симбиот: Веном", 420, "Реальный костюм"),
			new ShopOffer("carnage", "Симбиот: Карнаж", 620, "Реальный костюм"),
			new ShopOffer("scorn", "Симбиот: Скорн", 780, "Реальный костюм"),
			new ShopOffer("hybrid", "Гибрид 4-в-1", 1100, "Реальный костюм")
	};

	private int coins;
	private int wave;
	private boolean inBreak;
	private int tab = 0; // 0 = Gear, 1 = Defense, 2 = Armor & Real Symbiotes

	private int panelW = 408;
	private int panelH = 200;
	private int leftX;
	private int topY;

	public SiegeShopScreen(OpenSiegeShopPayload payload) {
		super(Component.literal("Торговец Арены"));
		this.coins = payload.coins();
		this.wave = payload.wave();
		this.inBreak = payload.inBreak();
	}

	public void update(OpenSiegeShopPayload payload) {
		this.coins = payload.coins();
		this.wave = payload.wave();
		this.inBreak = payload.inBreak();
		this.rebuildWidgets();
	}

	@Override
	protected void init() {
		this.clearWidgets();
		panelW = Math.min(416, Math.max(300, this.width - 12));
		panelH = Math.min(200, Math.max(165, this.height - 8));
		leftX = (this.width - panelW) / 2;
		topY = Math.max(4, (this.height - panelH) / 2);

		int bx = leftX + 10;
		int bw = panelW - 20;
		int third = (bw - 8) / 3;
		int half = (bw - 6) / 2;

		// 3 Category Tabs (fits cleanly at 1920x1001 GUI Scale 4!)
		this.addRenderableWidget(Button.builder(
				Component.literal((tab == 0 ? "§a§l▶ " : "§7") + "Оружие / Еда"),
				b -> { tab = 0; rebuildWidgets(); }
		).bounds(bx, topY + 29, third, 17).build());

		this.addRenderableWidget(Button.builder(
				Component.literal((tab == 1 ? "§b§l▶ " : "§7") + "Защита (Деф)"),
				b -> { tab = 1; rebuildWidgets(); }
		).bounds(bx + third + 4, topY + 29, third, 17).build());

		this.addRenderableWidget(Button.builder(
				Component.literal((tab == 2 ? "§d§l▶ " : "§7") + "Броня / Симбиоты"),
				b -> { tab = 2; rebuildWidgets(); }
		).bounds(bx + (third + 4) * 2, topY + 29, bw - (third + 4) * 2, 17).build());

		// 2x5 offer grid
		ShopOffer[] list = switch (tab) {
			case 1 -> TAB_DEFENSE;
			case 2 -> TAB_SPECIAL;
			default -> TAB_GEAR;
		};
		int colW = (bw - 8) / 2;
		int startY = topY + 50;
		for (int i = 0; i < list.length; i++) {
			ShopOffer o = list[i];
			int col = i % 2;
			int row = i / 2;
			int x = bx + col * (colW + 8);
			int y = startY + row * 20;
			boolean afford = coins >= o.cost();
			String priceCol = afford ? "§a" : "§c";
			Button btn = Button.builder(
					Component.literal((afford ? "§f" : "§8") + o.name() + " " + priceCol + "[" + o.cost() + "м]"),
					b -> ClientPlayNetworking.send(new BuySiegeItemPayload(o.key()))
			).bounds(x, y, colW, 18).build();
			btn.active = afford;
			this.addRenderableWidget(btn);
		}

		// Bottom row: Radio + Close
		int footY = topY + panelH - 22;
		this.addRenderableWidget(Button.builder(Component.literal("§d♪ Радио [N]"), b ->
				this.minecraft.gui.setScreen(new ArcadeRadioScreen())
		).bounds(bx, footY, half, 17).build());

		this.addRenderableWidget(Button.builder(Component.literal("§7Закрыть [ESC]"), b -> this.onClose())
				.bounds(bx + half + 6, footY, bw - half - 6, 17).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor gg, int mouseX, int mouseY, float delta) {
		gg.fillGradient(0, 0, this.width, this.height, 0xC6070B16, 0xDC120A22);
		gg.fill(leftX, topY, leftX + panelW, topY + panelH, 0xEE0C1020);
		gg.fill(leftX, topY, leftX + panelW, topY + 3, 0xFFF5B727);
		gg.outline(leftX, topY, panelW, panelH, 0xCCF5B727);

		gg.centeredText(this.font, "§6§lТОРГОВЕЦ АРЕНЫ §7• Волна §f" + Math.max(1, wave), this.width / 2, topY + 7, 0xFFFFFFFF);
		String status = inBreak ? "§aПерерыв между волнами" : "§cИдёт бой!";
		gg.centeredText(this.font, "§eМонеты: §6§l" + coins + "  §8|  " + status, this.width / 2, topY + 18, 0xFFFFE599);

		super.extractRenderState(gg, mouseX, mouseY, delta);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}

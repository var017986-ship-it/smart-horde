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
			new ShopOffer("food", "Стейки ×8", 15, "Сытная еда"),
			new ShopOffer("potion", "Мгновенное лечение", 25, "Полный хил"),
			new ShopOffer("buff", "Зелье Силы+Скорости", 35, "60 сек бафф"),
			new ShopOffer("gapple", "Золотые яблоки ×3", 40, "Реген + щит"),
			new ShopOffer("egapple", "Чар-яблоко ×1", 95, "Экстренное спасение"),
			new ShopOffer("shield", "Боевой щит", 20, "Блок урона"),
			new ShopOffer("iron", "Железный меч", 35, "Базовое оружие"),
			new ShopOffer("bow", "Лук + 32 стрелы", 45, "Дальний бой"),
			new ShopOffer("diamond", "Алмазный меч", 80, "Высокий урон"),
			new ShopOffer("netherite", "Незеритовый меч", 140, "Топовый клинок")
	};

	private static final ShopOffer[] TAB_SPECIAL = {
			new ShopOffer("armor_iron", "Железная броня", 50, "Полный сет"),
			new ShopOffer("armor_diamond", "Алмазная броня", 110, "Полный сет"),
			new ShopOffer("armor_netherite", "Незеритовая броня", 180, "Макс. защита"),
			new ShopOffer("turret", "Авто-Турель (360°)", 90, "Ставь на арену!"),
			new ShopOffer("shadow", "Клинок Тени", 130, "Рывок и удар x2"),
			new ShopOffer("scythe", "Коса Заражения", 160, "15 HP урона"),
			new ShopOffer("venom", "Симбиот: Веном", 120, "Сила на матч"),
			new ShopOffer("carnage", "Симбиот: Карнаж", 170, "Мощный урон"),
			new ShopOffer("scorn", "Симбиот: Скорн", 220, "Кибер-сила"),
			new ShopOffer("hybrid", "Симбиот: Гибрид", 300, "Убер-режим 4-в-1")
	};

	private int coins;
	private int wave;
	private boolean inBreak;
	private int tab = 0; // 0 = Gear & Food, 1 = Armor, Turret & Symbiotes

	private int panelW = 396;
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
		panelW = Math.min(410, Math.max(300, this.width - 14));
		panelH = Math.min(200, Math.max(165, this.height - 8));
		leftX = (this.width - panelW) / 2;
		topY = Math.max(4, (this.height - panelH) / 2);

		int bx = leftX + 10;
		int bw = panelW - 20;
		int half = (bw - 6) / 2;

		// Category Tabs
		this.addRenderableWidget(Button.builder(
				Component.literal((tab == 0 ? "§a§l▶ " : "§7") + "Оружие и Еда"),
				b -> { tab = 0; rebuildWidgets(); }
		).bounds(bx, topY + 29, half, 17).build());

		this.addRenderableWidget(Button.builder(
				Component.literal((tab == 1 ? "§d§l▶ " : "§7") + "Броня, Турель и Симбиоты"),
				b -> { tab = 1; rebuildWidgets(); }
		).bounds(bx + half + 6, topY + 29, bw - half - 6, 17).build());

		// 2x5 offer grid
		ShopOffer[] list = tab == 0 ? TAB_GEAR : TAB_SPECIAL;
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

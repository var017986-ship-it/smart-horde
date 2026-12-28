package com.smarthorde.client.arcade;

import com.smarthorde.network.StartDuelPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Interactive AI Duel Arena Setup GUI:
 * Lets the player pick Opponent Fighter, PvP Kit Style, and Difficulty before entering the Colosseum!
 */
public class DuelSetupScreen extends Screen {
	private record Option(String id, String label, String desc) {}

	private static final Option[] FIGHTERS = {
			new Option("spartan", "Спартанец-Житель", "Мастер щита и меча, тактичный PvP-противник"),
			new Option("buff", "Качок-Житель", "Тяжёлый боец с мощными прыжками и сокрушительными ударами"),
			new Option("scientist", "Зомби-Учёный", "Экзокостюм, таранные рывки и броски"),
			new Option("gigachad", "Гигачад-Зомби", "Быстрый чемпион ближнего боя с мощной аурой"),
			new Option("symbiote", "Симбиот-Охотник", "Опасный симбиот с 3D-захватами и атаками"),
			new Option("random", "Случайный боец", "Сюрприз — выпадает любой из 5 бойцов арены!")
	};

	private static final Option[] KITS = {
			new Option("classic", "Классика (Меч + Щит + Лук)", "Сбалансированный PvP: меч, щит, лук, стрелы и золотые яблоки"),
			new Option("axe", "Топор и Щит (Axe PvP)", "Тяжёлый боевой топор для пробития щита + арбалет"),
			new Option("netherite", "Незерит Pro (+ зелья)", "Фулл-незерит, зелья Силы и Скорости, золотые яблоки"),
			new Option("symbiote", "Симбиот-Бой", "Усиленная оболочка симбиота на матч + быстрый клинок"),
			new Option("ranged", "Дальний бой (Лук + Трезубец)", "Сильный лук, арбалет, трезубец и зелья скорости")
	};

	private static final Option[] DIFFS = {
			new Option("easy", "§aЛёгкая (Новичок)", "Невысокое HP врага, без хилок — для разминки"),
			new Option("normal", "§eОбычная (Боец)", "Честный бой 1-на-1, 1 лечение у противника"),
			new Option("hard", "§6Сложная (Ветеран)", "Высокое HP, сильная броня и 2 лечения"),
			new Option("extreme", "§cЭкстремальная (Чемпион)", "Босс-уровень: максимум HP, незерит и 3 лечения!")
	};

	private int fighterIdx = 0;
	private int kitIdx = 0;
	private int diffIdx = 1;

	private int panelW = 390;
	private int panelH = 196;
	private int leftX;
	private int topY;

	public DuelSetupScreen() {
		super(Component.literal("Дуэль с ИИ — Настройка боя"));
	}

	@Override
	protected void init() {
		this.clearWidgets();
		panelW = Math.min(400, Math.max(280, this.width - 16));
		panelH = Math.min(196, Math.max(150, this.height - 10));
		leftX = (this.width - panelW) / 2;
		topY = Math.max(5, (this.height - panelH) / 2);

		int bx = leftX + 12;
		int bw = panelW - 24;
		int y = topY + 30;

		// 1. Fighter selector
		this.addRenderableWidget(Button.builder(
				Component.literal("§6Противник: §f" + FIGHTERS[fighterIdx].label()),
				b -> { fighterIdx = (fighterIdx + 1) % FIGHTERS.length; rebuildWidgets(); }
		).bounds(bx, y, bw, 18).build());
		y += 32;

		// 2. PvP Kit selector
		this.addRenderableWidget(Button.builder(
				Component.literal("§bТип PvP: §f" + KITS[kitIdx].label()),
				b -> { kitIdx = (kitIdx + 1) % KITS.length; rebuildWidgets(); }
		).bounds(bx, y, bw, 18).build());
		y += 32;

		// 3. Difficulty selector
		this.addRenderableWidget(Button.builder(
				Component.literal("§eСложность: " + DIFFS[diffIdx].label()),
				b -> { diffIdx = (diffIdx + 1) % DIFFS.length; rebuildWidgets(); }
		).bounds(bx, y, bw, 18).build());

		// Action buttons pinned safely inside bottom margin
		int btnY = topY + panelH - 44;
		int half = (bw - 8) / 2;
		this.addRenderableWidget(Button.builder(Component.literal("§a§l▶ В БОЙ!"), b -> {
			ClientPlayNetworking.send(new StartDuelPayload(
					FIGHTERS[fighterIdx].id(),
					KITS[kitIdx].id(),
					DIFFS[diffIdx].id()
			));
			this.onClose();
		}).bounds(bx, btnY, half, 18).build());

		this.addRenderableWidget(Button.builder(Component.literal("§7Отмена"), b -> this.onClose())
				.bounds(bx + half + 8, btnY, bw - half - 8, 18).build());

		this.addRenderableWidget(Button.builder(Component.literal("§d♪ Открыть Радио [N]"), b ->
				this.minecraft.gui.setScreen(new ArcadeRadioScreen())
		).bounds(bx, topY + panelH - 22, bw, 16).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor gg, int mouseX, int mouseY, float delta) {
		gg.fillGradient(0, 0, this.width, this.height, 0xCC0A0710, 0xE01A0C16);
		gg.fill(leftX, topY, leftX + panelW, topY + panelH, 0xEE140C14);
		gg.fill(leftX, topY, leftX + panelW, topY + 3, 0xFFFF9A2E);
		gg.outline(leftX, topY, panelW, panelH, 0xCCFF9A2E);

		gg.centeredText(this.font, "§6§lДУЭЛЬ С ИИ — КОЛИЗЕЙ", this.width / 2, topY + 7, 0xFFFFFFFF);
		gg.centeredText(this.font, "§7Выбери бойца, стиль PvP и сложность", this.width / 2, topY + 18, 0xFFD8C2A8);

		gg.centeredText(this.font, "§7" + FIGHTERS[fighterIdx].desc(), this.width / 2, topY + 50, 0xFFC5C9D6);
		gg.centeredText(this.font, "§7" + KITS[kitIdx].desc(), this.width / 2, topY + 82, 0xFFC5C9D6);
		gg.centeredText(this.font, "§7" + DIFFS[diffIdx].desc(), this.width / 2, topY + 114, 0xFFC5C9D6);

		super.extractRenderState(gg, mouseX, mouseY, delta);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}

package com.smarthorde.client;

import com.smarthorde.network.SelectModePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Sleek translucent Mode Selection GUI shown on first join into Hub or via /mode. */
public class ModeSelectScreen extends Screen {
	private final String currentMode;
	private final boolean firstJoin;
	private int cardW = 192;
	private int cardH = 152;
	private int gap = 16;

	public ModeSelectScreen(String currentMode, boolean firstJoin) {
		super(Component.literal("Выбор режима — Smart Horde"));
		this.currentMode = currentMode == null ? "hub" : currentMode;
		this.firstJoin = firstJoin;
	}

	@Override
	protected void init() {
		int totalW = cardW * 2 + gap;
		int leftX = (this.width - totalW) / 2;
		int rightX = leftX + cardW + gap;
		int topY = Math.max(46, (this.height - cardH) / 2 - 4);
		int btnY = topY + cardH - 28;

		this.addRenderableWidget(Button.builder(
				Component.literal("fun".equals(currentMode) ? "§a✔ Вы здесь: Приколы" : "§a▶ Играть: Приколы"),
				btn -> choose("fun")
		).bounds(leftX + 12, btnY, cardW - 24, 20).build());

		this.addRenderableWidget(Button.builder(
				Component.literal("full".equals(currentMode) ? "§d✔ Вы здесь: Дополнения" : "§d▶ С дополнениями"),
				btn -> choose("full")
		).bounds(rightX + 12, btnY, cardW - 24, 20).build());

		this.addRenderableWidget(Button.builder(
				Component.literal(firstJoin ? "§7Пройти к порталам в Хабе" : "§7Вернуться в Хаб"),
				btn -> {
					if (!firstJoin && !"hub".equals(currentMode)) {
						ClientPlayNetworking.send(new SelectModePayload("hub"));
					}
					this.onClose();
				}
		).bounds((this.width - 176) / 2, topY + cardH + 14, 176, 20).build());
	}

	private void choose(String mode) {
		ClientPlayNetworking.send(new SelectModePayload(mode));
		this.onClose();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor gg, int mouseX, int mouseY, float delta) {
		// Translucent gradient backdrop so Hub portals glow behind the menu
		gg.fillGradient(0, 0, this.width, this.height, 0xCC060914, 0xDD0C1226);

		int totalW = cardW * 2 + gap;
		int leftX = (this.width - totalW) / 2;
		int rightX = leftX + cardW + gap;
		int topY = Math.max(46, (this.height - cardH) / 2 - 4);

		// Header
		gg.centeredText(this.font, "§b§lSMART HORDE", this.width / 2, topY - 30, 0xFFFFFFFF);
		gg.centeredText(this.font, "§7Выбери, куда пойдёшь играть", this.width / 2, topY - 17, 0xFFB8C6E8);

		// Left Card: FUN ("Обычный / Приколы")
		boolean hoverFun = mouseX >= leftX && mouseX <= leftX + cardW && mouseY >= topY && mouseY <= topY + cardH;
		gg.fill(leftX, topY, leftX + cardW, topY + cardH, hoverFun ? 0xEE0B291B : 0xDD081E15);
		gg.fill(leftX, topY, leftX + cardW, topY + 3, 0xFF28FF7E);
		gg.outline(leftX, topY, cardW, cardH, hoverFun ? 0xFF4BFF98 : 0xAA28FF7E);
		gg.centeredText(this.font, "§a§lОБЫЧНЫЙ / ПРИКОЛЫ", leftX + cardW / 2, topY + 12, 0xFFFFFFFF);
		gg.text(this.font, "§f• §7Новый чистый мир выживания", leftX + 12, topY + 32, 0xFFE2F5EA);
		gg.text(this.font, "§f• §7Машины, буры, катера", leftX + 12, topY + 46, 0xFFE2F5EA);
		gg.text(this.font, "§f• §76 дронов, глайдер, волк", leftX + 12, topY + 60, 0xFFE2F5EA);
		gg.text(this.font, "§f• §7Веб-шутер (60), оружие", leftX + 12, topY + 74, 0xFFE2F5EA);
		gg.text(this.font, "§f• §7Сохранение инвентаря", leftX + 12, topY + 88, 0xFFE2F5EA);
		gg.text(this.font, "§a✖ §8Без симбиотов и бедствий", leftX + 12, topY + 105, 0xFF8DD9AD);

		// Right Card: FULL ("С дополнениями")
		boolean hoverFull = mouseX >= rightX && mouseX <= rightX + cardW && mouseY >= topY && mouseY <= topY + cardH;
		gg.fill(rightX, topY, rightX + cardW, topY + cardH, hoverFull ? 0xEE2B0E38 : 0xDD1C0926);
		gg.fill(rightX, topY, rightX + cardW, topY + 3, 0xFFC048FF);
		gg.outline(rightX, topY, cardW, cardH, hoverFull ? 0xFFD97BFF : 0xAAB832FF);
		gg.centeredText(this.font, "§d§lС ДОПОЛНЕНИЯМИ", rightX + cardW / 2, topY + 12, 0xFFFFFFFF);
		gg.text(this.font, "§f• §7Новый мир с дополнениями", rightX + 12, topY + 32, 0xFFF2E2FA);
		gg.text(this.font, "§f• §711 симбиотов, улей, 5 лаб", rightX + 12, topY + 46, 0xFFF2E2FA);
		gg.text(this.font, "§f• §7Редкие пауки, мимики", rightX + 12, topY + 60, 0xFFF2E2FA);
		gg.text(this.font, "§f• §7Война, торнадо, метели", rightX + 12, topY + 74, 0xFFF2E2FA);
		gg.text(this.font, "§f• §7Грендель, Налл, keepInv", rightX + 12, topY + 88, 0xFFF2E2FA);
		gg.text(this.font, "§c⚡ §dЧёрная дыра и орбиталка", rightX + 12, topY + 105, 0xFFDF9DFF);

		// Footer note
		gg.centeredText(this.font, "§8Инвентарь, опыт и способности отдельные для каждого режима • /hub — выход в Хаб",
				this.width / 2, topY + cardH + 42, 0xFF9AA8C7);

		super.extractRenderState(gg, mouseX, mouseY, delta);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}

package com.smarthorde.client.update;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class UpdateAvailableScreen extends Screen {
	private final Screen parent;
	private final SmartHordeUpdater.UpdateInfo info;

	private Button actionBtn;
	private Button laterBtn;
	private volatile String status = "";
	private volatile boolean downloading = false;
	private volatile boolean readyToRestart = false;

	public UpdateAvailableScreen(Screen parent, SmartHordeUpdater.UpdateInfo info) {
		super(Component.literal("Smart Horde Update"));
		this.parent = parent;
		this.info = info;
	}

	@Override
	protected void init() {
		int cx = this.width / 2;
		int cy = this.height / 2;

		this.actionBtn = this.addRenderableWidget(
				Button.builder(Component.literal("Скачать и обновить"), btn -> onActionClicked())
						.bounds(cx - 105, cy + 32, 210, 20)
						.build()
		);
		this.laterBtn = this.addRenderableWidget(
				Button.builder(Component.literal("Позже"), btn -> onClose())
						.bounds(cx - 105, cy + 56, 210, 20)
						.build()
		);
	}

	private void onActionClicked() {
		Minecraft mc = Minecraft.getInstance();
		if (this.readyToRestart) {
			mc.stop();
			return;
		}
		if (this.downloading) {
			return;
		}
		this.downloading = true;
		this.actionBtn.active = false;
		this.laterBtn.active = false;

		SmartHordeUpdater.downloadAndInstall(
				this.info,
				msg -> mc.execute(() -> this.status = msg),
				() -> mc.execute(() -> {
					this.downloading = false;
					this.readyToRestart = true;
					this.status = "§aГотово! Перезапусти Minecraft для установки.";
					this.actionBtn.setMessage(Component.literal("Закрыть Minecraft"));
					this.actionBtn.active = true;
					this.laterBtn.setMessage(Component.literal("Закрыть окно"));
					this.laterBtn.active = true;
				}),
				err -> mc.execute(() -> {
					this.downloading = false;
					this.status = err;
					this.actionBtn.active = true;
					this.laterBtn.active = true;
				})
		);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		g.fill(0, 0, this.width, this.height, 0xCC0D0E14);
		int cx = this.width / 2;
		int cy = this.height / 2;

		g.fill(cx - 155, cy - 82, cx + 155, cy + 88, 0xEE1B1D26);
		g.fill(cx - 155, cy - 82, cx + 155, cy - 80, 0xFFFFB732);

		g.centeredText(this.font, Component.literal("§6§lДоступна новая версия Smart Horde!"), cx, cy - 66, 0xFFFFFFFF);
		String current = SmartHordeUpdater.getCurrentVersion();
		g.centeredText(this.font, Component.literal("§7У вас: §c" + current + "   §7→   §7Новая: §a" + this.info.version()), cx, cy - 44, 0xFFFFFFFF);

		if (this.info.changelog() != null && !this.info.changelog().isBlank()) {
			String note = this.info.changelog();
			if (note.length() > 48) {
				note = note.substring(0, 48) + "...";
			}
			g.centeredText(this.font, Component.literal("§f" + note), cx, cy - 20, 0xFFE0E0E0);
		}
		if (!this.status.isBlank()) {
			g.centeredText(this.font, Component.literal(this.status), cx, cy + 6, 0xFFFFFFFF);
		} else {
			g.centeredText(this.font, Component.literal("§7Скачать новую версию прямо сейчас?"), cx, cy + 6, 0xFFCCCCCC);
		}

		super.extractRenderState(g, mouseX, mouseY, partialTick);
	}

	@Override
	public void onClose() {
		SmartHordeUpdater.dismiss();
		Minecraft.getInstance().gui.setScreen(this.parent);
	}
}

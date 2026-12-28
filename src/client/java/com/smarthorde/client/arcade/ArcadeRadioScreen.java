package com.smarthorde.client.arcade;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Sleek Neon Arcade Radio player GUI (opened anytime via hotkey N or /radio). */
public class ArcadeRadioScreen extends Screen {
	private int panelW = 340;
	private int panelH = 200;
	private int leftX;
	private int topY;

	public ArcadeRadioScreen() {
		super(Component.literal("Радио Аркады"));
	}

	@Override
	protected void init() {
		this.clearWidgets();
		panelW = Math.min(350, Math.max(260, this.width - 16));
		panelH = Math.min(200, Math.max(170, this.height - 8));
		leftX = (this.width - panelW) / 2;
		topY = Math.max(4, (this.height - panelH) / 2);

		int bx = leftX + 12;
		int bw = panelW - 24;
		int y = topY + 32;

		// 4 track selection buttons
		String curId = ArcadeRadioClient.getCurrentTrackId();
		boolean muted = ArcadeRadioClient.isMuted();
		for (ArcadeRadioClient.Track t : ArcadeRadioClient.TRACKS) {
			boolean playing = !muted && t.id().equals(curId);
			String prefix = playing ? "§a▶ " : "§7♪ ";
			this.addRenderableWidget(Button.builder(
					Component.literal(prefix + "§f" + t.titleRu() + " §8(" + t.styleRu() + ")"),
					b -> {
						ArcadeRadioClient.selectTrack(t.id());
						this.rebuildWidgets();
					}
			).bounds(bx, y, bw, 17).build());
			y += 19;
		}

		y += 4;
		// Transport controls: Prev | Play/Pause | Next
		int third = (bw - 8) / 3;
		this.addRenderableWidget(Button.builder(Component.literal("§e⏮ Пред."), b -> {
			ArcadeRadioClient.prevTrack();
			this.rebuildWidgets();
		}).bounds(bx, y, third, 17).build());

		this.addRenderableWidget(Button.builder(
				Component.literal(ArcadeRadioClient.isMuted() ? "§a▶ Вкл" : "§c⏸ Пауза"),
				b -> {
					ArcadeRadioClient.toggleMute();
					this.rebuildWidgets();
				}
		).bounds(bx + third + 4, y, third, 17).build());

		this.addRenderableWidget(Button.builder(Component.literal("§eСлед. ⏭"), b -> {
			ArcadeRadioClient.nextTrack();
			this.rebuildWidgets();
		}).bounds(bx + (third + 4) * 2, y, bw - (third + 4) * 2, 17).build());

		y += 20;
		int half = (bw - 6) / 2;
		this.addRenderableWidget(Button.builder(
				Component.literal("§bГромкость: §f" + ArcadeRadioClient.getVolumePercent() + "%"),
				b -> {
					ArcadeRadioClient.cycleVolume();
					this.rebuildWidgets();
				}
		).bounds(bx, y, half, 17).build());

		this.addRenderableWidget(Button.builder(
				Component.literal("§dАвто-смена: " + (ArcadeRadioClient.isAutoSwitch() ? "§aВКЛ" : "§cВЫКЛ")),
				b -> {
					ArcadeRadioClient.toggleAutoSwitch();
					this.rebuildWidgets();
				}
		).bounds(bx + half + 6, y, bw - half - 6, 17).build());

		this.addRenderableWidget(Button.builder(Component.literal("§7Закрыть [ESC]"), b -> this.onClose())
				.bounds(bx, topY + panelH - 33, bw, 16).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor gg, int mouseX, int mouseY, float delta) {
		gg.fillGradient(0, 0, this.width, this.height, 0xC8050814, 0xDC110A24);
		gg.fill(leftX, topY, leftX + panelW, topY + panelH, 0xEC0B1022);
		gg.fill(leftX, topY, leftX + panelW, topY + 3, 0xFFE84AFF);
		gg.outline(leftX, topY, panelW, panelH, 0xCCE84AFF);

		gg.centeredText(this.font, "§d§l♪ РАДИО АРКАДЫ", this.width / 2, topY + 7, 0xFFFFFFFF);
		ArcadeRadioClient.Track cur = ArcadeRadioClient.getCurrentTrack();
		String nowText = ArcadeRadioClient.isMuted()
				? "§cНа паузе — выбери любой трек ниже"
				: (cur == null ? "§7Не играет — выбери трек ниже" : "§aСейчас играет: §f" + cur.titleRu());
		gg.centeredText(this.font, nowText, this.width / 2, topY + 18, 0xFFD4E2FF);
		gg.centeredText(this.font, "§8Music: Kevin MacLeod (incompetech.com) • CC-BY 4.0", this.width / 2, topY + panelH - 12, 0xFF8896B5);

		super.extractRenderState(gg, mouseX, mouseY, delta);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}

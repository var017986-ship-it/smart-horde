package com.smarthorde.client;

import com.smarthorde.network.OpenConfigPayload;
import com.smarthorde.network.SaveConfigPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** Dark-translucent in-game OP configuration screen opened via /smarthorde config. */
public class SmartHordeConfigScreen extends Screen {
	private boolean enableDisasters;
	private boolean enableSymbioteBosses;
	private boolean enableVehicles;
	private boolean enableStickySpiderWall;
	private boolean enableArcade;
	private double redSpiderChance;
	private double organicSpiderChance;
	private double mimicSpawnChance;
	private double gigachadNaturalChance;

	private static final double[] RED_STEPS = {0.0, 0.005, 0.01, 0.02, 0.05, 0.10};
	private static final double[] ORG_STEPS = {0.0, 0.0005, 0.001, 0.005, 0.01, 0.02};
	private static final double[] MIMIC_STEPS = {0.0, 0.01, 0.022, 0.05, 0.10, 0.20};
	private static final double[] GIGA_STEPS = {0.0, 0.01, 0.03, 0.05, 0.10, 0.20};

	public SmartHordeConfigScreen(OpenConfigPayload payload) {
		super(Component.translatable("config.smarthorde.title"));
		this.enableDisasters = payload.enableDisasters();
		this.enableSymbioteBosses = payload.enableSymbioteBosses();
		this.enableVehicles = payload.enableVehicles();
		this.enableStickySpiderWall = payload.enableStickySpiderWall();
		this.enableArcade = payload.enableArcade();
		this.redSpiderChance = payload.redSpiderChance();
		this.organicSpiderChance = payload.organicSpiderChance();
		this.mimicSpawnChance = payload.mimicSpawnChance();
		this.gigachadNaturalChance = payload.gigachadNaturalChance();
	}

	@Override
	protected void init() {
		this.clearWidgets();
		int panelW = 360;
		int panelH = Math.min(194, Math.max(160, this.height - 8));
		int leftX = (this.width - panelW) / 2;
		int colW = 166;
		int rightX = leftX + panelW - colW;
		int topY = Math.max(4, (this.height - panelH) / 2);

		int y = topY + 30;
		int rowH = 20;

		this.addRenderableWidget(Button.builder(
				toggleLabel("config.smarthorde.disasters", enableDisasters),
				btn -> { enableDisasters = !enableDisasters; btn.setMessage(toggleLabel("config.smarthorde.disasters", enableDisasters)); }
		).bounds(leftX + 10, y, colW, 20).build());

		this.addRenderableWidget(Button.builder(
				toggleLabel("config.smarthorde.symbiote_bosses", enableSymbioteBosses),
				btn -> { enableSymbioteBosses = !enableSymbioteBosses; btn.setMessage(toggleLabel("config.smarthorde.symbiote_bosses", enableSymbioteBosses)); }
		).bounds(rightX - 10, y, colW, 20).build());
		y += rowH;

		this.addRenderableWidget(Button.builder(
				toggleLabel("config.smarthorde.vehicles", enableVehicles),
				btn -> { enableVehicles = !enableVehicles; btn.setMessage(toggleLabel("config.smarthorde.vehicles", enableVehicles)); }
		).bounds(leftX + 10, y, colW, 20).build());

		this.addRenderableWidget(Button.builder(
				toggleLabel("config.smarthorde.sticky_wall", enableStickySpiderWall),
				btn -> { enableStickySpiderWall = !enableStickySpiderWall; btn.setMessage(toggleLabel("config.smarthorde.sticky_wall", enableStickySpiderWall)); }
		).bounds(rightX - 10, y, colW, 20).build());
		y += rowH;

		this.addRenderableWidget(Button.builder(
				toggleLabel("config.smarthorde.arcade", enableArcade),
				btn -> { enableArcade = !enableArcade; btn.setMessage(toggleLabel("config.smarthorde.arcade", enableArcade)); }
		).bounds(leftX + 10, y, panelW - 20, 20).build());
		y += rowH + 8;

		this.addRenderableWidget(Button.builder(
				chanceLabel("config.smarthorde.red_spider", redSpiderChance),
				btn -> { redSpiderChance = nextStep(RED_STEPS, redSpiderChance); btn.setMessage(chanceLabel("config.smarthorde.red_spider", redSpiderChance)); }
		).bounds(leftX + 10, y, colW, 20).build());

		this.addRenderableWidget(Button.builder(
				chanceLabel("config.smarthorde.organic_spider", organicSpiderChance),
				btn -> { organicSpiderChance = nextStep(ORG_STEPS, organicSpiderChance); btn.setMessage(chanceLabel("config.smarthorde.organic_spider", organicSpiderChance)); }
		).bounds(rightX - 10, y, colW, 20).build());
		y += rowH;

		this.addRenderableWidget(Button.builder(
				chanceLabel("config.smarthorde.mimic", mimicSpawnChance),
				btn -> { mimicSpawnChance = nextStep(MIMIC_STEPS, mimicSpawnChance); btn.setMessage(chanceLabel("config.smarthorde.mimic", mimicSpawnChance)); }
		).bounds(leftX + 10, y, colW, 20).build());

		this.addRenderableWidget(Button.builder(
				chanceLabel("config.smarthorde.gigachad", gigachadNaturalChance),
				btn -> { gigachadNaturalChance = nextStep(GIGA_STEPS, gigachadNaturalChance); btn.setMessage(chanceLabel("config.smarthorde.gigachad", gigachadNaturalChance)); }
		).bounds(rightX - 10, y, colW, 20).build());
		y += rowH + 6;

		this.addRenderableWidget(Button.builder(
				Component.translatable("config.smarthorde.save"),
				btn -> {
					ClientPlayNetworking.send(new SaveConfigPayload(
							enableDisasters,
							enableSymbioteBosses,
							enableVehicles,
							enableStickySpiderWall,
							enableArcade,
							redSpiderChance,
							organicSpiderChance,
							mimicSpawnChance,
							gigachadNaturalChance
					));
					this.onClose();
				}
		).bounds(leftX + 10, topY + panelH - 36, colW, 18).build());

		this.addRenderableWidget(Button.builder(
				Component.translatable("config.smarthorde.cancel"),
				btn -> this.onClose()
		).bounds(rightX - 10, topY + panelH - 36, colW, 18).build());
	}

	private static Component toggleLabel(String key, boolean enabled) {
		String state = enabled ? "§aON" : "§cOFF";
		return Component.translatable(key).copy().append(Component.literal(": " + state));
	}

	private static Component chanceLabel(String key, double value) {
		String pct = String.format(Locale.ROOT, "%.2f%%", value * 100.0);
		if (pct.endsWith(".00%")) pct = pct.replace(".00%", "%");
		return Component.translatable(key).copy().append(Component.literal(": §e" + pct));
	}

	private static double nextStep(double[] steps, double current) {
		for (int i = 0; i < steps.length; i++) {
			if (current < steps[i] - 1e-6) {
				return steps[i];
			}
			if (Math.abs(current - steps[i]) <= 1e-6) {
				return steps[(i + 1) % steps.length];
			}
		}
		return steps[0];
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor gg, int mouseX, int mouseY, float delta) {
		gg.fillGradient(0, 0, this.width, this.height, 0xCC060914, 0xDD10182E);

		int panelW = 360;
		int panelH = Math.min(194, Math.max(160, this.height - 8));
		int leftX = (this.width - panelW) / 2;
		int topY = Math.max(4, (this.height - panelH) / 2);

		gg.fill(leftX, topY, leftX + panelW, topY + panelH, 0xEA0B1222);
		gg.fill(leftX, topY, leftX + panelW, topY + 3, 0xFF38BDF8);
		gg.outline(leftX, topY, panelW, panelH, 0xAA38BDF8);

		gg.centeredText(this.font, Component.translatable("config.smarthorde.title"), this.width / 2, topY + 7, 0xFFFFFFFF);
		gg.centeredText(this.font, Component.translatable("config.smarthorde.subtitle"), this.width / 2, topY + 18, 0xFF9EB4D8);
		gg.centeredText(this.font, Component.translatable("config.smarthorde.note"), this.width / 2, topY + panelH - 12, 0xFF7D92B6);

		super.extractRenderState(gg, mouseX, mouseY, delta);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}

package com.smarthorde.client.arcade;

import com.smarthorde.network.ArcadeActionPayload;
import com.smarthorde.network.ArcadeStatePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Display-only arcade menu/match screen. Every price, availability, required difficulty and
 * result comes from the server's {@link ArcadeStatePayload}; the screen never creates stacks and
 * never computes prices or results. All buttons only send validated action requests.
 */
public class ArcadeScreen extends Screen {
	private static final List<String> DIFFICULTIES = List.of("easy", "normal", "hard", "extreme");
	private static final String MODE_TNT_RUN = "tnt_run";

	private ArcadeStatePayload state;
	private String transientMessageKey = "";

	// Local selection mirrors (menu view only); sent to the server for validation and preview.
	private String localSource = "";
	private String localWagerId = "";
	private int localWagerCount = 1;
	private String localPrizeId = "";
	private int localPrizeCount = 1;
	private String localDifficulty = "easy";

	private int panelLeft;
	private int panelWidth;
	private int topY;

	public ArcadeScreen(ArcadeStatePayload initial) {
		super(Component.translatable("arcade.title"));
		this.state = initial;
		syncLocalFromState();
	}

	public boolean isMenu() {
		return state != null && "menu".equals(state.view());
	}

	public void update(ArcadeStatePayload payload) {
		if (payload == null) return;
		if ("reject".equals(payload.view())) {
			// Keep the current view; show the rejection text and refresh button state.
			this.transientMessageKey = payload.messageKey() == null ? "" : payload.messageKey();
			this.rebuildWidgets();
			return;
		}
		this.state = payload;
		this.transientMessageKey = "";
		if ("menu".equals(payload.view())) syncLocalFromState();
		this.rebuildWidgets();
	}

	private void syncLocalFromState() {
		if (state == null) return;
		localSource = state.sourceMode() == null ? "" : state.sourceMode();
		localWagerId = state.wagerId() == null ? "" : state.wagerId();
		localWagerCount = Math.max(1, state.wagerCount());
		localPrizeId = state.prizeId() == null ? "" : state.prizeId();
		localPrizeCount = Math.max(1, state.prizeCount());
		localDifficulty = (state.difficulty() == null || state.difficulty().isBlank()) ? "easy" : state.difficulty();
	}

	// ---------------------------------------------------------------- widgets

	private static ArcadeStatePayload.Offer findOffer(List<ArcadeStatePayload.Offer> offers, String id) {
		if (offers == null || id == null) return null;
		for (ArcadeStatePayload.Offer o : offers) {
			if (id.equals(o.id())) return o;
		}
		return null;
	}

	private void sendSelectionMenu() {
		ClientPlayNetworking.send(new ArcadeActionPayload(
				ArcadeActionPayload.Action.OPEN_MENU.name(), "", MODE_TNT_RUN,
				localSource, localWagerId, localWagerCount, localPrizeId, localPrizeCount, localDifficulty));
	}

	@Override
	protected void init() {
		if (state == null) return;
		panelWidth = Math.min(360, Math.max(240, this.width - 12));
		panelLeft = (this.width - panelWidth) / 2;
		String view = state.view() == null ? "" : state.view();

		if ("menu".equals(view)) {
			initMenu();
		} else if ("prepared".equals(view)) {
			initPrepared();
		} else if ("waiting".equals(view)) {
			initWaiting();
		} else if ("running".equals(view)) {
			initRunning();
		} else {
			initResult();
		}
	}

	private void initMenu() {
		List<ArcadeStatePayload.Offer> wagers = state.wagers() == null ? List.of() : state.wagers();
		List<ArcadeStatePayload.Offer> prizes = state.prizes() == null ? List.of() : state.prizes();
		boolean hasOffers = !wagers.isEmpty() && !prizes.isEmpty();
		int need = hasOffers ? 262 : 80;
		topY = Math.max(4, (this.height - need) / 2);
		if (!hasOffers) {
			addCloseButton(topY + 46);
			return;
		}
		int left = panelLeft + 10;
		int wFull = panelWidth - 20;
		int y = topY + 36;
		List<String> sources = state.sources() == null ? List.of() : state.sources();
		if (sources.size() > 1) {
			Component label = Component.translatable("arcade.button.source", sourceName(localSource));
			addRenderableWidget(Button.builder(label, b -> {
				int idx = sources.indexOf(localSource);
				localSource = sources.get((idx + 1) % sources.size());
				sendSelectionMenu();
				rebuildWidgets();
			}).bounds(left, y, wFull, 18).build());
			y += 21;
		}

		// Wager selector + count row
		ArcadeStatePayload.Offer wager = findOffer(wagers, localWagerId);
		Component wagerLabel = wager == null
				? Component.translatable("arcade.button.wager", "?", "0")
				: Component.translatable("arcade.button.wager", itemName(wager), wager.available());
		addRenderableWidget(Button.builder(wagerLabel, b -> {
			localWagerId = cycleOffer(wagers, localWagerId);
			localWagerCount = 1;
			sendSelectionMenu();
			rebuildWidgets();
		}).bounds(left, y, wFull, 18).build());
		y += 20;
		int wagerMax = wager == null ? 1 : Math.max(1, wager.maxCount());
		addCountRow(left, wFull, y, localWagerCount, wagerMax, "arcade.button.wager_count", delta -> {
			localWagerCount = clamp(localWagerCount + delta, 1, wagerMax);
			sendSelectionMenu();
			rebuildWidgets();
		});
		y += 21;

		// Prize selector + count row
		ArcadeStatePayload.Offer prize = findOffer(prizes, localPrizeId);
		Component prizeLabel = prize == null
				? Component.translatable("arcade.button.prize", "?")
				: Component.translatable("arcade.button.prize", itemName(prize));
		addRenderableWidget(Button.builder(prizeLabel, b -> {
			localPrizeId = cycleOffer(prizes, localPrizeId);
			localPrizeCount = 1;
			sendSelectionMenu();
			rebuildWidgets();
		}).bounds(left, y, wFull, 18).build());
		y += 20;
		int prizeMax = prize == null ? 1 : Math.max(1, prize.maxCount());
		addCountRow(left, wFull, y, localPrizeCount, prizeMax, "arcade.button.prize_count", delta -> {
			localPrizeCount = clamp(localPrizeCount + delta, 1, prizeMax);
			sendSelectionMenu();
			rebuildWidgets();
		});
		y += 21;

		// Difficulty selector
		Component diffLabel = Component.translatable("arcade.button.difficulty", difficultyName(localDifficulty));
		addRenderableWidget(Button.builder(diffLabel, b -> {
			int idx = DIFFICULTIES.indexOf(localDifficulty);
			localDifficulty = DIFFICULTIES.get((idx + 1) % DIFFICULTIES.size());
			sendSelectionMenu();
			rebuildWidgets();
		}).bounds(left, y, wFull, 18).build());
		y += 24;
		// required difficulty + warning text are rendered in extractRenderState within this reserved area
		y += 34;

		int wHalf = (wFull - 6) / 2;
		addRenderableWidget(Button.builder(Component.translatable("arcade.button.prepare"), b -> {
			ClientPlayNetworking.send(new ArcadeActionPayload(
					ArcadeActionPayload.Action.PREPARE_SOLO.name(), "", MODE_TNT_RUN,
					localSource, localWagerId, localWagerCount, localPrizeId, localPrizeCount, localDifficulty));
		}).bounds(left, y, wHalf, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("arcade.button.close"), b -> this.onClose())
				.bounds(left + wHalf + 6, y, wFull - wHalf - 6, 20).build());
	}

	private void addCountRow(int left, int wFull, int y, int value, int max, String titleKey, java.util.function.IntConsumer change) {
		addRenderableWidget(Button.builder(Component.literal("-"), b -> change.accept(-1))
				.bounds(left, y, 22, 18).build());
		addRenderableWidget(Button.builder(Component.literal("+"), b -> change.accept(1))
				.bounds(left + wFull - 22, y, 22, 18).build());
	}

	private void initPrepared() {
		topY = Math.max(6, (this.height - 190) / 2);
		int left = panelLeft + 10;
		int wFull = panelWidth - 20;
		int y = topY + 150;
		int wHalf = (wFull - 6) / 2;
		addRenderableWidget(Button.builder(Component.translatable("arcade.button.confirm"), b ->
				ClientPlayNetworking.send(ArcadeActionPayload.confirm(state.sessionId()))
		).bounds(left, y, wHalf, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("arcade.button.cancel"), b ->
				ClientPlayNetworking.send(ArcadeActionPayload.cancel(state.sessionId()))
		).bounds(left + wHalf + 6, y, wFull - wHalf - 6, 20).build());
	}

	private void initWaiting() {
		topY = Math.max(6, (this.height - 160) / 2);
		int left = panelLeft + 10;
		int wFull = panelWidth - 20;
		addRenderableWidget(Button.builder(Component.translatable("arcade.button.leave"), b ->
				ClientPlayNetworking.send(ArcadeActionPayload.leave(state.sessionId()))
		).bounds(left, topY + 122, wFull, 20).build());
	}

	private void initRunning() {
		topY = Math.max(6, (this.height - 160) / 2);
		int left = panelLeft + 10;
		int wFull = panelWidth - 20;
		addRenderableWidget(Button.builder(Component.translatable("arcade.button.leave_forfeit"), b ->
				ClientPlayNetworking.send(ArcadeActionPayload.leave(state.sessionId()))
		).bounds(left, topY + 122, wFull, 20).build());
	}

	private void initResult() {
		topY = Math.max(6, (this.height - 170) / 2);
		int left = panelLeft + 10;
		int wFull = panelWidth - 20;
		int y = topY + 118;
		int wHalf = (wFull - 6) / 2;
		addRenderableWidget(Button.builder(Component.translatable("arcade.button.back_menu"), b ->
				ClientPlayNetworking.send(new ArcadeActionPayload(
						ArcadeActionPayload.Action.OPEN_MENU.name(), "", "", "", "", 0, "", 0, ""))
		).bounds(left, y, wHalf, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("arcade.button.close"), b -> this.onClose())
				.bounds(left + wHalf + 6, y, wFull - wHalf - 6, 20).build());
	}

	private void addCloseButton(int y) {
		int left = panelLeft + 10;
		int wFull = panelWidth - 20;
		addRenderableWidget(Button.builder(Component.translatable("arcade.button.close"), b -> this.onClose())
				.bounds(left, y, wFull, 20).build());
	}

	private static int clamp(int v, int min, int max) {
		return Math.max(min, Math.min(max, v));
	}

	private static String cycleOffer(List<ArcadeStatePayload.Offer> offers, String current) {
		if (offers == null || offers.isEmpty()) return current;
		int idx = 0;
		for (int i = 0; i < offers.size(); i++) {
			if (offers.get(i).id().equals(current)) {
				idx = i;
				break;
			}
		}
		return offers.get((idx + 1) % offers.size()).id();
	}

	private static String itemName(ArcadeStatePayload.Offer offer) {
		return Component.translatable(offer.labelKey()).getString();
	}

	private static String sourceName(String id) {
		if ("fun".equals(id)) return Component.translatable("arcade.source.fun").getString();
		if ("full".equals(id)) return Component.translatable("arcade.source.full").getString();
		return id == null || id.isBlank() ? "?" : id;
	}

	private static String difficultyName(String id) {
		String key = switch (id == null ? "" : id) {
			case "easy" -> "arcade.difficulty.easy";
			case "normal" -> "arcade.difficulty.normal";
			case "hard" -> "arcade.difficulty.hard";
			case "extreme" -> "arcade.difficulty.extreme";
			default -> "";
		};
		return key.isEmpty() ? String.valueOf(id) : Component.translatable(key).getString();
	}

	private static String tr(String key) {
		if (key == null || key.isBlank()) return "";
		return Component.translatable(key).getString();
	}

	private static String trItem(String itemId) {
		if (itemId == null || itemId.isBlank()) return "?";
		int colon = itemId.indexOf(':');
		if (colon <= 0 || colon >= itemId.length() - 1) return itemId;
		String key = "item." + itemId.substring(0, colon) + "." + itemId.substring(colon + 1);
		return Component.translatable(key).getString();
	}

	// ---------------------------------------------------------------- rendering

	@Override
	public void extractRenderState(GuiGraphicsExtractor gg, int mouseX, int mouseY, float delta) {
		gg.fillGradient(0, 0, this.width, this.height, 0xD8060914, 0xE60C1226);
		if (state != null) {
			int left = panelLeft;
			int w = panelWidth;
			int panelTop = Math.max(0, topY - 8);
			int panelBottom = Math.min(this.height, topY + 266);
			gg.fill(left, panelTop, left + w, panelBottom, 0xCC0A1020);
			gg.outline(left, panelTop, w, panelBottom - panelTop, 0xFF35C8FF);

			String view = state.view() == null ? "" : state.view();
			switch (view) {
				case "menu" -> renderMenu(gg);
				case "prepared" -> renderPrepared(gg);
				case "waiting" -> renderWaiting(gg);
				case "running" -> renderRunning(gg);
				default -> renderResult(gg);
			}
			if (!transientMessageKey.isBlank()) {
				String reject = tr(transientMessageKey);
				gg.centeredText(this.font, "§c" + reject, this.width / 2, topY + 266 - 4, 0xFFFF8080);
			}
		}
		super.extractRenderState(gg, mouseX, mouseY, delta);
	}

	private void renderHeader(GuiGraphicsExtractor gg, String titleKey, String subtitleKey) {
		gg.centeredText(this.font, Component.translatable(titleKey).getString(), this.width / 2, topY + 4, 0xFF7FE7FF);
		gg.centeredText(this.font, Component.translatable(subtitleKey).getString(), this.width / 2, topY + 18, 0xFFB8C6E8);
	}

	private void renderSummary(GuiGraphicsExtractor gg, int y) {
		gg.text(this.font, Component.translatable("arcade.wager_line", trItem(state.wagerId()), state.wagerCount()).getString(),
				panelLeft + 12, y, 0xFFFFFFFF);
		gg.text(this.font, Component.translatable("arcade.prize_line", trItem(state.prizeId()), state.prizeCount()).getString(),
				panelLeft + 12, y + 12, 0xFFFFFFFF);
		String diff = difficultyName(state.difficulty());
		String req = state.requiredDifficulty() == null || state.requiredDifficulty().isBlank()
				? tr("arcade.required.none") : difficultyName(state.requiredDifficulty());
		gg.text(this.font, Component.translatable("arcade.difficulty_line", diff, req).getString(),
				panelLeft + 12, y + 24, 0xFFB8E8FF);
	}

	private void renderMenu(GuiGraphicsExtractor gg) {
		renderHeader(gg, "arcade.title", "arcade.subtitle");
		List<ArcadeStatePayload.Offer> wagers = state.wagers() == null ? List.of() : state.wagers();
		List<ArcadeStatePayload.Offer> prizes = state.prizes() == null ? List.of() : state.prizes();
		if (wagers.isEmpty() || prizes.isEmpty()) {
			if (state.messageKey() != null && !state.messageKey().isBlank()) {
				gg.centeredText(this.font, tr(state.messageKey()), this.width / 2, topY + 40, 0xFFFFB070);
			}
			return;
		}
		int y = topY + 36;
		List<String> sources = state.sources() == null ? List.of() : state.sources();
		if (sources.size() > 1) y += 21;
		// after wager selector + count row, prize selector + count row, difficulty selector
		y += 20 + 21 + 20 + 21 + 24;
		String req = state.requiredDifficulty() == null || state.requiredDifficulty().isBlank()
				? tr("arcade.required.none") : difficultyName(state.requiredDifficulty());
		gg.centeredText(this.font, Component.translatable("arcade.required", req).getString(),
				this.width / 2, y, 0xFF9FE8FF);
		gg.centeredText(this.font, Component.translatable("arcade.warning.short").getString(),
				this.width / 2, y + 12, 0xFFFFC66D);
		ArcadeStatePayload.Offer wager = findOffer(wagers, localWagerId);
		if (wager != null && wager.available() <= 0) {
			gg.centeredText(this.font, Component.translatable("arcade.reject.count_invalid").getString(),
					this.width / 2, y + 22, 0xFFFF8080);
		}
		if (state.messageKey() != null && !state.messageKey().isBlank()) {
			gg.centeredText(this.font, "§c" + tr(state.messageKey()), this.width / 2, topY + 270, 0xFFFF8080);
		}
	}

	private void renderPrepared(GuiGraphicsExtractor gg) {
		gg.centeredText(this.font, Component.translatable("arcade.prepared.title").getString(), this.width / 2, topY + 6, 0xFF7FE7FF);
		renderSummary(gg, topY + 26);
		gg.text(this.font, Component.translatable("arcade.prepared.expires", state.timeoutSeconds()).getString(),
				panelLeft + 12, topY + 62, 0xFFFFC66D);
		renderWrapped(gg, Component.translatable("arcade.prepared.consequences").getString(), panelLeft + 12, topY + 80, panelWidth - 24, 0xFFFFE0A0);
		if (!transientMessageKey.isBlank()) {
			gg.centeredText(this.font, "§c" + tr(transientMessageKey), this.width / 2, topY + 132, 0xFFFF8080);
		}
	}

	private void renderWaiting(GuiGraphicsExtractor gg) {
		gg.centeredText(this.font, Component.translatable("arcade.waiting.title").getString(), this.width / 2, topY + 8, 0xFF7FE7FF);
		renderSummary(gg, topY + 30);
		String status;
		if (state.countdownSeconds() < 0) status = Component.translatable("arcade.waiting.building").getString();
		else status = Component.translatable("arcade.waiting.countdown", state.countdownSeconds()).getString();
		gg.centeredText(this.font, status, this.width / 2, topY + 82, 0xFFFFE066);
	}

	private void renderRunning(GuiGraphicsExtractor gg) {
		gg.centeredText(this.font, Component.translatable("arcade.running.title").getString(), this.width / 2, topY + 8, 0xFF7FE7FF);
		renderSummary(gg, topY + 30);
		gg.centeredText(this.font, Component.translatable("arcade.running.time_left", state.timeLeftSeconds()).getString(),
				this.width / 2, topY + 82, 0xFFFFE066);
	}

	private void renderResult(GuiGraphicsExtractor gg) {
		gg.centeredText(this.font, Component.translatable("arcade.result.title").getString(), this.width / 2, topY + 8, 0xFF7FE7FF);
		String key = transientMessageKey.isBlank() ? state.messageKey() : transientMessageKey;
		String message = tr(key);
		renderWrapped(gg, message, panelLeft + 14, topY + 34, panelWidth - 28, 0xFFFFFFFF);
		renderSummary(gg, topY + 76);
	}

	private void renderWrapped(GuiGraphicsExtractor gg, String text, int x, int y, int maxWidth, int color) {
		List<net.minecraft.util.FormattedCharSequence> lines = this.font.split(Component.literal(text), maxWidth);
		int yy = y;
		for (net.minecraft.util.FormattedCharSequence line : lines) {
			gg.text(this.font, line, x, yy, color);
			yy += 11;
			if (yy > y + 66) break;
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}

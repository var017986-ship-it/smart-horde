package com.smarthorde.client.arcade;

import com.smarthorde.network.ArcadeActionPayload;
import com.smarthorde.network.ArcadeStatePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * Display-only arcade menu/confirmation/result screen for Solo TNT Run.
 * Fixed in v2.4.0:
 *  - Clearly renders wager & prize counts between the [-] and [+] buttons
 *  - Wraps every warning/status line strictly inside the modal frame (zero border overflow!)
 *  - Auto-closes cleanly when entering waiting/running states (gameplay HUD moves to actionbar!)
 *  - Never gets stuck open or resets selection mid-browse
 */
public class ArcadeScreen extends Screen {
	private static final List<String> DIFFICULTIES = List.of("easy", "normal", "hard", "extreme");
	private static final String MODE_TNT_RUN = "tnt_run";

	private ArcadeStatePayload state;
	private String transientMessageKey = "";

	private String localSource = "";
	private String localWagerId = "";
	private int localWagerCount = 1;
	private String localPrizeId = "";
	private int localPrizeCount = 1;
	private String localDifficulty = "easy";

	private int panelLeft;
	private int panelWidth;
	private int topY;
	private int panelHeight = 278;
	private int wagerCountY = -1;
	private int prizeCountY = -1;
	private int infoStartY = -1;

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
		if ("waiting".equals(payload.view()) || "running".equals(payload.view())) {
			// Match is launching/active — close the menu immediately so the player can run!
			this.onClose();
			return;
		}
		if ("reject".equals(payload.view())) {
			this.transientMessageKey = payload.messageKey() == null ? "" : payload.messageKey();
			this.rebuildWidgets();
			return;
		}
		this.state = payload;
		this.transientMessageKey = "";
		if ("menu".equals(payload.view())) {
			syncLocalFromState();
		}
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
		panelWidth = Math.min(410, Math.max(280, this.width - 16));
		panelLeft = (this.width - panelWidth) / 2;
		wagerCountY = -1;
		prizeCountY = -1;
		infoStartY = -1;

		String view = state.view() == null ? "" : state.view();
		if ("menu".equals(view)) {
			initMenu();
		} else if ("prepared".equals(view)) {
			initPrepared();
		} else if ("waiting".equals(view) || "running".equals(view)) {
			this.onClose();
		} else {
			initResult();
		}
	}

	private void initMenu() {
		List<ArcadeStatePayload.Offer> wagers = state.wagers() == null ? List.of() : state.wagers();
		List<ArcadeStatePayload.Offer> prizes = state.prizes() == null ? List.of() : state.prizes();
		boolean hasOffers = !wagers.isEmpty() && !prizes.isEmpty();
		List<String> sources = state.sources() == null ? List.of() : state.sources();
		int extraSource = sources.size() > 1 ? 22 : 0;
		panelHeight = hasOffers ? (262 + extraSource) : 92;
		topY = Math.max(6, (this.height - panelHeight) / 2);

		if (!hasOffers) {
			addCloseButton(topY + 58);
			return;
		}
		int left = panelLeft + 12;
		int wFull = panelWidth - 24;
		int y = topY + 36;

		if (sources.size() > 1) {
			Component label = Component.translatable("arcade.button.source", sourceName(localSource));
			addRenderableWidget(Button.builder(label, b -> {
				int idx = sources.indexOf(localSource);
				localSource = sources.get((idx + 1) % sources.size());
				sendSelectionMenu();
				rebuildWidgets();
			}).bounds(left, y, wFull, 18).build());
			y += 22;
		}

		// Wager selector + visible count row
		ArcadeStatePayload.Offer wager = findOffer(wagers, localWagerId);
		int wagerMax = wager == null ? 1 : Math.max(1, Math.min(wager.maxCount(), Math.max(1, wager.available())));
		localWagerCount = clamp(localWagerCount, 1, wagerMax);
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
		wagerCountY = y;
		addCountRow(left, wFull, y, delta -> {
			localWagerCount = clamp(localWagerCount + delta, 1, wagerMax);
			sendSelectionMenu();
			rebuildWidgets();
		});
		y += 22;

		// Prize selector + visible count row
		ArcadeStatePayload.Offer prize = findOffer(prizes, localPrizeId);
		int prizeMax = prize == null ? 1 : Math.max(1, prize.maxCount());
		localPrizeCount = clamp(localPrizeCount, 1, prizeMax);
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
		prizeCountY = y;
		addCountRow(left, wFull, y, delta -> {
			localPrizeCount = clamp(localPrizeCount + delta, 1, prizeMax);
			sendSelectionMenu();
			rebuildWidgets();
		});
		y += 22;

		// Difficulty selector
		Component diffLabel = Component.translatable("arcade.button.difficulty", difficultyName(localDifficulty));
		addRenderableWidget(Button.builder(diffLabel, b -> {
			int idx = DIFFICULTIES.indexOf(localDifficulty);
			localDifficulty = DIFFICULTIES.get((idx + 1) % DIFFICULTIES.size());
			sendSelectionMenu();
			rebuildWidgets();
		}).bounds(left, y, wFull, 18).build());
		y += 23;

		infoStartY = y;
		int btnY = topY + panelHeight - 28;
		int wHalf = (wFull - 8) / 2;
		addRenderableWidget(Button.builder(Component.translatable("arcade.button.prepare"), b ->
				ClientPlayNetworking.send(new ArcadeActionPayload(
						ArcadeActionPayload.Action.PREPARE_SOLO.name(), "", MODE_TNT_RUN,
						localSource, localWagerId, localWagerCount, localPrizeId, localPrizeCount, localDifficulty))
		).bounds(left, btnY, wHalf, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("arcade.button.close"), b -> this.onClose())
				.bounds(left + wHalf + 8, btnY, wFull - wHalf - 8, 20).build());
	}

	private void addCountRow(int left, int wFull, int y, java.util.function.IntConsumer change) {
		addRenderableWidget(Button.builder(Component.literal("-"), b -> change.accept(-1))
				.bounds(left, y, 26, 18).build());
		addRenderableWidget(Button.builder(Component.literal("+"), b -> change.accept(1))
				.bounds(left + wFull - 26, y, 26, 18).build());
	}

	private void initPrepared() {
		panelHeight = 196;
		topY = Math.max(6, (this.height - panelHeight) / 2);
		int left = panelLeft + 12;
		int wFull = panelWidth - 24;
		int y = topY + panelHeight - 28;
		int wHalf = (wFull - 8) / 2;
		addRenderableWidget(Button.builder(Component.translatable("arcade.button.confirm"), b ->
				ClientPlayNetworking.send(ArcadeActionPayload.confirm(state.sessionId()))
		).bounds(left, y, wHalf, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("arcade.button.cancel"), b -> {
			ClientPlayNetworking.send(ArcadeActionPayload.cancel(state.sessionId()));
			this.onClose();
		}).bounds(left + wHalf + 8, y, wFull - wHalf - 8, 20).build());
	}

	private void initResult() {
		panelHeight = 166;
		topY = Math.max(6, (this.height - panelHeight) / 2);
		int left = panelLeft + 12;
		int wFull = panelWidth - 24;
		int y = topY + panelHeight - 28;
		int wHalf = (wFull - 8) / 2;
		addRenderableWidget(Button.builder(Component.translatable("arcade.button.back_menu"), b ->
				ClientPlayNetworking.send(new ArcadeActionPayload(
						ArcadeActionPayload.Action.OPEN_MENU.name(), "", "", "", "", 0, "", 0, ""))
		).bounds(left, y, wHalf, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("arcade.button.close"), b -> this.onClose())
				.bounds(left + wHalf + 8, y, wFull - wHalf - 8, 20).build());
	}

	private void addCloseButton(int y) {
		int left = panelLeft + 12;
		int wFull = panelWidth - 24;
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

	@Override
	public void extractRenderState(GuiGraphicsExtractor gg, int mouseX, int mouseY, float delta) {
		gg.fillGradient(0, 0, this.width, this.height, 0xD0060914, 0xE20C1226);
		if (state != null) {
			int left = panelLeft;
			int w = panelWidth;
			int panelTop = topY;
			int panelBottom = Math.min(this.height - 4, topY + panelHeight);
			gg.fill(left, panelTop, left + w, panelBottom, 0xE80A1020);
			gg.fill(left, panelTop, left + w, panelTop + 3, 0xFF35C8FF);
			gg.outline(left, panelTop, w, panelBottom - panelTop, 0xFF35C8FF);

			String view = state.view() == null ? "" : state.view();
			switch (view) {
				case "menu" -> renderMenu(gg);
				case "prepared" -> renderPrepared(gg);
				default -> renderResult(gg);
			}
		}
		super.extractRenderState(gg, mouseX, mouseY, delta);
	}

	private void renderHeader(GuiGraphicsExtractor gg, String titleKey, String subtitleKey) {
		gg.centeredText(this.font, "§b§l" + Component.translatable(titleKey).getString(), this.width / 2, topY + 8, 0xFF7FE7FF);
		renderCenteredWrapped(gg, Component.translatable(subtitleKey).getString(), this.width / 2, topY + 20, panelWidth - 28, 0xFFB8C6E8, 1);
	}

	private void renderSummary(GuiGraphicsExtractor gg, int y) {
		gg.text(this.font, Component.translatable("arcade.wager_line", trItem(state.wagerId()), state.wagerCount()).getString(),
				panelLeft + 14, y, 0xFFFFFFFF);
		gg.text(this.font, Component.translatable("arcade.prize_line", trItem(state.prizeId()), state.prizeCount()).getString(),
				panelLeft + 14, y + 12, 0xFFFFFFFF);
		String diff = difficultyName(state.difficulty());
		String req = state.requiredDifficulty() == null || state.requiredDifficulty().isBlank()
				? tr("arcade.required.none") : difficultyName(state.requiredDifficulty());
		gg.text(this.font, Component.translatable("arcade.difficulty_line", diff, req).getString(),
				panelLeft + 14, y + 24, 0xFFB8E8FF);
	}

	private void renderCountBox(GuiGraphicsExtractor gg, int y, String text, int borderColor) {
		if (y < 0) return;
		int boxLeft = panelLeft + 12 + 30;
		int boxRight = panelLeft + panelWidth - 12 - 30;
		gg.fill(boxLeft, y, boxRight, y + 18, 0xCC111B33);
		gg.outline(boxLeft, y, boxRight - boxLeft, 18, borderColor);
		gg.centeredText(this.font, text, (boxLeft + boxRight) / 2, y + 5, 0xFFFFFFFF);
	}

	private void renderMenu(GuiGraphicsExtractor gg) {
		renderHeader(gg, "arcade.title", "arcade.subtitle");
		List<ArcadeStatePayload.Offer> wagers = state.wagers() == null ? List.of() : state.wagers();
		List<ArcadeStatePayload.Offer> prizes = state.prizes() == null ? List.of() : state.prizes();
		if (wagers.isEmpty() || prizes.isEmpty()) {
			if (state.messageKey() != null && !state.messageKey().isBlank()) {
				renderCenteredWrapped(gg, tr(state.messageKey()), this.width / 2, topY + 38, panelWidth - 28, 0xFFFFB070, 2);
			}
			return;
		}
		ArcadeStatePayload.Offer wager = findOffer(wagers, localWagerId);
		int wagerMax = wager == null ? 1 : Math.max(1, Math.min(wager.maxCount(), Math.max(1, wager.available())));
		renderCountBox(gg, wagerCountY,
				Component.translatable("arcade.button.wager_count", "§e" + localWagerCount + " §7/ " + wagerMax).getString(),
				0x88F59E0B);

		ArcadeStatePayload.Offer prize = findOffer(prizes, localPrizeId);
		int prizeMax = prize == null ? 1 : Math.max(1, prize.maxCount());
		renderCountBox(gg, prizeCountY,
				Component.translatable("arcade.button.prize_count", "§a" + localPrizeCount + " §7/ " + prizeMax).getString(),
				0x8822C55E);

		int y = infoStartY;
		if (y > 0) {
			String req = state.requiredDifficulty() == null || state.requiredDifficulty().isBlank()
					? tr("arcade.required.none") : difficultyName(state.requiredDifficulty());
			y = renderCenteredWrapped(gg, Component.translatable("arcade.required", req).getString(),
					this.width / 2, y, panelWidth - 28, 0xFF9FE8FF, 1);
			y = renderCenteredWrapped(gg, Component.translatable("arcade.warning.short").getString(),
					this.width / 2, y + 2, panelWidth - 28, 0xFFFFC66D, 2);

			String errKey = !transientMessageKey.isBlank() ? transientMessageKey
					: (wager != null && wager.available() <= 0 ? "arcade.reject.count_invalid"
					: (state.messageKey() != null ? state.messageKey() : ""));
			if (!errKey.isBlank()) {
				renderCenteredWrapped(gg, "§c" + tr(errKey), this.width / 2, y + 2, panelWidth - 28, 0xFFFF8080, 2);
			}
		}
	}

	private void renderPrepared(GuiGraphicsExtractor gg) {
		gg.centeredText(this.font, "§b§l" + Component.translatable("arcade.prepared.title").getString(), this.width / 2, topY + 10, 0xFF7FE7FF);
		renderSummary(gg, topY + 28);
		gg.text(this.font, Component.translatable("arcade.prepared.expires", state.timeoutSeconds()).getString(),
				panelLeft + 14, topY + 66, 0xFFFFC66D);
		renderWrapped(gg, Component.translatable("arcade.prepared.consequences").getString(), panelLeft + 14, topY + 82, panelWidth - 28, 0xFFFFE0A0);
		if (!transientMessageKey.isBlank()) {
			renderCenteredWrapped(gg, "§c" + tr(transientMessageKey), this.width / 2, topY + panelHeight - 44, panelWidth - 28, 0xFFFF8080, 1);
		}
	}

	private void renderResult(GuiGraphicsExtractor gg) {
		gg.centeredText(this.font, "§b§l" + Component.translatable("arcade.result.title").getString(), this.width / 2, topY + 10, 0xFF7FE7FF);
		String key = transientMessageKey.isBlank() ? state.messageKey() : transientMessageKey;
		renderWrapped(gg, tr(key), panelLeft + 14, topY + 32, panelWidth - 28, 0xFFFFFFFF);
		renderSummary(gg, topY + 76);
	}

	private void renderWrapped(GuiGraphicsExtractor gg, String text, int x, int y, int maxWidth, int color) {
		List<FormattedCharSequence> lines = this.font.split(Component.literal(text), maxWidth);
		int yy = y;
		for (FormattedCharSequence line : lines) {
			gg.text(this.font, line, x, yy, color);
			yy += 11;
			if (yy > y + 66) break;
		}
	}

	private int renderCenteredWrapped(GuiGraphicsExtractor gg, String text, int centerX, int y, int maxWidth, int color, int maxLines) {
		List<FormattedCharSequence> lines = this.font.split(Component.literal(text), maxWidth);
		int yy = y;
		int count = 0;
		for (FormattedCharSequence line : lines) {
			int lw = this.font.width(line);
			gg.text(this.font, line, centerX - lw / 2, yy, color);
			yy += 11;
			if (++count >= maxLines) break;
		}
		return yy;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}

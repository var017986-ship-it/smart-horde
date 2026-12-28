package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * Server -> Client display-only arcade state: menu options (labels, prices and availability
 * computed by the server), prepared consequence screen, waiting/running countdown and result.
 * The client never calculates prices, never creates ItemStacks and never decides a result.
 */
public record ArcadeStatePayload(
		String view,
		String sessionId,
		String mode,
		String sourceMode,
		String wagerId,
		int wagerCount,
		String prizeId,
		int prizeCount,
		String difficulty,
		String requiredDifficulty,
		String messageKey,
		int countdownSeconds,
		int timeLeftSeconds,
		int timeoutSeconds,
		List<Offer> wagers,
		List<Offer> prizes,
		List<String> sources
) implements CustomPacketPayload {
	public static final int MAX_VIEW = 24;
	public static final int MAX_SESSION = 40;
	public static final int MAX_MODE = 24;
	public static final int MAX_SOURCE = 16;
	public static final int MAX_ITEM = 128;
	public static final int MAX_LABEL = 160;
	public static final int MAX_DIFFICULTY = 16;
	public static final int MAX_MESSAGE = 96;
	public static final int MAX_OFFERS = 32;
	public static final int MAX_SOURCES = 8;

	/** One server-provided selectable option. Prices are already resolved ints; labels are lang keys. */
	public record Offer(String id, String labelKey, int price, int maxCount, int available) {}

	public static final Type<ArcadeStatePayload> TYPE = new Type<>(SmartHordeMod.id("arcade_state"));
	public static final StreamCodec<FriendlyByteBuf, ArcadeStatePayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeUtf(safe(p.view, MAX_VIEW), MAX_VIEW);
				buf.writeUtf(safe(p.sessionId, MAX_SESSION), MAX_SESSION);
				buf.writeUtf(safe(p.mode, MAX_MODE), MAX_MODE);
				buf.writeUtf(safe(p.sourceMode, MAX_SOURCE), MAX_SOURCE);
				buf.writeUtf(safe(p.wagerId, MAX_ITEM), MAX_ITEM);
				buf.writeVarInt(p.wagerCount);
				buf.writeUtf(safe(p.prizeId, MAX_ITEM), MAX_ITEM);
				buf.writeVarInt(p.prizeCount);
				buf.writeUtf(safe(p.difficulty, MAX_DIFFICULTY), MAX_DIFFICULTY);
				buf.writeUtf(safe(p.requiredDifficulty, MAX_DIFFICULTY), MAX_DIFFICULTY);
				buf.writeUtf(safe(p.messageKey, MAX_MESSAGE), MAX_MESSAGE);
				buf.writeVarInt(p.countdownSeconds);
				buf.writeVarInt(p.timeLeftSeconds);
				buf.writeVarInt(p.timeoutSeconds);
				writeOffers(buf, p.wagers);
				writeOffers(buf, p.prizes);
				List<String> sources = p.sources == null ? List.of() : p.sources;
				int sourceCount = Math.min(sources.size(), MAX_SOURCES);
				buf.writeVarInt(sourceCount);
				for (int i = 0; i < sourceCount; i++) {
					buf.writeUtf(safe(sources.get(i), MAX_SOURCE), MAX_SOURCE);
				}
			},
			buf -> new ArcadeStatePayload(
					buf.readUtf(MAX_VIEW),
					buf.readUtf(MAX_SESSION),
					buf.readUtf(MAX_MODE),
					buf.readUtf(MAX_SOURCE),
					buf.readUtf(MAX_ITEM),
					buf.readVarInt(),
					buf.readUtf(MAX_ITEM),
					buf.readVarInt(),
					buf.readUtf(MAX_DIFFICULTY),
					buf.readUtf(MAX_DIFFICULTY),
					buf.readUtf(MAX_MESSAGE),
					buf.readVarInt(),
					buf.readVarInt(),
					buf.readVarInt(),
					readOffers(buf),
					readOffers(buf),
					readSources(buf)
			)
	);

	private static String safe(String s, int max) {
		if (s == null) return "";
		return s.length() <= max ? s : s.substring(0, max);
	}

	private static void writeOffers(FriendlyByteBuf buf, List<Offer> offers) {
		List<Offer> list = offers == null ? List.of() : offers;
		int count = Math.min(list.size(), MAX_OFFERS);
		buf.writeVarInt(count);
		for (int i = 0; i < count; i++) {
			Offer o = list.get(i);
			buf.writeUtf(safe(o.id, MAX_ITEM), MAX_ITEM);
			buf.writeUtf(safe(o.labelKey, MAX_LABEL), MAX_LABEL);
			buf.writeVarInt(o.price);
			buf.writeVarInt(o.maxCount);
			buf.writeVarInt(o.available);
		}
	}

	private static List<Offer> readOffers(FriendlyByteBuf buf) {
		int count = buf.readVarInt();
		if (count < 0 || count > MAX_OFFERS) {
			throw new IllegalArgumentException("Invalid arcade offer count " + count);
		}
		List<Offer> list = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			list.add(new Offer(
					buf.readUtf(MAX_ITEM),
					buf.readUtf(MAX_LABEL),
					buf.readVarInt(),
					buf.readVarInt(),
					buf.readVarInt()
			));
		}
		return List.copyOf(list);
	}

	private static List<String> readSources(FriendlyByteBuf buf) {
		int count = buf.readVarInt();
		if (count < 0 || count > MAX_SOURCES) {
			throw new IllegalArgumentException("Invalid arcade source count " + count);
		}
		List<String> list = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			list.add(buf.readUtf(MAX_SOURCE));
		}
		return List.copyOf(list);
	}

	public static ArcadeStatePayload empty(String view, String messageKey) {
		return new ArcadeStatePayload(view, "", "", "", "", 0, "", 0, "", "", messageKey,
				0, 0, 0, List.of(), List.of(), List.of());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

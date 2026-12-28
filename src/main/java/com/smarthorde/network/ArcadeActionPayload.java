package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client -> Server arcade menu/match request. Every field is untrusted display input: the server
 * revalidates the action, session ownership, item allowlist, counts and difficulty.
 */
public record ArcadeActionPayload(
		String action,
		String sessionId,
		String mode,
		String sourceMode,
		String wagerId,
		int wagerCount,
		String prizeId,
		int prizeCount,
		String difficulty
) implements CustomPacketPayload {
	public static final int MAX_ACTION = 24;
	public static final int MAX_SESSION = 40;
	public static final int MAX_MODE = 24;
	public static final int MAX_SOURCE = 16;
	public static final int MAX_ITEM = 128;
	public static final int MAX_DIFFICULTY = 16;

	public enum Action {
		OPEN_MENU,
		PREPARE_SOLO,
		CONFIRM,
		CANCEL,
		LEAVE;

		public static Action byId(String id) {
			if (id == null) return null;
			for (Action a : values()) {
				if (a.name().equalsIgnoreCase(id)) return a;
			}
			return null;
		}
	}

	public static final Type<ArcadeActionPayload> TYPE = new Type<>(SmartHordeMod.id("arcade_action"));
	public static final StreamCodec<FriendlyByteBuf, ArcadeActionPayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeUtf(safe(p.action, MAX_ACTION), MAX_ACTION);
				buf.writeUtf(safe(p.sessionId, MAX_SESSION), MAX_SESSION);
				buf.writeUtf(safe(p.mode, MAX_MODE), MAX_MODE);
				buf.writeUtf(safe(p.sourceMode, MAX_SOURCE), MAX_SOURCE);
				buf.writeUtf(safe(p.wagerId, MAX_ITEM), MAX_ITEM);
				buf.writeVarInt(p.wagerCount);
				buf.writeUtf(safe(p.prizeId, MAX_ITEM), MAX_ITEM);
				buf.writeVarInt(p.prizeCount);
				buf.writeUtf(safe(p.difficulty, MAX_DIFFICULTY), MAX_DIFFICULTY);
			},
			buf -> new ArcadeActionPayload(
					buf.readUtf(MAX_ACTION),
					buf.readUtf(MAX_SESSION),
					buf.readUtf(MAX_MODE),
					buf.readUtf(MAX_SOURCE),
					buf.readUtf(MAX_ITEM),
					buf.readVarInt(),
					buf.readUtf(MAX_ITEM),
					buf.readVarInt(),
					buf.readUtf(MAX_DIFFICULTY)
			)
	);

	private static String safe(String s, int max) {
		if (s == null) return "";
		return s.length() <= max ? s : s.substring(0, max);
	}

	public static ArcadeActionPayload openMenu(String sourceMode) {
		return new ArcadeActionPayload(Action.OPEN_MENU.name(), "", "", sourceMode, "", 0, "", 0, "");
	}

	public static ArcadeActionPayload prepareSolo(
			String mode, String sourceMode, String wagerId, int wagerCount,
			String prizeId, int prizeCount, String difficulty
	) {
		return new ArcadeActionPayload(Action.PREPARE_SOLO.name(), "", mode, sourceMode, wagerId, wagerCount,
				prizeId, prizeCount, difficulty);
	}

	public static ArcadeActionPayload confirm(String sessionId) {
		return new ArcadeActionPayload(Action.CONFIRM.name(), sessionId, "", "", "", 0, "", 0, "");
	}

	public static ArcadeActionPayload cancel(String sessionId) {
		return new ArcadeActionPayload(Action.CANCEL.name(), sessionId, "", "", "", 0, "", 0, "");
	}

	public static ArcadeActionPayload leave(String sessionId) {
		return new ArcadeActionPayload(Action.LEAVE.name(), sessionId, "", "", "", 0, "", 0, "");
	}

	public Action actionType() {
		return Action.byId(action);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

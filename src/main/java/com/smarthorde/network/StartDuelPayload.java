package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> Server: starts AI Duel with chosen fighter, PvP kit style, and difficulty. */
public record StartDuelPayload(String fighter, String kit, String difficulty) implements CustomPacketPayload {
	public static final Type<StartDuelPayload> TYPE = new Type<>(SmartHordeMod.id("start_duel"));
	public static final StreamCodec<FriendlyByteBuf, StartDuelPayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeUtf(p.fighter, 32);
				buf.writeUtf(p.kit, 32);
				buf.writeUtf(p.difficulty, 16);
			},
			buf -> new StartDuelPayload(buf.readUtf(32), buf.readUtf(32), buf.readUtf(16))
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

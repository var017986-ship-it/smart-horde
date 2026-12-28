package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> Client: opens the AI Duel opponent / PvP style / difficulty setup screen. */
public record OpenDuelSetupPayload(int dummy) implements CustomPacketPayload {
	public static final Type<OpenDuelSetupPayload> TYPE = new Type<>(SmartHordeMod.id("open_duel_setup"));
	public static final StreamCodec<FriendlyByteBuf, OpenDuelSetupPayload> CODEC = StreamCodec.of(
			(buf, p) -> buf.writeVarInt(p.dummy),
			buf -> new OpenDuelSetupPayload(buf.readVarInt())
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

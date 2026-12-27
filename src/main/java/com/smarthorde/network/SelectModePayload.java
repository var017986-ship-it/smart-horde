package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> Server: player selected a game mode ("fun", "full", or "hub"). */
public record SelectModePayload(String mode) implements CustomPacketPayload {
	public static final Type<SelectModePayload> TYPE = new Type<>(SmartHordeMod.id("select_mode"));
	public static final StreamCodec<FriendlyByteBuf, SelectModePayload> CODEC = StreamCodec.of(
			(buf, p) -> buf.writeUtf(p.mode, 16),
			buf -> new SelectModePayload(buf.readUtf(16))
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

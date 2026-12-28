package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> Client: suggests an arcade music track ("plaza", "race", "battle", "tnt", "stop", or "open_radio"). */
public record ArcadeMusicPayload(String trackId) implements CustomPacketPayload {
	public static final Type<ArcadeMusicPayload> TYPE = new Type<>(SmartHordeMod.id("arcade_music"));
	public static final StreamCodec<FriendlyByteBuf, ArcadeMusicPayload> CODEC = StreamCodec.of(
			(buf, p) -> buf.writeUtf(p.trackId, 24),
			buf -> new ArcadeMusicPayload(buf.readUtf(24))
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

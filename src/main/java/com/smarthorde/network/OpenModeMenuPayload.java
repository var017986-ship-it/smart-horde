package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> Client: opens the Game Mode Selection GUI (Hub / Fun / Full). */
public record OpenModeMenuPayload(String currentMode, boolean firstJoin) implements CustomPacketPayload {
	public static final Type<OpenModeMenuPayload> TYPE = new Type<>(SmartHordeMod.id("open_mode_menu"));
	public static final StreamCodec<FriendlyByteBuf, OpenModeMenuPayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeUtf(p.currentMode, 16);
				buf.writeBoolean(p.firstJoin);
			},
			buf -> new OpenModeMenuPayload(buf.readUtf(16), buf.readBoolean())
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

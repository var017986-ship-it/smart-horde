package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record DroneSlotPayload(int action) implements CustomPacketPayload {
	public static final Type<DroneSlotPayload> TYPE = new Type<>(SmartHordeMod.id("drone_slot_click"));
	public static final StreamCodec<FriendlyByteBuf, DroneSlotPayload> CODEC = StreamCodec.of(
			(buf, p) -> buf.writeVarInt(p.action),
			buf -> new DroneSlotPayload(buf.readVarInt())
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record DroneSyncPayload(boolean hasDrone, int droneType, int respawnSecs) implements CustomPacketPayload {
	public static final Type<DroneSyncPayload> TYPE = new Type<>(SmartHordeMod.id("drone_slot_sync"));
	public static final StreamCodec<FriendlyByteBuf, DroneSyncPayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeBoolean(p.hasDrone);
				buf.writeVarInt(p.droneType);
				buf.writeVarInt(p.respawnSecs);
			},
			buf -> new DroneSyncPayload(buf.readBoolean(), buf.readVarInt(), buf.readVarInt())
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

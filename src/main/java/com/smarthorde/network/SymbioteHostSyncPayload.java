package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record SymbioteHostSyncPayload(int entityId, int variant) implements CustomPacketPayload {
	public static final Type<SymbioteHostSyncPayload> TYPE = new Type<>(SmartHordeMod.id("symbiote_host_sync"));
	public static final StreamCodec<FriendlyByteBuf, SymbioteHostSyncPayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeVarInt(p.entityId);
				buf.writeVarInt(p.variant);
			},
			buf -> new SymbioteHostSyncPayload(buf.readVarInt(), buf.readVarInt())
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
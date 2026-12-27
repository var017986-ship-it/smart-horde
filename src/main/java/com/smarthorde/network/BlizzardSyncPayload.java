package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BlizzardSyncPayload(boolean active, float windX, float windZ, float intensity) implements CustomPacketPayload {
	public static final Type<BlizzardSyncPayload> TYPE = new Type<>(SmartHordeMod.id("blizzard_sync"));
	public static final StreamCodec<FriendlyByteBuf, BlizzardSyncPayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeBoolean(p.active);
				buf.writeFloat(p.windX);
				buf.writeFloat(p.windZ);
				buf.writeFloat(p.intensity);
			},
			buf -> new BlizzardSyncPayload(buf.readBoolean(), buf.readFloat(), buf.readFloat(), buf.readFloat())
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
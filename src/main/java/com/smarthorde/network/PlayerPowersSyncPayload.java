package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record PlayerPowersSyncPayload(int entityId, int symbioteVariant, int spiderPower, boolean berserk, boolean suitActive) implements CustomPacketPayload {
	public static final Type<PlayerPowersSyncPayload> TYPE = new Type<>(SmartHordeMod.id("player_powers_sync"));
	public static final StreamCodec<FriendlyByteBuf, PlayerPowersSyncPayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeVarInt(p.entityId);
				buf.writeVarInt(p.symbioteVariant);
				buf.writeVarInt(p.spiderPower);
				buf.writeBoolean(p.berserk);
				buf.writeBoolean(p.suitActive);
			},
			buf -> new PlayerPowersSyncPayload(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean())
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
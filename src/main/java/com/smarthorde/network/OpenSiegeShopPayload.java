package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> Client: opens or refreshes the Arena Siege Villager Shop GUI. */
public record OpenSiegeShopPayload(int coins, int wave, boolean inBreak) implements CustomPacketPayload {
	public static final Type<OpenSiegeShopPayload> TYPE = new Type<>(SmartHordeMod.id("open_siege_shop"));
	public static final StreamCodec<FriendlyByteBuf, OpenSiegeShopPayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeVarInt(p.coins);
				buf.writeVarInt(p.wave);
				buf.writeBoolean(p.inBreak);
			},
			buf -> new OpenSiegeShopPayload(buf.readVarInt(), buf.readVarInt(), buf.readBoolean())
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

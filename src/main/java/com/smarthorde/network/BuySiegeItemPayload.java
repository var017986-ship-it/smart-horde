package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> Server: player clicked a purchase button in the Siege Villager Shop GUI. */
public record BuySiegeItemPayload(String offerKey) implements CustomPacketPayload {
	public static final Type<BuySiegeItemPayload> TYPE = new Type<>(SmartHordeMod.id("buy_siege_item"));
	public static final StreamCodec<FriendlyByteBuf, BuySiegeItemPayload> CODEC = StreamCodec.of(
			(buf, p) -> buf.writeUtf(p.offerKey, 32),
			buf -> new BuySiegeItemPayload(buf.readUtf(32))
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

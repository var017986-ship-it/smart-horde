package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record MechDrillPayload(int dummy) implements CustomPacketPayload {
	public static final Type<MechDrillPayload> TYPE = new Type<>(SmartHordeMod.id("mech_drill"));
	public static final StreamCodec<RegistryFriendlyByteBuf, MechDrillPayload> CODEC =
			StreamCodec.composite(ByteBufCodecs.VAR_INT, MechDrillPayload::dummy, MechDrillPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

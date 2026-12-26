package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record MechJumpPayload(int chargePercent) implements CustomPacketPayload {
	public static final Type<MechJumpPayload> TYPE = new Type<>(SmartHordeMod.id("mech_jump"));
	public static final StreamCodec<RegistryFriendlyByteBuf, MechJumpPayload> CODEC =
			StreamCodec.composite(ByteBufCodecs.VAR_INT, MechJumpPayload::chargePercent, MechJumpPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

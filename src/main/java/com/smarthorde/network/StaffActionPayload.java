package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record StaffActionPayload(int action) implements CustomPacketPayload {
	public static final int ACTION_ENDER_CHEST = 1;
	public static final int ACTION_WORKBENCH = 2;

	public static final Type<StaffActionPayload> TYPE = new Type<>(SmartHordeMod.id("staff_action"));
	public static final StreamCodec<RegistryFriendlyByteBuf, StaffActionPayload> CODEC =
			StreamCodec.composite(ByteBufCodecs.VAR_INT, StaffActionPayload::action, StaffActionPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

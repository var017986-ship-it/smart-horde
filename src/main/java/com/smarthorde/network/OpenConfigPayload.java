package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.config.ModConfig;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> Client: opens the in-game Smart Horde config screen with current server values. */
public record OpenConfigPayload(
		boolean enableDisasters,
		boolean enableSymbioteBosses,
		boolean enableVehicles,
		boolean enableStickySpiderWall,
		boolean enableArcade,
		double redSpiderChance,
		double organicSpiderChance,
		double mimicSpawnChance,
		double gigachadNaturalChance
) implements CustomPacketPayload {
	public static final Type<OpenConfigPayload> TYPE = new Type<>(SmartHordeMod.id("open_config"));
	public static final StreamCodec<FriendlyByteBuf, OpenConfigPayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeBoolean(p.enableDisasters);
				buf.writeBoolean(p.enableSymbioteBosses);
				buf.writeBoolean(p.enableVehicles);
				buf.writeBoolean(p.enableStickySpiderWall);
				buf.writeBoolean(p.enableArcade);
				buf.writeDouble(p.redSpiderChance);
				buf.writeDouble(p.organicSpiderChance);
				buf.writeDouble(p.mimicSpawnChance);
				buf.writeDouble(p.gigachadNaturalChance);
			},
			buf -> new OpenConfigPayload(
					buf.readBoolean(),
					buf.readBoolean(),
					buf.readBoolean(),
					buf.readBoolean(),
					buf.readBoolean(),
					buf.readDouble(),
					buf.readDouble(),
					buf.readDouble(),
					buf.readDouble()
			)
	);

	public static OpenConfigPayload fromConfig(ModConfig cfg) {
		return new OpenConfigPayload(
				cfg.enableDisasters,
				cfg.enableSymbioteBosses,
				cfg.enableVehicles,
				cfg.enableStickySpiderWall,
				cfg.enableArcade,
				cfg.redSpiderChance,
				cfg.organicSpiderChance,
				cfg.mimicSpawnChance,
				cfg.gigachadNaturalChance
		);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

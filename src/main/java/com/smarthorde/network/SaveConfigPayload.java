package com.smarthorde.network;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.config.ModConfig;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Mth;

/** Client -> Server: OP player saves updated Smart Horde runtime config values. */
public record SaveConfigPayload(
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
	public static final Type<SaveConfigPayload> TYPE = new Type<>(SmartHordeMod.id("save_config"));
	public static final StreamCodec<FriendlyByteBuf, SaveConfigPayload> CODEC = StreamCodec.of(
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
			buf -> new SaveConfigPayload(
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

	public void applyTo(ModConfig cfg) {
		cfg.enableDisasters = this.enableDisasters;
		cfg.enableSymbioteBosses = this.enableSymbioteBosses;
		cfg.enableVehicles = this.enableVehicles;
		cfg.enableStickySpiderWall = this.enableStickySpiderWall;
		cfg.enableArcade = this.enableArcade;
		cfg.redSpiderChance = clampChance(this.redSpiderChance);
		cfg.organicSpiderChance = clampChance(this.organicSpiderChance);
		cfg.mimicSpawnChance = clampChance(this.mimicSpawnChance);
		cfg.gigachadNaturalChance = clampChance(this.gigachadNaturalChance);
	}

	private static double clampChance(double v) {
		if (!Double.isFinite(v)) return 0.0;
		return Mth.clamp(v, 0.0, 1.0);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

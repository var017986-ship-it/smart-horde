package com.smarthorde.mixin;

import com.smarthorde.system.GameModeManager;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NetherPortalBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(NetherPortalBlock.class)
public abstract class NetherPortalModeMixin {
	@Redirect(
			method = "getPortalDestination",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/server/MinecraftServer;getLevel(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/server/level/ServerLevel;"
			)
	)
	private ServerLevel smarthorde$routeFunNether(MinecraftServer server, ResourceKey<Level> key, ServerLevel fromLevel, Entity entity, BlockPos pos) {
		ResourceKey<Level> from = fromLevel.dimension();
		if (from.equals(GameModeManager.HUB_DIM)) {
			return null;
		}
		if (from.equals(GameModeManager.FUN_OVERWORLD)) {
			return server.getLevel(GameModeManager.FUN_NETHER);
		}
		if (from.equals(GameModeManager.FUN_NETHER)) {
			return server.getLevel(GameModeManager.FUN_OVERWORLD);
		}
		return server.getLevel(key);
	}
}

package com.smarthorde.mixin;

import com.smarthorde.system.GameModeManager;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EndPortalBlock.class)
public abstract class EndPortalModeMixin {
	@Inject(method = "getPortalDestination", at = @At("HEAD"), cancellable = true)
	private void smarthorde$routeFunEnd(ServerLevel fromLevel, Entity entity, BlockPos pos, CallbackInfoReturnable<TeleportTransition> cir) {
		ResourceKey<Level> from = fromLevel.dimension();
		if (from.equals(GameModeManager.HUB_DIM)) {
			cir.setReturnValue(null);
			return;
		}
		if (from.equals(GameModeManager.FUN_OVERWORLD)) {
			ServerLevel funEnd = fromLevel.getServer().getLevel(GameModeManager.FUN_END);
			if (funEnd == null) {
				cir.setReturnValue(null);
				return;
			}
			BlockPos plat = ServerLevel.END_SPAWN_POINT;
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					funEnd.setBlockAndUpdate(new BlockPos(plat.getX() + dx, plat.getY() - 1, plat.getZ() + dz), Blocks.OBSIDIAN.defaultBlockState());
					for (int dy = 0; dy <= 2; dy++) {
						funEnd.setBlockAndUpdate(new BlockPos(plat.getX() + dx, plat.getY() + dy, plat.getZ() + dz), Blocks.AIR.defaultBlockState());
					}
				}
			}
			Vec3 dest = new Vec3(plat.getX() + 0.5, plat.getY(), plat.getZ() + 0.5);
			cir.setReturnValue(new TeleportTransition(funEnd, dest, Vec3.ZERO, 90.0f, 0.0f, TeleportTransition.PLAY_PORTAL_SOUND.then(TeleportTransition.PLACE_PORTAL_TICKET)));
			return;
		}
		if (from.equals(GameModeManager.FUN_END)) {
			ServerLevel funOver = fromLevel.getServer().getLevel(GameModeManager.FUN_OVERWORLD);
			if (funOver == null) {
				cir.setReturnValue(null);
				return;
			}
			BlockPos spawn = GameModeManager.findSafeSurface(funOver, 0, 0);
			Vec3 dest = new Vec3(spawn.getX() + 0.5, spawn.getY() + 0.1, spawn.getZ() + 0.5);
			cir.setReturnValue(new TeleportTransition(funOver, dest, Vec3.ZERO, entity.getYRot(), entity.getXRot(), TeleportTransition.PLAY_PORTAL_SOUND.then(TeleportTransition.PLACE_PORTAL_TICKET)));
		}
	}
}

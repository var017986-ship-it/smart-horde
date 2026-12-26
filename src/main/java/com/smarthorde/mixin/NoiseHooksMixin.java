package com.smarthorde.mixin;

import com.smarthorde.config.ModConfig;
import com.smarthorde.system.NoiseManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class NoiseHooksMixin {
	@Inject(method = "playStepSound", at = @At("HEAD"))
	private void smarthorde$emitStepNoise(BlockPos pos, BlockState state, CallbackInfo ci) {
		Player self = (Player) (Object) this;
		if (self.isCreative() || self.isSpectator() || self.isCrouching() || self.isSteppingCarefully()) {
			return;
		}
		if (self.level() instanceof ServerLevel serverLevel) {
			double radius = self.isSprinting()
					? ModConfig.INSTANCE.noiseSprintRadius
					: ModConfig.INSTANCE.noiseWalkRadius;
			NoiseManager.emit(serverLevel, pos, radius);
		}
	}
}

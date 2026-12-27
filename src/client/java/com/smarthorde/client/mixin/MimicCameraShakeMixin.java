package com.smarthorde.client.mixin;

import com.smarthorde.client.MimicHorrorClient;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class MimicCameraShakeMixin {
	@Shadow
	public abstract float yRot();

	@Shadow
	public abstract float xRot();

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Inject(method = "update", at = @At("TAIL"))
	private void smarthorde$applyMimicShake(DeltaTracker deltaTracker, CallbackInfo ci) {
		float shake = MimicHorrorClient.getCameraShake();
		if (shake <= 0.01f) {
			return;
		}
		float t = (System.nanoTime() / 1_000_000.0f) * 0.065f;
		float dy = Mth.sin(t * 2.13f) * shake * 1.4f;
		float dx = Mth.cos(t * 2.71f) * shake * 1.15f;
		this.setRotation(this.yRot() + dy, Mth.clamp(this.xRot() + dx, -90.0f, 90.0f));
	}
}
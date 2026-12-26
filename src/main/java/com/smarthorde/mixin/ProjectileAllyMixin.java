package com.smarthorde.mixin;

import com.smarthorde.system.AllyHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Projectile.class)
public abstract class ProjectileAllyMixin {
	@Shadow
	public abstract Entity getOwner();

	@Inject(method = "canHitEntity", at = @At("HEAD"), cancellable = true)
	private void smarthorde$skipFriendlyMobs(Entity target, CallbackInfoReturnable<Boolean> cir) {
		Entity owner = this.getOwner();
		if (owner != null && AllyHelper.isHostileAlly(owner, target)) {
			cir.setReturnValue(false);
		}
	}
}

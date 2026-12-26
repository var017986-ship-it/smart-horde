package com.smarthorde.mixin;

import com.smarthorde.system.AllyHelper;
import com.smarthorde.system.CombatStateTracker;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
public abstract class MobFriendlyFireMixin {
	@Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
	private void smarthorde$blockAllyTargeting(LivingEntity target, CallbackInfo ci) {
		Mob self = (Mob) (Object) this;
		if (target == null) {
			return;
		}
		// Ironclad guard: calm Village Warriors can NEVER be forced to target a Player (e.g., via noise/sieges)!
		if (AllyHelper.isPeacefulVillageDefender(self) && target instanceof net.minecraft.world.entity.player.Player) {
			ci.cancel();
			return;
		}
		long now = self.level().getGameTime();
		// Charmed zombies/livestock from Infection Scythe are temporarily on the player's side!
		if (CombatStateTracker.getCharmOwner(self.getUUID(), now) != null) {
			if (target.getUUID().equals(CombatStateTracker.getCharmOwner(self.getUUID(), now))) {
				ci.cancel();
			}
			return;
		}
		if (CombatStateTracker.getCharmOwner(target.getUUID(), now) != null) {
			return;
		}
		if (AllyHelper.isHostileAlly(self, target)) {
			ci.cancel();
		}
	}
}

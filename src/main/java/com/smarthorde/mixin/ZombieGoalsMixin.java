package com.smarthorde.mixin;

import com.smarthorde.ai.HuntLivestockGoal;
import com.smarthorde.ai.InvestigateNoiseGoal;
import com.smarthorde.ai.MountZombieAnimalGoal;
import com.smarthorde.entity.MinerZombieEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Zombie.class)
public abstract class ZombieGoalsMixin extends Monster {
	protected ZombieGoalsMixin(EntityType<? extends Monster> type, Level level) {
		super(type, level);
	}

	@Inject(method = "registerGoals", at = @At("TAIL"))
	private void smarthorde$addZombieBehaviorGoals(CallbackInfo ci) {
		Zombie self = (Zombie) (Object) this;
		this.goalSelector.addGoal(2, new MountZombieAnimalGoal(self));
		if (!(self instanceof MinerZombieEntity)) {
			this.goalSelector.addGoal(5, new InvestigateNoiseGoal(self, 1.05));
		}
		this.targetSelector.addGoal(3, new HuntLivestockGoal(self));
	}
}

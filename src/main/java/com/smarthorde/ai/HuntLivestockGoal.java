package com.smarthorde.ai;

import com.smarthorde.config.ModConfig;
import com.smarthorde.system.AllyHelper;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.zombie.Zombie;

public class HuntLivestockGoal extends NearestAttackableTargetGoal<LivingEntity> {
	public HuntLivestockGoal(Zombie zombie) {
		super(
				zombie,
				LivingEntity.class,
				12,
				true,
				false,
				(entity, level) -> com.smarthorde.system.GameModeManager.isFullMode(level)
						&& AllyHelper.isInfectableFarmAnimal(entity)
						&& entity.distanceToSqr(zombie) <= ModConfig.INSTANCE.livestockHuntRange * ModConfig.INSTANCE.livestockHuntRange
		);
	}
}

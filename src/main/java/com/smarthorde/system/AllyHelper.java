package com.smarthorde.system;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.monster.Enemy;

public final class AllyHelper {
	private AllyHelper() {
	}

	public static boolean isHostileAlly(Entity a, Entity b) {
		if (a == null || b == null || a == b) {
			return false;
		}
		return a instanceof Enemy && b instanceof Enemy;
	}

	public static boolean isInfectableFarmAnimal(Entity entity) {
		return entity instanceof Cow
				|| entity instanceof Sheep
				|| entity instanceof Pig
				|| entity instanceof Chicken
				|| entity instanceof Horse;
	}
}

package com.smarthorde.entity.livestock;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;

public class ZombieChickenEntity extends ZombieLivestockEntity {
	public ZombieChickenEntity(EntityType<? extends ZombieChickenEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return createBaseAttributes(8.0, 0.33, 2.0);
	}
}

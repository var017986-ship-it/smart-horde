package com.smarthorde.entity.livestock;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;

public class ZombieSmartHorseEntity extends ZombieLivestockEntity {
	public ZombieSmartHorseEntity(EntityType<? extends ZombieSmartHorseEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return createBaseAttributes(28.0, 0.36, 5.0);
	}
}

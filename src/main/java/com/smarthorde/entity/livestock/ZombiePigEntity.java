package com.smarthorde.entity.livestock;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;

public class ZombiePigEntity extends ZombieLivestockEntity {
	public ZombiePigEntity(EntityType<? extends ZombiePigEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return createBaseAttributes(15.0, 0.30, 3.5);
	}
}

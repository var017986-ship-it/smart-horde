package com.smarthorde.entity.livestock;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;

public class ZombieCowEntity extends ZombieLivestockEntity {
	public ZombieCowEntity(EntityType<? extends ZombieCowEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return createBaseAttributes(18.0, 0.29, 4.0);
	}
}

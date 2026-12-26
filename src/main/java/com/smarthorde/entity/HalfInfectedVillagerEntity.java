package com.smarthorde.entity;

import com.smarthorde.registry.ModItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class HalfInfectedVillagerEntity extends Zombie {
	public HalfInfectedVillagerEntity(EntityType<? extends HalfInfectedVillagerEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Zombie.createAttributes()
				.add(Attributes.MAX_HEALTH, 30.0)
				.add(Attributes.MOVEMENT_SPEED, 0.25)
				.add(Attributes.ATTACK_DAMAGE, 4.5)
				.add(Attributes.FOLLOW_RANGE, 32.0);
	}

	@Override
	public void die(DamageSource damageSource) {
		super.die(damageSource);
		if (this.level() instanceof ServerLevel serverLevel && this.getRandom().nextFloat() < 0.08f) {
			// Rare 8% drop required for the 15-DMG Infection Scythe!
			this.spawnAtLocation(serverLevel, new ItemStack(ModItems.HALF_INFECTED_FLESH));
		}
	}
}

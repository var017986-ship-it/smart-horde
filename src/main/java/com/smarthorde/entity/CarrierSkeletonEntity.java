package com.smarthorde.entity;

import com.smarthorde.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.level.Level;

public class CarrierSkeletonEntity extends Skeleton {
	public CarrierSkeletonEntity(EntityType<? extends CarrierSkeletonEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return AbstractSkeleton.createAttributes()
				.add(Attributes.MAX_HEALTH, 26.0)
				.add(Attributes.MOVEMENT_SPEED, 0.24)
				.add(Attributes.FOLLOW_RANGE, 32.0);
	}

	@Override
	public void die(DamageSource damageSource) {
		super.die(damageSource);
		if (this.level() instanceof ServerLevel serverLevel) {
			MiniSkeletonEntity mini = ModEntities.MINI_SKELETON.create(serverLevel, EntitySpawnReason.REINFORCEMENT);
			if (mini != null) {
				mini.setPos(this.getX(), this.getY() + 0.3, this.getZ());
				mini.setYRot(this.getYRot());
				mini.setDeltaMovement(
						(this.getRandom().nextDouble() - 0.5) * 0.25,
						0.32,
						(this.getRandom().nextDouble() - 0.5) * 0.25
				);
				if (this.getTarget() != null) {
					mini.setTarget(this.getTarget());
				}
				serverLevel.addFreshEntity(mini);
				serverLevel.sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 1.0, this.getZ(), 10, 0.3, 0.4, 0.3, 0.02);
			}
		}
	}
}

package com.smarthorde.ai;

import com.smarthorde.entity.livestock.ZombieChickenEntity;
import com.smarthorde.entity.livestock.ZombieLivestockEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.zombie.Zombie;

import java.util.EnumSet;
import java.util.List;

public class MountZombieAnimalGoal extends Goal {
	private final Zombie zombie;
	private ZombieLivestockEntity mount;

	public MountZombieAnimalGoal(Zombie zombie) {
		this.zombie = zombie;
		this.setFlags(EnumSet.of(Flag.MOVE));
	}

	@Override
	public boolean canUse() {
		if (!com.smarthorde.system.GameModeManager.isFullMode(this.zombie.level())) {
			return false;
		}
		if (this.zombie.isPassenger() || this.zombie.tickCount % 20 != 0) {
			return false;
		}
		List<ZombieLivestockEntity> nearby = this.zombie.level().getEntitiesOfClass(
				ZombieLivestockEntity.class,
				this.zombie.getBoundingBox().inflate(10.0, 4.0, 10.0),
				animal -> animal.isAlive()
						&& animal.getPassengers().isEmpty()
						&& isCompatibleMount(animal)
		);
		if (nearby.isEmpty()) {
			return false;
		}
		this.mount = nearby.getFirst();
		return true;
	}

	@Override
	public boolean canContinueToUse() {
		return !this.zombie.isPassenger()
				&& this.mount != null
				&& this.mount.isAlive()
				&& this.mount.getPassengers().isEmpty()
				&& this.zombie.distanceToSqr(this.mount) < 144.0;
	}

	@Override
	public void tick() {
		if (this.mount == null) {
			return;
		}
		if (this.zombie.distanceToSqr(this.mount) <= 4.0) {
			this.zombie.startRiding(this.mount, true, false);
		} else {
			this.zombie.getNavigation().moveTo(this.mount, 1.15);
		}
	}

	@Override
	public void stop() {
		this.mount = null;
	}

	private boolean isCompatibleMount(ZombieLivestockEntity animal) {
		if (animal instanceof ZombieChickenEntity) {
			return this.zombie.isBaby();
		}
		return !this.zombie.isBaby();
	}
}

package com.smarthorde.ai;

import com.smarthorde.system.NoiseManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

public class InvestigateNoiseGoal extends Goal {
	private final Mob mob;
	private final double speedModifier;
	private BlockPos targetNoisePos;
	private int repathTicks = 0;

	public InvestigateNoiseGoal(Mob mob, double speedModifier) {
		this.mob = mob;
		this.speedModifier = speedModifier;
		this.setFlags(EnumSet.of(Flag.MOVE));
	}

	@Override
	public boolean canUse() {
		if (!com.smarthorde.system.GameModeManager.isFullMode(this.mob.level())) {
			return false;
		}
		if (this.mob.getTarget() != null && this.mob.getTarget().isAlive()) {
			return false;
		}
		if (!(this.mob.level() instanceof ServerLevel serverLevel)) {
			return false;
		}
		if (this.mob.tickCount % 10 != 0) {
			return false;
		}
		NoiseManager.NoiseEvent event = NoiseManager.findNearestAudible(serverLevel, this.mob.position());
		if (event == null) {
			return false;
		}
		double distSq = this.mob.blockPosition().distSqr(event.pos());
		if (distSq < 4.0) {
			return false;
		}
		this.targetNoisePos = event.pos();
		return true;
	}

	@Override
	public boolean canContinueToUse() {
		if (this.targetNoisePos == null) {
			return false;
		}
		if (this.mob.getTarget() != null && this.mob.getTarget().isAlive()) {
			return false;
		}
		return this.mob.blockPosition().distSqr(this.targetNoisePos) > 4.0 && this.repathTicks < 140;
	}

	@Override
	public void start() {
		this.repathTicks = 0;
		moveToNoise();
	}

	@Override
	public void tick() {
		this.repathTicks++;
		if (this.repathTicks % 20 == 0) {
			if (this.mob.level() instanceof ServerLevel serverLevel) {
				NoiseManager.NoiseEvent fresher = NoiseManager.findNearestAudible(serverLevel, this.mob.position());
				if (fresher != null) {
					this.targetNoisePos = fresher.pos();
				}
			}
			moveToNoise();
		}
	}

	@Override
	public void stop() {
		this.targetNoisePos = null;
	}

	private void moveToNoise() {
		if (this.targetNoisePos != null) {
			this.mob.getNavigation().moveTo(
					this.targetNoisePos.getX() + 0.5,
					this.targetNoisePos.getY(),
					this.targetNoisePos.getZ() + 0.5,
					this.speedModifier
			);
		}
	}
}

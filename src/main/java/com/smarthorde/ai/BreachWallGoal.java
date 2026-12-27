package com.smarthorde.ai;

import com.smarthorde.system.NoiseManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

public class BreachWallGoal extends Goal {
	private final Creeper creeper;
	private BlockPos breachPos;
	private int stuckTicks = 0;

	public BreachWallGoal(Creeper creeper) {
		this.creeper = creeper;
		this.setFlags(EnumSet.of(Flag.MOVE));
	}

	@Override
	public boolean canUse() {
		if (this.creeper.isIgnited() || !(this.creeper.level() instanceof ServerLevel serverLevel)
				|| !com.smarthorde.system.GameModeManager.isFullMode(serverLevel)) {
			return false;
		}
		if (this.creeper.tickCount % 12 != 0) {
			return false;
		}

		Vec3 goalVec = getDesiredPosition(serverLevel);
		if (goalVec == null) {
			this.stuckTicks = 0;
			return false;
		}

		double dist = this.creeper.position().distanceTo(goalVec);
		if (dist > 28.0 || dist < 2.2) {
			this.stuckTicks = 0;
			return false;
		}

		// If creeper already has clear line of sight to a close target, let normal stalk/explode run
		LivingEntity target = this.creeper.getTarget();
		if (target != null && this.creeper.hasLineOfSight(target) && dist < 8.0) {
			this.stuckTicks = 0;
			return false;
		}

		// Count stuck / blocked state when navigation cannot finish path to target
		if (this.creeper.getNavigation().isDone() || this.creeper.horizontalCollision) {
			this.stuckTicks += 12;
		} else {
			this.stuckTicks = Math.max(0, this.stuckTicks - 6);
		}

		if (this.stuckTicks < 24) {
			return false;
		}

		BlockPos wall = findWeakestBlockingWall(serverLevel, goalVec);
		if (wall == null) {
			return false;
		}
		this.breachPos = wall;
		return true;
	}

	@Override
	public boolean canContinueToUse() {
		return this.breachPos != null && !this.creeper.isIgnited() && this.creeper.isAlive();
	}

	@Override
	public void tick() {
		if (this.breachPos == null) {
			return;
		}
		double distSq = this.creeper.blockPosition().distSqr(this.breachPos);
		if (distSq <= 6.25) {
			this.creeper.getNavigation().stop();
			this.creeper.ignite();
			this.breachPos = null;
			this.stuckTicks = 0;
		} else {
			this.creeper.getNavigation().moveTo(
					this.breachPos.getX() + 0.5,
					this.breachPos.getY(),
					this.breachPos.getZ() + 0.5,
					1.15
			);
		}
	}

	@Override
	public void stop() {
		this.breachPos = null;
	}

	private Vec3 getDesiredPosition(ServerLevel level) {
		LivingEntity target = this.creeper.getTarget();
		if (target != null && target.isAlive()) {
			return target.position();
		}
		NoiseManager.NoiseEvent noise = NoiseManager.findNearestAudible(level, this.creeper.position());
		if (noise != null) {
			return Vec3.atCenterOf(noise.pos());
		}
		return null;
	}

	private BlockPos findWeakestBlockingWall(ServerLevel level, Vec3 goalVec) {
		Vec3 dir = goalVec.subtract(this.creeper.position());
		Vec3 horiz = new Vec3(dir.x, 0, dir.z);
		if (horiz.lengthSqr() < 0.01) {
			return null;
		}
		horiz = horiz.normalize();

		BlockPos best = null;
		float bestScore = Float.MAX_VALUE;
		BlockPos base = this.creeper.blockPosition();

		for (int step = 1; step <= 3; step++) {
			BlockPos sample = BlockPos.containing(
					base.getX() + 0.5 + horiz.x * step,
					base.getY(),
					base.getZ() + 0.5 + horiz.z * step
			);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					BlockPos candidate = sample.offset(dx, 1, dz);
					BlockState state = level.getBlockState(candidate);
					if (state.isAir() || state.getCollisionShape(level, candidate).isEmpty()) {
						continue;
					}
					float hardness = state.getDestroySpeed(level, candidate);
					if (hardness < 0) {
						// Unbreakable (bedrock) — ignore as preferred target, though blast physics handles it
						continue;
					}
					// Prefer weaker blocks (doors/wood over stone/obsidian) and closer blocks
					float score = hardness + (float) Math.sqrt(base.distSqr(candidate)) * 1.5f;
					if (score < bestScore) {
						bestScore = score;
						best = candidate.immutable();
					}
				}
			}
		}
		return best;
	}
}

package com.smarthorde.ai;

import com.smarthorde.config.ModConfig;
import com.smarthorde.system.NoiseManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

public class MineBlockGoal extends Goal {
	private final Mob mob;
	private BlockPos miningPos;
	private int breakTicks = 0;

	public MineBlockGoal(Mob mob) {
		this.mob = mob;
		this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		if (!(this.mob.level() instanceof ServerLevel serverLevel)
				|| !com.smarthorde.system.GameModeManager.isFullMode(serverLevel)) {
			return false;
		}
		Vec3 goalPos = resolveGoal(serverLevel);
		if (goalPos == null) {
			return false;
		}
		double dist = this.mob.position().distanceTo(goalPos);
		if (dist < 1.8 || dist > 32.0) {
			return false;
		}
		if (!this.mob.horizontalCollision && !this.mob.getNavigation().isDone()) {
			return false;
		}
		BlockPos blockToBreak = pickBlockingBlock(serverLevel, goalPos);
		if (blockToBreak == null) {
			return false;
		}
		this.miningPos = blockToBreak;
		return true;
	}

	@Override
	public boolean canContinueToUse() {
		if (this.miningPos == null || !(this.mob.level() instanceof ServerLevel serverLevel)) {
			return false;
		}
		if (this.mob.blockPosition().distSqr(this.miningPos) > 16.0) {
			return false;
		}
		BlockState state = serverLevel.getBlockState(this.miningPos);
		return !state.isAir() && canMine(serverLevel, this.miningPos, state);
	}

	@Override
	public void start() {
		this.breakTicks = 0;
	}

	@Override
	public void tick() {
		if (this.miningPos == null || !(this.mob.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		BlockState state = serverLevel.getBlockState(this.miningPos);
		if (state.isAir() || !canMine(serverLevel, this.miningPos, state)) {
			stop();
			return;
		}

		this.mob.getLookControl().setLookAt(
				this.miningPos.getX() + 0.5,
				this.miningPos.getY() + 0.5,
				this.miningPos.getZ() + 0.5
		);
		this.mob.getNavigation().stop();

		this.breakTicks++;
		int required = Math.max(12, Math.round(ModConfig.INSTANCE.minerZombieBreakIntervalTicks
				* Math.max(0.6f, Math.min(3.0f, state.getDestroySpeed(serverLevel, this.miningPos) * 0.45f))));

		if (this.breakTicks % 8 == 0) {
			this.mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
		}
		int stage = Math.min(9, (int) ((this.breakTicks / (float) required) * 10.0f));
		serverLevel.destroyBlockProgress(this.mob.getId(), this.miningPos, stage);

		if (this.breakTicks >= required) {
			serverLevel.destroyBlockProgress(this.mob.getId(), this.miningPos, -1);
			serverLevel.destroyBlock(this.miningPos, true, this.mob, 1);
			this.breakTicks = 0;
			this.miningPos = null;
		}
	}

	@Override
	public void stop() {
		if (this.miningPos != null && this.mob.level() instanceof ServerLevel serverLevel) {
			serverLevel.destroyBlockProgress(this.mob.getId(), this.miningPos, -1);
		}
		this.miningPos = null;
		this.breakTicks = 0;
	}

	private Vec3 resolveGoal(ServerLevel level) {
		LivingEntity target = this.mob.getTarget();
		if (target != null && target.isAlive()) {
			return target.position();
		}
		NoiseManager.NoiseEvent noise = NoiseManager.findNearestAudible(level, this.mob.position());
		return noise != null ? Vec3.atCenterOf(noise.pos()) : null;
	}

	private BlockPos pickBlockingBlock(ServerLevel level, Vec3 goalPos) {
		Vec3 dir = goalPos.subtract(this.mob.position());
		Vec3 horiz = new Vec3(dir.x, 0, dir.z);
		if (horiz.lengthSqr() < 0.01) {
			return null;
		}
		horiz = horiz.normalize();
		// Check head height first, then feet height, then digging down/up if needed
		int[] yOffsets = {1, 0, 2};
		for (int dy : yOffsets) {
			BlockPos front = BlockPos.containing(
					this.mob.getX() + horiz.x * 1.15,
					this.mob.getY() + dy,
					this.mob.getZ() + horiz.z * 1.15
			);
			BlockState state = level.getBlockState(front);
			if (!state.isAir() && canMine(level, front, state)) {
				return front.immutable();
			}
		}
		return null;
	}

	private boolean canMine(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.getCollisionShape(level, pos).isEmpty()) {
			return false;
		}
		float hardness = state.getDestroySpeed(level, pos);
		return hardness >= 0.0f && hardness <= ModConfig.INSTANCE.minerZombieMaxHardness;
	}
}

package com.smarthorde.ai;

import com.smarthorde.config.ModConfig;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

public class StealthCreeperGoal extends Goal {
	private final Creeper creeper;
	private int flankSign = 1;
	private int recheckCooldown = 0;

	public StealthCreeperGoal(Creeper creeper) {
		this.creeper = creeper;
		this.setFlags(EnumSet.of(Flag.MOVE));
	}

	@Override
	public boolean canUse() {
		if (!com.smarthorde.system.GameModeManager.isFullMode(this.creeper.level())) {
			return false;
		}
		LivingEntity target = this.creeper.getTarget();
		if (target == null || !target.isAlive() || this.creeper.isIgnited()) {
			return false;
		}
		double distSq = this.creeper.distanceToSqr(target);
		return distSq > 9.0 && distSq < 576.0;
	}

	@Override
	public boolean canContinueToUse() {
		return canUse() && this.creeper.getSwellDir() <= 0;
	}

	@Override
	public void start() {
		this.flankSign = this.creeper.getRandom().nextBoolean() ? 1 : -1;
	}

	@Override
	public void tick() {
		LivingEntity target = this.creeper.getTarget();
		if (target == null) {
			return;
		}
		if (--this.recheckCooldown > 0) {
			return;
		}
		this.recheckCooldown = 6;

		if (isPlayerLookingAtCreeper(target, this.creeper)) {
			// Freeze or sidestep behind the player's peripheral vision / cover
			Vec3 toCreeper = this.creeper.position().subtract(target.position()).normalize();
			Vec3 side = new Vec3(-toCreeper.z * this.flankSign, 0, toCreeper.x * this.flankSign);
			double dist = this.creeper.distanceTo(target);
			if (dist > 7.0) {
				// Strafe sideways + slightly backward to disappear around corners
				Vec3 escape = this.creeper.position().add(side.scale(4.5)).add(toCreeper.scale(1.5));
				this.creeper.getNavigation().moveTo(escape.x, escape.y, escape.z, ModConfig.INSTANCE.stealthCreeperStalkSpeed);
			} else {
				// Hold completely still when spotted up close (creepy statue pause!)
				this.creeper.getNavigation().stop();
			}
		} else {
			// Target isn't looking — sprint directly behind their back
			Vec3 behind = target.position().subtract(target.getLookAngle().multiply(1.0, 0.0, 1.0).normalize().scale(1.2));
			this.creeper.getNavigation().moveTo(behind.x, target.getY(), behind.z, ModConfig.INSTANCE.stealthCreeperStalkSpeed);
		}
	}

	public static boolean isPlayerLookingAtCreeper(LivingEntity player, Creeper creeper) {
		if (!player.hasLineOfSight(creeper)) {
			return false;
		}
		Vec3 view = player.getLookAngle().normalize();
		Vec3 toCreeper = creeper.getEyePosition().subtract(player.getEyePosition()).normalize();
		double dot = view.dot(toCreeper);
		return dot > 0.62;
	}
}

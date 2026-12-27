package com.smarthorde.ai;

import com.smarthorde.config.ModConfig;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

public class PreciseRangedAttackGoal extends Goal {
	private final Monster shooter;
	private final double speedModifier;
	private final int cooldownTicks;
	private final float attackRadiusSqr;
	private int attackTimer = 0;
	private int seeTime = 0;
	private boolean strafeClockwise;
	private boolean strafeBackwards;
	private int strafeTime = -1;

	public PreciseRangedAttackGoal(Monster shooter, double speedModifier, int cooldownTicks, float attackRadius) {
		this.shooter = shooter;
		this.speedModifier = speedModifier;
		this.cooldownTicks = cooldownTicks;
		this.attackRadiusSqr = attackRadius * attackRadius;
		this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		if (!com.smarthorde.system.GameModeManager.isFullMode(this.shooter.level())) {
			return false;
		}
		LivingEntity target = this.shooter.getTarget();
		if (target == null || !target.isAlive()) {
			return false;
		}
		ItemStack main = this.shooter.getMainHandItem();
		return main.is(Items.BOW) || main.is(Items.CROSSBOW) || main.is(Items.TRIDENT);
	}

	@Override
	public boolean canContinueToUse() {
		return canUse();
	}

	@Override
	public void tick() {
		LivingEntity target = this.shooter.getTarget();
		if (target == null) {
			return;
		}
		double distSq = this.shooter.distanceToSqr(target);
		boolean canSee = this.shooter.getSensing().hasLineOfSight(target);
		this.seeTime = canSee ? this.seeTime + 1 : 0;

		if (distSq <= this.attackRadiusSqr && this.seeTime >= 10) {
			this.shooter.getNavigation().stop();
			this.strafeTime++;
		} else {
			this.shooter.getNavigation().moveTo(target, this.speedModifier);
			this.strafeTime = -1;
		}

		if (this.strafeTime >= 20) {
			if (this.shooter.getRandom().nextFloat() < 0.3f) {
				this.strafeClockwise = !this.strafeClockwise;
			}
			if (this.shooter.getRandom().nextFloat() < 0.3f) {
				this.strafeBackwards = !this.strafeBackwards;
			}
			this.strafeTime = 0;
		}

		if (this.strafeTime > -1) {
			if (distSq > this.attackRadiusSqr * 0.75f) {
				this.strafeBackwards = false;
			} else if (distSq < this.attackRadiusSqr * 0.25f) {
				this.strafeBackwards = true;
			}
			this.shooter.getMoveControl().strafe(this.strafeBackwards ? -0.5f : 0.5f, this.strafeClockwise ? 0.5f : -0.5f);
		}

		this.shooter.getLookControl().setLookAt(target, 30.0f, 30.0f);

		if (this.attackTimer > 0) {
			this.attackTimer--;
			return;
		}
		if (!canSee || distSq > this.attackRadiusSqr * 1.15f) {
			return;
		}

		ItemStack weapon = this.shooter.getMainHandItem();
		fireAt(target, weapon);
		this.attackTimer = this.cooldownTicks;
	}

	private void fireAt(LivingEntity target, ItemStack weapon) {
		double speed = ModConfig.INSTANCE.skeletonArrowSpeed;
		float inaccuracy = (float) ModConfig.INSTANCE.skeletonArrowInaccuracy;

		Vec3 shooterPos = new Vec3(this.shooter.getX(), this.shooter.getEyeY() - 0.1, this.shooter.getZ());
		Vec3 targetAim = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);

		if (ModConfig.INSTANCE.skeletonLeadPrediction) {
			double dist = shooterPos.distanceTo(targetAim);
			double travelTicks = dist / Math.max(0.8, speed);
			Vec3 vel = target.getDeltaMovement();
			targetAim = targetAim.add(vel.x * travelTicks * 0.65, 0.0, vel.z * travelTicks * 0.65);
		}

		double dx = targetAim.x - shooterPos.x;
		double dy = targetAim.y - shooterPos.y;
		double dz = targetAim.z - shooterPos.z;
		double horizDist = Math.sqrt(dx * dx + dz * dz);

		if (weapon.is(Items.TRIDENT)) {
			ThrownTrident trident = new ThrownTrident(this.shooter.level(), this.shooter, weapon.copy());
			trident.setBaseDamage(4.5);
			trident.shoot(dx, dy + horizDist * 0.18, dz, (float) (speed * 0.92), inaccuracy);
			this.shooter.level().addFreshEntity(trident);
			this.shooter.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
			return;
		}

		Arrow arrow = new Arrow(this.shooter.level(), this.shooter, new ItemStack(Items.ARROW), weapon);
		if (weapon.is(Items.CROSSBOW)) {
			arrow.setBaseDamage(4.2);
			arrow.shoot(dx, dy + horizDist * 0.11, dz, (float) (speed * 1.25), Math.max(0.4f, inaccuracy * 0.5f));
		} else {
			arrow.setBaseDamage(3.0);
			arrow.shoot(dx, dy + horizDist * 0.16, dz, (float) speed, inaccuracy);
		}
		this.shooter.level().addFreshEntity(arrow);
		this.shooter.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
	}
}

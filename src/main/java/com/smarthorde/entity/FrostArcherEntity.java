package com.smarthorde.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Cloaked Frost-Shard Crossbow Skeleton (Ледяной Осколочник):
 * - 34 HP, tattered fur hood & crystal ice crossbow!
 * - Fires high-velocity frost icicle bolts that slow & freeze!
 */
public class FrostArcherEntity extends Monster {
	private int shootCd = 45;

	public FrostArcherEntity(EntityType<? extends FrostArcherEntity> type, Level level) {
		super(type, level);
		this.xpReward = 14;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 34.0)
				.add(Attributes.ARMOR, 3.0)
				.add(Attributes.MOVEMENT_SPEED, 0.27)
				.add(Attributes.ATTACK_DAMAGE, 4.0)
				.add(Attributes.FOLLOW_RANGE, 40.0);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.9));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
		this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Villager.class, true));
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel sl) || !this.isAlive()) {
			return;
		}
		if (this.shootCd > 0) this.shootCd--;
		LivingEntity target = this.getTarget();
		if (target == null || !target.isAlive()) {
			return;
		}
		double d = this.distanceTo(target);
		this.getLookControl().setLookAt(target, 30.0f, 30.0f);
		if (d > 18.0) {
			this.getNavigation().moveTo(target, 1.05);
		} else if (d < 6.5) {
			// Kite away politely like a smart archer!
			Vec3 away = this.position().subtract(target.position()).normalize().scale(6.0);
			this.getNavigation().moveTo(this.getX() + away.x, this.getY(), this.getZ() + away.z, 1.05);
		} else {
			this.getNavigation().stop();
		}

		if (this.shootCd <= 0 && d <= 26.0 && this.hasLineOfSight(target)) {
			this.shootCd = 46 + sl.getRandom().nextInt(16);
			fireIcicleBolt(sl, target);
		}
	}

	private void fireIcicleBolt(ServerLevel sl, LivingEntity target) {
		Arrow arrow = new Arrow(sl, this, new ItemStack(Items.ARROW), null);
		arrow.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 90, 1));
		arrow.setBaseDamage(4.5);
		double dx = target.getX() - this.getX();
		double dy = target.getY(0.55) - arrow.getY();
		double dz = target.getZ() - this.getZ();
		double horiz = Math.hypot(dx, dz);
		arrow.shoot(dx, dy + horiz * 0.14, dz, 1.85f, 3.0f);
		sl.addFreshEntity(arrow);
		sl.playSound(null, this.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.HOSTILE, 1.0f, 1.35f);
		sl.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 1.4, this.getZ(), 8, 0.25, 0.25, 0.25, 0.05);
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel sl) {
			this.spawnAtLocation(sl, new ItemStack(Items.BONE, 1 + sl.getRandom().nextInt(2)));
			this.spawnAtLocation(sl, new ItemStack(Items.ARROW, 2 + sl.getRandom().nextInt(4)));
			this.spawnAtLocation(sl, new ItemStack(Items.SNOWBALL, 2 + sl.getRandom().nextInt(3)));
		}
	}
}
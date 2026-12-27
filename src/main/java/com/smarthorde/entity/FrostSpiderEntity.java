package com.smarthorde.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Ice-Crystal Ambush Spider (Ледяной Паук-Засадник):
 * - 38 HP, super fast on snow, 8 angular ice-crystal legs!
 * - Spits a freezing frost-web blast every 4s that roots & chills the target without ugly permanent cobwebs!
 */
public class FrostSpiderEntity extends Monster {
	private int spitCd = 55;

	public FrostSpiderEntity(EntityType<? extends FrostSpiderEntity> type, Level level) {
		super(type, level);
		this.xpReward = 15;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 38.0)
				.add(Attributes.ARMOR, 4.0)
				.add(Attributes.MOVEMENT_SPEED, 0.35)
				.add(Attributes.ATTACK_DAMAGE, 6.0)
				.add(Attributes.FOLLOW_RANGE, 38.0)
				.add(Attributes.STEP_HEIGHT, 1.25);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new LeapAtTargetGoal(this, 0.48f));
		this.goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.25, true));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.9));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 14.0f));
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
		if (this.tickCount % 6 == 0) {
			sl.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 0.5, this.getZ(), 1, 0.45, 0.2, 0.45, 0.01);
		}
		if (this.spitCd > 0) this.spitCd--;
		LivingEntity target = this.getTarget();
		if (target != null && target.isAlive() && this.spitCd <= 0) {
			double d = this.distanceTo(target);
			if (d >= 4.0 && d <= 14.0 && this.hasLineOfSight(target)) {
				this.spitCd = 80;
				fireFrostWeb(sl, target);
			}
		}
	}

	private void fireFrostWeb(ServerLevel sl, LivingEntity target) {
		Vec3 from = this.position().add(0.0, 0.6, 0.0);
		Vec3 to = target.position().add(0.0, 1.0, 0.0);
		sl.playSound(null, this.blockPosition(), SoundEvents.SNOW_PLACE, SoundSource.HOSTILE, 1.4f, 1.5f);
		sl.playSound(null, this.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 0.8f, 1.75f);
		for (int i = 1; i <= 14; i++) {
			Vec3 p = from.lerp(to, i / 14.0);
			sl.sendParticles(ParticleTypes.SNOWFLAKE, p.x, p.y, p.z, 3, 0.12, 0.12, 0.12, 0.02);
		}
		target.hurtServer(sl, sl.damageSources().mobAttack(this), 4.0f);
		target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 55, 3)); // brief frost-web root!
		target.setTicksFrozen(Math.min(240, target.getTicksFrozen() + 140));
		sl.sendParticles(ParticleTypes.ITEM_SNOWBALL, target.getX(), target.getY() + 1.0, target.getZ(), 18, 0.45, 0.55, 0.45, 0.08);
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean ok = super.doHurtTarget(level, target);
		if (ok && target instanceof LivingEntity le) {
			le.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1));
			le.setTicksFrozen(Math.min(220, le.getTicksFrozen() + 80));
		}
		return ok;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel sl) {
			sl.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 0.5, this.getZ(), 20, 0.5, 0.4, 0.5, 0.1);
			this.spawnAtLocation(sl, new ItemStack(Items.STRING, 1 + sl.getRandom().nextInt(3)));
			this.spawnAtLocation(sl, new ItemStack(Items.PACKED_ICE, 1 + sl.getRandom().nextInt(2)));
			if (sl.getRandom().nextFloat() < 0.35f) {
				this.spawnAtLocation(sl, new ItemStack(Items.SPIDER_EYE, 1));
			}
		}
	}
}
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

/**
 * Heavy Frost-Encrusted Winter Zombie (Зомби-Обмороженный):
 * - 48 HP, 6 Armor, inflicts freezing frost & Slowness II on melee hits!
 * - Shatters into swirling ice crystals on death!
 */
public class FrostZombieEntity extends Monster {
	public FrostZombieEntity(EntityType<? extends FrostZombieEntity> type, Level level) {
		super(type, level);
		this.xpReward = 14;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 48.0)
				.add(Attributes.ARMOR, 6.0)
				.add(Attributes.MOVEMENT_SPEED, 0.23)
				.add(Attributes.ATTACK_DAMAGE, 7.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.45)
				.add(Attributes.FOLLOW_RANGE, 36.0);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.85));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
		this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Villager.class, true));
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level() instanceof ServerLevel sl && this.isAlive() && this.tickCount % 7 == 0) {
			sl.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 1.25, this.getZ(), 2, 0.35, 0.55, 0.35, 0.01);
		}
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean hit = super.doHurtTarget(level, target);
		if (hit && target instanceof LivingEntity le) {
			le.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 1));
			le.setTicksFrozen(Math.min(240, le.getTicksFrozen() + 120));
			level.playSound(null, le.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 0.7f, 1.45f);
			level.sendParticles(ParticleTypes.SNOWFLAKE, le.getX(), le.getY() + 1.0, le.getZ(), 10, 0.35, 0.45, 0.35, 0.05);
		}
		return hit;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.2f, 0.85f);
			sl.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 1.0, this.getZ(), 24, 0.45, 0.7, 0.45, 0.12);
			this.spawnAtLocation(sl, new ItemStack(Items.PACKED_ICE, 1 + sl.getRandom().nextInt(3)));
			this.spawnAtLocation(sl, new ItemStack(Items.SNOWBALL, 2 + sl.getRandom().nextInt(4)));
			this.spawnAtLocation(sl, new ItemStack(Items.ROTTEN_FLESH, 1 + sl.getRandom().nextInt(2)));
			if (sl.getRandom().nextFloat() < 0.25f) {
				this.spawnAtLocation(sl, new ItemStack(Items.BLUE_ICE, 1));
			}
		}
	}
}
package com.smarthorde.item;

import com.smarthorde.entity.livestock.ZombieLivestockEntity;
import com.smarthorde.system.CombatStateTracker;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public class InfectionScytheItem extends Item {
	public InfectionScytheItem(Properties properties) {
		super(properties);
	}

	@Override
	public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		super.postHurtEnemy(stack, target, attacker);
		if (!(target.level() instanceof ServerLevel level)) {
			return;
		}

		// Wide 4-block sweeping life-steal arc + 10s zombie charm!
		List<LivingEntity> around = level.getEntitiesOfClass(
				LivingEntity.class,
				target.getBoundingBox().inflate(4.0, 1.5, 4.0),
				e -> e != attacker && e.isAlive()
		);
		int healedTargets = 0;
		for (LivingEntity e : around) {
			if (e != target) {
				e.hurtServer(level, level.damageSources().mobAttack(attacker), 4.5f);
			}
			healedTargets++;
			if (e instanceof Zombie || e instanceof ZombieLivestockEntity) {
				CombatStateTracker.charmMob(e.getUUID(), attacker.getUUID(), level.getGameTime(), 200); // 10s!
				level.sendParticles(ParticleTypes.WITCH, e.getX(), e.getY() + 1.2, e.getZ(), 5, 0.25, 0.35, 0.25, 0.04);
			}
		}
		if (healedTargets > 0) {
			attacker.heal(healedTargets * 1.5f);
			level.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY() + 0.8, target.getZ(), 1, 0.1, 0.1, 0.1, 0.0);
			level.playSound(null, attacker.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.25f, 1.8f);
		}
	}
}

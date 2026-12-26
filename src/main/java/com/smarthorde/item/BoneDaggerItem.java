package com.smarthorde.item;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public class BoneDaggerItem extends Item {
	public BoneDaggerItem(Properties properties) {
		super(properties);
	}

	@Override
	public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		super.postHurtEnemy(stack, target, attacker);
		if (!(target.level() instanceof ServerLevel level)) {
			return;
		}
		// Backstab bonus (+4.0 damage) when striking from behind!
		Vec3 attackDir = target.position().subtract(attacker.position()).multiply(1.0, 0.0, 1.0).normalize();
		Vec3 targetLook = target.getLookAngle().multiply(1.0, 0.0, 1.0).normalize();
		if (attackDir.dot(targetLook) > 0.45) {
			target.hurtServer(level, level.damageSources().mobAttack(attacker), 4.0f);
			level.playSound(null, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 0.9f, 1.6f);
			level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + 1.0, target.getZ(), 10, 0.25, 0.3, 0.25, 0.15);
		}
	}
}

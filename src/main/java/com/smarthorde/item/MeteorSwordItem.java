package com.smarthorde.item;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Forged from fallen 3D Meteorite Core & Shards (Метеоритный Клинок):
 * - Massive fiery strikes + ignites foes + unleashes a scorching shockwave burst every 3rd hit!
 */
public class MeteorSwordItem extends Item {
	private int hitCounter = 0;

	public MeteorSwordItem(Properties properties) {
		super(properties);
	}

	@Override
	public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		super.hurtEnemy(stack, target, attacker);
		target.setRemainingFireTicks(Math.max(target.getRemainingFireTicks(), 100));
		if (!(target.level() instanceof ServerLevel sl)) return;
		this.hitCounter++;
		if (this.hitCounter % 3 == 0) {
			Vec3 c = target.position().add(0.0, 0.8, 0.0);
			sl.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.3f, 1.15f);
			sl.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 26, 1.2, 0.5, 1.2, 0.14);
			sl.sendParticles(ParticleTypes.LAVA, c.x, c.y, c.z, 10, 0.8, 0.4, 0.8, 0.15);
			for (Monster m : sl.getEntitiesOfClass(Monster.class, AABB.ofSize(c, 7.0, 4.0, 7.0), LivingEntity::isAlive)) {
				if (m != target && m != attacker) {
					m.hurtServer(sl, sl.damageSources().mobAttack(attacker), 7.0f);
					m.setRemainingFireTicks(Math.max(m.getRemainingFireTicks(), 80));
				}
			}
		}
	}
}
package com.smarthorde.item;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

public class ShadowBladeItem extends Item {
	public ShadowBladeItem(Properties properties) {
		super(properties);
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
		super.inventoryTick(stack, level, entity, slot);
		if (slot == EquipmentSlot.MAINHAND && entity instanceof Player player && player.isCrouching()) {
			// Quiet ghostly invisibility while sneaking with Shadow Blade!
			player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 12, 0, false, false, false));
			if (level.getGameTime() % 8 == 0) {
				level.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 0.6, player.getZ(), 1, 0.2, 0.3, 0.2, 0.01);
			}
		}
	}

	@Override
	public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		super.postHurtEnemy(stack, target, attacker);
		if (!(target.level() instanceof ServerLevel level)) {
			return;
		}
		boolean stealthStrike = attacker.hasEffect(MobEffects.INVISIBILITY) || attacker.isCrouching();
		if (stealthStrike) {
			attacker.removeEffect(MobEffects.INVISIBILITY);
			// Heavy shadow strike (+10 bonus ~2.5x feel) + Blindness + dash behind target!
			target.hurtServer(level, level.damageSources().mobAttack(attacker), 10.0f);
			target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 65, 0));
			level.playSound(null, target.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.1f, 1.4f);
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, target.getX(), target.getY() + 1.0, target.getZ(), 16, 0.4, 0.6, 0.4, 0.06);

			if (attacker instanceof ServerPlayer sp) {
				Vec3 behind = target.position().subtract(target.getLookAngle().multiply(1.0, 0.0, 1.0).normalize().scale(2.1));
				sp.teleportTo(level, behind.x, target.getY(), behind.z, Set.of(), sp.getYRot() + 180.0f, sp.getXRot(), false);
			}
		}
	}
}

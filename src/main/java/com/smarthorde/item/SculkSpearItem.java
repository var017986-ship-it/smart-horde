package com.smarthorde.item;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class SculkSpearItem extends Item {
	public SculkSpearItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.getCooldowns().isOnCooldown(stack)) {
			return InteractionResult.FAIL;
		}
		if (!(level instanceof ServerLevel serverLevel)) {
			return InteractionResult.SUCCESS;
		}

		// Right-click: Short piercing Sculk sonic wave!
		Vec3 start = player.getEyePosition();
		Vec3 dir = player.getLookAngle().normalize();
		serverLevel.playSound(null, player.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.0f, 1.35f);

		for (int i = 1; i <= 8; i++) {
			Vec3 p = start.add(dir.scale(i));
			serverLevel.sendParticles(ParticleTypes.SCULK_SOUL, p.x, p.y, p.z, 2, 0.12, 0.12, 0.12, 0.02);
			AABB box = new AABB(p.x - 1.1, p.y - 1.1, p.z - 1.1, p.x + 1.1, p.y + 1.1, p.z + 1.1);
			List<LivingEntity> targets = serverLevel.getEntitiesOfClass(LivingEntity.class, box, e -> e != player && e.isAlive());
			for (LivingEntity e : targets) {
				e.hurtServer(serverLevel, serverLevel.damageSources().sonicBoom(player), 7.0f);
				e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
				e.push(dir.x * 0.9, 0.25, dir.z * 0.9);
			}
		}

		player.getCooldowns().addCooldown(stack, 80); // 4s
		return InteractionResult.SUCCESS;
	}
}

package com.smarthorde.item;

import com.smarthorde.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class ChampionHammerItem extends Item {
	public ChampionHammerItem(Properties properties) {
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

		// Right-click: Champion Slam shockwave knockback!
		serverLevel.playSound(null, player.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 1.5f, 1.0f);
		serverLevel.playSound(null, player.blockPosition(), ModSounds.JOHN_CENA_BLAST, SoundSource.PLAYERS, 0.7f, 1.1f);
		serverLevel.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, player.getX(), player.getY() + 0.3, player.getZ(), 1, 0.3, 0.1, 0.3, 0.0);
		serverLevel.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 0.3, player.getZ(), 8, 1.6, 0.2, 1.6, 0.04);

		List<LivingEntity> targets = serverLevel.getEntitiesOfClass(
				LivingEntity.class,
				player.getBoundingBox().inflate(5.0, 2.0, 5.0),
				e -> e != player && e.isAlive()
		);
		for (LivingEntity e : targets) {
			e.hurtServer(serverLevel, serverLevel.damageSources().playerAttack(player), 8.0f);
			Vec3 push = e.position().subtract(player.position()).normalize();
			e.push(push.x * 1.4, 0.55, push.z * 1.4);
		}

		player.getCooldowns().addCooldown(stack, 100); // 5s
		return InteractionResult.SUCCESS;
	}
}

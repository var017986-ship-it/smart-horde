package com.smarthorde.item;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

public class BoneShotgunItem extends Item {
	public BoneShotgunItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.getCooldowns().isOnCooldown(stack)) {
			return InteractionResult.FAIL;
		}
		if (!player.getAbilities().instabuild && !consumeAmmo(player)) {
			return InteractionResult.FAIL;
		}

		if (level instanceof ServerLevel serverLevel) {
			// Fan of 5 sharp bone arrows!
			float[] yawOffsets = {-10.0f, -5.0f, 0.0f, 5.0f, 10.0f};
			for (float dyaw : yawOffsets) {
				Arrow arrow = new Arrow(serverLevel, player, new ItemStack(Items.ARROW), stack);
				arrow.setBaseDamage(3.2);
				float dpitch = (serverLevel.getRandom().nextFloat() - 0.5f) * 3.0f;
				arrow.shootFromRotation(player, player.getXRot() + dpitch, player.getYRot() + dyaw, 0.0f, 2.35f, 2.0f);
				serverLevel.addFreshEntity(arrow);
			}
			serverLevel.playSound(null, player.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 1.1f, 1.35f);
			serverLevel.sendParticles(ParticleTypes.CRIT, player.getX() + player.getLookAngle().x, player.getEyeY(), player.getZ() + player.getLookAngle().z, 10, 0.3, 0.2, 0.3, 0.15);
		}
		player.getCooldowns().addCooldown(stack, 32); // 1.6s
		return InteractionResult.SUCCESS;
	}

	private boolean consumeAmmo(Player player) {
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack s = player.getInventory().getItem(i);
			if (s.is(Items.ARROW) || s.is(Items.BONE)) {
				s.shrink(1);
				return true;
			}
		}
		return false;
	}
}

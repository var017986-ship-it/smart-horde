package com.smarthorde.item;

import com.smarthorde.entity.projectile.BoomerangProjectileEntity;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class MinerBoomerangItem extends Item {
	public MinerBoomerangItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.getCooldowns().isOnCooldown(stack)) {
			return InteractionResult.FAIL;
		}
		if (!level.isClientSide()) {
			BoomerangProjectileEntity boom = new BoomerangProjectileEntity(level, player);
			boom.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, 1.55f, 0.5f);
			level.addFreshEntity(boom);
			level.playSound(null, player.blockPosition(), SoundEvents.MACE_SMASH_AIR, SoundSource.PLAYERS, 0.8f, 1.4f);
		}
		player.getCooldowns().addCooldown(stack, 56); // 2.8s
		return InteractionResult.SUCCESS;
	}
}

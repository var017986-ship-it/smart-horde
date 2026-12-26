package com.smarthorde.item;

import com.smarthorde.entity.projectile.GrenadeProjectileEntity;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class GunpowderGrenadeItem extends Item {
	public GunpowderGrenadeItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!level.isClientSide()) {
			GrenadeProjectileEntity grenade = new GrenadeProjectileEntity(level, player, false);
			grenade.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, 1.2f, 2.0f);
			level.addFreshEntity(grenade);
			level.playSound(null, player.blockPosition(), SoundEvents.SPLASH_POTION_THROW, SoundSource.PLAYERS, 0.9f, 1.1f);
		}
		if (!player.getAbilities().instabuild) {
			stack.shrink(1);
		}
		player.getCooldowns().addCooldown(stack, 18);
		return InteractionResult.SUCCESS;
	}
}

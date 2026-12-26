package com.smarthorde.item;

import com.smarthorde.entity.projectile.GrenadeProjectileEntity;
import com.smarthorde.registry.ModItems;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class PowderLauncherItem extends Item {
	public PowderLauncherItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.getCooldowns().isOnCooldown(stack)) {
			return InteractionResult.FAIL;
		}
		boolean champion = player.isCrouching();
		int cost = champion ? 2 : 1;

		if (!player.getAbilities().instabuild && !consumeGrenades(player, cost)) {
			return InteractionResult.FAIL;
		}

		if (!level.isClientSide()) {
			GrenadeProjectileEntity grenade = new GrenadeProjectileEntity(level, player, champion);
			grenade.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, champion ? 1.5f : 1.75f, 1.5f);
			level.addFreshEntity(grenade);
			level.playSound(null, player.blockPosition(), SoundEvents.SPLASH_POTION_THROW, SoundSource.PLAYERS, 1.2f, champion ? 0.55f : 0.85f);
		}
		player.getCooldowns().addCooldown(stack, champion ? 60 : 22);
		return InteractionResult.SUCCESS;
	}

	private boolean consumeGrenades(Player player, int needed) {
		int found = 0;
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack s = player.getInventory().getItem(i);
			if (s.is(ModItems.GUNPOWDER_GRENADE)) {
				found += s.getCount();
			}
		}
		if (found < needed) {
			return false;
		}
		int remaining = needed;
		for (int i = 0; i < player.getInventory().getContainerSize() && remaining > 0; i++) {
			ItemStack s = player.getInventory().getItem(i);
			if (s.is(ModItems.GUNPOWDER_GRENADE)) {
				int take = Math.min(remaining, s.getCount());
				s.shrink(take);
				remaining -= take;
			}
		}
		return true;
	}
}

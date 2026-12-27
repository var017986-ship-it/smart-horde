package com.smarthorde.item;

import com.smarthorde.system.SymbiotePlayerManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** Craftable Spider-Man Web Shooter: RMB = swing/zip up to 52 blks, Shift+RMB = snare & pull mob! */
public class WebShooterItem extends Item {
	public WebShooterItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
			var stack = player.getItemInHand(hand);
			if (player.getCooldowns().isOnCooldown(stack)) {
				return InteractionResult.FAIL;
			}
			SymbiotePlayerManager.triggerWebShoot(sl, sp, false);
			player.getCooldowns().addCooldown(stack, 20); // 1.0s visual hotbar cooldown
		}
		return InteractionResult.SUCCESS;
	}
}
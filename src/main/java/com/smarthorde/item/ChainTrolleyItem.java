package com.smarthorde.item;

import com.smarthorde.system.ChainZiplineManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/**
 * Chain Trolley (Каретка для цепи):
 * - Hold and press RMB near any zipline created by the Chain Launcher to ride swiftly across!
 * - Press Shift anytime to detach safely with temporary fall-damage immunity.
 */
public class ChainTrolleyItem extends Item {
	public ChainTrolleyItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer sp)) {
			return InteractionResult.SUCCESS;
		}
		boolean mounted = ChainZiplineManager.tryMountNearest(serverLevel, sp);
		if (!mounted) {
			sp.sendOverlayMessage(Component.literal("§7Подойди ближе к натянутой цепи (до 4 бл.)."));
			return InteractionResult.PASS;
		}
		return InteractionResult.SUCCESS;
	}
}

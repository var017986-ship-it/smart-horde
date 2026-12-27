package com.smarthorde.item;

import com.smarthorde.system.SymbiotePlayerManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Usable power gland / cure item: type 0 = Anti-Venom purge, 1 = Red Spider power, 2 = Organic Spider power! */
public class BioSerumItem extends Item {
	private final int mode;

	public BioSerumItem(Properties properties, int mode) {
		super(properties);
		this.mode = mode;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
			if (!com.smarthorde.system.GameModeManager.isFullMode(sl)) {
				sp.sendOverlayMessage(net.minecraft.network.chat.Component.literal("§cДоступно только в режиме «С дополнениями»!"));
				return InteractionResult.FAIL;
			}
			if (this.mode == 0) {
				SymbiotePlayerManager.removeSymbiote(sl, sp, true);
			} else {
				SymbiotePlayerManager.grantSpiderPower(sl, sp, this.mode);
			}
			if (!sp.isCreative()) stack.shrink(1);
		}
		return InteractionResult.SUCCESS;
	}
}
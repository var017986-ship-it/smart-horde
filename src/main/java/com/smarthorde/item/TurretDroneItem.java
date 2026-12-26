package com.smarthorde.item;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

public class TurretDroneItem extends Item {
	private final int droneType;

	public TurretDroneItem(Properties props) {
		this(props, 0);
	}

	public TurretDroneItem(Properties props, int droneType) {
		super(props);
		this.droneType = droneType;
	}

	public int getDroneType() {
		return this.droneType;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
			com.smarthorde.system.DroneSlotManager.bindAndDeploy(sl, sp, this.droneType);
			player.sendOverlayMessage(Component.literal("§b[Слот Дрона] §aДрон экипирован! §7При гибели сам вернётся за 10с. ПКМ по дрону — режим."));
			if (!player.isCreative()) {
				player.getItemInHand(hand).shrink(1);
			}
		}
		return InteractionResult.SUCCESS;
	}
}

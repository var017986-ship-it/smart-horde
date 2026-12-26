package com.smarthorde.item;

import com.smarthorde.entity.TurretDroneEntity;
import com.smarthorde.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class TurretDroneItem extends Item {
	public TurretDroneItem(Properties props) {
		super(props);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (level instanceof ServerLevel sl && player instanceof net.minecraft.server.level.ServerPlayer sp) {
			com.smarthorde.system.DroneSlotManager.bindAndDeploy(sl, sp);
			player.sendOverlayMessage(Component.literal("§b[Слот Дрона] §aДрон привязан навсегда! §7При гибели сам вернётся через 10 сек. ПКМ по дрону — режим."));
			if (!player.isCreative()) {
				stack.shrink(1);
			}
		}
		return InteractionResult.SUCCESS;
	}
}

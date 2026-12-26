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
		if (level instanceof ServerLevel sl) {
			TurretDroneEntity drone = ModEntities.TURRET_DRONE.create(sl, EntitySpawnReason.SPAWN_ITEM_USE);
			if (drone != null) {
				Vec3 spawn = player.position().add(player.getLookAngle().scale(1.6)).add(0.0, 1.8, 0.0);
				drone.setPos(spawn.x, spawn.y, spawn.z);
				drone.setOwner(player);
				sl.addFreshEntity(drone);
				sl.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.2f, 1.55f);
				sl.sendParticles(ParticleTypes.END_ROD, spawn.x, spawn.y, spawn.z, 12, 0.3, 0.3, 0.3, 0.05);
				player.sendOverlayMessage(Component.literal("§b[Дрон-Турель] §aРазвёрнут! §7ПКМ по дрону — сменить режим."));
				if (!player.isCreative()) {
					stack.shrink(1);
				}
			}
		}
		return InteractionResult.SUCCESS;
	}
}

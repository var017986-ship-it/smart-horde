package com.smarthorde.item;

import com.smarthorde.entity.CyborgWolfEntity;
import com.smarthorde.registry.ModEntities;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class CyborgWolfItem extends Item {
	public CyborgWolfItem(Properties props) {
		super(props);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
			Vec3 fwd = player.getLookAngle();
			Vec3 flat = new Vec3(fwd.x, 0.0, fwd.z);
			flat = flat.lengthSqr() > 0.01 ? flat.normalize() : new Vec3(1.0, 0.0, 0.0);
			CyborgWolfEntity wolf = ModEntities.CYBORG_WOLF.create(sl, EntitySpawnReason.EVENT);
			if (wolf != null) {
				wolf.setPos(player.getX() + flat.x * 2.5, player.getY(), player.getZ() + flat.z * 2.5);
				wolf.setYRot(player.getYRot());
				wolf.setOwner(player);
				wolf.setPersistenceRequired();
				sl.addFreshEntity(wolf);
				sl.playSound(null, wolf.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0f, 1.4f);
				sp.sendOverlayMessage(Component.literal("§b[Волк-Киборг] §aПризван! §fПКМ — оседлать (байк), Shift+ПКМ — рюкзак (27 слотов)."));
				if (!player.isCreative()) {
					player.getItemInHand(hand).shrink(1);
				}
			}
		}
		return InteractionResult.SUCCESS;
	}
}

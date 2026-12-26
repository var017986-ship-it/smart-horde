package com.smarthorde.item;

import com.smarthorde.entity.SilverBoardEntity;
import com.smarthorde.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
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

public class SilverBoardItem extends Item {
	public SilverBoardItem(Properties props) {
		super(props);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.isPassenger()) {
			return InteractionResult.PASS;
		}
		if (level instanceof ServerLevel sl) {
			SilverBoardEntity board = ModEntities.SILVER_BOARD.create(sl, EntitySpawnReason.SPAWN_ITEM_USE);
			if (board != null) {
				board.setPos(player.getX(), player.getY() - 0.1, player.getZ());
				board.setYRot(player.getYRot());
				board.setOwner(player);
				sl.addFreshEntity(board);
				player.startRiding(board, true, false);
				sl.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_2.value(), SoundSource.PLAYERS, 1.4f, 1.4f);
				sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY(), player.getZ(), 16, 0.5, 0.2, 0.5, 0.08);
				if (!player.isCreative()) {
					stack.shrink(1);
				}
			}
		}
		return InteractionResult.SUCCESS;
	}
}

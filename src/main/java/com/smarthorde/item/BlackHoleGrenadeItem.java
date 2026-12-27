package com.smarthorde.item;

import com.smarthorde.entity.BlackHoleEntity;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Throws a Black Hole Gravity Singularity at the targeted point (up to 38 blocks away)!
 */
public class BlackHoleGrenadeItem extends Item {
	public BlackHoleGrenadeItem(Properties props) {
		super(props);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		var stack = player.getItemInHand(hand);
		if (player.getCooldowns().isOnCooldown(stack)) {
			return InteractionResult.FAIL;
		}
		if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
			if (!com.smarthorde.system.GameModeManager.isFullMode(sl)) {
				sp.sendOverlayMessage(Component.literal("§c[Чёрная Дыра] Доступна только в режиме «С дополнениями»!"));
				return InteractionResult.FAIL;
			}
			Vec3 eye = player.getEyePosition();
			Vec3 look = player.getLookAngle().normalize();
			BlockHitResult hit = sl.clip(new ClipContext(eye, eye.add(look.scale(38.0)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
			Vec3 spawnPos = hit.getType() != HitResult.Type.MISS
					? hit.getLocation().add(0.0, 1.35, 0.0)
					: eye.add(look.scale(16.0));

			BlackHoleEntity hole = ModEntities.BLACK_HOLE.create(sl, EntitySpawnReason.EVENT);
			if (hole != null) {
				hole.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
				hole.setOwner(sp);
				sl.addFreshEntity(hole);
				com.smarthorde.system.BlackHoleManager.register(sl, hole, sp.getUUID());
				sl.playSound(null, player.blockPosition(), SoundEvents.ENDER_PEARL_THROW, SoundSource.PLAYERS, 1.1f, 0.7f);
				if (!player.isCreative()) {
					stack.shrink(1);
					player.getCooldowns().addCooldown(stack, 80);
				}
			}
		}
		return InteractionResult.SUCCESS;
	}
}

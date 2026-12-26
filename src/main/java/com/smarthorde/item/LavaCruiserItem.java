package com.smarthorde.item;

import com.smarthorde.entity.LavaCruiserEntity;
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
 * Deploys the armored Nether Lava Cruiser directly onto Lava, Water, or Ground!
 */
public class LavaCruiserItem extends Item {
	public LavaCruiserItem(Properties props) {
		super(props);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
			Vec3 eye = player.getEyePosition();
			Vec3 look = player.getLookAngle().normalize();
			BlockHitResult hit = sl.clip(new ClipContext(eye, eye.add(look.scale(7.5)), ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
			Vec3 spawnPos = hit.getType() != HitResult.Type.MISS
					? hit.getLocation().add(0.0, 0.25, 0.0)
					: player.position().add(look.x * 3.0, 0.2, look.z * 3.0);

			LavaCruiserEntity boat = ModEntities.LAVA_CRUISER.create(sl, EntitySpawnReason.EVENT);
			if (boat != null) {
				boat.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
				boat.setYRot(player.getYRot());
				boat.yBodyRot = player.getYRot();
				sl.addFreshEntity(boat);
				sl.playSound(null, boat.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.0f, 0.72f);
				sp.sendOverlayMessage(Component.literal("§6[Лавовый Крейсер] §aСпущен на воду/лаву! §fПКМ — сесть, Shift+ПКМ — забрать."));
				if (!player.isCreative()) {
					player.getItemInHand(hand).shrink(1);
				}
			}
		}
		return InteractionResult.SUCCESS;
	}
}

package com.smarthorde.item;

import com.smarthorde.entity.MobileBaseEntity;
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

public class MobileBaseItem extends Item {
	public MobileBaseItem(Properties props) {
		super(props);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
			Vec3 eye = player.getEyePosition();
			Vec3 look = player.getLookAngle().normalize();
			BlockHitResult hit = sl.clip(new ClipContext(eye, eye.add(look.scale(8.5)), ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
			Vec3 spawnPos = hit.getType() != HitResult.Type.MISS
					? hit.getLocation().add(0.0, 0.35, 0.0)
					: player.position().add(look.x * 4.0, 0.25, look.z * 4.0);

			MobileBaseEntity rv = ModEntities.MOBILE_BASE.create(sl, EntitySpawnReason.EVENT);
			if (rv != null) {
				rv.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
				rv.setYRot(player.getYRot());
				rv.yBodyRot = player.getYRot();
				rv.setPersistenceRequired();
				sl.addFreshEntity(rv);
				sl.playSound(null, rv.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.3f, 0.65f);
				sp.sendOverlayMessage(Component.literal("§6§l[Дом на колёсах] §aРазвёрнут! §fПКМ — сесть (2 места), Shift+ПКМ — Сундук (27 слотов)."));
				if (!player.isCreative()) {
					player.getItemInHand(hand).shrink(1);
				}
			}
		}
		return InteractionResult.SUCCESS;
	}
}

package com.smarthorde.item;

import com.smarthorde.entity.OrbitalSatelliteEntity;
import com.smarthorde.registry.ModEntities;
import net.minecraft.core.BlockPos;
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

/**
 * Launches a 3D Rocket-Mounted Orbital Satellite straight up toward the Moon!
 */
public class OrbitalSatelliteItem extends Item {
	public OrbitalSatelliteItem(Properties props) {
		super(props);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
			if (!com.smarthorde.system.GameModeManager.isFullMode(sl)) {
				sp.sendOverlayMessage(Component.literal("§c[Орбитальный Спутник] Доступен только в режиме «С дополнениями»!"));
				return InteractionResult.FAIL;
			}
			Vec3 fwd = player.getLookAngle();
			Vec3 flat = new Vec3(fwd.x, 0.0, fwd.z);
			flat = flat.lengthSqr() > 0.001 ? flat.normalize() : new Vec3(1.0, 0.0, 0.0);
			Vec3 spawnPos = player.position().add(flat.scale(3.8));
			BlockPos bp = BlockPos.containing(spawnPos.x, player.getY(), spawnPos.z);

			if (!sl.canSeeSky(bp.above())) {
				player.sendSystemMessage(Component.literal("§c[Орбитальный Спутник] §eВыйди под открытое небо, чтобы запустить спутник на Луну!"));
				sl.playSound(null, player.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1.0f, 0.8f);
				return InteractionResult.FAIL;
			}

			OrbitalSatelliteEntity sat = ModEntities.ORBITAL_SATELLITE.create(sl, EntitySpawnReason.EVENT);
			if (sat != null) {
				sat.setPos(spawnPos.x, player.getY(), spawnPos.z);
				sat.setOwner(sp);
				sl.addFreshEntity(sat);
				sl.playSound(null, bp, SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 1.5f, 0.7f);
				player.sendSystemMessage(Component.literal("§b§l[ОРБИТА] §fСпутник установлен на стартовой площадке! Отойдите — запуск на Луну!"));
				if (!player.isCreative()) {
					player.getItemInHand(hand).shrink(1);
				}
			}
		}
		return InteractionResult.SUCCESS;
	}
}

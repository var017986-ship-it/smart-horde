package com.smarthorde.item;

import com.smarthorde.entity.AutoTurretEntity;
import com.smarthorde.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

/**
 * Places a 360-degree rotating Auto-Turret defending your base from hostile monsters!
 */
public class AutoTurretItem extends Item {
	public AutoTurretItem(Properties props) {
		super(props);
	}

	@Override
	public InteractionResult useOn(UseOnContext ctx) {
		if (!(ctx.getLevel() instanceof ServerLevel sl)) {
			return InteractionResult.SUCCESS;
		}
		Player player = ctx.getPlayer();
		if (com.smarthorde.system.GameModeManager.isArcade(sl)
				&& !(player instanceof ServerPlayer sp && com.smarthorde.arcade.ArcadeExpansionManager.isSiegeActiveFor(sp.getUUID()))) {
			if (player instanceof ServerPlayer sp) {
				sp.sendOverlayMessage(Component.literal("§c[Авто-Турель] §fВ аркаде турель можно ставить только в Осаде Арены!"));
			}
			return InteractionResult.FAIL;
		}
		BlockPos place = ctx.getClickedPos().relative(ctx.getClickedFace());
		Vec3 spawnPos = new Vec3(place.getX() + 0.5, place.getY(), place.getZ() + 0.5);

		AutoTurretEntity turret = ModEntities.AUTO_TURRET.create(sl, EntitySpawnReason.EVENT);
		if (turret == null) {
			return InteractionResult.FAIL;
		}
		turret.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
		if (player != null) {
			turret.setOwner(player);
			turret.setBaseYaw(player.getYRot());
		}
		if (com.smarthorde.system.GameModeManager.isArcade(sl)) {
			turret.addTag(com.smarthorde.arcade.ArcadeExpansionManager.TAG_MINIGAME_ENTITY);
			com.smarthorde.arcade.ArcadeExpansionManager.registerSiegeTurret(turret.getUUID());
		}
		sl.addFreshEntity(turret);
		sl.playSound(null, place, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 1.0f, 1.1f);

		if (player != null && !player.isCreative()) {
			ctx.getItemInHand().shrink(1);
		}
		if (player instanceof ServerPlayer sp) {
			sp.sendOverlayMessage(Component.literal("§a[Авто-Турель] §fУстановлена! Радиус 32 бл. §7(Shift+ПКМ — забрать, Железный слиток — починка)"));
		}
		return InteractionResult.SUCCESS;
	}
}

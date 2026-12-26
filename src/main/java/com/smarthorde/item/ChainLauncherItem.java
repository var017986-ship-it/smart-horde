package com.smarthorde.item;

import com.smarthorde.system.ChainZiplineManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Chain Launcher (Цепемёт):
 * - RMB at a block (up to 64 blocks) to set anchor #1.
 * - RMB at a second block to shoot & string a real IRON_CHAIN zipline between them!
 * - Shift+RMB clears the pending anchor.
 */
public class ChainLauncherItem extends Item {
	private static final double RANGE = 64.0;

	public ChainLauncherItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer sp)) {
			return InteractionResult.SUCCESS;
		}
		if (player.isCrouching()) {
			ChainZiplineManager.clearPending(sp);
			sp.sendOverlayMessage(Component.literal("§7Точка цепи сброшена"));
			return InteractionResult.SUCCESS;
		}
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getLookAngle().normalize().scale(RANGE));
		BlockHitResult hit = serverLevel.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
		if (hit.getType() != HitResult.Type.BLOCK) {
			return InteractionResult.PASS;
		}
		Vec3 anchor = hit.getLocation().add(
				hit.getDirection().getStepX() * 0.5,
				hit.getDirection().getStepY() * 0.5,
				hit.getDirection().getStepZ() * 0.5
		);
		boolean strung = ChainZiplineManager.handleAnchorClick(serverLevel, sp, anchor);
		if (strung) {
			sp.sendOverlayMessage(Component.literal("§aЦепь натянута! Используй Каретку для цепи (ПКМ)."));
			player.getCooldowns().addCooldown(stack, 18);
		} else {
			sp.sendOverlayMessage(Component.literal("§eТочка 1 закреплена — выстрели во вторую точку (до 64 бл.)."));
		}
		return InteractionResult.SUCCESS;
	}
}

package com.smarthorde.block;

import com.smarthorde.registry.ModBlocks;
import com.smarthorde.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dedicated Butcher Assembly Workbench!
 * Right-click to feed Mob Limbs from your inventory into the bench.
 * Every 50 Mob Limbs immediately forges 1 Limb Block!
 * Shift + Right-Click shows the 6-block T-shape Mech blueprint.
 */
public class LimbBenchBlock extends Block {
	public static final int LIMBS_PER_BLOCK = 50;
	private static final Map<BlockPos, Integer> STORED = new ConcurrentHashMap<>();

	public LimbBenchBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer sp)) {
			return InteractionResult.SUCCESS;
		}
		if (player.isCrouching()) {
			sp.sendSystemMessage(Component.literal("§c[Верстак Мясника] §7Собери §f6 Блоков Конечностей§7 (по §f50§7 шт. на блок) фигурой:"));
			sp.sendSystemMessage(Component.literal("§7    §a[Б]"));
			sp.sendSystemMessage(Component.literal("§a[Б][Б][Б]"));
			sp.sendSystemMessage(Component.literal("§7    §a[Б]"));
			sp.sendSystemMessage(Component.literal("§7    §a[Б]"));
			return InteractionResult.SUCCESS;
		}

		int current = STORED.getOrDefault(pos, 0);
		int added = 0;

		// Pull Mob Limbs straight from player inventory up to 50!
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			if (current >= LIMBS_PER_BLOCK) {
				break;
			}
			ItemStack stack = player.getInventory().getItem(i);
			if (!stack.is(ModItems.MOB_LIMB)) {
				continue;
			}
			int take = Math.min(stack.getCount(), LIMBS_PER_BLOCK - current);
			stack.shrink(take);
			current += take;
			added += take;
		}

		if (current >= LIMBS_PER_BLOCK) {
			current -= LIMBS_PER_BLOCK;
			STORED.put(pos, current);
			ItemStack forged = new ItemStack(ModBlocks.LIMB_BLOCK_ITEM, 1);
			if (!player.getInventory().add(forged)) {
				Block.popResource(serverLevel, pos.above(), forged);
			}
			serverLevel.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 1.4f, 0.85f);
			serverLevel.playSound(null, pos, SoundEvents.SLIME_SQUISH, SoundSource.BLOCKS, 1.5f, 0.7f);
			serverLevel.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 16, 0.35, 0.25, 0.35, 0.04);
			sp.sendOverlayMessage(Component.literal("§a✔ Собрано: 1 Блок Конечностей! (" + current + "/" + LIMBS_PER_BLOCK + ")"));
		} else {
			STORED.put(pos, current);
			if (added > 0) {
				serverLevel.playSound(null, pos, SoundEvents.SLIME_BLOCK_PLACE, SoundSource.BLOCKS, 1.1f, 0.9f);
			}
			sp.sendOverlayMessage(Component.literal("§6Конечности в верстаке: §f" + current + " / " + LIMBS_PER_BLOCK + " §7(Shift+ПКМ — схема)"));
		}
		return InteractionResult.SUCCESS;
	}
}

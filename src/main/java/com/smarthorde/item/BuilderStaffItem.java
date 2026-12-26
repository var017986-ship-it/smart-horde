package com.smarthorde.item;

import com.smarthorde.system.TemporaryBlockManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

public class BuilderStaffItem extends Item {
	private static final double TELEPORT_RANGE = 48.0;
	private static final int TELEPORT_COOLDOWN_TICKS = 70; // 3.5s
	private static final int DOME_DURATION_TICKS = 100;    // 5s
	private static final int DOME_COOLDOWN_TICKS = 180;    // 9s

	public BuilderStaffItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.getCooldowns().isOnCooldown(stack)) {
			return InteractionResult.FAIL;
		}
		if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
			return InteractionResult.SUCCESS;
		}

		if (player.isCrouching()) {
			// Shift + Right-Click: Temporary 5-second Obsidian Shield Dome!
			spawnObsidianDome(serverLevel, serverPlayer);
			player.getCooldowns().addCooldown(stack, DOME_COOLDOWN_TICKS);
		} else {
			// Right-Click: Instant Blink Teleport (up to 48 blocks, zero damage!)
			performBlinkTeleport(serverLevel, serverPlayer);
			player.getCooldowns().addCooldown(stack, TELEPORT_COOLDOWN_TICKS);
		}
		return InteractionResult.SUCCESS;
	}

	private void performBlinkTeleport(ServerLevel level, ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getLookAngle().scale(TELEPORT_RANGE));
		BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
		Vec3 target;
		if (hit.getType() == HitResult.Type.BLOCK) {
			BlockPos dest = hit.getBlockPos().relative(hit.getDirection());
			target = new Vec3(dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5);
		} else {
			target = eye.add(player.getLookAngle().scale(28.0));
		}

		// Ensure player doesn't land inside solid ceiling
		BlockPos feet = BlockPos.containing(target);
		if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()) {
			target = target.add(0, 1.0, 0);
		}

		level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 20, 0.3, 0.6, 0.3, 0.05);
		level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0f, 1.0f);

		player.fallDistance = 0.0f;
		player.teleportTo(level, target.x, target.y, target.z, Set.of(), player.getYRot(), player.getXRot(), false);

		level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0f, 1.2f);
		level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 24, 0.4, 0.7, 0.4, 0.08);
	}

	private void spawnObsidianDome(ServerLevel level, ServerPlayer player) {
		BlockPos center = player.blockPosition();
		int r = 3;
		for (int dx = -r; dx <= r; dx++) {
			for (int dy = -1; dy <= r; dy++) {
				for (int dz = -r; dz <= r; dz++) {
					double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
					if (dist >= 2.4 && dist <= 3.35) {
						BlockPos pos = center.offset(dx, dy, dz);
						TemporaryBlockManager.placeTemporary(
								level,
								pos,
								Blocks.CRYING_OBSIDIAN.defaultBlockState(),
								DOME_DURATION_TICKS
						);
					}
				}
			}
		}
		level.playSound(null, center, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 1.4f, 0.65f);
		level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 32, 1.6, 1.2, 1.6, 0.06);
	}

	public static void openPortableEnderChest(ServerPlayer player) {
		player.openMenu(new SimpleMenuProvider(
				(id, inv, p) -> ChestMenu.threeRows(id, inv, player.getEnderChestInventory()),
				Component.translatable("container.enderchest")
		));
		player.level().playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6f, 1.35f);
	}

	public static void openPortableWorkbench(ServerPlayer player) {
		player.openMenu(new SimpleMenuProvider(
				(id, inv, p) -> new CraftingMenu(id, inv, ContainerLevelAccess.create(player.level(), player.blockPosition())) {
					@Override
					public boolean stillValid(Player user) {
						return true; // Works anywhere without a physical crafting table!
					}
				},
				Component.translatable("container.crafting")
		));
	}
}

package com.smarthorde.system;

import com.smarthorde.config.ModConfig;
import com.smarthorde.entity.meme.BackroomsStalkerEntity;
import com.smarthorde.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Silent psychological horror director:
 * 1. Rarely spawns the Backrooms Stalker deep underground (Y < 0) watching from afar.
 * 2. Periodically alters a small 3x3 patch of a wooden house wall into eerie stone
 *    and leaves an Oak Wall Sign reading "hello" (when player isn't looking!).
 */
public final class BackroomsStalkerManager {
	private static final String[] SIGN_MESSAGES = {
			"hello",
			"HELLO",
			"i see you",
			"look behind"
	};

	private BackroomsStalkerManager() {
	}

	public static void tick(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD) {
			return;
		}
		long time = level.getGameTime();
		if (time % 200 != 0) {
			return; // check once every 10 seconds
		}
		RandomSource rng = level.getRandom();

		for (ServerPlayer player : level.players()) {
			if (player.isCreative() || player.isSpectator()) {
				continue;
			}
			// 1. Rare deep-cave Backrooms Stalker spawn (Y < 0)
			if (ModConfig.INSTANCE.enableBackroomsStalker
					&& player.getY() < 0
					&& rng.nextDouble() < 0.08
					&& level.getEntitiesOfClass(BackroomsStalkerEntity.class, player.getBoundingBox().inflate(48.0)).isEmpty()) {
				trySpawnStalkerBehind(level, player, 18.0 + rng.nextDouble() * 8.0);
			}

			// 2. Subtle house-wall haunting: wood planks patch -> creepy stone + "hello" sign!
			if (ModConfig.INSTANCE.enableHouseHaunting && rng.nextDouble() < 0.035) {
				hauntWoodenWallNear(level, player, 22, false);
			}
		}
	}

	public static boolean trySpawnStalkerBehind(ServerLevel level, ServerPlayer player, double dist) {
		Vec3 back = player.getLookAngle().normalize().scale(-dist);
		int x = (int) Math.round(player.getX() + back.x);
		int z = (int) Math.round(player.getZ() + back.z);
		int y = player.blockPosition().getY();
		for (int dy = -3; dy <= 3; dy++) {
			BlockPos pos = new BlockPos(x, y + dy, z);
			if (!level.getBlockState(pos.below()).isAir()
					&& level.getBlockState(pos).isAir()
					&& level.getBlockState(pos.above()).isAir()
					&& level.getBlockState(pos.above(2)).isAir()) {
				BackroomsStalkerEntity stalker = ModEntities.BACKROOMS_STALKER.create(level, EntitySpawnReason.NATURAL);
				if (stalker != null) {
					stalker.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
					level.addFreshEntity(stalker);
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Finds a wooden wall (BlockTags.PLANKS) near the player, swaps a 3x3 patch to eerie
	 * stone/cracked stone/mossy cobble, and mounts a Wall Sign saying "hello"!
	 * Never touches chests, obsidian, beds, doors, or anything non-planks.
	 */
	public static boolean hauntWoodenWallNear(ServerLevel level, ServerPlayer player, int radius, boolean allowLooking) {
		BlockPos base = player.blockPosition();
		RandomSource rng = level.getRandom();
		Vec3 look = player.getLookAngle().normalize();

		for (int tries = 0; tries < 90; tries++) {
			int ox = rng.nextInt(radius * 2 + 1) - radius;
			int oy = rng.nextInt(7) - 1;
			int oz = rng.nextInt(radius * 2 + 1) - radius;
			if (Math.hypot(ox, oz) < 3.0) {
				continue;
			}
			BlockPos center = base.offset(ox, oy, oz);
			if (!level.getBlockState(center).is(BlockTags.PLANKS)) {
				continue;
			}
			if (!allowLooking) {
				Vec3 toWall = Vec3.atCenterOf(center).subtract(player.getEyePosition()).normalize();
				if (look.dot(toWall) > 0.35) {
					continue; // only alter walls when player isn't staring at them!
				}
			}

			// Determine wall plane orientation: check which horizontal face exposes AIR
			Direction airFace = null;
			for (Direction d : Direction.Plane.HORIZONTAL) {
				if (level.getBlockState(center.relative(d)).isAir()
						&& !level.getBlockState(center.relative(d.getClockWise())).isAir()
						&& !level.getBlockState(center.relative(d.getCounterClockWise())).isAir()) {
					airFace = d;
					break;
				}
			}
			if (airFace == null) {
				continue;
			}
			Direction tangent = airFace.getClockWise();
			BlockPos signPos = center.relative(airFace);
			if (!level.getBlockState(signPos).isAir()) {
				continue;
			}

			// Swap ONLY wooden plank blocks in the 3x3 wall patch into weathered stone!
			int changed = 0;
			for (int u = -1; u <= 1; u++) {
				for (int v = -1; v <= 1; v++) {
					BlockPos wp = center.relative(tangent, u).above(v);
					if (level.getBlockState(wp).is(BlockTags.PLANKS)) {
						Block stone = switch (rng.nextInt(4)) {
							case 0 -> Blocks.STONE_BRICKS;
							case 1 -> Blocks.CRACKED_STONE_BRICKS;
							case 2 -> Blocks.MOSSY_COBBLESTONE;
							default -> Blocks.COBBLESTONE;
						};
						level.setBlock(wp, stone.defaultBlockState(), 3);
						changed++;
					}
				}
			}
			if (changed < 3) {
				continue;
			}

			// Mount the creepy Wall Sign on the center stone block facing out into air!
			BlockState signState = Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, airFace);
			level.setBlock(signPos, signState, 3);
			if (level.getBlockEntity(signPos) instanceof SignBlockEntity sign) {
				String msg = allowLooking ? "hello" : SIGN_MESSAGES[rng.nextInt(SIGN_MESSAGES.length)];
				List<Component> lines = List.of(
						Component.empty(),
						Component.literal(msg),
						Component.empty(),
						Component.empty()
				);
				sign.setText(new SignText(lines, lines, DyeColor.BLACK, false), SignTextSlot.FRONT);
				sign.setChanged();
			}
			level.sendParticles(ParticleTypes.SMOKE, signPos.getX() + 0.5, signPos.getY() + 0.5, signPos.getZ() + 0.5, 10, 0.5, 0.5, 0.5, 0.02);
			level.playSound(null, signPos, SoundEvents.WOOD_PLACE, SoundSource.AMBIENT, 0.35f, 0.6f);
			return true;
		}
		return false;
	}
}

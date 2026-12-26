package com.smarthorde.system;

import com.smarthorde.entity.LimbMechEntity;
import com.smarthorde.registry.ModBlocks;
import com.smarthorde.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;

/**
 * Checks the EXACT 6-block Limb Mech assembly pattern from the user's photo:
 *     [B]          (top row y+3)
 * [B] [B] [B]      (arm/chest row y+2)
 *     [B]          (belly y+1)
 *     [B]          (base y+0)
 * Consumes all 6 blocks and spawns the towering drivable Limb Mech!
 */
public final class LimbBlockRitual {
	private LimbBlockRitual() {
	}

	public static boolean tryAssembleAt(ServerLevel level, BlockPos placed) {
		// Check both orientations (X-plane and Z-plane) and every possible position within the 6-block pattern
		Direction[] axes = {Direction.EAST, Direction.SOUTH};
		int[][] shapeOffsets = {
				{0, 0}, {0, 1}, {0, 2}, {0, 3}, {-1, 2}, {1, 2}
		};

		for (Direction axis : axes) {
			for (int[] anchor : shapeOffsets) {
				BlockPos base = placed.relative(axis, -anchor[0]).below(anchor[1]);
				List<BlockPos> matched = new ArrayList<>(6);
				boolean ok = true;
				for (int[] off : shapeOffsets) {
					BlockPos p = base.relative(axis, off[0]).above(off[1]);
					if (!level.getBlockState(p).is(ModBlocks.LIMB_BLOCK)) {
						ok = false;
						break;
					}
					matched.add(p);
				}
				if (ok) {
					for (BlockPos p : matched) {
						level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
						level.sendParticles(ParticleTypes.EXPLOSION, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 1, 0.2, 0.2, 0.2, 0.0);
					}
					LimbMechEntity mech = ModEntities.LIMB_MECH.create(level, EntitySpawnReason.STRUCTURE);
					if (mech != null) {
						mech.setPos(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
						level.addFreshEntity(mech);
					}
					level.playSound(null, base, SoundEvents.IRON_GOLEM_DEATH, SoundSource.BLOCKS, 2.0f, 0.55f);
					level.playSound(null, base, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1.8f, 0.6f);
					level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, base.getX() + 0.5, base.getY() + 2.0, base.getZ() + 0.5, 35, 1.2, 1.8, 1.2, 0.25);
					return true;
				}
			}
		}
		return false;
	}
}

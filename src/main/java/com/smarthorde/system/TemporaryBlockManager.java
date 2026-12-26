package com.smarthorde.system;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class TemporaryBlockManager {
	private record PlacedBlock(BlockState original, long expireTick) {
	}

	private static final Map<ResourceKey<Level>, Map<BlockPos, PlacedBlock>> ACTIVE = new ConcurrentHashMap<>();

	private TemporaryBlockManager() {
	}

	public static boolean placeTemporary(ServerLevel level, BlockPos pos, BlockState tempState, int durationTicks) {
		BlockState current = level.getBlockState(pos);
		if (!current.isAir() && !current.canBeReplaced()) {
			return false;
		}
		Map<BlockPos, PlacedBlock> map = ACTIVE.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>());
		BlockPos immutable = pos.immutable();
		// Preserve the very first original state if overlapping temporary domes
		BlockState original = map.containsKey(immutable) ? map.get(immutable).original() : current;
		map.put(immutable, new PlacedBlock(original, level.getGameTime() + durationTicks));
		level.setBlockAndUpdate(immutable, tempState);
		return true;
	}

	public static void tick(ServerLevel level) {
		Map<BlockPos, PlacedBlock> map = ACTIVE.get(level.dimension());
		if (map == null || map.isEmpty()) {
			return;
		}
		long now = level.getGameTime();
		Iterator<Map.Entry<BlockPos, PlacedBlock>> it = map.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<BlockPos, PlacedBlock> entry = it.next();
			if (now >= entry.getValue().expireTick()) {
				level.setBlockAndUpdate(entry.getKey(), entry.getValue().original());
				it.remove();
			}
		}
	}
}

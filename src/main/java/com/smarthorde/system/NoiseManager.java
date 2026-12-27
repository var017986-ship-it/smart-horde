package com.smarthorde.system;

import com.smarthorde.config.ModConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class NoiseManager {
	public record NoiseEvent(BlockPos pos, double radius, long gameTime) {
	}

	private static final Map<ResourceKey<Level>, List<NoiseEvent>> NOISE_BY_LEVEL = new ConcurrentHashMap<>();

	private NoiseManager() {
	}

	public static void emit(ServerLevel level, BlockPos pos, double radius) {
		if (radius <= 0.5 || !GameModeManager.isFullMode(level)) {
			return;
		}
		long now = level.getGameTime();
		List<NoiseEvent> list = NOISE_BY_LEVEL.computeIfAbsent(level.dimension(), k -> new ArrayList<>());
		// Merge if very close to a recent event to avoid unbounded list growth
		for (int i = list.size() - 1; i >= 0; i--) {
			NoiseEvent existing = list.get(i);
			if (now - existing.gameTime() > ModConfig.INSTANCE.noiseMemoryTicks) {
				list.remove(i);
				continue;
			}
			if (existing.pos().distSqr(pos) <= 9.0) {
				list.set(i, new NoiseEvent(pos.immutable(), Math.max(existing.radius(), radius), now));
				return;
			}
		}
		list.add(new NoiseEvent(pos.immutable(), radius, now));
		if (list.size() > 64) {
			list.remove(0);
		}
	}

	public static NoiseEvent findNearestAudible(ServerLevel level, Vec3 listenerPos) {
		List<NoiseEvent> list = NOISE_BY_LEVEL.get(level.dimension());
		if (list == null || list.isEmpty()) {
			return null;
		}
		long now = level.getGameTime();
		int maxAge = ModConfig.INSTANCE.noiseMemoryTicks;
		NoiseEvent best = null;
		double bestDistSq = Double.MAX_VALUE;
		Iterator<NoiseEvent> it = list.iterator();
		while (it.hasNext()) {
			NoiseEvent event = it.next();
			if (now - event.gameTime() > maxAge) {
				it.remove();
				continue;
			}
			double distSq = listenerPos.distanceToSqr(
					event.pos().getX() + 0.5,
					event.pos().getY() + 0.5,
					event.pos().getZ() + 0.5
			);
			double rSq = event.radius() * event.radius();
			if (distSq <= rSq && distSq < bestDistSq) {
				bestDistSq = distSq;
				best = event;
			}
		}
		return best;
	}

	public static void tickCleanup(ServerLevel level) {
		if (level.getGameTime() % 40 != 0) {
			return;
		}
		List<NoiseEvent> list = NOISE_BY_LEVEL.get(level.dimension());
		if (list == null) {
			return;
		}
		long now = level.getGameTime();
		int maxAge = ModConfig.INSTANCE.noiseMemoryTicks;
		list.removeIf(e -> now - e.gameTime() > maxAge);
	}
}

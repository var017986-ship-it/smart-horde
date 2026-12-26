package com.smarthorde.system;

import com.smarthorde.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Real server-side dynamic headlamp for the Miner's Helmet (no OptiFine/shaders required!):
 * places an invisible waterloggable LightBlock (level 15) at the wearer's head/position
 * and cleans it up cleanly whenever they move, remove the helmet, log out, or stop the server.
 */
public final class MinerHelmetManager {
	private record LightEntry(ResourceKey<Level> dim, BlockPos pos, boolean wasWater) {}

	private static final Map<UUID, LightEntry> ACTIVE_LIGHTS = new HashMap<>();

	private MinerHelmetManager() {
	}

	public static void tick(ServerLevel level) {
		if (level.getGameTime() % 3 != 0) {
			return;
		}
		ResourceKey<Level> dim = level.dimension();

		// Update each online player in this dimension
		for (ServerPlayer player : level.players()) {
			UUID id = player.getUUID();
			boolean wearing = player.isAlive()
					&& !player.isSpectator()
					&& (player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.MINER_HELMET)
					|| player.getMainHandItem().is(ModItems.FLASHLIGHT)
					|| player.getOffhandItem().is(ModItems.FLASHLIGHT));

			LightEntry prev = ACTIVE_LIGHTS.get(id);
			if (!wearing) {
				if (prev != null && prev.dim.equals(dim)) {
					removeLight(level, prev);
					ACTIVE_LIGHTS.remove(id);
				}
				continue;
			}

			BlockPos desired = pickLightPos(level, player);
			if (desired == null) {
				if (prev != null && prev.dim.equals(dim)) {
					removeLight(level, prev);
					ACTIVE_LIGHTS.remove(id);
				}
				continue;
			}

			if (prev != null && prev.dim.equals(dim) && prev.pos.equals(desired)) {
				continue;
			}

			if (prev != null && prev.dim.equals(dim)) {
				removeLight(level, prev);
			}
			BlockState existing = level.getBlockState(desired);
			boolean water = existing.is(Blocks.WATER)
					|| (existing.is(Blocks.LIGHT) && Boolean.TRUE.equals(existing.getValue(LightBlock.WATERLOGGED)));
			BlockState light = Blocks.LIGHT.defaultBlockState()
					.setValue(LightBlock.LEVEL, 15)
					.setValue(LightBlock.WATERLOGGED, water);
			level.setBlock(desired, light, 3);
			ACTIVE_LIGHTS.put(id, new LightEntry(dim, desired.immutable(), water));
		}

		// Clean up lights left behind by disconnected or dimension-switched players
		Iterator<Map.Entry<UUID, LightEntry>> it = ACTIVE_LIGHTS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, LightEntry> e = it.next();
			LightEntry entry = e.getValue();
			if (!entry.dim.equals(dim)) {
				continue;
			}
			ServerPlayer p = level.getServer().getPlayerList().getPlayer(e.getKey());
			if (p == null || p.level() != level) {
				removeLight(level, entry);
				it.remove();
			}
		}
	}

	public static void clear() {
		ACTIVE_LIGHTS.clear();
	}

	private static BlockPos pickLightPos(ServerLevel level, ServerPlayer player) {
		BlockPos head = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
		if (canPlaceLight(level, head)) {
			return head;
		}
		BlockPos body = player.blockPosition();
		if (canPlaceLight(level, body)) {
			return body;
		}
		BlockPos front = BlockPos.containing(player.getEyePosition().add(player.getLookAngle().scale(1.0)));
		if (canPlaceLight(level, front)) {
			return front;
		}
		return null;
	}

	private static boolean canPlaceLight(ServerLevel level, BlockPos pos) {
		BlockState st = level.getBlockState(pos);
		return st.isAir() || st.is(Blocks.WATER) || st.is(Blocks.LIGHT);
	}

	private static void removeLight(ServerLevel level, LightEntry entry) {
		if (level.getBlockState(entry.pos).is(Blocks.LIGHT)) {
			level.setBlock(entry.pos, (entry.wasWater ? Blocks.WATER : Blocks.AIR).defaultBlockState(), 3);
		}
	}
}

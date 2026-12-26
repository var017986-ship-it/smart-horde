package com.smarthorde.system;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.smarthorde.SmartHordeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistent Chain Launcher ziplines & rideable trolley physics:
 * - Two-point anchor shooting via Chain Launcher places real IRON_CHAIN blocks in air between points.
 * - Players holding a Chain Trolley right-click near any zipline to latch on and ride smoothly across canyons & lava!
 * - W / looking forward rides forward; looking backward reverses; Shift detaches safely with no fall damage.
 */
public final class ChainZiplineManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String STATE_FILE = "smarthorde_ziplines.json";
	private static final double MAX_CHAIN_LENGTH = 64.0;

	public record Zipline(String dim, double ax, double ay, double az, double bx, double by, double bz) {
		Vec3 a() { return new Vec3(ax, ay, az); }
		Vec3 b() { return new Vec3(bx, by, bz); }
		double length() { return a().distanceTo(b()); }
	}

	private static final class ActiveRide {
		final ResourceKey<Level> dim;
		final Zipline line;
		double t;        // 0.0 (at A) .. 1.0 (at B)
		double dirSign;  // +1 toward B, -1 toward A

		ActiveRide(ResourceKey<Level> dim, Zipline line, double t, double dirSign) {
			this.dim = dim;
			this.line = line;
			this.t = t;
			this.dirSign = dirSign;
		}
	}

	private static final Map<String, List<Zipline>> WORLD_LINES = new HashMap<>();
	private static final Map<UUID, Vec3> PENDING_ANCHOR = new HashMap<>();
	private static final Map<UUID, ResourceKey<Level>> PENDING_DIM = new HashMap<>();
	private static final Map<UUID, ActiveRide> ACTIVE_RIDES = new HashMap<>();

	private ChainZiplineManager() {
	}

	private static List<Zipline> getLines(ServerLevel level) {
		String key = level.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().toString();
		return WORLD_LINES.computeIfAbsent(key, k -> loadLines(level));
	}

	private static Path getStatePath(ServerLevel level) {
		return level.getServer().getWorldPath(LevelResource.DATA).resolve(STATE_FILE);
	}

	private static List<Zipline> loadLines(ServerLevel level) {
		Path path = getStatePath(level);
		if (Files.exists(path)) {
			try {
				String json = Files.readString(path);
				Type type = new TypeToken<List<Zipline>>() {}.getType();
				List<Zipline> loaded = GSON.fromJson(json, type);
				if (loaded != null) {
					return loaded;
				}
			} catch (Exception e) {
				SmartHordeMod.LOGGER.warn("Failed to read ziplines, resetting.", e);
			}
		}
		return new ArrayList<>();
	}

	private static void saveLines(ServerLevel level, List<Zipline> lines) {
		try {
			Path path = getStatePath(level);
			Files.createDirectories(path.getParent());
			Files.writeString(path, GSON.toJson(lines));
		} catch (IOException e) {
			SmartHordeMod.LOGGER.warn("Failed to save ziplines.", e);
		}
	}

	public static void clear() {
		PENDING_ANCHOR.clear();
		PENDING_DIM.clear();
		ACTIVE_RIDES.clear();
		WORLD_LINES.clear();
	}

	public static void clearPending(ServerPlayer player) {
		PENDING_ANCHOR.remove(player.getUUID());
		PENDING_DIM.remove(player.getUUID());
	}

	/**
	 * Called when a player uses the Chain Launcher on a block anchor.
	 * Returns true if a full zipline was strung between two points, false if setting the first anchor.
	 */
	public static boolean handleAnchorClick(ServerLevel level, ServerPlayer player, Vec3 hitPos) {
		UUID id = player.getUUID();
		ResourceKey<Level> dim = level.dimension();
		Vec3 prev = PENDING_ANCHOR.get(id);
		ResourceKey<Level> prevDim = PENDING_DIM.get(id);

		if (prev == null || !dim.equals(prevDim)) {
			PENDING_ANCHOR.put(id, hitPos);
			PENDING_DIM.put(id, dim);
			level.playSound(null, BlockPos.containing(hitPos), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.4f, 1.1f);
			level.sendParticles(ParticleTypes.CRIT, hitPos.x, hitPos.y, hitPos.z, 12, 0.25, 0.25, 0.25, 0.05);
			return false;
		}

		double dist = prev.distanceTo(hitPos);
		if (dist < 2.0) {
			level.playSound(null, BlockPos.containing(hitPos), SoundEvents.CHAIN_STEP, SoundSource.PLAYERS, 1.0f, 0.7f);
			return false;
		}
		if (dist > MAX_CHAIN_LENGTH) {
			PENDING_ANCHOR.put(id, hitPos);
			PENDING_DIM.put(id, dim);
			level.playSound(null, BlockPos.containing(hitPos), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1.0f, 0.9f);
			return false;
		}

		PENDING_ANCHOR.remove(id);
		PENDING_DIM.remove(id);

		Zipline line = new Zipline(dim.identifier().toString(), prev.x, prev.y, prev.z, hitPos.x, hitPos.y, hitPos.z);
		List<Zipline> lines = getLines(level);
		lines.add(line);
		saveLines(level, lines);

		// String real IRON_CHAIN blocks through air along the cable!
		Vec3 diff = hitPos.subtract(prev);
		double ax = Math.abs(diff.x), ay = Math.abs(diff.y), az = Math.abs(diff.z);
		Direction.Axis axis = (ay >= ax && ay >= az) ? Direction.Axis.Y : (ax >= az ? Direction.Axis.X : Direction.Axis.Z);
		int steps = Math.max(2, (int) Math.ceil(dist));
		BlockPos last = null;
		for (int i = 0; i <= steps; i++) {
			double t = i / (double) steps;
			Vec3 pt = prev.add(diff.scale(t));
			BlockPos bp = BlockPos.containing(pt);
			if (bp.equals(last)) continue;
			last = bp;
			if (level.getBlockState(bp).isAir()) {
				level.setBlock(bp, Blocks.IRON_CHAIN.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis), 3);
				level.sendParticles(ParticleTypes.CRIT, bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, 2, 0.12, 0.12, 0.12, 0.02);
			}
		}

		level.playSound(null, BlockPos.containing(prev), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1.6f, 0.7f);
		level.playSound(null, BlockPos.containing(hitPos), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 2.0f, 0.9f);
		return true;
	}

	/**
	 * Attempts to mount the player onto the nearest chain zipline when right-clicking with a Chain Trolley!
	 */
	public static boolean tryMountNearest(ServerLevel level, ServerPlayer player) {
		UUID id = player.getUUID();
		if (ACTIVE_RIDES.containsKey(id)) {
			ACTIVE_RIDES.remove(id);
			GrappleManager.grantNoFall(id, 80);
			level.playSound(null, player.blockPosition(), SoundEvents.CHAIN_STEP, SoundSource.PLAYERS, 1.2f, 0.8f);
			return true;
		}

		String dimId = level.dimension().identifier().toString();
		Vec3 pEye = player.getEyePosition();
		Zipline best = null;
		double bestDist = 4.0;
		double bestT = 0.0;

		for (Zipline line : getLines(level)) {
			if (!line.dim().equals(dimId)) continue;
			Vec3 a = line.a();
			Vec3 ab = line.b().subtract(a);
			double lenSq = ab.lengthSqr();
			if (lenSq < 1.0) continue;
			double t = Mth.clamp(pEye.subtract(a).dot(ab) / lenSq, 0.0, 1.0);
			Vec3 closest = a.add(ab.scale(t));
			double d = closest.distanceTo(pEye);
			if (d < bestDist) {
				bestDist = d;
				best = line;
				bestT = t;
			}
		}

		if (best == null) {
			return false;
		}

		Vec3 dir = best.b().subtract(best.a()).normalize();
		double dot = player.getLookAngle().dot(dir);
		double sign = dot >= 0.0 ? 1.0 : -1.0;
		ACTIVE_RIDES.put(id, new ActiveRide(level.dimension(), best, bestT, sign));
		GrappleManager.grantNoFall(id, 100);
		level.playSound(null, player.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.5f, 1.25f);
		return true;
	}

	public static void tick(ServerLevel level) {
		ResourceKey<Level> dim = level.dimension();

		// Subtle metallic glints along ziplines near players
		if (level.getGameTime() % 14 == 0) {
			String dimId = dim.identifier().toString();
			for (Zipline line : getLines(level)) {
				if (!line.dim().equals(dimId)) continue;
				Vec3 mid = line.a().add(line.b()).scale(0.5);
				boolean nearPlayer = false;
				for (ServerPlayer sp : level.players()) {
					if (sp.position().distanceToSqr(mid) < 4096.0) {
						nearPlayer = true;
						break;
					}
				}
				if (!nearPlayer) continue;
				Vec3 a = line.a();
				Vec3 diff = line.b().subtract(a);
				int pts = Math.min(18, Math.max(3, (int) (line.length() / 4.0)));
				for (int i = 0; i <= pts; i++) {
					Vec3 p = a.add(diff.scale(i / (double) pts));
					level.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0.0);
				}
			}
		}

		if (ACTIVE_RIDES.isEmpty()) {
			return;
		}

		Iterator<Map.Entry<UUID, ActiveRide>> it = ACTIVE_RIDES.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, ActiveRide> e = it.next();
			ActiveRide ride = e.getValue();
			if (!ride.dim.equals(dim)) {
				continue;
			}
			ServerPlayer sp = level.getServer().getPlayerList().getPlayer(e.getKey());
			if (sp == null || !sp.isAlive() || sp.isCrouching() || sp.isSpectator()) {
				if (sp != null) {
					GrappleManager.grantNoFall(sp.getUUID(), 80);
				}
				it.remove();
				continue;
			}

			Vec3 a = ride.line.a();
			Vec3 b = ride.line.b();
			double len = Math.max(1.0, a.distanceTo(b));
			double speed = 0.72; // crisp fast ride across canyons & lava!
			ride.t += (speed / len) * ride.dirSign;

			if (ride.t >= 1.0 || ride.t <= 0.0) {
				double endT = Mth.clamp(ride.t, 0.0, 1.0);
				Vec3 endPos = a.add(b.subtract(a).scale(endT));
				Vec3 hop = b.subtract(a).normalize().scale(0.32 * ride.dirSign).add(0.0, 0.35, 0.0);
				sp.setDeltaMovement(hop);
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), hop));
				sp.fallDistance = 0.0f;
				GrappleManager.grantNoFall(sp.getUUID(), 80);
				level.playSound(null, BlockPos.containing(endPos), SoundEvents.CHAIN_STEP, SoundSource.PLAYERS, 1.3f, 1.2f);
				it.remove();
				continue;
			}

			Vec3 cablePt = a.add(b.subtract(a).scale(ride.t));
			Vec3 hangPos = cablePt.add(0.0, -1.55, 0.0);
			Vec3 vel = hangPos.subtract(sp.position()).scale(0.85);
			sp.setDeltaMovement(vel);
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), vel));
			sp.fallDistance = 0.0f;
			GrappleManager.grantNoFall(sp.getUUID(), 40);

			if (level.getGameTime() % 4 == 0) {
				level.playSound(null, sp.blockPosition(), SoundEvents.CHAIN_STEP, SoundSource.PLAYERS, 0.65f, 1.35f);
				level.sendParticles(ParticleTypes.CRIT, cablePt.x, cablePt.y, cablePt.z, 2, 0.08, 0.08, 0.08, 0.04);
			}
		}
	}
}

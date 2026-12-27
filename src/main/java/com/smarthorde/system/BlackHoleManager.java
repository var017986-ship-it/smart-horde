package com.smarthorde.system;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.BlackHoleEntity;
import com.smarthorde.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Server-level persistent manager for ALL active Black Holes:
 * - Ticks EVERY tick directly from END_LEVEL_TICK regardless of player distance or visibility!
 * - Keeps surrounding chunks forced (3x3 -> 9x9) AND persists state in smarthorde_blackholes.json
 *   so growth & the 10-minute countdown NEVER pause when you walk away or restart the server!
 * - Respawns/syncs the visual BlackHoleEntity whenever its chunk is loaded or a player approaches.
 */
public final class BlackHoleManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String STATE_FILE = "smarthorde_blackholes.json";
	private static final Type LIST_TYPE = new TypeToken<List<HoleRecord>>() {}.getType();

	private static final class HoleRecord {
		String id;
		String dimension;
		double x, y, z;
		int age;
		double totalMass;
		long blocksEaten;
		String ownerId;

		transient final Set<Long> forcedChunks = new HashSet<>();
	}

	private static final Map<String, List<HoleRecord>> WORLD_HOLES = new HashMap<>();
	private static final Map<String, Long> LAST_SAVE_TICK = new HashMap<>();

	private BlackHoleManager() {
	}

	public static void clear() {
		WORLD_HOLES.clear();
		LAST_SAVE_TICK.clear();
	}

	private static String worldKey(ServerLevel level) {
		return level.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().toString();
	}

	private static Path statePath(ServerLevel level) {
		return level.getServer().getWorldPath(LevelResource.DATA).resolve(STATE_FILE);
	}

	private static List<HoleRecord> getList(ServerLevel level) {
		String key = worldKey(level);
		return WORLD_HOLES.computeIfAbsent(key, k -> load(level));
	}

	private static List<HoleRecord> load(ServerLevel level) {
		Path path = statePath(level);
		if (Files.exists(path)) {
			try {
				List<HoleRecord> loaded = GSON.fromJson(Files.readString(path), LIST_TYPE);
				if (loaded != null) {
					return new ArrayList<>(loaded);
				}
			} catch (Exception e) {
				SmartHordeMod.LOGGER.warn("Failed to load black holes state.", e);
			}
		}
		return new ArrayList<>();
	}

	private static void save(ServerLevel level, List<HoleRecord> list) {
		try {
			Files.createDirectories(statePath(level).getParent());
			Files.writeString(statePath(level), GSON.toJson(list));
		} catch (IOException e) {
			SmartHordeMod.LOGGER.warn("Failed to save black holes state.", e);
		}
	}

	public static boolean isTracked(ServerLevel level, UUID id) {
		String s = id.toString();
		for (HoleRecord hr : getList(level)) {
			if (s.equals(hr.id)) return true;
		}
		return false;
	}

	public static void register(ServerLevel level, BlackHoleEntity entity, UUID owner) {
		List<HoleRecord> list = getList(level);
		String idStr = entity.getUUID().toString();
		for (HoleRecord hr : list) {
			if (idStr.equals(hr.id)) return;
		}
		HoleRecord hr = new HoleRecord();
		hr.id = idStr;
		hr.dimension = level.dimension().identifier().toString();
		hr.x = entity.getX();
		hr.y = entity.getY();
		hr.z = entity.getZ();
		hr.age = entity.getHoleAge();
		hr.totalMass = entity.getTotalMass();
		hr.blocksEaten = entity.getBlocksEaten();
		hr.ownerId = owner != null ? owner.toString() : null;
		list.add(hr);
		ensureForcedChunks(level, hr, computeRadius(hr.totalMass));
		save(level, list);
	}

	public static float computeRadius(double totalMass) {
		return (float) Math.max(3.5, Math.cbrt(totalMass) * 0.92);
	}

	private static void ensureForcedChunks(ServerLevel level, HoleRecord hr, float coreR) {
		int chunkRad = Mth.clamp((int) Math.ceil((coreR * 1.45 + 16.0) / 16.0), 1, 4);
		int ccx = ((int) Math.floor(hr.x)) >> 4;
		int ccz = ((int) Math.floor(hr.z)) >> 4;
		for (int dx = -chunkRad; dx <= chunkRad; dx++) {
			for (int dz = -chunkRad; dz <= chunkRad; dz++) {
				int cx = ccx + dx;
				int cz = ccz + dz;
				long packed = ChunkPos.pack(cx, cz);
				if (hr.forcedChunks.add(packed)) {
					level.setChunkForced(cx, cz, true);
				}
			}
		}
	}

	private static void releaseForcedChunks(ServerLevel level, HoleRecord hr) {
		for (long packed : hr.forcedChunks) {
			level.setChunkForced(ChunkPos.getX(packed), ChunkPos.getZ(packed), false);
		}
		hr.forcedChunks.clear();
	}

	public static void tick(ServerLevel level) {
		List<HoleRecord> list = getList(level);
		if (list.isEmpty()) return;

		String dimStr = level.dimension().identifier().toString();
		boolean dirty = false;
		Iterator<HoleRecord> it = list.iterator();

		while (it.hasNext()) {
			HoleRecord hr = it.next();
			if (!dimStr.equals(hr.dimension)) continue;

			hr.age++;
			hr.totalMass += 0.9; // Unstoppable continuous ambient growth!
			float coreR = computeRadius(hr.totalMass);

			if (hr.forcedChunks.isEmpty() || hr.age % 40 == 0) {
				ensureForcedChunks(level, hr, coreR);
			}

			// Actively load/touch center chunk & devour outer shell blocks even with ZERO players nearby!
			int ccx = ((int) Math.floor(hr.x)) >> 4;
			int ccz = ((int) Math.floor(hr.z)) >> 4;
			level.getChunk(ccx, ccz);
			devourBlocks(level, hr, coreR);
			coreR = computeRadius(hr.totalMass);

			// Keep the visual BlackHoleEntity synchronized (and respawn it if missing when players come back or chunk reloads!)
			UUID uuid = null;
			try { uuid = UUID.fromString(hr.id); } catch (Exception ignored) {}
			BlackHoleEntity ent = (uuid != null && level.getEntity(uuid) instanceof BlackHoleEntity b) ? b : null;
			if (ent != null && ent.isAlive()) {
				ent.syncFromManager(hr.age, hr.totalMass, hr.blocksEaten, coreR);
			} else if (hr.age % 20 == 0 && hr.age < BlackHoleEntity.TOTAL_TICKS) {
				BlackHoleEntity spawned = ModEntities.BLACK_HOLE.create(level, EntitySpawnReason.EVENT);
				if (spawned != null) {
					if (uuid != null) spawned.setUUID(uuid);
					spawned.setPos(hr.x, hr.y, hr.z);
					if (hr.ownerId != null) {
						try {
							ServerPlayer sp = level.getServer().getPlayerList().getPlayer(UUID.fromString(hr.ownerId));
							if (sp != null) spawned.setOwner(sp);
						} catch (Exception ignored) {}
					}
					spawned.syncFromManager(hr.age, hr.totalMass, hr.blocksEaten, coreR);
					level.addFreshEntity(spawned);
				}
			}

			// Countdown overlay for nearby players (within pull/visual range)
			if (hr.age % 40 == 0) {
				double pullR = Math.max(55.0, coreR * 6.5);
				int leftSec = Math.max(0, (BlackHoleEntity.TOTAL_TICKS - hr.age) / 20);
				String timeStr = String.format("%02d:%02d", leftSec / 60, leftSec % 60);
				String msg = String.format("§5§l[ЧЁРНАЯ ДЫРА] §f%s §7| Ядро: §d%.1f бл. §7| Тяга: §c%.0f бл. §7| Съедено: §e%d бл.",
						timeStr, coreR, pullR, hr.blocksEaten);
				double showRangeSq = Math.max(120.0, pullR + 40.0);
				showRangeSq *= showRangeSq;
				for (ServerPlayer sp : level.players()) {
					if (sp.distanceToSqr(hr.x, hr.y, hr.z) < showRangeSq) {
						sp.sendOverlayMessage(Component.literal(msg));
					}
				}
			}

			if (hr.age >= BlackHoleEntity.TOTAL_TICKS) {
				detonateSupernova(level, hr, coreR, ent);
				releaseForcedChunks(level, hr);
				it.remove();
				dirty = true;
			}
		}

		long now = level.getGameTime();
		String key = worldKey(level);
		if (dirty || now - LAST_SAVE_TICK.getOrDefault(key, 0L) >= 40L) {
			LAST_SAVE_TICK.put(key, now);
			save(level, list);
		}
	}

	private static void devourBlocks(ServerLevel level, HoleRecord hr, float coreR) {
		var rng = level.getRandom();
		int cx = (int) Math.floor(hr.x);
		int cy = (int) Math.floor(hr.y);
		int cz = (int) Math.floor(hr.z);
		double eatOuter = coreR * 1.18 + 1.5;
		int maxEat = Math.min(160, 72 + (int) (coreR * 2.2));
		int eaten = 0;

		for (int attempt = 0; attempt < 440 && eaten < maxEat; attempt++) {
			double theta = rng.nextDouble() * Math.PI * 2.0;
			double cosPhi = rng.nextDouble() < 0.65 ? (-1.0 + rng.nextDouble() * 1.35) : (rng.nextDouble() * 2.0 - 1.0);
			double sinPhi = Math.sqrt(Math.max(0.0, 1.0 - cosPhi * cosPhi));
			double dist = (rng.nextDouble() < 0.80 ? (0.76 + rng.nextDouble() * 0.34) : Math.cbrt(rng.nextDouble())) * eatOuter;

			int bx = cx + (int) Math.round(sinPhi * Math.cos(theta) * dist);
			int by = cy + (int) Math.round(cosPhi * dist);
			int bz = cz + (int) Math.round(sinPhi * Math.sin(theta) * dist);

			if (by <= level.getMinY() + 1 || by >= level.getMaxY() - 2) continue;
			BlockPos p = new BlockPos(bx, by, bz);
			if (!level.isLoaded(p)) continue;

			BlockState st = level.getBlockState(p);
			if (st.isAir()) continue;
			float hard = st.getDestroySpeed(level, p);
			if (hard < 0.0f || st.is(Blocks.END_PORTAL_FRAME) || st.is(Blocks.END_PORTAL) || st.is(Blocks.NETHER_PORTAL)) {
				continue;
			}
			level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
			hr.totalMass += 1.25;
			hr.blocksEaten++;
			eaten++;
		}
	}

	private static void detonateSupernova(ServerLevel level, HoleRecord hr, float coreR, BlackHoleEntity ent) {
		double blastR = Math.max(48.0, coreR * 3.0);
		Vec3 center = new Vec3(hr.x, hr.y, hr.z);
		BlockPos bp = BlockPos.containing(center);

		ServerPlayer owner = null;
		if (hr.ownerId != null) {
			try { owner = level.getServer().getPlayerList().getPlayer(UUID.fromString(hr.ownerId)); } catch (Exception ignored) {}
		}
		DamageSource src = owner != null ? level.damageSources().playerAttack(owner) : level.damageSources().magic();

		level.playSound(null, bp, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 8.0f, 0.35f);
		level.playSound(null, bp, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 8.0f, 0.3f);
		level.playSound(null, bp, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 8.0f, 0.5f);
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y, center.z, 30, 12.0, 8.0, 12.0, 0.0);
		level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, center.x, center.y, center.z, 24, 14.0, 6.0, 14.0, 0.0);
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, center.x, center.y, center.z, 180, 10.0, 8.0, 10.0, 0.85);

		Component announce = Component.literal("§4§l[СВЕРХНОВАЯ ЧЁРНОЙ ДЫРЫ!] §cВзрыв на §f300 HP! §7(Поглощено: §e" + hr.blocksEaten + " §7блоков!)");
		for (ServerPlayer sp : level.players()) {
			sp.sendSystemMessage(announce);
		}

		AABB blastBox = AABB.ofSize(center, blastR * 2.0, blastR * 2.0, blastR * 2.0);
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, blastBox, LivingEntity::isAlive)) {
			double d = victim.position().distanceTo(center);
			if (d > blastR) continue;
			if (victim instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
			float falloff = (float) Math.max(0.5, 1.0 - d / (blastR * 1.15));
			victim.hurtServer(level, src, 300.0f * falloff);
			Vec3 out = victim.position().subtract(center);
			if (out.lengthSqr() < 0.01) out = new Vec3(0.0, 1.0, 0.0);
			out = out.normalize();
			victim.push(out.x * 3.8, 1.8, out.z * 3.8);
			if (victim instanceof ServerPlayer sp) {
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), victim.getDeltaMovement()));
			}
		}
		if (ent != null && ent.isAlive()) {
			ent.discard();
		}
	}
}

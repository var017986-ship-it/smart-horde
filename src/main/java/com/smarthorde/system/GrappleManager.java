package com.smarthorde.system;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class GrappleManager {
	private static final class PlayerGrapple {
		final Vec3 anchor;
		int ticksLeft;

		PlayerGrapple(Vec3 anchor, int ticksLeft) {
			this.anchor = anchor;
			this.ticksLeft = ticksLeft;
		}
	}

	private static final class MobGrapple {
		final UUID playerId;
		int ticksLeft;

		MobGrapple(UUID playerId, int ticksLeft) {
			this.playerId = playerId;
			this.ticksLeft = ticksLeft;
		}
	}

	private static final Map<ResourceKey<Level>, Map<UUID, PlayerGrapple>> PLAYER_GRAPPLES = new ConcurrentHashMap<>();
	private static final Map<ResourceKey<Level>, Map<UUID, MobGrapple>> MOB_GRAPPLES = new ConcurrentHashMap<>();
	private static final Map<UUID, Integer> NO_FALL_TICKS = new ConcurrentHashMap<>();

	private GrappleManager() {
	}

	public static void startPlayerPull(ServerLevel level, ServerPlayer player, Vec3 anchor) {
		double dist = player.getEyePosition().distanceTo(anchor);
		int duration = Math.min(60, Math.max(12, (int) Math.ceil(dist / 1.4) + 8));
		PLAYER_GRAPPLES
				.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
				.put(player.getUUID(), new PlayerGrapple(anchor, duration));
		NO_FALL_TICKS.put(player.getUUID(), duration + 40);
		level.playSound(null, player.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1.0f, 0.75f);
	}

	public static void grantNoFall(UUID playerId, int ticks) {
		NO_FALL_TICKS.merge(playerId, ticks, Math::max);
	}

	public static void startMobPull(ServerLevel level, ServerPlayer player, LivingEntity mob) {
		double dist = player.distanceTo(mob);
		int duration = Math.min(50, Math.max(10, (int) Math.ceil(dist / 1.2) + 6));
		MOB_GRAPPLES
				.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
				.put(mob.getUUID(), new MobGrapple(player.getUUID(), duration));
		if (mob instanceof ServerPlayer victim) {
			grantNoFall(victim.getUUID(), duration + 50);
		}
		level.playSound(null, player.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1.0f, 1.25f);
	}

	public static void tick(ServerLevel level) {
		tickPlayerGrapples(level);
		tickMobGrapples(level);
		tickNoFallProtection(level);
	}

	private static void tickPlayerGrapples(ServerLevel level) {
		Map<UUID, PlayerGrapple> map = PLAYER_GRAPPLES.get(level.dimension());
		if (map == null || map.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, PlayerGrapple>> it = map.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, PlayerGrapple> entry = it.next();
			PlayerGrapple grapple = entry.getValue();
			Entity entity = level.getEntity(entry.getKey());
			if (!(entity instanceof ServerPlayer player) || !player.isAlive() || player.isCrouching()) {
				it.remove();
				continue;
			}

			Vec3 eye = player.getEyePosition();
			Vec3 diff = grapple.anchor.subtract(eye);
			double dist = diff.length();
			drawChain(level, eye.add(0, -0.3, 0), grapple.anchor);

			if (dist <= 2.6 || --grapple.ticksLeft <= 0) {
				// Crisp final ledge hop so player lands cleanly ON TOP of the hooked edge!
				Vec3 hop = diff.normalize().scale(0.45).add(0.0, 0.38, 0.0);
				player.setDeltaMovement(hop);
				player.connection.send(new ClientboundSetEntityMotionPacket(player.getId(), hop));
				player.fallDistance = 0.0f;
				level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 0.7f, 1.4f);
				it.remove();
				continue;
			}

			// Fast silky grappling speed scaling smoothly near the anchor
			double speed = Math.min(2.35, Math.max(1.25, dist * 0.28));
			Vec3 pull = diff.normalize().scale(speed);
			// Small upward lift prevents scraping along the floor / walls on horizontal zips
			Vec3 vel = new Vec3(pull.x, Math.max(pull.y + 0.14, -0.25), pull.z);
			player.setDeltaMovement(vel);
			player.connection.send(new ClientboundSetEntityMotionPacket(player.getId(), vel));
			player.fallDistance = 0.0f;
		}
	}

	private static void tickMobGrapples(ServerLevel level) {
		Map<UUID, MobGrapple> map = MOB_GRAPPLES.get(level.dimension());
		if (map == null || map.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, MobGrapple>> it = map.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, MobGrapple> entry = it.next();
			MobGrapple grapple = entry.getValue();
			Entity mobEnt = level.getEntity(entry.getKey());
			Entity playerEnt = level.getEntity(grapple.playerId);
			if (!(mobEnt instanceof LivingEntity mob) || !mob.isAlive() || !(playerEnt instanceof ServerPlayer player) || !player.isAlive()) {
				it.remove();
				continue;
			}

			Vec3 targetPos = player.getEyePosition().add(player.getLookAngle().scale(2.0));
			Vec3 diff = targetPos.subtract(mob.getEyePosition());
			double dist = diff.length();
			drawChain(level, player.getEyePosition().add(0, -0.25, 0), mob.getEyePosition());

			if (dist <= 2.4 || --grapple.ticksLeft <= 0) {
				mob.setDeltaMovement(Vec3.ZERO);
				mob.fallDistance = 0.0f;
				if (mob instanceof ServerPlayer victim) {
					victim.connection.send(new ClientboundSetEntityMotionPacket(victim.getId(), Vec3.ZERO));
				}
				level.playSound(null, mob.blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 0.8f, 1.3f);
				it.remove();
				continue;
			}

			double speed = Math.min(1.85, Math.max(0.95, dist * 0.25));
			Vec3 pull = diff.normalize().scale(speed);
			Vec3 vel = new Vec3(pull.x, pull.y + 0.12, pull.z);
			mob.setDeltaMovement(vel);
			mob.fallDistance = 0.0f;
			mob.needsSync = true;
			if (mob instanceof ServerPlayer victim) {
				victim.connection.send(new ClientboundSetEntityMotionPacket(victim.getId(), vel));
			}
		}
	}

	private static void tickNoFallProtection(ServerLevel level) {
		if (NO_FALL_TICKS.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, Integer>> it = NO_FALL_TICKS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Integer> entry = it.next();
			Entity ent = level.getEntity(entry.getKey());
			if (!(ent instanceof ServerPlayer player)) {
				continue;
			}
			player.fallDistance = 0.0f;
			int left = entry.getValue() - 1;
			if (left <= 0 || player.onGround()) {
				it.remove();
			} else {
				entry.setValue(left);
			}
		}
	}

	public static void drawChain(ServerLevel level, Vec3 from, Vec3 to) {
		double dist = from.distanceTo(to);
		int steps = Math.min(48, Math.max(6, (int) (dist * 1.1)));
		for (int i = 1; i < steps; i++) {
			double t = i / (double) steps;
			double px = from.x + (to.x - from.x) * t;
			double py = from.y + (to.y - from.y) * t;
			double pz = from.z + (to.z - from.z) * t;
			level.sendParticles(
					(i % 2 == 0) ? ParticleTypes.PORTAL : ParticleTypes.END_ROD,
					px, py, pz,
					1, 0.02, 0.02, 0.02, 0.0
			);
		}
	}
}

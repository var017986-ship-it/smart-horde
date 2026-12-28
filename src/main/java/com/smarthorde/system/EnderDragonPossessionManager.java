package com.smarthorde.system;

import com.smarthorde.entity.boss.GrendelEntity;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Orchestrates the dramatic 50-tick (2.5s) Symbiote Meteor Strike possession event
 * when an Ender Dragon falls to <= 25% HP:
 *   - Ticks 0..40 : Blazing black-crimson meteor dives from y+95 straight onto the hovering dragon.
 *   - Tick 40     : Visual lightning bolt + massive shockwave + Darkness pulse!
 *   - Ticks 44..50: Spiraling black-crimson tendrils engulf the dragon -> discard() -> spawns Grendel (900 HP)!
 * Because dragon.discard() skips die(), the End exit portal is NOT prematurely triggered.
 */
public final class EnderDragonPossessionManager {
	private static final DustParticleOptions CRIMSON_METEOR = new DustParticleOptions(0xFFC8141E, 4.0f);
	private static final DustParticleOptions VOID_METEOR = new DustParticleOptions(0xFF0A0A12, 4.0f);

	private static final int IMPACT_TICK = 40;
	private static final int TAKEOVER_TICK = 50;

	private static final class PossessionEvent {
		final UUID dragonId;
		final Vec3 anchorPos;
		final float anchorYaw;
		int tick = 0;

		PossessionEvent(UUID dragonId, Vec3 anchorPos, float anchorYaw) {
			this.dragonId = dragonId;
			this.anchorPos = anchorPos;
			this.anchorYaw = anchorYaw;
		}
	}

	private static final Map<UUID, PossessionEvent> ACTIVE = new HashMap<>();
	private static final Set<UUID> POSSESSED_OR_DONE = new HashSet<>();

	private EnderDragonPossessionManager() {
	}

	public static void clear() {
		ACTIVE.clear();
		POSSESSED_OR_DONE.clear();
	}

	public static void tick(ServerLevel sl) {
		if (!com.smarthorde.config.ModConfig.INSTANCE.enableSymbioteBosses) {
			return;
		}
		if (!sl.players().isEmpty()) {
			for (EnderDragon dragon : sl.getEntities(EntityTypes.ENDER_DRAGON, LivingEntity::isAlive)) {
				UUID id = dragon.getUUID();
				if (ACTIVE.containsKey(id) || POSSESSED_OR_DONE.contains(id) || dragon.entityTags().contains("smarthorde_possessed")) {
					continue;
				}
				if (dragon.getHealth() <= dragon.getMaxHealth() * 0.25f) {
					startPossession(sl, dragon);
				}
			}
		}

		if (ACTIVE.isEmpty()) {
			return;
		}

		Iterator<Map.Entry<UUID, PossessionEvent>> it = ACTIVE.entrySet().iterator();
		while (it.hasNext()) {
			PossessionEvent ev = it.next().getValue();
			Entity raw = sl.getEntity(ev.dragonId);
			if (!(raw instanceof EnderDragon dragon) || !dragon.isAlive()) {
				it.remove();
				continue;
			}
			// Only advance the event inside the dragon's own ServerLevel!
			if (dragon.level() != sl) {
				continue;
			}

			ev.tick++;
			double wobbleY = Math.sin(ev.tick * 0.55) * 0.35;
			dragon.snapTo(ev.anchorPos.x, ev.anchorPos.y + wobbleY, ev.anchorPos.z, ev.anchorYaw, 0.0f);
			dragon.setDeltaMovement(Vec3.ZERO);

			if (ev.tick <= IMPACT_TICK) {
				tickMeteorDescent(sl, ev);
			}
			if (ev.tick == IMPACT_TICK) {
				tickImpact(sl, ev);
			}
			if (ev.tick >= 44 && ev.tick < TAKEOVER_TICK) {
				tickTendrilTakeover(sl, ev);
			}
			if (ev.tick >= TAKEOVER_TICK) {
				completeTakeover(sl, dragon, ev);
				POSSESSED_OR_DONE.add(ev.dragonId);
				it.remove();
			}
		}
	}

	private static void startPossession(ServerLevel sl, EnderDragon dragon) {
		dragon.addTag("smarthorde_possessed");
		dragon.setPermanentlyInvulnerable(true);
		dragon.setNoAi(true);
		dragon.setDeltaMovement(Vec3.ZERO);
		dragon.getPhaseManager().setPhase(EnderDragonPhase.HOVERING);

		Vec3 anchor = dragon.position();
		ACTIVE.put(dragon.getUUID(), new PossessionEvent(dragon.getUUID(), anchor, dragon.getYRot()));

		Component alert = Component.literal("§4§l[НЕБО РАЗВЕРЗЛОСЬ] §cПылающая чёрно-красная тень падает на Эндер-Дракона...");
		for (ServerPlayer sp : sl.players()) {
			sp.sendSystemMessage(alert);
			sl.playSound(null, sp.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 3.0f, 0.55f);
			sl.playSound(null, sp.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 3.0f, 0.5f);
		}
		sl.playSound(null, BlockPos.containing(anchor), ModSounds.WAR_HORN, SoundSource.HOSTILE, 2.6f, 0.55f);
	}

	private static void tickMeteorDescent(ServerLevel sl, PossessionEvent ev) {
		double p = ev.tick / (double) IMPACT_TICK;
		double eased = 0.55 * p + 0.45 * p * p;
		double meteorY = ev.anchorPos.y + 95.0 * (1.0 - eased);
		double mx = ev.anchorPos.x;
		double mz = ev.anchorPos.z;

		// Thick fiery black-crimson meteor head + long trailing vertical streak visible from far away!
		for (int seg = 0; seg < 6; seg++) {
			double ty = meteorY + seg * 2.2;
			double spread = seg == 0 ? 1.1 : 0.75 + seg * 0.25;
			sl.sendParticles(CRIMSON_METEOR, true, true, mx, ty, mz, seg == 0 ? 14 : 6, spread, 0.9, spread, 0.08);
			sl.sendParticles(VOID_METEOR, true, true, mx, ty, mz, seg == 0 ? 12 : 5, spread * 1.1, 0.9, spread * 1.1, 0.06);
			sl.sendParticles(ParticleTypes.FLAME, true, true, mx, ty, mz, seg == 0 ? 10 : 4, spread * 0.75, 0.8, spread * 0.75, 0.09);
			sl.sendParticles(ParticleTypes.PORTAL, true, true, mx, ty, mz, seg == 0 ? 10 : 4, spread, 1.0, spread, 0.25);
		}

		// Swirling omen vortex right around the frozen dragon
		double ang = ev.tick * 0.45;
		double r = 7.5 * (1.0 - p * 0.45);
		sl.sendParticles(CRIMSON_METEOR, true, true,
				mx + Math.cos(ang) * r, ev.anchorPos.y + 1.5, mz + Math.sin(ang) * r, 3, 0.4, 0.4, 0.4, 0.05);
		sl.sendParticles(VOID_METEOR, true, true,
				mx + Math.cos(ang + Math.PI) * r, ev.anchorPos.y + 1.5, mz + Math.sin(ang + Math.PI) * r, 3, 0.4, 0.4, 0.4, 0.05);

		if (ev.tick == 8) {
			sl.playSound(null, BlockPos.containing(ev.anchorPos), ModSounds.METEOR_WHISTLE, SoundSource.HOSTILE, 3.8f, 0.65f);
		}
		if (ev.tick % 6 == 0) {
			float pitch = 0.55f + (float) (p * 0.85);
			sl.playSound(null, BlockPos.containing(ev.anchorPos), SoundEvents.SCULK_SHRIEKER_SHRIEK, SoundSource.HOSTILE, 2.2f, pitch);
			sl.playSound(null, BlockPos.containing(mx, meteorY, mz), SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE, 2.6f, 0.55f);
		}
	}

	private static void tickImpact(ServerLevel sl, PossessionEvent ev) {
		BlockPos bp = BlockPos.containing(ev.anchorPos);
		LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(sl, EntitySpawnReason.EVENT);
		if (bolt != null) {
			bolt.setPos(ev.anchorPos.x, ev.anchorPos.y, ev.anchorPos.z);
			bolt.setVisualOnly(true);
			sl.addFreshEntity(bolt);
		}

		sl.playSound(null, bp, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 4.5f, 0.55f);
		sl.playSound(null, bp, SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 4.0f, 0.58f);
		sl.playSound(null, bp, ModSounds.MIMIC_LUNGE, SoundSource.HOSTILE, 3.0f, 0.52f);
		sl.playSound(null, bp, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 4.0f, 0.6f);
		sl.playSound(null, bp, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 3.5f, 0.55f);

		sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true,
				ev.anchorPos.x, ev.anchorPos.y + 1.5, ev.anchorPos.z, 6, 2.2, 1.8, 2.2, 0.0);
		sl.sendParticles(CRIMSON_METEOR, true, true,
				ev.anchorPos.x, ev.anchorPos.y + 1.5, ev.anchorPos.z, 65, 3.6, 2.4, 3.6, 0.25);
		sl.sendParticles(VOID_METEOR, true, true,
				ev.anchorPos.x, ev.anchorPos.y + 1.5, ev.anchorPos.z, 65, 3.6, 2.4, 3.6, 0.22);
		sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, true, true,
				ev.anchorPos.x, ev.anchorPos.y + 1.5, ev.anchorPos.z, 40, 2.8, 2.0, 2.8, 0.16);
		sl.sendParticles(ParticleTypes.REVERSE_PORTAL, true, true,
				ev.anchorPos.x, ev.anchorPos.y + 1.5, ev.anchorPos.z, 48, 3.0, 2.2, 3.0, 0.35);

		for (ServerPlayer sp : sl.players()) {
			if (sp.position().distanceToSqr(ev.anchorPos) <= 72.0 * 72.0) {
				sp.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
			}
		}
	}

	private static void tickTendrilTakeover(ServerLevel sl, PossessionEvent ev) {
		int step = ev.tick - 44; // 0..5
		double frac = step / 6.0;
		double radius = 8.5 * (1.0 - frac * 0.72);
		for (int arm = 0; arm < 4; arm++) {
			double baseAng = arm * (Math.PI * 0.5) + step * 0.9;
			for (int k = 0; k < 4; k++) {
				double a = baseAng + k * 0.25;
				double r = radius * (1.0 - k * 0.12);
				double py = ev.anchorPos.y + (k - 1.5) * 1.4 + Math.sin(a * 2.0) * 0.8;
				sl.sendParticles(k % 2 == 0 ? CRIMSON_METEOR : VOID_METEOR, true, true,
						ev.anchorPos.x + Math.cos(a) * r, py, ev.anchorPos.z + Math.sin(a) * r,
						2, 0.35, 0.35, 0.35, 0.04);
			}
		}
		if (ev.tick == 44 || ev.tick == 47) {
			sl.playSound(null, BlockPos.containing(ev.anchorPos), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 3.2f, 0.45f);
		}
	}

	private static void completeTakeover(ServerLevel sl, EnderDragon dragon, PossessionEvent ev) {
		Vec3 spawnPos = ev.anchorPos;
		float yaw = ev.anchorYaw;
		// Skip EnderDragon.die() so the fight continues seamlessly without resetting the End exit portal!
		dragon.discard();

		GrendelEntity grendel = spawnGrendelInternal(sl, spawnPos, yaw);
		if (grendel == null) {
			return;
		}
		Component awakeMsg = Component.literal("§4§l[ГРЕНДЕЛЬ ПРОБУДИЛСЯ] §cСимбиот полностью захватил Эндер-Дракона!");
		for (ServerPlayer sp : sl.players()) {
			sp.sendSystemMessage(awakeMsg);
		}
	}

	/** Direct summon helper for /smarthorde boss grendel */
	public static GrendelEntity spawnGrendelDirect(ServerLevel sl, Vec3 pos) {
		return spawnGrendelInternal(sl, pos, 0.0f);
	}

	private static GrendelEntity spawnGrendelInternal(ServerLevel sl, Vec3 pos, float yaw) {
		GrendelEntity grendel = ModEntities.GRENDEL.create(sl, EntitySpawnReason.EVENT);
		if (grendel == null) {
			return null;
		}
		grendel.snapTo(pos.x, pos.y, pos.z, yaw, 0.0f);
		grendel.yBodyRot = yaw;
		grendel.yHeadRot = yaw;
		grendel.setHealth(grendel.getMaxHealth());
		grendel.setNoGravity(true);
		sl.addFreshEntity(grendel);

		BlockPos bp = BlockPos.containing(pos);
		sl.playSound(null, bp, ModSounds.SYMBIOTE_BOSS_ROAR, SoundSource.HOSTILE, 3.8f, 0.72f);
		sl.playSound(null, bp, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 3.6f, 0.48f);
		sl.playSound(null, bp, ModSounds.WAR_HORN, SoundSource.HOSTILE, 2.4f, 0.55f);

		sl.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0f), true, true,
				pos.x, pos.y + 1.8, pos.z, 55, 3.2, 2.0, 3.2, 0.20);
		for (int i = 0; i < 36; i++) {
			double a = (Math.PI * 2.0 * i) / 36.0;
			double rx = pos.x + Math.cos(a) * 8.0;
			double rz = pos.z + Math.sin(a) * 8.0;
			sl.sendParticles(i % 2 == 0 ? CRIMSON_METEOR : VOID_METEOR, true, true,
					rx, pos.y + 1.5, rz, 2, 0.5, 0.4, 0.5, 0.08);
		}
		return grendel;
	}
}

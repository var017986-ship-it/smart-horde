package com.smarthorde.client;

import com.smarthorde.entity.TornadoEntity;
import com.smarthorde.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * Client-side atmospheric controller for 3D Tornado roaring audio & Arctic Blizzard snow/wind loops!
 */
public final class DisasterClient {
	private static boolean blizzardActive = false;
	private static float windX = 0.08f;
	private static float windZ = 0.04f;
	private static float blizzardIntensity = 0.0f;

	private static TornadoWindSound tornadoSound = null;
	private static BlizzardWindSound blizzardSound = null;

	private DisasterClient() {
	}

	public static void setBlizzardState(boolean active, float wx, float wz, float intensity) {
		blizzardActive = active;
		windX = wx;
		windZ = wz;
		blizzardIntensity = intensity;
	}

	public static void tick(Minecraft client) {
		if (client.level == null || client.player == null || client.isPaused()) {
			if (tornadoSound != null) { tornadoSound.forceStop(); tornadoSound = null; }
			if (blizzardSound != null) { blizzardSound.forceStop(); blizzardSound = null; }
			return;
		}

		// 1. Tornado roaring loop tracking closest 3D Tornado!
		TornadoEntity nearest = null;
		double bestSq = 48.0 * 48.0;
		for (TornadoEntity t : client.level.getEntitiesOfClass(TornadoEntity.class, client.player.getBoundingBox().inflate(48.0), TornadoEntity::isAlive)) {
			double d = t.distanceToSqr(client.player);
			if (d < bestSq) { bestSq = d; nearest = t; }
		}
		if (nearest != null) {
			if (tornadoSound == null || tornadoSound.isStopped()) {
				tornadoSound = new TornadoWindSound(nearest, client.level.getRandom());
				client.getSoundManager().play(tornadoSound);
			} else {
				tornadoSound.updateTarget(nearest);
			}
		} else if (tornadoSound != null) {
			tornadoSound.fadeOut();
			if (tornadoSound.isStopped()) tornadoSound = null;
		}

		// 2. Blizzard howling wind loop + dense diagonal snow-gust particle curtains!
		if (blizzardActive && blizzardIntensity > 0.01f) {
			if (blizzardSound == null || blizzardSound.isStopped()) {
				blizzardSound = new BlizzardWindSound(client.level.getRandom());
				client.getSoundManager().play(blizzardSound);
			}
			var rng = client.level.getRandom();
			double px = client.player.getX(), py = client.player.getY(), pz = client.player.getZ();
			for (int i = 0; i < 18; i++) {
				double ox = (rng.nextDouble() - 0.5) * 26.0;
				double oy = (rng.nextDouble() - 0.2) * 14.0;
				double oz = (rng.nextDouble() - 0.5) * 26.0;
				client.level.addParticle(ParticleTypes.SNOWFLAKE, px + ox, py + oy, pz + oz, windX * 7.5, -0.18, windZ * 7.5);
			}
			if (rng.nextFloat() < 0.45f) {
				client.level.addParticle(ParticleTypes.CLOUD, px + (rng.nextDouble() - 0.5) * 18.0, py + 1.0 + rng.nextDouble() * 4.0, pz + (rng.nextDouble() - 0.5) * 18.0, windX * 5.0, -0.05, windZ * 5.0);
			}
		} else if (blizzardSound != null) {
			blizzardSound.fadeOut();
			if (blizzardSound.isStopped()) blizzardSound = null;
		}
	}

	private static final class TornadoWindSound extends AbstractTickableSoundInstance {
		private TornadoEntity target;
		private boolean fading = false;

		TornadoWindSound(TornadoEntity target, RandomSource rng) {
			super(ModSounds.TORNADO_WIND, SoundSource.WEATHER, rng);
			this.target = target;
			this.looping = true;
			this.volume = 0.08f;
			this.attenuation = SoundInstance.Attenuation.LINEAR;
			this.x = target.getX(); this.y = target.getY() + 6.0; this.z = target.getZ();
		}

		void updateTarget(TornadoEntity t) { this.target = t; this.fading = false; }
		void fadeOut() { this.fading = true; }
		void forceStop() { this.stop(); }

		@Override
		public void tick() {
			if (this.fading || this.target == null || !this.target.isAlive() || this.target.isRemoved()) {
				this.volume -= 0.05f;
				if (this.volume <= 0.01f) this.stop();
				return;
			}
			this.x = this.target.getX(); this.y = this.target.getY() + 6.0; this.z = this.target.getZ();
			this.volume = Math.min(1.1f, this.volume + 0.08f);
		}
	}

	private static final class BlizzardWindSound extends AbstractTickableSoundInstance {
		private boolean fading = false;

		BlizzardWindSound(RandomSource rng) {
			super(ModSounds.BLIZZARD_WIND, SoundSource.WEATHER, rng);
			this.looping = true;
			this.relative = true;
			this.attenuation = SoundInstance.Attenuation.NONE;
			this.volume = 0.05f;
		}

		void fadeOut() { this.fading = true; }
		void forceStop() { this.stop(); }

		@Override
		public void tick() {
			if (this.fading) {
				this.volume -= 0.03f;
				if (this.volume <= 0.01f) this.stop();
				return;
			}
			this.volume = Math.min(0.65f * blizzardIntensity + 0.15f, this.volume + 0.04f);
		}
	}
}
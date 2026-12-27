package com.smarthorde.client;

import com.smarthorde.entity.MimicEntity;
import com.smarthorde.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Pure client-side horror atmosphere controller for MimicEntity:
 * - Single non-overlapping looping chase music instance (mimic_chase.ogg)
 *   tracking the nearest revealed Mimic and fading smoothly when slain or escaped!
 * - Subtle distance-scaled camera shake synced precisely to the emergence beats
 *   (bone cracks, carcass burst, towering jaw-unhinge roar, and ground slam!).
 */
public final class MimicHorrorClient {
	private static MimicChaseSound chaseSound = null;
	private static float cameraShake = 0.0f;

	private MimicHorrorClient() {
	}

	public static float getCameraShake() {
		return cameraShake;
	}

	public static void tick(Minecraft client) {
		if (client.level == null || client.player == null || client.isPaused()) {
			cameraShake *= 0.6f;
			if (chaseSound != null) {
				chaseSound.forceStop();
				chaseSound = null;
			}
			return;
		}

		double maxShake = 0.0;
		MimicEntity closestMonster = null;
		double closestDistSq = 30.0 * 30.0;

		var list = client.level.getEntitiesOfClass(
				MimicEntity.class,
				client.player.getBoundingBox().inflate(32.0),
				MimicEntity::isAlive
		);

		for (MimicEntity m : list) {
			double dSq = m.distanceToSqr(client.player);
			double d = Math.sqrt(dSq);
			int st = m.getStage();

			if (st == MimicEntity.STAGE_TRANSFORMING && d < 20.0) {
				float p = (float) m.getTransformTicks() / MimicEntity.TRANSFORM_DURATION;
				float atten = (float) Mth.clamp(1.0 - d / 20.0, 0.0, 1.0);
				// Sync shake peaks to exact horror soundtrack beats!
				float beatShake = 0.16f;
				if (p >= 0.18f && p <= 0.27f) beatShake = 1.65f; // Tentacles punch out!
				else if (p >= 0.64f && p <= 0.84f) beatShake = 2.35f; // Towering jaw-unhinge roar!
				else if (p >= 0.89f && p <= 0.96f) beatShake = 1.95f; // Ground slam!
				else if (p >= 0.34f && p < 0.64f) beatShake = 0.55f;  // Spine heaving up!
				maxShake = Math.max(maxShake, beatShake * atten);
			} else if (st == MimicEntity.STAGE_MONSTER) {
				if (dSq < closestDistSq) {
					closestDistSq = dSq;
					closestMonster = m;
				}
				if (m.getLungeTicks() > 10 && d < 16.0) {
					maxShake = Math.max(maxShake, 0.9f * (1.0 - d / 16.0));
				}
			}
		}

		// Smooth decay + immediate peak kick
		if (maxShake > cameraShake) {
			cameraShake = (float) maxShake;
		} else {
			cameraShake *= 0.72f;
			if (cameraShake < 0.02f) cameraShake = 0.0f;
		}

		// Single seamless looping chase music tracking nearest revealed Mimic!
		if (closestMonster != null) {
			if (chaseSound == null || chaseSound.isStopped()) {
				chaseSound = new MimicChaseSound(closestMonster, client.level.getRandom());
				client.getSoundManager().play(chaseSound);
			} else {
				chaseSound.updateTarget(closestMonster);
			}
		} else if (chaseSound != null) {
			chaseSound.fadeOut();
			if (chaseSound.isStopped()) {
				chaseSound = null;
			}
		}
	}

	private static final class MimicChaseSound extends AbstractTickableSoundInstance {
		private MimicEntity target;
		private boolean fading = false;

		MimicChaseSound(MimicEntity target, RandomSource rng) {
			super(ModSounds.MIMIC_CHASE, SoundSource.HOSTILE, rng);
			this.target = target;
			this.looping = true;
			this.delay = 0;
			this.volume = 0.05f;
			this.pitch = 1.0f;
			this.attenuation = SoundInstance.Attenuation.LINEAR;
			this.x = target.getX();
			this.y = target.getY() + 1.5;
			this.z = target.getZ();
		}

		void updateTarget(MimicEntity next) {
			this.target = next;
			this.fading = false;
		}

		void fadeOut() {
			this.fading = true;
		}

		void forceStop() {
			this.stop();
		}

		@Override
		public void tick() {
			if (this.fading || this.target == null || !this.target.isAlive() || this.target.isRemoved()) {
				this.volume -= 0.045f;
				if (this.volume <= 0.01f) {
					this.stop();
				}
				return;
			}
			this.x = this.target.getX();
			this.y = this.target.getY() + 1.5;
			this.z = this.target.getZ();
			this.volume = Math.min(1.05f, this.volume + 0.06f);
		}
	}
}
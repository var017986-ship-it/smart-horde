package com.smarthorde.entity.projectile;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * 3D Nuclear Bomb launched by the Stark Armor (Q key):
 * - Drops & glides forward with a falling siren trail.
 * - On impact (block or ground or fuse expiry), triggers a massive cinematic mushroom cloud
 *   (rising pillar + expanding fireball cap + ground shockwave ring) and a 12.0f blast!
 */
public class NukeEntity extends Entity {
	private UUID ownerId;
	private boolean detonated = false;

	public NukeEntity(EntityType<? extends NukeEntity> type, Level level) {
		super(type, level);
	}

	public void configure(LivingEntity owner, Vec3 initialVel) {
		this.ownerId = owner.getUUID();
		this.setDeltaMovement(initialVel);
		updateAngles(initialVel);
	}

	private void updateAngles(Vec3 vel) {
		if (vel.lengthSqr() < 1.0E-5) return;
		double h = Math.hypot(vel.x, vel.z);
		this.setYRot((float) (-Math.atan2(vel.x, vel.z) * (180.0 / Math.PI)));
		this.setXRot((float) (-Math.atan2(vel.y, h) * (180.0 / Math.PI)));
		this.yRotO = this.getYRot();
		this.xRotO = this.getXRot();
	}

	@Override
	protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
	}

	@Override
	public void tick() {
		super.tick();
		if (this.detonated) return;

		Vec3 vel = this.getDeltaMovement();
		if (this.level() instanceof ServerLevel level) {
			vel = vel.add(0.0, -0.055, 0.0);
			this.setDeltaMovement(vel);
			Vec3 next = this.position().add(vel);
			this.setPos(next.x, next.y, next.z);
			updateAngles(vel);

			level.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.5, this.getZ(), 4, 0.15, 0.15, 0.15, 0.02);
			level.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 0.6, this.getZ(), 4, 0.2, 0.2, 0.2, 0.02);
			if (this.tickCount % 10 == 0) {
				level.playSound(null, this.blockPosition(), SoundEvents.TNT_PRIMED, SoundSource.PLAYERS, 2.2f, 0.65f);
			}

			// Impact check (solid block right below/at bomb or max life)
			var st = level.getBlockState(this.blockPosition());
			var below = level.getBlockState(this.blockPosition().below());
			boolean hitBlock = this.tickCount > 5
					&& ((!st.isAir() && st.getFluidState().isEmpty() && !st.getCollisionShape(level, this.blockPosition()).isEmpty())
					|| (!below.isAir() && below.getFluidState().isEmpty() && !below.getCollisionShape(level, this.blockPosition().below()).isEmpty()));
			if (hitBlock || this.tickCount >= 160) {
				detonate(level);
			}
		} else {
			this.setPos(this.getX() + vel.x, this.getY() + vel.y, this.getZ() + vel.z);
			updateAngles(vel);
		}
	}

	private void detonate(ServerLevel level) {
		if (this.detonated) return;
		this.detonated = true;

		double x = this.getX(), y = this.getY(), z = this.getZ();

		// Deafening nuclear rumble
		level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 4.0f, 0.42f);
		level.playSound(null, this.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 3.0f, 0.5f);
		level.playSound(null, this.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 3.5f, 0.45f);

		// Cinematic mushroom cloud: pillar + giant glowing cap + ground shockwave ring!
		for (int py = 0; py <= 20; py += 2) {
			level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y + py, z, 10, 1.4, 0.9, 1.4, 0.04);
			level.sendParticles(ParticleTypes.FLAME, x, y + py, z, 8, 1.1, 0.7, 1.1, 0.08);
		}
		for (int i = 0; i < 36; i++) {
			double ang = (Math.PI * 2.0 * i) / 36.0;
			double cx = x + Math.cos(ang) * 7.5;
			double cz = z + Math.sin(ang) * 7.5;
			// Expanding mushroom cap
			level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, cx, y + 19.0, cz, 1, 1.2, 0.8, 1.2, 0.0);
			level.sendParticles(ParticleTypes.FLAME, cx, y + 18.0, cz, 6, 1.4, 0.8, 1.4, 0.12);
			level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, cx, y + 20.5, cz, 6, 1.6, 1.0, 1.6, 0.05);
			// Ground blast shockwave ring
			level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, x + Math.cos(ang) * 10.0, y + 1.0, z + Math.sin(ang) * 10.0, 1, 0.6, 0.3, 0.6, 0.0);
			level.sendParticles(ParticleTypes.LAVA, x + Math.cos(ang) * 6.0, y + 1.5, z + Math.sin(ang) * 6.0, 4, 0.8, 0.6, 0.8, 0.15);
		}

		// Massive blast!
		level.explode(this, x, y + 0.5, z, 12.0f, Level.ExplosionInteraction.MOB);

		// Extra shockwave damage & launch against all mobs inside 18 blocks (ignoring owner slightly!)
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(18.0), Entity::isAlive)) {
			if (this.ownerId != null && near.getUUID().equals(this.ownerId)) continue;
			near.igniteForSeconds(6.0f);
			near.hurtServer(level, level.damageSources().explosion(this, this), 32.0f);
			Vec3 push = near.position().subtract(this.position()).normalize();
			near.push(push.x * 2.2, 1.1, push.z * 2.2);
		}

		this.discard();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}

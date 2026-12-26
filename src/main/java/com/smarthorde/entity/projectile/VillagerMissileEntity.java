package com.smarthorde.entity.projectile;

import com.smarthorde.config.ModConfig;
import com.smarthorde.entity.meme.BuffVillagerEntity;
import com.smarthorde.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Literal screaming Villager homing missile/torpedo!
 * - Fired from the Buff Villager's full Submarine AND Fighter Jet!
 * - Curves straight toward the target with fiery rocket exhaust & bubble trails.
 * - Explodes with the FULL John Cena Creeper blast power (8.0f) and audio!
 */
public class VillagerMissileEntity extends Entity {
	private static final EntityDataAccessor<Boolean> DATA_PLAY_HORN =
			SynchedEntityData.defineId(VillagerMissileEntity.class, EntityDataSerializers.BOOLEAN);

	private UUID ownerId;
	private UUID targetId;
	private int maxLife = 185;
	private boolean exploded = false;

	public VillagerMissileEntity(EntityType<? extends VillagerMissileEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_PLAY_HORN, false);
	}

	public void configure(LivingEntity owner, LivingEntity target, Vec3 initialVel, boolean playCenaHorn) {
		this.ownerId = owner.getUUID();
		this.targetId = target.getUUID();
		Vec3 slowed = initialVel.scale(0.7);
		this.setDeltaMovement(slowed);
		this.entityData.set(DATA_PLAY_HORN, playCenaHorn);
		updateRotationFromVelocity(slowed);
	}

	private void updateRotationFromVelocity(Vec3 vel) {
		if (vel.lengthSqr() < 1.0E-6) {
			return;
		}
		double horiz = Math.hypot(vel.x, vel.z);
		float yaw = (float) (Math.atan2(vel.x, vel.z) * (180.0 / Math.PI));
		float pitch = (float) (Math.atan2(vel.y, horiz) * (180.0 / Math.PI));
		this.setYRot(-yaw);
		this.setXRot(-pitch);
		this.yRotO = this.getYRot();
		this.xRotO = this.getXRot();
	}

	@Override
	public void tick() {
		super.tick();
		if (this.exploded) {
			return;
		}

		Vec3 vel = this.getDeltaMovement();
		if (this.level() instanceof ServerLevel level) {
			if (this.tickCount >= this.maxLife) {
				detonate(level);
				return;
			}

			// True homing guidance steering smoothly toward target (never home onto owner)!
			Entity targetEnt = this.targetId != null ? level.getEntity(this.targetId) : null;
			if (targetEnt instanceof LivingEntity target && target.isAlive()
					&& (this.ownerId == null || !target.getUUID().equals(this.ownerId))) {
				Vec3 toTarget = target.getEyePosition().subtract(this.position());
				double dist = toTarget.length();
				if (dist < 2.2) {
					detonate(level);
					return;
				}
				double speed = 0.62 * 0.7; // 0.7x speed so players can shoot missiles down!
				Vec3 desired = toTarget.normalize().scale(speed);
				vel = vel.scale(0.76).add(desired.scale(0.24));
				if (vel.lengthSqr() > 1.0E-5) {
					vel = vel.normalize().scale(speed);
				}
				this.setDeltaMovement(vel);
				updateRotationFromVelocity(vel);
			}

			// Allow shooting missiles down mid-air with ANY projectile (arrows, shotgun, trident, boomerang, grenade, snowballs)!
			AABB interceptBox = this.getBoundingBox().inflate(0.75);
			for (Projectile proj : level.getEntitiesOfClass(Projectile.class, interceptBox, Entity::isAlive)) {
				if (this.ownerId != null && proj.getOwner() != null && this.ownerId.equals(proj.getOwner().getUUID())) {
					continue;
				}
				if (!(proj instanceof BoomerangProjectileEntity)) {
					proj.discard();
				}
				intercept(level);
				return;
			}

			// Check direct entity hit (ignore owner, other missiles, and friendly village faction)
			AABB hitBox = this.getBoundingBox().inflate(0.55);
			for (LivingEntity hit : level.getEntitiesOfClass(LivingEntity.class, hitBox, e -> e.isAlive() && !com.smarthorde.system.AllyHelper.isVillageFaction(e))) {
				if (this.ownerId != null && hit.getUUID().equals(this.ownerId)) {
					continue;
				}
				detonate(level);
				return;
			}

			// Check solid block impact (skip the very first 6 ticks so it clears the launch hull!)
			Vec3 next = this.position().add(vel);
			if (this.tickCount > 6) {
				var st = level.getBlockState(this.blockPosition());
				if (!st.isAir() && st.getFluidState().isEmpty() && !st.getCollisionShape(level, this.blockPosition()).isEmpty()) {
					detonate(level);
					return;
				}
			}

			this.setPos(next.x, next.y, next.z);

			// Fiery rocket exhaust & bubble wake!
			Vec3 tail = this.position().subtract(vel.normalize().scale(0.65));
			level.sendParticles(ParticleTypes.FLAME, tail.x, tail.y, tail.z, 3, 0.08, 0.08, 0.08, 0.02);
			level.sendParticles(ParticleTypes.LARGE_SMOKE, tail.x, tail.y, tail.z, 2, 0.08, 0.08, 0.08, 0.01);
			if (this.isInWater()) {
				level.sendParticles(ParticleTypes.BUBBLE, tail.x, tail.y, tail.z, 4, 0.14, 0.14, 0.14, 0.03);
			}
			if (this.tickCount % 12 == 0) {
				level.playSound(null, this.blockPosition(), SoundEvents.VILLAGER_AMBIENT, SoundSource.HOSTILE, 1.3f, 1.65f);
			}
		} else {
			// Smooth client extrapolation between sync packets
			this.setPos(this.getX() + vel.x, this.getY() + vel.y, this.getZ() + vel.z);
			updateRotationFromVelocity(vel);
		}
	}

	private void detonate(ServerLevel level) {
		if (this.exploded) {
			return;
		}
		this.exploded = true;

		// FULL JOHN CENA CREEPER EXPLOSION (power 8.0f + iconic Cena horn drop!)
		float power = ModConfig.INSTANCE.johnCenaExplosionPower;
		if (this.entityData.get(DATA_PLAY_HORN)) {
			level.playSound(null, this.blockPosition(), ModSounds.JOHN_CENA_BLAST, SoundSource.HOSTILE, 2.2f, 1.0f);
		}
		level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2.4f, 0.72f);
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY(), this.getZ(), 2, 0.5, 0.5, 0.5, 0.0);
		level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, this.getX(), this.getY() + 0.5, this.getZ(), 32, 1.2, 1.2, 1.2, 0.35);
		level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY(), this.getZ(), 2, 0.8, 0.5, 0.8, 0.0);

		level.explode(this, this.getX(), this.getY(), this.getZ(), power, Level.ExplosionInteraction.MOB);
		this.discard();
	}

	private void intercept(ServerLevel level) {
		if (this.exploded) {
			return;
		}
		this.exploded = true;
		level.playSound(null, this.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.HOSTILE, 2.0f, 1.35f);
		level.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.HOSTILE, 1.8f, 1.2f);
		level.playSound(null, this.blockPosition(), SoundEvents.VILLAGER_HURT, SoundSource.HOSTILE, 1.6f, 1.4f);
		level.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY(), this.getZ(), 1, 0.25, 0.25, 0.25, 0.0);
		level.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY(), this.getZ(), 16, 0.5, 0.5, 0.5, 0.18);
		level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY(), this.getZ(), 14, 0.45, 0.45, 0.45, 0.08);
		this.discard();
	}

	@Override
	public boolean isPickable() {
		return !this.exploded && this.isAlive();
	}

	@Override
	public float getPickRadius() {
		return 0.65f;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (this.exploded || amount <= 0.0f) {
			return false;
		}
		Entity attacker = source.getEntity();
		if (attacker instanceof VillagerMissileEntity) {
			return false;
		}
		if (this.ownerId != null && attacker != null && this.ownerId.equals(attacker.getUUID())) {
			return false;
		}
		intercept(level);
		return true;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}

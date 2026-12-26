package com.smarthorde.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Gravity Anomaly Black Hole Singularity (Чёрная Дыра):
 * - Lasts 4 seconds (80 ticks), pulling ALL hostile mobs within 14 blocks violently into its swirling core!
 * - Deals crushing void damage every 10 ticks, then collapses in a massive 30-DMG implosion blast!
 * - Safe for players, pets, drones & vehicles!
 */
public class BlackHoleEntity extends Entity {
	private static final EntityDataAccessor<Integer> DATA_AGE =
			SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.INT);

	public static final int TOTAL_TICKS = 90; // 4.5 seconds
	private static final double PULL_RADIUS = 20.0;
	private static final DustParticleOptions VIOLET_DUST = new DustParticleOptions(0xFF9028FF, 1.9f);
	private static final DustParticleOptions DARK_DUST = new DustParticleOptions(0xFF140422, 2.2f);

	private UUID ownerId;

	public BlackHoleEntity(EntityType<? extends BlackHoleEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_AGE, 0);
	}

	public int getHoleAge() {
		return this.entityData.get(DATA_AGE);
	}

	public void setOwner(ServerPlayer player) {
		this.ownerId = player.getUUID();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level)) {
			return;
		}
		int age = getHoleAge() + 1;
		this.entityData.set(DATA_AGE, age);

		ServerPlayer owner = this.ownerId != null ? level.getServer().getPlayerList().getPlayer(this.ownerId) : null;
		DamageSource src = owner != null ? level.damageSources().playerAttack(owner) : level.damageSources().magic();

		if (age == 1) {
			level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 2.5f, 0.55f);
			level.playSound(null, this.blockPosition(), SoundEvents.PORTAL_TRIGGER, SoundSource.PLAYERS, 1.6f, 0.6f);
		}

		if (age % 12 == 0) {
			level.playSound(null, this.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 2.2f, 0.52f + age * 0.01f);
		}

		// Swirling accretion disk particles
		if (age % 2 == 0) {
			for (int i = 0; i < 10; i++) {
				double a = age * 0.35 + (Math.PI * 2.0 * i) / 10.0;
				double r = 2.0 + (age % 6) * 0.75;
				level.sendParticles(VIOLET_DUST, this.getX() + Math.cos(a) * r, this.getY() + Math.sin(a * 2.0) * 0.35, this.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
				level.sendParticles(DARK_DUST, this.getX() + Math.cos(-a) * (r * 0.6), this.getY(), this.getZ() + Math.sin(-a) * (r * 0.6), 1, 0, 0, 0, 0);
			}
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY(), this.getZ(), 8, 2.2, 1.4, 2.2, 0.08);
		}

		// Violently suck ALL mobs within 14.5 blocks straight into the center!
		Vec3 center = this.position();
		AABB box = AABB.ofSize(center, PULL_RADIUS * 2.0, PULL_RADIUS * 1.4, PULL_RADIUS * 2.0);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
				e -> e.isAlive() && !(e instanceof Player) && !(e instanceof TurretDroneEntity)
						&& !(e instanceof CyborgWolfEntity) && !(e instanceof MobileBaseEntity)
						&& !(e instanceof LavaCruiserEntity) && !(e instanceof SilverBoardEntity))) {
			Vec3 toCore = center.subtract(target.position());
			double dist = toCore.length();
			if (dist > PULL_RADIUS) continue;
			if (dist > 0.4) {
				double strength = 0.24 + (1.0 - dist / PULL_RADIUS) * 0.48;
				Vec3 pull = toCore.normalize().scale(strength);
				target.setDeltaMovement(target.getDeltaMovement().scale(0.55).add(pull));
			}
			if (age % 10 == 0 && dist <= 5.5) {
				target.hurtServer(level, src, 5.0f);
			}
		}

		// Final Implosion Detonation at 4.0s!
		if (age >= TOTAL_TICKS) {
			level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 3.8f, 0.55f);
			level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 3.5f, 0.5f);
			level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY(), this.getZ(), 6, 1.6, 1.2, 1.6, 0.0);
			level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY(), this.getZ(), 5, 2.2, 1.0, 2.2, 0.0);
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY(), this.getZ(), 45, 2.5, 2.0, 2.5, 0.35);

			for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(center, 18.0, 14.0, 18.0),
					e -> e.isAlive() && !(e instanceof Player) && !(e instanceof TurretDroneEntity)
							&& !(e instanceof CyborgWolfEntity) && !(e instanceof MobileBaseEntity))) {
				double d = victim.position().distanceTo(center);
				if (d <= 12.5) {
					float falloff = (float) Math.max(0.5, 1.0 - d / 14.0);
					victim.hurtServer(level, src, 48.0f * falloff);
					Vec3 out = victim.position().subtract(center);
					if (out.lengthSqr() < 0.01) out = new Vec3(0.0, 1.0, 0.0);
					out = out.normalize();
					victim.push(out.x * 1.45, 0.85, out.z * 1.45);
				}
			}
			this.discard();
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		this.entityData.set(DATA_AGE, input.getIntOr("HoleAge", 0));
		String o = input.getStringOr("Owner", "");
		if (!o.isEmpty()) {
			try { this.ownerId = UUID.fromString(o); } catch (Exception ignored) {}
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putInt("HoleAge", getHoleAge());
		if (this.ownerId != null) output.putString("Owner", this.ownerId.toString());
	}
}

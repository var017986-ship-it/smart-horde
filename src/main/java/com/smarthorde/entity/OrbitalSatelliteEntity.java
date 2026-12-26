package com.smarthorde.entity;

import com.smarthorde.system.OrbitalStrikeManager;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.UUID;

/**
 * Rocket-mounted Orbital Satellite that ignites on the ground, rockets straight into the sky
 * toward the Moon over 8 seconds, unfolds its solar panels, and permanently activates the Orbital Laser Cannon!
 */
public class OrbitalSatelliteEntity extends Entity {
	private static final EntityDataAccessor<Integer> DATA_LAUNCH_TICKS =
			SynchedEntityData.defineId(OrbitalSatelliteEntity.class, EntityDataSerializers.INT);

	private UUID ownerId;
	private double startY;
	private boolean reachedOrbit = false;

	public OrbitalSatelliteEntity(EntityType<? extends OrbitalSatelliteEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_LAUNCH_TICKS, 0);
	}

	public int getLaunchTicks() {
		return this.entityData.get(DATA_LAUNCH_TICKS);
	}

	public void setOwner(ServerPlayer player) {
		this.ownerId = player.getUUID();
		this.startY = this.getY();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level() instanceof ServerLevel level) {
			int t = getLaunchTicks() + 1;
			this.entityData.set(DATA_LAUNCH_TICKS, t);
			ServerPlayer owner = this.ownerId != null ? level.getServer().getPlayerList().getPlayer(this.ownerId) : null;

			// 0..45 ticks (2.25s): Dramatic engine ignition & countdown!
			if (t <= 45) {
				if (t == 1 || t == 15 || t == 30) {
					int sec = 3 - (t / 15);
					if (owner != null) {
						owner.sendOverlayMessage(Component.literal("§b§l[ЗАПУСК НА ЛУНУ] §eСтарт через: §c" + Math.max(1, sec) + "..."));
					}
					level.playSound(null, this.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 2.0f, 1.0f + (3 - sec) * 0.25f);
				}
				if (t % 3 == 0) {
					level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, this.getX(), this.getY() + 0.2, this.getZ(), 8, 1.1, 0.2, 1.1, 0.04);
					level.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.1, this.getZ(), 10, 0.6, 0.15, 0.6, 0.08);
				}
				if (t == 45) {
					level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2.8f, 0.55f);
					level.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 3.0f, 0.5f);
					level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY() + 0.4, this.getZ(), 3, 1.4, 0.4, 1.4, 0.0);
					if (owner != null) {
						owner.sendOverlayMessage(Component.literal("§b§l[ЗАПУСК!] §aСпутник пошёл на Луну!"));
					}
				}
				return;
			}

			// 46..165 ticks (6s): Accelerating rocket climb straight toward the Moon!
			int flight = t - 45;
			double vy = Math.min(2.6, 0.14 + flight * 0.024);
			this.setPos(this.getX(), this.getY() + vy, this.getZ());
			this.setYRot(this.getYRot() + 2.8f);

			level.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() - 0.8, this.getZ(), 14, 0.38, 0.5, 0.38, 0.06);
			level.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() - 1.5, this.getZ(), 10, 0.55, 0.7, 0.55, 0.04);
			level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() - 0.5, this.getZ(), 4, 0.3, 0.4, 0.3, 0.05);

			if (flight % 8 == 0) {
				level.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 3.0f, 0.58f + Math.min(0.6f, flight * 0.005f));
			}

			// Reached Moon Orbit!
			if (flight >= 115 || this.getY() >= Math.max(this.startY + 185.0, 290.0)) {
				if (!this.reachedOrbit) {
					this.reachedOrbit = true;
					level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY(), this.getZ(), 60, 4.0, 4.0, 4.0, 0.25);
					level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY(), this.getZ(), 2, 1.5, 1.5, 1.5, 0.0);
					OrbitalStrikeManager.registerSatelliteInOrbit(level, owner);
				}
				this.discard();
			}
		} else {
			int t = getLaunchTicks();
			if (t > 45) {
				this.setYRot(this.getYRot() + 2.8f);
			}
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		this.entityData.set(DATA_LAUNCH_TICKS, input.getIntOr("LaunchTicks", 0));
		String o = input.getStringOr("Owner", "");
		if (!o.isEmpty()) {
			try { this.ownerId = UUID.fromString(o); } catch (Exception ignored) {}
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putInt("LaunchTicks", getLaunchTicks());
		if (this.ownerId != null) output.putString("Owner", this.ownerId.toString());
	}
}

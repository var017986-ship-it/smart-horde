package com.smarthorde.entity.meme;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class SusCreeperEntity extends Creeper {
	private static final EntityDataAccessor<Boolean> DATA_REVEALED =
			SynchedEntityData.defineId(SusCreeperEntity.class, EntityDataSerializers.BOOLEAN);
	private boolean vented = false;

	public SusCreeperEntity(EntityType<? extends SusCreeperEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Creeper.createAttributes()
				.add(Attributes.MAX_HEALTH, 22.0)
				.add(Attributes.MOVEMENT_SPEED, 0.30)
				.add(Attributes.FOLLOW_RANGE, 32.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_REVEALED, false);
	}

	public boolean isImpostorRevealed() {
		return this.entityData.get(DATA_REVEALED);
	}

	public void revealImpostor(ServerLevel level) {
		if (isImpostorRevealed()) {
			return;
		}
		this.entityData.set(DATA_REVEALED, true);
		var spd = this.getAttribute(Attributes.MOVEMENT_SPEED);
		if (spd != null) {
			spd.setBaseValue(0.39);
		}
		// Classic "SUS" two-note alarm sting!
		level.playSound(null, this.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.HOSTILE, 1.9f, 1.7f);
		level.playSound(null, this.blockPosition(), SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.HOSTILE, 2.0f, 0.65f);
		level.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 0.8, this.getZ(), 14, 0.35, 0.5, 0.35, 0.04);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (!isImpostorRevealed()) {
			revealImpostor(level);
		}
		return super.hurtServer(level, source, amount);
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level() instanceof ServerLevel level && this.isAlive() && !this.isNoAi()) {
			LivingEntity target = this.getTarget();
			if (target == null) {
				return;
			}
			double distSqr = this.distanceToSqr(target);
			Vec3 toSus = this.getEyePosition().subtract(target.getEyePosition()).normalize();
			boolean watched = target.getLookAngle().normalize().dot(toSus) > 0.60;

			// Plays innocent while you watch it — reveals red visor + knife when you look away!
			if (!watched && distSqr < 144.0 && !isImpostorRevealed()) {
				revealImpostor(level);
			}
			// One-time "Vent" blink behind your back if you turn away!
			if (isImpostorRevealed() && !watched && !this.vented && distSqr > 20.0 && distSqr < 160.0) {
				this.vented = true;
				level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.5, this.getZ(), 12, 0.35, 0.35, 0.35, 0.05);
				Vec3 behind = target.position().subtract(target.getLookAngle().normalize().scale(2.8));
				this.teleportTo(behind.x, target.getY(), behind.z);
				level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.5, this.getZ(), 14, 0.35, 0.35, 0.35, 0.05);
				level.playSound(null, this.blockPosition(), SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.HOSTILE, 1.5f, 0.85f);
			}
			// Ignite once close while revealed so you see the red glowing visor + knife!
			if (isImpostorRevealed() && distSqr < 12.25 && !this.isIgnited()) {
				this.ignite();
			}
		}
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel level) {
			// Classic "Dead Body Reported" bone + redstone + iron scrap drop gag!
			this.spawnAtLocation(level, new ItemStack(Items.BONE, 1));
			this.spawnAtLocation(level, new ItemStack(Items.REDSTONE, 2));
			this.spawnAtLocation(level, new ItemStack(Items.IRON_NUGGET, 3));
		}
	}
}

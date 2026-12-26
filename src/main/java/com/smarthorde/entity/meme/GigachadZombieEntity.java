package com.smarthorde.entity.meme;

import com.smarthorde.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class GigachadZombieEntity extends Zombie {
	public static final int POWERUP_DURATION_TICKS = 200; // Exact 10.0 seconds!

	private static final EntityDataAccessor<Boolean> DATA_ASCENDED =
			SynchedEntityData.defineId(GigachadZombieEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_POWERUP_TICKS =
			SynchedEntityData.defineId(GigachadZombieEntity.class, EntityDataSerializers.INT);

	private int themeCooldown = 0;

	public GigachadZombieEntity(EntityType<? extends GigachadZombieEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Zombie.createAttributes()
				.add(Attributes.MAX_HEALTH, 65.0)
				.add(Attributes.MOVEMENT_SPEED, 0.24)
				.add(Attributes.ATTACK_DAMAGE, 9.0)
				.add(Attributes.ARMOR, 10.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.98)
				.add(Attributes.FOLLOW_RANGE, 36.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ASCENDED, false);
		builder.define(DATA_POWERUP_TICKS, 0);
	}

	public boolean isAscended() {
		return this.entityData.get(DATA_ASCENDED);
	}

	public int getPowerupTicks() {
		return this.entityData.get(DATA_POWERUP_TICKS);
	}

	public boolean isPoweringUp() {
		return isAscended() && getPowerupTicks() > 0;
	}

	public void setAscended(boolean ascended) {
		this.entityData.set(DATA_ASCENDED, ascended);
		if (ascended) {
			this.entityData.set(DATA_POWERUP_TICKS, POWERUP_DURATION_TICKS);
			var hp = this.getAttribute(Attributes.MAX_HEALTH);
			if (hp != null) hp.setBaseValue(140.0);
			this.setHealth(140.0f);
			var dmg = this.getAttribute(Attributes.ATTACK_DAMAGE);
			if (dmg != null) dmg.setBaseValue(14.0);
			var spd = this.getAttribute(Attributes.MOVEMENT_SPEED);
			if (spd != null) spd.setBaseValue(0.29);
		} else {
			this.entityData.set(DATA_POWERUP_TICKS, 0);
		}
	}

	public void playAwakeningBlast(ServerLevel level) {
		level.playSound(null, this.blockPosition(), ModSounds.GIGACHAD_THEME, SoundSource.HOSTILE, 1.65f, 1.0f);
		this.themeCooldown = 340;
		level.playSound(null, this.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.2f, 0.65f);
		level.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 1.0f, 0.85f);
		level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY() + 0.4, this.getZ(), 2, 0.6, 0.2, 0.6, 0.0);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 1.5, this.getZ(), 28, 1.0, 1.5, 1.0, 0.16);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level) || !this.isAlive() || this.isNoAi()) {
			return;
		}

		// 10-SECOND CINEMATIC POWER-UP: stands immovable charging energy, attacks ONLY AFTER 10s!
		if (isPoweringUp()) {
			int rem = getPowerupTicks() - 1;
			this.entityData.set(DATA_POWERUP_TICKS, rem);
			float p = 1.0f - (rem / (float) POWERUP_DURATION_TICKS);

			// Completely halt movement & attacks during the 10-second transformation!
			this.getNavigation().stop();
			this.setTarget(null);
			Vec3 cur = this.getDeltaMovement();
			this.setDeltaMovement(0.0, Math.min(0.0, cur.y), 0.0);
			this.setXRot(-30.0f - p * 20.0f); // head tilts up roaring into the sky!

			if (this.themeCooldown > 0) {
				this.themeCooldown--;
			} else {
				level.playSound(null, this.blockPosition(), ModSounds.GIGACHAD_THEME, SoundSource.HOSTILE, 1.6f, 1.0f);
				this.themeCooldown = 340;
			}

			// Escalating ground shockwaves, dust debris & ki sparks
			int particleCount = 3 + (int) (p * 12.0f);
			if (this.tickCount % 2 == 0) {
				double radius = 1.2 + p * 2.4;
				for (int i = 0; i < 4; i++) {
					double ang = this.tickCount * (0.28 + p * 0.45) + i * Math.PI * 0.5;
					double rx = this.getX() + Math.cos(ang) * radius;
					double rz = this.getZ() + Math.sin(ang) * radius;
					level.sendParticles(ParticleTypes.ELECTRIC_SPARK, rx, this.getY() + 0.3 + p * 3.0, rz, 1, 0.1, 0.35, 0.1, 0.14);
					level.sendParticles(ParticleTypes.END_ROD, rx, this.getY() + 0.2, rz, 1, 0.12, 0.65, 0.12, 0.08);
				}
				level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, this.getX(), this.getY() + 0.2, this.getZ(), 1 + (int) (p * 2), radius * 0.7, 0.15, radius * 0.7, 0.04);
			}

			if (rem % 22 == 0 && rem > 0) {
				level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.8f, 0.7f + p * 0.7f);
				level.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, this.getX(), this.getY() + 0.4, this.getZ(), 2, 1.1, 0.15, 1.1, 0.0);
			}

			// Mid-transformation surge at 5s!
			if (rem == POWERUP_DURATION_TICKS / 2) {
				level.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 1.6f, 0.75f);
				level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY() + 0.5, this.getZ(), 2, 1.0, 0.2, 1.0, 0.0);
			}

			// EXACT 10.0s BREAKTHROUGH! Unleashed with massive shockwave!
			if (rem == 0) {
				level.playSound(null, this.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.HOSTILE, 1.8f, 0.7f);
				level.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 2.2f, 0.85f);
				level.playSound(null, this.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.8f, 1.1f);
				level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 2.0, this.getZ(), 2, 0.5, 0.5, 0.5, 0.0);
				level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, this.getX(), this.getY() + 2.0, this.getZ(), 70, 1.6, 2.2, 1.6, 0.35);
				level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY() + 0.6, this.getZ(), 4, 2.2, 0.3, 2.2, 0.0);
				level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 2.2, this.getZ(), particleCount * 4, 2.0, 2.4, 2.0, 0.32);

				// Dramatic shockwave knockback around him
				for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(8.5, 4.0, 8.5), e -> e != this && e.isAlive())) {
					Vec3 push = near.position().subtract(this.position()).normalize();
					near.push(push.x * 1.85, 0.68, push.z * 1.85);
				}
				Player target = level.getNearestPlayer(this, 36.0);
				if (target != null && !target.isCreative() && !target.isSpectator()) {
					this.setTarget(target);
				}
			}
			return;
		}

		// Normal post-awakening loop
		if (this.themeCooldown > 0) {
			this.themeCooldown--;
		}
		boolean shouldPlay = this.getTarget() != null
				|| (isAscended() && level.getNearestPlayer(this, 24.0) != null);
		if (shouldPlay && this.themeCooldown <= 0) {
			level.playSound(null, this.blockPosition(), ModSounds.GIGACHAD_THEME, SoundSource.HOSTILE,
					isAscended() ? 1.55f : 1.0f, 1.0f);
			this.themeCooldown = 350;
		}

		if (isAscended() && this.tickCount % 4 == 0) {
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 2.1, this.getZ(), 3, 0.9, 1.5, 0.9, 0.08);
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (isPoweringUp()) {
			// Nearly invulnerable while powering up (classic anime rule!)
			level.playSound(null, this.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.HOSTILE, 0.5f, 1.6f);
			return super.hurtServer(level, source, amount * 0.10f);
		}
		if (source.is(DamageTypeTags.IS_PROJECTILE)) {
			level.playSound(null, this.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.HOSTILE, 0.6f, 1.5f);
			return super.hurtServer(level, source, amount * (isAscended() ? 0.15f : 0.25f));
		}
		return super.hurtServer(level, source, amount);
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		if (isPoweringUp()) {
			return false;
		}
		boolean hit = super.doHurtTarget(level, target);
		if (hit && target instanceof LivingEntity living) {
			Vec3 push = living.position().subtract(this.position()).normalize();
			double power = isAscended() ? 2.1 : 1.45;
			living.push(push.x * power, isAscended() ? 0.72 : 0.48, push.z * power);
			level.playSound(null, this.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.HOSTILE, 1.0f, 0.6f);
			level.sendParticles(ParticleTypes.CRIT, living.getX(), living.getY() + 1.2, living.getZ(), 12, 0.3, 0.3, 0.3, 0.14);
		}
		return hit;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel level) {
			if (isAscended()) {
				this.spawnAtLocation(level, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
				this.spawnAtLocation(level, new ItemStack(Items.DIAMOND, 2));
				this.spawnAtLocation(level, new ItemStack(Items.NETHERITE_SCRAP, 1));
			} else {
				this.spawnAtLocation(level, new ItemStack(Items.GOLDEN_APPLE));
				if (this.getRandom().nextFloat() < 0.35f) {
					this.spawnAtLocation(level, new ItemStack(Items.DIAMOND));
				}
			}
		}
	}
}

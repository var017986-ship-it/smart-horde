package com.smarthorde.entity;

import com.smarthorde.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

/**
 * Bomber Zombie (Зомби-подрывник):
 * - Extremely fast kamikaze sprinter carrying lit TNT!
 * - Kamikaze leap: vaults over fences/walls and jumps up toward elevated players!
 * - Short 0.5s warning fuse within 2.9 blocks, then detonates (power 3.2f).
 * - Kill it before it reaches you to collect Gunpowder & Gunpowder Grenades!
 */
public class BomberZombieEntity extends Zombie {
	private int fuseTicks = -1;
	private int leapCd = 0;
	private boolean exploded = false;

	public BomberZombieEntity(EntityType<? extends BomberZombieEntity> type, Level level) {
		super(type, level);
		this.xpReward = 14;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Zombie.createAttributes()
				.add(Attributes.MAX_HEALTH, 18.0)
				.add(Attributes.MOVEMENT_SPEED, 0.42)
				.add(Attributes.ATTACK_DAMAGE, 3.0)
				.add(Attributes.FOLLOW_RANGE, 40.0)
				.add(Attributes.STEP_HEIGHT, 1.1)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.25);
	}

	@Override
	protected boolean isSunSensitive() {
		return false;
	}

	@Override
	public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, SpawnGroupData spawnData) {
		SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
		this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TNT));
		this.setDropChance(EquipmentSlot.MAINHAND, 0.0f);
		return data;
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level) || !this.isAlive() || this.isNoAi() || this.exploded) {
			return;
		}
		if (this.leapCd > 0) {
			this.leapCd--;
		}

		// Constant smoking fuse sparks above its head/TNT
		if (this.tickCount % 2 == 0) {
			level.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.85, this.getZ(), 2, 0.14, 0.1, 0.14, 0.02);
			level.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.75, this.getZ(), 1, 0.12, 0.08, 0.12, 0.02);
		}

		LivingEntity target = this.getTarget();
		if (this.fuseTicks < 0 && target != null && target.isAlive()
				&& !(target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
			double dist = this.distanceTo(target);
			double dy = target.getY() - this.getY();

			// Kamikaze leap: vaults over fences/low walls or jumps toward elevated players!
			if (!this.isPassenger() && this.onGround() && this.leapCd <= 0 && dist > 2.8 && dist < 11.5
					&& (this.horizontalCollision || dy >= 1.8)) {
				this.leapCd = 38;
				Vec3 to = target.position().subtract(this.position());
				double h = Math.max(0.1, Math.hypot(to.x, to.z));
				double vy = Math.min(0.72, 0.54 + Math.max(0.0, dy) * 0.07);
				this.setDeltaMovement(to.x / h * 0.62, vy, to.z / h * 0.62);
				level.playSound(null, this.blockPosition(), SoundEvents.GOAT_LONG_JUMP, SoundSource.HOSTILE, 0.9f, 1.35f);
				level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.1, this.getZ(), 8, 0.3, 0.1, 0.3, 0.05);
			}

			if (dist <= 2.9) {
				this.fuseTicks = 10; // 0.5s warning hiss then BOOM!
				this.getNavigation().stop();
				level.playSound(null, this.blockPosition(), SoundEvents.TNT_PRIMED, SoundSource.HOSTILE, 2.0f, 1.35f);
				level.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 1.2, this.getZ(), 8, 0.3, 0.4, 0.3, 0.04);
			} else if (this.tickCount % 14 == 0 && dist < 24.0) {
				level.playSound(null, this.blockPosition(), SoundEvents.CREEPER_PRIMED, SoundSource.HOSTILE, 0.55f, 1.6f);
			}
		}

		if (this.fuseTicks >= 0) {
			this.fuseTicks--;
			this.setDeltaMovement(this.getDeltaMovement().multiply(0.55, 1.0, 0.55));
			level.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.3, this.getZ(), 4, 0.25, 0.3, 0.25, 0.06);
			level.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.6, this.getZ(), 3, 0.25, 0.25, 0.25, 0.04);
			if (this.fuseTicks <= 0) {
				detonate(level);
			}
		}
	}

	private void detonate(ServerLevel level) {
		if (this.exploded) {
			return;
		}
		this.exploded = true;
		level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2.2f, 0.9f);
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 0.6, this.getZ(), 1, 0.3, 0.3, 0.3, 0.0);
		level.explode(this, this.getX(), this.getY() + 0.5, this.getZ(), 3.2f, Level.ExplosionInteraction.MOB);
		this.discard();
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (!this.exploded && this.level() instanceof ServerLevel level) {
			this.spawnAtLocation(level, new ItemStack(Items.GUNPOWDER, 1 + level.getRandom().nextInt(3)));
			if (level.getRandom().nextFloat() < 0.45f) {
				this.spawnAtLocation(level, new ItemStack(ModItems.GUNPOWDER_GRENADE, 1 + level.getRandom().nextInt(2)));
			}
		}
	}
}

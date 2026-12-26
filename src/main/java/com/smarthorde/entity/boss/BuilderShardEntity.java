package com.smarthorde.entity.boss;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public class BuilderShardEntity extends Monster {
	private UUID ownerBossId;
	private double orbitAngle = 0.0;
	private int healTick = 0;

	public BuilderShardEntity(EntityType<? extends BuilderShardEntity> type, Level level) {
		super(type, level);
		this.setNoGravity(true);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 12.0)
				.add(Attributes.MOVEMENT_SPEED, 0.0)
				.add(Attributes.FOLLOW_RANGE, 16.0);
	}

	public void bindToBoss(AncientBuilderEntity boss, double initialAngle) {
		this.ownerBossId = boss.getUUID();
		this.orbitAngle = initialAngle;
	}

	public UUID getOwnerBossId() {
		return this.ownerBossId;
	}

	@Override
	public void tick() {
		super.tick();
		this.setNoGravity(true);
		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		if (this.ownerBossId == null) {
			return; // Showcase / standalone display
		}
		if (!(serverLevel.getEntity(this.ownerBossId) instanceof AncientBuilderEntity boss) || !boss.isAlive()) {
			this.discard();
			return;
		}

		// Smoothly orbit behind & around the Ancient Builder
		this.orbitAngle += 0.09;
		double radius = 2.6;
		double ox = boss.getX() + Math.cos(this.orbitAngle) * radius;
		double oz = boss.getZ() + Math.sin(this.orbitAngle) * radius;
		double oy = boss.getY() + 2.7 + Math.sin(this.orbitAngle * 2.0) * 0.45;
		this.setPos(ox, oy, oz);
		this.setDeltaMovement(Vec3.ZERO);

		// Heal boss every 2 seconds with visible purple crystal beam
		if (++this.healTick >= 40) {
			this.healTick = 0;
			boss.heal(8.0f);
			Vec3 start = this.position().add(0, 0.4, 0);
			Vec3 end = boss.getEyePosition();
			for (int i = 0; i <= 6; i++) {
				double t = i / 6.0;
				serverLevel.sendParticles(
						ParticleTypes.PORTAL,
						start.x + (end.x - start.x) * t,
						start.y + (end.y - start.y) * t,
						start.z + (end.z - start.z) * t,
						1, 0.04, 0.04, 0.04, 0.02
				);
			}
		}
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.AMETHYST_BLOCK_BREAK;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.AMETHYST_BLOCK_BREAK;
	}
}

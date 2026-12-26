package com.smarthorde.entity.meme;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.UUID;

/**
 * Uncanny player doppelganger: wears an EXACT copy of the targeted player's skin!
 * Stands watching from afar, places a single block in front of itself, then turns
 * and flees around a corner when approached or looked at — pure paranoia, zero chat.
 */
public class DoppelgangerEntity extends PathfinderMob {
	private static final EntityDataAccessor<String> DATA_MIMIC_UUID =
			SynchedEntityData.defineId(DoppelgangerEntity.class, EntityDataSerializers.STRING);

	private boolean placedBlock = false;
	private boolean fleeing = false;
	private int lifeTicks = 0;

	public DoppelgangerEntity(EntityType<? extends DoppelgangerEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 20.0)
				.add(Attributes.MOVEMENT_SPEED, 0.34);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_MIMIC_UUID, "");
	}

	public Optional<UUID> getMimicUuid() {
		String s = this.entityData.get(DATA_MIMIC_UUID);
		if (s == null || s.isEmpty()) {
			return Optional.empty();
		}
		try {
			return Optional.of(UUID.fromString(s));
		} catch (IllegalArgumentException e) {
			return Optional.empty();
		}
	}

	public void setMimicPlayer(Player player) {
		this.entityData.set(DATA_MIMIC_UUID, player.getUUID().toString());
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level) || !this.isAlive() || this.isNoAi()) {
			return;
		}
		if (++this.lifeTicks > 300) {
			vanish(level);
			return;
		}

		Player target = level.getNearestPlayer(this, 48.0);
		if (target == null) {
			return;
		}
		if (getMimicUuid().isEmpty()) {
			setMimicPlayer(target);
		}

		// Place 1 mysterious cobblestone block after watching briefly!
		if (!this.placedBlock && this.lifeTicks == 35) {
			this.placedBlock = true;
			Vec3 toP = target.position().subtract(this.position()).normalize();
			BlockPos front = BlockPos.containing(this.getX() + toP.x * 1.6, this.getY(), this.getZ() + toP.z * 1.6);
			if (level.getBlockState(front).isAir() && !level.getBlockState(front.below()).isAir()) {
				level.setBlock(front, Blocks.COBBLESTONE.defaultBlockState(), 3);
				level.playSound(null, front, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.9f, 0.95f);
			}
		}

		double dist = this.distanceTo(target);
		Vec3 toSelf = this.getEyePosition().subtract(target.getEyePosition()).normalize();
		boolean lookedAt = target.getLookAngle().normalize().dot(toSelf) > 0.86;

		if (!this.fleeing && (dist < 12.5 || (lookedAt && this.lifeTicks > 45))) {
			this.fleeing = true;
		}

		if (this.fleeing) {
			// Turn and sprint sideways/away like a real player disappearing behind terrain!
			Vec3 away = this.position().subtract(target.position()).normalize();
			Vec3 side = new Vec3(-away.z, 0.0, away.x).scale(0.65);
			Vec3 run = away.add(side).normalize();
			this.setDeltaMovement(run.x * 0.28, this.getDeltaMovement().y, run.z * 0.28);
			float yaw = (float) (Math.atan2(run.z, run.x) * (180.0 / Math.PI)) - 90.0f;
			this.setYRot(yaw);
			this.yBodyRot = yaw;
			this.yHeadRot = yaw;
			if (!target.hasLineOfSight(this) && this.lifeTicks > 65) {
				vanish(level);
			} else if (dist > 28.0 || this.lifeTicks > 180) {
				vanish(level);
			}
		} else {
			// Stare quietly straight at the player
			double dx = target.getX() - this.getX();
			double dz = target.getZ() - this.getZ();
			float yaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
			this.setYRot(yaw);
			this.yBodyRot = yaw;
			this.yHeadRot = yaw;
		}
	}

	private void vanish(ServerLevel level) {
		level.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.0, this.getZ(), 10, 0.25, 0.5, 0.25, 0.02);
		this.discard();
	}
}

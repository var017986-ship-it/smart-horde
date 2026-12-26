package com.smarthorde.entity;

import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * COLOSSAL Orbital Laser Cannon Strike fired from the Moon Satellite!
 *   - 0..60 ticks  (3.0s): Orbital Target Lock-on (crimson/cyan laser sight + spinning ground rings + rising charge hum)
 *   - 60..140 ticks (4.0s): COLOSSAL 11-block-wide plasma annihilation beam straight from the sky!
 *       * Vaporizes a massive crater (radius 10, depth 14) with molten magma/fire rim
 *       * Deals catastrophic sustained damage (32 dmg/pulse + 120 finale blast) to every mob/boss in 15 blocks!
 *   - 140..160 ticks (1.0s): Beam cools down & tapers off
 */
public class OrbitalBeamEntity extends Entity {
	private static final EntityDataAccessor<Integer> DATA_AGE =
			SynchedEntityData.defineId(OrbitalBeamEntity.class, EntityDataSerializers.INT);

	public static final int LOCK_TICKS = 60;
	public static final int FIRE_END_TICKS = 140;
	public static final int TOTAL_TICKS = 160;

	private static final DustParticleOptions CYAN_PLASMA = new DustParticleOptions(0xFF30F0FF, 2.5f);
	private static final DustParticleOptions RED_LOCK = new DustParticleOptions(0xFFFF2038, 1.8f);

	private UUID ownerId;
	private int carvedDepth = 0;

	public OrbitalBeamEntity(EntityType<? extends OrbitalBeamEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_AGE, 0);
	}

	public int getBeamAge() {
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
		int age = getBeamAge() + 1;
		this.entityData.set(DATA_AGE, age);

		if (age > TOTAL_TICKS) {
			this.discard();
			return;
		}

		// Phase 1: 3-second Target Lock-On Warning!
		if (age < LOCK_TICKS) {
			if (age % 10 == 0) {
				float pitch = 0.65f + (age / (float) LOCK_TICKS) * 1.25f;
				level.playSound(null, this.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 3.0f, pitch);
				level.playSound(null, this.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 2.5f, pitch);
			}
			if (age == LOCK_TICKS - 24) {
				level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 3.5f, 0.65f);
			}
			// Spinning warning ring particles on ground
			if (age % 2 == 0) {
				double rad = 10.0 * (1.0 - (age / (double) LOCK_TICKS) * 0.25);
				for (int i = 0; i < 12; i++) {
					double a = age * 0.14 + (Math.PI * 2.0 * i) / 12.0;
					level.sendParticles(RED_LOCK, this.getX() + Math.cos(a) * rad, this.getY() + 0.35, this.getZ() + Math.sin(a) * rad, 1, 0, 0, 0, 0);
				}
				level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.5, this.getZ(), 4, 0.4, 2.0, 0.4, 0.02);
			}
			return;
		}

		ServerPlayer owner = this.ownerId != null ? level.getServer().getPlayerList().getPlayer(this.ownerId) : null;
		DamageSource dmgSrc = owner != null ? level.damageSources().playerAttack(owner) : level.damageSources().magic();

		// Phase 2: COLOSSAL BEAM IGNITION!
		if (age == LOCK_TICKS) {
			level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 5.0f, 0.55f);
			level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 5.0f, 0.45f);
			level.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 5.0f, 0.65f);
			level.playSound(null, this.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 3.5f, 0.5f);
			level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 1.5, this.getZ(), 10, 4.5, 2.0, 4.5, 0.0);
			level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY() + 1.0, this.getZ(), 8, 5.5, 1.5, 5.5, 0.0);
		}

		if (age <= FIRE_END_TICKS) {
			// Continuous roaring sky-beam FX
			if (age % 5 == 0) {
				level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 3.2f, 0.52f + level.getRandom().nextFloat() * 0.2f);
				level.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 3.5f, 0.7f);
			}
			if (age % 2 == 0) {
				for (int i = 0; i < 16; i++) {
					double a = level.getRandom().nextDouble() * Math.PI * 2.0;
					double r = 4.5 + level.getRandom().nextDouble() * 7.5;
					level.sendParticles(CYAN_PLASMA, this.getX() + Math.cos(a) * r, this.getY() + 0.6 + level.getRandom().nextDouble() * 4.0, this.getZ() + Math.sin(a) * r, 1, 0.2, 0.2, 0.2, 0.0);
					level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX() + Math.cos(a) * (r * 0.8), this.getY() + 0.5, this.getZ() + Math.sin(a) * (r * 0.8), 1, 0.2, 0.4, 0.2, 0.14);
				}
				level.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 1.0 - this.carvedDepth * 0.4, this.getZ(), 6, 4.5, 2.5, 4.5, 0.0);
			}

			// Vaporize crater in dramatic vertical waves (radius 10, depth 14!)
			if ((age - LOCK_TICKS) % 4 == 0 && this.carvedDepth < 14) {
				carveCraterSlice(level, this.carvedDepth);
				this.carvedDepth++;
			}

			// Catastrophic plasma damage pulse every 5 ticks!
			if ((age - LOCK_TICKS) % 5 == 0) {
				boolean finale = (age == FIRE_END_TICKS - 5);
				float damage = finale ? 120.0f : 34.0f;
				double hitRadius = finale ? 18.0 : 14.5;
				AABB area = new AABB(
						this.getX() - hitRadius, this.getY() - 22.0, this.getZ() - hitRadius,
						this.getX() + hitRadius, this.getY() + 80.0, this.getZ() + hitRadius
				);
				for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, LivingEntity::isAlive)) {
					double hDist = Math.hypot(target.getX() - this.getX(), target.getZ() - this.getZ());
					if (hDist > hitRadius) continue;
					if (owner != null && target.getUUID().equals(owner.getUUID()) && hDist > 5.5) {
						continue; // Give the shooter generous edge safety!
					}
					float falloff = (float) Math.max(0.35, 1.0 - (hDist / (hitRadius + 3.0)) * 0.55);
					target.igniteForSeconds(8.0f);
					target.hurtServer(level, dmgSrc, damage * falloff);
					Vec3 out = new Vec3(target.getX() - this.getX(), 0.0, target.getZ() - this.getZ());
					if (out.lengthSqr() < 0.01) out = new Vec3(1.0, 0.0, 0.0);
					out = out.normalize();
					target.push(out.x * (finale ? 2.4 : 0.9), finale ? 1.1 : 0.45, out.z * (finale ? 2.4 : 0.9));
				}
				if (finale) {
					level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 5.5f, 0.38f);
					level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY(), this.getZ(), 14, 7.0, 3.0, 7.0, 0.0);
					level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY() + 1.0, this.getZ(), 12, 8.0, 2.0, 8.0, 0.0);
				}
			}
		}
	}

	private void carveCraterSlice(ServerLevel level, int depth) {
		int cx = (int) Math.floor(this.getX());
		int cy = (int) Math.floor(this.getY());
		int cz = (int) Math.floor(this.getZ());

		// Also clear overhanging trees/structures directly inside the beam column up to +24!
		if (depth == 0) {
			for (int dy = 1; dy <= 24; dy++) {
				int r = 6;
				for (int dx = -r; dx <= r; dx++) {
					for (int dz = -r; dz <= r; dz++) {
						if (dx * dx + dz * dz > r * r) continue;
						BlockPos p = new BlockPos(cx + dx, cy + dy, cz + dz);
						BlockState st = level.getBlockState(p);
						if (!st.isAir() && canVaporize(level, p, st)) {
							level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
						}
					}
				}
			}
		}

		// Deep bowl-shaped scorched crater!
		double frac = depth / 14.0;
		double rad = 10.2 * Math.sqrt(Math.max(0.08, 1.0 - frac * frac * 0.85));
		int ri = (int) Math.ceil(rad);
		int y = cy - depth;
		if (y <= level.getMinY() + 4) return;

		for (int dx = -ri; dx <= ri; dx++) {
			for (int dz = -ri; dz <= ri; dz++) {
				double d2 = dx * dx + dz * dz;
				if (d2 > rad * rad) continue;
				BlockPos p = new BlockPos(cx + dx, y, cz + dz);
				BlockState st = level.getBlockState(p);
				if (st.isAir()) continue;
				if (!canVaporize(level, p, st)) continue;

				boolean nearEdge = d2 > (rad - 1.3) * (rad - 1.3) || depth >= 12;
				if (nearEdge && level.getRandom().nextFloat() < 0.22f) {
					level.setBlock(p, Blocks.MAGMA_BLOCK.defaultBlockState(), 3);
				} else {
					level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
				}
			}
		}
		// Ignite rim fire patches for dramatic scorched crater aesthetic
		if (depth == 2) {
			for (int i = 0; i < 18; i++) {
				double a = level.getRandom().nextDouble() * Math.PI * 2.0;
				int fx = cx + (int) Math.round(Math.cos(a) * 10.5);
				int fz = cz + (int) Math.round(Math.sin(a) * 10.5);
				BlockPos fp = new BlockPos(fx, cy + 1, fz);
				if (level.getBlockState(fp).isAir() && !level.getBlockState(fp.below()).isAir()) {
					level.setBlock(fp, Blocks.FIRE.defaultBlockState(), 3);
				}
			}
		}
	}

	private boolean canVaporize(ServerLevel level, BlockPos pos, BlockState st) {
		float hard = st.getDestroySpeed(level, pos);
		if (hard < 0.0f) return false; // Never destroy bedrock, end portal frames, barriers!
		return !st.is(Blocks.END_PORTAL) && !st.is(Blocks.END_PORTAL_FRAME) && !st.is(Blocks.NETHER_PORTAL);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		this.entityData.set(DATA_AGE, input.getIntOr("BeamAge", 0));
		this.carvedDepth = input.getIntOr("CarvedDepth", 0);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putInt("BeamAge", getBeamAge());
		output.putInt("CarvedDepth", this.carvedDepth);
	}
}

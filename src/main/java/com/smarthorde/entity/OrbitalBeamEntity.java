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
 * 5x SUPERCHARGED Orbital Laser Cannon Strike fired from the Moon Satellite!
 *   - 0..60 ticks   (3.0s): Orbital Target Lock-on (24-block spinning rings + sky sight laser)
 *   - 60..160 ticks (5.0s): COLOSSAL 28-block-wide plasma annihilation beam!
 *       * Vaporizes a 25-block-radius x 26-block-deep scorched crater lined with magma/obsidian/fire (TPS-safe slices!)
 *       * Deals 160 DMG/pulse across 32 blocks + 600 HP finale supernova blast across 44 blocks!
 *   - 160..185 ticks (1.25s): Beam cools down & tapers off
 */
public class OrbitalBeamEntity extends Entity {
	private static final EntityDataAccessor<Integer> DATA_AGE =
			SynchedEntityData.defineId(OrbitalBeamEntity.class, EntityDataSerializers.INT);

	public static final int LOCK_TICKS = 60;
	public static final int FIRE_END_TICKS = 160;
	public static final int TOTAL_TICKS = 185;
	private static final int MAX_DEPTH = 26;

	private static final DustParticleOptions CYAN_PLASMA = new DustParticleOptions(0xFF30F0FF, 3.2f);
	private static final DustParticleOptions RED_LOCK = new DustParticleOptions(0xFFFF2038, 2.2f);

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

		// Phase 1: 3-second Target Lock-On Warning (24-block radius!)
		if (age < LOCK_TICKS) {
			if (age % 10 == 0) {
				float pitch = 0.6f + (age / (float) LOCK_TICKS) * 1.35f;
				level.playSound(null, this.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 4.0f, pitch);
				level.playSound(null, this.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 3.5f, pitch);
			}
			if (age == LOCK_TICKS - 24) {
				level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 4.5f, 0.55f);
			}
			if (age % 2 == 0) {
				double rad = 24.0 * (1.0 - (age / (double) LOCK_TICKS) * 0.16);
				for (int i = 0; i < 24; i++) {
					double a = age * 0.11 + (Math.PI * 2.0 * i) / 24.0;
					level.sendParticles(RED_LOCK, this.getX() + Math.cos(a) * rad, this.getY() + 0.4, this.getZ() + Math.sin(a) * rad, 1, 0, 0, 0, 0);
				}
				level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 2.0, this.getZ(), 8, 1.2, 3.5, 1.2, 0.03);
			}
			return;
		}

		ServerPlayer owner = this.ownerId != null ? level.getServer().getPlayerList().getPlayer(this.ownerId) : null;
		DamageSource dmgSrc = owner != null ? level.damageSources().playerAttack(owner) : level.damageSources().magic();

		// Phase 2: 5x COLOSSAL BEAM IGNITION!
		if (age == LOCK_TICKS) {
			level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 6.0f, 0.45f);
			level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 6.0f, 0.35f);
			level.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 6.0f, 0.55f);
			level.playSound(null, this.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 4.5f, 0.42f);
			level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 2.0, this.getZ(), 18, 11.0, 3.5, 11.0, 0.0);
			level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY() + 1.5, this.getZ(), 14, 13.0, 2.5, 13.0, 0.0);
		}

		if (age <= FIRE_END_TICKS) {
			if (age % 5 == 0) {
				level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 4.2f, 0.42f + level.getRandom().nextFloat() * 0.2f);
				level.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 4.2f, 0.6f);
			}
			if (age % 2 == 0) {
				for (int i = 0; i < 24; i++) {
					double a = level.getRandom().nextDouble() * Math.PI * 2.0;
					double r = 6.0 + level.getRandom().nextDouble() * 19.0;
					level.sendParticles(CYAN_PLASMA, this.getX() + Math.cos(a) * r, this.getY() + 0.8 + level.getRandom().nextDouble() * 6.0, this.getZ() + Math.sin(a) * r, 1, 0.3, 0.3, 0.3, 0.0);
					level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX() + Math.cos(a) * (r * 0.85), this.getY() + 0.6, this.getZ() + Math.sin(a) * (r * 0.85), 1, 0.3, 0.6, 0.3, 0.16);
				}
				level.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 1.5 - this.carvedDepth * 0.5, this.getZ(), 10, 11.0, 3.5, 11.0, 0.0);
			}

			// Vaporize colossal 25-block crater in TPS-safe slices every 3 ticks (depth 0..25 -> 26 deep!)
			if ((age - LOCK_TICKS) % 3 == 0 && this.carvedDepth < MAX_DEPTH) {
				carveCraterSlice(level, this.carvedDepth);
				this.carvedDepth++;
			}

			// 5x catastrophic plasma damage pulse every 5 ticks!
			if ((age - LOCK_TICKS) % 5 == 0) {
				boolean finale = (age == FIRE_END_TICKS - 5);
				float damage = finale ? 600.0f : 160.0f;
				double hitRadius = finale ? 44.0 : 32.0;
				AABB area = new AABB(
						this.getX() - hitRadius, this.getY() - 36.0, this.getZ() - hitRadius,
						this.getX() + hitRadius, this.getY() + 110.0, this.getZ() + hitRadius
				);
				for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, LivingEntity::isAlive)) {
					double hDist = Math.hypot(target.getX() - this.getX(), target.getZ() - this.getZ());
					if (hDist > hitRadius) continue;
					if (owner != null && target.getUUID().equals(owner.getUUID()) && hDist > 24.0) {
						continue; // Shooter edge safety outside inner blast zone
					}
					float falloff = (float) Math.max(0.45, 1.0 - (hDist / (hitRadius + 6.0)) * 0.48);
					target.igniteForSeconds(10.0f);
					target.hurtServer(level, dmgSrc, damage * falloff);
					Vec3 out = new Vec3(target.getX() - this.getX(), 0.0, target.getZ() - this.getZ());
					if (out.lengthSqr() < 0.01) out = new Vec3(1.0, 0.0, 0.0);
					out = out.normalize();
					target.push(out.x * (finale ? 3.2 : 1.35), finale ? 1.45 : 0.65, out.z * (finale ? 3.2 : 1.35));
				}
				if (finale) {
					level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 6.0f, 0.30f);
					level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY(), this.getZ(), 24, 16.0, 5.0, 16.0, 0.0);
					level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY() + 1.5, this.getZ(), 20, 18.0, 4.0, 18.0, 0.0);
				}
			}
		}
	}

	private void carveCraterSlice(ServerLevel level, int depth) {
		int cx = (int) Math.floor(this.getX());
		int cy = (int) Math.floor(this.getY());
		int cz = (int) Math.floor(this.getZ());

		// Clear overhanging mountains/trees/buildings inside beam column in 3 TPS-safe bands (dy 1..36, r=12)!
		if (depth <= 2) {
			int yStart = 1 + depth * 12;
			int yEnd = yStart + 11;
			int r = 12;
			for (int dy = yStart; dy <= yEnd; dy++) {
				for (int dx = -r; dx <= r; dx++) {
					for (int dz = -r; dz <= r; dz++) {
						if (dx * dx + dz * dz > r * r) continue;
						BlockPos p = new BlockPos(cx + dx, cy + dy, cz + dz);
						BlockState st = level.getBlockState(p);
						if (!st.isAir() && canVaporize(level, p, st)) {
							level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
						}
					}
				}
			}
		}

		// Deep colossal scorched bowl crater (radius 25, depth 26)!
		double frac = depth / (double) MAX_DEPTH;
		double rad = 25.0 * Math.sqrt(Math.max(0.08, 1.0 - frac * frac * 0.85));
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

				boolean nearEdge = d2 > (rad - 1.6) * (rad - 1.6) || depth >= MAX_DEPTH - 2;
				if (nearEdge) {
					float roll = level.getRandom().nextFloat();
					if (roll < 0.24f) {
						level.setBlock(p, Blocks.MAGMA_BLOCK.defaultBlockState(), 2);
					} else if (roll < 0.42f) {
						level.setBlock(p, Blocks.OBSIDIAN.defaultBlockState(), 2);
					} else {
						level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
					}
				} else {
					level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
				}
			}
		}

		if (depth == 3) {
			for (int i = 0; i < 36; i++) {
				double a = level.getRandom().nextDouble() * Math.PI * 2.0;
				int fx = cx + (int) Math.round(Math.cos(a) * 25.5);
				int fz = cz + (int) Math.round(Math.sin(a) * 25.5);
				BlockPos fp = new BlockPos(fx, cy + 1, fz);
				if (level.getBlockState(fp).isAir() && !level.getBlockState(fp.below()).isAir()) {
					level.setBlock(fp, Blocks.FIRE.defaultBlockState(), 2);
				}
			}
		}
	}

	private boolean canVaporize(ServerLevel level, BlockPos pos, BlockState st) {
		float hard = st.getDestroySpeed(level, pos);
		if (hard < 0.0f) return false;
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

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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * COLOSSAL Black Hole Bomb (Огромная Бомба «Чёрная Дыра»):
 * - Massive 22-block-wide swirling void singularity with towering polar plasma jets!
 * - Pulls ALL mobs within 32 blocks straight into its crushing core over 5 seconds (100 ticks).
 * - Rips apart terrain inside a giant 12-block crater & collapses in a 100-DMG apocalyptic void supernova!
 */
public class BlackHoleEntity extends Entity {
	private static final EntityDataAccessor<Integer> DATA_AGE =
			SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.INT);

	public static final int TOTAL_TICKS = 100; // 5 seconds
	private static final double PULL_RADIUS = 32.0;
	private static final int CRATER_RADIUS = 12;

	private static final DustParticleOptions VIOLET_DUST = new DustParticleOptions(0xFF9E2BFF, 2.8f);
	private static final DustParticleOptions CRIMSON_DUST = new DustParticleOptions(0xFFFF2468, 2.5f);
	private static final DustParticleOptions DARK_DUST = new DustParticleOptions(0xFF0E021A, 3.0f);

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
			level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 4.0f, 0.45f);
			level.playSound(null, this.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 3.0f, 0.55f);
		}
		if (age % 12 == 0) {
			level.playSound(null, this.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 3.5f, 0.48f + age * 0.01f);
		}

		// Massive swirling accretion disk + vertical jet particles
		if (age % 2 == 0) {
			for (int i = 0; i < 16; i++) {
				double a = age * 0.28 + (Math.PI * 2.0 * i) / 16.0;
				double r = 5.0 + (age % 10) * 1.1;
				level.sendParticles(VIOLET_DUST, this.getX() + Math.cos(a) * r, this.getY() + Math.sin(a * 2.0) * 0.8, this.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
				level.sendParticles(CRIMSON_DUST, this.getX() + Math.cos(-a) * (r * 0.72), this.getY(), this.getZ() + Math.sin(-a) * (r * 0.72), 1, 0, 0, 0, 0);
				level.sendParticles(DARK_DUST, this.getX() + Math.cos(a * 1.5) * 3.8, this.getY() + (level.getRandom().nextDouble() - 0.5) * 3.5, this.getZ() + Math.sin(a * 1.5) * 3.8, 1, 0, 0, 0, 0);
			}
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY(), this.getZ(), 18, 4.5, 3.5, 4.5, 0.14);
		}

		// Violently suck ALL mobs within 32 blocks straight into the colossal event horizon!
		Vec3 center = this.position();
		AABB box = AABB.ofSize(center, PULL_RADIUS * 2.0, PULL_RADIUS * 1.5, PULL_RADIUS * 2.0);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
				e -> e.isAlive() && !(e instanceof Player) && !(e instanceof TurretDroneEntity)
						&& !(e instanceof CyborgWolfEntity) && !(e instanceof MobileBaseEntity)
						&& !(e instanceof LavaCruiserEntity) && !(e instanceof SilverBoardEntity))) {
			Vec3 toCore = center.subtract(target.position());
			double dist = toCore.length();
			if (dist > PULL_RADIUS) continue;
			if (dist > 0.5) {
				double strength = 0.35 + (1.0 - dist / PULL_RADIUS) * 0.65;
				Vec3 pull = toCore.normalize().scale(strength);
				target.setDeltaMovement(target.getDeltaMovement().scale(0.50).add(pull));
			}
			if (age % 8 == 0 && dist <= 9.0) {
				target.hurtServer(level, src, 8.0f);
			}
		}

		// Gradually eat away terrain inside the singularity!
		if (age == 30 || age == 55 || age == 80) {
			carveVoidCrater(level, age == 80 ? CRATER_RADIUS : (age == 55 ? 8 : 5));
		}

		// APOCALYPTIC IMPLOSION DETONATION at 5.0s!
		if (age >= TOTAL_TICKS) {
			carveVoidCrater(level, CRATER_RADIUS + 2);
			level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 5.5f, 0.45f);
			level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 5.5f, 0.38f);
			level.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 5.0f, 0.6f);
			level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY(), this.getZ(), 14, 5.5, 3.5, 5.5, 0.0);
			level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY(), this.getZ(), 12, 6.5, 3.0, 6.5, 0.0);
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY(), this.getZ(), 80, 5.5, 4.5, 5.5, 0.45);

			for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(center, 40.0, 32.0, 40.0),
					e -> e.isAlive() && !(e instanceof Player) && !(e instanceof TurretDroneEntity)
							&& !(e instanceof CyborgWolfEntity) && !(e instanceof MobileBaseEntity))) {
				double d = victim.position().distanceTo(center);
				if (d <= 20.0) {
					float falloff = (float) Math.max(0.45, 1.0 - d / 23.0);
					victim.hurtServer(level, src, 100.0f * falloff);
					Vec3 out = victim.position().subtract(center);
					if (out.lengthSqr() < 0.01) out = new Vec3(0.0, 1.0, 0.0);
					out = out.normalize();
					victim.push(out.x * 2.4, 1.25, out.z * 2.4);
				}
			}
			this.discard();
		}
	}

	private void carveVoidCrater(ServerLevel level, int rad) {
		int cx = (int) Math.floor(this.getX());
		int cy = (int) Math.floor(this.getY());
		int cz = (int) Math.floor(this.getZ());
		int r2 = rad * rad;
		for (int dx = -rad; dx <= rad; dx++) {
			for (int dy = -rad; dy <= rad; dy++) {
				for (int dz = -rad; dz <= rad; dz++) {
					if (dx * dx + dy * dy + dz * dz > r2) continue;
					BlockPos p = new BlockPos(cx + dx, cy + dy, cz + dz);
					if (p.getY() <= level.getMinY() + 3) continue;
					BlockState st = level.getBlockState(p);
					if (st.isAir()) continue;
					float hard = st.getDestroySpeed(level, p);
					if (hard < 0.0f || st.is(Blocks.END_PORTAL_FRAME) || st.is(Blocks.NETHER_PORTAL)) continue;
					level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
				}
			}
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

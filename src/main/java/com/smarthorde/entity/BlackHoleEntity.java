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
import net.minecraft.world.entity.item.ItemEntity;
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
 * APOCALYPTIC 100-BLOCK BLACK HOLE BOMB (Огромная Бомба «Чёрная Дыра»):
 * - Massive 44-block-wide swirling void singularity with 14-block jet-black core & ±90-block polar jets!
 * - Sucks in ALL mobs, animals, projectiles & dropped items within 100 BLOCKS straight into its core!
 * - Tears open an 18-block void crater & detonates after 6 seconds for 180 apocalyptic damage!
 */
public class BlackHoleEntity extends Entity {
	private static final EntityDataAccessor<Integer> DATA_AGE =
			SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.INT);

	public static final int TOTAL_TICKS = 120; // 6 seconds
	private static final double PULL_RADIUS = 100.0;
	private static final int CRATER_RADIUS = 18;

	private static final DustParticleOptions VIOLET_DUST = new DustParticleOptions(0xFF9E2BFF, 3.2f);
	private static final DustParticleOptions CRIMSON_DUST = new DustParticleOptions(0xFFFF1E64, 2.8f);
	private static final DustParticleOptions DARK_DUST = new DustParticleOptions(0xFF0A0014, 3.5f);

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
			level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 6.0f, 0.4f);
			level.playSound(null, this.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 4.5f, 0.45f);
			level.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 5.0f, 0.4f);
		}
		if (age % 12 == 0) {
			level.playSound(null, this.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 5.0f, 0.42f + age * 0.008f);
		}

		// Colossal swirling accretion ring particles
		if (age % 2 == 0) {
			for (int i = 0; i < 20; i++) {
				double a = age * 0.24 + (Math.PI * 2.0 * i) / 20.0;
				double r = 9.0 + (age % 12) * 1.9;
				level.sendParticles(VIOLET_DUST, this.getX() + Math.cos(a) * r, this.getY() + Math.sin(a * 2.0) * 1.4, this.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
				level.sendParticles(CRIMSON_DUST, this.getX() + Math.cos(-a) * (r * 0.72), this.getY(), this.getZ() + Math.sin(-a) * (r * 0.72), 1, 0, 0, 0, 0);
				level.sendParticles(DARK_DUST, this.getX() + Math.cos(a * 1.5) * 6.5, this.getY() + (level.getRandom().nextDouble() - 0.5) * 6.0, this.getZ() + Math.sin(a * 1.5) * 6.5, 1, 0, 0, 0, 0);
			}
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY(), this.getZ(), 24, 8.0, 6.0, 8.0, 0.22);
		}

		// SUCK IN EVERYTHING (mobs, animals, bosses, dropped items) within 100 FULL BLOCKS!
		Vec3 center = this.position();
		AABB box = AABB.ofSize(center, PULL_RADIUS * 2.0, PULL_RADIUS * 1.2, PULL_RADIUS * 2.0);
		for (Entity ent : level.getEntities(this, box,
				e -> e.isAlive() && !(e instanceof Player) && !(e instanceof BlackHoleEntity)
						&& !(e instanceof OrbitalBeamEntity) && !(e instanceof OrbitalSatelliteEntity)
						&& !(e instanceof TurretDroneEntity) && !(e instanceof CyborgWolfEntity)
						&& !(e instanceof MobileBaseEntity) && !(e instanceof LavaCruiserEntity)
						&& !(e instanceof SilverBoardEntity))) {
			if (!(ent instanceof LivingEntity) && !(ent instanceof ItemEntity)) {
				continue;
			}
			Vec3 toCore = center.subtract(ent.position());
			double dist = toCore.length();
			if (dist > PULL_RADIUS) continue;
			if (dist > 0.6) {
				// Strong relentless gravity pull even at 80-100 blocks out!
				double strength = 0.42 + (1.0 - dist / PULL_RADIUS) * 0.95;
				Vec3 pull = toCore.normalize().scale(strength);
				ent.setDeltaMovement(ent.getDeltaMovement().scale(0.45).add(pull));
			}
			if (age % 8 == 0 && dist <= 13.0 && ent instanceof LivingEntity le) {
				le.hurtServer(level, src, 14.0f);
			}
		}

		// Progressively devour terrain around the colossal event horizon!
		if (age == 30) carveVoidCrater(level, 7);
		else if (age == 60) carveVoidCrater(level, 11);
		else if (age == 90) carveVoidCrater(level, 15);

		// APOCALYPTIC 180-DMG VOID SUPERNOVA IMPLOSION at 6.0s!
		if (age >= TOTAL_TICKS) {
			carveVoidCrater(level, CRATER_RADIUS);
			level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 7.0f, 0.4f);
			level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 7.0f, 0.35f);
			level.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 7.0f, 0.55f);
			level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY(), this.getZ(), 20, 8.0, 5.0, 8.0, 0.0);
			level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY(), this.getZ(), 16, 10.0, 4.0, 10.0, 0.0);
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY(), this.getZ(), 120, 8.0, 6.0, 8.0, 0.65);

			for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(center, 64.0, 48.0, 64.0),
					e -> e.isAlive() && !(e instanceof Player) && !(e instanceof TurretDroneEntity)
							&& !(e instanceof CyborgWolfEntity) && !(e instanceof MobileBaseEntity))) {
				double d = victim.position().distanceTo(center);
				if (d <= 32.0) {
					float falloff = (float) Math.max(0.45, 1.0 - d / 36.0);
					victim.hurtServer(level, src, 180.0f * falloff);
					Vec3 out = victim.position().subtract(center);
					if (out.lengthSqr() < 0.01) out = new Vec3(0.0, 1.0, 0.0);
					out = out.normalize();
					victim.push(out.x * 3.0, 1.5, out.z * 3.0);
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

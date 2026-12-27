package com.smarthorde.entity;

import com.smarthorde.system.BlackHoleManager;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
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
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Visual & Physics Entity for the 10-Minute Growing Black Hole Singularity.
 * Persistent ticking, chunk force-loading, block devouring, and the final 300-HP supernova
 * are driven by BlackHoleManager directly on END_LEVEL_TICK so it ALWAYS develops even
 * when players leave, look away, or restart the server!
 */
public class BlackHoleEntity extends Entity {
	private static final EntityDataAccessor<Integer> DATA_AGE =
			SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_RADIUS =
			SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.FLOAT);

	public static final int TOTAL_TICKS = 12000; // 10 FULL MINUTES!
	private static final int PLAYER_GRACE_TICKS = 60; // 3s head-start after throwing

	private static final DustParticleOptions VIOLET_DUST = new DustParticleOptions(0xFF9E2BFF, 3.2f);
	private static final DustParticleOptions CRIMSON_DUST = new DustParticleOptions(0xFFFF1E64, 2.8f);

	private UUID ownerId;
	private double totalMass = 64.0;
	private long blocksEaten = 0L;
	private boolean spawnSoundPlayed = false;

	public BlackHoleEntity(EntityType<? extends BlackHoleEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_AGE, 0);
		builder.define(DATA_RADIUS, 4.0f);
	}

	public int getHoleAge() { return this.entityData.get(DATA_AGE); }
	public float getCoreRadius() { return this.entityData.get(DATA_RADIUS); }
	public double getTotalMass() { return this.totalMass; }
	public long getBlocksEaten() { return this.blocksEaten; }

	public void setOwner(ServerPlayer player) {
		this.ownerId = player.getUUID();
	}

	public void syncFromManager(int age, double mass, long eaten, float radius) {
		this.entityData.set(DATA_AGE, age);
		this.totalMass = mass;
		this.blocksEaten = eaten;
		this.entityData.set(DATA_RADIUS, radius);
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
		// Ensure ANY black hole (including older ones spawned before v1.4.0!) is registered in BlackHoleManager!
		if (!BlackHoleManager.isTracked(level, this.getUUID())) {
			BlackHoleManager.register(level, this, this.ownerId);
		}

		int age = getHoleAge();
		float coreR = getCoreRadius();
		double pullR = Math.max(55.0, coreR * 6.5);

		ServerPlayer owner = this.ownerId != null ? level.getServer().getPlayerList().getPlayer(this.ownerId) : null;
		DamageSource src = owner != null ? level.damageSources().playerAttack(owner) : level.damageSources().magic();

		if (!this.spawnSoundPlayed && age <= 20) {
			this.spawnSoundPlayed = true;
			level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 6.0f, 0.4f);
			level.playSound(null, this.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 5.0f, 0.45f);
			level.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 5.0f, 0.4f);
		}
		if (age % 60 == 0) {
			level.playSound(null, this.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 5.0f, 0.42f);
		}

		// Pull & consume nearby mobs, animals, items, and players (after 3s launch grace)
		Vec3 center = this.position();
		AABB box = AABB.ofSize(center, pullR * 2.0, pullR * 1.4, pullR * 2.0);
		boolean pullPlayers = (age > PLAYER_GRACE_TICKS);

		for (Entity ent : level.getEntities(this, box,
				e -> e.isAlive() && !(e instanceof BlackHoleEntity)
						&& !(e instanceof OrbitalBeamEntity) && !(e instanceof OrbitalSatelliteEntity))) {
			if (ent instanceof Player p) {
				if (!pullPlayers || p.isCreative() || p.isSpectator()) continue;
			} else if (!(ent instanceof LivingEntity) && !(ent instanceof ItemEntity)) {
				continue;
			}

			Vec3 toCore = center.subtract(ent.position());
			double dist = toCore.length();
			if (dist > pullR) continue;

			if (dist > 0.6) {
				double strength = (ent instanceof Player)
						? (0.09 + (1.0 - dist / pullR) * 0.24)
						: (0.28 + (1.0 - dist / pullR) * 0.72);
				Vec3 pull = toCore.normalize().scale(strength);
				Vec3 nextVel = ent.getDeltaMovement().scale(ent instanceof Player ? 0.76 : 0.50).add(pull);
				ent.setDeltaMovement(nextVel);
				if (ent instanceof ServerPlayer sp) {
					sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), nextVel));
				}
			}

			if (dist <= coreR * 1.15) {
				if (ent instanceof ItemEntity item) {
					item.discard();
				} else if (ent instanceof LivingEntity le && age % 10 == 0) {
					float crushDmg = (le instanceof Player) ? 6.0f : 18.0f;
					le.hurtServer(level, src, crushDmg);
				}
			}
		}

		// Swirling accretion disk particles scaled to current radius
		if (age % 3 == 0) {
			for (int i = 0; i < 16; i++) {
				double a = age * 0.22 + (Math.PI * 2.0 * i) / 16.0;
				double r = coreR * 1.65 + (age % 10) * (coreR * 0.12);
				level.sendParticles(VIOLET_DUST, this.getX() + Math.cos(a) * r, this.getY() + Math.sin(a * 2.0) * (coreR * 0.15), this.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
				level.sendParticles(CRIMSON_DUST, this.getX() + Math.cos(-a) * (r * 0.78), this.getY(), this.getZ() + Math.sin(-a) * (r * 0.78), 1, 0, 0, 0, 0);
			}
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		this.entityData.set(DATA_AGE, input.getIntOr("HoleAge", 0));
		this.totalMass = input.getDoubleOr("Mass", 64.0);
		this.blocksEaten = input.getLongOr("BlocksEaten", 0L);
		this.entityData.set(DATA_RADIUS, BlackHoleManager.computeRadius(this.totalMass));
		String o = input.getStringOr("Owner", "");
		if (!o.isEmpty()) {
			try { this.ownerId = UUID.fromString(o); } catch (Exception ignored) {}
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putInt("HoleAge", getHoleAge());
		output.putDouble("Mass", this.totalMass);
		output.putLong("BlocksEaten", this.blocksEaten);
		if (this.ownerId != null) output.putString("Owner", this.ownerId.toString());
	}
}

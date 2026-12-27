package com.smarthorde.entity;

import com.smarthorde.registry.ModItems;
import com.smarthorde.registry.ModSounds;
import com.smarthorde.system.SymbioteSpecies;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Blazing 3D Falling Asteroid Meteor (3D-Метеорит):
 * - Spawns high in the sky, streaks diagonally downward for ~3.8s with meteor_whistle.ogg!
 * - Sculpted faceted obsidian-magma boulder with glowing cracks & directional plasma tail!
 * - Carves a controlled scorched crater (skipping chests, beds, obsidian, bedrock!) lined with
 *   obsidian/magma blocks & drops rare METEOR_SHARD (2-4) + guaranteed METEOR_CORE (1)!
 */
public class MeteorEntity extends Entity {
	private double vx = -0.35;
	private double vy = -1.05;
	private double vz = 0.25;
	private boolean whistlePlayed = false;
	private int ageTicks = 0;

	public MeteorEntity(EntityType<? extends MeteorEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	public void configureTrajectory(Vec3 vel) {
		this.vx = vel.x;
		this.vy = vel.y;
		this.vz = vel.z;
		this.setDeltaMovement(vel);
		float yaw = (float) (-Math.atan2(vel.x, vel.z) * (180.0 / Math.PI));
		double h = Math.hypot(vel.x, vel.z);
		float pitch = (float) (-Math.atan2(vel.y, h) * (180.0 / Math.PI));
		this.setYRot(yaw);
		this.setXRot(pitch);
	}

	@Override
	protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	public void tick() {
		super.tick();
		this.ageTicks++;
		if (!(this.level() instanceof ServerLevel sl)) {
			// Client smoothly moves along velocity for crisp frame interpolation
			this.setPos(this.getX() + this.getDeltaMovement().x, this.getY() + this.getDeltaMovement().y, this.getZ() + this.getDeltaMovement().z);
			return;
		}
		if (!this.whistlePlayed) {
			this.whistlePlayed = true;
			sl.playSound(null, this.blockPosition(), ModSounds.METEOR_WHISTLE, SoundSource.WEATHER, 4.5f, 1.0f);
		}
		this.setDeltaMovement(this.vx, this.vy, this.vz);
		double nx = this.getX() + this.vx;
		double ny = this.getY() + this.vy;
		double nz = this.getZ() + this.vz;
		this.setPos(nx, ny, nz);

		sl.sendParticles(ParticleTypes.FLAME, nx, ny, nz, 12, 0.9, 0.9, 0.9, 0.08);
		sl.sendParticles(ParticleTypes.LAVA, nx, ny, nz, 4, 0.6, 0.6, 0.6, 0.12);
		sl.sendParticles(ParticleTypes.LARGE_SMOKE, nx - vx * 2.0, ny - vy * 2.0, nz - vz * 2.0, 5, 0.8, 0.8, 0.8, 0.05);

		BlockPos check = BlockPos.containing(nx, ny - 1.2, nz);
		if (ny <= sl.getMinY() + 4 || this.ageTicks > 220 || (!sl.getBlockState(check).isAir() && sl.getBlockState(check).getFluidState().isEmpty())) {
			impact(sl, new Vec3(nx, ny, nz));
			this.discard();
		}
	}

	private void impact(ServerLevel sl, Vec3 c) {
		BlockPos bp = BlockPos.containing(c);
		sl.playSound(null, bp, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.WEATHER, 6.0f, 0.45f);
		sl.playSound(null, bp, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 5.0f, 0.65f);
		sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + 1.0, c.z, 12, 3.5, 2.5, 3.5, 0.0);
		sl.sendParticles(ParticleTypes.LAVA, c.x, c.y + 1.2, c.z, 55, 3.5, 2.0, 3.5, 0.45);
		sl.sendParticles(ParticleTypes.FLAME, c.x, c.y + 1.5, c.z, 80, 4.5, 2.5, 4.5, 0.35);

		// Controlled scorched impact crater (radius 5.5, protects chests/beds/obsidian/bedrock!)
		int r = 5;
		var rng = sl.getRandom();
		for (int dx = -r; dx <= r; dx++) {
			for (int dy = -r; dy <= r; dy++) {
				for (int dz = -r; dz <= r; dz++) {
					double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
					if (d > r + 0.35) continue;
					BlockPos p = bp.offset(dx, dy, dz);
					if (!sl.isLoaded(p) || p.getY() <= sl.getMinY() + 2) continue;
					BlockState st = sl.getBlockState(p);
					if (st.isAir() || sl.getBlockEntity(p) != null) continue;
					if (st.getDestroySpeed(sl, p) < 0.0f || st.is(Blocks.OBSIDIAN) || st.is(Blocks.BEDROCK) || st.is(Blocks.NETHERITE_BLOCK)) continue;
					if (d < r - 1.2) {
						sl.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
					} else if (dy <= 0 && rng.nextFloat() < 0.55f) {
						sl.setBlock(p, rng.nextFloat() < 0.45f ? Blocks.MAGMA_BLOCK.defaultBlockState() : Blocks.OBSIDIAN.defaultBlockState(), 2);
					} else if (dy == 0 && rng.nextFloat() < 0.25f) {
						sl.setBlock(p, Blocks.FIRE.defaultBlockState(), 2);
					}
				}
			}
		}

		// Shockwave damage & knockback!
		AABB blast = AABB.ofSize(c, 24.0, 18.0, 24.0);
		for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, blast, LivingEntity::isAlive)) {
			if (le instanceof Player pl && (pl.isCreative() || pl.isSpectator())) continue;
			double dist = le.position().distanceTo(c);
			if (dist > 12.0) continue;
			float dmg = (float) (32.0 * (1.0 - dist / 14.0));
			le.hurtServer(sl, sl.damageSources().explosion(this, null), Math.max(4.0f, dmg));
			le.setRemainingFireTicks(Math.max(le.getRemainingFireTicks(), 100));
			Vec3 out = le.position().subtract(c);
			if (out.lengthSqr() < 0.01) out = new Vec3(0, 1, 0);
			out = out.normalize();
			le.push(out.x * 1.4, 0.75, out.z * 1.4);
			if (le instanceof ServerPlayer sp) {
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), le.getDeltaMovement()));
			}
		}

		// Guaranteed Meteorite Loot right at crater center!
		int shards = 2 + rng.nextInt(3);
		ItemEntity shardDrop = new ItemEntity(sl, c.x, c.y + 1.0, c.z, new ItemStack(ModItems.METEOR_SHARD, shards));
		shardDrop.setUnlimitedLifetime();
		shardDrop.setPermanentlyInvulnerable(true);
		sl.addFreshEntity(shardDrop);

		ItemEntity coreDrop = new ItemEntity(sl, c.x + 0.5, c.y + 1.2, c.z, new ItemStack(ModItems.METEOR_CORE, 1));
		coreDrop.setUnlimitedLifetime();
		coreDrop.setPermanentlyInvulnerable(true);
		sl.addFreshEntity(coreDrop);

		// Spawn 1-2 alien Symbiotes directly out of the freshly carved Meteor crater!
		int symCount = 1 + (rng.nextFloat() < 0.55f ? 1 : 0);
		for (int i = 0; i < symCount; i++) {
			SymbioteEntity sym = com.smarthorde.registry.ModEntities.SYMBIOTE.create(sl, net.minecraft.world.entity.EntitySpawnReason.EVENT);
			if (sym != null) {
				int var = SymbioteSpecies.rollMeteorVariant(rng);
				sym.setVariant(var);
				double sx = c.x + (i == 0 ? -1.4 : 1.4);
				double sy = c.y + 1.2;
				double sz = c.z + (rng.nextDouble() - 0.5) * 2.0;
				sym.setPos(sx, sy, sz);
				sl.addFreshEntity(sym);
				sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(var), 1.6f), sx, sy + 0.3, sz, 14, 0.35, 0.35, 0.35, 0.08);
			}
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		this.vx = input.getDoubleOr("VX", -0.35);
		this.vy = input.getDoubleOr("VY", -1.05);
		this.vz = input.getDoubleOr("VZ", 0.25);
		this.ageTicks = input.getIntOr("Age", 0);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putDouble("VX", this.vx);
		output.putDouble("VY", this.vy);
		output.putDouble("VZ", this.vz);
		output.putInt("Age", this.ageTicks);
	}
}
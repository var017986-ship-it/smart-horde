package com.smarthorde.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Colossal 3D Swirling Hurricane Tornado (3D-Торнадо):
 * - 18-block-tall sculpted multi-tier S-bend vortex funnel with orbiting 3D debris chunks!
 * - Pulls mobs & players in a spiraling updraft up to 16 blocks away and hurls them sideways!
 * - Safely tears ONLY soft natural surface blocks (leaves, grass, snow, flowers, crops, sand, dirt)
 *   — never obliterates obsidian, stone-brick bases, chests, or bedrock!
 * - Roars continuously via client-managed tornado_wind.ogg AbstractTickableSoundInstance!
 */
public class TornadoEntity extends Entity {
	public static final int MAX_AGE = 1000; // 50 seconds

	private static final EntityDataAccessor<Integer> DATA_AGE =
			SynchedEntityData.defineId(TornadoEntity.class, EntityDataSerializers.INT);

	private double dirX = 0.08;
	private double dirZ = 0.05;

	public TornadoEntity(EntityType<? extends TornadoEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		double ang = level.getRandom().nextDouble() * Math.PI * 2.0;
		this.dirX = Math.cos(ang) * 0.11;
		this.dirZ = Math.sin(ang) * 0.11;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_AGE, 0);
	}

	public int getTornadoAge() { return this.entityData.get(DATA_AGE); }

	@Override
	public boolean hurtServer(ServerLevel level, net.minecraft.world.damagesource.DamageSource source, float amount) {
		return false; // Indestructible weather force!
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}
		int age = getTornadoAge() + 1;
		this.entityData.set(DATA_AGE, age);
		if (age >= MAX_AGE) {
			this.discard();
			return;
		}

		// Gently curve path across terrain
		double turn = (sl.getRandom().nextDouble() - 0.5) * 0.05;
		double cos = Math.cos(turn), sin = Math.sin(turn);
		double ndx = this.dirX * cos - this.dirZ * sin;
		double ndz = this.dirX * sin + this.dirZ * cos;
		this.dirX = ndx;
		this.dirZ = ndz;

		double nx = this.getX() + this.dirX;
		double nz = this.getZ() + this.dirZ;
		int gy = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(nx), Mth.floor(nz));
		this.setPos(nx, Mth.lerp(0.18, this.getY(), gy), nz);

		// Subtle debris swirl & dust cloud at base & rim
		if (age % 2 == 0) {
			sl.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.6, this.getZ(), 5, 2.2, 0.5, 2.2, 0.08);
			sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, this.getX(), this.getY() + 14.0, this.getZ(), 2, 4.5, 1.5, 4.5, 0.04);
			double ang = age * 0.5;
			sl.sendParticles(ParticleTypes.POOF, this.getX() + Math.cos(ang) * 3.0, this.getY() + 3.0 + (age % 12), this.getZ() + Math.sin(ang) * 3.0, 2, 0.5, 0.5, 0.5, 0.06);
		}

		// Spiral vortex suction & violent tangential updraft!
		Vec3 center = this.position();
		AABB box = AABB.ofSize(center.add(0, 8.0, 0), 34.0, 22.0, 34.0);
		for (Entity e : sl.getEntities(this, box, ent -> ent instanceof LivingEntity || ent instanceof ItemEntity)) {
			if (e instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
			Vec3 toCenter = new Vec3(center.x - e.getX(), 0.0, center.z - e.getZ());
			double dist = toCenter.length();
			if (dist > 16.5 || dist < 0.05) continue;

			double strength = (1.0 - dist / 16.5);
			Vec3 pull = toCenter.normalize().scale(0.08 + strength * 0.19);
			Vec3 spin = new Vec3(-toCenter.z, 0.0, toCenter.x).normalize().scale(0.16 + strength * 0.34);
			double lift = (e.getY() - center.y < 14.0) ? (0.04 + strength * 0.19) : -0.05;

			// Inner eye slingshot sideways at high altitude!
			Vec3 vel = e.getDeltaMovement().add(pull.x + spin.x, lift, pull.z + spin.z);
			if (e.getY() - center.y > 12.0 && dist < 4.5) {
				Vec3 out = toCenter.normalize().scale(-0.95);
				vel = new Vec3(out.x, 0.35, out.z);
			}
			e.setDeltaMovement(vel);
			e.fallDistance = 0.0f;
			if (e instanceof ServerPlayer sp) {
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), e.getDeltaMovement()));
			}
		}

		// Safe surface tearing: ONLY soft natural blocks (leaves, snow, flowers, grass, sand, crops)!
		if (age % 5 == 0) {
			var rng = sl.getRandom();
			int cx = Mth.floor(this.getX());
			int cy = Mth.floor(this.getY());
			int cz = Mth.floor(this.getZ());
			for (int i = 0; i < 6; i++) {
				int rx = cx + rng.nextInt(11) - 5;
				int rz = cz + rng.nextInt(11) - 5;
				int ry = cy + rng.nextInt(10) - 1;
				BlockPos p = new BlockPos(rx, ry, rz);
				if (!sl.isLoaded(p)) continue;
				BlockState st = sl.getBlockState(p);
				if (st.isAir() || sl.getBlockEntity(p) != null) continue;
				boolean soft = st.is(BlockTags.LEAVES)
						|| st.is(BlockTags.FLOWERS)
						|| st.is(BlockTags.CROPS)
						|| st.is(BlockTags.REPLACEABLE)
						|| st.is(Blocks.SNOW)
						|| st.is(Blocks.GRASS_BLOCK)
						|| st.is(Blocks.SAND)
						|| st.is(Blocks.SHORT_GRASS)
						|| st.is(Blocks.TALL_GRASS);
				if (soft) {
					sl.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
					sl.sendParticles(ParticleTypes.CLOUD, rx + 0.5, ry + 0.5, rz + 0.5, 2, 0.25, 0.25, 0.25, 0.05);
				}
			}
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		this.entityData.set(DATA_AGE, input.getIntOr("Age", 0));
		this.dirX = input.getDoubleOr("DirX", 0.08);
		this.dirZ = input.getDoubleOr("DirZ", 0.05);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putInt("Age", getTornadoAge());
		output.putDouble("DirX", this.dirX);
		output.putDouble("DirZ", this.dirZ);
	}
}
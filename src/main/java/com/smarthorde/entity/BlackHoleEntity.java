package com.smarthorde.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * APOCALYPTIC 10-MINUTE GROWING BLACK HOLE BOMB (Пожирающая Чёрная Дыра):
 * - Lives for 10 FULL MINUTES (12,000 ticks)!
 * - Devours EVERY block (stone, dirt, obsidian, water, lava — stops only at bedrock/portals)
 *   and EVERY entity (mobs, animals, bosses, items, AND PLAYERS — after a 3s launch grace!).
 * - GROWS WITH NO HARD CAP from every single block & entity it eats (cube-root mass scaling)!
 * - Pull radius expands dynamically as it feeds (starts at 45m, quickly surpasses 100+m!).
 * - At 10:00, detonates in a colossal 300-HP void supernova explosion!
 */
public class BlackHoleEntity extends Entity {
	private static final EntityDataAccessor<Integer> DATA_AGE =
			SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_RADIUS =
			SynchedEntityData.defineId(BlackHoleEntity.class, EntityDataSerializers.FLOAT);

	public static final int TOTAL_TICKS = 12000; // 10 FULL MINUTES!
	private static final int PLAYER_GRACE_TICKS = 60; // 3s head-start after throwing
	private static final int BLOCKS_PER_TICK = 72; // TPS-safe relentless eating (~1,440 blocks/sec!)

	private static final DustParticleOptions VIOLET_DUST = new DustParticleOptions(0xFF9E2BFF, 3.2f);
	private static final DustParticleOptions CRIMSON_DUST = new DustParticleOptions(0xFFFF1E64, 2.8f);

	private UUID ownerId;
	private double totalMass = 64.0; // seed mass -> starts ~4 blocks core radius
	private long blocksEaten = 0L;
	private final Set<Long> forcedChunks = new HashSet<>();
	private boolean chunksInitialized = false;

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

	public void setOwner(ServerPlayer player) {
		this.ownerId = player.getUUID();
	}

	private void updateRadiusFromMass() {
		// Uncapped cube-root growth: every block & mob eaten physically expands the singularity forever!
		float r = (float) Math.max(3.5, Math.cbrt(this.totalMass) * 0.92);
		this.entityData.set(DATA_RADIUS, r);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	private void updateForcedChunks(ServerLevel level, float coreR) {
		int chunkRad = Mth.clamp((int) Math.ceil((coreR * 1.35 + 16.0) / 16.0), 1, 4);
		int ccx = this.blockPosition().getX() >> 4;
		int ccz = this.blockPosition().getZ() >> 4;
		for (int dx = -chunkRad; dx <= chunkRad; dx++) {
			for (int dz = -chunkRad; dz <= chunkRad; dz++) {
				int cx = ccx + dx;
				int cz = ccz + dz;
				long packed = ChunkPos.pack(cx, cz);
				if (this.forcedChunks.add(packed)) {
					level.setChunkForced(cx, cz, true);
				}
			}
		}
		this.chunksInitialized = true;
	}

	private void releaseForcedChunks(ServerLevel level) {
		for (long packed : this.forcedChunks) {
			level.setChunkForced(ChunkPos.getX(packed), ChunkPos.getZ(packed), false);
		}
		this.forcedChunks.clear();
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level)) {
			return;
		}
		int age = getHoleAge() + 1;
		this.entityData.set(DATA_AGE, age);

		float coreR = getCoreRadius();
		if (!this.chunksInitialized || age % 40 == 0) {
			updateForcedChunks(level, coreR);
		}
		// Steady ambient spacetime growth even over caves/air/ocean!
		this.totalMass += 0.8;
		double pullR = Math.max(55.0, coreR * 6.5);

		ServerPlayer owner = this.ownerId != null ? level.getServer().getPlayerList().getPlayer(this.ownerId) : null;
		DamageSource src = owner != null ? level.damageSources().playerAttack(owner) : level.damageSources().magic();

		if (age == 1) {
			level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 6.0f, 0.4f);
			level.playSound(null, this.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 5.0f, 0.45f);
			level.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 5.0f, 0.4f);
		}
		if (age % 60 == 0) {
			level.playSound(null, this.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 5.0f, 0.42f);
		}

		// 1. DEVOUR BLOCKS EVERY TICK (uncapped, reaches all the way down to bedrock!)
		devourBlocksAroundCore(level, coreR);
		updateRadiusFromMass();
		coreR = getCoreRadius();

		// 2. PULL & CONSUME EVERYTHING — Mobs, Animals, Bosses, Items, AND PLAYERS!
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

			// Consume items & crush entities entering the event horizon!
			if (dist <= coreR * 1.15) {
				if (ent instanceof ItemEntity item) {
					this.totalMass += Math.max(1, item.getItem().getCount()) * 2.0;
					item.discard();
				} else if (ent instanceof LivingEntity le && age % 10 == 0) {
					float crushDmg = (le instanceof Player) ? 6.0f : 18.0f;
					le.hurtServer(level, src, crushDmg);
					this.totalMass += 4.5;
					if (!le.isAlive()) {
						this.totalMass += 45.0; // bonus mass from swallowing a whole creature!
					}
				}
			}
		}

		// 3. Swirling accretion disk particles scaled to current radius
		if (age % 3 == 0) {
			for (int i = 0; i < 16; i++) {
				double a = age * 0.22 + (Math.PI * 2.0 * i) / 16.0;
				double r = coreR * 1.65 + (age % 10) * (coreR * 0.12);
				level.sendParticles(VIOLET_DUST, this.getX() + Math.cos(a) * r, this.getY() + Math.sin(a * 2.0) * (coreR * 0.15), this.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
				level.sendParticles(CRIMSON_DUST, this.getX() + Math.cos(-a) * (r * 0.78), this.getY(), this.getZ() + Math.sin(-a) * (r * 0.78), 1, 0, 0, 0, 0);
			}
		}

		// 4. Live countdown & growth HUD every 2 seconds for nearby players
		if (age % 40 == 0) {
			int leftSec = Math.max(0, (TOTAL_TICKS - age) / 20);
			String timeStr = String.format("%02d:%02d", leftSec / 60, leftSec % 60);
			String msg = String.format("§5§l[ЧЁРНАЯ ДЫРА] §f%s §7| Ядро: §d%.1f бл. §7| Тяга: §c%.0f бл. §7| Съедено: §e%d бл.",
					timeStr, coreR, pullR, this.blocksEaten);
			for (ServerPlayer sp : level.players()) {
				if (sp.position().distanceToSqr(center) < Math.max(120.0, pullR + 40.0) * Math.max(120.0, pullR + 40.0)) {
					sp.sendOverlayMessage(Component.literal(msg));
				}
			}
		}

		// 5. FINAL APOCALYPTIC 300-HP SUPERNOVA DETONATION at 10:00!
		if (age >= TOTAL_TICKS) {
			detonateFinalSupernova(level, src, coreR);
		}
	}

	private void devourBlocksAroundCore(ServerLevel level, float coreR) {
		var rng = level.getRandom();
		int cx = (int) Math.floor(this.getX());
		int cy = (int) Math.floor(this.getY());
		int cz = (int) Math.floor(this.getZ());
		double eatOuter = coreR * 1.18 + 1.5;

		int maxEat = Math.min(160, BLOCKS_PER_TICK + (int) (coreR * 2.0));
		int eatenThisTick = 0;
		// Bias sampling toward the growing outer shell & ground/side hemisphere so eating never stalls in hollow air!
		for (int attempt = 0; attempt < 420 && eatenThisTick < maxEat; attempt++) {
			double theta = rng.nextDouble() * Math.PI * 2.0;
			double cosPhi = rng.nextDouble() < 0.65 ? (-1.0 + rng.nextDouble() * 1.35) : (rng.nextDouble() * 2.0 - 1.0);
			double sinPhi = Math.sqrt(Math.max(0.0, 1.0 - cosPhi * cosPhi));
			double dist = (rng.nextDouble() < 0.80 ? (0.76 + rng.nextDouble() * 0.34) : Math.cbrt(rng.nextDouble())) * eatOuter;

			int bx = cx + (int) Math.round(sinPhi * Math.cos(theta) * dist);
			int by = cy + (int) Math.round(cosPhi * dist);
			int bz = cz + (int) Math.round(sinPhi * Math.sin(theta) * dist);

			if (by <= level.getMinY() + 1 || by >= level.getMaxY() - 2) continue;
			BlockPos p = new BlockPos(bx, by, bz);
			if (!level.isLoaded(p)) continue;

			BlockState st = level.getBlockState(p);
			if (st.isAir()) continue;
			float hard = st.getDestroySpeed(level, p);
			// Eats literally EVERYTHING (dirt, stone, wood, obsidian, water, lava) except bedrock & portal frames!
			if (hard < 0.0f || st.is(Blocks.END_PORTAL_FRAME) || st.is(Blocks.END_PORTAL) || st.is(Blocks.NETHER_PORTAL)) {
				continue;
			}
			level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
			this.totalMass += 1.25;
			this.blocksEaten++;
			eatenThisTick++;
		}
	}

	private void detonateFinalSupernova(ServerLevel level, DamageSource src, float coreR) {
		double blastR = Math.max(48.0, coreR * 3.0);
		Vec3 center = this.position();

		level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 8.0f, 0.35f);
		level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 8.0f, 0.3f);
		level.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 8.0f, 0.5f);
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y, center.z, 30, 12.0, 8.0, 12.0, 0.0);
		level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, center.x, center.y, center.z, 24, 14.0, 6.0, 14.0, 0.0);
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, center.x, center.y, center.z, 180, 10.0, 8.0, 10.0, 0.85);

		Component announce = Component.literal("§4§l[СВЕРХНОВАЯ ЧЁРНОЙ ДЫРЫ!] §cВзрыв на §f300 HP! §7(Поглощено: §e" + this.blocksEaten + " §7блоков!)");
		for (ServerPlayer sp : level.players()) {
			sp.sendSystemMessage(announce);
		}

		// 300 HP catastrophic blast to ALL living entities (including players!) inside blastR!
		AABB blastBox = AABB.ofSize(center, blastR * 2.0, blastR * 2.0, blastR * 2.0);
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, blastBox, LivingEntity::isAlive)) {
			double d = victim.position().distanceTo(center);
			if (d > blastR) continue;
			if (victim instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
			float falloff = (float) Math.max(0.5, 1.0 - d / (blastR * 1.15));
			victim.hurtServer(level, src, 300.0f * falloff);
			Vec3 out = victim.position().subtract(center);
			if (out.lengthSqr() < 0.01) out = new Vec3(0.0, 1.0, 0.0);
			out = out.normalize();
			Vec3 push = new Vec3(out.x * 3.8, 1.8, out.z * 3.8);
			victim.push(push.x, push.y, push.z);
			if (victim instanceof ServerPlayer sp) {
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), victim.getDeltaMovement()));
			}
		}
		releaseForcedChunks(level);
		this.discard();
	}

	@Override
	public void remove(RemovalReason reason) {
		super.remove(reason);
		if (reason.shouldDestroy() && this.level() instanceof ServerLevel sl) {
			releaseForcedChunks(sl);
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		this.entityData.set(DATA_AGE, input.getIntOr("HoleAge", 0));
		this.totalMass = input.getDoubleOr("Mass", 64.0);
		this.blocksEaten = input.getLongOr("BlocksEaten", 0L);
		updateRadiusFromMass();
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

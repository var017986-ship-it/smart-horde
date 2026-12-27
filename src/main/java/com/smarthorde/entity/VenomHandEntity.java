package com.smarthorde.entity;

import com.smarthorde.entity.boss.AncientBuilderEntity;
import com.smarthorde.entity.boss.KrakenEntity;
import com.smarthorde.entity.boss.SilverSurferEntity;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModSounds;
import com.smarthorde.system.SymbioteHostManager;
import com.smarthorde.system.SymbiotePlayerManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.UUID;

/**
 * Giant 3D Black Venom Grab Hand entity usable by BOTH Players (normal X/RMB, Shift+X/RMB)
 * AND AI (Black Berserk Player, hosted Black SymbioteEntity, Black Symbiote-possessed mobs).
 *
 * Modes:
 *   0 = CRUSH (~56t): Rockets out up to 14 blks, lifts & crushes victim 4x (8 armor-piercing DMG/pulse),
 *                     then slams them straight into the ground (10 DMG + shockwave ring!).
 *   1 = SPIN_THROW (~48t): Grabs victim, whips them in 2.5 accelerating 360-deg orbits (radius 2.8->4.8,
 *                          height 1.4->3.8) with 3D whip ribbon, then hurls them ~35-45 blks away!
 *                          Landing/colliding deals 14 DMG + 8 AoE shockwave damage to nearby foes!
 */
public class VenomHandEntity extends Entity {
	public static final int MODE_CRUSH = 0;
	public static final int MODE_SPIN_THROW = 1;

	public static final int PHASE_REACH = 0;
	public static final int PHASE_HOLD = 1;
	public static final int PHASE_FINISH = 2;

	public static final int CRUSH_REACH_END = 7;
	public static final int CRUSH_HOLD_END = 46;
	public static final int CRUSH_TOTAL = 56;

	public static final int SPIN_REACH_END = 6;
	public static final int SPIN_HOLD_END = 34;
	public static final int SPIN_TOTAL = 48;

	public static final int DRY_REACH_END = 6;
	public static final int DRY_CLENCH_END = 12;
	public static final int DRY_TOTAL = 18;

	public static final double MAX_RANGE = 14.0;

	private static final DustParticleOptions BLACK_SLIME = new DustParticleOptions(0xFF101828, 1.85f);
	private static final DustParticleOptions CYAN_SPARK = new DustParticleOptions(0xFF4CE8FF, 1.35f);

	private static final EntityDataAccessor<Integer> DATA_CASTER_ID =
			SynchedEntityData.defineId(VenomHandEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_TARGET_ID =
			SynchedEntityData.defineId(VenomHandEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_MODE =
			SynchedEntityData.defineId(VenomHandEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_AGE =
			SynchedEntityData.defineId(VenomHandEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_PHASE =
			SynchedEntityData.defineId(VenomHandEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_AIM_X =
			SynchedEntityData.defineId(VenomHandEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_AIM_Y =
			SynchedEntityData.defineId(VenomHandEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_AIM_Z =
			SynchedEntityData.defineId(VenomHandEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_IMPACT_X =
			SynchedEntityData.defineId(VenomHandEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_IMPACT_Y =
			SynchedEntityData.defineId(VenomHandEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_IMPACT_Z =
			SynchedEntityData.defineId(VenomHandEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_SCALE =
			SynchedEntityData.defineId(VenomHandEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> DATA_DRY =
			SynchedEntityData.defineId(VenomHandEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_PULSE_AGE =
			SynchedEntityData.defineId(VenomHandEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_BASE_ANGLE =
			SynchedEntityData.defineId(VenomHandEntity.class, EntityDataSerializers.FLOAT);

	private record HeldEntry(UUID handUuid, UUID targetUuid, ResourceKey<Level> dimension, boolean origNoGravity) {}
	private record HurledVictim(UUID victimUuid, UUID casterUuid, ResourceKey<Level> dimension, int casterVariant, int age) {}

	private static final Map<UUID, HeldEntry> ACTIVE_BY_CASTER = new HashMap<>();
	private static final List<HurledVictim> HURLED_VICTIMS = new ArrayList<>();

	private UUID casterUuid;
	private UUID targetUuid;
	private int casterVariant = SymbiotePlayerManager.VAR_BLACK;
	private boolean targetGrabbed = false;
	private boolean prevNoGravity = false;
	private boolean released = false;
	private boolean aiCaster = false;

	public VenomHandEntity(EntityType<? extends VenomHandEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_CASTER_ID, -1);
		builder.define(DATA_TARGET_ID, -1);
		builder.define(DATA_MODE, MODE_CRUSH);
		builder.define(DATA_AGE, 0);
		builder.define(DATA_PHASE, PHASE_REACH);
		builder.define(DATA_AIM_X, 0.0f);
		builder.define(DATA_AIM_Y, 0.0f);
		builder.define(DATA_AIM_Z, 1.0f);
		builder.define(DATA_IMPACT_X, 0.0f);
		builder.define(DATA_IMPACT_Y, 0.0f);
		builder.define(DATA_IMPACT_Z, 0.0f);
		builder.define(DATA_SCALE, 1.0f);
		builder.define(DATA_DRY, false);
		builder.define(DATA_PULSE_AGE, -1);
		builder.define(DATA_BASE_ANGLE, 0.0f);
	}

	public int getCasterId() { return this.entityData.get(DATA_CASTER_ID); }
	public int getTargetId() { return this.entityData.get(DATA_TARGET_ID); }
	public int getMode() { return this.entityData.get(DATA_MODE); }
	public int getHandAge() { return this.entityData.get(DATA_AGE); }
	public int getPhase() { return this.entityData.get(DATA_PHASE); }
	public Vec3 getAimDir() { return new Vec3(this.entityData.get(DATA_AIM_X), this.entityData.get(DATA_AIM_Y), this.entityData.get(DATA_AIM_Z)); }
	public Vec3 getImpactPos() { return new Vec3(this.entityData.get(DATA_IMPACT_X), this.entityData.get(DATA_IMPACT_Y), this.entityData.get(DATA_IMPACT_Z)); }
	public float getHandScale() { return this.entityData.get(DATA_SCALE); }
	public boolean isDry() { return this.entityData.get(DATA_DRY); }
	public int getPulseAge() { return this.entityData.get(DATA_PULSE_AGE); }
	public float getBaseAngle() { return this.entityData.get(DATA_BASE_ANGLE); }

	public static void clearAll() {
		ACTIVE_BY_CASTER.clear();
		HURLED_VICTIMS.clear();
	}

	public static boolean hasActiveHand(UUID casterId) {
		return casterId != null && ACTIVE_BY_CASTER.containsKey(casterId);
	}

	public static boolean hasActiveHand(ServerLevel sl, LivingEntity caster) {
		HeldEntry entry = ACTIVE_BY_CASTER.get(caster.getUUID());
		if (entry == null) return false;
		if (!entry.dimension().equals(sl.dimension())) return false;
		Entity existing = sl.getEntity(entry.handUuid());
		if (existing == null || existing.isRemoved() || !existing.isAlive()) {
			restoreOrphanGravity(sl, entry);
			ACTIVE_BY_CASTER.remove(caster.getUUID());
			return false;
		}
		return true;
	}

	/**
	 * Combo finisher: if caster's active VenomHand is holding a non-boss target in PHASE_HOLD (MODE_CRUSH),
	 * release & discard the hand cleanly (restoring noGravity) and spawn the 3D Devour Maw on the victim!
	 */
	public static boolean tryDevourHeld(ServerLevel sl, LivingEntity caster) {
		if (sl == null || caster == null || !caster.isAlive()) return false;
		HeldEntry entry = ACTIVE_BY_CASTER.get(caster.getUUID());
		if (entry == null || !entry.dimension().equals(sl.dimension())) return false;
		Entity handEnt = sl.getEntity(entry.handUuid());
		if (!(handEnt instanceof VenomHandEntity hand) || hand.isRemoved() || !hand.isAlive()) {
			restoreOrphanGravity(sl, entry);
			ACTIVE_BY_CASTER.remove(caster.getUUID());
			return false;
		}
		if (hand.isDry() || hand.getMode() != MODE_CRUSH || hand.getPhase() != PHASE_HOLD) {
			return false;
		}
		LivingEntity target = hand.resolveTarget(sl);
		if (target == null || !target.isAlive() || target.isRemoved() || target.level() != sl) {
			return false;
		}
		if (SymbioteLimbEntity.isBossExcluded(target)) {
			return false;
		}
		Vec3 mawPos = target.getEyePosition();
		int var = hand.casterVariant >= 0 ? hand.casterVariant : SymbiotePlayerManager.VAR_BLACK;
		hand.releaseAndDiscard(sl);
		SymbioteLimbEntity.spawn(sl, caster, var, SymbioteLimbEntity.KIND_DEVOUR_MAW, mawPos, target, 22, 1.25f);
		return true;
	}

	private static void restoreOrphanGravity(ServerLevel sl, HeldEntry entry) {
		if (entry.targetUuid() == null) return;
		Entity t = sl.getEntity(entry.targetUuid());
		if (t instanceof LivingEntity le && le.isAlive()) {
			le.setNoGravity(entry.origNoGravity());
			le.fallDistance = 0.0f;
		}
	}

	public static boolean canGrab(LivingEntity caster, LivingEntity target, int casterVariant) {
		if (target == caster || !target.isAlive()) return false;
		if (target instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
		// Never grab major vehicles, drones, turrets, mounts, or giant bosses
		if (target instanceof LimbMechEntity || target instanceof CustomVehicleEntity || target instanceof MobileBaseEntity
				|| target instanceof LavaCruiserEntity || target instanceof AutoTurretEntity || target instanceof TurretDroneEntity
				|| target instanceof CyborgWolfEntity || target instanceof SilverBoardEntity
				|| target instanceof KrakenEntity || target instanceof AncientBuilderEntity
				|| target instanceof SilverSurferEntity || target instanceof WarCommanderEntity) {
			return false;
		}
		if (target.getVehicle() instanceof LimbMechEntity || target.getVehicle() instanceof CustomVehicleEntity
				|| target.getVehicle() instanceof MobileBaseEntity || target.getVehicle() instanceof LavaCruiserEntity) {
			return false;
		}
		// Never grab same-color Symbiote allies
		if (target instanceof SymbioteEntity sym && sym.getVariant() == casterVariant) return false;
		if (SymbioteHostManager.getHostVariant(target) == casterVariant) return false;
		return true;
	}

	public static LivingEntity findBestTarget(ServerLevel sl, LivingEntity caster, Vec3 aimDir, double maxRange, int casterVariant) {
		Vec3 eye = caster.getEyePosition();
		Vec3 dir = aimDir.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : aimDir.normalize();
		AABB box = AABB.ofSize(eye.add(dir.scale(maxRange * 0.5)), maxRange + 5.0, 9.0, maxRange + 5.0);
		LivingEntity best = null;
		double bestScore = Double.MAX_VALUE;
		for (LivingEntity cand : sl.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
			if (!canGrab(caster, cand, casterVariant)) continue;
			Vec3 to = cand.position().add(0.0, cand.getBbHeight() * 0.5, 0.0).subtract(eye);
			double dist = to.length();
			if (dist > maxRange || dist < 0.4) continue;
			double dot = to.normalize().dot(dir);
			if (dot < 0.40) continue;
			double score = dist * (1.28 - dot * 0.45);
			if (score < bestScore) {
				bestScore = score;
				best = cand;
			}
		}
		return best;
	}

	/**
	 * Spawns a colossal 3D Venom Hand from caster toward forcedTarget (or best target in aim cone).
	 * Returns null if caster already has an active hand or spawning failed.
	 */
	public static VenomHandEntity spawn(ServerLevel sl, LivingEntity caster, LivingEntity forcedTarget,
										Vec3 aimDir, int mode, int casterVariant, float scale, boolean isAiCaster) {
		if (!caster.isAlive() || hasActiveHand(sl, caster)) return null;
		VenomHandEntity hand = ModEntities.VENOM_HAND.create(sl, EntitySpawnReason.EVENT);
		if (hand == null) return null;

		Vec3 dir = aimDir.lengthSqr() < 1.0E-4 ? caster.getLookAngle() : aimDir;
		dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : dir.normalize();

		LivingEntity target = (forcedTarget != null && canGrab(caster, forcedTarget, casterVariant))
				? forcedTarget
				: findBestTarget(sl, caster, dir, MAX_RANGE, casterVariant);

		Vec3 launchDir = dir;
		if (target != null && isAiCaster && mode == MODE_SPIN_THROW) {
			launchDir = pickAiThrowDir(sl, caster, target, casterVariant, dir);
		}

		hand.casterUuid = caster.getUUID();
		hand.casterVariant = casterVariant;
		hand.aiCaster = isAiCaster;
		hand.entityData.set(DATA_CASTER_ID, caster.getId());
		hand.entityData.set(DATA_MODE, mode);
		hand.entityData.set(DATA_SCALE, Mth.clamp(scale, 0.65f, 1.45f));
		hand.entityData.set(DATA_AIM_X, (float) launchDir.x);
		hand.entityData.set(DATA_AIM_Y, (float) launchDir.y);
		hand.entityData.set(DATA_AIM_Z, (float) launchDir.z);

		if (target != null) {
			hand.targetUuid = target.getUUID();
			hand.prevNoGravity = target.isNoGravity();
			hand.entityData.set(DATA_TARGET_ID, target.getId());
			hand.entityData.set(DATA_DRY, false);
			Vec3 rel = target.position().subtract(caster.position());
			float baseAng = (float) Math.atan2(rel.z, rel.x);
			hand.entityData.set(DATA_BASE_ANGLE, baseAng);
		} else {
			hand.entityData.set(DATA_TARGET_ID, -1);
			hand.entityData.set(DATA_DRY, true);
			hand.entityData.set(DATA_BASE_ANGLE, (float) Math.atan2(dir.z, dir.x));
		}

		hand.setPos(caster.getX(), caster.getY() + caster.getBbHeight() * 0.65, caster.getZ());
		sl.addFreshEntity(hand);

		ACTIVE_BY_CASTER.put(caster.getUUID(), new HeldEntry(
				hand.getUUID(),
				hand.targetUuid,
				sl.dimension(),
				hand.prevNoGravity
		));

		sl.playSound(null, caster.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.7f, 0.48f);
		sl.playSound(null, caster.blockPosition(), ModSounds.MIMIC_LUNGE, SoundSource.PLAYERS, 1.35f, 0.62f);
		sl.playSound(null, caster.blockPosition(), SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 1.0f, 0.72f);
		sl.sendParticles(BLACK_SLIME, caster.getX(), caster.getY() + caster.getBbHeight() * 0.7, caster.getZ(), 18, 0.45, 0.4, 0.45, 0.14);
		sl.sendParticles(CYAN_SPARK, caster.getX(), caster.getY() + caster.getBbHeight() * 0.7, caster.getZ(), 8, 0.35, 0.35, 0.35, 0.12);
		return hand;
	}

	private static Vec3 pickAiThrowDir(ServerLevel sl, LivingEntity caster, LivingEntity target, int casterVariant, Vec3 fallback) {
		// 1. Prefer bowling the victim straight into another nearby enemy!
		LivingEntity bestCluster = null;
		int bestNeighbors = -1;
		double bestDist = Double.MAX_VALUE;
		for (LivingEntity other : sl.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(22.0), LivingEntity::isAlive)) {
			if (other == caster || other == target || !canGrab(caster, other, casterVariant)) continue;
			int n = 0;
			for (LivingEntity near : sl.getEntitiesOfClass(LivingEntity.class, other.getBoundingBox().inflate(4.5), LivingEntity::isAlive)) {
				if (near != caster && near != target && canGrab(caster, near, casterVariant)) n++;
			}
			double d = other.distanceToSqr(caster);
			if (n > bestNeighbors || (n == bestNeighbors && d < bestDist)) {
				bestNeighbors = n;
				bestDist = d;
				bestCluster = other;
			}
		}
		if (bestCluster != null && bestNeighbors >= 1) {
			Vec3 to = bestCluster.position().subtract(caster.position());
			Vec3 h = new Vec3(to.x, 0.0, to.z);
			if (h.lengthSqr() > 0.1) return h.normalize();
		}

		// 2. Otherwise check 8 directions 12 blks away for a steep cliff drop!
		int casterY = Mth.floor(caster.getY());
		int lowestY = casterY;
		Vec3 cliffDir = null;
		for (int i = 0; i < 8; i++) {
			double a = i * (Math.PI / 4.0);
			int tx = Mth.floor(caster.getX() + Math.cos(a) * 12.0);
			int tz = Mth.floor(caster.getZ() + Math.sin(a) * 12.0);
			if (!sl.isLoaded(new BlockPos(tx, casterY, tz))) continue;
			int surfY = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz);
			if (surfY < lowestY - 3) {
				lowestY = surfY;
				cliffDir = new Vec3(Math.cos(a), 0.0, Math.sin(a));
			}
		}
		if (cliffDir != null) return cliffDir;

		Vec3 away = target.position().subtract(caster.position());
		Vec3 h = new Vec3(away.x, 0.0, away.z);
		return h.lengthSqr() > 0.05 ? h.normalize() : fallback;
	}

	/**
	 * Ticked every server tick from SymbiotePlayerManager.tick(sl).
	 * 1) Cleans up any orphaned active hands so NO entity can ever stay stuck with noGravity.
	 * 2) Tracks hurled victims' comet trail & heavy impact crater + AoE damage!
	 */
	public static void tickHurled(ServerLevel sl) {
		ResourceKey<Level> dim = sl.dimension();
		if (!ACTIVE_BY_CASTER.isEmpty()) {
			Iterator<Map.Entry<UUID, HeldEntry>> hit = ACTIVE_BY_CASTER.entrySet().iterator();
			while (hit.hasNext()) {
				HeldEntry e = hit.next().getValue();
				if (!e.dimension().equals(dim)) continue;
				Entity hand = sl.getEntity(e.handUuid());
				if (hand == null || hand.isRemoved() || !hand.isAlive()) {
					restoreOrphanGravity(sl, e);
					hit.remove();
				}
			}
		}
		if (HURLED_VICTIMS.isEmpty()) return;

		ListIterator<HurledVictim> it = HURLED_VICTIMS.listIterator();
		while (it.hasNext()) {
			HurledVictim hv = it.next();
			if (!hv.dimension().equals(dim)) continue;
			Entity e = sl.getEntity(hv.victimUuid());
			if (!(e instanceof LivingEntity victim) || !victim.isAlive()) {
				it.remove();
				continue;
			}
			int age = hv.age() + 1;
			sl.sendParticles(BLACK_SLIME, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(), 2, 0.25, 0.25, 0.25, 0.04);
			sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(), 2, 0.2, 0.2, 0.2, 0.02);
			if (age % 2 == 0) {
				sl.sendParticles(CYAN_SPARK, victim.getX(), victim.getY() + 0.5, victim.getZ(), 2, 0.2, 0.2, 0.2, 0.08);
			}

			boolean hitMob = age > 3 && !sl.getEntitiesOfClass(LivingEntity.class, victim.getBoundingBox().inflate(0.85),
					other -> other != victim && other.isAlive()
							&& (hv.casterUuid() == null || !other.getUUID().equals(hv.casterUuid()))).isEmpty();
			boolean hitSolid = age > 5 && (victim.onGround() || victim.horizontalCollision || victim.verticalCollision);

			if (hitMob || hitSolid || age >= 85) {
				it.remove();
				double ix = victim.getX(), iy = victim.getY() + 0.35, iz = victim.getZ();
				Entity casterEnt = hv.casterUuid() != null ? sl.getEntity(hv.casterUuid()) : null;
				DamageSource impactSrc = (casterEnt instanceof ServerPlayer sp)
						? sl.damageSources().playerAttack(sp)
						: (casterEnt instanceof LivingEntity le ? sl.damageSources().mobAttack(le) : sl.damageSources().magic());

				victim.fallDistance = 0.0f;
				victim.hurtServer(sl, impactSrc, 14.0f);
				if (!victim.isAlive() && hv.casterVariant() != SymbiotePlayerManager.VAR_WHITE) {
					SymbioteEntity.GLOBAL_INFECTION_KILLS++;
				}

				// AoE shockwave impact hitting surrounding enemies (4.0 blks, 8.0 DMG + knockback!)
				for (LivingEntity near : sl.getEntitiesOfClass(LivingEntity.class, victim.getBoundingBox().inflate(4.0), LivingEntity::isAlive)) {
					if (near == victim) continue;
					if (hv.casterUuid() != null && near.getUUID().equals(hv.casterUuid())) continue;
					if (casterEnt instanceof LivingEntity cle && !canGrab(cle, near, hv.casterVariant())) continue;
					near.hurtServer(sl, impactSrc, 8.0f);
					Vec3 out = near.position().subtract(ix, near.getY(), iz);
					Vec3 h = new Vec3(out.x, 0.0, out.z);
					h = h.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : h.normalize();
					Vec3 kb = h.scale(1.25).add(0.0, 0.52, 0.0);
					near.setDeltaMovement(kb);
					if (near instanceof ServerPlayer sp) {
						sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), kb));
					}
					if (!near.isAlive() && hv.casterVariant() != SymbiotePlayerManager.VAR_WHITE) {
						SymbioteEntity.GLOBAL_INFECTION_KILLS++;
					}
				}

				sl.playSound(null, victim.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2.2f, 0.62f);
				sl.playSound(null, victim.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.HOSTILE, 2.4f, 0.52f);
				sl.playSound(null, victim.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 2.0f, 0.45f);
				sl.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, ix, iy, iz, 2, 0.6, 0.3, 0.6, 0.0);
				sl.sendParticles(ParticleTypes.SCULK_SOUL, ix, iy, iz, 18, 1.4, 0.5, 1.4, 0.14);
				spawnGroundRingParticles(sl, ix, victim.getY() + 0.15, iz, 3.8, 22);
			} else {
				it.set(new HurledVictim(hv.victimUuid(), hv.casterUuid(), hv.dimension(), hv.casterVariant(), age));
			}
		}
	}

	private static void spawnGroundRingParticles(ServerLevel sl, double x, double y, double z, double r, int count) {
		for (int i = 0; i < count; i++) {
			double a = (Math.PI * 2.0 * i) / count;
			double px = x + Math.cos(a) * r;
			double pz = z + Math.sin(a) * r;
			sl.sendParticles(BLACK_SLIME, px, y, pz, 2, 0.15, 0.08, 0.15, 0.06);
			if (i % 2 == 0) {
				sl.sendParticles(CYAN_SPARK, px, y + 0.15, pz, 1, 0.1, 0.1, 0.1, 0.12);
			}
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel sl)) return;

		int age = getHandAge() + 1;
		this.entityData.set(DATA_AGE, age);

		LivingEntity caster = resolveCaster(sl);
		if (caster == null || !caster.isAlive() || caster.isRemoved() || caster.level() != sl) {
			releaseAndDiscard(sl);
			return;
		}
		// Keep anchor pinned to caster so clients always track the hand reliably
		this.setPos(caster.getX(), caster.getY() + caster.getBbHeight() * 0.65, caster.getZ());

		if (isDry()) {
			tickDry(sl, age);
			return;
		}

		LivingEntity target = resolveTarget(sl);
		if (age < (getMode() == MODE_CRUSH ? CRUSH_HOLD_END : SPIN_HOLD_END)
				&& (target == null || !target.isAlive() || target.isRemoved() || target.level() != sl
				|| (age <= 8 && target.distanceToSqr(caster) > 22.0 * 22.0))) {
			releaseTarget(sl, target);
			this.entityData.set(DATA_DRY, true);
			this.entityData.set(DATA_PHASE, PHASE_FINISH);
			if (age > DRY_TOTAL - 4) {
				releaseAndDiscard(sl);
			}
			return;
		}

		if (getMode() == MODE_SPIN_THROW) {
			tickSpinThrow(sl, caster, target, age);
		} else {
			tickCrush(sl, caster, target, age);
		}
	}

	private void tickDry(ServerLevel sl, int age) {
		if (age < DRY_REACH_END) {
			this.entityData.set(DATA_PHASE, PHASE_REACH);
		} else if (age == DRY_REACH_END) {
			this.entityData.set(DATA_PHASE, PHASE_HOLD);
			this.entityData.set(DATA_PULSE_AGE, age);
			sl.playSound(null, this.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.3f, 0.55f);
			sl.playSound(null, this.blockPosition(), SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.9f, 1.1f);
			Vec3 punch = this.position().add(getAimDir().scale(8.5));
			sl.sendParticles(CYAN_SPARK, punch.x, punch.y, punch.z, 12, 0.5, 0.5, 0.5, 0.14);
			sl.sendParticles(BLACK_SLIME, punch.x, punch.y, punch.z, 16, 0.6, 0.6, 0.6, 0.12);
		} else if (age < DRY_CLENCH_END) {
			this.entityData.set(DATA_PHASE, PHASE_HOLD);
		} else if (age <= DRY_TOTAL) {
			this.entityData.set(DATA_PHASE, PHASE_FINISH);
		} else {
			releaseAndDiscard(sl);
		}
	}

	private void tickCrush(ServerLevel sl, LivingEntity caster, LivingEntity target, int age) {
		Vec3 aim = getAimDir();
		Vec3 horiz = new Vec3(aim.x, 0.0, aim.z);
		if (horiz.lengthSqr() < 1.0E-4) {
			Vec3 lk = caster.getLookAngle();
			horiz = new Vec3(lk.x, 0.0, lk.z);
		}
		horiz = horiz.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : horiz.normalize();

		if (age < CRUSH_REACH_END) {
			this.entityData.set(DATA_PHASE, PHASE_REACH);
			return;
		}

		// Grab lock-in on tick 7!
		if (age == CRUSH_REACH_END && target != null) {
			this.targetGrabbed = true;
			target.setNoGravity(true);
			target.fallDistance = 0.0f;
			target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 48, 0, false, false, false));
			target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 48, 4, false, false, false));
			this.entityData.set(DATA_PHASE, PHASE_HOLD);
			this.entityData.set(DATA_PULSE_AGE, age);
			sl.playSound(null, target.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 2.0f, 0.44f);
			sl.playSound(null, target.blockPosition(), SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.HOSTILE, 1.5f, 0.65f);
			sl.sendParticles(BLACK_SLIME, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 20, 0.5, 0.6, 0.5, 0.14);
			sl.sendParticles(CYAN_SPARK, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 10, 0.4, 0.5, 0.4, 0.12);
		}

		if (age <= CRUSH_HOLD_END && target != null) {
			this.entityData.set(DATA_PHASE, PHASE_HOLD);
			// Players can swing view slightly to drag the choked victim around!
			if (!this.aiCaster && caster instanceof ServerPlayer) {
				Vec3 look = caster.getLookAngle();
				Vec3 lh = new Vec3(look.x, 0.0, look.z);
				if (lh.lengthSqr() > 1.0E-4) {
					horiz = lh.normalize();
					this.entityData.set(DATA_AIM_X, (float) look.x);
					this.entityData.set(DATA_AIM_Y, (float) look.y);
					this.entityData.set(DATA_AIM_Z, (float) look.z);
				}
			}

			double bob = Math.sin(age * 0.25) * 0.16;
			double dist = 3.85;
			Vec3 desired = new Vec3(
					caster.getX() + horiz.x * dist,
					caster.getY() + 2.35 + bob,
					caster.getZ() + horiz.z * dist
			);
			Vec3 safe = clipSafeHold(sl, caster.getEyePosition(), desired, caster);
			holdEntity(target, safe);

			// 4 bone-crunching armor-piercing squeezes!
			if (age == 11 || age == 22 || age == 33 || age == 44) {
				this.entityData.set(DATA_PULSE_AGE, age);
				DamageSource crushSrc = sl.damageSources().sonicBoom(caster);
				target.hurtServer(sl, crushSrc, 8.0f);
				target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 32, 0, false, false, false));
				target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 32, 4, false, false, false));
				// Violent shudder pop
				double sh = 0.22;
				sl.playSound(null, target.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 2.2f, 0.38f + age * 0.005f);
				sl.playSound(null, target.blockPosition(), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 1.5f, 0.48f + age * 0.008f);
				sl.playSound(null, target.blockPosition(), ModSounds.MIMIC_LUNGE, SoundSource.HOSTILE, 1.25f, 0.56f);
				sl.sendParticles(BLACK_SLIME, safe.x, safe.y + target.getBbHeight() * 0.45, safe.z, 22, 0.55 + sh, 0.55, 0.55 + sh, 0.18);
				sl.sendParticles(CYAN_SPARK, safe.x, safe.y + target.getBbHeight() * 0.45, safe.z, 12, 0.45, 0.45, 0.45, 0.18);
				if (!target.isAlive()) {
					if (this.casterVariant != SymbiotePlayerManager.VAR_WHITE) {
						SymbioteEntity.GLOBAL_INFECTION_KILLS++;
					}
					releaseTarget(sl, target);
					this.entityData.set(DATA_IMPACT_X, (float) safe.x);
					this.entityData.set(DATA_IMPACT_Y, (float) safe.y);
					this.entityData.set(DATA_IMPACT_Z, (float) safe.z);
					this.entityData.set(DATA_PHASE, PHASE_FINISH);
					this.entityData.set(DATA_PULSE_AGE, CRUSH_HOLD_END + 1);
					this.entityData.set(DATA_AGE, CRUSH_HOLD_END + 1);
				}
			}
			return;
		}

		// Ground SLAM release at tick 46!
		if (age == CRUSH_HOLD_END + 1 || (age >= CRUSH_HOLD_END && !this.released)) {
			this.entityData.set(DATA_PHASE, PHASE_FINISH);
			this.entityData.set(DATA_PULSE_AGE, age);
			if (target != null && target.isAlive()) {
				Vec3 impactPos = new Vec3(target.getX(), caster.getY() + 0.15, target.getZ());
				this.entityData.set(DATA_IMPACT_X, (float) impactPos.x);
				this.entityData.set(DATA_IMPACT_Y, (float) impactPos.y);
				this.entityData.set(DATA_IMPACT_Z, (float) impactPos.z);

				releaseTarget(sl, target);
				Vec3 slamVel = new Vec3(horiz.x * 0.45, -1.65, horiz.z * 0.45);
				target.setDeltaMovement(slamVel);
				target.fallDistance = 0.0f;
				if (target instanceof ServerPlayer sp) {
					sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), slamVel));
				}

				DamageSource slamSrc = (caster instanceof ServerPlayer sp)
						? sl.damageSources().playerAttack(sp)
						: sl.damageSources().mobAttack(caster);
				target.hurtServer(sl, slamSrc, 10.0f);
				if (!target.isAlive() && this.casterVariant != SymbiotePlayerManager.VAR_WHITE) {
					SymbioteEntity.GLOBAL_INFECTION_KILLS++;
				}

				// Shockwave hits nearby foes too!
				for (LivingEntity near : sl.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(impactPos, 8.5, 4.0, 8.5), LivingEntity::isAlive)) {
					if (near == caster || near == target || !canGrab(caster, near, this.casterVariant)) continue;
					near.hurtServer(sl, slamSrc, 5.0f);
					Vec3 out = near.position().subtract(impactPos);
					Vec3 oh = new Vec3(out.x, 0.0, out.z);
					oh = oh.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : oh.normalize();
					Vec3 kb = oh.scale(0.95).add(0.0, 0.42, 0.0);
					near.setDeltaMovement(kb);
					if (near instanceof ServerPlayer sp) {
						sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), kb));
					}
				}

				sl.playSound(null, target.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.HOSTILE, 2.5f, 0.50f);
				sl.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.8f, 0.65f);
				sl.playSound(null, target.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 2.0f, 0.42f);
				sl.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, impactPos.x, impactPos.y + 0.2, impactPos.z, 2, 0.5, 0.2, 0.5, 0.0);
				spawnGroundRingParticles(sl, impactPos.x, impactPos.y, impactPos.z, 4.2, 26);
			}
			return;
		}

		if (age > CRUSH_TOTAL) {
			releaseAndDiscard(sl);
		}
	}

	private void tickSpinThrow(ServerLevel sl, LivingEntity caster, LivingEntity target, int age) {
		if (age < SPIN_REACH_END) {
			this.entityData.set(DATA_PHASE, PHASE_REACH);
			return;
		}

		if (age == SPIN_REACH_END && target != null) {
			this.targetGrabbed = true;
			target.setNoGravity(true);
			target.fallDistance = 0.0f;
			target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 36, 3, false, false, false));
			this.entityData.set(DATA_PHASE, PHASE_HOLD);
			this.entityData.set(DATA_PULSE_AGE, age);
			sl.playSound(null, target.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.9f, 0.50f);
			sl.playSound(null, target.blockPosition(), ModSounds.MIMIC_LUNGE, SoundSource.HOSTILE, 1.4f, 0.72f);
		}

		if (age < SPIN_HOLD_END && target != null) {
			this.entityData.set(DATA_PHASE, PHASE_HOLD);
			float p = (age - SPIN_REACH_END) / (float) (SPIN_HOLD_END - SPIN_REACH_END);
			float angle = getBaseAngle() + (float) (Math.PI * 2.0 * 2.5 * (0.45 * p + 0.55 * p * p));
			double radius = Mth.lerp(p, 2.8, 4.8);
			double height = Mth.lerp(p, 1.4, 3.8);

			Vec3 orbitPos = new Vec3(
					caster.getX() + Math.cos(angle) * radius,
					caster.getY() + height,
					caster.getZ() + Math.sin(angle) * radius
			);
			Vec3 safe = clipSafeHold(sl, caster.getEyePosition(), orbitPos, caster);
			holdEntity(target, safe);

			if (age % 4 == 0) {
				sl.playSound(null, caster.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.4f, 0.65f + p * 0.85f);
				sl.playSound(null, caster.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.HOSTILE, 0.8f, 0.85f + p * 0.75f);
			}
			sl.sendParticles(BLACK_SLIME, safe.x, safe.y + 0.6, safe.z, 3, 0.25, 0.25, 0.25, 0.05);
			sl.sendParticles(CYAN_SPARK, safe.x, safe.y + 0.6, safe.z, 2, 0.2, 0.2, 0.2, 0.10);

			if (age == 20) {
				this.entityData.set(DATA_PULSE_AGE, age);
				target.hurtServer(sl, sl.damageSources().sonicBoom(caster), 4.0f);
			}
			return;
		}

		// EXPLOSIVE LAUNCH at tick 34!
		if (age == SPIN_HOLD_END || (age > SPIN_HOLD_END && !this.released)) {
			this.entityData.set(DATA_PHASE, PHASE_FINISH);
			this.entityData.set(DATA_PULSE_AGE, age);
			if (target != null && target.isAlive()) {
				// Let players dynamically aim the throw during the spin!
				Vec3 aimDir = (!this.aiCaster && caster instanceof ServerPlayer)
						? caster.getLookAngle().normalize()
						: getAimDir();
				Vec3 h = new Vec3(aimDir.x, 0.0, aimDir.z);
				if (h.lengthSqr() < 1.0E-4) h = new Vec3(0.0, 0.0, 1.0);
				else h = h.normalize();

				this.entityData.set(DATA_AIM_X, (float) h.x);
				this.entityData.set(DATA_AIM_Y, 0.25f);
				this.entityData.set(DATA_AIM_Z, (float) h.z);

				Vec3 boomPos = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
				this.entityData.set(DATA_IMPACT_X, (float) boomPos.x);
				this.entityData.set(DATA_IMPACT_Y, (float) boomPos.y);
				this.entityData.set(DATA_IMPACT_Z, (float) boomPos.z);

				releaseTarget(sl, target);
				Vec3 launch = new Vec3(h.x * 2.9, 1.05, h.z * 2.9);
				target.setDeltaMovement(launch);
				target.fallDistance = 0.0f;
				if (target instanceof ServerPlayer sp) {
					sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), launch));
				}

				HURLED_VICTIMS.add(new HurledVictim(target.getUUID(), this.casterUuid, sl.dimension(), this.casterVariant, 0));

				sl.playSound(null, target.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 2.2f, 0.85f);
				sl.playSound(null, target.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.HOSTILE, 2.2f, 0.65f);
				sl.playSound(null, target.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.HOSTILE, 2.0f, 0.5f);
				sl.playSound(null, target.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.8f, 0.58f);
				sl.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, boomPos.x, boomPos.y, boomPos.z, 2, 0.5, 0.5, 0.5, 0.0);
				sl.sendParticles(BLACK_SLIME, boomPos.x, boomPos.y, boomPos.z, 24, 0.8, 0.8, 0.8, 0.25);
				sl.sendParticles(CYAN_SPARK, boomPos.x, boomPos.y, boomPos.z, 18, 0.7, 0.7, 0.7, 0.22);
			}
			return;
		}

		if (age > SPIN_TOTAL) {
			releaseAndDiscard(sl);
		}
	}

	private static Vec3 clipSafeHold(ServerLevel sl, Vec3 eye, Vec3 desired, Entity caster) {
		BlockHitResult hit = sl.clip(new ClipContext(eye, desired, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
		if (hit.getType() == HitResult.Type.BLOCK) {
			Vec3 ray = desired.subtract(eye);
			double len = ray.length();
			if (len > 0.2) {
				Vec3 pull = hit.getLocation().subtract(ray.normalize().scale(0.65));
				return new Vec3(pull.x, Math.max(caster.getY() + 0.8, pull.y), pull.z);
			}
		}
		return desired;
	}

	private static void holdEntity(LivingEntity target, Vec3 pos) {
		target.teleportTo(pos.x, pos.y, pos.z);
		target.setDeltaMovement(Vec3.ZERO);
		target.fallDistance = 0.0f;
		if (target instanceof ServerPlayer sp) {
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), Vec3.ZERO));
		}
	}

	private LivingEntity resolveCaster(ServerLevel sl) {
		if (this.casterUuid != null) {
			Entity e = sl.getEntity(this.casterUuid);
			if (e instanceof LivingEntity le) return le;
		}
		Entity e = sl.getEntity(getCasterId());
		return e instanceof LivingEntity le ? le : null;
	}

	private LivingEntity resolveTarget(ServerLevel sl) {
		if (this.targetUuid != null) {
			Entity e = sl.getEntity(this.targetUuid);
			if (e instanceof LivingEntity le) return le;
		}
		int tid = getTargetId();
		if (tid >= 0) {
			Entity e = sl.getEntity(tid);
			if (e instanceof LivingEntity le) return le;
		}
		return null;
	}

	private void releaseTarget(ServerLevel sl, LivingEntity target) {
		if (this.released) return;
		this.released = true;
		if (target != null && this.targetGrabbed) {
			target.setNoGravity(this.prevNoGravity);
			target.fallDistance = 0.0f;
		} else if (this.targetUuid != null && this.targetGrabbed) {
			Entity e = sl.getEntity(this.targetUuid);
			if (e instanceof LivingEntity le) {
				le.setNoGravity(this.prevNoGravity);
				le.fallDistance = 0.0f;
			}
		}
		if (this.casterUuid != null) {
			HeldEntry cur = ACTIVE_BY_CASTER.get(this.casterUuid);
			if (cur != null && cur.handUuid().equals(this.getUUID())) {
				ACTIVE_BY_CASTER.remove(this.casterUuid);
			}
		}
	}

	private void releaseAndDiscard(ServerLevel sl) {
		releaseTarget(sl, resolveTarget(sl));
		this.discard();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}

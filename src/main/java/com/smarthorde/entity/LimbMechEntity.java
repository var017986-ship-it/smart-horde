package com.smarthorde.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayList;
import java.util.List;
import java.util.ListIterator;
import java.util.UUID;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Giant player-piloted Limb Mech built from 6 Limb Blocks (300 total mob limbs!):
 * - 50 HP
 * - Ride with Right-Click, steer with WASD
 * - Automatically floats & drives like a motorboat on water!
 * - Press G while piloting to DRILL straight through blocks underneath (3x3 bore)!
 */
public class LimbMechEntity extends PathfinderMob {
	private static final EntityDataAccessor<Boolean> DATA_BOAT_MODE =
			SynchedEntityData.defineId(LimbMechEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_CRUSHING =
			SynchedEntityData.defineId(LimbMechEntity.class, EntityDataSerializers.BOOLEAN);

	private int drillCd = 0;
	private boolean wasAirborneMega = false;
	private int dryTicks = 0;
	private int cannonCd = 0;
	private int crushCd = 0;
	private UUID crushedTargetId = null;
	private int crushTicks = 0;
	private int skyBarrageTicks = 0;
	private int skyBarrageCd = 0;
	private double skyHoverY = 0.0;
	private int skyTargetCursor = 0;
	private final List<SkyRocket> skyRockets = new ArrayList<>();

	private static class SkyRocket {
		Vec3 pos;
		Vec3 vel;
		final UUID targetId;
		int age;
		SkyRocket(Vec3 pos, Vec3 vel, UUID targetId) {
			this.pos = pos; this.vel = vel; this.targetId = targetId; this.age = 0;
		}
	}

	private record ThrownVictim(UUID entityId, UUID pilotId, int age) {}
	private static final List<ThrownVictim> THROWN_VICTIMS = new ArrayList<>();

	public static void clearThrownVictims() {
		THROWN_VICTIMS.clear();
	}

	public LimbMechEntity(EntityType<? extends LimbMechEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 50.0)
				.add(Attributes.MOVEMENT_SPEED, 0.28)
				.add(Attributes.ARMOR, 6.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
				.add(Attributes.STEP_HEIGHT, 1.5);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_BOAT_MODE, false);
		builder.define(DATA_CRUSHING, false);
	}

	public boolean isBoatMode() {
		return this.entityData.get(DATA_BOAT_MODE);
	}

	public boolean isCrushing() {
		return this.entityData.get(DATA_CRUSHING);
	}

	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
		// Seat Steve snugly inside the glass cockpit canopy in both modes!
		return isBoatMode() ? new Vec3(0.0, 1.10, 0.25) : new Vec3(0.0, 2.85, 0.0);
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!this.level().isClientSide() && !player.isPassenger() && this.getPassengers().isEmpty()) {
			player.startRiding(this, true, false);
			return InteractionResult.SUCCESS;
		}
		return super.mobInteract(player, hand);
	}

	@Override
	public LivingEntity getControllingPassenger() {
		return this.getFirstPassenger() instanceof Player p ? p : null;
	}

	@Override
	protected Vec3 getRiddenInput(Player player, Vec3 travelVector) {
		float side = player.xxa * 0.5f;
		float fwd = player.zza;
		if (fwd <= 0.0f) {
			fwd *= 0.35f;
		}
		return new Vec3(side, 0.0, fwd);
	}

	@Override
	protected float getRiddenSpeed(Player player) {
		return isBoatMode() ? 0.48f : 0.26f;
	}

	@Override
	protected void tickRidden(Player player, Vec3 travelVector) {
		super.tickRidden(player, travelVector);
		this.setYRot(player.getYRot());
		this.yRotO = this.getYRot();
		this.yBodyRot = this.getYRot();
		this.yHeadRot = this.getYRot();

		// Override heavy vanilla water drag so boat mode cruises like a REAL jet speedboat!
		if (isBoatMode() && (Math.abs(player.zza) > 0.01f || Math.abs(player.xxa) > 0.01f)) {
			float speed = player.isSprinting() ? 0.78f : 0.62f;
			double yawRad = Math.toRadians(this.getYRot());
			double fwdX = -Math.sin(yawRad);
			double fwdZ = Math.cos(yawRad);
			double rightX = -fwdZ;
			double rightZ = fwdX;
			double mx = fwdX * player.zza + rightX * player.xxa * 0.55;
			double mz = fwdZ * player.zza + rightZ * player.xxa * 0.55;
			double len = Math.hypot(mx, mz);
			if (len > 0.001) {
				Vec3 cur = this.getDeltaMovement();
				this.setDeltaMovement((mx / len) * speed, cur.y, (mz / len) * speed);
			}
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (this.drillCd > 0) this.drillCd--;
		if (this.cannonCd > 0) this.cannonCd--;
		if (this.crushCd > 0) this.crushCd--;
		if (this.skyBarrageCd > 0) this.skyBarrageCd--;
		if (this.level() instanceof ServerLevel sl && isCrushing()) {
			tickCrush(sl);
		}
		if (this.level() instanceof ServerLevel sl && (this.skyBarrageTicks > 0 || !this.skyRockets.isEmpty())) {
			tickSkyBarrage(sl);
		}
		this.fallDistance = 0.0f;
		if (this.getFirstPassenger() instanceof Player p) {
			p.fallDistance = 0.0f;
		}
		// Epic shockwave stomp + MASSIVE METEOR CRATER when landing from a charged mega-jump!
		if (this.wasAirborneMega && this.onGround() && this.level() instanceof ServerLevel sl) {
			this.wasAirborneMega = false;
			carveCrater(sl, 5, 3);
			sl.playSound(null, this.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 2.5f, 0.48f);
			sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2.2f, 0.62f);
			sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 0.3, this.getZ(), 2, 1.2, 0.3, 1.2, 0.0);
			sl.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY() + 0.3, this.getZ(), 4, 2.6, 0.3, 2.6, 0.0);
			sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, this.getX(), this.getY() + 0.5, this.getZ(), 28, 2.4, 0.8, 2.4, 0.08);
			for (LivingEntity near : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(7.0, 3.0, 7.0),
					e -> e != this && e != this.getFirstPassenger() && e.isAlive())) {
				Vec3 push = near.position().subtract(this.position()).normalize();
				near.push(push.x * 1.65, 0.68, push.z * 1.65);
				near.hurtServer(sl, sl.damageSources().mobAttack(this), 12.0f);
			}
		}
		// AUTO-BOAT TRANSFORM: visibly folds into a sleek armored hydroplane speedboat on water!
		BlockPos pos = this.blockPosition();
		boolean water = this.isInWater()
				|| this.level().getFluidState(pos).is(FluidTags.WATER)
				|| (isBoatMode() && this.level().getFluidState(pos.below()).is(FluidTags.WATER));
		if (water) {
			this.dryTicks = 0;
			if (!this.level().isClientSide() && !isBoatMode()) {
				this.entityData.set(DATA_BOAT_MODE, true);
				if (this.level() instanceof ServerLevel sl) {
					sl.playSound(null, pos, SoundEvents.PISTON_CONTRACT, SoundSource.PLAYERS, 1.4f, 0.75f);
					sl.playSound(null, pos, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 1.6f, 0.9f);
					sl.sendParticles(ParticleTypes.SPLASH, this.getX(), this.getY() + 0.6, this.getZ(), 24, 1.4, 0.3, 1.4, 0.14);
				}
			}
			BlockPos surf = pos;
			if (!this.level().getFluidState(surf).is(FluidTags.WATER) && this.level().getFluidState(surf.below()).is(FluidTags.WATER)) {
				surf = surf.below();
			}
			for (int i = 0; i < 4 && this.level().getFluidState(surf.above()).is(FluidTags.WATER); i++) {
				surf = surf.above();
			}
			double targetY = surf.getY() + 0.68 + Mth.sin(this.tickCount * 0.22f) * 0.04;
			Vec3 vel = this.getDeltaMovement();
			double vy = Mth.clamp((targetY - this.getY()) * 0.35, -0.15, 0.32);
			this.setDeltaMovement(vel.x, vy, vel.z);
			if (this.level() instanceof ServerLevel sl && vel.horizontalDistanceSqr() > 0.008 && this.tickCount % 2 == 0) {
				Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
				Vec3 stern = this.position().subtract(fwd.scale(2.4));
				sl.sendParticles(ParticleTypes.SPLASH, stern.x, surf.getY() + 1.0, stern.z, 10, 0.9, 0.12, 0.9, 0.12);
				sl.sendParticles(ParticleTypes.BUBBLE, stern.x, surf.getY() + 0.85, stern.z, 6, 0.7, 0.1, 0.7, 0.04);
			}
		} else if (!this.level().isClientSide() && isBoatMode() && ++this.dryTicks >= 10) {
			this.entityData.set(DATA_BOAT_MODE, false);
			this.dryTicks = 0;
			if (this.level() instanceof ServerLevel sl) {
				sl.playSound(null, pos, SoundEvents.PISTON_EXTEND, SoundSource.PLAYERS, 1.3f, 0.75f);
			}
		}
	}

	@Override
	public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
		return false;
	}

	/**
	 * Tap Space (charge=0): crisp 2-block hop (v0 = 0.60 -> ~2.37 blocks).
	 * Hold Space (charge=1..100): charges rocket thrusters smoothly up to ~50 blocks (v0 = 3.45 -> ~50.0 blocks)!
	 */
	public void triggerJump(ServerLevel level, ServerPlayer pilot, int chargePercent) {
		if (!this.onGround() && !this.isInWater()) {
			return;
		}
		float c = Mth.clamp(chargePercent / 100.0f, 0.0f, 1.0f);
		double vy = Mth.lerp(c, 0.60, 3.45);
		Vec3 cur = this.getDeltaMovement();
		Vec3 look = pilot.getLookAngle();
		Vec3 flat = new Vec3(look.x, 0.0, look.z);
		if (flat.lengthSqr() > 0.001) {
			flat = flat.normalize().scale(c * 0.65);
		}
		Vec3 launch = new Vec3(cur.x + flat.x, vy, cur.z + flat.z);
		this.setDeltaMovement(launch);
		this.fallDistance = 0.0f;
		pilot.fallDistance = 0.0f;
		pilot.connection.send(new ClientboundSetEntityMotionPacket(this.getId(), launch));

		if (c >= 0.25f) {
			this.wasAirborneMega = true;
			if (c >= 0.40f) {
				// Scorched thruster blast crater on takeoff!
				int rad = Math.round(Mth.lerp(c, 2.0f, 4.0f));
				int depth = c >= 0.75f ? 2 : 1;
				carveCrater(level, rad, depth);
			}
			level.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 2.2f, 0.65f + (1.0f - c) * 0.3f);
			level.playSound(null, this.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 1.8f, 0.7f);
			level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 0.2, this.getZ(), 1, 0.6, 0.2, 0.6, 0.0);
			level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY() + 0.3, this.getZ(), 2, 1.2, 0.2, 1.2, 0.0);
			level.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.3, this.getZ(), 24, 0.9, 0.4, 0.9, 0.14);
		} else {
			level.playSound(null, this.blockPosition(), SoundEvents.PISTON_EXTEND, SoundSource.PLAYERS, 1.2f, 0.9f);
			level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.2, this.getZ(), 8, 0.7, 0.1, 0.7, 0.05);
		}
	}

	private void carveCrater(ServerLevel level, int radius, int depth) {
		BlockPos center = this.blockPosition().below();
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				double dist = Math.hypot(dx, dz);
				if (dist > radius + 0.35) {
					continue;
				}
				int colDepth = (int) Math.ceil(depth * (1.0 - (dist / (radius + 0.8)) * 0.85));
				for (int dy = 0; dy < colDepth; dy++) {
					BlockPos p = center.offset(dx, -dy, dz);
					if (p.getY() <= level.getMinY() + 2) continue;
					var st = level.getBlockState(p);
					if (st.isAir() || !st.getFluidState().isEmpty()) continue;
					float hard = st.getDestroySpeed(level, p);
					if (hard < 0.0f || hard >= 50.0f) continue; // obsidian & bedrock hold!
					level.destroyBlock(p, false);
				}
			}
		}
	}

	/**
	 * CHEST TURBINE CANNON (Left-Click while piloting):
	 * Fires a rapid explosive energy shell straight from the round chest barrel!
	 */
	public void triggerCannon(ServerLevel level, ServerPlayer pilot) {
		// If currently clutching a mob in the giant hands, LAUNCH the victim like an explosive cannonball!
		if (isCrushing() && this.crushedTargetId != null) {
			throwCrushedVictim(level, pilot);
			return;
		}
		if (this.cannonCd > 0) {
			return;
		}
		this.cannonCd = 28; // 1.4s cooldown

		Vec3 look = pilot.getLookAngle().normalize();
		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
		Vec3 muzzle = this.position().add(fwd.scale(1.9)).add(0.0, isBoatMode() ? 1.0 : 2.3, 0.0);
		double maxRange = 45.0;
		Vec3 end = muzzle.add(look.scale(maxRange));

		BlockHitResult blockHit = level.clip(new ClipContext(muzzle, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		Vec3 impact = blockHit.getType() == HitResult.Type.BLOCK ? blockHit.getLocation() : end;

		// Check nearest living entity along the cannon beam
		double bestDist = impact.distanceTo(muzzle);
		LivingEntity hitEnt = null;
		for (LivingEntity cand : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().expandTowards(look.scale(bestDist)).inflate(1.5),
				e -> e != this && e != pilot && e.isAlive())) {
			Vec3 to = cand.getEyePosition().subtract(muzzle);
			double proj = to.dot(look);
			if (proj > 0.5 && proj < bestDist) {
				Vec3 closest = muzzle.add(look.scale(proj));
				if (closest.distanceToSqr(cand.getBoundingBox().getCenter()) < 3.2) {
					bestDist = proj;
					impact = closest;
					hitEnt = cand;
				}
			}
		}

		// Blazing orange-white turbine beam particles!
		Vec3 beam = impact.subtract(muzzle);
		double len = beam.length();
		for (double d = 0.0; d <= len; d += 0.8) {
			Vec3 pt = muzzle.add(beam.scale(d / Math.max(0.1, len)));
			level.sendParticles(ParticleTypes.FLAME, pt.x, pt.y, pt.z, 2, 0.08, 0.08, 0.08, 0.02);
			level.sendParticles(ParticleTypes.SMOKE, pt.x, pt.y, pt.z, 1, 0.05, 0.05, 0.05, 0.01);
		}

		level.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 2.2f, 0.55f);
		level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.8f, 0.85f);
		level.explode(this, impact.x, impact.y, impact.z, 2.6f, Level.ExplosionInteraction.MOB);
		if (hitEnt != null) {
			hitEnt.hurtServer(level, level.damageSources().playerAttack(pilot), 12.0f);
			hitEnt.push(look.x * 1.45, 0.45, look.z * 1.45);
		}
	}

	/**
	 * GIANT HAND CRUSH ("ТИСКИ", Press R while piloting):
	 * Grabs a mob right in front of the Mech and crushes it between both colossal arms
	 * for 3 seconds (6 dmg every 0.4s + metallic crunch + sparks), then flings it away!
	 */
	public void triggerCrush(ServerLevel level, ServerPlayer pilot) {
		if (isCrushing()) {
			if (this.crushTicks >= 12) {
				releaseCrush(level, pilot);
			}
			return;
		}
		if (this.crushCd > 0) {
			return;
		}
		Vec3 look = pilot.getLookAngle();
		Vec3 fwd = new Vec3(look.x, 0.0, look.z);
		fwd = fwd.lengthSqr() > 0.001 ? fwd.normalize() : Vec3.directionFromRotation(0.0f, this.getYRot());
		LivingEntity best = null;
		double bestDist = 999.0;
		for (LivingEntity cand : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(9.5),
				e -> e != this && e != pilot && e.isAlive())) {
			Vec3 diff = cand.position().subtract(this.position());
			double distSq = diff.lengthSqr();
			Vec3 to = new Vec3(diff.x, 0.0, diff.z);
			double dot = to.lengthSqr() > 0.001 ? fwd.dot(to.normalize()) : 1.0;
			if (dot > -0.15 || distSq < 20.25) {
				if (distSq < bestDist) {
					bestDist = distSq;
					best = cand;
				}
			}
		}
		if (best == null) {
			// Tactile feedback so LMB visibly/audibly clenches even when no mob is in reach!
			this.crushCd = 12;
			Vec3 fist = this.position().add(fwd.scale(2.5)).add(0.0, isBoatMode() ? 1.1 : 2.1, 0.0);
			level.playSound(null, this.blockPosition(), SoundEvents.PISTON_CONTRACT, SoundSource.PLAYERS, 1.3f, 0.7f);
			level.sendParticles(ParticleTypes.CRIT, fist.x, fist.y, fist.z, 6, 0.4, 0.3, 0.4, 0.06);
			return;
		}
		this.crushedTargetId = best.getUUID();
		this.crushTicks = 0;
		this.entityData.set(DATA_CRUSHING, true);
		best.setNoGravity(true);
		level.playSound(null, best.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.PLAYERS, 1.9f, 0.6f);
		level.playSound(null, best.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 1.2f, 0.7f);
	}

	private void tickCrush(ServerLevel level) {
		Entity e = this.crushedTargetId != null ? level.getEntity(this.crushedTargetId) : null;
		ServerPlayer pilot = this.getFirstPassenger() instanceof ServerPlayer sp ? sp : null;
		if (!(e instanceof LivingEntity victim) || !victim.isAlive()) {
			releaseCrush(level, pilot);
			return;
		}
		this.crushTicks++;
		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
		double shake = Math.sin(this.crushTicks * 1.4) * 0.14;
		double holdY = this.getY() + (isBoatMode() ? 1.1 : 2.1);
		victim.teleportTo(this.getX() + fwd.x * 2.4 + shake, holdY, this.getZ() + fwd.z * 2.4 - shake);
		victim.setDeltaMovement(Vec3.ZERO);
		victim.fallDistance = 0.0f;

		if (this.crushTicks % 8 == 0) {
			victim.hurtServer(level, pilot != null ? level.damageSources().playerAttack(pilot) : level.damageSources().mobAttack(this), 6.0f);
			level.playSound(null, victim.blockPosition(), SoundEvents.IRON_GOLEM_HURT, SoundSource.PLAYERS, 1.7f, 0.55f);
			level.playSound(null, victim.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 1.0f, 0.9f + this.crushTicks * 0.01f);
			level.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY() + 0.8, victim.getZ(), 10, 0.3, 0.3, 0.3, 0.12);
			level.sendParticles(ParticleTypes.SMOKE, victim.getX(), victim.getY() + 0.8, victim.getZ(), 6, 0.25, 0.25, 0.25, 0.04);
		}
		if (this.crushTicks >= 60) {
			releaseCrush(level, pilot);
		}
	}

	private void releaseCrush(ServerLevel level, ServerPlayer pilot) {
		if (this.crushedTargetId != null) {
			Entity e = level.getEntity(this.crushedTargetId);
			if (e instanceof LivingEntity victim) {
				victim.setNoGravity(false);
				Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
				victim.push(fwd.x * 1.5, 0.45, fwd.z * 1.5);
			}
		}
		this.crushedTargetId = null;
		this.crushTicks = 0;
		this.crushCd = 70; // 3.5s cooldown after releasing
		this.entityData.set(DATA_CRUSHING, false);
	}

	/**
	 * Feature 4: Hurl a grabbed mob straight down the pilot's crosshair like an explosive shell!
	 */
	private void throwCrushedVictim(ServerLevel level, ServerPlayer pilot) {
		UUID victimId = this.crushedTargetId;
		this.crushedTargetId = null;
		this.crushTicks = 0;
		this.crushCd = 45;
		this.cannonCd = 20;
		this.entityData.set(DATA_CRUSHING, false);

		Entity e = victimId != null ? level.getEntity(victimId) : null;
		if (!(e instanceof LivingEntity victim) || !victim.isAlive()) {
			return;
		}
		victim.setNoGravity(false);
		Vec3 launch = pilot.getLookAngle().normalize().scale(2.6).add(0.0, 0.25, 0.0);
		victim.setDeltaMovement(launch);
		if (victim instanceof ServerPlayer sp) {
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), launch));
		}
		victim.fallDistance = 0.0f;
		THROWN_VICTIMS.add(new ThrownVictim(victim.getUUID(), pilot.getUUID(), 0));
		level.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 2.2f, 0.6f);
		level.playSound(null, this.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.PLAYERS, 2.0f, 0.5f);
		level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, victim.getX(), victim.getY() + 0.8, victim.getZ(), 2, 0.4, 0.4, 0.4, 0.0);
	}

	public static void tickThrownVictims(ServerLevel level) {
		if (THROWN_VICTIMS.isEmpty()) {
			return;
		}
		ListIterator<ThrownVictim> it = THROWN_VICTIMS.listIterator();
		while (it.hasNext()) {
			ThrownVictim tv = it.next();
			Entity e = level.getEntity(tv.entityId());
			if (!(e instanceof LivingEntity victim) || !victim.isAlive()) {
				it.remove();
				continue;
			}
			int age = tv.age() + 1;
			level.sendParticles(ParticleTypes.FLAME, victim.getX(), victim.getY() + 0.6, victim.getZ(), 2, 0.2, 0.2, 0.2, 0.02);
			level.sendParticles(ParticleTypes.SMOKE, victim.getX(), victim.getY() + 0.6, victim.getZ(), 2, 0.15, 0.15, 0.15, 0.01);

			boolean hitMob = !level.getEntitiesOfClass(LivingEntity.class, victim.getBoundingBox().inflate(0.75),
					other -> other != victim && other.isAlive() && (tv.pilotId() == null || !other.getUUID().equals(tv.pilotId()))).isEmpty();
			boolean hitSolid = age > 4 && (victim.onGround() || victim.horizontalCollision || victim.verticalCollision);
			if (hitMob || hitSolid || age >= 45) {
				it.remove();
				double x = victim.getX(), y = victim.getY() + 0.5, z = victim.getZ();
				level.playSound(null, victim.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2.4f, 0.78f);
				level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 2, 0.6, 0.4, 0.6, 0.0);
				level.explode(victim, x, y, z, 3.2f, Level.ExplosionInteraction.MOB);
				for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, victim.getBoundingBox().inflate(4.5), LivingEntity::isAlive)) {
					if (tv.pilotId() != null && near.getUUID().equals(tv.pilotId())) continue;
					near.hurtServer(level, level.damageSources().explosion(victim, victim), 14.0f);
				}
			} else {
				it.set(new ThrownVictim(tv.entityId(), tv.pilotId(), age));
			}
		}
	}

	/**
	 * FLIGHT CORE / SKY BARRAGE (Press M while piloting, 60s cooldown):
	 * - Launches the Mech ~14 blocks straight up & hovers cleanly in mid-air!
	 * - Illuminates ALL enemies within 52 blocks with GLOWING (visible through walls!).
	 * - Launches 16 real curved homing rockets with luminous golden-cyan trails that
	 *   lock onto every visible enemy and blow them up (28 dmg each!).
	 */
	public void triggerSkyBarrage(ServerLevel level, ServerPlayer pilot) {
		if (this.skyBarrageTicks > 0) {
			return;
		}
		if (this.skyBarrageCd > 0) {
			int secs = Math.max(1, this.skyBarrageCd / 20);
			pilot.sendOverlayMessage(Component.literal("§c§lНЕБЕСНЫЙ ЗАЛП: §fперезарядка " + secs + " сек."));
			return;
		}
		this.skyBarrageCd = 1200; // 60 seconds cooldown!
		this.skyBarrageTicks = 65; // ~3.25s airborne hover firing barrage!
		this.skyHoverY = this.getY() + 14.0;
		this.skyTargetCursor = 0;
		this.setNoGravity(true);

		Vec3 launch = new Vec3(0.0, 1.35, 0.0);
		this.setDeltaMovement(launch);
		pilot.connection.send(new ClientboundSetEntityMotionPacket(this.getId(), launch));

		// Reveal ALL targets inside 52 blocks through walls & darkness!
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(52.0),
				cand -> cand != this && cand != pilot && cand.isAlive() && !(cand instanceof net.minecraft.world.entity.npc.villager.Villager))) {
			e.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING, 160, 0, false, false, false));
		}

		level.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 2.4f, 0.55f);
		level.playSound(null, this.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 2.0f, 1.35f);
		level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY() + 0.3, this.getZ(), 3, 1.4, 0.3, 1.4, 0.0);
		pilot.sendOverlayMessage(Component.literal("§b§l[НЕБЕСНЫЙ ЗАЛП] §fЦели захвачены! Пуск ракет!"));
	}

	private void tickSkyBarrage(ServerLevel level) {
		this.fallDistance = 0.0f;
		ServerPlayer pilot = this.getFirstPassenger() instanceof ServerPlayer sp ? sp : null;
		if (pilot != null) pilot.fallDistance = 0.0f;

		if (this.skyBarrageTicks > 0) {
			this.skyBarrageTicks--;
			this.setNoGravity(true);
			// Smooth lift & hover at skyHoverY!
			double vy = Mth.clamp((this.skyHoverY - this.getY()) * 0.25, -0.25, 0.85);
			Vec3 cur = this.getDeltaMovement();
			Vec3 hoverVel = new Vec3(cur.x * 0.78, vy, cur.z * 0.78);
			this.setDeltaMovement(hoverVel);
			if (pilot != null) {
				pilot.connection.send(new ClientboundSetEntityMotionPacket(this.getId(), hoverVel));
			}
			// Hover jet exhaust
			level.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.2, this.getZ(), 6, 0.7, 0.2, 0.7, 0.04);
			level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 0.1, this.getZ(), 3, 0.6, 0.1, 0.6, 0.02);

			// Fire 16 auto-locking homing rockets (1 every 4 ticks)!
			if (this.skyBarrageTicks % 4 == 0) {
				List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(52.0),
						cand -> cand != this && cand != pilot && cand.isAlive()
								&& !(cand instanceof net.minecraft.world.entity.npc.villager.Villager)
								&& !(cand instanceof TurretDroneEntity)
								&& !(cand instanceof Player));
				// Prioritize hostile enemies first!
				targets.sort((a, b) -> {
					boolean ae = a instanceof net.minecraft.world.entity.monster.Enemy;
					boolean be = b instanceof net.minecraft.world.entity.monster.Enemy;
					if (ae != be) return ae ? -1 : 1;
					return Double.compare(this.distanceToSqr(a), this.distanceToSqr(b));
				});
				if (!targets.isEmpty()) {
					LivingEntity target = targets.get(this.skyTargetCursor % targets.size());
					this.skyTargetCursor++;
					target.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING, 120, 0, false, false, false));

					Vec3 right = Vec3.directionFromRotation(0.0f, this.getYRot() + 90.0f);
					double side = (this.skyTargetCursor % 2 == 0) ? 1.55 : -1.55;
					Vec3 spawn = this.position().add(right.scale(side)).add(0.0, 4.3, 0.0);
					Vec3 initVel = new Vec3(right.x * side * 0.28, 0.92, right.z * side * 0.28);
					this.skyRockets.add(new SkyRocket(spawn, initVel, target.getUUID()));
					level.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.8f, 1.1f + (this.skyTargetCursor % 4) * 0.1f);
					level.sendParticles(ParticleTypes.FIREWORK, spawn.x, spawn.y, spawn.z, 6, 0.15, 0.15, 0.15, 0.08);
				}
			}

			if (this.skyBarrageTicks == 0) {
				this.setNoGravity(false);
			}
		}

		// Update all active homing rockets with dazzling golden-cyan comet arcs!
		ListIterator<SkyRocket> it = this.skyRockets.listIterator();
		while (it.hasNext()) {
			SkyRocket r = it.next();
			r.age++;
			Entity ent = level.getEntity(r.targetId);
			if (ent instanceof LivingEntity t && t.isAlive()) {
				Vec3 to = t.getBoundingBox().getCenter().subtract(r.pos);
				double dist = to.length();
				if (dist < 2.2) {
					detonateSkyRocket(level, pilot, r.pos, t);
					it.remove();
					continue;
				}
				double speed = 1.45;
				Vec3 desired = to.normalize().scale(speed);
				r.vel = r.vel.scale(0.66).add(desired.scale(0.34));
				if (r.vel.lengthSqr() > 0.01) r.vel = r.vel.normalize().scale(speed);
			}
			r.pos = r.pos.add(r.vel);
			level.sendParticles(ParticleTypes.FLAME, r.pos.x, r.pos.y, r.pos.z, 2, 0.05, 0.05, 0.05, 0.01);
			level.sendParticles(ParticleTypes.END_ROD, r.pos.x, r.pos.y, r.pos.z, 2, 0.06, 0.06, 0.06, 0.01);
			level.sendParticles(ParticleTypes.CLOUD, r.pos.x, r.pos.y, r.pos.z, 1, 0.08, 0.08, 0.08, 0.01);

			if (r.age >= 75) {
				detonateSkyRocket(level, pilot, r.pos, null);
				it.remove();
			}
		}
	}

	private void detonateSkyRocket(ServerLevel level, ServerPlayer pilot, Vec3 pos, LivingEntity direct) {
		level.playSound(null, BlockPos.containing(pos), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.8f, 1.05f);
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, pos.x, pos.y, pos.z, 1, 0.25, 0.25, 0.25, 0.0);
		level.sendParticles(ParticleTypes.FIREWORK, pos.x, pos.y, pos.z, 14, 0.5, 0.5, 0.5, 0.16);
		level.explode(this, pos.x, pos.y, pos.z, 1.8f, Level.ExplosionInteraction.MOB);
		DamageSource src = pilot != null ? level.damageSources().playerAttack(pilot) : level.damageSources().mobAttack(this);
		if (direct != null && direct.isAlive()) {
			direct.hurtServer(level, src, 28.0f);
		}
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(pos, pos).inflate(3.5),
				e -> e != this && e != pilot && !(e instanceof Player) && e.isAlive())) {
			near.hurtServer(level, src, 16.0f);
		}
	}

	/**
	 * Drills a 3x3 hole directly beneath the Mech's heavy tank-tread feet!
	 * Invoked by pressing G while piloting.
	 */
	public void triggerDrill(ServerLevel level) {
		if (this.drillCd > 0) {
			return;
		}
		this.drillCd = 8;
		BlockPos below = this.blockPosition().below();
		int broken = 0;
		for (int ox = -1; ox <= 1; ox++) {
			for (int oz = -1; oz <= 1; oz++) {
				BlockPos p = below.offset(ox, 0, oz);
				var st = level.getBlockState(p);
				if (st.isAir() || !st.getFluidState().isEmpty()) {
					continue;
				}
				float hard = st.getDestroySpeed(level, p);
				if (hard < 0.0f || hard >= 50.0f) {
					continue;
				}
				level.destroyBlock(p, true);
				broken++;
			}
		}
		if (broken > 0) {
			level.playSound(null, below, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.1f, 0.55f);
			level.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY(), this.getZ(), 1, 0.8, 0.2, 0.8, 0.0);
			level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, this.getX(), this.getY(), this.getZ(), 10, 1.0, 0.2, 1.0, 0.04);
		}
	}
}

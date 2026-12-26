package com.smarthorde.entity.boss;

import com.smarthorde.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class KrakenEntity extends Monster {
	public static final int MODE_NONE = 0;
	public static final int MODE_SLAM = 1;
	public static final int MODE_DEVOUR = 2;
	public static final int MODE_BURY_SLAM = 3;

	private static final EntityDataAccessor<Integer> DATA_GRAB_MODE =
			SynchedEntityData.defineId(KrakenEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_GRAB_ARM =
			SynchedEntityData.defineId(KrakenEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_SEVERED_MASK =
			SynchedEntityData.defineId(KrakenEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_GRAB_PHASE =
			SynchedEntityData.defineId(KrakenEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> DATA_STUNNED =
			SynchedEntityData.defineId(KrakenEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_PHASE_TWO =
			SynchedEntityData.defineId(KrakenEntity.class, EntityDataSerializers.BOOLEAN);

	private final ServerBossEvent bossEvent = new ServerBossEvent(
			this.getUUID(),
			Component.translatable("entity.smarthorde.kraken"),
			BossEvent.BossBarColor.BLUE,
			BossEvent.BossBarOverlay.NOTCHED_12
	);

	private int actionCd = 80;
	private int inkCd = 165;
	private int boatCd = 70;
	private int stunTicks = 0;
	private int attackCycle = 0;
	private boolean buryImpacted = false;

	private UUID grabbedPlayerId = null;
	private int grabTicks = 0;
	private int lastSlamCycle = -1;
	private float grabTentacleHp = 0.0f;
	private double grabBaseY = 0.0;
	private final int[] armRegenTicks = new int[8];

	public KrakenEntity(EntityType<? extends KrakenEntity> type, Level level) {
		super(type, level);
		this.xpReward = 280;
		this.setNoGravity(true);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 560.0)
				.add(Attributes.MOVEMENT_SPEED, 0.28)
				.add(Attributes.ATTACK_DAMAGE, 12.0)
				.add(Attributes.ARMOR, 6.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.98)
				.add(Attributes.FOLLOW_RANGE, 56.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_GRAB_MODE, MODE_NONE);
		builder.define(DATA_GRAB_ARM, 0);
		builder.define(DATA_SEVERED_MASK, 0);
		builder.define(DATA_GRAB_PHASE, 0.0f);
		builder.define(DATA_STUNNED, false);
		builder.define(DATA_PHASE_TWO, false);
	}

	public boolean isPhaseTwo() {
		return this.entityData.get(DATA_PHASE_TWO);
	}

	public int getGrabMode() {
		return this.entityData.get(DATA_GRAB_MODE);
	}

	public int getGrabArm() {
		return this.entityData.get(DATA_GRAB_ARM);
	}

	public int getSeveredMask() {
		return this.entityData.get(DATA_SEVERED_MASK);
	}

	public float getGrabPhase() {
		return this.entityData.get(DATA_GRAB_PHASE);
	}

	public boolean isStunned() {
		return this.entityData.get(DATA_STUNNED);
	}

	private boolean isArmSevered(int i) {
		return (getSeveredMask() & (1 << i)) != 0;
	}

	private void setArmSevered(int i, boolean severed) {
		int mask = getSeveredMask();
		if (severed) {
			mask |= (1 << i);
		} else {
			mask &= ~(1 << i);
		}
		this.entityData.set(DATA_SEVERED_MASK, mask);
	}

	@Override
	public void startSeenByPlayer(ServerPlayer player) {
		super.startSeenByPlayer(player);
		this.bossEvent.addPlayer(player);
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		this.bossEvent.removePlayer(player);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		// While grabbing a player, ANY hit from that player cuts at the grabbing tentacle!
		if (getGrabMode() != MODE_NONE && this.grabbedPlayerId != null
				&& source.getEntity() instanceof ServerPlayer attacker
				&& attacker.getUUID().equals(this.grabbedPlayerId)) {
			ItemStack held = attacker.getMainHandItem();
			float cutMult = held.is(ItemTags.AXES) ? 1.55f : (held.is(ItemTags.SWORDS) ? 1.40f : 1.15f);
			this.grabTentacleHp -= amount * cutMult;

			level.playSound(null, attacker.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 1.35f, 0.8f + (1.0f - Math.max(0.0f, this.grabTentacleHp) / 28.0f) * 0.55f);
			level.sendParticles(ParticleTypes.SQUID_INK, attacker.getX(), attacker.getY() + 1.0, attacker.getZ(), 10, 0.35, 0.35, 0.35, 0.08);
			level.sendParticles(ParticleTypes.CRIT, attacker.getX(), attacker.getY() + 1.2, attacker.getZ(), 8, 0.3, 0.3, 0.3, 0.12);

			if (this.grabTentacleHp <= 0.0f) {
				severGrabbingTentacle(level, attacker);
			}
			// Still damages the Kraken slightly while slicing free
			return super.hurtServer(level, source, amount * 0.65f);
		}
		return super.hurtServer(level, source, amount);
	}

	private void severGrabbingTentacle(ServerLevel level, ServerPlayer freed) {
		int arm = getGrabArm();
		setArmSevered(arm, true);
		this.armRegenTicks[arm] = 360; // 18 seconds to regrow!

		// Dramatic cut-free feedback!
		level.playSound(null, this.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.HOSTILE, 2.2f, 0.55f);
		level.playSound(null, this.blockPosition(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.HOSTILE, 1.6f, 0.65f);
		level.sendParticles(ParticleTypes.SQUID_INK, freed.getX(), freed.getY() + 1.0, freed.getZ(), 45, 0.9, 0.9, 0.9, 0.18);
		level.sendParticles(ParticleTypes.EXPLOSION, freed.getX(), freed.getY() + 1.0, freed.getZ(), 3, 0.6, 0.6, 0.6, 0.0);

		releaseGrab(freed, new Vec3(0.0, 0.65, 0.0), 3.0f);
		this.stunTicks = 55; // Stunned in agony for 2.75s!
		this.entityData.set(DATA_STUNNED, true);
		this.actionCd = 115;

		// Agony damage to Kraken for losing a limb
		this.hurtServer(level, level.damageSources().playerAttack(freed), 28.0f);
	}

	private void releaseGrab(ServerPlayer sp, Vec3 exitVel, float extraLift) {
		if (sp != null) {
			sp.setNoGravity(false);
			sp.fallDistance = 0.0f;
			Vec3 away = sp.position().subtract(this.position());
			double len = Math.max(0.1, Math.hypot(away.x, away.z));
			Vec3 v = new Vec3((away.x / len) * 0.65 + exitVel.x, exitVel.y, (away.z / len) * 0.65 + exitVel.z);
			sp.setDeltaMovement(v);
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), v));
			if (extraLift > 0.0f) {
				sp.teleportTo(sp.getX(), Math.max(sp.getY(), this.grabBaseY + 1.2), sp.getZ());
			}
		}
		this.grabbedPlayerId = null;
		this.grabTicks = 0;
		this.lastSlamCycle = -1;
		this.buryImpacted = false;
		this.entityData.set(DATA_GRAB_MODE, MODE_NONE);
		this.entityData.set(DATA_GRAB_PHASE, 0.0f);
	}

	private void pushMotion(ServerPlayer sp, Vec3 v) {
		sp.setDeltaMovement(v);
		sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), v));
	}

	private void holdPlayer(ServerPlayer sp, double tx, double ty, double tz) {
		sp.setNoGravity(true);
		sp.fallDistance = 0.0f;
		// Move inside melee reach of the Kraken so the player can always slash free!
		if (sp.level() instanceof ServerLevel sl) {
			sp.teleportTo(sl, tx, ty, tz, Set.of(), sp.getYRot(), sp.getXRot(), false);
		}
		pushMotion(sp, Vec3.ZERO);
	}

	@Override
	public void tick() {
		super.tick();
		this.setAirSupply(this.getMaxAirSupply());
		if (!(this.level() instanceof ServerLevel level)) {
			return;
		}
		this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
		if (this.isNoAi()) {
			return;
		}

		// ONE-TIME PHASE 2 TRANSITION at 50% HP: crawls onto land, breaks walls & buries player 10 blocks deep!
		if (!isPhaseTwo() && this.getHealth() <= this.getMaxHealth() * 0.5f) {
			enterPhaseTwo(level);
		}

		// Regenerate severed tentacles after 18s
		for (int i = 0; i < 8; i++) {
			if (this.armRegenTicks[i] > 0 && --this.armRegenTicks[i] == 0) {
				setArmSevered(i, false);
				level.sendParticles(ParticleTypes.BUBBLE, this.getX(), this.getY() + 1.5, this.getZ(), 24, 3.0, 1.5, 3.0, 0.08);
			}
		}

		// Whirlpool foam ring
		if (this.tickCount % 3 == 0) {
			double ang = this.tickCount * 0.22;
			for (int k = 0; k < 3; k++) {
				double a = ang + k * (Math.PI * 2.0 / 3.0);
				double r = 4.2 + Math.sin(this.tickCount * 0.1 + k) * 0.8;
				level.sendParticles(ParticleTypes.SPLASH, this.getX() + Math.cos(a) * r, this.getY() + 0.6, this.getZ() + Math.sin(a) * r, 2, 0.35, 0.2, 0.35, 0.06);
				level.sendParticles(ParticleTypes.BUBBLE, this.getX() + Math.cos(a) * r, this.getY() + 0.3, this.getZ() + Math.sin(a) * r, 2, 0.3, 0.2, 0.3, 0.03);
			}
		}

		// Buoyancy in water; in Phase 2 Kraken crawls relentlessly across DRY LAND with its 8 tentacles!
		BlockPos center = this.blockPosition();
		boolean inWater = this.isInWater() || level.getFluidState(center).is(FluidTags.WATER);
		boolean waterAbove = level.getFluidState(center.above(2)).is(FluidTags.WATER);
		boolean p2 = isPhaseTwo();
		this.setNoGravity(!p2 || inWater);
		double buoyY;
		if (waterAbove) {
			buoyY = 0.08;
		} else if (!p2) {
			buoyY = (!inWater && !this.onGround()) ? -0.10 : 0.0;
		} else {
			buoyY = this.getDeltaMovement().y; // gravity handles land crawling cleanly!
		}

		// Handle Stun state after tentacle severed
		if (this.stunTicks > 0) {
			this.stunTicks--;
			if (this.stunTicks == 0) {
				this.entityData.set(DATA_STUNNED, false);
			}
			this.setDeltaMovement(this.getDeltaMovement().x * 0.8, buoyY, this.getDeltaMovement().z * 0.8);
			if (this.tickCount % 4 == 0) {
				level.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 2.5, this.getZ(), 8, 2.0, 1.0, 2.0, 0.05);
			}
			return;
		}

		// Active Grab Sequences (TENTACLE SLAM or MOUTH DEVOUR)
		int mode = getGrabMode();
		if (mode != MODE_NONE && this.grabbedPlayerId != null) {
			Entity e = level.getEntity(this.grabbedPlayerId);
			if (!(e instanceof ServerPlayer sp) || !sp.isAlive() || sp.isCreative() || sp.isSpectator()) {
				releaseGrab(null, Vec3.ZERO, 0.0f);
				return;
			}
			this.setDeltaMovement(0.0, buoyY * 0.5, 0.0);
			if (mode == MODE_SLAM) {
				tickTentacleSlam(level, sp);
			} else if (mode == MODE_DEVOUR) {
				tickMouthDevour(level, sp);
			} else if (mode == MODE_BURY_SLAM) {
				tickBurySlam(level, sp);
			}
			return;
		}

		Player target = level.getNearestPlayer(this, 52.0);
		if (target == null || target.isCreative() || target.isSpectator()) {
			Vec3 cur = this.getDeltaMovement();
			this.setDeltaMovement(cur.x * 0.85, buoyY, cur.z * 0.85);
			return;
		}

		double dx = target.getX() - this.getX();
		double dz = target.getZ() - this.getZ();
		float lookYaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
		this.setYRot(lookYaw);
		this.yBodyRot = lookYaw;
		this.yHeadRot = lookYaw;

		double dist = Math.hypot(dx, dz);
		Vec3 cur = this.getDeltaMovement();
		if (dist > 5.5 && (inWater || p2)) {
			double speed = p2 ? (inWater ? 0.28 : 0.25) : 0.22;
			double mx = (dx / dist) * speed;
			double mz = (dz / dist) * speed;
			double my = buoyY;
			// Phase 2 land climbing & heavy stomping steps!
			if (p2 && !inWater) {
				if (this.horizontalCollision && this.onGround()) {
					my = 0.44;
				}
				if (this.tickCount % 12 == 0) {
					level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_STEP, SoundSource.HOSTILE, 2.0f, 0.55f);
					level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, this.getX(), this.getY() + 0.2, this.getZ(), 5, 2.2, 0.2, 2.2, 0.03);
				}
			}
			this.setDeltaMovement(cur.x * 0.76 + mx * 0.24, my, cur.z * 0.76 + mz * 0.24);
		} else {
			this.setDeltaMovement(cur.x * 0.82, buoyY, cur.z * 0.82);
		}

		// PHASE 2: SMASH STRAIGHT THROUGH WALLS in front of Kraken (obsidian & bedrock hold naturally!)
		if (p2 && this.tickCount % 6 == 0) {
			smashWallsAhead(level, dx / Math.max(0.1, dist), dz / Math.max(0.1, dist));
		}

		// Smash nearby boats continuously!
		if (--this.boatCd <= 0 && dist <= 22.0) {
			this.boatCd = 65;
			List<AbstractBoat> boats = level.getEntitiesOfClass(AbstractBoat.class, this.getBoundingBox().inflate(20.0));
			for (AbstractBoat boat : boats) {
				boat.ejectPassengers();
				boat.hurtServer(level, level.damageSources().mobAttack(this), 100.0f);
				level.sendParticles(ParticleTypes.SPLASH, boat.getX(), boat.getY() + 0.5, boat.getZ(), 32, 1.2, 0.7, 1.2, 0.14);
			}
		}

		// Choose between signature TENTACLE SLAM and MOUTH DEVOUR!
		if (--this.actionCd <= 0 && dist <= 16.0 && target instanceof ServerPlayer sp) {
			List<Integer> intact = new ArrayList<>();
			for (int i = 0; i < 8; i++) {
				if (!isArmSevered(i)) intact.add(i);
			}
			if (intact.isEmpty()) {
				// All arms severed — desperate ink blast!
				this.actionCd = 70;
				triggerInkCloud(level);
				return;
			}
			int chosenArm = intact.get(this.getRandom().nextInt(intact.size()));
			this.grabbedPlayerId = sp.getUUID();
			this.grabTicks = 0;
			this.lastSlamCycle = -1;
			this.buryImpacted = false;
			this.grabBaseY = Math.min(sp.getY(), this.getY() + 0.4);
			this.entityData.set(DATA_GRAB_ARM, chosenArm);

			int pick = p2 ? (this.attackCycle++ % 3) : (this.attackCycle++ % 2);
			if (p2 && (!inWater || pick == 2)) {
				// Phase 2 signature attack: hoist high & slam player 10 BLOCKS DEEP into the ground!
				this.grabTentacleHp = 30.0f;
				this.entityData.set(DATA_GRAB_MODE, MODE_BURY_SLAM);
				level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 2.4f, 0.38f);
			} else if (pick == 1) {
				this.grabTentacleHp = 26.0f;
				this.entityData.set(DATA_GRAB_MODE, MODE_DEVOUR);
				level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 2.2f, 0.45f);
			} else {
				this.grabTentacleHp = 28.0f;
				this.entityData.set(DATA_GRAB_MODE, MODE_SLAM);
				level.playSound(null, this.blockPosition(), SoundEvents.ELDER_GUARDIAN_AMBIENT, SoundSource.HOSTILE, 2.0f, 0.45f);
			}
			return;
		}

		// Blinding Abyssal Ink Cloud
		if (--this.inkCd <= 0 && dist <= 19.0) {
			this.inkCd = 185;
			triggerInkCloud(level);
		}
	}

	private void tickTentacleSlam(ServerLevel level, ServerPlayer sp) {
		this.grabTicks++;
		// 3 brutal lift-and-slam cycles (~1.7s each = 102 ticks total unless cut free!)
		int cycleLen = 34;
		int cycle = this.grabTicks / cycleLen;
		float u = (this.grabTicks % cycleLen) / (float) cycleLen; // 0..1

		// 0.0..0.55 = Lift high into the air (+6.2 blocks)
		// 0.55..0.72 = Ominous peak pause
		// 0.72..0.88 = VIOLENT SLAM STRAIGHT INTO GROUND/WATER!
		// 0.88..1.00 = Impact recoil
		float heightFactor;
		if (u < 0.55f) {
			heightFactor = u / 0.55f;
		} else if (u < 0.72f) {
			heightFactor = 1.0f;
		} else if (u < 0.88f) {
			float d = (u - 0.72f) / 0.16f;
			heightFactor = 1.0f - d * d;
		} else {
			heightFactor = 0.0f;
		}
		this.entityData.set(DATA_GRAB_PHASE, heightFactor);

		// Hold player right in front of Kraken within melee reach (~3.9m from center; hitbox radius is 2.4m -> ~1.5m gap!)
		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
		Vec3 side = new Vec3(-fwd.z, 0.0, fwd.x).scale(Math.sin(this.grabTicks * 0.15) * 0.8);
		double tx = this.getX() + fwd.x * 3.9 + side.x;
		double tz = this.getZ() + fwd.z * 3.9 + side.z;
		double ty = this.grabBaseY + 0.35 + heightFactor * 6.0;
		holdPlayer(sp, tx, ty, tz);

		// Drip ink & water off the grabbing tentacle
		if (this.tickCount % 4 == 0) {
			level.sendParticles(ParticleTypes.SPLASH, tx, ty + 0.8, tz, 4, 0.25, 0.3, 0.25, 0.04);
		}

		// SLAM impact moment!
		if (u >= 0.88f && cycle != this.lastSlamCycle) {
			this.lastSlamCycle = cycle;
			level.playSound(null, sp.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.HOSTILE, 2.4f, 0.52f);
			level.sendParticles(ParticleTypes.SPLASH, tx, this.grabBaseY + 0.4, tz, 42, 2.0, 0.6, 2.0, 0.22);
			level.sendParticles(ParticleTypes.EXPLOSION, tx, this.grabBaseY + 0.6, tz, 2, 0.6, 0.3, 0.6, 0.0);
			level.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, tx, this.grabBaseY + 0.4, tz, 2, 0.6, 0.1, 0.6, 0.0);
			sp.hurtServer(level, level.damageSources().mobAttack(this), 6.5f);
		}

		if (this.grabTicks >= cycleLen * 3) {
			// Finished 3 slams — fling player outward!
			releaseGrab(sp, new Vec3(fwd.x * 0.9, 0.55, fwd.z * 0.9), 1.0f);
			this.actionCd = 120;
		}
	}

	private void tickMouthDevour(ServerLevel level, ServerPlayer sp) {
		this.grabTicks++;
		int maxTicks = 82; // ~4.1 seconds of desperate cutting to escape the gaping beak!
		float progress = Mth.clamp(this.grabTicks / (float) maxTicks, 0.0f, 1.0f);
		this.entityData.set(DATA_GRAB_PHASE, progress);

		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
		// Slowly drag player closer straight into the gaping abyssal mouth!
		double pullDist = 4.6 - progress * 2.4; // 4.6m -> 2.2m right inside the beak!
		double tx = this.getX() + fwd.x * pullDist;
		double tz = this.getZ() + fwd.z * pullDist;
		double ty = this.getY() + 1.0 + Math.sin(this.grabTicks * 0.25) * 0.25;
		holdPlayer(sp, tx, ty, tz);

		// Swirling sucking vortex particles into the maw!
		if (this.tickCount % 2 == 0) {
			level.sendParticles(ParticleTypes.SQUID_INK, tx, ty + 0.6, tz, 5, 0.35, 0.35, 0.35, 0.03);
			level.sendParticles(ParticleTypes.BUBBLE, this.getX() + fwd.x * 2.2, this.getY() + 1.2, this.getZ() + fwd.z * 2.2, 4, 0.4, 0.4, 0.4, 0.04);
		}
		if (this.grabTicks % 18 == 0) {
			level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2.0f, 0.65f + progress * 0.55f);
		}

		// CHOMP! Reached the jaws!
		if (this.grabTicks >= maxTicks) {
			level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.HOSTILE, 2.5f, 0.55f);
			level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EAT.value(), SoundSource.HOSTILE, 2.2f, 0.45f);
			level.sendParticles(ParticleTypes.SQUID_INK, this.getX() + fwd.x * 2.2, this.getY() + 1.4, this.getZ() + fwd.z * 2.2, 65, 1.4, 1.2, 1.4, 0.16);
			sp.hurtServer(level, level.damageSources().mobAttack(this), 16.0f);
			sp.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0));
			sp.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0));
			sp.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1));
			// Violently spit player back out into the sea!
			releaseGrab(sp, new Vec3(fwd.x * 1.85, 0.72, fwd.z * 1.85), 1.5f);
			this.actionCd = 135;
		}
	}

	private void enterPhaseTwo(ServerLevel level) {
		this.entityData.set(DATA_PHASE_TWO, true);
		this.bossEvent.setColor(BossEvent.BossBarColor.RED);
		// Regrow all severed tentacles for the furious land-assault phase!
		this.entityData.set(DATA_SEVERED_MASK, 0);
		for (int i = 0; i < 8; i++) {
			this.armRegenTicks[i] = 0;
		}
		this.stunTicks = 0;
		this.entityData.set(DATA_STUNNED, false);
		this.actionCd = 35;

		level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 2.8f, 0.42f);
		level.playSound(null, this.blockPosition(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.HOSTILE, 2.4f, 0.5f);
		level.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 2.2f, 0.65f);
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 2.5, this.getZ(), 2, 1.0, 0.5, 1.0, 0.0);
		level.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 2.0, this.getZ(), 95, 4.5, 2.5, 4.5, 0.18);
		level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY() + 1.0, this.getZ(), 4, 2.5, 0.5, 2.5, 0.0);
	}

	private void smashWallsAhead(ServerLevel level, double dirX, double dirZ) {
		int broken = 0;
		int cx = Mth.floor(this.getX() + dirX * 2.6);
		int cz = Mth.floor(this.getZ() + dirZ * 2.6);
		int baseY = Mth.floor(this.getY());
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				for (int dy = 0; dy <= 5; dy++) {
					if (broken >= 10) {
						return;
					}
					BlockPos p = new BlockPos(cx + dx, baseY + dy, cz + dz);
					var state = level.getBlockState(p);
					if (state.isAir() || !state.getFluidState().isEmpty()) {
						continue;
					}
					float hard = state.getDestroySpeed(level, p);
					// Obsidian (50) and Bedrock (-1) naturally withstand the Kraken!
					if (hard < 0.0f || hard >= 50.0f) {
						continue;
					}
					level.destroyBlock(p, false);
					broken++;
					if (broken == 1) {
						level.playSound(null, p, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 1.8f, 0.45f);
						level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 8, 1.2, 1.0, 1.2, 0.05);
					}
				}
			}
		}
	}

	private void tickBurySlam(ServerLevel level, ServerPlayer sp) {
		this.grabTicks++;
		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
		double impactX = this.getX() + fwd.x * 4.2;
		double impactZ = this.getZ() + fwd.z * 4.2;

		// 0..38: Hoist player high overhead (+9 blocks!)
		// 38..48: Violent meteor throw straight into the ground!
		// 48: EXCAVATE 10-BLOCK-DEEP CRATER & SLAM PLAYER TO THE BOTTOM!
		if (this.grabTicks <= 38) {
			float f = this.grabTicks / 38.0f;
			this.entityData.set(DATA_GRAB_PHASE, f);
			double ty = this.grabBaseY + 0.5 + f * 9.0;
			holdPlayer(sp, impactX, ty, impactZ);
			if (this.grabTicks % 10 == 0) {
				level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2.0f, 0.6f + f * 0.7f);
			}
			level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, impactX, this.grabBaseY + 0.4, impactZ, 2, 0.8, 0.1, 0.8, 0.04);
		} else if (this.grabTicks < 48) {
			float d = (this.grabTicks - 38) / 10.0f;
			this.entityData.set(DATA_GRAB_PHASE, 1.0f - d * d);
			double ty = this.grabBaseY + 9.5 * (1.0 - d * d);
			holdPlayer(sp, impactX, ty, impactZ);
		} else if (!this.buryImpacted) {
			this.buryImpacted = true;
			int ix = Mth.floor(impactX);
			int iz = Mth.floor(impactZ);
			int surfaceY = Mth.floor(this.grabBaseY);
			// Find actual ground beneath impact if water is underneath
			while (surfaceY > level.getMinY() + 14 && (level.getBlockState(new BlockPos(ix, surfaceY, iz)).isAir()
					|| !level.getBlockState(new BlockPos(ix, surfaceY, iz)).getFluidState().isEmpty())) {
				surfaceY--;
			}

			// Carve a brutal jagged shaft 10 BLOCKS DEEP straight down!
			int targetDepth = 0;
			for (int d = 0; d < 10; d++) {
				int y = surfaceY - d;
				if (y <= level.getMinY() + 3) {
					break;
				}
				boolean carvedLayer = false;
				int rad = (d < 2 || d >= 8) ? 1 : 0; // wide crater rim & small pocket at bottom so player isn't suffocated inside a wall
				for (int ox = -rad; ox <= rad; ox++) {
					for (int oz = -rad; oz <= rad; oz++) {
						BlockPos cp = new BlockPos(ix + ox, y, iz + oz);
						var st = level.getBlockState(cp);
						float hard = st.getDestroySpeed(level, cp);
						if (hard < 0.0f || hard >= 50.0f) {
							continue; // bedrock & obsidian block excavation naturally
						}
						level.destroyBlock(cp, false);
						carvedLayer = true;
					}
				}
				// Guarantee central shaft column is clear for the player's body
				BlockPos core = new BlockPos(ix, y, iz);
				var coreSt = level.getBlockState(core);
				float coreHard = coreSt.getDestroySpeed(level, core);
				if (coreHard >= 0.0f && coreHard < 50.0f) {
					level.destroyBlock(core, false);
					targetDepth = d + 1;
					carvedLayer = true;
				}
				if (!carvedLayer) {
					break;
				}
			}

			int finalY = surfaceY - Math.max(0, targetDepth - 1);
			// Ensure 2-block headroom pocket at bottom
			BlockPos head = new BlockPos(ix, finalY + 1, iz);
			if (level.getBlockState(head).getDestroySpeed(level, head) >= 0.0f && level.getBlockState(head).getDestroySpeed(level, head) < 50.0f) {
				level.destroyBlock(head, false);
			}

			// Massive crater audiovisuals!
			level.playSound(null, new BlockPos(ix, surfaceY, iz), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.HOSTILE, 3.0f, 0.42f);
			level.playSound(null, new BlockPos(ix, surfaceY, iz), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2.2f, 0.55f);
			level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, ix + 0.5, surfaceY + 0.5, iz + 0.5, 2, 0.8, 0.5, 0.8, 0.0);
			level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, ix + 0.5, surfaceY + 1.0, iz + 0.5, 35, 1.8, 1.8, 1.8, 0.12);
			level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, ix + 0.5, surfaceY + 0.6, iz + 0.5, 3, 1.2, 0.4, 1.2, 0.0);

			// SLAM player straight down to the bottom of the 10-block pit!
			sp.setNoGravity(false);
			sp.fallDistance = 0.0f;
			sp.teleportTo(ix + 0.5, finalY, iz + 0.5);
			pushMotion(sp, new Vec3(0.0, -1.2, 0.0));
			sp.hurtServer(level, level.damageSources().mobAttack(this), 11.0f);
			sp.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 45, 0));
			sp.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
			sp.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1));

			this.grabbedPlayerId = null;
			this.grabTicks = 0;
			this.buryImpacted = false;
			this.entityData.set(DATA_GRAB_MODE, MODE_NONE);
			this.entityData.set(DATA_GRAB_PHASE, 0.0f);
			this.actionCd = 115;
		}
	}

	private void triggerInkCloud(ServerLevel level) {
		level.playSound(null, this.blockPosition(), SoundEvents.GLOW_SQUID_SQUIRT, SoundSource.HOSTILE, 2.6f, 0.35f);
		level.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 2.2, this.getZ(), 75, 5.0, 2.5, 5.0, 0.08);
		for (Player p : level.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(15.0), pl -> !pl.isCreative() && !pl.isSpectator())) {
			p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 90, 0));
		}
	}

	@Override
	public void die(DamageSource source) {
		if (this.level() instanceof ServerLevel level && this.grabbedPlayerId != null) {
			Entity e = level.getEntity(this.grabbedPlayerId);
			if (e instanceof ServerPlayer sp) {
				releaseGrab(sp, new Vec3(0.0, 0.4, 0.0), 1.0f);
			}
		}
		super.die(source);
		if (this.level() instanceof ServerLevel level) {
			this.spawnAtLocation(level, new ItemStack(ModItems.ABYSSAL_TENTACLE));
			this.spawnAtLocation(level, new ItemStack(Items.HEART_OF_THE_SEA));
			this.spawnAtLocation(level, new ItemStack(Items.TRIDENT));
			this.spawnAtLocation(level, new ItemStack(Items.DIAMOND, 3));
			this.spawnAtLocation(level, new ItemStack(Items.CRYING_OBSIDIAN, 2));
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		if (this.level() instanceof ServerLevel level && this.grabbedPlayerId != null) {
			Entity e = level.getEntity(this.grabbedPlayerId);
			if (e instanceof ServerPlayer sp) {
				sp.setNoGravity(false);
			}
			this.grabbedPlayerId = null;
		}
		super.remove(reason);
	}

	@Override
	protected float getSoundVolume() {
		return 2.0f;
	}

	@Override
	public float getVoicePitch() {
		return 0.42f;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.WARDEN_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.GLOW_SQUID_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ELDER_GUARDIAN_DEATH;
	}
}

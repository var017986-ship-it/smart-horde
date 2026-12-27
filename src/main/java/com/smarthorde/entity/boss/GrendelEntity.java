package com.smarthorde.entity.boss;

import com.smarthorde.entity.SymbioteEntity;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import com.smarthorde.registry.ModSounds;
import com.smarthorde.system.SymbioteHiveManager;
import com.smarthorde.system.SymbiotePlayerManager;
import com.smarthorde.system.SymbioteSpecies;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Ancient Symbiote Dragon Boss: Grendel (Грендель, 900 HP).
 * - Hostless primordial black-crimson dragon forged from the Living Abyss.
 * - Orbits dynamically 10-20 blocks above terrain/target and swoops down for heavy wing-slams.
 * - Sweeps cones of dark Living Abyss plasma flame (14 dmg + Wither II + Darkness + lingering pools).
 * - Rains glowing Symbiote spores or hatches live free black/red Symbiotes beneath its wings.
 * - Weak to Anti-Venom (VAR_WHITE): takes 1.8x damage from players bonded with Anti-Venom.
 * - Drops the Abyss Seal (ModItems.ABYSS_SEAL) to summon God Knull.
 */
public class GrendelEntity extends Monster {
	private static final EntityDataAccessor<Boolean> DATA_BREATHING =
			SynchedEntityData.defineId(GrendelEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_DIVING =
			SynchedEntityData.defineId(GrendelEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Float> DATA_FLAP_SPEED =
			SynchedEntityData.defineId(GrendelEntity.class, EntityDataSerializers.FLOAT);

	private static final DustParticleOptions CRIMSON_DUST = new DustParticleOptions(0xFFC8141E, 2.4f);
	private static final DustParticleOptions VOID_DUST = new DustParticleOptions(0xFF0A0A12, 2.8f);
	private static final DustParticleOptions BREATH_CRIMSON = new DustParticleOptions(0xFFE01828, 2.9f);
	private static final DustParticleOptions BREATH_VOID = new DustParticleOptions(0xFF090910, 3.2f);
	private static final DustParticleOptions ANTI_VENOM_DUST = new DustParticleOptions(0xFFF2F6FF, 1.9f);

	private final ServerBossEvent bossEvent = new ServerBossEvent(
			UUID.randomUUID(),
			Component.literal("§4§lГРЕНДЕЛЬ — Симбиот-Дракон Бездны"),
			BossEvent.BossBarColor.RED,
			BossEvent.BossBarOverlay.NOTCHED_10
	);

	private double anchorY = 80.0;
	private boolean anchorInitialized = false;
	private float orbitAngle = 0.0f;
	private int diveCd = 135;
	private int diveTicks = 0;
	private boolean diveImpacted = false;
	private Vec3 diveTargetPos = Vec3.ZERO;
	private int breathTicks = 0;
	private int breathHitCd = 0;
	private Vec3 breathAimDir = new Vec3(0.0, -0.35, 1.0);
	private final Set<UUID> diveHitTargets = new HashSet<>();

	public GrendelEntity(EntityType<? extends GrendelEntity> type, Level level) {
		super(type, level);
		this.xpReward = 500;
		this.setNoGravity(true);
		this.bossEvent.setDarkenScreen(true);
		this.bossEvent.setCreateWorldFog(true);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 900.0)
				.add(Attributes.ATTACK_DAMAGE, 16.0)
				.add(Attributes.ARMOR, 14.0)
				.add(Attributes.ARMOR_TOUGHNESS, 8.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
				.add(Attributes.MOVEMENT_SPEED, 0.42)
				.add(Attributes.FOLLOW_RANGE, 96.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_BREATHING, false);
		builder.define(DATA_DIVING, false);
		builder.define(DATA_FLAP_SPEED, 1.0f);
	}

	public boolean isBreathing() {
		return this.entityData.get(DATA_BREATHING);
	}

	public boolean isDiving() {
		return this.entityData.get(DATA_DIVING);
	}

	public float getFlapSpeed() {
		return this.entityData.get(DATA_FLAP_SPEED);
	}

	@Override
	public boolean fireImmune() {
		return true;
	}

	@Override
	public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return false;
	}

	@Override
	public boolean canBeLeashed() {
		return false;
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
		if (source.is(DamageTypeTags.IS_FIRE)) {
			this.clearFire();
			return false;
		}
		if (source.getEntity() instanceof ServerPlayer sp
				&& SymbiotePlayerManager.getSymbiote(level, sp) == SymbioteSpecies.VAR_WHITE) {
			amount *= 1.8f;
			level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.8, this.getZ(), 18, 1.4, 1.1, 1.4, 0.14);
			level.sendParticles(ANTI_VENOM_DUST, this.getX(), this.getY() + 1.8, this.getZ(), 16, 1.3, 1.0, 1.3, 0.08);
			level.playSound(null, this.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 0.9f, 1.75f);
		}
		if (source.getEntity() instanceof LivingEntity attacker && attacker != this && attacker.isAlive()
				&& !(attacker instanceof SymbioteEntity)) {
			this.setTarget(attacker);
		}
		return super.hurtServer(level, source, amount);
	}

	@Override
	public void tick() {
		super.tick();
		this.setNoGravity(true);
		this.resetFallDistance();
		if (this.isOnFire()) {
			this.clearFire();
		}
		if (this.hasEffect(MobEffects.WITHER)) {
			this.removeEffect(MobEffects.WITHER);
		}
		if (this.hasEffect(MobEffects.DARKNESS)) {
			this.removeEffect(MobEffects.DARKNESS);
		}
		if (!(this.level() instanceof ServerLevel sl) || !this.isAlive()) {
			return;
		}
		if (!this.anchorInitialized) {
			this.anchorY = this.getY();
			this.anchorInitialized = true;
		}

		// Trailing Living Abyss droplets off Grendel's colossal wings & spine
		if (this.tickCount % 2 == 0) {
			float yawRad = this.getYRot() * Mth.DEG_TO_RAD;
			double rightX = Math.cos(yawRad);
			double rightZ = Math.sin(yawRad);
			double wingSpread = 4.6;
			sl.sendParticles(CRIMSON_DUST,
					this.getX() + rightX * wingSpread, this.getY() + 1.6, this.getZ() + rightZ * wingSpread,
					1, 0.45, 0.35, 0.45, 0.02);
			sl.sendParticles(VOID_DUST,
					this.getX() - rightX * wingSpread, this.getY() + 1.6, this.getZ() - rightZ * wingSpread,
					1, 0.45, 0.35, 0.45, 0.02);
			if (this.tickCount % 4 == 0) {
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
						this.getX(), this.getY() + 1.4, this.getZ(),
						2, 1.2, 0.7, 1.2, 0.03);
			}
		}
	}

	@Override
	protected void customServerAiStep(ServerLevel sl) {
		super.customServerAiStep(sl);
		this.bossEvent.setProgress(Mth.clamp(this.getHealth() / this.getMaxHealth(), 0.0f, 1.0f));

		LivingEntity target = acquireTarget(sl);

		if (this.diveCd > 0) this.diveCd--;
		if (this.breathHitCd > 0) this.breathHitCd--;

		int flapInterval = this.diveTicks > 0 ? 18 : (this.breathTicks > 0 ? 16 : 24);
		if (this.tickCount % flapInterval == 0) {
			sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.HOSTILE, 2.4f, 0.68f);
		}

		if (target == null) {
			this.entityData.set(DATA_BREATHING, false);
			this.entityData.set(DATA_DIVING, false);
			this.entityData.set(DATA_FLAP_SPEED, 0.85f);
			this.breathTicks = 0;
			this.diveTicks = 0;
			tickIdleOrbit(sl);
			return;
		}

		// Start dark flame breath sweep every 90 ticks when target is within 36 blocks
		if (this.tickCount % 90 == 0 && this.diveTicks <= 0 && this.breathTicks <= 0 && this.distanceTo(target) <= 36.0) {
			this.breathTicks = 26;
			this.breathHitCd = 0;
			this.entityData.set(DATA_BREATHING, true);
			Vec3 head = getJawPosition();
			Vec3 aim = target.getBoundingBox().getCenter().subtract(head);
			this.breathAimDir = aim.lengthSqr() > 0.01 ? aim.normalize() : this.getLookAngle();
			sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_SHOOT, SoundSource.HOSTILE, 3.2f, 0.62f);
			sl.playSound(null, this.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 2.6f, 0.55f);
			sl.playSound(null, this.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE, 2.4f, 0.58f);
		}

		// Spore rain every 200 ticks during active combat
		if (this.tickCount % 200 == 0) {
			performSporeRain(sl);
		}

		// Wing-slam swoop every 120-160 ticks
		if (this.diveCd <= 0 && this.diveTicks <= 0 && this.breathTicks <= 0 && this.distanceTo(target) <= 44.0) {
			this.diveCd = 120 + sl.getRandom().nextInt(41);
			this.diveTicks = 44;
			this.diveImpacted = false;
			this.diveHitTargets.clear();
			this.diveTargetPos = target.position().add(0.0, 1.0, 0.0);
			this.entityData.set(DATA_DIVING, true);
			this.entityData.set(DATA_FLAP_SPEED, 1.55f);
			sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 3.0f, 0.58f);
			sl.playSound(null, this.blockPosition(), ModSounds.MIMIC_LUNGE, SoundSource.HOSTILE, 2.2f, 0.65f);
		}

		if (this.diveTicks > 0) {
			tickSwoopDive(sl, target);
		} else {
			this.entityData.set(DATA_DIVING, false);
			this.entityData.set(DATA_FLAP_SPEED, this.breathTicks > 0 ? 1.35f : 1.0f);
			tickCombatOrbit(sl, target);
		}

		if (this.breathTicks > 0) {
			tickBreathAttack(sl, target);
		} else {
			this.entityData.set(DATA_BREATHING, false);
		}
	}

	private LivingEntity acquireTarget(ServerLevel sl) {
		LivingEntity current = this.getTarget();
		if (current != null && current.isAlive() && this.distanceToSqr(current) <= 96.0 * 96.0) {
			if (!(current instanceof Player p) || (!p.isCreative() && !p.isSpectator())) {
				return current;
			}
		}
		ServerPlayer nearest = null;
		double bestSq = 88.0 * 88.0;
		for (ServerPlayer sp : sl.players()) {
			if (!sp.isAlive() || sp.isCreative() || sp.isSpectator()) continue;
			double dSq = sp.distanceToSqr(this);
			if (dSq < bestSq) {
				bestSq = dSq;
				nearest = sp;
			}
		}
		this.setTarget(nearest);
		return nearest;
	}

	private double resolveSafeGroundY(ServerLevel sl, double x, double z, double fallbackY) {
		int gy = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
		if (gy <= sl.getMinY() + 2) {
			return fallbackY;
		}
		return gy;
	}

	private void tickIdleOrbit(ServerLevel sl) {
		this.orbitAngle += 0.028f;
		double desiredX = this.getX() + Math.cos(this.orbitAngle) * 8.0;
		double desiredZ = this.getZ() + Math.sin(this.orbitAngle) * 8.0;
		double baseY = resolveSafeGroundY(sl, desiredX, desiredZ, this.anchorY);
		double desiredY = baseY + 14.0 + Math.sin(this.tickCount * 0.04) * 3.5;
		Vec3 desiredVel = new Vec3(
				Math.cos(this.orbitAngle + Math.PI * 0.5) * 0.32,
				Mth.clamp((desiredY - this.getY()) * 0.08, -0.25, 0.25),
				Math.sin(this.orbitAngle + Math.PI * 0.5) * 0.32
		);
		applySmoothFlight(desiredVel, null);
	}

	private void tickCombatOrbit(ServerLevel sl, LivingEntity target) {
		this.orbitAngle += this.breathTicks > 0 ? 0.022f : 0.042f;
		double radius = this.breathTicks > 0 ? 18.0 : 16.5 + Math.sin(this.tickCount * 0.03) * 4.0;
		double tx = target.getX() + Math.cos(this.orbitAngle) * radius;
		double tz = target.getZ() + Math.sin(this.orbitAngle) * radius;
		double groundY = resolveSafeGroundY(sl, tx, tz, Math.max(target.getY(), this.anchorY));
		double baseY = Math.max(groundY, target.getY());
		double hoverOffset = 14.0 + Math.sin(this.tickCount * 0.045) * 3.5 + Math.cos(this.tickCount * 0.025) * 2.0;
		double ty = baseY + Mth.clamp(hoverOffset, 10.0, 20.0);

		Vec3 toDesired = new Vec3(tx - this.getX(), ty - this.getY(), tz - this.getZ());
		double dist = toDesired.length();
		double maxSpeed = this.breathTicks > 0 ? 0.36 : 0.62;
		Vec3 desiredVel = dist > 0.2 ? toDesired.scale(Math.min(maxSpeed, dist * 0.09) / dist) : Vec3.ZERO;
		applySmoothFlight(desiredVel, this.breathTicks > 0 ? target.getBoundingBox().getCenter() : null);
	}

	private void tickSwoopDive(ServerLevel sl, LivingEntity target) {
		this.diveTicks--;
		if (this.diveTicks > 20 && !this.diveImpacted) {
			// Actively track slightly toward player while diving down fast
			this.diveTargetPos = this.diveTargetPos.lerp(target.position().add(0.0, 1.0, 0.0), 0.16);
			Vec3 toTarget = this.diveTargetPos.subtract(this.position());
			double dist = toTarget.length();
			Vec3 desiredVel = dist > 0.1 ? toTarget.scale(Math.min(1.18, Math.max(0.75, dist * 0.14)) / dist) : Vec3.ZERO;
			applySmoothFlight(desiredVel, this.diveTargetPos);

			sl.sendParticles(BREATH_CRIMSON, this.getX(), this.getY() + 1.5, this.getZ(), 4, 1.6, 0.9, 1.6, 0.08);
			sl.sendParticles(VOID_DUST, this.getX(), this.getY() + 1.5, this.getZ(), 4, 1.8, 0.9, 1.8, 0.06);

			double groundY = resolveSafeGroundY(sl, this.getX(), this.getZ(), target.getY());
			boolean nearTarget = dist <= 5.2;
			boolean nearGround = this.getY() <= groundY + 3.2;
			if (nearTarget || nearGround) {
				triggerWingSlamImpact(sl);
				this.diveImpacted = true;
				this.diveTicks = Math.min(this.diveTicks, 18);
			}
		} else {
			// Pull up steeply back into the sky after wing-slam!
			Vec3 away = this.getLookAngle().multiply(1.0, 0.0, 1.0);
			if (away.lengthSqr() < 0.01) away = new Vec3(1.0, 0.0, 0.0);
			Vec3 climbVel = away.normalize().scale(0.68).add(0.0, 0.52, 0.0);
			applySmoothFlight(climbVel, null);
		}
		if (this.diveTicks <= 0) {
			this.entityData.set(DATA_DIVING, false);
		}
	}

	private void triggerWingSlamImpact(ServerLevel sl) {
		double cx = this.getX(), cy = this.getY() + 1.0, cz = this.getZ();
		sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 3.0f, 0.62f);
		sl.playSound(null, this.blockPosition(), ModSounds.MIMIC_LUNGE, SoundSource.HOSTILE, 2.5f, 0.55f);
		sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.HOSTILE, 3.0f, 0.52f);
		sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, cx, cy, cz, 2, 1.2, 0.5, 1.2, 0.0);
		sl.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0f), cx, cy, cz, 36, 3.5, 0.8, 3.5, 0.16);
		for (int i = 0; i < 28; i++) {
			double a = (Math.PI * 2.0 * i) / 28.0;
			double rx = cx + Math.cos(a) * 6.5;
			double rz = cz + Math.sin(a) * 6.5;
			sl.sendParticles(i % 2 == 0 ? CRIMSON_DUST : VOID_DUST, rx, cy, rz, 2, 0.35, 0.3, 0.35, 0.06);
		}

		AABB hitBox = this.getBoundingBox().inflate(4.5, 2.6, 4.5);
		for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, hitBox,
				e -> e != this && e.isAlive() && !(e instanceof SymbioteEntity))) {
			if (!this.diveHitTargets.add(hit.getUUID())) continue;
			hit.hurtServer(sl, sl.damageSources().mobAttack(this), 18.0f);
			hit.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0));
			Vec3 push = hit.position().subtract(this.position());
			double len = Math.max(0.15, Math.hypot(push.x, push.z));
			Vec3 knock = new Vec3((push.x / len) * 1.95, 0.85, (push.z / len) * 1.95);
			hit.setDeltaMovement(knock);
			if (hit instanceof ServerPlayer sp) {
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), knock));
			}
		}
	}

	private void applySmoothFlight(Vec3 desiredVel, Vec3 lookTarget) {
		Vec3 smoothVel = this.getDeltaMovement().lerp(desiredVel, 0.18);
		this.setDeltaMovement(smoothVel);

		Vec3 orient = (lookTarget != null) ? lookTarget.subtract(this.getEyePosition()) : smoothVel;
		double hLen = Math.hypot(orient.x, orient.z);
		if (hLen > 0.04) {
			float targetYaw = (float) (-Math.atan2(orient.x, orient.z) * Mth.RAD_TO_DEG);
			float newYaw = Mth.rotLerp(0.18f, this.getYRot(), targetYaw);
			this.setYRot(newYaw);
			this.yBodyRot = newYaw;
			this.yHeadRot = newYaw;
		}
		if (orient.lengthSqr() > 0.002) {
			float targetPitch = (float) Mth.clamp(-Math.atan2(orient.y, Math.max(0.05, hLen)) * Mth.RAD_TO_DEG, -42.0, 42.0);
			this.setXRot(Mth.lerp(0.18f, this.getXRot(), targetPitch));
		}
	}

	private Vec3 getJawPosition() {
		Vec3 fwd = Vec3.directionFromRotation(this.getXRot(), this.getYRot());
		return new Vec3(this.getX(), this.getY() + 1.95, this.getZ()).add(fwd.scale(3.6));
	}

	private void tickBreathAttack(ServerLevel sl, LivingEntity target) {
		this.breathTicks--;
		Vec3 head = getJawPosition();
		Vec3 toTarget = target.getBoundingBox().getCenter().subtract(head);
		Vec3 targetDir = toTarget.lengthSqr() > 0.01 ? toTarget.normalize() : this.breathAimDir;
		this.breathAimDir = this.breathAimDir.lerp(targetDir, 0.14).normalize();

		// Dramatic sweeping cone/line of dark Living Abyss plasma flame!
		double sweepYaw = Math.sin(this.breathTicks * 0.36) * 0.18;
		double cos = Math.cos(sweepYaw), sin = Math.sin(sweepYaw);
		Vec3 dir = new Vec3(
				this.breathAimDir.x * cos - this.breathAimDir.z * sin,
				this.breathAimDir.y,
				this.breathAimDir.x * sin + this.breathAimDir.z * cos
		).normalize();

		double maxRange = Math.min(36.0, Math.max(14.0, toTarget.length() + 4.0));
		Vec3 impactPoint = head.add(dir.scale(maxRange));

		for (double d = 1.0; d <= maxRange; d += 1.6) {
			Vec3 pt = head.add(dir.scale(d));
			double spread = 0.25 + (d / maxRange) * 1.45;
			sl.sendParticles(BREATH_CRIMSON, pt.x, pt.y, pt.z, 2, spread * 0.45, spread * 0.35, spread * 0.45, 0.04);
			sl.sendParticles(BREATH_VOID, pt.x, pt.y, pt.z, 1, spread * 0.5, spread * 0.35, spread * 0.5, 0.03);
			if (((int) d) % 3 == 0) {
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pt.x, pt.y, pt.z, 1, spread * 0.35, spread * 0.3, spread * 0.35, 0.04);
				sl.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0f),
						pt.x, pt.y, pt.z, 1, spread * 0.3, spread * 0.25, spread * 0.3, 0.02);
			}
			// Stop beam on solid block impact to place dark-flame pool right on terrain!
			BlockPos bp = BlockPos.containing(pt);
			if (sl.isLoaded(bp) && !sl.getBlockState(bp).isAir() && sl.getBlockState(bp).isSolidRender()) {
				impactPoint = pt.add(0.0, 0.65, 0.0);
				break;
			}
		}

		// Apply damage & Wither II (80t) + Darkness (60t) along the sweeping breath cone
		if (this.breathHitCd <= 0) {
			this.breathHitCd = 10;
			AABB coneBounds = new AABB(head, impactPoint).inflate(3.4);
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, coneBounds,
					e -> e != this && e.isAlive() && !(e instanceof SymbioteEntity))) {
				Vec3 rel = hit.getBoundingBox().getCenter().subtract(head);
				double proj = rel.dot(dir);
				if (proj < 0.0 || proj > maxRange + 2.0) continue;
				Vec3 closest = head.add(dir.scale(proj));
				double coneRadius = 1.6 + (proj / 36.0) * 2.8;
				if (hit.getBoundingBox().getCenter().distanceToSqr(closest) <= coneRadius * coneRadius) {
					hit.hurtServer(sl, sl.damageSources().mobAttack(this), 14.0f);
					hit.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1));
					hit.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
				}
			}
		}

		// Spawn lingering dark-flame AreaEffectCloud pools twice during the sweep!
		if (this.breathTicks == 24 || this.breathTicks == 10) {
			AreaEffectCloud pool = new AreaEffectCloud(sl, impactPoint.x, impactPoint.y, impactPoint.z);
			pool.setOwner(this);
			pool.setRadius(4.2f);
			pool.setDuration(120);
			pool.setWaitTime(8);
			pool.setCustomParticle(CRIMSON_DUST);
			pool.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1));
			pool.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
			sl.addFreshEntity(pool);
			sl.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0f),
					impactPoint.x, impactPoint.y + 0.3, impactPoint.z, 24, 1.8, 0.35, 1.8, 0.06);
		}
	}

	private void performSporeRain(ServerLevel sl) {
		var rng = sl.getRandom();
		float yawRad = this.getYRot() * Mth.DEG_TO_RAD;
		double rightX = Math.cos(yawRad);
		double rightZ = Math.sin(yawRad);

		sl.playSound(null, this.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 2.5f, 0.55f);
		sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.HOSTILE, 2.2f, 0.85f);

		int nearbySymbiotes = sl.getEntitiesOfClass(SymbioteEntity.class, this.getBoundingBox().inflate(48.0), LivingEntity::isAlive).size();
		if (rng.nextFloat() < 0.35f && nearbySymbiotes < 12) {
			SymbioteEntity hatch = ModEntities.SYMBIOTE.create(sl, EntitySpawnReason.EVENT);
			if (hatch != null) {
				int variant = rng.nextBoolean() ? SymbioteSpecies.VAR_BLACK : SymbioteSpecies.VAR_RED;
				hatch.setVariant(variant);
				hatch.setPos(this.getX(), this.getY() - 0.8, this.getZ());
				hatch.setDeltaMovement((rng.nextDouble() - 0.5) * 0.35, -0.25, (rng.nextDouble() - 0.5) * 0.35);
				sl.addFreshEntity(hatch);
				sl.sendParticles(CRIMSON_DUST, this.getX(), this.getY() - 0.3, this.getZ(), 22, 1.2, 0.6, 1.2, 0.12);
				return;
			}
		}

		int dropCount = 2 + rng.nextInt(2); // 2-3 glowing spores beneath wings!
		for (int i = 0; i < dropCount; i++) {
			double sideOffset = (i == 0 ? -3.8 : (i == 1 ? 3.8 : (rng.nextDouble() - 0.5) * 3.0));
			Vec3 dropPos = new Vec3(
					this.getX() + rightX * sideOffset,
					this.getY() + 0.5,
					this.getZ() + rightZ * sideOffset
			);
			int variant = rng.nextBoolean() ? SymbioteSpecies.VAR_BLACK : SymbioteSpecies.VAR_RED;
			SymbioteHiveManager.spawnSporeDrop(sl, dropPos, variant, false);
		}
	}

	private void dropLootSafely(ServerLevel sl, Vec3 dropPos, ItemStack stack, boolean glowing) {
		ItemEntity ie = new ItemEntity(sl, dropPos.x, dropPos.y, dropPos.z, stack);
		ie.setPickUpDelay(10);
		if (glowing) {
			ie.setGlowingTag(true);
		}
		var rng = sl.getRandom();
		ie.setDeltaMovement((rng.nextDouble() - 0.5) * 0.25, 0.32 + rng.nextDouble() * 0.14, (rng.nextDouble() - 0.5) * 0.25);
		sl.addFreshEntity(ie);
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		this.bossEvent.setProgress(0.0f);
		this.bossEvent.removeAllPlayers();
		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}

		sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_DEATH, SoundSource.HOSTILE, 4.0f, 0.72f);
		sl.playSound(null, this.blockPosition(), SoundEvents.WITHER_DEATH, SoundSource.HOSTILE, 3.5f, 0.65f);
		sl.playSound(null, this.blockPosition(), ModSounds.WAR_HORN, SoundSource.HOSTILE, 2.5f, 0.6f);

		sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 1.8, this.getZ(), 5, 2.0, 1.5, 2.0, 0.0);
		sl.sendParticles(CRIMSON_DUST, this.getX(), this.getY() + 1.8, this.getZ(), 60, 3.2, 2.2, 3.2, 0.22);
		sl.sendParticles(VOID_DUST, this.getX(), this.getY() + 1.8, this.getZ(), 60, 3.2, 2.2, 3.2, 0.20);
		sl.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0f),
				this.getX(), this.getY() + 1.8, this.getZ(), 50, 2.8, 1.8, 2.8, 0.18);

		// Avoid losing the progression-critical Abyss Seal over End void!
		Vec3 dropPos = this.position().add(0.0, 1.0, 0.0);
		if (sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(dropPos.x), Mth.floor(dropPos.z)) <= sl.getMinY() + 2) {
			ServerPlayer nearest = null;
			double bestSq = Double.MAX_VALUE;
			for (ServerPlayer sp : sl.players()) {
				double dSq = sp.distanceToSqr(this);
				if (dSq < bestSq) {
					bestSq = dSq;
					nearest = sp;
				}
			}
			if (nearest != null) {
				dropPos = nearest.position().add(0.0, 1.2, 0.0);
			}
		}

		dropLootSafely(sl, dropPos, new ItemStack(ModItems.ABYSS_SEAL, 1), true);
		dropLootSafely(sl, dropPos, new ItemStack(ModItems.BLOOD_SPORE, 2), true);
		dropLootSafely(sl, dropPos, new ItemStack(ModItems.SPORE_BLACK, 2), true);
		dropLootSafely(sl, dropPos, new ItemStack(ModItems.SPORE_RED, 2), true);
		dropLootSafely(sl, dropPos, new ItemStack(Items.NETHERITE_SCRAP, 3), false);

		if (SymbioteHiveManager.getHiveStage(sl) < 4) {
			SymbioteHiveManager.setHiveStage(sl, 4);
		}

		Component defeatMsg = Component.literal("§5§l[ГРЕНДЕЛЬ ПОВЕРЖЕН] §fВыпала §eПечать Бездны§f — отнеси её к Алтарю Налла в Гнезде Бездны!");
		for (ServerPlayer sp : sl.getServer().getPlayerList().getPlayers()) {
			sp.sendSystemMessage(defeatMsg);
		}
	}

	@Override
	public void remove(Entity.RemovalReason reason) {
		super.remove(reason);
		this.bossEvent.removeAllPlayers();
	}
}

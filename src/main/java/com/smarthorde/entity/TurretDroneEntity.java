package com.smarthorde.entity;

import com.smarthorde.entity.meme.BuffVillagerEntity;
import com.smarthorde.entity.meme.SpartanVillagerEntity;
import com.smarthorde.entity.meme.VillageGuardEntity;
import com.smarthorde.entity.projectile.GrenadeProjectileEntity;
import com.smarthorde.registry.ModEntities;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Modular Combat Drone supporting 4 distinct variants:
 *   0 = BULLET   (turret_drone_item)   — rapid 3-round golden tracer bursts (5.5 dmg)
 *   1 = LASER    (laser_drone_item)    — continuous burning ruby laser beam (3.5 dmg/5t + fire)
 *   2 = GRENADE  (grenade_drone_item)  — lobs mini-grenades every 2.1s for AoE blasts
 *   3 = BUZZSAW  (saw_drone_item)      — rushes into melee range & shreds with spinning saw (4.5 dmg/5t!)
 */
public class TurretDroneEntity extends PathfinderMob {
	private static final EntityDataAccessor<Integer> DATA_MODE =
			SynchedEntityData.defineId(TurretDroneEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_DRONE_TYPE =
			SynchedEntityData.defineId(TurretDroneEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_FIRING =
			SynchedEntityData.defineId(TurretDroneEntity.class, EntityDataSerializers.BOOLEAN);

	public static final int TYPE_BULLET = 0;
	public static final int TYPE_LASER = 1;
	public static final int TYPE_GRENADE = 2;
	public static final int TYPE_SAW = 3;

	public static final int MODE_GUARD = 0;
	public static final int MODE_ATTACK_ALL = 1;
	public static final int MODE_HOLD = 2;

	private static final DustParticleOptions RED_LASER = new DustParticleOptions(0xFFFF1820, 1.15f);

	private UUID ownerId;
	private int burstRemaining = 0;
	private int actionCd = 0;
	private int burstCd = 0;
	private UUID currentTargetId = null;

	public TurretDroneEntity(EntityType<? extends TurretDroneEntity> type, Level level) {
		super(type, level);
		this.setNoGravity(true);
		this.noPhysics = false;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 40.0)
				.add(Attributes.ARMOR, 8.0)
				.add(Attributes.MOVEMENT_SPEED, 0.35)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.85)
				.add(Attributes.FOLLOW_RANGE, 28.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_MODE, MODE_GUARD);
		builder.define(DATA_DRONE_TYPE, TYPE_BULLET);
		builder.define(DATA_FIRING, false);
	}

	public void setOwner(Player owner) { this.ownerId = owner.getUUID(); }
	public UUID getOwnerId() { return this.ownerId; }
	public int getMode() { return this.entityData.get(DATA_MODE); }
	public void setMode(int mode) { this.entityData.set(DATA_MODE, Mth.clamp(mode, 0, 2)); }
	public int getDroneType() { return this.entityData.get(DATA_DRONE_TYPE); }
	public void setDroneType(int type) { this.entityData.set(DATA_DRONE_TYPE, Mth.clamp(type, 0, 3)); }
	public boolean isFiring() { return this.entityData.get(DATA_FIRING); }

	@Override
	public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
		return false;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel sl && this.ownerId != null) {
			com.smarthorde.system.DroneSlotManager.onDroneDestroyed(sl, this.ownerId);
		}
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (this.level() instanceof ServerLevel sl && (this.ownerId == null || this.ownerId.equals(player.getUUID()))) {
			if (this.ownerId == null) this.ownerId = player.getUUID();
			int next = (getMode() + 1) % 3;
			this.entityData.set(DATA_MODE, next);
			com.smarthorde.system.DroneSlotManager.updateMode(sl, this.ownerId, next);
			String label = switch (next) {
				case MODE_ATTACK_ALL -> "§cАТАКА ВСЕХ";
				case MODE_HOLD -> "§eСТОП (турель)";
				default -> "§aОХРАНА";
			};
			player.sendOverlayMessage(Component.literal("§b[Дрон] §fРежим: " + label));
			sl.playSound(null, this.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 1.0f, 1.35f);
			return InteractionResult.SUCCESS;
		}
		return super.mobInteract(player, hand);
	}

	@Override
	public void tick() {
		super.tick();
		this.setNoGravity(true);
		this.fallDistance = 0.0f;
		if (!(this.level() instanceof ServerLevel level) || !this.isAlive()) {
			return;
		}
		if (this.actionCd > 0) this.actionCd--;
		if (this.burstCd > 0) this.burstCd--;

		ServerPlayer owner = this.ownerId != null ? level.getServer().getPlayerList().getPlayer(this.ownerId) : null;
		int mode = getMode();
		int dtype = getDroneType();

		// Acquire best visible target inside 22 blocks
		LivingEntity target = this.currentTargetId != null && level.getEntity(this.currentTargetId) instanceof LivingEntity le && isValidTarget(le, owner, mode)
				? le
				: findTarget(level, owner, mode);

		// Movement: Saw Drone rockets straight onto target! Others orbit owner shoulder cleanly!
		if (dtype == TYPE_SAW && target != null && mode != MODE_HOLD) {
			Vec3 desired = target.getBoundingBox().getCenter().add(0.0, 0.2, 0.0);
			Vec3 delta = desired.subtract(this.position());
			double dist = delta.length();
			this.setDeltaMovement(dist > 0.35 ? delta.normalize().scale(Math.min(0.62, dist * 0.45)) : Vec3.ZERO);
		} else if (mode != MODE_HOLD && owner != null && owner.level() == level) {
			double dist = this.distanceTo(owner);
			if (dist > 34.0) {
				this.teleportTo(owner.getX(), owner.getY() + 2.2, owner.getZ());
			} else {
				Vec3 right = Vec3.directionFromRotation(0.0f, owner.getYRot() + 90.0f);
				double bob = Mth.sin(this.tickCount * 0.14f) * 0.16;
				Vec3 desired = owner.position().add(right.scale(1.55)).add(0.0, 2.15 + bob, 0.0);
				Vec3 delta = desired.subtract(this.position());
				double speed = delta.length() > 4.0 ? 0.36 : 0.22;
				this.setDeltaMovement(delta.scale(speed));
			}
		} else {
			this.setDeltaMovement(0.0, Mth.sin(this.tickCount * 0.12f) * 0.02, 0.0);
		}

		if (target == null) {
			this.currentTargetId = null;
			this.burstRemaining = 0;
			this.entityData.set(DATA_FIRING, false);
			return;
		}

		this.currentTargetId = target.getUUID();
		Vec3 to = target.getEyePosition().subtract(this.getEyePosition());
		double horiz = Math.max(0.001, Math.hypot(to.x, to.z));
		float yaw = (float) (-Math.atan2(to.x, to.z) * (180.0 / Math.PI));
		float pitch = (float) (-Math.atan2(to.y, horiz) * (180.0 / Math.PI));
		this.setYRot(yaw);
		this.yHeadRot = yaw;
		this.yBodyRot = yaw;
		this.setXRot(pitch);

		DamageSource src = owner != null ? level.damageSources().playerAttack(owner) : level.damageSources().mobAttack(this);

		switch (dtype) {
			case TYPE_LASER -> {
				this.entityData.set(DATA_FIRING, true);
				if (this.actionCd <= 0) {
					this.actionCd = 5;
					fireLaser(level, src, target);
				}
			}
			case TYPE_GRENADE -> {
				if (this.burstCd <= 0 && this.hasLineOfSight(target)) {
					this.burstCd = 42; // ~2.1s
					this.entityData.set(DATA_FIRING, true);
					fireMiniGrenade(level, owner, target);
				} else if (this.burstCd < 34) {
					this.entityData.set(DATA_FIRING, false);
				}
			}
			case TYPE_SAW -> {
				this.entityData.set(DATA_FIRING, true);
				if (this.distanceTo(target) <= 2.4 && this.actionCd <= 0) {
					this.actionCd = 5; // 18 DPS shredding buzzsaw!
					target.hurtServer(level, src, 4.5f);
					level.playSound(null, this.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.9f, 1.45f);
					level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + 1.0, target.getZ(), 6, 0.25, 0.25, 0.25, 0.14);
					level.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + 1.0, target.getZ(), 5, 0.25, 0.25, 0.25, 0.12);
				}
			}
			default -> {
				if (this.burstRemaining <= 0 && this.burstCd <= 0) {
					this.burstRemaining = 3;
					this.burstCd = 22;
					this.entityData.set(DATA_FIRING, true);
					target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 45, 0, false, false, false));
				}
				if (this.burstRemaining > 0 && this.actionCd <= 0) {
					this.actionCd = 3;
					this.burstRemaining--;
					fireBullet(level, src, target);
					if (this.burstRemaining == 0) this.entityData.set(DATA_FIRING, false);
				}
			}
		}
	}

	private boolean isValidTarget(LivingEntity e, ServerPlayer owner, int mode) {
		if (!e.isAlive() || e == this || e instanceof TurretDroneEntity || e instanceof Player) return false;
		if (this.distanceTo(e) > 22.0) return false;
		if (e instanceof Villager || e instanceof LimbMechEntity) return false;
		if (e instanceof BuffVillagerEntity bv && bv.isAppeased()) return false;
		if (e instanceof SpartanVillagerEntity sv && sv.isAppeased()) return false;
		if (e instanceof VillageGuardEntity vg && vg.isAppeased()) return false;
		if (mode == MODE_ATTACK_ALL) return true;
		if (e instanceof Enemy) return true;
		return owner != null && e instanceof PathfinderMob pm && pm.getTarget() == owner;
	}

	private LivingEntity findTarget(ServerLevel level, ServerPlayer owner, int mode) {
		LivingEntity best = null;
		double bestDist = 999.0;
		for (LivingEntity cand : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(22.0),
				e -> isValidTarget(e, owner, mode))) {
			double d = this.distanceToSqr(cand);
			if (d < bestDist && this.hasLineOfSight(cand)) {
				bestDist = d;
				best = cand;
			}
		}
		return best;
	}

	private void fireBullet(ServerLevel level, DamageSource src, LivingEntity target) {
		Vec3 muzzle = this.position().add(0.0, 0.38, 0.0);
		Vec3 aim = target.getBoundingBox().getCenter();
		Vec3 dir = aim.subtract(muzzle);
		double dist = dir.length();
		if (dist < 0.05) return;
		Vec3 step = dir.scale(1.0 / dist);
		for (double d = 0.6; d <= dist; d += 0.85) {
			Vec3 pt = muzzle.add(step.scale(d));
			level.sendParticles(ParticleTypes.CRIT, pt.x, pt.y, pt.z, 1, 0.02, 0.02, 0.02, 0.0);
			if (((int) (d * 2)) % 2 == 0) level.sendParticles(ParticleTypes.END_ROD, pt.x, pt.y, pt.z, 1, 0.01, 0.01, 0.01, 0.0);
		}
		level.playSound(null, this.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 0.9f, 1.85f);
		target.hurtServer(level, src, 5.5f);
		target.push(step.x * 0.28, 0.08, step.z * 0.28);
	}

	private void fireLaser(ServerLevel level, DamageSource src, LivingEntity target) {
		Vec3 muzzle = this.position().add(0.0, 0.4, 0.0);
		Vec3 aim = target.getBoundingBox().getCenter();
		Vec3 dir = aim.subtract(muzzle);
		double dist = dir.length();
		if (dist < 0.05) return;
		Vec3 step = dir.scale(1.0 / dist);
		for (double d = 0.4; d <= dist; d += 0.45) {
			Vec3 pt = muzzle.add(step.scale(d));
			level.sendParticles(RED_LASER, pt.x, pt.y, pt.z, 1, 0.02, 0.02, 0.02, 0.0);
		}
		level.sendParticles(ParticleTypes.FLAME, aim.x, aim.y, aim.z, 2, 0.12, 0.12, 0.12, 0.02);
		level.playSound(null, this.blockPosition(), SoundEvents.GUARDIAN_ATTACK, SoundSource.PLAYERS, 0.45f, 1.75f);
		target.igniteForSeconds(3.0f);
		target.hurtServer(level, src, 3.5f);
	}

	private void fireMiniGrenade(ServerLevel level, ServerPlayer owner, LivingEntity target) {
		GrenadeProjectileEntity g = ModEntities.GRENADE_PROJECTILE.create(level, EntitySpawnReason.EVENT);
		if (g != null) {
			Vec3 spawn = this.position().add(0.0, 0.2, 0.0);
			g.setPos(spawn.x, spawn.y, spawn.z);
			if (owner != null) g.setOwner(owner);
			Vec3 to = target.getBoundingBox().getCenter().subtract(spawn);
			double h = Math.hypot(to.x, to.z);
			g.shoot(to.x, to.y + h * 0.16, to.z, 1.35f, 2.0f);
			level.addFreshEntity(g);
			level.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.1f, 1.35f);
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("Mode", getMode());
		output.putInt("DroneType", getDroneType());
		if (this.ownerId != null) output.putString("Owner", this.ownerId.toString());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.entityData.set(DATA_MODE, Mth.clamp(input.getIntOr("Mode", MODE_GUARD), 0, 2));
		this.entityData.set(DATA_DRONE_TYPE, Mth.clamp(input.getIntOr("DroneType", TYPE_BULLET), 0, 3));
		String o = input.getStringOr("Owner", "");
		if (!o.isEmpty()) {
			try { this.ownerId = UUID.fromString(o); } catch (Exception ignored) {}
		}
	}
}

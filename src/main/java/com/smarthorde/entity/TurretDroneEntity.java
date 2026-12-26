package com.smarthorde.entity;

import com.smarthorde.entity.meme.BuffVillagerEntity;
import com.smarthorde.entity.meme.SpartanVillagerEntity;
import com.smarthorde.entity.meme.VillageGuardEntity;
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
import net.minecraft.world.entity.Entity;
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
 * Flying Bullet Turret Drone (Дрон-Турель):
 * - Smoothly hovers near its owner's shoulder with spinning twin rotors.
 * - Highlights enemies with GLOWING and fires crisp 3-round high-velocity BULLET bursts
 *   (golden-white tracer lines, muzzle flash, metallic gunfire audio, 5.5 dmg per bullet!).
 * - Shift+RMB cycles modes: GUARD (hostiles/attackers) -> ATTACK ALL (all non-friendly mobs) -> HOLD (stationary sentry!).
 */
public class TurretDroneEntity extends PathfinderMob {
	private static final EntityDataAccessor<Integer> DATA_MODE =
			SynchedEntityData.defineId(TurretDroneEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_FIRING =
			SynchedEntityData.defineId(TurretDroneEntity.class, EntityDataSerializers.BOOLEAN);

	public static final int MODE_GUARD = 0;
	public static final int MODE_ATTACK_ALL = 1;
	public static final int MODE_HOLD = 2;

	private UUID ownerId;
	private int burstRemaining = 0;
	private int shotTickCd = 0;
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
		builder.define(DATA_FIRING, false);
	}

	public void setOwner(Player owner) {
		this.ownerId = owner.getUUID();
	}

	public UUID getOwnerId() {
		return this.ownerId;
	}

	public void setMode(int mode) {
		this.entityData.set(DATA_MODE, Mth.clamp(mode, 0, 2));
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel sl && this.ownerId != null) {
			com.smarthorde.system.DroneSlotManager.onDroneDestroyed(sl, this.ownerId);
		}
	}

	public int getMode() {
		return this.entityData.get(DATA_MODE);
	}

	public boolean isFiring() {
		return this.entityData.get(DATA_FIRING);
	}

	@Override
	public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
		return false;
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (this.level() instanceof ServerLevel sl && (this.ownerId == null || this.ownerId.equals(player.getUUID()))) {
			if (this.ownerId == null) {
				this.ownerId = player.getUUID();
			}
			int next = (getMode() + 1) % 3;
			this.entityData.set(DATA_MODE, next);
			com.smarthorde.system.DroneSlotManager.updateMode(sl, this.ownerId, next);
			String label = switch (next) {
				case MODE_ATTACK_ALL -> "§cАТАКА ВСЕХ";
				case MODE_HOLD -> "§eСТОП (стационарная турель)";
				default -> "§aОХРАНА";
			};
			player.sendOverlayMessage(Component.literal("§b[Дрон-Турель] §fРежим: " + label));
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
		if (this.shotTickCd > 0) this.shotTickCd--;
		if (this.burstCd > 0) this.burstCd--;

		ServerPlayer owner = this.ownerId != null ? level.getServer().getPlayerList().getPlayer(this.ownerId) : null;
		int mode = getMode();

		// Follow owner shoulder smoothly unless in stationary HOLD sentry mode!
		if (mode != MODE_HOLD && owner != null && owner.level() == level) {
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
			double bob = Mth.sin(this.tickCount * 0.12f) * 0.02;
			this.setDeltaMovement(0.0, bob, 0.0);
		}

		// Acquire best visible target inside 22 blocks
		LivingEntity target = this.currentTargetId != null && level.getEntity(this.currentTargetId) instanceof LivingEntity le && isValidTarget(le, owner, mode)
				? le
				: findTarget(level, owner, mode);

		if (target == null) {
			this.currentTargetId = null;
			this.burstRemaining = 0;
			this.entityData.set(DATA_FIRING, false);
			return;
		}

		this.currentTargetId = target.getUUID();
		// Aim turret cleanly at target
		Vec3 to = target.getEyePosition().subtract(this.getEyePosition());
		double horiz = Math.max(0.001, Math.hypot(to.x, to.z));
		float yaw = (float) (-Math.atan2(to.x, to.z) * (180.0 / Math.PI));
		float pitch = (float) (-Math.atan2(to.y, horiz) * (180.0 / Math.PI));
		this.setYRot(yaw);
		this.yHeadRot = yaw;
		this.yBodyRot = yaw;
		this.setXRot(pitch);

		// Start a 3-round high-velocity bullet burst!
		if (this.burstRemaining <= 0 && this.burstCd <= 0) {
			this.burstRemaining = 3;
			this.burstCd = 22; // ~1.1s between bursts
			this.entityData.set(DATA_FIRING, true);
			target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 45, 0, false, false, false));
		}

		if (this.burstRemaining > 0 && this.shotTickCd <= 0) {
			this.burstRemaining--;
			this.shotTickCd = 3; // rapid metallic 3-round burst!
			fireBullet(level, owner, target);
			if (this.burstRemaining == 0) {
				this.entityData.set(DATA_FIRING, false);
			}
		}
	}

	private boolean isValidTarget(LivingEntity e, ServerPlayer owner, int mode) {
		if (!e.isAlive() || e == this || e instanceof TurretDroneEntity || e instanceof Player) {
			return false;
		}
		if (this.distanceTo(e) > 22.0) {
			return false;
		}
		if (e instanceof Villager || e instanceof LimbMechEntity) {
			return false;
		}
		if (e instanceof BuffVillagerEntity bv && bv.isAppeased()) {
			return false;
		}
		if (e instanceof SpartanVillagerEntity sv && sv.isAppeased()) {
			return false;
		}
		if (e instanceof VillageGuardEntity vg && vg.isAppeased()) {
			return false;
		}
		if (mode == MODE_ATTACK_ALL) {
			return true;
		}
		// GUARD mode: hostile monsters + anything targeting owner!
		if (e instanceof Enemy) {
			return true;
		}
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

	private void fireBullet(ServerLevel level, ServerPlayer owner, LivingEntity target) {
		Vec3 muzzle = this.position().add(0.0, 0.38, 0.0);
		Vec3 aim = target.getBoundingBox().getCenter();
		Vec3 dir = aim.subtract(muzzle);
		double dist = dir.length();
		if (dist < 0.05) return;
		Vec3 step = dir.scale(1.0 / dist);

		// Crisp blazing golden-white bullet tracer line!
		for (double d = 0.6; d <= dist; d += 0.85) {
			Vec3 pt = muzzle.add(step.scale(d));
			level.sendParticles(ParticleTypes.CRIT, pt.x, pt.y, pt.z, 1, 0.02, 0.02, 0.02, 0.0);
			if (((int) (d * 2)) % 2 == 0) {
				level.sendParticles(ParticleTypes.END_ROD, pt.x, pt.y, pt.z, 1, 0.01, 0.01, 0.01, 0.0);
			}
		}
		level.sendParticles(ParticleTypes.FLAME, muzzle.x + step.x * 0.5, muzzle.y + step.y * 0.5, muzzle.z + step.z * 0.5, 2, 0.04, 0.04, 0.04, 0.02);
		level.sendParticles(ParticleTypes.SMOKE, muzzle.x + step.x * 0.5, muzzle.y + step.y * 0.5, muzzle.z + step.z * 0.5, 1, 0.04, 0.04, 0.04, 0.01);

		// Sharp metallic gunfire audio!
		level.playSound(null, this.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 0.9f, 1.85f);
		level.playSound(null, this.blockPosition(), SoundEvents.DISPENSER_LAUNCH, SoundSource.PLAYERS, 0.65f, 2.0f);

		DamageSource src = owner != null ? level.damageSources().playerAttack(owner) : level.damageSources().mobAttack(this);
		target.hurtServer(level, src, 5.5f);
		target.push(step.x * 0.28, 0.08, step.z * 0.28);
		level.sendParticles(ParticleTypes.CRIT, aim.x, aim.y, aim.z, 5, 0.15, 0.15, 0.15, 0.08);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("Mode", getMode());
		if (this.ownerId != null) {
			output.putString("Owner", this.ownerId.toString());
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.entityData.set(DATA_MODE, Mth.clamp(input.getIntOr("Mode", MODE_GUARD), 0, 2));
		String o = input.getStringOr("Owner", "");
		if (!o.isEmpty()) {
			try {
				this.ownerId = UUID.fromString(o);
			} catch (Exception ignored) {
			}
		}
	}
}

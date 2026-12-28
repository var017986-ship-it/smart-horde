package com.smarthorde.entity;

import com.smarthorde.registry.ModItems;
import com.smarthorde.system.AllyHelper;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Placeable 360-degree Rotating Armored Auto-Turret (Авто-Турель):
 * - Smoothly tracks hostile monsters in yaw AND pitch up to 32 blocks!
 * - Fires rapid twin-barrel glowing tracers (7.5 dmg every 7 ticks) with recoil, muzzle flash & SFX.
 * - NEVER shoots players, Villagers, Iron Golems, peaceful Village Defenders, Drones, Wolves, or Vehicles!
 * - 100 HP, 14 armor, fire-immune. Shift+RMB picks up as item; RMB with Iron Ingot repairs +30 HP.
 */
public class AutoTurretEntity extends PathfinderMob {
	private static final EntityDataAccessor<Float> DATA_HEAD_YAW =
			SynchedEntityData.defineId(AutoTurretEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_HEAD_PITCH =
			SynchedEntityData.defineId(AutoTurretEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_BASE_YAW =
			SynchedEntityData.defineId(AutoTurretEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_RECOIL =
			SynchedEntityData.defineId(AutoTurretEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_ALT_BARREL =
			SynchedEntityData.defineId(AutoTurretEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_LOCKED =
			SynchedEntityData.defineId(AutoTurretEntity.class, EntityDataSerializers.BOOLEAN);

	private UUID ownerId;
	private int fireCd = 0;
	private UUID targetId = null;

	public AutoTurretEntity(EntityType<? extends AutoTurretEntity> type, Level level) {
		super(type, level);
		this.setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 100.0)
				.add(Attributes.ARMOR, 14.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
				.add(Attributes.MOVEMENT_SPEED, 0.0)
				.add(Attributes.FOLLOW_RANGE, 32.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_HEAD_YAW, 0.0f);
		builder.define(DATA_HEAD_PITCH, 0.0f);
		builder.define(DATA_BASE_YAW, 0.0f);
		builder.define(DATA_RECOIL, 0);
		builder.define(DATA_ALT_BARREL, false);
		builder.define(DATA_LOCKED, false);
	}

	public void setOwner(Player owner) { this.ownerId = owner.getUUID(); }
	public UUID getOwnerId() { return this.ownerId; }
	public float getTurretHeadYaw() { return this.entityData.get(DATA_HEAD_YAW); }
	public float getTurretHeadPitch() { return this.entityData.get(DATA_HEAD_PITCH); }
	public float getBaseYaw() { return this.entityData.get(DATA_BASE_YAW); }
	public int getRecoilTicks() { return this.entityData.get(DATA_RECOIL); }
	public boolean isAltBarrel() { return this.entityData.get(DATA_ALT_BARREL); }
	public boolean isTargetLocked() { return this.entityData.get(DATA_LOCKED); }

	public void setBaseYaw(float yaw) {
		this.entityData.set(DATA_BASE_YAW, yaw);
		this.entityData.set(DATA_HEAD_YAW, yaw);
		this.setYRot(yaw);
		this.yBodyRot = yaw;
		this.yHeadRot = yaw;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void pushEntities() {
		// Stationary tripod
	}

	@Override
	public void tick() {
		super.tick();
		float base = getBaseYaw();
		this.setYRot(base);
		this.yBodyRot = base;
		this.yHeadRot = getTurretHeadYaw();
		Vec3 dm = this.getDeltaMovement();
		this.setDeltaMovement(0.0, Math.min(dm.y, this.onGround() ? -0.05 : dm.y), 0.0);

		if (!(this.level() instanceof ServerLevel sl) || !this.isAlive()) {
			return;
		}
		if (this.fireCd > 0) this.fireCd--;
		int rec = getRecoilTicks();
		if (rec > 0) this.entityData.set(DATA_RECOIL, rec - 1);

		LivingEntity target = (this.targetId != null && sl.getEntity(this.targetId) instanceof LivingEntity le && isValidTarget(le))
				? le
				: findTarget(sl);

		if (target == null) {
			this.targetId = null;
			this.entityData.set(DATA_LOCKED, false);
			float sweepYaw = base + Mth.sin(this.tickCount * 0.04f) * 55.0f;
			this.entityData.set(DATA_HEAD_YAW, Mth.approachDegrees(getTurretHeadYaw(), sweepYaw, 4.0f));
			this.entityData.set(DATA_HEAD_PITCH, Mth.approach(getTurretHeadPitch(), 0.0f, 3.0f));
			return;
		}

		this.targetId = target.getUUID();
		this.entityData.set(DATA_LOCKED, true);

		Vec3 gunOrigin = this.position().add(0.0, 1.05, 0.0);
		Vec3 aim = target.getBoundingBox().getCenter();
		Vec3 to = aim.subtract(gunOrigin);
		double horiz = Math.max(0.001, Math.hypot(to.x, to.z));
		float desiredYaw = (float) (-Math.atan2(to.x, to.z) * (180.0 / Math.PI));
		float desiredPitch = (float) Mth.clamp(-Math.atan2(to.y, horiz) * (180.0 / Math.PI), -70.0, 55.0);

		float curYaw = Mth.approachDegrees(getTurretHeadYaw(), desiredYaw, 18.0f);
		float curPitch = Mth.approach(getTurretHeadPitch(), desiredPitch, 14.0f);
		this.entityData.set(DATA_HEAD_YAW, curYaw);
		this.entityData.set(DATA_HEAD_PITCH, curPitch);

		float yawDiff = Math.abs(Mth.degreesDifference(curYaw, desiredYaw));
		if (yawDiff <= 14.0f && this.fireCd <= 0 && this.hasLineOfSight(target)) {
			fireTracer(sl, gunOrigin, aim, target, curYaw);
		}
	}

	private void fireTracer(ServerLevel sl, Vec3 origin, Vec3 aim, LivingEntity target, float yaw) {
		this.fireCd = 7;
		boolean alt = !isAltBarrel();
		this.entityData.set(DATA_ALT_BARREL, alt);
		this.entityData.set(DATA_RECOIL, 5);

		Vec3 fwd = Vec3.directionFromRotation(getTurretHeadPitch(), yaw);
		Vec3 right = new Vec3(-Math.cos(Math.toRadians(yaw)), 0.0, -Math.sin(Math.toRadians(yaw)));
		Vec3 muzzle = origin.add(right.scale(alt ? 0.28 : -0.28)).add(fwd.scale(0.85));

		Vec3 dir = aim.subtract(muzzle);
		double dist = dir.length();
		if (dist > 0.1) {
			Vec3 step = dir.scale(1.0 / dist);
			for (double d = 0.2; d <= dist; d += 0.95) {
				Vec3 pt = muzzle.add(step.scale(d));
				sl.sendParticles(ParticleTypes.CRIT, pt.x, pt.y, pt.z, 1, 0.01, 0.01, 0.01, 0.0);
				if (((int) d) % 2 == 0) {
					sl.sendParticles(ParticleTypes.END_ROD, pt.x, pt.y, pt.z, 1, 0.01, 0.01, 0.01, 0.0);
				}
			}
			target.push(step.x * 0.22, 0.05, step.z * 0.22);
		}

		sl.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 2, 0.05, 0.05, 0.05, 0.02);
		sl.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 2, 0.06, 0.06, 0.06, 0.02);
		sl.playSound(null, this.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1.0f, 1.75f);
		sl.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 0.55f, 1.9f);

		ServerPlayer owner = this.ownerId != null ? sl.getServer().getPlayerList().getPlayer(this.ownerId) : null;
		DamageSource src = owner != null ? sl.damageSources().playerAttack(owner) : sl.damageSources().mobAttack(this);
		target.hurtServer(sl, src, 7.5f);
	}

	private boolean isValidTarget(LivingEntity e) {
		if (!e.isAlive() || e == this || !e.isAttackable()) return false;
		if (this.distanceTo(e) > 32.0) return false;
		if (e instanceof Player || e instanceof Villager || e instanceof IronGolem) return false;
		if (AllyHelper.isPeacefulVillageDefender(e)) return false;
		if (e instanceof TurretDroneEntity || e instanceof CyborgWolfEntity || e instanceof AutoTurretEntity
				|| e instanceof CustomVehicleEntity || e instanceof MobileBaseEntity
				|| e instanceof LimbMechEntity || e instanceof LavaCruiserEntity
				|| e instanceof SilverBoardEntity || e instanceof BlackMerchantEntity) {
			return false;
		}
		return e instanceof Enemy;
	}

	private LivingEntity findTarget(ServerLevel sl) {
		LivingEntity best = null;
		double bestDist = Double.MAX_VALUE;
		for (LivingEntity cand : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(32.0), this::isValidTarget)) {
			double d = this.distanceToSqr(cand);
			if (d < bestDist && this.hasLineOfSight(cand)) {
				bestDist = d;
				best = cand;
			}
		}
		return best;
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!(this.level() instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
			return InteractionResult.SUCCESS;
		}
		if (player.isShiftKeyDown()) {
			ItemStack item = new ItemStack(ModItems.AUTO_TURRET_ITEM);
			if (!player.getInventory().add(item)) {
				this.spawnAtLocation(sl, item);
			}
			sl.playSound(null, this.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.9f, 0.9f);
			sp.sendOverlayMessage(Component.literal("§e[Авто-Турель] §fУбрана в инвентарь."));
			this.discard();
			return InteractionResult.SUCCESS;
		}
		ItemStack held = player.getItemInHand(hand);
		if (held.is(Items.IRON_INGOT) && this.getHealth() < this.getMaxHealth()) {
			this.heal(30.0f);
			if (!player.isCreative()) held.shrink(1);
			sl.playSound(null, this.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.8f, 1.4f);
			sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.getX(), this.getY() + 1.1, this.getZ(), 6, 0.35, 0.25, 0.35, 0.04);
			sp.sendOverlayMessage(Component.literal("§a[Авто-Турель] §fПочинена! HP: " + (int) this.getHealth() + "/" + (int) this.getMaxHealth()));
			return InteractionResult.SUCCESS;
		}
		String st = isTargetLocked() ? "§cОГОНЬ ПО ЦЕЛИ" : "§aСКАНИРОВАНИЕ (32 бл.)";
		sp.sendOverlayMessage(Component.literal("§b[Авто-Турель] §fHP: " + (int) this.getHealth() + "/" + (int) this.getMaxHealth() + " | " + st + " §7(Shift+ПКМ — забрать)"));
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
		return false;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel sl) {
			this.spawnAtLocation(sl, new ItemStack(Items.IRON_BLOCK, 2));
			this.spawnAtLocation(sl, new ItemStack(Items.REDSTONE_BLOCK, 1));
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		if (this.ownerId != null) output.putString("Owner", this.ownerId.toString());
		output.putFloat("BaseYaw", getBaseYaw());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		String o = input.getStringOr("Owner", "");
		if (!o.isEmpty()) {
			try { this.ownerId = UUID.fromString(o); } catch (Exception ignored) {}
		}
		setBaseYaw(input.getFloatOr("BaseYaw", 0.0f));
	}
}

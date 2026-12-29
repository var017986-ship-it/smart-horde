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
	private static final EntityDataAccessor<Boolean> DATA_HACKED =
			SynchedEntityData.defineId(AutoTurretEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_RELOADING =
			SynchedEntityData.defineId(AutoTurretEntity.class, EntityDataSerializers.BOOLEAN);

	public static final int MAX_AMMO = 18;
	public static final int RELOAD_TICKS = 60; // 3.0s reload!

	private UUID ownerId;
	private int fireCd = 0;
	private int ammo = MAX_AMMO;
	private int reloadTicks = 0;
	private int hackedTicks = 0;
	private int hackProgress = 0;
	private int overclockTicks = 0;
	private UUID targetId = null;

	public AutoTurretEntity(EntityType<? extends AutoTurretEntity> type, Level level) {
		super(type, level);
		this.setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 85.0)
				.add(Attributes.ARMOR, 10.0)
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
		builder.define(DATA_HACKED, false);
		builder.define(DATA_RELOADING, false);
	}

	public void setOwner(Player owner) { this.ownerId = owner.getUUID(); }
	public UUID getOwnerId() { return this.ownerId; }
	public float getTurretHeadYaw() { return this.entityData.get(DATA_HEAD_YAW); }
	public float getTurretHeadPitch() { return this.entityData.get(DATA_HEAD_PITCH); }
	public float getBaseYaw() { return this.entityData.get(DATA_BASE_YAW); }
	public int getRecoilTicks() { return this.entityData.get(DATA_RECOIL); }
	public boolean isAltBarrel() { return this.entityData.get(DATA_ALT_BARREL); }
	public boolean isTargetLocked() { return this.entityData.get(DATA_LOCKED); }
	public boolean isHacked() { return this.entityData.get(DATA_HACKED); }
	public boolean isReloading() { return this.entityData.get(DATA_RELOADING); }
	public int getAmmo() { return this.ammo; }
	public int getHackProgress() { return this.hackProgress; }

	public void applyOverclock(int ticks) {
		this.overclockTicks = Math.max(this.overclockTicks, ticks);
		this.hackedTicks = 0;
		this.hackProgress = 0;
		this.reloadTicks = 0;
		this.ammo = MAX_AMMO;
		this.entityData.set(DATA_HACKED, false);
		this.entityData.set(DATA_RELOADING, false);
	}

	public void addHackProgress(ServerLevel sl, int delta) {
		if (this.hackedTicks > 0 || this.overclockTicks > 0) return;
		this.hackProgress += delta;
		sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 1.35, this.getZ(), 5, 0.35, 0.25, 0.35, 0.08);
		if (this.hackProgress >= 72) {
			this.hackProgress = 0;
			this.hackedTicks = 240; // 12s hacked -> turns on players!
			this.targetId = null;
			this.entityData.set(DATA_HACKED, true);
			sl.playSound(null, this.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.3f, 1.6f);
			sl.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xFFFF2838, 1.7f),
					this.getX(), this.getY() + 1.4, this.getZ(), 18, 0.5, 0.4, 0.5, 0.08);
			for (ServerPlayer sp : sl.players()) {
				if (sp.distanceToSqr(this) <= 55.0 * 55.0) {
					sp.sendOverlayMessage(Component.literal("§c§l⚠ [ВЗЛОМ] Турель взломана! ПКМ по ней для перезагрузки!"));
				}
			}
		}
	}

	public void reboot(ServerLevel sl, ServerPlayer by) {
		this.hackedTicks = 0;
		this.hackProgress = 0;
		this.reloadTicks = 0;
		this.ammo = MAX_AMMO;
		this.targetId = null;
		this.entityData.set(DATA_HACKED, false);
		this.entityData.set(DATA_RELOADING, false);
		sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.1f, 1.6f);
		sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.getX(), this.getY() + 1.3, this.getZ(), 12, 0.4, 0.3, 0.4, 0.05);
		if (by != null) by.sendOverlayMessage(Component.literal("§a§l✔ [ТУРЕЛЬ] Перезагружена и снова за тебя!"));
	}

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
		if (this.overclockTicks > 0) this.overclockTicks--;
		int rec = getRecoilTicks();
		if (rec > 0) this.entityData.set(DATA_RECOIL, rec - 1);

		// Slowly bleed off idle hack progress when hackers are killed!
		if (this.hackProgress > 0 && this.tickCount % 25 == 0) {
			this.hackProgress = Math.max(0, this.hackProgress - 4);
		}

		// Hacked state: red sparks, spins aggressively, shoots PLAYERS until rebooted or timer expires!
		if (this.hackedTicks > 0) {
			this.hackedTicks--;
			if (this.tickCount % 6 == 0) {
				sl.sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xFFFF2233, 1.4f),
						this.getX(), this.getY() + 1.5, this.getZ(), 4, 0.35, 0.25, 0.35, 0.04);
			}
			if (this.hackedTicks == 0) {
				this.entityData.set(DATA_HACKED, false);
				this.targetId = null;
				sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9f, 1.5f);
			} else {
				ServerPlayer victim = findNearestPlayerTarget(sl);
				if (victim != null) {
					this.entityData.set(DATA_LOCKED, true);
					Vec3 origin = this.position().add(0.0, 1.05, 0.0);
					Vec3 aim = victim.getBoundingBox().getCenter();
					Vec3 to = aim.subtract(origin);
					double horiz = Math.max(0.001, Math.hypot(to.x, to.z));
					float dYaw = (float) (-Math.atan2(to.x, to.z) * (180.0 / Math.PI));
					float dPitch = (float) Mth.clamp(-Math.atan2(to.y, horiz) * (180.0 / Math.PI), -70.0, 55.0);
					float cy = Mth.approachDegrees(getTurretHeadYaw(), dYaw, 20.0f);
					this.entityData.set(DATA_HEAD_YAW, cy);
					this.entityData.set(DATA_HEAD_PITCH, Mth.approach(getTurretHeadPitch(), dPitch, 14.0f));
					if (this.fireCd <= 0 && Math.abs(Mth.degreesDifference(cy, dYaw)) <= 16.0f && this.hasLineOfSight(victim)) {
						fireTracer(sl, origin, aim, victim, cy, true);
					}
				} else {
					this.entityData.set(DATA_LOCKED, false);
					this.entityData.set(DATA_HEAD_YAW, getTurretHeadYaw() + 18.0f);
				}
				return;
			}
		}

		// Reloading state (3.0s magazine reload!)
		if (this.reloadTicks > 0) {
			this.reloadTicks--;
			this.entityData.set(DATA_LOCKED, false);
			this.entityData.set(DATA_RELOADING, true);
			if (this.tickCount % 10 == 0) {
				sl.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.35, this.getZ(), 3, 0.25, 0.15, 0.25, 0.02);
			}
			if (this.reloadTicks == 0) {
				this.ammo = MAX_AMMO;
				this.entityData.set(DATA_RELOADING, false);
				sl.playSound(null, this.blockPosition(), SoundEvents.PISTON_EXTEND, SoundSource.PLAYERS, 0.9f, 1.45f);
				sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.getX(), this.getY() + 1.35, this.getZ(), 6, 0.3, 0.2, 0.3, 0.04);
			}
			return;
		}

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
			fireTracer(sl, gunOrigin, aim, target, curYaw, false);
		}
	}

	private ServerPlayer findNearestPlayerTarget(ServerLevel sl) {
		ServerPlayer best = null;
		double bestSq = 28.0 * 28.0;
		for (ServerPlayer sp : sl.players()) {
			if (!sp.isAlive() || sp.isCreative() || sp.isSpectator()) continue;
			double d = this.distanceToSqr(sp);
			if (d < bestSq) { bestSq = d; best = sp; }
		}
		return best;
	}

	private void fireTracer(ServerLevel sl, Vec3 origin, Vec3 aim, LivingEntity target, float yaw, boolean rogue) {
		boolean overclock = this.overclockTicks > 0;
		this.fireCd = rogue ? 22 : (overclock ? 7 : 11);
		if (!rogue && !overclock) {
			this.ammo--;
			if (this.ammo <= 0) {
				this.reloadTicks = RELOAD_TICKS;
				this.entityData.set(DATA_RELOADING, true);
				sl.playSound(null, this.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.PLAYERS, 0.95f, 1.55f);
			}
		}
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
			var ptType = rogue ? new net.minecraft.core.particles.DustParticleOptions(0xFFFF2233, 1.1f) : ParticleTypes.CRIT;
			for (double d = 0.2; d <= dist; d += 1.2) {
				Vec3 pt = muzzle.add(step.scale(d));
				sl.sendParticles(ptType, pt.x, pt.y, pt.z, 1, 0.01, 0.01, 0.01, 0.0);
			}
			target.push(step.x * 0.18, 0.04, step.z * 0.18);
		}

		sl.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 2, 0.05, 0.05, 0.05, 0.02);
		sl.playSound(null, this.blockPosition(), SoundEvents.CROSSBOW_SHOOT, rogue ? SoundSource.HOSTILE : SoundSource.PLAYERS, 0.95f, rogue ? 0.85f : 1.75f);

		if (rogue) {
			target.hurtServer(sl, sl.damageSources().mobAttack(this), 2.5f);
		} else {
			ServerPlayer owner = this.ownerId != null ? sl.getServer().getPlayerList().getPlayer(this.ownerId) : null;
			DamageSource src = owner != null ? sl.damageSources().playerAttack(owner) : sl.damageSources().mobAttack(this);
			target.hurtServer(sl, src, overclock ? 6.5f : 5.5f);
		}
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
		if (this.hackedTicks > 0) {
			reboot(sl, sp);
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
		String st = isReloading() ? "§eПЕРЕЗАРЯДКА..." : (isTargetLocked() ? "§cОГОНЬ" : "§aСКАНИРОВАНИЕ");
		sp.sendOverlayMessage(Component.literal("§b[Авто-Турель] §fHP: " + (int) this.getHealth() + "/" + (int) this.getMaxHealth()
				+ " §7| Патроны: §e" + this.ammo + "/" + MAX_AMMO + " §7| " + st + " §7(Shift+ПКМ — забрать)"));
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

package com.smarthorde.entity;

import com.smarthorde.entity.meme.BuffVillagerEntity;
import com.smarthorde.entity.meme.SpartanVillagerEntity;
import com.smarthorde.entity.meme.VillageGuardEntity;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Cyborg Wolf / Cyber-Hound (Волк-Киборг):
 * - 80 HP loyal armored pet that fights alongside the owner (12 DMG bite + glowing leap!).
 * - Built-in 27-slot mobile backpack chest (Shift + RMB).
 * - Rideable Cyber-Bike mode (RMB to mount! Fast sprint speed with neon cyan exhaust!).
 * - Safe against fall/fire damage and auto-teleports to owner when > 38 blocks away.
 */
public class CyborgWolfEntity extends PathfinderMob {
	private static final EntityDataAccessor<Boolean> DATA_RIDDEN =
			SynchedEntityData.defineId(CyborgWolfEntity.class, EntityDataSerializers.BOOLEAN);

	private UUID ownerId;
	private int biteCd = 0;
	private int jumpCd = 0;
	private int autoLeapCd = 0;
	private final SimpleContainer backpack = new SimpleContainer(27);

	public CyborgWolfEntity(EntityType<? extends CyborgWolfEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 80.0)
				.add(Attributes.ARMOR, 10.0)
				.add(Attributes.MOVEMENT_SPEED, 0.38)
				.add(Attributes.ATTACK_DAMAGE, 12.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.6)
				.add(Attributes.STEP_HEIGHT, 1.25)
				.add(Attributes.FOLLOW_RANGE, 32.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_RIDDEN, false);
	}

	public void setOwner(Player owner) {
		this.ownerId = owner.getUUID();
	}

	public UUID getOwnerId() {
		return this.ownerId;
	}

	public boolean isBikeMode() {
		return this.entityData.get(DATA_RIDDEN);
	}

	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
		return new Vec3(0.0, 0.92, -0.05);
	}

	@Override
	public LivingEntity getControllingPassenger() {
		return this.getFirstPassenger() instanceof Player p ? p : null;
	}

	@Override
	protected Vec3 getRiddenInput(Player player, Vec3 travelVector) {
		return new Vec3(player.xxa, 0.0, player.zza);
	}

	@Override
	protected float getRiddenSpeed(Player player) {
		return player.isSprinting() ? 0.92f : 0.62f;
	}

	@Override
	protected void tickRidden(Player player, Vec3 travelVector) {
		super.tickRidden(player, travelVector);
		this.fallDistance = 0.0f;
		player.fallDistance = 0.0f;

		this.setYRot(player.getYRot());
		this.yRotO = this.getYRot();
		this.yBodyRot = this.getYRot();
		this.yHeadRot = this.getYRot();

		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
		boolean sprint = player.isSprinting();
		double spd = sprint ? 0.92 : 0.62;

		Vec3 vel = Vec3.ZERO;
		if (Math.abs(travelVector.z) > 0.01) vel = vel.add(fwd.scale(travelVector.z * spd));
		if (Math.abs(travelVector.x) > 0.01) vel = vel.add(right.scale(-travelVector.x * spd * 0.65));

		double vy = this.onGround() ? -0.05 : Math.max(-0.85, this.getDeltaMovement().y - 0.08);
		this.setDeltaMovement(vel.x, vy, vel.z);

		if (this.level() instanceof ServerLevel sl && vel.horizontalDistanceSqr() > 0.04 && this.tickCount % 2 == 0) {
			Vec3 tail = this.position().subtract(fwd.scale(0.95)).add(0.0, 0.55, 0.0);
			sl.sendParticles(ParticleTypes.END_ROD, tail.x, tail.y, tail.z, sprint ? 3 : 1, 0.12, 0.08, 0.12, 0.01);
		}
	}

	@Override
	public void travel(Vec3 travelVector) {
		if (this.isVehicle() && this.getControllingPassenger() instanceof Player) {
			this.move(MoverType.SELF, this.getDeltaMovement());
			this.calculateEntityAnimation(false);
		} else {
			super.travel(travelVector);
		}
	}

	public void triggerJump(ServerLevel level, ServerPlayer rider) {
		if (this.jumpCd > 0) return;
		if (!this.onGround() && !this.isInWater()) return;
		this.jumpCd = 14;
		Vec3 fwd = Vec3.directionFromRotation(0.0f, rider.getYRot());
		Vec3 cur = this.getDeltaMovement();
		this.setDeltaMovement(cur.x + fwd.x * 0.25, 0.72, cur.z + fwd.z * 0.25);
		level.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 0.65f, 1.65f);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 0.15, this.getZ(), 10, 0.35, 0.12, 0.35, 0.12);
		level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.1, this.getZ(), 6, 0.35, 0.1, 0.35, 0.04);
	}

	@Override
	public void tick() {
		super.tick();
		if (this.biteCd > 0) this.biteCd--;
		if (this.jumpCd > 0) this.jumpCd--;
		if (this.autoLeapCd > 0) this.autoLeapCd--;
		if (!(this.level() instanceof ServerLevel level) || !this.isAlive()) {
			return;
		}
		this.entityData.set(DATA_RIDDEN, this.isVehicle());
		if (this.isVehicle()) {
			return;
		}

		// Autonomous obstacle jump so the wolf smoothly vaults fences, ridges, and stairs!
		if (this.horizontalCollision && this.onGround() && this.autoLeapCd <= 0) {
			this.autoLeapCd = 16;
			this.setDeltaMovement(this.getDeltaMovement().x, 0.56, this.getDeltaMovement().z);
		}

		ServerPlayer owner = this.ownerId != null ? level.getServer().getPlayerList().getPlayer(this.ownerId) : null;
		if (owner == null || owner.level() != level) {
			return;
		}

		// Hunt nearest hostile mob within 18 blocks of owner or self
		LivingEntity target = findTarget(level, owner);
		if (target != null) {
			this.getLookControl().setLookAt(target, 30.0f, 30.0f);
			this.getNavigation().moveTo(target, 1.38);
			double dist = this.distanceTo(target);
			// Autonomous POUNCE LEAP straight onto monsters (3.5..9 blocks away)!
			if (dist >= 3.5 && dist <= 9.0 && this.onGround() && this.autoLeapCd <= 0) {
				this.autoLeapCd = 42;
				Vec3 to = target.position().subtract(this.position());
				double h = Math.max(0.1, Math.hypot(to.x, to.z));
				this.setDeltaMovement(to.x / h * 0.72, 0.56, to.z / h * 0.72);
				level.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 0.55f, 1.75f);
				level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 0.3, this.getZ(), 8, 0.3, 0.15, 0.3, 0.1);
			}
			if (dist <= 2.6 && this.biteCd <= 0) {
				this.biteCd = 14;
				target.hurtServer(level, level.damageSources().playerAttack(owner), 12.0f);
				Vec3 push = target.position().subtract(this.position());
				if (push.lengthSqr() > 0.01) {
					push = push.normalize();
					target.push(push.x * 0.65, 0.25, push.z * 0.65);
				}
				level.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.9f, 0.72f);
				level.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + 0.8, target.getZ(), 8, 0.25, 0.25, 0.25, 0.14);
			}
			return;
		}

		double distOwner = this.distanceTo(owner);
		if (distOwner > 38.0) {
			this.teleportTo(owner.getX() + 1.5, owner.getY(), owner.getZ() + 1.5);
		} else if (distOwner > 4.2) {
			this.getNavigation().moveTo(owner, 1.25);
			// Playful autonomous hop while catching up to owner!
			if (distOwner > 8.5 && this.onGround() && this.autoLeapCd <= 0 && level.getRandom().nextFloat() < 0.08f) {
				this.autoLeapCd = 45;
				Vec3 to = owner.position().subtract(this.position());
				double h = Math.max(0.1, Math.hypot(to.x, to.z));
				this.setDeltaMovement(to.x / h * 0.48, 0.48, to.z / h * 0.48);
			}
		} else {
			this.getNavigation().stop();
		}
	}

	private LivingEntity findTarget(ServerLevel level, ServerPlayer owner) {
		LivingEntity best = null;
		double bestD = Double.MAX_VALUE;
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(18.0),
				cand -> cand.isAlive() && cand != this && !(cand instanceof Player)
						&& !(cand instanceof TurretDroneEntity) && !(cand instanceof CyborgWolfEntity)
						&& !(cand instanceof MobileBaseEntity) && !(cand instanceof CustomVehicleEntity)
						&& !(cand instanceof AutoTurretEntity) && !(cand instanceof Villager)
						&& !(cand instanceof BuffVillagerEntity bv && bv.isAppeased())
						&& !(cand instanceof SpartanVillagerEntity sv && sv.isAppeased())
						&& !(cand instanceof VillageGuardEntity vg && vg.isAppeased())
						&& (cand instanceof Enemy || (cand instanceof PathfinderMob pm && pm.getTarget() == owner)))) {
			double d = this.distanceToSqr(e);
			if (d < bestD) { bestD = d; best = e; }
		}
		return best;
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!this.level().isClientSide() && this.level() instanceof ServerLevel sl) {
			if (this.ownerId == null) this.ownerId = player.getUUID();
			if (player.isShiftKeyDown()) {
				// Open 27-slot mobile backpack chest!
				player.openMenu(new SimpleMenuProvider(
						(syncId, inv, p) -> ChestMenu.threeRows(syncId, inv, this.backpack),
						Component.literal("§bРюкзак Волка-Киборга")
				));
				sl.playSound(null, this.blockPosition(), SoundEvents.CHEST_OPEN, SoundSource.PLAYERS, 0.9f, 1.15f);
				return InteractionResult.SUCCESS;
			}
			if (!player.isPassenger() && this.getPassengers().isEmpty()) {
				player.startRiding(this, true, false);
				if (player instanceof ServerPlayer sp) {
					sp.sendOverlayMessage(Component.literal("§b[Волк-Киборг] §fРежим байка! WASD + Ctrl — скорость, Shift+ПКМ — рюкзак (27 слотов)."));
				}
				return InteractionResult.SUCCESS;
			}
		}
		return super.mobInteract(player, hand);
	}

	@Override
	public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
		return false;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel sl) {
			for (int i = 0; i < this.backpack.getContainerSize(); i++) {
				ItemStack st = this.backpack.getItem(i);
				if (!st.isEmpty()) {
					this.spawnAtLocation(sl, st.copy());
					this.backpack.setItem(i, ItemStack.EMPTY);
				}
			}
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		if (this.ownerId != null) output.putString("Owner", this.ownerId.toString());
		NonNullList<ItemStack> items = NonNullList.withSize(this.backpack.getContainerSize(), ItemStack.EMPTY);
		for (int i = 0; i < this.backpack.getContainerSize(); i++) {
			items.set(i, this.backpack.getItem(i));
		}
		ContainerHelper.saveAllItems(output.child("Backpack"), items);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		String o = input.getStringOr("Owner", "");
		if (!o.isEmpty()) {
			try { this.ownerId = UUID.fromString(o); } catch (Exception ignored) {}
		}
		NonNullList<ItemStack> items = NonNullList.withSize(this.backpack.getContainerSize(), ItemStack.EMPTY);
		ContainerHelper.loadAllItems(input.childOrEmpty("Backpack"), items);
		for (int i = 0; i < this.backpack.getContainerSize(); i++) {
			this.backpack.setItem(i, items.get(i));
		}
	}
}

package com.smarthorde.entity;

import com.smarthorde.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Rideable Flying Silver Surfboard Glider (Глайдер Серебряного Сёрфера):
 * Uses native client-authoritative tickRidden() + getRiddenInput() + custom 3D travel()
 * so WASD + look steering flies silky-smooth in full 3D on BOTH singleplayer & multiplayer!
 * - Look up/down + W = soar smoothly into the sky or dive like a comet!
 * - A / D = carve smoothly left & right!
 * - Ctrl (sprint) = supersonic turbo speed with glowing starlight comet tail!
 * - Shift = safely dismount with zero fall damage & board automatically returns to inventory!
 */
public class SilverBoardEntity extends PathfinderMob {
	private UUID ownerId;
	private int emptyTicks = 0;
	private boolean everMounted = false;

	public SilverBoardEntity(EntityType<? extends SilverBoardEntity> type, Level level) {
		super(type, level);
		this.setNoGravity(true);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 20.0)
				.add(Attributes.MOVEMENT_SPEED, 0.55)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
	}

	public void setOwner(Player owner) {
		this.ownerId = owner.getUUID();
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return this.getPassengers().size() < 2;
	}

	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
		int idx = this.getPassengers().indexOf(passenger);
		double zOff = (idx <= 0) ? -0.35 : 0.55; // Front pilot + rear friend!
		return new Vec3(0.0, 0.24, zOff);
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
		return player.isSprinting() ? 1.45f : 0.88f;
	}

	@Override
	protected void tickRidden(Player player, Vec3 travelVector) {
		super.tickRidden(player, travelVector);
		this.everMounted = true;
		this.emptyTicks = 0;
		this.fallDistance = 0.0f;
		player.fallDistance = 0.0f;

		this.setYRot(player.getYRot());
		this.yRotO = this.getYRot();
		this.yBodyRot = this.getYRot();
		this.yHeadRot = this.getYRot();

		// Full 3D free-flight steering directly from player's camera & WASD (runs on controlling client!)
		Vec3 look = player.getLookAngle().normalize();
		Vec3 right = new Vec3(-look.z, 0.0, look.x);
		if (right.lengthSqr() > 0.001) {
			right = right.normalize();
		} else {
			right = new Vec3(1.0, 0.0, 0.0);
		}

		double fwd = travelVector.z;
		double side = travelVector.x;
		boolean boost = player.isSprinting();
		double speed = boost ? 1.48 : 0.90;

		Vec3 vel = Vec3.ZERO;
		if (Math.abs(fwd) > 0.01) {
			vel = vel.add(look.scale(fwd * speed));
		} else if (boost) {
			vel = vel.add(look.scale(0.95));
		}
		if (Math.abs(side) > 0.01) {
			vel = vel.add(right.scale(-side * 0.65));
		}
		if (vel.lengthSqr() < 0.001) {
			// Gentle zero-G hover bob when coasting stationary in mid-air
			vel = new Vec3(0.0, Math.sin(this.tickCount * 0.14) * 0.025, 0.0);
		}

		this.setDeltaMovement(vel);
		if (this.level() instanceof ServerLevel sl) {
			if (vel.lengthSqr() > 0.06 && this.tickCount % 2 == 0) {
				Vec3 tail = this.position().subtract(look.scale(1.15));
				sl.sendParticles(ParticleTypes.END_ROD, tail.x, tail.y + 0.12, tail.z, boost ? 4 : 2, 0.22, 0.08, 0.22, 0.02);
				sl.sendParticles(ParticleTypes.CLOUD, tail.x, tail.y + 0.08, tail.z, 1, 0.18, 0.05, 0.18, 0.01);
			}
			if (boost && this.tickCount % 12 == 0) {
				sl.playSound(null, this.blockPosition(), SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 0.5f, 1.55f);
			}
		}
	}

	@Override
	public void travel(Vec3 travelVector) {
		if (this.isVehicle() && this.getControllingPassenger() instanceof Player) {
			// Pure zero-gravity 3D glide movement with zero vanilla ground friction!
			this.move(MoverType.SELF, this.getDeltaMovement());
			this.calculateEntityAnimation(false);
		} else {
			super.travel(travelVector);
		}
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!this.level().isClientSide() && !player.isPassenger() && this.getPassengers().size() < 2) {
			player.startRiding(this, true, false);
			return InteractionResult.SUCCESS;
		}
		return super.mobInteract(player, hand);
	}

	@Override
	public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
		return false;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	public void tick() {
		super.tick();
		this.setNoGravity(true);
		this.fallDistance = 0.0f;

		if (this.getFirstPassenger() instanceof Player) {
			this.everMounted = true;
			this.emptyTicks = 0;
			return;
		}

		if (this.level() instanceof ServerLevel sl) {
			this.setDeltaMovement(Vec3.ZERO);
			this.emptyTicks++;
			// Only return after pilot actually dismounts (or if never mounted after 2s timeout)
			if ((this.everMounted && this.emptyTicks >= 6) || this.emptyTicks >= 40) {
				ServerPlayer owner = this.ownerId != null ? sl.getServer().getPlayerList().getPlayer(this.ownerId) : null;
				ItemStack ret = new ItemStack(ModItems.SILVER_BOARD_ITEM);
				if (owner != null && owner.isAlive()) {
					owner.fallDistance = 0.0f;
					if (!owner.getInventory().add(ret)) {
						owner.spawnAtLocation(sl, ret);
					}
					sl.playSound(null, owner.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.9f, 1.4f);
				} else {
					this.spawnAtLocation(sl, ret);
				}
				this.discard();
			}
		}
	}
}

package com.smarthorde.entity;

import com.smarthorde.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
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
 * - Look anywhere + W to surf smoothly in full 3D space!
 * - Space = Cosmic climb & turbo boost!
 * - Shift = Safely dismount AND automatically return the glider item back to your inventory!
 * - Immune to fire/lava/water/fall damage!
 */
public class SilverBoardEntity extends PathfinderMob {
	private UUID ownerId;
	private int emptyTicks = 0;

	public SilverBoardEntity(EntityType<? extends SilverBoardEntity> type, Level level) {
		super(type, level);
		this.setNoGravity(true);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 20.0)
				.add(Attributes.MOVEMENT_SPEED, 0.45)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
	}

	public void setOwner(Player owner) {
		this.ownerId = owner.getUUID();
	}

	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
		return new Vec3(0.0, 0.24, 0.0);
	}

	@Override
	public LivingEntity getControllingPassenger() {
		return this.getFirstPassenger() instanceof Player p ? p : null;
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
	public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
		return false;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false; // indestructible cosmic surfboard!
	}

	@Override
	public void tick() {
		super.tick();
		this.setNoGravity(true);
		this.fallDistance = 0.0f;

		if (this.getFirstPassenger() instanceof Player pilot) {
			this.emptyTicks = 0;
			pilot.fallDistance = 0.0f;
			this.setYRot(pilot.getYRot());
			this.yRotO = this.getYRot();
			this.yBodyRot = this.getYRot();
			this.yHeadRot = this.getYRot();

			Vec3 look = pilot.getLookAngle().normalize();
			Vec3 right = new Vec3(-look.z, 0.0, look.x);
			if (right.lengthSqr() > 0.001) right = right.normalize();

			float fwd = pilot.zza;
			float side = pilot.xxa;
			boolean boost = pilot.isSprinting();
			double speed = boost ? 1.55 : 0.92;

			Vec3 vel = Vec3.ZERO;
			if (Math.abs(fwd) > 0.01f) {
				vel = vel.add(look.scale(fwd * speed));
			} else if (boost) {
				vel = vel.add(look.scale(0.95));
			}
			if (Math.abs(side) > 0.01f) {
				vel = vel.add(right.scale(-side * 0.55));
			}
			if (vel.lengthSqr() < 0.001) {
				// Smooth zero-G hover bob when coasting
				vel = new Vec3(0.0, Math.sin(this.tickCount * 0.14f) * 0.03, 0.0);
			}

			this.setDeltaMovement(vel);
			if (this.level() instanceof ServerLevel sl) {
				if (pilot instanceof ServerPlayer sp) {
					sp.connection.send(new ClientboundSetEntityMotionPacket(this.getId(), vel));
				}
				if (vel.lengthSqr() > 0.08 && this.tickCount % 2 == 0) {
					Vec3 tail = this.position().subtract(look.scale(1.1));
					sl.sendParticles(ParticleTypes.END_ROD, tail.x, tail.y + 0.12, tail.z, boost ? 4 : 2, 0.22, 0.08, 0.22, 0.02);
					sl.sendParticles(ParticleTypes.CLOUD, tail.x, tail.y + 0.08, tail.z, 1, 0.18, 0.05, 0.18, 0.01);
				}
				if (boost && this.tickCount % 10 == 0) {
					sl.playSound(null, this.blockPosition(), SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 0.55f, 1.55f);
				}
			}
		} else if (this.level() instanceof ServerLevel sl) {
			this.setDeltaMovement(Vec3.ZERO);
			this.emptyTicks++;
			// Return the glider item right back to owner the moment they dismount!
			if (this.emptyTicks >= 4) {
				ServerPlayer owner = this.ownerId != null ? sl.getServer().getPlayerList().getPlayer(this.ownerId) : null;
				if (owner != null && owner.isAlive()) {
					owner.fallDistance = 0.0f;
					ItemStack ret = new ItemStack(ModItems.SILVER_BOARD_ITEM);
					if (!owner.getInventory().add(ret)) {
						owner.spawnAtLocation(sl, ret);
					}
					sl.playSound(null, owner.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.9f, 1.4f);
				} else {
					this.spawnAtLocation(sl, new ItemStack(ModItems.SILVER_BOARD_ITEM));
				}
				this.discard();
			}
		}
	}
}

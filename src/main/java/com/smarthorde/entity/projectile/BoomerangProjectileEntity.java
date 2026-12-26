package com.smarthorde.entity.projectile;

import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class BoomerangProjectileEntity extends ThrowableItemProjectile {
	private int ageTicks = 0;
	private boolean returning = false;
	private int pierceCount = 0;
	private final Set<UUID> hitIds = new HashSet<>();

	public BoomerangProjectileEntity(EntityType<? extends BoomerangProjectileEntity> type, Level level) {
		super(type, level);
		this.setNoGravity(true);
	}

	public BoomerangProjectileEntity(Level level, LivingEntity owner) {
		super(ModEntities.BOOMERANG_PROJECTILE, owner, level, new ItemStack(ModItems.MINER_BOOMERANG));
		this.setNoGravity(true);
	}

	@Override
	protected Item getDefaultItem() {
		return ModItems.MINER_BOOMERANG;
	}

	@Override
	public void tick() {
		super.tick();
		this.ageTicks++;
		if (!(this.level() instanceof ServerLevel level)) {
			return;
		}
		if (this.ageTicks % 2 == 0) {
			level.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY(), this.getZ(), 1, 0.08, 0.08, 0.08, 0.01);
		}
		if (this.ageTicks >= 16 || this.pierceCount >= 3) {
			this.returning = true;
		}
		if (this.returning) {
			Entity owner = this.getOwner();
			if (owner == null || !owner.isAlive() || this.ageTicks > 80) {
				this.discard();
				return;
			}
			Vec3 toOwner = owner.getEyePosition().subtract(this.position());
			if (toOwner.lengthSqr() < 2.25) {
				level.playSound(null, owner.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 0.5f, 1.5f);
				this.discard();
				return;
			}
			this.setDeltaMovement(toOwner.normalize().scale(1.35));
		}
	}

	@Override
	protected void onHitEntity(EntityHitResult result) {
		if (!(this.level() instanceof ServerLevel level)) return;
		Entity target = result.getEntity();
		Entity owner = this.getOwner();
		if (target == owner || !(target instanceof LivingEntity living)) return;
		if (!this.hitIds.add(target.getUUID())) return;

		this.pierceCount++;
		// If zombie is blocking with a shield, boomerang shatters the guard!
		if (living instanceof Zombie z && z.isUsingItem()) {
			z.stopUsingItem();
			level.playSound(null, z.blockPosition(), SoundEvents.SHIELD_BREAK.value(), SoundSource.PLAYERS, 1.0f, 1.0f);
		}
		living.hurtServer(level, level.damageSources().thrown(this, owner), 7.5f);
		level.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY() + 0.9, target.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
		if (this.pierceCount >= 3) {
			this.returning = true;
		}
	}

	@Override
	protected void onHitBlock(BlockHitResult result) {
		this.returning = true;
	}
}

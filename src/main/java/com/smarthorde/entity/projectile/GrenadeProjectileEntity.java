package com.smarthorde.entity.projectile;

import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import com.smarthorde.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

public class GrenadeProjectileEntity extends ThrowableItemProjectile {
	private boolean championShot = false;

	public GrenadeProjectileEntity(EntityType<? extends GrenadeProjectileEntity> type, Level level) {
		super(type, level);
	}

	public GrenadeProjectileEntity(Level level, LivingEntity owner, boolean championShot) {
		super(ModEntities.GRENADE_PROJECTILE, owner, level, new ItemStack(ModItems.GUNPOWDER_GRENADE));
		this.championShot = championShot;
	}

	@Override
	protected Item getDefaultItem() {
		return ModItems.GUNPOWDER_GRENADE;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level() instanceof ServerLevel serverLevel) {
			serverLevel.sendParticles(
					this.championShot ? ParticleTypes.FLAME : ParticleTypes.SMOKE,
					this.getX(), this.getY(), this.getZ(),
					1, 0.04, 0.04, 0.04, 0.01
			);
		}
	}

	@Override
	protected void onHit(HitResult result) {
		super.onHit(result);
		if (this.level() instanceof ServerLevel serverLevel) {
			float power = this.championShot ? 5.5f : 2.6f;
			if (this.championShot) {
				serverLevel.playSound(null, this.blockPosition(), ModSounds.JOHN_CENA_BLAST, SoundSource.PLAYERS, 1.8f, 1.0f);
				serverLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY(), this.getZ(), 2, 0.4, 0.4, 0.4, 0.0);
			}
			serverLevel.explode(this, this.getX(), this.getY(), this.getZ(), power, false, Level.ExplosionInteraction.TNT);
			this.discard();
		}
	}
}

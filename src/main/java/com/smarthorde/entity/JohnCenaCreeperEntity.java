package com.smarthorde.entity;

import com.smarthorde.config.ModConfig;
import com.smarthorde.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public class JohnCenaCreeperEntity extends Creeper {
	private static final EntityDataAccessor<Boolean> DATA_REVEALED =
			SynchedEntityData.defineId(JohnCenaCreeperEntity.class, EntityDataSerializers.BOOLEAN);
	private boolean playedFanfare = false;
	private Boolean showcaseRevealed = null;

	public void setShowcaseRevealed(Boolean revealed) {
		this.showcaseRevealed = revealed;
		if (revealed != null) {
			this.entityData.set(DATA_REVEALED, revealed);
		}
	}

	public JohnCenaCreeperEntity(EntityType<? extends JohnCenaCreeperEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Creeper.createAttributes()
				.add(Attributes.MAX_HEALTH, 28.0)
				.add(Attributes.MOVEMENT_SPEED, 0.28)
				.add(Attributes.FOLLOW_RANGE, 32.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_REVEALED, false);
	}

	public boolean isRevealed() {
		return this.entityData.get(DATA_REVEALED);
	}

	@Override
	public void tick() {
		super.tick();
		if (!this.level().isClientSide() && this.isAlive()) {
			if (this.showcaseRevealed != null) {
				if (isRevealed() != this.showcaseRevealed) {
					this.entityData.set(DATA_REVEALED, this.showcaseRevealed);
				}
				return;
			}
			Player nearest = this.level().getNearestPlayer(this, ModConfig.INSTANCE.johnCenaRevealDistance);
			boolean shouldReveal = this.getSwellDir() > 0 || this.isIgnited() || nearest != null;
			if (shouldReveal != isRevealed()) {
				this.entityData.set(DATA_REVEALED, shouldReveal);
			}
			// Trigger John Cena arena horn blast as soon as fuse starts!
			if ((this.getSwellDir() > 0 || this.isIgnited()) && !this.playedFanfare) {
				this.playedFanfare = true;
				this.level().playSound(
						null,
						this.getX(),
						this.getY(),
						this.getZ(),
						ModSounds.JOHN_CENA_BLAST,
						SoundSource.HOSTILE,
						2.4f,
						1.0f
				);
			}
			if (this.getSwellDir() <= 0 && !this.isIgnited()) {
				this.playedFanfare = false;
			}
		}
	}

	public void triggerChampionExplosion() {
		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		float power = ModConfig.INSTANCE.johnCenaExplosionPower;
		if (this.isPowered()) {
			power *= 1.35f;
		}
		this.dead = true;
		if (!this.playedFanfare) {
			serverLevel.playSound(
					null,
					this.getX(),
					this.getY(),
					this.getZ(),
					ModSounds.JOHN_CENA_BLAST,
					SoundSource.HOSTILE,
					3.0f,
					1.0f
			);
		}
		serverLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 1.0, this.getZ(), 3, 0.8, 0.8, 0.8, 0.0);
		// Vanilla blast physics: obsidian/bedrock hold naturally; walls & chests break
		serverLevel.explode(this, this.getX(), this.getY(), this.getZ(), power, false, Level.ExplosionInteraction.MOB);
		this.discard();
	}
}

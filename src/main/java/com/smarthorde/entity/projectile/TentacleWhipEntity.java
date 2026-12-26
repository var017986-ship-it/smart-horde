package com.smarthorde.entity.projectile;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Purely visual colossal articulated Kraken tentacle entity linking the player's
 * Abyssal Tentacle whip straight to the grabbed mob while slamming it up to 10 times!
 */
public class TentacleWhipEntity extends Entity {
	private static final EntityDataAccessor<Integer> DATA_OWNER_ID =
			SynchedEntityData.defineId(TentacleWhipEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_TARGET_ID =
			SynchedEntityData.defineId(TentacleWhipEntity.class, EntityDataSerializers.INT);

	public TentacleWhipEntity(EntityType<? extends TentacleWhipEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_OWNER_ID, -1);
		builder.define(DATA_TARGET_ID, -1);
	}

	public void bindEntities(int ownerId, int targetId) {
		this.entityData.set(DATA_OWNER_ID, ownerId);
		this.entityData.set(DATA_TARGET_ID, targetId);
	}

	public int getOwnerEntityId() {
		return this.entityData.get(DATA_OWNER_ID);
	}

	public int getTargetEntityId() {
		return this.entityData.get(DATA_TARGET_ID);
	}

	@Override
	public void tick() {
		super.tick();
		if (this.tickCount > 600) {
			this.discard();
			return;
		}
		Entity owner = this.level().getEntity(getOwnerEntityId());
		Entity target = this.level().getEntity(getTargetEntityId());
		if (owner == null || !owner.isAlive() || target == null || !target.isAlive()) {
			if (!this.level().isClientSide()) {
				this.discard();
			}
			return;
		}
		this.setPos(owner.getX(), owner.getY() + 1.2, owner.getZ());
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}

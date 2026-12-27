package com.smarthorde.entity;

import com.smarthorde.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.lang.ref.WeakReference;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Real 3D Web Tether, Physics Swing & Hard Wall/Floor Web-Pin (v2.1.0):
 * - MODE_SWING (0): STRICT solid-block raycast (NEVER latches onto empty sky!).
 *   Pulls the player elastically along a braided 3D silk rope anchored with a starburst web-splat.
 * - MODE_PIN (1): Shift+RMB slams the target onto the nearest solid wall (or floor underneath)
 *   and HARD-PINS them for 6.0s inside a 3D cocoon with 6 taut silk anchor cables!
 */
public class WebLineEntity extends Entity {
	public static final int MODE_SWING = 0;
	public static final int MODE_PIN = 1;
	public static final double MAX_SWING_RANGE = 56.0;
	public static final double MAX_PIN_RANGE = 32.0;
	public static final int SWING_MAX_TICKS = 28;
	public static final int PIN_DURATION_TICKS = 120; // 6.0s hard pin!

	private static final EntityDataAccessor<Integer> DATA_MODE =
			SynchedEntityData.defineId(WebLineEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_OWNER_ID =
			SynchedEntityData.defineId(WebLineEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_TARGET_ID =
			SynchedEntityData.defineId(WebLineEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_COLOR =
			SynchedEntityData.defineId(WebLineEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_AX =
			SynchedEntityData.defineId(WebLineEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_AY =
			SynchedEntityData.defineId(WebLineEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_AZ =
			SynchedEntityData.defineId(WebLineEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_NX =
			SynchedEntityData.defineId(WebLineEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_NY =
			SynchedEntityData.defineId(WebLineEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_NZ =
			SynchedEntityData.defineId(WebLineEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_AGE =
			SynchedEntityData.defineId(WebLineEntity.class, EntityDataSerializers.INT);

	private static final Map<UUID, WeakReference<WebLineEntity>> ACTIVE_SWING_BY_OWNER = new ConcurrentHashMap<>();
	private static final Map<UUID, PinnedState> ACTIVE_PINS = new ConcurrentHashMap<>();

	private static final class PinnedState {
		final UUID webId;
		final WeakReference<LivingEntity> entityRef;
		final boolean wasNoGravity;
		final Vec3 pinPos;
		final long expireTick;

		PinnedState(UUID webId, LivingEntity le, boolean wasNoGravity, Vec3 pinPos, long expireTick) {
			this.webId = webId;
			this.entityRef = new WeakReference<>(le);
			this.wasNoGravity = wasNoGravity;
			this.pinPos = pinPos;
			this.expireTick = expireTick;
		}
	}

	private UUID ownerUuid;
	private UUID targetUuid;
	private Vec3 pinPos = Vec3.ZERO;
	private Vec3 wallNormal = new Vec3(0.0, 1.0, 0.0);
	private boolean targetWasNoGravity = false;
	private boolean released = false;

	public WebLineEntity(EntityType<? extends WebLineEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	public static void clearAll() {
		ACTIVE_SWING_BY_OWNER.clear();
		ACTIVE_PINS.clear();
	}

	/** Fires a real physics Web-Swing strictly requiring a SOLID block hit (no sky-grabbing!). */
	public static boolean fireSwing(ServerLevel sl, ServerPlayer sp, int colorHex) {
		// Release any existing swing cleanly first
		releaseSwingFor(sp.getUUID());

		Vec3 eye = sp.getEyePosition();
		Vec3 look = sp.getLookAngle().normalize();
		Vec3 end = eye.add(look.scale(MAX_SWING_RANGE));
		BlockHitResult hit = sl.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp));

		if (hit.getType() != HitResult.Type.BLOCK) {
			// Missed into empty sky -> subtle dry puff, NO air launch!
			sl.playSound(null, sp.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 0.45f, 1.95f);
			Vec3 puff = eye.add(look.scale(2.2));
			sl.sendParticles(new DustParticleOptions(colorHex, 0.7f), puff.x, puff.y, puff.z, 5, 0.14, 0.14, 0.14, 0.03);
			return false;
		}

		Vec3 anchor = hit.getLocation();
		Direction face = hit.getDirection();
		Vec3 normal = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
		double dist = anchor.distanceTo(sp.position());
		if (dist < 2.2) {
			return false;
		}

		WebLineEntity web = ModEntities.WEB_LINE.create(sl, EntitySpawnReason.EVENT);
		if (web == null) return false;
		web.ownerUuid = sp.getUUID();
		web.wallNormal = normal;
		web.setPos(anchor.x, anchor.y, anchor.z);
		web.entityData.set(DATA_MODE, MODE_SWING);
		web.entityData.set(DATA_OWNER_ID, sp.getId());
		web.entityData.set(DATA_TARGET_ID, -1);
		web.entityData.set(DATA_COLOR, colorHex);
		web.entityData.set(DATA_AX, (float) anchor.x);
		web.entityData.set(DATA_AY, (float) anchor.y);
		web.entityData.set(DATA_AZ, (float) anchor.z);
		web.entityData.set(DATA_NX, (float) normal.x);
		web.entityData.set(DATA_NY, (float) normal.y);
		web.entityData.set(DATA_NZ, (float) normal.z);
		web.entityData.set(DATA_AGE, 0);
		sl.addFreshEntity(web);
		ACTIVE_SWING_BY_OWNER.put(sp.getUUID(), new WeakReference<>(web));

		// Immediate crisp initial pull along the rope
		Vec3 toAnchor = anchor.subtract(sp.position().add(0.0, 0.8, 0.0)).normalize();
		Vec3 kick = toAnchor.scale(1.18).add(0.0, 0.24, 0.0);
		sp.setDeltaMovement(kick);
		sp.fallDistance = 0.0f;
		sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), kick));

		sl.playSound(null, sp.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1.15f, 1.55f);
		sl.playSound(null, hit.getBlockPos(), SoundEvents.SLIME_BLOCK_PLACE, SoundSource.BLOCKS, 0.7f, 1.6f);
		sl.sendParticles(new DustParticleOptions(colorHex, 1.1f), anchor.x, anchor.y, anchor.z, 8, 0.16, 0.16, 0.16, 0.04);
		return true;
	}

	/** Shift+RMB: violently pins a target onto the nearest solid wall (or floor underneath) for 6.0s! */
	public static boolean firePin(ServerLevel sl, ServerPlayer sp, int colorHex) {
		Vec3 eye = sp.getEyePosition();
		Vec3 look = sp.getLookAngle().normalize();

		LivingEntity target = null;
		double bestScore = Double.MAX_VALUE;
		AABB search = AABB.ofSize(eye.add(look.scale(MAX_PIN_RANGE * 0.5)), MAX_PIN_RANGE + 4.0, 16.0, MAX_PIN_RANGE + 4.0);
		for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, search, LivingEntity::isAlive)) {
			if (le == sp) continue;
			if (le instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
			Vec3 to = le.getBoundingBox().getCenter().subtract(eye);
			double dist = to.length();
			if (dist > MAX_PIN_RANGE || dist < 0.8) continue;
			double dot = to.normalize().dot(look);
			if (dot < 0.82) continue;
			double score = dist * (1.25 - dot);
			if (score < bestScore) {
				bestScore = score;
				target = le;
			}
		}
		if (target == null) return false;

		// Search nearest solid wall BEHIND or BESIDE target (up to 7 blks), else floor directly beneath!
		Vec3 tCenter = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
		Vec3 shotFlat = new Vec3(look.x, 0.0, look.z);
		if (shotFlat.lengthSqr() > 1.0E-4) shotFlat = shotFlat.normalize();
		else shotFlat = new Vec3(0.0, 0.0, 1.0);

		Vec3[] dirs = {
				shotFlat,
				new Vec3(1, 0, 0), new Vec3(-1, 0, 0),
				new Vec3(0, 0, 1), new Vec3(0, 0, -1),
				new Vec3(0, -1, 0)
		};
		Vec3 chosenAnchor = null;
		Vec3 chosenNormal = new Vec3(0.0, 1.0, 0.0);
		Vec3 chosenPinPos = null;
		double halfW = Math.max(0.35, target.getBbWidth() * 0.52);

		for (int i = 0; i < dirs.length; i++) {
			double range = (i == 0) ? 7.5 : (i == 5 ? 6.0 : 4.5);
			BlockHitResult bh = sl.clip(new ClipContext(tCenter, tCenter.add(dirs[i].scale(range)),
					ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target));
			if (bh.getType() == HitResult.Type.BLOCK) {
				Direction face = bh.getDirection();
				Vec3 n = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
				Vec3 loc = bh.getLocation();
				if (face == Direction.UP) {
					chosenAnchor = loc;
					chosenNormal = n;
					chosenPinPos = new Vec3(loc.x, loc.y + 0.02, loc.z);
				} else {
					chosenAnchor = loc;
					chosenNormal = n;
					chosenPinPos = new Vec3(loc.x + n.x * halfW, loc.y - target.getBbHeight() * 0.45, loc.z + n.z * halfW);
				}
				break;
			}
		}

		if (chosenAnchor == null) {
			// Fallback: anchor to target's current spot pressed down
			chosenAnchor = target.position();
			chosenNormal = new Vec3(0.0, 1.0, 0.0);
			chosenPinPos = target.position();
		}

		// Cleanly release any previous pin on this same target
		releasePinFor(sl, target.getUUID());

		boolean wasNoGrav = target.isNoGravity();
		target.setNoGravity(true);
		target.setPos(chosenPinPos.x, chosenPinPos.y, chosenPinPos.z);
		target.setDeltaMovement(Vec3.ZERO);
		target.fallDistance = 0.0f;
		if (target instanceof Mob m) {
			m.getNavigation().stop();
		}
		target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, PIN_DURATION_TICKS + 10, 127, false, false, false));
		target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, PIN_DURATION_TICKS + 10, 1, false, false, false));
		target.hurtServer(sl, sl.damageSources().playerAttack(sp), 4.0f);
		if (target instanceof ServerPlayer tp) {
			tp.connection.send(new ClientboundSetEntityMotionPacket(tp.getId(), Vec3.ZERO));
		}

		WebLineEntity web = ModEntities.WEB_LINE.create(sl, EntitySpawnReason.EVENT);
		if (web == null) {
			target.setNoGravity(wasNoGrav);
			return false;
		}
		web.ownerUuid = sp.getUUID();
		web.targetUuid = target.getUUID();
		web.pinPos = chosenPinPos;
		web.wallNormal = chosenNormal;
		web.targetWasNoGravity = wasNoGrav;
		web.setPos(chosenAnchor.x, chosenAnchor.y, chosenAnchor.z);
		web.entityData.set(DATA_MODE, MODE_PIN);
		web.entityData.set(DATA_OWNER_ID, sp.getId());
		web.entityData.set(DATA_TARGET_ID, target.getId());
		web.entityData.set(DATA_COLOR, colorHex);
		web.entityData.set(DATA_AX, (float) chosenAnchor.x);
		web.entityData.set(DATA_AY, (float) chosenAnchor.y);
		web.entityData.set(DATA_AZ, (float) chosenAnchor.z);
		web.entityData.set(DATA_NX, (float) chosenNormal.x);
		web.entityData.set(DATA_NY, (float) chosenNormal.y);
		web.entityData.set(DATA_NZ, (float) chosenNormal.z);
		web.entityData.set(DATA_AGE, 0);
		sl.addFreshEntity(web);

		ACTIVE_PINS.put(target.getUUID(), new PinnedState(web.getUUID(), target, wasNoGrav, chosenPinPos, sl.getGameTime() + PIN_DURATION_TICKS + 10L));

		sl.playSound(null, sp.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1.3f, 1.45f);
		sl.playSound(null, BlockPos.containing(chosenAnchor), SoundEvents.SLIME_BLOCK_PLACE, SoundSource.HOSTILE, 1.4f, 0.72f);
		sl.sendParticles(new DustParticleOptions(colorHex, 1.4f), chosenPinPos.x, chosenPinPos.y + target.getBbHeight() * 0.5, chosenPinPos.z, 22, 0.45, 0.55, 0.45, 0.08);
		sl.sendParticles(ParticleTypes.CLOUD, chosenPinPos.x, chosenPinPos.y + 0.5, chosenPinPos.z, 8, 0.35, 0.45, 0.35, 0.04);
		return true;
	}

	private static void releaseSwingFor(UUID ownerId) {
		WeakReference<WebLineEntity> ref = ACTIVE_SWING_BY_OWNER.remove(ownerId);
		if (ref != null) {
			WebLineEntity w = ref.get();
			if (w != null && w.isAlive()) {
				w.discard();
			}
		}
	}

	private static void releasePinFor(ServerLevel sl, UUID targetId) {
		PinnedState ps = ACTIVE_PINS.remove(targetId);
		if (ps == null) return;
		LivingEntity le = ps.entityRef.get();
		if (le == null) {
			Entity e = sl.getEntity(targetId);
			if (e instanceof LivingEntity found) le = found;
		}
		if (le != null) {
			le.setNoGravity(ps.wasNoGravity);
		}
		Entity w = sl.getEntity(ps.webId);
		if (w != null && w.isAlive()) {
			w.discard();
		}
	}

	/** Safety sweep ensuring pinned victims always get gravity restored even on unload/death. */
	public static void tickSafety(ServerLevel sl) {
		long gt = sl.getGameTime();
		Iterator<Map.Entry<UUID, PinnedState>> it = ACTIVE_PINS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, PinnedState> entry = it.next();
			PinnedState ps = entry.getValue();
			LivingEntity le = ps.entityRef.get();
			if (le == null || !le.isAlive() || gt >= ps.expireTick) {
				if (le != null && le.level() == sl) {
					le.setNoGravity(ps.wasNoGravity);
				}
				it.remove();
			}
		}
	}

	public int getMode() { return this.entityData.get(DATA_MODE); }
	public int getOwnerEntityId() { return this.entityData.get(DATA_OWNER_ID); }
	public int getTargetEntityId() { return this.entityData.get(DATA_TARGET_ID); }
	public int getColorHex() { return this.entityData.get(DATA_COLOR); }
	public Vec3 getAnchorPos() { return new Vec3(this.entityData.get(DATA_AX), this.entityData.get(DATA_AY), this.entityData.get(DATA_AZ)); }
	public Vec3 getWallNormal() { return new Vec3(this.entityData.get(DATA_NX), this.entityData.get(DATA_NY), this.entityData.get(DATA_NZ)); }
	public int getWebAge() { return this.entityData.get(DATA_AGE); }

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_MODE, MODE_SWING);
		builder.define(DATA_OWNER_ID, -1);
		builder.define(DATA_TARGET_ID, -1);
		builder.define(DATA_COLOR, 0xFFFFFFFF);
		builder.define(DATA_AX, 0.0f);
		builder.define(DATA_AY, 0.0f);
		builder.define(DATA_AZ, 0.0f);
		builder.define(DATA_NX, 0.0f);
		builder.define(DATA_NY, 1.0f);
		builder.define(DATA_NZ, 0.0f);
		builder.define(DATA_AGE, 0);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel sl)) return;
		int age = this.entityData.get(DATA_AGE) + 1;
		this.entityData.set(DATA_AGE, age);

		if (getMode() == MODE_SWING) {
			Entity ownerEnt = this.ownerUuid != null ? sl.getEntity(this.ownerUuid) : null;
			if (!(ownerEnt instanceof ServerPlayer sp) || !sp.isAlive() || (age > 6 && sp.isCrouching()) || age >= SWING_MAX_TICKS) {
				releaseAndDiscard(sl);
				return;
			}
			Vec3 anchor = getAnchorPos();
			Vec3 diff = anchor.subtract(sp.position().add(0.0, 0.9, 0.0));
			double dist = diff.length();
			if (dist <= 3.1 || dist > MAX_SWING_RANGE + 8.0) {
				releaseAndDiscard(sl);
				return;
			}
			// Smooth elastic pull/swing toward anchor (preserves momentum & lifts over ledges!)
			Vec3 pullDir = diff.normalize();
			Vec3 cur = sp.getDeltaMovement();
			double pullStrength = Math.min(1.55, 0.72 + dist * 0.032);
			Vec3 targetVel = pullDir.scale(pullStrength).add(0.0, pullDir.y > -0.2 ? 0.14 : 0.0, 0.0);
			Vec3 next = cur.scale(0.35).add(targetVel.scale(0.65));
			sp.setDeltaMovement(next);
			sp.fallDistance = 0.0f;
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), next));
			if (age % 3 == 0) {
				sl.sendParticles(new DustParticleOptions(getColorHex(), 0.75f), sp.getX(), sp.getY() + 1.0, sp.getZ(), 1, 0.1, 0.1, 0.1, 0.0);
			}
			return;
		}

		// MODE_PIN: lock target tightly onto wall/floor for 6.0s!
		Entity tgtEnt = this.targetUuid != null ? sl.getEntity(this.targetUuid) : null;
		if (!(tgtEnt instanceof LivingEntity tgt) || !tgt.isAlive() || age >= PIN_DURATION_TICKS) {
			releaseAndDiscard(sl);
			return;
		}
		tgt.setNoGravity(true);
		tgt.setPos(this.pinPos.x, this.pinPos.y, this.pinPos.z);
		tgt.setDeltaMovement(Vec3.ZERO);
		tgt.fallDistance = 0.0f;
		if (tgt instanceof Mob m) {
			m.getNavigation().stop();
		}
		if (tgt instanceof ServerPlayer tp) {
			tp.connection.send(new ClientboundSetEntityMotionPacket(tp.getId(), Vec3.ZERO));
		}
		if (age % 12 == 0) {
			sl.sendParticles(new DustParticleOptions(getColorHex(), 0.85f),
					this.pinPos.x, this.pinPos.y + tgt.getBbHeight() * 0.5, this.pinPos.z, 3, 0.25, 0.35, 0.25, 0.01);
		}
	}

	private void releaseAndDiscard(ServerLevel sl) {
		if (this.released) return;
		this.released = true;
		if (getMode() == MODE_SWING && this.ownerUuid != null) {
			WeakReference<WebLineEntity> ref = ACTIVE_SWING_BY_OWNER.get(this.ownerUuid);
			if (ref != null && ref.get() == this) {
				ACTIVE_SWING_BY_OWNER.remove(this.ownerUuid);
			}
		} else if (getMode() == MODE_PIN && this.targetUuid != null) {
			ACTIVE_PINS.remove(this.targetUuid);
			Entity t = sl.getEntity(this.targetUuid);
			if (t instanceof LivingEntity le) {
				le.setNoGravity(this.targetWasNoGravity);
				sl.sendParticles(ParticleTypes.CLOUD, le.getX(), le.getY() + le.getBbHeight() * 0.5, le.getZ(), 6, 0.3, 0.35, 0.3, 0.05);
			}
		}
		this.discard();
	}

	@Override
	public void remove(RemovalReason reason) {
		if (this.level() instanceof ServerLevel sl && !this.released) {
			releaseAndDiscard(sl);
		}
		super.remove(reason);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		this.discard();
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}

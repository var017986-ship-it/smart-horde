package com.smarthorde.entity;

import com.smarthorde.registry.ModEntities;
import com.smarthorde.system.SymbiotePlayerManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * 3D World-Space Ability FX & Projectile Entity for Red, Green, White, and Purple Symbiotes:
 *   0 = RED_BLADE_STORM   (Carnage: 6 spinning 3D crimson scythe blades + spiral blood ribbons, follows caster!)
 *   1 = GREEN_ACID_GLOB   (Toxin: physical arcing wobbling 3D acid orb -> explodes into poison cloud + spires!)
 *   2 = GREEN_ACID_POOL   (Toxin: 6 erupting jagged 3D emerald crystal spires + bubbling toxic ring!)
 *   3 = WHITE_PURIFY_NOVA (Anti-Venom: expanding 3D pearl-gold dome + sky beam pillar + 8 crystal shards!)
 *   4 = PURPLE_VOID_RIFT  (Phantom: spinning jagged 3D violet-black rift vortex + twin shadow-lance claws!)
 */
public class SymbioteFxEntity extends Entity {
	public static final int KIND_RED_BLADE_STORM = 0;
	public static final int KIND_GREEN_ACID_GLOB = 1;
	public static final int KIND_GREEN_ACID_POOL = 2;
	public static final int KIND_WHITE_PURIFY_NOVA = 3;
	public static final int KIND_PURPLE_VOID_RIFT = 4;

	private static final DustParticleOptions GREEN_DUST = new DustParticleOptions(0xFF3CD448, 1.9f);
	private static final DustParticleOptions RED_DUST = new DustParticleOptions(0xFFD81822, 1.7f);

	private static final EntityDataAccessor<Integer> DATA_KIND =
			SynchedEntityData.defineId(SymbioteFxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_AGE =
			SynchedEntityData.defineId(SymbioteFxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_LIFE =
			SynchedEntityData.defineId(SymbioteFxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_SCALE =
			SynchedEntityData.defineId(SymbioteFxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_CASTER_ID =
			SynchedEntityData.defineId(SymbioteFxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_AIM_X =
			SynchedEntityData.defineId(SymbioteFxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_AIM_Y =
			SynchedEntityData.defineId(SymbioteFxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_AIM_Z =
			SynchedEntityData.defineId(SymbioteFxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_FLAG =
			SynchedEntityData.defineId(SymbioteFxEntity.class, EntityDataSerializers.INT);

	private UUID casterUuid;
	private int casterVariant = SymbiotePlayerManager.VAR_RED;
	private boolean spawnsPool = false;
	private float impactDamage = 14.0f;
	private int poisonAmp = 2;
	private double vx, vy, vz;

	public SymbioteFxEntity(EntityType<? extends SymbioteFxEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_KIND, KIND_RED_BLADE_STORM);
		builder.define(DATA_AGE, 0);
		builder.define(DATA_LIFE, 30);
		builder.define(DATA_SCALE, 1.0f);
		builder.define(DATA_CASTER_ID, -1);
		builder.define(DATA_AIM_X, 0.0f);
		builder.define(DATA_AIM_Y, 0.0f);
		builder.define(DATA_AIM_Z, 1.0f);
		builder.define(DATA_FLAG, 0);
	}

	public int getKind() { return this.entityData.get(DATA_KIND); }
	public int getFxAge() { return this.entityData.get(DATA_AGE); }
	public int getLife() { return this.entityData.get(DATA_LIFE); }
	public float getFxScale() { return this.entityData.get(DATA_SCALE); }
	public int getCasterId() { return this.entityData.get(DATA_CASTER_ID); }
	public Vec3 getAimDir() { return new Vec3(this.entityData.get(DATA_AIM_X), this.entityData.get(DATA_AIM_Y), this.entityData.get(DATA_AIM_Z)); }
	public int getFlag() { return this.entityData.get(DATA_FLAG); }

	public static SymbioteFxEntity spawnFx(ServerLevel sl, int kind, LivingEntity caster, Vec3 pos,
										   Vec3 aimDir, int life, float scale, int flag) {
		SymbioteFxEntity fx = ModEntities.SYMBIOTE_FX.create(sl, EntitySpawnReason.EVENT);
		if (fx == null) return null;
		Vec3 dir = aimDir.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : aimDir.normalize();
		fx.casterUuid = caster != null ? caster.getUUID() : null;
		fx.entityData.set(DATA_KIND, kind);
		fx.entityData.set(DATA_LIFE, life);
		fx.entityData.set(DATA_SCALE, Mth.clamp(scale, 0.45f, 1.8f));
		fx.entityData.set(DATA_CASTER_ID, caster != null ? caster.getId() : -1);
		fx.entityData.set(DATA_AIM_X, (float) dir.x);
		fx.entityData.set(DATA_AIM_Y, (float) dir.y);
		fx.entityData.set(DATA_AIM_Z, (float) dir.z);
		fx.entityData.set(DATA_FLAG, flag);
		fx.casterVariant = switch (kind) {
			case KIND_RED_BLADE_STORM -> SymbiotePlayerManager.VAR_RED;
			case KIND_GREEN_ACID_GLOB, KIND_GREEN_ACID_POOL -> SymbiotePlayerManager.VAR_GREEN;
			case KIND_WHITE_PURIFY_NOVA -> SymbiotePlayerManager.VAR_WHITE;
			default -> SymbiotePlayerManager.VAR_PURPLE;
		};
		fx.setPos(pos.x, pos.y, pos.z);
		sl.addFreshEntity(fx);
		return fx;
	}

	public static SymbioteFxEntity spawnAcidGlob(ServerLevel sl, LivingEntity caster, Vec3 origin, Vec3 velocity,
												 float scale, boolean spawnsPool, float damage, int poisonAmp) {
		SymbioteFxEntity glob = spawnFx(sl, KIND_GREEN_ACID_GLOB, caster, origin, velocity, 48, scale, spawnsPool ? 1 : 0);
		if (glob == null) return null;
		glob.vx = velocity.x;
		glob.vy = velocity.y;
		glob.vz = velocity.z;
		glob.spawnsPool = spawnsPool;
		glob.impactDamage = damage;
		glob.poisonAmp = poisonAmp;
		glob.setDeltaMovement(velocity);
		return glob;
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel sl)) return;

		int age = getFxAge() + 1;
		this.entityData.set(DATA_AGE, age);
		int life = getLife();
		int kind = getKind();

		if (kind == KIND_GREEN_ACID_GLOB) {
			tickAcidGlob(sl, age, life);
			return;
		}

		if (age > life) {
			this.discard();
			return;
		}

		if (kind == KIND_RED_BLADE_STORM) {
			Entity caster = this.casterUuid != null ? sl.getEntity(this.casterUuid) : sl.getEntity(getCasterId());
			if (caster != null && caster.isAlive()) {
				this.setPos(caster.getX(), caster.getY() + caster.getBbHeight() * 0.55, caster.getZ());
			}
			if (age % 3 == 0) {
				double r = 2.6 * getFxScale();
				double a = age * 0.9;
				sl.sendParticles(RED_DUST, this.getX() + Math.cos(a) * r, this.getY(), this.getZ() + Math.sin(a) * r, 2, 0.2, 0.2, 0.2, 0.08);
			}
		} else if (kind == KIND_GREEN_ACID_POOL) {
			if (age % 5 == 0) {
				double r = 3.0 * getFxScale();
				double a = sl.getRandom().nextDouble() * Math.PI * 2.0;
				double rr = sl.getRandom().nextDouble() * r;
				sl.sendParticles(GREEN_DUST, this.getX() + Math.cos(a) * rr, this.getY() + 0.35, this.getZ() + Math.sin(a) * rr, 1, 0.15, 0.12, 0.15, 0.03);
			}
		} else if (kind == KIND_WHITE_PURIFY_NOVA) {
			if (age % 4 == 0 && age <= 18) {
				sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 0.8, this.getZ(), 6, 2.2 * getFxScale(), 1.4, 2.2 * getFxScale(), 0.06);
			}
		} else if (kind == KIND_PURPLE_VOID_RIFT) {
			if (age % 3 == 0 && age <= 18) {
				sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY(), this.getZ(), 4, 0.6 * getFxScale(), 0.8 * getFxScale(), 0.6 * getFxScale(), 0.18);
			}
		}
	}

	private void tickAcidGlob(ServerLevel sl, int age, int life) {
		Vec3 prev = this.position();
		this.vy -= 0.055;
		Vec3 next = prev.add(this.vx, this.vy, this.vz);
		Vec3 vel = new Vec3(this.vx, this.vy, this.vz);
		this.setDeltaMovement(vel);
		if (vel.lengthSqr() > 1.0E-4) {
			Vec3 dir = vel.normalize();
			this.entityData.set(DATA_AIM_X, (float) dir.x);
			this.entityData.set(DATA_AIM_Y, (float) dir.y);
			this.entityData.set(DATA_AIM_Z, (float) dir.z);
		}

		// Trail green toxic sparks
		sl.sendParticles(GREEN_DUST, prev.x, prev.y, prev.z, 2, 0.08, 0.08, 0.08, 0.02);

		BlockHitResult bh = sl.clip(new ClipContext(prev, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		boolean hitBlock = bh.getType() == HitResult.Type.BLOCK;
		Vec3 hitPt = hitBlock ? bh.getLocation() : next;

		LivingEntity caster = resolveCaster(sl);
		boolean hitEntity = false;
		if (age >= 2) {
			AABB box = new AABB(prev, hitPt).inflate(0.75 * getFxScale());
			for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
				if (caster != null && (le == caster || !VenomHandEntity.canGrab(caster, le, SymbiotePlayerManager.VAR_GREEN))) {
					continue;
				}
				hitEntity = true;
				break;
			}
		}

		if (hitBlock || hitEntity || age >= life) {
			explodeAcidGlob(sl, caster, hitPt);
			this.discard();
			return;
		}
		this.setPos(next.x, next.y, next.z);
	}

	private void explodeAcidGlob(ServerLevel sl, LivingEntity caster, Vec3 hitPt) {
		float scale = getFxScale();
		double blastR = 2.75 * Math.max(0.7, scale);
		DamageSource src = (caster instanceof ServerPlayer sp)
				? sl.damageSources().playerAttack(sp)
				: (caster != null ? sl.damageSources().mobAttack(caster) : sl.damageSources().magic());

		for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(hitPt, blastR * 2.0, 3.8, blastR * 2.0), LivingEntity::isAlive)) {
			if (caster != null && (hit == caster || !VenomHandEntity.canGrab(caster, hit, SymbiotePlayerManager.VAR_GREEN))) {
				continue;
			}
			hit.hurtServer(sl, src, this.impactDamage);
			hit.addEffect(new MobEffectInstance(MobEffects.POISON, 120, this.poisonAmp));
			hit.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1));
			if (!hit.isAlive()) {
				SymbioteEntity.GLOBAL_INFECTION_KILLS++;
			}
		}

		if (this.spawnsPool) {
			AreaEffectCloud acid = new AreaEffectCloud(sl, hitPt.x, hitPt.y, hitPt.z);
			acid.setRadius(3.5f * scale);
			acid.setDuration(100);
			acid.setCustomParticle(GREEN_DUST);
			acid.addEffect(new MobEffectInstance(MobEffects.POISON, 100, this.poisonAmp));
			acid.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 1));
			sl.addFreshEntity(acid);

			spawnFx(sl, KIND_GREEN_ACID_POOL, caster, hitPt, new Vec3(0.0, 1.0, 0.0), 90, scale, 0);
		}

		BlockPos soundPos = BlockPos.containing(hitPt);
		sl.playSound(null, soundPos, SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.8f, 0.62f);
		sl.playSound(null, soundPos, SoundEvents.SPLASH_POTION_THROW, SoundSource.HOSTILE, 1.4f, 0.55f);
		sl.sendParticles(GREEN_DUST, hitPt.x, hitPt.y + 0.35, hitPt.z, 24, 0.9 * scale, 0.45, 0.9 * scale, 0.16);
		sl.sendParticles(ParticleTypes.ITEM_SLIME, hitPt.x, hitPt.y + 0.35, hitPt.z, 14, 0.7 * scale, 0.4, 0.7 * scale, 0.14);
	}

	private LivingEntity resolveCaster(ServerLevel sl) {
		if (this.casterUuid != null) {
			Entity e = sl.getEntity(this.casterUuid);
			if (e instanceof LivingEntity le) return le;
		}
		int cid = getCasterId();
		if (cid >= 0) {
			Entity e = sl.getEntity(cid);
			if (e instanceof LivingEntity le) return le;
		}
		return null;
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

package com.smarthorde.entity;

import com.smarthorde.entity.boss.AncientBuilderEntity;
import com.smarthorde.entity.boss.KrakenEntity;
import com.smarthorde.entity.boss.ObsidianGolemEntity;
import com.smarthorde.entity.boss.SilverSurferEntity;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import com.smarthorde.registry.ModSounds;
import com.smarthorde.system.SymbioteHostManager;
import com.smarthorde.system.SymbiotePlayerManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Colossal 3D Symbiote Construct Entity — shared across ALL 5 Symbiote variants
 * (0=Black Venom, 1=Red Carnage, 2=White Anti-Venom, 3=Green Toxin, 4=Purple Phantom):
 *   0 = KIND_VENOM_FIST       — Giant 3D Hammer-Fist Slam (50 DMG mobs / 26 DMG players + shield break + shockwave!)
 *   1 = KIND_CARNAGE_AXES     — Twin Giant 3D Scythe-Axe Forearms sweeping 3.8 blks twice!
 *   2 = KIND_TOXIN_CANNON     — Giant 3D Acid Mortar Claw Arm firing arcing SymbioteFx acid globs!
 *   3 = KIND_ANTI_VENOM_WINGS — Giant 3D Radiant Wings & Gauntlets (heal, cleanse, purge sculk & symbiotes!)
 *   4 = KIND_PHANTOM_SCYTHES  — Twin Giant 3D Void Shadow-Scythes cross-slashing from a Rift!
 *   5 = KIND_ARMOR_COCOON     — 3D Chitin-Tendril Armor Cocoon (75% dmg reduction via isCocoonProtected, arrow deflect, fire ext.)
 *   6 = KIND_GRAPPLE_TENDRIL  — 3D Tree/Wall/Roof Grapple Whip swinging caster smoothly over targetPos!
 *   7 = KIND_DEVOUR_MAW       — Giant 3D Fanged Maw: FULL DEVOUR (100% heal) or BITE OFF LIMB (50% heal + drops MOB_LIMB)!
 */
public class SymbioteLimbEntity extends Entity {
	public static final int KIND_VENOM_FIST = 0;       // Giant 3D Hammer-Fist Slam (50 DMG mobs / 26 DMG players + shield break + ground shockwave!)
	public static final int KIND_CARNAGE_AXES = 1;     // Twin Giant 3D Scythe-Axe Forearms sweeping 3.8 blks!
	public static final int KIND_TOXIN_CANNON = 2;     // Giant 3D Acid Mortar Claw Arm shooting real acid globs!
	public static final int KIND_ANTI_VENOM_WINGS = 3; // Giant 3D Radiant Wings & Gauntlets!
	public static final int KIND_PHANTOM_SCYTHES = 4;  // Twin Giant 3D Void Shadow-Scythes from Rift!
	public static final int KIND_ARMOR_COCOON = 5;     // 3D Protective Chitin-Tendril Cocoon around caster (75% dmg reduction, deflects arrows, extinguishes fire!)
	public static final int KIND_GRAPPLE_TENDRIL = 6;  // 3D Tree/Wall/Roof Grapple Whip attaching caster -> targetPos & swinging caster smoothly!
	public static final int KIND_DEVOUR_MAW = 7;       // Giant 3D Fanged Maw lunging to DEVOUR whole (100% FULL HEAL) or BITE OFF A LIMB (50% HEAL + drops ModItems.MOB_LIMB)!
	public static final int KIND_SCORN_RAILGUN = 8;    // Colossal 3D Cyber-Railgun cannon with rotating coils, thick plasma beam & jagged chain lightning!

	private static final DustParticleOptions BLOOD_DUST = new DustParticleOptions(0xFFC81018, 1.95f);
	private static final DustParticleOptions CRIMSON_DUST = new DustParticleOptions(0xFFE01824, 1.8f);
	private static final DustParticleOptions ACID_DUST = new DustParticleOptions(0xFF3CD448, 1.85f);
	private static final DustParticleOptions GOLD_DUST = new DustParticleOptions(0xFFFFEA8A, 1.6f);
	private static final DustParticleOptions VOID_DUST = new DustParticleOptions(0xFFA842FF, 1.8f);

	private static final EntityDataAccessor<Integer> DATA_KIND =
			SynchedEntityData.defineId(SymbioteLimbEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_VARIANT =
			SynchedEntityData.defineId(SymbioteLimbEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_AGE =
			SynchedEntityData.defineId(SymbioteLimbEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_LIFE =
			SynchedEntityData.defineId(SymbioteLimbEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_SCALE =
			SynchedEntityData.defineId(SymbioteLimbEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_CASTER_ID =
			SynchedEntityData.defineId(SymbioteLimbEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_TARGET_ID =
			SynchedEntityData.defineId(SymbioteLimbEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_TARGET_X =
			SynchedEntityData.defineId(SymbioteLimbEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_TARGET_Y =
			SynchedEntityData.defineId(SymbioteLimbEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_TARGET_Z =
			SynchedEntityData.defineId(SymbioteLimbEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_AIM_X =
			SynchedEntityData.defineId(SymbioteLimbEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_AIM_Y =
			SynchedEntityData.defineId(SymbioteLimbEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_AIM_Z =
			SynchedEntityData.defineId(SymbioteLimbEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_ACTION_TICK =
			SynchedEntityData.defineId(SymbioteLimbEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_FLAG =
			SynchedEntityData.defineId(SymbioteLimbEntity.class, EntityDataSerializers.INT);

	private static final Map<UUID, Map<Integer, List<WeakReference<SymbioteLimbEntity>>>> ACTIVE_KINDS = new ConcurrentHashMap<>();
	private static final Map<UUID, WeakReference<SymbioteLimbEntity>> ACTIVE_COCOONS = new ConcurrentHashMap<>();

	private UUID casterUuid;
	private UUID targetUuid;
	private long expireGameTime = Long.MAX_VALUE;
	private boolean tracked = false;
	private boolean burstDone = false;
	private boolean actionDone = false;
	private Vec3 grappleLaunchVel = Vec3.ZERO;

	public SymbioteLimbEntity(EntityType<? extends SymbioteLimbEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_KIND, KIND_VENOM_FIST);
		builder.define(DATA_VARIANT, SymbiotePlayerManager.VAR_BLACK);
		builder.define(DATA_AGE, 0);
		builder.define(DATA_LIFE, 24);
		builder.define(DATA_SCALE, 1.0f);
		builder.define(DATA_CASTER_ID, -1);
		builder.define(DATA_TARGET_ID, -1);
		builder.define(DATA_TARGET_X, 0.0f);
		builder.define(DATA_TARGET_Y, 0.0f);
		builder.define(DATA_TARGET_Z, 0.0f);
		builder.define(DATA_AIM_X, 0.0f);
		builder.define(DATA_AIM_Y, 0.0f);
		builder.define(DATA_AIM_Z, 1.0f);
		builder.define(DATA_ACTION_TICK, -1);
		builder.define(DATA_FLAG, 0);
	}

	public int getKind() { return this.entityData.get(DATA_KIND); }
	public int getVariant() { return this.entityData.get(DATA_VARIANT); }
	public int getLimbAge() { return this.entityData.get(DATA_AGE); }
	public int getLife() { return this.entityData.get(DATA_LIFE); }
	public float getLimbScale() { return this.entityData.get(DATA_SCALE); }
	public int getCasterId() { return this.entityData.get(DATA_CASTER_ID); }
	public int getTargetId() { return this.entityData.get(DATA_TARGET_ID); }
	public Vec3 getTargetPos() { return new Vec3(this.entityData.get(DATA_TARGET_X), this.entityData.get(DATA_TARGET_Y), this.entityData.get(DATA_TARGET_Z)); }
	public Vec3 getAimDir() { return new Vec3(this.entityData.get(DATA_AIM_X), this.entityData.get(DATA_AIM_Y), this.entityData.get(DATA_AIM_Z)); }
	public int getActionTick() { return this.entityData.get(DATA_ACTION_TICK); }
	public int getFlag() { return this.entityData.get(DATA_FLAG); }

	public static boolean isBossExcluded(LivingEntity le) {
		if (le == null || !le.isAlive()) return true;
		if (le instanceof Player p && (p.isCreative() || p.isSpectator())) return true;
		return le instanceof EnderDragon
				|| le instanceof WitherBoss
				|| le instanceof Warden
				|| le instanceof ElderGuardian
				|| le instanceof KrakenEntity
				|| le instanceof AncientBuilderEntity
				|| le instanceof ObsidianGolemEntity
				|| le instanceof SilverSurferEntity
				|| le instanceof WarCommanderEntity
				|| le instanceof com.smarthorde.entity.boss.HybridBossEntity
				|| le instanceof com.smarthorde.entity.boss.MegaScornEntity
				|| le instanceof com.smarthorde.entity.boss.GrendelEntity
				|| le instanceof com.smarthorde.entity.boss.KnullEntity
				|| le instanceof ZombieScientistEntity
				|| le instanceof LimbMechEntity
				|| le instanceof CustomVehicleEntity
				|| le instanceof MobileBaseEntity
				|| le instanceof LavaCruiserEntity
				|| le instanceof AutoTurretEntity
				|| le instanceof TurretDroneEntity
				|| le instanceof CyborgWolfEntity
				|| le instanceof SilverBoardEntity;
	}

	public static boolean hasActiveKind(UUID casterId, int kind) {
		if (casterId == null) return false;
		Map<Integer, List<WeakReference<SymbioteLimbEntity>>> byKind = ACTIVE_KINDS.get(casterId);
		if (byKind == null) return false;
		List<WeakReference<SymbioteLimbEntity>> list = byKind.get(kind);
		if (list == null || list.isEmpty()) return false;
		boolean alive = false;
		synchronized (list) {
			Iterator<WeakReference<SymbioteLimbEntity>> it = list.iterator();
			while (it.hasNext()) {
				SymbioteLimbEntity e = it.next().get();
				if (isEntryValid(e)) {
					alive = true;
				} else {
					it.remove();
				}
			}
			if (list.isEmpty()) {
				byKind.remove(kind);
			}
		}
		if (byKind.isEmpty()) {
			ACTIVE_KINDS.remove(casterId, byKind);
		}
		return alive;
	}

	public static boolean isCocoonProtected(UUID casterId) {
		if (casterId == null) return false;
		WeakReference<SymbioteLimbEntity> ref = ACTIVE_COCOONS.get(casterId);
		if (ref == null) return false;
		SymbioteLimbEntity e = ref.get();
		if (isEntryValid(e) && e.getKind() == KIND_ARMOR_COCOON && e.getLimbAge() < e.getLife()) {
			return true;
		}
		ACTIVE_COCOONS.remove(casterId, ref);
		return false;
	}

	public static void clearAll() {
		ACTIVE_KINDS.clear();
		ACTIVE_COCOONS.clear();
	}

	private static boolean isEntryValid(SymbioteLimbEntity e) {
		if (e == null || e.isRemoved() || !e.isAlive()) return false;
		Level lvl = e.level();
		if (lvl == null || lvl.getGameTime() > e.expireGameTime) return false;
		if (e.getLimbAge() > e.getLife()) return false;
		if (lvl instanceof ServerLevel sl && e.casterUuid != null) {
			Entity c = sl.getEntity(e.casterUuid);
			if (c instanceof LivingEntity le && (!le.isAlive() || le.isRemoved())) return false;
		}
		return true;
	}

	private static int defaultLifeForKind(int kind) {
		return switch (kind) {
			case KIND_VENOM_FIST -> 24;
			case KIND_CARNAGE_AXES -> 26;
			case KIND_TOXIN_CANNON -> 22;
			case KIND_ANTI_VENOM_WINGS -> 40;
			case KIND_PHANTOM_SCYTHES -> 26;
			case KIND_ARMOR_COCOON -> 56;
			case KIND_GRAPPLE_TENDRIL -> 18;
			case KIND_DEVOUR_MAW -> 22;
			default -> 24;
		};
	}

	public static SymbioteLimbEntity spawn(ServerLevel sl, LivingEntity caster, int variant, int kind,
										   Vec3 targetPos, LivingEntity target, int lifeTicks, float scale) {
		if (sl == null || caster == null || !caster.isAlive()) return null;
		SymbioteLimbEntity limb = ModEntities.SYMBIOTE_LIMB.create(sl, EntitySpawnReason.EVENT);
		if (limb == null) return null;

		int clampedVariant = com.smarthorde.system.SymbioteSpecies.clamp(variant);
		int life = lifeTicks > 0 ? lifeTicks : defaultLifeForKind(kind);
		float s = Mth.clamp(scale <= 0.0f ? 1.0f : scale, 0.55f, 1.85f);

		Vec3 look = safeNorm(caster.getLookAngle(), new Vec3(0.0, 0.0, 1.0));
		Vec3 flatFwd = safeNorm(new Vec3(look.x, 0.0, look.z), new Vec3(0.0, 0.0, 1.0));

		Vec3 resolvedTarget = targetPos;
		if (resolvedTarget == null) {
			if (target != null && target.isAlive()) {
				resolvedTarget = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
			} else if (kind == KIND_VENOM_FIST) {
				resolvedTarget = caster.position().add(flatFwd.scale(3.2 * s)).add(0.0, 0.15, 0.0);
			} else if (kind == KIND_PHANTOM_SCYTHES) {
				resolvedTarget = caster.position().add(flatFwd.scale(5.5 * s)).add(0.0, 1.15, 0.0);
			} else {
				resolvedTarget = caster.getEyePosition().add(look.scale(kind == KIND_GRAPPLE_TENDRIL ? 10.0 : 6.0));
			}
		}

		Vec3 aim = look;
		if (kind == KIND_PHANTOM_SCYTHES || kind == KIND_TOXIN_CANNON || kind == KIND_GRAPPLE_TENDRIL || kind == KIND_DEVOUR_MAW) {
			Vec3 toT = resolvedTarget.subtract(caster.getEyePosition());
			if (toT.lengthSqr() > 1.0E-4) {
				aim = toT.normalize();
			}
		}

		limb.casterUuid = caster.getUUID();
		limb.targetUuid = target != null ? target.getUUID() : null;
		limb.expireGameTime = sl.getGameTime() + life + 8L;

		limb.entityData.set(DATA_KIND, kind);
		limb.entityData.set(DATA_VARIANT, clampedVariant);
		limb.entityData.set(DATA_LIFE, life);
		limb.entityData.set(DATA_SCALE, s);
		limb.entityData.set(DATA_CASTER_ID, caster.getId());
		limb.entityData.set(DATA_TARGET_ID, target != null ? target.getId() : -1);
		limb.entityData.set(DATA_TARGET_X, (float) resolvedTarget.x);
		limb.entityData.set(DATA_TARGET_Y, (float) resolvedTarget.y);
		limb.entityData.set(DATA_TARGET_Z, (float) resolvedTarget.z);
		limb.entityData.set(DATA_AIM_X, (float) aim.x);
		limb.entityData.set(DATA_AIM_Y, (float) aim.y);
		limb.entityData.set(DATA_AIM_Z, (float) aim.z);

		if (kind == KIND_PHANTOM_SCYTHES) {
			limb.setPos(resolvedTarget.x, resolvedTarget.y, resolvedTarget.z);
		} else if (kind == KIND_ARMOR_COCOON) {
			limb.setPos(caster.getX(), caster.getY(), caster.getZ());
		} else {
			limb.setPos(caster.getX(), caster.getY() + caster.getBbHeight() * 0.65, caster.getZ());
		}

		if (!sl.addFreshEntity(limb)) {
			return null;
		}
		limb.registerActive();

		if (kind == KIND_ARMOR_COCOON) {
			caster.clearFire();
			caster.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, life, 1, false, true, true));
			limb.deflectProjectilesAndPushBack(sl, caster, clampedVariant, true);
			sl.playSound(null, caster.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.5f, 0.45f);
			sl.sendParticles(variantDust(clampedVariant, 1.65f), caster.getX(), caster.getY() + 1.0, caster.getZ(), 24, 0.9, 0.9, 0.9, 0.12);
		} else if (kind == KIND_VENOM_FIST) {
			sl.playSound(null, caster.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 0.55f, 1.35f);
		} else if (kind == KIND_TOXIN_CANNON) {
			sl.playSound(null, caster.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.4f, 0.52f);
		} else if (kind == KIND_PHANTOM_SCYTHES) {
			sl.playSound(null, BlockPos.containing(resolvedTarget), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.6f, 0.78f);
			sl.sendParticles(ParticleTypes.REVERSE_PORTAL, resolvedTarget.x, resolvedTarget.y, resolvedTarget.z, 22, 0.8 * s, 0.9 * s, 0.8 * s, 0.18);
		} else if (kind == KIND_GRAPPLE_TENDRIL) {
			sl.playSound(null, caster.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1.4f, 0.75f);
			sl.playSound(null, caster.blockPosition(), SoundEvents.SLIME_JUMP, SoundSource.PLAYERS, 1.4f, 0.62f);
		} else if (kind == KIND_DEVOUR_MAW) {
			sl.playSound(null, caster.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.6f, 0.42f);
		} else if (kind == KIND_ANTI_VENOM_WINGS) {
			sl.sendParticles(GOLD_DUST, caster.getX(), caster.getY() + 1.4, caster.getZ(), 18, 0.8, 0.7, 0.8, 0.12);
		} else if (kind == KIND_CARNAGE_AXES) {
			sl.playSound(null, caster.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.3f, 0.62f);
		} else if (kind == KIND_SCORN_RAILGUN) {
			sl.playSound(null, caster.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 1.25f, 1.55f);
			sl.playSound(null, caster.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0f, 1.65f);
		}

		return limb;
	}

	private void registerActive() {
		if (this.casterUuid == null || this.tracked) return;
		this.tracked = true;
		int kind = getKind();
		Map<Integer, List<WeakReference<SymbioteLimbEntity>>> byKind =
				ACTIVE_KINDS.computeIfAbsent(this.casterUuid, k -> new ConcurrentHashMap<>());
		List<WeakReference<SymbioteLimbEntity>> list =
				byKind.computeIfAbsent(kind, k -> new ArrayList<>());
		synchronized (list) {
			list.removeIf(ref -> !isEntryValid(ref.get()));
			list.add(new WeakReference<>(this));
		}
		if (kind == KIND_ARMOR_COCOON) {
			ACTIVE_COCOONS.put(this.casterUuid, new WeakReference<>(this));
		}
	}

	private void unregisterActive() {
		if (this.casterUuid == null) return;
		this.tracked = false;
		int kind = getKind();
		Map<Integer, List<WeakReference<SymbioteLimbEntity>>> byKind = ACTIVE_KINDS.get(this.casterUuid);
		if (byKind != null) {
			List<WeakReference<SymbioteLimbEntity>> list = byKind.get(kind);
			if (list != null) {
				synchronized (list) {
					list.removeIf(ref -> {
						SymbioteLimbEntity e = ref.get();
						return e == null || e == this || !isEntryValid(e);
					});
					if (list.isEmpty()) {
						byKind.remove(kind);
					}
				}
			}
			if (byKind.isEmpty()) {
				ACTIVE_KINDS.remove(this.casterUuid, byKind);
			}
		}
		if (kind == KIND_ARMOR_COCOON) {
			WeakReference<SymbioteLimbEntity> cur = ACTIVE_COCOONS.get(this.casterUuid);
			if (cur != null && (cur.get() == this || cur.get() == null)) {
				ACTIVE_COCOONS.remove(this.casterUuid, cur);
			}
		}
	}

	@Override
	public void onRemoval(RemovalReason reason) {
		if (!this.level().isClientSide()) {
			unregisterActive();
		}
		super.onRemoval(reason);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel sl)) return;

		int age = getLimbAge() + 1;
		this.entityData.set(DATA_AGE, age);
		int life = getLife();
		int kind = getKind();
		int variant = getVariant();
		float scale = getLimbScale();

		LivingEntity caster = resolveCaster(sl);
		if (caster == null || !caster.isAlive() || caster.isRemoved() || caster.level() != sl) {
			unregisterActive();
			this.discard();
			return;
		}

		// Anchor positioning
		if (kind == KIND_ARMOR_COCOON) {
			this.setPos(caster.getX(), caster.getY(), caster.getZ());
		} else if (kind != KIND_PHANTOM_SCYTHES) {
			this.setPos(caster.getX(), caster.getY() + caster.getBbHeight() * 0.65, caster.getZ());
		}

		switch (kind) {
			case KIND_VENOM_FIST -> tickVenomFist(sl, caster, variant, age, scale);
			case KIND_CARNAGE_AXES -> tickCarnageAxes(sl, caster, variant, age, scale);
			case KIND_TOXIN_CANNON -> tickToxinCannon(sl, caster, variant, age, scale);
			case KIND_ANTI_VENOM_WINGS -> tickAntiVenomWings(sl, caster, age, scale);
			case KIND_PHANTOM_SCYTHES -> tickPhantomScythes(sl, caster, variant, age, scale);
			case KIND_ARMOR_COCOON -> tickArmorCocoon(sl, caster, variant, age, life);
			case KIND_GRAPPLE_TENDRIL -> tickGrappleTendril(sl, caster, variant, age, life);
			case KIND_DEVOUR_MAW -> tickDevourMaw(sl, caster, variant, age, scale);
			case KIND_SCORN_RAILGUN -> tickScornRailgun(sl, caster, variant, age, scale);
		}

		if (age >= life) {
			if (kind == KIND_ARMOR_COCOON && !this.burstDone) {
				this.burstDone = true;
				burstArmorCocoon(sl, caster, variant);
			}
			unregisterActive();
			this.discard();
		}
	}

	private void tickScornRailgun(ServerLevel sl, LivingEntity caster, int variant, int age, float scale) {
		Vec3 eye = caster.getEyePosition();
		double range = 44.0 * Math.max(1.0, scale * 0.92);
		int beamEndAge = Math.max(18, getLife() - 8);

		// Track live aim continuously while charging AND while firing the sustained beam!
		if (age <= beamEndAge) {
			Vec3 look = safeNorm(caster.getLookAngle(), getAimDir());
			setAimDir(look);
			var hit = sl.clip(new net.minecraft.world.level.ClipContext(
					eye, eye.add(look.scale(range)),
					net.minecraft.world.level.ClipContext.Block.COLLIDER,
					net.minecraft.world.level.ClipContext.Fluid.NONE, caster));
			Vec3 endPt = hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
					? hit.getLocation()
					: eye.add(look.scale(range));
			setTargetPos(endPt);

			if (age < 10 && age % 2 == 0) {
				Vec3 right = safeNorm(look.cross(new Vec3(0.0, 1.0, 0.0)), new Vec3(1.0, 0.0, 0.0));
				Vec3 muzzle = eye.add(right.scale(0.65)).add(look.scale(1.65)).add(0.0, -0.15, 0.0);
				sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, muzzle.x, muzzle.y, muzzle.z, 6, 0.28, 0.28, 0.28, 0.16);
				sl.sendParticles(new DustParticleOptions(0xFF00E5FF, 1.5f), muzzle.x, muzzle.y, muzzle.z, 4, 0.22, 0.22, 0.22, 0.04);
			}
		}

		// Opening Heavy Blast at age == 10
		if (age == 10 && !this.actionDone) {
			this.actionDone = true;
			this.entityData.set(DATA_ACTION_TICK, age);
			Vec3 endPt = getTargetPos();
			sl.playSound(null, caster.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.45f, 1.25f);
			sl.playSound(null, caster.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 1.5f, 1.2f);
			sl.playSound(null, caster.blockPosition(), SoundEvents.CONDUIT_ACTIVATE, SoundSource.PLAYERS, 1.4f, 1.6f);
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, endPt.x, endPt.y, endPt.z, 40, 1.3, 1.3, 1.3, 0.38);
			sl.sendParticles(new DustParticleOptions(0xFFB832FF, 2.2f), endPt.x, endPt.y, endPt.z, 26, 1.0, 1.0, 1.0, 0.16);
			sl.sendParticles(ParticleTypes.SONIC_BOOM, endPt.x, endPt.y, endPt.z, 1, 0.0, 0.0, 0.0, 0.0);

			Vec3 recoil = getAimDir().scale(-0.32).add(0.0, 0.07, 0.0);
			caster.push(recoil.x, recoil.y, recoil.z);
			if (caster instanceof ServerPlayer sp) {
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), sp.getDeltaMovement()));
				int hijacked = com.smarthorde.system.SymbioteHiveManager.hijackNearbyTech(sl, sp, 28.0);
				if (hijacked > 0) {
					sp.sendOverlayMessage(Component.literal("§b[СКОРН] §dВзломано тех. единиц: §f" + hijacked));
				}
			}

			damageRailgunCorridor(sl, caster, variant, eye.add(getAimDir().scale(1.1)), endPt, 45.0f, 70.0f);

			// Chain lightning explosion around opening impact point (up to 6 enemies, 28 dmg)
			int chained = 0;
			DamageSource dmgSrc = sl.damageSources().lightningBolt();
			for (LivingEntity near : sl.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(endPt, 16.0, 12.0, 16.0), LivingEntity::isAlive)) {
				if (near == caster || chained >= 6) continue;
				if (near instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
				if (near instanceof SymbioteEntity sym && sym.getVariant() == variant) continue;
				if (near.position().distanceToSqr(endPt) > 64.0) continue;
				near.setInvulnerableTime(0);
				near.hurtServer(sl, dmgSrc, 28.0f);
				sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, near.getX(), near.getY() + near.getBbHeight() * 0.5, near.getZ(), 12, 0.35, 0.35, 0.35, 0.2);
				if (!near.isAlive()) SymbioteEntity.GLOBAL_INFECTION_KILLS++;
				chained++;
			}
		}

		// Continuous Melting Plasma Pulses (every 6 ticks while beam is live!)
		if (age > 10 && age <= beamEndAge && (age - 10) % 6 == 0) {
			Vec3 endPt = getTargetPos();
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, endPt.x, endPt.y, endPt.z, 18, 0.75, 0.75, 0.75, 0.24);
			sl.sendParticles(new DustParticleOptions(0xFF00E5FF, 1.8f), endPt.x, endPt.y, endPt.z, 10, 0.6, 0.6, 0.6, 0.08);
			sl.playSound(null, caster.blockPosition(), SoundEvents.CONDUIT_AMBIENT_SHORT, SoundSource.PLAYERS, 1.0f, 1.75f);
			damageRailgunCorridor(sl, caster, variant, eye.add(getAimDir().scale(1.1)), endPt, 18.0f, 28.0f);
		}
	}

	private static void damageRailgunCorridor(ServerLevel sl, LivingEntity caster, int variant, Vec3 startPt, Vec3 endPt,
											  float normalDmg, float metalDmg) {
		AABB box = new AABB(startPt, endPt).inflate(2.8);
		Vec3 dir = endPt.subtract(startPt);
		double len = Math.max(0.1, dir.length());
		Vec3 dirN = dir.scale(1.0 / len);
		DamageSource dmgSrc = sl.damageSources().lightningBolt();
		for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
			if (hit == caster) continue;
			if (hit instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
			if (hit instanceof SymbioteEntity sym && sym.getVariant() == variant) continue;
			if (SymbioteHostManager.getHostVariant(hit) == variant) continue;
			Vec3 rel = hit.getBoundingBox().getCenter().subtract(startPt);
			double proj = rel.dot(dirN);
			if (proj < -0.5 || proj > len + 1.8) continue;
			double perpDist = rel.subtract(dirN.scale(proj)).length();
			if (perpDist > 2.8 + hit.getBbWidth() * 0.5) continue;
			boolean metal = hit instanceof net.minecraft.world.entity.animal.golem.IronGolem
					|| hit instanceof AutoTurretEntity
					|| hit instanceof TurretDroneEntity
					|| hit instanceof CyborgWolfEntity
					|| hit instanceof LimbMechEntity;
			hit.setInvulnerableTime(0);
			hit.hurtServer(sl, dmgSrc, metal ? metalDmg : normalDmg);
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, hit.getX(), hit.getY() + hit.getBbHeight() * 0.5, hit.getZ(), 10, 0.35, 0.4, 0.35, 0.2);
			if (!hit.isAlive()) SymbioteEntity.GLOBAL_INFECTION_KILLS++;
		}
	}

	private void tickVenomFist(ServerLevel sl, LivingEntity caster, int variant, int age, float scale) {
		if (age <= 8) {
			Vec3 look = safeNorm(caster.getLookAngle(), getAimDir());
			setAimDir(look);
			Vec3 flat = flatFwd(look);
			Vec3 slamPos = caster.position().add(flat.scale(3.2 * scale)).add(0.0, 0.15, 0.0);
			setTargetPos(slamPos);
		}

		if (age < 8 && age % 2 == 0) {
			Vec3 look = getAimDir();
			Vec3 right = safeNorm(look.cross(new Vec3(0.0, 1.0, 0.0)), new Vec3(1.0, 0.0, 0.0));
			Vec3 back = caster.getEyePosition().add(right.scale(0.85 * scale)).add(0.0, 1.3 * scale, 0.0).subtract(flatFwd(look).scale(0.9 * scale));
			sl.sendParticles(variantDust(variant, 1.45f), back.x, back.y, back.z, 4, 0.35, 0.35, 0.35, 0.06);
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, back.x, back.y, back.z, 2, 0.25, 0.25, 0.25, 0.08);
		}

		if (age == 8 && !this.actionDone) {
			this.actionDone = true;
			this.entityData.set(DATA_ACTION_TICK, age);
			Vec3 slamPos = getTargetPos();
			double r = 4.2 * scale;
			DamageSource src = sl.damageSources().sonicBoom(caster);

			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(slamPos, r * 2.1, 4.6, r * 2.1), LivingEntity::isAlive)) {
				if (isAllyOrInvalid(caster, hit, variant)) continue;
				double dx = hit.getX() - slamPos.x;
				double dz = hit.getZ() - slamPos.z;
				if (dx * dx + dz * dz > (r + hit.getBbWidth() * 0.5) * (r + hit.getBbWidth() * 0.5)) continue;

				boolean brokeShield = false;
				if (hit.isBlocking()) {
					brokeShield = true;
					ItemStack held = hit.getUseItem();
					hit.stopUsingItem();
					if (hit instanceof Player ph) {
						ph.getCooldowns().addCooldown(held.is(Items.SHIELD) ? held : new ItemStack(Items.SHIELD), 100);
					}
				} else if (hit instanceof Player ph && ph.isUsingItem() && ph.getUseItem().is(Items.SHIELD)) {
					brokeShield = true;
					ItemStack held = ph.getUseItem();
					ph.stopUsingItem();
					ph.getCooldowns().addCooldown(held, 100);
				}
				if (brokeShield) {
					sl.playSound(null, hit.blockPosition(), SoundEvents.SHIELD_BREAK.value(), SoundSource.PLAYERS, 1.5f, 0.9f);
				}

				float dmg = (hit instanceof Player) ? 26.0f : 50.0f;
				hit.hurtServer(sl, src, dmg);
				if (!hit.isAlive() && variant != SymbiotePlayerManager.VAR_WHITE) {
					SymbioteEntity.GLOBAL_INFECTION_KILLS++;
				}

				Vec3 out = hit.position().subtract(caster.position());
				Vec3 dirH = flatFwd(out.lengthSqr() > 1.0E-4 ? out : getAimDir());
				Vec3 cur = hit.getDeltaMovement();
				Vec3 kb = new Vec3(cur.x * 0.35 + dirH.x * 1.4, Math.max(0.0, cur.y * 0.25) + 0.72, cur.z * 0.35 + dirH.z * 1.4);
				hit.setDeltaMovement(kb);
				hit.fallDistance = 0.0f;
				if (hit instanceof ServerPlayer sp) {
					sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), kb));
				}
			}

			BlockPos bp = BlockPos.containing(slamPos);
			sl.playSound(null, bp, SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 2.2f, 0.78f);
			sl.playSound(null, bp, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.4f, 0.68f);
			sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, slamPos.x, slamPos.y + 0.4, slamPos.z, 1, 0.0, 0.0, 0.0, 0.0);
			sl.sendParticles(ParticleTypes.EXPLOSION, slamPos.x, slamPos.y + 0.3, slamPos.z, 8, 1.4 * scale, 0.3, 1.4 * scale, 0.08);
			sl.sendParticles(variantDust(variant, 2.0f), slamPos.x, slamPos.y + 0.25, slamPos.z, 32, 2.0 * scale, 0.4, 2.0 * scale, 0.22);
			for (int i = 0; i < 16; i++) {
				double a = Math.PI * 2.0 * i / 16.0;
				double px = slamPos.x + Math.cos(a) * r * 0.75;
				double pz = slamPos.z + Math.sin(a) * r * 0.75;
				sl.sendParticles(ParticleTypes.CLOUD, px, slamPos.y + 0.2, pz, 2, 0.15, 0.1, 0.15, 0.08);
			}
		}
	}

	private void tickCarnageAxes(ServerLevel sl, LivingEntity caster, int variant, int age, float scale) {
		Vec3 look = safeNorm(caster.getLookAngle(), getAimDir());
		Vec3 flat = flatFwd(look);
		setAimDir(flat);

		if (age == 7 || age == 17) {
			this.entityData.set(DATA_ACTION_TICK, age);
			double reach = 3.8 * scale;
			DamageSource src = attackSource(sl, caster);
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(reach + 0.8, 2.0, reach + 0.8), LivingEntity::isAlive)) {
				if (isAllyOrInvalid(caster, hit, variant)) continue;
				Vec3 to = hit.position().subtract(caster.position());
				double distSq = to.x * to.x + to.z * to.z;
				double maxR = reach + hit.getBbWidth() * 0.5;
				if (distSq > maxR * maxR) continue;
				if (distSq > 1.2 * 1.2) {
					Vec3 toFlat = flatFwd(to);
					if (toFlat.dot(flat) < 0.0) continue; // strict 180-degree front arc
				}

				float dmg = (hit instanceof Player) ? 10.0f : 16.0f;
				hit.hurtServer(sl, src, dmg);
				hit.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1));
				if (!hit.isAlive() && variant != SymbiotePlayerManager.VAR_WHITE) {
					SymbioteEntity.GLOBAL_INFECTION_KILLS++;
				}
				Vec3 out = distSq > 1.0E-4 ? flatFwd(to) : flat;
				Vec3 kb = hit.getDeltaMovement().add(out.x * 0.45, 0.22, out.z * 0.45);
				hit.setDeltaMovement(kb);
				if (hit instanceof ServerPlayer sp) {
					sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), kb));
				}
			}

			sl.playSound(null, caster.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.9f, age == 17 ? 0.72f : 0.56f);
			Vec3 right = new Vec3(-flat.z, 0.0, flat.x);
			for (int i = -4; i <= 4; i++) {
				double ang = i * 0.24;
				Vec3 pt = caster.position().add(0.0, 1.2, 0.0)
						.add(flat.scale(Math.cos(ang) * reach * 0.72))
						.add(right.scale(Math.sin(ang) * reach * 0.72));
				sl.sendParticles(variant == SymbiotePlayerManager.VAR_RED ? CRIMSON_DUST : variantDust(variant, 1.8f),
						pt.x, pt.y, pt.z, 2, 0.18, 0.22, 0.18, 0.05);
				if (i % 2 == 0) {
					sl.sendParticles(ParticleTypes.SWEEP_ATTACK, pt.x, pt.y, pt.z, 1, 0.0, 0.0, 0.0, 0.0);
				}
			}
		}
	}

	private void tickToxinCannon(ServerLevel sl, LivingEntity caster, int variant, int age, float scale) {
		if (age <= 8) {
			LivingEntity tgt = resolveTarget(sl);
			if (tgt != null && tgt.isAlive()) {
				Vec3 tp = tgt.position().add(0.0, tgt.getBbHeight() * 0.5, 0.0);
				setTargetPos(tp);
				Vec3 to = tp.subtract(caster.getEyePosition());
				if (to.lengthSqr() > 1.0E-4) setAimDir(to.normalize());
			} else if (caster instanceof ServerPlayer) {
				Vec3 look = safeNorm(caster.getLookAngle(), getAimDir());
				setAimDir(look);
			}
		}

		if (age == 8 && !this.actionDone) {
			this.actionDone = true;
			this.entityData.set(DATA_ACTION_TICK, age);
			Vec3 dir = safeNorm(getAimDir(), safeNorm(caster.getLookAngle(), new Vec3(0.0, 0.0, 1.0)));
			Vec3 right = safeNorm(dir.cross(new Vec3(0.0, 1.0, 0.0)), new Vec3(1.0, 0.0, 0.0));
			Vec3 origin = caster.getEyePosition().add(right.scale(0.55 * scale)).add(dir.scale(1.15 * scale)).subtract(0.0, 0.25, 0.0);

			Vec3 targetPos = getTargetPos();
			Vec3 toTgt = targetPos.subtract(origin);
			double hDist = Math.hypot(toTgt.x, toTgt.z);
			Vec3 mainVel;
			if (hDist > 1.8 && hDist < 34.0) {
				double flightT = Mth.clamp(hDist / 1.18, 6.0, 30.0);
				double vx = toTgt.x / flightT;
				double vz = toTgt.z / flightT;
				double vy = (toTgt.y + 0.5 * 0.055 * flightT * flightT) / flightT;
				mainVel = new Vec3(vx, Mth.clamp(vy, -0.35, 1.15), vz);
			} else {
				mainVel = dir.scale(1.16).add(0.0, 0.22, 0.0);
			}

			SymbioteFxEntity.spawnAcidGlob(sl, caster, origin, mainVel, scale, true, 12.0f, 2);
			if (scale >= 0.95f) {
				double spd = Math.max(0.75, mainVel.length());
				Vec3 baseDir = safeNorm(mainVel, dir);
				Vec3 sideL = safeNorm(baseDir.add(right.scale(-0.15)), baseDir).scale(spd * 0.96);
				Vec3 sideR = safeNorm(baseDir.add(right.scale(0.15)), baseDir).scale(spd * 0.96);
				SymbioteFxEntity.spawnAcidGlob(sl, caster, origin, sideL, scale * 0.85f, false, 8.0f, 1);
				SymbioteFxEntity.spawnAcidGlob(sl, caster, origin, sideR, scale * 0.85f, false, 8.0f, 1);
			}

			sl.playSound(null, caster.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.7f, 0.65f);
			sl.playSound(null, caster.blockPosition(), SoundEvents.SPLASH_POTION_THROW, SoundSource.PLAYERS, 1.6f, 0.62f);
			sl.sendParticles(variant == SymbiotePlayerManager.VAR_GREEN ? ACID_DUST : variantDust(variant, 1.85f),
					origin.x, origin.y, origin.z, 18, 0.35, 0.35, 0.35, 0.16);
			sl.sendParticles(ParticleTypes.ITEM_SLIME, origin.x, origin.y, origin.z, 10, 0.28, 0.28, 0.28, 0.14);
		}
	}

	private void tickAntiVenomWings(ServerLevel sl, LivingEntity caster, int age, float scale) {
		Vec3 flat = flatFwd(caster.getLookAngle());
		setAimDir(flat);

		if (age == 4 && !this.actionDone) {
			this.actionDone = true;
			this.entityData.set(DATA_ACTION_TICK, age);
			caster.heal(16.0f);
			cleanseEntity(caster);

			double radius = 7.5 * scale;
			BlockPos base = caster.blockPosition();
			for (int dx = -4; dx <= 4; dx++) {
				for (int dy = -2; dy <= 2; dy++) {
					for (int dz = -4; dz <= 4; dz++) {
						if (dx * dx + dz * dz > 16) continue;
						BlockPos p = base.offset(dx, dy, dz);
						if (sl.isLoaded(p) && sl.getBlockState(p).is(Blocks.SCULK)) {
							sl.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
						}
					}
				}
			}

			DamageSource magic = sl.damageSources().magic();
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(radius, 5.0, radius), LivingEntity::isAlive)) {
				if (hit == caster) continue;
				if (hit.distanceToSqr(caster) > radius * radius) continue;

				if (hit instanceof Player p) {
					if (!p.isCreative() && !p.isSpectator()) {
						p.heal(8.0f);
						cleanseEntity(p);
					}
					continue;
				}
				boolean enemySymbiote = (hit instanceof SymbioteEntity s && s.getVariant() != SymbiotePlayerManager.VAR_WHITE)
						|| (SymbioteHostManager.getHostVariant(hit) >= 0 && SymbioteHostManager.getHostVariant(hit) != SymbiotePlayerManager.VAR_WHITE);
				if (enemySymbiote) {
					hit.hurtServer(sl, magic, 42.0f);
				} else if (hit instanceof Monster && !(hit instanceof SymbioteEntity) && SymbioteHostManager.getHostVariant(hit) != SymbiotePlayerManager.VAR_WHITE) {
					hit.hurtServer(sl, magic, 16.0f);
				}
			}

			sl.playSound(null, caster.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.8f, 1.28f);
			sl.sendParticles(ParticleTypes.END_ROD, caster.getX(), caster.getY() + 1.3, caster.getZ(), 32, 2.2 * scale, 1.5, 2.2 * scale, 0.14);
			sl.sendParticles(GOLD_DUST, caster.getX(), caster.getY() + 1.2, caster.getZ(), 28, 2.6 * scale, 1.2, 2.6 * scale, 0.1);
		} else if (age > 4 && age % 4 == 0) {
			sl.sendParticles(ParticleTypes.END_ROD, caster.getX(), caster.getY() + 1.4, caster.getZ(), 5, 1.8 * scale, 0.9, 1.8 * scale, 0.04);
		}
	}

	private static void cleanseEntity(LivingEntity le) {
		le.removeEffect(MobEffects.POISON);
		le.removeEffect(MobEffects.WITHER);
		le.removeEffect(MobEffects.BLINDNESS);
		le.clearFire();
	}

	private void tickPhantomScythes(ServerLevel sl, LivingEntity caster, int variant, int age, float scale) {
		if (age == 7 && !this.actionDone) {
			this.actionDone = true;
			this.entityData.set(DATA_ACTION_TICK, age);
			Vec3 flat = flatFwd(getAimDir());
			Vec3 slashCenter = this.position().add(flat.scale(1.6 * scale));
			double radius = 3.8 * scale;
			DamageSource src = attackSource(sl, caster);

			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(slashCenter, radius * 2.1, 4.2, radius * 2.1), LivingEntity::isAlive)) {
				if (isAllyOrInvalid(caster, hit, variant)) continue;
				if (hit.position().distanceToSqr(slashCenter) > (radius + hit.getBbWidth() * 0.5) * (radius + hit.getBbWidth() * 0.5)) continue;
				float dmg = (hit instanceof Player) ? 14.0f : 24.0f;
				hit.hurtServer(sl, src, dmg);
				hit.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 70, 1));
				if (!hit.isAlive() && variant != SymbiotePlayerManager.VAR_WHITE) {
					SymbioteEntity.GLOBAL_INFECTION_KILLS++;
				}
			}

			BlockPos bp = BlockPos.containing(slashCenter);
			sl.playSound(null, bp, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.5f, 1.25f);
			sl.playSound(null, bp, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.85f, 0.52f);
			sl.sendParticles(variant == SymbiotePlayerManager.VAR_PURPLE ? VOID_DUST : variantDust(variant, 1.85f),
					slashCenter.x, slashCenter.y + 0.2, slashCenter.z, 26, 1.6 * scale, 0.9 * scale, 1.6 * scale, 0.14);
			sl.sendParticles(ParticleTypes.PORTAL, slashCenter.x, slashCenter.y + 0.2, slashCenter.z, 24, 1.2 * scale, 1.0 * scale, 1.2 * scale, 0.22);
		} else if (age < 18 && age % 3 == 0) {
			sl.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY(), this.getZ(), 4, 0.8 * scale, 0.8 * scale, 0.8 * scale, 0.12);
		}
	}

	private void tickArmorCocoon(ServerLevel sl, LivingEntity caster, int variant, int age, int life) {
		caster.clearFire();
		deflectProjectilesAndPushBack(sl, caster, variant, false);
		if (age % 6 == 0 && age < life - 4) {
			sl.sendParticles(variantDust(variant, 1.3f), caster.getX(), caster.getY() + 1.1, caster.getZ(), 5, 0.75, 0.75, 0.75, 0.04);
		}
	}

	private void deflectProjectilesAndPushBack(ServerLevel sl, LivingEntity caster, int variant, boolean initialPush) {
		AABB box = caster.getBoundingBox().inflate(initialPush ? 3.8 : 1.75);
		for (Projectile proj : sl.getEntitiesOfClass(Projectile.class, box, Entity::isAlive)) {
			if (proj.getOwner() == caster) continue;
			Vec3 out = proj.position().subtract(caster.position().add(0.0, caster.getBbHeight() * 0.5, 0.0));
			Vec3 dir = safeNorm(out, new Vec3(0.0, 1.0, 0.0));
			double speed = Math.max(0.65, proj.getDeltaMovement().length() * 0.9);
			proj.setDeltaMovement(dir.scale(speed).add(0.0, 0.18, 0.0));
			sl.sendParticles(variantDust(variant, 1.2f), proj.getX(), proj.getY(), proj.getZ(), 4, 0.15, 0.15, 0.15, 0.06);
		}
		if (initialPush) {
			for (LivingEntity near : sl.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(caster.position(), 7.6, 4.0, 7.6), LivingEntity::isAlive)) {
				if (isAllyOrInvalid(caster, near, variant)) continue;
				Vec3 dir = flatFwd(near.position().subtract(caster.position()));
				Vec3 kb = new Vec3(dir.x * 0.75, 0.28, dir.z * 0.75);
				near.setDeltaMovement(kb);
				if (near instanceof ServerPlayer sp) {
					sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), kb));
				}
			}
		}
	}

	private void burstArmorCocoon(ServerLevel sl, LivingEntity caster, int variant) {
		Vec3 c = caster.position();
		DamageSource src = attackSource(sl, caster);
		for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(c, 8.0, 4.5, 8.0), LivingEntity::isAlive)) {
			if (isAllyOrInvalid(caster, hit, variant)) continue;
			if (hit.position().distanceToSqr(c) > 4.0 * 4.0) continue;
			hit.hurtServer(sl, src, 6.0f);
			Vec3 dir = flatFwd(hit.position().subtract(c));
			Vec3 kb = new Vec3(dir.x * 1.05, 0.45, dir.z * 1.05);
			hit.setDeltaMovement(kb);
			if (hit instanceof ServerPlayer sp) {
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), kb));
			}
		}
		sl.playSound(null, caster.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.9f, 0.52f);
		sl.playSound(null, caster.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.9f, 1.25f);
		sl.sendParticles(variantDust(variant, 2.0f), c.x, c.y + 1.0, c.z, 36, 1.6, 1.0, 1.6, 0.24);
		sl.sendParticles(ParticleTypes.ITEM_SLIME, c.x, c.y + 1.0, c.z, 18, 1.2, 0.8, 1.2, 0.18);
	}

	private void tickGrappleTendril(ServerLevel sl, LivingEntity caster, int variant, int age, int life) {
		Vec3 anchor = getTargetPos();
		if (age == 1) {
			Vec3 delta = anchor.subtract(caster.position());
			double horizDist = Math.hypot(delta.x, delta.z);
			Vec3 dirH = horizDist > 0.15 ? new Vec3(delta.x / horizDist, 0.0, delta.z / horizDist) : flatFwd(getAimDir());
			double hSpeed = Mth.clamp(horizDist * 0.19, 0.55, 1.85);
			double targetDy = (anchor.y + 1.8) - caster.getY();
			double vy = Mth.clamp(0.48 + targetDy * 0.14, 0.45, 1.35);
			this.grappleLaunchVel = new Vec3(dirH.x * hSpeed, vy, dirH.z * hSpeed);
			setAimDir(safeNorm(delta, getAimDir()));
		}

		if (age <= 3) {
			double t = age == 1 ? 0.65 : 0.45;
			Vec3 cur = caster.getDeltaMovement();
			Vec3 vel = new Vec3(
					Mth.lerp(t, cur.x, this.grappleLaunchVel.x),
					Math.max(cur.y, Mth.lerp(t, cur.y, this.grappleLaunchVel.y)),
					Mth.lerp(t, cur.z, this.grappleLaunchVel.z)
			);
			caster.setDeltaMovement(vel);
			caster.fallDistance = 0.0f;
			if (caster instanceof ServerPlayer sp) {
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), vel));
			}
		} else if (age <= Math.min(life, 12)) {
			caster.fallDistance = 0.0f;
		}

		if (age % 2 == 0) {
			Vec3 start = caster.getEyePosition().subtract(0.0, 0.25, 0.0);
			Vec3 mid = start.add(anchor).scale(0.5);
			sl.sendParticles(variantDust(variant, 1.35f), mid.x, mid.y, mid.z, 3, 0.18, 0.18, 0.18, 0.04);
		}
	}

	private void tickDevourMaw(ServerLevel sl, LivingEntity caster, int variant, int age, float scale) {
		LivingEntity target = resolveTarget(sl);
		if (age <= 8) {
			if (target != null && target.isAlive()) {
				Vec3 tp = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
				setTargetPos(tp);
				Vec3 to = tp.subtract(caster.getEyePosition());
				if (to.lengthSqr() > 1.0E-4) setAimDir(to.normalize());
			} else {
				Vec3 look = safeNorm(caster.getLookAngle(), getAimDir());
				setAimDir(look);
				setTargetPos(caster.getEyePosition().add(look.scale(3.6 * scale)));
			}
		}

		if (age == 8 && !this.actionDone) {
			this.actionDone = true;
			this.entityData.set(DATA_ACTION_TICK, age);

			// Allow grabbing closest valid enemy right in front if target was null or died en route
			if (target == null || !target.isAlive() || isBossExcluded(target) || isAllyOrInvalid(caster, target, variant)) {
				target = findMawFallbackTarget(sl, caster, variant, scale);
			}

			double maxDist = 7.5 * scale;
			if (target != null && target.isAlive() && !isBossExcluded(target)
					&& !isAllyOrInvalid(caster, target, variant)
					&& target.distanceToSqr(caster) <= maxDist * maxDist) {
				Vec3 vp = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
				setTargetPos(vp);
				this.entityData.set(DATA_TARGET_ID, target.getId());

				boolean fullDevour = !(target instanceof Player)
						&& (target.getHealth() <= target.getMaxHealth() * 0.48f || target.getMaxHealth() <= 45.0f);

				if (fullDevour) {
					this.entityData.set(DATA_FLAG, 1);
					target.discard();
					SymbioteEntity.GLOBAL_INFECTION_KILLS++;

					caster.setHealth(caster.getMaxHealth());
					caster.addEffect(new MobEffectInstance(MobEffects.SATURATION, 40, 1));
					caster.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 80, 1));

					BlockPos bp = BlockPos.containing(vp);
					sl.playSound(null, bp, SoundEvents.GENERIC_EAT.value(), SoundSource.PLAYERS, 1.9f, 0.55f);
					sl.playSound(null, bp, ModSounds.MIMIC_LUNGE, SoundSource.PLAYERS, 1.6f, 0.52f);
					sl.playSound(null, bp, SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 2.0f, 0.42f);
					sl.sendParticles(BLOOD_DUST, vp.x, vp.y, vp.z, 34, 0.7, 0.7, 0.7, 0.22);
					sl.sendParticles(ParticleTypes.ITEM_SLIME, vp.x, vp.y, vp.z, 22, 0.6, 0.6, 0.6, 0.2);
					sl.sendParticles(ParticleTypes.SQUID_INK, vp.x, vp.y, vp.z, 18, 0.55, 0.55, 0.55, 0.16);
					sl.sendParticles(ParticleTypes.DAMAGE_INDICATOR, vp.x, vp.y + 0.3, vp.z, 12, 0.45, 0.45, 0.45, 0.14);

					if (caster instanceof ServerPlayer sp) {
						sp.sendOverlayMessage(Component.literal("§c§l[ПОГЛОЩЕНИЕ] §aЦель поглощена — полное исцеление!"));
					}
				} else {
					this.entityData.set(DATA_FLAG, 2);
					float dmg = (target instanceof Player) ? 16.0f : 26.0f;
					target.hurtServer(sl, sl.damageSources().sonicBoom(caster), dmg);
					target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 1));
					target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0));

					double ang = sl.getRandom().nextDouble() * Math.PI * 2.0;
					ItemEntity limbDrop = new ItemEntity(sl, vp.x, vp.y, vp.z,
							new ItemStack(ModItems.MOB_LIMB, 1),
							Math.cos(ang) * 0.28, 0.34, Math.sin(ang) * 0.28);
					limbDrop.setDefaultPickUpDelay();
					sl.addFreshEntity(limbDrop);

					caster.heal(caster.getMaxHealth() * 0.50f);

					BlockPos bp = BlockPos.containing(vp);
					sl.playSound(null, bp, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.PLAYERS, 1.6f, 0.58f);
					sl.playSound(null, bp, ModSounds.MIMIC_LUNGE, SoundSource.PLAYERS, 1.5f, 0.60f);
					sl.playSound(null, bp, SoundEvents.GENERIC_EAT.value(), SoundSource.PLAYERS, 1.6f, 0.68f);
					sl.sendParticles(BLOOD_DUST, vp.x, vp.y, vp.z, 26, 0.55, 0.55, 0.55, 0.2);
					sl.sendParticles(ParticleTypes.DAMAGE_INDICATOR, vp.x, vp.y + 0.2, vp.z, 10, 0.4, 0.4, 0.4, 0.14);

					if (caster instanceof ServerPlayer sp) {
						sp.sendOverlayMessage(Component.literal("§c§l[УКУС] §eОторвана конечность — +50% HP!"));
					}
				}
			}
		}
	}

	private LivingEntity findMawFallbackTarget(ServerLevel sl, LivingEntity caster, int variant, float scale) {
		Vec3 eye = caster.getEyePosition();
		Vec3 dir = safeNorm(getAimDir(), new Vec3(0.0, 0.0, 1.0));
		double range = 5.5 * scale;
		LivingEntity best = null;
		double bestSq = Double.MAX_VALUE;
		for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(range), LivingEntity::isAlive)) {
			if (isAllyOrInvalid(caster, le, variant) || isBossExcluded(le)) continue;
			Vec3 to = le.position().add(0.0, le.getBbHeight() * 0.5, 0.0).subtract(eye);
			double dSq = to.lengthSqr();
			if (dSq > range * range) continue;
			if (dSq > 1.0 && safeNorm(to, dir).dot(dir) < 0.35) continue;
			if (dSq < bestSq) {
				bestSq = dSq;
				best = le;
			}
		}
		return best;
	}

	private static boolean isAllyOrInvalid(LivingEntity caster, LivingEntity candidate, int variant) {
		if (candidate == null || candidate == caster || !candidate.isAlive()) return true;
		if (candidate instanceof Player p && (p.isCreative() || p.isSpectator())) return true;
		if (candidate == caster.getVehicle()) return true;
		if (candidate instanceof SymbioteEntity sym && sym.getVariant() == variant) return true;
		if (SymbioteHostManager.getHostVariant(candidate) == variant) return true;
		return false;
	}

	private static DamageSource attackSource(ServerLevel sl, LivingEntity caster) {
		return (caster instanceof ServerPlayer sp)
				? sl.damageSources().playerAttack(sp)
				: sl.damageSources().mobAttack(caster);
	}

	private static DustParticleOptions variantDust(int variant, float size) {
		return new DustParticleOptions(SymbiotePlayerManager.variantColorHex(variant), size);
	}

	private void setTargetPos(Vec3 pos) {
		this.entityData.set(DATA_TARGET_X, (float) pos.x);
		this.entityData.set(DATA_TARGET_Y, (float) pos.y);
		this.entityData.set(DATA_TARGET_Z, (float) pos.z);
	}

	private void setAimDir(Vec3 dir) {
		Vec3 n = safeNorm(dir, new Vec3(0.0, 0.0, 1.0));
		this.entityData.set(DATA_AIM_X, (float) n.x);
		this.entityData.set(DATA_AIM_Y, (float) n.y);
		this.entityData.set(DATA_AIM_Z, (float) n.z);
	}

	private LivingEntity resolveCaster(ServerLevel sl) {
		if (this.casterUuid != null) {
			Entity e = sl.getEntity(this.casterUuid);
			if (e instanceof LivingEntity le) return le;
		}
		int id = getCasterId();
		if (id >= 0) {
			Entity e = sl.getEntity(id);
			if (e instanceof LivingEntity le) return le;
		}
		return null;
	}

	private LivingEntity resolveTarget(ServerLevel sl) {
		if (this.targetUuid != null) {
			Entity e = sl.getEntity(this.targetUuid);
			if (e instanceof LivingEntity le) return le;
		}
		int id = getTargetId();
		if (id >= 0) {
			Entity e = sl.getEntity(id);
			if (e instanceof LivingEntity le) return le;
		}
		return null;
	}

	private static Vec3 flatFwd(Vec3 v) {
		Vec3 h = new Vec3(v.x, 0.0, v.z);
		return safeNorm(h, new Vec3(0.0, 0.0, 1.0));
	}

	private static Vec3 safeNorm(Vec3 v, Vec3 fallback) {
		double ls = v.lengthSqr();
		return ls < 1.0E-6 ? fallback : v.scale(1.0 / Math.sqrt(ls));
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

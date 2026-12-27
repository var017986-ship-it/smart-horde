package com.smarthorde.entity;

import com.smarthorde.system.SymbioteHiveManager;
import com.smarthorde.system.SymbioteHostManager;
import com.smarthorde.system.SymbiotePlayerManager;
import com.smarthorde.system.SymbioteSpecies;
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
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Living Alien Symbiote (11 species 0..10 via {@link SymbioteSpecies}):
 * - Free form: fast slithering 6-tendril slime predator that hunts mobs to POSSESS or runs into players to BOND!
 * - Possessed Host form: hulking 2.4-block monster scaled by species bonuses, leaps, infects grass & splits spores!
 * - Species-accurate weaknesses & immunities (fire mult, arrow immunity, chem immunity, Scorn water/lightning weak).
 * - White Anti-Venom hunts & purges other Symbiotes automatically!
 */
public class SymbioteEntity extends Monster {
	private static final EntityDataAccessor<Integer> DATA_VARIANT =
			SynchedEntityData.defineId(SymbioteEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_HOSTED =
			SynchedEntityData.defineId(SymbioteEntity.class, EntityDataSerializers.BOOLEAN);

	private static final EntityDimensions DIM_FREE = EntityDimensions.scalable(0.85f, 0.7f);
	private static final EntityDimensions DIM_HOST = EntityDimensions.scalable(1.1f, 2.38f).withEyeHeight(2.0f);

	public static int GLOBAL_INFECTION_KILLS = 0;

	private BlockPos origin = null;
	private int leapCd = 50;
	private int abilityCd = 90;
	private int biomass = 0;

	public SymbioteEntity(EntityType<? extends SymbioteEntity> type, Level level) {
		super(type, level);
		this.xpReward = 22;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 32.0)
				.add(Attributes.ARMOR, 6.0)
				.add(Attributes.MOVEMENT_SPEED, 0.34)
				.add(Attributes.ATTACK_DAMAGE, 7.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.45)
				.add(Attributes.FOLLOW_RANGE, 40.0)
				.add(Attributes.STEP_HEIGHT, 1.5);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_VARIANT, 0);
		builder.define(DATA_HOSTED, false);
	}

	public int getVariant() { return this.entityData.get(DATA_VARIANT); }
	public void setVariant(int v) { this.entityData.set(DATA_VARIANT, SymbioteSpecies.clamp(v)); }
	public boolean isHosted() { return this.entityData.get(DATA_HOSTED); }
	public int getBiomass() { return this.biomass; }

	public void becomeHost(ServerLevel sl) {
		this.entityData.set(DATA_HOSTED, true);
		int v = getVariant();
		double hp = Math.max(110.0, 25.0 + SymbioteSpecies.hpBonus(v));
		var maxAttr = this.getAttribute(Attributes.MAX_HEALTH);
		if (maxAttr != null) maxAttr.setBaseValue(hp);
		this.setHealth((float) hp);
		var dmg = this.getAttribute(Attributes.ATTACK_DAMAGE);
		if (dmg != null) dmg.setBaseValue(4.0 + SymbioteSpecies.dmgBonus(v));
		var armor = this.getAttribute(Attributes.ARMOR);
		if (armor != null) armor.setBaseValue(SymbioteSpecies.armorBonus(v));
		var spd = this.getAttribute(Attributes.MOVEMENT_SPEED);
		if (spd != null) spd.setBaseValue(0.28 + SymbioteSpecies.speedBonus(v));
		this.refreshDimensions();
		sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 1.5f, 0.85f);
		sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(v), 1.9f),
				this.getX(), this.getY() + 1.1, this.getZ(), 28, 0.6, 0.8, 0.6, 0.14);
	}

	@Override
	protected EntityDimensions getDefaultDimensions(Pose pose) {
		return isHosted() ? DIM_HOST : DIM_FREE;
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.25, true));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.9));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!isHosted() && player instanceof ServerPlayer sp && player.level() instanceof ServerLevel sl) {
			// Voluntary bonding on right-click with a free Symbiote!
			SymbiotePlayerManager.bondSymbiote(sl, sp, getVariant());
			this.discard();
			return InteractionResult.SUCCESS;
		}
		return super.mobInteract(player, hand);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		int v = getVariant();
		if (SymbioteSpecies.isArrowImmune(v) && source.is(DamageTypeTags.IS_PROJECTILE)) {
			level.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY() + 1.0, this.getZ(), 4, 0.25, 0.25, 0.25, 0.08);
			return false;
		}
		if (SymbioteSpecies.isChemImmune(v) && source.is(DamageTypeTags.WITCH_RESISTANT_TO)) {
			return false;
		}
		// Species-scaled Fire / Explosion multiplier (WHITE = 0.0f immune, SCORN = 0.8f, TOXIN = 1.3f, HYBRID = 1.2f)
		if (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_EXPLOSION) || this.isOnFire()) {
			float fm = SymbioteSpecies.fireMult(v);
			if (fm <= 0.0f) {
				this.clearFire();
				return false;
			}
			amount *= fm;
			if (fm > 1.0f) {
				level.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.0, this.getZ(), 10, 0.35, 0.5, 0.35, 0.08);
			}
		}
		// Scorn (9) weakness to water & lightning
		if (SymbioteSpecies.isWaterWeak(v) && (source.is(DamageTypeTags.IS_LIGHTNING) || source.is(DamageTypeTags.IS_DROWNING) || this.isInWaterOrRain())) {
			amount *= 2.5f;
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 1.0, this.getZ(), 12, 0.35, 0.5, 0.35, 0.12);
		}
		return super.hurtServer(level, source, amount);
	}

	private static boolean canPossess(LivingEntity le) {
		if (!(le instanceof net.minecraft.world.entity.Mob)) return false;
		if (le instanceof SymbioteEntity) return false;
		// Never swallow mechanical vehicles/drones/turrets or major world bosses
		if (le instanceof LimbMechEntity || le instanceof CustomVehicleEntity || le instanceof MobileBaseEntity
				|| le instanceof LavaCruiserEntity || le instanceof AutoTurretEntity || le instanceof TurretDroneEntity
				|| le instanceof CyborgWolfEntity || le instanceof SilverBoardEntity) return false;
		if (le instanceof com.smarthorde.entity.boss.KrakenEntity
				|| le instanceof com.smarthorde.entity.boss.AncientBuilderEntity
				|| le instanceof com.smarthorde.entity.boss.SilverSurferEntity
				|| le instanceof WarCommanderEntity) return false;
		return true;
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel sl) || !this.isAlive()) return;
		if (this.origin == null) this.origin = this.blockPosition();

		int v = getVariant();
		if (SymbioteSpecies.fireMult(v) <= 0.0f && this.isOnFire()) {
			this.clearFire();
		}
		if (SymbioteSpecies.isChemImmune(v)) {
			this.removeEffect(MobEffects.POISON);
			this.removeEffect(MobEffects.WITHER);
		}
		if (SymbioteSpecies.isWaterWeak(v) && this.isInWaterOrRain() && this.tickCount % 20 == 0) {
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 0.8, this.getZ(), 8, 0.35, 0.4, 0.35, 0.1);
			this.hurtServer(sl, sl.damageSources().drown(), 1.0f);
		}
		if (v == SymbioteSpecies.VAR_HYBRID && !this.onGround()) {
			Vec3 dm = this.getDeltaMovement();
			if (dm.y < -0.18) {
				this.setDeltaMovement(dm.x * 1.04, -0.18, dm.z * 1.04);
				this.fallDistance = 0.0f;
			}
		}
		if (!isHosted()) {
			// Free Symbiote rushes into unbonded players OR hunts animals/mobs to possess!
			for (ServerPlayer sp : sl.players()) {
				if (sp.isCreative() || sp.isSpectator()) continue;
				if (sp.distanceToSqr(this) <= 2.4 * 2.4 && SymbiotePlayerManager.getSymbiote(sl, sp) < 0) {
					SymbiotePlayerManager.bondSymbiote(sl, sp, v);
					this.discard();
					return;
				}
			}
		}

		// Acquire smart target (Anti-Venom hunts OTHER Symbiotes!)
		LivingEntity target = this.getTarget();
		if (target == null || !target.isAlive() || this.tickCount % 30 == 0) {
			LivingEntity best = null;
			double bestSq = 28.0 * 28.0;
			for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(28.0), LivingEntity::isAlive)) {
				if (le == this) continue;
				boolean valid = false;
				if (v == SymbioteSpecies.VAR_WHITE) {
					valid = (le instanceof SymbioteEntity o && o.getVariant() != SymbioteSpecies.VAR_WHITE)
							|| (SymbioteHostManager.getHostVariant(le) >= 0 && SymbioteHostManager.getHostVariant(le) != SymbioteSpecies.VAR_WHITE);
				} else if (!isHosted()) {
					valid = SymbioteHostManager.canPossess(le) || (le instanceof Player p && !p.isCreative() && !p.isSpectator());
				} else {
					valid = (le instanceof Player p && !p.isCreative() && !p.isSpectator())
							|| (SymbioteHostManager.getHostVariant(le) != v);
				}
				if (!valid) continue;
				double dSq = le.distanceToSqr(this);
				if (dSq < bestSq) { bestSq = dSq; best = le; }
			}
			if (best != null) this.setTarget(best);
		}

		// Predatory leaps & signature 3D Symbiote abilities!
		boolean handActive = isHosted() && VenomHandEntity.hasActiveHand(sl, this);
		if (this.leapCd > 0) this.leapCd--;
		if (this.abilityCd > 0) this.abilityCd--;
		if (target != null && target.isAlive()) {
			double d = this.distanceTo(target);
			if (isHosted() && !handActive && this.abilityCd <= 0 && d >= 3.5 && d <= 13.0) {
				castHostedAbility(sl, target, v);
				this.abilityCd = 130 + sl.getRandom().nextInt(51);
			}
			if (this.onGround() && !handActive && this.leapCd <= 0 && d >= 4.0 && d <= 11.0) {
				this.leapCd = (v == SymbioteSpecies.VAR_PURPLE || v == SymbioteSpecies.VAR_SCREAM || v == SymbioteSpecies.VAR_HYBRID) ? 38 : 60;
				Vec3 to = target.position().subtract(this.position()).normalize();
				this.setDeltaMovement(to.x * 0.85, 0.45, to.z * 0.85);
				sl.playSound(null, this.blockPosition(), SoundEvents.SLIME_JUMP, SoundSource.HOSTILE, 1.1f, 0.65f);
			}
		}

		// Uncapped KILL-SCALED WORLD INFECTION (the more Symbiotes kill, the faster the entire world turns!)
		if (isHosted() && v != SymbioteSpecies.VAR_WHITE) {
			int kills = SymbioteEntity.GLOBAL_INFECTION_KILLS;
			int interval = kills >= 30 ? 18 : (kills >= 10 ? 32 : 55);
			int spreadRad = kills >= 30 ? 4 : (kills >= 10 ? 2 : 1);
			if (this.tickCount % interval == 0) {
				BlockPos base = this.blockPosition().below();
				int count = kills >= 30 ? 6 : (kills >= 10 ? 3 : 1);
				var rng = sl.getRandom();
				for (int i = 0; i < count; i++) {
					BlockPos p = base.offset(rng.nextInt(spreadRad * 2 + 1) - spreadRad, rng.nextInt(3) - 1, rng.nextInt(spreadRad * 2 + 1) - spreadRad);
					if (!sl.isLoaded(p)) continue;
					BlockState st = sl.getBlockState(p);
					if (st.is(Blocks.GRASS_BLOCK) || st.is(Blocks.DIRT) || st.is(Blocks.SAND) || st.is(Blocks.STONE) || st.is(Blocks.COBBLESTONE)) {
						sl.setBlock(p, (v == SymbioteSpecies.VAR_BLACK || rng.nextFloat() < 0.72f)
								? Blocks.SCULK.defaultBlockState()
								: Blocks.OBSIDIAN.defaultBlockState(), 2);
					}
				}
			}
		} else if (v == SymbioteSpecies.VAR_WHITE && this.tickCount % 40 == 0) {
			// Anti-Venom slowly purifies sculk back into lush grass!
			BlockPos base = this.blockPosition().below();
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					BlockPos p = base.offset(dx, 0, dz);
					if (sl.isLoaded(p) && sl.getBlockState(p).is(Blocks.SCULK)) {
						sl.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
					}
				}
			}
		}
	}

	private void castHostedAbility(ServerLevel sl, LivingEntity target, int v) {
		Vec3 eye = this.getEyePosition();
		Vec3 dir = target.getEyePosition().subtract(eye);
		dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : dir.normalize();
		float fxScale = 0.92f;

		if (v == SymbioteSpecies.VAR_BLACK) {
			int mode = sl.getRandom().nextFloat() < 0.60f ? VenomHandEntity.MODE_CRUSH : VenomHandEntity.MODE_SPIN_THROW;
			VenomHandEntity.spawn(sl, this, target, dir, mode, v, 1.18f, true);
			return;
		}
		if (v == SymbioteSpecies.VAR_RED || v == SymbioteSpecies.VAR_TOXIN) {
			boolean toxin = (v == SymbioteSpecies.VAR_TOXIN);
			this.setDeltaMovement(dir.scale(toxin ? 1.15 : 0.95).add(0.0, 0.26, 0.0));
			SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_RED_BLADE_STORM, this,
					this.position().add(0.0, 1.3, 0.0), dir, 26, toxin ? 1.12f : fxScale, 0);
			sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.6f, toxin ? 0.58f : 0.68f);
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(toxin ? 5.6 : 5.0), LivingEntity::isAlive)) {
				if (hit == this || !VenomHandEntity.canGrab(this, hit, v)) continue;
				hit.hurtServer(sl, sl.damageSources().mobAttack(this), toxin ? 19.0f : 14.0f);
				hit.addEffect(new MobEffectInstance(MobEffects.WITHER, toxin ? 110 : 80, toxin ? 2 : 1));
				if (toxin) hit.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));
			}
			return;
		}
		if (v == SymbioteSpecies.VAR_GREEN) {
			Vec3 right = new Vec3(-dir.z, 0.0, dir.x);
			right = right.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
			Vec3 origin = eye.add(dir.scale(0.8));
			sl.playSound(null, this.blockPosition(), SoundEvents.SPLASH_POTION_THROW, SoundSource.HOSTILE, 1.4f, 0.68f);
			for (int g = -1; g <= 1; g++) {
				Vec3 d = dir.add(right.scale(g * 0.16)).normalize();
				SymbioteFxEntity.spawnAcidGlob(sl, this, origin, d.scale(1.02).add(0.0, 0.26, 0.0), fxScale, g == 0, 10.0f, 1);
			}
			return;
		}
		if (v == SymbioteSpecies.VAR_WHITE) {
			this.heal(10.0f);
			SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_WHITE_PURIFY_NOVA, this,
					this.position().add(0.0, 0.1, 0.0), new Vec3(0.0, 1.0, 0.0), 36, fxScale, 0);
			sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.4f, 1.42f);
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(6.5), LivingEntity::isAlive)) {
				if (hit == this) continue;
				if ((hit instanceof SymbioteEntity s && s.getVariant() != SymbioteSpecies.VAR_WHITE)
						|| (SymbioteHostManager.getHostVariant(hit) >= 0 && SymbioteHostManager.getHostVariant(hit) != SymbioteSpecies.VAR_WHITE)) {
					hit.hurtServer(sl, sl.damageSources().magic(), 30.0f);
				}
			}
			return;
		}
		if (v == SymbioteSpecies.VAR_SCREAM) {
			this.setDeltaMovement(dir.scale(1.25).add(0.0, 0.22, 0.0));
			this.addEffect(new MobEffectInstance(MobEffects.SPEED, 80, 1, false, false, false));
			sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(v), 1.6f),
					this.getX(), this.getY() + 1.3, this.getZ(), 24, 0.8, 0.6, 0.8, 0.18);
			sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.5f, 1.4f);
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(4.8), LivingEntity::isAlive)) {
				if (hit == this || !VenomHandEntity.canGrab(this, hit, v)) continue;
				hit.hurtServer(sl, sl.damageSources().mobAttack(this), 12.0f);
				hit.push(dir.x * 0.9, 0.3, dir.z * 0.9);
			}
			return;
		}
		if (v == SymbioteSpecies.VAR_RIOT) {
			this.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 80, 1, false, false, false));
			sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(v), 2.0f),
					this.getX(), this.getY() + 0.4, this.getZ(), 32, 2.2, 0.5, 2.2, 0.14);
			sl.playSound(null, this.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.4f, 0.65f);
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(5.2), LivingEntity::isAlive)) {
				if (hit == this || !VenomHandEntity.canGrab(this, hit, v)) continue;
				hit.hurtServer(sl, sl.damageSources().mobAttack(this), 16.0f);
				hit.push((hit.getX() - this.getX()) * 0.35, 0.5, (hit.getZ() - this.getZ()) * 0.35);
			}
			return;
		}
		if (v == SymbioteSpecies.VAR_PHAGE) {
			this.setDeltaMovement(dir.scale(1.05).add(0.0, 0.2, 0.0));
			sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(v), 1.7f),
					target.getX(), target.getY() + 1.0, target.getZ(), 22, 0.5, 0.6, 0.5, 0.16);
			sl.playSound(null, this.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.HOSTILE, 1.5f, 1.3f);
			target.hurtServer(sl, sl.damageSources().magic(), 12.0f);
			target.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1));
			return;
		}
		if (v == SymbioteSpecies.VAR_SCORN) {
			int hitTech = SymbioteHiveManager.hijackNearbyTech(sl, this, 16.0);
			sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(v), 1.8f),
					target.getX(), target.getY() + 1.0, target.getZ(), 20, 0.5, 0.6, 0.5, 0.14);
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + 1.0, target.getZ(), 14, 0.4, 0.5, 0.4, 0.12);
			if (hitTech == 0) {
				target.hurtServer(sl, sl.damageSources().lightningBolt(), 11.0f);
				sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.4f, 1.3f);
			}
			return;
		}
		if (v == SymbioteSpecies.VAR_HYBRID) {
			SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_RED_BLADE_STORM, this,
					this.position().add(0.0, 1.3, 0.0), dir, 24, 1.18f, 0);
			SymbioteFxEntity.spawnAcidGlob(sl, this, eye.add(dir.scale(0.8)), dir.scale(1.05).add(0.0, 0.24, 0.0), 1.1f, true, 12.0f, 2);
			sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(v), 2.1f),
					this.getX(), this.getY() + 1.2, this.getZ(), 32, 1.2, 0.9, 1.2, 0.18);
			sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 1.4f, 0.92f);
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(5.8), LivingEntity::isAlive)) {
				if (hit == this || !VenomHandEntity.canGrab(this, hit, v)) continue;
				hit.hurtServer(sl, sl.damageSources().mobAttack(this), 18.0f);
				hit.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 1));
				hit.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));
			}
			return;
		}
		// PURPLE (AGONY)
		SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_PURPLE_VOID_RIFT, this,
				this.position().add(0.0, 1.2, 0.0), dir, 30, fxScale, 0);
		Vec3 tLook = target.getLookAngle();
		Vec3 flatBack = new Vec3(tLook.x, 0.0, tLook.z);
		flatBack = flatBack.lengthSqr() < 1.0E-4 ? dir : flatBack.normalize();
		Vec3 back = target.position().subtract(flatBack.scale(1.6));
		this.teleportTo(back.x, target.getY(), back.z);
		SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_PURPLE_VOID_RIFT, this,
				back.add(0.0, 1.2, 0.0), flatBack, 30, fxScale * 1.08f, 1);
		target.hurtServer(sl, sl.damageSources().mobAttack(this), 15.0f);
		target.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 1));
		sl.playSound(null, target.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.4f, 1.15f);
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		// If FREE Symbiote touches a mob -> POSSESS IT into a hulking 120-145 HP host!
		// Free Symbiote possesses ANY real living mob IN-PLACE (keeps the mob's exact 3D model + wraps it in live Symbiote slime & tentacles!)
		if (!isHosted() && target instanceof net.minecraft.world.entity.Mob mob && SymbioteHostManager.canPossess(mob)) {
			SymbioteHostManager.possess(level, mob, getVariant());
			this.discard();
			return true;
		}
		// If FREE Symbiote touches an unbonded player -> BOND!
		if (!isHosted() && target instanceof ServerPlayer sp && SymbiotePlayerManager.getSymbiote(level, sp) < 0) {
			SymbiotePlayerManager.bondSymbiote(level, sp, getVariant());
			this.discard();
			return true;
		}
		boolean ok = super.doHurtTarget(level, target);
		if (ok && target instanceof LivingEntity le) {
			int v = getVariant();
			if (v == SymbioteSpecies.VAR_GREEN || v == SymbioteSpecies.VAR_PURPLE || v == SymbioteSpecies.VAR_HYBRID) {
				le.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));
			}
			if (v == SymbioteSpecies.VAR_RED || v == SymbioteSpecies.VAR_TOXIN || v == SymbioteSpecies.VAR_PHAGE) {
				le.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, v == SymbioteSpecies.VAR_TOXIN ? 1 : 0));
			}
			if (v != SymbioteSpecies.VAR_WHITE) {
				this.biomass += 8;
			}
			if (!le.isAlive() && v != SymbioteSpecies.VAR_WHITE) {
				GLOBAL_INFECTION_KILLS++;
				SymbioteHiveManager.recordKill(level);
				this.biomass += 30;
				// High infection spawns a spreading daughter Symbiote on kill!
				if (GLOBAL_INFECTION_KILLS >= 12 && level.getRandom().nextFloat() < Math.min(0.65f, 0.15f + GLOBAL_INFECTION_KILLS * 0.015f)) {
					SymbioteEntity spawn = com.smarthorde.registry.ModEntities.SYMBIOTE.create(level, net.minecraft.world.entity.EntitySpawnReason.CONVERSION);
					if (spawn != null) {
						int childVar = SymbioteSpecies.rollSplitVariant(v, SymbioteHiveManager.getHiveStage(level), level.getRandom());
						spawn.setVariant(childVar);
						spawn.setPos(le.getX(), le.getY() + 0.3, le.getZ());
						level.addFreshEntity(spawn);
					}
				}
			}
			if (v != SymbioteSpecies.VAR_WHITE && this.biomass >= 100) {
				this.biomass = 0;
				int childVar = SymbioteSpecies.rollSplitVariant(v, SymbioteHiveManager.getHiveStage(level), level.getRandom());
				SymbioteHiveManager.spawnSporeDrop(level, this.position(), childVar, true);
			}
		}
		return ok;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel sl) {
			this.spawnAtLocation(sl, new ItemStack(Items.SLIME_BALL, 2 + sl.getRandom().nextInt(3)));
			if (isHosted()) {
				this.spawnAtLocation(sl, new ItemStack(Items.OBSIDIAN, 1 + sl.getRandom().nextInt(2)));
			}
			int v = getVariant();
			float sporeChance = isHosted() ? 0.45f : 0.25f;
			if (sl.getRandom().nextFloat() < sporeChance) {
				SymbioteHiveManager.spawnSporeDrop(sl, this.position(), v, false);
			}
			if (v == SymbioteSpecies.VAR_RED && sl.getRandom().nextFloat() < 0.20f) {
				SymbioteHiveManager.spawnBloodSpore(sl, this.position());
			}
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("Variant", getVariant());
		output.putBoolean("Hosted", isHosted());
		output.putInt("Biomass", this.biomass);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		setVariant(input.getIntOr("Variant", 0));
		if (input.getBooleanOr("Hosted", false)) {
			this.entityData.set(DATA_HOSTED, true);
		}
		this.biomass = Math.max(0, input.getIntOr("Biomass", 0));
		this.refreshDimensions();
	}
}
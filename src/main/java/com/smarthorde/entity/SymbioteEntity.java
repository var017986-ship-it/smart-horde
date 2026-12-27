package com.smarthorde.entity;

import com.smarthorde.system.SymbioteHostManager;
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
 * Living Alien Symbiote (Симбиот: 0=Black Venom, 1=Red Carnage, 2=White Anti-Venom, 3=Green Toxin, 4=Purple Phantom):
 * - Free form: fast slithering 6-tendril slime predator that hunts mobs to POSSESS or runs into players to BOND!
 * - Possessed Host form: hulking 2.4-block monster (+90..120 HP!), leaps, infects grass within 38 blks of origin!
 * - Canonical weaknesses: Fire / Lava / Explosions / Meteor Sword deal 2.5x damage!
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
	public void setVariant(int v) { this.entityData.set(DATA_VARIANT, Math.max(0, Math.min(4, v))); }
	public boolean isHosted() { return this.entityData.get(DATA_HOSTED); }

	public void becomeHost(ServerLevel sl) {
		this.entityData.set(DATA_HOSTED, true);
		double hp = switch (getVariant()) {
			case SymbiotePlayerManager.VAR_RED -> 145.0;
			case SymbiotePlayerManager.VAR_GREEN -> 135.0;
			case SymbiotePlayerManager.VAR_WHITE -> 125.0;
			default -> 120.0;
		};
		var maxAttr = this.getAttribute(Attributes.MAX_HEALTH);
		if (maxAttr != null) maxAttr.setBaseValue(hp);
		this.setHealth((float) hp);
		var dmg = this.getAttribute(Attributes.ATTACK_DAMAGE);
		if (dmg != null) dmg.setBaseValue(getVariant() == SymbiotePlayerManager.VAR_RED ? 14.0 : 11.0);
		this.refreshDimensions();
		sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 1.5f, 0.85f);
		sl.sendParticles(new DustParticleOptions(SymbiotePlayerManager.variantColorHex(getVariant()), 1.9f),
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
		// Canonical Symbiote weakness: Fire & Explosions deal 2.5x damage!
		if (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_EXPLOSION) || this.isOnFire()) {
			amount *= 2.5f;
			level.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.0, this.getZ(), 10, 0.35, 0.5, 0.35, 0.08);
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
				if (v == SymbiotePlayerManager.VAR_WHITE) {
					valid = (le instanceof SymbioteEntity o && o.getVariant() != SymbiotePlayerManager.VAR_WHITE)
							|| (SymbioteHostManager.getHostVariant(le) >= 0 && SymbioteHostManager.getHostVariant(le) != SymbiotePlayerManager.VAR_WHITE);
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
				this.leapCd = v == SymbiotePlayerManager.VAR_PURPLE ? 38 : 60;
				Vec3 to = target.position().subtract(this.position()).normalize();
				this.setDeltaMovement(to.x * 0.85, 0.45, to.z * 0.85);
				sl.playSound(null, this.blockPosition(), SoundEvents.SLIME_JUMP, SoundSource.HOSTILE, 1.1f, 0.65f);
			}
		}

		// Uncapped KILL-SCALED WORLD INFECTION (the more Symbiotes kill, the faster the entire world turns!)
		if (isHosted() && v != SymbiotePlayerManager.VAR_WHITE) {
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
						sl.setBlock(p, (v == SymbiotePlayerManager.VAR_BLACK || rng.nextFloat() < 0.72f)
								? Blocks.SCULK.defaultBlockState()
								: Blocks.OBSIDIAN.defaultBlockState(), 2);
					}
				}
			}
		} else if (v == SymbiotePlayerManager.VAR_WHITE && this.tickCount % 40 == 0) {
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

		if (v == SymbiotePlayerManager.VAR_BLACK) {
			int mode = sl.getRandom().nextFloat() < 0.60f ? VenomHandEntity.MODE_CRUSH : VenomHandEntity.MODE_SPIN_THROW;
			VenomHandEntity.spawn(sl, this, target, dir, mode, v, 1.18f, true);
			return;
		}
		if (v == SymbiotePlayerManager.VAR_RED) {
			this.setDeltaMovement(dir.scale(0.95).add(0.0, 0.24, 0.0));
			SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_RED_BLADE_STORM, this,
					this.position().add(0.0, 1.3, 0.0), dir, 26, fxScale, 0);
			sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.6f, 0.68f);
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(5.0), LivingEntity::isAlive)) {
				if (hit == this || !VenomHandEntity.canGrab(this, hit, v)) continue;
				hit.hurtServer(sl, sl.damageSources().mobAttack(this), 14.0f);
				hit.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1));
			}
			return;
		}
		if (v == SymbiotePlayerManager.VAR_GREEN) {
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
		if (v == SymbiotePlayerManager.VAR_WHITE) {
			this.heal(10.0f);
			SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_WHITE_PURIFY_NOVA, this,
					this.position().add(0.0, 0.1, 0.0), new Vec3(0.0, 1.0, 0.0), 36, fxScale, 0);
			sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.4f, 1.42f);
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(6.5), LivingEntity::isAlive)) {
				if (hit == this) continue;
				if ((hit instanceof SymbioteEntity s && s.getVariant() != SymbiotePlayerManager.VAR_WHITE)
						|| (SymbioteHostManager.getHostVariant(hit) >= 0 && SymbioteHostManager.getHostVariant(hit) != SymbiotePlayerManager.VAR_WHITE)) {
					hit.hurtServer(sl, sl.damageSources().magic(), 30.0f);
				}
			}
			return;
		}
		// PURPLE (PHANTOM)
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
			if (getVariant() == SymbiotePlayerManager.VAR_GREEN) {
				le.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));
			}
			if (!le.isAlive() && getVariant() != SymbiotePlayerManager.VAR_WHITE) {
				GLOBAL_INFECTION_KILLS++;
				// High infection spawns a spreading daughter Symbiote on kill!
				if (GLOBAL_INFECTION_KILLS >= 12 && level.getRandom().nextFloat() < Math.min(0.65f, 0.15f + GLOBAL_INFECTION_KILLS * 0.015f)) {
					SymbioteEntity spawn = com.smarthorde.registry.ModEntities.SYMBIOTE.create(level, net.minecraft.world.entity.EntitySpawnReason.CONVERSION);
					if (spawn != null) {
						spawn.setVariant(level.getRandom().nextFloat() < 0.75f ? getVariant() : level.getRandom().nextInt(5));
						spawn.setPos(le.getX(), le.getY() + 0.3, le.getZ());
						level.addFreshEntity(spawn);
					}
				}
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
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("Variant", getVariant());
		output.putBoolean("Hosted", isHosted());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		setVariant(input.getIntOr("Variant", 0));
		if (input.getBooleanOr("Hosted", false)) {
			this.entityData.set(DATA_HOSTED, true);
		}
		this.refreshDimensions();
	}
}
package com.smarthorde.entity;

import com.smarthorde.registry.ModItems;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.animal.chicken.ChickenSoundVariants;
import net.minecraft.world.entity.animal.pig.PigSoundVariants;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Pure Surprise Horror Mob: THE MIMIC (Мимик — Тварь из добычи):
 * - Disguises perfectly as a harmless Pig (0) or Chicken (1) — NO nametag, NO boss bar, NO chat warnings!
 * - Acts & sounds completely innocent until the player attacks it!
 * - Upon being attacked: violently erupts over 45 ticks (2.25s) as a grotesque dark-crimson
 *   6-tentacled creature crawls OUT of the splitting animal carcass with layered shrieks & wet cracking!
 * - In monster form: scuttles fast on its 6 articulated tentacles, leaps/lunges at prey, and climbs 1.5 blocks!
 */
public class MimicEntity extends Monster {
	public static final int DISGUISE_PIG = 0;
	public static final int DISGUISE_CHICKEN = 1;

	public static final int STAGE_DISGUISED = 0;
	public static final int STAGE_TRANSFORMING = 1;
	public static final int STAGE_MONSTER = 2;

	public static final int TRANSFORM_DURATION = 45; // 2.25s terrifying emergence!

	private static final EntityDataAccessor<Integer> DATA_DISGUISE =
			SynchedEntityData.defineId(MimicEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_STAGE =
			SynchedEntityData.defineId(MimicEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_TRANSFORM_TICKS =
			SynchedEntityData.defineId(MimicEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_LUNGE_TICKS =
			SynchedEntityData.defineId(MimicEntity.class, EntityDataSerializers.INT);

	private static final EntityDimensions DIM_PIG = EntityDimensions.scalable(0.9f, 0.9f);
	private static final EntityDimensions DIM_CHICKEN = EntityDimensions.scalable(0.45f, 0.7f);
	private static final EntityDimensions DIM_MONSTER = EntityDimensions.scalable(1.2f, 1.85f);

	private static final DustParticleOptions BLOOD_DUST = new DustParticleOptions(0xFF7E0810, 1.65f);
	private static final DustParticleOptions DARK_FLESH = new DustParticleOptions(0xFF2B0508, 1.9f);

	private int ambientCd = 100;
	private int lungeCd = 55;
	private LivingEntity pendingTarget = null;

	public MimicEntity(EntityType<? extends MimicEntity> type, Level level) {
		super(type, level);
		this.xpReward = 26;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 65.0)
				.add(Attributes.ARMOR, 6.0)
				.add(Attributes.MOVEMENT_SPEED, 0.25)
				.add(Attributes.ATTACK_DAMAGE, 9.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.45)
				.add(Attributes.FOLLOW_RANGE, 38.0)
				.add(Attributes.STEP_HEIGHT, 1.5);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_DISGUISE, DISGUISE_PIG);
		builder.define(DATA_STAGE, STAGE_DISGUISED);
		builder.define(DATA_TRANSFORM_TICKS, 0);
		builder.define(DATA_LUNGE_TICKS, 0);
	}

	public int getDisguise() { return this.entityData.get(DATA_DISGUISE); }
	public void setDisguise(int type) {
		this.entityData.set(DATA_DISGUISE, type == DISGUISE_CHICKEN ? DISGUISE_CHICKEN : DISGUISE_PIG);
		this.refreshDimensions();
	}

	public int getStage() { return this.entityData.get(DATA_STAGE); }
	public int getTransformTicks() { return this.entityData.get(DATA_TRANSFORM_TICKS); }
	public int getLungeTicks() { return this.entityData.get(DATA_LUNGE_TICKS); }

	@Override
	protected EntityDimensions getDefaultDimensions(Pose pose) {
		if (getStage() == STAGE_DISGUISED) {
			return getDisguise() == DISGUISE_CHICKEN ? DIM_CHICKEN : DIM_PIG;
		}
		return DIM_MONSTER;
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.38, true) {
			@Override
			public boolean canUse() {
				return getStage() == STAGE_MONSTER && super.canUse();
			}

			@Override
			public boolean canContinueToUse() {
				return getStage() == STAGE_MONSTER && super.canContinueToUse();
			}
		});
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.85));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return getStage() == STAGE_DISGUISED && super.removeWhenFarAway(distanceToClosestPlayer);
	}

	private void beginTransformation(ServerLevel level, LivingEntity attacker) {
		this.entityData.set(DATA_STAGE, STAGE_TRANSFORMING);
		this.entityData.set(DATA_TRANSFORM_TICKS, 0);
		this.pendingTarget = attacker;
		this.getNavigation().stop();
		this.setDeltaMovement(Vec3.ZERO);
		this.setHealth(this.getMaxHealth()); // Always let the player witness the full horrifying emergence!
		this.refreshDimensions();

		// Innocent animal sound violently pitch-shifted into nightmare + shrieker + wet tearing!
		if (getDisguise() == DISGUISE_CHICKEN) {
			level.playSound(null, this.blockPosition(),
					SoundEvents.CHICKEN_SOUNDS.get(ChickenSoundVariants.SoundSet.CLASSIC).adultSounds().hurtSound().value(),
					SoundSource.HOSTILE, 1.8f, 0.35f);
		} else {
			level.playSound(null, this.blockPosition(),
					SoundEvents.PIG_SOUNDS.get(PigSoundVariants.SoundSet.CLASSIC).adultSounds().deathSound().value(),
					SoundSource.HOSTILE, 1.9f, 0.38f);
		}
		level.playSound(null, this.blockPosition(), SoundEvents.SCULK_SHRIEKER_SHRIEK, SoundSource.HOSTILE, 2.0f, 0.55f);
		level.playSound(null, this.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.8f, 0.5f);
		level.sendParticles(BLOOD_DUST, this.getX(), this.getY() + 0.5, this.getZ(), 18, 0.45, 0.35, 0.45, 0.08);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		int stage = getStage();
		if (stage == STAGE_DISGUISED) {
			LivingEntity attacker = source.getEntity() instanceof LivingEntity le ? le : null;
			beginTransformation(level, attacker);
			return true;
		}
		if (stage == STAGE_TRANSFORMING) {
			// Invulnerable while tearing out of the carcass so the emergence plays out fully!
			return false;
		}
		boolean ok = super.hurtServer(level, source, amount);
		if (ok && this.isAlive() && source.getEntity() instanceof LivingEntity attacker && !(attacker instanceof MimicEntity)) {
			this.setTarget(attacker);
		}
		return ok;
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level) || !this.isAlive() || this.isNoAi()) {
			return;
		}

		int stage = getStage();
		if (stage == STAGE_DISGUISED) {
			// Convincingly mimic normal Pig or Chicken vocalizations!
			if (--this.ambientCd <= 0) {
				this.ambientCd = 140 + level.getRandom().nextInt(140);
				if (getDisguise() == DISGUISE_CHICKEN) {
					level.playSound(null, this.blockPosition(),
							SoundEvents.CHICKEN_SOUNDS.get(ChickenSoundVariants.SoundSet.CLASSIC).adultSounds().ambientSound().value(),
							SoundSource.NEUTRAL, 0.9f, 0.95f + level.getRandom().nextFloat() * 0.15f);
				} else {
					level.playSound(null, this.blockPosition(),
							SoundEvents.PIG_SOUNDS.get(PigSoundVariants.SoundSet.CLASSIC).adultSounds().ambientSound().value(),
							SoundSource.NEUTRAL, 0.9f, 0.9f + level.getRandom().nextFloat() * 0.18f);
				}
			}
			return;
		}

		if (stage == STAGE_TRANSFORMING) {
			int t = getTransformTicks() + 1;
			this.entityData.set(DATA_TRANSFORM_TICKS, t);
			this.getNavigation().stop();
			this.setDeltaMovement(0.0, Math.min(0.0, this.getDeltaMovement().y), 0.0);

			if (this.pendingTarget != null && this.pendingTarget.isAlive()) {
				double dx = this.pendingTarget.getX() - this.getX();
				double dz = this.pendingTarget.getZ() - this.getZ();
				float yaw = (float) (-Math.atan2(dx, dz) * (180.0 / Math.PI));
				this.setYRot(yaw);
				this.yBodyRot = yaw;
				this.yHeadRot = yaw;
			}

			// Erupting flesh, bone cracking & feathers as tentacles rip out of the animal!
			if (t % 3 == 0) {
				level.sendParticles(BLOOD_DUST, this.getX(), this.getY() + 0.4 + t * 0.025, this.getZ(), 10, 0.45, 0.4, 0.45, 0.06);
				level.sendParticles(DARK_FLESH, this.getX(), this.getY() + 0.5, this.getZ(), 6, 0.4, 0.35, 0.4, 0.04);
				level.sendParticles(ParticleTypes.ITEM_SLIME, this.getX(), this.getY() + 0.6, this.getZ(), 5, 0.35, 0.35, 0.35, 0.08);
				if (getDisguise() == DISGUISE_CHICKEN) {
					level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.5, this.getZ(), 4, 0.4, 0.4, 0.4, 0.06);
				}
			}
			if (t == 12 || t == 28) {
				level.playSound(null, this.blockPosition(), SoundEvents.BONE_BLOCK_BREAK, SoundSource.HOSTILE, 1.8f, 0.5f);
				level.playSound(null, this.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.6f, 0.45f);
			}
			if (t == 22) {
				level.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 2.2f, 0.46f);
				level.playSound(null, this.blockPosition(), SoundEvents.GHAST_SCREAM, SoundSource.HOSTILE, 1.5f, 0.52f);
				level.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 0.9, this.getZ(), 16, 0.6, 0.6, 0.6, 0.05);
			}
			if (t >= TRANSFORM_DURATION) {
				this.entityData.set(DATA_STAGE, STAGE_MONSTER);
				var spd = this.getAttribute(Attributes.MOVEMENT_SPEED);
				if (spd != null) spd.setBaseValue(0.36);
				this.refreshDimensions();
				level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 2.0f, 0.68f);
				level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_TENDRIL_CLICKS, SoundSource.HOSTILE, 1.8f, 0.7f);
				level.sendParticles(BLOOD_DUST, this.getX(), this.getY() + 1.0, this.getZ(), 24, 0.7, 0.7, 0.7, 0.14);
				LivingEntity target = this.pendingTarget != null && this.pendingTarget.isAlive()
						? this.pendingTarget
						: level.getNearestPlayer(this, 24.0);
				if (target != null && !(target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
					this.setTarget(target);
				}
			}
			return;
		}

		// STAGE_MONSTER: scuttling on 6 tentacles with sudden predatory lunges!
		int lunge = getLungeTicks();
		if (lunge > 0) this.entityData.set(DATA_LUNGE_TICKS, lunge - 1);
		if (this.lungeCd > 0) this.lungeCd--;

		LivingEntity target = this.getTarget();
		if (target == null || !target.isAlive()) {
			Player near = level.getNearestPlayer(this, 22.0);
			if (near != null && !near.isCreative() && !near.isSpectator()) {
				this.setTarget(near);
				target = near;
			}
		}
		if (target != null && target.isAlive()) {
			double dist = this.distanceTo(target);
			if (dist >= 3.5 && dist <= 9.5 && this.onGround() && this.lungeCd <= 0) {
				this.lungeCd = 65 + level.getRandom().nextInt(30);
				this.entityData.set(DATA_LUNGE_TICKS, 16);
				Vec3 to = target.position().subtract(this.position());
				double h = Math.max(0.1, Math.hypot(to.x, to.z));
				this.setDeltaMovement(to.x / h * 0.85, 0.44, to.z / h * 0.85);
				level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_TENDRIL_CLICKS, SoundSource.HOSTILE, 1.5f, 0.65f);
				level.playSound(null, this.blockPosition(), SoundEvents.SPIDER_AMBIENT, SoundSource.HOSTILE, 1.4f, 0.45f);
			}
		}
		if (this.tickCount % 48 == 0 && level.getRandom().nextFloat() < 0.55f) {
			level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_TENDRIL_CLICKS, SoundSource.HOSTILE, 1.1f, 0.55f);
		}
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel sl) {
			this.spawnAtLocation(sl, new ItemStack(Items.ROTTEN_FLESH, 1 + sl.getRandom().nextInt(3)));
			this.spawnAtLocation(sl, new ItemStack(ModItems.MOB_LIMB, 1 + sl.getRandom().nextInt(2)));
			this.spawnAtLocation(sl, new ItemStack(Items.SLIME_BALL, 1 + sl.getRandom().nextInt(2)));
			if (getDisguise() == DISGUISE_CHICKEN) {
				this.spawnAtLocation(sl, new ItemStack(Items.FEATHER, 2 + sl.getRandom().nextInt(3)));
			} else {
				this.spawnAtLocation(sl, new ItemStack(Items.PORKCHOP, 1 + sl.getRandom().nextInt(2)));
			}
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("Disguise", getDisguise());
		output.putInt("Stage", getStage());
		output.putInt("TransformTicks", getTransformTicks());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.entityData.set(DATA_DISGUISE, input.getIntOr("Disguise", DISGUISE_PIG));
		int st = input.getIntOr("Stage", STAGE_DISGUISED);
		this.entityData.set(DATA_STAGE, st);
		this.entityData.set(DATA_TRANSFORM_TICKS, input.getIntOr("TransformTicks", 0));
		if (st == STAGE_MONSTER) {
			var spd = this.getAttribute(Attributes.MOVEMENT_SPEED);
			if (spd != null) spd.setBaseValue(0.36);
		}
		this.refreshDimensions();
	}
}

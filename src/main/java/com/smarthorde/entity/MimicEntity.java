package com.smarthorde.entity;

import com.smarthorde.registry.ModItems;
import com.smarthorde.registry.ModSounds;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.entity.animal.chicken.ChickenSoundVariants;
import net.minecraft.world.entity.animal.pig.PigSoundVariants;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Pure Surprise Nightmare Mob: THE 3-BLOCK MIMIC (Мимик — Тварь из добычи):
 * - Disguises seamlessly as a harmless Pig (0) or Chicken (1) — ZERO nametag, bossbar, or chat warnings!
 * - When attacked: plays a horrifying 90-tick (4.5s) 5-phase choreographed emergence with
 *   3 distinct animation variations, custom horror soundtrack (mimic_emerge.ogg -> looping mimic_chase.ogg),
 *   local camera shake, and a tight Darkness pulse so the world goes black while its eyes & heart glow!
 * - Towers 3.0 blocks tall on 6 razor-spindly 3-segment spider tentacles with a split ribcage,
 *   glowing pulsing heart-core, 2 dorsal whips, and an unhinged needle-toothed pale skull!
 */
public class MimicEntity extends Monster {
	public static final int DISGUISE_PIG = 0;
	public static final int DISGUISE_CHICKEN = 1;

	public static final int STAGE_DISGUISED = 0;
	public static final int STAGE_TRANSFORMING = 1;
	public static final int STAGE_MONSTER = 2;

	public static final int STYLE_SPINE_PULL = 0;
	public static final int STYLE_EXPLOSIVE = 1;
	public static final int STYLE_TWIST_UNCOIL = 2;

	public static final int TRANSFORM_DURATION = 90; // 4.5s cinematic nightmare emergence!

	private static final EntityDataAccessor<Integer> DATA_DISGUISE =
			SynchedEntityData.defineId(MimicEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_STAGE =
			SynchedEntityData.defineId(MimicEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_TRANSFORM_TICKS =
			SynchedEntityData.defineId(MimicEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_LUNGE_TICKS =
			SynchedEntityData.defineId(MimicEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_EMERGE_STYLE =
			SynchedEntityData.defineId(MimicEntity.class, EntityDataSerializers.INT);

	private static final EntityDimensions DIM_PIG = EntityDimensions.scalable(0.9f, 0.9f);
	private static final EntityDimensions DIM_CHICKEN = EntityDimensions.scalable(0.45f, 0.7f);
	private static final EntityDimensions DIM_MONSTER = EntityDimensions.scalable(1.35f, 3.0f).withEyeHeight(2.55f);

	private static final DustParticleOptions BLOOD_DUST = new DustParticleOptions(0xFF7A060E, 1.85f);
	private static final DustParticleOptions DARK_FLESH = new DustParticleOptions(0xFF240307, 2.2f);
	private static final DustParticleOptions BONE_DUST = new DustParticleOptions(0xFFD6CBB8, 1.35f);

	private int ambientCd = 100;
	private int lungeCd = 55;
	private LivingEntity pendingTarget = null;

	public MimicEntity(EntityType<? extends MimicEntity> type, Level level) {
		super(type, level);
		this.xpReward = 34;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 85.0)
				.add(Attributes.ARMOR, 7.0)
				.add(Attributes.MOVEMENT_SPEED, 0.25)
				.add(Attributes.ATTACK_DAMAGE, 11.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.55)
				.add(Attributes.FOLLOW_RANGE, 42.0)
				.add(Attributes.STEP_HEIGHT, 1.6);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_DISGUISE, DISGUISE_PIG);
		builder.define(DATA_STAGE, STAGE_DISGUISED);
		builder.define(DATA_TRANSFORM_TICKS, 0);
		builder.define(DATA_LUNGE_TICKS, 0);
		builder.define(DATA_EMERGE_STYLE, STYLE_SPINE_PULL);
	}

	public int getDisguise() { return this.entityData.get(DATA_DISGUISE); }
	public void setDisguise(int type) {
		this.entityData.set(DATA_DISGUISE, type == DISGUISE_CHICKEN ? DISGUISE_CHICKEN : DISGUISE_PIG);
		this.refreshDimensions();
	}

	public int getStage() { return this.entityData.get(DATA_STAGE); }
	public int getTransformTicks() { return this.entityData.get(DATA_TRANSFORM_TICKS); }
	public int getLungeTicks() { return this.entityData.get(DATA_LUNGE_TICKS); }
	public int getEmergeStyle() { return this.entityData.get(DATA_EMERGE_STYLE); }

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
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 18.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return getStage() == STAGE_DISGUISED && super.removeWhenFarAway(distanceToClosestPlayer);
	}

	private void beginTransformation(ServerLevel level, LivingEntity attacker) {
		this.entityData.set(DATA_STAGE, STAGE_TRANSFORMING);
		this.entityData.set(DATA_TRANSFORM_TICKS, 0);
		this.entityData.set(DATA_EMERGE_STYLE, level.getRandom().nextInt(3));
		this.pendingTarget = attacker;
		this.getNavigation().stop();
		this.setDeltaMovement(Vec3.ZERO);
		this.setHealth(this.getMaxHealth());
		this.refreshDimensions();

		// Custom 4.9s terrifying emergence soundtrack + distorted animal death gasp!
		level.playSound(null, this.blockPosition(), ModSounds.MIMIC_EMERGE, SoundSource.HOSTILE, 2.4f, 1.0f);
		if (getDisguise() == DISGUISE_CHICKEN) {
			level.playSound(null, this.blockPosition(),
					SoundEvents.CHICKEN_SOUNDS.get(ChickenSoundVariants.SoundSet.CLASSIC).adultSounds().hurtSound().value(),
					SoundSource.HOSTILE, 1.4f, 0.30f);
		} else {
			level.playSound(null, this.blockPosition(),
					SoundEvents.PIG_SOUNDS.get(PigSoundVariants.SoundSet.CLASSIC).adultSounds().deathSound().value(),
					SoundSource.HOSTILE, 1.5f, 0.32f);
		}
		level.sendParticles(BLOOD_DUST, this.getX(), this.getY() + 0.45, this.getZ(), 16, 0.4, 0.3, 0.4, 0.05);
	}

	private void spawnShockwaveRing(ServerLevel level, double yOffset, double radius, int points) {
		for (int i = 0; i < points; i++) {
			double a = (Math.PI * 2.0 * i) / points;
			double px = this.getX() + Math.cos(a) * radius;
			double pz = this.getZ() + Math.sin(a) * radius;
			level.sendParticles(BLOOD_DUST, px, this.getY() + yOffset, pz, 1, 0.05, 0.12, 0.05, 0.02);
			level.sendParticles(ParticleTypes.SMOKE, px, this.getY() + yOffset, pz, 1, 0.08, 0.08, 0.08, 0.03);
		}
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
			return false; // Invulnerable during full 4.5s emergence so player experiences every beat!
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

			// Phase 1 (0..17): Tremor & dark blood oozing from hooves
			if (t <= 17 && t % 4 == 0) {
				level.sendParticles(DARK_FLESH, this.getX(), this.getY() + 0.35, this.getZ(), 5, 0.35, 0.15, 0.35, 0.01);
			}

			// Phase 2 (18..38): Tentacles punch out — plunge nearby surroundings into pulsing Darkness (hidden icon/particles!)
			if (t == 18) {
				level.playSound(null, this.blockPosition(), SoundEvents.BONE_BLOCK_BREAK, SoundSource.HOSTILE, 1.7f, 0.45f);
				level.playSound(null, this.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.7f, 0.42f);
				level.sendParticles(BLOOD_DUST, this.getX(), this.getY() + 0.7, this.getZ(), 26, 0.65, 0.45, 0.65, 0.12);
				level.sendParticles(BONE_DUST, this.getX(), this.getY() + 0.7, this.getZ(), 10, 0.55, 0.35, 0.55, 0.08);
				if (getDisguise() == DISGUISE_CHICKEN) {
					level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.6, this.getZ(), 18, 0.55, 0.45, 0.55, 0.11);
				}
				for (ServerPlayer sp : level.players()) {
					if (!sp.isCreative() && !sp.isSpectator() && sp.distanceToSqr(this) <= 18.0 * 18.0) {
						// Darkness keeps things within ~10 blocks crystal clear while turning the world behind pitch black!
						sp.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 130, 0, false, false, false));
					}
				}
			}

			// Phase 3 (38..61): Spine cranes upward to 3 blocks tall!
			if (t > 18 && t <= 61 && t % 3 == 0) {
				double riseH = 0.5 + (t - 18) * 0.055;
				level.sendParticles(BLOOD_DUST, this.getX(), this.getY() + riseH, this.getZ(), 9, 0.5, 0.45, 0.5, 0.05);
				level.sendParticles(DARK_FLESH, this.getX(), this.getY() + riseH * 0.7, this.getZ(), 7, 0.45, 0.35, 0.45, 0.03);
				level.sendParticles(ParticleTypes.ITEM_SLIME, this.getX(), this.getY() + riseH * 0.85, this.getZ(), 4, 0.4, 0.35, 0.4, 0.06);
			}
			if (t == 36 || t == 50) {
				level.playSound(null, this.blockPosition(), SoundEvents.BONE_BLOCK_BREAK, SoundSource.HOSTILE, 1.5f, 0.52f);
			}

			// Phase 4 (62..79): Towering scream at full 3-block height + shockwave ring!
			if (t == 62) {
				level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_TENDRIL_CLICKS, SoundSource.HOSTILE, 2.0f, 0.58f);
				level.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.8, this.getZ(), 24, 0.8, 0.85, 0.8, 0.06);
				level.sendParticles(BLOOD_DUST, this.getX(), this.getY() + 2.35, this.getZ(), 22, 0.65, 0.45, 0.65, 0.14);
				spawnShockwaveRing(level, 1.2, 1.8, 22);
			}
			if (t == 72) {
				spawnShockwaveRing(level, 1.0, 2.7, 26);
			}

			// Phase 5 (82..90): Front tentacles SLAM into the earth -> begin hunting!
			if (t == 82) {
				level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.HOSTILE, 1.7f, 0.55f);
				spawnShockwaveRing(level, 0.18, 2.0, 20);
				level.sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 0.15, this.getZ(), 14, 1.0, 0.1, 1.0, 0.06);
			}
			if (t >= TRANSFORM_DURATION) {
				this.entityData.set(DATA_STAGE, STAGE_MONSTER);
				var spd = this.getAttribute(Attributes.MOVEMENT_SPEED);
				if (spd != null) spd.setBaseValue(0.37);
				this.refreshDimensions();
				LivingEntity target = this.pendingTarget != null && this.pendingTarget.isAlive()
						? this.pendingTarget
						: level.getNearestPlayer(this, 28.0);
				if (target != null && !(target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
					this.setTarget(target);
				}
			}
			return;
		}

		// STAGE_MONSTER: 3-block spider-horror stalking, skittering, lunging!
		int lunge = getLungeTicks();
		if (lunge > 0) this.entityData.set(DATA_LUNGE_TICKS, lunge - 1);
		if (this.lungeCd > 0) this.lungeCd--;

		LivingEntity target = this.getTarget();
		if (target == null || !target.isAlive()) {
			Player near = level.getNearestPlayer(this, 26.0);
			if (near != null && !near.isCreative() && !near.isSpectator()) {
				this.setTarget(near);
				target = near;
			}
		}
		if (target != null && target.isAlive()) {
			double dist = this.distanceTo(target);
			if (dist >= 4.0 && dist <= 11.5 && this.onGround() && this.lungeCd <= 0) {
				this.lungeCd = 62 + level.getRandom().nextInt(30);
				this.entityData.set(DATA_LUNGE_TICKS, 18);
				Vec3 to = target.position().subtract(this.position());
				double h = Math.max(0.1, Math.hypot(to.x, to.z));
				this.setDeltaMovement(to.x / h * 0.96, 0.50, to.z / h * 0.96);
				level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_TENDRIL_CLICKS, SoundSource.HOSTILE, 1.8f, 0.58f);
				level.playSound(null, this.blockPosition(), ModSounds.MIMIC_LUNGE, SoundSource.HOSTILE, 2.0f, 0.96f + level.getRandom().nextFloat() * 0.10f);
			}
		}
		if (this.tickCount % 40 == 0 && level.getRandom().nextFloat() < 0.6f) {
			level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_TENDRIL_CLICKS, SoundSource.HOSTILE, 1.2f, 0.50f);
		}
		// Faint eerie dripping blood under the towering monster
		if (this.tickCount % 6 == 0) {
			level.sendParticles(DARK_FLESH, this.getX(), this.getY() + 1.5, this.getZ(), 1, 0.35, 0.5, 0.35, 0.01);
		}
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel sl) {
			this.spawnAtLocation(sl, new ItemStack(Items.ROTTEN_FLESH, 2 + sl.getRandom().nextInt(3)));
			this.spawnAtLocation(sl, new ItemStack(ModItems.MOB_LIMB, 2 + sl.getRandom().nextInt(2)));
			this.spawnAtLocation(sl, new ItemStack(Items.SLIME_BALL, 2 + sl.getRandom().nextInt(2)));
			if (getDisguise() == DISGUISE_CHICKEN) {
				this.spawnAtLocation(sl, new ItemStack(Items.FEATHER, 3 + sl.getRandom().nextInt(3)));
			} else {
				this.spawnAtLocation(sl, new ItemStack(Items.PORKCHOP, 2 + sl.getRandom().nextInt(2)));
			}
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("Disguise", getDisguise());
		output.putInt("Stage", getStage());
		output.putInt("TransformTicks", getTransformTicks());
		output.putInt("EmergeStyle", getEmergeStyle());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.entityData.set(DATA_DISGUISE, input.getIntOr("Disguise", DISGUISE_PIG));
		int st = input.getIntOr("Stage", STAGE_DISGUISED);
		this.entityData.set(DATA_STAGE, st);
		this.entityData.set(DATA_TRANSFORM_TICKS, input.getIntOr("TransformTicks", 0));
		this.entityData.set(DATA_EMERGE_STYLE, input.getIntOr("EmergeStyle", STYLE_SPINE_PULL));
		if (st == STAGE_MONSTER) {
			var spd = this.getAttribute(Attributes.MOVEMENT_SPEED);
			if (spd != null) spd.setBaseValue(0.37);
		}
		this.refreshDimensions();
	}
}
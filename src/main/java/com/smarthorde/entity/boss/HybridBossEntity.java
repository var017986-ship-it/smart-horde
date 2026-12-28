package com.smarthorde.entity.boss;

import com.smarthorde.entity.SymbioteEntity;
import com.smarthorde.entity.SymbioteLimbEntity;
import com.smarthorde.registry.ModItems;
import com.smarthorde.registry.ModSounds;
import com.smarthorde.system.SymbioteHostManager;
import com.smarthorde.system.SymbioteSpecies;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Boss: Hybrid — Fusion of Four (Гибрид — Слияние Четырёх: Riot + Lasher + Phage + Agony).
 * - 450 HP, 1.2 x 2.85 silhouette.
 * - Phase 1 (HP > 50%): heavy Riot Shield cocoon pulse + Phage serrated saw lunge slashes!
 * - Phase 2 (HP <= 50%): unfolds colossal burgundy bat-membranes, glides/leaps, fires Agony acid globs
 *   AND whips all enemies in a 7-block radius with Lasher tentacles!
 */
public class HybridBossEntity extends Monster {
	private static final EntityDataAccessor<Boolean> DATA_PHASE2 =
			SynchedEntityData.defineId(HybridBossEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_GLIDING =
			SynchedEntityData.defineId(HybridBossEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_LASH_TICK =
			SynchedEntityData.defineId(HybridBossEntity.class, EntityDataSerializers.INT);

	private static final DustParticleOptions HYBRID_DUST =
			new DustParticleOptions(SymbioteSpecies.colorHex(SymbioteSpecies.VAR_HYBRID), 2.1f);
	private static final DustParticleOptions LASHER_DUST =
			new DustParticleOptions(SymbioteSpecies.colorHex(SymbioteSpecies.VAR_GREEN), 1.65f);
	private static final DustParticleOptions AGONY_DUST =
			new DustParticleOptions(SymbioteSpecies.colorHex(SymbioteSpecies.VAR_PURPLE), 1.75f);

	private final ServerBossEvent bossEvent = new ServerBossEvent(
			this.getUUID(),
			Component.literal("§5§lГИБРИД — Слияние Четырёх (4-в-1)"),
			BossEvent.BossBarColor.PURPLE,
			BossEvent.BossBarOverlay.NOTCHED_10
	);

	private int shieldCd = 80;
	private int sawCd = 55;
	private int acidCd = 70;
	private int lashCd = 95;
	private int glideLeapCd = 85;
	private int phase2TransitionDone = 0;

	public HybridBossEntity(EntityType<? extends HybridBossEntity> type, Level level) {
		super(type, level);
		this.xpReward = 380;
		this.bossEvent.setDarkenScreen(false);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 450.0)
				.add(Attributes.ARMOR, 14.0)
				.add(Attributes.ARMOR_TOUGHNESS, 6.0)
				.add(Attributes.ATTACK_DAMAGE, 16.0)
				.add(Attributes.MOVEMENT_SPEED, 0.33)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.80)
				.add(Attributes.FOLLOW_RANGE, 48.0)
				.add(Attributes.STEP_HEIGHT, 1.6);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_PHASE2, false);
		builder.define(DATA_GLIDING, false);
		builder.define(DATA_LASH_TICK, 0);
	}

	public boolean isPhase2() {
		return this.entityData.get(DATA_PHASE2);
	}

	public boolean isGliding() {
		return this.entityData.get(DATA_GLIDING);
	}

	public int getLashTick() {
		return this.entityData.get(DATA_LASH_TICK);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.28, true));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.85));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 24.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
		return false;
	}

	@Override
	public void startSeenByPlayer(ServerPlayer player) {
		super.startSeenByPlayer(player);
		this.bossEvent.addPlayer(player);
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		this.bossEvent.removePlayer(player);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.is(DamageTypeTags.IS_PROJECTILE)) {
			level.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY() + 1.5, this.getZ(), 5, 0.4, 0.5, 0.4, 0.08);
			return false;
		}
		if (source.is(DamageTypeTags.WITCH_RESISTANT_TO)) {
			return false;
		}
		if (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_EXPLOSION)) {
			amount *= 1.2f;
			level.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.5, this.getZ(), 8, 0.4, 0.6, 0.4, 0.06);
		}
		if (SymbioteLimbEntity.isCocoonProtected(this.getUUID())) {
			amount *= 0.45f;
			level.sendParticles(HYBRID_DUST, this.getX(), this.getY() + 1.4, this.getZ(), 8, 0.6, 0.6, 0.6, 0.08);
		}
		return super.hurtServer(level, source, amount);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel sl) || !this.isAlive()) {
			return;
		}

		this.bossEvent.setProgress(Mth.clamp(this.getHealth() / this.getMaxHealth(), 0.0f, 1.0f));
		this.removeEffect(MobEffects.POISON);
		this.removeEffect(MobEffects.WITHER);

		int lt = getLashTick();
		if (lt > 0) this.entityData.set(DATA_LASH_TICK, lt - 1);

		if (this.shieldCd > 0) this.shieldCd--;
		if (this.sawCd > 0) this.sawCd--;
		if (this.acidCd > 0) this.acidCd--;
		if (this.lashCd > 0) this.lashCd--;
		if (this.glideLeapCd > 0) this.glideLeapCd--;

		// Phase 2 transition at <= 50% HP
		if (!isPhase2() && this.getHealth() <= this.getMaxHealth() * 0.5f) {
			enterPhase2(sl);
		}

		// Smooth bat-membrane gliding in Phase 2
		boolean airborne = !this.onGround() && !this.isInWater();
		this.entityData.set(DATA_GLIDING, isPhase2() && airborne);
		if (isPhase2() && airborne) {
			Vec3 dm = this.getDeltaMovement();
			if (dm.y < -0.14) {
				LivingEntity tgt = this.getTarget();
				double vx = dm.x * 1.04;
				double vz = dm.z * 1.04;
				if (tgt != null && tgt.isAlive()) {
					Vec3 to = tgt.position().subtract(this.position());
					double h = Math.hypot(to.x, to.z);
					if (h > 1.0) {
						vx = Mth.lerp(0.14, vx, (to.x / h) * 0.52);
						vz = Mth.lerp(0.14, vz, (to.z / h) * 0.52);
					}
				}
				this.setDeltaMovement(vx, -0.14, vz);
				this.fallDistance = 0.0f;
			}
			if (this.tickCount % 3 == 0) {
				sl.sendParticles(HYBRID_DUST, this.getX(), this.getY() + 1.4, this.getZ(), 4, 0.9, 0.3, 0.9, 0.04);
			}
		}

		LivingEntity target = this.getTarget();
		if (target == null || !target.isAlive()
				|| (target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
			return;
		}

		double dist = this.distanceTo(target);
		Vec3 flatTo = target.position().subtract(this.position());
		Vec3 flatDir = new Vec3(flatTo.x, 0.0, flatTo.z);
		if (flatDir.lengthSqr() > 1.0E-4) {
			flatDir = flatDir.normalize();
		} else {
			flatDir = Vec3.directionFromRotation(0.0f, this.getYRot());
		}

		// Heavy Riot Shield pulse (both phases, slightly longer CD in Phase 2)
		if (this.shieldCd <= 0 && !SymbioteLimbEntity.isCocoonProtected(this.getUUID())) {
			this.shieldCd = isPhase2() ? 240 : 180;
			SymbioteLimbEntity.spawn(sl, this, SymbioteSpecies.VAR_RED, SymbioteLimbEntity.KIND_ARMOR_COCOON,
					this.position().add(0.0, 1.2, 0.0), null, 65, 1.32f);
			sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 1.4f, 0.9f);
			sl.sendParticles(HYBRID_DUST, this.getX(), this.getY() + 1.4, this.getZ(), 24, 1.1, 1.1, 1.1, 0.14);
		}

		// Phage Serrated Saws lunge slash!
		if (this.sawCd <= 0 && dist <= 13.0) {
			this.sawCd = isPhase2() ? 82 : 68;
			this.setDeltaMovement(flatDir.x * 1.12, 0.34, flatDir.z * 1.12);
			SymbioteLimbEntity.spawn(sl, this, SymbioteSpecies.VAR_RED, SymbioteLimbEntity.KIND_CARNAGE_AXES,
					target.getEyePosition(), target, 28, 1.38f);
			sl.playSound(null, this.blockPosition(), ModSounds.MIMIC_LUNGE, SoundSource.HOSTILE, 1.7f, 0.72f);
			sl.sendParticles(HYBRID_DUST, this.getX(), this.getY() + 1.4, this.getZ(), 18, 0.7, 0.7, 0.7, 0.16);
			if (dist <= 4.8) {
				target.hurtServer(sl, sl.damageSources().mobAttack(this), 14.0f);
				target.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1));
			}
		}

		// Phase 2 exclusive: glide leaps, Agony acid globs & 7-block Lasher multi-lash!
		if (isPhase2()) {
			if (this.glideLeapCd <= 0 && this.onGround() && dist > 3.5 && dist <= 22.0) {
				this.glideLeapCd = 95;
				Vec3 leap = new Vec3(flatDir.x * 0.88, 0.92, flatDir.z * 0.88);
				this.setDeltaMovement(leap);
				sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.HOSTILE, 1.6f, 0.78f);
				sl.sendParticles(HYBRID_DUST, this.getX(), this.getY() + 1.0, this.getZ(), 22, 1.1, 0.5, 1.1, 0.14);
			}

			if (this.acidCd <= 0 && dist <= 26.0 && this.hasLineOfSight(target)) {
				this.acidCd = 85;
				SymbioteLimbEntity.spawn(sl, this, SymbioteSpecies.VAR_PURPLE, SymbioteLimbEntity.KIND_TOXIN_CANNON,
						target.getBoundingBox().getCenter(), target, 24, 1.25f);
				sl.sendParticles(AGONY_DUST, this.getX(), this.getY() + 1.7, this.getZ(), 16, 0.6, 0.5, 0.6, 0.12);
			}

			if (this.lashCd <= 0 && dist <= 7.8) {
				this.lashCd = 100;
				triggerLasherMultiWhip(sl);
			}
		}
	}

	private void enterPhase2(ServerLevel sl) {
		this.entityData.set(DATA_PHASE2, true);
		this.phase2TransitionDone = 1;
		this.setDeltaMovement(0.0, 0.78, 0.0);
		this.acidCd = 30;
		this.lashCd = 45;
		this.glideLeapCd = 55;
		sl.playSound(null, this.blockPosition(), ModSounds.SYMBIOTE_BOSS_ROAR, SoundSource.HOSTILE, 2.4f, 0.95f);
		sl.playSound(null, this.blockPosition(), ModSounds.WAR_HORN, SoundSource.HOSTILE, 1.8f, 0.72f);
		sl.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.HOSTILE, 2.0f, 0.65f);
		sl.sendParticles(HYBRID_DUST, this.getX(), this.getY() + 1.5, this.getZ(), 64, 1.6, 1.2, 1.6, 0.25);
		sl.sendParticles(AGONY_DUST, this.getX(), this.getY() + 1.5, this.getZ(), 28, 1.2, 1.0, 1.2, 0.18);
		for (ServerPlayer sp : sl.players()) {
			if (sp.distanceToSqr(this) <= 56.0 * 56.0) {
				sp.sendSystemMessage(Component.literal("§5§l[ГИБРИД] §dМембраны раскрыты — ярость Бунта, Лэшера, Фэйджа и Агонии!"));
			}
		}
	}

	private void triggerLasherMultiWhip(ServerLevel sl) {
		this.entityData.set(DATA_LASH_TICK, 18);
		double radius = 7.0;
		Vec3 center = this.position().add(0.0, 1.4, 0.0);
		sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 2.0f, 0.58f);
		sl.playSound(null, this.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.8f, 0.52f);

		for (int i = 0; i < 12; i++) {
			double a = (Math.PI * 2.0 * i) / 12.0;
			for (double r = 1.2; r <= radius; r += 0.9) {
				sl.sendParticles(i % 2 == 0 ? LASHER_DUST : HYBRID_DUST,
						center.x + Math.cos(a) * r,
						center.y + Math.sin(r * 0.7) * 0.4,
						center.z + Math.sin(a) * r,
						1, 0.06, 0.06, 0.06, 0.02);
			}
		}

		for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(radius, 3.5, radius), LivingEntity::isAlive)) {
			if (hit == this || hit instanceof SymbioteEntity || SymbioteHostManager.getHostVariant(hit) >= 0) continue;
			if (hit instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
			if (hit.distanceToSqr(this) > (radius + hit.getBbWidth() * 0.5) * (radius + hit.getBbWidth() * 0.5)) continue;

			hit.hurtServer(sl, sl.damageSources().mobAttack(this), 12.0f);
			hit.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));
			hit.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 70, 1));
			Vec3 push = hit.position().subtract(this.position());
			Vec3 dir = new Vec3(push.x, 0.0, push.z);
			if (dir.lengthSqr() > 1.0E-4) dir = dir.normalize();
			Vec3 kb = new Vec3(dir.x * 0.95, 0.42, dir.z * 0.95);
			hit.setDeltaMovement(kb);
			if (hit instanceof ServerPlayer sp) {
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), kb));
			}
		}
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean ok = super.doHurtTarget(level, target);
		if (ok && target instanceof LivingEntity le) {
			le.addEffect(new MobEffectInstance(MobEffects.POISON, 90, 1));
			le.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0));
			level.sendParticles(HYBRID_DUST, le.getX(), le.getY() + 1.0, le.getZ(), 12, 0.35, 0.4, 0.35, 0.08);
		}
		return ok;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		this.bossEvent.removeAllPlayers();
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.WITHER_DEATH, SoundSource.HOSTILE, 2.0f, 0.78f);
			sl.sendParticles(HYBRID_DUST, this.getX(), this.getY() + 1.4, this.getZ(), 64, 1.4, 1.2, 1.4, 0.25);
			this.spawnAtLocation(sl, new ItemStack(ModItems.HYBRID_HEART, 1));
			this.spawnAtLocation(sl, new ItemStack(ModItems.SPORE_HYBRID, 1));
			this.spawnAtLocation(sl, new ItemStack(Items.NETHERITE_SCRAP, 2));
			this.spawnAtLocation(sl, new ItemStack(Items.DIAMOND, 3));
		}
	}

	@Override
	public void remove(Entity.RemovalReason reason) {
		super.remove(reason);
		this.bossEvent.removeAllPlayers();
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putBoolean("Phase2", isPhase2());
		output.putInt("Phase2Done", this.phase2TransitionDone);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		if (input.getBooleanOr("Phase2", false)) {
			this.entityData.set(DATA_PHASE2, true);
		}
		this.phase2TransitionDone = input.getIntOr("Phase2Done", 0);
	}
}

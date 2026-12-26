package com.smarthorde.entity.meme;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Spartan Villager (Житель-Спартанец):
 * - 100 HP elite PvP warrior spawning with 10% chance when any Villager dies!
 * - Wields a real Shield (offhand) + switches dynamically between Iron Spear (mid-range lunges)
 *   and Mace (close-range shield-breaking slam!).
 * - Blocks frontal attacks & arrows with shield, strafes tactically, and counters aggressively.
 * - Can be appeased with Emeralds (5) / Emerald Block / Golden Apple to guard the village.
 */
public class SpartanVillagerEntity extends Monster {
	private static final EntityDataAccessor<Boolean> DATA_APPEASED =
			SynchedEntityData.defineId(SpartanVillagerEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_USING_MACE =
			SynchedEntityData.defineId(SpartanVillagerEntity.class, EntityDataSerializers.BOOLEAN);

	private int blockTicks = 0;
	private int dashCd = 0;
	private int attackCd = 0;
	private int strafeDir = 1;
	private int strafeTimer = 0;
	private int appeasePoints = 0;
	private int idleHostileTicks = 0;
	private UUID trackedPlayerId = null;

	public SpartanVillagerEntity(EntityType<? extends SpartanVillagerEntity> type, Level level) {
		super(type, level);
		this.xpReward = 65;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 100.0)
				.add(Attributes.MOVEMENT_SPEED, 0.34)
				.add(Attributes.ATTACK_DAMAGE, 9.0)
				.add(Attributes.ARMOR, 12.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.75)
				.add(Attributes.STEP_HEIGHT, 1.1)
				.add(Attributes.FOLLOW_RANGE, 48.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_APPEASED, true);
		builder.define(DATA_USING_MACE, false);
	}

	public boolean isAppeased() {
		return this.entityData.get(DATA_APPEASED);
	}

	public void setAppeased(boolean appeased) {
		this.entityData.set(DATA_APPEASED, appeased);
		if (appeased) {
			this.appeasePoints = 5;
		}
	}

	private void equipWeapon(boolean useMace) {
		if (this.entityData.get(DATA_USING_MACE) == useMace && !this.getMainHandItem().isEmpty()) {
			return;
		}
		this.entityData.set(DATA_USING_MACE, useMace);
		this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(useMace ? Items.MACE : Items.IRON_SPEAR));
		this.setDropChance(EquipmentSlot.MAINHAND, 0.0f);
		this.setDropChance(EquipmentSlot.OFFHAND, 0.0f);
	}

	@Override
	public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, SpawnGroupData spawnData) {
		SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
		this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SPEAR));
		this.setDropChance(EquipmentSlot.MAINHAND, 0.0f);
		this.setDropChance(EquipmentSlot.OFFHAND, 0.0f);
		return data;
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.18, true));
		this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.85));
		this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 16.0f));
		this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
				(living, lvl) -> !isAppeased()));
		this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, net.minecraft.world.entity.Mob.class, 4, false, false,
				(living, lvl) -> isAppeased() && living instanceof Enemy
						&& !(living instanceof VillageGuardEntity)
						&& !(living instanceof SpartanVillagerEntity)
						&& !(living instanceof BuffVillagerEntity)
						&& !(living instanceof com.smarthorde.entity.TurretDroneEntity)));
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		ItemStack held = player.getItemInHand(hand);
		int value = 0;
		if (held.is(Items.EMERALD_BLOCK) || held.is(Items.ENCHANTED_GOLDEN_APPLE)) {
			value = 5;
		} else if (held.is(Items.GOLDEN_APPLE)) {
			value = 3;
		} else if (held.is(Items.EMERALD)) {
			value = 1;
		}
		if (value <= 0 || isAppeased()) {
			return super.mobInteract(player, hand);
		}
		if (this.level() instanceof ServerLevel level) {
			if (!player.isCreative()) {
				held.shrink(1);
			}
			this.appeasePoints += value;
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.getX(), this.getY() + 1.8, this.getZ(), 8, 0.5, 0.5, 0.5, 0.04);
			level.playSound(null, this.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.4f, 1.0f);
			if (this.appeasePoints >= 5) {
				this.entityData.set(DATA_APPEASED, true);
				this.setTarget(null);
				this.stopUsingItem();
				this.blockTicks = 0;
				level.sendParticles(ParticleTypes.HEART, this.getX(), this.getY() + 2.1, this.getZ(), 12, 0.6, 0.5, 0.6, 0.04);
				level.playSound(null, this.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 1.3f, 1.0f);
			}
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public void setTarget(LivingEntity target) {
		if (isAppeased() && target instanceof Player) {
			return;
		}
		super.setTarget(target);
		if (target instanceof Player p && !isAppeased()) {
			this.trackedPlayerId = p.getUUID();
		}
	}

	public void calmDownAfterPlayerDeath(ServerLevel level, UUID deadPlayerId) {
		if (isAppeased()) return;
		boolean match = this.trackedPlayerId == null
				|| this.trackedPlayerId.equals(deadPlayerId)
				|| (this.getTarget() != null && this.getTarget().getUUID().equals(deadPlayerId));
		if (!match) return;
		this.entityData.set(DATA_APPEASED, true);
		this.appeasePoints = 0;
		this.trackedPlayerId = null;
		this.setTarget(null);
		this.stopUsingItem();
		this.blockTicks = 0;
	}

	public void provoke(ServerLevel level, Player player) {
		if (player.isCreative() || player.isSpectator()) return;
		this.entityData.set(DATA_APPEASED, false);
		this.appeasePoints = 0;
		this.setTarget(player);
		level.playSound(null, this.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.HOSTILE, 1.8f, 0.72f);
		level.sendParticles(ParticleTypes.ANGRY_VILLAGER, this.getX(), this.getY() + 2.0, this.getZ(), 8, 0.5, 0.4, 0.5, 0.04);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level) || !this.isAlive() || this.isNoAi()) {
			return;
		}
		if (this.getOffhandItem().isEmpty()) {
			this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		}
		if (this.dashCd > 0) this.dashCd--;
		if (this.attackCd > 0) this.attackCd--;
		if (this.blockTicks > 0) {
			this.blockTicks--;
			if (this.blockTicks == 0) {
				this.stopUsingItem();
			}
		}

		LivingEntity target = this.getTarget();
		if (isAppeased()) {
			if (target instanceof Player) {
				this.setTarget(null);
				target = null;
			}
			if ((target == null || !target.isAlive()) && this.tickCount % 12 == 0) {
				net.minecraft.world.entity.Mob nearestMob = findNearestMonster(level);
				if (nearestMob != null) {
					this.setTarget(nearestMob);
					target = nearestMob;
				}
			}
		} else {
			if (target == null || !target.isAlive() || (target instanceof Player p && (p.isCreative() || p.isSpectator())) || this.distanceTo(target) > 72.0) {
				if (++this.idleHostileTicks >= 160) {
					this.entityData.set(DATA_APPEASED, true);
					this.trackedPlayerId = null;
					this.idleHostileTicks = 0;
					this.setTarget(null);
					this.stopUsingItem();
					return;
				}
			} else {
				this.idleHostileTicks = 0;
			}
		}

		if (target == null || !target.isAlive()
				|| (target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
			if (this.isUsingItem()) {
				this.stopUsingItem();
			}
			return;
		}

		double dist = this.distanceTo(target);
		boolean targetBlocking = target.isUsingItem() && target.getUseItem().is(Items.SHIELD);
		// Adaptive weapon switch: MACE up close or vs shields; SPEAR at mid-range!
		boolean wantMace = dist < 3.8 || targetBlocking;
		equipWeapon(wantMace);

		// Tactical PvP strafe so players can't easily walk behind him or spam-crit
		if (--this.strafeTimer <= 0) {
			this.strafeTimer = 18 + level.getRandom().nextInt(22);
			this.strafeDir = level.getRandom().nextBoolean() ? 1 : -1;
		}
		if (dist < 10.0) {
			this.getMoveControl().strafe(dist < 3.2 ? 0.15f : 0.45f, this.strafeDir * 0.65f);
		}

		// Periodically raise shield when approaching or after striking
		if (this.blockTicks <= 0 && dist > 2.6 && dist < 16.0 && this.attackCd > 6 && this.tickCount % 22 == 0) {
			raiseShield(20 + level.getRandom().nextInt(14));
		}

		Vec3 to = target.position().subtract(this.position());
		double horiz = Math.max(0.1, Math.hypot(to.x, to.z));

		// Mid-range SPEAR lunge dash (4.0..10.5 blocks)
		if (!wantMace && this.dashCd <= 0 && dist >= 4.0 && dist <= 10.5 && this.onGround()) {
			this.dashCd = 55;
			this.stopUsingItem();
			this.blockTicks = 0;
			this.setDeltaMovement(to.x / horiz * 0.92, 0.34, to.z / horiz * 0.92);
			level.playSound(null, this.blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.HOSTILE, 1.4f, 1.15f);
			level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.4, this.getZ(), 10, 0.35, 0.2, 0.35, 0.08);
		}

		// Long-reach SPEAR thrust!
		if (!wantMace && this.attackCd <= 0 && dist <= 4.4) {
			this.attackCd = 18;
			this.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
			target.hurtServer(level, level.damageSources().mobAttack(this), 10.0f);
			Vec3 knock = new Vec3(to.x / horiz * 0.65, 0.25, to.z / horiz * 0.65);
			target.push(knock.x, knock.y, knock.z);
			if (target instanceof ServerPlayer sp) {
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), target.getDeltaMovement()));
			}
			level.playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.4f, 1.2f);
			level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + 1.0, target.getZ(), 8, 0.3, 0.3, 0.3, 0.12);
			raiseShield(14);
			return;
		}

		// Close-range / anti-shield MACE jump slam!
		if (wantMace && this.attackCd <= 0 && dist <= 3.6) {
			this.attackCd = 28;
			this.stopUsingItem();
			this.blockTicks = 0;
			this.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
			if (this.onGround()) {
				this.setDeltaMovement(this.getDeltaMovement().x, 0.44, this.getDeltaMovement().z);
			}
			float dmg = targetBlocking ? 13.0f : 15.0f;
			if (target instanceof Player tp && targetBlocking) {
				// Break the opponent's shield for 5 full seconds!
				tp.stopUsingItem();
				tp.getCooldowns().addCooldown(Items.SHIELD.getDefaultInstance(), 100);
				level.playSound(null, tp.blockPosition(), SoundEvents.SHIELD_BREAK.value(), SoundSource.HOSTILE, 1.8f, 0.9f);
				level.sendParticles(ParticleTypes.CRIT, tp.getX(), tp.getY() + 1.2, tp.getZ(), 16, 0.4, 0.4, 0.4, 0.2);
			}
			target.hurtServer(level, level.damageSources().mobAttack(this), dmg);
			target.push(to.x / horiz * 0.85, 0.42, to.z / horiz * 0.85);
			if (target instanceof ServerPlayer sp) {
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), target.getDeltaMovement()));
			}
			level.playSound(null, target.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.HOSTILE, 1.7f, 0.92f);
			level.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, target.getX(), target.getY() + 0.5, target.getZ(), 2, 0.4, 0.2, 0.4, 0.0);
			raiseShield(16);
		}
	}

	private net.minecraft.world.entity.Mob findNearestMonster(ServerLevel level) {
		net.minecraft.world.entity.Mob best = null;
		double bestDist = Double.MAX_VALUE;
		for (net.minecraft.world.entity.Mob m : level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
				this.getBoundingBox().inflate(32.0, 16.0, 32.0),
				e -> e.isAlive() && e instanceof Enemy
						&& !com.smarthorde.system.AllyHelper.isVillageDefender(e)
						&& !(e instanceof com.smarthorde.entity.TurretDroneEntity))) {
			double d = this.distanceToSqr(m);
			if (d < bestDist) {
				bestDist = d;
				best = m;
			}
		}
		return best;
	}

	private void raiseShield(int ticks) {
		this.blockTicks = ticks;
		if (!this.isUsingItem()) {
			this.startUsingItem(InteractionHand.OFF_HAND);
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		// Perfect shield parry against frontal melee hits and projectiles!
		Entity direct = source.getDirectEntity();
		Entity attacker = source.getEntity();
		boolean frontal = false;
		Entity from = direct != null ? direct : attacker;
		if (from != null) {
			Vec3 look = this.getLookAngle();
			Vec3 flatLook = new Vec3(look.x, 0.0, look.z).normalize();
			Vec3 toAtt = from.position().subtract(this.position());
			Vec3 flatTo = new Vec3(toAtt.x, 0.0, toAtt.z);
			if (flatTo.lengthSqr() > 0.001 && flatLook.dot(flatTo.normalize()) > 0.2) {
				frontal = true;
			}
		}

		boolean blockedByReflex = frontal && (this.blockTicks > 0 || (direct instanceof Projectile && level.getRandom().nextFloat() < 0.75f));
		if (blockedByReflex && !(attacker instanceof Player p && p.getMainHandItem().is(Items.MACE))) {
			raiseShield(14);
			level.playSound(null, this.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.HOSTILE, 1.6f, 1.05f);
			level.sendParticles(ParticleTypes.CRIT, this.getX() + this.getLookAngle().x * 0.6, this.getY() + 1.2, this.getZ() + this.getLookAngle().z * 0.6, 8, 0.2, 0.2, 0.2, 0.12);
			return false;
		}
		if (attacker instanceof Player p && !p.isCreative() && !p.isSpectator() && isAppeased()) {
			provoke(level, p);
		}
		return super.hurtServer(level, source, amount);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putBoolean("Appeased", isAppeased());
		output.putInt("AppeasePoints", this.appeasePoints);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.entityData.set(DATA_APPEASED, input.getBooleanOr("Appeased", true));
		this.appeasePoints = input.getIntOr("AppeasePoints", isAppeased() ? 5 : 0);
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel level) {
			this.spawnAtLocation(level, new ItemStack(Items.EMERALD, 2 + level.getRandom().nextInt(4)));
			if (level.getRandom().nextFloat() < 0.35f) {
				this.spawnAtLocation(level, new ItemStack(Items.IRON_SPEAR));
			}
			if (level.getRandom().nextFloat() < 0.25f) {
				this.spawnAtLocation(level, new ItemStack(Items.MACE));
			}
			if (level.getRandom().nextFloat() < 0.30f) {
				this.spawnAtLocation(level, new ItemStack(Items.SHIELD));
			}
		}
	}
}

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
import net.minecraft.world.damagesource.DamageSource;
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
import net.minecraft.world.entity.projectile.arrow.Arrow;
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
 * Village Garrison Soldier (Воин-Житель):
 * - Two combat roles via DATA_ARCHER:
 *   * Spearman (false, 38 HP): Iron Spear + Shield, sprint charge & long-reach poke.
 *   * Archer (true, 28 HP): Bow/Crossbow, rapid accurate volley from walls & watchtowers.
 * - Calm defenders by default; ALL nearby guards immediately swarm any player who attacks a Villager!
 */
public class VillageGuardEntity extends Monster {
	private static final EntityDataAccessor<Boolean> DATA_ARCHER =
			SynchedEntityData.defineId(VillageGuardEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_APPEASED =
			SynchedEntityData.defineId(VillageGuardEntity.class, EntityDataSerializers.BOOLEAN);

	private int actionCd = 0;
	private int idleHostileTicks = 0;
	private UUID trackedPlayerId = null;

	public VillageGuardEntity(EntityType<? extends VillageGuardEntity> type, Level level) {
		super(type, level);
		this.xpReward = 12;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 36.0)
				.add(Attributes.MOVEMENT_SPEED, 0.33)
				.add(Attributes.ATTACK_DAMAGE, 6.5)
				.add(Attributes.ARMOR, 6.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.25)
				.add(Attributes.STEP_HEIGHT, 1.1)
				.add(Attributes.FOLLOW_RANGE, 44.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ARCHER, false);
		builder.define(DATA_APPEASED, true);
	}

	public boolean isArcher() {
		return this.entityData.get(DATA_ARCHER);
	}

	public void setArcher(boolean archer) {
		this.entityData.set(DATA_ARCHER, archer);
		if (archer) {
			this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(this.getRandom().nextBoolean() ? Items.BOW : Items.CROSSBOW));
			this.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
			var hp = this.getAttribute(Attributes.MAX_HEALTH);
			if (hp != null) { hp.setBaseValue(28.0); this.setHealth(28.0f); }
		} else {
			this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SPEAR));
			this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
			var hp = this.getAttribute(Attributes.MAX_HEALTH);
			if (hp != null) { hp.setBaseValue(38.0); this.setHealth(38.0f); }
		}
		this.setDropChance(EquipmentSlot.MAINHAND, 0.08f);
		this.setDropChance(EquipmentSlot.OFFHAND, 0.08f);
	}

	public boolean isAppeased() {
		return this.entityData.get(DATA_APPEASED);
	}

	public void setAppeased(boolean appeased) {
		this.entityData.set(DATA_APPEASED, appeased);
	}

	@Override
	public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, SpawnGroupData spawnData) {
		SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
		setArcher(isArcher());
		return data;
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
		this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
		this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 12.0f));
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
	public void setTarget(LivingEntity target) {
		if (isAppeased() && target instanceof Player) {
			return;
		}
		super.setTarget(target);
	}

	public void provoke(Player player) {
		if (player.isCreative() || player.isSpectator()) return;
		this.entityData.set(DATA_APPEASED, false);
		this.trackedPlayerId = player.getUUID();
		this.idleHostileTicks = 0;
		this.setTarget(player);
	}

	public void calmDownAfterPlayerDeath(UUID deadPlayerId) {
		if (isAppeased()) return;
		if (this.trackedPlayerId == null || this.trackedPlayerId.equals(deadPlayerId)
				|| (this.getTarget() != null && this.getTarget().getUUID().equals(deadPlayerId))) {
			this.entityData.set(DATA_APPEASED, true);
			this.trackedPlayerId = null;
			this.setTarget(null);
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level) || !this.isAlive() || this.isNoAi()) {
			return;
		}
		if (this.actionCd > 0) this.actionCd--;
		LivingEntity target = this.getTarget();

		// Calm Village Guards NEVER attack Players — and actively scan 32 blocks for ANY hostile monster!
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
			// If provoked player died, disconnected, or escaped far (>72 blocks), return to calm patrol!
			if (target == null || !target.isAlive() || (target instanceof Player p && (p.isCreative() || p.isSpectator())) || this.distanceTo(target) > 72.0) {
				if (++this.idleHostileTicks >= 160) {
					this.entityData.set(DATA_APPEASED, true);
					this.trackedPlayerId = null;
					this.idleHostileTicks = 0;
					this.setTarget(null);
					return;
				}
			} else {
				this.idleHostileTicks = 0;
			}
		}

		if (target == null || !target.isAlive()
				|| (target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
			return;
		}

		double dist = this.distanceTo(target);
		if (isArcher()) {
			// Archers kite slightly back if too close & shoot crisp arrows!
			if (dist < 6.0) {
				this.getMoveControl().strafe(-0.55f, (this.getId() % 2 == 0 ? 0.35f : -0.35f));
			} else if (dist < 28.0) {
				this.getNavigation().stop();
			}
			this.getLookControl().setLookAt(target, 30.0f, 30.0f);
			if (this.actionCd <= 0 && dist <= 32.0 && this.hasLineOfSight(target)) {
				this.actionCd = 24; // rapid ~1.2s volley!
				Arrow arrow = new Arrow(level, this, new ItemStack(Items.ARROW), this.getMainHandItem());
				Vec3 to = target.getEyePosition().subtract(this.getEyePosition());
				double h = Math.hypot(to.x, to.z);
				arrow.shoot(to.x, to.y + h * 0.14, to.z, 1.95f, 1.6f);
				arrow.setBaseDamage(4.0);
				level.addFreshEntity(arrow);
				level.playSound(null, this.blockPosition(), SoundEvents.ARROW_SHOOT, SoundSource.HOSTILE, 1.1f, 1.0f + level.getRandom().nextFloat() * 0.2f);
			}
		} else {
			// Spearmen: long-reach poke & shield spark!
			if (this.actionCd <= 0 && dist <= 3.8) {
				this.actionCd = 19;
				this.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
				target.hurtServer(level, level.damageSources().mobAttack(this), 6.5f);
				Vec3 to = target.position().subtract(this.position());
				double h = Math.max(0.1, Math.hypot(to.x, to.z));
				target.push(to.x / h * 0.45, 0.2, to.z / h * 0.45);
				if (target instanceof ServerPlayer sp) {
					sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), target.getDeltaMovement()));
				}
				level.playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.9f, 1.25f);
			}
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

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (!isArcher() && source.getDirectEntity() != null && level.getRandom().nextFloat() < 0.35f) {
			level.playSound(null, this.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.HOSTILE, 1.0f, 1.15f);
			level.sendParticles(ParticleTypes.CRIT, this.getX(), this.getY() + 1.2, this.getZ(), 4, 0.2, 0.2, 0.2, 0.08);
			return false;
		}
		if (source.getEntity() instanceof Player p && !p.isCreative() && !p.isSpectator() && isAppeased()) {
			provoke(p);
		}
		return super.hurtServer(level, source, amount);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putBoolean("Archer", isArcher());
		output.putBoolean("Appeased", isAppeased());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		setArcher(input.getBooleanOr("Archer", false));
		this.entityData.set(DATA_APPEASED, input.getBooleanOr("Appeased", true));
	}
}

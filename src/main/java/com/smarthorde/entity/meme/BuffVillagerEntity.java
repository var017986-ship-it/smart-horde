package com.smarthorde.entity.meme;

import com.smarthorde.entity.projectile.VillagerMissileEntity;
import com.smarthorde.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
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
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Ridiculously jacked bodybuilding Villager mutant ("LIGHT WEIGHT BABY!").
 * Features:
 * 1. 50% chance to awaken when a player kills a regular Villager; 70% defender awakening when a hostile mob kills one!
 * 2. Living 4-Villager Raft in water (sails toward you & smacks you off boats).
 * 3. Living Vertical Villager Ladder when you pillar up above him.
 * 4. Summons 3 Pickaxe Miner Villagers to break through walls if you box yourself in.
 * 5. Appeasable with Emeralds (5), Emerald Block (1), Golden Apple (3 pts), or Enchanted Gap (5 pts) — becomes a loyal monster-slaying bodyguard!
 * 6. Rage Scaling: every Villager killed within 32 blocks doubles his damage (2^n) and speed!
 * 7. 12-Villager Bathyscaphe Submarine underwater firing homing torpedo missiles!
 */
public class BuffVillagerEntity extends Monster {
	private static final double BASE_DAMAGE = 16.0;
	private static final double BASE_SPEED = 0.30;
	private static final int MAX_RAGE_STACKS = 10;

	private static final EntityDataAccessor<Boolean> DATA_ON_RAFT =
			SynchedEntityData.defineId(BuffVillagerEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_SUBMARINE =
			SynchedEntityData.defineId(BuffVillagerEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_LADDER_HEIGHT =
			SynchedEntityData.defineId(BuffVillagerEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_APPEASED =
			SynchedEntityData.defineId(BuffVillagerEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_RAGE_STACKS =
			SynchedEntityData.defineId(BuffVillagerEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_WINGS =
			SynchedEntityData.defineId(BuffVillagerEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_JET =
			SynchedEntityData.defineId(BuffVillagerEntity.class, EntityDataSerializers.BOOLEAN);

	private int dryTicks = 0;
	private int raftAttackCd = 0;
	private int ladderAttackCd = 0;
	private int blockedTicks = 0;
	private int breakCd = 0;
	private int underwaterTargetTicks = 0;
	private int subMissileCd = 0;
	private int subExitTicks = 0;
	private int appeasePoints = 0;
	private int cantReachTicks = 0;
	private int jetTicks = 0;
	private int jetMissileCd = 0;
	private int jetCooldown = 0;
	private int jetGroundReadyTicks = 0;
	private UUID trackedPlayerId = null;

	private final List<UUID> breacherIds = new ArrayList<>();
	private final List<UUID> missileIds = new ArrayList<>();

	public BuffVillagerEntity(EntityType<? extends BuffVillagerEntity> type, Level level) {
		super(type, level);
		this.xpReward = 140;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 180.0)
				.add(Attributes.MOVEMENT_SPEED, BASE_SPEED)
				.add(Attributes.ATTACK_DAMAGE, BASE_DAMAGE)
				.add(Attributes.ARMOR, 12.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.98)
				.add(Attributes.STEP_HEIGHT, 1.25)
				.add(Attributes.FOLLOW_RANGE, 96.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ON_RAFT, false);
		builder.define(DATA_SUBMARINE, false);
		builder.define(DATA_LADDER_HEIGHT, 0);
		builder.define(DATA_APPEASED, true);
		builder.define(DATA_RAGE_STACKS, 0);
		builder.define(DATA_WINGS, false);
		builder.define(DATA_JET, false);
	}

	public boolean isOnWings() {
		return this.entityData.get(DATA_WINGS);
	}

	public boolean isJetMode() {
		return this.entityData.get(DATA_JET);
	}

	public boolean isOnRaft() {
		return this.entityData.get(DATA_ON_RAFT);
	}

	public boolean isSubmarine() {
		return this.entityData.get(DATA_SUBMARINE);
	}

	public int getLadderHeight() {
		return this.entityData.get(DATA_LADDER_HEIGHT);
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

	public int getRageStacks() {
		return this.entityData.get(DATA_RAGE_STACKS);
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

	/**
	 * Appease the Buff Villager by right-clicking with Emeralds (5), Emerald Block (instant),
	 * Golden Apple (3 pts), or Enchanted Golden Apple (instant)!
	 */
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
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.getX(), this.getY() + 2.2, this.getZ(), 10, 0.8, 0.6, 0.8, 0.05);
			level.playSound(null, this.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.5f, 1.1f);

			if (this.appeasePoints >= 5) {
				this.entityData.set(DATA_APPEASED, true);
				this.entityData.set(DATA_RAGE_STACKS, 0);
				this.applyRageAttributes();
				this.setTarget(null);
				this.entityData.set(DATA_LADDER_HEIGHT, 0);
				if (isSubmarine()) exitSubmarine(level);
				if (isJetMode()) exitJet(level);
				this.entityData.set(DATA_WINGS, false);
				this.cantReachTicks = 0;
				clearBreachers(level);
				level.sendParticles(ParticleTypes.HEART, this.getX(), this.getY() + 2.6, this.getZ(), 16, 1.0, 0.8, 1.0, 0.05);
				level.playSound(null, this.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 1.6f, 0.9f);
			}
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putBoolean("Appeased", isAppeased());
		output.putInt("RageStacks", getRageStacks());
		output.putInt("AppeasePoints", this.appeasePoints);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.entityData.set(DATA_APPEASED, input.getBooleanOr("Appeased", true));
		this.entityData.set(DATA_RAGE_STACKS, Mth.clamp(input.getIntOr("RageStacks", 0), 0, MAX_RAGE_STACKS));
		this.appeasePoints = Mth.clamp(input.getIntOr("AppeasePoints", isAppeased() ? 5 : 0), 0, 5);
		this.applyRageAttributes();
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

	/**
	 * Calms down after the hunted player dies — stops chasing, exits vehicles/wings/ladder,
	 * clears breachers, and stays peaceful toward the respawned player until provoked again!
	 */
	public void calmDownAfterPlayerDeath(ServerLevel level, UUID deadPlayerId) {
		if (isAppeased()) {
			return;
		}
		boolean matchesTracked = this.trackedPlayerId == null
				|| this.trackedPlayerId.equals(deadPlayerId)
				|| (this.getTarget() != null && this.getTarget().getUUID().equals(deadPlayerId));
		if (!matchesTracked) {
			return;
		}
		this.entityData.set(DATA_APPEASED, true);
		this.entityData.set(DATA_RAGE_STACKS, 0);
		this.appeasePoints = 0;
		this.trackedPlayerId = null;
		this.applyRageAttributes();
		this.setTarget(null);
		this.entityData.set(DATA_LADDER_HEIGHT, 0);
		this.setNoGravity(false);
		if (isSubmarine()) exitSubmarine(level);
		if (isJetMode()) exitJet(level);
		this.entityData.set(DATA_WINGS, false);
		this.cantReachTicks = 0;
		clearBreachers(level);
	}

	/**
	 * Immediately re-aggros when a player hits the Buff Villager, a nearby Villager, or an Iron Golem!
	 */
	public void provoke(ServerLevel level, Player player) {
		if (player.isCreative() || player.isSpectator()) {
			return;
		}
		this.entityData.set(DATA_APPEASED, false);
		this.appeasePoints = 0;
		this.setTarget(player);
		level.playSound(null, this.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.HOSTILE, 2.0f, 0.6f);
		level.sendParticles(ParticleTypes.ANGRY_VILLAGER, this.getX(), this.getY() + 2.4, this.getZ(), 10, 0.7, 0.6, 0.7, 0.05);
	}

	/**
	 * Every villager killed nearby DOUBLES his damage (2^stacks) and speed (capped safely at 2.4)!
	 */
	public void addRageStack(ServerLevel level) {
		int next = Math.min(MAX_RAGE_STACKS, getRageStacks() + 1);
		this.entityData.set(DATA_RAGE_STACKS, next);
		this.entityData.set(DATA_APPEASED, false);
		this.appeasePoints = 0;
		this.applyRageAttributes();

		level.playSound(null, this.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.HOSTILE, 2.2f, 0.55f);
		level.playSound(null, this.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.1f, 0.7f + next * 0.06f);
		level.sendParticles(ParticleTypes.ANGRY_VILLAGER, this.getX(), this.getY() + 2.4, this.getZ(), 14, 0.9, 0.8, 0.9, 0.08);
		level.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.5, this.getZ(), 20, 0.9, 1.2, 0.9, 0.12);
	}

	private void applyRageAttributes() {
		int stacks = getRageStacks();
		double mult = Math.pow(2.0, stacks);
		var dmg = this.getAttribute(Attributes.ATTACK_DAMAGE);
		if (dmg != null) {
			dmg.setBaseValue(BASE_DAMAGE * mult);
		}
		var spd = this.getAttribute(Attributes.MOVEMENT_SPEED);
		if (spd != null) {
			// True 2x per stack up to safe physics cap so he doesn't clip straight through walls
			spd.setBaseValue(Math.min(2.2, BASE_SPEED * mult));
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		// Hitting an appeased Buff Villager immediately breaks peace!
		if (isAppeased() && source.getEntity() instanceof Player p && !p.isCreative()) {
			this.entityData.set(DATA_APPEASED, false);
			this.appeasePoints = 0;
			this.setTarget(p);
		}
		return super.hurtServer(level, source, amount);
	}

	@Override
	protected void doPush(Entity other) {
		if (other instanceof Villager) {
			return; // Own minion/raft/scattered villagers can NEVER jam or push Buff Villager!
		}
		super.doPush(other);
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level) || !this.isAlive() || this.isNoAi()) {
			return;
		}
		this.setAirSupply(this.getMaxAirSupply());
		if (this.raftAttackCd > 0) this.raftAttackCd--;
		if (this.ladderAttackCd > 0) this.ladderAttackCd--;
		if (this.subMissileCd > 0) this.subMissileCd--;
		if (this.jetMissileCd > 0) this.jetMissileCd--;
		if (this.jetCooldown > 0) this.jetCooldown--;

		// Update blazing homing torpedo/missile trails!
		tickMissileTrails(level);

		// Appeased gentle giant mode: NEVER attacks players & actively hunts nearby monsters!
		if (isAppeased()) {
			if (this.getTarget() instanceof Player) {
				this.setTarget(null);
			}
			if ((this.getTarget() == null || !this.getTarget().isAlive()) && this.tickCount % 12 == 0) {
				net.minecraft.world.entity.Mob best = null;
				double bestD = Double.MAX_VALUE;
				for (net.minecraft.world.entity.Mob m : level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
						this.getBoundingBox().inflate(32.0, 16.0, 32.0),
						e -> e.isAlive() && e instanceof Enemy
								&& !com.smarthorde.system.AllyHelper.isVillageDefender(e)
								&& !(e instanceof com.smarthorde.entity.TurretDroneEntity))) {
					double d = this.distanceToSqr(m);
					if (d < bestD) { bestD = d; best = m; }
				}
				if (best != null) {
					this.setTarget(best);
				}
			}
			clearBreachers(level);
			if (getLadderHeight() > 0) {
				this.entityData.set(DATA_LADDER_HEIGHT, 0);
				this.setNoGravity(false);
			}
			if (isSubmarine()) exitSubmarine(level);
			if (isJetMode()) exitJet(level);
			if (isOnWings()) {
				this.entityData.set(DATA_WINGS, false);
				this.setNoGravity(false);
			}
			if (this.isInWater() && !isOnRaft()) {
				this.entityData.set(DATA_ON_RAFT, true);
			} else if (!this.isInWater() && isOnRaft()) {
				dismountRaft(level);
			}
			if (this.tickCount % 40 == 0) {
				level.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.getX(), this.getY() + 2.5, this.getZ(), 2, 0.5, 0.3, 0.5, 0.02);
			}
			return;
		}

		LivingEntity target = this.getTarget();
		if (target instanceof Player deadP && !deadP.isAlive()) {
			calmDownAfterPlayerDeath(level, deadP.getUUID());
			return;
		}
		if (target == null && this.trackedPlayerId != null) {
			ServerPlayer tracked = level.getServer().getPlayerList().getPlayer(this.trackedPlayerId);
			if (tracked == null || !tracked.isAlive()) {
				calmDownAfterPlayerDeath(level, this.trackedPlayerId);
				return;
			}
		}
		if (target == null || !target.isAlive() || (target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
			Player nearest = level.getNearestPlayer(this, 96.0);
			if (nearest != null && !nearest.isCreative() && !nearest.isSpectator()) {
				target = nearest;
				this.setTarget(nearest);
			} else {
				target = null;
			}
		}

		// Track how long target is GENUINELY unreachable -> escalates to VILLAGER FIGHTER JET!
		if (target != null && !isSubmarine() && !isJetMode()) {
			double dyAbs = Math.abs(target.getY() - this.getY());
			boolean unreachable = dyAbs > 4.5 || !this.hasLineOfSight(target) || (!target.onGround() && !target.isInWater());
			if (unreachable && this.jetCooldown <= 0) {
				this.cantReachTicks++;
				if (this.cantReachTicks >= 160 && this.distanceToSqr(target) > 100.0) {
					enterJet(level);
				}
			} else if (this.cantReachTicks > 0) {
				this.cantReachTicks = Math.max(0, this.cantReachTicks - 2);
			}
		} else if (target == null) {
			this.cantReachTicks = 0;
		}

		// 0. VILLAGER FIGHTER JET airstrike mode with homing villager missiles!
		if (isJetMode()) {
			if (target == null || ++this.jetTicks >= 220 || this.distanceTo(target) > 120.0) {
				exitJet(level);
			} else {
				boolean playerBackOnGround = target.onGround() && !target.isInWater() && Math.hypot(target.getX() - this.getX(), target.getZ() - this.getZ()) < 26.0;
				if (playerBackOnGround && this.jetTicks >= 45) {
					if (++this.jetGroundReadyTicks >= 35) {
						exitJet(level);
					} else {
						tickJetMode(level, target);
						return;
					}
				} else {
					this.jetGroundReadyTicks = 0;
					tickJetMode(level, target);
					return;
				}
			}
		}

		// 1. UNDERWATER BATHYSCAPHE SUBMARINE + HOMING MISSILES!
		boolean targetUnderwater = target != null && (target.isUnderWater() || (target.isInWater() && level.getFluidState(target.blockPosition().above()).is(FluidTags.WATER)));
		if (targetUnderwater) {
			this.underwaterTargetTicks++;
			this.subExitTicks = 0;
		} else {
			this.underwaterTargetTicks = 0;
			if (isSubmarine()) {
				this.subExitTicks++;
			}
		}

		if (targetUnderwater && this.underwaterTargetTicks >= 30 && !isSubmarine()) {
			enterSubmarine(level);
		}
		if (isSubmarine()) {
			if (target == null || this.subExitTicks >= 32) {
				exitSubmarine(level);
			} else {
				tickSubmarineMode(level, target);
				return;
			}
		}

		// 1.5. GIANT VILLAGER WINGS — flies straight to the player if super far away (> 22 blocks)!
		if (target != null && !targetUnderwater) {
			double hDist = Math.hypot(target.getX() - this.getX(), target.getZ() - this.getZ());
			if (hDist > 22.0 || (isOnWings() && hDist > 11.0)) {
				if (!isOnWings()) {
					this.entityData.set(DATA_WINGS, true);
					this.entityData.set(DATA_ON_RAFT, false);
					this.entityData.set(DATA_LADDER_HEIGHT, 0);
					level.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.HOSTILE, 2.0f, 0.8f);
					level.playSound(null, this.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.HOSTILE, 1.8f, 1.0f);
				}
				tickWingsMode(level, target, hDist);
				return;
			} else if (isOnWings()) {
				this.entityData.set(DATA_WINGS, false);
				this.setNoGravity(false);
				level.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, this.getX(), this.getY() + 0.5, this.getZ(), 2, 0.6, 0.2, 0.6, 0.0);
			}
		} else if (isOnWings()) {
			this.entityData.set(DATA_WINGS, false);
			this.setNoGravity(false);
		}

		// 2. LIVING 4-VILLAGER RAFT IN WATER!
		BlockPos pos = this.blockPosition();
		boolean waterHere = this.isInWater()
				|| level.getFluidState(pos).is(FluidTags.WATER)
				|| level.getFluidState(pos.below()).is(FluidTags.WATER);

		if (waterHere) {
			this.dryTicks = 0;
			this.entityData.set(DATA_LADDER_HEIGHT, 0);
			if (!isOnRaft()) {
				this.entityData.set(DATA_ON_RAFT, true);
				level.playSound(null, pos, SoundEvents.VILLAGER_YES, SoundSource.HOSTILE, 1.8f, 0.95f);
				level.playSound(null, pos, SoundEvents.GENERIC_SPLASH, SoundSource.HOSTILE, 1.6f, 0.8f);
				level.sendParticles(ParticleTypes.SPLASH, this.getX(), this.getY() + 0.3, this.getZ(), 28, 1.2, 0.35, 1.2, 0.14);
			}
			tickRaftMode(level, target);
			return;
		} else if (isOnRaft()) {
			this.setNoGravity(false);
			if (++this.dryTicks >= 16) {
				dismountRaft(level);
			}
		}

		// 3. VERTICAL VILLAGER LADDER when player builds/pillars up above him!
		if (target != null) {
			double dy = target.getY() - this.getY();
			double horizDist = Math.hypot(target.getX() - this.getX(), target.getZ() - this.getZ());
			if (dy > 1.9 && horizDist < 12.0) {
				int h = Mth.clamp((int) Math.ceil(dy), 2, 14);
				if (getLadderHeight() == 0) {
					level.playSound(null, this.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.HOSTILE, 1.7f, 0.9f);
				}
				this.entityData.set(DATA_LADDER_HEIGHT, h);
				this.setNoGravity(true);

				double climbSpd = 0.24 * Math.min(2.0, 1.0 + getRageStacks() * 0.25);
				double dirX = horizDist > 0.5 ? (target.getX() - this.getX()) / horizDist * 0.14 : 0.0;
				double dirZ = horizDist > 0.5 ? (target.getZ() - this.getZ()) / horizDist * 0.14 : 0.0;
				this.setDeltaMovement(dirX, climbSpd, dirZ);

				if (horizDist <= 3.6 && Math.abs(dy) <= 3.0 && this.ladderAttackCd <= 0) {
					this.ladderAttackCd = 22;
					this.doHurtTarget(level, target);
				}
				if (this.tickCount % 25 == 0) {
					level.playSound(null, this.blockPosition(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 1.1f, 0.85f);
				}
				return;
			} else if (getLadderHeight() > 0) {
				this.entityData.set(DATA_LADDER_HEIGHT, 0);
				this.setNoGravity(false);
				scatterVillagers(level, 2);
			}
		} else if (getLadderHeight() > 0) {
			this.entityData.set(DATA_LADDER_HEIGHT, 0);
			this.setNoGravity(false);
		}

		// 4. PICKAXE MINER-VILLAGER BREACHERS ONLY when truly blocked behind a wall (NO line of sight!)
		if (target != null) {
			if (!this.hasLineOfSight(target) && this.distanceToSqr(target) < 256.0) {
				this.blockedTicks++;
				if (this.blockedTicks >= 35) {
					tickBreachers(level, target);
				}
			} else {
				this.blockedTicks = 0;
				if (!this.breacherIds.isEmpty()) {
					clearBreachers(level);
				}
				// Ensure crisp relentless ground chase whenever player is in clear sight!
				this.setNoGravity(false);
				if (this.tickCount % 8 == 0) {
					this.getNavigation().moveTo(target, 1.22);
				}
			}
		}
	}

	private void tickRaftMode(ServerLevel level, LivingEntity target) {
		BlockPos pos = this.blockPosition();
		BlockPos surf = pos;
		if (!level.getFluidState(surf).is(FluidTags.WATER) && level.getFluidState(surf.below()).is(FluidTags.WATER)) {
			surf = surf.below();
		}
		for (int i = 0; i < 4 && level.getFluidState(surf.above()).is(FluidTags.WATER); i++) {
			surf = surf.above();
		}
		double waterTop = surf.getY() + 1.0;
		double targetY = waterTop + 0.08 + Mth.sin(this.tickCount * 0.18f) * 0.05;
		this.setNoGravity(true);

		double vx = 0.0;
		double vz = 0.0;
		if (target != null) {
			double dx = target.getX() - this.getX();
			double dz = target.getZ() - this.getZ();
			double dist = Math.hypot(dx, dz);
			float yaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
			this.setYRot(yaw);
			this.yBodyRot = yaw;
			this.yHeadRot = yaw;
			if (dist > 2.4) {
				double speed = 0.27 * Math.min(2.4, 1.0 + getRageStacks() * 0.35);
				vx = (dx / dist) * speed;
				vz = (dz / dist) * speed;
			}
			if (dist <= 3.8 && Math.abs(target.getY() - this.getY()) <= 4.2 && this.raftAttackCd <= 0) {
				this.raftAttackCd = 24;
				this.doHurtTarget(level, target);
			}
		}

		double vy = Mth.clamp((targetY - this.getY()) * 0.35, -0.25, 0.35);
		this.setDeltaMovement(vx, vy, vz);

		if (this.tickCount % 4 == 0 && (Math.abs(vx) > 0.01 || Math.abs(vz) > 0.01)) {
			level.sendParticles(ParticleTypes.SPLASH, this.getX(), waterTop + 0.05, this.getZ(), 6, 1.1, 0.1, 1.1, 0.08);
			level.sendParticles(ParticleTypes.BUBBLE, this.getX(), waterTop - 0.15, this.getZ(), 4, 1.0, 0.1, 1.0, 0.04);
		}
		if (this.tickCount % 45 == 0) {
			level.playSound(null, pos, SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 1.2f, 0.85f + this.getRandom().nextFloat() * 0.3f);
		}
	}

	private void tickWingsMode(ServerLevel level, LivingEntity target, double hDist) {
		this.setNoGravity(true);
		double dx = target.getX() - this.getX();
		double dz = target.getZ() - this.getZ();
		float yaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
		this.setYRot(yaw);
		this.yBodyRot = yaw;
		this.yHeadRot = yaw;

		double speed = 0.62 * Math.min(2.0, 1.0 + getRageStacks() * 0.25);
		double desiredY = target.getY() + 3.5;
		double vy = Mth.clamp((desiredY - this.getY()) * 0.16, -0.35, 0.55);
		this.setDeltaMovement((dx / Math.max(0.1, hDist)) * speed, vy, (dz / Math.max(0.1, hDist)) * speed);

		if (this.tickCount % 10 == 0) {
			level.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.HOSTILE, 1.7f, 0.85f);
			level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 1.6, this.getZ(), 6, 1.6, 0.4, 1.6, 0.05);
		}
	}

	private void enterJet(ServerLevel level) {
		this.entityData.set(DATA_JET, true);
		this.entityData.set(DATA_WINGS, false);
		this.entityData.set(DATA_ON_RAFT, false);
		this.entityData.set(DATA_LADDER_HEIGHT, 0);
		this.setNoGravity(true);
		this.jetTicks = 0;
		this.jetMissileCd = 18;
		this.cantReachTicks = 0;
		clearBreachers(level);
		level.playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 2.5f, 0.65f);
		level.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.HOSTILE, 2.4f, 0.6f);
		level.playSound(null, this.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.HOSTILE, 2.2f, 0.7f);
		level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY() + 1.5, this.getZ(), 3, 1.8, 0.8, 1.8, 0.0);
	}

	private void exitJet(ServerLevel level) {
		this.entityData.set(DATA_JET, false);
		this.setNoGravity(false);
		this.fallDistance = 0.0f;
		this.jetTicks = 0;
		this.jetGroundReadyTicks = 0;
		this.cantReachTicks = 0;
		this.jetCooldown = 260; // 13s ground cooldown before he can call another airstrike!
		scatterVillagers(level, 5);
		level.playSound(null, this.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.HOSTILE, 1.8f, 0.7f);
	}

	private void launchVillagerMissileVolley(ServerLevel level, LivingEntity target, double lateralOffset, double yOffset) {
		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
		for (int side = -1; side <= 1; side += 2) {
			VillagerMissileEntity missile = ModEntities.VILLAGER_MISSILE.create(level, EntitySpawnReason.COMMAND);
			if (missile == null) continue;
			Vec3 spawnPos = this.position().add(fwd.scale(1.6)).add(right.scale(side * lateralOffset)).add(0.0, yOffset, 0.0);
			missile.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
			Vec3 initVel = target.getEyePosition().subtract(spawnPos).normalize().scale(0.55);
			// Play John Cena audio drop once per twin salvo so two simultaneous rockets don't double-earrape!
			missile.configure(this, target, initVel, side == -1);
			level.addFreshEntity(missile);
		}
		level.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.HOSTILE, 2.5f, 0.58f);
		level.playSound(null, this.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.HOSTILE, 1.8f, 1.55f);
		level.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + yOffset, this.getZ(), 2, 1.8, 0.4, 1.8, 0.0);
	}

	private void tickJetMode(ServerLevel level, LivingEntity target) {
		this.setNoGravity(true);
		double ang = this.jetTicks * 0.08;
		double orbitR = 20.0;
		double goalX = target.getX() + Math.cos(ang) * orbitR;
		double goalZ = target.getZ() + Math.sin(ang) * orbitR;
		double goalY = target.getY() + 13.0 + Math.sin(this.jetTicks * 0.12) * 2.0;

		Vec3 toGoal = new Vec3(goalX - this.getX(), goalY - this.getY(), goalZ - this.getZ());
		double d = toGoal.length();
		Vec3 move = d > 0.5 ? toGoal.normalize().scale(Math.min(0.68, d * 0.25)) : Vec3.ZERO;
		this.setDeltaMovement(move);

		if (move.horizontalDistanceSqr() > 0.001) {
			float yaw = (float) (Math.atan2(move.z, move.x) * (180.0 / Math.PI)) - 90.0f;
			this.setYRot(yaw);
			this.yBodyRot = yaw;
			this.yHeadRot = yaw;
		}

		// Dual fiery jet-engine exhaust trails!
		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
		Vec3 tail = this.position().subtract(fwd.scale(3.1)).add(0.0, 0.8, 0.0);
		level.sendParticles(ParticleTypes.FLAME, tail.x, tail.y, tail.z, 3, 0.25, 0.2, 0.25, 0.04);
		level.sendParticles(ParticleTypes.LARGE_SMOKE, tail.x, tail.y, tail.z, 2, 0.35, 0.2, 0.35, 0.02);

		// FIRE REAL HOMING VILLAGER ROCKETS (John Cena blast!) from the wing pylons!
		if (this.jetMissileCd <= 0) {
			this.jetMissileCd = 40; // every 2.0s during the 11s airstrike!
			launchVillagerMissileVolley(level, target, 2.5, 0.6);
		}
	}

	private void enterSubmarine(ServerLevel level) {
		this.entityData.set(DATA_ON_RAFT, false);
		this.entityData.set(DATA_SUBMARINE, true);
		this.entityData.set(DATA_LADDER_HEIGHT, 0);
		this.setNoGravity(true);
		this.subMissileCd = 25;
		level.playSound(null, this.blockPosition(), SoundEvents.CONDUIT_ACTIVATE, SoundSource.HOSTILE, 2.2f, 0.7f);
		level.playSound(null, this.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.HOSTILE, 2.0f, 0.75f);
		level.sendParticles(ParticleTypes.BUBBLE, this.getX(), this.getY() + 1.5, this.getZ(), 45, 2.2, 2.2, 2.2, 0.15);
	}

	private void exitSubmarine(ServerLevel level) {
		this.entityData.set(DATA_SUBMARINE, false);
		this.setNoGravity(false);
		this.underwaterTargetTicks = 0;
		this.subExitTicks = 0;
		scatterVillagers(level, 5);
		level.playSound(null, this.blockPosition(), SoundEvents.CONDUIT_DEACTIVATE, SoundSource.HOSTILE, 1.8f, 0.8f);
	}

	private void tickSubmarineMode(ServerLevel level, LivingEntity target) {
		this.setNoGravity(true);
		Vec3 diff = target.position().subtract(this.position());
		double dist = diff.length();

		float yaw = (float) (Math.atan2(diff.z, diff.x) * (180.0 / Math.PI)) - 90.0f;
		this.setYRot(yaw);
		this.yBodyRot = yaw;
		this.yHeadRot = yaw;

		// Dive & cruise underwater maintaining ~8-11 block torpedo firing range!
		if (dist > 10.5) {
			Vec3 move = diff.normalize().scale(0.24);
			this.setDeltaMovement(move);
		} else if (dist < 6.0) {
			Vec3 back = diff.normalize().scale(-0.14);
			this.setDeltaMovement(back.x, Mth.clamp(diff.y * 0.1, -0.15, 0.15), back.z);
		} else {
			this.setDeltaMovement(0.0, Mth.clamp(diff.y * 0.15, -0.18, 0.18), 0.0);
		}

		// Bubbles streaming off the full Villager Submarine hull & rear propeller
		if (this.tickCount % 2 == 0) {
			Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
			Vec3 stern = this.position().subtract(fwd.scale(3.9)).add(0.0, 1.1, 0.0);
			level.sendParticles(ParticleTypes.BUBBLE, stern.x, stern.y, stern.z, 10, 0.65, 0.65, 0.65, 0.08);
		}

		// LAUNCH REAL HOMING VILLAGER TORPEDOES (John Cena blast!) straight from the submarine tubes!
		if (this.subMissileCd <= 0) {
			this.subMissileCd = 58; // every 2.9s
			launchVillagerMissileVolley(level, target, 2.1, 1.3);
		}
	}

	private void tickMissileTrails(ServerLevel level) {
		Iterator<UUID> it = this.missileIds.iterator();
		while (it.hasNext()) {
			Entity e = level.getEntity(it.next());
			if (!(e instanceof ShulkerBullet b) || !b.isAlive()) {
				it.remove();
				continue;
			}
			level.sendParticles(ParticleTypes.FLAME, b.getX(), b.getY(), b.getZ(), 2, 0.05, 0.05, 0.05, 0.02);
			level.sendParticles(ParticleTypes.BUBBLE, b.getX(), b.getY(), b.getZ(), 3, 0.1, 0.1, 0.1, 0.02);
			level.sendParticles(ParticleTypes.CLOUD, b.getX(), b.getY(), b.getZ(), 1, 0.04, 0.04, 0.04, 0.01);
		}
	}

	private void tickBreachers(ServerLevel level, LivingEntity target) {
		this.breacherIds.removeIf(id -> {
			Entity e = level.getEntity(id);
			return e == null || !e.isAlive();
		});

		// Spawn up to 3 Villager miners armed with IRON PICKAXES ahead toward the wall (never crowding his body!)
		Vec3 toT = target.position().subtract(this.position());
		double tLen = Math.max(0.1, Math.hypot(toT.x, toT.z));
		double fx = toT.x / tLen;
		double fz = toT.z / tLen;
		while (this.breacherIds.size() < 3) {
			Villager miner = EntityTypes.VILLAGER.create(level, EntitySpawnReason.CONVERSION);
			if (miner == null) break;
			miner.addTag("smarthorde_villager_minion");
			miner.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_PICKAXE));
			double sideOff = (this.breacherIds.size() - 1) * 1.1;
			miner.setPos(this.getX() + fx * 2.3 - fz * sideOff, this.getY(), this.getZ() + fz * 2.3 + fx * sideOff);
			level.addFreshEntity(miner);
			this.breacherIds.add(miner.getUUID());
			level.playSound(null, miner.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.HOSTILE, 1.4f, 0.9f);
		}

		// Guide breachers straight toward the wall blocking target and break blocks!
		Vec3 dir = target.position().subtract(this.position());
		double len = Math.max(0.1, Math.hypot(dir.x, dir.z));
		double dx = dir.x / len;
		double dz = dir.z / len;

		if (this.breakCd > 0) {
			this.breakCd--;
		}

		for (int i = 0; i < this.breacherIds.size(); i++) {
			Entity e = level.getEntity(this.breacherIds.get(i));
			if (!(e instanceof Villager miner)) continue;
			double off = (i - 1) * 1.1;
			Vec3 side = new Vec3(-dz * off, 0.0, dx * off);
			double wx = this.getX() + dx * 2.0 + side.x;
			double wz = this.getZ() + dz * 2.0 + side.z;
			miner.getNavigation().moveTo(wx, this.getY(), wz, 1.0);

			if (this.breakCd <= 0) {
				BlockPos front = BlockPos.containing(wx, this.getY() + 1.0, wz);
				for (int dy = 0; dy <= 2; dy++) {
					BlockPos bp = front.above(dy);
					BlockState st = level.getBlockState(bp);
					if (st.isAir() || !st.getFluidState().isEmpty()) continue;
					float hard = st.getDestroySpeed(level, bp);
					if (hard < 0.0f || hard >= 50.0f) continue; // obsidian/bedrock still hold!
					level.destroyBlock(bp, true);
					level.playSound(null, bp, SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1.3f, 0.9f);
					level.sendParticles(ParticleTypes.CRIT, bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.08);
					this.breakCd = 16; // steady rhythmic mining crew!
					break;
				}
			}
		}
	}

	private void clearBreachers(ServerLevel level) {
		for (UUID id : this.breacherIds) {
			Entity e = level.getEntity(id);
			if (e != null && e.isAlive()) {
				level.sendParticles(ParticleTypes.POOF, e.getX(), e.getY() + 1.0, e.getZ(), 8, 0.3, 0.5, 0.3, 0.02);
				e.discard();
			}
		}
		this.breacherIds.clear();
	}

	private void dismountRaft(ServerLevel level) {
		this.entityData.set(DATA_ON_RAFT, false);
		this.setNoGravity(false);
		this.dryTicks = 0;
		scatterVillagers(level, 4);
	}

	private void scatterVillagers(ServerLevel level, int count) {
		level.playSound(null, this.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.5f, 1.0f);
		level.sendParticles(ParticleTypes.SPLASH, this.getX(), this.getY() + 0.4, this.getZ(), 22, 1.2, 0.4, 1.2, 0.12);
		int existing = level.getEntitiesOfClass(Villager.class, this.getBoundingBox().inflate(24.0),
				v -> v.entityTags().contains("smarthorde_villager_minion")).size();
		int allowed = Math.max(0, Math.min(count, 6 - existing));
		for (int i = 0; i < allowed; i++) {
			Villager v = EntityTypes.VILLAGER.create(level, EntitySpawnReason.CONVERSION);
			if (v == null) continue;
			v.addTag("smarthorde_villager_minion");
			double ang = i * (Math.PI * 2.0 / Math.max(1, allowed)) + 0.4;
			v.setPos(this.getX() + Math.cos(ang) * 2.6, this.getY() + 0.2, this.getZ() + Math.sin(ang) * 2.6);
			v.setYRot((float) (ang * 180.0 / Math.PI));
			v.push(Math.cos(ang) * 0.65, 0.35, Math.sin(ang) * 0.65);
			level.addFreshEntity(v);
		}
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean hit = super.doHurtTarget(level, target);
		if (hit && target instanceof LivingEntity living) {
			this.cantReachTicks = 0;
			Vec3 dir = living.position().subtract(this.position());
			double len = Math.max(0.1, Math.hypot(dir.x, dir.z));
			double rageBoost = 1.0 + getRageStacks() * 0.35;
			Vec3 launch = new Vec3((dir.x / len) * 2.2 * rageBoost, 2.35, (dir.z / len) * 2.2 * rageBoost);
			living.setDeltaMovement(launch);
			if (living instanceof ServerPlayer sp) {
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), launch));
			}

			level.playSound(null, this.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.HOSTILE, 2.4f, 0.65f);
			level.playSound(null, this.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.HOSTILE, 1.4f, 0.5f);
			level.sendParticles(ParticleTypes.EXPLOSION, living.getX(), living.getY() + 1.0, living.getZ(), 2, 0.4, 0.4, 0.4, 0.0);
			level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, living.getX(), living.getY() + 0.5, living.getZ(), 2, 0.5, 0.2, 0.5, 0.0);
		}
		return hit;
	}

	@Override
	public void die(DamageSource source) {
		if (this.level() instanceof ServerLevel level) {
			if (isOnRaft()) dismountRaft(level);
			if (isSubmarine()) exitSubmarine(level);
			if (isJetMode()) exitJet(level);
			clearBreachers(level);
		}
		super.die(source);
		if (this.level() instanceof ServerLevel level) {
			this.spawnAtLocation(level, new ItemStack(Items.EMERALD, 8));
			this.spawnAtLocation(level, new ItemStack(Items.GOLD_INGOT, 4));
			this.spawnAtLocation(level, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 1));
			if (this.getRandom().nextFloat() < 0.25f) {
				this.spawnAtLocation(level, new ItemStack(Items.HEAVY_CORE, 1));
			}
		}
	}
}

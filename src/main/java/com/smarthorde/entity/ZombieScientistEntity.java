package com.smarthorde.entity;

import com.smarthorde.registry.ModBlocks;
import com.smarthorde.registry.ModItems;
import com.smarthorde.system.AllyHelper;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Mini-Boss: Zombie Scientist in Armored Hazmat Exosuit (Зомби-Учёный в Экзо-Костюме):
 * - 160 HP, 14 armor, 0.85 knockback resistance, 2.65 blocks tall, glowing green Boss Bar!
 * - Ability 1: ZOMBIE THROW — grabs a nearby Zombie (or spawns a lab zombie), lifts it overhead (20t),
 *              then HURLS it straight at the player for a toxic bio-splash (10 dmg + Poison II)!
 * - Ability 2: JUGGERNAUT RAMMING DASH — charges (14t), rockets forward ~14 blocks smashing through
 *              3x3 walls/blocks (skipping bedrock/obsidian/block entities) and ramming targets (16 dmg + huge KB)!
 * - Ability 3: Passive Wall-Breaker — smashes blocking 2x3 walls when chasing.
 * - Guaranteed Drop: 1x smarthorde:limb_block + 3-6x smarthorde:mob_limb + 2-4x Slimeballs!
 */
public class ZombieScientistEntity extends Monster {
	private static final EntityDataAccessor<Integer> DATA_ACTION =
			SynchedEntityData.defineId(ZombieScientistEntity.class, EntityDataSerializers.INT);

	public static final int ACTION_NORMAL = 0;
	public static final int ACTION_HOLDING = 1;
	public static final int ACTION_DASH_CHARGE = 2;
	public static final int ACTION_DASHING = 3;

	private final ServerBossEvent bossEvent = new ServerBossEvent(
			this.getUUID(),
			Component.translatable("entity.smarthorde.zombie_scientist"),
			BossEvent.BossBarColor.GREEN,
			BossEvent.BossBarOverlay.PROGRESS
	);

	private int throwCd = 90;
	private int dashCd = 130;
	private int wallBreakCd = 20;

	private UUID heldZombieId = null;
	private int holdTicks = 0;

	private int dashChargeTicks = 0;
	private int dashTicks = 0;
	private Vec3 dashDir = Vec3.ZERO;

	private final Map<UUID, Integer> thrownZombies = new HashMap<>();

	public ZombieScientistEntity(EntityType<? extends ZombieScientistEntity> type, Level level) {
		super(type, level);
		this.xpReward = 90;
		this.bossEvent.setDarkenScreen(false);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 160.0)
				.add(Attributes.ARMOR, 14.0)
				.add(Attributes.ATTACK_DAMAGE, 12.0)
				.add(Attributes.MOVEMENT_SPEED, 0.29)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.85)
				.add(Attributes.FOLLOW_RANGE, 42.0)
				.add(Attributes.STEP_HEIGHT, 1.25);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ACTION, ACTION_NORMAL);
	}

	public int getActionState() {
		return this.entityData.get(DATA_ACTION);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, false));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 24.0f));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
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
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel sl) || !this.isAlive()) {
			return;
		}
		if (this.throwCd > 0) this.throwCd--;
		if (this.dashCd > 0) this.dashCd--;
		if (this.wallBreakCd > 0) this.wallBreakCd--;

		tickThrownZombies(sl);

		LivingEntity target = this.getTarget();

		// 1. Holding a Zombie overhead before hurling it!
		if (this.heldZombieId != null) {
			this.entityData.set(DATA_ACTION, ACTION_HOLDING);
			Zombie held = sl.getEntity(this.heldZombieId) instanceof Zombie z && z.isAlive() ? z : null;
			if (held == null) {
				this.heldZombieId = null;
				this.holdTicks = 0;
				this.entityData.set(DATA_ACTION, ACTION_NORMAL);
				return;
			}
			held.setNoGravity(true);
			held.setPos(this.getX(), this.getY() + 2.75, this.getZ());
			held.setDeltaMovement(Vec3.ZERO);
			this.getNavigation().stop();
			if (target != null) {
				faceTarget(target.position());
			}
			if (this.tickCount % 3 == 0) {
				sl.sendParticles(ParticleTypes.SNEEZE, held.getX(), held.getY() + 0.8, held.getZ(), 3, 0.3, 0.3, 0.3, 0.03);
			}
			this.holdTicks--;
			if (this.holdTicks <= 0) {
				hurlZombie(sl, held, target);
			}
			return;
		}

		// 2. Charging Juggernaut Ramming Dash (14t telegraph!)
		if (this.dashChargeTicks > 0) {
			this.entityData.set(DATA_ACTION, ACTION_DASH_CHARGE);
			this.getNavigation().stop();
			this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
			if (target != null) {
				Vec3 to = new Vec3(target.getX() - this.getX(), 0.0, target.getZ() - this.getZ());
				if (to.lengthSqr() > 0.01) this.dashDir = to.normalize();
				faceTarget(target.position());
			}
			sl.sendParticles(ParticleTypes.ITEM_SLIME, this.getX(), this.getY() + 1.2, this.getZ(), 4, 0.6, 0.6, 0.6, 0.08);
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 0.6, this.getZ(), 3, 0.5, 0.4, 0.5, 0.06);
			this.dashChargeTicks--;
			if (this.dashChargeTicks == 0) {
				this.dashTicks = 16;
				this.entityData.set(DATA_ACTION, ACTION_DASHING);
				sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.8f, 0.72f);
				sl.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, this.getX(), this.getY() + 1.0, this.getZ(), 2, 0.4, 0.3, 0.4, 0.0);
			}
			return;
		}

		// 3. Executing Juggernaut Ramming Dash (smashes 3x3 walls + rams targets!)
		if (this.dashTicks > 0) {
			this.entityData.set(DATA_ACTION, ACTION_DASHING);
			this.dashTicks--;
			if (this.dashDir.lengthSqr() < 0.01) {
				Vec3 look = this.getLookAngle();
				this.dashDir = new Vec3(look.x, 0.0, look.z).normalize();
			}
			float yaw = (float) (-Math.atan2(this.dashDir.x, this.dashDir.z) * (180.0 / Math.PI));
			this.setYRot(yaw);
			this.yBodyRot = yaw;
			this.yHeadRot = yaw;
			this.setDeltaMovement(this.dashDir.x * 1.15, this.onGround() ? -0.05 : this.getDeltaMovement().y, this.dashDir.z * 1.15);

			// Smash through 3x3 walls straight ahead!
			smashWalls(sl, this.dashDir, 2, 1, 2);

			// Ram nearby non-ally entities!
			for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(1.3, 0.4, 1.3),
					e -> e.isAlive() && e != this && !AllyHelper.isHostileAlly(this, e))) {
				victim.hurtServer(sl, sl.damageSources().mobAttack(this), 16.0f);
				Vec3 kb = this.dashDir.scale(1.8).add(0.0, 0.65, 0.0);
				victim.setDeltaMovement(kb);
				if (victim instanceof ServerPlayer sp) {
					sp.connection.send(new ClientboundSetEntityMotionPacket(sp));
				}
				sl.playSound(null, victim.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.HOSTILE, 1.6f, 0.78f);
				sl.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, victim.getX(), victim.getY() + 1.0, victim.getZ(), 1, 0.3, 0.3, 0.3, 0.0);
			}
			if (this.tickCount % 2 == 0) {
				sl.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.5, this.getZ(), 4, 0.4, 0.4, 0.4, 0.05);
				sl.sendParticles(ParticleTypes.ITEM_SLIME, this.getX(), this.getY() + 1.2, this.getZ(), 3, 0.4, 0.5, 0.4, 0.06);
			}
			if (this.dashTicks == 0) {
				this.entityData.set(DATA_ACTION, ACTION_NORMAL);
			}
			return;
		}

		this.entityData.set(DATA_ACTION, ACTION_NORMAL);
		if (target == null || !target.isAlive()) {
			return;
		}

		double dist = this.distanceTo(target);

		// Ability 3: Passive Wall-Breaker when blocked while chasing
		if (this.horizontalCollision && this.wallBreakCd <= 0) {
			this.wallBreakCd = 20;
			Vec3 to = new Vec3(target.getX() - this.getX(), 0.0, target.getZ() - this.getZ());
			if (to.lengthSqr() > 0.01) {
				smashWalls(sl, to.normalize(), 1, 0, 2);
			}
		}

		// Trigger Ability 1: Zombie Throw (6..24 blocks)
		if (this.throwCd <= 0 && dist >= 5.5 && dist <= 24.0) {
			Zombie z = findOrSpawnZombie(sl);
			if (z != null) {
				this.heldZombieId = z.getUUID();
				this.holdTicks = 20;
				this.throwCd = 135 + sl.getRandom().nextInt(30);
				this.entityData.set(DATA_ACTION, ACTION_HOLDING);
				sl.playSound(null, this.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.HOSTILE, 1.5f, 0.7f);
				return;
			}
		}

		// Trigger Ability 2: Juggernaut Ramming Dash (5..19 blocks)
		if (this.dashCd <= 0 && dist >= 4.5 && dist <= 19.0) {
			Vec3 to = new Vec3(target.getX() - this.getX(), 0.0, target.getZ() - this.getZ());
			if (to.lengthSqr() > 0.01) {
				this.dashDir = to.normalize();
				this.dashChargeTicks = 14;
				this.dashCd = 175 + sl.getRandom().nextInt(30);
				this.entityData.set(DATA_ACTION, ACTION_DASH_CHARGE);
				sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.HOSTILE, 1.8f, 0.85f);
			}
		}
	}

	private void faceTarget(Vec3 pos) {
		double dx = pos.x - this.getX();
		double dz = pos.z - this.getZ();
		float yaw = (float) (-Math.atan2(dx, dz) * (180.0 / Math.PI));
		this.setYRot(yaw);
		this.yBodyRot = yaw;
		this.yHeadRot = yaw;
	}

	private Zombie findOrSpawnZombie(ServerLevel sl) {
		Zombie best = null;
		double bestD = Double.MAX_VALUE;
		for (Zombie z : sl.getEntitiesOfClass(Zombie.class, this.getBoundingBox().inflate(12.0),
				cand -> cand.isAlive() && !cand.isPassenger() && cand.getUUID() != this.heldZombieId
						&& !this.thrownZombies.containsKey(cand.getUUID()))) {
			double d = this.distanceToSqr(z);
			if (d < bestD) { bestD = d; best = z; }
		}
		if (best != null) {
			return best;
		}
		Zombie lab = EntityTypes.ZOMBIE.create(sl, EntitySpawnReason.EVENT);
		if (lab != null) {
			lab.setPos(this.getX(), this.getY() + 2.75, this.getZ());
			lab.finalizeSpawn(sl, sl.getCurrentDifficultyAt(this.blockPosition()), EntitySpawnReason.EVENT, null);
			sl.addFreshEntity(lab);
			sl.sendParticles(ParticleTypes.ITEM_SLIME, this.getX(), this.getY() + 2.5, this.getZ(), 10, 0.5, 0.5, 0.5, 0.08);
		}
		return lab;
	}

	private void hurlZombie(ServerLevel sl, Zombie z, LivingEntity target) {
		this.heldZombieId = null;
		this.entityData.set(DATA_ACTION, ACTION_NORMAL);
		z.setNoGravity(false);
		Vec3 dir;
		if (target != null && target.isAlive()) {
			Vec3 to = target.position().add(0.0, 0.8, 0.0).subtract(z.position());
			dir = to.normalize().scale(1.65).add(0.0, 0.34, 0.0);
			z.setTarget(target);
		} else {
			Vec3 look = this.getLookAngle().normalize();
			dir = look.scale(1.5).add(0.0, 0.34, 0.0);
		}
		z.setDeltaMovement(dir);
		this.thrownZombies.put(z.getUUID(), 40);
		sl.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.HOSTILE, 1.5f, 0.65f);
		sl.sendParticles(ParticleTypes.CLOUD, z.getX(), z.getY() + 0.6, z.getZ(), 8, 0.3, 0.3, 0.3, 0.06);
	}

	private void tickThrownZombies(ServerLevel sl) {
		if (this.thrownZombies.isEmpty()) return;
		Iterator<Map.Entry<UUID, Integer>> it = this.thrownZombies.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Integer> e = it.next();
			int left = e.getValue() - 1;
			if (!(sl.getEntity(e.getKey()) instanceof Zombie z) || !z.isAlive()) {
				it.remove();
				continue;
			}
			boolean hitEntity = !sl.getEntitiesOfClass(LivingEntity.class, z.getBoundingBox().inflate(0.6),
					v -> v.isAlive() && v != this && v != z && !AllyHelper.isHostileAlly(this, v)).isEmpty();
			boolean hitGround = (left <= 34) && (z.onGround() || z.horizontalCollision);
			if (hitEntity || hitGround || left <= 0) {
				// Bio-Toxic Splash Explosion!
				sl.playSound(null, z.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.8f, 0.6f);
				sl.playSound(null, z.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.1f, 1.35f);
				sl.sendParticles(ParticleTypes.EXPLOSION, z.getX(), z.getY() + 0.6, z.getZ(), 3, 0.6, 0.5, 0.6, 0.0);
				sl.sendParticles(ParticleTypes.ITEM_SLIME, z.getX(), z.getY() + 0.6, z.getZ(), 22, 1.4, 0.8, 1.4, 0.14);
				sl.sendParticles(ParticleTypes.SNEEZE, z.getX(), z.getY() + 0.8, z.getZ(), 14, 1.1, 0.6, 1.1, 0.08);
				for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, z.getBoundingBox().inflate(3.5),
						v -> v.isAlive() && v != this && !AllyHelper.isHostileAlly(this, v))) {
					victim.hurtServer(sl, sl.damageSources().mobAttack(this), 10.0f);
					victim.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));
				}
				it.remove();
			} else {
				sl.sendParticles(ParticleTypes.ITEM_SLIME, z.getX(), z.getY() + 0.6, z.getZ(), 1, 0.15, 0.15, 0.15, 0.02);
				e.setValue(left);
			}
		}
	}

	private void smashWalls(ServerLevel sl, Vec3 fwd, int forwardReach, int halfWidth, int maxDy) {
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
		boolean broke = false;
		for (int d = 1; d <= forwardReach; d++) {
			Vec3 center = this.position().add(fwd.scale(d + 0.4));
			for (int rx = -halfWidth; rx <= halfWidth; rx++) {
				for (int dy = 0; dy <= maxDy; dy++) {
					BlockPos bp = BlockPos.containing(center.x + right.x * rx, this.getY() + dy, center.z + right.z * rx);
					BlockState st = sl.getBlockState(bp);
					if (st.isAir() || !st.getFluidState().isEmpty()) continue;
					float hard = st.getDestroySpeed(sl, bp);
					if (hard < 0.0f || hard > 45.0f || sl.getBlockEntity(bp) != null) continue;
					if (st.is(Blocks.OBSIDIAN) || st.is(Blocks.CRYING_OBSIDIAN) || st.is(Blocks.NETHERITE_BLOCK)
							|| st.is(Blocks.END_PORTAL_FRAME) || st.is(Blocks.NETHER_PORTAL)) continue;
					sl.destroyBlock(bp, true);
					broke = true;
				}
			}
		}
		if (broke) {
			sl.playSound(null, this.blockPosition(), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 1.5f, 0.65f);
			sl.playSound(null, this.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 1.4f, 0.72f);
		}
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		this.bossEvent.removeAllPlayers();
		if (this.level() instanceof ServerLevel sl) {
			// Guaranteed Limb Block drop + bonus limbs & slime!
			this.spawnAtLocation(sl, new ItemStack(ModBlocks.LIMB_BLOCK_ITEM, 1));
			int limbs = 3 + sl.getRandom().nextInt(4);
			this.spawnAtLocation(sl, new ItemStack(ModItems.MOB_LIMB, limbs));
			int slime = 2 + sl.getRandom().nextInt(3);
			this.spawnAtLocation(sl, new ItemStack(Items.SLIME_BALL, slime));
			sl.sendParticles(ParticleTypes.ITEM_SLIME, this.getX(), this.getY() + 1.2, this.getZ(), 28, 0.9, 1.0, 0.9, 0.14);
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		super.remove(reason);
		this.bossEvent.removeAllPlayers();
	}
}
